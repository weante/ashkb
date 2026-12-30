package com.ashkb.app.ui.exercise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.saveable.rememberSaveable
import com.ashkb.app.ui.components.AshkbTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale

import com.ashkb.app.R
import com.ashkb.app.data.entity.ExerciseLog
import com.ashkb.app.domain.ClinicalThresholds
import com.ashkb.app.domain.ExerciseEngine
import com.ashkb.app.domain.PostureAdvice
import com.ashkb.app.domain.ResText
import com.ashkb.app.ui.components.AlertBanner
import com.ashkb.app.ui.components.DisclaimerNote
import com.ashkb.app.ui.components.DividerList
import com.ashkb.app.ui.components.EmptyState
import com.ashkb.app.ui.components.NavRow
import com.ashkb.app.ui.components.ScreenTopBar
import com.ashkb.app.ui.components.SectionCard
import com.ashkb.app.ui.components.StatTile
import com.ashkb.app.ui.components.StatusChip
import com.ashkb.app.ui.components.stackStatGrid
import com.ashkb.app.ui.knowledge.KbDetailDialog
import com.ashkb.app.ui.theme.Size
import com.ashkb.app.ui.theme.Spacing
import com.ashkb.app.ui.theme.StatusTone
import com.ashkb.app.ui.theme.accent
import com.ashkb.app.ui.theme.colors
import com.ashkb.app.ui.theme.container

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseScreen(vm: ExerciseViewModel, onOpenPlans: () -> Unit, onBack: () -> Unit) {
    // v1.2.18（性能 · 深层 Flow 下沉）：根部只留当日处方 UiState 这一路——
    // 黑榜拦截区与处方列表都由它驱动，且它本身是 combine(library, profile) 的结果。
    // yesterdaySymptom / warmup 下沉进 PrescriptionHeroHost；todayLogs / feedbackPending
    // 下沉进各自的区块。此前任一路变化（例如打一次卡）都会让整页五个区块一起重组。
    val ui by vm.uiState.collectAsStateWithLifecycle()

    var checkInTarget by remember { mutableStateOf<ExerciseEngine.ExerciseCard?>(null) }
    var feedbackTarget by remember { mutableStateOf<ExerciseLog?>(null) }
    // v1.0.80（批次 6）：待修改的打卡（null = 未打开）
    var logEdit by remember { mutableStateOf<ExerciseLog?>(null) }
    var kbDetail by remember { mutableStateOf<com.ashkb.app.data.entity.KbEntry?>(null) }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(title = stringResource(R.string.exercise_today_title), onBack = onBack)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = Spacing.lg, end = Spacing.lg,
                top = Spacing.md, bottom = Spacing.md,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // ---- 黑榜拦截区：安全信息必须先看到，置于处方之前（方案 §10.5） ----
            items(ui.blocked, key = { "blocked-${it.entry.id}" }) { card ->
                AlertBanner(
                    tone = StatusTone.Danger,
                    icon = Icons.Rounded.Block,
                    title = card.entry.title,
                    body = stringResource(
                        R.string.ui_exercise_blocked_body,
                        card.movements.joinToString(stringResource(R.string.ui_list_separator)),
                        card.hintText(),
                    ),
                    actionLabel = stringResource(R.string.knowledge_view_entry),
                    onAction = { kbDetail = card.entry },
                )
            }

            // ---- 当日处方 hero：大号结论 + 分期色带 + 判读依据 ----
            item {
                PrescriptionHeroHost(vm = vm, ui = ui)
            }

            // ---- B7 入口：周期康复计划（4–12 周按周递进的模板与完成度） ----
            item {
                NavRow(
                    icon = Icons.Rounded.EventNote,
                    title = stringResource(R.string.plans_title),
                    subtitle = stringResource(R.string.plans_entry_sub),
                    onClick = onOpenPlans,
                )
            }

            // ---- R21 次日反馈待填 ----
            item {
                PendingFeedbackSection(vm = vm, onFill = { feedbackTarget = it })
            }

            // ---- 今日已打卡 ----
            item {
                TodayLogsSection(vm = vm, onEdit = { logEdit = it })
            }

            // ---- 今日处方（红榜） ----
            if (ui.plan.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Schedule,
                        title = stringResource(R.string.exercise_none_today),
                        body = stringResource(R.string.exercise_no_stage_hint),
                    )
                }
            } else {
                item {
                    Text(stringResource(R.string.exercise_today_prescription), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.exercise_filter_rule_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(ui.plan, key = { it.entry.id }) { card ->
                    PlanCard(
                        card = card,
                        onCheckIn = { checkInTarget = card },
                        onDetail = { kbDetail = card.entry },
                    )
                }
            }

            item { Spacer(Modifier.height(Spacing.xxl)) }
        }
    }

    checkInTarget?.let { card ->
        CheckInDialog(
            excName = card.entry.title,
            defaultDuration = null,
            onConfirm = { duration, intensity, note ->
                vm.checkIn(card, duration, intensity, note)
                checkInTarget = null
            },
            onDismiss = { checkInTarget = null },
        )
    }

    feedbackTarget?.let { log ->
        FeedbackSheet(
            excName = log.excName,
            onSave = { pain, stiffness, soreness, note ->
                vm.saveFeedback(log.id, pain, stiffness, soreness, note)
                feedbackTarget = null
            },
            onDismiss = { feedbackTarget = null },
        )
    }

    // v1.0.80（批次 6）：修改 / 删除打卡（表单内可删；删除会重排提醒，见 ExerciseViewModel.deleteLog）
    logEdit?.let { log ->
        ExerciseLogEditSheet(
            log = log,
            onSave = { duration, intensity, note -> vm.updateLog(log, duration, intensity, note) },
            onDelete = { vm.deleteLog(it) },
            onDismiss = { logEdit = null },
        )
    }

    kbDetail?.let { card ->
        KbDetailDialog(
            entry = card,
            today = vm.today.toString(),
            onSaveNote = { vm.saveKbNote(card.id, it) },
            onDismiss = { kbDetail = null },
        )
    }
}

/** 处方 hero：大号结论文字 + 分期状态色带 + 昨日判读依据（疼痛 / 晨僵 / 体温）+ B13 画像提示 + C8b 起床热身。 */
@Composable
private fun PrescriptionHero(
    ui: com.ashkb.app.ui.exercise.ExerciseUiState,
    yesterday: com.ashkb.app.data.entity.SymptomDaily?,
    warmup: com.ashkb.app.domain.MorningWarmup.Sequence?,
) {
    val tone = when (ui.stage) {
        "stable" -> StatusTone.Success
        "controlled" -> StatusTone.Info
        "flare" -> StatusTone.Warning
        else -> StatusTone.Neutral
    }
    val (bg, fg) = tone.colors()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = bg,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Size.heroMinHeight)
                    .padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(
                    when (ui.stage) {
                        "stable" -> stringResource(R.string.exercise_stable_prescription)
                        "controlled" -> stringResource(R.string.exercise_controlled_prescription)
                        "flare" -> stringResource(R.string.exercise_flare_prescription)
                        else -> stringResource(R.string.stage_not_set_filtered)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = fg,
                )
                Text(
                    if (ui.plan.isEmpty()) stringResource(R.string.exercise_no_recommendation)
                    else stringResource(
                        R.string.ui_exercise_today_suitable,
                        ui.plan.take(2).joinToString(stringResource(R.string.ui_list_separator)) { it.entry.title },
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    color = fg,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append(
                            when (ui.stage) {
                                "stable" -> stringResource(R.string.exercise_stable_rule_note)
                                "controlled" -> stringResource(R.string.exercise_controlled_rule_note)
                                // 未设置分期按发作期保守过滤（R1：unknown → flare）
                                else -> stringResource(R.string.exercise_flare_rule_note)
                            }
                        )
                        if (ui.cervicalInvolved) append(stringResource(R.string.exercise_cervical_marked))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = fg,
                )
            }
        }

        // 判读依据：昨日症状三项
        val pain = yesterday?.painScore
        val feverish = yesterday?.feverish == true
        val tiles = listOf(
            ExerciseStatSpec(
                label = stringResource(R.string.symptom_yesterday_pain),
                value = pain?.toString() ?: stringResource(R.string.common_not_recorded),
                unit = pain?.let { "/ 10" },
                tone = when {
                    pain == null -> StatusTone.Neutral
                    pain >= ClinicalThresholds.PAIN_SEVERE -> StatusTone.Danger
                    pain >= ClinicalThresholds.PAIN_MODERATE -> StatusTone.Warning
                    else -> StatusTone.Success
                },
            ),
            ExerciseStatSpec(
                label = stringResource(R.string.symptom_yesterday_stiffness),
                value = yesterday?.morningStiffnessMin?.toString() ?: stringResource(R.string.common_not_recorded),
                unit = yesterday?.morningStiffnessMin?.let { stringResource(R.string.common_minute_unit) },
            ),
            ExerciseStatSpec(
                label = stringResource(R.string.symptom_yesterday_fever),
                value = when {
                    yesterday?.feverTemp != null -> String.format(Locale.US, "%.1f", yesterday.feverTemp)
                    feverish -> stringResource(R.string.symptom_fever_self)
                    else -> stringResource(R.string.symptom_no_fever)
                },
                unit = yesterday?.feverTemp?.let { "℃" },
                tone = if (feverish) StatusTone.Danger else StatusTone.Neutral,
            ),
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = stackStatGrid(maxWidth, LocalDensity.current.fontScale, columns = 3)
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    tiles.forEach { tile ->
                        StatTile(tile.label, tile.value, unit = tile.unit, tone = tile.tone)
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    tiles.forEach { tile ->
                        Box(Modifier.weight(1f)) {
                            StatTile(tile.label, tile.value, unit = tile.unit, tone = tile.tone)
                        }
                    }
                }
            }
        }

        // v1.0.69 C8b：晨僵驱动的起床热身序列——动作取当日处方里的 L1 轻柔项
        // （不新造医学建议；无 L1 项时只给非处方的通用提示）
        if (warmup != null) {
            Text(
                stringResource(R.string.exercise_warmup_title),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = Spacing.sm),
            )
            Text(
                resTextOf(warmup.headline),
                style = MaterialTheme.typography.titleSmall,
            )
            if (warmup.steps.isEmpty()) {
                Text(
                    stringResource(R.string.exercise_warmup_no_l1),
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                warmup.steps.forEachIndexed { i, s ->
                    Text("${i + 1}. $s", style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(stringResource(warmup.noteRes), style = MaterialTheme.typography.bodySmall)
        }

        // v1.0.64 B13：生活方式画像驱动的个性化提示——随处方展示，不改处方本身
        // （过滤依据仍是分期与活动度；吸烟/久坐/睡眠不构成排除某项运动的依据）
        if (ui.lifestyleNotes.isNotEmpty()) {
            Text(
                stringResource(R.string.exercise_lifestyle_notes_title),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = Spacing.sm),
            )
            ui.lifestyleNotes.forEach { note ->
                Text("· ${resTextOf(note)}", style = MaterialTheme.typography.bodySmall)
            }
            DisclaimerNote()
        }

        // v1.0.70 C8c：姿势 / 睡姿建议——内容出自知识库 edu-005（NASS 体位教育），
        // 本块只做展示位拆分，不新造医学建议。
        if (PostureAdvice.shouldShow(ui.plan)) {
            Text(
                stringResource(R.string.exercise_posture_title),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = Spacing.sm),
            )
            Text(
                stringResource(R.string.exercise_posture_daily),
                style = MaterialTheme.typography.titleSmall,
            )
            PostureAdvice.DAILY.forEach { Text("· ${stringResource(it)}", style = MaterialTheme.typography.bodySmall) }
            Text(
                stringResource(R.string.exercise_posture_sleep),
                style = MaterialTheme.typography.titleSmall,
            )
            PostureAdvice.SLEEP.forEach { Text("· ${stringResource(it)}", style = MaterialTheme.typography.bodySmall) }
            Text(
                stringResource(R.string.exercise_posture_source),
                style = MaterialTheme.typography.bodySmall,
            )
            DisclaimerNote()
        }
    }
}

@Composable
private fun verdictLabel(v: String) = when (v) {
    "recommend" -> stringResource(R.string.common_recommended); "allow" -> stringResource(R.string.permission_allowed); "downgrade" -> stringResource(R.string.exercise_reduce_action); "conditional" -> stringResource(R.string.knowledge_condition_allowed); else -> v
}

private fun verdictTone(v: String) = when (v) {
    "recommend" -> StatusTone.Success
    "allow" -> StatusTone.Info
    "downgrade", "conditional" -> StatusTone.Warning
    else -> StatusTone.Neutral
}

@Composable
private fun PlanCard(
    card: ExerciseEngine.ExerciseCard,
    onCheckIn: () -> Unit,
    onDetail: () -> Unit,
) {
    val verdict = verdictLabel(card.verdict)
    SectionCard(
        title = card.entry.title,
        subtitle = buildString {
            append("${card.grade} · $verdict")
            if (card.movements.isNotEmpty()) {
                append(" · ${card.movements.joinToString(stringResource(R.string.ui_list_separator))}")
            }
        },
        action = {
            StatusChip(
                text = when (card.verdict) {
                    "recommend" -> stringResource(R.string.common_recommended); "downgrade" -> stringResource(R.string.exercise_reduce_amount); "conditional" -> stringResource(R.string.common_condition); else -> stringResource(R.string.permission_allowed)
                },
                tone = verdictTone(card.verdict),
            )
        },
    ) {
        Text(card.hintText(), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(Spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Button(onClick = onCheckIn) { Text(stringResource(R.string.exercise_checkin_short)) }
            OutlinedButton(onClick = onDetail) { Text(stringResource(R.string.common_details)) }
        }
    }
}

// ---------------------------------------------------------------------------
// 弹窗：打卡（字段少，AlertDialog）/ 次日反馈（迁 ModalBottomSheet）
// ---------------------------------------------------------------------------

@Composable
private fun CheckInDialog(
    excName: String,
    defaultDuration: Int?,
    onConfirm: (Int?, String?, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var duration by rememberSaveable { mutableStateOf(defaultDuration?.toString() ?: "") }
    var intensity by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.exercise_checkin_title, excName)) },
        text = {
            // v1.2.15（外部审查 §U-2）：打卡弹窗里有输入框，矮屏上键盘会把强度选项和保存顶出去。
            Column(
                Modifier.verticalScroll(rememberScrollState()).imePadding(),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                AshkbTextField(
                    value = duration,
                    onValueChange = { duration = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text(stringResource(R.string.exercise_duration_field)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Text(
                    stringResource(R.string.exercise_intensity_self_test),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    listOf("low" to stringResource(R.string.severity_low), "moderate" to stringResource(R.string.severity_moderate), "high" to stringResource(R.string.severity_high)).forEach { (k, l) ->
                        FilterChip(selected = intensity == k, onClick = { intensity = k }, label = { Text(l) })
                    }
                }
                AshkbTextField(
                    value = note, onValueChange = { note = it },
                    label = { Text(stringResource(R.string.common_notes_optional)) }, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(duration.toIntOrNull(), intensity, note.ifBlank { null }) }) { Text(stringResource(R.string.exercise_checkin_done)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/** R21 反馈：疼痛 / 晨僵变化 + 酸痛 vs 炎症加重区分（exc-010 判读） */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FeedbackSheet(
    excName: String,
    onSave: (String?, String?, Boolean?, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var pain by rememberSaveable { mutableStateOf<String?>(null) }
    var stiffness by rememberSaveable { mutableStateOf<String?>(null) }
    var soreness by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var note by rememberSaveable { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.xl)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(stringResource(R.string.exercise_feedback_title, excName), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.exercise_compare_baseline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FeedbackRadio(stringResource(R.string.exercise_post_pain), pain) { pain = it }
            FeedbackRadio(stringResource(R.string.exercise_next_day_stiffness), stiffness) { stiffness = it }

            Text(
                stringResource(R.string.symptom_worse_pattern_label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                FilterChip(
                    selected = soreness == true, onClick = { soreness = true },
                    label = { Text(stringResource(R.string.exercise_dom)) },
                )
                FilterChip(
                    selected = soreness == false, onClick = { soreness = false },
                    label = { Text(stringResource(R.string.symptom_inflammation)) },
                )
            }
            AshkbTextField(
                value = note, onValueChange = { note = it },
                label = { Text(stringResource(R.string.common_notes_optional)) }, modifier = Modifier.fillMaxWidth(),
            )
            if (pain != null && stiffness != null) {
                Text(
                    stringResource(ExerciseEngine.interpretFeedback(pain, stiffness, soreness)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StatusTone.Info.accent(),
                )
            }
            Button(
                onClick = { onSave(pain, stiffness, soreness, note.ifBlank { null }) },
                enabled = pain != null && stiffness != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Size.touchMin),
            ) { Text(stringResource(R.string.exercise_save_feedback)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackRadio(label: String, value: String?, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            listOf("better" to stringResource(R.string.symptom_outcome_improved), "same" to stringResource(R.string.trend_flat_short), "worse" to stringResource(R.string.symptom_worse)).forEach { (k, l) ->
                FilterChip(selected = value == k, onClick = { onChange(k) }, label = { Text(l) })
            }
        }
    }
}

/**
 * v1.2.6（i18n）：domain 层只给「资源 id + 参数」的片段，语言在 UI 层解析。
 * 片段最多 3 个参数，故显式展开（`*args.toTypedArray()` 会触发 detekt SpreadOperator）。
 */
@Composable
private fun resTextOf(r: ResText): String = when (r.args.size) {
    0 -> stringResource(r.res)
    1 -> stringResource(r.res, r.args[0])
    2 -> stringResource(r.res, r.args[0], r.args[1])
    else -> stringResource(r.res, r.args[0], r.args[1], r.args[2])
}

/**
 * 运动提示片段（[ExerciseEngine.TextPart]）：`map` 是 inline 参数，故可在里面调 `stringResource`；
 * 行与行用 `\n` 连接。
 */
@Composable
private fun ExerciseEngine.ExerciseCard.hintText(): String =
    hintParts.map { textPartOf(it) }.joinToString("\n")

/** 单个运动提示片段落地（本工程的片段最多 1 个参数）。 */
@Composable
private fun textPartOf(part: ExerciseEngine.TextPart): String =
    if (part.args.isEmpty()) stringResource(part.res) else stringResource(part.res, part.args.first())

// ---------------------------------------------------------------------------
// v1.2.18（性能 · 深层 Flow 下沉）
// 三个区块各自在最靠近使用点收集自己那一路 StateFlow。空列表时区块自身 return，
// LazyColumn 里会留一个 0 高 item、多出 spacedBy 的 12dp 留白——与相邻 Card 的块间距同宽，
// 视觉上只表现为「这里少了一段」，不再整页因一次打卡而重组。
// ---------------------------------------------------------------------------

@Composable
private fun PrescriptionHeroHost(vm: ExerciseViewModel, ui: ExerciseUiState) {
    val yesterday by vm.yesterdaySymptom.collectAsStateWithLifecycle()
    // v1.0.69 C8b：晨僵驱动的起床热身序列
    val warmup by vm.warmup.collectAsStateWithLifecycle()
    PrescriptionHero(ui = ui, yesterday = yesterday, warmup = warmup)
}

@Composable
private fun PendingFeedbackSection(vm: ExerciseViewModel, onFill: (ExerciseLog) -> Unit) {
    val pending by vm.feedbackPending.collectAsStateWithLifecycle()
    if (pending.isEmpty()) return
    SectionCard(
        title = stringResource(R.string.exercise_feedback_pending),
        subtitle = stringResource(R.string.exercise_pain_rule_note),
        container = StatusTone.Warning.container(),
    ) {
        DividerList(pending, key = { it.id }) { log ->
            Text(
                log.excName,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = { onFill(log) }) {
                Text(stringResource(R.string.exercise_fill_feedback))
            }
        }
    }
}

@Composable
private fun TodayLogsSection(vm: ExerciseViewModel, onEdit: (ExerciseLog) -> Unit) {
    val todayLogs by vm.todayLogs.collectAsStateWithLifecycle()
    if (todayLogs.isEmpty()) return
    SectionCard(title = stringResource(R.string.exercise_today_done, todayLogs.size)) {
        DividerList(todayLogs, key = { it.id }) { log ->
            Text(
                buildString {
                    append(log.excName)
                    log.durationMin?.let { append(stringResource(R.string.exercise_minutes_suffix, it)) }
                    if (log.fbPainChange != null) append(stringResource(R.string.exercise_feedback_done_suffix))
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            // v1.0.80（批次 6）：误录的打卡要能改 / 能删（表单内删除）。
            // 放在打卡行内而不是别处：用户看到错的那一条时，改它的入口就在这里。
            TextButton(
                onClick = { onEdit(log) },
                modifier = Modifier.heightIn(min = Size.touchMin),
            ) { Text(stringResource(R.string.common_edit)) }
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = stringResource(R.string.common_completed),
                modifier = Modifier.size(Size.iconSm),
                tint = StatusTone.Success.accent(),
            )
        }
    }
}

private data class ExerciseStatSpec(
    val label: String,
    val value: String,
    val unit: String? = null,
    val tone: StatusTone = StatusTone.Neutral,
)
