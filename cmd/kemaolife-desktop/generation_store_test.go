//go:build windows || darwin || linux

package main

import (
	"errors"
	"sync"
	"testing"

	"github.com/EchoPing07/kemaolife/internal/core/classroom"
	"github.com/EchoPing07/kemaolife/internal/core/grades"
	"github.com/EchoPing07/kemaolife/internal/core/jwauth"
	"github.com/EchoPing07/kemaolife/internal/core/library"
	"github.com/EchoPing07/kemaolife/internal/core/porttest"
	"github.com/EchoPing07/kemaolife/internal/core/tenskills"
	"github.com/EchoPing07/kemaolife/internal/core/timetable"
)

// 换账号后旧同步即使已拿到响应，也不能把旧课表写回本地快照。
func TestGenerationSnapshotStoreBlocksStaleWrite(t *testing.T) {
	inner := porttest.NewMemStore()
	gens := &snapshotGeneration{}
	stale := generationSnapshotStore{inner: inner, gens: gens, gen: gens.next()}
	current := generationSnapshotStore{inner: inner, gens: gens, gen: gens.next()}

	if err := current.Put(timetable.SnapshotStoreKey, []byte("new")); err != nil {
		t.Fatalf("当前代次写入失败: %v", err)
	}
	if err := stale.Put(timetable.SnapshotStoreKey, []byte("old")); err == nil {
		t.Fatal("旧代次写入必须被拒绝")
	} else if !errors.Is(err, errGenerationSuperseded) {
		t.Errorf("拒绝原因应为代次哨兵错误, got %v", err)
	}

	got, err := inner.Get(timetable.SnapshotStoreKey)
	if err != nil {
		t.Fatalf("读取快照: %v", err)
	}
	if string(got) != "new" {
		t.Errorf("快照被旧代次覆盖: %q", got)
	}
}

// 代次守卫只拦课表快照，配置等其他键照常可写。
func TestGenerationSnapshotStoreOnlyGuardsSnapshot(t *testing.T) {
	inner := porttest.NewMemStore()
	gens := &snapshotGeneration{}
	stale := generationSnapshotStore{inner: inner, gens: gens, gen: gens.next()}
	gens.next()

	if err := stale.Put("desktop/config", []byte("{}")); err != nil {
		t.Fatalf("非快照键不应被代次拦截: %v", err)
	}
}

// 旧代次的删除同样失效，避免换账号清快照时误删新账号刚写入的数据。
func TestGenerationSnapshotStoreBlocksStaleDelete(t *testing.T) {
	inner := porttest.NewMemStore()
	gens := &snapshotGeneration{}
	stale := generationSnapshotStore{inner: inner, gens: gens, gen: gens.next()}
	current := generationSnapshotStore{inner: inner, gens: gens, gen: gens.next()}

	if err := current.Put(timetable.SnapshotStoreKey, []byte("new")); err != nil {
		t.Fatalf("当前代次写入失败: %v", err)
	}
	if err := stale.Delete(timetable.SnapshotStoreKey); err == nil {
		t.Fatal("旧代次删除必须被拒绝")
	}
	if _, err := inner.Get(timetable.SnapshotStoreKey); err != nil {
		t.Fatalf("新账号快照不应被旧代次删除: %v", err)
	}
}

// 读路径必须始终放行：切周只读缓存不能被代次守卫挡住。
func TestGenerationSnapshotStoreAllowsRead(t *testing.T) {
	inner := porttest.NewMemStore()
	if err := inner.Put(timetable.SnapshotStoreKey, []byte("cached")); err != nil {
		t.Fatal(err)
	}
	gens := &snapshotGeneration{}
	stale := generationSnapshotStore{inner: inner, gens: gens, gen: gens.next()}
	gens.next()

	got, err := stale.Get(timetable.SnapshotStoreKey)
	if err != nil {
		t.Fatalf("读缓存必须放行: %v", err)
	}
	if string(got) != "cached" {
		t.Errorf("读到 %q", got)
	}
}

// 换账号与写盘并发时，守卫只允许两种结果：写成功或哨兵拒绝，
// 不得出现其他错误（配合 -race 可检出检查与写盘之间的竞争）。
func TestGenerationSnapshotStoreConcurrentSwitch(t *testing.T) {
	inner := porttest.NewMemStore()
	gens := &snapshotGeneration{}
	var wg sync.WaitGroup
	for i := 0; i < 50; i++ {
		gen := gens.next()
		st := generationSnapshotStore{inner: inner, gens: gens, gen: gen}
		wg.Add(2)
		go func() {
			defer wg.Done()
			gens.next()
		}()
		go func() {
			defer wg.Done()
			err := st.Put(timetable.SnapshotStoreKey, []byte("v"))
			if err != nil && !errors.Is(err, errGenerationSuperseded) {
				t.Errorf("意外错误: %v", err)
			}
		}()
	}
	wg.Wait()
}

// 成绩快照与共享教务会话同样受代次守卫，防止换账号后旧请求覆盖新快照或串用旧会话。
func TestGenerationSnapshotStoreGuardsGradesAndSharedSession(t *testing.T) {
	inner := porttest.NewMemStore()
	gens := &snapshotGeneration{}
	stale := generationSnapshotStore{inner: inner, gens: gens, gen: gens.next()}
	current := generationSnapshotStore{inner: inner, gens: gens, gen: gens.next()}

	for _, key := range []string{
		grades.SnapshotStoreKey,
		jwauth.SessionStoreKey,
		classroom.MetaStoreKey,
		tenskills.SnapshotStoreKey,
		tenskills.SessionStoreKey,
	} {
		if err := current.Put(key, []byte("new")); err != nil {
			t.Fatalf("当前代次写入 %s 失败: %v", key, err)
		}
		if err := stale.Put(key, []byte("old")); !errors.Is(err, errGenerationSuperseded) {
			t.Fatalf("旧代次写入 %s 应被拦截, got %v", key, err)
		}
		if err := stale.Delete(key); !errors.Is(err, errGenerationSuperseded) {
			t.Fatalf("旧代次删除 %s 应被拦截, got %v", key, err)
		}
		got, err := inner.Get(key)
		if err != nil || string(got) != "new" {
			t.Fatalf("%s 内容被旧代次破坏: got=%q err=%v", key, got, err)
		}
	}
}

// 图书馆快照与会话使用独立代次守卫，与教务键完全隔离。
func TestLibraryGenerationStoreGuardsLibraryKeysAndIsolatesEdu(t *testing.T) {
	inner := porttest.NewMemStore()
	gens := &snapshotGeneration{}
	stale := libraryGenerationStore{inner: inner, gens: gens, gen: gens.next()}
	current := libraryGenerationStore{inner: inner, gens: gens, gen: gens.next()}

	for _, key := range []string{library.SnapshotStoreKey, library.SessionStoreKey} {
		if err := current.Put(key, []byte("new-lib")); err != nil {
			t.Fatalf("当前代次写入 %s 失败: %v", key, err)
		}
		if err := stale.Put(key, []byte("old-lib")); !errors.Is(err, errGenerationSuperseded) {
			t.Fatalf("旧代次写入 %s 应被拦截, got %v", key, err)
		}
		if err := stale.Delete(key); !errors.Is(err, errGenerationSuperseded) {
			t.Fatalf("旧代次删除 %s 应被拦截, got %v", key, err)
		}
		got, err := stale.Get(key)
		if err != nil || string(got) != "new-lib" {
			t.Fatalf("读路径应放行且内容未被旧代次破坏: got=%q err=%v", got, err)
		}
	}
	// 非图书馆键不受图书馆代次拦截。
	if err := stale.Put(timetable.SnapshotStoreKey, []byte("edu-ok")); err != nil {
		t.Fatalf("教务键不应被图书馆代次拦截: %v", err)
	}
}
