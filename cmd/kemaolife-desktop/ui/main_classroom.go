//go:build windows || darwin || linux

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
	metaBusy := w.state.ClassroomMetaLoading || w.state.ClassroomBuildingsLoading
	queryBusy := w.state.ClassroomQueryLoading

	myui.Column(c).Fill().Children(func() {
		w.paintInsetHeader(c, w.academicBreadcrumbs("空教室"), func() {
			if w.state.HasClassroomMeta && strings.TrimSpace(w.state.ClassroomMeta.Term) != "" {
				uiBadge(c, w.state.ClassroomMeta.Term, ToneOutline)
			}
			if uiButton(c, "classroom-refresh-meta", "刷新字典", ButtonOpts{
				Variant:  BtnOutline,
				Size:     SizeSm,
				Icon:     mainIcons.refresh,
				Disabled: metaBusy,
			}).Clicked() && w.handler.OnClassroomRefreshMeta != nil {
				w.handler.OnClassroomRefreshMeta(w.classroomCampusID)
			}
			if uiButton(c, "classroom-query-btn", "查询", ButtonOpts{
				Variant:  BtnPrimary,
				Size:     SizeSm,
				Icon:     mainIcons.search,
				Disabled: queryBusy,
				Loading:  queryBusy,
			}).Clicked() {
				w.triggerClassroomQuery()
			}
		})

		myui.Scroll(c.Key("classroom-page-scroll")).Grow(1).Height(0).FillWidth().
			TrackScroll(&w.classroomScroll).Padding(16, 24, 24, 24).Gap(12).Children(func() {
			switch {
			case queryBusy:
				uiLoadingBanner(c, true, "正在实时查询空闲教室…")
			case w.state.ClassroomMetaLoading:
				uiLoadingBanner(c, true, "正在加载学期与校区字典…")
			case w.state.ClassroomBuildingsLoading:
				uiLoadingBanner(c, true, "正在加载教学楼列表…")
			}
			uiErrorBanner(c, w.state.ClassroomError)

			w.paintClassroomFilterCard(c)
			w.paintClassroomResults(c, queryBusy)
		})
	})
}

func (w *mainWindow) paintClassroomFilterCard(c *myui.Context) {
	tk := tokens(c)

	campusOpts := make([]SelectOption, 0, len(w.state.ClassroomMeta.Campuses)+1)
	campusOpts = append(campusOpts, SelectOption{ID: "", Label: "全部校区"})
	for _, opt := range w.state.ClassroomMeta.Campuses {
		campusOpts = append(campusOpts, SelectOption{ID: opt.ID, Label: opt.Name})
	}

	buildingOpts := make([]SelectOption, 0, len(w.state.ClassroomBuildings)+1)
	buildingOpts = append(buildingOpts, SelectOption{ID: "", Label: "全部楼栋"})
	if w.classroomCampusID != "" && w.state.ClassroomBuildingsCampus == w.classroomCampusID {
		for _, opt := range w.state.ClassroomBuildings {
			buildingOpts = append(buildingOpts, SelectOption{ID: opt.ID, Label: opt.Name})
		}
	}

	uiCard(c).Shrink(0).FillWidth().Padding(14, 16).Gap(10).Children(func() {
		// 行 1：校区 + 教学楼（弹性伸缩防截断）+ 查询模式分段切换。
		myui.Row(c).FillWidth().AlignItems(myui.Center).Gap(10).Children(func() {
			myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(6).Children(func() {
				myui.Text(c, "校区").FontSize(12).TextColor(tk.MutedForeground).SingleLine().Shrink(0)
				campusSel := uiSelect(c, "classroom-campus", &w.classroomCampusID, campusOpts, "全部校区").
					Width(148).Label("校区选择").Disabled(w.state.ClassroomMetaLoading)
				if campusSel.Changed() {
					w.classroomBuildingID = ""
					w.classroomBuildingRestored = true
					if w.handler.OnClassroomCampusChange != nil {
						w.handler.OnClassroomCampusChange(w.classroomCampusID)
					}
				}
			})

			myui.Row(c).Grow(1).MinWidth(180).AlignItems(myui.Center).Gap(6).Children(func() {
				myui.Text(c, "教学楼").FontSize(12).TextColor(tk.MutedForeground).SingleLine().Shrink(0)
				bPlaceholder := "全部楼栋"
				if w.classroomCampusID == "" {
					bPlaceholder = "请先选校区"
				}
				buildingSel := uiSelect(c, "classroom-building", &w.classroomBuildingID, buildingOpts, bPlaceholder).
					Grow(1).MinWidth(140).Label("教学楼选择").
					Disabled(w.classroomCampusID == "" || w.state.ClassroomBuildingsLoading)
				if buildingSel.Changed() && w.handler.OnClassroomBuildingChange != nil {
					w.handler.OnClassroomBuildingChange(w.classroomCampusID, w.classroomBuildingID)
				}
			})

			uiSegmented(c, "classroom-mode", &w.classroomModeIdx, "按周次", "按日期").
				Shrink(0).Label("查询模式")
		})

		// 行 2：周次/星期 或 日期选择。
		myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(10).Children(func() {
			if w.classroomModeIdx == 0 {
				myui.Row(c).Shrink(0).AlignItems(myui.Center).Gap(6).Children(func() {
					myui.Text(c, "周次").FontSize(12).TextColor(tk.MutedForeground).SingleLine().Shrink(0)
					if uiIconButton(c, "classroom-week-prev", mainIcons.left, "上一周", BtnOutline, SizeSm).
						Disabled(w.classroomWeek <= 1).Clicked() {
						w.classroomWeek--
					}
					myui.Row(c).Height(controlHSm).MinWidth(72).Padding(0, 10).Radius(radiusSm).
						Background(tk.Muted).Center().Shrink(0).Children(func() {
						myui.Text(c, "第 "+strconv.Itoa(w.classroomWeek)+" 周").
							FontSize(12).FontWeight(500).TextColor(tk.Foreground).FontFeatures("tnum").SingleLine()
					})
					maxWeek := 30
					if w.state.ClassroomDefaults.LastWeek > 0 && w.state.ClassroomDefaults.LastWeek > maxWeek {
						maxWeek = w.state.ClassroomDefaults.LastWeek
					}
					if uiIconButton(c, "classroom-week-next", mainIcons.right, "下一周", BtnOutline, SizeSm).
						Disabled(w.classroomWeek >= maxWeek).Clicked() {
						w.classroomWeek++
					}
				})

				myui.Row(c).Wrap().AlignItems(myui.Center).Gap(6).Children(func() {
					myui.Text(c, "星期").FontSize(12).TextColor(tk.MutedForeground).SingleLine().Shrink(0)
					for idx, label := range classroomWeekdayLabels {
						dayNum := idx + 1
						if uiToggleChip(c, "classroom-wd-"+strconv.Itoa(dayNum), label, w.classroomWeekday == dayNum).Clicked() {
							w.classroomWeekday = dayNum
						}
					}
				})
			} else {
				myui.Row(c).AlignItems(myui.Center).Gap(8).Children(func() {
					myui.Text(c, "日期").FontSize(12).TextColor(tk.MutedForeground).SingleLine().Shrink(0)
					if uiIconButton(c, "classroom-date-prev", mainIcons.left, "前一天", BtnOutline, SizeSm).Clicked() {
						w.shiftClassroomDate(-1)
					}
					uiInput(c, "classroom-date-input", &w.classroomDate, InputOpts{
						Placeholder: "YYYY-MM-DD",
						Width:       132,
						Height:      controlHSm,
					}).Label("查询日期").FontFeatures("tnum")
					if uiIconButton(c, "classroom-date-next", mainIcons.right, "后一天", BtnOutline, SizeSm).Clicked() {
						w.shiftClassroomDate(1)
					}
					todayStr := strings.TrimSpace(w.state.ClassroomDefaults.Date)
					if todayStr == "" {
						todayStr = strings.TrimSpace(w.state.TodayDate)
					}
					if todayStr != "" {
						if uiButton(c, "classroom-date-today", "今天", ButtonOpts{Variant: BtnOutline, Size: SizeSm}).Clicked() {
							w.classroomDate = todayStr
						}
					}
				})
			}
		})

		// 行 3：6 大节多选 ToggleChip（0102..1112，至少保留一项）+ 本地关键词过滤。
		myui.Row(c).FillWidth().Wrap().AlignItems(myui.Center).Gap(8).Children(func() {
			myui.Row(c).Wrap().AlignItems(myui.Center).Gap(6).Children(func() {
				myui.Text(c, "大节").FontSize(12).TextColor(tk.MutedForeground).SingleLine().Shrink(0)
				for _, slot := range classroom.DefaultSlotDetails() {
					slot := slot
					active := w.classroomSlots[slot.Code]
					chip := uiToggleChip(c, "classroom-slot-"+slot.Code, slot.Code, active).
						Tooltip(slot.Name + " " + slot.StartTime + "~" + slot.EndTime)
					if chip.Clicked() {
						w.toggleClassroomSlot(slot.Code)
					}
				}
			})

			searchRow, _ := uiSearchInput(c, "classroom-keyword", &w.classroomKeyword, "本地过滤教室名、类型或容量")
			searchRow.Grow(1).MinWidth(200)
		})

		if w.state.HasClassroomMeta && strings.TrimSpace(w.state.ClassroomMeta.UpdatedAt) != "" {
			myui.Row(c).FillWidth().AlignItems(myui.Center).Justify(myui.End).Children(func() {
				myui.Text(c, "字典更新于 "+mainTimeText(w.state.ClassroomMeta.UpdatedAt)).
					FontSize(11).TextColor(tk.MutedForeground).FontFeatures("tnum").SingleLine()
			})
		}
	})
}

func (w *mainWindow) paintClassroomResults(c *myui.Context, queryBusy bool) {
	tk := tokens(c)

	if !w.state.HasClassroomReport {
		uiCard(c).FillWidth().MinHeight(220).Center().Children(func() {
			if !queryBusy {
				uiEmptyState(c, mainIcons.building, "选择筛选条件后点击「查询」",
					"支持按校区、教学楼、周次/日期与多节连查实时获取空闲教室", nil)
			}
		})
		return
	}

	report := w.state.ClassroomReport
	keyword := strings.TrimSpace(w.classroomKeyword)
	filtered := filterClassroomItems(report.Items, keyword)

	columns := []DataTableColumn{
		{Title: "教室名", Flex: 1.2, MinWidth: 160, Align: myui.Start},
		{Title: "类型", Flex: 1, MinWidth: 120, Align: myui.Start},
		{Title: "容量", Width: 100, Align: myui.End},
		{Title: "状态", Width: 88, Align: myui.End},
	}

	uiDataTable(c, DataTableSpec{
		Key:       "classroom-data-table",
		Columns:   columns,
		RowCount:  len(filtered),
		RowHeight: 42,
		MinTableW: 480,
		Toolbar: func() {
			myui.Row(c).FillWidth().Wrap().Gap(8).AlignItems(myui.Center).Children(func() {
				countTone := ToneDefault
				withDot := false
				if report.FreeCount > 0 {
					countTone = ToneSuccess
					withDot = true
				}
				uiBadge(c, "空闲 "+strconv.Itoa(report.FreeCount)+" / 共 "+strconv.Itoa(report.TotalCount)+" 间", countTone, withDot)
				if keyword != "" {
					uiBadge(c, "过滤命中 "+strconv.Itoa(len(filtered))+" 间", ToneOutline)
				}
				if scope := formatClassroomQuerySummary(report); scope != "" {
					myui.Text(c, scope).FontSize(12).TextColor(tk.MutedForeground).
						FontFeatures("tnum").Grow(1).MinWidth(140).SingleLine().
						Ellipsis("…").Tooltip(scope)
				} else {
					myui.Spacer(c)
				}
				if strings.TrimSpace(report.CheckedAt) != "" {
					myui.Text(c, "检查于 "+mainTimeText(report.CheckedAt)).
						FontSize(11).TextColor(tk.MutedForeground).FontFeatures("tnum").
						SingleLine().Shrink(0)
				}
			})
		},
		RenderCell: func(row, col int) {
			item := filtered[row]
			switch col {
			case 0:
				uiTableCellText(c, mainTextOr(item.Name, "未命名教室"), false, true)
			case 1:
				uiTableCellText(c, mainTextOr(item.RoomType, "—"), true, false)
			case 2:
				// 纯容量值（如 "(60/60)"），不加冗余「座位」前缀。
				uiTableCellText(c, mainTextOr(item.Seats, "—"), false, true, myui.End)
			case 3:
				uiBadge(c, "空闲可用", ToneSuccess, true)
			}
		},
		Footer: func() {
			if len(filtered) > 0 {
				foot := "当前显示 " + strconv.Itoa(len(filtered)) + " 间空闲教室"
				myui.Text(c, foot).FontSize(12).TextColor(tk.MutedForeground).
					FontFeatures("tnum").SingleLine()
			}
		},
		Empty: func() {
			if len(report.Items) == 0 {
				uiEmptyState(c, mainIcons.building, "该时段暂无空闲教室",
					"可尝试切换校区、教学楼、时段或减少同时勾选的大节", nil)
				return
			}
			uiEmptyState(c, mainIcons.search, "没有匹配关键词的空闲教室",
				"当前共有 "+strconv.Itoa(len(report.Items))+" 间空闲教室，清空过滤词即可查看全部",
				func() {
					if uiButton(c, "classroom-clear-keyword", "清空过滤词", ButtonOpts{Variant: BtnOutline}).Clicked() {
						w.classroomKeyword = ""
					}
				})
		},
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
