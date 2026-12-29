#!/bin/sh
set -eu
ROOT="$(CDPATH='' cd -- "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"
GOPATH_BIN="$(go env GOPATH)/bin"
# 放在 PATH 最前，确保 gomobile 调起的是本次安装的 gobind，而非旧版本残留。
export PATH="$GOPATH_BIN:$PATH"
MOBILE_VERSION="$(go list -m -f '{{.Version}}' golang.org/x/mobile)"
for tool in gomobile gobind; do
  if [ ! -x "$GOPATH_BIN/$tool" ] || [ "${FORCE_GOMOBILE_INSTALL:-0}" = "1" ]; then
    go install "golang.org/x/mobile/cmd/${tool}@${MOBILE_VERSION}"
  fi
done
mkdir -p ios/Frameworks
# 强制重建 XCFramework，避免复用修改 Go 代码前的旧框架。
rm -rf ios/Frameworks/Kemaolife.xcframework
gomobile bind -target=ios,iossimulator -iosversion 17.0 \
  -o ios/Frameworks/Kemaolife.xcframework ./cmd/kemaolife-mobile
