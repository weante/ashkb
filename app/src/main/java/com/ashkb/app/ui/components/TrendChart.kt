package com.ashkb.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Size as GeometrySize

import com.ashkb.app.R
import com.ashkb.app.ui.theme.Clinical
import com.ashkb.app.ui.theme.Motion
import com.ashkb.app.ui.theme.Size
import com.ashkb.app.ui.theme.Spacing
import java.util.Locale
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** 趋势图数据点。`date` 为 ISO 日期串（yyyy-MM-dd）。 */
data class TrendPoint(val date: String, val value: Float)

/** 刻度间隔上限：再多就会让标签互相挤压（真实可容纳数由可用高度与实测字高决定）。 */
private const val MAX_TICK_INTERVALS = 5

/**
 * 趋势折线图（零第三方依赖，Canvas 自绘）。
 *
 * v1.0.45 起（第三轮审查后的趋势页改造，方案 A）：
 *  1. **X 轴按日期真实间隔定位**。此前用 `i / (size-1)` 等距铺点，于是「隔 3 天测一次」与
 *     「隔 3 小时测一次」画出来一样长——时间轴在骗人。[dayOffsetsOf] 取各点相对首点的天数偏移，
 *     任一日无法解析时回退等距，保证不会因一行脏数据整体不出图。
 *  2. **刻度数按可用高度与实测字高自适应**（[niceScale] 的 `maxIntervals`）。此前写死 `(hi-lo)/4`，
 *     5 个标签在矮画布 / 大字号下必然互相压叠。
 *  3. **画布高度确定化**（`height` 而非 `heightIn(min)`），不再依赖父级约束。
 *  4. **每个数据点画标记、末点直接标数值**——不拖动也能读到数；点太密时自动只留末点，避免糊成一条。
 *  5. **阈值标签移出数据区**：进左侧轴槽，且其宽度参与轴宽计算；与刻度同高时让位给阈值标签。
 *  6. 图上方补一行**读数摘要**（当前 / 较首次 / 均值 / 超阈值次数）。
 *
 * 另保留原有能力：虚线网格、圆头折线 + 渐变填充、首/中/尾三个日期刻度、拖动读数气泡、
 * TalkBack 文本摘要、入场动画只对新数据播一次。
 *
 * v1.3.7（B12）：`thresholdInclusive` = 阈值是否「含等于」。临床判读多数是「≥ 阈值即异常」
 * （BASDAI ≥ 4.0 高活动度、疼痛 ≥ 7 重度、收缩压 ≥ 140 偏高），而化验单的「≤ 上限正常」
 * 则相反（> 上限才算超）。摘要里的「超阈值 n/N 次」必须与各页判读同口径，故由调用方按序列传
 * （默认沿用严格大于）。
 */
@Composable
fun TrendChart(
    points: List<TrendPoint>,
    unit: String,
    label: String,
    modifier: Modifier = Modifier,
    threshold: Float? = null,
    thresholdInclusive: Boolean = false,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    // v1.3.13（Zcode P1-8）：非有限值（NaN / ±∞，历史脏数据可能已入库）不参与绘图与摘要——
    // 否则 niceScale 得 NaN、fmtValue 的 roundToInt() 直接抛 IllegalArgumentException 崩页。
    val pts = remember(points) { points.filter { it.value.isFinite() } }

    if (pts.isEmpty()) {
        EmptyState(
            icon = Icons.Outlined.ShowChart,
            title = stringResource(R.string.common_no_data),
            body = stringResource(R.string.report_trend_wait_note),
        )
        return
    }

    val cs = MaterialTheme.colorScheme
    val cl = Clinical.colors
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    // 文字随系统字号缩放：画布高度同步放宽，避免大字号下标签互相压叠
    val chartHeight = Size.chartHeight * density.fontScale.coerceIn(1f, 1.6f)

    val axisStyle: TextStyle = MaterialTheme.typography.labelSmall.copy(color = cs.onSurfaceVariant)

    // v1.2.10（UI 2.0 批次 D「换图」）：读数气泡改成**深色实心**（设计稿 §5.10
    // 「端点白环强调 + 深色气泡读数（tnum）」）。取 brand-strong #084F73（设计稿 §2.1），
    // 深浅两主题都用同一个值——它是品牌深色，在浅底上对比 8:1 以上，在深底上也比
    // surfaceContainerLowest 更"重"，是图上唯一需要被读到的数字。
    val bubbleBg = Color(0xFF084F73)
    val bubbleFg = Color.White
    val lastValueStyle: TextStyle = MaterialTheme.typography.labelMedium.copy(color = bubbleFg)

    // v1.2.10（UI 2.0 批次 D「换图」）：网格与轴一律**实线 hairline**，不再用虚线。
    // 设计稿 §5.10：「网格只留横线、hairline 色」——虚线在真机高密度屏上会与数据线的
    // 圆头短划混淆，实线发线则退成背景纹理，读数时不会被误当成数据。
    // 阈值线反过来：它是**结论线**，按 §5.10 用 danger 虚线并直接标注数值，
    // 与网格在"线型"上彻底分开（网格实线 / 阈值虚线）。
    val linePx = with(density) { 2.dp.toPx() }
    val lineStroke = remember(linePx) {
        Stroke(width = linePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    // 阈值虚线：与网格（实线）在线型上分开，一眼能认出"这是结论线不是背景纹理"
    val thresholdDash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) }
    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    // 面积渐变 12% alpha（原 16%）：批次 A 把页面底换成冷瓷白后，16% 的填充在新底色上
    // 偏"重"，压过了 2px 主线的可读性；12% 是设计稿给的规范值。
    val fillBrush = remember(accent) {
        Brush.verticalGradient(colors = listOf(accent.copy(alpha = 0.12f), Color.Transparent))
    }
    val thresholdTextStyle = remember(axisStyle, cl.danger) { axisStyle.copy(color = cl.danger) }
    val dotPx = with(density) { Size.chartDot.toPx() }

    // ---- 刻度数自适应：按「画布净高 ÷ (实测字高 + 间隙)」决定最多几段 ----
    val tickHeightPx = remember(axisStyle, textMeasurer) {
        textMeasurer.measure("0", axisStyle).size.height.toFloat()
    }
    val plotHeightPx = with(density) { (chartHeight - Spacing.sm - Spacing.xxl).toPx() }
    val tickGapPx = with(density) { Spacing.sm.toPx() }
    val maxIntervals = (plotHeightPx / (tickHeightPx + tickGapPx))
        .toInt().coerceIn(2, MAX_TICK_INTERVALS)

    val summary = remember(pts, threshold, thresholdInclusive) {
        summarizeValues(pts, threshold, thresholdInclusive)
    }
    val scale = remember(pts, threshold, maxIntervals) {
        niceScale(pts.map { it.value }, threshold, maxIntervals)
    }
    val vMin = scale.first
    val vMax = scale.second
    val step = scale.third

    val ticks = remember(scale) {
        buildList {
            var v = vMin
            var guard = 0
            while (v <= vMax + 1e-4f && guard < 24) {
                add(v)
                v += step
                guard++
            }
        }
    }

    // 文本只在组合期测量一次（旧实现每次重绘 new 7 个 Paint）
    val tickLayouts = remember(ticks, step, axisStyle) {
        ticks.map { textMeasurer.measure(tickLabel(it, step), axisStyle) }
    }
    // 阈值文字进左侧轴槽，宽度必须参与轴宽计算，否则会与标签争位或溢出画布
    val thresholdLayout = remember(threshold, step, thresholdTextStyle, textMeasurer) {
        threshold?.let { textMeasurer.measure(tickLabel(it, step), thresholdTextStyle) }
    }
    val axisWidthPx = (listOfNotNull(
        tickLayouts.maxOfOrNull { it.size.width }?.toFloat(),
        thresholdLayout?.size?.width?.toFloat(),
    ).maxOrNull() ?: 0f) + with(density) { Spacing.sm.toPx() }

    // ---- X 轴定位：优先按日期真实间隔 ----
    val dayOffsets = remember(pts) { dayOffsetsOf(pts) }
    val spanDays = (dayOffsets?.lastOrNull() ?: 0L).coerceAtLeast(0L)

    val xTickItems = remember(pts, axisStyle, dayOffsets, spanDays) {
        val idx = midTickIndex(pts.size, dayOffsets, spanDays)
        listOf(0, idx, pts.lastIndex).distinct().map { i ->
            i to textMeasurer.measure(
                dateTick(pts.first().date, pts.last().date, pts[i].date),
                axisStyle,
            )
        }
    }

    val lastValueLayout = remember(pts, unit, lastValueStyle, textMeasurer) {
        textMeasurer.measure(fmtValue(pts.last().value) + unit, lastValueStyle)
    }

    var selected by remember(pts) { mutableStateOf<Int?>(null) }

    // 选中的「日期」对应的**全部**下标（同日多值时不止一个）——一起高亮、一起读数
    val selectedIndices = remember(selected, pts) {
        selected?.let { sameDateIndices(pts, it) }
    }

    val selectedLayout = remember(selectedIndices, pts, unit, axisStyle) {
        selectedIndices?.let { indices ->
            val txt = selectionText(
                firstDate = pts.first().date,
                lastDate = pts.last().date,
                date = pts[indices.first()].date,
                values = indices.map { pts[it].value },
                unit = unit,
            )
            textMeasurer.measure(txt, axisStyle.copy(color = bubbleFg))
        }
    }

    // 入场动画只对「新数据」播一次：页签切换（HorizontalPager 回收视口外页面）或旋转屏回来时，
    // pts 内容未变则直接呈现终态、不重播。dataKey 用内容 hash（List.hashCode 按元素计算），
    // 上游 Room 流重新发射的新 List 实例只要内容相同也不触发。
    val dataKey = remember(pts) { pts.hashCode() }
    val progress = remember { Animatable(0f) }
    var playedKey by rememberSaveable { mutableIntStateOf(Int.MIN_VALUE) }
    LaunchedEffect(dataKey) {
        if (playedKey == dataKey) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(Motion.SlowMs, easing = EaseOut))
            playedKey = dataKey
        }
    }

    // v1.2.6（i18n）：摘要里的「升至/降至/持平于」与整句文案都在 summarize 内按当前语言解析
    // （该函数已改为 @Composable，故不能再放进 remember 的 lambda 里）。
    val a11y = summarize(label, pts, unit, threshold, summary)

    Column(modifier) {
        ReadoutRow(summary = summary, unit = unit, threshold = threshold, accent = accent)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .semantics { contentDescription = a11y }
                .pointerInput(pts, axisWidthPx, dayOffsets, spanDays) {
                    detectHorizontalDragGestures(
                        onDragStart = { off ->
                            selected = nearestIndex(off.x, pts.size, axisWidthPx, size.width.toFloat(), dayOffsets, spanDays)
                        },
                        onDragEnd = { selected = null },
                        onDragCancel = { selected = null },
                    ) { change, _ ->
                        change.consume()
                        selected = nearestIndex(change.position.x, pts.size, axisWidthPx, size.width.toFloat(), dayOffsets, spanDays)
                    }
                },
        ) {
            val padH = Spacing.sm.toPx()
            val left = axisWidthPx
            val right = size.width - padH
            val top = padH
            // v1.3.18（P1-9）：底部轴槽不再写死 24dp——按实测 X 刻度文字高度 + 上下留白预留，
            // 1.5×/2.0× 字号下日期刻度不再被画布底边裁掉。
            val tickPadPx = Spacing.xs.toPx()
            val xTickHeight = xTickItems.maxOfOrNull { it.second.size.height }?.toFloat() ?: 0f
            val bottom = size.height - xTickHeight - tickPadPx * 2f
            val gridPx = Size.divider.toPx()

            fun xAt(i: Int): Float = when {
                pts.size == 1 -> (left + right) / 2f
                dayOffsets != null && spanDays > 0L -> {
                    // v1.0.46：clamp 防御未按日期排序的输入——中段出现比末点更晚的日期时，
                    // 不加 clamp 会画到绘图区右边界之外（数据层目前均升序，纯防御）。
                    val r = (dayOffsets[i] / spanDays.toFloat()).coerceIn(0f, 1f)
                    left + (right - left) * r
                }
                else -> left + (right - left) * i / (pts.size - 1).toFloat()
            }
            fun yAt(v: Float): Float =
                bottom - (bottom - top) * ((v - vMin) / (vMax - vMin)).coerceIn(0f, 1f)

            val thrY = threshold?.let { yAt(it) }

            // 点太密时只留末点，否则圆点会糊成一条粗带
            val minGapPx = if (pts.size > 1) {
                (1 until pts.size).minOf { xAt(it) - xAt(it - 1) }
            } else {
                Float.MAX_VALUE
            }
            val showDots = minGapPx >= dotPx * 3f

            // ---- 横网格（实线 hairline）+ Y 轴刻度（与阈值同高时让位，避免两层文字叠在一起）----
            ticks.forEachIndexed { i, v ->
                val y = yAt(v)
                drawLine(
                    color = cs.outlineVariant,
                    start = Offset(left, y),
                    end = Offset(right, y),
                    strokeWidth = gridPx,
                )
                if (thrY != null && abs(y - thrY) < tickHeightPx * 0.9f) return@forEachIndexed
                val layout = tickLayouts[i]
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(left - padH - layout.size.width, y - layout.size.height / 2f),
                )
            }

            // ---- 坐标轴 ----
            drawLine(cs.outlineVariant, Offset(left, top), Offset(left, bottom), gridPx)
            drawLine(cs.outlineVariant, Offset(left, bottom), Offset(right, bottom), gridPx)

            // ---- 阈值线（danger 虚线）+ 左侧轴槽标签（不再压在数据上）----
            // v1.2.10（UI 2.0 批次 D「换图」）：原用 warning 色，设计稿 §5.10 与红线 2
            // 都要求阈值线用 **danger**——阈值是"越过去就不正常"的界线，与"提醒注意"的
            // warning 是两个语义；同一张图里两者都用会分不清哪条才是界限。
            if (threshold != null && thrY != null) {
                drawLine(
                    color = cl.danger,
                    start = Offset(left, thrY),
                    end = Offset(right, thrY),
                    strokeWidth = Size.chartStroke.toPx(),
                    pathEffect = thresholdDash,
                )
                thresholdLayout?.let { l ->
                    // v1.0.46：量程边缘（阈值恰为最大/最小值）时标签会垂直溢出画布——
                    // 旧 chip 实现有 coerceAtLeast(top)，v1.0.45 重写时丢了，这里补回。
                    val ty = (thrY - l.size.height / 2f)
                        .coerceIn(top, (bottom - l.size.height).coerceAtLeast(top))
                    drawText(
                        textLayoutResult = l,
                        topLeft = Offset(left - padH - l.size.width, ty),
                    )
                }
            }

            // ---- 数据线（按进度从左到右描出）+ 渐变填充 ----
            val visible = (pts.size * progress.value).roundToInt().coerceIn(1, pts.size)
            linePath.reset()
            for (i in 0 until visible) {
                val px = xAt(i)
                val py = yAt(pts[i].value)
                if (i == 0) linePath.moveTo(px, py) else linePath.lineTo(px, py)
            }

            if (pts.size == 1) {
                // 单点：画水平参考线，不画折线
                val y = yAt(pts[0].value)
                drawLine(accent.copy(alpha = 0.45f), Offset(left, y), Offset(right, y), linePx)
            } else if (visible > 1) {
                fillPath.reset()
                fillPath.addPath(linePath)
                fillPath.lineTo(xAt(visible - 1), bottom)
                fillPath.lineTo(xAt(0), bottom)
                fillPath.close()
                drawPath(path = fillPath, brush = fillBrush)
            }

            if (pts.size > 1) {
                drawPath(path = linePath, color = accent, style = lineStroke)
            }

            // ---- 数据点标记（稀疏时才逐点画）----
            if (showDots && visible > 1) {
                for (i in 0 until visible - 1) {
                    drawCircle(accent, dotPx * 0.55f, Offset(xAt(i), yAt(pts[i].value)))
                }
            }

            val selIdx = selected?.coerceIn(0, pts.lastIndex)

            // ---- 末点高亮 + 数值（不拖动也能读数）----
            // v1.0.46：仅入场动画播完后绘制——动画期间折线尚未扫到末点，末点圆与数值气泡
            // 若无条件绘制，会提前悬在折线终点位置（v1.0.45 的缺陷）。
            // v1.2.10（UI 2.0 批次 D「换图」）：末点改成**白环**（accent 实心 + 白环）——
            // 设计稿 §5.10「端点白环强调」。原实现是 accent 实心 + surfaceContainerLowest 内芯，
            // 在批次 A 的冷白底上"内芯"与背景同色，看起来像空心圆环；改成外圈白环 + 内芯实心后，
            // 末点在折线与渐变填充之上仍是最高对比的一点。
            if (visible >= pts.size) {
                val lastIdx = pts.lastIndex
                val lx = xAt(lastIdx)
                val ly = yAt(pts[lastIdx].value)
                // 白环：先画一圈比点大的背景色，再把实心点压上去
                drawCircle(cs.surfaceContainerLowest, dotPx * 1.5f, Offset(lx, ly))
                drawCircle(accent, dotPx * 0.9f, Offset(lx, ly))

                // 拖动选中时（且选中的正是最后那天）不画末点数值，避免与气泡叠字
                if (selIdx == null || pts[selIdx].date != pts[lastIdx].date) {
                    val padBoxH = Spacing.xs.toPx()
                    val padBoxV = Spacing.xxs.toPx()
                    val bw = lastValueLayout.size.width + padBoxH * 2
                    val bh = lastValueLayout.size.height + padBoxV * 2
                    val bx = (right - bw).coerceAtLeast(left)
                    var by = ly - bh - padBoxV * 2
                    if (by < top) by = ly + padBoxV * 2
                    if (by + bh > bottom) by = (bottom - bh).coerceAtLeast(top)
                    // v1.2.10（UI 2.0 批次 D「换图」）：气泡底色从「背景同色」改成**深色实心**。
                    // 设计稿 §5.10 的读数是「深色气泡读数（tnum）」——demo 里是 brand-strong 底 + 白字。
                    // 原用 surfaceContainerLowest，与卡片底色同色，气泡只靠一圈留白"浮"出来；
                    // 换成 brand-strong 后读数成为图上对比最强的一处，也符合红线 1「警示色永不透明」
                    // 之外的一般原则：需要被读到的数字，底色要么够深要么够浅，不能与背景同色。
                    drawRoundRect(
                        color = bubbleBg,
                        topLeft = Offset(bx, by),
                        size = GeometrySize(bw, bh),
                        cornerRadius = CornerRadius(Spacing.xs.toPx()),
                    )
                    drawText(lastValueLayout, topLeft = Offset(bx + padBoxH, by + padBoxV))
                }
            }

            // ---- 选中点读数（同日多值时该日**全部**值一起高亮）----
            if (selIdx != null) {
                val x = xAt(selIdx)
                drawLine(cs.outline, Offset(x, top), Offset(x, bottom), gridPx)
                selectedIndices?.forEach { i ->
                    val y = yAt(pts[i].value)
                    // 与末点同一套：白环 + 实心点（批次 D「换图」）
                    drawCircle(cs.surfaceContainerLowest, dotPx * 1.6f, Offset(x, y))
                    drawCircle(accent, dotPx, Offset(x, y))
                }

                selectedLayout?.let { l ->
                    val padBoxH = Spacing.sm.toPx()
                    val padBoxV = Spacing.xs.toPx()
                    val bw = l.size.width + padBoxH * 2
                    val bh = l.size.height + padBoxV * 2
                    val bx = (x - bw / 2f).coerceIn(left, (right - bw).coerceAtLeast(left))
                    drawRoundRect(
                        color = bubbleBg,
                        topLeft = Offset(bx, top),
                        size = GeometrySize(bw, bh),
                        cornerRadius = CornerRadius(Spacing.sm.toPx()),
                    )
                    drawText(l, topLeft = Offset(bx + padBoxH, top + padBoxV))
                }
            }

            // ---- X 轴：首 / 中 / 尾三个日期刻度；首尾强制贴边，不再靠 clamp 漂移 ----
            val padTick = Spacing.xs.toPx()
            xTickItems.forEachIndexed { k, (i, l) ->
                val x = when {
                    k == 0 -> left
                    i == pts.lastIndex -> right - l.size.width
                    else -> xAt(i) - l.size.width / 2f
                }
                drawText(l, topLeft = Offset(x, bottom + padTick))
            }
        }
    }
}

/**
 * 图上方读数摘要：首行「当前值 + 较首次变化」，次行「均值 [· 超阈值次数]」。
 *
 * 方向**不做配色**——同一段组件既画 BASDAI 也画体重，「升」并不总是坏，用中性色避免误导；
 * 有阈值的序列才多显示超阈值次数。
 */
@Composable
private fun ReadoutRow(
    summary: TrendSummary,
    unit: String,
    threshold: Float?,
    accent: Color,
) {
    val cs = MaterialTheme.colorScheme
    val deltaText = summary.delta?.let { d ->
        stringResource(
            R.string.trend_readout_vs_first,
            if (abs(d) < 0.05f) fmtValue(0f) else (if (d > 0) "+" else "") + fmtValue(d),
        )
    }
    val secondary = buildString {
        append(stringResource(R.string.trend_readout_avg, fmtValue(summary.avg)))
        if (threshold != null) {
            append(" · ")
            append(stringResource(R.string.trend_readout_over, summary.overCount, summary.total))
        }
    }
    Column(Modifier.padding(bottom = Spacing.sm)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                fmtValue(summary.last) + unit,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
            )
            if (deltaText != null) {
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    deltaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        Text(
            secondary,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    }
}

/** 图上读数摘要（纯函数产物，可单测）。 */
internal data class TrendSummary(
    val last: Float,
    val avg: Float,
    /** 末值 − 首值；单点时 null */
    val delta: Float?,
    /** 超阈值的点数：默认严格大于；[summarizeValues] 的 `thresholdInclusive` 为 true 时含等于。无阈值时为 0 */
    val overCount: Int,
    val total: Int,
)

/**
 * 读数摘要（纯函数）。
 *
 * [thresholdInclusive]：true 时等于阈值也算「超」（≥）；默认 false 复用旧口径（>）。
 * 之所以由调用方指定而不是写死：同一张图上「超阈值」必须与判读雷达同义——
 * BASDAI 4.0 在别处标「高活动度」、这里却只算 3/4 次会自相矛盾。
 */
internal fun summarizeValues(
    points: List<TrendPoint>,
    threshold: Float?,
    thresholdInclusive: Boolean = false,
): TrendSummary {
    val vals = points.map { it.value }
    return TrendSummary(
        last = vals.last(),
        avg = vals.average().toFloat(),
        delta = if (vals.size > 1) vals.last() - vals.first() else null,
        overCount = threshold?.let { th ->
            vals.count { if (thresholdInclusive) it >= th else it > th }
        } ?: 0,
        total = vals.size,
    )
}

/**
 * 各点相对首点的天数偏移（用于按真实日期间隔定位）。
 * 任一日无法解析为 ISO 日期时返回 null——调用方回退等距，避免一行脏数据导致整张图不出。
 */
internal fun dayOffsetsOf(points: List<TrendPoint>): List<Long>? {
    val dates = points.map { runCatching { LocalDate.parse(it.date) }.getOrNull() ?: return null }
    val first = dates.first()
    return dates.map { ChronoUnit.DAYS.between(first, it) }
}

/** 中间那个 X 刻度的下标：按**日期中点**取（而非序号中点），时间轴才对称。 */
internal fun midTickIndex(size: Int, dayOffsets: List<Long>?, spanDays: Long): Int {
    if (size <= 2) return (size - 1) / 2
    if (dayOffsets != null && spanDays > 0L) {
        val half = spanDays / 2.0
        return dayOffsets.indices.minByOrNull { abs(dayOffsets[it] - half) } ?: size / 2
    }
    return size / 2
}

/** nice-number 阶梯：步长取 1 / 2 / 2.5 / 5 / 10 × 10ⁿ，刻度稳定落在整数或半整数上。 */
private val NICE_FACTORS = listOf(1f, 2f, 2.5f, 5f, 10f)

/**
 * 计算 Y 轴刻度。
 *
 * v1.0.45：新增 `maxIntervals`——从 nice 阶梯里挑第一个「舍入后间隔数 ≤ 预算」的步长，
 * 而不是固定按 4 段取值（矮画布 / 大字号下固定 4 段会让标签互压）。
 *
 * 预算下限取 2 而非 1：`interval = ceil(hi/s) − floor(lo/s)` 只能保证
 * `interval ≤ 预算 + 1`；当区间跨越 0 时（如 [-3, 7]）无论步长多大都会得到 2 段，
 * 预算 1 是无解输入。取 ≥2 后 `interval ≤ 预算` 严格成立（已由单测覆盖）。
 * `10 × mag` 一定落在阶梯内满足条件，循环必然收敛。
 */
internal fun niceScale(
    values: List<Float>,
    threshold: Float?,
    maxIntervals: Int = 4,
): Triple<Float, Float, Float> {
    var lo = values.min()
    var hi = values.max()
    threshold?.let {
        lo = minOf(lo, it)
        hi = maxOf(hi, it)
    }
    if (hi - lo < 1e-3f) {
        lo -= 1f
        hi += 1f
    }
    val target = maxIntervals.coerceIn(2, 10)
    val rough = (hi - lo) / target
    val mag = 10.0.pow(floor(log10(rough.toDouble())).toInt()).toFloat()
    var step = 10f * mag
    for (factor in NICE_FACTORS) {
        val s = factor * mag
        val interval = ceil(hi / s) - floor(lo / s)
        if (interval <= target) {
            step = s
            break
        }
    }
    return Triple(floor(lo / step) * step, ceil(hi / step) * step, step)
}

private fun tickLabel(v: Float, step: Float): String =
    if (step >= 1f && step == floor(step)) v.roundToInt().toString() else String.format(Locale.US, "%.1f", v)

private fun fmtValue(v: Float): String =
    if (v == v.roundToInt().toFloat()) v.roundToInt().toString() else String.format(Locale.US, "%.1f", v)

/** 跨年时显示完整日期，否则只显示 MM-dd（旧实现 `takeLast(5)` 会掉年份）。 */
private fun dateTick(first: String, last: String, date: String): String =
    if (first.take(4) != last.take(4)) date else date.takeLast(5)

/**
 * 拖动位置 → 最近数据点。
 *
 * v1.0.46 修复：X 轴改为按日期间隔定位后，本函数若仍按「序号比例」映射就会**选错点**——
 * 日期间隔不均时（如偏移 [0,1,2,20]），手指按在 60% 宽度处，旧实现选中 index 2，
 * 而那个点画在 10% 的位置，读数气泡会跳到离手指很远的地方。
 * 现在与 [xAt] 同一套定位：有日期偏移时按「天数比例」找最近点，否则回退序号比例。
 */
internal fun nearestIndex(
    x: Float,
    count: Int,
    left: Float,
    width: Float,
    dayOffsets: List<Long>? = null,
    spanDays: Long = 0L,
): Int {
    if (count <= 1) return 0
    val usable = (width - left).coerceAtLeast(1f)
    val ratio = ((x - left) / usable).coerceIn(0f, 1f)
    if (dayOffsets != null && spanDays > 0L) {
        var best = 0
        var bestDist = Float.MAX_VALUE
        for (i in dayOffsets.indices) {
            if (i >= count) break
            val d = abs(dayOffsets[i] / spanDays.toFloat() - ratio)
            if (d < bestDist) {
                bestDist = d
                best = i
            }
        }
        return best
    }
    return (ratio * (count - 1)).roundToInt().coerceIn(0, count - 1)
}

/**
 * 选中某个下标时，需要**一起**高亮与读数的全部下标。
 *
 * 同一天可能有多个不同数值（如 2026-03-13 的两条 CRP：36.33 与 0.4），它们 **x 相同、y 不同**。
 * v1.0.57 只报其中一条，而 [nearestIndex] 用严格小于比较、命中同日**第一个**下标，
 * 同日多值在 `points` 里又是升序——于是固定报到较小的那条（0.4），
 * 用户拖到那天**看不到化验单上的 36.33**（v1.0.58 用户实测反馈）。
 * 本函数把该日的点全找出来，一起画、一起读，从根上避免「只报一条」。
 */
internal fun sameDateIndices(points: List<TrendPoint>, index: Int): List<Int> {
    if (points.isEmpty()) return emptyList()
    val date = points[index.coerceIn(0, points.lastIndex)].date
    return points.indices.filter { points[it].date == date }
}

/**
 * 拖动读数气泡文案：`MM-dd · 大值 / 小值 单位`。
 *
 * 同日多值时**全部列出**，且**从大到小**——与图上该日竖线自上而下一致，
 * 也保证偏高的异常值先被看到（用户最关心的正是那个一度被顶掉的 36.33）。
 */
internal fun selectionText(
    firstDate: String,
    lastDate: String,
    date: String,
    values: List<Float>,
    unit: String,
): String =
    dateTick(firstDate, lastDate, date) + " · " +
        values.sortedDescending().joinToString(" / ") { fmtValue(it) } + unit

/** v1.2.6（i18n）：整句读屏摘要按当前语言拼装（@Composable，参数从 8 个降到 5 个）。 */
@Composable
private fun summarize(
    label: String,
    points: List<TrendPoint>,
    unit: String,
    threshold: Float?,
    summary: TrendSummary,
): String {
    val first = points.first().value
    val dir = stringResource(
        when {
            summary.last > first + 0.05f -> R.string.trend_up_to
            summary.last < first - 0.05f -> R.string.trend_down_to
            else -> R.string.trend_flat
        },
    )
    return buildString {
        append(stringResource(R.string.ui_trend_a11y_summary, label, summary.total))
        if (summary.total > 1) {
            append(
                stringResource(
                    R.string.ui_trend_a11y_range,
                    fmtValue(first), unit, dir, fmtValue(summary.last),
                ),
            )
        }
        append(stringResource(R.string.ui_trend_a11y_avg, fmtValue(summary.avg), unit))
        threshold?.let { th ->
            if (summary.overCount > 0) {
                append(stringResource(R.string.ui_trend_a11y_over, summary.overCount, fmtValue(th), unit))
            }
        }
    }
}
