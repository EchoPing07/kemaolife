package grades

import (
	"encoding/json"
	"errors"
	"fmt"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// SnapshotVersion 是成绩快照格式版本；不匹配即丢弃重拉，不做兼容迁移（AGENTS §4.3）。
const SnapshotVersion = 1

// SnapshotStoreKey 是成绩快照在 KVStore 中的键。
const SnapshotStoreKey = "grades/snapshot"

// ErrSnapshotAbsent 是「从来没同步过成绩」的哨兵，供 app 层在 CacheOnly 下映射为 3001。
var ErrSnapshotAbsent = errors.New("grades snapshot absent")

// Snapshot 是课程成绩本地快照；不含 Cookie 与教务内部 ID（P1 / P6）。
type Snapshot struct {
	Version  int                `json:"version"`
	SyncedAt time.Time          `json:"syncedAt"`
	Summary  model.GradeSummary `json:"summary"`
	Items    []model.GradeItem  `json:"items"`
}

// LoadSnapshot 从 KVStore 读取成绩快照并校验版本与完整性。
func LoadSnapshot(store core.KVStore) (*Snapshot, error) {
	if store == nil {
		return nil, model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	raw, err := store.Get(SnapshotStoreKey)
	if err != nil || len(raw) == 0 {
		if err == nil || errors.Is(err, core.ErrKeyNotFound) {
			return nil, model.WrapError(model.CodeSnapshotMissing,
				"本地无成绩快照，请先执行 kemaolife grades sync", ErrSnapshotAbsent)
		}
		return nil, model.WrapError(model.CodeSnapshotMissing,
			"成绩快照读取失败，请重新同步", err)
	}

	var snap Snapshot
	if err := json.Unmarshal(raw, &snap); err != nil {
		return nil, model.WrapError(model.CodeSnapshotMissing,
			"成绩快照无法解析，请重新同步", err)
	}
	if snap.Version != SnapshotVersion {
		return nil, model.NewError(model.CodeSnapshotMissing,
			fmt.Sprintf("成绩快照版本为 %d，当前需要 %d，请重新同步", snap.Version, SnapshotVersion))
	}
	if snap.SyncedAt.IsZero() || snap.Items == nil {
		return nil, model.NewError(model.CodeSnapshotMissing, "成绩快照内容不完整，请重新同步")
	}
	return &snap, nil
}

// SaveSnapshot 把成绩快照写入 KVStore。
func SaveSnapshot(store core.KVStore, snap *Snapshot) error {
	if store == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	if snap == nil {
		return model.NewError(model.CodeInvalidArgument, "成绩快照为空")
	}
	raw, err := json.Marshal(snap)
	if err != nil {
		return model.WrapError(model.CodeMalformedResponse, "成绩快照编码失败", err)
	}
	if err := store.Put(SnapshotStoreKey, raw); err != nil {
		return model.WrapError(model.CodeNetworkDown, "成绩快照写入失败", err)
	}
	return nil
}

// ClearSnapshot 删除本地成绩快照。
func ClearSnapshot(store core.KVStore) error {
	if store == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	if err := store.Delete(SnapshotStoreKey); err != nil && !errors.Is(err, core.ErrKeyNotFound) {
		return model.WrapError(model.CodeNetworkDown, "清理成绩快照失败", err)
	}
	return nil
}
