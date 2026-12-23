package com.ashkb.app.data.backup

import android.content.Context
import androidx.room.Room
import com.ashkb.app.data.db.ASHKB_DB_VERSION
import com.ashkb.app.data.db.AppDatabase
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v1.3.5（审查 B1 / T19）：恢复路径改走「按备份 schema 建临时库 → 真实 Room 迁移链 → 写回主库」
 * 的端到端证明。验收口径来自工作拆解 T19：用 4.json–21.json 各造一份备份，恢复到当前版本
 * 都成功且摘要一致；同时钉住三条历史迁移的数据回填确实在恢复路径生效（A1 的根因被根除）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RestoreMigrationChainTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val stamp = "2026-12-24T00:00:00Z"

    private fun currentDb(name: String): AppDatabase {
        ctx.deleteDatabase(name)
        return Room.databaseBuilder(ctx, AppDatabase::class.java, name)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
    }

    /** 在指定历史 schema 的临时库上执行 seed，再导出一份真备份（schema_version 与列集都来自那版 schema）。 */
    private fun legacyBackup(version: Int, seed: (androidx.sqlite.db.SupportSQLiteDatabase) -> Unit): String =
        RestoreTempDatabase.open(ctx, version).use { temp ->
            assertEquals("临时库 user_version 应等于备份 schema", version, BackupEngine.schemaVersion(temp.db))
            seed(temp.db)
            BackupEngine.export(temp.db, stamp).payload
        }

    private fun insertProfile(db: androidx.sqlite.db.SupportSQLiteDatabase, stage: String = "controlled") {
        db.execSQL(
            "INSERT INTO `profile` (`id`,`display_name`,`diagnosis`,`hla_b27`,`disease_stage`," +
                "`ui_mode`,`created_at`,`updated_at`) VALUES (?,?,?,?,?,?,?,?)",
            arrayOf(1L, "测试用户", "AS", "阳性", stage, "standard", stamp, stamp),
        )
    }

    @Test
    fun `4 到 21 每版历史 schema 的备份都能经迁移链恢复到当前版本`() {
        for (version in RestoreTempDatabase.OLDEST_AVAILABLE_SCHEMA until ASHKB_DB_VERSION) {
            assertRestoreFromVersion(version)
        }
    }

    private fun assertRestoreFromVersion(version: Int) {
        val main = currentDb("restore-chain-$version.db")
        try {
            val payload = legacyBackup(version) { insertProfile(it) }
            val raw = main.openHelper.writableDatabase
            // 恢复前塞一条当前库脏数据，验证 FULL_ROLLBACK 真的清干净
            raw.execSQL("UPDATE `profile` SET `display_name` = '脏数据' WHERE `id` = 1")
            val result = BackupEngine.restore(ctx, raw, payload, BackupEngine.RestoreMode.FULL_ROLLBACK)

            assertTrue("v$version 备份 rowsOk：${result.rowDetails}", result.rowsOk)
            assertTrue("v$version 备份 shaOk：${result.rowDetails}", result.shaOk)
            assertEquals("v$version 恢复到当前库版本", ASHKB_DB_VERSION, BackupEngine.schemaVersion(raw))
            val name = main.openHelper.readableDatabase.query("SELECT `display_name` FROM `profile` WHERE `id` = 1")
                .use { c -> if (c.moveToFirst()) c.getString(0) else null }
            assertEquals("v$version 备份行必须写回主库", "测试用户", name)
            assertEquals("恢复不得残留临时库文件", 0, tmpFiles().size)
        } finally {
            main.close()
        }
    }

    /** v7→v8 把 disease_stage='active' 归一化成 controlled，这是旧恢复路径手工抄的第一条 SQL。 */
    @Test
    fun `v7 备份的 active 分期经迁移链变成 controlled`() {
        val main = currentDb("restore-chain-v8-normalize.db")
        try {
            val payload = legacyBackup(7) { insertProfile(it, "active") }
            val result = BackupEngine.restore(ctx, main.openHelper.writableDatabase, payload,
                BackupEngine.RestoreMode.FULL_ROLLBACK)
            assertTrue(result.rowsOk)

            val stage = main.openHelper.readableDatabase.query("SELECT `disease_stage` FROM `profile` WHERE `id` = 1")
                .use { c -> c.moveToFirst(); c.getString(0) }
            assertEquals("v7→v8 迁移应把 active 并入 controlled", "controlled", stage)
        } finally {
            main.close()
        }
    }

    /** v8→v9 回填 kb_entries.search_text，这是旧恢复路径手工抄的第二条 SQL。 */
    @Test
    fun `v8 备份的知识库条目经迁移链回填 search_text`() {
        val main = currentDb("restore-chain-v9-search.db")
        try {
            val payload = legacyBackup(8) { db ->
                db.execSQL(
                    "INSERT INTO `kb_entries` (`id`,`category`,`title`,`summary`,`severity_level`," +
                        "`applicable_scene`,`source_name`,`source_url`,`source_tier`,`adapted_at`," +
                        "`review_due`,`version`,`payload`) VALUES (?,?,?,?,'high','','种子来源','','S1'," +
                        "'2024-01-01','2025-01-01',1,?)",
                    arrayOf("itx-legacy", "interaction", "旧条目标题", "旧条目摘要", """{"content":"正文"}"""),
                )
            }
            val result = BackupEngine.restore(ctx, main.openHelper.writableDatabase, payload,
                BackupEngine.RestoreMode.FULL_ROLLBACK)
            assertTrue(result.rowsOk)

            val search = main.openHelper.readableDatabase
                .query("SELECT `search_text` FROM `kb_entries` WHERE `id` = ?", arrayOf("itx-legacy"))
                .use { c -> c.moveToFirst(); c.getString(0) }
            assertEquals("v8→v9 迁移应回填 search_text", "旧条目标题\n旧条目摘要\n{\"content\":\"正文\"}", search)
        } finally {
            main.close()
        }
    }

    /** v21→v22 回填 supplements.start_date 与 frequency，A1 的直接根因。 */
    @Test
    fun `v21 补剂备份经迁移链回填 start_date 并规整 frequency`() {
        val main = currentDb("restore-chain-v22-supplements.db")
        try {
            val payload = v21BackupWithSupplement(ctx, "sup-legacy", "2026-01-02T03:04:05.000")
            val result = BackupEngine.restore(ctx, main.openHelper.writableDatabase, payload,
                BackupEngine.RestoreMode.FULL_ROLLBACK)
            assertTrue(result.rowsOk)

            main.openHelper.readableDatabase
                .query("SELECT `frequency`,`start_date` FROM `supplements` WHERE `id` = ?", arrayOf("sup-legacy"))
                .use { c ->
                    assertTrue(c.moveToFirst())
                    assertEquals("DAILY", c.getString(0))
                    assertEquals("2026-01-02", c.getString(1))
                }
        } finally {
            main.close()
        }
    }

    /** 篡改一份旧备份（v7），整次恢复零写入主库；临时库仍须清理。 */
    @Test
    fun `篡改的历史备份恢复后主库零写入且临时库被清理`() {
        val main = currentDb("restore-chain-tamper.db")
        try {
            val raw = main.openHelper.writableDatabase
            insertProfile(raw, "controlled")
            val before = BackupEngine.export(raw, stamp).payload
            val tampered = JSONObject(legacyBackup(7) { insertProfile(it, "active") }).apply {
                val row = getJSONObject("tables").getJSONArray("profile").getJSONObject(0)
                row.put("display_name", "注入名")
            }.toString()

            val result = BackupEngine.restore(ctx, raw, tampered, BackupEngine.RestoreMode.FULL_ROLLBACK)

            assertFalse("SHA 失配必须判失败", result.rowsOk)
            assertEquals("主库一字未变", before, BackupEngine.export(raw, stamp).payload)
            assertEquals(0, tmpFiles().size)
        } finally {
            main.close()
        }
    }

    private fun tmpFiles(): List<String> =
        (ctx.getDatabasePath("ashkb-restore-tmp-probe").parentFile?.list() ?: emptyArray())
            .filter { it.startsWith("ashkb-restore-tmp-") }

    companion object {
        /** 供 RestoreRollbackTest 复用：一份真实的 v21 补剂备份（无 start_date 列，frequency='daily'）。 */
        fun v21BackupWithSupplement(context: Context, id: String, createdAt: String): String =
            RestoreTempDatabase.open(context, 21).use { temp ->
                temp.db.execSQL(
                    "INSERT INTO `supplements` (`id`,`name`,`category`,`dose`,`frequency`,`prescribed`," +
                        "`is_archived`,`created_at`,`updated_at`) VALUES (?,?,?,?,?,?,?,?,?)",
                    arrayOf(id, "维生素 D", "vitamin", "1 粒/日", "daily", 0, 0, createdAt, createdAt),
                )
                BackupEngine.export(temp.db, "2026-12-24T00:00:00Z").payload
            }
    }
}
