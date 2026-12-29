#!/bin/sh
# 在 macOS 上构建未签名 IPA（供自签安装或 Apple Silicon Mac 侧载）。
# 环境变量：VERSION / VERSION_CODE 可显式覆盖（CI 由 tag 注入），默认取源码版本常量派生。
set -eu
ROOT="$(CDPATH='' cd -- "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

PY="$(command -v python3 2>/dev/null || true)"
if [ -z "$PY" ] || ! "$PY" -c 'import sys' >/dev/null 2>&1; then
  PY="$(command -v python)"
fi

if [ -z "${VERSION:-}" ]; then
  VERSION="$(sed -n 's/^const Version[[:space:]]*=[[:space:]]*"\(.*\)"/\1/p' internal/version/version.go | head -n 1)"
fi
if [ -z "$VERSION" ]; then
  echo "无法从 internal/version/version.go 提取 Version" >&2
  exit 1
fi
if [ -z "${VERSION_CODE:-}" ]; then
  VERSION_CODE="$("$PY" -c 'v=[int(x) for x in "'"$VERSION"'".split(".")]; print(v[0]*10000+v[1]*100+v[2])')"
fi

# 让 project.yml / Info.plist / pbxproj 的版本字段与本次构建一致。
"$PY" ios/scripts/sync-version.py --version "$VERSION" --build-number "$VERSION_CODE"

# 无条件重编 XCFramework：避免本地已存在旧 xcframework 时打进过期 Go 逻辑。
./ios/scripts/bind.sh

"$PY" ios/scripts/generate-appicon.py
cd ios
xcodegen generate
DERIVED="$ROOT/ios/DerivedData"
rm -rf "$DERIVED"
xcodebuild \
  -project Kemaolife.xcodeproj \
  -scheme Kemaolife \
  -configuration Release \
  -destination 'generic/platform=iOS' \
  -derivedDataPath "$DERIVED" \
  MARKETING_VERSION="$VERSION" \
  CURRENT_PROJECT_VERSION="$VERSION_CODE" \
  CODE_SIGNING_ALLOWED=NO \
  CODE_SIGNING_REQUIRED=NO \
  CODE_SIGN_IDENTITY="" \
  DEVELOPMENT_TEAM="" \
  build
APP="$DERIVED/Build/Products/Release-iphoneos/Kemaolife.app"
if [ ! -d "$APP" ]; then
  echo "missing $APP" >&2
  exit 1
fi
STAGE="$ROOT/dist/ipa-stage"
rm -rf "$STAGE"
mkdir -p "$STAGE/Payload" "$ROOT/dist"
cp -R "$APP" "$STAGE/Payload/Kemaolife.app"
IPA="$ROOT/dist/kemaolife-mobile_${VERSION}_ios.ipa"
rm -f "$IPA"
# 统一用 Python 写 Unix 权限位，且不产生 __MACOSX / ._ 资源叉。
"$PY" "$ROOT/packaging/make_zip.py" "$IPA" "$STAGE" Payload
echo "$IPA"
