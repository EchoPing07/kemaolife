// Package classroom 提供教务系统「空教室查询」的元数据拉取、教学楼级联、
// 占用矩阵解析、元数据缓存与大节时间工具。
//
// 协议事实源自 api-docs/006-empty-classroom（103-jw-empty-classroom）；
// 教务 CAS 认证复用 internal/core/jwauth。
package classroom

import (
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
)

const (
	// QueryPagePath 是教室使用情况查询页（GET HTML），提供当前学期、默认节次模式与校区枚举。
	QueryPagePath = "/jsxsd/kbxx/jsjy_query"

	// ProcessAjaxPath 是校区/功能区/教学楼/教室级联接口（GET JSON）。
	ProcessAjaxPath = "/jsxsd/kbxx/jsjy_processAjax"

	// QueryMatrixPath 是空教室占用矩阵查询接口（POST JSON，返回 8 元数组）。
	QueryMatrixPath = "/jsxsd/kbxx/jsjy_query2"

	// DefaultPeriodModeID 是教务查询页默认的课表节次模式 ID（api-docs/006 §3.2）。
	DefaultPeriodModeID = "16FD8C2BE55E15F9E0630100007FF6B5"

	// RequestTypeBuilding 是级联查询校区下教学楼列表的 requestType 参数值。
	RequestTypeBuilding = "jxl"

	// TypeWhereJSZQ / DefaultStartWeekday / DefaultCompareEqual 是 jsjy_query2 固定表单默认值。
	TypeWhereJSZQ       = "jszq"
	DefaultStartWeekday = "1"
	DefaultCompareEqual = "PQ==" // Base64("=")

	// 查询模式对外标识（ClassroomReport.Mode）与上游 jyms 表单值。
	ModeWeek = "week"
	ModeDate = "date"
	JYMSWeek = "0"
	JYMSDate = "1"

	// 6 个标准大节编码（api-docs/006 §3.2）。
	Slot0102 = "0102"
	Slot0304 = "0304"
	Slot0506 = "0506"
	Slot0708 = "0708"
	Slot0910 = "0910"
	Slot1112 = "1112"
)

type slotSpec struct {
	code      string
	name      string
	startTime string
	endTime   string
	endMinute int // 本地时间「小时*60+分钟」，用于 ResolveSlotByTime 判定当前或下一大节
}

// standardSlots 定义学校 6 大节顺序、名称与作息时间（与 timetable.SlotTimes 一致）。
var standardSlots = []slotSpec{
	{code: Slot0102, name: "第一大节", startTime: "08:30", endTime: "10:00", endMinute: 10*60 + 0},
	{code: Slot0304, name: "第二大节", startTime: "10:20", endTime: "11:50", endMinute: 11*60 + 50},
	{code: Slot0506, name: "第三大节", startTime: "14:00", endTime: "15:20", endMinute: 15*60 + 20},
	{code: Slot0708, name: "第四大节", startTime: "15:30", endTime: "16:50", endMinute: 16*60 + 50},
	{code: Slot0910, name: "第五大节", startTime: "18:30", endTime: "19:50", endMinute: 19*60 + 50},
	{code: Slot1112, name: "第六大节", startTime: "20:00", endTime: "21:20", endMinute: 21*60 + 20},
}

// fallbackCampuses 是查询页内置校区枚举（api-docs/006 §2.1），供外部回退使用。
var fallbackCampuses = []model.ClassroomOption{
	{ID: "23500000000000001", Name: "白云校区"},
	{ID: "23500000000000002", Name: "天河校区"},
	{ID: "24590000000001602", Name: "清远校区"},
}

// DefaultSlots 返回 6 个标准大节的选项列表副本。
func DefaultSlots() []model.ClassroomOption {
	out := make([]model.ClassroomOption, len(standardSlots))
	for i, s := range standardSlots {
		out[i] = model.ClassroomOption{ID: s.code, Name: s.name}
	}
	return out
}

// DefaultSlotDetails 返回带起止时间的 6 个标准大节副本。
func DefaultSlotDetails() []model.ClassroomSlot {
	out := make([]model.ClassroomSlot, len(standardSlots))
	for i, s := range standardSlots {
		out[i] = model.ClassroomSlot{
			Code:      s.code,
			Name:      s.name,
			StartTime: s.startTime,
			EndTime:   s.endTime,
		}
	}
	return out
}

// FallbackCampuses 返回内置校区回退枚举的副本。
func FallbackCampuses() []model.ClassroomOption {
	out := make([]model.ClassroomOption, len(fallbackCampuses))
	copy(out, fallbackCampuses)
	return out
}

// NormalizeSlots 校验、去重并按标准顺序规范化大节编码列表。
//
// 支持切片元素内再以中英文逗号分隔（如 []string{"0304,0102"}）；
// 至少需要 1 个合法大节码，遇到未知编码或空列表返回 2001。
func NormalizeSlots(in []string) ([]string, error) {
	seen := make(map[string]bool, len(standardSlots))
	for _, raw := range in {
		parts := strings.FieldsFunc(raw, func(r rune) bool {
			return r == ',' || r == '，'
		})
		for _, part := range parts {
			code := strings.TrimSpace(part)
			if code == "" {
				continue
			}
			if _, ok := slotDetailByCode(code); !ok {
				return nil, model.NewError(model.CodeInvalidArgument,
					"大节编码不合法，仅支持 0102/0304/0506/0708/0910/1112")
			}
			seen[code] = true
		}
	}
	if len(seen) == 0 {
		return nil, model.NewError(model.CodeInvalidArgument, "请至少选择一个大节编码")
	}

	out := make([]string, 0, len(seen))
	for _, s := range standardSlots {
		if seen[s.code] {
			out = append(out, s.code)
		}
	}
	return out, nil
}

// ResolveSlotByTime 按学校作息表返回 t（本地时区）所处的当前大节或下一大节编码。
//
// 每大节以结束时刻为界（不含结束整点）：处于课前、课中返回该大节；
// 处于课间返回下一大节；当日 21:20 之后或零值时间回落第一大节 "0102"。
func ResolveSlotByTime(t time.Time) string {
	if t.IsZero() {
		return Slot0102
	}
	lt := t.In(time.Local)
	minutes := lt.Hour()*60 + lt.Minute()
	for _, s := range standardSlots {
		if minutes < s.endMinute {
			return s.code
		}
	}
	return Slot0102
}

func slotDetailByCode(code string) (model.ClassroomSlot, bool) {
	for _, s := range standardSlots {
		if s.code == code {
			return model.ClassroomSlot{
				Code:      s.code,
				Name:      s.name,
				StartTime: s.startTime,
				EndTime:   s.endTime,
			}, true
		}
	}
	return model.ClassroomSlot{}, false
}
