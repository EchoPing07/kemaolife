package timetable

import (
	"context"
	"encoding/json"
	"fmt"
	"net/url"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// Client 通过 jwauth 访问教务系统课表接口。
type Client struct {
	auth  *jwauth.Client
	clock core.Clock
}

// NewClient 构造客户端；casBase / jsbBase 为空时用实测默认值（单测用它们指向 httptest）。
func NewClient(doer core.HTTPDoer, clock core.Clock, casBase, jsbBase string) *Client {
	return &Client{
		auth:  jwauth.NewClient(doer, casBase, jsbBase),
		clock: clock,
	}
}

// SetCookies 注入已有会话 Cookie（来自快照或共享会话）。
func (c *Client) SetCookies(cookies map[string]string) {
	c.auth.SetCookies(cookies)
}

// Cookies 返回当前会话 Cookie 的副本；调用方按凭据对待（P6）。
func (c *Client) Cookies() map[string]string {
	return c.auth.Cookies()
}

// HasSession 判断教务会话 Cookie 是否齐全。
func (c *Client) HasSession() bool {
	return c.auth.HasSession()
}

// Login 走统一 CAS 登录，成功后应拿到 jsxsd 会话 Cookie。
func (c *Client) Login(ctx context.Context, user, password string) error {
	return c.auth.Login(ctx, user, password)
}

// IsAlive 探测会话是否仍然有效：会话失效也返回 200，判据是响应内容。
func (c *Client) IsAlive(ctx context.Context) (bool, error) {
	return c.auth.IsAlive(ctx)
}

func (c *Client) sessionCookieNames() []string {
	return c.auth.SessionCookieNames()
}

func (c *Client) get(ctx context.Context, base, path string) (string, error) {
	return c.auth.Get(ctx, base, path)
}

func looksLoggedOut(body string) bool {
	return jwauth.LooksLoggedOut(body)
}

func looksLikeJsxsdPage(body string) bool {
	return jwauth.LooksLikeJsxsdPage(body)
}

// Sync 拉取第 1 周锚点与课表 JSON，产出一份快照。
func (c *Client) Sync(ctx context.Context) (*Snapshot, error) {
	now := c.clock.Now()

	anchorHTML, err := c.auth.Get(ctx, c.auth.JSBBase(), Week1AnchorPath)
	if err != nil {
		return nil, err
	}
	if jwauth.LooksLoggedOut(anchorHTML) {
		return nil, model.NewError(model.CodeSessionExpired, "会话失效，需要重新登录")
	}

	week1Dates, err := ParseWeek1Anchor(anchorHTML, now.Year())
	if err != nil {
		return nil, model.WrapError(model.CodeOf(err),
			fmt.Sprintf("第 1 周锚点页解析失败（响应 %d 字节，日期样式 %d 处）",
				len(anchorHTML), len(reAnchorDate.FindAllString(anchorHTML, -1))), err)
	}

	courses, err := c.fetchCourses(ctx)
	if err != nil {
		return nil, err
	}

	lessons := make([]Lesson, 0, len(courses))
	lastWeek := 0
	for _, course := range courses {
		expanded, maxWeek, err := lessonFromCourse(course)
		if err != nil {
			return nil, model.NewError(model.CodeMalformedResponse,
				"课程行的上课时段或地点无法可靠解析，请重新同步")
		}
		lessons = append(lessons, expanded...)
		if maxWeek > lastWeek {
			lastWeek = maxWeek
		}
	}
	if lastWeek == 0 {
		lastWeek = 1
	}

	if needsTeacherRefine(lessons) {
		if gridHTML, err := c.auth.Get(ctx, c.auth.JSBBase(), CourseGridPath); err == nil && !jwauth.LooksLoggedOut(gridHTML) {
			if gridEntries := ParseCourseGrid(gridHTML); len(gridEntries) > 0 {
				lessons = applyGridTeachers(lessons, gridEntries)
			}
		}
	}

	return &Snapshot{
		Version:     SnapshotVersion,
		SyncedAt:    now,
		Week1Monday: week1Dates[0],
		Week1Dates:  week1Dates,
		SlotTimes:   append([]string(nil), SlotTimes...),
		LastWeek:    lastWeek,
		Lessons:     lessons,
		Cookies:     c.Cookies(),
	}, nil
}

// courseRow 是课表 JSON 的一行（只取用到的字段）。
type courseRow map[string]any

// lessonFromCourse 把一条课程行展开成多个 Lesson（一个时段一个），并返回最大周次。
func lessonFromCourse(row courseRow) ([]Lesson, int, error) {
	name := pickString(row, fieldCourseName)
	sktime := pickString(row, fieldCourseTime)
	if name == "" || sktime == "" {
		return nil, 0, model.NewError(model.CodeMalformedResponse, "课程行缺少必填字段")
	}
	slots, err := ParseSktime(sktime, pickString(row, fieldCourseRoom))
	if err != nil {
		return nil, 0, err
	}

	teacher := pickString(row, fieldCourseTeacher)

	maxWeek := 0
	out := make([]Lesson, 0, len(slots))
	for _, slot := range slots {
		out = append(out, Lesson{
			Name:      name,
			Periods:   slot.Periods,
			Weekday:   slot.Weekday,
			Weeks:     slot.Weeks,
			Teacher:   teacher,
			Location:  slot.Location,
			WeeksText: summarizeWeeks([]Slot{slot}),
		})
		for _, w := range slot.Weeks {
			if w > maxWeek {
				maxWeek = w
			}
		}
	}
	return out, maxWeek, nil
}

func summarizeWeeks(slots []Slot) string {
	set := map[int]bool{}
	for _, s := range slots {
		for _, w := range s.Weeks {
			set[w] = true
		}
	}
	weeks := make([]int, 0, len(set))
	for w := range set {
		weeks = append(weeks, w)
	}
	sortInts(weeks)
	if len(weeks) == 0 {
		return ""
	}

	var parts []string
	start, prev := weeks[0], weeks[0]
	flush := func() {
		if start == prev {
			parts = append(parts, fmt.Sprint(start))
			return
		}
		parts = append(parts, fmt.Sprintf("%d-%d", start, prev))
	}
	for _, w := range weeks[1:] {
		if w == prev+1 {
			prev = w
			continue
		}
		flush()
		start, prev = w, w
	}
	flush()
	return strings.Join(parts, ",") + "周"
}

func (c *Client) fetchCourses(ctx context.Context) ([]courseRow, error) {
	form := url.Values{
		formFieldViewType: {"1"},
		formFieldNeedData: {"1"},
		formFieldBaseURL:  {"/jsxsd"},
		formFieldSfykb:    {"2"},
		formFieldXSFL:     {"理论学时,实践学时,"},
		formFieldPageNum:  {"1"},
		formFieldPageSize: {"300"},
	}
	raw, err := c.auth.PostForm(ctx, c.auth.JSBBase(), CourseListPath, form, map[string]string{
		"X-Requested-With": "XMLHttpRequest",
		"Referer":          c.auth.JSBBase() + "/jsxsd/xskb/xskb_list.do?viweType=1",
	})
	if err != nil {
		return nil, err
	}
	if jwauth.LooksLoggedOut(raw) {
		return nil, model.NewError(model.CodeSessionExpired, "会话失效，需要重新登录")
	}
	return ParseCourseList([]byte(raw))
}

// ParseCourseList 解析课表 JSON：`{"code":0,"data":[...]}`。
func ParseCourseList(raw []byte) ([]courseRow, error) {
	var top map[string]json.RawMessage
	if err := json.Unmarshal(raw, &top); err != nil {
		return nil, model.WrapError(model.CodeMalformedResponse, "课表 JSON 解析失败", err)
	}

	if codeRaw, ok := top["code"]; ok {
		var code int
		if err := json.Unmarshal(codeRaw, &code); err == nil && code != 0 {
			return nil, model.NewError(model.CodeBusinessFailed,
				fmt.Sprintf("课表接口返回业务码 %d", code))
		}
	}

	var rows []courseRow
	found := false
	for _, key := range CourseListKeys {
		body, ok := top[key]
		if !ok {
			continue
		}
		if err := json.Unmarshal(body, &rows); err != nil {
			continue
		}
		found = true
		break
	}
	if !found {
		return nil, model.NewError(model.CodeMalformedResponse,
			"课表 JSON 结构不符合预期（未找到课程数组）")
	}
	return rows, nil
}

func pickString(row map[string]any, key string) string {
	v, ok := row[key]
	if !ok || v == nil {
		return ""
	}
	switch t := v.(type) {
	case string:
		return strings.TrimSpace(t)
	case float64:
		return trimFloat(t)
	case json.Number:
		return t.String()
	default:
		return strings.TrimSpace(fmt.Sprint(t))
	}
}

func trimFloat(f float64) string {
	if f == float64(int64(f)) {
		return fmt.Sprintf("%d", int64(f))
	}
	return fmt.Sprintf("%v", f)
}

func sortInts(a []int) {
	for i := 1; i < len(a); i++ {
		for j := i; j > 0 && a[j] < a[j-1]; j-- {
			a[j], a[j-1] = a[j-1], a[j]
		}
	}
}
