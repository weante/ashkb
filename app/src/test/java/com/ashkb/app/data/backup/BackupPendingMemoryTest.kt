package com.ashkb.app.data.backup

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.11（审查报告 B8 余量）：待确认的备份只留密文，不再把整库明文常驻在 `_pendingRestore`。
 *
 * ### 为什么一半行为、一半源码断言
 * 行为侧：整表摘要从「先拼 join 串再取 SHA-256」改成流式喂 `MessageDigest`，必须与旧算法
 * 逐字节等价——否则老备份的 `table_sha` 全部对不上，恢复会被误判为「内容被改动」。
 * 源码侧：内存峰值是「对象还挂在状态里」的问题，JVM 上既构造不出 `BackupViewModel`
 * （要 Application + AndroidKeyStore + 真 Room 库），也量不准 ART 的堆——所以用与
 * [BackupBatch2GuardTest] 相同的做法，把「待确认态里有什么」钉死在类型与赋值上。
 */
class BackupPendingMemoryTest {

    private val root: File by lazy {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").exists()) return@lazy dir
            dir = dir.parentFile
        }
        File(".")
    }

    private fun readSource(relative: String): String = File(root, relative).readText()

    private val engineSrc = "app/src/main/java/com/ashkb/app/data/backup/BackupEngine.kt"
    private val repoPath = "app/src/main/java/com/ashkb/app/data/repo/BackupRepository.kt"
    private val vmSrc = "app/src/main/java/com/ashkb/app/ui/backup/BackupViewModel.kt"

    // ---------------- 行为：流式摘要与旧算法等价 ----------------

    /** 旧实现：`sha256Hex(lines.sorted().joinToString("\n").toByteArray(Charsets.UTF_8))`。 */
    private fun legacySha(lines: List<String>): String =
        MessageDigest.getInstance("SHA-256").digest(
            lines.sorted().joinToString("\n").toByteArray(Charsets.UTF_8),
        ).joinToString("") { "%02x".format(it) }

    @Test
    fun `流式整表摘要与旧的 join 算法逐字节等价`() {
        val samples = listOf(
            emptyList(),
            listOf("only-one-row"),
            listOf("{\"id\":2,\"name\":\"b\"}", "{\"id\":1,\"name\":\"a\"}"),
            listOf("z", "a", "m", "a"), // 重复行、乱序
            listOf("含中文的标题", "with \"quotes\" and \\backslash\\", "tab\there"),
            // 行内自带换行符：旧算法把它们直接拼进同一个串里，流式算法也必须原样喂进去
            listOf("line1\nline2", "line3"),
        )
        for (lines in samples) {
            assertEquals(
                "流式摘要必须与旧算法等价（行数=${lines.size}）",
                legacySha(lines),
                BackupEngine.sortedLinesSha256(lines),
            )
        }
    }

    @Test
    fun `摘要与输入顺序无关`() {
        val a = listOf("{\"id\":1}", "{\"id\":2}", "{\"id\":3}")
        assertEquals(BackupEngine.sortedLinesSha256(a), BackupEngine.sortedLinesSha256(a.reversed()))
    }

    // ---------------- 源码守卫：待确认态里没有明文 ----------------

    @Test
    fun `待确认态的类型里没有明文 payload`() {
        val repo = readSource(repoPath)
        val start = repo.indexOf("class PendingBackup(")
        assertTrue("找不到 BackupRepository.PendingBackup —— 被改名了？", start >= 0)
        val header = repo.substring(start, repo.indexOf(")", start) + 1)
        assertTrue("PendingBackup 必须保留密文原件 bytes", header.contains("val bytes: ByteArray"))
        assertTrue("PendingBackup 必须保留 schemaVersion（待确认块展示用）", header.contains("val schemaVersion: Int"))
        assertTrue("PendingBackup 必须保留 createdAt（待确认块展示用）", header.contains("val createdAt: String"))
        assertTrue("PendingBackup 必须保留 totalRows（提示文案用）", header.contains("val totalRows: Int"))
        assertFalse(
            "待确认态不得再持有解密后的明文：PendingBackup 里出现了 payload —— B8 余量回退了",
            header.contains("payload"),
        )
    }

    @Test
    fun `pendingRestore 只装 PendingBackup，验真后不再把 DecryptedFile 存进状态`() {
        val vm = readSource(vmSrc)
        assertTrue(
            "pendingRestore 的类型必须是 BackupRepository.PendingBackup?",
            vm.contains("private val _pendingRestore = MutableStateFlow<BackupRepository.PendingBackup?>(null)"),
        )
        assertTrue(
            "对外暴露的 pendingRestore 也必须是 PendingBackup 流",
            vm.contains("val pendingRestore: StateFlow<BackupRepository.PendingBackup?> = _pendingRestore"),
        )
        val verifyStart = vm.indexOf("private suspend fun verifyBytes(")
        assertTrue("找不到 verifyBytes —— 被改名了？", verifyStart >= 0)
        val verify = vm.substring(verifyStart, vm.indexOf("\n    /**", verifyStart + 10).let { if (it < 0) vm.length else it })
        assertTrue(
            "verifyBytes 必须把密文与摘要装进 PendingBackup",
            verify.contains("_pendingRestore.value = BackupRepository.PendingBackup("),
        )
        assertFalse(
            "verifyBytes 不得再把 decryptAndSelfCheck 的结果整个存进 _pendingRestore（明文会常驻）",
            verify.contains("_pendingRestore.value = d"),
        )
    }

    @Test
    fun `执行恢复时用同一份密文重新解密，明文只在恢复那一段存在`() {
        val vm = readSource(vmSrc)
        val doStart = vm.indexOf("fun doRestore()")
        assertTrue("找不到 doRestore —— 被改名了？", doStart >= 0)
        val doBody = vm.substring(doStart, vm.indexOf("\n    /**", doStart).let { if (it < 0) vm.length else it })
        val decryptAt = doBody.indexOf("repo.decryptAndSelfCheck(pending.bytes, pass)")
        val restoreAt = doBody.indexOf("repo.restore(d, pass, mode)")
        assertTrue("doRestore 必须用待确认的密文原件 + 口令重新解密", decryptAt >= 0)
        assertTrue("doRestore 必须把重新解出的 DecryptedFile 交给 restore", restoreAt >= 0)
        assertTrue("必须先用同一密文解密出 d，再调 restore", decryptAt < restoreAt)
    }

    @Test
    fun `解密出的明文字节数组用完即清零`() {
        val cipher = readSource("app/src/main/java/com/ashkb/app/data/backup/VaultCipher.kt")
        val hits = Regex("""plain\.fill\(0\)""").findAll(cipher).count()
        assertTrue(
            "VaultCipher 的两条解密路径（v1 / slotted）都必须在造出 String 后立刻清零 plain（实际 $hits 处）",
            hits >= 2,
        )
    }

    @Test
    fun `整表摘要不再拼整表 join 串`() {
        val engine = readSource(engineSrc)
        assertFalse(
            "BackupEngine 不应再出现 lines.joinToString(\"\\n\") —— 那会为整表再留两份副本",
            engine.contains("lines.joinToString(\"\\n\")"),
        )
        assertTrue("tableSha 必须走流式摘要", engine.contains("sortedLinesSha256(rows.map { it.toString() })"))
    }
}
