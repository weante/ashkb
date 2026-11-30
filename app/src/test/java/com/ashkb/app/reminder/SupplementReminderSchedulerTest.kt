package com.ashkb.app.reminder

import com.ashkb.app.data.entity.Supplement
import com.ashkb.app.data.entity.SupplementLog
import com.ashkb.app.reminder.SupplementReminderScheduler.Settled
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.2.4 补剂提醒调度。
 *
 * 只测**纯函数**（`slotsFor` / `parseTimes` / `reqCode`）：闹钟本身由系统持有，
 * 单测里断言不了；真正会悄悄坏掉的是「哪些时刻该排、哪些不该排」这条判据，
 * 以及「两支补剂同一时刻会不会互相覆盖」这条身份不变量。
 */
class SupplementReminderSchedulerTest {
    private val today = LocalDate.parse("2026-10-08")

    private fun sup(
        id: String = "sup-1",
        times: String? = """["08:00","20:00"]""",
        frequency: String = "daily",
        weeklyWeekday: Int? = null,
        isArchived: Boolean = false,
    ) = Supplement(
        id = id,
        name = "维生素 D3",
        category = "VITAMIN_D",
        dose = "4000IU",
        frequency = frequency,
        times = times,
        weeklyWeekday = weeklyWeekday,
        isArchived = isArchived,
        createdAt = "2026-01-01T00:00:00",
        updatedAt = "2026-01-01T00:00:00",
    )

    private fun at(hour: Int, minute: Int = 0) = LocalDateTime.of(today, LocalTime.of(hour, minute))

    /** 一条补剂打卡记录：默认是「今天 08:00 那一剂已服」。 */
    private fun log(
        supId: String = "sup-1",
        slotKey: String? = "08:00",
        scheduledTime: String? = "08:00",
        date: String = today.toString(),
    ) = SupplementLog(
        id = "slog-test-$supId-${slotKey ?: "whole"}",
        date = date,
        recordedAt = "${date}T07:30:00",
        supId = supId,
        supKey = supId,
        supName = "维生素 D3",
        doseSnapshot = "4000IU",
        scheduledTime = scheduledTime,
        slotKey = slotKey,
        status = "done",
    )

    @Test
    fun `每日补剂 按填写的时刻逐个出槽位`() {
        val slots = SupplementReminderScheduler.slotsFor(sup(), today, settled = Settled.NONE, now = at(7))
        assertEquals(listOf("08:00", "20:00"), slots.map { it.time })
        assertEquals(listOf(today, today), slots.map { it.date })
        assertEquals(listOf("sup-1", "sup-1"), slots.map { it.supId })
    }

    @Test
    fun `已过点的时刻不再出槽位`() {
        // 09:00 时：08:00 已过（且超过 1 分钟容差），只剩 20:00
        val slots = SupplementReminderScheduler.slotsFor(sup(), today, settled = Settled.NONE, now = at(9))
        assertEquals(listOf("20:00"), slots.map { it.time })
    }

    @Test
    fun `刚过 1 分钟内的时刻仍出槽位`() {
        // 08:00 那一刻前后 1 分钟是容差窗口：闹钟可能刚好在边界触发，不该被当成已过点丢掉
        val slots = SupplementReminderScheduler.slotsFor(sup(), today, settled = Settled.NONE, now = at(8, 0))
        assertTrue(slots.any { it.time == "08:00" })
    }

    @Test
    fun `整日记录（slotKey 为 NULL）仍按整支补剂撤防`() {
        // 旧版本打卡 / 备份恢复留下的形状：没有槽位信息，只能按天理解。
        // 若这类记录也按槽位严格匹配，会落进「查不到 → 继续响」，退回 v1.2.4 修掉的「打卡了还响」。
        val slots = SupplementReminderScheduler.slotsFor(
            sup(), today, Settled(wholeDay = setOf("sup-1")), now = at(7),
        )
        assertEquals(emptyList<String>(), slots.map { it.time })
    }

    /**
     * v1.3.1（P1 修复）回归锁：提前打了 08:00 那一剂，20:00 的提醒必须还在。
     *
     * 缺陷原状：撤防按「整支补剂」算——07:30 提前吃过早上的剂量，当天后面所有时刻的提醒
     * 都被静默撤下，用户晚上该吃那一剂时什么都不会响。
     */
    @Test
    fun `只结算早上那一剂时晚上那一剂仍要排`() {
        val settled = Settled(
            slotRefs = setOf(SupplementReminderScheduler.slotRef("sup-1", today, "08:00")),
        )
        val slots = SupplementReminderScheduler.slotsFor(sup(), today, settled, now = at(7, 30))
        assertEquals(listOf("20:00"), slots.map { it.time })
    }

    @Test
    fun `槽位结算只影响该补剂该时刻`() {
        val settled = Settled(
            slotRefs = setOf(SupplementReminderScheduler.slotRef("sup-1", today, "20:00")),
        )
        assertEquals(
            "20:00 已结算 → 只剩早上的",
            listOf("08:00"),
            SupplementReminderScheduler.slotsFor(sup(), today, settled, now = at(7)).map { it.time },
        )
        assertEquals(
            "另一支补剂同一时刻不受影响",
            listOf("20:00"),
            SupplementReminderScheduler.slotsFor(sup(id = "sup-2"), today, settled, now = at(19))
                .map { it.time },
        )
    }

    @Test
    fun `接收器判据 按槽位撤防而不是按天`() {
        val logs = listOf(log())
        assertTrue(
            "08:00 那一剂已结算，拦截",
            SupplementReminderScheduler.isSettledBy(logs, sup(), "08:00", today),
        )
        assertTrue(
            "20:00 还没吃，必须放行",
            !SupplementReminderScheduler.isSettledBy(logs, sup(), "20:00", today),
        )
    }

    @Test
    fun `接收器判据 旧版整日记录仍撤整天`() {
        val legacy = listOf(log(slotKey = null, scheduledTime = null))
        assertTrue(
            SupplementReminderScheduler.isSettledBy(legacy, sup(), "20:00", today),
        )
    }

    @Test
    fun `记录折算 整日与按槽位两层并存`() {
        val logs = listOf(log(), log(supId = "sup-2", slotKey = null, scheduledTime = null))
        val settled = SupplementReminderScheduler.settledOf(logs)
        assertEquals(setOf("sup-2"), settled.wholeDay)
        assertTrue(settled.isSettled("sup-1", today, "08:00"))
        assertTrue(!settled.isSettled("sup-1", today, "20:00"))
    }

    @Test
    fun `已归档的补剂不出槽位`() {
        val slots = SupplementReminderScheduler.slotsFor(
            sup(isArchived = true), today, settled = Settled.NONE, now = at(7),
        )
        assertEquals(emptyList<String>(), slots.map { it.time })
    }

    @Test
    fun `没有「每天几点」语义的频次不出槽位`() {
        // 按需 / 每周但没选星期几 / 每两周且没选星期几都没有「今天几点」的确定答案——
        // 猜一个时刻比不提醒更糟（v1.3.1：判据已交给 ScheduleCalc.slotsFor，
        // 这里钉的是它对这三类输入的输出）
        for (freq in listOf("prn", "weekly", "biw")) {
            val slots = SupplementReminderScheduler.slotsFor(
                sup(frequency = freq), today, settled = Settled.NONE, now = at(7),
            )
            assertEquals("频次 $freq 不该排出槽位", emptyList<String>(), slots.map { it.time })
        }
    }

    @Test
    fun `未知频次沿 fail-open 口径按每日排`() {
        // v1.3.1：频次解析交给 MedFrequency.fromKey，它读不出时**刻意**退回 DAILY
        // （见 `MedFrequency.fromKey` 的 KDoc：宁可多提醒，也不静默把用户的补剂变没）。
        // 旧实现是「不等于 daily 一律不排」，脏频次会让补剂悄悄失去全部提醒；
        // 这条测试把新口径固定下来：未知频次 == 每日。
        val slots = SupplementReminderScheduler.slotsFor(
            sup(frequency = "asneeded"), today, settled = Settled.NONE, now = at(7),
        )
        assertEquals(listOf("08:00", "20:00"), slots.map { it.time })
    }

    @Test
    fun `没填时刻不出槽位`() {
        for (raw in listOf(null, "", "[]", "[  ]")) {
            val slots = SupplementReminderScheduler.slotsFor(
                sup(times = raw), today, settled = Settled.NONE, now = at(7),
            )
            assertEquals("times=$raw 不该排出槽位", emptyList<String>(), slots.map { it.time })
        }
    }

    @Test
    fun `脏时刻被丢弃而不是崩溃`() {
        // 补剂的 times 会走备份恢复路径，历史脏值完全可能进来（25:99 会让 LocalTime.parse 抛异常）
        assertEquals(listOf("08:00"), SupplementReminderScheduler.parseTimes("""["25:99","08:00","abc"]"""))
        assertEquals(emptyList<String>(), SupplementReminderScheduler.parseTimes("not-json"))
        assertEquals(emptyList<String>(), SupplementReminderScheduler.parseTimes(null))
        assertEquals(emptyList<String>(), SupplementReminderScheduler.parseTimes("[]"))
    }

    /**
     * v1.2.11（缺陷工单 A01）：接收器侧的第二道校验——`time` 是否仍是**当前**合法槽位。
     *
     * 缺陷原状：`SupplementReminderReceiver` 只校验日期/归档/已打卡，**从不校验时刻**。
     * 于是用户把 08:00 改成 20:00 后，那个没人取消的 08:00 闹钟照旧触发，点进去找不到任何
     * 08:00 的槽位。取消链可能因进程被杀 / prefs 写入失败 / 用户清数据而漏掉，接收器必须自证。
     */
    @Test
    fun `当前时刻仍是合法槽位时才允许提醒`() {
        val s = sup(times = """["20:00"]""")
        assertTrue("20:00 是当前槽位", SupplementReminderScheduler.isCurrentSlot(s, "20:00"))
        assertTrue(
            "08:00 已被用户改成 20:00，绝不能提醒",
            !SupplementReminderScheduler.isCurrentSlot(s, "08:00"),
        )
    }

    @Test
    fun `归档或没选星期几的每周补剂 任何时刻都不合法`() {
        assertTrue(
            "归档后残留闹钟不能响",
            !SupplementReminderScheduler.isCurrentSlot(sup(isArchived = true), "08:00"),
        )
        assertTrue(
            "每日改每周但还没选星期几时，残留闹钟不能响",
            !SupplementReminderScheduler.isCurrentSlot(sup(frequency = "weekly"), "08:00"),
        )
    }

    /**
     * v1.3.1（C5-15b）：`isCurrentSlot` 与排闹钟的 [SupplementReminderScheduler.slotsFor]
     * 共用同一个引擎之后，**排得出来的槽位就一定允许响**。
     *
     * 绿→红→绿的历史：C5-15 把 `slotsFor` 换成 `ScheduleCalc.slotsFor`，但 `isCurrentSlot`
     * 当时仍只认 `daily`，于是每周补剂「排上了闹钟、响铃时被静默撤下」——本轮把这处修掉，
     * 这条测试就是那个漏网分支的回归锁。`date` 显式传入，避免依赖跑测试那天是周几。
     */
    @Test
    fun `每周补剂在选定的星期几 该时刻才允许提醒`() {
        val selected = today.dayOfWeek.value
        val weekly = sup(frequency = "weekly", weeklyWeekday = selected)
        assertTrue(
            "选定日（周$selected）08:00 应允许提醒",
            SupplementReminderScheduler.isCurrentSlot(weekly, "08:00", today),
        )
        assertTrue(
            "前一天不是选定日，同刻不该响",
            !SupplementReminderScheduler.isCurrentSlot(weekly, "08:00", today.minusDays(1)),
        )
        assertTrue(
            "选定日但时刻不在 times 里，不该响",
            !SupplementReminderScheduler.isCurrentSlot(weekly, "09:00", today),
        )
    }

    @Test
    fun `时刻集合被删空后 任何时刻都不合法`() {
        for (raw in listOf(null, "", "[]")) {
            assertTrue(
                "times=$raw 时不该有任何合法槽位",
                !SupplementReminderScheduler.isCurrentSlot(sup(times = raw), "08:00"),
            )
        }
    }

    @Test
    fun `槽位身份含补剂 id 两支同刻补剂不互相覆盖`() {
        val a = SupplementReminderScheduler.reqCode("sup-a", today, "08:00")
        val b = SupplementReminderScheduler.reqCode("sup-b", today, "08:00")
        assertNotEquals("同一天同一时刻的两支补剂必须有不同 requestCode", a, b)
        // 同一身份重复调用必须稳定（重排幂等、取消算得出同一个码）
        assertEquals(a, SupplementReminderScheduler.reqCode("sup-a", today, "08:00"))
        // 日期与时刻也都是身份的一部分
        assertNotEquals(a, SupplementReminderScheduler.reqCode("sup-a", today.plusDays(1), "08:00"))
        assertNotEquals(a, SupplementReminderScheduler.reqCode("sup-a", today, "09:00"))
    }
}
