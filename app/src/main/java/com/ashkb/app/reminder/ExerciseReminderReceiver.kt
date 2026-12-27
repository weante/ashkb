package com.ashkb.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ashkb.app.AshkbApplication
import com.ashkb.app.data.db.AppDatabase
import java.time.LocalDate

/**
 * 运动提醒闹钟触发（v1.0.59 B5）。
 *
 * 验真：今日是否已有 ExerciseLog（用户打卡过） → 取消；否则发通知。
 * 跨日残留兜底：extra date ≠ 今日 → 取消。
 *
 * **不在 Receiver 内排下一级升级**：运动升级链（20:00 / 22:00）在
 * [ExerciseReminderScheduler.rescheduleAll] 时已全部排好（[ExerciseReminderScheduler.slotsFor]
 * 返回 0..MAX_ESCALATION 三档）。Receiver 只发通知，不追加排闹钟——
 * 用户做完运动后剩余升级触发时 Receiver 验真会发现 hasLogged=true → 取消。
 */
class ExerciseReminderReceiver : BroadcastReceiver() {
    companion object {
        const val EXTRA_DATE = "date"
        const val EXTRA_ESCALATION = "escalation"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val dateStr = intent.getStringExtra(EXTRA_DATE) ?: return
        val escalation = intent.getIntExtra(EXTRA_ESCALATION, 0)
        val app = context.applicationContext as? AshkbApplication ?: return

        goAsyncWithWake(context, "exercise") {
            val db = AppDatabase.get(context)
            val today = LocalDate.now()
            // v1.3.14（P2-5）：按 extra 的**槽位日**验真，不再按触发日——闹钟被 Doze 拖到
            // 次日凌晨才放出来时，旧写法会把本该响的提醒当跨日残留撤下。宽限窗 90 分钟。
            val parsedDate = runCatching { LocalDate.parse(dateStr) }.getOrNull()
            if (parsedDate == null) {
                NotificationHelper.cancelExercise(context, dateStr, escalation)
                return@goAsyncWithWake
            }
            val scheduled = ExerciseReminderScheduler.scheduledAt(parsedDate, escalation)
            if (dateStr != today.toString() && !TriggerGrace.within(scheduled)) {
                NotificationHelper.cancelExercise(context, dateStr, escalation)
                return@goAsyncWithWake
            }
            val hasLogged = db.exerciseLogDao().byDate(dateStr).isNotEmpty()
            if (hasLogged) {
                NotificationHelper.cancelExercise(context, dateStr, escalation)
                return@goAsyncWithWake
            }
            // v1.0.60 B8：免打扰时段静默投递
            val silent = NotificationHelper.isInDndNow(context)
            NotificationHelper.postExerciseReminder(context, dateStr, escalation, silent)
        }
    }
}
