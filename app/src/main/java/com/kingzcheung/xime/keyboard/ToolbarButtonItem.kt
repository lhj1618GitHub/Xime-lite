package com.kingzcheung.xime.keyboard

/**
 * 工具栏按钮统一模型。
 *
 * 插件运行时已移除，工具栏只剩内置按钮：按 id 从 [ToolbarButton] 解析。
 */
sealed class ToolbarButtonItem {
    abstract val id: String
    abstract val label: String

    data class Builtin(val button: ToolbarButton) : ToolbarButtonItem() {
        override val id: String get() = button.id
        override val label: String get() = button.label
    }
}

fun resolveToolbarButtonItem(id: String): ToolbarButtonItem? =
    ToolbarButton.fromId(id)?.let { ToolbarButtonItem.Builtin(it) }
