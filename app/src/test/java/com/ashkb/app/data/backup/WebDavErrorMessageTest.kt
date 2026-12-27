package com.ashkb.app.data.backup

import android.app.Application
import com.ashkb.app.R
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v1.3.9（C7）：WebDAV 报错文案此前把**完整 URL**（`url(path)`）拼进去。
 *
 * 用户完全可以在基址里内嵌 `https://user:pass@host/dav`——`java.net.URL` 接受这种写法，
 * 而 `mkcol` 失败时 `backup_err_dav_mkcol` 的 `%2$s` 收到的就是带 userinfo 的完整地址，
 * 这条文案会落进 `backup_ledger.detail`（设备上明文可见、也可能随日志导出）。现在：
 *  - `mkcol` 文案只展示相对路径（`ashkb` / `ashkb/backup`）；
 *  - 404 文案用 `displayUrl()`，只保留 `scheme://host[:port]/path`，剥掉 `user:info@`。
 *
 * 这里既直接验证 `displayUrl()` 的剥除结果，也用源码守卫钉住两条文案各自的实参——
 * 单测没有真实 WebDAV 服务器，无法端到端触发 403/404（同 `WebDavRedirectGuardTest` 的思路）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WebDavErrorMessageTest {

    private val context: Application get() = RuntimeEnvironment.getApplication()

    private val sourceRoot: File =
        listOf(File("src/main/java"), File("app/src/main/java")).firstOrNull { it.isDirectory }
            ?: error("未找到主源码目录（工作目录=${File(".").absolutePath}）")

    private val webDavSource: String
        get() = File(sourceRoot, "com/ashkb/app/data/backup/WebDavClient.kt").readText()

    private fun client(url: String) = WebDavClient(url, "alice", "s3cr3t-pw", context)

    @Test
    fun `displayUrl 剥掉基址里内嵌的 user 和密码_保留端口与路径`() {
        val shown = client("https://alice:s3cr3t-pw@dav.example.com:8443/dav").displayUrl("")
        assertTrue("应保留 scheme://host:port/path，实际：$shown", shown == "https://dav.example.com:8443/dav")
        assertFalse("不得带出内嵌用户名：$shown", shown.contains("alice"))
        assertFalse("不得带出内嵌密码：$shown", shown.contains("s3cr3t-pw"))
        assertFalse("不得留下 userinfo 的 @：$shown", shown.contains("@"))
    }

    @Test
    fun `displayUrl 对追加路径同样不带 userinfo`() {
        val shown = client("https://alice:s3cr3t-pw@dav.example.com/dav").displayUrl("ashkb")
        assertTrue("实际：$shown", shown == "https://dav.example.com/dav/ashkb")
        assertFalse(shown.contains("alice"))
        assertFalse(shown.contains("s3cr3t-pw"))
    }

    @Test
    fun `mkcol 失败文案的地址参数是相对路径而不是完整 URL`() {
        val code = codeLines(webDavSource)
        assertTrue(
            "mkcol 必须把相对 path 传给 backup_err_dav_mkcol（不能再用 url(path) 带出内嵌凭据）",
            Regex("""backup_err_dav_mkcol,\s*code,\s*path\)""").containsMatchIn(code),
        )
        assertFalse(
            "mkcol 文案不得再拼 url(path)",
            Regex("""backup_err_dav_mkcol[^\n]*url\(""").containsMatchIn(code),
        )
    }

    @Test
    fun `404 文案的地址参数经过 displayUrl 剥除 userinfo`() {
        val code = codeLines(webDavSource)
        assertTrue(
            "backup_err_dav_404 必须用 displayUrl(\"\") 而不是原始基址 / 完整 URL",
            Regex("""backup_err_dav_404,\s*displayUrl\(""\)""").containsMatchIn(code),
        )
    }

    @Test
    fun `mkcol 文案渲染后不含内嵌凭据`() {
        val msg = context.getString(R.string.backup_err_dav_mkcol, 403, "ashkb/backup")
        assertTrue("应包含 HTTP 403", msg.contains("403"))
        assertTrue("应包含相对路径", msg.contains("ashkb/backup"))
        assertFalse("不得出现 @ 形式的内嵌凭据", msg.contains("s3cr3t-pw"))
    }

    /** 只留代码行，去掉 `//` 行注释与 KDoc 行——注释里提到旧写法不算。 */
    private fun codeLines(src: String): String = src.lineSequence()
        .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
        .joinToString("\n")
}
