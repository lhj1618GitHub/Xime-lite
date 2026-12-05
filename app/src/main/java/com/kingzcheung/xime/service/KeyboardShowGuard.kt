package com.kingzcheung.xime.service

import android.content.res.Configuration
import android.view.KeyCharacterMap
import android.view.KeyEvent

/**
 * 键盘"唤不起来"（点输入框后完全不出现）的两类兜底判定。
 *
 * 1) 几何兜底：非浮动模式下输入法窗口背景是透明的，键盘内容全部由 Compose 绘制。
 *    一旦内容高度没建立起来（0 或极小），窗口就变成一个透明的空壳——系统认为键盘已经
 *    弹出，用户看到的却是"什么都没有"，再点输入框也不会重新弹出，只有切到别的应用
 *    再回来（触发一次完整的显示/测量流程）才恢复。这里给内容高度一个下限判定，
 *    异常时用用户设置的键盘高度重建。
 *
 * 2) 实体键盘判定：只看 [Configuration.keyboard] 会被 ROM 的误报骗到（折叠屏、投屏、
 *    蓝牙键盘或皮套断开后残留等）。误判成有实体键盘就会进入紧凑候选栏模式，而没有候选
 *    时候选栏什么都不画，表现同样是"键盘完全不出现"。因此除配置位之外，还要求设备真的
 *    具备字母键输入能力。
 */
internal object KeyboardShowGuard {

    /** 键盘内容高度的合理下限（dp）。低于它说明几何状态没建立起来。 */
    const val MIN_SANE_CONTENT_DP = 60

    /** 偏好高度也拿不到时的兜底高度（dp），避免再次落回 0。 */
    const val DEFAULT_FALLBACK_DP = 260

    /** 内容高度是否已经是一个可用的键盘高度。 */
    fun isSaneContentHeightDp(heightDp: Int): Boolean = heightDp >= MIN_SANE_CONTENT_DP

    /**
     * 返回最终要用的内容高度：当前值可用就原样返回；
     * 否则退回设置里的键盘高度，再不行退回 [DEFAULT_FALLBACK_DP]。
     */
    fun resolveContentHeightDp(currentDp: Int, preferredDp: Int): Int {
        if (isSaneContentHeightDp(currentDp)) return currentDp
        return if (preferredDp >= MIN_SANE_CONTENT_DP) preferredDp else DEFAULT_FALLBACK_DP
    }

    /**
     * 设备（按当前配置）是否真的有实体键盘。配置位只是必要条件，必须同时具备字母键能力。
     */
    fun hasPhysicalKeyboard(configuration: Configuration?, detectionEnabled: Boolean): Boolean {
        if (!detectionEnabled || configuration == null) return false
        if (configuration.keyboard == Configuration.KEYBOARD_NOKEYS) return false
        return hasAlphaKeyCapability()
    }

    /** 系统是否报告设备能产生字母键（真实设备能力，而不是配置位）。 */
    fun hasAlphaKeyCapability(): Boolean = try {
        KeyCharacterMap.deviceHasKey(KeyEvent.KEYCODE_A)
    } catch (t: Throwable) {
        false
    }
}