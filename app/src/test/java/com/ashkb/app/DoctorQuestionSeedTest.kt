package com.ashkb.app

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.4（审查报告 · T14 第二半）：**三条显式「待问医生」条目**的存在性与口径守卫。
 *
 * 审查指出：`itx-010`（活疫苗窗口）、注射漏服窗口、化验阈值原本只写在知识库正文与代码常量里，
 * 没有「下次复诊时可以直接照着问医生的问题」。本测试锁住新增的三条 `edu-ask-*` 条目：
 *  · 中英各三条，id 与 payload.key 一致；
 *  · 层级固定 `SYS`（App 自定口径，不是外部指南条文），且明确写着「未经临床复核 / not clinically reviewed」；
 *  · 每条是「问题 + 条件 + 下一步动作 + 备注」的完整结构，不是一句口号；
 *  · 三条分别对应补注窗口、活疫苗窗口、化验/预警阈值，不能互相顶替或漏掉。
 */
class DoctorQuestionSeedTest {

    /** 审查点名的三条待问医生事项 → 期望的 payload.key 与必须出现的主题词（中 / 英）。 */
    private val expected = listOf(
        Triple("edu-ask-001", "doctor_question_injection_missed_window", listOf("补注", "48", "catch-up", "48-hour")),
        Triple("edu-ask-002", "doctor_question_live_vaccine_window", listOf("活疫苗", "live vaccine", "停", "held")),
        Triple("edu-ask-003", "doctor_question_lab_thresholds", listOf("血沉", "C 反应蛋白", "ESR", "CRP")),
    )

    private val zhLang = "zh"
    private val enLang = "en"

    private fun assetFile(name: String): File {
        val candidates = listOf(File("src/main/assets/$name"), File("app/src/main/assets/$name"))
        return candidates.firstOrNull { it.isFile }
            ?: error("找不到种子文件 $name（单测工作目录=${File(".").absolutePath}）")
    }

    private fun entries(lang: String): Map<String, JSONObject> {
        val file = if (lang == enLang) "en/kb_seed_edu.json" else "kb_seed_edu.json"
        val array = JSONArray(assetFile(file).readText())
        val out = LinkedHashMap<String, JSONObject>()
        for (i in 0 until array.length()) {
            val o = array.getJSONObject(i)
            out[o.getString("id")] = o
        }
        return out
    }

    @Test
    fun `三条待问医生条目中英都有`() {
        for (lang in listOf(zhLang, enLang)) {
            val entries = entries(lang)
            for ((id, _, _) in expected) {
                assertTrue("$lang 的 kb_seed_edu.json 缺少 $id", entries.containsKey(id))
            }
        }
    }

    @Test
    fun `待问医生条目的固定口径与结构`() {
        for (lang in listOf(zhLang, enLang)) {
            val entries = entries(lang)
            for ((id, key, _) in expected) {
                val e = entries.getValue(id)
                assertEquals("$lang#$id category", "edu", e.getString("category"))
                assertEquals("$lang#$id source_tier 必须是 SYS（App 自定口径）", "SYS", e.getString("source_tier"))
                assertEquals("$lang#$id severity_level", "medium", e.getString("severity_level"))
                assertEquals("$lang#$id version", 1, e.getInt("version"))
                assertEquals("$lang#$id 的 key 应锁定", key, e.getJSONObject("payload").getString("key"))

                val title = e.getString("title")
                val source = e.getString("source_name")
                val payload = e.getJSONObject("payload")
                if (lang == zhLang) {
                    assertTrue("$id 标题应显式写「待问医生」：$title", "待问医生" in title)
                    assertTrue("$id source_name 应写明未经临床复核：$source", "未经临床复核" in source)
                } else {
                    assertTrue("$id English title should say 'Ask your doctor': $title", "Ask your doctor" in title)
                    assertTrue("$id English source_name should say not clinically reviewed: $source", "not clinically reviewed" in source)
                }
                assertTrue("$id 的 content 不能为空", payload.getString("content").isNotBlank())
                assertTrue("$id 的 condition 不能为空", payload.getString("condition").isNotBlank())
                assertTrue("$id 的 note 不能为空", payload.getString("note").isNotBlank())
                val action = payload.getJSONArray("action")
                assertEquals("$id 应给出 3 条可直接照做的动作", 3, action.length())
                for (i in 0 until action.length()) {
                    assertTrue("$id action[$i] 不能为空", action.getString(i).isNotBlank())
                }
                assertTrue("$id 的 adapted_at 不能为空", e.getString("adapted_at").isNotBlank())
                assertTrue("$id 的 review_due 不能为空", e.getString("review_due").isNotBlank())
                assertEquals("$id 的 source_url 应为空（SYS 无外部来源）", "", e.getString("source_url"))
            }
        }
    }

    @Test
    fun `三条分别覆盖补注窗口 活疫苗窗口 化验与预警阈值`() {
        for (lang in listOf(zhLang, enLang)) {
            val entries = entries(lang)
            for ((id, _, words) in expected) {
                val e = entries.getValue(id)
                val text = e.getString("summary") + "\n" + e.getJSONObject("payload").getString("content")
                assertTrue(
                    "$lang#$id 的主题词缺失（应覆盖 ${words.joinToString(" / ")}）：$text",
                    words.any { it in text },
                )
            }
        }
    }

    @Test
    fun `中英三条的 payload key 顺序与数量一致`() {
        val zh = entries(zhLang).filterKeys { it in expected.map { e -> e.first } }.keys.toList()
        val en = entries(enLang).filterKeys { it in expected.map { e -> e.first } }.keys.toList()
        assertEquals("中英待问医生条目顺序应一致", zh, en)
        assertEquals(3, zh.size)
    }
}
