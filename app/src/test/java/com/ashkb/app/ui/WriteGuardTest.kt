package com.ashkb.app.ui

import android.os.Looper
import androidx.lifecycle.ViewModel
import com.ashkb.app.ui.WriteFailures
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * v1.3.8（审查 B5）：ViewModel 写操作异常护栏的两类回归防线。
 *
 * 1. **运行时**：`launchWrite` 捕获普通异常后不崩溃、投递「没有保存成功」提示；
 *    `CancellationException` 仍按取消处理（协程保持取消态，不误报成失败）。
 * 2. **源码守卫**：全仓 ViewModel 里仍在用裸 `viewModelScope.launch` 的只剩「只读 / 自带专门文案
 *    的备份恢复·PDF 导出」清单；`MeViewModel.saveMedication` 必须先写库、再取消旧闹钟
 *    （旧顺序下保存失败会把旧提醒一起弄丢）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WriteGuardTest {

    /** 只用来挂 `viewModelScope` 的最小 ViewModel；写体由用例传入。 */
    private class ProbeViewModel : ViewModel() {
        fun run(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) =
            launchWrite("WriteGuardTest.ProbeViewModel", block = block)

        fun runWithAfter(
            block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit,
            afterWrite: suspend kotlinx.coroutines.CoroutineScope.() -> Unit,
        ) = launchWrite("WriteGuardTest.ProbeViewModel", afterWrite, block)
    }

    @Before
    fun setUp() {
        WriteFailures.init(RuntimeEnvironment.getApplication())
    }

    @Test
    fun `写操作抛普通异常时不崩溃并提示没有保存成功`() {
        val vm = ProbeViewModel()
        var ran = false
        vm.run { ran = true; error("disk full") }
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("写体应已执行到抛异常处", ran)
        val msg = runBlocking {
            withTimeout(3_000) {
                GlobalMessages.events.first {
                    it.contains("保存成功") || it.contains("not saved")
                }
            }
        }
        assertTrue(msg.isNotBlank())
    }

    @Test
    fun `取消异常不算写失败——协程保持取消态而不是被当成普通异常吞掉`() {
        val vm = ProbeViewModel()
        val job = vm.run { throw CancellationException("cancelled") }
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("CancellationException 必须原样抛出（job 处于取消态）", job.isCancelled)
    }

    @Test
    fun `写库已提交后刷新失败时提示已保存而不是没有保存成功`() {
        val vm = ProbeViewModel()
        var saved = false
        var afterRan = false
        vm.runWithAfter(
            block = { saved = true },
            afterWrite = { afterRan = true; error("alarm binder died") },
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("写库主体应已执行完", saved)
        assertTrue("写库成功后应尝试后续刷新", afterRan)
        val msg = runBlocking {
            withTimeout(3_000) {
                GlobalMessages.events.first {
                    it.contains("已保存") || it.contains("Saved, but") || it.contains("was saved")
                }
            }
        }
        assertFalse("已提交的写操作不能被误报为没有保存成功", msg.contains("没有保存成功"))
    }

    @Test
    fun `写库失败时不执行后续刷新`() {
        val vm = ProbeViewModel()
        var afterRan = false
        vm.runWithAfter(
            block = { error("disk full") },
            afterWrite = { afterRan = true },
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse("写库失败后不应重排提醒或刷新派生状态", afterRan)
        val msg = runBlocking {
            withTimeout(3_000) {
                GlobalMessages.events.first { it.contains("没有保存成功") || it.contains("not saved") }
            }
        }
        assertTrue(msg.isNotBlank())
    }

    // ==================== 源码守卫 ====================

    /** 仍在用裸 `viewModelScope.launch` 的 ViewModel 及允许的调用数（只读流 / 自带专门文案）。 */
    private val allowedRawLaunches = mapOf(
        // 备份恢复、导出导入、附件同步：每个 launch 都在 try/catch 里给出具体失败文案。
        // v1.3.13（P0-3）：附件远端多余清单的「用户确认后删除」多一个自带文案的 launch。
        // v1.3.15（P1-7）：新设备首次备份 / 上传前备份两处各自给出「未设置恢复密钥」文案，内置恢复到旧版本再加一处。
        "BackupViewModel.kt" to 22,
        // 报表生成：同样各自 try/catch，且不是写库。
        "ReportViewModel.kt" to 6,
        // 紧急卡导出 PDF（try/catch）。
        "EmergencyViewModel.kt" to 1,
        // init 里读运动库。
        "ExerciseViewModel.kt" to 1,
        // 导出（runCatching + onFailure）/ 导入（runCatching + when）自带结果提示。
        "KnowledgeViewModel.kt" to 2,
        // init 里读昨天待补记（刷新）。
        "TodayViewModel.kt" to 3,
    )

    @Test
    fun `全仓 ViewModel 的写操作都已改用 launchWrite`() {
        val root = repoRoot()
        val dir = File(root, "app/src/main/java/com/ashkb/app")
        assertTrue("找不到 $dir", dir.isDirectory)
        val files = dir.walkTopDown().filter { it.isFile && it.name.endsWith("ViewModel.kt") }.toList()
        assertTrue("扫描到的 ViewModel 太少（${files.size}）——目录假设可能已失效", files.size >= 12)

        val offenders = mutableListOf<String>()
        var guardedFiles = 0
        for (f in files) {
            val lines = f.readLines()
            val raw = lines.count { it.trimStart().startsWith("viewModelScope.launch") }
            val expected = allowedRawLaunches[f.name] ?: 0
            if (raw != expected) {
                offenders += "${f.name}: 裸 viewModelScope.launch = $raw（允许 $expected）"
            }
            if (lines.any { it.contains("launchWrite(") }) guardedFiles++
        }
        assertTrue(
            "改用了 launchWrite 的 ViewModel 太少（$guardedFiles）——护栏可能被绕过",
            guardedFiles >= 10,
        )
        assertTrue(
            "下列 ViewModel 出现清单外的裸 viewModelScope.launch（写操作请改用 launchWrite，并给出失败提示）：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `saveMedication 先把药写进库再取消旧闹钟`() {
        val src = File(repoRoot(), "app/src/main/java/com/ashkb/app/ui/me/MeViewModel.kt").readText()
        val saveAt = src.indexOf("repo.saveMedication(med")
        val cancelAt = src.indexOf("ReminderScheduler.cancelAllFuture(context, listOf(before))")
        assertTrue("saveMedication 里找不到 repo.saveMedication(med... 调用", saveAt >= 0)
        assertTrue("saveMedication 里找不到取消旧闹钟的调用", cancelAt >= 0)
        assertTrue(
            "必须先 repo.saveMedication(med) 成功后再取消旧闹钟：否则保存失败时旧时刻的提醒已经被取消",
            saveAt < cancelAt,
        )
    }

    @Test
    fun `写失败提示文案中英文都存在`() {
        val root = repoRoot()
        val zh = File(root, "app/src/main/res/values/strings.xml").readText()
        val en = File(root, "app/src/main/res/values-en/strings.xml").readText()
        assertTrue("中文主干缺少 vm_write_failed", zh.contains("name=\"vm_write_failed\""))
        assertTrue("英文翻译缺少 vm_write_failed", en.contains("name=\"vm_write_failed\""))
        for (key in listOf(
            "vm_write_saved_refresh_failed",
            "vm_restore_done_refresh_failed",
            "vm_profile_import_refresh_failed",
        )) {
            assertTrue("中文主干缺少 $key", zh.contains("name=\"$key\""))
            assertTrue("英文翻译缺少 $key", en.contains("name=\"$key\""))
        }
    }

    @Test
    fun `已提交后的复诊与今日刷新走独立的 afterWrite 路径`() {
        val root = repoRoot()
        val today = File(root, "app/src/main/java/com/ashkb/app/ui/today/TodayViewModel.kt").readText()
        val checkup = File(root, "app/src/main/java/com/ashkb/app/ui/checkup/CheckupViewModel.kt").readText()
        val backup = File(root, "app/src/main/java/com/ashkb/app/ui/backup/BackupViewModel.kt").readText()
        assertEquals("打卡/跳过/顺延三处都应有 afterWrite", 3, Regex("afterWrite = \\{").findAll(today).count())
        assertEquals("复诊保存/删除两处都应有 afterWrite", 2, Regex("afterWrite = \\{").findAll(checkup).count())
        assertTrue(backup.contains("vm_restore_done_refresh_failed"))
        assertTrue(backup.contains("vm_profile_import_refresh_failed"))
    }

    private fun repoRoot(): File {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
        }
        return File("../").absoluteFile
    }
}
