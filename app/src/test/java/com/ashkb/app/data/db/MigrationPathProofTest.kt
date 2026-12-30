package com.ashkb.app.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.ashkb.app.domain.KbSearch
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 迁移路径的证明集，三件事：
 *
 * 1. 历史 schema 文件（4.json … 16.json）足以驱动真实升级链：
 *    以每个历史版本建库 → 跑真实 ALL_MIGRATIONS → Room 再按 21.json 校验结构。
 * 2. v8 → v9 的 search_text 回填是**有内容语义的**，不只是加一列：
 *    先在 v8 库里写一行真实数据，升级后该行 search_text 必须等于
 *    `KbSearch.searchText(title, summary, payload)`（title \n summary \n payload）。
 * 3. 回填 SQL 一旦被删掉，本测试立刻变红（源码守卫）——
 *    这条是「改坏必红」的那一半：上一条证明它现在对，这一条保证它以后错不了。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MigrationPathProofTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    private fun dbPath(name: String): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getDatabasePath(name).absolutePath

    private fun upgradeFrom(startVersion: Int) {
        val name = dbPath("backfill-proof-$startVersion.db")
        helper.createDatabase(name, startVersion).close()
        helper.runMigrationsAndValidate(
            name,
            ASHKB_DB_VERSION,
            true,
            *AppDatabase.ALL_MIGRATIONS,
        ).close()
    }

    @Test fun `upgrade from v4`() = upgradeFrom(4)
    @Test fun `upgrade from v5`() = upgradeFrom(5)
    @Test fun `upgrade from v6`() = upgradeFrom(6)
    @Test fun `upgrade from v7`() = upgradeFrom(7)
    @Test fun `upgrade from v8`() = upgradeFrom(8)
    @Test fun `upgrade from v9`() = upgradeFrom(9)
    @Test fun `upgrade from v10`() = upgradeFrom(10)
    @Test fun `upgrade from v11`() = upgradeFrom(11)
    @Test fun `upgrade from v12`() = upgradeFrom(12)
    @Test fun `upgrade from v13`() = upgradeFrom(13)
    @Test fun `upgrade from v14`() = upgradeFrom(14)
    @Test fun `upgrade from v15`() = upgradeFrom(15)
    @Test fun `upgrade from v16`() = upgradeFrom(16)
    @Test fun `upgrade from v17`() = upgradeFrom(17)
    @Test fun `upgrade from v18`() = upgradeFrom(18)
    @Test fun `upgrade from v19`() = upgradeFrom(19)
    @Test fun `upgrade from v20`() = upgradeFrom(20)

    /**
     * v1.3.17（P2-26）：`MIGRATION_7_8` 的临床分期回填不是「空库跑通」就算——
     * v7 时代已有 active / flare / unknown 三种行，升级后 active 必须变 controlled，
     * 其余两种原样保留。删掉或写错 UPDATE 时本测试必红。
     */
    @Test
    fun `upgrade from v7 remaps disease stage rows with data`() {
        val name = dbPath("stage-proof-7.db")
        helper.createDatabase(name, 7).use { db ->
            for ((id, stage) in listOf(1 to "active", 2 to "flare", 3 to "unknown")) {
                db.execSQL(
                    "INSERT INTO `profile` (`id`,`display_name`,`diagnosis`,`hla_b27`,`disease_stage`," +
                        "`ui_mode`,`created_at`,`updated_at`) VALUES ($id,'n$id','d$id','','$stage'," +
                        "'normal','2024-01-01T00:00:00','2024-01-01T00:00:00')",
                )
            }
        }
        helper.runMigrationsAndValidate(
            name,
            ASHKB_DB_VERSION,
            true,
            *AppDatabase.ALL_MIGRATIONS,
        ).use { db ->
            db.query("SELECT `id`,`disease_stage` FROM `profile` ORDER BY `id`").use { c ->
                val stages = mutableListOf<String>()
                while (c.moveToNext()) stages += c.getString(1)
                assertEquals("三行 v7 数据都应保留", 3, stages.size)
                assertEquals("active 应升级为 controlled", "controlled", stages[0])
                assertEquals("flare 应原样保留", "flare", stages[1])
                assertEquals("unknown 应原样保留", "unknown", stages[2])
            }
        }
    }

    /**
     * 行为面：v8 时代就存在的行，升级后必须被回填成与 KbSearch.searchText 完全相同的字符串。
     * 若 MIGRATION_8_9 只 ADD COLUMN 而不 UPDATE，这里会读到 null 而失败。
     */
    @Test
    fun `upgrade from v8 backfills search_text for pre-existing rows`() {
        val name = dbPath("backfill-content-8.db")
        val id = "itx-legacy-row"
        val title = "旧条目标题"
        val summary = "旧条目摘要"
        val payload = "{\"content\":\"旧正文\"}"

        helper.createDatabase(name, 8).use { db ->
            db.execSQL(
                "INSERT INTO `kb_entries` (`id`,`category`,`title`,`summary`,`severity_level`," +
                    "`applicable_scene`,`source_name`,`source_url`,`source_tier`,`adapted_at`," +
                    "`review_due`,`version`,`payload`) VALUES (?,?,?,?,'high','','种子来源','','S1'," +
                    "'2024-01-01','2025-01-01',1,?)",
                arrayOf(id, "interaction", title, summary, payload),
            )
        }

        helper.runMigrationsAndValidate(
            name,
            ASHKB_DB_VERSION,
            true,
            *AppDatabase.ALL_MIGRATIONS,
        ).use { db ->
            db.query("SELECT `search_text` FROM `kb_entries` WHERE `id` = ?", arrayOf(id)).use { c ->
                assertTrue("迁移后应仍能查到 v8 时代写入的行", c.moveToFirst())
                assertEquals(
                    "search_text 必须等于 KbSearch.searchText(title, summary, payload)",
                    KbSearch.searchText(title, summary, payload),
                    c.getString(0),
                )
            }
        }
    }

    /**
     * 源码守卫：MIGRATION_8_9 里那段回填 SQL 是承重的。
     * 删掉 `UPDATE kb_entries SET search_text = ...` 或改掉拼接表达式，本测试即失败。
     */
    @Test
    fun `MIGRATION_8_9 still backfills search_text`() {
        val source = listOf(
            File("src/main/java/com/ashkb/app/data/db/AppDatabase.kt"),
            File("app/src/main/java/com/ashkb/app/data/db/AppDatabase.kt"),
        ).firstOrNull { it.isFile }
            ?: throw AssertionError("找不到 AppDatabase.kt（工作目录=${File(".").absolutePath}）")

        val text = source.readText()
        val start = text.indexOf("MIGRATION_8_9")
        val end = text.indexOf("MIGRATION_9_10")
        assertTrue("AppDatabase.kt 里找不到 MIGRATION_8_9", start >= 0)
        assertTrue("MIGRATION_9_10 应出现在 MIGRATION_8_9 之后", end > start)

        val body = text.substring(start, end).replace(Regex("\\s+"), "")
        assertTrue(
            "MIGRATION_8_9 必须新增 search_text 列",
            body.contains("ADDCOLUMN`search_text`TEXT"),
        )
        assertTrue(
            "MIGRATION_8_9 必须回填 search_text —— 删掉这段 SQL 本测试即失败",
            body.contains("UPDATE`kb_entries`SET`search_text`="),
        )
        assertTrue(
            "回填表达式必须与 KbSearch.searchText 同构：title || char(10) || summary || char(10) || payload",
            body.contains("`title`||char(10)||`summary`||char(10)||`payload`"),
        )
    }

    /**
     * v1.3.3（审查 A2）：21→22 的 start_date 回填是有内容语义的迁移，不只是加列。
     * 存量补剂行（v21 还没有 start_date 列）升级后必须等于 created_at 的前 10 位（YYYY-MM-DD），
     * 同时 frequency 规整为 DAILY、建出 planned_supplement_slots；少了任何一步，补剂排期就失锚。
     */
    @Test
    fun `upgrade from v21 backfills supplements start_date and normalizes frequency`() {
        val name = dbPath("backfill-supplements-21.db")
        helper.createDatabase(name, 21).use { db ->
            insertSupplementV21(db, "sup-lower", "daily", "2026-01-02T03:04:05.000")
            insertSupplementV21(db, "sup-upper", "DAILY", "2025-12-01T08:00:00.000")
        }

        helper.runMigrationsAndValidate(name, ASHKB_DB_VERSION, true, *AppDatabase.ALL_MIGRATIONS).use { db ->
            db.query("SELECT `id`,`frequency`,`start_date` FROM `supplements` ORDER BY `id`").use { c ->
                assertTrue("升级后应仍能查到 v21 写入的存量补剂", c.moveToFirst())
                val rows = mutableMapOf<String, Pair<String, String>>()
                do {
                    rows[c.getString(0)] = c.getString(1) to c.getString(2)
                } while (c.moveToNext())
                assertEquals("两行存量补剂都应保留", setOf("sup-lower", "sup-upper"), rows.keys)
                assertEquals("小写 daily 必须规整为 DAILY", "DAILY" to "2026-01-02", rows["sup-lower"])
                assertEquals("已是 DAILY 的保持，start_date 同样由 created_at 回填",
                    "DAILY" to "2025-12-01", rows["sup-upper"])
            }
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='planned_supplement_slots'").use { c ->
                assertTrue("21→22 必须建出 planned_supplement_slots 表", c.moveToFirst())
            }
        }
    }

    /**
     * 源码守卫：MIGRATION_21_22 的 start_date 回填与 frequency 规整是承重的，
     * 且 v1.3.5 起抽成 [AppDatabase.backfillSupplementSchedule] 供恢复链路共用（B1 / T19）。
     * 删掉任一段或改掉表达式，本测试即失败。
     */
    @Test
    fun `MIGRATION_21_22 still backfills start_date and normalizes frequency`() {
        val source = listOf(
            File("src/main/java/com/ashkb/app/data/db/AppDatabase.kt"),
            File("app/src/main/java/com/ashkb/app/data/db/AppDatabase.kt"),
        ).firstOrNull { it.isFile }
            ?: throw AssertionError("找不到 AppDatabase.kt（工作目录=${File(".").absolutePath}）")

        val text = source.readText()
        val start = text.indexOf("MIGRATION_21_22")
        assertTrue("AppDatabase.kt 里找不到 MIGRATION_21_22", start >= 0)
        val helperStart = text.indexOf("internal fun backfillSupplementSchedule")
        assertTrue("找不到 backfillSupplementSchedule", helperStart > start)
        val body = text.substring(start, helperStart).replace(Regex("\\s+"), "")
        assertTrue(
            "MIGRATION_21_22 必须新增 start_date 列（NOT NULL DEFAULT ''）",
            body.contains("ADDCOLUMN`start_date`TEXTNOTNULLDEFAULT''"),
        )
        assertTrue(
            "MIGRATION_21_22 必须调用 backfillSupplementSchedule",
            body.contains("backfillSupplementSchedule(db)"),
        )
        val helperBody = text.substring(helperStart).substringBefore("\n        }")
            .replace(Regex("[\\s\"+]"), "")
        assertTrue(
            "回填 SQL 必须回填 start_date = substr(created_at,1,10) WHERE start_date IS NULL OR start_date = ''",
            helperBody.contains("UPDATEsupplementsSETstart_date=substr(created_at,1,10)WHEREstart_dateISNULLORstart_date=''"),
        )
        assertTrue(
            "回填 SQL 必须把 frequency 规整为 DAILY",
            helperBody.contains("UPDATEsupplementsSETfrequency='DAILY'WHEREfrequency='daily'ORfrequencyISNULL"),
        )
    }

    /** v21 时代的 supplements 行：还没有 weekly_weekday/weekly_weekday2/cycle_days/start_date 四列。 */
    private fun insertSupplementV21(
        db: androidx.sqlite.db.SupportSQLiteDatabase, id: String, frequency: String, createdAt: String,
    ) {
        db.execSQL(
            "INSERT INTO `supplements` (`id`,`name`,`category`,`dose`,`frequency`,`prescribed`," +
                "`is_archived`,`created_at`,`updated_at`) VALUES (?,?,?,?,?,?,?,?,?)",
            arrayOf(id, "维生素 D", "vitamin", "1 粒/日", frequency, 0, 0, createdAt, createdAt),
        )
    }
}
