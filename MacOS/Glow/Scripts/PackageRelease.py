"""Упаковывает и проверяет релиз Glow для указанной платформы."""

import argparse
import math
import os
import plistlib
import re
import shutil
import subprocess
import tempfile
import tomllib
from pathlib import Path

from BundleTools import bundle_notices, bundle_tools, verify_tools

# Файлы поставки имеют стабильные имена для загрузки с GitHub Releases.
k_ReleaseNames = {
    "aarch64-apple-darwin": "Glow-macOS-arm64.dmg",
    "x86_64-apple-darwin": "Glow-macOS-x64.dmg",
    "x86_64-pc-windows-msvc": "Glow-Windows-x64.exe",
}

# Deno из комплекта требует macOS 12 или новее.
k_MinimumMacOS = "12.0"
# Явный запас нужен для файловой системы и таблицы разделов образа.
k_ImageOverheadMiB = 64
k_BytesPerMiB = 1024 * 1024
k_ScriptDirectory = Path(__file__).resolve().parent
k_ProjectDirectory = k_ScriptDirectory.parent


def release_version(tag: str) -> str:
    """Читает версию Cargo и проверяет соответствие тегу, если он указан."""
    with (k_ProjectDirectory / "Cargo.toml").open("rb") as manifest:
        version = tomllib.load(manifest)["package"]["version"]
    if not re.fullmatch(r"(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)", version):
        raise ValueError(f"Нужна версия Cargo в формате MAJOR.MINOR.PATCH, получено {version!r}")
    if tag and tag != f"v{version}":
        raise ValueError(f"Тег {tag!r} должен совпадать с версией Cargo: v{version}")
    return version


def write_plist(plist_path: Path, version: str) -> None:
    """Записывает метаданные .app с версией Cargo и иконкой Glow."""
    with plist_path.open("wb") as plist_file:
        plistlib.dump(
            {
                "CFBundleDisplayName": "Glow",
                "CFBundleExecutable": "Glow",
                "CFBundleIconFile": "Glow.icns",
                "CFBundleIdentifier": "dev.glow.music",
                "CFBundleName": "Glow",
                "CFBundlePackageType": "APPL",
                "CFBundleShortVersionString": version,
                "CFBundleVersion": version,
                "LSMinimumSystemVersion": k_MinimumMacOS,
                "NSHighResolutionCapable": True,
            },
            plist_file,
        )


def make_macos_image(target: str, binary: Path, output: Path, version: str) -> None:
    """Собирает подписанное ad hoc приложение и проверяет его внутри DMG."""
    with tempfile.TemporaryDirectory(prefix="GlowRelease-") as workspace:
        workspace_directory = Path(workspace)
        volume_directory = workspace_directory / "Volume"
        app_directory = volume_directory / "Glow.app"
        contents = app_directory / "Contents"
        resources = contents / "Resources"
        executable = contents / "MacOS" / "Glow"
        executable.parent.mkdir(parents=True)
        shutil.copy2(binary, executable)
        helpers = bundle_tools(target, resources / "Tools", workspace_directory)
        bundle_notices(resources / "Licenses")
        shutil.copy2(k_ProjectDirectory / "Assets" / "Glow.icns", resources / "Glow.icns")
        write_plist(contents / "Info.plist", version)

        architecture = "arm64" if target.startswith("aarch64") else "x86_64"
        for packaged_binary in (executable, *helpers):
            subprocess.run(["lipo", packaged_binary, "-verify_arch", architecture], check=True)
        for code_path in (*helpers, app_directory):
            subprocess.run(["codesign", "--force", "--sign", "-", "--timestamp=none", code_path], check=True)
        (volume_directory / "Applications").symlink_to("/Applications", target_is_directory=True)
        create_disk_image(volume_directory, output)
        verify_macos_image(output, workspace_directory / "Mounted", version)


def create_disk_image(volume_directory: Path, output: Path) -> None:
    """Записывает сжатый образ с запасом к фактическому размеру файлов."""
    content_size = sum(
        filename.stat().st_size for filename in volume_directory.rglob("*")
        if not filename.is_symlink() and filename.is_file()
    )
    image_size = math.ceil(content_size / k_BytesPerMiB) + k_ImageOverheadMiB
    subprocess.run(
        ["hdiutil", "create", "-ov", "-volname", "Glow", "-format", "UDZO", "-fs", "HFS+",
         "-size", f"{image_size}m", "-srcfolder", volume_directory, output],
        check=True,
    )


def verify_macos_image(image: Path, mount_point: Path, version: str) -> None:
    """Проверяет файловую систему, подпись и утилиты в готовом DMG."""
    subprocess.run(["hdiutil", "verify", image], check=True)
    mount_point.mkdir()
    subprocess.run(["hdiutil", "attach", "-readonly", "-nobrowse", "-mountpoint", mount_point, image], check=True)
    try:
        app_directory = mount_point / "Glow.app"
        subprocess.run(["codesign", "--verify", "--deep", "--strict", app_directory], check=True)
        contents = app_directory / "Contents"
        with (contents / "Info.plist").open("rb") as plist_file:
            if plistlib.load(plist_file)["CFBundleShortVersionString"] != version:
                raise ValueError("Версия внутри DMG не совпадает с версией Cargo")
        tools = contents / "Resources" / "Tools"
        verify_tools((tools / "yt-dlp", tools / "deno"))
    finally:
        subprocess.run(["hdiutil", "detach", mount_point], check=True)


def make_windows_installer(target: str, binary: Path, output: Path, version: str) -> None:
    """Компилирует и проверяет установщик Inno Setup для Windows x64."""
    inno_directory = Path(os.environ["ProgramFiles(x86)"]) / "Inno Setup 6"
    compiler = shutil.which("ISCC.exe") or inno_directory / "ISCC.exe"
    with tempfile.TemporaryDirectory(prefix="GlowRelease-") as workspace:
        workspace_directory = Path(workspace)
        staging = workspace_directory / "Staging"
        bundle_tools(target, staging / "Tools", workspace_directory)
        bundle_notices(staging / "Licenses")
        shutil.copy2(binary, staging / "Glow.exe")
        subprocess.run(
            [compiler, f"/DStageDirectory={staging}", f"/DGlowVersion={version}",
             f"/O{output.parent}", f"/F{output.stem}", k_ScriptDirectory / "Glow.iss"],
            check=True,
        )
        verify_windows_installer(output, workspace_directory / "Installed")


def verify_windows_installer(installer: Path, installed_directory: Path) -> None:
    """Разворачивает готовый установщик во временный каталог и проверяет комплект."""
    subprocess.run(
        [installer, "/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/SP-",
         f"/DIR={installed_directory}", f"/LOG={installed_directory.parent / 'Install.log'}"],
        check=True,
        timeout=120,
    )
    try:
        required_files = (installed_directory / "Glow.exe", installed_directory / "Licenses" / "Source-Locations.txt")
        for required_file in required_files:
            if not required_file.is_file() or required_file.stat().st_size == 0:
                raise ValueError(f"В установщике отсутствует {required_file.name}")
        tools = installed_directory / "Tools"
        verify_tools((tools / "yt-dlp.exe", tools / "deno.exe"))
    finally:
        subprocess.run(
            [installed_directory / "unins000.exe", "/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART"],
            check=True,
            timeout=120,
        )


def main() -> None:
    """Читает цель, путь к бинарнику и каталог выпуска из командной строки."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", choices=k_ReleaseNames)
    parser.add_argument("binary", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--tag", default="")
    arguments = parser.parse_args()
    version = release_version(arguments.tag)
    if not arguments.binary.is_file() or arguments.binary.stat().st_size == 0:
        parser.error(f"Отсутствует собранный бинарник: {arguments.binary}")

    output = arguments.output.resolve() / k_ReleaseNames[arguments.target]
    output.parent.mkdir(parents=True, exist_ok=True)
    if arguments.target.endswith("-windows-msvc"):
        make_windows_installer(arguments.target, arguments.binary.resolve(), output, version)
    else:
        make_macos_image(arguments.target, arguments.binary.resolve(), output, version)
    if not output.is_file() or output.stat().st_size == 0:
        raise ValueError(f"Пакет не сформирован: {output}")
    print(output, flush=True)


if __name__ == "__main__":
    main()
