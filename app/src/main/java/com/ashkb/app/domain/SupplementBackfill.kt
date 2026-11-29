package com.ashkb.app.domain

import com.ashkb.app.data.entity.SupplementLog
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 补记历史服用（补剂）：针对单支补剂，把过去缺记的日子找出来。
 *
 * 与 [MedicationBackfill] 刻意不合并（同一条理由见 [MedHistory] / [SupplementHistory] 分离的说明）：
 * 补剂没有 [com.ashkb.app.data.entity.PlannedSlot] 这个概念——它的完成度是**记录内口径**
 * （见 [AdherenceCalc.completionByStatus] 的 KDoc：补剂走纯状态词表汇总，不配对任何计划槛位），
 * 一支补剂一天只打卡一次（`slot_key` 恒为 NULL），不像药品那样有「一天几剂、哪几天该吃」的排期。
 * 因此这里的候选槛位只是「这一天有没有记录」，不需要 [ScheduleCalc.slotsFor] 那一套，
 * 补记写入后也不需要像药品那样额外物化计划快照——报表那边本来就不读任何计划表。
 */
object SupplementBackfill {

    /** 一次补记最多回看的天数（含首尾两端），与 [MedicationBackfill.MAX_RANGE_DAYS] 同值同义。 */
    const val MAX_RANGE_DAYS = 30

    /** 一个待补记的候选日期——补剂没有槛位键，一天就是一个候选。 */
    data class Candidate(val date: LocalDate)

    /** 用户对某个候选日期勾选的结果：状态（done/partial/skipped）与（needsReason 时必填的）原因。 */
    data class Entry(val candidate: Candidate, val status: String, val reason: String?)

    /** 区间是否合法，规则与 [MedicationBackfill.rangeOk] 相同。 */
    fun rangeOk(from: LocalDate, to: LocalDate, today: LocalDate): Boolean =
        !from.isAfter(to) && !to.isAfter(today) &&
            ChronoUnit.DAYS.between(from, to) + 1 <= MAX_RANGE_DAYS

    /**
     * [from]..[to]（闭区间）里缺失记录的日期：逐日展开，剔除 [existingLogs] 里已经出现过的日期
     * （按 `date` 即可——该补剂一天只会有一次"已结算"表态，多行是连点留下的历史脏数据，
     * 只要那天出现过就不算缺）。
     */
    fun candidatesFor(from: LocalDate, to: LocalDate, existingLogs: List<SupplementLog>): List<Candidate> {
        val taken = existingLogs.map { it.date }.toHashSet()
        val out = mutableListOf<Candidate>()
        var date = from
        while (!date.isAfter(to)) {
            if (date.toString() !in taken) out.add(Candidate(date))
            date = date.plusDays(1)
        }
        return out
    }
}
