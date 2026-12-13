package tenskills

import (
	"sort"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// Query 是纯函数：按模块（德育/智育/体育/美育/劳育）与类别（all/regular/required）
// 筛选本地十项全能快照，并做显式稳定排序；不读时钟、无副作用。
//
// Summary 与 Warning 始终反映快照全量概况；
// Items、RegularCount 与 RequiredCount 返回符合 module 与 kind 条件的当前筛选结果。
func Query(snap *Snapshot, module string, kind string) (model.TenSkillsReport, error) {
	module = strings.TrimSpace(module)
	if module != "" && !isValidModule(module) {
		return model.TenSkillsReport{}, model.NewError(model.CodeInvalidArgument,
			"无效的五育模块筛选条件，仅支持德育/智育/体育/美育/劳育")
	}

	kind = strings.ToLower(strings.TrimSpace(kind))
	switch kind {
	case "", KindAll, KindRegular, KindRequired:
	default:
		return model.TenSkillsReport{}, model.NewError(model.CodeInvalidArgument,
			"无效的明细类别筛选条件，仅支持 all/regular/required")
	}

	report := model.TenSkillsReport{
		ModuleFilter: module,
		KindFilter:   kind,
		Summary: model.TenSkillsSummary{
			Modules: []model.TenSkillsModule{},
		},
		Items: []model.TenSkillsItem{},
	}
	if snap == nil {
		return report, nil
	}
	if !snap.SyncedAt.IsZero() {
		report.SyncedAt = snap.SyncedAt.In(time.Local).Format(time.RFC3339)
	}

	report.Summary = cloneSummary(snap.Summary)
	report.Warning = cloneWarning(snap.Warning)

	regularCount := 0
	requiredCount := 0
	items := make([]model.TenSkillsItem, 0, len(snap.Items))

	for _, it := range snap.Items {
		if module != "" && it.Module != module {
			continue
		}
		if kind != "" && kind != KindAll && it.Kind != kind {
			continue
		}
		switch it.Kind {
		case KindRegular:
			regularCount++
		case KindRequired:
			requiredCount++
		}
		items = append(items, it)
	}

	sort.SliceStable(items, func(i, j int) bool {
		a, b := items[i], items[j]
		if ka, kb := kindOrder(a.Kind), kindOrder(b.Kind); ka != kb {
			return ka < kb
		}
		if ma, mb := moduleOrder(a.Module), moduleOrder(b.Module); ma != mb {
			return ma < mb
		}
		if a.Module != b.Module {
			return a.Module < b.Module
		}
		if a.AwardedAt != b.AwardedAt {
			return a.AwardedAt > b.AwardedAt
		}
		if a.Score != b.Score {
			return a.Score > b.Score
		}
		if a.Name != b.Name {
			return a.Name < b.Name
		}
		if a.Activity != b.Activity {
			return a.Activity < b.Activity
		}
		if a.SubCategory != b.SubCategory {
			return a.SubCategory < b.SubCategory
		}
		if a.Direction != b.Direction {
			return a.Direction < b.Direction
		}
		return a.Note < b.Note
	})

	report.RegularCount = regularCount
	report.RequiredCount = requiredCount
	report.Items = items
	return report, nil
}

func isValidModule(m string) bool {
	for _, def := range canonicalModules {
		if def.name == m {
			return true
		}
	}
	return false
}

func kindOrder(kind string) int {
	switch kind {
	case KindRegular:
		return 0
	case KindRequired:
		return 1
	default:
		return 2
	}
}

func moduleOrder(module string) int {
	for i, def := range canonicalModules {
		if def.name == module {
			return i
		}
	}
	return len(canonicalModules)
}

func cloneSummary(s model.TenSkillsSummary) model.TenSkillsSummary {
	out := s
	if s.Modules != nil {
		out.Modules = make([]model.TenSkillsModule, len(s.Modules))
		copy(out.Modules, s.Modules)
	} else {
		out.Modules = []model.TenSkillsModule{}
	}
	return out
}

func cloneWarning(w model.TenSkillsWarning) model.TenSkillsWarning {
	out := w
	if len(w.MissingScores) > 0 {
		out.MissingScores = append([]string(nil), w.MissingScores...)
	} else {
		out.MissingScores = nil
	}
	if len(w.MissingRequired) > 0 {
		out.MissingRequired = append([]string(nil), w.MissingRequired...)
	} else {
		out.MissingRequired = nil
	}
	return out
}
