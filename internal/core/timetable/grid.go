package timetable

import (
	"html"
	"regexp"
	"sort"
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// 本文件解析教务整学期网格页（`GET /jsxsd/xskb/xskb_list.do?viweType=0`），
// 用于在课程行含多位教师时按课节补全真实任课教师（api-docs/001 §5.5）。
//
// 为什么需要网格页：`viweType=1` 列表 JSON 把整门课所有教师用逗号拼在 `jg0101mc`
// 里，分周或分时段授课的教师无法按 `sktime` 拆分；网格页的每个课节卡片都给出
// 单一时段的 `老师:<教师>;时间:<周次>周[<节次>节]`，但地点会附加教学楼前缀，
// 因此仅用网格页补全教师，仍以 `viweType=1` 为课程与地点主源。

// GridEntry 是整学期网格页解析出的单条课节记录。
type GridEntry struct {
	Name    string
	Weekday int // 周一 = 1 … 周日 = 7
	Periods string
	Weeks   []int
	Teacher string
}

var (
	reGridTR          = regexp.MustCompile(`(?is)<tr[^>]*>(.*?)</tr>`)
	reGridTD          = regexp.MustCompile(`(?is)<td([^>]*)>(.*?)</td>`)
	reAttrKbDataTd    = regexp.MustCompile(`(?i)\bname\s*=\s*["']kbDataTd["']`)
	reAttrRowspan     = regexp.MustCompile(`(?i)\browspan\s*=\s*["']?(\d+)["']?`)
	reGridItem        = regexp.MustCompile(`(?is)<li([^>]*)>(.*?)</li>`)
	reClassCourseItem = regexp.MustCompile(`(?i)\bclass\s*=\s*["'][^"']*\bcourselists-item\b[^"']*["']`)
	reGridTitle       = regexp.MustCompile(`(?is)<div[^>]*class\s*=\s*["'][^"']*\bqz-hasCourse-title\b[^"']*["'][^>]*>(.*?)</div>`)
	reGridAbbr        = regexp.MustCompile(`(?is)<span[^>]*class\s*=\s*["'][^"']*\bqz-hasCourse-abbrinfo\b[^"']*["'][^>]*>(.*?)</span>`)
	reHTMLTag         = regexp.MustCompile(`<[^>]+>`)
	reGridTime        = regexp.MustCompile(`^(.+?)\[([^\]]+)\]$`)
)

// ParseCourseGrid 从 `viweType=0` 网格页 HTML 解析出全部课节的教师与时段。
//
// 表格按 6 大节 × 7 天排布，跨大节课程通过 `rowspan` 占据后续行的同一星期列，
// 因此必须维护每列剩余占位行数，才能还原每个 `kbDataTd` 对应的真实星期。
// 纯函数，无副作用，无法解析的零碎片段会被跳过。
func ParseCourseGrid(pageHTML string) []GridEntry {
	rows := reGridTR.FindAllStringSubmatch(pageHTML, -1)
	if len(rows) == 0 {
		return nil
	}

	var (
		occupied [7]int // 星期一..周日（下标 0..6）当前仍被上方 rowspan 占用的剩余行数
		entries  []GridEntry
	)

	for _, row := range rows {
		trBody := row[1]
		if !reAttrKbDataTd.MatchString(trBody) {
			continue
		}

		tds := reGridTD.FindAllStringSubmatch(trBody, -1)
		col := 0
		for _, td := range tds {
			attrs, tdBody := td[1], td[2]
			if !reAttrKbDataTd.MatchString(attrs) {
				continue
			}
			for col < 7 && occupied[col] > 0 {
				col++
			}
			if col >= 7 {
				break
			}

			weekday := col + 1
			rs := parseRowspan(attrs)
			occupied[col] = rs

			for _, item := range reGridItem.FindAllStringSubmatch(tdBody, -1) {
				if !reClassCourseItem.MatchString(item[1]) {
					continue
				}
				if ge, ok := parseGridItem(item[2], weekday); ok {
					entries = append(entries, ge)
				}
			}
			col++
		}

		for c := 0; c < 7; c++ {
			if occupied[c] > 0 {
				occupied[c]--
			}
		}
	}
	return entries
}

func parseRowspan(attrs string) int {
	m := reAttrRowspan.FindStringSubmatch(attrs)
	if m == nil {
		return 1
	}
	n, err := strconv.Atoi(m[1])
	if err != nil || n < 1 {
		return 1
	}
	return n
}

func parseGridItem(itemHTML string, weekday int) (GridEntry, bool) {
	tm := reGridTitle.FindStringSubmatch(itemHTML)
	am := reGridAbbr.FindStringSubmatch(itemHTML)
	if tm == nil || am == nil {
		return GridEntry{}, false
	}

	name := cleanHTMLText(tm[1])
	abbr := cleanHTMLText(am[1])
	if name == "" || abbr == "" {
		return GridEntry{}, false
	}

	teacher, weeks, periods, ok := parseGridAbbr(abbr)
	if !ok {
		return GridEntry{}, false
	}
	return GridEntry{
		Name:    name,
		Weekday: weekday,
		Periods: periods,
		Weeks:   weeks,
		Teacher: teacher,
	}, true
}

func cleanHTMLText(raw string) string {
	s := reHTMLTag.ReplaceAllString(raw, "")
	s = html.UnescapeString(s)
	return strings.TrimSpace(strings.Join(strings.Fields(s), " "))
}

// parseGridAbbr 解析课节摘要，如 `老师:<教师>;时间:1-3,6-8周[1-4节];地点:...`。
func parseGridAbbr(abbr string) (teacher string, weeks []int, periods string, ok bool) {
	var timeExpr string
	for _, seg := range strings.FieldsFunc(abbr, func(r rune) bool {
		return r == ';' || r == '；'
	}) {
		seg = strings.TrimSpace(seg)
		if v, matched := cutLabel(seg, "老师"); matched {
			teacher = v
		} else if v, matched := cutLabel(seg, "时间"); matched {
			timeExpr = v
		}
	}
	if teacher == "" || timeExpr == "" {
		return "", nil, "", false
	}

	m := reGridTime.FindStringSubmatch(timeExpr)
	if m == nil {
		return "", nil, "", false
	}
	weeks, err := parseGridWeeks(m[1])
	if err != nil || len(weeks) == 0 {
		return "", nil, "", false
	}
	periodsRaw := strings.TrimSuffix(strings.TrimSpace(m[2]), "节")
	periods = normalizePeriods(periodsRaw)
	if periods == "" {
		return "", nil, "", false
	}
	return teacher, weeks, periods, true
}

func cutLabel(seg, label string) (string, bool) {
	if !strings.HasPrefix(seg, label) {
		return "", false
	}
	rest := strings.TrimSpace(strings.TrimPrefix(seg, label))
	switch {
	case strings.HasPrefix(rest, ":"):
		return strings.TrimSpace(strings.TrimPrefix(rest, ":")), true
	case strings.HasPrefix(rest, "："):
		return strings.TrimSpace(strings.TrimPrefix(rest, "：")), true
	default:
		return "", false
	}
}

// parseGridWeeks 解析网格页周次表达式，如 `1-3,6-8周`、`13周`、`1-16(单)周`、`2-16周(双)`。
func parseGridWeeks(expr string) ([]int, error) {
	expr = strings.TrimSpace(expr)
	if expr == "" {
		return nil, model.NewError(model.CodeMalformedResponse, "网格周次为空")
	}

	// 检测挂在整段末尾的全局单双周标记，如 `1-3,6-8(双)周` 或 `1-16周(单)`。
	globalParity := trailingParity(expr)

	set := map[int]bool{}
	chunks := strings.FieldsFunc(expr, func(r rune) bool {
		return r == ',' || r == '，' || r == '、'
	})
	for _, chunk := range chunks {
		chunk = strings.TrimSpace(chunk)
		if chunk == "" {
			continue
		}
		parity := detectParity(chunk)
		if parity == "" {
			parity = globalParity
		}
		clean := stripWeekDecorators(chunk)
		if clean == "" {
			continue
		}
		ws, err := ExpandWeeks(clean, parity)
		if err != nil {
			return nil, err
		}
		for _, w := range ws {
			set[w] = true
		}
	}
	if len(set) == 0 {
		return nil, model.NewError(model.CodeMalformedResponse, "网格周次未解析出任何周次")
	}
	out := make([]int, 0, len(set))
	for w := range set {
		out = append(out, w)
	}
	sort.Ints(out)
	return out, nil
}

func detectParity(s string) string {
	switch {
	case strings.Contains(s, "单"):
		return "单"
	case strings.Contains(s, "双"):
		return "双"
	default:
		return ""
	}
}

func trailingParity(expr string) string {
	for _, suffix := range []string{"(单)周", "（单）周", "(单周)", "（单周）", "单周", "周(单)", "周（单）", "(单)", "（单）"} {
		if strings.HasSuffix(expr, suffix) {
			return "单"
		}
	}
	for _, suffix := range []string{"(双)周", "（双）周", "(双周)", "（双周）", "双周", "周(双)", "周（双）", "(双)", "（双）"} {
		if strings.HasSuffix(expr, suffix) {
			return "双"
		}
	}
	return ""
}

func stripWeekDecorators(s string) string {
	replacer := strings.NewReplacer(
		"周", "", "单", "", "双", "", "全", "",
		"(", "", ")", "", "（", "", "）", "",
	)
	return strings.TrimSpace(replacer.Replace(s))
}

// splitTeachers 按常见教师分隔符拆出非空教师名，保持原序并去重。
func splitTeachers(raw string) []string {
	parts := strings.FieldsFunc(raw, func(r rune) bool {
		return r == ',' || r == '，' || r == ';' || r == '；' || r == '、'
	})
	seen := make(map[string]bool, len(parts))
	out := make([]string, 0, len(parts))
	for _, p := range parts {
		p = strings.TrimSpace(p)
		if p == "" || seen[p] {
			continue
		}
		seen[p] = true
		out = append(out, p)
	}
	return out
}

// hasMultipleTeachers 判断教师字段是否包含多位教师（即课程级合并名单）。
func hasMultipleTeachers(teacher string) bool {
	return len(splitTeachers(teacher)) >= 2
}

// needsTeacherRefine 判断课节列表里是否存在需要网格页细分教师的多教师课程。
func needsTeacherRefine(lessons []Lesson) bool {
	for _, l := range lessons {
		if hasMultipleTeachers(l.Teacher) {
			return true
		}
	}
	return false
}

type gridSlotKey struct {
	name    string
	weekday int
	periods string
}

// applyGridTeachers 用网格页解析结果回填多教师课节的真实任课教师。
//
// 仅处理含多位教师的课节；单教师课节与网格页未命中的课节原样保留。
// 若同一个 `sktime` 片段内不同周次由不同教师授课，会自动按教师拆分成独立 Lesson，
// 并重算各自的 WeeksText，保持 Location 不变。
func applyGridTeachers(lessons []Lesson, grid []GridEntry) []Lesson {
	if len(lessons) == 0 || len(grid) == 0 {
		return lessons
	}

	index := make(map[gridSlotKey][]GridEntry, len(grid))
	for _, ge := range grid {
		key := gridSlotKey{
			name:    normalizeCourseName(ge.Name),
			weekday: ge.Weekday,
			periods: ge.Periods,
		}
		index[key] = append(index[key], ge)
	}

	out := make([]Lesson, 0, len(lessons))
	for _, lesson := range lessons {
		if !hasMultipleTeachers(lesson.Teacher) {
			out = append(out, lesson)
			continue
		}
		key := gridSlotKey{
			name:    normalizeCourseName(lesson.Name),
			weekday: lesson.Weekday,
			periods: lesson.Periods,
		}
		candidates := index[key]
		if len(candidates) == 0 {
			out = append(out, lesson)
			continue
		}

		// 按周次查网格页教师，并按解析后的教师分组（保持首次出现顺序）。
		type teacherGroup struct {
			teacher string
			weeks   []int
		}
		var groups []*teacherGroup
		byTeacher := make(map[string]*teacherGroup, 2)

		for _, w := range lesson.Weeks {
			resolved := resolveWeekTeacher(candidates, w)
			if resolved == "" {
				resolved = lesson.Teacher
			}
			g, exists := byTeacher[resolved]
			if !exists {
				g = &teacherGroup{teacher: resolved}
				byTeacher[resolved] = g
				groups = append(groups, g)
			}
			g.weeks = append(g.weeks, w)
		}

		if len(groups) == 0 {
			out = append(out, lesson)
			continue
		}
		if len(groups) == 1 {
			updated := lesson
			updated.Teacher = groups[0].teacher
			out = append(out, updated)
			continue
		}

		// 同一 sktime 片段内不同周次由不同教师授课：按教师拆分成独立课节。
		for _, g := range groups {
			sort.Ints(g.weeks)
			split := lesson
			split.Teacher = g.teacher
			split.Weeks = g.weeks
			split.WeeksText = summarizeWeeks([]Slot{{Weeks: g.weeks}})
			out = append(out, split)
		}
	}
	return out
}

func resolveWeekTeacher(candidates []GridEntry, week int) string {
	var names []string
	seen := map[string]bool{}
	for _, ge := range candidates {
		if !containsInt(ge.Weeks, week) {
			continue
		}
		for _, t := range splitTeachers(ge.Teacher) {
			if !seen[t] {
				seen[t] = true
				names = append(names, t)
			}
		}
	}
	return strings.Join(names, ",")
}

func normalizeCourseName(name string) string {
	return strings.TrimSpace(strings.Join(strings.Fields(name), " "))
}
