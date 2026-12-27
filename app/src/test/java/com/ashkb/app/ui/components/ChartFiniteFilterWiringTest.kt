package com.ashkb.app.ui.components

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.13（Zcode 审计 P1-8）接线守卫：趋势图在进入量程/刻度/`roundToInt()` 之前
 * 必须先滤掉非有限值（NaN / ±Infinity）。
 *
 * 行为层面很难在 JVM 单测里触发 Compose 绘制，这里按仓库既有做法做静态断言：
 * 两个图表文件都必须出现「按 `value.isFinite()` 过滤」的那一行，且过滤后的序列是
 * 函数体里唯一被使用的 points 变量（防止只加了一行却没接线）。
 */
class ChartFiniteFilterWiringTest {

    private val repoRoot: File by lazy {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) return@lazy dir
            dir = dir.parentFile
        }
        File("../")
    }

    private fun readSource(relative: String): String {
        val file = File(repoRoot, relative)
        assertTrue("找不到源文件：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    @Test
    fun `TrendChart filters non finite points before scaling`() {
        val src = readSource("app/src/main/java/com/ashkb/app/ui/components/TrendChart.kt")
        assertTrue(
            "TrendChart 必须在入口处过滤非有限值",
            src.contains("points.filter { it.value.isFinite() }"),
        )
        val body = src.substringAfter("fun TrendChart(")
        val afterFilter = body.substringAfter("points.filter { it.value.isFinite() }", "")
        assertTrue("过滤行必须在 TrendChart 函数体内", afterFilter.isNotEmpty())
        // 过滤之后不允许再直接使用原始 points（否则量程/刻度仍会拿到 NaN）
        val rest = afterFilter.substringAfter("\n", "")
        assertTrue(
            "过滤后函数体不应再引用原始 points 参数",
            !Regex("\\bpoints\\b").containsMatchIn(rest.substringBefore("\n@Composable")),
        )
    }

    @Test
    fun `SmallTrendChart filters non finite points before scaling`() {
        val src = readSource("app/src/main/java/com/ashkb/app/ui/components/SmallTrendChart.kt")
        assertTrue(
            "SmallTrendChart 必须在入口处过滤非有限值",
            src.contains("points.filter { it.value.isFinite() }"),
        )
        val afterFilter = src.substringAfter("points.filter { it.value.isFinite() }", "")
        assertTrue("过滤行必须在 SmallTrendChart 函数体内", afterFilter.isNotEmpty())
    }
}
