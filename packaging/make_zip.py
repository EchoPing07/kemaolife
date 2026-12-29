#!/usr/bin/env python3
"""用标准库打 zip，显式写入 Unix 权限位且不产生 __MACOSX / ._* 资源叉。

macOS .app zip 与 iOS 未签名 IPA 共用：解压器依赖 external_attr 恢复可执行权限。
用法：make_zip.py <输出.zip> <根目录> <要打入的顶层条目> [更多条目...]
"""
import os
import pathlib
import stat
import sys
import zipfile


def mode_for(path: pathlib.Path, is_dir: bool) -> int:
    try:
        if is_dir:
            return stat.S_IFDIR | 0o755
        # 保留源文件可执行位（.app 主二进制、动态库、framework 可执行文件）。
        perm = 0o755 if os.access(path, os.X_OK) or path.stat().st_mode & 0o111 else 0o644
        return stat.S_IFREG | perm
    except OSError as exc:
        raise SystemExit(f"读取文件权限失败：{path}") from exc


def add_tree(zf: zipfile.ZipFile, base: pathlib.Path, target: pathlib.Path) -> None:
    rel = target.relative_to(base).as_posix()
    if target.is_dir():
        info = zipfile.ZipInfo(rel + "/")
        info.create_system = 3
        info.external_attr = (mode_for(target, True) << 16) | 0x10
        zf.writestr(info, b"")
        for child in sorted(target.iterdir(), key=lambda p: p.name):
            # 跳过 macOS 资源叉 / 元数据文件，避免污染包内容校验。
            if child.name.startswith("._") or child.name == ".DS_Store":
                continue
            add_tree(zf, base, child)
    else:
        info = zipfile.ZipInfo(rel)
        info.create_system = 3
        info.compress_type = zipfile.ZIP_DEFLATED
        info.external_attr = (mode_for(target, False) << 16)
        zf.writestr(info, target.read_bytes())


def main() -> None:
    if len(sys.argv) < 4:
        raise SystemExit("用法: make_zip.py <输出.zip> <根目录> <条目>...")
    out = pathlib.Path(sys.argv[1])
    root = pathlib.Path(sys.argv[2]).resolve()
    out.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(out, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for name in sys.argv[3:]:
            target = (root / name).resolve()
            if not target.exists() or root not in target.parents:
                raise SystemExit(f"打包条目不存在或越界：{name}")
            add_tree(zf, root, target)
    print(out)


if __name__ == "__main__":
    main()
