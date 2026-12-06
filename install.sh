#!/bin/sh
# kemaolife CLI 一键安装脚本（Linux / macOS）
#
# 用法：
#   curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh
#   curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --version v0.7.3
#
# 常用环境变量（命令行参数优先级高于环境变量）：
#   KEMAOLIFE_VERSION      指定版本（例如 v0.7.3 或 0.7.3；默认 latest）
#   KEMAOLIFE_INSTALL_DIR  安装目录（默认 ~/.local/bin）
#   KEMAOLIFE_MIRROR       GitHub 下载加速前缀（例如 https://mirror.example.com）
#   KEMAOLIFE_BASE_URL     自定义仓库根地址（高级/自建镜像，默认 https://github.com/EchoPing07/kemaolife）

set -eu

REPO_SLUG="EchoPing07/kemaolife"
DEFAULT_BASE_URL="https://github.com/${REPO_SLUG}"
BIN_NAME="kemaolife"
TMP_DIR=""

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
kemaolife CLI 安装脚本（Linux / macOS）

用法:
  install.sh [选项]

选项:
  -v, --version <版本>   安装指定版本（如 v0.7.3 或 0.7.3；默认 latest）
  -d, --dir <目录>       指定安装目录（默认 ~/.local/bin）
  -m, --mirror <前缀>    指定 GitHub 加速镜像前缀（将拼接在 GitHub URL 前）
      --uninstall        卸载已安装的 kemaolife 二进制（保留配置与缓存）
  -h, --help             显示本帮助信息

环境变量:
  KEMAOLIFE_VERSION      同 --version
  KEMAOLIFE_INSTALL_DIR  同 --dir
  KEMAOLIFE_MIRROR       同 --mirror
  KEMAOLIFE_BASE_URL     替换仓库根地址（默认 https://github.com/EchoPing07/kemaolife）

示例:
  curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh
  curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh -s -- --version v0.7.3
  curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | KEMAOLIFE_MIRROR=https://mirror.example.com sh
EOF
}

need_cmd() {
  command -v "$1" >/dev/null 2>&1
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

# 通过 HTTP 重定向解析 /releases/latest 对应的真实 tag，避开 GitHub REST API 限流且无需 jq。
resolve_latest_tag() {
  _downloader="$1"
  _latest_url="$2"
  _effective=""

  if [ "${_downloader}" = "curl" ]; then
    case "${_latest_url}" in
      https://*)
        _effective="$(curl -fsSL --proto '=https' --tlsv1.2 -o /dev/null -w '%{url_effective}' "${_latest_url}")" \
          || die "无法获取最新版本信息：${_latest_url}。请检查网络，或通过 --mirror / KEMAOLIFE_MIRROR 配置镜像。"
        ;;
      *)
        _effective="$(curl -fsSL -o /dev/null -w '%{url_effective}' "${_latest_url}")" \
          || die "无法获取最新版本信息：${_latest_url}。"
        ;;
    esac
  else
    # wget --spider 在 stderr 打印 Location/最终 URL 行；取最后一个 /releases/tag/vX.Y.Z。
    _wget_out="$(wget --max-redirect=10 --spider -S "${_latest_url}" 2>&1)" \
      || die "无法获取最新版本信息：${_latest_url}。请检查网络，或通过 --mirror / KEMAOLIFE_MIRROR 配置镜像。"
    _effective="$(printf '%s\n' "${_wget_out}" | sed -nE 's|.*(/releases/tag/v[0-9]+\.[0-9]+\.[0-9]+).*|\1|p' | tail -n 1)"
  fi

  _tag="$(printf '%s' "${_effective}" | sed -nE 's|.*/releases/tag/(v[0-9]+\.[0-9]+\.[0-9]+).*|\1|p')"
  if [ -z "${_tag}" ]; then
    die "无法从发布地址解析最新版本号（解析结果：${_effective:-空}）。可用 --version 指定版本号重试。"
  fi
  printf '%s' "${_tag}"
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
  if [ "${_downloader}" = "curl" ]; then
    case "${_url}" in
      https://*)
        curl -fsSL --proto '=https' --tlsv1.2 -o "${_dest}" "${_url}" \
          || die "下载失败：${_url}。请检查网络或尝试通过 --mirror / KEMAOLIFE_MIRROR 使用镜像。"
        ;;
      *)
        curl -fsSL -o "${_dest}" "${_url}" \
          || die "下载失败：${_url}。"
        ;;
    esac
  else
    wget -q -O "${_dest}" "${_url}" \
      || die "下载失败：${_url}。请检查网络或尝试通过 --mirror / KEMAOLIFE_MIRROR 使用镜像。"
  fi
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

verify_checksum() {
  _archive="$1"
  _asset_name="$2"
  _sums_file="$3"

  _expected="$(awk -v target="${_asset_name}" '
    {
      name = $2
      sub(/^\*/, "", name)
      if (name == target) {
        print tolower($1)
        exit 0
      }
    }
  ' "${_sums_file}")"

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

do_uninstall() {
  _dir="$1"
  _target="${_dir}/${BIN_NAME}"
  if [ -f "${_target}" ]; then
    rm -f "${_target}" || die "无法删除 ${_target}，请检查目录权限。"
    log "已卸载：${_target}"
  else
    log "未找到已安装的二进制：${_target}"
  fi
  log "配置与缓存已保留（如需彻底清除，可手动删除 ~/.config/kemaolife 与 ~/.cache/kemaolife）。"
}

main() {
  VERSION_INPUT="${KEMAOLIFE_VERSION:-latest}"
  INSTALL_DIR="${KEMAOLIFE_INSTALL_DIR:-${HOME}/.local/bin}"
  MIRROR="${KEMAOLIFE_MIRROR:-}"
  BASE_URL="${KEMAOLIFE_BASE_URL:-${DEFAULT_BASE_URL}}"
  BASE_URL="${BASE_URL%/}"
  UNINSTALL=0

  while [ "$#" -gt 0 ]; do
    case "$1" in
      -v|--version)
        [ "$#" -ge 2 ] || die "$1 需要指定版本号参数。"
        VERSION_INPUT="$2"
        shift 2
        ;;
      --version=*)
        VERSION_INPUT="${1#*=}"
        shift
        ;;
      -d|--dir)
        [ "$#" -ge 2 ] || die "$1 需要指定目录参数。"
        INSTALL_DIR="$2"
        shift 2
        ;;
      --dir=*)
        INSTALL_DIR="${1#*=}"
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
        UNINSTALL=1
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

  if [ "${UNINSTALL}" -eq 1 ]; then
    do_uninstall "${INSTALL_DIR}"
    exit 0
  fi

  need_cmd tar || die "未找到 tar，无法解压安装包。"
  need_cmd awk || die "未找到 awk，无法解析校验和文件。"
  DOWNLOADER="$(detect_downloader)"

  OS="$(detect_os)"
  ARCH="$(detect_arch "${OS}")"

  if [ "${VERSION_INPUT}" = "latest" ] || [ -z "${VERSION_INPUT}" ]; then
    LATEST_URL="$(apply_mirror "${BASE_URL}/releases/latest" "${MIRROR}")"
    log "正在检查最新版本..."
    TAG="$(resolve_latest_tag "${DOWNLOADER}" "${LATEST_URL}")"
  else
    TAG="$(normalize_tag "${VERSION_INPUT}")"
  fi
  VERSION="${TAG#v}"

  ASSET_NAME="${BIN_NAME}_${VERSION}_${OS}_${ARCH}.tar.gz"
  ARCHIVE_URL="$(apply_mirror "${BASE_URL}/releases/download/${TAG}/${ASSET_NAME}" "${MIRROR}")"
  SUMS_URL="$(apply_mirror "${BASE_URL}/releases/download/${TAG}/SHA256SUMS" "${MIRROR}")"

  trap cleanup EXIT
  trap 'cleanup; exit 130' INT
  trap 'cleanup; exit 143' TERM
  TMP_DIR="$(mktemp -d 2>/dev/null || mktemp -d -t kemaolife-install)"

  log "正在下载 ${ASSET_NAME}（${TAG}，${OS}/${ARCH}）..."
  download_file "${DOWNLOADER}" "${ARCHIVE_URL}" "${TMP_DIR}/${ASSET_NAME}"

  log "正在校验 SHA256..."
  download_file "${DOWNLOADER}" "${SUMS_URL}" "${TMP_DIR}/SHA256SUMS"
  verify_checksum "${TMP_DIR}/${ASSET_NAME}" "${ASSET_NAME}" "${TMP_DIR}/SHA256SUMS"

  mkdir -p "${TMP_DIR}/extract"
  tar -xzf "${TMP_DIR}/${ASSET_NAME}" -C "${TMP_DIR}/extract" \
    || die "解压 ${ASSET_NAME} 失败。"
  if [ ! -f "${TMP_DIR}/extract/${BIN_NAME}" ]; then
    die "压缩包内缺少 ${BIN_NAME} 二进制。"
  fi

  mkdir -p "${INSTALL_DIR}" 2>/dev/null \
    || die "无法创建安装目录：${INSTALL_DIR}（权限不足时可换用 --dir ~/.local/bin 或使用 sudo）。"

  # 写入同目录临时文件再 mv 原子替换，避免覆盖正在运行的二进制失败。
  STAGE_BIN="${INSTALL_DIR}/.${BIN_NAME}.tmp.$$"
  cp "${TMP_DIR}/extract/${BIN_NAME}" "${STAGE_BIN}" \
    || die "无法写入安装目录：${INSTALL_DIR}（请检查目录权限）。"
  chmod 0755 "${STAGE_BIN}"
  mv -f "${STAGE_BIN}" "${INSTALL_DIR}/${BIN_NAME}" \
    || { rm -f "${STAGE_BIN}"; die "无法替换 ${INSTALL_DIR}/${BIN_NAME}。"; }

  if [ "${OS}" = "darwin" ]; then
    if need_cmd xattr && xattr -p com.apple.quarantine "${INSTALL_DIR}/${BIN_NAME}" >/dev/null 2>&1; then
      xattr -d com.apple.quarantine "${INSTALL_DIR}/${BIN_NAME}" 2>/dev/null || true
    fi
    warn "macOS 预编译包未经 Apple 签名/公证且未经过实机测试，按试验性支持使用（详见 docs/cli.md §6）。"
  fi

  log ""
  log "安装完成：${INSTALL_DIR}/${BIN_NAME}"
  if [ -z "${KEMAOLIFE_OS:-}" ] && [ -z "${KEMAOLIFE_ARCH:-}" ]; then
    if VER_OUT="$("${INSTALL_DIR}/${BIN_NAME}" --version 2>/dev/null)"; then
      log "版本：${VER_OUT}"
    fi
  fi

  print_path_hint "${INSTALL_DIR}"

  log ""
  log "下一步："
  log "  kemaolife config init          # 交互录入学号与教务密码（0600）"
  log "  kemaolife --json timetable     # 查询今日课表"
  log "  kemaolife --json electricity   # 查询宿舍电费与每日用量"
}

main "$@"
