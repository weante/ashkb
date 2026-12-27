package com.ashkb.app.domain

import com.ashkb.app.R
import com.ashkb.app.data.entity.SupplementLog
import com.ashkb.app.ui.theme.StatusTone

/**
 * v1.0.87（批次 12）：补剂卡片的**今日打卡态**判据与状态文案映射——唯一实现。
 *
 * ### 为什么这也要有一个「唯一实现」
 * 补剂卡片（`ui/wellness` 的档案列表行）与补剂详情弹层的历史列表都要显示同一个词
 * （「已服」/「跳过」）。若各写一处 `if (status == done) … else …`，两处迟早对不上：
 * 用户刚在卡片上看到「跳过」，翻历史却是「已服」——这正是「同一指标写在多处必然漂移」
 * 的老问题（参见 [AdherenceCalc] 顶部注释里费率被内联 4 遍的教训）。
 *
 * ### 为什么状态判据认 [AdherenceCalc.SETTLED_STATUSES]
 * 依从率（`ReportRepository`）与历史流（`SupplementLogDao.observeHistoryFor`）都以这一份定义为准：
 * done / partial / skipped 都算「已经有了交代」。本判据跟着它走，于是「卡片上有胶囊」
 * 「历史里有这行」「依从率把它算进分母」三者永远同时成立——三处任何一处单独改口径，
 * 用户数出来的条数就会对不上。
 *
 * 纯 Kotlin（无 Compose 运行时依赖，只引用资源 id），可直接单测。
 */
internal object SupplementLogStatus {

    /**
     * 今天这条补剂的状态；`null` = 今天还没记录（卡片上给「打卡 / 跳过」两个入口）。
     *
     * 同一天可能出现多行（补剂打卡的 `slot_key` 恒为 NULL，SQLite 里 NULL 互不相等；
     * 先跳过、后补记已服就会留下两行）。此时取 `recordedAt` 最大的那一条：**用户最后一次
     * 表态才算数**。撤销入口会清掉当天的全部行，不存在删不干净的残留。
     */
    fun loggedToday(logs: List<SupplementLog>, supId: String?): String? {
        if (supId == null) return null
        return logs.asSequence()
            .filter { it.supId == supId && it.status in AdherenceCalc.SETTLED_STATUSES }
            .maxByOrNull { it.recordedAt }
            ?.status
    }

    /**
     * v1.3.6：**按槽位**判定这一格的今日状态（首页补剂卡与营养页档案行共用，见 [SupplementTodayPlan]）。
     *
     * 判据顺序：
     *  1. 该槽位自己名下的记录（`slotKey == 该槽位`）→ 取 `recordedAt` 最大者，与 [loggedToday] 同口径；
     *  2. 该槽位没有自己的记录时回退到「整日」记录（`slotKey == null`）——v1.3.1 之前写下的打卡与
     *     没有排期时刻的补剂都落在整日口径上，`SupplementReminderScheduler.settledOf` 也把整日记录
     *     当作整支补剂已结算。**显示必须与提醒撤防同口径**，否则会出现「卡片上还亮着打卡按钮、
     *     提醒却已经撤掉」的矛盾；
     *  3. 两者都没有 → `null`（这一格今天还没记录）。
     *
     * [slotKey] 为 `null` 时只认整日记录（没有排期时刻、按需服用的补剂走这条，与旧行为一致）。
     */
    fun loggedForSlot(logs: List<SupplementLog>, supId: String?, slotKey: String?): String? {
        if (supId == null) return null
        val mine = logs.asSequence()
            .filter { it.supId == supId && it.status in AdherenceCalc.SETTLED_STATUSES }
        mine.filter { it.slotKey == slotKey }.maxByOrNull { it.recordedAt }?.let { return it.status }
        if (slotKey == null) return null
        return mine.filter { it.slotKey == null }.maxByOrNull { it.recordedAt }?.status
    }

    /**
     * v1.3.6：撤销某一格时，这一行记录要不要删。
     *
     *  · 槽位格（`slotKey != null`）：删该槽位自己的行，**也删整日行**——整日行按 [loggedForSlot]
     *    是所有槽位的兜底记录，不删它的话这一格撤销后仍显示已结算；
     *  · 整日格（`slotKey == null`）：只删整日行，别把其它槽位已记下的打卡一并抹掉。
     */
    fun undoCoversSlot(logSlotKey: String?, slotKey: String?): Boolean =
        if (slotKey == null) logSlotKey == null else logSlotKey == null || logSlotKey == slotKey

    /**
     * v1.1.1：**按「天 × 补剂」去重**——同一天同一补剂只保留 `recordedAt` 最大的那一行。
     *
     * 为什么报表侧需要它（HIGH-1 的后半段）：
     *  · 旧版本的补剂打卡不带 `slot_key`，而 `SupplementLogDao.find` 当时用 `slot_key = :slotKey`
     *    比较（`NULL = NULL` 不为真）→ 幂等守卫恒失效，**连点几次就留下几行**。写侧已在本批次
     *    改成 `IS`（不再新增重复行），但**用户库里已经写进去的重复行不会自己消失**；
     *  · 同一天"先跳过、后补记已服"（或反过来）本来就会留下两行，而卡片只显示最后一条。
     * 依从率若继续按行计数，同一天会被算两次（一行 done + 一行 skipped → 报表显示约 50%），
     * 与卡片上那一个胶囊互相矛盾——同一个指标两处口径，必然漂移。
     *
     * 去重规则与 [loggedToday] **逐字一致**（`recordedAt` 最大者胜；`recordedAt` 相同则取先遇到的，
     * 此时两行本就是同一秒内的重复点击）。身份键用 `supId`，为空（手工导入的快照行）时退回
     * `supName`——快照行没有 sup_id，不退回会把同一天不同补剂的快照行错误合并成一条。
     *
     * 返回顺序未定义（只用于计数），调用方不要依赖它。
     */
    /**
     * v1.3.10（审查 B20）：去重键补上第三段 `slotKey`。
     *
     * v1.3.6 起同一支补剂一天可以按时刻打多次卡（08:00 / 20:00 各一行，`slotKey` 不同），
     * 旧键「天 × 补剂」会把同一天后面的几格当成重复行丢掉——记录口径的分母于是只算一剂，
     * 与今日卡片上逐格显示的状态互相矛盾。计划口径补上之后，记录口径也不能再少算。
     * `slotKey == null`（整日格 / 旧版本记录）仍是「天 × 补剂」一组，行为与旧实现一致。
     */
    fun latestPerDay(logs: List<SupplementLog>): List<SupplementLog> =
        logs.groupBy { Triple(it.date, it.supId ?: it.supName, it.slotKey) }
            .values
            .mapNotNull { rows -> rows.maxByOrNull { it.recordedAt } }

    /**
     * 状态 → 文案资源。未知状态按「已服」兜底，与药品历史（`MedsScreen.statusLabel`）**逐字一致**：
     * 存库值只产生三态，未知值只可能来自手工导入的老数据，把它显示成空白或「未知」对用户毫无帮助。
     */
    fun labelRes(status: String): Int = when (status) {
        AdherenceCalc.SKIPPED -> R.string.med_history_status_skipped
        AdherenceCalc.PARTIAL -> R.string.med_history_status_partial
        else -> R.string.med_history_status_done
    }

    /**
     * 状态 → 胶囊色调。与药品侧同一套约定：
     *  · 已服 = Success（做成了的事）；
     *  · 部分 = Warning（没做全，值得看一眼）；
     *  · 跳过 = **Neutral 而不是 Danger**——用户明确决定不吃，不是错误，不该报警。
     */
    fun tone(status: String): StatusTone = when (status) {
        AdherenceCalc.SKIPPED -> StatusTone.Neutral
        AdherenceCalc.PARTIAL -> StatusTone.Warning
        else -> StatusTone.Success
    }
}
