package com.ashkb.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ashkb.app.AshkbApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 通知「已服用」动作：免开应用直接写库打卡，取消通知并重排后续提醒 */
class CheckInActionReceiver : BroadcastReceiver() {
    companion object {
        const val EXTRA_MED_ID = "med_id"
        const val EXTRA_SLOT_KEY = "slot_key"
        const val EXTRA_SLOT_TIME = "slot_time"
        const val EXTRA_NOTIF_ID = "notif_id"

        /** v1.0.73（P1-4）：槽位所属日期——跨零点打卡要记回原槽位那天。 */
        const val EXTRA_SLOT_DATE = "slot_date"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? AshkbApplication ?: return
        val medId = intent.getStringExtra(EXTRA_MED_ID) ?: return
        val slotKey = intent.getStringExtra(EXTRA_SLOT_KEY)
        val slotTime = intent.getStringExtra(EXTRA_SLOT_TIME)
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
        // 老版本排下的通知没有这个 extra → 退化为「今天」，与旧行为一致
        val slotDate = intent.getStringExtra(EXTRA_SLOT_DATE)
            ?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }

        val lock = WakeLock.acquire(context)
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = app.medicationRepository
                val ok = runCatching {
                    repo.checkInByMedId(medId, slotKey, slotTime, slotDate)
                }.getOrDefault(false)
                if (ok) {
                    // v1.3.3（审查 B6）：该槽位后续升级重查闹钟已无必要——主动撤掉，
                    // 不再只靠 ReminderReceiver 触发时查库跳过。
                    runCatching {
                        ReminderScheduler.cancelSlotFuture(
                            context, medId, slotKey, slotTime,
                            slotDate ?: java.time.LocalDate.now(),
                        )
                    }
                    NotificationHelper.cancel(context, medId, slotKey)
                    if (notifId != -1) {
                        androidx.core.app.NotificationManagerCompat.from(context).cancel(notifId)
                    }
                }
                // 写库失败（药已不存在 / 异常）时不撤通知：让用户还能点到它重试
            } finally {
                lock?.let { runCatching { if (it.isHeld) it.release() } }
                result.finish()
            }
        }
    }
}
