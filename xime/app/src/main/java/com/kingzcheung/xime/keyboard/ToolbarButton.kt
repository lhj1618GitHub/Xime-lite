package com.kingzcheung.xime.keyboard

import com.kingzcheung.xime.R

import com.kingzcheung.xime.i18n.tr

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.Assignment
import androidx.compose.material.icons.automirrored.twotone.LastPage
import androidx.compose.material.icons.automirrored.twotone.Redo
import androidx.compose.material.icons.automirrored.twotone.Undo
import androidx.compose.material.icons.twotone.ContentCopy
import androidx.compose.material.icons.twotone.ContentPaste
import androidx.compose.material.icons.twotone.EmojiEmotions
import androidx.compose.material.icons.twotone.FirstPage
import androidx.compose.material.icons.twotone.KeyboardAlt
import androidx.compose.material.icons.twotone.LastPage
import androidx.compose.material.icons.twotone.Paid
import androidx.compose.material.icons.twotone.Quickreply
import androidx.compose.material.icons.twotone.SelectAll
import androidx.compose.material.icons.twotone.Tune
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.twotone.Edit
import androidx.compose.material.icons.twotone.Mic
import androidx.compose.ui.graphics.vector.ImageVector

enum class ToolbarButton(
    val id: String,
    val label: String,
    val icon: ImageVector
) {
    EMOJI("emoji", tr(R.string.s_biaoqing), Icons.TwoTone.EmojiEmotions),
    CLIPBOARD("clipboard", tr(R.string.s_jiantieban), Icons.AutoMirrored.TwoTone.Assignment),
    SCHEMA("schema", tr(R.string.s_fanganxuanze), Icons.TwoTone.KeyboardAlt),
    SWITCHES("switches", tr(R.string.s_fangankaiguan), Icons.TwoTone.Tune),
    QUICK_PHRASE("quick_phrase", tr(R.string.s_kuaijiefasong), Icons.TwoTone.Quickreply),
    SYMBOL("symbol", tr(R.string.s_fuhao), Icons.TwoTone.Paid),
    FLOAT("float", tr(R.string.s_xuanfu), Icons.Default.PictureInPicture),
    SELECT_ALL("select_all", tr(R.string.s_quanxuan), Icons.TwoTone.SelectAll),
    UNDO("undo", tr(R.string.s_chexiao), Icons.AutoMirrored.TwoTone.Undo),
    REDO("redo", tr(R.string.s_zhongzuo), Icons.AutoMirrored.TwoTone.Redo),
    COPY("copy", tr(R.string.s_fuzhi), Icons.TwoTone.ContentCopy),
    PASTE("paste", tr(R.string.s_zhantie), Icons.TwoTone.ContentPaste),
    HOME("home", tr(R.string.s_duanshou), Icons.TwoTone.FirstPage),
    END("end", tr(R.string.s_duanwei), Icons.AutoMirrored.TwoTone.LastPage),
    EDIT("edit", tr(R.string.s_bianji), Icons.TwoTone.Edit);

    companion object {
        val DEFAULT_VISIBLE = emptySet<ToolbarButton>()

        fun fromId(id: String): ToolbarButton? =
            entries.find { it.id == id }
    }
}

/**
 * 内置工具栏按钮当前是否可用。
 *
 * 目前所有内置按钮都常驻可用（原语音按钮随离线语音一起移除），保留该函数
 * 让「候选栏」与「定制列表」共用同一口径，后续若有条件按钮只改这一处。
 */
fun isBuiltinToolbarButtonAvailable(button: ToolbarButton): Boolean = true

data class ToolbarAction(
    val item: ToolbarButtonItem,
    val onClick: () -> Unit
)
