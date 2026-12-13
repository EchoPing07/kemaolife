package classroom

import (
	"bytes"
	"encoding/json"
	"html"
	"regexp"
	"sort"
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

var (
	reSelectBlock  = regexp.MustCompile(`(?is)<select\b([^>]*)>(.*?)</select>`)
	reOptionBlock  = regexp.MustCompile(`(?is)<option\b([^>]*)>(.*?)</option>`)
	reInputTag     = regexp.MustCompile(`(?is)<input\b([^>]*)>`)
	reHTMLAttr     = regexp.MustCompile(`(?is)([a-zA-Z_:][a-zA-Z0-9_.:-]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>` + "`" + `]+))`)
	reSelectedAttr = regexp.MustCompile(`(?i)(?:^|\s)selected(?:\s*=|\s|$)`)
	reHTMLTags     = regexp.MustCompile(`(?s)<[^>]*>`)
)

// ParsedMatrix 是 jsjy_query2 8 元矩阵解析后的纯业务结果。
type ParsedMatrix struct {
	Slots      []model.ClassroomSlot
	TotalCount int
	FreeCount  int
	Items      []model.ClassroomItem
}

type rawAjaxOption struct {
	Dm   flexString `json:"dm"`
	Dmmc flexString `json:"dmmc"`
}

// rawSlotMeta 只声明标量字段，忽略 Fastjson 的嵌套 strPK / $ref 占位对象（api-docs/006 §5.1）。
type rawSlotMeta struct {
	Djdymc flexString `json:"djdymc"`
	Jcb1   flexString `json:"jcb1"`
	Jcb2   flexString `json:"jcb2"`
	Kssj   flexString `json:"kssj"`
	Jssj   flexString `json:"jssj"`
	Ref    flexString `json:"$ref"`
}

// ParseMetaHTML 解析 /jsxsd/kbxx/jsjy_query HTML，提取当前学期、默认节次模式 ID 与校区列表。
//
// 识别假 200 会话失效（登录页 HTML 与 168-188B JS 跳转桩页），统一报 3002；
// 未解析到校区列表或当前学期时报 4002。
func ParseMetaHTML(body string) (term, periodModeID string, campuses []model.ClassroomOption, err error) {
	if jwauth.LooksLoggedOut(body) {
		return "", "", nil, model.NewError(model.CodeSessionExpired, "会话失效，需要重新登录")
	}

	if selectBody, ok := findSelectBody(body, "xnxqh"); ok {
		opts, selected := parseSelectOptions(selectBody)
		if selected != "" {
			term = selected
		} else if len(opts) > 0 {
			term = opts[0].ID
		}
	}
	if term == "" {
		term = findInputValue(body, "xnxqh")
	}

	if selectBody, ok := findSelectBody(body, "kbjcmsid"); ok {
		opts, selected := parseSelectOptions(selectBody)
		if selected != "" {
			periodModeID = selected
		} else if len(opts) > 0 {
			periodModeID = opts[0].ID
		}
	}
	if periodModeID == "" {
		periodModeID = findInputValue(body, "kbjcmsid")
	}
	if periodModeID == "" {
		periodModeID = DefaultPeriodModeID
	}

	if selectBody, ok := findSelectBody(body, "xqbh", "xqid"); ok {
		campuses, _ = parseSelectOptions(selectBody)
	}
	if len(campuses) == 0 {
		return "", "", nil, model.NewError(model.CodeMalformedResponse,
			"空教室查询页未解析到校区列表，可能页面结构已变更")
	}
	if term == "" {
		return "", "", nil, model.NewError(model.CodeMalformedResponse,
			"空教室查询页未解析到当前学期，可能页面结构已变更")
	}

	return term, periodModeID, campuses, nil
}

// ParseBuildingsJSON 解析 /jsxsd/kbxx/jsjy_processAjax?requestType=jxl 返回的教学楼数组。
//
// 识别假 200 会话失效报 3002；返回按 Name 升序、ID 升序稳定排序的去重列表。
func ParseBuildingsJSON(raw []byte) ([]model.ClassroomOption, error) {
	if jwauth.LooksLoggedOut(string(raw)) {
		return nil, model.NewError(model.CodeSessionExpired, "会话失效，需要重新登录")
	}

	trimmed := bytes.TrimSpace(raw)
	if len(trimmed) == 0 || trimmed[0] != '[' {
		return nil, model.NewError(model.CodeMalformedResponse, "教学楼列表响应格式异常")
	}

	var rows []rawAjaxOption
	if err := json.Unmarshal(trimmed, &rows); err != nil {
		return nil, model.WrapError(model.CodeMalformedResponse, "教学楼列表 JSON 解析失败", err)
	}

	seen := make(map[string]struct{}, len(rows))
	out := make([]model.ClassroomOption, 0, len(rows))
	for _, r := range rows {
		id := string(r.Dm)
		if id == "" {
			continue
		}
		if _, dup := seen[id]; dup {
			continue
		}
		seen[id] = struct{}{}
		name := string(r.Dmmc)
		if name == "" {
			name = id
		}
		out = append(out, model.ClassroomOption{ID: id, Name: name})
	}

	sort.SliceStable(out, func(i, j int) bool {
		if out[i].Name != out[j].Name {
			return out[i].Name < out[j].Name
		}
		return out[i].ID < out[j].ID
	})
	return out, nil
}

// ParseQueryMatrix 解析 POST /jsxsd/kbxx/jsjy_query2 返回的 8 元 JSON 数组。
//
// 规则（api-docs/006 §3.3、§5）：
//  1. 识别假 200 会话失效报 3002；
//  2. 兼容 Fastjson 的 `$ref` 占位对象；
//  3. 严格判定所有选中时间槽均为 null 或 "" 才算空闲；
//  4. TotalCount 为上游总教室数，FreeCount 为过滤前空闲总数，Items 为 keyword 过滤后的空闲教室，
//     按 Name 升序 + ID 升序稳定排序。
func ParseQueryMatrix(raw []byte, requestedSlots []string, keyword string) (ParsedMatrix, error) {
	if jwauth.LooksLoggedOut(string(raw)) {
		return ParsedMatrix{}, model.NewError(model.CodeSessionExpired, "会话失效，需要重新登录")
	}

	trimmed := bytes.TrimSpace(raw)
	if len(trimmed) == 0 || trimmed[0] != '[' {
		return ParsedMatrix{}, model.NewError(model.CodeMalformedResponse, "空教室矩阵响应格式异常")
	}

	var matrix []json.RawMessage
	if err := json.Unmarshal(trimmed, &matrix); err != nil {
		return ParsedMatrix{}, model.WrapError(model.CodeMalformedResponse, "空教室矩阵 JSON 解析失败", err)
	}
	if len(matrix) < 8 {
		return ParsedMatrix{}, model.NewError(model.CodeMalformedResponse,
			"空教室矩阵结构不符合预期（非 8 元数组）")
	}

	slots, err := parseMatrixSlots(matrix[0], requestedSlots)
	if err != nil {
		return ParsedMatrix{}, err
	}

	var xqjg flexInt
	if err := json.Unmarshal(matrix[5], &xqjg); err != nil {
		return ParsedMatrix{}, model.WrapError(model.CodeMalformedResponse,
			"空教室矩阵星期跨度解析失败", err)
	}

	var argList []json.RawMessage
	if !isJSONNull(matrix[6]) {
		if err := json.Unmarshal(matrix[6], &argList); err != nil {
			return ParsedMatrix{}, model.WrapError(model.CodeMalformedResponse,
				"空教室矩阵槽位表解析失败", err)
		}
	}

	slotCols := len(argList)
	if slotCols == 0 && int(xqjg) > 0 && len(slots) > 0 {
		slotCols = int(xqjg) * len(slots)
	}
	if slotCols == 0 {
		slotCols = len(requestedSlots)
	}

	var rows [][]json.RawMessage
	if !isJSONNull(matrix[4]) {
		if err := json.Unmarshal(matrix[4], &rows); err != nil {
			return ParsedMatrix{}, model.WrapError(model.CodeMalformedResponse,
				"空教室矩阵行数据解析失败", err)
		}
	}
	if len(rows) > 0 && slotCols <= 0 {
		return ParsedMatrix{}, model.NewError(model.CodeMalformedResponse,
			"空教室矩阵缺少有效时间槽数量")
	}

	kw := strings.ToLower(strings.TrimSpace(keyword))
	items := make([]model.ClassroomItem, 0)
	freeCount := 0

	for _, row := range rows {
		// 矩阵行布局：[教室名, slot_1..slot_N, jsbh, 座位数, 教室类型]
		if len(row) < 1+slotCols+3 {
			return ParsedMatrix{}, model.NewError(model.CodeMalformedResponse,
				"空教室矩阵行长度不足")
		}

		allFree := true
		for col := 1; col <= slotCols; col++ {
			free, cellErr := isCellFree(row[col])
			if cellErr != nil {
				return ParsedMatrix{}, model.WrapError(model.CodeMalformedResponse,
					"空教室矩阵槽位值解析失败", cellErr)
			}
			if !free {
				allFree = false
				break
			}
		}
		if !allFree {
			continue
		}

		freeCount++

		name, err := parseCellString(row[0])
		if err != nil {
			return ParsedMatrix{}, model.WrapError(model.CodeMalformedResponse, "教室名称解析失败", err)
		}
		id, err := parseCellString(row[slotCols+1])
		if err != nil {
			return ParsedMatrix{}, model.WrapError(model.CodeMalformedResponse, "教室编号解析失败", err)
		}
		seats, err := parseCellString(row[slotCols+2])
		if err != nil {
			return ParsedMatrix{}, model.WrapError(model.CodeMalformedResponse, "教室座位数解析失败", err)
		}
		roomType, err := parseCellString(row[slotCols+3])
		if err != nil {
			return ParsedMatrix{}, model.WrapError(model.CodeMalformedResponse, "教室类型解析失败", err)
		}

		if kw != "" &&
			!strings.Contains(strings.ToLower(name), kw) &&
			!strings.Contains(strings.ToLower(roomType), kw) {
			continue
		}

		items = append(items, model.ClassroomItem{
			ID:       id,
			Name:     name,
			Seats:    seats,
			RoomType: roomType,
		})
	}

	sort.SliceStable(items, func(i, j int) bool {
		if items[i].Name != items[j].Name {
			return items[i].Name < items[j].Name
		}
		return items[i].ID < items[j].ID
	})

	return ParsedMatrix{
		Slots:      slots,
		TotalCount: len(rows),
		FreeCount:  freeCount,
		Items:      items,
	}, nil
}

func parseMatrixSlots(raw json.RawMessage, requestedSlots []string) ([]model.ClassroomSlot, error) {
	var rawSlots []rawSlotMeta
	if !isJSONNull(raw) {
		if err := json.Unmarshal(raw, &rawSlots); err != nil {
			return nil, model.WrapError(model.CodeMalformedResponse, "空教室矩阵节次定义解析失败", err)
		}
	}

	out := make([]model.ClassroomSlot, 0, len(rawSlots))
	for _, rs := range rawSlots {
		if rs.Ref != "" && rs.Jcb1 == "" && rs.Jcb2 == "" && rs.Djdymc == "" {
			continue
		}
		code := string(rs.Jcb1) + string(rs.Jcb2)
		slot := model.ClassroomSlot{
			Code:      code,
			Name:      string(rs.Djdymc),
			StartTime: string(rs.Kssj),
			EndTime:   string(rs.Jssj),
		}
		if def, ok := slotDetailByCode(code); ok {
			if slot.Name == "" {
				slot.Name = def.Name
			}
			if slot.StartTime == "" {
				slot.StartTime = def.StartTime
			}
			if slot.EndTime == "" {
				slot.EndTime = def.EndTime
			}
		}
		out = append(out, slot)
	}

	if len(out) == 0 {
		for _, code := range requestedSlots {
			if def, ok := slotDetailByCode(code); ok {
				out = append(out, def)
			} else if code != "" {
				out = append(out, model.ClassroomSlot{Code: code, Name: code})
			}
		}
	}
	return out, nil
}

// isCellFree 严格判定单个矩阵槽位是否空闲：仅 null 或空字符串 "" 为空闲，
// 非空字符串（如 <iconpark-icon ...>）或任何对象（含 Fastjson $ref）均视为占用。
func isCellFree(raw json.RawMessage) (bool, error) {
	trimmed := bytes.TrimSpace(raw)
	if len(trimmed) == 0 || bytes.Equal(trimmed, []byte("null")) {
		return true, nil
	}
	if trimmed[0] == '"' {
		var s string
		if err := json.Unmarshal(trimmed, &s); err != nil {
			return false, err
		}
		return strings.TrimSpace(s) == "", nil
	}
	return false, nil
}

func parseCellString(raw json.RawMessage) (string, error) {
	trimmed := bytes.TrimSpace(raw)
	if len(trimmed) == 0 || bytes.Equal(trimmed, []byte("null")) {
		return "", nil
	}
	if trimmed[0] == '"' {
		var s string
		if err := json.Unmarshal(trimmed, &s); err != nil {
			return "", err
		}
		return strings.TrimSpace(s), nil
	}
	return strings.TrimSpace(string(trimmed)), nil
}

func isJSONNull(raw json.RawMessage) bool {
	trimmed := bytes.TrimSpace(raw)
	return len(trimmed) == 0 || bytes.Equal(trimmed, []byte("null"))
}

func findSelectBody(htmlStr string, targetNames ...string) (string, bool) {
	for _, m := range reSelectBlock.FindAllStringSubmatch(htmlStr, -1) {
		attrs := parseAttrs(m[1])
		id := strings.ToLower(attrs["id"])
		name := strings.ToLower(attrs["name"])
		for _, want := range targetNames {
			w := strings.ToLower(want)
			if id == w || name == w {
				return m[2], true
			}
		}
	}
	return "", false
}

func findInputValue(htmlStr string, targetNames ...string) string {
	for _, m := range reInputTag.FindAllStringSubmatch(htmlStr, -1) {
		attrs := parseAttrs(m[1])
		id := strings.ToLower(attrs["id"])
		name := strings.ToLower(attrs["name"])
		for _, want := range targetNames {
			w := strings.ToLower(want)
			if id == w || name == w {
				if val := strings.TrimSpace(attrs["value"]); val != "" {
					return val
				}
			}
		}
	}
	return ""
}

func parseSelectOptions(selectBody string) ([]model.ClassroomOption, string) {
	matches := reOptionBlock.FindAllStringSubmatch(selectBody, -1)
	seen := make(map[string]struct{}, len(matches))
	opts := make([]model.ClassroomOption, 0, len(matches))
	selectedValue := ""

	for _, m := range matches {
		attrStr := m[1]
		attrs := parseAttrs(attrStr)
		val := strings.TrimSpace(attrs["value"])
		if val == "" {
			continue
		}
		label := strings.TrimSpace(html.UnescapeString(reHTMLTags.ReplaceAllString(m[2], "")))
		if label == "" {
			label = val
		}
		if selectedValue == "" && reSelectedAttr.MatchString(attrStr) {
			selectedValue = val
		}
		if _, dup := seen[val]; dup {
			continue
		}
		seen[val] = struct{}{}
		opts = append(opts, model.ClassroomOption{ID: val, Name: label})
	}
	return opts, selectedValue
}

func parseAttrs(attrStr string) map[string]string {
	out := make(map[string]string)
	for _, m := range reHTMLAttr.FindAllStringSubmatch(attrStr, -1) {
		key := strings.ToLower(strings.TrimSpace(m[1]))
		val := m[2]
		if val == "" {
			val = m[3]
		}
		if val == "" {
			val = m[4]
		}
		out[key] = strings.TrimSpace(html.UnescapeString(val))
	}
	return out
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

// flexInt 兼容整数与字符串数字（例如 xqjg: 1 / "1"）。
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
			return err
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
