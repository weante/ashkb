package com.ashkb.app.data.backup

import android.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v1.3.9（C10）：`KeystoreCipher.decryptFromB64` 的长度校验只查 `blob.size > IV_LEN`。
 *
 * 信封是 `iv(12B) || ciphertext || tag(16B)`，合法的密文至少 12+16=28 字节。
 * 旧校验放行了 13..27 字节的截断密文，它们会一路走到 `doFinal` 才抛裸 `AEADBadTagException`——
 * 调用方把该异常当「Keystore 里的旧值坏了」兜底，但这里本应是「密文长度不合法」的快速拒绝。
 *
 * 用 Robolectric 是因为 `android.util.Base64` 在纯 JVM 单测里是未实现的空壳。
 * 真正的 `key()` 依赖 AndroidKeyStore，JVM 上必然抛 `KeyStoreException: AndroidKeyStore not found`——
 * 边界用例里那正是「长度闸已放行」的证据。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class KeystoreCipherLengthTest {

    private fun blobOf(size: Int): String = Base64.encodeToString(ByteArray(size) { 0x07 }, Base64.NO_WRAP)

    @Test
    fun `只有 iv 没有密文和 tag 时被长度校验拒绝`() {
        val e = runCatching { KeystoreCipher.decryptFromB64(blobOf(12)) }.exceptionOrNull()
        assertEquals("密文长度不合法", e?.message)
    }

    @Test
    fun `iv 后不足 16 字节 tag 的截断密文被长度校验拒绝`() {
        // 旧校验 `> 12` 会放行 27 字节；修复后应在进入 Cipher 之前就拦下
        val e = runCatching { KeystoreCipher.decryptFromB64(blobOf(27)) }.exceptionOrNull()
        assertEquals("密文长度不合法", e?.message)
    }

    @Test
    fun `iv 后只有 1 字节的截断密文也被长度校验拒绝`() {
        val e = runCatching { KeystoreCipher.decryptFromB64(blobOf(13)) }.exceptionOrNull()
        assertEquals("密文长度不合法", e?.message)
    }

    @Test
    fun `恰好 12 加 16 字节的最小信封通过长度校验`() {
        val e = runCatching { KeystoreCipher.decryptFromB64(blobOf(28)) }.exceptionOrNull()
        // 28 字节 = iv 12 + tag 16，长度合法；后续失败只能来自 Keystore 不可用 / GCM 认证，不再是长度错误
        assertNotEquals("密文长度不合法", e?.message)
        if (e == null) fail("全零 tag 不可能解密成功")
    }
}
