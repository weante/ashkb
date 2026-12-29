package com.ashkb.app.data.repo

import android.content.Context
import android.content.SharedPreferences
import com.ashkb.app.CrashLogger
import com.ashkb.app.R
import com.ashkb.app.data.backup.BackupEngine
import com.ashkb.app.data.backup.KeystoreCipher
import com.ashkb.app.data.backup.VaultCipher
import com.ashkb.app.data.backup.VaultKeyStore
import com.ashkb.app.data.backup.WebDavClient
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.db.AttachmentSyncCounts
import com.ashkb.app.data.db.Ids
import com.ashkb.app.data.entity.BackupLedger
import com.ashkb.app.data.entity.CheckupAttachment
import com.ashkb.app.data.entity.LedgerStatus
import com.ashkb.app.data.entity.LedgerType
import com.ashkb.app.data.entity.MedClass
import com.ashkb.app.data.entity.MedFrequency
import com.ashkb.app.domain.AttachmentPath
import com.ashkb.app.domain.MinimalMode
import com.ashkb.app.domain.RecoveryCode
import com.ashkb.app.domain.RestoreGate
import com.ashkb.app.domain.ScheduleCalc
import com.ashkb.app.domain.VaultKeyDomain
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * P4 备份仓库（R20）：编排 BackupEngine + VaultCipher + WebDavClient + 备份台账。
 * 全量备份文件名遵循协议：本机导出 ashkb-YYYYMMDD.ashkb，WebDAV ashkb-backup-YYYY-MM-DD-HHmmss.ashkb（X2 带时间戳，同天多份不覆盖）。
 */
// v1.3.15（P1-7）补入密钥状态入口后越过 detekt 阈值；拆分归 P2-25（批次 5），此处先显式抑制。
@Suppress("LargeClass", "TooManyFunctions")
class BackupRepository(
    private val context: Context,
    /**
     * 凭据加解密**可注入**，只为可测性（行为与默认值完全不变）。
     *
     * 为什么要留这两个口子：`KeystoreCipher` 走的是 AndroidKeyStore，
     * 在 JVM / Robolectric 上直接抛 `KeyStoreException: AndroidKeyStore not found`，
     * 于是 [`webdavConfig`] 里那段「v1.0.5 及以前明文凭据 → 加密后删旧键」的迁移
     * 一直是**零测试**（与 v1.2.15 把 RestoreGate 抽到 domain 的理由同源）。
     * 注入一个可逆的假实现后，迁移的三条分支（https 迁移成功 / http、畸形 scheme 丢弃 /
     * 旧键必须删除）才第一次能在单测里被断言。生产路径不传参数，仍走 KeystoreCipher。
     */
    private val encryptCredential: (String) -> String = KeystoreCipher::encryptToB64,
    private val decryptCredential: (String) -> String = KeystoreCipher::decryptFromB64,
    /**
     * 稳定 vault key 的存储，**只为可测性注入**（行为与默认值完全不变）。
     *
     * 为什么也需要这个口子：v1.3.2 独立审查 §4.1 发现「恢复失败时回滚采纳的密钥」只在
     * [restore] 的 `catch` 分支里做了，而双校验失败走的是**正常返回**（`rowsOk=false`，
     * 不抛异常）。要证明修复真的生效，必须让单测能把一个可控的 vault key 塞进存储并
     * 断言它最终被退回；默认实现仍走 AndroidKeyStore，生产路径不传参数。
     */
    private val vaultKeyStore: VaultKeyStore? = null,
    /**
     * 可注入数据库，仅为单测（与 [AttachmentRepository] 的先例同因、同口径）：
     * `AppDatabase.get(context)` 是进程级单例，而 Robolectric 的 legacy SQLite 影子把连接
     * 绑定到线程，Room 默认的多线程 Executor 下会报 `Illegal connection pointer`。
     * 测试注入一个单线程 Executor 的库即可复现真机的串行语义。生产调用点不传参。
     */
    private val db: AppDatabase = AppDatabase.get(context),
) {
    private val ledgerDao = db.backupLedgerDao()

    /** v1.0.35：稳定 vault key（备份 payload 与附件共用）与附件同步所需的本地读写。 */
    private val vaultKeys: VaultKeyStore = vaultKeyStore ?: VaultKeyStore(context)
    private val attachments = AttachmentRepository(context, db)

    private val prefs: SharedPreferences =
        context.getSharedPreferences("webdav_config", Context.MODE_PRIVATE)

    /**
     * v1.1.1（HIGH-4）：恢复的**串行化闸门**——见 [restore] 的 KDoc。
     *
     * 全应用只有这一条路径会「清表 + 重写全部医疗记录」，它此前没有任何互斥：
     * 并发的两次恢复会互相拍到对方写到一半的库。闸门只覆盖 [restore]（上传/下载/演练不需要，
     * 它们不动生产库）。
     *
     * v1.2.15：锁的**实现**挪到 [RestoreGate]（`domain/`，纯 Kotlin），因为 `restore()` 在 JVM 上
     * 跑不起来（要 AndroidKeyStore + 真实 Room + filesDir），导致这条互斥零测试覆盖。
     * 抽出去之后 [RestoreGateTest] 能真的断言「互斥 / 不丢事 / 异常与取消都不粘锁」。
     * 这里保留字段而不是直接内联 `Mutex()`，是为了让「恢复有闸门」这件事在调用点仍然一眼可见。
     */
    private val restoreGate = RestoreGate()

    /**
     * v1.2.11（缺陷工单 A04）：档案 JSON 的格式版本。
     *
     * v1 是历史版本（没有这个键，只导 14 个药品键）。v2 起导出 Medication 的全部持久化字段
     * 与 Profile 的 ui_mode / minimal_since，并写 format_version。
     *
     * 导入侧只把「读到 v1 或不带版本号」当作「旧文件 → 缺键保原值」；读到 v2 时，缺键就是
     * 真的空值，必须写 null 而不是保留旧值——否则「把某支药的风险标签清空后再导入」
     * 会把旧标签复活。两者语义不同，靠版本号区分。
     */
    private companion object {
        const val PROFILE_JSON_VERSION = 2

        /**
         * v1.3.15（P1-7）：「重置本机密钥」前置检查的用户数据表。
         *
         * 刻意**不列**：kb_entries（知识种子）、recipes / exercise_plans（种子模板）、
         * alerts（由数据派生的提醒）、backup_ledger（用户可能刚为了确认空库做过一次备份，
         * 那条记录本身含被这份重置作废的本机备份）。checkup_attachments 单独检查包括
         * 软删除行在内的行数与本地文件，避免误删仍被旧密钥加密的附件。
         */
        val RESET_EMPTINESS_TABLES = listOf(
            "profile", "medications", "medication_logs", "medication_changes",
            "planned_slots", "planned_supplement_slots", "symptom_daily", "basdai_records",
            "flare_events", "exercise_logs", "supplements", "supplement_logs", "vitals",
            "weight_logs", "body_measures", "diet_profile", "food_avoid_items", "checkup_items",
            "checkup_records", "lab_results", "imaging_records", "vaccine_records",
            "emergency_events", "contacts", "report_import_batches",
        )

        /** v1.3.8（B11）：档案 JSON 导入的字符串枚举白名单（大小写不敏感，落库取 canonical 名）。 */
        val MED_CLASSES = MedClass.entries.map { it.name }.toSet()
        val MED_ROUTES = setOf("oral", "injection")
        val MED_FREQUENCIES = MedFrequency.entries.map { it.name }.toSet()
        val UI_MODES = setOf(MinimalMode.MODE_NORMAL, MinimalMode.MODE_MINIMAL)
        val DISEASE_STAGES = setOf("stable", "controlled", "flare", "unknown")
    }

    fun observeLedger(): Flow<List<BackupLedger>> = ledgerDao.observeRecent()

    // ---- WebDAV 配置（凭据经 Android Keystore AES-256-GCM 加密落盘，审查 P0） ----
    fun webdavConfig(): Triple<String, String, String> {
        // 一次性迁移：v1.0.5 及以前明文存储的凭据 → Keystore 加密后删除旧键
        if (prefs.contains("url") || prefs.contains("user") || prefs.contains("pass")) {
            val old = Triple(
                prefs.getString("url", "") ?: "",
                prefs.getString("user", "") ?: "",
                prefs.getString("pass", "") ?: "",
            )
            // R3：只迁移 https:// 的旧明文配置；其余（http:// 或畸形 scheme）一律删除即失效
            if (old.first.trim().startsWith("https://", ignoreCase = true)) {
                saveWebdavConfig(old.first, old.second, old.third)
            }
            prefs.edit().remove("url").remove("user").remove("pass").apply()
        }
        fun readEnc(key: String): String {
            val v = prefs.getString(key, null) ?: return ""
            return runCatching { decryptCredential(v) }.getOrDefault("")
        }
        return Triple(readEnc("url_v2"), readEnc("user_v2"), readEnc("pass_v2"))
    }

    /**
     * R3：强制 HTTPS。v1.0.43 改为**白名单**——原先只拦 `http://`，于是 `ftp://`、畸形 URL
     * 全部放行（Basic 凭据会照发）。
     */
    private fun requireHttps(url: String) {
        if (!url.trim().startsWith("https://", ignoreCase = true))
            throw WebDavClient.DavException(context.getString(R.string.backup_err_https_only))
        // v1.3.15（P3-2）：拒绝内嵌 user:pass@；这类 URL 会把凭据带进错误文案 / 台账 / 页面副标题。
        if (url.trim().substringAfter("://").substringBefore('/').contains('@'))
            throw WebDavClient.DavException(context.getString(R.string.backup_err_dav_userinfo))
    }

    fun saveWebdavConfig(url: String, user: String, pass: String) {
        requireHttps(url) // R3：http:// 配置不入库
        prefs.edit()
            .putString("url_v2", encryptCredential(url))
            .putString("user_v2", encryptCredential(user))
            .putString("pass_v2", encryptCredential(pass))
            .apply()
    }

    fun webdavConfigured(): Boolean = webdavConfig().first.isNotBlank()

    // ---- 备份恢复码（规划 A2，v1.0.27）：Keystore AES-256-GCM 加密落盘，同 WebDAV 凭据模式 ----
    private val vaultPrefs: SharedPreferences =
        context.getSharedPreferences("vault_config", Context.MODE_PRIVATE)

    /**
     * v1.0.43 修复：原先只看 `prefs.contains(...)`，于是 Keystore 异常（能读到一个解不开的密文）时
     * 界面显示「已设置恢复码」，但 [recoverySlot] 返回 null → 备份**实际只写了口令槽**，
     * 用户以为有退路，直到忘掉口令那一刻才发现没有。改为以「能真正解出非空码」为准。
     */
    fun hasRecoveryCode(): Boolean = recoveryCode() != null

    /** 读出恢复码（分组形态）；未设置或 Keystore 解密失败返回 null。 */
    fun recoveryCode(): String? =
        vaultPrefs.getString("recovery_code_v1", null)
            ?.let { runCatching { KeystoreCipher.decryptFromB64(it) }.getOrNull() }
            ?.takeIf { it.isNotBlank() }

    /** 生成并落盘新恢复码（覆盖旧码：旧码对既有旧备份仍有效，但不再用于新备份）。 */
    fun generateRecoveryCode(): String {
        val code = RecoveryCode.generate()
        vaultPrefs.edit()
            .putString("recovery_code_v1", KeystoreCipher.encryptToB64(code))
            .apply()
        return code
    }

    /** 备份加密用：已设恢复码则带恢复码槽（口令 / 恢复码任一可解），否则仅口令槽。
     *  槽秘密统一用归一化形态（去连字符大写 32 字符）——解密侧对用户任意抄写形态归一化后即可命中。 */
    private fun recoverySlot(): CharArray? =
        recoveryCode()?.let { RecoveryCode.normalize(it).toCharArray() }

    // ---- 台账 ----
    private suspend fun log(type: LedgerType, ok: Boolean, target: String,
                            fileName: String? = null, rows: Int? = null,
                            verifyOk: Boolean? = null, detail: String? = null) {
        ledgerDao.insert(
            BackupLedger(
                id = Ids.new("led"), ledgerType = type.name,
                status = if (ok) LedgerStatus.SUCCESS.name else LedgerStatus.FAILED.name,
                target = target, fileName = fileName, rowTotal = rows,
                verifyOk = verifyOk, detail = detail?.take(500), createdAt = backupNowIso(),
            )
        )
    }

    private fun supportDb() = db.openHelper.writableDatabase

    /**
     * 取已初始化的稳定 vault key 用于加密。
     *
     * v1.0.43：本机有密钥但**读不出**（Keystore 失效）时明确报错，而不是生成新密钥覆盖——
     * 后者会让云端已上传的附件永久不可解且用户毫无察觉。恢复一份 v3 备份即可取回密钥。
     *
     * v1.3.15（P1-7）：**不再在这里隐式生成密钥**。空密钥只代表两种可能：全新设备还未
     * 显式创建（备份页「创建本机密钥」），或换机用户还没有恢复旧手机的 v3 备份。此处若
     * 自动生成，用户先点一次备份/演练/同步就会占坑，随后旧 v3 备份被判为不同密钥域而
     * 永久无法恢复。两条路都必须由用户明确选择，不替用户决定。
     */
    private fun vaultKeyOrThrow(): ByteArray =
        vaultKeys.current() ?: when (vaultKeys.state()) {
            VaultKeyStore.KeyState.ABSENT -> throw BackupEngine.BackupException(
                "本机尚未创建附件密钥。新设备请先恢复旧手机的 v3 备份；全新使用请先在备份页创建本机密钥。",
                resId = R.string.backup_err_vault_key_absent,
            )
            else -> throw BackupEngine.BackupException(
                "本机附件密钥无法解密（系统密钥库异常）。为避免云端已上传的附件永久不可解，已停止生成新密钥。" +
                    "请先恢复一份本机或云端的 v3 备份以取回密钥。",
                resId = R.string.backup_err_vault_key_unreadable,
            )
        }

    /** 当前本机密钥状态，供备份页显示「先恢复 / 创建本机密钥 / 重置」入口。 */
    fun vaultKeyState(): VaultKeyStore.KeyState = vaultKeys.state()

    /**
     * v1.3.15（P1-7）：用户明确点击「创建本机密钥」时才生成。
     * @return true = 现在有可用密钥（本次生成或已有）；false = 本机有密文但读不出，未改动。
     */
    @Synchronized
    fun initializeVaultKey(): Boolean = vaultKeys.initializeIfAbsent() != null

    /**
     * v1.3.15（P1-7）：仅当本机**没有任何用户健康数据、没有任何附件（含软删除与本地文件）**时，
     * 才允许丢弃本机密钥回到 ABSENT，以便换机用户恢复旧手机的 v3 备份。
     *
     * 两个条件都在仓库层复核（UI 禁用只是第一道），避免状态陈旧或并发操作把有数据的设备重置。
     * 种子表（知识、食谱、运动模板）与 backup_ledger（本次备份留下的台账）不算用户数据。
     */
    @Synchronized
    fun resetVaultKeyForFreshDevice(): Boolean {
        if (!isFreshDeviceForVaultReset()) return false
        return vaultKeys.clearForEmptyDeviceReset()
    }

    /** 是否处于「空库 + 无附件」——UI 据此决定是否展示「重置本机密钥」入口。 */
    fun isFreshDeviceForVaultReset(): Boolean {
        if (vaultKeys.state() == VaultKeyStore.KeyState.ABSENT) return false
        val dbNow = supportDb()
        val attachmentCount = dbNow.query("SELECT COUNT(*) FROM `checkup_attachments`").use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (attachmentCount != 0) return false
        val attachmentDir = File(context.filesDir, "checkup_attachments")
        if (attachmentDir.isDirectory && attachmentDir.listFiles()?.isNotEmpty() == true) return false
        return RESET_EMPTINESS_TABLES.all { table ->
            dbNow.query("SELECT COUNT(*) FROM `$table`").use { c -> c.moveToFirst() && c.getInt(0) == 0 }
        }
    }

    // ======================= 本机备份 =======================

    class BackupOutcome(val file: File, val rowTotal: Int, val tableCount: Int, val sha256: String)

    /** 全量加密备份到本机（协议 §3 全量导出：ashkb-YYYYMMDD.ashkb）。 */
    suspend fun backupLocal(password: CharArray): BackupOutcome = withContext(Dispatchers.IO) {
        val exported = BackupEngine.export(supportDb(), backupNowIso())
        // v3：用稳定 vault key 加密（附件与备份同密钥域，换机后附件才解得开）
        val bytes = VaultCipher.encryptV3(vaultKeyOrThrow(), password, recoverySlot(), exported.payload,
            BackupEngine.schemaVersion(supportDb()), backupNowIso())
        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        // 同日多次备份保留时分秒后缀
        val name = "ashkb-${LocalDate.now()}" +
            if (dir.resolve("ashkb-${LocalDate.now()}.ashkb").exists())
                "-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("HHmmss"))}" else ""
        val f = dir.resolve("$name.ashkb")
        writeAtomically(f, bytes)
        log(LedgerType.BACKUP, true, "local", f.name, exported.rowTotal, null,
            context.getString(R.string.backup_detail_local_aes, exported.tableCount, exported.rowTotal))
        BackupOutcome(f, exported.rowTotal, exported.tableCount, BackupEngine.sha256Hex(bytes))
    }

    // ======================= WebDAV =======================

    /** WebDAV 立即备份：导出 → 加密 → 上传 → 回读校验 → 轮换（协议 §4 全链路）。
     *  W1：onStage 阶段回调驱动 UI 实时反馈；withTimeout 总兜底防任何未预期挂起。 */
    suspend fun backupWebdav(
        password: CharArray,
        onStage: (String) -> Unit = {},
    ): String = withContext(Dispatchers.IO) {
        withTimeout(120_000) {
        val (url, user, pass) = webdavConfig()
        if (url.isBlank()) throw WebDavClient.DavException(context.getString(R.string.backup_err_no_webdav))
        requireHttps(url) // R3：旧版本存的 http:// 配置给出明确报错，而非网络层异常
        val client = WebDavClient(url, user, pass, context)
        onStage(context.getString(R.string.backup_stage_export_db))
        val exported = BackupEngine.export(supportDb(), backupNowIso())
        onStage(context.getString(R.string.backup_stage_encrypt))
        val bytes = VaultCipher.encryptV3(vaultKeyOrThrow(), password, recoverySlot(), exported.payload,
            BackupEngine.schemaVersion(supportDb()), backupNowIso())
        // X2：文件名带时间戳——同一天多次备份不再互相覆盖（旧按日命名 PUT 同名即覆盖）
        val name = "ashkb-backup-" +
            LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")) +
            ".ashkb"
        try {
            onStage(context.getString(R.string.backup_stage_upload))
            val upMsg = client.upload(name, bytes)
            onStage(context.getString(R.string.backup_stage_cleanup))
            val removed = client.rotate()
            log(LedgerType.BACKUP, true, "webdav", name, exported.rowTotal, true,
                context.getString(R.string.backup_detail_rotate, upMsg, removed.size))
            context.getString(R.string.backup_success_webdav, name, exported.rowTotal, upMsg) +
                if (removed.isEmpty()) "" else context.getString(R.string.backup_detail_cleanup_expired, removed.size)
        } catch (e: Exception) {
            log(LedgerType.BACKUP, false, "webdav", name, null, false, e.message)
            throw e
        }
        }
    }

    suspend fun probeWebdav(url: String, user: String, pass: String): String =
        withContext(Dispatchers.IO) {
            requireHttps(url) // R3：先于任何网络请求拦截明文 http
            WebDavClient(url, user, pass, context).probe()
        }

    // ---- W4：WebDAV 远程恢复 ----

    /** 列出服务器 /ashkb/backup/ 下的备份；失败直接抛出——恢复场景用户须知道原因。 */
    suspend fun listWebdavBackups(): List<WebDavClient.DavBackupFile> =
        withContext(Dispatchers.IO) {
            val (url, user, pass) = webdavConfig()
            if (url.isBlank()) throw WebDavClient.DavException(context.getString(R.string.backup_err_no_webdav))
            requireHttps(url)
            WebDavClient(url, user, pass, context).listBackupFiles()
        }

    /** 下载指定远程备份（随后走既有五步恢复：旁路解密 → pre-restore 快照 → 覆盖写入）。 */
    suspend fun downloadWebdavBackup(name: String): ByteArray =
        withContext(Dispatchers.IO) {
            // v1.3.15（P3-1）：与轮换/列表解析共用同一份整串白名单（拒绝 % / \ ? # .. 等）。
            if (!WebDavClient.isSafeBackupName(name))
                throw WebDavClient.DavException(context.getString(R.string.backup_err_bad_file_name, name))
            val (url, user, pass) = webdavConfig()
            if (url.isBlank()) throw WebDavClient.DavException(context.getString(R.string.backup_err_no_webdav))
            requireHttps(url)
            WebDavClient(url, user, pass, context).download(name)
        }

    // ======================= 恢复 =======================

    /**
     * v1.3.11（B8 余量）：核验通过、**等待用户确认**的备份只留密文原件与展示用摘要。
     *
     * 旧实现把 [decryptAndSelfCheck] 返回的 [DecryptedFile]（含整库明文字符串 payload）直接
     * 放进 `BackupViewModel._pendingRestore`——从「验真通过」常驻到用户点「执行恢复」/取消为止，
     * 待确认多久，这份明文就在堆上留多久。现在待确认态只持密文 [bytes]（与所选文件等大、
     * 不可读）和几项摘要；用户拍板后由 `BackupViewModel.doRestore` 用同一份密文 + 口令
     * 再走一次 [decryptAndSelfCheck]，明文只在恢复那一刻短暂存在。
     */
    class PendingBackup(
        /** 密文原件（只读：即调用方验真时传入的那份字节，待确认期间原样保留）。 */
        val bytes: ByteArray,
        val schemaVersion: Int,
        val createdAt: String,
        /** 自校验顺手累加的总行数（见 [DecryptedFile.totalRows]）。 */
        val totalRows: Int,
    )

    /**
     * v1.2.7（批次 14 / R5）：[vaultKey] 只**携带**、不在校验阶段采纳——采纳由 [restore] 负责。
     * 见 [decryptAndSelfCheck] 的说明。
     */
    class DecryptedFile(
        val payload: String,
        val schemaVersion: Int,
        val createdAt: String,
        val vaultKey: ByteArray? = null,
        /** v1.3.8（B11）：自校验时顺手累加的总行数，UI 不必再解析一遍整棵 JSON 树。 */
        val totalRows: Int = 0,
        /**
         * v1.3.15（P2-3）：自校验时已经解析好的根对象，由 [restore] 原样复用。
         * 仅测试构造器不传时为 null，此时 [parsedRoot] 才按需解析 [payload]。
         */
        val root: JSONObject? = null,
    ) {
        /** 恢复写入用的根对象：生产路径直接复用自校验所得，避免第二次完整 `JSONObject()`。 */
        fun parsedRoot(): JSONObject = root ?: JSONObject(payload)
    }

    /** 旁路解密 + 文件自校验（协议 §6 第 1/3 步：不动主库）。 */
    suspend fun decryptAndSelfCheck(bytes: ByteArray, password: CharArray): DecryptedFile =
        withContext(Dispatchers.IO) {
            val d = VaultCipher.decrypt(password, bytes)
            // v1.0.35：v3 备份携带稳定 vault key——本机没有才采纳（不覆盖本机已有密钥，
            // 否则一次旧备份恢复会把本机附件密钥冲掉，已上传的附件立刻解不开）
            //
            // v1.2.7（批次 14 / R5）：**这里改成只把 key 带走，不再就地采纳**。
            // 本函数是"校验 + 展示待恢复内容"这一步（`BackupViewModel.verifyBackup`），用户看完
            // 摘要后点「取消」是完全正常的路径；而采纳密钥是**不可逆副作用**：本机密钥槽一旦
            // 变成备份里的那把，用旧密钥加密的本地附件就再也解不开了，且没有任何回滚点。
            // "只是看一眼就把钥匙换掉"不该发生——采纳挪到用户确认的 [restore] 里，且必须先于
            // pre-restore 快照（快照是用本机密钥加密的，换机恢复时本机本来没有密钥）。
            val root = JSONObject(d.payload)
            if (root.optString("format") != "ashkb-full")
                throw BackupEngine.BackupException(context.getString(R.string.backup_err_bad_format))
            if (root.optInt("schema_version", 0) > BackupEngine.schemaVersion(supportDb()))
                throw BackupEngine.BackupException(context.getString(R.string.backup_err_schema_newer))
            // 文件内自校验：payload 行重新序列化后与 manifest 比对
            val manifest = root.getJSONObject("manifest")
            val tables = root.getJSONObject("tables")
            // v1.3.8（B11）：manifest 与 tables 的表清单必须一一对应。旧实现只遍历 manifest——
            // tables 里多出来的表既不校验行数也不校验 SHA，还原时却会被 copyTable 写进库。
            val manifestKeys = manifest.keys().asSequence().toSet()
            val tableKeys = tables.keys().asSequence().toSet()
            if (manifestKeys != tableKeys)
                throw BackupEngine.BackupException(
                    context.getString(R.string.backup_err_selfcheck_manifest),
                    resId = R.string.backup_err_selfcheck_manifest,
                )
            var totalRows = 0
            for (t in manifestKeys) {
                val rows = mutableListOf<String>()
                val arr = tables.getJSONArray(t)
                for (i in 0 until arr.length()) rows.add(arr.getJSONObject(i).toString())
                val m = manifest.getJSONObject(t)
                if (rows.size != m.getInt("rows"))
                    throw BackupEngine.BackupException(
                        context.getString(R.string.backup_err_selfcheck_rows, t, rows.size, m.getInt("rows"))
                    )
                // v1.3.11（B8 余量）：流式取摘要（不再拼整表 join 串 + 其字节数组两份副本）
                val sha = BackupEngine.sortedLinesSha256(rows)
                if (sha != m.getString("sha256"))
                    throw BackupEngine.BackupException(context.getString(R.string.backup_err_selfcheck_sha, t))
                totalRows += rows.size
            }
            // v1.2.7（批次 14 / R5）：vault key 随对象带走，**不在这里采纳**（见 [restore]）
            DecryptedFile(d.payload, d.schemaVersion, d.createdAt, d.vaultKey, totalRows, root)
        }

    /**
     * 恢复五步（协议 §6）：pre-restore 快照 → 解密校验（已由 decryptAndSelfCheck 完成）→
     * 覆盖写入 → 双校验 → 台账登记。
     *
     * @param snapshotPassword pre-restore 快照口令——与主备份口令一致（审查 P0：
     *   不再硬编码，退路文件用户自己可解，反编译 APK 也拿不到口令）。
     *
     * v1.1.1（本批次修的 HIGH-4）：**整个恢复过程串行化**（见 [restoreGate]）。
     *
     * 这是全应用后果最重的一条写入路径（清表 + 重写全部医疗记录），而它此前没有任何互斥：
     * 两个恢复并发跑同一条「pre-restore 快照 → DELETE 全表 → 重插 → 双校验」时，快照可能拍到
     * 对方的中间状态、两次 DELETE 交错，用户拿到的是**静默半恢复**的库。
     * 调用侧（`BackupViewModel.doRestore`）本批次也补了 `busy` 守卫，但 UI 的 `enabled = !busy`
     * 是在组合期读的、重组异步，双击仍可能进两次；真正的保证必须落在仓库层。
     * 后到的恢复**排队执行**（而不是被丢弃）：用户点了"恢复"，就该恢复完。
     */
    suspend fun restore(
        decrypted: DecryptedFile, snapshotPassword: CharArray,
        mode: BackupEngine.RestoreMode = BackupEngine.RestoreMode.FULL_ROLLBACK,
    ): BackupEngine.VerifyResult = restoreGate.run {
        withContext(Dispatchers.IO) {
            // v1.2.7（批次 14 / R5）：**在这里才采纳备份携带的 vault key**（旧位置在 decryptAndSelfCheck，
            // 即"校验一下看看"那一步）。这个位置有两个硬约束，顺序不能动：
            //  ① 必须在用户点了"恢复"之后（走到这里说明他已经确认过内容），看一眼摘要就取消不该换钥匙；
            //  ② 必须在下面第 1 步 pre-restore 快照**之前**——快照是用本机当前密钥加密的
            //     （`VaultCipher.encryptV3(vaultKeyOrThrow(), …)`），换机恢复时本机压根没有密钥，
            //     先跑去加密快照会直接抛异常，用户连"退路快照"这份保险都拿不到。
            // v1.2.11（缺陷工单 A05）：**采纳之前先验密钥域**。
            //
            // 此前 `adoptIfAbsent` 的返回值被丢弃：本机已有可用密钥（= 另一台设备的密钥域）时它
            // 返回 false，恢复照常往下走，于是备份里用**备份那把 key** 加密的附件在恢复后
            // 一律解不开——而用户要等到打开某张附件才发现，那时库已被覆盖。
            // 现在：本机有密钥且与备份不同 ⇒ 在**任何写入之前**抛出可解释的 VaultKeyMismatch，
            // 库 / 快照 / 密钥 / 网络请求全部保持原样。
            //
            // 两种合法情形保持原行为：本机无可用密钥（换机，采纳备份 key）、两侧 key 相同。
            // 判定本身是纯函数（见 [VaultKeyDomain]），可纯单测；这里只负责把结论翻译成动作。
            when (VaultKeyDomain.decide(vaultKeys.current(), decrypted.vaultKey)) {
                VaultKeyDomain.Decision.MISMATCH -> throw BackupEngine.BackupException(
                    "本机与备份属于不同密钥域，已阻止恢复以保护本机附件",
                    resId = R.string.backup_err_vault_key_mismatch,
                )
                // ADOPT / PROCEED 都继续走下面的 adoptIfAbsent（本机无 key 时它会采纳备份 key）
                VaultKeyDomain.Decision.ADOPT, VaultKeyDomain.Decision.PROCEED -> Unit
            }
            // v1.2.21（独立审查 F4）：记住这次是否真的采纳了备份密钥。采纳发生在写库之前
            // （见上面的顺序约束），所以万一后面任何一步失败，必须把它退回去——否则本机被锁进
            // 备份那把 key 的密钥域：本机后续备份/附件全用新 key，原设备的备份进来一律判 MISMATCH
            // 被拒，generate() 又拒绝覆盖，用户只能清应用数据。
            val adoptedVaultKey = decrypted.vaultKey?.takeIf { vaultKeys.adoptIfAbsent(it) }
            try {
                // 1. pre-restore 快照（退路）
                // v1.3.11（B8 余量）：整库明文的快照只在下面这个 run 块里活着——加密成密文后
                // 立刻出作用域；旧写法把 snapshot 留在整个 try 里，后面的恢复（再解析一棵树）
                // 会与这份快照明文同时压在堆上。
                val snapBytes = run {
                    val snapshot = BackupEngine.export(supportDb(), backupNowIso())
                    // 快照同样带恢复码槽——用户用恢复码完成恢复时，快照仍可用同一恢复码解开。
                    //
                    // v1.3.15（P1-7）：恢复 v1/v2 备份的换机用户本机**没有** vault key（也刻意不
                    // 自动生成）。v3 恢复在上面已 ADOPT 了备份密钥，这里必须用加密后的当前密钥；
                    // 没有密钥的 v1/v2 恢复退回到 v2 随机 DEK 快照——快照只需当前口令/恢复码能解，
                    // 绝不能为了拍退路而隐式占坑（那会让随后恢复旧 v3 备份永久 MISMATCH）。
                    val snapKey = vaultKeys.current()
                    if (snapKey != null) {
                        VaultCipher.encryptV3(
                            snapKey, snapshotPassword, recoverySlot(), snapshot.payload,
                            BackupEngine.schemaVersion(supportDb()), backupNowIso())
                    } else {
                        VaultCipher.encrypt(
                            snapshotPassword, recoverySlot(), snapshot.payload,
                            BackupEngine.schemaVersion(supportDb()), backupNowIso())
                    }
                }
                val dir = File(context.filesDir, "backups").apply { mkdirs() }
                // v1.2.11（缺陷工单 B07）：**同名绝不覆盖**。
                //
                // 文件名原本只有到秒的时间戳。两次恢复落在同一秒时（撤销紧接着恢复、脚本化演练、
                // 秒级时钟回拨），第二份快照会静默覆盖第一份——而被覆盖的那份恰好是用户唯一的退路，
                // 工单第 6 条正是「快照轮换/清理不得把唯一退路静默删掉」。碰撞时加 `-2`/`-3` 后缀。
                val stamp = LocalDateTime.now().format(PRE_RESTORE_STAMP)
                val snapFile = dir.resolve(uniquePreRestoreName(stamp) { dir.resolve(it).exists() })
                writeAtomically(snapFile, snapBytes)
                val modeNote = when (mode) {
                    BackupEngine.RestoreMode.FULL_ROLLBACK -> context.getString(R.string.backup_restore_full_rollback)
                    BackupEngine.RestoreMode.MERGE_TABLES -> context.getString(R.string.backup_restore_table_merge)
                }
                // 2. 覆盖写入 + 3. 双校验（事务内：失败即整体回滚，库保持恢复前状态）
                // v1.3.15（P2-3）：复用 decryptAndSelfCheck 已经解析并自校验过的同一棵树，不再二次解析
                val verify = BackupEngine.restore(context, supportDb(), decrypted.parsedRoot(), mode)
                // v1.3.2 独立审查 §4.1：双校验失败是**正常返回**（rowsOk=false，不抛异常），
                // 不会进入下面的 catch。库虽然被 BackupEngine 整体回滚了，这里采纳的密钥却会
                // 留在本地——「与恢复同生共死」的承诺在最常见的失败路径上恰好失效。
                // 必须在返回前显式退回本次采纳的 key；没有采纳（adoptedVaultKey==null）时不碰。
                if (!verify.rowsOk) rollbackAdoptedKey(adoptedVaultKey)
                // v1.3.3（审查 A8）：恢复成功即开启 24 小时附件清理保护期——换机 / 恢复旧备份后，
                // 备份之后新增的远端附件不该被判成孤儿删掉（详见 [AttachmentOrphanGrace]）。
                if (verify.rowsOk) AttachmentOrphanGrace.markRestored(context)
                log(LedgerType.RESTORE, verify.rowsOk, "restore", snapFile.name, verify.totalRows,
                    verify.rowsOk, context.getString(
                        R.string.backup_detail_prerestore, modeNote,
                        if (verify.rowsOk) context.getString(R.string.backup_verify_result_pass)
                        else context.getString(R.string.backup_verify_result_fail_rollback)))
                verify
            } catch (e: Exception) {
                // 库已回滚，密钥也要跟着回滚——两者必须同生共死（F4）
                rollbackAdoptedKey(adoptedVaultKey)
                log(LedgerType.RESTORE, false, "restore", null, null, false, e.message)
                // v1.2.11（R5 残留）：用户文案里已不再出现原始异常文本（见 `BackupEngine` 的
                // `backup_err_engine_write_failed`），排查信息必须另找地方落地，否则真出问题时
                // 只剩一句「已回滚」，连堆栈都没有。这里在**抛给 UI 之前**留一份完整堆栈：
                // 台账只存 `e.message` 一行，且台账是给用户看的，不适合放堆栈。
                CrashLogger.recordNonFatal(context, "恢复写入失败", e)
                throw e
            }
        }
    }

    /**
     * 退回本次恢复**真的采纳过**的备份密钥（§4.1 / F4）。
     *
     * 只在 `rollbackAdoptionIfCurrent` 校验当前 key 与之逐字节相等时才移除：恢复期间若被
     * 别的流程换了钥匙，这里不会误删新 key。失败必须被吞掉——恢复路径上不能因为"回滚
     * 退路本身出问题"再抛出一个新异常，把真正的失败原因盖掉。
     */
    private fun rollbackAdoptedKey(key: ByteArray?) {
        if (key != null) runCatching { vaultKeys.rollbackAdoptionIfCurrent(key) }
    }

    // ======================= 恢复演练（协议 §7 首次恢复演练） =======================

    data class DrillReport(
        val rowTotal: Int, val tableCount: Int,
        val roundtripOk: Boolean,   // 副本演练前后逐字节一致（生产库全程零写入）
        val detail: String,
    )

    /**
     * 一键恢复演练（R5 方案A，协议 §6 旁路模式）：生产库先 WAL checkpoint 再整库复制副本，
     * 导出 → 加密 → 解密 → 恢复 → 双校验 → 复核导出一致，全程在副本上跑，生产库零写入。
     * 旧实现对生产库真实 DELETE+重插——导出→写回窗口内通知栏打卡 / 闹钟 / BootReceiver
     * 的任何写入都会被抹掉，且双快照都不含该行（丢数据、演练还报成功）。
     * 演练口令随机即弃，不落盘；副本用后即删；台账照旧登记 DRILL。
     */
    suspend fun drill(): DrillReport = withContext(Dispatchers.IO) {
        val now = backupNowIso()
        // WAL checkpoint 让主库文件自包含（-wal 日志并回主文件），副本才是完整快照；
        // checkpoint 属 SQLite 例行整理，不改库的逻辑内容
        runCatching { supportDb().query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() } }
        val src = context.getDatabasePath("ashkb.db")
        val name = "ashkb-drill-${java.util.UUID.randomUUID()}"
        val drillDb = androidx.room.Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        try {
            src.copyTo(context.getDatabasePath(name), overwrite = true)
            val copy = drillDb.openHelper.writableDatabase
            // 1. 副本导出
            val before = BackupEngine.export(copy, now)
            // 2. 加密 → 解密（证明加密链路）
            val drillPass = "drill-${java.util.UUID.randomUUID()}"
            // 演练口令随机即弃，无恢复码槽（单口令槽）；v3 格式——演练走的就是生产加密路径
            val bytes = VaultCipher.encryptV3(vaultKeyOrThrow(), drillPass.toCharArray(), null, before.payload,
                BackupEngine.schemaVersion(copy), now)
            val decrypted = VaultCipher.decrypt(drillPass.toCharArray(), bytes)
            // 3. 副本上恢复写入 + 双校验
            // v1.3.13（P1-6）：演练必须走用户默认的完整回滚语义——旧写法走 MERGE_TABLES，
            // 副本上「备份里包含的表」与导出时一致所以侥幸通过，却把 MERGE 的真实问题
            // （本地多出的行导致整表摘要比对失败）挡在演练之外，演练结果不可信。
            val verify = BackupEngine.restore(
                context, copy, decrypted.payload, BackupEngine.RestoreMode.FULL_ROLLBACK,
            )
            // 4. 复核：副本重新导出与首次导出逐字节比对
            val after = BackupEngine.export(copy, now)
            val roundtripOk = before.payload == after.payload
            val detail = buildString {
                append(
                    context.getString(
                        R.string.backup_detail_drill_chain,
                        if (verify.rowsOk) "✓" else "✗", if (roundtripOk) "✓" else "✗",
                        before.tableCount, before.rowTotal,
                    )
                )
                if (!verify.rowsOk) {
                    val sep = context.getString(R.string.backup_list_separator)
                    val issues = verify.rowIssues.take(3).joinToString(sep) { it.text(context) }
                    append(context.getString(R.string.backup_detail_drill_issue, issues))
                }
            }
            // 5. 台账照旧登记 DRILL（生产库唯一写入，放在比对之后）
            log(LedgerType.DRILL, verify.rowsOk && roundtripOk, "drill", null,
                before.rowTotal, verify.rowsOk, detail)
            DrillReport(before.rowTotal, before.tableCount, roundtripOk, detail)
        } finally {
            runCatching { drillDb.close() }
            listOf(name, "$name-wal", "$name-shm").forEach {
                runCatching { context.getDatabasePath(it).delete() }
            }
        }
    }

    // ======================= 档案 JSON（模块导出） =======================

    /**
     * 健康档案明文 JSON（换机建档导入用，协议 §3 模块导出）。
     *
     * v1.2.10（审查第二批 §5-HIGH-4）：**导出字段从 8 个补到 15 个**。
     *
     * 原先只写 8 键，而 [com.ashkb.app.data.entity.Profile] 有 20 个字段。漏掉的那几个里
     * 有一个不是「少带点信息」，而是**功能性失效**：`spine_mobility` 是
     * `domain/ExerciseEngine.kt` 的 `cervicalInvolved(spineMobility)` 的唯一输入，
     * 只认 `moderate` / `severe`——漏了它，换机之后颈椎禁忌动作的黑榜**静默失效**
     * （不报错、不提示，只是不再过滤）。其余几个（合并症 / 生活方式 / 紧急卡两段文字 /
     * 体重目标区间）同样只在「换机建档」这一条路径上丢，用户要到下次打开对应页面才发现。
     *
     * 仍然**不导出**的 3 个：`id` / `created_at` / `updated_at`（时间戳由导入侧按导入时刻重新生成）。
     *
     * ⚠️ 2026-12-03 更正：`ui_mode` / `minimal_since` 曾在此被列为「不导出」，但 v1.2.11（A04）
     * 起两者**已经导出**（见下方 `put("ui_mode", …)`）——少了它们，「导入一份档案」在极简期
     * 用户眼里等于界面突然变回完整模式。这条注释因此从「20 个字段只导 15 个」更正为
     * **20 个字段导出 17 个**。
     *
     * ⚠️ 作用域：**只有这条档案 JSON 通道**会受字段清单影响。整库加密备份 / 恢复
     * （本地 `.ashkb`、WebDAV、恢复）走的是全表载荷，20 个字段一个不少。
     */
    suspend fun exportProfileJson(): String = withContext(Dispatchers.IO) {
        val o = JSONObject()
        o.put("format", "ashkb-profile")
        // v1.2.11（缺陷工单 A04）：**显式格式版本**。
        //
        // 没有版本号的 JSON 只能靠「有没有这个键」猜年代，而「缺键」在语义上是二义的：
        // 可能是「旧版本导出的、本来就没有这一列」，也可能是「这个字段当时是空的」。
        // 有了版本号，导入侧才能区分「旧文件 → 缺键保原值」与「新文件 → 缺键就是空」。
        // 读到不带 `format_version` 的文件一律按 v1 处理（历史文件全部属于这一代）。
        o.put("format_version", PROFILE_JSON_VERSION)
        o.put("exported_at", backupNowIso())
        db.profileDao().get()?.let { p ->
            o.put("profile", JSONObject().apply {
                put("display_name", p.displayName)
                put("diagnosis", p.diagnosis)
                p.diagnoseYear?.let { put("diagnose_year", it) }
                put("hla_b27", p.hlaB27)
                put("disease_stage", p.diseaseStage)
                p.spineMobility?.let { put("spine_mobility", it) }
                p.sacroiliitisGrade?.let { put("sacroiliitis_grade", it) }
                p.comorbidities?.let { put("comorbidities", it) }
                p.allergies?.let { put("allergies", it) }
                p.lifestyle?.let { put("lifestyle", it) }
                p.emergencyBloodType?.let { put("emergency_blood_type", it) }
                p.emergencyMedSummary?.let { put("emergency_med_summary", it) }
                p.emergencyNote?.let { put("emergency_note", it) }
                p.weightTargetLow?.let { put("weight_target_low", it) }
                p.weightTargetHigh?.let { put("weight_target_high", it) }
                // v1.2.11（缺陷工单 A04）：档案自身的模式字段此前也没导出。
                // `uiMode` 决定界面是否处于极简模式，`minimalSince` 是它的进入时刻——
                // 少了它们，「导入一份档案」在极简期用户眼里等于「界面突然变回完整模式」。
                put("ui_mode", p.uiMode)
                p.minimalSince?.let { put("minimal_since", it) }
            })
        }
        val meds = db.medicationDao().listActive()
        val arr = org.json.JSONArray()
        meds.forEach { m ->
            arr.put(JSONObject().apply {
                put("name", m.name)
                m.brandName?.let { put("brand_name", it) }
                put("name_key", m.nameKey)
                put("med_class", m.medClass)
                // v1.2.11（缺陷工单 A04）：导出补齐 Medication 的**全部**持久化字段。
                //
                // 此前只导 14 个键，漏掉 `riskTags` / `doseState` / `taperNote` / `prnReason` /
                // `duration` / 注射部位状态 / `storage` / `takeWithFood` / 核对状态。后果是
                // 「导出再导入」这个动作**本身会丢数据**：风险标签没了、减量计划没了、
                // 注射轮换的部位记录被重置、饭前饭后提示消失——而用户以为自己只是备份了一下。
                m.riskTags?.let { put("risk_tags", it) }
                put("route", m.route)
                put("dose", m.dose)
                put("frequency", m.frequency)
                m.doseState?.let { put("dose_state", it) }
                m.taperNote?.let { put("taper_note", it) }
                m.prnReason?.let { put("prn_reason", it) }
                m.takeTimes?.let { put("take_times", it) }
                m.weeklyWeekday?.let { put("weekly_weekday", it) }
                m.weeklyWeekday2?.let { put("weekly_weekday2", it) }
                m.duration?.let { put("duration", it) }
                put("start_date", m.startDate)
                m.endDate?.let { put("end_date", it) }
                m.injCycleDays?.let { put("inj_cycle_days", it) }
                m.injSites?.let { put("inj_sites", it) }
                m.injLastSite?.let { put("inj_last_site", it) }
                m.storage?.let { put("storage", it) }
                m.takeWithFood?.let { put("take_with_food", it) }
                put("check_doctor_told", m.checkDoctorTold)
                put("check_leaflet_read", m.checkLeafletRead)
                m.interactionCheckDate?.let { put("interaction_check_date", it) }
                m.notes?.let { put("notes", it) }
            })
        }
        o.put("medications", arr)
        o.toString(2)
    }

    /**
     * 导入档案 JSON。
     *
     * v1.2.10（审查第二批 §5-HIGH-4）：补上新增的 7 个字段，并统一「缺键即保原值」的写法。
     *
     * **为什么是「缺键保原值」而不是「缺键写默认」**：旧版本导出的 JSON 里根本没有这些键
     * （它们是分批加进导出清单的），而导入是 upsert 整行——若把缺键读成默认值，
     * 用一份旧 JSON 导入就会把**本机已经填好的**合并症、生活方式、紧急卡备注、体重目标
     * 全部清空。用户看到的是「导入一份三个月前的档案，最近补的资料全没了」。
     * `existing?.x` 作兜底正是为此；而**新机（`existing == null`）**时兜底自然是 null，
     * 落到 Profile 的列默认值，也是正确行为。
     */
    suspend fun importProfileJson(json: String): Pair<String, Int> = withContext(Dispatchers.IO) {
        val root = JSONObject(json)
        if (root.optString("format") != "ashkb-profile")
            throw BackupEngine.BackupException(context.getString(R.string.backup_err_profile_json_format))
        // v1.2.11（缺陷工单 A04）：读格式版本。不带这个键的文件一律按 v1（历史文件）。
        //
        // v1 与 v2 的差别**只在缺键语义**：v1 的缺键意味着「那一代还没导这个字段」，
        // 必须保原值；v2 的缺键意味着「这个字段就是空的」，必须写成 null。用同一套兜底
        // 处理两代文件，二者必错其一。
        val isV2 = root.optInt("format_version", 1) >= PROFILE_JSON_VERSION
        // v1 的兜底：缺键保原值；v2 的兜底：缺键即空值。
        fun keep(old: String?): String? = if (isV2) null else old
        val existing = db.profileDao().get()
        val po = root.optJSONObject("profile")
            ?: throw BackupEngine.BackupException(context.getString(R.string.backup_err_profile_json_section))
        // v1.2.11（缺陷工单 A04）：**整个导入包一个事务**。
        //
        // 缺陷原状：`profileDao().upsert()` 与逐条 `upsertImportedMedication()` 是分离的写，
        // 中途抛异常（某支药缺 `name`、磁盘满、进程被杀）就留下「档案已换、药单只写了一半」
        // 的半完成状态，而用户看到的是导入失败——他会再导入一次，于是药单里出现重复。
        // 工单要求「任一药品非法则全部回滚」，事务是唯一能做到这件事的手段。
        // v1.3.8（B11）：展示字段 / hla_b27 也走 pickText——旧代码 getString 遇缺键或显式 null 直接抛，
        // optString 遇显式 null 则得到字面量 "null"。枚举类字段一律先过白名单（见 [canonicalChoice]）。
        val displayName = pickText(po, "display_name", isV2, existing?.displayName).orEmpty()
        val diagnosis = pickText(po, "diagnosis", isV2, existing?.diagnosis).orEmpty()
        // R1：旧档案 JSON 的 active 归一化为 controlled（与迁移 v7→v8 同义）；其余值必须命中白名单。
        val stageRaw = pickText(po, "disease_stage", isV2, existing?.diseaseStage)?.let {
            if (it == "active") "controlled" else it
        }
        val profile = (existing ?: com.ashkb.app.data.entity.Profile(
            id = 1, displayName = displayName, diagnosis = diagnosis,
            createdAt = backupNowIso(), updatedAt = backupNowIso(),
        )).copy(
            displayName = displayName,
            diagnosis = diagnosis,
            diagnoseYear = pickInt(po, "diagnose_year", isV2, existing?.diagnoseYear),
            hlaB27 = pickText(po, "hla_b27", isV2, existing?.hlaB27) ?: "unknown",
            diseaseStage = canonicalChoice(context, "disease_stage", stageRaw, DISEASE_STAGES, "unknown")!!,
            // v1.2.10（§5-HIGH-4）：颈椎门控的唯一输入，缺键必须保原值——写默认 null 等于
            // 「导入一次旧档案就把颈椎黑榜重新打开」（ExerciseEngine.cervicalInvolved 只认 moderate/severe）
            // v1.2.11（A04）：v2 文件里缺键就是「用户清空了它」，必须写 null。
            // 旧写法 `ifBlank { existing?.x }` 对 v2 是错的——它会把用户刻意清空的值复活。
            // 判据收进 [pickText]，每个字段变成一次调用（原来每个 `?:`/`ifBlank` 都算一个分支）。
            spineMobility = pickText(po, "spine_mobility", isV2, existing?.spineMobility),
            sacroiliitisGrade = pickText(po, "sacroiliitis_grade", isV2, existing?.sacroiliitisGrade),
            comorbidities = pickText(po, "comorbidities", isV2, existing?.comorbidities),
            allergies = pickText(po, "allergies", isV2, existing?.allergies),
            lifestyle = pickText(po, "lifestyle", isV2, existing?.lifestyle),
            emergencyBloodType = pickText(po, "emergency_blood_type", isV2, existing?.emergencyBloodType),
            emergencyMedSummary = pickText(po, "emergency_med_summary", isV2, existing?.emergencyMedSummary),
            emergencyNote = pickText(po, "emergency_note", isV2, existing?.emergencyNote),
            uiMode = canonicalChoice(context, "ui_mode", pickText(po, "ui_mode", isV2, existing?.uiMode), UI_MODES, "normal")!!,
            minimalSince = pickText(po, "minimal_since", isV2, existing?.minimalSince),
            // 体重目标是 Double?：不能用 optString（"72.5" 变字符串再解析会引入第二条解析路径），
            // 用 has() 判存在 + getDouble，语义与上面的 ifBlank 兜底一致
            weightTargetLow = pickDouble(po, "weight_target_low", isV2, existing?.weightTargetLow),
            weightTargetHigh = pickDouble(po, "weight_target_high", isV2, existing?.weightTargetHigh),
        )
        var medCount = 0
        db.withTransaction {
            db.profileDao().upsert(profile)
            root.optJSONArray("medications")?.let { arr ->
                val now = backupNowIso()
                for (i in 0 until arr.length()) {
                    upsertImportedMedication(arr.getJSONObject(i), now, isV2, i + 1)
                    medCount++
                }
            }
        }
        log(LedgerType.EXPORT, true, "import-profile", null, medCount, null,
            context.getString(R.string.backup_detail_profile_import))
        Pair(profile.displayName, medCount)
    }

    /**
     * v1.2.10（审查第二批 §5-MEDIUM-6）：导入一支药——**同名药复用 id**。
     *
     * 抽成独立函数有两个理由：① 让 [importProfileJson] 的主干只剩「读 JSON → 走一遍」，
     * 复杂度不随导入字段的增加而增长；② 复用 id 这条规则本身需要被单独读到（见
     * [com.ashkb.app.data.db.MedicationDao.activeByNameKey] 的 KDoc）。
     *
     * 复用 id 时**保留 `createdAt`**：药单按 `created_at` 排序，若每次导入都刷新它，
     * 「导入一份档案」会让药单顺序整体重排。`createdAt` 是身份的一部分，跟着 id 走。
     * 其余字段按 JSON 覆盖——导入的语义是「以这份档案为准」，不是「补空白」。
     */
    /**
     * v1.2.11（缺陷工单 A04）：按**格式版本**取一个可选文本字段。
     *
     * 三个分支各自对应一种真实情形，缺一不可：
     * · 键存在 → 用文件里的值（空串视为「没有值」，与 `ifBlank` 口径一致）；
     * · 键缺席 + v2 文件 → 用户在新版本里刻意清空，写 null；
     * · 键缺席 + v1 文件 → 那一代还没导这个字段，**保本机原值**。
     *
     * 抽出来的理由不是「好看」，是 detekt：内联写法每个字段要 2–3 个分支，
     * 十几个字段一叠就把 `importProfileJson` / `upsertImportedMedication` 顶过复杂度阈值 15，
     * 而这两个函数本身是「字段清单」不是「算法」——复杂度该落在判据函数里，不在清单里。
     */
    private fun pickText(o: JSONObject, key: String, isV2: Boolean, old: String?): String? {
        // v1.3.8（B11）：显式 null（JSONObject.NULL）按「键存在但值为空」处理，旧代码 optString 会得到字面量 "null"
        if (!o.has(key) || o.isNull(key)) return if (isV2) null else old
        return o.optString(key).ifBlank { if (isV2) null else old }
    }

    /** 同 [pickText]，用于可空浮点（体重目标这类）。 */
    private fun pickDouble(o: JSONObject, key: String, isV2: Boolean, old: Double?): Double? =
        if (o.has(key) && !o.isNull(key)) o.getDouble(key) else if (isV2) null else old
    /** 同 [pickText]，用于可空整数（`weekly_weekday` 这类）。 */
    private fun pickInt(o: JSONObject, key: String, isV2: Boolean, old: Int?): Int? =
        if (o.has(key) && !o.isNull(key)) o.getInt(key) else if (isV2) null else old

    /**
     * 同 [pickText]，用于**非空** Boolean（`checkDoctorTold` / `checkLeafletRead`）。
     *
     * 与其它字段的差别：Boolean 没有「空」这个状态，v1 文件缺键时必须落回本机原值
     * （否则「导入一次旧档案」会把两条 R03 待办打回未勾选）；v2 文件缺键才是 false。
     */
    private fun pickBool(o: JSONObject, key: String, isV2: Boolean, old: Boolean?): Boolean =
        if (o.has(key) && !o.isNull(key)) o.getBoolean(key) else if (isV2) false else old ?: false



    private suspend fun upsertImportedMedication(m: JSONObject, now: String, isV2: Boolean, index: Int) {
        // v1.3.8（B11）：缺药品名不再抛裸 JSONException，给用户可读的违规说明（事务整体回滚，本机数据不动）
        val rawName = optionalText(m, "name").orEmpty().trim()
        if (rawName.isEmpty()) throw BackupEngine.BackupException(
            context.getString(R.string.backup_err_profile_json_med_name, index),
            resId = R.string.backup_err_profile_json_med_name,
            resArgs = listOf(index),
        )
        val nameKey = optionalText(m, "name_key")?.ifBlank { null } ?: rawName.lowercase()
        val existing = db.medicationDao().activeByNameKey(nameKey)
        db.medicationDao().upsert(
            com.ashkb.app.data.entity.Medication(
                id = existing?.id ?: Ids.new("med"),
                name = rawName,
                brandName = optionalText(m, "brand_name")?.ifBlank { null },
                nameKey = nameKey,
                medClass = canonicalChoice(context, "med_class", optionalText(m, "med_class"), MED_CLASSES, "OTHER")!!,
                route = canonicalChoice(context, "route", optionalText(m, "route"), MED_ROUTES, "oral")!!,
                dose = optionalText(m, "dose").orEmpty(),
                frequency = canonicalChoice(context, "frequency", optionalText(m, "frequency"), MED_FREQUENCIES, "DAILY")!!,
                // v1.2.11（A04）：v2 文件里这些键缺席即「空」，v1 文件里缺席是「那一代没有这列」。
                // 同名字药在 v1 导入时不能因为新字段缺失就把本机已有的风险标签/减量计划清掉。
                // 判据全部收进 [pickText] / [pickInt]，这里只剩「键名 + 兜底值」两张清单。
                riskTags = pickText(m, "risk_tags", isV2, existing?.riskTags),
                doseState = pickText(m, "dose_state", isV2, existing?.doseState),
                taperNote = pickText(m, "taper_note", isV2, existing?.taperNote),
                prnReason = pickText(m, "prn_reason", isV2, existing?.prnReason),
                takeTimes = pickText(m, "take_times", isV2, existing?.takeTimes),
                weeklyWeekday = pickInt(m, "weekly_weekday", isV2, existing?.weeklyWeekday),
                weeklyWeekday2 = pickInt(m, "weekly_weekday2", isV2, existing?.weeklyWeekday2),
                duration = pickText(m, "duration", isV2, existing?.duration),
                startDate = pickText(m, "start_date", isV2, existing?.startDate)
                    ?: LocalDate.now().toString(),
                endDate = pickText(m, "end_date", isV2, existing?.endDate),
                // v1.2.10（审查 M1）：导入侧也要钳——这份 JSON 可能来自手改、来自更早的版本、
                // 或来自一台表单不设下界的设备。`0` 落库后这支药会从今日卡与所有提醒里消失。
                injCycleDays = if (m.has("inj_cycle_days") && !m.isNull("inj_cycle_days")) {
                    ScheduleCalc.clampCycleDays(m.getInt("inj_cycle_days"))
                } else {
                    null
                },
                injSites = pickText(m, "inj_sites", isV2, existing?.injSites),
                injLastSite = pickText(m, "inj_last_site", isV2, existing?.injLastSite),
                storage = pickText(m, "storage", isV2, existing?.storage),
                takeWithFood = pickText(m, "take_with_food", isV2, existing?.takeWithFood),
                // 两个勾选框是 Boolean（非空）：v1 文件没有这两个键，必须保原值，否则
                // 「导入一次旧档案」会把「已告知医生 / 已读说明书」两条 R03 待办打回未勾选。
                checkDoctorTold = pickBool(m, "check_doctor_told", isV2, existing?.checkDoctorTold),
                checkLeafletRead = pickBool(m, "check_leaflet_read", isV2, existing?.checkLeafletRead),
                interactionCheckDate = pickText(m, "interaction_check_date", isV2, existing?.interactionCheckDate),
                notes = pickText(m, "notes", isV2, existing?.notes),
                createdAt = existing?.createdAt ?: now, updatedAt = now,
            )
        )
    }

    suspend fun logExportJson(fileName: String, rows: Int) {
        log(LedgerType.EXPORT, true, "local", fileName, rows, null,
            context.getString(R.string.backup_detail_profile_export))
    }

    suspend fun logFailed(type: LedgerType, target: String, msg: String) {
        log(type, false, target, null, null, null, msg)
    }

    // ======================= 附件同步（v1.0.35） =======================
    //
    // 逐个附件加密上传到 ashkb/attachments/<日期>/<附件id>.enc（不打包）。
    // 与 DB 备份**分开操作**：DB 备份有 120s 超时，附件几百 MB 远超，混在一起必然失败。

    /** UI 透传：同步开关（存 prefs，非密钥） */
    fun attachmentSyncEnabled(): Boolean = attachments.isSyncEnabled()

    fun setAttachmentSyncEnabled(on: Boolean) = attachments.setSyncEnabled(on)

    fun observeAttachmentSyncCounts(): Flow<AttachmentSyncCounts> = attachments.observeSyncCounts()

    suspend fun attachmentLocalBytes(): Long = attachments.totalBytes()

    data class AttachmentSyncProgress(val phase: String, val done: Int, val total: Int, val failed: Int)

    data class AttachmentSyncResult(
        val uploaded: Int,
        val deletedRemote: Int,
        /** 本地文件已丢失且无远端副本——无从上传（如从旧备份恢复后的空壳行） */
        val noLocal: Int,
        val failed: Int,
        val detail: String,
    )

    /**
     * 批量补传 + 清理待删远端。
     *
     * 幂等：已上传的天然不在队列里；中途失败保留已完成部分，重跑继续。
     * 刻意不做上传后回读（逐个回读流量翻倍），改为记录本地密文 SHA-256 供后续校验。
     */
    suspend fun syncAttachments(
        onProgress: (AttachmentSyncProgress) -> Unit = {},
    ): AttachmentSyncResult = withContext(Dispatchers.IO) {
        if (!attachments.isSyncEnabled()) throw WebDavClient.DavException(context.getString(R.string.backup_err_attach_sync_off))
        val (url, user, pass) = webdavConfig()
        if (url.isBlank()) throw WebDavClient.DavException(context.getString(R.string.backup_err_no_webdav))
        requireHttps(url)
        val client = WebDavClient(url, user, pass, context)
        val vaultKey = vaultKeyOrThrow()

        // 1. 先清墓碑：释放服务器空间，也让「删除」尽快闭环
        val tc = clearTombstones(client)
        var failed = tc.failed

        // 2. 补传
        val pending = attachments.pendingUpload()
        var uploaded = 0
        var noLocal = 0
        val ensured = mutableSetOf<String>()
        onProgress(AttachmentSyncProgress(context.getString(R.string.backup_stage_attach_prepare), 0, pending.size, failed))
        pending.forEachIndexed { idx, a ->
            onProgress(AttachmentSyncProgress(context.getString(R.string.backup_stage_attach_uploading), idx, pending.size, failed))
            val plain = attachments.readLocal(a)
            if (plain == null) { noLocal++; return@forEachIndexed }
            val folder = AttachmentPath.folderOf(a.createdAt)
            // 每个日期目录只确保一次（MKCOL 幂等，但没必要重复往返）
            if (ensured.add(folder)) runCatching { client.ensureAttachmentDir(folder) }
            val blob = VaultCipher.encryptBlob(vaultKey, plain, a.id)
            val remote = AttachmentPath.remotePathOf(a.createdAt, a.id)
            runCatching { client.uploadAttachment(remote, blob) }
                .onSuccess { attachments.markUploaded(a.id, remote, BackupEngine.sha256Hex(blob)); uploaded++ }
                .onFailure { failed++ }
        }
        onProgress(AttachmentSyncProgress(context.getString(R.string.backup_stage_attach_done), pending.size, pending.size, failed))

        val detail = context.getString(
            R.string.backup_detail_attach_upload, uploaded, pending.size, tc.deleted, tc.total
        ) +
            if (noLocal > 0) context.getString(R.string.backup_detail_attach_local_missing, noLocal) else "" +
            if (failed > 0) context.getString(R.string.backup_detail_attach_failed, failed) else ""
        log(LedgerType.ATTACH, failed == 0, "webdav", null, uploaded, failed == 0, detail)
        AttachmentSyncResult(uploaded, tc.deleted, noLocal, failed, detail)
    }

    /** 清理墓碑（本地已删、待远端清理）；远端 404 视为已不存在（幂等）。 */
    private suspend fun clearTombstones(client: WebDavClient): TombstoneClear {
        val tombstones = attachments.pendingRemoteDelete()
        var deleted = 0
        var failed = 0
        tombstones.forEach { a ->
            val p = a.remotePath
            if (p == null) {
                attachments.hardDelete(a.id) // 从未上传过，无需远端清理
                return@forEach
            }
            runCatching { client.deleteAttachment(p) }
                .onSuccess { attachments.hardDelete(a.id); deleted++ }
                .onFailure { failed++ }
        }
        return TombstoneClear(deleted, tombstones.size, failed)
    }

    private data class TombstoneClear(val deleted: Int, val total: Int, val failed: Int)

    // ======================= 附件远端校验（v1.0.36） =======================

    data class AttachmentVerifyResult(
        /** 服务器上扫描到的附件文件数 */
        val remoteCount: Int,
        /** 本次补传成功数 */
        val uploaded: Int,
        /** 本地有记录但远端缺失的应补传总数 */
        val missingTotal: Int,
        /** 本次由用户显式确认后删除的远端多余文件数；[verifyAttachments] 本身恒为 0（v1.3.13，P0-3） */
        val orphanDeleted: Int,
        /** 远端多余文件总数（本地无记录）——只列出，不再自动删除（v1.3.13，P0-3） */
        val orphanTotal: Int,
        /** 本地文件已丢失、无从补传的数量 */
        val noLocal: Int,
        val failed: Int,
        val detail: String,
        /** 远端多余的附件路径清单（未删除）；由界面展示、用户确认后交给 [deleteRemoteOrphans] */
        val orphanPaths: List<String> = emptyList(),
    )

    /**
     * v1.0.36：远端校验与补传。
     *
     * 比对服务器上 `ashkb/attachments/` 的实际文件集与本地记录的 `remote_path`：
     *  ① 本地有记录、远端缺失 → 重新上传（远端被手动删除的情形）
     *  ② 远端有文件、本地无记录 → 清理（换机残留 / 本地已删；坚果云回收站可找回）
     * 顺带收尾墓碑行。**只处理 `AttachmentPath.isManagedRemotePath` 认可的形状**，
     * 目录下其它文件（非日期目录、非 `.enc`）一律不碰。
     */
    suspend fun verifyAttachments(
        onProgress: (AttachmentSyncProgress) -> Unit = {},
    ): AttachmentVerifyResult = withContext(Dispatchers.IO) {
        if (!attachments.isSyncEnabled()) throw WebDavClient.DavException(context.getString(R.string.backup_err_attach_sync_off))
        val (url, user, pass) = webdavConfig()
        if (url.isBlank()) throw WebDavClient.DavException(context.getString(R.string.backup_err_no_webdav))
        requireHttps(url)
        val client = WebDavClient(url, user, pass, context)
        val vaultKey = vaultKeyOrThrow()

        onProgress(AttachmentSyncProgress(context.getString(R.string.backup_stage_attach_list), 0, 0, 0))
        val remote = client.listAttachmentRemotePaths()

        val rows = attachments.withRemotePath()
        val plan = AttachmentPath.reconcile(rows.mapNotNull { it.remotePath }.toSet(), remote)

        var failed = 0

        // ① 补传：本地有记录、远端缺失（远端被手动删掉 / 换机后未传全）
        val byPath = rows.associateBy { it.remotePath }
        val missing = plan.missing.toList()
        var uploaded = 0
        var noLocal = 0
        val ensured = mutableSetOf<String>()
        missing.forEachIndexed { idx, path ->
            onProgress(AttachmentSyncProgress(context.getString(R.string.backup_stage_attach_reupload), idx, missing.size, failed))
            val a = byPath[path] ?: return@forEachIndexed
            val plain = attachments.readLocal(a)
            if (plain == null) { noLocal++; return@forEachIndexed }
            val folder = AttachmentPath.folderOf(a.createdAt)
            if (ensured.add(folder)) runCatching { client.ensureAttachmentDir(folder) }
            val blob = VaultCipher.encryptBlob(vaultKey, plain, a.id)
            runCatching { client.uploadAttachment(path, blob) }
                .onSuccess { attachments.markUploaded(a.id, path, BackupEngine.sha256Hex(blob)); uploaded++ }
                .onFailure { failed++ }
        }

        // ② 远端多余文件：只报告，**不删除**（v1.3.13，P0-3）。
        // 旧实现在 24 小时保护期一过就把「远端有、本地无记录」的文件永久 DELETE：恢复较旧备份后，
        // 备份时点之后新增的真实附件在本地已无记录，24 小时后点一次校验就没了；多设备共用同一
        // WebDAV 时也会互删对方新增的附件。现在只列出清单，由用户在界面上明确确认后调用
        // [deleteRemoteOrphans] 才删，默认永不自动删远端附件。
        val orphans = plan.orphans.toList()

        // ③ 收尾墓碑（远端已确认不在 → 物理删行）
        failed += clearTombstones(client).failed

        onProgress(AttachmentSyncProgress(context.getString(R.string.backup_stage_remote_verify_done), 0, 0, failed))
        val detail = context.getString(
            R.string.backup_detail_remote_verify, remote.size, uploaded, missing.size, orphans.size
        ) +
            if (noLocal > 0) context.getString(R.string.backup_detail_remote_local_missing, noLocal) else "" +
            if (failed > 0) context.getString(R.string.backup_detail_attach_failed, failed) else ""
        log(LedgerType.ATTACH, failed == 0, "webdav", null, uploaded, failed == 0,
            context.getString(R.string.backup_detail_remote_verify_prefix, detail))
        AttachmentVerifyResult(remote.size, uploaded, missing.size, 0, orphans.size, noLocal,
            failed, detail, orphans)
    }

    /** v1.3.13（P0-3）：[deleteRemoteOrphans] 的返回值。 */
    data class OrphanDeleteResult(
        /** 本次真正删除成功的文件数 */
        val deleted: Int,
        /** 删除失败的文件数 */
        val failed: Int,
        /** 删除后仍留在远端、仍属「本地无记录」的路径（供界面继续列出） */
        val remaining: List<String>,
    )

    /**
     * v1.3.13（P0-3）：**仅在用户明确确认后**删除远端多余附件。
     *
     * 安全约束（任何一条不满足就不删）：
     *  1. 路径必须是 [AttachmentPath.isManagedRemotePath] 认可的形状（不碰目录下其它文件）；
     *  2. 重新拉取远端清单，只删「此刻仍在远端」的路径；
     *  3. 重新读本地记录，只删「此刻本地仍无记录」的路径——校验与确认之间若恢复过备份、
     *     或同步刚补传了某条记录，对应文件不会被误删。
     * 不碰本地数据库、不碰墓碑行。
     */
    suspend fun deleteRemoteOrphans(paths: List<String>): OrphanDeleteResult = withContext(Dispatchers.IO) {
        if (paths.isEmpty()) return@withContext OrphanDeleteResult(0, 0, emptyList())
        val (url, user, pass) = webdavConfig()
        if (url.isBlank()) throw WebDavClient.DavException(context.getString(R.string.backup_err_no_webdav))
        requireHttps(url)
        val client = WebDavClient(url, user, pass, context)
        val remote = client.listAttachmentRemotePaths()
        val known = attachments.withRemotePath().mapNotNull { it.remotePath }.toSet()
        val targets = paths.filter { AttachmentPath.isManagedRemotePath(it) && it in remote && it !in known }
        val deletedPaths = mutableSetOf<String>()
        var failed = 0
        targets.forEach { path ->
            runCatching { client.deleteAttachment(path) }
                .onSuccess { deletedPaths.add(path) }
                .onFailure { failed++ }
        }
        val stillRemote = runCatching { client.listAttachmentRemotePaths() }.getOrNull()
        val remaining = targets.filter { it !in deletedPaths && (stillRemote == null || it in stillRemote) }
        OrphanDeleteResult(deletedPaths.size, failed, remaining)
    }

    /**
     * 懒下载：本地文件缺失但已有远端副本时，按需拉回并解密。
     *
     * @return `null` = 本地已可用（原本就在 / 刚取回）；非 null = 失败原因对应的**文案资源 id**
     *   （v1.0.86 批次 11：原来只返回 Boolean，超限与"云端没有"共用一句笼统提示，用户
     *   无从知道是文件太大还是网络问题——D6 要求超限必须给出可诊断的错误）。
     */
    suspend fun downloadAttachmentIfMissing(a: CheckupAttachment): Int? = withContext(Dispatchers.IO) {
        if (attachments.hasLocalFile(a)) return@withContext null
        val remote = a.remotePath ?: return@withContext R.string.attach_download_failed
        val (url, user, pass) = webdavConfig()
        if (url.isBlank()) return@withContext R.string.attach_download_failed
        requireHttps(url)
        val vaultKey = vaultKeys.current() ?: return@withContext R.string.attach_download_failed
        runCatching {
            val blob = WebDavClient(url, user, pass, context).downloadAttachment(remote)
            // v1.3.15（P3-7）：上传时记录了密文 SHA-256；懒下载回读后必须核对，
            // 截断/被替换的远端附件不能写进本地缓存冒充原件。
            val expected = a.remoteSha256?.trim()
            if (!expected.isNullOrEmpty() &&
                !expected.equals(BackupEngine.sha256Hex(blob), ignoreCase = true)
            ) throw AttachmentContentMismatchException()
            val plain = VaultCipher.decryptBlob(vaultKey, blob, a.id)
            attachments.writeLocal(a, plain)
        }.fold(
            onSuccess = { null },
            onFailure = { e ->
                // 超限单独报：这是唯一"重试也没用、必须换一份或调上限"的失败分支，
                // 笼统的"云端未找到该附件，或网络异常"会把用户引到错误的排查方向。
                if (e is AttachmentContentMismatchException) R.string.attach_download_corrupt
                else if (e is WebDavClient.DavResponseTooLargeException) R.string.attach_download_too_large
                else R.string.attach_download_failed
            },
        )
    }
}

/** v1.3.15（P3-7）：远端下载的附件密文与上传时记录的 SHA-256 不一致。 */
private class AttachmentContentMismatchException : Exception()

/**
 * v1.3.8（B11）：字符串枚举字段白名单校验（大小写不敏感，落库用 canonical 名）。
 * 非法值（手改 JSON、别的版本、拼写错误）不再原样入库——那些值在界面 / 引擎里会被静默当成别的含义。
 * 放在类外是因为 BackupRepository 的函数数已触到 detekt `TooManyFunctions` 阈值（40）；本函数是纯判据、不碰实例状态。
 */
private fun canonicalChoice(
    context: Context,
    field: String,
    raw: String?,
    allowed: Set<String>,
    fallback: String?,
): String? {
    val value = raw?.trim()
    if (value.isNullOrEmpty()) return fallback
    return allowed.firstOrNull { it.equals(value, ignoreCase = true) }
        ?: throw BackupEngine.BackupException(
            context.getString(R.string.backup_err_profile_json_field, field, value),
            resId = R.string.backup_err_profile_json_field,
            resArgs = listOf(field, value),
        )
}

/** v1.3.8（B11）：读一个可选字符串键；缺键或 JSON null 都返回 null（不把 null 变成字面量 "null"）。 */
private fun optionalText(o: JSONObject, key: String): String? =
    if (!o.has(key) || o.isNull(key)) null else o.optString(key)

/** v1.3.13：从类里挪到文件级，BackupRepository 成员函数数回到 detekt 阈值以内。 */
private fun backupNowIso(): String = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

/**
 * v1.3.15（P3-6）：备份 / pre-restore 快照先写同目录临时文件并 fsync，再原子改名。
 * 写到一半被杀不会留下被截断的「唯一退路」；失败时清理临时文件。
 */
internal fun writeAtomically(target: File, bytes: ByteArray) {
    val parent = target.parentFile ?: error("目标文件没有父目录：${target.name}")
    if (!parent.isDirectory && !parent.mkdirs()) error("无法创建目录：${parent.name}")
    val tmp = File(parent, ".${target.name}.tmp-${System.nanoTime()}")
    try {
        FileOutputStream(tmp).use { out ->
            out.write(bytes)
            out.fd.sync()
        }
        try {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    } finally {
        if (tmp.exists()) runCatching { tmp.delete() }
    }
}
