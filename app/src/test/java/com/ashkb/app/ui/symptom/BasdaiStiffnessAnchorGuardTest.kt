package com.ashkb.app.ui.symptom

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0-1：BASDAI 第 6 题「晨僵时长」的量表锚点。
 *
 * 标准 BASDAI（Garrett 1994）第 6 题测的是晨僵**持续时间**：0 = 无，10 = 2 小时或以上。
 * 此前中英文都把 10 标成「全天 / all day」，滑杆右端按钮还挂着通用的「最严重 / 最重」，
 * 同一条目三套锚点互相冲突——晨僵 2–3 小时的患者按清醒时长比例只打 2–3 分，
 * 总分被压低 0.5–0.7 分，足以把 ≥4.0 的真实高活动度压到阈值以下。
 *
 * 这里钉住的是「文案与端点绑定」这一结构事实（无 Compose UI 测试依赖，同其他 Guard 测试）：
 *  · 中英 Q6 题干都是「0=无，10=2 小时或以上」，不再出现「全天 / all day」；
 *  · 周提示点明第 6 题问的是时长、不是严重程度；
 *  · 右端标签资源中英都有，Q6 的 ScoreRow 调用显式传入它（其余五题继续用通用「最严重」）；
 *  · ScoreRow 有 highLabel 参数并透传给 ScoreInput，而不是忽略它。
 */
class BasdaiStiffnessAnchorGuardTest {

    private fun repoRoot(): File {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile
        }
        error("未找到 settings.gradle.kts（工作目录=${File(".").absolutePath}）")
    }

    private fun read(relative: String): String {
        val f = File(repoRoot(), relative)
        assertTrue("文件不存在：${f.path}", f.isFile)
        return f.readText()
    }

    private val zhStrings get() = read("app/src/main/res/values/strings.xml")
    private val enStrings get() = read("app/src/main/res/values-en/strings.xml")

    private fun stringValue(xml: String, name: String): String? =
        Regex("<string name=\"" + Regex.escape(name) + "\">([^<]*)</string>")
            .find(xml)?.groupValues?.get(1)

    private fun code(src: String): String = src.lines().joinToString("\n") { it.substringBefore("//") }

    @Test
    fun `Q6 题干的中英锚点都是 2 小时或以上`() {
        val zh = stringValue(zhStrings, "basdai_q6_stiffness")
        val en = stringValue(enStrings, "basdai_q6_stiffness")
        assertTrue("中文 Q6 题干缺失", !zh.isNullOrBlank())
        assertTrue("英文 Q6 题干缺失", !en.isNullOrBlank())
        assertTrue("中文 Q6 应写「0=无，10=2 小时或以上」，实际：$zh", zh!!.contains("0=无") && zh.contains("2 小时或以上"))
        assertFalse("中文 Q6 不能再出现「全天」：$zh", zh.contains("全天"))
        assertTrue(
            "英文 Q6 应写 0=none, 10=2 hours or more，实际：$en",
            en!!.contains("10=2 hours or more"),
        )
        assertFalse("英文 Q6 不能再出现 all day：$en", en.contains("all day"))
    }

    @Test
    fun `周提示点明第 6 题是时长题而非严重程度`() {
        val zh = stringValue(zhStrings, "basdai_weekly_note").orEmpty()
        val en = stringValue(enStrings, "basdai_weekly_note").orEmpty()
        assertTrue("中文周提示应说明第 6 题问的是晨僵持续时长：$zh", zh.contains("第 6 题") && zh.contains("晨僵持续时长"))
        assertTrue("英文周提示应说明第 6 题问的是持续时长：$en", en.contains("Question 6") && en.contains("how long morning stiffness lasts"))
    }

    @Test
    fun `Q6 右端标签中英都有且不等于全天`() {
        val zh = stringValue(zhStrings, "basdai_q6_scale_high").orEmpty()
        val en = stringValue(enStrings, "basdai_q6_scale_high").orEmpty()
        assertTrue("中文 Q6 右端标签缺失或没写 2 小时：$zh", zh.contains("2 小时"))
        assertTrue("英文 Q6 右端标签缺失或没写 2 hours：$en", en.contains("2 hours"))
        assertFalse("右端标签不能是「全天」", zh.contains("全天") || en.contains("all day"))
    }

    @Test
    fun `只有 Q6 传入明确的时长锚点 其余五题沿用通用最严重`() {
        val dialogs = code(read("app/src/main/java/com/ashkb/app/ui/symptom/SymptomDialogs.kt"))
        // v1.3.13：q6 的调用为了 detekt 行宽拆成了多行，正则改为跨行匹配（到 `)` 后的 `{` 为止）。
        val calls = Regex("ScoreRow\\(\\s*stringResource\\(R\\.string\\.(basdai_q\\d_\\w+)\\),\\s*q\\d[\\s\\S]*?\\)\\s*\\{")
            .findAll(dialogs).map { it.groupValues[1] to it.value }.toList()
        assertEqualsSet(
            setOf(
                "basdai_q1_fatigue", "basdai_q2_spinal_pain", "basdai_q3_peripheral",
                "basdai_q4_tenderness", "basdai_q5_stiffness", "basdai_q6_stiffness",
            ),
            calls.map { it.first }.toSet(),
        )
        val q6 = calls.first { it.first == "basdai_q6_stiffness" }.second
        assertTrue("Q6 的 ScoreRow 必须传入 basdai_q6_scale_high：$q6", q6.contains("R.string.basdai_q6_scale_high"))
        calls.filter { it.first != "basdai_q6_stiffness" }.forEach { (name, text) ->
            assertFalse("$name 不应改成时长锚点：$text", text.contains("highLabel"))
        }
    }

    @Test
    fun `ScoreRow 声明 highLabel 并透传给 ScoreInput`() {
        val form = code(read("app/src/main/java/com/ashkb/app/ui/symptom/SymptomForm.kt"))
        val fn = form.substringAfter("internal fun ScoreRow(", "")
            .substringBefore("private fun painTone(")
        assertTrue("ScoreRow 必须声明 highLabel 参数", fn.contains("highLabel: String"))
        assertTrue("highLabel 默认应是通用的 symptom_scale_worst", fn.contains("highLabel: String = stringResource(R.string.symptom_scale_worst)"))
        assertTrue("ScoreRow 必须把 highLabel 传给 ScoreInput", Regex("highLabel\\s*=\\s*highLabel").containsMatchIn(fn))
    }

    private fun assertEqualsSet(expected: Set<String>, actual: Set<String>) {
        assertTrue("BASDAI 六题调用集合不符：expected=$expected actual=$actual", expected == actual)
    }
}
