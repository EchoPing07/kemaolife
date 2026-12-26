#!/bin/sh
# 构建未签名（仅 ad-hoc）的本地开发用 科贸生活.app。
set -eu

ROOT=$(CDPATH= cd -- "$(dirname "$0")/../.." && pwd)
APP_NAME="科贸生活"
BUNDLE_ID="com.github.echoping07.kemaolife.desktop"
DIST="$ROOT/dist"
APP="$DIST/${APP_NAME}.app"
MACOS_DIR="$APP/Contents/MacOS"
RES_DIR="$APP/Contents/Resources"
BIN_NAME="kemaolife-desktop"
ICON_SRC="$ROOT/cmd/kemaolife-desktop/ui/assets/icon.png"
VERSION=$(sed -n 's/^const Version = "\(.*\)"/\1/p' "$ROOT/internal/version/version.go")
if [ -z "$VERSION" ]; then
	VERSION="0.0.0"
fi

mkdir -p "$MACOS_DIR" "$RES_DIR"

echo "building darwin/${GOARCH:-arm64} with -tags=mygo_nowebview"
(
	cd "$ROOT"
	CGO_ENABLED=0 GOOS=darwin GOARCH="${GOARCH:-arm64}" \
		go build -tags=mygo_nowebview -o "$MACOS_DIR/$BIN_NAME" ./cmd/kemaolife-desktop
)

if [ -f "$ICON_SRC" ]; then
	cp "$ICON_SRC" "$RES_DIR/icon.png"
	ICON_FILE="icon.png"
	if command -v sips >/dev/null 2>&1 && command -v iconutil >/dev/null 2>&1; then
		ICONSET=$(mktemp -d)/icon.iconset
		mkdir -p "$ICONSET"
		sips -z 16 16 "$ICON_SRC" --out "$ICONSET/icon_16x16.png" >/dev/null
		sips -z 32 32 "$ICON_SRC" --out "$ICONSET/icon_16x16@2x.png" >/dev/null
		sips -z 32 32 "$ICON_SRC" --out "$ICONSET/icon_32x32.png" >/dev/null
		sips -z 64 64 "$ICON_SRC" --out "$ICONSET/icon_32x32@2x.png" >/dev/null
		sips -z 128 128 "$ICON_SRC" --out "$ICONSET/icon_128x128.png" >/dev/null
		sips -z 256 256 "$ICON_SRC" --out "$ICONSET/icon_128x128@2x.png" >/dev/null
		sips -z 256 256 "$ICON_SRC" --out "$ICONSET/icon_256x256.png" >/dev/null
		sips -z 512 512 "$ICON_SRC" --out "$ICONSET/icon_256x256@2x.png" >/dev/null
		sips -z 512 512 "$ICON_SRC" --out "$ICONSET/icon_512x512.png" >/dev/null
		sips -z 1024 1024 "$ICON_SRC" --out "$ICONSET/icon_512x512@2x.png" >/dev/null
		if iconutil -c icns "$ICONSET" -o "$RES_DIR/icon.icns"; then
			ICON_FILE="icon.icns"
		fi
		rm -rf "$(dirname "$ICONSET")"
	fi
else
	ICON_FILE=""
fi

cat > "$APP/Contents/Info.plist" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
	<key>CFBundleDevelopmentRegion</key>
	<string>zh_CN</string>
	<key>CFBundleDisplayName</key>
	<string>${APP_NAME}</string>
	<key>CFBundleExecutable</key>
	<string>${BIN_NAME}</string>
	<key>CFBundleIdentifier</key>
	<string>${BUNDLE_ID}</string>
	<key>CFBundleInfoDictionaryVersion</key>
	<string>6.0</string>
	<key>CFBundleName</key>
	<string>${APP_NAME}</string>
	<key>CFBundlePackageType</key>
	<string>APPL</string>
	<key>CFBundleShortVersionString</key>
	<string>${VERSION}</string>
	<key>CFBundleVersion</key>
	<string>${VERSION}</string>
	<key>LSMinimumSystemVersion</key>
	<string>13.0</string>
	<key>NSHighResolutionCapable</key>
	<true/>
	<key>NSPrincipalClass</key>
	<string>NSApplication</string>
EOF

if [ -n "$ICON_FILE" ]; then
	cat >> "$APP/Contents/Info.plist" <<EOF
	<key>CFBundleIconFile</key>
	<string>${ICON_FILE}</string>
EOF
fi

cat >> "$APP/Contents/Info.plist" <<EOF
</dict>
</plist>
EOF

# Apple Silicon 需要至少 ad-hoc 签名才能启动本地 .app。
codesign -s - --force --deep "$APP"

echo "$APP"
