use std::marker::PhantomData;
use windows::{
    Win32::{
        Foundation::RPC_E_CHANGED_MODE,
        System::WinRT::{RO_INIT_TYPE, RoInitialize, RoUninitialize},
    },
    core::Result,
};

pub struct CWinRt {
    c_IsOwned: bool,
    c_Thread: PhantomData<*mut ()>,
}

impl CWinRt {
    /// Подключает текущий поток к WinRT на время жизни объекта.
    pub fn initialize(mode: RO_INIT_TYPE) -> Result<Self> {
        // Windows настраивает только вызывающий поток. Drop парен успешной инициализации.
        let is_owned = match unsafe { RoInitialize(mode) } {
            Ok(()) => true,
            Err(error) if error.code() == RPC_E_CHANGED_MODE => false,
            Err(error) => return Err(error),
        };
        Ok(Self {
            c_IsOwned: is_owned,
            c_Thread: PhantomData,
        })
    }
}

impl Drop for CWinRt {
    fn drop(&mut self) {
        if self.c_IsOwned {
            // Объект принадлежит потоку, вызвавшему RoInitialize.
            unsafe { RoUninitialize() };
        }
    }
}
