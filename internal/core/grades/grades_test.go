package grades

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"reflect"
	"strings"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
)

func fixedClock() *porttest.FakeClock {
	return porttest.NewFakeClock(time.Date(2026, 12, 10, 14, 0, 0, 0, time.Local))
}

func TestSyncMultiPageAndHeadersAndNoInternalIDs(t *testing.T) {
	var seenPages []string
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != ListPath {
			w.WriteHeader(http.StatusNotFound)
			return
		}
		if r.Header.Get("X-Requested-With") != "XMLHttpRequest" {
			t.Errorf("缺少 X-Requested-With 头: %q", r.Header.Get("X-Requested-With"))
		}
		if !strings.HasSuffix(r.Header.Get("Referer"), RefererPath) {
			t.Errorf("Referer 不符预期: %q", r.Header.Get("Referer"))
		}
		q := r.URL.Query()
		if q.Get("kksj") != "" || q.Get("xsfs") != "all" || q.Get("sfxsbcxq") != "1" {
			t.Errorf("查询参数不符预期: %v", q)
		}
		pageNum := q.Get("pageNum")
		seenPages = append(seenPages, pageNum)
		switch pageNum {
		case "1":
			fmt.Fprint(w, `{
				"code":0,"msg":"","count":3,
				"sxms":"3","sxzxf":"7.5","pjxfjd":"3.4","pjxfj":"84.5","pjcj":"85.0",
				"tjsj":"2026-12-10 12:00:00","pjxfjdts":"官方说明",
				"data":[
					{"xs0101id":"SECRET_STU","cj0708id":"SECRET_CJ1","jx0404id":"SECRET_JX1",
					 "xnxqid":"2025-2026-1","kch":"B001","kc_mc":"课程一","ksdw":"学院A",
					 "zcj":85,"zcjstr":"85","jd":3.5,"xf":2.5,"zxs":40,
					 "ksfs":"考试","ksxz":"正常考试","kcsx":"必修","kcxzmc":"公共必修课","kz":0},
					{"xs0101id":"SECRET_STU","cj0708id":"SECRET_CJ2","jx0404id":"SECRET_JX2",
					 "xnxqid":"2025-2026-1","kch":"A001","kc_mc":"课程二","ksdw":"学院B",
					 "zcj":92,"zcjstr":"92","jd":4.2,"xf":3.0,"zxs":48,
					 "ksfs":"考试","ksxz":"正常考试","kcsx":"必修","kcxzmc":"专业必修课","kz":1}
				]
			}`)
		case "2":
			fmt.Fprint(w, `{
				"code":0,"msg":"","count":3,
				"data":[
					{"xs0101id":"SECRET_STU","cj0708id":"SECRET_CJ3","jx0404id":"SECRET_JX3",
					 "xnxqid":"2024-2025-2","kch":"C001","kc_mc":"课程三",
					 "zcj":1,"zcjstr":"未认定","jd":0,"xf":2.0,"zxs":32,
					 "ksfs":"考查","ksxz":"正常考试","kcsx":"选修","kcxzmc":"公共选修课","kz":0}
				]
			}`)
		default:
			t.Fatalf("意外页码: %s", pageNum)
		}
	}))
	defer srv.Close()

	c := NewClient(srv.Client(), fixedClock(), srv.URL, srv.URL)
	c.SetCookies(map[string]string{jwauth.SessionCookie: "s1", jwauth.ServerCookie: "srv1"})

	snap, err := c.Sync(context.Background())
	if err != nil {
		t.Fatalf("Sync: %v", err)
	}
	if len(seenPages) != 2 || seenPages[0] != "1" || seenPages[1] != "2" {
		t.Errorf("分页请求顺序不符: %v", seenPages)
	}
	if len(snap.Items) != 3 {
		t.Fatalf("items = %d, want 3", len(snap.Items))
	}
	if snap.Summary.CourseCount != 3 || snap.Summary.GPA != 3.4 || snap.Summary.TotalCredits != 7.5 ||
		snap.Summary.WeightedAvg != 84.5 || snap.Summary.AvgScore != 85.0 || snap.Summary.GPANote != "官方说明" {
		t.Errorf("summary = %+v", snap.Summary)
	}

	// 验证 kz=1 未评教屏蔽
	evalItem := snap.Items[1]
	if !evalItem.EvalRequired || evalItem.Score != nil || evalItem.ScoreText != "请评教" || evalItem.GPA != 0 || evalItem.Passed {
		t.Errorf("未评教屏蔽失败: %+v", evalItem)
	}

	// 验证未认定：score=nil 且 passed=false
	uncert := snap.Items[2]
	if uncert.Passed || uncert.Score != nil || uncert.ScoreText != "未认定" {
		t.Errorf("未认定判定失败: %+v", uncert)
	}

	// 严禁任何内部 ID 出现在快照 JSON 中
	rawSnap, err := json.Marshal(snap)
	if err != nil {
		t.Fatal(err)
	}
	for _, secret := range []string{"SECRET_STU", "SECRET_CJ1", "SECRET_JX1", "xs0101id", "cj0708id", "jx0404id", "s1", "srv1"} {
		if strings.Contains(string(rawSnap), secret) {
			t.Errorf("快照 JSON 泄露敏感字段 %q: %s", secret, string(rawSnap))
		}
	}
}

func TestSyncFake200StubAndLoginPageReturn3002(t *testing.T) {
	stub188 := `<script languge='javascript'>window.location.href='https://aic.gdkm.edu.cn/cas_server/?service=http%3A%2F%2Fjw.gdkm.edu.cn%2Fjsxsd%2Fkscj%2Fcjcx_list'</script>`
	for name, body := range map[string]string{
		"js_stub":    stub188,
		"login_html": `<title>统一身份认证平台</title><input name="signupInputUserName" />`,
	} {
		t.Run(name, func(t *testing.T) {
			srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
				_, _ = io.WriteString(w, body)
			}))
			defer srv.Close()

			c := NewClient(srv.Client(), fixedClock(), srv.URL, srv.URL)
			c.SetCookies(map[string]string{jwauth.SessionCookie: "stale", jwauth.ServerCookie: "stale"})
			_, err := c.Sync(context.Background())
			if model.CodeOf(err) != model.CodeSessionExpired {
				t.Errorf("%s code = %d, want %d", name, model.CodeOf(err), model.CodeSessionExpired)
			}
		})
	}
}

func TestParsePageSanitizesUpstreamMsgAndRejectsMalformed(t *testing.T) {
	sensitiveMsg := "学生<姓名>(<学号>)存在异常"
	_, err := ParsePage([]byte(fmt.Sprintf(`{"code":1,"msg":%q,"data":[]}`, sensitiveMsg)))
	if model.CodeOf(err) != model.CodeBusinessFailed {
		t.Fatalf("code = %d, want %d", model.CodeOf(err), model.CodeBusinessFailed)
	}
	if strings.Contains(err.Error(), "<学号>") || strings.Contains(err.Error(), "<姓名>") || strings.Contains(err.Error(), sensitiveMsg) {
		t.Errorf("错误信息泄露了上游原始 msg: %q", err.Error())
	}

	// 缺 data 字段 -> 4002
	if _, err := ParsePage([]byte(`{"code":0,"count":0}`)); model.CodeOf(err) != model.CodeMalformedResponse {
		t.Errorf("缺 data code = %d, want %d", model.CodeOf(err), model.CodeMalformedResponse)
	}

	// 非法 JSON -> 4002
	if _, err := ParsePage([]byte(`not json`)); model.CodeOf(err) != model.CodeMalformedResponse {
		t.Errorf("非法 JSON code = %d, want %d", model.CodeOf(err), model.CodeMalformedResponse)
	}
}

func TestPassedEvaluationForLevelsAndPercentAndUncertified(t *testing.T) {
	raw := []byte(`{
		"code":0,"count":10,
		"data":[
			{"xnxqid":"2025-2026-1","kch":"K01","kc_mc":"百分制及格","zcj":60,"zcjstr":"60","xf":2,"jd":1.0,"kz":0},
			{"xnxqid":"2025-2026-1","kch":"K02","kc_mc":"百分制不及格","zcj":59.5,"zcjstr":"59.5","xf":2,"jd":0,"kz":0},
			{"xnxqid":"2025-2026-1","kch":"K03","kc_mc":"等级优秀","zcjstr":"优秀","xf":2,"jd":4.5,"kz":0},
			{"xnxqid":"2025-2026-1","kch":"K04","kc_mc":"等级良好","zcjstr":"良好","xf":2,"jd":3.5,"kz":0},
			{"xnxqid":"2025-2026-1","kch":"K05","kc_mc":"等级中等","zcjstr":"中等","xf":2,"jd":2.5,"kz":0},
			{"xnxqid":"2025-2026-1","kch":"K06","kc_mc":"等级及格","zcjstr":"及格","xf":2,"jd":1.5,"kz":0},
			{"xnxqid":"2025-2026-1","kch":"K07","kc_mc":"等级合格","zcjstr":"合格","xf":2,"jd":1.5,"kz":0},
			{"xnxqid":"2025-2026-1","kch":"K08","kc_mc":"等级不及格","zcjstr":"不及格","xf":2,"jd":0,"kz":0},
			{"xnxqid":"2025-2026-1","kch":"K09","kc_mc":"等级不合格","zcjstr":"不合格","xf":2,"jd":0,"kz":0},
			{"xnxqid":"2025-2026-1","kch":"K10","kc_mc":"未认定课","zcj":1,"zcjstr":"未认定","xf":2,"jd":0,"kz":0}
		]
	}`)
	page, err := ParsePage(raw)
	if err != nil {
		t.Fatalf("ParsePage: %v", err)
	}
	wantPassed := []bool{true, false, true, true, true, true, true, false, false, false}
	for i, want := range wantPassed {
		if page.Items[i].Passed != want {
			t.Errorf("%s passed = %v, want %v", page.Items[i].CourseName, page.Items[i].Passed, want)
		}
	}
	if page.Items[2].Score != nil {
		t.Errorf("无数值的等级制 score 应为 nil, got %v", *page.Items[2].Score)
	}
	if page.Items[9].Score != nil {
		t.Errorf("未认定 score 应为 nil, got %v", *page.Items[9].Score)
	}
}

func TestQueryFilterAndStableSort(t *testing.T) {
	snap := &Snapshot{
		Version:  SnapshotVersion,
		SyncedAt: fixedClock().Now(),
		Summary: model.GradeSummary{
			CourseCount:  5,
			TotalCredits: 12,
			GPA:          3.2,
		},
		Items: []model.GradeItem{
			{Term: "2024-2025-2", CourseCode: "C02", CourseName: "甲", ExamNature: "正常考试", Credit: 2.0, Passed: true},
			{Term: "2025-2026-1", CourseCode: "C01", CourseName: "乙", ExamNature: "重修", Credit: 3.0, Passed: true},
			{Term: "2025-2026-1", CourseCode: "C01", CourseName: "乙", ExamNature: "正常考试", Credit: 3.0, Passed: false},
			{Term: "2025-2026-1", CourseCode: "C03", CourseName: "未评教课", ExamNature: "正常考试", Credit: 1.5, EvalRequired: true, ScoreText: "请评教", Passed: false},
			{Term: "2024-2025-1", CourseCode: "C04", CourseName: "丙", ExamNature: "补考", Credit: 2.5, Passed: false},
		},
	}

	// 全量查询：校验 terms 降序去重、items 显式排序
	all := Query(snap, "", false, false)
	if len(all.Terms) != 3 || all.Terms[0] != "2025-2026-1" || all.Terms[1] != "2024-2025-2" || all.Terms[2] != "2024-2025-1" {
		t.Errorf("terms = %v", all.Terms)
	}
	if all.TermCourseCount != 5 || all.TermCredits != 12.0 {
		t.Errorf("count=%d credits=%v", all.TermCourseCount, all.TermCredits)
	}
	// 学期小计：按学期降序，门数与学分各自两位小数，且只有筛选后仍有课程的学期
	wantAll := []model.GradeTermSummary{
		{Term: "2025-2026-1", CourseCount: 3, Credits: 7.5},
		{Term: "2024-2025-2", CourseCount: 1, Credits: 2.0},
		{Term: "2024-2025-1", CourseCount: 1, Credits: 2.5},
	}
	if !reflect.DeepEqual(all.TermSummaries, wantAll) {
		t.Errorf("termSummaries = %+v, want %+v", all.TermSummaries, wantAll)
	}
	if all.Items[0].CourseCode != "C01" || all.Items[0].ExamNature != "正常考试" ||
		all.Items[1].CourseCode != "C01" || all.Items[1].ExamNature != "重修" {
		t.Errorf("同课程按考试性质排序不对: %+v, %+v", all.Items[0], all.Items[1])
	}

	// 按学期筛选：summary 仍保留官方全学期汇总，termCourseCount/termCredits 按筛选统计
	termOnly := Query(snap, "2025-2026-1", false, false)
	if termOnly.TermCourseCount != 3 || termOnly.TermCredits != 7.5 {
		t.Errorf("termOnly count=%d credits=%v", termOnly.TermCourseCount, termOnly.TermCredits)
	}
	if len(termOnly.TermSummaries) != 1 || termOnly.TermSummaries[0].CourseCount != 3 {
		t.Errorf("termOnly 学期小计应只含该学期: %+v", termOnly.TermSummaries)
	}
	if termOnly.Summary.CourseCount != 5 {
		t.Errorf("summary 应保持全学期汇总: %+v", termOnly.Summary)
	}

	// 仅看不及格：跳过未评教（EvalRequired=true），保留真正未通过课程
	failedOnly := Query(snap, "", true, false)
	if failedOnly.TermCourseCount != 2 {
		t.Fatalf("failedOnly count = %d, want 2: %+v", failedOnly.TermCourseCount, failedOnly.Items)
	}
	if failedOnly.Items[0].Term != "2025-2026-1" || failedOnly.Items[1].Term != "2024-2025-1" {
		t.Errorf("failedOnly 排序不对: %+v", failedOnly.Items)
	}
	if !failedOnly.OnlyFailed || failedOnly.OnlyPassed {
		t.Errorf("筛选标记未回显: %+v", failedOnly)
	}

	// 仅看及格：同样跳过未评教，保留通过课程
	passedOnly := Query(snap, "", false, true)
	if passedOnly.TermCourseCount != 2 {
		t.Fatalf("passedOnly count = %d, want 2: %+v", passedOnly.TermCourseCount, passedOnly.Items)
	}
	if passedOnly.TermCredits != 5.0 {
		t.Errorf("passedOnly credits = %v, want 5", passedOnly.TermCredits)
	}
	// 筛掉未评教后，2025-2026-1 的小计只算通过的 3.0 学分（未评教 1.5 已被跳过）
	if len(passedOnly.TermSummaries) != 2 ||
		passedOnly.TermSummaries[0] != (model.GradeTermSummary{Term: "2025-2026-1", CourseCount: 1, Credits: 3.0}) ||
		passedOnly.TermSummaries[1] != (model.GradeTermSummary{Term: "2024-2025-2", CourseCount: 1, Credits: 2.0}) {
		t.Errorf("passedOnly 学期小计不对: %+v", passedOnly.TermSummaries)
	}
	for _, it := range passedOnly.Items {
		if !it.Passed || it.EvalRequired {
			t.Errorf("passedOnly 不应含未通过 / 未评教条目: %+v", it)
		}
	}
	if passedOnly.OnlyFailed || !passedOnly.OnlyPassed {
		t.Errorf("筛选标记未回显: %+v", passedOnly)
	}

	// 学期 + 及格组合筛选：只留该学期的通过课程
	termPassed := Query(snap, "2025-2026-1", false, true)
	if termPassed.TermCourseCount != 1 || termPassed.Items[0].CourseName != "乙" {
		t.Errorf("termPassed = %+v", termPassed.Items)
	}

	// 两条件同时开启时交集为空（互斥校验由 app.GetGrades 返回 2001，这里只验筛选语义）
	both := Query(snap, "", true, true)
	if both.TermCourseCount != 0 || len(both.Items) != 0 {
		t.Errorf("onlyFailed+onlyPassed 应为空: %+v", both.Items)
	}
	if len(both.TermSummaries) != 0 {
		t.Errorf("空结果不应带学期小计: %+v", both.TermSummaries)
	}
}

func TestQueryTermSummariesMergeAdjacentSameTermBlocks(t *testing.T) {
	// 同课程不同考试性质在 items 里相邻但学期相同，必须合成一个学期块；
	// 空学期标识的条目归到同一个空串块，不丢不重。
	snap := &Snapshot{
		Version:  SnapshotVersion,
		SyncedAt: fixedClock().Now(),
		Items: []model.GradeItem{
			{Term: "2025-2026-1", CourseCode: "C01", CourseName: "甲", ExamNature: "重修", Credit: 3.0, Passed: true},
			{Term: "2025-2026-1", CourseCode: "C01", CourseName: "甲", ExamNature: "正常考试", Credit: 3.0, Passed: true},
			{Term: "", CourseCode: "C02", CourseName: "乙", Credit: 1.25, Passed: true},
		},
	}
	report := Query(snap, "", false, false)
	want := []model.GradeTermSummary{
		{Term: "2025-2026-1", CourseCount: 2, Credits: 6.0},
		{Term: "", CourseCount: 1, Credits: 1.25},
	}
	if !reflect.DeepEqual(report.TermSummaries, want) {
		t.Errorf("termSummaries = %+v, want %+v", report.TermSummaries, want)
	}
	if report.TermCredits != 7.25 {
		t.Errorf("termCredits = %v, want 7.25", report.TermCredits)
	}

	// 无快照时也返回空切片而非 nil，避免客户端分辨「缺失」与「为空」。
	empty := Query(nil, "", false, false)
	if empty.TermSummaries == nil || len(empty.TermSummaries) != 0 {
		t.Errorf("无快照应返回空切片: %#v", empty.TermSummaries)
	}
}

func TestSnapshotStoreErrors(t *testing.T) {
	store := porttest.NewMemStore()
	if _, err := LoadSnapshot(store); !errors.Is(err, ErrSnapshotAbsent) || model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Errorf("空存储应返回 ErrSnapshotAbsent+3003, got %v", err)
	}

	// 版本不匹配 -> 3003 且不是 ErrSnapshotAbsent
	if err := SaveSnapshot(store, &Snapshot{Version: SnapshotVersion + 1, SyncedAt: fixedClock().Now(), Items: []model.GradeItem{}}); err != nil {
		t.Fatal(err)
	}
	if _, err := LoadSnapshot(store); errors.Is(err, ErrSnapshotAbsent) || model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Errorf("版本不匹配应返回非 ErrSnapshotAbsent 的 3003, got %v", err)
	}

	// 损坏 JSON -> 3003
	if err := store.Put(SnapshotStoreKey, []byte("{bad")); err != nil {
		t.Fatal(err)
	}
	if _, err := LoadSnapshot(store); model.CodeOf(err) != model.CodeSnapshotMissing {
		t.Errorf("损坏快照应返回 3003, got %v", err)
	}

	// Round-trip + Clear
	want := &Snapshot{Version: SnapshotVersion, SyncedAt: fixedClock().Now(), Items: []model.GradeItem{{Term: "2025-2026-1", CourseName: "A"}}}
	if err := SaveSnapshot(store, want); err != nil {
		t.Fatal(err)
	}
	got, err := LoadSnapshot(store)
	if err != nil || len(got.Items) != 1 {
		t.Fatalf("LoadSnapshot: %v, %+v", err, got)
	}
	if err := ClearSnapshot(store); err != nil {
		t.Fatal(err)
	}
	if _, err := LoadSnapshot(store); !errors.Is(err, ErrSnapshotAbsent) {
		t.Errorf("清理后应返回 ErrSnapshotAbsent, got %v", err)
	}
}
