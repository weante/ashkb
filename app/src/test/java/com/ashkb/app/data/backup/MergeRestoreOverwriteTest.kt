package com.ashkb.app.data.backup

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ashkb.app.data.db.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v1.3.13（P1-6）：`MERGE_TABLES` 的承诺是「备份里包含的表整表覆盖，其余表保持现状」。
 *
 * 旧实现只 `INSERT OR REPLACE`、不清表：本地在备份之后新增的行会残留，于是写回后的整表摘要
 * 比对必然失败 → 整个恢复回滚。这里先在本地库插入一行「导出后新增」的数据，再跑 MERGE 恢复：
 * 必须成功，且该表内容与备份时逐行一致（本地多出的行被清掉）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MergeRestoreOverwriteTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val stamp = "2026-11-19T00:00:00Z"

    @Test
    fun `MERGE 恢复在本地表多出行时仍成功且该表与备份完全一致`() {
        val db = Room.databaseBuilder(ctx, AppDatabase::class.java, "merge-overwrite.db")
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            db.openHelper.writableDatabase
            val raw = db.openHelper.writableDatabase
            insertKb(raw, CANARY_ID, "备份里的标题")
            val payload = BackupEngine.export(raw, stamp).payload
            val backupRows = kbCount(raw)

            // 导出之后本地又加了一行（例如刚收到的新知识条目）
            insertKb(raw, EXTRA_ID, "导出后本地新增的行")
            assertEquals("前置：本地比备份多一行", backupRows + 1, kbCount(raw))

            val result = BackupEngine.restore(ctx, raw, payload, BackupEngine.RestoreMode.MERGE_TABLES)

            assertTrue("MERGE 必须成功（rowsOk = true），不再因整表摘要失配而回滚", result.rowsOk)
            assertTrue("MERGE 必须成功（shaOk = true）", result.shaOk)
            assertEquals("备份里包含的表被整表覆盖：行数回到备份时", backupRows, kbCount(raw))
            assertEquals("备份里的行原样写回", "备份里的标题", titleOf(raw, CANARY_ID))
            assertFalse("本地多出的行必须被清掉", exists(raw, EXTRA_ID))
        } finally {
            db.close()
        }
    }

    private fun insertKb(db: SupportSQLiteDatabase, id: String, title: String) {
        db.execSQL(
            "INSERT INTO `kb_entries` (`id`,`category`,`title`,`summary`,`severity_level`," +
                "`applicable_scene`,`source_name`,`source_url`,`source_tier`,`adapted_at`," +
                "`review_due`,`version`,`payload`,`search_text`,`user_note`) " +
                "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            arrayOf(
                id, "interaction", title, "注入用 canary 行", "low",
                "", "", "", "USR", "2026-01-01",
                "9999-12-31", 1, """{"content":"canary"}""", "canary search", null,
            ),
        )
    }

    private fun kbCount(db: SupportSQLiteDatabase): Int =
        db.query("SELECT COUNT(*) FROM `kb_entries`").use { c ->
            c.moveToFirst()
            c.getInt(0)
        }

    private fun exists(db: SupportSQLiteDatabase, id: String): Boolean =
        db.query("SELECT 1 FROM `kb_entries` WHERE `id` = ?", arrayOf(id)).use { c -> c.moveToFirst() }

    private fun titleOf(db: SupportSQLiteDatabase, id: String): String =
        db.query("SELECT `title` FROM `kb_entries` WHERE `id` = ?", arrayOf(id)).use { c ->
            c.moveToFirst()
            c.getString(0)
        }

    private companion object {
        const val CANARY_ID = "usr-canary-0001"
        const val EXTRA_ID = "usr-local-extra-0001"
    }
}
