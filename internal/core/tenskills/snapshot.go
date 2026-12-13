package tenskills

import (
	"encoding/json"
	"errors"
	"fmt"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// ErrSnapshotAbsent 是「从来没同步过十项全能」的哨兵，供 app 层在 CacheOnly 下映射为 3001。
var ErrSnapshotAbsent = errors.New("tenskills snapshot absent")

// Snapshot 是十项全能本地快照；不含 Cookie、学号、姓名、班级、专业或内部 ID（P1 / P2 / P6）。
type Snapshot struct {
	Version       int                    `json:"version"`
	SyncedAt      time.Time              `json:"syncedAt"`
	Summary       model.TenSkillsSummary `json:"summary"`
	Warning       model.TenSkillsWarning `json:"warning"`
	RegularCount  int                    `json:"regularCount"`
	RequiredCount int                    `json:"requiredCount"`
	Items         []model.TenSkillsItem  `json:"items"`
}

// LoadSnapshot 从 KVStore 读取十项全能快照并校验版本与完整性。
func LoadSnapshot(store core.KVStore) (*Snapshot, error) {
	if store == nil {
		return nil, model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	raw, err := store.Get(SnapshotStoreKey)
	if err != nil || len(raw) == 0 {
		if err == nil || errors.Is(err, core.ErrKeyNotFound) {
			return nil, model.WrapError(model.CodeSnapshotMissing,
				"本地无十项全能快照，请先执行 kemaolife tenskills sync", ErrSnapshotAbsent)
		}
		return nil, model.WrapError(model.CodeSnapshotMissing,
			"十项全能快照读取失败，请重新同步", err)
	}

	var snap Snapshot
	if err := json.Unmarshal(raw, &snap); err != nil {
		return nil, model.WrapError(model.CodeSnapshotMissing,
			"十项全能快照无法解析，请重新同步", err)
	}
	if snap.Version != SnapshotVersion {
		return nil, model.NewError(model.CodeSnapshotMissing,
			fmt.Sprintf("十项全能快照版本为 %d，当前需要 %d，请重新同步", snap.Version, SnapshotVersion))
	}
	if snap.SyncedAt.IsZero() || snap.Items == nil || snap.Summary.Modules == nil {
		return nil, model.NewError(model.CodeSnapshotMissing, "十项全能快照内容不完整，请重新同步")
	}
	return &snap, nil
}

// SaveSnapshot 把十项全能快照写入 KVStore。
func SaveSnapshot(store core.KVStore, snap *Snapshot) error {
	if store == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	if snap == nil {
		return model.NewError(model.CodeInvalidArgument, "十项全能快照为空")
	}
	raw, err := json.Marshal(snap)
	if err != nil {
		return model.WrapError(model.CodeMalformedResponse, "十项全能快照编码失败", err)
	}
	if err := store.Put(SnapshotStoreKey, raw); err != nil {
		return model.WrapError(model.CodeNetworkDown, "十项全能快照写入失败", err)
	}
	return nil
}

// ClearSnapshot 删除本地十项全能快照。
func ClearSnapshot(store core.KVStore) error {
	if store == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	if err := store.Delete(SnapshotStoreKey); err != nil && !errors.Is(err, core.ErrKeyNotFound) {
		return model.WrapError(model.CodeNetworkDown, "清理十项全能快照失败", err)
	}
	return nil
}
