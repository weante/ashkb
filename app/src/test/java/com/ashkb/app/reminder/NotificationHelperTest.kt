package com.ashkb.app.reminder

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import com.ashkb.app.AshkbApplication
import com.ashkb.app.R
import com.ashkb.app.data.repo.ReminderConfigRepository
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * v1.3.19（P1-13）：[NotificationHelper] 的用药提醒行为测试。
 *
 * 这里锁定的是「一条提醒到底长什么样」里影响用户安全与隐私的那些口径：
 *  - 没有通知权限时**不发半条**（canPost 门）；
 *  - 多条提醒折叠时**必须有组摘要**，且摘要走用药通道、显式标 GROUP_ALERT_SUMMARY
 *    （v1.3.14 P2-9：摘要曾落在低优先级通道，折叠后静默）；
 *  - 关掉「强提醒显示药名」后，末级强提醒标题与锁屏 publicVersion 都不得泄露药名/剂量
 *    （v1.2.22 F2 + v1.3.15 P3-4）；
 *  - 重复提醒（escalation>0）换「仍未确认」文案；静音时段走静音通道；
 *  - 撤掉最后一条提醒后摘要也要跟着收起。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AshkbApplication::class)
class NotificationHelperTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val nm: NotificationManager
        get() = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Before
    fun resetChannelsAndNotifications() {
        NotificationHelper.ensureChannels(ctx)
        nm.cancelAll()
    }

    @After
    fun cancelAppScope() {
        (ctx as? AshkbApplication)?.appScope?.cancel()
    }

    private fun grantPostNotifications() {
        runBlocking { (ctx as AshkbApplication).startupJob?.join() }
        Shadows.shadowOf(ctx as android.app.Application)
            .grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun postMed(
        medId: String = "med-1",
        slotKey: String? = "08:00",
        medName: String = "甲氨蝶呤",
        dose: String = "10mg",
        escalation: Int = 0,
        silent: Boolean = false,
        strong: Boolean = false,
    ) = NotificationHelper.postMedReminder(
        ctx, medId, slotKey, slotKey, java.time.LocalDate.of(2027, 1, 2),
        medName, dose, escalation, silent, strong,
    )

    private fun active(): List<Notification> = nm.activeNotifications.map { it.notification }

    @Test
    fun withoutNotificationPermission_nothingIsPosted() {
        // 不授予 POST_NOTIFICATIONS：canPost 必须拦住，连组摘要也不该出现。
        NotificationHelper.postMedReminder(
            ctx, "med-1", "08:00", "08:00", java.time.LocalDate.of(2027, 1, 2),
            "甲氨蝶呤", "10mg", escalation = 0,
        )

        assertEquals("没有通知权限时不应发出任何通知", 0, active().size)
        assertFalse("前置：此环境下 canPost 应为 false", NotificationHelper.canPost(ctx))
    }

    @Test
    fun normalReminder_showsNameAndDoseOnMedChannel_withTakenAction() {
        grantPostNotifications()

        postMed()

        val n = active().single()
        assertEquals(NotificationHelper.CHANNEL_MED, n.channelId)
        val expectedTitle = ctx.getString(R.string.notif_med_title, "甲氨蝶呤", "10mg")
        assertEquals(expectedTitle, n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals(NotificationHelper.GROUP_REMINDERS, n.group)
        assertTrue("应带「已服用」动作", n.actions.any { it.title.toString() == ctx.getString(R.string.notif_action_taken) })
    }

    @Test
    fun escalatedReminder_usesEscalatedCopy() {
        grantPostNotifications()

        postMed(escalation = 1)

        val n = active().single()
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        assertEquals(ctx.getString(R.string.notif_med_escalated_title, "甲氨蝶呤", "10mg"), title)
        assertTrue("重复提醒仍应带药名与剂量，实际=$title", title.contains("甲氨蝶呤 10mg"))
    }

    @Test
    fun silentReminder_usesSilentChannel() {
        grantPostNotifications()

        postMed(silent = true)

        val n = active().single()
        assertEquals(NotificationHelper.CHANNEL_REMINDER_SILENT, n.channelId)
    }

    @Test
    fun strongReminder_withPrivacyOff_masksTitleAndLockScreenPublicVersion() {
        grantPostNotifications()
        val config = ReminderConfigRepository(ctx)
        config.setStrongReminderShowMedication(false)
        try {
            postMed(escalation = 2, strong = true, medName = "甲氨蝶呤", dose = "10mg")

            val n = active().single()
            val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            assertEquals(ctx.getString(R.string.notif_med_strong_title_masked), title)
            assertFalse("标题不得泄露药名", title.contains("甲氨蝶呤"))
            assertFalse("标题不得泄露剂量", title.contains("10mg"))
            val pub = n.publicVersion
            assertNotNull("隐私开关关闭时必须给锁屏公开版", pub)
            val pubTitle = pub!!.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val pubText = pub.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            assertFalse("锁屏公开版标题不得泄露药名", pubTitle.contains("甲氨蝶呤"))
            assertFalse("锁屏公开版正文不得泄露药名", pubText.contains("甲氨蝶呤"))
            assertFalse("锁屏公开版正文不得泄露剂量", pubText.contains("10mg"))
        } finally {
            config.setStrongReminderShowMedication(true)
        }
    }

    @Test
    fun strongReminder_withPrivacyOn_showsNameAndDose_andHasNoPublicVersion() {
        grantPostNotifications()
        ReminderConfigRepository(ctx).setStrongReminderShowMedication(true)

        postMed(escalation = 2, strong = true)

        val n = active().single()
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        assertTrue("默认开启药名时强提醒标题应带药名与剂量，实际=$title", title.contains("甲氨蝶呤 10mg"))
        assertNull("未关闭隐私开关时不应额外套脱敏公开版", n.publicVersion)
    }

    @Test
    fun twoMedReminders_createGroupSummaryOnMedChannel_thenCancelCollapsesIt() {
        grantPostNotifications()

        postMed(medId = "med-1", slotKey = "08:00", medName = "甲氨蝶呤", dose = "10mg")
        postMed(medId = "med-2", slotKey = "09:00", medName = "叶酸", dose = "5mg")

        val summaries = active().filter { it.flags and Notification.FLAG_GROUP_SUMMARY != 0 }
        assertEquals("两条提醒应生成一条组摘要", 1, summaries.size)
        val summary = summaries.single()
        assertEquals(NotificationHelper.CHANNEL_MED, summary.channelId)
        assertEquals(NotificationHelper.GROUP_REMINDERS, summary.group)
        val expectedSummaryTitle = ctx.getString(R.string.notif_group_summary_title)
        assertEquals(expectedSummaryTitle, summary.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertTrue(
            "摘要正文应说明条数，实际=${summary.extras.getCharSequence(Notification.EXTRA_TEXT)}",
            summary.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.contains("2") == true,
        )

        NotificationHelper.cancel(ctx, "med-1", "08:00")
        assertEquals("撤掉一条后仍应剩一条提醒", 1, active().size)
        // 少于两条时 updateGroupSummary 会主动收起摘要（单条提醒不需要折叠摘要）。
        assertEquals("只剩一条提醒时摘要应被收起", 0, active().count { it.flags and Notification.FLAG_GROUP_SUMMARY != 0 })

        NotificationHelper.cancel(ctx, "med-2", "09:00")
        assertEquals("最后一条提醒撤掉后不应留下任何通知", 0, active().size)
    }
}
