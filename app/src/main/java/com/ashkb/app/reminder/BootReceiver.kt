package com.ashkb.app.reminder

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ashkb.app.AshkbApplication
import com.ashkb.app.data.db.AppDatabase
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 开机 / 应用更新 / 系统时间变更 / 时区变更 / 精确闹钟权限授予后：重建全部精确闹钟。
 * （内存态调度不持久；RTC_WAKEUP 闹钟随系统时间走——用户改时钟或换时区必须重排，
 * 否则提醒整体偏移——P5 提醒可靠性专项的代码层保障。）
 *
 * v1.3.3（审查 A5）：**不再自己抄一份 5 源编排**——与冷启动、备份恢复后共用
 * [AshkbApplication.rescheduleAllChains]。此前本文件少了锁屏急救卡、发作第 7 天警报、
 * 知识复核到期三条，且任何一条链抛异常都会把后面的链一起带走；共用同一入口后，
 * 三条路径不会再漂移，每条链的 `runCatching` 兜底也一并生效。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (!shouldRebuildFor(action)) return

        // v1.0.73（P1-3）：本 receiver 要重建全部闹钟（含 5 条提醒链），必须持唤醒锁，
        // 否则 CPU 中途休眠会导致整批闹钟只排了一半
        val lock = WakeLock.acquire(context)
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                NotificationHelper.ensureChannels(context)
                val app = context.applicationContext as AshkbApplication
                val db = AppDatabase.get(context)
                val meds = db.medicationDao().listActive()
                val today = LocalDate.now()
                val now = LocalDateTime.now()
                // purgeGhostSlots = false：这是删历史数据的存量清理，交给启动期那条路径
                // 一次性执行即可，开机 / 换时区不必重复扫。
                app.rescheduleAllChains(db, meds, today, now, purgeGhostSlots = false)

                // 权限回授场景顺手把 sys 通道告知一声（通道存在才发，免打扰用户）
                if (action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) {
                    val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                    if (am.canScheduleExactAlarms()) NotificationHelper.ensureChannels(context)
                }
            } finally {
                lock?.let { runCatching { if (it.isHeld) it.release() } }
                result.finish()
            }
        }
    }

    internal companion object {
        /** 哪些系统广播要求重排全部提醒链（纯函数，便于单测钉住口径）。 */
        fun shouldRebuildFor(action: String?): Boolean = when (action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> true
            // 用户手动改时钟 / 换时区：已排的 RTC 闹钟时刻全部失效
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> true
            // Android 12+：用户从系统设置回授精确闹钟权限 → 从 setWindow 升级回 setExact
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> true
            else -> false
        }
    }
}
