package classroom

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"net/url"
	"reflect"
	"strings"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
)

func fixedClock() *porttest.FakeClock {
	return porttest.NewFakeClock(time.Date(2026, 12, 10, 14, 30, 0, 0, time.Local))
}

// 168-188 字节 JS 跳转桩页夹具：严格不含 signupInputUserName / 统一身份认证 / __VIEWSTATE。
const stubRedirect176 = `<script languge='javascript'>window.location.href='https://aic.gdkm.edu.cn/cas_server/?service=http%3A%2F%2Fjw.gdkm.edu.cn%2Fjsxsd%2Fkbxx%2Fjsjy_query'</script>`

const loginPageHTML = `<html><head><title>统一身份认证平台</title></head><body><input name="signupInputUserName" /></body></html>`

func TestClientSatisfiesJWSessionContract(t *testing.T) {
	type jwSessionCompat interface {
		SetCookies(cookies map[string]string)
		Cookies() map[string]string
		HasSession() bool
		Login(ctx context.Context, user, password string) error
		IsAlive(ctx context.Context) (bool, error)
		CheckAlive(ctx context.Context) (bool, error)
	}
	var _ jwSessionCompat = (*Client)(nil)

	// 验证桩页夹具长度与禁词约束（AGENTS §7）。
	if len(stubRedirect176) < 160 || len(stubRedirect176) > 200 {
		t.Fatalf("桩页长度 = %d，不在 160..200 范围", len(stubRedirect176))
	}
	for _, forbidden := range []string{"signupInputUserName", "统一身份认证", "__VIEWSTATE"} {
		if strings.Contains(stubRedirect176, forbidden) {
			t.Fatalf("桩页夹具不得包含 %q", forbidden)
		}
	}
}

func TestFetchMetaHTMLAndFallbackPeriodMode(t *testing.T) {
	sampleHTML := `<!DOCTYPE html>
<html><body>
<form>
  <select id="xnxqh" name="xnxqh">
    <option value="2025-2026-2">2025-2026-2</option>
    <option value="2026-2027-1" selected="selected">2026-2027-1</option>
  </select>
  <select name="kbjcmsid" id="kbjcmsid">
    <option value="CUSTOM_MODE_001" selected>标准作息</option>
  </select>
  <select id="xqbh" name="xqbh" onchange="getJxl()">
    <option value="">---请选择---</option>
    <option value="23500000000000001">白云校区</option>
    <option value="23500000000000002">天河校区</option>
    <option value="24590000000001602">清远校区</option>
    <option value="24590000000001602">清远校区</option>
  </select>
</form>
</body></html>`

	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != QueryPagePath {
			w.WriteHeader(http.StatusNotFound)
			return
		}
		_, _ = io.WriteString(w, sampleHTML)
	}))
	defer srv.Close()

	c := NewClient(srv.Client(), fixedClock(), srv.URL, srv.URL)
	c.SetCookies(map[string]string{jwauth.SessionCookie: "s1", jwauth.ServerCookie: "srv1"})

	meta, err := c.FetchMeta(context.Background())
	if err != nil {
		t.Fatalf("FetchMeta: %v", err)
	}
	if meta.Version != MetaVersion {
		t.Errorf("version = %d, want %d", meta.Version, MetaVersion)
	}
	if meta.Term != "2026-2027-1" {
		t.Errorf("term = %q, want 2026-2027-1", meta.Term)
	}
	if meta.PeriodModeID != "CUSTOM_MODE_001" {
		t.Errorf("periodModeId = %q, want CUSTOM_MODE_001", meta.PeriodModeID)
	}
	wantCampuses := []model.ClassroomOption{
		{ID: "23500000000000001", Name: "白云校区"},
		{ID: "23500000000000002", Name: "天河校区"},
		{ID: "24590000000001602", Name: "清远校区"},
	}
	if !reflect.DeepEqual(meta.Campuses, wantCampuses) {
		t.Errorf("campuses = %+v, want %+v", meta.Campuses, wantCampuses)
	}

	dto := meta.ToDTO()
	if dto.Term != "2026-2027-1" || dto.PeriodModeID != "CUSTOM_MODE_001" || len(dto.Slots) != 6 || dto.UpdatedAt == "" {
		t.Errorf("ToDTO = %+v", dto)
	}

	// kbjcmsid 缺失时回退 DefaultPeriodModeID，且支持 hidden input 形式的 xnxqh。
	minimalHTML := `<input type="hidden" name="xnxqh" value="2026-2027-2" />
	<select id="xqbh"><option value="24590000000001602">清远校区</option></select>`
	term, modeID, campuses, err := ParseMetaHTML(minimalHTML)
	if err != nil {
		t.Fatalf("ParseMetaHTML minimal: %v", err)
	}
	if term != "2026-2027-2" || modeID != DefaultPeriodModeID || len(campuses) != 1 {
		t.Errorf("minimal got term=%q modeID=%q campuses=%+v", term, modeID, campuses)
	}
}

func TestFetchMetaFake200AndMalformed(t *testing.T) {
	for name, body := range map[string]string{
		"js_stub_176": stubRedirect176,
		"login_html":  loginPageHTML,
	} {
		t.Run(name, func(t *testing.T) {
			srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
				_, _ = io.WriteString(w, body)
			}))
			defer srv.Close()

			c := NewClient(srv.Client(), fixedClock(), srv.URL, srv.URL)
			c.SetCookies(map[string]string{jwauth.SessionCookie: "stale", jwauth.ServerCookie: "stale"})
			_, err := c.FetchMeta(context.Background())
			if model.CodeOf(err) != model.CodeSessionExpired {
				t.Errorf("%s code = %d, want %d (err=%v)", name, model.CodeOf(err), model.CodeSessionExpired, err)
			}
		})
	}

	// 解析不到校区 -> 4002
	if _, _, _, err := ParseMetaHTML(`<select id="xnxqh"><option value="2026-2027-1" selected>2026-2027-1</option></select>`); model.CodeOf(err) != model.CodeMalformedResponse {
		t.Errorf("缺少校区应返回 4002, got %d (%v)", model.CodeOf(err), err)
	}
	// 解析不到学期 -> 4002
	if _, _, _, err := ParseMetaHTML(`<select id="xqbh"><option value="24590000000001602">清远校区</option></select>`); model.CodeOf(err) != model.CodeMalformedResponse {
		t.Errorf("缺少学期应返回 4002, got %d (%v)", model.CodeOf(err), err)
	}
}

func TestFetchBuildingsCascadeSortAndErrors(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != ProcessAjaxPath {
			w.WriteHeader(http.StatusNotFound)
			return
		}
		if r.Header.Get("X-Requested-With") != "XMLHttpRequest" {
			t.Errorf("缺少 X-Requested-With 头")
		}
		if !strings.HasSuffix(r.Header.Get("Referer"), QueryPagePath) {
			t.Errorf("Referer = %q", r.Header.Get("Referer"))
		}
		q := r.URL.Query()
		if q.Get("requestType") != RequestTypeBuilding || q.Get("xqid") != "24590000000001602" {
			t.Errorf("query = %v", q)
		}
		_, _ = io.WriteString(w, `[
			{"dm":"B03","dmmc":"综合楼"},
			{"dm":"B02","dmmc":"实训楼"},
			{"dm":"B01","dmmc":"实训楼"},
			{"dm":"B01","dmmc":"实训楼"},
			{"dm":"","dmmc":"无效项"},
			{"dm":"B04","dmmc":"教学楼A"}
		]`)
	}))
	defer srv.Close()

	c := NewClient(srv.Client(), fixedClock(), srv.URL, srv.URL)
	c.SetCookies(map[string]string{jwauth.SessionCookie: "s1", jwauth.ServerCookie: "srv1"})

	got, err := c.FetchBuildings(context.Background(), "24590000000001602")
	if err != nil {
		t.Fatalf("FetchBuildings: %v", err)
	}
	want := []model.ClassroomOption{
		{ID: "B01", Name: "实训楼"},
		{ID: "B02", Name: "实训楼"},
		{ID: "B04", Name: "教学楼A"},
		{ID: "B03", Name: "综合楼"},
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("buildings = %+v, want %+v", got, want)
	}

	// 空 campusID -> 2001
	if _, err := c.FetchBuildings(context.Background(), "  "); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Errorf("空 campusID code = %d, want 2001", model.CodeOf(err))
	}

	// 假 200 -> 3002
	if _, err := ParseBuildingsJSON([]byte(stubRedirect176)); model.CodeOf(err) != model.CodeSessionExpired {
		t.Errorf("桩页 code = %d, want 3002", model.CodeOf(err))
	}
	if _, err := ParseBuildingsJSON([]byte(loginPageHTML)); model.CodeOf(err) != model.CodeSessionExpired {
		t.Errorf("登录页 code = %d, want 3002", model.CodeOf(err))
	}

	// 非法格式 -> 4002
	for _, bad := range []string{`{"error":"oops"}`, `not json`, ``} {
		if _, err := ParseBuildingsJSON([]byte(bad)); model.CodeOf(err) != model.CodeMalformedResponse {
			t.Errorf("bad %q code = %d, want 4002", bad, model.CodeOf(err))
		}
	}
}

func TestQueryEmptyWeekModeMultiSlotFastjsonRefKeywordAndSort(t *testing.T) {
	// 8 元数组夹具：2 个大节 (0102, 0304)，含 Fastjson $ref、null/"" 空闲、
	// <iconpark-icon ...> 占用、同名教室按 ID 稳定排序、keyword 过滤。
	matrixJSON := `[
		[
			{"djdymc":"第一大节","jcb1":"01","jcb2":"02","kssj":"08:30","jssj":"10:00","strPK":{"jx0415zbid":"String"}},
			{"djdymc":"第二大节","jcb1":"03","jcb2":"04","kssj":"10:20","jssj":"11:50","strPK":{"$ref":"$[0][0].strPK"}}
		],
		1,
		7,
		["一","星期一","星期二","星期三","星期四","星期五","星期六","星期日"],
		[
			["教学楼B202", null, "<iconpark-icon name=\"shangke\"></iconpark-icon>", "JS002", "(60/60)", "多媒体"],
			["教学楼A301", "", null, "JS010", "(50/50)", "多媒体"],
			["教学楼A101", null, "", "JS009", "(40/40)", "实验室"],
			["教学楼A101", "", "", "JS003", "(45/45)", "多媒体"],
			["教学楼C105", "<iconpark-icon name=\"jieyong\"></iconpark-icon>", "", "JS005", "(30/30)", "机房"],
			["教学楼D401", null, {"$ref":"$[4][0][2]"}, "JS006", "(80/80)", "阶梯教室"]
		],
		1,
		["", ""],
		"1"
	]`

	var capturedForm url.Values
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodPost || r.URL.Path != QueryMatrixPath {
			w.WriteHeader(http.StatusNotFound)
			return
		}
		if r.Header.Get("X-Requested-With") != "XMLHttpRequest" {
			t.Errorf("缺少 X-Requested-With 头")
		}
		if !strings.HasSuffix(r.Header.Get("Referer"), QueryPagePath) {
			t.Errorf("Referer = %q", r.Header.Get("Referer"))
		}
		body, _ := io.ReadAll(r.Body)
		capturedForm, _ = url.ParseQuery(string(body))
		_, _ = io.WriteString(w, matrixJSON)
	}))
	defer srv.Close()

	c := NewClient(srv.Client(), fixedClock(), srv.URL, srv.URL)
	c.SetCookies(map[string]string{jwauth.SessionCookie: "s1", jwauth.ServerCookie: "srv1"})

	// 故意乱序 + 重复传入 slots，验证规范化为 0102,0304。
	report, err := c.QueryEmpty(context.Background(), QueryParams{
		Term:         "2026-2027-1",
		CampusID:     "24590000000001602",
		CampusName:   "清远校区",
		BuildingID:   "B04",
		BuildingName: "教学楼A",
		Week:         15,
		Weekday:      1,
		Slots:        []string{"0304", "0102,0304"},
	})
	if err != nil {
		t.Fatalf("QueryEmpty: %v", err)
	}

	// 校验 POST 表单字段
	if capturedForm.Get("jyms") != "0" ||
		capturedForm.Get("xnxqh") != "2026-2027-1" ||
		capturedForm.Get("kbjcmsid") != DefaultPeriodModeID ||
		capturedForm.Get("xqbh") != "24590000000001602" ||
		capturedForm.Get("jxlbh") != "B04" ||
		capturedForm.Get("selectZc") != "15" ||
		capturedForm.Get("selectXq") != "1" ||
		capturedForm.Get("selectJc") != "0102,0304" ||
		capturedForm.Get("startdate") != "" ||
		capturedForm.Get("enddate") != "" ||
		capturedForm.Get("bjfh") != DefaultCompareEqual ||
		capturedForm.Get("typewhere") != TypeWhereJSZQ ||
		capturedForm.Get("qsxq") != DefaultStartWeekday {
		t.Errorf("POST 表单字段不符预期: %v", capturedForm)
	}

	if report.Mode != ModeWeek || report.Week != 15 || report.Weekday != 1 || report.Date != "" {
		t.Errorf("模式字段不符: %+v", report)
	}
	if report.TotalCount != 6 || report.FreeCount != 3 {
		t.Errorf("TotalCount=%d FreeCount=%d, want 6 and 3", report.TotalCount, report.FreeCount)
	}
	if len(report.Slots) != 2 || report.Slots[0].Code != "0102" || report.Slots[1].Code != "0304" ||
		report.Slots[0].StartTime != "08:30" || report.Slots[1].EndTime != "11:50" {
		t.Errorf("slots = %+v", report.Slots)
	}
	wantItems := []model.ClassroomItem{
		{ID: "JS003", Name: "教学楼A101", Seats: "(45/45)", RoomType: "多媒体"},
		{ID: "JS009", Name: "教学楼A101", Seats: "(40/40)", RoomType: "实验室"},
		{ID: "JS010", Name: "教学楼A301", Seats: "(50/50)", RoomType: "多媒体"},
	}
	if !reflect.DeepEqual(report.Items, wantItems) {
		t.Errorf("items = %+v, want %+v", report.Items, wantItems)
	}
	if report.CheckedAt == "" {
		t.Errorf("CheckedAt 不应为空")
	}

	// Keyword 大小写不敏感过滤：FreeCount 仍为过滤前总数 3，Items 只含匹配项。
	kwReport, err := c.QueryEmpty(context.Background(), QueryParams{
		Term:    "2026-2027-1",
		Week:    15,
		Weekday: 1,
		Slots:   []string{"0102", "0304"},
		Keyword: "a301",
	})
	if err != nil {
		t.Fatalf("QueryEmpty keyword: %v", err)
	}
	if kwReport.TotalCount != 6 || kwReport.FreeCount != 3 || len(kwReport.Items) != 1 || kwReport.Items[0].ID != "JS010" {
		t.Errorf("keyword 过滤不符预期: total=%d free=%d items=%+v", kwReport.TotalCount, kwReport.FreeCount, kwReport.Items)
	}

	// Keyword 也支持按教室类型过滤（docs/contract.md §2）。
	typeReport, err := c.QueryEmpty(context.Background(), QueryParams{
		Term:    "2026-2027-1",
		Week:    15,
		Weekday: 1,
		Slots:   []string{"0102", "0304"},
		Keyword: "实验室",
	})
	if err != nil {
		t.Fatalf("QueryEmpty roomType keyword: %v", err)
	}
	if typeReport.FreeCount != 3 || len(typeReport.Items) != 1 || typeReport.Items[0].ID != "JS009" {
		t.Errorf("按类型过滤不符预期: free=%d items=%+v", typeReport.FreeCount, typeReport.Items)
	}
}

func TestQueryEmptyDateModeAndFake200AndMalformed(t *testing.T) {
	var capturedForm url.Values
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		capturedForm, _ = url.ParseQuery(string(body))
		_, _ = io.WriteString(w, `[
			[{"djdymc":"第三大节","jcb1":"05","jcb2":"06","kssj":"14:00","jssj":"15:20"}],
			4,4,["四"],
			[["实训楼201", null, "JS201", "(40/40)", "机房"]],
			1,[""],"1"
		]`)
	}))
	defer srv.Close()

	c := NewClient(srv.Client(), fixedClock(), srv.URL, srv.URL)
	c.SetCookies(map[string]string{jwauth.SessionCookie: "s1", jwauth.ServerCookie: "srv1"})

	report, err := c.QueryEmpty(context.Background(), QueryParams{
		Term:  "2026-2027-1",
		Date:  "2026-12-10",
		Slots: []string{"0506"},
	})
	if err != nil {
		t.Fatalf("QueryEmpty date mode: %v", err)
	}
	if capturedForm.Get("jyms") != "1" ||
		capturedForm.Get("startdate") != "2026-12-10" ||
		capturedForm.Get("enddate") != "2026-12-10" ||
		capturedForm.Get("selectZc") != "" ||
		capturedForm.Get("selectXq") != "" ||
		capturedForm.Get("selectJc") != "0506" {
		t.Errorf("按日期 POST 表单不符预期: %v", capturedForm)
	}
	if report.Mode != ModeDate || report.Date != "2026-12-10" || report.Week != 0 || report.Weekday != 0 || len(report.Items) != 1 {
		t.Errorf("按日期报告不符预期: %+v", report)
	}

	// 假 200 均报 3002
	if _, err := ParseQueryMatrix([]byte(stubRedirect176), []string{"0506"}, ""); model.CodeOf(err) != model.CodeSessionExpired {
		t.Errorf("矩阵桩页 code = %d, want 3002", model.CodeOf(err))
	}
	if _, err := ParseQueryMatrix([]byte(loginPageHTML), []string{"0506"}, ""); model.CodeOf(err) != model.CodeSessionExpired {
		t.Errorf("矩阵登录页 code = %d, want 3002", model.CodeOf(err))
	}

	// 格式错误均报 4002
	malformedCases := map[string]string{
		"non_json":     `not json`,
		"json_object":  `{"code":500}`,
		"short_tuple":  `[[],1,7,[],[],1,[]]`,
		"short_row":    `[[{"jcb1":"01","jcb2":"02"}],1,7,[],[["仅两列",null]],1,[""],"1"]`,
		"bad_rows_typ": `[[],1,7,[],"not-array",1,[""],"1"]`,
	}
	for name, payload := range malformedCases {
		if _, err := ParseQueryMatrix([]byte(payload), []string{"0102"}, ""); model.CodeOf(err) != model.CodeMalformedResponse {
			t.Errorf("%s code = %d, want 4002 (err=%v)", name, model.CodeOf(err), err)
		}
	}
}

func TestQueryEmptyInvalidArgumentsReturn2001(t *testing.T) {
	c := NewClient(http.DefaultClient, fixedClock(), "http://127.0.0.1:1", "http://127.0.0.1:1")

	cases := map[string]QueryParams{
		"missing_term": {
			Week: 1, Weekday: 1, Slots: []string{"0102"},
		},
		"empty_slots": {
			Term: "2026-2027-1", Week: 1, Weekday: 1, Slots: nil,
		},
		"invalid_slot_code": {
			Term: "2026-2027-1", Week: 1, Weekday: 1, Slots: []string{"0102", "9999"},
		},
		"neither_week_nor_date": {
			Term: "2026-2027-1", Slots: []string{"0102"},
		},
		"both_week_and_date": {
			Term: "2026-2027-1", Week: 1, Weekday: 1, Date: "2026-12-10", Slots: []string{"0102"},
		},
		"week_only_missing_weekday": {
			Term: "2026-2027-1", Week: 1, Slots: []string{"0102"},
		},
		"weekday_only_missing_week": {
			Term: "2026-2027-1", Weekday: 1, Slots: []string{"0102"},
		},
		"week_out_of_range": {
			Term: "2026-2027-1", Week: 31, Weekday: 1, Slots: []string{"0102"},
		},
		"weekday_out_of_range": {
			Term: "2026-2027-1", Week: 1, Weekday: 8, Slots: []string{"0102"},
		},
		"bad_date_format": {
			Term: "2026-2027-1", Date: "2026/12/10", Slots: []string{"0102"},
		},
		"invalid_calendar_date": {
			Term: "2026-2027-1", Date: "2026-02-30", Slots: []string{"0102"},
		},
	}

	for name, req := range cases {
		t.Run(name, func(t *testing.T) {
			if _, err := c.QueryEmpty(context.Background(), req); model.CodeOf(err) != model.CodeInvalidArgument {
				t.Errorf("%s code = %d, want 2001 (err=%v)", name, model.CodeOf(err), err)
			}
		})
	}
}

func TestSlotHelpersAndResolveSlotByTime(t *testing.T) {
	// DefaultSlots 返回副本且不共享底层切片
	slots := DefaultSlots()
	if len(slots) != 6 || slots[0].ID != "0102" || slots[5].ID != "1112" {
		t.Fatalf("DefaultSlots = %+v", slots)
	}
	slots[0].Name = "mutated"
	if DefaultSlots()[0].Name != "第一大节" {
		t.Errorf("DefaultSlots 返回切片被外部修改污染")
	}

	campuses := FallbackCampuses()
	if len(campuses) != 3 {
		t.Fatalf("FallbackCampuses = %+v", campuses)
	}
	campuses[0].Name = "mutated"
	if FallbackCampuses()[0].Name != "白云校区" {
		t.Errorf("FallbackCampuses 返回切片被外部修改污染")
	}

	// NormalizeSlots 去重、拆分逗号、标准排序
	norm, err := NormalizeSlots([]string{"1112", "0304,0102", "0304，0910"})
	if err != nil {
		t.Fatalf("NormalizeSlots: %v", err)
	}
	if !reflect.DeepEqual(norm, []string{"0102", "0304", "0910", "1112"}) {
		t.Errorf("NormalizeSlots = %v", norm)
	}
	if _, err := NormalizeSlots([]string{"", "  "}); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Errorf("空切片应报 2001, got %v", err)
	}
	if _, err := NormalizeSlots([]string{"0102", "24"}); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Errorf("非 6 大节编码应报 2001, got %v", err)
	}

	// ResolveSlotByTime 覆盖全部作息边界
	at := func(h, m int) time.Time {
		return time.Date(2026, 12, 10, h, m, 0, 0, time.Local)
	}
	timeCases := []struct {
		tm   time.Time
		want string
	}{
		{time.Time{}, Slot0102},
		{at(7, 30), Slot0102},
		{at(8, 30), Slot0102},
		{at(9, 59), Slot0102},
		{at(10, 0), Slot0304},
		{at(11, 49), Slot0304},
		{at(11, 50), Slot0506},
		{at(14, 30), Slot0506},
		{at(15, 20), Slot0708},
		{at(16, 49), Slot0708},
		{at(16, 50), Slot0910},
		{at(19, 49), Slot0910},
		{at(19, 50), Slot1112},
		{at(21, 19), Slot1112},
		{at(21, 20), Slot0102},
		{at(23, 0), Slot0102},
	}
	for _, tc := range timeCases {
		if got := ResolveSlotByTime(tc.tm); got != tc.want {
			t.Errorf("ResolveSlotByTime(%s) = %q, want %q", tc.tm.Format("15:04"), got, tc.want)
		}
	}
}

func TestMetaCacheLoadSaveVersionMismatchAndClear(t *testing.T) {
	// nil store -> 2001
	if _, err := LoadMeta(nil); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Errorf("LoadMeta(nil) code = %d, want 2001", model.CodeOf(err))
	}
	if err := SaveMeta(nil, &MetaCache{}); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Errorf("SaveMeta(nil) code = %d, want 2001", model.CodeOf(err))
	}
	if err := ClearMeta(nil); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Errorf("ClearMeta(nil) code = %d, want 2001", model.CodeOf(err))
	}

	store := porttest.NewMemStore()

	// 缺失 -> ErrMetaAbsent + 3003
	if _, err := LoadMeta(store); !errors.Is(err, ErrMetaAbsent) || model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Errorf("空存储应返回 ErrMetaAbsent+3003, got %v", err)
	}

	// 版本不匹配 -> 丢弃并报非 ErrMetaAbsent 的 3003
	if err := SaveMeta(store, &MetaCache{
		Version:  MetaVersion + 1,
		Term:     "2026-2027-1",
		Campuses: FallbackCampuses(),
	}); err != nil {
		t.Fatalf("SaveMeta wrong version: %v", err)
	}
	if _, err := LoadMeta(store); errors.Is(err, ErrMetaAbsent) || model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Errorf("版本不匹配应返回非 ErrMetaAbsent 的 3003, got %v", err)
	}

	// 损坏 JSON -> 3003
	if err := store.Put(MetaStoreKey, []byte("{bad json")); err != nil {
		t.Fatal(err)
	}
	if _, err := LoadMeta(store); model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Errorf("损坏缓存应返回 3003, got %v", err)
	}

	// 不完整数据 -> 3003
	if err := SaveMeta(store, &MetaCache{Version: MetaVersion, Term: "2026-2027-1", Campuses: nil}); err != nil {
		t.Fatal(err)
	}
	if _, err := LoadMeta(store); model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Errorf("缺校区缓存应返回 3003, got %v", err)
	}

	// 正常 Round-trip（不含 Cookie 与占座结果）+ ClearMeta
	want := &MetaCache{
		Version:      MetaVersion,
		Term:         "2026-2027-1",
		PeriodModeID: DefaultPeriodModeID,
		Campuses:     FallbackCampuses(),
		BuildingsByCampus: map[string][]model.ClassroomOption{
			"24590000000001602": {{ID: "B01", Name: "教学楼A"}},
		},
		UpdatedAt: fixedClock().Now(),
	}
	if err := SaveMeta(store, want); err != nil {
		t.Fatalf("SaveMeta: %v", err)
	}

	raw, err := store.Get(MetaStoreKey)
	if err != nil {
		t.Fatalf("Get raw: %v", err)
	}
	for _, forbidden := range []string{"bzb_jsxsd", "SERVERID_jsxsd", "cookies"} {
		if strings.Contains(string(raw), forbidden) {
			t.Errorf("元数据缓存不应含 %q: %s", forbidden, string(raw))
		}
	}

	got, err := LoadMeta(store)
	if err != nil {
		t.Fatalf("LoadMeta: %v", err)
	}
	if got.Term != want.Term || got.PeriodModeID != want.PeriodModeID ||
		!reflect.DeepEqual(got.Campuses, want.Campuses) ||
		!reflect.DeepEqual(got.BuildingsByCampus, want.BuildingsByCampus) {
		t.Errorf("LoadMeta mismatch:\ngot  %+v\nwant %+v", got, want)
	}

	// JSON 序列化校验精确字段名
	dtoRaw, err := json.Marshal(got.ToDTO())
	if err != nil {
		t.Fatal(err)
	}
	var m map[string]any
	if err := json.Unmarshal(dtoRaw, &m); err != nil {
		t.Fatal(err)
	}
	for _, key := range []string{"term", "periodModeId", "campuses", "slots", "updatedAt"} {
		if _, ok := m[key]; !ok {
			t.Errorf("ClassroomMeta JSON 缺少字段 %q: %s", key, string(dtoRaw))
		}
	}

	if err := ClearMeta(store); err != nil {
		t.Fatalf("ClearMeta: %v", err)
	}
	if _, err := LoadMeta(store); !errors.Is(err, ErrMetaAbsent) {
		t.Errorf("ClearMeta 后应返回 ErrMetaAbsent, got %v", err)
	}
}
