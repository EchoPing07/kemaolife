#!/bin/sh
set -eu
ROOT="$(CDPATH= cd -- "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"
export PATH="$PATH:$(go env GOPATH)/bin"
MOBILE_VERSION="$(go list -m -f '{{.Version}}' golang.org/x/mobile)"
if ! command -v gomobile >/dev/null 2>&1; then
  go install "golang.org/x/mobile/cmd/gomobile@${MOBILE_VERSION}"
  go install "golang.org/x/mobile/cmd/gobind@${MOBILE_VERSION}"
fi
mkdir -p ios/Frameworks
gomobile bind -target=ios,iossimulator -iosversion 17.0 \
  -o ios/Frameworks/Kemaolife.xcframework ./cmd/kemaolife-mobile
