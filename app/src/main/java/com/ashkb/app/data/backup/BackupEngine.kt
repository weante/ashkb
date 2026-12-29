package com.ashkb.app.data.backup

import android.content.Context
import android.database.Cursor
import androidx.annotation.StringRes
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject
import com.ashkb.app.R
import com.ashkb.app.domain.AttachmentPath
import java.security.MessageDigest

/**
 * 备份引擎：全库逐表导出（JSON 行阵列）+ manifest（行数 + 逐表 SHA-256），
 * 恢复走「pre-restore 快照（由调用方先行完成）→ 事务覆盖写入 → 双校验自证」
 * ——协议 §4 备份内容 / §5 checksum 双校验 / §6 恢复五步的实现层。
 *
 * 泛型 cursor 直读：不依赖 Room 实体类，未来加表无需改本引擎（表清单动态发现）。
 */
object BackupEngine {

    /** R2：恢复语义二选一——完整回滚 / 按表合并。 */
    enum class RestoreMode {
        /** 完整回滚：先清空全部用户表（含备份里没有的表），再按备份重建——真正回到备份时点。 */
        FULL_ROLLBACK,
        /** 按表合并：只覆盖备份里包含的表，其余表保持现状（旧行为）。 */
        MERGE_TABLES,
    }

    /**
     * v1.2.5 文案资源化：中文 [msg] 原样保留（日志 / 无资源时的回落）；
     * data 层没有 Context，[resId] / [resArgs] 由 UI 侧解析成当前语言（见 BackupViewModel.errText）。
     * [resArgs] 里若含 `List<*>`，UI 侧会用本地化的枚举分隔符重新拼接。
     */
    class BackupException(
        msg: String,
        cause: Throwable? = null,
        @StringRes val resId: Int = 0,
        val resArgs: List<Any> = emptyList(),
    ) : Exception(msg, cause)

    /**
     * R7：备份 schema 标签直接取 Room DB 版本（PRAGMA user_version），随迁移自动演进——
     * 此前是独立常量（停在 6），Room 升到 7 后未同步，标签失真。
     */
    fun schemaVersion(db: SupportSQLiteDatabase): Int =
        db.query("PRAGMA user_version").use { c -> c.moveToFirst(); c.getInt(0) }

    /** 表清单：用户表（排除 Room 元数据 / 系统表），固定字典序保证备份文件确定性。 */
    fun tableNames(db: SupportSQLiteDatabase): List<String> =
        db.query("SELECT name FROM sqlite_master WHERE type='table' " +
            "AND name NOT LIKE 'sqlite_%' AND name != 'room_master_table' AND name != 'android_metadata' " +
            "ORDER BY name").use { c ->
            buildList {
                while (c.moveToNext()) add(c.getString(0))
            }
        }

    /**
     * R8：恢复表名白名单校验（纯函数）——返回备份 tables 里不在当前库表清单中的表名。
     * 调用方据此整体拒绝恢复：构造恶意备份携带任意表名（含反引号逃逸）写入的攻击面就此封死。
     */
    fun unknownTables(tablesJson: JSONObject, knownTables: Set<String>): List<String> =
        tablesJson.keys().asSequence().filter { it !in knownTables }.sorted().toList()

    /**
     * v1.2.21（独立审查 F1）：列出 `checkup_attachments.file_name` 里**不符合本应用生成形状**的值。
     *
     * 为什么必须在恢复侧拦：`file_name` 会原样落库，之后 `AttachmentRepository.fileOf()` 拿它
     * 拼磁盘路径。一份口令已知的恶意备份只要把某条附件命名成 `../../databases/app.db`，
     * 恢复后「删除附件」就会删掉数据库、「打开附件」就会读到它、「同步附件」就会把它加密上传。
     *
     * 形状校验是纯函数（[AttachmentPath.isValidLocalFileName]），本方法只负责从备份里取出来比对。
     * 返回去重后的前若干个名字，用于错误文案——没有这一层，用户只会看到一句「恢复失败」。
     */
    private fun badAttachmentFileNames(tablesJson: JSONObject): List<String> {
        val rows = tablesJson.optJSONArray("checkup_attachments") ?: return emptyList()
        return buildList {
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val name = row.optString("file_name", "")
                if (!AttachmentPath.isValidLocalFileName(name)) add(name)
            }
        }.distinct().take(MAX_REPORTED_BAD_NAMES)
    }

    /** 错误文案里最多列几个非法文件名（避免一份畸形备份撑爆提示条）。 */
    private const val MAX_REPORTED_BAD_NAMES = 5

    fun sha256Hex(data: ByteArray): String =
        hex(MessageDigest.getInstance("SHA-256").digest(data))

    private fun hex(digest: ByteArray): String = digest.joinToString("") { "%02x".format(it) }

    /**
     * v1.3.11（B8 余量）：整表摘要的流式算法——行按字典序排序后逐行喂给 MessageDigest
     * （行间补一个 '\n'），与旧写法 `sha256Hex(lines.sorted().joinToString("\n").toByteArray())`
     * 逐字节等价，但不再为了取摘要先拼出一份整表大小的 String（ART 上是 UTF-16）和它的
     * UTF-8 字节数组：核验一张大表时那曾是多出来的两份整表副本。
     */
    fun sortedLinesSha256(lines: List<String>): String {
        val md = MessageDigest.getInstance("SHA-256")
        val sorted = lines.sorted()
        for ((i, line) in sorted.withIndex()) {
            if (i > 0) md.update('\n'.code.toByte())
            md.update(line.toByteArray(Charsets.UTF_8))
        }
        return hex(md.digest())
    }

    /**
     * v1.2.10（审查 CRITICAL-2）：**本机恢复文件一次读入的上限**。
     *
     * 为什么不是 WebDAV 那个 6 MiB：两个上限服务的对象不同。
     *  · [WebDavClient.BINARY_RESPONSE_LIMIT]（6 MiB）守的是**服务器响应**——远端那份文件是不是
     *    本应用写的、有没有被换掉，客户端无从预知，所以只能卡在本应用自己导出的正常量级上；
     *  · 本常量守的是**用户在本机文件选择器里挑中的那份**，它按构造就是本应用的导出物
     *    （`ashkb-YYYYMMDD.ashkb`）。维护者已明确否决把 6 MiB 当作本机上限
     *    （User said：「4的本地备份体积上限不能只是6m，太少了」）。
     *
     * 附件**不在**这个数里：`checkup_attachments` 只存 `remote_path` 等元数据，图片本体在
     * 应用私有目录 / WebDAV 上，全库 JSON 导出不含附件字节。所以这个 64 MiB 是「防病态输入」
     * 的兜底，而不是给正常数据划的线——正常全库导出在个位数 MB。
     *
     * 真要大备份：这是**防止把几百 MB 随手读进内存**的守卫，不是产品策略。数值一句话可调。
     */
    /** 1 MiB。与 [WebDavClient.BYTES_PER_MB] 同值同义（两个类各自持有，避免跨对象耦合）。 */
    private const val BYTES_PER_MIB: Long = 1024L * 1024L

    const val PICK_LIMIT_BYTES: Long = 64L * BYTES_PER_MIB

    /** 选中的文件是否在可读入范围内（纯函数，恰好等于上限视为通过）。 */
    fun withinPickLimit(sizeBytes: Long): Boolean = sizeBytes <= PICK_LIMIT_BYTES

    /** MiB 取整，只用于文案；与本文件其它地方一样不引入浮点。 */
    fun sizeMb(bytes: Long): Long = bytes / BYTES_PER_MIB

    private const val READ_BUFFER_BYTES = 8 * 1024

    /**
     * v1.2.10（审查 CRITICAL-2）：**有上限地**读入一个流，超限整体拒绝、绝不返回半份数据。
     *
     * 与 [WebDavClient.readBounded] 的关系：那边守服务器响应、异常类型是 `DavResponseTooLargeException`；
     * 这里守用户在本机选择器里挑中的文件，异常走 [BackupException] 带 `resId`，于是 UI 侧
     * 复用既有的 `errText` 就能把上限数字报给用户。两处都刻意"先看声明长度、再逐块累计"：
     * 前者能在读到第一个字节前就拒绝（省掉一次 64 MiB 的无用搬运），后者兜住
     * `available()` 撒谎的流（网盘、SAF provider 都可能）。
     *
     * 为什么宁可抛异常也不截断：半个备份的 JSON 必然解析失败，还会把"文件坏了"和
     * "超了上限"两种完全不同的排查方向混在一起——与 [WebDavClient] 那条
     * 「半个备份比没有备份更危险」同源。
     *
     * @param displayName 只用于文案（用户要能认出是哪个文件被拒）
     */
    fun readBounded(stream: java.io.InputStream, maxBytes: Long, displayName: String): ByteArray {
        val oversize = { actual: Long ->
            BackupException(
                "文件超过本机读入上限：$displayName $actual > $maxBytes",
                resId = R.string.backup_file_too_large,
                resArgs = listOf(displayName, sizeMb(actual), sizeMb(maxBytes)),
            )
        }
        return stream.use { input ->
            val declared = runCatching { input.available().toLong() }.getOrNull()
            if (declared != null && declared > maxBytes) throw oversize(declared)
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(READ_BUFFER_BYTES)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > maxBytes) throw oversize(out.size().toLong())
            }
            out.toByteArray()
        }
    }

    // ======================= 导出 =======================

    data class ExportResult(val payload: String, val rowTotal: Int, val tableCount: Int)

    fun export(db: SupportSQLiteDatabase, nowIso: String): ExportResult {
        // 读事务：全程读到同一快照，避免导出期间被并发写（打卡 receiver 等）污染
        db.beginTransaction()
        try {
            val tables = tableNames(db)
            val tablesJson = JSONObject()
            val manifest = JSONObject()
            var rowTotal = 0
            for (t in tables) {
                val rows = readTable(db, t)
                val arr = JSONArray()
                for (r in rows) arr.put(r)
                tablesJson.put(t, arr)
                rowTotal += rows.size
                manifest.put(t, JSONObject().apply {
                    put("rows", rows.size)
                    put("sha256", tableSha(rows))
                })
            }
            val payload = JSONObject().apply {
                put("format", "ashkb-full")
                put("schema_version", schemaVersion(db))
                put("exported_at", nowIso)
                put("tables", tablesJson)
                put("manifest", manifest)
            }
            db.setTransactionSuccessful()
            return ExportResult(payload.toString(), rowTotal, tables.size)
        } finally {
            db.endTransaction()
        }
    }

    /**
     * 逐行 JSON：列顺序 = 建表列序（确定性）；值类型保留（INTEGER→long / REAL→double / TEXT→string / NULL→null）。
     *
     * v1.3.5（B1 / T19）：显式按 `PRAGMA table_info` 列清单查询而非 `SELECT *`。
     * 迁移链里大量 `ALTER TABLE ADD COLUMN` 之后，部分 SQLite 实现（含 Robolectric 的语句缓存）
     * 会让先前prepare过的 `SELECT *` 继续返回旧列集；显式列名既避开缓存陈旧，也保持列序确定。
     */
    private fun readTable(db: SupportSQLiteDatabase, table: String): List<JSONObject> {
        val rows = mutableListOf<JSONObject>()
        val cols = columnNamesOf(db, table)
        if (cols.isEmpty()) return rows
        val quoted = cols.joinToString(separator = "`, `", prefix = "`", postfix = "`")
        db.query("SELECT $quoted FROM `$table`").use { c: Cursor ->
            while (c.moveToNext()) {
                val o = JSONObject()
                for (i in 0 until c.columnCount) {
                    if (c.isNull(i)) { o.put(cols[i], JSONObject.NULL); continue }
                    when (c.getType(i)) {
                        Cursor.FIELD_TYPE_INTEGER -> o.put(cols[i], c.getLong(i))
                        Cursor.FIELD_TYPE_FLOAT -> o.put(cols[i], c.getDouble(i))
                        Cursor.FIELD_TYPE_BLOB -> o.put(cols[i],
                            java.util.Base64.getEncoder().encodeToString(c.getBlob(i)))
                        else -> o.put(cols[i], c.getString(i))
                    }
                }
                rows.add(o)
            }
        }
        return rows
    }

    /** 行序无关的表摘要：每行 JSON 串按字典序排序后拼接取 SHA-256（协议 §5 逐表排序序列化）。 */
    private fun tableSha(rows: List<JSONObject>): String =
        sortedLinesSha256(rows.map { it.toString() })

    // ======================= 恢复 =======================

    /** 单条校验差异的资源化形式（[args] 同 [BackupException.resArgs] 约定）。 */
    data class RowIssue(@StringRes val resId: Int, val args: List<Any>) {
        /**
         * 当前语言文案。参数最多 3 个（见 `strings_backup.xml` 的 `backup_verify_*`）：data 层拿不到
         * Context，故在此按元数显式分派，避免 vararg 展开数组的额外拷贝（detekt SpreadOperator）。
         */
        fun text(context: Context): String = when (args.size) {
            0 -> context.getString(resId)
            1 -> context.getString(resId, args[0])
            2 -> context.getString(resId, args[0], args[1])
            else -> context.getString(resId, args[0], args[1], args[2])
        }
    }

    data class VerifyResult(
        val rowsOk: Boolean, val shaOk: Boolean,
        val rowDetails: List<String>, val totalRows: Int,
        val rowIssues: List<RowIssue> = emptyList(),
    )

    /**
     * 恢复：**临时库 + Room 迁移链 + 原子写回**（v1.3.5 / 审查 B1 / T19）。
     *
     * 调用方必须在调用前完成 pre-restore 快照（协议 §6 退路）。流程：
     *  1. 入参预检（format / schema_version / 表名白名单 / 附件文件名形状）——拒绝时主库零写入；
     *  2. 按备份声明的 schema 版本从导出 schema 建临时库，写入备份行，
     *     在主库之外做行数 + SHA-256 双校验（审查 P2：失败直接返回，主库零写入）；
     *  3. 在临时库上跑 [AppDatabase.ALL_MIGRATIONS] 与老用户升级**同一条**迁移链到当前版本；
     *  4. 主库事务内清空并写回迁移后的行，再逐表比对摘要自证写回无失真，最后提交。
     *
     * 为什么校验必须留在迁移**之前**：manifest 的 SHA-256 是备份原文的行摘要，而迁移本就会
     * 有意识地改值（v7→v8 active→controlled、v8→v9 search_text、v21→v22 start_date/frequency）。
     * 先按备份原文验真，再让迁移链产生当前版本口径——既保留篡改检测，又根除「每加一条回填
     * 迁移就要在恢复路径手工抄一遍 SQL」的漏项（A1 的根因）。
     *
     * R2：mode=FULL_ROLLBACK 时先清空全部用户表（含备份里没有的表）再重建，
     * 真正回到备份时点；MERGE_TABLES 只覆盖备份里包含的表（备份里没有的表保留现状）。
     */
    fun restore(
        context: Context,
        db: SupportSQLiteDatabase,
        payload: String,
        mode: RestoreMode = RestoreMode.MERGE_TABLES,
    ): VerifyResult = restore(context, db, JSONObject(payload), mode)

    /**
     * v1.3.15（P2-3）：调用方已解析出 `root` 时直接复用，不再把同一份最长 64 MiB 的明文字符串
     * 重新装进第二棵完整 DOM 树。`decryptAndSelfCheck` 的自校验本来就已经解析过一次，
     * 旧实现校验完丢掉、恢复时再解析一次，峰值堆因此多背了一整棵树。
     */
    fun restore(
        context: Context,
        db: SupportSQLiteDatabase,
        root: JSONObject,
        mode: RestoreMode = RestoreMode.MERGE_TABLES,
    ): VerifyResult {
        val checked = preflightRestore(root, db)
        val schema = checked.optInt("schema_version")
        val tables = checked.getJSONObject("tables")
        return try {
            RestoreTempDatabase.open(context, schema).use { temp ->
                val result = temp.db.beginRestoreTransaction {
                    val names = tables.keys().asSequence().toList()
                    for (t in names) insertTable(temp.db, t, tables.getJSONArray(t))
                    // 针对备份原文的双校验：任一表行数 / SHA 不匹配即不提交，临时库作废，主库零写入
                    verifyAgainst(temp.db, checked.getJSONObject("manifest"), tables)
                }
                if (!result.rowsOk) return@use result

                // 与老用户升级完全同一条迁移链（v1.3.5 / B1）：新增回填迁移无需再改恢复代码
                RestoreTempDatabase.migrateToCurrent(temp.db, schema)
                writeRestoredTables(db, temp.db, tables, mode)
                result
            }
        } catch (e: Exception) {
            // v1.2.11（R5 残留）：**不再把 `e.message` 拼进用户文案**。
            // 此前 `resArgs = listOf(e.message.orEmpty())` 让这条自带 resId 的异常绕过了
            // `BackupViewModel.errText` 的降级处理（resId != 0 时直接 `text(resId, args)`），
            // 于是 `java.io.FileNotFoundException: /data/user/0/...` 这类原始文本原样糊到提示条上：
            // 英文类名 + 绝对私有路径，对用户零信息量，还像是应用坏了。
            // 现在用户看到的是「失败 + 已回滚」这句真正要紧的信息，原始异常与完整堆栈经 `cause`
            // 交给 `BackupRepository.restore` 的 `CrashLogger.recordNonFatal` 落盘供排查。
            throw BackupException(
                "恢复写入失败：${e.message}", e,
                resId = R.string.backup_err_engine_write_failed)
        }
    }

    /** 事务开始前的全部拒绝条件（任一不满足即零写入）。 */
    private fun preflightRestore(root: JSONObject, db: SupportSQLiteDatabase): JSONObject {
        val schema = root.optInt("schema_version", 0)
        if (schema <= 0) failRestore("备份缺少 schema_version", R.string.backup_err_engine_no_schema)
        val current = schemaVersion(db)
        if (schema > current) failRestore(
            "备份来自更高版本（schema $schema > 当前 $current），请先升级 APP",
            resId = R.string.backup_err_engine_schema_newer, resArgs = listOf(schema, current))
        val expectedFormat = root.optString("format")
        if (expectedFormat != "ashkb-full") failRestore(
            "备份格式不正确：$expectedFormat",
            resId = R.string.backup_err_engine_bad_format, resArgs = listOf(expectedFormat))

        val tables = root.getJSONObject("tables")
        // R8：表名白名单——备份里的每个表必须存在于当前库（sqlite_master 动态发现），
        // 任一未知表名即整体拒绝（事务开始前校验，保证拒绝时零写入）
        val unknown = unknownTables(tables, tableNames(db).toHashSet())
        if (unknown.isNotEmpty()) failRestore(
            "备份包含当前数据库不存在的表，已整体拒绝：${unknown.joinToString("、")}",
            resId = R.string.backup_err_engine_unknown_tables, resArgs = listOf(unknown))
        // v1.2.21（独立审查 F1）：附件文件名的形状预检——与上面的表名白名单同一位置、同一强度：
        // 事务开始前校验，任一条非法即整体拒绝，保证拒绝时零写入。
        // `checkup_attachments.file_name` 会被 AttachmentRepository.fileOf() 直接拼进文件路径，
        // 若来自攻击者备份的 `../../databases/app.db`，恢复后即可删除 / 读取 / 上传任意私有文件。
        val badNames = badAttachmentFileNames(tables)
        if (badNames.isNotEmpty()) failRestore(
            "备份包含非法附件文件名，已整体拒绝：${badNames.joinToString("、")}",
            resId = R.string.backup_err_engine_bad_attachment_name, resArgs = listOf(badNames))
        return root
    }

    private fun failRestore(message: String, resId: Int, resArgs: List<Any> = emptyList()): Nothing =
        throw BackupException(message, resId = resId, resArgs = resArgs)

    /** 迁移后的临时库整表写回主库；逐表摘要自证，任一不符则整次事务回滚。 */
    private fun writeRestoredTables(
        db: SupportSQLiteDatabase,
        temp: SupportSQLiteDatabase,
        tables: JSONObject,
        mode: RestoreMode,
    ) {
        db.beginTransaction()
        try {
            val targetTables = tableNames(db).toHashSet()
            if (mode == RestoreMode.FULL_ROLLBACK) {
                for (t in targetTables) db.execSQL("DELETE FROM `$t`")
            }
            val copyNames = when (mode) {
                RestoreMode.FULL_ROLLBACK -> tableNames(temp)
                RestoreMode.MERGE_TABLES -> tables.keys().asSequence().filter { it in targetTables }.toList()
            }
            // v1.3.13（P1-6）：MERGE_TABLES = 「备份里包含的表整表覆盖，其余表保持现状」。
            // 旧实现只 INSERT OR REPLACE、不清表——本地在备份之后新增的行会残留，于是
            // 下面「写回后与迁移结果一致」的整表摘要比对必然失败 → 整个恢复回滚；
            // 而界面文案承诺的是「只覆盖备份里包含的表」。与 FULL_ROLLBACK 一样，先清空
            // 要覆盖的表（同一事务内，失败一并回滚），语义与文案一致。
            if (mode == RestoreMode.MERGE_TABLES) {
                for (t in copyNames) db.execSQL("DELETE FROM `$t`")
            }
            for (t in copyNames) copyTable(temp, db, t)
            // 按列名排序取摘要：迁移库（ALTER 追加列）与 Room 新装库（实体声明序）列序不同，值相同
            for (t in copyNames) {
                check(canonicalTableSha(readTable(temp, t)) == canonicalTableSha(readTable(db, t))) {
                    "表 $t 写回后与迁移结果不一致"
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** 诊断用：列清单。 */
    private fun columnNamesOf(db: SupportSQLiteDatabase, table: String): List<String> =
        db.query("PRAGMA table_info(`$table`)").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(1)) }
        }

    /** 行序无关、列序无关的摘要：用于写回自证（迁移库与 Room 新装库的列序不同）。 */
    private fun canonicalTableSha(rows: List<JSONObject>): String =
        sortedLinesSha256(rows.map { row ->
            val cols = row.keys().asSequence().sorted().toList()
            JSONObject().apply { cols.forEach { put(it, row.opt(it)) } }.toString()
        })

    /** 临时库上的短事务：写入备份行 + 双校验，失败即作废整个临时库。 */
    private inline fun SupportSQLiteDatabase.beginRestoreTransaction(block: () -> VerifyResult): VerifyResult {
        beginTransaction()
        try {
            val result = block()
            if (result.rowsOk) setTransactionSuccessful()
            return result
        } finally {
            endTransaction()
        }
    }

    /** 按列类型把临时库一张表整表写回目标库（先清空目标表；两库均为当前版本同构 schema）。 */
    private fun copyTable(from: SupportSQLiteDatabase, to: SupportSQLiteDatabase, table: String) {
        val cols = mutableListOf<String>()
        from.query("PRAGMA table_info(`$table`)").use { c ->
            while (c.moveToNext()) cols.add(c.getString(1))
        }
        if (cols.isEmpty()) return
        val quoted = cols.joinToString(separator = "`, `", prefix = "`", postfix = "`")
        val stmt = to.compileStatement(
            "INSERT OR REPLACE INTO `$table` ($quoted) VALUES (${cols.joinToString { "?" }})")
        try {
            from.query("SELECT $quoted FROM `$table`").use { c ->
                while (c.moveToNext()) {
                    cols.forEachIndexed { idx, _ ->
                        when (c.getType(idx)) {
                            Cursor.FIELD_TYPE_NULL -> stmt.bindNull(idx + 1)
                            Cursor.FIELD_TYPE_INTEGER -> stmt.bindLong(idx + 1, c.getLong(idx))
                            Cursor.FIELD_TYPE_FLOAT -> stmt.bindDouble(idx + 1, c.getDouble(idx))
                            Cursor.FIELD_TYPE_BLOB -> stmt.bindBlob(idx + 1, c.getBlob(idx))
                            else -> stmt.bindString(idx + 1, c.getString(idx))
                        }
                    }
                    stmt.executeInsert()
                }
            }
        } finally {
            stmt.close()
        }
    }

    /**
     * 双校验：行数快速核对 + 逐表排序序列化 SHA-256 精确比对（协议 §5）。
     * P5 修订 R9：跨 schema 恢复兼容——低版本备份缺少新列（如 v6 的 weekly_weekday2），
     * 按「备份自身的列集」重算摘要而非当前库全列，避免列增迁移后旧备份被误判损坏。
     *
     * v1.1.1（S-1 / M6）：**遍历的是 `tables` 对象的键，不再遍历 `manifest` 的键。**
     *
     * 为什么必须换：`manifest` 的键同样来自备份文件，而 `readTable` 会把表名拼进
     * `SELECT * FROM \`$t\``——含反引号的键可以闭合转义。威胁模型正是本项目自己写下的
     * 「诱导用户导入攻击者提供、口令已知的备份」（见 `insertTable` 的列名白名单注释）：
     * 表名白名单只作用于 `tables`（唯一调用点 `:154`），manifest 这条镜像缺口此前无人守。
     * 遍历 `tables` 的键（它已整体过白名单）后，备份文件里的任意键都不可能到达动态 SQL。
     *
     * 顺带修掉 M6：`tables` 里有、`manifest` 里没有的表，旧实现**既不校验也照样报
     * `rowsOk=true`**（"已校验"是假的）。现在该表的期望值取不到（`m_rows` 给 -1、`m_sha` 给空串），
     * 一律判为不匹配 → 恢复被拒绝并回滚，`rowDetails` 里能看见是哪张表。
     */
    fun verifyAgainst(db: SupportSQLiteDatabase, manifest: JSONObject, tablesJson: JSONObject? = null): VerifyResult {
        val rowsBad = mutableListOf<String>()
        val shaBad = mutableListOf<String>()
        val issues = mutableListOf<RowIssue>()
        var total = 0
        // 有 tablesJson（正常恢复路径）时只信它；没有时（自生成负载）退回 manifest 键，
        // 但仍然先过一遍当前库的表白名单——两条路径都不允许备份文件自带的键直达 SQL。
        val keys = tablesJson?.keys()?.asSequence()?.toList()
            ?: manifest.keys().asSequence().filter { it in tableNames(db).toHashSet() }.toList()
        for (t in keys) {
            val rows = readTable(db, t)
            // 备份列集（按行内出现顺序——与导出时 readTable 的列序一致，保证 toString 字节一致）
            val backupCols = tablesJson?.optJSONArray(t)?.let { arr ->
                val seen = linkedSetOf<String>()
                for (i in 0 until arr.length()) arr.getJSONObject(i).keys().forEach { seen.add(it) }
                seen
            }
            val compare = if (backupCols != null && backupCols.isNotEmpty() && rows.isNotEmpty() &&
                rows.first().keys().asSequence().toList() != backupCols.toList()
            ) {
                rows.map { r -> JSONObject().apply { backupCols.forEach { c -> put(c, r.opt(c) ?: JSONObject.NULL) } } }
            } else rows
            total += rows.size
            if (rows.size != m_rows(manifest, t)) {
                rowsBad.add("$t: 期望 ${m_rows(manifest, t)} 实际 ${rows.size}")
                issues.add(RowIssue(R.string.backup_verify_rows_mismatch, listOf(t, m_rows(manifest, t), rows.size)))
            }
            if (tableSha(compare) != m_sha(manifest, t)) {
                shaBad.add(t)
                issues.add(RowIssue(R.string.backup_verify_sha_mismatch, listOf(t)))
            }
        }
        // 审核卡 C1-12（修订版）：manifest 列了、tables 却没有的表——FULL_ROLLBACK 已把它清空。
        // 必须过滤掉不在当前库白名单（tableNames）中的键，防止恶意备份里的注入键污染报错文案。
        if (tablesJson != null) {
            val knownTables = tableNames(db).toHashSet()
            for (t in manifest.keys().asSequence().filter { !tablesJson.has(it) && it in knownTables }.toList()) {
                rowsBad.add("$t: 期望 ${m_rows(manifest, t)} 实际 0")
                issues.add(RowIssue(R.string.backup_verify_rows_mismatch, listOf(t, m_rows(manifest, t), 0)))
            }
        }
        return VerifyResult(
            rowsOk = rowsBad.isEmpty() && shaBad.isEmpty(),
            shaOk = shaBad.isEmpty(),
            rowDetails = rowsBad + shaBad.map { "$it: SHA-256 不匹配" },
            totalRows = total,
            rowIssues = issues,
        )
    }

    // v1.1.1（M6）：取不到期望值时给"必然不匹配"的哨兵，而不是抛 JSONException——
    // 缺 manifest 条目的备份应当被**判为损坏并回滚**（可诊断），而不是以一句
    // "恢复写入失败：No value for xxx" 收场。
    private fun m_rows(manifest: JSONObject, t: String): Int =
        manifest.optJSONObject(t)?.optInt("rows", -1) ?: -1

    private fun m_sha(manifest: JSONObject, t: String): String =
        manifest.optJSONObject(t)?.optString("sha256").orEmpty()

    /**
     * v1.0.44（S4）：把备份里的值当数值取。
     *
     * INT / REAL 列收到非数值（损坏或被构造过的备份）时，原先的 `(v as Number)` 会抛裸
     * `ClassCastException`，被外层包成「恢复写入失败」——用户无从知道是哪张表哪一列。
     * 安全性不受影响（仍在事务内，会整体回滚），但可定位性差很多。
     */
    private fun asNumber(table: String, col: String, v: Any): Number =
        v as? Number
            ?: throw BackupException(
                "备份数据类型不符：$table.$col 期望数值，实际为 ${v::class.simpleName}",
                resId = R.string.backup_err_engine_bad_type,
                resArgs = listOf(table, col, v::class.simpleName.orEmpty()))

    /** v1.3.3（审查 A1）：`PRAGMA table_info` 的列类型名是否数值型（INTEGER 另见调用处的先判）。 */
    private fun isNumericType(type: String): Boolean =
        listOf("INT", "REAL", "FLOA", "DOUB", "NUM").any { type.contains(it) }

    private fun insertTable(db: SupportSQLiteDatabase, table: String, rows: JSONArray) {
        db.execSQL("DELETE FROM `$table`")
        if (rows.length() == 0) return
        // 列类型：PRAGMA table_info 决定绑定类型（INTEGER→long / REAL→double / 其他→string）
        val colTypes = mutableMapOf<String, String>()
        // v1.3.3（审查 A1）：当前库「NOT NULL 且无列默认值」的列。旧备份的行里没有这些列时，
        // SQLite 会直接拒绝整行（NOT NULL constraint failed）→ 整次恢复失败。两种库形态必须同行为：
        // 迁移来的库列带 DEFAULT ''，而全新安装的库按实体生成 CREATE TABLE 时没有默认值。
        // 缺的非空列这里补位（数值 0 / 文本 ''），恢复校验通过后再由回填 UPDATE 修正真实值。
        val requiredNoDefault = mutableSetOf<String>()
        db.query("PRAGMA table_info(`$table`)").use { c ->
            while (c.moveToNext()) {
                colTypes[c.getString(1)] = c.getString(2).uppercase()
                if (c.getInt(3) != 0 && c.isNull(4)) requiredNoDefault.add(c.getString(1))
            }
        }
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val cols = mutableListOf<String>()
            val marks = mutableListOf<String>()
            row.keys().asSequence().forEach { cols.add(it); marks.add("?") }
            val filled = requiredNoDefault.filter { it !in cols }
            filled.forEach { cols.add(it); marks.add("?") }
            if (cols.isEmpty()) continue
            // v1.0.43：**列名也必须有白名单**。表名此前已过 unknownTables 校验，但列名直接取自
            // 备份 JSON 的键并拼进 SQL（`INSERT INTO t (`a`, `b`) ...`）——含反引号 / `)` 的键可
            // 破坏语句结构。威胁模型正是「诱导用户导入攻击者提供、口令已知的备份」。
            val unknown = cols.firstOrNull { it !in colTypes }
            if (unknown != null) throw BackupException(
                "备份含未知列：$table.$unknown",
                resId = R.string.backup_err_engine_unknown_column, resArgs = listOf(table, unknown))
            val stmt = db.compileStatement(
                "INSERT OR REPLACE INTO `$table` (${cols.joinToString(separator = "`, `", prefix = "`", postfix = "`")}) " +
                    "VALUES (${marks.joinToString()})")
            try {
                cols.forEachIndexed { idx, col ->
                    val type = colTypes.getValue(col) // 已校验存在（见上方 unknown 检查）
                    val v = row.opt(col)
                    // 旧备份缺列补位：只发生在上方 filled 里（当前库 NOT NULL 且无默认值的列）。
                    if (col in filled) {
                        if (isNumericType(type)) stmt.bindLong(idx + 1, 0L) else stmt.bindString(idx + 1, "")
                    } else when {
                        v == null || v == JSONObject.NULL -> stmt.bindNull(idx + 1)
                        type.contains("INT") -> stmt.bindLong(idx + 1, asNumber(table, col, v).toLong())
                        isNumericType(type) ->
                            stmt.bindDouble(idx + 1, asNumber(table, col, v).toDouble())
                        // v1.3.15（P3-8）：BLOB 导出时是 Base64 字符串，导入必须 bindBlob；
                        // 旧代码落入 else→bindString，会让 BLOB 列往返后丢掉字节类型。
                        type.contains("BLOB") -> {
                            stmt.bindBlob(idx + 1, decodeBlobText(table, col, v))
                        }
                        v is Number -> stmt.bindString(idx + 1, v.toString())
                        v is Boolean -> stmt.bindLong(idx + 1, if (v) 1L else 0L)
                        else -> stmt.bindString(idx + 1, v.toString())
                    }
                }
                stmt.executeInsert()
            } finally {
                stmt.close()
            }
        }
    }

    /** v1.3.15（P3-8）：BLOB 列在 JSON 里必须是 Base64 字符串；单独抽出，保持 insertTable 的 throw 数受控。 */
    private fun decodeBlobText(table: String, col: String, v: Any): ByteArray {
        if (v !is String) throw BackupException("备份的 BLOB 列不是 Base64 字符串：$table.$col")
        return try {
            java.util.Base64.getDecoder().decode(v)
        } catch (e: IllegalArgumentException) {
            throw BackupException("备份的 BLOB 列不是合法 Base64：$table.$col", e)
        }
    }
}
