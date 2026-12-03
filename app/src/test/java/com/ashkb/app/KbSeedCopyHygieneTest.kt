package com.ashkb.app

import com.ashkb.app.AshkbApplication.Companion.SEED_FILES
import com.ashkb.app.AshkbApplication.Companion.SEED_FILES_EN
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.2（§7-B 真机走查「修 B」）：**种子文案的用户可见卫生**。
 *
 * ### 为什么需要
 * 种子 JSON 里混进了三类只在「写作 / 校对」时有意义的痕迹，而它们**原样渲染给患者**：
 *  · Markdown `**加粗**`——渲染层不解析，星号直接显示；
 *  · 校对标记 `✅` / `⚠️`——原本是写作时的取证状态，患者读到的是噪声；
 *  · 内部标识——`checkup_items`、`profile.smoking`、`itx-005`、`v1.1.3` 等，
 *    是代码与条目之间的账，不是给患者的说明。
 *
 * 这些不会让任何测试变红、运行期也不报错，只会让知识库看起来像一份没清稿的内部文档。
 * v1.3.2 一次性清了 10 个种子文件里的 60 余处；本测试防止回潮。
 *
 * ### 边界
 * - `**` / `✅` / `⚠` 三类标记在**任何字段**都不允许——它们没有「给代码看」的正当用途。
 * - 内部标识只查**渲染出去的字段**：列表卡的 `title`/`summary`、来源块的 `source_name`，
 *   以及详情弹窗的 `payload` 白名单（见 [renderedPayloadKeys]）。
 *   `app_link` / `applicable_scene` 这类不渲染的字段不在管辖内——它们本来就是给代码看的。
 * - `BASDAI`、`T-SPOT` 这类医学术语必须照常出现，所以模式是逐条列举而不是「凡下划线就禁」。
 */
class KbSeedCopyHygieneTest {

    private val seedFiles: List<String> = SEED_FILES + SEED_FILES_EN

    /**
     * 详情弹窗渲染的 `payload` 键，与 `ui/knowledge/KbDetailDialog.kt` 的 `PayloadBody`
     * 白名单一一对应。渲染器增删键时**必须同步这里**，否则新渲染的字段会逃过检查。
     */
    private val renderedPayloadKeys = listOf(
        "action", "evidence", "content", "benefit", "risk",
        "alternative_hint", "note", "condition", "dose", "value",
    )

    /** 渲染在列表卡与来源块的顶层键。 */
    private val renderedTopLevelKeys = listOf("title", "summary", "source_name")

    /**
     * 内部标识。每条都对应一类真实出现过的泄漏（见类注释），不是「凡下划线就禁」。
     */
    private val internalLeak = Regex(
        listOf(
            "checkup_items", "vaccine_records", "diet_logs", "emergency_events",
            "food_avoid_items", "symptoms_daily", "doctor_confirm", "tb_screen",
            "\\bR25\\b", "\\bprofile\\.[a-z_]+", "\\bvitals\\.[a-z_.]+", "\\bmedications\\.[a-z_]+",
            "\\bitx-\\d{3}\\b", "\\bexb-\\d{3}\\b", "\\bexc-\\d{3}\\b",
            "\\bv\\d+\\.\\d+(\\.\\d+)?\\b", "矩阵", "维护者", "本\\s*APP", "真机", "实测",
            "alert\\(", "real device",
        ).joinToString("|"),
    )

    /** 写作 / 校对痕迹：没有正当渲染用途，任何字段都不该有。 */
    private val proofreadingMarks = Regex("\\*\\*|✅|⚠")

    @Test
    fun `种子里不得残留校对标记`() {
        val hits = mutableListOf<String>()
        forEachLeaf { file, id, path, value ->
            if (proofreadingMarks.containsMatchIn(value)) hits += "$file#$id#$path = $value"
        }
        assertTrue(
            "种子文案里残留了 `**` / ✅ / ⚠️（这几个符号只在校对时有用，渲染出去就是噪声）：\n" +
                hits.joinToString("\n"),
            hits.isEmpty(),
        )
    }

    @Test
    fun `用户可见字段不得泄露内部标识`() {
        val hits = mutableListOf<String>()
        forEachLeaf { file, id, path, value ->
            val key = path.substringAfterLast('.').replace(Regex("\\[\\d+]"), "")
            val rendered = key in renderedTopLevelKeys || key in renderedPayloadKeys
            if (rendered && internalLeak.containsMatchIn(value)) hits += "$file#$id#$path = $value"
        }
        assertTrue(
            "用户可见字段里出现了内部标识（代码键名、条目 id、版本号、代号）：\n" +
                "把它们改成人话，或挪到不渲染的字段（app_link / applicable_scene）。\n" +
                hits.joinToString("\n"),
            hits.isEmpty(),
        )
    }

    // ---------------------------------------------------------------- 读盘

    /** 单测工作目录是模块目录（`app/`），与 `KbSeedVersionGateTest` 同一约定。 */
    private fun assetFile(name: String): File {
        val candidates = listOf(File("src/main/assets/$name"), File("app/src/main/assets/$name"))
        return candidates.firstOrNull { it.isFile }
            ?: error("找不到种子文件 $name（单测工作目录=${File(".").absolutePath}）")
    }

    private fun forEachLeaf(block: (file: String, id: String, path: String, value: String) -> Unit) {
        for (file in seedFiles) {
            val array = JSONArray(assetFile(file).readText())
            for (i in 0 until array.length()) {
                val entry = array.getJSONObject(i)
                val id = entry.optString("id", "#$i")
                val leaves = mutableListOf<Pair<String, String>>()
                flatten(entry, "", leaves)
                for ((path, value) in leaves) block(file, id, path, value)
            }
        }
    }

    private fun flatten(value: Any?, path: String, out: MutableList<Pair<String, String>>) {
        when (value) {
            is JSONObject -> {
                val keys = value.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    flatten(value.opt(key), if (path.isEmpty()) key else "$path.$key", out)
                }
            }

            is JSONArray -> for (i in 0 until value.length()) {
                flatten(value.opt(i), "$path[$i]", out)
            }

            null -> Unit

            else -> out += path to value.toString()
        }
    }
}
