package com.ashkb.app.data.repo

import android.content.Context
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.entity.Medication
import com.ashkb.app.data.entity.MedicationLog
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * B10：今日卡的待办排序把「部分服用」排到了未记录槽位前面。
 *
 * 旧排序键是 `!done && !skipped`：对 `partial` 来说这个值为 true（既非 done 也非 skipped），
 * 于是已经「部分服用」的槽位与未记录槽位同列前排。但 TodayItem 明确把 partial 定义为
 * **已结算**（[TodayItem.isSettled] = done || partial || skipped，与 AdherenceCalc.SETTLED_STATUSES
 * 同口径）：它不进待办计数、不进漏服。排序口径与结算口径因此打架，用户会看到一条
 * 已被自己处理过的槽位排在还没处理的槽位前面。
 *
 * 修复：排序第一键改用 [TodayItem.isSettled]。同一个「已交代」判定只留一份。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class TodaySettledSortTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val repo by lazy { MedicationRepository(ctx) }

    @Before
    fun resetDatabaseSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
    }

    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    @Test
    fun `部分服用与已服跳过同属已结算 排在未记录槽位之后`() {
        val date = LocalDate.now()
        val med = Medication(
            id = "med-sort-1", name = "测试药", nameKey = "testdrug", medClass = "OTHER",
            route = "oral", dose = "1片", frequency = "DAILY",
            takeTimes = """["08:00","09:00","10:00"]""",
            startDate = date.toString(), createdAt = nowIso(), updatedAt = nowIso(),
        )
        val logs = listOf(
            log("mlog-sort-1-a", med, date, "08:00", "partial"),
            log("mlog-sort-1-c", med, date, "10:00", "done"),
        )

        val items = io { repo.buildTodayItems(listOf(med), logs, date) }

        assertEquals("三格都要出", 3, items.size)
        assertEquals(
            "已服（10:00）与部分服用（08:00）都是已结算；未记录的 09:00 才是待办，必须排在最前",
            listOf("09:00", "08:00", "10:00"),
            items.map { it.slotTime },
        )
        assertFalse("排在首位的是未记录槽位", items.first().isSettled)
        assertTrue("部分服用槽位必须是已结算", items[1].partial && items[1].isSettled)
        assertTrue("已服槽位是已结算", items[2].done && items[2].isSettled)
    }

    @Test
    fun `跳过的槽位与已服同样不占待办区`() {
        val date = LocalDate.now()
        val med = Medication(
            id = "med-sort-2", name = "测试药二", nameKey = "testdrug2", medClass = "OTHER",
            route = "oral", dose = "1片", frequency = "DAILY",
            takeTimes = """["08:00","09:00","10:00"]""",
            startDate = date.toString(), createdAt = nowIso(), updatedAt = nowIso(),
        )
        val logs = listOf(
            log("mlog-sort-2-a", med, date, "08:00", "skipped"),
            log("mlog-sort-2-b", med, date, "09:00", "done"),
        )

        val items = io { repo.buildTodayItems(listOf(med), logs, date) }

        assertEquals(
            "唯一未记录的 10:00 必须排在最前，已结算的按时刻排其后",
            listOf("10:00", "08:00", "09:00"),
            items.map { it.slotTime },
        )
        assertTrue("跳过的槽位是已结算", items[1].skipped && items[1].isSettled)
    }

    private fun log(id: String, med: Medication, date: LocalDate, slotKey: String, status: String) =
        MedicationLog(
            id = id, date = date.toString(), recordedAt = nowIso(),
            medId = med.id, medKey = med.nameKey, medName = med.name, doseSnapshot = med.dose,
            slotKey = slotKey, scheduledTime = slotKey, status = status, takenAt = nowIso(),
        )
}
