//go:build windows

package ui

import (
	"strconv"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/classroom"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	myui "github.com/egoist/mygo/ui"
)

var classroomWeekdayLabels = []string{"周一", "周二", "周三", "周四", "周五", "周六", "周日"}

func (w *mainWindow) syncClassroomViewState() {
	def := w.state.ClassroomDefaults
	if !w.classroomInitialized && (strings.TrimSpace(def.Date) != "" || strings.TrimSpace(def.SlotCode) != "") {
		if def.Mode == classroom.ModeDate {
			w.classroomModeIdx = 1
		} else {
			w.classroomModeIdx = 0
		}
		w.classroomWeek = def.Week
		if w.classroomWeek < 1 {
			w.classroomWeek = 1
		}
		if w.classroomWeek > 30 {
			w.classroomWeek = 30
		}
		w.classroomWeekday = def.Weekday
		if w.classroomWeekday < 1 || w.classroomWeekday > 7 {
			w.classroomWeekday = 1
		}
		w.classroomDate = strings.TrimSpace(def.Date)
		w.classroomSlots = map[string]bool{}
		slot := strings.TrimSpace(def.SlotCode)
		if slot == "" {
			slot = classroom.Slot0102
		}
		w.classroomSlots[slot] = true
		w.classroomInitialized = true
	}

	if w.classroomSlots == nil {
		w.classroomSlots = map[string]bool{classroom.Slot0102: true}
	}
	if w.classroomWeek < 1 {
		w.classroomWeek = 1
	}
	if w.classroomWeekday < 1 || w.classroomWeekday > 7 {
		w.classroomWeekday = 1
	}
	if w.classroomDate == "" {
		w.classroomDate = strings.TrimSpace(w.state.TodayDate)
	}

	if !w.classroomCampusInit && w.state.HasClassroomMeta {
		w.classroomCampusInit = true
		saved := strings.TrimSpace(w.state.ClassroomSavedCampusID)
		if saved != "" && classroomOptionExists(w.state.ClassroomMeta.Campuses, saved) {
			w.classroomCampusID = saved
		} else if saved == "" && len(w.state.ClassroomMeta.Campuses) > 0 {
			w.classroomCampusID = w.state.ClassroomMeta.Campuses[0].ID
		}
	}

	if !w.classroomBuildingRestored && w.classroomCampusID != "" &&
		w.state.ClassroomBuildingsCampus == w.classroomCampusID && len(w.state.ClassroomBuildings) > 0 {
		w.classroomBuildingRestored = true
		savedB := strings.TrimSpace(w.state.ClassroomSavedBuildingID)
		if savedB != "" && classroomOptionExists(w.state.ClassroomBuildings, savedB) {
			w.classroomBuildingID = savedB
		}
	}
}

func classroomOptionExists(opts []model.ClassroomOption, id string) bool {
	for _, opt := range opts {
		if opt.ID == id {
			return true
		}
	}
	return false
}

func (w *mainWindow) selectedClassroomSlots() []string {
	slots := classroom.DefaultSlotDetails()
	out := make([]string, 0, len(slots))
	for _, s := range slots {
		if w.classroomSlots[s.Code] {
			out = append(out, s.Code)
		}
	}
	return out
}

func (w *mainWindow) toggleClassroomSlot(code string) {
	if w.classroomSlots == nil {
		w.classroomSlots = map[string]bool{}
	}
	if w.classroomSlots[code] {
		// 至少保留一个大节选中，避免构造空节次查询。
		if len(w.selectedClassroomSlots()) <= 1 {
			return
		}
		delete(w.classroomSlots, code)
		return
	}
	w.classroomSlots[code] = true
}

func (w *mainWindow) triggerClassroomQuery() {
	if w.handler.OnClassroomQuery == nil {
		return
	}
	slots := w.selectedClassroomSlots()
	if len(slots) == 0 {
		slots = []string{classroom.Slot0102}
	}
	q := model.ClassroomQuery{
		Term:       strings.TrimSpace(w.state.ClassroomMeta.Term),
		CampusID:   strings.TrimSpace(w.classroomCampusID),
		BuildingID: strings.TrimSpace(w.classroomBuildingID),
		Slots:      slots,
	}
	if w.classroomModeIdx == 1 {
		q.Date = strings.TrimSpace(w.classroomDate)
	} else {
		q.Week = w.classroomWeek
		q.Weekday = w.classroomWeekday
	}
	w.classroomScroll.Y = 0
	w.handler.OnClassroomQuery(q)
}

func (w *mainWindow) shiftClassroomDate(deltaDays int) {
	base := strings.TrimSpace(w.classroomDate)
	if base == "" {
		base = strings.TrimSpace(w.state.ClassroomDefaults.Date)
	}
	if base == "" {
		base = strings.TrimSpace(w.state.TodayDate)
	}
	parsed, err := time.Parse("2006-01-02", base)
	if err != nil {
		return
	}
	w.classroomDate = parsed.AddDate(0, 0, deltaDays).Format("2006-01-02")
}

func (w *mainWindow) paintClassroomSubview(c *myui.Context) {
	w.syncClassroomViewState()
	t := c.Theme()
	p := mainPalette(c)
	windowW, _ := c.Size()
	contentW := windowW - w.sidebarWidth() - 56

	metaBusy := w.state.ClassroomMetaLoading || w.state.ClassroomBuildingsLoading
	queryBusy := w.state.ClassroomQueryLoading

	myui.Column(c).Fill().Children(func() {
		// 1. 顶部类 Win11 面包屑导航栏（← 教务 / 空教室）。
		myui.Column(c).Shrink(0).FillWidth().Padding(22, 28, 10, 28).Gap(10).Children(func() {
			w.paintAcademicBreadcrumb(c, "classroom-back", "空教室", func() {
				if w.state.HasClassroomMeta && strings.TrimSpace(w.state.ClassroomMeta.Term) != "" {
					mainBadge(c, w.state.ClassroomMeta.Term, t.Accent, p.accentSoft, false)
				}
				if w.state.HasClassroomMeta && strings.TrimSpace(w.state.ClassroomMeta.UpdatedAt) != "" {
					myui.Text(c, "字典更新于 "+mainTimeText(w.state.ClassroomMeta.UpdatedAt)).
						FontSize(12).TextColor(t.TextMuted).FontFeatures("tnum").SingleLine()
				}
			})

			switch {
			case queryBusy:
				mainLoading(c, true, "正在实时查询空闲教室…")
			case w.state.ClassroomMetaLoading:
				mainLoading(c, true, "正在加载学期与校区字典…")
			case w.state.ClassroomBuildingsLoading:
				mainLoading(c, true, "正在加载教学楼列表…")
			}
			mainError(c, w.state.ClassroomError)
		})

		// 2. 主滚动区：紧凑 Fluent 筛选卡片 + 结果摘要条 + 空闲教室卡片网格。
		myui.Scroll(c.Key("classroom-page-scroll")).Grow(1).Height(0).FillWidth().
			TrackScroll(&w.classroomScroll).Padding(2, 28, 22, 28).Gap(14).Children(func() {
			w.paintClassroomFilterCard(c, metaBusy, queryBusy)
			w.paintClassroomResults(c, contentW, queryBusy)
		})
	})
}

func (w *mainWindow) paintClassroomFilterCard(c *myui.Context, metaBusy, queryBusy bool) {
	t := c.Theme()
	p := mainPalette(c)

	campusOpts := make([]fluentOption, 0, len(w.state.ClassroomMeta.Campuses)+1)
	campusOpts = append(campusOpts, fluentOption{ID: "", Label: "全部校区"})
	for _, opt := range w.state.ClassroomMeta.Campuses {
		campusOpts = append(campusOpts, fluentOption{ID: opt.ID, Label: opt.Name})
	}

	buildingOpts := make([]fluentOption, 0, len(w.state.ClassroomBuildings)+1)
	buildingOpts = append(buildingOpts, fluentOption{ID: "", Label: "全部楼栋"})
	if w.classroomCampusID != "" && w.state.ClassroomBuildingsCampus == w.classroomCampusID {
		for _, opt := range w.state.ClassroomBuildings {
			buildingOpts = append(buildingOpts, fluentOption{ID: opt.ID, Label: opt.Name})
		}
	}

	mainCard(c).Shrink(0).FillWidth().Padding(16, 18).Gap(12).Children(func() {
		// 行 1：校区选择 + 教学楼选择 + 查询模式（按周次 / 按日期）。
		myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(10).Children(func() {
			myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
				myui.Text(c, "校区").FontSize(12).TextColor(t.TextMuted).SingleLine()
				campusSel := fluentSelect(c, "classroom-campus", &w.classroomCampusID, campusOpts, "全部校区").
					Width(152).Label("校区选择").Disabled(w.state.ClassroomMetaLoading)
				if campusSel.Changed() {
					w.classroomBuildingID = ""
					w.classroomBuildingRestored = true
					if w.handler.OnClassroomCampusChange != nil {
						w.handler.OnClassroomCampusChange(w.classroomCampusID)
					}
				}
			})

			myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
				myui.Text(c, "教学楼").FontSize(12).TextColor(t.TextMuted).SingleLine()
				bPlaceholder := "全部楼栋"
				if w.classroomCampusID == "" {
					bPlaceholder = "请先选校区"
				}
				buildingSel := fluentSelect(c, "classroom-building", &w.classroomBuildingID, buildingOpts, bPlaceholder).
					Width(186).Label("教学楼选择").Disabled(w.classroomCampusID == "" || w.state.ClassroomBuildingsLoading)
				if buildingSel.Changed() && w.handler.OnClassroomBuildingChange != nil {
					w.handler.OnClassroomBuildingChange(w.classroomCampusID, w.classroomBuildingID)
				}
			})

			myui.Spacer(c)

			fluentSegmented(c, "classroom-mode", &w.classroomModeIdx, "按周次", "按日期").Label("查询模式")
		})

		// 行 2：周次/星期 或 日期选择。
		myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(10).Children(func() {
			if w.classroomModeIdx == 0 {
				myui.Row(c).AlignItems(myui.Center).Gap(6).Children(func() {
					myui.Text(c, "周次").FontSize(12).TextColor(t.TextMuted).SingleLine()
					if fluentIconButton(c, "classroom-week-prev", mainIcons.left, "上一周", false).
						Disabled(w.classroomWeek <= 1).Clicked() {
						w.classroomWeek--
					}
					myui.Row(c).Height(32).MinWidth(76).Padding(0, 12).Radius(4).
						Background(p.cardSecondary).Border(1, p.hairline).Center().Children(func() {
						myui.Text(c, "第 "+strconv.Itoa(w.classroomWeek)+" 周").
							FontSize(13).FontWeight(600).TextColor(t.Text).FontFeatures("tnum").SingleLine()
					})
					maxWeek := 30
					if w.state.ClassroomDefaults.LastWeek > 0 && w.state.ClassroomDefaults.LastWeek > maxWeek {
						maxWeek = w.state.ClassroomDefaults.LastWeek
					}
					if fluentIconButton(c, "classroom-week-next", mainIcons.right, "下一周", false).
						Disabled(w.classroomWeek >= maxWeek).Clicked() {
						w.classroomWeek++
					}
				})

				myui.Row(c).Wrap().AlignItems(myui.Center).Gap(6).Children(func() {
					myui.Text(c, "星期").FontSize(12).TextColor(t.TextMuted).SingleLine()
					for idx, label := range classroomWeekdayLabels {
						dayNum := idx + 1
						if gradeFilterPill(c, "classroom-wd-"+strconv.Itoa(dayNum), label, w.classroomWeekday == dayNum, false).Clicked() {
							w.classroomWeekday = dayNum
						}
					}
				})
			} else {
				myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
					myui.Text(c, "日期").FontSize(12).TextColor(t.TextMuted).SingleLine()
					if fluentIconButton(c, "classroom-date-prev", mainIcons.left, "前一天", false).Clicked() {
						w.shiftClassroomDate(-1)
					}
					fluentTextInput(c, "classroom-date-input", &w.classroomDate).
						Placeholder("YYYY-MM-DD").Label("查询日期").Width(124)
					if fluentIconButton(c, "classroom-date-next", mainIcons.right, "后一天", false).Clicked() {
						w.shiftClassroomDate(1)
					}
					todayStr := strings.TrimSpace(w.state.ClassroomDefaults.Date)
					if todayStr == "" {
						todayStr = strings.TrimSpace(w.state.TodayDate)
					}
					if todayStr != "" {
						if fluentButton(c, "classroom-date-today", "今天").Clicked() {
							w.classroomDate = todayStr
						}
					}
				})
			}
		})

		// 行 3：6 个大节 Toggle 胶囊（0102..1112，支持多选）。
		myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(8).Children(func() {
			myui.Text(c, "大节").FontSize(12).TextColor(t.TextMuted).SingleLine()
			for _, slot := range classroom.DefaultSlotDetails() {
				slot := slot
				active := w.classroomSlots[slot.Code]
				if classroomSlotPill(c, slot, active).Clicked() {
					w.toggleClassroomSlot(slot.Code)
				}
			}
		})

		// 行 4：本地关键字过滤 + 刷新字典 + 主强调色「查询」。
		myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(10).
			Padding(6, 0, 0, 0).BorderWidth(1, 0, 0, 0).BorderColor(p.hairline).Children(func() {
			fluentTextInput(c, "classroom-keyword", &w.classroomKeyword).
				Placeholder("本地过滤教室名、类型或座位（如 10-302、多媒体）").
				Label("教室关键词过滤").Grow(1).MinWidth(220)

			if fluentButton(c, "classroom-refresh-meta", "").Disabled(metaBusy).Label("刷新字典").
				Children(func() {
					myui.Icon(c, mainIcons.refresh).FontSize(14).TextColor(t.Text)
					myui.Text(c, "刷新字典").FontSize(13).TextColor(t.Text).SingleLine()
				}).Clicked() && w.handler.OnClassroomRefreshMeta != nil {
				w.handler.OnClassroomRefreshMeta(w.classroomCampusID)
			}

			if fluentPrimaryButton(c, "classroom-query-btn", "").Disabled(queryBusy).Label("查询").
				Children(func() {
					myui.Icon(c, mainIcons.search).FontSize(14)
					myui.Text(c, "查询").FontSize(13).FontWeight(500).SingleLine()
				}).Clicked() {
				w.triggerClassroomQuery()
			}
		})
	})
}

func classroomSlotPill(c *myui.Context, slot model.ClassroomSlot, active bool) myui.Element {
	p := mainPalette(c)
	t := c.Theme()

	pill := myui.ButtonBase(c.Key("classroom-slot-"+slot.Code)).Height(30).Padding(0, 11).Gap(6).Radius(15).
		Center().Label(slot.Code).Tooltip(slot.Name + " " + slot.StartTime + "~" + slot.EndTime)

	fg := t.TextMuted
	subFg := t.TextMuted
	switch {
	case active:
		fg = t.Accent
		subFg = t.Accent.Alpha(0.85)
		pill.Background(p.accentSoft).Border(1, p.accentBorder)
	case pill.Pressed():
		fg = t.Text
		pill.Background(p.navPressed).Border(1, p.cardBorder)
	case pill.Hovered():
		fg = t.Text
		pill.Background(p.cardHover).Border(1, p.cardBorder)
	default:
		pill.Background(p.cardSecondary).Border(1, p.cardBorder)
	}

	pill.Children(func() {
		lbl := myui.Text(c, slot.Code).FontSize(12).TextColor(fg).FontFeatures("tnum").SingleLine()
		if active {
			lbl.FontWeight(600)
		}
		if slot.StartTime != "" {
			myui.Text(c, slot.StartTime).FontSize(11).TextColor(subFg).FontFeatures("tnum").SingleLine()
		}
	})
	return pill
}

func (w *mainWindow) paintClassroomResults(c *myui.Context, contentW float32, queryBusy bool) {
	t := c.Theme()
	p := mainPalette(c)

	if !w.state.HasClassroomReport {
		mainCard(c).FillWidth().MinHeight(220).Children(func() {
			myui.Spacer(c)
			if !queryBusy {
				mainEmpty(c, "选择筛选条件后点击「查询」", "支持按校区、教学楼、周次/日期与多节连查实时获取空闲教室")
			}
			myui.Spacer(c)
		})
		return
	}

	report := w.state.ClassroomReport
	keyword := strings.TrimSpace(w.classroomKeyword)
	filtered := filterClassroomItems(report.Items, keyword)

	// 1. 状态摘要条。
	myui.Row(c).FillWidth().Wrap().Padding(12, 16).Gap(10).Radius(8).
		Background(p.card).Border(1, p.cardBorder).Shadow(0, 1, 2, 0, p.cardShadow).
		AlignItems(myui.Center).Children(func() {
		countFg, countBg := t.Success, p.successSoft
		if report.FreeCount == 0 {
			countFg, countBg = t.TextMuted, p.cardSubtle
		}
		mainBadge(c, "空闲 "+strconv.Itoa(report.FreeCount)+" / 共 "+strconv.Itoa(report.TotalCount)+" 间", countFg, countBg, report.FreeCount > 0)
		if keyword != "" {
			mainBadge(c, "过滤命中 "+strconv.Itoa(len(filtered))+" 间", t.Accent, p.accentSoft, false)
		}
		if scope := formatClassroomQuerySummary(report); scope != "" {
			myui.Text(c, scope).FontSize(12).TextColor(t.Text).FontFeatures("tnum").Grow(1).MinWidth(180)
		} else {
			myui.Spacer(c)
		}
		if strings.TrimSpace(report.CheckedAt) != "" {
			myui.Text(c, "检查于 "+mainTimeText(report.CheckedAt)).
				FontSize(11).TextColor(t.TextMuted).FontFeatures("tnum").SingleLine()
		}
	})

	// 2. 空态处理。
	if len(report.Items) == 0 {
		mainCard(c).FillWidth().MinHeight(180).Children(func() {
			myui.Spacer(c)
			mainEmpty(c, "该时段暂无空闲教室", "可尝试切换校区、教学楼、时段或减少同时勾选的大节")
			myui.Spacer(c)
		})
		return
	}
	if len(filtered) == 0 {
		mainCard(c).FillWidth().MinHeight(180).Children(func() {
			myui.Spacer(c)
			mainEmpty(c, "没有匹配关键词的空闲教室", "当前共有 "+strconv.Itoa(len(report.Items))+" 间空闲教室，清空过滤词即可查看全部")
			myui.Row(c).Justify(myui.Center).Children(func() {
				if fluentButton(c, "classroom-clear-keyword", "清空过滤词").Clicked() {
					w.classroomKeyword = ""
				}
			})
			myui.Spacer(c)
		})
		return
	}

	// 3. 空闲教室卡片网格（按内容宽度自适应 2~3 列）。
	cols := 3
	if contentW < 820 {
		cols = 2
	}
	myui.Grid(c).Columns(cols).Gap(10).FillWidth().Children(func() {
		for _, item := range filtered {
			item := item
			paintClassroomItemCard(c, item)
		}
	})
}

func paintClassroomItemCard(c *myui.Context, item model.ClassroomItem) {
	t := c.Theme()
	p := mainPalette(c)

	card := myui.Row(c.Key("room-"+item.ID+"-"+item.Name)).FillWidth().Padding(12, 14).Gap(12).Radius(8).
		Background(p.card).Border(1, p.cardBorder).Shadow(0, 1, 2, 0, p.cardShadow).
		AlignItems(myui.Center)
	if card.Hovered() {
		card.Background(p.cardHover)
	}
	card.Children(func() {
		myui.Box(c).Width(3).Height(32).Radius(1.5).Background(t.Success.Alpha(0.80)).Shrink(0)
		myui.Column(c).Grow(1).MinWidth(0).Gap(5).Children(func() {
			myui.Text(c, mainTextOr(item.Name, "未命名教室")).FontSize(14).FontWeight(600).
				TextColor(t.Text).Selectable()
			myui.Row(c).Wrap().AlignItems(myui.Center).Gap(6).Children(func() {
				if strings.TrimSpace(item.Seats) != "" {
					mainBadge(c, "座位 "+item.Seats, t.TextMuted, p.cardSubtle, false)
				}
				if strings.TrimSpace(item.RoomType) != "" {
					mainBadge(c, item.RoomType, t.Accent, p.accentSoft, false)
				}
				if strings.TrimSpace(item.Seats) == "" && strings.TrimSpace(item.RoomType) == "" {
					myui.Text(c, "空闲可用").FontSize(11).TextColor(t.TextMuted)
				}
			})
		})
	})
}

func filterClassroomItems(items []model.ClassroomItem, keyword string) []model.ClassroomItem {
	kw := strings.ToLower(strings.TrimSpace(keyword))
	if kw == "" {
		return items
	}
	out := make([]model.ClassroomItem, 0, len(items))
	for _, item := range items {
		if strings.Contains(strings.ToLower(item.Name), kw) ||
			strings.Contains(strings.ToLower(item.RoomType), kw) ||
			strings.Contains(strings.ToLower(item.Seats), kw) {
			out = append(out, item)
		}
	}
	return out
}

func formatClassroomQuerySummary(report model.ClassroomReport) string {
	var parts []string
	if strings.TrimSpace(report.CampusName) != "" {
		parts = append(parts, report.CampusName)
	}
	if strings.TrimSpace(report.BuildingName) != "" {
		parts = append(parts, report.BuildingName)
	}
	if report.Mode == classroom.ModeDate && strings.TrimSpace(report.Date) != "" {
		parts = append(parts, report.Date)
	} else if report.Week > 0 {
		wd := ""
		if report.Weekday >= 1 && report.Weekday <= len(classroomWeekdayLabels) {
			wd = " " + classroomWeekdayLabels[report.Weekday-1]
		}
		parts = append(parts, "第 "+strconv.Itoa(report.Week)+" 周"+wd)
	}
	if len(report.Slots) > 0 {
		slotNames := make([]string, 0, len(report.Slots))
		for _, s := range report.Slots {
			label := s.Name
			if label == "" {
				label = s.Code
			}
			if s.StartTime != "" && s.EndTime != "" {
				label += "(" + s.StartTime + "-" + s.EndTime + ")"
			}
			slotNames = append(slotNames, label)
		}
		parts = append(parts, strings.Join(slotNames, "、"))
	}
	return strings.Join(parts, " · ")
}
