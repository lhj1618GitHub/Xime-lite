package com.kingzcheung.xime.service

import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout

/**
 * 键盘根容器：承载 ComposeView，并把测量出来的键盘内容高度落到 View 层。
 *
 * 语音模式整体移除后，这个容器只剩两件职责：
 * 1. 把 Compose 侧算出的内容总高（dp）写成布局高度，窗口模糊时窗口高度要跟着它走；
 * 2. 系统手势（如三指截图）截走触摸流时 IME 收不到 UP，这里把 ACTION_CANCEL 上抛，
 *    触发活动键盘 remount 以取消所有进行中的手势协程。
 */
class KeyboardContainer(
    context: Context,
    private val onTouchCancel: () -> Unit = {},
    /** 键盘内容高度落到 View 上之后回调（px）：开窗口模糊时窗口高度要跟着它走。 */
    private val onHeightApplied: (Int) -> Unit = {},
) : FrameLayout(context) {

    fun updateHeight(heightDp: Int) {
        val heightPx = (heightDp * resources.displayMetrics.density).toInt()
        val params = layoutParams ?: return
        if (params.height != heightPx) {
            params.height = heightPx
            layoutParams = params
            requestLayout()
        }
        onHeightApplied(heightPx)
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev?.action == MotionEvent.ACTION_CANCEL) {
            onTouchCancel()
        }
        return super.dispatchTouchEvent(ev)
    }
}
