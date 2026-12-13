package tenskills

import (
	"encoding/json"
	"errors"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// Session 是十项全能独立会话包（含 .AspNetCore.Session 等 Cookie，等同凭据，P6）。
type Session struct {
	Version   int               `json:"version"`
	UpdatedAt time.Time         `json:"updatedAt"`
	Cookies   map[string]string `json:"cookies"`
}

// LoadSession 从 KVStore 读取十项全能会话 Cookie。
func LoadSession(store core.KVStore) (map[string]string, error) {
	if store == nil {
		return nil, model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	raw, err := store.Get(SessionStoreKey)
	if err != nil || len(raw) == 0 {
		if err == nil || errors.Is(err, core.ErrKeyNotFound) {
			return nil, core.ErrKeyNotFound
		}
		return nil, err
	}
	var sess Session
	if err := json.Unmarshal(raw, &sess); err != nil {
		return nil, model.WrapError(model.CodeSnapshotMissing, "十项全能会话解析失败", err)
	}
	if sess.Version != SessionVersion || len(sess.Cookies) == 0 {
		return nil, model.NewError(model.CodeSnapshotMissing, "十项全能会话已失效或版本不匹配")
	}
	out := make(map[string]string, len(sess.Cookies))
	for k, v := range sess.Cookies {
		if v != "" {
			out[k] = v
		}
	}
	if len(out) == 0 {
		return nil, core.ErrKeyNotFound
	}
	return out, nil
}

// SaveSession 保存十项全能会话 Cookie 到 KVStore。
func SaveSession(store core.KVStore, updatedAt time.Time, cookies map[string]string) error {
	if store == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	cp := make(map[string]string, len(cookies))
	for k, v := range cookies {
		if v != "" {
			cp[k] = v
		}
	}
	sess := Session{
		Version:   SessionVersion,
		UpdatedAt: updatedAt,
		Cookies:   cp,
	}
	raw, err := json.Marshal(sess)
	if err != nil {
		return model.WrapError(model.CodeMalformedResponse, "十项全能会话编码失败", err)
	}
	if err := store.Put(SessionStoreKey, raw); err != nil {
		return model.WrapError(model.CodeNetworkDown, "十项全能会话写入失败", err)
	}
	return nil
}

// ClearSession 清理十项全能独立会话。
func ClearSession(store core.KVStore) error {
	if store == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	if err := store.Delete(SessionStoreKey); err != nil && !errors.Is(err, core.ErrKeyNotFound) {
		return model.WrapError(model.CodeNetworkDown, "清理十项全能会话失败", err)
	}
	return nil
}
