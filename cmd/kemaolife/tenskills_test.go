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

	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/tenskills"
)

const (
	cliTSSecretGUID       = "GUID-CLI-STU-SECRET"
	cliTSDetailGUID       = "GUID-CLI-DETAIL-SECRET"
	cliTSSecretName       = "敏感测试学生乙"
	cliTSSecretClass      = "敏感2402班"
	cliTSSecretMajor      = "敏感软件工程专业"
	cliTSSecretTeacher    = "敏感指导老师(T8888)"
	cliTSSessionSecretVal = "SXQN_CLI_SECRET_SESSION"
)

type cliTenSkillsServer struct {
	srv        *httptest.Server
	httpDoer   *cliFakeDoer
	loginCount atomic.Int32
	errorMsg   string
}

func startFakeCLITenSkillsSchool(t *testing.T) *cliTenSkillsServer {
	t.Helper()
	s := &cliTenSkillsServer{}

	mux := http.NewServeMux()
	mux.HandleFunc(tenskills.CASLogoutPath, func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusOK)
	})
	mux.HandleFunc(tenskills.CASLoginPath, func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet {
			_, _ = io.WriteString(w, `<form><input id="__VIEWSTATE" value="vs1"/><input id="__VIEWSTATEGENERATOR" value="vg1"/><input id="__EVENTVALIDATION" value="ev1"/><input name="signupInputUserName"/><input name="signupInputPassword"/></form>`)
			return
		}
		_ = r.ParseForm()
		if r.Form.Get(tenskills.CASFieldUser) != "<学号>" || r.Form.Get(tenskills.CASFieldPass) != "<密码>" {
			_, _ = io.WriteString(w, `<title>统一身份认证平台</title><input name="signupInputUserName"/>`)
			return
		}
		s.loginCount.Add(1)
		http.SetCookie(w, &http.Cookie{Name: tenskills.CASSessionCookie, Value: "cas-ts-1", Path: "/"})
		http.Redirect(w, r, "/cas_server/AicLogin?ticket=ST-TS-CLI", http.StatusFound)
	})
	mux.HandleFunc("/cas_server/AicLogin", func(w http.ResponseWriter, r *http.Request) {
		http.SetCookie(w, &http.Cookie{Name: tenskills.PortalSessionCookie, Value: "portal-ts-1", Path: "/"})
		http.Redirect(w, r, tenskills.PortalHomePath, http.StatusFound)
	})
	mux.HandleFunc(tenskills.PortalHomePath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `<html><body>门户首页</body></html>`)
	})
	mux.HandleFunc("/xsgl/xs/index/ilogin/slogin.aspx", func(w http.ResponseWriter, r *http.Request) {
		_, _ = fmt.Fprintf(w, `<html><head><meta http-equiv="refresh" content="0;URL=%s/SXQN1/api/login/Page_Load?sid=%s&amp;ticket=TK-CLI-1"/></head></html>`,
			s.srv.URL, url.QueryEscape("<学号>"))
	})
	mux.HandleFunc("/SXQN1/api/login/Page_Load", func(w http.ResponseWriter, r *http.Request) {
		http.SetCookie(w, &http.Cookie{Name: tenskills.SessionCookie, Value: cliTSSessionSecretVal, Path: "/"})
		http.Redirect(w, r, "../../studentSide/index.html", http.StatusFound)
	})
	mux.HandleFunc("/SXQN1/studentSide/index.html", func(w http.ResponseWriter, r *http.Request) {
		_, _ = io.WriteString(w, `<html><body>十项全能学生端</body></html>`)
	})
	mux.HandleFunc(tenskills.UserMsgPath, func(w http.ResponseWriter, r *http.Request) {
		if ck, err := r.Cookie(tenskills.SessionCookie); err != nil || ck.Value != cliTSSessionSecretVal {
			w.WriteHeader(http.StatusUnauthorized)
			_, _ = io.WriteString(w, `{"code":"1001","msg":"登录超时"}`)
			return
		}
		_, _ = fmt.Fprintf(w, `{"code":"200","msg":"ok","data":{"id":%q,"cardNum":"<学号>","userName":%q}}`,
			cliTSSecretGUID, cliTSSecretName)
	})
	mux.HandleFunc(tenskills.SchoolReportDetailPath, func(w http.ResponseWriter, r *http.Request) {
		if s.errorMsg != "" {
			_, _ = fmt.Fprintf(w, `{"code":500,"msg":%q}`, s.errorMsg)
			return
		}
		_, _ = fmt.Fprintf(w, `{
			"code": 200,
			"msg": "ok",
			"data": {
				"stuCard": "<学号>",
				"stuName": %q,
				"className": %q,
				"baseScore": 100,
				"totalScore": 148.5,
				"schoolSort": "80/5000",
				"collegeSort": "12/600",
				"njSort": "30/1500",
				"majorSort": "5/120",
				"classSort": "2/40",
				"dy": {"bonus": 36, "deduction": 0, "total": 36, "scoreLine": 32, "warning": "已满足置换学分",
				       "sxqnDetails": [{"type":"德育","boOrde":"加分","name":"志愿服务","activity":"校庆志愿服务","note":"校级","score":4}]},
				"zy": {"bonus": 28, "deduction": 0, "total": 28, "scoreLine": 32, "warning": "距离学分置换要求还差4积分",
				       "sxqnDetails": [{"type":"智育","boOrde":"加分","name":"技能竞赛","activity":"程序设计大赛","note":"省级三等奖","score":8}]},
				"ty": {"bonus": 32, "deduction": 0, "total": 32, "scoreLine": 32, "warning": "已满足置换学分", "sxqnDetails": []},
				"my": {"bonus": 20.5, "deduction": 0, "total": 20.5, "scoreLine": 32, "warning": "距离学分置换要求还差11.5积分", "sxqnDetails": []},
				"ly": {"bonus": 32, "deduction": 0, "total": 32, "scoreLine": 32, "warning": "已满足置换学分", "sxqnDetails": []}
			}
		}`, cliTSSecretName, cliTSSecretClass)
	})
	mux.HandleFunc(tenskills.WarningMsgPath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = fmt.Fprintf(w, `{
			"code": 200,
			"data": {
				"msg": "%s同学，你好。截止<b>2026-12-10</b>，同班级已完成<b>16</b>人（<b>40%%</b>），你现在是大二上学期。<br/>尚未完成的积分：<b>智育</b>还差<b>4</b>分、<b>美育</b>还差<b>11.5</b>分。<br/>尚未修读的必修项目：<b>一本好书</b>。"
			}
		}`, cliTSSecretName)
	})
	mux.HandleFunc(tenskills.BxDetailPath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = fmt.Fprintf(w, `{
			"code": 200,
			"count": 1,
			"data": [
				{
					"id": %q,
					"学号": "<学号>",
					"姓名": %q,
					"学生关键字": %q,
					"专业名称": %q,
					"行政班名称": %q,
					"指导老师": %q,
					"类型": "德育",
					"五育十项": "十项全能一次奉献",
					"活动或比赛": "社区志愿",
					"明细": "一次奉献达标",
					"级别": "校级",
					"获奖奖项": "优秀志愿者",
					"分值": 4,
					"获奖时间": "2026-03-18 09:05:00",
					"数据来源": "系统同步"
				}
			]
		}`, cliTSDetailGUID, cliTSSecretName, cliTSSecretGUID, cliTSSecretMajor, cliTSSecretClass, cliTSSecretTeacher)
	})

	s.srv = httptest.NewServer(mux)
	t.Cleanup(s.srv.Close)
	s.httpDoer = &cliFakeDoer{client: s.srv.Client()}
	return s
}

func TestHelpIncludesTenSkillsAndHelpTenSkills(t *testing.T) {
	code, out, _ := runCLI(t, nil, "", "--help")
	if code != 0 {
		t.Fatalf("exit = %d", code)
	}
	if !strings.Contains(out, "tenskills") || !strings.Contains(out, "tenskills sync") {
		t.Errorf("--help 缺少 tenskills 说明: %q", out)
	}

	code, out, _ = runCLI(t, nil, "", "--json", "help", "tenskills")
	if code != 0 {
		t.Fatalf("help tenskills exit = %d", code)
	}
	if strings.HasPrefix(strings.TrimSpace(out), "{") {
		t.Error("help tenskills 不应进 JSON 信封")
	}
	for _, must := range []string{"--module", "--kind", "tenskills sync", "all", "regular", "required"} {
		if !strings.Contains(out, must) {
			t.Errorf("help tenskills 缺少 %q: %q", must, out)
		}
	}
}

func TestTenSkillsInvalidArgsExit2(t *testing.T) {
	cases := [][]string{
		{"--json", "tenskills", "--unknown"},
		{"--json", "tenskills", "--module"},
		{"--json", "tenskills", "--module="},
		{"--json", "tenskills", "--module", "数学"},
		{"--json", "tenskills", "--kind"},
		{"--json", "tenskills", "--kind="},
		{"--json", "tenskills", "--kind", "other"},
		{"--json", "tenskills", "extra"},
		{"--json", "tenskills", "sync", "extra"},
		{"--json", "tenskills", "sync", "--module", "德育"},
		{"--json", "tenskills", "--", "--unknown"},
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

func TestTenSkillsWithoutConfigOrSnapshotExit3(t *testing.T) {
	for _, args := range [][]string{
		{"--json", "tenskills"},
		{"--json", "tenskills", "sync"},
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

func TestTenSkillsSyncQueryPrivacyAndSessionReuse(t *testing.T) {
	school := startFakeCLITenSkillsSchool(t)
	now := time.Date(2026, 12, 13, 14, 0, 0, 0, time.Local)
	withSessionHook(t, func(rt *session) {
		rt.deps.Clock = fakeCLIClock{now: now}
		rt.deps.HTTP = school.httpDoer
		rt.deps.CASBaseURL = school.srv.URL
	})

	env := newCLIEnv(t)
	cfgPath := filepath.Join(env["XDG_CONFIG_HOME"], "kemaolife", "config.json")
	seedCLIConfig(t, cfgPath)

	// 1. tenskills sync
	code, out, errOut := runCLI(t, env, "", "tenskills", "sync", "--json", "--config", cfgPath)
	if code != 0 {
		t.Fatalf("tenskills sync exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	var syncEnv struct {
		OK       bool                      `json:"ok"`
		SyncedAt string                    `json:"syncedAt"`
		Data     model.TenSkillsSyncResult `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &syncEnv); err != nil {
		t.Fatal(err)
	}
	if !syncEnv.OK || syncEnv.SyncedAt == "" || syncEnv.Data.SyncedAt != syncEnv.SyncedAt ||
		syncEnv.Data.TotalScore != 148.5 || syncEnv.Data.BaseScore != 100 ||
		syncEnv.Data.MetCount != 3 || syncEnv.Data.RegularCount != 2 || syncEnv.Data.RequiredCount != 1 {
		t.Errorf("syncEnv = %+v", syncEnv)
	}

	// 2. tenskills 带筛选查询：应复用 sxqn/session 而不重登 CAS，且信封带 stale:false 与 syncedAt。
	code, out, errOut = runCLI(t, env, "", "tenskills", "--module", "德育", "--kind", "required", "--json", "--config", cfgPath)
	if code != 0 {
		t.Fatalf("tenskills query exit = %d, stderr = %s, out = %s", code, errOut, out)
	}
	if got := school.loginCount.Load(); got != 1 {
		t.Errorf("应复用 sxqn/session 而不重登 CAS, loginCount = %d, want 1", got)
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

	// 隐私红线：学号/密码/GUID/姓名/班级/专业/教师/Session Cookie 绝不出现在 stdout。
	for _, secret := range []string{
		"<学号>", "<密码>",
		cliTSSecretGUID, cliTSDetailGUID, cliTSSecretName,
		cliTSSecretClass, cliTSSecretMajor, cliTSSecretTeacher, cliTSSessionSecretVal,
	} {
		if strings.Contains(out, secret) {
			t.Errorf("tenskills stdout 泄露敏感字段 %q: %s", secret, out)
		}
	}

	var reportEnv struct {
		OK   bool                  `json:"ok"`
		Data model.TenSkillsReport `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &reportEnv); err != nil {
		t.Fatal(err)
	}
	if reportEnv.Data.ModuleFilter != "德育" || reportEnv.Data.KindFilter != "required" ||
		reportEnv.Data.RegularCount != 0 || reportEnv.Data.RequiredCount != 1 ||
		len(reportEnv.Data.Items) != 1 || reportEnv.Data.Items[0].Name != "一次奉献达标" {
		t.Errorf("filtered report = %+v", reportEnv.Data)
	}
	// 全量总览不受筛选影响。
	if reportEnv.Data.Summary.TotalScore != 148.5 || reportEnv.Data.Summary.MetCount != 3 ||
		len(reportEnv.Data.Summary.Modules) != 5 {
		t.Errorf("summary = %+v", reportEnv.Data.Summary)
	}

	// 3. tenskills sync 人类可读输出。
	code, out, _ = runCLI(t, env, "", "--config", cfgPath, "tenskills", "sync")
	if code != 0 {
		t.Fatalf("tenskills sync plain exit = %d, out = %s", code, out)
	}
	if !strings.Contains(out, "同步完成：") || !strings.Contains(out, "总分 148.5") || !strings.Contains(out, "达标 3/5 项") {
		t.Errorf("tenskills sync plain = %q", out)
	}
}

func TestTenSkillsRefreshFailureFallsBackToStaleAndPlainOutput(t *testing.T) {
	school := startFakeCLITenSkillsSchool(t)
	syncTime := time.Date(2026, 12, 12, 11, 0, 0, 0, time.Local)
	queryTime := time.Date(2026, 12, 13, 15, 0, 0, 0, time.Local)
	currentNow := syncTime

	var useFailingHTTP atomic.Bool
	withSessionHook(t, func(rt *session) {
		rt.deps.Clock = fakeCLIClock{now: currentNow}
		if useFailingHTTP.Load() {
			rt.deps.HTTP = failingCLIDoer{}
		} else {
			rt.deps.HTTP = school.httpDoer
		}
		rt.deps.CASBaseURL = school.srv.URL
	})

	env := newCLIEnv(t)
	cfgPath := filepath.Join(env["XDG_CONFIG_HOME"], "kemaolife", "config.json")
	seedCLIConfig(t, cfgPath)

	if code, _, errOut := runCLI(t, env, "", "--config", cfgPath, "tenskills", "sync"); code != 0 {
		t.Fatalf("seed sync exit = %d, stderr = %s", code, errOut)
	}

	// 断网后查询：RefreshFirst 回落旧快照，退出码 0，JSON 标 stale:true + 旧 syncedAt。
	currentNow = queryTime
	useFailingHTTP.Store(true)

	code, out, _ := runCLI(t, env, "", "--config", cfgPath, "--json", "tenskills")
	if code != 0 {
		t.Fatalf("断网回落 exit = %d, want 0; out=%s", code, out)
	}
	var respEnv struct {
		OK       bool                  `json:"ok"`
		Stale    bool                  `json:"stale"`
		SyncedAt string                `json:"syncedAt"`
		Data     model.TenSkillsReport `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &respEnv); err != nil {
		t.Fatal(err)
	}
	wantSynced := syncTime.Format(time.RFC3339)
	if !respEnv.OK || !respEnv.Stale || respEnv.SyncedAt != wantSynced || len(respEnv.Data.Items) != 3 {
		t.Errorf("回落信封异常: ok=%v stale=%v syncedAt=%q (want %q) items=%d",
			respEnv.OK, respEnv.Stale, respEnv.SyncedAt, wantSynced, len(respEnv.Data.Items))
	}

	// 人类可读输出：离线提示 + 总分/基础分/达标 + 五级排名 + 五育进度表 + 预警 + 明细。
	code, out, _ = runCLI(t, env, "", "--config", cfgPath, "tenskills")
	if code != 0 {
		t.Fatalf("plain fallback exit = %d, out=%s", code, out)
	}
	for _, must := range []string{
		"刷新失败，以下为旧快照（同步时间：" + wantSynced + "）",
		"十项全能总览：总分 148.5  基础分 100  达标 3/5 项",
		"五级排名：全校 80/5000  学院 12/600  年级 30/1500  专业 5/120  班级 2/40",
		"模块", "当前分", "达标线", "加分", "扣分", "状态",
		"德育", "智育", "体育", "美育", "劳育",
		"预警提醒（截至 2026-12-10 · 大二上学期 · 同班已完成 16 人（40%））",
		"缺分模块：智育还差4分、美育还差11.5分",
		"未修必修：一本好书",
		"类别", "项目名称", "活动/说明", "分值", "获得时间",
		"志愿服务", "技能竞赛", "一次奉献达标",
	} {
		if !strings.Contains(out, must) {
			t.Errorf("人类可读输出缺少 %q:\n%s", must, out)
		}
	}
	for _, secret := range []string{cliTSSecretName, cliTSSecretGUID, cliTSSecretClass, cliTSSecretMajor, cliTSSecretTeacher} {
		if strings.Contains(out, secret) {
			t.Errorf("人类可读输出泄露隐私 %q:\n%s", secret, out)
		}
	}

	// tenskills sync 断网不得回落，必须以 4001（退出码 4）报错。
	code, out, _ = runCLI(t, env, "", "--config", cfgPath, "--json", "tenskills", "sync")
	if code != 4 {
		t.Errorf("tenskills sync 断网 exit = %d, want 4; out=%s", code, out)
	}
}

func TestTenSkillsUpstreamErrorSanitizedExit1(t *testing.T) {
	school := startFakeCLITenSkillsSchool(t)
	school.errorMsg = "学生<敏感姓名>(<敏感学号>)档案异常"
	withSessionHook(t, func(rt *session) {
		rt.deps.Clock = fakeCLIClock{now: time.Date(2026, 12, 13, 14, 0, 0, 0, time.Local)}
		rt.deps.HTTP = school.httpDoer
		rt.deps.CASBaseURL = school.srv.URL
	})

	tmp := t.TempDir()
	cfgPath := filepath.Join(tmp, "cfg", "config.json")
	seedCLIConfig(t, cfgPath)

	code, out, _ := runCLI(t, nil, "", "--config", cfgPath, "--json", "tenskills")
	if code != 1 {
		t.Fatalf("exit = %d, want 1; out=%s", code, out)
	}
	if strings.Contains(out, "敏感姓名") || strings.Contains(out, "敏感学号") {
		t.Errorf("错误输出泄露了上游敏感 msg: %s", out)
	}
}

func TestRenderTenSkillsEmptyPlain(t *testing.T) {
	out := renderTenSkills(model.TenSkillsReport{
		ModuleFilter: "体育",
		KindFilter:   "required",
		Summary: model.TenSkillsSummary{
			BaseScore:   100,
			TotalScore:  132,
			MetCount:    5,
			ModuleCount: 5,
		},
	}, false, "2026-12-13T14:00:00+08:00")
	if !strings.Contains(out, "暂无符合条件的十项全能记录") || !strings.Contains(out, "筛选结果（模块 体育，类别 必修项目）") {
		t.Errorf("空结果渲染不对:\n%s", out)
	}
}
