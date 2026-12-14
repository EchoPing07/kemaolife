package main

import (
	"context"
	"fmt"
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// cmdLibrary 实现 `library search` 与 `library detail`（docs/contract.md §2 / §7.8）。
//
// CLI 仅提供公开实时检索与书目详情查询：无需登录、不读写图书馆凭据，也不读写个人借阅/书架快照。
func cmdLibrary(ctx context.Context, opts options, rt *session, args []string) error {
	if len(args) == 0 {
		return model.NewError(model.CodeInvalidArgument,
			"缺少子命令，可用：kemaolife library search <关键词> 或 kemaolife library detail <refcode>")
	}
	switch args[0] {
	case "search":
		return librarySearch(ctx, opts, rt, args[1:])
	case "detail":
		return libraryDetail(ctx, opts, rt, args[1:])
	default:
		return model.NewError(model.CodeInvalidArgument,
			"未知 library 子命令 "+quote(args[0])+"，可用：search、detail")
	}
}

func librarySearch(ctx context.Context, opts options, rt *session, args []string) error {
	query, branchName, err := parseLibrarySearchArgs(args)
	if err != nil {
		return err
	}

	res, err := app.SearchLibraryBooks(ctx, rt.deps, query)
	if err != nil {
		return err
	}
	if res.Items == nil {
		res.Items = []model.LibraryBookSummary{}
	}

	return envelope(opts, model.Envelope{
		OK:   true,
		Data: res,
		TS:   formatNow(rt),
	}, func() {
		writeStdout(renderLibrarySearchResult(res, branchName))
	})
}

func libraryDetail(ctx context.Context, opts options, rt *session, args []string) error {
	var refcode string
	for _, arg := range args {
		if strings.HasPrefix(arg, "-") {
			return model.NewError(model.CodeInvalidArgument,
				"未知参数 "+quote(arg)+"，可用：kemaolife library detail <refcode>")
		}
		if refcode != "" {
			return model.NewError(model.CodeInvalidArgument,
				"多余参数 "+quote(arg)+"，可用：kemaolife library detail <refcode>")
		}
		refcode = strings.TrimSpace(arg)
	}
	if refcode == "" {
		return model.NewError(model.CodeInvalidArgument,
			"缺少书目 refcode，用法：kemaolife library detail <refcode>")
	}

	detail, err := app.GetLibraryBookDetail(ctx, rt.deps, refcode)
	if err != nil {
		return err
	}
	if detail.Holdings == nil {
		detail.Holdings = []model.LibraryHolding{}
	}

	return envelope(opts, model.Envelope{
		OK:   true,
		Data: detail,
		TS:   formatNow(rt),
	}, func() {
		writeStdout(renderLibraryBookDetail(detail))
	})
}

func parseLibrarySearchArgs(args []string) (app.LibrarySearchQuery, string, error) {
	var (
		q          app.LibrarySearchQuery
		branchName string
		keywordSet bool
	)

	for i := 0; i < len(args); i++ {
		arg := args[i]
		if !strings.HasPrefix(arg, "-") {
			if keywordSet {
				return q, "", model.NewError(model.CodeInvalidArgument,
					"多余参数 "+quote(arg)+"，一次只接受一个检索关键词")
			}
			q.Keyword = strings.TrimSpace(arg)
			keywordSet = true
			continue
		}

		name, value, hasValue := splitFlag(arg)
		switch name {
		case "--field":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return q, "", err
			}
			f := strings.ToLower(strings.TrimSpace(v))
			if !isValidLibraryField(f) {
				return q, "", model.NewError(model.CodeInvalidArgument,
					"不支持的检索字段 "+quote(v)+"，请使用 title/any_title/author/subject/isbn/call_no/class_no/barcode")
			}
			q.Field = f
		case "--available":
			if hasValue {
				b, err := strconv.ParseBool(value)
				if err != nil {
					return q, "", model.NewError(model.CodeInvalidArgument,
						"--available 取值无效 "+quote(value))
				}
				q.AvailableOnly = b
				continue
			}
			q.AvailableOnly = true
		case "--branch":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return q, "", err
			}
			if strings.TrimSpace(v) == "" {
				return q, "", model.NewError(model.CodeInvalidArgument, "--branch 取值不能为空")
			}
			branch, err := resolveLibraryBranch(v)
			if err != nil {
				return q, "", err
			}
			q.BranchID = branch.ID
			branchName = branch.Name
		case "--page":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return q, "", err
			}
			n, err := strconv.Atoi(strings.TrimSpace(v))
			if err != nil || n <= 0 {
				return q, "", model.NewError(model.CodeInvalidArgument,
					"页码必须为正整数，示例：--page 1")
			}
			q.Page = n
		case "--size":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return q, "", err
			}
			n, err := strconv.Atoi(strings.TrimSpace(v))
			if err != nil || !isAllowedLibraryPageSize(n) {
				return q, "", model.NewError(model.CodeInvalidArgument,
					"每页条数仅支持 20、30、50、100、200、500")
			}
			q.PageSize = n
		default:
			return q, "", model.NewError(model.CodeInvalidArgument,
				"未知参数 "+quote(arg)+"，可用：kemaolife library search <关键词> [--field <字段>] [--available] [--branch <馆藏地>] [--page <N>] [--size <N>]")
		}
	}

	if q.Keyword == "" {
		return q, "", model.NewError(model.CodeInvalidArgument,
			"缺少检索关键词，用法：kemaolife library search <关键词>")
	}
	return q, branchName, nil
}

func isValidLibraryField(field string) bool {
	switch field {
	case "title", "any_title", "author", "subject", "isbn", "call_no", "class_no", "barcode":
		return true
	}
	return false
}

func isAllowedLibraryPageSize(size int) bool {
	switch size {
	case 20, 30, 50, 100, 200, 500:
		return true
	}
	return false
}

// resolveLibraryBranch 通过 app.ListLibraryBranches 解析馆藏地代码或名称。
func resolveLibraryBranch(input string) (model.LibraryBranchOption, error) {
	q := strings.TrimSpace(input)
	if q == "" {
		return model.LibraryBranchOption{}, nil
	}

	branches := app.ListLibraryBranches()
	var exactID, foldID, exactName, partialName []model.LibraryBranchOption
	lowerQ := strings.ToLower(q)

	for _, b := range branches {
		switch {
		case b.ID == q:
			exactID = append(exactID, b)
		case strings.EqualFold(b.ID, q):
			foldID = append(foldID, b)
		case strings.EqualFold(b.Name, q):
			exactName = append(exactName, b)
		case strings.Contains(strings.ToLower(b.Name), lowerQ):
			partialName = append(partialName, b)
		}
	}

	for _, bucket := range [][]model.LibraryBranchOption{exactID, foldID, exactName, partialName} {
		if len(bucket) == 1 {
			return bucket[0], nil
		}
		if len(bucket) > 1 {
			return model.LibraryBranchOption{}, model.NewError(model.CodeInvalidArgument,
				"馆藏地名称匹配到多个结果，请提供更具体的名称或馆藏地代码")
		}
	}
	return model.LibraryBranchOption{}, model.NewError(model.CodeInvalidArgument,
		"未找到匹配的馆藏地，请检查馆藏地名称或代码")
}

func libraryFieldLabel(field string) string {
	switch field {
	case "title", "":
		return "正题名"
	case "any_title":
		return "题名"
	case "author":
		return "责任者"
	case "subject":
		return "主题"
	case "isbn":
		return "ISBN"
	case "call_no":
		return "索书号"
	case "class_no":
		return "分类号"
	case "barcode":
		return "条码号"
	default:
		return field
	}
}

func renderLibrarySearchResult(r model.LibrarySearchResult, branchName string) string {
	var b strings.Builder

	meta := []string{"字段：" + libraryFieldLabel(r.Field)}
	if r.AvailableOnly {
		meta = append(meta, "仅看可借")
	}
	if r.BranchID != "" {
		if branchName != "" {
			meta = append(meta, fmt.Sprintf("馆藏地：%s（%s）", branchName, r.BranchID))
		} else {
			meta = append(meta, "馆藏地："+r.BranchID)
		}
	}
	b.WriteString(fmt.Sprintf("检索：%s（%s）\n", r.Keyword, strings.Join(meta, "，")))

	if r.TotalPages > 0 {
		b.WriteString(fmt.Sprintf("页码：%d/%d（每页 %d 条，本页 %d 条）\n",
			r.Page, r.TotalPages, r.PageSize, len(r.Items)))
	} else {
		b.WriteString("页码：0/0（无匹配结果）\n")
	}

	if len(r.Items) == 0 {
		b.WriteString("未找到符合条件的书目\n")
		return b.String()
	}

	b.WriteString("\n")
	rows := make([][]string, 0, len(r.Items))
	for _, it := range r.Items {
		pubInfo := formatLibraryPublisherYear(it.Publisher, it.PubYear)
		rows = append(rows, []string{
			orDefault(it.Refcode, "-"),
			orDefault(it.DocType, "-"),
			orDefault(it.Title, "-"),
			orDefault(it.Author, "-"),
			orDefault(it.CallNo, "-"),
			fmt.Sprintf("%d/%d", it.AvailableCopies, it.TotalCopies),
			pubInfo,
			orDefault(it.ISBN, "-"),
		})
	}
	b.WriteString(renderTable([]string{"refcode", "类型", "题名", "责任者", "索书号", "可借/馆藏", "出版社/年份", "ISBN"}, rows))
	return b.String()
}

func formatLibraryPublisherYear(publisher, pubYear string) string {
	p := strings.TrimSpace(publisher)
	y := strings.TrimSpace(pubYear)
	switch {
	case p != "" && y != "":
		return p + " " + y
	case p != "":
		return p
	case y != "":
		return y
	default:
		return "-"
	}
}

func renderLibraryBookDetail(d model.LibraryBookDetail) string {
	var b strings.Builder

	metaRows := [][]string{
		{"refcode", orDefault(d.Refcode, "-")},
		{"题名", orDefault(d.Title, "-")},
	}
	appendMeta := func(label, val string) {
		if strings.TrimSpace(val) != "" {
			metaRows = append(metaRows, []string{label, val})
		}
	}
	appendMeta("文献类型", d.DocType)
	appendMeta("责任者", d.Author)
	appendMeta("个人责任者", d.PersonalAuthor)
	appendMeta("出版社", d.Publisher)
	appendMeta("出版年", d.PubYear)
	appendMeta("ISBN", d.ISBN)
	appendMeta("主索书号", d.CallNo)
	appendMeta("中图法分类号", d.ClassNo)
	appendMeta("学科主题", d.Subject)
	appendMeta("定价", d.Price)
	appendMeta("载体形态项", d.PhysicalDesc)
	metaRows = append(metaRows,
		[]string{"可借/馆藏", fmt.Sprintf("%d / %d", d.AvailableCopies, d.TotalCopies)},
		[]string{"浏览/评价", fmt.Sprintf("%d 次浏览 / %d 票", d.Views, d.RatingVotes)},
	)
	appendMeta("提要文摘", d.Summary)

	b.WriteString(renderTable([]string{"项", "值"}, metaRows))

	b.WriteString(fmt.Sprintf("\n馆藏复本（可借 %d / 共 %d 册）：\n", d.AvailableCopies, d.TotalCopies))
	if len(d.Holdings) == 0 {
		b.WriteString("暂无馆藏复本信息\n")
		return b.String()
	}

	rows := make([][]string, 0, len(d.Holdings))
	for _, h := range d.Holdings {
		avail := "否"
		if h.Available {
			avail = "是"
		}
		rows = append(rows, []string{
			orDefault(h.Barcode, "-"),
			orDefault(h.CallNo, "-"),
			orDefault(h.BranchName, "-"),
			orDefault(h.ShelfNo, "-"),
			orDefault(h.MagazineNo, "-"),
			orDefault(h.DocType, "-"),
			orDefault(h.State, "-"),
			orDefault(h.Circulation, "-"),
			avail,
		})
	}
	b.WriteString(renderTable([]string{"条码号", "索书号", "馆藏地", "架位号", "刊期号", "文献类型", "状态", "流通状态", "可借"}, rows))
	return b.String()
}
