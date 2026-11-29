package com.deepseek.balance.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import java.util.Locale

/**
 * 金额数字滚动：每次 restartKey 变化时，先瞬间归零，再从 0 平滑过渡到 target。
 * 由刷新完成信号驱动，保证每次刷新后都播放完整的 0 → 当前值 动画。
 */
@Composable
internal fun AnimatedAmount(
    target: Double,
    style: TextStyle,
    color: Color,
    restartKey: Int,
    modifier: Modifier = Modifier,
    durationMs: Int = 700,
) {
    // 初值直接用当前 target（冷启动时是上次查询的缓存值），首帧不显示 0
    val animatable = remember { Animatable(target.toFloat()) }
    // 首次组合只对齐到当前值，不播「0 → 值」；只有 restartKey 变化（真实刷新）才滚动，
    // 否则冷启动会先滚到缓存值、刷新后再滚一次（用户反馈「滚两次」）
    val firstAppearance = remember { mutableStateOf(true) }
    LaunchedEffect(restartKey) {
        if (firstAppearance.value) {
            firstAppearance.value = false
            animatable.snapTo(target.toFloat())
        } else {
            animatable.snapTo(0f)
            animatable.animateTo(target.toFloat(), animationSpec = tween(durationMs))
        }
    }
    GlassText(
        text = String.format(Locale.US, "%.2f", animatable.value),
        modifier = modifier,
        style = style,
        color = color,
    )
}
