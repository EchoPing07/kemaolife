package com.github.echoping07.kemaolife.ui

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.github.echoping07.kemaolife.BuildConfig
import com.github.echoping07.kemaolife.KemaolifeApplication
import com.github.echoping07.kemaolife.data.AppException
import com.github.echoping07.kemaolife.data.AppPreferences
import com.github.echoping07.kemaolife.data.Bridge
import com.github.echoping07.kemaolife.data.CampusState
import com.github.echoping07.kemaolife.data.CampusStatus
import com.github.echoping07.kemaolife.data.ClassroomMeta
import com.github.echoping07.kemaolife.data.ClassroomOption
import com.github.echoping07.kemaolife.data.ClassroomQuery
import com.github.echoping07.kemaolife.data.ClassroomReport
import com.github.echoping07.kemaolife.data.CredentialStore
import com.github.echoping07.kemaolife.data.Credentials
import com.github.echoping07.kemaolife.data.DaySchedule
import com.github.echoping07.kemaolife.data.ElectricityCache
import com.github.echoping07.kemaolife.data.ElectricityNotifier
import com.github.echoping07.kemaolife.data.ElectricityReport
import com.github.echoping07.kemaolife.data.GradeReport
import com.github.echoping07.kemaolife.data.GradesCache
import com.github.echoping07.kemaolife.data.LibraryBookDetail
import com.github.echoping07.kemaolife.data.LibraryBranchOption
import com.github.echoping07.kemaolife.data.LibraryCache
import com.github.echoping07.kemaolife.data.LibraryHotKeyword
import com.github.echoping07.kemaolife.data.LibraryLoansReport
import com.github.echoping07.kemaolife.data.LibrarySearchResult
import com.github.echoping07.kemaolife.data.LibraryShelvesReport
import com.github.echoping07.kemaolife.data.LogEntry
import com.github.echoping07.kemaolife.data.LogState
import com.github.echoping07.kemaolife.data.NetworkState
import com.github.echoping07.kemaolife.data.NfcIconKey
import com.github.echoping07.kemaolife.data.NfcTagRecord
import com.github.echoping07.kemaolife.data.NfcTagStore
import com.github.echoping07.kemaolife.data.ProbeResult
import com.github.echoping07.kemaolife.data.Repository
import com.github.echoping07.kemaolife.data.THEME_COLOR_CUSTOM
import com.github.echoping07.kemaolife.data.TenSkillsCache
import com.github.echoping07.kemaolife.data.TenSkillsReport
import com.github.echoping07.kemaolife.data.BottomBarStyle
import com.github.echoping07.kemaolife.data.ThemePaletteStyle
import com.github.echoping07.kemaolife.data.ThemePreferences
import com.github.echoping07.kemaolife.data.ThemeSettings
import com.github.echoping07.kemaolife.data.UiStyle
import com.github.echoping07.kemaolife.data.TimetableCache
import com.github.echoping07.kemaolife.data.TimetableExport
import com.github.echoping07.kemaolife.data.UpdateCheck
import com.github.echoping07.kemaolife.data.UpdateDownloader
import com.github.echoping07.kemaolife.data.UpdateNotifier
import com.github.echoping07.kemaolife.data.WeekSchedule
import com.github.echoping07.kemaolife.data.normalizeCustomThemeColor
import com.github.echoping07.kemaolife.data.normalizeThemeColor
import com.github.echoping07.kemaolife.data.normalizeThemeMode
import com.github.echoping07.kemaolife.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.reflect.KMutableProperty0

/**
 * 单例式的应用状态容器：三个 tab 共用一个 ViewModel（`MainActivity` 持有）。
 *
 * 课表状态只有一个来源：`week`（整周 7 天）。离线标记 `weekStale` 只由
 * `timetable.sync` 的成功 / 失败事务提交，任何纯读缓存的 `repo.week()` 都不得覆写它：
 * `CacheOnly` 的 `stale` 恒为 false，那是「本次没有刷新」，不是「上次刷新成功了」。
 *
 * 打开 App 的顺序（docs/android.md）：**构造函数里同步**读课表 / 电费镜像缓存，
 * 首帧立刻渲染，再无条件联网覆盖；其余自动触发（切回课表 tab、进入更多页、
 * 回到前台之外）按最小间隔节流，手动不受限。
 *
 * 课表镜像是 DTO 展示字段的 Kotlin 副本：正本快照含 Cookie，只能由 Go 在
 * `Init` 后读，而 `Init` 排在 IO 协程里；没有镜像，课表位会先空一帧，
 * 甚至把「桥接尚未初始化」的失败信封当成空态文案。Gate 与 `pendingOpen`
 * 保证冷启动只发起一轮无条件联网，且不会在 `Init` 之前误触发。
 */
class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val store = CredentialStore(app)
    private val bridge = (app as? KemaolifeApplication)?.bridge ?: Bridge(app)
    private val repo = Repository(bridge)
    private val themePreferences = ThemePreferences(app)
    private val preferences = AppPreferences(app)
    private val nfcTagStore = NfcTagStore(app)
    private val networkState = NetworkState(app)

    // API 24 无 java.time，且未启用 desugaring；用平台格式化取本地日期，不自行算时区（A3）。
    private val today: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    // 每个链路只保留一个在途 Job：用 Job.isActive 判重入，比普通 Boolean 更可靠
    // ——协程被取消时 Job 自然完成，不会留下永远为 true 的标志。
    private var syncJob: Job? = null
    private var gradesSyncJob: Job? = null
    private var gradesLoadJob: Job? = null
    private var classroomMetaJob: Job? = null
    private var classroomBuildingsJob: Job? = null
    private var classroomQueryJob: Job? = null
    private var tenSkillsSyncJob: Job? = null
    private var tenSkillsLoadJob: Job? = null
    private var libraryBranchesJob: Job? = null
    private var libraryHotJob: Job? = null
    private var librarySearchJob: Job? = null
    private var libraryDetailJob: Job? = null
    private var librarySyncJob: Job? = null
    private var libraryLoadJob: Job? = null
    private var libraryActionJob: Job? = null
    private var electricityJob: Job? = null
    private var campusJob: Job? = null
    private var campusActionJob: Job? = null
    private var probeJob: Job? = null
    private var exportJob: Job? = null
    private var requestLogJob: Job? = null
    private var requestLogDetailJob: Job? = null
    private var updateCheckJob: Job? = null
    private var autoUpdateCheckJob: Job? = null
    private var updateDownloadMonitorJob: Job? = null

    // 图标结果态只跟随显式手动点击；自动查询共用 Job，但不能反复闪成功提示。
    internal val timetableFeedback = ActionFeedbackController(viewModelScope)
    internal val gradesFeedback = ActionFeedbackController(viewModelScope)
    internal val classroomFeedback = ActionFeedbackController(viewModelScope)
    internal val tenSkillsFeedback = ActionFeedbackController(viewModelScope)
    internal val libraryFeedback = ActionFeedbackController(viewModelScope)
    internal val electricityFeedback = ActionFeedbackController(viewModelScope)
    internal val campusFeedback = ActionFeedbackController(viewModelScope)

    // 课表读取代次：切周 / 同步回读都可能并发，只允许最新一次写 state。
    @Volatile
    private var weekSeq = 0L

    // 成绩读取代次：筛选 / 同步回读都可能并发，只允许最新一次写 state。
    @Volatile
    private var gradesSeq = 0L

    // 空教室查询 / 楼栋拉取代次：避免旧校区楼栋或旧查询条件回写最新表单状态。
    @Volatile
    private var classroomBuildingsSeq = 0L

    @Volatile
    private var classroomQuerySeq = 0L

    // 十项全能读取代次：筛选 / 同步回读都可能并发，只允许最新一次写 state。
    @Volatile
    private var tenSkillsSeq = 0L

    // 图书馆检索 / 详情 / 缓存回读代次：避免旧请求回写最新状态。
    @Volatile
    private var librarySearchSeq = 0L

    @Volatile
    private var libraryDetailSeq = 0L

    @Volatile
    private var libraryCacheSeq = 0L

    // 预取只保留一个在途 Job：滑得快时不需要为每个中间周都排队读一次。
    private var prefetchJob: Job? = null

    // 测试弹窗代次：关闭再开另一个功能域时，旧结果不得写回新弹窗。
    @Volatile
    private var probeSeq = 0L

    // 更新检查代次：关闭再打开时，旧请求的结果不得写回新弹层。
    @Volatile
    private var updateSeq = 0L

    private val saveMutex = Mutex()
    private val prefsMutex = Mutex()
    private val nfcMutex = Mutex()

    // 节流时间戳与通知权限询问标记在内存中维护最新值，持久化经 prefsMutex 串行落盘到 IO 线程，
    // 既避免主线程被 SharedPreferences.commit() fsync 阻塞，也不让紧随其后的节流判断读到旧值。
    @Volatile
    private var lastTimetableSyncAt: Long

    @Volatile
    private var lastGradesSyncAt: Long

    @Volatile
    private var lastTenSkillsSyncAt: Long

    @Volatile
    private var lastLibrarySyncAt: Long

    @Volatile
    private var lastElectricityAt: Long

    @Volatile
    private var notificationPermissionAsked: Boolean

    @Volatile
    private var lastUpdateCheckAtMs: Long

    @Volatile
    private var lastUpdateCheckSucceeded: Boolean

    @Volatile
    private var lastNotifiedUpdateVersion: String

    @Volatile
    private var cachedUpdate: UpdateCheck.CachedUpdate?

    @Volatile
    private var activeUpdateDownloadId: Long

    @Volatile
    private var activeUpdateDownloadFileName: String

    @Volatile
    private var pendingInstallAfterPermission: Boolean = false

    /** Init 未就绪时到来的「打开」只挂起一次，Init 完成后补跑，不丢也不重。 */
    @Volatile
    private var pendingOpen = false

    /** Init 未就绪时进入「课程成绩」二级页的挂起标记，Init 完成后补跑一次自动查询。 */
    @Volatile
    private var pendingGradesOpen = false

    /** Init 未就绪时进入「空教室」二级页的挂起标记，Init 完成后补跑字典拉取。 */
    @Volatile
    private var pendingClassroomOpen = false

    /** Init 未就绪时进入「十项全能」二级页的挂起标记，Init 完成后补跑一次自动查询。 */
    @Volatile
    private var pendingTenSkillsOpen = false

    /** Init 未就绪时进入「图书馆」二级页的挂起标记，Init 完成后补跑一次加载。 */
    @Volatile
    private var pendingLibraryOpen = false

    /** 空教室表单是否已按本次会话初始时段预填过，避免往返页面时覆写用户正在调的条件。 */
    @Volatile
    private var classroomDraftInitialized = false

    private val _themeSettings: MutableStateFlow<ThemeSettings>
    val themeSettings: StateFlow<ThemeSettings>

    private val _nfcTags: MutableStateFlow<List<NfcTagRecord>>
    val nfcTags: StateFlow<List<NfcTagRecord>>

    private val _state: MutableStateFlow<AppState>
    val state: StateFlow<AppState>

    init {
        // 首帧缓存同步读：必须在 ViewModel 构造时完成，不能塞进 viewModelScope.launch
        // （那会等到协程调度 + JNI Init 之后，docs/android.md §2）。
        // 作为 init 局部变量而非 ViewModel 成员，避免首帧 7 天课表长期驻留堆内存。
        val rawTimetableCache = preferences.timetableCacheJson
        val cachedWeek = TimetableCache.decode(rawTimetableCache)
        val rawGradesCache = preferences.gradesCacheJson
        val cachedGrades = GradesCache.decode(rawGradesCache)
        val rawTenSkillsCache = preferences.tenskillsCacheJson
        val cachedTenSkills = TenSkillsCache.decode(rawTenSkillsCache)
        val rawLibraryCache = preferences.libraryCacheJson
        val cachedLibrary = LibraryCache.decode(rawLibraryCache)
        val cachedElectricity = ElectricityCache.decode(preferences.electricityCacheJson)
        val savedClassroomCampusId = preferences.classroomCampusId
        val savedClassroomBuildingId = preferences.classroomBuildingId
        val credentials = store.load()
        val initialAlertMode =
            if (credentials.isQydkcz && preferences.electricityAlertMode == AppPreferences.ALERT_MODE_DAYS) {
                AppPreferences.ALERT_MODE_BALANCE
            } else {
                preferences.electricityAlertMode
            }
        val initialTheme = themePreferences.loadSettings()
        val initialRequestLog = preferences.requestLogEnabled
        lastTimetableSyncAt = preferences.lastTimetableSyncAt
        lastGradesSyncAt = preferences.lastGradesSyncAt
        lastTenSkillsSyncAt = preferences.lastTenSkillsSyncAt
        lastLibrarySyncAt = preferences.lastLibrarySyncAt
        lastElectricityAt = preferences.lastElectricityAt
        notificationPermissionAsked = preferences.notificationPermissionAsked
        val initialAutoUpdateCheck = preferences.autoUpdateCheckEnabled
        lastUpdateCheckAtMs = preferences.lastUpdateCheckAtMs
        lastUpdateCheckSucceeded = preferences.lastUpdateCheckSucceeded
        lastNotifiedUpdateVersion = preferences.lastNotifiedUpdateVersion
        activeUpdateDownloadId = preferences.activeUpdateDownloadId
        activeUpdateDownloadFileName = preferences.activeUpdateDownloadFileName

        val rawCachedUpdate = preferences.cachedUpdateJson
        val parsedCachedUpdate = UpdateCheck.CachedUpdate.fromJson(rawCachedUpdate)
        val currentVersionParsed = UpdateCheck.parseVersion(BuildConfig.VERSION_NAME)
        val cachedVersionParsed = parsedCachedUpdate?.let { UpdateCheck.parseVersion(it.version) }
        val validCachedUpdate =
            if (parsedCachedUpdate != null && currentVersionParsed != null && cachedVersionParsed != null && cachedVersionParsed > currentVersionParsed) {
                parsedCachedUpdate
            } else {
                null
            }
        cachedUpdate = validCachedUpdate
        val staleUpdateArtifacts =
            validCachedUpdate == null && (rawCachedUpdate.isNotEmpty() || activeUpdateDownloadId > 0L)
        if (staleUpdateArtifacts) {
            activeUpdateDownloadId = -1L
            activeUpdateDownloadFileName = ""
        }

        _themeSettings = MutableStateFlow(initialTheme)
        themeSettings = _themeSettings.asStateFlow()
        _nfcTags = MutableStateFlow(nfcTagStore.loadAll())
        nfcTags = _nfcTags.asStateFlow()
        _state = MutableStateFlow(
            AppState(
                todayDate = today,
                currentWeek = cachedWeek?.schedule?.week,
                week = cachedWeek?.schedule,
                // 更多页「今日概览」也从镜像里取：否则首帧课表出了、概览还空着。
                todayDay = cachedWeek?.schedule?.days?.firstOrNull { it.date == today },
                weekSyncedAt = cachedWeek?.syncedAt.orEmpty(),
                grades = cachedGrades,
                gradesSyncedAt = cachedGrades?.syncedAt.orEmpty(),
                classroomCampusId = savedClassroomCampusId,
                classroomBuildingId = savedClassroomBuildingId,
                classroomDate = today,
                tenSkills = cachedTenSkills,
                tenSkillsSyncedAt = cachedTenSkills?.syncedAt.orEmpty(),
                libraryLoans = cachedLibrary?.loans,
                libraryShelves = cachedLibrary?.shelves,
                librarySyncedAt = cachedLibrary?.syncedAt.orEmpty(),
                electricity = cachedElectricity,
                credentials = credentials,
                timetableInterval = preferences.timetableIntervalMinutes,
                electricityInterval = preferences.electricityIntervalMinutes,
                libraryInterval = preferences.libraryIntervalMinutes,
                electricityAlertEnabled = preferences.electricityAlertEnabled,
                electricityAlertMode = initialAlertMode,
                electricityBalanceThreshold = preferences.electricityBalanceThreshold,
                electricityDaysThreshold = preferences.electricityDaysThreshold,
                optimizeLocationDisplay = preferences.optimizeLocationDisplay,
                prefixLocationAt = preferences.prefixLocationAt,
                hideTimetableOverflow = preferences.hideTimetableOverflow,
                optimizeLocationExport = preferences.optimizeLocationExport,
                campusWifiOnly = preferences.campusWifiOnly,
                autoUpdateCheckEnabled = initialAutoUpdateCheck,
                availableUpdateVersion = validCachedUpdate?.version,
                requestLogEnabled = initialRequestLog,
                theme = initialTheme,
            ),
        )
        state = _state.asStateFlow()

        if (staleUpdateArtifacts) {
            // 应用已升级到等于或高于缓存的版本：清理过期更新提示、下载记录与旧 APK 文件。
            persistPrefs {
                preferences.clearCachedUpdate()
                UpdateDownloader.cleanDownloadedApks(getApplication())
                UpdateNotifier.cancel(getApplication())
            }
        }
        // 更新检查不依赖 Go 门面：冷启动直接按冷却规则静默检查一次。
        maybeAutoCheckUpdate()

        if (cachedWeek == null && rawTimetableCache.isNotEmpty()) {
            // 旧版本镜像可能含整门课聚合地点：后台清掉，首帧已不显示不可信教室。
            persistPrefs {
                preferences.clearTimetableCache()
                WidgetUpdater.refreshTimetableWidgets(getApplication())
            }
        }
        if (cachedGrades == null && rawGradesCache.isNotEmpty()) {
            persistPrefs { preferences.clearGradesCache() }
        }
        if (cachedTenSkills == null && rawTenSkillsCache.isNotEmpty()) {
            persistPrefs { preferences.clearTenSkillsCache() }
        }
        if (cachedLibrary == null && rawLibraryCache.isNotEmpty()) {
            persistPrefs { preferences.clearLibraryCache() }
        }
        if (credentials.isQydkcz && preferences.electricityAlertMode == AppPreferences.ALERT_MODE_DAYS) {
            persistPrefs {
                preferences.electricityAlertMode = AppPreferences.ALERT_MODE_BALANCE
                preferences.clearElectricityAlertState()
            }
        }
        // 老版本用 wall-clock 存时间戳，升到单调时钟后那些值全部失效，重查一次即可。
        migrateClockBase()

        viewModelScope.launch {
            // 冷启动：门面 Init 之后先用 CacheOnly 校正跨周 / 跨学期的镜像，
            // 再无条件联网。镜像已在首帧显示，这里的回读只负责「更正」。
            withContext(Dispatchers.IO) { repo.init(credentials, requestLog = initialRequestLog) }
            _state.update { it.copy(bridgeReady = repo.isReady(), bridgeError = repo.readyError()) }

            fetchWeek(0)
            // 「每次打开」是特殊的自动：不受最小间隔约束（docs/android.md）。
            // 与挂起的 ON_RESUME 合并，保证冷启动恰好一轮。
            pendingOpen = true
            replayPendingOpen()
            replayPendingGradesOpen()
            replayPendingClassroomOpen()
            replayPendingTenSkillsOpen()
            replayPendingLibraryOpen()
        }
    }

    /**
     * 串行把同步 `commit()` / 缓存文件写入切到 IO 线程，按调用顺序执行且不阻塞 UI 帧。
     * `UNDISPATCHED` 保证在主线程同步排进 `prefsMutex` 的 FIFO 队列，再切 `Dispatchers.IO`。
     */
    private fun persistPrefs(block: () -> Unit) {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            prefsMutex.withLock {
                withContext(Dispatchers.IO) { block() }
            }
        }
    }

    /** 与 [persistPrefs] 共用同一把 `prefsMutex`，用于需要等待落盘 / 读取最新持久化状态的挂起路径。 */
    private suspend fun <T> withPrefsIO(block: () -> T): T =
        prefsMutex.withLock {
            withContext(Dispatchers.IO) { block() }
        }

    private inline fun launchSingleFlight(
        slot: KMutableProperty0<Job?>,
        crossinline block: suspend CoroutineScope.() -> Unit,
    ) {
        if (slot.get()?.isActive == true) return
        slot.set(viewModelScope.launch { block() })
    }

    private inline fun launchReplacing(
        slot: KMutableProperty0<Job?>,
        crossinline block: suspend CoroutineScope.() -> Unit,
    ) {
        slot.get()?.cancel()
        slot.set(viewModelScope.launch { block() })
    }

    /** wall-clock 时间戳迁移：比单调时钟还大的旧值一律清零，首次自动查询照常触发。 */
    private fun migrateClockBase() {
        val now = preferences.nowElapsed()
        val resetTimetable = lastTimetableSyncAt > now
        val resetGrades = lastGradesSyncAt > now
        val resetTenSkills = lastTenSkillsSyncAt > now
        val resetLibrary = lastLibrarySyncAt > now
        val resetElectricity = lastElectricityAt > now
        if (!resetTimetable && !resetGrades && !resetTenSkills && !resetLibrary && !resetElectricity) return
        if (resetTimetable) lastTimetableSyncAt = 0L
        if (resetGrades) lastGradesSyncAt = 0L
        if (resetTenSkills) lastTenSkillsSyncAt = 0L
        if (resetLibrary) lastLibrarySyncAt = 0L
        if (resetElectricity) lastElectricityAt = 0L
        persistPrefs {
            if (resetTimetable) preferences.lastTimetableSyncAt = 0L
            if (resetGrades) preferences.lastGradesSyncAt = 0L
            if (resetTenSkills) preferences.lastTenSkillsSyncAt = 0L
            if (resetLibrary) preferences.lastLibrarySyncAt = 0L
            if (resetElectricity) preferences.lastElectricityAt = 0L
        }
    }

    /** 打开 App（冷启动或从后台回到前台）：课表与电费都无条件尝试获取一次；更新检查按冷却静默执行。 */
    fun onAppOpened() {
        maybeAutoCheckUpdate()
        // Init 是 JNI 调用，可能晚于 ON_RESUME。挂起而不是丢弃：Init 完成后补跑，
        // 既不撞 Bridge 的未初始化拦截，也不会永久少掉这一轮无条件联网。
        if (StartupTiming.shouldDefer(repo.isReady())) {
            pendingOpen = true
            return
        }
        dispatchOpen()
    }

    /** Init 完成后消费挂起的「打开」；冷启动与后台返回共用这一条路径。 */
    private fun replayPendingOpen() {
        if (StartupTiming.consumePending(repo.isReady(), pendingOpen)) {
            pendingOpen = false
            dispatchOpen()
        }
    }

    private fun dispatchOpen() {
        // 每个链路同时只留一个在途请求：回到前台时冷启动同步可能还在跑，
        // 不需要再叠一轮完整 CAS 登录 / 电费查询。
        if (syncJob?.isActive != true) maybeAutoSync(force = true)
        if (electricityJob?.isActive != true) maybeAutoElectricity(force = true)
        if (_state.value.campus == null) refreshCampusStatus(manual = false)
    }

    /** 进入「更多」页：电费按间隔节流；校园网状态未知时判态一次。ViewModel 自己读最新 state。 */
    fun onEnterMore() {
        maybeAutoElectricity()
        val s = _state.value
        if (s.campus == null || s.campusSkipped) refreshCampusStatus(manual = false)
    }

    /** 进入「服务」页：纯读一次本地成绩、十项全能与图书馆缓存用于入口摘要（0 请求）。 */
    fun onEnterAcademic() {
        if (!repo.isReady()) return
        if (_state.value.grades == null) {
            loadCachedGrades(silentOnAbsent = true)
        }
        if (_state.value.tenSkills == null) {
            loadCachedTenSkills(silentOnAbsent = true)
        }
        if (_state.value.libraryLoans == null && _state.value.libraryShelves == null) {
            loadCachedLibrary(silentOnAbsent = true)
        }
    }

    // ---- 课程成绩 ---------------------------------------------------------

    /**
     * 进入「课程成绩」二级页（docs/android.md）：
     * 先展示本地缓存（0 请求），再按「设置 → 教务 → 高级」最小查询间隔
     * 使用独立单调时钟上次尝试时刻节流自动触发一次 `grades.sync`。
     */
    fun onEnterGrades() {
        if (!repo.isReady()) {
            pendingGradesOpen = true
            return
        }
        loadCachedGrades(silentOnAbsent = true)
        maybeAutoSyncGrades()
    }

    fun onExitGrades() {
        pendingGradesOpen = false
    }

    private fun replayPendingGradesOpen() {
        if (repo.isReady() && pendingGradesOpen) {
            pendingGradesOpen = false
            onEnterGrades()
        }
    }

    /** 复用「设置 → 教务 → 高级」最小查询间隔，独立于课表节流自动同步成绩。 */
    fun maybeAutoSyncGrades() {
        if (!repo.isReady() || gradesSyncJob?.isActive == true) return
        if (!preferences.isDue(lastGradesSyncAt, _state.value.timetableInterval)) return
        val c = _state.value.credentials
        if (c.studentId.isBlank() || c.eduPassword.isBlank()) return
        syncGrades()
    }

    /** 成绩页右上角手动刷新：永不受最小查询间隔约束。 */
    fun refreshGrades() {
        if (gradesSyncJob?.isActive == true) return
        val c = _state.value.credentials
        if (c.studentId.isBlank() || c.eduPassword.isBlank()) {
            gradesFeedback.show(ActionFeedback.UNAVAILABLE)
            return
        }
        syncGrades(gradesFeedback.begin())
    }

    /** 切学期筛选（纯本地 `CacheOnly`，0 请求）。 */
    fun selectGradesTerm(term: String) {
        if (_state.value.gradesTerm == term) return
        _state.update { it.copy(gradesTerm = term) }
        loadCachedGrades()
    }

    /** 切及格状态筛选（全部 / 及格 / 不及格；纯本地 `CacheOnly`，0 请求）。 */
    fun setGradesPassFilter(filter: GradePassFilter) {
        if (_state.value.gradesPassFilter == filter) return
        _state.update { it.copy(gradesPassFilter = filter) }
        loadCachedGrades()
    }

    private fun loadCachedGrades(
        term: String = _state.value.gradesTerm,
        passFilter: GradePassFilter = _state.value.gradesPassFilter,
        silentOnAbsent: Boolean = false,
    ) {
        if (!repo.isReady()) return
        launchReplacing(::gradesLoadJob) {
            fetchGrades(
                term = term,
                passFilter = passFilter,
                fromSync = false,
                silentOnAbsent = silentOnAbsent,
            )
        }
    }

    private suspend fun fetchGrades(
        term: String,
        passFilter: GradePassFilter,
        fromSync: Boolean,
        silentOnAbsent: Boolean,
    ): Boolean {
        val seq = ++gradesSeq
        if (!repo.isReady()) return false
        _state.update { it.copy(gradesLoading = true) }
        val result = withContext(Dispatchers.IO) {
            repo.grades(term, passFilter.onlyFailed, passFilter.onlyPassed)
        }
        return result.fold(
            onSuccess = { view ->
                if (seq != gradesSeq) return false
                if (term.isBlank() && passFilter == GradePassFilter.ALL) {
                    persistPrefs {
                        preferences.gradesCacheJson = GradesCache.encode(view.report, view.syncedAt)
                    }
                } else if (fromSync) {
                    // 当前正在查看筛选子集时，顺便把无筛选全量报告刷新进本地镜像（CacheOnly，0 请求）。
                    val full = withContext(Dispatchers.IO) { repo.grades("") }.getOrNull()
                    if (full != null) {
                        persistPrefs {
                            preferences.gradesCacheJson = GradesCache.encode(full.report, full.syncedAt)
                        }
                    }
                }
                _state.update { s ->
                    if (seq != gradesSeq) return@update s
                    s.copy(
                        grades = view.report,
                        gradesSyncedAt = view.syncedAt,
                        gradesStale = if (fromSync) false else s.gradesStale,
                        gradesLoading = false,
                        gradesError = null,
                    )
                }
                true
            },
            onFailure = { ex ->
                _state.update { s ->
                    if (seq != gradesSeq) return@update s
                    val code = (ex as? AppException)?.code
                    val internalNotReady = !repo.isReady() && code == 2001
                    val absent = code == 3001
                    s.copy(
                        gradesLoading = false,
                        gradesError = when {
                            internalNotReady -> null
                            absent && silentOnAbsent && s.grades == null -> null
                            else -> (ex as? AppException)?.displayMessage ?: "成绩读取失败"
                        },
                        gradesStale = if (fromSync && s.grades != null) true else s.gradesStale,
                    )
                }
                false
            },
        )
    }

    private fun syncGrades(feedbackId: Long? = null) = launchSingleFlight(::gradesSyncJob) {
        try {
            _state.update { it.copy(gradesSyncing = true) }
            val result = withContext(Dispatchers.IO) { repo.syncGrades() }
            val attemptedAt = preferences.nowElapsed()
            lastGradesSyncAt = attemptedAt
            persistPrefs { preferences.lastGradesSyncAt = attemptedAt }

            result.fold(
                onSuccess = {
                    val s = _state.value
                    val refreshed = fetchGrades(
                        term = s.gradesTerm,
                        passFilter = s.gradesPassFilter,
                        fromSync = true,
                        silentOnAbsent = false,
                    )
                    feedbackId?.let {
                        gradesFeedback.complete(
                            it,
                            if (refreshed) ActionFeedback.SUCCESS else ActionFeedback.FAILURE,
                        )
                    }
                    _state.update { it.copy(gradesSyncing = false) }
                },
                onFailure = { ex ->
                    feedbackId?.let { gradesFeedback.complete(it, actionFeedbackFor(ex)) }
                    _state.update { s ->
                        s.copy(
                            gradesSyncing = false,
                            gradesStale = s.grades != null,
                            gradesError = if (s.grades == null) {
                                (ex as? AppException)?.displayMessage ?: "成绩同步失败"
                            } else {
                                s.gradesError
                            },
                        )
                    }
                    if (feedbackId != null || _state.value.grades == null) {
                        pushError(ex)
                    }
                },
            )
        } finally {
            _state.update { s ->
                if (s.gradesSyncing || s.gradesLoading) {
                    s.copy(gradesSyncing = false, gradesLoading = false)
                } else {
                    s
                }
            }
        }
    }

    // ---- 空教室 -----------------------------------------------------------

    /**
     * 进入「空教室」二级页：
     * - 首次进入时按本地课表当周周次 + 今天星期（无课表或非学期内则按日期模式今天）+ 当前/下一大节预填表单；
     * - 拉取 `classroom.meta`（Go 侧自带 7 天缓存），并按上次持久化的校区 ID 加载 `classroom.buildings`；
     * - 实时按需查询，不落盘离线占座结果。
     */
    fun onEnterClassroom() {
        ensureClassroomDraftInitialized()
        if (!repo.isReady()) {
            pendingClassroomOpen = true
            return
        }
        val c = _state.value.credentials
        if (c.studentId.isBlank() || c.eduPassword.isBlank()) return
        loadClassroomMeta(forceRefresh = false)
    }

    fun onExitClassroom() {
        pendingClassroomOpen = false
    }

    private fun replayPendingClassroomOpen() {
        if (repo.isReady() && pendingClassroomOpen) {
            pendingClassroomOpen = false
            onEnterClassroom()
        }
    }

    private fun ensureClassroomDraftInitialized() {
        if (classroomDraftInitialized) return
        val s = _state.value
        val cal = Calendar.getInstance()
        val calDay = cal.get(Calendar.DAY_OF_WEEK)
        val todayWeekday = if (calDay == Calendar.SUNDAY) 7 else calDay - Calendar.SUNDAY
        val draft = resolveClassroomInitialDraft(
            todayDay = s.todayDay,
            currentWeek = s.currentWeek,
            todayDate = s.todayDate.ifBlank { today },
            todayWeekday = todayWeekday,
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE),
        )
        classroomDraftInitialized = true
        _state.update {
            it.copy(
                classroomMode = draft.mode,
                classroomWeek = draft.week,
                classroomWeekday = draft.weekday,
                classroomDate = draft.date,
                classroomSlots = draft.slots,
            )
        }
    }

    /** 刷新空教室字典（校区、当前学期与当前校区教学楼），手动点击不受限。 */
    fun refreshClassroomMeta() {
        val c = _state.value.credentials
        if (c.studentId.isBlank() || c.eduPassword.isBlank()) {
            classroomFeedback.show(ActionFeedback.UNAVAILABLE)
            return
        }
        loadClassroomMeta(forceRefresh = true, feedbackId = classroomFeedback.begin())
    }

    private fun loadClassroomMeta(forceRefresh: Boolean, feedbackId: Long? = null) {
        if (!repo.isReady()) {
            feedbackId?.let { classroomFeedback.complete(it, ActionFeedback.UNAVAILABLE) }
            return
        }
        launchReplacing(::classroomMetaJob) {
            try {
                _state.update { it.copy(classroomMetaLoading = true, classroomError = null) }
                val result = withContext(Dispatchers.IO) { repo.classroomMeta(forceRefresh = forceRefresh) }
                result.fold(
                    onSuccess = { meta ->
                        val savedCampus = _state.value.classroomCampusId
                        val validCampus = when {
                            savedCampus.isNotBlank() && meta.campuses.any { it.id == savedCampus } -> savedCampus
                            savedCampus.isNotBlank() -> ""
                            else -> ""
                        }
                        val validBuilding = if (validCampus == savedCampus) _state.value.classroomBuildingId else ""
                        if (validCampus != savedCampus || validBuilding != _state.value.classroomBuildingId) {
                            persistPrefs { preferences.setClassroomSelection(validCampus, validBuilding) }
                        }
                        _state.update {
                            it.copy(
                                classroomMeta = meta,
                                classroomCampusId = validCampus,
                                classroomBuildingId = validBuilding,
                                classroomBuildings = if (validCampus.isBlank()) emptyList() else it.classroomBuildings,
                                classroomMetaLoading = false,
                                classroomError = null,
                            )
                        }
                        if (validCampus.isNotBlank()) {
                            loadClassroomBuildings(validCampus, forceRefresh = forceRefresh, queryAfterLoad = false)
                        }
                        feedbackId?.let { classroomFeedback.complete(it, ActionFeedback.SUCCESS) }
                    },
                    onFailure = { ex ->
                        feedbackId?.let { classroomFeedback.complete(it, actionFeedbackFor(ex)) }
                        _state.update {
                            it.copy(
                                classroomMetaLoading = false,
                                classroomError = (ex as? AppException)?.displayMessage ?: "空教室字典加载失败",
                            )
                        }
                    },
                )
            } finally {
                _state.update { s -> if (s.classroomMetaLoading) s.copy(classroomMetaLoading = false) else s }
            }
        }
    }

    private fun loadClassroomBuildings(
        campusId: String,
        forceRefresh: Boolean = false,
        queryAfterLoad: Boolean = false,
    ) {
        if (campusId.isBlank() || !repo.isReady()) {
            _state.update { it.copy(classroomBuildings = emptyList(), classroomBuildingsLoading = false) }
            if (queryAfterLoad) queryClassrooms(manual = false)
            return
        }
        val seq = ++classroomBuildingsSeq
        launchReplacing(::classroomBuildingsJob) {
            try {
                _state.update { it.copy(classroomBuildingsLoading = true) }
                val result = withContext(Dispatchers.IO) {
                    repo.classroomBuildings(campusId = campusId, forceRefresh = forceRefresh)
                }
                if (seq != classroomBuildingsSeq) return@launchReplacing
                result.fold(
                    onSuccess = { list ->
                        val currentBuilding = _state.value.classroomBuildingId
                        val validBuilding =
                            if (currentBuilding.isNotBlank() && list.buildings.any { it.id == currentBuilding }) {
                                currentBuilding
                            } else {
                                ""
                            }
                        if (validBuilding != currentBuilding) {
                            persistPrefs { preferences.setClassroomSelection(campusId, validBuilding) }
                        }
                        _state.update {
                            it.copy(
                                classroomBuildings = list.buildings,
                                classroomBuildingId = validBuilding,
                                classroomBuildingsLoading = false,
                            )
                        }
                        if (queryAfterLoad) queryClassrooms(manual = false)
                    },
                    onFailure = { ex ->
                        _state.update {
                            it.copy(
                                classroomBuildings = emptyList(),
                                classroomBuildingsLoading = false,
                                classroomError = (ex as? AppException)?.displayMessage ?: "教学楼列表加载失败",
                            )
                        }
                    },
                )
            } finally {
                _state.update { s -> if (s.classroomBuildingsLoading) s.copy(classroomBuildingsLoading = false) else s }
            }
        }
    }

    fun selectClassroomCampus(campusId: String) {
        val trimmed = campusId.trim()
        if (_state.value.classroomCampusId == trimmed) return
        _state.update {
            it.copy(
                classroomCampusId = trimmed,
                classroomBuildingId = "",
                classroomBuildings = emptyList(),
                classroomError = null,
            )
        }
        persistPrefs { preferences.setClassroomSelection(trimmed, "") }
        if (trimmed.isNotBlank()) {
            loadClassroomBuildings(trimmed, forceRefresh = false, queryAfterLoad = true)
        } else {
            queryClassrooms(manual = false)
        }
    }

    fun selectClassroomBuilding(buildingId: String) {
        val trimmed = buildingId.trim()
        if (_state.value.classroomBuildingId == trimmed) return
        val campusId = _state.value.classroomCampusId
        _state.update { it.copy(classroomBuildingId = trimmed, classroomError = null) }
        persistPrefs { preferences.setClassroomSelection(campusId, trimmed) }
        queryClassrooms(manual = false)
    }

    fun setClassroomMode(mode: ClassroomQueryMode) {
        if (_state.value.classroomMode == mode) return
        _state.update { it.copy(classroomMode = mode, classroomError = null) }
        if (mode == ClassroomQueryMode.WEEK || isValidIsoDate(_state.value.classroomDate)) {
            queryClassrooms(manual = false)
        }
    }

    fun setClassroomWeek(week: Int) {
        val clamped = week.coerceIn(1, 30)
        if (_state.value.classroomWeek == clamped) return
        _state.update { it.copy(classroomWeek = clamped, classroomError = null) }
        queryClassrooms(manual = false)
    }

    fun setClassroomWeekday(weekday: Int) {
        val clamped = weekday.coerceIn(1, 7)
        if (_state.value.classroomWeekday == clamped) return
        _state.update { it.copy(classroomWeekday = clamped, classroomError = null) }
        queryClassrooms(manual = false)
    }

    fun setClassroomDate(date: String) {
        _state.update { it.copy(classroomDate = date, classroomError = null) }
    }

    fun toggleClassroomSlot(code: String) {
        val next = toggleClassroomSlot(_state.value.classroomSlots, code)
        _state.update { it.copy(classroomSlots = next, classroomError = null) }
        if (next.isNotEmpty()) {
            queryClassrooms(manual = false)
        }
    }

    fun setClassroomKeyword(keyword: String) {
        _state.update { it.copy(classroomKeyword = keyword) }
    }

    /** 实时按需查询空教室（不落盘缓存占座结果）。 */
    fun queryClassrooms(manual: Boolean = true) {
        val s = _state.value
        val c = s.credentials
        if (c.studentId.isBlank() || c.eduPassword.isBlank()) {
            if (manual) classroomFeedback.show(ActionFeedback.UNAVAILABLE)
            return
        }
        if (!repo.isReady()) {
            if (manual) classroomFeedback.show(ActionFeedback.UNAVAILABLE)
            return
        }
        if (s.classroomMode == ClassroomQueryMode.DATE && !isValidIsoDate(s.classroomDate)) {
            _state.update { it.copy(classroomError = "日期格式应为 YYYY-MM-DD") }
            return
        }
        val query = ClassroomQuery(
            term = s.classroomMeta?.term.orEmpty(),
            campusId = s.classroomCampusId,
            buildingId = s.classroomBuildingId,
            week = if (s.classroomMode == ClassroomQueryMode.WEEK) s.classroomWeek else 0,
            weekday = if (s.classroomMode == ClassroomQueryMode.WEEK) s.classroomWeekday else 0,
            date = if (s.classroomMode == ClassroomQueryMode.DATE) s.classroomDate.trim() else "",
            slots = s.classroomSlots,
            keyword = s.classroomKeyword.trim(),
        )
        val seq = ++classroomQuerySeq
        val feedbackId = if (manual) classroomFeedback.begin() else null
        launchReplacing(::classroomQueryJob) {
            try {
                _state.update { it.copy(classroomLoading = true, classroomError = null) }
                val result = withContext(Dispatchers.IO) { repo.queryClassrooms(query) }
                if (seq != classroomQuerySeq) return@launchReplacing
                result.fold(
                    onSuccess = { report ->
                        feedbackId?.let { classroomFeedback.complete(it, ActionFeedback.SUCCESS) }
                        _state.update { state ->
                            if (seq != classroomQuerySeq) return@update state
                            val syncedSlots =
                                if (state.classroomSlots.isEmpty() && report.slots.isNotEmpty()) {
                                    report.slots.map { it.code }
                                } else {
                                    state.classroomSlots
                                }
                            state.copy(
                                classroomReport = report,
                                classroomSlots = syncedSlots,
                                classroomLoading = false,
                                classroomError = null,
                            )
                        }
                    },
                    onFailure = { ex ->
                        feedbackId?.let { classroomFeedback.complete(it, actionFeedbackFor(ex)) }
                        _state.update { state ->
                            if (seq != classroomQuerySeq) return@update state
                            state.copy(
                                classroomLoading = false,
                                classroomError = (ex as? AppException)?.displayMessage ?: "空教室查询失败",
                            )
                        }
                    },
                )
            } finally {
                _state.update { state ->
                    if (seq == classroomQuerySeq && state.classroomLoading) {
                        state.copy(classroomLoading = false)
                    } else {
                        state
                    }
                }
            }
        }
    }

    // ---- 十项全能 ---------------------------------------------------------

    /**
     * 进入「十项全能」二级页：
     * 先立即展示本地缓存（`tenskills.report` `CacheOnly` / Kotlin 展示镜像，0 请求），
     * 同时复用「设置 → 教务 → 高级」最小查询间隔，以独立于课表与成绩的单调时钟上次尝试时刻节流
     * 自动触发一次 `tenskills.sync` + 回读覆盖。
     */
    fun onEnterTenSkills() {
        if (!repo.isReady()) {
            pendingTenSkillsOpen = true
            return
        }
        loadCachedTenSkills(silentOnAbsent = true)
        maybeAutoSyncTenSkills()
    }

    fun onExitTenSkills() {
        pendingTenSkillsOpen = false
    }

    private fun replayPendingTenSkillsOpen() {
        if (repo.isReady() && pendingTenSkillsOpen) {
            pendingTenSkillsOpen = false
            onEnterTenSkills()
        }
    }

    /** 复用「设置 → 教务 → 高级」最小查询间隔，独立于课表与成绩节流自动同步十项全能。 */
    fun maybeAutoSyncTenSkills() {
        if (!repo.isReady() || tenSkillsSyncJob?.isActive == true) return
        if (!preferences.isDue(lastTenSkillsSyncAt, _state.value.timetableInterval)) return
        val c = _state.value.credentials
        if (c.studentId.isBlank() || c.eduPassword.isBlank()) return
        syncTenSkills()
    }

    /** 十项全能页右上角手动刷新：永不受最小查询间隔约束。 */
    fun refreshTenSkills() {
        if (tenSkillsSyncJob?.isActive == true) return
        val c = _state.value.credentials
        if (c.studentId.isBlank() || c.eduPassword.isBlank()) {
            tenSkillsFeedback.show(ActionFeedback.UNAVAILABLE)
            return
        }
        syncTenSkills(tenSkillsFeedback.begin())
    }

    /** 切五育模块筛选（空串 = 全部；纯本地 `CacheOnly`，0 请求）。 */
    fun selectTenSkillsModule(module: String) {
        if (_state.value.tenSkillsModuleFilter == module) return
        _state.update { it.copy(tenSkillsModuleFilter = module) }
        loadCachedTenSkills()
    }

    /** 切类别筛选（全部 / 五育 / 必修；纯本地 `CacheOnly`，0 请求）。 */
    fun setTenSkillsKindFilter(kind: TenSkillsKindFilter) {
        if (_state.value.tenSkillsKindFilter == kind) return
        _state.update { it.copy(tenSkillsKindFilter = kind) }
        loadCachedTenSkills()
    }

    private fun loadCachedTenSkills(
        module: String = _state.value.tenSkillsModuleFilter,
        kind: TenSkillsKindFilter = _state.value.tenSkillsKindFilter,
        silentOnAbsent: Boolean = false,
    ) {
        if (!repo.isReady()) return
        launchReplacing(::tenSkillsLoadJob) {
            fetchTenSkills(
                module = module,
                kind = kind,
                fromSync = false,
                silentOnAbsent = silentOnAbsent,
            )
        }
    }

    private suspend fun fetchTenSkills(
        module: String,
        kind: TenSkillsKindFilter,
        fromSync: Boolean,
        silentOnAbsent: Boolean,
    ): Boolean {
        val seq = ++tenSkillsSeq
        if (!repo.isReady()) return false
        _state.update { it.copy(tenSkillsLoading = true) }
        val result = withContext(Dispatchers.IO) {
            repo.tenSkills(module = module, kind = kind.wire)
        }
        return result.fold(
            onSuccess = { view ->
                if (seq != tenSkillsSeq) return false
                if (module.isBlank() && kind == TenSkillsKindFilter.ALL) {
                    persistPrefs {
                        preferences.tenskillsCacheJson = TenSkillsCache.encode(view.report, view.syncedAt)
                    }
                } else if (fromSync) {
                    val full = withContext(Dispatchers.IO) { repo.tenSkills("", "all") }.getOrNull()
                    if (full != null) {
                        persistPrefs {
                            preferences.tenskillsCacheJson = TenSkillsCache.encode(full.report, full.syncedAt)
                        }
                    }
                }
                _state.update { s ->
                    if (seq != tenSkillsSeq) return@update s
                    s.copy(
                        tenSkills = view.report,
                        tenSkillsSyncedAt = view.syncedAt,
                        tenSkillsStale = if (fromSync) false else s.tenSkillsStale,
                        tenSkillsLoading = false,
                        tenSkillsError = null,
                    )
                }
                true
            },
            onFailure = { ex ->
                _state.update { s ->
                    if (seq != tenSkillsSeq) return@update s
                    val code = (ex as? AppException)?.code
                    val internalNotReady = !repo.isReady() && code == 2001
                    val absent = code == 3001
                    s.copy(
                        tenSkillsLoading = false,
                        tenSkillsError = when {
                            internalNotReady -> null
                            absent && silentOnAbsent && s.tenSkills == null -> null
                            else -> (ex as? AppException)?.displayMessage ?: "十项全能读取失败"
                        },
                        tenSkillsStale = if (fromSync && s.tenSkills != null) true else s.tenSkillsStale,
                    )
                }
                false
            },
        )
    }

    private fun syncTenSkills(feedbackId: Long? = null) = launchSingleFlight(::tenSkillsSyncJob) {
        try {
            _state.update { it.copy(tenSkillsSyncing = true) }
            val result = withContext(Dispatchers.IO) { repo.syncTenSkills() }
            val attemptedAt = preferences.nowElapsed()
            lastTenSkillsSyncAt = attemptedAt
            persistPrefs { preferences.lastTenSkillsSyncAt = attemptedAt }

            result.fold(
                onSuccess = {
                    val s = _state.value
                    val refreshed = fetchTenSkills(
                        module = s.tenSkillsModuleFilter,
                        kind = s.tenSkillsKindFilter,
                        fromSync = true,
                        silentOnAbsent = false,
                    )
                    feedbackId?.let {
                        tenSkillsFeedback.complete(
                            it,
                            if (refreshed) ActionFeedback.SUCCESS else ActionFeedback.FAILURE,
                        )
                    }
                    _state.update { it.copy(tenSkillsSyncing = false) }
                },
                onFailure = { ex ->
                    feedbackId?.let { tenSkillsFeedback.complete(it, actionFeedbackFor(ex)) }
                    _state.update { s ->
                        s.copy(
                            tenSkillsSyncing = false,
                            tenSkillsStale = s.tenSkills != null,
                            tenSkillsError = if (s.tenSkills == null) {
                                (ex as? AppException)?.displayMessage ?: "十项全能同步失败"
                            } else {
                                s.tenSkillsError
                            },
                        )
                    }
                    if (feedbackId != null || _state.value.tenSkills == null) {
                        pushError(ex)
                    }
                },
            )
        } finally {
            _state.update { s ->
                if (s.tenSkillsSyncing || s.tenSkillsLoading) {
                    s.copy(tenSkillsSyncing = false, tenSkillsLoading = false)
                } else {
                    s
                }
            }
        }
    }

    // ---- 图书馆 -----------------------------------------------------------

    fun onEnterLibrary() {
        if (!repo.isReady()) {
            pendingLibraryOpen = true
            return
        }
        ensureLibraryBranchesLoaded()
        when (_state.value.librarySection) {
            LibrarySection.SEARCH -> {
                if (_state.value.libraryHotKeywords.isEmpty()) {
                    loadLibraryHotKeywords()
                }
            }
            LibrarySection.LOANS, LibrarySection.SHELVES -> {
                loadCachedLibrary(silentOnAbsent = true)
                maybeAutoSyncLibrary()
            }
        }
    }

    fun onExitLibrary() {
        pendingLibraryOpen = false
    }

    private fun replayPendingLibraryOpen() {
        if (repo.isReady() && pendingLibraryOpen) {
            pendingLibraryOpen = false
            onEnterLibrary()
        }
    }

    fun selectLibrarySection(section: LibrarySection) {
        if (_state.value.librarySection != section) {
            _state.update { it.copy(librarySection = section) }
        }
        onEnterLibrary()
    }

    private fun ensureLibraryBranchesLoaded() {
        if (_state.value.libraryBranches.isNotEmpty() || !repo.isReady()) return
        launchSingleFlight(::libraryBranchesJob) {
            val res = withContext(Dispatchers.IO) { repo.libraryBranches() }
            res.onSuccess { list ->
                _state.update { it.copy(libraryBranches = list) }
            }
        }
    }

    fun loadLibraryHotKeywords() {
        if (!repo.isReady()) return
        launchSingleFlight(::libraryHotJob) {
            try {
                _state.update { it.copy(libraryHotLoading = true) }
                val res = withContext(Dispatchers.IO) { repo.libraryHotKeywords() }
                res.onSuccess { list ->
                    _state.update { it.copy(libraryHotKeywords = list, libraryHotLoading = false) }
                }.onFailure {
                    _state.update { it.copy(libraryHotLoading = false) }
                }
            } finally {
                _state.update { s -> if (s.libraryHotLoading) s.copy(libraryHotLoading = false) else s }
            }
        }
    }

    fun setLibrarySearchKeyword(keyword: String) {
        _state.update { it.copy(librarySearchKeyword = keyword) }
    }

    fun setLibrarySearchField(field: String) {
        _state.update { it.copy(librarySearchField = field) }
    }

    fun setLibrarySearchAvailableOnly(only: Boolean) {
        _state.update { it.copy(librarySearchAvailableOnly = only) }
    }

    fun setLibrarySearchBranchId(branchId: String) {
        _state.update { it.copy(librarySearchBranchId = branchId) }
    }

    fun searchLibrary(page: Int = 1) {
        val s = _state.value
        val kw = s.librarySearchKeyword.trim()
        if (kw.isEmpty()) {
            _state.update { it.copy(librarySearchResult = null, librarySearchError = null) }
            return
        }
        if (!repo.isReady()) return
        val seq = ++librarySearchSeq
        launchReplacing(::librarySearchJob) {
            try {
                _state.update { it.copy(librarySearchLoading = true, librarySearchError = null) }
                val res = withContext(Dispatchers.IO) {
                    repo.searchLibraryBooks(
                        keyword = kw,
                        field = s.librarySearchField,
                        availableOnly = s.librarySearchAvailableOnly,
                        branchId = s.librarySearchBranchId,
                        page = page.coerceAtLeast(1),
                    )
                }
                if (seq != librarySearchSeq) return@launchReplacing
                res.fold(
                    onSuccess = { data ->
                        _state.update {
                            it.copy(
                                librarySearchResult = data,
                                librarySearchLoading = false,
                                librarySearchError = null,
                            )
                        }
                    },
                    onFailure = { ex ->
                        _state.update {
                            it.copy(
                                librarySearchLoading = false,
                                librarySearchError = (ex as? AppException)?.displayMessage ?: "馆藏检索失败",
                            )
                        }
                    },
                )
            } finally {
                _state.update { cur -> if (cur.librarySearchLoading && seq == librarySearchSeq) cur.copy(librarySearchLoading = false) else cur }
            }
        }
    }

    fun openLibraryBookDetail(refcode: String) {
        val code = refcode.trim()
        if (code.isEmpty() || !repo.isReady()) return
        // 确保个人书架缓存已就绪，方便详情页「收藏到书架」直接选架。
        if (_state.value.libraryShelves == null) {
            loadCachedLibrary(silentOnAbsent = true)
        }
        val seq = ++libraryDetailSeq
        _state.update {
            it.copy(
                libraryBookDetailOpen = true,
                libraryBookDetail = null,
                libraryBookDetailLoading = true,
                libraryBookDetailError = null,
            )
        }
        launchReplacing(::libraryDetailJob) {
            try {
                val res = withContext(Dispatchers.IO) { repo.libraryBookDetail(code) }
                if (seq != libraryDetailSeq) return@launchReplacing
                res.fold(
                    onSuccess = { detail ->
                        _state.update {
                            it.copy(
                                libraryBookDetail = detail,
                                libraryBookDetailLoading = false,
                                libraryBookDetailError = null,
                            )
                        }
                    },
                    onFailure = { ex ->
                        _state.update {
                            it.copy(
                                libraryBookDetailLoading = false,
                                libraryBookDetailError = (ex as? AppException)?.displayMessage ?: "书目详情加载失败",
                            )
                        }
                    },
                )
            } finally {
                _state.update { cur -> if (cur.libraryBookDetailLoading && seq == libraryDetailSeq) cur.copy(libraryBookDetailLoading = false) else cur }
            }
        }
    }

    fun closeLibraryBookDetail() {
        ++libraryDetailSeq
        libraryDetailJob?.cancel()
        libraryDetailJob = null
        _state.update {
            it.copy(
                libraryBookDetailOpen = false,
                libraryBookDetail = null,
                libraryBookDetailLoading = false,
                libraryBookDetailError = null,
            )
        }
    }

    fun maybeAutoSyncLibrary() {
        if (!repo.isReady() || librarySyncJob?.isActive == true) return
        if (!preferences.isDue(lastLibrarySyncAt, _state.value.libraryInterval)) return
        val c = _state.value.credentials
        if (c.libraryUser.isBlank() || c.libraryPassword.isBlank()) return
        syncLibrary()
    }

    fun refreshLibrary() {
        if (librarySyncJob?.isActive == true) return
        val c = _state.value.credentials
        if (c.libraryUser.isBlank() || c.libraryPassword.isBlank()) {
            libraryFeedback.show(ActionFeedback.UNAVAILABLE)
            return
        }
        syncLibrary(libraryFeedback.begin())
    }

    private fun loadCachedLibrary(silentOnAbsent: Boolean = false) {
        if (!repo.isReady()) return
        launchReplacing(::libraryLoadJob) {
            fetchLibraryCache(fromSync = false, silentOnAbsent = silentOnAbsent)
        }
    }

    private suspend fun fetchLibraryCache(
        fromSync: Boolean,
        silentOnAbsent: Boolean,
    ): Boolean {
        val seq = ++libraryCacheSeq
        if (!repo.isReady()) return false
        _state.update { it.copy(libraryLoading = true) }
        val (loansRes, shelvesRes) = withContext(Dispatchers.IO) {
            repo.libraryLoans() to repo.libraryShelves()
        }
        if (seq != libraryCacheSeq) return false
        val loansView = loansRes.getOrNull()
        val shelvesView = shelvesRes.getOrNull()
        if (loansView != null && shelvesView != null) {
            val syncedAt = loansView.syncedAt.ifBlank { shelvesView.syncedAt }
            persistPrefs {
                preferences.libraryCacheJson = LibraryCache.encode(loansView.report, shelvesView.report, syncedAt)
            }
            _state.update { s ->
                if (seq != libraryCacheSeq) return@update s
                s.copy(
                    libraryLoans = loansView.report,
                    libraryShelves = shelvesView.report,
                    librarySyncedAt = syncedAt,
                    libraryStale = if (fromSync) false else s.libraryStale,
                    libraryLoading = false,
                    libraryError = null,
                )
            }
            return true
        }
        val ex = loansRes.exceptionOrNull() ?: shelvesRes.exceptionOrNull()
        _state.update { s ->
            if (seq != libraryCacheSeq) return@update s
            val code = (ex as? AppException)?.code
            val internalNotReady = !repo.isReady() && code == 2001
            val absent = code == 3001
            s.copy(
                libraryLoading = false,
                libraryError = when {
                    internalNotReady -> null
                    absent && silentOnAbsent && s.libraryLoans == null && s.libraryShelves == null -> null
                    else -> (ex as? AppException)?.displayMessage ?: "图书馆缓存读取失败"
                },
                libraryStale = if (fromSync && (s.libraryLoans != null || s.libraryShelves != null)) true else s.libraryStale,
            )
        }
        return false
    }

    private fun syncLibrary(feedbackId: Long? = null) = launchSingleFlight(::librarySyncJob) {
        try {
            _state.update { it.copy(librarySyncing = true) }
            val res = withContext(Dispatchers.IO) { repo.syncLibrary() }
            val attemptedAt = preferences.nowElapsed()
            lastLibrarySyncAt = attemptedAt
            persistPrefs { preferences.lastLibrarySyncAt = attemptedAt }

            res.fold(
                onSuccess = {
                    val refreshed = fetchLibraryCache(fromSync = true, silentOnAbsent = false)
                    feedbackId?.let {
                        libraryFeedback.complete(
                            it,
                            if (refreshed) ActionFeedback.SUCCESS else ActionFeedback.FAILURE,
                        )
                    }
                    _state.update { it.copy(librarySyncing = false) }
                },
                onFailure = { ex ->
                    feedbackId?.let { libraryFeedback.complete(it, actionFeedbackFor(ex)) }
                    _state.update { s ->
                        val hasCache = s.libraryLoans != null || s.libraryShelves != null
                        s.copy(
                            librarySyncing = false,
                            libraryStale = hasCache,
                            libraryError = if (!hasCache) {
                                (ex as? AppException)?.displayMessage ?: "图书馆同步失败"
                            } else {
                                s.libraryError
                            },
                        )
                    }
                    if (feedbackId != null || (_state.value.libraryLoans == null && _state.value.libraryShelves == null)) {
                        pushError(ex)
                    }
                },
            )
        } finally {
            _state.update { s ->
                if (s.librarySyncing || s.libraryLoading) {
                    s.copy(librarySyncing = false, libraryLoading = false)
                } else {
                    s
                }
            }
        }
    }

    private fun runLibraryWriteAction(
        onDone: (() -> Unit)? = null,
        block: () -> Result<com.github.echoping07.kemaolife.data.LibraryActionResult>,
    ) {
        val c = _state.value.credentials
        if (c.libraryUser.isBlank() || c.libraryPassword.isBlank()) {
            _state.update { it.copy(error = "请先在「设置 → 图书馆」配置账号与密码") }
            return
        }
        if (!repo.isReady()) return
        launchSingleFlight(::libraryActionJob) {
            try {
                _state.update { it.copy(libraryActing = true) }
                val res = withContext(Dispatchers.IO) { block() }
                res.fold(
                    onSuccess = { actionRes ->
                        fetchLibraryCache(fromSync = true, silentOnAbsent = true)
                        _state.update {
                            it.copy(
                                libraryActing = false,
                                error = actionRes.message.ifBlank { "操作成功" },
                            )
                        }
                        onDone?.invoke()
                    },
                    onFailure = { ex ->
                        _state.update { it.copy(libraryActing = false) }
                        pushError(ex)
                    },
                )
            } finally {
                _state.update { s -> if (s.libraryActing) s.copy(libraryActing = false) else s }
            }
        }
    }

    fun renewLibraryLoan(renewRefcode: String) =
        runLibraryWriteAction { repo.renewLibraryLoan(renewRefcode) }

    fun createLibraryShelf(name: String, remark: String, onDone: (() -> Unit)? = null) =
        runLibraryWriteAction(onDone = onDone) { repo.createLibraryShelf(name.trim(), remark.trim()) }

    fun updateLibraryShelf(shelfId: String, name: String, remark: String, onDone: (() -> Unit)? = null) =
        runLibraryWriteAction(onDone = onDone) { repo.updateLibraryShelf(shelfId, name.trim(), remark.trim()) }

    fun deleteLibraryShelf(shelfId: String, onDone: (() -> Unit)? = null) =
        runLibraryWriteAction(onDone = onDone) { repo.deleteLibraryShelf(shelfId) }

    fun addBookToLibraryShelf(shelfId: String, bookRefcode: String, onDone: (() -> Unit)? = null) =
        runLibraryWriteAction(onDone = onDone) { repo.addBookToLibraryShelf(shelfId, bookRefcode) }

    fun removeBookFromLibraryShelf(shelfId: String, itemId: String) =
        runLibraryWriteAction { repo.removeBookFromLibraryShelf(shelfId, itemId) }

    // ---- 课表 -------------------------------------------------------------

    /**
     * 读一次整周缓存并提交到 state（0 请求）。
     *
     * `fromSync=true` 表示这是「同步成功后的回读」：只有它才能把 weekStale 清成 false，
     * 且只有回读成功才提交数据时间；回读失败保留旧数据与旧数据时间并置离线标记，
     * 避免「同步写盘成功但界面还是旧课表」被当成新数据（docs/android.md）。
     */
    private suspend fun fetchWeek(
        week: Int = 0,
        fromSync: Boolean = false,
    ): Boolean {
        val seq = ++weekSeq
        _state.update { it.copy(weekLoading = true) }
        val result = withContext(Dispatchers.IO) { repo.week(week) }
        val nextWeekView = result.getOrNull()?.takeIf { week == 0 && seq == weekSeq && it.schedule.week > 0 }
            ?.let { current ->
                withContext(Dispatchers.IO) { repo.week(current.schedule.week + 1).getOrNull() }
            }
        return result.fold(
            onSuccess = { view ->
                if (week == 0 && seq == weekSeq) {
                    // 只把「当周」写进首帧镜像：切周读到的是别的周次，
                    // 存进去会让下次冷启动先闪一帧过期周次。当周由 Go 的 week=0 判定，
                    // Kotlin 不自己算周（AGENTS A3）。
                    persistPrefs {
                        preferences.timetableCacheJson = TimetableCache.encode(view.schedule, view.syncedAt)
                        if (nextWeekView != null) {
                            preferences.widgetNextWeekCacheJson =
                                TimetableCache.encode(nextWeekView.schedule, nextWeekView.syncedAt)
                        }
                        WidgetUpdater.refreshTimetableWidgets(getApplication())
                    }
                }
                applyWeek(
                    schedule = view.schedule,
                    syncedAt = view.syncedAt,
                    fromSync = fromSync,
                    seq = seq,
                    viewLastWeek = view.lastWeek,
                    currentWeek = if (week == 0) view.schedule.week else null,
                )
                // 落页后补一格邻页：保证下一次拖动时邻居页已经有内容（docs/android.md tab1）。
                prefetchNeighborWeeks()
                seq == weekSeq
            },
            onFailure = { ex ->
                _state.update { s ->
                    if (seq != weekSeq) return@update s
                    // 门面未就绪是启动时序问题（自动查询已挂起补跑），不是课表数据错误；
                    // 不能让它变成课表位 / 更多页概览的文案。
                    val internalNotReady = !repo.isReady() && (ex as? AppException)?.code == 2001
                    s.copy(
                        weekLoading = false,
                        timetableError = if (internalNotReady) null
                        else (ex as? AppException)?.displayMessage ?: "课表读取失败",
                        // 同步成功但回读失败：旧课表不能冒充本次新数据。
                        weekStale = if (fromSync && s.week != null) true else s.weekStale,
                    )
                }
                false
            },
        )
    }

    /** 打开 App、切周、保存设置后的纯缓存读取；不覆写离线标记。 */
    fun loadCachedWeek(week: Int = 0) {
        viewModelScope.launch { fetchWeek(week) }
    }

    /**
     * 预取当前周两侧的整周数据（docs/android.md tab1 翻页）。
     *
     * 失败一律静默：预取只是为了让邻居页拖动时就有内容，
     * 失败了落页时还会再走一次 `CacheOnly` 读取，不得因此弹错误或清空当前页。
     */
    fun prefetchNeighborWeeks() {
        if (prefetchJob?.isActive == true) return
        val s = _state.value
        val current = s.week?.week ?: return
        val targets = WeekPager.neighbors(current, s.lastWeek).filter { it !in s.weekNeighbors }
        if (targets.isEmpty()) return
        launchSingleFlight(::prefetchJob) {
            val fetched = withContext(Dispatchers.IO) {
                coroutineScope {
                    targets.map { week ->
                        async {
                            // 预取同样只读缓存（0 请求），不触发任何联网动作。
                            repo.week(week).getOrNull()?.schedule?.let { week to it }
                        }
                    }.awaitAll()
                }
            }.filterNotNull().toMap()
            if (fetched.isEmpty()) return@launchSingleFlight
            // 仅以 AppState.weekNeighbors 为唯一真源，在 CAS 闭环内原子合并与裁剪。
            _state.update { state ->
                val anchor = state.week?.week ?: return@update state
                val merged = state.weekNeighbors + fetched
                val keep = WeekPager.retained(merged.keys, anchor)
                state.copy(weekNeighbors = merged.filterKeys { it in keep })
            }
        }
    }

    /** 联网同步一次课表；成功后回读缓存覆盖界面。不做间隔判断。 */
    internal fun syncTimetable(feedbackId: Long? = null) = launchSingleFlight(::syncJob) {
        try {
            _state.update { it.copy(timetableSyncing = true) }
            val result = withContext(Dispatchers.IO) { repo.sync() }
            val attemptedAt = preferences.nowElapsed()
            lastTimetableSyncAt = attemptedAt
            persistPrefs { preferences.lastTimetableSyncAt = attemptedAt }

            result.fold(
                onSuccess = {
                    // 用户在同步期间切了周也不跳过刷新：否则刚同步成功却不更新界面；
                    // 回读当前用户正在看的那一周，并用 generation 防止旧结果覆盖新选择。
                    val desired = _state.value.week?.week ?: 0
                    val refreshed = fetchWeek(desired, fromSync = true)
                    feedbackId?.let {
                        timetableFeedback.complete(
                            it,
                            if (refreshed) ActionFeedback.SUCCESS else ActionFeedback.FAILURE,
                        )
                    }
                    _state.update { it.copy(timetableSyncing = false) }
                },
                onFailure = { ex ->
                    feedbackId?.let { timetableFeedback.complete(it, actionFeedbackFor(ex)) }
                    _state.update { s ->
                        s.copy(
                            timetableSyncing = false,
                            // 只标离线，不弹错误、不清缓存、不改数据时间。
                            weekStale = s.week != null,
                        )
                    }
                    if (_state.value.week == null) pushError(ex)
                },
            )
        } finally {
            _state.update { s ->
                if (s.timetableSyncing || s.weekLoading) {
                    s.copy(timetableSyncing = false, weekLoading = false)
                } else {
                    s
                }
            }
        }
    }

    /** 按间隔决定要不要自动同步（切回课表 tab 等）。`force=true` 用于每次打开 App。 */
    fun maybeAutoSync(force: Boolean = false) {
        if (syncJob?.isActive == true) return
        if (!force && !preferences.isDue(lastTimetableSyncAt, _state.value.timetableInterval)) {
            return
        }
        val c = _state.value.credentials
        if (c.studentId.isBlank() || c.eduPassword.isBlank()) return
        syncTimetable()
    }

    /** 头部刷新按钮：手动动作，不受最小间隔约束。 */
    fun refreshWeek() {
        if (syncJob?.isActive == true) return
        val c = _state.value.credentials
        if (c.studentId.isBlank() || c.eduPassword.isBlank()) {
            timetableFeedback.show(ActionFeedback.UNAVAILABLE)
            return
        }
        syncTimetable(timetableFeedback.begin())
    }

    // ---- 导出 -------------------------------------------------------------

    /**
     * 导出整学期课表为 WakeUp 课程表 CSV（只读缓存，0 请求）。
     *
     * 为什么不在导出前顺手同步一次：导出是「把本机已有的课表带走」，
     * 用户要的是现在这份数据；顺带联网会让一次手动点按变成一次可能失败的请求，
     * 还要重新处理离线标记。数据时间随 [AppState.exportSheet] 一并展示，
     * 用户能自己看到这份 CSV 对应哪次同步（docs/android.md）。
     */
    fun exportTimetable() = launchSingleFlight(::exportJob) {
        _state.update { it.copy(exportLoading = true) }
        try {
            val optimizeLocation = _state.value.optimizeLocationExport
            val result = withContext(Dispatchers.IO) { repo.exportTimetable(optimizeLocation) }
            result.fold(
                onSuccess = { export ->
                    _state.update { it.copy(exportLoading = false, exportSheet = export) }
                },
                onFailure = { ex ->
                    _state.update { it.copy(exportLoading = false) }
                    pushError(ex)
                },
            )
        } finally {
            _state.update { s -> if (s.exportLoading) s.copy(exportLoading = false) else s }
        }
    }

    /** 用户保存完或关掉弹层：清掉手里的 CSV 正文，不长期驻留内存。 */
    fun closeExport() = _state.update { it.copy(exportSheet = null) }

    // ---- 电费 -------------------------------------------------------------

    /** 电费查询并渲染；不做间隔判断（手动刷新与「测试」都走这里）。 */
    private fun queryElectricity(feedbackId: Long? = null) = launchSingleFlight(::electricityJob) {
        try {
            _state.update { it.copy(electricityLoading = true) }
            val result = withContext(Dispatchers.IO) { repo.electricity() }
            val attemptedAt = preferences.nowElapsed()
            lastElectricityAt = attemptedAt
            persistPrefs { preferences.lastElectricityAt = attemptedAt }
            result.fold(
                onSuccess = { report ->
                    feedbackId?.let { electricityFeedback.complete(it, ActionFeedback.SUCCESS) }
                    _state.update {
                        it.copy(electricity = report, electricityLoading = false)
                    }
                    persistPrefs { preferences.electricityCacheJson = ElectricityCache.encode(report) }
                    maybeNotifyElectricityAlert(report)
                },
                onFailure = { ex ->
                    feedbackId?.let { electricityFeedback.complete(it, actionFeedbackFor(ex)) }
                    // 失败不清缓存：旧电费照常可看。
                    // 自动查询每次打开都会跑，失败文案不进全局 snackbar；
                    // 诊断走设置页电费「测试」弹窗与日志页（docs/android.md）。
                    _state.update { it.copy(electricityLoading = false) }
                },
            )
        } finally {
            _state.update { s -> if (s.electricityLoading) s.copy(electricityLoading = false) else s }
        }
    }

    /** 按间隔决定要不要自动查一次电费；`force=true` 用于每次打开 App。 */
    fun maybeAutoElectricity(force: Boolean = false) {
        if (electricityJob?.isActive == true) return
        if (!force && !preferences.isDue(lastElectricityAt, _state.value.electricityInterval)) {
            return
        }
        if (!_state.value.credentials.hasCompleteElectricityConfig) return
        queryElectricity()
    }

    fun refreshElectricity() {
        if (electricityJob?.isActive == true) return
        if (!_state.value.credentials.hasCompleteElectricityConfig) {
            electricityFeedback.show(ActionFeedback.UNAVAILABLE)
            return
        }
        queryElectricity(electricityFeedback.begin())
    }

    // ---- 校园网 -----------------------------------------------------------

    /** 「仅在 WiFi 下探测」打开时，非 WiFi 一律不发任何 `campusnet.*` 请求。 */
    private fun campusAllowed(): Boolean =
        !_state.value.campusWifiOnly || networkState.isOnWifi()

    private fun applyCampusOfflineSkipped() {
        campusJob?.cancel()
        campusActionJob?.cancel()
        _state.update { s ->
            s.copy(
                campus = CampusStatus(state = CampusState.OFFLINE, errorMsg = "", checkedAt = ""),
                campusSkipped = true,
                campusLoading = false,
                campusActing = null,
            )
        }
    }

    private fun applyCampusFailure(ex: Throwable, clearActing: Boolean = false) {
        val message = (ex as? AppException)?.displayMessage ?: "校园网判态失败"
        _state.update { s ->
            s.copy(
                // 探测失败归 offline（docs/contract.md §7.4），不留在「加载中…」。
                campus = CampusStatus(state = CampusState.OFFLINE, errorMsg = message, checkedAt = ""),
                campusSkipped = false,
                campusLoading = false,
                campusActing = if (clearActing) null else s.campusActing,
            )
        }
    }

    fun refreshCampusStatus(manual: Boolean = true) {
        if (!campusAllowed()) {
            applyCampusOfflineSkipped()
            if (manual) campusFeedback.show(ActionFeedback.UNAVAILABLE)
            return
        }
        val feedbackId = if (manual) campusFeedback.begin() else null
        launchReplacing(::campusJob) {
            try {
                _state.update { it.copy(campusLoading = true, campusSkipped = false) }
                val result = withContext(Dispatchers.IO) { repo.campusStatus() }
                result.fold(
                    onSuccess = { status ->
                        feedbackId?.let { campusFeedback.complete(it, ActionFeedback.SUCCESS) }
                        _state.update { it.copy(campus = status, campusLoading = false) }
                    },
                    onFailure = { ex ->
                        feedbackId?.let { campusFeedback.complete(it, actionFeedbackFor(ex)) }
                        applyCampusFailure(ex)
                        if (manual) pushError(ex)
                    },
                )
            } finally {
                _state.update { s -> if (s.campusLoading) s.copy(campusLoading = false) else s }
            }
        }
    }

    /** 手动登录 / 下线 / 重登；不再失败后复探（会绕过 WiFi 门控且多一次请求）。 */
    fun campusAction(action: CampusAction) {
        if (campusActionJob?.isActive == true) return
        val c = _state.value.credentials
        if (c.campusUser.isBlank() || c.campusPassword.isBlank() || !campusAllowed()) {
            if (!campusAllowed()) applyCampusOfflineSkipped()
            return
        }
        launchSingleFlight(::campusActionJob) {
            try {
                _state.update { it.copy(campusActing = action) }
                val result = withContext(Dispatchers.IO) {
                    when (action) {
                        CampusAction.LOGIN -> repo.campusLogin()
                        CampusAction.LOGOUT -> repo.campusLogout()
                        CampusAction.RELOGIN -> repo.campusRelogin()
                    }
                }
                result.fold(
                    onSuccess = { status ->
                        _state.update { it.copy(campus = status, campusActing = null) }
                    },
                    onFailure = { ex ->
                        pushError(ex)
                        applyCampusFailure(ex, clearActing = true)
                    },
                )
            } finally {
                _state.update { s ->
                    if (s.campusActing == action || s.campusLoading) {
                        s.copy(
                            campusActing = if (s.campusActing == action) null else s.campusActing,
                            campusLoading = false,
                        )
                    } else {
                        s
                    }
                }
            }
        }
    }

    fun setCampusWifiOnly(enabled: Boolean) {
        _state.update { it.copy(campusWifiOnly = enabled) }
        persistPrefs { preferences.campusWifiOnly = enabled }
        if (enabled && !networkState.isOnWifi()) {
            // 打开开关时立刻把残留的 online/unauth 置为 offline，动作按钮同时禁用。
            applyCampusOfflineSkipped()
        } else {
            refreshCampusStatus(manual = false)
        }
    }

    // ---- 请求记录（设置页「日志」） ---------------------------------------

    /** 首次进入日志页：读一次最近列表（0 请求，只读 Go 进程内存）。 */
    fun loadRequestLog() = launchSingleFlight(::requestLogJob) {
        val result = withContext(Dispatchers.IO) { repo.requestLog() }
        result.fold(
            onSuccess = { log ->
                // 轮询每 2s 一次：内容没变就不动 state，避免无意义的重组。
                if (_state.value.log != log) _state.update { it.copy(log = log) }
            },
            onFailure = { ex ->
                // 门面未就绪是启动时序问题，不弹错；下次进入页面会再读一次。
                if (!repo.isReady()) return@fold
                pushError(ex)
            },
        )
    }

    /**
     * 开关请求记录。
     *
     * 为什么要落盘后重新 `Init`：Go 侧记录器挂在会话的 HTTP 适配器上，
     * **真正的开关动作走 `log.enable`**（不需要重新 Init）；持久化只为了让冷启动后的
     * `Init` 带上 `requestLog`，把用户上次的选择恢复回来。
     */
    fun setRequestLog(enabled: Boolean) {
        // 先改本地状态：开关是即时动作，不能等网络 / JNI 回来再动。
        _state.update { it.copy(requestLogEnabled = enabled, log = null) }
        persistPrefs { preferences.requestLogEnabled = enabled }
        launchReplacing(::requestLogJob) {
            val result = withContext(Dispatchers.IO) { repo.setRequestLog(enabled) }
            result.fold(
                onSuccess = { log -> _state.update { it.copy(log = log) } },
                onFailure = { ex ->
                    // 回滚本地状态：没真的开起来就不能显示「已开启」。
                    _state.update { it.copy(requestLogEnabled = !enabled) }
                    persistPrefs { preferences.requestLogEnabled = !enabled }
                    if (!repo.isReady()) return@fold
                    pushError(ex)
                },
            )
        }
    }

    /** 点开某条日志：取完整记录（含原始标头与正文）。 */
    fun openRequestLog(seq: Long) {
        if (requestLogDetailJob?.isActive == true) return
        _state.update { it.copy(logDetail = null) }
        launchSingleFlight(::requestLogDetailJob) {
            val result = withContext(Dispatchers.IO) { repo.requestLogDetail(seq) }
            result.fold(
                onSuccess = { entry ->
                    _state.update { it.copy(logDetail = entry) }
                },
                onFailure = { ex ->
                    // 条目已被环形窗口丢弃时会回 2001：把列表刷一遍，弹窗不弹错。
                    pushError(ex)
                    loadRequestLog()
                },
            )
        }
    }

    fun closeRequestLog() {
        requestLogDetailJob?.cancel()
        _state.update { it.copy(logDetail = null) }
    }

    /** 离开日志页时释放内存中的列表与详情，并取消在途读取。 */
    fun clearRequestLogView() {
        requestLogJob?.cancel()
        requestLogJob = null
        requestLogDetailJob?.cancel()
        requestLogDetailJob = null
        _state.update { it.copy(log = null, logDetail = null) }
    }

    /** 清空记录：只清内容，不改开关。 */
    fun clearRequestLog() {
        if (requestLogJob?.isActive == true) return
        requestLogDetailJob?.cancel()
        _state.update { it.copy(logDetail = null) }
        launchSingleFlight(::requestLogJob) {
            val result = withContext(Dispatchers.IO) { repo.clearRequestLog() }
            result.fold(
                onSuccess = { log ->
                    _state.update { it.copy(log = log, logDetail = null) }
                },
                onFailure = { ex -> pushError(ex) },
            )
        }
    }

    /** 拉取进程内存中的全部请求详情（按 seq 升序），供日志页打包保存；不干扰列表轮询任务。 */
    internal suspend fun exportRequestLogs(): Result<RequestLogSnapshot> = withContext(Dispatchers.IO) {
        collectRequestLogSnapshot(
            listResult = repo.requestLog(),
            fetchDetail = repo::requestLogDetail,
        )
    }

    // ---- 测试（弹窗） -----------------------------------------------------

    private fun probeActive(id: Long, target: ProbeTarget, s: AppState): Boolean {
        val p = s.probe ?: return false
        return p.id == id && p.target == target
    }

    /** 跑一次功能域自检；用同一次请求的结果刷新 UI，不再二次联网。 */
    fun runProbe(target: ProbeTarget) {
        val id = ++probeSeq
        _state.update { it.copy(probe = ProbeState(id = id, target = target, running = true)) }
        launchReplacing(::probeJob) {
            try {
                if (target == ProbeTarget.CAMPUS && !campusAllowed()) {
                    val skipped = ProbeResult(
                        ok = false,
                        elapsedMs = 0L,
                        code = 0,
                        message = getApplication<Application>()
                            .getString(com.github.echoping07.kemaolife.R.string.probe_skipped_wifi),
                        detail = mapOf("state" to "offline"),
                    )
                    _state.update { s ->
                        if (!probeActive(id, target, s)) return@update s
                        s.copy(probe = ProbeState(id, target, running = false, result = skipped))
                    }
                    applyCampusOfflineSkipped()
                    return@launchReplacing
                }

                val result = withContext(Dispatchers.IO) {
                    when (target) {
                        ProbeTarget.TIMETABLE -> repo.testTimetable()
                        ProbeTarget.ELECTRICITY -> repo.testElectricity()
                        ProbeTarget.LIBRARY -> repo.testLibrary()
                        ProbeTarget.CAMPUS -> repo.testCampus()
                    }
                }
                result.fold(
                    onSuccess = { probe -> commitProbe(id, target, probe) },
                    onFailure = { ex ->
                        val failure = ProbeResult(
                            ok = false,
                            elapsedMs = 0L,
                            code = (ex as? AppException)?.code ?: 0,
                            message = (ex as? AppException)?.displayMessage ?: "测试失败",
                            detail = emptyMap(),
                        )
                        _state.update { s ->
                            if (!probeActive(id, target, s)) return@update s
                            s.copy(probe = ProbeState(id, target, running = false, result = failure))
                        }
                    },
                )
            } finally {
                _state.update { s ->
                    val p = s.probe
                    if (p != null && p.id == id && p.running) {
                        s.copy(probe = p.copy(running = false))
                    } else {
                        s
                    }
                }
            }
        }
    }

    private suspend fun commitProbe(id: Long, target: ProbeTarget, probe: ProbeResult) {
        if (!probeActive(id, target, _state.value)) return

        if (probe.ok) {
            when (target) {
                ProbeTarget.TIMETABLE -> {
                    val now = preferences.nowElapsed()
                    lastTimetableSyncAt = now
                    persistPrefs { preferences.lastTimetableSyncAt = now }
                }
                ProbeTarget.ELECTRICITY -> {
                    val now = preferences.nowElapsed()
                    lastElectricityAt = now
                    persistPrefs { preferences.lastElectricityAt = now }
                }
                ProbeTarget.LIBRARY -> Unit
                ProbeTarget.CAMPUS -> Unit
            }
        }
        _state.update { s ->
            if (!probeActive(id, target, s)) return@update s
            s.copy(probe = ProbeState(id, target, running = false, result = probe))
        }
        if (!probe.ok || !probeActive(id, target, _state.value)) return

        when (target) {
            ProbeTarget.TIMETABLE -> {
                // 测试已同步并写盘：回读缓存（0 请求）把界面更新成同一份数据。
                val desired = _state.value.week?.week ?: 0
                fetchWeek(desired, fromSync = true)
            }
            ProbeTarget.ELECTRICITY -> probe.report?.let { report ->
                if (!probeActive(id, target, _state.value)) return
                persistPrefs { preferences.electricityCacheJson = ElectricityCache.encode(report) }
                _state.update { s ->
                    if (!probeActive(id, target, s)) return@update s
                    s.copy(electricity = report)
                }
                maybeNotifyElectricityAlert(report)
            }
            ProbeTarget.LIBRARY -> Unit
            ProbeTarget.CAMPUS -> probe.campusStatus?.let { status ->
                _state.update { s ->
                    if (!probeActive(id, target, s)) return@update s
                    s.copy(campus = status, campusSkipped = false)
                }
            }
        }
    }

    fun closeProbe() {
        probeJob?.cancel()
        probeJob = null
        _state.update { it.copy(probe = null) }
    }

    // ---- 更新检测、通知与系统下载安装 -------------------------------------

    /** 开关「自动检查更新」（默认开启，docs/android.md §8）；打开时按冷却规则尝试检查一次。 */
    fun setAutoUpdateCheckEnabled(enabled: Boolean) {
        _state.update { it.copy(autoUpdateCheckEnabled = enabled) }
        persistPrefs { preferences.autoUpdateCheckEnabled = enabled }
        if (enabled) maybeAutoCheckUpdate()
    }

    /**
     * 前台打开时的静默更新检测：成功后冷却 24 小时，失败后短冷却 6 小时。
     * 不走 Go 门面、不弹错误、不阻塞首屏；发现新版本时投递一次独立渠道系统通知（同版本去重）。
     */
    fun maybeAutoCheckUpdate() {
        if (!_state.value.autoUpdateCheckEnabled) return
        val nowMs = System.currentTimeMillis()
        if (!UpdateCheck.isAutoCheckDue(lastUpdateCheckAtMs, lastUpdateCheckSucceeded, nowMs)) return
        launchSingleFlight(::autoUpdateCheckJob) {
            try {
                val info = withContext(Dispatchers.IO) { UpdateCheck.fetchLatestRelease() }
                val checkedAt = System.currentTimeMillis()
                lastUpdateCheckAtMs = checkedAt
                lastUpdateCheckSucceeded = true
                persistPrefs { preferences.recordUpdateCheck(checkedAt, succeeded = true) }
                handleReleaseInfo(info, notifyIfNew = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val checkedAt = System.currentTimeMillis()
                lastUpdateCheckAtMs = checkedAt
                lastUpdateCheckSucceeded = false
                persistPrefs { preferences.recordUpdateCheck(checkedAt, succeeded = false) }
            }
        }
    }

    /**
     * 打开更新弹层。
     *
     * - `useCacheFirst = false`（关于页手动点「检查更新」）：不受 24h / 6h 冷却限制，直接联网检查。
     * - `useCacheFirst = true`（点击新版本系统通知）：若已有更新缓存则秒开弹层并续接下载状态，无缓存时联网检查。
     */
    fun openUpdateCheck(useCacheFirst: Boolean = false) {
        val app = getApplication<Application>()
        UpdateNotifier.cancel(app)
        val id = ++updateSeq
        val currentVersion = BuildConfig.VERSION_NAME
        pendingInstallAfterPermission = false
        updateDownloadMonitorJob?.cancel()
        updateDownloadMonitorJob = null

        val cached = cachedUpdate
        val currentParsed = UpdateCheck.parseVersion(currentVersion)
        val cachedParsed = cached?.let { UpdateCheck.parseVersion(it.version) }
        if (useCacheFirst && cached != null && currentParsed != null && cachedParsed != null && cachedParsed > currentParsed) {
            updateCheckJob?.cancel()
            updateCheckJob = null
            _state.update {
                it.copy(
                    updateCheck = UpdateCheckState(
                        id = id,
                        currentVersion = currentVersion,
                        remoteVersion = cached.version,
                        status = UpdateCheckStatus.UPDATE_AVAILABLE,
                        releaseNotes = cached.notes,
                        matchedAbi = cached.abi,
                        assetFileName = cached.fileName,
                        assetDownloadUrl = cached.downloadUrl,
                        assetSizeBytes = cached.sizeBytes,
                    ),
                )
            }
            syncDownloadStateForSheet(id, cached.fileName, cached.sizeBytes)
            return
        }

        _state.update {
            it.copy(
                updateCheck = UpdateCheckState(
                    id = id,
                    currentVersion = currentVersion,
                    status = UpdateCheckStatus.RUNNING,
                ),
            )
        }
        launchReplacing(::updateCheckJob) {
            try {
                val info = withContext(Dispatchers.IO) { UpdateCheck.fetchLatestRelease() }
                val checkedAt = System.currentTimeMillis()
                lastUpdateCheckAtMs = checkedAt
                lastUpdateCheckSucceeded = true
                persistPrefs { preferences.recordUpdateCheck(checkedAt, succeeded = true) }

                val current = UpdateCheck.parseVersion(currentVersion)
                val cachedInfo = handleReleaseInfo(info, notifyIfNew = false)
                val status = when {
                    current == null -> UpdateCheckStatus.FAILED
                    info.version > current -> UpdateCheckStatus.UPDATE_AVAILABLE
                    else -> UpdateCheckStatus.UP_TO_DATE
                }
                _state.update { s ->
                    val sheet = s.updateCheck
                    if (sheet?.id != id) return@update s
                    s.copy(
                        updateCheck = sheet.copy(
                            remoteVersion = info.version.toString(),
                            status = status,
                            releaseNotes = if (status == UpdateCheckStatus.UPDATE_AVAILABLE) info.notes else "",
                            matchedAbi = cachedInfo?.abi,
                            assetFileName = cachedInfo?.fileName,
                            assetDownloadUrl = cachedInfo?.downloadUrl,
                            assetSizeBytes = cachedInfo?.sizeBytes ?: 0L,
                        ),
                    )
                }
                if (status == UpdateCheckStatus.UPDATE_AVAILABLE) {
                    syncDownloadStateForSheet(id, cachedInfo?.fileName, cachedInfo?.sizeBytes ?: 0L)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { s ->
                    val sheet = s.updateCheck
                    if (sheet?.id != id) return@update s
                    s.copy(updateCheck = sheet.copy(status = UpdateCheckStatus.FAILED))
                }
            }
        }
    }

    /** 统一消化远端 Release 结果：维护本地缓存、页面安静提示与去重系统通知。 */
    private fun handleReleaseInfo(
        info: UpdateCheck.ReleaseInfo,
        notifyIfNew: Boolean,
    ): UpdateCheck.CachedUpdate? {
        val app = getApplication<Application>()
        val current = UpdateCheck.parseVersion(BuildConfig.VERSION_NAME) ?: return null
        if (info.version <= current) {
            cachedUpdate = null
            activeUpdateDownloadId = -1L
            activeUpdateDownloadFileName = ""
            _state.update { it.copy(availableUpdateVersion = null) }
            persistPrefs {
                preferences.clearCachedUpdate()
                UpdateNotifier.cancel(app)
            }
            return null
        }

        val matchedAsset = UpdateCheck.selectAssetForAbis(info.assets, Build.SUPPORTED_ABIS.toList())
        val nextCache = UpdateCheck.CachedUpdate(
            version = info.version.toString(),
            notes = info.notes,
            abi = matchedAsset?.abi,
            fileName = matchedAsset?.fileName,
            downloadUrl = matchedAsset?.downloadUrl,
            sizeBytes = matchedAsset?.sizeBytes ?: 0L,
        )
        cachedUpdate = nextCache
        _state.update { it.copy(availableUpdateVersion = nextCache.version) }
        persistPrefs { preferences.cachedUpdateJson = nextCache.toJson() }

        if (notifyIfNew && lastNotifiedUpdateVersion != nextCache.version) {
            val posted = UpdateNotifier.post(app, nextCache.version, nextCache.notes)
            if (posted) {
                lastNotifiedUpdateVersion = nextCache.version
                persistPrefs { preferences.lastNotifiedUpdateVersion = nextCache.version }
            }
        }
        return nextCache
    }

    /** 检查当前版本安装包是否已在下载中或已完整落盘，同步回更新弹层。 */
    private fun syncDownloadStateForSheet(
        sheetId: Long,
        fileName: String?,
        expectedSizeBytes: Long,
    ) {
        if (fileName.isNullOrBlank()) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            val activeId = activeUpdateDownloadId
            val activeName = activeUpdateDownloadFileName
            if (activeId > 0L && activeName == fileName) {
                val snap = withContext(Dispatchers.IO) { UpdateDownloader.query(app, activeId) }
                when (snap.status) {
                    UpdateDownloader.Status.PENDING,
                    UpdateDownloader.Status.RUNNING,
                    UpdateDownloader.Status.PAUSED,
                    -> {
                        _state.update { s ->
                            val sheet = s.updateCheck
                            if (sheet?.id != sheetId) return@update s
                            s.copy(
                                updateCheck = sheet.copy(
                                    downloadPhase = UpdateDownloadPhase.DOWNLOADING,
                                    downloadedBytes = snap.downloadedBytes,
                                    totalBytes = if (snap.totalBytes > 0L) snap.totalBytes else sheet.assetSizeBytes,
                                    downloadId = activeId,
                                ),
                            )
                        }
                        monitorUpdateDownload(sheetId, activeId, fileName, expectedSizeBytes, autoInstallOnDone = false)
                        return@launch
                    }

                    UpdateDownloader.Status.SUCCESSFUL -> {
                        clearActiveDownloadTracking()
                    }

                    UpdateDownloader.Status.FAILED,
                    UpdateDownloader.Status.MISSING,
                    -> {
                        clearActiveDownloadTracking()
                    }
                }
            }

            val existing = withContext(Dispatchers.IO) {
                UpdateDownloader.findCompletedApk(app, fileName, expectedSizeBytes)
            }
            if (existing != null) {
                _state.update { s ->
                    val sheet = s.updateCheck
                    if (sheet?.id != sheetId) return@update s
                    s.copy(
                        updateCheck = sheet.copy(
                            downloadPhase = UpdateDownloadPhase.READY_TO_INSTALL,
                            downloadedBytes = existing.length(),
                            totalBytes = existing.length(),
                        ),
                    )
                }
            }
        }
    }

    /** 拉起系统 DownloadManager 下载本机架构对应的 APK；已完整落盘则直接进入安装流程。 */
    fun startUpdateDownload() {
        val sheet = _state.value.updateCheck ?: return
        val version = sheet.remoteVersion ?: return
        val fileName = sheet.assetFileName ?: return
        val url = sheet.assetDownloadUrl ?: return
        val sheetId = sheet.id
        val app = getApplication<Application>()

        viewModelScope.launch {
            if (activeUpdateDownloadId > 0L && activeUpdateDownloadFileName == fileName) {
                val snap = withContext(Dispatchers.IO) { UpdateDownloader.query(app, activeUpdateDownloadId) }
                if (
                    snap.status == UpdateDownloader.Status.PENDING ||
                    snap.status == UpdateDownloader.Status.RUNNING ||
                    snap.status == UpdateDownloader.Status.PAUSED
                ) {
                    monitorUpdateDownload(sheetId, activeUpdateDownloadId, fileName, sheet.assetSizeBytes, autoInstallOnDone = true)
                    return@launch
                }
            }

            val readyFile = withContext(Dispatchers.IO) {
                UpdateDownloader.findCompletedApk(app, fileName, sheet.assetSizeBytes)
            }
            if (readyFile != null) {
                installDownloadedUpdate()
                return@launch
            }

            val enqueuedId = withContext(Dispatchers.IO) {
                UpdateDownloader.enqueue(app, version, fileName, url)
            }
            if (enqueuedId == null) {
                _state.update { s ->
                    val cur = s.updateCheck
                    if (cur?.id != sheetId) return@update s
                    s.copy(updateCheck = cur.copy(downloadPhase = UpdateDownloadPhase.FAILED))
                }
                return@launch
            }

            activeUpdateDownloadId = enqueuedId
            activeUpdateDownloadFileName = fileName
            persistPrefs { preferences.setActiveUpdateDownload(enqueuedId, fileName) }

            _state.update { s ->
                val cur = s.updateCheck
                if (cur?.id != sheetId) return@update s
                s.copy(
                    updateCheck = cur.copy(
                        downloadPhase = UpdateDownloadPhase.DOWNLOADING,
                        downloadedBytes = 0L,
                        totalBytes = cur.assetSizeBytes,
                        downloadId = enqueuedId,
                    ),
                )
            }
            monitorUpdateDownload(sheetId, enqueuedId, fileName, sheet.assetSizeBytes, autoInstallOnDone = true)
        }
    }

    /** 仅在更新弹层打开期间轮询 DownloadManager 进度，弹层关闭即停，不常驻后台。 */
    private fun monitorUpdateDownload(
        sheetId: Long,
        downloadId: Long,
        fileName: String,
        expectedSizeBytes: Long,
        autoInstallOnDone: Boolean,
    ) {
        val app = getApplication<Application>()
        launchReplacing(::updateDownloadMonitorJob) {
            while (isActive) {
                if (_state.value.updateCheck?.id != sheetId) break
                val snap = withContext(Dispatchers.IO) { UpdateDownloader.query(app, downloadId) }
                when (snap.status) {
                    UpdateDownloader.Status.PENDING,
                    UpdateDownloader.Status.RUNNING,
                    UpdateDownloader.Status.PAUSED,
                    -> {
                        _state.update { s ->
                            val cur = s.updateCheck
                            if (cur?.id != sheetId) return@update s
                            s.copy(
                                updateCheck = cur.copy(
                                    downloadPhase = UpdateDownloadPhase.DOWNLOADING,
                                    downloadedBytes = snap.downloadedBytes,
                                    totalBytes = if (snap.totalBytes > 0L) snap.totalBytes else cur.assetSizeBytes,
                                    downloadId = downloadId,
                                ),
                            )
                        }
                    }

                    UpdateDownloader.Status.SUCCESSFUL -> {
                        clearActiveDownloadTracking()
                        val file = withContext(Dispatchers.IO) {
                            UpdateDownloader.findCompletedApk(app, fileName, expectedSizeBytes)
                        }
                        if (file == null) {
                            _state.update { s ->
                                val cur = s.updateCheck
                                if (cur?.id != sheetId) return@update s
                                s.copy(updateCheck = cur.copy(downloadPhase = UpdateDownloadPhase.FAILED))
                            }
                            break
                        }
                        val canInstall = UpdateDownloader.canRequestPackageInstalls(app)
                        _state.update { s ->
                            val cur = s.updateCheck
                            if (cur?.id != sheetId) return@update s
                            s.copy(
                                updateCheck = cur.copy(
                                    downloadPhase = if (canInstall) {
                                        UpdateDownloadPhase.READY_TO_INSTALL
                                    } else {
                                        UpdateDownloadPhase.NEED_INSTALL_PERMISSION
                                    },
                                    downloadedBytes = file.length(),
                                    totalBytes = file.length(),
                                ),
                            )
                        }
                        if (autoInstallOnDone && canInstall) {
                            UpdateDownloader.launchInstaller(app, file)
                        }
                        break
                    }

                    UpdateDownloader.Status.FAILED,
                    UpdateDownloader.Status.MISSING,
                    -> {
                        clearActiveDownloadTracking()
                        _state.update { s ->
                            val cur = s.updateCheck
                            if (cur?.id != sheetId) return@update s
                            s.copy(updateCheck = cur.copy(downloadPhase = UpdateDownloadPhase.FAILED))
                        }
                        break
                    }
                }
                delay(500L)
            }
        }
    }

    /** 调起系统包安装器；Android 8+ 缺少「安装未知应用」权限时先跳转系统授权页。 */
    fun installDownloadedUpdate() {
        val sheet = _state.value.updateCheck ?: return
        val fileName = sheet.assetFileName ?: return
        val sheetId = sheet.id
        val app = getApplication<Application>()

        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                UpdateDownloader.findCompletedApk(app, fileName, sheet.assetSizeBytes)
            }
            if (file == null) {
                _state.update { s ->
                    val cur = s.updateCheck
                    if (cur?.id != sheetId) return@update s
                    s.copy(updateCheck = cur.copy(downloadPhase = UpdateDownloadPhase.IDLE))
                }
                return@launch
            }
            if (!UpdateDownloader.canRequestPackageInstalls(app)) {
                pendingInstallAfterPermission = true
                _state.update { s ->
                    val cur = s.updateCheck
                    if (cur?.id != sheetId) return@update s
                    s.copy(updateCheck = cur.copy(downloadPhase = UpdateDownloadPhase.NEED_INSTALL_PERMISSION))
                }
                UpdateDownloader.openUnknownSourcesSettings(app)
                return@launch
            }

            pendingInstallAfterPermission = false
            _state.update { s ->
                val cur = s.updateCheck
                if (cur?.id != sheetId) return@update s
                s.copy(updateCheck = cur.copy(downloadPhase = UpdateDownloadPhase.READY_TO_INSTALL))
            }
            val launched = UpdateDownloader.launchInstaller(app, file)
            if (!launched) {
                _state.update { s ->
                    val cur = s.updateCheck
                    if (cur?.id != sheetId) return@update s
                    s.copy(updateCheck = cur.copy(downloadPhase = UpdateDownloadPhase.FAILED))
                }
            }
        }
    }

    /** 从系统「安装未知应用」设置页返回前台时，如已授权则自动继续拉起安装器。 */
    fun onActivityResumedForUpdate() {
        val sheet = _state.value.updateCheck ?: return
        val app = getApplication<Application>()
        if (pendingInstallAfterPermission && UpdateDownloader.canRequestPackageInstalls(app)) {
            pendingInstallAfterPermission = false
            installDownloadedUpdate()
        } else if (sheet.downloadPhase == UpdateDownloadPhase.NEED_INSTALL_PERMISSION && UpdateDownloader.canRequestPackageInstalls(app)) {
            _state.update { s ->
                val cur = s.updateCheck
                if (cur?.id != sheet.id) return@update s
                s.copy(updateCheck = cur.copy(downloadPhase = UpdateDownloadPhase.READY_TO_INSTALL))
            }
        }
    }

    private fun clearActiveDownloadTracking() {
        activeUpdateDownloadId = -1L
        activeUpdateDownloadFileName = ""
        persistPrefs { preferences.setActiveUpdateDownload(-1L, "") }
    }

    fun closeUpdateCheck() {
        updateCheckJob?.cancel()
        updateCheckJob = null
        updateDownloadMonitorJob?.cancel()
        updateDownloadMonitorJob = null
        pendingInstallAfterPermission = false
        _state.update { it.copy(updateCheck = null) }
    }

    // ---- 设置 -------------------------------------------------------------

    /**
     * 增量保存凭据：设置页只提交本域字段，由 ViewModel 基于最新 state 合并，
     * 避免三个表单各自捕获旧 `state.credentials` 互相覆盖。Mutex 串行化 Init。
     */
    fun updateCredentials(change: (Credentials) -> Credentials) {
        viewModelScope.launch {
            saveMutex.withLock {
                val previous = _state.value.credentials
                val next = change(previous)
                val merged = withContext(Dispatchers.IO) { store.save(next, previous) }

                // 教务身份变更：清掉旧账号课表 / 成绩 / 空教室 / 十项全能缓存与 Go 快照（含 qydkcz 会话）。
                val eduIdentityChanged = merged.studentId != previous.studentId ||
                    merged.eduPassword != previous.eduPassword
                // 电费配置变更：切换楼栋、继承开关、电费学号 / 密码、房间号、微信电费凭证或学校代码时清空本地电费缓存。
                val electricityCacheChanged =
                    merged.normalizedElectricityProvider != previous.normalizedElectricityProvider ||
                    merged.electricityInheritEducation != previous.electricityInheritEducation ||
                    merged.electricityAccount != previous.electricityAccount ||
                    merged.electricityEffectivePassword != previous.electricityEffectivePassword ||
                    merged.electricityRoom != previous.electricityRoom ||
                    merged.electricityWechatId != previous.electricityWechatId ||
                    merged.customerCode != previous.customerCode
                // 变更电费账号 / 密码 / 楼栋 / 房间号 / 微信凭证时重置 qydkcz 网关会话与密文缓存（docs/contract.md §6.2）。
                val resetElectricitySession =
                    merged.normalizedElectricityProvider != previous.normalizedElectricityProvider ||
                    merged.electricityInheritEducation != previous.electricityInheritEducation ||
                    merged.electricityAccount != previous.electricityAccount ||
                    merged.electricityEffectivePassword != previous.electricityEffectivePassword ||
                    merged.electricityRoom != previous.electricityRoom ||
                    merged.electricityWechatId != previous.electricityWechatId
                // 切到 7–10 栋时若原为「按预计可用天数」提醒，自动回落为「按余额阈值」。
                val fallbackAlertModeToBalance = merged.isQydkcz &&
                    _state.value.electricityAlertMode == AppPreferences.ALERT_MODE_DAYS

                if (eduIdentityChanged) {
                    ++weekSeq
                    ++gradesSeq
                    ++classroomBuildingsSeq
                    ++classroomQuerySeq
                    ++tenSkillsSeq
                    prefetchJob?.cancel()
                    prefetchJob = null
                    gradesSyncJob?.cancel()
                    gradesSyncJob = null
                    gradesLoadJob?.cancel()
                    gradesLoadJob = null
                    classroomMetaJob?.cancel()
                    classroomMetaJob = null
                    classroomBuildingsJob?.cancel()
                    classroomBuildingsJob = null
                    classroomQueryJob?.cancel()
                    classroomQueryJob = null
                    tenSkillsSyncJob?.cancel()
                    tenSkillsSyncJob = null
                    tenSkillsLoadJob?.cancel()
                    tenSkillsLoadJob = null
                    classroomDraftInitialized = false
                    lastGradesSyncAt = 0L
                    lastTenSkillsSyncAt = 0L
                    _state.update {
                        it.copy(
                            week = null,
                            currentWeek = null,
                            lastWeek = 0,
                            weekNeighbors = emptyMap(),
                            todayDay = null,
                            weekStale = false,
                            weekSyncedAt = "",
                            timetableError = null,
                            grades = null,
                            gradesSyncedAt = "",
                            gradesStale = false,
                            gradesSyncing = false,
                            gradesLoading = false,
                            gradesError = null,
                            gradesTerm = "",
                            gradesPassFilter = GradePassFilter.ALL,
                            classroomMeta = null,
                            classroomBuildings = emptyList(),
                            classroomKeyword = "",
                            classroomReport = null,
                            classroomMetaLoading = false,
                            classroomBuildingsLoading = false,
                            classroomLoading = false,
                            classroomError = null,
                            tenSkills = null,
                            tenSkillsSyncedAt = "",
                            tenSkillsStale = false,
                            tenSkillsSyncing = false,
                            tenSkillsLoading = false,
                            tenSkillsError = null,
                            tenSkillsModuleFilter = "",
                            tenSkillsKindFilter = TenSkillsKindFilter.ALL,
                        )
                    }
                    withPrefsIO {
                        preferences.clearTimetableCache()
                        preferences.clearGradesCache()
                        preferences.clearTenSkillsCache()
                        WidgetUpdater.refreshTimetableWidgets(getApplication())
                    }
                }
                if (electricityCacheChanged || eduIdentityChanged) {
                    electricityJob?.cancel()
                    electricityJob = null
                    lastElectricityAt = 0L
                    _state.update {
                        it.copy(
                            electricity = null,
                            electricityLoading = false,
                            electricityAlertMode = if (fallbackAlertModeToBalance) {
                                AppPreferences.ALERT_MODE_BALANCE
                            } else {
                                it.electricityAlertMode
                            },
                        )
                    }
                    withPrefsIO {
                        preferences.clearElectricityCache()
                        preferences.clearElectricityAlertState()
                        if (fallbackAlertModeToBalance) {
                            preferences.electricityAlertMode = AppPreferences.ALERT_MODE_BALANCE
                        }
                    }
                } else if (fallbackAlertModeToBalance) {
                    _state.update { it.copy(electricityAlertMode = AppPreferences.ALERT_MODE_BALANCE) }
                    withPrefsIO {
                        preferences.electricityAlertMode = AppPreferences.ALERT_MODE_BALANCE
                        preferences.clearElectricityAlertState()
                    }
                }

                // 图书馆身份独立解耦：换图书馆账号或清空时清图书馆缓存与快照；仅改密码时清图书馆会话。
                val libraryIdentityChanged = merged.libraryUser != previous.libraryUser ||
                    (merged.libraryUser.isBlank() && previous.libraryPassword.isNotBlank())
                val libraryPasswordOnlyChanged = !libraryIdentityChanged &&
                    merged.libraryPassword != previous.libraryPassword
                if (libraryIdentityChanged) {
                    ++libraryCacheSeq
                    librarySyncJob?.cancel()
                    librarySyncJob = null
                    libraryLoadJob?.cancel()
                    libraryLoadJob = null
                    libraryActionJob?.cancel()
                    libraryActionJob = null
                    lastLibrarySyncAt = 0L
                    _state.update {
                        it.copy(
                            libraryLoans = null,
                            libraryShelves = null,
                            librarySyncedAt = "",
                            libraryStale = false,
                            librarySyncing = false,
                            libraryLoading = false,
                            libraryActing = false,
                            libraryError = null,
                        )
                    }
                    withPrefsIO {
                        preferences.clearLibraryCache()
                    }
                }

                val requestLogEnabled = _state.value.requestLogEnabled
                val env = withContext(Dispatchers.IO) {
                    repo.init(
                        merged,
                        resetSnapshot = eduIdentityChanged,
                        requestLog = requestLogEnabled,
                        resetElectricitySession = resetElectricitySession,
                        resetLibrarySnapshot = libraryIdentityChanged,
                        resetLibrarySession = libraryPasswordOnlyChanged,
                    )
                }
                _state.update {
                    it.copy(
                        credentials = merged,
                        bridgeReady = repo.isReady(),
                        bridgeError = repo.readyError(),
                        settingsSaved = env.ok,
                    )
                }
                if (!env.ok) {
                    pushError(AppException(env.error))
                    return@withLock
                }

                // 冷启动 Init 失败时挂起的那一轮打开，在设置页保存成功后补跑。
                replayPendingOpen()
                replayPendingGradesOpen()
                replayPendingClassroomOpen()
                replayPendingTenSkillsOpen()
                replayPendingLibraryOpen()
                if (eduIdentityChanged || _state.value.week == null) {
                    fetchWeek(_state.value.week?.week ?: 0)
                    maybeAutoSync(force = true)
                }
                if (electricityCacheChanged || eduIdentityChanged || _state.value.electricity == null) {
                    maybeAutoElectricity(force = true)
                }
            }
        }
    }

    fun setLibraryInterval(minutes: Int) {
        val clamped = AppPreferences.clamped(minutes, AppPreferences.MIN_LIBRARY_INTERVAL)
        _state.update { it.copy(libraryInterval = clamped) }
        persistPrefs { preferences.libraryIntervalMinutes = clamped }
    }

    fun setTimetableInterval(minutes: Int) {
        val clamped = AppPreferences.clamped(minutes, AppPreferences.MIN_TIMETABLE_INTERVAL)
        _state.update { it.copy(timetableInterval = clamped) }
        persistPrefs { preferences.timetableIntervalMinutes = clamped }
    }

    fun setOptimizeLocationDisplay(enabled: Boolean) {
        _state.update { it.copy(optimizeLocationDisplay = enabled) }
        persistPrefs {
            preferences.optimizeLocationDisplay = enabled
            WidgetUpdater.refreshTimetableWidgets(getApplication())
        }
    }

    fun setPrefixLocationAt(enabled: Boolean) {
        _state.update { it.copy(prefixLocationAt = enabled) }
        persistPrefs {
            preferences.prefixLocationAt = enabled
            WidgetUpdater.refreshTimetableWidgets(getApplication())
        }
    }

    fun setHideTimetableOverflow(enabled: Boolean) {
        _state.update { it.copy(hideTimetableOverflow = enabled) }
        persistPrefs { preferences.hideTimetableOverflow = enabled }
    }

    fun setOptimizeLocationExport(enabled: Boolean) {
        _state.update { it.copy(optimizeLocationExport = enabled) }
        persistPrefs { preferences.optimizeLocationExport = enabled }
    }

    fun setElectricityInterval(minutes: Int) {
        val clamped = AppPreferences.clamped(minutes, AppPreferences.MIN_ELECTRICITY_INTERVAL)
        _state.update { it.copy(electricityInterval = clamped) }
        persistPrefs { preferences.electricityIntervalMinutes = clamped }
    }

    fun setElectricityAlertEnabled(enabled: Boolean) {
        val changed = _state.value.electricityAlertEnabled != enabled
        _state.update { it.copy(electricityAlertEnabled = enabled) }
        persistPrefs {
            preferences.electricityAlertEnabled = enabled
            if (changed) preferences.clearElectricityAlertState()
        }
    }

    fun setElectricityAlertMode(mode: String) {
        val rawNormalized = AppPreferences.normalizeAlertMode(mode)
        val normalized = if (_state.value.credentials.isQydkcz) {
            AppPreferences.ALERT_MODE_BALANCE
        } else {
            rawNormalized
        }
        val changed = _state.value.electricityAlertMode != normalized
        _state.update { it.copy(electricityAlertMode = normalized) }
        persistPrefs {
            preferences.electricityAlertMode = normalized
            if (changed) preferences.clearElectricityAlertState()
        }
    }

    fun setElectricityAlertThresholds(balanceThreshold: Double, daysThreshold: Int) {
        val nextBalance = AppPreferences.clampedBalanceThreshold(balanceThreshold)
        val nextDays = AppPreferences.clampedDaysThreshold(daysThreshold)
        _state.update {
            it.copy(
                electricityBalanceThreshold = nextBalance,
                electricityDaysThreshold = nextDays,
            )
        }
        persistPrefs { preferences.setElectricityAlertThresholds(nextBalance, nextDays) }
    }

    fun shouldRequestNotificationPermissionOnLaunch(): Boolean = !notificationPermissionAsked

    fun markNotificationPermissionAsked() {
        notificationPermissionAsked = true
        persistPrefs { preferences.notificationPermissionAsked = true }
    }

    /** 系统通知权限刚被授予时，如已有电费结果则立即纯本地评估一次（0 请求）。 */
    fun onNotificationPermissionGranted() {
        val report = _state.value.electricity ?: return
        viewModelScope.launch { maybeNotifyElectricityAlert(report) }
    }

    /**
     * 经门面 `electricity.alert` 评估是否低于设定阈值并投递系统通知（0 请求）。
     *
     * 业务判定全在 Go `core/alert.Evaluate`（AGENTS A3）。系统未授通知权限时
     * 直接返回、不置位去重标记，避免用户后来开启权限却漏收提醒；评估异常静默忽略，
     * 绝不干扰电费正常展示。
     */
    private suspend fun maybeNotifyElectricityAlert(report: ElectricityReport) {
        val s = _state.value
        if (!s.electricityAlertEnabled || !repo.isReady()) return
        val app = getApplication<Application>()
        if (!ElectricityNotifier.hasPermission(app)) return

        val prevState = withPrefsIO { preferences.electricityAlertState }
        // 7–10 栋无预计可用天数：强制按剩余电量阈值评估，避免旧「按天数」偏好导致漏提醒。
        val effectiveMode = if (report.status.isQydkcz) {
            AppPreferences.ALERT_MODE_BALANCE
        } else {
            s.electricityAlertMode
        }
        val result = withContext(Dispatchers.IO) {
            repo.evaluateElectricityAlert(
                status = report.status,
                mode = effectiveMode,
                balanceThreshold = s.electricityBalanceThreshold,
                daysThreshold = s.electricityDaysThreshold,
                prevState = prevState,
            )
        }
        val decision = result.getOrNull() ?: return
        if (decision.notify) {
            val posted = ElectricityNotifier.post(app, decision.title, decision.body)
            if (posted) {
                withPrefsIO { preferences.electricityAlertState = decision.state }
            }
        } else if (decision.state != prevState) {
            // 充值回升 / 切换通道产生的重置必须落盘，下次跌破阈值才能重新提醒。
            withPrefsIO { preferences.electricityAlertState = decision.state }
        }
    }

    private fun updateThemeSettings(transform: (ThemeSettings) -> ThemeSettings) {
        val updated = _themeSettings.updateAndGet(transform)
        _state.update { it.copy(theme = updated) }
        themePreferences.save(updated)
    }

    fun setThemeColor(value: String) {
        val normalized = normalizeThemeColor(value)
        updateThemeSettings { it.copy(themeColor = normalized) }
    }

    /** 保存并启用自定义主题色；若当前开启了莫奈取色，按需一并关闭以便立即生效。 */
    fun setCustomThemeColor(argb: Int, disableDynamicColor: Boolean = false) {
        val normalized = normalizeCustomThemeColor(argb)
        updateThemeSettings {
            it.copy(
                themeColor = THEME_COLOR_CUSTOM,
                customThemeColor = normalized,
                dynamicColor = if (disableDynamicColor) false else it.dynamicColor,
            )
        }
    }

    fun setThemeMode(value: String) {
        val normalized = normalizeThemeMode(value)
        updateThemeSettings { it.copy(themeMode = normalized) }
    }

    fun setDynamicColor(value: Boolean) = updateThemeSettings { it.copy(dynamicColor = value) }

    fun setAmoled(value: Boolean) = updateThemeSettings { it.copy(amoled = value) }

    fun setUiStyle(value: UiStyle) = updateThemeSettings { it.copy(uiStyle = value) }

    fun setPaletteStyle(value: ThemePaletteStyle) = updateThemeSettings { it.copy(paletteStyle = value) }

    fun setFloatingBottomBar(value: Boolean) = updateThemeSettings { it.copy(floatingBottomBar = value) }

    fun setMiuixBlurEnabled(value: Boolean) = updateThemeSettings { it.copy(miuixBlurEnabled = value) }

    fun setShowBottomBarLabels(value: Boolean) = updateThemeSettings { it.copy(showBottomBarLabels = value) }

    fun setPredictiveBackEnabled(value: Boolean) = updateThemeSettings { it.copy(predictiveBackEnabled = value) }

    fun consumeSettingsSaved() = _state.update { it.copy(settingsSaved = false) }

    fun consumeError() = _state.update { it.copy(error = null) }

    private fun applyWeek(
        schedule: WeekSchedule,
        syncedAt: String,
        fromSync: Boolean,
        seq: Long,
        viewLastWeek: Int = 0,
        currentWeek: Int? = null,
    ) {
        _state.update { s ->
            if (seq != weekSeq) return@update s
            // 翻页容器的邻周缓存：当前周一定要在，否则滑回来会闪一下空白。
            val merged = s.weekNeighbors + (schedule.week to schedule)
            val keepWeeks = WeekPager.retained(merged.keys, schedule.week)
            s.copy(
                week = schedule,
                currentWeek = currentWeek ?: s.currentWeek,
                weekNeighbors = merged.filterKeys { it in keepWeeks },
                // 可选 lastWeek：0 = 未知，翻页容器此时不拦截翻页（docs/contract.md §7.1）。
                lastWeek = if (viewLastWeek > 0) viewLastWeek else s.lastWeek,
                todayDay = schedule.days.firstOrNull { it.date == s.todayDate } ?: s.todayDay,
                // 纯读缓存不碰离线标记；只有「同步 + 回读」这个事务成功才清成 false。
                weekStale = if (fromSync) false else s.weekStale,
                weekSyncedAt = syncedAt,
                weekLoading = false,
                timetableError = null,
            )
        }
    }

    // --- NFC 碰一碰标签（纯呈现层本机数据，独立于教务/图书馆账号，换号不清空） ---

    internal fun addNfcTag(
        name: String,
        parsed: ParsedNfcTag,
        iconKey: NfcIconKey,
    ): NfcTagRecord {
        val trimmedName = name.trim().take(40)
        val gradient = NfcIconCatalog.generateRandomGradient(
            existingStartColors = _nfcTags.value.map { it.shortcutColorStart },
        )
        val record = NfcTagRecord(
            id = UUID.randomUUID().toString(),
            name = trimmedName,
            uri = parsed.uri,
            aarPackage = parsed.aarPackage,
            mimeType = parsed.mimeType,
            rawNdefBase64 = parsed.rawNdefBase64,
            iconKey = iconKey,
            shortcutColorStart = gradient.startColor,
            shortcutColorEnd = gradient.endColor,
            createdAtMs = System.currentTimeMillis(),
        )
        val updated = _nfcTags.updateAndGet { it + record }
        persistNfcTags(updated)
        return record
    }

    internal fun updateNfcTag(
        id: String,
        name: String,
        iconKey: NfcIconKey,
        shortcutColorStart: Int,
        shortcutColorEnd: Int,
    ): NfcTagRecord? {
        val trimmedName = name.trim().take(40)
        if (trimmedName.isEmpty()) return null
        var updatedRecord: NfcTagRecord? = null
        val updated = _nfcTags.updateAndGet { list ->
            list.map { item ->
                if (item.id == id) {
                    item.copy(
                        name = trimmedName,
                        iconKey = iconKey,
                        shortcutColorStart = shortcutColorStart,
                        shortcutColorEnd = shortcutColorEnd,
                    ).also { updatedRecord = it }
                } else {
                    item
                }
            }
        }
        val target = updatedRecord ?: return null
        persistNfcTags(updated)
        updateNfcShortcut(getApplication(), target)
        return target
    }

    internal fun deleteNfcTag(id: String) {
        val updated = _nfcTags.updateAndGet { list -> list.filterNot { it.id == id } }
        persistNfcTags(updated)
        disableNfcShortcut(getApplication(), id)
    }

    private fun persistNfcTags(snapshot: List<NfcTagRecord>) {
        viewModelScope.launch(Dispatchers.IO) {
            nfcMutex.withLock {
                nfcTagStore.saveAll(snapshot)
            }
        }
    }

    private fun pushError(t: Throwable) {
        // 门面未就绪是启动时序问题，不是用户能处理的操作失败；自动查询已改为
        // 挂起补跑，这一层只是兜底，避免再把「桥接尚未初始化」弹成 snackbar。
        if (t is AppException && t.code == 2001 && !repo.isReady()) return
        val message = (t as? AppException)?.displayMessage ?: "操作失败，请稍后重试"
        _state.update { s ->
            s.copy(error = message, weekLoading = false)
        }
    }
}

enum class CampusAction { LOGIN, LOGOUT, RELOGIN }

/** 设置页「测试」覆盖的功能域。 */
enum class ProbeTarget { TIMETABLE, ELECTRICITY, LIBRARY, CAMPUS }

/** 图书馆三个直接页签（不设「我的图书馆」二级包装）。 */
enum class LibrarySection { SEARCH, LOANS, SHELVES }

/** 一次测试的瞬时状态（弹窗打开期间有效）；id 用于淘汰过期结果。 */
data class ProbeState(
    val id: Long = 0L,
    val target: ProbeTarget,
    val running: Boolean,
    val result: ProbeResult? = null,
)

/** 更新检查结果状态。 */
enum class UpdateCheckStatus { RUNNING, UPDATE_AVAILABLE, UP_TO_DATE, FAILED }

/** 安装包系统下载与拉起安装的阶段状态。 */
enum class UpdateDownloadPhase {
    IDLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    NEED_INSTALL_PERMISSION,
    FAILED,
}

/** 更新底部弹层的瞬时状态；非 null 即弹层打开，关掉即丢弃（进行中的系统下载任务不中止）。 */
data class UpdateCheckState(
    val id: Long = 0L,
    val currentVersion: String,
    val remoteVersion: String? = null,
    val status: UpdateCheckStatus,
    val releaseNotes: String = "",
    val matchedAbi: String? = null,
    val assetFileName: String? = null,
    val assetDownloadUrl: String? = null,
    val assetSizeBytes: Long = 0L,
    val downloadPhase: UpdateDownloadPhase = UpdateDownloadPhase.IDLE,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadId: Long = -1L,
)

data class AppState(
    val bridgeReady: Boolean = false,
    val bridgeError: String? = null,

    val credentials: Credentials = Credentials(),

    val week: WeekSchedule? = null,
    /** 今天所属周；浏览其他周时仍保留，与 week.week 分离。 */
    val currentWeek: Int? = null,
    /** 学期最后一周（`timetable.week` 的可选 `lastWeek`，0 = 未知）：翻页容器的边界。 */
    val lastWeek: Int = 0,
    /** 翻页容器可用的整周数据（周次 → 周数据），含当前周与预取到的邻周。 */
    val weekNeighbors: Map<Int, WeekSchedule> = emptyMap(),
    val weekStale: Boolean = false,
    val weekSyncedAt: String = "",
    val weekLoading: Boolean = false,
    val timetableSyncing: Boolean = false,
    val timetableError: String? = null,

    val todayDate: String = "",
    val todayDay: DaySchedule? = null,

    val grades: GradeReport? = null,
    val gradesSyncedAt: String = "",
    val gradesStale: Boolean = false,
    val gradesSyncing: Boolean = false,
    val gradesLoading: Boolean = false,
    val gradesError: String? = null,
    val gradesTerm: String = "",
    val gradesPassFilter: GradePassFilter = GradePassFilter.ALL,

    val classroomMeta: ClassroomMeta? = null,
    val classroomBuildings: List<ClassroomOption> = emptyList(),
    val classroomCampusId: String = "",
    val classroomBuildingId: String = "",
    val classroomMode: ClassroomQueryMode = ClassroomQueryMode.WEEK,
    val classroomWeek: Int = 1,
    val classroomWeekday: Int = 1,
    val classroomDate: String = "",
    val classroomSlots: List<String> = emptyList(),
    val classroomKeyword: String = "",
    val classroomReport: ClassroomReport? = null,
    val classroomMetaLoading: Boolean = false,
    val classroomBuildingsLoading: Boolean = false,
    val classroomLoading: Boolean = false,
    val classroomError: String? = null,

    val tenSkills: TenSkillsReport? = null,
    val tenSkillsSyncedAt: String = "",
    val tenSkillsStale: Boolean = false,
    val tenSkillsSyncing: Boolean = false,
    val tenSkillsLoading: Boolean = false,
    val tenSkillsError: String? = null,
    val tenSkillsModuleFilter: String = "",
    val tenSkillsKindFilter: TenSkillsKindFilter = TenSkillsKindFilter.ALL,

    val librarySection: LibrarySection = LibrarySection.SEARCH,
    val libraryBranches: List<LibraryBranchOption> = emptyList(),
    val libraryHotKeywords: List<LibraryHotKeyword> = emptyList(),
    val libraryHotLoading: Boolean = false,
    val librarySearchKeyword: String = "",
    val librarySearchField: String = "title",
    val librarySearchAvailableOnly: Boolean = false,
    val librarySearchBranchId: String = "",
    val librarySearchResult: LibrarySearchResult? = null,
    val librarySearchLoading: Boolean = false,
    val librarySearchError: String? = null,
    val libraryBookDetailOpen: Boolean = false,
    val libraryBookDetail: LibraryBookDetail? = null,
    val libraryBookDetailLoading: Boolean = false,
    val libraryBookDetailError: String? = null,
    val libraryLoans: LibraryLoansReport? = null,
    val libraryShelves: LibraryShelvesReport? = null,
    val librarySyncedAt: String = "",
    val libraryStale: Boolean = false,
    val librarySyncing: Boolean = false,
    val libraryLoading: Boolean = false,
    val libraryActing: Boolean = false,
    val libraryError: String? = null,

    val electricity: ElectricityReport? = null,
    val electricityLoading: Boolean = false,

    val campus: CampusStatus? = null,
    val campusLoading: Boolean = false,
    val campusActing: CampusAction? = null,
    val campusSkipped: Boolean = false,

    /** 三项自动查询的最小间隔（分钟），来自本地偏好；默认均为 5 分钟、下限 1 分钟。 */
    val timetableInterval: Int = AppPreferences.DEFAULT_TIMETABLE_INTERVAL,
    val electricityInterval: Int = AppPreferences.DEFAULT_ELECTRICITY_INTERVAL,
    val libraryInterval: Int = AppPreferences.DEFAULT_LIBRARY_INTERVAL,
    /** 电费低阈值通知配置（docs/android.md）：默认打开、电费 10 度通知，预计天数默认 3 天。 */
    val electricityAlertEnabled: Boolean = AppPreferences.DEFAULT_ELECTRICITY_ALERT_ENABLED,
    val electricityAlertMode: String = AppPreferences.ALERT_MODE_BALANCE,
    val electricityBalanceThreshold: Double = AppPreferences.DEFAULT_BALANCE_THRESHOLD,
    val electricityDaysThreshold: Int = AppPreferences.DEFAULT_DAYS_THRESHOLD,
    /** 教务高级开关：课室显示优化、课室前显示@ 默认开启，过长隐藏、导出优化课室默认关闭（docs/android.md）。 */
    val optimizeLocationDisplay: Boolean = AppPreferences.DEFAULT_OPTIMIZE_LOCATION_DISPLAY,
    val prefixLocationAt: Boolean = AppPreferences.DEFAULT_PREFIX_LOCATION_AT,
    val hideTimetableOverflow: Boolean = AppPreferences.DEFAULT_HIDE_TIMETABLE_OVERFLOW,
    val optimizeLocationExport: Boolean = AppPreferences.DEFAULT_OPTIMIZE_LOCATION_EXPORT,
    val campusWifiOnly: Boolean = true,
    /** 自动检查更新开关（默认打开，24h 成功 / 6h 失败冷却，docs/android.md §8）。 */
    val autoUpdateCheckEnabled: Boolean = AppPreferences.DEFAULT_AUTO_UPDATE_CHECK_ENABLED,
    /** 本地已发现且高于当前版本的远端版本号（用于设置/关于页安静提示）。 */
    val availableUpdateVersion: String? = null,

    /** 外观偏好真源；下列只读属性为既有页面提供直接访问入口，不维护两份副本。 */
    val theme: ThemeSettings = ThemeSettings(),
    val settingsSaved: Boolean = false,
    val error: String? = null,

    /** 请求记录开关（默认关闭，docs/contract.md §6 规则 10）。 */
    val requestLogEnabled: Boolean = false,
    /** 日志页列表；`null` 表示还没读过（首次进页时加载）。 */
    val log: LogState? = null,
    /** 点开的日志详情；非 null 时展示底部弹层。 */
    val logDetail: LogEntry? = null,

    val probe: ProbeState? = null,

    /** 关于页「检查更新」弹层：非 null 时展示半屏结果；默认 null 不影响现有夹具。 */
    val updateCheck: UpdateCheckState? = null,

    /** 导出弹层：非 null 时展示文件名 / 课节数 / 数据时间与「保存」。 */
    val exportSheet: TimetableExport? = null,
    val exportLoading: Boolean = false,
) {
    val themeColor: String get() = theme.themeColor
    val customThemeColor: Int get() = theme.customThemeColor
    val themeMode: String get() = theme.themeMode
    val dynamicColor: Boolean get() = theme.dynamicColor
    val amoled: Boolean get() = theme.amoled
    val uiStyle: UiStyle get() = theme.uiStyle
    val paletteStyle: ThemePaletteStyle get() = theme.paletteStyle
    val bottomBarStyle: BottomBarStyle get() = theme.bottomBarStyle
    val floatingBottomBar: Boolean get() = theme.floatingBottomBar
    val miuixBlurEnabled: Boolean get() = theme.miuixBlurEnabled
    val showBottomBarLabels: Boolean get() = theme.showBottomBarLabels
    val predictiveBackEnabled: Boolean get() = theme.predictiveBackEnabled

    /** 校园网动作用：offline / 已跳过探测时不允许登录 / 下线 / 重登。 */
    val campusActionsEnabled: Boolean
        get() = campus != null && campus.state != CampusState.OFFLINE && !campusSkipped
}
