package library

import (
	"encoding/json"
	"fmt"
	"html"
	"net/url"
	"regexp"
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// DetailShelfOption 是 /SJXQ/getMySJ 返回的详情页书架下拉选项。
type DetailShelfOption struct {
	ID   string
	Name string
}

var (
	reBookCardStart   = regexp.MustCompile(`(?i)<div\b[^>]*class\s*=\s*["'][^"']*\bbook_list_info\b[^"']*["'][^>]*>`)
	rePageListStart   = regexp.MustCompile(`(?i)<div\b[^>]*class\s*=\s*["'][^"']*\bpagelist\b[^"']*["'][^>]*>`)
	rePageListNums    = regexp.MustCompile(`(?is)页码\s*[：:]\s*<b>\s*(\d+)\s*</b>\s*/\s*<b>\s*(\d+)\s*</b>`)
	reH3              = regexp.MustCompile(`(?is)<h3\b[^>]*>([\s\S]*?)</h3>`)
	reSpan            = regexp.MustCompile(`(?is)<span\b[^>]*>([\s\S]*?)</span>`)
	reAnchorHref      = regexp.MustCompile(`(?is)<a\b[^>]*href\s*=\s*["']([^"']+)["'][^>]*>([\s\S]*?)</a>`)
	reLeadingIndex    = regexp.MustCompile(`^\s*\d+\.\s*`)
	reImgSrc          = regexp.MustCompile(`(?is)<img\b[^>]*src\s*=\s*["']([^"']+)["'][^>]*>`)
	reMyImgTag        = regexp.MustCompile(`(?is)<img\b[^>]*\bid\s*=\s*["']myimg["'][^>]*>`)
	rePara            = regexp.MustCompile(`(?is)<p\b[^>]*>([\s\S]*?)</p>`)
	reTotalCopies     = regexp.MustCompile(`馆藏复本\s*[：:]\s*(\d+)`)
	reAvailCopies     = regexp.MustCompile(`可借复本\s*[：:]\s*(\d+)`)
	reCopiesSpan      = regexp.MustCompile(`(?is)<span\b[^>]*>[^<]*(?:馆藏复本|可借复本)[\s\S]*?</span>`)
	reBrSplit         = regexp.MustCompile(`(?i)<br\s*/?>`)
	reNbspRun         = regexp.MustCompile(`(?i)(?:&nbsp;|\x{00a0}){2,}|\s{2,}`)
	reYearLike        = regexp.MustCompile(`^\d{4}(?:[./-]\d{1,2})?年?$`)
	reTagStrip        = regexp.MustCompile(`(?s)<[^>]*>`)
	reWhitespace      = regexp.MustCompile(`\s+`)
	reHotAnchor       = regexp.MustCompile(`(?is)<a\b([^>]*)>([\s\S]*?)</a>`)
	reAttrDouble      = regexp.MustCompile(`(?i)\battr\s*=\s*"([^"]*)"`)
	reAttrSingle      = regexp.MustCompile(`(?i)\battr\s*=\s*'([^']*)'`)
	reHotCount        = regexp.MustCompile(`查询\s*(\d+)\s*次`)
	reDocTypeStrong   = regexp.MustCompile(`(?is)文献类型\s*[：:]\s*<strong[^>]*>([\s\S]*?)</strong>`)
	reViewsStrong     = regexp.MustCompile(`(?is)浏览次数\s*[：:]\s*<strong[^>]*>(\d+)</strong>`)
	reMarc11          = regexp.MustCompile(`(?is)<ul\b[^>]*\bid\s*=\s*["']marc11["'][^>]*>([\s\S]*?)</ul>`)
	reLi              = regexp.MustCompile(`(?is)<li\b[^>]*>([\s\S]*?)</li>`)
	reItalic          = regexp.MustCompile(`(?is)<i\b[^>]*>([\s\S]*?)</i>`)
	reTotalCount      = regexp.MustCompile(`(?is)\bid\s*=\s*["']totalCount["'][^>]*>([\s\S]*?)</`)
	reTableRow        = regexp.MustCompile(`(?is)<tr\b[^>]*>([\s\S]*?)</tr>`)
	reTableCell       = regexp.MustCompile(`(?is)<t[hd]\b[^>]*>([\s\S]*?)</t[hd]>`)
	reRefcodeParam    = regexp.MustCompile(`(?i)[?&]refcode=([A-Za-z0-9_-]+)`)
	reBSRefcodeParam  = regexp.MustCompile(`(?i)[?&]bsrefcode=([A-Za-z0-9_-]+)`)
	reRenewActionURL  = regexp.MustCompile(`(?i)action=xj[^"'<>\s]*refcode=([A-Za-z0-9_-]+)`)
	reRenewCall       = regexp.MustCompile(`(?i)\b(?:xj|xujie|renew\w*)\s*\(\s*['"]?([A-Za-z0-9_-]+)['"]?\s*\)`)
	reShelfEditCall   = regexp.MustCompile(`(?i)\bedit\s*\(\s*['"]?([A-Za-z0-9_-]+)['"]?`)
	reShelfDelCall    = regexp.MustCompile(`(?i)\bdel\s*\(\s*['"]?([A-Za-z0-9_-]+)['"]?`)
	reOnclickFirstArg = regexp.MustCompile(`(?i)onclick\s*=\s*["'][^"']*\(\s*['"]?([A-Za-z0-9_-]+)['"]?`)
	reFirstInt        = regexp.MustCompile(`\d+`)
	reDateYMD         = regexp.MustCompile(`(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})`)
)

// ParseSearchResult 解析 GET /SMJS/tableResultDetail 的检索结果 HTML（api-docs/008 §4.1）。
//
// 无匹配结果时返回空列表与 totalPages=0（不报错）。
func ParseSearchResult(doc string, page int) ([]model.LibraryBookSummary, int, error) {
	if strings.Contains(doc, "nofound_box") || strings.Contains(doc, "没有查到任何数据") {
		return []model.LibraryBookSummary{}, 0, nil
	}

	locs := reBookCardStart.FindAllStringIndex(doc, -1)
	_, totalPages := parsePageList(doc)

	if len(locs) == 0 {
		if totalPages > 0 || strings.Contains(doc, "pagelist") || strings.Contains(doc, "book_list") {
			return []model.LibraryBookSummary{}, totalPages, nil
		}
		return nil, 0, model.NewError(model.CodeMalformedResponse, "书目检索结果页结构异常，可能接口已变更")
	}

	pageListIdx := -1
	if m := rePageListStart.FindStringIndex(doc); m != nil {
		pageListIdx = m[0]
	}

	items := make([]model.LibraryBookSummary, 0, len(locs))
	for i, loc := range locs {
		start := loc[0]
		end := len(doc)
		if i+1 < len(locs) {
			end = locs[i+1][0]
		} else if pageListIdx > start {
			end = pageListIdx
		}
		card := doc[start:end]
		item, ok := parseBookCard(card)
		if ok {
			items = append(items, item)
		}
	}

	if len(items) > 0 && totalPages == 0 {
		if page > 0 {
			totalPages = page
		} else {
			totalPages = 1
		}
	}
	return items, totalPages, nil
}

func parseBookCard(card string) (model.LibraryBookSummary, bool) {
	var item model.LibraryBookSummary

	if m := reImgSrc.FindStringSubmatch(card); len(m) > 1 {
		item.ISBN = extractQueryParamFromURL(html.UnescapeString(m[1]), "isbn")
	}

	if hm := reH3.FindStringSubmatch(card); len(hm) > 1 {
		h3 := hm[1]
		if sm := reSpan.FindStringSubmatch(h3); len(sm) > 1 {
			item.DocType = cleanHTMLText(sm[1])
		}
		if am := reAnchorHref.FindStringSubmatchIndex(h3); am != nil {
			href := html.UnescapeString(h3[am[2]:am[3]])
			titleRaw := cleanHTMLText(h3[am[4]:am[5]])
			item.Refcode = extractRefcode(href)
			item.Title = strings.TrimSpace(reLeadingIndex.ReplaceAllString(titleRaw, ""))
			item.CallNo = cleanHTMLText(h3[am[1]:])
		}
	}

	if item.Refcode == "" && item.Title == "" {
		return model.LibraryBookSummary{}, false
	}

	// 解析复本数与责任者/出版社/出版年（api-docs/008 §4.1）。
	for _, pm := range rePara.FindAllStringSubmatch(card, -1) {
		pInner := pm[1]
		if m := reTotalCopies.FindStringSubmatch(pInner); len(m) > 1 {
			item.TotalCopies, _ = strconv.Atoi(m[1])
		}
		if m := reAvailCopies.FindStringSubmatch(pInner); len(m) > 1 {
			item.AvailableCopies, _ = strconv.Atoi(m[1])
		}

		cleanedP := reCopiesSpan.ReplaceAllString(pInner, "")
		segments := reBrSplit.Split(cleanedP, -1)
		var lines []string
		for _, seg := range segments {
			if cleanHTMLText(seg) != "" {
				lines = append(lines, seg)
			}
		}
		if len(lines) > 0 && item.Author == "" {
			item.Author = cleanHTMLText(lines[0])
		}
		if len(lines) > 1 && item.Publisher == "" && item.PubYear == "" {
			item.Publisher, item.PubYear = splitPublisherAndYear(lines[1])
		}
	}

	return item, true
}

func splitPublisherAndYear(rawLine string) (publisher, pubYear string) {
	noTags := reTagStrip.ReplaceAllString(rawLine, "")
	parts := reNbspRun.Split(strings.TrimSpace(noTags), -1)
	var cleaned []string
	for _, p := range parts {
		if s := cleanHTMLText(p); s != "" {
			cleaned = append(cleaned, s)
		}
	}
	if len(cleaned) == 0 {
		return "", ""
	}
	if len(cleaned) == 1 {
		if reYearLike.MatchString(cleaned[0]) {
			return "", cleaned[0]
		}
		return cleaned[0], ""
	}
	last := cleaned[len(cleaned)-1]
	rest := strings.Join(cleaned[:len(cleaned)-1], " ")
	return rest, last
}

// ParseHotKeywords 解析 GET /SMJS/recentT 的近一月热门检索词（api-docs/008 §4.3）。
func ParseHotKeywords(doc string) ([]model.LibraryHotKeyword, error) {
	items := make([]model.LibraryHotKeyword, 0)
	for _, m := range reHotAnchor.FindAllStringSubmatch(doc, -1) {
		attrs := m[1]
		inner := m[2]
		kw := ""
		if am := reAttrDouble.FindStringSubmatch(attrs); len(am) > 1 {
			kw = cleanHTMLText(am[1])
		} else if am := reAttrSingle.FindStringSubmatch(attrs); len(am) > 1 {
			kw = cleanHTMLText(am[1])
		}
		if kw == "" {
			continue
		}
		count := 0
		if cm := reHotCount.FindStringSubmatch(cleanHTMLText(inner)); len(cm) > 1 {
			count, _ = strconv.Atoi(cm[1])
		}
		items = append(items, model.LibraryHotKeyword{
			Keyword: kw,
			Count:   count,
		})
	}
	if len(items) == 0 && !strings.Contains(doc, "his_hot_s") {
		return nil, model.NewError(model.CodeMalformedResponse, "热门检索词页结构异常，可能接口已变更")
	}
	return items, nil
}

// ParseBookDetail 解析 GET /SJXQ/sjxq?refcode=<id> 的书目详情 HTML（api-docs/008 §4.4）。
func ParseBookDetail(refcode, doc string) (model.LibraryBookDetail, error) {
	detail := model.LibraryBookDetail{
		Refcode:  strings.TrimSpace(refcode),
		Holdings: []model.LibraryHolding{},
	}

	if m := reDocTypeStrong.FindStringSubmatch(doc); len(m) > 1 {
		detail.DocType = cleanHTMLText(m[1])
	}
	if m := reViewsStrong.FindStringSubmatch(doc); len(m) > 1 {
		detail.Views, _ = strconv.Atoi(m[1])
	}

	fallbackISBN := ""
	if tag := reMyImgTag.FindString(doc); tag != "" {
		if sm := reImgSrc.FindStringSubmatch(tag); len(sm) > 1 {
			fallbackISBN = extractQueryParamFromURL(html.UnescapeString(sm[1]), "isbn")
		}
	}

	marcMatch := reMarc11.FindStringSubmatch(doc)
	if len(marcMatch) < 2 {
		return model.LibraryBookDetail{}, model.NewError(model.CodeMalformedResponse, "书目详情页结构异常或书目不存在")
	}

	for _, lm := range reLi.FindAllStringSubmatch(marcMatch[1], -1) {
		li := lm[1]
		sm := reSpan.FindStringSubmatch(li)
		im := reItalic.FindStringSubmatch(li)
		if len(sm) < 2 || len(im) < 2 {
			continue
		}
		// api-docs/008 §4.4：<span>出版社</span> 无冒号，其余字段末尾带冒号，须统一剥离。
		label := strings.TrimRight(cleanHTMLText(sm[1]), ":： ")
		val := cleanHTMLText(im[1])
		if label == "" || val == "" {
			continue
		}
		switch label {
		case "题名", "正题名":
			if detail.Title == "" {
				detail.Title = val
			}
		case "责任者":
			detail.Author = val
		case "个人责任者":
			detail.PersonalAuthor = val
		case "出版社", "出版发行项":
			if detail.Publisher == "" {
				detail.Publisher = val
			}
		case "出版年", "出版日期":
			if detail.PubYear == "" {
				detail.PubYear = val
			}
		case "ISBN", "标准号", "ISBN/ISSN":
			if detail.ISBN == "" {
				detail.ISBN = val
			}
		case "定价", "价格":
			detail.Price = val
		case "载体形态项":
			detail.PhysicalDesc = val
		case "学科主题", "主题":
			detail.Subject = val
		case "中图法分类号", "分类号":
			detail.ClassNo = val
		case "提要文摘附注", "内容提要", "附注":
			if detail.Summary == "" {
				detail.Summary = val
			}
		case "索书号":
			detail.CallNo = val
		}
	}

	if detail.ISBN == "" && fallbackISBN != "" {
		detail.ISBN = fallbackISBN
	}
	if m := reTotalCount.FindStringSubmatch(doc); len(m) > 1 {
		detail.RatingVotes = parseFirstInt(cleanHTMLText(m[1]))
	}
	if detail.Title == "" {
		return model.LibraryBookDetail{}, model.NewError(model.CodeMalformedResponse, "书目详情缺少题名字段")
	}
	return detail, nil
}

type rawHolding struct {
	SearchCode  string `json:"SEARCHCODE"`
	Barcode     string `json:"BARCODE"`
	MagazineNum string `json:"MAGAZINENUM"`
	BranchName  string `json:"BRANCHNAME"`
	ShfNum      string `json:"SHFNUM"`
	State       string `json:"STATE"`
	LTZT        string `json:"LTZT"`
	LTLX        string `json:"LTLX"`
}

// ParseHoldings 解析 GET /SJXQ/getallgc?refcode=<id> 的馆藏复本 JSON 数组（api-docs/008 §4.4）。
func ParseHoldings(raw []byte) ([]model.LibraryHolding, error) {
	trimmed := strings.TrimSpace(string(raw))
	if trimmed == "" {
		return []model.LibraryHolding{}, nil
	}
	var rows []rawHolding
	if err := json.Unmarshal([]byte(trimmed), &rows); err != nil {
		return nil, model.WrapError(model.CodeMalformedResponse, "馆藏复本 JSON 解析失败", err)
	}
	out := make([]model.LibraryHolding, 0, len(rows))
	for _, r := range rows {
		state := strings.TrimSpace(r.State)
		circ := strings.TrimSpace(r.LTZT)
		out = append(out, model.LibraryHolding{
			Barcode:     strings.TrimSpace(r.Barcode),
			CallNo:      strings.TrimSpace(r.SearchCode),
			BranchName:  strings.TrimSpace(r.BranchName),
			ShelfNo:     cleanOptionalDash(r.ShfNum),
			MagazineNo:  cleanOptionalDash(r.MagazineNum),
			State:       state,
			Circulation: circ,
			DocType:     cleanOptionalDash(r.LTLX),
			// api-docs/008 §4.4：可借判据为 STATE == "可借" && LTZT == "在馆"。
			Available: state == "可借" && circ == "在馆",
		})
	}
	return out, nil
}

// ParseLoans 解析 GET /WDTSG/dqjy 的当前借阅 8 列表格（api-docs/008 §6.1）。
func ParseLoans(doc string) ([]model.LibraryLoan, error) {
	loans := make([]model.LibraryLoan, 0)
	sawTable := strings.Contains(strings.ToLower(doc), "<table")

	for _, rm := range reTableRow.FindAllStringSubmatch(doc, -1) {
		cells := reTableCell.FindAllStringSubmatch(rm[1], -1)
		if len(cells) < 8 {
			continue
		}
		barcode := cleanHTMLText(cells[1][1])
		title := cleanHTMLText(cells[2][1])
		if isHeaderCell(barcode, "条码号") || isHeaderCell(title, "题名") {
			continue
		}
		if barcode == "" && title == "" {
			continue
		}
		renewRef := extractRenewRefcode(cells[7][1])
		loans = append(loans, model.LibraryLoan{
			RenewRefcode: renewRef,
			BookRefcode:  extractRefcode(cells[2][1]),
			Barcode:      barcode,
			Title:        title,
			Author:       cleanHTMLText(cells[3][1]),
			BorrowDate:   normalizeDate(cleanHTMLText(cells[4][1])),
			DueDate:      normalizeDate(cleanHTMLText(cells[5][1])),
			RenewCount:   parseFirstInt(cleanHTMLText(cells[6][1])),
			Renewable:    renewRef != "",
		})
	}

	if len(loans) == 0 && !sawTable && !containsAny(doc, "当前借阅", "暂无", "没有", "dqjy") {
		return nil, model.NewError(model.CodeMalformedResponse, "当前借阅页结构异常，可能接口已变更")
	}
	return loans, nil
}

// ParseHistoryPage 解析 GET /WDTSG/jyls 的借阅历史 7 列表格与分页信息（api-docs/008 §6.2）。
func ParseHistoryPage(doc string) ([]model.LibraryBorrowHistoryItem, int, int, error) {
	curPage, totalPages := parsePageList(doc)
	items := make([]model.LibraryBorrowHistoryItem, 0)
	sawTable := strings.Contains(strings.ToLower(doc), "<table")

	for _, rm := range reTableRow.FindAllStringSubmatch(doc, -1) {
		cells := reTableCell.FindAllStringSubmatch(rm[1], -1)
		if len(cells) < 7 {
			continue
		}
		barcode := cleanHTMLText(cells[1][1])
		title := cleanHTMLText(cells[2][1])
		if isHeaderCell(barcode, "条码号") || isHeaderCell(title, "题名") {
			continue
		}
		if barcode == "" && title == "" {
			continue
		}
		items = append(items, model.LibraryBorrowHistoryItem{
			BookRefcode: extractRefcode(cells[2][1]),
			Barcode:     barcode,
			Title:       title,
			Author:      cleanHTMLText(cells[3][1]),
			BorrowDate:  normalizeDate(cleanHTMLText(cells[4][1])),
			ReturnDate:  normalizeOptionalDate(cleanHTMLText(cells[5][1])),
			BranchName:  cleanHTMLText(cells[6][1]),
		})
	}

	if len(items) == 0 && !sawTable && !containsAny(doc, "借阅历史", "暂无", "没有", "jyls", "pagelist") {
		return nil, 0, 0, model.NewError(model.CodeMalformedResponse, "借阅历史页结构异常，可能接口已变更")
	}
	return items, curPage, totalPages, nil
}

// ParseShelves 解析 GET /WDTSG/wdsj 的个人书架 6 列表格（api-docs/008 §6.3）。
func ParseShelves(doc string) ([]model.LibraryShelf, error) {
	shelves := make([]model.LibraryShelf, 0)
	sawTable := strings.Contains(strings.ToLower(doc), "<table")

	for _, rm := range reTableRow.FindAllStringSubmatch(doc, -1) {
		cells := reTableCell.FindAllStringSubmatch(rm[1], -1)
		if len(cells) < 6 {
			continue
		}
		name := cleanHTMLText(cells[1][1])
		if isHeaderCell(name, "书架名称") || isHeaderCell(cleanHTMLText(cells[2][1]), "书目数") {
			continue
		}
		id := extractBSRefcode(cells[1][1])
		if id == "" {
			id = extractShelfActionID(cells[5][1])
		}
		if id == "" && name == "" {
			continue
		}
		shelves = append(shelves, model.LibraryShelf{
			ID:        id,
			Name:      name,
			BookCount: parseFirstInt(cleanHTMLText(cells[2][1])),
			CreatedAt: normalizeDateOrKeep(cleanHTMLText(cells[3][1])),
			Remark:    cleanHTMLText(cells[4][1]),
			Items:     []model.LibraryShelfItem{},
		})
	}

	if len(shelves) == 0 && !sawTable && !containsAny(doc, "我的书架", "书架", "暂无", "没有", "wdsj") {
		return nil, model.NewError(model.CodeMalformedResponse, "个人书架页结构异常，可能接口已变更")
	}
	return shelves, nil
}

// ParseShelfItemsPage 解析 GET /WDTSG/wdsjmx 的架内书目 7 列表格与分页信息（api-docs/008 §6.3）。
func ParseShelfItemsPage(doc string) ([]model.LibraryShelfItem, int, int, error) {
	curPage, totalPages := parsePageList(doc)
	items := make([]model.LibraryShelfItem, 0)
	sawTable := strings.Contains(strings.ToLower(doc), "<table")

	for _, rm := range reTableRow.FindAllStringSubmatch(doc, -1) {
		cells := reTableCell.FindAllStringSubmatch(rm[1], -1)
		if len(cells) < 7 {
			continue
		}
		title := cleanHTMLText(cells[1][1])
		if isHeaderCell(title, "题名") || isHeaderCell(cleanHTMLText(cells[5][1]), "索书号") {
			continue
		}
		if title == "" {
			continue
		}
		items = append(items, model.LibraryShelfItem{
			ItemID:      extractShelfDelID(cells[6][1]),
			BookRefcode: extractRefcode(cells[1][1]),
			Title:       title,
			Author:      cleanHTMLText(cells[2][1]),
			Publisher:   cleanHTMLText(cells[3][1]),
			PubYear:     cleanHTMLText(cells[4][1]),
			CallNo:      cleanHTMLText(cells[5][1]),
		})
	}

	if len(items) == 0 && !sawTable && !containsAny(doc, "书架", "暂无", "没有", "wdsjmx", "pagelist") {
		return nil, 0, 0, model.NewError(model.CodeMalformedResponse, "书架明细页结构异常，可能接口已变更")
	}
	return items, curPage, totalPages, nil
}

type rawDetailShelf struct {
	Refcode json.RawMessage `json:"REFCODE"`
	Name    string          `json:"NAME"`
}

// ParseDetailShelves 解析 POST /SJXQ/getMySJ 返回的个人书架下拉 JSON 数组（api-docs/008 §2）。
func ParseDetailShelves(raw []byte) ([]DetailShelfOption, error) {
	trimmed := strings.TrimSpace(string(raw))
	if trimmed == "" {
		return []DetailShelfOption{}, nil
	}
	var rows []rawDetailShelf
	if err := json.Unmarshal([]byte(trimmed), &rows); err != nil {
		return nil, model.WrapError(model.CodeMalformedResponse, "详情页书架列表 JSON 解析失败", err)
	}
	out := make([]DetailShelfOption, 0, len(rows))
	for _, r := range rows {
		id := parseFlexID(r.Refcode)
		name := strings.TrimSpace(r.Name)
		if id == "" && name == "" {
			continue
		}
		out = append(out, DetailShelfOption{ID: id, Name: name})
	}
	return out, nil
}

func parseFlexID(raw json.RawMessage) string {
	s := strings.TrimSpace(string(raw))
	if s == "" || s == "null" {
		return ""
	}
	var str string
	if err := json.Unmarshal([]byte(s), &str); err == nil {
		return strings.TrimSpace(str)
	}
	var num json.Number
	if err := json.Unmarshal([]byte(s), &num); err == nil {
		return strings.TrimSpace(num.String())
	}
	return strings.Trim(s, `"`)
}

func parsePageList(doc string) (curPage, totalPages int) {
	m := rePageListNums.FindStringSubmatch(doc)
	if len(m) < 3 {
		return 0, 0
	}
	curPage, _ = strconv.Atoi(m[1])
	totalPages, _ = strconv.Atoi(m[2])
	return curPage, totalPages
}

func cleanHTMLText(raw string) string {
	s := reTagStrip.ReplaceAllString(raw, " ")
	s = html.UnescapeString(s)
	s = strings.ReplaceAll(s, "\u00a0", " ")
	s = reWhitespace.ReplaceAllString(s, " ")
	return strings.TrimSpace(s)
}

func cleanOptionalDash(raw string) string {
	s := strings.TrimSpace(raw)
	if s == "-" || s == "--" {
		return ""
	}
	return s
}

func extractQueryParamFromURL(rawURL, key string) string {
	u, err := url.Parse(strings.TrimSpace(rawURL))
	if err != nil {
		return ""
	}
	for k, vals := range u.Query() {
		if strings.EqualFold(k, key) && len(vals) > 0 {
			return strings.TrimSpace(vals[0])
		}
	}
	return ""
}

func extractRefcode(fragment string) string {
	unescaped := html.UnescapeString(fragment)
	if m := reRefcodeParam.FindStringSubmatch(unescaped); len(m) > 1 {
		return strings.TrimSpace(m[1])
	}
	return ""
}

func extractBSRefcode(fragment string) string {
	unescaped := html.UnescapeString(fragment)
	if m := reBSRefcodeParam.FindStringSubmatch(unescaped); len(m) > 1 {
		return strings.TrimSpace(m[1])
	}
	return ""
}

func extractRenewRefcode(cellHTML string) string {
	unescaped := html.UnescapeString(cellHTML)
	if m := reRenewActionURL.FindStringSubmatch(unescaped); len(m) > 1 {
		return strings.TrimSpace(m[1])
	}
	if m := reRenewCall.FindStringSubmatch(unescaped); len(m) > 1 {
		return strings.TrimSpace(m[1])
	}
	if m := reRefcodeParam.FindStringSubmatch(unescaped); len(m) > 1 {
		return strings.TrimSpace(m[1])
	}
	if strings.Contains(unescaped, "续借") {
		if m := reOnclickFirstArg.FindStringSubmatch(unescaped); len(m) > 1 {
			return strings.TrimSpace(m[1])
		}
	}
	return ""
}

func extractShelfActionID(cellHTML string) string {
	unescaped := html.UnescapeString(cellHTML)
	if m := reShelfEditCall.FindStringSubmatch(unescaped); len(m) > 1 {
		return strings.TrimSpace(m[1])
	}
	if m := reShelfDelCall.FindStringSubmatch(unescaped); len(m) > 1 {
		return strings.TrimSpace(m[1])
	}
	if m := reOnclickFirstArg.FindStringSubmatch(unescaped); len(m) > 1 {
		return strings.TrimSpace(m[1])
	}
	return ""
}

func extractShelfDelID(cellHTML string) string {
	unescaped := html.UnescapeString(cellHTML)
	if m := reShelfDelCall.FindStringSubmatch(unescaped); len(m) > 1 {
		return strings.TrimSpace(m[1])
	}
	if m := reRefcodeParam.FindStringSubmatch(unescaped); len(m) > 1 {
		return strings.TrimSpace(m[1])
	}
	if m := reOnclickFirstArg.FindStringSubmatch(unescaped); len(m) > 1 {
		return strings.TrimSpace(m[1])
	}
	return ""
}

func isHeaderCell(cellText, header string) bool {
	return strings.TrimSpace(cellText) == header
}

func parseFirstInt(s string) int {
	m := reFirstInt.FindString(s)
	if m == "" {
		return 0
	}
	v, _ := strconv.Atoi(m)
	return v
}

func normalizeDate(raw string) string {
	s := strings.TrimSpace(raw)
	if s == "" || s == "-" || s == "--" {
		return ""
	}
	if m := reDateYMD.FindStringSubmatch(s); len(m) == 4 {
		y, _ := strconv.Atoi(m[1])
		mo, _ := strconv.Atoi(m[2])
		d, _ := strconv.Atoi(m[3])
		if y > 0 && mo >= 1 && mo <= 12 && d >= 1 && d <= 31 {
			return fmt.Sprintf("%04d-%02d-%02d", y, mo, d)
		}
	}
	return s
}

func normalizeOptionalDate(raw string) string {
	s := strings.TrimSpace(raw)
	if s == "" || s == "-" || s == "--" || s == "未还" {
		return ""
	}
	return normalizeDate(s)
}

func normalizeDateOrKeep(raw string) string {
	s := strings.TrimSpace(raw)
	if s == "" || s == "-" || s == "--" {
		return ""
	}
	return normalizeDate(s)
}
