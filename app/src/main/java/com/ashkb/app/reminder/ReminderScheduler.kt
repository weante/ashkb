package com.ashkb.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ashkb.app.data.entity.Medication
import com.ashkb.app.domain.AdherenceCalc
import com.ashkb.app.domain.PlanSlot
import com.ashkb.app.domain.ScheduleCalc
import com.ashkb.app.domain.toScheduleSpec
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 提醒调度：为「今日剩余 + 未来 7 天」的每个计划槽位设置精确闹钟。
 * request code = (medId + date + slotKey) 稳定哈希——重排幂等，覆盖旧闹钟。
 * 精确闹钟不可用时降级 setWindow（15 分钟窗口）。
 */
object ReminderScheduler {
    const val HORIZON_DAYS = 7L

    /** M10 升级链：未确认后最多重查次数（+30 / +60 分钟各一次）。 */
    const val MAX_ESCALATION = 2

    /** 每级升级重查的间隔（分钟）。 */
    const val ESCALATION_STEP_MINUTES = 30L

    /** v1.0.73（P1-2）：「稍后」的 snooze 间隔（分钟）。 */
    const val SNOOZE_MINUTES = 15L

    /**
     * v1.0.73（P1-2）：snooze 用的级数取 1——复用「仍未确认」文案，且 < [MAX_ESCALATION]
     * 故**不会**再弹全屏；「不再继续升级」由 intent 里的 `EXTRA_SNOOZE` 标志控制
     * （接收器只在非 snooze 时才排下一级），不依赖这个数值。
     */
    const val SNOOZE_ESCALATION = 1

    /**
     * v1.3.14（P1-2）：**当天已过点、未结算**槽位的补发宽限窗（小时）。
     *
     * 重排（冷启动 / 解锁回前台 / 每日锚点）时，若一个槽位的整条升级链都已过点
     * （原定 +60 也早于 now），旧实现什么都不排 → 用户当天再也收不到提醒。
     * 在宽限窗内（自槽位原定时刻起 6 小时）立刻补发一次 escalation = 0 的提醒。
     */
    const val CATCHUP_GRACE_HOURS = 6L

    /** v1.3.14（P1-2）：补发去重闸门（同一槽位同一天只补一次，避免每次重排都轰炸）。 */
    private const val CATCHUP_PREF = "reminder_catchup"

    /** v1.3.14（P2-4）：上一轮已排 requestCode 的登记表（见 [rescheduleAll]）。 */
    private const val ROSTER_PREF = "app_prefs"
    private const val ROSTER_KEY = "alarm_roster_med"

    /** 本轮重排里成功/尝试过的 requestCode 收集器（仅 [rescheduleAll] 内非 null）。 */
    private val roundCodes = ThreadLocal<MutableSet<Int>?>()

    /**
     * v1.0.61 B9：末级升级 = **强提醒**（全屏 Intent）。
     *
     * 语义：升级链最后一级（esc == [MAX_ESCALATION]）是「漏服的最后一道防线」——
     * 此时已连续提醒两次仍未确认，改用全屏 Intent 唤醒锁屏并接管界面。
     * 仅用药链启用（BASDAI / 运动为非紧急源，全屏会过度打扰）。
     *
     * 纯函数，供 [NotificationHelper.postMedReminder] 与单测共用。
     */
    fun isStrongEscalation(escalation: Int): Boolean = escalation >= MAX_ESCALATION

    /** 槽位标识（`medId|slotKey`）：用于「今日已打卡槽位」集合，维度与 request code 一致。 */
    fun slotRef(medId: String?, slotKey: String?): String = "$medId|$slotKey"

    /**
     * 重排「今日剩余 + 未来 7 天」的提醒。
     *
     * v1.0.43 修复：本方法先 `cancelAllFuture` 取消全部闹钟（含升级重查），所以必须**同时重建**
     * 今日「已过点但未打卡」槽位尚未到时的升级重查。此前只重建 `escalation = 0` 且跳过已过时刻，
     * 于是每次冷启动 / 打卡 / 改药单都会把当天后续的 +30 / +60 提醒静默清掉（M10 升级链失效）。
     *
     * @param settledSlotRefs 今日**已结算**的槽位（[slotRef] 形态）——这些不再重建升级重查。
     *   **刻意不设默认值**（v1.0.44）：v1.0.43 引入本参数时给了 `emptySet()` 默认值，
     *   结果开机广播那条调用路径漏传，重启后已服药的槽位仍会被排上 +30 / +60 误提醒。
     *   去掉默认值后，任何新增调用点都必须显式想一次「哪些槽位今天已经交代过了」。
     *   v1.2.9（审查答复裁决项 2 = A）：语义与形参名一并从「已打卡（done）」改为「已结算」——
     *   口径取 [AdherenceCalc.SETTLED_STATUSES]（done / partial / skipped），来源是
     *   `MedicationRepository.settledSlotRefs`。此前本参数只装 done，partial / skipped 的槽位
     *   会被重排重建，再叠加 `ReminderReceiver` 同样漏 partial，就成了「用户记了部分完成
     *   仍被全屏锁屏轰炸」。
     * @param now 「现在」。刻意留成可注入参数（默认真实当下）以便**确定性地**回归本方法：
     *   本方法的可观察效果完全由「现在」决定（哪些槽位已过点、哪些升级重查还没到），
     *   而 Robolectric **改不动 `java.time` 的挂钟**（`ShadowSystemClock` 只影响
     *   `SystemClock`，实测 `advanceBy` 后 `LocalDateTime.now()` 不变），
     *   所以只能从调用侧注入，测试才能在任何时刻运行都不漂移、不静默跳过。
     *   这与 `ScheduleCalc.slotsFor(med, date)` 显式传入日期的风格一致。
     */
    fun rescheduleAll(
        context: Context,
        meds: List<Medication>,
        settledSlotRefs: Set<String>,
        now: LocalDateTime = LocalDateTime.now(),
    ): ReminderHealth.RunReport {
        // v1.2.11（缺陷工单 B09）：整轮包进 AlarmRegister.reschedule——失败留档 + 返回本轮报告，
        // 调用方据此把「数据已保存」与「提醒排上了没有」分开报告。行为本身一字未改。
        return AlarmRegister.reschedule(context, "med") {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val today = now.toLocalDate()
            // v1.3.14（P2-4）：不再「先全量取消、再全量重建」——中间那一刻一条提醒都没有。
            // 先按稳定 requestCode + FLAG_UPDATE_CURRENT 全量重设，再按登记表只取消
            // 上一轮有、这一轮没有的「已淘汰槽位」。首次运行（没有登记表）沿用旧的全量清扫。
            val prefs = context.getSharedPreferences(ROSTER_PREF, Context.MODE_PRIVATE)
            val prev = readRoster(prefs)
            if (!prefs.contains(ROSTER_KEY)) cancelAllFuture(context, meds, today)
            val round = mutableSetOf<Int>()
            roundCodes.set(round)
            try {
                scheduleFirstReminders(context, am, meds, today, now)
                rescheduleTodayEscalations(context, am, meds, today, now, settledSlotRefs)
                rescheduleCrossMidnightEscalations(context, am, meds, today, now)
            } finally {
                roundCodes.set(null)
            }
            cancelRetired(context, am, prev - round)
            prefs.edit().putStringSet(ROSTER_KEY, round.map { it.toString() }.toSet()).apply()
        }
    }

    private fun readRoster(prefs: android.content.SharedPreferences): Set<Int> =
        prefs.getStringSet(ROSTER_KEY, null)?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()

    /** 取消「上一轮登记过、这一轮没重设」的槽位（已淘汰的旧槽位）。 */
    private fun cancelRetired(context: Context, am: AlarmManager, retired: Set<Int>) {
        retired.forEach { code ->
            val pi = PendingIntent.getBroadcast(
                context, code,
                Intent(context, ReminderReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            ) ?: return@forEach
            am.cancel(pi)
            pi.cancel()
        }
    }

    /**
     * 第 1 步：未来（含今日未到点）槽位 —— 按 `escalation = 0` 排首次提醒。
     *
     * v1.2.9（裁决项 2）：从 [rescheduleAll] 抽出的纯搬运，行为一字未改。
     * 抽出原因是 `rescheduleAll` 的三段循环 + 多个 `continue` 已达
     * detekt `CyclomaticComplexMethod` 复杂度 24（阈值 15）与 `NestedBlockDepth` 上限——
     * 本批为「已结算」多加一个分支就顶破了。**两处 detekt 规则都禁止进基线**，
     * 只能靠把「一段一个职责」拆开解决。
     */
    private fun scheduleFirstReminders(
        context: Context,
        am: AlarmManager,
        meds: List<Medication>,
        today: LocalDate,
        now: LocalDateTime,
    ) {
        for (dayOffset in 0..HORIZON_DAYS) {
            val date = today.plusDays(dayOffset)
            // 平铺调用（而不是三层 for + continue）：detekt `NestedBlockDepth` 阈值是 3，
            // 三层循环 + 循环体本身就是 4 层。抽成 per-med 的内联 lambda 后每层职责单一。
            meds.forEach { med -> scheduleFirstRemindersFor(context, am, med, date, now) }
        }
    }

    /** [scheduleFirstReminders] 的单个药品部分：槽位循环体一层。 */
    private fun scheduleFirstRemindersFor(
        context: Context,
        am: AlarmManager,
        med: Medication,
        date: LocalDate,
        now: LocalDateTime,
    ) {
        ScheduleCalc.slotsFor(med.toScheduleSpec(), date).forEach { slot ->
            val time = slot.time ?: return@forEach
            val fire = LocalDateTime.of(date, LocalTime.parse(time))
            if (fire.isBefore(now.minusMinutes(1))) return@forEach
            schedule(context, am, med.id, slot.key, time, date, fire, escalation = 0)
        }
    }

    /**
     * 第 2 步：今日已过点但**未结算**的槽位 —— 重建尚未到时的升级重查
     * （幂等：request code 稳定，覆盖旧值）。
     *
     * 「已结算」取 [settledSlotRefs]（done / partial / skipped），见 [rescheduleAll] 的 @param 说明。
     */
    private fun rescheduleTodayEscalations(
        context: Context,
        am: AlarmManager,
        meds: List<Medication>,
        today: LocalDate,
        now: LocalDateTime,
        settledSlotRefs: Set<String>,
    ) {
        meds.forEach { med ->
            ScheduleCalc.slotsFor(med.toScheduleSpec(), today).forEach { slot ->
                scheduleTodayEscalation(context, am, med, slot, today, now, settledSlotRefs)
            }
        }
    }

    /** [rescheduleTodayEscalations] 的单个槽位：判断「已过点且未结算」后重建两条重查。 */
    private fun scheduleTodayEscalation(
        context: Context,
        am: AlarmManager,
        med: Medication,
        slot: PlanSlot,
        today: LocalDate,
        now: LocalDateTime,
        settledSlotRefs: Set<String>,
    ) {
        val time = slot.time ?: return
        val base = LocalDateTime.of(today, LocalTime.parse(time))
        if (base.isAfter(now)) return                        // 未到点：已在第 1 步排好
        if (slotRef(med.id, slot.key) in settledSlotRefs) return // 已结算：无需重查
        for (esc in 1..MAX_ESCALATION) {
            val fire = base.plusMinutes(ESCALATION_STEP_MINUTES * esc)
            // v1.0.73：槽位日期一并传给排程——跨零点的 +30/+60 归**今天**这个槽位，
            // 而不是它触发时所在的明天。
            if (fire.isAfter(now)) schedule(context, am, med.id, slot.key, time, today, fire, esc)
        }
        // v1.3.14（P1-2）：整条升级链都已过点（原定 +60 也早于 now）→ 旧实现什么都不排，
        // 用户今天再也收不到这一剂。宽限窗（原定起 6 小时）内立刻补发一次 escalation = 0；
        // 同一槽位同一天只补一次（prefs 闸门，防每次重排都轰炸）。
        if (base.plusMinutes(ESCALATION_STEP_MINUTES * MAX_ESCALATION).isAfter(now)) return
        if (now.isAfter(base.plusHours(CATCHUP_GRACE_HOURS))) return
        if (!claimCatchUpOnce(context, med.id, slot.key, today)) return
        schedule(context, am, med.id, slot.key, time, today, now, escalation = 0)
    }

    private fun claimCatchUpOnce(context: Context, medId: String, slotKey: String?, date: LocalDate): Boolean {
        val prefs = context.getSharedPreferences(CATCHUP_PREF, Context.MODE_PRIVATE)
        val key = "$date|$medId|$slotKey"
        if (prefs.getBoolean(key, false)) return false
        prefs.edit().putBoolean(key, true).apply()
        return true
    }

    /**
     * 第 3 步：v1.0.73.1（D2 补漏）—— **昨天跨零点过来的、尚未到时的升级重查**必须重建。
     *
     * 为什么非有这一步不可：[cancelAllFuture] 现在会从 `today-1` 起扫（修 D2 的孤儿闹钟），
     * 于是「23:55 那剂药」的 00:25 / 00:55 两个升级闹钟会在**任何一次重排**时被取消——
     * 而第 1、2 步只重建 today 起的槽位，昨天那个槽位不在其中。净效果是：
     * 用户在 00:10 打开一次应用（或打卡任何一剂药、或手机重启），**跨零点的追问链就被清空且不再重建**，
     * 那剂漏服的药再也不会被追问（这比修复前的孤儿闹钟更糟：旧行为至少还能响一次）。
     *
     * 这里刻意**不**传「昨天已结算槽位」：升级重查是否该静默，由接收器在触发时刻按
     * `slotDate`（槽位所属日）查库决定（见 ReminderReceiver 的 settled 判定）。
     * 代价是可能为已结算的槽位多排一个闹钟，触发时静默取消——换来的是调用方（4 处）无需各自
     * 再算一遍「昨天的完成集合」，少一处漏传的机会（v1.0.44 的 N1 教训正是漏传导致的误提醒）。
     */
    private fun rescheduleCrossMidnightEscalations(
        context: Context,
        am: AlarmManager,
        meds: List<Medication>,
        today: LocalDate,
        now: LocalDateTime,
    ) {
        val yesterday = today.minusDays(1)
        meds.forEach { med ->
            ScheduleCalc.slotsFor(med.toScheduleSpec(), yesterday).forEach { slot ->
                scheduleCrossMidnightEscalation(context, am, med, slot, yesterday, now)
            }
        }
    }

    /** [rescheduleCrossMidnightEscalations] 的单个槽位：只重建「还没到点」的两条重查。 */
    private fun scheduleCrossMidnightEscalation(
        context: Context,
        am: AlarmManager,
        med: Medication,
        slot: PlanSlot,
        yesterday: LocalDate,
        now: LocalDateTime,
    ) {
        val time = slot.time ?: return
        val base = LocalDateTime.of(yesterday, LocalTime.parse(time))
        for (esc in 1..MAX_ESCALATION) {
            val fire = base.plusMinutes(ESCALATION_STEP_MINUTES * esc)
            // 只重建「还没到点」的：已过点的早已触发或已无意义
            if (fire.isAfter(now)) schedule(context, am, med.id, slot.key, time, yesterday, fire, esc)
        }
    }

    /**
     * v1.3.3（审查 A2）：升级链的**下一级时刻** = max(原定, now) + 步长。
     *
     * 旧口径是「原定 + 步长」：闹钟迟到 40 分钟触发时，原定 +30 已过去 → 下一级立即触发，
     * 下一级又算出原定 +60 仍过去 → 再立即触发——用户在几秒内被连弹 2–3 次强提醒。
     * 以「原定」与「现在」中较晚者做锚：迟到无论多久，下一级都至少是「现在 + 一个步长」，
     * 同一轮只触发一级。
     */
    internal fun nextEscalationAt(base: LocalDateTime, now: LocalDateTime): LocalDateTime =
        maxOf(base, now).plusMinutes(ESCALATION_STEP_MINUTES)

    /**
     * 升级重查：+30 分钟后未打卡 → 重复提醒（M10 升级链，上限 2 次重查）。
     *
     * v1.0.73：新增 [slotDate]——**槽位所属日期**（不是触发时刻的日期）。跨零点的 +30/+60
     * 属于**前一天**的槽位，身份与判定都必须锚在这个日期上，否则「已服用」校验会查错日子。
     */
    fun scheduleEscalation(
        context: Context, medId: String, slotKey: String?, slotTime: String?,
        slotDate: LocalDate, fireAt: LocalDateTime, escalation: Int,
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        schedule(context, am, medId, slotKey, slotTime, slotDate, fireAt, escalation)
    }

    /**
     * v1.0.73（P1-2）：全屏强提醒页「稍后」真正排一次 snooze。
     *
     * 原实现里「稍后」与「已服用」都只 `finish()`，而末级 esc=2 已是链尾——于是那次剂量
     * **此后再也不会被提醒**（按钮语义与实现不符）。本方法在 [minutes] 分钟后补一次提醒：
     * 走 esc=1 的「仍未确认」文案（不进全屏、不再继续升级），避免 snooze 变成无限循环。
     */
    fun scheduleSnooze(
        context: Context, medId: String, slotKey: String?, slotTime: String?,
        slotDate: LocalDate, minutes: Long = SNOOZE_MINUTES,
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val fireAt = LocalDateTime.now().plusMinutes(minutes)
        val pi = pending(context, medId, slotKey, slotTime, slotDate, fireAt, SNOOZE_ESCALATION, snooze = true)
        val at = fireAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exact = am.canScheduleExactAlarms()
        AlarmRegister.set(context, am, at, pi, exact, "med")
    }

    private fun schedule(
        context: Context, am: AlarmManager,
        medId: String, slotKey: String?, slotTime: String?,
        slotDate: LocalDate, fireAt: LocalDateTime, escalation: Int,
    ) {
        val pi = pending(context, medId, slotKey, slotTime, slotDate, fireAt, escalation)
        val at = fireAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exact = am.canScheduleExactAlarms()
        // v1.0.73（P0-1）：统一走 AlarmRegister——失败留档 + 计数，绝不静默
        AlarmRegister.set(context, am, at, pi, exact, "med")
        // v1.3.14（P2-4）：登记本轮排过的 requestCode（供「只取消已淘汰槽位」用）
        roundCodes.get()?.add(reqCode(medId, slotKey, slotDate, escalation, false))
    }

    fun cancelAllFuture(context: Context, meds: List<Medication>, today: LocalDate = LocalDate.now()) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // v1.0.73（D2）：从**昨天**开始扫。跨零点的 +30/+60 属于前一天的槽位（例如 23:50 的
        // 剂量其 esc1 落在次日 00:20），原来只扫 today..+7，这些闹钟**永远取消不掉**：
        // 成为孤儿，每次冷启动都清不掉，还会对已服的药补发提醒。
        for (dayOffset in -1..HORIZON_DAYS) {
            val date = today.plusDays(dayOffset)
            for (med in meds) {
                for (slot in ScheduleCalc.slotsFor(med.toScheduleSpec(), date)) {
                    val time = slot.time ?: continue
                    for (esc in 0..MAX_ESCALATION) {
                        val fire = LocalDateTime.of(date, LocalTime.parse(time))
                            .plusMinutes(ESCALATION_STEP_MINUTES * esc)
                        am.cancel(pending(context, med.id, slot.key, time, date, fire, esc))
                    }
                    // v1.3.13（P1-5）：**不取消 snooze**。它是用户刚在全屏提醒里点「稍后」排下的一次性
                    // 闹钟（escalation 用哨兵值），此前这里把它连同普通升级一起 cancel 掉、而重排
                    // 只重建 esc=0..MAX 的常规链，于是「稍后」排上的那次提醒会在任何一次重排
                    // （打卡、改药单、冷启动、开机）后静默消失。snooze 自己触发时仍会验真
                    // （已结算 / 已归档 → 静默取消通知），留着它最多是一次空响，不会骚扰。
                }
            }
        }
    }

    private fun pending(
        context: Context, medId: String, slotKey: String?, slotTime: String?,
        slotDate: LocalDate, fireAt: LocalDateTime, escalation: Int, snooze: Boolean = false,
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_MED_ID, medId)
            putExtra(ReminderReceiver.EXTRA_SLOT_KEY, slotKey)
            putExtra(ReminderReceiver.EXTRA_SLOT_TIME, slotTime)
            putExtra(ReminderReceiver.EXTRA_SLOT_DATE, slotDate.toString())
            putExtra(ReminderReceiver.EXTRA_ESCALATION, escalation)
            putExtra(ReminderReceiver.EXTRA_FIRE_ISO, fireAt.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME))
            if (snooze) putExtra(ReminderReceiver.EXTRA_SNOOZE, true)
        }
        return PendingIntent.getBroadcast(
            context, reqCode(medId, slotKey, slotDate, escalation, snooze), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /**
     * v1.0.73（P1-5）：requestCode 由 `String.hashCode()` 改为 **SHA-256 派生**，身份锚定
     * 「槽位（medId + slotKey + **槽位所属日期**）+ 升级级数」。
     *
     * 原实现把 `fireAt.toLocalDate()` 当作身份的一部分，而升级链要跨零点：23:50 的 +30 落在
     * 次日 00:20，其 requestCode 的日期也随之变成次日——于是「按槽位日期枚举」的取消路径
     * （[cancelAllFuture]）永远算不出同一个码。锚到槽位日期后，取消与判定落在同一维度上。
     * 同时改用 SHA-256 取前 32 位：分布均匀，避免相似字符串在 `hashCode` 下的系统性聚集。
     */
    private fun reqCode(medId: String, slotKey: String?, slotDate: LocalDate, escalation: Int, snooze: Boolean): Int {
        val identity = "$medId|$slotKey|$slotDate|$escalation${if (snooze) "|snooze" else ""}"
        val d = java.security.MessageDigest.getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8))
        return ((d[0].toInt() and 0xFF) shl 24) or ((d[1].toInt() and 0xFF) shl 16) or
            ((d[2].toInt() and 0xFF) shl 8) or (d[3].toInt() and 0xFF)
    }

    /**
     * v1.3.3（审查 B6）：打卡成功后取消该槽位**后续**的升级重查闹钟与 snooze。
     *
     * 此前通知栏「已服用」只取消通知，已预排的 +30 / +60 闹钟仍在——虽然 [ReminderReceiver]
     * 触发时会查库跳过已结算槽位，但闹钟仍会被唤醒一次；判定与唤醒之间的竞态（例如在
     * 触发瞬间打卡）也可能补发提醒。调度身份与 [cancelAllFuture] 同源（reqCode 不含 fireAt），
     * 所以 fireAt 只是载体上的展示信息，不影响取消匹配。
     */
    fun cancelSlotFuture(
        context: Context, medId: String, slotKey: String?, slotTime: String?,
        slotDate: LocalDate,
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val base = slotTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        fun fireAt(offsetMinutes: Long): LocalDateTime =
            LocalDateTime.of(slotDate, base ?: LocalTime.MIDNIGHT).plusMinutes(offsetMinutes)
        for (esc in 1..MAX_ESCALATION) {
            am.cancel(pending(context, medId, slotKey, slotTime, slotDate,
                fireAt(ESCALATION_STEP_MINUTES * esc), esc))
        }
        am.cancel(pending(context, medId, slotKey, slotTime, slotDate,
            fireAt(SNOOZE_MINUTES), SNOOZE_ESCALATION, snooze = true))
    }
}
