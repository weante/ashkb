package com.ashkb.app.domain

import com.ashkb.app.data.entity.Medication
import com.ashkb.app.data.entity.MedicationLog
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 补记历史用药：针对单支药，按它自己的排期把过去缺失的剂量找出来。
 *
 * 为什么是纯函数：候选槛位的生成规则（按 [ScheduleCalc.slotsFor] 逐日展开、剔除已有记录、
 * 不含按需药——[ScheduleCalc.slotsFor] 对 PRN 本就恒返回空列表）值得单独钉单测，
 * UI 与仓储层只需要「这段时间该补哪些剂」这一个问题的答案，不必各自重新解释排期规则。
 *
 * ⚠️ 已知简化：[candidatesFor] 对任意历史日期都按**当前**的 [Medication] 排期回溯——
 * 这支药若后来改过频次 / 时刻，补记时看到的是新排期，不是那天真实生效的排期。
 * 这与本应用处理历史的既有口径一致（[com.ashkb.app.domain.AdherenceCalc] 的计划口径完成度
 * 同样不做排期的历史版本化），不是本对象引入的新问题，这里只是如实写明。
 */
object MedicationBackfill {

    /** 一次补记最多回看的天数（含首尾两端）。超出此值的区间 [rangeOk] 判不合法。 */
    const val MAX_RANGE_DAYS = 30

    /** 一个待补记的候选槛位：日期 + 槛位键 + 计划时刻。PRN 不会出现在这里，它没有排期。 */
    data class Candidate(val date: LocalDate, val slotKey: String?, val slotTime: String?)

    /** 用户对某个候选槛位勾选的结果：状态（done/partial/skipped）与（needsReason 时必填的）原因。 */
    data class Entry(val candidate: Candidate, val status: String, val reason: String?)

    /**
     * 区间是否合法：起不晚于止、止不晚于 [today]、天数不超过 [MAX_RANGE_DAYS]。
     * 天数按闭区间算（含首尾两天），用 [ChronoUnit.DAYS] 的差值 + 1。
     */
    fun rangeOk(from: LocalDate, to: LocalDate, today: LocalDate): Boolean =
        !from.isAfter(to) && !to.isAfter(today) &&
            ChronoUnit.DAYS.between(from, to) + 1 <= MAX_RANGE_DAYS

    /**
     * 该药在 [from]..[to]（闭区间）里缺失的槛位：按 [ScheduleCalc.slotsFor] 逐日展开，
     * 剔除 [existingLogs] 里已经有记录的那些（按 date + slotKey 配对，与 `medication_logs`
     * 的唯一索引同一组键）。
     *
     * 与 [MedicationRepository.slotRowsFor] 同两条过滤规则：①「药开始日之前没有计划」——
     * `WEEKLY` / `BIW` 频次按星期出卡，不会自己查 `startDate`，所以这里要显式挡在循环外；
     * ② 没有计划时刻的槛位不计入（算不出"是否到点"，物化例程也不会给它生成快照，
     * 补记了也凑不出一份完整的计划剂量分母）。
     */
    fun candidatesFor(
        med: Medication,
        from: LocalDate,
        to: LocalDate,
        existingLogs: List<MedicationLog>,
    ): List<Candidate> {
        val started = runCatching { LocalDate.parse(med.startDate) }.getOrNull()
        val start = if (started != null && from.isBefore(started)) started else from
        val taken = existingLogs.map { it.date to it.slotKey }.toHashSet()
        val out = mutableListOf<Candidate>()
        var date = start
        while (!date.isAfter(to)) {
            for (slot in ScheduleCalc.slotsFor(med.toScheduleSpec(), date)) {
                val time = slot.time ?: continue
                val key = date.toString() to slot.key
                if (key !in taken) out.add(Candidate(date, slot.key, time))
            }
            date = date.plusDays(1)
        }
        return out
    }
}
