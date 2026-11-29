use anyhow::{Result, anyhow, ensure};
use objc2_av_foundation::{
    AVAudioMixInputParameters, AVMediaTypeAudio, AVMutableAudioMix,
    AVMutableAudioMixInputParameters, AVPlayerItem, AVPlayerItemStatus,
};
use objc2_core_audio_types::{
    AudioBufferList, AudioStreamBasicDescription, kAudioFormatFlagIsFloat, kAudioFormatLinearPCM,
};
use objc2_core_foundation::CFRetained;
use objc2_core_media::CMItemCount;
use objc2_foundation::NSArray;
use objc2_media_toolbox::{
    MTAudioProcessingTap, MTAudioProcessingTapCallbacks, MTAudioProcessingTapFlags,
    kMTAudioProcessingTapCallbacksVersion_0, kMTAudioProcessingTapCreationFlag_PreEffects,
};
use std::{
    ffi::c_void,
    ptr::{self, NonNull},
    sync::{
        Arc,
        atomic::{AtomicBool, AtomicU32, Ordering},
    },
};

#[derive(Default)]
pub struct CAudioMeter {
    c_Level: Arc<AtomicU32>,
    c_IsInstalled: bool,
}

impl CAudioMeter {
    pub fn needs_attachment(&self) -> bool {
        !self.c_IsInstalled
    }

    /// Подключает измеритель к уже загруженной аудиодорожке.
    pub fn attach(&mut self, item: &AVPlayerItem) -> Result<()> {
        if self.c_IsInstalled {
            return Ok(());
        }
        // AVPlayerItem принадлежит главному потоку. Список читается только у подготовленного элемента.
        unsafe {
            if item.status() != AVPlayerItemStatus::ReadyToPlay {
                return Ok(());
            }
            let audio =
                AVMediaTypeAudio.ok_or_else(|| anyhow!("Нет типа аудиодорожки AVFoundation"))?;
            let tracks = item.tracks();
            let Some(track) = tracks
                .iter()
                .filter_map(|track| track.assetTrack())
                .find(|track| &*track.mediaType() == audio)
            else {
                return Ok(());
            };
            self.c_IsInstalled = true;
            let tap = make_tap(&self.c_Level)?;
            let inputs =
                AVMutableAudioMixInputParameters::audioMixInputParametersWithTrack(Some(&track));
            inputs.setAudioTapProcessor(Some(&tap));
            let mix = AVMutableAudioMix::audioMix();
            mix.setInputParameters(&NSArray::from_slice(&[
                &**inputs as &AVAudioMixInputParameters
            ]));
            item.setAudioMix(Some(&mix));
        }
        Ok(())
    }

    /// Возвращает RMS последнего блока PCM-сэмплов.
    pub fn level(&self) -> f32 {
        f32::from_bits(self.c_Level.load(Ordering::Relaxed))
    }
}

fn make_tap(level: &Arc<AtomicU32>) -> Result<CFRetained<MTAudioProcessingTap>> {
    let mut callbacks = MTAudioProcessingTapCallbacks {
        version: kMTAudioProcessingTapCallbacksVersion_0,
        clientInfo: ptr::from_ref(level).cast_mut().cast(),
        init: Some(init),
        finalize: Some(finalize),
        prepare: Some(prepare),
        unprepare: None,
        process: Some(process),
    };
    let mut tap = ptr::null();
    // MediaToolbox читает callbacks и вызывает init синхронно до возврата create.
    let status = unsafe {
        MTAudioProcessingTap::create(
            None,
            NonNull::from(&mut callbacks),
            kMTAudioProcessingTapCreationFlag_PreEffects,
            NonNull::from(&mut tap),
        )
    };
    ensure!(status == 0, "MediaToolbox не создал аудиометр ({status})");
    let tap = NonNull::new(tap.cast_mut()).ok_or_else(|| anyhow!("Нет экземпляра аудиометра"))?;
    // Create возвращает владение ссылкой Core Foundation.
    Ok(unsafe { CFRetained::from_raw(tap) })
}

struct SAudioTap {
    s_Level: Arc<AtomicU32>,
    s_IsFloat: AtomicBool,
}

unsafe extern "C-unwind" fn init(
    _: NonNull<MTAudioProcessingTap>,
    context: *mut c_void,
    mut storage: NonNull<*mut c_void>,
) {
    // context — Arc из make_tap, доступный на протяжении синхронного вызова init.
    let level = unsafe { &*context.cast::<Arc<AtomicU32>>() };
    let state = Box::new(SAudioTap {
        s_Level: level.clone(),
        s_IsFloat: AtomicBool::new(false),
    });
    unsafe { *storage.as_mut() = Box::into_raw(state).cast() };
}

unsafe extern "C-unwind" fn finalize(tap: NonNull<MTAudioProcessingTap>) {
    // MediaToolbox сначала завершает обработку, затем освобождает хранилище ровно один раз.
    unsafe {
        drop(Box::from_raw(
            tap.as_ref().storage().cast::<SAudioTap>().as_ptr(),
        ))
    };
}

unsafe extern "C-unwind" fn prepare(
    tap: NonNull<MTAudioProcessingTap>,
    _: CMItemCount,
    format: NonNull<AudioStreamBasicDescription>,
) {
    // Оба указателя действительны внутри callback.
    let (state, format) = unsafe {
        (
            tap.as_ref().storage().cast::<SAudioTap>().as_ref(),
            format.as_ref(),
        )
    };
    let supports_metering = format.mFormatID == kAudioFormatLinearPCM
        && format.mFormatFlags & kAudioFormatFlagIsFloat != 0
        && format.mBitsPerChannel == 32;
    state.s_IsFloat.store(supports_metering, Ordering::Relaxed);
    state.s_Level.store(0, Ordering::Relaxed);
}

unsafe extern "C-unwind" fn process(
    tap: NonNull<MTAudioProcessingTap>,
    frames: CMItemCount,
    _: MTAudioProcessingTapFlags,
    buffers: NonNull<AudioBufferList>,
    received: NonNull<CMItemCount>,
    flags: NonNull<MTAudioProcessingTapFlags>,
) {
    // Пропускаем источник через tap без изменения буферов.
    let tap = unsafe { tap.as_ref() };
    if unsafe {
        tap.source_audio(
            frames,
            buffers,
            flags.as_ptr(),
            ptr::null_mut(),
            received.as_ptr(),
        )
    } != 0
    {
        return;
    }
    let state = unsafe { tap.storage().cast::<SAudioTap>().as_ref() };
    if state.s_IsFloat.load(Ordering::Relaxed) {
        let level = unsafe { buffer_rms(buffers.as_ref(), *received.as_ptr()) };
        state.s_Level.store(level.to_bits(), Ordering::Relaxed);
    }
}

unsafe fn buffer_rms(buffers: &AudioBufferList, frames: CMItemCount) -> f32 {
    if frames <= 0 || buffers.mNumberBuffers == 0 {
        return 0.0;
    }
    let buffer = &buffers.mBuffers[0];
    let count = (buffer.mDataByteSize as usize / size_of::<f32>())
        .min((frames as usize).saturating_mul(buffer.mNumberChannels as usize));
    let samples = buffer.mData.cast::<f32>();
    if count == 0 || samples.is_null() || !samples.is_aligned() {
        return 0.0;
    }
    // Размер берём из возвращённого системного буфера. Измеряем каждую четвёртую пару сэмплов.
    rms(unsafe { std::slice::from_raw_parts(samples, count) })
}

fn rms(samples: &[f32]) -> f32 {
    let (energy, count) = samples
        .chunks(2)
        .step_by(4)
        .flatten()
        .filter(|sample| sample.is_finite())
        .fold((0.0, 0u32), |(energy, count), sample| {
            (energy + sample * sample, count + 1)
        });
    (energy / count.max(1) as f32).sqrt().min(1.0)
}

#[cfg(test)]
mod tests {
    use super::rms;

    #[test]
    fn измеряет_амплитуду_входного_pcm() {
        assert_eq!(rms(&[0.0; 16]), 0.0);
        assert_eq!(rms(&[0.25; 16]), 0.25);
        assert_eq!(rms(&[0.75; 16]), 0.75);
    }
}
