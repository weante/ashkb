package com.ashkb.app.data.repo

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.FileProvider
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.db.AttachmentSyncCounts
import com.ashkb.app.data.db.Ids
import com.ashkb.app.data.entity.CheckupAttachment
import com.ashkb.app.domain.AttachmentPath
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * v10（B10）：复诊附件归档——化验单 / 影像报告的拍照、相册图片或 PDF 存档。
 *
 * 文件落在应用内部存储 `filesDir/checkup_attachments/`（非缓存目录，不会被系统回收），
 * 数据库只存元数据（`checkup_attachments` 表）。
 *
 * ⚠️ **附件不随数据库备份**：`BackupEngine` 导出的是各表 JSON，不含二进制文件。
 * 换机恢复后附件需重新导入。这是为保住备份轻量（WebDAV 上传 120s 超时）的取舍。
 */
class AttachmentRepository(
    private val context: Context,
    /**
     * v1.2.20：可注入数据库，仅为单测。`AppDatabase.get(context)` 是进程级单例，
     * 而 Robolectric 的 legacy SQLite 影子把连接绑定到线程，多线程 Executor 下无法测
     * 级联删除的磁盘分支；测试注入一个单线程 Executor 的库即可复现真实语义。
     * 生产调用点（AshkbApplication）不传参，行为完全不变。
     */
    private val db: AppDatabase = AppDatabase.get(context),
) {

    private val dao = db.checkupAttachmentDao()

    private val syncPrefs: SharedPreferences =
        context.getSharedPreferences("sync_config", Context.MODE_PRIVATE)

    /** 上次发出的毫秒戳：同毫秒连续导入/拍照时靠内存内推进去重，跨进程同名由逐个 exists() 兜底。 */
    private var lastNameMillis = 0L

    @Synchronized
    internal fun newAttachmentFile(ext: String): File {
        var stamp = System.currentTimeMillis()
        if (stamp <= lastNameMillis) stamp = lastNameMillis + 1
        var file = File(dir(), "catt-$stamp.$ext")
        while (file.exists()) {
            stamp += 1
            file = File(dir(), "catt-$stamp.$ext")
        }
        lastNameMillis = stamp
        return file
    }

    companion object {
        /** 单文件上限 20 MB——防止用户误选超大视频/文件把内部存储塞满。 */
        const val MAX_BYTES = 20L * 1024 * 1024

        /**
         * v1.2.11（缺陷工单 C03）：有界复制的读缓冲。
         *
         * 8 KiB 是 Android 上 `Streams.copy` / `copyTo` 的默认块大小；保持一致是为了让
         * 正常文件的复制性能与改动前无异。
         */
        private const val COPY_BUFFER_BYTES = 8 * 1024

        private const val DIR = "checkup_attachments"
        private const val PREF_SYNC_ENABLED = "attachment_sync_enabled"

        /**
         * v1.2.21（F1）：文件名不合法时 `fileOf()` 返回的占位文件。
         *
         * 以 `.` 开头且从不被创建：`exists()` 恒为 false、`delete()` 无副作用、`readBytes()`
         * 返回 null——四条越界路径全部退化成「没有这个文件」。刻意用一个显眼的名字，
         * 排查脏数据时能一眼看出是哪条记录被挡下了。
         */
        private const val INVALID_LOCAL_NAME = ".invalid-attachment-name"

        /** 落盘文件名的扩展名长度上限（与 `AttachmentPath` 的校验口径一致）。 */
        private const val MAX_EXT_LEN = 5

        /** v1.3.9（C11）：JPEG（`FF D8 FF`）与 PNG（8 字节签名）的文件头魔数。 */
        private val JPEG_MAGIC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
        private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

        /** 识别 WebP / HEIC / HEIF 需要的最小文件头长度（`RIFF` / `ftyp` 布局到第 12 字节）。 */
        private const val MIME_SNIFF_BYTES = 12

        /** 4 字节 FourCC（`RIFF` / `ftyp`）与其 brand 在 12 字节文件头里的偏移。 */
        private const val FOURCC_LEN = 4
        private const val FTYP_BRAND_OFFSET = 8

        /** HEIC / HEIF 的 ftyp major brand（ISO/IEC 23008-12 与 Apple 的常见取值）。 */
        private val HEIC_BRANDS = setOf("heic", "heix", "heim", "heis", "hevc", "hevx", "hevm", "hevs")
        private val HEIF_BRANDS = setOf("mif1", "msf1")

        /**
         * v1.3.9（C11）：按**文件头魔数**识别相机实际写出的图片类型，不再无条件写死 `image/jpeg`。
         * 部分机型相机写 HEIC/HEIF（或用户拍成 PNG），把错的 MIME 存进去，分享/外部查看时
         * 接收方会按错误格式解码失败。认不出（或太短）的返回 null——调用方按「不是图片」拒绝。
         */
        internal fun sniffImageMime(file: File): String? {
            val head = ByteArray(MIME_SNIFF_BYTES)
            val n = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(-1)
            if (n < JPEG_MAGIC.size) return null
            if (startsWith(head, JPEG_MAGIC)) return "image/jpeg"
            if (n >= PNG_MAGIC.size && startsWith(head, PNG_MAGIC)) return "image/png"
            if (n < MIME_SNIFF_BYTES) return null
            return when {
                ascii(head, 0, FOURCC_LEN) == "RIFF" && ascii(head, FTYP_BRAND_OFFSET, FOURCC_LEN) == "WEBP" -> "image/webp"
                ascii(head, FOURCC_LEN, FOURCC_LEN) == "ftyp" -> heifMime(ascii(head, FTYP_BRAND_OFFSET, FOURCC_LEN))
                else -> null
            }
        }

        private fun startsWith(head: ByteArray, magic: ByteArray): Boolean =
            magic.indices.all { head[it] == magic[it] }

        private fun heifMime(brand: String): String? = when (brand) {
            in HEIC_BRANDS -> "image/heic"
            in HEIF_BRANDS -> "image/heif"
            else -> null
        }

        private fun ascii(b: ByteArray, off: Int, len: Int): String = String(b, off, len, Charsets.US_ASCII)

        /**
         * v1.2.11（缺陷工单 C03）：**有界复制**——最多读 `MAX_BYTES + 1` 字节就停手。
         *
         * 为什么不能沿用 `input.copyTo(out)`：它会把整个文件**先完整落盘**，之后才检查大小。
         * 用户误选一个 2 GB 的视频时，这 2 GB 会真真切切写进内部存储，在低端机上可能直接
         * 写满磁盘、把应用的其他文件挤爆；即便后来删掉，也已经付出了一次全量写的代价。
         * 多读 1 字节是判据的关键：读到 `MAX_BYTES + 1` 才说明「确实超限」，
         * 而恰好 `MAX_BYTES` 的合法文件读满即止、不会被误判为超限。
         *
         * @return 实际写入字节数；`> MAX_BYTES` 表示超限（调用方负责删文件）。
         */
        internal fun copyBounded(input: java.io.InputStream, out: java.io.OutputStream): Long {
            val buf = ByteArray(COPY_BUFFER_BYTES)
            var total = 0L
            while (total <= MAX_BYTES) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                total += n
            }
            return total
        }
    }

    fun observeAll(): Flow<List<CheckupAttachment>> = dao.observeAll()

    fun observeByCheckup(checkupId: String): Flow<List<CheckupAttachment>> = dao.observeByCheckup(checkupId)

    suspend fun byId(id: String): CheckupAttachment? = dao.byId(id)

    /**
     * v1.0.80（批次 6）：某条复诊记录名下的**可见**附件（整行，不只是条数）。
     *
     * 级联删除必须拿到整行：磁盘文件名只在行里（`file_name`），SQL 删完行就再也找不到那个文件了。
     */
    suspend fun listByCheckup(checkupId: String): List<CheckupAttachment> =
        withContext(Dispatchers.IO) { dao.listByCheckup(checkupId) }

    /** 附件目录（懒创建）。 */
    private fun dir(): File = File(context.filesDir, DIR).apply { if (!exists()) mkdirs() }

    /**
     * 附件在磁盘上的绝对路径。
     *
     * v1.2.21（独立审查 F1）：`fileName` 是**数据库里的值**，而数据库可能来自一份攻击者提供的
     * 备份。旧实现 `File(dir(), fileName)` 直接拼接，`fileName = "../../databases/app.db"` 就能让
     * 删除 / 读取 / 写入 / 分享四条路径全部越出附件目录（删任意私有文件、把任意私有文件加密上传）。
     *
     * 现在：① 名字必须是安全单段（见 [AttachmentPath.isSafeLocalSegment]）；
     * ② 再用 canonical 父目录复核一次，防止平台把某个字符当分隔符。
     * 任一不满足就退化成附件目录内一个**永不创建**的占位文件——于是上层的
     * `runCatching` 自然得到「没有这个文件」，既不会越界，也不会抛异常炸掉界面。
     */
    fun fileOf(attachment: CheckupAttachment): File {
        val base = dir()
        val placeholder = File(base, INVALID_LOCAL_NAME)
        if (!AttachmentPath.isSafeLocalSegment(attachment.fileName)) return placeholder
        val file = File(base, attachment.fileName)
        val baseCanonical = runCatching { base.canonicalFile }.getOrNull() ?: return placeholder
        val parentCanonical = runCatching { file.canonicalFile.parentFile }.getOrNull() ?: return placeholder
        return if (parentCanonical == baseCanonical) file else placeholder
    }

    /** 供分享 / 外部查看的 content:// URI（FileProvider，路径见 res/xml/file_paths.xml）。 */
    fun uriOf(attachment: CheckupAttachment): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", fileOf(attachment))

    /**
     * 相机拍照：先建空目标文件并返回其 content URI，交给 `TakePicture` 契约写入。
     * 拍照成功后调用 [registerCameraFile] 入库；用户取消则调用 [discardCameraFile] 清理空文件。
     */
    fun newCameraTarget(): Pair<File, Uri> {
        val f = newAttachmentFile("jpg")
        return f to FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
    }

    /** 相机拍照成功后入库（文件已由系统相机写入）。 */
    suspend fun registerCameraFile(file: File, checkupId: String?, note: String? = null): CheckupAttachment? =
        withContext(Dispatchers.IO) {
            if (!file.exists() || file.length() == 0L) return@withContext null
            if (file.length() > MAX_BYTES) {
                file.delete()
                return@withContext null
            }
            // v1.3.9（C11）：先按文件头确认真的是图片，再按实际类型入库。不是图片（或读不了）就拒绝并删文件。
            val mime = sniffImageMime(file)
            if (mime == null) {
                runCatching { file.delete() }
                return@withContext null
            }
            val row = CheckupAttachment(
                id = Ids.new("catt"),
                checkupId = checkupId,
                kind = "PHOTO",
                fileName = file.name,
                mime = mime,
                sizeBytes = file.length(),
                displayName = null,
                note = note?.trim()?.ifBlank { null },
                createdAt = nowIso(),
            )
            dao.upsert(row)
            row
        }

    /** 用户取消拍照——清掉占位的空文件。 */
    fun discardCameraFile(file: File) {
        runCatching { if (file.exists() && file.length() == 0L) file.delete() }
    }

    /**
     * 从系统选择器（相册图片 / PDF 文档）导入：把内容复制进内部存储后入库。
     *
     * @return null = 读取失败或超限（调用方据此提示用户）
     */
    suspend fun importFromUri(
        uri: Uri,
        kind: String,
        checkupId: String?,
        displayName: String? = null,
        note: String? = null,
    ): CheckupAttachment? = withContext(Dispatchers.IO) {
        runCatching {
            // v1.2.21（F1）：扩展名来自用户选择的**外部文件名**，必须过滤成纯字母数字——
            // 否则 `x/../../evil` 这种名字能把分隔符带进落盘文件名，绕开后面的单段校验。
            val ext = when {
                kind == "PDF" -> "pdf"
                displayName?.contains('.') == true ->
                    displayName.substringAfterLast('.')
                        .take(MAX_EXT_LEN)
                        .filter { it.isLetterOrDigit() }
                        .ifEmpty { "jpg" }
                else -> "jpg"
            }
            val target = newAttachmentFile(ext)
            // v1.2.11（缺陷工单 C03）：读取中途失败（URI 失效、存储拔出、写入异常）时，
            // 目标文件可能已经写了一部分——必须删掉，否则留下一个没有任何 DB 行指向的
            // 明文残片，既占空间也可能被其他应用/备份看到。
            // 用 runCatching 而不是 `catch (e: Exception)`：既要覆盖任意失败类型，
            // 又不能把异常吞掉（detekt TooGenericExceptionCaught 也不允许裸 catch Exception）。
            val copied = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { out -> copyBounded(input, out) }
                }
            }.onFailure { target.delete() }.getOrNull() ?: return@runCatching null

            if (copied == 0L || copied > MAX_BYTES) {
                target.delete()
                return@runCatching null
            }

            val row = CheckupAttachment(
                id = Ids.new("catt"),
                checkupId = checkupId,
                kind = kind,
                fileName = target.name,
                mime = context.contentResolver.getType(uri),
                sizeBytes = copied,
                displayName = displayName?.trim()?.ifBlank { null },
                note = note?.trim()?.ifBlank { null },
                createdAt = nowIso(),
            )
            // v1.2.11（缺陷工单 C03）：DAO 写入失败也必须删文件——否则库外留一个孤儿字节，
            // 界面上看不到、用户也删不掉。
            runCatching { dao.upsert(row) }.onFailure {
                target.delete()
                throw it
            }
            row
        }.getOrNull()
    }

    /**
     * 删除附件：先决定远端怎么处理（见下）并处理数据库行，再删本地文件。
     *
     * v1.3.9（C11）：返回值不再是写死的 `true`。只有「数据库行已物理删除或已打上墓碑
     * **且**本地文件已不存在（删成功或本来就没有）」才返回 true；文件删不掉、或 DAO 抛错返回 false。
     *
     * v1.3.15（P3-17）：必须是行先、文件后。反过来时若在两步之间被杀，会留下指向不存在文件的
     * 幽灵行；行先删掉后若文件没删成，最坏只是留一个界面看不到的孤儿文件，且删除返回 false 可重试。
     */
    suspend fun delete(attachment: CheckupAttachment): Boolean = withContext(Dispatchers.IO) {
        // 有远端副本且开关开启 → 留墓碑等同步流程清远端；否则直接物理删行
        val rowHandled = runCatching {
            if (attachment.remotePath != null && isSyncEnabled()) {
                dao.markDeleted(attachment.id, nowIso())
                dao.byId(attachment.id)?.deletedAt != null
            } else {
                dao.delete(attachment.id)
                dao.byId(attachment.id) == null
            }
        }.getOrDefault(false)
        if (!rowHandled) return@withContext false
        val file = fileOf(attachment)
        runCatching { !file.exists() || file.delete() }.getOrDefault(false)
    }

    /** 远端已清理（或无需清理）→ 物理删行，由同步流程调用。 */
    suspend fun hardDelete(id: String) = withContext(Dispatchers.IO) { dao.delete(id) }

    /**
     * v1.2.7（批次 14 / R7）：**只在调用方的事务里把行处理掉，不碰磁盘**。
     *
     * 与 [delete] 的分支口径完全一致（有远端副本且同步开启 → 留墓碑；否则物理删行），
     * 唯一的区别是不删文件。存在的理由是级联删除必须让
     * 「行已经没了、文件还在」与「文件已经没了、行还在」这两件事**不可能同时发生**：
     * 先在一个事务里把行处理干净，提交之后再调 [deleteLocalFiles] 删字节。
     * 中途崩溃留下的是**无人引用的孤儿字节**（占空间，但没有任何界面会引用它），
     * 而不是「行还在、文件已经没了」的悬空记录——后者用户一点开就失败，
     * 而且他没有任何办法把它清理掉（级联删除已经失败，那一行还在记录名下）。
     */
    suspend fun deleteRowsForCascade(attachments: List<CheckupAttachment>) {
        val now = nowIso()
        attachments.forEach { a ->
            if (a.remotePath != null && isSyncEnabled()) dao.markDeleted(a.id, now) else dao.delete(a.id)
        }
    }

    /**
     * v1.2.7（批次 14 / R7）：事务**提交之后**删字节，配合 [deleteRowsForCascade]。
     *
     * 逐个 `runCatching`：一份文件删不掉（被占用 / 已不存在）不该中断其余文件，
     * 也不该把异常抛回级联删除的调用方——那时行已经删干净了，操作在用户看来是成功的。
     */
    suspend fun deleteLocalFiles(attachments: List<CheckupAttachment>) = withContext(Dispatchers.IO) {
        attachments.forEach { a -> runCatching { fileOf(a).delete() } }
    }

    /** v11：改归属复诊记录（null = 解除归属）。 */
    suspend fun linkToCheckup(attachmentId: String, checkupId: String?) = withContext(Dispatchers.IO) {
        dao.linkToCheckup(attachmentId, checkupId)
    }

    // ---- v12（v1.0.35）WebDAV 同步 ----

    /** 附件同步开关。关闭时：新附件不上传、删除不动远端。存普通 prefs（非密钥）。 */
    fun isSyncEnabled(): Boolean = syncPrefs.getBoolean(PREF_SYNC_ENABLED, false)

    fun setSyncEnabled(enabled: Boolean) {
        syncPrefs.edit().putBoolean(PREF_SYNC_ENABLED, enabled).apply()
    }

    fun observeSyncCounts(): Flow<AttachmentSyncCounts> = dao.observeSyncCounts()

    suspend fun pendingUpload(): List<CheckupAttachment> = withContext(Dispatchers.IO) { dao.pendingUpload() }

    suspend fun pendingRemoteDelete(): List<CheckupAttachment> =
        withContext(Dispatchers.IO) { dao.pendingRemoteDelete() }

    /** 远端校验基准：已上传的可见行（有远端路径）。 */
    suspend fun withRemotePath(): List<CheckupAttachment> =
        withContext(Dispatchers.IO) { dao.withRemotePath() }

    suspend fun markUploaded(id: String, remotePath: String, sha256: String) =
        withContext(Dispatchers.IO) { dao.markUploaded(id, remotePath, sha256, nowIso()) }

    /** 本地文件是否在（懒下载据此判断要不要去远端拉）。 */
    fun hasLocalFile(attachment: CheckupAttachment): Boolean = fileOf(attachment).exists()

    /** 读本地明文（上传前加密用）。 */
    suspend fun readLocal(attachment: CheckupAttachment): ByteArray? = withContext(Dispatchers.IO) {
        runCatching { fileOf(attachment).readBytes() }.getOrNull()
    }

    /** 懒下载后把解密内容写回本地缓存目录。 */
    suspend fun writeLocal(attachment: CheckupAttachment, bytes: ByteArray): Boolean =
        withContext(Dispatchers.IO) {
            runCatching { fileOf(attachment).writeBytes(bytes) }.isSuccess
        }

    /** 磁盘占用总量（字节）——设置页 / 列表提示用。 */
    suspend fun totalBytes(): Long = withContext(Dispatchers.IO) {
        dao.listAll().sumOf { it.sizeBytes }
    }
}
