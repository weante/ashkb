package com.ashkb.app.ui.knowledge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

import com.ashkb.app.R
import com.ashkb.app.data.entity.KbEntry
import com.ashkb.app.domain.KbUserEntry
import com.ashkb.app.ui.components.AshkbTextField
import com.ashkb.app.ui.components.DestructiveAction
import com.ashkb.app.ui.components.StatusChip
import com.ashkb.app.ui.theme.Size
import com.ashkb.app.ui.theme.Spacing
import com.ashkb.app.ui.theme.StatusTone
import org.json.JSONArray
import org.json.JSONObject

/**
 * K 模块条目详情（v1.3.2 重做 · 参考「阅读器式」条目页）。
 *
 * ### 为什么不再用 AlertDialog
 * v1.2.x 用的是 `AlertDialog(title = 标题, text = 一长串 Column)`：
 *  · 标题与正文共用同一层字号（标题只比正文大两号），关上弹窗后读者记不住「这条讲什么」；
 *  · 摘要 / 备注 / 处置 / 证据 / 来源**五段平铺**，中间只有 `Spacing.md` 的空白，
 *    扫描时没有落脚点；
 *  · 证据原文（常是整段英文引用）与正文同样式，长文里读者分不清「哪句是作者说的、哪句是文献说的」。
 *
 * 现在改成**贴底整页 sheet**（`Dialog` + 10% 顶部露出，不用 `ModalBottomSheet` 是因为后者的
 * 动画状态机在 Robolectric 下不可靠，而本文件要能被普通单测打开）：
 *  · 顶部一条 grabber + 类别徽章 + 关闭，标题独占一屏宽度；
 *  · 摘要用 `bodyLarge` 单独成块（前景色，不是次要色）——它是「这条值不值得往下读」的判断依据；
 *  · 之后按 **我的备注 → 处置与建议 → 证据原文 → 补充字段 → 依据与出处** 分段，
 *    段与段之间用 1dp 分隔线 + 24dp 留白，段标题用 12sp 拉字距的小字（`SectionLabel`）；
 *  · 证据原文改**左侧 2dp 竖线引用块**，与正文拉开「这是文献原话」的语义；
 *  · 底部一条常驻动作条（关闭 / 编辑 / 删除），不随长文滚走。
 *
 * 不变量：所有既有文案键与文本节点原样保留（`kb_note_*`、`knowledge_*`、`checkup_disposition` 等），
 * 备注仍是「与条目内容分开存储」的两层结构，写入路径仍由外层 ViewModel 注入。
 */
@Composable
fun KbDetailDialog(
    entry: KbEntry,
    today: String,
    onSaveNote: (String?) -> Unit,
    onDismiss: () -> Unit,
    // v1.2.16：只有自己写的条目（`usr-` 前缀）才传这两个；种子条目为 null。
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val payload = runCatching { JSONObject(entry.payload) }.getOrDefault(JSONObject())
    val mine = KbUserEntry.isUserEntry(entry.id)
    // v1.2.7（批次 14 / R8）：**用调用方注入的 `today`**，不读系统时钟——
    // 与列表行 `overdue = entry.reviewDue < today` 同一个值（「同一屏同一件事只允许一个日期源」）。
    val overdue = entry.reviewDue < today

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Surface(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
            ) {
                Column(Modifier.fillMaxSize()) {
                    SheetGrabber()
                    SheetTopBar(category = entry.category, onDismiss = onDismiss)
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = Spacing.xl),
                    ) {
                        TitleBlock(entry = entry, overdue = overdue, mine = mine)
                        SummaryLead(entry.summary)
                        SectionDivider()
                        NoteEditor(entry = entry, onSaveNote = onSaveNote)
                        SectionDivider()
                        PayloadBody(payload = payload)
                        SourceBlock(entry = entry, mine = mine)
                        DisclaimerLine(mine = mine)
                    }
                    SheetFooter(onDismiss = onDismiss, entryTitle = entry.title, onEdit = onEdit, onDelete = onDelete)
                }
            }
        }
    }
}

/** 顶部拖拽指示条：纯视觉，告诉读者「这是一张可下拉关闭的 sheet」。 */
@Composable
private fun SheetGrabber() {
    Box(Modifier.fillMaxWidth().padding(top = Spacing.sm), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

/** 类别徽章 + 关闭。关掉对话框是**唯一**的退出动作，放右上角，符合「阅读器」的既视感。 */
@Composable
private fun SheetTopBar(category: String, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.xl, end = Spacing.sm, top = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(category)
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onDismiss, modifier = Modifier.size(Size.touchMin)) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = stringResource(R.string.common_close),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 标题 + 状态胶囊。标题独占一行宽度，不与徽章抢位置。 */
@Composable
private fun TitleBlock(entry: KbEntry, overdue: Boolean, mine: Boolean) {
    Text(
        entry.title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = Spacing.xs),
    )
    // T14（D4）：种子条目（知识库与 itx-010 把关都是 AI）统一挂「AI 整理 · 未经临床复核」标签。
    // 个人条目是我自己写的，不挂这个标签；标签只陈述事实，不弱化条目内容。
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (!mine) {
            StatusChip(text = stringResource(R.string.knowledge_ai_unreviewed), tone = StatusTone.Info)
        }
        if (overdue) {
            StatusChip(
                text = stringResource(R.string.checkup_overdue_note),
                tone = StatusTone.Warning,
                icon = Icons.Rounded.Schedule,
            )
        }
        if (mine) {
            StatusChip(text = stringResource(R.string.kb_user_badge), tone = StatusTone.Brand)
        }
    }
}

/** 摘要：`bodyLarge` + 前景色。它是「要不要继续读」的判断依据，不该用次要色压暗。 */
@Composable
private fun SummaryLead(summary: String) {
    Text(
        summary,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = Spacing.md),
    )
}

/** 段间分隔：1dp 发线 + 上下各 24dp（`Spacing.lg`），比纯留白更能切出「章节感」。 */
@Composable
private fun SectionDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = Spacing.lg),
        thickness = Size.divider,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

/** 段标题：12sp、中字重、拉字距的小字，颜色用次要色——只做「标签」，不与正文抢眼。 */
@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(bottom = Spacing.sm),
    )
}

/**
 * B2 个人备注层：插在摘要之后、处置建议之前——患者自己写下的感受比通用种子内容更需要先被看到。
 *
 * 备注与条目正文是**两层独立存储**（`user_note` 列 vs `payload`），编辑备注永远不会动条目内容；
 * 编辑态与空态都给一句提示，就是为了打消「会不会覆盖条目」的顾虑。
 */
@Composable
private fun NoteEditor(entry: KbEntry, onSaveNote: (String?) -> Unit) {
    var editing by remember(entry.id) { mutableStateOf(false) }
    // draft 的 key 带上 entry.userNote：保存后 entry 会换新实例，草稿必须跟着重同步，否则残留旧文本
    var draft by rememberSaveable(entry.id, entry.userNote) { mutableStateOf(entry.userNote ?: "") }
    val savedNote = entry.userNote?.takeIf { it.isNotBlank() }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SectionLabel(stringResource(R.string.kb_note_title), Modifier.weight(1f))
        when {
            editing -> Unit
            savedNote == null -> TextButton(onClick = { editing = true }) {
                Text(stringResource(R.string.kb_note_edit))
            }
            else -> TextButton(onClick = { editing = true }) {
                Text(stringResource(R.string.kb_note_edit_action))
            }
        }
    }
    if (editing) {
        AshkbTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text(stringResource(R.string.kb_note_title)) },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            TextButton(onClick = {
                onSaveNote(draft)
                editing = false
            }) { Text(stringResource(R.string.common_save)) }
            TextButton(onClick = { editing = false }) { Text(stringResource(R.string.common_cancel)) }
            Spacer(Modifier.weight(1f))
            // 清除是破坏性动作：用 error 色拉开距离，避免与保存并排时误触
            TextButton(onClick = {
                onSaveNote(null)
                editing = false
            }) { Text(stringResource(R.string.kb_note_clear), color = MaterialTheme.colorScheme.error) }
        }
    } else if (savedNote == null) {
        Text(
            stringResource(R.string.kb_note_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Text(savedNote, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { onSaveNote(null) }) {
                Text(stringResource(R.string.kb_note_clear), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    // 编辑态与空态都给提示：说明备注与条目内容分开存储，打消「会不会覆盖条目」的顾虑
    if (editing || savedNote == null) {
        Text(
            stringResource(R.string.kb_note_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xxs),
        )
    }
}

/**
 * payload 正文展开：只读既有键（`content` / `action` / `evidence` 与各分类的补充字段）。
 *
 * v1.2.16：个人条目的 payload 就写在这几个键上（见 `KbUserEntry.payloadOf`），
 * 因此新增这类条目**不需要改这里的渲染路径**，也不会出现「存了但看不见」的字段。
 */
@Composable
private fun PayloadBody(payload: JSONObject) {
    ActionList(stringResource(R.string.checkup_disposition), payload.optArr("action"))
    QuoteList(stringResource(R.string.knowledge_evidence_source), payload.optArr("evidence"))
    LabeledText(stringResource(R.string.knowledge_key_points), payload.optStr("content"))
    LabeledText(stringResource(R.string.med_dose_anchor), payload.optStr("dose"))
    LabeledText(stringResource(R.string.knowledge_benefit), payload.optStr("benefit"))
    LabeledText(stringResource(R.string.knowledge_risk), payload.optStr("risk"))
    LabeledText(stringResource(R.string.knowledge_alternative), payload.optStr("alternative_hint"))
    LabeledText(stringResource(R.string.report_threshold_note), payload.optStr("note"))
    LabeledText(stringResource(R.string.knowledge_trigger_condition), payload.optStr("condition"))
    payload.optStr("value")?.let {
        LabeledText(stringResource(R.string.report_threshold), "$it ${payload.optStr("unit") ?: ""}")
    }
}

/**
 * 「处置与建议」：编号圆点 + 正文。
 *
 * 编号用 22dp 的圆形数字而非「1. 」文本前缀——长句折行时，文本前缀会把第二行顶回行首，
 * 圆形数字让续行自动对齐到正文列（与「证据原文」的竖线引用块一起，构成两种不同的列表语义）。
 */
@Composable
private fun ActionList(title: String, arr: JSONArray?) {
    if (arr == null || arr.length() == 0) return
    SectionLabel(title)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        for (i in 0 until arr.length()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${i + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    arr.optString(i),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    Spacer(Modifier.height(Spacing.lg))
}

/** 「证据原文」：左侧 2dp 竖线的引用块，与正文拉开「这是文献原话」的语义。 */
@Composable
private fun QuoteList(title: String, arr: JSONArray?) {
    if (arr == null || arr.length() == 0) return
    SectionLabel(title)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        for (i in 0 until arr.length()) {
            // IntrinsicSize.Min 让竖线跟着整段文字的高度走（短句不被拉长、长句不被截断）
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(
                    Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(1.dp))
                        .background(MaterialTheme.colorScheme.outline),
                )
                Text(
                    arr.optString(i),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = Spacing.md),
                )
            }
        }
    }
    Spacer(Modifier.height(Spacing.lg))
}

@Composable
private fun LabeledText(label: String, content: String?) {
    if (content == null) return
    SectionLabel(label)
    Text(content, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    Spacer(Modifier.height(Spacing.lg))
}

/** 底部常驻动作条：关闭固定在右，自己写的条目在左给「编辑 / 删除」。 */
@Composable
private fun SheetFooter(
    onDismiss: () -> Unit,
    entryTitle: String,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    HorizontalDivider(thickness = Size.divider, color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        KbDialogDismissActions(entryTitle = entryTitle, onEdit = onEdit, onDelete = onDelete)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onDismiss, modifier = Modifier.height(Size.touchMin)) {
            Text(stringResource(R.string.common_close))
        }
    }
}

/**
 * 来源与证据层级。
 *
 * v1.1.2：详情页把层级展开成**完整释义**（列表只给短版），S4 的「商业平台 · 仅备用」这一限定
 * 也在这里才说得清。v1.2.16：个人条目没有「适配 / 复核 / 版本」这套溯源字段（复核日固定
 * 9999-12-31 只为不触发到期告警），显示出来只会是一串假日期，故只给层级释义。
 */
@Composable
private fun SourceBlock(entry: KbEntry, mine: Boolean) {
    val uriHandler = LocalUriHandler.current
    SectionDivider()
    Text(
        stringResource(R.string.knowledge_source_line, entry.sourceName),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        if (mine) {
            tierFullLabel(entry.sourceTier)
        } else {
            stringResource(
                R.string.knowledge_evidence_meta,
                tierFullLabel(entry.sourceTier),
                entry.adaptedAt,
                entry.reviewDue,
                entry.version,
            )
        },
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.xxs),
    )
    if (entry.sourceUrl.isNotBlank()) {
        FilledTonalButton(
            onClick = { runCatching { uriHandler.openUri(entry.sourceUrl) } },
            modifier = Modifier.padding(top = Spacing.md),
        ) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(Size.iconSm))
            Spacer(Modifier.width(Spacing.xs))
            Text(stringResource(R.string.knowledge_view_source))
        }
    }
}

@Composable
private fun DisclaimerLine(mine: Boolean) {
    Text(
        stringResource(R.string.knowledge_disclaimer),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.lg, bottom = Spacing.lg),
    )
    // T14（D4）：种子条目在免责声明下方补一句「AI 辅助整理、未经临床复核」的说明；
    // 个人条目是我自己写的，不适用这句话。
    if (!mine) {
        Text(
            stringResource(R.string.knowledge_ai_unreviewed_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = Spacing.lg),
        )
    }
}

/** 弹窗底部左侧的「编辑 / 删除」（只有个人条目才会走到这里，见 [KbDetailDialog]）。 */
@Composable
private fun KbDialogDismissActions(
    entryTitle: String,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (onEdit != null) {
            TextButton(onClick = onEdit, modifier = Modifier.height(Size.touchMin)) {
                Text(stringResource(R.string.common_edit))
            }
        }
        if (onDelete != null) {
            DestructiveAction(
                label = stringResource(R.string.common_delete),
                confirmTitle = stringResource(R.string.kb_user_delete_confirm_title),
                confirmBody = stringResource(R.string.kb_user_delete_confirm_body, entryTitle),
                onConfirm = onDelete,
            )
        }
    }
}

private fun JSONObject.optArr(key: String): JSONArray? =
    if (has(key) && !isNull(key)) optJSONArray(key) else null

private fun JSONObject.optStr(key: String): String? =
    if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null
