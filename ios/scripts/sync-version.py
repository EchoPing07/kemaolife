#!/usr/bin/env python3
"""同步移动端版本展示值（docs/release.md §1）。

默认从 internal/version/version.go 读版本，把 Android versionName、iOS
project.yml / Info.plist / 已入库的 project.pbxproj 对齐；
--check 只校验不写文件（供 CI / release.yml 拦截版本漂移）。
"""
import argparse
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]


def derive_build_number(version: str) -> int:
    parts = version.split(".")
    if len(parts) != 3 or not all(p.isdigit() for p in parts):
        raise SystemExit(f"版本号必须是 X.Y.Z：{version}")
    try:
        major, minor, patch = (int(p) for p in parts)
    except ValueError as exc:
        raise SystemExit(f"版本号分段不是整数：{version}") from exc
    code = major * 10000 + minor * 100 + patch
    if code < 1 or code > 2100000000:
        raise SystemExit(f"版本号派生的 build number 越界：{code}")
    return code


def replace_one(text: str, pattern: str, repl: str, label: str) -> str:
    new_text, count = re.subn(pattern, repl, text)
    if count == 0:
        raise SystemExit(f"未找到待替换字段：{label}")
    return new_text


def sync_version(version: str, build_number: int, check: bool) -> None:
    mismatches = []

    def apply(rel: str, transform):
        path = ROOT / rel
        before = path.read_text(encoding="utf-8")
        after = transform(before)
        if before != after:
            if check:
                mismatches.append(rel)
            else:
                path.write_text(after, encoding="utf-8", newline="\n")

    apply(
        "android/app/build.gradle.kts",
        lambda s: replace_one(s, r'versionName = "[^"]+"', f'versionName = "{version}"', "versionName"),
    )

    def transform_yml(s: str) -> str:
        s = replace_one(s, r'MARKETING_VERSION: "[^"]+"', f'MARKETING_VERSION: "{version}"', "project.yml MARKETING_VERSION")
        s = replace_one(s, r'CFBundleShortVersionString: "[^"]+"', f'CFBundleShortVersionString: "{version}"', "project.yml CFBundleShortVersionString")
        s = replace_one(s, r"CURRENT_PROJECT_VERSION: [^\n]+", f"CURRENT_PROJECT_VERSION: {build_number}", "project.yml CURRENT_PROJECT_VERSION")
        s = replace_one(s, r'CFBundleVersion: "[^"]+"', f'CFBundleVersion: "{build_number}"', "project.yml CFBundleVersion")
        return s

    apply("ios/project.yml", transform_yml)

    def transform_plist(s: str, label: str) -> str:
        s = replace_one(
            s,
            r"(<key>CFBundleShortVersionString</key>\s*<string>)[^<]+(</string>)",
            r"\g<1>$(MARKETING_VERSION)\g<2>",
            f"{label} CFBundleShortVersionString",
        )
        s = replace_one(
            s,
            r"(<key>CFBundleVersion</key>\s*<string>)[^<]+(</string>)",
            r"\g<1>$(CURRENT_PROJECT_VERSION)\g<2>",
            f"{label} CFBundleVersion",
        )
        return s

    for plist in ("ios/Kemaolife/Info.plist", "ios/KemaolifeWidgets/Info.plist"):
        apply(plist, lambda s, label=plist: transform_plist(s, label))

    def transform_pbxproj(s: str) -> str:
        s, n1 = re.subn(r"MARKETING_VERSION = [^;]+;", f"MARKETING_VERSION = {version};", s)
        s, n2 = re.subn(r"CURRENT_PROJECT_VERSION = [^;]+;", f"CURRENT_PROJECT_VERSION = {build_number};", s)
        if n1 == 0 or n2 == 0:
            raise SystemExit("project.pbxproj 中未找到 MARKETING_VERSION / CURRENT_PROJECT_VERSION")
        return s

    apply("ios/Kemaolife.xcodeproj/project.pbxproj", transform_pbxproj)

    if mismatches:
        print("版本与 internal/version.Version 不一致，请运行 ./ios/scripts/sync-version.py：", file=sys.stderr)
        for item in mismatches:
            print(f"  - {item}", file=sys.stderr)
        sys.exit(1)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--version", default="", help="覆盖版本号（默认读 internal/version/version.go）")
    parser.add_argument("--build-number", type=int, default=0, help="覆盖 build number（默认由版本号派生）")
    parser.add_argument("--check", action="store_true", help="只校验不写文件")
    args = parser.parse_args()

    version_src = (ROOT / "internal/version/version.go").read_text(encoding="utf-8")
    m = re.search(r'^const Version\s*=\s*"([^"]+)"', version_src, re.M)
    if not m:
        raise SystemExit("无法从 internal/version/version.go 提取 Version")
    version = args.version or m.group(1)
    build_number = args.build_number or derive_build_number(version)
    sync_version(version, build_number, args.check)


if __name__ == "__main__":
    main()
