#!/usr/bin/env python3
"""校验 Release 产物的架构、签名段与包内容（docs/release.md §3/§5）。

用法：
  verify_release_assets.py --linux   # 在 ubuntu 构建机上校验 Linux 阶段产物
  verify_release_assets.py --macos   # 在 macOS 构建机上校验 darwin 桌面包与 iOS IPA
环境变量：VERSION（必需）、COMMIT（linux 模式校验 CLI 注入的提交号）。
"""
import argparse
import json
import os
import pathlib
import plistlib
import stat
import struct
import subprocess
import tarfile
import zipfile

CLI_TAR_ENTRIES = ["INSTALL.txt", "LICENSE", "kemaolife"]
LINUX_DESKTOP_TAR_ENTRIES = sorted([
    "INSTALL.txt", "LICENSE", "install.sh", "kemaolife-desktop",
    "kemaolife-desktop.desktop", "kemaolife-desktop.png", "uninstall.sh",
])


def macho_cpu(data: bytes) -> int:
    if len(data) < 8 or struct.unpack_from("<I", data, 0)[0] != 0xFEEDFACF:
        raise AssertionError("不是 64 位小端 Mach-O")
    return struct.unpack_from("<I", data, 4)[0]


def has_lc_code_signature(data: bytes) -> bool:
    ncmds, _ = struct.unpack_from("<II", data, 16)
    off = 32
    for _ in range(ncmds):
        cmd, size = struct.unpack_from("<II", data, off)
        if cmd == 0x1D:  # LC_CODE_SIGNATURE
            return True
        off += size
    return False


def verify_linux(v: str, commit: str) -> None:
    try:
        out = subprocess.run(
            ["./dist/stage/amd64/kemaolife", "--version", "--json"],
            capture_output=True, text=True, check=True,
        ).stdout
    except subprocess.CalledProcessError as exc:
        raise SystemExit(f"执行 kemaolife --version 失败：{exc.returncode}") from exc
    try:
        env = json.loads(out)
    except json.JSONDecodeError as exc:
        raise SystemExit("kemaolife --version --json 输出不是合法 JSON") from exc
    assert env["ok"] is True and env["data"]["version"] == v, env
    assert env["data"]["commit"] == commit, env

    cli_arch = {"amd64": (2, 62), "arm64": (2, 183), "armv7": (1, 40)}
    for arch, (cls, mach) in cli_arch.items():
        head = pathlib.Path(f"dist/stage/{arch}/kemaolife").read_bytes()[:20]
        assert head[:4] == b"\x7fELF" and head[4] == cls, arch
        assert struct.unpack_from("<H", head, 18)[0] == mach, arch
        with tarfile.open(f"dist/kemaolife-cli_{v}_linux_{arch}.tar.gz") as t:
            names = sorted(m.name for m in t.getmembers())
        assert names == CLI_TAR_ENTRIES, (arch, names)

    darwin_arch = {"amd64": (0x01000007, False), "arm64": (0x0100000C, True)}
    for arch, (cpu, want_sig) in darwin_arch.items():
        data = pathlib.Path(f"dist/darwin-stage/{arch}/kemaolife").read_bytes()
        assert macho_cpu(data) == cpu, arch
        assert has_lc_code_signature(data) == want_sig, (arch, "code signature")
        with tarfile.open(f"dist/kemaolife-cli_{v}_darwin_{arch}.tar.gz") as t:
            names = sorted(m.name for m in t.getmembers())
        assert names == CLI_TAR_ENTRIES, (arch, names)

    win_entries = sorted([
        "INSTALL.txt", "LICENSE", "install.bat", "install.ps1",
        "kemaolife-desktop.exe", "uninstall.bat", "uninstall.ps1",
    ])
    for arch, machine in {"amd64": 0x8664, "arm64": 0xAA64}.items():
        head = pathlib.Path(
            f"dist/win-stage/{arch}/kemaolife-desktop.exe"
        ).read_bytes()[:0x400]
        pe = struct.unpack_from("<I", head, 0x3C)[0]
        assert head[:2] == b"MZ" and head[pe:pe + 4] == b"PE\x00\x00"
        assert struct.unpack_from("<H", head, pe + 4)[0] == machine, arch
        assert struct.unpack_from("<H", head, pe + 24 + 0x44)[0] == 2, "GUI(2)"
        with zipfile.ZipFile(f"dist/kemaolife-desktop_{v}_windows_{arch}.zip") as z:
            assert sorted(z.namelist()) == win_entries
            for bat in ("install.bat", "uninstall.bat"):
                d = z.read(bat)
                assert d.count(b"\n") == d.count(b"\r\n"), f"{arch} {bat} CRLF"
            for ps in ("install.ps1", "uninstall.ps1"):
                d = z.read(ps)
                assert d.startswith(b"\xef\xbb\xbf"), f"{arch} {ps} BOM"
                assert d.count(b"\n") == d.count(b"\r\n"), f"{arch} {ps} CRLF"

    for arch, mach in {"amd64": 62, "arm64": 183}.items():
        head = pathlib.Path(
            f"dist/linux-desktop-stage/{arch}/kemaolife-desktop"
        ).read_bytes()[:20]
        assert head[:4] == b"\x7fELF"
        assert struct.unpack_from("<H", head, 18)[0] == mach, arch
        with tarfile.open(f"dist/kemaolife-desktop_{v}_linux_{arch}.tar.gz") as t:
            names = sorted(m.name for m in t.getmembers())
        assert names == LINUX_DESKTOP_TAR_ENTRIES, (arch, names)

    with zipfile.ZipFile(f"dist/kemaolife-skill_{v}.zip") as z:
        names = sorted(z.namelist())
    assert names == ["kemaolife/README.txt", "kemaolife/SKILL.md"], names

    for abi in ("armeabi-v7a", "arm64-v8a", "x86", "x86_64"):
        apk = f"dist/kemaolife-mobile_{v}_android_{abi}.apk"
        subprocess.run(
            [os.environ["APKSIGNER"], "verify", "--min-sdk-version", "24", apk],
            check=True,
        )
        with zipfile.ZipFile(apk) as z:
            names = z.namelist()
        assert "AndroidManifest.xml" in names and "classes.dex" in names, apk
        assert any(
            n.startswith(f"lib/{abi}/") and n.endswith(".so") for n in names
        ), apk
        assert not any(
            n.startswith("lib/") and not n.startswith(f"lib/{abi}/")
            for n in names
        ), apk
    print("Linux 构建产物校验通过")


def verify_macos(v: str) -> None:
    for arch, cpu in {"arm64": 0x0100000C, "amd64": 0x01000007}.items():
        path = f"dist/kemaolife-desktop_{v}_darwin_{arch}.zip"
        with zipfile.ZipFile(path) as z:
            names = z.namelist()
            assert not any("__MACOSX" in n for n in names), names
            assert not any(n.startswith("科贸生活.app/._") for n in names), names
            assert "科贸生活.app/Contents/Info.plist" in names
            data = z.read("科贸生活.app/Contents/MacOS/kemaolife-desktop")
            assert macho_cpu(data) == cpu, (arch, hex(macho_cpu(data)))
            mode = z.getinfo(
                "科贸生活.app/Contents/MacOS/kemaolife-desktop"
            ).external_attr >> 16
            assert mode & stat.S_IXUSR, f"{arch} 主程序缺少可执行权限"
            plist = plistlib.loads(z.read("科贸生活.app/Contents/Info.plist"))
            assert plist["CFBundleShortVersionString"] == v, plist
        print(f"macOS 桌面 {arch} zip OK")

    ipa = f"dist/kemaolife-mobile_{v}_ios.ipa"
    with zipfile.ZipFile(ipa) as z:
        names = z.namelist()
        assert "Payload/Kemaolife.app/Info.plist" in names, names[:5]
        assert not any(n.startswith("__MACOSX") for n in names), names[:5]
        plist = plistlib.loads(z.read("Payload/Kemaolife.app/Info.plist"))
        assert plist["CFBundleShortVersionString"] == v, plist
        exe = plist["CFBundleExecutable"]
        head = z.read(f"Payload/Kemaolife.app/{exe}")[:8]
        magic = struct.unpack_from("<I", head, 0)[0]
        # 支持 fat/universal（0xCAFEBABE）或单架构 arm64 Mach-O。
        assert magic in (0xFEEDFACF, 0xCAFEBABE), hex(magic)
        assert any(
            n.startswith("Payload/Kemaolife.app/Frameworks/") for n in names
        ), "IPA 缺少 Frameworks（未 embed XCFramework）"
    print("iOS IPA 结构校验通过")


def main() -> None:
    parser = argparse.ArgumentParser()
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--linux", action="store_true")
    group.add_argument("--macos", action="store_true")
    args = parser.parse_args()
    v = os.environ["VERSION"]
    if args.linux:
        verify_linux(v, os.environ.get("COMMIT", ""))
    else:
        verify_macos(v)


if __name__ == "__main__":
    main()
