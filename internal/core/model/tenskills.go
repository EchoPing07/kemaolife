package model

// 十项全能（第二课堂 / 五育十项）共享 DTO，三端共用；不含学号、姓名、班级、专业、学生 GUID 等个人隐私（P1 / P2）。

// TenSkillsRank 是第二课堂总分在全校 / 学院 / 年级 / 专业 / 班级中的排名概况。
type TenSkillsRank struct {
	School  string `json:"school,omitempty"`
	College string `json:"college,omitempty"`
	Grade   string `json:"grade,omitempty"`
	Major   string `json:"major,omitempty"`
	Class   string `json:"class,omitempty"`
}

// TenSkillsModule 是五育单个维度（德育 / 智育 / 体育 / 美育 / 劳育）的积分与置换学分达标进度。
type TenSkillsModule struct {
	Key        string  `json:"key"`
	Name       string  `json:"name"`
	Bonus      float64 `json:"bonus"`
	Deduction  float64 `json:"deduction"`
	Total      float64 `json:"total"`
	ScoreLine  float64 `json:"scoreLine"`
	Met        bool    `json:"met"`
	Deficit    float64 `json:"deficit"`
	StatusText string  `json:"statusText,omitempty"`
}

// TenSkillsWarning 是学分置换缺分与必修项目未修读提醒（已剥离 HTML 标签与个人称呼/学号）。
type TenSkillsWarning struct {
	AsOfDate              string   `json:"asOfDate,omitempty"`
	ClassCompletedCount   int      `json:"classCompletedCount,omitempty"`
	ClassCompletedPercent string   `json:"classCompletedPercent,omitempty"`
	Stage                 string   `json:"stage,omitempty"`
	MissingScores         []string `json:"missingScores,omitempty"`
	MissingRequired       []string `json:"missingRequired,omitempty"`
	SummaryText           string   `json:"summaryText,omitempty"`
}

// TenSkillsItem 是一条十项全能积分明细（常规五育积分或必修项目）。
type TenSkillsItem struct {
	Kind        string  `json:"kind"`
	Module      string  `json:"module"`
	SubCategory string  `json:"subCategory,omitempty"`
	Direction   string  `json:"direction,omitempty"`
	Name        string  `json:"name"`
	Activity    string  `json:"activity,omitempty"`
	Level       string  `json:"level,omitempty"`
	Award       string  `json:"award,omitempty"`
	Note        string  `json:"note,omitempty"`
	Score       float64 `json:"score"`
	AwardedAt   string  `json:"awardedAt,omitempty"`
	Source      string  `json:"source,omitempty"`
}

// TenSkillsSummary 是第二课堂总分、达标维度计数、五级排名与五育各维度汇总。
type TenSkillsSummary struct {
	BaseScore   float64           `json:"baseScore"`
	TotalScore  float64           `json:"totalScore"`
	MetCount    int               `json:"metCount"`
	ModuleCount int               `json:"moduleCount"`
	Rank        TenSkillsRank     `json:"rank"`
	Modules     []TenSkillsModule `json:"modules"`
}

// TenSkillsReport 是十项全能查询的完整返回 DTO（含总览、预警与按条件筛选的明细）。
type TenSkillsReport struct {
	SyncedAt      string           `json:"syncedAt"`
	Summary       TenSkillsSummary `json:"summary"`
	Warning       TenSkillsWarning `json:"warning"`
	ModuleFilter  string           `json:"moduleFilter,omitempty"`
	KindFilter    string           `json:"kindFilter,omitempty"`
	RegularCount  int              `json:"regularCount"`
	RequiredCount int              `json:"requiredCount"`
	Items         []TenSkillsItem  `json:"items"`
}

// TenSkillsSyncResult 是一次十项全能同步的产出摘要；不含 Cookie 与个人隐私字段。
type TenSkillsSyncResult struct {
	SyncedAt      string  `json:"syncedAt"`
	TotalScore    float64 `json:"totalScore"`
	BaseScore     float64 `json:"baseScore"`
	MetCount      int     `json:"metCount"`
	RegularCount  int     `json:"regularCount"`
	RequiredCount int     `json:"requiredCount"`
}
