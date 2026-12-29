package com.ashkb.app.data.repo

import android.content.Context
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.domain.ImportResult
import com.ashkb.app.domain.LabImport
import com.ashkb.app.domain.LabImportRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v1.3.15（P3-17）：报告里写了非法日期时必须在导入入口明确报错，
 * 不能静默落成今天——否则化验趋势会被标到错误日期，且用户无从察觉。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AiReportImporterDateGuardTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val repo by lazy { HealthRepository(ctx) }
    private val importer by lazy { AiReportImporter(repo, ctx) }

    @Before
    fun resetDatabaseSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
    }

    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun lab(date: String?) = LabImport(
        date = date,
        hospital = null,
        note = null,
        rows = listOf(LabImportRow(testName = "血沉(ESR)", value = 15.0, valueText = "15", unit = "mm/h")),
    )

    @Test
    fun `invalid report date is rejected and writes nothing`() {
        var thrown: IllegalArgumentException? = null
        try {
            io { importer.lab(lab("2026-02-30")) }
        } catch (e: IllegalArgumentException) {
            thrown = e
        }
        assertTrue("非法日期应明确抛 IllegalArgumentException", thrown != null)
        assertTrue(io { AppDatabase.get(ctx).labResultDao().allOrdered() }.isEmpty())
        assertTrue(io { AppDatabase.get(ctx).reportImportBatchDao().countByFingerprint("x") } == 0)
    }

    @Test
    fun `valid loose date is normalized and imported`() {
        val result = io { importer.lab(lab("2026/8/2")) }
        assertTrue(result is ImportResult.Imported)
        val rows = io { AppDatabase.get(ctx).labResultDao().allOrdered() }
        assertEquals(1, rows.size)
        assertEquals("2026-08-02", rows.single().date)
    }
}
