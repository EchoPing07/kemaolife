package com.github.echoping07.kemaolife.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图书馆 DTO 解析、本地展示镜像（[LibraryCache]）与封面占位图拦截（[LibraryCoverLoader]）单测。
 */
class LibraryTest {

    @Test
    fun `图书馆搜索与书目详情 DTO 投影准确`() {
        val branches = parseLibraryBranches(
            JSONObject("""{"branches":[{"id":"01","name":"白云校区图书馆"},{"id":"02","name":"清远校区图书馆"}]}"""),
        )
        assertEquals(2, branches.size)
        assertEquals("01", branches[0].id)
        assertEquals("白云校区图书馆", branches[0].name)

        val hot = parseLibraryHotKeywords(
            JSONObject("""{"items":[{"keyword":"算法","count":120},{"keyword":"数据结构","count":95}]}"""),
        )
        assertEquals(2, hot.size)
        assertEquals("算法", hot[0].keyword)
        assertEquals(120, hot[0].count)

        val search = LibrarySearchResult.from(
            JSONObject(
                """{
                    "keyword":"算法",
                    "field":"title",
                    "availableOnly":true,
                    "branchId":"01",
                    "page":1,
                    "totalPages":3,
                    "pageSize":20,
                    "items":[
                        {
                            "refcode":"B100",
                            "docType":"中文图书",
                            "title":"算法导论",
                            "callNo":"TP301/1",
                            "author":"作者甲",
                            "publisher":"机械工业出版社",
                            "pubYear":"2020",
                            "isbn":"9787111407010",
                            "totalCopies":4,
                            "availableCopies":2
                        }
                    ]
                }""",
            ),
        )
        assertEquals("算法", search.keyword)
        assertTrue(search.availableOnly)
        assertEquals(3, search.totalPages)
        assertEquals(1, search.items.size)
        assertEquals("B100", search.items[0].refcode)
        assertEquals(2, search.items[0].availableCopies)

        val detail = LibraryBookDetail.from(
            JSONObject(
                """{
                    "refcode":"B100",
                    "docType":"中文图书",
                    "views":88,
                    "title":"算法导论",
                    "author":"作者甲",
                    "publisher":"机械工业出版社",
                    "pubYear":"2020",
                    "isbn":"9787111407010",
                    "callNo":"TP301/1",
                    "totalCopies":2,
                    "availableCopies":1,
                    "holdings":[
                        {"barcode":"BC01","callNo":"TP301/1","branchName":"白云校区图书馆","shelfNo":"A1","state":"可借","circulation":"在馆","available":true},
                        {"barcode":"BC02","callNo":"TP301/1","branchName":"白云校区图书馆","shelfNo":"A1","state":"借出","circulation":"外借","available":false}
                    ]
                }""",
            ),
        )
        assertEquals("算法导论", detail.title)
        assertEquals(2, detail.holdings.size)
        assertTrue(detail.holdings[0].available)
        assertFalse(detail.holdings[1].available)
    }

    @Test
    fun `在借与书架 DTO 投影保留可选 daysRemaining 与操作摘要`() {
        val loans = LibraryLoansReport.from(
            JSONObject(
                """{
                    "syncedAt":"2026-12-14T10:00:00+08:00",
                    "loanCount":2,
                    "historyCount":1,
                    "loans":[
                        {"renewRefcode":"RN1","bookRefcode":"B100","barcode":"BC01","title":"算法导论","author":"作者甲","borrowDate":"2026-11-01","dueDate":"2026-12-20","renewCount":0,"renewable":true,"daysRemaining":6,"overdue":false},
                        {"renewRefcode":"","bookRefcode":"B101","barcode":"BC02","title":"操作系统","borrowDate":"2026-10-01","dueDate":"2026-12-01","renewCount":1,"renewable":false,"overdue":true}
                    ],
                    "history":[
                        {"bookRefcode":"B099","barcode":"BC00","title":"计算机网络","author":"作者乙","borrowDate":"2026-09-01","returnDate":"2026-09-20","branchName":"白云校区图书馆"}
                    ]
                }""",
            ),
        )
        assertEquals(2, loans.loanCount)
        assertEquals(6, loans.loans[0].daysRemaining)
        assertFalse(loans.loans[0].overdue)
        assertNull(loans.loans[1].daysRemaining)
        assertTrue(loans.loans[1].overdue)
        assertEquals(1, loans.history.size)

        val action = LibraryActionResult.from(
            JSONObject("""{"ok":true,"action":"renew","message":"续借成功","syncedAt":"2026-12-14T10:01:00+08:00"}"""),
        )
        assertTrue(action.ok)
        assertEquals("renew", action.action)
        assertEquals("续借成功", action.message)
    }

    @Test
    fun `LibraryCache 往返保留在借与书架并拒绝旧版本损坏内容且零隐私泄露`() {
        val loans = LibraryLoansReport(
            syncedAt = "2026-12-14T10:00:00+08:00",
            loanCount = 1,
            historyCount = 1,
            loans = listOf(
                LibraryLoan(
                    renewRefcode = "RN1",
                    bookRefcode = "B100",
                    barcode = "BC01",
                    title = "算法导论",
                    author = "作者甲",
                    borrowDate = "2026-11-01",
                    dueDate = "2026-12-20",
                    renewCount = 0,
                    renewable = true,
                    daysRemaining = 6,
                    overdue = false,
                ),
            ),
            history = listOf(
                LibraryBorrowHistoryItem(
                    bookRefcode = "B099",
                    barcode = "BC00",
                    title = "计算机网络",
                    author = "作者乙",
                    borrowDate = "2026-09-01",
                    returnDate = "2026-09-20",
                    branchName = "白云校区图书馆",
                ),
            ),
        )
        val shelves = LibraryShelvesReport(
            syncedAt = "2026-12-14T10:00:00+08:00",
            shelfCount = 1,
            shelves = listOf(
                LibraryShelf(
                    id = "SH01",
                    name = "专业必读",
                    bookCount = 1,
                    createdAt = "2026-10-01",
                    remark = "常看",
                    items = listOf(
                        LibraryShelfItem(
                            itemId = "IT01",
                            bookRefcode = "B100",
                            title = "算法导论",
                            author = "作者甲",
                            publisher = "机械工业出版社",
                            pubYear = "2020",
                            callNo = "TP301/1",
                        ),
                    ),
                ),
            ),
        )

        val encoded = LibraryCache.encode(loans, shelves)
        val decoded = requireNotNull(LibraryCache.decode(encoded))
        assertEquals("2026-12-14T10:00:00+08:00", decoded.syncedAt)
        assertEquals(1, decoded.loans.loans.size)
        assertEquals(6, decoded.loans.loans[0].daysRemaining)
        assertEquals(1, decoded.shelves.shelves.size)
        assertEquals("专业必读", decoded.shelves.shelves[0].name)
        assertEquals("IT01", decoded.shelves.shelves[0].items[0].itemId)

        // 版本失效与损坏输入返回 null。
        assertNull(LibraryCache.decode(encoded.replace("\"version\":${LibraryCache.VERSION}", "\"version\":99")))
        assertNull(LibraryCache.decode(""))
        assertNull(LibraryCache.decode("{"))
        assertNull(LibraryCache.decode("""{"version":1,"loansReport":{}}"""))

        // 零凭据与会话字段泄露（P1 / P2 / P6）。
        for (forbidden in listOf("ASP.NET_SessionId", "cookie", "Cookie", "password", "libraryPassword", "studentId")) {
            assertFalse("forbidden token $forbidden found in $encoded", encoded.contains(forbidden))
        }
    }

    @Test
    fun `LibraryCoverLoader 精确拦截 fengmian 占位图并仅放行 HTTPS 封面`() {
        assertNull(LibraryCoverLoader.coverGatewayUrl(""))
        assertNull(LibraryCoverLoader.coverGatewayUrl("   "))
        assertEquals(
            "http://113.57.8.87:10018/requestroot/getfmbyis.ashx?isbn=9787111407010",
            LibraryCoverLoader.coverGatewayUrl(" 9787111407010 "),
        )

        // 上游无封面占位图必须被识别并拒绝。
        assertTrue(LibraryCoverLoader.isFallbackCoverLocation(null))
        assertTrue(LibraryCoverLoader.isFallbackCoverLocation(""))
        assertTrue(LibraryCoverLoader.isFallbackCoverLocation("http://www.cxznlibwx.com:8084/images/fengmian/index.jpg"))
        assertTrue(LibraryCoverLoader.isFallbackCoverLocation("https://example.com/FENGMIAN/INDEX.JPG?v=1"))
        assertFalse(LibraryCoverLoader.isFallbackCoverLocation("https://newcover.ytzhihui.com/cover/9787111407010.jpg"))

        // 仅放行 3xx -> HTTPS 非占位图地址。
        assertEquals(
            "https://newcover.ytzhihui.com/cover/9787111407010.jpg",
            LibraryCoverLoader.resolveCoverRedirectLocation(
                302,
                "https://newcover.ytzhihui.com/cover/9787111407010.jpg",
            ),
        )
        assertNull(
            LibraryCoverLoader.resolveCoverRedirectLocation(
                302,
                "http://www.cxznlibwx.com:8084/images/fengmian/index.jpg",
            ),
        )
        // 非 HTTPS 重定向同样拒绝，防止触发明文访问其他主机。
        assertNull(
            LibraryCoverLoader.resolveCoverRedirectLocation(
                302,
                "http://other.example.com/cover.jpg",
            ),
        )
        assertNull(
            LibraryCoverLoader.resolveCoverRedirectLocation(
                200,
                "https://newcover.ytzhihui.com/cover/9787111407010.jpg",
            ),
        )

        assertEquals(1, LibraryCoverLoader.computeInSampleSize(200, 300, maxSide = 360))
        assertEquals(2, LibraryCoverLoader.computeInSampleSize(800, 1200, maxSide = 360))
        assertEquals(4, LibraryCoverLoader.computeInSampleSize(1600, 2400, maxSide = 360))
    }
}
