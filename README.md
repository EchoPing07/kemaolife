<div align="center">

# 科贸生活 · KeMao Life

**上课前不用翻教务网页，电费一次看全，校园网掉线随手重连 —— 一份 Go 核心，多端原生呈现。**

[![QQ 交流群 1126474633](https://img.shields.io/badge/QQ%20交流群-1126474633-12B7F5?logo=qq&logoColor=white)](https://qm.qq.com/q/rf4PfFM5RA)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](./LICENSE)
[![Go](https://img.shields.io/badge/Go-00ADD8?logo=go&logoColor=white)](https://go.dev/)
[![Android](https://img.shields.io/badge/Android-3DDC84?logo=android&logoColor=white)](#各端)
[![iOS](https://img.shields.io/badge/iOS-000000?logo=apple&logoColor=white)](#各端)
[![Windows](https://img.shields.io/badge/Windows-0078D6?logo=windows&logoColor=white)](#各端)
[![Linux](https://img.shields.io/badge/Linux-FCC624?logo=linux&logoColor=black)](#各端)
[![macOS](https://img.shields.io/badge/macOS-000000?logo=apple&logoColor=white)](#各端)

</div>

围绕**课表、课程成绩、空教室、十项全能、图书馆、宿舍电费、校园网认证**，按平台特性裁成多种形态，共用一份 Go 核心。**项目以 Android 移动端为主力重心**，辅以 iOS 移动端、Windows / macOS / Linux 桌面端与 CLI。这是给自己用的工具，**不是学校官方产品**，只查本人数据。

> [!WARNING]
> macOS 桌面包与 CLI 预编译包均未经 Apple Developer ID 签名 / 公证（桌面 `.app` 仅 ad-hoc 签名，CLI 未经过实机测试）；iOS 提供未签名 IPA 需自行签名安装。完整说明见 [macOS 桌面](./docs/macos.md)、[iOS App](./docs/ios.md) 与 [CLI 手册 §6](./docs/cli.md#6-macos-注意事项试验性支持)。

## 各端

**Android / iOS 随手看、Windows / macOS / Linux 桌面主窗看且主动提醒、CLI 被问。** 差异集中在触发器、呈现与平台能力，业务逻辑一份；日常功能演进与交互打磨优先围绕 Android 端展开，iOS 对齐同一套移动端能力并用系统原生界面呈现。

| 端                       | 形态                                   | 给谁用   | 能做什么                                                                                                                                                                              |
| ----------------------- | ------------------------------------ | ----- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Android**             | Kotlin / Compose 原生 App，四 tab        | 人     | 课表（单页周视图 + 横向翻页 + WakeUp CSV 导出）、速览（今日概览、电费、校园网）、服务（课程成绩 / 空教室 / 十项全能 / 图书馆 / 身份码跳转）、设置；今日课程桌面小组件与身份码桌面快捷方式；缓存优先，无后台                                                              |
| **iOS**                 | Swift / SwiftUI 原生 App，四 tab         | 人     | 对齐 Android 的核心移动端体验：课表周视图与导出、速览、服务二级页、设置；WidgetKit 课表小组件、快捷指令与 NFC 碰一碰；缓存优先，无后台。Releases 提供未签名 IPA（需自签安装，差异见 [iOS App](./docs/ios.md)）                                            |
| **Windows**             | `kemaolife-desktop.exe` 原生主窗口 + 托盘常驻 | 人     | 首页 / 课表 / 教务（课程成绩 / 空教室 / 十项全能）/ 图书馆（找书 / 借阅 / 书架）/ 电费 / 校园网 / 设置 / 关于八页；完整周课表、成绩、十项全能与图书馆缓存查看及独立刷新、空教室与馆藏实时查询、电费轮询（默认 4 小时）+ 阈值提醒、校园网判态与手动 / 自动认证、开机自启一次                         |
| **macOS**               | 原生主窗口 + 菜单栏常驻                        | 人     | 功能与 shadcn 风格八页对齐 Windows；Dock 与菜单栏同时存在；数据目录 `~/Library/Application Support/Kemaolife/`。Releases 提供 arm64 / amd64 的 ad-hoc 签名 `.app` zip（未公证），详见 [macOS 主窗口与菜单栏](./docs/macos.md) |
| **Linux**               | 原生主窗口 + 托盘常驻                         | 人     | 功能与 shadcn 风格八页对齐 Windows；数据目录 `$XDG_DATA_HOME/Kemaolife/`（默认 `~/.local/share/Kemaolife/`）。详见 [Linux 主窗口与托盘](./docs/linux.md)                                                     |
| **CLI**（linux / darwin） | 单二进制 `kemaolife` + 子命令 + Agent Skill | agent | 课表四维度查询、课程成绩与十项全能查询（均先刷新，断网回落旧快照）、空教室与图书馆公开馆藏实时按需查询、电费余额与每日用量一次查                                                                                                                  |

各端一律原生 UI，不引入浏览器内核。Android 与 iOS 不加后台服务，Windows 与 Linux 采用主窗口 + 托盘，macOS 采用主窗口 + 菜单栏，CLI 不做 GUI。三桌面端共用 `cmd/kemaolife-desktop` 与 `internal/desktop` 编排，构建时统一加 `-tags=mygo_nowebview`。CLI 与桌面端不共享配置与凭据存储。

## 快速开始

从 [Releases](https://github.com/EchoPing07/kemaolife/releases) 下载对应产物（清单见 [构建与发布](./docs/release.md)）：

- **Android**：下载对应架构的 APK 直接安装（多数手机用 `arm64-v8a`），新版覆盖安装即可保留凭据。详见 [Android App](./docs/android.md)。
- **iOS**：下载未签名 IPA 后用自己的 Apple ID 自签安装（AltStore / SideStore / Sideloadly 等），或本机运行 `./ios/scripts/build-ipa.sh`。详见 [iOS App](./docs/ios.md) 与 [ios/README.md](./ios/README.md)。
- **Windows**：解压 zip 后双击 `install.bat`，无需管理员权限。详见 [Windows 主窗口与托盘](./docs/windows.md)。
- **macOS 桌面**：下载 `darwin_arm64`（Apple Silicon）或 `darwin_amd64`（Intel）zip，解压 `科贸生活.app` 后首次右键「打开」放行。详见 [macOS 主窗口与菜单栏](./docs/macos.md)。
- **Linux 桌面**：解压 tar.gz 后执行 `./install.sh`，无需 root。详见 [Linux 主窗口与托盘](./docs/linux.md)。
- **CLI**：一键安装 `curl -fsSL https://raw.githubusercontent.com/EchoPing07/kemaolife/main/install.sh | sh`（也可手动下载 tar.gz 解压安装），然后 `kemaolife config init` → `kemaolife --json timetable`。详见 [CLI 手册](./docs/cli.md)。

## 它怎么工作

```
教务系统 ──CAS 登录──► 共享会话 + 快照 ──► 课表 / 课程成绩（CLI 先刷新；移动端与三桌面端纯读缓存 + 独立同步）
                 └──► 实时矩阵查询 ──────► 空教室（各端均实时按需查，不缓存占座）
aic 门户 ──slogin SSO──► 会话 + 快照 ──► 十项全能（CLI 先刷新；移动端与三桌面端纯读缓存 + 独立同步）
图书馆 OPAC ──公开检索 / DES-ECB──► 找书(各端实时) + 借阅/书架(移动端与三桌面端 CacheOnly + 独立同步)
水电后端 ──余额 + 每日用量──► 可用天数估算 ──►（移动端与三桌面端）阈值提醒
Portal   ──探测 302──► 判态 ──► 登录 / 下线 / 重登（三桌面端手动 / 自动可选；Android / iOS 全手动）
```

数据怎么取、怎么解析、周次怎么算、告警怎么判，只写一次（`internal/core`）；平台能力经端口注入，UI 只消费 DTO。几个关键的协议坑：教务 CAS 会话失效仍返回 200，必须判响应内容；电费是双层 JSON，外层成功不代表成功；教务服务器没有 IPv6 监听，HTTP 适配器强制 `tcp4`；Portal 禁跟随重定向。协议事实以 [`api-docs/`](./api-docs/) 为准。

## 文档

| 文档 | 内容 |
|---|---|
| [Android App](./docs/android.md) | 安装、缓存优先与触发策略、四 tab（课表 / 速览 / 服务 / 设置）功能 |
| [iOS App](./docs/ios.md) | IPA 安装与自签说明、缓存优先与触发策略、四 tab 功能与 iOS 平台差异 |
| [Windows 主窗口与托盘](./docs/windows.md) | 安装、八页主窗口、课表/成绩/十项全能/图书馆缓存刷新与实时查询、托盘行为、轮询与告警规则、设置 |
| [macOS 主窗口与菜单栏](./docs/macos.md) | `.app` 下载安装与 Gatekeeper、八页主窗口、菜单栏行为、数据目录与存储 |
| [Linux 主窗口与托盘](./docs/linux.md) | 安装、八页主窗口、托盘行为、数据目录与存储 |
| [CLI 手册](./docs/cli.md) | 安装、配置、命令、输出解读、macOS 注意事项 |
| [对外契约参考](./docs/contract.md) | 命名、CLI 命令与退出码、JSON 信封、门面 `op`、DTO、错误码 |
| [架构设计](./docs/architecture.md) | 分层、端口、用例、gomobile 复用、依赖约束 |
| [构建与发布](./docs/release.md) | 版本号、产物清单、签名、CI |
| [隐私与合规](./docs/privacy.md) | 只查本人、占位符、凭据存储、脱敏 |
| [接口协议](./api-docs/) | 课表 CAS / 课程成绩 / 空教室 / 十项全能 / 图书馆 OPAC / 电费 SWAEServlet / 校园网 Portal / 身份码深链，示例一律 Go |
| [参与贡献](./CONTRIBUTING.md) | Issue / PR 规范、提交信息格式、自检清单 |

## 参与贡献

欢迎 Issue 和 PR：各端改进、文档契约审阅、协议证据补充。几条最容易踩的：

- **一个 PR 只做一件事**，标题格式 `类型(范围): 说明`。
- **改契约先改文档**：命令、退出码、信封字段、DTO、错误码、门面 `op` 任一变动，先改 [contract.md](./docs/contract.md) 再动代码，涉及端同步。
- **测试不碰真实学校接口**，全部 `httptest` + 本地夹具；个人隐私一律占位符。

完整规范见 [CONTRIBUTING.md](./CONTRIBUTING.md)。

## 交流

**QQ 交流群：1126474633** · [点此加群](https://qm.qq.com/q/rf4PfFM5RA)。聊想法、问用法都行，但群内讨论不代替 Issue 和 PR；请勿在群里发真实学号、密码、Cookie、课表/成绩快照或其他个人信息。

## 安全与隐私

只查本人数据，不做批量、代查与对外服务化；个人隐私不进仓库，凭据只进平台加密存储（Android Keystore / iOS Keychain / Windows DPAPI / macOS 与 Linux 桌面及 CLI `0600`）。完整规则见 [隐私与合规](./docs/privacy.md)。

> [!WARNING]
> 发现敏感信息被误提交时，**不要公开引用原文**，按 [SECURITY.md](./SECURITY.md) 走私有渠道报告。学校系统自身的漏洞不属于本项目范围，请直接联系学校信息化部门。

## 许可证

[MIT](./LICENSE)。提交贡献即视为同意按 MIT 授权该贡献。