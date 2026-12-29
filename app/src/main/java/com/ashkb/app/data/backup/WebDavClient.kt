package com.ashkb.app.data.backup

import android.content.Context
import java.io.ByteArrayOutputStream
import java.lang.reflect.Field
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import javax.net.ssl.HttpsURLConnection

import com.ashkb.app.R
import com.ashkb.app.domain.AttachmentPath

/**
 * WebDAV 客户端（零依赖实现：HttpURLConnection）。
 * 协议 §4 探针：PROPFIND(0) 地址检查 → MKCOL 确保目录 → PUT 写探针 → GET 回读 → DELETE 清探针；
 * 写入即验证：PUT 后 GET 回读比对 SHA-256；轮换：按文件名日期计算保留集后 DELETE。
 *
 * HttpURLConnection 不接受 PROPFIND / MKCOL 标准方法集，用反射覆写 method 字段
 * （Android 的 HttpURLConnectionImpl 为公开类字段，非隐藏 API，失败则降级跳过）。
 */
class WebDavClient(
    private val serverUrl: String,
    private val username: String,
    private val password: String,
    /** v1.2.5：文案资源化。注入 Context 而非改方法签名——方法签名被 detekt baseline 钉死。 */
    private val context: Context,
) {
    class DavException(msg: String) : Exception(msg)

    /**
     * v1.0.86（批次 11 / D6）：**响应体超过上限**。与普通 [DavException] 分开，是为了让调用方
     * 能把它翻成 strings.xml 里的用户文案（而不是把下面这句内部诊断直接怼到界面上）。
     *
     * 关键语义：**绝不静默截断**——一旦超限就整体拒绝，半个备份比没有备份更危险
     * （截断的密文在解密阶段只会报「文件损坏」，用户会以为是自己记错口令）。
     */
    class DavResponseTooLargeException(
        val path: String,
        /** 已知的实际大小；流还没读完时为 null（调用方文案按"至少"表述）。 */
        val actualBytes: Long?,
        val limitBytes: Long,
    ) : Exception(
        "服务器响应超过上限：$path 返回" +
            (actualBytes?.let { " $it 字节（${sizeMb(it)} MB）" } ?: "超过") +
            "，上限 ${sizeMb(limitBytes)} MB——已中止读取（不截断）"
    )

    /** W4：远程备份条目——name 含备份日期，size 供列表展示（服务器未报告时为 -1）。 */
    data class DavBackupFile(val name: String, val size: Long, val modified: String)

    /** v1.0.36：PROPFIND Depth:1 的一项——名字 + 是否集合（目录）。 */
    data class DavEntry(val name: String, val isDir: Boolean)

    private fun normalizedRoot(): String = serverUrl.trim().trimEnd('/')

    private fun url(path: String): URL {
        val root = normalizedRoot()
        val full = if (path.isEmpty()) root else "$root/$path"
        val u = URL(full.replace(" ", "%20"))
        // v1.3.15（P3-2）：凭据只能走 Authorization 头，不能内嵌进 URL（会被异常消息带进台账）。
        if (u.userInfo != null) throw DavException(context.getString(R.string.backup_err_dav_userinfo))
        // v1.0.43：客户端自校验 scheme。此前唯一防线是 BackupRepository.requireHttps，而它是
        // 「拦 http://」的黑名单——任何非 http:// 的畸形基址都能带着 Basic 凭据发出去。
        if (!u.protocol.equals("https", ignoreCase = true))
            throw DavException(context.getString(R.string.backup_err_dav_base_https, u.protocol))
        return u
    }

    private fun open(path: String, method: String, depth: Int? = null): HttpURLConnection {
        val conn = url(path).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 20_000
        // v1.2.22（独立审查 S1）：**禁止自动跟随重定向**。
        // HttpURLConnection 默认 instanceFollowRedirects = true：服务器回 302，客户端就自己
        // 带着同一个 `Authorization: Basic` 头去访问 Location。跨主机时 JDK/Android 的实现会
        // 剥掉这个头，但**同主机的路径跳转仍会带着凭据**；而「用户填的基址」与「服务器实际要去的
        // 地址」可能根本不是一回事——这正是凭据外发的经典入口。关掉自动跟随，3xx 交给
        // rejectRedirect 变成一条可读错误（见其 KDoc），由用户自己决定用哪个地址。
        conn.instanceFollowRedirects = false
        val auth = Base64.getEncoder().encodeToString("$username:$password".toByteArray(Charsets.UTF_8))
        conn.setRequestProperty("Authorization", "Basic $auth")
        conn.setRequestProperty("User-Agent", "ASHKB-Backup/1.0")
        if (depth != null) conn.setRequestProperty("Depth", depth.toString())
        try {
            conn.requestMethod = method
        } catch (_: java.net.ProtocolException) {
            forceMethod(conn, method)
        }
        if (conn is HttpsURLConnection) runCatching { conn.sslSocketFactory } // 触发默认 SSL 初始化
        return conn
    }

    /**
     * v1.2.22（独立审查 S1）：3xx 一律不跟，转成一条可读错误。
     *
     * 为什么不是「跟过去看看」：Basic 凭据在 [open] 里就已挂到请求头上，跟随重定向等于替用户
     * 把「用户名:口令」发给 Location 指向的地址。同主机同路径的跳转甚至会带着凭据继续走，
     * 而 WebDAV 基址是用户手填的——不能假设两者必然是同一处。所以策略是「不猜」：
     * 让用户改用跳转后的最终地址（文案 `backup_err_dav_3xx` 已这么写）。
     */
    private fun rejectRedirect(code: Int) {
        if (isRedirectCode(code)) {
            throw DavException(context.getString(R.string.backup_err_dav_3xx, code))
        }
    }

    /**
     * 反射覆写非 RFC 标准方法（PROPFIND / MKCOL）。
     * HTTPS 连接的 method 字段不在包装类（HttpsURLConnectionImpl）上，而在其 delegate
     * 字段指向的 HttpURLConnectionImpl 上——对包装类直接 getDeclaredField("method") 会
     * 找到继承自 java.net.HttpURLConnection 的无效影子字段，覆写后请求仍按 GET 发出
     * （表现为「MKCOL 失败：HTTP 404」）。须先解引用 delegate，再沿类层级向上找字段。
     */
    private fun forceMethod(conn: HttpURLConnection, method: String) {
        var target: Any? = conn
        while (target != null) {
            val df = findField(target.javaClass, "delegate")
            if (df != null) {
                df.isAccessible = true
                target = df.get(target)
                continue
            }
            val mf = findField(target.javaClass, "method")
            if (mf != null) {
                mf.isAccessible = true
                mf.set(target, method)
                return
            }
            break
        }
        throw DavException(context.getString(R.string.backup_err_dav_method, method))
    }

    private fun findField(start: Class<*>, name: String): Field? {
        var c: Class<*>? = start
        while (c != null) {
            try {
                return c.getDeclaredField(name)
            } catch (_: NoSuchFieldException) {
            }
            c = c.superclass
        }
        return null
    }

    /**
     * 探针：PROPFIND 地址检查 → MKCOL 确保目录 → PUT 写探针 → GET 回读 → DELETE 清理。
     * 报错区分地址不存在（404）/ 认证失败（401）/ 无权限（403）/ 需跳转（3xx）。
     */
    fun probe(): String {
        // 1. PROPFIND 根地址。部分服务器不接受空 body 的 PROPFIND（返回 400/501），此时跳过检查。
        val rc = propfindCode()
        when {
            rc in 200..299 -> {}
            rc == 401 -> throw DavException(context.getString(R.string.backup_err_dav_401))
            rc == 403 -> throw DavException(context.getString(R.string.backup_err_dav_403))
            rc == 404 -> throw DavException(context.getString(R.string.backup_err_dav_404, displayUrl("")))
            rc in 300..399 -> throw DavException(context.getString(R.string.backup_err_dav_3xx, rc))
        }
        // 2. MKCOL 目录（已存在返回 405，忽略）
        mkcol("ashkb")
        mkcol("ashkb/backup")
        // 3. PUT 写探针
        val probe = "ashkb-probe-${System.currentTimeMillis()}"
        put("ashkb/backup/.probe-$probe", probe.toByteArray(Charsets.UTF_8))
        // 4. GET 回读比对
        val back = get("ashkb/backup/.probe-$probe")
        if (back.decodeToString() != probe) throw DavException(context.getString(R.string.backup_err_dav_probe_readback))
        // 5. DELETE 清探针
        delete("ashkb/backup/.probe-$probe")
        return context.getString(R.string.backup_dav_probe_ok)
    }

    private fun propfindCode(): Int {
        val conn = open("", "PROPFIND", depth = 0)
        return try { conn.responseCode } finally { conn.disconnect() }
    }

    private fun mkcol(path: String) {
        val conn = open(path, "MKCOL")
        try {
            val code = conn.responseCode
            rejectRedirect(code)
            // v1.3.9（C7）：只展示相对路径。以前把 url(path) 整个拼进去——用户若在基址里内嵌了
            // `user:pass@`，这条异常文案会连同凭据一起写进 backup_ledger.detail。
            if (code !in 200..299 && code != 405)
                throw DavException(context.getString(R.string.backup_err_dav_mkcol, code, path))
        } finally { conn.disconnect() }
    }

    /**
     * 展示用地址：只保留 scheme://host[:port]/path，**去掉可能内嵌的 user:info@**。
     * 异常文案会落进 backup_ledger.detail（设备上明文可见），不能把凭据带进去。
     */
    internal fun displayUrl(path: String): String {
        // v1.3.15（P3-2）：url(path) 现在为避免把内嵌凭据发出去会直接拒绝（抛异常），
        // 展示路径改用只做脱敏的 displayBaseUrl；它仍保留 scheme://host:port/path，且不抛。
        val base = displayBaseUrl(normalizedRoot()).trimEnd('/')
        if (path.isEmpty()) return base
        return "$base/${path.trimStart('/')}"
    }

    /** 回读失败时清掉刚传上去的孤儿；清理本身再失败也不该盖掉原始异常。 */
    private fun cleanupFailedUpload(name: String) {
        runCatching { delete("ashkb/backup/$name") }
    }

    fun upload(name: String, data: ByteArray): String {
        put("ashkb/backup/$name", data)
        // 写入即验证：回读比对 SHA-256（协议 §4）
        //
        // v1.2.21（独立审查 F3）：回读**任何**失败（超限 / 网络抖动 / 返回体被换掉）都要先清掉
        // 刚才传上去的那份，再抛出。旧实现只在 SHA 不匹配时 delete：若远端文件大到超过读上限，
        // get() 抛 DavResponseTooLarge 直接冒出去，delete 根本走不到 —— 远端留下一个孤儿备份，
        // 而本地台账记的是「上传失败」，用户下次看到的就是一个自己都解释不了的远端文件。
        var readBackOk = false
        val back = try {
            get("ashkb/backup/$name").also { readBackOk = true }
        } finally {
            // 用 finally 而不是逐个 catch：回读可能抛超限（DavResponseTooLarge）/
            // 协议错误（DavException）/ 网络（IOException），逐个 catch 既可读性差，
            // 又会撞上 detekt 的 ThrowsCount 上限；这里只关心"是否成功读过"。
            if (!readBackOk) cleanupFailedUpload(name)
        }
        val shaUp = BackupEngine.sha256Hex(data)
        val shaBack = BackupEngine.sha256Hex(back)
        if (shaUp != shaBack) {
            delete("ashkb/backup/$name")
            throw DavException(context.getString(R.string.backup_err_dav_upload_readback))
        }
        return context.getString(R.string.backup_dav_upload_ok, shaUp.take(SHA_PREFIX_CHARS))
    }

    /**
     * 下载备份文件。
     *
     * v1.2.21（独立审查 F3）：用 [BACKUP_RESPONSE_LIMIT]（= 本机 `BackupEngine.PICK_LIMIT_BYTES`）
     * 而不是旧的 6 MiB。两个上限原本不对称——本机选择器放行 64 MiB，WebDAV 读却卡 6 MiB，
     * 于是 6–64 MiB 的备份「传得上去、取不下来」：上传时回读当场抛超限（远端还留孤儿），
     * 云端恢复也必然失败。现在读侧与写侧同一条线。
     */
    fun download(name: String): ByteArray = get("ashkb/backup/$name", BACKUP_RESPONSE_LIMIT)

    // ======================= v12（v1.0.35）附件同步 =======================
    //
    // 附件**逐个**上传（不打包）：单文件远小于服务商单文件上限，且天然是增量——只传新增，
    // 流量最省。目录 ashkb/attachments/<YYYY-MM-DD>/，命名口径见 domain/AttachmentPath。

    /** 确保附件日期目录存在。mkcol 对 405（已存在）不报错，天然幂等。 */
    fun ensureAttachmentDir(dateFolder: String) {
        mkcol("ashkb")
        mkcol(AttachmentPath.DIR)
        mkcol("${AttachmentPath.DIR}/$dateFolder")
    }

    /**
     * 上传附件密文。**刻意不做上传后回读**——DB 备份会回读比对（协议 §4），
     * 但附件逐个回读会让流量翻倍（几十个附件就是双倍），改为记录本地密文 SHA-256，
     * 恢复/懒下载时再校验。
     */
    fun uploadAttachment(remotePath: String, data: ByteArray) {
        requirePath(remotePath)
        put(AttachmentPath.fullPathOf(remotePath), data)
    }

    fun downloadAttachment(remotePath: String): ByteArray {
        requirePath(remotePath)
        // v1.1.1：附件走**附件上限**而不是备份的 6 MiB——上传侧允许 20 MB
        // （`AttachmentRepository.MAX_BYTES`），读侧卡 6 MiB 会让 6–20 MB 的附件
        // 传得上去、永远取不下来（本批次修的 HIGH-2）。
        return get(AttachmentPath.fullPathOf(remotePath), ATTACHMENT_RESPONSE_LIMIT)
    }

    /** 删除远端附件；404 视为已不存在（幂等，重试安全）。 */
    fun deleteAttachment(remotePath: String) {
        requirePath(remotePath)
        delete(AttachmentPath.fullPathOf(remotePath))
    }

    /** 拼 URL 前的最后一道防线：只放行本应用生成的路径形状，防备份脏值拼出越权路径。
     *  v1.0.43：改用 [AttachmentPath.isManagedRemotePath]（含日期目录校验），与「可清理形状」同强度。 */
    private fun requirePath(remotePath: String) {
        if (!AttachmentPath.isManagedRemotePath(remotePath))
            throw DavException(context.getString(R.string.backup_err_dav_bad_path, remotePath))
    }

    /**
     * v1.0.36：列出远端全部附件相对路径（`<日期>/<附件id>.enc`）。
     *
     * 先 Depth:1 列 `ashkb/attachments/` 得日期子目录，再逐个列文件——坚果云等对
     * Depth:infinity 支持不一，两级 Depth:1 最稳。目录不存在（404）返回空集：
     * 「从未同步过」是正常态而非错误。只收 `isManagedRemotePath` 认可的形状。
     */
    fun listAttachmentRemotePaths(): Set<String> {
        val rootXml = propfind("${AttachmentPath.DIR}/") ?: return emptySet()
        val folders = parseDavEntries(rootXml)
            .filter { it.isDir && AttachmentPath.isValidFolder(it.name) }
            .map { it.name }
        val out = mutableSetOf<String>()
        folders.forEach { folder ->
            val xml = propfind("${AttachmentPath.DIR}/$folder/") ?: return@forEach
            parseDavEntries(xml)
                .filter { !it.isDir && it.name.endsWith(AttachmentPath.EXT) }
                .forEach { e ->
                    val p = "$folder/${e.name}"
                    if (AttachmentPath.isManagedRemotePath(p)) out.add(p)
                }
        }
        return out
    }

    /** PROPFIND Depth:1；404（目录不存在）返回 null，其余非 2xx 抛错（校验必须知道失败原因）。 */
    private fun propfind(path: String): String? {
        val conn = open(path, "PROPFIND", depth = 1)
        return try {
            val code = conn.responseCode
            rejectRedirect(code)
            when {
                code == 404 -> null
                code !in 200..299 -> throw DavException(context.getString(R.string.backup_err_dav_list_denied_attach, code))
                else -> readBounded(conn.inputStream, TEXT_RESPONSE_LIMIT, path).decodeToString()
            }
        } finally { conn.disconnect() }
    }

    private fun put(path: String, data: ByteArray) {
        val conn = open(path, "PUT")
        try {
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(data.size)
            conn.outputStream.use { it.write(data) }
            val code = conn.responseCode
            rejectRedirect(code)
            if (code !in 200..299 && code != 201 && code != 204)
                throw DavException(context.getString(R.string.backup_err_dav_put, code, conn.responseMessage))
        } finally { conn.disconnect() }
    }

    private fun get(path: String, maxBytes: Long = BINARY_RESPONSE_LIMIT): ByteArray {
        val conn = open(path, "GET")
        try {
            val code = conn.responseCode
            rejectRedirect(code)
            if (code !in 200..299) throw DavException(context.getString(R.string.backup_err_dav_get, code))
            // v1.0.86（批次 11 / D6）：二进制读路径统一走上限——备份下载、附件懒下载、
            // 上传后的回读校验（upload 内部也是 get）全在这里收口。
            // v1.1.1：上限改为**由调用方给**——备份（几百 KB）与附件（≤ 20 MB）不是同一条尺寸带，
            // 用同一个 6 MiB 卡两者，会让 6–20 MB 的附件"传得上去、永远取不下来"
            // （附件走 ATTACHMENT_RESPONSE_LIMIT，见其 KDoc）。
            return readBounded(conn.inputStream, maxBytes, path)
        } finally { conn.disconnect() }
    }

    private fun delete(path: String) {
        val conn = open(path, "DELETE")
        try {
            val code = conn.responseCode
            rejectRedirect(code)
            if (code !in 200..299 && code != 404) throw DavException(context.getString(R.string.backup_err_dav_delete, code))
        } finally { conn.disconnect() }
    }

    /**
     * 轮换清理（协议 §4：日 7 + 周 4 + 月 6）。
     * W1：PROPFIND Depth:1 一次列目录，只 DELETE 服务器上真实存在且超窗的备份——
     * 原实现逐日盲发 173 个 DELETE（多数 404 也各要一次完整 TLS 握手），坚果云上
     * 数分钟无反馈；列目录失败（服务器禁列）则本轮跳过，下轮再清，不阻塞备份。
     * X2：文件名带时间戳后同日可有多份——按日分组，保留集合内每天只留最晚一份。
     */
    fun rotate(
        keepDaily: Int = 7,
        keepWeekly: Int = 4,
        keepMonthly: Int = 6,
        minKeep: Int = MIN_ROTATION_KEEP,
    ): List<String> {
        val today = java.time.LocalDate.now()
        val keepDates = buildSet {
            (0 until keepDaily).forEach { add(today.minusDays(it.toLong())) }
            (0 until keepWeekly).forEach { add(today.minusWeeks(it.toLong())) }
            (0 until keepMonthly).forEach { add(today.minusMonths(it.toLong())) }
        }.map { it.toString() }.toSet()
        val existing = listBackupFileNames()
        // v1.3.3（审查 B3 / T17）：日期窗口之外再无条件保留最近 minKeep 份——时钟回拨不会清空备份
        val keep = rotationKeep(existing, keepDates, minKeep)
        val removed = mutableListOf<String>()
        existing.filter { it !in keep }.forEach { name ->
            // v1.2.7（批次 14 / R4）：**删除前再守一道白名单**。`existing` 来自远端 PROPFIND 的回显
            // （不可信输入），里面的名字是会直接拼进 URL 去 DELETE 的。名字不合法就跳过——
            // 代价只是少清一份旧备份，而这份旧备份下一轮还在、也不会伤害任何人；
            // 反过来放行一个带 `../` 或 `%2f` 的名字，删掉的就是别处的文件了。
            if (!isSafeBackupName(name)) return@forEach
            val conn = open("ashkb/backup/$name", "DELETE")
            try {
                if (conn.responseCode in 200..299) removed.add(name)
            } catch (_: Exception) { /* 网络抖动忽略，下次再清 */ }
            finally { conn.disconnect() }
        }
        return removed
    }

    /** PROPFIND Depth:1 列 backup 目录；网络失败返回空（轮换跳过，不影响备份主流程）。 */
    private fun listBackupFileNames(): List<String> {
        val conn = open("ashkb/backup/", "PROPFIND", depth = 1)
        return try {
            if (conn.responseCode !in 200..299) return emptyList()
            val xml = readBounded(conn.inputStream, TEXT_RESPONSE_LIMIT, "ashkb/backup/").decodeToString()
            parseBackupFileNames(xml)
        } catch (e: DavResponseTooLargeException) {
            // v1.0.86（批次 11 / D6）：**超限不在这里退化成空列表**——空列表会让轮换以为
            // 「远端一份都没有」（于是本轮不清理），调用方也彻底看不到失败原因。
            throw e
        } catch (_: Exception) {
            emptyList()
        } finally {
            conn.disconnect()
        }
    }

    /**
     * W4：PROPFIND Depth:1 列 backup 目录的备份文件（含大小/修改时间）。
     * 与轮换用的 listBackupFileNames 不同——恢复场景用户必须知道失败原因，异常直接抛出。
     */
    fun listBackupFiles(): List<DavBackupFile> {
        val conn = open("ashkb/backup/", "PROPFIND", depth = 1)
        return try {
            val code = conn.responseCode
            if (code !in 200..299)
                throw DavException(context.getString(R.string.backup_err_dav_list_denied_backup, code))
            val xml = readBounded(conn.inputStream, TEXT_RESPONSE_LIMIT, "ashkb/backup/").decodeToString()
            parseDavBackups(xml)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        /** 1 MiB。写成常量而不是散落的 `1024 * 1024`：两处上限与超限文案都要用。 */
        const val BYTES_PER_MB: Long = 1024L * 1024L

        /** v1.3.3（审查 B3 / T17）：轮换无论如何至少保留的最近备份份数（时钟回拨的兜底）。 */
        const val MIN_ROTATION_KEEP: Int = 3

        /**
         * v1.0.86（批次 11 / D6）：**XML / 文本类响应**（PROPFIND 多状态）的上限。
         *
         * 1 MiB 的依据：本应用只列三处目录——`ashkb/backup/`（轮换保留 7 日 + 4 周 + 6 月，
         * 同一天可有多份时间戳备份，实际几十份量级）、`ashkb/attachments/` 与各日期子目录
         * （每项只有 href + resourcetype，约 200 字节）。按 500 个条目 × 400 字节估算约 200 KB，
         * 1 MiB 留了 5 倍余量；而正常目录列表离它还有数量级差距，故不会误伤真实用户。
         */
        const val TEXT_RESPONSE_LIMIT: Long = 1L * BYTES_PER_MB

        /**
         * v1.0.86（批次 11 / D6）：**二进制响应**（GET 单个文件）的上限。
         *
         * 6 MiB 的依据（取"现有备份实际体积范围"的上沿再留余量）：
         *   · DB 备份是**全库导出 + AES-256-GCM 加密**的 JSON 文本（27 张表；最大的一张是
         *     计划槽位快照，按「药 × 槽 × 天」增长，v1.0.77 起才有）。这个量级在正常使用下是
         *     **几百 KB**，多年重度使用也到不了 MB 级；
         *   · 单个附件另有 20 MB 硬上限（`AttachmentRepository.MAX_BYTES`），但那是"用户可能误选
         *     大文件"的**闸门**，而实测区间是 100 KB–5 MB（见 AttachmentSheet 的体积文案注释）。
         *
         * 于是 6 MiB 同时满足两件事：① 覆盖真实备份 + 真实附件（连 5 MB 的大附件都进得来）；
         * ② 把"远端被替换成超大文件 / 中间人塞垃圾"挡在读入内存之前。真机上备份涨到 6 MiB
         * 会是几百倍的异常增长，届时应当报警而不是默默继续读。
         */
        const val BINARY_RESPONSE_LIMIT: Long = 6L * BYTES_PER_MB

        /**
         * v1.2.21（独立审查 F3）：**备份文件**（GET 单个 `.ashkb`）的上限，与写入侧同一条线。
         *
         * 为什么不再用 6 MiB：本机选择器（[BackupEngine.PICK_LIMIT_BYTES]）放行 64 MiB，而读侧
         * 卡 6 MiB——6–64 MiB 的备份就会「传得上去、取不下来」：上传后回读当场抛超限（且旧实现
         * 不清理，远端留孤儿），云端恢复也必失败。两个不同用途的上限被合并成一条，是死路。
         *
         * 保持 [BINARY_RESPONSE_LIMIT] 不变，是因为它还被别处当作「正常响应体量级」的基线
         * （附件上限 > 它、备份上限 > 它，多个测试按此断言）；这里只在读**备份**时显式抬到
         * 与本机同值，改动面最小。
         */
        const val BACKUP_RESPONSE_LIMIT: Long = BackupEngine.PICK_LIMIT_BYTES

        /**
         * v1.1.1：**附件**（GET 单个附件密文）的上限——与备份上限分开，因为两者的尺寸带不同。
         *
         * 为什么必须分开：上传侧闸门是 `AttachmentRepository.MAX_BYTES` = 20 MB（用户拍照/选
         * PDF 时按文件长度拦），而 v1.0.86 把读侧统一卡在 6 MiB。于是一张 8 MB 的 MRI 报告
         * 照片**传得上去、列表里看得到，取回时必然抛 DavResponseTooLarge**，且用户没有任何
         * 途径提高上限——这是"两个不同的上限被合并成一条"造成的死路。
         *
         * 21 MiB = 20 MiB（上传闸门）+ 余量。余量只需覆盖 `VaultCipher.encryptBlob` 的信封
         * （8 字节 magic + 12 字节 IV + 16 字节 GCM tag = 36 字节），留 1 MiB 是为了不让
         * "恰好 20 MB 的文件 + 信封"卡在边界上。磁盘上的明文文件被 MAX_BYTES 卡死，
         * 故这里放宽不会变成无上限读入内存的口子。
         */
        const val ATTACHMENT_RESPONSE_LIMIT: Long = 21L * BYTES_PER_MB

        /** 读流缓冲（8 KiB）：HTTP 响应体分块读取的常规粒度，与上限无关。 */
        private const val READ_BUFFER_BYTES = 8 * 1024

        /** 回读一致提示里展示的 SHA-256 前缀长度：12 个十六进制字符足够肉眼比对。 */
        private const val SHA_PREFIX_CHARS = 12

        /** 字节 → MB（整数，供上限 / 超限文案共用；不做四舍五入，宁可少报也不夸大）。 */
        fun sizeMb(bytes: Long): Long = bytes / BYTES_PER_MB

        /**
         * v1.0.86（批次 11 / D6）：**带上限的读流**——超限即中止并抛
         * [DavResponseTooLargeException]，**绝不返回截断结果**。
         *
         * 纯 JVM、无网络依赖，故单测可以直接喂字节流断言边界（恰好等于上限 = 接受；
         * 多 1 字节 = 拒绝）。`available()` 只用来把"已知的 Content-Length"报进错误文案，
         * 判定本身完全基于**实际读到的字节数**（服务器不报长度 / 谎报长度都挡得住）。
         */
        fun readBounded(stream: java.io.InputStream, maxBytes: Long, path: String): ByteArray {
            stream.use { input ->
                val declared = runCatching { input.available().toLong() }.getOrNull()
                    ?.takeIf { it > maxBytes }
                if (declared != null) throw DavResponseTooLargeException(path, declared, maxBytes)
                val out = ByteArrayOutputStream()
                val buf = ByteArray(READ_BUFFER_BYTES)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) {
                        throw DavResponseTooLargeException(path, out.size().toLong(), maxBytes)
                    }
                }
                return out.toByteArray()
            }
        }

        /**
         * v1.2.7（批次 14 / R4）：**备份文件名白名单**（整串匹配）。
         *
         * 与 `domain/AttachmentPath.kt` 的 `SEGMENT_PATTERN` 同一口径：只放行字母数字与 `.` `_` `-`。
         * 刻意排除：
         *  · `%`——百分号解码是逐段校验的经典绕过口（服务端把 `%2f` 解成分隔符时，检查早已做完）；
         *  · `/` `\`——能跨出 `ashkb/backup/` 目录；
         *  · `?` `#`——会截断 URL，拼出来的目标与看到的名字不是同一个。
         */
        private val BACKUP_NAME_PATTERN = Regex("ashkb-backup-[0-9A-Za-z._-]+\\.ashkb")

        /**
         * 名字形状是否确为本应用的备份，且**不含任何需要服务端解码才能理解的字符**。
         *
         * 轮换会照 `ashkb/backup/<name>` 发 DELETE，而 `name` 来自远端 PROPFIND 的**回显**——
         * 是不可信输入。此前只查了前后缀（`startsWith` / `endsWith`），中间的路径分隔符与转义序列
         * 原样拼进 URL。附件远端路径早就靠 `SEGMENT_PATTERN` 做了同样的事，备份轮换这边一直缺这道。
         */
        fun isSafeBackupName(name: String): Boolean = BACKUP_NAME_PATTERN.matches(name)

        /**
         * v1.3.15（P3-2）：只用于展示的基址——剥掉可能内嵌的 user:info@，只保留
         * scheme://host[:port]/path。解析失败时退化为字符串截断，绝不在界面上回显凭据。
         */
        fun displayBaseUrl(raw: String): String {
            val trimmed = raw.trim()
            return runCatching {
                val u = URL(trimmed)
                buildString {
                    append(u.protocol).append("://").append(u.host)
                    if (u.port >= 0) append(':').append(u.port)
                    append(u.path.orEmpty())
                }
            }.getOrElse {
                val scheme = trimmed.substringBefore("://", "")
                val afterScheme = trimmed.substringAfter("://")
                val hostPart = afterScheme.substringBefore('/').substringAfterLast('@')
                if (scheme.isEmpty()) "https://$hostPart" else "$scheme://$hostPart"
            }
        }

        /**
         * v1.2.22（独立审查 S1）：3xx 状态码判定。
         *
         * 单独抽出来是为了让 [rejectRedirect] 的策略能纯 JVM 单测——重定向处理最容易在
         * 「看起来没问题」的情况下回归（比如有人为了兼容某台服务器把 `instanceFollowRedirects`
         * 改回 true），而真机/服务器很难在单测里复现一个会跳转的 WebDAV。
         */
        internal fun isRedirectCode(code: Int): Boolean = code >= REDIRECT_MIN && code <= REDIRECT_MAX

        /** HTTP 3xx 的区间端点（S1 的重定向闸门用）。 */
        private const val REDIRECT_MIN = 300
        private const val REDIRECT_MAX = 399

        /** 从 PROPFIND 多状态响应中提取本应用的备份文件名（纯 JVM 可单测）。 */
        fun parseBackupFileNames(xml: String): List<String> =
            Regex(">([^<>]*ashkb-backup-[^<>]*\\.ashkb)<").findAll(xml)
                .map { m -> m.groupValues[1].substringAfterLast('/').substringBefore('?') }
                .filter { isSafeBackupName(it) }
                .distinct()
                .toList()

        /**
         * X2：备份文件名 → 可比较的规范化 key。
         * 新格式（带 HHmmss）取原样；旧按日格式补 -000000（视为当日 00:00:00，
         * 避免裸字典序里 '.' > '-' 把旧文件排到新文件之后）。
         */
        fun backupSortKey(name: String): String {
            val stem = name.removePrefix("ashkb-backup-").removeSuffix(".ashkb")
            return if (stem.length > 10) stem else "$stem-000000"
        }

        /**
         * X2：按日分组的轮换保留集合——保留日期内每天只留最晚一份（同日多份时间戳不
         * 互相覆盖，但在下次轮换时旧的清掉，维持「日 7 + 周 4 + 月 6」的总量语义）。
         */
        fun dailyKeep(existing: List<String>, keepDates: Set<String>): Set<String> =
            existing
                .groupBy { it.removePrefix("ashkb-backup-").take(10) }
                .mapNotNull { (day, names) ->
                    if (day in keepDates) names.maxByOrNull { backupSortKey(it) } else null
                }
                .toSet()

        /**
         * v1.3.3（审查 B3 / T17）：轮换的最终保留集合 = [dailyKeep] 的日期窗口结果 ∪
         * 按文件名时间排最新的 [minKeep] 份（无论时钟如何都保留）。
         *
         * 原逻辑只看手机时钟：时钟被回拨（或系统时间不对）时保留日期全部早于备份日期，现有
         * 备份一份都不在窗口内 → 整批被 DELETE。这一层兜底保证回拨时仍留下最近的 [minKeep] 份。
         */
        fun rotationKeep(existing: List<String>, keepDates: Set<String>, minKeep: Int): Set<String> {
            val byWindow = dailyKeep(existing, keepDates)
            if (minKeep <= 0) return byWindow
            return byWindow + existing.sortedByDescending { backupSortKey(it) }.take(minKeep)
        }

        /**
         * W4：按 response 块解析远程备份条目（href + getcontentlength + getlastmodified；
         * 纯 JVM 可单测）。目录项与非 .ashkb 干扰文件被过滤；同名去重，按备份时间倒序（最新在前）。
         */
        fun parseDavBackups(xml: String): List<DavBackupFile> {
            val block = Regex("<(?:\\w+:)?response[^>]*>(.*?)</(?:\\w+:)?response>", RegexOption.DOT_MATCHES_ALL)
            val href = Regex("<(?:\\w+:)?href>([^<]+)<")
            val len = Regex("<(?:\\w+:)?getcontentlength>(\\d+)<")
            val mod = Regex("<(?:\\w+:)?getlastmodified>([^<]+)<")
            return block.findAll(xml).mapNotNull { m ->
                val b = m.groupValues[1]
                val name = href.find(b)?.groupValues?.get(1)
                    ?.substringAfterLast('/')?.substringBefore('?') ?: return@mapNotNull null
                // v1.3.15（P3-1）：解析/轮换/下载统一走同一份整串白名单；旧写法只查前后缀，
                // 形如 ashkb-backup-../../x.ashkb 的回显也能进列表并参与 DELETE/GET。
                if (!isSafeBackupName(name)) return@mapNotNull null
                DavBackupFile(
                    name = name,
                    size = len.find(b)?.groupValues?.get(1)?.toLongOrNull() ?: -1L,
                    modified = mod.find(b)?.groupValues?.get(1)?.trim() ?: "",
                )
            }.distinctBy { it.name }
                .sortedByDescending { backupSortKey(it.name) }
                .toList()
        }

        /**
         * 远程备份列表最多列出多少份（v1.2.10 审查第二批 M7 附带项）。
         *
         * **为什么要有上限**：这个列表挂在 `ModalBottomSheet` 里，宿主是 `Column + verticalScroll`
         * （**没有虚拟化**，所有行都会被组合出来）——和 `MedHistory` / `SupplementHistory` 同一种
         * 结构，也就同一种毛病。服务器侧轮换保留「日 7 / 周 4 / 月 6」共 17 份基准，但**同一天
         * 可以有多份时间戳备份**，而 [parseDavBackups] 本身不限条数（PROPFIND 响应上限 1 MiB，
         * 按每项约 200 字节算理论上能到数百条）。一次组合数百行 `DavBackupRow` 会让 sheet 明显卡顿。
         *
         * 40 的依据：17 份基准之上留两倍余量，够覆盖「同一天连做几次备份」的真实情况；
         * 而一屏约 20 行，40 行是两屏——翻两屏仍找不到想要的备份时，更该做的是
         * 「刷新列表」或去服务器侧清理，而不是继续往下滚。
         *
         * **上限只影响列出多少行**：`listBackupFiles` 仍返回全量（下载走显式点击，不受此限），
         * 被截断时另给一行说明（[backupsTruncated]）——不能让用户以为「服务器上只有 40 份」。
         */
        const val MAX_BACKUP_FILES = 40

        /**
         * 列表实际渲染的备份。
         *
         * 入参已由 [parseDavBackups] 按备份时间倒序（最新在前），这里**只截断、不重排**——
         * 再排一次会让「最近」出现第二份定义，两份迟早不一致。
         */
        fun visibleBackups(files: List<DavBackupFile>): List<DavBackupFile> =
            files.take(MAX_BACKUP_FILES)

        /** 列表是否多到列不下（判据是**真实份数**，不是截断后的行数）。 */
        fun backupsTruncated(total: Int): Boolean = total > MAX_BACKUP_FILES

        /**
         * v1.0.36：解析 PROPFIND 多状态响应为 (名字, 是否目录)。
         *
         * 集合判定同时看 href 尾斜杠与 `<resourcetype><collection/>`——部分服务器只给其一；
         * 名字取 href 末段（去尾斜杠、去查询串），父目录自身条目（名字为空）被滤掉。
         * 纯 JVM 可单测。
         */
        fun parseDavEntries(xml: String): List<DavEntry> {
            val block = Regex("<(?:\\w+:)?response[^>]*>(.*?)</(?:\\w+:)?response>", RegexOption.DOT_MATCHES_ALL)
            val href = Regex("<(?:\\w+:)?href>([^<]+)<")
            val collection = Regex("<(?:\\w+:)?collection")
            return block.findAll(xml).mapNotNull { m ->
                val b = m.groupValues[1]
                val raw = href.find(b)?.groupValues?.get(1)?.substringBefore('?')?.trim()
                    ?: return@mapNotNull null
                if (raw.isEmpty()) return@mapNotNull null
                val name = raw.trimEnd('/').substringAfterLast('/')
                if (name.isEmpty()) return@mapNotNull null
                DavEntry(name = name, isDir = raw.endsWith("/") || collection.containsMatchIn(b))
            }.distinctBy { it.name to it.isDir }.toList()
        }
    }
}
