package com.ashkb.app.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import com.ashkb.app.AshkbApplication
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.entity.FlareEvent
import com.ashkb.app.data.entity.KbEntry
import com.ashkb.app.data.entity.Medication
import com.ashkb.app.data.entity.Profile
import com.ashkb.app.data.repo.EmergencyLockscreenStore
import com.ashkb.app.domain.DerivedAlerts
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * v1.3.3（审查 A5）：BootReceiver 不再自己抄一份 5 源编排，改走
 * [AshkbApplication.rescheduleAllChains]——与冷启动、备份恢复后共用同一入口。
 *
 * 这里用真实 Room（Robolectric 的 SQLite）走完整条开机广播路径：
 * 先 `join()` 启动协程（否则它会和测试抢同一张库，断言会飘），再种夹具、发广播，
 * 断言旧 receivers 漏掉的那几条链（锁屏急救卡 / 发作第 7 天警报 / 知识复核到期）
 * 确实由 BOOT_COMPLETED 带起来，且某条链抛异常时后面的链照常执行。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AshkbApplication::class)
class BootReceiverTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val db: AppDatabase get() = AppDatabase.get(ctx)
    private val today: LocalDate get() = LocalDate.now()
    private val nowIso: String get() = "2026-01-01T00:00:00"

    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun app(): AshkbApplication = ctx as AshkbApplication

    /** 等启动期的异步初始化彻底跑完——之后库里的一切变化都只可能来自本测试。 */
    private fun joinStartup() {
        runBlocking { app().startupJob?.join() }
    }

    @Before
    fun allowExactAlarms() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    /** Robolectric 每个测试方法换一个 Application / 数据库文件；静态单例必须一起换掉，否则会撞上已关闭的旧连接。 */
    @Before
    fun resetDbSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
    }

    /**
     * v1.3.17：同一个 Gradle worker JVM 里，前一条测试的 AshkbApplication.appScope 可能还有
     * 启动收尾写入（Robolectric 换 Application 但不一定等后台协程），会和新测试的夹具抢同名库。
     * 测试结束取消本实例 scope 减少向后续测试泄漏；这是测试清理，不改生产行为。
     */
    @After
    fun cancelAppScope() {
        app().appScope.cancel()
    }

    /**
     * 夹具写入后、`boot()` 之前清掉可能由前一条测试的后台启动收尾写进来的派生警报 / 闹钟 / 通知。
     * 不清的话「boot 前应为 0」的前置断言会在 CI 慢调度下偶发失败（v1.3.17 两次 release CI 均复现）。
     * 只清本测试将要重新验证的派生产物，不动夹具本身。
     */
    private fun clearBackgroundStartupSideEffects() {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        Shadows.shadowOf(am).scheduledAlarms.clear()
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancelAll()
        io {
            db.alertDao().deleteUnackedByType(DerivedAlerts.FLARE_DAY7)
            db.alertDao().deleteUnackedByType(DerivedAlerts.REVIEW_DUE)
        }
    }

    // ------------------------------------------------------------------ 纯函数口径

    @Test
    fun shouldRebuildFor_onlySystemEventsThatInvalidateAlarms() {
        assertTrue(BootReceiver.shouldRebuildFor(Intent.ACTION_BOOT_COMPLETED))
        assertTrue(BootReceiver.shouldRebuildFor(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertTrue(BootReceiver.shouldRebuildFor(Intent.ACTION_TIME_CHANGED))
        assertTrue(BootReceiver.shouldRebuildFor(Intent.ACTION_TIMEZONE_CHANGED))
        assertTrue(
            BootReceiver.shouldRebuildFor(
                AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            )
        )
        assertFalse(BootReceiver.shouldRebuildFor(Intent.ACTION_BATTERY_CHANGED))
        assertFalse(BootReceiver.shouldRebuildFor(null))
    }

    // ------------------------------------------------------------------ 开机端到端

    /** 种一套最小夹具：资料（锁屏卡要非空）/ 一种在用药 / 一次 10 天前的活跃发作 / 一条复核过期的知识。 */
    private fun seedFixture() = io {
        db.profileDao().upsert(
            Profile(
                displayName = "测试用户",
                diagnosis = "强直性脊柱炎",
                createdAt = nowIso,
                updatedAt = nowIso,
            )
        )
        db.medicationDao().upsert(
            Medication(
                id = MED_ID,
                name = "测试药",
                nameKey = "test-med",
                medClass = "OTHER",
                route = "oral",
                dose = "1 片",
                frequency = "DAILY",
                takeTimes = """["08:00"]""",
                startDate = today.minusDays(1).toString(),
                createdAt = nowIso,
                updatedAt = nowIso,
            )
        )
        db.flareDao().insert(
            FlareEvent(
                id = "flr-boot-test",
                recordedAt = nowIso,
                startDate = today.minusDays(10).toString(),
                status = "active",
                trigger = "UNKNOWN",
            )
        )
        db.kbEntryDao().insertAll(
            listOf(
                KbEntry(
                    id = "kb-boot-review",
                    category = "edu",
                    title = "复核过期条目",
                    summary = "测试用",
                    severityLevel = "low",
                    applicableScene = "测试",
                    sourceName = "测试",
                    sourceUrl = "",
                    sourceTier = "S1",
                    adaptedAt = "2026-01-01",
                    reviewDue = today.minusDays(1).toString(),
                    version = 1,
                    payload = "{}",
                )
            )
        )
    }

    private fun grantPostNotifications() {
        Shadows.shadowOf(ctx as android.app.Application)
            .grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun boot() {
        BootReceiver().onReceive(ctx, Intent(Intent.ACTION_BOOT_COMPLETED))
    }

    private fun awaitUntil(what: String, timeoutMs: Long = 20_000, cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (runCatching { cond() }.getOrDefault(false)) return
            Thread.sleep(50)
        }
        fail("等待超时：$what")
    }

    private fun medAlarmCount(): Int {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return Shadows.shadowOf(am).scheduledAlarms.count { alarm ->
            runCatching {
                val saved = Shadows.shadowOf(alarm.operation).savedIntent
                saved.getStringExtra(ReminderReceiver.EXTRA_MED_ID) == MED_ID
            }.getOrDefault(false)
        }
    }

    private fun lockscreenCards(): Int {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return Shadows.shadowOf(nm).allNotifications.count {
            it.channelId == NotificationHelper.CHANNEL_EMERGENCY_LOCKSCREEN
        }
    }

    @Test
    fun bootCompleted_bringsUpEveryChainThatTheOldReceiverMissed() {
        joinStartup()
        grantPostNotifications()
        seedFixture()
        EmergencyLockscreenStore.setEnabled(ctx, true)
        clearBackgroundStartupSideEffects()
        // 前置：启动协程跑完时这三个「旧 receivers 漏掉」的产物都还不存在（否则断言不成立）
        assertEquals(0, io { db.alertDao().countByRef(DerivedAlerts.FLARE_DAY7, today.toString()) })
        assertEquals(0, io { db.alertDao().countByRef(DerivedAlerts.REVIEW_DUE, "kb-boot-review") })
        assertEquals(0, lockscreenCards())
        assertEquals(0, medAlarmCount())

        boot()

        // 1) 用药提醒链：我们的药排上了闹钟
        awaitUntil("开机后用药闹钟应排上") { medAlarmCount() > 0 }
        // 2) 发作第 7 天警报（此前 BootReceiver 的自抄编排没有这一条）
        awaitUntil("开机后应补出 flare_day7 警报") {
            io { db.alertDao().countByRef(DerivedAlerts.FLARE_DAY7, today.toString()) } == 1
        }
        // 3) 知识复核到期（同上）
        awaitUntil("开机后应补出 review_due 警报") {
            io { db.alertDao().countByRef(DerivedAlerts.REVIEW_DUE, "kb-boot-review") } == 1
        }
        // 4) 锁屏急救卡（同上）
        awaitUntil("开机后应发出锁屏急救卡通知") { lockscreenCards() == 1 }
    }

    @Test
    fun bootCompleted_stillRunsLaterChainsWhenAnEarlierChainThrows() {
        joinStartup()
        grantPostNotifications()
        seedFixture()
        EmergencyLockscreenStore.setEnabled(ctx, true)
        // 让靠前的一条链（复诊提醒：checkupRecordDao().listAll()）在查库时抛 SQLiteException。
        // 旧实现没有逐链兜底，这里会直接打断整批编排；新实现必须由 runCatching 吞下并继续。
        io { db.openHelper.writableDatabase.execSQL("DROP TABLE checkup_records") }
        clearBackgroundStartupSideEffects()

        boot()

        // 靠后的链仍然都到了：发作警报、复核警报（编排的最后一步）、锁屏急救卡
        awaitUntil("复诊链抛异常后仍应补出 flare_day7 警报") {
            io { db.alertDao().countByRef(DerivedAlerts.FLARE_DAY7, today.toString()) } == 1
        }
        awaitUntil("复诊链抛异常后仍应补出 review_due 警报") {
            io { db.alertDao().countByRef(DerivedAlerts.REVIEW_DUE, "kb-boot-review") } == 1
        }
        awaitUntil("复诊链抛异常后仍应发出锁屏急救卡通知") { lockscreenCards() == 1 }
    }

    private companion object {
        const val MED_ID = "med-boot-test"
    }
}
