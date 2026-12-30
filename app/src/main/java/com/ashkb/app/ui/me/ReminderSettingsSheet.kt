package com.ashkb.app.ui.me

import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.ashkb.app.R
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.repo.ReminderConfigRepository
import com.ashkb.app.domain.SedentaryReminder
import com.ashkb.app.reminder.BasdaiReminderScheduler
import com.ashkb.app.reminder.CheckupReminderScheduler
import com.ashkb.app.reminder.ExerciseReminderScheduler
import com.ashkb.app.reminder.SedentaryReminderScheduler
import com.ashkb.app.ui.ReminderNotice
import com.ashkb.app.ui.theme.Spacing
import com.ashkb.app.ui.theme.Size
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * v1.0.59 B5：多源提醒设置面板。
 *
 * 三源开关（复诊 / 运动）+ BASDAI 评估周期单选。每次变更即时写入
 * [ReminderConfigRepository] 并在 IO 协程内重排对应源提醒——与 BootReceiver /
 * AshkbApplication 的 reschedule 口径完全一致（开关关闭则 cancelAllFuture）。
 *
 * 不做跨源联动：三源独立，互不影响。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSettingsSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cfg = remember { ReminderConfigRepository(context) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var checkup by rememberSaveable { mutableStateOf(cfg.checkupEnabled()) }
    var exercise by rememberSaveable { mutableStateOf(cfg.exerciseEnabled()) }
    var basdaiCycle by rememberSaveable { mutableLongStateOf(cfg.basdaiCycleDays()) }
    // v1.0.60 B8：免打扰时段
    var dndEnabled by rememberSaveable { mutableStateOf(cfg.dndEnabled()) }
    var dndStart by rememberSaveable { mutableStateOf(cfg.dndStart()) }
    var dndEnd by rememberSaveable { mutableStateOf(cfg.dndEnd()) }
    // v1.0.68 C8a：久坐起身提醒
    var sedentary by rememberSaveable { mutableStateOf(cfg.sedentaryEnabled()) }
    var sedentaryInterval by rememberSaveable { mutableIntStateOf(cfg.sedentaryIntervalMin()) }
    // v1.2.22（F2）：末级强提醒（全屏）的药名隐私开关
    var strongShowMedication by rememberSaveable { mutableStateOf(cfg.strongReminderShowMedication()) }
    // v1.3.3（审查 A3 / D5）：注射漏服补注窗口（小时）
    var missedInjWindow by rememberSaveable { mutableLongStateOf(cfg.missedInjectionWindowHours()) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        // v1.2.15（外部审查 §U-2）：原先没有滚动。这一页在小屏 + 大字号下会把最底下的
        // 「关闭」按钮挤出弹层外——而弹层里没有别的出口（不能点外部关闭会丢未确认的改动感）。
        // 这里本来就不该有输入框：起止时间是系统 TimePickerDialog，所以只加滚动、不加 IME 避让。
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                stringResource(R.string.reminder_settings_title),
                style = MaterialTheme.typography.titleMedium,
            )

            // ---- 复诊提醒开关 ----
            SettingSwitchRow(
                title = stringResource(R.string.reminder_checkup_switch),
                checked = checkup,
                onCheckedChange = { v ->
                    checkup = v
                    cfg.setCheckupEnabled(v)
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            val db = AppDatabase.get(context)
                            val records = db.checkupRecordDao().listAll()
                            if (v) {
                                // v1.2.11（缺陷工单 B09）：开关已保存，但若提醒没排上必须当场知道
                                // ——否则「开关是开的、闹钟一条没有」只能在等不到提醒时才发现。
                                val report = CheckupReminderScheduler.rescheduleAll(
                                    context, records, LocalDate.now(), LocalDateTime.now(),
                                )
                                ReminderNotice.postIfFailed(context, report)
                            } else {
                                CheckupReminderScheduler.cancelAllFuture(context, records)
                            }
                        }
                    }
                },
            )

            // ---- 运动提醒开关 ----
            SettingSwitchRow(
                title = stringResource(R.string.reminder_exercise_switch),
                checked = exercise,
                onCheckedChange = { v ->
                    exercise = v
                    cfg.setExerciseEnabled(v)
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            if (v) {
                                val db = AppDatabase.get(context)
                                // v1.2.11（缺陷工单 B09）：同上，开关已保存但提醒没排上要可见。
                                val plan = db.exercisePlanDao().active()
                                val hasLogged = db.exerciseLogDao()
                                    .byDate(LocalDate.now().toString()).isNotEmpty()
                                val report = ExerciseReminderScheduler.rescheduleAll(
                                    context, plan, hasLogged, LocalDate.now(), LocalDateTime.now(),
                                )
                                ReminderNotice.postIfFailed(context, report)
                            } else {
                                ExerciseReminderScheduler.cancelAllFuture(context, LocalDate.now())
                            }
                        }
                    }
                },
            )

            // ---- v1.0.60 B8：免打扰时段 ----
            SettingSwitchRow(
                title = stringResource(R.string.reminder_dnd_switch),
                subtitle = stringResource(R.string.reminder_dnd_subtitle),
                checked = dndEnabled,
                onCheckedChange = { v ->
                    dndEnabled = v
                    cfg.setDndEnabled(v)
                    // 只改 prefs，无需重排闹钟——Receiver 触发时实时读 DND 配置
                },
            )
            if (dndEnabled) {
                DndTimeRow(
                    label = stringResource(R.string.reminder_dnd_start),
                    value = dndStart,
                    onPicked = { dndStart = it; cfg.setDndStart(it) },
                )
                DndTimeRow(
                    label = stringResource(R.string.reminder_dnd_end),
                    value = dndEnd,
                    onPicked = { dndEnd = it; cfg.setDndEnd(it) },
                )
            }

            // ---- v1.0.68 C8a：久坐起身提醒 ----
            SettingSwitchRow(
                title = stringResource(R.string.reminder_sedentary_switch),
                subtitle = stringResource(R.string.reminder_sedentary_note),
                checked = sedentary,
                onCheckedChange = { v ->
                    sedentary = v
                    cfg.setSedentaryEnabled(v)
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            // v1.2.11（缺陷工单 B09）：这两处原先连 `runCatching` 都没有——重排异常
                            // 会直接抛进 scope.launch（协程里未捕获的异常会终止进程）。现在失败留档 + 提示。
                            val report = SedentaryReminderScheduler.rescheduleAll(context)
                            ReminderNotice.postIfFailed(context, report)
                        }
                    }
                },
            )
            if (sedentary) {
                Text(stringResource(R.string.reminder_sedentary_interval_label), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SedentaryReminder.INTERVAL_CHOICES.forEach { min ->
                        FilterChip(
                            selected = sedentaryInterval == min,
                            onClick = {
                                sedentaryInterval = min
                                cfg.setSedentaryIntervalMin(min)
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        // v1.2.11（缺陷工单 B09）：同上。
                                        val report = SedentaryReminderScheduler.rescheduleAll(context)
                                        ReminderNotice.postIfFailed(context, report)
                                    }
                                }
                            },
                            label = {
                                Text(
                                    stringResource(
                                        if (min == 30) R.string.reminder_sedentary_interval_30
                                        else R.string.reminder_sedentary_interval_45,
                                    ),
                                )
                            },
                        )
                    }
                }
                // 活动时段本版固定 9:00–18:00（配置项已在 ReminderConfigRepository 备好，
                // 后续加时间选择器即可；此处只读展示，避免误以为可改）
                Text(
                    stringResource(
                        R.string.reminder_sedentary_window_value,
                        cfg.sedentaryStartHour(), cfg.sedentaryEndHour(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ---- v1.2.22（F2）：末级强提醒的锁屏隐私 ----
            // 放在 BASDAI 周期之前、久坐之后：它属于「强提醒」这一组，和锁屏/全屏相关，
            // 不跟「复诊/运动/DND/久坐」这些普通提醒开关混在一起读。
            SettingSwitchRow(
                title = stringResource(R.string.reminder_strong_privacy_switch),
                subtitle = stringResource(R.string.reminder_strong_privacy_subtitle),
                checked = strongShowMedication,
                onCheckedChange = { v ->
                    strongShowMedication = v
                    cfg.setStrongReminderShowMedication(v)
                    // 只改 prefs，无需重排闹钟——强提醒是否带药名在投递那一刻读配置
                },
            )

            // ---- v1.3.3（审查 A3 / D5）：注射漏服补注窗口 ----
            // 只改 prefs，无需重排闹钟——漏服指引在弹窗展示那一刻读配置
            MissedInjectionWindowSection(
                selected = missedInjWindow,
                onSelect = { hours ->
                    missedInjWindow = hours
                    cfg.setMissedInjectionWindowHours(hours)
                },
            )

            // ---- BASDAI 评估周期 ----
            Text(
                stringResource(R.string.reminder_basdai_cycle_label),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = Spacing.sm),
            )
            Column(Modifier.selectableGroup()) {
                ReminderConfigRepository.CYCLE_CHOICES.forEach { days ->
                    val labelRes = when (days) {
                        1L -> R.string.reminder_basdai_cycle_1
                        7L -> R.string.reminder_basdai_cycle_7
                        else -> R.string.reminder_basdai_cycle_30
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = Size.touchMin)
                            .selectable(
                                selected = basdaiCycle == days,
                                role = Role.RadioButton,
                                onClick = {
                                    basdaiCycle = days
                                    cfg.setBasdaiCycleDays(days)
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            val db = AppDatabase.get(context)
                                            // v1.2.11（缺陷工单 B09）：周期已保存，但提醒没排上要可见。
                                            val report = BasdaiReminderScheduler.rescheduleAll(
                                                context, db.basdaiDao().latest(), days,
                                                LocalDate.now(), LocalDateTime.now(),
                                            )
                                            ReminderNotice.postIfFailed(context, report)
                                        }
                                    }
                                },
                            )
                            .padding(vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        RadioButton(
                            selected = basdaiCycle == days,
                            onClick = null,
                        )
                        Text(stringResource(labelRes), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            Spacer(Modifier.height(Spacing.sm))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.common_close)) }
        }
    }
}

/** v1.3.3（审查 A3 / D5）：注射漏服补注窗口选择（24 / 48 / 72 小时）。 */
@Composable
private fun MissedInjectionWindowSection(selected: Long, onSelect: (Long) -> Unit) {
    Text(
        stringResource(R.string.reminder_missed_inj_window_label),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = Spacing.sm),
    )
    Text(
        stringResource(R.string.reminder_missed_inj_window_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        ReminderConfigRepository.MISSED_INJ_WINDOW_CHOICES.forEach { hours ->
            FilterChip(
                selected = selected == hours,
                onClick = { onSelect(hours) },
                label = {
                    Text(
                        stringResource(
                            when (hours) {
                                24L -> R.string.reminder_missed_inj_window_24
                                72L -> R.string.reminder_missed_inj_window_72
                                else -> R.string.reminder_missed_inj_window_48
                            },
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Size.touchMin)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** v1.0.60 B8：免打扰起止时间选择行，点击弹出系统 TimePickerDialog。 */
@Composable
private fun DndTimeRow(label: String, value: String, onPicked: (String) -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs)
            .clickable {
                val parts = value.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull() ?: 22
                val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        onPicked(String.format(Locale.US, "%02d:%02d", hour, minute))
                    },
                    h, m, true,
                ).show()
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
