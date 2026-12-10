package main

import (
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/grades"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/platform"
)

type fakeCLIClock struct {
	now time.Time
}

func (c fakeCLIClock) Now() time.Time { return c.now }

type failingCLIDoer struct{}

func (failingCLIDoer) Do(*http.Request) (*http.Response, error) {
	return nil, fmt.Errorf("dial tcp: connection refused")
}

// redirectPreservingDoer 包装 httptest.Client 并支持保留 Cookies，供 CLI 端到端测试模拟跨主机 CAS 登录。
type cliSchoolServer struct {
	casURL     string
	jsbURL     string
	loginCount atomic.Int32
	gradesBody string
	failGrades bool
	httpDoer   core.HTTPDoer
}

const cliGradesPayload = `{
	"code":0,"msg":"","count":4,
	"sxms":"4","sxzxf":"9.5","pjxfjd":"3.20","pjxfj":"82.5","pjcj":"83.0",
	"tjsj":"2026-12-10 12:00:00","pjxfjdts":"官方绩点说明",
	"data":[
		{"xs0101id":"INTERNAL_STU_ID","cj0708id":"INTERNAL_CJ_1","jx0404id":"INTERNAL_JX_1",
		 "xnxqid":"2025-2026-1","kch":"K001","kc_mc":"高等数学","ksdw":"基础部",
		 "zcj":88,"zcjstr":"88","jd":3.8,"xf":3.0,"zxs":48,
		 "ksfs":"考试","ksxz":"正常考试","kcsx":"必修","kcxzmc":"公共必修课","kz":0},
		{"xs0101id":"INTERNAL_STU_ID","cj0708id":"INTERNAL_CJ_2","jx0404id":"INTERNAL_JX_2",
		 "xnxqid":"2025-2026-1","kch":"K002","kc_mc":"程序设计","ksdw":"信息学院",
		 "zcj":95,"zcjstr":"95","jd":4.5,"xf":2.5,"zxs":40,
		 "ksfs":"考试","ksxz":"正常考试","kcsx":"必修","kcxzmc":"专业必修课","kz":1},
		{"xs0101id":"INTERNAL_STU_ID","cj0708id":"INTERNAL_CJ_3","jx0404id":"INTERNAL_JX_3",
		 "xnxqid":"2025-2026-1","kch":"K003","kc_mc":"大学物理","ksdw":"基础部",
		 "zcj":54,"zcjstr":"54","jd":0,"xf":2.0,"zxs":32,
		 "ksfs":"考试","ksxz":"正常考试","kcsx":"必修","kcxzmc":"公共必修课","kz":0},
		{"xs0101id":"INTERNAL_STU_ID","cj0708id":"INTERNAL_CJ_4","jx0404id":"INTERNAL_JX_4",
		 "xnxqid":"2024-2025-2","kch":"K004","kc_mc":"体育专项","ksdw":"体育部",
		 "zcjstr":"良好","jd":3.5,"xf":2.0,"zxs":32,
		 "ksfs":"考查","ksxz":"正常考试","kcsx":"必修","kcxzmc":"公共必修课","kz":0}
	]
}`

const cliAnchorHTML = `<table id="timetable"><thead><tr>
<th><span>周一<br /></span><span>08-31</span></th>
<th><span>周二<br /></span><span>09-01</span></th>
<th><span>周三<br /></span><span>09-02</span></th>
<th><span>周四<br /></span><span>09-03</span></th>
<th><span>周五<br /></span><span>09-04</span></th>
<th><span>周六<br /></span><span>09-05</span></th>
<th><span>周日<br /></span><span>09-06</span></th>
</tr></thead></table>`

const cliCoursesJSON = `{"msg":"","code":0,"count":0,"data":[]}`

func startFakeCLISchool(t *testing.T) *cliSchoolServer {
	t.Helper()
	srv := &cliSchoolServer{gradesBody: cliGradesPayload}

	hasSession := func(r *http.Request) bool {
		c1, err1 := r.Cookie(jwauth.SessionCookie)
		c2, err2 := r.Cookie(jwauth.ServerCookie)
		return err1 == nil && err2 == nil && c1.Value == "sess-1" && c2.Value == "srv-1"
	}

	jsbMux := http.NewServeMux()
	jsbMux.HandleFunc("/jsxsd/", func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Query().Get("ticket") != "" {
			http.SetCookie(w, &http.Cookie{Name: jwauth.SessionCookie, Value: "sess-1"})
			http.SetCookie(w, &http.Cookie{Name: jwauth.ServerCookie, Value: "srv-1"})
			http.Redirect(w, r, "/jsxsd/framework/xsMainV.htmlx", http.StatusFound)
			return
		}
		if !hasSession(r) {
			_, _ = io.WriteString(w, `<title>统一身份认证平台</title>`)
			return
		}
		w.WriteHeader(http.StatusNotFound)
	})
	jsbMux.HandleFunc("/jsxsd/framework/xsMainV.htmlx", func(w http.ResponseWriter, r *http.Request) {
		if !hasSession(r) {
			_, _ = io.WriteString(w, `<script languge='javascript'>window.location.href='https://aic.gdkm.edu.cn/cas_server/?service=http%3A%2F%2Fjw.gdkm.edu.cn%2Fjsxsd%2Fframework%2FxsMainV.htmlx'</script>`)
			return
		}
		_, _ = io.WriteString(w, `<html><body><div class="jsxsd">教务首页 课表</div></body></html>`)
	})
	jsbMux.HandleFunc("/jsxsd/framework/mainV_index_loadkb.htmlx", func(w http.ResponseWriter, r *http.Request) {
		if !hasSession(r) {
			w.WriteHeader(http.StatusUnauthorized)
			return
		}
		_, _ = io.WriteString(w, cliAnchorHTML)
	})
	jsbMux.HandleFunc("/jsxsd/xskb/xskb_list.do", func(w http.ResponseWriter, r *http.Request) {
		if !hasSession(r) {
			w.WriteHeader(http.StatusUnauthorized)
			return
		}
		_, _ = io.WriteString(w, cliCoursesJSON)
	})
	jsbMux.HandleFunc(grades.ListPath, func(w http.ResponseWriter, r *http.Request) {
		if !hasSession(r) {
			_, _ = io.WriteString(w, `<script languge='javascript'>window.location.href='https://aic.gdkm.edu.cn/cas_server/?service=http%3A%2F%2Fjw.gdkm.edu.cn%2Fjsxsd%2Fkscj%2Fcjcx_list'</script>`)
			return
		}
		if srv.failGrades {
			w.WriteHeader(http.StatusInternalServerError)
			return
		}
		w.Header().Set("Content-Type", "application/json;charset=utf-8")
		_, _ = io.WriteString(w, srv.gradesBody)
	})

	jsb := httptest.NewServer(jsbMux)
	t.Cleanup(jsb.Close)

	casMux := http.NewServeMux()
	casMux.HandleFunc("/cas_server/logout", func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusOK)
	})
	casMux.HandleFunc("/cas_server/login", func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet {
			_, _ = io.WriteString(w, `<title>统一身份认证平台</title>
<form id="form1">
<input type="hidden" id="__VIEWSTATE" value="vs" />
<input type="hidden" id="__VIEWSTATEGENERATOR" value="gen" />
<input type="hidden" id="__EVENTVALIDATION" value="ev" />
<input name="signupInputUserName" />
<input name="signupInputPassword" type="password" />
<input type="submit" name="btn_login" value="登录" />
</form>`)
			return
		}
		_ = r.ParseForm()
		if r.FormValue("signupInputUserName") != "<学号>" || r.FormValue("signupInputPassword") != "<密码>" {
			_, _ = io.WriteString(w, `<span id="lblMessage">用户名或密码错误</span>`)
			return
		}
		srv.loginCount.Add(1)
		http.SetCookie(w, &http.Cookie{Name: "CAS_SessionId", Value: "cas-1"})
		http.Redirect(w, r, jsb.URL+"/jsxsd/?ticket=ST-cli", http.StatusFound)
	})
	cas := httptest.NewServer(casMux)
	t.Cleanup(cas.Close)

	srv.casURL = cas.URL
	srv.jsbURL = jsb.URL
	srv.httpDoer = &cliFakeDoer{client: cas.Client()}
	return srv
}

// cliFakeDoer 同时实现 Do 与 DoNoRedirect，模拟 platform.HTTPDoer。
type cliFakeDoer struct {
	client *http.Client
}

func (n *cliFakeDoer) Do(req *http.Request) (*http.Response, error) {
	return n.client.Do(req)
}

func (n *cliFakeDoer) DoNoRedirect(req *http.Request) (*http.Response, error) {
	c := *n.client
	c.CheckRedirect = func(*http.Request, []*http.Request) error {
		return http.ErrUseLastResponse
	}
	return c.Do(req)
}

func withSessionHook(t *testing.T, fn func(*session)) {
	t.Helper()
	orig := newSession
	newSession = func(opts options) (*session, error) {
		rt, err := newRuntime(opts)
		if err != nil {
			return nil, err
		}
		fn(rt)
		return rt, nil
	}
	t.Cleanup(func() { newSession = orig })
}

func newCLIEnv(t *testing.T) map[string]string {
	t.Helper()
	tmp := t.TempDir()
	return map[string]string{
		"HOME":            tmp,
		"XDG_CONFIG_HOME": filepath.Join(tmp, "config"),
		"XDG_CACHE_HOME":  filepath.Join(tmp, "cache"),
	}
}

func seedCLIConfig(t *testing.T, configPath string) {
	t.Helper()
	store, err := platform.NewSingleFileStore(configPath, app.ConfigStoreKey)
	if err != nil {
		t.Fatal(err)
	}
	err = app.SaveConfig(app.Deps{ConfigStore: store}, model.Config{
		StudentID:   "<学号>",
		EduPassword: "<密码>",
	})
	if err != nil {
		t.Fatal(err)
	}
}

func TestHelpIncludesGradesAndHelpGrades(t *testing.T) {
	code, out, _ := runCLI(t, nil, "", "--help")
	if code != 0 {
		t.Fatalf("exit = %d", code)
	}
	if !strings.Contains(out, "grades") || !strings.Contains(out, "grades sync") {
		t.Errorf("--help 缺少 grades 说明: %q", out)
	}

	code, out, _ = runCLI(t, nil, "", "--json", "help", "grades")
	if code != 0 {
		t.Fatalf("help grades exit = %d", code)
	}
	if strings.HasPrefix(strings.TrimSpace(out), "{") {
		t.Error("help grades 不应进 JSON 信封")
	}
	if !strings.Contains(out, "--term") || !strings.Contains(out, "--failed") || !strings.Contains(out, "grades sync") {
		t.Errorf("help grades 内容缺失: %q", out)
	}
}

func TestGradesInvalidArgsExit2(t *testing.T) {
	cases := [][]string{
		{"--json", "grades", "--unknown"},
		{"--json", "grades", "--term"},
		{"--json", "grades", "--term="},
		{"--json", "grades", "--term", "bad"},
		{"--json", "grades", "--term", "2025-2026-0"},
		{"--json", "grades", "--failed=invalid"},
		{"--json", "grades", "extra"},
		{"--json", "grades", "sync", "extra"},
		{"--json", "grades", "sync", "--failed"},
		{"--json", "grades", "--", "--unknown"},
	}
	for _, args := range cases {
		code, out, _ := runCLI(t, nil, "", args...)
		if code != 2 {
			t.Errorf("%v exit = %d, want 2; out=%s", args, code, out)
			continue
		}
		var env struct {
			OK    bool `json:"ok"`
			Error struct {
				Code int `json:"code"`
			} `json:"error"`
		}
		if err := json.Unmarshal([]byte(out), &env); err != nil {
			t.Errorf("%v stdout 不是合法 JSON: %v\n%s", args, err, out)
			continue
		}
		if env.OK || env.Error.Code != 2001 {
			t.Errorf("%v envelope = %+v, want code=2001", args, env)
		}
	}
}

func TestGradesWithoutConfigOrSnapshotExit3(t *testing.T) {
	for _, args := range [][]string{
		{"--json", "grades"},
		{"--json", "grades", "sync"},
	} {
		code, out, _ := runCLI(t, nil, "", args...)
		if code != 3 {
			t.Errorf("%v exit = %d, want 3; out=%s", args, code, out)
			continue
		}
		var env struct {
			OK    bool `json:"ok"`
			Error struct {
				Code    int    `json:"code"`
				Message string `json:"message"`
			} `json:"error"`
		}
		if err := json.Unmarshal([]byte(out), &env); err != nil {
			t.Fatalf("%v invalid json: %v", args, err)
		}
		if env.OK || env.Error.Code != 3001 {
			t.Errorf("%v env = %+v, want 3001", args, env)
		}
		if !strings.Contains(env.Error.Message, "kemaolife config init") {
			t.Errorf("%v 应提示 kemaolife config init: %q", args, env.Error.Message)
		}
	}
}

func TestGradesSyncAndQueryJSONAndTrailingFlags(t *testing.T) {
	school := startFakeCLISchool(t)
	now := time.Date(2026, 12, 10, 15, 30, 0, 0, time.Local)
	withSessionHook(t, func(rt *session) {
		rt.deps.Clock = fakeCLIClock{now: now}
		rt.deps.HTTP = school.httpDoer
		rt.deps.CASBaseURL = school.casURL
		rt.deps.JSBBaseURL = school.jsbURL
	})

	env := newCLIEnv(t)
	cfgPath := filepath.Join(env["XDG_CONFIG_HOME"], "kemaolife", "config.json")
	seedCLIConfig(t, cfgPath)

	// 1. 先运行 grades sync（测试全局参数放命令后 + --verbose 仅走 stderr）。
	code, out, errOut := runCLI(t, env, "", "grades", "sync", "--json", "--verbose", "--config", cfgPath, "--timeout", "10s")
	if code != 0 {
		t.Fatalf("grades sync exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	if !strings.Contains(errOut, "诊断") {
		t.Errorf("verbose 诊断未写入 stderr: %q", errOut)
	}
	var syncEnv struct {
		OK       bool                  `json:"ok"`
		TS       string                `json:"ts"`
		SyncedAt string                `json:"syncedAt"`
		Data     model.GradeSyncResult `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &syncEnv); err != nil {
		t.Fatalf("grades sync stdout 不是合法 JSON: %v\n%s", err, out)
	}
	if !syncEnv.OK || syncEnv.SyncedAt == "" || syncEnv.Data.SyncedAt != syncEnv.SyncedAt ||
		syncEnv.Data.ItemCount != 4 || syncEnv.Data.CourseCount != 4 || syncEnv.Data.GPA != 3.2 {
		t.Errorf("syncEnv = %+v", syncEnv)
	}

	// 2. 紧接着查询成绩（应复用共享会话，不再 CAS 登录），校验信封恒带 stale:false 与 syncedAt。
	code, out, _ = runCLI(t, env, "", "grades", "--term", "2025-2026-1", "--failed", "--json", "--config", cfgPath)
	if code != 0 {
		t.Fatalf("grades query exit = %d, out = %s", code, out)
	}
	if got := school.loginCount.Load(); got != 1 {
		t.Errorf("应复用共享教务会话而不重新登录, loginCount = %d", got)
	}
	var rawMap map[string]any
	if err := json.Unmarshal([]byte(out), &rawMap); err != nil {
		t.Fatal(err)
	}
	if v, ok := rawMap["stale"]; !ok || v != false {
		t.Errorf("stale 必须存在且为 false: %v (present=%v)", v, ok)
	}
	if v, ok := rawMap["syncedAt"].(string); !ok || v == "" {
		t.Errorf("syncedAt 必须非空: %v", rawMap["syncedAt"])
	}

	// 确保内部 ID 绝不出现在 stdout。
	for _, secret := range []string{"INTERNAL_STU_ID", "INTERNAL_CJ_1", "INTERNAL_JX_1", "xs0101id", "cj0708id", "jx0404id", "<密码>"} {
		if strings.Contains(out, secret) {
			t.Errorf("stdout 泄露内部字段/凭据 %q: %s", secret, out)
		}
	}

	var listEnv struct {
		OK       bool              `json:"ok"`
		Data     model.GradeReport `json:"data"`
		Stale    bool              `json:"stale"`
		SyncedAt string            `json:"syncedAt"`
	}
	if err := json.Unmarshal([]byte(out), &listEnv); err != nil {
		t.Fatal(err)
	}
	// --failed 应只保留「大学物理」(54分)，跳过未评教的「程序设计」。
	if listEnv.Data.Term != "2025-2026-1" || !listEnv.Data.OnlyFailed ||
		listEnv.Data.TermCourseCount != 1 || listEnv.Data.Summary.CourseCount != 4 {
		t.Errorf("report = %+v", listEnv.Data)
	}
	if len(listEnv.Data.Items) != 1 || listEnv.Data.Items[0].CourseName != "大学物理" {
		t.Errorf("items = %+v", listEnv.Data.Items)
	}

	// 3. 验证全量查询时未评教课程在 JSON 中也强制屏蔽 score/gpa。
	code, out, _ = runCLI(t, env, "", "--config", cfgPath, "--json", "grades")
	if code != 0 {
		t.Fatalf("grades all exit = %d", code)
	}
	if err := json.Unmarshal([]byte(out), &listEnv); err != nil {
		t.Fatal(err)
	}
	foundEval := false
	for _, it := range listEnv.Data.Items {
		if it.CourseName == "程序设计" {
			foundEval = true
			if !it.EvalRequired || it.Score != nil || it.ScoreText != "请评教" || it.GPA != 0 {
				t.Errorf("未评教课程未正确屏蔽: %+v", it)
			}
		}
	}
	if !foundEval {
		t.Error("未找到未评教课程")
	}
}

func TestGradesRefreshFailureFallsBackToStaleSnapshotAndPlainOutput(t *testing.T) {
	school := startFakeCLISchool(t)
	syncTime := time.Date(2026, 12, 9, 10, 0, 0, 0, time.Local)
	queryTime := time.Date(2026, 12, 10, 9, 0, 0, 0, time.Local)
	currentNow := syncTime

	var useFailingHTTP atomic.Bool
	withSessionHook(t, func(rt *session) {
		rt.deps.Clock = fakeCLIClock{now: currentNow}
		if useFailingHTTP.Load() {
			rt.deps.HTTP = failingCLIDoer{}
		} else {
			rt.deps.HTTP = school.httpDoer
		}
		rt.deps.CASBaseURL = school.casURL
		rt.deps.JSBBaseURL = school.jsbURL
	})

	env := newCLIEnv(t)
	cfgPath := filepath.Join(env["XDG_CONFIG_HOME"], "kemaolife", "config.json")
	seedCLIConfig(t, cfgPath)

	// 先联网同步一次，生成 t=syncTime 的快照。
	code, _, errOut := runCLI(t, env, "", "--config", cfgPath, "grades", "sync")
	if code != 0 {
		t.Fatalf("seed sync exit = %d, stderr = %s", code, errOut)
	}

	// 断网后再次查询：RefreshFirst 应回落旧快照，退出码 0，JSON 带 stale:true 与旧 syncedAt。
	currentNow = queryTime
	useFailingHTTP.Store(true)

	code, out, _ := runCLI(t, env, "", "--config", cfgPath, "--json", "grades")
	if code != 0 {
		t.Fatalf("断网回落 exit = %d, want 0; out=%s", code, out)
	}
	var respEnv struct {
		OK       bool              `json:"ok"`
		Stale    bool              `json:"stale"`
		SyncedAt string            `json:"syncedAt"`
		Data     model.GradeReport `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &respEnv); err != nil {
		t.Fatal(err)
	}
	wantSynced := syncTime.Format(time.RFC3339)
	if !respEnv.OK || !respEnv.Stale || respEnv.SyncedAt != wantSynced || len(respEnv.Data.Items) != 4 {
		t.Errorf("回落信封异常: ok=%v stale=%v syncedAt=%q (want %q) items=%d",
			respEnv.OK, respEnv.Stale, respEnv.SyncedAt, wantSynced, len(respEnv.Data.Items))
	}

	// 人类可读输出（断网回落 + 筛选 + evalRequired 屏蔽）。
	code, out, _ = runCLI(t, env, "", "--config", cfgPath, "grades", "--term=2025-2026-1")
	if code != 0 {
		t.Fatalf("plain fallback exit = %d, out=%s", code, out)
	}
	for _, must := range []string{
		"刷新失败，以下为旧快照",
		wantSynced,
		"平均学分绩点 3.20",
		"平均成绩 83.00",
		"所修总学分 9.5",
		"所修门数 4",
		"统计时间：2026-12-10 12:00:00",
		"筛选结果小计（学期 2025-2026-1）：3 门  学分合计 7.5",
		"学期", "课程名称", "成绩", "学分", "绩点", "属性", "考试性质",
		"高等数学", "程序设计", "请评教", "大学物理",
	} {
		if !strings.Contains(out, must) {
			t.Errorf("人类可读输出缺少 %q:\n%s", must, out)
		}
	}
	// evalRequired 课程行不得显示分数 95 或绩点 4.50。
	for _, line := range strings.Split(out, "\n") {
		if strings.Contains(line, "程序设计") {
			if strings.Contains(line, "95") || strings.Contains(line, "4.50") || strings.Contains(line, "0.00") {
				t.Errorf("未评教行不应显示分数或绩点: %q", line)
			}
			if !strings.Contains(line, "请评教") || !strings.Contains(line, "-") {
				t.Errorf("未评教行应显示 请评教 与 -: %q", line)
			}
		}
	}
	if strings.Contains(out, "体育专项") {
		t.Errorf("按学期筛选后不应出现其他学期课程:\n%s", out)
	}

	// grades sync 断网不得回落，必须按 4001 退出码 4 报错。
	code, out, _ = runCLI(t, env, "", "--config", cfgPath, "--json", "grades", "sync")
	if code != 4 {
		t.Errorf("grades sync 断网 exit = %d, want 4; out=%s", code, out)
	}
}

func TestGradesSharedJWSessionFromTimetable(t *testing.T) {
	school := startFakeCLISchool(t)
	withSessionHook(t, func(rt *session) {
		rt.deps.Clock = fakeCLIClock{now: time.Date(2026, 12, 10, 10, 0, 0, 0, time.Local)}
		rt.deps.HTTP = school.httpDoer
		rt.deps.CASBaseURL = school.casURL
		rt.deps.JSBBaseURL = school.jsbURL
	})

	env := newCLIEnv(t)
	cfgPath := filepath.Join(env["XDG_CONFIG_HOME"], "kemaolife", "config.json")
	seedCLIConfig(t, cfgPath)

	if code, _, errOut := runCLI(t, env, "", "--config", cfgPath, "timetable", "sync"); code != 0 {
		t.Fatalf("timetable sync exit = %d, stderr = %s", code, errOut)
	}
	if code, out, errOut := runCLI(t, env, "", "--config", cfgPath, "--json", "grades"); code != 0 {
		t.Fatalf("grades exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	if got := school.loginCount.Load(); got != 1 {
		t.Errorf("课表同步后查询成绩应复用共享教务会话, loginCount = %d, want 1", got)
	}
}

func TestGradesUpstreamErrorSanitizedExit1(t *testing.T) {
	school := startFakeCLISchool(t)
	school.gradesBody = `{"code":1,"msg":"学生<敏感姓名>(<敏感学号>)成绩异常","data":[]}`
	withSessionHook(t, func(rt *session) {
		rt.deps.Clock = fakeCLIClock{now: time.Date(2026, 12, 10, 10, 0, 0, 0, time.Local)}
		rt.deps.HTTP = school.httpDoer
		rt.deps.CASBaseURL = school.casURL
		rt.deps.JSBBaseURL = school.jsbURL
	})

	tmp := t.TempDir()
	cfgPath := filepath.Join(tmp, "cfg", "config.json")
	seedCLIConfig(t, cfgPath)

	code, out, _ := runCLI(t, nil, "", "--config", cfgPath, "--json", "grades")
	if code != 1 {
		t.Fatalf("exit = %d, want 1; out=%s", code, out)
	}
	if strings.Contains(out, "敏感姓名") || strings.Contains(out, "敏感学号") {
		t.Errorf("错误输出泄露了上游敏感 msg: %s", out)
	}
}

func TestRenderGradesEmptyPlain(t *testing.T) {
	out := renderGrades(model.GradeReport{
		Term:       "2020-2021-1",
		OnlyFailed: true,
		Summary: model.GradeSummary{
			CourseCount:  2,
			TotalCredits: 5.0,
			GPA:          3.1,
			AvgScore:     82.0,
			WeightedAvg:  81.5,
			StatsAt:      "2026-12-10 12:00:00",
		},
	}, false, "2026-12-10T12:00:00+08:00")
	if !strings.Contains(out, "暂无符合条件的成绩记录") || !strings.Contains(out, "筛选结果小计") {
		t.Errorf("空结果渲染不对:\n%s", out)
	}
}
