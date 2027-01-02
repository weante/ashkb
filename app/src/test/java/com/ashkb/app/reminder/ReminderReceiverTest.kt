package com.ashkb.app.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import com.ashkb.app.AshkbApplication
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.entity.Medication
import com.ashkb.app.data.entity.MedicationLog
import com.ashkb.app.data.repo.ReminderConfigRepository
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * v1.3.19（P1-13）：`ReminderReceiver` 的第一条**行为**回归锁。
 *
 * 背景：审计 P1-13 指出「关键业务链路零行为测试覆盖」——此前 `ReminderReceiver` 的
 * 判定条件只以源码字符串断言（Guard 测试）存在，真正跑一遍 `onReceive` 的测试为零。
 * 本类用 Robolectric + 真 Room（与 [BootReceiverTest] 同口径）走完投递路径：
 * 种药 → 发广播 → 等异步协程 → 断言「有没有通知、有没有下一级闹钟」。
 *
 * 覆盖的分支（每条都对应一次真实回归的入口）：
 *  - 未结算：发 CHANNEL_MED 通知，并排下一级升级重查（escalation+1）；
 *  - 已结算（done / partial / skipped）：撤掉已有通知，不再排闹钟；
 *  - 已归档：不发通知；
 *  - 槽位已不在计划里（改时刻后的残留闹钟）：不发通知；
 *  - 末级升级 escalation == MAX：直接强提醒，不再排下一级；
 *  - snooze：即使 escalation == MAX 也不按强提醒处理，不再升级；
 *  - 免打扰：普通提醒走静默通道，末级强提醒仍走 CHANNEL_MED（v1.3.14 P2-8）；
 *  - 跨零点：按 EXTRA_SLOT_DATE（槽位所属日）查结算，而不是按触发日。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AshkbApplication::class)
class ReminderReceiverTest {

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

    /** Robolectric 每测换 Application / 数据库文件；静态单例必须一起换（同 BootReceiverTest）。 */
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

    private fun seedMed(archived: Boolean = false) = io {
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
                isArchived = archived,
            )
        )
    }

    private fun seedLog(status: String, slotDate: LocalDate = today) = io {
        db.medicationLogDao().upsert(
            MedicationLog(
                id = "mlog-receiver-test",
                date = slotDate.toString(),
                recordedAt = nowIso,
                medId = MED_ID,
                medKey = "test-med",
                medName = "测试药",
                doseSnapshot = "1 片",
                scheduledTime = SLOT_TIME,
                slotKey = SLOT_KEY,
                status = status,
            )
        )
    }

    private fun awaitUntil(what: String, timeoutMs: Long = 20_000, cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (runCatching { cond() }.getOrDefault(false)) return
            Thread.sleep(50)
        }
        fail("等待超时：$what")
    }

    private fun waitNoLongerThan(ms: Long) = Thread.sleep(ms)

    private fun notifications(): List<Notification> = Shadows.shadowOf(nm()).allNotifications.toList()

    private fun medNotifications(): List<Notification> =
        notifications().filter { it.channelId == NotificationHelper.CHANNEL_MED }

    private fun titleOf(n: Notification): String =
        n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()

    private fun alarmIntents(): List<Intent> =
        Shadows.shadowOf(am()).scheduledAlarms.mapNotNull { alarm ->
            runCatching { Shadows.shadowOf(alarm.operation).savedIntent }.getOrNull()
        }

    private fun medAlarmIntents(): List<Intent> =
        alarmIntents().filter { it.getStringExtra(ReminderReceiver.EXTRA_MED_ID) == MED_ID }

    private fun fireAtFor(slotDate: LocalDate, escalation: Int): LocalDateTime =
        LocalDateTime.of(slotDate, LocalTime.parse(SLOT_TIME))
            .plusMinutes(ReminderScheduler.ESCALATION_STEP_MINUTES * escalation)

    private fun fire(
        escalation: Int,
        slotDate: LocalDate = today,
        slotKey: String? = SLOT_KEY,
        slotTime: String? = SLOT_TIME,
        snooze: Boolean = false,
    ) {
        val intent = Intent(ctx, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_MED_ID, MED_ID)
            putExtra(ReminderReceiver.EXTRA_SLOT_KEY, slotKey)
            putExtra(ReminderReceiver.EXTRA_SLOT_TIME, slotTime)
            putExtra(ReminderReceiver.EXTRA_SLOT_DATE, slotDate.toString())
            putExtra(ReminderReceiver.EXTRA_ESCALATION, escalation)
            putExtra(
                ReminderReceiver.EXTRA_FIRE_ISO,
                fireAtFor(slotDate, escalation).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
            )
            putExtra(ReminderReceiver.EXTRA_SNOOZE, snooze)
        }
        ReminderReceiver().onReceive(ctx, intent)
    }

    /** 先摆一条「该槽位此前已发过的通知」，再用一个可观察的撤通知信号判断接收器走完了分支。 */
    private fun postExistingNotification(slotKey: String = SLOT_KEY, slotTime: String = SLOT_TIME) {
        NotificationHelper.postMedReminder(
            context = ctx, medId = MED_ID, slotKey = slotKey, slotTime = slotTime,
            slotDate = today, medName = "测试药", dose = "1 片", escalation = 0,
        )
        awaitUntil("前置通知应已发出") { notifications().isNotEmpty() }
    }

    @Test
    fun attackedBranch_unsettled_postsMedNotificationAndSchedulesNextEscalation() {
        launchReady()
        seedMed()

        fire(escalation = 0)

        awaitUntil("未结算应有用药提醒通知") { medNotifications().isNotEmpty() }
        val n = medNotifications().single()
        assertTrue("通知标题应带药名：${titleOf(n)}", titleOf(n).contains("测试药"))

        awaitUntil("应排下一级升级重查") { medAlarmIntents().isNotEmpty() }
        val next = medAlarmIntents().single()
        assertEquals(1, next.getIntExtra(ReminderReceiver.EXTRA_ESCALATION, -1))
        assertEquals(SLOT_KEY, next.getStringExtra(ReminderReceiver.EXTRA_SLOT_KEY))
        assertEquals(today.toString(), next.getStringExtra(ReminderReceiver.EXTRA_SLOT_DATE))
        assertFalse(next.getBooleanExtra(ReminderReceiver.EXTRA_SNOOZE, false))
    }

    @Test
    fun settledStatuses_each_cancelExistingNotificationAndScheduleNothing() {
        launchReady()
        seedMed()

        for (status in listOf("done", "skipped", "partial")) {
            seedLog(status)
            postExistingNotification()

            fire(escalation = 0)

            awaitUntil("状态 $status 应视为已结算并撤掉通知") { notifications().isEmpty() }
            waitNoLongerThan(300)
            assertTrue("状态 $status 不应再排任何升级闹钟", medAlarmIntents().isEmpty())
            nm().cancelAll()
        }
    }

    @Test
    fun archivedMedication_cancelsNotificationAndSchedulesNothing() {
        launchReady()
        seedMed(archived = true)
        postExistingNotification()

        fire(escalation = 0)

        awaitUntil("已归档药品不应再收到提醒") { notifications().isEmpty() }
        waitNoLongerThan(300)
        assertTrue("已归档药品不应排任何闹钟", medAlarmIntents().isEmpty())
    }

    @Test
    fun staleSlotKey_notInTodaysPlan_cancelsNotificationAndSchedulesNothing() {
        launchReady()
        seedMed()
        postExistingNotification(slotKey = "09:15", slotTime = "09:15")

        fire(escalation = 0, slotKey = "09:15", slotTime = "09:15")

        awaitUntil("已不在计划里的槽位应静默取消") { notifications().isEmpty() }
        waitNoLongerThan(300)
        assertTrue("残留槽位不应排升级闹钟", medAlarmIntents().isEmpty())
    }

    @Test
    fun finalEscalation_notifiesButDoesNotScheduleAnotherLevel() {
        launchReady()
        seedMed()

        fire(escalation = ReminderScheduler.MAX_ESCALATION)

        awaitUntil("末级升级应发出强提醒") { medNotifications().isNotEmpty() }
        val n = medNotifications().single()
        assertTrue("默认强提醒标题仍带药名：${titleOf(n)}", titleOf(n).contains("测试药"))
        waitNoLongerThan(300)
        assertTrue("已是最后一档，不应再排升级", medAlarmIntents().isEmpty())
    }

    @Test
    fun snoozeAtMaxLevel_isNotStrongAndDoesNotReschedule() {
        launchReady()
        seedMed()

        fire(escalation = ReminderScheduler.MAX_ESCALATION, snooze = true)

        awaitUntil("稍后提醒应发出") { medNotifications().isNotEmpty() }
        val n = medNotifications().single()
        assertTrue("snooze 走升级文案（带药名），不是强提醒文案", titleOf(n).contains("测试药"))
        waitNoLongerThan(300)
        assertTrue("snooze 不再继续升级", medAlarmIntents().isEmpty())
    }

    @Test
    fun dndWindow_nonStrongReminderUsesSilentChannel() {
        launchReady()
        seedMed()
        enableDndWindow()

        fire(escalation = 0)

        awaitUntil("免打扰时段仍应投递（静默通道）") { notifications().isNotEmpty() }
        assertEquals(NotificationHelper.CHANNEL_REMINDER_SILENT, notifications().single().channelId)
    }

    @Test
    fun dndWindow_finalStrongReminderStillUsesMedChannel() {
        launchReady()
        seedMed()
        enableDndWindow()

        fire(escalation = ReminderScheduler.MAX_ESCALATION)

        awaitUntil("末级强提醒不受免打扰静音降级") { notifications().isNotEmpty() }
        assertEquals(NotificationHelper.CHANNEL_MED, notifications().single().channelId)
    }

    @Test
    fun crossMidnight_settledCheckUsesSlotDateNotTriggerDay() {
        launchReady()
        seedMed()
        val slotDate = today.minusDays(1)
        seedLog("done", slotDate = slotDate)
        postExistingNotification()

        // 触发日已是「今天」，但闹钟属于昨天 08:00 那个槽位 → 必须查昨天的记录才算已结算
        fire(escalation = 1, slotDate = slotDate)

        awaitUntil("跨零点应按槽位所属日查到已服并撤通知") { notifications().isEmpty() }
        waitNoLongerThan(300)
        assertTrue("已结算的跨零点槽位不应再排升级", medAlarmIntents().isEmpty())
        assertNotNull(io { db.medicationLogDao().find(MED_ID, slotDate.toString(), SLOT_KEY) })
    }

    private fun enableDndWindow() {
        val cfg = ReminderConfigRepository(ctx)
        val now = LocalDateTime.now()
        cfg.setDndEnabled(true)
        cfg.setDndStart(now.minusHours(2).format(DateTimeFormatter.ofPattern("HH:mm")))
        cfg.setDndEnd(now.plusHours(3).format(DateTimeFormatter.ofPattern("HH:mm")))
    }

    private companion object {
        const val MED_ID = "med-receiver-test"
        const val SLOT_KEY = "08:00"
        const val SLOT_TIME = "08:00"
    }
}
