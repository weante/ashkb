package com.ashkb.app.domain

import com.ashkb.app.data.entity.LabResult
import com.ashkb.app.ui.components.TrendPoint
import com.ashkb.app.ui.components.summarizeValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B12：趋势摘要的「超阈值 n/N 次」必须与各页的判读同口径。
 *
 * 旧实现一律 `value > threshold`：一张写「CRP < 8」的化验单，结果正好 8.0 时
 * [LabBoundary.judge] 判「high」、列表/PDF 打的是偏高标签，趋势摘要却说「超阈值 0/1 次」——
 * 同一份数据两套结论。这里钉住三件事：
 *  1. 报告写「≤ 上限正常」（refHighInclusive=true）→ 等于上限仍正常，严格大于才算超；
 *  2. 报告写「< 上限」（refHighInclusive=false）→ 等于上限已越界，摘要按含等于计；
 *  3. 没带 refHigh 回退指标兜底值时保持严格大于；包含性跟着提供那条 refHigh 的行走。
 */
class LabTrendThresholdInclusiveTest {

    private fun crp(
        date: String,
        value: Double,
        refHigh: Double?,
        highInclusive: Boolean = true,
    ) = LabResult(
        id = "lab-$date-$value-$refHigh",
        date = date,
        recordedAt = "${date}T08:00:00",
        testName = "CRP",
        value = value,
        unit = "mg/L",
        refHigh = refHigh,
        refHighInclusive = highInclusive,
    )

    private fun overCount(t: LabTrend): Int = summarizeValues(
        t.points.map { TrendPoint(it.date, it.value) },
        t.threshold,
        t.thresholdInclusive,
    ).overCount

    @Test
    fun `upper limit included means value at the limit is still normal`() {
        val t = LabTrends.buildOne(LabIndicator.CRP, listOf(crp("2026-06-01", 8.0, 8.0, highInclusive = true)))

        assertEquals(8f, t.threshold, 1e-6f)
        assertTrue(t.refHighInclusive)
        assertFalse("≤ 上限正常：等于上限不算超阈值", t.thresholdInclusive)
        assertEquals(0, overCount(t))
        assertEquals("normal", LabBoundary.judge(8.0, null, 8.0, true, true))
    }

    @Test
    fun `less-than upper limit counts the value at the limit as over`() {
        val t = LabTrends.buildOne(LabIndicator.CRP, listOf(crp("2026-06-01", 8.0, 8.0, highInclusive = false)))

        assertFalse(t.refHighInclusive)
        assertTrue("< 8 时不等于「≤8」：等于上限已越界，摘要须计入", t.thresholdInclusive)
        assertEquals(1, overCount(t))
        assertEquals("与判读同口径", "high", LabBoundary.judge(8.0, null, 8.0, true, false))
    }

    @Test
    fun `fallback default threshold has no lab range so stays strict`() {
        val row = LabResult(
            id = "esr-1",
            date = "2026-06-01",
            recordedAt = "2026-06-01T08:00:00",
            testName = "ESR",
            value = 20.0,
            unit = "mm/h",
            refHigh = null,
        )
        val t = LabTrends.buildOne(LabIndicator.ESR, listOf(row))

        assertEquals(ClinicalThresholds.ESR_HIGH, t.threshold, 1e-6f)
        assertFalse("用指标兜底值时没有化验单给出的包含性，沿用严格大于", t.thresholdInclusive)
        assertEquals(0, overCount(t))
    }

    @Test
    fun `inclusivity follows the row that supplied the latest refHigh`() {
        val t = LabTrends.buildOne(
            LabIndicator.CRP,
            listOf(
                crp("2026-06-01", 5.0, 8.0, highInclusive = false),
                crp("2026-06-20", 5.0, 10.0, highInclusive = true),
            ),
        )

        assertEquals("阈值线取最新一条非空 refHigh", 10f, t.threshold, 1e-6f)
        assertTrue("包含性必须取同一条（06-20）的：≤10 正常", t.refHighInclusive)
        assertFalse(t.thresholdInclusive)
    }
}
