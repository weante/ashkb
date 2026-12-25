package com.ashkb.app.domain

import com.ashkb.app.data.entity.Supplement
import com.ashkb.app.data.entity.SupplementLog
import java.time.LocalDate

/**
 * v1.3.6：今日补剂卡上的一格——一个槽位（或整日兜底）及其状态。
 *
 * [slotKey] / [time] 与 [ScheduleCalc.PlanSlot] 同源；没有可分辨的槽位时（不提醒 / 按需 / 今天不排）
 * 给一整日格（`slotKey = null`、`time = null`），与旧版「一支补剂一行」的呈现一致。
 */
internal data class SupplementTodaySlot(
    /** `ScheduleCalc.PlanSlot.key`（口服 = "HH:mm"）；`null` = 整日兜底格。 */
    val slotKey: String?,
    /** 槽位的计划时刻（"HH:mm"）；整日兜底格为 `null`。 */
    val time: String?,
    /** done / partial / skipped；`null` = 这一格今天还没记录。 */
    val status: String?,
)

/**
 * v1.3.6：把一支补剂今天要吃的「剂」拆成卡片上的格子——**补剂按槽位打卡的 UI** 的口径来源。
 *
 * 与 `SupplementReminderScheduler.slotsFor` 同一份排期（[ScheduleCalc.slotsFor]）：提醒按槽位响，
 * 卡片就按槽位打——否则 08:00 的提醒响着，卡片上只有一个全天总开关，早上那一剂一打，
 * 全天两格一起显示「已服」（v1.3.1 起提醒已能按槽位撤防，这里补齐 UI，见 `docs/KNOWN-GAPS.md`）。
 *
 * 纯函数，不碰资源，可直接单测。
 */
internal object SupplementTodayPlan {

    /**
     * 今日格子列表：`ScheduleCalc.slotsFor` 有槽位就一槽一格；没有（不提醒 / 按需 / 今天不排）
     * 就退回唯一的一整日格（[SupplementTodaySlot.slotKey] = null）。
     *
     * 同一时刻重复配置会出现相同 key，按 key 去重（提醒调度侧对同一槽位也只排一次）。
     */
    fun slots(
        sup: Supplement,
        date: LocalDate,
        logs: List<SupplementLog>,
    ): List<SupplementTodaySlot> {
        val planned = ScheduleCalc.slotsFor(sup.toScheduleSpec(), date)
            .filter { it.time != null }
            .distinctBy { it.key }
        if (planned.isEmpty()) {
            return listOf(
                SupplementTodaySlot(
                    slotKey = null,
                    time = null,
                    status = SupplementLogStatus.loggedForSlot(logs, sup.id, null),
                ),
            )
        }
        return planned.map { slot ->
            SupplementTodaySlot(
                slotKey = slot.key,
                time = slot.time,
                status = SupplementLogStatus.loggedForSlot(logs, sup.id, slot.key),
            )
        }
    }
}
