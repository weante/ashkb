package com.ashkb.app.ui.report

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B12 接线守卫：阈值「含不含等于」从各序列一路传到趋势摘要。
 *
 * 纯函数的行为由 [com.ashkb.app.domain.LabTrendThresholdInclusiveTest] 与
 * [com.ashkb.app.ui.components.TrendChartAxisTest] 验；这里只钉 UI 层的线有没有接上——
 * 过去多次出现「领域层改了、页面没传」的漂移（静态断言只证明接线存在，不等于真机验收）。
 */
class TrendThresholdInclusiveWiringTest {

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
    fun `clinical vital thresholds are inclusive and labs follow the report`() {
        val src = readSource("app/src/main/java/com/ashkb/app/ui/report/ReportScreen.kt")

        assertEquals(
            "BASDAI ≥4.0 / 疼痛 ≥7 / 收缩压 ≥140 三处临床阈值都必须按含等于计",
            3,
            Regex("thresholdInclusive = true").findAll(src).count(),
        )
        assertTrue(
            "化验序列的包含性必须取自 LabTrend（由化验单的 ≤ 上限 / < 上限决定）",
            src.contains("thresholdInclusive = lab.thresholdInclusive"),
        )
        assertTrue("展开的大图 TrendChart 必须收到 MiniSeries 的包含性", src.contains("thresholdInclusive = s.thresholdInclusive"))
        assertTrue("MiniSeries 需声明 thresholdInclusive 字段", src.contains("val thresholdInclusive: Boolean = false"))
    }

    @Test
    fun `TrendChart builds the summary with the inclusive flag`() {
        val src = readSource("app/src/main/java/com/ashkb/app/ui/components/TrendChart.kt")

        assertTrue(src.contains("thresholdInclusive: Boolean = false"))
        // v1.3.13（P1-8）：入口先滤掉非有限值，函数体里的序列改名为 pts（过滤后的列表）。
        assertTrue(
            "remember 的键必须含 thresholdInclusive，否则切换序列时会复用旧摘要",
            src.contains("remember(pts, threshold, thresholdInclusive)"),
        )
        assertTrue(src.contains("summarizeValues(pts, threshold, thresholdInclusive)"))
        assertTrue(src.contains("if (thresholdInclusive) it >= th else it > th"))
    }
}
