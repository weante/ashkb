package com.ashkb.app.data.backup

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ashkb.app.R
import com.ashkb.app.data.db.AppDatabase
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v1.3.5（审查 B1 / T19）：`BackupEngine.restore()` 的**失败注入**分支。
 *
 * `RestoreRollbackTest` 覆盖的是「校验判失败（rowsOk=false）」这条正常返回路径，
 * 以及事务开始前的各类预检拒绝；本组补的是**真正写到一半失败**的路径：
 *
 *  - 主库写回（`writeRestoredTables`）中途被 SQLite 触发器中止 → 事务必须整体回滚，而不是半份数据；
 *  - 写回后逐表摘要自证发现「行被静默丢弃」→ `check` 抛错也必须走回滚并包成可解释的异常；
 *  - 临时库写入阶段的数据损坏（未知列 / 数值列收到非数值）→ 外层 `catch` 必须统一改写成
 *    `backup_err_engine_write_failed`，同时把可诊断的内层异常留在 `cause`；
 *  - `RestoreMode.MERGE_TABLES`（用户可选、并非默认）下的写回失败同样要整体回滚。
 *
 * 为什么用触发器注入：不改生产代码就能在「仓库自己的连接、自己的事务」里造一次真实的
 * SQLite 约束错误（`RAISE(ABORT)` / 静默 `RAISE(IGNORE)`），测到的就是线上会走的那段 `catch`。
 *
 * 判据（每条都一起看）：异常类型与 resId；回滚后逐表行数；恢复前埋的 canary 行**内容**；
 * 恢复前整库导出的 payload 一字未变；以及失败路径上的临时库清理。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RestoreFailureInjectionTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val stamp = "2026-12-24T00:00:00Z"

    @Test
    fun `主库写回中途被 SQLite 触发器中止时必须整体回滚`() {
        withDb("restore-inject-write-abort.db") { db ->
            val raw = db.openHelper.writableDatabase
            insertCanary(db, "备份里的标题")
            insertWeight(db, "w-keep", 70.5)
            val backup = BackupEngine.export(raw, stamp).payload
            // 恢复前把库改成与备份不同：回滚必须回到「本次恢复前」，而不是停在「备份里的值」
            raw.execSQL("UPDATE `kb_entries` SET `title` = '恢复前标题' WHERE `id` = ?", arrayOf(CANARY_ID))
            raw.execSQL("UPDATE `weight_logs` SET `weight_kg` = 61.5 WHERE `id` = ?", arrayOf("w-keep"))
            val before = BackupEngine.export(raw, stamp).payload
            val beforeCounts = counts(db)
            raw.execSQL(
                "CREATE TRIGGER `inject_write_fail` BEFORE INSERT ON `kb_entries` " +
                    "BEGIN SELECT RAISE(ABORT, 'inject: write failed'); END",
            )

            val error = runCatching {
                BackupEngine.restore(ctx, raw, backup, BackupEngine.RestoreMode.FULL_ROLLBACK)
            }.exceptionOrNull()

            assertTrue("写回失败必须抛 BackupException，实际：$error", error is BackupEngine.BackupException)
            val be = error as BackupEngine.BackupException
            assertEquals("必须给用户「恢复写入失败」的 resId", R.string.backup_err_engine_write_failed, be.resId)
            assertNotNull("原始 SQLite 异常必须保留在 cause", be.cause)
            assertEquals("回滚后逐表行数必须与恢复前一致", beforeCounts, counts(db))
            assertEquals("恢复前改过的 canary 标题必须原样保留", "恢复前标题", titleOf(db, CANARY_ID))
            assertEquals("恢复前体重值必须原样保留", 61.5, weightOf(db, "w-keep"), 0.0)
            assertEquals("恢复前整库导出必须一字未变", before, BackupEngine.export(raw, stamp).payload)
            assertEquals("失败路径也必须清理临时库", 0, tmpFiles().size)
        }
    }

    /**
     * 触发 `writeRestoredTables` 里「写回后与迁移结果不一致」的 `check`：
     * `RAISE(IGNORE)` 让 INSERT 静默丢行（不抛异常），只有逐表摘要自证能发现这次恢复其实丢了数据。
     */
    @Test
    fun `写回后的逐表自证发现行被静默丢弃时必须回滚`() {
        withDb("restore-inject-selfcheck.db") { db ->
            val raw = db.openHelper.writableDatabase
            insertCanary(db, "备份里的标题")
            insertWeight(db, "w-keep", 70.5)
            val backup = BackupEngine.export(raw, stamp).payload
            raw.execSQL("UPDATE `weight_logs` SET `weight_kg` = 61.5 WHERE `id` = ?", arrayOf("w-keep"))
            val before = BackupEngine.export(raw, stamp).payload
            val beforeCounts = counts(db)
            raw.execSQL(
                "CREATE TRIGGER `inject_skip_weight` BEFORE INSERT ON `weight_logs` " +
                    "BEGIN SELECT RAISE(IGNORE); END",
            )

            val error = runCatching {
                BackupEngine.restore(ctx, raw, backup, BackupEngine.RestoreMode.FULL_ROLLBACK)
            }.exceptionOrNull()

            val be = error as? BackupEngine.BackupException
            assertNotNull("自证失败必须被包装成 BackupException 抛出，实际：$error", be)
            assertEquals(R.string.backup_err_engine_write_failed, be!!.resId)
            assertTrue(
                "自证信息必须保留在 cause 里，实际：${be.cause?.message}",
                be.cause?.message.orEmpty().contains("写回后与迁移结果不一致"),
            )
            assertEquals("回滚后逐表行数必须与恢复前一致", beforeCounts, counts(db))
            assertEquals("恢复前体重值必须原样保留", 61.5, weightOf(db, "w-keep"), 0.0)
            assertEquals("恢复前整库导出必须一字未变", before, BackupEngine.export(raw, stamp).payload)
            assertEquals("失败路径也必须清理临时库", 0, tmpFiles().size)
        }
    }

    @Test
    fun `备份行夹带未知列时在临时库写入阶段失败并保留可诊断的 cause`() {
        withDb("restore-inject-unknown-column.db") { db ->
            val raw = db.openHelper.writableDatabase
            insertCanary(db, "原始标题")
            val backup = BackupEngine.export(raw, stamp).payload
            val before = BackupEngine.export(raw, stamp).payload
            val beforeCounts = counts(db)
            val payload = JSONObject(backup).apply {
                getJSONObject("tables").getJSONArray("kb_entries").getJSONObject(0)
                    .put("injected_column", "x")
            }.toString()

            val error = runCatching {
                BackupEngine.restore(ctx, raw, payload, BackupEngine.RestoreMode.FULL_ROLLBACK)
            }.exceptionOrNull()

            val be = error as? BackupEngine.BackupException
            assertNotNull("必须抛 BackupException，实际：$error", be)
            assertEquals(
                "外层统一改写为用户可读的「恢复写入失败」",
                R.string.backup_err_engine_write_failed,
                be!!.resId,
            )
            val inner = be.cause as? BackupEngine.BackupException
            assertNotNull("内层「未知列」可诊断异常不得丢，实际：${be.cause}", inner)
            assertEquals(R.string.backup_err_engine_unknown_column, inner!!.resId)
            assertEquals("数据阶段失败发生在主库写入之前：逐表行数不变", beforeCounts, counts(db))
            assertEquals("原始标题", titleOf(db, CANARY_ID))
            assertEquals("主库内容一字未变", before, BackupEngine.export(raw, stamp).payload)
            assertEquals("失败路径也必须清理临时库", 0, tmpFiles().size)
        }
    }

    @Test
    fun `备份数值列收到非数值时失败并保留数据类型不符的 cause`() {
        withDb("restore-inject-bad-number.db") { db ->
            val raw = db.openHelper.writableDatabase
            insertWeight(db, "w-keep", 70.5)
            val backup = BackupEngine.export(raw, stamp).payload
            val before = BackupEngine.export(raw, stamp).payload
            val payload = JSONObject(backup).apply {
                getJSONObject("tables").getJSONArray("weight_logs").getJSONObject(0)
                    .put("weight_kg", "不是数值")
            }.toString()

            val error = runCatching {
                BackupEngine.restore(ctx, raw, payload, BackupEngine.RestoreMode.FULL_ROLLBACK)
            }.exceptionOrNull()

            val be = error as? BackupEngine.BackupException
            assertNotNull("必须抛 BackupException，实际：$error", be)
            assertEquals(R.string.backup_err_engine_write_failed, be!!.resId)
            val inner = be.cause as? BackupEngine.BackupException
            assertNotNull("内层「数据类型不符」可诊断异常不得丢，实际：${be.cause}", inner)
            assertEquals(R.string.backup_err_engine_bad_type, inner!!.resId)
            assertEquals("主库内容一字未变", before, BackupEngine.export(raw, stamp).payload)
            assertEquals("失败路径也必须清理临时库", 0, tmpFiles().size)
        }
    }

    @Test
    fun `表合并模式写回中途失败同样整体回滚`() {
        withDb("restore-inject-merge-abort.db") { db ->
            val raw = db.openHelper.writableDatabase
            insertCanary(db, "备份里的标题")
            insertWeight(db, "w-keep", 70.5)
            val backup = BackupEngine.export(raw, stamp).payload
            raw.execSQL("UPDATE `kb_entries` SET `title` = '恢复前标题' WHERE `id` = ?", arrayOf(CANARY_ID))
            raw.execSQL("UPDATE `weight_logs` SET `weight_kg` = 61.5 WHERE `id` = ?", arrayOf("w-keep"))
            val before = BackupEngine.export(raw, stamp).payload
            val beforeCounts = counts(db)
            raw.execSQL(
                "CREATE TRIGGER `inject_merge_fail` BEFORE INSERT ON `weight_logs` " +
                    "BEGIN SELECT RAISE(ABORT, 'inject: merge write failed'); END",
            )

            val error = runCatching {
                BackupEngine.restore(ctx, raw, backup, BackupEngine.RestoreMode.MERGE_TABLES)
            }.exceptionOrNull()

            val be = error as? BackupEngine.BackupException
            assertNotNull("合并模式写回失败必须抛 BackupException，实际：$error", be)
            assertEquals(R.string.backup_err_engine_write_failed, be!!.resId)
            assertEquals("先写入的其他表必须跟着回滚：逐表行数不变", beforeCounts, counts(db))
            assertEquals("已写入的 kb_entries 必须回滚为恢复前的标题", "恢复前标题", titleOf(db, CANARY_ID))
            assertEquals("恢复前体重值必须原样保留", 61.5, weightOf(db, "w-keep"), 0.0)
            assertEquals("恢复前整库导出必须一字未变", before, BackupEngine.export(raw, stamp).payload)
            assertEquals("失败路径也必须清理临时库", 0, tmpFiles().size)
        }
    }

    // ---------------- 测试基建 ----------------

    private fun withDb(name: String, body: (AppDatabase) -> Unit) {
        ctx.deleteDatabase(name)
        val db = Room.databaseBuilder(ctx, AppDatabase::class.java, name)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            db.openHelper.writableDatabase
            body(db)
        } finally {
            db.close()
        }
    }

    private fun insertCanary(db: AppDatabase, title: String) {
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO `kb_entries` (`id`,`category`,`title`,`summary`,`severity_level`," +
                "`applicable_scene`,`source_name`,`source_url`,`source_tier`,`adapted_at`," +
                "`review_due`,`version`,`payload`,`search_text`,`user_note`) " +
                "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            arrayOf(
                CANARY_ID, "interaction", title, "注入用 canary 行", "low",
                "", "", "", "USR", "2026-01-01",
                "9999-12-31", 1, """{"content":"canary"}""", "canary search", null,
            ),
        )
    }

    private fun insertWeight(db: AppDatabase, id: String, kg: Double) {
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO `weight_logs` (`id`,`date`,`recorded_at`,`backfill`,`weight_kg`,`notes`) " +
                "VALUES (?,?,?,?,?,?)",
            arrayOf(id, "2026-12-01", stamp, 0, kg, null),
        )
    }

    private fun counts(db: AppDatabase): Map<String, Int> {
        val raw = db.openHelper.writableDatabase
        return BackupEngine.tableNames(raw).associateWith { table ->
            raw.query("SELECT COUNT(*) FROM `$table`").use { c ->
                c.moveToFirst()
                c.getInt(0)
            }
        }
    }

    private fun titleOf(db: AppDatabase, id: String): String =
        db.openHelper.readableDatabase
            .query("SELECT `title` FROM `kb_entries` WHERE `id` = ?", arrayOf(id))
            .use { c -> c.moveToFirst(); c.getString(0) }

    private fun weightOf(db: AppDatabase, id: String): Double =
        db.openHelper.readableDatabase
            .query("SELECT `weight_kg` FROM `weight_logs` WHERE `id` = ?", arrayOf(id))
            .use { c -> c.moveToFirst(); c.getDouble(0) }

    private fun tmpFiles(): List<String> =
        (ctx.getDatabasePath("ashkb-restore-tmp-probe").parentFile?.list() ?: emptyArray())
            .filter { it.startsWith("ashkb-restore-tmp-") }

    private companion object {
        const val CANARY_ID = "usr-canary-0001"
    }
}
