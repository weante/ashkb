package com.ashkb.app.domain

import com.ashkb.app.data.entity.MedFrequency
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import org.json.JSONArray

/** 槽位键：口服 = "HH:mm"；注射日 = "inj"；PRN 无 */
data class PlanSlot(val key: String, val time: String?, val label: String)

object ScheduleCalc {

    /**
     * 周期天数（`inj_cycle_days`）的合法下界：**至少 1 天**。
     *
     * v1.2.10（审查 M1）：此前写入侧不设下界（表单照收 `0`、导入侧照存 JSON 里的任意整数），
     * 而读取侧 [isInjectionDay] 遇到 `cycle <= 0` 直接 `return false` —— 于是这支药在
     * 计划槽位、今日卡、提醒重排里**全部消失**（用户以为药没了），但药单列表、锁屏急救卡
     * （[EmergencyMeds]）、PDF 里还看得见，且周期段会印成「每 0 天」。
     *
     * 上界取 3 位数字（表单本来就 `take(3)`）：3650 天 ≈ 十年，够任何临床周期，同时挡住
     * 「把 999 敲成 9999999」这类输入。
     */
    const val MIN_CYCLE_DAYS = 1
    const val MAX_CYCLE_DAYS = 999

    /**
     * 把任意来源的周期天数钳到合法区间。
     *
     * **唯一钳制点**：表单写入（`MedEditScreen.buildMed`）与备份导入（`BackupRepository`）都走它。
     * 读侧刻意**不**再兜一次底——若哪天历史库里已经躺着 0，钳制的正确位置是让它显示出来
     * （急救卡与 PDF 印「每 0 天」比静默消失更容易被用户发现），而不是在读的时候假装它是 1。
     */
    fun clampCycleDays(raw: Int?): Int? = raw?.coerceIn(MIN_CYCLE_DAYS, MAX_CYCLE_DAYS)

    /**
     * `take_times` / `times` 的**唯一解析口径**：JSON 数组字符串 → `List<"HH:mm">`。
     *
     * v1.2.10（审查 CRITICAL-1）：本函数是从 [takeTimesOf] 里抽出来的。此前写入侧一律
     * `JSONArray(list).toString()`，而**读取侧有三处各写一遍**、其中两处按 CSV（`split(',')`）
     * 解析 —— 于是「矿物类补剂与螯合类药物同服」的提示在生产中**从未触发过**（有 16 条绿色测试
     * 钉着一个不存在的格式）。抽成一处后，任何新的读取方都只能走这里。
     *
     * 脏数据（`not-json`、`25:99`、非字符串元素）一律丢弃而不是抛异常：`times` 会走备份恢复路径，
     * 历史脏值完全可能进来，崩在 `LocalTime.parse` 上比少一条提示严重得多。
     */
    fun parseTimes(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        // 逐元素取值：数组本身是合法 JSON 时，某个元素不是字符串（数字 / 布尔 / 对象 / null）
        // 只丢那一个元素。原先 `arr.getString(it)` 抛出的 JSONException 被外层 runCatching
        // 吞掉，整组时刻一起退化成空——与本函数「脏数据一律丢弃而不是抛异常」的 KDoc 相反，
        // 而且会让同一天里其余合法时刻的提醒一并消失。
        return (0 until arr.length())
            .mapNotNull { (arr.opt(it) as? String)?.takeIf(TIME_PATTERN::matches) }
    }

    /** 解析 take_times JSON → List<"HH:mm">，空安全；过滤非法时刻（如 25:99——防 LocalTime.parse 崩溃） */
    fun takeTimesOf(spec: ScheduleSpec): List<String> = parseTimes(spec.takeTimesRaw)

    /** 合法时刻：00:00–23:59（P5 修订：原 \d{2}:\d{2} 会放行 25:99 → 提醒重排崩溃） */
    val TIME_PATTERN = Regex("([01]\\d|2[0-3]):[0-5]\\d")

    /**
     * 未设置计划时刻时的兜底时刻。
     *
     * **唯一来源**：`slotsFor` 的注射分支与「添加/编辑药品」表单的初始值都取它——
     * 此前表单默认写 08:00、而 `slotsFor` 兜底 09:00，两者不一致，
     * 编辑一支没有存过时刻的老药时，表单显示的并不是它实际生效的时刻。
     */
    const val DEFAULT_PLAN_TIME = "09:00"

    /**
     * "HH:mm" → (时, 分)，供时间选择器的初始值使用。
     *
     * 必须**容得下任何历史值**（如 07:30、或脏数据 25:99）：解析不了或越界就回退
     * [DEFAULT_PLAN_TIME]。编辑页要能如实显示用户当初设过的时刻，
     * 而不是因为「不在常用候选里」就显示不出来。
     */
    fun timeParts(hhmm: String?): Pair<Int, Int> {
        val parts = hhmm?.split(":")
        val h = parts?.getOrNull(0)?.toIntOrNull()
        val m = parts?.getOrNull(1)?.toIntOrNull()
        if (h == null || m == null || h !in 0..23 || m !in 0..59) {
            val d = DEFAULT_PLAN_TIME.split(":")
            return d[0].toInt() to d[1].toInt()
        }
        return h to m
    }

    /**
     * 判定药品在某日是否有注射任务：
     * 锚点 = start_date；周期 = inj_cycle_days（q2w=14）。
     * 当日与锚点差值 mod 周期 == 0 → 注射日。锚点当日也算。
     */
    fun isInjectionDay(spec: ScheduleSpec, date: LocalDate): Boolean {
        val cycle = spec.cycleDays ?: return false
        if (cycle <= 0) return false
        val anchor = runCatching { LocalDate.parse(spec.startDate) }.getOrNull() ?: return false
        val days = java.time.temporal.ChronoUnit.DAYS.between(anchor, date)
        return days >= 0 && days % cycle == 0L
    }

    /**
     * 「今天是不是周期日」——周期类频次（每两周 / 自定义周期 / 每月一次）共用的判定。
     *
     * v1.2.4：原先只有 [isInjectionDay]（按天数取模），而「每月一次」是**日历**概念，
     * 用 30 天取模会逐月漂移（1 月 31 日 → 3 月 2 日 …），所以按月另立一条：
     * 与锚点同「日」即到日子；锚点是 29/30/31 时，短月取该月最后一天（2 月不会跳过）。
     */
    fun isCycleDay(spec: ScheduleSpec, date: LocalDate, freq: MedFrequency): Boolean =
        if (freq == MedFrequency.MONTHLY) isMonthlyDay(spec, date) else isInjectionDay(spec, date)

    private fun isMonthlyDay(spec: ScheduleSpec, date: LocalDate): Boolean {
        val anchor = runCatching { LocalDate.parse(spec.startDate) }.getOrNull() ?: return false
        if (date.isBefore(anchor)) return false
        return date.dayOfMonth == anchor.dayOfMonth.coerceAtMost(date.lengthOfMonth())
    }

    /**
     * 某药品某日的计划槽位列表（PRN 返回空——使用记录不受计划约束）。
     *
     * **`label` 一律是计划时刻**（口服与注射都一样）：今日卡的 chip 直接显示它，
     * 用户才能看到「计划用药时间」。注射曾把 label 写死为「注射」，
     * 于是计划时刻在全应用无处可见（`key="inj"` 已经表达了「这是注射槽位」，
     * 「注射」二字由卡片上的给药途径 chip 承担，不必重复）。
     */
    fun slotsFor(spec: ScheduleSpec, date: LocalDate): List<PlanSlot> {
        val freq = MedFrequency.fromKey(spec.frequency)
        if (freq == MedFrequency.PRN) return emptyList()

        // 固定星期给药（WEEKLY 一天 / BIW 两天）：口服按时刻出多槽；注射按默认/首选时刻出一针
        if (freq == MedFrequency.WEEKLY || freq == MedFrequency.BIW) return weekdaySlots(spec, date, freq)

        // 周期类频次先过「今天到日子了吗」这一关。
        //
        // v1.2.4：这道关原先写在下面的注射分支里，**口服根本走不到**——于是「口服 + 自定义周期」
        // 会天天出卡（维护者报「自定义周期没法自定义日期」）。判定提到路由分支之前，
        // 口服与注射走同一套周期口径。
        // 每两周（Q2W）保持旧口径：只有注射按周期出卡，口服 Q2W 仍按每日。
        val route = if (spec.isInjectable) "injection" else "oral"
        val cycleGated = isCycleGatedBy(freq, route)
        if (cycleGated && !isCycleDay(spec, date, freq)) return emptyList()

        // 注射只对周期类频次出卡（每日/每日两次等在注射下不出卡，沿用旧口径）
        if (spec.isInjectable) return if (cycleGated) listOf(injectionSlot(spec)) else emptyList()

        return takeTimesOf(spec).map { PlanSlot(it, it, it) }
    }

    /**
     * v1.3.1（P1 修复）：一次打卡该结算**哪个**槽位——离 [now] 最近的那个。
     *
     * 为什么需要它：补剂打卡过去一律写 `slotKey = null`（一天一条），调度侧于是只能做
     * 「整支补剂」级的撤防——早上 07:30 打了 08:00 那一剂，晚上 20:00 的提醒就被一起撤掉
     * （「提前打卡吞掉后续槽位提醒」）。把打卡落到具体槽位之后，撤防才能按槽位算：
     * 结算哪一剂，就只撤哪一剂。
     *
     * 为什么取「最近」而不是「下一个」：补剂没有药品那种「漏服」概念，用户在 07:30 提前吃、
     * 或在 08:10 补吃，语义都是「我刚吃的是离现在最近的那剂」；取「下一个」会让 07:30 的打卡
     * 去结算 20:00，等于又回到吞掉整天。
     *
     * **刻意不跳过已结算的槽位**：卡片上三种状态（已服 / 部分 / 跳过）都走同一条写入路径，
     * 第二次点按通常是「改状态」而不是「又吃了一剂」。若跳过已结算的槽位，08:05 把「已服」
     * 改成「跳过」就会凭空在 20:00 多写一条记录，两剂状态各自为政。所以判据只认「离此刻最近」，
     * 落库由 `HealthRepository.checkInSupplement` 按 (date, supId, slotKey) 覆盖同一行。
     *
     * 距离相同时取靠前的（[slotsFor] 已按 `times` 顺序输出）；没有槽位的频次（按需）返回 null，
     * 调用方据此保持 `slotKey = null` 的整日口径。
     */
    fun nearestSlot(spec: ScheduleSpec, date: LocalDate, now: LocalTime): PlanSlot? {
        val slots = slotsFor(spec, date)
        if (slots.isEmpty()) return null
        val nowSecond = now.toSecondOfDay()
        return slots.minByOrNull { slot ->
            val time = runCatching { LocalTime.parse(slot.time.orEmpty()) }.getOrNull()
            if (time == null) Int.MAX_VALUE else abs(time.toSecondOfDay() - nowSecond)
        }
    }

    /**
     * 该频次 + 该给药途径是否按「周期日」出卡（见 [isCycleDay]）。
     *
     * **v1.2.10（审查裁决项 3）：本判定刻意不动**，口服 Q2W 仍按每日。
     * 与之配套的处置在 UI 层：`ui/me/MedEditSections.kt` 的 `routeVisible` 让「每两周」
     * 只在注射下可选，`MedEditScreen.onPrimary()` 再拦一次提交。理由见 `routeVisible` 的 KDoc。
     * 存量数据（旧版本允许选出的「口服 + Q2W」）仍按本行口径正常排程，不会被改写。
     */
    private fun isCycleGatedBy(freq: MedFrequency, route: String): Boolean =
        freq == MedFrequency.CUSTOM || freq == MedFrequency.MONTHLY ||
            (freq == MedFrequency.Q2W && route == "injection")

    /** 固定星期给药（WEEKLY 一天 / BIW 两天）：口服按时刻出多槽；注射按默认/首选时刻出一针。 */
    private fun weekdaySlots(spec: ScheduleSpec, date: LocalDate, freq: MedFrequency): List<PlanSlot> {
        val wds = if (freq == MedFrequency.BIW) listOfNotNull(spec.weeklyWeekday, spec.weeklyWeekday2)
        else listOfNotNull(spec.weeklyWeekday)
        if (wds.isEmpty() || date.dayOfWeek.value !in wds) return emptyList()
        if (spec.isInjectable) return listOf(injectionSlot(spec))
        return takeTimesOf(spec).map { PlanSlot(it, it, it) }
    }

    /** 注射槽位：key 固定 "inj"，时刻取首选计划时刻（缺省 [DEFAULT_PLAN_TIME]）。 */
    private fun injectionSlot(spec: ScheduleSpec): PlanSlot {
        val t = takeTimesOf(spec).firstOrNull() ?: DEFAULT_PLAN_TIME
        return PlanSlot("inj", t, t)
    }

    // v1.2.6（i18n）：槽位 label 一律是计划时刻（见 [slotsFor] 的 KDoc）；
    // 「晨起空腹」提示改由 UI 层按当前语言拼接（`MedicationRepository.buildTodayItems`
    // 取 `ui_schedule_empty_stomach`），domain 层不再硬编码中文。

    /** late 判定：实际执行晚于计划时刻 + 容差（分钟） */
    const val LATE_TOLERANCE_MIN = 30L

    private val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * ISO 时刻串 → "HH:mm"（展示用）；解析不了返回 null。
     *
     * **不要用 `takeLast(5)` 从串尾截取**：写入侧 `nowIso()` 用的是
     * `DateTimeFormatter.ISO_LOCAL_DATE_TIME`，它在**纳秒非零时会追加小数秒**，
     * 于是串长在 19 / 23 / 26 之间浮动（如 `2026-09-23T22:31:15.019981`），
     * 从尾部截 5 个字符截到的是小数秒的数字——今日页曾因此把「已服 22:31」
     * 显示成「已服 19981」。
     *
     * 凡是要从 ISO 时刻里取「时刻」，都必须**解析**（本方法）或**从头截**
     * （`take(16)` 取到分钟），不能从尾截。
     */
    fun hhmm(iso: String?): String? = iso?.let {
        runCatching { LocalDateTime.parse(it).format(HHMM) }.getOrNull()
    }

    fun isLate(scheduledTime: String?, takenAtIso: String?, date: LocalDate): Boolean {
        if (scheduledTime == null || takenAtIso == null) return false
        val taken = runCatching { LocalDateTime.parse(takenAtIso) }.getOrNull() ?: return false
        // P5 修订：计划时刻必须锚定在归属日 date 上（原实现用打卡日重建，
        // 次日补打卡差值恒为 0，late 判定失效污染依从统计）
        val scheduled = runCatching {
            date.atTime(scheduledTime.split(":")[0].toInt(), scheduledTime.split(":")[1].toInt())
        }.getOrNull() ?: return false
        return java.time.Duration.between(scheduled, taken).toMinutes() > LATE_TOLERANCE_MIN
    }
}
