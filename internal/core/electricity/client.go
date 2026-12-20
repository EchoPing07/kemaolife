// Package electricity 访问智能水电 H5 后端（SWAEServlet），解析双层 JSON。
//
// 两个坑（AGENTS §5.3）必须逐条对照本包：
//  1. `body` 是字符串（实测也可能是内联对象），缺参数时外层仍 `result_:"true"`，必须解 `body` 再判 `body.result`；
//  2. 一次查询 = 2 个主请求（getbindroom + getusedetail）+ 1 个可选采集时刻请求；
//     主请求任一失败整体报错，采集时刻请求失败静默降级。
package electricity

import (
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"sort"
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// maxResponseBytes 限制单次电费响应读取上限，防止异常上游或劫持页把移动端内存撑爆。
// 正常响应在数 KB 量级（整月 31 天用量约 2~3 KB），1 MiB 留足余量。
const maxResponseBytes = 1 << 20

// Client 通过 HTTPDoer 访问水电后端；无鉴权，身份凭证只有学号（api-docs/contract.md §1）。
type Client struct {
	doer     core.HTTPDoer
	endpoint string
}

// NewClient 构造客户端；endpoint 为空时用 Endpoint（单测用它指向 httptest）。
func NewClient(doer core.HTTPDoer, endpoint string) *Client {
	if endpoint == "" {
		endpoint = Endpoint
	}
	return &Client{doer: doer, endpoint: endpoint}
}

// GetBindRoom 取已绑定房间与余额概况，返回 status 与 roomverify。
//
// roomverify 是后续查询必用的房间编码；属个人信息，不进日志（api-docs/windows.md §6.1）。
func (c *Client) GetBindRoom(ctx context.Context, account, schoolCode string) (model.ElectricityStatus, string, error) {
	body, err := c.call(ctx, CmdGetBindRoom, account, schoolCode, nil)
	if err != nil {
		return model.ElectricityStatus{}, "", err
	}

	existFlag := asString(body[bodyFieldExistFlag])
	if existFlag != "" && existFlag != "1" {
		return model.ElectricityStatus{}, "", model.NewError(model.CodeRoomNotBound,
			"该账号尚未绑定房间，请先在 H5 页面完成绑定（本工具不做绑定）")
	}

	roomVerify := asString(body[bodyFieldRoomVer])
	status := model.ElectricityStatus{
		RoomName:   asString(body[bodyFieldRoomName]),
		RoomVerify: maskRoomVerify(roomVerify),
	}

	list, _ := body[bodyFieldDetail].([]any)
	found := false
	for _, item := range list {
		d, ok := item.(map[string]any)
		if !ok {
			continue
		}
		if asString(d[detailFieldBusinessType]) != BusinessTypeElectric {
			continue
		}
		odd, err := parseFloat(d[detailFieldOdd])
		if err != nil {
			return model.ElectricityStatus{}, "", model.WrapError(model.CodeMalformedResponse,
				"剩余电量字段无法解析", err)
		}
		status.Balance = odd
		status.Unit = "度"
		status.BusinessType = 0
		status.MeterStatus = asString(d[detailFieldStatus])
		found = true
		break
	}
	if !found {
		return model.ElectricityStatus{}, "", model.NewError(model.CodeMalformedResponse,
			"未找到电表记录（businesstype=0）")
	}
	return status, roomVerify, nil
}

// IndexPage 是 getstuindexpage 的关键字段：数据采集时刻与当日截至采集时刻的累计用量。
type IndexPage struct {
	CollectedAt string
	TodayUse    *float64
}

// GetIndexPage 取首页聚合数据里的 `modlist[0].collecdate` 与 `modlist[0].todayuse`。
//
// 为什么单独发这一个请求：
//  1. 电费 DTO 的 `collectedAt` 必须是「数据截至」的准确时刻（`getbindroom` 不给时间，
//     `getusedetail` 只给 `opdtdate`）；实测 `modlist[0].collecdate` 形如 `2026-12-19 19:45:08`。
//  2. `getusedetail.dayuselist` 只到昨日，当日累计用量在 `modlist[0].todayuse`
//     （api-docs/002-electricity/README.md §6.3）。
//
// 顶层 `collecdate` 实测可能为空串，这里以 `modlist` 内首个非空项为准；
// 余额仍以 `getbindroom` 为准，不使用 `modlist[0].odd`。字段缺失时不报错，由调用方决定降级。
func (c *Client) GetIndexPage(ctx context.Context, account, schoolCode string) (IndexPage, error) {
	body, err := c.call(ctx, CmdGetStuIndexPage, account, schoolCode, nil)
	if err != nil {
		return IndexPage{}, err
	}
	var out IndexPage
	list, _ := body[bodyFieldModList].([]any)
	for _, item := range list {
		m, ok := item.(map[string]any)
		if !ok {
			continue
		}
		if out.CollectedAt == "" {
			if ts := asString(m[bodyFieldCollecDate]); ts != "" {
				out.CollectedAt = ts
			}
		}
		if out.TodayUse == nil {
			if raw := m[bodyFieldTodayUse]; raw != nil {
				if v, err := parseFloat(raw); err == nil {
					out.TodayUse = &v
				}
			}
		}
		if out.CollectedAt != "" && out.TodayUse != nil {
			break
		}
	}
	return out, nil
}

// GetUseDetail 取某月每日用量，days 按日期升序（接口返回倒序，这里反转）。
func (c *Client) GetUseDetail(ctx context.Context, account, schoolCode, roomVerify, yearMonth string) (model.ElectricityUsage, error) {
	body, err := c.call(ctx, CmdGetUseDetail, account, schoolCode, map[string]string{
		"roomverify":   roomVerify,
		"businesstype": BusinessTypeElectric,
		"yearmonth":    yearMonth,
	})
	if err != nil {
		return model.ElectricityUsage{}, err
	}

	usage := model.ElectricityUsage{
		YearMonth: asString(body[bodyFieldYearMonth]),
		DataUntil: asString(body[bodyFieldOpdtDate]),
		Days:      []model.DayUsage{},
	}
	if usage.YearMonth == "" {
		usage.YearMonth = yearMonth
	}
	if v := asString(body[bodyFieldMonthUse]); v != "" {
		if f, err := strconv.ParseFloat(v, 64); err == nil {
			usage.MonthUse = f
		}
	}

	list, _ := body[bodyFieldDayUses].([]any)
	days := make([]model.DayUsage, 0, len(list))
	for _, item := range list {
		d, ok := item.(map[string]any)
		if !ok {
			continue
		}
		date := asString(d[dayFieldDate])
		if date == "" {
			continue
		}
		raw := d[dayFieldDayUse]
		if raw == nil {
			raw = d[dayFieldUse]
		}
		use, err := parseFloat(raw)
		if err != nil {
			continue // 单日数据异常不拖垮整月
		}
		days = append(days, model.DayUsage{Date: date, Use: use})
	}
	// 显式按日期升序（AGENTS §6「列表排序必须显式」），不依赖上游返回顺序。
	sort.SliceStable(days, func(i, j int) bool { return days[i].Date < days[j].Date })
	usage.Days = append(usage.Days, days...)
	return usage, nil
}

// call 发一次 SWAEServlet 请求，返回已解开双层的业务 body。
func (c *Client) call(ctx context.Context, cmd, account, schoolCode string, extra map[string]string) (map[string]any, error) {
	if strings.TrimSpace(account) == "" {
		return nil, model.NewError(model.CodeCredentialMissing, "学号为空，请先配置学号")
	}
	if strings.TrimSpace(schoolCode) == "" {
		return nil, model.NewError(model.CodeCredentialMissing,
			"学校代码为空，请检查配置")
	}

	// param 是 JSON 字符串，account 必须由客户端注入（api-docs/contract.md §7.3）。
	payload := map[string]any{"cmd": cmd, "account": account}
	for k, v := range extra {
		payload[k] = v
	}
	paramJSON, err := json.Marshal(payload)
	if err != nil {
		return nil, model.WrapError(model.CodeInvalidArgument, "构造电费请求参数失败", err)
	}

	form := url.Values{
		"param":        {string(paramJSON)},
		"customercode": {schoolCode},
		"method":       {cmd}, // 必须与 param.cmd 一致（api-docs/contract.md §7.1）
	}

	req, err := http.NewRequestWithContext(ctx, http.MethodPost, c.endpoint,
		strings.NewReader(form.Encode()))
	if err != nil {
		return nil, model.WrapError(model.CodeNetworkDown, "构造电费请求失败", err)
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")

	resp, err := c.doer.Do(req)
	if err != nil {
		return nil, model.WrapError(model.CodeNetworkDown, "电费接口请求失败", err)
	}
	defer resp.Body.Close()

	if resp.StatusCode >= 400 {
		return nil, model.NewError(model.CodeNetworkDown,
			fmt.Sprintf("电费接口返回 HTTP %d", resp.StatusCode))
	}

	var outer struct {
		Code      flexInt    `json:"code_"`
		Result    flexBool   `json:"result_"`
		Body      flexString `json:"body"`
		Message   string     `json:"message_"`
		Exception string     `json:"exception_"`
	}
	if err := json.NewDecoder(io.LimitReader(resp.Body, maxResponseBytes)).Decode(&outer); err != nil {
		return nil, model.WrapError(model.CodeMalformedResponse, "电费外层 JSON 解析失败", err)
	}
	if !bool(outer.Result) {
		// 上游文案可能夹带个人信息（api-docs/contract.md §10）：只用于错误分类，不外传。
		msg := outer.Message
		if msg == "" {
			msg = outer.Exception
		}
		if msg == "" {
			msg = "上游返回失败"
		}
		return nil, model.NewError(codeForOuterFailure(int(outer.Code), msg), "电费接口请求失败")
	}
	bodyText := string(outer.Body)
	if strings.TrimSpace(bodyText) == "" {
		return nil, model.NewError(model.CodeMalformedResponse, "电费响应 body 为空")
	}

	// 关键：外层成功不代表成功，必须解 body 再判 body.result（api-docs/contract.md §8）。
	var body map[string]any
	if err := json.Unmarshal([]byte(bodyText), &body); err != nil {
		return nil, model.WrapError(model.CodeMalformedResponse, "电费内层 JSON 解析失败", err)
	}
	if result := asString(body[bodyFieldResult]); result != "0" {
		// 上游 message 可能夹带姓名 / 房间号，不外传；只按 result 分类。
		_ = asString(body[bodyFieldMessage])
		return nil, model.NewError(codeForResult(result), "电费业务失败")
	}
	return body, nil
}

// codeForResult 把 body.result 映射到错误码域（api-docs/contract.md §8）。
func codeForResult(result string) model.ErrorCode {
	switch result {
	case "-20003", "-1":
		// 参数缺失或学号无效：属凭据问题，引导用户检查配置。
		return model.CodeCredentialMissing
	}
	return model.CodeBusinessFailed
}

// codeForOuterFailure 把外层 result_!=true 映射到错误码域。
//
// api-docs/contract.md §8 只描述了字段，未穷举错误码。已知 8099 的两种 message 语义不同：
//   - 「客户学校不存在」→ 学校代码配错，用户可自己改（3001）
//   - 「客户未配置完美校园前置地址」→ 代码存在但该学校未开通本接口，用户改不了（4001）
//
// 区分它们很关键：把后者报成 3001 会让用户反复改代码却永远失败。
func codeForOuterFailure(code int, msg string) model.ErrorCode {
	if strings.Contains(msg, "未配置") || strings.Contains(msg, "前置") {
		return model.CodeNetworkDown
	}
	switch code {
	case 8099:
		return model.CodeCredentialMissing
	}
	if strings.Contains(msg, "学校") || strings.Contains(msg, "参数") {
		return model.CodeCredentialMissing
	}
	return model.CodeNetworkDown
}

// maskRoomVerify 对房间编码脱敏（个人隐私，P1）；roomName 属本人宿舍标识，
// 允许在本机 CLI 输出（docs/contract.md §7.3），但不进日志 / 错误信息。
func maskRoomVerify(raw string) string {
	if raw == "" {
		return ""
	}
	return "已脱敏"
}

func asString(v any) string {
	switch t := v.(type) {
	case nil:
		return ""
	case string:
		return strings.TrimSpace(t)
	case float64:
		return strconv.FormatFloat(t, 'f', -1, 64)
	case bool:
		return strconv.FormatBool(t)
	case json.Number:
		return t.String()
	default:
		return strings.TrimSpace(fmt.Sprint(t))
	}
}

func parseFloat(v any) (float64, error) {
	switch t := v.(type) {
	case nil:
		return 0, fmt.Errorf("值为空")
	case float64:
		return t, nil
	case string:
		s := strings.TrimSpace(t)
		if s == "" {
			return 0, fmt.Errorf("值为空字符串")
		}
		return strconv.ParseFloat(s, 64)
	default:
		return strconv.ParseFloat(strings.TrimSpace(fmt.Sprint(t)), 64)
	}
}
