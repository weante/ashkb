package com.ashkb.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.ashkb.app.data.entity.BasdaiRecord
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * BASDAI 问卷提醒调度（v1.0.59，B5 多源提醒之一）。
 *
 * 按用户配置周期（默认 28 天，存 `reminder_config` prefs 不跨备份恢复）排
 * 「评估日 20:00」+ 「+1/+2 天 20:00」两次升级重查（与用药升级链上限一致）。
 *
 * 提醒时刻选 20:00：晚上评估不影响睡眠，又留晚一些时间补做；不卡阈值——
 * 哪怕 < 4.0 也提示评估（自评频率而非结果判定），高活动度警报已有
 * `HealthRepository.evaluateBasdaiAlert` 在 `saveBasdai` 内做。
 *
 * 与 [ReminderScheduler] 同模式：稳定 hashCode requestCode、setExactAndAllowWhileIdle
 * 降级 setWindow、now 可注入便于测试。
 *
 * **Receiver 兜底**：latest 改后旧闹钟可能残留（hashCode 不同），由 [BasdaiReminderReceiver]
 * 收到时重算 nextDueDate 比对——extra dueDate 与重算值不等则取消。
 */
object BasdaiReminderScheduler {
    /** 默认 BASDAI 评估周期（医学上推荐每 4 周自评）。 */
    const val DEFAULT_CYCLE_DAYS = 28L

    /** 升级链上限（与用药一致：+1/+2 天各一次）。 */
    const val MAX_ESCALATION = 2

    /** 20:00 提醒时刻。 */
    private const val HOUR = 20
    private const val MINUTE = 0

    data class Slot(val dueDate: LocalDate, val escalation: Int, val fire: LocalDateTime)

    /**
     * 纯函数：推算下次评估日。
     *  - latest == null → today（建档后立即提示首次评估）
     *  - latest.date + cycle ≤ today → today（已逾期，今日提示）
     *  - 否则 → latest.date + cycle
     */
    fun nextDueDate(latest: BasdaiRecord?, cycleDays: Long, today: LocalDate): LocalDate {
        if (latest == null) return today
        val lastDate = runCatching { LocalDate.parse(latest.date) }.getOrNull() ?: return today
        val due = lastDate.plusDays(cycleDays)
        return if (!due.isAfter(today)) today else due
    }

    /**
     * 纯函数（v1.3.13，P0-4）：闹钟触发时，这一级提醒是否仍然有效。
     *
     * 旧验真拿 [nextDueDate]（逾期 / 未评估时返回**今天**）与 extra 的 dueDate 比较：
     * 于是 dueDate = 昨天的升级重查（esc=1 / esc=2）在触发当天必然算出「today」而不相等 → 被取消。
     * BASDAI 的 +1 / +2 天两次重查因此**从未真正响过**（首日 esc=0 正常）。
     *
     * 新口径分两段：
     *  1. 同一天：只要 [nextDueDate] 仍算成 dueDate 就放行——涵盖首次评估（latest 为空）与
     *     逾期补提醒（nextDueDate 把过去的日子折算成今天）这两种合法场景；
     *  2. 升级重查（dueDate 已过去，至多 [MAX_ESCALATION] 天）：latest 未变且周期未变
     *     （latest.date + cycleDays == dueDate）才放行。用户做了评估 / 改了周期后旧链立即作废。
     */
    fun slotStillValid(latest: BasdaiRecord?, cycleDays: Long, dueDate: LocalDate, today: LocalDate): Boolean {
        if (dueDate.isAfter(today)) return false
        if (nextDueDate(latest, cycleDays, today) == dueDate) return true
        if (today.isAfter(dueDate.plusDays(MAX_ESCALATION.toLong()))) return false
        val lastDate = latest?.let { runCatching { LocalDate.parse(it.date) }.getOrNull() } ?: return true
        return lastDate.plusDays(cycleDays) == dueDate
    }

    /**
     * 纯函数：排 dueDate 20:00 + +1/+2 天 20:00 升级重查（仅未过点）。
     */
    fun slotsFor(dueDate: LocalDate, now: LocalDateTime): List<Slot> {
        val out = mutableListOf<Slot>()
        for (esc in 0..MAX_ESCALATION) {
            val day = dueDate.plusDays(esc.toLong())
            val fire = LocalDateTime.of(day, LocalTime.of(HOUR, MINUTE))
            if (fire.isAfter(now.minusMinutes(1))) out.add(Slot(dueDate, esc, fire))
        }
        return out
    }

    fun rescheduleAll(
        context: Context,
        latest: BasdaiRecord?,
        cycleDays: Long,
        today: LocalDate = LocalDate.now(),
        now: LocalDateTime = LocalDateTime.now(),
    ): ReminderHealth.RunReport {
        // v1.2.11（缺陷工单 B09）：整轮包进 AlarmRegister.reschedule——失败留档 + 返回本轮报告。
        return AlarmRegister.reschedule(context, "basdai") {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            cancelAllFuture(context, latest, cycleDays, today)
            val due = nextDueDate(latest, cycleDays, today)
            for (slot in slotsFor(due, now)) {
                schedule(context, am, slot.dueDate, slot.escalation, slot.fire)
            }
        }
    }

    fun cancelAllFuture(
        context: Context,
        latest: BasdaiRecord?,
        cycleDays: Long,
        today: LocalDate = LocalDate.now(),
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // 取消「日期窗」内所有 requestCode——不能只取消新算 dueDate。
        // 改时钟 / 换时区会让 nextDueDate 移动，旧 dueDate 的 requestCode 不同，只按新值取消会残留
        // （v1.3.2 B-8 真机验收观察到同一时刻两条：旧 (due=12-02, esc=2) 与新 (due=12-04, esc=0) 都落在 12-04 20:00）。
        // 残留闹钟触发时虽会被 BasdaiReminderReceiver 验真丢弃、不会重复弹通知，但白留一次精确唤醒。
        // 窗口取 [min(today,due)-MAX_ESCALATION, max(today,due)+MAX_ESCALATION]：闹钟尚在册说明 fire 未过点，
        // 故所有可能残留的 dueDate 必落在 today-MAX_ESCALATION 之后。
        val due = nextDueDate(latest, cycleDays, today)
        val from = minOf(today, due).minusDays(MAX_ESCALATION.toLong())
        val to = maxOf(today, due).plusDays(MAX_ESCALATION.toLong())
        var day = from
        while (!day.isAfter(to)) {
            for (esc in 0..MAX_ESCALATION) {
                am.cancel(pending(context, day, esc))
            }
            day = day.plusDays(1)
        }
    }

    private fun schedule(
        context: Context, am: AlarmManager,
        dueDate: LocalDate, escalation: Int, fireAt: LocalDateTime,
    ) {
        val pi = pending(context, dueDate, escalation)
        val at = fireAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exact = am.canScheduleExactAlarms()
        // v1.0.73（P0-1）：统一走 AlarmRegister——失败留档 + 计数，绝不静默
        AlarmRegister.set(context, am, at, pi, exact, "basdai")
    }

    private fun pending(
        context: Context, dueDate: LocalDate, escalation: Int,
    ): PendingIntent {
        val intent = Intent(context, BasdaiReminderReceiver::class.java).apply {
            putExtra(BasdaiReminderReceiver.EXTRA_DUE_DATE, dueDate.toString())
            putExtra(BasdaiReminderReceiver.EXTRA_ESCALATION, escalation)
        }
        return PendingIntent.getBroadcast(
            context, reqCode(dueDate, escalation), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun reqCode(dueDate: LocalDate, escalation: Int): Int =
        ("bas|$dueDate|$escalation").hashCode()
}
