# NFC 碰一碰标签触发（NFC NDEF Tag Trigger）

> **状态**：基于 NFC Forum RTD-URI 1.0 与 Android NFC `enableReaderMode` / `NDEF_DISCOVERED` / `ACTION_VIEW` 规范实现
> **更新**：2026-12-20
> **适用**：Android 端「服务 → NFC」分组与桌面快捷方式，以及 iOS 端「服务 → NFC」与快捷指令；Windows 与 CLI 不提供

**这不是后端查询协议：全部动作均在 Android 本机 Kotlin 呈现层完成，不发任何网络请求、不携带教务/图书馆凭据、不新增 Go 门面 `op`、不驻留后台服务。本能力用于读取并复用无源 NFC 碰一碰贴纸（如洗衣机、饮水机等设备上的支付宝/微信/网页 NDEF 标签），不提供实体门禁卡/校园卡固定 UID 或 MIFARE 扇区模拟。**

---

## 1. 核心事实

| 项 | 值 |
|---|---|
| 读卡方式 | 在「读取 NFC 标签」底部弹层打开且页面处于 `RESUMED` 的**整个期间**保持前台 `NfcAdapter.enableReaderMode`（`NFC_A \| NFC_B \| NFC_F \| NFC_V \| NFC_BARCODE`），读取成功切入保存表单后继续保持激活并由回调静默吞掉后续贴卡事件，避免用户尚未移开标签即触发系统 NFC 跳转外部 App；仅在弹层关闭或切后台时 `disableReaderMode`。Manifest **不注册**全局 NFC `intent-filter`，不抢占系统公交卡/门禁卡刷卡 |
| 权限与硬件声明 | `android.permission.NFC`（普通权限，零运行时弹窗）+ `<uses-feature android:name="android.hardware.nfc" android:required="false" />`（无 NFC 硬件设备照常可装，点击添加时提示不支持） |
| 支持的标签形态 | 标准 NDEF 标签：URI 记录（`RTD_URI` / `TNF_ABSOLUTE_URI`）、可选 Android Application Record（AAR：`TNF_EXTERNAL_TYPE` + `android.com:pkg`）、`TNF_MIME_MEDIA` 记录、`RTD_TEXT` 中的合法 URL 回退 |
| 不支持的形态 | 空白标签、非 NDEF 加密门禁卡/校园卡（无可用链接或应用记录）、以及仅含高危 scheme 的标签；读取时明确提示并拒收 |
| 静态贴纸与动态标签边界 | 机身粘贴的无源静态 NDEF 贴纸保存后可长期重复触发；带动态加密芯片的有源收银台标签（如一次性时效签名 URL）受服务端防重放限制，过期后需重新贴卡 |
| 触发方式 | 隐式/钉包名 `Intent`（`ACTION_NDEF_DISCOVERED` / `ACTION_VIEW`）；仅能判定本机是否存在可响应 Activity，目标 App 打开后的内部业务状态这里不可见 |

---

## 2. NDEF 解析规范

读取到 `Tag` 后通过 `Ndef.get(tag)` 优先取 `cachedNdefMessage`，缺失时 `connect()` 读取 `ndefMessage` 并在 `finally` 关闭连接；同时保留 `NdefMessage.toByteArray()` 的 Base64 编码供高保真触发复用。

| NDEF 记录类型 | 判定条件 | 提取字段 |
|---|---|---|
| Well-Known URI | `tnf = 0x01`（`TNF_WELL_KNOWN`），`type = "U"` | 首字节按 NFC Forum RTD-URI 1.0 前缀表（`0x00`–`0x23`，如 `0x04` → `https://`）展开并拼接剩余 UTF-8 字节为 `uri` |
| Absolute URI | `tnf = 0x03`（`TNF_ABSOLUTE_URI`） | 按规范从 `type` 读取 UTF-8 URI，兼容少数写入 `payload` 的实现 |
| Android Application Record（AAR） | `tnf = 0x04`（`TNF_EXTERNAL_TYPE`），`type = "android.com:pkg"` | `payload` UTF-8 文本校验合法包名格式后存为 `aarPackage`（如 `com.eg.android.AlipayGphone`、`com.tencent.mm`） |
| MIME Media | `tnf = 0x02`（`TNF_MIME_MEDIA`） | 规范化小写 `type`（含 `/`、无空白/控制符）存为 `mimeType` |
| Well-Known Text（兜底） | `tnf = 0x01`，`type = "T"` | 仅在无 URI 记录时解码（支持 UTF-8 / UTF-16），若整段文本为合法安全 URI 则回退采纳为 `uri` |

**准入条件**：解析结果必须至少满足「含合法安全 `uri`」或「同时含 `mimeType` 与非空 `rawNdefBase64`」，否则视为不支持并拒绝保存。

### 安全校验（入库与触发双重校验）

- `uri` 长度上限 4096 字符，禁止空白符与 ASCII 控制字符，必须具备合法 RFC 3986 scheme；`http` / `https` 必须含非空 host。
- **高危 scheme 黑名单（一律拦截）**：`file`、`content`、`intent`、`javascript`、`data`、`blob`、`android-app`、`about`、`vbscript`。
- `aarPackage` 必须匹配 `^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$`（长度 3–128）。

---

## 3. 触发回退链

很多碰一碰贴纸（例如洗衣机上的支付宝碰一碰贴纸）由「`https://ur.alipay.com/<tag-token>` + AAR `com.eg.android.AlipayGphone`」组成。若丢弃 AAR 仅发无包名 `ACTION_VIEW`，系统可能用浏览器打开而无法直接唤起目标 App。触发按以下顺序逐条 `startActivity`，首个成功即止：

### 情况 A：含安全 `uri` 且带 `aarPackage`

1. 若存有 `rawNdefBase64`：`ACTION_NDEF_DISCOVERED` + `data = uri` + `setPackage(aarPackage)` + `EXTRA_NDEF_MESSAGES`（还原 Android 系统 NFC 分发器的原生行为）。
2. `ACTION_VIEW` + `data = uri` + `setPackage(aarPackage)`（兼容 App Links 与私有 scheme 注册）。
3. `ACTION_VIEW` + `data = uri`（不钉包名，回退系统默认处理器 / 浏览器）。
4. 若存有 `rawNdefBase64`：`ACTION_NDEF_DISCOVERED` + `data = uri` + `EXTRA_NDEF_MESSAGES`（不钉包名兜底）。

### 情况 B：含安全 `uri` 但无 `aarPackage`

1. 若 `uri` 命中已知 App 私有 scheme（如 `alipays://` → `com.eg.android.AlipayGphone`、`weixin://` → `com.tencent.mm`、`taobao://`/`tbopen://` → `com.taobao.taobao`、`pinduoduo://` → `com.xunmeng.pinduoduo`），先尝试钉包名 `ACTION_VIEW`。
2. `ACTION_VIEW` + `data = uri`（不钉包名）。
3. 若存有 `rawNdefBase64`：`ACTION_NDEF_DISCOVERED` + `data = uri` + `EXTRA_NDEF_MESSAGES`（不钉包名）。

### 情况 C：纯 MIME 标签（无 `uri`，含 `mimeType` + `rawNdefBase64`）

1. 若带 `aarPackage`：`ACTION_NDEF_DISCOVERED` + `type = mimeType` + `setPackage(aarPackage)` + `EXTRA_NDEF_MESSAGES`。
2. `ACTION_NDEF_DISCOVERED` + `type = mimeType` + `EXTRA_NDEF_MESSAGES`（不钉包名）。

全部尝试失败时只给出本机通用提示（不含上游/底层异常细节），不崩溃、不静默。

---

## 4. 桌面快捷方式与透明中转安全边界

- **快捷方式 ID**：`nfc_<uuid>`，与记录永久绑定。
- **快捷方式图标**：采用离屏动态绘制的 `432×432px` 高清 `AdaptiveBitmap`（Android 8.0+；Android 7.x 降级为 `192×192px` 圆角矩形位图）：背景铺满 315° 斜向高对比度随机双色渐变（WCAG 相对 `#FFFFFF` 对比度 ≥ 4.5:1，尽量避开已有记录色相），前景居中在 `66dp` 安全区内绘制与 App 内一致的 Tabler 场景图标（纯白描边，缩放与线宽对齐身份码快捷方式）。
- **透明中转 Activity（`NfcTrampolineActivity`）**：无界面、不进最近任务、不初始化 Go 门面、0 网络请求。Intent 仅携带 `action = com.github.echoping07.kemaolife.action.TRIGGER_NFC_TAG` 与本地 `nfc_tag_id`，中转页校验 action 与 ID 后从本机私有存储查询记录再触发，**不接受外部传入任意 URI**，避免成为开放跳转跳板。
- **生命周期同步**：记录重命名、更换场景图标或更换快捷方式底色时调用 `ShortcutManagerCompat.updateShortcuts` 同步更新桌面图标；删除记录时调用 `ShortcutManagerCompat.disableShortcuts` 同步禁用已固定快捷方式。

---

## 5. 本机存储与隐私边界

| 项 | 要求 |
|---|---|
| 落盘位置 | `filesDir/nfc_tags.json`（`version = 1`，临时文件 + 原子 rename 写入），受 `allowBackup=false` 与 `data_extraction_rules.xml`（`domain="root"`）保护 |
| 账号隔离 | 属于用户本机快捷工具数据，与教务/图书馆凭据完全隔离，切换账号或清空教务/图书馆快照时**不清空** |
| 展示脱敏 | 服务页列表副标题只显示精简目标（如 `支付宝 · ur.alipay.com` 或域名），不在主列表平铺冗长查询参数；原始链接仅在管理弹层主动查看/复制 |
| 隐私与日志 | 不写系统日志、不进 Go 请求日志、不向任何远端上传（P1 / P2 / P4） |
