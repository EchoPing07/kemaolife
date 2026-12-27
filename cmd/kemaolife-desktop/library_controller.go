//go:build windows || darwin || linux

package main

import (
	"context"
	"strings"
	"sync"
	"time"

	"github.com/EchoPing07/kemaolife/cmd/kemaolife-desktop/ui"
	"github.com/EchoPing07/kemaolife/internal/app"
	"github.com/EchoPing07/kemaolife/internal/core"
	"github.com/EchoPing07/kemaolife/internal/core/library"
	"github.com/EchoPing07/kemaolife/internal/core/model"
	"github.com/EchoPing07/kemaolife/internal/desktop"
	myui "github.com/egoist/mygo/ui"
)

const (
	libraryCoverCacheCapacity = 128
	libraryCoverMaxSide       = 240
	libraryCoverConcurrency   = 4
)

type libraryCoverEntry struct {
	bmp     *myui.Bitmap
	loading bool
	absent  bool
}

// libraryCoverCache 管理异步拉取的图书封面位图，带容量上限与并发限流，永不阻塞 UI 线程。
type libraryCoverCache struct {
	mu      sync.Mutex
	maxSize int
	entries map[string]*libraryCoverEntry
	order   []string
	sem     chan struct{}
}

func newLibraryCoverCache(maxSize int) *libraryCoverCache {
	if maxSize <= 0 {
		maxSize = libraryCoverCacheCapacity
	}
	return &libraryCoverCache{
		maxSize: maxSize,
		entries: make(map[string]*libraryCoverEntry, maxSize),
		sem:     make(chan struct{}, libraryCoverConcurrency),
	}
}

func (c *libraryCoverCache) lookup(isbn string) (*myui.Bitmap, bool) {
	key := strings.TrimSpace(isbn)
	if c == nil || key == "" {
		return nil, false
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	if e, ok := c.entries[key]; ok {
		return e.bmp, e.loading
	}
	return nil, false
}

// startFetch 标记 isbn 开始加载；已缓存或已在途时返回 false。
func (c *libraryCoverCache) startFetch(isbn string) (string, bool) {
	key := strings.TrimSpace(isbn)
	if c == nil || key == "" {
		return "", false
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	if _, exists := c.entries[key]; exists {
		return "", false
	}
	c.evictIfNeededLocked()
	c.entries[key] = &libraryCoverEntry{loading: true}
	c.order = append(c.order, key)
	return key, true
}

func (c *libraryCoverCache) finishFetch(key string, bmp *myui.Bitmap, retryable bool) {
	if c == nil || key == "" {
		return
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	e, ok := c.entries[key]
	if !ok {
		return
	}
	if retryable {
		// 瞬时网络错误不永久缓存无封面，允许下次重新触发。
		delete(c.entries, key)
		c.removeOrderLocked(key)
		return
	}
	e.loading = false
	if bmp != nil {
		e.bmp = bmp
		e.absent = false
	} else {
		e.bmp = nil
		e.absent = true
	}
}

func (c *libraryCoverCache) evictIfNeededLocked() {
	for len(c.entries) >= c.maxSize && len(c.order) > 0 {
		evicted := false
		for i, k := range c.order {
			if e, ok := c.entries[k]; !ok || !e.loading {
				delete(c.entries, k)
				c.order = append(c.order[:i], c.order[i+1:]...)
				evicted = true
				break
			}
		}
		if !evicted {
			return
		}
	}
}

func (c *libraryCoverCache) removeOrderLocked(key string) {
	for i, k := range c.order {
		if k == key {
			c.order = append(c.order[:i], c.order[i+1:]...)
			return
		}
	}
}

func cloneLibraryLoansReport(r model.LibraryLoansReport) model.LibraryLoansReport {
	out := r
	if r.Loans != nil {
		out.Loans = make([]model.LibraryLoan, len(r.Loans))
		for i, l := range r.Loans {
			out.Loans[i] = l
			if l.DaysRemaining != nil {
				v := *l.DaysRemaining
				out.Loans[i].DaysRemaining = &v
			}
		}
	}
	if r.History != nil {
		out.History = append([]model.LibraryBorrowHistoryItem(nil), r.History...)
	}
	return out
}

func cloneLibraryShelvesReport(r model.LibraryShelvesReport) model.LibraryShelvesReport {
	out := r
	if r.Shelves != nil {
		out.Shelves = make([]model.LibraryShelf, len(r.Shelves))
		for i, s := range r.Shelves {
			out.Shelves[i] = s
			if s.Items != nil {
				out.Shelves[i].Items = append([]model.LibraryShelfItem(nil), s.Items...)
			}
		}
	}
	return out
}

func cloneLibrarySearchResult(r model.LibrarySearchResult) model.LibrarySearchResult {
	out := r
	if r.Items != nil {
		out.Items = append([]model.LibraryBookSummary(nil), r.Items...)
	}
	return out
}

func cloneLibraryBookDetail(d model.LibraryBookDetail) model.LibraryBookDetail {
	out := d
	if d.Holdings != nil {
		out.Holdings = append([]model.LibraryHolding(nil), d.Holdings...)
	}
	return out
}

func (a *desktopApp) ensureLibrarySync() *desktop.LibrarySyncTracker {
	a.viewMu.Lock()
	defer a.viewMu.Unlock()
	if a.librarySync == nil {
		clk := a.engine.Deps().Clock
		a.librarySync = desktop.NewLibrarySyncTracker(clk, desktop.DefaultLibrarySyncInterval)
	}
	return a.librarySync
}

func (a *desktopApp) ensureLibraryCovers() *libraryCoverCache {
	a.viewMu.Lock()
	defer a.viewMu.Unlock()
	if a.libraryCovers == nil {
		a.libraryCovers = newLibraryCoverCache(libraryCoverCacheCapacity)
	}
	return a.libraryCovers
}

func (a *desktopApp) libraryDeps(generation uint64) app.Deps {
	d := a.engine.Deps()
	if a.secure != nil {
		d.Store = libraryGenerationStore{inner: a.secure, gens: &a.libraryGenerations, gen: generation}
	}
	return d
}

func (a *desktopApp) lookupLibraryCover(isbn string) (*myui.Bitmap, bool) {
	return a.ensureLibraryCovers().lookup(isbn)
}

func (a *desktopApp) requestLibraryCover(isbn string) {
	cache := a.ensureLibraryCovers()
	key, started := cache.startFetch(isbn)
	if !started {
		return
	}
	deps := a.engine.Deps()
	if deps.HTTP == nil {
		cache.finishFetch(key, nil, true)
		return
	}
	coverBase := a.libraryCoverBase
	coverURL := library.CoverURLWithBase(coverBase, key)
	if coverURL == "" {
		cache.finishFetch(key, nil, false)
		return
	}

	go func() {
		parent := a.rootCtx
		if parent == nil {
			parent = context.Background()
		}
		select {
		case cache.sem <- struct{}{}:
		case <-parent.Done():
			cache.finishFetch(key, nil, true)
			return
		}
		defer func() { <-cache.sem }()

		ctx, cancel := context.WithTimeout(parent, 15*time.Second)
		defer cancel()

		var noRedirect core.NoRedirectDoer
		if nr, ok := deps.HTTP.(core.NoRedirectDoer); ok {
			noRedirect = nr
		}
		data, _, err := library.FetchCover(ctx, noRedirect, deps.HTTP, coverURL)
		if err != nil {
			cache.finishFetch(key, nil, true)
			a.bumpLibraryCoverVersion()
			return
		}
		if len(data) == 0 {
			cache.finishFetch(key, nil, false)
			a.bumpLibraryCoverVersion()
			return
		}
		bmp, decErr := myui.DecodeBitmapScaled(data, libraryCoverMaxSide)
		if decErr != nil || bmp == nil {
			cache.finishFetch(key, nil, false)
			a.bumpLibraryCoverVersion()
			return
		}
		cache.finishFetch(key, bmp, false)
		a.bumpLibraryCoverVersion()
	}()
}

func (a *desktopApp) bumpLibraryCoverVersion() {
	a.viewMu.Lock()
	a.view.LibraryCoverVersion++
	a.viewMu.Unlock()
	a.postMainUpdate()
}

// loadCachedLibrarySnapshot 启动或进入页面时只读加载本地图书馆快照（CacheOnly，0 请求）。
func (a *desktopApp) loadCachedLibrarySnapshot() {
	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	generation := a.libraryGenerations.current()
	a.loadCachedLibrary(ctx, generation, false)
	a.postMainUpdate()
}

func (a *desktopApp) loadCachedLibrary(ctx context.Context, generation uint64, preserveErr bool) {
	deps := a.libraryDeps(generation)
	loans, loansErr := app.GetLibraryLoans(ctx, deps, app.CacheOnly)
	shelves, shelvesErr := app.GetLibraryShelves(ctx, deps, app.CacheOnly)

	a.viewMu.Lock()
	defer a.viewMu.Unlock()
	if generation != a.libraryGenerations.current() {
		return
	}
	if loansErr != nil || shelvesErr != nil {
		err := loansErr
		if err == nil {
			err = shelvesErr
		}
		// 3001 表示本地还没有图书馆快照，交由空态引导呈现，不展示错误条；3003 等损坏错码需提示。
		if model.CodeOf(err) == model.CodeCredentialMissing {
			a.view.HasLibraryLoans = false
			a.view.LibraryLoansReport = model.LibraryLoansReport{}
			a.view.HasLibraryShelves = false
			a.view.LibraryShelvesReport = model.LibraryShelvesReport{}
			a.view.LibrarySyncedAt = ""
			if !preserveErr {
				a.view.LibrarySyncError = ""
			}
			return
		}
		a.view.HasLibraryLoans = false
		a.view.LibraryLoansReport = model.LibraryLoansReport{}
		a.view.HasLibraryShelves = false
		a.view.LibraryShelvesReport = model.LibraryShelvesReport{}
		a.view.LibrarySyncedAt = ""
		a.view.LibrarySyncError = model.MessageOf(err)
		return
	}

	a.view.LibraryLoansReport = cloneLibraryLoansReport(loans)
	a.view.HasLibraryLoans = true
	a.view.LibraryShelvesReport = cloneLibraryShelvesReport(shelves)
	a.view.HasLibraryShelves = true
	a.view.LibrarySyncedAt = formatLibrarySyncedAt(loans.SyncedAt)
	if !preserveErr {
		a.view.LibrarySyncError = ""
	}
}

func formatLibrarySyncedAt(raw string) string {
	if t, err := time.Parse(time.RFC3339, strings.TrimSpace(raw)); err == nil {
		return t.Local().Format("2006-01-02 15:04")
	}
	return strings.TrimSpace(raw)
}

// enterLibraryPage 进入「图书馆」页面时加载馆藏地枚举与公开热门检索词（不要求登录）。
func (a *desktopApp) enterLibraryPage() {
	a.viewMu.Lock()
	if len(a.view.LibraryBranches) == 0 {
		a.view.LibraryBranches = app.ListLibraryBranches()
	}
	shouldFetchHot := !a.libraryHotwordsLoaded && !a.libraryHotwordsInFlight
	if shouldFetchHot {
		a.libraryHotwordsInFlight = true
		a.view.LibraryHotLoading = true
	}
	a.viewMu.Unlock()
	a.postMainUpdate()

	if shouldFetchHot {
		go func() {
			ctx, cancel := a.commandContext()
			defer cancel()
			words, err := app.GetLibraryHotKeywords(ctx, a.engine.Deps())
			a.viewMu.Lock()
			a.libraryHotwordsInFlight = false
			a.view.LibraryHotLoading = false
			if err == nil {
				a.libraryHotwordsLoaded = true
				a.view.LibraryHotKeywords = append([]model.LibraryHotKeyword(nil), words...)
			}
			a.viewMu.Unlock()
			a.postMainUpdate()
		}()
	}
}

// searchLibraryBooks 执行公开实时找书（无需登录、不缓存结果），并异步触发结果封面加载。
func (a *desktopApp) searchLibraryBooks(req ui.LibrarySearchRequest) {
	ctx, cancel := a.commandContext()

	a.viewMu.Lock()
	prevCancel := a.librarySearchCancel
	a.librarySearchSeq++
	seq := a.librarySearchSeq
	a.librarySearchCancel = cancel
	a.view.LibrarySearchLoading = true
	a.view.LibrarySearchError = ""
	a.viewMu.Unlock()
	if prevCancel != nil {
		prevCancel()
	}
	a.postMainUpdate()

	go func() {
		defer cancel()
		res, err := app.SearchLibraryBooks(ctx, a.engine.Deps(), app.LibrarySearchQuery{
			Keyword:       req.Keyword,
			Field:         req.Field,
			AvailableOnly: req.AvailableOnly,
			BranchID:      req.BranchID,
			Page:          req.Page,
		})

		var isbns []string
		a.viewMu.Lock()
		if seq == a.librarySearchSeq {
			a.librarySearchCancel = nil
			a.view.LibrarySearchLoading = false
			if err != nil {
				a.view.LibrarySearchError = model.MessageOf(err)
			} else {
				a.view.LibrarySearchResult = cloneLibrarySearchResult(res)
				a.view.HasLibrarySearch = true
				a.view.LibrarySearchError = ""
				for _, item := range res.Items {
					if strings.TrimSpace(item.ISBN) != "" {
						isbns = append(isbns, item.ISBN)
					}
				}
			}
		}
		a.viewMu.Unlock()
		a.postMainUpdate()

		for _, isbn := range isbns {
			a.requestLibraryCover(isbn)
		}
	}()
}

// openLibraryBookDetail 异步加载公开书目详情与全部分馆馆藏复本，并拉取封面。
func (a *desktopApp) openLibraryBookDetail(refcode, knownISBN string) {
	code := strings.TrimSpace(refcode)
	if code == "" {
		return
	}
	ctx, cancel := a.commandContext()

	a.viewMu.Lock()
	prevCancel := a.libraryDetailCancel
	a.libraryDetailSeq++
	seq := a.libraryDetailSeq
	a.libraryDetailCancel = cancel
	a.view.LibraryDetailRefcode = code
	a.view.LibraryDetail = model.LibraryBookDetail{}
	a.view.HasLibraryDetail = false
	a.view.LibraryDetailLoading = true
	a.view.LibraryDetailError = ""
	a.view.LibraryActionMessage = ""
	a.view.LibraryActionError = ""
	needShelves := !a.view.HasLibraryShelves
	a.viewMu.Unlock()
	if prevCancel != nil {
		prevCancel()
	}
	a.postMainUpdate()

	if strings.TrimSpace(knownISBN) != "" {
		a.requestLibraryCover(knownISBN)
	}
	if needShelves {
		go a.loadCachedLibrarySnapshot()
	}

	go func() {
		defer cancel()
		detail, err := app.GetLibraryBookDetail(ctx, a.engine.Deps(), code)
		var isbn string
		a.viewMu.Lock()
		if seq == a.libraryDetailSeq {
			a.libraryDetailCancel = nil
			a.view.LibraryDetailLoading = false
			if err != nil {
				a.view.LibraryDetailError = model.MessageOf(err)
			} else {
				a.view.LibraryDetail = cloneLibraryBookDetail(detail)
				a.view.HasLibraryDetail = true
				a.view.LibraryDetailError = ""
				isbn = strings.TrimSpace(detail.ISBN)
			}
		}
		a.viewMu.Unlock()
		a.postMainUpdate()

		if isbn != "" {
			a.requestLibraryCover(isbn)
		}
	}()
}

// enterLibraryAccountTab 进入「借阅」或「书架」页签：立即以 CacheOnly 渲染本地缓存（0 请求），
// 若已配置图书馆凭据且超过 5 分钟独立节流间隔，在后台异步触发一次 SyncLibrary。
func (a *desktopApp) enterLibraryAccountTab() {
	generation := a.libraryGenerations.current()
	go func() {
		ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
		a.loadCachedLibrary(ctx, generation, false)
		cancel()
		a.postMainUpdate()

		cfg := a.currentSettings().LibraryConfig()
		hasCreds := strings.TrimSpace(cfg.LibraryUser) != "" && cfg.LibraryPassword != ""
		syncGen, shouldSync := a.ensureLibrarySync().TryBeginAuto(hasCreds)
		if !shouldSync {
			return
		}
		a.runLibrarySync(generation, syncGen)
	}()
}

// refreshLibrary 手动点击「刷新」：绕过 5 分钟节流，仅在已有同步在途时防并发。
func (a *desktopApp) refreshLibrary() {
	syncGen, ok := a.ensureLibrarySync().TryBeginManual()
	if !ok {
		return
	}
	generation := a.libraryGenerations.current()
	go a.runLibrarySync(generation, syncGen)
}

func (a *desktopApp) runLibrarySync(generation, syncGen uint64) {
	tracker := a.ensureLibrarySync()
	ctx, cancel := a.commandContext()
	a.viewMu.Lock()
	if generation != a.libraryGenerations.current() {
		a.viewMu.Unlock()
		cancel()
		tracker.Finish(syncGen)
		return
	}
	a.librarySyncCancel = cancel
	a.view.LibrarySyncLoading = true
	a.view.LibrarySyncError = ""
	a.viewMu.Unlock()
	a.postMainUpdate()

	defer cancel()
	defer tracker.Finish(syncGen)
	defer func() {
		a.viewMu.Lock()
		if generation == a.libraryGenerations.current() {
			a.librarySyncCancel = nil
			a.view.LibrarySyncLoading = false
		}
		a.viewMu.Unlock()
		a.postMainUpdate()
	}()

	cfg := a.currentSettings().LibraryConfig()
	if _, err := app.SyncLibrary(ctx, a.libraryDeps(generation), cfg); err != nil {
		a.viewMu.Lock()
		if generation == a.libraryGenerations.current() {
			a.view.LibrarySyncError = model.MessageOf(err)
		}
		a.viewMu.Unlock()
		return
	}

	a.loadCachedLibrary(ctx, generation, false)
}

func (a *desktopApp) runLibraryWriteAction(fn func(ctx context.Context, deps app.Deps, cfg model.Config) (model.LibraryActionResult, error)) {
	generation := a.libraryGenerations.current()
	ctx, cancel := a.commandContext()

	a.viewMu.Lock()
	if a.libraryActionInFlight {
		a.viewMu.Unlock()
		cancel()
		return
	}
	a.libraryActionInFlight = true
	a.libraryActionCancel = cancel
	a.view.LibraryActionLoading = true
	a.view.LibraryActionMessage = ""
	a.view.LibraryActionError = ""
	a.viewMu.Unlock()
	a.postMainUpdate()

	go func() {
		defer cancel()
		cfg := a.currentSettings().LibraryConfig()
		res, err := fn(ctx, a.libraryDeps(generation), cfg)

		if err == nil {
			// app 写用例已在服务端成功后自动回刷快照，这里直接 CacheOnly 重读即可。
			a.loadCachedLibrary(ctx, generation, true)
		}

		a.viewMu.Lock()
		if generation == a.libraryGenerations.current() {
			a.libraryActionInFlight = false
			a.libraryActionCancel = nil
			a.view.LibraryActionLoading = false
			if err != nil {
				a.view.LibraryActionError = model.MessageOf(err)
				a.view.LibraryActionMessage = ""
			} else {
				a.view.LibraryActionMessage = res.Message
				a.view.LibraryActionError = ""
			}
		}
		a.viewMu.Unlock()
		a.postMainUpdate()
	}()
}

func (a *desktopApp) renewLibraryLoan(renewRefcode string) {
	a.runLibraryWriteAction(func(ctx context.Context, deps app.Deps, cfg model.Config) (model.LibraryActionResult, error) {
		return app.RenewLibraryLoan(ctx, deps, cfg, renewRefcode)
	})
}

func (a *desktopApp) createLibraryShelf(name, remark string) {
	a.runLibraryWriteAction(func(ctx context.Context, deps app.Deps, cfg model.Config) (model.LibraryActionResult, error) {
		return app.CreateLibraryShelf(ctx, deps, cfg, name, remark)
	})
}

func (a *desktopApp) updateLibraryShelf(shelfID, name, remark string) {
	a.runLibraryWriteAction(func(ctx context.Context, deps app.Deps, cfg model.Config) (model.LibraryActionResult, error) {
		return app.UpdateLibraryShelf(ctx, deps, cfg, shelfID, name, remark)
	})
}

func (a *desktopApp) deleteLibraryShelf(shelfID string) {
	a.runLibraryWriteAction(func(ctx context.Context, deps app.Deps, cfg model.Config) (model.LibraryActionResult, error) {
		return app.DeleteLibraryShelf(ctx, deps, cfg, shelfID)
	})
}

func (a *desktopApp) addBookToLibraryShelf(shelfID, bookRefcode string) {
	a.runLibraryWriteAction(func(ctx context.Context, deps app.Deps, cfg model.Config) (model.LibraryActionResult, error) {
		return app.AddBookToLibraryShelf(ctx, deps, cfg, shelfID, bookRefcode)
	})
}

func (a *desktopApp) removeBookFromLibraryShelf(shelfID, itemID string) {
	a.runLibraryWriteAction(func(ctx context.Context, deps app.Deps, cfg model.Config) (model.LibraryActionResult, error) {
		return app.RemoveBookFromLibraryShelf(ctx, deps, cfg, shelfID, itemID)
	})
}

func (a *desktopApp) clearLibraryActionFeedback() {
	a.viewMu.Lock()
	a.view.LibraryActionMessage = ""
	a.view.LibraryActionError = ""
	a.viewMu.Unlock()
	a.postMainUpdate()
}

// probeLibrary 测试设置页填写的图书馆账号密码连通性（不回显密码，不污染未保存账号的会话）。
func (a *desktopApp) probeLibrary(draftUser, draftPassword string) {
	saved := a.currentSettings()
	user := strings.TrimSpace(draftUser)
	pass := draftPassword
	if pass == "" && user != "" && user == strings.TrimSpace(saved.LibraryUser) {
		pass = saved.LibraryPassword
	}
	sameAsSaved := user != "" && user == strings.TrimSpace(saved.LibraryUser) && pass == saved.LibraryPassword

	generation := a.libraryGenerations.current()
	ctx, cancel := a.commandContext()

	a.viewMu.Lock()
	prevCancel := a.libraryProbeCancel
	a.libraryProbeSeq++
	seq := a.libraryProbeSeq
	a.libraryProbeCancel = cancel
	a.view.LibraryProbeLoading = true
	a.view.LibraryProbeOK = false
	a.view.LibraryProbeHint = "正在测试图书馆连接…"
	a.viewMu.Unlock()
	if prevCancel != nil {
		prevCancel()
	}
	a.postMainUpdate()

	go func() {
		defer cancel()
		deps := a.engine.Deps()
		if sameAsSaved {
			deps = a.libraryDeps(generation)
		} else {
			// 测试未保存的新凭据时不写盘覆盖当前账号会话。
			deps.Store = nil
		}
		err := app.ProbeLibrary(ctx, deps, model.Config{
			LibraryUser:     user,
			LibraryPassword: pass,
		})

		a.viewMu.Lock()
		if seq == a.libraryProbeSeq && generation == a.libraryGenerations.current() {
			a.libraryProbeCancel = nil
			a.view.LibraryProbeLoading = false
			if err != nil {
				a.view.LibraryProbeOK = false
				a.view.LibraryProbeHint = model.MessageOf(err)
			} else {
				a.view.LibraryProbeOK = true
				a.view.LibraryProbeHint = "连接成功，图书馆账号密码有效"
			}
		}
		a.viewMu.Unlock()
		a.postMainUpdate()
	}()
}

// handleLibraryAccountChange 独立处理图书馆账号与密码变更，绝不牵连教务数据。
func (a *desktopApp) handleLibraryAccountChange(previous, next desktop.Settings) {
	userChanged := strings.TrimSpace(previous.LibraryUser) != strings.TrimSpace(next.LibraryUser)
	passChanged := previous.LibraryPassword != next.LibraryPassword
	if !userChanged && !passChanged {
		return
	}

	a.libraryGenerations.next()
	a.viewMu.Lock()
	syncCancel := a.librarySyncCancel
	a.librarySyncCancel = nil
	actCancel := a.libraryActionCancel
	a.libraryActionCancel = nil
	a.libraryActionInFlight = false
	probeCancel := a.libraryProbeCancel
	a.libraryProbeCancel = nil
	a.libraryProbeSeq++

	a.view.LibrarySyncLoading = false
	a.view.LibraryActionLoading = false
	a.view.LibraryProbeLoading = false
	a.view.LibraryProbeOK = false
	a.view.LibraryProbeHint = ""

	if userChanged {
		a.libraryAccountEpoch++
		a.view.LibraryAccountEpoch = a.libraryAccountEpoch
		a.view.HasLibraryLoans = false
		a.view.LibraryLoansReport = model.LibraryLoansReport{}
		a.view.HasLibraryShelves = false
		a.view.LibraryShelvesReport = model.LibraryShelvesReport{}
		a.view.LibrarySyncedAt = ""
		a.view.LibrarySyncError = ""
		a.view.LibraryActionMessage = ""
		a.view.LibraryActionError = ""
	}
	a.viewMu.Unlock()

	for _, fn := range []context.CancelFunc{syncCancel, actCancel, probeCancel} {
		if fn != nil {
			fn()
		}
	}
	desktop.ClearLibraryAccountData(a.secure, userChanged, passChanged, a.ensureLibrarySync())
}
