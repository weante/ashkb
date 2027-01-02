package com.ashkb.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/** 全 App 统一的语义色调。解析函数只在本文件实现，禁止各屏幕自己写 `when (tone)`。 */
enum class StatusTone { Neutral, Brand, Info, Success, Warning, Danger }

/** WCAG AA 小字号文本的对比度下限。 */
internal const val WCAG_AA_TEXT_CONTRAST = 4.5f

/** 收敛时多留的余量：8 位量化与浮点误差可能把刚好 4.50 的配色压回线下。 */
private const val CONTRAST_MARGIN = 0.05f
private const val MIX_STEPS = 100

// WCAG 2.x 相对亮度（sRGB）：通道线性化分界、公式常数、R/G/B 加权系数与亮度偏移。
private const val LINEAR_THRESHOLD = 0.03928f
private const val LINEAR_DIVISOR = 12.92f
private const val LINEAR_OFFSET = 0.055f
private const val LINEAR_SCALE = 1.055f
private const val LINEAR_EXPONENT = 2.4f
private const val LUM_R = 0.2126f
private const val LUM_G = 0.7152f
private const val LUM_B = 0.0722f
private const val LUM_OFFSET = 0.05f
private const val DARK_BACKDROP_LUMINANCE = 0.5f

/** 容器底色 → 容器上的前景色。 */
@Composable
@ReadOnlyComposable
fun StatusTone.colors(): Pair<Color, Color> = toneColors(this, MaterialTheme.colorScheme, Clinical.colors)

/** [colors] 的纯函数实现：单测直接喂 [LightColors]/[DarkColors] 校验前景/底色对。 */
internal fun toneColors(tone: StatusTone, cs: ColorScheme, cl: ClinicalColors): Pair<Color, Color> = when (tone) {
    // 审核卡 C2-09：中性胶囊原为 onSurfaceVariant（5A6B78）压在 surfaceContainerHighest（E2E8ED）上，
    // 浅色主题对比度 4.46:1，低于 WCAG AA 小字号 4.5:1（verify-palette-contrast.ps1 只校验 M3 的
    // on*/container 标准配对，这一对不在其中）。底色降一档到 surfaceContainerHigh：浅色 4.85:1、深色 6.67:1。
    StatusTone.Neutral -> cs.surfaceContainerHigh to cs.onSurfaceVariant
    StatusTone.Brand -> cs.tertiaryContainer to cs.onTertiaryContainer
    StatusTone.Info -> cs.primaryContainer to cs.onPrimaryContainer
    StatusTone.Success -> cl.successContainer to cl.onSuccessContainer
    StatusTone.Warning -> cl.warningContainer to cl.onWarningContainer
    StatusTone.Danger -> cl.dangerContainer to cl.onDangerContainer
}

/**
 * 前景强调色：图标、左侧色条、文字强调。
 *
 * v1.3.19（P1-10 Token 层）：返回值保证压在 M3 的十个 surface 角色和全部 [colors] 容器上都 ≥ WCAG AA
 * 4.5:1 —— 原色不达标时，浅底向黑、深底向白按 1% 步进收敛（达标即原样返回）。审计点名的
 * 「浅色 accent() 压同色容器 Info 4.24 / Brand 4.46 / Success 4.45」和「深色 onSurfaceVariant 压
 * primaryContainer 3.85」都由这条收敛消掉：深色 Neutral/Brand 的 accent() 因此不再等于
 * onSurfaceVariant。要拿 scheme 原色请直接用 MaterialTheme.colorScheme 的角色。
 */
@Composable
@ReadOnlyComposable
fun StatusTone.accent(): Color {
    val cs = MaterialTheme.colorScheme
    val cl = Clinical.colors
    return toneAccent(this, cs, cl)
}

/** 原始强调色（未收敛）：浅色 Brand 与 Neutral 同为 onSurfaceVariant（设计稿的灰蓝品牌色）。 */
private fun toneAccentBase(tone: StatusTone, cs: ColorScheme, cl: ClinicalColors): Color = when (tone) {
    StatusTone.Neutral -> cs.onSurfaceVariant
    StatusTone.Brand -> cs.tertiary
    StatusTone.Info -> cs.primary
    StatusTone.Success -> cl.success
    StatusTone.Warning -> cl.warning
    StatusTone.Danger -> cl.danger
}

/** [accent] 的纯函数实现：单测直接喂 [LightColors]/[DarkColors] 校验整张矩阵。 */
internal fun toneAccent(tone: StatusTone, cs: ColorScheme, cl: ClinicalColors): Color =
    ensureContrast(toneAccentBase(tone, cs, cl), accentBackgrounds(cs, cl))

/**
 * accent() 必须压得住的全部底色：M3 的十个 surface 角色 + 六个 [StatusTone] 容器。
 * Neutral 容器 = surfaceContainerHigh、Brand = tertiaryContainer、Info = primaryContainer，
 * Success/Warning/Danger 三色容器来自 [ClinicalColors]。
 */
internal fun accentBackgrounds(cs: ColorScheme, cl: ClinicalColors): List<Color> = listOf(
    cs.surface, cs.background, cs.surfaceVariant,
    cs.surfaceContainerLowest, cs.surfaceContainerLow, cs.surfaceContainer,
    cs.surfaceContainerHigh, cs.surfaceContainerHighest, cs.surfaceDim, cs.surfaceBright,
    cs.primaryContainer, cs.tertiaryContainer,
    cl.successContainer, cl.warningContainer, cl.dangerContainer,
)

/** WCAG 相对亮度（sRGB 通道线性化后的加权和）。 */
internal fun relativeLuminance(color: Color): Float {
    fun linear(channel: Float): Float =
        if (channel <= LINEAR_THRESHOLD) channel / LINEAR_DIVISOR
        else ((channel + LINEAR_OFFSET) / LINEAR_SCALE).pow(LINEAR_EXPONENT)
    return LUM_R * linear(color.red) + LUM_G * linear(color.green) + LUM_B * linear(color.blue)
}

/** WCAG 对比度 (L1 + 0.05) / (L2 + 0.05)，范围 1..21。 */
internal fun contrastRatio(a: Color, b: Color): Float {
    val la = relativeLuminance(a) + LUM_OFFSET
    val lb = relativeLuminance(b) + LUM_OFFSET
    return if (la >= lb) la / lb else lb / la
}

/** [color] 是否在每一块 [backgrounds] 上都达到 [required]。 */
private fun passes(color: Color, backgrounds: List<Color>, required: Float): Boolean =
    backgrounds.all { contrastRatio(color, it) >= required }

/**
 * 把 [base] 收敛到压在 [backgrounds] 每一块上都 ≥ AA（多留 [CONTRAST_MARGIN] 余量）：
 * 深底向白混、浅底向黑混，按 1% 步进；一条路走不通再试反方向。
 * 已达标原样返回；极端情况下返回纯黑/纯白里更可读的那个。
 */
internal fun ensureContrast(base: Color, backgrounds: List<Color>): Color {
    val required = WCAG_AA_TEXT_CONTRAST + CONTRAST_MARGIN
    if (passes(base, backgrounds, required)) return base
    val darkBackdrop = backgrounds.sortedBy { relativeLuminance(it) }[backgrounds.size / 2].let {
        relativeLuminance(it) < DARK_BACKDROP_LUMINANCE
    }
    val directions = if (darkBackdrop) listOf(Color.White, Color.Black) else listOf(Color.Black, Color.White)
    for (target in directions) {
        for (percent in 1..MIX_STEPS) {
            val t = percent / MIX_STEPS.toFloat()
            val candidate = Color(
                red = base.red + (target.red - base.red) * t,
                green = base.green + (target.green - base.green) * t,
                blue = base.blue + (target.blue - base.blue) * t,
                alpha = base.alpha,
            )
            if (passes(candidate, backgrounds, required)) return candidate
        }
    }
    return if (passes(Color.Black, backgrounds, required)) Color.Black else Color.White
}

/** 容器底色（只要背景不要前景时用）。 */
@Composable
@ReadOnlyComposable
fun StatusTone.container(): Color = colors().first

/** 容器上的前景色。 */
@Composable
@ReadOnlyComposable
fun StatusTone.onContainer(): Color = colors().second
