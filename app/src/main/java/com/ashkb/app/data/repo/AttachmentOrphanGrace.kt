package com.ashkb.app.data.repo

import android.content.Context
import android.content.SharedPreferences

/**
 * v1.3.3（审查 A8）：恢复后的附件清理保护期。
 *
 * 为什么要有：`verifyAttachments` 把「远端有文件、本地无记录」判成孤儿并删除。
 * 但刚恢复完一份旧备份（或换机恢复）时，库里的附件记录来自备份——备份之后新增的远端附件
 * （本机没有记录）在恢复后恰恰会被判成孤儿删掉。它们是用户的真实资料，不是垃圾。
 *
 * 规则：恢复成功（`BackupRepository.restore` 返回 `rowsOk=true`）后 24 小时内，
 * 只做补传（本地有、远端缺），**不删**任何远端孤儿；24 小时后恢复原行为。
 * 判定是纯函数（[inGrace]），单测不碰 Android。
 */
object AttachmentOrphanGrace {

    /** 保护期：24 小时。 */
    const val GRACE_MS = 24L * 60 * 60 * 1000L

    private const val PREFS = "attachment_cleanup_guard"
    private const val KEY_LAST_RESTORE_AT_MS = "last_restore_at_ms"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** 恢复成功后调用（BackupRepository.restore 在 rowsOk 为 true 时记录）。 */
    fun markRestored(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_RESTORE_AT_MS, nowMs).apply()
    }

    /** 最近一次恢复成功的时间戳（ms）；从没成功恢复过 = 0。 */
    fun lastRestoreAtMs(context: Context): Long =
        prefs(context).getLong(KEY_LAST_RESTORE_AT_MS, 0L)

    /**
     * 纯判定：给定最近恢复时刻与现在，是否仍在保护期内。
     * 时钟回拨（now < last）按「仍在保护期」处理——宁可不删，不误删。
     */
    fun inGrace(lastRestoreAtMs: Long, nowMs: Long): Boolean =
        lastRestoreAtMs > 0L && nowMs - lastRestoreAtMs < GRACE_MS

    fun inGrace(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
        inGrace(lastRestoreAtMs(context), nowMs)

    /** 测试辅助：清掉保护期记录。 */
    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_LAST_RESTORE_AT_MS).apply()
    }
}
