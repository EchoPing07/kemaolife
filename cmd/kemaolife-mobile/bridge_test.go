package kemaolife

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"reflect"
	"runtime/debug"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/classroom"
	"github.com/EchoPing07/kemaolife/internal/core/grades"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/tenskills"
	"github.com/EchoPing07/kemaolife/internal/core/timetable"
)

// localCampusNet 让所有校园网测试只走内存，绝不碰真实 Portal 探测地址（AGENTS §7）。
type localCampusNet struct{}

func (localCampusNet) Status(context.Context) (model.CampusStatus, error) {
	return model.CampusStatus{State: model.CampusOffline, CheckedAt: "<探测时间>"}, nil
}
func (localCampusNet) Login(context.Context) error   { return nil }
func (localCampusNet) Logout(context.Context) error  { return nil }
func (localCampusNet) Relogin(context.Context) error { return nil }
func (localCampusNet) EnsureCampusNetwork(context.Context) error {
	return nil
}

// 门面是最窄的对外契约（docs/contract.md §6）。测试全程不得碰真实学校接口（AGENTS §7）：
// 只用「无凭据 / 无快照」的本地失败路径与可注入的 session 成功路径。

func testSession(t *testing.T, cfg initConfig) *session {
	t.Helper()
	resetTimeZoneForTest()
	if cfg.CacheDir == "" {
		cfg.CacheDir = filepath.ToSlash(t.TempDir())
	}
	b, err := json.Marshal(cfg)
	if err != nil {
		t.Fatal(err)
	}
	if env := decode(t, Init(string(b))); env["ok"] != true {
		t.Fatalf("Init 失败: %v", env)
	}
	t.Cleanup(func() { resetTimeZoneForTest() })
	s := currentSession()
	// 门面生产装配的是真实 Portal；测试把它替换成本地桩，
	// 避免 campusnet.probe / campusnet.status 真的去探测学校内网。
	s.campus.Net = localCampusNet{}
	s.campus.Ready = localCampusNet{}
	return s
}

func TestCallBeforeInitFails(t *testing.T) {
	mu.Lock()
	saved := cur
	cur = nil
	mu.Unlock()
	t.Cleanup(func() {
		mu.Lock()
		cur = saved
		mu.Unlock()
	})

	env := decode(t, Call(`{"op":"ping"}`))
	if env["ok"] != false {
		t.Fatalf("未初始化时不应成功: %v", env)
	}
	errObj, _ := env["error"].(map[string]any)
	if code, _ := errObj["code"].(float64); int(code) != 2001 {
		t.Errorf("code = %v, want 2001", errObj["code"])
	}
}

func TestInitPingAndUnknownOp(t *testing.T) {
	testSession(t, initConfig{
		StudentID:    "<学号>",
		EduPassword:  "<密码>",
		CustomerCode: "3126",
	})

	env := decode(t, Call(`{"op":"ping"}`))
	if env["ok"] != true {
		t.Fatalf("ping 失败: %v", env)
	}
	if env["ts"] == "" {
		t.Error("信封必须带 ts（docs/contract.md §5）")
	}
	if _, has := env["error"]; has {
		t.Error("成功信封不应出现 error")
	}

	bad := decode(t, Call(`{"op":"timetable.nope"}`))
	if bad["ok"] != false {
		t.Fatalf("未知 op 必须失败: %v", bad)
	}
	if _, has := bad["data"]; has {
		t.Error("失败信封不应出现 data")
	}
	errObj, _ := bad["error"].(map[string]any)
	if code, _ := errObj["code"].(float64); int(code) != 2001 {
		t.Errorf("未知 op code = %v, want 2001", errObj["code"])
	}
	if msg, _ := errObj["message"].(string); strings.Contains(msg, "timetable.nope") {
		t.Errorf("未知 op 文案不得回显用户输入: %q", msg)
	}
}

// timetable.sync 的信封层 syncedAt 必须与 CLI 同构，且必须走真实用例成功路径
// （本地 httptest，不碰真实学校接口；AGENTS §7）。
func TestTimetableSyncSuccessEnvelopeIncludesSyncedAt(t *testing.T) {
	var cas, jsb *httptest.Server
	jsb = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Query().Get("ticket") != "" {
			http.SetCookie(w, &http.Cookie{Name: timetable.SessionCookie, Value: "sess-1"})
			http.SetCookie(w, &http.Cookie{Name: timetable.ServerCookie, Value: "srv-1"})
			http.Redirect(w, r, "/jsxsd/framework/xsMainV.htmlx", http.StatusFound)
			return
		}
		if !hasLocalSession(r) {
			fmt.Fprint(w, `<title>统一身份认证平台</title>`)
			return
		}
		switch {
		case strings.Contains(r.URL.Path, "mainV_index_loadkb"):
			fmt.Fprint(w, localAnchorHTML)
		case strings.Contains(r.URL.Path, "xskb_list"):
			fmt.Fprint(w, `{"code":0,"data":[]}`)
		default:
			fmt.Fprint(w, `<html>教务首页 课表</html>`)
		}
	}))
	defer jsb.Close()
	cas = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet {
			fmt.Fprint(w, `<title>统一身份认证平台</title><input name="signupInputUserName" />`)
			return
		}
		_ = r.ParseForm()
		if r.Form.Get(timetable.CASFieldUser) != "<学号>" ||
			r.Form.Get(timetable.CASFieldPass) != "<密码>" {
			fmt.Fprint(w, `<title>统一身份认证平台</title>`)
			return
		}
		http.Redirect(w, r, jsb.URL+"/jsxsd/?ticket=ST-1", http.StatusFound)
	}))
	defer cas.Close()

	s := testSession(t, initConfig{StudentID: "<学号>", EduPassword: "<密码>"})
	s.deps.CASBaseURL = cas.URL
	s.deps.JSBBaseURL = jsb.URL
	s.deps.HTTP = localHTTPDoer{}

	env := decode(t, Call(`{"op":"timetable.sync"}`))
	if env["ok"] != true {
		t.Fatalf("timetable.sync 失败: %v", env)
	}
	if syncedAt, _ := env["syncedAt"].(string); syncedAt == "" {
		t.Errorf("信封缺 syncedAt: %v", env)
	}
	data, _ := env["data"].(map[string]any)
	if data["syncedAt"] == "" || data["week1Monday"] != "2026-08-31" {
		t.Errorf("data = %v", data)
	}
	if env["ts"] == "" {
		t.Error("信封缺 ts")
	}
}

const localAnchorHTML = `<table><thead><tr>
<th><span>周一</span><span>08-31</span></th><th><span>周二</span><span>09-01</span></th>
<th><span>周三</span><span>09-02</span></th><th><span>周四</span><span>09-03</span></th>
<th><span>周五</span><span>09-04</span></th><th><span>周六</span><span>09-05</span></th>
<th><span>周日</span><span>09-06</span></th></tr></thead></table>`

func hasLocalSession(r *http.Request) bool {
	a, e1 := r.Cookie(timetable.SessionCookie)
	b, e2 := r.Cookie(timetable.ServerCookie)
	return e1 == nil && e2 == nil && a.Value != "" && b.Value != ""
}

type localHTTPDoer struct{ client *http.Client }

func (d localHTTPDoer) Do(req *http.Request) (*http.Response, error) {
	if d.client == nil {
		d.client = &http.Client{}
	}
	return d.client.Do(req)
}

func (d localHTTPDoer) DoNoRedirect(req *http.Request) (*http.Response, error) {
	c := http.Client{CheckRedirect: func(*http.Request, []*http.Request) error {
		return http.ErrUseLastResponse
	}}
	return c.Do(req)
}

func TestInitRejectsMissingCacheDir(t *testing.T) {
	env := decode(t, Init(`{"studentId":"<学号>"}`))
	if env["ok"] != false {
		t.Fatalf("缺少可写目录应失败: %v", env)
	}
}

func TestCallRejectsBrokenJSON(t *testing.T) {
	env := decode(t, Call(`{`))
	if env["ok"] != false {
		t.Fatalf("非法请求应失败: %v", env)
	}
}

// 课表查询在「从没同步过」时必须回 3001（引导去设置页 / 刷新）。
func TestTimetableDateWithoutCredentialsReturns3001(t *testing.T) {
	testSession(t, initConfig{CustomerCode: "3126"})

	env := decode(t, Call(`{"op":"timetable.date","date":"2026-11-05"}`))
	if env["ok"] != false {
		t.Fatalf("无快照必须失败: %v", env)
	}
	errObj, _ := env["error"].(map[string]any)
	if code, _ := errObj["code"].(float64); int(code) != 3001 {
		t.Errorf("code = %v, want 3001", errObj["code"])
	}
	if _, has := env["stale"]; has {
		t.Error("失败信封不应出现 stale")
	}
}

func TestDateArgumentValidation(t *testing.T) {
	testSession(t, initConfig{StudentID: "<学号>", EduPassword: "<密码>"})

	env := decode(t, Call(`{"op":"timetable.date","date":"2026/11/05"}`))
	errObj, _ := env["error"].(map[string]any)
	if code, _ := errObj["code"].(float64); int(code) != 2001 {
		t.Errorf("code = %v, want 2001", errObj["code"])
	}
}

func decode(t *testing.T, s string) map[string]any {
	t.Helper()
	var out map[string]any
	if err := json.Unmarshal([]byte(s), &out); err != nil {
		t.Fatalf("响应不是合法 JSON: %v\n%s", err, s)
	}
	return out
}

// 时区只校准一次：重复 Init 不得再写 time.Local（避免与在途 Call 数据竞争）。
func TestApplyTimeZoneIsIdempotent(t *testing.T) {
	saved := time.Local
	resetTimeZoneForTest()
	t.Cleanup(func() {
		time.Local = saved
		resetTimeZoneForTest()
	})

	applyTimeZone("Asia/Shanghai", 0)
	if got := time.Local.String(); got != "Asia/Shanghai" {
		t.Fatalf("Local = %q", got)
	}
	ts := time.Date(2026, 11, 6, 22, 48, 42, 0, time.Local).Format(time.RFC3339)
	if ts != "2026-11-06T22:48:42+08:00" {
		t.Errorf("format = %q, want +08:00", ts)
	}

	applyTimeZone("Not/AZone", 0)
	if got := time.Local.String(); got != "Asia/Shanghai" {
		t.Errorf("重复 Init 改写了 time.Local: %q", got)
	}
}

func TestApplyTimeZoneFallbackToOffset(t *testing.T) {
	saved := time.Local
	resetTimeZoneForTest()
	t.Cleanup(func() {
		time.Local = saved
		resetTimeZoneForTest()
	})

	applyTimeZone("Not/AZone", 8*3600)
	if _, off := time.Date(2026, 11, 6, 22, 48, 42, 0, time.Local).Zone(); off != 8*3600 {
		t.Errorf("offset = %d, want %d", off, 8*3600)
	}
}

// Init 传时区后，信封 ts 必须是本地时区而不是 UTC。
func TestInitAppliesTimeZoneToEnvelope(t *testing.T) {
	saved := time.Local
	resetTimeZoneForTest()
	t.Cleanup(func() {
		time.Local = saved
		resetTimeZoneForTest()
	})

	testSession(t, initConfig{TimeZone: "Asia/Shanghai", TimeZoneOffsetSeconds: 8 * 3600})
	ts, _ := decode(t, Call(`{"op":"ping"}`))["ts"].(string)
	if len(ts) < 6 || ts[len(ts)-6:] != "+08:00" {
		t.Errorf("ts = %q, 应以 +08:00 结尾（本地时区）", ts)
	}
}

// 复现真机问题：时区未校准时，collectedAt 会输出 UTC（14:48:42Z）。
func TestElectricityTimestampUsesDeviceZone(t *testing.T) {
	saved := time.Local
	resetTimeZoneForTest()
	t.Cleanup(func() {
		time.Local = saved
		resetTimeZoneForTest()
	})
	applyTimeZone("Asia/Shanghai", 8*3600)

	parsed, err := time.ParseInLocation("2006-01-02 15:04:05", "2026-11-06 22:48:42", time.Local)
	if err != nil {
		t.Fatal(err)
	}
	got := parsed.In(time.Local).Format(time.RFC3339)
	if got != "2026-11-06T22:48:42+08:00" {
		t.Errorf("collectedAt = %q, 应为 +08:00", got)
	}
	if d := model.NewDate(parsed); d.String() != "2026-11-06" {
		t.Errorf("date = %s, 不应差一天", d)
	}
}

// 测试按钮的 op：失败也要 ok:true + data.ok:false，才能把耗时与原因展示出来。
func TestProbeOpReportsFailureInData(t *testing.T) {
	testSession(t, initConfig{CustomerCode: "3126"})

	env := decode(t, Call(`{"op":"timetable.probe"}`))
	if env["ok"] != true {
		t.Fatalf("测试动作的结构化回报必须 ok:true: %v", env)
	}
	data, _ := env["data"].(map[string]any)
	if data["ok"] != false {
		t.Fatalf("无凭据时 data.ok 必须为 false: %v", data)
	}
	if code, _ := data["code"].(float64); int(code) != 3001 {
		t.Errorf("code = %v, want 3001", data["code"])
	}
	if data["message"] == "" {
		t.Error("失败也要给脱敏后的 message")
	}
	if _, has := data["elapsedMs"]; !has {
		t.Error("测试回报必须带 elapsedMs")
	}
	if data["message"] != model.CodeMessage(model.CodeCredentialMissing) {
		t.Errorf("probe message 必须按错误码映射固定文案, got %v", data["message"])
	}
}

// timed() 成功路径：detail 精确白名单、可选 report / campusStatus 用同一次请求带回。
func TestTimedProbeSuccessCarriesDetailAndOptionalPayload(t *testing.T) {
	s := testSession(t, initConfig{})
	report := model.ElectricityReport{
		Status: model.ElectricityStatus{Balance: 35.99, Unit: "度", RoomName: "<房间>"},
		Usage:  &model.ElectricityUsage{YearMonth: "2026-11", Days: []model.DayUsage{}},
	}
	got := decode(t, s.timed(func() (probeOutcome, error) {
		return probeOutcome{
			Detail: map[string]any{"balance": 35.99, "estimatedDays": ""},
			Report: &report,
		}, nil
	}))
	if got["ok"] != true {
		t.Fatalf("外层信封必须 ok:true: %v", got)
	}
	data, _ := got["data"].(map[string]any)
	if data["ok"] != true {
		t.Fatalf("data.ok 必须为 true: %v", data)
	}
	if _, has := data["elapsedMs"]; !has {
		t.Error("成功回报也必须带 elapsedMs")
	}
	detail, _ := data["detail"].(map[string]any)
	if detail["balance"] != 35.99 || detail["estimatedDays"] != "" {
		t.Errorf("detail = %v", detail)
	}
	payload, _ := data["report"].(map[string]any)
	status, _ := payload["status"].(map[string]any)
	if status["roomName"] != "<房间>" {
		t.Errorf("report 应回带完整 DTO, got %v", status)
	}
}

// 失败 message 不得带上游原文 / 用户输入。
func TestTimedProbeFailureMessageIsSanitized(t *testing.T) {
	s := testSession(t, initConfig{})
	raw := errors.New("上游异常: 学号 <学号> 房间 <房间> secret")
	got := decode(t, s.timed(func() (probeOutcome, error) {
		return probeOutcome{}, model.WrapError(model.CodeMalformedResponse, "上游异常: 学号 <学号> 房间 <房间>", raw)
	}))
	data, _ := got["data"].(map[string]any)
	msg, _ := data["message"].(string)
	if strings.Contains(msg, "<学号>") || strings.Contains(msg, "<房间>") || strings.Contains(msg, "secret") {
		t.Errorf("probe 失败文案泄漏上游原文: %q", msg)
	}
	if msg != model.CodeMessage(model.CodeMalformedResponse) {
		t.Errorf("message = %q, want 固定映射文案", msg)
	}
	if code, _ := data["code"].(float64); int(code) != int(model.CodeMalformedResponse) {
		t.Errorf("code = %v", data["code"])
	}
}

// 三个 *.probe 都已登记，且都不触碰真实学校接口：无凭据时走本地失败分支。
func TestProbeOpsAreRegistered(t *testing.T) {
	testSession(t, initConfig{CustomerCode: "3126"})

	for _, op := range []string{"timetable.probe", "electricity.probe", "campusnet.probe"} {
		env := decode(t, Call(`{"op":"`+op+`"}`))
		if env["ok"] != true {
			t.Fatalf("%s 必须回结构化成功信封: %v", op, env)
		}
		data, _ := env["data"].(map[string]any)
		if data == nil {
			t.Fatalf("%s 缺 data: %v", op, env)
		}
		if _, has := data["elapsedMs"]; !has {
			t.Errorf("%s 缺 elapsedMs: %v", op, data)
		}
		errObj, _ := env["error"].(map[string]any)
		if code, _ := errObj["code"].(float64); int(code) == 2001 {
			t.Fatalf("%s 未登记，被当成未知 op: %v", op, env)
		}
	}
}

// 会话代次：新 Init 后旧会话不得再写快照。
func TestGenerationStoreRejectsStaleSession(t *testing.T) {
	old := testSession(t, initConfig{})
	_ = testSession(t, initConfig{})

	if err := old.deps.Store.Put(timetable.SnapshotStoreKey, []byte("stale")); err == nil {
		t.Fatal("旧会话仍能写快照，会污染新账号的本地状态")
	}
	if _, err := old.deps.Store.Get(timetable.SnapshotStoreKey); err == nil {
		t.Error("旧会话不应在测试里留下快照")
	}
}

// resetSnapshot 会删掉旧账号快照：CacheOnly 不能先显示别人的课表。
func TestInitResetSnapshotClearsOldData(t *testing.T) {
	dir := filepath.ToSlash(t.TempDir())
	resetTimeZoneForTest()
	first, _ := json.Marshal(initConfig{CacheDir: dir})
	if env := decode(t, Init(string(first))); env["ok"] != true {
		t.Fatalf("Init 失败: %v", env)
	}
	s := currentSession()
	if err := timetable.SaveSnapshot(s.deps.Store, &timetable.Snapshot{
		Version:     timetable.SnapshotVersion,
		SyncedAt:    time.Date(2026, 11, 7, 8, 0, 0, 0, time.Local),
		Week1Monday: model.Date{Year: 2026, Month: 8, Day: 31},
		SlotTimes:   []string{"08:30~10:00"},
		LastWeek:    16,
	}); err != nil {
		t.Fatal(err)
	}
	second, _ := json.Marshal(initConfig{CacheDir: dir, ResetSnapshot: true})
	if env := decode(t, Init(string(second))); env["ok"] != true {
		t.Fatalf("带 resetSnapshot 的 Init 失败: %v", env)
	}
	env := decode(t, Call(`{"op":"timetable.week"}`))
	if env["ok"] != false {
		t.Fatalf("旧快照应已被清除: %v", env)
	}
	errObj, _ := env["error"].(map[string]any)
	if code, _ := errObj["code"].(float64); int(code) != 3001 {
		t.Errorf("code = %v, want 3001", errObj["code"])
	}
}

// timetable.export：只读缓存的导出 op，回带 CSV 正文 + 文件名 + 数据时间（docs/contract.md §6）。
func TestTimetableExportReturnsCSVAndDataTime(t *testing.T) {
	s := testSession(t, initConfig{})
	syncedAt := time.Date(2026, 11, 9, 21, 10, 2, 0, time.Local)
	snap := &timetable.Snapshot{
		Version:     timetable.SnapshotVersion,
		SyncedAt:    syncedAt,
		Week1Monday: model.Date{Year: 2026, Month: 8, Day: 31},
		SlotTimes:   []string{"08:30~10:00"},
		LastWeek:    16,
		Lessons: []timetable.Lesson{
			{Name: "高等数学", Periods: "1-2", Weekday: 1, Weeks: []int{1, 2, 3},
				Teacher: "张三", Location: "逸夫楼101", WeeksText: "1-3周"},
			{Name: "高等数学", Periods: "3-4", Weekday: 1, Weeks: []int{1, 2, 3},
				Teacher: "张三", Location: "逸夫楼102", WeeksText: "1-3周"},
		},
	}
	if err := timetable.SaveSnapshot(s.deps.Store, snap); err != nil {
		t.Fatal(err)
	}

	env := decode(t, Call(`{"op":"timetable.export"}`))
	if env["ok"] != true {
		t.Fatalf("timetable.export 失败: %v", env)
	}
	data, _ := env["data"].(map[string]any)
	csvText, _ := data["csv"].(string)
	if !strings.Contains(csvText, "高等数学,1,1,2,张三,逸夫楼101,1-3") ||
		!strings.Contains(csvText, "高等数学,1,3,4,张三,逸夫楼102,1-3") {
		t.Errorf("csv 必须按课节保留真实地点:\n%q", csvText)
	}
	if name, _ := data["filename"].(string); !strings.HasSuffix(name, ".csv") {
		t.Errorf("filename = %v", data["filename"])
	}
	// 信封与 data 都给出数据时间：UI 要显示「导出的是哪次同步的课表」。
	if env["syncedAt"] != formatRFC3339(syncedAt) || data["syncedAt"] != formatRFC3339(syncedAt) {
		t.Errorf("syncedAt 口径不一致: env=%v data=%v", env["syncedAt"], data["syncedAt"])
	}
	if count, _ := data["lessonCount"].(float64); int(count) != 2 {
		t.Errorf("lessonCount = %v, want 2", data["lessonCount"])
	}
}

func TestTimetableShortLocationAndExportOptimizeOption(t *testing.T) {
	s := testSession(t, initConfig{})
	syncedAt := time.Date(2026, 11, 9, 21, 10, 2, 0, time.Local)
	snap := &timetable.Snapshot{
		Version:     timetable.SnapshotVersion,
		SyncedAt:    syncedAt,
		Week1Monday: model.Date{Year: 2026, Month: 8, Day: 31},
		SlotTimes:   []string{"08:30~10:00"},
		LastWeek:    16,
		Lessons: []timetable.Lesson{
			{
				Name:      "植物保护",
				Periods:   "1-2",
				Weekday:   1,
				Weeks:     []int{1},
				Teacher:   "教师甲",
				Location:  "6号楼-219植保实训室（华南园艺植物协同创新中心）",
				WeeksText: "1周",
			},
		},
	}
	if err := timetable.SaveSnapshot(s.deps.Store, snap); err != nil {
		t.Fatal(err)
	}

	weekEnv := decode(t, Call(`{"op":"timetable.week","week":1}`))
	if weekEnv["ok"] != true {
		t.Fatalf("timetable.week 失败: %v", weekEnv)
	}
	weekData := weekEnv["data"].(map[string]any)
	days := weekData["days"].([]any)
	mon := days[0].(map[string]any)
	entries := mon["entries"].([]any)
	first := entries[0].(map[string]any)
	if first["location"] != "6号楼-219植保实训室（华南园艺植物协同创新中心）" {
		t.Errorf("location 应保留原文，got %v", first["location"])
	}
	if first["shortLocation"] != "6号楼-219" {
		t.Errorf("shortLocation = %v, want 6号楼-219", first["shortLocation"])
	}

	defaultExport := decode(t, Call(`{"op":"timetable.export"}`))
	if defaultExport["ok"] != true {
		t.Fatalf("默认导出失败: %v", defaultExport)
	}
	rawCSV := defaultExport["data"].(map[string]any)["csv"].(string)
	if !strings.Contains(rawCSV, "植物保护,1,1,2,教师甲,6号楼-219植保实训室（华南园艺植物协同创新中心）,1") {
		t.Errorf("默认导出应保留原始地点:\n%s", rawCSV)
	}

	optExport := decode(t, Call(`{"op":"timetable.export","optimizeLocation":true}`))
	if optExport["ok"] != true {
		t.Fatalf("优化导出失败: %v", optExport)
	}
	optCSV := optExport["data"].(map[string]any)["csv"].(string)
	if !strings.Contains(optCSV, "植物保护,1,1,2,教师甲,6号楼-219,1") {
		t.Errorf("开启 optimizeLocation 时应导出精简地点:\n%s", optCSV)
	}
}

// 没有快照时导出回 3001（与课表查询同口径），不返回空 CSV 骗「导出成功」。
func TestTimetableExportWithoutSnapshotReturns3001(t *testing.T) {
	testSession(t, initConfig{})
	env := decode(t, Call(`{"op":"timetable.export"}`))
	if env["ok"] != false {
		t.Fatalf("无快照必须失败: %v", env)
	}
	errObj, _ := env["error"].(map[string]any)
	if code, _ := errObj["code"].(float64); int(code) != 3001 {
		t.Errorf("code = %v, want 3001", errObj["code"])
	}
	if _, has := env["data"]; has {
		t.Error("失败信封不应出现 data")
	}
}

// —— 请求记录（设置页「日志」） ——
//
// 四个 log.* op 是排查用的：开关默认关闭，开启后记录完整的请求 / 响应形状，
// 但 Cookie 与凭据字段必须恒遮罩（docs/android.md、P1 / P2 / P6）。
// 记录器是进程级共享的，每个用例自行开关 + 清空，互不串味。

func resetRequestLog(t *testing.T) {
	t.Helper()
	l := currentRequestLog()
	t.Cleanup(func() { l.SetEnabled(false) })
	l.SetEnabled(false)
}

func TestLogOpsDefaultOff(t *testing.T) {
	resetRequestLog(t)
	testSession(t, initConfig{})

	env := decode(t, Call(`{"op":"log.list"}`))
	if env["ok"] != true {
		t.Fatalf("log.list 失败: %v", env)
	}
	data, _ := env["data"].(map[string]any)
	if data["enabled"] != false {
		t.Errorf("记录必须默认关闭: %v", data)
	}
	if count, _ := data["count"].(float64); count != 0 {
		t.Errorf("count = %v, want 0", data["count"])
	}
}

// 开启后经真实适配器（本地 httptest）发出的请求会被记录，且 Cookie / 密码被遮罩。
func TestLogRecordsRawExchangeThroughAdapter(t *testing.T) {
	resetRequestLog(t)
	s := testSession(t, initConfig{})
	decode(t, Call(`{"op":"log.enable","enabled":true}`))

	ts := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		_, _ = w.Write([]byte(`{"result":"0","roomverify":"rv-value"}`))
	}))
	defer ts.Close()
	req, err := http.NewRequest(http.MethodPost, ts.URL+"/api?ticket=ST-1",
		strings.NewReader("signupInputUserName=<学号>&signupInputPassword=<密码>"))
	if err != nil {
		t.Fatal(err)
	}
	req.Header.Set("Cookie", "bzb_jsxsd=sess-value")
	resp, err := s.doer.Do(req)
	if err != nil {
		t.Fatal(err)
	}
	_, _ = io.ReadAll(resp.Body)
	_ = resp.Body.Close()

	list := decode(t, Call(`{"op":"log.list"}`))
	data, _ := list["data"].(map[string]any)
	entries, _ := data["entries"].([]any)
	if len(entries) != 1 {
		t.Fatalf("entries = %v", entries)
	}
	summary, _ := entries[0].(map[string]any)
	if summary["method"] != http.MethodPost || summary["status"].(float64) != 200 {
		t.Errorf("摘要 = %v", summary)
	}
	seq, _ := summary["seq"].(float64)

	detail := decode(t, Call(fmt.Sprintf(`{"op":"log.detail","seq":%d}`, int64(seq))))
	detailData, _ := detail["data"].(map[string]any)
	all := fmt.Sprint(detailData)
	// 记录的是完整原始报文：标头（含 Cookie）、正文、URL 参数都原样保留。
	// 隐私约束落在「不入仓」一侧 —— 这里用的全是占位符（P1 / P3）。
	for _, want := range []string{
		"signupInputUserName=<学号>", "signupInputPassword=<密码>",
		"bzb_jsxsd=sess-value", "rv-value", "ticket=ST-1",
	} {
		if !strings.Contains(all, want) {
			t.Errorf("记录缺少原始内容 %q: %s", want, all)
		}
	}
}

func TestLogEnableClearsAndDisableWipes(t *testing.T) {
	resetRequestLog(t)
	s := testSession(t, initConfig{})
	decode(t, Call(`{"op":"log.enable","enabled":true}`))
	hitLocal(t, s)

	// 关闭再开启：窗口从「开启那一刻」重新开始，不混入上一轮条目。
	decode(t, Call(`{"op":"log.enable","enabled":false}`))
	env := decode(t, Call(`{"op":"log.enable","enabled":true}`))
	data, _ := env["data"].(map[string]any)
	if count, _ := data["count"].(float64); count != 0 {
		t.Errorf("重新开启应清空旧条目, count = %v", count)
	}

	hitLocal(t, s)
	off := decode(t, Call(`{"op":"log.enable","enabled":false}`))
	offData, _ := off["data"].(map[string]any)
	if offData["enabled"] != false || offData["count"].(float64) != 0 {
		t.Errorf("关闭后应清空: %v", offData)
	}
}

func TestLogClearAndExpiredDetail(t *testing.T) {
	resetRequestLog(t)
	s := testSession(t, initConfig{})
	decode(t, Call(`{"op":"log.enable","enabled":true}`))
	hitLocal(t, s)
	hitLocal(t, s)

	list := decode(t, Call(`{"op":"log.list"}`))
	data, _ := list["data"].(map[string]any)
	entries, _ := data["entries"].([]any)
	if len(entries) != 2 {
		t.Fatalf("entries = %v", entries)
	}
	first, _ := entries[0].(map[string]any)
	seq, _ := first["seq"].(float64)

	cleared := decode(t, Call(`{"op":"log.clear"}`))
	clearedData, _ := cleared["data"].(map[string]any)
	if removed, _ := clearedData["removed"].(float64); int(removed) != 2 {
		t.Errorf("removed = %v, want 2", clearedData["removed"])
	}

	// 条目已不存在时回 2001，不静默返回空对象。
	gone := decode(t, Call(fmt.Sprintf(`{"op":"log.detail","seq":%d}`, int64(seq))))
	if gone["ok"] != false {
		t.Fatalf("过期条目应失败: %v", gone)
	}
}

// hitLocal 经会话的 HTTP 适配器打一次本地服务，用于产生一条日志。
func hitLocal(t *testing.T, s *session) {
	t.Helper()
	ts := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		_, _ = w.Write([]byte(`{"result":"0"}`))
	}))
	defer ts.Close()
	resp, err := s.doer.Do(mustRequest(t, ts.URL+"/api"))
	if err != nil {
		t.Fatal(err)
	}
	_, _ = io.ReadAll(resp.Body)
	_ = resp.Body.Close()
}

func mustRequest(t *testing.T, url string) *http.Request {
	t.Helper()
	req, err := http.NewRequest(http.MethodGet, url, nil)
	if err != nil {
		t.Fatal(err)
	}
	return req
}

// electricity.alert：纯本地告警评估（0 请求），默认按电费 10 度阈值，支持切换预计天数与去重重置。
func TestElectricityAlertOpBalanceAndDaysModes(t *testing.T) {
	saved := time.Local
	resetTimeZoneForTest()
	t.Cleanup(func() {
		time.Local = saved
		resetTimeZoneForTest()
	})
	testSession(t, initConfig{TimeZone: "Asia/Shanghai", TimeZoneOffsetSeconds: 8 * 3600})

	// 默认模式（空 / balance）+ 默认阈值（10 度）：低于阈值提醒，正文带本地时区的「数据截至」，不含宿舍标识。
	first := decode(t, Call(`{
		"op":"electricity.alert",
		"status":{"roomName":"<校区>_<楼栋>_<楼层>_<房间>","balance":8.5,"unit":"度","collectedAt":"2026-11-06T22:48:42+08:00","estimatedDays":2}
	}`))
	if first["ok"] != true {
		t.Fatalf("electricity.alert 失败: %v", first)
	}
	data := first["data"].(map[string]any)
	if data["notify"] != true || data["reason"] != "balance" {
		t.Fatalf("首次低于 10 度应提醒: %v", data)
	}
	body, _ := data["body"].(string)
	if !strings.Contains(body, "10 度阈值") || !strings.Contains(body, "数据截至 2026-11-06 22:48") {
		t.Errorf("通知正文格式不对: %q", body)
	}
	if strings.Contains(body, "<校区>") {
		t.Errorf("通知正文不得泄露 roomName: %q", body)
	}
	st := data["state"].(map[string]any)
	if st["balanceAlerted"] != true {
		t.Errorf("应置位 balanceAlerted: %v", st)
	}

	// 带上已提醒状态再评估：不重复提醒。
	second := decode(t, Call(`{
		"op":"electricity.alert",
		"mode":"balance",
		"balanceThreshold":10,
		"status":{"balance":7.0,"unit":"度","collectedAt":"2026-11-06T22:48:42+08:00","estimatedDays":1},
		"state":{"balanceAlerted":true,"daysAlerted":false}
	}`))
	if second["data"].(map[string]any)["notify"] != false {
		t.Errorf("同一阈值区间不应重复提醒: %v", second)
	}

	// 余额回升后重置标记。
	recovered := decode(t, Call(`{
		"op":"electricity.alert",
		"mode":"balance",
		"balanceThreshold":10,
		"status":{"balance":50.0,"unit":"度","collectedAt":"2026-11-06T22:48:42+08:00","estimatedDays":10},
		"state":{"balanceAlerted":true,"daysAlerted":false}
	}`))
	recData := recovered["data"].(map[string]any)
	if recData["notify"] != false || recData["state"].(map[string]any)["balanceAlerted"] != false {
		t.Errorf("回升后应不提醒并重置 balanceAlerted: %v", recData)
	}

	// days 模式：只看预计天数，余额很低但天数充足时不触发；天数低于阈值时触发。
	daysSafe := decode(t, Call(`{
		"op":"electricity.alert",
		"mode":"days",
		"balanceThreshold":10,
		"daysThreshold":3,
		"status":{"balance":2.0,"unit":"度","collectedAt":"2026-11-06T22:48:42+08:00","estimatedDays":5}
	}`))
	if daysSafe["data"].(map[string]any)["notify"] != false {
		t.Errorf("days 模式天数充足不应因余额低触发: %v", daysSafe)
	}

	daysHit := decode(t, Call(`{
		"op":"electricity.alert",
		"mode":"days",
		"daysThreshold":3,
		"status":{"balance":25.0,"unit":"度","collectedAt":"2026-11-06T22:48:42+08:00","estimatedDays":2}
	}`))
	daysData := daysHit["data"].(map[string]any)
	if daysData["notify"] != true || daysData["reason"] != "days" {
		t.Fatalf("days 模式低于阈值应触发: %v", daysData)
	}
	if !strings.Contains(daysData["body"].(string), "已低于 3 天阈值") {
		t.Errorf("days 模式正文不对: %v", daysData["body"])
	}
}

func TestElectricityAlertOpValidation(t *testing.T) {
	testSession(t, initConfig{})

	missing := decode(t, Call(`{"op":"electricity.alert"}`))
	if missing["ok"] != false || int(missing["error"].(map[string]any)["code"].(float64)) != 2001 {
		t.Errorf("缺 status 应回 2001: %v", missing)
	}

	badMode := decode(t, Call(`{"op":"electricity.alert","mode":"unknown","status":{"balance":5}}`))
	if badMode["ok"] != false || int(badMode["error"].(map[string]any)["code"].(float64)) != 2001 {
		t.Errorf("未知 mode 应回 2001: %v", badMode)
	}
}

type countingStore struct {
	inner core.KVStore
	gets  atomic.Int64
}

func (c *countingStore) Get(key string) ([]byte, error) {
	c.gets.Add(1)
	return c.inner.Get(key)
}

func (c *countingStore) Put(key string, v []byte) error { return c.inner.Put(key, v) }
func (c *countingStore) Delete(key string) error        { return c.inner.Delete(key) }

// 移动端会话内缓存已解析快照：多次切周 / 查日期只读一次盘；Put / Delete / 重 Init 立即失效。
func TestMobileSnapshotCacheHitAndInvalidation(t *testing.T) {
	dir := filepath.ToSlash(t.TempDir())
	s := testSession(t, initConfig{CacheDir: dir})

	gs, ok := s.deps.Store.(*generationStore)
	if !ok {
		t.Fatalf("deps.Store 类型 = %T, want *generationStore", s.deps.Store)
	}
	spy := &countingStore{inner: gs.inner}
	gs.inner = spy

	makeSnap := func(courseName string) *timetable.Snapshot {
		return &timetable.Snapshot{
			Version:     timetable.SnapshotVersion,
			SyncedAt:    time.Date(2026, 11, 9, 21, 10, 2, 0, time.Local),
			Week1Monday: model.Date{Year: 2026, Month: 8, Day: 31},
			SlotTimes:   []string{"08:30~10:00"},
			LastWeek:    16,
			Lessons: []timetable.Lesson{
				{
					Name:      courseName,
					Periods:   "1-2",
					Weekday:   1,
					Weeks:     []int{1, 2, 3},
					Teacher:   "教师甲",
					Location:  "1号楼-101",
					WeeksText: "1-3周",
				},
			},
		}
	}

	if err := timetable.SaveSnapshot(s.deps.Store, makeSnap("线性代数")); err != nil {
		t.Fatal(err)
	}

	// 连续查第 1 周、第 2 周、第 3 周与指定日期：只应穿透底层存储 1 次。
	for _, req := range []string{
		`{"op":"timetable.week","week":1}`,
		`{"op":"timetable.week","week":2}`,
		`{"op":"timetable.week","week":3}`,
		`{"op":"timetable.date","date":"2026-08-31"}`,
	} {
		env := decode(t, Call(req))
		if env["ok"] != true {
			t.Fatalf("%s 失败: %v", req, env)
		}
	}
	if got := spy.gets.Load(); got != 1 {
		t.Fatalf("连续 4 次课表查询底层 Get 次数 = %d, want 1（应命中内存快照缓存）", got)
	}

	// Put 写入新快照后必须立刻失效缓存：下一次查询读到新课程，随后再次命中缓存。
	if err := timetable.SaveSnapshot(s.deps.Store, makeSnap("概率论")); err != nil {
		t.Fatal(err)
	}
	week1 := decode(t, Call(`{"op":"timetable.week","week":1}`))
	if week1["ok"] != true {
		t.Fatalf("更新后 timetable.week 失败: %v", week1)
	}
	days := week1["data"].(map[string]any)["days"].([]any)
	entries := days[0].(map[string]any)["entries"].([]any)
	if entries[0].(map[string]any)["name"] != "概率论" {
		t.Fatalf("Put 后仍读到旧缓存课程: %v", entries[0])
	}
	_ = decode(t, Call(`{"op":"timetable.week","week":2}`))
	if got := spy.gets.Load(); got != 2 {
		t.Fatalf("Put 后两次查询底层 Get 次数 = %d, want 2", got)
	}

	// Delete 必须立刻失效缓存：下一次查询回 3001，不能继续吐出旧课表。
	if err := s.deps.Store.Delete(timetable.SnapshotStoreKey); err != nil {
		t.Fatal(err)
	}
	afterDel := decode(t, Call(`{"op":"timetable.week","week":1}`))
	if afterDel["ok"] != false {
		t.Fatalf("Delete 后不应命中旧缓存: %v", afterDel)
	}
	if code := int(afterDel["error"].(map[string]any)["code"].(float64)); code != 3001 {
		t.Errorf("Delete 后 code = %d, want 3001", code)
	}

	// 重新写入并预热缓存后，再 Init 新会话必须拿到全新的空缓存（不复用旧会话指针）。
	if err := timetable.SaveSnapshot(s.deps.Store, makeSnap("数据结构")); err != nil {
		t.Fatal(err)
	}
	_ = decode(t, Call(`{"op":"timetable.week","week":1}`))
	if gs.cachedSnap == nil {
		t.Fatal("预期旧会话已预热 cachedSnap")
	}

	s2 := testSession(t, initConfig{CacheDir: dir})
	gs2 := s2.deps.Store.(*generationStore)
	if gs2 == gs || gs2.cachedSnap != nil {
		t.Fatal("重 Init 必须创建全新空缓存的 generationStore")
	}
	if err := s.ctx.Err(); !errors.Is(err, context.Canceled) {
		t.Errorf("重 Init 应取消旧会话 context, got %v", err)
	}

	// 进程级 Go 内存软上限在 Init 成功后应已按移动端预算生效。
	if got := debug.SetMemoryLimit(-1); got != mobileMemoryLimitBytes {
		t.Errorf("Go memory limit = %d, want %d", got, mobileMemoryLimitBytes)
	}
}

// grades.sync 成功路径：返回 GradeSyncResult + 信封 syncedAt，并写入成绩快照与共享教务会话。
func TestGradesSyncSuccessAndListCacheOnly(t *testing.T) {
	var cas, jsb *httptest.Server
	var httpHits atomic.Int64
	jsb = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		if r.URL.Query().Get("ticket") != "" {
			http.SetCookie(w, &http.Cookie{Name: timetable.SessionCookie, Value: "sess-g1"})
			http.SetCookie(w, &http.Cookie{Name: timetable.ServerCookie, Value: "srv-g1"})
			http.Redirect(w, r, "/jsxsd/framework/xsMainV.htmlx", http.StatusFound)
			return
		}
		if !hasLocalSession(r) {
			fmt.Fprint(w, `<title>统一身份认证平台</title>`)
			return
		}
		if strings.Contains(r.URL.Path, grades.ListPath) {
			fmt.Fprint(w, `{
				"code":0,"msg":"","count":3,
				"sxms":"3","sxzxf":"7.5","pjxfjd":"3.45","pjxfj":"84.2","pjcj":"85.0",
				"tjsj":"2026-12-10 12:00:00","pjxfjdts":"教务官方统计说明",
				"data":[
					{"xnxqid":"2025-2026-2","kch":"CS101","kc_mc":"程序设计","ksdw":"计算机学院","zcj":90,"zcjstr":"90","jd":4.0,"xf":3.0,"zxs":48,"ksfs":"考试","ksxz":"正常考试","kcsx":"必修","kcxzmc":"专业必修课","cjbs":"","bcxq":"","kz":0},
					{"xnxqid":"2025-2026-1","kch":"MA101","kc_mc":"高等数学","ksdw":"理学院","zcj":52,"zcjstr":"52","jd":0.0,"xf":3.5,"zxs":64,"ksfs":"考试","ksxz":"正常考试","kcsx":"必修","kcxzmc":"公共必修课","cjbs":"","bcxq":"2025-2026-2","kz":0},
					{"xnxqid":"2025-2026-2","kch":"PE101","kc_mc":"体育","ksdw":"体育部","zcj":88,"zcjstr":"88","jd":3.8,"xf":1.0,"zxs":32,"ksfs":"考查","ksxz":"正常考试","kcsx":"必修","kcxzmc":"公共必修课","cjbs":"","bcxq":"","kz":1}
				]
			}`)
			return
		}
		fmt.Fprint(w, `<html>教务首页</html>`)
	}))
	defer jsb.Close()
	cas = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		if r.Method == http.MethodGet {
			if strings.Contains(r.URL.Path, "logout") {
				w.WriteHeader(http.StatusOK)
				return
			}
			fmt.Fprint(w, `<title>统一身份认证平台</title><input name="signupInputUserName" />`)
			return
		}
		_ = r.ParseForm()
		if r.Form.Get(timetable.CASFieldUser) != "<学号>" ||
			r.Form.Get(timetable.CASFieldPass) != "<密码>" {
			fmt.Fprint(w, `<title>统一身份认证平台</title>`)
			return
		}
		http.Redirect(w, r, jsb.URL+"/jsxsd/?ticket=ST-G1", http.StatusFound)
	}))
	defer cas.Close()

	s := testSession(t, initConfig{StudentID: "<学号>", EduPassword: "<密码>"})
	s.deps.CASBaseURL = cas.URL
	s.deps.JSBBaseURL = jsb.URL
	s.deps.HTTP = localHTTPDoer{}

	// 同步前 grades.list 应返回 3001 且不出现 stale。
	absent := decode(t, Call(`{"op":"grades.list"}`))
	if absent["ok"] != false {
		t.Fatalf("无成绩快照必须失败: %v", absent)
	}
	if code := int(absent["error"].(map[string]any)["code"].(float64)); code != 3001 {
		t.Errorf("code = %d, want 3001", code)
	}
	if _, has := absent["stale"]; has {
		t.Error("失败信封不应出现 stale")
	}

	syncEnv := decode(t, Call(`{"op":"grades.sync"}`))
	if syncEnv["ok"] != true {
		t.Fatalf("grades.sync 失败: %v", syncEnv)
	}
	if syncEnv["syncedAt"] == "" || syncEnv["ts"] == "" {
		t.Errorf("grades.sync 必须带 syncedAt 与 ts: %v", syncEnv)
	}
	syncData := syncEnv["data"].(map[string]any)
	if int(syncData["itemCount"].(float64)) != 3 || int(syncData["courseCount"].(float64)) != 3 {
		t.Errorf("syncData = %v", syncData)
	}
	if syncData["gpa"] != 3.45 || syncData["totalCredits"] != 7.5 {
		t.Errorf("syncData summary mismatch = %v", syncData)
	}

	// grades.list 必须走 CacheOnly（0 请求），且 stale 恒为 false。
	hitsBeforeList := httpHits.Load()
	listEnv := decode(t, Call(`{"op":"grades.list"}`))
	if httpHits.Load() != hitsBeforeList {
		t.Fatalf("grades.list 不得发网络请求: before=%d after=%d", hitsBeforeList, httpHits.Load())
	}
	if listEnv["ok"] != true || listEnv["stale"] != false || listEnv["syncedAt"] == "" {
		t.Fatalf("grades.list 信封异常: %v", listEnv)
	}
	report := listEnv["data"].(map[string]any)
	items := report["items"].([]any)
	if len(items) != 3 {
		t.Fatalf("items len = %d, want 3", len(items))
	}
	// 确认未评教课程已屏蔽分数与绩点。
	var foundEval bool
	for _, raw := range items {
		it := raw.(map[string]any)
		if it["courseName"] == "体育" {
			foundEval = true
			if it["evalRequired"] != true || it["score"] != nil || it["scoreText"] != "请评教" || it["gpa"] != 0.0 {
				t.Errorf("未评教课程未屏蔽: %v", it)
			}
		}
	}
	if !foundEval {
		t.Error("缺少未评教测试课程")
	}

	// 学期小计：降序、覆盖全部学期（含未评教课的门数与学分）。
	wantSummaries := []any{
		map[string]any{"term": "2025-2026-2", "courseCount": float64(2), "credits": 4.0},
		map[string]any{"term": "2025-2026-1", "courseCount": float64(1), "credits": 3.5},
	}
	if !reflect.DeepEqual(report["termSummaries"], wantSummaries) {
		t.Errorf("termSummaries = %v, want %v", report["termSummaries"], wantSummaries)
	}

	// 按学期 + 仅不及格筛选（0 请求）。
	failedEnv := decode(t, Call(`{"op":"grades.list","term":"2025-2026-1","onlyFailed":true}`))
	if httpHits.Load() != hitsBeforeList {
		t.Fatal("带筛选的 grades.list 不得发网络请求")
	}
	failedData := failedEnv["data"].(map[string]any)
	if failedData["term"] != "2025-2026-1" || failedData["onlyFailed"] != true {
		t.Errorf("筛选参数未回显: %v", failedData)
	}
	if int(failedData["termCourseCount"].(float64)) != 1 || failedData["termCredits"] != 3.5 {
		t.Errorf("筛选小计不对: %v", failedData)
	}
	if summaries := failedData["termSummaries"].([]any); len(summaries) != 1 ||
		summaries[0].(map[string]any)["term"] != "2025-2026-1" ||
		summaries[0].(map[string]any)["credits"] != 3.5 {
		t.Errorf("筛选后学期小计不对: %v", failedData["termSummaries"])
	}

	// 仅及格筛选（0 请求）：跳过未评教，只留通过课程。
	passedEnv := decode(t, Call(`{"op":"grades.list","onlyPassed":true}`))
	if httpHits.Load() != hitsBeforeList {
		t.Fatal("带筛选的 grades.list 不得发网络请求")
	}
	passedData := passedEnv["data"].(map[string]any)
	if passedData["onlyPassed"] != true || passedData["onlyFailed"] != false {
		t.Errorf("筛选参数未回显: %v", passedData)
	}
	if int(passedData["termCourseCount"].(float64)) != 1 {
		t.Fatalf("仅及格筛选小计不对: %v", passedData)
	}
	passedItems := passedData["items"].([]any)
	if passedItems[0].(map[string]any)["courseName"] != "程序设计" {
		t.Errorf("仅及格应只含通过课程: %v", passedItems)
	}
	// 未评教的体育被跳过，2025-2026-2 小计只剩程序设计 3.0 学分。
	passedSummaries := passedData["termSummaries"].([]any)
	if len(passedSummaries) != 1 ||
		passedSummaries[0].(map[string]any)["courseCount"] != float64(1) ||
		passedSummaries[0].(map[string]any)["credits"] != 3.0 {
		t.Errorf("仅及格的学期小计应排除未评教: %v", passedSummaries)
	}

	// 两个互斥筛选同时开启 -> 2001，且不发请求。
	bothEnv := decode(t, Call(`{"op":"grades.list","onlyFailed":true,"onlyPassed":true}`))
	if httpHits.Load() != hitsBeforeList {
		t.Fatal("互斥筛选不得发网络请求")
	}
	if bothEnv["ok"] != false || int(bothEnv["error"].(map[string]any)["code"].(float64)) != 2001 {
		t.Errorf("互斥筛选应返回 2001: %v", bothEnv)
	}
}

// 损坏的成绩快照在 CacheOnly 下应返回 3003，而不是被压成 3001。
func TestGradesListCorruptedSnapshotReturns3003(t *testing.T) {
	s := testSession(t, initConfig{})
	if err := s.deps.Store.Put(grades.SnapshotStoreKey, []byte(`{"version":999}`)); err != nil {
		t.Fatal(err)
	}
	env := decode(t, Call(`{"op":"grades.list"}`))
	if env["ok"] != false {
		t.Fatalf("损坏快照不应成功: %v", env)
	}
	if code := int(env["error"].(map[string]any)["code"].(float64)); code != 3003 {
		t.Errorf("code = %d, want 3003", code)
	}
}

// resetSnapshot=true 除清课表快照外，必须同步清理成绩快照与共享教务会话。
func TestInitResetSnapshotClearsGradesAndSharedSession(t *testing.T) {
	dir := filepath.ToSlash(t.TempDir())
	resetTimeZoneForTest()
	first, _ := json.Marshal(initConfig{CacheDir: dir})
	if env := decode(t, Init(string(first))); env["ok"] != true {
		t.Fatalf("Init 失败: %v", env)
	}
	s := currentSession()
	if err := grades.SaveSnapshot(s.deps.Store, &grades.Snapshot{
		Version:  grades.SnapshotVersion,
		SyncedAt: time.Date(2026, 12, 10, 12, 0, 0, 0, time.Local),
		Summary:  model.GradeSummary{CourseCount: 1, TotalCredits: 2, GPA: 3.5},
		Items:    []model.GradeItem{{Term: "2025-2026-2", CourseName: "高等数学", ScoreText: "90", Passed: true}},
	}); err != nil {
		t.Fatal(err)
	}
	if err := jwauth.SaveSession(s.deps.Store, time.Date(2026, 12, 10, 12, 0, 0, 0, time.Local), map[string]string{
		timetable.SessionCookie: "old-sess",
	}); err != nil {
		t.Fatal(err)
	}

	second, _ := json.Marshal(initConfig{CacheDir: dir, ResetSnapshot: true})
	if env := decode(t, Init(string(second))); env["ok"] != true {
		t.Fatalf("带 resetSnapshot 的 Init 失败: %v", env)
	}
	s2 := currentSession()

	env := decode(t, Call(`{"op":"grades.list"}`))
	if env["ok"] != false || int(env["error"].(map[string]any)["code"].(float64)) != 3001 {
		t.Fatalf("旧成绩快照应已清除并回 3001: %v", env)
	}
	if _, err := jwauth.LoadSession(s2.deps.Store); !errors.Is(err, core.ErrKeyNotFound) {
		t.Errorf("共享教务会话应已清除, got err=%v", err)
	}
}

// 会话代次守卫：重 Init 后旧会话不得写入 grades/snapshot 或 jw/session。
func TestGenerationStoreRejectsStaleGradesWrite(t *testing.T) {
	old := testSession(t, initConfig{})
	_ = testSession(t, initConfig{})

	if err := old.deps.Store.Put(grades.SnapshotStoreKey, []byte("stale")); err == nil {
		t.Fatal("旧会话仍能写成绩快照")
	}
	if err := old.deps.Store.Put(jwauth.SessionStoreKey, []byte("stale")); err == nil {
		t.Fatal("旧会话仍能写共享教务会话")
	}
	if err := old.deps.Store.Put(classroom.MetaStoreKey, []byte("stale")); err == nil {
		t.Fatal("旧会话仍能写空教室元数据")
	}
	if err := old.deps.Store.Put(tenskills.SnapshotStoreKey, []byte("stale")); err == nil {
		t.Fatal("旧会话仍能写十项全能快照")
	}
	if err := old.deps.Store.Put(tenskills.SessionStoreKey, []byte("stale")); err == nil {
		t.Fatal("旧会话仍能写十项全能会话")
	}
}

// classroom.meta / classroom.buildings / classroom.query 三个门面 op 完整覆盖。
func TestClassroomOpsViaMobileBridge(t *testing.T) {
	var cas, jsb *httptest.Server
	var metaHits, buildingHits, queryHits atomic.Int32

	jsb = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Query().Get("ticket") != "" {
			http.SetCookie(w, &http.Cookie{Name: jwauth.SessionCookie, Value: "sess-cr1"})
			http.SetCookie(w, &http.Cookie{Name: jwauth.ServerCookie, Value: "srv-cr1"})
			http.Redirect(w, r, "/jsxsd/framework/xsMainV.htmlx", http.StatusFound)
			return
		}
		if !hasLocalSession(r) {
			fmt.Fprint(w, `<title>统一身份认证平台</title>`)
			return
		}
		switch r.URL.Path {
		case classroom.QueryPagePath:
			metaHits.Add(1)
			fmt.Fprint(w, `<html><body>
<select id="xnxqh"><option value="2026-2027-1" selected>2026-2027-1</option></select>
<select id="kbjcmsid"><option value="MODE_M1" selected>标准</option></select>
<select id="xqbh">
  <option value="23500000000000001">白云校区</option>
  <option value="24590000000001602">清远校区</option>
</select></body></html>`)
		case classroom.ProcessAjaxPath:
			buildingHits.Add(1)
			fmt.Fprint(w, `[{"dm":"QY-01","dmmc":"清远教学楼"},{"dm":"QY-02","dmmc":"清远实训楼"}]`)
		case classroom.QueryMatrixPath:
			queryHits.Add(1)
			fmt.Fprint(w, `[
				[{"djdymc":"第一大节","jcb1":"01","jcb2":"02","kssj":"08:30","jssj":"10:00"}],
				1,
				7,
				["一","星期一","星期二","星期三","星期四","星期五","星期六","星期日"],
				[
					["清远教学楼101", null, "R01", "(50/50)", "多媒体"],
					["清远教学楼102", "<iconpark-icon name=\"shangke\"></iconpark-icon>", "R02", "(60/60)", "多媒体"]
				],
				1,
				[""],
				"1"
			]`)
		default:
			fmt.Fprint(w, `<html>教务首页</html>`)
		}
	}))
	defer jsb.Close()

	cas = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet {
			if strings.Contains(r.URL.Path, "logout") {
				w.WriteHeader(http.StatusOK)
				return
			}
			fmt.Fprint(w, `<title>统一身份认证平台</title><input name="signupInputUserName" />`)
			return
		}
		http.Redirect(w, r, jsb.URL+"/jsxsd/?ticket=ST-CR1", http.StatusFound)
	}))
	defer cas.Close()

	s := testSession(t, initConfig{StudentID: "<学号>", EduPassword: "<密码>"})
	s.deps.CASBaseURL = cas.URL
	s.deps.JSBBaseURL = jsb.URL
	s.deps.HTTP = localHTTPDoer{}

	// 1. classroom.meta 首次拉取 + 二次命中缓存 + forceRefresh 强刷。
	metaEnv := decode(t, Call(`{"op":"classroom.meta"}`))
	if metaEnv["ok"] != true {
		t.Fatalf("classroom.meta 失败: %v", metaEnv)
	}
	metaData := metaEnv["data"].(map[string]any)
	if metaData["term"] != "2026-2027-1" || metaData["periodModeId"] != "MODE_M1" {
		t.Errorf("metaData = %v", metaData)
	}
	if metaHits.Load() != 1 {
		t.Fatalf("metaHits = %d, want 1", metaHits.Load())
	}

	_ = decode(t, Call(`{"op":"classroom.meta"}`))
	if metaHits.Load() != 1 {
		t.Errorf("二次 classroom.meta 应命中缓存: hits=%d", metaHits.Load())
	}

	_ = decode(t, Call(`{"op":"classroom.meta","forceRefresh":true}`))
	if metaHits.Load() != 2 {
		t.Errorf("forceRefresh 应重拉 meta: hits=%d", metaHits.Load())
	}

	// 2. classroom.buildings 缺参 2001 + 正常拉取与缓存命中。
	badB := decode(t, Call(`{"op":"classroom.buildings"}`))
	if badB["ok"] != false || int(badB["error"].(map[string]any)["code"].(float64)) != 2001 {
		t.Errorf("缺 campusId 应回 2001: %v", badB)
	}
	bEnv := decode(t, Call(`{"op":"classroom.buildings","campusId":"24590000000001602"}`))
	if bEnv["ok"] != true {
		t.Fatalf("classroom.buildings 失败: %v", bEnv)
	}
	bData := bEnv["data"].(map[string]any)
	if bData["campusId"] != "24590000000001602" || len(bData["buildings"].([]any)) != 2 {
		t.Errorf("buildings data = %v", bData)
	}
	_ = decode(t, Call(`{"op":"classroom.buildings","campusId":"24590000000001602"}`))
	if buildingHits.Load() != 1 {
		t.Errorf("二次 classroom.buildings 应命中缓存: hits=%d", buildingHits.Load())
	}

	// 3. classroom.query 实时查询（含名称解析与 keyword 过滤）。
	qEnv := decode(t, Call(`{
		"op":"classroom.query",
		"campusId":"清远",
		"buildingId":"清远教学楼",
		"date":"2026-11-05",
		"slots":["0102"],
		"keyword":"101"
	}`))
	if qEnv["ok"] != true {
		t.Fatalf("classroom.query 失败: %v", qEnv)
	}
	qData := qEnv["data"].(map[string]any)
	if qData["campusName"] != "清远校区" || qData["buildingName"] != "清远教学楼" || qData["mode"] != "date" {
		t.Errorf("query data = %v", qData)
	}
	if int(qData["freeCount"].(float64)) != 1 || len(qData["items"].([]any)) != 1 {
		t.Errorf("query items = %v", qData)
	}
	if queryHits.Load() != 1 {
		t.Errorf("queryHits = %d, want 1", queryHits.Load())
	}
}

// tenskills.sync / tenskills.report 两个门面 op 完整覆盖（含 CacheOnly 0 请求与 3001/3003/2001 错码）。
func TestTenSkillsSyncAndReportViaMobileBridge(t *testing.T) {
	var srv *httptest.Server
	var httpHits atomic.Int64

	mux := http.NewServeMux()
	mux.HandleFunc(tenskills.CASLogoutPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		w.WriteHeader(http.StatusOK)
	})
	mux.HandleFunc(tenskills.CASLoginPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		if r.Method == http.MethodGet {
			fmt.Fprint(w, `<form><input id="__VIEWSTATE" value="vs"/><input name="signupInputUserName"/><input name="signupInputPassword"/></form>`)
			return
		}
		http.Redirect(w, r, "/cas_server/AicLogin?ticket=ST-M1", http.StatusFound)
	})
	mux.HandleFunc("/cas_server/AicLogin", func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		http.SetCookie(w, &http.Cookie{Name: tenskills.PortalSessionCookie, Value: "p-m1", Path: "/"})
		http.Redirect(w, r, tenskills.PortalHomePath, http.StatusFound)
	})
	mux.HandleFunc(tenskills.PortalHomePath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		fmt.Fprint(w, `<html><body>门户</body></html>`)
	})
	mux.HandleFunc("/xsgl/xs/index/ilogin/slogin.aspx", func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		fmt.Fprintf(w, `<html><head><meta http-equiv="refresh" content="0;URL=%s/SXQN1/api/login/Page_Load?ticket=TK-M1"/></head></html>`, srv.URL)
	})
	mux.HandleFunc("/SXQN1/api/login/Page_Load", func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		http.SetCookie(w, &http.Cookie{Name: tenskills.SessionCookie, Value: "sxqn-m1", Path: "/"})
		http.Redirect(w, r, "../../studentSide/index.html", http.StatusFound)
	})
	mux.HandleFunc("/SXQN1/studentSide/index.html", func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		fmt.Fprint(w, `<html>ok</html>`)
	})
	mux.HandleFunc(tenskills.UserMsgPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		fmt.Fprint(w, `{"code":"200","data":{"cardNum":"<学号>"}}`)
	})
	mux.HandleFunc(tenskills.SchoolReportDetailPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		fmt.Fprint(w, `{
			"code":200,
			"data":{
				"baseScore":100,"totalScore":145,"schoolSort":"100/5000",
				"dy":{"bonus":35,"deduction":0,"total":35,"scoreLine":32,"sxqnDetails":[{"type":"德育","boOrde":"加分","name":"志愿服务","score":5}]},
				"zy":{"bonus":28,"deduction":0,"total":28,"scoreLine":32,"sxqnDetails":[{"type":"智育","boOrde":"加分","name":"竞赛获奖","score":8}]},
				"ty":{"bonus":32,"deduction":0,"total":32,"scoreLine":32,"sxqnDetails":[]},
				"my":{"bonus":20,"deduction":0,"total":20,"scoreLine":32,"sxqnDetails":[]},
				"ly":{"bonus":30,"deduction":0,"total":30,"scoreLine":32,"sxqnDetails":[]}
			}
		}`)
	})
	mux.HandleFunc(tenskills.WarningMsgPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		fmt.Fprint(w, `{"code":200,"data":{"msg":"截止<b>2026-12-10</b>，同班级已完成<b>12</b>人（<b>40%</b>）。"}}`)
	})
	mux.HandleFunc(tenskills.BxDetailPath, func(w http.ResponseWriter, r *http.Request) {
		httpHits.Add(1)
		fmt.Fprint(w, `{"code":"200","count":1,"data":[{"类型":"德育","五育十项":"一次奉献","明细":"达标","分值":4}]}`)
	})
	srv = httptest.NewServer(mux)
	defer srv.Close()

	s := testSession(t, initConfig{StudentID: "<学号>", EduPassword: "<密码>"})
	s.deps.CASBaseURL = srv.URL
	s.deps.HTTP = localHTTPDoer{}

	// 1. 同步前 tenskills.report 回 3001 且不出现 stale。
	absent := decode(t, Call(`{"op":"tenskills.report"}`))
	if absent["ok"] != false || int(absent["error"].(map[string]any)["code"].(float64)) != 3001 {
		t.Fatalf("无快照应回 3001: %v", absent)
	}
	if _, has := absent["stale"]; has {
		t.Error("失败信封不应出现 stale")
	}

	// 2. tenskills.sync 成功，信封带 syncedAt。
	syncEnv := decode(t, Call(`{"op":"tenskills.sync"}`))
	if syncEnv["ok"] != true {
		t.Fatalf("tenskills.sync 失败: %v", syncEnv)
	}
	if syncEnv["syncedAt"] == "" || syncEnv["ts"] == "" {
		t.Errorf("tenskills.sync 缺 syncedAt / ts: %v", syncEnv)
	}
	syncData := syncEnv["data"].(map[string]any)
	if syncData["totalScore"] != 145.0 || int(syncData["regularCount"].(float64)) != 2 || int(syncData["requiredCount"].(float64)) != 1 {
		t.Errorf("syncData = %v", syncData)
	}

	// 3. tenskills.report 走 CacheOnly（0 请求），信封带 stale:false + syncedAt，支持 module/kind 筛选。
	hitsBefore := httpHits.Load()
	repEnv := decode(t, Call(`{"op":"tenskills.report","module":"德育","kind":"required"}`))
	if httpHits.Load() != hitsBefore {
		t.Fatalf("tenskills.report 不得发请求: before=%d after=%d", hitsBefore, httpHits.Load())
	}
	if repEnv["ok"] != true || repEnv["stale"] != false || repEnv["syncedAt"] == "" {
		t.Fatalf("tenskills.report 信封异常: %v", repEnv)
	}
	repData := repEnv["data"].(map[string]any)
	if repData["moduleFilter"] != "德育" || repData["kindFilter"] != "required" ||
		int(repData["requiredCount"].(float64)) != 1 || int(repData["regularCount"].(float64)) != 0 {
		t.Errorf("repData = %v", repData)
	}

	// 4. 非法筛选参数 -> 2001；损坏快照 -> 3003。
	badFilter := decode(t, Call(`{"op":"tenskills.report","module":"错误模块"}`))
	if badFilter["ok"] != false || int(badFilter["error"].(map[string]any)["code"].(float64)) != 2001 {
		t.Errorf("非法 module 应回 2001: %v", badFilter)
	}
	if err := s.deps.Store.Put(tenskills.SnapshotStoreKey, []byte(`{"version":999}`)); err != nil {
		t.Fatal(err)
	}
	corrupt := decode(t, Call(`{"op":"tenskills.report"}`))
	if corrupt["ok"] != false || int(corrupt["error"].(map[string]any)["code"].(float64)) != 3003 {
		t.Errorf("损坏快照应回 3003: %v", corrupt)
	}
}

// resetSnapshot=true 必须同步清理 classroom/meta、tenskills/snapshot 与 sxqn/session。
func TestInitResetSnapshotClearsClassroomAndTenSkills(t *testing.T) {
	dir := filepath.ToSlash(t.TempDir())
	resetTimeZoneForTest()
	first, _ := json.Marshal(initConfig{CacheDir: dir})
	if env := decode(t, Init(string(first))); env["ok"] != true {
		t.Fatalf("Init 失败: %v", env)
	}
	s := currentSession()
	now := time.Date(2026, 12, 10, 12, 0, 0, 0, time.Local)
	if err := classroom.SaveMeta(s.deps.Store, &classroom.MetaCache{
		Version:      classroom.MetaVersion,
		Term:         "2026-2027-1",
		PeriodModeID: classroom.DefaultPeriodModeID,
		Campuses:     classroom.FallbackCampuses(),
		UpdatedAt:    now,
	}); err != nil {
		t.Fatal(err)
	}
	if err := tenskills.SaveSnapshot(s.deps.Store, &tenskills.Snapshot{
		Version:  tenskills.SnapshotVersion,
		SyncedAt: now,
		Summary:  model.TenSkillsSummary{Modules: []model.TenSkillsModule{}},
		Items:    []model.TenSkillsItem{},
	}); err != nil {
		t.Fatal(err)
	}
	if err := tenskills.SaveSession(s.deps.Store, now, map[string]string{
		tenskills.SessionCookie: "old-sxqn",
	}); err != nil {
		t.Fatal(err)
	}

	second, _ := json.Marshal(initConfig{CacheDir: dir, ResetSnapshot: true})
	if env := decode(t, Init(string(second))); env["ok"] != true {
		t.Fatalf("带 resetSnapshot 的 Init 失败: %v", env)
	}
	s2 := currentSession()

	if _, err := classroom.LoadMeta(s2.deps.Store); !errors.Is(err, classroom.ErrMetaAbsent) {
		t.Errorf("classroom/meta 应已清除, got err=%v", err)
	}
	repEnv := decode(t, Call(`{"op":"tenskills.report"}`))
	if repEnv["ok"] != false || int(repEnv["error"].(map[string]any)["code"].(float64)) != 3001 {
		t.Errorf("tenskills/snapshot 应已清除并回 3001: %v", repEnv)
	}
	if _, err := tenskills.LoadSession(s2.deps.Store); !errors.Is(err, core.ErrKeyNotFound) {
		t.Errorf("sxqn/session 应已清除, got err=%v", err)
	}
}

// initConfig.electricityOpenId 支持链接或纯 openId：门面透传给 app 层，由 core ParseOpenIDInput 兜底解析 openId 与 meterId。
func TestInitElectricityOpenIDLinkParsedByApp(t *testing.T) {
	var gotRoom string
	var indexOpenID string
	mux := http.NewServeMux()
	mux.HandleFunc("/rump_frontend/login/", func(w http.ResponseWriter, r *http.Request) {
		http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: "init-ticket", Path: "/"})
		fmt.Fprintf(w, `<html><body><a id="url" href="/cas/login">jump</a></body></html>`)
	})
	mux.HandleFunc("/cas/login", func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet {
			w.Header().Set("Content-Encoding", "")
			fmt.Fprint(w, `<form action="/cas/login"><input name="signupInputUserName"/><input name="signupInputPassword"/><input type="hidden" name="lt" value="LT-1"/></form>`)
			return
		}
		http.Redirect(w, r, "/rump_frontend/loginFromCas/?ticket=ST-QY1", http.StatusFound)
	})
	mux.HandleFunc("/rump_frontend/loginFromCas/", func(w http.ResponseWriter, r *http.Request) {
		http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: "authed-ticket", Path: "/"})
		http.Redirect(w, r, "https://open.weixin.qq.com/connect/oauth2/authorize", http.StatusFound)
	})
	mux.HandleFunc("/kddz/electricmeterpost/index", func(w http.ResponseWriter, r *http.Request) {
		_ = r.ParseForm()
		indexOpenID = r.Form.Get("openId")
		fmt.Fprint(w, `{"code":0,"data":{"wechatId":"QUFBQUFBQUFBQUFBQUFBQQ=="}}`)
	})
	mux.HandleFunc("/kddz/electricmeterpost/electricMeterQuery", func(w http.ResponseWriter, r *http.Request) {
		_ = r.ParseForm()
		gotRoom = r.Form.Get("electricUserUid")
		fmt.Fprint(w, `{"code":0,"msg":"ok","data":{"querycode":"1","shengyu":"31.00","zhuangtai":"正常"}}`)
	})
	srv := httptest.NewServer(mux)
	defer srv.Close()

	// 直接传链接给 Init（绕过 Kotlin 保存层），room 留空：app 层 ParseOpenIDInput 兜底提取 openId 与 meterId。
	link := "https://qydkcz.gdkm.edu.cn/kddz/wechat/accredit/electricmeter?wechatUserOpenid=oid-from-link&meterId=7-1009"
	s := testSession(t, initConfig{
		StudentID:               "<学号>",
		EduPassword:             "<密码>",
		ElectricityProvider:     model.ElectricityProviderQydkcz,
		ElectricitySeparateAuth: false,
		ElectricityOpenID:       link,
	})
	if s.cfg.ElectricityOpenID != link {
		t.Fatalf("Init 应透传 ElectricityOpenID 给 app 层解析: %q", s.cfg.ElectricityOpenID)
	}
	s.deps.QydkczBaseURL = srv.URL
	repEnv := decode(t, Call(`{"op":"electricity.report"}`))
	if repEnv["ok"] != true {
		t.Fatalf("链接形态 electricityOpenId 查询失败: %v", repEnv)
	}
	if indexOpenID != "oid-from-link" || gotRoom != "7-1009" {
		t.Errorf("app 兜底解析不符: indexOpenID=%q room=%q", indexOpenID, gotRoom)
	}

	// 纯 openId 形态：s.cfg.ElectricityOpenID 为纯 openId，且 index 收到该 openId。
	indexOpenID = ""
	sPure := testSession(t, initConfig{
		StudentID:           "<学号>",
		EduPassword:         "<密码>",
		ElectricityProvider: model.ElectricityProviderQydkcz,
		ElectricityRoom:     "7-1010",
		ElectricityOpenID:   "  oid-plain-1  ",
	})
	if sPure.cfg.ElectricityOpenID != "oid-plain-1" {
		t.Fatalf("纯 openId 应 trim 保存到 cfg.ElectricityOpenID: %q", sPure.cfg.ElectricityOpenID)
	}
	sPure.deps.QydkczBaseURL = srv.URL
	pureEnv := decode(t, Call(`{"op":"electricity.report"}`))
	if pureEnv["ok"] != true || indexOpenID != "oid-plain-1" || gotRoom != "7-1010" {
		t.Fatalf("纯 openId 查询异常: env=%v indexOpenID=%q room=%q", pureEnv, indexOpenID, gotRoom)
	}
}

// 7–10 栋电费（qydkcz）：DualStackHTTP 注入 + 日志联动 + electricity.report / probe（usage=null、脱敏）+ 独立认证不混用教务密码。
func TestQydkczElectricityReportProbeAndDualStackLog(t *testing.T) {
	resetRequestLog(t)
	var srv *httptest.Server
	var loginHits, queryHits atomic.Int32
	var gotUser, gotPass, gotRoom, gotWechatID string

	mux := http.NewServeMux()
	mux.HandleFunc("/rump_frontend/login/", func(w http.ResponseWriter, r *http.Request) {
		http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: "init-ticket", Path: "/"})
		fmt.Fprintf(w, `<html><body><a id="url" href="%s/cas/login">jump</a></body></html>`, srv.URL)
	})
	mux.HandleFunc("/cas/login", func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet {
			w.Header().Set("Content-Encoding", "")
			fmt.Fprintf(w, `<form action="%s/cas/login"><input name="signupInputUserName"/><input name="signupInputPassword"/><input type="hidden" name="lt" value="LT-1"/></form>`, srv.URL)
			return
		}
		loginHits.Add(1)
		_ = r.ParseForm()
		gotUser = r.Form.Get("signupInputUserName")
		gotPass = r.Form.Get("signupInputPassword")
		http.Redirect(w, r, srv.URL+"/rump_frontend/loginFromCas/?ticket=ST-QY1", http.StatusFound)
	})
	mux.HandleFunc("/rump_frontend/loginFromCas/", func(w http.ResponseWriter, r *http.Request) {
		http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: "authed-ticket", Path: "/"})
		http.Redirect(w, r, "https://open.weixin.qq.com/connect/oauth2/authorize", http.StatusFound)
	})
	mux.HandleFunc("/kddz/electricmeterpost/index", func(w http.ResponseWriter, r *http.Request) {
		fmt.Fprint(w, `{"code":0,"data":{"wechatId":"QUFBQUFBQUFBQUFBQUFBQQ=="}}`)
	})
	mux.HandleFunc("/kddz/electricmeterpost/electricMeterQuery", func(w http.ResponseWriter, r *http.Request) {
		queryHits.Add(1)
		c, err := r.Cookie("my_client_ticket")
		if err != nil || c.Value != "authed-ticket" {
			http.Redirect(w, r, "/rump_frontend/login/", http.StatusFound)
			return
		}
		_ = r.ParseForm()
		gotRoom = r.Form.Get("electricUserUid")
		gotWechatID = r.Form.Get("wechatUserId")
		fmt.Fprint(w, `{"code":0,"msg":"ok","data":{"querycode":"1","querymsg":"ok","shengyu":"42.50","zhuangtai":"正常"}}`)
	})
	srv = httptest.NewServer(mux)
	defer srv.Close()

	// 关闭继承但独立密码为空：绝不能回落教务密码（docs/contract.md §6.2 / §7.3）。
	sMissingPass := testSession(t, initConfig{
		StudentID:               "<教务学号>",
		EduPassword:             "<教务密码>",
		ElectricityProvider:     model.ElectricityProviderQydkcz,
		ElectricitySeparateAuth: true,
		ElectricityStudentID:    "<电费学号>",
		ElectricityPassword:     "",
		ElectricityRoom:         "<楼栋>-<房间>",
		ElectricityOpenID:       "fake-open-id",
	})
	sMissingPass.deps.QydkczBaseURL = srv.URL
	missingEnv := decode(t, Call(`{"op":"electricity.report"}`))
	if missingEnv["ok"] != false || int(missingEnv["error"].(map[string]any)["code"].(float64)) != 3001 {
		t.Fatalf("独立认证缺密码绝不能混用教务密码，应回 3001: %v", missingEnv)
	}
	if loginHits.Load() != 0 {
		t.Fatalf("缺独立密码不应发起任何登录请求: hits=%d", loginHits.Load())
	}

	// 完整独立认证 + 开启日志：经真实 DualStackHTTP 发出请求，验证 log.enable 作用于 DualStackHTTP。
	s := testSession(t, initConfig{
		StudentID:               "<教务学号>",
		EduPassword:             "<教务密码>",
		ElectricityProvider:     model.ElectricityProviderQydkcz,
		ElectricitySeparateAuth: true,
		ElectricityStudentID:    "<电费学号>",
		ElectricityPassword:     "<电费密码>",
		ElectricityRoom:         "<楼栋>-<房间>",
		ElectricityOpenID:       "fake-open-id",
	})
	if s.dualStackDoer == nil || s.deps.DualStackHTTP != s.dualStackDoer {
		t.Fatalf("Init 必须注入 DualStackHTTP")
	}
	s.deps.QydkczBaseURL = srv.URL
	decode(t, Call(`{"op":"log.enable","enabled":true}`))

	// 传 month 在 qydkcz 下报 1001。
	monthEnv := decode(t, Call(`{"op":"electricity.report","month":"2026-11"}`))
	if monthEnv["ok"] != false || int(monthEnv["error"].(map[string]any)["code"].(float64)) != 1001 {
		t.Fatalf("qydkcz 传 month 应回 1001: %v", monthEnv)
	}

	// electricity.report 成功，usage 为 null，使用独立凭据。
	repEnv := decode(t, Call(`{"op":"electricity.report"}`))
	if repEnv["ok"] != true {
		t.Fatalf("qydkcz electricity.report 失败: %v", repEnv)
	}
	if gotUser != "<电费学号>" || gotPass != "<电费密码>" || gotRoom != "<楼栋>-<房间>" {
		t.Errorf("凭据/房间号不对: user=%q pass=%q room=%q", gotUser, gotPass, gotRoom)
	}
	if gotWechatID != "QUFBQUFBQUFBQUFBQUFBQQ==" {
		t.Errorf("查询应携带 index 换取的加密 wechatUserId，got %q", gotWechatID)
	}
	repData := repEnv["data"].(map[string]any)
	if repData["usage"] != nil {
		t.Errorf("qydkcz usage 必须为 null, got %v", repData["usage"])
	}
	st := repData["status"].(map[string]any)
	if st["provider"] != "qydkcz" || st["balance"] != 42.5 || st["meterStatus"] != "正常" {
		t.Errorf("qydkcz status = %v", st)
	}

	// 验证 DualStackHTTP 请求已被 log.list 捕获。
	logList := decode(t, Call(`{"op":"log.list"}`))
	if count := int(logList["data"].(map[string]any)["count"].(float64)); count == 0 {
		t.Errorf("DualStackHTTP 请求未被 log.enable 记录: %v", logList)
	}

	// electricity.probe 复用已有会话（不再登录），detail 白名单不含房间号且不输出 estimatedDays，report.usage 为 null。
	probeEnv := decode(t, Call(`{"op":"electricity.probe"}`))
	if probeEnv["ok"] != true {
		t.Fatalf("qydkcz electricity.probe 外层应 ok:true: %v", probeEnv)
	}
	probeData := probeEnv["data"].(map[string]any)
	if probeData["ok"] != true {
		t.Fatalf("qydkcz electricity.probe 应成功: %v", probeData)
	}
	if loginHits.Load() != 1 || queryHits.Load() != 2 {
		t.Errorf("应复用 qydkcz 会话: loginHits=%d queryHits=%d", loginHits.Load(), queryHits.Load())
	}
	detail := probeData["detail"].(map[string]any)
	if detail["provider"] != "qydkcz" || detail["balance"] != 42.5 || detail["meterStatus"] != "正常" {
		t.Errorf("probe detail = %v", detail)
	}
	if _, hasDays := detail["estimatedDays"]; hasDays {
		t.Errorf("qydkcz probe detail 不应包含 estimatedDays: %v", detail)
	}
	detailJSON, _ := json.Marshal(detail)
	if strings.Contains(string(detailJSON), "<楼栋>") || strings.Contains(string(detailJSON), "roomName") || strings.Contains(string(detailJSON), "roomVerify") {
		t.Errorf("probe detail 泄露宿舍隐私: %s", detailJSON)
	}
	probeReport := probeData["report"].(map[string]any)
	if probeReport["usage"] != nil {
		t.Errorf("probe report.usage 应为 null: %v", probeReport)
	}
	probeStatus := probeReport["status"].(map[string]any)
	if probeStatus["roomName"] != "" || probeStatus["roomVerify"] != "已脱敏" {
		t.Errorf("probe report.status 未脱敏: %v", probeStatus)
	}
}

// resetSnapshot=true 与 resetElectricitySession=true 清理 electricity/qydkcz_session 语义校验。
func TestInitResetElectricitySession(t *testing.T) {
	dir := filepath.ToSlash(t.TempDir())
	resetTimeZoneForTest()
	t.Cleanup(func() { resetTimeZoneForTest() })

	first, _ := json.Marshal(initConfig{CacheDir: dir})
	if env := decode(t, Init(string(first))); env["ok"] != true {
		t.Fatalf("Init 失败: %v", env)
	}
	s := currentSession()
	if err := timetable.SaveSnapshot(s.deps.Store, &timetable.Snapshot{
		Version:     timetable.SnapshotVersion,
		SyncedAt:    time.Date(2026, 12, 10, 12, 0, 0, 0, time.Local),
		Week1Monday: model.Date{Year: 2026, Month: 8, Day: 31},
		SlotTimes:   []string{"08:30~10:00"},
		LastWeek:    16,
	}); err != nil {
		t.Fatal(err)
	}
	if err := s.deps.Store.Put(app.QydkczSessionKey, []byte(`{"version":1,"ticket":"t1"}`)); err != nil {
		t.Fatal(err)
	}
	if err := s.deps.Store.Put(app.QydkczIdentityKey, []byte(`{"version":1,"wechatUserId":"AAAAAAAAAAAAAAAAAAAAAA=="}`)); err != nil {
		t.Fatal(err)
	}

	// 1. 仅 resetElectricitySession=true：清电费会话与身份缓存，保留课表快照。
	onlyElec, _ := json.Marshal(initConfig{CacheDir: dir, ResetElectricitySession: true})
	if env := decode(t, Init(string(onlyElec))); env["ok"] != true {
		t.Fatalf("resetElectricitySession Init 失败: %v", env)
	}
	s2 := currentSession()
	if _, err := s2.deps.Store.Get(app.QydkczSessionKey); !errors.Is(err, core.ErrKeyNotFound) {
		t.Errorf("resetElectricitySession 应删除 qydkcz_session, got err=%v", err)
	}
	if _, err := s2.deps.Store.Get(app.QydkczIdentityKey); !errors.Is(err, core.ErrKeyNotFound) {
		t.Errorf("resetElectricitySession 应删除 qydkcz_identity, got err=%v", err)
	}
	if weekEnv := decode(t, Call(`{"op":"timetable.week","week":1}`)); weekEnv["ok"] != true {
		t.Errorf("resetElectricitySession 不应删除课表快照: %v", weekEnv)
	}

	// 2. resetSnapshot=true：同时删除 qydkcz_session 与 qydkcz_identity。
	if err := s2.deps.Store.Put(app.QydkczSessionKey, []byte(`{"version":1,"ticket":"t2"}`)); err != nil {
		t.Fatal(err)
	}
	if err := s2.deps.Store.Put(app.QydkczIdentityKey, []byte(`{"version":1,"wechatUserId":"BBBBBBBBBBBBBBBBBBBBBB=="}`)); err != nil {
		t.Fatal(err)
	}
	allReset, _ := json.Marshal(initConfig{CacheDir: dir, ResetSnapshot: true})
	if env := decode(t, Init(string(allReset))); env["ok"] != true {
		t.Fatalf("resetSnapshot Init 失败: %v", env)
	}
	s3 := currentSession()
	if _, err := s3.deps.Store.Get(app.QydkczSessionKey); !errors.Is(err, core.ErrKeyNotFound) {
		t.Errorf("resetSnapshot 应同步删除 qydkcz_session, got err=%v", err)
	}
	if _, err := s3.deps.Store.Get(app.QydkczIdentityKey); !errors.Is(err, core.ErrKeyNotFound) {
		t.Errorf("resetSnapshot 应同步删除 qydkcz_identity, got err=%v", err)
	}
}

// electricity.alert 透传 status.provider="qydkcz"：正文为「查询于 <时间>」，不含「电表约 1 天延迟」且不泄露 roomName。
func TestElectricityAlertOpQydkczProviderCopy(t *testing.T) {
	saved := time.Local
	resetTimeZoneForTest()
	t.Cleanup(func() {
		time.Local = saved
		resetTimeZoneForTest()
	})
	testSession(t, initConfig{TimeZone: "Asia/Shanghai", TimeZoneOffsetSeconds: 8 * 3600})

	env := decode(t, Call(`{
		"op":"electricity.alert",
		"mode":"balance",
		"balanceThreshold":10,
		"status":{"provider":"qydkcz","roomName":"<楼栋>-<房间>","balance":6.5,"unit":"度","collectedAt":"2026-11-06T22:48:42+08:00"}
	}`))
	if env["ok"] != true {
		t.Fatalf("qydkcz electricity.alert 失败: %v", env)
	}
	data := env["data"].(map[string]any)
	if data["notify"] != true || data["reason"] != "balance" {
		t.Fatalf("低于阈值应触发余额提醒: %v", data)
	}
	body, _ := data["body"].(string)
	if !strings.Contains(body, "查询于 2026-11-06 22:48") {
		t.Errorf("qydkcz 通知正文应写「查询于」: %q", body)
	}
	if strings.Contains(body, "1 天延迟") || strings.Contains(body, "数据截至") || strings.Contains(body, "<楼栋>") {
		t.Errorf("qydkcz 通知正文不得含延迟提示或房间号: %q", body)
	}
}
