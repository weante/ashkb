package com.ashkb.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ashkb.app.AshkbApplication
import com.ashkb.app.CrashLogger
import com.ashkb.app.data.db.AppDatabase
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * v1.3.14（P1-1）：**每日续排锚点**。
 *
 * 所有提醒链都是「滚动 7 天窗口」的一次性快照：窗口滑过去以后没有任何机制再往后排，
 * 用户不开应用就会在第 8 天开始一条提醒也收不到。这里补一个**每天固定时刻**的
 * 一次性闹钟（触发后自己再排明天的那一次）：到点调 [AshkbApplication.rescheduleAllChains]
 * 把全部链重排一遍。时刻取 00:30——在旧窗口到期（次日 00:00）之后、用户起床之前。
 *
 * 另外 [claimResumeReschedule] 给 [com.ashkb.app.MainActivity.onResume] 用：
 * 每天第一次回到前台（或解锁后回到应用）也补一次重排——闹钟可能被厂商 ROM 清掉，
 * 回前台补排是零成本的双保险（同一日期只跑一次，共享 prefs 闸门）。
 */
object DailyRescheduleAnchor {
    /** 固定 requestCode（与所有槽位哈希不冲突的常量）——重排只覆盖，不会叠出多个锚点。 */
    const val REQUEST_CODE = 0x4153480B

    private const val PREF = "app_prefs"
    private const val K_LAST_RESUME = "last_resume_reschedule_date"

    /** 锚点触发时刻。取 00:30：旧窗口到 00:00 为止，此时重排正好接上。 */
    private val ANCHOR_TIME: LocalTime = LocalTime.of(0, 30)

    /** 下一次锚点触发时刻（严格晚于 now）。纯函数，供单测。 */
    fun nextFireAt(now: LocalDateTime): LocalDateTime {
        val at = LocalDateTime.of(now.toLocalDate(), ANCHOR_TIME)
        return if (at.isAfter(now)) at else at.plusDays(1)
    }

    /**
     * 注册下一次每日续排锚点（幂等：固定 requestCode + FLAG_UPDATE_CURRENT 覆盖旧值）。
     * @return 是否成功交给 AlarmManager。
     */
    fun schedule(context: Context, now: LocalDateTime = LocalDateTime.now()): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val fireAt = nextFireAt(now)
        val pi = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, DailyAnchorReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val at = fireAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exact = runCatching { am.canScheduleExactAlarms() }.getOrDefault(false)
        // 不走 AlarmRegister 的台账：锚点不是「提醒」，不该把自检页的「最近一次重排」数字冲掉。
        return runCatching {
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
            true
        }.recoverCatching { e ->
            if (e is SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                true
            } else {
                throw e
            }
        }.getOrElse { e ->
            CrashLogger.recordNonFatal(context, "每日续排锚点注册失败", e)
            false
        }
    }

    /**
     * `MainActivity.onResume` 的按日节流闸门：同一 date 只有第一次返回 true。
     * 用共享 prefs 而不是进程内变量——进程被杀重启后也要保持「今天已经补排过」。
     */
    fun claimResumeReschedule(context: Context, today: LocalDate = LocalDate.now()): Boolean {
        val p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (p.getString(K_LAST_RESUME, null) == today.toString()) return false
        p.edit().putString(K_LAST_RESUME, today.toString()).apply()
        return true
    }
}

/**
 * v1.3.14（P1-1）：每日续排锚点的 Receiver。
 *
 * 到点 → 重排全部提醒链（与冷启动 / 开机共用 [AshkbApplication.rescheduleAllChains]，
 * 不会把任何一条链漏掉）→ 再注册明天的锚点（一次性闹钟不带重复：每次触发都重新注册）。
 */
class DailyAnchorReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (context.applicationContext !is AshkbApplication) return
        goAsyncWithWake(context, "daily_anchor") {
            val app = context.applicationContext as AshkbApplication
            val db = AppDatabase.get(context)
            val meds = db.medicationDao().listActive()
            val today = LocalDate.now()
            val now = LocalDateTime.now()
            app.rescheduleAllChains(db, meds, today, now, purgeGhostSlots = false)
            // 每天一次的续排锚点：本轮走完立即排下一次（若本轮异常被 goAsyncWithWake 吞掉，
            // 下一次的闹钟就不存在了——所以 schedule 放在 rescheduleAllChains 之后仍在同一 block 内）。
            DailyRescheduleAnchor.schedule(context, now)
        }
    }
}
