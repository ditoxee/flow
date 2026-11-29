use anyhow::Result;
use security_framework::passwords;

// Идентификаторы совпадают с уже сохранёнными сессиями Glow в Связке ключей.
const CREDENTIAL_SERVICE: &str = "dev.glow.music";
const CREDENTIAL_ACCOUNT: &str = "yandex-oauth";
const ITEM_NOT_FOUND: i32 = -25300;

/// Читает сохранённый токен из Связки ключей текущего пользователя.
pub fn read_credentials() -> Result<Option<String>> {
    match passwords::get_generic_password(CREDENTIAL_SERVICE, CREDENTIAL_ACCOUNT) {
        Ok(bytes) => Ok(Some(String::from_utf8(bytes)?)),
        Err(error) if error.code() == ITEM_NOT_FOUND => Ok(None),
        Err(error) => Err(error.into()),
    }
}

/// Сохраняет токен в Связке ключей текущего пользователя.
pub fn store_credentials(token: &str) -> Result<()> {
    passwords::set_generic_password(CREDENTIAL_SERVICE, CREDENTIAL_ACCOUNT, token.as_bytes())?;
    Ok(())
}

/// Удаляет сохранённый токен, если он существует.
pub fn forget_credentials() -> Result<()> {
    match passwords::delete_generic_password(CREDENTIAL_SERVICE, CREDENTIAL_ACCOUNT) {
        Ok(()) => Ok(()),
        Err(error) if error.code() == ITEM_NOT_FOUND => Ok(()),
        Err(error) => Err(error.into()),
    }
}
