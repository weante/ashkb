package com.ashkb.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.ashkb.app.ui.theme.AshkbTheme
import com.ashkb.app.ui.theme.Spacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * v1.0.61 B9：升级链末级「强提醒」的全屏界面。
 *
 * 由 [com.ashkb.app.reminder.NotificationHelper.postMedReminder] 以
 * `fullScreenIntent` 拉起——设备锁屏时可直接唤醒亮屏并覆盖锁屏，
 * 让「连续两次未确认」的用药提醒真正落到用户眼前（漏服的最后一道防线）。
 *
 * 设计要点：
 *  - `showWhenLocked` + `turnScreenOn`：锁屏可见 + 点亮屏幕（minSdk 26 → 需 API 27+ 的
 *    编程接口；27 以下由 Manifest 属性兜底，实际影响可忽略）
 *  - `taskAffinity=""` + `excludeFromRecents`：独立任务栈、不进最近任务，
 *    处理完 `finish()` 直接回到用户原本的界面
 *  - v1.3.3（审查 A6）：用 `lifecycleScope` 而不是每次点击新建 `SupervisorJob` 协程；
 *    「已服用 / 稍后」**先完成写库 / snooze，成功才取消通知并 finish()**——
 *    此前点击即 finish，写库在无人持有的协程里跑，数据库忙或异常时界面和通知都消失，
 *    这次剂量就彻底丢了。现在失败保留界面并显示错误，用户可重试。
 */
class ReminderFullScreenActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyLockScreenFlags()
        renderFromIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        renderFromIntent(intent)
    }

    private fun applyLockScreenFlags() {
        // minSdk 31 ⇒ API 27 的 setShowWhenLocked / setTurnScreenOn 恒可用，无需版本守卫
        setShowWhenLocked(true)
        setTurnScreenOn(true)
    }

    private fun renderFromIntent(intent: Intent?) {
        val medId = intent?.getStringExtra(EXTRA_MED_ID)
        val slotKey = intent?.getStringExtra(EXTRA_SLOT_KEY)
        val slotTime = intent?.getStringExtra(EXTRA_SLOT_TIME)
        // v1.0.73（P1-4）：槽位所属日期——「已服用」要写回那一天；「稍后」用它排 snooze
        val slotDate = intent?.getStringExtra(EXTRA_SLOT_DATE)
            ?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }

        setContent {
            AshkbTheme {
                StrongReminderScreen(
                    medId = medId,
                    slotKey = slotKey,
                    slotTime = slotTime,
                    slotDate = slotDate,
                    scope = this@ReminderFullScreenActivity.lifecycleScope,
                    onDone = { finish() },
                )
            }
        }
    }

    companion object {
        const val EXTRA_MED_ID = "med_id"
        const val EXTRA_SLOT_KEY = "slot_key"
        const val EXTRA_SLOT_TIME = "slot_time"

        /** v1.0.73（P1-4）：槽位所属日期（ISO），跨零点打卡据此写回原槽位那天。 */
        const val EXTRA_SLOT_DATE = "slot_date"
    }
}


/**
 * v1.3.3（审查 A6）：强提醒动作的提交状态（忙闲 / 错误）与协程。
 * 写库 / 排 snooze 成功才取消通知并关闭；失败保留界面，给用户重试机会。
 */
private class StrongReminderActionRunner(
    private val context: Context,
    private val scope: CoroutineScope,
    private val medId: String?,
    private val slotKey: String?,
    private val slotTime: String?,
    private val slotDate: java.time.LocalDate?,
    private val onDone: () -> Unit,
) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /**
     * @param cancelFuture 「已服用」成功时是否撤掉该槽位后续升级重查与 snooze。
     *   v1.3.17（P3-11）：旧实现只撤通知栏，RSide 的 +30 / +60 闹钟仍会空跑一次；
     *   「稍后」则必须保留后续重查，所以由调用点显式区分。
     */
    fun submit(action: suspend () -> Unit) = dispatch(action, cancelFuture = false)

    /** 「已服用」成功后额外撤该槽位后续升级重查；「稍后」必须保留后续重查，走 [submit]。 */
    fun submitTaken(action: suspend () -> Unit) = dispatch(action, cancelFuture = true)

    private fun dispatch(action: suspend () -> Unit, cancelFuture: Boolean) {
        if (busy) return
        busy = true
        error = null
        scope.launch(Dispatchers.IO) {
            val result = runCatching { action() }
            withContext(Dispatchers.Main) {
                busy = false
                if (result.isFailure) {
                    error = context.getString(R.string.strong_reminder_action_failed)
                } else {
                    if (cancelFuture) {
                        medId?.let { id ->
                            runCatching {
                                com.ashkb.app.reminder.ReminderScheduler.cancelSlotFuture(
                                    context, id, slotKey, slotTime,
                                    slotDate ?: java.time.LocalDate.now(),
                                )
                            }
                        }
                    }
                    medId?.let {
                        runCatching { com.ashkb.app.reminder.NotificationHelper.cancel(context, it, slotKey) }
                    }
                    onDone()
                }
            }
        }
    }
}

/** v1.3.3（审查 A6）：「已服用」——写回该槽位所属日期，找不到药物视为失败。 */
private suspend fun performTaken(
    context: Context,
    medId: String?,
    slotKey: String?,
    slotTime: String?,
    slotDate: java.time.LocalDate?,
) {
    val app = context.applicationContext as? AshkbApplication ?: error("application unavailable")
    val id = requireNotNull(medId) { "medId missing" }
    require(app.medicationRepository.checkInByMedId(id, slotKey, slotTime, slotDate)) {
        "medication not found: $id"
    }
}

/**
 * v1.3.3（审查 A6）：「稍后」真排一次 snooze（默认 +15 分钟，「仍未确认」文案、不升级全屏、不再上链）。
 * v1.0.73（P1-2）：esc=2 已是升级链末级，不能再只 finish()——那样该次剂量此后再也不会被提醒。
 */
private fun performLater(
    context: Context,
    medId: String?,
    slotKey: String?,
    slotTime: String?,
    slotDate: java.time.LocalDate?,
) {
    val id = requireNotNull(medId) { "medId missing" }
    com.ashkb.app.reminder.ReminderScheduler.scheduleSnooze(
        context, id, slotKey, slotTime, slotDate ?: java.time.LocalDate.now(),
    )
}

@Composable
private fun StrongReminderScreen(
    medId: String?,
    slotKey: String?,
    slotTime: String?,
    slotDate: java.time.LocalDate?,
    scope: CoroutineScope,
    onDone: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var medName by remember { mutableStateOf("") }
    var medDose by remember { mutableStateOf("") }
    // v1.2.22（F2）：药名隐私——用户在「我的 → 提醒设置」里关掉后，锁屏上不再出现药名与剂量。
    // 读一次配置即可（开关变了下次提醒生效），不订阅 prefs 变化。
    val showMedication = remember {
        com.ashkb.app.data.repo.ReminderConfigRepository(context).strongReminderShowMedication()
    }
    val runner = remember(scope) {
        StrongReminderActionRunner(context, scope, medId, slotKey, slotTime, slotDate, onDone)
    }

    LaunchedEffect(medId) {
        if (medId == null) return@LaunchedEffect
        runCatching {
            val app = context.applicationContext as? AshkbApplication ?: return@runCatching
            val med = app.medicationRepository.medicationById(medId)
            medName = med?.name ?: ""
            medDose = med?.dose ?: ""
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(Spacing.xl),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StrongReminderHeader(medName, medDose, showMedication, slotTime, runner.error)
            Spacer(Modifier.height(Spacing.xl))
            StrongReminderButtons(
                enabled = !runner.busy,
                onTaken = { runner.submitTaken { performTaken(context, medId, slotKey, slotTime, slotDate) } },
                onLater = { runner.submit { performLater(context, medId, slotKey, slotTime, slotDate) } },
            )
        }
    }
}

@Composable
private fun StrongReminderHeader(
    medName: String,
    medDose: String,
    showMedication: Boolean,
    slotTime: String?,
    error: String?,
) {
    Text(
        stringResource(R.string.strong_reminder_heading),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(Spacing.xl))
    // v1.2.22（F2）：掩码时只写「该服药了」，不写药名与剂量。
    val medLine = if (com.ashkb.app.domain.StrongReminderPrivacy.maskMedication(showMedication)) {
        ""
    } else {
        com.ashkb.app.domain.StrongReminderPrivacy.medicationLine(medName, medDose)
    }
    if (medLine.isNotBlank()) {
        Text(medLine, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    }
    if (!slotTime.isNullOrBlank()) {
        Spacer(Modifier.height(Spacing.sm))
        Text(
            stringResource(R.string.strong_reminder_time_hint, slotTime),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (error != null) {
        Spacer(Modifier.height(Spacing.sm))
        Text(
            error,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
    }
}

@Composable
private fun StrongReminderButtons(enabled: Boolean, onTaken: () -> Unit, onLater: () -> Unit) {
    Button(
        enabled = enabled,
        onClick = onTaken,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
    ) {
        // v1.2.8：改用 onError 而不是写死的 Color.White。新配色的深色 error
        // 是**高明度红** 0xFFF2A0A9，白字压在上面只有 2.02:1（远低于 AA）；
        // onError（深色 0xFF4A0010）是 7.99:1，浅色下同样是白字（5.82:1）。
        Text(
            stringResource(R.string.strong_reminder_taken),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onError,
        )
    }
    Spacer(Modifier.height(Spacing.md))
    OutlinedButton(
        enabled = enabled,
        onClick = onLater,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(28.dp),
    ) {
        Text(stringResource(R.string.strong_reminder_later), style = MaterialTheme.typography.titleMedium)
    }
}
