package com.ashkb.app.domain

import android.content.Context
import com.ashkb.app.data.entity.MedClass
import com.ashkb.app.data.entity.Medication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * v10（C7）漏服 / 延迟处理指引——纯函数单测。
 *
 * i18n（v1.2.6）：`Guidance` 的标题与步骤改为资源 id + 参数，断言的是**渲染后的中文文本**，
 * 故整类走 Robolectric；`@Config(qualifiers = "zh-rCN")` 不可省（`values-en` 存在）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "zh-rCN")
class MissedDoseTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    private fun headline(g: MissedDose.Guidance): String = ctx.getString(g.headlineRes)

    private fun steps(g: MissedDose.Guidance): List<String> =
        g.steps.map { ctx.getString(it.res, *it.args.toTypedArray()) }

    private fun med(route: String, medClass: MedClass = MedClass.NSAID) = Medication(
        id = "med-test",
        name = "测试药",
        nameKey = "test",
        medClass = medClass.name,
        route = route,
        dose = "1 片",
        frequency = "DAILY",
        takeTimes = "[\"08:00\"]",
        startDate = "2026-01-01",
        createdAt = "2026-01-01T08:00:00",
        updatedAt = "2026-01-01T08:00:00",
    )

    @Test
    fun `prn has no guidance`() {
        assertNull(MissedDose.guidance("oral", 600L, isPrn = true))
    }

    @Test
    fun `not late has no guidance`() {
        assertNull(MissedDose.guidance("oral", 0L, isPrn = false))
        assertNull(MissedDose.guidance("oral", -30L, isPrn = false))
    }

    @Test
    fun `oral within catch-up window suggests taking soon`() {
        val g = MissedDose.guidance("oral", 60L, isPrn = false)!!
        assertTrue(headline(g).contains("补服"))
        assertFalse(g.contactDoctor)
    }

    /** 边界：120 分钟（含）仍属「尽快补服」。 */
    @Test
    fun `oral at exactly the catch-up boundary still catches up`() {
        val g = MissedDose.guidance("oral", MissedDose.ORAL_CATCH_UP_MIN, isPrn = false)!!
        assertTrue(headline(g).contains("补服"))
    }

    @Test
    fun `oral beyond window suggests skipping and never doubling`() {
        val g = MissedDose.guidance("oral", MissedDose.ORAL_CATCH_UP_MIN + 1, isPrn = false)!!
        assertTrue(headline(g).contains("跳过"))
        // 「切勿加倍剂量」是这条指引存在的核心理由
        assertTrue(steps(g).any { it.contains("加倍") })
        assertFalse(g.contactDoctor)
    }

    @Test
    fun `injection within 48h window suggests catching up`() {
        val g = MissedDose.guidance("injection", 24L * 60, isPrn = false)!!
        assertTrue(headline(g).contains("补注"))
        assertFalse(g.contactDoctor)
    }

    /** 边界：48 小时（含）仍在窗口内。 */
    @Test
    fun `injection at exactly 48h is still in window`() {
        val g = MissedDose.guidance("injection", MissedDose.INJECTION_WINDOW_HOURS * 60, isPrn = false)!!
        assertTrue(headline(g).contains("补注"))
        assertFalse(g.contactDoctor)
    }

    @Test
    fun `injection beyond window requires contacting doctor`() {
        val g = MissedDose.guidance("injection", MissedDose.INJECTION_WINDOW_HOURS * 60 + 1, isPrn = false)!!
        assertTrue(headline(g).contains("联系医生"))
        assertTrue(g.contactDoctor)
    }

    /** v1.3.3（审查 A3 / D5）：补注窗口可配置——30 小时晚，默认 48h 在窗内，选 24h 即超窗。 */
    @Test
    fun `injection window is configurable`() {
        val late30 = 30L * 60
        val defaultWindow = MissedDose.guidance("injection", late30, isPrn = false)!!
        assertTrue(headline(defaultWindow).contains("补注"))
        assertFalse(defaultWindow.contactDoctor)

        val narrowWindow = MissedDose.guidance(
            "injection", late30, isPrn = false, injectionWindowHours = 24L,
        )!!
        assertTrue(headline(narrowWindow).contains("联系医生"))
        assertTrue(narrowWindow.contactDoctor)
    }

    /** 便利入口也要能传窗口（TodayScreen 从设置页读配置后传入）。 */
    @Test
    fun `guidanceFor honors configured window`() {
        val g = MissedDose.guidanceFor(
            med("injection", MedClass.BIOLOGIC), 25L * 60, isPrn = false, injectionWindowHours = 24L,
        )!!
        assertTrue(g.contactDoctor)
    }

    /** 免疫抑制类在窗口内也提示咨询医生（漏注风险更高）。 */
    @Test
    fun `immunosuppressant injection in window flags doctor contact`() {
        val g = MissedDose.guidanceFor(
            med("injection", MedClass.BIOLOGIC), 24L * 60, isPrn = false,
        )!!
        assertTrue(g.contactDoctor)
    }

    @Test
    fun `oral is never flagged as contact doctor`() {
        val g = MissedDose.guidanceFor(
            med("oral", MedClass.BIOLOGIC), 60L, isPrn = false,
        )!!
        assertFalse(g.contactDoctor)
    }

    @Test
    fun `minutesLate parses valid time`() {
        // 08:00 计划，现在 09:30 → 晚 90 分钟
        assertEquals(
            90L,
            MissedDose.minutesLate("08:00", LocalDateTime.of(2026, 6, 15, 9, 30)),
        )
    }

    @Test
    fun `minutesLate counts from the most recent occurrence when not yet due today`() {
        // 今天 08:00 时，20:00 的「最近一次」是昨天 20:00 → 已过 12 小时（720 分钟）。
        // 调用方（isMissed）只在今天该时刻已过时才判定为漏服并打开指引，故这里不会是负数。
        assertEquals(720L, MissedDose.minutesLate("20:00", LocalDateTime.of(2026, 6, 15, 8, 0)))
    }

    /** 审查 A1：跨 0 点不丢分钟——23:58 的计划在次日 00:02 仍报 4 分钟。 */
    @Test
    fun `minutesLate handles midnight crossing`() {
        assertEquals(
            4L,
            MissedDose.minutesLate("23:58", LocalDateTime.of(2026, 6, 16, 0, 2)),
        )
    }

    @Test
    fun `minutesLate tolerates junk input`() {
        assertEquals(0L, MissedDose.minutesLate(null, LocalDateTime.of(2026, 6, 15, 10, 0)))
        assertEquals(0L, MissedDose.minutesLate("", LocalDateTime.of(2026, 6, 15, 10, 0)))
        assertEquals(0L, MissedDose.minutesLate("8", LocalDateTime.of(2026, 6, 15, 10, 0)))
        assertEquals(0L, MissedDose.minutesLate("25:99", LocalDateTime.of(2026, 6, 15, 10, 0)))
        assertEquals(0L, MissedDose.minutesLate("ab:cd", LocalDateTime.of(2026, 6, 15, 10, 0)))
    }
}
