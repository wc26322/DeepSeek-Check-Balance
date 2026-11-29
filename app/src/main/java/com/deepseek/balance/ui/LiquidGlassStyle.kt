package com.deepseek.balance.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect

import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.highlight.Highlight
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

import kotlin.math.sqrt

// 关闭亮度自适应时的玻璃文字颜色来源：跟随系统主题（现状）/ 固定深色字 / 固定浅色字
enum class GlassTextColorMode { FOLLOW_SYSTEM, DARK, LIGHT }

// 默认值 = 用户在真机上调定并确认的偏好（2026-11-30 按正式版实测参数更新）；「恢复默认」回到这一套
@Immutable
data class LiquidGlassTuning(
    val blurDp: Float = 4.405053f,
    val refractionHeightDp: Float = 11.964841f,
    val refractionAmountDp: Float = 18.045399f,
    val surfaceAlpha: Float = 0f,
    val chromaticAberration: Boolean = true,
    val cornerRadiusDp: Float = 36.014523f,
    val depthEffect: Boolean = true,
    val vibrancy: Boolean = true,
    // 背景亮度自适应强度（0 = 关闭）：玻璃按自身位置的壁纸明暗自动调整提亮/对比/模糊
    val adaptiveLuminance: Float = 1f,
    // 背景亮度自适应总开关：关闭后完全不注入自适应效果（玻璃 + 文字都不再跟随背景）
    val adaptiveEnabled: Boolean = true,
    // 提亮起效亮度（0.55~0.95）：亮度高于此值才做轻微提亮兜底
    val adaptiveThreshold: Float = ADAPTIVE_DEFAULT_BRIGHT_THRESHOLD,
    // 提亮最大幅度上限（0f~0.5f）：玻璃在极亮背景下的提亮峰值，由「提亮强度」滑块调节
    val adaptiveBrightnessMax: Float = 0.25f,
    // 自适应开启时的模糊基准（0f~8f）：独立于关闭自适应时的 blurDp，只影响自适应分支
    val adaptiveBaseBlurDp: Float = 1.9778409f,
    // 模糊随背景杂乱度的变化幅度（0f~1f）：1f = 完整 0.5~2.5 缩放，0f = 模糊恒等于基准值
    val adaptiveBlurStrength: Float = 1f,
    // 文字/图标反转点（0.35~0.65）：亮度高于此值用深色字，否则用浅色字
    val textFlipThreshold: Float = ADAPTIVE_DEFAULT_TEXT_FLIP,
    // 关闭自适应时的文字颜色模式；自适应开启时该字段不参与计算（由背景亮度决定）
    val textColorMode: GlassTextColorMode = GlassTextColorMode.FOLLOW_SYSTEM,
    // 文字描边宽度（0f~1.5f dp）：0 表示不描边
    val textOutlineWidthDp: Float = 0.7998404f,
) {
    companion object {
        fun officialClear() = LiquidGlassTuning(
            blurDp = 0f,
            refractionHeightDp = 16f,
            refractionAmountDp = 32f,
            surfaceAlpha = 0f,
            chromaticAberration = false,
            depthEffect = true,
        )
    }
}

val LocalLiquidGlassTuning = compositionLocalOf { LiquidGlassTuning() }

// snapshot state 驱动版本：引用稳定（rememberUpdatedState 提供），组件只读 State 对象、
// 在 shape/effects/onDrawSurface lambda 内读 .value —— 调参时组件不重组、drawBackdrop 的
// shapeProvider 不被替换，从根上消除"旧圆角残影"（与官方 playground 同一驱动方式）。
val LocalLiquidGlassTuningState = compositionLocalOf<State<LiquidGlassTuning>> { mutableStateOf(LiquidGlassTuning()) }

// 背景亮度图：由根层 AppBackground 生成（环境光斑解析计算 / 自定义壁纸缩略采样），
// 玻璃组件按自身屏幕矩形查询后驱动内容色与表面蒙层。null = 尚未就绪，组件保持原有静态外观。
internal val LocalBackdropLuminanceMap = compositionLocalOf<State<BackdropLuminanceMap?>> { mutableStateOf(null) }

@Composable
internal fun liquidGlassSurfaceColor(): Color {
    val tuning = LocalLiquidGlassTuning.current
    val alpha = if (isSystemInDarkTheme()) tuning.surfaceAlpha * 2f / 3f else tuning.surfaceAlpha
    return Color.White.copy(alpha = alpha)
}

internal fun liquidGlassSurfaceColorOf(tuning: LiquidGlassTuning, darkTheme: Boolean): Color {
    val alpha = if (darkTheme) tuning.surfaceAlpha * 2f / 3f else tuning.surfaceAlpha
    return Color.White.copy(alpha = alpha)
}

internal fun liquidGlassHighlight(): Highlight = Highlight.Ambient.copy(alpha = 0.12f)
internal const val DARK_CONTENT_REFERENCE_ARGB = 0xFF1B1B21
internal const val LIGHT_CONTENT_REFERENCE_ARGB = 0xFFE4E1E8

private val DarkContentReference = Color(DARK_CONTENT_REFERENCE_ARGB)
private val LightContentReference = Color(LIGHT_CONTENT_REFERENCE_ARGB)

internal const val LIGHT_ACCENT_PRIMARY_ARGB = 0xFF3A5BDF
internal const val LIGHT_ACCENT_ON_PRIMARY_ARGB = 0xFFFFFFFF
internal const val DARK_ACCENT_PRIMARY_ARGB = 0xFFB5C4FF
internal const val DARK_ACCENT_ON_PRIMARY_ARGB = 0xFF00206E
internal const val LIGHT_ACCENT_ERROR_ARGB = 0xFFBA1A1A
internal const val LIGHT_ACCENT_ON_ERROR_ARGB = 0xFFFFFFFF
internal const val DARK_ACCENT_ERROR_ARGB = 0xFFFFB4AB
internal const val DARK_ACCENT_ON_ERROR_ARGB = 0xFF690005

private val LightAccentPrimary = Color(LIGHT_ACCENT_PRIMARY_ARGB)
private val LightAccentOnPrimary = Color(LIGHT_ACCENT_ON_PRIMARY_ARGB)
private val DarkAccentPrimary = Color(DARK_ACCENT_PRIMARY_ARGB)
private val DarkAccentOnPrimary = Color(DARK_ACCENT_ON_PRIMARY_ARGB)
private val LightAccentError = Color(LIGHT_ACCENT_ERROR_ARGB)
private val LightAccentOnError = Color(LIGHT_ACCENT_ON_ERROR_ARGB)
private val DarkAccentError = Color(DARK_ACCENT_ERROR_ARGB)
private val DarkAccentOnError = Color(DARK_ACCENT_ON_ERROR_ARGB)

internal val LocalBackdropBackgroundLuminance = compositionLocalOf { 0.9f }

/**
 * 文字/图标色判定：按「玻璃之后的实际背景亮度」选色，而不是壁纸原始亮度。
 *
 * 两步：
 * 1. 先把壁纸亮度换算成实际观感亮度——加上玻璃提亮（colorControls.brightness），
 *    再叠上白色蒙层（surfaceAlpha）。否则玻璃提亮后该用深字的地方会被判成浅字。
 * 2. 以用户设定的反转点为首选；仅当首选色对比度极低（< 1.2，几乎看不清）时才兜底反向。
 */
internal fun glassContentColor(
    rawLuminance: Float,
    tuning: LiquidGlassTuning,
    darkTheme: Boolean,
    hysteresis: TextFlipHysteresis? = null,
): Color {
    if (!tuning.adaptiveEnabled) return themeContentColor(darkTheme, tuning.textColorMode)
    val backdrop = glassBackdropLuminance(rawLuminance, tuning, darkTheme)
    val preferDark = hysteresis?.resolve(backdrop, tuning.textFlipThreshold)
        ?: (backdrop > tuning.textFlipThreshold)
    return readableContentColor(backdrop, preferDark)
}

/** 玻璃之后观众实际看到的背景亮度（提亮 + 白色蒙层合成）：文字色与描边极性共用同一判定 */
internal fun glassBackdropLuminance(
    rawLuminance: Float,
    tuning: LiquidGlassTuning,
    darkTheme: Boolean,
): Float {
    val brightness = adaptiveGlassResponse(
        luminance = rawLuminance,
        detail = 1f, // 提亮与细节量无关，取 1 不影响结果
        brightnessMax = tuning.adaptiveBrightnessMax,
        brightThreshold = tuning.adaptiveThreshold,
        baseBlurDp = tuning.blurDp,
        blurStrength = tuning.adaptiveBlurStrength,
    ).brightness
    val surfaceAlpha = if (darkTheme) tuning.surfaceAlpha * 2f / 3f else tuning.surfaceAlpha
    return effectiveBackdropLuminance(rawLuminance, brightness, surfaceAlpha)
}

/**
 * 文字反转迟滞：亮度在反转点附近 ±[TEXT_FLIP_HYSTERESIS] 内时保持上一次选择，
 * 避免滚动时亮度微小抖动导致文字在深/浅之间反复切换。
 */
internal class TextFlipHysteresis {
    private var preferDark: Boolean? = null

    fun resolve(backdropLuminance: Float, flipThreshold: Float): Boolean {
        val previous = preferDark
        val next = if (previous != null &&
            abs(backdropLuminance - flipThreshold) < TEXT_FLIP_HYSTERESIS
        ) {
            previous
        } else {
            backdropLuminance > flipThreshold
        }
        preferDark = next
        return next
    }
}

private const val TEXT_FLIP_HYSTERESIS = 0.06f

// 状态稳定判定：目标连续这么久保持不变才真正切换。
// 滑动时采样值每帧抖动，直接驱动换色会让颜色在中间反复游走（用户反馈的「跳变」）。
private const val CONTENT_STATE_STABLE_MS = 200L

/** 玻璃文字配色：文字色与描边色由**同一进度**算出，任何时刻都互补配对 */
internal class GlassTextColors(val content: Color, val outline: Color)

/**
 * 稳定版文字配色。
 *
 * 关键点：文字色与描边色**不能各自独立动画**——描边极性是二值判断，单独算会在文字色
 * 跨过中点的某一帧「啪」地对调（用户反馈的跳变）。这里用一个共享进度 p 同时算出两色：
 * p=0 浅色字（白字黑边），p=1 深色字（黑字白边），过程中两者互补渐变、同帧开始同帧结束。
 *
 * 输入必须是**已平滑**的背景亮度（`GlassAdaptiveState.luminance`），目标状态再经
 * [CONTENT_STATE_STABLE_MS] 稳定判定，避免滑动抖动直接驱动换色。
 */
@Composable
internal fun rememberStableGlassColors(
    rawLuminance: Float,
    tuning: LiquidGlassTuning,
    darkTheme: Boolean,
    hysteresis: TextFlipHysteresis,
): GlassTextColors {
    val targetIsDark = glassContentColor(rawLuminance, tuning, darkTheme, hysteresis).luminance() < 0.5f
    var stableIsDark by remember { mutableStateOf(targetIsDark) }
    LaunchedEffect(targetIsDark) {
        delay(CONTENT_STATE_STABLE_MS)
        stableIsDark = targetIsDark
    }
    val progress = animateFloatAsState(
        targetValue = if (stableIsDark) 1f else 0f,
        animationSpec = tween(ADAPTIVE_LUMINANCE_ANIM_MS),
        label = "glassTextProgress",
    ).value
    return GlassTextColors(
        content = lerp(LightContentReference, DarkContentReference, progress),
        outline = lerp(DarkContentReference, LightContentReference, progress)
            .copy(alpha = GLASS_OUTLINE_ALPHA),
    )
}

/** 玻璃之后观众实际看到的背景亮度：提亮 → 白色蒙层合成 */
internal fun effectiveBackdropLuminance(
    rawLuminance: Float,
    brightness: Float,
    surfaceAlpha: Float,
): Float {
    val brightened = (rawLuminance + brightness).coerceIn(0f, 1f)
    return (brightened + (1f - brightened) * surfaceAlpha).coerceIn(0f, 1f)
}

/** 按反转点选深/浅字；仅当首选色对比度低于 1.2（几乎看不清）时才兜底反向 */
internal fun readableContentColor(backdropLuminance: Float, preferDark: Boolean): Color {
    val primary = if (preferDark) DarkContentReference else LightContentReference
    val alternative = if (preferDark) LightContentReference else DarkContentReference
    val primaryContrast = contrastRatio(primary.luminance(), backdropLuminance)
    if (primaryContrast >= MIN_CONTENT_CONTRAST) return primary
    val alternativeContrast = contrastRatio(alternative.luminance(), backdropLuminance)
    return if (alternativeContrast > primaryContrast) alternative else primary
}

// 文字描边：深色字配浅色描边、浅色字配深色描边，在背景局部极值（小黑点/亮斑）上
// 靠实色轮廓保持边缘锐利——用 Stroke 绘制，不用模糊阴影，避免整行文字发虚。
internal const val GLASS_OUTLINE_ALPHA = 0.85f
internal const val GLASS_OUTLINE_DEFAULT_WIDTH_DP = 0.35f

/**
 * 描边极性判定：**深色字配浅描边**（true）/ 浅色字配深描边（false）。
 *
 * 必须用最终文字色判定，不能单独按背景亮度算：文字色经过 `TextFlipHysteresis` 迟滞，
 * 在阈值附近可能与裸算的背景亮度结论相反，那样会得到「黑字 + 黑描边」（整块更黑）。
 */
internal fun isDarkGlassText(contentColor: Color): Boolean = contentColor.luminance() < 0.5f

/** 非组合场景（Canvas 画字等）用的静态描边：极性按内容色固定，透明度恒定不衰减 */
internal fun glassTextOutline(contentColor: Color, widthDp: Float): GlassTextOutline? {
    if (widthDp <= 0f) return null
    val base = if (isDarkGlassText(contentColor)) LightContentReference else DarkContentReference
    return GlassTextOutline(color = base.copy(alpha = GLASS_OUTLINE_ALPHA), width = widthDp.dp)
}

private fun contrastRatio(foreground: Float, background: Float): Float {
    val lighter = max(foreground, background)
    val darker = min(foreground, background)
    return (lighter + 0.05f) / (darker + 0.05f)
}

// 对比度兜底下限：仅当首选色对比度低于此值（几乎看不清）才反向，避免压制用户的「文字反转点」
private const val MIN_CONTENT_CONTRAST = 1.2f

internal fun adaptiveContentColor(
    backgroundLuminance: Float,
    flipThreshold: Float = ADAPTIVE_DEFAULT_TEXT_FLIP,
): Color = if (backgroundLuminance > flipThreshold) DarkContentReference else LightContentReference

/** 关闭亮度自适应时使用的固定内容色：跟随应用主题，不跟随背景 */
internal fun themeContentColor(darkTheme: Boolean, mode: GlassTextColorMode): Color = when (mode) {
    GlassTextColorMode.DARK -> DarkContentReference
    GlassTextColorMode.LIGHT -> LightContentReference
    GlassTextColorMode.FOLLOW_SYSTEM -> if (darkTheme) LightContentReference else DarkContentReference
}

internal fun adaptiveSecondaryContentColor(
    backgroundLuminance: Float,
    flipThreshold: Float = ADAPTIVE_DEFAULT_TEXT_FLIP,
): Color = adaptiveContentColor(backgroundLuminance, flipThreshold).copy(alpha = 0.72f)

// ============================================================================
// 背景亮度自适应（参考官方 AdaptiveLuminanceGlass）：由壁纸亮度图驱动玻璃本体的
// colorControls 与模糊，而不是像官方 demo 那样每帧回读玻璃自身渲染结果（GPU→CPU，
// 本项目同屏 4 张卡 + RenderThread 已是瓶颈，不可照搬）。
// 与官方配方同构：先做 sign(n)·n² 的对比强化，亮侧「洗白」（提亮 + 降对比 + 加模糊），
// 暗侧只轻微压暗（不加亮，保留深色壁纸下的通透感）。
//
// 模糊用「比例缩放」而不是加减：滑块值仍是唯一基准（拉 0 = 完全不糊），自适应只在该
// 基准上放大/缩小。曲线形状与官方 demo 一致（官方是亮 8→16dp ×2、暗 8→2dp ×0.25）。
// ============================================================================

internal data class AdaptiveGlassResponse(
    val brightness: Float,
    val contrast: Float,
    /** 最终模糊半径（dp）：自适应开启时在滑块基准上按细节量温和缩放，关闭时等于滑块值 */
    val blurDp: Float,
)

private val NeutralGlassResponse = AdaptiveGlassResponse(0f, 1f, 0f)

/**
 * 由亮度与细节量计算玻璃响应。
 *
 * 策略（"可读性优先、质感克制"）：
 * - 模糊：**背景模糊滑块值 × 细节量**。滑块即"最杂乱背景的模糊上限"，纯色/柔和背景自动趋近 0。
 *   模糊不改变平均亮度，是"效果 ÷ 跳变风险"最高的参数。
 * - 提亮：只在极亮背景（> 提亮起效亮度，默认 0.70）出动，峰值由「提亮强度」滑块（默认 25%）决定，仅作浅背景兜底。
 * - 对比度恒 1（不改）：它是"洗白感"和"多卡不一致"的主要来源。
 * - 暗侧完全不响应，保留深色壁纸下的通透。
 *
 * 本函数必须连续（调用方对亮度/细节做动画过渡），不能阶梯量化。
 */
internal fun adaptiveGlassResponse(
    luminance: Float?,
    detail: Float,
    brightnessMax: Float,
    brightThreshold: Float,
    baseBlurDp: Float,
    blurStrength: Float,
): AdaptiveGlassResponse {
    if (luminance == null) return NeutralGlassResponse.copy(blurDp = baseBlurDp)
    val brightness = if (luminance > brightThreshold) {
        val n = ((luminance - brightThreshold) / (1f - brightThreshold)).coerceIn(0f, 1f)
        // smoothstep：两端斜率为 0，阈值处从 0 平滑起步，消除 √n 在阈值附近的突跳
        brightnessMax * (n * n * (3f - 2f * n))
    } else {
        0f
    }
    // 模糊以基准值做缩放：纯色背景 ×0.5，最杂乱 ×2.5，基准拉 0 仍不糊；
    // blurStrength 按比例收窄这段区间（0 = 完全不缩放，1 = 完整幅度）
    val fullScale = ADAPTIVE_BLUR_MIN_SCALE +
        (ADAPTIVE_BLUR_MAX_SCALE - ADAPTIVE_BLUR_MIN_SCALE) * detail.coerceIn(0f, 1f)
    val blurScale = 1f + blurStrength.coerceIn(0f, 1f) * (fullScale - 1f)
    val blurDp = baseBlurDp * blurScale
    return AdaptiveGlassResponse(
        brightness = brightness,
        contrast = 1f,
        blurDp = blurDp,
    )
}

internal const val ADAPTIVE_MIN_BRIGHT_THRESHOLD = 0.55f
internal const val ADAPTIVE_MAX_BRIGHT_THRESHOLD = 0.95f
internal const val ADAPTIVE_DEFAULT_BRIGHT_THRESHOLD = 0.70f
internal const val ADAPTIVE_MIN_TEXT_FLIP = 0.35f
internal const val ADAPTIVE_MAX_TEXT_FLIP = 0.65f
internal const val ADAPTIVE_DEFAULT_TEXT_FLIP = 0.50f


// 自适应模糊相对基础模糊的缩放倍率：基础模糊是唯一基准（拉 0 = 完全不糊），细节量只在其上放大/收窄
internal const val ADAPTIVE_BLUR_MIN_SCALE = 0.5f
internal const val ADAPTIVE_BLUR_MAX_SCALE = 2.5f
// 亮度/细节平滑追赶时长：目标连续更新时由 animateFloatAsState 从当前显示值追赶，不回跳不量化
internal const val ADAPTIVE_LUMINANCE_ANIM_MS = 500
internal const val ADAPTIVE_DETAIL_ANIM_MS = 500

// ============================================================================
// 玻璃自适应状态：卡片 / 按钮 / 弹窗背板 / 顶栏共用同一套取样与亮度动画，
// 保证同一片背景上所有玻璃面（提亮、对比、模糊倍率）反应一致。
// ============================================================================

internal class GlassAdaptiveState internal constructor(
    internal val samplingOrigin: GlassSamplingOrigin?,
    internal val luminance: State<Float>,
    internal val detail: State<Float>,
    internal val tracker: GlassLuminanceTracker,
)

@Composable
internal fun rememberGlassAdaptiveState(): GlassAdaptiveState {
    val origin = LocalGlassSamplingOrigin.current
    // 首帧兜底用「页面平均亮度」，避免从极端的 0.9/0.1 起步再回弹
    val pageLuminance = LocalBackdropBackgroundLuminance.current
    val tracker = remember { GlassLuminanceTracker() }
    val sample = rememberGlassLuminanceSample(tracker)
    // 去量化 + animateFloatAsState：目标连续更新时从当前显示值平滑追赶，不回跳、不重启瞬跳
    val luminance = animateFloatAsState(
        targetValue = sample?.luminance ?: pageLuminance,
        animationSpec = tween(durationMillis = ADAPTIVE_LUMINANCE_ANIM_MS),
        label = "glassAdaptiveLuminance",
    )
    val detail = animateFloatAsState(
        targetValue = sample?.detail ?: 1f,
        animationSpec = tween(durationMillis = ADAPTIVE_DETAIL_ANIM_MS),
        label = "glassAdaptiveDetail",
    )
    return remember(origin) { GlassAdaptiveState(origin, luminance, detail, tracker) }
}

/** 挂到玻璃组件本体上：按页面坐标记录取样矩形（排除整页滑动位移）。 */
internal fun Modifier.glassAdaptiveBounds(state: GlassAdaptiveState): Modifier =
    onGloballyPositioned { coordinates ->
        val origin = state.samplingOrigin?.coordinates
        // clipBounds = false：卡片被滚动容器裁剪时仍取完整矩形。
        // 用默认值 true 会让取样区域随滚动缩小/偏移，文字色与描边跟着漂移。
        state.tracker.bounds = origin?.localBoundingBoxOf(coordinates, clipBounds = false)
            ?: coordinates.boundsInRoot()
    }

/** 当前亮度/细节量对应的玻璃响应；只在绘制阶段调用（读动画值不触发重组）。 */
internal fun GlassAdaptiveState.response(tuning: LiquidGlassTuning): AdaptiveGlassResponse =
    if (!tuning.adaptiveEnabled) {
        // 关闭自适应：模糊完全由「背景模糊」滑块决定
        NeutralGlassResponse.copy(blurDp = tuning.blurDp)
    } else {
        adaptiveGlassResponse(
            luminance = luminance.value,
            detail = detail.value,
            brightnessMax = tuning.adaptiveBrightnessMax,
            brightThreshold = tuning.adaptiveThreshold,
            baseBlurDp = tuning.adaptiveBaseBlurDp,
            blurStrength = tuning.adaptiveBlurStrength,
        )
    }

internal class GlassLuminanceTracker {
    var bounds by mutableStateOf<Rect?>(null)
}

@Composable
internal fun rememberGlassLuminanceSample(luminanceTracker: GlassLuminanceTracker): LuminanceSample? {
    val map = LocalBackdropLuminanceMap.current.value
    val windowSize = LocalWindowInfo.current.containerSize
    return remember(luminanceTracker.bounds, map, windowSize) {
        val bounds = luminanceTracker.bounds ?: return@remember null
        if (map == null || windowSize.width <= 0 || windowSize.height <= 0) return@remember null
        val width = windowSize.width.toFloat()
        val height = windowSize.height.toFloat()
        val raw = map.sample(
            leftFraction = bounds.left / width,
            topFraction = bounds.top / height,
            rightFraction = bounds.right / width,
            bottomFraction = bounds.bottom / height,
        )
        LuminanceSample(raw.luminance, raw.chroma, raw.detail)
    }
}

/**
 * 顶栏等只有取样器的场景：先平滑亮度，再走与卡片完全相同的
 * 「稳定判定 + 共享进度」配色链路，保证玻璃与文字节奏一致。
 */
@Composable
internal fun rememberAdaptiveGlassColors(luminanceTracker: GlassLuminanceTracker): GlassTextColors {
    val sample = rememberGlassLuminanceSample(luminanceTracker)
    val fallback = LocalBackdropBackgroundLuminance.current
    val smoothedLuminance = animateFloatAsState(
        targetValue = sample?.luminance ?: fallback,
        animationSpec = tween(durationMillis = ADAPTIVE_LUMINANCE_ANIM_MS),
        label = "glassContentLuminance",
    ).value
    return rememberStableGlassColors(
        rawLuminance = smoothedLuminance,
        tuning = LocalLiquidGlassTuning.current,
        darkTheme = isSystemInDarkTheme(),
        hysteresis = remember { TextFlipHysteresis() },
    )
}

internal val LocalLiquidSecondaryContentColor = compositionLocalOf<Color?> { null }

@Composable
internal fun liquidSecondaryContentColor(): Color =
    LocalLiquidSecondaryContentColor.current ?: MaterialTheme.colorScheme.onSurfaceVariant

@Composable
internal fun GlobalAdaptiveGlassTheme(
    backgroundLuminance: Float?,
    content: @Composable () -> Unit,
) {
    val fallbackLuminance = LocalBackdropBackgroundLuminance.current
    val tuning = LocalLiquidGlassTuning.current
    val luminance = backgroundLuminance ?: fallbackLuminance
    val hysteresis = remember { TextFlipHysteresis() }
    // 与卡片同一套「稳定判定 + 共享进度」链路：文字与描边永远互补配对
    val textColors = rememberStableGlassColors(
        rawLuminance = luminance,
        tuning = tuning,
        darkTheme = isSystemInDarkTheme(),
        hysteresis = hysteresis,
    )
    val primaryContentColor = textColors.content
    val secondaryContentColor = primaryContentColor.copy(alpha = 0.8f)
    val scheme = MaterialTheme.colorScheme
    val backgroundIsLight = luminance > tuning.textFlipThreshold
    val themeIsDark = scheme.onSurface.luminance() > 0.5f
    val accentConflicts = tuning.adaptiveEnabled && backgroundIsLight == themeIsDark

    // 强调色/错误色同样走 500ms 过渡，避免跨阈值瞬间换色
    val adaptivePrimary = animateColorAsState(
        targetValue = when {
            !accentConflicts -> scheme.primary
            backgroundIsLight -> LightAccentPrimary
            else -> DarkAccentPrimary
        },
        animationSpec = tween(ADAPTIVE_LUMINANCE_ANIM_MS),
        label = "globalGlassPrimary",
    ).value
    val adaptiveOnPrimary = animateColorAsState(
        targetValue = when {
            !accentConflicts -> scheme.onPrimary
            backgroundIsLight -> LightAccentOnPrimary
            else -> DarkAccentOnPrimary
        },
        animationSpec = tween(ADAPTIVE_LUMINANCE_ANIM_MS),
        label = "globalGlassOnPrimary",
    ).value
    val adaptiveError = animateColorAsState(
        targetValue = when {
            !accentConflicts -> scheme.error
            backgroundIsLight -> LightAccentError
            else -> DarkAccentError
        },
        animationSpec = tween(ADAPTIVE_LUMINANCE_ANIM_MS),
        label = "globalGlassError",
    ).value
    val adaptiveOnError = animateColorAsState(
        targetValue = when {
            !accentConflicts -> scheme.onError
            backgroundIsLight -> LightAccentOnError
            else -> DarkAccentOnError
        },
        animationSpec = tween(ADAPTIVE_LUMINANCE_ANIM_MS),
        label = "globalGlassOnError",
    ).value
    MaterialTheme(
        colorScheme = scheme.copy(
            onSurface = primaryContentColor,
            onBackground = primaryContentColor,
            onSurfaceVariant = secondaryContentColor,
            primary = adaptivePrimary,
            onPrimary = adaptiveOnPrimary,
            error = adaptiveError,
            onError = adaptiveOnError,
        ),
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        motionScheme = MaterialTheme.motionScheme,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides primaryContentColor,
            LocalLiquidSecondaryContentColor provides secondaryContentColor,
            LocalBackdropBackgroundLuminance provides luminance,
            LocalGlassOutlineColor provides textColors.outline,
            LocalGlassOutlineWidth provides
                LocalLiquidGlassTuning.current.textOutlineWidthDp.takeIf { it > 0f }?.dp,
        ) {
            content()
        }
    }
}