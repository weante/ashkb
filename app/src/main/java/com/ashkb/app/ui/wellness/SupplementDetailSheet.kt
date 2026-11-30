package com.ashkb.app.ui.wellness

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import kotlinx.coroutines.launch

import com.ashkb.app.R
import com.ashkb.app.data.entity.MedFrequency
import com.ashkb.app.data.entity.SkipReason
import com.ashkb.app.data.entity.Supplement
import com.ashkb.app.data.entity.SupplementCategory
import com.ashkb.app.data.entity.SupplementLog
import com.ashkb.app.domain.AdherenceCalc
import com.ashkb.app.domain.DateInput
import com.ashkb.app.domain.MedLogEdit
import com.ashkb.app.domain.SupplementBackfill
import com.ashkb.app.domain.SupplementDeletion
import com.ashkb.app.domain.SupplementHistory
import com.ashkb.app.domain.SupplementLogStatus
import com.ashkb.app.ui.checkup.SheetColumn
import com.ashkb.app.ui.components.DateTextField
import com.ashkb.app.ui.components.DividerList
import com.ashkb.app.ui.components.EmptyState
import com.ashkb.app.ui.components.StatusChip
import com.ashkb.app.ui.theme.Size
import com.ashkb.app.ui.theme.Spacing

/**
 * v1.0.81（批次 7）：补剂详情弹层——补剂本身的关键信息 + **最近服用记录（逐条可删）**。
 *
 * **为什么需要这个弹层**（维护者原话）：点补剂旁边的删除，确认框说的是「删掉整个补剂」，
 * 而用户当时的意图往往只是「某一天记错了，把那条记录去掉」。一个入口承担两种语义，
 * 文案写得再准也救不回来——所以这里把「哪一天吃过」摊开，并给每一行一个**只删那一行**的入口。
 *
 * 两种删除的分工（文案必须各说各的）：
 *  · 档案列表行上的删除 = 删**整个补剂条目**（连带它的全部记录，确认框报条数）→ [SupplementDeleteDialog]
 *  · 本弹层记录行上的删除 = 只删**这一条记录**（补剂条目与其它日期不受影响）
 *
 * 记录取数规则（近 90 天窗口 / 最多列 30 行 / 日期倒序，且倒序由 SQL 保证）见 `domain/SupplementHistory`。
 * 列表走 Room Flow，删一行后**即时刷新**：不需要手动重查，也不需要「刷新」按钮。
 *
 * v1.0.87（批次 12）：卡片支持「跳过」后，本条记录流取的是**已结算**状态（done / partial / skipped，
 * 见 `AdherenceCalc.SETTLED_STATUSES`）而不只是 done——跳过也是一次交代，用户按了跳过却翻不到
 * 那条记录，只会以为没记上。状态胶囊的文案与色调统一走 [SupplementLogStatus]（唯一实现）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SupplementDetailSheet(vm: WellnessViewModel, sup: Supplement, onDismiss: () -> Unit) {
    // remember(sup.id)：换一个补剂就重新订阅，绝不沿用上一个补剂的记录流（Flow identity 必须稳定）
    val history by remember(sup.id) { vm.observeSupplementHistory(sup) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val visible = remember(history) { SupplementHistory.visible(history) }
    // 待确认删除的那一条：整张弹层只挂一个确认框，不必每行各持一个（与 WeightManageSheet 的同款取舍）
    var pending by remember(sup.id) { mutableStateOf<SupplementLog?>(null) }
    // 补记历史服用：null = 未打开补记弹层
    var showBackfill by remember(sup.id) { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        SheetColumn {
            Text("${sup.name} ${sup.dose}", style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(SupplementCategory.fromKey(sup.category).labelRes) + (sup.brand?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // 频率取 MedFrequency 的既有标签（与药单同一套词），补剂表单写入的就是它的 key
            Text(
                stringResource(MedFrequency.fromKey(sup.frequency).labelRes) +
                    (sup.times?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(stringResource(R.string.nutrition_supplement_history_title), style = MaterialTheme.typography.titleMedium)
            // 补记历史服用：针对这支补剂，补一段过去缺记的日子（见 SupplementBackfillDialog）
            TextButton(onClick = { showBackfill = true }) {
                Text(stringResource(R.string.supp_backfill_entry))
            }
            if (history.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.Medication,
                    title = stringResource(R.string.nutrition_supplement_history_empty, sup.name),
                )
            } else {
                Text(
                    // 计数用**窗口内的真实条数**（不是截断后的行数），否则用户会以为自己只吃了 30 次
                    stringResource(R.string.nutrition_supplement_history_count, history.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DividerList(visible, key = { it.id }) { log ->
                    SupplementLogRow(log = log, onDelete = { pending = log })
                }
                if (SupplementHistory.isTruncated(history.size)) {
                    Text(
                        stringResource(R.string.nutrition_supplement_history_truncated, visible.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    pending?.let { log ->
        SupplementLogDeleteDialog(
            log = log,
            onConfirm = {
                vm.deleteSupplementLog(log.id)
                pending = null
            },
            onDismiss = { pending = null },
        )
    }

    // 补记弹层同样放在 sheet 之外，道理与修正弹层相同
    if (showBackfill) {
        SupplementBackfillDialog(vm = vm, sup = sup, onDismiss = { showBackfill = false })
    }
}

/**
 * 记录行左半部：日期 + 记录时刻；右半部是**状态胶囊**与**只删这一条**的删除入口。
 *
 * 必须是 [RowScope] 扩展：行内的左半列要 `Modifier.weight(1f)` 吃掉剩余宽度，把胶囊与删除按钮推到右边，
 * 而 `weight` 只在 Row 的作用域里存在。挂到 RowScope 上（而不是自带一个 Row）是为了让本函数
 * 直接成为 [DividerList] 那一行的三个子项，不额外套一层 Row——多套一层会让行内边距翻倍。
 */
@Composable
private fun RowScope.SupplementLogRow(log: SupplementLog, onDelete: () -> Unit) {
    Column(
        Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Text(log.date, style = MaterialTheme.typography.bodyMedium)
        Text(
            // v1.0.87（批次 12）：跳过的记录里 `takenAt` 是 null（没服用就没有服用时刻，
            // 见 WellnessViewModel.checkInSupplement），此时显示记录时刻并明确写成「跳过记录于」——
            // 沿用旧句「服用于 …」会把一次跳过说成一次服用。已服那行的文案与旧实现逐字一致。
            stringResource(
                if (log.status == AdherenceCalc.SKIPPED) R.string.nutrition_supplement_history_skipped_entry
                else R.string.nutrition_supplement_history_entry,
                (log.takenAt ?: log.recordedAt).take(16).replace("T", " "),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // 状态胶囊：文案与色调走 SupplementLogStatus（**唯一实现**，与今日列表上那条补剂同一个词）。
    // v1.0.87（批次 12）：历史流改为同时含 done 与 skipped 后，这里不能再硬编码「已服」——
    // 跳过的那几行必须显示「跳过」，否则用户会以为自己昨天吃了。
    // 图标仍按状态二选一（中性色 + 划掉的圆 / 绿 + 对勾），与药品卡的图标约定一致。
    StatusChip(
        text = stringResource(SupplementLogStatus.labelRes(log.status)),
        tone = SupplementLogStatus.tone(log.status),
        icon = if (log.status == AdherenceCalc.SKIPPED) Icons.Rounded.RemoveCircleOutline else Icons.Rounded.CheckCircle,
    )
    IconButton(onClick = onDelete, modifier = Modifier.size(Size.touchMin)) {
        Icon(
            Icons.Rounded.DeleteOutline,
            contentDescription = stringResource(R.string.nutrition_supplement_log_delete_action, log.date),
            modifier = Modifier.size(Size.iconSm),
            tint = MaterialTheme.colorScheme.error,
        )
    }
}

/**
 * v1.0.81（批次 7）：删除**某一条**服用记录的确认框。
 *
 * 措辞的关键是**说清删的是什么、不删什么**：用户上一版的困惑正来自「删除」二字被两种语义共用，
 * 所以这里点名「这一条」「该日期」，并明确补剂条目与其它日期不受影响。
 */
@Composable
private fun SupplementLogDeleteDialog(log: SupplementLog, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.nutrition_supplement_log_delete_confirm, log.date)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    stringResource(R.string.nutrition_supplement_log_delete_note),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.common_delete_irreversible),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/**
 * v1.0.81（批次 7）：删除**整个补剂条目**的确认框（连带删除它名下的全部服用记录）。
 *
 * 两个设计要点（与批次 6 的复诊记录级联删除同款，理由见 `CheckupDeleteDialogs`）：
 *  · **条数是异步取的**（[LaunchedEffect]）：档案列表里可能有很多补剂，为每行预先算一次计数纯属白烧 IO
 *    ——用户点的只是其中一条。取数期间确认按钮保持禁用，绝不允许「还没算清就让人点确认」。
 *  · **报数与否分两套文案**（`domain/SupplementDeletion` 的变体）：没有记录时不显示「共 0 条」这种噪声，
 *    但也仍要说清「档案会被移除、之后不能再用它打卡」。
 */
@Composable
internal fun SupplementDeleteDialog(vm: WellnessViewModel, sup: Supplement, onDismiss: () -> Unit) {
    var count by remember(sup.id) { mutableStateOf<Int?>(null) }
    // key 到 sup.id：列表里换一条补剂时重新取数，不会沿用上一条的条数
    LaunchedEffect(sup.id) { count = vm.supplementLogCount(sup.id) }
    val loaded = count

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.nutrition_supplement_delete_confirm, sup.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    when {
                        loaded == null -> stringResource(R.string.nutrition_supplement_delete_counting)
                        SupplementDeletion.variant(loaded) == SupplementDeletion.Variant.CASCADE -> stringResource(
                            R.string.nutrition_supplement_delete_note_cascade,
                            SupplementDeletion.normalizeCount(loaded),
                        )
                        else -> stringResource(R.string.nutrition_supplement_delete_note_plain)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.common_delete_irreversible),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = loaded != null,
                onClick = {
                    vm.deleteSupplement(sup.id)
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/**
 * 补记候选日期的一行：日期 + 三选一状态。与药品的 [BackfillCandidateRow]（`ui/me/MedsScreen.kt`）
 * 同一个形态，这里独立一份——补剂没有计划时刻，一行只有日期，没有"HH:mm"那一段。
 *
 * [picked] 为 null 表示这一天还没被点过——提交时会被忽略，不会写入任何记录。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupplementBackfillCandidateRow(
    candidate: SupplementBackfill.Candidate,
    picked: Pair<String, String?>?,
    onPick: (status: String, reason: String?) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Text(candidate.date.toString(), style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            listOf(AdherenceCalc.DONE, AdherenceCalc.PARTIAL, AdherenceCalc.SKIPPED).forEach { s ->
                FilterChip(
                    selected = picked?.first == s,
                    onClick = { onPick(s, if (MedLogEdit.needsReason(s)) SkipReason.OTHER.name else null) },
                    label = { Text(stringResource(SupplementLogStatus.labelRes(s))) },
                )
            }
        }
        if (picked != null && MedLogEdit.needsReason(picked.first)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SkipReason.entries.forEach { r ->
                    FilterChip(
                        selected = picked.second == r.name,
                        onClick = { onPick(picked.first, r.name) },
                        label = { Text(stringResource(r.labelRes)) },
                    )
                }
            }
        }
    }
}

/** 补记第一步：选日期区间。[rangeValid] 为 false 时显示错误提示（判据见 [SupplementBackfill.rangeOk]）。 */
@Composable
private fun SupplementBackfillRangeFields(
    from: String,
    to: String,
    rangeValid: Boolean,
    onFromChange: (String) -> Unit,
    onToChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            stringResource(R.string.supp_backfill_range_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        DateTextField(value = from, onValueChange = onFromChange, label = stringResource(R.string.supp_backfill_from))
        DateTextField(value = to, onValueChange = onToChange, label = stringResource(R.string.supp_backfill_to))
        if (!rangeValid) {
            Text(
                stringResource(R.string.supp_backfill_range_invalid),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** 补记第二步：逐条确认。[candidates] 为空时说明这段时间没有缺失的记录。 */
@Composable
private fun SupplementBackfillReviewList(
    candidates: List<SupplementBackfill.Candidate>,
    picked: Map<SupplementBackfill.Candidate, Pair<String, String?>>,
    onPick: (candidate: SupplementBackfill.Candidate, status: String, reason: String?) -> Unit,
) {
    if (candidates.isEmpty()) {
        Text(stringResource(R.string.supp_backfill_review_empty), style = MaterialTheme.typography.bodyMedium)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            stringResource(R.string.supp_backfill_review_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        DividerList(candidates, key = { it.date }) { c ->
            SupplementBackfillCandidateRow(candidate = c, picked = picked[c], onPick = { s, r -> onPick(c, s, r) })
        }
    }
}

/**
 * 补记历史服用：针对单支补剂，挑一段过去的日期区间，把缺记的日子找出来，逐条确认状态后
 * 一次性写入（见 [WellnessViewModel.backfillSupplementLogs]）。
 *
 * 结构与药品的 [BackfillHistoryDialog]（`ui/me/MedsScreen.kt`）相同，独立一份实现——
 * 两者的候选生成规则不同（补剂没有计划时刻，见 [SupplementBackfill] 的 KDoc），刻意不合并。
 *
 * **不**默认把候选日期标成「已服」——用户要逐条自己点一下才算数，没点过的日期不会被写入。
 */
@Composable
private fun SupplementBackfillDialog(vm: WellnessViewModel, sup: Supplement, onDismiss: () -> Unit) {
    val today = remember { LocalDate.now() }
    var from by rememberSaveable { mutableStateOf(today.minusDays(6).toString()) }
    var to by rememberSaveable { mutableStateOf(today.toString()) }
    // null = 还在填区间；非 null = 已进入逐条确认步骤
    var candidates by remember(sup.id) { mutableStateOf<List<SupplementBackfill.Candidate>?>(null) }
    // 每个候选日期的勾选结果：(状态, 原因)；没出现在这个 map 里的日期 = 还没点过
    var picked by remember(sup.id) {
        mutableStateOf<Map<SupplementBackfill.Candidate, Pair<String, String?>>>(emptyMap())
    }
    val scope = rememberCoroutineScope()
    val fromDate = DateInput.normalizeOrNull(from)?.let { LocalDate.parse(it) }
    val toDate = DateInput.normalizeOrNull(to)?.let { LocalDate.parse(it) }
    val rangeValid = fromDate != null && toDate != null && SupplementBackfill.rangeOk(fromDate, toDate, today)
    val loaded = candidates

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.supp_backfill_title, sup.name)) },
        text = {
            if (loaded == null) {
                SupplementBackfillRangeFields(
                    from = from, to = to, rangeValid = rangeValid,
                    onFromChange = { from = it }, onToChange = { to = it },
                )
            } else {
                SupplementBackfillReviewList(
                    candidates = loaded, picked = picked,
                    onPick = { c, s, r -> picked = picked + (c to (s to r)) },
                )
            }
        },
        confirmButton = {
            if (loaded == null) {
                TextButton(
                    enabled = rangeValid,
                    onClick = { scope.launch { candidates = vm.backfillSupplementCandidates(sup, fromDate!!, toDate!!) } },
                ) { Text(stringResource(R.string.supp_backfill_next)) }
            } else {
                val entries = loaded.mapNotNull { c -> picked[c]?.let { (s, r) -> SupplementBackfill.Entry(c, s, r) } }
                TextButton(
                    enabled = entries.isNotEmpty(),
                    onClick = { vm.backfillSupplementLogs(sup, fromDate!!, toDate!!, entries); onDismiss() },
                ) { Text(stringResource(R.string.supp_backfill_submit, entries.size)) }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (loaded != null) candidates = null else onDismiss() }) {
                Text(
                    if (loaded != null) stringResource(R.string.supp_backfill_back_to_range)
                    else stringResource(R.string.common_cancel),
                )
            }
        },
    )
}
