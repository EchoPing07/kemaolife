package tenskills

import (
	"bytes"
	"encoding/json"
	"fmt"
	"html"
	"math"
	"regexp"
	"strconv"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// SchoolReportResult 是 GetStuSchoolReportDetail 的解析产出。
type SchoolReportResult struct {
	Summary      model.TenSkillsSummary
	RegularItems []model.TenSkillsItem
}

// BxPageResult 是 GetBxDetail 单页响应的解析产出。
type BxPageResult struct {
	TotalCount int
	Items      []model.TenSkillsItem
}

var (
	reHTMLBreak         = regexp.MustCompile(`(?i)<br\s*/?>|</p>|</div>|</li>`)
	reHTMLTag           = regexp.MustCompile(`<[^>]+>`)
	reMultiSpace        = regexp.MustCompile(`[ \t\r]+`)
	reGreetingPersonal  = regexp.MustCompile(`^[^，。,\n]*同学[，,\s]*你好`)
	reGreetingNoStudent = regexp.MustCompile(`^[^，。,\n]+[，,\s]+你好`)
	reAsOfDate          = regexp.MustCompile(`截[止至]\s*(\d{4}[-/]\d{1,2}[-/]\d{1,2})`)
	reCompletedCount    = regexp.MustCompile(`已完成\s*(\d+)\s*人`)
	reCompletedPercent  = regexp.MustCompile(`已完成\s*\d+\s*人\s*[（(]\s*([0-9]+(?:\.[0-9]+)?%?)\s*[）)]`)
	reStage             = regexp.MustCompile(`你现在是\s*([^。，,\n]+)`)
	reMissingScores     = regexp.MustCompile(`尚未完成的积分[：:]\s*([^\n。]+)`)
	reMissingRequired   = regexp.MustCompile(`尚未修读的必修项目[：:]\s*([^\n。]+)`)
	reSplitItems        = regexp.MustCompile(`[、，,;；]+`)
)

// rawUserMsgResponse 仅解码校验所需的 code 与 cardNum；严禁解码 id / userName / departmentName（P1 / P2）。
type rawUserMsgResponse struct {
	Code flexCode `json:"code"`
	Data *struct {
		CardNum flexString `json:"cardNum"`
	} `json:"data"`
}

// ParseUserMsg 解析 Login/getUserMsg 响应并返回本人学号（仅供内部查询本人参数，严禁落盘或暴露）。
//
// api-docs/007-ten-skills：未登录/会话失效时 HTTP 200 但业务体为 {"code":"500",...}，一律报 3002。
func ParseUserMsg(raw []byte) (string, error) {
	if LooksLikeLoginPage(string(raw)) {
		return "", model.NewError(model.CodeSessionExpired, "十项全能会话已失效，需要重新登录")
	}

	var resp rawUserMsgResponse
	if err := json.Unmarshal(raw, &resp); err != nil {
		return "", model.WrapError(model.CodeMalformedResponse, "十项全能用户信息 JSON 解析失败", err)
	}
	code := string(resp.Code)
	if code == "500" || code == "1001" {
		return "", model.NewError(model.CodeSessionExpired, "十项全能会话已失效，需要重新登录")
	}
	if code != "200" {
		return "", model.NewError(model.CodeBusinessFailed,
			fmt.Sprintf("十项全能用户信息接口返回业务码 %s，请稍后重试", safeCode(code)))
	}
	if resp.Data == nil || string(resp.Data.CardNum) == "" {
		return "", model.NewError(model.CodeMalformedResponse, "十项全能用户信息结构异常，缺少学号字段")
	}
	return string(resp.Data.CardNum), nil
}

// rawSchoolReportResponse 与 rawSchoolReportData 严禁声明 stuCard / stuName / className（P1 / P2）。
type rawSchoolReportResponse struct {
	Code flexCode             `json:"code"`
	Data *rawSchoolReportData `json:"data"`
}

type rawSchoolReportData struct {
	BaseScore   flexFloat      `json:"baseScore"`
	TotalScore  flexFloat      `json:"totalScore"`
	SchoolSort  flexString     `json:"schoolSort"`
	CollegeSort flexString     `json:"collegeSort"`
	NjSort      flexString     `json:"njSort"`
	MajorSort   flexString     `json:"majorSort"`
	ClassSort   flexString     `json:"classSort"`
	Dy          *rawModuleData `json:"dy"`
	Zy          *rawModuleData `json:"zy"`
	Ty          *rawModuleData `json:"ty"`
	My          *rawModuleData `json:"my"`
	Ly          *rawModuleData `json:"ly"`
}

type rawModuleData struct {
	Bonus       flexFloat          `json:"bonus"`
	Deduction   flexFloat          `json:"deduction"`
	Total       flexFloat          `json:"total"`
	ScoreLine   flexFloat          `json:"scoreLine"`
	Warning     flexString         `json:"warning"`
	SxqnDetails []rawRegularDetail `json:"sxqnDetails"`
}

type rawRegularDetail struct {
	Type     flexString `json:"type"`
	BoOrde   flexString `json:"boOrde"`
	Name     flexString `json:"name"`
	Activity flexString `json:"activity"`
	Note     flexString `json:"note"`
	Score    flexFloat  `json:"score"`
}

// ParseSchoolReport 解析 GetStuSchoolReportDetail 响应，产出五育总览、五级排名与常规积分明细。
func ParseSchoolReport(raw []byte) (SchoolReportResult, error) {
	if LooksLikeLoginPage(string(raw)) {
		return SchoolReportResult{}, model.NewError(model.CodeSessionExpired, "十项全能会话已失效，需要重新登录")
	}

	var resp rawSchoolReportResponse
	if err := json.Unmarshal(raw, &resp); err != nil {
		return SchoolReportResult{}, model.WrapError(model.CodeMalformedResponse, "十项全能成绩单 JSON 解析失败", err)
	}
	code := string(resp.Code)
	if code == "1001" {
		return SchoolReportResult{}, model.NewError(model.CodeSessionExpired, "十项全能会话已失效，需要重新登录")
	}
	if code != "200" {
		return SchoolReportResult{}, model.NewError(model.CodeBusinessFailed,
			fmt.Sprintf("十项全能成绩单接口返回业务码 %s，请稍后重试", safeCode(code)))
	}
	if resp.Data == nil {
		return SchoolReportResult{}, model.NewError(model.CodeMalformedResponse, "十项全能成绩单缺少 data 字段")
	}

	d := resp.Data
	rawMods := map[string]*rawModuleData{
		"dy": d.Dy,
		"zy": d.Zy,
		"ty": d.Ty,
		"my": d.My,
		"ly": d.Ly,
	}

	modules := make([]model.TenSkillsModule, 0, len(canonicalModules))
	items := make([]model.TenSkillsItem, 0)
	metCount := 0

	for _, def := range canonicalModules {
		rm := rawMods[def.key]
		mod := model.TenSkillsModule{
			Key:  def.key,
			Name: def.name,
		}
		if rm != nil {
			mod.Bonus = round2(rm.Bonus.Val)
			mod.Deduction = round2(rm.Deduction.Val)
			mod.Total = round2(rm.Total.Val)
			mod.ScoreLine = round2(rm.ScoreLine.Val)
			mod.StatusText = string(rm.Warning)

			if mod.ScoreLine > 0 {
				if mod.Total >= mod.ScoreLine {
					mod.Met = true
				} else {
					mod.Deficit = round2(mod.ScoreLine - mod.Total)
				}
			} else if strings.Contains(mod.StatusText, "已满足") {
				mod.Met = true
			}

			for _, det := range rm.SxqnDetails {
				modName := string(det.Type)
				if modName == "" {
					modName = def.name
				}
				name := string(det.Name)
				activity := string(det.Activity)
				note := string(det.Note)
				if name == "" {
					if activity != "" {
						name = activity
					} else {
						name = note
					}
				}
				items = append(items, model.TenSkillsItem{
					Kind:      KindRegular,
					Module:    modName,
					Direction: string(det.BoOrde),
					Name:      name,
					Activity:  activity,
					Note:      note,
					Score:     round2(det.Score.Val),
				})
			}
		}
		if mod.Met {
			metCount++
		}
		modules = append(modules, mod)
	}

	summary := model.TenSkillsSummary{
		BaseScore:   round2(d.BaseScore.Val),
		TotalScore:  round2(d.TotalScore.Val),
		MetCount:    metCount,
		ModuleCount: len(modules),
		Rank: model.TenSkillsRank{
			School:  string(d.SchoolSort),
			College: string(d.CollegeSort),
			Grade:   string(d.NjSort),
			Major:   string(d.MajorSort),
			Class:   string(d.ClassSort),
		},
		Modules: modules,
	}

	return SchoolReportResult{
		Summary:      summary,
		RegularItems: items,
	}, nil
}

type rawWarningResponse struct {
	Code flexCode   `json:"code"`
	Msg  flexString `json:"msg"`
	Data *struct {
		Msg flexString `json:"msg"`
	} `json:"data"`
}

// ParseWarningMsg 解析 GetStuWarningMsg 响应，剥离 HTML 标签与个人称呼并提取结构化预警字段。
func ParseWarningMsg(raw []byte) (model.TenSkillsWarning, error) {
	if LooksLikeLoginPage(string(raw)) {
		return model.TenSkillsWarning{}, model.NewError(model.CodeSessionExpired, "十项全能会话已失效，需要重新登录")
	}

	var resp rawWarningResponse
	if err := json.Unmarshal(raw, &resp); err != nil {
		return model.TenSkillsWarning{}, model.WrapError(model.CodeMalformedResponse, "十项全能预警提示 JSON 解析失败", err)
	}
	code := string(resp.Code)
	if code == "1001" {
		return model.TenSkillsWarning{}, model.NewError(model.CodeSessionExpired, "十项全能会话已失效，需要重新登录")
	}
	if code != "200" {
		return model.TenSkillsWarning{}, model.NewError(model.CodeBusinessFailed,
			fmt.Sprintf("十项全能预警接口返回业务码 %s，请稍后重试", safeCode(code)))
	}

	rawHTML := ""
	if resp.Data != nil && string(resp.Data.Msg) != "" {
		rawHTML = string(resp.Data.Msg)
	} else {
		rawHTML = string(resp.Msg)
	}
	if strings.TrimSpace(rawHTML) == "" {
		return model.TenSkillsWarning{}, nil
	}
	return parseWarningHTML(rawHTML), nil
}

func parseWarningHTML(rawHTML string) model.TenSkillsWarning {
	text := reHTMLBreak.ReplaceAllString(rawHTML, "\n")
	text = reHTMLTag.ReplaceAllString(text, "")
	text = html.UnescapeString(text)
	text = strings.ReplaceAll(text, "\u00a0", " ")

	rawLines := strings.Split(text, "\n")
	lines := make([]string, 0, len(rawLines))
	for _, line := range rawLines {
		clean := strings.TrimSpace(reMultiSpace.ReplaceAllString(line, " "))
		if clean == "" {
			continue
		}
		lines = append(lines, clean)
	}
	if len(lines) == 0 {
		return model.TenSkillsWarning{}
	}

	// 脱敏首行称呼，剥离任何可能出现在「同学，你好」或「你好」前的个人姓名 / 学号（P1 / P2）。
	if reGreetingPersonal.MatchString(lines[0]) {
		lines[0] = reGreetingPersonal.ReplaceAllString(lines[0], "同学，你好")
	} else if reGreetingNoStudent.MatchString(lines[0]) {
		lines[0] = reGreetingNoStudent.ReplaceAllString(lines[0], "同学，你好")
	}

	summary := strings.Join(lines, "\n")
	warn := model.TenSkillsWarning{
		SummaryText: summary,
	}

	if m := reAsOfDate.FindStringSubmatch(summary); len(m) > 1 {
		warn.AsOfDate = normalizeDateOnly(m[1])
	}
	if m := reCompletedCount.FindStringSubmatch(summary); len(m) > 1 {
		if n, err := strconv.Atoi(m[1]); err == nil {
			warn.ClassCompletedCount = n
		}
	}
	if m := reCompletedPercent.FindStringSubmatch(summary); len(m) > 1 {
		pct := strings.TrimSpace(m[1])
		if pct != "" && !strings.HasSuffix(pct, "%") {
			pct += "%"
		}
		warn.ClassCompletedPercent = pct
	}
	if m := reStage.FindStringSubmatch(summary); len(m) > 1 {
		warn.Stage = strings.TrimSpace(m[1])
	}
	if m := reMissingScores.FindStringSubmatch(summary); len(m) > 1 {
		warn.MissingScores = splitCleanItems(m[1])
	}
	if m := reMissingRequired.FindStringSubmatch(summary); len(m) > 1 {
		warn.MissingRequired = splitCleanItems(m[1])
	}
	return warn
}

func splitCleanItems(raw string) []string {
	parts := reSplitItems.Split(strings.TrimSpace(raw), -1)
	out := make([]string, 0, len(parts))
	for _, p := range parts {
		item := strings.TrimSpace(strings.TrimRight(p, "。.;；"))
		if item == "" || item == "无" || item == "暂无" || item == "无。" {
			continue
		}
		out = append(out, item)
	}
	if len(out) == 0 {
		return nil
	}
	return out
}

func scrubWarningIdentity(w *model.TenSkillsWarning, cardNum string) {
	if w == nil || cardNum == "" {
		return
	}
	scrub := func(s string) string {
		if s == "" || !strings.Contains(s, cardNum) {
			return s
		}
		return strings.TrimSpace(strings.ReplaceAll(s, cardNum, ""))
	}
	w.SummaryText = scrub(w.SummaryText)
	w.Stage = scrub(w.Stage)
	for i := range w.MissingScores {
		w.MissingScores[i] = scrub(w.MissingScores[i])
	}
	for i := range w.MissingRequired {
		w.MissingRequired[i] = scrub(w.MissingRequired[i])
	}
}

type rawBxDetailResponse struct {
	Code  flexCode         `json:"code"`
	Count flexInt          `json:"count"`
	Data  *json.RawMessage `json:"data"`
}

// rawBxDetailRow 仅声明非敏感业务字段；严禁解码 id / 学号 / 姓名 / 学生关键字 / 年级 / 院系名称 / 专业名称 / 行政班名称（P1 / P2）。
type rawBxDetailRow struct {
	Type        flexString `json:"类型"`
	SubCategory flexString `json:"五育十项"`
	Activity    flexString `json:"活动或比赛"`
	Detail      flexString `json:"明细"`
	Level       flexString `json:"级别"`
	Award       flexString `json:"获奖奖项"`
	Score       flexFloat  `json:"分值"`
	AwardedAt   flexString `json:"获奖时间"`
	Source      flexString `json:"数据来源"`
}

// ParseBxDetailPage 解析 GetBxDetail 单页响应，产出必修项目明细（Kind="required"）。
func ParseBxDetailPage(raw []byte) (BxPageResult, error) {
	if LooksLikeLoginPage(string(raw)) {
		return BxPageResult{}, model.NewError(model.CodeSessionExpired, "十项全能会话已失效，需要重新登录")
	}

	var resp rawBxDetailResponse
	if err := json.Unmarshal(raw, &resp); err != nil {
		return BxPageResult{}, model.WrapError(model.CodeMalformedResponse, "十项全能必修项目 JSON 解析失败", err)
	}
	code := string(resp.Code)
	if code == "1001" {
		return BxPageResult{}, model.NewError(model.CodeSessionExpired, "十项全能会话已失效，需要重新登录")
	}
	if code != "200" {
		return BxPageResult{}, model.NewError(model.CodeBusinessFailed,
			fmt.Sprintf("十项全能必修项目接口返回业务码 %s，请稍后重试", safeCode(code)))
	}
	if resp.Data == nil || bytes.Equal(bytes.TrimSpace(*resp.Data), []byte("null")) {
		if int(resp.Count) == 0 {
			return BxPageResult{TotalCount: 0, Items: []model.TenSkillsItem{}}, nil
		}
		return BxPageResult{}, model.NewError(model.CodeMalformedResponse, "十项全能必修项目缺少 data 字段")
	}

	var rows []rawBxDetailRow
	if err := json.Unmarshal(*resp.Data, &rows); err != nil {
		return BxPageResult{}, model.WrapError(model.CodeMalformedResponse, "十项全能必修项目 data 无法解析", err)
	}

	items := make([]model.TenSkillsItem, 0, len(rows))
	for _, r := range rows {
		name := string(r.Detail)
		activity := string(r.Activity)
		subCategory := string(r.SubCategory)
		if name == "" {
			if activity != "" {
				name = activity
			} else {
				name = subCategory
			}
		}
		items = append(items, model.TenSkillsItem{
			Kind:        KindRequired,
			Module:      string(r.Type),
			SubCategory: subCategory,
			Name:        name,
			Activity:    activity,
			Level:       string(r.Level),
			Award:       string(r.Award),
			Score:       round2(r.Score.Val),
			AwardedAt:   NormalizeDateTime(string(r.AwardedAt)),
			Source:      string(r.Source),
		})
	}
	return BxPageResult{
		TotalCount: int(resp.Count),
		Items:      items,
	}, nil
}

// NormalizeDateTime 把十项全能上游混杂的 3 种日期时间格式统一标准化为 "YYYY-MM-DD HH:MM:SS"。
//
// 支持格式（api-docs/007-ten-skills）：
//   - 美式：MM/dd/yyyy HH:mm:ss（含单月单日）
//   - 标准：yyyy-MM-dd HH:mm:ss（含单月单日与斜杠分隔）
//   - ISO8601：2006-01-02T15:04:05（含带时区变体）
func NormalizeDateTime(raw string) string {
	s := strings.TrimSpace(raw)
	if s == "" {
		return ""
	}
	layouts := []string{
		"01/02/2006 15:04:05",
		"1/2/2006 15:04:05",
		"2006-01-02 15:04:05",
		"2006-1-2 15:04:05",
		"2006-01-02T15:04:05",
		time.RFC3339,
		"2006/01/02 15:04:05",
		"2006/1/2 15:04:05",
	}
	for _, layout := range layouts {
		if t, err := time.ParseInLocation(layout, s, time.Local); err == nil {
			return t.Format("2006-01-02 15:04:05")
		}
	}
	return s
}

func normalizeDateOnly(raw string) string {
	s := strings.TrimSpace(raw)
	for _, layout := range []string{"2006-01-02", "2006-1-2", "2006/01/02", "2006/1/2"} {
		if t, err := time.ParseInLocation(layout, s, time.Local); err == nil {
			return t.Format("2006-01-02")
		}
	}
	return s
}

func round2(v float64) float64 {
	return math.Round(v*100) / 100
}

// safeCode 保证拼进错误文案的业务码仅含短字母数字，防止上游在 code 字段塞入异常或敏感文本。
func safeCode(code string) string {
	s := strings.TrimSpace(code)
	if s == "" || len(s) > 16 {
		return "unknown"
	}
	for _, r := range s {
		if !((r >= '0' && r <= '9') || (r >= 'a' && r <= 'z') || (r >= 'A' && r <= 'Z') || r == '-' || r == '_') {
			return "unknown"
		}
	}
	return s
}

// flexCode 兼容上游返回字符串 "200" 与数字 200 的情况（api-docs/007-ten-skills）。
type flexCode string

func (c *flexCode) UnmarshalJSON(data []byte) error {
	trimmed := bytes.TrimSpace(data)
	if len(trimmed) == 0 || bytes.Equal(trimmed, []byte("null")) {
		*c = ""
		return nil
	}
	if trimmed[0] == '"' {
		var str string
		if err := json.Unmarshal(trimmed, &str); err != nil {
			return err
		}
		*c = flexCode(strings.TrimSpace(str))
		return nil
	}
	*c = flexCode(strings.TrimSpace(string(trimmed)))
	return nil
}

// flexString 兼容上游把数字字段写成字符串或裸数字的情况。
type flexString string

func (s *flexString) UnmarshalJSON(data []byte) error {
	trimmed := bytes.TrimSpace(data)
	if len(trimmed) == 0 || bytes.Equal(trimmed, []byte("null")) {
		*s = ""
		return nil
	}
	if trimmed[0] == '"' {
		var str string
		if err := json.Unmarshal(trimmed, &str); err != nil {
			return err
		}
		*s = flexString(strings.TrimSpace(str))
		return nil
	}
	*s = flexString(strings.TrimSpace(string(trimmed)))
	return nil
}

// flexInt 兼容整数与字符串数字。
type flexInt int

func (n *flexInt) UnmarshalJSON(data []byte) error {
	trimmed := bytes.TrimSpace(data)
	if len(trimmed) == 0 || bytes.Equal(trimmed, []byte("null")) {
		*n = 0
		return nil
	}
	if trimmed[0] == '"' {
		var str string
		if err := json.Unmarshal(trimmed, &str); err != nil {
			return err
		}
		str = strings.TrimSpace(str)
		if str == "" {
			*n = 0
			return nil
		}
		i, err := strconv.Atoi(str)
		if err != nil {
			f, ferr := strconv.ParseFloat(str, 64)
			if ferr != nil {
				return err
			}
			*n = flexInt(int(f))
			return nil
		}
		*n = flexInt(i)
		return nil
	}
	var f float64
	if err := json.Unmarshal(trimmed, &f); err != nil {
		return err
	}
	*n = flexInt(int(f))
	return nil
}

// flexFloat 兼容数字与字符串分值（api-docs/007-ten-skills）。
type flexFloat struct {
	Val     float64
	Present bool
}

func (f *flexFloat) UnmarshalJSON(data []byte) error {
	trimmed := bytes.TrimSpace(data)
	if len(trimmed) == 0 || bytes.Equal(trimmed, []byte("null")) {
		f.Val = 0
		f.Present = false
		return nil
	}
	if trimmed[0] == '"' {
		var str string
		if err := json.Unmarshal(trimmed, &str); err != nil {
			return err
		}
		str = strings.TrimSpace(str)
		if str == "" {
			f.Val = 0
			f.Present = false
			return nil
		}
		v, err := strconv.ParseFloat(str, 64)
		if err != nil {
			return err
		}
		f.Val = v
		f.Present = true
		return nil
	}
	var v float64
	if err := json.Unmarshal(trimmed, &v); err != nil {
		return err
	}
	f.Val = v
	f.Present = true
	return nil
}
