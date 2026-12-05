package com.kingzcheung.xime.ui.keyboard

import com.kingzcheung.xime.R

import com.kingzcheung.xime.i18n.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kingzcheung.xime.data.EmojiCategory
import com.kingzcheung.xime.data.EmojiData
import com.kingzcheung.xime.data.RecentUsageStore

/**
 * 表情面板：内置表情分类 + 最近使用。
 *
 * 插件表情分类随插件运行时一起移除，面板只渲染随包内置的数据。
 */
@Composable
fun EmojiKeyboardLayout(
    onEmojiSelect: (String) -> Unit,
    onImageEmojiSelect: ((String) -> Unit)? = null,
    onBack: () -> Unit,
    backgroundColor: Color,
    textColor: Color,
    accentColor: Color,
    bottomPaddingDp: Int = 0,
    modifier: Modifier = Modifier,
    /** 分类 tab 切换的振动钩子（emoji 点击/删除经 onEmojiSelect 由调用方统一振动）。 */
    onHapticFeedback: (() -> Unit)? = null,
) {
    @Suppress("UNUSED_PARAMETER")
    val unusedImageSelect = onImageEmojiSelect
    val context = LocalContext.current

    // 图标按钮容器色：surface 与 primary 的混合色调（带种子色但不过于强烈）
    val iconButtonContainer = androidx.compose.ui.graphics.lerp(
        MaterialTheme.colorScheme.surface,
        MaterialTheme.colorScheme.primary,
        0.15f
    )

    var selectedSubCategoryIndex by remember { mutableStateOf(0) }

    // 最近使用（LRU）：惰性排序——面板打开期间点按任何 emoji 只持久化使用记录，
    // 不重排当前 UI（最近使用页位置稳定，便于连续输入）。
    val recentEmojis = remember {
        RecentUsageStore.get(context, RecentUsageStore.KEY_RECENT_EMOJIS)
    }
    val recentCategory = EmojiCategory(name = tr(R.string.s_zuijinshiyong), icon = "🕘", emojis = recentEmojis)
    val categories = remember { listOf(recentCategory) + EmojiData.categories }

    BoxWithConstraints(modifier = modifier) {
        val isWide = maxWidth >= WIDE_CONTAINER_WIDTH
        val emojiColumns = gridColumnCount(maxWidth, targetCellWidth = 50.dp, minColumns = 8, maxColumns = 15)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor)
        ) {
            // 导航区：返回按钮
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(iconButtonContainer)
                        .tolerantClick { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowLeft,
                        contentDescription = tr(R.string.s_fanhui),
                        tint = textColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            val pagerState = rememberPagerState(
                initialPage = selectedSubCategoryIndex,
                pageCount = { categories.size }
            )

            LaunchedEffect(selectedSubCategoryIndex) {
                pagerState.animateScrollToPage(selectedSubCategoryIndex)
            }

            LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress) {
                if (!pagerState.isScrollInProgress) {
                    selectedSubCategoryIndex = pagerState.currentPage
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = if (isWide) 50.dp else 4.dp)
                    .padding(bottom = 4.dp)
            ) { pageIndex ->
                val category = categories[pageIndex]
                if (category.emojis.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tr(R.string.s_zanwuzuijinshiyong),
                            color = textColor.copy(alpha = 0.5f),
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(category.emojis.chunked(emojiColumns)) { rowEmojis ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                rowEmojis.forEach { emoji ->
                                    EmojiButton(
                                        emoji = emoji,
                                        onClick = {
                                            // 惰性排序：任何页点按都只持久化使用记录、不重排当前 UI
                                            RecentUsageStore.record(
                                                context, RecentUsageStore.KEY_RECENT_EMOJIS, emoji
                                            )
                                            onEmojiSelect(emoji)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(emojiColumns - rowEmojis.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // 底部：子分类 Tab + 删除按钮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(horizontal = if (isWide) 50.dp else 4.dp, vertical = 0.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    categories.forEachIndexed { index, category ->
                        EmojiCategoryTab(
                            icon = category.icon,
                            isSelected = index == selectedSubCategoryIndex,
                            onClick = {
                                onHapticFeedback?.invoke()
                                selectedSubCategoryIndex = index
                            },
                            backgroundColor = backgroundColor,
                            textColor = textColor,
                            selectedBackgroundColor = accentColor,
                            modifier = Modifier.widthIn(min = 36.dp)
                        )
                    }
                }

                KeyButton(
                    text = tr(R.string.s_shanchu),
                    onClick = { onEmojiSelect("delete") },
                    backgroundColor = backgroundColor,
                    textColor = textColor,
                    modifier = Modifier.width(48.dp),
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(if (isWide) 15.dp else bottomPaddingDp.dp))
        }
    }
}

@Composable
fun EmojiCategoryTab(
    icon: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    backgroundColor: Color,
    textColor: Color,
    selectedBackgroundColor: Color = textColor.copy(alpha = 0.15f),
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(
                if (isSelected) selectedBackgroundColor.copy(0.4f)
                else backgroundColor
            )
            .padding(horizontal = 5.dp)
            .tolerantClick(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = icon,
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun EmojiButton(
    emoji: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(4.dp))
            .tolerantClick(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = emoji,
            fontSize = 22.sp,
            textAlign = TextAlign.Center
        )
    }
}