package com.kingzcheung.xime.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 键盘唤起兜底逻辑测试（纯 JVM）。
 *
 * 覆盖：内容高度下限判定 / 偏好高度回退 / 兜底常量，以及实体键盘判定在没有配置时的短路。
 */
class KeyboardShowGuardTest {

    @Test
    fun saneHeight_acceptsNormalKeyboardHeight() {
        assertTrue(KeyboardShowGuard.isSaneContentHeightDp(280))
        assertTrue(KeyboardShowGuard.isSaneContentHeightDp(KeyboardShowGuard.MIN_SANE_CONTENT_DP))
    }

    @Test
    fun saneHeight_rejectsCollapsedHeight() {
        assertFalse(KeyboardShowGuard.isSaneContentHeightDp(0))
        assertFalse(KeyboardShowGuard.isSaneContentHeightDp(KeyboardShowGuard.MIN_SANE_CONTENT_DP - 1))
        assertFalse(KeyboardShowGuard.isSaneContentHeightDp(-1))
    }

    @Test
    fun resolve_keepsCurrentWhenSane() {
        assertEquals(300, KeyboardShowGuard.resolveContentHeightDp(300, 260))
    }

    @Test
    fun resolve_fallsBackToPreferredWhenCollapsed() {
        assertEquals(260, KeyboardShowGuard.resolveContentHeightDp(0, 260))
        assertEquals(220, KeyboardShowGuard.resolveContentHeightDp(18, 220))
    }

    @Test
    fun resolve_fallsBackToDefaultWhenPreferredAlsoBad() {
        assertEquals(
            KeyboardShowGuard.DEFAULT_FALLBACK_DP,
            KeyboardShowGuard.resolveContentHeightDp(0, 0)
        )
        assertEquals(
            KeyboardShowGuard.DEFAULT_FALLBACK_DP,
            KeyboardShowGuard.resolveContentHeightDp(5, 10)
        )
    }

    @Test
    fun hasPhysicalKeyboard_falseWhenDetectionDisabled() {
        assertFalse(KeyboardShowGuard.hasPhysicalKeyboard(null, true))
        assertFalse(KeyboardShowGuard.hasPhysicalKeyboard(android.content.res.Configuration(), false))
    }
}