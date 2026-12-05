package com.kingzcheung.xime.keyboard

sealed interface KeyboardPage {
    data class Main(val type: MainType) : KeyboardPage
    data class Panel(val type: PanelType, val returnTo: MainType) : KeyboardPage
    data class Overlay(
        val route: OverlayRoute,
        val backStack: List<OverlayRoute>,
        val behind: KeyboardPage,
    ) : KeyboardPage {
        val isLeaf: Boolean get() = backStack.isEmpty()
    }
}

enum class MainType {
    /** 主键盘（中文/英文全键盘与拼音九键共用同一页面类型） */
    FULL,
}

enum class PanelType {
    NUMBER,
    COMMON_SYMBOL,
}

sealed interface OverlayRoute {
    data object Menu : OverlayRoute
    data object SchemaList : OverlayRoute
    data object SchemaSwitches : OverlayRoute
    data class Clipboard(val tab: Int = 0) : OverlayRoute
    data object ToolbarCustomize : OverlayRoute
    data class SplitWords(val text: String) : OverlayRoute
    data object Symbol : OverlayRoute
    data object Emoji : OverlayRoute
    data object Edit : OverlayRoute
}
