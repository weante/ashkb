package com.ashkb.app.ui.wellness

import com.ashkb.app.data.entity.Medication
import com.ashkb.app.data.entity.Supplement
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-03（§7-B 真机走查发现）：「今日服药 / 补剂时间表」必须与首页今日卡同口径——
 * 在用药单里有这支药 ≠ 今天有它的槽位。BIW 的非给药日列 20:00 的依那西普是真实 bug。
 *
 * 直接测 [mergedTimeline] 这个纯函数（无 Android / Compose 依赖），四条都是可证伪判据。
 */
class WellnessTimelineDateTest {

    private fun med(
        id: String = "med-1",
        name: String = "依那西普",
        frequency: String = "DAILY",
        takeTimes: String? = "[\"20:00\"]",
        route: String = "oral",
        weekday1: Int? = null,
        weekday2: Int? = null,
        cycleDays: Int? = null,
        startDate: String = "2026-01-01",
    ) = Medication(
        id = id,
        name = name,
        nameKey = name,
        medClass = "OTHER",
        route = route,
        dose = "25 mg",
        frequency = frequency,
        takeTimes = takeTimes,
        weeklyWeekday = weekday1,
        weeklyWeekday2 = weekday2,
        startDate = startDate,
        injCycleDays = cycleDays,
        createdAt = "2026-01-01T00:00:00",
        updatedAt = "2026-01-01T00:00:00",
    )

    private fun sup(
        name: String = "维生素 D3",
        times: String? = "[\"07:00\"]",
        frequency: String = "daily",
        weekday1: Int? = null,
        startDate: String = "2026-01-01",
    ) = Supplement(
        id = "sup-1",
        name = name,
        category = "VITAMIN",
        dose = "1 粒",
        frequency = frequency,
        times = times,
        startDate = startDate,
        weeklyWeekday = weekday1,
        createdAt = "2026-01-01T00:00:00",
        updatedAt = "2026-01-01T00:00:00",
    )

    @Test
    fun `BIW 注射在非给药日不得出现在今日时间表`() {
        // 周一/周四给药；2026-12-02 是周三
        val biw = listOf(med(frequency = "BIW", route = "injection", weekday1 = 1, weekday2 = 4))
        val rows = mergedTimeline(biw, emptyList(), LocalDate.of(2026, 12, 2))
        assertTrue("周三不该列依那西普，实际=$rows", rows.isEmpty())

        // 同一支药在周四必须出现，时刻取首选计划时刻
        val onDay = mergedTimeline(biw, emptyList(), LocalDate.of(2026, 12, 3))
        assertEquals(listOf("20:00" to "依那西普"), onDay.map { it.time to it.name })
    }

    @Test
    fun `Q2W 注射只在周期日出现`() {
        val anchor = LocalDate.of(2026, 11, 18)
        val q2w = listOf(med(frequency = "Q2W", route = "injection", cycleDays = 14, startDate = anchor.toString()))
        assertEquals(1, mergedTimeline(q2w, emptyList(), LocalDate.of(2026, 12, 2)).size) // 第 14 天
        assertTrue(mergedTimeline(q2w, emptyList(), LocalDate.of(2026, 12, 3)).isEmpty()) // 第 15 天
    }

    @Test
    fun `每日药与补剂按时刻合并排序`() {
        val rows = mergedTimeline(
            listOf(med(name = "钙片", takeTimes = "[\"21:00\"]")),
            listOf(sup()),
            LocalDate.of(2026, 12, 2),
        )
        assertEquals(listOf("07:00" to "维生素 D3", "21:00" to "钙片"), rows.map { it.time to it.name })
        assertEquals(listOf(false, true), rows.map { it.isMed })
    }

    @Test
    fun `PRN 药品没有今日槽位，不得靠 takeTimes 漏进时间表`() {
        val rows = mergedTimeline(listOf(med(frequency = "PRN")), emptyList(), LocalDate.of(2026, 12, 2))
        assertTrue("PRN 不该出现在今日时间表，实际=$rows", rows.isEmpty())
    }
}
