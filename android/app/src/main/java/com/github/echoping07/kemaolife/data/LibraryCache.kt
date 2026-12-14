package com.github.echoping07.kemaolife.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 图书馆本地展示镜像（docs/android.md §7、docs/privacy.md §6）。
 *
 * 按白名单只持久化在借、借阅历史与书架的 UI 展示字段，严禁含 Cookie / 凭据 / 读者个人资料（P1 / P2 / P6）；
 * 落在应用私有 `filesDir/library_cache.json`，受 `allowBackup=false` 与 `data_extraction_rules.xml` 保护。
 */
data class LibraryCachedSnapshot(
    val loans: LibraryLoansReport,
    val shelves: LibraryShelvesReport,
    val syncedAt: String,
)

object LibraryCache {

    const val VERSION = 1

    fun encode(
        loans: LibraryLoansReport,
        shelves: LibraryShelvesReport,
        syncedAt: String = loans.syncedAt.ifBlank { shelves.syncedAt },
    ): String {
        val loansArr = JSONArray().also { arr ->
            loans.loans.forEach { l ->
                val obj = JSONObject()
                    .put("renewRefcode", l.renewRefcode)
                    .put("bookRefcode", l.bookRefcode)
                    .put("barcode", l.barcode)
                    .put("title", l.title)
                    .put("author", l.author)
                    .put("borrowDate", l.borrowDate)
                    .put("dueDate", l.dueDate)
                    .put("renewCount", l.renewCount)
                    .put("renewable", l.renewable)
                    .put("overdue", l.overdue)
                if (l.daysRemaining != null) {
                    obj.put("daysRemaining", l.daysRemaining)
                }
                arr.put(obj)
            }
        }
        val historyArr = JSONArray().also { arr ->
            loans.history.forEach { h ->
                arr.put(
                    JSONObject()
                        .put("bookRefcode", h.bookRefcode)
                        .put("barcode", h.barcode)
                        .put("title", h.title)
                        .put("author", h.author)
                        .put("borrowDate", h.borrowDate)
                        .put("returnDate", h.returnDate)
                        .put("branchName", h.branchName),
                )
            }
        }
        val shelvesArr = JSONArray().also { arr ->
            shelves.shelves.forEach { sh ->
                val itemsArr = JSONArray().also { iArr ->
                    sh.items.forEach { it ->
                        iArr.put(
                            JSONObject()
                                .put("itemId", it.itemId)
                                .put("bookRefcode", it.bookRefcode)
                                .put("title", it.title)
                                .put("author", it.author)
                                .put("publisher", it.publisher)
                                .put("pubYear", it.pubYear)
                                .put("callNo", it.callNo),
                        )
                    }
                }
                arr.put(
                    JSONObject()
                        .put("id", sh.id)
                        .put("name", sh.name)
                        .put("bookCount", sh.bookCount)
                        .put("createdAt", sh.createdAt)
                        .put("remark", sh.remark)
                        .put("items", itemsArr),
                )
            }
        }

        val loansObj = JSONObject()
            .put("syncedAt", syncedAt)
            .put("loanCount", loans.loanCount)
            .put("historyCount", loans.historyCount)
            .put("loans", loansArr)
            .put("history", historyArr)
        val shelvesObj = JSONObject()
            .put("syncedAt", syncedAt)
            .put("shelfCount", shelves.shelfCount)
            .put("shelves", shelvesArr)

        return JSONObject()
            .put("version", VERSION)
            .put("syncedAt", syncedAt)
            .put("loansReport", loansObj)
            .put("shelvesReport", shelvesObj)
            .toString()
    }

    /** 空串、损坏内容、版本不匹配或缺必要节点一律返回 null，回到中性空态。 */
    fun decode(raw: String): LibraryCachedSnapshot? {
        if (raw.isBlank()) return null
        return try {
            val obj = JSONObject(raw)
            if (obj.optInt("version", 0) != VERSION) return null
            val loansObj = obj.optJSONObject("loansReport") ?: return null
            val shelvesObj = obj.optJSONObject("shelvesReport") ?: return null
            if (loansObj.optJSONArray("loans") == null || loansObj.optJSONArray("history") == null) {
                return null
            }
            if (shelvesObj.optJSONArray("shelves") == null) {
                return null
            }
            val syncedAt = obj.optString("syncedAt")
            val loans = LibraryLoansReport.from(loansObj).let {
                if (it.syncedAt.isBlank()) it.copy(syncedAt = syncedAt) else it
            }
            val shelves = LibraryShelvesReport.from(shelvesObj).let {
                if (it.syncedAt.isBlank()) it.copy(syncedAt = syncedAt) else it
            }
            LibraryCachedSnapshot(
                loans = loans,
                shelves = shelves,
                syncedAt = syncedAt.ifBlank { loans.syncedAt.ifBlank { shelves.syncedAt } },
            )
        } catch (_: Exception) {
            null
        }
    }
}
