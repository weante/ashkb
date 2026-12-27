package com.ashkb.app.reminder

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAlarmManager

/**
 * v1.3.13（P1-3）：`AlarmRegister.set` 的降级路径。
 *
 *  - 非精确模式（`exact = false`）以前走 `setWindow(15min)`——那不是 AllowWhileIdle，
 *    Doze 期间会被推迟到维护窗口；现在改走 `setAndAllowWhileIdle`，保住免待机唤醒。
 *  - 精确注册时若授权在「查询」与「注册」之间被 ROM 收回（抛 SecurityException），
 *    旧实现记一次失败就放弃；现在当场降级重试一次。
 *
 * 用 Robolectric 的 ShadowAlarmManager 断言真正落下的闹钟；SecurityException 分支用
 * [ExactAlarmDeniedShadow] 让 `setExactAndAllowWhileIdle` 抛异常来复现。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReminderAlarmFallbackTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val am: AlarmManager get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun pending(requestCode: Int): PendingIntent = PendingIntent.getBroadcast(
        context, requestCode, Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @Test
    fun `非精确模式走 setAndAllowWhileIdle 保住免待机唤醒`() {
        val at = 1_800_000_000_000L
        val ok = AlarmRegister.set(context, am, at, pending(701), exact = false, source = "fallback-test")
        assertTrue("注册必须成功", ok)

        val alarms = Shadows.shadowOf(am).scheduledAlarms
        assertEquals("只落一条闹钟", 1, alarms.size)
        assertTrue("降级必须是 setAndAllowWhileIdle（isAllowWhileIdle = true）", alarms.single().isAllowWhileIdle)
        assertEquals("触发时刻必须保持原值", at, alarms.single().triggerAtMs)
    }

    @Test
    @Config(shadows = [ExactAlarmDeniedShadow::class])
    fun `精确闹钟注册时被 ROM 拒绝则当场降级重试成功`() {
        val at = 1_800_000_000_000L
        val ok = AlarmRegister.set(context, am, at, pending(702), exact = true, source = "fallback-test")
        assertTrue("被拒后应降级重试成功，而不是直接记失败", ok)

        val alarms = Shadows.shadowOf(am).scheduledAlarms
        assertEquals("降级重试必须真的落下一条闹钟", 1, alarms.size)
        assertTrue("降级后的闹钟必须仍是免待机唤醒", alarms.single().isAllowWhileIdle)
        assertEquals("触发时刻必须保持原值", at, alarms.single().triggerAtMs)
    }
}

/** 模拟厂商 ROM 在 `setExactAndAllowWhileIdle` 时抛 SecurityException（精确闹钟授权被收回）。 */
@Implements(AlarmManager::class)
class ExactAlarmDeniedShadow : ShadowAlarmManager() {
    @Implementation
    override fun setExactAndAllowWhileIdle(type: Int, triggerAtTime: Long, operation: PendingIntent?) {
        throw SecurityException("exact alarm denied by ROM")
    }
}
