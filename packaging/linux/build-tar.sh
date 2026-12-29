#!/bin/sh
# 构建 Linux 桌面端 tar.gz。默认本机架构；可用 GOARCH=amd64|arm64 覆盖。
set -eu

ROOT=$(CDPATH='' cd -- "$(dirname "$0")/../.." && pwd)
ARCH="${GOARCH:-$(go env GOARCH)}"
VERSION=$(sed -n 's/^const Version = "\(.*\)"/\1/p' "$ROOT/internal/version/version.go")
if [ -z "$VERSION" ]; then
	VERSION="0.0.0"
fi

DIST="$ROOT/dist"
STAGE="$DIST/linux-desktop-stage/${ARCH}"
OUT="$DIST/kemaolife-desktop_${VERSION}_linux_${ARCH}.tar.gz"

rm -rf "$STAGE"
mkdir -p "$STAGE"

COMMIT="${COMMIT:-$(git -C "$ROOT" rev-parse HEAD 2>/dev/null || echo unknown)}"

echo "building linux/${ARCH} with -tags=mygo_nowebview"
(
	cd "$ROOT"
	CGO_ENABLED=0 GOOS=linux GOARCH="$ARCH" \
		go build -trimpath -tags=mygo_nowebview \
		-ldflags "-s -w -X main.commit=${COMMIT}" \
		-o "$STAGE/kemaolife-desktop" ./cmd/kemaolife-desktop
)

cp "$ROOT/cmd/kemaolife-desktop/ui/assets/icon.png" "$STAGE/kemaolife-desktop.png"
cp "$ROOT/packaging/linux/install.sh" "$STAGE/install.sh"
cp "$ROOT/packaging/linux/uninstall.sh" "$STAGE/uninstall.sh"
cp "$ROOT/packaging/linux/kemaolife-desktop.desktop" "$STAGE/kemaolife-desktop.desktop"
cp "$ROOT/packaging/linux/INSTALL.txt" "$STAGE/INSTALL.txt"
cp "$ROOT/LICENSE" "$STAGE/LICENSE"
chmod 0755 "$STAGE/kemaolife-desktop" "$STAGE/install.sh" "$STAGE/uninstall.sh"

tar -C "$STAGE" -czf "$OUT" \
	kemaolife-desktop kemaolife-desktop.png kemaolife-desktop.desktop \
	install.sh uninstall.sh INSTALL.txt LICENSE

echo "$OUT"
