package classroom

import (
	"encoding/json"
	"errors"
	"fmt"
	"time"

	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/model"
)

// MetaVersion 是空教室元数据缓存格式版本；不匹配直接丢弃重拉，不做兼容迁移（AGENTS §4.3）。
const MetaVersion = 1

// MetaStoreKey 是空教室元数据在 KVStore 中的存储键（不含 Cookie 与占座结果）。
const MetaStoreKey = "classroom/meta"

// ErrMetaAbsent 是「本地尚无空教室元数据缓存」的哨兵。
var ErrMetaAbsent = errors.New("classroom meta absent")

// MetaCache 是空教室查询元数据的本地缓存结构；不含 Cookie 与占座结果（P6）。
type MetaCache struct {
	Version           int                                `json:"version"`
	Term              string                             `json:"term"`
	PeriodModeID      string                             `json:"periodModeId"`
	Campuses          []model.ClassroomOption            `json:"campuses"`
	BuildingsByCampus map[string][]model.ClassroomOption `json:"buildingsByCampus,omitempty"`
	UpdatedAt         time.Time                          `json:"updatedAt"`
}

// ToDTO 把内部缓存结构转换为对外契约 DTO（ClassroomMeta）。
func (m *MetaCache) ToDTO() model.ClassroomMeta {
	if m == nil {
		return model.ClassroomMeta{
			Campuses: []model.ClassroomOption{},
			Slots:    DefaultSlots(),
		}
	}
	campuses := make([]model.ClassroomOption, len(m.Campuses))
	copy(campuses, m.Campuses)
	return model.ClassroomMeta{
		Term:         m.Term,
		PeriodModeID: m.PeriodModeID,
		Campuses:     campuses,
		Slots:        DefaultSlots(),
		UpdatedAt:    formatRFC3339(m.UpdatedAt),
	}
}

// LoadMeta 从 KVStore 读取空教室元数据缓存并校验版本与完整性。
func LoadMeta(store core.KVStore) (*MetaCache, error) {
	if store == nil {
		return nil, model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	raw, err := store.Get(MetaStoreKey)
	if err != nil || len(raw) == 0 {
		if err == nil || errors.Is(err, core.ErrKeyNotFound) {
			return nil, model.WrapError(model.CodeSnapshotMissing,
				"本地无空教室元数据缓存，请先联网刷新", ErrMetaAbsent)
		}
		return nil, model.WrapError(model.CodeSnapshotMissing,
			"空教室元数据缓存读取失败，请重新刷新", err)
	}

	var meta MetaCache
	if err := json.Unmarshal(raw, &meta); err != nil {
		return nil, model.WrapError(model.CodeSnapshotMissing,
			"空教室元数据缓存无法解析，请重新刷新", err)
	}
	if meta.Version != MetaVersion {
		return nil, model.NewError(model.CodeSnapshotMissing,
			fmt.Sprintf("空教室元数据版本为 %d，当前需要 %d，已丢弃请重新刷新", meta.Version, MetaVersion))
	}
	if meta.Term == "" || len(meta.Campuses) == 0 {
		return nil, model.NewError(model.CodeSnapshotMissing,
			"空教室元数据缓存不完整，请重新刷新")
	}
	if meta.PeriodModeID == "" {
		meta.PeriodModeID = DefaultPeriodModeID
	}
	if meta.BuildingsByCampus == nil {
		meta.BuildingsByCampus = map[string][]model.ClassroomOption{}
	}
	return &meta, nil
}

// SaveMeta 把空教室元数据缓存写入 KVStore（不含 Cookie 与占座结果）。
func SaveMeta(store core.KVStore, meta *MetaCache) error {
	if store == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	if meta == nil {
		return model.NewError(model.CodeInvalidArgument, "空教室元数据为空")
	}

	cp := *meta
	if cp.Version == 0 {
		cp.Version = MetaVersion
	}
	raw, err := json.Marshal(&cp)
	if err != nil {
		return model.WrapError(model.CodeMalformedResponse, "空教室元数据编码失败", err)
	}
	if err := store.Put(MetaStoreKey, raw); err != nil {
		return model.WrapError(model.CodeNetworkDown, "空教室元数据写入失败", err)
	}
	return nil
}

// ClearMeta 删除本地空教室元数据缓存。
func ClearMeta(store core.KVStore) error {
	if store == nil {
		return model.NewError(model.CodeInvalidArgument, "缺少存储端口")
	}
	if err := store.Delete(MetaStoreKey); err != nil && !errors.Is(err, core.ErrKeyNotFound) {
		return model.WrapError(model.CodeNetworkDown, "清理空教室元数据失败", err)
	}
	return nil
}

func formatRFC3339(t time.Time) string {
	if t.IsZero() {
		return ""
	}
	return t.In(time.Local).Format(time.RFC3339)
}
