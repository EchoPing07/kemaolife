package app

import (
	"context"
	"fmt"
	"strings"

	"github.com/EchoPing07/kemaolife/internal/core/electricity"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// CheckElectricity 按配置中的电费楼栋体系（wanxiao / qydkcz）分流查询电费报告（docs/contract.md §7.3）。
//
//   - wanxiao：2 个主请求（getbindroom + getusedetail）任一失败整体报错，第 3 个采集时刻请求失败静默降级；
//     yearMonth 为空时取 Clock 当月的 YYYY-MM；schoolCode 为空时回落配置值。
//   - qydkcz：仅返回剩余电量与本次查询时间（Usage 为 nil），传 yearMonth 报 1001；
//     具体编排见 electricity_qydkcz.go。
func CheckElectricity(ctx context.Context, d Deps, cfg model.Config, yearMonth string) (model.ElectricityReport, error) {
	if cfg.NormalizedElectricityProvider() == model.ElectricityProviderQydkcz {
		return checkElectricityQydkcz(ctx, d, cfg, yearMonth)
	}
	if err := ensureDeps(d, true, false); err != nil {
		return model.ElectricityReport{}, err
	}

	// 参数校验先于凭据检查：月份写错是命令问题，与账号无关（docs/contract.md §8 2001）。
	if yearMonth == "" {
		yearMonth = d.Clock.Now().In(localZone()).Format("2006-01")
	}
	normalized, err := normalizeYearMonth(yearMonth)
	if err != nil {
		return model.ElectricityReport{}, err
	}

	studentID, schoolCode, err := electricityCredentials(d, cfg)
	if err != nil {
		return model.ElectricityReport{}, err
	}

	client := electricity.NewClient(d.HTTP, d.ElectricityEndpoint)

	status, roomVerify, err := client.GetBindRoom(ctx, studentID, schoolCode)
	if err != nil {
		return model.ElectricityReport{}, err
	}
	status.Provider = model.ElectricityProviderWanxiao

	usage, err := client.GetUseDetail(ctx, studentID, schoolCode, roomVerify, normalized)
	if err != nil {
		// 主请求任一失败整体报错，不返回半份数据。
		return model.ElectricityReport{}, err
	}

	electricity.WithEstimate(&status, usage.Days)

	// 「数据截至」优先用 getstuindexpage 的 collecdate（真实采集时刻），
	// 拿不到再退到 getusedetail 的 opdtdate（只有截止日，无时刻）。
	// 同时取 modlist[0].todayuse 作为独立字段（不混入 usage.Days）。
	if idx, err := client.GetIndexPage(ctx, studentID, schoolCode); err == nil {
		if idx.CollectedAt != "" {
			if normalizedAt, ok := normalizeTimestamp(idx.CollectedAt); ok {
				status.CollectedAt = normalizedAt
			}
		}
		status.TodayUse = idx.TodayUse
	}
	if status.CollectedAt == "" && usage.DataUntil != "" {
		if normalizedAt, ok := normalizeTimestamp(usage.DataUntil); ok {
			status.CollectedAt = normalizedAt
		}
	}

	return model.ElectricityReport{Status: status, Usage: &usage}, nil
}

// CheckElectricityToday 仅发 1 次 getstuindexpage 请求，返回今日截至采集时刻的累计用量。
// 仅 wanxiao 支持；qydkcz 下直接报 1001；缺失 todayuse 时返回 4002（docs/contract.md §2、§7.3）。
func CheckElectricityToday(ctx context.Context, d Deps, cfg model.Config) (model.ElectricityToday, error) {
	if cfg.NormalizedElectricityProvider() == model.ElectricityProviderQydkcz {
		return model.ElectricityToday{}, model.NewError(model.CodeBusinessFailed,
			"7–10 栋电表不支持查询今日用量")
	}
	if err := ensureDeps(d, true, false); err != nil {
		return model.ElectricityToday{}, err
	}
	studentID, schoolCode, err := electricityCredentials(d, cfg)
	if err != nil {
		return model.ElectricityToday{}, err
	}
	client := electricity.NewClient(d.HTTP, d.ElectricityEndpoint)
	idx, err := client.GetIndexPage(ctx, studentID, schoolCode)
	if err != nil {
		return model.ElectricityToday{}, err
	}
	if idx.TodayUse == nil {
		return model.ElectricityToday{}, model.NewError(model.CodeMalformedResponse,
			"电费首页数据未返回今日用量（todayuse）")
	}
	collectedAt := ""
	if idx.CollectedAt != "" {
		if normalizedAt, ok := normalizeTimestamp(idx.CollectedAt); ok {
			collectedAt = normalizedAt
		}
	}
	return model.ElectricityToday{
		TodayUse:    *idx.TodayUse,
		Unit:        "度",
		CollectedAt: collectedAt,
	}, nil
}

func electricityCredentials(d Deps, cfg model.Config) (studentID, schoolCode string, err error) {
	// 电费学号可以独立于教务学号（docs/android.md tab3「继承教务信息」开关）。
	studentID = cfg.ElectricityStudent()
	if studentID == "" {
		return "", "", model.NewError(model.CodeCredentialMissing,
			"未配置学号，请先填写学号")
	}
	schoolCode = cfg.CustomerCode
	if schoolCode == "" {
		schoolCode = d.DefaultCustomerCode
	}
	if schoolCode == "" {
		return "", "", model.NewError(model.CodeCredentialMissing,
			"缺少学校代码，请填写学校代码")
	}
	return studentID, schoolCode, nil
}

// normalizeYearMonth 校验并补零 YYYY-MM（api-docs/windows.md §6.2）。
func normalizeYearMonth(s string) (string, error) {
	parts := strings.SplitN(strings.TrimSpace(s), "-", 2)
	if len(parts) != 2 || len(parts[0]) != 4 {
		return "", model.NewError(model.CodeInvalidArgument,
			fmt.Sprintf("月份格式应为 YYYY-MM: %q", s))
	}
	if len(parts[1]) > 2 || parts[1] == "" {
		return "", model.NewError(model.CodeInvalidArgument,
			fmt.Sprintf("月份格式应为 YYYY-MM: %q", s))
	}
	month := parts[1]
	if len(month) == 1 {
		month = "0" + month
	}
	if month < "01" || month > "12" {
		return "", model.NewError(model.CodeInvalidArgument,
			fmt.Sprintf("月份超出 01-12: %q", s))
	}
	return parts[0] + "-" + month, nil
}
