"""Загружает закреплённые версии инструментов для воспроизведения YouTube."""

import hashlib
import shutil
import subprocess
import zipfile
from pathlib import Path

# Версии и SHA-256 сверены с официальными релизами инструментов.
k_YtDlpVersion = "2026.11.23"
k_DenoVersion = "2.9.8"
k_YtDlpFiles = {
    "macos": ("yt-dlp_macos", "57654854886d0398a798895aadf5173e2749fbb5e249b9f3728022ab376e11fb"),
    "windows": ("yt-dlp.exe", "622ed48023cac1daa52a3bf3a6ac38f03514de214b5f0fa069389fd0f6d17e5c"),
}
k_DenoHashes = {
    "aarch64-apple-darwin": "9f0bf660393da2eaff044cdc7444cb08c73f235849b61d224d825a194ce7c98e",
    "x86_64-apple-darwin": "4b2f5edd2639b7470f034238b321d7002d8dfb4726d8558f52c17afac370eb2c",
    "x86_64-pc-windows-msvc": "cba84b26e0df5ae7f74fc66b86a95b866872a86292ebd84fa1e959927edd93bf",
}

# Закрепляем лицензии вместе с бинарными версиями.
k_YtDlpRepository = "https://github.com/yt-dlp/yt-dlp"
k_DenoSource = f"https://github.com/denoland/deno/tree/v{k_DenoVersion}"
k_Notices = (
    (
        "YtDlp-License.txt",
        f"https://raw.githubusercontent.com/yt-dlp/yt-dlp/{k_YtDlpVersion}/LICENSE",
        "7e12e5df4bae12cb21581ba157ced20e1986a0508dd10d0e8a4ab9a4cf94e85c",
    ),
    (
        "YtDlp-ThirdPartyLicenses.txt",
        f"https://raw.githubusercontent.com/yt-dlp/yt-dlp/{k_YtDlpVersion}/THIRD_PARTY_LICENSES.txt",
        "510233b06ab5222b087d3384ac82ee3f369fde9991fb71e08175d88b72383584",
    ),
    (
        "Deno-License.txt",
        f"https://raw.githubusercontent.com/denoland/deno/v{k_DenoVersion}/LICENSE.md",
        "f62497fffecc0852960c8d3e6934b9db86d16396e9b604072e923892cae3a588",
    ),
)


def download_verified(url: str, expected_digest: str, destination: Path) -> None:
    """Загружает файл по URL и сверяет его SHA-256 с ожидаемым значением."""
    subprocess.run(
        ["curl", "--fail", "--silent", "--show-error", "--location", "--proto", "=https",
         "--proto-redir", "=https", "--retry", "2", "--max-time", "180", "--output", destination, url],
        check=True,
    )
    with destination.open("rb") as downloaded_file:
        actual_digest = hashlib.file_digest(downloaded_file, "sha256").hexdigest()
    if actual_digest != expected_digest:
        raise ValueError(f"SHA-256 не совпала для {url}: {actual_digest}")


def bundle_tools(target: str, tools_directory: Path, scratch_directory: Path) -> tuple[Path, Path]:
    """Подготавливает yt-dlp и Deno для target, возвращает пути к исполняемым файлам."""
    is_windows = target.endswith("-windows-msvc")
    suffix = ".exe" if is_windows else ""
    platform = "windows" if is_windows else "macos"
    yt_dlp_asset, yt_dlp_digest = k_YtDlpFiles[platform]
    yt_dlp = tools_directory / f"yt-dlp{suffix}"
    deno = tools_directory / f"deno{suffix}"
    tools_directory.mkdir(parents=True)

    yt_dlp_url = f"{k_YtDlpRepository}/releases/download/{k_YtDlpVersion}/{yt_dlp_asset}"
    download_verified(yt_dlp_url, yt_dlp_digest, yt_dlp)

    deno_asset = f"deno-{target}.zip"
    deno_archive = scratch_directory / deno_asset
    deno_url = f"https://github.com/denoland/deno/releases/download/v{k_DenoVersion}/{deno_asset}"
    download_verified(deno_url, k_DenoHashes[target], deno_archive)
    with zipfile.ZipFile(deno_archive) as archive, archive.open(deno.name) as source, deno.open("wb") as executable:
        shutil.copyfileobj(source, executable)
    if not is_windows:
        yt_dlp.chmod(0o755)
        deno.chmod(0o755)
    return yt_dlp, deno


def bundle_notices(notices_directory: Path) -> None:
    """Сохраняет лицензии и ссылки на исходники закреплённых сборок."""
    notices_directory.mkdir()
    for filename, url, sha256 in k_Notices:
        download_verified(url, sha256, notices_directory / filename)
    (notices_directory / "Source-Locations.txt").write_text(
        f"yt-dlp {k_YtDlpVersion} — GPL-3.0-or-later (PyInstaller executable)\n"
        f"Source and build scripts: {k_YtDlpRepository}/tree/{k_YtDlpVersion}\n"
        f"Bundled component sources: {k_YtDlpRepository}/blob/{k_YtDlpVersion}/THIRD_PARTY_LICENSES.txt\n\n"
        f"Deno {k_DenoVersion} — MIT\nSource: {k_DenoSource}\n",
        encoding="utf-8",
    )


def verify_tools(tools: tuple[Path, Path]) -> None:
    """Запускает упакованные утилиты и сверяет версии с закреплёнными."""
    yt_dlp, deno = tools
    for executable, expected_prefix in ((yt_dlp, k_YtDlpVersion), (deno, f"deno {k_DenoVersion} ")):
        version = subprocess.check_output([executable, "--version"], text=True, timeout=60).strip()
        if not version.startswith(expected_prefix):
            raise ValueError(f"Неожиданная версия {executable.name}: {version}")
        print(version, flush=True)
