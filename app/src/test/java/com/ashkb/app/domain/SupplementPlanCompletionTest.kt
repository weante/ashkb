package com.ashkb.app.domain

import com.ashkb.app.data.entity.PlannedSupplementSlot
import com.ashkb.app.data.entity.SupplementLog
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.10（审查 B20）：补剂**计划槽位口径**完成度（[AdherenceCalc.supplementDoseCompletion]）与
 * 「已到点」判据（[AdherenceCalc.isDue] 的补剂重载）。
 *
 * 背景：`planned_supplement_slots` 建表起只写不读，补剂报表一直拿「已记录条数」当分母——
 * 完全漏记的剂数从不进统计（天天不打卡也永远 100%）。现在报表主指标改读计划槽位，
 * 这里锁住配对判据本身：
 *  · 逐 `(date, supId, slotKey)` 配对——不同槽位 / 不同日期 / 不同补剂互不串；
 *  · 三态口径与用药逐字一致：done 完成、partial 部分、skipped 已交代（不算漏服）、其余（含没有记录）算漏服；
 *  · 整日行（`slotKey == null`）回退，与 `SupplementLogStatus.loggedForSlot` 同判据——
 *    否则同一份旧数据「卡片显示已服、完成度显示漏服」。
 */
class SupplementPlanCompletionTest {

    private val day1 = "2026-10-01"
    private val day2 = "2026-10-02"

    @Test
    fun `没有记录的槽位算漏服_计划口径不被漏记抬高`() {
        val planned = listOf(
            slot(day1, "08:00"), slot(day1, "20:00"),
            slot(day2, "08:00"), slot(day2, "20:00"),
        )
        val logs = listOf(
            log(day1, "08:00", AdherenceCalc.DONE),
            log(day1, "20:00", AdherenceCalc.PARTIAL),
            log(day2, "08:00", AdherenceCalc.SKIPPED),
            // day2 20:00 没有任何记录 → 漏服
        )

        val plan = AdherenceCalc.supplementDoseCompletion(planned, logs)

        assertEquals(Dose(done = 1, partial = 1, missed = 1, planned = 4), Dose(plan))
        assertEquals("跳过 = 已交代：既不算完成也不算漏服", 1, plan.skipped)
        assertEquals("(1 + 1×0.5) / 4 = 37.5%，ratePct 整数截断给 37", 37, plan.ratePct)
        assertTrue(plan.hasPlan)

        // 对照：记录内口径只看 3 条已记录 → 50%。两套口径的差别正是「漏记的 1 剂」。
        val record = AdherenceCalc.completionByStatus(logs.map { it.status })
        assertEquals(3, record.total)
        assertEquals(50, record.ratePct)
    }

    @Test
    fun `同一天的两个槽位各算各的`() {
        val planned = listOf(slot(day1, "08:00"), slot(day1, "20:00"))
        val logs = listOf(log(day1, "08:00", AdherenceCalc.DONE))

        val plan = AdherenceCalc.supplementDoseCompletion(planned, logs)
        assertEquals(Dose(done = 1, partial = 0, missed = 1, planned = 2), Dose(plan))
        assertEquals(50, plan.ratePct)
    }

    @Test
    fun `别的日期与别的补剂的记录不会配到这一格`() {
        val planned = listOf(slot(day2, "08:00"))
        val logs = listOf(
            log(day1, "08:00", AdherenceCalc.DONE),
            log(day2, "08:00", AdherenceCalc.DONE, supId = "sup-other"),
            log(day2, "20:00", AdherenceCalc.DONE),
        )

        val plan = AdherenceCalc.supplementDoseCompletion(planned, logs)
        assertEquals(Dose(done = 0, partial = 0, missed = 1, planned = 1), Dose(plan))
    }

    @Test
    fun `整日行回退覆盖该日全部槽位_与卡片显示同口径`() {
        val planned = listOf(
            slot(day1, "08:00"), slot(day1, "20:00"),
            slot(day2, "08:00"), slot(day2, "20:00"),
        )
        val logs = listOf(
            // v1.3.6 之前写下的整日打卡：slotKey == null
            log(day1, null, AdherenceCalc.DONE, recordedAt = "${day1}T09:00:00"),
            log(day2, "08:00", AdherenceCalc.DONE),
        )

        val plan = AdherenceCalc.supplementDoseCompletion(planned, logs)
        assertEquals("整日行是两格的兜底；day2 08:00 有自己的一行", 3, plan.done)
        assertEquals(Dose(done = 3, partial = 0, missed = 1, planned = 4), Dose(plan))
    }

    @Test
    fun `槽位自己的记录优先于整日行`() {
        val planned = listOf(slot(day1, "08:00"), slot(day1, "20:00"))
        val logs = listOf(
            log(day1, null, AdherenceCalc.SKIPPED, recordedAt = "${day1}T09:00:00"),
            log(day1, "08:00", AdherenceCalc.DONE),
        )

        val plan = AdherenceCalc.supplementDoseCompletion(planned, logs)
        assertEquals("08:00 自己的 done 胜出；20:00 没有自己的记录才回退到整日 skipped", 1, plan.done)
        assertEquals(0, plan.missed)
        assertEquals(1, plan.skipped)
    }

    @Test
    fun `未知状态不算完成_可按没有记录处理`() {
        val planned = listOf(slot(day1, "08:00"))
        val logs = listOf(log(day1, "08:00", "mystery"))

        val plan = AdherenceCalc.supplementDoseCompletion(planned, logs)
        assertEquals(Dose(done = 0, partial = 0, missed = 1, planned = 1), Dose(plan))
    }

    @Test
    fun `没有计划槽位时不给完成度结论`() {
        val plan = AdherenceCalc.supplementDoseCompletion(emptyList(), emptyList())
        assertFalse(plan.hasPlan)
        assertNull(plan.ratePct)
    }

    @Test
    fun `补剂槽位的已到点判据与用药同款`() {
        val now = LocalDateTime.of(2026, 10, 2, 8, 0, 0)
        assertTrue("已过去的日期", AdherenceCalc.isDue(slot(day1, "20:00"), now))
        assertTrue("恰好到点算已到点（与用药 isDue 的 !isAfter 一致）", AdherenceCalc.isDue(slot(day2, "08:00"), now))
        assertFalse("今天还没到点的槽位不能算漏服", AdherenceCalc.isDue(slot(day2, "20:00"), now))
        assertTrue("时刻解析不出来按已到点处理（保守）", AdherenceCalc.isDue(slot(day2, "bogus").copy(slotTime = "bogus"), now))
    }

    // ---- 夹具 ----

    private data class Dose(val done: Int, val partial: Int, val missed: Int, val planned: Int)

    private fun Dose(d: AdherenceCalc.DoseCompletion): Dose =
        Dose(d.done, d.partial, d.missed, d.planned)

    private fun slot(date: String, time: String) = PlannedSupplementSlot(
        id = "psslot-$date-$time",
        date = date,
        supId = "sup-1",
        supKey = "sup-1",
        supName = "测试补剂",
        slotKey = time,
        slotTime = time,
        doseSnapshot = "1 粒",
        createdAt = "2026-09-30T00:00:00",
    )

    private fun log(
        date: String,
        slotKey: String?,
        status: String,
        recordedAt: String = "${date}T${slotKey ?: "08:00"}:05:00",
        supId: String = "sup-1",
    ) = SupplementLog(
        id = "slog-$date-${slotKey ?: "all"}-$supId-$status",
        date = date,
        recordedAt = recordedAt,
        supId = supId,
        supKey = supId,
        supName = "测试补剂",
        doseSnapshot = "1 粒",
        scheduledTime = slotKey,
        slotKey = slotKey,
        status = status,
        takenAt = if (status == AdherenceCalc.DONE) recordedAt else null,
    )
}
