package grades

import (
	"bytes"
	"encoding/json"
	"fmt"
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// PageResult 是单页成绩接口的解析产出。
type PageResult struct {
	TotalCount int
	Summary    model.GradeSummary
	HasSummary bool
	Items      []model.GradeItem
}

type rawGradeResponse struct {
	Code     flexInt          `json:"code"`
	Msg      flexString       `json:"msg"`
	Count    flexInt          `json:"count"`
	Sxms     flexString       `json:"sxms"`
	Sxzxf    flexString       `json:"sxzxf"`
	Pjxfjd   flexString       `json:"pjxfjd"`
	Pjxfj    flexString       `json:"pjxfj"`
	Pjcj     flexString       `json:"pjcj"`
	Tjsj     flexString       `json:"tjsj"`
	Pjxfjdts flexString       `json:"pjxfjdts"`
	Data     *json.RawMessage `json:"data"`
}

// rawGradeRow 只声明非敏感的业务字段；严禁声明或解码 xs0101id / cj0708id / jx0404id（P1 / P2）。
type rawGradeRow struct {
	Xnxqid flexString `json:"xnxqid"`
	Xqmc   flexString `json:"xqmc"`
	Xqstr  flexString `json:"xqstr"`
	Kch    flexString `json:"kch"`
	KcMc   flexString `json:"kc_mc"`
	Ksdw   flexString `json:"ksdw"`
	Zcj    *flexFloat `json:"zcj"`
	Zcjstr flexString `json:"zcjstr"`
	Jd     flexFloat  `json:"jd"`
	Xf     flexFloat  `json:"xf"`
	Zxs    flexFloat  `json:"zxs"`
	Ksfs   flexString `json:"ksfs"`
	Ksxz   flexString `json:"ksxz"`
	Kcsx   flexString `json:"kcsx"`
	Kcxzmc flexString `json:"kcxzmc"`
	Cjbs   flexString `json:"cjbs"`
	Bcxq   flexString `json:"bcxq"`
	Kz     flexInt    `json:"kz"`
}

// ParsePage 解析单页 cjcx_list 响应，识别假 200 会话失效、业务错误与结构异常。
func ParsePage(raw []byte) (PageResult, error) {
	if jwauth.LooksLoggedOut(string(raw)) {
		return PageResult{}, model.NewError(model.CodeSessionExpired, "会话失效，需要重新登录")
	}

	var resp rawGradeResponse
	if err := json.Unmarshal(raw, &resp); err != nil {
		return PageResult{}, model.WrapError(model.CodeMalformedResponse, "成绩 JSON 解析失败", err)
	}

	if resp.Code != 0 {
		// 上游 msg 可能夹带姓名 / 学号等个人信息，严禁原样进入 error.message（P2）。
		_ = resp.Msg
		return PageResult{}, model.NewError(model.CodeBusinessFailed,
			fmt.Sprintf("成绩接口返回业务码 %d，请稍后重试", int(resp.Code)))
	}

	if resp.Data == nil {
		return PageResult{}, model.NewError(model.CodeMalformedResponse,
			"成绩 JSON 结构不符合预期（缺少 data 字段）")
	}

	var rows []rawGradeRow
	if err := json.Unmarshal(*resp.Data, &rows); err != nil {
		return PageResult{}, model.WrapError(model.CodeMalformedResponse,
			"成绩 JSON 结构不符合预期（data 无法解析）", err)
	}

	items := make([]model.GradeItem, 0, len(rows))
	for _, r := range rows {
		item, err := parseGradeRow(r)
		if err != nil {
			return PageResult{}, err
		}
		items = append(items, item)
	}

	summary, hasSummary := parseSummary(resp)
	return PageResult{
		TotalCount: int(resp.Count),
		Summary:    summary,
		HasSummary: hasSummary,
		Items:      items,
	}, nil
}

func parseSummary(resp rawGradeResponse) (model.GradeSummary, bool) {
	sxms := string(resp.Sxms)
	sxzxf := string(resp.Sxzxf)
	pjxfjd := string(resp.Pjxfjd)
	pjxfj := string(resp.Pjxfj)
	pjcj := string(resp.Pjcj)
	tjsj := string(resp.Tjsj)
	note := string(resp.Pjxfjdts)

	has := sxms != "" || sxzxf != "" || pjxfjd != "" || pjxfj != "" || pjcj != "" || tjsj != "" || note != ""
	if !has {
		return model.GradeSummary{}, false
	}

	return model.GradeSummary{
		CourseCount:  parseIntLoose(sxms),
		TotalCredits: parseFloatLoose(sxzxf),
		GPA:          parseFloatLoose(pjxfjd),
		WeightedAvg:  parseFloatLoose(pjxfj),
		AvgScore:     parseFloatLoose(pjcj),
		StatsAt:      tjsj,
		GPANote:      note,
	}, true
}

func parseGradeRow(r rawGradeRow) (model.GradeItem, error) {
	name := string(r.KcMc)
	if name == "" {
		return model.GradeItem{}, model.NewError(model.CodeMalformedResponse,
			"成绩行缺少课程名称，请稍后重试")
	}

	term := string(r.Xnxqid)
	if term == "" {
		term = string(r.Xqmc)
	}
	if term == "" {
		term = string(r.Xqstr)
	}

	item := model.GradeItem{
		Term:         term,
		CourseCode:   string(r.Kch),
		CourseName:   name,
		Department:   string(r.Ksdw),
		Credit:       r.Xf.Val,
		Hours:        r.Zxs.Val,
		ExamMethod:   string(r.Ksfs),
		ExamNature:   string(r.Ksxz),
		CourseAttr:   string(r.Kcsx),
		CourseNature: string(r.Kcxzmc),
		Flag:         string(r.Cjbs),
		RetakeTerm:   string(r.Bcxq),
	}

	// 未评教（kz != 0）：强制屏蔽分数与绩点，避免下游误露出分数。
	if r.Kz != 0 {
		item.EvalRequired = true
		item.Score = nil
		item.ScoreText = "请评教"
		item.GPA = 0
		item.Passed = false
		return item, nil
	}

	item.GPA = r.Jd.Val
	scoreText := string(r.Zcjstr)
	flag := string(r.Cjbs)

	if isUncertified(scoreText, flag) {
		if scoreText == "" {
			scoreText = "未认定"
		}
		item.ScoreText = scoreText
		item.Score = nil
		item.Passed = false
		return item, nil
	}

	var parsedFromText *float64
	if scoreText != "" {
		if v, err := strconv.ParseFloat(scoreText, 64); err == nil {
			parsedFromText = &v
		}
	}

	if r.Zcj != nil && r.Zcj.Present {
		v := r.Zcj.Val
		item.Score = &v
		if scoreText == "" {
			scoreText = strconv.FormatFloat(v, 'f', -1, 64)
		}
	} else if parsedFromText != nil {
		v := *parsedFromText
		item.Score = &v
	}

	item.ScoreText = scoreText
	item.Passed = evaluatePassed(scoreText, flag, item.Score)
	return item, nil
}

func isUncertified(scoreText, flag string) bool {
	return strings.Contains(scoreText, "未认定") || strings.Contains(flag, "未认定")
}

func evaluatePassed(scoreText, flag string, score *float64) bool {
	if isUncertified(scoreText, flag) {
		return false
	}
	for _, failFlag := range []string{"缺考", "缓考", "旷考", "作弊", "取消资格", "不及格", "不合格"} {
		if strings.Contains(flag, failFlag) {
			return false
		}
	}
	switch strings.TrimSpace(scoreText) {
	case "不及格", "不合格", "缺考", "缓考", "旷考", "作弊", "取消资格":
		return false
	case "优秀", "良好", "中等", "及格", "合格", "免修":
		return true
	}
	if scoreText != "" {
		if v, err := strconv.ParseFloat(strings.TrimSpace(scoreText), 64); err == nil {
			return v >= 60
		}
	}
	if score != nil {
		return *score >= 60
	}
	return false
}

func parseIntLoose(s string) int {
	s = strings.TrimSpace(s)
	if s == "" {
		return 0
	}
	if i, err := strconv.Atoi(s); err == nil {
		return i
	}
	if f, err := strconv.ParseFloat(s, 64); err == nil {
		return int(f)
	}
	return 0
}

func parseFloatLoose(s string) float64 {
	s = strings.TrimSpace(s)
	if s == "" {
		return 0
	}
	f, err := strconv.ParseFloat(s, 64)
	if err != nil {
		return 0
	}
	return f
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

// flexInt 兼容整数与字符串数字（例如 kz: 0 / "1"）。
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

// flexFloat 区分「字段缺失/空串」与真实数值 `0`。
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
