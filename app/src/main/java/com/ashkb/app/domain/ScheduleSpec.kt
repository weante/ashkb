package com.ashkb.app.domain

import com.ashkb.app.data.entity.Medication
import com.ashkb.app.data.entity.Supplement

/**
 * 排期计算只需要的最小字段集合——[ScheduleCalc] 从本次起不再直接依赖 [Medication]，
 * 药品与补剂各自转换成这个形状后，走同一套计算逻辑。
 *
 * 为什么不直接让 [ScheduleCalc] 认两种类型（重载 / 接口）：[Medication] 与 [Supplement]
 * 刻意保持两张独立表、两套实体（见 `MedicationLog` / `SupplementLog` 分离的既有惯例），
 * 让排期算法认一个只长「排期需要的那几个字段」的中立形状，比让算法认两种领域实体更干净——
 * 将来再有第三种"要排期的东西"，也只需要多写一个 `toScheduleSpec()`，不必改 [ScheduleCalc] 本体。
 *
 * `isInjectable` 是本次唯一需要显式标注的分支点：补剂没有"给药途径"概念，
 * 共用逻辑里一律按口服等效处理（恒为 `false`）。
 */
data class ScheduleSpec(
    val frequency: String,
    val takeTimesRaw: String?,
    val weeklyWeekday: Int?,
    val weeklyWeekday2: Int?,
    val cycleDays: Int?,
    val startDate: String,
    val isInjectable: Boolean,
)

/** 药品 → 排期规格。字段一一对应，行为零改变。 */
fun Medication.toScheduleSpec(): ScheduleSpec = ScheduleSpec(
    frequency = frequency,
    takeTimesRaw = takeTimes,
    weeklyWeekday = weeklyWeekday,
    weeklyWeekday2 = weeklyWeekday2,
    cycleDays = injCycleDays,
    startDate = startDate,
    isInjectable = route == "injection",
)

/** 补剂 → 排期规格。补剂没有给药途径，[ScheduleSpec.isInjectable] 恒为 false。 */
fun Supplement.toScheduleSpec(): ScheduleSpec = ScheduleSpec(
    frequency = frequency,
    takeTimesRaw = times,
    weeklyWeekday = weeklyWeekday,
    weeklyWeekday2 = weeklyWeekday2,
    cycleDays = cycleDays,
    startDate = startDate,
    isInjectable = false,
)
