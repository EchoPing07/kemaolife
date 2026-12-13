package model

// ClassroomOption 表示空教室筛选中的通用选项（校区 / 教学楼 / 大节等）。
type ClassroomOption struct {
	ID   string `json:"id"`
	Name string `json:"name"`
}

// ClassroomSlot 表示空教室查询返回的时间槽（大节）。
type ClassroomSlot struct {
	Code      string `json:"code"`
	Name      string `json:"name"`
	StartTime string `json:"startTime,omitempty"`
	EndTime   string `json:"endTime,omitempty"`
}

// ClassroomMeta 表示空教室查询元数据（当前学期、默认节次模式、校区与大节字典）。
type ClassroomMeta struct {
	Term         string            `json:"term"`
	PeriodModeID string            `json:"periodModeId"`
	Campuses     []ClassroomOption `json:"campuses"`
	Slots        []ClassroomOption `json:"slots"`
	UpdatedAt    string            `json:"updatedAt"`
}

// ClassroomBuildingList 表示指定校区下的教学楼列表。
type ClassroomBuildingList struct {
	CampusID  string            `json:"campusId"`
	Buildings []ClassroomOption `json:"buildings"`
}

// ClassroomQuery 表示空教室查询入参。
type ClassroomQuery struct {
	Term       string   `json:"term,omitempty"`
	CampusID   string   `json:"campusId,omitempty"`
	BuildingID string   `json:"buildingId,omitempty"`
	Week       int      `json:"week,omitempty"`
	Weekday    int      `json:"weekday,omitempty"`
	Date       string   `json:"date,omitempty"`
	Slots      []string `json:"slots"`
	Keyword    string   `json:"keyword,omitempty"`
}

// ClassroomItem 表示一间空闲教室。
type ClassroomItem struct {
	ID       string `json:"id"`
	Name     string `json:"name"`
	Seats    string `json:"seats,omitempty"`
	RoomType string `json:"roomType,omitempty"`
}

// ClassroomReport 表示一次空教室查询的完整结果。
type ClassroomReport struct {
	Term         string          `json:"term"`
	CampusID     string          `json:"campusId,omitempty"`
	CampusName   string          `json:"campusName,omitempty"`
	BuildingID   string          `json:"buildingId,omitempty"`
	BuildingName string          `json:"buildingName,omitempty"`
	Mode         string          `json:"mode"`
	Week         int             `json:"week,omitempty"`
	Weekday      int             `json:"weekday,omitempty"`
	Date         string          `json:"date,omitempty"`
	Slots        []ClassroomSlot `json:"slots"`
	TotalCount   int             `json:"totalCount"`
	FreeCount    int             `json:"freeCount"`
	Items        []ClassroomItem `json:"items"`
	CheckedAt    string          `json:"checkedAt"`
}
