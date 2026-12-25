package com.ashkb.app.domain

import com.ashkb.app.data.entity.Supplement
import com.ashkb.app.data.entity.SupplementLog
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.6：补剂**按槽位打卡**的判据（[SupplementLogStatus.loggedForSlot] / [SupplementLogStatus.undoCoversSlot]）
 * 与今日格子（[SupplementTodayPlan.slots]）。
 *
 * 为什么值得单独锁：v1.3.6 之前补剂打卡恒写 `slot_key = NULL`，一天只有一格；
 * 现在卡片一槽一格，`loggedForSlot` 的「槽位自己的记录优先 → 回退整日行」与提醒撤防
 * （`SupplementReminderScheduler.settledOf`）必须是同一口径，否则会出现「卡片还亮着打卡按钮、
 * 提醒已经撤掉」或「另一格的已服被一起标上」的矛盾。`undoCoversSlot` 则决定撤销一格时删哪些行：
 * 删少了这一格撤销后仍显示已结算，删多了会把别的槽位的打卡一并抹掉。
 */
class SupplementTodayPlanTest {

    private val date: LocalDate = LocalDate.parse("2026-10-02")

    // ---- loggedForSlot：这一格今天算什么状态 ----

    @Test
    fun `今天没有记录时返回 null`() {
        assertNull(SupplementLogStatus.loggedForSlot(emptyList(), "sup-1", "08:00"))
        assertNull(SupplementLogStatus.loggedForSlot(emptyList(), "sup-1", null))
    }

    @Test
    fun `只认本槽位自己的记录`() {
        val logs = listOf(log("slog-am", "sup-1", "done", "08:00", "2026-10-02T08:05:00"))

        assertEquals("done", SupplementLogStatus.loggedForSlot(logs, "sup-1", "08:00"))
        assertNull("20:00 那一格还没记录，不能被早上的打卡标成已服", SupplementLogStatus.loggedForSlot(logs, "sup-1", "20:00"))
    }

    @Test
    fun `别的补剂与未知状态都不计入`() {
        val logs = listOf(
            log("slog-other", "sup-2", "done", "08:00", "2026-10-02T08:05:00"),
            log("slog-unknown", "sup-1", "mystery", "08:00", "2026-10-02T08:06:00"),
        )

        assertNull(SupplementLogStatus.loggedForSlot(logs, "sup-1", "08:00"))
        assertNull(SupplementLogStatus.loggedForSlot(logs, null, "08:00"))
    }

    @Test
    fun `同一槽位多行时以最后一次记录为准`() {
        val logs = listOf(
            log("slog-old", "sup-1", "skipped", "08:00", "2026-10-02T08:05:00"),
            log("slog-new", "sup-1", "done", "08:00", "2026-10-02T08:20:00"),
        )

        assertEquals("done", SupplementLogStatus.loggedForSlot(logs, "sup-1", "08:00"))
    }

    @Test
    fun `槽位没有自己的记录时回退到整日行`() {
        val logs = listOf(log("slog-allday", "sup-1", "done", null, "2026-10-02T07:30:00"))

        assertEquals(
            "旧版（v1.3.1 之前）写下的整日打卡必须继续显示，与提醒撤防同口径",
            "done",
            SupplementLogStatus.loggedForSlot(logs, "sup-1", "08:00"),
        )
        assertEquals("partial", SupplementLogStatus.loggedForSlot(
            listOf(log("slog-allday", "sup-1", "partial", null, "2026-10-02T07:30:00")),
            "sup-1",
            "20:00",
        ))
    }

    @Test
    fun `槽位自己的记录优先于整日行`() {
        val logs = listOf(
            log("slog-allday", "sup-1", "skipped", null, "2026-10-02T09:00:00"),
            log("slog-am", "sup-1", "done", "08:00", "2026-10-02T08:05:00"),
        )

        assertEquals("done", SupplementLogStatus.loggedForSlot(logs, "sup-1", "08:00"))
    }

    @Test
    fun `整日格只认整日行，不被槽位行标上`() {
        val logs = listOf(log("slog-am", "sup-1", "done", "08:00", "2026-10-02T08:05:00"))

        assertNull(SupplementLogStatus.loggedForSlot(logs, "sup-1", null))
        assertEquals(
            "done",
            SupplementLogStatus.loggedForSlot(
                listOf(log("slog-allday", "sup-1", "done", null, "2026-10-02T08:05:00")),
                "sup-1",
                null,
            ),
        )
    }

    // ---- undoCoversSlot：撤销这一格时删哪些行 ----

    @Test
    fun `撤销槽位格时删本槽位行也删整日行`() {
        assertTrue(SupplementLogStatus.undoCoversSlot("08:00", "08:00"))
        assertTrue("整日行是所有槽位的兜底，不删它这一格撤销后仍显示已结算", SupplementLogStatus.undoCoversSlot(null, "08:00"))
    }

    @Test
    fun `撤销槽位格时不动别的槽位`() {
        assertFalse(SupplementLogStatus.undoCoversSlot("20:00", "08:00"))
    }

    @Test
    fun `撤销整日格时只删整日行`() {
        assertTrue(SupplementLogStatus.undoCoversSlot(null, null))
        assertFalse("别把其它槽位已记下的打卡一并抹掉", SupplementLogStatus.undoCoversSlot("08:00", null))
    }

    // ---- SupplementTodayPlan.slots：今日卡片拆几格 ----

    @Test
    fun `配置两个时刻就出两格且各记各的状态`() {
        val sup = sup(times = """["08:00","20:00"]""")
        val logs = listOf(
            log("slog-am", "sup-1", "done", "08:00", "2026-10-02T08:05:00"),
            log("slog-pm", "sup-1", "partial", "20:00", "2026-10-02T20:10:00"),
        )

        assertEquals(
            listOf(
                SupplementTodaySlot("08:00", "08:00", "done"),
                SupplementTodaySlot("20:00", "20:00", "partial"),
            ),
            SupplementTodayPlan.slots(sup, date, logs),
        )
    }

    @Test
    fun `早上一格打卡不会把晚上那格也标成已服`() {
        val sup = sup(times = """["08:00","20:00"]""")
        val logs = listOf(log("slog-am", "sup-1", "done", "08:00", "2026-10-02T08:05:00"))

        assertEquals(
            listOf(
                SupplementTodaySlot("08:00", "08:00", "done"),
                SupplementTodaySlot("20:00", "20:00", null),
            ),
            SupplementTodayPlan.slots(sup, date, logs),
        )
    }

    @Test
    fun `整日旧记录让每一格都显示该状态`() {
        val sup = sup(times = """["08:00","20:00"]""")
        val logs = listOf(log("slog-allday", "sup-1", "skipped", null, "2026-10-02T09:00:00"))

        assertEquals(
            listOf(
                SupplementTodaySlot("08:00", "08:00", "skipped"),
                SupplementTodaySlot("20:00", "20:00", "skipped"),
            ),
            SupplementTodayPlan.slots(sup, date, logs),
        )
    }

    @Test
    fun `没有时刻的补剂退回唯一整日格`() {
        val logs = listOf(log("slog-allday", "sup-1", "done", null, "2026-10-02T09:00:00"))

        assertEquals(
            listOf(SupplementTodaySlot(null, null, "done")),
            SupplementTodayPlan.slots(sup(times = null), date, logs),
        )
        assertEquals(
            listOf(SupplementTodaySlot(null, null, null)),
            SupplementTodayPlan.slots(sup(times = "[]"), date, emptyList()),
        )
    }

    @Test
    fun `按需服用不排槽位，退回整日格`() {
        val sup = sup(times = """["08:00","20:00"]""", frequency = "PRN")

        assertEquals(
            listOf(SupplementTodaySlot(null, null, null)),
            SupplementTodayPlan.slots(sup, date, emptyList()),
        )
    }

    @Test
    fun `固定星期且今天不到日子时不排槽位，退回整日格`() {
        // 2026-10-02 是周五（dayOfWeek = 5）；只在周一给药的补剂今天没有槽位
        val sup = sup(times = """["08:00"]""", frequency = "WEEKLY", weeklyWeekday = 1)

        assertEquals(
            listOf(SupplementTodaySlot(null, null, null)),
            SupplementTodayPlan.slots(sup, date, emptyList()),
        )
    }

    @Test
    fun `同一时刻重复配置只出一格`() {
        val sup = sup(times = """["08:00","08:00"]""")

        assertEquals(
            listOf(SupplementTodaySlot("08:00", "08:00", null)),
            SupplementTodayPlan.slots(sup, date, emptyList()),
        )
    }

    // ---- 夹具 ----

    private fun sup(
        times: String?,
        frequency: String = "DAILY",
        weeklyWeekday: Int? = null,
    ) = Supplement(
        id = "sup-1", name = "测试补剂", category = "CALCIUM", dose = "500mg", times = times,
        frequency = frequency, weeklyWeekday = weeklyWeekday,
        startDate = "2026-01-01",
        createdAt = "2026-01-01T00:00:00", updatedAt = "2026-01-01T00:00:00",
    )

    private fun log(id: String, supId: String?, status: String, slotKey: String?, recordedAt: String) =
        SupplementLog(
            id = id, date = recordedAt.take(10), recordedAt = recordedAt,
            supId = supId, supKey = supId ?: "snapshot", supName = "测试补剂",
            doseSnapshot = "500mg", status = status, slotKey = slotKey,
            takenAt = if (status == AdherenceCalc.DONE) recordedAt else null,
        )
}
