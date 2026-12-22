package model

// 全部 DTO 字段名以 docs/contract.md §3 为准；三端共享，改动需先改文档。

// Entry 是某一天的一节课。
type Entry struct {
	Name          string `json:"name"`
	Periods       string `json:"periods"` // 如 "1-2"
	Time          string `json:"time"`    // 如 "08:30~10:00"
	Teacher       string `json:"teacher"`
	Location      string `json:"location"`
	ShortLocation string `json:"shortLocation,omitempty"`
	WeeksText     string `json:"weeksText"` // 如 "1-16周"
}

// DaySchedule 是某一天的课表。
type DaySchedule struct {
	Date       Date    `json:"date"`
	Week       int     `json:"week"`
	Weekday    int     `json:"weekday"`   // 周一 = 1 … 周日 = 7
	WeekdayCn  string  `json:"weekdayCn"` // 一 / 二 / … / 日
	InSemester bool    `json:"inSemester"`
	Entries    []Entry `json:"entries"`
}

// ElectricityStatus 是余额概况（wanxiao 来自 getbindroom，qydkcz 来自 electricMeterQuery）。
type ElectricityStatus struct {
	Provider      string   `json:"provider,omitempty"`
	RoomName      string   `json:"roomName"`
	RoomVerify    string   `json:"roomVerify"` // 恒脱敏后输出
	Balance       float64  `json:"balance"`
	Unit          string   `json:"unit"` // 度 / 吨
	BusinessType  int      `json:"businessType"`
	MeterStatus   string   `json:"meterStatus"`
	CollectedAt   string   `json:"collectedAt"`   // RFC3339，wanxiao 为采集时间，qydkcz 为本次查询时间
	TodayUse      *float64 `json:"todayUse"`      // 今日截至 collectedAt 的累计用量，未返回或 qydkcz 为 null
	DailyAvg      *float64 `json:"dailyAvg"`      // 近 7 日均量，数据不足或 qydkcz 为 null
	EstimatedDays *int     `json:"estimatedDays"` // floor(balance/dailyAvg)，无意义或 qydkcz 为 null
}

// ElectricityToday 是今日截至采集时刻的累计用电量，来自 getstuindexpage。
type ElectricityToday struct {
	TodayUse    float64 `json:"todayUse"`
	Unit        string  `json:"unit"`
	CollectedAt string  `json:"collectedAt"`
}

// DayUsage 是某一天的用电量。
type DayUsage struct {
	Date string  `json:"date"`
	Use  float64 `json:"use"`
}

// ElectricityUsage 是某月的每日用量，来自 getusedetail。
type ElectricityUsage struct {
	YearMonth string     `json:"yearMonth"`
	MonthUse  float64    `json:"monthUse"`
	DataUntil string     `json:"dataUntil"` // 数据截止日 YYYY-MM-DD
	Days      []DayUsage `json:"days"`      // 按日期升序
}

// ElectricityReport 是一次电费查询的完整结果（wanxiao 含 Usage；qydkcz 的 Usage 为 nil，输出 null）。
type ElectricityReport struct {
	Status ElectricityStatus `json:"status"`
	Usage  *ElectricityUsage `json:"usage"`
}

// CampusState 是校园网三态。
type CampusState string

const (
	CampusOnline  CampusState = "online"  // 已在线
	CampusUnauth  CampusState = "unauth"  // 未认证
	CampusOffline CampusState = "offline" // 不在校园网 / 探测失败
)

// CampusStatus 是校园网状态 DTO（Windows / Android 使用，CLI 版不暴露）。
type CampusStatus struct {
	State       CampusState `json:"state"`
	ErrorMsg    string      `json:"errorMsg"`
	CheckedAt   string      `json:"checkedAt"`
	BrasName    string      `json:"brasName,omitempty"`
	BrasAddress string      `json:"brasAddress,omitempty"`
	Vlan        string      `json:"vlan,omitempty"`
	DeviceIP    string      `json:"deviceIp,omitempty"`
	Mac         string      `json:"mac,omitempty"`
}

// GradeSummary 是教务官方全学期成绩汇总（来自 cjcx_list 顶层字段）。
type GradeSummary struct {
	CourseCount  int     `json:"courseCount"`
	TotalCredits float64 `json:"totalCredits"`
	GPA          float64 `json:"gpa"`
	WeightedAvg  float64 `json:"weightedAvg"`
	AvgScore     float64 `json:"avgScore"`
	StatsAt      string  `json:"statsAt"`
	GPANote      string  `json:"gpaNote,omitempty"`
}

// GradeItem 是一条课程成绩记录（不含任何教务内部 ID）。
type GradeItem struct {
	Term         string   `json:"term"`
	CourseCode   string   `json:"courseCode"`
	CourseName   string   `json:"courseName"`
	Department   string   `json:"department,omitempty"`
	Score        *float64 `json:"score"`
	ScoreText    string   `json:"scoreText"`
	GPA          float64  `json:"gpa"`
	Credit       float64  `json:"credit"`
	Hours        float64  `json:"hours,omitempty"`
	ExamMethod   string   `json:"examMethod"`
	ExamNature   string   `json:"examNature"`
	CourseAttr   string   `json:"courseAttr"`
	CourseNature string   `json:"courseNature"`
	Flag         string   `json:"flag,omitempty"`
	RetakeTerm   string   `json:"retakeTerm,omitempty"`
	EvalRequired bool     `json:"evalRequired"`
	Passed       bool     `json:"passed"`
}

// GradeTermSummary 是单个学期在当前筛选结果里的门数与学分小计。
//
// 列表分组头的小计唯一来源（docs/contract.md §7.5）：客户端不得自行累加 items[].credit，
// 否则「筛掉未评教条目后的学期小计」会与 Go 侧筛选口径分叉。
type GradeTermSummary struct {
	Term        string  `json:"term"`
	CourseCount int     `json:"courseCount"`
	Credits     float64 `json:"credits"`
}

// GradeReport 是课程成绩查询的完整返回 DTO（含官方汇总与本地筛选明细）。
type GradeReport struct {
	SyncedAt        string             `json:"syncedAt"`
	Summary         GradeSummary       `json:"summary"`
	Terms           []string           `json:"terms"`
	Term            string             `json:"term"`
	OnlyFailed      bool               `json:"onlyFailed"`
	OnlyPassed      bool               `json:"onlyPassed"`
	TermCourseCount int                `json:"termCourseCount"`
	TermCredits     float64            `json:"termCredits"`
	TermSummaries   []GradeTermSummary `json:"termSummaries"`
	Items           []GradeItem        `json:"items"`
}

// GradeSyncResult 是一次成绩同步的产出摘要；不含 Cookie 与内部 ID。
type GradeSyncResult struct {
	SyncedAt     string  `json:"syncedAt"`
	ItemCount    int     `json:"itemCount"`
	CourseCount  int     `json:"courseCount"`
	TotalCredits float64 `json:"totalCredits"`
	GPA          float64 `json:"gpa"`
}
