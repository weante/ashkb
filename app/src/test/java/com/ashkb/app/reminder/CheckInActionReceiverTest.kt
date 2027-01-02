package com.ashkb.app.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import com.ashkb.app.AshkbApplication
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.entity.Medication
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * v1.3.19（P1-13）：通知「已服用」[CheckInActionReceiver] 的行为测试。
 *
 * 它是一条免开应用的数据写入路径：通知上的「已服用」动作 → 写用药日志 →
 * 撤掉该槽位后续升级重查 / snooze 闹钟 → 撤通知。此前没有任何行为测试；
 * 写库失败时**不撤通知**（留给用户重试）这条口径也只写在注释里。
 *
 * 真实 Room + Robolectric（同 [BootReceiverTest]），种一种 08:00 的药，
 * 排上 esc1/esc2/snooze 三级闹钟与一条通知，再发广播。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AshkbApplication::class)
class CheckInActionReceiverTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val db: AppDatabase get() = AppDatabase.get(ctx)
    private val today: LocalDate get() = LocalDate.now()
    private val nowIso: String get() = "2026-01-01T00:00:00"

    private fun app(): AshkbApplication = ctx as AshkbApplication

    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun am(): AlarmManager = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun nm(): NotificationManager =
        ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Before
    fun allowExactAlarms() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    @Before
    fun resetDbSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
    }

    @After
    fun cancelAppScope() {
        app().appScope.cancel()
    }

    private fun launchReady() {
        runBlocking { app().startupJob?.join() }
        Shadows.shadowOf(ctx as android.app.Application)
            .grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Shadows.shadowOf(am()).scheduledAlarms.clear()
        nm().cancelAll()
    }

    private fun seedMed() = io {
        db.medicationDao().upsert(
            Medication(
                id = MED_ID,
                name = "测试药",
                nameKey = "test-med",
                medClass = "OTHER",
                route = "oral",
                dose = "1 片",
                frequency = "DAILY",
                takeTimes = """["$SLOT_TIME"]""",
                startDate = today.minusDays(3).toString(),
                createdAt = nowIso,
                updatedAt = nowIso,
            )
        )
    }

    private fun alarmIntents(): List<Intent> =
        Shadows.shadowOf(am()).scheduledAlarms.mapNotNull { alarm ->
            runCatching { Shadows.shadowOf(alarm.operation).savedIntent }.getOrNull()
        }

    private fun medAlarmIntents(): List<Intent> =
        alarmIntents().filter { it.getStringExtra(ReminderReceiver.EXTRA_MED_ID) == MED_ID }

    private fun awaitUntil(what: String, timeoutMs: Long = 20_000, cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (runCatching { cond() }.getOrDefault(false)) return
            Thread.sleep(50)
        }
        fail("等待超时：$what")
    }

    private fun scheduleSlotReminders(slotDate: LocalDate) {
        val base = LocalDateTime.of(slotDate, LocalTime.parse(SLOT_TIME))
        ReminderScheduler.scheduleEscalation(
            ctx, MED_ID, SLOT_KEY, SLOT_TIME, slotDate,
            base.plusMinutes(ReminderScheduler.ESCALATION_STEP_MINUTES), 1,
        )
        ReminderScheduler.scheduleEscalation(
            ctx, MED_ID, SLOT_KEY, SLOT_TIME, slotDate,
            base.plusMinutes(ReminderScheduler.ESCALATION_STEP_MINUTES * 2), 2,
        )
        ReminderScheduler.scheduleSnooze(ctx, MED_ID, SLOT_KEY, SLOT_TIME, slotDate)
    }

    private fun postPharmacyNotification(id: Int) {
        val channel = NotificationChannel(
            NotificationHelper.CHANNEL_MED, "用药提醒", NotificationManager.IMPORTANCE_HIGH,
        )
        nm().createNotificationChannel(channel)
        val n = Notification.Builder(ctx, NotificationHelper.CHANNEL_MED)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("测试药")
            .build()
        nm().notify(id, n)
    }

    private fun takenIntent(
        medId: String = MED_ID,
        slotDate: LocalDate = today,
        notifId: Int = NOTIF_ID,
    ) = Intent(ctx, CheckInActionReceiver::class.java).apply {
        putExtra(CheckInActionReceiver.EXTRA_MED_ID, medId)
        putExtra(CheckInActionReceiver.EXTRA_SLOT_KEY, SLOT_KEY)
        putExtra(CheckInActionReceiver.EXTRA_SLOT_TIME, SLOT_TIME)
        putExtra(CheckInActionReceiver.EXTRA_NOTIF_ID, notifId)
        putExtra(CheckInActionReceiver.EXTRA_SLOT_DATE, slotDate.toString())
    }

    @Test
    fun takenAction_writesLog_cancelsSlotReminders_andRemovesNotification() {
        launchReady()
        seedMed()
        scheduleSlotReminders(today)
        postPharmacyNotification(NOTIF_ID)
        assertEquals("前置：三级闹钟应已排上", 3, medAlarmIntents().size)
        assertEquals("前置：通知应已发", 1, Shadows.shadowOf(nm()).size())

        CheckInActionReceiver().onReceive(ctx, takenIntent())

        awaitUntil("已服动作应写入 done 日志") {
            val log = io { db.medicationLogDao().find(MED_ID, today.toString(), SLOT_KEY) }
            log?.status == "done"
        }
        awaitUntil("该槽位后续升级与 snooze 闹钟应被撤掉") { medAlarmIntents().isEmpty() }
        awaitUntil("该通知应被撤掉") { Shadows.shadowOf(nm()).size() == 0 }

        val log = io { db.medicationLogDao().find(MED_ID, today.toString(), SLOT_KEY) }
        assertNotNull(log)
        assertEquals("done", log!!.status)
        assertEquals("测试药", log.medName)
    }

    @Test
    fun takenAction_writesToSlotDate_evenWhenTriggerDayIsLater() {
        launchReady()
        seedMed()
        val slotDate = today.minusDays(1)

        CheckInActionReceiver().onReceive(ctx, takenIntent(slotDate = slotDate, notifId = NOTIF_ID))

        awaitUntil("跨零点的已服动作应写回槽位所属日（昨天）") {
            io { db.medicationLogDao().find(MED_ID, slotDate.toString(), SLOT_KEY)?.status } == "done"
        }
        val todayLogs = io { db.medicationLogDao().byDate(today.toString()) }
        assertTrue("不应把昨天的槽位记成今天", todayLogs.none { it.medId == MED_ID })

        // 没有排过该槽位闹钟 / 通知:撤闹钟/撤通知步骤不应抛异常（fire-and-forget）
        Thread.sleep(200)
    }

    @Test
    fun unknownMedication_leavesNotificationInPlaceForRetry() {
        launchReady()
        postPharmacyNotification(NOTIF_ID)

        CheckInActionReceiver().onReceive(ctx, takenIntent(medId = "ghost-med"))

        // 接收器在 IO 协程里查库，给足时间让它跑完；写库失败（药不存在）应保留通知
        Thread.sleep(800)
        assertEquals(
            "找不到药时写库失败，不应撤通知（用户还能点它重试）",
            1, Shadows.shadowOf(nm()).size(),
        )
        assertTrue(
            "不应产生任何日志",
            io { db.medicationLogDao().byDate(today.toString()) }.isEmpty(),
        )
    }

    private companion object {
        const val MED_ID = "med-checkin-test"
        const val SLOT_KEY = "08:00"
        const val SLOT_TIME = "08:00"
        const val NOTIF_ID = 424242
    }
}
