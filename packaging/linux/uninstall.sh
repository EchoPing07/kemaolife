#!/bin/sh
# 卸载当前用户的 Linux 桌面端。默认保留数据目录。
set -eu

PREFIX="${HOME}/.local"
BIN="$PREFIX/bin/kemaolife-desktop"
APP_DIR="$PREFIX/share/kemaolife-desktop"
ICON="$PREFIX/share/icons/hicolor/256x256/apps/kemaolife-desktop.png"
DESKTOP="$PREFIX/share/applications/kemaolife-desktop.desktop"
AUTOSTART_DIR="${XDG_CONFIG_HOME:-$HOME/.config}/autostart"
AUTOSTART="$AUTOSTART_DIR/kemaolife-desktop.desktop"
DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"
DATA_DIR="$DATA_HOME/Kemaolife"

KEEP=""
QUIET=0

for arg in "$@"; do
	case "$arg" in
	--keep-data) KEEP=keep ;;
	--remove-data) KEEP=remove ;;
	--quiet) QUIET=1 ;;
	-h|--help)
		echo "用法: $0 [--keep-data|--remove-data] [--quiet]"
		exit 0
		;;
	*)
		echo "未知参数: $arg" >&2
		exit 2
		;;
	esac
done

if command -v pkill >/dev/null 2>&1; then
	pkill -x kemaolife-desktop >/dev/null 2>&1 || true
	sleep 0.2
fi

rm -f "$BIN" "$ICON" "$DESKTOP" "$AUTOSTART"
rm -rf "$APP_DIR"

if command -v update-desktop-database >/dev/null 2>&1; then
	update-desktop-database "$PREFIX/share/applications" >/dev/null 2>&1 || true
fi

if [ -d "$DATA_DIR" ]; then
	if [ -z "$KEEP" ]; then
		if [ "$QUIET" -eq 1 ]; then
			KEEP=keep
		else
			printf "是否删除数据目录 %s ？其中含本机凭据与课表缓存。[y/N] " "$DATA_DIR"
			read -r ans || ans=""
			case "$ans" in
			y|Y|yes|YES) KEEP=remove ;;
			*) KEEP=keep ;;
			esac
		fi
	fi
	if [ "$KEEP" = remove ]; then
		rm -rf "$DATA_DIR"
		echo "已删除数据目录"
	else
		echo "已保留数据目录 $DATA_DIR"
	fi
fi

echo "已卸载科贸生活 Linux 桌面端"
