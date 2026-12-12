#!/bin/sh
# kemaolife CLI 交互式安装 / 更新 / 卸载脚本（Linux / macOS）
#
# 用法：
#   curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh
#   curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --yes
#   curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --update
#   curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --uninstall
#
# 常用环境变量（命令行参数优先级高于环境变量）：
#   KEMAOLIFE_VERSION      指定版本（例如 v0.7.3 或 0.7.3；默认 latest）
#   KEMAOLIFE_INSTALL_DIR  安装目录（默认沿用已有位置，未安装时 root 为 /usr/local/bin，普通用户为 ~/.local/bin）
#   KEMAOLIFE_MIRROR       GitHub 下载加速前缀（例如 https://mirror.example.com）
#   KEMAOLIFE_BASE_URL     自定义仓库根地址（高级/自建镜像，默认 https://github.com/EchoPing07/kemaolife）

set -eu

REPO_SLUG="EchoPing07/kemaolife"
DEFAULT_BASE_URL="https://github.com/${REPO_SLUG}"
BIN_NAME="kemaolife"
TMP_DIR=""
TTY_DEV=""
TTY_MODE="none"
EXISTING_BIN=""
EXISTING_DIR=""
EXISTING_VERSION=""

log() {
  printf '%s\n' "$*"
}

warn() {
  printf '警告: %s\n' "$*" >&2
}

die() {
  printf '错误: %s\n' "$*" >&2
  exit 1
}

cleanup() {
  if [ -n "${TMP_DIR}" ] && [ -d "${TMP_DIR}" ]; then
    rm -rf "${TMP_DIR}"
  fi
}

usage() {
  cat <<'EOF'
kemaolife CLI 安装 / 更新 / 卸载脚本（Linux / macOS）

在交互终端直接运行（含 curl ... | sh）会启动交互菜单；
传入动作参数或 -y/--yes，或在无交互终端（CI / 自动化）中会按非交互模式执行。

用法:
  install.sh [选项]

选项:
  -y, --yes              非交互模式：直接安装或更新到目标版本
  -u, --update           检查并更新到最新版本（已是最新则跳过）
  -f, --force            即使已是相同版本也强制重新下载安装
  -v, --version <版本>   安装或切换到指定版本（如 v0.7.3 或 0.7.3）
  -d, --dir <目录>       指定安装目录（未指定时沿用已有安装位置）
  -m, --mirror <前缀>    指定 GitHub 加速镜像前缀（将拼接在 GitHub URL 前）
      --uninstall        卸载已安装的 kemaolife 二进制（默认保留配置与缓存）
      --purge            配合 --uninstall 同时删除配置与缓存目录
  -h, --help             显示本帮助信息

环境变量:
  KEMAOLIFE_VERSION      同 --version
  KEMAOLIFE_INSTALL_DIR  同 --dir
  KEMAOLIFE_MIRROR       同 --mirror
  KEMAOLIFE_BASE_URL     替换仓库根地址（默认 https://github.com/EchoPing07/kemaolife）

示例:
  # 启动交互式菜单（安装 / 更新 / 切换版本 / 卸载）
  curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh

  # 非交互直接安装 / 更新
  curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --yes
  curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --update
  curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --version v0.7.3
  curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --uninstall
EOF
}

need_cmd() {
  command -v "$1" >/dev/null 2>&1
}

init_tty() {
  if [ "${KEMAOLIFE_INTERACTIVE:-}" = "0" ]; then
    TTY_MODE="none"
    return 0
  fi
  # 测试或特殊环境允许通过 KEMAOLIFE_INTERACTIVE=1 从 stdin 驱动交互菜单。
  if [ "${KEMAOLIFE_INTERACTIVE:-}" = "1" ]; then
    TTY_MODE="stdin"
    return 0
  fi
  if [ -r /dev/tty ] && [ -w /dev/tty ]; then
    if ( : </dev/tty ) 2>/dev/null; then
      TTY_DEV="/dev/tty"
      TTY_MODE="tty"
      return 0
    fi
  fi
  if [ -t 0 ] && [ -t 1 ]; then
    TTY_MODE="stdin"
    return 0
  fi
  TTY_MODE="none"
}

is_interactive_available() {
  [ "${TTY_MODE}" != "none" ]
}

# 读取一行用户输入，结果写入全局变量 REPLY。
prompt_read() {
  _prompt="$1"
  REPLY=""
  printf '%s' "${_prompt}"
  if [ "${TTY_MODE}" = "tty" ]; then
    IFS= read -r REPLY <"${TTY_DEV}" || return 1
  else
    IFS= read -r REPLY || return 1
  fi
  # 兼容终端可能带入的回车符。
  REPLY="$(printf '%s' "${REPLY}" | tr -d '\r')"
  return 0
}

confirm_yn() {
  _prompt="$1"
  _default="${2:-n}"
  if ! prompt_read "${_prompt}"; then
    REPLY=""
  fi
  if [ -z "${REPLY}" ]; then
    REPLY="${_default}"
  fi
  case "${REPLY}" in
    y|Y|yes|YES|Yes) return 0 ;;
    *) return 1 ;;
  esac
}

detect_downloader() {
  if need_cmd curl; then
    printf '%s' "curl"
  elif need_cmd wget; then
    printf '%s' "wget"
  else
    die "未找到 curl 或 wget，请先安装其中之一后重试。"
  fi
}

# 拼接加速镜像前缀：仅在配置了 KEMAOLIFE_MIRROR 时对默认 GitHub URL 做前缀拼接。
apply_mirror() {
  _url="$1"
  _mirror="$2"
  if [ -z "${_mirror}" ]; then
    printf '%s' "${_url}"
    return 0
  fi
  _mirror="${_mirror%/}"
  case "${_url}" in
    https://github.com/*)
      printf '%s/%s' "${_mirror}" "${_url}"
      ;;
    *)
      printf '%s' "${_url}"
      ;;
  esac
}

# 读取已安装二进制的版本号（形如 0.7.3），读取失败返回空串。
read_installed_version() {
  _bin="$1"
  if [ ! -x "${_bin}" ]; then
    return 0
  fi
  _ver_line="$("${_bin}" --version 2>/dev/null || true)"
  printf '%s' "${_ver_line}" | sed -nE 's/.*[^0-9]([0-9]+\.[0-9]+\.[0-9]+).*/\1/p' | head -n 1
}

detect_existing_install() {
  _explicit_dir="$1"
  EXISTING_BIN=""
  EXISTING_DIR=""
  EXISTING_VERSION=""

  if [ -n "${_explicit_dir}" ]; then
    if [ -f "${_explicit_dir}/${BIN_NAME}" ]; then
      EXISTING_BIN="${_explicit_dir}/${BIN_NAME}"
      EXISTING_DIR="${_explicit_dir}"
    fi
  else
    _found=""
    if [ -z "${KEMAOLIFE_IGNORE_PATH_EXISTING:-}" ]; then
      _found="$(command -v "${BIN_NAME}" 2>/dev/null || true)"
    fi
    if [ -n "${_found}" ] && [ -f "${_found}" ]; then
      EXISTING_BIN="${_found}"
      EXISTING_DIR="$(dirname "${_found}")"
    elif [ -f "${HOME}/.local/bin/${BIN_NAME}" ]; then
      EXISTING_BIN="${HOME}/.local/bin/${BIN_NAME}"
      EXISTING_DIR="${HOME}/.local/bin"
    elif [ -f "/usr/local/bin/${BIN_NAME}" ]; then
      EXISTING_BIN="/usr/local/bin/${BIN_NAME}"
      EXISTING_DIR="/usr/local/bin"
    fi
  fi

  if [ -n "${EXISTING_BIN}" ]; then
    EXISTING_VERSION="$(read_installed_version "${EXISTING_BIN}")"
  fi
}

default_install_dir() {
  if [ -n "${EXISTING_DIR}" ]; then
    printf '%s' "${EXISTING_DIR}"
    return 0
  fi
  # root 用户默认装到 /usr/local/bin（通常已在 PATH 中），普通用户装到 ~/.local/bin（免 sudo）。
  if need_cmd id && [ "$(id -u 2>/dev/null || printf '1')" = "0" ] && [ -d "/usr/local/bin" ] && [ -w "/usr/local/bin" ]; then
    printf '%s' "/usr/local/bin"
    return 0
  fi
  printf '%s' "${HOME}/.local/bin"
}

# 通过 HTTP 重定向解析 /releases/latest 对应的真实 tag，避开 GitHub REST API 限流且无需 jq。
resolve_latest_tag() {
  _downloader="$1"
  _latest_url="$2"
  _effective=""
  _attempt=1
  _max_attempts="${KEMAOLIFE_RETRIES:-3}"

  while [ "${_attempt}" -le "${_max_attempts}" ]; do
    _effective=""
    if [ "${_downloader}" = "curl" ]; then
      case "${_latest_url}" in
        https://*)
          _effective="$(curl -fsSL --proto '=https' --tlsv1.2 --connect-timeout 15 -o /dev/null -w '%{url_effective}' "${_latest_url}" 2>/dev/null)" || _effective=""
          ;;
        *)
          _effective="$(curl -fsSL --connect-timeout 15 -o /dev/null -w '%{url_effective}' "${_latest_url}" 2>/dev/null)" || _effective=""
          ;;
      esac
    else
      _wget_out="$(wget --timeout=15 --max-redirect=10 --spider -S "${_latest_url}" 2>&1)" || _wget_out=""
      _effective="$(printf '%s\n' "${_wget_out}" | sed -nE 's|.*(/releases/tag/v[0-9]+\.[0-9]+\.[0-9]+).*|\1|p' | tail -n 1)"
    fi

    _tag="$(printf '%s' "${_effective}" | sed -nE 's|.*/releases/tag/(v[0-9]+\.[0-9]+\.[0-9]+).*|\1|p')"
    if [ -n "${_tag}" ]; then
      printf '%s' "${_tag}"
      return 0
    fi

    if [ "${_attempt}" -lt "${_max_attempts}" ]; then
      warn "获取最新版本失败，正在重试（第 $((_attempt + 1))/${_max_attempts} 次）..."
      sleep 1
    fi
    _attempt=$((_attempt + 1))
  done

  die "无法获取最新版本信息：${_latest_url}。请检查网络，或通过 --mirror / KEMAOLIFE_MIRROR 配置镜像（也可用 --version 指定版本）。"
}

normalize_tag() {
  _raw="$1"
  case "${_raw}" in
    v*) _ver="${_raw#v}" ;;
    *)  _ver="${_raw}" ;;
  esac
  # 严格校验版本号字符集，防止路径穿越或非预期 URL 拼接。
  if ! printf '%s' "${_ver}" | grep -Eq '^[0-9]+\.[0-9]+\.[0-9]+$'; then
    die "版本号格式无效：${_raw}（期望形如 v0.7.3 或 0.7.3）。"
  fi
  printf 'v%s' "${_ver}"
}

download_file() {
  _downloader="$1"
  _url="$2"
  _dest="$3"
  _attempt=1
  _max_attempts="${KEMAOLIFE_RETRIES:-3}"

  while [ "${_attempt}" -le "${_max_attempts}" ]; do
    _ok=0
    if [ "${_downloader}" = "curl" ]; then
      case "${_url}" in
        https://*)
          if curl -fsSL --proto '=https' --tlsv1.2 --connect-timeout 15 -o "${_dest}" "${_url}"; then
            _ok=1
          fi
          ;;
        *)
          if curl -fsSL --connect-timeout 15 -o "${_dest}" "${_url}"; then
            _ok=1
          fi
          ;;
      esac
    else
      if wget --timeout=15 -q -O "${_dest}" "${_url}"; then
        _ok=1
      fi
    fi

    if [ "${_ok}" -eq 1 ]; then
      return 0
    fi
    rm -f "${_dest}"
    if [ "${_attempt}" -lt "${_max_attempts}" ]; then
      warn "下载中断，正在重试（第 $((_attempt + 1))/${_max_attempts} 次）..."
      sleep 1
    fi
    _attempt=$((_attempt + 1))
  done

  die "下载失败：${_url}。请检查网络或尝试通过 --mirror / KEMAOLIFE_MIRROR 使用镜像。"
}

detect_os() {
  _raw="${KEMAOLIFE_OS:-$(uname -s 2>/dev/null || printf 'unknown')}"
  case "${_raw}" in
    Linux|linux)
      printf '%s' "linux"
      ;;
    Darwin|darwin)
      printf '%s' "darwin"
      ;;
    MINGW*|MSYS*|CYGWIN*|Windows_NT|windows)
      die "Windows 暂不提供 CLI。桌面端请前往 https://github.com/${REPO_SLUG}/releases 下载 Windows 便携 zip 并运行 install.bat。"
      ;;
    *)
      die "不支持的操作系统：${_raw}（CLI 仅支持 Linux 与 macOS）。"
      ;;
  esac
}

detect_arch() {
  _os="$1"
  _raw="${KEMAOLIFE_ARCH:-$(uname -m 2>/dev/null || printf 'unknown')}"

  # Apple Silicon 在 Rosetta 2 终端下 uname -m 会报 x86_64，优先安装原生 arm64。
  if [ -z "${KEMAOLIFE_ARCH:-}" ] && [ "${_os}" = "darwin" ] && [ "${_raw}" = "x86_64" ]; then
    if need_cmd sysctl && [ "$(sysctl -n sysctl.proc_translated 2>/dev/null || printf '0')" = "1" ]; then
      warn "检测到 Rosetta 2 转译环境，将安装 Apple Silicon 原生 arm64 版本。"
      _raw="arm64"
    fi
  fi

  case "${_raw}" in
    x86_64|amd64|x64)
      printf '%s' "amd64"
      ;;
    aarch64|arm64)
      printf '%s' "arm64"
      ;;
    armv7l|armv7*)
      if [ "${_os}" = "linux" ]; then
        printf '%s' "armv7"
      else
        die "macOS 不支持架构：${_raw}。"
      fi
      ;;
    *)
      die "不支持的 CPU 架构：${_raw}（Linux 支持 amd64/arm64/armv7，macOS 支持 amd64/arm64；其他平台请用 go build ./cmd/kemaolife 源码构建）。"
      ;;
  esac
}

sha256_file() {
  _file="$1"
  if need_cmd sha256sum; then
    sha256sum "${_file}" | awk '{print tolower($1)}'
  elif need_cmd shasum; then
    shasum -a 256 "${_file}" | awk '{print tolower($1)}'
  elif need_cmd openssl; then
    openssl dgst -sha256 "${_file}" | awk '{print tolower($NF)}'
  else
    die "未找到 sha256sum、shasum 或 openssl，无法校验安装包完整性。"
  fi
}

find_checksum_entry() {
  _fce_target="$1"
  _fce_sums="$2"
  awk -v target="${_fce_target}" '
    {
      name = $2
      sub(/^\*/, "", name)
      if (name == target) {
        print tolower($1)
        exit 0
      }
    }
  ' "${_fce_sums}"
}

verify_checksum() {
  _archive="$1"
  _asset_name="$2"
  _sums_file="$3"

  _expected="$(find_checksum_entry "${_asset_name}" "${_sums_file}")"

  if [ -z "${_expected}" ]; then
    die "SHA256SUMS 中未找到 ${_asset_name} 的校验记录，已中止安装。"
  fi
  if ! printf '%s' "${_expected}" | grep -Eq '^[0-9a-f]{64}$'; then
    die "SHA256SUMS 中的校验和格式异常，已中止安装。"
  fi

  _actual="$(sha256_file "${_archive}")"
  if [ "${_actual}" != "${_expected}" ]; then
    die "SHA256 校验失败！期望 ${_expected}，实际 ${_actual}，已中止安装。"
  fi
}

print_path_hint() {
  _dir="$1"
  case ":${PATH:-}:" in
    *":${_dir}:"*)
      return 0
      ;;
  esac

  log ""
  log "提示: ${_dir} 尚未加入当前 PATH。"
  _shell_name="$(basename "${SHELL:-sh}")"
  case "${_shell_name}" in
    zsh)
      log "  执行以下命令将其加入 ~/.zshrc："
      log "    echo 'export PATH=\"${_dir}:\$PATH\"' >> ~/.zshrc && source ~/.zshrc"
      ;;
    bash)
      log "  执行以下命令将其加入 ~/.bashrc："
      log "    echo 'export PATH=\"${_dir}:\$PATH\"' >> ~/.bashrc && source ~/.bashrc"
      ;;
    fish)
      log "  执行以下命令将其加入 fish PATH："
      log "    fish_add_path \"${_dir}\""
      ;;
    *)
      log "  请将以下内容加入你的 shell 启动文件："
      log "    export PATH=\"${_dir}:\$PATH\""
      ;;
  esac
}

warn_if_shadowed() {
  _installed_path="$1"
  _in_path="$(command -v "${BIN_NAME}" 2>/dev/null || true)"
  if [ -n "${_in_path}" ] && [ "${_in_path}" != "${_installed_path}" ]; then
    warn "当前 PATH 中优先命中了另一份二进制：${_in_path}（与本次安装的 ${_installed_path} 不同），请检查 PATH 或清理旧文件。"
  fi
}

config_dir_path() {
  printf '%s/kemaolife' "${XDG_CONFIG_HOME:-${HOME}/.config}"
}

cache_dir_path() {
  printf '%s/kemaolife' "${XDG_CACHE_HOME:-${HOME}/.cache}"
}

do_uninstall() {
  _dir="$1"
  _purge="$2"
  _target="${_dir}/${BIN_NAME}"
  if [ -f "${_target}" ]; then
    rm -f "${_target}" || die "无法删除 ${_target}，请检查目录权限。"
    log "已卸载：${_target}"
  else
    log "未找到已安装的二进制：${_target}"
  fi

  _cfg="$(config_dir_path)"
  _cache="$(cache_dir_path)"
  if [ "${_purge}" -eq 1 ]; then
    rm -rf "${_cfg}" "${_cache}"
    log "已清理配置与缓存目录：${_cfg}、${_cache}"
  else
    log "配置与缓存已保留（如需彻底清除，可手动删除 ${_cfg} 与 ${_cache}，或加 --purge）。"
  fi
}

do_install() {
  _os="$1"
  _arch="$2"
  _downloader="$3"
  _version_input="$4"
  _install_dir="$5"
  _mirror="$6"
  _base_url="$7"
  _skip_if_same="$8"
  _ask_reinstall="$9"

  if [ "${_version_input}" = "latest" ] || [ -z "${_version_input}" ]; then
    _latest_url="$(apply_mirror "${_base_url}/releases/latest" "${_mirror}")"
    log "正在检查最新版本..."
    _tag="$(resolve_latest_tag "${_downloader}" "${_latest_url}")"
  else
    _tag="$(normalize_tag "${_version_input}")"
  fi
  _version="${_tag#v}"

  # 检查目标目录是否已是相同版本。
  _target_bin="${_install_dir}/${BIN_NAME}"
  _cur_ver=""
  if [ -f "${_target_bin}" ]; then
    _cur_ver="$(read_installed_version "${_target_bin}")"
  fi

  if [ -n "${_cur_ver}" ] && [ "${_cur_ver}" = "${_version}" ]; then
    if [ "${_skip_if_same}" -eq 1 ]; then
      log "当前已是目标版本 v${_version}（${_target_bin}），无需更新。"
      return 0
    fi
    if [ "${_ask_reinstall}" -eq 1 ]; then
      if ! confirm_yn "当前已是最新版本 v${_version}（${_target_bin}），是否强制重装？[y/N]: " "n"; then
        log "已跳过重装。"
        return 0
      fi
    fi
  elif [ -n "${_cur_ver}" ]; then
    log "准备将 ${_target_bin} 从 v${_cur_ver} 更新为 ${_tag}..."
  fi

  _cli_asset_name="${BIN_NAME}-cli_${_version}_${_os}_${_arch}.tar.gz"
  _legacy_asset_name="${BIN_NAME}_${_version}_${_os}_${_arch}.tar.gz"
  _sums_url="$(apply_mirror "${_base_url}/releases/download/${_tag}/SHA256SUMS" "${_mirror}")"

  TMP_DIR="$(mktemp -d 2>/dev/null || mktemp -d -t kemaolife-install)"

  log "正在获取校验清单 SHA256SUMS（${_tag}）..."
  download_file "${_downloader}" "${_sums_url}" "${TMP_DIR}/SHA256SUMS"

  if [ -n "$(find_checksum_entry "${_cli_asset_name}" "${TMP_DIR}/SHA256SUMS")" ]; then
    _asset_name="${_cli_asset_name}"
  elif [ -n "$(find_checksum_entry "${_legacy_asset_name}" "${TMP_DIR}/SHA256SUMS")" ]; then
    # v0.8.0 及更早版本的 CLI 包名未带 -cli 前缀，按 SHA256SUMS 自动兼容。
    _asset_name="${_legacy_asset_name}"
  else
    die "SHA256SUMS 中未找到 ${_cli_asset_name} 的校验记录，已中止安装。"
  fi

  _archive_url="$(apply_mirror "${_base_url}/releases/download/${_tag}/${_asset_name}" "${_mirror}")"

  log "正在下载 ${_asset_name}（${_tag}，${_os}/${_arch}）..."
  download_file "${_downloader}" "${_archive_url}" "${TMP_DIR}/${_asset_name}"

  log "正在校验 SHA256..."
  verify_checksum "${TMP_DIR}/${_asset_name}" "${_asset_name}" "${TMP_DIR}/SHA256SUMS"

  mkdir -p "${TMP_DIR}/extract"
  tar -xzf "${TMP_DIR}/${_asset_name}" -C "${TMP_DIR}/extract" \
    || die "解压 ${_asset_name} 失败。"
  if [ ! -f "${TMP_DIR}/extract/${BIN_NAME}" ]; then
    die "压缩包内缺少 ${BIN_NAME} 二进制。"
  fi

  mkdir -p "${_install_dir}" 2>/dev/null \
    || die "无法创建安装目录：${_install_dir}（权限不足时可换用 --dir ~/.local/bin 或使用 sudo）。"

  # 写入同目录临时文件再 mv 原子替换，避免覆盖正在运行的二进制失败。
  _stage_bin="${_install_dir}/.${BIN_NAME}.tmp.$$"
  cp "${TMP_DIR}/extract/${BIN_NAME}" "${_stage_bin}" \
    || die "无法写入安装目录：${_install_dir}（请检查目录权限）。"
  chmod 0755 "${_stage_bin}"
  mv -f "${_stage_bin}" "${_target_bin}" \
    || { rm -f "${_stage_bin}"; die "无法替换 ${_target_bin}。"; }

  rm -rf "${TMP_DIR}"
  TMP_DIR=""

  if [ "${_os}" = "darwin" ]; then
    if need_cmd xattr && xattr -p com.apple.quarantine "${_target_bin}" >/dev/null 2>&1; then
      xattr -d com.apple.quarantine "${_target_bin}" 2>/dev/null || true
    fi
    warn "macOS 预编译包未经 Apple 签名/公证且未经过实机测试，按试验性支持使用（详见 docs/cli.md §6）。"
  fi

  log ""
  if [ -n "${_cur_ver}" ] && [ "${_cur_ver}" != "${_version}" ]; then
    log "更新完成：${_target_bin}（v${_cur_ver} -> v${_version}）"
  else
    log "安装完成：${_target_bin}"
  fi
  if [ -z "${KEMAOLIFE_OS:-}" ] && [ -z "${KEMAOLIFE_ARCH:-}" ]; then
    if _ver_out="$("${_target_bin}" --version 2>/dev/null)"; then
      log "版本：${_ver_out}"
    fi
  fi

  print_path_hint "${_install_dir}"
  warn_if_shadowed "${_target_bin}"

  if [ -z "${_cur_ver}" ]; then
    log ""
    log "下一步："
    log "  kemaolife config init          # 交互录入学号与教务密码（0600）"
    log "  kemaolife --json timetable     # 查询今日课表"
    log "  kemaolife --json electricity   # 查询宿舍电费与每日用量"
  fi
}

run_interactive_menu() {
  _os="$1"
  _arch="$2"
  _downloader="$3"
  _default_dir="$4"
  _default_mirror="$5"
  _base_url="$6"

  log ""
  log "========================================"
  log "  科贸生活 · kemaolife CLI 管理脚本"
  log "========================================"
  log "  系统架构：${_os} / ${_arch}"
  if [ -n "${EXISTING_BIN}" ]; then
    if [ -n "${EXISTING_VERSION}" ]; then
      log "  当前状态：已安装 v${EXISTING_VERSION}（${EXISTING_BIN}）"
    else
      log "  当前状态：已安装（${EXISTING_BIN}）"
    fi
  else
    log "  当前状态：未安装"
  fi
  log "  目标目录：${_default_dir}"
  if [ -n "${_default_mirror}" ]; then
    log "  当前镜像：${_default_mirror}"
  fi
  log "----------------------------------------"
  if [ -n "${EXISTING_BIN}" ]; then
    log "  1) 更新到最新版本"
    log "  2) 切换 / 重装指定版本"
    log "  3) 卸载 kemaolife"
  else
    log "  1) 安装最新版本"
    log "  2) 安装指定版本"
    log "  3) 卸载 kemaolife"
  fi
  log "  0) 退出"
  log "----------------------------------------"

  if ! prompt_read "请选择操作 [1]: "; then
    log ""
    log "已取消。"
    return 0
  fi
  _choice="${REPLY:-1}"

  case "${_choice}" in
    1)
      _dir="${_default_dir}"
      if prompt_read "安装目录 [${_default_dir}]（直接回车确认）: " && [ -n "${REPLY}" ]; then
        _dir="${REPLY}"
      fi
      _mirror="${_default_mirror}"
      if [ -z "${_mirror}" ]; then
        if prompt_read "GitHub 加速镜像前缀（直接回车直连 GitHub）: " && [ -n "${REPLY}" ]; then
          _mirror="${REPLY}"
        fi
      fi
      log ""
      do_install "${_os}" "${_arch}" "${_downloader}" "latest" "${_dir}" "${_mirror}" "${_base_url}" 0 1
      ;;
    2)
      if ! prompt_read "请输入目标版本号（如 v0.7.3 或 0.7.2）: " || [ -z "${REPLY}" ]; then
        die "未输入版本号，已取消。"
      fi
      _ver="${REPLY}"
      _dir="${_default_dir}"
      if prompt_read "安装目录 [${_default_dir}]（直接回车确认）: " && [ -n "${REPLY}" ]; then
        _dir="${REPLY}"
      fi
      _mirror="${_default_mirror}"
      if [ -z "${_mirror}" ]; then
        if prompt_read "GitHub 加速镜像前缀（直接回车直连 GitHub）: " && [ -n "${REPLY}" ]; then
          _mirror="${REPLY}"
        fi
      fi
      log ""
      do_install "${_os}" "${_arch}" "${_downloader}" "${_ver}" "${_dir}" "${_mirror}" "${_base_url}" 0 0
      ;;
    3)
      _dir="${_default_dir}"
      if [ -z "${EXISTING_BIN}" ]; then
        if prompt_read "卸载目录 [${_default_dir}]（直接回车确认）: " && [ -n "${REPLY}" ]; then
          _dir="${REPLY}"
        fi
      fi
      _target="${_dir}/${BIN_NAME}"
      if ! confirm_yn "确认卸载 ${_target}？[y/N]: " "n"; then
        log "已取消卸载。"
        return 0
      fi
      _purge=0
      _cfg="$(config_dir_path)"
      _cache="$(cache_dir_path)"
      if [ -d "${_cfg}" ] || [ -d "${_cache}" ]; then
        if confirm_yn "是否同时删除配置与缓存（${_cfg}、${_cache}）？[y/N]: " "n"; then
          _purge=1
        fi
      fi
      log ""
      do_uninstall "${_dir}" "${_purge}"
      ;;
    0|q|Q)
      log "已退出。"
      ;;
    *)
      die "无效选项：${_choice}。"
      ;;
  esac
}

main() {
  VERSION_INPUT="${KEMAOLIFE_VERSION:-}"
  EXPLICIT_DIR="${KEMAOLIFE_INSTALL_DIR:-}"
  MIRROR="${KEMAOLIFE_MIRROR:-}"
  BASE_URL="${KEMAOLIFE_BASE_URL:-${DEFAULT_BASE_URL}}"
  BASE_URL="${BASE_URL%/}"

  ACTION=""
  YES_MODE=0
  FORCE=0
  PURGE=0
  EXPLICIT_ACTION=0

  if [ -n "${VERSION_INPUT}" ]; then
    EXPLICIT_ACTION=1
  fi

  while [ "$#" -gt 0 ]; do
    case "$1" in
      -y|--yes)
        YES_MODE=1
        EXPLICIT_ACTION=1
        shift
        ;;
      -u|--update)
        ACTION="update"
        EXPLICIT_ACTION=1
        shift
        ;;
      -f|--force)
        FORCE=1
        shift
        ;;
      -v|--version)
        [ "$#" -ge 2 ] || die "$1 需要指定版本号参数。"
        VERSION_INPUT="$2"
        EXPLICIT_ACTION=1
        shift 2
        ;;
      --version=*)
        VERSION_INPUT="${1#*=}"
        EXPLICIT_ACTION=1
        shift
        ;;
      -d|--dir)
        [ "$#" -ge 2 ] || die "$1 需要指定目录参数。"
        EXPLICIT_DIR="$2"
        shift 2
        ;;
      --dir=*)
        EXPLICIT_DIR="${1#*=}"
        shift
        ;;
      -m|--mirror)
        [ "$#" -ge 2 ] || die "$1 需要指定镜像前缀参数。"
        MIRROR="$2"
        shift 2
        ;;
      --mirror=*)
        MIRROR="${1#*=}"
        shift
        ;;
      --uninstall)
        ACTION="uninstall"
        EXPLICIT_ACTION=1
        shift
        ;;
      --purge)
        PURGE=1
        shift
        ;;
      -h|--help)
        usage
        exit 0
        ;;
      *)
        die "未知参数：$1（使用 --help 查看用法）。"
        ;;
    esac
  done

  trap cleanup EXIT
  trap 'cleanup; exit 130' INT
  trap 'cleanup; exit 143' TERM

  detect_existing_install "${EXPLICIT_DIR}"
  if [ -n "${EXPLICIT_DIR}" ]; then
    INSTALL_DIR="${EXPLICIT_DIR}"
  else
    INSTALL_DIR="$(default_install_dir)"
  fi

  if [ "${ACTION}" = "uninstall" ]; then
    do_uninstall "${INSTALL_DIR}" "${PURGE}"
    exit 0
  fi

  need_cmd tar || die "未找到 tar，无法解压安装包。"
  need_cmd awk || die "未找到 awk，无法解析校验和文件。"
  DOWNLOADER="$(detect_downloader)"
  OS="$(detect_os)"
  ARCH="$(detect_arch "${OS}")"

  init_tty
  if [ "${EXPLICIT_ACTION}" -eq 0 ] && [ "${YES_MODE}" -eq 0 ] && is_interactive_available; then
    run_interactive_menu "${OS}" "${ARCH}" "${DOWNLOADER}" "${INSTALL_DIR}" "${MIRROR}" "${BASE_URL}"
    exit 0
  fi

  _skip_same=0
  if [ "${ACTION}" = "update" ] && [ "${FORCE}" -eq 0 ]; then
    _skip_same=1
  fi
  do_install "${OS}" "${ARCH}" "${DOWNLOADER}" "${VERSION_INPUT:-latest}" "${INSTALL_DIR}" "${MIRROR}" "${BASE_URL}" "${_skip_same}" 0
}

main "$@"
