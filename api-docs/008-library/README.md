# 图书馆 OPAC 接口（书目检索与我的图书馆）

> **状态**：已实测验证（2026-12-14）
> **更新**：2026-12-14
> **适用**：广东科贸职业学院图书馆书目检索系统（`http://125.216.195.70:8083`）与图书封面网关（`http://113.57.8.87:10018`）
> **接入范围**：**本项目接入书目检索、热门检索词、分馆列表、书目详情与馆藏复本、封面拉取（带默认占位图拦截）、当前借阅与续借、借阅历史、个人书架 CRUD 与架内书目收藏/移出**；不做预约、委托借阅、读者荐购、遗失/违章缴款、挂失、改密与评分/书评。

本文档是图书馆 OPAC 系统（IIS 10.0 / ASP.NET 4.0.30319）**协议事实的唯一来源**。所有示例值为占位符，真实学号、密码、Session Cookie 与个人借阅记录严禁入仓（见 [隐私与合规](../../docs/privacy.md)）。

---

## 1. 服务基地址与强制桌面 UA 约束

| 入口 | 地址 | 说明 |
|---|---|---|
| OPAC 主服务 | `http://125.216.195.70:8083` | 明文 HTTP，无 HTTPS 跳转；公网域名 `lib.gdkmxy.cn:8083` 在校外解析至不可达 IP，程序一律直连 `125.216.195.70:8083` |
| 封面网关 | `http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=<isbn>` | 第三方封面代理，返回 `302` 跳转（见 §5） |

> ⚠️ **必须携带桌面浏览器 `User-Agent`**：
> 若发送非桌面 UA（例如 Go 默认的 `Go-http-client/1.1`），对 `/SMJS/*`、`/SJXQ/*`、`/WDTSG/*` 的 `GET` 请求会被服务端 `302` 重定向到 `/Mobile/index`。
> 全部请求必须显式设置桌面浏览器 `User-Agent`（例如 `Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36`）。

---

## 2. 接口一览

| 模块 | 接口路径 | 方法 | 认证要求 | 返回格式 | 说明 |
|---|---|---|---|---|---|
| 弹窗登录 | `/WDTSG/LoginWindow` | `POST` | 否 | 文本 | `action=login`，DES-ECB 加密用户名与密码，成功返回空串 `""` 并下发 `ASP.NET_SessionId` |
| 会话判活 | `/WDTSG/LoginWindow?action=getLoading` | `GET` | 否 | 文本 | 已登录返回 `"1"`，匿名/失效返回 `"0"` |
| 退出登录 | `/WDTSG/LoginWindow?action=logout` | `GET` | 是 | 文本 | 注销当前 `ASP.NET_SessionId` 会话 |
| 书目检索 | `/SMJS/tableResultDetail` | `GET` | 否 | HTML | 简单检索（`js=0`）结果列表、分页与空结果提示 |
| 热门检索词 | `/SMJS/recentT` | `GET` | 否 | HTML | 近一月高频检索词与检索次数 |
| 馆藏地列表 | `/SMJS/jdjs` / `/SMJS/getGcd` | `GET`/`POST` | 否 | HTML/JSON | 馆藏地枚举字典（页面全量 `branchid` 列表） |
| 书目详情 | `/SJXQ/sjxq?refcode=<id>` | `GET` | 否 | HTML | `#marc11` 基础字段、`#myimg` 封面、文献类型与浏览次数 |
| 全部馆藏复本 | `/SJXQ/getallgc?refcode=<id>` | `GET` | 否 | JSON 数组 | 该书全部分馆复本明细（亦可通过 `POST /SMJS/tableResultDetail` `action=find` 获取） |
| 当前借阅 | `/WDTSG/dqjy` | `GET` | **是** | HTML | 当前在借图书列表（未登录 `302` → `/WDTSG/Login`） |
| 图书续借 | `/WDTSG/dqjy?action=xj&refcode=<renewId>` | `GET` | **是** | 文本 | 续借指定在借记录，成功返回 `""` |
| 借阅历史 | `/WDTSG/jyls?PageIndex=<N>&SetTakeNum=500` | `GET` | **是** | HTML | 历史借还记录与分页（未登录 `302` → `/WDTSG/Login`） |
| 我的书架列表 | `/WDTSG/wdsj` | `GET` | **是** | HTML | 个人书架列表、书目数与编辑/删除操作（未登录 `302` → `/WDTSG/Login`） |
| 书架管理 | `/WDTSG/wdsj` | `POST` | **是** | 文本 | `action=add\|edit\|del` 新建、编辑、删除书架，成功返回 `""` |
| 书架内书目 | `/WDTSG/wdsjmx?bsrefcode=<shelfId>` | `GET` | **是** | HTML | 指定书架内的收藏书目列表，支持 `PageIndex` / `SetTakeNum=500` |
| 移出书架单本书 | `/WDTSG/wdsjmx?bsrefcode=<shelfId>` | `POST` | **是** | 文本 | `action=del&refcode=<itemId>` 从指定书架移除单本书，成功返回 `""` |
| 详情页书架下拉 | `/SJXQ/getMySJ` | `POST` | **是** | JSON 数组 | 返回 `[{"REFCODE":...,"NAME":"..."}]`；**未登录也返回 `200 []`，不可单独用于判活** |
| 收藏至书架 | `/SJXQ/insertMySJ` | `POST` | **是** | 文本 | `sjRefcode=<shelfId>&refcode=<bookRefcode>`，成功返回 `""`；**未登录也返回 `200 ""`** |

---

## 3. 认证与会话失效判别

### 3.1 登录（`POST /WDTSG/LoginWindow`）

系统使用单 Cookie `ASP.NET_SessionId=<ASP.NET_SessionId>`（`HttpOnly; SameSite=Lax`）维持会话。推荐使用 `/WDTSG/LoginWindow`（无验证码）：

- **加密算法**：`DES/ECB/PKCS7Padding`
- **密钥（8 字节 UTF-8）**：`EBOOKLIB`
- **明文构造**：
  - `username`：`"aaaa" + strings.ToUpper(strings.TrimSpace(user))`
  - `password`：`"aaaa" + strings.TrimSpace(pass)`
- **编码**：标准 Base64
- **表单字段**：`action=login`、`username=<密文>`、`password=<密文>`、`idType=1`（注意 `LoginWindow` 中 `1` 表示证件号，与 `/WDTSG/Login` 中的 `2` 相反）

```bash
curl -s -i -c /tmp/lib.cookies -X POST 'http://125.216.195.70:8083/WDTSG/LoginWindow' \
  -H 'User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36' \
  --data-urlencode 'action=login' \
  --data-urlencode 'username=<Base64_DES_ECB_aaaa学号>' \
  --data-urlencode 'password=<Base64_DES_ECB_aaaa密码>' \
  --data-urlencode 'idType=1'
```

- **成功响应**：`HTTP 200`，响应正文为**空字符串 `""`**，响应头下发 `Set-Cookie: ASP.NET_SessionId=<ASP.NET_SessionId>`。
- **失败响应**：`HTTP 200` 且响应正文非空（如密码错误提示、`"4"` 入馆教育引导、`"7"` 邮箱验证提示）。上游文本必须先脱敏后再映射为 `4003`（认证失败）或 `1001`（业务提示），不得原样透传。
- **退出登录**：`GET /WDTSG/LoginWindow?action=logout`（携带桌面 UA 与 Cookie）。

### 3.2 会话存活与失效陷阱（必须逐条对照）

1. **受保护页面（`GET /WDTSG/dqjy`、`/WDTSG/jyls`、`/WDTSG/wdsj`、`/WDTSG/wdsjmx`）**：
   - 未登录或会话过期时，携带桌面 UA 请求会返回 **`HTTP 302` 且 `Location: /WDTSG/Login`**。
   - 客户端必须禁跟随重定向（使用 `NoRedirectDoer`）检查 `302 Location` 是否指向 `/WDTSG/Login`，命中时一律映射为 **`3002`（`CodeSessionExpired`）** 并触发一次自动重登。
   - **页面正文兜底判别陷阱**：已登录的个人中心页（`/WDTSG/dqjy`、`/WDTSG/jyls`、`/WDTSG/wdsj`、`/WDTSG/wdsjmx`）在公共页头与内联脚本中同样包含 `if (!CheckLogin()) { location.href = "/WDTSG/Login"; }` 以及「读者登录」/「修改密码」字样，**禁止**仅凭 `"/wdtsg/login"` 搭配「读者登录」或「密码」判定登录页，否则所有已登录页都会被误判为 `3002`。已登录页带个人中心侧栏标识 `id="usercentertd1"`，而真实 `/WDTSG/Login` 登录页含 `newlogin`、`checkCode`、`idType` 且不含 `usercentertd1`。
2. **`/SJXQ/getMySJ` 与 `/SJXQ/insertMySJ` 的假成功陷阱**：
   - 实测在**未登录**状态下，`POST /SJXQ/getMySJ` 仍返回 **`HTTP 200` + `[]`**，不会 `302`；
   - `POST /SJXQ/insertMySJ`（`sjRefcode=...&refcode=...`）在**未登录**状态下也返回 **`HTTP 200` + `""`**，与添加成功的响应完全无法区分！
   - **唯一安全规则**：调用 `/SJXQ/getMySJ` 或 `/SJXQ/insertMySJ` 之前，**必须先请求 `GET /WDTSG/LoginWindow?action=getLoading` 并确认响应体去空白后严格等于 `"1"`**；否则必须判定为会话失效（`3002`）并重新登录后再提交。

---

## 4. 书目检索、热门词与详情（公开接口，无需登录）

### 4.1 简单检索（`GET /SMJS/tableResultDetail`）

```bash
curl -sG 'http://125.216.195.70:8083/SMJS/tableResultDetail' \
  -H 'User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36' \
  --data-urlencode 'marc_ctype=0' \
  --data-urlencode 'SearchColunm=grp_21' \
  --data-urlencode 'match_flag=2' \
  --data-urlencode 'ltzt=1' \
  --data-urlencode 'js=0' \
  --data-urlencode 'strText=Python' \
  --data-urlencode 'branchid=' \
  --data-urlencode 'PageIndex=1' \
  --data-urlencode 'SetTakeNum=20'
```

> 注意：参数名 `SearchColunm`（`n` 在 `m` 前）为服务端原拼写，必须原样发送。

| 参数 | 取值 | 说明 |
|---|---|---|
| `marc_ctype` | `0` | 全部语种 |
| `SearchColunm` | `grp_21` / `grp_02` / `grp_03` / `grp_04` / `grp_05` / `grp_08` / `grp_07` / `grp_16` | 依次对应：正题名（`title`）、题名（`any_title`）、责任者（`author`）、主题（`subject`）、标准号 ISBN/ISSN（`isbn`）、索书号（`call_no`）、分类号（`class_no`）、条码号（`barcode`） |
| `match_flag` | `2` | 任意匹配（`0` 前方一致、`1` 完全匹配、`2` 任意匹配） |
| `ltzt` | `0` / `1` / `2` | `0` 仅可借图书、`1` 馆藏图书（默认）、`2` 所有文献 |
| `js` | `0` | 简单检索（无需 Session） |
| `strText` | `<关键词>` | 检索词 |
| `branchid` | `""` 或 `<馆藏地代码>` | 馆藏地筛选（见 §4.2） |
| `PageIndex` | 正整数（默认 `1`） | 页码 |
| `SetTakeNum` | `20` / `30` / `50` / `100` / `200` / `500` | 每页条数 |

**HTML 结构解析要点**：

- **命中列表**：每条书目位于 `<div class="book_list_info">...</div>`：
  - 封面：`<div class="bookface"><img src="http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=978-7-121-43089-3"></div>`（可从中提取 `isbn`）。
  - 标题行：`<h3><span style="margin-right:20px;">专著</span><a target="_blank" href="/SJXQ/sjxq?refcode=900141479">1.高阶Python.代码精进之路</a>&nbsp;&nbsp;     TP312/75  </h3>`（注意 `<a>` 内序号 `N.` 由服务端输出且可能跳号，解析时需剥离前导 `^\d+\.`；`</a>` 之后为索书号）。
  - 复本与出版信息：`<p style="margin-top:5px;">` 内含 `<span ...>馆藏复本：3<br>可借复本：3</span>`、责任者 `<br />`、出版社与出版年（由 `&nbsp;&nbsp;` 分隔）。
- **分页**：`<div class="pagelist">页码：<b>1</b>/<b>57</b>页...</div>`（页面仅给出当前页与总页数，不给出总命中条数）。
- **空结果**：当无匹配结果时，页面不包含 `.book_list_info` 与 `.pagelist`，而是渲染 `<div class="nofound_box"><h4>没有查到任何数据！</h4>...</div>`。

### 4.2 馆藏地代码表（`branchid`）

检索页 `/SMJS/jdjs`（及分面接口 `POST /SMJS/getGcd`）提供的全量馆藏地选项（按代码 / 名称字典匹配）：

| 代码 | 馆藏地名称 | 代码 | 馆藏地名称 |
|---|---|---|---|
| `SJYL` | 白云报刊阅览室 | `000211` | 清远开架书库2 |
| `SJGK` | 白云过刊阅览室 | `000218` | 清远开架书库3 |
| `SJGJ` | 白云教材工具书库 | `000212` | 清远密集书库 |
| `MJSK` | 白云密集书库 | `000234` | 清远密集书库（104） |
| `SJSK` | 白云书库 | `000223` | 热门图书专柜（二楼大厅） |
| `ZRKX` | 白云书库2 | `000215` | 商贸学院分馆 |
| `CWTC` | 茶文献特藏室 | `SWZL` | 生物资料室 |
| `000219` | 党建资料室 | `FHSK` | 食品生物学院分馆 |
| `000220` | 东侧走廊书架 | `000226` | 特藏室 |
| `000235` | 二楼南大堂书展区 | `000227` | 剔旧库 |
| `000233` | 广州远智教育科技有限公司 | `WSYL` | 天河报刊阅览室 |
| `000229` | 纪检室 | `WSSK` | 天河书库 |
| `000210` | 教材开发中心503 | `000221` | 西侧走廊书架 |
| `SZZL` | 马克思主义学院分馆（五号楼316） | `000222` | 信息学院智谷书吧 |
| `000231` | 青禾荐书专列 | `XSC` | 学生处 |
| `000209` | 清远报刊阅览室 | `000213` | 一站式社区 |
| `000214` | 清远过刊室 | `000225` | 艺术设计学院分馆 |
| `000230` | 清远教材资料室 | `208` | 质量管理办公室 |
| `D001` | 清远开架书库1 | `000232` | 致知荐书专列 |
| `000224` | 主题图书专柜（二楼自习区圆形木质书架） | `000217` | 组织宣传统战部 |

### 4.3 热门检索词（`GET /SMJS/recentT`）

无需参数与登录，返回 `<div class="his_hot_s">` 容器内的热门词链接：

```html
<div class="layui-input-inline ">
  <a onclick="javascript:searchT($(this));" attr="东野圭吾" style="cursor:pointer;" title="东野圭吾">东野圭吾&nbsp;&nbsp;(查询314次)</a>
</div>
```

提取 `attr`（检索词）与括号内的查询次数 `count`。

### 4.4 书目详情与全量馆藏复本（`GET /SJXQ/sjxq`、`GET /SJXQ/getallgc`）

1. **书目详情（`GET /SJXQ/sjxq?refcode=<id>`）**：
   - 顶部状态条：`<div class="typeBox find_font">文献类型：<strong class="red">专著</strong>　浏览次数：<strong class="red">7</strong></div>`
   - 封面图片：`<img id="myimg" src="http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=..." />`
   - 基础书目字段（`<ul id="marc11">`）：逐条为 `<li style="display:block;"><span>字段名:</span><i>值</i></li>`（注意实测中 `<span>出版社</span>` **没有冒号**，其余字段名如 `题名:`、`责任者:`、`出版年:`、`ISBN:`、`定价:`、`载体形态项:`、`个人责任者:`、`学科主题:`、`中图法分类号:`、`提要文摘附注:`、`统一资源定位(URL):` 末尾带 `:`，解析时需统一去除尾部冒号与空白）。
   - 评价票数：`#totalCount` 内文本为评价人数。
2. **全部馆藏复本（`GET /SJXQ/getallgc?refcode=<id>`）**：

```json
[
  {
    "SEARCHCODE": "TP312/75",
    "BARCODE": "0934599",
    "MAGAZINENUM": "-",
    "BRANCHNAME": "清远开架书库2",
    "SHFNUM": "-",
    "STATE": "可借",
    "LTZT": "在馆",
    "LTLX": "中文图书"
  }
]
```

- 无复本时返回 `[]`。
- 判定某册是否可借：`STATE == "可借"` 且 `LTZT == "在馆"`。
- 同构接口：`POST /SMJS/tableResultDetail`（`action=find&id=<refcode>&barchid=`）返回相同结构的 JSON 数组。

---

## 5. 图书封面网关与占位图拦截

书目卡片与详情页中的封面 URL 为：

```text
http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=<isbn>
```

实测跳转行为：

| 场景 | 首跳响应（`113.57.8.87:10018`） | 说明 |
|---|---|---|
| 存在封面 | `302` → `Location: https://newcover.ytzhihui.com/...` | 随后跳转 `200 image/jpeg` 真实封面图 |
| 无封面 / 无效 ISBN | `302` → `Location: http://www.cxznlibwx.com:8084/images/fengmian/index.jpg` | **不返回 404**，而是跳转到上游默认占位图 |

客户端拉取封面规则：

1. ISBN 为空时**不发起请求**，直接展示本地原生默认封面。
2. 发起首跳请求时**禁止自动跟随重定向**（`NoRedirectDoer`），检查 `Location`：
   - 若 `Location` 包含 `fengmian/index.jpg`（或状态码非 `302`/`200`），判定为「无封面」，**不继续请求 `cxznlibwx.com`**，直接渲染本地原生兜底封面。
   - 若 `Location` 指向有效封面地址（如 `https://...`），再拉取图片字节并校验非空 / 图片格式。
3. 在 Android 端，Kotlin 封面加载器经 `HttpURLConnection` 首跳访问封面网关，因此 `network_security_config.xml` 只需将明文白名单授予 `113.57.8.87`，无需放行 `cxznlibwx.com`。

---

## 6. 个人中心与读写接口（需登录）

> 以下页面在未登录时均返回 `HTTP 302` → `/WDTSG/Login`（需使用桌面 UA + `NoRedirectDoer` 判活）。

### 6.1 当前借阅与续借（`/WDTSG/dqjy`）

- **列表**：`GET /WDTSG/dqjy`
  - HTML 表格共 8 列：`<th>`（复选框/序号） | `条码号` | `题名`（若为馆藏链接则含 `/SJXQ/sjxq?refcode=<bookRefcode>`） | `责任者` | `借阅日期` | `应还时间` | `已续借次数` | `操作`（含续借触发 ID `<renewId>`）。
- **续借**：`GET /WDTSG/dqjy?action=xj&refcode=<renewId>`
  - `HTTP 200` 且正文为空串 `""` 表示续借成功；
  - 正文非空为业务失败提示（如超过最大续借次数、未到续借窗口或超期），必须脱敏后映射为 `1001`。

### 6.2 借阅历史（`/WDTSG/jyls`）

- **列表**：`GET /WDTSG/jyls?PageIndex=<N>&SetTakeNum=500`
  - HTML 表格共 7 列：`<th>` | `条码号` | `题名`（含 `<a href="/SJXQ/sjxq?refcode=<bookRefcode>">`） | `责任者` | `借阅日期` | `归还日期` | `馆藏地`。
  - 分页位于 `<div class="pagelist">页码：<b>cur</b>/<b>total</b>页</div>`。

### 6.3 个人书架与架内书目（`/WDTSG/wdsj`、`/WDTSG/wdsjmx`、`/SJXQ/insertMySJ`）

| 操作 | 方法与路径 | 参数 | 成功响应 |
|---|---|---|---|
| 书架列表 | `GET /WDTSG/wdsj` | 无 | HTML 6 列表格：`<th>` \| `书架名称`（含 `<a href="/WDTSG/wdsjmx?bsrefcode=<shelfId>">`） \| `书目数` \| `创建日期` \| `备注` \| `操作`（含 `edit(<shelfId>)` / `del(<shelfId>)`） |
| 新建书架 | `POST /WDTSG/wdsj` | `action=add&name=<name>&cment=<remark>` | `HTTP 200` + `""` |
| 编辑书架 | `POST /WDTSG/wdsj` | `action=edit&name=<name>&cment=<remark>&refcode=<shelfId>` | `HTTP 200` + `""` |
| 删除书架 | `POST /WDTSG/wdsj` | `action=del&refcode=<shelfId>` | `HTTP 200` + `""` |
| 架内书目列表 | `GET /WDTSG/wdsjmx?bsrefcode=<shelfId>` | 可选 `PageIndex=<N>&SetTakeNum=500` | HTML 7 列表格：`<th>` \| `题名`（含 `<a href="/SJXQ/sjxq?refcode=<bookRefcode>">`） \| `责任者` \| `出版社` \| `出版年` \| `索书号` \| `操作`（含 `del(<itemId>)`） |
| 移出架内单本书 | `POST /WDTSG/wdsjmx?bsrefcode=<shelfId>` | `action=del&refcode=<itemId>` | `HTTP 200` + `""` |
| 收藏书籍到书架 | `POST /SJXQ/insertMySJ` | `sjRefcode=<shelfId>&refcode=<bookRefcode>` | **前置必查 `getLoading == "1"`**；成功 `HTTP 200` + `""`（重复收藏同一书架具有幂等性，同样返回 `""`） |

---

## 7. Go 标准库示例：登录判活、书目检索与封面占位图检测

```go
package main

import (
	"context"
	"crypto/des"
	"encoding/base64"
	"fmt"
	"io"
	"log"
	"net/http"
	"net/http/cookiejar"
	"net/url"
	"os"
	"regexp"
	"strings"
	"time"
)

const (
	opacBase  = "http://125.216.195.70:8083"
	coverBase = "http://113.57.8.87:10018/requestroot/getfmbyis.ashx"
	desktopUA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
)

func desECBEncrypt(plain string) (string, error) {
	block, err := des.NewCipher([]byte("EBOOKLIB"))
	if err != nil {
		return "", err
	}
	src := []byte("aaaa" + plain)
	bs := block.BlockSize()
	pad := bs - len(src)%bs
	padded := make([]byte, len(src)+pad)
	copy(padded, src)
	for i := len(src); i < len(padded); i++ {
		padded[i] = byte(pad)
	}
	out := make([]byte, len(padded))
	for off := 0; off < len(padded); off += bs {
		block.Encrypt(out[off:off+bs], padded[off:off+bs])
	}
	return base64.StdEncoding.EncodeToString(out), nil
}

func doReq(ctx context.Context, cli *http.Client, method, rawURL string, body io.Reader, contentType string) (*http.Response, error) {
	req, err := http.NewRequestWithContext(ctx, method, rawURL, body)
	if err != nil {
		return nil, err
	}
	req.Header.Set("User-Agent", desktopUA)
	if contentType != "" {
		req.Header.Set("Content-Type", contentType)
	}
	return cli.Do(req)
}

func resolveCoverURL(ctx context.Context, isbn string) (string, bool, error) {
	if strings.TrimSpace(isbn) == "" {
		return "", false, nil
	}
	noRedirect := &http.Client{
		Timeout: 10 * time.Second,
		CheckRedirect: func(*http.Request, []*http.Request) error {
			return http.ErrUseLastResponse
		},
	}
	resp, err := doReq(ctx, noRedirect, http.MethodGet, coverBase+"?isbn="+url.QueryEscape(isbn), nil, "")
	if err != nil {
		return "", false, err
	}
	defer resp.Body.Close()
	if resp.StatusCode/100 != 3 {
		return "", false, nil
	}
	loc := resp.Header.Get("Location")
	if loc == "" || strings.Contains(loc, "fengmian/index.jpg") {
		return "", false, nil
	}
	return loc, true, nil
}

func main() {
	ctx := context.Background()
	jar, _ := cookiejar.New(nil)
	cli := &http.Client{
		Jar:     jar,
		Timeout: 15 * time.Second,
		CheckRedirect: func(*http.Request, []*http.Request) error {
			return http.ErrUseLastResponse
		},
	}

	// 1. 公开检索示例（无需登录，必须携带桌面 UA）
	q := url.Values{
		"marc_ctype":   {"0"},
		"SearchColunm": {"grp_21"},
		"match_flag":   {"2"},
		"ltzt":         {"1"},
		"js":           {"0"},
		"strText":      {"Python"},
		"PageIndex":    {"1"},
		"SetTakeNum":   {"20"},
	}
	resp, err := doReq(ctx, cli, http.MethodGet, opacBase+"/SMJS/tableResultDetail?"+q.Encode(), nil, "")
	if err != nil {
		log.Fatal(err)
	}
	raw, _ := io.ReadAll(io.LimitReader(resp.Body, 4<<20))
	resp.Body.Close()
	reBook := regexp.MustCompile(`<a target="_blank" href="/SJXQ/sjxq\?refcode=(\d+)">([^<]+)</a>`)
	for _, m := range reBook.FindAllStringSubmatch(string(raw), 3) {
		fmt.Printf("命中书目: refcode=%s title=%s\n", m[1], m[2])
	}

	// 2. 封面网关占位图检测示例
	if coverURL, ok, err := resolveCoverURL(ctx, "000-0-000-00000-0"); err == nil {
		fmt.Printf("无效 ISBN 封面结果: hasCover=%v url=%q\n", ok, coverURL)
	}

	// 3. 如提供环境变量，演示 DES-ECB 登录与 getLoading 判活（然后立即退出）
	user, pass := os.Getenv("GDKM_LIB_USER"), os.Getenv("GDKM_LIB_PASS")
	if user == "" || pass == "" {
		return
	}
	eu, err := desECBEncrypt(strings.ToUpper(strings.TrimSpace(user)))
	if err != nil {
		log.Fatal(err)
	}
	ep, err := desECBEncrypt(strings.TrimSpace(pass))
	if err != nil {
		log.Fatal(err)
	}
	form := url.Values{"action": {"login"}, "username": {eu}, "password": {ep}, "idType": {"1"}}
	lr, err := doReq(ctx, cli, http.MethodPost, opacBase+"/WDTSG/LoginWindow", strings.NewReader(form.Encode()), "application/x-www-form-urlencoded")
	if err != nil {
		log.Fatal(err)
	}
	lb, _ := io.ReadAll(io.LimitReader(lr.Body, 4096))
	lr.Body.Close()
	if lr.StatusCode != http.StatusOK || len(lb) > 0 {
		log.Fatalf("登录未成功: status=%d", lr.StatusCode)
	}
	gr, err := doReq(ctx, cli, http.MethodGet, opacBase+"/WDTSG/LoginWindow?action=getLoading", nil, "")
	if err != nil {
		log.Fatal(err)
	}
	gb, _ := io.ReadAll(io.LimitReader(gr.Body, 64))
	gr.Body.Close()
	fmt.Printf("getLoading 判活: %q\n", strings.TrimSpace(string(gb)))

	if outResp, err := doReq(ctx, cli, http.MethodGet, opacBase+"/WDTSG/LoginWindow?action=logout", nil, ""); err == nil {
		outResp.Body.Close()
	}
}
```
