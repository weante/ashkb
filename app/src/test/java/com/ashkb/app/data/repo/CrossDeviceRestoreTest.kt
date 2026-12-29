package com.ashkb.app.data.repo

import android.content.Context
import androidx.room.Room
import com.ashkb.app.R
import com.ashkb.app.data.backup.BackupEngine
import com.ashkb.app.data.backup.VaultCipher
import com.ashkb.app.data.backup.VaultKeyStore
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.entity.LedgerStatus
import com.ashkb.app.data.entity.LedgerType
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v1.3.5：**跨设备恢复**端到端（换机路径）。
 *
 * 为什么这组此前为零覆盖：`VaultKeyDomainTest` 只测纯函数「该走 ADOPT / PROCEED / MISMATCH」，
 * `VaultKeyStoreTest` 只测「采纳 / 回滚 API 本身」，`RestoreVaultKeyRollbackTest` 只用
 * **手工构造**的 `DecryptedFile`（固定 vaultKey）验证失败回滚——没有任何一条测试真的走过
 * 「设备 A 用真实 v3 加密备份 → 设备 B（无密钥）解密自校验 → 恢复采纳 A 的密钥 → 库里数据
 * 与 A 的附件密文都能用这把密钥读 → B 再备份仍留在同一密钥域」的完整链路。
 *
 * 本组用两份独立的 Room 库模拟两台设备（同一 Robolectric 进程内无法真的有两个 Context，
 * 但 prefs 与数据库都按设备状态清空/重建），真实的 `VaultCipher.encryptV3/decrypt`、
 * `decryptAndSelfCheck`、`BackupRepository.restore` 全部照生产路径走。
 *
 * 同时钉住反例：设备 B 若已经自建了另一把密钥（不同密钥域），恢复必须在**任何写入之前**
 * 被拒（resId=backup_err_vault_key_mismatch），库、密钥、快照目录都不留变化。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CrossDeviceRestoreTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var executor: ExecutorService
    private val opened = mutableListOf<AppDatabase>()

    @Before
    fun setUp() {
        vaultPrefs().edit().clear().commit()
        File(context.filesDir, "backups").deleteRecursively()
        executor = Executors.newSingleThreadExecutor()
    }

    @After
    fun tearDown() {
        opened.forEach { runCatching { it.close() } }
        opened.clear()
        executor.shutdown()
        vaultPrefs().edit().clear().commit()
    }

    @Test
    fun `设备A的v3备份恢复进无密钥的新设备B：采纳密钥、数据与附件密文可读、再备份同域`() =
        runBlocking(Dispatchers.IO) {
            // ---- 设备 A：有数据、有自己生成的 vault key，做一份真实本地备份 ----
            val dbA = freshDb("cross-device-a.db")
            insertProfile(dbA, "设备A的用户")
            insertKb(dbA, "设备A的知识条目")
            insertWeight(dbA, "w-a", 70.5)
            val storeA = store()
            assertEquals("前置：设备 A 尚无密钥", VaultKeyStore.KeyState.ABSENT, storeA.state())
            val keyA = storeA.initializeIfAbsent()
            assertNotNull("设备 A 应生成 vault key", keyA)
            val repoA = repo(storeA, dbA)

            val outcome = repoA.backupLocal(PASSWORD)
            val bytes = outcome.file.readBytes()
            val blobFromA = VaultCipher.encryptBlob(
                keyA!!, "A 的附件原文，换机后也要能读".toByteArray(Charsets.UTF_8), ATTACHMENT_ID,
            )

            // ---- 换机：设备 B 全新（prefs 清空 ⇒ vault key 缺席），库是另一份 ----
            vaultPrefs().edit().clear().commit()
            val dbB = freshDb("cross-device-b.db")
            insertProfile(dbB, "设备B的旧数据")
            val storeB = store()
            assertEquals("前置：设备 B 没有任何密钥", VaultKeyStore.KeyState.ABSENT, storeB.state())
            val repoB = repo(storeB, dbB)
            val beforeB = BackupEngine.export(dbB.openHelper.writableDatabase, STAMP).payload
            val snapshotsBefore = preRestoreFiles()

            // 校验阶段只「看一眼」：不得采纳密钥
            val decrypted = repoB.decryptAndSelfCheck(bytes, PASSWORD)
            assertArrayEquals("解密出的应是设备 A 的 vault key", keyA, decrypted.vaultKey)
            assertEquals(
                "校验阶段不得采纳密钥（用户可能点取消）",
                VaultKeyStore.KeyState.ABSENT,
                storeB.state(),
            )

            // ---- 用户确认恢复 ----
            val result = repoB.restore(decrypted, PASSWORD)
            assertTrue("rowsOk：${result.rowDetails}", result.rowsOk)
            assertTrue("shaOk：${result.rowDetails}", result.shaOk)
            assertEquals(
                "恢复成功后设备 B 必须采纳设备 A 的 vault key",
                VaultKeyStore.KeyState.PRESENT,
                storeB.state(),
            )
            assertArrayEquals("本机密钥即备份携带的密钥", keyA, storeB.current())

            // 数据是设备 A 的（设备 B 的旧 profile 被 full rollback 覆盖）
            assertEquals("设备A的用户", profileName(dbB))
            assertEquals("设备A的知识条目", kbTitle(dbB, KB_ID))
            assertEquals("设备A的体重", 70.5, weightOf(dbB, "w-a"), 0.0)

            // 附件密文：设备 A 用 keyA 加密的 blob，换机后可用 B 采纳的密钥解开
            val plain = VaultCipher.decryptBlob(storeB.current()!!, blobFromA, ATTACHMENT_ID)
            assertEquals(
                "设备 A 的附件密文恢复后可读",
                "A 的附件原文，换机后也要能读",
                String(plain, Charsets.UTF_8),
            )

            // pre-restore 快照在采纳（keyA）之后写，因此可用同一口令解开且密钥域为 keyA
            val snapshotsAfter = preRestoreFiles()
            assertEquals("恢复应在本地留一份 pre-restore 快照", snapshotsBefore.size + 1, snapshotsAfter.size)
            val snapshot = snapshotsAfter.first { it !in snapshotsBefore }
            val snapDecrypted = VaultCipher.decrypt(PASSWORD, snapshot.readBytes())
            assertArrayEquals("快照与恢复后的本机同处一个密钥域", keyA, snapDecrypted.vaultKey)
            assertTrue("快照应能还原出设备 B 恢复前的内容", snapDecrypted.payload.contains("设备B的旧数据"))

            // 设备 B 恢复后再备份：仍用同一把 keyA 加密（未被新生成/覆盖）
            val again = repoB.backupLocal(PASSWORD)
            val againDecrypted = VaultCipher.decrypt(PASSWORD, again.file.readBytes())
            assertArrayEquals("换机后再备份仍应在同一密钥域", keyA, againDecrypted.vaultKey)

            // 台账有成功的恢复记录
            val ledger = dbB.backupLedgerDao().latestByType(LedgerType.RESTORE.name)
            assertNotNull("恢复应写台账", ledger)
            assertEquals(LedgerStatus.SUCCESS.name, ledger!!.status)
            assertFalse("前置：设备 B 恢复前的库与恢复后的导出不同", beforeB == BackupEngine.export(dbB.openHelper.writableDatabase, STAMP).payload)
        }

    @Test
    fun `设备B已自建密钥（不同密钥域）时恢复被拒且库密钥快照均不变`() = runBlocking(Dispatchers.IO) {
        // 设备 A 的备份
        val dbA = freshDb("cross-device-mismatch-a.db")
        insertProfile(dbA, "设备A的用户")
        insertKb(dbA, "设备A的知识条目")
        val storeA = store()
        val keyA = storeA.initializeIfAbsent()!!
        val bytes = repo(storeA, dbA).backupLocal(PASSWORD).file.readBytes()

        // 设备 B：已经自建了另一把密钥
        vaultPrefs().edit().clear().commit()
        val dbB = freshDb("cross-device-mismatch-b.db")
        insertProfile(dbB, "设备B的用户")
        insertKb(dbB, "设备B自己的知识条目")
        val storeB = store()
        val keyB = storeB.initializeIfAbsent()!!
        assertFalse("前置：两把密钥必须不同", keyA.contentEquals(keyB))
        val repoB = repo(storeB, dbB)
        val beforeB = BackupEngine.export(dbB.openHelper.writableDatabase, STAMP).payload
        val ledgerBefore = dbB.backupLedgerDao().latestByType(LedgerType.RESTORE.name)
        val snapshotsBefore = preRestoreFiles()

        val decrypted = repoB.decryptAndSelfCheck(bytes, PASSWORD)
        val error = runCatching { repoB.restore(decrypted, PASSWORD) }.exceptionOrNull()

        val be = error as? BackupEngine.BackupException
        assertNotNull("不同密钥域必须被拒，实际：$error", be)
        assertEquals(R.string.backup_err_vault_key_mismatch, be!!.resId)
        assertTrue("错误信息应可解释", be.message.orEmpty().contains("不同密钥域"))

        assertEquals("拒绝发生在任何写入之前：设备 B 的库一字未变", beforeB, BackupEngine.export(dbB.openHelper.writableDatabase, STAMP).payload)
        assertEquals("设备 B 的用户数据仍在", "设备B的用户", profileName(dbB))
        assertArrayEquals("设备 B 自己的密钥不得被覆盖", keyB, storeB.initializeIfAbsent())
        assertEquals("被拒的恢复不得写台账", ledgerBefore, dbB.backupLedgerDao().latestByType(LedgerType.RESTORE.name))
        assertEquals("被拒的恢复不得写 pre-restore 快照", snapshotsBefore.size, preRestoreFiles().size)
        assertNull("前置：设备 B 原本没有恢复台账记录", ledgerBefore)
    }

    @Test
    fun `自校验拒绝 manifest 与 tables 表清单不一致的备份`() = runBlocking(Dispatchers.IO) {
        val db = freshDb("selfcheck-manifest.db")
        val key = store().initializeIfAbsent()!!
        // v1.3.8（B11）：tables 多了一张 manifest 里没有的表——行数与 SHA 都无从校验。
        // 旧实现只遍历 manifest 的键，照样报「文件完整」；恢复却会把它 copyTable 进主库。
        val payload = """{"format":"ashkb-full","schema_version":22,"tables":{"kb_entries":[]},"manifest":{}}"""
        val bytes = VaultCipher.encryptV3(key, PASSWORD, null, payload, 22, STAMP)

        val e = runCatching { repo(store(), db).decryptAndSelfCheck(bytes, PASSWORD) }.exceptionOrNull()

        val be = e as? BackupEngine.BackupException
        assertNotNull("表清单不一致必须被拒，实际：$e", be)
        assertEquals(R.string.backup_err_selfcheck_manifest, be!!.resId)
    }

    // ---- v1.3.15（P1-7）：空设备不隐式生成密钥 + 空库可重置 ----

    @Test
    fun `空设备直接备份不会隐式生成密钥且报先恢复或创建`() = runBlocking(Dispatchers.IO) {
        val db = freshDb("no-implicit-key.db")
        insertProfile(db, "新设备用户")
        val store = store()
        assertEquals(VaultKeyStore.KeyState.ABSENT, store.state())
        val repo = repo(store, db)

        val e = runCatching { repo.backupLocal(PASSWORD) }.exceptionOrNull()

        val be = e as? BackupEngine.BackupException
        assertNotNull("无密钥的本机备份必须报错，实际：$e", be)
        assertEquals(R.string.backup_err_vault_key_absent, be!!.resId)
        assertEquals("失败的备份不得生成/占用任何密钥", VaultKeyStore.KeyState.ABSENT, store.state())
        assertNull("空设备不应留下密钥", store.current())
        assertNull("失败前不得写台账", db.backupLedgerDao().latestByType(LedgerType.BACKUP.name))
    }

    @Test
    fun `重置本机密钥仅允许空库无附件且重置后仍不在后台生成密钥`() = runBlocking(Dispatchers.IO) {
        val db = freshDb("vault-reset-guard.db")
        val store = store()
        assertEquals("空设备无密钥，无需重置", VaultKeyStore.KeyState.ABSENT, store.state())
        val repo = repo(store, db)
        assertFalse(repo.isFreshDeviceForVaultReset())
        assertFalse("无密钥时重置调用必须无效", repo.resetVaultKeyForFreshDevice())

        assertNotNull("显式创建本机密钥", store.initializeIfAbsent())
        assertTrue("空库且无附件：可重置", repo.isFreshDeviceForVaultReset())

        // 有用户数据（profile）时不允许重置。
        insertProfile(db, "有数据的设备")
        assertFalse("有用户数据时必须拒绝", repo.isFreshDeviceForVaultReset())
        assertFalse(repo.resetVaultKeyForFreshDevice())
        assertTrue("被拒时密钥仍在", store.current() != null)

        // 清掉 profile，但写入一条「已软删除」的附件行：依然算有附件，不许重置。
        db.openHelper.writableDatabase.execSQL("DELETE FROM `profile`")
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO `checkup_attachments` (`id`,`kind`,`file_name`,`size_bytes`,`created_at`,`deleted_at`) " +
                "VALUES (?,?,?,?,?,?)",
            arrayOf("catt-reset-guard", "PDF", "gone.pdf", 1L, STAMP, STAMP),
        )
        assertFalse("即使附件已软删除也必须拒绝重置", repo.isFreshDeviceForVaultReset())
        assertFalse(repo.resetVaultKeyForFreshDevice())
        assertTrue("被拒时密钥仍在", store.current() != null)
    }

    @Test
    fun `恢复v2备份不生成密钥_之后的备份按未创建报错_仍能恢复旧v3`() = runBlocking(Dispatchers.IO) {
        // 设备 A：已有密钥，做一份 v3；另外导出同一时刻的明文用于构造 v2（无 vault key）。
        val dbA = freshDb("v2-then-v3-a.db")
        insertProfile(dbA, "设备A的旧数据")
        insertKb(dbA, "设备A的知识条目")
        val storeA = store()
        val keyA = storeA.initializeIfAbsent()!!
        val repoA = repo(storeA, dbA)
        val v3Bytes = repoA.backupLocal(PASSWORD).file.readBytes()
        val schema = BackupEngine.schemaVersion(dbA.openHelper.writableDatabase)
        val v2Bytes = VaultCipher.encrypt(
            PASSWORD, null, BackupEngine.export(dbA.openHelper.writableDatabase, STAMP).payload,
            schema, STAMP,
        )

        // 设备 B：全新空库无密钥。先恢复 v2。
        vaultPrefs().edit().clear().commit()
        val dbB = freshDb("v2-then-v3-b.db")
        val storeB = store()
        val repoB = repo(storeB, dbB)
        val snapshotsBefore = preRestoreFiles()

        val decV2 = repoB.decryptAndSelfCheck(v2Bytes, PASSWORD)
        assertNull("v2 备份不应携带 vault key", decV2.vaultKey)
        val resultV2 = repoB.restore(decV2, PASSWORD)
        assertTrue("v2 恢复应成功：${resultV2.rowDetails}", resultV2.rowsOk)
        assertEquals(
            "恢复 v2 不能为了拍 pre-restore 快照而隐式生成密钥",
            VaultKeyStore.KeyState.ABSENT,
            storeB.state(),
        )
        val v2Snapshot = preRestoreFiles().first { it !in snapshotsBefore }
        val snapshotDec = VaultCipher.decrypt(PASSWORD, v2Snapshot.readBytes())
        assertNull("无密钥的 v2 恢复，其快照应为不带 vault key 的 v2 信封", snapshotDec.vaultKey)
        assertTrue("v2 快照仍应可解开并是完整备份格式", snapshotDec.payload.contains("ashkb-full"))

        // 此时在 B 上备份仍必须报「请先创建或恢复」——不能偷偷生成。
        val backupError = runCatching { repoB.backupLocal(PASSWORD) }.exceptionOrNull()
        val be = backupError as? BackupEngine.BackupException
        assertNotNull("无密钥的 B 备份应报错，实际：$backupError", be)
        assertEquals(R.string.backup_err_vault_key_absent, be!!.resId)
        assertEquals(VaultKeyStore.KeyState.ABSENT, storeB.state())

        // 随后恢复旧手机的 v3：因为 B 仍然没有密钥，能正常 ADOPT 并继续使用同一密钥域。
        val decV3 = repoB.decryptAndSelfCheck(v3Bytes, PASSWORD)
        val resultV3 = repoB.restore(decV3, PASSWORD)
        assertTrue("恢复 v3 应成功：${resultV3.rowDetails}", resultV3.rowsOk)
        assertArrayEquals("必须采纳旧手机 A 的密钥", keyA, storeB.current())
        assertEquals(VaultKeyStore.KeyState.PRESENT, storeB.state())
        assertEquals("设备A的旧数据", profileName(dbB))
    }

    @Test
    fun `空设备创建新密钥会拦截旧v3_空库重置后可恢复旧v3`() = runBlocking(Dispatchers.IO) {
        // 设备 A 的旧 v3 备份（带密钥）。
        val dbA = freshDb("reset-adopt-a.db")
        insertProfile(dbA, "设备A的用户")
        val storeA = store()
        val keyA = storeA.initializeIfAbsent()!!
        val bytes = repo(storeA, dbA).backupLocal(PASSWORD).file.readBytes()

        // 设备 B 空库，用户先点了「创建本机密钥」：按设计落入新密钥域，旧 v3 被拒。
        vaultPrefs().edit().clear().commit()
        val dbB = freshDb("reset-adopt-b.db")
        val storeB = store()
        val repoB = repo(storeB, dbB)
        val keyB = storeB.initializeIfAbsent()!!
        assertFalse("前置：新设备 B 自建的是不同密钥", keyA.contentEquals(keyB))

        val dec = repoB.decryptAndSelfCheck(bytes, PASSWORD)
        val rejected = runCatching { repoB.restore(dec, PASSWORD) }.exceptionOrNull()
        val be = rejected as? BackupEngine.BackupException
        assertNotNull("不同密钥域必须先被拒绝，实际：$rejected", be)
        assertEquals(R.string.backup_err_vault_key_mismatch, be!!.resId)
        assertEquals("被拒后 B 的密钥不变", VaultKeyStore.KeyState.PRESENT, storeB.state())

        // 空库且无附件 ⇒ 允许两次确认后的重置（这里调用仓库层，确认交互在 UI 层）。
        assertTrue("B 是空库，应允许重置", repoB.isFreshDeviceForVaultReset())
        assertTrue(repoB.resetVaultKeyForFreshDevice())
        assertEquals("重置后回到 ABSENT", VaultKeyStore.KeyState.ABSENT, storeB.state())
        assertNull(storeB.current())

        // 现在旧 v3 可恢复并采纳 A 的密钥。
        val result = repoB.restore(dec, PASSWORD)
        assertTrue("重置后恢复旧 v3 应成功：${result.rowDetails}", result.rowsOk)
        assertArrayEquals("恢复后必须采纳旧手机 A 的密钥", keyA, storeB.current())
        assertEquals("设备A的用户", profileName(dbB))
    }

    // ---------------- 测试基建 ----------------

    private fun vaultPrefs() = context.getSharedPreferences("vault_config", Context.MODE_PRIVATE)

    private fun store(): VaultKeyStore = VaultKeyStore(context, ::fakeEncrypt, ::fakeDecrypt)

    private fun repo(store: VaultKeyStore, db: AppDatabase): BackupRepository =
        BackupRepository(context, ::fakeEncrypt, ::fakeDecrypt, vaultKeyStore = store, db = db)

    private fun freshDb(name: String): AppDatabase {
        context.deleteDatabase(name)
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .setQueryExecutor(executor)
            .setTransactionExecutor(executor)
            .allowMainThreadQueries()
            .build()
        opened += db
        db.openHelper.writableDatabase
        return db
    }

    private fun preRestoreFiles(): List<File> =
        File(context.filesDir, "backups").listFiles()
            ?.filter { it.name.startsWith(PRE_RESTORE_PREFIX) }
            ?: emptyList()

    private fun insertProfile(db: AppDatabase, name: String) {
        db.openHelper.writableDatabase.execSQL(
            "INSERT OR REPLACE INTO `profile` (`id`,`display_name`,`diagnosis`,`hla_b27`,`disease_stage`," +
                "`ui_mode`,`created_at`,`updated_at`) VALUES (?,?,?,?,?,?,?,?)",
            arrayOf(1L, name, "AS", "阳性", "controlled", "standard", STAMP, STAMP),
        )
    }

    private fun insertKb(db: AppDatabase, title: String) {
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO `kb_entries` (`id`,`category`,`title`,`summary`,`severity_level`," +
                "`applicable_scene`,`source_name`,`source_url`,`source_tier`,`adapted_at`," +
                "`review_due`,`version`,`payload`,`search_text`,`user_note`) " +
                "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            arrayOf(
                KB_ID, "interaction", title, "跨设备用条目", "low",
                "", "", "", "USR", "2026-01-01",
                "9999-12-31", 1, """{"content":"cross-device"}""", "cross-device search", null,
            ),
        )
    }

    private fun insertWeight(db: AppDatabase, id: String, kg: Double) {
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO `weight_logs` (`id`,`date`,`recorded_at`,`backfill`,`weight_kg`,`notes`) " +
                "VALUES (?,?,?,?,?,?)",
            arrayOf(id, "2026-12-01", STAMP, 0, kg, null),
        )
    }

    private fun profileName(db: AppDatabase): String? =
        db.openHelper.readableDatabase.query("SELECT `display_name` FROM `profile` WHERE `id` = 1")
            .use { c -> if (c.moveToFirst()) c.getString(0) else null }

    private fun kbTitle(db: AppDatabase, id: String): String? =
        db.openHelper.readableDatabase.query("SELECT `title` FROM `kb_entries` WHERE `id` = ?", arrayOf(id))
            .use { c -> if (c.moveToFirst()) c.getString(0) else null }

    private fun weightOf(db: AppDatabase, id: String): Double =
        db.openHelper.readableDatabase.query("SELECT `weight_kg` FROM `weight_logs` WHERE `id` = ?", arrayOf(id))
            .use { c -> c.moveToFirst(); c.getDouble(0) }

    /** 假密文：可逆且明显不是真密文；KeystoreCipher 在 JVM 上必然抛 AndroidKeyStore not found。 */
    private fun fakeEncrypt(plain: String): String = "F:" + plain.reversed()

    private fun fakeDecrypt(blob: String): String {
        require(blob.startsWith("F:")) { "bad ciphertext" }
        return blob.removePrefix("F:").reversed()
    }

    private companion object {
        const val STAMP = "2026-12-24T00:00:00Z"
        const val KB_ID = "kb-cross-device-1"
        const val ATTACHMENT_ID = "catt-cross-device-1"
        val PASSWORD = "cross-device-pass".toCharArray()
    }
}
