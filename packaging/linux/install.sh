#!/bin/sh
# 把 Linux 桌面端安装到当前用户目录。不写登录自启项。
set -eu

ROOT=$(CDPATH='' cd -- "$(dirname "$0")" && pwd)
BIN_SRC="$ROOT/kemaolife-desktop"
ICON_SRC="$ROOT/kemaolife-desktop.png"
DESKTOP_SRC="$ROOT/kemaolife-desktop.desktop"
UNINSTALL_SRC="$ROOT/uninstall.sh"

PREFIX="${HOME}/.local"
BIN_DIR="$PREFIX/bin"
APP_DIR="$PREFIX/share/kemaolife-desktop"
ICON_DIR="$PREFIX/share/icons/hicolor/256x256/apps"
DESKTOP_DIR="$PREFIX/share/applications"
LAUNCH=1

for arg in "$@"; do
	case "$arg" in
	--no-launch) LAUNCH=0 ;;
	-h|--help)
		echo "用法: $0 [--no-launch]"
		exit 0
		;;
	*)
		echo "未知参数: $arg" >&2
		exit 2
		;;
	esac
done

if [ ! -x "$BIN_SRC" ]; then
	echo "找不到可执行文件: $BIN_SRC" >&2
	exit 1
fi

if command -v pkill >/dev/null 2>&1; then
	pkill -x kemaolife-desktop >/dev/null 2>&1 || true
	sleep 0.2
fi

mkdir -p "$BIN_DIR" "$APP_DIR" "$ICON_DIR" "$DESKTOP_DIR"
install -m 0755 "$BIN_SRC" "$BIN_DIR/kemaolife-desktop"
if [ -f "$ICON_SRC" ]; then
	install -m 0644 "$ICON_SRC" "$ICON_DIR/kemaolife-desktop.png"
	install -m 0644 "$ICON_SRC" "$APP_DIR/kemaolife-desktop.png"
fi
if [ -f "$UNINSTALL_SRC" ]; then
	install -m 0755 "$UNINSTALL_SRC" "$APP_DIR/uninstall.sh"
fi
if [ -f "$ROOT/INSTALL.txt" ]; then
	install -m 0644 "$ROOT/INSTALL.txt" "$APP_DIR/INSTALL.txt"
fi
if [ -f "$ROOT/LICENSE" ]; then
	install -m 0644 "$ROOT/LICENSE" "$APP_DIR/LICENSE"
fi

if [ -f "$DESKTOP_SRC" ]; then
	sed "s|^Exec=.*|Exec=${BIN_DIR}/kemaolife-desktop|" "$DESKTOP_SRC" \
		> "$DESKTOP_DIR/kemaolife-desktop.desktop"
	chmod 0644 "$DESKTOP_DIR/kemaolife-desktop.desktop"
fi

if command -v update-desktop-database >/dev/null 2>&1; then
	update-desktop-database "$DESKTOP_DIR" >/dev/null 2>&1 || true
fi

echo "已安装到 $BIN_DIR/kemaolife-desktop"

if [ "$LAUNCH" -eq 1 ]; then
	"$BIN_DIR/kemaolife-desktop" >/dev/null 2>&1 &
fi
