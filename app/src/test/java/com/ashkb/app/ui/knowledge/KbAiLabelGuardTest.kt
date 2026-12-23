package com.ashkb.app.ui.knowledge

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T14（D4）：种子知识库条目（以及与 itx-010 等把关）均为 **AI 整理、未经临床复核**——
 * 列表与详情都必须常驻「AI 整理 · 未经临床复核」标签，详情还要补一句说明；个人条目（我写的）
 * 不挂这个标签。
 *
 * 本模块没有 Compose UI 测试依赖，故沿用 `KbTierLabelGuardTest` 的静态扫描做法，只钉住
 * 「文案存在且被谁引用、对谁生效」这三件结构事实；排版效果与运行时渲染由真机/预览验证。
 */
class KbAiLabelGuardTest {

    private val sourceRoot: File =
        listOf(File("src/main/java"), File("app/src/main/java")).firstOrNull { it.isDirectory }
            ?: error("未找到主源码目录（工作目录=${File(".").absolutePath}）")

    private fun source(relative: String): String {
        val f = File(sourceRoot, relative)
        assertTrue("主源码不存在：${f.path}", f.isFile)
        return f.readText()
    }

    /** 去掉行注释——类注释里会引用这些资源名，按原文扫会把注释当成代码。 */
    private fun code(src: String): String = src.lines().joinToString("\n") { it.substringBefore("//") }

    private val listScreen get() = code(source("com/ashkb/app/ui/knowledge/KnowledgeScreen.kt"))
    private val detail get() = code(source("com/ashkb/app/ui/knowledge/KbDetailDialog.kt"))

    private fun stringsXml(localeDir: String): String =
        listOf(File("src/main/res/$localeDir/strings.xml"), File("app/src/main/res/$localeDir/strings.xml"))
            .firstOrNull { it.isFile }?.readText()
            ?: error("未找到 $localeDir/strings.xml（工作目录=${File(".").absolutePath}）")

    private fun stringValue(xml: String, name: String): String? =
        Regex("<string name=\"" + Regex.escape(name) + "\">([^<]*)</string>").find(xml)?.groupValues?.get(1)

    @Test
    fun `both locales have the AI-not-clinically-reviewed chip and its explanation`() {
        val zh = stringsXml("values")
        val en = stringsXml("values-en")
        for (name in listOf("knowledge_ai_unreviewed", "knowledge_ai_unreviewed_note")) {
            val zhText = stringValue(zh, name)
            val enText = stringValue(en, name)
            assertTrue("中文缺 $name", zhText != null && zhText.isNotBlank())
            assertTrue("英文缺 $name", enText != null && enText.isNotBlank())
        }
        assertTrue(
            "中文标签必须写明「未经临床复核」——这是标签存在的全部理由",
            stringValue(zh, "knowledge_ai_unreviewed")!!.contains("未经临床复核"),
        )
        assertTrue(
            "英文标签必须写明 not clinically reviewed",
            stringValue(en, "knowledge_ai_unreviewed")!!.contains("not clinically reviewed"),
        )
    }

    @Test
    fun `knowledge list shows the label on seed entries but not on user-written ones`() {
        val expected = Regex(
            """if \(!mine\) \{\s*StatusChip\(text = stringResource\(R\.string\.knowledge_ai_unreviewed\)""",
        )
        assertTrue(
            "列表种子条目必须显示「AI 整理 · 未经临床复核」胶囊，且只挂在 !mine（种子条目）上",
            expected.containsMatchIn(listScreen),
        )
    }

    @Test
    fun `knowledge detail shows the label and the explanation on seed entries`() {
        assertTrue(
            "详情标题区必须对种子条目显示「AI 整理 · 未经临床复核」胶囊",
            Regex(
                """if \(!mine\) \{\s*StatusChip\(text = stringResource\(R\.string\.knowledge_ai_unreviewed\)""",
            ).containsMatchIn(detail),
        )
        assertTrue(
            "详情必须把 mine 传给 DisclaimerLine，否则说明句会挂在个人条目上或根本判断不了",
            detail.contains("DisclaimerLine(mine = mine)"),
        )
        assertTrue(
            "详情免责声明下方必须对种子条目补「AI 辅助整理、未经临床医生复核」说明",
            Regex(
                """if \(!mine\) \{\s*Text\(\s*stringResource\(R\.string\.knowledge_ai_unreviewed_note\)""",
            ).containsMatchIn(detail),
        )
    }
}
