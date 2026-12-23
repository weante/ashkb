package com.ashkb.app.data.repo

import android.content.Context
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.entity.MedicationLog
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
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
 * v1.3.3（审查 A9）：`ReportRepository.overview()` 的多条查询包进 `db.withTransaction`，
 * 读到的是同一份 SQLite 快照。
 *
 * 这条测试锁的是可观察语义：① 两次调用之间写入的数据下一次一定可见（不是缓存）；
 * ② 并发打卡时每次返回的 Overview 内部自洽（展平字段与 record 一致，状态计数不互相矛盾）。
 * 真·「两次查询之间被改数据」的注入需要改生产构造函数，收益不大——事务本身由 Room 保证。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ReportOverviewSnapshotTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val db get() = AppDatabase.get(ctx)
    private val report by lazy { ReportRepository(ctx) }
    private val today: LocalDate get() = LocalDate.now()

    @Before
    fun resetDatabaseSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
    }

    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun log(id: String, status: String, daysAgo: Long = 0) = MedicationLog(
        id = id,
        date = today.minusDays(daysAgo).toString(),
        recordedAt = nowIso(),
        medId = "med-overview",
        medKey = "测试药",
        medName = "测试药",
        doseSnapshot = "1 片",
        status = status,
    )

    private fun assertInternallyConsistent(o: ReportRepository.Overview) {
        val a = o.adherence
        assertEquals("展平字段与 record 同源", a.medTotal, a.record.total)
        assertEquals(a.medDone, a.record.done)
        assertEquals(a.medPartial, a.record.partial)
        assertEquals(a.medSkipped, a.record.skipped)
        assertTrue("各状态计数之和不能超过分母", a.medDone + a.medPartial + a.medSkipped <= a.medTotal)
        assertTrue("百分比应在 0..100", a.medRatePct in 0..100)
    }

    @Test
    fun `overview reflects writes made between two calls`() {
        io { db.medicationLogDao().upsert(log("mlog-ov-1", "done")) }
        val first = io { report.overview(30) }
        assertInternallyConsistent(first)
        assertEquals("第一次调用应看到已写入的一条", 1, first.adherence.medDone)

        io { db.medicationLogDao().upsert(log("mlog-ov-2", "done", daysAgo = 1)) }
        val second = io { report.overview(30) }
        assertInternallyConsistent(second)
        assertEquals("第二次调用必须看到新写入的一条", 2, second.adherence.medDone)
    }

    @Test
    fun `concurrent check-ins never produce a self-inconsistent overview`() {
        runBlocking(Dispatchers.IO) {
            val writer = async(Dispatchers.IO) {
                repeat(40) { i ->
                    db.medicationLogDao().upsert(
                        log("mlog-ov-c$i", if (i % 3 == 0) "skipped" else "done", daysAgo = (i % 10).toLong())
                    )
                }
            }
            repeat(20) {
                assertInternallyConsistent(report.overview(30))
            }
            writer.await()
            assertInternallyConsistent(report.overview(30))
        }
    }
}
