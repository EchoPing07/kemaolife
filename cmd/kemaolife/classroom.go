package main

import (
	"context"
	"fmt"
	"strconv"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// classroomMetaWithBuildings 是 `kemaolife classroom meta --campus <名/ID> --json` 的 data 结构，
// 在 ClassroomMeta 同层附带 campusId 与 buildings（docs/contract.md §7.6）。
type classroomMetaWithBuildings struct {
	model.ClassroomMeta
	CampusID  string                  `json:"campusId"`
	Buildings []model.ClassroomOption `json:"buildings"`
}

// cmdClassroom 实现 `classroom` 与 `classroom meta`（docs/contract.md §2 / §7.6）。
//
// `classroom` 为实时按需查询，不回落离线占座缓存；`classroom meta` 可复用或强制刷新字典缓存。
func cmdClassroom(ctx context.Context, opts options, rt *session, args []string) error {
	if len(args) > 0 && args[0] == "meta" {
		return cmdClassroomMeta(ctx, opts, rt, args[1:])
	}

	query, err := parseClassroomQueryArgs(args)
	if err != nil {
		return err
	}

	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}
	report, err := app.QueryEmptyClassrooms(ctx, rt.deps, cfg, query)
	if err != nil {
		return err
	}

	return envelope(opts, model.Envelope{
		OK:   true,
		Data: report,
		TS:   formatNow(rt),
	}, func() {
		writeStdout(renderClassroomReport(report))
	})
}

func cmdClassroomMeta(ctx context.Context, opts options, rt *session, args []string) error {
	var (
		campus  string
		refresh bool
	)
	for i := 0; i < len(args); i++ {
		name, value, hasValue := splitFlag(args[i])
		switch name {
		case "--campus":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return err
			}
			v = strings.TrimSpace(v)
			if v == "" {
				return model.NewError(model.CodeInvalidArgument, "--campus 取值不能为空")
			}
			campus = v
		case "--refresh":
			if hasValue {
				b, err := strconv.ParseBool(value)
				if err != nil {
					return model.NewError(model.CodeInvalidArgument, "--refresh 取值无效 "+quote(value))
				}
				refresh = b
				continue
			}
			refresh = true
		default:
			return model.NewError(model.CodeInvalidArgument,
				"未知参数 "+quote(args[i])+"，可用：kemaolife classroom meta [--campus <名/ID>] [--refresh]")
		}
	}

	cfg, err := app.LoadConfig(rt.deps)
	if err != nil {
		return err
	}

	meta, err := app.GetClassroomMeta(ctx, rt.deps, cfg, refresh)
	if err != nil {
		return err
	}

	if campus == "" {
		return envelope(opts, model.Envelope{
			OK:   true,
			Data: meta,
			TS:   formatNow(rt),
		}, func() {
			writeStdout(renderClassroomMeta(meta, nil))
		})
	}

	buildings, err := app.GetClassroomBuildings(ctx, rt.deps, cfg, campus, refresh)
	if err != nil {
		return err
	}
	if buildings.Buildings == nil {
		buildings.Buildings = []model.ClassroomOption{}
	}

	merged := classroomMetaWithBuildings{
		ClassroomMeta: meta,
		CampusID:      buildings.CampusID,
		Buildings:     buildings.Buildings,
	}
	return envelope(opts, model.Envelope{
		OK:   true,
		Data: merged,
		TS:   formatNow(rt),
	}, func() {
		writeStdout(renderClassroomMeta(meta, &buildings))
	})
}

func parseClassroomQueryArgs(args []string) (model.ClassroomQuery, error) {
	var q model.ClassroomQuery
	for i := 0; i < len(args); i++ {
		name, value, hasValue := splitFlag(args[i])
		switch name {
		case "--campus":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return q, err
			}
			v = strings.TrimSpace(v)
			if v == "" {
				return q, model.NewError(model.CodeInvalidArgument, "--campus 取值不能为空")
			}
			q.CampusID = v
		case "--building":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return q, err
			}
			v = strings.TrimSpace(v)
			if v == "" {
				return q, model.NewError(model.CodeInvalidArgument, "--building 取值不能为空")
			}
			q.BuildingID = v
		case "--week":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return q, err
			}
			n, err := strconv.Atoi(strings.TrimSpace(v))
			if err != nil || n <= 0 || n > 30 {
				return q, model.NewError(model.CodeInvalidArgument,
					"周次必须是 1 到 30 之间的整数，示例：--week 3")
			}
			q.Week = n
		case "--weekday":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return q, err
			}
			n, err := strconv.Atoi(strings.TrimSpace(v))
			if err != nil || n < 1 || n > 7 {
				return q, model.NewError(model.CodeInvalidArgument,
					"星期必须是 1 到 7 之间的整数，示例：--weekday 1")
			}
			q.Weekday = n
		case "--date":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return q, err
			}
			s := strings.TrimSpace(v)
			if s == "" {
				return q, model.NewError(model.CodeInvalidArgument, "--date 取值不能为空，示例：--date 2026-12-10")
			}
			parsed, err := model.ParseDate(s)
			if err != nil {
				return q, model.NewError(model.CodeInvalidArgument,
					fmt.Sprintf("日期格式应为 YYYY-MM-DD: %q", v))
			}
			q.Date = parsed.String()
		case "--slots":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return q, err
			}
			codes, err := parseClassroomSlotsFlag(v)
			if err != nil {
				return q, err
			}
			q.Slots = append(q.Slots, codes...)
		case "--keyword":
			v, err := flagValue(name, value, hasValue, args, &i)
			if err != nil {
				return q, err
			}
			q.Keyword = strings.TrimSpace(v)
		default:
			return q, model.NewError(model.CodeInvalidArgument,
				"未知参数 "+quote(args[i])+"，可用：kemaolife classroom [--campus <名/ID>] [--building <名/ID>] [--week <N>] [--weekday <1-7>] [--date <YYYY-MM-DD>] [--slots <0102,0304>] [--keyword <关键字>]")
		}
	}

	if q.Date != "" && (q.Week > 0 || q.Weekday > 0) {
		return q, model.NewError(model.CodeInvalidArgument, "按周查询与按日期查询不能同时指定")
	}
	return q, nil
}

// parseClassroomSlotsFlag 解析 `--slots` 参数：支持逗号分隔与简写（如 1/2、1-2/3-4、第一大节），
// 返回标准大节编码（0102/0304/0506/0708/0910/1112），由 app/core 进一步去重排序。
func parseClassroomSlotsFlag(raw string) ([]string, error) {
	parts := strings.FieldsFunc(raw, func(r rune) bool {
		return r == ',' || r == '，'
	})
	out := make([]string, 0, len(parts))
	for _, part := range parts {
		tok := strings.TrimSpace(part)
		if tok == "" {
			continue
		}
		code, ok := expandClassroomSlotShorthand(tok)
		if !ok {
			return nil, model.NewError(model.CodeInvalidArgument,
				"大节编码不合法 "+quote(tok)+"，支持 0102/0304/0506/0708/0910/1112（或简写 1-6、1-2..11-12）")
		}
		out = append(out, code)
	}
	if len(out) == 0 {
		return nil, model.NewError(model.CodeInvalidArgument, "请至少指定一个大节编码，示例：--slots 0102,0304")
	}
	return out, nil
}

func expandClassroomSlotShorthand(tok string) (string, bool) {
	switch strings.TrimSpace(tok) {
	case "0102", "1", "1-2", "01-02", "12", "第一大节", "第1大节", "第一节", "第1节":
		return "0102", true
	case "0304", "2", "3-4", "03-04", "34", "第二大节", "第2大节", "第二节", "第2节":
		return "0304", true
	case "0506", "3", "5-6", "05-06", "56", "第三大节", "第3大节", "第三节", "第3节":
		return "0506", true
	case "0708", "4", "7-8", "07-08", "78", "第四大节", "第4大节", "第四节", "第4节":
		return "0708", true
	case "0910", "5", "9-10", "09-10", "910", "第五大节", "第5大节", "第五节", "第5节":
		return "0910", true
	case "1112", "6", "11-12", "第六大节", "第6大节", "第六节", "第6节":
		return "1112", true
	default:
		return "", false
	}
}

func renderClassroomReport(r model.ClassroomReport) string {
	var b strings.Builder

	campusLabel := orDefault(r.CampusName, orDefault(r.CampusID, "全部校区"))
	buildingLabel := orDefault(r.BuildingName, orDefault(r.BuildingID, "全部楼栋"))
	b.WriteString(fmt.Sprintf("学期：%s  校区：%s  楼栋：%s\n",
		orDefault(r.Term, "-"), campusLabel, buildingLabel))

	timeLabel := formatClassroomTimeRange(r)
	slotText := formatClassroomSlots(r.Slots)
	if slotText != "" {
		b.WriteString(fmt.Sprintf("查询时段：%s  %s\n", timeLabel, slotText))
	} else {
		b.WriteString(fmt.Sprintf("查询时段：%s\n", timeLabel))
	}

	if len(r.Items) != r.FreeCount {
		b.WriteString(fmt.Sprintf("空闲 %d / 共 %d 间（关键字过滤后 %d 间）", r.FreeCount, r.TotalCount, len(r.Items)))
	} else {
		b.WriteString(fmt.Sprintf("空闲 %d / 共 %d 间", r.FreeCount, r.TotalCount))
	}
	if strings.TrimSpace(r.CheckedAt) != "" {
		b.WriteString("  查询时间：" + r.CheckedAt)
	}
	b.WriteString("\n")

	if len(r.Items) == 0 {
		b.WriteString("暂无符合条件的空闲教室\n")
		return b.String()
	}

	b.WriteString("\n")
	rows := make([][]string, 0, len(r.Items))
	for _, it := range r.Items {
		rows = append(rows, []string{
			orDefault(it.Name, "-"),
			orDefault(it.Seats, "-"),
			orDefault(it.RoomType, "-"),
		})
	}
	b.WriteString(renderTable([]string{"教室名", "座位数", "类型"}, rows))
	return b.String()
}

func formatClassroomTimeRange(r model.ClassroomReport) string {
	if r.Mode == "date" {
		return "日期 " + orDefault(r.Date, "-")
	}
	return fmt.Sprintf("第 %d 周 星期%s", r.Week, classroomWeekdayCn(r.Weekday))
}

func classroomWeekdayCn(weekday int) string {
	switch weekday {
	case 1:
		return "一"
	case 2:
		return "二"
	case 3:
		return "三"
	case 4:
		return "四"
	case 5:
		return "五"
	case 6:
		return "六"
	case 7:
		return "日"
	default:
		return strconv.Itoa(weekday)
	}
}

func formatClassroomSlots(slots []model.ClassroomSlot) string {
	if len(slots) == 0 {
		return ""
	}
	parts := make([]string, 0, len(slots))
	for _, s := range slots {
		label := orDefault(s.Name, s.Code)
		if s.StartTime != "" && s.EndTime != "" {
			parts = append(parts, fmt.Sprintf("%s（%s %s-%s）", label, s.Code, s.StartTime, s.EndTime))
		} else if s.Code != "" && s.Code != label {
			parts = append(parts, fmt.Sprintf("%s（%s）", label, s.Code))
		} else {
			parts = append(parts, label)
		}
	}
	return strings.Join(parts, "、")
}

func renderClassroomMeta(meta model.ClassroomMeta, buildings *model.ClassroomBuildingList) string {
	var b strings.Builder

	b.WriteString(fmt.Sprintf("当前学期：%s\n", orDefault(meta.Term, "-")))
	b.WriteString(fmt.Sprintf("默认节次模式：%s\n", orDefault(meta.PeriodModeID, "-")))
	if strings.TrimSpace(meta.UpdatedAt) != "" {
		b.WriteString("更新时间：" + meta.UpdatedAt + "\n")
	}

	b.WriteString("\n校区列表：\n")
	if len(meta.Campuses) == 0 {
		b.WriteString("暂无校区数据\n")
	} else {
		rows := make([][]string, 0, len(meta.Campuses))
		for _, c := range meta.Campuses {
			rows = append(rows, []string{orDefault(c.ID, "-"), orDefault(c.Name, "-")})
		}
		b.WriteString(renderTable([]string{"校区编号", "校区名称"}, rows))
	}

	b.WriteString("\n大节列表：\n")
	if len(meta.Slots) == 0 {
		b.WriteString("暂无大节数据\n")
	} else {
		rows := make([][]string, 0, len(meta.Slots))
		for _, s := range meta.Slots {
			rows = append(rows, []string{orDefault(s.ID, "-"), orDefault(s.Name, "-")})
		}
		b.WriteString(renderTable([]string{"大节编码", "名称"}, rows))
	}

	if buildings != nil {
		campusName := ""
		for _, c := range meta.Campuses {
			if c.ID == buildings.CampusID {
				campusName = c.Name
				break
			}
		}
		if campusName != "" {
			b.WriteString(fmt.Sprintf("\n教学楼列表（%s / %s）：\n", campusName, buildings.CampusID))
		} else {
			b.WriteString(fmt.Sprintf("\n教学楼列表（%s）：\n", buildings.CampusID))
		}
		if len(buildings.Buildings) == 0 {
			b.WriteString("暂无教学楼数据\n")
		} else {
			rows := make([][]string, 0, len(buildings.Buildings))
			for _, bl := range buildings.Buildings {
				rows = append(rows, []string{orDefault(bl.ID, "-"), orDefault(bl.Name, "-")})
			}
			b.WriteString(renderTable([]string{"楼栋编号", "教学楼名称"}, rows))
		}
	}

	return b.String()
}
