package com.ashkb.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.repo.ReminderConfigRepository
import java.time.LocalDate

/**
 * BASDAI 评估提醒闹钟触发（v1.0.59 B5）。
 *
 * 验真（v1.3.13 P0-4 重写）：[BasdaiReminderScheduler.slotStillValid]——同日仍按 nextDueDate 比对；
 * +1 / +2 天的升级重查改看「latest 与周期未变且 today 仍在 [dueDate, dueDate + MAX_ESCALATION] 内」。
 *
 * **不在 Receiver 内排下一级升级**：BASDAI 升级链（+1/+2 天 20:00）在
 * [BasdaiReminderScheduler.rescheduleAll] 时已全部排好（[BasdaiReminderScheduler.slotsFor]
 * 返回 0..MAX_ESCALATION 三档）。Receiver 只发通知，不追加排闹钟。
 */
class BasdaiReminderReceiver : BroadcastReceiver() {
    companion object {
        const val EXTRA_DUE_DATE = "due_date"
        const val EXTRA_ESCALATION = "escalation"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val dueDateStr = intent.getStringExtra(EXTRA_DUE_DATE) ?: return
        val escalation = intent.getIntExtra(EXTRA_ESCALATION, 0)
        val dueDate = runCatching { LocalDate.parse(dueDateStr) }.getOrNull() ?: return

        goAsyncWithWake(context, "basdai") {
            val db = AppDatabase.get(context)
            val prefs = ReminderConfigRepository(context)
            val today = LocalDate.now()
            val latest = db.basdaiDao().latest()
            // v1.3.13（P0-4）：不再拿 nextDueDate（逾期返回 today）与 extra 直接比较——
            // 那会把 +1 / +2 天的升级重查全部误杀。判据见 [BasdaiReminderScheduler.slotStillValid]。
            val stillValid = BasdaiReminderScheduler.slotStillValid(
                latest, prefs.basdaiCycleDays(), dueDate, today,
            )
            if (!stillValid) {
                NotificationHelper.cancelBasdai(context, dueDateStr, escalation)
                return@goAsyncWithWake
            }
            // v1.0.60 B8：免打扰时段静默投递
            val silent = NotificationHelper.isInDndNow(context)
            NotificationHelper.postBasdaiReminder(context, dueDateStr, escalation, silent)
        }
    }
}
