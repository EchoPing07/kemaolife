package library

import (
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// allBranches 是 OPAC /SMJS/jdjs 提供的全量 40 个馆藏地选项（api-docs/008 §4.2）。
var allBranches = []model.LibraryBranchOption{
	{ID: "SJYL", Name: "白云报刊阅览室"},
	{ID: "SJGK", Name: "白云过刊阅览室"},
	{ID: "SJGJ", Name: "白云教材工具书库"},
	{ID: "MJSK", Name: "白云密集书库"},
	{ID: "SJSK", Name: "白云书库"},
	{ID: "ZRKX", Name: "白云书库2"},
	{ID: "CWTC", Name: "茶文献特藏室"},
	{ID: "000219", Name: "党建资料室"},
	{ID: "000220", Name: "东侧走廊书架"},
	{ID: "000235", Name: "二楼南大堂书展区"},
	{ID: "000233", Name: "广州远智教育科技有限公司"},
	{ID: "000229", Name: "纪检室"},
	{ID: "000210", Name: "教材开发中心503"},
	{ID: "SZZL", Name: "马克思主义学院分馆（五号楼316）"},
	{ID: "000231", Name: "青禾荐书专列"},
	{ID: "000209", Name: "清远报刊阅览室"},
	{ID: "000214", Name: "清远过刊室"},
	{ID: "000230", Name: "清远教材资料室"},
	{ID: "D001", Name: "清远开架书库1"},
	{ID: "000211", Name: "清远开架书库2"},
	{ID: "000218", Name: "清远开架书库3"},
	{ID: "000212", Name: "清远密集书库"},
	{ID: "000234", Name: "清远密集书库（104）"},
	{ID: "000223", Name: "热门图书专柜（二楼大厅）"},
	{ID: "000215", Name: "商贸学院分馆"},
	{ID: "SWZL", Name: "生物资料室"},
	{ID: "FHSK", Name: "食品生物学院分馆"},
	{ID: "000226", Name: "特藏室"},
	{ID: "000227", Name: "剔旧库"},
	{ID: "WSYL", Name: "天河报刊阅览室"},
	{ID: "WSSK", Name: "天河书库"},
	{ID: "000221", Name: "西侧走廊书架"},
	{ID: "000222", Name: "信息学院智谷书吧"},
	{ID: "XSC", Name: "学生处"},
	{ID: "000213", Name: "一站式社区"},
	{ID: "000225", Name: "艺术设计学院分馆"},
	{ID: "208", Name: "质量管理办公室"},
	{ID: "000232", Name: "致知荐书专列"},
	{ID: "000224", Name: "主题图书专柜（二楼自习区圆形木质书架）"},
	{ID: "000217", Name: "组织宣传统战部"},
}

// Branches 返回全部馆藏地选项的副本。
func Branches() []model.LibraryBranchOption {
	out := make([]model.LibraryBranchOption, len(allBranches))
	copy(out, allBranches)
	return out
}

// ResolveBranch 按「精确代码 → 忽略大小写代码 → 精确名称 → 唯一名称包含」解析馆藏地。
//
// 空字符串表示不限馆藏地，返回零值与 nil；未匹配或匹配多个结果返回 2001 参数错误。
func ResolveBranch(input string) (model.LibraryBranchOption, error) {
	q := strings.TrimSpace(input)
	if q == "" {
		return model.LibraryBranchOption{}, nil
	}

	var exactID []model.LibraryBranchOption
	var foldID []model.LibraryBranchOption
	var exactName []model.LibraryBranchOption
	var partialName []model.LibraryBranchOption
	lowerQ := strings.ToLower(q)

	for _, b := range allBranches {
		if b.ID == q {
			exactID = append(exactID, b)
			continue
		}
		if strings.EqualFold(b.ID, q) {
			foldID = append(foldID, b)
			continue
		}
		if strings.EqualFold(b.Name, q) {
			exactName = append(exactName, b)
			continue
		}
		if strings.Contains(strings.ToLower(b.Name), lowerQ) {
			partialName = append(partialName, b)
		}
	}

	for _, bucket := range [][]model.LibraryBranchOption{exactID, foldID, exactName, partialName} {
		if len(bucket) == 1 {
			return bucket[0], nil
		}
		if len(bucket) > 1 {
			return model.LibraryBranchOption{}, model.NewError(model.CodeInvalidArgument,
				"馆藏地名称匹配到多个结果，请提供更具体的名称或馆藏地代码")
		}
	}
	return model.LibraryBranchOption{}, model.NewError(model.CodeInvalidArgument,
		"未找到匹配的馆藏地，请检查馆藏地名称或代码")
}
