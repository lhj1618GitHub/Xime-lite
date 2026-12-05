package com.kingzcheung.xime.ui.keyboard

import com.kingzcheung.xime.R

import com.kingzcheung.xime.i18n.tr

import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kingzcheung.xime.service.QuickSendFormCodeEditTextHolder
import com.kingzcheung.xime.service.disableSystemTextActionMode
import com.kingzcheung.xime.service.QuickSendFormEditTextHolder

@Composable
fun QuickSendFormArea(
    backgroundColor: Color,
    textColor: Color,
    accentColor: Color,
    isFocused: Boolean,
    initialText: String = "",
    initialCode: String = "",
    cardBgColor: Color,
    editingItemId: Long? = null,
    /** 面板高度：由服务层按可用空间算出（见 KeyboardHostFit.fitOverlayPanelHeightDp）。 */
    heightDp: Int = KeyboardHostFit.QUICK_SEND_FORM_HEIGHT_DP,
    onClose: (text: String, code: String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onCodeFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val closeButtonBg = androidx.compose.ui.graphics.lerp(
        MaterialTheme.colorScheme.surface,
        MaterialTheme.colorScheme.primary,
        0.35f
    )
    val title = if (editingItemId != null) tr(R.string.s_bianjikuaijiefasong) else tr(R.string.s_tianjiakuaijiefasong)

    // 已经回填过的初值；null = 还没回填。用它区分"初值变了"和"用户改了内容"。
    var appliedText: String? by remember { mutableStateOf(null) }
    var appliedCode: String? by remember { mutableStateOf(null) }

    CandidateBarOverlayPanel(
        heightDp = heightDp,
        backgroundColor = backgroundColor,
        cardBgColor = cardBgColor,
        closeButtonBg = closeButtonBg,
        closeButtonColor = accentColor,
        title = title,
        titleColor = textColor,
        modifier = modifier
            .onGloballyPositioned {
                android.util.Log.d("QuickSendForm", "formArea bounds=${it.boundsInWindow()} size=${it.size}")
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    android.util.Log.d("QuickSendForm", "formTouch pos=${down.position}")
                }
            },
        onCloseClick = {
            android.util.Log.d("QuickSendForm", "closeClick: holder=${QuickSendFormEditTextHolder.editText != null}")
            val et = QuickSendFormEditTextHolder.editText
            val codeEt = QuickSendFormCodeEditTextHolder.editText
            onClose(et?.text?.toString() ?: "", codeEt?.text?.toString() ?: "")
        },
    ) {
        androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { context ->
                    android.widget.EditText(context).apply {
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setTextColor(textColor.hashCode())
                        setHintTextColor((textColor.copy(alpha = 0.4f)).hashCode())
                        hint = tr(R.string.s_shurukuaijiefasongneirong)
                        textSize = 16f
                        isSingleLine = false
                        gravity = Gravity.TOP or Gravity.START
                        setPadding(12, 8, 12, 8)
                        // 挡掉 MIUI/HyperOS 注入的「短语」浮窗：其 AddPhraseActivity 在部分
                        // 机型上不存在，会在主线程把输入法进程崩掉（表现为键盘彻底不出）
                        disableSystemTextActionMode()

                        setImeActionLabel(tr(R.string.s_queding), EditorInfo.IME_ACTION_DONE)
                        imeOptions = EditorInfo.IME_FLAG_NO_ENTER_ACTION or
                            EditorInfo.IME_ACTION_DONE

                        onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
                            onFocusChange(hasFocus)
                        }
                        setOnClickListener {
                            onFocusChange(true)
                        }
                        QuickSendFormEditTextHolder.editText = this
                        if (isFocused) {
                            post { requestFocus() }
                        }
                    }
                },
                update = { editText ->
                    // 只在「要编辑的内容变了」时回填一次。原实现每次重组都比较 initialText 与
                    // 当前文本，用户只要改动过内容，之后任何一次重组（候选栏刷新、焦点变化都会
                    // 触发）就把输入框内容重置回原标题——看起来就是"编辑完保存不了"。
                    if (appliedText != initialText) {
                        appliedText = initialText
                        if (initialText.isNotEmpty() && editText.text.toString() != initialText) {
                            editText.setText(initialText)
                            editText.setSelection(initialText.length)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
            )
            AndroidView(
                factory = { context ->
                    android.widget.EditText(context).apply {
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setTextColor(textColor.hashCode())
                        setHintTextColor((textColor.copy(alpha = 0.4f)).hashCode())
                        hint = tr(R.string.s_chufabianma_xuantian_ru_dh)
                        textSize = 14f
                        isSingleLine = true
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                        setPadding(12, 4, 12, 4)
                        disableSystemTextActionMode()

                        setImeActionLabel(tr(R.string.s_queding), EditorInfo.IME_ACTION_DONE)
                        imeOptions = EditorInfo.IME_FLAG_NO_ENTER_ACTION or
                            EditorInfo.IME_ACTION_DONE

                        // 焦点回调 + 点击抢焦点：宿主按键输入按焦点路由（文本框 vs 编码框）
                        onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
                            if (hasFocus) onCodeFocusChange(true) else onCodeFocusChange(false)
                        }
                        setOnClickListener {
                            requestFocus()
                            onCodeFocusChange(true)
                        }
                        QuickSendFormCodeEditTextHolder.editText = this
                    }
                },
                update = { editText ->
                    if (appliedCode != initialCode) {
                        appliedCode = initialCode
                        if (initialCode.isNotEmpty() && editText.text.toString() != initialCode) {
                            editText.setText(initialCode)
                            editText.setSelection(initialCode.length)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
