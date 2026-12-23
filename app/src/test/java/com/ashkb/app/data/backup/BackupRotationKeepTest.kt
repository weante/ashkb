package com.ashkb.app.data.backup

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.3（审查 B3 / T17）：备份轮换的最少保留份数。
 *
 * 验收：远端有 5 份、时钟回拨 1 年 → 仍保留最近 3 份；正常时钟下日期窗口的保留不变。
 */
class BackupRotationKeepTest {

    private fun keepDatesFor(today: LocalDate): Set<String> =
        buildSet {
            (0 until 7).forEach { add(today.minusDays(it.toLong())) }
            (0 until 4).forEach { add(today.minusWeeks(it.toLong())) }
            (0 until 6).forEach { add(today.minusMonths(it.toLong())) }
        }.map { it.toString() }.toSet()

    private val five = listOf(
        "ashkb-backup-2026-09-18-142530.ashkb",
        "ashkb-backup-2026-09-18-093000.ashkb",
        "ashkb-backup-2026-09-17-080000.ashkb",
        "ashkb-backup-2026-09-10.ashkb",
        "ashkb-backup-2026-09-01-070000.ashkb",
    )

    @Test
    fun `时钟回拨一年时 5 份仍保留最近 3 份`() {
        val rolledBack = keepDatesFor(LocalDate.of(2025, 9, 18))
        assertTrue("前提：回拨后保留窗口与备份日期无交集", rolledBack.none { it.startsWith("2026-") })
        val keep = WebDavClient.rotationKeep(five, rolledBack, WebDavClient.MIN_ROTATION_KEEP)
        assertEquals(
            setOf(
                "ashkb-backup-2026-09-18-142530.ashkb",
                "ashkb-backup-2026-09-18-093000.ashkb",
                "ashkb-backup-2026-09-17-080000.ashkb",
            ),
            keep,
        )
        assertEquals(3, WebDavClient.MIN_ROTATION_KEEP)
    }

    @Test
    fun `正常时钟下日期窗口的保留照旧 只额外并入最近 3 份`() {
        val keep = WebDavClient.rotationKeep(five, keepDatesFor(LocalDate.of(2026, 9, 18)), WebDavClient.MIN_ROTATION_KEEP)
        // 窗口内每天取最晚：18 日 14:25:30、17 日 08:00；再无条件并入最近 3 份（含 18 日 09:30）。
        // 9-10（8 天前、不在周/月窗口）与 9-01 仍被清理。
        assertEquals(
            setOf(
                "ashkb-backup-2026-09-18-142530.ashkb",
                "ashkb-backup-2026-09-18-093000.ashkb",
                "ashkb-backup-2026-09-17-080000.ashkb",
            ),
            keep,
        )
    }

    @Test
    fun `日期窗口保住的旧月份备份不会因最少保留而被删`() {
        val existing = five + "ashkb-backup-2026-04-18-070000.ashkb"
        val keep = WebDavClient.rotationKeep(existing, keepDatesFor(LocalDate.of(2026, 9, 18)), WebDavClient.MIN_ROTATION_KEEP)
        assertTrue("月度窗口里的 4 月备份仍在保留集合内", "ashkb-backup-2026-04-18-070000.ashkb" in keep)
        assertEquals(4, keep.size)
    }

    @Test
    fun `minKeep 为 0 时退化为原来的 dailyKeep`() {
        val keepDates = keepDatesFor(LocalDate.of(2026, 9, 18))
        assertEquals(
            WebDavClient.dailyKeep(five, keepDates),
            WebDavClient.rotationKeep(five, keepDates, 0),
        )
    }

    @Test
    fun `旧按日格式按零点参与最新三份排序`() {
        val existing = listOf(
            "ashkb-backup-2026-09-18.ashkb",
            "ashkb-backup-2026-09-18-010000.ashkb",
            "ashkb-backup-2026-09-17.ashkb",
            "ashkb-backup-2026-09-16-120000.ashkb",
            "ashkb-backup-2026-09-15.ashkb",
        )
        val keep = WebDavClient.rotationKeep(existing, keepDatesFor(LocalDate.of(2025, 9, 18)), 3)
        assertEquals(
            setOf(
                "ashkb-backup-2026-09-18-010000.ashkb",
                "ashkb-backup-2026-09-18.ashkb",
                "ashkb-backup-2026-09-17.ashkb",
            ),
            keep,
        )
    }
}
