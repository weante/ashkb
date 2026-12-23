package com.ashkb.app.data.repo

import android.content.Context
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.entity.Medication
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v1.3.3（审查 A10）：打卡只更新需要的那一列（inj_last_site）与日志表，
 * **不再**用打开页面时的旧 Medication 快照整行 upsert——
 * 旧写法会把 updated_at 改成打卡时间，并抹掉同一行上并发编辑的名字/剂量等字段。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CheckInPartialUpdateTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val db get() = AppDatabase.get(ctx)
    private val repo by lazy { MedicationRepository(ctx) }
    private val date: LocalDate get() = LocalDate.of(2026, 3, 1)

    @Before
    fun resetDatabaseSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
    }

    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun med(id: String, updatedAt: String = "2026-01-01T00:00:00") = Medication(
        id = id, name = "甲氨蝶呤", nameKey = "methotrexate", medClass = "DMARD",
        route = "injection", dose = "10mg", frequency = "WEEKLY",
        startDate = "2026-01-01", createdAt = "2026-01-01T00:00:00", updatedAt = updatedAt,
    )

    @Test
    fun `checkIn does not clobber updated_at and only touches inj_last_site`() {
        val m = med("med-t06-1")
        io {
            db.medicationDao().upsert(m)
            repo.checkIn(m, "slot-t06-1", "08:00", injSite = "左臂", date = date)
        }

        val after = io { db.medicationDao().byId("med-t06-1") }!!
        assertEquals("打卡不应改写药物的 updated_at", "2026-01-01T00:00:00", after.updatedAt)
        assertEquals("本次注射部位应写入", "左臂", after.injLastSite)
        assertEquals("其它字段保持原样", m.name, after.name)
        assertEquals(m.dose, after.dose)
    }

    @Test
    fun `stale medication snapshot cannot revert a concurrent rename`() {
        val stale = med("med-t06-2")
        io {
            db.medicationDao().upsert(stale)
            // 模拟并发编辑：用户在同一时刻把药名 / 剂量 / updated_at 改了
            db.medicationDao().upsert(
                stale.copy(name = "甲氨蝶呤（新）", dose = "12.5mg", updatedAt = "2026-02-02T10:00:00")
            )
            // 打卡协程手里仍是打开页面时的旧快照
            repo.checkIn(stale, "slot-t06-2", "08:00", injSite = "右臂", date = date)
        }

        val after = io { db.medicationDao().byId("med-t06-2") }!!
        assertEquals("并发改的药名不能被旧快照盖回去", "甲氨蝶呤（新）", after.name)
        assertEquals("并发改的剂量不能被旧快照盖回去", "12.5mg", after.dose)
        assertEquals("updated_at 保持并发编辑写入的值", "2026-02-02T10:00:00", after.updatedAt)
        assertEquals("注射部位是本次打卡唯一要写的药物列", "右臂", after.injLastSite)
    }

    @Test
    fun `checkIn without injSite leaves the medication row untouched`() {
        val m = med("med-t06-3")
        io {
            db.medicationDao().upsert(m)
            repo.checkIn(m, "slot-t06-3", "08:00", date = date)
        }
        val after = io { db.medicationDao().byId("med-t06-3") }!!
        assertEquals("2026-01-01T00:00:00", after.updatedAt)
        assertNull("无注射部位时不应写 inj_last_site", after.injLastSite)
    }
}
