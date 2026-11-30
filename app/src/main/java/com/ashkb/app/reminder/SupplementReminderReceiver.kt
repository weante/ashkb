package com.ashkb.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ashkb.app.AshkbApplication
import com.ashkb.app.data.db.AppDatabase
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 补剂提醒闹钟触发（v1.2.4）。
 *
 * 验真（照 [ExerciseReminderReceiver] 的范式）——三条都要查，缺一条就会发出「已经不需要」的提醒：
 *  1. `extra date` ≠ 今日 → 跨日残留，撤下通知；
 *  2. 该补剂已不在 `listActive()`（被归档 / 被删除）→ 撤下；
 *  3. 该补剂**这一剂**今日已结算 → 撤下（v1.3.1 P1 修复：此前是「今日是否打过卡」的整天口径，
 *     于是提前打了早上的那一剂，晚上那一剂的闹钟也被一起撤下；判据见
 *     [SupplementReminderScheduler.isSettledBy]）。
 *
 * **不在 Receiver 内排下一次**：未来 7 天在 [SupplementReminderScheduler.rescheduleAll] 时
 * 已全部排好（[SupplementReminderScheduler.slotsFor] 的窗口就是 0..[SupplementReminderScheduler.HORIZON_DAYS]），
 * Receiver 只负责发通知——与运动提醒链同构。
 */
class SupplementReminderReceiver : BroadcastReceiver() {
    companion object {
        const val EXTRA_SUP_ID = "sup_id"
        const val EXTRA_DATE = "date"
        const val EXTRA_TIME = "time"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val supId = intent.getStringExtra(EXTRA_SUP_ID) ?: return
        val dateStr = intent.getStringExtra(EXTRA_DATE) ?: return
        val time = intent.getStringExtra(EXTRA_TIME) ?: return
        // 应用未初始化（进程刚被拉起但 Application 还没就绪）→ 直接放弃，不崩
        if (context.applicationContext !is AshkbApplication) return

        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val db = AppDatabase.get(context)
                val today = LocalDate.now()
                if (dateStr != today.toString()) {
                    NotificationHelper.cancelSupplement(context, supId, dateStr, time)
                    return@launch
                }
                val sup = db.supplementDao().listActive().firstOrNull { it.id == supId }
                if (sup == null) {
                    NotificationHelper.cancelSupplement(context, supId, dateStr, time)
                    return@launch
                }
                // v1.2.11（缺陷工单 A01）：第四道校验——`time` 是否仍是**当前**的合法槽位。
                // 闹钟取消可能因进程被杀 / prefs 写入失败 / 用户清数据而漏掉；宁可静默不响，
                // 也不要发出「已经不需要」的提醒（改时刻、删时刻、每日改每周、归档都会造成这种哑闹钟）。
                if (!SupplementReminderScheduler.isCurrentSlot(sup, time)) {
                    NotificationHelper.cancelSupplement(context, supId, dateStr, time)
                    return@launch
                }
                // v1.3.1（P1 修复）：第五道校验——**这一剂**是否已结算，而不是「今天有没有打过卡」。
                // 按槽位判断后，07:30 提前吃掉的只是 08:00 那一剂，20:00 的提醒照旧要响。
                val logs = db.supplementLogDao().byDate(dateStr)
                if (SupplementReminderScheduler.isSettledBy(logs, sup, time, today)) {
                    NotificationHelper.cancelSupplement(context, supId, dateStr, time)
                    return@launch
                }
                // v1.0.60 B8：免打扰时段静默投递（通道降级为 IMPORTANCE_LOW，不响不震但通知栏可见）
                val silent = NotificationHelper.isInDndNow(context)
                NotificationHelper.postSupplementReminder(
                    context, supId, sup.name, sup.dose, dateStr, time, silent,
                )
            } finally {
                result.finish()
            }
        }
    }
}
