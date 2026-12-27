package com.ashkb.app.reminder

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0-2：Android 12/12L（API 31/32）上通知闸门不得把「没有该运行时权限」误判成「被拒绝」。
 *
 * 背景：`POST_NOTIFICATIONS` 自 API 33 起才是运行时权限；33 以下 `checkSelfPermission` 恒
 * 返回 DENIED。旧的 `canPost()` 只查权限、不判版本，也不看系统通知总开关，于是 Android 12/12L
 * 上九类通知在进入 `postNotification()` 前就静默 return——闹钟链看似正常，用户零提醒。
 *
 * 这里钉住的结构事实：
 *  · `canPost()` 同时具备版本守卫与 `areNotificationsEnabled()` 总开关，不再只看权限；
 *  · `canNotify()`（唯一投递出口的日志闸门）复用 `canPost()`，判据只有一份；
 *  · `postNotification()` 内联的版本守卫仍在（静态分析只认同方法内的检查）；
 *  · 9 处投递入口的 `if (!canPost(context)) return` 保留；
 *  · 自检页 `notifOk` 改用 `NotificationHelper.canPost(context)`，不再自己抄一份裸权限判断。
 *
 * 它不能证明 API 31/32 真机上 `checkSelfPermission` 的返回值——那需要真机（Zcode 报告已注明）。
 */
class NotificationGateVersionGuardTest {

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

    /** 去掉行注释与 KDoc，仅看代码。 */
    private fun code(src: String): String =
        src.lines().joinToString("\n") { it.substringBefore("//") }
            .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")

    private val helper get() = code(read("app/src/main/java/com/ashkb/app/reminder/NotificationHelper.kt"))

    private fun block(src: String, startMarker: String, endMarker: String): String {
        val from = src.indexOf(startMarker)
        assertTrue("未找到起点：$startMarker", from >= 0)
        val to = src.indexOf(endMarker, from + startMarker.length)
        assertTrue("未找到终点：$endMarker", to > from)
        return src.substring(from, to)
    }

    @Test
    fun `canPost 具备版本守卫与系统通知总开关`() {
        val fn = helper.substringAfter("fun canPost(context: Context): Boolean =").substringBefore("private fun canNotify(")
        assertTrue("canPost 必须判版本（< API_POST_NOTIFICATIONS 不需要该权限）", fn.contains("Build.VERSION.SDK_INT < API_POST_NOTIFICATIONS"))
        assertTrue("canPost 必须查系统通知总开关", fn.contains("NotificationManagerCompat.from(context).areNotificationsEnabled()"))
        assertTrue("canPost 仍须在 33+ 上检查 POST_NOTIFICATIONS", fn.contains("POST_NOTIFICATIONS"))
        assertTrue("canPost 仍须与 PERMISSION_GRANTED 比较", fn.contains("PackageManager.PERMISSION_GRANTED"))
    }

    @Test
    fun `canNotify 复用 canPost 判据只有一份`() {
        val fn = block(helper, "private fun canNotify(context: Context): Boolean {", "fun postNotification(")
        assertTrue("canNotify 应直接取 canPost(context) 的结果", fn.contains("canPost(context)"))
        assertFalse("canNotify 不应再抄一份 checkSelfPermission", fn.contains("checkSelfPermission"))
        assertFalse("canNotify 不应再抄一份 areNotificationsEnabled", fn.contains("areNotificationsEnabled"))
        assertTrue("发不出去时保留可诊断日志", fn.contains("通知未投递"))
    }

    @Test
    fun `postNotification 仍内联版本守卫供静态分析识别`() {
        val fn = block(helper, "private fun postNotification(", "fun isInDndNow(")
        assertTrue("内联版本守卫不得挪走", fn.contains("Build.VERSION.SDK_INT >= API_POST_NOTIFICATIONS"))
        assertTrue("内联权限检查不得挪走", fn.contains("checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)"))
        assertTrue("仍走 canNotify", fn.contains("canNotify(context)"))
    }

    @Test
    fun `九处投递入口仍先过 canPost 闸门`() {
        val count = Regex("if \\(!canPost\\(context\\)\\) return( false)?").findAll(helper).count()
        assertEquals("九类提醒入口应各有一处 canPost 早退", 9, count)
    }

    @Test
    fun `自检页通知一项使用同一判据`() {
        val screen = code(read("app/src/main/java/com/ashkb/app/ui/me/ReminderCheckScreen.kt"))
        assertTrue("自检页应直接调 NotificationHelper.canPost(context)", screen.contains("val notifOk = NotificationHelper.canPost(context)"))
        assertFalse(
            "自检页不得再抄裸权限判断（漏版本守卫与总开关）",
            Regex("checkSelfPermission\\(context,\\s*Manifest\\.permission\\.POST_NOTIFICATIONS\\)").containsMatchIn(screen),
        )
    }
}
