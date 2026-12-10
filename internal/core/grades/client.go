package grades

import (
	"context"
	"net/url"
	"strconv"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// Client 通过 jwauth 访问教务课程成绩接口。
type Client struct {
	auth  *jwauth.Client
	clock core.Clock
}

// NewClient 构造课程成绩客户端；casBase / jsbBase 为空时用实测默认值。
func NewClient(doer core.HTTPDoer, clock core.Clock, casBase, jsbBase string) *Client {
	return &Client{
		auth:  jwauth.NewClient(doer, casBase, jsbBase),
		clock: clock,
	}
}

// SetCookies 注入已有教务会话 Cookie。
func (c *Client) SetCookies(cookies map[string]string) {
	c.auth.SetCookies(cookies)
}

// Cookies 返回当前教务会话 Cookie 的副本；调用方按凭据对待（P6）。
func (c *Client) Cookies() map[string]string {
	return c.auth.Cookies()
}

// HasSession 判断 jsxsd 会话 Cookie 是否齐全。
func (c *Client) HasSession() bool {
	return c.auth.HasSession()
}

// Login 走统一 CAS 登录。
func (c *Client) Login(ctx context.Context, user, password string) error {
	return c.auth.Login(ctx, user, password)
}

// IsAlive 探测当前教务会话是否仍然有效。
func (c *Client) IsAlive(ctx context.Context) (bool, error) {
	return c.auth.IsAlive(ctx)
}

// Sync 分页拉取全部学期课程成绩，产出独立成绩快照（不含 Cookie 与内部 ID）。
func (c *Client) Sync(ctx context.Context) (*Snapshot, error) {
	now := c.clock.Now()

	var (
		allItems   = make([]model.GradeItem, 0)
		summary    model.GradeSummary
		hasSummary bool
		totalCount int
	)

	headers := map[string]string{
		"X-Requested-With": "XMLHttpRequest",
		"Referer":          c.auth.JSBBase() + RefererPath,
	}

	for pageNum := 1; pageNum <= MaxPages; pageNum++ {
		q := url.Values{
			"kksj":     {""},
			"xsfs":     {"all"},
			"sfxsbcxq": {"1"},
			"pageNum":  {strconv.Itoa(pageNum)},
			"pageSize": {strconv.Itoa(DefaultPageSize)},
		}
		raw, err := c.auth.GetWithHeaders(ctx, c.auth.JSBBase(), ListPath+"?"+q.Encode(), headers)
		if err != nil {
			return nil, err
		}
		page, err := ParsePage([]byte(raw))
		if err != nil {
			return nil, err
		}
		if pageNum == 1 {
			totalCount = page.TotalCount
		}
		if !hasSummary && page.HasSummary {
			summary = page.Summary
			hasSummary = true
		}
		allItems = append(allItems, page.Items...)

		if len(page.Items) == 0 || len(allItems) >= totalCount {
			break
		}
		if pageNum == MaxPages && len(allItems) < totalCount {
			return nil, model.NewError(model.CodeMalformedResponse,
				"成绩分页页数超出上限，请稍后重试")
		}
	}

	return &Snapshot{
		Version:  SnapshotVersion,
		SyncedAt: now,
		Summary:  summary,
		Items:    allItems,
	}, nil
}
