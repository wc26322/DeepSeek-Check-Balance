package com.deepseek.balance.ui

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import kotlin.math.abs

/**
 * 玻璃文字描边配置：在字形轮廓外侧画一圈实色描边（不是模糊阴影），
 * 保证背景局部亮/暗时文字边缘依旧锐利。
 * 描边只在字形外侧可见——内侧一半会被文字本身的填充覆盖。
 */
internal data class GlassTextOutline(
    val color: Color,
    /** 单侧描边宽度（最终 Stroke = 2 倍，另一半被字填充盖住） */
    val width: Dp,
)

internal val LocalGlassOutlineWidth = compositionLocalOf<Dp?> { null }

/**
 * 作用域下发的描边色：与文字色由**同一进度**算出（`rememberStableGlassColors`），
 * 因此永远互补配对、同帧过渡。为 null 时 `GlassText` 退化为按自身文字色即时推导。
 */
internal val LocalGlassOutlineColor = compositionLocalOf<Color?> { null }

/**
 * 统一玻璃文字作用域：文字色、次要文字色、描边色与描边宽度。
 *
 * `colors` 必须来自 `rememberStableGlassColors` / `rememberAdaptiveGlassColors`，
 * 不能在这里用文字色现推描边——那会让描边在文字色跨中点的某一帧硬切（跳变）。
 */
@Composable
internal fun ProvideGlassContent(
    colors: GlassTextColors,
    content: @Composable () -> Unit,
) {
    val widthDp = LocalLiquidGlassTuning.current.textOutlineWidthDp
    CompositionLocalProvider(
        LocalContentColor provides colors.content,
        LocalLiquidSecondaryContentColor provides colors.content.copy(alpha = 0.8f),
        LocalGlassOutlineColor provides colors.outline,
        LocalGlassOutlineWidth provides if (widthDp > 0f) widthDp.dp else null,
        content = content,
    )
}

/** 描边宽度基准字号：不超过该字号按 1× 处理，更大字号按比例加粗（上限 3×） */
private const val OUTLINE_BASE_FONT_SP = 14f
private const val OUTLINE_MAX_SCALE = 3f

/**
 * 描边实际宽度 = 用户滑块基准 × 字号比例。
 * 固定 dp 的描边在大字号（余额金额 45sp）上比例过细、几乎不可见，故按字号放大。
 */
private fun scaledOutlineWidth(
    baseDp: Float,
    fontSize: TextUnit,
    style: TextStyle,
): Float {
    val resolved = if (fontSize.isSpecified) fontSize else style.fontSize
    val scale = if (resolved.isSpecified) {
        (resolved.value / OUTLINE_BASE_FONT_SP).coerceIn(1f, OUTLINE_MAX_SCALE)
    } else {
        1f
    }
    return baseDp * scale
}

/** 文字实际渲染色：显式 color 优先，其次 Text 样式，最后 LocalContentColor */
@Composable
private fun resolvedTextColor(color: Color, style: TextStyle): Color =
    color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } }

/** 统一按钮文字色：跟随玻璃自适应内容色，不用主题强调色（全站文字只保留黑白） */
@Composable
internal fun glassTextButtonColors() = ButtonDefaults.textButtonColors(
    contentColor = LocalContentColor.current,
    disabledContentColor = LocalContentColor.current.copy(alpha = 0.4f),
)

@Composable
internal fun glassOutlinedButtonColors() = ButtonDefaults.outlinedButtonColors(
    contentColor = LocalContentColor.current,
    disabledContentColor = LocalContentColor.current.copy(alpha = 0.4f),
)

/** 不进入快照的布局结果持有者：避免 onTextLayout 触发额外重组 */
private class TextLayoutHolder {
    var value: TextLayoutResult? = null
}

@Composable
fun GlassText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    val outlineBaseDp = LocalGlassOutlineWidth.current
    val scopedOutlineColor = LocalGlassOutlineColor.current
    val scopeContentColor = LocalContentColor.current
    val textColor = resolvedTextColor(color, style)
    val outline = outlineBaseDp?.let { base ->
        val width = scaledOutlineWidth(base.value, fontSize, style)
        // 作用域描边只在与作用域文字色同源时可用；若调用方显式传入明显不同的颜色
        // （典型错误：在 LiquidCard 外读 LocalContentColor 再传进来），作用域描边可能与
        // 实际文字色同极性，拼出「黑字 + 黑边」；此时按实际文字色推导兜底。
        val sameSource = abs(textColor.luminance() - scopeContentColor.luminance()) < 0.25f
        scopedOutlineColor?.takeIf { sameSource }?.let { GlassTextOutline(it, width.dp) }
            ?: glassTextOutline(textColor, width)
    }
    val holder = remember { TextLayoutHolder() }
    Text(
        text = text,
        modifier = if (outline == null) modifier else modifier.drawBehind {
            val layout = holder.value ?: return@drawBehind
            drawText(
                textLayoutResult = layout,
                color = outline.color,
                drawStyle = Stroke(
                    width = outline.width.toPx() * 2f,
                    join = StrokeJoin.Round,
                ),
            )
        },
        color = textColor,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = {
            holder.value = it
            onTextLayout?.invoke(it)
        },
        style = style,
    )
}

@Composable
fun GlassText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    val outlineBaseDp = LocalGlassOutlineWidth.current
    val scopedOutlineColor = LocalGlassOutlineColor.current
    val scopeContentColor = LocalContentColor.current
    val textColor = resolvedTextColor(color, style)
    val outline = outlineBaseDp?.let { base ->
        val width = scaledOutlineWidth(base.value, fontSize, style)
        // 作用域描边只在与作用域文字色同源时可用；若调用方显式传入明显不同的颜色
        // （典型错误：在 LiquidCard 外读 LocalContentColor 再传进来），作用域描边可能与
        // 实际文字色同极性，拼出「黑字 + 黑边」；此时按实际文字色推导兜底。
        val sameSource = abs(textColor.luminance() - scopeContentColor.luminance()) < 0.25f
        scopedOutlineColor?.takeIf { sameSource }?.let { GlassTextOutline(it, width.dp) }
            ?: glassTextOutline(textColor, width)
    }
    val holder = remember { TextLayoutHolder() }
    Text(
        text = text,
        modifier = if (outline == null) modifier else modifier.drawBehind {
            val layout = holder.value ?: return@drawBehind
            drawText(
                textLayoutResult = layout,
                color = outline.color,
                drawStyle = Stroke(
                    width = outline.width.toPx() * 2f,
                    join = StrokeJoin.Round,
                ),
            )
        },
        color = textColor,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = {
            holder.value = it
            onTextLayout?.invoke(it)
        },
        style = style,
    )
}
