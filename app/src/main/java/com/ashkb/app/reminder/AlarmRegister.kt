package com.ashkb.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import com.ashkb.app.CrashLogger
import kotlinx.coroutines.CancellationException

/**
 * v1.0.73（P0-1）：**闹钟注册的唯一入口**——注册失败绝不静默。
 *
 * 原实现是 6 处各自 `runCatching { setExactAndAllowWhileIdle / setWindow }`，异常被完全吞掉：
 * 无日志、无计数、无用户可见信号。配合小米 `MIUIOP(10014)`（精确闹钟）默认 `ignore` 的行为，
 * 结果是「所有闹钟静默丢弃 + 自检页显示已授权」的自相矛盾状态（第三份审查报告 P0-1）。
 *
 * 本入口统一做三件事：
 *  1. `setExactAndAllowWhileIdle`，精确闹钟不可用时降级 `setWindow(15min)`（原行为不变）；
 *  2. 失败 → `CrashLogger.recordNonFatal` 留档（首因可取）+ 计入 [ReminderHealth]；
 *  3. 每次尝试都更新台账，供自检页显示「尝试 N / 失败 M」。
 *
 * ---
 *
 * ### v1.2.11（缺陷工单 B09）：**轮次报告**
 *
 * [ReminderHealth] 的台账是**跨轮次累计**的（每次 `persist` 写的是 object 级累计值），
 * 它回答不了「刚才这一次保存有没有把提醒排上」。而 B09 的原症状正是：保存路径把整段重排
 * `runCatching` 掉，用户看到「已保存」、其实提醒一条都没排上，全程无声。
 *
 * 于是补一层**轮次**计数：[reschedule] 包住一轮重排，返回的 [ReminderHealth.RunReport] 就是
 * 「这一轮尝试了几个、失败几个、首个错误是什么、有没有被异常整体中断」。调用方据此把
 * 「数据已保存」与「提醒排上了没有」分开报告——数据写入成功绝不因重排失败而报成失败。
 *
 * 计数用 `ThreadLocal` 而不是全局字段：重排分散在各 ViewModel 的 `Dispatchers.IO` 上，
 * 同一时刻可能有两轮并行，全局字段会把它们串成一个数。`ThreadLocal` 天然按线程隔离，
 * 且 [reschedule] 用 `try/finally` 恢复上一层（支持嵌套）。
 */
internal object AlarmRegister {

    /**
     * 一轮重排内的注册计数（B09）。可变状态由方法级 `@Synchronized` 保护：
     * v1.3.17（P3-12）此前只有 ThreadLocal 做协程隔离，外层线程若对同一 tally 回填
     * 诊断计数会丢更新；现在 record / abort / toReport 互斥，跨线程也看得到一致快照。
     */
    internal class RunTally {
        var attempted: Int = 0
            private set
        var failed: Int = 0
            private set
        var firstError: String? = null
            private set
        /** v1.3.14（P2-6）：本轮走了非精确闹钟回退（`setAndAllowWhileIdle`）的槽位数。 */
        var fallback: Int = 0
            private set

        private var aborted: Boolean = false

        /** 记一次注册结果；失败时保留**首个**错误（后续失败通常同因，首个最有诊断价值）。 */
        @Synchronized
        fun record(ok: Boolean, error: String?, degraded: Boolean = false) {
            attempted++
            if (degraded) fallback++
            if (ok) return
            failed++
            if (firstError == null) firstError = error
        }

        /** 整轮被异常中断（还没试到任何槽位就失败）：这是最严重的情形，单独标记。 */
        @Synchronized
        fun abort(error: String?) {
            aborted = true
            if (firstError == null) firstError = error
        }

        @Synchronized
        fun toReport(): ReminderHealth.RunReport = ReminderHealth.RunReport(
            attempted = attempted,
            failed = failed,
            aborted = aborted,
            firstError = firstError,
            fallback = fallback,
        )
    }

    private val current = ThreadLocal<RunTally?>()

    /**
     * 把 [block] 当作**一轮重排**执行，返回本轮报告（B09）。
     *
     * 异常处理的三条约定：
     *  - [CancellationException] **原样抛出**（协程取消不是失败，不该被记成「提醒排不上」，
     *    更不该被吞掉破坏结构化并发）；
     *  - 其它异常**不向外抛**，改为 `aborted = true` + `CrashLogger.recordNonFatal`——
     *    这正是工单要的「重排失败留档，且不把数据保存伪报成失败」；
     *  - 无论哪条路径，`finally` 都把 [current] 恢复成上一层，避免线程上残留半轮计数。
     *
     * 兜底捕获写成 `catch (expected: Throwable)` 而不是 `catch (e: Throwable)`：这是**预期内**
     * 的失败（系统拒绝精确闹钟、DAO 读失败），不是意外，detekt 的
     * `TooGenericExceptionCaught` 按变量名 `expected` 认定其为有意为之（项目铁律：新问题改代码，
     * 不进基线）。仍要捕 `Throwable` 而非 `Exception`——`AlarmManager` 在厂商 ROM 上可能抛
     * `LinkageError` 之类的 `Error`，漏掉就会让「保存已成功」的路径整段崩掉。
     */
    fun reschedule(context: Context, source: String, block: () -> Unit): ReminderHealth.RunReport {
        val tally = RunTally()
        val prev = current.get()
        current.set(tally)
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (expected: Throwable) {
            tally.abort(expected.message ?: expected.javaClass.simpleName)
            CrashLogger.recordNonFatal(context, "提醒重排失败（$source）", expected)
        } finally {
            current.set(prev)
        }
        val report = tally.toReport()
        // v1.3.14（P2-6）：按轮落盘——快照读到的永远是「最近一轮」的独立结论（进程重启不丢）。
        ReminderHealth.persistRound(context, source, report)
        return report
    }

    fun set(
        context: Context,
        am: AlarmManager,
        at: Long,
        pi: PendingIntent,
        exact: Boolean,
        source: String,
    ): Boolean {
        // v1.3.14（P2-6）：是否走了非精确闹钟回退（exact=false 或 SecurityException 当场降级）
        var degraded = !exact
        var error: String? = null
        val result = runCatching {
            if (exact) {
                try {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                } catch (denied: SecurityException) {
                    // v1.3.13（P1-3）：授权在「查 canScheduleExactAlarms」到「真正注册」之间被收回时，
                    // 旧实现只记一次失败就放弃。这里当场降级重试一次——照常响，只是不精确。
                    degraded = true
                    CrashLogger.recordNonFatal(context, "精确闹钟被拒，降级为免待机唤醒（$source）", denied)
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                }
            } else {
                // v1.3.13（P1-3）：旧实现降级用 setWindow——它**不是** AllowWhileIdle，Doze 期间会被
                // 推迟到维护窗口；同样是「降级」，这里改用 setAndAllowWhileIdle，保住免待机唤醒。
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }.fold(
            onSuccess = { true },
            onFailure = { e ->
                error = e.message ?: e.javaClass.simpleName
                CrashLogger.recordNonFatal(context, "闹钟注册失败（$source）", e)
                false
            },
        )
        current.get()?.record(result, error, degraded)
        return result
    }
}
