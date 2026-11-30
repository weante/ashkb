package com.ashkb.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.ashkb.app.data.entity.Supplement
import com.ashkb.app.domain.ScheduleCalc
import com.ashkb.app.domain.toScheduleSpec
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 补剂提醒调度（v1.2.4）。
 *
 * **为什么现在才补上**：`Supplement` 从 M2 起就有 `frequency` / `times` 两列，但全仓
 * **没有任何补剂调度器**——「编辑补剂」弹层也从来没有时刻输入，于是补剂永远不会有提醒
 * （用户反馈的原话：「补剂没法设置每日提醒」）。本对象补上这一环。
 *
 * **窗口与 [ReminderScheduler] 一致（未来 7 天）**：用药链就是这个窗口，补剂跟它对齐——
 * 一周不开应用也不会漏提醒，更长的缺口靠启动 / 开机重排续上。
 *
 * ⚠️ **补剂打卡是「按天」记的**：`SupplementLog.slotKey` 恒为 NULL（一天一行，见
 * `WellnessViewModel.checkInSupplement`）。所以「今日已打卡」是**整支补剂**的状态，
 * 而不是某个时刻的状态——一天里第一个时刻打过卡，当天其余时刻的提醒会被静默撤下。
 * 这不是缺陷，而是与界面一致的语义：卡片上那支补剂此刻就显示「已服用」，
 * 再为它发第二次提醒只会自相矛盾。
 *
 * requestCode = `sup|supId|date|time` 稳定哈希——重排幂等，覆盖旧闹钟。
 */
object SupplementReminderScheduler {
    /** 与 [ReminderScheduler.HORIZON_DAYS] 对齐：未来 7 天。 */
    const val HORIZON_DAYS = 7L

    /**
     * v1.2.11（缺陷工单 A01）：**已注册槽位的本地记录**。
     *
     * 为什么需要它：[cancelAllFuture] 只能遍历「当前」`sup.times` 去取消，而用户把 08:00 改成
     * 20:00 之后，08:00 已经不在 `times` 里了——那个闹钟谁也取消不掉，第二天照旧响，
     * 点进去却找不到任何 08:00 的补剂。系统 `AlarmManager` 没有「列出我排了哪些闹钟」的公开
     * API（`AlarmManager` 只提供 cancel），所以必须自己记下「我排过哪些」。
     *
     * 为什么用 `SharedPreferences` 而不是新表：这是一份**可丢弃的缓存**——记错了最多漏取消
     * 一个闹钟（接收器还有第二道校验会静默撤下），而加一张表要动 schema、要迁移、要维护。
     * 键格式 `supId|yyyy-MM-dd|HH:mm`；`supId` 由 `Ids.new` 生成，不含 `|`。
     */
    private const val PREFS = "supplement_alarms"
    private const val KEY_REGISTERED = "registered"
    private const val KEY_SEP = '|'

    data class Slot(val date: LocalDate, val supId: String, val time: String, val fire: LocalDateTime)

    /**
     * v1.3.1（补剂排程对齐药品）：**"该不该排"这一步改用 [ScheduleCalc.slotsFor]**——
     * 不再局限于 `frequency == "daily"`，补剂现在能表达药品的全部频次（每周/周期/自定义等）。
     *
     * 刻意**不**跟进的部分（设计文档 §2.2 已确认）：
     *  · 不加 M10 全屏升级链——补剂维生素漏吃一次不该被全屏打断，本调度器继续是"排一次、
     *    不追问"的简单提醒。
     *  · [loggedToday] 的"当天已打卡=当天其余提醒全撤"语义**不变**——这是刻意保留的产品决定
     *    （见本文件类 KDoc），本次改排期来源不改这条规则。
     */
    fun slotsFor(
        sup: Supplement,
        date: LocalDate,
        loggedToday: Boolean,
        now: LocalDateTime,
    ): List<Slot> {
        if (sup.isArchived || loggedToday) return emptyList()
        return ScheduleCalc.slotsFor(sup.toScheduleSpec(), date).mapNotNull { slot ->
            val time = slot.time ?: return@mapNotNull null
            val fire = LocalDateTime.of(date, LocalTime.parse(time))
            if (fire.isBefore(now.minusMinutes(1))) null else Slot(date, sup.id, time, fire)
        }
    }

    /**
     * `times` JSON 数组 → List<"HH:mm">。
     *
     * v1.2.10（审查 CRITICAL-1）：改为直接委托 [ScheduleCalc.parseTimes] —— 本函数与
     * [ScheduleCalc.takeTimesOf] 此前是**两份逐字重复的实现**，重复的代价就是 CRITICAL-1：
     * 写入侧改了格式、读取侧漏改一处，而绿色的测试钉着旧假设。留一份实现，漏改就不可能发生。
     */
    fun parseTimes(raw: String?): List<String> = ScheduleCalc.parseTimes(raw)

    fun rescheduleAll(
        context: Context,
        supplements: List<Supplement>,
        loggedToday: Set<String>,
        today: LocalDate = LocalDate.now(),
        now: LocalDateTime = LocalDateTime.now(),
    ): ReminderHealth.RunReport {
        // v1.2.11（缺陷工单 B09）：整轮包进 AlarmRegister.reschedule——失败留档 + 返回本轮报告。
        return AlarmRegister.reschedule(context, "supplement") {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            cancelAllFuture(context, supplements, today)
            val registered = mutableSetOf<String>()
            for (sup in supplements) {
                for (dayOffset in 0..HORIZON_DAYS) {
                    val date = today.plusDays(dayOffset)
                    // 「今日已打卡」只对今天成立：未来 7 天当然还没有打卡记录
                    val logged = date == today && sup.id in loggedToday
                    for (slot in slotsFor(sup, date, logged, now)) {
                        schedule(context, am, slot)
                        registered += slotKey(slot.supId, slot.date, slot.time)
                    }
                }
            }
            writeRegistered(context, registered)
        }
    }

    /**
     * 取消未来窗口内该批补剂的全部闹钟。
     *
     * v1.2.11（缺陷工单 A01）两段式：
     *  ① 先取消**记录在案**的槽位——与当前 `times` 无关。这是 A01 的修复点：用户把 08:00
     *     改成 20:00 后 08:00 已不在 `times` 里，只有记录能把它捞出来取消；
     *  ② 再按当前定义扫一遍，覆盖「本机制上线前就排下」的历史闹钟（它们没被记录过）。
     *
     * 不做这一步的后果（A01 原文）：改时刻后旧闹钟照旧响，点进去找不到对应槽位；
     * 删除时刻 / 每日改每周 / 归档 三条路径同样留下哑闹钟。
     */
    fun cancelAllFuture(
        context: Context,
        supplements: List<Supplement>,
        today: LocalDate = LocalDate.now(),
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelRegistered(context, am)
        for (sup in supplements) {
            for (dayOffset in 0..HORIZON_DAYS) {
                val date = today.plusDays(dayOffset)
                for (time in parseTimes(sup.times)) {
                    am.cancel(pending(context, sup.id, date, time))
                }
            }
        }
        writeRegistered(context, emptySet())
    }

    /**
     * 取消**登记表里记着**的那些闹钟（A01 的第一段）。
     *
     * 抽成独立函数有两个理由：
     * · detekt `LoopWithTooManyJumpStatements`：原地两个 `continue`（键格式坏了 / 日期解析失败）
     *   会让循环体有两个跳出口，规则要求拆分。拆出来之后「坏键跳过」落在 [registeredKeyOf] 里，
     *   循环只剩一次调用。
     * · 语义上这确实是两件事：**取消登记过的** 与 **取消按当前定义算出来的**。
     *   旧实现只做了后者，所以用户把 08:00 改成 20:00 后，08:00 那个闹钟永远没人取消。
     */
    private fun cancelRegistered(context: Context, am: AlarmManager) {
        for (key in readRegistered(context)) {
            val slot = registeredKeyOf(key) ?: continue
            am.cancel(pending(context, slot.first, slot.second, slot.third))
        }
    }

    /**
     * 解析登记键 `supId|date|time`，任一环节不合法就返回 null。
     *
     * 登记表是 prefs 里的字符串集合，可能被旧版本、手改或写坏——解析失败必须**静默跳过**，
     * 不能让一次脏数据把整轮取消失败（那才是「提醒永远不响」的真凶）。
     */
    private fun registeredKeyOf(key: String): Triple<String, LocalDate, String>? {
        val parts = key.split(KEY_SEP)
        if (parts.size != 3) return null
        val date = runCatching { LocalDate.parse(parts[1]) }.getOrNull() ?: return null
        return Triple(parts[0], date, parts[2])
    }
    /**
     * 接收器侧的第二道校验：`time` 是否仍是该补剂**当天**的合法槽位。
     *
     * 纯函数（不碰 Context / AlarmManager），供 [SupplementReminderReceiver] 与单测共用。
     * 为什么接收器也要查一遍：闹钟取消可能因为进程被杀、`SharedPreferences` 写入失败、
     * 或用户清数据而漏掉；**宁可静默不响，也不要发出「已经不需要」的提醒**。
     *
     * v1.3.1（补剂排程对齐药品）：判据从「`frequency == daily` 且时刻在 `times` 里」
     * 换成 [ScheduleCalc.slotsFor]——与 [slotsFor] 排闹钟时**同一个引擎**。
     *
     * 这条一致性是必须的，不是顺手统一：C5-15 之后 `slotsFor` 会为每周 / 周期补剂排闹钟，
     * 而旧判据只认 `daily`，于是闹钟响了却在接收器被静默撤下——「排了但永远不响」，
     * 而且比改动前更隐蔽（以前压根不排，现在排了再丢）。改由同一引擎判定后，
     * 「排得出来的槽位」与「允许响的槽位」是**同一份定义**，不可能再分叉。
     *
     * [date] 默认取今天（接收器触发的就是当天那个槽位）；显式传入是为了让单测能钉死
     * 「星期几」这类与运行日相关的分支，不去依赖跑测试那天恰好是周几。
     */
    fun isCurrentSlot(sup: Supplement, time: String, date: LocalDate = LocalDate.now()): Boolean {
        if (sup.isArchived) return false
        return ScheduleCalc.slotsFor(sup.toScheduleSpec(), date).any { it.time == time }
    }

    /**
     * 排一个提醒：`canScheduleExactAlarms()` 在 minSdk 31 上恒可用，直接调用。
     */
    private fun schedule(context: Context, am: AlarmManager, slot: Slot) {
        val pi = pending(context, slot.supId, slot.date, slot.time)
        val at = slot.fire.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exact = am.canScheduleExactAlarms()
        // v1.0.73（P0-1）：统一走 AlarmRegister——失败留档 + 计数，绝不静默
        AlarmRegister.set(context, am, at, pi, exact, "supplement")
    }

    private fun pending(
        context: Context,
        supId: String,
        date: LocalDate,
        time: String,
    ): PendingIntent {
        val intent = Intent(context, SupplementReminderReceiver::class.java).apply {
            putExtra(SupplementReminderReceiver.EXTRA_SUP_ID, supId)
            putExtra(SupplementReminderReceiver.EXTRA_DATE, date.toString())
            putExtra(SupplementReminderReceiver.EXTRA_TIME, time)
        }
        return PendingIntent.getBroadcast(
            context, reqCode(supId, date, time), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** 记录键：`supId|date|time`——与 [reqCode] 的槽位身份一一对应。 */
    private fun slotKey(supId: String, date: LocalDate, time: String): String =
        "$supId$KEY_SEP$date$KEY_SEP$time"

    private fun readRegistered(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_REGISTERED, emptySet())
            ?.toSet()
            .orEmpty()

    private fun writeRegistered(context: Context, keys: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_REGISTERED, keys)
            .apply()
    }

    /**
     * 槽位身份。`internal` 而非 private：**两支补剂设成同一个时刻**是常态（早饭后一起吃），
     * 如果身份里漏掉 `supId`，后一次 `setExactAndAllowWhileIdle` 会把前一次的闹钟覆盖掉，
     * 用户只会收到一支的提醒且毫无报错。这条不变量由单测直接钉住。
     */
    internal fun reqCode(supId: String, date: LocalDate, time: String): Int =
        ("sup|$supId|$date|$time").hashCode()
}
