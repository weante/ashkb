package com.ashkb.app.reminder

import com.ashkb.app.data.entity.BasdaiRecord
import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.13（P0-4）：BASDAI 升级重查（+1 / +2 天）在触发当天仍被判为有效。
 *
 * 旧验真拿 `nextDueDate`（逾期未评估时返回**今天**）与闹钟带的 dueDate 比较：于是
 * dueDate = 昨天的 esc=1 / esc=2 在触发当天必然算出「今天」而不相等 → 被静默取消，
 * 两次重查从未真正响过。这里把新口径 [BasdaiReminderScheduler.slotStillValid] 的每一段
 * 都钉住：同一天仍按 nextDueDate；+1 / +2 天看「评估日 + 周期 == dueDate」；
 * 用户做了评估 / 改了周期 / 超出窗口后旧链立即作废。
 */
class BasdaiSlotValidityTest {

    private val today = LocalDate.of(2026, 6, 15)

    private fun record(date: LocalDate) = BasdaiRecord(
        id = "bas-1", date = date.toString(), recordedAt = "${date}T00:00:00", backfill = false,
        q1Fatigue = 5, q2SpinePain = 5, q3PeripheralPain = 5, q4TenderPoints = 5,
        q5StiffnessDegree = 5, q6StiffnessDuration = 5, total = 5.0, notes = null,
    )

    private fun valid(latest: BasdaiRecord?, cycleDays: Long, dueDate: LocalDate): Boolean =
        BasdaiReminderScheduler.slotStillValid(latest, cycleDays, dueDate, today)

    @Test
    fun `从未评估时首次评估当天有效`() {
        assertTrue(valid(null, 28, today))
    }

    @Test
    fun `已逾期时今天折算成到期日仍然有效`() {
        assertTrue(valid(record(today.minusDays(30)), 28, today))
    }

    @Test
    fun `升级重查加一天在触发当天仍有效`() {
        // latest.date = today-29 → latest + 28 = today-1 = dueDate（esc=1）
        assertTrue(valid(record(today.minusDays(29)), 28, today.minusDays(1)))
    }

    @Test
    fun `升级重查加两天在触发当天仍有效`() {
        // latest.date = today-30 → latest + 28 = today-2 = dueDate（esc=2）
        assertTrue(valid(record(today.minusDays(30)), 28, today.minusDays(2)))
    }

    @Test
    fun `升级重查超出两天窗口后不再有效`() {
        assertFalse(valid(record(today.minusDays(31)), 28, today.minusDays(3)))
    }

    @Test
    fun `用户当天做了评估后旧的升级重查立即作废`() {
        // latest 已经变成今天 → 新的 dueDate 是今天 + 28，昨天 / 前天的旧链都不该再响
        assertFalse(valid(record(today), 28, today.minusDays(1)))
        assertFalse(valid(record(today), 28, today.minusDays(2)))
    }

    @Test
    fun `改了周期后旧的升级重查立即作废`() {
        // latest + 28 = today-1，但用户把周期改成 30 天 → 到期日变成 today+1
        assertFalse(valid(record(today.minusDays(29)), 30, today.minusDays(1)))
    }

    @Test
    fun `同日旧闹钟在日期已不符时失效`() {
        // latest.date = today-5 → 真正的 nextDueDate 是 today+23，不是今天
        assertFalse(valid(record(today.minusDays(5)), 28, today))
    }

    @Test
    fun `未来日期的闹钟永远无效`() {
        assertFalse(valid(null, 28, today.plusDays(1)))
        assertFalse(valid(record(today), 28, today.plusDays(1)))
    }

    @Test
    fun `未评估过时升级重查仍放行`() {
        // 首评还没做（latest 为空），首日 +1 的重查理应照常响
        assertTrue(valid(null, 28, today.minusDays(1)))
    }
}
