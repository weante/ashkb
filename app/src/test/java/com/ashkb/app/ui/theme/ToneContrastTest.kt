package com.ashkb.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.19（P1-10 Token 层）：`StatusTone.accent()` 的对比度契约。
 *
 * 审计点名的边缘配对（原先都不在 verify-palette-contrast.ps1 的 on 角色配 container 那 18 对里）：
 *  - 浅色 accent() 压同色容器：Info 4.24、Brand 4.46、Success 4.45；
 *  - 深色 onSurfaceVariant（= Neutral/Brand 的 accent 原色）压 primaryContainer 3.85。
 * 修法是在 Tone.kt 把 accent() 收敛到「压在 10 个 M3 surface 角色 + 6 个 tone 容器上都 ≥ AA」，
 * 本测试把整张矩阵（两套主题 × 6 个 tone × 15 块底色）以及 colors() 的 6 对前景/底色钉住。
 */
class ToneContrastTest {

    private data class Theme(val name: String, val cs: ColorScheme, val cl: ClinicalColors)

    private val themes = listOf(
        Theme("浅色", LightColors, ClinicalLight),
        Theme("深色", DarkColors, ClinicalDark),
    )

    @Test
    fun `WCAG 基准值与审计原文数字对得上`() {
        // 黑白 21:1；自比 1:1；WCAG 官方示例 #777777 压白 4.48:1
        assertEquals(21f, contrastRatio(Color.White, Color.Black), 0.01f)
        assertEquals(1f, contrastRatio(Color(0xFF5A6B78), Color(0xFF5A6B78)), 0.0001f)
        assertEquals(4.48f, contrastRatio(Color(0xFF777777), Color.White), 0.01f)
        // 审计原文的四个原始数字（不收敛时的原色）：证明本测试量到的就是审计量到的那几对。
        assertEquals(4.24f, contrastRatio(LightColors.primary, LightColors.primaryContainer), 0.02f)
        assertEquals(4.46f, contrastRatio(LightColors.tertiary, LightColors.tertiaryContainer), 0.02f)
        assertEquals(4.45f, contrastRatio(ClinicalLight.success, ClinicalLight.successContainer), 0.02f)
        assertEquals(3.85f, contrastRatio(DarkColors.onSurfaceVariant, DarkColors.primaryContainer), 0.02f)
    }

    @Test
    fun `两套主题每个 accent 都压得住全部容器与表面`() {
        for (theme in themes) {
            val backgrounds = accentBackgrounds(theme.cs, theme.cl)
            // 10 个 M3 surface 角色 + primaryContainer/tertiaryContainer + 3 个临床容器（Neutral 容器即
            // surfaceContainerHigh、Brand 即 tertiaryContainer、Info 即 primaryContainer，均已在内）。
            assertEquals("${theme.name} accent 背景清单数量变了，请同步核对矩阵", 15, backgrounds.size)
            for (tone in StatusTone.values()) {
                val accent = toneAccent(tone, theme.cs, theme.cl)
                for (bg in backgrounds) {
                    val ratio = contrastRatio(accent, bg)
                    assertTrue(
                        "${theme.name} ${tone.name} 的 accent 压在底色上只有 ${ratio}:1（< $WCAG_AA_TEXT_CONTRAST）",
                        ratio >= WCAG_AA_TEXT_CONTRAST,
                    )
                }
            }
        }
    }

    @Test
    fun `两套主题每个 tone 的前景压自己容器都达到 AA`() {
        for (theme in themes) {
            for (tone in StatusTone.values()) {
                val (bg, fg) = toneColors(tone, theme.cs, theme.cl)
                val ratio = contrastRatio(fg, bg)
                assertTrue(
                    "${theme.name} ${tone.name} 的前景压容器只有 ${ratio}:1（< $WCAG_AA_TEXT_CONTRAST）",
                    ratio >= WCAG_AA_TEXT_CONTRAST,
                )
            }
        }
    }

    @Test
    fun `审计点名的边缘配对在调色板原值上确实不达标而 accent 结果达标`() {
        val namedBasePairs = listOf(
            "浅色 Info accent 压 primaryContainer" to contrastRatio(LightColors.primary, LightColors.primaryContainer),
            "浅色 Brand accent 压 tertiaryContainer" to contrastRatio(LightColors.tertiary, LightColors.tertiaryContainer),
            "浅色 Success accent 压 successContainer" to contrastRatio(ClinicalLight.success, ClinicalLight.successContainer),
            "深色 Neutral accent 原色压 primaryContainer" to
                contrastRatio(DarkColors.onSurfaceVariant, DarkColors.primaryContainer),
            "深色 Danger accent 压 primaryContainer" to contrastRatio(ClinicalDark.danger, DarkColors.primaryContainer),
        )
        namedBasePairs.forEach { (label, ratio) ->
            assertTrue("$label 原值应低于 AA（否则这条回归失去意义）：$ratio", ratio < WCAG_AA_TEXT_CONTRAST)
        }
        val namedFixedPairs = listOf(
            "浅色 Info" to contrastRatio(
                toneAccent(StatusTone.Info, LightColors, ClinicalLight),
                LightColors.primaryContainer,
            ),
            "浅色 Brand" to contrastRatio(
                toneAccent(StatusTone.Brand, LightColors, ClinicalLight),
                LightColors.tertiaryContainer,
            ),
            "浅色 Success" to contrastRatio(
                toneAccent(StatusTone.Success, LightColors, ClinicalLight),
                ClinicalLight.successContainer,
            ),
            "深色 Neutral" to contrastRatio(
                toneAccent(StatusTone.Neutral, DarkColors, ClinicalDark),
                DarkColors.primaryContainer,
            ),
            "深色 Danger" to contrastRatio(
                toneAccent(StatusTone.Danger, DarkColors, ClinicalDark),
                DarkColors.primaryContainer,
            ),
        )
        namedFixedPairs.forEach { (label, ratio) ->
            assertTrue("$label 收敛后应达到 AA：$ratio", ratio >= WCAG_AA_TEXT_CONTRAST)
        }
    }

    @Test
    fun `已达标的前景原样返回不达标才收敛且方向正确`() {
        val quiet = Color(0xFF0A6896)
        assertEquals("压白已 ≥4.5 的强调色不应被平白改色", quiet, ensureContrast(quiet, listOf(Color.White)))
        val loud = Color(0xFF777777)
        val fixedOnLight = ensureContrast(loud, listOf(Color.White))
        assertNotEquals(loud, fixedOnLight)
        assertTrue(contrastRatio(fixedOnLight, Color.White) >= WCAG_AA_TEXT_CONTRAST)

        // 深色底向白收敛（越调越亮），而不是往黑里调
        val darkSurface = Color(0xFF151D26)
        val muted = Color(0xFF333333)
        val fixedOnDark = ensureContrast(muted, listOf(darkSurface))
        assertTrue(relativeLuminance(fixedOnDark) > relativeLuminance(muted))
        assertTrue(contrastRatio(fixedOnDark, darkSurface) >= WCAG_AA_TEXT_CONTRAST)
    }
}
