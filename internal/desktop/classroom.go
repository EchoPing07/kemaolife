package desktop

import (
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/classroom"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/core/timetable"
)

// ClassroomDefaults 描述进入「空教室」子视图时根据本地课表快照与注入时钟推导的默认筛选条件。
//
// 纯本地计算（0 请求），避免 UI 层重复实现周次或大节时间判定（AGENTS A3）。
type ClassroomDefaults struct {
	Mode     string // classroom.ModeWeek ("week") 或 classroom.ModeDate ("date")
	Week     int    // 1..30；在学期内为当前周次，非学期内为 1（便于切换按周模式时直接使用）
	LastWeek int    // 本地课表快照记录的学期总周数；未知时为 0
	Weekday  int    // 1..7（周一=1..周日=7）
	Date     string // YYYY-MM-DD
	SlotCode string // 当前或下一大节编码（0102..1112）
}

// ComputeClassroomDefaults 根据注入时钟与本地课表快照计算空教室默认查询参数。
//
// 规则与 app.QueryEmptyClassrooms 保持一致：
//   - 本地存在有效课表快照且今天处于学期内时，默认按周次模式并填充当周与今日星期；
//   - 否则默认按日期模式并填充今日日期；
//   - 大节统一按 classroom.ResolveSlotByTime 取当前或下一大节。
func ComputeClassroomDefaults(store core.KVStore, clock core.Clock) ClassroomDefaults {
	var nowTime time.Time
	if clock != nil {
		nowTime = clock.Now()
	}
	today := model.NewDate(nowTime)
	weekday := today.Weekday()
	if weekday < 1 || weekday > 7 {
		weekday = 1
	}

	def := ClassroomDefaults{
		Mode:     classroom.ModeDate,
		Week:     1,
		Weekday:  weekday,
		Date:     today.String(),
		SlotCode: classroom.ResolveSlotByTime(nowTime),
	}
	if store == nil {
		return def
	}

	snap, err := timetable.LoadSnapshot(store)
	if err != nil || snap == nil {
		return def
	}
	def.LastWeek = snap.LastWeek
	if curWeek := timetable.CurrentWeek(snap, today); curWeek > 0 {
		def.Mode = classroom.ModeWeek
		def.Week = curWeek
	}
	return def
}
