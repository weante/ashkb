package com.ashkb.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.os.PowerManager
import com.ashkb.app.CrashLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * v1.0.73（P1-3）：广播接收器异步工作的**唤醒锁**。
 *
 * 问题（第三份审查报告 P1-3，已逐行复核）：清单里没有 `WAKE_LOCK`，所有 receiver 靠
 * `goAsync()` + `Dispatchers.IO` 协程干活。`goAsync()` 只保证「进程不被立刻回收」，
 * **不保证 CPU 不休眠**——若设备在协程中途进入 suspend（Doze / 灭屏后很快休眠），
 * 通知会丢失，而且**下一级升级闹钟也不会排上**，链条一直断到下次打开 App。
 *
 * 因此每个走 `goAsync()` 的 receiver 都应：进入时 [acquire]（带超时上限，避免死锁），
 * `finally` 里释放（见各 receiver 的 `isHeld` 判断）。
 *
 * 超时取 [TIMEOUT_MS]：足够跑完一次查库 + 发通知 + 排下一个闹钟，又能兜住忘记释放的情况。
 */
internal object WakeLock {
    private const val TAG = "ashkb:reminder"
    private const val TIMEOUT_MS = 60_000L

    /** 取不到（权限缺失等）时返回 null——调用方按 `lock?.` 处理，不影响主流程。 */
    fun acquire(context: Context): PowerManager.WakeLock? = runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, TAG).apply { acquire(TIMEOUT_MS) }
    }.getOrNull()
}

/**
 * v1.3.13（P1-4）：Receiver 异步工作的统一入口——`goAsync` + 唤醒锁 + 异常留档 + 必定释放。
 *
 * 旧写法每个 Receiver 各自 hand-roll `goAsync()` + `CoroutineScope.launch` + `try/finally`：
 * 七个走 `goAsync()` 的 Receiver 都只有 `finally` 没有 `catch`（协程里抛出的异常直接落到
 * 未捕获处理器，留不下任何可诊断的痕迹），其中四个连唤醒锁都没取（[WakeLock] 在 1.0.73 就
 * 已经存在，但只接了三个 Receiver）。任何一条链在任一环节抛异常（库读失败、通知渠道异常、
 * 厂商 ROM 抛 Error）都可能静默断链。
 *
 * 统一之后三件事只有这一份实现：进入即 [WakeLock.acquire]（60s 超时兜底）、体内容错
 * 统一 `catch (expected: Throwable)` 写 [CrashLogger.recordNonFatal]、`finally` 里
 * 先释放锁再 `finish()`。调用方只需给出真正要做的异步工作。
 */
internal fun BroadcastReceiver.goAsyncWithWake(
    context: Context,
    tag: String,
    block: suspend () -> Unit,
) {
    val appContext = context.applicationContext
    val lock = WakeLock.acquire(appContext)
    val result = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (expected: Throwable) {
            CrashLogger.recordNonFatal(appContext, "提醒接收器异常（$tag）", expected)
        } finally {
            lock?.let { runCatching { if (it.isHeld) it.release() } }
            runCatching { result.finish() }
        }
    }
}
