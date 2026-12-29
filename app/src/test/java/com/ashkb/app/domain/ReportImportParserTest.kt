package com.ashkb.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M6 AI 导入解析器单测：格式参照真实病历（南方医院放射/磁共振报告、深圳宝安中医院生化检验单）。
 */
class ReportImportParserTest {

    /**
     * v1.2.6（i18n）：`parseImaging` 的「部位」兜底文案与多部位分隔符改由调用方注入
     * （domain 层不再硬编码中文），测试用中文侧字面量。
     */
    private val unsetBodyPart = "未注明部位"
    private val listSeparator = "、"

    // ---- 化验单 ----

    @Test
    fun parseLab_fullSample() {
        val text = """
            【化验单整理】
            日期: 2026-08-02
            医院: 深圳宝安中医院
            项目, 结果, 单位, 参考范围, 标记
            血沉(ESR), 15, mm/h, 0-20, 正常
            C-反应蛋白(CRP), 10.8, mg/L, 0-8, 偏高
            白细胞计数(WBC), 6.1, 10^9/L, 3.5-9.5, 正常
            血红蛋白(HGB), 132, g/L, 115-150, 正常
        """.trimIndent()
        val result = ReportImportParser.parseLab(text)!!
        assertEquals("2026-08-02", result.date)
        assertEquals("深圳宝安中医院", result.hospital)
        assertEquals(4, result.rows.size)

        val esr = result.rows[0]
        assertEquals("血沉(ESR)", esr.testName)
        assertEquals(15.0, esr.value!!, 0.001)
        assertEquals("mm/h", esr.unit)
        assertEquals(0.0, esr.refLow!!, 0.001)
        assertEquals(20.0, esr.refHigh!!, 0.001)
        assertEquals("normal", esr.abnormal)

        assertEquals("high", result.rows[1].abnormal)
    }

    @Test
    fun parseLab_aiAbnormal原样留档() {
        // v1.0.78（批次 4 收尾）：AI 标记**同时写两处**——`abnormal` 是「本地判读结果或兜底值」
        // （有参考范围时会被仓库的本地判读覆盖），`aiAbnormal` 只作留档，供界面并列展示分歧。
        val text = """
            日期: 2026-08-02
            血沉(ESR), 15, mm/h, 0-20, 正常
            C-反应蛋白(CRP), 10.8, mg/L, 0-8, 偏高
            乙肝表面抗原(HBsAg), 阴性, -, 阴性
        """.trimIndent()
        val rows = ReportImportParser.parseLab(text)!!.rows
        assertEquals("normal", rows[0].aiAbnormal)
        assertEquals("解析阶段两列同源", rows[0].abnormal, rows[0].aiAbnormal)
        assertEquals("high", rows[1].aiAbnormal)
        assertNull("AI 没给标记时两列都为 null", rows[2].aiAbnormal)
    }

    @Test
    fun parseLab_skipsTemplateEcho() {
        // AI 复读模板说明 / 表头时不应产生数据行
        val text = """
            日期: 2026-08-02
            项目, 结果, 单位, 参考范围, 标记
            血沉(ESR), 15, mm/h, 0-20, 正常
            说明：-「项目」用报告上的中文名，可带英文缩写
            - 「结果」只填数字，不要带单位
            备注：空腹采血
        """.trimIndent()
        val result = ReportImportParser.parseLab(text)!!
        assertEquals(1, result.rows.size)
        assertEquals("血沉(ESR)", result.rows[0].testName)
        assertEquals("空腹采血", result.note)
    }

    @Test
    fun parseLab_textValuesAndMarks() {
        val text = """
            日期: 2026-08-02
            类风湿因子(RF), ↑20, IU/mL, 0-20, 偏高↑
            乙肝表面抗原(HBsAg), 阴性, -, 阴性, 正常
        """.trimIndent()
        val result = ReportImportParser.parseLab(text)!!
        val rf = result.rows[0]
        assertNull(rf.value)
        assertEquals("↑20", rf.valueText)
        assertEquals("high", rf.abnormal)
        // 阴性为非数值结果
        assertEquals("阴性", result.rows[1].valueText)
        assertNull(result.rows[1].value)
    }

    @Test
    fun parseLab_dateVariants() {
        listOf(
            "日期: 2026/7/31" to "2026-07-31",
            "日期: 2026.07.31" to "2026-07-31",
            "日期: 2026年7月31日" to "2026-07-31",
            "日期：2026-07-31 14:30" to "2026-07-31",
        ).forEach { (raw, expect) ->
            val text = "$raw\n血沉(ESR), 15, mm/h, 0-20, 正常"
            val parsed = ReportImportParser.parseLab(text)!!.date
            assertEquals("failed for: $raw", expect, parsed)
        }
    }

    @Test
    fun parseLab_emptyInput() {
        assertNull(ReportImportParser.parseLab(""))
        assertNull(ReportImportParser.parseLab("   \n  "))
        assertNull(ReportImportParser.parseLab("随手打的文字没有逗号"))
    }

    // ---- R4：未识别行不再静默丢弃 ----

    @Test
    fun parseLab_skippedLines() {
        // 标题行 / 表头复读 / 格式漂移 / 空结果行都应进 skippedLines（原文保留，供确认页展示）
        val text = """
            【化验单整理】
            日期: 2026-08-02
            项目, 结果, 单位, 参考范围, 标记
            血沉(ESR), 15, mm/h, 0-20, 正常
            血沉结果为 15
            某项目
            白细胞, , 10^9/L
        """.trimIndent()
        val result = ReportImportParser.parseLab(text)!!
        assertEquals(1, result.rows.size)
        assertEquals(
            listOf(
                "【化验单整理】",
                "项目, 结果, 单位, 参考范围, 标记",
                "血沉结果为 15",
                "某项目",
                "白细胞, , 10^9/L",
            ),
            result.skippedLines,
        )
    }

    // ---- v1.3.8（B18）：表头列序与模板不同时按列名取数 ----

    @Test
    fun parseLab_headerWithSwappedColumns() {
        val text = """
            日期: 2026-08-02
            项目, 单位, 结果, 参考范围, 标记
            血沉(ESR), mm/h, 15, 0-20, 正常
            C-反应蛋白(CRP), mg/L, 10.8, 0-8, 偏高
        """.trimIndent()
        val result = ReportImportParser.parseLab(text)!!
        assertEquals(2, result.rows.size)
        val esr = result.rows[0]
        assertEquals("血沉(ESR)", esr.testName)
        assertEquals(15.0, esr.value!!, 0.001)
        assertEquals("mm/h", esr.unit)
        assertEquals(0.0, esr.refLow!!, 0.001)
        assertEquals(20.0, esr.refHigh!!, 0.001)
        assertEquals("normal", esr.abnormal)
        assertEquals("high", result.rows[1].abnormal)
        assertEquals(10.8, result.rows[1].value!!, 0.001)
        assertEquals("mg/L", result.rows[1].unit)
    }

    @Test
    fun parseLab_englishHeaderWithoutUnitColumn() {
        val text = """
            Date: 2026-08-02
            Test, Result, Reference Range, Flag
            ESR, 15, 0-20, Normal
            CRP, 10.8, 0-8, High
        """.trimIndent()
        val result = ReportImportParser.parseLab(text)!!
        assertEquals(2, result.rows.size)
        assertNull(result.rows[0].unit)
        assertEquals("ESR", result.rows[0].testName)
        assertEquals(15.0, result.rows[0].value!!, 0.001)
        assertEquals(20.0, result.rows[0].refHigh!!, 0.001)
        assertEquals("normal", result.rows[0].abnormal)
        assertEquals("high", result.rows[1].abnormal)
    }

    @Test
    fun parseImaging_skippedLines() {
        // 首个键值行之前的噪声行进 skippedLines；键行之后视为多行字段值，不计入
        val text = """
            【影像报告整理】
            报告编号 20260731001
            类型: MRI
            日期: 2026-07-31
            部位: 骶髂关节
            结论: 双侧骶髂关节炎性改变。
        """.trimIndent()
        val imp = ReportImportParser.parseImaging(text, unsetBodyPart, listSeparator)!!
        assertEquals(listOf("【影像报告整理】", "报告编号 20260731001"), imp.skippedLines)
        assertEquals("骶髂关节", imp.bodyPart)
    }

    // ---- 参考范围 ----

    @Test
    fun parseRange_variants() {
        assertEquals(2.9 to 8.2, ReportImportParser.parseRange("2.9-8.2"))
        assertEquals(9.0 to 50.0, ReportImportParser.parseRange("9–50"))
        assertEquals(65.0 to 85.0, ReportImportParser.parseRange("65~85"))
        assertEquals(65.0 to 85.0, ReportImportParser.parseRange("65～85"))
        assertEquals(65.0 to 85.0, ReportImportParser.parseRange("65—85"))
        // v1.2.11（缺陷工单 A06）：`parseRange` 只负责**数值**，`≤` 与 `<` 在这里确实同值——
        // 两者的语义差别由 `parseLabRow` 落成 `refHighInclusive` 标志（见下一条测试）。
        // 这行断言曾经是缺陷证据本身：解析器只存了 5，判读又一律按包含边界，
        // 于是 `<5` 被悄悄放宽成 `≤5`、真实的 5 被标成正常。
        assertEquals(null to 5.0, ReportImportParser.parseRange("≤5"))
        assertEquals(null to 5.0, ReportImportParser.parseRange("<5"))
        assertEquals(null to 40.0, ReportImportParser.parseRange("＜40"))
        assertEquals(3.5 to null, ReportImportParser.parseRange("≥3.5"))
        assertEquals(null to null, ReportImportParser.parseRange("阴性"))
        assertEquals(null to null, ReportImportParser.parseRange(null))
    }

    /**
     * v1.2.11（缺陷工单 A06）：`<5` 与 `≤5` 必须落成**不同**的边界语义。
     *
     * 化验单上这两种写法是两件事：`<5` 表示 5 本身已经偏高（严格边界，值等于 5 即越界），
     * `≤5` 表示 5 仍属正常（包含边界）。旧解析器把两者都存成 `refHigh = 5`，判读又一律用
     * `value > refHigh`，于是 `<5` 被悄悄放宽——真实异常的 5 被标成正常、从趋势图与 PDF 里消失。
     *
     * 这一条只验**解析**侧（标志位）；判读侧由 `LabBoundaryInclusiveTest` 覆盖。
     */
    @Test
    fun parseLab_strictAndInclusiveBoundariesAreDistinct() {
        val text = """
            日期: 2026-08-02
            C-反应蛋白(CRP), 5, mg/L, <5, 正常
            血沉(ESR), 5, mm/h, ≤5, 正常
            白细胞计数(WBC), 10, 10^9/L, >10, 正常
            血红蛋白(HGB), 10, g/L, ≥10, 正常
        """.trimIndent()
        val rows = ReportImportParser.parseLab(text)!!.rows
        assertEquals(4, rows.size)

        // `<5`：上界严格，值等于 5 即算偏高
        assertEquals(5.0, rows[0].refHigh!!, 0.001)
        assertEquals(false, rows[0].refHighInclusive)
        assertEquals(true, rows[0].refLowInclusive) // 没写下界 → 默认包含（无关紧要）

        // `≤5`：上界包含，5 仍正常
        assertEquals(5.0, rows[1].refHigh!!, 0.001)
        assertEquals(true, rows[1].refHighInclusive)

        // `>10`：下界严格，值等于 10 即算偏低
        assertEquals(10.0, rows[2].refLow!!, 0.001)
        assertEquals(false, rows[2].refLowInclusive)

        // `≥10`：下界包含
        assertEquals(10.0, rows[3].refLow!!, 0.001)
        assertEquals(true, rows[3].refLowInclusive)
    }

    // ---- 影像报告 ----

    @Test
    fun parseImaging_mriSample() {
        val text = """
            【影像报告整理】
            类型: MRI
            日期: 2026-07-31
            医院: 南方医院
            部位: 骶髂关节
            所见: 骶髂关节面骨质信号不均，双侧骶髂关节面下见斑片状炎性水肿信号，
            关节间隙未见明显狭窄。
            结论: 双侧骶髂关节炎性改变（符合axSpA表现）。
            对比: 较2025-07-30前片，炎症范围略有扩大。
        """.trimIndent()
        val imp = ReportImportParser.parseImaging(text, unsetBodyPart, listSeparator)!!
        assertEquals("MRI", imp.modality)
        assertEquals("2026-07-31", imp.date)
        assertEquals("南方医院", imp.hospital)
        assertEquals("骶髂关节", imp.bodyPart)
        assertTrue(imp.findings!!.contains("炎性水肿信号"))
        assertTrue(imp.findings!!.contains("关节间隙未见明显狭窄"))
        assertTrue(imp.conclusion!!.contains("axSpA"))
        // norm() 会剥掉行尾句号
        assertEquals("较2025-07-30前片，炎症范围略有扩大", imp.compare)
    }

    @Test
    fun parseImaging_ctXray() {
        val ct = "类型: CT\n日期: 2026-08-05\n部位: 髋关节\n所见: 双侧髋关节未见明显异常。\n结论: 未见明显异常。"
        val impCt = ReportImportParser.parseImaging(ct, unsetBodyPart, listSeparator)!!
        assertEquals("CT", impCt.modality)
        assertNull(impCt.compare)

        val xray = "类型: X线\n日期: 2026/1/15\n医院: 宝安中医院\n部位: 腰椎正侧位\n结论: 腰椎生理曲度存在。"
        val impX = ReportImportParser.parseImaging(xray, unsetBodyPart, listSeparator)!!
        assertEquals("XRAY", impX.modality)
        assertEquals("2026-01-15", impX.date)
    }

    @Test
    fun parseImaging_missingModalityReturnsNull() {
        assertNull(ReportImportParser.parseImaging("日期: 2026-07-31\n部位: 骶髂关节\n结论: 无类型行", unsetBodyPart, listSeparator))
        assertNull(ReportImportParser.parseImaging("", unsetBodyPart, listSeparator))
    }

    @Test
    fun parseImaging_compareNoneTreatedAsBlank() {
        val text = "类型: MRI\n日期: 2026-07-31\n部位: 骶髂关节\n所见: 所见文本。\n结论: 结论文本。\n对比: 无"
        val imp = ReportImportParser.parseImaging(text, unsetBodyPart, listSeparator)!!
        assertEquals("无", imp.compare) // 原样保留，入库时由仓库过滤「无」
    }

    // ---- 模态归一 ----

    @Test
    fun modalityOf_variants() {
        assertEquals("MRI", ReportImportParser.modalityOf("MRI（磁共振）"))
        assertEquals("MRI", ReportImportParser.modalityOf("磁共振"))
        assertEquals("MRI", ReportImportParser.modalityOf("MR"))
        assertEquals("CT", ReportImportParser.modalityOf("CT"))
        assertEquals("XRAY", ReportImportParser.modalityOf("X线"))
        assertEquals("XRAY", ReportImportParser.modalityOf("X光"))
        assertEquals("XRAY", ReportImportParser.modalityOf("DR"))
        assertEquals("XRAY", ReportImportParser.modalityOf("放射"))
        assertNull(ReportImportParser.modalityOf("B超"))
        assertNull(ReportImportParser.modalityOf(""))
    }

    @Test
    fun parseLab_invalidDateRejectedEvenWithDataRows() {
        val text = "日期: 2026-02-30\n血沉(ESR), 15, mm/h, 0-20, 正常"
        assertNull(ReportImportParser.parseLab(text))
        // 空日期与有效日期不受影响
        assertEquals("2026-08-02", ReportImportParser.parseLab("日期: 2026/8/2\n血沉(ESR), 15, mm/h, 0-20, 正常")?.date)
        assertNull(ReportImportParser.parseLab("血沉(ESR), 15, mm/h, 0-20, 正常")?.date)
    }

    @Test
    fun parseImaging_invalidDateRejectedEvenWithModality() {
        val bad = "类型: MRI\n日期: 2026-13-01\n部位: 骶髂关节\n结论: 测试"
        assertNull(ReportImportParser.parseImaging(bad, unsetBodyPart, listSeparator))
        val ok = "类型: MRI\n日期: 2026-08-02\n部位: 骶髂关节\n结论: 测试"
        assertEquals("2026-08-02", ReportImportParser.parseImaging(ok, unsetBodyPart, listSeparator)?.date)
    }
}
