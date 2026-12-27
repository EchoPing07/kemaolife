# Linux 主窗口与托盘（kemaolife-desktop）

`kemaolife-desktop` 的 Linux 形态是给人用的原生桌面程序：**主窗口 + 托盘常驻**。功能与主窗口布局对齐 Windows 桌面端八页，界面采用参考 [shadcn/ui](https://github.com/shadcn-ui/ui) 的 Luma / Rhea 实色风格。业务计算仍在 Go 的 `core` / `app` / `desktop`，UI 只消费 DTO。

## 1. 形态与生命周期

- 主窗口使用 MyGo 原生 UI（GTK 3），采用与 Windows / macOS 相同的 shadcn/ui（`luma` / `rhea` 柔和圆润密度、zinc/neutral 黑白反差）实色风格：纯实色画布、细环边、胶囊控件与柔和双层阴影。托盘、系统通知与登录自启走 MyGo 桌面 API 与 XDG 约定；无浏览器内核。
- 普通启动显示主窗口并定位到「首页」。
- 关闭主窗口只隐藏到托盘，不退出进程。托盘菜单「退出」才结束进程。
- 单实例。重复启动不带 `--background` 时唤起已有主窗口；带 `--background` 时直接退出，不改变已有实例的窗口状态。
- 登录时可通过 `--background` 自启一次：新实例只驻留托盘，不显示主窗口。不保活、不守护。
- 托盘图标激活打开主窗口并定位「首页」；托盘菜单给出状态与动作。
- 启动先读取本地课表快照，再后台同步课表；同时立即查一次电费并判一次校园网状态。行为口径与 [windows.md](windows.md) 的缓存优先、独立刷新、轮询与告警规则相同。
- 首次启动无学号时显示主窗口并定位到「设置」。

运行依赖系统已有的 GTK 3。托盘图标需要 AppIndicator（Debian / Ubuntu 包名 `libayatana-appindicator3-1`）；缺少该库时主窗口仍可使用，托盘创建失败只提示，不阻断启动。系统通知走 libnotify。

## 2. 安装与卸载

从 [Releases](https://github.com/EchoPing07/kemaolife/releases) 下载 `kemaolife-desktop_<版本>_linux_<架构>.tar.gz`（`amd64` 或 `arm64`），解压后执行：

```bash
tar -xzf kemaolife-desktop_<版本>_linux_amd64.tar.gz
./install.sh
```

脚本把程序安装到 `~/.local/bin/kemaolife-desktop`，写入应用菜单项 `~/.local/share/applications/kemaolife-desktop.desktop` 与图标，并以普通方式启动一次（显示主窗口）。全程不需要 root。也可直接运行解压目录中的 `kemaolife-desktop`，只是此时不建议开启登录自启（自启项记录的是程序绝对路径）。

卸载：

```bash
./uninstall.sh
```

脚本结束进程、删除程序、菜单项、图标与自启项，并在存在数据目录时询问是否一并删除（默认保留）。命令行支持 `--keep-data` / `--remove-data` / `--quiet`。

数据目录：`$XDG_DATA_HOME/Kemaolife/`（未设置时 `~/.local/share/Kemaolife/`）。目录 `0700`，文件 `0600`，原子写。不与 CLI 的 `~/.config/kemaolife` 共享配置。

本机也可直接构建：

```bash
go build -tags=mygo_nowebview -o kemaolife-desktop ./cmd/kemaolife-desktop
```

安装 / 卸载脚本源码在 [`packaging/linux/`](../packaging/linux/)。脚本不写自启项：自启只由「设置」页「保存」写入，保证桌面项路径与 `os.Executable()` 一致。

## 3. 主窗口八页

八页与 Windows 相同：首页 / 课表 / 教务 / 图书馆 / 电费 / 校园网 / 设置 / 关于。侧栏分组、顶栏面包屑、卡片、表格、设置锚点导航与弹窗布局对齐 Windows 主窗口。字段、缓存优先、独立刷新、空教室与馆藏实时查询、电费双体系、校园网手动/自动与仅有线自动认证，均对齐 [windows.md](windows.md) §3、§5、§6。

界面差异只在平台壳层：保留 Linux 系统标题栏，关闭窗口隐藏到托盘，关于页与设置页使用本机私有目录 `0600` 口径。不展示校园网接入详情。

## 4. 托盘

托盘图标激活打开主窗口并定位「首页」。菜单保留两行只读状态：

- 校园网认证状态
- 剩余电费

下方动作与 Windows 托盘一致：手动模式提供登录 / 下线 / 重登；自动模式提供重登；两种模式都提供立即探测、立即查询电费、设置、打开主窗口、退出。

## 5. 登录自启

「设置」页可开关登录自启（默认勾选）；**仅在设置保存时**写入 `$XDG_CONFIG_HOME/autostart/kemaolife-desktop.desktop`（未设置时 `~/.config/autostart/`）。首次安装不写、不自动生效。不写守护进程、不注册 systemd 服务、不保活。

自启命令为 `"<kemaolife-desktop 的绝对路径>" --background`。`--background` 只控制新实例的初始窗口状态：驻留托盘、不显示主窗口。

## 6. 不做的事

多账号、云端同步、浏览器内核、保活与后台守护、与 CLI 共享配置、发行版仓库打包。
