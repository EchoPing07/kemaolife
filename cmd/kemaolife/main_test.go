package main

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/platform"
)

// runCLI 在隔离的目录里跑一次 CLI，返回退出码与 stdout/stderr。
func runCLI(t *testing.T, env map[string]string, stdinData string, args ...string) (int, string, string) {
	t.Helper()

	tmp := t.TempDir()
	envSet(t, "HOME", tmp)
	envSet(t, "XDG_CONFIG_HOME", filepath.Join(tmp, "config"))
	envSet(t, "XDG_CACHE_HOME", filepath.Join(tmp, "cache"))
	for k, v := range env {
		envSet(t, k, v)
	}

	var out, errOut bytes.Buffer
	oldStdout, oldStderr, oldStdin := stdout, stderr, stdin
	stdout, stderr = &out, &errOut
	if stdinData != "" {
		stdin = strings.NewReader(stdinData)
	} else {
		stdin = strings.NewReader("")
	}
	defer func() { stdout, stderr, stdin = oldStdout, oldStderr, oldStdin }()

	code := run(args)
	return code, out.String(), errOut.String()
}

func envSet(t *testing.T, key, value string) {
	t.Helper()
	old, had := os.LookupEnv(key)
	if err := os.Setenv(key, value); err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() {
		if had {
			os.Setenv(key, old)
			return
		}
		os.Unsetenv(key)
	})
}

func TestVersionPlain(t *testing.T) {
	code, out, _ := runCLI(t, nil, "", "--version")
	if code != 0 {
		t.Errorf("exit = %d, want 0", code)
	}
	if !strings.Contains(out, version) {
		t.Errorf("stdout = %q", out)
	}
}

func TestVersionJSON(t *testing.T) {
	code, out, _ := runCLI(t, nil, "", "--version", "--json")
	if code != 0 {
		t.Fatalf("exit = %d", code)
	}
	var env struct {
		OK   bool `json:"ok"`
		Data struct {
			Version string `json:"version"`
			Commit  string `json:"commit"`
		} `json:"data"`
		TS string `json:"ts"`
	}
	if err := json.Unmarshal([]byte(out), &env); err != nil {
		t.Fatalf("stdout 不是合法 JSON: %v\n%s", err, out)
	}
	if !env.OK || env.Data.Version != version || env.TS == "" {
		t.Errorf("信封 = %+v", env)
	}
}

// 课表查询信封必须恒带 stale 键；刷新成功时为 false，不能因 omitempty 被省略。
func TestEnvelopeAlwaysHasStale(t *testing.T) {
	env := model.Envelope{OK: true, Data: map[string]any{}, TS: "2026-11-06T00:00:00+08:00", Stale: model.BoolPtr(false)}
	var buf bytes.Buffer
	writeJSON(&buf, env)
	var got map[string]any
	if err := json.Unmarshal(buf.Bytes(), &got); err != nil {
		t.Fatal(err)
	}
	v, ok := got["stale"]
	if !ok || v != false {
		t.Errorf("stale = %v, present = %v", v, ok)
	}
}

func TestHelpDoesNotUseEnvelope(t *testing.T) {
	code, out, _ := runCLI(t, nil, "", "--json", "--help")
	if code != 0 {
		t.Errorf("exit = %d", code)
	}
	if strings.HasPrefix(strings.TrimSpace(out), "{") {
		t.Error("--help 输出纯文本，不应进 JSON 信封")
	}
	if !strings.Contains(out, "timetable") {
		t.Errorf("帮助内容缺失: %q", out)
	}
}

func TestUnknownCommandExit2(t *testing.T) {
	code, out, _ := runCLI(t, nil, "", "--json", "nope")
	if code != 2 {
		t.Errorf("exit = %d, want 2（参数错误）", code)
	}
	var env struct {
		OK    bool `json:"ok"`
		Error struct {
			Code    int    `json:"code"`
			Message string `json:"message"`
		} `json:"error"`
	}
	if err := json.Unmarshal([]byte(out), &env); err != nil {
		t.Fatalf("stdout 不是合法 JSON: %v", err)
	}
	if env.OK || env.Error.Code != 2001 {
		t.Errorf("信封 = %+v", env)
	}
}

func TestUnknownFlagExit2(t *testing.T) {
	code, _, errOut := runCLI(t, nil, "", "--nope")
	if code != 2 {
		t.Errorf("exit = %d, want 2", code)
	}
	if !strings.Contains(errOut, "未知参数") {
		t.Errorf("stderr = %q", errOut)
	}
}

// 课表查询在「无凭据 + 无快照」时必须退出码 3（docs/contract.md §4：
// 无旧快照可回落时才失败）。
func TestTimetableWithoutSnapshotExit3(t *testing.T) {
	code, out, _ := runCLI(t, nil, "", "--json", "timetable")
	if code != 3 {
		t.Errorf("exit = %d, want 3", code)
	}
	var env struct {
		OK    bool `json:"ok"`
		Error struct {
			Code int `json:"code"`
		} `json:"error"`
	}
	if err := json.Unmarshal([]byte(out), &env); err != nil {
		t.Fatalf("stdout 不是合法 JSON: %v", err)
	}
	// 没配账号且无快照时，最贴近原因是「凭据缺失」（3001），
	// 而不是「快照缺失」（3003）—— 后者是刷新失败后的次生结果。
	if env.Error.Code != 3001 && env.Error.Code != 3003 {
		t.Errorf("code = %d, want 3001 或 3003", env.Error.Code)
	}
}

func TestTimetableBadDateExit2(t *testing.T) {
	code, _, errOut := runCLI(t, nil, "", "timetable", "date", "2026/11/05")
	if code != 2 {
		t.Errorf("exit = %d, want 2", code)
	}
	if !strings.Contains(errOut, "日期") {
		t.Errorf("stderr = %q", errOut)
	}
}

func TestTimetableBadWeekExit2(t *testing.T) {
	for _, w := range []string{"0", "-1", "abc"} {
		code, _, _ := runCLI(t, nil, "", "timetable", "week", w)
		if code != 2 {
			t.Errorf("week %q exit = %d, want 2", w, code)
		}
	}
}

func TestElectricityBadMonthExit2(t *testing.T) {
	code, _, _ := runCLI(t, nil, "", "electricity", "--month", "2026-13")
	// 缺凭据会先于月份校验触发 3001？不会：月份先校验。
	if code != 2 {
		t.Errorf("exit = %d, want 2", code)
	}
}

func TestElectricityTodayExtraArgExit2(t *testing.T) {
	code, _, _ := runCLI(t, nil, "", "electricity", "today", "extra")
	if code != 2 {
		t.Errorf("exit = %d, want 2", code)
	}
}

func TestRenderElectricityIncludesTodayUse(t *testing.T) {
	today := 3.25
	got := renderElectricity(model.ElectricityReport{
		Status: model.ElectricityStatus{
			Balance:     40.5,
			Unit:        "度",
			CollectedAt: "2026-12-19T19:45:08+08:00",
			TodayUse:    &today,
		},
		Usage: &model.ElectricityUsage{YearMonth: "2026-12", DataUntil: "2026-12-18"},
	})
	if !strings.Contains(got, "今日已用") || !strings.Contains(got, "3.25 度（未结束）") {
		t.Errorf("renderElectricity 应展示今日已用:\n%s", got)
	}
	todayOut := renderElectricityToday(model.ElectricityToday{
		TodayUse:    3.25,
		Unit:        "度",
		CollectedAt: "2026-12-19T19:45:08+08:00",
	})
	if !strings.Contains(todayOut, "今日已用") || !strings.Contains(todayOut, "3.25 度（未结束）") || !strings.Contains(todayOut, "数据截至") {
		t.Errorf("renderElectricityToday 应展示今日已用与数据截至:\n%s", todayOut)
	}
}

func TestConfigShowMasksSecrets(t *testing.T) {
	code, out, _ := runCLI(t, nil, "", "--json", "config", "show")
	if code != 0 {
		t.Fatalf("exit = %d, want 0（缺配置不是错误）", code)
	}
	if strings.Contains(out, "<学号>") {
		t.Error("输出不得出现真实学号")
	}
	var env struct {
		Data struct {
			StudentID                string `json:"studentId"`
			EduPassword              string `json:"eduPassword"`
			CustomerCode             string `json:"customerCode"`
			ElectricityProvider      string `json:"electricityProvider"`
			ElectricityAccountSource string `json:"electricityAccountSource"`
			ElectricityRoom          string `json:"electricityRoom"`
		} `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &env); err != nil {
		t.Fatalf("stdout 不是合法 JSON: %v", err)
	}
	if env.Data.StudentID != "****" || env.Data.EduPassword != "****" {
		t.Errorf("学号与密码必须恒脱敏: %+v", env.Data)
	}
	if env.Data.CustomerCode != "****" {
		t.Errorf("学校代码也必须脱敏: %q", env.Data.CustomerCode)
	}
	if env.Data.ElectricityProvider != model.ElectricityProviderWanxiao {
		t.Errorf("electricityProvider = %q, want wanxiao", env.Data.ElectricityProvider)
	}
	if env.Data.ElectricityAccountSource != "inherit" {
		t.Errorf("electricityAccountSource = %q, want inherit", env.Data.ElectricityAccountSource)
	}
	if env.Data.ElectricityRoom != "****" {
		t.Errorf("宿舍房间号必须恒脱敏: %q", env.Data.ElectricityRoom)
	}
}

func TestConfigInitFromStdin(t *testing.T) {
	// 管道喂入学号与密码；密码绝不进命令行参数。
	code, out, errOut := runCLI(t, nil, "<学号>\n<密码>\n", "--json", "config", "init")
	if code != 0 {
		t.Fatalf("exit = %d, stderr = %s", code, errOut)
	}
	if strings.Contains(out, "<密码>") {
		t.Error("输出不得回显密码")
	}
	var env struct {
		OK   bool `json:"ok"`
		Data struct {
			StudentID   string `json:"studentId"`
			EduPassword string `json:"eduPassword"`
			ConfigPath  string `json:"configPath"`
		} `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &env); err != nil {
		t.Fatalf("stdout 不是合法 JSON: %v", err)
	}
	if !env.OK || env.Data.StudentID != "****" {
		t.Errorf("信封 = %+v", env)
	}

	// 配置文件权限必须是 0600（P5）。
	// Windows 不遵守 POSIX 权限位（OpenFile 的 perm 会被忽略），该断言只在
	// 非 Windows 的 POSIX 平台（linux / darwin）有效，那里由 platform 层的 chmod 强制。
	info, err := os.Stat(env.Data.ConfigPath)
	if err != nil {
		t.Fatalf("配置文件不存在: %v", err)
	}
	if runtime.GOOS != "windows" {
		if perm := info.Mode().Perm(); perm != 0o600 {
			t.Errorf("配置权限 = %04o, want 0600", perm)
		}
	}
}

func TestConfigSetCustomerCode(t *testing.T) {
	tmp := t.TempDir()
	envSet(t, "HOME", tmp)
	envSet(t, "XDG_CONFIG_HOME", filepath.Join(tmp, "config"))
	envSet(t, "XDG_CACHE_HOME", filepath.Join(tmp, "cache"))

	var out bytes.Buffer
	oldStdout, oldStdin := stdout, stdin
	stdout, stdin = &out, strings.NewReader("<学号>\n<密码>\n")
	defer func() { stdout, stdin = oldStdout, oldStdin }()

	if code := run([]string{"--json", "config", "init"}); code != 0 {
		t.Fatalf("config init exit = %d", code)
	}
	out.Reset()

	if code := run([]string{"--json", "config", "set", "customercode", "<自定义学校代码>"}); code != 0 {
		t.Fatalf("config set exit = %d", code)
	}
	if strings.Contains(out.String(), "<自定义学校代码>") {
		t.Error("set 不得回显学校代码取值")
	}

	out.Reset()
	if code := run([]string{"--json", "config", "show"}); code != 0 {
		t.Fatalf("config show exit = %d", code)
	}
	var env struct {
		Data struct {
			CustomerCodeSource string `json:"customerCodeSource"`
		} `json:"data"`
	}
	if err := json.Unmarshal(out.Bytes(), &env); err != nil {
		t.Fatal(err)
	}
	if env.Data.CustomerCodeSource != "custom" {
		t.Errorf("source = %q, want custom", env.Data.CustomerCodeSource)
	}
}

func TestConfigSetUnknownFieldExit2(t *testing.T) {
	code, _, _ := runCLI(t, nil, "", "config", "set", "password", "x")
	if code != 2 {
		t.Errorf("exit = %d, want 2", code)
	}
}

// 全局参数写在子命令之后也要生效（agent 习惯），含带值参数。
func TestTrailingGlobalFlags(t *testing.T) {
	code, out, _ := runCLI(t, nil, "", "config", "show", "--json")
	if code != 0 {
		t.Fatalf("exit = %d", code)
	}
	if !strings.HasPrefix(strings.TrimSpace(out), "{") {
		t.Errorf("尾部 --json 未生效: %q", out)
	}

	tmp := t.TempDir()
	custom := filepath.Join(tmp, "custom", "config.json")
	code, out, _ = runCLI(t, nil, "", "config", "show", "--json", "--config", custom)
	if code != 0 {
		t.Fatalf("exit = %d", code)
	}
	var env struct {
		Data struct {
			ConfigPath string `json:"configPath"`
		} `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &env); err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(env.Data.ConfigPath, "custom") {
		t.Errorf("尾部 --config 未生效: %q", env.Data.ConfigPath)
	}

	code, out, _ = runCLI(t, nil, "", "config", "show", "-v")
	if code != 0 {
		t.Fatalf("尾部 -v exit = %d", code)
	}
	if !strings.Contains(out, version) {
		t.Errorf("尾部 -v 应输出版本: %q", out)
	}

	code, out, _ = runCLI(t, nil, "", "config", "show", "--version")
	if code != 0 {
		t.Fatalf("尾部 --version exit = %d", code)
	}
	if !strings.Contains(out, version) {
		t.Errorf("尾部 --version 应输出版本: %q", out)
	}

	code, _, _ = runCLI(t, nil, "", "timetable", "--", "today", "--json")
	if code != 0 && code != 3 && code != 4 {
		t.Errorf("尾部 -- 终止符应按子命令参数处理, exit = %d", code)
	}
}

// --verbose 只写 stderr，不污染 stdout 信封，且不含个人信息。
func TestVerboseWritesDiagnosticsToStderr(t *testing.T) {
	code, out, errOut := runCLI(t, nil, "", "--json", "--verbose", "config", "show")
	if code != 0 {
		t.Fatalf("exit = %d", code)
	}
	if !strings.HasPrefix(strings.TrimSpace(out), "{") {
		t.Errorf("stdout 必须只有信封: %q", out)
	}
	if !strings.Contains(errOut, "诊断") {
		t.Errorf("stderr 缺少诊断: %q", errOut)
	}
}

// 学校代码内置默认值为 3126（学校事实），config show 恒脱敏但标注来源。
func TestDefaultCustomerCode(t *testing.T) {
	if defaultCustomerCode != "3126" {
		t.Fatalf("defaultCustomerCode = %q", defaultCustomerCode)
	}
	code, out, _ := runCLI(t, nil, "", "--json", "config", "show")
	if code != 0 {
		t.Fatalf("exit = %d", code)
	}
	var env struct {
		Data struct {
			CustomerCode       string `json:"customerCode"`
			CustomerCodeSource string `json:"customerCodeSource"`
		} `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &env); err != nil {
		t.Fatal(err)
	}
	if env.Data.CustomerCode != "****" || env.Data.CustomerCodeSource != "default" {
		t.Errorf("data = %+v", env.Data)
	}
}

func TestTableRenderingAligned(t *testing.T) {
	out := renderTable([]string{"项", "值"}, [][]string{
		{"学号", "****"},
		{"配置文件", "/home/u/.config/kemaolife/config.json"},
	})
	lines := strings.Split(strings.TrimRight(out, "\n"), "\n")
	if len(lines) != 4 {
		t.Fatalf("行数 = %d: %q", len(lines), out)
	}
	if !strings.Contains(out, "学号") || !strings.Contains(out, "****") {
		t.Errorf("表格内容缺失: %q", out)
	}
}

type cliFixedClock struct{ t time.Time }

func (c cliFixedClock) Now() time.Time { return c.t }

type cliNoRedirectDoer struct{ client *http.Client }

func (d cliNoRedirectDoer) Do(req *http.Request) (*http.Response, error) {
	return d.client.Do(req)
}

func (d cliNoRedirectDoer) DoNoRedirect(req *http.Request) (*http.Response, error) {
	cp := *d.client
	cp.CheckRedirect = func(*http.Request, []*http.Request) error {
		return http.ErrUseLastResponse
	}
	return cp.Do(req)
}

func newIsolatedCLISession(t *testing.T) (*session, string) {
	t.Helper()
	tmp := t.TempDir()
	cacheDir := filepath.Join(tmp, "cache")
	configPath := filepath.Join(tmp, "config", "config.json")
	store, err := platform.NewFileStore(cacheDir)
	if err != nil {
		t.Fatal(err)
	}
	configStore, err := platform.NewSingleFileStore(configPath, app.ConfigStoreKey)
	if err != nil {
		t.Fatal(err)
	}
	rt := &session{
		deps: app.Deps{
			Clock:               cliFixedClock{t: time.Date(2026, 12, 22, 20, 15, 0, 0, time.Local)},
			Store:               store,
			ConfigStore:         configStore,
			DefaultCustomerCode: defaultCustomerCode,
		},
		configPath: configPath,
		cacheDir:   cacheDir,
	}
	return rt, tmp
}

func runWithSession(t *testing.T, rt *session, stdinData string, args ...string) (int, string, string) {
	t.Helper()
	var out, errOut bytes.Buffer
	oldStdout, oldStderr, oldStdin, oldNewSession := stdout, stderr, stdin, newSession
	stdout, stderr, stdin = &out, &errOut, strings.NewReader(stdinData)
	newSession = func(options) (*session, error) { return rt, nil }
	defer func() { stdout, stderr, stdin, newSession = oldStdout, oldStderr, oldStdin, oldNewSession }()
	code := run(args)
	return code, out.String(), errOut.String()
}

func seedQydkczSession(t *testing.T, store core.KVStore) {
	t.Helper()
	if err := store.Put(app.QydkczSessionKey, []byte(`{"version":1,"ticket":"old-ticket"}`)); err != nil {
		t.Fatal(err)
	}
}

func assertQydkczSessionCleared(t *testing.T, store core.KVStore) {
	t.Helper()
	_, err := store.Get(app.QydkczSessionKey)
	if !errors.Is(err, core.ErrKeyNotFound) {
		t.Errorf("期望 %s 被清理，实际 err = %v", app.QydkczSessionKey, err)
	}
}

func TestNewRuntimeInjectsDualStackHTTP(t *testing.T) {
	tmp := t.TempDir()
	envSet(t, "HOME", tmp)
	envSet(t, "XDG_CONFIG_HOME", filepath.Join(tmp, "config"))
	envSet(t, "XDG_CACHE_HOME", filepath.Join(tmp, "cache"))

	rt, err := newRuntime(options{timeout: 15 * time.Second})
	if err != nil {
		t.Fatalf("newRuntime: %v", err)
	}
	if rt.deps.DualStackHTTP == nil {
		t.Fatal("newRuntime 必须注入 DualStackHTTP")
	}
}

func TestConfigSetElectricityProviderAndClearsSession(t *testing.T) {
	rt, _ := newIsolatedCLISession(t)

	for _, bad := range [][]string{
		{"--json", "config", "set", "electricity-provider"},
		{"--json", "config", "set", "electricity-provider", "invalid"},
	} {
		code, out, _ := runWithSession(t, rt, "", bad...)
		if code != 2 {
			t.Errorf("%v exit = %d, want 2 (out=%s)", bad, code, out)
		}
		var env struct {
			Error struct {
				Code model.ErrorCode `json:"code"`
			} `json:"error"`
		}
		if err := json.Unmarshal([]byte(out), &env); err != nil {
			t.Fatalf("bad json: %v (%s)", err, out)
		}
		if env.Error.Code != model.CodeInvalidArgument {
			t.Errorf("code = %d, want %d", env.Error.Code, model.CodeInvalidArgument)
		}
	}

	seedQydkczSession(t, rt.deps.Store)
	code, out, errOut := runWithSession(t, rt, "", "--json", "config", "set", "electricity-provider", "QYDKCZ")
	if code != 0 {
		t.Fatalf("exit = %d, stderr = %s", code, errOut)
	}
	var env struct {
		OK   bool `json:"ok"`
		Data struct {
			ElectricityProvider string `json:"electricityProvider"`
		} `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &env); err != nil {
		t.Fatal(err)
	}
	if !env.OK || env.Data.ElectricityProvider != model.ElectricityProviderQydkcz {
		t.Errorf("env = %+v", env)
	}
	assertQydkczSessionCleared(t, rt.deps.Store)

	code, out, _ = runWithSession(t, rt, "", "--json", "config", "show")
	if code != 0 {
		t.Fatalf("config show exit = %d", code)
	}
	if !strings.Contains(out, `"electricityProvider":"qydkcz"`) {
		t.Errorf("config show = %s", out)
	}
}

func TestConfigSetElectricityRoomMasksValue(t *testing.T) {
	rt, _ := newIsolatedCLISession(t)

	for _, bad := range [][]string{
		{"--json", "config", "set", "electricity-room"},
		{"--json", "config", "set", "electricity-room", "   "},
	} {
		code, out, _ := runWithSession(t, rt, "", bad...)
		if code != 2 {
			t.Errorf("%v exit = %d, want 2 (out=%s)", bad, code, out)
		}
	}

	code, out, errOut := runWithSession(t, rt, "", "--json", "config", "set", "electricity-room", "<楼栋>-<房间>")
	if code != 0 {
		t.Fatalf("exit = %d, stderr = %s", code, errOut)
	}
	if strings.Contains(out, "<楼栋>-<房间>") {
		t.Errorf("config set electricity-room 不得回显房间号: %s", out)
	}
	var env struct {
		OK   bool `json:"ok"`
		Data struct {
			ElectricityRoom string `json:"electricityRoom"`
		} `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &env); err != nil {
		t.Fatal(err)
	}
	if !env.OK || env.Data.ElectricityRoom != "****" {
		t.Errorf("env = %+v", env)
	}

	code, out, _ = runWithSession(t, rt, "", "config", "set", "electricity-room", "<楼栋>-<房间>")
	if code != 0 || strings.Contains(out, "<楼栋>-<房间>") || !strings.Contains(out, "****") {
		t.Errorf("纯文本输出必须脱敏房间号: code=%d out=%q", code, out)
	}

	code, out, _ = runWithSession(t, rt, "", "--json", "config", "show")
	if code != 0 || strings.Contains(out, "<楼栋>-<房间>") || !strings.Contains(out, `"electricityRoom":"****"`) {
		t.Errorf("config show 必须脱敏房间号: code=%d out=%s", code, out)
	}

	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		t.Fatal(err)
	}
	if cfg.ElectricityRoom != "<楼栋>-<房间>" {
		t.Errorf("持久化房间号 = %q, want <楼栋>-<房间>", cfg.ElectricityRoom)
	}
}

func TestConfigSetElectricityAccountAndClearsSession(t *testing.T) {
	rt, _ := newIsolatedCLISession(t)

	// 严禁经命令行传入账号或密码。
	code, out, _ := runWithSession(t, rt, "", "--json", "config", "set", "electricity-account", "<学号>", "<密码>")
	if code != 2 {
		t.Fatalf("命令行传参应返回 2, got %d (%s)", code, out)
	}

	// qydkcz 模式下独立电费密码不能为空。
	if err := app.SaveConfig(rt.deps, model.Config{ElectricityProvider: model.ElectricityProviderQydkcz}); err != nil {
		t.Fatal(err)
	}
	code, out, _ = runWithSession(t, rt, "<独立学号>\n\n", "--json", "config", "set", "electricity-account")
	if code != 2 {
		t.Fatalf("qydkcz 空密码应返回 2, got %d (%s)", code, out)
	}

	// 交互录入独立电费账号与密码，并清理旧会话。
	seedQydkczSession(t, rt.deps.Store)
	code, out, errOut := runWithSession(t, rt, "<独立学号>\n<独立密码>\n", "--json", "config", "set", "electricity-account")
	if code != 0 {
		t.Fatalf("exit = %d, stderr = %s", code, errOut)
	}
	if strings.Contains(out, "<独立学号>") || strings.Contains(out, "<独立密码>") {
		t.Errorf("输出不得回显独立电费凭据: %s", out)
	}
	if !strings.Contains(out, `"electricityAccountSource":"custom"`) {
		t.Errorf("stdout = %s", out)
	}
	assertQydkczSessionCleared(t, rt.deps.Store)

	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		t.Fatal(err)
	}
	if !cfg.ElectricitySeparateAuth || cfg.ElectricityStudentID != "<独立学号>" || cfg.ElectricityPassword != "<独立密码>" {
		t.Errorf("cfg = %+v", cfg)
	}

	// config show 展示 custom 且不泄漏明文。
	code, out, _ = runWithSession(t, rt, "", "--json", "config", "show")
	if code != 0 || !strings.Contains(out, `"electricityAccountSource":"custom"`) || strings.Contains(out, "<独立学号>") || strings.Contains(out, "<独立密码>") {
		t.Errorf("config show = %s (code=%d)", out, code)
	}

	// 直接留空恢复继承教务账号与密码，并清理旧会话。
	seedQydkczSession(t, rt.deps.Store)
	code, out, errOut = runWithSession(t, rt, "\n", "--json", "config", "set", "electricity-account")
	if code != 0 {
		t.Fatalf("恢复继承 exit = %d, stderr = %s", code, errOut)
	}
	if !strings.Contains(out, `"electricityAccountSource":"inherit"`) {
		t.Errorf("stdout = %s", out)
	}
	assertQydkczSessionCleared(t, rt.deps.Store)

	cfg, err = app.LoadConfig(rt.deps)
	if err != nil {
		t.Fatal(err)
	}
	if cfg.ElectricitySeparateAuth || cfg.ElectricityStudentID != "" || cfg.ElectricityPassword != "" {
		t.Errorf("恢复继承后应清空独立凭据: %+v", cfg)
	}
}

func TestConfigInitClearsElectricitySession(t *testing.T) {
	rt, _ := newIsolatedCLISession(t)
	seedQydkczSession(t, rt.deps.Store)

	code, _, errOut := runWithSession(t, rt, "<学号>\n<密码>\n", "--json", "config", "init")
	if code != 0 {
		t.Fatalf("config init exit = %d, stderr = %s", code, errOut)
	}
	assertQydkczSessionCleared(t, rt.deps.Store)
}

func TestRenderElectricityQydkczAndNilUsage(t *testing.T) {
	withStatus := renderElectricity(model.ElectricityReport{
		Status: model.ElectricityStatus{
			Provider:    model.ElectricityProviderQydkcz,
			RoomName:    "<楼栋>-<房间>",
			Balance:     58.75,
			Unit:        "度",
			MeterStatus: "合闸",
			CollectedAt: "2026-12-22T20:15:00+08:00",
		},
		Usage: nil,
	})
	for _, want := range []string{"剩余电量", "58.75 度", "宿舍", "<楼栋>-<房间>", "电表状态", "合闸", "查询时间", "2026-12-22T20:15:00+08:00"} {
		if !strings.Contains(withStatus, want) {
			t.Errorf("缺少 %q:\n%s", want, withStatus)
		}
	}
	for _, forbid := range []string{"今日已用", "近 7 日均量", "预计可用", "每日用量", "数据截至", "1 天延迟"} {
		if strings.Contains(withStatus, forbid) {
			t.Errorf("qydkcz 不得包含 %q:\n%s", forbid, withStatus)
		}
	}

	withoutStatus := renderElectricity(model.ElectricityReport{
		Status: model.ElectricityStatus{
			Balance:     12.34,
			Unit:        "度",
			CollectedAt: "2026-12-22T20:15:00+08:00",
		},
		Usage: nil,
	})
	if strings.Contains(withoutStatus, "电表状态") {
		t.Errorf("电表状态为空时不应渲染该行:\n%s", withoutStatus)
	}
	if !strings.Contains(withoutStatus, "查询时间") || strings.Contains(withoutStatus, "数据截至") {
		t.Errorf("usage 为 nil 时应输出查询时间而非数据截至:\n%s", withoutStatus)
	}
}

func TestElectricityQydkczQueryJSONAndPlain(t *testing.T) {
	var srvURL string
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/rump_frontend/login/":
			http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: "init-ticket", Path: "/"})
			fmt.Fprintf(w, `<html><body><a href="%s/webvpn/cas/login" id="url">go</a></body></html>`, srvURL)
		case "/webvpn/cas/login":
			if r.Method == http.MethodGet {
				w.Header()["Content-Encoding"] = []string{""}
				fmt.Fprint(w, `<form action="/webvpn/cas/login" method="post"><input type="text" name="signupInputUserName"/><input type="password" name="signupInputPassword"/></form>`)
				return
			}
			http.Redirect(w, r, "/rump_frontend/loginFromCas/?ticket=ST-1", http.StatusFound)
		case "/rump_frontend/loginFromCas/":
			http.SetCookie(w, &http.Cookie{Name: "my_client_ticket", Value: "authed-ticket", Path: "/"})
			http.Redirect(w, r, "/kddz/wechat/accredit/electricmeter", http.StatusFound)
		case "/kddz/electricmeterpost/index":
			w.Header().Set("Content-Type", "application/json")
			fmt.Fprint(w, `{"code":0,"data":{"wechatId":"QUFBQUFBQUFBQUFBQUFBQQ=="}}`)
		case "/kddz/electricmeterpost/electricMeterQuery":
			w.Header().Set("Content-Type", "application/json")
			fmt.Fprint(w, `{"msg":"ok","code":0,"data":{"querycode":"1","shengyu":"58.75","zhuangtai":"合闸","leiji":"999.0"}}`)
		default:
			http.NotFound(w, r)
		}
	}))
	defer srv.Close()
	srvURL = srv.URL

	rt, _ := newIsolatedCLISession(t)
	rt.deps.DualStackHTTP = cliNoRedirectDoer{client: srv.Client()}
	rt.deps.QydkczBaseURL = srv.URL
	if err := app.SaveConfig(rt.deps, model.Config{
		StudentID:           "<学号>",
		EduPassword:         "<密码>",
		ElectricityProvider: model.ElectricityProviderQydkcz,
		ElectricityRoom:     "<楼栋>-<房间>",
		ElectricityOpenID:   "fake-open-id",
	}); err != nil {
		t.Fatal(err)
	}

	code, out, errOut := runWithSession(t, rt, "", "--json", "electricity")
	if code != 0 {
		t.Fatalf("--json electricity exit = %d, stderr = %s", code, errOut)
	}
	var env struct {
		OK   bool `json:"ok"`
		Data struct {
			Status struct {
				Provider      string   `json:"provider"`
				Balance       float64  `json:"balance"`
				Unit          string   `json:"unit"`
				MeterStatus   string   `json:"meterStatus"`
				CollectedAt   string   `json:"collectedAt"`
				TodayUse      *float64 `json:"todayUse"`
				DailyAvg      *float64 `json:"dailyAvg"`
				EstimatedDays *int     `json:"estimatedDays"`
			} `json:"status"`
			Usage *model.ElectricityUsage `json:"usage"`
		} `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &env); err != nil {
		t.Fatalf("stdout 不是合法 JSON: %v\n%s", err, out)
	}
	if !env.OK || env.Data.Status.Provider != model.ElectricityProviderQydkcz || env.Data.Status.Balance != 58.75 || env.Data.Status.MeterStatus != "合闸" || env.Data.Status.CollectedAt == "" {
		t.Errorf("env = %+v", env)
	}
	if env.Data.Status.TodayUse != nil || env.Data.Status.DailyAvg != nil || env.Data.Status.EstimatedDays != nil || env.Data.Usage != nil {
		t.Errorf("qydkcz 仅应返回剩余电量与查询时间: %+v", env.Data)
	}

	code, out, errOut = runWithSession(t, rt, "", "electricity")
	if code != 0 {
		t.Fatalf("plain electricity exit = %d, stderr = %s", code, errOut)
	}
	for _, want := range []string{"58.75 度", "合闸", "查询时间"} {
		if !strings.Contains(out, want) {
			t.Errorf("plain 输出缺少 %q:\n%s", want, out)
		}
	}
	for _, forbid := range []string{"今日已用", "近 7 日均量", "预计可用", "每日用量", "数据截至", "1 天延迟"} {
		if strings.Contains(out, forbid) {
			t.Errorf("plain 输出不得包含 %q:\n%s", forbid, out)
		}
	}
}

func TestElectricityQydkczMonthAndTodayExit1(t *testing.T) {
	rt, _ := newIsolatedCLISession(t)
	rt.deps.DualStackHTTP = cliNoRedirectDoer{client: &http.Client{}}
	if err := app.SaveConfig(rt.deps, model.Config{
		StudentID:           "<学号>",
		EduPassword:         "<密码>",
		ElectricityProvider: model.ElectricityProviderQydkcz,
		ElectricityRoom:     "<楼栋>-<房间>",
	}); err != nil {
		t.Fatal(err)
	}

	for _, args := range [][]string{
		{"--json", "electricity", "--month", "2026-12"},
		{"--json", "electricity", "today"},
	} {
		code, out, _ := runWithSession(t, rt, "", args...)
		if code != 1 {
			t.Errorf("%v exit = %d, want 1 (out=%s)", args, code, out)
		}
		var env struct {
			OK    bool `json:"ok"`
			Error struct {
				Code model.ErrorCode `json:"code"`
			} `json:"error"`
		}
		if err := json.Unmarshal([]byte(out), &env); err != nil {
			t.Fatalf("stdout 不是合法 JSON: %v (%s)", err, out)
		}
		if env.OK || env.Error.Code != model.CodeBusinessFailed {
			t.Errorf("%v env = %+v, want error.code 1001", args, env)
		}
	}
}

func TestConfigSetElectricityOpenID(t *testing.T) {
	const openID = "test-oid-123"
	const link = "https://qydkcz.gdkm.edu.cn/kddz/wechat/accredit/electricmeter?wechatUserOpenid=test-oid-123&meterId=7-1002"

	rt, _ := newIsolatedCLISession(t)
	if err := app.SaveConfig(rt.deps, model.Config{ElectricityRoom: "7-1001"}); err != nil {
		t.Fatal(err)
	}

	// 预置网关会话与微信密文缓存，set 成功后两者都必须被清理。
	seedQydkczSession(t, rt.deps.Store)
	if err := rt.deps.Store.Put(app.QydkczIdentityKey, []byte(`{"version":1,"wechatUserId":"AAAAAAAAAAAAAAAAAAAAAA=="}`)); err != nil {
		t.Fatal(err)
	}

	code, out, errOut := runWithSession(t, rt, "", "--json", "config", "set", "electricity-open-id", link)
	if code != 0 {
		t.Fatalf("exit = %d, stderr = %s", code, errOut)
	}
	if strings.Contains(out, link) || strings.Contains(out, openID) || strings.Contains(errOut, openID) {
		t.Errorf("set 不得回显 OpenID 原值或链接: out=%s errOut=%s", out, errOut)
	}
	var env struct {
		OK   bool `json:"ok"`
		Data struct {
			ElectricityOpenID string `json:"electricityOpenId"`
		} `json:"data"`
	}
	if err := json.Unmarshal([]byte(out), &env); err != nil {
		t.Fatalf("bad json: %v (%s)", err, out)
	}
	if !env.OK || env.Data.ElectricityOpenID != "****" {
		t.Errorf("env = %+v", env)
	}

	for _, key := range []string{app.QydkczSessionKey, app.QydkczIdentityKey} {
		if _, err := rt.deps.Store.Get(key); !errors.Is(err, core.ErrKeyNotFound) {
			t.Errorf("期望 %s 被清理，实际 err = %v", key, err)
		}
	}

	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		t.Fatal(err)
	}
	if cfg.ElectricityOpenID != openID {
		t.Errorf("落盘 ElectricityOpenID = %q, want 纯 openId %q", cfg.ElectricityOpenID, openID)
	}
	if cfg.ElectricityRoom != "7-1002" {
		t.Errorf("链接 meterId 应覆盖原房间号: ElectricityRoom = %q, want 7-1002", cfg.ElectricityRoom)
	}

	// 链接不含 meterId 时保留原房间号。
	const linkNoMeter = "https://qydkcz.gdkm.edu.cn/kddz/wechat/accredit/electricmeter?openId=test-oid-456"
	code, out, errOut = runWithSession(t, rt, "", "--json", "config", "set", "electricity-open-id", linkNoMeter)
	if code != 0 {
		t.Fatalf("no meterId link: code=%d errOut=%s", code, errOut)
	}
	cfg, err = app.LoadConfig(rt.deps)
	if err != nil {
		t.Fatal(err)
	}
	if cfg.ElectricityOpenID != "test-oid-456" || cfg.ElectricityRoom != "7-1002" {
		t.Errorf("无 meterId 链接: OpenID=%q Room=%q", cfg.ElectricityOpenID, cfg.ElectricityRoom)
	}

	// 纯 openId 原样保存，不改动已有房间号。
	const plainOpenID = "test-oid-plain"
	code, out, errOut = runWithSession(t, rt, "", "config", "set", "electricity-open-id", plainOpenID)
	if code != 0 || out != "微信 OpenID 已更新（****）\n" || strings.Contains(errOut, plainOpenID) {
		t.Errorf("plain set: code=%d out=%q errOut=%q", code, out, errOut)
	}
	cfg, err = app.LoadConfig(rt.deps)
	if err != nil {
		t.Fatal(err)
	}
	if cfg.ElectricityOpenID != plainOpenID || cfg.ElectricityRoom != "7-1002" {
		t.Errorf("纯 openId 保存: OpenID=%q Room=%q", cfg.ElectricityOpenID, cfg.ElectricityRoom)
	}

	// 交互输入（非终端 stdin）也可录入，且不回显。
	code, out, errOut = runWithSession(t, rt, "  "+openID+"  \n", "--json", "config", "set", "electricity-open-id")
	if code != 0 || strings.Contains(out, openID) || strings.Contains(errOut, openID) {
		t.Errorf("交互 set: code=%d out=%s errOut=%s", code, out, errOut)
	}

	// config show：JSON key 为 electricityOpenId，表格含 OpenID 且不含「微信电费凭证」。
	code, out, _ = runWithSession(t, rt, "", "--json", "config", "show")
	if code != 0 || !strings.Contains(out, `"electricityOpenId":"****"`) || strings.Contains(out, openID) {
		t.Errorf("config show --json = %s (code=%d)", out, code)
	}
	code, out, _ = runWithSession(t, rt, "", "config", "show")
	if code != 0 || !strings.Contains(out, "OpenID") || !strings.Contains(out, "****") || strings.Contains(out, "微信电费凭证") || strings.Contains(out, openID) {
		t.Errorf("config show 表格 = %s (code=%d)", out, code)
	}

	// 未配置时 electricityOpenId 为 ""，人类可读输出给出配置引导（房间号提示保留）。
	rtEmpty, _ := newIsolatedCLISession(t)
	code, out, _ = runWithSession(t, rtEmpty, "", "--json", "config", "show")
	if code != 0 || !strings.Contains(out, `"electricityOpenId":""`) {
		t.Errorf("未配置时 config show --json = %s (code=%d)", out, code)
	}
	if err := app.SaveConfig(rtEmpty.deps, model.Config{ElectricityProvider: model.ElectricityProviderQydkcz}); err != nil {
		t.Fatal(err)
	}
	code, out, _ = runWithSession(t, rtEmpty, "", "config", "show")
	if code != 0 ||
		!strings.Contains(out, "尚未配置 7–10 栋微信 OpenID，请执行 kemaolife config set electricity-open-id <链接|openId>") ||
		!strings.Contains(out, "kemaolife config set electricity-room") {
		t.Errorf("qydkcz 缺 OpenID / 房间号引导 = %s (code=%d)", out, code)
	}

	// 参数与输入校验：空串、纯空白、不含 openId 的链接、多余参数、交互空输入均报 2001（退出码 2）且不修改已保存配置。
	beforeCfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		t.Fatal(err)
	}
	for _, tc := range []struct {
		args  []string
		stdin string
	}{
		{[]string{"--json", "config", "set", "electricity-open-id", ""}, ""},
		{[]string{"--json", "config", "set", "electricity-open-id", "   "}, ""},
		{[]string{"--json", "config", "set", "electricity-open-id", "http://qydkcz.gdkm.edu.cn/"}, ""},
		{[]string{"--json", "config", "set", "electricity-open-id", "http://qydkcz.gdkm.edu.cn/?meterId=7-9999"}, ""},
		{[]string{"--json", "config", "set", "electricity-open-id", openID, "extra"}, ""},
		{[]string{"--json", "config", "set", "electricity-open-id"}, "\n"},
		{[]string{"--json", "config", "set", "electricity-open-id"}, "   \n"},
		{[]string{"--json", "config", "set", "electricity-open-id"}, "http://qydkcz.gdkm.edu.cn/\n"},
		{[]string{"--json", "config", "set", "electricity-open-id"}, ""},
	} {
		code, out, errOut := runWithSession(t, rt, tc.stdin, tc.args...)
		if code != 2 {
			t.Errorf("%v stdin=%q exit = %d, want 2 (out=%s errOut=%s)", tc.args, tc.stdin, code, out, errOut)
		}
		var errEnv struct {
			OK    bool `json:"ok"`
			Error struct {
				Code model.ErrorCode `json:"code"`
			} `json:"error"`
		}
		if err := json.Unmarshal([]byte(out), &errEnv); err != nil {
			t.Fatalf("bad json: %v (%s)", err, out)
		}
		if errEnv.OK || errEnv.Error.Code != model.CodeInvalidArgument {
			t.Errorf("env = %+v, want ok:false code:2001", errEnv)
		}
		afterCfg, err := app.LoadConfig(rt.deps)
		if err != nil {
			t.Fatal(err)
		}
		if afterCfg.ElectricityOpenID != beforeCfg.ElectricityOpenID || afterCfg.ElectricityRoom != beforeCfg.ElectricityRoom {
			t.Errorf("失败输入不得修改已保存配置: before=%+v after=%+v", beforeCfg, afterCfg)
		}
	}

	// 帮助输出包含 electricity-open-id，不包含 electricity-wechat-id。
	for _, args := range [][]string{{"--help"}, {"help", "config"}, {"help", "electricity"}} {
		code, out, _ := runWithSession(t, rt, "", args...)
		if code != 0 || !strings.Contains(out, "electricity-open-id") || strings.Contains(out, "electricity-wechat-id") {
			t.Errorf("%v 帮助文本不符合要求: %s", args, out)
		}
	}
}

func TestWithCLIHintElectricity(t *testing.T) {
	roomErr := withCLIHint(model.NewError(model.CodeCredentialMissing, "未配置宿舍房间号，请先填写 7–10 栋房间号"))
	if !strings.Contains(model.MessageOf(roomErr), "electricity-room") {
		t.Errorf("缺房间号应提示 electricity-room: %s", model.MessageOf(roomErr))
	}
	acctErr := withCLIHint(model.NewError(model.CodeCredentialMissing, "未配置独立电费密码，请先填写电费密码"))
	if !strings.Contains(model.MessageOf(acctErr), "electricity-account") {
		t.Errorf("缺独立电费凭据应提示 electricity-account: %s", model.MessageOf(acctErr))
	}
}
