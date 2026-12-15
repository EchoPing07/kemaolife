package com.github.echoping07.kemaolife.ui.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlaySessionGuardTest {

    @Test
    fun normalCloseRunsCleanupForMatchingSession() {
        val guard = OverlaySessionGuard()
        val token1 = guard.onShowChanged(show = true)
        assertEquals(1L, token1)
        assertFalse(guard.shouldRunDismissCleanup(expectedToken = token1, currentlyShown = true))

        val afterClose = guard.onShowChanged(show = false)
        assertEquals(token1, afterClose)
        assertTrue(guard.shouldRunDismissCleanup(expectedToken = token1, currentlyShown = false))
    }

    @Test
    fun reopenDuringExitBlocksStaleDismissCleanup() {
        val guard = OverlaySessionGuard()
        val token1 = guard.onShowChanged(show = true)
        guard.onShowChanged(show = false)

        // 关闭动画尚未结束时再次打开，会话令牌递增，旧回调不得清理新草稿。
        val token2 = guard.onShowChanged(show = true)
        assertEquals(2L, token2)
        assertFalse(guard.shouldRunDismissCleanup(expectedToken = token1, currentlyShown = true))
        assertFalse(guard.shouldRunDismissCleanup(expectedToken = token1, currentlyShown = false))

        guard.onShowChanged(show = false)
        assertFalse(guard.shouldRunDismissCleanup(expectedToken = token1, currentlyShown = false))
        assertTrue(guard.shouldRunDismissCleanup(expectedToken = token2, currentlyShown = false))
    }
}
