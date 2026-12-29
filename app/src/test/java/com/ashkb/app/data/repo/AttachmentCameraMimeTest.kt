package com.ashkb.app.data.repo

import android.content.Context
import androidx.room.Room
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.entity.CheckupAttachment
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlinx.coroutines.runBlocking
import org.junit.After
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
 * v1.3.9（C11）：附件两处「返回值/声明与实际不符」的小口子。
 *
 * ### 1. 相机文件的 MIME 写死 `image/jpeg`
 * `registerCameraFile` 从不看文件内容，也不看相机实际写了什么——部分机型相机输出 HEIC/HEIF
 * （甚至被系统设置成 PNG），库里却记着 `image/jpeg`，也不检查它到底是不是图片。现在按文件头
 * 魔数识别 JPEG / PNG / WebP / HEIC / HEIF，认不出的直接拒绝并删掉文件，不再入库。
 *
 * ### 2. `delete()` 恒返回 `true`
 * 文件 `delete()` 失败（被占用、目录占位等）或 DAO 抛错时也照样返回 true，调用方无从知道没删干净。
 * 现在只有「本地文件已不存在（删成功或本来就没有）**且**行已物理删除或已打墓碑」才返回 true。
 *
 * 测试库配单线程 Executor，原因同 [AttachmentCascadeDeleteTest]（Robolectric legacy SQLite 的线程亲和）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AttachmentCameraMimeTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private lateinit var executor: ExecutorService
    private lateinit var db: AppDatabase
    private lateinit var repo: AttachmentRepository

    @Before
    fun setUp() {
        val name = "attachment-camera-mime-test.db"
        context.deleteDatabase(name)
        executor = Executors.newSingleThreadExecutor()
        db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .setQueryExecutor(executor)
            .setTransactionExecutor(executor)
            .allowMainThreadQueries()
            .build()
        repo = AttachmentRepository(context, db)
    }

    @After
    fun tearDown() {
        db.close()
        executor.shutdown()
        dir().listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun dir(): File = File(context.filesDir, "checkup_attachments").apply { mkdirs() }

    private fun fileWith(name: String, bytes: ByteArray): File =
        File(dir(), name).apply { writeBytes(bytes) }

    private fun attachment(
        id: String,
        fileName: String,
        remotePath: String? = null,
    ) = CheckupAttachment(
        id = id,
        checkupId = "chk-1",
        kind = "PHOTO",
        fileName = fileName,
        mime = "image/jpeg",
        sizeBytes = 4,
        createdAt = "2026-12-27T10:00:00",
        remotePath = remotePath,
    )

    // ======================= 文件头识别 =======================

    private fun jpegBytes() = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)

    private fun pngBytes() = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D,
    )

    private fun webpBytes(): ByteArray = ByteArray(12).apply {
        "RIFF".toByteArray(Charsets.US_ASCII).copyInto(this, 0)
        "WEBP".toByteArray(Charsets.US_ASCII).copyInto(this, 8)
    }

    private fun ftypBytes(brand: String): ByteArray = ByteArray(12).apply {
        "ftyp".toByteArray(Charsets.US_ASCII).copyInto(this, 4)
        brand.toByteArray(Charsets.US_ASCII).copyInto(this, 8)
    }

    @Test
    fun `sniffImageMime 按文件头识别 JPEG PNG WebP HEIC HEIF`() {
        assertEquals("image/jpeg", AttachmentRepository.sniffImageMime(fileWith("a.jpg", jpegBytes())))
        assertEquals("image/png", AttachmentRepository.sniffImageMime(fileWith("a.png", pngBytes())))
        assertEquals("image/webp", AttachmentRepository.sniffImageMime(fileWith("a.webp", webpBytes())))
        assertEquals("image/heic", AttachmentRepository.sniffImageMime(fileWith("a.heic", ftypBytes("heic"))))
        assertEquals("image/heif", AttachmentRepository.sniffImageMime(fileWith("a.heif", ftypBytes("mif1"))))
        assertEquals("image/heic", AttachmentRepository.sniffImageMime(fileWith("b.heic", ftypBytes("heix"))))
    }

    @Test
    fun `sniffImageMime 对非图片_未知品牌和过短文件返回 null`() {
        assertNull("空文件", AttachmentRepository.sniffImageMime(fileWith("empty.jpg", ByteArray(0))))
        assertNull("2 字节不够判断", AttachmentRepository.sniffImageMime(fileWith("tiny.jpg", byteArrayOf(0xFF.toByte(), 0xD8.toByte()))))
        assertNull(
            "文本改名成 .jpg 也不能当图片",
            AttachmentRepository.sniffImageMime(fileWith("text.jpg", "hello world, not an image".toByteArray())),
        )
        assertNull(
            "RIFF 但内容是 WAVE 不是 WebP",
            AttachmentRepository.sniffImageMime(
                fileWith(
                    "sound.webp",
                    ByteArray(12).apply {
                        "RIFF".toByteArray().copyInto(this, 0)
                        "WAVE".toByteArray().copyInto(this, 8)
                    },
                ),
            ),
        )
        assertNull(
            "ftyp 但品牌是未知类型（如 mp4）",
            AttachmentRepository.sniffImageMime(fileWith("video.jpg", ftypBytes("mp42"))),
        )
    }

    // ======================= 相机入库按实际类型记 MIME =======================

    @Test
    fun `registerCameraFile 按实际字节写入 MIME_PNG 不再写死 image jpeg`() = runBlocking {
        val file = fileWith("catt-png.png", pngBytes())
        val row = repo.registerCameraFile(file, "chk-1")
        assertNotNull("合法 PNG 应入库", row)
        assertEquals("image/png", row!!.mime)
        assertEquals("PHOTO", row.kind)
        assertEquals(file.length(), row.sizeBytes)
        assertEquals("行应真的落库", row.id, db.checkupAttachmentDao().byId(row.id)?.id)
    }

    @Test
    fun `registerCameraFile 遇到非图片拒绝入库并删掉文件`() = runBlocking {
        val file = fileWith("catt-fake.jpg", "this is not an image at all".toByteArray())
        val row = repo.registerCameraFile(file, "chk-1")
        assertNull("非图片不应入库", row)
        assertFalse("拒绝的文件应删掉，不留孤儿", file.exists())
        assertTrue("库里不应有行", repo.listByCheckup("chk-1").isEmpty())
    }

    @Test
    fun `registerCameraFile 对不存在的文件返回 null`() = runBlocking {
        assertNull(repo.registerCameraFile(File(dir(), "missing.jpg"), "chk-1"))
    }

    // ======================= delete() 的返回值 =======================

    @Test
    fun `delete 在文件和行都删成功时返回 true`() = runBlocking {
        val file = fileWith("ok.jpg", jpegBytes())
        val row = attachment("catt-ok", "ok.jpg")
        db.checkupAttachmentDao().upsert(row)
        repo.setSyncEnabled(false)

        assertTrue("文件与行都已删除，应返回 true", repo.delete(row))
        assertFalse(file.exists())
        assertNull(db.checkupAttachmentDao().byId("catt-ok"))
    }

    @Test
    fun `delete 在本地文件删不掉时返回 false`() = runBlocking {
        // 用一个非空目录占住 file_name：File.delete() 对非空目录必然失败（Windows/Linux 一致）
        val blocked = File(dir(), "blocked.jpg").apply { mkdirs() }
        File(blocked, "keep.txt").writeText("occupied")
        val row = attachment("catt-blocked", "blocked.jpg")
        db.checkupAttachmentDao().upsert(row)
        repo.setSyncEnabled(false)

        assertFalse("文件还在，delete 必须如实返回 false（旧实现恒 true）", repo.delete(row))
        assertTrue("占位目录应仍在磁盘上", blocked.exists())
        assertNull("行必须先被删除，不能留下指向残余文件的幽灵行", db.checkupAttachmentDao().byId("catt-blocked"))
    }

    @Test
    fun `delete 本地文件本来就不存在时仍按行处理成功返回 true`() = runBlocking {
        val row = attachment("catt-missing-file", "never-written.jpg")
        db.checkupAttachmentDao().upsert(row)
        repo.setSyncEnabled(false)

        assertTrue("本地无文件视为已删除，行删掉即可", repo.delete(row))
        assertNull(db.checkupAttachmentDao().byId("catt-missing-file"))
    }

    @Test
    fun `delete 墓碑分支成功后返回 true`() = runBlocking {
        val file = fileWith("remote.enc", jpegBytes())
        val row = attachment("catt-remote", "remote.enc", remotePath = "2026-12-27/catt-remote.enc")
        db.checkupAttachmentDao().upsert(row)
        repo.setSyncEnabled(true)

        assertTrue("本地文件删掉 + 墓碑已打，应返回 true", repo.delete(row))
        assertFalse(file.exists())
        val after = db.checkupAttachmentDao().byId("catt-remote")
        assertNotNull("有远端副本时应保留行等同步流程清远端", after)
        assertNotNull("应已打上墓碑 deletedAt", after?.deletedAt)
    }

    @Test
    fun `delete 在文件删不掉时即使打了墓碑也返回 false`() = runBlocking {
        val blocked = File(dir(), "blocked-remote.enc").apply { mkdirs() }
        File(blocked, "keep.txt").writeText("occupied")
        val row = attachment("catt-blocked-remote", "blocked-remote.enc", remotePath = "2026-12-27/x.enc")
        db.checkupAttachmentDao().upsert(row)
        repo.setSyncEnabled(true)

        assertFalse("本地文件没删掉就不能报成功", repo.delete(row))
        assertNotNull(db.checkupAttachmentDao().byId("catt-blocked-remote")?.deletedAt)
    }

    @Test
    fun `newCameraTarget produces unique file names within the same millisecond`() {
        val names = (1..50).map { repo.newAttachmentFile("jpg").name }
        assertEquals("同一毫秒内连续拍照也不能复用文件名", 50, names.toSet().size)
    }
}
