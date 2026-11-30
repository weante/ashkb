package com.ashkb.app.domain

import com.ashkb.app.data.entity.Medication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * P5 用药计划槽位单测：注射周期锚点、口服时刻解析、WEEKLY 星期匹配、PRN 豁免、late 容差。
 * 这些直接决定提醒闹钟是否在对的时刻响起（M10 可靠性专项的代码层前置验证）。
 */
class ScheduleCalcTest {

    private val created = "2026-01-01T00:00:00"

    private fun med(
        route: String = "oral",
        frequency: String = "DAILY",
        takeTimes: String? = """["08:00","20:00"]""",
        startDate: String = "2026-08-03",
        injCycleDays: Int? = null,
        weeklyWeekday: Int? = null,
        weeklyWeekday2: Int? = null,
        takeWithFood: String? = null,
    ) = Medication(
        id = "med-test", name = "测试药", nameKey = "test",
        medClass = "OTHER", route = route, dose = "1 片", frequency = frequency,
        takeTimes = takeTimes, weeklyWeekday = weeklyWeekday, weeklyWeekday2 = weeklyWeekday2,
        startDate = startDate, injCycleDays = injCycleDays,
        takeWithFood = takeWithFood, createdAt = created, updatedAt = created,
    )

    // ======================= 注射周期 =======================

    @Test
    fun `注射日 锚点当日即注射日`() {
        val m = med(route = "injection", frequency = "Q2W", injCycleDays = 14)
        assertTrue(ScheduleCalc.isInjectionDay(m.toScheduleSpec(), LocalDate.parse("2026-08-03")))
    }

    @Test
    fun `注射日 锚点加整周期为注射日`() {
        val m = med(route = "injection", frequency = "Q2W", injCycleDays = 14)
        assertTrue(ScheduleCalc.isInjectionDay(m.toScheduleSpec(), LocalDate.parse("2026-08-17")))
        assertTrue(ScheduleCalc.isInjectionDay(m.toScheduleSpec(), LocalDate.parse("2026-08-31")))
    }

    @Test
    fun `非注射日 锚点加非整周期`() {
        val m = med(route = "injection", frequency = "Q2W", injCycleDays = 14)
        assertFalse(ScheduleCalc.isInjectionDay(m.toScheduleSpec(), LocalDate.parse("2026-08-04")))
        assertFalse(ScheduleCalc.isInjectionDay(m.toScheduleSpec(), LocalDate.parse("2026-08-16")))
    }

    @Test
    fun `锚点之前不算注射日（负差值保护）`() {
        val m = med(route = "injection", frequency = "Q2W", injCycleDays = 14)
        assertFalse(ScheduleCalc.isInjectionDay(m.toScheduleSpec(), LocalDate.parse("2026-08-02")))
        assertFalse(ScheduleCalc.isInjectionDay(m.toScheduleSpec(), LocalDate.parse("2025-08-03")))
    }

    @Test
    fun `无周期或周期非法 不算注射日`() {
        assertFalse(ScheduleCalc.isInjectionDay(med().toScheduleSpec(), LocalDate.parse("2026-08-03")))
        assertFalse(ScheduleCalc.isInjectionDay(
            med(route = "injection", frequency = "Q2W", injCycleDays = 0).toScheduleSpec(),
            LocalDate.parse("2026-08-03")))
    }

    // ======================= 槽位 =======================

    @Test
    fun `口服每日两次生成两槽位`() {
        val slots = ScheduleCalc.slotsFor(med().toScheduleSpec(), LocalDate.parse("2026-08-30"))
        assertEquals(2, slots.size)
        assertEquals("08:00", slots[0].key)
        assertEquals("20:00", slots[1].key)
    }

    @Test
    fun `PRN 无计划槽位（使用不受计划约束）`() {
        val slots = ScheduleCalc.slotsFor(med(frequency = "PRN", takeTimes = null).toScheduleSpec(), LocalDate.parse("2026-08-30"))
        assertTrue(slots.isEmpty())
    }

    @Test
    fun `WEEKLY 仅指定星期出槽位`() {
        val m = med(frequency = "WEEKLY", weeklyWeekday = 1) // 周一
        // 2026-08-31 是周一，2026-08-30 是周日
        assertEquals(2, ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-31")).size)
        assertTrue(ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-30")).isEmpty())
    }

    @Test
    fun `WEEKLY 无星期配置不出槽位（防呆）`() {
        val m = med(frequency = "WEEKLY", weeklyWeekday = null)
        assertTrue(ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-31")).isEmpty())
    }

    // ======================= BIW 每周两针（P5 R7） =======================

    @Test
    fun `BIW 注射 两个固定星期各出一针`() {
        val m = med(route = "injection", frequency = "BIW", weeklyWeekday = 1, weeklyWeekday2 = 4,
            takeTimes = null, injCycleDays = null)
        // 2026-08-31 周一、2026-09-03 周四
        assertEquals(1, ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-31")).size)
        assertEquals("inj", ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-31"))[0].key)
        assertEquals("09:00", ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-31"))[0].time)
        assertEquals(1, ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-09-03")).size)
        // 其他日无槽位
        assertTrue(ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-30")).isEmpty())
        assertTrue(ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-09-01")).isEmpty())
    }

    @Test
    fun `BIW 注射 自定义时刻优先生效`() {
        val m = med(route = "injection", frequency = "BIW", weeklyWeekday = 2, weeklyWeekday2 = 5,
            takeTimes = """["20:00"]""")
        val slots = ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-09-01")) // 周二
        assertEquals("20:00", slots[0].time)
    }

    @Test
    fun `BIW 口服 命中星期按时刻出槽`() {
        val m = med(frequency = "BIW", weeklyWeekday = 1, weeklyWeekday2 = 4)
        val mon = ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-31"))
        assertEquals(2, mon.size)
        assertEquals(listOf("08:00", "20:00"), mon.map { it.key })
        assertTrue(ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-09-01")).isEmpty())
    }

    @Test
    fun `BIW 缺第二星期时仅按第一星期出槽（降级不静默失效）`() {
        val m = med(frequency = "BIW", weeklyWeekday = 1, weeklyWeekday2 = null)
        assertEquals(2, ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-31")).size)
        assertTrue(ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-09-02")).isEmpty())
    }

    @Test
    fun `BIW 无任何星期配置不出槽位（防呆）`() {
        val m = med(frequency = "BIW", weeklyWeekday = null, weeklyWeekday2 = null)
        assertTrue(ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-31")).isEmpty())
    }

    @Test
    fun `WEEKLY 注射 现按固定星期出针（原为静默无卡）`() {
        val m = med(route = "injection", frequency = "WEEKLY", weeklyWeekday = 1, takeTimes = null)
        assertEquals(1, ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-31")).size)
    }

    @Test
    fun `BIW 忽略残留周期字段（周期字段不干扰星期判定）`() {
        val m = med(route = "injection", frequency = "BIW", weeklyWeekday = 1, weeklyWeekday2 = 4,
            injCycleDays = 14, startDate = "2026-08-03")
        assertEquals(1, ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-31")).size)
    }

    @Test
    fun `注射日无时刻配置时默认 0900`() {
        val m = med(route = "injection", frequency = "Q2W", injCycleDays = 14, takeTimes = null)
        val slots = ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-03"))
        assertEquals(1, slots.size)
        assertEquals("inj", slots[0].key)
        assertEquals("09:00", slots[0].time)
    }

    @Test
    fun `非注射日注射药无槽位`() {
        val m = med(route = "injection", frequency = "Q2W", injCycleDays = 14)
        assertTrue(ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-04")).isEmpty())
    }

    // ======================= 槽位标签 = 计划时刻（v1.0.51） =======================

    /**
     * 回归锁：今日卡的 chip 显示的是 `PlanSlot.label`。注射曾把 label 写死成「注射」，
     * 于是「计划用药时间」在全应用都看不到（药单不显示、卡片也不显示），
     * 用户只能看到一个「注射」标签，无从得知计划时刻。label 必须等于计划时刻。
     */
    @Test
    fun `注射槽位标签即计划时刻（今日卡要能看见时刻）`() {
        val m = med(route = "injection", frequency = "Q2W", injCycleDays = 14, takeTimes = """["20:00"]""")
        val slots = ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-03"))
        assertEquals("20:00", slots[0].time)
        assertEquals("20:00", slots[0].label)
    }

    @Test
    fun `注射无时刻配置时标签与回退时刻一致`() {
        val m = med(route = "injection", frequency = "Q2W", injCycleDays = 14, takeTimes = null)
        val slots = ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-03"))
        assertEquals(ScheduleCalc.DEFAULT_PLAN_TIME, slots[0].time)
        assertEquals(ScheduleCalc.DEFAULT_PLAN_TIME, slots[0].label)
    }

    // ======================= 时间选择器初始值（v1.0.52） =======================

    /**
     * 回归锁：编辑已有药品时，选择器必须显示**用户当初设过的时刻**。
     * 旧实现用固定候选 chip 的「选中态」表达当前值，存的时刻只要不在那 5 个候选里
     * （如 07:30），编辑页上没有任何 chip 被选中 → 用户看不到自己设过什么。
     */
    @Test
    fun `timeParts 如实解析任意已设时刻（含不在常用候选内的值）`() {
        assertEquals(7 to 30, ScheduleCalc.timeParts("07:30"))
        assertEquals(8 to 0, ScheduleCalc.timeParts("08:00"))
        assertEquals(0 to 0, ScheduleCalc.timeParts("00:00"))
        assertEquals(23 to 59, ScheduleCalc.timeParts("23:59"))
        assertEquals(22 to 31, ScheduleCalc.timeParts("22:31"))
    }

    @Test
    fun `timeParts 解析不了或越界时回退默认值`() {
        val d = ScheduleCalc.timeParts(ScheduleCalc.DEFAULT_PLAN_TIME)
        assertFallsBackTo(ScheduleCalc.timeParts(null), d)
        assertFallsBackTo(ScheduleCalc.timeParts(""), d)
        assertFallsBackTo(ScheduleCalc.timeParts("garbage"), d)
        // 纯日期不是时刻（split(":") 只有一个元素）
        assertFallsBackTo(ScheduleCalc.timeParts("2026-09-23"), d)
        // 越界值必须夹回默认，不能让 TimePicker 收到 25 点 / 99 分
        assertFallsBackTo(ScheduleCalc.timeParts("25:99"), d)
        assertFallsBackTo(ScheduleCalc.timeParts("24:00"), d)
        assertFallsBackTo(ScheduleCalc.timeParts("08:60"), d)
    }

    @Test
    fun `默认时刻本身合法`() {
        assertTrue(ScheduleCalc.TIME_PATTERN.matches(ScheduleCalc.DEFAULT_PLAN_TIME))
    }

    /** 断言 [actual] 已回退到 [expected]（避免每条重复三行断言） */
    private fun assertFallsBackTo(actual: Pair<Int, Int>, expected: Pair<Int, Int>) {
        assertEquals(expected, actual)
    }

    @Test
    fun `BIW 注射槽位标签即计划时刻`() {
        val m = med(route = "injection", frequency = "BIW", weeklyWeekday = 1, weeklyWeekday2 = 4, takeTimes = """["20:00"]""")
        val slots = ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-31")) // 周一
        assertEquals("20:00", slots[0].time)
        assertEquals("20:00", slots[0].label)
    }

    @Test
    fun `口服槽位标签同样是计划时刻`() {
        val slots = ScheduleCalc.slotsFor(med().toScheduleSpec(), LocalDate.parse("2026-08-30"))
        assertEquals(listOf("08:00", "20:00"), slots.map { it.label })
    }

    @Test
    fun `空腹药槽位标签同样只有计划时刻（晨起空腹提示由 UI 层拼接）`() {
        val m = med(takeWithFood = "empty_stomach")
        val slots = ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-30"))
        assertEquals("08:00", slots[0].label)
    }

    @Test
    fun `takeTimes 非法格式被过滤`() {
        val m = med(takeTimes = """["25:99","08:00","abc"]""")
        val slots = ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-30"))
        assertEquals(1, slots.size)
        assertEquals("08:00", slots[0].key)
    }

    @Test
    fun `takeTimes 非法 JSON 安全降级为空`() {
        val m = med(takeTimes = "not-json")
        assertTrue(ScheduleCalc.slotsFor(m.toScheduleSpec(), LocalDate.parse("2026-08-30")).isEmpty())
    }

    // ======================= late 判定 =======================

    private val date = LocalDate.parse("2026-08-30")

    @Test
    fun `准点打卡不 late`() {
        assertFalse(ScheduleCalc.isLate("08:00", "2026-08-30T08:00:00", date))
    }

    @Test
    fun `容差 30 分钟内不 late（含边界）`() {
        assertFalse(ScheduleCalc.isLate("08:00", "2026-08-30T08:30:00", date))
    }

    @Test
    fun `超过容差 31 分钟判 late`() {
        assertTrue(ScheduleCalc.isLate("08:00", "2026-08-30T08:31:00", date))
    }

    @Test
    fun `次日补打卡判 late`() {
        assertTrue(ScheduleCalc.isLate("08:00", "2026-08-31T08:00:00", date))
    }

    @Test
    fun `空输入不 late（保守不误报）`() {
        assertFalse(ScheduleCalc.isLate(null, "2026-08-30T09:00:00", date))
        assertFalse(ScheduleCalc.isLate("08:00", null, date))
        assertFalse(ScheduleCalc.isLate("08:00", "garbage", date))
    }

    // ======================= ISO 时刻 → HH:mm 展示 =======================

    @Test
    fun `hhmm 秒精度串取到时刻`() {
        assertEquals("22:31", ScheduleCalc.hhmm("2026-09-23T22:31:15"))
    }

    /**
     * 回归锁：今日页曾把「已服 22:31」显示成「已服 19981」。
     *
     * 原因：写入侧 `nowIso()` 用 `DateTimeFormatter.ISO_LOCAL_DATE_TIME`，
     * **纳秒非零时会追加小数秒**，串长在 19 / 23 / 26 之间浮动；
     * 展示侧却用 `takeLast(5)` 从尾部截——截到的是小数秒的数字。
     * 下面三个串分别对应小数秒为 6 位 / 3 位 / 9 位，都必须取到真正的时刻。
     */
    @Test
    fun `hhmm 带小数秒的串仍取到时刻（不能从尾部截）`() {
        // 6 位小数秒：旧实现 takeLast(5) = "19981"（就是用户截图里的那个数）
        assertEquals("22:31", ScheduleCalc.hhmm("2026-09-23T22:31:15.019981"))
        // 3 位小数秒：旧实现 takeLast(5) = "5.199"
        assertEquals("22:31", ScheduleCalc.hhmm("2026-09-23T22:31:15.199"))
        // 9 位小数秒：旧实现 takeLast(5) = "810000"
        assertEquals("22:31", ScheduleCalc.hhmm("2026-09-23T22:31:15.199810000"))
        // 该串恰好也是 isLate 的合法输入（解析口径一致）
        assertFalse(ScheduleCalc.isLate("22:31", "2026-09-23T22:31:15.019981", LocalDate.parse("2026-09-23")))
    }

    @Test
    fun `hhmm 零点与边界时刻不丢前导零`() {
        assertEquals("00:00", ScheduleCalc.hhmm("2026-09-23T00:00:00"))
        assertEquals("09:05", ScheduleCalc.hhmm("2026-09-23T09:05:00"))
    }

    @Test
    fun `hhmm 解析不了返回 null（由调用方决定不显示）`() {
        assertNull(ScheduleCalc.hhmm(null))
        assertNull(ScheduleCalc.hhmm(""))
        assertNull(ScheduleCalc.hhmm("garbage"))
        // 纯日期不是时刻
        assertNull(ScheduleCalc.hhmm("2026-09-23"))
    }

    // ======================= 打卡槽位绑定（v1.3.1 P1 修复） =======================

    private val slotDay = LocalDate.parse("2026-08-30")

    @Test
    fun `最近槽位 提前吃早上的那一剂绑到早上八点而不是晚上八点`() {
        val spec = med().toScheduleSpec()
        // 07:30 提前吃：最接近 08:00；旧实现（整日撤防）会让 20:00 的提醒也消失
        assertEquals("08:00", ScheduleCalc.nearestSlot(spec, slotDay, LocalTime.of(7, 30))?.key)
        // 08:10 补吃：仍是早上那一剂
        assertEquals("08:00", ScheduleCalc.nearestSlot(spec, slotDay, LocalTime.of(8, 10))?.key)
    }

    @Test
    fun `最近槽位 晚上那一剂绑到晚上八点`() {
        val spec = med().toScheduleSpec()
        assertEquals("20:00", ScheduleCalc.nearestSlot(spec, slotDay, LocalTime.of(19, 0))?.key)
        assertEquals("20:00", ScheduleCalc.nearestSlot(spec, slotDay, LocalTime.of(20, 10))?.key)
    }

    @Test
    fun `最近槽位 不跳过已结算的槽位（改状态落在同一剂上）`() {
        // 卡片上「已服 → 跳过」的第二次点按必须更新同一剂；若跳过已结算槽位，
        // 这里会落到 20:00，凭空多出一条与早上那剂状态冲突的记录。
        val spec = med().toScheduleSpec()
        assertEquals("08:00", ScheduleCalc.nearestSlot(spec, slotDay, LocalTime.of(8, 5))?.key)
    }

    @Test
    fun `最近槽位 单剂补剂全天都绑到那一剂`() {
        val spec = med(takeTimes = """["12:00"]""").toScheduleSpec()
        for (h in listOf(7, 12, 21)) {
            assertEquals("12:00", ScheduleCalc.nearestSlot(spec, slotDay, LocalTime.of(h, 0))?.key)
        }
    }

    @Test
    fun `最近槽位 无时刻语义的频次返回 null（保持整日口径）`() {
        for (freq in listOf("prn", "weekly", "biw")) {
            assertNull(
                "频次 $freq 没有可绑定的槽位",
                ScheduleCalc.nearestSlot(med(frequency = freq).toScheduleSpec(), slotDay, LocalTime.of(8, 0)),
            )
        }
    }

    @Test
    fun `最近槽位 相隔等距时取靠前一剂`() {
        // 08:00 与 20:00 的中点 14:00 等距；minByOrNull 取第一个（times 顺序），即 08:00
        val spec = med().toScheduleSpec()
        assertEquals("08:00", ScheduleCalc.nearestSlot(spec, slotDay, LocalTime.of(14, 0))?.key)
    }
}
