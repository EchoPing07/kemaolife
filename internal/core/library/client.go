package library

import (
	"context"
	"net/http"
	"net/url"
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// SearchParams 是公开书目检索的输入参数。
type SearchParams struct {
	Keyword       string
	Field         string
	AvailableOnly bool
	BranchID      string
	Page          int
	PageSize      int
}

// Client 管理图书馆 OPAC 公开查询、DES-ECB 认证、独立会话与个人借阅/书架同步及写操作。
type Client struct {
	doer     core.HTTPDoer
	clock    core.Clock
	opacBase string
	cookies  map[string]string
}

// NewClient 构造图书馆客户端；opacBase 为空时使用实测默认值 OPACBase。
func NewClient(doer core.HTTPDoer, clock core.Clock, opacBase string) *Client {
	if strings.TrimSpace(opacBase) == "" {
		opacBase = OPACBase
	}
	return &Client{
		doer:     doer,
		clock:    clock,
		opacBase: strings.TrimRight(strings.TrimSpace(opacBase), "/"),
		cookies:  map[string]string{},
	}
}

// OPACBase 返回规范化后的 OPAC 站点根地址。
func (c *Client) OPACBase() string { return c.opacBase }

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

// HasSession 判断 OPAC 核心会话 Cookie（ASP.NET_SessionId）是否存在。
func (c *Client) HasSession() bool {
	return c.cookies[SessionCookie] != ""
}

// FetchHotKeywords 获取近一月热门检索词（公开接口，无需登录）。
func (c *Client) FetchHotKeywords(ctx context.Context) ([]model.LibraryHotKeyword, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.opacBase+HotKeywordsPath, nil)
	if err != nil {
		return nil, model.WrapError(model.CodeNetworkDown, "构造热门检索词请求失败", err)
	}
	doc, err := c.doPublic(ctx, req)
	if err != nil {
		return nil, err
	}
	return ParseHotKeywords(doc)
}

// Search 执行公开书目简单检索（GET /SMJS/tableResultDetail，无需登录）。
func (c *Client) Search(ctx context.Context, p SearchParams) (model.LibrarySearchResult, error) {
	keyword := strings.TrimSpace(p.Keyword)
	if keyword == "" {
		return model.LibrarySearchResult{}, model.NewError(model.CodeInvalidArgument, "检索关键词不能为空")
	}
	canonicalField, col, ok := SearchFieldColumn(p.Field)
	if !ok {
		return model.LibrarySearchResult{}, model.NewError(model.CodeInvalidArgument,
			"不支持的检索字段，请使用 title/any_title/author/subject/isbn/call_no/class_no/barcode")
	}
	page := p.Page
	if page < 0 {
		return model.LibrarySearchResult{}, model.NewError(model.CodeInvalidArgument, "页码必须为正整数")
	}
	if page == 0 {
		page = 1
	}
	pageSize := p.PageSize
	if !IsAllowedPageSize(pageSize) {
		return model.LibrarySearchResult{}, model.NewError(model.CodeInvalidArgument,
			"每页条数仅支持 20/30/50/100/200/500")
	}
	if pageSize == 0 {
		pageSize = DefaultPageSize
	}

	branch, err := ResolveBranch(p.BranchID)
	if err != nil {
		return model.LibrarySearchResult{}, err
	}

	ltzt := "1"
	if p.AvailableOnly {
		ltzt = "0"
	}

	// 注意：SearchColunm 为服务端原始拼写（n 在 m 前），必须原样发送（api-docs/008 §4.1）。
	q := url.Values{
		"marc_ctype":   {"0"},
		"SearchColunm": {col},
		"match_flag":   {"2"},
		"ltzt":         {ltzt},
		"js":           {"0"},
		"strText":      {keyword},
		"branchid":     {branch.ID},
		"PageIndex":    {strconv.Itoa(page)},
		"SetTakeNum":   {strconv.Itoa(pageSize)},
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.opacBase+SearchPath+"?"+q.Encode(), nil)
	if err != nil {
		return model.LibrarySearchResult{}, model.WrapError(model.CodeNetworkDown, "构造书目检索请求失败", err)
	}
	doc, err := c.doPublic(ctx, req)
	if err != nil {
		return model.LibrarySearchResult{}, err
	}
	items, totalPages, err := ParseSearchResult(doc, page)
	if err != nil {
		return model.LibrarySearchResult{}, err
	}
	return model.LibrarySearchResult{
		Keyword:       keyword,
		Field:         canonicalField,
		AvailableOnly: p.AvailableOnly,
		BranchID:      branch.ID,
		Page:          page,
		TotalPages:    totalPages,
		PageSize:      pageSize,
		Items:         items,
	}, nil
}

// FetchBookDetail 获取公开书目详情与全部分馆馆藏复本（无需登录）。
func (c *Client) FetchBookDetail(ctx context.Context, refcode string) (model.LibraryBookDetail, error) {
	code := strings.TrimSpace(refcode)
	if code == "" {
		return model.LibraryBookDetail{}, model.NewError(model.CodeInvalidArgument, "缺少书目 refcode")
	}

	q := url.Values{"refcode": {code}}
	detailReq, err := http.NewRequestWithContext(ctx, http.MethodGet, c.opacBase+DetailPath+"?"+q.Encode(), nil)
	if err != nil {
		return model.LibraryBookDetail{}, model.WrapError(model.CodeNetworkDown, "构造书目详情请求失败", err)
	}
	detailDoc, err := c.doPublic(ctx, detailReq)
	if err != nil {
		return model.LibraryBookDetail{}, err
	}
	detail, err := ParseBookDetail(code, detailDoc)
	if err != nil {
		return model.LibraryBookDetail{}, err
	}

	holdReq, err := http.NewRequestWithContext(ctx, http.MethodGet, c.opacBase+HoldingsPath+"?"+q.Encode(), nil)
	if err != nil {
		return model.LibraryBookDetail{}, model.WrapError(model.CodeNetworkDown, "构造馆藏复本请求失败", err)
	}
	holdRaw, err := c.doPublic(ctx, holdReq)
	if err != nil {
		return model.LibraryBookDetail{}, err
	}
	holdings, err := ParseHoldings([]byte(holdRaw))
	if err != nil {
		return model.LibraryBookDetail{}, err
	}

	availCount := 0
	for _, h := range holdings {
		if h.Available {
			availCount++
		}
		if detail.CallNo == "" && h.CallNo != "" {
			detail.CallNo = h.CallNo
		}
	}
	detail.TotalCopies = len(holdings)
	detail.AvailableCopies = availCount
	detail.Holdings = holdings
	return detail, nil
}

// FetchLoans 拉取当前在借列表（需登录；未登录 302 -> /WDTSG/Login 统一报 3002）。
func (c *Client) FetchLoans(ctx context.Context) ([]model.LibraryLoan, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.opacBase+LoansPath, nil)
	if err != nil {
		return nil, model.WrapError(model.CodeNetworkDown, "构造当前借阅请求失败", err)
	}
	doc, err := c.doProtected(ctx, req)
	if err != nil {
		return nil, err
	}
	return ParseLoans(doc)
}

// FetchHistory 分页拉取全部借阅历史（需登录；未登录报 3002）。
func (c *Client) FetchHistory(ctx context.Context) ([]model.LibraryBorrowHistoryItem, error) {
	all := make([]model.LibraryBorrowHistoryItem, 0)
	for page := 1; page <= MaxHistoryPages; page++ {
		q := url.Values{
			"PageIndex":  {strconv.Itoa(page)},
			"SetTakeNum": {strconv.Itoa(HistoryPageSize)},
		}
		req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.opacBase+HistoryPath+"?"+q.Encode(), nil)
		if err != nil {
			return nil, model.WrapError(model.CodeNetworkDown, "构造借阅历史请求失败", err)
		}
		doc, err := c.doProtected(ctx, req)
		if err != nil {
			return nil, err
		}
		items, _, totalPages, err := ParseHistoryPage(doc)
		if err != nil {
			return nil, err
		}
		all = append(all, items...)
		if len(items) == 0 || totalPages <= page {
			break
		}
	}
	return all, nil
}

// FetchShelves 拉取个人书架列表及各书架内全部书目（需登录；未登录报 3002）。
func (c *Client) FetchShelves(ctx context.Context) ([]model.LibraryShelf, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.opacBase+ShelvesPath, nil)
	if err != nil {
		return nil, model.WrapError(model.CodeNetworkDown, "构造个人书架请求失败", err)
	}
	doc, err := c.doProtected(ctx, req)
	if err != nil {
		return nil, err
	}
	shelves, err := ParseShelves(doc)
	if err != nil {
		return nil, err
	}

	for i := range shelves {
		if shelves[i].ID == "" {
			continue
		}
		items, err := c.FetchShelfItems(ctx, shelves[i].ID)
		if err != nil {
			return nil, err
		}
		shelves[i].Items = items
		shelves[i].BookCount = len(items)
	}
	return shelves, nil
}

// FetchShelfItems 分页拉取指定书架内的全部书目（需登录；未登录报 3002）。
func (c *Client) FetchShelfItems(ctx context.Context, shelfID string) ([]model.LibraryShelfItem, error) {
	sid := strings.TrimSpace(shelfID)
	if sid == "" {
		return nil, model.NewError(model.CodeInvalidArgument, "缺少书架 ID")
	}
	all := make([]model.LibraryShelfItem, 0)
	for page := 1; page <= MaxShelfPages; page++ {
		q := url.Values{
			"bsrefcode":  {sid},
			"PageIndex":  {strconv.Itoa(page)},
			"SetTakeNum": {strconv.Itoa(HistoryPageSize)},
		}
		req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.opacBase+ShelfItemsPath+"?"+q.Encode(), nil)
		if err != nil {
			return nil, model.WrapError(model.CodeNetworkDown, "构造书架明细请求失败", err)
		}
		doc, err := c.doProtected(ctx, req)
		if err != nil {
			return nil, err
		}
		items, _, totalPages, err := ParseShelfItemsPage(doc)
		if err != nil {
			return nil, err
		}
		all = append(all, items...)
		if len(items) == 0 || totalPages <= page {
			break
		}
	}
	return all, nil
}

// FetchDetailShelves 拉取详情页书架下拉列表（POST /SJXQ/getMySJ）。
//
// 协议陷阱（api-docs/008 §3.2）：未登录时 /SJXQ/getMySJ 仍返回 200 []，
// 调用前必须先验证 getLoading == "1"，否则统一报 3002。
func (c *Client) FetchDetailShelves(ctx context.Context) ([]DetailShelfOption, error) {
	if err := c.requireAlive(ctx); err != nil {
		return nil, err
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, c.opacBase+DetailShelvesPath, nil)
	if err != nil {
		return nil, model.WrapError(model.CodeNetworkDown, "构造详情页书架请求失败", err)
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	body, err := c.doProtected(ctx, req)
	if err != nil {
		return nil, err
	}
	return ParseDetailShelves([]byte(body))
}

// Sync 同步当前登录本人的在借、借阅历史与全部个人书架及架内书目，产出不含 Cookie 与读者资料的快照。
func (c *Client) Sync(ctx context.Context) (*Snapshot, error) {
	if c.clock == nil {
		return nil, model.NewError(model.CodeInvalidArgument, "缺少时钟端口")
	}
	now := c.clock.Now()

	loans, err := c.FetchLoans(ctx)
	if err != nil {
		return nil, err
	}
	history, err := c.FetchHistory(ctx)
	if err != nil {
		return nil, err
	}
	shelves, err := c.FetchShelves(ctx)
	if err != nil {
		return nil, err
	}

	return &Snapshot{
		Version:  SnapshotVersion,
		SyncedAt: now,
		Loans:    loans,
		History:  history,
		Shelves:  shelves,
	}, nil
}

// RenewLoan 续借指定在借记录（GET /WDTSG/dqjy?action=xj&refcode=<renewRefcode>）。
func (c *Client) RenewLoan(ctx context.Context, renewRefcode string) error {
	code := strings.TrimSpace(renewRefcode)
	if code == "" {
		return model.NewError(model.CodeInvalidArgument, "缺少续借标识 refcode")
	}
	q := url.Values{
		"action":  {"xj"},
		"refcode": {code},
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, c.opacBase+LoansPath+"?"+q.Encode(), nil)
	if err != nil {
		return model.WrapError(model.CodeNetworkDown, "构造续借请求失败", err)
	}
	body, err := c.doProtected(ctx, req)
	if err != nil {
		return err
	}
	if strings.TrimSpace(body) != "" {
		return sanitizeRenewError(body)
	}
	return nil
}

// CreateShelf 新建个人书架（POST /WDTSG/wdsj: action=add&name=...&cment=...）。
func (c *Client) CreateShelf(ctx context.Context, name, remark string) error {
	trimmedName := strings.TrimSpace(name)
	if trimmedName == "" {
		return model.NewError(model.CodeInvalidArgument, "书架名称不能为空")
	}
	form := url.Values{
		"action": {"add"},
		"name":   {trimmedName},
		"cment":  {strings.TrimSpace(remark)},
	}
	return c.postShelfAction(ctx, ShelvesPath, form)
}

// UpdateShelf 编辑个人书架名称与备注（POST /WDTSG/wdsj: action=edit&name=...&cment=...&refcode=...）。
func (c *Client) UpdateShelf(ctx context.Context, shelfID, name, remark string) error {
	sid := strings.TrimSpace(shelfID)
	trimmedName := strings.TrimSpace(name)
	if sid == "" {
		return model.NewError(model.CodeInvalidArgument, "缺少书架 ID")
	}
	if trimmedName == "" {
		return model.NewError(model.CodeInvalidArgument, "书架名称不能为空")
	}
	form := url.Values{
		"action":  {"edit"},
		"name":    {trimmedName},
		"cment":   {strings.TrimSpace(remark)},
		"refcode": {sid},
	}
	return c.postShelfAction(ctx, ShelvesPath, form)
}

// DeleteShelf 删除个人书架（POST /WDTSG/wdsj: action=del&refcode=...）。
func (c *Client) DeleteShelf(ctx context.Context, shelfID string) error {
	sid := strings.TrimSpace(shelfID)
	if sid == "" {
		return model.NewError(model.CodeInvalidArgument, "缺少书架 ID")
	}
	form := url.Values{
		"action":  {"del"},
		"refcode": {sid},
	}
	return c.postShelfAction(ctx, ShelvesPath, form)
}

// AddBookToShelf 收藏书目至指定书架（POST /SJXQ/insertMySJ: sjRefcode=...&refcode=...）。
//
// 协议陷阱（api-docs/008 §3.2）：未登录时 /SJXQ/insertMySJ 仍返回 200 ""（与成功完全一致），
// 提交前必须先验证 GET /WDTSG/LoginWindow?action=getLoading == "1"，否则统一报 3002。
func (c *Client) AddBookToShelf(ctx context.Context, shelfID, bookRefcode string) error {
	sid := strings.TrimSpace(shelfID)
	bcode := strings.TrimSpace(bookRefcode)
	if sid == "" {
		return model.NewError(model.CodeInvalidArgument, "缺少目标书架 ID")
	}
	if bcode == "" {
		return model.NewError(model.CodeInvalidArgument, "缺少书目 refcode")
	}
	if err := c.requireAlive(ctx); err != nil {
		return err
	}
	form := url.Values{
		"sjRefcode": {sid},
		"refcode":   {bcode},
	}
	return c.postShelfAction(ctx, InsertShelfPath, form)
}

// RemoveBookFromShelf 从指定书架移出单本书（POST /WDTSG/wdsjmx?bsrefcode=<shelfId>: action=del&refcode=<itemId>）。
func (c *Client) RemoveBookFromShelf(ctx context.Context, shelfID, itemID string) error {
	sid := strings.TrimSpace(shelfID)
	iid := strings.TrimSpace(itemID)
	if sid == "" {
		return model.NewError(model.CodeInvalidArgument, "缺少书架 ID")
	}
	if iid == "" {
		return model.NewError(model.CodeInvalidArgument, "缺少书架条目 ID")
	}
	q := url.Values{"bsrefcode": {sid}}
	form := url.Values{
		"action":  {"del"},
		"refcode": {iid},
	}
	return c.postShelfAction(ctx, ShelfItemsPath+"?"+q.Encode(), form)
}

func (c *Client) postShelfAction(ctx context.Context, path string, form url.Values) error {
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, c.opacBase+path, strings.NewReader(form.Encode()))
	if err != nil {
		return model.WrapError(model.CodeNetworkDown, "构造书架操作请求失败", err)
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	body, err := c.doProtected(ctx, req)
	if err != nil {
		return err
	}
	if strings.TrimSpace(body) != "" {
		return sanitizeShelfError(body)
	}
	return nil
}

func (c *Client) requireAlive(ctx context.Context) error {
	alive, err := c.IsAlive(ctx)
	if err != nil {
		return err
	}
	if !alive {
		return model.NewError(model.CodeSessionExpired, "图书馆会话已失效，请重新登录")
	}
	return nil
}
