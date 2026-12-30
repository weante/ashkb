package com.ashkb.app.ui.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.ashkb.app.domain.ClinicalThresholds
import com.ashkb.app.R
import com.ashkb.app.data.repo.ReportRepository
import com.ashkb.app.domain.EmergencyQr
import com.ashkb.app.domain.Labels
import com.ashkb.app.domain.LabBoundaryTolerance
import com.ashkb.app.domain.QrCode
import com.ashkb.app.domain.QrEcc
import java.util.Locale
import java.io.File
import java.time.LocalDate

/**
 * P4 PDF 生成（M9 复诊报告 / M7 紧急卡打印版）——android.graphics.pdf 零依赖实现。
 * A4 纵向（595×842pt），行游标自动分页；中文使用系统默认字体。
 */
object ReportPdfWriter {

    private const val PW = 595   // A4 宽（pt）
    private const val PH = 842   // A4 高（pt）
    private const val M = 48f    // 页边距

    class Doc(
        private val context: Context,
        private val title: String,
        private val footer: String
    ) {
        val doc = PdfDocument()
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = 0f
        private var pageNo = 0

        private val titlePaint = Paint().apply {
            color = Color.rgb(30, 30, 34); textSize = 22f; isAntiAlias = true
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val h2Paint = Paint().apply {
            color = Color.rgb(60, 80, 160); textSize = 14f; isAntiAlias = true
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val textPaint = Paint().apply {
            color = Color.rgb(40, 40, 44); textSize = 11f; isAntiAlias = true
        }
        private val boldPaint = Paint().apply {
            color = Color.rgb(20, 20, 24); textSize = 11f; isAntiAlias = true
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val smallPaint = Paint().apply {
            color = Color.rgb(110, 110, 118); textSize = 9f; isAntiAlias = true
        }
        private val linePaint = Paint().apply {
            color = Color.rgb(210, 214, 224); strokeWidth = 1f
        }
        private val warnPaint = Paint().apply {
            color = Color.rgb(180, 40, 40); textSize = 11f; isAntiAlias = true
        }
        private val bigPaint = Paint().apply {
            color = Color.rgb(30, 30, 34); textSize = 16f; isAntiAlias = true
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val imagePaint = Paint().apply { isFilterBitmap = true; isAntiAlias = true }

        // v1.3.2：移动端复诊报告重排版方案落地到 PDF 的新增画笔。颜色号沿用文件里
        // 既有的三色——h2Paint 的蓝（60,80,160）、warnPaint 的红（180,40,40）、
        // 以及一个新的中性浅灰做卡片底色/环形轨道，不额外引入第四种色相。
        private val kpiCardBgPaint = Paint().apply {
            color = Color.rgb(246, 247, 250); style = Paint.Style.FILL; isAntiAlias = true
        }
        private val kpiCardBorderPaint = Paint().apply {
            color = Color.rgb(222, 225, 234); style = Paint.Style.STROKE; strokeWidth = 1f; isAntiAlias = true
        }
        private val ringTrackPaint = Paint().apply {
            color = Color.rgb(230, 232, 238); style = Paint.Style.STROKE; isAntiAlias = true
        }
        private val trendLinePaint = Paint().apply {
            color = Color.rgb(60, 80, 160); strokeWidth = 1.5f; isAntiAlias = true
        }
        private val barSeverePaint = Paint().apply {
            color = Color.rgb(180, 40, 40); style = Paint.Style.FILL; isAntiAlias = true
        }
        private val barNormalPaint = Paint().apply {
            color = Color.rgb(60, 80, 160); style = Paint.Style.FILL; isAntiAlias = true
        }

        private fun newPage() {
            finishPage()
            pageNo++
            val info = PdfDocument.PageInfo.Builder(PW, PH, pageNo).create()
            page = doc.startPage(info)
            canvas = page!!.canvas
            y = M
            if (pageNo == 1) {
                canvas!!.drawText(title, M, y + 20f, titlePaint)
                y += 40f
                canvas!!.drawLine(M, y, PW - M, y, linePaint)
                y += 18f
            } else {
                canvas!!.drawText(title, M, y + 8f, smallPaint)
                canvas!!.drawText(context.getString(R.string.pdf_page_no, pageNo), PW - M - 40f, y + 8f, smallPaint)
                y += 20f
            }
        }

        private fun finishPage() {
            page?.let { p ->
                canvas!!.drawText(
                    context.getString(R.string.pdf_page_footer, pageNo, footer),
                    M, PH - 22f, smallPaint
                )
                doc.finishPage(p)
            }
            page = null
        }

        private fun ensure(space: Float) {
            if (canvas == null || y + space > PH - 50f) newPage()
        }

        fun h2(text: String) {
            ensure(34f)
            y += 6f
            canvas!!.drawText(text, M, y + 12f, h2Paint)
            y += 18f
            canvas!!.drawLine(M, y, PW - M, y, linePaint)
            y += 8f
        }

        fun kv(label: String, value: String, warn: Boolean = false) {
            ensure(16f)
            val p = if (warn) warnPaint else textPaint
            canvas!!.drawText(label, M, y + 10f, boldPaint)
            // B13：值按实际字宽折行。原先整串一次性画在值列里，过敏史／诊断这类长文本
            // 会直接冲出右页边（甚至冲出纸面）——PDF 上既看不到后半截也打印不出来。
            // 首行与标签同行，后续行续排在值列（不重复标签），每行都走 ensure() 可跨页。
            val valueX = M + 110f
            val rows = wrapPdfText(value, PW - M - valueX) { s -> p.measureText(s) }
            rows.forEachIndexed { i, row ->
                if (i > 0) ensure(16f)
                canvas!!.drawText(row, valueX, y + 10f, p)
                y += 16f
            }
        }

        fun line(text: String, warn: Boolean = false) {
            val p = if (warn) warnPaint else textPaint
            // 简单折行：按字符宽度估算（中文 11pt ≈ 11 宽，可用宽度 ~499）
            val maxChars = ((PW - 2 * M) / 10.5f).toInt()
            var rest = text
            while (rest.isNotEmpty()) {
                ensure(16f)
                val cut = if (rest.length > maxChars) rest.substring(0, maxChars) else rest
                canvas!!.drawText(cut, M, y + 10f, p)
                y += 16f
                rest = if (rest.length > maxChars) rest.substring(maxChars) else ""
            }
        }

        fun bigLine(text: String) {
            ensure(24f)
            canvas!!.drawText(text, M, y + 14f, bigPaint)
            y += 24f
        }

        /**
         * 画一张位图（v1.2.13 · B6：紧急卡并入钥匙扣二维码）。
         *
         * 用 `FILTER_BITMAP_FLAG` 而不是默认的硬缩放：二维码是对角矩阵，
         * 硬缩放（最近邻）在非整数倍率下会让模块宽度不均，打印出来一眼能看出「有的格子宽有的窄」。
         */
        fun image(bitmap: Bitmap, side: Float) {
            ensure(side + IMAGE_TRAILING_GAP)
            canvas!!.drawBitmap(
                bitmap,
                Rect(0, 0, bitmap.width, bitmap.height),
                RectF(M, y, M + side, y + side),
                imagePaint,
            )
            y += side + IMAGE_TRAILING_GAP
        }

        fun gap(h: Float = 8f) { y += h }

        /**
         * 顶部摘要仪表盘（v1.3.2）：2 列卡片网格，每张卡片是「小标签 + 大数值」。
         * 与移动端复诊报告重排版方案（Web mockup 已视觉验证版本）里「本期摘要」的
         * 2 列 KPI 网格同构，这里按同样的 2 列换算成 PDF 坐标——PdfDocument 的 Canvas
         * 没有自动布局，卡片矩形坐标必须自己按可用宽度二等分算出来。
         */
        fun kpiGrid(items: List<ReportPdfWriter.KpiItem>) {
            if (items.isEmpty()) return
            val cols = 2
            val gapX = 10f
            val gapY = 10f
            val cardH = KPI_CARD_HEIGHT
            val cardW = (PW - 2 * M - gapX * (cols - 1)) / cols
            val rows = (items.size + cols - 1) / cols
            ensure(rows * cardH + (rows - 1) * gapY)
            val top = y
            items.forEachIndexed { i, item ->
                val col = i % cols
                val row = i / cols
                val left = M + col * (cardW + gapX)
                val cardTop = top + row * (cardH + gapY)
                val rect = RectF(left, cardTop, left + cardW, cardTop + cardH)
                canvas!!.drawRoundRect(rect, 6f, 6f, kpiCardBgPaint)
                canvas!!.drawRoundRect(rect, 6f, 6f, kpiCardBorderPaint)
                canvas!!.drawText(item.label, left + 10f, cardTop + 18f, smallPaint)
                val valuePaint = Paint(bigPaint).apply { color = item.valueColor }
                canvas!!.drawText(item.value, left + 10f, cardTop + KPI_VALUE_BASELINE, valuePaint)
            }
            y = top + rows * cardH + (rows - 1) * gapY + 10f
        }

        /**
         * 单个环形进度指示（v1.3.2）：直径 [side]、描边宽度 [stroke]，从 12 点钟方向顺时针
         * 画出 [pct]%（0-100，超界自动夹住）的进度弧，剩余部分画作 [ringTrackPaint] 底环；
         * 中心文字直接用 [Paint.measureText] 手动算横向居中偏移——[Canvas.drawText] 本身
         * 没有自动居中能力，这里是本文件第一次画横向居中文字，公式注释写清楚是为了避免
         * 以后复制这段代码时把减半宽度的符号方向搞反（是向左移半个宽度，不是向右）。
         */
        fun ring(cx: Float, cy: Float, side: Float, stroke: Float, pct: Int, color: Int) {
            val track = Paint(ringTrackPaint).apply { strokeWidth = stroke }
            val progress = Paint().apply {
                this.color = color; style = Paint.Style.STROKE
                strokeWidth = stroke; strokeCap = Paint.Cap.ROUND; isAntiAlias = true
            }
            val r = side / 2f - stroke / 2f
            val rect = RectF(cx - r, cy - r, cx + r, cy + r)
            canvas!!.drawArc(rect, RING_START_ANGLE, RING_FULL_ANGLE, false, track)
            canvas!!.drawArc(rect, RING_START_ANGLE, RING_FULL_ANGLE * (pct.coerceIn(0, 100) / 100f), false, progress)
            val label = "$pct%"
            val textPaint = Paint(bigPaint).apply { this.color = color; textSize = 14f }
            val tw = textPaint.measureText(label)
            canvas!!.drawText(label, cx - tw / 2f, cy + textPaint.textSize * RING_TEXT_BASELINE_RATIO, textPaint)
        }

        /**
         * 服药打卡主指标的环形展示（v1.3.2）：复刻移动端 mockup「依从与运动」卡片的布局——
         * 左侧固定直径环形进度，右侧左对齐标题 + 说明文字。只用于「服药打卡」这一个指标；
         * 「运动完成」保持原有纯文字 kv 行不变，原因见本任务卡文档开头的范围说明
         * （运动没有完成率字段，没有百分比可画成环）。
         */
        fun ringRow(pct: Int, title: String, subtitle: String, color: Int) {
            val side = RING_SIDE
            val stroke = RING_STROKE
            ensure(side + 14f)
            val top = y
            val cx = M + side / 2f
            val cy = top + side / 2f
            ring(cx, cy, side, stroke, pct, color)
            val textX = M + side + 14f
            canvas!!.drawText(title, textX, cy - 4f, boldPaint)
            canvas!!.drawText(subtitle, textX, cy + 14f, smallPaint)
            y = top + side + 14f
        }

        /**
         * 迷你趋势折线图（v1.3.2）：横轴按数据点等距排列——数据点本身是不连续的打卡日，
         * 按真实日期间隔算横坐标会把大段没打卡的空白天数也占用版面宽度，等距排列更省地方，
         * 这也是移动端 mockup 里趋势图用的同一个简化。纵轴按 [yMin]/[yMax] 线性映射。
         * 折线只是相邻点两两 [Canvas.drawLine]，没有引入 `android.graphics.Path`。
         */
        fun trendLine(points: List<Pair<String, Double>>, yMin: Double, yMax: Double, title: String) {
            if (points.isEmpty()) return
            val chartH = TREND_CHART_HEIGHT
            val chartW = PW - 2 * M
            ensure(chartH + TREND_HEADER_HEIGHT)
            canvas!!.drawText(title, M, y + 10f, boldPaint)
            val top = y + 16f
            canvas!!.drawLine(M, top, M, top + chartH, linePaint)
            canvas!!.drawLine(M, top + chartH, M + chartW, top + chartH, linePaint)
            val n = points.size
            val stepX = if (n > 1) chartW / (n - 1) else 0f
            val span = (yMax - yMin).coerceAtLeast(TREND_MIN_SPAN)
            fun yFor(v: Double): Float {
                val ratio = ((v - yMin) / span).coerceIn(0.0, 1.0)
                return top + chartH - ratio.toFloat() * chartH
            }
            var prevX = 0f
            var prevY = 0f
            points.forEachIndexed { i, (_, v) ->
                val px = M + i * stepX
                val py = yFor(v)
                if (i > 0) canvas!!.drawLine(prevX, prevY, px, py, trendLinePaint)
                canvas!!.drawCircle(px, py, TREND_DOT_RADIUS, trendLinePaint)
                prevX = px; prevY = py
            }
            // 首尾日期各标一次，中间不逐点印——8 个点的横轴挤不下 8 条日期标签
            canvas!!.drawText(points.first().first, M, top + chartH + 12f, smallPaint)
            val lastLabel = points.last().first
            val lastW = smallPaint.measureText(lastLabel)
            canvas!!.drawText(lastLabel, M + chartW - lastW, top + chartH + 12f, smallPaint)
            y = top + chartH + 24f
        }

        /**
         * 化验异常偏离程度横向条形图（v1.3.2）：条长按 [DeviationBarItem.deviationPct]
         * 相对 [maxPct] 的比例画，[DeviationBarItem.severe] 为真时走 [barSeverePaint]
         * 警示色，否则走 [barNormalPaint] 中性蓝。只画 [items] 传入的这些行（调用方自己
         * 负责排序与截断，比如只取偏离幅度最大的前 6 项），完整列表仍然保留在本函数
         * 调用之后的既有文字列表里——本函数只是「先给一眼概览」，不是替代品。
         */
        fun deviationBars(items: List<ReportPdfWriter.DeviationBarItem>, maxPct: Int) {
            if (items.isEmpty()) return
            val barH = 14f
            val gapY = 6f
            val labelW = BAR_LABEL_WIDTH
            val barAreaW = PW - 2 * M - labelW - 40f
            ensure(items.size * (barH + gapY))
            items.forEach { item ->
                canvas!!.drawText(fit(item.label, BAR_LABEL_MAX_CHARS), M, y + barH - 3f, smallPaint)
                val w = barAreaW * (item.deviationPct.coerceIn(0, maxPct) / maxPct.toFloat())
                val barPaint = if (item.severe) barSeverePaint else barNormalPaint
                canvas!!.drawRect(M + labelW, y, M + labelW + w, y + barH, barPaint)
                canvas!!.drawText("+${item.deviationPct}%", M + labelW + w + 4f, y + barH - 3f, smallPaint)
                y += barH + gapY
            }
            y += 4f
        }

        fun close(target: File) {
            finishPage()
            target.parentFile?.mkdirs()
            target.outputStream().use { doc.writeTo(it) }
            doc.close()
        }

        private companion object {
            /** 位图与下一段文字之间的间距（避免二维码紧贴正文）。 */
            const val IMAGE_TRAILING_GAP = 10f

            // v1.3.2：重排版新增的绘图尺寸常量。集中命名而不是在画图函数里写裸数字——
            // detekt 的 MagicNumber 只豁免属性声明，函数体里的裸数字会被算作新问题。
            /** KPI 卡片高度（pt）。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val KPI_CARD_HEIGHT = 56f
            /** KPI 卡片内数值文字的基线偏移（pt）。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val KPI_VALUE_BASELINE = 42f
            /** 环形指示的直径（pt）。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val RING_SIDE = 56f
            /** 环形描边宽度（pt）。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val RING_STROKE = 7f
            /** 环形进度弧起始角度（0 度在圆心正右方，−90 即 12 点钟方向）。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val RING_START_ANGLE = -90f
            /** 环形整圈的角度跨度。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val RING_FULL_ANGLE = 360f
            /** 环内文字相对字高的基线修正比例。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val RING_TEXT_BASELINE_RATIO = 0.35f
            /** 趋势折线图绘图区高度（pt）。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val TREND_CHART_HEIGHT = 70f
            /** 趋势折线图标题区预留高度（pt）。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val TREND_HEADER_HEIGHT = 30f
            /** 趋势纵轴最小跨度，避免除零。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val TREND_MIN_SPAN = 0.0001
            /** 趋势数据点半径（pt）。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val TREND_DOT_RADIUS = 2.2f
            /** 条形图左侧标签区宽度（pt）。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val BAR_LABEL_WIDTH = 170f
            /** 条形图标签单行最大字符数（超长截断）。值与 C7 卡面代码一致，仅为满足 detekt。 */
            const val BAR_LABEL_MAX_CHARS = 15
        }
    }

    /** v1.3.2：顶部摘要仪表盘单张卡片的数据——标签 + 已格式化好的数值文本 + 数值的强调色。 */
    data class KpiItem(val label: String, val value: String, val valueColor: Int = colorTextPrimary)

    /** v1.3.2：化验异常偏离程度条形图单行的数据——标签 + 偏离参考上/下限的百分比 + 是否走警示色。 */
    data class DeviationBarItem(val label: String, val deviationPct: Int, val severe: Boolean)

    // ======================= 复诊报告（M9） =======================

    fun writeCheckupReport(context: Context, r: ReportRepository.CheckupReport): File {
        val today = LocalDate.now().toString()
        val d = Doc(
            context,
            context.getString(R.string.pdf_checkup_title),
            context.getString(R.string.pdf_checkup_footer, today)
        )

        // v1.3.2：提前到函数最前面绑定 o/abnormal——原来 `val o = r.overview` 在依从
        // 小节、`val abnormal = r.labs.filter {...}` 在化验小节各自声明一次；摘要仪表盘
        // 需要同样这两份数据，提前声明、后面两处改成直接引用，不重复算一遍（见 C7-04/C7-06
        // 对这两处既有声明的删除说明）。
        val o = r.overview
        val abnormal = r.labs.filter { !it.abnormal.isNullOrBlank() && it.abnormal != "normal" }

        // v1.3.2：顶部摘要仪表盘，对应移动端 mockup 的「本期摘要」2 列 KPI 网格——
        // 四格分别是最新 BASDAI、夜间痛天数、服药依从度、化验异常项数，直接取用
        // Overview/CheckupReport 里已经算好的字段，不新增任何计算逻辑。
        val kpiItems = buildList {
            o.basdaiLatest?.let {
                add(
                    ReportPdfWriter.KpiItem(
                        label = context.getString(R.string.pdf_label_latest),
                        value = String.format(Locale.US, "%.1f/10", it.total),
                    ),
                )
            }
            add(
                ReportPdfWriter.KpiItem(
                    label = context.getString(R.string.pdf_label_night_pain_days),
                    value = "${o.symptom.nightPainDays}",
                ),
            )
            add(
                ReportPdfWriter.KpiItem(
                    label = context.getString(R.string.pdf_label_adherence_rate),
                    value = if (o.adherence.medTotal == 0) {
                        context.getString(R.string.report_completion_empty)
                    } else {
                        "${o.adherence.medRatePct}%"
                    },
                ),
            )
            add(
                ReportPdfWriter.KpiItem(
                    label = context.getString(R.string.pdf_label_abnormal_labs_kpi),
                    value = "${abnormal.size}/${r.labs.size}",
                    valueColor = if (abnormal.isNotEmpty()) colorWarnRed else colorTextPrimary,
                ),
            )
        }
        d.kpiGrid(kpiItems)
        d.gap(KPI_SECTION_GAP)

        d.h2(context.getString(R.string.pdf_section_basic_info))
        val p = r.profile
        if (p == null) d.line(context.getString(R.string.pdf_no_profile_full))
        else {
            d.kv(context.getString(R.string.pdf_label_name), p.displayName)
            d.kv(context.getString(R.string.pdf_label_diagnosis), p.diagnosis)
            d.kv(
                context.getString(R.string.pdf_label_diagnose_year),
                p.diagnoseYear?.toString() ?: context.getString(R.string.pdf_value_not_filled)
            )
            d.kv("HLA-B27", context.getString(Labels.hlaB27(p.hlaB27)))
            d.kv(context.getString(R.string.pdf_label_disease_stage), stage(context, p.diseaseStage))
            d.kv(
                context.getString(R.string.profile_sacroiliitis_field),
                context.getString(Labels.sacroiliitisGrade(p.sacroiliitisGrade)),
            )
            p.allergies?.let { d.kv(context.getString(R.string.pdf_label_allergies), it) }
            p.emergencyBloodType?.let { d.kv(context.getString(R.string.pdf_label_blood_type), it) }
        }

        d.h2(context.getString(R.string.pdf_section_meds, r.meds.size))
        if (r.meds.isEmpty()) d.line(context.getString(R.string.pdf_no_meds))
        r.meds.forEach { m ->
            // 注：注射周期段必须先落成局部值再接续拼接——`x + y + z?.let{} ?: ""` 会因 `+`
            // 优先级高于 `?:` 而解析为 `(x + y + z?.let{}) ?: ""`，口服药（injCycleDays 为 null）
            // 会把字面量 "null" 拼进 PDF（曾出现「…｜口服null」）
            val bar = context.getString(R.string.ui_pdf_field_separator)
            val injCycle = m.injCycleDays?.let { bar + context.getString(R.string.pdf_med_inj_cycle, it) } ?: ""
            val brand = m.brandName?.let { context.getString(R.string.ui_brand_paren, it) } ?: ""
            val route = if (m.route == "injection") {
                context.getString(R.string.pdf_route_injection)
            } else {
                context.getString(R.string.pdf_route_oral)
            }
            d.line(
                "· ${m.name}$brand$bar${m.dose}$bar${freq(context, m.frequency)}" +
                    "$bar$route" + injCycle,
            )
        }

        d.h2(context.getString(R.string.pdf_section_adherence))
        // v1.3.2：`val o = r.overview` 已经在函数顶部（C7-03）声明过，这里不再重复声明。
        // 原来「用药打卡」原始计数 kv + 「依从率」百分比 kv 两行分开印，现在合并进一个
        // 环形展示——同一份数据印两遍，是 v1.0.82（批次 8）已经处理过的同一类「废话」
        // 问题（那次是 DoseCompletionBlock 标题重复，这次是 PDF 里数字重复），处理方式
        // 一致：留一处，不留两处。零分母继续走纯文字分支，不画空环。
        if (o.adherence.medTotal == 0) {
            d.kv(
                context.getString(R.string.pdf_label_adherence_rate),
                context.getString(R.string.report_completion_empty)
            )
        } else {
            d.ringRow(
                pct = o.adherence.medRatePct,
                title = context.getString(R.string.pdf_label_adherence_rate),
                subtitle = context.getString(R.string.pdf_label_med_checkin) + "：" +
                    context.getString(
                        R.string.pdf_value_med_checkin,
                        o.adherence.medDone, o.adherence.medPartial, o.adherence.medSkipped, o.adherence.medTotal
                    ),
                color = ringColorFor(o.adherence.medRatePct),
            )
        }
        if (o.adherence.medPrnCount > 0) {
            d.kv(
                context.getString(R.string.pdf_label_prn),
                context.getString(
                    R.string.pdf_value_prn,
                    o.adherence.days, o.adherence.medPrnCount
                )
            )
        }
        d.kv(
            context.getString(R.string.pdf_label_exercise),
            context.getString(
                R.string.pdf_value_exercise,
                o.exercise.doneCount, o.exercise.totalMinutes, o.exercise.skippedCount
            )
        )
        d.kv(context.getString(R.string.pdf_label_symptom_days), "${o.symptom.daysRecorded} / 30")
        d.kv(
            context.getString(R.string.pdf_label_avg_pain),
            o.symptom.avgPain?.let { String.format(Locale.US, "%.1f / 10", it) }
                ?: context.getString(R.string.pdf_value_not_recorded)
        )
        d.kv(
            context.getString(R.string.pdf_label_avg_stiffness),
            o.symptom.avgStiffnessMin?.let {
                context.getString(R.string.pdf_value_minutes, String.format(Locale.US, "%.0f", it))
            } ?: context.getString(R.string.pdf_value_not_recorded)
        )
        d.kv(context.getString(R.string.pdf_label_night_pain_days), "${o.symptom.nightPainDays}")
        d.kv(
            context.getString(R.string.pdf_label_avg_fatigue),
            o.symptom.avgFatigue?.let { String.format(Locale.US, "%.1f / 10", it) }
                ?: context.getString(R.string.pdf_value_not_recorded)
        )
        d.kv(
            context.getString(R.string.pdf_label_eye_days),
            context.getString(R.string.pdf_value_eye_days, o.symptom.eyeDays),
            o.symptom.eyeDays > 0
        )
        d.kv(context.getString(R.string.pdf_label_fever_days), "${o.symptom.feverDays}")
        d.kv(
            context.getString(R.string.pdf_label_flare_count),
            "${o.flareCount}" + if (o.flareActive) context.getString(R.string.pdf_value_flare_active) else ""
        )

        d.h2(context.getString(R.string.pdf_section_basdai, r.basdaiHistory.size))
        val bas = r.basdaiHistory
        if (bas.isEmpty()) d.line(context.getString(R.string.pdf_no_basdai))
        else {
            val avg = bas.map { it.total }.average()
            d.kv(
                context.getString(R.string.pdf_label_latest),
                context.getString(R.string.pdf_value_latest, bas.last().date, String.format(Locale.US, "%.1f", bas.last().total))
            )
            d.kv(context.getString(R.string.pdf_label_average), String.format(Locale.US, "%.1f / 10", avg))
            o.basdaiDelta?.let { d.kv(context.getString(R.string.pdf_label_change), String.format(Locale.US, "%+.1f", it)) }
            // v1.3.2：原来逐条印「日期 + 数值 + 可能的高位提示」最多 8 行文字，改成一张
            // 折线图——8 个点的走势一眼看出方向，比 8 行文字更快读出「先升后降」还是
            // 「持续走高」。高位告警（basdaiHigh）不在图上单独标注（折线图不适合叠加
            // 逐点文字提示，会和坐标数字抢空间），改成图下方单独一行提示涉及哪几天。
            if (bas.size > 1) {
                val recent = bas.takeLast(8)
                d.trendLine(
                    points = recent.map { it.date to it.total },
                    yMin = 0.0,
                    yMax = 10.0,
                    title = context.getString(R.string.pdf_section_basdai, recent.size),
                )
                val highDates = recent.filter { ClinicalThresholds.basdaiHigh(it.total) }.map { it.date }
                if (highDates.isNotEmpty()) {
                    d.line(
                        "  " + context.getString(R.string.pdf_basdai_high) + "：" + highDates.joinToString("、"),
                        warn = true,
                    )
                }
            }
        }

        // U8：复诊报告只列异常项（医生关注点），正常项仅计数
        // v1.3.2：`abnormal` 已经在函数顶部（C7-03）声明过，这里不再重复声明，
        // 下面原来写 `abnormal` 的地方全部改引用 `abnormal`。
        d.h2(context.getString(R.string.pdf_section_labs, abnormal.size, r.labs.size))
        // v1.3.2：条形图只画能算出「偏离参考范围百分比」的项——数值缺失（只有 valueText）
        // 或参考上/下限是 0（除以 0 没有意义）的项跳过，只留在下面的完整文字列表里。
        // 按偏离幅度从大到小排，只取前 6 项（对应移动端 mockup 条形图的设计密度）。
        val deviationItems = abnormal.mapNotNull { l ->
            val v = l.value ?: return@mapNotNull null
            val pct = when {
                l.refHigh != null && l.refHigh != 0.0 && v > l.refHigh -> ((v - l.refHigh) / l.refHigh * 100).toInt()
                l.refLow != null && l.refLow != 0.0 && v < l.refLow -> ((l.refLow - v) / l.refLow * 100).toInt()
                else -> null
            } ?: return@mapNotNull null
            ReportPdfWriter.DeviationBarItem(
                label = l.testName,
                deviationPct = pct,
                severe = pct >= DEVIATION_SEVERE_THRESHOLD_PCT,
            )
        }.sortedByDescending { it.deviationPct }.take(DEVIATION_BAR_MAX_ITEMS)
        if (deviationItems.isNotEmpty()) {
            val maxPct = deviationItems.maxOf { it.deviationPct }.coerceAtLeast(1)
            d.deviationBars(deviationItems, maxPct)
            d.gap(4f)
        }
        if (r.labs.isEmpty()) d.line(context.getString(R.string.pdf_no_labs))
        else if (abnormal.isEmpty()) d.line(context.getString(R.string.pdf_labs_all_normal))
        else {
            abnormal.take(20).forEach { l ->
                val v = l.value?.let { String.format(Locale.US, "%.2f", it) } ?: (l.valueText ?: "-")
                val flag = when (l.abnormal) {
                    "high" -> " " + context.getString(R.string.pdf_lab_flag_high)
                    "low" -> " " + context.getString(R.string.pdf_lab_flag_low)
                    "abnormal" -> " " + context.getString(R.string.pdf_lab_flag_abnormal)
                    else -> ""
                }
                d.line("  ${l.date} ${l.testName}" + context.getString(R.string.ui_value_colon, v) +
                    (l.unit?.let { " $it" } ?: "") + flag +
                    // v1.2.10 审查 HIGH-2：参考区间先按 Locale.US 收敛，资源里只留 %s，
                    // 否则德语/法语等系统语言下 PDF 里的小数点会变成逗号。
                    (l.refLow?.let { lo ->
                        l.refHigh?.let { hi ->
                            context.getString(
                                R.string.pdf_lab_ref_range,
                                String.format(Locale.US, "%.2f", lo),
                                String.format(Locale.US, "%.2f", hi)
                            )
                        }
                    } ?: ""), flag.isNotBlank())
            }
            if (abnormal.size > 20) {
                d.line("  " + context.getString(R.string.pdf_labs_more, abnormal.size - 20))
            }
        }

        // v1.2.10 裁决项 5：临界项**单独成段**，不混进上面的异常列表（维护者裁决项 3）。
        // 判据与界面上完全同源（ClinicalThresholds.labNearBoundary），避免"屏幕上一项、
        // PDF 里另一项"这类只有对着看才发现的口径分裂。
        val near = r.labs.filter {
            val ab = it.abnormal
            (ab == null || ab == "normal") &&
                ClinicalThresholds.labNearBoundary(
                    it.value,
                    it.refLow,
                    it.refHigh,
                    it.refLowInclusive,
                    it.refHighInclusive,
                    // v1.2.13（医学缺口③）：PDF 与界面读同一份按项容差（进程内快照，
                    // 启动时已装载）；否则同一份报告屏幕上两项临界、打印出来一项，没法解释
                    LabBoundaryTolerance.ratioFor(LabBoundaryTolerance.snapshot(), it.testName),
                )
        }
        if (near.isNotEmpty()) {
            d.h2(context.getString(R.string.pdf_section_labs_near, near.size))
            near.take(20).forEach { l ->
                val v = l.value?.let { String.format(Locale.US, "%.2f", it) } ?: (l.valueText ?: "-")
                d.line("  ${l.date} ${l.testName}" + context.getString(R.string.ui_value_colon, v) +
                    (l.unit?.let { " $it" } ?: "") + " " + context.getString(R.string.pdf_lab_flag_near) +
                    (l.refLow?.let { lo ->
                        l.refHigh?.let { hi ->
                            context.getString(
                                R.string.pdf_lab_ref_range,
                                String.format(Locale.US, "%.2f", lo),
                                String.format(Locale.US, "%.2f", hi)
                            )
                        }
                    } ?: ""), false)
            }
            if (near.size > 20) {
                d.line("  " + context.getString(R.string.pdf_labs_more, near.size - 20))
            }
        }

        d.h2(context.getString(R.string.pdf_section_checkups, r.checkups.size))
        if (r.checkups.isEmpty()) d.line(context.getString(R.string.pdf_no_checkups))
        r.checkups.take(15).forEach { c ->
            d.line("  ${c.date} ${c.itemName}" + (c.hospital?.let { " @$it" } ?: "") +
                (c.conclusion?.let { context.getString(R.string.ui_value_colon, it.take(60)) } ?: ""))
        }

        d.h2(context.getString(R.string.pdf_section_next_checkups))
        if (r.nextCheckups.isEmpty()) d.line(context.getString(R.string.pdf_no_next_checkups))
        r.nextCheckups.forEach { c -> d.line("  ${c.nextDate} ${c.itemName}") }

        d.h2(context.getString(R.string.pdf_section_vaccines, r.vaccines.size))
        if (r.vaccines.isEmpty()) d.line(context.getString(R.string.pdf_none))
        r.vaccines.forEach { v ->
            d.line("  ${v.date} ${v.vaccineName}" +
                (v.nextDueDate?.let { context.getString(R.string.pdf_vaccine_next, it) } ?: ""))
        }

        d.gap(10f)
        d.line(context.getString(R.string.pdf_checkup_disclaimer), warn = true)

        val f = File(File(context.filesDir, "exports"), "ashkb-report-$today.pdf")
        d.close(f)
        return f
    }

    // ======================= 紧急卡打印版（M7） =======================

    fun writeEmergencyCard(context: Context, c: ReportRepository.EmergencyCard): File {
        val today = LocalDate.now().toString()
        val d = Doc(
            context,
            context.getString(R.string.pdf_emergency_title),
            context.getString(R.string.pdf_emergency_footer, today)
        )

        d.h2(context.getString(R.string.pdf_section_patient_info))
        val p = c.profile
        if (p == null) d.line(context.getString(R.string.pdf_no_profile))
        else {
            d.bigLine("${p.displayName} · ${p.diagnosis}")
            d.kv("HLA-B27", context.getString(Labels.hlaB27(p.hlaB27)))
            d.kv(context.getString(R.string.pdf_label_disease_stage), stage(context, p.diseaseStage))
            p.allergies?.let { d.kv(context.getString(R.string.pdf_label_allergies), it) }
            p.emergencyBloodType?.let { d.kv(context.getString(R.string.pdf_label_blood_type), it) }
        }

        d.h2(context.getString(R.string.emergency_meds_section))
        val gap = context.getString(R.string.ui_pdf_contact_gap)
        val meds = c.meds
        if (meds.isEmpty) {
            d.line(context.getString(R.string.emergency_meds_empty))
        } else {
            val tag = context.getString(R.string.emergency_meds_tag_immunosuppressant)
            meds.ordered.forEach { e ->
                val suffix = if (e.immunosuppressant) gap + tag else ""
                val bar = context.getString(R.string.ui_pdf_field_separator)
                d.line(fit("· ${e.name}$bar${e.detail}", MED_LINE_CHARS - suffix.length) + suffix)
            }
            if (meds.hiddenCount > 0) {
                d.line(context.getString(R.string.emergency_meds_more, meds.hiddenCount.toString()))
            }
            if (meds.hasImmunosuppressant) {
                d.line(context.getString(R.string.emergency_meds_note))
            }
        }

        d.h2(context.getString(R.string.pdf_section_contacts, c.contacts.size))
        if (c.contacts.isEmpty()) d.line(context.getString(R.string.pdf_no_contacts))
        c.contacts.forEach { ct ->
            val relation = ct.relation?.let { context.getString(R.string.ui_brand_paren, it) } ?: ""
            d.line("· ${ct.name}$relation$gap${ct.phone}" +
                (ct.hospital?.let { "$gap$it" } ?: "") +
                if (ct.isDoctor) gap + context.getString(R.string.pdf_marker_doctor) else "")
        }

        d.h2(context.getString(R.string.pdf_section_emergency_cards))
        c.cards.forEach { kb ->
            d.gap(4f)
            d.line(context.getString(R.string.ui_kb_title_bracket, kb.title))
            d.line(kb.summary, warn = kb.severityLevel == "high")
        }

        writeEmergencyQr(context, d, c)

        d.gap(12f)
        d.line(context.getString(R.string.pdf_emergency_call), warn = true)

        val f = File(File(context.filesDir, "exports"), "ashkb-emergency-card-$today.pdf")
        d.close(f)
        return f
    }

    // v1.2.13（B6 重做）：把钥匙扣二维码并进打印版——打印一张纸就同时得到
    // 「给人读的文字」与「给扫码器读的同一份信息」。内容为空时整节不出。
    //
    // v1.2.15（外部 UI 审查 P0-3）：过敏超过上限时**必须印出省略说明**。
    // 旧写法用 payload()（只回正文），被丢掉的那几条在纸面上没有任何痕迹——
    // 而这张纸的用途恰恰是让人放心地依赖它。注意本页上方印的是完整过敏原文，
    // 所以省略说明的落点是「看上面那行」，而不是「看另一份文件」。
    private fun writeEmergencyQr(
        context: Context,
        d: Doc,
        c: ReportRepository.EmergencyCard,
    ) {
        val p = c.profile
        val payload = EmergencyQr.payloadWithMeta(
            labels = EmergencyQr.Labels(
                blood = context.getString(R.string.emergency_qr_label_blood),
                diagnosis = context.getString(R.string.emergency_qr_label_diagnosis),
                allergy = context.getString(R.string.emergency_qr_label_allergy),
                call = context.getString(R.string.emergency_qr_label_call),
                allergyJoiner = context.getString(R.string.dom_lock_list_separator),
            ),
            fields = EmergencyQr.Fields(
                bloodType = p?.emergencyBloodType,
                diagnosis = p?.diagnosis,
                allergies = emptyList(),
                emergencyPhone = c.contacts.firstOrNull { it.isEmergency && !it.isDoctor }?.phone,
            ),
            allergiesJson = p?.allergies,
        ) ?: return

        d.h2(context.getString(R.string.emergency_qr_png_title))
        // v1.3.16（P2-15）：内容已在 EmergencyQr 里定长截断；万一边界情况仍编码失败，
        // 只跳过二维码这一格并明确告知，不能让整份纸质急救卡 PDF 一起失败。
        val bitmap = runCatching { QrPngWriter.render(QrCode.encodeText(payload.text, QrEcc.HIGH)) }.getOrNull()
        if (bitmap != null) {
            d.image(bitmap, QR_PRINT_SIDE_PT)
            bitmap.recycle()
        } else {
            d.line(context.getString(R.string.emergency_qr_skipped_note), warn = true)
        }
        if (payload.omittedAllergies > 0) {
            d.line(
                context.getString(
                    R.string.emergency_qr_partial_note,
                    payload.omittedAllergies,
                    EmergencyQr.MAX_ALLERGIES,
                ),
                warn = true,
            )
        }
        if (payload.truncated) {
            d.line(context.getString(R.string.emergency_qr_truncated_note), warn = true)
        }
    }

    /** 紧急卡单行药条字符上限（line() 折行阈值 ≈ (PW - 2M) / 10.5 ≈ 47，留余量给免疫抑制标签）。 */
    private const val MED_LINE_CHARS = 44

    /**
     * v1.3.2：化验异常偏离程度条形图里，判定「严重偏离」（走警示红）的百分比门槛，
     * 维护者已确认取 20（偏离参考范围 20% 以上着色警示）。
     */
    private const val DEVIATION_SEVERE_THRESHOLD_PCT = 20

    // v1.3.2：重排版用到的强调色。用属性声明而不是在函数体里写 Color.rgb(...) 裸数字——
    // 后者会被 detekt 的 MagicNumber 算作新问题（属性声明在配置里被豁免）。
    /** 摘要仪表盘数值的中性正文色。值与 C7 卡面代码一致，仅为满足 detekt。 */
    private val colorTextPrimary = Color.rgb(30, 30, 34)
    /** 警示红。值与 C7 卡面代码一致，仅为满足 detekt。 */
    private val colorWarnRed = Color.rgb(180, 40, 40)
    /** 环形成功档（依从率 ≥90）的绿色。值与 C7 卡面代码一致，仅为满足 detekt。 */
    private val colorRingGood = Color.rgb(40, 140, 80)
    /** 环形中间档（依从率 70–89）的琥珀色。值与 C7 卡面代码一致，仅为满足 detekt。 */
    private val colorRingFair = Color.rgb(190, 140, 20)

    /** v1.3.2：摘要仪表盘与后续小节之间的间距（pt）。值与 C7 卡面代码一致，仅为满足 detekt。 */
    private const val KPI_SECTION_GAP = 6f

    /** v1.3.2：化验异常条形图最多绘制的行数（对应 Web mockup 验证过的设计密度）。值与 C7 卡面代码一致，仅为满足 detekt。 */
    private const val DEVIATION_BAR_MAX_ITEMS = 6

    /**
     * 紧急卡上二维码的打印边长（pt）。
     *
     * 110pt ≈ 38.8mm，在 A4 的 595pt 宽里只占左侧一小块、右侧仍留给文字；
     * v8（49 模块）+ 8 模块静区 = 57 模块 ⇒ 每模块约 1.93pt ≈ 0.68mm，高于常见扫码器
     * 约 0.5mm 的可读下限。取整到 110 而不是「画满整行」，是为了不挤掉正文。
     */
    private const val QR_PRINT_SIDE_PT = 110f

    /** 单行截断：超上限以省略号收尾，保证紧急卡一行一药、不折行溢出。 */
    private fun fit(text: String, max: Int): String =
        if (text.length <= max) text else text.take(max - 1) + "…"

    /**
     * v1.3.2：服药打卡环形图的三档配色，复用既有的 [ClinicalThresholds.ADHERENCE_GOOD]
     * (90) / [ClinicalThresholds.ADHERENCE_FAIR] (70) 阈值——和 Compose 侧
     * `DoseCompletionBlock.kt` 里的 `completionTone()` 判定边界完全一致，只是那边用
     * Compose 的 `StatusTone`，这边是纯 `android.graphics` 环境拿不到 Compose 主题色，
     * 改用与既有 Paint 同色号的常量（成功=既有蓝 60,80,160 之外另起一个绿；警示=
     * warnPaint 同色号 180,40,40）。
     */
    private fun ringColorFor(rate: Int): Int = when {
        rate >= ClinicalThresholds.ADHERENCE_GOOD -> colorRingGood
        rate >= ClinicalThresholds.ADHERENCE_FAIR -> colorRingFair
        else -> colorWarnRed
    }

    private fun stage(context: Context, k: String) = when (k) {
        "stable" -> context.getString(R.string.pdf_stage_stable)
        "controlled" -> context.getString(R.string.pdf_stage_controlled)
        "flare" -> context.getString(R.string.pdf_stage_flare)
        else -> context.getString(R.string.pdf_stage_unknown)
    }
    private fun freq(context: Context, k: String) = when (k) {
        "DAILY" -> context.getString(R.string.pdf_freq_daily)
        "BID" -> context.getString(R.string.pdf_freq_bid)
        "Q8H" -> context.getString(R.string.pdf_freq_q8h)
        "WEEKLY" -> context.getString(R.string.pdf_freq_weekly)
        "BIW" -> context.getString(R.string.pdf_freq_biw)
        "Q2W" -> context.getString(R.string.pdf_freq_q2w)
        // v1.2.4：这两个此前没有分支，落进 `else -> k` 会在 PDF 上印出英文枚举名
        // （「MONTHLY」/「CUSTOM」）——给医生看的报告里出现内部 key 是明显的漏译。
        "MONTHLY" -> context.getString(R.string.pdf_freq_monthly)
        "CUSTOM" -> context.getString(R.string.pdf_freq_custom)
        "PRN" -> context.getString(R.string.pdf_freq_prn)
        else -> k
    }
}

/**
 * B13：把 kv() 的值折成不超过 maxWidth 的行（保留值里的强制换行 `\n`）。
 *
 * 纯函数 + 注入测宽（生产传 `Paint::measureText`，单测用假的等宽度量）：
 * 每段贪心按字符累加，直到再加一个字符就超宽；单个字符本身比 maxWidth 还宽时
 * 也至少取这一个字符（否则会原地打转死循环）。空段落产出一个空行——与原实现
 * 「空值照画一行、y 前进 16」的排版一致。
 */
internal fun wrapPdfText(value: String, maxWidth: Float, widthOf: (String) -> Float): List<String> {
    val rows = mutableListOf<String>()
    for (paragraph in value.split('\n')) {
        if (paragraph.isEmpty()) {
            rows.add("")
            continue
        }
        var start = 0
        while (start < paragraph.length) {
            var end = start + 1
            while (end < paragraph.length && widthOf(paragraph.substring(start, end + 1)) <= maxWidth) end++
            rows.add(paragraph.substring(start, end))
            start = end
        }
    }
    return rows
}
