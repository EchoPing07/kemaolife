#!/bin/sh
# 构建 ad-hoc 签名的 科贸生活.app；加 --zip 时额外产出 darwin 分发 zip。
# 用法：GOARCH=arm64|amd64 COMMIT=<提交号> ./packaging/macos/build-local-app.sh [--zip]
set -eu

ROOT=$(CDPATH='' cd -- "$(dirname "$0")/../.." && pwd)
APP_NAME="科贸生活"
BUNDLE_ID="com.github.echoping07.kemaolife.desktop"
DIST="$ROOT/dist"
APP="$DIST/${APP_NAME}.app"
MACOS_DIR="$APP/Contents/MacOS"
RES_DIR="$APP/Contents/Resources"
BIN_NAME="kemaolife-desktop"
ICON_SRC="$ROOT/cmd/kemaolife-desktop/ui/assets/icon.png"
GOARCH="${GOARCH:-arm64}"
COMMIT="${COMMIT:-$(git -C "$ROOT" rev-parse HEAD 2>/dev/null || echo unknown)}"

ZIP_OUT=0
for arg in "$@"; do
	case "$arg" in
	--zip) ZIP_OUT=1 ;;
	-h|--help)
		echo "用法: $0 [--zip]（环境变量 GOARCH=arm64|amd64，COMMIT=<提交号>）"
		exit 0
		;;
	*)
		echo "未知参数: $arg" >&2
		exit 2
		;;
	esac
done

if [ "$GOARCH" != "arm64" ] && [ "$GOARCH" != "amd64" ]; then
	echo "GOARCH 只支持 arm64 或 amd64: $GOARCH" >&2
	exit 2
fi

VERSION=$(sed -n 's/^const Version[[:space:]]*=[[:space:]]*"\(.*\)"/\1/p' "$ROOT/internal/version/version.go")
if [ -z "$VERSION" ]; then
	echo "无法从 internal/version/version.go 提取 Version" >&2
	exit 1
fi

rm -rf "$APP"
mkdir -p "$MACOS_DIR" "$RES_DIR"

echo "building darwin/${GOARCH} with -tags=mygo_nowebview"
(
	cd "$ROOT"
	CGO_ENABLED=0 GOOS=darwin GOARCH="$GOARCH" \
		go build -trimpath -tags=mygo_nowebview \
		-ldflags "-s -w -X main.commit=${COMMIT}" \
		-o "$MACOS_DIR/$BIN_NAME" ./cmd/kemaolife-desktop
)
chmod 0755 "$MACOS_DIR/$BIN_NAME"

# .app 图标优先用 icns；本机缺 sips/iconutil 时回落 png（仅外观降级）。
ICON_FILE="icon.png"
cp "$ICON_SRC" "$RES_DIR/icon.png"
if command -v sips >/dev/null 2>&1 && command -v iconutil >/dev/null 2>&1; then
	ICON_TMP=$(mktemp -d)
	trap 'rm -rf "$ICON_TMP"' EXIT
	ICONSET="$ICON_TMP/icon.iconset"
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
	<key>CFBundleIconFile</key>
	<string>${ICON_FILE}</string>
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
</dict>
</plist>
EOF

# Apple Silicon 要求可执行文件带签名；无 codesign（如非 macOS 交叉构建）时跳过，
# 仅限 CI 交叉编译产物校验 Mach-O 结构，正式分发包在 macOS runner 上打包并签 ad-hoc。
if command -v codesign >/dev/null 2>&1; then
	codesign -s - --force --deep "$APP"
	codesign --verify --deep --strict "$APP"
	if command -v plutil >/dev/null 2>&1; then
		plutil -lint "$APP/Contents/Info.plist" >/dev/null
	fi
else
	echo "未找到 codesign，跳过 ad-hoc 签名（仅限非 macOS 交叉构建自测）" >&2
fi

if [ "$ZIP_OUT" -eq 1 ]; then
	ZIP="$DIST/kemaolife-desktop_${VERSION}_darwin_${GOARCH}.zip"
	PY="$(command -v python3 2>/dev/null || true)"
	if [ -z "$PY" ] || ! "$PY" -c 'import sys' >/dev/null 2>&1; then
		PY="$(command -v python)"
	fi
	rm -f "$ZIP"
	"$PY" "$ROOT/packaging/make_zip.py" "$ZIP" "$DIST" "$APP_NAME.app"
fi

echo "$APP"
