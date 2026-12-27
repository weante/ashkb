package com.ashkb.app.reminder

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.13：提醒接收链的源码守卫（P1-4 / P1-5 / P0-4 接线）。
 *
 * 行为测试证明不了「七个接收器都改走统一入口」——只测其中一个也能全绿。这里把结构钉住：
 *  - 走 `goAsync` 的接收器必须调 [goAsyncWithWake]，且不得再手写 `goAsync()` / `CoroutineScope(` /
 *    `WakeLock.acquire(`（那意味着某一条链又回到「只有 finally 没有 catch」的旧写法）；
 *  - 久坐接收器同步完成，但异常必须留档；
 *  - `cancelAllFuture` 不得再取消 snooze（用户刚点的「稍后」不能被任何一次重排吞掉），
 *    而 `cancelSlotFuture`（已服用后撤销该槽位）必须保留取消 snooze；
 *  - BASDAI 接收器必须用 `slotStillValid` 验真；用药接收器必须先排升级链再发通知。
 */
class ReminderDurabilityGuardTest {

    private val root: File by lazy {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").exists()) return@lazy dir
            dir = dir.parentFile
        }
        File("../")
    }

    private val reminderDir = "app/src/main/java/com/ashkb/app/reminder"

    private fun src(name: String): String = File(root, "$reminderDir/$name").readText()

    /** 走 `goAsync` 的七个接收器（久坐 / 测试提醒接收器同步完成，不在此列）。 */
    private val asyncReceivers = listOf(
        "BasdaiReminderReceiver.kt",
        "BootReceiver.kt",
        "CheckInActionReceiver.kt",
        "CheckupReminderReceiver.kt",
        "ExerciseReminderReceiver.kt",
        "ReminderReceiver.kt",
        "SupplementReminderReceiver.kt",
    )

    @Test
    fun `七个异步接收器都走统一的 goAsyncWithWake`() {
        for (name in asyncReceivers) {
            val text = src(name)
            assertTrue("$name 必须调用 goAsyncWithWake", text.contains("goAsyncWithWake(context,"))
            assertFalse("$name 不得再手写 goAsync()", text.contains("= goAsync()"))
            assertFalse("$name 不得再自建 CoroutineScope", text.contains("CoroutineScope("))
            assertFalse("$name 不得再自己取唤醒锁", text.contains("WakeLock.acquire("))
        }
    }

    @Test
    fun `统一入口自己负责唤醒锁_异常留档_必定释放`() {
        val text = src("WakeLock.kt")
        val start = text.indexOf("internal fun BroadcastReceiver.goAsyncWithWake(")
        assertTrue("找不到 goAsyncWithWake 的声明", start >= 0)
        val body = text.substring(start)
        assertTrue("必须取唤醒锁", body.contains("WakeLock.acquire(appContext)"))
        assertTrue("必须先 goAsync 再起协程", body.contains("val result = goAsync()"))
        assertTrue("必须捕获 Throwable 并留档", body.contains("catch (expected: Throwable)"))
        assertTrue("留档必须走 CrashLogger", body.contains("CrashLogger.recordNonFatal(appContext,"))
        assertTrue("必须在 finally 里 finish()", body.contains("result.finish()"))
        assertTrue("必须释放唤醒锁", body.contains("it.release()"))
    }

    @Test
    fun `久坐接收器同步完成但异常必须留档`() {
        val text = src("SedentaryReminderReceiver.kt")
        assertTrue("必须 catch Throwable", text.contains("catch (expected: Throwable)"))
        assertTrue("必须写 CrashLogger", text.contains("CrashLogger.recordNonFatal(context,"))
    }

    @Test
    fun `cancelAllFuture 不再取消 snooze 而 cancelSlotFuture 仍保留`() {
        val text = src("ReminderScheduler.kt")
        val cancelAll = text.substring(text.indexOf("fun cancelAllFuture("), text.indexOf("fun cancelSlotFuture("))
        assertFalse("cancelAllFuture 不得再取消 snooze", cancelAll.contains("snooze = true"))
        val cancelSlot = text.substring(text.indexOf("fun cancelSlotFuture("))
        assertTrue("cancelSlotFuture 仍必须撤销该槽位的 snooze", cancelSlot.contains("snooze = true"))
    }

    @Test
    fun `BASDAI 接收器改用 slotStillValid 验真`() {
        val text = src("BasdaiReminderReceiver.kt")
        assertTrue(
            "必须调用 slotStillValid(latest, prefs.basdaiCycleDays(), dueDate, today)",
            text.contains("BasdaiReminderScheduler.slotStillValid("),
        )
        assertFalse("不得再拿 nextDueDate 直接与 dueDate 比较", text.contains("nextDueDate(latest"))
    }

    @Test
    fun `用药接收器先排升级链再发通知`() {
        val text = src("ReminderReceiver.kt")
        val esc = text.indexOf("ReminderScheduler.scheduleEscalation(")
        val notify = text.indexOf("NotificationHelper.postMedReminder(")
        assertTrue("找不到 scheduleEscalation 调用", esc >= 0)
        assertTrue("找不到 postMedReminder 调用", notify >= 0)
        assertTrue("必须先排升级链，再发通知（进程被杀也不丢后续重查）", esc < notify)
    }

    @Test
    fun `AlarmRegister 精确注册被拒时降级重试_非精确也走 AllowWhileIdle`() {
        val text = src("AlarmRegister.kt")
        assertTrue("必须捕获 SecurityException", text.contains("catch (denied: SecurityException)"))
        assertTrue("被拒后必须用 setAndAllowWhileIdle 重试", text.contains("am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)"))
        assertFalse("不得再降级为 setWindow", text.contains("am.setWindow("))
    }
}
