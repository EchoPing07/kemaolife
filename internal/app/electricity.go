package app

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/electricity"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// QydkczSessionKey 是 7–10 栋电费网关会话（my_client_ticket）在 KVStore 中的键，等同凭据（P6）。
const QydkczSessionKey = "electricity/qydkcz_session"

const qydkczSessionVersion = 1

// qydkczSession 仅持久化网关 my_client_ticket，绝不保存明文学号、密码或 CAS_SessionId。
type qydkczSession struct {
	Version   int       `json:"version"`
	Ticket    string    `json:"ticket"`
	UpdatedAt time.Time `json:"updatedAt"`
}

// CheckElectricity 按配置中的电费楼栋体系（wanxiao / qydkcz）分流查询电费报告（docs/contract.md §7.3）。
//
//   - wanxiao：2 个主请求（getbindroom + getusedetail）任一失败整体报错，第 3 个采集时刻请求失败静默降级；
//     yearMonth 为空时取 Clock 当月的 YYYY-MM；schoolCode 为空时回落配置值。
//   - qydkcz：仅返回剩余电量与本次查询时间（Usage 为 nil），传 yearMonth 报 1001；
//     优先复用 electricity/qydkcz_session，遇 3002 在 CAS 互斥锁下重登一次。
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

func checkElectricityQydkcz(ctx context.Context, d Deps, cfg model.Config, yearMonth string) (model.ElectricityReport, error) {
	if d.Clock == nil {
		return model.ElectricityReport{}, model.NewError(model.CodeInvalidArgument, "缺少时钟端口")
	}
	doer := d.DualStackHTTP
	if doer == nil {
		doer = d.HTTP
	}
	if doer == nil {
		return model.ElectricityReport{}, model.NewError(model.CodeInvalidArgument, "缺少 HTTP 端口")
	}
	if strings.TrimSpace(yearMonth) != "" {
		return model.ElectricityReport{}, model.NewError(model.CodeBusinessFailed,
			"7–10 栋电表仅支持查询剩余电量，不支持按月查询每日用量")
	}

	room := strings.TrimSpace(cfg.ElectricityRoom)
	if room == "" {
		return model.ElectricityReport{}, model.NewError(model.CodeCredentialMissing,
			"未配置宿舍房间号，请先填写 7–10 栋房间号")
	}

	studentID, password := cfg.ElectricityCredentials()
	separate := cfg.ElectricityUsesSeparateAuth()
	if studentID == "" {
		if separate {
			return model.ElectricityReport{}, model.NewError(model.CodeCredentialMissing,
				"未配置独立电费学号，请先填写电费学号")
		}
		return model.ElectricityReport{}, model.NewError(model.CodeCredentialMissing,
			"未配置学号，请先填写学号")
	}
	if password == "" {
		if separate {
			return model.ElectricityReport{}, model.NewError(model.CodeCredentialMissing,
				"未配置独立电费密码，请先填写电费密码")
		}
		return model.ElectricityReport{}, model.NewError(model.CodeCredentialMissing,
			"未配置教务密码，请先填写教务密码")
	}

	client := electricity.NewQydkczClient(doer, d.QydkczBaseURL)

	// 优先复用已有网关会话；遇 3002 时在 CAS 登录互斥锁下重登一次。
	if ticket := loadQydkczSession(d.Store); ticket != "" {
		status, err := client.Query(ctx, ticket, room)
		if err == nil {
			status.CollectedAt = d.Clock.Now().In(localZone()).Format(time.RFC3339)
			return model.ElectricityReport{Status: status, Usage: nil}, nil
		}
		if model.CodeOf(err) != model.CodeSessionExpired {
			return model.ElectricityReport{}, err
		}
	}

	var newTicket string
	if err := withCASLoginLock(ctx, func() error {
		var loginErr error
		newTicket, loginErr = client.Login(ctx, studentID, password)
		return loginErr
	}); err != nil {
		return model.ElectricityReport{}, err
	}

	if d.Store != nil {
		if err := saveQydkczSession(d.Store, d.Clock.Now(), newTicket); err != nil {
			return model.ElectricityReport{}, err
		}
	}

	status, err := client.Query(ctx, newTicket, room)
	if err != nil {
		if model.CodeOf(err) == model.CodeSessionExpired {
			return model.ElectricityReport{}, model.NewError(model.CodeSessionExpired,
				"7–10 栋电费会话失效且重新登录未成功，请确认账号密码后重试")
		}
		return model.ElectricityReport{}, err
	}
	status.CollectedAt = d.Clock.Now().In(localZone()).Format(time.RFC3339)
	return model.ElectricityReport{Status: status, Usage: nil}, nil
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

// ClearElectricitySession 删除 7–10 栋电费网关会话（键不存在视为成功）。
func ClearElectricitySession(d Deps) error {
	if d.Store == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	if err := d.Store.Delete(QydkczSessionKey); err != nil && !errors.Is(err, core.ErrKeyNotFound) {
		return model.WrapError(model.CodeNetworkDown, "清理电费会话失败", err)
	}
	return nil
}

func loadQydkczSession(store core.KVStore) string {
	if store == nil {
		return ""
	}
	raw, err := store.Get(QydkczSessionKey)
	if err != nil || len(raw) == 0 {
		return ""
	}
	var sess qydkczSession
	if err := json.Unmarshal(raw, &sess); err != nil {
		return ""
	}
	if sess.Version != qydkczSessionVersion {
		return ""
	}
	return strings.TrimSpace(sess.Ticket)
}

func saveQydkczSession(store core.KVStore, updatedAt time.Time, ticket string) error {
	sess := qydkczSession{
		Version:   qydkczSessionVersion,
		Ticket:    strings.TrimSpace(ticket),
		UpdatedAt: updatedAt,
	}
	raw, err := json.Marshal(sess)
	if err != nil {
		return model.WrapError(model.CodeMalformedResponse, "电费会话编码失败", err)
	}
	if err := store.Put(QydkczSessionKey, raw); err != nil {
		return model.WrapError(model.CodeNetworkDown, "电费会话写入失败", err)
	}
	return nil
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
