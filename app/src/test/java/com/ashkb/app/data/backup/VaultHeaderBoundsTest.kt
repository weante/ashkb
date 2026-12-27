package com.ashkb.app.data.backup

import com.ashkb.app.R
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * v1.3.9（C8 / C9）：备份文件头是**外部输入**，两处校验此前可以被绕过。
 *
 * ### C8：PBKDF2 迭代次数区间过宽 / v2·v3 槽完全没校验
 *  - 旧区间 1_000..10_000_000 允许把 iter 压到 1_000（削弱暴力破解成本）或拉到 10^7（单槽 DoS）；
 *    生产者从 v1 起一直写 120_000，真实历史备份全在收紧后的 100_000..1_000_000 里。
 *  - v2/v3 的 `kdf=pbkdf2-sha256` 槽此前**根本不查 iter**，只有 v1 分支查过——
 *    一条伪造槽头写 `iter=Int.MAX_VALUE` 就能把恢复挂住。现在两个分支同一口径。
 *
 * ### C9：`12 + headerLen` 的 Int 加法溢出
 *  `headerLen = Int.MAX_VALUE` 时旧校验 `12 + headerLen >= file.size` 溢出成负数而被绕过，
 *  随后 `copyOfRange` 拿到非法下标抛的是 `IllegalArgumentException`（调用方只兜 VaultException），
 *  用户看到的是崩溃而不是「文件头长度非法」。现在比较用 Long。
 *
 * 文件全部手工装配：要造的是生产者不会写出的畸形头。断言都发生在 PBKDF2 / 解包之前（或恰好
 * 落在区间边界、以「口令错误」收尾），不依赖 AndroidKeyStore。
 */
class VaultHeaderBoundsTest {

    private val pass = "correct-horse-battery".toCharArray()

    // ======================= C8：PBKDF2 迭代次数区间 =======================

    @Test
    fun `v2 槽 PBKDF2 迭代次数低于下界被拒绝`() {
        val file = slottedV2(iter = VaultCipher.MIN_ITER - 1)
        val e = vaultError { VaultCipher.decrypt(pass, file) }
        assertEquals(R.string.backup_err_vault_kdf_iter, e.resId)
    }

    @Test
    fun `v2 槽 PBKDF2 迭代次数高于上界被拒绝`() {
        val file = slottedV2(iter = VaultCipher.MAX_ITER + 1)
        val e = vaultError { VaultCipher.decrypt(pass, file) }
        assertEquals(R.string.backup_err_vault_kdf_iter, e.resId)
    }

    @Test
    fun `v2 槽 PBKDF2 迭代次数为 Int 最大值时被拒绝而不是挂起`() {
        val file = slottedV2(iter = Int.MAX_VALUE)
        val e = vaultError { VaultCipher.decrypt(pass, file) }
        assertEquals(R.string.backup_err_vault_kdf_iter, e.resId)
    }

    @Test
    fun `v3 文件的 PBKDF2 槽同样受迭代次数区间约束`() {
        val file = slottedV2(iter = VaultCipher.MIN_ITER - 1, magic = VaultCipher.MAGIC_V3)
        val e = vaultError { VaultCipher.decrypt(pass, file) }
        assertEquals(R.string.backup_err_vault_kdf_iter, e.resId)
    }

    @Test
    fun `v1 历史分支同样套用收紧后的迭代次数区间`() {
        val file = legacyV1(iter = VaultCipher.MIN_ITER - 1)
        val e = vaultError { VaultCipher.decrypt(pass, file) }
        assertEquals(R.string.backup_err_vault_kdf_iter, e.resId)
    }

    @Test
    fun `迭代次数区间的上下边界值仍被接受_继续走到口令不匹配`() {
        for (iter in listOf(VaultCipher.MIN_ITER, VaultCipher.MAX_ITER)) {
            val e = vaultError { VaultCipher.decrypt(pass, slottedV2(iter = iter)) }
            assertEquals(
                "iter=$iter 是区间内的合法值，应通过参数校验、以口令不匹配收尾",
                R.string.backup_err_vault_bad_pass_or_code,
                e.resId,
            )
        }
    }

    @Test
    fun `收紧后的区间仍覆盖生产者一直写入的 120000`() {
        assertTrue(VaultCipher.MIN_ITER <= 120_000)
        assertTrue(120_000 <= VaultCipher.MAX_ITER)
    }

    // ======================= C9：headerLen 溢出与边界 =======================

    @Test
    fun `headerLen 为 Int 最大值时报文件头长度非法而不是溢出崩溃`() {
        val file = rawFile(VaultCipher.MAGIC_V2, intArrayOf(0x7F, 0xFF, 0xFF, 0xFF), 32)
        val e = vaultError { VaultCipher.decrypt(pass, file) }
        assertEquals(R.string.backup_err_vault_header_len, e.resId)
    }

    @Test
    fun `headerLen 为负数时被拒绝`() {
        val file = rawFile(VaultCipher.MAGIC_V2, intArrayOf(0x80, 0x00, 0x00, 0x00), 32)
        val e = vaultError { VaultCipher.decrypt(pass, file) }
        assertEquals(R.string.backup_err_vault_header_len, e.resId)
    }

    @Test
    fun `headerLen 刚好吞掉全部剩余字节_密文为空时被拒绝`() {
        val body = 40
        // 12B 前缀之后只剩 body 字节；headerLen == body 时没有密文，同样非法
        val file = rawFile(VaultCipher.MAGIC_V2, beInt(body), body)
        val e = vaultError { VaultCipher.decrypt(pass, file) }
        assertEquals(R.string.backup_err_vault_header_len, e.resId)
    }

    @Test
    fun `headerLen 超过剩余字节时被拒绝`() {
        val file = rawFile(VaultCipher.MAGIC_V2, beInt(41), 40)
        val e = vaultError { VaultCipher.decrypt(pass, file) }
        assertEquals(R.string.backup_err_vault_header_len, e.resId)
    }

    @Test
    fun `文件短于 12 字节前缀时报文件过短`() {
        val file = VaultCipher.MAGIC_V2.toByteArray(Charsets.US_ASCII).copyOf(10)
        val e = vaultError { VaultCipher.decrypt(pass, file) }
        assertEquals(R.string.backup_err_vault_too_short, e.resId)
    }

    // ======================= helpers =======================

    private fun vaultError(block: () -> Unit): VaultCipher.VaultException {
        try {
            block()
        } catch (e: VaultCipher.VaultException) {
            return e
        }
        fail("应当抛出 VaultException")
        throw AssertionError("unreachable")
    }

    private fun slottedV2(iter: Int, magic: String = VaultCipher.MAGIC_V2): ByteArray {
        val slot = JSONObject().apply {
            put("id", "pass")
            put("kdf", "pbkdf2-sha256")
            put("iter", iter)
            put("salt", b64(ByteArray(16) { it.toByte() }))
            put("iv", b64(ByteArray(12) { it.toByte() }))
            // 结构合法（48 字节 = 32B DEK + 16B tag），内容全是占位——口令不匹配时解包失败
            put("wrapped", b64(ByteArray(48) { 0x5A }))
        }
        val header = JSONObject().apply {
            put("fmt", 2)
            put("cipher", "aes-256-gcm")
            put("schema_version", 21)
            put("created_at", "2026-10-31T12:00:00")
            put("iv", b64(ByteArray(12) { it.toByte() }))
            put("slots", JSONArray().put(slot))
        }
        return assemble(magic, header.toString().toByteArray(Charsets.UTF_8), ByteArray(32) { 0x33 })
    }

    private fun legacyV1(iter: Int): ByteArray {
        val header = JSONObject().apply {
            put("kdf", "pbkdf2-sha256")
            put("iter", iter)
            put("salt", b64(ByteArray(16) { it.toByte() }))
            put("iv", b64(ByteArray(12) { it.toByte() }))
            put("schema_version", 21)
            put("created_at", "2026-10-31T12:00:00")
            put("cipher", "aes-256-gcm")
        }
        return assemble(VaultCipher.MAGIC_V1, header.toString().toByteArray(Charsets.UTF_8), ByteArray(32) { 0x33 })
    }

    /** magic(8) + headerLen(BE int32) + headerBytes + ct。 */
    private fun assemble(magic: String, headerBytes: ByteArray, ct: ByteArray): ByteArray {
        val out = ByteArray(12 + headerBytes.size + ct.size)
        System.arraycopy(magic.toByteArray(Charsets.US_ASCII), 0, out, 0, 8)
        writeBe(out, 8, headerBytes.size)
        System.arraycopy(headerBytes, 0, out, 12, headerBytes.size)
        System.arraycopy(ct, 0, out, 12 + headerBytes.size, ct.size)
        return out
    }

    /** 前缀 + 任意 4 字节 headerLen 字段 + 指定长度的占位 body。 */
    private fun rawFile(magic: String, lenBytes: IntArray, body: Int): ByteArray {
        val out = ByteArray(12 + body)
        System.arraycopy(magic.toByteArray(Charsets.US_ASCII), 0, out, 0, 8)
        for (i in 0 until 4) out[8 + i] = lenBytes[i].toByte()
        return out
    }

    private fun beInt(v: Int): IntArray = intArrayOf(
        (v ushr 24) and 0xFF, (v ushr 16) and 0xFF, (v ushr 8) and 0xFF, v and 0xFF,
    )

    private fun writeBe(buf: ByteArray, off: Int, v: Int) {
        buf[off] = ((v ushr 24) and 0xFF).toByte()
        buf[off + 1] = ((v ushr 16) and 0xFF).toByte()
        buf[off + 2] = ((v ushr 8) and 0xFF).toByte()
        buf[off + 3] = (v and 0xFF).toByte()
    }

    private fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
}
