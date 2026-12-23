package com.ashkb.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ashkb.app.AshkbApplication
import com.ashkb.app.data.repo.nowIso
import com.ashkb.app.domain.AdherenceCalc
import com.ashkb.app.domain.toScheduleSpec
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 闹钟触发：查库——已打卡则静默取消；未打卡发通知并安排 +30 分钟升级重查（上限 2 次重查）。
 */
class ReminderReceiver : BroadcastReceiver() {
    companion object {
        const val EXTRA_MED_ID = "med_id"
        const val EXTRA_SLOT_KEY = "slot_key"
        const val EXTRA_SLOT_TIME = "slot_time"
        const val EXTRA_ESCALATION = "escalation"
        const val EXTRA_FIRE_ISO = "fire_iso"

        /** v1.0.73：槽位**所属日期**（不是触发时刻的日期）——跨零点判定的锚点。 */
        const val EXTRA_SLOT_DATE = "slot_date"

        /** v1.0.73（P1-2）：本次是「稍后」触发的 snooze（不再继续升级）。 */
        const val EXTRA_SNOOZE = "snooze"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? AshkbApplication ?: return
        val medId = intent.getStringExtra(EXTRA_MED_ID) ?: return
        val slotKey = intent.getStringExtra(EXTRA_SLOT_KEY)
        val slotTime = intent.getStringExtra(EXTRA_SLOT_TIME)
        val escalation = intent.getIntExtra(EXTRA_ESCALATION, 0)
        val fireIso = intent.getStringExtra(EXTRA_FIRE_ISO) ?: nowIso()
        val snooze = intent.getBooleanExtra(EXTRA_SNOOZE, false)
        // v1.0.73（P1-4）：槽位日期缺失时（老版本排下的闹钟）退化为「触发当天」，
        // 与旧行为一致，不引入新的崩溃面。
        val slotDate = intent.getStringExtra(EXTRA_SLOT_DATE)
            ?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
            ?: java.time.LocalDate.now()

        val lock = WakeLock.acquire(context)
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = app.medicationRepository
                val med = repo.medicationById(medId) ?: return@launch
                // R6 兜底：停药（归档）后不得再提醒——防停药路径之外任何来源残留的孤儿闹钟
                if (med.isArchived) {
                    NotificationHelper.cancel(context, medId, slotKey)
                    return@launch
                }
                // 计划仍在**槽位所属日**复查：顺延 / 停用 / 改时刻后残留的旧闹钟静默取消
                // （v1.0.73：改用 slotDate；用触发日会在跨零点时误判「今天没这个槽位」而取消链条）
                if (slotKey != null && com.ashkb.app.domain.ScheduleCalc
                        .slotsFor(med.toScheduleSpec(), slotDate).none { it.key == slotKey }
                ) {
                    NotificationHelper.cancel(context, medId, slotKey)
                    return@launch
                }
                // v1.0.73（P1-1）：done 与 skipped **都算已结算**。此前只认 "done"，于是用户
                // 主动「跳过（有原因）」后，+30 加急与 +60 锁屏全屏照样轰炸——这正是
                // 「骚扰 → 用户关掉通知权限 → 提醒彻底失效」的路径。
                // v1.0.73（P1-4）：查的是**槽位所属日**的记录（跨零点时 LocalDate.now() 已是次日，
                // 会查不到 23:50 那个槽位的打卡，从而对已服的药补发提醒）。
                // v1.2.9（审查答复裁决项 2 = A）：**partial 也是已结算**。此前这里内联
                // `DONE || SKIPPED` 漏掉 partial，而项目自 v1.0.77（批次 3b）起就以
                // [AdherenceCalc.SETTLED_STATUSES] 为唯一事实来源（补记卡、漏服补发都按它算）。
                // 漏它的后果：用户明明记了「部分完成」，这一剂仍会被 +30 / +60 一路升级，
                // 到 [ReminderScheduler.MAX_ESCALATION] 时**拉起全屏锁屏**轰炸。
                // 改用集合常量，避免第三份「已结算」口径与前两处分叉。
                val settled = repo.logsForDate(slotDate)
                    .any {
                        it.medId == medId && it.slotKey == slotKey &&
                            it.status in AdherenceCalc.SETTLED_STATUSES
                    }
                if (settled) {
                    NotificationHelper.cancel(context, medId, slotKey)
                    return@launch
                }
                // v1.0.60 B8：免打扰时段静默投递（不响不震，通知栏仍可见）
                val silent = NotificationHelper.isInDndNow(context)
                // v1.0.61 B9：末级升级 → 强提醒（全屏 Intent）。
                // v1.0.73（P1-2）：snooze 一律不升级为全屏（否则「稍后」= 立刻再全屏一次）。
                val strong = !snooze && ReminderScheduler.isStrongEscalation(escalation)
                NotificationHelper.postMedReminder(
                    context, medId, slotKey, slotTime, slotDate, med.name, med.dose, escalation, silent, strong
                )
                // v1.3.3（审查 A2）：下一级时刻 = max(原定, now) + 步长。
                // 旧口径按「原定 + 步长」排：闹钟迟到时下一级已过去，立即触发、立即再排一级，
                // 用户在几秒内被连弹 2–3 次强提醒（详见 ReminderScheduler.nextEscalationAt）。
                if (!snooze && escalation < ReminderScheduler.MAX_ESCALATION) {
                    val base = runCatching { LocalDateTime.parse(fireIso) }
                        .getOrDefault(LocalDateTime.now().plusMinutes(ReminderScheduler.ESCALATION_STEP_MINUTES))
                    ReminderScheduler.scheduleEscalation(
                        context, medId, slotKey, slotTime, slotDate,
                        ReminderScheduler.nextEscalationAt(base, LocalDateTime.now()), escalation + 1
                    )
                }
            } finally {
                lock?.let { runCatching { if (it.isHeld) it.release() } }
                result.finish()
            }
        }
    }
}
