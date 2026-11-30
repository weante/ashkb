package com.ashkb.app.domain

import com.ashkb.app.data.entity.Supplement
import com.ashkb.app.data.entity.SupplementLog
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 补记历史服用（补剂）：针对单支补剂，按它自己的排期把过去缺记的槛位找出来。
 *
 * v1.3.1（补剂排程对齐药品）：**结构改为与 [MedicationBackfill] 对齐**——补剂现在有了
 * 完整的频次/排期能力（见 [ScheduleCalc]、[Supplement.toScheduleSpec]），一天可能有多个
 * 槛位，补记必须能分别标记每一个，否则"这天缺"这句话在多槛位场景下没有意义（分不清
 * 缺的是哪一次）。与 [MedicationBackfill] 依然刻意不合并成同一个类——沿用项目一直坚持的
 * "药品/补剂分离实现"惯例（同理 [MedHistory] / [SupplementHistory] 分离），只是内部实现
 * 现在都委托给同一份 [ScheduleCalc]。
 *
 * 旧版本（候选只有 `date`，没有槛位概念）已随本次改造废弃——那是建立在"补剂一天只打一次卡"
 * 这个已经不成立的前提上的设计。
 */
object SupplementBackfill {

    /** 一次补记最多回看的天数（含首尾两端），与 [MedicationBackfill.MAX_RANGE_DAYS] 同值同义。 */
    const val MAX_RANGE_DAYS = 30

    /** 一个待补记的候选槛位：日期 + 槛位键 + 计划时刻。结构与 [MedicationBackfill.Candidate] 对应。 */
    data class Candidate(val date: LocalDate, val slotKey: String?, val slotTime: String?)

    /** 用户对某个候选槛位勾选的结果：状态（done/partial/skipped）与（needsReason 时必填的）原因。 */
    data class Entry(val candidate: Candidate, val status: String, val reason: String?)

    /** 区间是否合法，规则与 [MedicationBackfill.rangeOk] 相同。 */
    fun rangeOk(from: LocalDate, to: LocalDate, today: LocalDate): Boolean =
        !from.isAfter(to) && !to.isAfter(today) &&
            ChronoUnit.DAYS.between(from, to) + 1 <= MAX_RANGE_DAYS

    /**
     * 该补剂在 [from]..[to]（闭区间）里缺失的槛位：按 [ScheduleCalc.slotsFor] 逐日展开，
     * 剔除 [existingLogs] 里已经出现过的槛位（按 date + slotKey 配对，与
     * `supplement_logs` 的唯一索引同一组键）。逻辑与 [MedicationBackfill.candidatesFor]
     * 几乎一字不差，只是换了实体类型——两处过滤规则同样适用：
     *  ① 补剂开始日之前没有计划，显式挡在循环外；
     *  ② 没有计划时刻的槛位不计入（算不出"是否到点"，物化例程也不会给它生成快照）。
     */
    fun candidatesFor(
        sup: Supplement,
        from: LocalDate,
        to: LocalDate,
        existingLogs: List<SupplementLog>,
    ): List<Candidate> {
        val started = runCatching { LocalDate.parse(sup.startDate) }.getOrNull()
        val start = if (started != null && from.isBefore(started)) started else from
        val taken = existingLogs.map { it.date to it.slotKey }.toHashSet()
        val out = mutableListOf<Candidate>()
        val spec = sup.toScheduleSpec()
        var date = start
        while (!date.isAfter(to)) {
            for (slot in ScheduleCalc.slotsFor(spec, date)) {
                val time = slot.time ?: continue
                val key = date.toString() to slot.key
                if (key !in taken) out.add(Candidate(date, slot.key, time))
            }
            date = date.plusDays(1)
        }
        return out
    }
}
