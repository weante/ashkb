package com.ashkb.app.ui.report

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B13：PDF `kv()` 的长值折行。
 *
 * 判据（[wrapPdfText]）是纯函数，这里用「每个字符等宽 10」的假测宽覆盖：
 * 满行截断、不丢字、保留值内的强制换行、单个超宽字符不吞掉不死循环。
 * 接线（Doc.kv 真的调用了它、且按真实 Paint 宽度量）用源码断言钉住——本项目
 * 没有 PDF 渲染层的单测基建（PdfDocument 需真实 Android 环境）。
 */
class ReportPdfWriterWrapTest {

    private val source = readSource("app/src/main/java/com/ashkb/app/ui/report/ReportPdfWriter.kt")

    @Test
    fun `长值按宽度折成多行且不丢字`() {
        val text = "0987654321abcdefghijABCDE"   // 25 个字符，每字符宽 10，行宽 100
        val rows = wrapPdfText(text, maxWidth = 100f) { it.length * 10f }
        assertEquals(listOf("0987654321", "abcdefghij", "ABCDE"), rows)
        assertEquals("折行不能丢任何字符", text, rows.joinToString(""))
    }

    @Test
    fun `短值只占一行`() {
        assertEquals(listOf("阿达木单抗"), wrapPdfText("阿达木单抗", 100f) { it.length * 10f })
        assertEquals(listOf(""), wrapPdfText("", 100f) { it.length * 10f })
    }

    @Test
    fun `值里的强制换行保留为独立段落`() {
        val text = "青霉素\n磺胺类"
        assertEquals(listOf("青霉素", "磺胺类"), wrapPdfText(text, 100f) { it.length * 10f })
        // 段落内仍会继续按宽度折行
        assertEquals(listOf("0123", "456", "ab"), wrapPdfText("0123456\nab", 40f) { it.length * 10f })
    }

    @Test
    fun `单个字符比行宽还宽时也至少取一个字 不死循环`() {
        val rows = wrapPdfText("一二三", maxWidth = 5f) { if (it.isEmpty()) 0f else 10f * it.length }
        assertEquals(listOf("一", "二", "三"), rows)
    }

    @Test
    fun `kv 用真实画笔宽度折行并逐行 drawText`() {
        val start = source.indexOf("fun kv(label: String, value: String, warn: Boolean = false)")
        assertTrue("kv 函数必须还在", start >= 0)
        val body = source.substring(start, source.indexOf("fun line(", start))
        assertTrue("kv 必须调用 wrapPdfText 折行", body.contains("wrapPdfText(value"))
        assertTrue("折行宽度必须来自 Paint.measureText（真实字宽，不是字符数估算）", body.contains("measureText"))
        assertTrue("每一行都要 drawText 出来", body.contains("drawText(row"))
        assertTrue("后续行也要走 ensure()，长值可跨页", body.contains("if (i > 0) ensure(16f)"))
    }

    private fun readSource(relative: String): String {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate.readText()
            dir = dir.parentFile
        }
        return File("../$relative").readText()
    }
}
