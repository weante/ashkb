package com.ashkb.app.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ashkb.app.MainActivity
import com.ashkb.app.R
import com.ashkb.app.ReminderFullScreenActivity
import com.ashkb.app.data.repo.ReminderConfigRepository
import com.ashkb.app.domain.DndWindow
import java.time.LocalDateTime

object NotificationHelper {
    const val CHANNEL_MED = "med_reminders"
    const val CHANNEL_SYS = "sys_notices"
    /** v1.0.59 B5：三源提醒通道——让用户可分别静音（与用药提醒独立）。 */
    const val CHANNEL_CHECKUP = "checkup_reminders"
    const val CHANNEL_QUESTIONNAIRE = "questionnaire_reminders"
    const val CHANNEL_EXERCISE = "exercise_reminders"
    /** v1.0.60 B8：免打扰时段的静默通道——不响不震，通知栏仍可见。 */
    const val CHANNEL_REMINDER_SILENT = "reminder_silent"
    /** v1.0.66 B6a：锁屏紧急信息的常驻通道——静默、锁屏公开可见。 */
    const val CHANNEL_EMERGENCY_LOCKSCREEN = "emergency_lockscreen"
    /** v1.0.68 C8a：久坐起身提醒通道。 */
    const val CHANNEL_SEDENTARY = "sedentary_reminders"
    /**
     * v1.2.4：补剂提醒通道。
     *
     * 刻意**与用药通道（[CHANNEL_MED]）分开**：用药是 IMPORTANCE_HIGH + 震动（漏服有临床后果），
     * 补剂是 DEFAULT 且不震动。合成一个通道的话，用户为了关掉补剂提醒就不得不连用药提醒一起关掉。
     */
    const val CHANNEL_SUPPLEMENT = "supplement_reminders"
    /** v1.0.60 B8：所有提醒归入同一通知组，2+ 条时折叠为 summary。 */
    const val GROUP_REMINDERS = "ashkb_reminders"
    private const val SUMMARY_ID = 100001
    /** v1.0.62 C11：测试提醒通知 ID（固定单发）。 */
    private const val NOTIF_ID_TEST = 100002
    /** v1.0.66 B6a：锁屏紧急信息常驻通知 ID（固定单条）。 */
    private const val NOTIF_ID_EMERGENCY_CARD = 100003
    /** v1.0.68 C8a：久坐提示 ID（固定单条，覆盖而非堆积）。 */
    private const val NOTIF_ID_SEDENTARY = 100004
    /** v1.0.77（批次 3b）：漏服补发 ID（固定单条——同一天重复调用只更新同一条）。 */
    private const val NOTIF_ID_MISSED_DOSES = 100005

    /**
     * `POST_NOTIFICATIONS` 成为**运行时权限**的起始 API（Android 13）。
     * 该版本以下这个权限根本不存在，`checkSelfPermission` 恒为 DENIED——
     * 所以判断权限前必须先判版本，否则会把 13 以下的机器全部误判成「不能发通知」。
     */
    private const val API_POST_NOTIFICATIONS = 33

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MED, context.getString(R.string.notif_channel_med_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.notif_channel_med_desc)
                enableVibration(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SYS, context.getString(R.string.notif_channel_sys_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.notif_channel_sys_desc)
            }
        )
        // v1.0.59 B5：复诊用 IMPORTANCE_HIGH（不漏），问卷与运动用 DEFAULT（非紧急）
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_CHECKUP, context.getString(R.string.notif_channel_checkup_name), NotificationManager.IMPORTANCE_HIGH).apply {
                description = context.getString(R.string.notif_channel_checkup_desc)
                enableVibration(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_QUESTIONNAIRE, context.getString(R.string.notif_channel_questionnaire_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.notif_channel_questionnaire_desc)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_EXERCISE, context.getString(R.string.notif_channel_exercise_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.notif_channel_exercise_desc)
            }
        )
        // v1.0.60 B8：免打扰时段静默通道——IMPORTANCE_LOW，不响不震，通知栏仍可见
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDER_SILENT, context.getString(R.string.notif_channel_silent_name), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.notif_channel_silent_desc)
                enableVibration(false)
                setSound(null, null)
            }
        )
        // v1.0.66 B6a：锁屏紧急信息——静默 + 锁屏**不公开内容**
        //
        // ⚠️ v1.0.72 真机结论（小米 15 Pro / HyperOS 2）：这里的 `lockscreenVisibility`
        // **在小米上不生效也不会回写**——`dumpsys notification` 里该通道始终是
        // `mLockscreenVisibility=-1000`（NO_OVERRIDE），用户改与不改都一样；MIUI 把「每通道锁屏
        // 可见性」存在它自己的存储里。实测**唯一的开关在系统侧**：
        //   设置 → 应用设置 → ASHKB → 通知管理 → 锁屏紧急信息 → 在锁定屏幕上 → 显示通知及其内容
        // （默认**不是**这一项；用户改成它之后，锁屏上即稳定可见 —— 见 HANDOFF §7）。
        // AOSP 侧保留此设置仍然正确（Pixel 等原生系统按此显示内容），故不删，仅在此备案。
        //
        // 未发布（审查报告 §十 第 4 问）：PUBLIC → PRIVATE。真正漏到锁屏的是**通知级的**
        // `setPublicVersion`（见 postLockscreenEmergencyCard），通道这里只是把默认口径对齐；
        // 且通道的锁屏可见性一旦创建就不可修改，老用户机器上仍是旧值，故不依赖它。
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_EMERGENCY_LOCKSCREEN, context.getString(R.string.notif_channel_emergency_name), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.notif_channel_emergency_desc)
                enableVibration(false)
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
        )
        // v1.0.68 C8a：久坐起身提醒——DEFAULT（要有存在感），免打扰时段内改走静默通道
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SEDENTARY, context.getString(R.string.notif_channel_sedentary_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.notif_channel_sedentary_desc)
            }
        )
        // v1.2.4：补剂提醒——DEFAULT 但不震动（补剂不是漏服就有临床后果的用药）
        val suppChannelName = context.getString(R.string.notif_channel_supplement_name)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SUPPLEMENT, suppChannelName, NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.notif_channel_supplement_desc)
                enableVibration(false)
            }
        )
    }

    /**
     * v1.0.60 B8：更新提醒通知组的 summary。
     * 当前有 2+ 条提醒通知时显示 summary（折叠多条，仅 summary 发声）；
     * 不足 2 条则取消 summary（单条提醒自身发声）。
     */
    private fun updateGroupSummary(context: Context) {
        val nm = NotificationManagerCompat.from(context)
        val count = runCatching {
            nm.activeNotifications.count {
                it.id != SUMMARY_ID && it.notification?.group == GROUP_REMINDERS
            }
        }.getOrDefault(0)
        if (count >= 2) {
            // v1.3.14（P2-9）：摘要原来建在 CHANNEL_SYS（IMPORTANCE_DEFAULT）上，又设了
            // GROUP_ALERT_SUMMARY → 多条提醒折叠时**只有摘要发声**，而摘要走的是低优先级通道。
            // 改到用药提醒通道 CHANNEL_MED（IMPORTANCE_HIGH），摘要照常响铃/震动。
            val summary = NotificationCompat.Builder(context, CHANNEL_MED)
                .setSmallIcon(R.drawable.ic_stat_pill)
                .setGroup(GROUP_REMINDERS)
                .setGroupSummary(true)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_SUMMARY)
                .setContentTitle(context.getString(R.string.notif_group_summary_title))
                .setContentText(context.getString(R.string.notif_group_summary_text, count))
                .setAutoCancel(true)
                .build()
            postNotification(context, SUMMARY_ID, summary)
        } else {
            runCatching { nm.cancel(SUMMARY_ID) }
        }
    }

    // v1.3.13（P0-2）：**必须与 canNotify 同口径**——旧实现只查 POST_NOTIFICATIONS 权限，
    // 漏了「33 以下该权限不存在、checkSelfPermission 恒为 DENIED」与「系统设置里关掉了通知」
    // 两种情形。minSdk 31，Android 12/12L 上旧写法恒为 false，九类通知在入口就静默 return，
    // 闹钟链看似正常、用户零提醒。这里补齐版本守卫与总开关，9 处调用点与自检页共用它。
    @android.annotation.SuppressLint("InlinedApi") // 见下：编译期常量字符串，运行时不会解析字段
    fun canPost(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < API_POST_NOTIFICATIONS ||
                androidx.core.content.ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED)

    /**
     * v1.3.14（P2-6）：自检页的「关键提醒渠道被静音」检测。
     *
     * 总开关开着、权限也授了，用户仍可能把某一个通知渠道的 importance 调成 NONE
     * （= 该渠道完全不提醒）。旧自检页只看 [canPost]，对这种静音全绿。返回被静音渠道的
     * 显示名（空 = 没有静音渠道）。
     */
    fun silencedChannelNames(context: Context): List<String> {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ids = listOf(
            CHANNEL_MED, CHANNEL_SUPPLEMENT, CHANNEL_CHECKUP, CHANNEL_EXERCISE,
            CHANNEL_SEDENTARY, CHANNEL_QUESTIONNAIRE, CHANNEL_SYS,
        )
        return ids.mapNotNull { id ->
            nm.getNotificationChannel(id)
                ?.takeIf { it.importance == NotificationManager.IMPORTANCE_NONE }
                ?.name?.toString()
        }
    }

    /**
     * 投递前的能力闸门：**现在真的能发出通知吗**。
     *
     * 为什么必须有：`notify()` 在没有权限时是**静默失败**——不抛异常、不返回错误，
     * 所以包在 `runCatching` 里只能兜住崩溃，兜不住「悄悄没发出去」。真机上表现为
     * 「提醒没响」，用户只会理解成「没到点」，把漏服归咎于自己。
     *
     * 两个条件都要查，查一个都会漏判：
     *  1. API 33+ 需要 POST_NOTIFICATIONS 运行时权限（未授予 → 系统直接丢弃通知）；
     *  2. 任何版本上用户都可能在系统设置里关掉本应用通知（[NotificationManagerCompat.areNotificationsEnabled]
     *     为 false）——此时权限是授过的，只查权限会误判成「能发」。
     */
    private fun canNotify(context: Context): Boolean {
        // v1.3.13（P0-2）：判据只留一份，canPost 与投递闸门共用，避免再漂移。
        val allowed = canPost(context)
        // 发不出去时留一条可诊断的日志：否则「提醒没响」在日志里查无实据。
        if (!allowed) Log.w("ASHKB", "通知未投递：通知被关闭或未授予 POST_NOTIFICATIONS")
        return allowed
    }

    /**
     * **所有通知的唯一投递出口**——每一次 `notify()` 都必须经过这里。
     *
     * 为什么收成一个出口：`MissingPermission` 只认**与 `notify()` 写在同一个方法体内**的
     * `checkSelfPermission` 判断；把它封装进 [canPost] / [canNotify] 这类跨方法调用里，静态
     * 分析看不见（实测那 9 个调用点即使顶部已有 `if (!canPost(context)) return` 也照样全报）。
     * 同样的判断在 9 个调用点各抄一份既重复、又容易在后续改动里漏掉一处。
     *
     * 两道闸门缺一不可：运行时权限（33+ 可被用户拒绝）与「用户是否在系统里关掉了本应用通知」
     * ——后者静态分析不管，但对用户同样是「提醒悄悄没响」。
     *
     * 提醒是核心功能：这里**绝不抛异常**，发不出去只返回 false，由调用方决定后续语义。
     *
     * @return 是否真的投递了
     */
    private fun postNotification(context: Context, id: Int, notification: Notification): Boolean {
        // ⚠️ 下面这段判断**必须留在本方法内**，不能挪进 canNotify()——静态分析只认同方法内的检查。
        // 33 以下 POST_NOTIFICATIONS 尚未定义、checkSelfPermission 恒为 DENIED，故必须先判版本。
        if (Build.VERSION.SDK_INT >= API_POST_NOTIFICATIONS) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) return false
        }
        if (!canNotify(context)) return false
        return runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
            true
        }.getOrDefault(false)
    }

    /**
     * v1.0.60 B8：当前时刻是否在免打扰时段内。
     * Receiver 调用以决定通知走正常通道还是静默通道。
     */
    fun isInDndNow(context: Context): Boolean {
        val cfg = ReminderConfigRepository(context)
        if (!cfg.dndEnabled()) return false
        return runCatching {
            DndWindow.isInDnd(LocalDateTime.now(), cfg.dndStart(), cfg.dndEnd())
        }.getOrDefault(false)
    }

    /**
     * 服药提醒通知：点击进入应用；动作按钮「已服用」直接写库免开应用。
     * escalation: 0 首次 / 1 重复提醒（文案加急）
     */
    fun postMedReminder(
        context: Context,
        medId: String,
        slotKey: String?,
        slotTime: String?,
        slotDate: java.time.LocalDate?,
        medName: String,
        dose: String,
        escalation: Int,
        silent: Boolean = false,
        strong: Boolean = false,
    ) {
        if (!canPost(context)) return
        val open = PendingIntent.getActivity(
            context, medId.hashCode(),
            Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val doneIntent = Intent(context, CheckInActionReceiver::class.java).apply {
            putExtra(CheckInActionReceiver.EXTRA_MED_ID, medId)
            putExtra(CheckInActionReceiver.EXTRA_SLOT_KEY, slotKey)
            putExtra(CheckInActionReceiver.EXTRA_SLOT_TIME, slotTime)
            // v1.0.73（P1-4）：把**槽位所属日期**带到打卡动作上——跨零点时 LocalDate.now()
            // 已是次日，会把日志记到次日、原槽位永远空缺（依从率虚低）。
            slotDate?.let { putExtra(CheckInActionReceiver.EXTRA_SLOT_DATE, it.toString()) }
            putExtra(CheckInActionReceiver.EXTRA_NOTIF_ID, notifId(medId, slotKey))
        }
        val done = PendingIntent.getBroadcast(
            context, (medId + (slotKey ?: "prn")).hashCode(), doneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // v1.0.61 B9：末级升级 → 强提醒（全屏 Intent 唤醒锁屏）；免打扰时段内不升级全屏
        val effectiveStrong = strong && !silent
        // v1.2.22（F2）：药名隐私——用户在「我的 → 提醒设置」里关掉后，末级强提醒的通知标题
        // 也不再写药名与剂量（这条通知是全屏页的「降级形态」，会直接落在锁屏上）。
        // 注意：普通/升级提醒的通知标题仍带药名——那是通知栏路径，不在本次范围内（见 CHANGELOG 边界说明）。
        val strongShowMedication = ReminderConfigRepository(context).strongReminderShowMedication()
        val title = when {
            effectiveStrong && !strongShowMedication ->
                context.getString(R.string.notif_med_strong_title_masked)
            effectiveStrong -> context.getString(R.string.notif_med_strong_title, medName, dose)
            escalation > 0 -> context.getString(R.string.notif_med_escalated_title, medName, dose)
            else -> context.getString(R.string.notif_med_title, medName, dose)
        }
        val text = when {
            effectiveStrong -> context.getString(R.string.notif_med_strong_text)
            escalation > 0 -> context.getString(R.string.notif_med_escalated_text)
            else -> context.getString(R.string.notif_med_text)
        }
        val channel = if (silent) CHANNEL_REMINDER_SILENT else CHANNEL_MED
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setGroup(GROUP_REMINDERS)
            .addAction(0, context.getString(R.string.notif_action_taken), done)
        // v1.3.15（P3-4）：普通/升级用药提醒也提供锁屏公开版。关闭隐私开关后，
        // 锁屏只显示固定文案，不让药名与剂量绕过 strongReminderShowMedication。
        if (!strongShowMedication) {
            builder.setPublicVersion(
                NotificationCompat.Builder(context, channel)
                    .setSmallIcon(R.drawable.ic_stat_pill)
                    .setContentTitle(context.getString(R.string.notif_med_strong_title_masked))
                    .setContentText(context.getString(R.string.notif_med_strong_text))
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .build(),
            )
        }
        if (effectiveStrong && canUseFullScreen(context)) {
            val fsIntent = Intent(context, ReminderFullScreenActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                putExtra(ReminderFullScreenActivity.EXTRA_MED_ID, medId)
                putExtra(ReminderFullScreenActivity.EXTRA_SLOT_KEY, slotKey)
                putExtra(ReminderFullScreenActivity.EXTRA_SLOT_TIME, slotTime)
                // v1.0.73（P1-4/P1-2）：全屏页的「已服用」要写回**槽位所属日**，「稍后」要能排 snooze
                slotDate?.let { putExtra(ReminderFullScreenActivity.EXTRA_SLOT_DATE, it.toString()) }
            }
            val fs = PendingIntent.getActivity(
                context, ("fs|" + medId + (slotKey ?: "prn")).hashCode(), fsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.setFullScreenIntent(fs, true)
        } else if (effectiveStrong) {
            // v1.0.73（P0-3）：**不再挂一个会被系统忽略的 FSI**。targetSdk 34 下若未授予
            // USE_FULL_SCREEN_INTENT，`setFullScreenIntent` 会被静默忽略，被设计为「漏服最后
            // 一道防线」的末级提醒会悄悄退化成一条普通横幅。此处改为**明确降级**：
            //   · 常驻（setOngoing）——用户不处理就不会消失，仍走 CHANNEL_MED（IMPORTANCE_HIGH，有声音）
            //   · 文案写明「未授予全屏权限、已用常驻提醒代替」，并指向自检页开启
            // 打卡 / 跳过 / 全屏页「已服用」三条路径都会 cancel 它，故不会赖着不走。
            // 注：即便本机已授予，MIUI 的私有开关（MIUIOP 10020/10021）仍可能拦住全屏——
            // 那是系统行为、应用无法查询，故自检页给的是指引而非保证（见 HANDOFF §7）。
            builder.setOngoing(true)
            builder.setContentText(context.getString(R.string.notif_med_strong_degraded_text))
        }
        val n = builder.build()
        postNotification(context, notifId(medId, slotKey), n)
        updateGroupSummary(context)
    }

    fun cancel(context: Context, medId: String, slotKey: String?) {
        NotificationManagerCompat.from(context).cancel(notifId(medId, slotKey))
        updateGroupSummary(context)
    }

    private fun notifId(medId: String, slotKey: String?): Int =
        ("n" + medId + (slotKey ?: "prn")).hashCode()

    /**
     * v1.0.73（P0-3）：本机是否**真的**能用全屏 Intent。
     *
     * API 34+ 起 `USE_FULL_SCREEN_INTENT` 是「按应用授予」的 appop：未授予时
     * `setFullScreenIntent` 会被系统静默忽略（不报错、不异常），因此投递前必须先问能力，
     * 否则「末级强提醒」会一路静默降级成普通横幅而无人知晓。
     * 34 以下该权限安装即授予，无需检查。
     */
    private fun canUseFullScreen(context: Context): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 34) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return runCatching { nm.canUseFullScreenIntent() }.getOrDefault(false)
    }

    // ======================= v1.0.59 B5：三源提醒通知 =======================
    //
    // 通知点击仅打开 MainActivity（落到首页），用户自行导航到对应 tab——
    // 复诊在「健康」tab、BASDAI 在「症状」tab、运动在「运动」tab。
    // 刻意不做 intent extras 路由：避免给 MainActivity 加状态机，破坏既有简洁性。

    /** 复诊提醒。phase = "prep" 提前 1 天准备清单 / "day" 当日复诊。 */
    fun postCheckupReminder(
        context: Context,
        nextDate: String,
        phase: String,
        silent: Boolean = false,
    ) {
        if (!canPost(context)) return
        val open = openMainActivity(context, "chk|$nextDate|$phase")
        val title = if (phase == "prep")
            context.getString(R.string.notif_checkup_prep_title)
        else context.getString(R.string.notif_checkup_day_title)
        val text = if (phase == "prep")
            context.getString(R.string.notif_checkup_prep_text, nextDate)
        else context.getString(R.string.notif_checkup_day_text, nextDate)
        val channel = if (silent) CHANNEL_REMINDER_SILENT else CHANNEL_CHECKUP
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setGroup(GROUP_REMINDERS)
            .build()
        postNotification(context, notifIdCheckup(nextDate, phase), n)
        updateGroupSummary(context)
    }

    /** BASDAI 评估提醒。escalation: 0 首次 / 1-2 重复提醒（文案加急）。 */
    fun postBasdaiReminder(
        context: Context,
        dueDate: String,
        escalation: Int,
        silent: Boolean = false,
    ) {
        if (!canPost(context)) return
        val open = openMainActivity(context, "bas|$dueDate|$escalation")
        val title = if (escalation > 0)
            context.getString(R.string.notif_basdai_escalated_title)
        else context.getString(R.string.notif_basdai_title)
        val text = if (escalation > 0)
            context.getString(R.string.notif_basdai_escalated_text)
        else context.getString(R.string.notif_basdai_text)
        val channel = if (silent) CHANNEL_REMINDER_SILENT else CHANNEL_QUESTIONNAIRE
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setGroup(GROUP_REMINDERS)
            .build()
        postNotification(context, notifIdBasdai(dueDate, escalation), n)
        updateGroupSummary(context)
    }

    /** 运动提醒。escalation: 0 首次 / 1-2 重复提醒（文案加急）。 */
    fun postExerciseReminder(
        context: Context,
        date: String,
        escalation: Int,
        silent: Boolean = false,
    ) {
        if (!canPost(context)) return
        val open = openMainActivity(context, "exc|$date|$escalation")
        val title = if (escalation > 0)
            context.getString(R.string.notif_exercise_escalated_title)
        else context.getString(R.string.notif_exercise_title)
        val text = if (escalation > 0)
            context.getString(R.string.notif_exercise_escalated_text)
        else context.getString(R.string.notif_exercise_text)
        val channel = if (silent) CHANNEL_REMINDER_SILENT else CHANNEL_EXERCISE
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setGroup(GROUP_REMINDERS)
            .build()
        postNotification(context, notifIdExercise(date, escalation), n)
        updateGroupSummary(context)
    }

    fun cancelCheckup(context: Context, nextDate: String, phase: String) {
        NotificationManagerCompat.from(context).cancel(notifIdCheckup(nextDate, phase))
        updateGroupSummary(context)
    }

    fun cancelBasdai(context: Context, dueDate: String, escalation: Int) {
        NotificationManagerCompat.from(context).cancel(notifIdBasdai(dueDate, escalation))
        updateGroupSummary(context)
    }

    fun cancelExercise(context: Context, date: String, escalation: Int) {
        NotificationManagerCompat.from(context).cancel(notifIdExercise(date, escalation))
        updateGroupSummary(context)
    }

    /**
     * 补剂提醒（v1.2.4）。
     *
     * 文案带**剂量快照**（[dose]）：补剂提醒最容易失效的方式是「用户不记得该吃多少」——
     * 通知里直接给出剂量，用户不必为了看一眼剂量去开应用。剂量为空时退回不带剂量的句式。
     *
     * 图标沿用 `ic_stat_pill`：补剂与用药在状态栏上是同一类东西，不需要第二枚图标。
     */
    fun postSupplementReminder(
        context: Context,
        supId: String,
        name: String,
        dose: String,
        date: String,
        time: String,
        silent: Boolean = false,
    ) {
        if (!canPost(context)) return
        val open = openMainActivity(context, "sup|$date|$time")
        val title = context.getString(R.string.notif_supplement_title)
        val text = if (dose.isBlank()) context.getString(R.string.notif_supplement_text, name)
        else context.getString(R.string.notif_supplement_text_dose, name, dose)
        val channel = if (silent) CHANNEL_REMINDER_SILENT else CHANNEL_SUPPLEMENT
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setGroup(GROUP_REMINDERS)
            .build()
        postNotification(context, notifIdSupplement(supId, date, time), n)
        updateGroupSummary(context)
    }

    fun cancelSupplement(context: Context, supId: String, date: String, time: String) {
        NotificationManagerCompat.from(context).cancel(notifIdSupplement(supId, date, time))
        updateGroupSummary(context)
    }

    /**
     * v1.0.62 C11：测试提醒通知——用于「提醒可靠性自检」的端到端链路验证。
     *
     * 刻意**不归入 `ashkb_reminders` 组**：它是自检的一次性通知，不参与提醒折叠统计。
     */
    fun postTestReminder(context: Context, silent: Boolean = false) {
        if (!canPost(context)) return
        val open = openMainActivity(context, "test")
        val channel = if (silent) CHANNEL_REMINDER_SILENT else CHANNEL_SYS
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(context.getString(R.string.notif_test_title))
            .setContentText(context.getString(R.string.notif_test_text))
            .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        postNotification(context, NOTIF_ID_TEST, n)
    }

    /**
     * v1.0.66 B6a：锁屏紧急信息——**常驻**。
     *
     * `setOngoing(true)` 使其不可被划掉（避免家人误清）；
     * 通道为 IMPORTANCE_LOW，故不响不震（常驻卡不是"提醒"）。
     * 刻意**不归入提醒折叠组**——它不是待处理提醒。
     *
     * **未发布（审查报告 §十 第 4 问）：锁屏可见性由 PUBLIC 改为 PRIVATE + `setPublicVersion`。**
     *
     * 原来整张卡在锁屏上明文可见（血型 / 诊断 / 过敏 / 用药 / 家属与医生电话）。那个取舍
     * 只在「手机在救命的人手里」成立；同一张卡在通勤地铁、办公桌上同样亮着，等于把诊断与
     * 家属电话广播给任何路过的人。改成 PRIVATE 后：
     *  - 锁屏只显示 [R.string.dom_lock_public_title] / [R.string.dom_lock_public_text] 两串
     *    **不含任何用户数据**的固定文案——既不泄露病情，也仍然告诉捡到手机的人「这里有急救信息」；
     *  - 解锁后（或通知栏下拉）看到的仍是完整内容，急救可用性不减；
     *  - `setPublicVersion` 的点击沿用主通知的 contentIntent，故不解锁时点一下也会跳到解锁界面。
     *
     * ⚠️ 小米实测结论仍然适用（见 [ensureChannels] 注释）：MIUI/HyperOS 的每通道锁屏可见性
     * 存在它自己的存储里，AOSP 侧的 `lockscreenVisibility` 不生效也不回写。因此这条改动的
     * 实际效果在 MIUI 上取决于系统侧「在锁定屏幕上」的设置；本改动保证 AOSP 行为正确。
     */
    fun postLockscreenEmergencyCard(context: Context, title: String, lines: List<String>) {
        if (!canPost(context)) return
        val open = openMainActivity(context, "emergency_lockscreen")
        val body = lines.joinToString("\n")
        val n = NotificationCompat.Builder(context, CHANNEL_EMERGENCY_LOCKSCREEN)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(title)
            .setContentText(lines.firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(lockscreenPublicVersion(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
        postNotification(context, NOTIF_ID_EMERGENCY_CARD, n)
    }

    /**
     * 锁屏上真正露出的那一版：**只有两句固定文案，不含任何用户数据**。
     *
     * 刻意不设 contentIntent / group / style——系统在展示 publicVersion 时会以主通知为准，
     * 这里多设一次只是增加两处需要同步维护的状态，没有收益。
     */
    private fun lockscreenPublicVersion(context: Context): Notification =
        NotificationCompat.Builder(context, CHANNEL_EMERGENCY_LOCKSCREEN)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(context.getString(R.string.dom_lock_public_title))
            .setContentText(context.getString(R.string.dom_lock_public_text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()

    fun cancelLockscreenEmergencyCard(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIF_ID_EMERGENCY_CARD) }
    }

    /**
     * v1.0.68 C8a：久坐起身提醒。
     *
     * 固定 ID（单条覆盖）：几次提醒在通知栏里叠成一堆没有意义；
     * 清掉旧的一条、换成新的时刻即可。
     */
    fun postSedentaryReminder(context: Context, silent: Boolean = false) {
        if (!canPost(context)) return
        val open = openMainActivity(context, "sedentary")
        val channel = if (silent) CHANNEL_REMINDER_SILENT else CHANNEL_SEDENTARY
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(context.getString(R.string.notif_sedentary_title))
            .setContentText(context.getString(R.string.notif_sedentary_text))
            .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        postNotification(context, NOTIF_ID_SEDENTARY, n)
    }

    /**
     * v1.0.77（批次 3b）：**漏服补发**——昨天有 N 剂未记录的汇总提醒（一条，不逐剂发）。
     *
     * 通道**复用现有的**，不新建：新建通道在系统里等于又让用户授权 / 重新调一遍重要性，
     * 而这条通知本来就是用药提醒的一种（未记录 = 没打卡）。
     *  · 正常时段 → [CHANNEL_MED]（用户已有的「用药提醒」，重要级别高、有声音）；
     *  · 免打扰时段 → [CHANNEL_REMINDER_SILENT]（v1.0.60 B8 的静默通道：不响不震、通知栏仍可见）。
     * 与用药提醒同样归入 [GROUP_REMINDERS]，多条提醒会被折叠统计（不会各自刷屏）。
     *
     * 通知 id **固定**（[NOTIF_ID_MISSED_DOSES]）：同一天重复调用只更新同一条。
     * 点击只进应用（MainActivity 落到首页）——补记入口在今日页的「昨天未记录」卡上，
     * 刻意不做 intent 路由（同三源提醒的取舍：不给 MainActivity 加状态机）。
     *
     * @return 是否真的投递了（未授予通知权限时为 false——调用方据此决定要不要记「今天已提醒」，
     *   免得权限补授之后这条提醒被那次失败静默吃掉）
     */
    fun postMissedDoses(context: Context, count: Int, medNames: List<String>): Boolean {
        if (!canPost(context)) return false
        val silent = isInDndNow(context)
        val channel = if (silent) CHANNEL_REMINDER_SILENT else CHANNEL_MED
        val names = medNames.joinToString(context.getString(R.string.ui_list_separator))
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_pill)
            .setContentTitle(context.getString(R.string.notif_missed_doses_title, count))
            .setContentText(context.getString(R.string.notif_missed_doses_text, names))
            .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openMainActivity(context, "missed_doses"))
            .setGroup(GROUP_REMINDERS)
            .build()
        // 真发不出去（权限/开关）时返回 false——调用方据此不记「今天已提醒」
        if (!postNotification(context, NOTIF_ID_MISSED_DOSES, n)) return false
        updateGroupSummary(context)
        return true
    }

    private fun openMainActivity(context: Context, key: String): PendingIntent =
        PendingIntent.getActivity(
            context, key.hashCode(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** 三源 notifId 用前缀分隔，防与用药通知撞 ID。 */
    private fun notifIdCheckup(nextDate: String, phase: String): Int =
        ("n_chk|$nextDate|$phase").hashCode()

    private fun notifIdBasdai(dueDate: String, escalation: Int): Int =
        ("n_bas|$dueDate|$escalation").hashCode()

    private fun notifIdExercise(date: String, escalation: Int): Int =
        ("n_exc|$date|$escalation").hashCode()

    /**
     * v1.2.4：补剂通知 ID 必须含 `supId`——同一天里两支补剂可以设成**同一个时刻**，
     * 只按 date+time 生成 ID 会让后发的那条覆盖前一条（用户只看得到其中一支）。
     */
    private fun notifIdSupplement(supId: String, date: String, time: String): Int =
        ("n_sup|$supId|$date|$time").hashCode()
}
