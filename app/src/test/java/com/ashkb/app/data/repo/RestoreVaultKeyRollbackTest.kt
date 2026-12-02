package com.ashkb.app.data.repo

import android.content.Context
import androidx.room.Room
import com.ashkb.app.data.backup.BackupEngine
import com.ashkb.app.data.backup.VaultKeyStore
import com.ashkb.app.data.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * v1.3.2 独立审查 §4.1：恢复失败时「本次采纳的备份密钥」必须退回。
 *
 * 为什么这一组不可省：v1.2.21 的 F4 修复只在 `BackupRepository.restore` 的 `catch` 分支回滚密钥，
 * 而双校验失败是**正常返回**（`VerifyResult.rowsOk=false`，不抛异常）——最常见的失败路径恰好
 * 绕开了回滚。`VaultKeyStoreTest` 证明的是「回滚 API 本身可用」，`RestoreRollbackTest` 证明的是
 * 「库整体回滚」，本组把两者接起来，断言**仓库层在 rowsOk=false 时真的调用了回滚**。
 *
 * 反例（如果用户真遇到）：本机本来没密钥（换机），恢复了一份带自己 vault key 的备份，校验失败。
 * 库回滚了，钥匙却留下了：本机后续备份/附件全用新 key，原设备的备份再进来一律 MISMATCH，
 * `generate()` 又拒绝覆盖，App 内没有清除出口，只能清应用数据。
 *
 * 测试库用单线程 Executor 注入（同 `AttachmentCascadeDeleteTest`）：Robolectric 的 legacy
 * SQLite 影子把连接绑定到线程，Room 默认的多线程池会报 `Illegal connection pointer`。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RestoreVaultKeyRollbackTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var executor: ExecutorService
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context.getSharedPreferences("vault_config", Context.MODE_PRIVATE)
            .edit().clear().commit()
        val name = "restore-vault-key-rollback-test.db"
        context.deleteDatabase(name)
        executor = Executors.newSingleThreadExecutor()
        db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .setQueryExecutor(executor)
            .setTransactionExecutor(executor)
            .allowMainThreadQueries()
            .build()
        db.openHelper.writableDatabase
    }

    @After
    fun tearDown() {
        db.close()
        executor.shutdown()
    }

    @Test
    fun `双校验失败时本次采纳的备份密钥必须退回`() = runBlocking(Dispatchers.IO) {
        val store = store()
        assertEquals("前置：本机无密钥才会采纳", VaultKeyStore.KeyState.ABSENT, store.state())
        val backupKey = key(7)
        val raw = db.openHelper.writableDatabase
        val broken = brokenManifest(BackupEngine.export(raw, STAMP).payload)

        val result = repo(store).restore(
            BackupRepository.DecryptedFile(
                payload = broken,
                schemaVersion = BackupEngine.schemaVersion(raw),
                createdAt = STAMP,
                vaultKey = backupKey,
            ),
            snapshotPassword = SNAPSHOT_PASSWORD,
        )

        assertFalse("预置条件：双校验确实失败", result.rowsOk)
        assertEquals(
            "恢复失败后密钥必须退回，不能把本机锁进备份的密钥域",
            VaultKeyStore.KeyState.ABSENT,
            store.state(),
        )
    }

    @Test
    fun `恢复成功时采纳的备份密钥必须保留`() = runBlocking(Dispatchers.IO) {
        val store = store()
        val backupKey = key(9)
        val raw = db.openHelper.writableDatabase
        val payload = BackupEngine.export(raw, STAMP).payload

        val result = repo(store).restore(
            BackupRepository.DecryptedFile(
                payload = payload,
                schemaVersion = BackupEngine.schemaVersion(raw),
                createdAt = STAMP,
                vaultKey = backupKey,
            ),
            snapshotPassword = SNAPSHOT_PASSWORD,
        )

        assertTrue("对照组：恢复成功", result.rowsOk)
        assertEquals("成功恢复不能误删刚采纳的密钥", VaultKeyStore.KeyState.PRESENT, store.state())
        assertArrayEquals(backupKey, store.current())
    }

    @Test
    fun `本次没有采纳密钥时失败恢复不得删除本机已有密钥`() = runBlocking(Dispatchers.IO) {
        val store = store()
        val localKey = key(3)
        assertTrue("前置：本机已有密钥", store.adoptIfAbsent(localKey))
        val raw = db.openHelper.writableDatabase
        val broken = brokenManifest(BackupEngine.export(raw, STAMP).payload)

        val result = repo(store).restore(
            BackupRepository.DecryptedFile(
                payload = broken,
                schemaVersion = BackupEngine.schemaVersion(raw),
                createdAt = STAMP,
                vaultKey = localKey, // 与本机相同 ⇒ VaultKeyDomain.PROCEED，adoptIfAbsent 返回 false
            ),
            snapshotPassword = SNAPSHOT_PASSWORD,
        )

        assertFalse("预置条件：双校验确实失败", result.rowsOk)
        assertEquals("没采纳过就不能回滚，否则会删掉用户原有密钥", VaultKeyStore.KeyState.PRESENT, store.state())
        assertArrayEquals(localKey, store.current())
    }

    // ---------------- 测试基建 ----------------

    private fun store(): VaultKeyStore = VaultKeyStore(context, ::fakeEncrypt, ::fakeDecrypt)

    private fun repo(store: VaultKeyStore): BackupRepository =
        BackupRepository(context, ::fakeEncrypt, ::fakeDecrypt, vaultKeyStore = store, db = db)

    /** 假密文：可逆且明显不是真密文；KeystoreCipher 在 JVM 上必然抛 AndroidKeyStore not found。 */
    private fun fakeEncrypt(plain: String): String = "F:" + plain.reversed()

    private fun fakeDecrypt(blob: String): String {
        require(blob.startsWith("F:")) { "bad ciphertext" }
        return blob.removePrefix("F:").reversed()
    }

    private fun key(seed: Int) = ByteArray(32) { seed.toByte() }

    /**
     * 只改 manifest 的声明行数，不动 tables 里的行：insertTable 照常成功，
     * `verifyAgainst` 的 rows 比对失败 ⇒ rowsOk=false，事务整体回滚。
     */
    private fun brokenManifest(payload: String): String {
        val root = JSONObject(payload)
        val manifest = root.getJSONObject("manifest")
        val table = manifest.keys().next()
        val entry = manifest.getJSONObject(table)
        entry.put("rows", entry.getInt("rows") + 1)
        return root.toString()
    }

    private companion object {
        const val STAMP = "2026-12-02T00:00:00Z"
        val SNAPSHOT_PASSWORD = "snapshot-pass".toCharArray()
    }
}
