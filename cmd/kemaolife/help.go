package main

import (
	"fmt"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// 帮助文本是纯文本，不进 JSON 信封（docs/contract.md §2）。

const rootHelp = `kemaolife —— 课表、成绩、空教室、十项全能、图书馆检索与电费查询（CLI，供 agent 使用；支持 linux / darwin）

用法:
  kemaolife <命令> [参数] [全局参数]

命令:
  config init                                      交互录入学号与教务密码（配置权限 0600）
  config set customercode <代码>                   覆盖内置学校代码（默认 3126，仅 wanxiao）
  config set electricity-provider <wanxiao|qydkcz> 设置电费楼栋体系（默认 wanxiao）
  config set electricity-room <房间号>             设置 7–10 栋宿舍房间号（qydkcz 必填，可由链接 meterId 补全）
  config set electricity-wechat-id <链接|openId|wechatUserId>  设置 7–10 栋微信电费凭证（qydkcz 必填，省略参数则交互输入）
  config set electricity-account                   交互配置独立电费学号与密码，或留空恢复继承教务
  config show                                      显示配置状态（学号、密码、学校代码、房间号与微信电费凭证脱敏）
  timetable                         查询当日课表（等价于 timetable today）
  timetable sync                    登录教务并刷新快照
  timetable today                   查询当日课表
  timetable week [N]                查询第 N 周课表，省略 N 为当周
  timetable date <YYYY-MM-DD>       查询指定日期课表
  grades [--term <YYYY-YYYY-N>] [--failed]  查询课程成绩（默认先刷新）
  grades sync                       刷新教务成绩快照（与课表共享教务会话）
  classroom [选项]                  实时按需查询空教室（不回落离线占座缓存）
  classroom meta [--campus <名/ID>] [--refresh]  查询空教室学期/校区/节次/教学楼字典
  tenskills [--module <五育>] [--kind <all|regular|required>]  查询十项全能（默认先刷新）
  tenskills sync                    刷新十项全能快照
  library search <关键词> [选项]    图书馆公开馆藏检索（无需登录）
  library detail <refcode>          图书馆公开书目详情与馆藏复本
  electricity [--month YYYY-MM]     wanxiao 返回余额与每日用量；qydkcz 仅返回剩余电量（--month 报 1001）
  electricity today                 仅 wanxiao 支持（今日累计用量）；qydkcz 下报 1001
  help <命令>                       查看子命令帮助

全局参数:
  --json             stdout 只输出 JSON 信封，诊断信息走 stderr
  --config <path>    指定配置文件（linux / darwin 默认 ~/.config/kemaolife/config.json）
  --timeout <dur>    单次网络超时上限（默认 30s，示例 30s / 1m；可放命令后）
  --verbose          诊断信息输出到 stderr（仅错误类别 / 耗时 / 状态码）
  --version          输出版本号（不联网、不读配置）
  --help             输出本帮助
  -h / -v            --help / --version 别名；支持 --flag=value 与 -- 终止符

退出码:
  0 成功  1 业务失败  2 参数错误  3 凭据缺失或会话失效  4 网络或接口不可用

说明:
  课表、成绩与十项全能查询每次先联网刷新，成功用最新快照（stale:false）；断网时
  沿用旧快照并标 stale:true + syncedAt，退出码仍为 0。* sync 只刷新不查询。
  空教室（classroom）、图书馆公开检索（library）与电费均为实时按需查询，不使用业务
  缓存冒充最新结果；wanxiao 电费数据约有 1 天延迟（输出「数据截至」），qydkcz（7–10 栋）
  仅返回实时剩余电量（输出「查询时间」）。
`

func printHelp(w interface{ Write([]byte) (int, error) }) {
	fmt.Fprint(w, rootHelp)
}

func cmdHelp(args []string) error {
	if len(args) == 0 {
		printHelp(stdout)
		return nil
	}
	text, ok := commandHelp[args[0]]
	if !ok {
		return model.NewError(model.CodeInvalidArgument,
			"未知子命令 "+quote(args[0])+"，执行 kemaolife --help 查看用法")
	}
	writeStdout(text)
	return nil
}

var commandHelp = map[string]string{
	"config": `config —— 配置管理

  kemaolife config init
      交互录入学号与教务密码，写入 <配置文件>（权限 0600），并清理旧的 7–10 栋电费会话。
      默认关闭回显（无法关闭时 stderr 明确警告「输入可能被看到」后继续读取）、不进命令行参数、不写日志。

  kemaolife config set customercode <学校代码>
      覆盖学校代码内置默认值（仅 wanxiao 电费接口使用）。

  kemaolife config set electricity-provider <wanxiao|qydkcz>
      设置电费楼栋体系（默认 wanxiao，1–6 栋 / 11 栋；qydkcz 为 7–10 栋），并清理旧的电费会话。

  kemaolife config set electricity-room <房间号>
      设置 7–10 栋宿舍房间号（qydkcz 必填，格式 <楼栋>-<房间>，也可由微信电费链接里的 meterId
      在房间号为空时自动补全）；对外输出恒脱敏为 ****。

  kemaolife config set electricity-wechat-id <链接|openId|wechatUserId>
      设置 7–10 栋微信电费凭证（qydkcz 必填，支持微信电费页面完整链接 / 纯 openId / 24 位加密
      wechatUserId 三种形态）；省略取值时交互输入（终端下关闭回显，空值报 2001）。
      保存成功后清理旧的电费会话与微信身份缓存，对外输出恒脱敏为 ****。

  kemaolife config set electricity-account
      交互录入独立电费学号与密码（不接受命令行参数），直接留空恢复继承教务账号与密码，
      并清理旧的电费会话。

  kemaolife config show
      显示配置状态；学号、密码、学校代码与宿舍房间号恒显示为 ****；微信电费凭证非空时
      显示 ****、未配置时留空。

  支持的参数: --json --config <path>
`,
	"timetable": `timetable —— 课表查询

  kemaolife timetable                 当日课表
  kemaolife timetable sync            登录教务并刷新快照（1 登录 + 2 请求）
  kemaolife timetable today           当日课表
  kemaolife timetable week [N]        第 N 周课表；省略 N 为当周
  kemaolife timetable date YYYY-MM-DD 指定日期课表

  每次查询先联网刷新（含可选的会话探活），刷新失败才回落旧快照（stale:true）。
  刷新失败且无旧快照时才报错（退出码 3 或 4）。非学期内日期、当周不可解析
  均返回 inSemester:false 与空 entries（退出码 0），不产生 1002。

  支持的参数: --json --config <path> --timeout <dur>
`,
	"grades": `grades —— 课程成绩查询

  kemaolife grades [--term <YYYY-YYYY-N>] [--failed]
  kemaolife grades sync

  默认先联网刷新成绩快照（与课表共享教务会话），刷新成功输出最新数据
  （stale:false）；刷新失败且有旧快照时自动回落旧快照（stale:true + syncedAt，
  退出码仍为 0）。无旧快照时才按错误码映射退出。grades sync 只刷新不查询，
  失败直接报错（不回落）。

  参数:
    --term <YYYY-YYYY-N>   按开课学期筛选（如 2025-2026-1）
    --failed               仅显示不及格 / 未通过课程（跳过未评教条目）

  支持的参数: --json --config <path> --timeout <dur>
`,
	"classroom": `classroom —— 空教室实时查询

  kemaolife classroom [--campus <名/ID>] [--building <名/ID>] [--week <N>] [--weekday <1-7>] [--date <YYYY-MM-DD>] [--slots <0102,0304>] [--keyword <关键字>]
  kemaolife classroom meta [--campus <名/ID>] [--refresh]

  空教室为实时按需查询，不回落离线占座缓存（与课表共享教务会话）；metadata
  默认复用本地缓存，传 --refresh 强制联网更新。未指定周次与日期时默认查当天
  （学期内按当周+当天星期，非学期或无课表快照按今日日期）；未指定大节时按当前
  时间自动选当前/下一大节。--week/--weekday 与 --date 互斥。

  参数:
    --campus <名/ID>       按校区名称或编号筛选（meta 带此项时附带教学楼列表）
    --building <名/ID>     按教学楼名称或编号筛选
    --week <N>             教学周次（1-30，与 --date 互斥）
    --weekday <1-7>        星期（1-7，与 --date 互斥）
    --date <YYYY-MM-DD>    指定日期（与 --week/--weekday 互斥）
    --slots <0102,0304>    大节编码，逗号分隔或重复传参（支持 0102..1112 及简写 1-6 / 1-2..11-12）
    --keyword <关键字>     按教室名称或类型在本地做关键字过滤
    --refresh              仅限 classroom meta：强制联网刷新元数据与教学楼字典

  支持的参数: --json --config <path> --timeout <dur>
`,
	"tenskills": `tenskills —— 十项全能（第二课堂 / 五育十项）查询

  kemaolife tenskills [--module <德育|智育|体育|美育|劳育>] [--kind <all|regular|required>]
  kemaolife tenskills sync

  默认先联网刷新十项全能快照，刷新成功输出最新数据（stale:false）；
  刷新失败且有旧快照时自动回落旧快照（stale:true + syncedAt，退出码仍为 0）。
  无旧快照时才按错误码映射退出。tenskills sync 只刷新不查询，失败直接报错
  （不回落）。

  参数:
    --module <五育>                 按模块筛选：德育 / 智育 / 体育 / 美育 / 劳育
    --kind <all|regular|required>   按类别筛选：all（全部）/ regular（常规加扣分）/ required（必修项目）

  支持的参数: --json --config <path> --timeout <dur>
`,
	"library": `library —— 图书馆公开馆藏检索与详情查询

  kemaolife library search <关键词> [--field <字段>] [--available] [--branch <馆藏地名或代码>] [--page <N>] [--size <N>]
  kemaolife library detail <refcode>

  图书馆 CLI 仅提供公开实时检索与书目详情查询（无需登录、不读取/写入图书馆凭据，
  也不涉及个人借阅、续借与书架）。空检索结果正常返回成功（totalPages=0，items=[]）。

  search 参数:
    --field <字段>          检索字段：title（正题名，默认）/ any_title（题名）/ author（责任者）/
                            subject（主题）/ isbn（标准号）/ call_no（索书号）/ class_no（分类号）/ barcode（条码号）
    --available             仅显示有可借复本的书目
    --branch <名或代码>     按馆藏地代码或名称筛选（支持部分唯一名称匹配）
    --page <N>              正整数页码（默认 1）
    --size <N>              每页条数：20 / 30 / 50 / 100 / 200 / 500（默认 20）

  支持的参数: --json --timeout <dur> --verbose
`,
	"electricity": `electricity —— 电费查询

  kemaolife electricity [--month YYYY-MM]
  kemaolife electricity today

  按 electricityProvider 分流：
    - wanxiao（默认，1–6 栋 / 11 栋）：返回剩余电费、今日已用与每日用量（2 个主请求 + 1 个
      首页采集时刻/今日用量请求）。任一主请求失败整体报错；首页请求失败静默降级。--month 省略时
      取当月。collectedAt 是数据采集时间（约 1 天延迟），输出标注「数据截至」。
    - qydkcz（7–10 栋）：需先设置 electricity-provider qydkcz，并配置 electricity-room（可由
      微信链接 meterId 补全）与 electricity-wechat-id（微信电费页面链接 / openId / wechatUserId，
      配置字段 electricityWechatId，用于换取加密 wechatUserId 鉴权，仍需教务账号登录网关）。
      仅返回剩余电量与本次查询时间（usage 为 null，不输出今日已用 / 近 7 日均量 / 预计可用与每日用量）。
      传 --month 或调用 electricity today 一律返回 1001（退出码 1）。

  electricity today 仅 wanxiao 支持，发 1 次首页请求，返回今日截至采集时刻的累计用量（未结束）。

  支持的参数: --json --config <path> --timeout <dur>
`,
}

// versionInfo 是 --version --json 的 data。
type versionInfo struct {
	Version string `json:"version"`
	Commit  string `json:"commit"`
}

func cmdVersion(opts options) error {
	if opts.json {
		writeJSON(stdout, model.Success(time.Now(), versionInfo{Version: version, Commit: commit}))
		return nil
	}
	writeStdout(fmt.Sprintf("kemaolife %s (%s)\n", version, commit))
	return nil
}
