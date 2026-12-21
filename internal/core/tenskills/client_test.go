package tenskills

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
)

const (
	testStuID       = "TEST_STU_0001"
	testOtherStuID  = "TEST_STU_9999"
	testPass        = "TEST_PASS_SECRET"
	testStuName     = "测试学生甲"
	testStuGUID     = "GUID-STU-REDACTED-001"
	testDetailGUID  = "GUID-DETAIL-REDACTED-002"
	testClassName   = "测试示例2401班"
	testMajorName   = "测试示例技术专业"
	testTeacherInfo = "测试教师(T9999)"
	testSessionVal  = "ASPNETCORE_SESSION_SECRET_TOKEN"
)

type noRedirDoer struct{ Client *http.Client }

func (d noRedirDoer) Do(req *http.Request) (*http.Response, error) { return d.Client.Do(req) }

func (d noRedirDoer) DoNoRedirect(req *http.Request) (*http.Response, error) {
	c := *d.Client
	c.CheckRedirect = func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }
	return c.Do(req)
}

func fixedClock() *porttest.FakeClock {
	return porttest.NewFakeClock(time.Date(2026, 12, 13, 10, 30, 0, 0, time.Local))
}

func TestLoginSSOFullFlowAndLogout404DoesNotBlock(t *testing.T) {
	var sawLogout, sawAicLogin, sawSlogin, sawPageLoad bool
	var srv *httptest.Server

	mux := http.NewServeMux()
	mux.HandleFunc(CASLogoutPath, func(w http.ResponseWriter, r *http.Request) {
		sawLogout = true
		// 即使登出返回 404 且未清 Cookie，客户端也不得阻断登录，且后续不得带旧 CAS_SessionId。
		w.WriteHeader(http.StatusNotFound)
	})
	mux.HandleFunc(CASLoginPath, func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Query().Get("service") != AicService {
			t.Errorf("CAS service = %q, want %q", r.URL.Query().Get("service"), AicService)
		}
		if r.Method == http.MethodGet {
			if ck, err := r.Cookie(CASSessionCookie); err == nil && ck.Value != "" {
				// 模拟真实 CAS：若客户端没清旧 SSO Cookie，直接 302 发旧账号 ticket。
				http.Redirect(w, r, "/cas_server/AicLogin?ticket=ST-STALE", http.StatusFound)
				return
			}
			_, _ = w.Write([]byte(`<form><input id="__VIEWSTATE" value="vs1"/><input id="__VIEWSTATEGENERATOR" value="vg1"/><input id="__EVENTVALIDATION" value="ev1"/><input name="signupInputUserName"/><input name="signupInputPassword"/></form>`))
			return
		}
		_ = r.ParseForm()
		if r.Form.Get(CASFieldUser) != testStuID || r.Form.Get(CASFieldPass) != testPass ||
			r.Form.Get(CASFieldViewState) != "vs1" || r.Form.Get(CASFieldViewStateGen) != "vg1" ||
			r.Form.Get(CASFieldEventValidation) != "ev1" {
			_, _ = w.Write([]byte(`<title>统一身份认证平台</title><input name="signupInputUserName"/>`))
			return
		}
		http.SetCookie(w, &http.Cookie{Name: CASSessionCookie, Value: "cas-new-1", Path: "/"})
		http.Redirect(w, r, "/cas_server/AicLogin?ticket=ST-NEW-1", http.StatusFound)
	})
	mux.HandleFunc("/cas_server/AicLogin", func(w http.ResponseWriter, r *http.Request) {
		sawAicLogin = true
		if r.URL.Query().Get("ticket") != "ST-NEW-1" {
			http.Redirect(w, r, PortalErrorPath, http.StatusFound)
			return
		}
		http.SetCookie(w, &http.Cookie{Name: PortalSessionCookie, Value: "portal-sess-1", Path: "/"})
		http.Redirect(w, r, "/xsgl/xs/index/index.aspx", http.StatusFound)
	})
	mux.HandleFunc("/xsgl/xs/index/index.aspx", func(w http.ResponseWriter, r *http.Request) {
		http.Redirect(w, r, PortalHomePath, http.StatusFound)
	})
	mux.HandleFunc(PortalHomePath, func(w http.ResponseWriter, r *http.Request) {
		if ck, err := r.Cookie(PortalSessionCookie); err != nil || ck.Value != "portal-sess-1" {
			http.Redirect(w, r, PortalErrorPath, http.StatusFound)
			return
		}
		_, _ = w.Write([]byte(`<html><head><title>学生信息系统</title></head><body>门户首页</body></html>`))
	})
	mux.HandleFunc("/xsgl/xs/index/ilogin/slogin.aspx", func(w http.ResponseWriter, r *http.Request) {
		sawSlogin = true
		if r.URL.Query().Get("AppId") != "8f1ece2297af42e5b793063f35ee5627" {
			t.Errorf("AppId = %q", r.URL.Query().Get("AppId"))
		}
		if ck, err := r.Cookie(PortalSessionCookie); err != nil || ck.Value != "portal-sess-1" {
			http.Redirect(w, r, PortalErrorPath, http.StatusFound)
			return
		}
		// 带 HTML 实体 &amp;，验证 html.UnescapeString。
		_, _ = fmt.Fprintf(w, `<html><head><meta http-equiv="refresh" content="0;URL=%s/SXQN1/api/login/Page_Load?sid=%s&amp;ticket=TK-888" /></head><body><input name="txt_A8" value="x"/></body></html>`, srv.URL, testStuID)
	})
	mux.HandleFunc("/SXQN1/api/login/Page_Load", func(w http.ResponseWriter, r *http.Request) {
		sawPageLoad = true
		if r.URL.Query().Get("ticket") != "TK-888" {
			w.WriteHeader(http.StatusUnauthorized)
			return
		}
		http.SetCookie(w, &http.Cookie{Name: SessionCookie, Value: testSessionVal, Path: "/"})
		http.Redirect(w, r, "../../studentSide/index.html", http.StatusFound)
	})
	mux.HandleFunc("/SXQN1/studentSide/index.html", func(w http.ResponseWriter, r *http.Request) {
		if ck, err := r.Cookie(SessionCookie); err != nil || ck.Value != testSessionVal {
			w.WriteHeader(http.StatusUnauthorized)
			return
		}
		_, _ = w.Write([]byte(`<html><body>十项全能学生端</body></html>`))
	})

	srv = httptest.NewServer(mux)
	defer srv.Close()

	c := NewClient(noRedirDoer{Client: &http.Client{}}, fixedClock(), srv.URL)
	c.SetCookies(map[string]string{
		CASSessionCookie: "cas-stale-old",
		"SERVERID":       "sticky-stale",
	})

	if err := c.Login(context.Background(), testStuID, testPass); err != nil {
		t.Fatalf("Login failed: %v", err)
	}
	if !sawLogout || !sawAicLogin || !sawSlogin || !sawPageLoad {
		t.Fatalf("SSO steps missing: logout=%v aic=%v slogin=%v pageload=%v", sawLogout, sawAicLogin, sawSlogin, sawPageLoad)
	}
	if got := c.Cookies(); !c.HasSession() || got[SessionCookie] != testSessionVal {
		t.Fatalf("未正确吸收 .AspNetCore.Session: cookies=%v", c.SessionCookieNames())
	} else if _, leaked := got["SERVERID"]; leaked {
		t.Fatalf("重登前应清空全部旧本地 Cookie，但仍残留 SERVERID: %v", c.SessionCookieNames())
	}
}

func TestLoginDetectsPortalErrorRedirectWithTemplateBody(t *testing.T) {
	largeTemplate := "<html><head><title>学生信息系统</title></head><body>" + strings.Repeat("<div>模板占位</div>", 300) + "</body></html>"

	mux := http.NewServeMux()
	mux.HandleFunc(CASLogoutPath, func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusOK)
	})
	mux.HandleFunc(CASLoginPath, func(w http.ResponseWriter, r *http.Request) {
		if r.Method == http.MethodGet {
			_, _ = w.Write([]byte(`<form><input id="__VIEWSTATE" value="v"/><input name="signupInputUserName"/><input name="signupInputPassword"/></form>`))
			return
		}
		http.SetCookie(w, &http.Cookie{Name: PortalSessionCookie, Value: "portal-expired", Path: "/"})
		http.Redirect(w, r, PortalHomePath, http.StatusFound)
	})
	mux.HandleFunc(PortalHomePath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = w.Write([]byte(`<html><body>首页</body></html>`))
	})
	mux.HandleFunc("/xsgl/xs/index/ilogin/slogin.aspx", func(w http.ResponseWriter, r *http.Request) {
		// api-docs/007-ten-skills 陷阱：302 指向 /xsgl/xs/error.aspx，同时响应体附带 4KB+ HTML 模板。
		w.Header().Set("Location", PortalErrorPath)
		w.WriteHeader(http.StatusFound)
		_, _ = w.Write([]byte(largeTemplate))
	})

	srv := httptest.NewServer(mux)
	defer srv.Close()

	c := NewClient(noRedirDoer{Client: &http.Client{}}, fixedClock(), srv.URL)
	err := c.Login(context.Background(), testStuID, testPass)
	if model.CodeOf(err) != model.CodeSessionExpired {
		t.Fatalf("code = %d (%v), want %d", model.CodeOf(err), err, model.CodeSessionExpired)
	}
}

func TestLoginBadPasswordReturnsUpstreamRejected(t *testing.T) {
	mux := http.NewServeMux()
	mux.HandleFunc(CASLogoutPath, func(w http.ResponseWriter, r *http.Request) { w.WriteHeader(http.StatusOK) })
	mux.HandleFunc(CASLoginPath, func(w http.ResponseWriter, r *http.Request) {
		_, _ = w.Write([]byte(`<title>统一身份认证平台</title><input id="__VIEWSTATE" value="v"/><input name="signupInputUserName"/>`))
	})
	srv := httptest.NewServer(mux)
	defer srv.Close()

	c := NewClient(noRedirDoer{Client: &http.Client{}}, fixedClock(), srv.URL)
	err := c.Login(context.Background(), testStuID, "wrong-pass")
	if model.CodeOf(err) != model.CodeUpstreamRejected {
		t.Fatalf("code = %d (%v), want %d", model.CodeOf(err), err, model.CodeUpstreamRejected)
	}
}

func TestSessionExpiredShapesReturn3002(t *testing.T) {
	cases := []struct {
		name    string
		handler http.HandlerFunc
	}{
		{
			name: "getUserMsg_http200_code500",
			handler: func(w http.ResponseWriter, r *http.Request) {
				if r.URL.Path == UserMsgPath {
					_, _ = w.Write([]byte(`{"code":"500","msg":"登陆失败,请校验卡号密码"}`))
					return
				}
				w.WriteHeader(http.StatusNotFound)
			},
		},
		{
			name: "getUserMsg_http401",
			handler: func(w http.ResponseWriter, r *http.Request) {
				w.WriteHeader(http.StatusUnauthorized)
				_, _ = w.Write([]byte(`{"code":"1001","msg":"登录超时！"}`))
			},
		},
		{
			name: "report_http401_code1001",
			handler: func(w http.ResponseWriter, r *http.Request) {
				if r.URL.Path == UserMsgPath {
					_, _ = fmt.Fprintf(w, `{"code":"200","msg":"请求成功","data":{"cardNum":%q}}`, testStuID)
					return
				}
				w.WriteHeader(http.StatusUnauthorized)
				_, _ = w.Write([]byte(`{"code":"1001","msg":"登录超时！"}`))
			},
		},
		{
			name: "report_http200_code1001",
			handler: func(w http.ResponseWriter, r *http.Request) {
				if r.URL.Path == UserMsgPath {
					_, _ = fmt.Fprintf(w, `{"code":"200","msg":"请求成功","data":{"cardNum":%q}}`, testStuID)
					return
				}
				_, _ = w.Write([]byte(`{"code":1001,"msg":"登录超时！"}`))
			},
		},
		{
			name: "warning_http401_propagates_3002",
			handler: func(w http.ResponseWriter, r *http.Request) {
				switch r.URL.Path {
				case UserMsgPath:
					_, _ = fmt.Fprintf(w, `{"code":"200","data":{"cardNum":%q}}`, testStuID)
				case SchoolReportDetailPath:
					_, _ = w.Write([]byte(`{"code":200,"data":{"baseScore":100,"totalScore":120,"dy":{"total":32,"scoreLine":32}}}`))
				case WarningMsgPath:
					w.WriteHeader(http.StatusUnauthorized)
					_, _ = w.Write([]byte(`{"code":"1001","msg":"登录超时！"}`))
				}
			},
		},
		{
			name: "bxDetail_http401_code1001",
			handler: func(w http.ResponseWriter, r *http.Request) {
				switch r.URL.Path {
				case UserMsgPath:
					_, _ = fmt.Fprintf(w, `{"code":"200","data":{"cardNum":%q}}`, testStuID)
				case SchoolReportDetailPath:
					_, _ = w.Write([]byte(`{"code":200,"data":{"baseScore":100,"totalScore":120,"dy":{"total":32,"scoreLine":32}}}`))
				case WarningMsgPath:
					_, _ = w.Write([]byte(`{"code":200,"data":{"msg":""}}`))
				case BxDetailPath:
					w.WriteHeader(http.StatusUnauthorized)
					_, _ = w.Write([]byte(`{"code":"1001","msg":"登录超时！"}`))
				}
			},
		},
	}

	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			srv := httptest.NewServer(tc.handler)
			defer srv.Close()

			c := NewClient(noRedirDoer{Client: &http.Client{}}, fixedClock(), srv.URL)
			c.SetCookies(map[string]string{SessionCookie: "expired-token"})
			_, err := c.Sync(context.Background(), testStuID)
			if model.CodeOf(err) != model.CodeSessionExpired {
				t.Errorf("%s: code = %d (%v), want %d", tc.name, model.CodeOf(err), err, model.CodeSessionExpired)
			}
		})
	}
}

func TestSyncCardNumMismatchReturns3002WithoutLeakingStudentID(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != UserMsgPath {
			t.Fatalf("串号校验失败后不应继续请求 %s", r.URL.Path)
		}
		_, _ = fmt.Fprintf(w, `{"code":"200","msg":"请求成功","data":{"id":%q,"cardNum":%q,"userName":%q}}`,
			testStuGUID, testOtherStuID, testStuName)
	}))
	defer srv.Close()

	c := NewClient(noRedirDoer{Client: &http.Client{}}, fixedClock(), srv.URL)
	c.SetCookies(map[string]string{SessionCookie: testSessionVal})

	_, err := c.Sync(context.Background(), testStuID)
	if model.CodeOf(err) != model.CodeSessionExpired {
		t.Fatalf("code = %d (%v), want %d", model.CodeOf(err), err, model.CodeSessionExpired)
	}
	for _, secret := range []string{testStuID, testOtherStuID, testStuName, testStuGUID} {
		if strings.Contains(err.Error(), secret) {
			t.Errorf("串号错误文案泄露敏感值 %q: %q", secret, err.Error())
		}
	}
}

func TestSyncFullPipelineFlexTypesPaginationDateNormAndPrivacy(t *testing.T) {
	var seenBxPages []string
	var sawWarningStuCard string

	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if ck, err := r.Cookie(SessionCookie); err != nil || ck.Value != testSessionVal {
			w.WriteHeader(http.StatusUnauthorized)
			_, _ = w.Write([]byte(`{"code":"1001","msg":"登录超时！"}`))
			return
		}
		switch r.URL.Path {
		case UserMsgPath:
			// code 为字符串 "200"
			_, _ = fmt.Fprintf(w, `{
				"code":"200",
				"msg":"请求成功",
				"data":{
					"id":%q,
					"cardNum":%q,
					"userName":%q,
					"departmentName":"示例学院"
				}
			}`, testStuGUID, testStuID, testStuName)

		case SchoolReportDetailPath:
			if r.URL.Query().Get("stuCard") != testStuID {
				t.Errorf("GetStuSchoolReportDetail stuCard = %q, want %q", r.URL.Query().Get("stuCard"), testStuID)
			}
			// code 为整数 200；baseScore 字符串、totalScore 数字、score 字符串/数字混用
			_, _ = fmt.Fprintf(w, `{
				"code": 200,
				"msg": "查询学生第二课堂成绩单",
				"data": {
					"stuCard": %q,
					"stuName": %q,
					"className": %q,
					"baseScore": "100.00",
					"totalScore": 156.5,
					"schoolSort": "120/5000",
					"collegeSort": "18/600",
					"njSort": "45/1800",
					"majorSort": "6/150",
					"classSort": "2/42",
					"dy": {
						"bonus": "36.5",
						"deduction": 0,
						"total": "36.5",
						"scoreLine": 32,
						"warning": "已满足置换学分",
						"sxqnDetails": [
							{"type":"德育","boOrde":"加分","name":"志愿服务活动","activity":"校庆志愿服务","note":"校级志愿服务","score":"4.5"},
							{"type":"德育","boOrde":"扣分","name":"宿舍检查扣分","activity":"内务检查","note":"常规检查","score":-1}
						]
					},
					"zy": {
						"bonus": 28,
						"deduction": 0,
						"total": 28,
						"scoreLine": 32,
						"warning": "距离学分置换要求还差4积分",
						"sxqnDetails": [
							{"type":"智育","boOrde":"加分","name":"技能竞赛获奖","activity":"蓝桥杯","note":"省级三等奖","score":8}
						]
					},
					"ty": {"bonus": 32, "deduction": 0, "total": 32, "scoreLine": 32, "warning": "已满足置换学分", "sxqnDetails": []},
					"my": {"bonus": 20.4, "deduction": 0, "total": 20.4, "scoreLine": 32, "warning": "距离学分置换要求还差11.6积分", "sxqnDetails": []},
					"ly": {"bonus": 39.6, "deduction": 0, "total": 39.6, "scoreLine": 32, "warning": "已满足置换学分", "sxqnDetails": []}
				}
			}`, testStuID, testStuName, testClassName)

		case WarningMsgPath:
			sawWarningStuCard = r.URL.Query().Get("stuCard")
			if sawWarningStuCard == "_" || sawWarningStuCard != testStuID {
				t.Errorf("GetStuWarningMsg stuCard = %q, want %q", sawWarningStuCard, testStuID)
			}
			_, _ = fmt.Fprintf(w, `{
				"code": 200,
				"data": {
					"msg": "%s同学，你好。截止<b>2026-12-10</b>，同班级已完成<b>15</b>人（<b>35.7%%</b>），你现在是大二上学期。<br/>尚未完成的积分：<b>智育</b>还差<b>4</b>分、<b>美育</b>还差<b>11.6</b>分。<br/>尚未修读的必修项目：<b>一本好书</b>、<b>一份体验</b>。"
				},
				"msg": "fallback"
			}`, testStuName)

		case BxDetailPath:
			page := r.URL.Query().Get("page")
			seenBxPages = append(seenBxPages, page)
			switch page {
			case "1":
				_, _ = fmt.Fprintf(w, `{
					"code": "200",
					"msg": "查询到 3 条数据",
					"count": 3,
					"data": [
						{
							"id": %q,
							"学号": %q,
							"姓名": %q,
							"学生关键字": %q,
							"年级": "2024",
							"院系名称": "示例学院",
							"专业名称": %q,
							"行政班名称": %q,
							"指导老师": %q,
							"类型": "德育",
							"五育十项": "十项全能一次奉献",
							"活动或比赛": "社区义务服务",
							"明细": "一次奉献达标",
							"级别": "校级",
							"获奖奖项": "优秀志愿者",
							"分值": 4,
							"获奖时间": "11/29/2025 14:20:33",
							"数据来源": "积分导入"
						},
						{
							"id": "GUID-2",
							"学号": %q,
							"姓名": %q,
							"学生关键字": %q,
							"专业名称": %q,
							"行政班名称": %q,
							"类型": "体育",
							"五育十项": "十项全能一项运动",
							"活动或比赛": "校运会田径",
							"明细": "一项运动达标",
							"级别": "院级",
							"获奖奖项": "二等奖",
							"分值": "3.5",
							"获奖时间": "2026-03-18 09:05:00",
							"数据来源": "活动报名"
						}
					]
				}`, testDetailGUID, testStuID, testStuName, testStuGUID, testMajorName, testClassName, testTeacherInfo,
					testStuID, testStuName, testStuGUID, testMajorName, testClassName)
			case "2":
				_, _ = fmt.Fprintf(w, `{
					"code": 200,
					"msg": "查询到 3 条数据",
					"count": "3",
					"data": [
						{
							"id": "GUID-3",
							"学号": %q,
							"姓名": %q,
							"学生关键字": %q,
							"专业名称": %q,
							"行政班名称": %q,
							"类型": "劳育",
							"五育十项": "十项全能一次实践",
							"活动或比赛": "暑期社会实践",
							"明细": "一次实践达标",
							"级别": "省级",
							"获奖奖项": "一等奖",
							"分值": 6,
							"获奖时间": "2025-12-26T00:00:00",
							"数据来源": "系统同步"
						}
					]
				}`, testStuID, testStuName, testStuGUID, testMajorName, testClassName)
			default:
				t.Fatalf("意外页码: %s", page)
			}

		default:
			w.WriteHeader(http.StatusNotFound)
		}
	}))
	defer srv.Close()

	c := NewClient(noRedirDoer{Client: &http.Client{}}, fixedClock(), srv.URL)
	c.SetCookies(map[string]string{SessionCookie: testSessionVal})

	snap, err := c.Sync(context.Background(), testStuID)
	if err != nil {
		t.Fatalf("Sync failed: %v", err)
	}

	// 验证翻页顺序
	if len(seenBxPages) != 2 || seenBxPages[0] != "1" || seenBxPages[1] != "2" {
		t.Fatalf("GetBxDetail pages = %v, want [1 2]", seenBxPages)
	}
	if sawWarningStuCard != testStuID {
		t.Fatalf("warning stuCard = %q", sawWarningStuCard)
	}

	// 验证总览与五育模块
	if snap.Version != SnapshotVersion {
		t.Errorf("version = %d, want %d", snap.Version, SnapshotVersion)
	}
	if snap.Summary.BaseScore != 100 || snap.Summary.TotalScore != 156.5 {
		t.Errorf("scores = base:%v total:%v", snap.Summary.BaseScore, snap.Summary.TotalScore)
	}
	if snap.Summary.MetCount != 3 || snap.Summary.ModuleCount != 5 {
		t.Errorf("metCount=%d moduleCount=%d, want 3/5", snap.Summary.MetCount, snap.Summary.ModuleCount)
	}
	if snap.Summary.Rank.School != "120/5000" || snap.Summary.Rank.Class != "2/42" || snap.Summary.Rank.Grade != "45/1800" {
		t.Errorf("rank = %+v", snap.Summary.Rank)
	}
	if snap.Summary.Modules[1].Key != "zy" || snap.Summary.Modules[1].Met || snap.Summary.Modules[1].Deficit != 4 {
		t.Errorf("zy module = %+v", snap.Summary.Modules[1])
	}
	if snap.Summary.Modules[3].Key != "my" || snap.Summary.Modules[3].Met || snap.Summary.Modules[3].Deficit != 11.6 {
		t.Errorf("my module = %+v, want deficit 11.6", snap.Summary.Modules[3])
	}

	// 验证预警 HTML 剥离与结构化提取
	w := snap.Warning
	if w.AsOfDate != "2026-12-10" || w.ClassCompletedCount != 15 || w.ClassCompletedPercent != "35.7%" || w.Stage != "大二上学期" {
		t.Errorf("warning scalar fields = %+v", w)
	}
	if len(w.MissingScores) != 2 || w.MissingScores[0] != "智育还差4分" || w.MissingScores[1] != "美育还差11.6分" {
		t.Errorf("missingScores = %#v", w.MissingScores)
	}
	if len(w.MissingRequired) != 2 || w.MissingRequired[0] != "一本好书" || w.MissingRequired[1] != "一份体验" {
		t.Errorf("missingRequired = %#v", w.MissingRequired)
	}
	if strings.ContainsAny(w.SummaryText, "<>") {
		t.Errorf("SummaryText 仍含 HTML 标签: %q", w.SummaryText)
	}

	// 验证条数与 3 种日期标准化
	if snap.RegularCount != 3 || snap.RequiredCount != 3 || len(snap.Items) != 6 {
		t.Fatalf("counts regular=%d required=%d total=%d", snap.RegularCount, snap.RequiredCount, len(snap.Items))
	}
	gotDates := map[string]bool{}
	for _, it := range snap.Items {
		if it.Kind == KindRequired {
			gotDates[it.AwardedAt] = true
		}
	}
	for _, wantDate := range []string{"2025-11-29 14:20:33", "2026-03-18 09:05:00", "2025-12-26 00:00:00"} {
		if !gotDates[wantDate] {
			t.Errorf("缺少标准化后的日期 %q，实际=%v", wantDate, gotDates)
		}
	}

	// 验证隐私硬红线（P1 / P2 / P6）：Snapshot 与 TenSkillsReport JSON 均不得含任何敏感值
	report, err := Query(snap, "", "")
	if err != nil {
		t.Fatalf("Query: %v", err)
	}
	rawSnap, err := json.Marshal(snap)
	if err != nil {
		t.Fatal(err)
	}
	rawReport, err := json.Marshal(report)
	if err != nil {
		t.Fatal(err)
	}

	secrets := []string{
		testStuID, testStuName, testStuGUID, testDetailGUID,
		testClassName, testMajorName, testTeacherInfo, testSessionVal,
		"stuCard", "stuName", "className", "cardNum", "userName", "学生关键字",
	}
	for _, secret := range secrets {
		if strings.Contains(string(rawSnap), secret) {
			t.Errorf("Snapshot JSON 泄露敏感内容 %q: %s", secret, string(rawSnap))
		}
		if strings.Contains(string(rawReport), secret) {
			t.Errorf("TenSkillsReport JSON 泄露敏感内容 %q: %s", secret, string(rawReport))
		}
	}
}

func TestSyncWarningNon3002DegradesGracefully(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case UserMsgPath:
			_, _ = fmt.Fprintf(w, `{"code":"200","data":{"cardNum":%q}}`, testStuID)
		case SchoolReportDetailPath:
			_, _ = w.Write([]byte(`{"code":200,"data":{"baseScore":100,"totalScore":100,"dy":{"total":32,"scoreLine":32}}}`))
		case WarningMsgPath:
			w.WriteHeader(http.StatusInternalServerError)
			_, _ = w.Write([]byte(`{"code":500,"msg":"internal error for ` + testStuName + `"}`))
		case BxDetailPath:
			_, _ = w.Write([]byte(`{"code":"200","count":0,"data":null}`))
		}
	}))
	defer srv.Close()

	c := NewClient(noRedirDoer{Client: &http.Client{}}, fixedClock(), srv.URL)
	c.SetCookies(map[string]string{SessionCookie: testSessionVal})

	snap, err := c.Sync(context.Background(), testStuID)
	if err != nil {
		t.Fatalf("预警接口非 3002 错误应优雅降级，实际报错: %v", err)
	}
	if snap.Warning.SummaryText != "" {
		t.Errorf("降级后 warning 应为空，实际=%+v", snap.Warning)
	}
}

func TestParsersSanitizeUpstreamBusinessMsg(t *testing.T) {
	sensitiveMsg := fmt.Sprintf("学生%s(%s)班级%s异常", testStuName, testStuID, testClassName)
	payload := []byte(fmt.Sprintf(`{"code":"403","msg":%q,"data":null}`, sensitiveMsg))

	parsers := map[string]func([]byte) error{
		"userMsg":      func(b []byte) error { _, err := ParseUserMsg(b); return err },
		"schoolReport": func(b []byte) error { _, err := ParseSchoolReport(b); return err },
		"warningMsg":   func(b []byte) error { _, err := ParseWarningMsg(b); return err },
		"bxDetail":     func(b []byte) error { _, err := ParseBxDetailPage(b); return err },
	}
	for name, fn := range parsers {
		err := fn(payload)
		if model.CodeOf(err) != model.CodeBusinessFailed {
			t.Errorf("%s: code = %d, want %d", name, model.CodeOf(err), model.CodeBusinessFailed)
		}
		for _, secret := range []string{sensitiveMsg, testStuName, testStuID, testClassName} {
			if strings.Contains(err.Error(), secret) {
				t.Errorf("%s: 错误文案泄露敏感信息 %q: %q", name, secret, err.Error())
			}
		}
	}
}

func TestNormalizeDateTime(t *testing.T) {
	cases := []struct {
		in   string
		want string
	}{
		{"11/29/2025 14:20:33", "2025-11-29 14:20:33"},
		{"5/9/2025 08:05:01", "2025-05-09 08:05:01"},
		{"2026-03-18 09:05:00", "2026-03-18 09:05:00"},
		{"2025-12-26T00:00:00", "2025-12-26 00:00:00"},
		{"", ""},
	}
	for _, tc := range cases {
		if got := NormalizeDateTime(tc.in); got != tc.want {
			t.Errorf("NormalizeDateTime(%q) = %q, want %q", tc.in, got, tc.want)
		}
	}
}

func TestQueryFilterStableSortAndValidation(t *testing.T) {
	snap := &Snapshot{
		Version:  SnapshotVersion,
		SyncedAt: time.Date(2026, 12, 13, 10, 30, 0, 0, time.Local),
		Summary: model.TenSkillsSummary{
			BaseScore:   100,
			TotalScore:  140,
			MetCount:    2,
			ModuleCount: 5,
			Modules: []model.TenSkillsModule{
				{Key: "dy", Name: "德育", Total: 35, ScoreLine: 32, Met: true},
				{Key: "zy", Name: "智育", Total: 20, ScoreLine: 32, Met: false, Deficit: 12},
			},
		},
		Warning: model.TenSkillsWarning{
			Stage:           "大二",
			MissingScores:   []string{"智育还差12分"},
			MissingRequired: []string{"一本好书"},
		},
		Items: []model.TenSkillsItem{
			// 故意乱序放置，验证显式稳定排序
			{Kind: KindRequired, Module: "劳育", Name: "实践B", Score: 3, AwardedAt: "2025-10-01 09:00:00"},
			{Kind: KindRequired, Module: "德育", Name: "奉献旧", Score: 5, AwardedAt: "2025-09-01 10:00:00"},
			{Kind: KindRequired, Module: "德育", Name: "奉献新", Score: 2, AwardedAt: "2026-01-01 10:00:00"},
			{Kind: KindRegular, Module: "智育", Name: "竞赛A", Score: 4},
			{Kind: KindRegular, Module: "德育", Name: "志愿B", Score: 3},
			{Kind: KindRegular, Module: "德育", Name: "志愿A", Score: 6},
		},
	}

	// 全量查询与稳定排序断言
	all, err := Query(snap, "", "all")
	if err != nil {
		t.Fatalf("Query all: %v", err)
	}
	if all.RegularCount != 3 || all.RequiredCount != 3 || len(all.Items) != 6 {
		t.Fatalf("counts regular=%d required=%d len=%d", all.RegularCount, all.RequiredCount, len(all.Items))
	}
	wantOrder := []string{"志愿A", "志愿B", "竞赛A", "奉献新", "奉献旧", "实践B"}
	for i, wantName := range wantOrder {
		if all.Items[i].Name != wantName {
			t.Errorf("items[%d].Name = %q, want %q (all=%+v)", i, all.Items[i].Name, wantName, all.Items)
		}
	}

	// 修改返回对象不得污染原快照
	all.Summary.Modules[0].Total = 999
	all.Warning.MissingScores[0] = "MUTATED"
	if snap.Summary.Modules[0].Total != 35 || snap.Warning.MissingScores[0] != "智育还差12分" {
		t.Fatalf("Query 未隔离快照副本")
	}

	// 按模块 + 类别筛选，且 RegularCount / RequiredCount 反映当前筛选结果计数
	dyReq, err := Query(snap, "德育", "required")
	if err != nil {
		t.Fatalf("Query dy required: %v", err)
	}
	if len(dyReq.Items) != 2 || dyReq.Items[0].Name != "奉献新" || dyReq.Items[1].Name != "奉献旧" {
		t.Errorf("dy required = %+v", dyReq.Items)
	}
	if dyReq.RegularCount != 0 || dyReq.RequiredCount != 2 {
		t.Errorf("dy required counts = regular:%d required:%d, want 0/2", dyReq.RegularCount, dyReq.RequiredCount)
	}
	if dyReq.ModuleFilter != "德育" || dyReq.KindFilter != "required" {
		t.Errorf("filters = %q / %q", dyReq.ModuleFilter, dyReq.KindFilter)
	}

	// 仅按模块筛选时，RegularCount / RequiredCount 分别统计该模块内的常规与必修条目数
	dyAll, err := Query(snap, "德育", "")
	if err != nil {
		t.Fatalf("Query dy all: %v", err)
	}
	if dyAll.RegularCount != 2 || dyAll.RequiredCount != 2 || len(dyAll.Items) != 4 {
		t.Errorf("dy all counts = regular:%d required:%d len:%d, want 2/2/4", dyAll.RegularCount, dyAll.RequiredCount, len(dyAll.Items))
	}

	// 非法参数返回 2001
	if _, err := Query(snap, "非法模块", ""); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Errorf("invalid module code = %d, want %d", model.CodeOf(err), model.CodeInvalidArgument)
	}
	if _, err := Query(snap, "", "invalid_kind"); model.CodeOf(err) != model.CodeInvalidArgument {
		t.Errorf("invalid kind code = %d, want %d", model.CodeOf(err), model.CodeInvalidArgument)
	}
}

func TestSnapshotAndSessionPersistence(t *testing.T) {
	store := porttest.NewMemStore()
	now := time.Date(2026, 12, 13, 12, 0, 0, 0, time.Local)

	// 无快照时返回 CodeSnapshotMissing + ErrSnapshotAbsent
	if _, err := LoadSnapshot(store); model.CodeOf(err) != model.CodeSnapshotMissing || !errors.Is(err, ErrSnapshotAbsent) {
		t.Fatalf("absent snapshot err = %v (code=%d)", err, model.CodeOf(err))
	}

	snap := &Snapshot{
		Version:  SnapshotVersion,
		SyncedAt: now,
		Summary: model.TenSkillsSummary{
			BaseScore:  100,
			TotalScore: 120,
			Modules:    []model.TenSkillsModule{{Key: "dy", Name: "德育", Total: 32, ScoreLine: 32, Met: true}},
		},
		Items: []model.TenSkillsItem{},
	}
	if err := SaveSnapshot(store, snap); err != nil {
		t.Fatalf("SaveSnapshot: %v", err)
	}
	loaded, err := LoadSnapshot(store)
	if err != nil {
		t.Fatalf("LoadSnapshot: %v", err)
	}
	if loaded.Summary.TotalScore != 120 || len(loaded.Summary.Modules) != 1 {
		t.Errorf("loaded = %+v", loaded)
	}

	// 版本不匹配直接丢弃报错（3003，且非 ErrSnapshotAbsent）
	oldVer := *snap
	oldVer.Version = SnapshotVersion + 99
	if err := SaveSnapshot(store, &oldVer); err != nil {
		t.Fatalf("SaveSnapshot oldVer: %v", err)
	}
	if _, err := LoadSnapshot(store); model.CodeOf(err) != model.CodeSnapshotMissing || errors.Is(err, ErrSnapshotAbsent) {
		t.Fatalf("version mismatch err = %v (code=%d)", err, model.CodeOf(err))
	}

	if err := ClearSnapshot(store); err != nil {
		t.Fatalf("ClearSnapshot: %v", err)
	}
	if _, err := LoadSnapshot(store); !errors.Is(err, ErrSnapshotAbsent) {
		t.Fatalf("after ClearSnapshot err = %v", err)
	}

	// Session 存取与清理
	if _, err := LoadSession(store); !errors.Is(err, core.ErrKeyNotFound) {
		t.Fatalf("absent session err = %v", err)
	}
	wantCookies := map[string]string{
		SessionCookie:       testSessionVal,
		PortalSessionCookie: "portal-1",
	}
	if err := SaveSession(store, now, wantCookies); err != nil {
		t.Fatalf("SaveSession: %v", err)
	}
	gotCookies, err := LoadSession(store)
	if err != nil {
		t.Fatalf("LoadSession: %v", err)
	}
	if gotCookies[SessionCookie] != testSessionVal || gotCookies[PortalSessionCookie] != "portal-1" {
		t.Errorf("loaded cookies mismatch")
	}
	if err := ClearSession(store); err != nil {
		t.Fatalf("ClearSession: %v", err)
	}
	if _, err := LoadSession(store); !errors.Is(err, core.ErrKeyNotFound) {
		t.Fatalf("after ClearSession err = %v", err)
	}
}

func TestIsAliveChecksGetUserMsg(t *testing.T) {
	status := http.StatusOK
	body := fmt.Sprintf(`{"code":"200","data":{"cardNum":%q}}`, testStuID)
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(status)
		_, _ = w.Write([]byte(body))
	}))
	defer srv.Close()

	c := NewClient(noRedirDoer{Client: &http.Client{}}, fixedClock(), srv.URL)
	if alive, err := c.IsAlive(context.Background()); err != nil || alive {
		t.Fatalf("无 Cookie 时 IsAlive = %v, err = %v", alive, err)
	}

	c.SetCookies(map[string]string{SessionCookie: testSessionVal})
	if alive, err := c.IsAlive(context.Background()); err != nil || !alive {
		t.Fatalf("有效会话 IsAlive = %v, err = %v", alive, err)
	}

	body = `{"code":"500","msg":"登陆失败,请校验卡号密码"}`
	if alive, err := c.IsAlive(context.Background()); err != nil || alive {
		t.Fatalf("HTTP 200 code:500 IsAlive = %v, err = %v", alive, err)
	}

	status = http.StatusUnauthorized
	body = `{"code":"1001","msg":"登录超时！"}`
	if alive, err := c.IsAlive(context.Background()); err != nil || alive {
		t.Fatalf("HTTP 401 IsAlive = %v, err = %v", alive, err)
	}
}

func TestExtractMetaRefreshURLVariants(t *testing.T) {
	cases := []struct {
		name    string
		html    string
		baseURL string
		want    string
		ok      bool
	}{
		{
			name:    "standard_with_entity",
			html:    `<meta http-equiv="refresh" content="0;URL=https://aic.gdkm.edu.cn/SXQN1/api/login/Page_Load?sid=1&amp;ticket=abc" />`,
			baseURL: "https://aic.gdkm.edu.cn/xsgl/xs/index/ilogin/slogin.aspx",
			want:    "https://aic.gdkm.edu.cn/SXQN1/api/login/Page_Load?sid=1&ticket=abc",
			ok:      true,
		},
		{
			name:    "reversed_attrs_relative",
			html:    `<meta content='0; url=/SXQN1/api/login/Page_Load?sid=1&amp;ticket=xyz' http-equiv='Refresh'>`,
			baseURL: "https://aic.gdkm.edu.cn/xsgl/xs/index/ilogin/slogin.aspx",
			want:    "https://aic.gdkm.edu.cn/SXQN1/api/login/Page_Load?sid=1&ticket=xyz",
			ok:      true,
		},
		{
			name:    "missing_meta",
			html:    `<html><body>no redirect</body></html>`,
			baseURL: "https://aic.gdkm.edu.cn/",
			want:    "",
			ok:      false,
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			got, ok := ExtractMetaRefreshURL(tc.html, tc.baseURL)
			if ok != tc.ok || got != tc.want {
				t.Errorf("got (%q, %v), want (%q, %v)", got, ok, tc.want, tc.ok)
			}
		})
	}
}
