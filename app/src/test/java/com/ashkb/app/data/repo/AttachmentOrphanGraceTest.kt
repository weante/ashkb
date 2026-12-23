package com.ashkb.app.data.repo

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v1.3.3（审查 A8）：恢复后 24 小时附件孤儿清理保护期。
 *
 * 要保护的语义：恢复成功 → 24 小时内 verifyAttachments 不删远端孤儿；满 24 小时后恢复原行为；
 * 从没恢复过不进入保护期；时钟回拨宁可停在保护期（不误删）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AttachmentOrphanGraceTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val day = 24L * 60 * 60 * 1000L

    @Test
    fun `never restored is never in grace`() {
        assertFalse(AttachmentOrphanGrace.inGrace(0L, 1_000_000L))
    }

    @Test
    fun `immediately after restore is in grace`() {
        val last = 1_000_000_000_000L
        assertTrue(AttachmentOrphanGrace.inGrace(last, last))
        assertTrue(AttachmentOrphanGrace.inGrace(last, last + day - 1))
    }

    @Test
    fun `exactly 24 hours after restore is out of grace`() {
        val last = 1_000_000_000_000L
        assertFalse(AttachmentOrphanGrace.inGrace(last, last + day))
        assertFalse(AttachmentOrphanGrace.inGrace(last, last + day + 1))
    }

    @Test
    fun `clock rollback stays in grace`() {
        val last = 1_000_000_000_000L
        assertTrue(AttachmentOrphanGrace.inGrace(last, last - 60_000L))
    }

    @Test
    fun `markRestored persists and clear removes it`() {
        AttachmentOrphanGrace.clear(context)
        assertFalse(AttachmentOrphanGrace.inGrace(context, 2_000_000L))

        val restoredAt = 1_000_000L
        AttachmentOrphanGrace.markRestored(context, restoredAt)
        assertEquals(restoredAt, AttachmentOrphanGrace.lastRestoreAtMs(context))
        assertTrue(AttachmentOrphanGrace.inGrace(context, restoredAt + 1_000L))
        assertFalse(AttachmentOrphanGrace.inGrace(context, restoredAt + day))

        AttachmentOrphanGrace.clear(context)
        assertFalse(AttachmentOrphanGrace.inGrace(context, restoredAt + 1_000L))
    }
}
