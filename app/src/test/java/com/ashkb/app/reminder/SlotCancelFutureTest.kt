package com.ashkb.app.reminder

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import com.ashkb.app.data.entity.Medication
import com.ashkb.app.domain.ScheduleCalc
import com.ashkb.app.domain.toScheduleSpec
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * v1.3.3（审查 B6）：通知栏「已服用」成功后，取消该槽位**后续**的升级重查闹钟与 snooze；
 * 别的槽位 / 别的药的闹钟一个都不能动。反复点「已服用」时取消是幂等的。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SlotCancelFutureTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val am: AlarmManager get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val date: LocalDate get() = LocalDate.of(2026, 1, 10)

    @Before
    fun allowExactAlarms() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    private fun alarmTimes(): List<Long> =
        Shadows.shadowOf(am).scheduledAlarms.map { it.triggerAtMs }.sorted()

    private fun at(hour: Int, minute: Int): LocalDateTime = LocalDateTime.of(date, LocalTime.of(hour, minute))

    @Test
    fun `cancelSlotFuture removes only the checked slot escalations`() {
        ReminderScheduler.scheduleEscalation(context, "med-a", "slot-a", "08:00", date, at(8, 30), 1)
        ReminderScheduler.scheduleEscalation(context, "med-a", "slot-a", "08:00", date, at(9, 0), 2)
        ReminderScheduler.scheduleEscalation(context, "med-b", "slot-b", "09:00", date, at(9, 30), 1)
        // 前置：三条都排上了
        assertEquals(3, alarmTimes().size)

        ReminderScheduler.cancelSlotFuture(context, "med-a", "slot-a", "08:00", date)

        val remaining = alarmTimes()
        assertEquals("只应留下 med-b 的闹钟", 1, remaining.size)
        assertEquals(at(9, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), remaining.single())
    }

    @Test
    fun `cancelSlotFuture also removes a pending snooze`() {
        ReminderScheduler.scheduleSnooze(context, "med-a", "slot-a", "08:00", date, minutes = 15)
        assertEquals("前置：snooze 已排", 1, alarmTimes().size)

        ReminderScheduler.cancelSlotFuture(context, "med-a", "slot-a", "08:00", date)

        assertTrue("打卡后 snooze 也应撤销", alarmTimes().isEmpty())
    }

    @Test
    fun `cancelSlotFuture is idempotent and tolerates missing slot time`() {
        ReminderScheduler.scheduleEscalation(context, "med-a", null, null, date, at(8, 30), 1)
        ReminderScheduler.cancelSlotFuture(context, "med-a", null, null, date)
        ReminderScheduler.cancelSlotFuture(context, "med-a", null, null, date)
        assertTrue(alarmTimes().isEmpty())
    }

    /**
     * v1.3.13（P1-5）：`cancelAllFuture` 是重排（打卡 / 改药单 / 冷启动 / 开机）前的清场，
     * 以前它把 snooze 也一并 cancel 掉、重排却只重建常规链——用户刚点的「稍后」会在任何一次
     * 重排后静默消失。现在它只清常规升级链，snooze 必须原样留下。
     */
    @Test
    fun `cancelAllFuture clears escalations but keeps a pending snooze`() {
        val med = Medication(
            id = "med-snooze", name = "测试药", nameKey = "test", medClass = "OTHER",
            route = "oral", dose = "1 片", frequency = "DAILY",
            takeTimes = """["08:00"]""", startDate = "2026-01-01",
            createdAt = "2026-01-01T00:00:00", updatedAt = "2026-01-01T00:00:00",
        )
        val slot = ScheduleCalc.slotsFor(med.toScheduleSpec(), date).first { it.time == "08:00" }
        ReminderScheduler.scheduleEscalation(context, med.id, slot.key, "08:00", date, at(8, 30), 1)
        ReminderScheduler.scheduleSnooze(context, med.id, slot.key, "08:00", date, minutes = 15)
        assertEquals("前置：升级链 + snooze 各一条", 2, alarmTimes().size)

        ReminderScheduler.cancelAllFuture(context, listOf(med), today = date)

        assertEquals("常规升级链被清掉，用户刚点的 snooze 必须留下", 1, alarmTimes().size)
    }
}
