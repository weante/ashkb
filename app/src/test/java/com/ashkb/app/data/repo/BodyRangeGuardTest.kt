package com.ashkb.app.data.repo

import android.content.Context
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.entity.BodyMeasure
import com.ashkb.app.data.entity.SymptomDaily
import com.ashkb.app.data.entity.Vitals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v1.3.13（Zcode 审计 P1-8）：「界面校验 + 仓储兜底」里的**仓储兜底**。
 *
 * 为什么还要在仓储再挡一层：界面 `WeightSheet` / `BodyMeasureSheet` 已有同组区间门禁，
 * 但 `saveWeight` / `saveBodyMeasure` 是公开 suspend 函数，将来任何新入口（导入、补记）
 * 绕过界面就会把 NaN / 越界值写进 NOT NULL 列或趋势图坐标。这里过真库证明：
 * 非法值抛 `IllegalArgumentException` 且**一行都不写**；合法值照常落库。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BodyRangeGuardTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val repo by lazy { HealthRepository(ctx) }

    @Before
    fun resetDatabaseSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
    }

    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private fun expectIllegalArgument(block: suspend () -> Unit): IllegalArgumentException {
        try {
            io { block() }
        } catch (e: IllegalArgumentException) {
            return e
        }
        throw AssertionError("期望 IllegalArgumentException，但实际没有抛出")
    }

    @Test
    fun `saveWeight rejects NaN infinity and out of range values`() {
        val date = "2099-01-01"
        for (bad in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 0.0, 19.9, 500.1)) {
            val err = expectIllegalArgument { repo.saveWeight(date, bad, null) }
            assertTrue("错误信息需可读：${err.message}", err.message.orEmpty().contains("体重"))
        }
        assertNull("被拒的写入不能留下任何行", io { repo.observeWeightToday(date).first() })
    }

    @Test
    fun `saveWeight accepts plausible value and stores it`() {
        val date = "2099-01-02"
        io { repo.saveWeight(date, 65.5, "晨起空腹") }
        val row = io { repo.observeWeightToday(date).first() }
        assertEquals(65.5, row?.weightKg ?: Double.NaN, 0.0)
        assertEquals("晨起空腹", row?.notes)
    }

    @Test
    fun `saveBodyMeasure rejects any non finite or out of range field`() {
        val date = "2099-01-03"
        val badMeasures = listOf(
            BodyMeasure(id = "", date = date, recordedAt = "2099-01-03T08:00:00", heightCm = Double.NaN),
            BodyMeasure(id = "", date = date, recordedAt = "2099-01-03T08:00:00", heightCm = 49.0),
            BodyMeasure(id = "", date = date, recordedAt = "2099-01-03T08:00:00", waistCm = Double.POSITIVE_INFINITY),
            BodyMeasure(id = "", date = date, recordedAt = "2099-01-03T08:00:00", waistCm = 300.1),
            BodyMeasure(id = "", date = date, recordedAt = "2099-01-03T08:00:00", hipCm = 0.0),
            BodyMeasure(id = "", date = date, recordedAt = "2099-01-03T08:00:00", hipCm = 301.0),
            BodyMeasure(id = "", date = date, recordedAt = "2099-01-03T08:00:00", bmi = Double.NaN),
            BodyMeasure(id = "", date = date, recordedAt = "2099-01-03T08:00:00", bmi = 7.9),
        )
        for (bad in badMeasures) {
            expectIllegalArgument { repo.saveBodyMeasure(bad) }
        }
        assertNull("被拒的写入不能留下任何行", io { repo.observeBodyMeasureLatest().first() })
    }

    @Test
    fun `saveBodyMeasure accepts plausible measurement and stores it`() {
        val date = "2099-01-04"
        io {
            repo.saveBodyMeasure(
                BodyMeasure(
                    id = "", date = date, recordedAt = "2099-01-04T08:00:00",
                    heightCm = 170.0, waistCm = 80.0, hipCm = 95.0, bmi = 22.5, notes = null,
                )
            )
        }
        val row = io { repo.observeBodyMeasureLatest().first() }
        assertEquals(170.0, row?.heightCm ?: Double.NaN, 0.0)
        assertEquals(22.5, row?.bmi ?: Double.NaN, 0.0)
    }

    @Test
    fun `saveSymptom rejects implausible fever and stiffness`() {
        val date = "2099-02-01"
        val badInputs = listOf(
            SymptomDaily(id = "", date = date, recordedAt = "2099-02-01T08:00:00", morningStiffnessMin = 1441),
            SymptomDaily(id = "", date = date, recordedAt = "2099-02-01T08:00:00", morningStiffnessMin = -1),
            SymptomDaily(id = "", date = date, recordedAt = "2099-02-01T08:00:00", feverTemp = 45.1),
            SymptomDaily(id = "", date = date, recordedAt = "2099-02-01T08:00:00", feverTemp = 29.9),
            SymptomDaily(id = "", date = date, recordedAt = "2099-02-01T08:00:00", feverTemp = Double.NaN),
        )
        for (bad in badInputs) {
            expectIllegalArgument { repo.saveSymptom(bad) }
        }
        assertNull("被拒的症状写入不能留下任何行", io { repo.observeSymptom(date).first() })
    }

    @Test
    fun `saveSymptom accepts boundary values and stores them`() {
        val date = "2099-02-02"
        io {
            repo.saveSymptom(
                SymptomDaily(
                    id = "", date = date, recordedAt = "2099-02-02T08:00:00",
                    morningStiffnessMin = 1440, feverish = true, feverTemp = 45.0,
                )
            )
        }
        val row = io { repo.observeSymptom(date).first() }
        assertEquals(1440, row?.morningStiffnessMin)
        assertEquals(45.0, row?.feverTemp ?: Double.NaN, 0.0)
    }

    @Test
    fun `saveBasdai rejects scores outside zero to ten`() {
        val date = "2099-03-01"
        val bad = listOf(
            listOf(-1, 0, 0, 0, 0, 0),
            listOf(0, 11, 0, 0, 0, 0),
            listOf(0, 0, 0, 0, 0, 10 + 1),
        )
        for (q in bad) {
            expectIllegalArgument {
                repo.saveBasdai(date, q[0], q[1], q[2], q[3], q[4], q[5], null)
            }
        }
        assertTrue("被拒的 BASDAI 写入不能留下任何行", io { repo.observeBasdai().first() }.isEmpty())
    }

    // v1.3.17（P2-25）：体征区间此前只存在于 VitalsSheet；仓储兜底必须也挡住空表单与离谱数值。
    @Test
    fun `saveVitals rejects empty and implausible readings`() {
        val date = "2099-04-01"
        val at = "2099-04-01T08:00:00"
        val badInputs = listOf(
            Vitals(id = "", date = date, recordedAt = at),
            Vitals(id = "", date = date, recordedAt = at, temperature = 45.1),
            Vitals(id = "", date = date, recordedAt = at, temperature = 29.9),
            Vitals(id = "", date = date, recordedAt = at, bpSys = 49),
            Vitals(id = "", date = date, recordedAt = at, bpDia = 201),
            Vitals(id = "", date = date, recordedAt = at, heartRate = 19),
            Vitals(id = "", date = date, recordedAt = at, bpSys = 80, bpDia = 90),
        )
        for (bad in badInputs) {
            val err = expectIllegalArgument { repo.saveVitals(bad) }
            assertTrue("错误信息需可读：${err.message}", err.message.orEmpty().contains("体征"))
        }
        assertNull("被拒的体征写入不能留下任何行", io { repo.observeVitals(date).first() })
    }

    @Test
    fun `saveVitals accepts boundary values and stores them`() {
        val date = "2099-04-02"
        io {
            repo.saveVitals(
                Vitals(
                    id = "", date = date, recordedAt = "2099-04-02T08:00:00",
                    temperature = 30.0, bpSys = 50, bpDia = 30, heartRate = 20,
                )
            )
        }
        val row = io { repo.observeVitals(date).first() }
        assertEquals(30.0, row?.temperature ?: Double.NaN, 0.0)
        assertEquals(50, row?.bpSys)
        assertEquals(30, row?.bpDia)
        assertEquals(20, row?.heartRate)
    }
}
