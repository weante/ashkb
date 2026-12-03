package com.ashkb.app.ui.wellness

import com.ashkb.app.data.entity.Medication
import com.ashkb.app.data.entity.Supplement
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-03（§7-B 走查 B-2 回归）：营养页「今日服药 / 补剂时间表」必须按**当日排程**过滤。
 *
 * 旧实现把在用药单里所有药的 `takeTimes` 一律展平进「今日」表，于是 BIW 的非给药日、
 * Q2W 的间歇期、WEEKLY 的非星期几都会出现在今天——真机上的矛盾是首页写
 * 「按当前用药方案，今天不是用药日」，同一屏的时间表却列着 20:00 的依那西普。
 *
 * 现在 [mergedTimeline] 走 `ScheduleCalc.slotsFor(spec, today)`，与首页今日卡同一口径；
 * 这组用例就是钉住「非给药日不出现、给药日出现」这条不变量。
 */
class WellnessTimelineTest {

    private fun biwInjection(
        name: String = "依那西普",
        weekday1: Int = 1,
        weekday2: Int = 4,
        times: String = "[\"20:00\"]",
    ) = Medication(
        id = "med-biw",
        name = name,
        nameKey = "etanercept",
        medClass = "BIOLOGIC",
        route = "injection",
        dose = "25 mg",
        frequency = "BIW",
        takeTimes = times,
        weeklyWeekday = weekday1,
        weeklyWeekday2 = weekday2,
        startDate = "2026-11-01",
        createdAt = "2026-11-01T20:00:00",
        updatedAt = "2026-11-01T20:00:00",
    )

    private fun dailySupplement(
        name: String = "维生素 D3",
        times: String = "[\"07:00\"]",
    ) = Supplement(
        id = "sup-d3",
        name = name,
        category = "vitamin",
        dose = "2000IU",
        frequency = "daily",
        times = times,
        startDate = "2026-11-01",
        createdAt = "2026-11-01T07:00:00",
        updatedAt = "2026-11-01T07:00:00",
    )

    @Test
    fun `给药日 周一时间表同时列出药品与补剂`() {
        val monday = LocalDate.of(2026, 11, 30) // 周一
        val rows = mergedTimeline(listOf(biwInjection()), listOf(dailySupplement()), monday)

        assertEquals(listOf("07:00|维生素 D3|false", "20:00|依那西普|true"), rows.map { it.key })
    }

    @Test
    fun `非给药日 周五时间表不得出现 BIW 的依那西普`() {
        val friday = LocalDate.of(2026, 12, 4) // 周五，BIW 的周一/周四之外
        val rows = mergedTimeline(listOf(biwInjection()), listOf(dailySupplement()), friday)

        assertEquals(listOf("07:00|维生素 D3|false"), rows.map { it.key })
        assertFalse("非给药日不该出现依那西普", rows.any { it.name == "依那西普" })
    }

    @Test
    fun `周四给药日出现 20-00 依那西普 与真机一致`() {
        val thursday = LocalDate.of(2026, 12, 3) // 周四
        val rows = mergedTimeline(listOf(biwInjection()), listOf(dailySupplement()), thursday)

        assertTrue("周四应出现依那西普", rows.any { it.time == "20:00" && it.name == "依那西普" })
        assertEquals(2, rows.size)
    }

    @Test
    fun `按需用药永远不进今日时间表`() {
        val prn = biwInjection().copy(frequency = "PRN", weeklyWeekday = null, weeklyWeekday2 = null)
        val rows = mergedTimeline(listOf(prn), emptyList(), LocalDate.of(2026, 12, 4))

        assertTrue("PRN 没有计划槽位", rows.isEmpty())
    }

    @Test
    fun `补剂 BIW 也按星期过滤`() {
        val sup = dailySupplement().copy(frequency = "BIW", weeklyWeekday = 2, weeklyWeekday2 = 5)
        val friday = LocalDate.of(2026, 12, 4) // 周五 = 5
        val monday = LocalDate.of(2026, 11, 30) // 周一 = 1

        assertTrue(mergedTimeline(emptyList(), listOf(sup), friday).any { it.name == "维生素 D3" })
        assertTrue(mergedTimeline(emptyList(), listOf(sup), monday).isEmpty())
    }
}
