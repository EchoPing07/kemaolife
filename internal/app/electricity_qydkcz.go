package app

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"strings"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/electricity"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

const (
	// QydkczSessionKey 是 7–10 栋电费网关会话（my_client_ticket）在 KVStore 中的键，等同凭据（P6）。
	QydkczSessionKey = "electricity/qydkcz_session"
	// QydkczIdentityKey 缓存 openId 换取的加密 wechatUserId（Version=1），仅写入加密 KVStore，不进日志。
	QydkczIdentityKey = "electricity/qydkcz_identity"

	qydkczSessionVersion  = 1
	qydkczIdentityVersion = 1
)

// qydkczSession 仅持久化网关 my_client_ticket，绝不保存明文学号、密码或 CAS_SessionId。
type qydkczSession struct {
	Version   int       `json:"version"`
	Ticket    string    `json:"ticket"`
	UpdatedAt time.Time `json:"updatedAt"`
}

// qydkczIdentity 持久化换取后的 wechatUserId 密文；SourceHash 为来源 openId 的 SHA-256，
// 用于防止用户改配置里的 openId 后复用他人密文（P3），绝不落盘 openId 原文。
type qydkczIdentity struct {
	Version      int       `json:"version"`
	WechatUserID string    `json:"wechatUserId"`
	SourceHash   string    `json:"sourceHash,omitempty"`
	UpdatedAt    time.Time `json:"updatedAt"`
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

	// 前置检查顺序（docs/contract.md §7.3）：yearMonth → 房间号 → 微信电费凭证 → 学号密码。
	directWechatID, openID, linkMeterID := electricity.ParseWechatCredential(cfg.ElectricityWechatID)
	room := strings.TrimSpace(cfg.ElectricityRoom)
	if room == "" {
		room = linkMeterID
	}
	if room == "" {
		return model.ElectricityReport{}, model.NewError(model.CodeCredentialMissing,
			"未配置宿舍房间号，请先填写 7–10 栋房间号")
	}
	if directWechatID == "" && openID == "" {
		return model.ElectricityReport{}, model.NewError(model.CodeCredentialMissing,
			"未配置 7–10 栋微信电费凭证，请配置 electricityWechatId（微信电费页面链接 / openId / wechatUserId）")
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
	ticket := loadQydkczSession(d.Store)

	relogin := func() error {
		var newTicket string
		if err := withCASLoginLock(ctx, func() error {
			var loginErr error
			newTicket, loginErr = client.Login(ctx, studentID, password)
			return loginErr
		}); err != nil {
			return err
		}
		if d.Store != nil {
			if err := saveQydkczSession(d.Store, d.Clock.Now(), newTicket); err != nil {
				return err
			}
		}
		ticket = newTicket
		return nil
	}

	if ticket == "" {
		if err := relogin(); err != nil {
			return model.ElectricityReport{}, err
		}
	}

	// exchangeOpenID 调 index 换取新密文并更新缓存；遇 3002 重登网关会话后重试一次。
	exchangeOpenID := func() (string, error) {
		newID, err := client.ResolveWechatUserID(ctx, ticket, openID)
		if err != nil && model.CodeOf(err) == model.CodeSessionExpired {
			if reloginErr := relogin(); reloginErr != nil {
				return "", reloginErr
			}
			newID, err = client.ResolveWechatUserID(ctx, ticket, openID)
		}
		if err != nil {
			return "", err
		}
		if d.Store != nil {
			if err := saveQydkczIdentity(d.Store, d.Clock.Now(), newID, openID); err != nil {
				return "", err
			}
		}
		return newID, nil
	}

	wechatUserID := directWechatID
	if wechatUserID == "" {
		wechatUserID = loadQydkczIdentity(d.Store, openID)
		if wechatUserID == "" {
			var err error
			wechatUserID, err = exchangeOpenID()
			if err != nil {
				return model.ElectricityReport{}, err
			}
		}
	}

	// 重试均有界：3002 最多重登 2 次（覆盖重登期间 ticket 再次失效），密文重换最多 1 次。
	reloginCount, exchangedCount := 0, 0
	for {
		status, err := client.Query(ctx, ticket, room, wechatUserID)
		if err == nil {
			status.CollectedAt = d.Clock.Now().In(localZone()).Format(time.RFC3339)
			return model.ElectricityReport{Status: status, Usage: nil}, nil
		}

		switch model.CodeOf(err) {
		case model.CodeSessionExpired:
			if reloginCount >= 2 {
				return model.ElectricityReport{}, model.NewError(model.CodeSessionExpired,
					"7–10 栋电费会话失效且重新登录未成功，请确认账号密码后重试")
			}
			reloginCount++
			if reloginErr := relogin(); reloginErr != nil {
				return model.ElectricityReport{}, reloginErr
			}
			continue
		case model.CodeBusinessFailed:
			if openID == "" || exchangedCount >= 1 {
				return model.ElectricityReport{}, err
			}
			exchangedCount++
			// 缓存的 wechatUserId 可能失效：绕过缓存强制重换一次密文（内部处理 3002 重登）。
			newID, resolveErr := exchangeOpenID()
			if resolveErr != nil {
				return model.ElectricityReport{}, resolveErr
			}
			wechatUserID = newID
			continue
		default:
			return model.ElectricityReport{}, err
		}
	}
}

// ClearElectricitySession 同时删除 7–10 栋电费网关会话与微信密文缓存（键不存在视为成功）。
func ClearElectricitySession(d Deps) error {
	if d.Store == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	for _, key := range []string{QydkczSessionKey, QydkczIdentityKey} {
		if err := d.Store.Delete(key); err != nil && !errors.Is(err, core.ErrKeyNotFound) {
			return model.WrapError(model.CodeNetworkDown, "清理电费会话失败", err)
		}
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

func qydkczOpenIDHash(openID string) string {
	sum := sha256.Sum256([]byte(openID))
	return hex.EncodeToString(sum[:])
}

func loadQydkczIdentity(store core.KVStore, openID string) string {
	if store == nil || strings.TrimSpace(openID) == "" {
		return ""
	}
	raw, err := store.Get(QydkczIdentityKey)
	if err != nil || len(raw) == 0 {
		return ""
	}
	var ident qydkczIdentity
	if err := json.Unmarshal(raw, &ident); err != nil {
		return ""
	}
	if ident.Version != qydkczIdentityVersion {
		return ""
	}
	// SourceHash 非空时必须与当前 openID 匹配，避免换 openId 后串用旧密文。
	if h := strings.TrimSpace(ident.SourceHash); h != "" && h != qydkczOpenIDHash(openID) {
		return ""
	}
	return strings.TrimSpace(ident.WechatUserID)
}

func saveQydkczIdentity(store core.KVStore, updatedAt time.Time, wechatUserID, openID string) error {
	ident := qydkczIdentity{
		Version:      qydkczIdentityVersion,
		WechatUserID: strings.TrimSpace(wechatUserID),
		SourceHash:   qydkczOpenIDHash(openID),
		UpdatedAt:    updatedAt,
	}
	raw, err := json.Marshal(ident)
	if err != nil {
		return model.WrapError(model.CodeMalformedResponse, "电费微信身份缓存编码失败", err)
	}
	if err := store.Put(QydkczIdentityKey, raw); err != nil {
		return model.WrapError(model.CodeNetworkDown, "电费微信身份缓存写入失败", err)
	}
	return nil
}
