package com.ashkb.app.data.backup

import android.content.Context
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v1.3.13（P2-1）：冷启动清扫——进程被杀 / 崩溃时来不及 close 的恢复临时库里是**解密后的明文**，
 * 下次启动必须删掉。只认 [RestoreTempDatabase.TEMP_PREFIX] 前缀（连同 -wal / -shm / -journal
 * 伴生文件），主库、演练副本和其它文件一个都不能碰。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RestoreTempSweepTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `冷启动清扫只删残留的恢复临时库及其伴生文件`() {
        val dir = ctx.getDatabasePath("ashkb.db").parentFile!!
        dir.mkdirs()
        val stale = listOf(
            "${RestoreTempDatabase.TEMP_PREFIX}abc",
            "${RestoreTempDatabase.TEMP_PREFIX}abc-wal",
            "${RestoreTempDatabase.TEMP_PREFIX}def-shm",
            "${RestoreTempDatabase.TEMP_PREFIX}ghi-journal",
        )
        val keep = listOf("ashkb.db", "ashkb.db-wal", "other.db", "ashkb-drill-123.db")
        (stale + keep).forEach { File(dir, it).writeText("x") }

        val deleted = RestoreTempDatabase.sweepStale(ctx)

        assertEquals("只删带临时前缀的文件", stale.size, deleted)
        stale.forEach { assertFalse("应被删：$it", File(dir, it).exists()) }
        keep.forEach { assertTrue("不得误删：$it", File(dir, it).exists()) }
    }

    @Test
    fun `没有残留时清扫返回零且不报错`() {
        assertEquals(0, RestoreTempDatabase.sweepStale(ctx))
    }
}
