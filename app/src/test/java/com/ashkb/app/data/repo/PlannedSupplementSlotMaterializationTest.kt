package com.ashkb.app.data.repo

import android.content.Context
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.entity.Supplement
import com.ashkb.app.data.entity.SupplementLog
import com.ashkb.app.domain.AdherenceCalc
import java.time.LocalDate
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
 * v1.3.10（审查 B20）：补剂计划槽位「只写不读」的两半修复在**真库**里的表现。
 *
 * ① 物化接线：`planned_supplement_slots` 此前只有补记历史区间写它，日常启动 / 保存 / 打卡都不写，
 *    报表读出来永远是空表。现在 [HealthRepository.refreshPlannedSupplementSlots] 按滚动窗口
 *    （昨天 + 今天起 7 天）物化，且幂等；改排期 / 归档 / 删除会作废今天起的旧槽位。
 * ② 报表主指标：`ReportRepository.overview().supplement.plan` 读计划槽位（已到点才进分母），
 *    再把 `SupplementLogStatus.latestPerDay` 的分组键按槽位分开，让「同一补剂的 08:00 已服 +
 *    20:00 跳过」在记录内口径里也算 2 条而不是被并成 1 条。
 *
 * 时间无关性：本测试的补剂时刻固定为 `00:00`——一天里任何时刻它都已到点，
 * 于是物化窗口的 9 行（昨天 + 今天起 7 天）里每一槽都已到点、不随跑测试的钟点变化；
 * 报表窗口只到「今天」为止，所以进分母的只有昨天 + 今天两槽。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PlannedSupplementSlotMaterializationTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val db get() = AppDatabase.get(ctx)
    private val repo by lazy { HealthRepository(ctx) }
    private val report by lazy { ReportRepository(ctx) }

    private val today: LocalDate = LocalDate.now()
    private val tomorrow: LocalDate get() = today.plusDays(1)
    private val horizon: LocalDate get() = today.plusDays(7)

    @Before
    fun resetDatabaseSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
    }

    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    private suspend fun plannedBetween(from: LocalDate, to: LocalDate, supId: String) =
        db.plannedSupplementSlotDao().between(from.toString(), to.toString()).filter { it.supId == supId }

    @Test
    fun `刷新会按滚动窗口写入计划槽位且反复调用不重复`() {
        val s = supplement("sup-b20-a", times = "00:00")
        io {
            db.supplementDao().upsert(s)
            repo.refreshPlannedSupplementSlots(today)
            val first = plannedBetween(today.minusDays(1), horizon, s.id)
            assertEquals("窗口 = 昨天 + 今天起 7 天，每天一槽", 9, first.size)
            assertEquals(
                "应覆盖昨天到今天起第 7 天",
                listOf(today.minusDays(1), today, tomorrow, horizon).map { it.toString() },
                listOf(first.first().date, first[1].date, first[2].date, first.last().date),
            )
            assertTrue("槽位键必须是时刻串", first.all { it.slotKey == "00:00" && it.slotTime == "00:00" })

            repo.refreshPlannedSupplementSlots(today)
            val second = plannedBetween(today.minusDays(1), horizon, s.id)
            assertEquals("幂等：唯一索引 + INSERT OR IGNORE，重复刷新不得多出行", 9, second.size)
            assertEquals(first.map { it.id }.toSet(), second.map { it.id }.toSet())

            // 窗口之外（前天）不该有行
            assertEquals(0, plannedBetween(today.minusDays(2), today.minusDays(2), s.id).size)
        }
    }

    @Test
    fun `报表主指标改读计划槽位_漏记的那一剂不再被当作满分`() {
        val s = supplement("sup-b20-b", times = "00:00")
        io {
            db.supplementDao().upsert(s)
            repo.refreshPlannedSupplementSlots(today)
            db.supplementLogDao().upsert(log(s.id, today, "00:00", AdherenceCalc.DONE))

            val sup = report.overview(30).supplement
            // 报表窗口是「今天往前 30 天」：物化了 9 天槽位，但只有昨天 + 今天落在窗口内且已到点
            assertEquals("已到点且在报表窗口内 2 槽（昨天 1 + 今天 1；明天起只是提前物化）", 2, sup.plan.planned)
            assertEquals(1, sup.plan.done)
            assertEquals("昨天那 1 槽没有记录，必须是漏服", 1, sup.plan.missed)
            assertEquals("(1 + 0) / 2 = 50%", 50, sup.plan.ratePct)
            assertTrue(sup.plan.hasPlan)

            // 记录内口径仍是「已记录的 1 条占 100%」——两条口径并存，但主指标已不再是它
            assertEquals(1, sup.total)
            assertEquals(100, sup.ratePct)
        }
    }

    @Test
    fun `改排期从今天起作废旧时刻_昨天之前的历史行原样保留`() {
        val s = supplement("sup-b20-c", times = "00:00")
        io {
            db.supplementDao().upsert(s)
            repo.refreshPlannedSupplementSlots(today)

            repo.saveSupplement(s.copy(times = """["23:59"]"""), today)
            repo.refreshPlannedSupplementSlots(today)

            val kept = plannedBetween(today.minusDays(1), today.minusDays(1), s.id)
            assertEquals("昨天之前是历史，不能被改排期抹掉", listOf("00:00"), kept.map { it.slotTime })
            val future = plannedBetween(today, horizon, s.id)
            assertEquals("今天起 8 天 × 1 槽", 8, future.size)
            assertTrue(
                "今天起应全部按新时刻重物化，旧的 00:00 槽必须已作废",
                future.all { it.slotTime == "23:59" && it.slotKey == "23:59" },
            )
        }
    }

    @Test
    fun `归档补剂会清掉今天起的计划槽位且刷新不再物化`() {
        val s = supplement("sup-b20-d", times = "00:00")
        io {
            db.supplementDao().upsert(s)
            repo.refreshPlannedSupplementSlots(today)

            repo.archiveSupplement(s.id, today)
            assertTrue("归档后今天起的计划槽位必须清掉", plannedBetween(today, horizon, s.id).isEmpty())
            assertEquals("历史行保留", 1, plannedBetween(today.minusDays(1), today.minusDays(1), s.id).size)

            repo.refreshPlannedSupplementSlots(today)
            assertTrue("归档的补剂不该再被物化（listActive 不含它）", plannedBetween(today, horizon, s.id).isEmpty())
        }
    }

    @Test
    fun `删除补剂会连同全部计划槽位一起清掉`() {
        val s = supplement("sup-b20-e", times = "00:00")
        io {
            db.supplementDao().upsert(s)
            repo.refreshPlannedSupplementSlots(today)
            assertEquals(9, plannedBetween(today.minusDays(1), horizon, s.id).size)

            repo.deleteSupplement(s.id)
            assertEquals(0, plannedBetween(today.minusDays(1), horizon, s.id).size)
        }
    }

    @Test
    fun `同一补剂同一天的两个槽位在记录口径里各算一条`() {
        val s = supplement("sup-b20-f", times = "08:00,20:00")
        io {
            db.supplementDao().upsert(s)
            repo.refreshPlannedSupplementSlots(today)
            db.supplementLogDao().upsert(log(s.id, today, "08:00", AdherenceCalc.DONE))
            db.supplementLogDao().upsert(log(s.id, today, "20:00", AdherenceCalc.SKIPPED))

            val sup = report.overview(30).supplement
            assertEquals("08:00 已服 + 20:00 跳过 = 2 条；不能被 latestPerDay 按整日并成 1 条", 2, sup.total)
            assertEquals(1, sup.done)
            assertEquals(1, sup.skipped)
            assertEquals("(1 + 0) / 2 = 50%", 50, sup.ratePct)
        }
    }

    // ---- 夹具 ----

    private fun supplement(id: String, times: String) = Supplement(
        id = id, name = "测试补剂 $id", category = "OTHER", dose = "1 粒",
        times = times.split(",").joinToString(prefix = "[", postfix = "]") { "\"$it\"" }, frequency = "daily", startDate = "2026-01-01",
        createdAt = "2026-01-01T00:00:00", updatedAt = "2026-01-01T00:00:00",
    )

    private fun log(supId: String, date: LocalDate, slotKey: String, status: String): SupplementLog {
        val recordedAt = "${date}T${slotKey}:00"
        return SupplementLog(
            id = "slog-$supId-$date-$slotKey",
            date = date.toString(),
            recordedAt = recordedAt,
            supId = supId,
            supKey = supId,
            supName = "测试补剂 $supId",
            doseSnapshot = "1 粒",
            status = status,
            slotKey = slotKey,
            scheduledTime = slotKey,
            takenAt = if (status == AdherenceCalc.DONE) recordedAt else null,
        )
    }
}
