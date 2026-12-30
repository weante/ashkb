package com.ashkb.app.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ashkb.app.CrashLogger
import com.ashkb.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * v1.3.8（审查 B5）：ViewModel 写操作的统一异常护栏。
 *
 * ### 为什么需要它
 *
 * `viewModelScope.launch { repo.saveX(...) }` 里抛出的数据库 / 文件异常没有接收者：协程以
 * 「未捕获异常」结束，`viewModelScope` 的 `SupervisorJob` 只保证不连坐兄弟协程，异常仍会交给
 * 线程的 uncaught handler → 进程崩溃。用户的操作（保存一条体重、打卡一条补剂）本来预期是
 * 「成功或提示失败」，结果却是整个 App 闪退，而且数据可能已经写了一半。
 *
 * 这里统一把写协程包起来：`CancellationException` 原样抛出（协程取消不是失败），其余异常
 * 记一条非致命日志（`CrashLogger.recordNonFatal`，本地留档、不上报），再经 [GlobalMessages]
 * 弹一条 Snackbar——「没有保存成功，请重试」。界面不崩、用户知道刚才那下没生效。
 *
 * 只用于**写**操作；读流（`stateIn` / `collect`）与已经在内部 `try/catch` 并给出专门文案的
 * 长流程（备份恢复等）继续用 `viewModelScope.launch`，免得把「失败」误报成「没保存」。
 */
object WriteFailures {

    /** 进程级 application context；由 `AshkbApplication.onCreate` 调用 [init] 注入。 */
    @Volatile
    private var appContext: Context? = null

    /** 只在 `Application.onCreate` 调用一次。 */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * 记录并提示一次写操作失败。
     *
     * 文案用 [R.string.vm_write_failed]（「操作没有保存成功，请重试」）。拿不到 Context（理论上
     * 只在 Application 尚未创建时发生，测试里用 Robolectric 走 `AshkbApplication` 则不会）时
     * 降级为纯英文常量，至少不让兜底路径自己再抛一次异常。
     */
    internal fun report(label: String, error: Throwable) {
        val ctx = appContext
        if (ctx != null) {
            CrashLogger.recordNonFatal(ctx, "write:$label", error)
            GlobalMessages.post(ctx.getString(R.string.vm_write_failed))
        } else {
            GlobalMessages.post(FALLBACK_MESSAGE)
        }
    }

    /**
     * v1.3.16（P2-16）：数据库已经提交，但之后的闹钟重排 / 槽位物化 / 界面刷新失败。
     * 此时绝不能说「没有保存成功」——那会诱导用户重试，甚至叠加重试写入。
     */
    internal fun reportAfterWrite(label: String, error: Throwable) {
        val ctx = appContext
        if (ctx != null) {
            CrashLogger.recordNonFatal(ctx, "after-write:$label", error)
            GlobalMessages.post(ctx.getString(R.string.vm_write_saved_refresh_failed))
        } else {
            GlobalMessages.post(AFTER_WRITE_FALLBACK_MESSAGE)
        }
    }

    internal const val FALLBACK_MESSAGE = "The change was not saved. Please try again."
    internal const val AFTER_WRITE_FALLBACK_MESSAGE =
        "The change was saved, but the reminder refresh failed. Please reopen the app."
}

/**
 * 写协程护栏：用法 `launchWrite("MeViewModel.saveMedication") { repo.saveMedication(med) }`。
 *
 * @param label CrashLogger 的分组标签（一般写「ViewModel 名.方法名」，方便按最近非致命日志定位）。
 * @param afterWrite 数据库写入成功后的派生刷新（重排提醒、物化计划槽位、刷新界面状态）。
 *   它和 [block] 分开捕获：写库失败提示「没有保存成功」；写库已提交而这里失败时，只能提示
 *   「已保存，但提醒刷新失败」。仅在 [block] 正常完成后运行，且不要在此前以 return 跳过写入。
 * @param block 写操作主体；其中的 `return@launchWrite` 与原来的 `return@launch` 等价。
 */
fun ViewModel.launchWrite(
    label: String,
    afterWrite: suspend CoroutineScope.() -> Unit = {},
    block: suspend CoroutineScope.() -> Unit,
): Job =
    viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            WriteFailures.report(label, e)
            return@launch
        }
        try {
            afterWrite()
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            WriteFailures.reportAfterWrite(label, e)
        }
    }
