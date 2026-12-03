package timetable

import "testing"

const sampleGridHTML = `<table>
<tr>
  <th>时间</th><th>周一</th><th>周二</th><th>周三</th><th>周四</th><th>周五</th><th>周六</th><th>周日</th>
</tr>
<tr>
  <td name="timeTd">第一大节</td>
  <td rowspan="2" name="kbDataTd">
    <ul class="courselists">
      <li class="courselists-item qz-hasCourse-1">
        <div class="qz-hasCourse-title">课程甲 &amp; 实训</div>
        <p><span class="qz-hasCourse-detailitem qz-hasCourse-abbrinfo">
          老师:教师甲;时间:1-4周[1-4节];地点:<楼栋>(<地点A>)
        </span></p>
      </li>
    </ul>
  </td>
  <td rowspan="1" name="kbDataTd"></td>
  <td rowspan="1" name="kbDataTd"></td>
  <td rowspan="1" name="kbDataTd">
    <ul class="courselists">
      <li class="courselists-item qz-hasCourse-1">
        <div class="qz-hasCourse-title">课程乙</div>
        <p><span class="qz-hasCourse-detailitem qz-hasCourse-abbrinfo">
          老师:教师甲;时间:9周[1-4节];地点:<楼栋>(<地点D>)
        </span></p>
      </li>
    </ul>
  </td>
  <td rowspan="2" name="kbDataTd">
    <ul class="courselists">
      <li class="courselists-item qz-hasCourse-1">
        <div class="qz-hasCourse-title">课程乙</div>
        <p><span class="qz-hasCourse-detailitem qz-hasCourse-abbrinfo">
          老师:教师甲;时间:1-3,6-8周[1-4节];地点:<楼栋>(<地点B>)
        </span></p>
      </li>
      <li class="courselists-item qz-hasCourse-1">
        <div class="qz-hasCourse-title">课程乙</div>
        <p><span class="qz-hasCourse-detailitem qz-hasCourse-abbrinfo">
          老师:教师甲;时间:11-12,14-17周[1-4节];地点:<楼栋>(<地点B>)
        </span></p>
      </li>
      <li class="courselists-item qz-hasCourse-1">
        <div class="qz-hasCourse-title">课程乙</div>
        <p><span class="qz-hasCourse-detailitem qz-hasCourse-abbrinfo">
          老师:教师乙;时间:13周[1-4节];地点:<楼栋>(<地点B>)
        </span></p>
      </li>
    </ul>
    <div class="qz-tooltipContent">
      <ul class="qz-toolitiplists">
        <li class="qz-toolitiplists">
          <div class="qz-tooltipContent-title">课程乙</div>
          <div class="qz-tooltipContent-detailitem">老师：教师乙</div>
        </li>
      </ul>
    </div>
  </td>
  <td rowspan="2" name="kbDataTd">
    <ul class="courselists">
      <li class="courselists-item qz-hasCourse-1">
        <div class="qz-hasCourse-title">课程丙</div>
        <p><span class="qz-hasCourse-detailitem qz-hasCourse-abbrinfo">
          老师:教师丙;时间:11-14周[1-4节];地点:<楼栋>(<地点C>)
        </span></p>
      </li>
    </ul>
  </td>
  <td rowspan="1" name="kbDataTd"></td>
</tr>
<tr>
  <td name="timeTd">第二大节</td>
  <td rowspan="1" name="kbDataTd">
    <ul class="courselists">
      <li class="courselists-item qz-hasCourse-1">
        <div class="qz-hasCourse-title">课程丁</div>
        <p><span class="qz-hasCourse-detailitem qz-hasCourse-abbrinfo">
          老师:教师戊;时间:8周[3-4节];地点:<楼栋>(<地点A>)
        </span></p>
      </li>
    </ul>
  </td>
  <td rowspan="1" name="kbDataTd"></td>
  <td rowspan="1" name="kbDataTd"></td>
  <td rowspan="1" name="kbDataTd"></td>
</tr>
<tr>
  <td name="timeTd">第三大节</td>
  <td rowspan="1" name="kbDataTd"></td>
  <td rowspan="2" name="kbDataTd"></td>
  <td rowspan="1" name="kbDataTd"></td>
  <td rowspan="1" name="kbDataTd"></td>
  <td rowspan="1" name="kbDataTd"></td>
  <td rowspan="1" name="kbDataTd"></td>
  <td rowspan="1" name="kbDataTd">
    <ul class="courselists">
      <li class="courselists-item qz-hasCourse-1">
        <div class="qz-hasCourse-title">课程丙</div>
        <p><span class="qz-hasCourse-detailitem qz-hasCourse-abbrinfo">
          老师:教师丁;时间:15-17周[5-8节];地点:<楼栋>(<地点C>)
        </span></p>
      </li>
      <li class="courselists-item qz-hasCourse-1">
        <div class="qz-hasCourse-title">课程丙</div>
        <p><span class="qz-hasCourse-detailitem qz-hasCourse-abbrinfo">
          老师:教师丁;时间:18周[5-6节];地点:<楼栋>(<地点C>)
        </span></p>
      </li>
    </ul>
  </td>
</tr>
<tr>
  <td name="timeTd">备注</td>
  <td colspan="7">无课表课程说明</td>
</tr>
</table>`

func TestParseCourseGridRowspanAndWeekdays(t *testing.T) {
	entries := ParseCourseGrid(sampleGridHTML)
	if len(entries) != 9 {
		t.Fatalf("entries = %d, want 9: %+v", len(entries), entries)
	}

	// 验证 HTML 实体反转义与跨行占位后第二大节星期偏移（周一被 rowspan=2 占掉，首格应为周二）。
	if entries[0].Name != "课程甲 & 实训" || entries[0].Weekday != 1 || entries[0].Periods != "1-4" || entries[0].Teacher != "教师甲" {
		t.Errorf("entries[0] = %+v", entries[0])
	}
	// 周五 3 条（含第 13 周换教师）
	if entries[2].Weekday != 5 || entries[2].Teacher != "教师甲" || !equalInts(entries[2].Weeks, []int{1, 2, 3, 6, 7, 8}) {
		t.Errorf("entries[2] = %+v", entries[2])
	}
	if entries[4].Weekday != 5 || entries[4].Teacher != "教师乙" || !equalInts(entries[4].Weeks, []int{13}) {
		t.Errorf("entries[4] = %+v", entries[4])
	}
	// 周六
	if entries[5].Name != "课程丙" || entries[5].Weekday != 6 || entries[5].Teacher != "教师丙" {
		t.Errorf("entries[5] = %+v", entries[5])
	}
	// 第二大节首个 kbDataTd 因周一 rowspan=2，必须落到周二（Weekday=2）。
	if entries[6].Name != "课程丁" || entries[6].Weekday != 2 || entries[6].Periods != "3-4" {
		t.Errorf("entries[6] = %+v, want weekday 2", entries[6])
	}
	// 周日两条
	if entries[7].Name != "课程丙" || entries[7].Weekday != 7 || entries[7].Periods != "5-8" || entries[7].Teacher != "教师丁" {
		t.Errorf("entries[7] = %+v", entries[7])
	}
	if entries[8].Name != "课程丙" || entries[8].Weekday != 7 || entries[8].Periods != "5-6" || entries[8].Teacher != "教师丁" {
		t.Errorf("entries[8] = %+v", entries[8])
	}
}

func TestParseGridWeeksParity(t *testing.T) {
	cases := []struct {
		in   string
		want []int
	}{
		{"1-3,6-8周", []int{1, 2, 3, 6, 7, 8}},
		{"13周", []int{13}},
		{"1-8(单)周", []int{1, 3, 5, 7}},
		{"1-8单周", []int{1, 3, 5, 7}},
		{"2-10周(双)", []int{2, 4, 6, 8, 10}},
		{"1-7(单),10-12周", []int{1, 3, 5, 7, 10, 11, 12}},
		{"1-3,6-8(双)周", []int{2, 6, 8}},
	}
	for _, tc := range cases {
		got, err := parseGridWeeks(tc.in)
		if err != nil {
			t.Errorf("parseGridWeeks(%q): %v", tc.in, err)
			continue
		}
		if !equalInts(got, tc.want) {
			t.Errorf("parseGridWeeks(%q) = %v, want %v", tc.in, got, tc.want)
		}
	}
}

func TestApplyGridTeachersSplitByWeekAndWeekday(t *testing.T) {
	grid := ParseCourseGrid(sampleGridHTML)
	lessons := []Lesson{
		{Name: "课程乙", Weekday: 5, Periods: "1-4", Weeks: []int{1, 2, 3, 6, 7, 8}, Teacher: "教师甲,教师乙", Location: "<地点B>", WeeksText: "1-3,6-8周"},
		{Name: "课程乙", Weekday: 5, Periods: "1-4", Weeks: []int{11, 12, 14, 15, 16, 17}, Teacher: "教师甲,教师乙", Location: "<地点B>", WeeksText: "11-12,14-17周"},
		{Name: "课程乙", Weekday: 5, Periods: "1-4", Weeks: []int{13}, Teacher: "教师甲,教师乙", Location: "<地点B>", WeeksText: "13周"},
		{Name: "课程乙", Weekday: 4, Periods: "1-4", Weeks: []int{9}, Teacher: "教师甲,教师乙", Location: "<地点D>", WeeksText: "9周"},
		{Name: "课程丙", Weekday: 6, Periods: "1-4", Weeks: []int{11, 12, 13, 14}, Teacher: "教师丙,教师丁", Location: "<地点C>", WeeksText: "11-14周"},
		{Name: "课程丙", Weekday: 7, Periods: "5-8", Weeks: []int{15, 16, 17}, Teacher: "教师丙,教师丁", Location: "<地点C>", WeeksText: "15-17周"},
		{Name: "课程丙", Weekday: 7, Periods: "5-6", Weeks: []int{18}, Teacher: "教师丙,教师丁", Location: "<地点C>", WeeksText: "18周"},
		{Name: "课程单师", Weekday: 1, Periods: "1-2", Weeks: []int{1}, Teacher: "教师己", Location: "<地点A>", WeeksText: "1周"},
	}

	got := applyGridTeachers(lessons, grid)
	wantTeachers := []string{"教师甲", "教师甲", "教师乙", "教师甲", "教师丙", "教师丁", "教师丁", "教师己"}
	if len(got) != len(wantTeachers) {
		t.Fatalf("len = %d, want %d: %+v", len(got), len(wantTeachers), got)
	}
	for i, want := range wantTeachers {
		if got[i].Teacher != want {
			t.Errorf("got[%d] (%s weekday=%d weeks=%v) teacher = %q, want %q",
				i, got[i].Name, got[i].Weekday, got[i].Weeks, got[i].Teacher, want)
		}
		if got[i].Location != lessons[i].Location {
			t.Errorf("got[%d].Location = %q, want %q (must keep clean viweType=1 location)", i, got[i].Location, lessons[i].Location)
		}
	}
}

// 同一 sktime 片段内不同周次由不同教师授课时，必须按教师拆成独立课节并重算 WeeksText。
func TestApplyGridTeachersSplitsSingleSktimeSegment(t *testing.T) {
	lessons := []Lesson{
		{
			Name:      "课程乙",
			Weekday:   5,
			Periods:   "1-4",
			Weeks:     []int{1, 2, 3, 4, 5, 6},
			Teacher:   "教师甲,教师乙",
			Location:  "<地点B>",
			WeeksText: "1-6周",
		},
	}
	grid := []GridEntry{
		{Name: "课程乙", Weekday: 5, Periods: "1-4", Weeks: []int{1, 2, 3}, Teacher: "教师甲"},
		{Name: "课程乙", Weekday: 5, Periods: "1-4", Weeks: []int{4, 5, 6}, Teacher: "教师乙"},
	}

	got := applyGridTeachers(lessons, grid)
	if len(got) != 2 {
		t.Fatalf("len = %d, want 2: %+v", len(got), got)
	}
	if got[0].Teacher != "教师甲" || !equalInts(got[0].Weeks, []int{1, 2, 3}) || got[0].WeeksText != "1-3周" || got[0].Location != "<地点B>" {
		t.Errorf("got[0] = %+v", got[0])
	}
	if got[1].Teacher != "教师乙" || !equalInts(got[1].Weeks, []int{4, 5, 6}) || got[1].WeeksText != "4-6周" || got[1].Location != "<地点B>" {
		t.Errorf("got[1] = %+v", got[1])
	}
}

// 同一周同一节次确实由两位教师合上时，如实保留两位教师（并去重）。
func TestApplyGridTeachersPreservesCoTeaching(t *testing.T) {
	lessons := []Lesson{
		{Name: "课程乙", Weekday: 5, Periods: "1-4", Weeks: []int{5}, Teacher: "教师甲,教师乙", Location: "<地点B>", WeeksText: "5周"},
	}
	grid := []GridEntry{
		{Name: "课程乙", Weekday: 5, Periods: "1-4", Weeks: []int{5}, Teacher: "教师甲"},
		{Name: "课程乙", Weekday: 5, Periods: "1-4", Weeks: []int{5}, Teacher: "教师乙"},
	}
	got := applyGridTeachers(lessons, grid)
	if len(got) != 1 || got[0].Teacher != "教师甲,教师乙" {
		t.Fatalf("got = %+v, want co-teaching preserved", got)
	}
}

// 网格页未命中时保留原合并教师，不清空、不报错。
func TestApplyGridTeachersFallbackWhenUnmatched(t *testing.T) {
	lessons := []Lesson{
		{Name: "课程未命中", Weekday: 5, Periods: "1-4", Weeks: []int{5}, Teacher: "教师甲,教师乙", Location: "<地点B>", WeeksText: "5周"},
	}
	grid := []GridEntry{
		{Name: "课程乙", Weekday: 5, Periods: "1-4", Weeks: []int{5}, Teacher: "教师甲"},
	}
	got := applyGridTeachers(lessons, grid)
	if len(got) != 1 || got[0].Teacher != "教师甲,教师乙" {
		t.Fatalf("got = %+v, want fallback to original teacher", got)
	}
}
