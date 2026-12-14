package library

import (
	"encoding/json"
	"errors"
	"fmt"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// ErrSnapshotAbsent 是「从来没同步过图书馆数据」的哨兵，供 app 层在 CacheOnly 下映射为 3001。
var ErrSnapshotAbsent = errors.New("library snapshot absent")

// Snapshot 是图书馆本地快照；不含 Cookie、凭据或读者个人资料（P1 / P2 / P6）。
type Snapshot struct {
	Version  int                              `json:"version"`
	SyncedAt time.Time                        `json:"syncedAt"`
	Loans    []model.LibraryLoan              `json:"loans"`
	History  []model.LibraryBorrowHistoryItem `json:"history"`
	Shelves  []model.LibraryShelf             `json:"shelves"`
}

// LoadSnapshot 从 KVStore 读取图书馆快照并校验版本与完整性。
func LoadSnapshot(store core.KVStore) (*Snapshot, error) {
	if store == nil {
		return nil, model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	raw, err := store.Get(SnapshotStoreKey)
	if err != nil || len(raw) == 0 {
		if err == nil || errors.Is(err, core.ErrKeyNotFound) {
			return nil, model.WrapError(model.CodeSnapshotMissing,
				"本地无图书馆快照，请先刷新一次", ErrSnapshotAbsent)
		}
		return nil, model.WrapError(model.CodeSnapshotMissing,
			"图书馆快照读取失败，请重新同步", err)
	}

	var snap Snapshot
	if err := json.Unmarshal(raw, &snap); err != nil {
		return nil, model.WrapError(model.CodeSnapshotMissing,
			"图书馆快照无法解析，请重新同步", err)
	}
	if snap.Version != SnapshotVersion {
		return nil, model.NewError(model.CodeSnapshotMissing,
			fmt.Sprintf("图书馆快照版本为 %d，当前需要 %d，请重新同步", snap.Version, SnapshotVersion))
	}
	if snap.SyncedAt.IsZero() || snap.Loans == nil || snap.History == nil || snap.Shelves == nil {
		return nil, model.NewError(model.CodeSnapshotMissing, "图书馆快照内容不完整，请重新同步")
	}
	return &snap, nil
}

// SaveSnapshot 把图书馆快照写入 KVStore（确保各切片非 nil，避免空集合被判不完整）。
func SaveSnapshot(store core.KVStore, snap *Snapshot) error {
	if store == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	if snap == nil {
		return model.NewError(model.CodeInvalidArgument, "图书馆快照为空")
	}
	normalized := *snap
	if normalized.Version == 0 {
		normalized.Version = SnapshotVersion
	}
	if normalized.Loans == nil {
		normalized.Loans = []model.LibraryLoan{}
	}
	if normalized.History == nil {
		normalized.History = []model.LibraryBorrowHistoryItem{}
	}
	if normalized.Shelves == nil {
		normalized.Shelves = []model.LibraryShelf{}
	} else {
		shelves := make([]model.LibraryShelf, len(normalized.Shelves))
		for i, s := range normalized.Shelves {
			if s.Items == nil {
				s.Items = []model.LibraryShelfItem{}
			}
			shelves[i] = s
		}
		normalized.Shelves = shelves
	}
	raw, err := json.Marshal(&normalized)
	if err != nil {
		return model.WrapError(model.CodeMalformedResponse, "图书馆快照编码失败", err)
	}
	if err := store.Put(SnapshotStoreKey, raw); err != nil {
		return model.WrapError(model.CodeNetworkDown, "图书馆快照写入失败", err)
	}
	return nil
}

// ClearSnapshot 删除本地图书馆快照。
func ClearSnapshot(store core.KVStore) error {
	if store == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	if err := store.Delete(SnapshotStoreKey); err != nil && !errors.Is(err, core.ErrKeyNotFound) {
		return model.WrapError(model.CodeNetworkDown, "清理图书馆快照失败", err)
	}
	return nil
}
