package classroom

import (
	"context"
	"net/url"
	"strconv"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// QueryParams 是空教室实时查询的领域入参。
type QueryParams struct {
	Term         string
	PeriodModeID string
	CampusID     string
	CampusName   string
	BuildingID   string
	BuildingName string
	Week         int
	Weekday      int
	Date         string
	Slots        []string
	Keyword      string
}

type normalizedQuery struct {
	term         string
	periodModeID string
	campusID     string
	campusName   string
	buildingID   string
	buildingName string
	mode         string
	jyms         string
	week         int
	weekday      int
	date         string
	slots        []string
	keyword      string
}

// Client 通过 jwauth 访问教务空教室相关接口。
type Client struct {
	auth  *jwauth.Client
	clock core.Clock
}

// NewClient 构造空教室客户端；casBase / jsbBase 为空时使用实测默认值。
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

// IsAlive 探测当前教务会话是否仍然有效（满足 app.runJWSync 所需接口）。
func (c *Client) IsAlive(ctx context.Context) (bool, error) {
	return c.auth.IsAlive(ctx)
}

// CheckAlive 是 IsAlive 的语义别名，探测当前教务会话是否仍然有效。
func (c *Client) CheckAlive(ctx context.Context) (bool, error) {
	return c.auth.IsAlive(ctx)
}

// FetchMeta 拉取 /jsxsd/kbxx/jsjy_query 页面并解析当前学期、默认节次模式与校区列表。
func (c *Client) FetchMeta(ctx context.Context) (*MetaCache, error) {
	headers := map[string]string{
		"Referer": c.auth.JSBBase() + jwauth.HomePath,
	}
	body, err := c.auth.GetWithHeaders(ctx, c.auth.JSBBase(), QueryPagePath, headers)
	if err != nil {
		return nil, err
	}
	term, periodModeID, campuses, err := ParseMetaHTML(body)
	if err != nil {
		return nil, err
	}
	return &MetaCache{
		Version:           MetaVersion,
		Term:              term,
		PeriodModeID:      periodModeID,
		Campuses:          campuses,
		BuildingsByCampus: map[string][]model.ClassroomOption{},
		UpdatedAt:         c.now(),
	}, nil
}

// FetchBuildings 按校区编号级联拉取教学楼列表（GET /jsxsd/kbxx/jsjy_processAjax?requestType=jxl&xqid=...）。
func (c *Client) FetchBuildings(ctx context.Context, campusID string) ([]model.ClassroomOption, error) {
	campusID = strings.TrimSpace(campusID)
	if campusID == "" {
		return nil, model.NewError(model.CodeInvalidArgument, "缺少校区编号")
	}

	q := url.Values{
		"requestType": {RequestTypeBuilding},
		"xqid":        {campusID},
	}
	headers := map[string]string{
		"X-Requested-With": "XMLHttpRequest",
		"Referer":          c.auth.JSBBase() + QueryPagePath,
	}
	raw, err := c.auth.GetWithHeaders(ctx, c.auth.JSBBase(), ProcessAjaxPath+"?"+q.Encode(), headers)
	if err != nil {
		return nil, err
	}
	return ParseBuildingsJSON([]byte(raw))
}

// QueryEmpty 实时查询指定时间槽（单日）全部空闲教室（POST /jsxsd/kbxx/jsjy_query2）。
//
// 严格支持 jyms=0（Week+Weekday）与 jyms=1（Date，startdate=enddate=date）二选一，
// 限制至少 1 个合法大节编码；所有选中槽位均为 null 或 "" 才判定为空闲。
func (c *Client) QueryEmpty(ctx context.Context, req QueryParams) (model.ClassroomReport, error) {
	norm, err := validateQueryParams(req)
	if err != nil {
		return model.ClassroomReport{}, err
	}

	var selectZc, selectXq, startDate, endDate string
	if norm.mode == ModeWeek {
		selectZc = strconv.Itoa(norm.week)
		selectXq = strconv.Itoa(norm.weekday)
	} else {
		startDate = norm.date
		endDate = norm.date
	}

	form := url.Values{
		"xnxqh":      {norm.term},
		"jyms":       {norm.jyms},
		"kbjcmsid":   {norm.periodModeID},
		"xqbh":       {norm.campusID},
		"jxqbh":      {""},
		"jxlbh":      {norm.buildingID},
		"jsbh":       {""},
		"jslx":       {""},
		"bjfh":       {DefaultCompareEqual},
		"rnrs":       {""},
		"yx":         {""},
		"selectZc":   {selectZc},
		"selectXq":   {selectXq},
		"selectJc":   {strings.Join(norm.slots, ",")},
		"startdate":  {startDate},
		"enddate":    {endDate},
		"syjs0601id": {""},
		"typewhere":  {TypeWhereJSZQ},
		"qsxq":       {DefaultStartWeekday},
	}
	headers := map[string]string{
		"Content-Type":     "application/x-www-form-urlencoded; charset=UTF-8",
		"X-Requested-With": "XMLHttpRequest",
		"Referer":          c.auth.JSBBase() + QueryPagePath,
	}

	raw, err := c.auth.PostForm(ctx, c.auth.JSBBase(), QueryMatrixPath, form, headers)
	if err != nil {
		return model.ClassroomReport{}, err
	}

	parsed, err := ParseQueryMatrix([]byte(raw), norm.slots, norm.keyword)
	if err != nil {
		return model.ClassroomReport{}, err
	}

	return model.ClassroomReport{
		Term:         norm.term,
		CampusID:     norm.campusID,
		CampusName:   norm.campusName,
		BuildingID:   norm.buildingID,
		BuildingName: norm.buildingName,
		Mode:         norm.mode,
		Week:         norm.week,
		Weekday:      norm.weekday,
		Date:         norm.date,
		Slots:        parsed.Slots,
		TotalCount:   parsed.TotalCount,
		FreeCount:    parsed.FreeCount,
		Items:        parsed.Items,
		CheckedAt:    formatRFC3339(c.now()),
	}, nil
}

func validateQueryParams(req QueryParams) (normalizedQuery, error) {
	term := strings.TrimSpace(req.Term)
	if term == "" {
		return normalizedQuery{}, model.NewError(model.CodeInvalidArgument, "缺少学年学期")
	}

	periodModeID := strings.TrimSpace(req.PeriodModeID)
	if periodModeID == "" {
		periodModeID = DefaultPeriodModeID
	}

	slots, err := NormalizeSlots(req.Slots)
	if err != nil {
		return normalizedQuery{}, err
	}

	dateStr := strings.TrimSpace(req.Date)
	hasDate := dateStr != ""
	hasWeek := req.Week != 0 || req.Weekday != 0

	if hasDate && hasWeek {
		return normalizedQuery{}, model.NewError(model.CodeInvalidArgument,
			"按周查询与按日期查询不能同时指定")
	}
	if !hasDate && !hasWeek {
		return normalizedQuery{}, model.NewError(model.CodeInvalidArgument,
			"请指定周次与星期，或指定查询日期")
	}

	out := normalizedQuery{
		term:         term,
		periodModeID: periodModeID,
		campusID:     strings.TrimSpace(req.CampusID),
		campusName:   strings.TrimSpace(req.CampusName),
		buildingID:   strings.TrimSpace(req.BuildingID),
		buildingName: strings.TrimSpace(req.BuildingName),
		slots:        slots,
		keyword:      strings.TrimSpace(req.Keyword),
	}

	if hasDate {
		parsedDate, parseErr := model.ParseDate(dateStr)
		if parseErr != nil {
			return normalizedQuery{}, model.NewError(model.CodeInvalidArgument,
				"日期格式应为 YYYY-MM-DD")
		}
		out.mode = ModeDate
		out.jyms = JYMSDate
		out.date = parsedDate.String()
		return out, nil
	}

	if req.Week < 1 || req.Week > 30 {
		return normalizedQuery{}, model.NewError(model.CodeInvalidArgument,
			"周次应在 1 到 30 之间")
	}
	if req.Weekday < 1 || req.Weekday > 7 {
		return normalizedQuery{}, model.NewError(model.CodeInvalidArgument,
			"星期应在 1 到 7 之间")
	}
	out.mode = ModeWeek
	out.jyms = JYMSWeek
	out.week = req.Week
	out.weekday = req.Weekday
	return out, nil
}

func (c *Client) now() time.Time {
	if c.clock == nil {
		return time.Time{}
	}
	return c.clock.Now()
}
