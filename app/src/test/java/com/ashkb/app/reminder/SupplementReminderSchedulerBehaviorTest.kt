package com.ashkb.app.reminder

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import com.ashkb.app.data.entity.Supplement
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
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
 * v1.3.19（P1-13）：[SupplementReminderScheduler] 的第一批**落地行为**测试。
 *
 * 此前它的测试（`SupplementReminderSchedulerTest`）只覆盖 `slotsFor` / `parseTimes` 这类
 * 纯函数；审计 P1-13 点名的三件事没有一条能被测到：
 *  - `rescheduleAll` 排出来的闹钟是不是真的进了 AlarmManager、几天后的都还在；
 *  - 「今天已结算的槽位」是否真的只少了那一剂，而不是少了整天别的药；
 *  - A01：用户改了 times 之后，旧时刻的闹钟能不能真的被取消掉（靠登记表）。
 *
 * 本类用 Robolectric 的 ShadowAlarmManager 读回真实排下的 AlarmIntent extras
 * （`sup_id` / `date` / `time`）与数量；不依赖任何 sleep/时钟。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SupplementReminderSchedulerBehaviorTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val am: AlarmManager get() = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val today: LocalDate = LocalDate.of(2026, 10, 8)
    private val morning: LocalDateTime = LocalDateTime.of(today, LocalTime.parse("07:00"))

    @Before
    fun allowExactAlarms_andCleanSlate() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Shadows.shadowOf(am).scheduledAlarms.clear()
        // 登记表持久化，上一测的残留会干扰「改时刻后取消旧槽位」的断言
        ctx.getSharedPreferences("supplement_alarms", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun alarmIntents(): List<Intent> =
        Shadows.shadowOf(am).scheduledAlarms.mapNotNull { alarm ->
            runCatching { Shadows.shadowOf(alarm.operation).savedIntent }.getOrNull()
        }

    private fun timesOf(intents: List<Intent>): List<String> =
        intents.mapNotNull { it.getStringExtra(SupplementReminderReceiver.EXTRA_TIME) }

    private fun datesOf(intents: List<Intent>): List<String> =
        intents.mapNotNull { it.getStringExtra(SupplementReminderReceiver.EXTRA_DATE) }

    private fun supplement(times: String, archived: Boolean = false) = Supplement(
        id = SUP_ID,
        name = "维生素D3",
        category = "VITAMIN_D",
        dose = "4000IU",
        frequency = "DAILY",
        times = times,
        isArchived = archived,
        createdAt = "2026-01-01T00:00:00",
        updatedAt = "2026-01-01T00:00:00",
    )

    @Test
    fun rescheduleAll_registersAlarmsForTheWholeHorizon() {
        val report = SupplementReminderScheduler.rescheduleAll(
            ctx, listOf(supplement("""["08:00","20:00"]""")),
            SupplementReminderScheduler.Settled.NONE, today, morning,
        )

        // 0..7 天 × 2 时刻 = 16 个闹钟；每一条都应带齐补剂身份三要素
        assertEquals(16, alarmIntents().size)
        val intents = alarmIntents()
        assertEquals(8, timesOf(intents).count { it == "08:00" })
        assertEquals(8, timesOf(intents).count { it == "20:00" })
        val expectedDates = (0L..7L).map { today.plusDays(it).toString() }.toSet()
        assertEquals(expectedDates, datesOf(intents).toSet())
        assertTrue(datesOf(intents).contains(today.plusDays(7).toString()))
        assertTrue("排程失败会体现在 RunReport：failed=${report.failed}", report.failed == 0)
    }

    @Test
    fun rescheduleAll_settlingOneSlotOnlyDropsThatSlot() {
        val settled = SupplementReminderScheduler.Settled(
            slotRefs = setOf(SupplementReminderScheduler.slotRef(SUP_ID, today, "08:00")),
        )

        SupplementReminderScheduler.rescheduleAll(
            ctx, listOf(supplement("""["08:00","20:00"]""")), settled, today, morning,
        )

        val intents = alarmIntents()
        // 今天 08:00 已结算 → 少这一个；今天 20:00 与之后 7 天都照排 → 15
        assertEquals(15, intents.size)
        val todayAlarms = intents.filter { it.getStringExtra(SupplementReminderReceiver.EXTRA_DATE) == today.toString() }
        assertEquals(listOf("20:00"), timesOf(todayAlarms).sorted())
        // 别的日期不受「今天已结算」影响：后面 7 天每天 08:00 都还在
        assertEquals(7, timesOf(intents).count { it == "08:00" })
        assertEquals(8, timesOf(intents).count { it == "20:00" })
    }

    @Test
    fun rescheduleAll_afterTimesChanged_cancelsAlarmsOfRemovedSlots() {
        SupplementReminderScheduler.rescheduleAll(
            ctx, listOf(supplement("""["08:00","20:00"]""")),
            SupplementReminderScheduler.Settled.NONE, today, morning,
        )
        assertEquals(16, alarmIntents().size)

        // A01：把 08:00/20:00 改成 09:00 —— 旧时刻已不在新定义里，但必须被取消掉
        val changed = supplement("""["09:00"]""")
        SupplementReminderScheduler.rescheduleAll(
            ctx, listOf(changed), SupplementReminderScheduler.Settled.NONE, today, morning,
        )

        val intents = alarmIntents()
        assertEquals(8, intents.size)
        assertTrue("改时刻后不应再有旧时刻的闹钟：${timesOf(intents)}", timesOf(intents).all { it == "09:00" })
    }

    @Test
    fun cancelAllFuture_removesEverythingRescheduleAllScheduled() {
        SupplementReminderScheduler.rescheduleAll(
            ctx, listOf(supplement("""["08:00","20:00"]""")),
            SupplementReminderScheduler.Settled.NONE, today, morning,
        )
        assertEquals(16, alarmIntents().size)

        SupplementReminderScheduler.cancelAllFuture(ctx, listOf(supplement("""["08:00","20:00"]""")), today)

        assertTrue("取消后不应残留任何补剂闹钟", alarmIntents().isEmpty())
    }

    @Test
    fun archivedSupplement_getsNoAlarmEvenWithValidTimes() {
        val archived = supplement("""["08:00","20:00"]""", archived = true)

        SupplementReminderScheduler.rescheduleAll(
            ctx, listOf(archived), SupplementReminderScheduler.Settled.NONE, today, morning,
        )

        assertTrue("已归档补剂不应排任何闹钟", alarmIntents().isEmpty())
    }

    @Test
    fun rescheduleAll_skipsSlotsAlreadyInThePast() {
        // now 已过今天 08:00，只剩 20:00 + 之后 7 天各 2 个 → 15
        val atNoon = LocalDateTime.of(today, LocalTime.parse("10:00"))
        SupplementReminderScheduler.rescheduleAll(
            ctx, listOf(supplement("""["08:00","20:00"]""")),
            SupplementReminderScheduler.Settled.NONE, today, atNoon,
        )

        val intents = alarmIntents()
        assertEquals(15, intents.size)
        assertTrue(
            "今天已过的 08:00 不应再排",
            intents.none {
                it.getStringExtra(SupplementReminderReceiver.EXTRA_DATE) == today.toString() &&
                    it.getStringExtra(SupplementReminderReceiver.EXTRA_TIME) == "08:00"
            },
        )
    }

    private companion object {
        const val SUP_ID = "sup-behavior-test"
    }
}
