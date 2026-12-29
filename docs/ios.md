# iOS App

Swift + SwiftUI 原生 App，给人「随手看」：四个 tab（**课表 / 速览 / 服务 / 设置**），界面走 iOS 系统导航、分组列表与系统 Tab Bar。课表页用日期与周次作页头，不重复底栏已标明的「课表」标题；其余 tab 仍用大标题。信息结构对齐 Android 四 tab。打开即用，不申请后台刷新、不做后台定时。业务计算全部在 Go 核心（经 gomobile 门面），UI 只消费 DTO；门面契约见 [contract.md §6](contract.md#6-移动端门面)，本地构建见 [ios/README.md](../ios/README.md)。

最低系统 **iOS 17**。Releases 提供未签名 IPA `kemaolife-mobile_<版本>_ios.ipa`（arm64 真机包），也可在 macOS 本机用 `./ios/scripts/build-ipa.sh` 构建；产物与版本口径见 [release.md](release.md)。

## 1. 缓存优先与触发策略

与 Android 同一套规则，见 [android.md §2](android.md#2-缓存优先与触发策略)：

- 打开 App（含回到前台）先用本机展示镜像立即渲染课表、电费、校园网、成绩、十项全能与图书馆在借/书架，再在门面 `Init` 就绪后发起一次 `timetable.sync`、一次电费查询与一次必要的校园网判态。刷新期间继续显示缓存，成功后再覆盖。打开不自动查成绩、十项全能、空教室与图书馆。
- 切周、切筛选只读缓存。切回课表 tab、进入速览、进入成绩 / 十项全能 / 图书馆借阅与书架二级页，按各自最小查询间隔节流。
- 手动刷新与设置页「测试」不受间隔约束。
- 查询类 `op` 为 `CacheOnly`；离线标记只由独立 `*.sync` 成败维护。

最小查询间隔默认 5 分钟、下限 1 分钟、上限 1440 分钟。

## 2. tab1 课表

单页周视图：星期日期行与 12 小节 × 7 天网格同页，横向翻页切周。页头固定显示当天日期，同时显示正在浏览的周次与今天所属的当前周次；浏览周即今天所在周时并排显示今天周几。点击日期 / 周次区域展开切周列表。右上角用系统图标提供导出与刷新，同步 / 离线时间排在按钮下方。网格铺到屏幕底部，底栏悬浮在课表上方；滚动到底时最后几节仍能完整露在底栏之上。网格不画行间横线，行列定位由左侧节次与星期条承担；今天那一列只用字重强调。课程块按 `periods` 跨行、撞课分栏、按课程名固定配色，并按课长展示时间、地点与教师。导出调用 `timetable.export`，经系统分享面板交出 CSV。

## 3. tab2 速览

三张卡片：今日概览、电费情况、校园网情况。电费成功后若开启低电费提醒，经 `electricity.alert` 判定并发送本地通知（**当前未把返回的 `state` 持久化回传**，故低于阈值期间每次判定都可能重复提醒，不像 Android 那样按 `balanceAlerted` / `daysAlerted` 去重）。校园网全手动；「仅在 Wi-Fi 下探测」默认打开。7–10 栋电费自动降级为仅剩余电量。

## 4. tab3 服务与 tab4 设置

服务页分组：教务（课程成绩 / 空教室 / 十项全能）、图书馆（找书 / 借阅 / 书架）、快递取件（淘宝 / 拼多多身份码）、NFC 碰一碰（保存后点击打开 URI）。二级页隐藏 Tab Bar，支持系统返回手势。

**与 Android 的功能差异（门面 `op` 共用同一套，差异在 Swift UI 调用范围）**：

- **图书馆找书**：当前只调 `library.search` 按书名实时检索，未提供 `library.detail` 书目详情与全部馆藏复本页、`library.hotwords` 热门词、`library.branches` 馆藏地列表与 `field` / `availableOnly` 筛选。
- **个人书架**：当前支持书架列表与 `library.shelf.create` 新建书架，未提供 `library.shelf.update` / `library.shelf.delete` 编辑与删除书架、`library.shelf.addBook` / `library.shelf.removeBook` 收藏与移出书目（借阅页支持 `library.loan.renew` 续借与 `library.sync` 同步）。
- **NFC**：仅前台读取 NDEF URI 保存与点击打开，不含 Android 的 AAR 回退链、原始 NDEF 重放、桌面 Pinned Shortcuts 与随机图标渲染。
- **身份码**：通过系统 `LSApplicationQueriesSchemes` 直接跳转淘宝 / 拼多多 App，无桌面身份码快捷方式。

设置：教务 / 电费 / 图书馆 / 校园网账号、颜色模式、关于、日志、交流、分享。凭据进 Keychain（`AfterFirstUnlockThisDeviceOnly`），密码不回显；保存后重新 `Init`。「日志」页只展示最近请求列表摘要（方法 / URL / 状态码 / 耗时），无单条详情、清空与导出。7–10 栋电费设置提供「宿舍房间号」与「微信 OpenID」两个独立输入框：`electricityOpenId` 持久化存干净的 `openId`（保存时从粘贴链接提取 `openId`，链接含 `meterId` 时覆盖房间号），保存规则与 `electricityOpenId` 门面字段见 [contract.md §6.2](contract.md#62-init-字段)。未配置 OpenID 查询报 `3001` 引导填写。

## 5. 小组件、快捷指令与 NFC

- **WidgetKit**：今日课程、下节课、近日课程三种课表小组件，只读 App Group 展示镜像与 `CacheOnly` 快照，0 网络请求。
- **快捷指令 / 主屏幕快捷操作**：打开课表、淘宝身份码、拼多多身份码。
- **NFC**：前台 `NFCNDEFReaderSession` 读取 NDEF URI，保存后点击用系统打开；不模拟门禁卡。

## 6. 本机数据与隐私

- 快照落 App Group 容器下应用私有目录（`AppGroup.cacheDirectory`）；凭据进 Keychain（`AfterFirstUnlockThisDeviceOnly`）；Go 只处理内存凭据。
- 展示镜像与小组件快照只写 UI 必需字段（不含 Cookie / 凭据 / 学号 / `roomName` / `roomVerify`）。Keychain 项设 `AfterFirstUnlockThisDeviceOnly` 不随备份迁机；App Group 容器内的 `go-cache/` 快照与 JSON 镜像当前未设 `isExcludedFromBackupKey`。
- ATS 仅对探测地址、封面网关与 7–10 栋电费主机放行明文。

## 7. 不做的事

后台刷新 / 后台定时轮询、自动认证、统计图表、浏览器内核。应用内下载安装更新不做；关于页可检查 GitHub Releases 并打开下载页。

## 8. 安装与自签说明

发布的是**未签名 IPA**，不能直接安装到 iPhone，需要用你自己的 Apple ID 签名后安装：

- **自签工具**：可用 AltStore / SideStore / Sideloadly 等导入 IPA 签名安装。免费 Apple ID 签名的证书有效期为 7 天（到期需重签续期，签名工具通常可保留数据覆盖重签），且受免费账号同时激活应用数量与权限限制；付费开发者账号证书有效期一年。
- **Bundle ID 与 App Group**：默认 Bundle ID 为 `com.github.echoping07.kemaolife`，App Group 为 `group.com.github.echoping07.kemaolife`。免费自签工具若不支持原 App Group，可能会改写 Bundle ID / App Group 或移除相关 entitlement——这会影响小组件共享课表镜像（`Shared/AppGroup.swift` 读不到容器时回落 Documents 目录）。
- **NFC / 小组件 / 本地通知**：NFC 读取（`com.apple.developer.nfc.readersession.formats`）与 WidgetKit 扩展依赖签名配置是否允许对应 entitlement；若自签工具剥离了 NFC entitlement，「碰一碰」读取将不可用。以 Xcode 真机调试（自动签名）构建或付费开发者证书自签的兼容性最好。
- **升级覆盖**：尽量用同一签名工具、同一 Apple ID 与同一 Bundle ID 覆盖安装，避免 App Group / Keychain 访问组变化导致读不到原有凭据与快照（凭据在 Keychain `AfterFirstUnlockThisDeviceOnly`，卸载 App 可能一并删除）。
