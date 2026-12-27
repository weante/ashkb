package com.ashkb.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.ashkb.app.data.entity.ExercisePlan
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 运动提醒调度（v1.0.59，B5 多源提醒之一）。
 *
 * 今日有处方但傍晚未完成时排 **18:00 首次提醒** + **20:00 / 22:00 升级重查**（各 +2h）。
 *
 * 无 [ExercisePlan] 启用 / 今日已 [com.ashkb.app.data.entity.ExerciseLog] → 不排。
 * 不依赖「今日处方是否完成」——处方是 `ExerciseEngine.todayPlan()` 算出的可执行项，
 * 是否「完成」用户说了算，不强制打卡数量。
 *
 * 与 [ReminderScheduler] 同模式：稳定 hashCode requestCode、setExactAndAllowWhileIdle
 * 降级 setWindow、now 可注入便于测试。
 *
 * **跨日无遗留**：requestCode 用 `date|esc`，明天又是新的链；今日跨日后旧闹钟已触发完成。
 */
object ExerciseReminderScheduler {
    const val MAX_ESCALATION = 2

    /** 排到第几天：0 = 今天，1 = 明天（v1.3.3 审查 A4）。 */
    const val HORIZON_DAYS = 1

    /** 18:00 首次提醒时刻——傍晚既留够白天活动时间，又不太晚打扰晚餐。 */
    private const val BASE_HOUR = 18
    private const val BASE_MINUTE = 0

    /** 每级升级间隔（分钟）——+2h：20:00 / 22:00。 */
    const val ESCALATION_STEP_MINUTES = 120L

    data class Slot(val date: LocalDate, val escalation: Int, val fire: LocalDateTime)

    /** v1.3.14（P2-5）：该槽位的计划触发时刻（接收器宽限窗验真用，与 [slotsFor] 同一公式）。 */
    fun scheduledAt(date: LocalDate, escalation: Int): LocalDateTime =
        LocalDateTime.of(date, LocalTime.of(BASE_HOUR, BASE_MINUTE))
            .plusMinutes(ESCALATION_STEP_MINUTES * escalation)

    /**
     * 纯函数：排**今日 + 明日**的 18:00 首次提醒与 20:00 / 22:00 升级重查（仅未过点）。
     *  - plan == null || !plan.isActive → 不排
     *  - hasLoggedToday → 仅跳过**今日**（明日尚未发生，不存在“已完成”）
     *  - 已过点（fire ≤ now-1min）→ 不排
     *
     * v1.3.3（审查 A4）：原来只排 today——用户在 22:00 之后 / 次日展开前没有机会重排，
     * 次日 18:00 的首次提醒只能靠冷启动或系统事件补排，杀后台或未打开 App 就整条漏掉。
     * 排到次日（其余状态变更路径仍会全量取消重建）后，次日的链开箱即用。
     */
    fun slotsFor(
        plan: ExercisePlan?,
        hasLoggedToday: Boolean,
        today: LocalDate,
        now: LocalDateTime,
    ): List<Slot> {
        if (plan == null || !plan.isActive) return emptyList()
        val out = mutableListOf<Slot>()
        for (dayOffset in 0..HORIZON_DAYS) {
            val date = today.plusDays(dayOffset.toLong())
            if (dayOffset == 0 && hasLoggedToday) continue
            for (esc in 0..MAX_ESCALATION) {
                val fire = LocalDateTime.of(date, LocalTime.of(BASE_HOUR, BASE_MINUTE))
                    .plusMinutes(ESCALATION_STEP_MINUTES * esc)
                if (fire.isAfter(now.minusMinutes(1))) out.add(Slot(date, esc, fire))
            }
        }
        return out
    }

    fun rescheduleAll(
        context: Context,
        plan: ExercisePlan?,
        hasLoggedToday: Boolean,
        today: LocalDate = LocalDate.now(),
        now: LocalDateTime = LocalDateTime.now(),
    ): ReminderHealth.RunReport {
        // v1.2.11（缺陷工单 B09）：整轮包进 AlarmRegister.reschedule——失败留档 + 返回本轮报告。
        return AlarmRegister.reschedule(context, "exercise") {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            cancelAllFuture(context, today)
            for (slot in slotsFor(plan, hasLoggedToday, today, now)) {
                schedule(context, am, slot.date, slot.escalation, slot.fire)
            }
        }
    }

    /** 取消今日 + 明日的全部运动链闹钟（与 [slotsFor] 的覆盖范围一致）。 */
    fun cancelAllFuture(context: Context, today: LocalDate = LocalDate.now()) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (dayOffset in 0..HORIZON_DAYS) {
            val date = today.plusDays(dayOffset.toLong())
            for (esc in 0..MAX_ESCALATION) {
                am.cancel(pending(context, date, esc))
            }
        }
    }

    private fun schedule(
        context: Context, am: AlarmManager,
        date: LocalDate, escalation: Int, fireAt: LocalDateTime,
    ) {
        val pi = pending(context, date, escalation)
        val at = fireAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exact = am.canScheduleExactAlarms()
        // v1.0.73（P0-1）：统一走 AlarmRegister——失败留档 + 计数，绝不静默
        AlarmRegister.set(context, am, at, pi, exact, "exercise")
    }

    private fun pending(
        context: Context, date: LocalDate, escalation: Int,
    ): PendingIntent {
        val intent = Intent(context, ExerciseReminderReceiver::class.java).apply {
            putExtra(ExerciseReminderReceiver.EXTRA_DATE, date.toString())
            putExtra(ExerciseReminderReceiver.EXTRA_ESCALATION, escalation)
        }
        return PendingIntent.getBroadcast(
            context, reqCode(date, escalation), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun reqCode(date: LocalDate, escalation: Int): Int =
        ("exc|$date|$escalation").hashCode()
}
