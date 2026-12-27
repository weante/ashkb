package com.ashkb.app.reminder

import java.time.LocalDateTime

/**
 * v1.3.14（P2-5）：**提醒触发宽限窗**。
 *
 * 补剂 / 运动两个 Receiver 旧写法：`extra date != 今日` 就静默取消。可闹钟完全可能
 * 在次日凌晨才被系统放出来（Doze / 省电限制 / 设备刚醒）——按「触发日」验真会把
 * 本应响的提醒当跨日残留撤掉。
 *
 * 改为按 **extra 的槽位日**验真：只要 now 还在「计划时刻起 90 分钟内」就照常投递。
 * 同一天仍按原语义（不设下限，避免精确闹钟提前几十毫秒唤醒被误杀）。
 */
internal object TriggerGrace {
    const val WINDOW_MINUTES = 90L

    fun within(scheduled: LocalDateTime, now: LocalDateTime = LocalDateTime.now()): Boolean =
        !now.isBefore(scheduled) && !now.isAfter(scheduled.plusMinutes(WINDOW_MINUTES))
}
