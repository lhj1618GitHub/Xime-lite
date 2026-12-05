package com.kingzcheung.xime.ui.keyboard

import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.kingzcheung.xime.keyboard.ToolbarButtonItem

/** 工具栏按钮图标渲染（插件按钮随插件运行时移除，只剩内置按钮）。 */
@Composable
fun ToolbarButtonIcon(
    item: ToolbarButtonItem,
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    fontSize: TextUnit = 16.sp,
) {
    when (item) {
        is ToolbarButtonItem.Builtin -> Icon(
            imageVector = item.button.icon,
            contentDescription = contentDescription ?: item.label,
            tint = tint,
            modifier = modifier,
        )
    }
}