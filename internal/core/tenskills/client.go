package tenskills

import (
	"context"
	"fmt"
	"net/http"
	"net/url"
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// Client 管理十项全能 SSO 登录、独立会话 Cookie 与数据同步拉取。
type Client struct {
	doer    core.HTTPDoer
	clock   core.Clock
	casBase string
	cookies map[string]string
}

// NewClient 构造十项全能客户端；casBase 为空时使用实测默认值 CASBase。
func NewClient(doer core.HTTPDoer, clock core.Clock, casBase string) *Client {
	if casBase == "" {
		casBase = CASBase
	}
	return &Client{
		doer:    doer,
		clock:   clock,
		casBase: strings.TrimRight(casBase, "/"),
		cookies: map[string]string{},
	}
}

// CASBase 返回规范化后的站点根地址。
func (c *Client) CASBase() string { return c.casBase }

// SetCookies 注入已有会话 Cookie。
func (c *Client) SetCookies(cookies map[string]string) {
	c.cookies = make(map[string]string, len(cookies))
	for k, v := range cookies {
		if v != "" {
			c.cookies[k] = v
		}
	}
}

// Cookies 返回当前会话 Cookie 的副本；调用方按凭据对待（P6）。
func (c *Client) Cookies() map[string]string {
	out := make(map[string]string, len(c.cookies))
	for k, v := range c.cookies {
		out[k] = v
	}
	return out
}

// SessionCookieNames 仅返回 Cookie 名称列表（不含值，用于诊断）。
func (c *Client) SessionCookieNames() []string {
	out := make([]string, 0, len(c.cookies))
	for k := range c.cookies {
		out = append(out, k)
	}
	return out
}

// HasSession 判断十项全能核心会话 Cookie（.AspNetCore.Session）是否存在。
func (c *Client) HasSession() bool {
	return c.cookies[SessionCookie] != ""
}

// IsAlive 探测当前十项全能会话是否仍然有效（校验 Login/getUserMsg）。
func (c *Client) IsAlive(ctx context.Context) (bool, error) {
	if !c.HasSession() {
		return false, nil
	}
	raw, err := c.getAPI(ctx, UserMsgPath)
	if err != nil {
		if model.CodeOf(err) == model.CodeSessionExpired {
			return false, nil
		}
		return false, err
	}
	if _, err := ParseUserMsg(raw); err != nil {
		if model.CodeOf(err) == model.CodeSessionExpired {
			return false, nil
		}
		return false, err
	}
	return true, nil
}

// Sync 拉取当前登录本人的十项全能总览、五育明细、学分置换预警与全部必修项目明细，产出不含个人隐私的快照。
//
// expectedStudentID 非空时强制与 getUserMsg 返回的 cardNum 校验一致，不一致一律报 3002 防止串号或代查（P3）。
func (c *Client) Sync(ctx context.Context, expectedStudentID string) (*Snapshot, error) {
	if c.clock == nil {
		return nil, model.NewError(model.CodeInvalidArgument, "缺少时钟端口")
	}
	now := c.clock.Now()

	// 1. 拉取当前登录用户并校验本人学号（严禁由外部传入自定义 stuCard）。
	userRaw, err := c.getAPI(ctx, UserMsgPath)
	if err != nil {
		return nil, err
	}
	cardNum, err := ParseUserMsg(userRaw)
	if err != nil {
		return nil, err
	}
	if expected := strings.TrimSpace(expectedStudentID); expected != "" && cardNum != expected {
		return nil, model.NewError(model.CodeSessionExpired, "十项全能会话账号与当前配置不一致，需要重新登录")
	}

	// 2. 拉取第二课堂成绩单详情（五育汇总 + 五级排名 + 常规五育积分明细）。
	reportPath := SchoolReportDetailPath + "?stuCard=" + url.QueryEscape(cardNum)
	reportRaw, err := c.getAPI(ctx, reportPath)
	if err != nil {
		return nil, err
	}
	reportRes, err := ParseSchoolReport(reportRaw)
	if err != nil {
		return nil, err
	}

	// 3. 拉取学分置换缺分与必修未修预警（必须传本人真实学号，不可传 "_"；若为 3002 必须上抛）。
	var warning model.TenSkillsWarning
	warnPath := WarningMsgPath + "?stuCard=" + url.QueryEscape(cardNum)
	warnRaw, warnErr := c.getAPI(ctx, warnPath)
	if warnErr != nil {
		if model.CodeOf(warnErr) == model.CodeSessionExpired || ctx.Err() != nil {
			return nil, warnErr
		}
	} else {
		parsedWarn, parseErr := ParseWarningMsg(warnRaw)
		if parseErr != nil {
			if model.CodeOf(parseErr) == model.CodeSessionExpired {
				return nil, parseErr
			}
		} else {
			scrubWarningIdentity(&parsedWarn, cardNum)
			warning = parsedWarn
		}
	}

	// 4. 分页拉全必修项目明细（上限 MaxBxPages 页防死循环）。
	requiredItems := make([]model.TenSkillsItem, 0)
	totalCount := 0
	for pageNum := 1; pageNum <= MaxBxPages; pageNum++ {
		q := url.Values{
			"page":  {strconv.Itoa(pageNum)},
			"limit": {strconv.Itoa(DefaultPageSize)},
		}
		bxRaw, err := c.getAPI(ctx, BxDetailPath+"?"+q.Encode())
		if err != nil {
			return nil, err
		}
		pageRes, err := ParseBxDetailPage(bxRaw)
		if err != nil {
			return nil, err
		}
		if pageNum == 1 {
			totalCount = pageRes.TotalCount
		}
		requiredItems = append(requiredItems, pageRes.Items...)

		if len(pageRes.Items) == 0 {
			break
		}
		if totalCount > 0 && len(requiredItems) >= totalCount {
			break
		}
		if totalCount == 0 && len(pageRes.Items) < DefaultPageSize {
			break
		}
		if pageNum == MaxBxPages && totalCount > 0 && len(requiredItems) < totalCount {
			return nil, model.NewError(model.CodeMalformedResponse, "十项全能必修项目分页页数超出上限，请稍后重试")
		}
	}

	allItems := make([]model.TenSkillsItem, 0, len(reportRes.RegularItems)+len(requiredItems))
	allItems = append(allItems, reportRes.RegularItems...)
	allItems = append(allItems, requiredItems...)

	return &Snapshot{
		Version:       SnapshotVersion,
		SyncedAt:      now,
		Summary:       reportRes.Summary,
		Warning:       warning,
		RegularCount:  len(reportRes.RegularItems),
		RequiredCount: len(requiredItems),
		Items:         allItems,
	}, nil
}

// getAPI 发送十项全能 API GET 请求，把 HTTP 401 统一映射为 3002（api-docs/007-ten-skills）。
func (c *Client) getAPI(ctx context.Context, path string) ([]byte, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.casBase+path, nil)
	if err != nil {
		return nil, model.WrapError(model.CodeNetworkDown, "构造十项全能接口请求失败", err)
	}
	req.Header.Set("User-Agent", defaultUserAgent)

	_, status, body, err := c.doFollow(ctx, req)
	if err != nil {
		return nil, err
	}
	if status == http.StatusUnauthorized {
		return nil, model.NewError(model.CodeSessionExpired, "十项全能会话已超时，需要重新登录")
	}
	if status >= 400 {
		return nil, model.NewError(model.CodeNetworkDown, fmt.Sprintf("十项全能接口返回 HTTP %d", status))
	}
	return body, nil
}
