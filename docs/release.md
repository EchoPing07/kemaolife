# 构建与发布

本文是版本号、产物清单、签名、CI 与 Release 正文的**唯一来源**。各端安装说明见 [android.md](android.md) / [ios.md](ios.md) / [windows.md](windows.md) / [macos.md](macos.md) / [linux.md](linux.md) / [cli.md](cli.md)，Android 与 iOS 本地构建的工具链与已知坑见 [android/README.md](../android/README.md) 与 [ios/README.md](../ios/README.md)。

## 1. 版本号

- 仓库唯一来源：`internal/version.Version`（Go 常量），各端共用，不由构建参数覆盖。
- 移动端版本展示值须与源码常量一致：Android `android/app/build.gradle.kts` 的 `versionName`；iOS `ios/project.yml` 的 `MARKETING_VERSION` / `CURRENT_PROJECT_VERSION` 及 `CFBundleShortVersionString` / `CFBundleVersion`（`Info.plist` 使用 `$(MARKETING_VERSION)` / `$(CURRENT_PROJECT_VERSION)` 变量）。
- 同步与校验脚本：[`ios/scripts/sync-version.py`](../ios/scripts/sync-version.py)。改完 `Version` 后在仓库根目录执行 `python3 ios/scripts/sync-version.py`（自动写回 Android / iOS 各处版本字段，iOS build number 与 Android `versionCode` 一样按 `major*10000 + minor*100 + patch` 派生）；CI 与 `release.yml` 用 `--check` 校验一致性，漂移即失败。
- `commit` 由编译期 `-ldflags "-X main.commit=<提交号>"` 注入（CLI 与三桌面 Release 包均注入）。
- 正式发布在变更合并到 `main` 后打 `vX.Y.Z` tag，**tag 与源码常量一致才算发布**。
- Android `versionCode` 由 tag 派生：`major*10000 + minor*100 + patch`，跨版本严格递增，否则 Android 拒绝覆盖安装。iOS `CFBundleVersion` 同样由该公式派生。
- `ios/Kemaolife.xcodeproj` 入库方便直接用 Xcode 打开；`build-ipa.sh` 每次先跑 `xcodegen generate` 重新生成工程，并传入 `MARKETING_VERSION` / `CURRENT_PROJECT_VERSION` 覆盖，保证与 tag 一致。

## 2. 发布流程

打 `vX.Y.Z` tag 触发 [`.github/workflows/release.yml`](../.github/workflows/release.yml)，分三个阶段串行依赖执行：

1. **`build`（`ubuntu-latest`）**：
   - 校验 tag 与 `internal/version.Version` 一致、提交属于 `main`；跑 `gofmt` / `go vet` / `go test`、移动端版本一致性 `--check`、`GOOS=ios CGO_ENABLED=0` 门面编译与隐私自检。
   - 构建 CLI（Linux ×3 + macOS ×2）、Windows 桌面（×2）、Linux 桌面（×2）、Android 已签名 APK（×4，密钥来自 Secrets）与 agent skill zip。
   - 运行 [`.github/scripts/verify_release_assets.py`](../.github/scripts/verify_release_assets.py) `--linux` 校验 ELF / Mach-O / PE 架构、GUI 子系统、脚本 BOM / CRLF、APK 签名与 ABI 隔离；上传 `dist-linux` 构建产物 artifact。
2. **`macos`（`macos-latest`）**（依赖 `build` 的元数据，与 Linux 后续收尾并行，但整体先于 `publish`）：
   - 用 `packaging/macos/build-local-app.sh --zip` 在 macOS 本机生成 icns、写 `Info.plist`、执行 `codesign -s -`（ad-hoc）与 `codesign --verify --deep --strict`，按 `arm64` / `amd64` 分别打出 `科贸生活.app` zip。
   - 安装/确认 `xcodegen` 后执行 `./ios/scripts/build-ipa.sh`，重编 `Kemaolife.xcframework`、构建未签名 IPA，并用 `PlistBuddy` 校验 `CFBundleShortVersionString` / `CFBundleVersion` 与 tag 一致。
   - 运行 `verify_release_assets.py --macos` 校验 zip / IPA 内 Mach-O 架构、可执行权限位、`Info.plist` 版本与无 `__MACOSX` 资源叉；上传 `dist-macos` artifact。
3. **`publish`（`ubuntu-latest`，`needs: [build, macos]`，任一构建失败即阻断发布）**：
   - 下载两个 artifact 合并 `dist/`，核对 **17 个产物包**（16 个安装包 + 1 个 agent skill 包，见 §3）齐全，统一计算 `SHA256SUMS`。
   - 运行 [`render_release_notes.py`](../.github/scripts/render_release_notes.py) 渲染正文（§6），通过 `gh release create`（或已存在 Release 时 `gh release upload --clobber` + `gh release edit` 同步正文）发布到 [Releases](https://github.com/EchoPing07/kemaolife/releases)。

手动补传资产可用 `workflow_dispatch` 输入已推送的 `vX.Y.Z` tag，三阶段会按同一 tag 检出重跑。

## 3. 产物清单

**OS × 架构支持**（「能构建」与「功能差异」是两件事，功能边界见各端文档）：

| 形态 | OS | 架构 | 交付方式 |
|---|---|---|---|
| 移动端（Compose App） | android | armeabi-v7a / arm64-v8a / x86 / x86_64 | 按 ABI 四个已签名侧载 APK |
| 移动端（SwiftUI App） | ios | arm64（iOS 17 及以上） | 未签名 IPA（需用户自签安装，见 [ios.md](ios.md)） |
| 桌面端（原生主窗口 + 托盘） | windows | amd64 / arm64 | 便携 zip |
| 桌面端（原生主窗口 + 菜单栏） | darwin（macOS） | amd64 / arm64 | ad-hoc 签名 `.app` zip（未公证） |
| 桌面端（原生主窗口 + 托盘） | linux | amd64 / arm64 | 便携 tar.gz |
| CLI | linux | amd64 / arm64 / armv7 | 预编译 tar.gz + 源码构建 |
| CLI | darwin（macOS） | amd64 / arm64 | 预编译 tar.gz + 源码构建（试验性，见 §4） |
| CLI | windows | 后续计划 | 不在本期 |

**产物清单**（Releases 共 **17 个产物包** + `SHA256SUMS`）：

| 类别 | 包 |
|---|---|
| Android APK（4） | `kemaolife-mobile_<版本>_android_<ABI>.apk` |
| iOS IPA（1） | `kemaolife-mobile_<版本>_ios.ipa`（未签名，仅 `arm64` 真机包） |
| Windows 桌面（2） | `kemaolife-desktop_<版本>_windows_{amd64,arm64}.zip` |
| macOS 桌面（2） | `kemaolife-desktop_<版本>_darwin_{arm64,amd64}.zip`（内含 `科贸生活.app`） |
| Linux 桌面（2） | `kemaolife-desktop_<版本>_linux_{amd64,arm64}.tar.gz` |
| Linux CLI（3） | `kemaolife-cli_<版本>_linux_{amd64,arm64,armv7}.tar.gz`（`CGO_ENABLED=0` 纯 Go 二进制） |
| macOS CLI（2） | `kemaolife-cli_<版本>_darwin_{arm64,amd64}.tar.gz`（Apple Silicon / Intel） |
| agent skill（1） | `kemaolife-skill_<版本>.zip` |

包内容约定：

- Windows 桌面 zip：`kemaolife-desktop.exe`（GUI 子系统）+ `install.bat` / `install.ps1` / `uninstall.bat` / `uninstall.ps1` + `LICENSE` / `INSTALL.txt`，脚本源码在 [`packaging/windows/`](../packaging/windows/)。
- macOS 桌面 zip：顶层为 `科贸生活.app`（内含 `Contents/MacOS/kemaolife-desktop`、`Contents/Resources/icon.icns` 与 `Contents/Info.plist`），无 `__MACOSX`。打包脚本为 [`packaging/macos/build-local-app.sh`](../packaging/macos/build-local-app.sh)（`--zip` 模式），zip 写入统一走 [`packaging/make_zip.py`](../packaging/make_zip.py) 以保留 Unix 权限位。
- Linux 桌面 tar.gz：`kemaolife-desktop` + `install.sh` / `uninstall.sh` / `kemaolife-desktop.desktop` / `kemaolife-desktop.png` + `LICENSE` / `INSTALL.txt`，脚本源码在 [`packaging/linux/`](../packaging/linux/)（本地构建脚本为 `build-tar.sh`）。
- CLI tar.gz：`kemaolife` / `LICENSE` / `INSTALL.txt`，模板源码为 [`packaging/cli/INSTALL.txt`](../packaging/cli/INSTALL.txt)（Linux 与 macOS 同构，文件名用 `darwin`，展示名用 macOS）。
- iOS IPA：标准 `Payload/Kemaolife.app` zip，含嵌入的 `KemaolifeWidgets.appex` 与 `Frameworks/Kemaolife.xcframework` 对应 slice 动态库，构建脚本为 [`ios/scripts/build-ipa.sh`](../ios/scripts/build-ipa.sh)。

## 4. 签名与平台注意事项

**Android**：v2 + v3 签名（`minSdk 24` 不需 v1）。发布私钥跨 release 固定复用，四个 Secrets 由 `release.yml` 解码：

| Secret | 含义 |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | JKS 文件的 base64 |
| `ANDROID_KEYSTORE_PASSWORD` | keystore 口令 |
| `ANDROID_KEY_ALIAS` | key alias |
| `ANDROID_KEY_PASSWORD` | key 口令 |

密钥轮换或丢失会让已装用户必须卸载重装（并清掉 Keystore 凭据与私有目录快照）。发布证书 SHA-256 指纹写进每版 Release 说明供核对；四个包的签名与 ABI 隔离由 `apksigner verify` 与产物校验保证。本地未注入密钥时 release 变体回落 debug 签名，仅供自测，不能作为 Release 资产。

**iOS**：**未签名 IPA**（`CODE_SIGNING_ALLOWED=NO`），不含嵌入的 `embedded.mobileprovision` 或开发者证书。用户须用 AltStore / SideStore / Sideloadly 等工具用自己的 Apple ID 签名后安装；Bundle ID、App Group、NFC 与小组件在自签下的行为与限制见 [ios.md](ios.md) 与 [ios/README.md](../ios/README.md)。不做 App Store / TestFlight 分发。

**Windows**：**无代码签名**，SmartScreen / Smart App Control 会拦截；`arm64` 可构建但未在 ARM 真机验证。详见 [windows.md §2](windows.md#2-安装与卸载)。托盘端必须按 GUI 子系统构建（`-ldflags "-H=windowsgui"`），release 校验 PE 的 Subsystem=2；安装脚本校验 `.ps1` 的 UTF-8 BOM + CRLF 与 `.bat` 的 CRLF。

**macOS 桌面**：`.app` 由 `macos-latest` runner 原生构建并执行 **ad-hoc 签名**（`codesign -s -`，无 Apple Developer ID），**未经 Apple 公证**，未做 Developer ID 正式签名。首次打开需过 Gatekeeper（放行步骤见 [macos.md §2](macos.md#2-安装与运行)）。本地脚本 `packaging/macos/build-local-app.sh` 在非 macOS 环境缺 `codesign` 时仅用于交叉编译自测，正式 Release 包一律在 macOS runner 上完成 ad-hoc 签名与 `--verify` 后才打包。

**macOS CLI**：二进制由 Linux CI 交叉编译，**未经 Apple Developer ID 签名、未经公证，且未经过实机测试**，按试验性支持使用。完整的未确认清单与 Gatekeeper 处理见 [cli.md §6](cli.md#6-macos-注意事项试验性支持)。

## 5. CI

| 工作流 | 触发 | 内容 |
|---|---|---|
| [`ci.yml`](../.github/workflows/ci.yml) | PR / main | `gofmt` / `go vet` / `go test`；分层与浏览器内核守线；隐私检查；linux / darwin / windows 桌面（amd64 + arm64，`mygo_nowebview`）/ android 交叉编译与 darwin vet；`GOOS=ios GOARCH=arm64 CGO_ENABLED=0` 编译 `./cmd/kemaolife-mobile`；移动端版本一致性 `sync-version.py --check`；托盘 PE GUI 子系统；Windows 安装脚本 BOM / CRLF 与 Linux / macOS 桌面及 iOS 脚本 `shellcheck`；CLI 安装脚本语法、`shellcheck` 与模拟安装自测（iOS 的 Swift / gomobile bind 完整构建不在 PR CI 内，由 `release.yml` 的 `macos` job 验证；也可本机执行 `./ios/scripts/build-ipa.sh`） |
| [`ci-android.yml`](../.github/workflows/ci-android.yml) | Android 路径变更 | 完整 Android 构建（JDK 21 / compileSdk 37 / build-tools 37.0.0 / NDK r27c / gomobile，见 [`.github/actions/setup-android-gomobile/`](../.github/actions/setup-android-gomobile/)）+ Kotlin 单测 |
| [`release.yml`](../.github/workflows/release.yml) | `vX.Y.Z` tag | §2 三阶段发布流程（`ubuntu-latest` + `macos-latest`） |

`ci.yml` 是自检的权威清单；本地提交前自检命令见 [CONTRIBUTING.md §5](../CONTRIBUTING.md)。工具链版本（NDK / gomobile / JDK）以 `.github/actions/setup-android-gomobile/action.yml` 与 `android/README.md` 为准，两处保持一致；iOS 的 gomobile / gobind 版本取 `go.mod` 中 `golang.org/x/mobile` 版本，XcodeGen 版本不锁定（本地与 `release.yml` 均安装近期版本）。

## 6. Release 正文

正文只放「本版变更」与「下载」；安装教程、包内容清单、使用须知一律链接到各端文档，不在正文重复。渲染脚本是 [`render_release_notes.py`](../.github/scripts/render_release_notes.py)，结构固定：

1. **固定二级锚点**：`## 更新内容` 与 `## 下载`。正文顶部不重复 `vX.Y.Z` 与日期（GitHub Release 页首已有版本与发布时间），也不设置 `## vX.Y.Z (日期)` 一级/二级标题。Android 应用内更新弹窗依赖这两个锚点提取摘要。
2. **更新内容分组**：按用户手里的产品形态分三级标题，标题名固定、顺序固定，空组省略：
   - `### 通用更新`：跨端共用能力与核心 / 协议层改动本身（描述用户能做什么，不堆各端入口路径）。
   - `### Android`：Android 专属界面、交互、小组件、身份码等改动。
   - `### iOS`：iOS 专属界面、WidgetKit、快捷指令、NFC、自签限制等改动。
   - `### 桌面端`：三桌面共用一套 MyGo UI 与 `internal/desktop`，合并写一节；仅某一端行为不同时，在条目文字前加 `**[仅 Windows]**` / `**[仅 macOS]**` / `**[仅 Linux]**`，不拆成三个平台小节。
   - `### CLI 与工具`：`kemaolife` CLI 子命令与 Agent Skill 改动。
3. **跨端大功能与首发平台写法**：像新增电费体系这类多端一起上的能力，在「通用更新」写一次能力本身，各端章节只写该端特有的交互与入口差异，不逐端复读同一段话。新平台首次发布不单设常年的「新增平台支持」小节：在 `## 更新内容` 开头（第一个 `###` 之前）用一句话说明（如「本版起新增 iOS 客户端与 macOS 桌面客户端」），并在对应端章节首条写明首发（如 `- **[macOS]** 首次支持 macOS 桌面客户端：……`）。
4. **自动兜底草稿**：无覆盖文件时按 `PREV_TAG..TAG` 的 commit 标题自动生成（去掉 `类型(范围):` 前缀，尾随 PR 号转链接）。scope 粗映射：`android` → `Android`，`ios` → `iOS`，`desktop` / `windows` / `macos` / `linux` → `桌面端`，`cli` / `skill` → `CLI 与工具`，其余（含 `core` / `app` 与无 scope）→ `通用更新`。该草稿仅按 commit scope 粗分，正式发版以手写覆盖文件为准。
5. **下载**：`## 下载` 下只有一张四列矩阵 `| 形态 | 平台 | 下载 | 说明 |`（7 行：Android、iOS、Windows、macOS、Linux 桌面、CLI、Agent Skill），「下载」格内各架构直接放可点击的资产链接，不写「状态 / 仅同步版本」列（产物每次全量重打，且 `internal/core` 变更会改变所有端二进制行为）。表格下方引用块保留安装安全提示：Android 覆盖安装勿卸载与签名证书 SHA-256 指纹、iOS 未签名 IPA 需自签、Windows SmartScreen、macOS 桌面 ad-hoc 未公证、macOS CLI 未签名未实测，完整说明链接各端文档。末尾为 `SHA256SUMS` 链接与 **Full Changelog** compare 链接；不使用 `--generate-notes`。

发版前在 `.github/release-notes/<tag>.md` 提交覆盖文件：内容从 `### 通用更新` 等三级标题直接写起（**不要**写 `## 更新内容` 或 `## 下载` 标题，也不要写下载表），脚本负责补 `## 更新内容` 并拼上下载矩阵；可含 `> [!IMPORTANT]` 版本升级提示块（写在第一个 `###` 之前，Android 弹窗也会带上）。Android 弹窗提取规则（实现在 `UpdateCheck.extractReleaseNotes`）：保留第一个 `###` 之前的前言与 `### 通用更新` / `### Android`（兼容旧版 `### Mobile` / `### Other`），忽略 `iOS` / `桌面端` / `CLI 与工具` 等其他三级块与 `## 下载`；非空分组多于一个时分别加短标签行 `通用` / `Android`（旧版 `Mobile` 为 `移动端`），只有一个分组时不加标签；若全篇只有无关端小节且无前言，则返回空串走默认提示文案。覆盖文件随 tag 入仓，受隐私自检约束。
