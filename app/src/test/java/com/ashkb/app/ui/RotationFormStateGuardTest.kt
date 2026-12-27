package com.ashkb.app.ui

import com.ashkb.app.ui.wellness.WellnessSheetState
import java.io.File
import java.io.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B14 守卫：表单输入状态不能再用裸 `remember` 存——转屏 / 进程重建就丢。
 *
 * v1.3.9（审查 B14）：
 *  · 表单字段一律 `rememberSaveable`（旋转、深色模式 / 字号 / 语言等配置变化、进程被杀后恢复都靠它）；
 *  · Activity 在 `AndroidManifest.xml` 里声明 `configChanges` 处理转屏，避免「弹层目标是对象、本身不可
 *    Saveable」的输入随 Activity 重建一起消失（`skipTarget` / `checkInTarget` / `editSup` 等）。
 *
 * 纯静态接线守卫，只证明接线存在，不等于真机验收。
 */
class RotationFormStateGuardTest {

    private val repoRoot: File by lazy {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) return@lazy dir
            dir = dir.parentFile
        }
        File("../")
    }

    private fun readSource(relative: String): String {
        val file = File(repoRoot, relative)
        assertTrue("找不到源文件：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private fun uiFile(relative: String): String =
        readSource("app/src/main/java/com/ashkb/app/ui/$relative")

    @Test
    fun `MainActivity keeps rotation in-process so open sheets and object targets survive`() {
        val manifest = readSource("app/src/main/AndroidManifest.xml")
        val start = manifest.indexOf("android:name=\".MainActivity\"")
        assertTrue("AndroidManifest 里找不到 MainActivity", start >= 0)
        val block = manifest.substring(start).substringBefore("</activity>")
        val attrs = Regex("android:configChanges=\"([^\"]+)\"").find(block)?.groupValues?.get(1).orEmpty()
        val handled = attrs.split("|").toSet()
        for (flag in listOf("orientation", "screenSize", "screenLayout", "smallestScreenSize", "keyboardHidden")) {
            assertTrue("MainActivity 的 configChanges 需含 $flag（实际：$attrs）", flag in handled)
        }
    }

    @Test
    fun `form fields across the app are rememberSaveable`() {
        // (文件, 必须存在的片段)
        val required = listOf(
            "backup/BackupLocalSection.kt" to "var backupPass by rememberSaveable { mutableStateOf(\"\") }",
            "backup/BackupRestoreSection.kt" to "var restorePass by rememberSaveable { mutableStateOf(\"\") }",
            "backup/BackupRestoreSection.kt" to "var pass by rememberSaveable { mutableStateOf(\"\") }",
            "backup/BackupSheets.kt" to "var davUrl by rememberSaveable { mutableStateOf(savedUrl) }",
            "backup/BackupSheets.kt" to "var davPass by rememberSaveable { mutableStateOf(\"\") }",
            "backup/BackupScreen.kt" to "var showDavSheet by rememberSaveable { mutableStateOf(false) }",
            "exercise/ExerciseScreen.kt" to "var duration by rememberSaveable { mutableStateOf(defaultDuration?.toString() ?: \"\") }",
            "exercise/ExerciseScreen.kt" to "var intensity by rememberSaveable { mutableStateOf<String?>(null) }",
            "exercise/ExerciseLogForms.kt" to "var note by rememberSaveable(log.id) { mutableStateOf(log.notes ?: \"\") }",
            "me/ProfileEditScreen.kt" to "var name by rememberSaveable { mutableStateOf(initial?.displayName ?: \"\") }",
            "me/ProfileEditScreen.kt" to "var sleepH by rememberSaveable { mutableStateOf(life.sleepHours?.toString() ?: \"\") }",
            "me/ReminderSettingsSheet.kt" to "var dndStart by rememberSaveable { mutableStateOf(cfg.dndStart()) }",
            "symptom/SymptomDialogs.kt" to "var trigger by rememberSaveable { mutableStateOf(FlareTrigger.UNKNOWN) }",
            "symptom/SymptomDialogs.kt" to "var actions by rememberSaveable { mutableStateOf(setOf<FlareAction>()) }",
            "symptom/SymptomDialogs.kt" to "var q1 by rememberSaveable(existing?.id, date) { mutableStateOf<Int?>(existing?.q1Fatigue) }",
            "symptom/SymptomForm.kt" to "var stiffnessMin by rememberSaveable(existing?.id, dateKey) { " +
                "mutableStateOf(existing?.morningStiffnessMin?.toString() ?: \"\") }",
            "symptom/SymptomScreen.kt" to "var showFlareStart by rememberSaveable { mutableStateOf(false) }",
            "today/TodayScreen.kt" to "var note by rememberSaveable { mutableStateOf(\"\") }",
            "today/TodayScreen.kt" to "var custom by rememberSaveable { mutableStateOf(\"\") }",
            "wellness/RecipesScreen.kt" to "var title by rememberSaveable { mutableStateOf(current?.recipe?.title ?: \"\") }",
            "wellness/RecipesScreen.kt" to "var showForm by rememberSaveable { mutableStateOf(false) }",
            "wellness/WellnessScreen.kt" to "var weight by rememberSaveable { mutableStateOf(current?.weightKg?.toString() ?: \"\") }",
            "wellness/WellnessScreen.kt" to "var height by rememberSaveable { mutableStateOf(current?.heightCm?.toString() ?: \"\") }",
            "wellness/WellnessScreen.kt" to "var category by rememberSaveable { " +
                "mutableStateOf(SupplementCategory.fromKey(current?.category)) }",
            "wellness/WellnessScreen.kt" to "val sheets = rememberSaveable { mutableStateOf(WellnessSheetState()) }",
            "me/MedsScreen.kt" to "var reason by rememberSaveable { mutableStateOf(StopReason.DOCTOR_SCHEDULED) }",
            "me/MedsScreen.kt" to "var status by rememberSaveable(log.id) { mutableStateOf(log.status) }",
            "checkup/CheckupForms.kt" to "var itemName by rememberSaveable(draft) { mutableStateOf(draft.itemName) }",
            "checkup/CheckupForms.kt" to "var cycleDays by rememberSaveable(existing?.id) { " +
                "mutableStateOf(existing?.cycleDays?.toString() ?: \"\") }",
            "checkup/CheckupLabForms.kt" to "var testName by rememberSaveable(existing?.id) { mutableStateOf(existing?.testName ?: \"\") }",
            "checkup/CheckupLabForms.kt" to "var findings by rememberSaveable(existing.id) { mutableStateOf(existing.findings ?: \"\") }",
            "checkup/CheckupScreen.kt" to "var showItemForm by rememberSaveable { mutableStateOf(false) }",
            "emergency/EmergencyEventSheet.kt" to "var notes by rememberSaveable(draft) { mutableStateOf(draft.notes) }",
            "emergency/EmergencyScreen.kt" to "var phone by rememberSaveable(draft) { mutableStateOf(draft.phone) }",
            "knowledge/KbDetailDialog.kt" to "var draft by rememberSaveable(entry.id, entry.userNote) { " +
                "mutableStateOf(entry.userNote ?: \"\") }",
        )
        val missing = required.filterNot { (file, snippet) -> uiFile(file).contains(snippet) }
        assertTrue(
            "以下表单状态未用 rememberSaveable：" + missing.joinToString("；") { "${it.first} → ${it.second}" },
            missing.isEmpty(),
        )
    }

    @Test
    fun `no plain remember text state remains in UI sources`() {
        val uiDir = File(repoRoot, "app/src/main/java/com/ashkb/app/ui")
        val offenders = mutableListOf<String>()
        val pattern = Regex("""(?<!Saveable)\bremember\s*[({][^\n]*mutableStateOf\s*(<[^>]+>)?\s*\(\s*"[^"]*"""")
        uiDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            file.readLines().forEachIndexed { index, line ->
                val trimmed = line.trimStart()
                if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) return@forEachIndexed
                if (pattern.containsMatchIn(line)) {
                    offenders += "${file.name}:${index + 1}: ${line.trim()}"
                }
            }
        }
        assertEquals("仍有以字面量初始化的输入状态用裸 remember：" + offenders.joinToString("；"), 0, offenders.size)
    }

    @Test
    fun `WellnessSheetState can be stored in saved instance state`() {
        assertTrue(
            "WellnessSheetState 必须可保存，rememberSaveable { mutableStateOf(WellnessSheetState()) } 才能在重建后恢复已打开的弹层",
            Serializable::class.java.isAssignableFrom(WellnessSheetState::class.java),
        )
        val src = uiFile("wellness/WellnessSheetState.kt")
        assertFalse("不要用 @Transient 之类的字段破坏可保存性", src.contains("@Transient"))
    }
}
