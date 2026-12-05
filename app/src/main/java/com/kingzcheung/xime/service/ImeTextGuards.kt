package com.kingzcheung.xime.service

import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.widget.EditText

/**
 * 键盘内输入框的系统文本操作菜单屏蔽。
 *
 * 背景：HyperOS / MIUI 会把「短语（miuix.textaction.Phrases）」注进任意 EditText 的文本选择
 * 浮窗。该功能在部分机型上会去拉起一个并不存在的
 * `com.miui.phrase/com.miui.phrase.AddPhraseActivity`，抛 ActivityNotFoundException 并在
 * **主线程**崩掉所在进程；输入法进程一旦这样被杀，就会表现为"键盘彻底不出来、切一次应用
 * 才恢复"。
 *
 * 快捷发送表单是键盘里唯一的两处原生 EditText，也是我们进程内唯一能触发该入口的地方。
 * 这里让系统文本操作模式直接不创建：选中/长按仍然生效，光标仍可拖动，但不会再有那个
 * 带「短语」的浮窗，也就没有可能把我们整条输入法带崩的入口。
 */
internal fun EditText.disableSystemTextActionMode() {
    customSelectionActionModeCallback = object : ActionMode.Callback {
        override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean = false
        override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean = false
        override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean = false
        override fun onDestroyActionMode(mode: ActionMode?) = Unit
    }
}