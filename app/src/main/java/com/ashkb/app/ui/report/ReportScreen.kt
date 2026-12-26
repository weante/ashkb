package com.ashkb.app.ui.report

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale


import com.ashkb.app.data.repo.ReportRepository
import com.ashkb.app.domain.ClinicalThresholds
import com.ashkb.app.domain.LabTrend
import com.ashkb.app.R
import com.ashkb.app.ui.components.KeyValueRow
import com.ashkb.app.ui.components.LoadingBlock
import com.ashkb.app.ui.components.NavRow
import com.ashkb.app.ui.components.DailyValuesList
import com.ashkb.app.ui.components.DoseCompletionBlock
import com.ashkb.app.ui.components.SectionCard
import com.ashkb.app.ui.components.PageHeader
import com.ashkb.app.ui.components.SegmentedTabs
import com.ashkb.app.ui.components.sharedWindow
import com.ashkb.app.ui.components.SmallTrendChart
import com.ashkb.app.ui.components.StatusChip
import com.ashkb.app.ui.components.StatTile
import com.ashkb.app.ui.components.Trend
import com.ashkb.app.ui.components.TrendChart
import com.ashkb.app.ui.components.TrendPoint
import com.ashkb.app.ui.components.trendGridMinCell
import com.ashkb.app.ui.components.WeightedTrailingRow
import com.ashkb.app.ui.GlobalMessages
import com.ashkb.app.ui.theme.accent
import com.ashkb.app.ui.theme.DataLarge
import com.ashkb.app.ui.theme.Size
import com.ashkb.app.ui.theme.Spacing
import com.ashkb.app.ui.theme.StatusTone
import kotlinx.coroutines.launch
import kotlin.math.abs

/** P4 M9 报表页：概览 / 趋势 / 周月报 / 报告导出 四页签。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(vm: ReportViewModel, onOpenBackup: () -> Unit) {
    // v1.2.10（A 组剩余）：这里只保留页头与提示需要的两条流。
    // 各页签的数据流已下移到各自的包装组合件（OverviewTab / TrendsTab / PeriodicTab / ExportTab），
    // 于是 VM 的任何一次发射只重组对应页签，不再整页重组（审查报告第 30 条）。
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { 4 })
    val tabs = listOf(
        stringResource(R.string.report_overview_tab),
        stringResource(R.string.report_trends_tab),
        stringResource(R.string.report_tab_periodic),
        stringResource(R.string.report_export_section),
    )

    // 提示类消息改走全局 Snackbar（非阻塞）——不再"每个操作都要点一次知道了"
    LaunchedEffect(message) {
        message?.let {
            GlobalMessages.post(it)
            vm.clearMessage()
        }
    }

    // v1.0.86（批次 11）：首次进入报表页才取数。
    // 此前取数在 ReportViewModel 的 init 里，而该 VM 由 AppShell 在**应用启动时**创建——
    // 冷启动因此白查一次库（overview + trends 两条聚合），哪怕用户从不打开报表。
    // key = Unit：每次重新进入本页组合一次。
    // v1.1.1（HIGH-3）：这里**必须**每次都重查——"已有数据即空操作"会让「恢复备份后返回本页」
    // 继续显示恢复前的数字（VM 挂在返回栈条目上，返回时并没有被重建）。
    LaunchedEffect(Unit) { vm.onEnterReport() }

    Column(Modifier.fillMaxSize()) {
        // v1.2.10（UI 2.0 批次 C「换件」）：标题卡片退役，改直排页头（设计稿 §5.13 的 L1）。
        // 刷新按钮仍在动作槽里，位置从卡片右侧变成页头右侧，语义不变。
        PageHeader(
            title = stringResource(R.string.me_report_nav),
            subtitle = stringResource(R.string.report_subtitle),
        ) {
            OutlinedButton(onClick = { vm.refresh() }, enabled = !busy) {
                Text(stringResource(R.string.common_refresh))
            }
        }
        Spacer(Modifier.height(Spacing.sm))

        // v1.2.10（UI 2.0 批次 C）：这里是**页面级视图切换**（概览/趋势/周月报/导出），
        // 按设计稿 §5.7 改用 `SegmentedTabs`（surface-2 槽 + 白色滑块）。
        // 原 `TabChips` 的深青渐变胶囊按红线 8「功能控件一律实心」退场。
        SegmentedTabs(
            labels = tabs,
            selectedIndex = pager.currentPage,
            onSelect = { i -> scope.launch { pager.animateScrollToPage(i) } },
            modifier = Modifier.padding(horizontal = Spacing.lg),
        )
        Spacer(Modifier.height(Spacing.sm))

        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            when (page) {
                0 -> OverviewTab(vm)
                1 -> TrendsTab(vm)
                2 -> PeriodicTab(vm)
                else -> ExportTab(vm, onOpenBackup)
            }
        }
    }
}

// ======================= 页签包装（流下移）=======================

/**
 * 概览页签的包装组合件。
 *
 * 只在这里收 [ReportViewModel.overview]，让「概览数据变了」只重组概览页，
 * 不再连带趋势 / 周月报 / 导出三页一起重组（审查报告第 30 条）。
 */
@Composable
private fun OverviewTab(vm: ReportViewModel) {
    val overview by vm.overview.collectAsStateWithLifecycle()
    // 委派属性无法智能转型（`loadFailed != null` 之后仍不可用），先取成局部值。
    val failure = vm.loadFailed.collectAsStateWithLifecycle().value

    // 首次加载还没有任何数据可显示：失败就明说失败并给重试入口。
    // 旧写法不分成功/失败，一律显示「统计加载中…」——于是加载失败后这句会永远停在那里，
    // 用户等到的不是错误，是一个永不结束的转圈（外部审查 §U-3）。
    if (overview == null) {
        if (failure != null) {
            StatsErrorBlock(message = failure, onRetry = vm::refresh, modifier = Modifier.fillMaxSize())
        } else {
            // 审核卡 C2-03：首次加载与趋势 / 周月报两页同一形态（骨架屏占住版式），
            // 不再是一行居中文字 + 硬编码 24dp / 48dp。文案仍用 report_stats_loading，不新增资源。
            Box(Modifier.fillMaxSize().padding(horizontal = Spacing.lg)) {
                LoadingBlock(minHeight = 240.dp, label = stringResource(R.string.report_stats_loading))
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        // 手上有旧数据时刷新失败：保留数据（清空更糟），但要说明它们可能已经过期。
        // 提示钉在列表上方、不随滚动消失——它是「这些数字现在能不能信」的依据，
        // 滚走之后用户只会看到一串毫无标记的旧数字。
        if (failure != null) StatsStaleNote(onRetry = vm::refresh)
        Box(Modifier.weight(1f)) { OverviewPage(overview) }
    }
}

/** 趋势页签的包装组合件：只收趋势数据与时间窗。 */
@Composable
private fun TrendsTab(vm: ReportViewModel) {
    val trends by vm.trends.collectAsStateWithLifecycle()
    val trendDays by vm.trendDays.collectAsStateWithLifecycle()
    val loadFailed by vm.loadFailed.collectAsStateWithLifecycle()
    TrendsPage(trends, trendDays, vm::setTrendDays, loadFailed, onRetry = vm::refresh)
}

/** 周月报页签的包装组合件：只收周月报数据与时间窗。 */
@Composable
private fun PeriodicTab(vm: ReportViewModel) {
    val periodic by vm.periodic.collectAsStateWithLifecycle()
    val periodDays by vm.periodDays.collectAsStateWithLifecycle()
    PeriodicPage(vm, periodic, periodDays)
}

/**
 * 导出页签的包装组合件。
 *
 * 导出页只关心 `busy`（导出进行中要禁用按钮），页头的刷新按钮另有自己的一份——
 * 两处各收一条流，避免为了共享一个布尔值把 `busy` 留在根函数里让整页重组。
 */
@Composable
private fun ExportTab(vm: ReportViewModel, onOpenBackup: () -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    ExportPage(vm, busy, context, onOpenBackup)
}

// ======================= 概览 =======================

@Composable
private fun OverviewPage(o: ReportRepository.Overview?) {
    // 形参保持可空：`config/detekt/baseline.xml` 把「文件 + 完整签名」写死在 ID 里
    // （`@Composable private fun OverviewPage(o: ReportRepository.Overview?)`），
    // 改类型 / 加形参都会让 LongMethod 与 CyclomaticComplex 两条基线失配、重新报错，
    // 而本批的约束是不新增基线。三态（无数据/失败/过期）已上移到 [OverviewTab] 处理。
    if (o == null) return
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item { Spacer(Modifier.height(Spacing.md)) }

        item {
            // v1.0.77（批次 3b）：这张卡片的主指标改为**计划剂量口径**（分母 = 已到点的计划剂量数）——
            // 它才是「真正吃了多少剂」；「记录内完成度」降为块内的次级说明行（它覆盖更早的历史，
            // 因为计划快照只有 v1.0.77 起的数据）。两套口径的差别由 DoseCompletionBlock 统一解释。
            // v1.0.82（批次 8）：块内标题传 false——卡片头部印的就是同一句 dose_completion_plan_title，
            // 两处都印等于让用户把同一行字读两遍（维护者反馈的「废话太多」）。
            SectionCard(title = stringResource(R.string.dose_completion_plan_title, o.adherence.days)) {
                val med = o.adherence
                DoseCompletionBlock(
                    dose = med.plan, record = med.record, days = med.days, showTitle = false,
                    useRingIndicator = true,
                )
                if (med.medPrnCount > 0) {
                    // 按需（PRN）记录被移出了完成度，必须在卡片上说出它们的去处与条数
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        stringResource(R.string.report_completion_prn_note, med.medPrnCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // C2：补剂依从——取数/阈值/配色与上方「用药依从」完全同口径（部分完成按 0.5 计）
        item {
            SectionCard(title = stringResource(R.string.report_supp_adherence, o.adherence.days)) {
                val sup = o.supplement
                if (sup.total == 0) {
                    // 无打卡记录时不摆 0% 的假进度条，直接说明"暂无数据"
                    Text(
                        stringResource(R.string.report_supp_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val rate = sup.ratePct
                    val tone = when {
                        rate >= ClinicalThresholds.ADHERENCE_GOOD -> StatusTone.Success
                        rate >= ClinicalThresholds.ADHERENCE_FAIR -> StatusTone.Warning
                        else -> StatusTone.Danger
                    }
                    val accent = tone.accent()
                    // v1.0.90（批次 15）：本行原本是"内联的那一份"（v1.0.82 只修了它，共用组件没修，
                    // 于是同一个形状在别处继续复发）。宽度规则已收进 [WeightedTrailingRow]，
                    // 这里改为调用组件——本文件不再持有第二份排版实现。
                    WeightedTrailingRow(
                        leading = { Text("$rate%", style = DataLarge, color = accent) },
                        content = {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                                Text(
                                    stringResource(R.string.report_supp_adherence_detail, sup.done, sup.partial, sup.skipped),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    stringResource(R.string.report_adherence_total, sup.total),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        trailing = { StatusChip(stringResource(ClinicalThresholds.adherenceLabel(rate)), tone) },
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    LinearProgressIndicator(
                        progress = { rate / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.report_exercise_section)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Box(Modifier.weight(1f)) {
                        StatTile(stringResource(R.string.report_completed_count), "${o.exercise.doneCount}")
                    }
                    Box(Modifier.weight(1f)) {
                        StatTile(
                            stringResource(R.string.report_total_duration),
                            stringResource(R.string.report_exercise_minutes, o.exercise.totalMinutes),
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        StatTile(stringResource(R.string.med_skip), "${o.exercise.skippedCount}")
                    }
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.symptom_overview_title)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Box(Modifier.weight(1f)) {
                        StatTile(stringResource(R.string.report_record_days), "${o.symptom.daysRecorded}/30")
                    }
                    Box(Modifier.weight(1f)) {
                        val pain = o.symptom.avgPain?.let { String.format(Locale.US, "%.1f/10", it) } ?: "—"
                        StatTile(stringResource(R.string.report_avg_pain), pain)
                    }
                    // v1.2.10 审查 HIGH-2：先在本行按 Locale.US 收敛，资源里只留 %s。
                    // Resources.getString 内部是 String.format(config.locales[0], …)，小数点会跟着系统语言
                    // 变成逗号（德语/法语等），所以小数格式不能写在 XML 的占位符里。
                    Box(Modifier.weight(1f)) {
                        val stiffness = o.symptom.avgStiffnessMin
                            ?.let { stringResource(R.string.ui_report_stiffness_score, String.format(Locale.US, "%.0f", it)) }
                            ?: "—"
                        StatTile(stringResource(R.string.report_avg_stiffness), stiffness)
                    }
                }
                Spacer(Modifier.height(Spacing.sm))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Box(Modifier.weight(1f)) {
                        StatTile(stringResource(R.string.symptom_night_pain_days), "${o.symptom.nightPainDays}")
                    }
                    Box(Modifier.weight(1f)) {
                        StatTile(stringResource(R.string.symptom_eye_symptoms), stringResource(R.string.report_eye_days, o.symptom.eyeDays))
                    }
                    Box(Modifier.weight(1f)) {
                        StatTile(stringResource(R.string.report_fever_days), "${o.symptom.feverDays}")
                    }
                }
                if (o.symptom.eyeDays > 0) {
                    Spacer(Modifier.height(Spacing.xs))
                    StatusChip(
                        text = stringResource(R.string.report_eye_days_warning, o.symptom.eyeDays),
                        tone = StatusTone.Danger,
                        icon = Icons.Rounded.WarningAmber,
                    )
                }
            }
        }

        item {
            // UI 2.0 §06 ④：BASDAI 的「稳定期」结论胶囊挂在**全宽卡**标题行右侧。
            // ⚠️ 它曾经挂在「趋势」页两列小多图的 BASDAI 格上（`SmallTrendChart.trailing`），
            // 真机实测单格只有约 170dp，标题 + 末值 + 胶囊三段挤不下，标题被压成
            // 「BASDAI 总…」、末值与胶囊粘连 ⇒ 发布后回退到此处（全宽标题行空间充足）。
            // 判据与下方高危胶囊互补：< 阈值说「稳定期」，≥ 阈值说「需要讨论」，不会同时出现。
            val basdaiStable = o.basdaiLatest != null &&
                !ClinicalThresholds.basdaiHigh(o.basdaiLatest.total)
            SectionCard(
                title = stringResource(R.string.report_basdai_section),
                action = if (basdaiStable) {
                    {
                        StatusChip(
                            text = stringResource(R.string.report_basdai_stable),
                            tone = StatusTone.Success,
                        )
                    }
                } else {
                    null
                },
            ) {
                if (o.basdaiLatest == null) {
                    Text(stringResource(R.string.report_no_basdai), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        // v1.2.10（UI 2.0 批次 D「换图」）：环比从「另一格数字」收进「最新」的增量行。
                        // 拆成两格时，环比那格只有一个孤立差值，看不出它相对谁；收成增量行后
                        // 「最新 4.2/10 ▼ 环比 0.4」一眼就是一句话。方向着色遵循医学语义：
                        // BASDAI 是疾病活动度，**下降才是好转**，所以 < 0 标 success、> 0 标 danger。
                        val d = o.basdaiDelta
                        Box(Modifier.weight(1f)) {
                            StatTile(
                                label = stringResource(R.string.report_latest),
                                value = String.format(Locale.US, "%.1f/10", o.basdaiLatest.total),
                                delta = d?.let {
                                    stringResource(R.string.report_mom) + " " + String.format(Locale.US, "%.1f", abs(it))
                                },
                                deltaTone = when {
                                    d == null -> StatusTone.Neutral
                                    d < 0 -> StatusTone.Success
                                    d > 0 -> StatusTone.Danger
                                    else -> StatusTone.Neutral
                                },
                                trend = trendOf(d),
                            )
                        }
                        Box(Modifier.weight(1f)) {
                            StatTile(stringResource(R.string.exercise_count), "${o.basdaiCount30}")
                        }
                    }
                    if (ClinicalThresholds.basdaiHigh(o.basdaiLatest.total)) {
                        Spacer(Modifier.height(Spacing.xs))
                        StatusChip(
                            text = stringResource(R.string.basdai_high_alert_note),
                            tone = StatusTone.Danger,
                            icon = Icons.Rounded.WarningAmber,
                        )
                    }
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.report_flare_weight_section)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Box(Modifier.weight(1f)) {
                        StatTile(
                            stringResource(R.string.report_flare_count),
                            "${o.flareCount}" + if (o.flareActive) stringResource(R.string.stage_active_paren) else "",
                        )
                    }
                    // 体重增减本身没有「好坏」的医学方向（与症状、血压不同），
                    // 所以增量恒为 Neutral，只由箭头表达方向——设计稿 §5.8 的「医学语义」原则。
                    Box(Modifier.weight(1f)) {
                        val wd = o.weightDelta
                        StatTile(
                            label = stringResource(R.string.wellness_latest_weight),
                            value = o.weightLatest?.let { "${it.weightKg} kg" } ?: "—",
                            delta = wd?.let {
                                stringResource(R.string.trend_vs_last) + " " + String.format(Locale.US, "%.1f", abs(it))
                            },
                            trend = trendOf(wd),
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(Spacing.xl)) }
    }
}

/** 增量方向 → 箭头；null 与 0 都不画箭头（0 画箭头等于凭空造出一个「没变」的结论）。 */
private fun trendOf(delta: Double?): Trend = when {
    delta == null -> Trend.None
    delta > 0 -> Trend.Up
    delta < 0 -> Trend.Down
    else -> Trend.Flat
}

/**
 * 统计**加载失败**时的整页形态：说清失败原因 + 给重试入口。
 *
 * 为什么不是一句 Snackbar 就够了：`ReportViewModel.refresh()` 同时写 [ReportViewModel.message]
 * （转给全局 Snackbar，几秒后消失）与 `loadFailed`；只靠前者时，用户看到的是一条一闪而过的
 * 提示，加上一页**永远停在「统计加载中…」**的界面——两者叠加起来像"卡住了"，而不是"失败了"。
 * 失败必须留在页面上，且必须能就地重试（外部审查 §U-3）。
 *
 * 图标用 `WarningAmber` 而不是红色叉：统计失败是"这次没拿到"，不是数据被破坏，
 * 用 danger 色会把功能性问题说得像数据事故（与红线 2「danger 专色专用」同源考虑）。
 */
@Composable
private fun StatsErrorBlock(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier.padding(horizontal = Spacing.xxl, vertical = Spacing.huge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = cs.onSurfaceVariant,
            modifier = Modifier.size(Size.iconLg),
        )
        Text(
            text = stringResource(R.string.report_stats_failed_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onRetry, modifier = Modifier.heightIn(min = Size.touchMin)) {
            Text(stringResource(R.string.common_retry))
        }
    }
}

/**
 * 手上有旧数据、但**这一次**刷新失败了：保留旧数据，只在上方标一句「可能不是最新的」。
 *
 * 为什么不清空重来：同一份统计背后是几秒级的聚合查询，清空会让用户在一次网络/IO 抖动里
 * 失去整页可看的数据；而完全不提示则会让旧数字被当成新的（外部审查 §U-3 的第二种情形）。
 * 故取中间态：数据留着、状态标明、重试就在原地。
 */
@Composable
private fun StatsStaleNote(onRetry: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.medium, color = cs.secondaryContainer) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = stringResource(R.string.report_stats_stale),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = Size.touchMin)) {
                Text(stringResource(R.string.common_retry))
            }
        }
    }
}

/**
 * 审核卡 C2-11R1：周月报页的「无数据 / 失败 / 过期」三态，从 [PeriodicPage] 抽出。
 *
 * 为什么单独成函数：[PeriodicPage] 的圈复杂度在改动前已是 14（detekt 阈值 15，且不在基线里），
 * 把两处「是否失败」的判断直接写进去会顶到 16；本项目约定新代码不进基线，所以分支放在这里。
 * 三态与概览 / 趋势页同口径（外部审查 §U-3）：无数据 + 失败 → 错误块；无数据 → 骨架屏；
 * 有数据 + 失败 → 保留数据并标注可能过期；有数据且没失败 → 什么都不画（不占任何间距）。
 *
 * 用 `internal` 而不是 `private`：本卡提交时它还没有调用方（C2-11R2 才接线），
 * `private` 会让 detekt 的 UnusedPrivateMember 挡住这次中间提交。
 */
@Composable
internal fun PeriodicStatusBlock(hasData: Boolean, failed: String?, onRetry: () -> Unit) {
    when {
        !hasData && failed != null -> StatsErrorBlock(message = failed, onRetry = onRetry)
        !hasData -> LoadingBlock(minHeight = 240.dp, label = stringResource(R.string.report_stats_loading_dots))
        failed != null -> StatsStaleNote(onRetry = onRetry)
    }
}

// ======================= 趋势 =======================

@Composable
private fun TrendsPage(
    t: ReportRepository.Trends?,
    days: Int,
    onDays: (Int) -> Unit,
    loadFailed: String?,
    onRetry: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        // v1.0.45：时间范围切换**钉在顶部**，不随 6 张图滚走
        //（FilterChip 形态与 48dp 触摸下限沿用项目既有约定）
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrendRangeChip(stringResource(R.string.report_range_7d), days == 7) { onDays(7) }
            TrendRangeChip(stringResource(R.string.report_range_30d), days == 30) { onDays(30) }
            TrendRangeChip(stringResource(R.string.report_range_90d), days == 90) { onDays(90) }
        }
        Box(Modifier.weight(1f)) {
            if (t == null) {
                if (loadFailed != null) {
                    // 与概览页同口径：首次就没拿到数据时不能继续摆骨架屏，否则"失败"看起来像"正在算"。
                    StatsErrorBlock(message = loadFailed, onRetry = onRetry)
                } else {
                    LoadingBlock(minHeight = 240.dp, label = stringResource(R.string.report_stats_loading_dots))
                }
            } else {
                // 旧数据 + 本次刷新失败：顶部标一句，数据照旧展示。
                if (loadFailed != null) StatsStaleNote(onRetry = onRetry)
                TrendCharts(t)
            }
        }
    }
}

@Composable
private fun TrendRangeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        modifier = Modifier.heightIn(min = Size.touchMin),
    )
}

/**
 * 趋势页正文（v1.0.54 方案 C）：**2 列小多图**同屏 + 共享时间轴，并新增 **ESR / CRP**。
 *
 * **为什么要小多图**：原先 6 个指标各占一张大图，要滚很久才能对「这几周是不是一起动的」
 * 有个大概印象——而那恰恰是趋势页最该回答的问题。压成小多图后可以同屏比。
 *
 * **为什么必须有共享时间轴**：小多图的全部价值在于「同一时间点上下对齐着看」。
 * 若每格按自己的数据范围铺开横轴，各格 0%–100% 对应的日期都不一样，
 * 叠着看就会得出错误结论。故窗口由 [sharedWindow] 在**全部序列的日期并集**上算一次、全格共用。
 *
 * **代价与补偿**：小图不标刻度、不能拖动读数。为不丢能力，**点任一格可展开成 v1.0.45 的大图**
 * （[TrendChart]，含拖动读数与读数摘要）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrendCharts(t: ReportRepository.Trends) {
    val cs = MaterialTheme.colorScheme

    // ---- 数据 → 点列（逐项 remember，避免每次重组重算）----
    val basdaiPoints = remember(t.basdai) { t.basdai.map { TrendPoint(it.date, it.total.toFloat()) } }
    val painPoints = remember(t.symptom) {
        t.symptom.mapNotNull { s -> s.painScore?.let { TrendPoint(s.date, it.toFloat()) } }
    }
    val stiffPoints = remember(t.symptom) {
        t.symptom.mapNotNull { s -> s.morningStiffnessMin?.let { TrendPoint(s.date, it.toFloat()) } }
    }
    val weightPoints = remember(t.weight) { t.weight.map { TrendPoint(it.date, it.weightKg.toFloat()) } }
    val bpPoints = remember(t.vitals) {
        t.vitals.mapNotNull { v -> v.bpSys?.let { TrendPoint(v.date, it.toFloat()) } }
    }
    val hrPoints = remember(t.vitals) {
        t.vitals.mapNotNull { v -> v.heartRate?.let { TrendPoint(v.date, it.toFloat()) } }
    }

    val noDataText = stringResource(R.string.common_no_data)
    val noLabText = stringResource(R.string.report_no_lab_data)

    val vitalsSeries = listOf(
        MiniSeries(
            key = "basdai",
            title = stringResource(R.string.report_basdai_trend),
            unit = "",
            points = basdaiPoints,
            threshold = ClinicalThresholds.BASDAI_HIGH,
            thresholdInclusive = true,
            accent = cs.primary,
            emptyText = noDataText,
        ),
        // 疼痛是 0-10 分自评，不是时长：旧写法借了 exercise_minute_suffix（" 分"），
        // 迷你图读数因此显示成「7 分」——与概览页的 "%.1f/10" 两套口径，且"分"在此处
        // 读作"分钟"（晨僵就在下一格用" 分钟"）。这里改用 "/10"，与概览页同义。
        // threshold 用 PAIN_SEVERE（7/10，临床中重度分界）：有了阈值线，"超阈值次数"
        // 才有落点，否则这条序列在图上永远只是"看起来还行"。
        MiniSeries(
            key = "pain",
            title = stringResource(R.string.symptom_pain_score),
            unit = "/10",
            points = painPoints,
            threshold = ClinicalThresholds.PAIN_SEVERE.toFloat(),
            thresholdInclusive = true,
            accent = cs.secondary,
            emptyText = noDataText,
        ),
        MiniSeries("stiff", stringResource(R.string.symptom_morning_stiffness), stringResource(R.string.exercise_minute_space_suffix), stiffPoints, null, cs.secondary, noDataText),
        MiniSeries("weight", stringResource(R.string.vitals_weight), " kg", weightPoints, null, cs.primary, noDataText),
        // 收缩压旧写法用 cs.error 当 accent —— 那是"整条线/末点/读数"都染成报错色，
        // 于是血压 118/76 这种正常值看着也像警报；同时 threshold 传的是 null，
        // 真正该被看见的「哪几天超过 140」反而没有任何标记。两处对调回来：
        // accent 用中性序列色（与同表的心率同为 tertiary），超阈值交给 danger 阈值虚线。
        MiniSeries(
            key = "bp",
            title = stringResource(R.string.vitals_bp_systolic),
            unit = " mmHg",
            points = bpPoints,
            threshold = ClinicalThresholds.BP_HIGH_SYS.toFloat(),
            thresholdInclusive = true,
            accent = cs.tertiary,
            emptyText = noDataText,
        ),
        MiniSeries("hr", stringResource(R.string.vitals_heart_rate), " bpm", hrPoints, null, cs.tertiary, noDataText),
    )

    // 炎症指标：ESR / CRP 恒占两格（没数据就明写「暂无」并给出取数入口，而不是悄悄不显示）。
    // 标题只用中文名：格子窄，带上英文缩写会被右侧数值挤成省略号（v1.0.55 之前的实测观感问题）；
    // 缩写仍出现在无障碍描述与展开后的大图标题里。
    val labSeries = t.labs.map { lab ->
        MiniSeries(
            key = "lab-${lab.indicator.code}",
            title = stringResource(lab.indicator.labelRes),
            unit = " ${lab.indicator.canonicalUnit}",
            sheetTitle = "${stringResource(lab.indicator.labelRes)} ${lab.indicator.abbr}",
            points = lab.points.map { TrendPoint(it.date, it.value) },
            threshold = lab.threshold,
            thresholdInclusive = lab.thresholdInclusive,
            accent = cs.tertiary,
            emptyText = noLabText,
            caveat = if (lab.points.isEmpty()) {
                stringResource(R.string.report_lab_import_hint)
            } else {
                labCaveat(lab)
            },
        )
    }

    // ⚠️ **两套独立的时间轴**：化验是几个月一次的稀疏采样，与每日/每周记录放在同一根轴上，
    // 要么把化验挤成右侧一个点，要么把日常指标压成左侧一条线——两边都失去意义。
    // 故日常指标共用一个轴（跟随 7/30/90 天），化验单独一个轴（不设界、展示全部记录）。
    val vitalsWindow = remember(basdaiPoints, painPoints, stiffPoints, weightPoints, bpPoints, hrPoints) {
        sharedWindow(listOf(basdaiPoints, painPoints, stiffPoints, weightPoints, bpPoints, hrPoints).map { pts -> pts.map { it.date } })
    }
    val labWindow = remember(t.labs) {
        sharedWindow(t.labs.map { lab -> lab.points.map { it.date } })
    }

    var expanded by remember { mutableStateOf<MiniSeries?>(null) }

    // v1.2.15（外部审查 §U-2）：`GridCells.Fixed(2)` 在 320dp 窄屏 / 大字号下会把每格压到
    // 约 138dp 甚至更窄，格子里的标题、末值、读数行互相挤兑（真机上表现为标题被省略号截断）。
    // 改成 Adaptive 后「放不下就降一列」，最小宽度随系统字号整倍放大——判据在
    // [trendGridMinCell]（纯函数，有单测）：360dp 屏仍是两列（保持原有观感），
    // 320dp 屏与 1.3× 字号降为一列。
    val minCell = trendGridMinCell(LocalDensity.current.fontScale)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = minCell),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (vitalsWindow != null) {
            item(key = "axis", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.report_shared_axis, vitalsWindow.first, vitalsWindow.second),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        items(vitalsSeries, key = { it.key }) { s ->
            MiniSeriesCell(s, vitalsWindow) { expanded = s }
        }
        item(key = "lab-header", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(stringResource(R.string.report_inflammation_section), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.report_inflammation_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        if (labWindow != null) {
            item(key = "lab-axis", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.report_lab_axis, labWindow.first, labWindow.second),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        items(labSeries, key = { it.key }) { s ->
            MiniSeriesCell(s, labWindow) { expanded = s }
        }
        item(key = "tail", span = { GridItemSpan(maxLineSpan) }) {
            Spacer(Modifier.height(Spacing.xl))
        }
    }

    expanded?.let { s ->
        ModalBottomSheet(onDismissRequest = { expanded = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.xxxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Text(s.sheetTitle, style = MaterialTheme.typography.titleMedium)
                TrendChart(
                    points = s.points,
                    unit = s.unit,
                    label = s.sheetTitle,
                    threshold = s.threshold,
                    thresholdInclusive = s.thresholdInclusive,
                    accent = s.accent,
                )
                // V-3（外部 UI 审查）：图上只有拖动手势能读到单个点，读屏用户听不到、
                // 手指抖的人也停不住。补一份同数据源同单位的逐日文本列表，默认收起。
                DailyValuesList(points = s.points, unit = s.unit)
                s.caveat?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}

/** 小多图的一格：标题 / 单位 / 颜色在组合期解析好，避免把资源 id 塞进数据模型。 */
private data class MiniSeries(
    val key: String,
    val title: String,
    val unit: String,
    val points: List<TrendPoint>,
    val threshold: Float?,
    val accent: Color,
    val emptyText: String,
    val caveat: String? = null,
    /** 展开成大图时的标题（格子窄，这里可以带英文缩写）。默认与格子标题相同。 */
    val sheetTitle: String = title,
    /**
     * 「超阈值」是否含等于：与各序列的判读口径同源（临床阈值 ≥，化验单按参考范围的包含性）。
     * 默认 false 仅为兼容旧调用；带阈值的四个声明都显式传入。
     */
    val thresholdInclusive: Boolean = false,
)

/** 单格：包一层浅容器（小多图靠边界彼此区分），点开进入大图。 */
@Composable
private fun MiniSeriesCell(
    s: MiniSeries,
    window: Pair<String, String>?,
    onExpand: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        SmallTrendChart(
            title = s.title,
            points = s.points,
            unit = s.unit,
            threshold = s.threshold,
            fromDate = window?.first.orEmpty(),
            toDate = window?.second.orEmpty(),
            emptyText = s.emptyText,
            accent = s.accent,
            caveat = s.caveat,
            onClick = onExpand,
            modifier = Modifier.padding(Spacing.sm),
        )
    }
}

/**
 * 化验序列的补注。
 *
 * 单位缺失 / 认不出都必须**说出来**：这类数据我们没画进图里，
 * 若不说，用户会把「图上没有」理解成「没测过」，而实际是「测了但没纳入」。
 *
 * ⚠️ **「同日多条不同数值」不再出补注**（v1.0.58）：v1.0.57 曾在此追加一行
 * 「有 N 个日期存在多条不同数值（均已画出）」，但那些值**本来就已经全部画出来了**——
 * 图上的一段竖线已把话说清楚；再挂一行文字只会把格子撑高、破坏 2 列小多图的整齐
 * （用户实测反馈）。故这里只保留「有数据被排除在外」这一类**图上看不出来**的说明。
 */
@Composable
private fun labCaveat(lab: LabTrend): String? {
    val mismatch = lab.unitMismatch
    val assumed = lab.unitAssumed
    val unit = lab.indicator.canonicalUnit
    val m = if (mismatch > 0) stringResource(R.string.report_lab_unit_mismatch, mismatch) else null
    val a = if (assumed > 0) stringResource(R.string.report_lab_unit_assumed, assumed, unit) else null
    return listOfNotNull(m, a).joinToString(stringResource(R.string.ui_list_separator_semicolon)).ifBlank { null }
}

// 趋势图已抽到 ui/components/TrendChart.kt
// （按日期时间轴 / 自适应刻度 / 数据点与末点数值 / 读数摘要 / 阈值入轴槽 / 拖动读数 / 无障碍摘要）

// ======================= 周月报 =======================

/**
 * B4 周报 / 月报的均值口径：统一保留 1 位小数（与概览页 "%.1f/10" 同精度）。
 * 均值天然是小数，不做"整值去尾"，否则疼痛/晨僵/BASDAI/体重在图上与列表里的精度会不一致。
 */
private fun avg1(v: Double): String = String.format(Locale.US, "%.1f", v)

/**
 * B4 周月报页：7 天 / 30 天窗口的结构化小结。
 * 逐行「标签 : 数值」直接复用 KeyValueRow（全 App 唯一键值行形态），不另起一套行样式；
 * 这里只做"回看"，所以不摆进度条与达标色——进度语义交给概览页。
 */
@Composable
private fun PeriodicPage(
    vm: ReportViewModel,
    p: ReportRepository.PeriodicReport?,
    days: Int,
) {
    // 进入本页签时按当前窗口取一次数（保留上次结果不清空，避免来回切页签时闪空态）；
    // 之后切窗口由 chips 走 vm.setPeriodDays 直接重载，不会重复触发这里。
    // v1.0.86（批次 11）：重复触发已在 VM 侧按"参数"去重（loadPeriodic），这里保持不变——
    // 页签滑出视口被 pager 释放后重新进入仍会走这一行，但窗口没变就是空操作。
    LaunchedEffect(Unit) { vm.loadPeriodic(days) }
    // 审核卡 C2-11R2：周月报自己的失败态（C2-01 / C2-10）。委派属性无法智能转型，先取成局部值。
    val periodicFailed = vm.periodicFailed.collectAsStateWithLifecycle().value

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item { Spacer(Modifier.height(Spacing.md)) }

        item {
            // 审核卡 C2-11R2：加载 / 失败 / 过期提示与窗口切换同在一个 item 里，紧贴 chips 下方。
            // 不单独占一个 item：LazyColumn 会给每个 item 之间加 spacedBy 间距，有数据且没失败时
            // PeriodicStatusBlock 什么都不画，单独成 item 会凭空多出一道 12dp 空隙。
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                // 窗口切换：沿用项目既有 FilterChip 形态（SymptomScreen 今天 / 昨天），并满足 48dp 触摸下限
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = days == 7,
                        onClick = { vm.setPeriodDays(7) },
                        label = { Text(stringResource(R.string.report_periodic_week)) },
                        modifier = Modifier.heightIn(min = Size.touchMin),
                    )
                    FilterChip(
                        selected = days == 30,
                        onClick = { vm.setPeriodDays(30) },
                        label = { Text(stringResource(R.string.report_periodic_month)) },
                        modifier = Modifier.heightIn(min = Size.touchMin),
                    )
                }
                PeriodicStatusBlock(hasData = p != null, failed = periodicFailed, onRetry = { vm.loadPeriodic(days) })
            }
        }

        if (p != null) {
            item {
                // 副标题回显"这份数据是哪一段"，与上方 chips 互为确认（取 p.days，反映真实取数窗口）
                SectionCard(
                    title = stringResource(R.string.report_tab_periodic),
                    subtitle = stringResource(
                        if (p.days == 7) R.string.report_periodic_week else R.string.report_periodic_month,
                    ),
                ) {
                    // v1.0.76（批次 3a）：记录内完成度——零分母不给百分比（「暂无」而不是 0%），
                    // 分母（共 N 条记录）写进同一行的括号里；按需（PRN）另起一行单独报数
                    KeyValueRow(
                        label = stringResource(R.string.report_periodic_med_adherence),
                        value = if (p.medTotal == 0) {
                            stringResource(R.string.report_completion_empty)
                        } else {
                            stringResource(
                                R.string.report_periodic_value_adherence,
                                p.medRatePct, p.medDone, p.medPartial, p.medSkipped, p.medTotal,
                            )
                        },
                    )
                    if (p.medPrnCount > 0) {
                        KeyValueRow(
                            label = stringResource(R.string.report_periodic_med_prn),
                            value = stringResource(R.string.report_periodic_value_prn, p.days, p.medPrnCount),
                        )
                    }

                    // 补剂依从：字段与阈值口径同用药（部分完成计 0.5）
                    KeyValueRow(
                        label = stringResource(R.string.report_periodic_supp_adherence),
                        value = if (p.suppTotal == 0) {
                            stringResource(R.string.report_periodic_none)
                        } else {
                            stringResource(
                                R.string.report_periodic_value_adherence,
                                p.suppRatePct, p.suppDone, p.suppPartial, p.suppSkipped, p.suppTotal,
                            )
                        },
                    )

                    // 运动：exDoneDays 是"有完成记录的天数"，非完成条数
                    KeyValueRow(
                        label = stringResource(R.string.report_periodic_exercise),
                        value = stringResource(R.string.report_periodic_value_exercise, p.exDoneDays, p.exMinutes),
                    )

                    // 症状：两个均值都有才带出疼痛 / 晨僵，否则退化为只报记录天数
                    val avgPain = p.avgPain
                    val avgStiffness = p.avgStiffnessMin
                    KeyValueRow(
                        label = stringResource(R.string.report_periodic_symptom),
                        value = if (avgPain != null && avgStiffness != null) {
                            stringResource(
                                R.string.report_periodic_value_symptom_pain,
                                p.symptomDays, avg1(avgPain), avg1(avgStiffness),
                            )
                        } else {
                            stringResource(R.string.report_periodic_value_symptom, p.symptomDays)
                        },
                    )

                    // BASDAI：窗口内没做过则"暂无"，避免"0 次 · 平均 —"这类残句
                    KeyValueRow(
                        label = stringResource(R.string.report_periodic_basdai),
                        value = if (p.basdaiCount == 0) {
                            stringResource(R.string.report_periodic_none)
                        } else {
                            stringResource(
                                R.string.report_periodic_value_basdai,
                                p.basdaiCount, p.basdaiAvg?.let { avg1(it) } ?: "—",
                            )
                        },
                    )

                    // 体重：取窗口内最近一次，不显示"波动"（那属于趋势页）
                    KeyValueRow(
                        label = stringResource(R.string.report_periodic_weight),
                        value = p.weightLatest?.let { stringResource(R.string.report_periodic_value_weight, avg1(it)) }
                            ?: stringResource(R.string.report_periodic_none),
                    )

                    // 发作
                    KeyValueRow(
                        label = stringResource(R.string.report_periodic_flare),
                        value = stringResource(R.string.report_periodic_value_flare, p.flareCount),
                    )

                    // 复诊 / 检查：本期次数 + 下一次复诊（未来时，与本期计数分开陈述）
                    KeyValueRow(
                        label = stringResource(R.string.report_periodic_checkup),
                        value = stringResource(R.string.report_periodic_value_checkup, p.checkupCount),
                    )
                    if (!p.nextCheckupDate.isNullOrBlank()) {
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            stringResource(R.string.report_periodic_next_checkup, p.nextCheckupDate),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(Spacing.xl)) }
    }
}


// ======================= 公共 =======================
// SectionCard 已统一到 ui/components/Cards.kt（此前 5 份同名实现在此收口）
