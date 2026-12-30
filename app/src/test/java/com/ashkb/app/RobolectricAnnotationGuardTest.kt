package com.ashkb.app

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.17（P2-26）：纯 JUnit 测试里若 `import android.*` 却忘写 `@RunWith(RobolectricTestRunner::class)`，
 * Robolectric 的 `isReturnDefaultValues = true` 会让 android 调用静默返回默认值——测试假绿。
 * 本守卫在普通单测阶段扫全部测试源码，把这种「假绿风险文件」直接挡在门外。
 */
class RobolectricAnnotationGuardTest {

    private fun testSourceDir(): File =
        listOf(File("app/src/test/java"), File("src/test/java")).firstOrNull { it.isDirectory }
            ?: error("未找到测试源码目录（工作目录=${File(".").absolutePath}）")

    private fun testKtFiles(): List<File> =
        testSourceDir().walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    @Test
    fun `tests importing android must declare Robolectric runner`() {
        val bad = mutableListOf<String>()
        for (f in testKtFiles()) {
            val text = f.readText()
            val importsAndroid = f.readLines().any { it.trim().startsWith("import android.") }
            if (importsAndroid && !text.contains("RobolectricTestRunner")) {
                bad += f.name
            }
        }
        assertTrue(
            "含 android.* import 的单测必须配 @RunWith(RobolectricTestRunner::class)，否则静默取默认值假绿：\n" +
                bad.take(20).joinToString("\n"),
            bad.isEmpty(),
        )
    }

    @Test
    fun `guard actually scanned the test sources`() {
        val files = testKtFiles()
        assertTrue("扫到的 .kt 测试文件过少（${files.size}）——路径可能已失效", files.size > 150)
        assertTrue("应当扫到 MigrationPathProofTest.kt", files.any { it.name == "MigrationPathProofTest.kt" })
    }
}
