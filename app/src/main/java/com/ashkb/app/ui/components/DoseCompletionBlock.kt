package com.ashkb.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.ashkb.app.R
import com.ashkb.app.domain.AdherenceCalc
import com.ashkb.app.domain.AdherenceTier
import com.ashkb.app.domain.ClinicalThresholds
import com.ashkb.app.ui.theme.DataLarge
import com.ashkb.app.ui.theme.DataSmall
import com.ashkb.app.ui.theme.Size
import com.ashkb.app.ui.theme.Spacing
import com.ashkb.app.ui.theme.StatusTone
import com.ashkb.app.ui.theme.accent

/**
 * v1.0.77（批次 3b）：**用药完成度（计划剂量口径）** + 次级「记录内完成度」的一体化展示块。
 * v1.0.82（批次 8）：按维护者反馈瘦身——块内重复标题只在调用方没印标题时出现（见 [showTitle]）、
 * 「覆盖起点」整行删除、口径说明压成一句。**口径逻辑与百分比一个字节都没动，只动展示。**
 *
 * 为什么两套口径要挤在同一个组件里、而不是各写一段：
 * 它们的分母不一样（计划剂量数 vs 已记录条数），**必须成对出现并解释差别**——
 * 单独看任何一个都会得出错误结论（计划口径漏记会掉分；记录口径漏记根本不掉分）。
 * 收在一处还保证药单弹层与报表卡片用的是同一套文案，不会一处改了另一处没改。
 *
 * 展示口径（每一条都是上面「不得给出无据结论」原则的落实）：
 *  · `rate == null`（无计划快照）→ 显示「—（暂无计划快照）」+ 原因，**不给百分比、不给达标判定**；
 *  · 有计划快照 → 百分比 + 「完成 / 部分 / 跳过 / 未记录」四段拆分（缺任何一段都会让用户对不上数）；
 *  · 最后一句说明两个口径的分母差别，避免用户以为两个百分比在打架。
 *
 * @param dose 计划剂量口径的汇总（来自 `AdherenceCalc.doseCompletion`，调用方须先滤掉未到点的槽位）
 * @param record 记录内完成度（来自 `AdherenceCalc.completion`）——**次级说明行**，它覆盖更早的历史
 * @param days 统计窗口（天）；两套口径必须是同一个窗口
 * @param showTitle 块内是否自印标题。药单弹层顶部只有「药名 + 剂量」，指标叫什么得由本块交代，
 *   故默认 `true`；报表卡片的外层 [com.ashkb.app.ui.components.SectionCard] 已经印了**同一句**标题，
 *   那边传 `false`——同一句标题只印一次，印两遍就是维护者说的「废话」。
 * @param useRingIndicator 主指标是否改用环形进度可视化（见 [DoseRatioRing]）代替纯文字 +
 *   线性进度条。默认 `false`，保持药单历史弹层现状；v1.3.1 起报表卡片传 `true`，对应移动端
 *   复诊报告重排版方案里已经视觉验证过的 90dp 环形布局。为什么两个调用方可以不一致：药单弹层
 *   是逐条浏览场景，线性进度条配合下方「已服/部分/跳过/未服」拆分文案更适合逐行对照；报表
 *   卡片是一屏略读场景，环形视觉更快抓住整体达标情况——这不是风格摇摆，是两个场景本身不同。
 */
@Composable
fun DoseCompletionBlock(
    dose: AdherenceCalc.DoseCompletion,
    record: AdherenceCalc.Completion,
    days: Int,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    useRingIndicator: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (showTitle) {
            Text(
                stringResource(R.string.dose_completion_plan_title, days),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        val rate = dose.ratePct
        if (rate == null) {
            Text(
                stringResource(R.string.dose_completion_no_plan),
                style = DataLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.dose_completion_no_plan_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val tone = completionTone(rate)
            // v1.0.90（批次 15）：本行改走 [WeightedTrailingRow]（正文列 weight(1f) + 徽标前固定间距）。
            // 此前这里与报表页内联的那一份各写一套，v1.0.82 只动了报表内联的那一份 → 走本组件的
            // 报表首卡与药单历史弹层里的「达标」徽标一直是零宽（维护者两次截图反馈的其实是同一个形状）。
            // 宽度规则收进组件后两处不可能再分叉；组件内为什么必须 fill = true 见其 KDoc。
            // v1.3.1：展示逻辑按 useRingIndicator 分叉，整段抽进 [DoseRateSummaryRow]——参照
            // 本项目 UI 第二轮审核 C2-11 的教训，曾经把两个新增 if 直接写在 ReportScreen.kt 的
            // PeriodicPage 函数体内，让它的 cyclomatic complexity 从 14 跳到 16，撞穿 detekt
            // 阈值 15，一轮构建直接 BUILD FAILED。本函数自身的分支数（showTitle 判断 +
            // rate==null 判断）保持不变，新增的两个 if 全部计入新函数自己的复杂度预算。
            DoseRateSummaryRow(rate = rate, dose = dose, tone = tone, useRingIndicator = useRingIndicator)
        }
        RecordCompletionLine(record = record, days = days)
        // v1.0.82（批次 8）：口径说明从一段压成一句。它是两个百分比不打架的唯一解释，**不能删**。
        Text(
            stringResource(R.string.dose_completion_scope_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 次级说明行：记录内完成度（分母 = 已记录条数）。
 *
 * 沿用报表既有的两段式（标签行 + 数值行），不另造格式：同一指标在周月报里就是「记录内完成度（N 天）」
 * 紧跟「85%（完成 3 · 部分 1 · 跳过 1，共 5 条记录）」——同一份数据在两处显示成两种样子只会让人怀疑。
 */
@Composable
private fun RecordCompletionLine(record: AdherenceCalc.Completion, days: Int) {
    Text(
        stringResource(R.string.report_adherence_days, days),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val rate = record.ratePct
    Text(
        if (rate == null) {
            // 零分母不给百分比（「—（暂无记录）」）——0% 会被读成「一条都没完成」
            stringResource(R.string.report_completion_empty)
        } else {
            stringResource(
                R.string.report_periodic_value_adherence,
                rate, record.done, record.partial, record.skipped, record.total,
            )
        },
        style = MaterialTheme.typography.bodyMedium,
    )
}

/**
 * 完成度档位配色：档位判定只走 [ClinicalThresholds.completionTier]，这里只把档位映射成色调
 * （v1.3.18 P3-19；PDF 的 ringColorFor 同样消费该档位）。
 */
private fun completionTone(rate: Int): StatusTone = when (ClinicalThresholds.completionTier(rate)) {
    AdherenceTier.Good -> StatusTone.Success
    AdherenceTier.Fair -> StatusTone.Warning
    AdherenceTier.Low -> StatusTone.Danger
}

/**
 * 「rate != null」分支的主指标展示：[WeightedTrailingRow]（百分比/环形 + 拆分文案 + 达标徽标）
 * 加上可选的线性进度条。单独抽成函数是为了让 [useRingIndicator] 的分支判断不计入
 * [DoseCompletionBlock] 自身的 cyclomatic complexity——详见 v1.3.1 改动记录里引用的 C2-11 教训。
 */
@Composable
private fun DoseRateSummaryRow(
    rate: Int,
    dose: AdherenceCalc.DoseCompletion,
    tone: StatusTone,
    useRingIndicator: Boolean,
) {
    // 2026-12-03（§7-B 真机走查）：百分比/环形与「达标」徽标单独一行，四段拆分**移到整行宽度**。
    // 旧写法把拆分文案塞进 WeightedTrailingRow 的正文列（整行宽 − 90dp 环 − 徽标 − 间距），
    // 窄屏上只剩一百多 dp，于是「完成 20 · 部分 1 · 跳过 7」折成「跳过」/「7」两行，
    // 数字被从词组里撕出来（真机截图 v132-05-report-top.png）。
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (useRingIndicator) {
            DoseRatioRing(rate = rate, tone = tone)
        } else {
            Text("$rate%", style = DataLarge, color = tone.accent())
        }
        Spacer(Modifier.width(Spacing.sm))
        ClinicalThresholds.completionLabel(rate)?.let { StatusChip(stringResource(it), tone) }
    }
    Text(
        stringResource(
            R.string.dose_completion_plan_breakdown,
            dose.done, dose.partial, dose.skipped, dose.missed, dose.planned,
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    )
    if (!useRingIndicator) {
        // 数字与进度条必须同色（同 tone）——曾出现过「数字红、进度条绿」的矛盾观感
        LinearProgressIndicator(
            progress = { rate / 100f },
            modifier = Modifier.fillMaxWidth(),
            color = tone.accent(),
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

/**
 * 服药打卡主指标的环形可视化：外层固定 [Size.ringDiameter] 的正方形画布，环形进度条
 * 铺满整个画布（[Modifier.fillMaxSize]，不留内边距），百分比文字用 [Modifier.align]
 * 絶对定位叠在画布正中心。
 *
 * 为什么文字不借用进度条组件自带的任何"居中"参数：Web 端 mockup 踩过的坑是——图表库按
 * 标题默认占位（通常在顶部）预留边距，即使把标题 verticalAlign 设成 middle，预留的边距
 * 也不会跟着重新计算，环会被这段看不见的边距挤歪、裁切。Compose 的 [CircularProgressIndicator]
 * 本身没有标题/图例这类子系统，不会有同样的 bug，但这里仍然按「画布尺寸与文字位置完全
 * 解耦」的同一原则写：文字永远用 [Modifier.align] 钉在 [Box] 几何中心，不依赖进度条内部
 * 怎么画、占多大面积。
 */
@Composable
private fun DoseRatioRing(rate: Int, tone: StatusTone) {
    // v1.3.18（P3-18）：字号放大时百分比文字会溢出 90dp 固定环——画布与环宽随 fontScale 同步放大（封顶 1.6×）。
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    Box(modifier = Modifier.size(Size.ringDiameter * scale)) {
        CircularProgressIndicator(
            progress = { rate / 100f },
            modifier = Modifier.fillMaxSize(),
            color = tone.accent(),
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            strokeWidth = Size.ringStroke * scale,
        )
        Text(
            "$rate%",
            style = DataSmall,
            color = tone.accent(),
            modifier = Modifier.align(Alignment.Center),
        )
    }
}
