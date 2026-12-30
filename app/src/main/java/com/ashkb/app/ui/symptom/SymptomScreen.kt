package com.ashkb.app.ui.symptom

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import com.ashkb.app.R
import com.ashkb.app.data.entity.FlareEvent
import com.ashkb.app.data.entity.KbEntry
import com.ashkb.app.ui.components.ScreenTopBar
import com.ashkb.app.ui.components.SectionCard
import com.ashkb.app.ui.knowledge.KbDetailDialog
import com.ashkb.app.ui.theme.Spacing
import java.util.Locale
import java.time.LocalDate
import kotlinx.coroutines.launch

/** M5 症状与自评页：每日症状 / BASDAI / 发作登记 / 系统警报。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymptomScreen(vm: SymptomViewModel, onBack: () -> Unit) {
    // v1.2.18（性能 · 深层 Flow 下沉）：根部只收集 selectedDate 与 alerts。
    // · selectedDate 决定「今天 / 昨天」两个 Chip 与各区块的日期键；
    // · alerts 决定「警报区」这个 LazyColumn item 是否存在——下沉到区块内部就无法在根部决定是否生成 item，
    //   空列表时会留下一个 0 高的 item 并被 spacedBy 撑出一段多余间距。
    // 其余四路（symptom / activeFlare / basdaiHistory / flareHistory）已下沉到各自区块内部收集：
    // 保存一条 BASDAI 只会重组 BASDAI 卡，不再连带整页（含 LazyColumn 全部 item）重组。
    val selectedDate by vm.selectedDate.collectAsStateWithLifecycle()
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val isToday = selectedDate == vm.today

    var showFlareStart by rememberSaveable { mutableStateOf(false) }
    var showResolve by rememberSaveable { mutableStateOf(false) }
    var showBasdai by rememberSaveable { mutableStateOf(false) }
    // v1.0.80（批次 6）：发作记录的修改目标（null = 未打开）
    var editFlare by remember { mutableStateOf<FlareEvent?>(null) }
    var kbDetail by remember { mutableStateOf<KbEntry?>(null) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenTopBar(title = stringResource(R.string.symptom_self_eval_section), onBack = onBack)
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item { Spacer(Modifier.height(Spacing.xs)) }

            // ---- 系统警报区 ----
            if (alerts.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        alerts.take(3).forEach { alert ->
                            AlertCard(
                                alert = alert,
                                onView = {
                                    alert.kbRef?.let { ref ->
                                        scope.launch { kbDetail = vm.kbEntry(ref) }
                                    }
                                },
                                onAck = { vm.ackAlert(alert.id) },
                            )
                        }
                        if (alerts.size > 3) {
                            Text(
                                stringResource(R.string.ui_symptom_more_alerts, alerts.size - 3),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // ---- 发作状态 ----
            item {
                FlareSection(
                    vm,
                    onStart = { showFlareStart = true },
                    onResolve = { showResolve = true },
                    onEdit = { editFlare = it },
                )
            }

            // ---- 自评记录日期（今天 / 昨天补写） ----
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.common_record_date), style = MaterialTheme.typography.bodySmall)
                    FilterChip(
                        selected = isToday,
                        onClick = { vm.selectDate(vm.today) },
                        label = { Text(stringResource(R.string.common_today)) },
                    )
                    FilterChip(
                        selected = !isToday,
                        onClick = { vm.selectDate(vm.today.minusDays(1)) },
                        label = { Text(stringResource(R.string.symptom_yesterday_fill)) },
                    )
                    if (!isToday) {
                        Text(
                            stringResource(R.string.symptom_editable_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // ---- 每日症状 ----
            item {
                DailySymptomSection(vm, selectedDate = selectedDate, isToday = isToday)
            }

            // ---- BASDAI ----
            item {
                BasdaiSection(
                    vm,
                    selectedDate = selectedDate,
                    isToday = isToday,
                    onOpenDialog = { showBasdai = true },
                )
            }

            // ---- 发作历史 ----
            item {
                FlareHistorySection(vm, onEdit = { editFlare = it })
            }
            item { Spacer(Modifier.height(Spacing.xxl)) }
        }
    }

    if (showFlareStart) {
        FlareStartDialog(
            onConfirm = { trigger, actions, peak, note ->
                vm.startFlare(trigger, actions, peak, note)
                showFlareStart = false
            },
            onDismiss = { showFlareStart = false },
        )
    }
    if (showResolve) {
        FlareResolveDialog(
            onConfirm = { note ->
                vm.resolveFlare(note)
                showResolve = false
            },
            onDismiss = { showResolve = false },
        )
    }
    if (showBasdai) {
        BasdaiDialogHost(
            vm = vm,
            selectedDate = selectedDate,
            onDismiss = { showBasdai = false },
        )
    }
    // v1.0.80（批次 6）：修改 / 删除发作记录（表单内可删）
    editFlare?.let { flare ->
        FlareEditSheet(
            existing = flare,
            onSave = { vm.saveFlare(it); editFlare = null },
            onDelete = { vm.deleteFlare(it.id) },
            onDismiss = { editFlare = null },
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

// ---------------------------------------------------------------------------
// v1.2.18（性能 · 深层 Flow 下沉）
// 每个区块在最靠近使用点的地方收集自己那一路 StateFlow。此前六路都在 SymptomScreen 根部收集，
// 于是保存一条 BASDAI（basdaiHistory 变）会把整页连同 LazyColumn 的所有 item 一起重组；
// 下沉后只有 BASDAI 卡重组。区块内 `return` 的 0 高 item 只在页面末尾多出 spacedBy 的 12dp，
// 与末尾 Spacer(xxl) 相邻，视觉上不可见。
// ---------------------------------------------------------------------------

@Composable
private fun FlareSection(
    vm: SymptomViewModel,
    onStart: () -> Unit,
    onResolve: () -> Unit,
    onEdit: (FlareEvent) -> Unit,
) {
    val activeFlare by vm.activeFlare.collectAsStateWithLifecycle()
    FlareStatusCard(
        activeFlare,
        vm.flareDays(),
        onResolve = onResolve,
        onStart = onStart,
        onEdit = onEdit,
    )
}

@Composable
private fun DailySymptomSection(
    vm: SymptomViewModel,
    selectedDate: LocalDate,
    isToday: Boolean,
) {
    val symptom by vm.symptom.collectAsStateWithLifecycle()
    SymptomFormCard(
        existing = symptom,
        dateLabel = if (isToday) stringResource(R.string.today_tab) else stringResource(R.string.common_yesterday),
        dateKey = selectedDate,
        onSave = { f ->
            vm.saveSymptom(
                f.morningStiffnessMin, f.nightPain, f.painScore, f.feverish, f.feverTemp,
                f.eyeSymptom, f.neuroRedFlag, f.mood, f.sleep, f.fatigue, f.notes,
            )
        },
        // v1.0.80（批次 6）：删除该日症状记录（连带撤销它派生出来的红旗警报）
        onDelete = if (symptom != null) ({ vm.deleteSymptom() }) else null,
    )
}

@Composable
private fun BasdaiSection(
    vm: SymptomViewModel,
    selectedDate: LocalDate,
    isToday: Boolean,
    onOpenDialog: () -> Unit,
) {
    val basdaiHistory by vm.basdaiHistory.collectAsStateWithLifecycle()
    val basdaiExisting = basdaiHistory.firstOrNull { it.date == selectedDate.toString() }
    SectionCard(title = stringResource(R.string.basdai_title)) {
        Text(
            stringResource(R.string.basdai_intro_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.sm))
        if (basdaiExisting != null) {
            Text(
                stringResource(
                    R.string.ui_symptom_basdai_recorded,
                    selectedDate.toString(),
                    // v1.2.10 审查 HIGH-2：BASDAI 总分先按 Locale.US 收敛再交给资源，
                    // 否则德语/法语等系统语言下小数点会变成逗号。
                    String.format(Locale.US, "%.1f", basdaiExisting.total),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(Spacing.sm))
        }
        Button(onClick = onOpenDialog) {
            Text(
                when {
                    isToday && basdaiExisting == null -> stringResource(R.string.symptom_start_today_eval)
                    isToday -> stringResource(R.string.symptom_edit_today_self)
                    basdaiExisting == null -> stringResource(R.string.symptom_fill_yesterday_eval)
                    else -> stringResource(R.string.symptom_edit_yesterday_eval)
                }
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        if (basdaiHistory.isEmpty()) {
            Text(
                stringResource(R.string.common_no_records_yet),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            BasdaiList(basdaiHistory.take(8), onDelete = { vm.deleteBasdai(it.id) })
        }
    }
}

@Composable
private fun FlareHistorySection(vm: SymptomViewModel, onEdit: (FlareEvent) -> Unit) {
    val flareHistory by vm.flareHistory.collectAsStateWithLifecycle()
    if (flareHistory.isEmpty()) return
    SectionCard(title = stringResource(R.string.symptom_flare_history)) {
        FlareHistoryList(
            flareHistory.take(10),
            onEdit = onEdit,
            onDelete = { vm.deleteFlare(it.id) },
        )
    }
}

@Composable
private fun BasdaiDialogHost(
    vm: SymptomViewModel,
    selectedDate: LocalDate,
    onDismiss: () -> Unit,
) {
    val basdaiHistory by vm.basdaiHistory.collectAsStateWithLifecycle()
    BasdaiDialog(
        date = selectedDate,
        existing = basdaiHistory.firstOrNull { it.date == selectedDate.toString() },
        onConfirm = { q1, q2, q3, q4, q5, q6, note ->
            vm.saveBasdai(q1, q2, q3, q4, q5, q6, note)
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}
