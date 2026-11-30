use anyhow::{Context, Result, bail, ensure};
use std::{
    ffi::{CString, OsStr, c_char, c_int, c_uint},
    fs::{self, File, OpenOptions},
    io::{self, Read},
    os::unix::{ffi::OsStrExt, process::CommandExt},
    path::{Path, PathBuf},
    process::{ChildStdin, Command, Stdio},
    sync::OnceLock,
};
use tempfile::TempDir;

// Имена должны совпадать с метаданными пакета релиза Glow.
const BUNDLE_NAME: &str = "Glow.app";
const BUNDLE_ID: &str = "dev.glow.music";
const BUNDLE_EXECUTABLE: &str = "Contents/MacOS/Glow";
const BUNDLE_PLIST: &str = "Contents/Info.plist";
// Отдельные имена ограничивают применение помощника его временной папкой.
const HELPER_ARGUMENT: &str = "--apply-macos-update";
const STAGE_PREFIX: &str = ".GlowUpdate-";
const LOCK_NAME: &str = "dev.glow.music.update.lock";
// Значения флагов macOS из sys/stdio.h.
const RENAME_SWAP: c_uint = 0x00000002;
const RENAME_EXCL: c_uint = 0x00000004;

// Дескриптор закрывает ядро после выхода, включая штатный быстрый выход Rune.
static EXIT_BARRIER: OnceLock<ChildStdin> = OnceLock::new();

unsafe extern "C" {
    fn renamex_np(source: *const c_char, destination: *const c_char, flags: c_uint) -> c_int;
}

pub(crate) struct SDownloadedUpdate {
    s_Workspace: TempDir,
    s_Destination: PathBuf,
    s_Version: String,
}

struct SWorkspace {
    s_Path: PathBuf,
    s_HasBackup: bool,
}

impl Drop for SWorkspace {
    fn drop(&mut self) {
        if !self.s_HasBackup
            && let Err(error) = fs::remove_dir_all(&self.s_Path)
        {
            eprintln!("Не удалось удалить временную папку обновления: {error}");
        }
    }
}

/// Проверяет образ и подготавливает приложение на файловой системе места установки.
pub(super) fn stage(image: &Path, version: &str) -> Result<SDownloadedUpdate> {
    let current = current_bundle()?;
    let (destination, workspace) = destination_workspace(&current)?;
    if validate_destination(&destination, version)? {
        verify_swap_support(workspace.path())?;
    }
    let staged = workspace.path().join(BUNDLE_NAME);
    copy_from_image(image, &staged)?;
    validate_staged(&staged, version)?;
    Ok(SDownloadedUpdate {
        s_Workspace: workspace,
        s_Destination: destination,
        s_Version: version.into(),
    })
}

/// Запускает отдельный процесс, которому установка разрешена после завершения Glow.
pub(super) fn start_helper(installer: SDownloadedUpdate) -> Result<()> {
    ensure!(EXIT_BARRIER.get().is_none(), "Обновление уже запускается");
    let mut child = Command::new(std::env::current_exe()?)
        .arg(HELPER_ARGUMENT)
        .arg(installer.s_Workspace.path())
        .arg(&installer.s_Destination)
        .arg(&installer.s_Version)
        .process_group(0)
        .stdin(Stdio::piped())
        .spawn()
        .context("Не удалось запустить помощник обновления")?;
    let barrier = child.stdin.take().context("Нет канала завершения Glow")?;
    EXIT_BARRIER
        .set(barrier)
        .map_err(|_| anyhow::anyhow!("Обновление уже запускается"))?;
    let _ = installer.s_Workspace.keep();
    Ok(())
}

/// Возвращает результат помощника, если приложение запущено в режиме установки.
pub(crate) fn run_helper() -> Option<Result<()>> {
    let mut arguments = std::env::args_os().skip(1);
    if arguments.next().as_deref() != Some(OsStr::new(HELPER_ARGUMENT)) {
        return None;
    }
    Some(run_installation(arguments.collect()))
}

fn run_installation(arguments: Vec<std::ffi::OsString>) -> Result<()> {
    let [workspace, destination, version] = arguments.as_slice() else {
        bail!("Помощник получил неверные аргументы");
    };
    let current = current_bundle()?;
    let workspace = PathBuf::from(workspace);
    let destination = Path::new(destination);
    let version = version.to_str().context("Некорректный номер версии")?;
    validate_helper_paths(&current, &workspace, destination)?;
    let mut workspace = SWorkspace {
        s_Path: workspace,
        s_HasBackup: false,
    };
    ensure!(io::stdin().read(&mut [0u8; 1])? == 0, "Установка отменена");
    if let Err(error) = replace_and_reopen(&mut workspace, destination, version) {
        reopen_previous(&workspace, &current, destination, version)
            .with_context(|| format!("{error:#}. Не удалось открыть прежнюю версию"))?;
        return Err(error);
    }
    Ok(())
}

fn reopen_previous(
    workspace: &SWorkspace,
    current: &Path,
    destination: &Path,
    version: &str,
) -> Result<()> {
    if workspace.s_HasBackup {
        return open_app(&workspace.s_Path.join(BUNDLE_NAME));
    }
    if validate_destination(destination, version).is_ok_and(|has_install| has_install) {
        return open_app(destination);
    }
    open_app(current)
}

fn current_bundle() -> Result<PathBuf> {
    let executable = std::env::current_exe().context("Не удалось найти запущенный Glow")?;
    executable
        .ancestors()
        .nth(3)
        .filter(|bundle| {
            executable.ends_with(BUNDLE_EXECUTABLE) && bundle.extension() == Some(OsStr::new("app"))
        })
        .map(Path::to_path_buf)
        .context("Для обновления запустите Glow из приложения .app")
}

fn is_external_bundle(bundle: &Path) -> bool {
    bundle.starts_with("/Volumes")
        || bundle
            .components()
            .any(|component| component.as_os_str() == "AppTranslocation")
}

fn user_applications() -> Result<PathBuf> {
    std::env::var_os("HOME")
        .map(PathBuf::from)
        .filter(|home| home.is_absolute())
        .map(|home| home.join("Applications"))
        .context("Не удалось найти папку приложений пользователя")
}

fn new_workspace(parent: &Path) -> Result<TempDir> {
    tempfile::Builder::new()
        .prefix(STAGE_PREFIX)
        .tempdir_in(parent)
        .with_context(|| {
            format!(
                "Нет доступа для подготовки обновления в {}",
                parent.display()
            )
        })
}

fn destination_workspace(current: &Path) -> Result<(PathBuf, TempDir)> {
    if !is_external_bundle(current) {
        let parent = current.parent().context("Не найден каталог Glow")?;
        return Ok((current.to_path_buf(), new_workspace(parent)?));
    }
    let applications = Path::new("/Applications");
    match new_workspace(applications) {
        Ok(workspace) => Ok((applications.join(BUNDLE_NAME), workspace)),
        Err(error) => {
            let user_applications = user_applications()?;
            fs::create_dir_all(&user_applications).with_context(|| {
                format!("{error:#}. Не удалось создать папку приложений пользователя")
            })?;
            let workspace = new_workspace(&user_applications)?;
            Ok((user_applications.join(BUNDLE_NAME), workspace))
        }
    }
}

fn validate_helper_paths(current: &Path, workspace: &Path, destination: &Path) -> Result<()> {
    let expected_destination = if is_external_bundle(current) {
        destination == Path::new("/Applications").join(BUNDLE_NAME)
            || user_applications().is_ok_and(|directory| destination == directory.join(BUNDLE_NAME))
    } else {
        destination == current
    };
    ensure!(
        expected_destination
            && destination.parent() == workspace.parent()
            && workspace
                .file_name()
                .and_then(OsStr::to_str)
                .is_some_and(|name| name.starts_with(STAGE_PREFIX))
            && fs::symlink_metadata(workspace)?.file_type().is_dir(),
        "Некорректная папка установки Glow"
    );
    Ok(())
}

fn copy_from_image(image: &Path, staged: &Path) -> Result<()> {
    let mount_directory = tempfile::tempdir()?;
    let mount = mount_directory.path();
    checked(
        Command::new("/usr/bin/hdiutil")
            .args([
                "attach",
                "-readonly",
                "-nobrowse",
                "-noautoopen",
                "-mountpoint",
            ])
            .arg(mount)
            .arg(image),
        "Не удалось подключить образ Glow",
    )?;
    let copy_result = copy_bundle(&mount.join(BUNDLE_NAME), staged);
    let detach_result = checked(
        Command::new("/usr/bin/hdiutil").arg("detach").arg(mount),
        "Не удалось отключить образ Glow",
    );
    match (copy_result, detach_result) {
        (Err(copy), Err(detach)) => bail!("{copy:#}. {detach:#}"),
        (Err(error), _) | (_, Err(error)) => Err(error),
        _ => Ok(()),
    }
}

fn copy_bundle(candidate: &Path, staged: &Path) -> Result<()> {
    let metadata = fs::symlink_metadata(candidate).context("Образ не содержит Glow.app")?;
    ensure!(metadata.file_type().is_dir(), "Образ не содержит Glow.app");
    checked(
        Command::new("/usr/bin/ditto").arg(candidate).arg(staged),
        "Не удалось подготовить Glow.app",
    )
}

fn plist_value(bundle: &Path, key: &str) -> Result<String> {
    let output = Command::new("/usr/bin/plutil")
        .args(["-extract", key, "raw", "-expect", "string", "-o", "-", "--"])
        .arg(bundle.join(BUNDLE_PLIST))
        .output()
        .with_context(|| format!("Не удалось прочитать поле {key} в пакете Glow"))?;
    ensure!(
        output.status.success(),
        "Некорректное поле {key} в пакете Glow"
    );
    Ok(String::from_utf8(output.stdout)?.trim_end().to_owned())
}

fn validate_staged(bundle: &Path, version: &str) -> Result<()> {
    ensure!(
        fs::symlink_metadata(bundle)?.file_type().is_dir()
            && fs::symlink_metadata(bundle.join(BUNDLE_EXECUTABLE))?
                .file_type()
                .is_file()
            && plist_value(bundle, "CFBundleIdentifier")? == BUNDLE_ID
            && plist_value(bundle, "CFBundleExecutable")? == "Glow"
            && plist_value(bundle, "CFBundlePackageType")? == "APPL"
            && plist_value(bundle, "CFBundleShortVersionString")? == version,
        "В образе находится пакет Glow с неверным идентификатором, именем или версией"
    );
    checked(
        Command::new("/usr/bin/codesign")
            .args(["--verify", "--deep", "--strict"])
            .arg(format!("-R=identifier \"{BUNDLE_ID}\""))
            .arg(bundle),
        "Подпись приложения Glow не прошла проверку",
    )
}

fn validate_destination(destination: &Path, version: &str) -> Result<bool> {
    let installed = match fs::symlink_metadata(destination) {
        Ok(installed) => installed,
        Err(error) if error.kind() == io::ErrorKind::NotFound => return Ok(false),
        Err(error) => return Err(error).context("Не удалось проверить папку установки Glow"),
    };
    ensure!(
        installed.file_type().is_dir()
            && plist_value(destination, "CFBundleIdentifier")? == BUNDLE_ID,
        "По адресу установки находится другой пакет приложения"
    );
    let existing_version = plist_value(destination, "CFBundleShortVersionString")?;
    let existing = super::parse_version(&existing_version)
        .context("Некорректная версия установленного Glow")?;
    let updated = super::parse_version(version).context("Некорректная версия обновления Glow")?;
    ensure!(
        existing <= updated,
        "Уже установлена более новая версия Glow: {existing_version}"
    );
    Ok(true)
}

fn acquire_install_lock() -> Result<File> {
    let lock = OpenOptions::new()
        .read(true)
        .write(true)
        .create(true)
        .truncate(false)
        .open(std::env::temp_dir().join(LOCK_NAME))
        .context("Не удалось открыть блокировку обновления")?;
    lock.try_lock()
        .context("Glow уже обновляется в другом процессе")?;
    Ok(lock)
}

fn verify_swap_support(workspace: &Path) -> Result<()> {
    // FB24419773: некоторые файловые системы отвечают успехом, хотя затирают вторую папку.
    let probe = tempfile::tempdir_in(workspace)?;
    let previous = probe.path().join("Previous");
    let next = probe.path().join("Next");
    fs::create_dir(&previous)?;
    fs::create_dir(&next)?;
    fs::write(previous.join("Old"), b"")?;
    fs::write(next.join("New"), b"")?;
    rename(&next, &previous, RENAME_SWAP)
        .context("Файловая система не поддерживает безопасную замену приложения")?;
    ensure!(
        next.join("Old").is_file() && previous.join("New").is_file(),
        "Файловая система не поддерживает безопасную замену приложения"
    );
    Ok(())
}

fn replace_and_reopen(workspace: &mut SWorkspace, destination: &Path, version: &str) -> Result<()> {
    let _lock = acquire_install_lock()?;
    let staged = workspace.s_Path.join(BUNDLE_NAME);
    validate_staged(&staged, version)?;
    let has_previous = validate_destination(destination, version)?;
    let mode = if has_previous {
        verify_swap_support(&workspace.s_Path)?;
        RENAME_SWAP
    } else {
        RENAME_EXCL
    };
    rename(&staged, destination, mode).context("Не удалось заменить Glow.app")?;
    workspace.s_HasBackup = has_previous;
    if let Err(error) = open_app(destination) {
        if let Err(rollback) = rename(destination, &staged, mode) {
            bail!(
                "{error:#}. Не удалось отменить замену: {rollback}. Временная папка: {}",
                workspace.s_Path.display()
            );
        }
        workspace.s_HasBackup = false;
        return Err(error);
    }
    workspace.s_HasBackup = false;
    Ok(())
}

fn rename(source: &Path, destination: &Path, mode: c_uint) -> io::Result<()> {
    let source = CString::new(source.as_os_str().as_bytes())?;
    let destination = CString::new(destination.as_os_str().as_bytes())?;
    // Обе C-строки живут весь вызов; renamex_np использует их только для чтения.
    let outcome = unsafe { renamex_np(source.as_ptr(), destination.as_ptr(), mode) };
    if outcome == 0 {
        Ok(())
    } else {
        Err(io::Error::last_os_error())
    }
}

fn open_app(bundle: &Path) -> Result<()> {
    checked(
        Command::new("/usr/bin/open").arg("-n").arg(bundle),
        "Не удалось запустить Glow",
    )
}

fn checked(command: &mut Command, message: &str) -> Result<()> {
    let output = command.output().with_context(|| message.to_owned())?;
    ensure!(
        output.status.success(),
        "{message}: {}",
        String::from_utf8_lossy(&output.stderr).trim()
    );
    Ok(())
}
