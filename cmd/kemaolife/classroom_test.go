package main

import (
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"net/url"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/classroom"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

type cliClassroomServer struct {
	casURL        string
	jsbURL        string
	httpDoer      *cliFakeDoer
	loginCount    atomic.Int32
	metaHits      atomic.Int32
	buildingsHits atomic.Int32
	queryHits     atomic.Int32
	lastForm      url.Values
	metaTerm      string
	matrixJSON    string
}

const cliClassroomMatrixJSON = `[
	[
		{"djdymc":"第一大节","jcb1":"01","jcb2":"02","kssj":"08:30","jssj":"10:00"},
		{"djdymc":"第二大节","jcb1":"03","jcb2":"04","kssj":"10:20","jssj":"11:50"}
	],
	1,
	7,
	["一","星期一","星期二","星期三","星期四","星期五","星期六","星期日"],
	[
		["白云教学楼101", null, "", "JS101", "(50/50)", "多媒体"],
		["白云教学楼102", "", "<iconpark-icon name=\"shangke\"></iconpark-icon>", "JS102", "(50/50)", "多媒体"],
		["白云实训楼201", null, null, "JS201", "(40/40)", "实训室"]
	],
	1,
	["", ""],
	"1"
]`

func startFakeCLIClassroomSchool(t *testing.T) *cliClassroomServer {
	t.Helper()
	srv := &cliClassroomServer{
		metaTerm:   "2026-2027-1",
		matrixJSON: cliClassroomMatrixJSON,
	}

	hasSession := func(r *http.Request) bool {
		c1, err1 := r.Cookie(jwauth.SessionCookie)
		c2, err2 := r.Cookie(jwauth.ServerCookie)
		return err1 == nil && err2 == nil && c1.Value == "sess-cls-1" && c2.Value == "srv-cls-1"
	}

	jsbMux := http.NewServeMux()
	jsbMux.HandleFunc("/jsxsd/", func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Query().Get("ticket") != "" {
			http.SetCookie(w, &http.Cookie{Name: jwauth.SessionCookie, Value: "sess-cls-1"})
			http.SetCookie(w, &http.Cookie{Name: jwauth.ServerCookie, Value: "srv-cls-1"})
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
	jsbMux.HandleFunc(classroom.QueryPagePath, func(w http.ResponseWriter, r *http.Request) {
		srv.metaHits.Add(1)
		if !hasSession(r) {
			_, _ = io.WriteString(w, `<script languge='javascript'>window.location.href='https://aic.gdkm.edu.cn/cas_server/?service=http%3A%2F%2Fjw.gdkm.edu.cn%2Fjsxsd%2Fkbxx%2Fjsjy_query'</script>`)
			return
		}
		_, _ = fmt.Fprintf(w, `<html><body>
<select id="xnxqh"><option value="%s" selected>%s</option></select>
<select id="kbjcmsid"><option value="MODE_CLI_01" selected>标准作息</option></select>
<select id="xqbh">
  <option value="">请选择</option>
  <option value="23500000000000001">白云校区</option>
  <option value="23500000000000002">天河校区</option>
  <option value="24590000000001602">清远校区</option>
</select></body></html>`, srv.metaTerm, srv.metaTerm)
	})
	jsbMux.HandleFunc(classroom.ProcessAjaxPath, func(w http.ResponseWriter, r *http.Request) {
		srv.buildingsHits.Add(1)
		if !hasSession(r) {
			_, _ = io.WriteString(w, `<script languge='javascript'>window.location.href='https://aic.gdkm.edu.cn/cas_server/?service=http%3A%2F%2Fjw.gdkm.edu.cn%2Fjsxsd%2Fkbxx%2Fjsjy_query'</script>`)
			return
		}
		switch r.URL.Query().Get("xqid") {
		case "23500000000000001":
			_, _ = io.WriteString(w, `[{"dm":"BY-01","dmmc":"白云教学楼"},{"dm":"BY-02","dmmc":"白云实训楼"}]`)
		case "23500000000000002":
			_, _ = io.WriteString(w, `[{"dm":"TH-01","dmmc":"天河综合楼"}]`)
		default:
			_, _ = io.WriteString(w, `[]`)
		}
	})
	jsbMux.HandleFunc(classroom.QueryMatrixPath, func(w http.ResponseWriter, r *http.Request) {
		srv.queryHits.Add(1)
		if !hasSession(r) {
			_, _ = io.WriteString(w, `<script languge='javascript'>window.location.href='https://aic.gdkm.edu.cn/cas_server/?service=http%3A%2F%2Fjw.gdkm.edu.cn%2Fjsxsd%2Fkbxx%2Fjsjy_query'</script>`)
			return
		}
		_ = r.ParseForm()
		srv.lastForm = r.PostForm
		_, _ = io.WriteString(w, srv.matrixJSON)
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
		http.SetCookie(w, &http.Cookie{Name: "CAS_SessionId", Value: "cas-cls-1"})
		http.Redirect(w, r, jsb.URL+"/jsxsd/?ticket=ST-cls", http.StatusFound)
	})
	cas := httptest.NewServer(casMux)
	t.Cleanup(cas.Close)

	srv.casURL = cas.URL
	srv.jsbURL = jsb.URL
	srv.httpDoer = &cliFakeDoer{client: cas.Client()}
	return srv
}

func TestHelpIncludesClassroomAndHelpClassroom(t *testing.T) {
	code, out, _ := runCLI(t, nil, "", "--help")
	if code != 0 {
		t.Fatalf("exit = %d", code)
	}
	if !strings.Contains(out, "classroom") || !strings.Contains(out, "classroom meta") {
		t.Errorf("--help 缺少 classroom 说明: %q", out)
	}

	code, out, _ = runCLI(t, nil, "", "--json", "help", "classroom")
	if code != 0 {
		t.Fatalf("help classroom exit = %d", code)
	}
	if strings.HasPrefix(strings.TrimSpace(out), "{") {
		t.Error("help classroom 不应进 JSON 信封")
	}
	for _, must := range []string{"--campus", "--building", "--week", "--weekday", "--date", "--slots", "--keyword", "--refresh"} {
		if !strings.Contains(out, must) {
			t.Errorf("help classroom 缺少 %q: %q", must, out)
		}
	}
}

func TestClassroomInvalidArgsExit2(t *testing.T) {
	cases := [][]string{
		{"--json", "classroom", "--unknown"},
		{"--json", "classroom", "extra"},
		{"--json", "classroom", "--", "--unknown"},
		{"--json", "classroom", "--week", "0"},
		{"--json", "classroom", "--week", "-1"},
		{"--json", "classroom", "--week", "31"},
		{"--json", "classroom", "--week", "abc"},
		{"--json", "classroom", "--week"},
		{"--json", "classroom", "--weekday", "0"},
		{"--json", "classroom", "--weekday", "8"},
		{"--json", "classroom", "--weekday", "abc"},
		{"--json", "classroom", "--date", "2026/12/10"},
		{"--json", "classroom", "--date="},
		{"--json", "classroom", "--date", "2026-12-10", "--week", "3"},
		{"--json", "classroom", "--date", "2026-12-10", "--weekday", "1"},
		{"--json", "classroom", "--slots", "9999"},
		{"--json", "classroom", "--slots", "7"},
		{"--json", "classroom", "--slots", ""},
		{"--json", "classroom", "--slots", "0102,bad"},
		{"--json", "classroom", "--campus="},
		{"--json", "classroom", "--building="},
		{"--json", "classroom", "meta", "--unknown"},
		{"--json", "classroom", "meta", "extra"},
		{"--json", "classroom", "meta", "--campus="},
		{"--json", "classroom", "meta", "--refresh=invalid"},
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

func TestClassroomWithoutCredentialsExit3(t *testing.T) {
	for _, args := range [][]string{
		{"--json", "classroom"},
		{"--json", "classroom", "meta"},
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
		if env.OK || env.Error.Code != 3001 || !strings.Contains(env.Error.Message, "kemaolife config init") {
			t.Errorf("%v env = %+v", args, env)
		}
	}
}

func TestClassroomMetaJSONPlainRefreshAndBuildings(t *testing.T) {
	school := startFakeCLIClassroomSchool(t)
	now := time.Date(2026, 12, 10, 9, 0, 0, 0, time.Local)
	withSessionHook(t, func(rt *session) {
		rt.deps.Clock = fakeCLIClock{now: now}
		rt.deps.HTTP = school.httpDoer
		rt.deps.CASBaseURL = school.casURL
		rt.deps.JSBBaseURL = school.jsbURL
	})

	env := newCLIEnv(t)
	cfgPath := filepath.Join(env["XDG_CONFIG_HOME"], "kemaolife", "config.json")
	seedCLIConfig(t, cfgPath)

	// 1. 不带 --campus 时返回纯 ClassroomMeta（无 campusId/buildings）。
	code, out, errOut := runCLI(t, env, "", "classroom", "meta", "--json", "--config", cfgPath)
	if code != 0 {
		t.Fatalf("classroom meta exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	var rawMeta map[string]any
	if err := json.Unmarshal([]byte(out), &rawMeta); err != nil {
		t.Fatalf("invalid json: %v\n%s", err, out)
	}
	dataMap, _ := rawMeta["data"].(map[string]any)
	if _, hasCampusID := dataMap["campusId"]; hasCampusID {
		t.Errorf("不带 --campus 时不应出现 campusId: %v", dataMap)
	}
	if _, hasBuildings := dataMap["buildings"]; hasBuildings {
		t.Errorf("不带 --campus 时不应出现 buildings: %v", dataMap)
	}

	// 2. 带 --campus（按名称模糊匹配）同层附带 campusId 与 buildings，且复用 meta 缓存。
	beforeMetaHits := school.metaHits.Load()
	code, out, errOut = runCLI(t, env, "", "classroom", "meta", "--campus", "白云", "--json", "--config", cfgPath)
	if code != 0 {
		t.Fatalf("classroom meta --campus exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	if school.metaHits.Load() != beforeMetaHits {
		t.Errorf("缓存有效期内不应重复请求 meta, hits=%d", school.metaHits.Load())
	}
	var metaEnv struct {
		OK   bool `json:"ok"`
		Data struct {
			Term         string                  `json:"term"`
			PeriodModeID string                  `json:"periodModeId"`
			Campuses     []model.ClassroomOption `json:"campuses"`
			Slots        []model.ClassroomOption `json:"slots"`
			UpdatedAt    string                  `json:"updatedAt"`
			CampusID     string                  `json:"campusId"`
			Buildings    []model.ClassroomOption `json:"buildings"`
		} `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &metaEnv); err != nil {
		t.Fatal(err)
	}
	if !metaEnv.OK || metaEnv.Data.Term != "2026-2027-1" || metaEnv.Data.CampusID != "23500000000000001" ||
		len(metaEnv.Data.Buildings) != 2 || len(metaEnv.Data.Slots) != 6 {
		t.Errorf("meta --campus data = %+v", metaEnv.Data)
	}

	// 3. 带 --refresh 强制联网更新，且人类可读输出分块展示学期/校区/节次/教学楼。
	school.metaTerm = "2026-2027-2"
	code, out, errOut = runCLI(t, env, "", "--config", cfgPath, "classroom", "meta", "--campus", "白云", "--refresh")
	if code != 0 {
		t.Fatalf("classroom meta --refresh exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	if school.metaHits.Load() != beforeMetaHits+1 {
		t.Errorf("--refresh 必须重新请求 meta, got %d want %d", school.metaHits.Load(), beforeMetaHits+1)
	}
	for _, must := range []string{
		"当前学期：2026-2027-2",
		"默认节次模式：MODE_CLI_01",
		"校区列表：", "白云校区",
		"大节列表：", "第一大节", "0102",
		"教学楼列表（白云校区 / 23500000000000001）：", "白云教学楼", "白云实训楼",
	} {
		if !strings.Contains(out, must) {
			t.Errorf("classroom meta 人类可读输出缺少 %q:\n%s", must, out)
		}
	}
}

func TestClassroomQueryJSONPlainShorthandAndNoOfflineFallback(t *testing.T) {
	school := startFakeCLIClassroomSchool(t)
	now := time.Date(2026, 12, 10, 9, 0, 0, 0, time.Local)
	var useFailingHTTP atomic.Bool
	withSessionHook(t, func(rt *session) {
		rt.deps.Clock = fakeCLIClock{now: now}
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

	// 1. 先运行 timetable sync 验证 jw/session 共享：后续 classroom 无需再走 CAS 登录。
	if code, _, errOut := runCLI(t, env, "", "--config", cfgPath, "timetable", "sync"); code != 0 {
		t.Fatalf("timetable sync exit = %d, stderr = %s", code, errOut)
	}

	// 2. 使用 --slots 简写（1）+ 重复传参（--slots 3-4）与校区/楼栋名称匹配 + 关键字过滤。
	code, out, errOut := runCLI(t, env, "",
		"classroom", "--campus", "白云", "--building", "白云实训楼",
		"--week", "15", "--weekday", "4",
		"--slots", "1", "--slots", "3-4",
		"--keyword", "实训", "--json", "--config", cfgPath)
	if code != 0 {
		t.Fatalf("classroom query exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	if got := school.loginCount.Load(); got != 1 {
		t.Errorf("应复用 timetable sync 的共享 jw/session, loginCount = %d, want 1", got)
	}
	if school.lastForm.Get("selectJc") != "0102,0304" ||
		school.lastForm.Get("jyms") != "0" ||
		school.lastForm.Get("selectZc") != "15" ||
		school.lastForm.Get("selectXq") != "4" ||
		school.lastForm.Get("xqbh") != "23500000000000001" ||
		school.lastForm.Get("jxlbh") != "BY-02" {
		t.Errorf("提交表单异常: %v", school.lastForm)
	}

	// 隐私校验：stdout 绝不泄露凭据或 Cookie。
	for _, secret := range []string{"<学号>", "<密码>", "sess-cls-1", "srv-cls-1", "cas-cls-1"} {
		if strings.Contains(out, secret) {
			t.Errorf("stdout 泄露敏感值 %q: %s", secret, out)
		}
	}

	var reportEnv struct {
		OK   bool                  `json:"ok"`
		Data model.ClassroomReport `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &reportEnv); err != nil {
		t.Fatal(err)
	}
	if !reportEnv.OK || reportEnv.Data.TotalCount != 3 || reportEnv.Data.FreeCount != 2 ||
		len(reportEnv.Data.Items) != 1 || reportEnv.Data.Items[0].Name != "白云实训楼201" {
		t.Errorf("report = %+v", reportEnv.Data)
	}

	// 3. 人类可读输出 + 日期模式 + 逗号分隔 --slots。
	code, out, errOut = runCLI(t, env, "", "--config", cfgPath,
		"classroom", "--campus", "白云", "--date", "2026-12-10", "--slots", "0102,0304")
	if code != 0 {
		t.Fatalf("classroom plain exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	for _, must := range []string{
		"学期：2026-2027-1", "校区：白云校区", "楼栋：全部楼栋",
		"日期 2026-12-10", "第一大节（0102 08:30-10:00）", "第二大节（0304 10:20-11:50）",
		"空闲 2 / 共 3 间",
		"教室名", "座位数", "类型",
		"白云实训楼201", "(40/40)", "实训室",
		"白云教学楼101", "(50/50)", "多媒体",
	} {
		if !strings.Contains(out, must) {
			t.Errorf("classroom 人类可读输出缺少 %q:\n%s", must, out)
		}
	}

	// 3b. 关键字过滤无匹配时的空结果人类可读输出。
	code, out, errOut = runCLI(t, env, "", "--config", cfgPath,
		"classroom", "--campus", "白云", "--date", "2026-12-10", "--slots", "0102", "--keyword", "不存在教室")
	if code != 0 {
		t.Fatalf("classroom empty plain exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	if !strings.Contains(out, "空闲 2 / 共 3 间（关键字过滤后 0 间）") || !strings.Contains(out, "暂无符合条件的空闲教室") {
		t.Errorf("空结果人类可读输出不对:\n%s", out)
	}

	// 4. 断网时实时查询不得回落占座缓存，必须以 4001（退出码 4）失败。
	useFailingHTTP.Store(true)
	code, out, _ = runCLI(t, env, "", "--config", cfgPath, "--json", "classroom", "--date", "2026-12-10", "--slots", "0102")
	if code != 4 {
		t.Fatalf("断网时 classroom 应退出 4，实际 %d; out=%s", code, out)
	}
	var errEnv struct {
		OK    bool `json:"ok"`
		Error struct {
			Code int `json:"code"`
		} `json:"error"`
	}
	if err := json.Unmarshal([]byte(out), &errEnv); err != nil {
		t.Fatal(err)
	}
	if errEnv.OK || errEnv.Error.Code != 4001 {
		t.Errorf("断网错误码应为 4001: %+v", errEnv)
	}
}
