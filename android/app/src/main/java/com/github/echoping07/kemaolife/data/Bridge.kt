package com.github.echoping07.kemaolife.data

import android.content.Context
import com.github.echoping07.kemaolife.bridge.kemaolife.Kemaolife
import org.json.JSONArray
import org.json.JSONObject

/**
 * 门面调用的唯一入口（docs/contract.md §6）：Kotlin 只构造请求 JSON、解析响应信封。
 *
 * 为什么集中在 DataSource：`op` 是契约（改动要先改 docs/contract.md），
 * 散落在 UI 里迟早会拼错字符串或漏判 `ok`。
 *
 * 线程纪律：所有 `Call` 都会做网络 I/O，**必须在 IO 线程调用**（见 Repository）。
 * 门面内部是同步阻塞的 C 调用，放在主线程会 ANR。
 */
class Bridge(private val context: Context) {

    private val initLock = Any()

    /** 门面是否初始化成功过；false 时所有调用直接返回失败信封，不再触碰 JNI。 */
    @Volatile
    private var initialized = false

    @Volatile
    private var initError: String? = null

    /**
     * 把「可写目录 + 解密后的凭据」交给 Go（docs/architecture.md §6）。
     *
     * Kotlin 负责 Keystore 加解密与持久化，Go 只处理内存里的凭据；
     * 设置页保存后重新调用本方法即可热更新，门面不提供 `config.*` op。
     *
     * `resetSnapshot = true` 用于凭据身份变更：Go 侧先删本地快照（含旧 Cookie）再换会话，
     * 避免旧账号课表在 CacheOnly 路径上先显示出来（docs/contract.md §6 规则 2）。
     */
    fun init(
        credentials: Credentials,
        resetSnapshot: Boolean = false,
        requestLog: Boolean = false,
        resetElectricitySession: Boolean = false,
        resetLibrarySnapshot: Boolean = false,
        resetLibrarySession: Boolean = false,
    ): Envelope =
        synchronized(initLock) {
            // 时区必须由 Kotlin 传入：Go 在 Android 上找不到系统的 zoneinfo 目录，
            // time.Local 会退化成 UTC，导致所有时间戳差 8 小时（见 android/README.md）。
            val zone = java.util.TimeZone.getDefault()
            val separateElectricityAuth = !credentials.electricityInheritEducation
            val config = JSONObject()
                .put("cacheDir", cacheDir().absolutePath)
                .put("studentId", credentials.studentId)
                .put("eduPassword", credentials.eduPassword)
                .put("customerCode", credentials.customerCode)
                .put("electricityProvider", credentials.normalizedElectricityProvider)
                .put("electricitySeparateAuth", separateElectricityAuth)
                // 开启继承时传空串 + electricitySeparateAuth=false；关闭继承绝不回落教务密码（docs/contract.md §6.2）。
                .put(
                    "electricityStudentId",
                    if (separateElectricityAuth) credentials.electricityStudentId else "",
                )
                .put(
                    "electricityPassword",
                    if (separateElectricityAuth) credentials.electricityPassword else "",
                )
                .put("electricityRoom", credentials.electricityRoom)
                .put("electricityWechatId", credentials.electricityWechatId)
                .put("libraryUser", credentials.libraryUser)
                .put("libraryPassword", credentials.libraryPassword)
                .put("campusUser", credentials.campusUser)
                .put("campusPassword", credentials.campusPassword)
                .put("campusFingerprint", credentials.campusFingerprint)
                .put("timeZone", zone.id)
                .put("timeZoneOffsetSeconds", zone.getOffset(System.currentTimeMillis()) / 1000)
                .put("resetSnapshot", resetSnapshot)
                .put("resetElectricitySession", resetElectricitySession)
                .put("resetLibrarySnapshot", resetLibrarySnapshot)
                .put("resetLibrarySession", resetLibrarySession)
                // 请求记录开关：只用于「恢复上次打开的状态」，关闭一律走 log.enable。
                .put("requestLog", requestLog)

            val env = Envelope.parse(Kemaolife.init(config.toString()))
            initialized = env.ok
            initError = env.error?.message
            env
        }

    /** 仅在尚未初始化时兜底初始化一次（供桌面小组件跨周读本地快照用，不覆盖已有会话）。 */
    fun ensureReady(credentials: Credentials, requestLog: Boolean = false): Boolean {
        if (initialized) return true
        synchronized(initLock) {
            if (initialized) return true
            return init(credentials, resetSnapshot = false, requestLog = requestLog).ok
        }
    }

    /** 本地快照目录是否有文件：无文件时小组件不必冷启动加载 JNI。 */
    fun hasSnapshotFiles(): Boolean {
        val dir = java.io.File(context.filesDir, "snapshot")
        return dir.isDirectory && !dir.list().isNullOrEmpty()
    }

    fun isReady(): Boolean = initialized

    fun readyError(): String? = initError

    /** 发一次 `op`；任何异常都被收敛成失败信封，绝不抛到 UI。 */
    fun call(op: String, vararg params: Pair<String, Any>): Envelope {
        if (!initialized) {
            return Envelope(
                ok = false,
                data = null,
                error = ApiError(2001, initError ?: "桥接尚未初始化"),
                ts = "",
                stale = false,
                syncedAt = "",
            )
        }
        return try {
            val req = JSONObject().put("op", op)
            for ((k, v) in params) req.put(k, v)
            Envelope.parse(Kemaolife.call(req.toString()))
        } catch (e: Throwable) {
            // 这里不读取 e.message 之外的任何内容，避免把内部路径 / 堆栈带进 UI 或日志。
            Envelope(
                ok = false,
                data = null,
                error = ApiError(4001, "调用失败，请稍后重试"),
                ts = "",
                stale = false,
                syncedAt = "",
            )
        }
    }

    /** `classroom.meta`：获取当前学期、默认节次模式、校区与大节字典。 */
    fun classroomMeta(forceRefresh: Boolean = false): Envelope =
        call("classroom.meta", "forceRefresh" to forceRefresh)

    /** `classroom.buildings`：按校区获取教学楼列表。 */
    fun classroomBuildings(campusId: String, forceRefresh: Boolean = false): Envelope =
        call(
            "classroom.buildings",
            "campusId" to campusId,
            "forceRefresh" to forceRefresh,
        )

    /** `classroom.query`：实时查询空教室（按周与按日期互斥）。 */
    fun classroomQuery(query: ClassroomQuery): Envelope {
        val params = ArrayList<Pair<String, Any>>(8)
        if (query.term.isNotBlank()) params.add("term" to query.term)
        if (query.campusId.isNotBlank()) params.add("campusId" to query.campusId)
        if (query.buildingId.isNotBlank()) params.add("buildingId" to query.buildingId)
        if (query.date.isNotBlank()) {
            params.add("date" to query.date)
        } else {
            if (query.week > 0) params.add("week" to query.week)
            if (query.weekday > 0) params.add("weekday" to query.weekday)
        }
        if (query.slots.isNotEmpty()) params.add("slots" to JSONArray(query.slots))
        if (query.keyword.isNotBlank()) params.add("keyword" to query.keyword)
        return call("classroom.query", *params.toTypedArray())
    }

    /** `tenskills.sync`：联网刷新十项全能快照。 */
    fun tenskillsSync(): Envelope = call("tenskills.sync")

    /** `tenskills.report`：纯读本地十项全能快照（CacheOnly，0 请求）。 */
    fun tenskillsReport(module: String = "", kind: String = "all"): Envelope =
        call(
            "tenskills.report",
            "module" to module,
            "kind" to kind,
        )

    /** `library.branches`：返回公开馆藏地枚举列表（0 请求）。 */
    fun libraryBranches(): Envelope = call("library.branches")

    /** `library.hotwords`：获取公开热门检索词（无需登录）。 */
    fun libraryHotwords(): Envelope = call("library.hotwords")

    /** `library.search`：实时公开馆藏检索（无需登录）。 */
    fun librarySearch(
        keyword: String,
        field: String = "title",
        availableOnly: Boolean = false,
        branchId: String = "",
        page: Int = 1,
        pageSize: Int = 20,
    ): Envelope {
        val params = ArrayList<Pair<String, Any>>(6)
        params.add("keyword" to keyword)
        if (field.isNotBlank()) params.add("field" to field)
        params.add("availableOnly" to availableOnly)
        if (branchId.isNotBlank()) params.add("branchId" to branchId)
        params.add("page" to page)
        params.add("pageSize" to pageSize)
        return call("library.search", *params.toTypedArray())
    }

    /** `library.detail`：实时公开查询书目详情与全部分馆复本。 */
    fun libraryDetail(refcode: String): Envelope = call("library.detail", "refcode" to refcode)

    /** `library.sync`：同步在借、借阅历史与个人书架至本地快照。 */
    fun librarySync(): Envelope = call("library.sync")

    /** `library.probe`：设置页「图书馆」测试按钮。 */
    fun libraryProbe(): Envelope = call("library.probe")

    /** `library.loans`：纯读本地在借与借阅历史快照（CacheOnly，0 请求）。 */
    fun libraryLoans(): Envelope = call("library.loans")

    /** `library.shelves`：纯读本地个人书架快照（CacheOnly，0 请求）。 */
    fun libraryShelves(): Envelope = call("library.shelves")

    /** `library.loan.renew`：续借指定在借图书并自动回刷快照。 */
    fun libraryLoanRenew(refcode: String): Envelope = call("library.loan.renew", "refcode" to refcode)

    /** `library.shelf.create`：新建个人书架并回刷快照。 */
    fun libraryShelfCreate(name: String, remark: String = ""): Envelope =
        call("library.shelf.create", "name" to name, "remark" to remark)

    /** `library.shelf.update`：编辑个人书架名称与备注并回刷快照。 */
    fun libraryShelfUpdate(shelfId: String, name: String, remark: String = ""): Envelope =
        call("library.shelf.update", "shelfId" to shelfId, "name" to name, "remark" to remark)

    /** `library.shelf.delete`：删除个人书架并回刷快照。 */
    fun libraryShelfDelete(shelfId: String): Envelope =
        call("library.shelf.delete", "shelfId" to shelfId)

    /** `library.shelf.addBook`：收藏书目至指定书架并回刷快照。 */
    fun libraryShelfAddBook(shelfId: String, bookRefcode: String): Envelope =
        call("library.shelf.addBook", "shelfId" to shelfId, "bookRefcode" to bookRefcode)

    /** `library.shelf.removeBook`：从指定书架移出单本书并回刷快照。 */
    fun libraryShelfRemoveBook(shelfId: String, itemId: String): Envelope =
        call("library.shelf.removeBook", "shelfId" to shelfId, "itemId" to itemId)

    /**
     * 快照存放目录：应用私有目录，不申请外部存储权限。
     *
     * 快照含 Cookie，等同凭据（P6）——所以只能落在私有目录里，
     * 且随后由 Keystore 加密的凭据分离存放，两者都不进日志。
     */
    private fun cacheDir() = java.io.File(context.filesDir, "snapshot").apply { mkdirs() }
}
