use anyhow::{Result, ensure};
use std::{ptr, slice};
use windows::{
    Win32::{
        Foundation::ERROR_NOT_FOUND,
        Security::Credentials::{
            CRED_MAX_CREDENTIAL_BLOB_SIZE, CRED_PERSIST_LOCAL_MACHINE, CRED_TYPE_GENERIC,
            CREDENTIALW, CredDeleteW, CredFree, CredReadW, CredWriteW,
        },
    },
    core::{PCWSTR, PWSTR, w},
};

// Windows Credential Manager хранит запись только в профиле текущего пользователя.
const CREDENTIAL_TARGET: PCWSTR = w!("dev.glow.music:yandex-oauth");

struct CCredential(*mut CREDENTIALW);

impl Drop for CCredential {
    fn drop(&mut self) {
        // Буфер выделен CredReadW и освобождается единственным владельцем.
        unsafe { CredFree(self.0.cast()) };
    }
}

/// Читает сохранённый токен из диспетчера учётных данных Windows.
pub fn read_credentials() -> Result<Option<String>> {
    let mut credential = ptr::null_mut();
    // Имя завершается нулём, параметр указывает на валидную переменную для результата.
    match unsafe { CredReadW(CREDENTIAL_TARGET, CRED_TYPE_GENERIC, None, &mut credential) } {
        Ok(()) => {}
        Err(error) if error.code() == ERROR_NOT_FOUND.to_hresult() => return Ok(None),
        Err(error) => return Err(error.into()),
    }
    ensure!(
        !credential.is_null(),
        "Windows не вернула сохранённую запись"
    );
    let credential = CCredential(credential);
    // Запись и содержащийся в ней буфер действительны до вызова CredFree.
    let entry = unsafe { &*credential.0 };
    if entry.CredentialBlobSize == 0 || entry.CredentialBlob.is_null() {
        return Ok(None);
    }
    let bytes =
        unsafe { slice::from_raw_parts(entry.CredentialBlob, entry.CredentialBlobSize as usize) };
    Ok(Some(std::str::from_utf8(bytes)?.to_owned()))
}

/// Сохраняет токен для текущего пользователя на этом компьютере.
pub fn store_credentials(token: &str) -> Result<()> {
    let size = u32::try_from(token.len())?;
    ensure!(
        size > 0 && size <= CRED_MAX_CREDENTIAL_BLOB_SIZE,
        "Недопустимый размер токена для диспетчера учётных данных Windows"
    );
    let credential = CREDENTIALW {
        Type: CRED_TYPE_GENERIC,
        TargetName: PWSTR(CREDENTIAL_TARGET.0.cast_mut()),
        CredentialBlobSize: size,
        CredentialBlob: token.as_ptr().cast_mut(),
        Persist: CRED_PERSIST_LOCAL_MACHINE,
        ..Default::default()
    };
    // CredWriteW копирует запись и читает переданные буферы только во время вызова.
    unsafe { CredWriteW(&credential, 0) }?;
    Ok(())
}

/// Удаляет сохранённый токен, если он существует.
pub fn forget_credentials() -> Result<()> {
    // Имя записи статическое и завершается нулём.
    match unsafe { CredDeleteW(CREDENTIAL_TARGET, CRED_TYPE_GENERIC, None) } {
        Ok(()) => Ok(()),
        Err(error) if error.code() == ERROR_NOT_FOUND.to_hresult() => Ok(()),
        Err(error) => Err(error.into()),
    }
}
