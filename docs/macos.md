# macOS 主窗口与菜单栏（kemaolife-desktop）

`kemaolife-desktop` 的 macOS 形态是给人用的原生桌面程序：**主窗口 + 菜单栏常驻**。功能与主窗口布局对齐 Windows 桌面端八页，界面采用参考 [shadcn/ui](https://github.com/shadcn-ui/ui) 的 Luma / Rhea 实色风格。业务计算仍在 Go 的 `core` / `app` / `desktop`，UI 只消费 DTO。

Releases 提供 `darwin_arm64`（Apple Silicon）与 `darwin_amd64`（Intel）两种 zip，内含经 ad-hoc 签名的 `科贸生活.app`；不做 Apple Developer ID 正式签名与公证。完整签名与产物口径见 [release.md](release.md)。

## 1. 形态与生命周期

- 主窗口使用 MyGo 原生 UI（Metal），采用与 Windows 相同的 shadcn/ui（`luma` / `rhea` 柔和圆润密度、zinc/neutral 黑白反差）实色风格：纯实色画布、细环边、胶囊控件与柔和双层阴影。菜单栏图标、系统通知与登录项走 MyGo 桌面 API；无浏览器内核。
- 同时出现在 Dock 与菜单栏。普通启动显示主窗口并定位到「首页」。
- 关闭主窗口只隐藏，不退出进程。`Cmd+Q` 或菜单「退出」才结束进程。
- 单实例。重复启动不带 `--background` 时唤起已有主窗口；带 `--background` 时直接退出，不改变已有实例的窗口状态。
- 登录时可通过 `--background` 自启一次：新实例只驻留菜单栏，不显示主窗口。不保活、不守护。
- 菜单栏图标左键打开主窗口并定位「首页」；右键或 Control+点击打开状态与动作菜单。
- 启动先读取本地课表快照，再后台同步课表；同时立即查一次电费并判一次校园网状态。行为口径与 [windows.md](windows.md) 的缓存优先、独立刷新、轮询与告警规则相同。
- 首次启动无学号时显示主窗口并定位到「设置」。

## 2. 安装与运行

从 [Releases](https://github.com/EchoPing07/kemaolife/releases) 按芯片下载对应 zip（Apple Silicon / M 系列选 `arm64`，Intel Mac 选 `amd64`）：

```bash
# Apple Silicon
unzip kemaolife-desktop_<版本>_darwin_arm64.zip
# Intel Mac 改用 kemaolife-desktop_<版本>_darwin_amd64.zip
```

解压得到 `科贸生活.app`，拖到 `/Applications`（或留在当前目录）后首次打开：

- 因为只做 ad-hoc 签名、未经 Apple 公证，首次从浏览器下载的包可能触发 Gatekeeper 提示「无法验证开发者」。请确认包来自官方 Releases 且 SHA-256 与 `SHA256SUMS` 一致（`shasum -a 256 kemaolife-desktop_<版本>_darwin_<架构>.zip`），然后**右键 `科贸生活.app` →「打开」→「打开」**，或在「系统设置 → 隐私与安全性」底部点「仍要打开」。
- 若系统直接报「已损坏」，多为下载工具加上的隔离属性与 ad-hoc 签名叠加导致；确认来源可信后可在 `科贸生活.app` 所在目录执行 `xattr -cr 科贸生活.app` 清除隔离属性再打开。不要对来历不明的应用执行此命令。

本地开发自测也可用脚本构建：

```bash
GOARCH=arm64 ./packaging/macos/build-local-app.sh          # 仅生成 dist/科贸生活.app
GOARCH=arm64 ./packaging/macos/build-local-app.sh --zip    # 同时打出 darwin_<GOARCH>.zip
open "dist/科贸生活.app"
```

脚本以 `-tags=mygo_nowebview` 构建并注入 `-X main.commit`、写入 `Info.plist` 与图标，执行 ad-hoc 签名和 `codesign --verify`（非 macOS 环境无 `codesign` 时跳过签名校验，仅交叉编译自测用）。系统通知与开机自启需要以 `.app` 运行；直接 `go run` 不能作为完整验证。

数据目录：`~/Library/Application Support/Kemaolife/`。目录 `0700`，文件 `0600`，原子写。不使用 Keychain，也不读取 CLI 的 `~/.config/kemaolife`。

## 3. 主窗口八页

八页与 Windows 相同：首页 / 课表 / 教务 / 图书馆 / 电费 / 校园网 / 设置 / 关于。侧栏分组、顶栏面包屑、卡片、表格、设置锚点导航与弹窗布局对齐 Windows 主窗口。字段、缓存优先、独立刷新、空教室与馆藏实时查询、电费双体系、校园网手动/自动与仅有线自动认证，均对齐 [windows.md](windows.md) §3、§5、§6。

界面差异只在平台壳层：保留 macOS 交通灯标题栏，关闭窗口隐藏到菜单栏，关于页与设置页使用本机私有目录 `0600` 口径。不展示校园网接入详情。

## 4. 菜单栏

左键打开主窗口并定位「首页」。菜单保留两行只读状态：

- 校园网认证状态
- 剩余电费

下方动作与 Windows 托盘一致：手动模式提供登录 / 下线 / 重登；自动模式提供重登；两种模式都提供立即探测、立即查询电费、设置、打开主窗口、退出。

## 5. 不做的事

多账号、云端同步、浏览器内核、保活与后台守护、Keychain、与 CLI 共享配置、Developer ID 正式签名与公证、自动更新安装。
