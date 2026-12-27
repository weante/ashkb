package com.ashkb.app.data.backup

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.db.ASHKB_DB_VERSION
import org.json.JSONObject
import java.io.Closeable
import java.util.UUID

/**
 * v1.3.5（审查 B1 / T19）：恢复用的临时库——按备份声明的 schema 版本建库，
 * 跑与老用户升级**同一条** [AppDatabase.ALL_MIGRATIONS] 链升到当前版本，再由调用方写回主库。
 *
 * 为什么要有这一步：此前 `BackupEngine.restore` 直接在当前版本主库上按列名 INSERT，
 * 每加一条带数据回填的迁移（v7→v8 active→controlled、v8→v9 search_text、
 * v21→v22 supplements.start_date / frequency）就必须在恢复路径里手工抄一遍同样的 SQL。
 * A1（补剂 start_date 漏回填）正是这条手工抄写链路漏了一环。现在恢复与升级共用迁移链，
 * 新增回填迁移时**只改 AppDatabase 一处**。
 *
 * 历史 schema 从 `app/schemas/com.ashkb.app.data.db.AppDatabase/<version>.json` 读取
 * （构建时挂进 main assets，见 `app/build.gradle.kts`），与 `MigrationTestHelper` 用的是同一份资产。
 */
internal class RestoreTempDatabase private constructor(
    val db: SupportSQLiteDatabase,
    private val helper: SupportSQLiteOpenHelper,
    private val fileBase: String,
    private val context: Context,
) : Closeable {

    override fun close() {
        runCatching { helper.close() }
        // 清理主库文件与 WAL/SHM 伴生文件；恢复路径上清理失败不得盖掉真正的失败原因
        listOf("", "-wal", "-shm").forEach { suffix ->
            runCatching { context.getDatabasePath(fileBase + suffix).delete() }
        }
    }

    companion object {
        /** 仓库最早导出的 schema 版本；更早的备份按 v4 建库（缺列留 NULL），再走 4→当前迁移链。 */
        const val OLDEST_AVAILABLE_SCHEMA = 4

        private const val SCHEMA_ASSET_DIR = "com.ashkb.app.data.db.AppDatabase"

        /** 临时库文件名前缀（v1.3.13 P2-1：冷启动清扫只认这个前缀）。 */
        const val TEMP_PREFIX = "ashkb-restore-tmp-"

        /**
         * 按 [schemaVersion] 的导出 schema 建一个临时库，`user_version` 也就是该版本。
         * 调用方写库并校验通过后调用 [migrateToCurrent]，最后 [Closeable.close] 清理。
         */
        fun open(context: Context, schemaVersion: Int): RestoreTempDatabase {
            val effective = schemaVersion.coerceAtLeast(OLDEST_AVAILABLE_SCHEMA)
            val statements = schemaStatements(context, effective)
            val name = "$TEMP_PREFIX${UUID.randomUUID()}"
            val config = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(effective) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        statements.forEach { db.execSQL(it) }
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
            val helper = FrameworkSQLiteOpenHelperFactory().create(config)
            return try {
                RestoreTempDatabase(helper.writableDatabase, helper, name, context)
            } catch (e: SQLiteException) {
                runCatching { helper.close() }
                listOf("", "-wal", "-shm").forEach { suffix ->
                    runCatching { context.getDatabasePath(name + suffix).delete() }
                }
                throw e
            }
        }

        /**
         * v1.3.13（P2-1）：冷启动清扫——删掉上次进程被杀 / 崩溃残留的**明文**临时库文件。
         *
         * [open] 的失败分支与 [Closeable.close] 都会清理，但进程被系统直接杀掉时两者都来不及跑；
         * 临时库里是解密后的备份明文（整库数据），不能无限期留在 databases/ 目录里。
         * 只删以 [TEMP_PREFIX] 开头的文件（连同 SQLite 的 -wal / -shm / -journal 伴生文件），
         * 不碰主库与其它任何文件。
         */
        fun sweepStale(context: Context): Int {
            val dir = context.getDatabasePath("ashkb.db").parentFile ?: return 0
            val stale = dir.listFiles()?.filter { it.name.startsWith(TEMP_PREFIX) } ?: return 0
            return stale.count { runCatching { it.delete() }.getOrDefault(false) }
        }

        /** 读取导出 schema JSON 里的建表 / 索引 / 初始化 SQL，替换 Room 的 `${TABLE_NAME}` 占位符。 */
        private fun schemaStatements(context: Context, version: Int): List<String> {
            val text = context.assets.open("$SCHEMA_ASSET_DIR/$version.json").use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            }
            val database = JSONObject(text).getJSONObject("database")
            val out = mutableListOf<String>()
            val entities = database.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                out += entity.getString("createSql").replace("\${TABLE_NAME}", table)
                val indices = entity.optJSONArray("indices")
                if (indices != null) {
                    for (j in 0 until indices.length()) {
                        val idx = indices.getJSONObject(j)
                        out += idx.getString("createSql")
                            .replace("\${TABLE_NAME}", table)
                            .replace("\${INDEX_NAME}", idx.getString("name"))
                    }
                }
            }
            val setup = database.optJSONArray("setupQueries")
            if (setup != null) {
                for (i in 0 until setup.length()) out += setup.getString(i)
            }
            return out
        }

        /** 跑从 [fromVersion] 到当前版本的真实迁移链（与老用户升级路径同一批 Migration 对象）。 */
        fun migrateToCurrent(db: SupportSQLiteDatabase, fromVersion: Int) {
            val target = ASHKB_DB_VERSION
            AppDatabase.ALL_MIGRATIONS
                .filter { it.startVersion >= fromVersion && it.endVersion <= target }
                .sortedBy { it.startVersion }
                .forEach { it.migrate(db) }
            // 迁移链之后的当前版本不变量：与 MIGRATION_21_22 共用同一段 SQL，兜住
            // 「全新安装（start_date 默认空串）写出的 v22 备份」在恢复后仍无排期锚点。
            AppDatabase.backfillSupplementSchedule(db)
            db.execSQL("PRAGMA user_version = $target")
        }
    }
}
