package com.ashkb.app.ui.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import com.ashkb.app.ui.components.AshkbTextField
import com.ashkb.app.R
import com.ashkb.app.data.entity.InjSite
import com.ashkb.app.data.entity.Medication
import com.ashkb.app.data.entity.SkipReason
import com.ashkb.app.data.repo.ReminderConfigRepository
import com.ashkb.app.data.repo.TodayItem
import com.ashkb.app.domain.AdherenceCalc
import com.ashkb.app.domain.InjectionFeverPrompt
import com.ashkb.app.domain.MinimalMode
import com.ashkb.app.domain.MissedDose
import com.ashkb.app.domain.PendingDoses
import com.ashkb.app.domain.ResText
import com.ashkb.app.domain.ScheduleCalc
import com.ashkb.app.domain.SupplementLogStatus
import com.ashkb.app.domain.SupplementTodayPlan
import com.ashkb.app.domain.SupplementTodaySlot
import com.ashkb.app.domain.TodayMedsEmpty
import com.ashkb.app.reminder.NotificationHelper
import com.ashkb.app.reminder.SupplementReminderScheduler
import com.ashkb.app.reminder.SystemSetupGuides
import com.ashkb.app.ui.GlobalMessages
import com.ashkb.app.ui.components.AlertBanner
import com.ashkb.app.ui.components.DisclaimerNote
import com.ashkb.app.ui.components.EmptyState
import com.ashkb.app.ui.components.SectionCard
import com.ashkb.app.ui.components.StatusChip
import com.ashkb.app.ui.components.rememberDateFormatter
import com.ashkb.app.ui.theme.Clinical
import com.ashkb.app.ui.theme.DataLarge
import com.ashkb.app.ui.theme.Size
import com.ashkb.app.ui.theme.Spacing
import com.ashkb.app.ui.theme.StatusTone
import com.ashkb.app.ui.theme.TimeRail
import com.ashkb.app.ui.theme.accent
import java.util.Locale
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 今日页（route `today`）。
 *
 * ### v1.0.87（批次 12）：按分区收口，根级 Flow 由 9 条降到 3 条
 * 本页此前在**根级**收集 9 条 Flow（profile / today / alerts / symptomRecorded / exerciseDone /
 * minimalPrompt / yesterdayPending / todayDate，外加由 todayDate 派生的 yesterdayDate），
 * 其中 `today` 会在每次打卡、`minimalPrompt` 会在每次进页时发射——因为读点在根级，
 * 任何一条变化都会把整屏（Hero、极简横幅、告警横幅、两枚快捷入口、补记卡、整张药品列表）
 * 一起拖进重组。现在改为**按分区收口**：每个 section 在自己内部收集它渲染的状态，
 * 根部只留三条：
 *  · [profile]——Hero 的「姓名 · 诊断」、极简横幅、补记卡（空态文案分叉）三处都要它，
 *    `isMinimal` 也由它派生（同一份判据给横幅与快捷入口共用，不能各收一次）；
 *  · [todayDate]——Hero 的日期标题、药品卡的漏服判定（`isMissed` 以「槽位所属日 + 计划时刻」为判据，
 *    见其注释）、补记卡的「昨天」三处**必须是同一个「今天」**。批次 9 修的就是「两处各读一次系统时钟、
 *    跨零点前后差一天」的缺陷，所以这条日期流绝不允许下移到 section 里各收一份；
 *  · [today]——药品列表的**内容**，必须由根部的 `LazyColumn` 亲自发出（理由见下）。
 * 生命周期观察（进页 / 回前台跟系统时钟对一次日期）不进任何 section：它不渲染任何东西，
 * 却必须在整页存活期间生效。
 *
 * ### 为什么 `today` 不能像其它六条那样下移（本轮的技术边界，实测编译失败）
 * v1.0.91（批次 16）**更正**：原文写"`item { }` 里不能用 `remember`/`collectAsStateWithLifecycle`"，
 * 经一次性编译探针实测**这条是错的**——`LazyListScope.item { }` 的 lambda **本身就是组合上下文**，
 * 里面**可以**直接写 `remember` / `collectAsStateWithLifecycle`（探针编译通过）。
 * 真正编译不过的是**另一个写法**：把函数标成 `@Composable LazyListScope.` 扩展、再从 `LazyColumn`
 * 的内容 lambda 里调用它——那时**调用点**不是组合上下文。下面两条结论仍成立，但只针对那个写法。
 * `LazyListScope.item { }` / `items(...) { }` 只在**列表作用域**里解析得到，而
 * `remember` / `mutableStateOf` / `collectAsStateWithLifecycle` 只能在**组合上下文**里调用。
 * 想让一个 section 同时「自己收 Flow」并「把卡片发进宿主列表」，实测两条路都走不通：
 *  · 标成普通 `LazyListScope` 扩展 → 里面的 `remember` / `collectAsStateWithLifecycle` 报
 *    `Functions which invoke @Composable functions must be marked with the @Composable annotation`；
 *  · 标成 `@Composable LazyListScope.` 扩展 → 在 `LazyColumn` 的内容 lambda 里调用时，
 *    调用点本身不是组合上下文，报
 *    `@Composable invocations can only happen from the context of a @Composable function`。
 * 两条绕法也都被否掉：
 *  · 在 section 里再套一个 `LazyColumn`——嵌套滚动容器在无界高度下布局失败，且 `key` 与
 *    滚动位置一并丢失；
 *  · 把整个列表塞进一个 `item { }`——等于放弃虚拟化，药一多就全量组合。
 * 所以列表**内容**（[today]）留在根部；item 的**内容**仍是独立 composable（[MedCheckCard]），
 * 四个弹层的状态也只能留在根部（它们的写入点是卡片回调，而卡片回调在列表作用域里创建）。
 * 好消息是这四个 `remember` **不是 Flow**：它们不会自己发射，只是四个状态槽位。
 *
 * 真正下移的是**六条会自己发射的流**：`alerts` / `symptomRecorded` / `exerciseDone` /
 * `minimalPrompt` / `yesterdayPending` 各自收进对应 section 的 `item { }` 内容 composable，
 * `yesterdayDate` 这个派生值直接在补记卡里由入参今天算。它们此前每一次发射都在拖着整屏重组。
 *
 * 维护约定（后续加状态时请沿用，与 `BackupScreen` v1.0.85 同一套）：
 *  · 某个状态只被一个 section 渲染 → 在那个 section 里 collect，不要拿回根部；
 *  · section 的入参只给「父级自己也要用」的值，其余进去自己收；
 *  · 不要在 section 里顺手读与自己无关的 VM 状态——那等于把重组范围又扩大回来。
 *  · **`collectAsStateWithLifecycle` 一律用无参重载**：它取的是 VM 里 `stateIn` 的 `initialValue`，
 *    写成 `initialValue = …` 等于在同一条流上再声明一份初值，两处迟早不一致
 *    （本页 `todayDate` 的初值就是 `DateProvider` 给的「今天」，重写只会引入第三个日期源）。
 */
@Composable
fun TodayScreen(
    vm: TodayViewModel,
    onMedListNeeded: () -> Unit,
    /**
     * v1.2.19：空态卡第三种情形（有药、今天不排）的出口——去**药单管理**看整体方案。
     * 与 [onMedListNeeded]（直达新增药品表单）分开：这时用户并不缺药，不该被推到空白表单。
     */
    onOpenMeds: () -> Unit = {},
    onOpenSymptom: () -> Unit = {},
    onOpenExercise: () -> Unit = {},
    /** v1.2.9：首页补剂卡的「管理」入口——跳营养与骨健康（补剂档案的增删改在那里）。 */
    onOpenWellness: () -> Unit = {},
) {
    // ---- 根级仅存的 3 条 Flow（整屏骨架 / 跨 section 胶水 / 列表内容）----
    val profile by vm.profile.collectAsStateWithLifecycle()
    val todayDate by vm.todayDate.collectAsStateWithLifecycle()
    val items by vm.today.collectAsStateWithLifecycle()
    // 极简模式判据：横幅与快捷入口行共用（各收一次 profile 就会出现两份真相，且多一次订阅）
    val isMinimal = profile?.uiMode == MinimalMode.MODE_MINIMAL

    // v1.0.73：不再需要 context——打卡 / 跳过 / 顺延后的重排已折进 TodayViewModel（写入后同协程 + IO）
    // v1.0.87（批次 12）：这四个 target 是**唯一**没能下移的输入状态，理由见类注释
    // （列表作用域上不能 `remember`，而它们的写入点全在卡片回调里）。它们不是 Flow：
    // 留着只是四个 `remember` 槽位，不会自己发射、不会扩大重组。
    var skipTarget by remember { mutableStateOf<TodayItem?>(null) }
    var injTarget by remember { mutableStateOf<TodayItem?>(null) }
    var postponeTarget by remember { mutableStateOf<TodayItem?>(null) }
    var missedGuideTarget by remember { mutableStateOf<TodayItem?>(null) }

    // v1.3.3（审查 B15 / T13）：注射打卡前的发热软提示目标。写入点同样是卡片回调（药品卡 /
    // 补记卡），故与四个弹层 target 同住根级；它不是 Flow，不会自己发射。
    var feverGate by remember { mutableStateOf<FeverGateSource?>(null) }

    // v1.0.84（批次 9）：进页 / 回前台各跟系统时钟对一次日期（实现见 RefreshDateOnResume）
    RefreshDateOnResume(vm = vm)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item { Spacer(Modifier.height(Spacing.md)) }

        // ---- Hero：一屏一主角（今天是"下一次该做什么"）----
        item {
            HeroHeader(
                dateText = todayDate.format(rememberDateFormatter()),
                who = profile?.let { "${it.displayName} · ${it.diagnosis}" }
                    ?: stringResource(R.string.today_profile_not_built),
                // 两个计数只喂这一行：它们随 `items` 变，放根部算等于每次打卡都让整屏跟着重组
                // v1.2.9（裁决项 2 = A）：`partial` 不再计入待办——用户已记「部分完成」，
                // 与 done / skipped 同属已结算（`TodayItem.isSettled`），再挂进「待办 N」等于催第二次。
                pendingCount = items.count { !it.isSettled && !it.isPrn },
                scheduledCount = items.count { !it.isPrn },
            )
        }

        // v1.3.14（P2-7）：通知被拒 / 总开关被关后，今日页顶部常驻入口——一键去系统通知设置
        item { NotificationOffBanner() }

        // ---- v1.0.65 B12：极简模式横幅（发作期输入减负；退出入口就在此处）----
        item { MinimalModeBanner(vm = vm, visible = isMinimal) }

        // ---- 告警必须成为视觉主角（原为 error.copy(alpha=0.10) 的扁平卡）----
        item { TodayAlertsSection(vm = vm, onOpenSymptom = onOpenSymptom) }

        // ---- 两枚大按钮（≥56dp），取代两个同款小卡 ----
        // v1.0.65 B12：极简模式下只留核心的「症状记录」，隐藏运动入口（减负）
        item {
            QuickEntryRow(
                vm = vm,
                isMinimal = isMinimal,
                onOpenSymptom = onOpenSymptom,
                onOpenExercise = onOpenExercise,
            )
        }

        // v1.0.74：跨零点补记卡——昨天已到点却没记录的剂量，在这里补记（写入槽位所属日）。
        // 缺口背景（2026-09-30 真机实测）：23:55 那剂的追问落在次日 00:25，用户被提醒后回到应用
        // 只能给「今天」的槽位打卡 → 昨天那剂永远补不上、今天那剂却被提前记录。通知上的「已服用」
        // 走的是槽位所属日（v1.0.73），但用户往往直接回应用，故必须有这个入口。
        // v1.3.3（审查 B15 / T13）：补记卡上的注射剂同样先过发热软提示（按补记归属日的体温）。
        yesterdayPendingSection(vm = vm, todayDate = todayDate, onGate = { feverGate = it })

        // 药品列表 + 四态卡片（四个弹层的状态与渲染都在根级，理由见类注释）
        medCardItems(
            vm = vm,
            items = items,
            todayDate = todayDate,
            profileMissing = profile == null,
            onMedListNeeded = onMedListNeeded,
            onOpenMeds = onOpenMeds,
            callbacks = MedCardCallbacks(
                onCheckIn = { item ->
                    // v1.3.3（审查 B15 / T13）：注射剂（且非按需）先过发热软提示，再选部位；
                    // 其余直接打卡——旧实现在 onCheckIn 里的同一个分支
                    if (item.med.route == "injection" && !item.isPrn) feverGate = FeverGateSource.Today(item)
                    else vm.checkIn(item)
                },
                onSkip = { skipTarget = it },
                onPostpone = { postponeTarget = it },
                // v1.3.3：按需注射同样先过发热软提示——PRN 生物制剂恰恰常在发热时用，
                // 这条路径此前完全绕过确认
                onPrnTaken = { item ->
                    if (item.med.route == "injection") feverGate = FeverGateSource.Today(item)
                    else vm.checkIn(item)
                },
                onMissedGuide = { missedGuideTarget = it },
            ),
        )

        // v1.2.9：今日补剂卡。维护者反馈（m02219）补剂提醒时刻只能在「健康 → 营养与骨健康」
        // 里打卡，首页看不到任何补剂入口。这里给一张自收流量的卡：数据面在 TodayViewModel
        // （不依赖营养页是否被创建过），状态文案复用 SupplementLogStatus（与营养页同一套口径）。
        // v1.3.6：卡片按排期把每一剂画成一格（槽位级打卡），日历由根部 `todayDate` 传入
        item { TodaySupplementCard(vm = vm, todayDate = todayDate, onOpenWellness = onOpenWellness) }

        item { Spacer(Modifier.height(Spacing.xxl)) }
    }

    // v1.3.3（审查 B15 / T13）：注射打卡入口的第二段——「仍然记录」之后：排定的注射先选部位
    // （InjSiteDialog），按需的直接落库。这段分支连同五个弹层的渲染一起收进
    // [TodayDialogHost]（detekt `LongMethod` / `CyclomaticComplexMethod`：留在根部会越过 80 行 / 15）。
    fun clearDialog(which: TodayDialog) {
        when (which) {
            TodayDialog.SKIP -> skipTarget = null
            TodayDialog.INJ_SITE -> injTarget = null
            TodayDialog.POSTPONE -> postponeTarget = null
            TodayDialog.MISSED_GUIDE -> missedGuideTarget = null
            TodayDialog.FEVER -> feverGate = null
        }
    }

    // 五个弹层在 `LazyColumn` 之外渲染（与旧实现位置相同）：AlertDialog 是独立窗口，不参与列表布局
    TodayDialogHost(
        vm = vm,
        pending = TodayDialogTargets(
            skip = skipTarget,
            injSite = injTarget,
            postpone = postponeTarget,
            missedGuide = missedGuideTarget,
            fever = feverGate,
        ),
        // v1.1.1（MEDIUM-4）：顺延对话框要的「今天」由**根部这一份**传下去。
        // 不在 TodayDialogs 里再收一次 vm.todayDate：那样同屏就有两个「今天」，
        // 正是批次 9 修掉的缺陷（`TodayScreenStateScopeTest` 会红）。
        today = todayDate,
        onStartInjection = { injTarget = it },
        onCheckIn = vm::checkIn,
        onCheckInYesterday = vm::checkInYesterday,
        onClear = ::clearDialog,
    )

    // v1.0.65 B12：连续 3 天无核心记录 → 问原因；身体不适 / 住院 → 极简模式
    // 这是**跨 section 的一次性事件**（不渲染任何卡片，但必须在整页存活期间可弹），故留在根部。
    MinimalPromptDialog(vm = vm)
}

/**
 * 五个弹层的宿主：渲染 + 「发热软提示 → 原打卡路径」的路由。
 *
 * v1.3.3（审查 B15 / T13）从 `TodayScreen` 抽出：根部要同时容纳列表骨架与弹层路由时越过
 * detekt 的 `LongMethod`（80 行）/ `CyclomaticComplexMethod`（15）。状态仍在根部持有
 * （写入点在卡片回调里，见 `TodayScreen` 类注释），这里只接值 + 三个打卡入口回调。
 */
@Composable
private fun TodayDialogHost(
    vm: TodayViewModel,
    pending: TodayDialogTargets,
    /** v1.1.1（MEDIUM-4）：根部那一份「今天」——顺延对话框据此算目标日，不再自己读系统时钟。 */
    today: LocalDate,
    /** 排定注射「仍然记录」后的第一段：开注射部位选择（写根部的 injTarget）。 */
    onStartInjection: (TodayItem) -> Unit,
    onCheckIn: (TodayItem) -> Unit,
    onCheckInYesterday: (PendingDoses.Pending) -> Unit,
    onClear: (TodayDialog) -> Unit,
) {
    // 注射打卡的第二段——「仍然记录」之后：排定的注射先选部位，按需的直接落库。
    // 局部函数让 [TodayDialogs] 的 onFeverRecord 与 onCheckIn 路径共用同一段「排定 / 按需」
    // 分支（两边各写一份迟早会漂移）。
    fun recordInjection(item: TodayItem) {
        if (item.med.route == "injection" && !item.isPrn) onStartInjection(item) else onCheckIn(item)
    }

    // v1.3.3（审查 B15 / T13）：发热软提示选「仍然记录」→ 回到该剂量原本的打卡路径；
    // 选「取消」只关提示，不写任何东西（只提示、不阻断的「取消」侧）——清空统一走 onClear。
    TodayDialogs(
        vm = vm,
        pending = pending,
        today = today,
        onClear = onClear,
        onFeverRecord = { source ->
            when (source) {
                is FeverGateSource.Today -> if (source.item.isPrn) onCheckIn(source.item) else recordInjection(source.item)
                is FeverGateSource.Yesterday -> onCheckInYesterday(source.pending)
            }
        },
        onFeverCancel = { onClear(TodayDialog.FEVER) },
    )
}

/** 五个弹层各自的打开目标（`null` = 关着）。收成一组，让 [TodayDialogs] 的形参停在 3 个。 */
private data class TodayDialogTargets(
    val skip: TodayItem?,
    val injSite: TodayItem?,
    val postpone: TodayItem?,
    val missedGuide: TodayItem?,
    /** v1.3.3（审查 B15 / T13）：注射打卡前的发热软提示（今日卡 / 补记卡）。 */
    val fever: FeverGateSource?,
)

/** 弹层标识：清空回调据此只清一个（比五个 `() -> Unit` 形参更省，也更难写错）。 */
private enum class TodayDialog { SKIP, INJ_SITE, POSTPONE, MISSED_GUIDE, FEVER }

/**
 * v1.3.3（审查 B15 / T13）：发热软提示的来源。
 *
 * 两个入口的「之后」不同：今日卡上排定的注射选「仍然记录」后还要选部位、按需注射直接落库；
 * 昨日补记卡则回 [TodayViewModel.checkInYesterday]（按补记归属日）。
 */
private sealed interface FeverGateSource {
    data class Today(val item: TodayItem) : FeverGateSource
    data class Yesterday(val pending: PendingDoses.Pending) : FeverGateSource
}

/**
 * v1.0.84（批次 9）：进页 / 回前台各跟系统时钟对一次日期。
 *
 * 深睡会暂停 Handler 的 `postDelayed` 计时（见 [TodayViewModel.refreshDateIfStale]），只靠 VM 的
 * 跨零点 ticker 在「夜里手机睡着」这个最常见的情形下会晚点，届时日期标题与昨日待补卡都会落后一天。
 *
 * v1.0.87（批次 12）抽成独立函数：它是**纯副作用、不渲染任何东西**，却必须随整页存活——
 * 留在根部只会把列表骨架的代码挤长（detekt `LongMethod`）。
 */
@Composable
private fun RefreshDateOnResume(vm: TodayViewModel) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        vm.refreshDateIfStale()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshDateIfStale()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

/**
 * 卡片点击触发的五个弹层（跳过原因 / 注射部位 / 注射顺延 / 漏服指引 / 注射前发热软提示）。
 *
 * v1.0.87（批次 12）从 `TodayScreen` 抽出：根部函数要同时容纳列表骨架与这四个弹层，
 * 会越过 detekt 的 `LongMethod`（80 行）。抽出后职责也更清楚——根部只管「屏上有哪几块」，
 * 弹层怎么呈现归这里。状态仍由根部持有（它们的写入点是卡片回调，见 `TodayScreen` 类注释），
 * 这里只接值 + 一个按标识清空的回调。
 */
@Composable
private fun TodayDialogs(
    vm: TodayViewModel,
    pending: TodayDialogTargets,
    /** v1.1.1（MEDIUM-4）：根部那一份「今天」——顺延对话框据此算目标日，不再自己读系统时钟。 */
    today: LocalDate,
    onClear: (TodayDialog) -> Unit,
    /** v1.3.3（审查 B15 / T13）：发热软提示「仍然记录」→ 执行原打卡路径；「取消」→ 只关提示。 */
    onFeverRecord: (FeverGateSource) -> Unit,
    onFeverCancel: () -> Unit,
) {
    pending.skip?.let { target ->
        SkipDialog(
            medName = target.med.name,
            onConfirm = { reason, note ->
                vm.skip(target, reason, note)
                onClear(TodayDialog.SKIP)
            },
            onDismiss = { onClear(TodayDialog.SKIP) },
        )
    }

    pending.injSite?.let { target ->
        InjSiteDialog(
            medName = target.med.name,
            lastSite = target.med.injLastSite,
            onConfirm = { site ->
                vm.checkIn(target, injSite = site)
                onClear(TodayDialog.INJ_SITE)
            },
            onDismiss = { onClear(TodayDialog.INJ_SITE) },
        )
    }

    pending.postpone?.let { target ->
        PostponeDialog(
            medName = target.med.name,
            cycleDays = target.med.injCycleDays,
            today = today,
            onConfirm = { date ->
                vm.postpone(target, date)
                onClear(TodayDialog.POSTPONE)
            },
            onDismiss = { onClear(TodayDialog.POSTPONE) },
        )
    }

    pending.missedGuide?.let { target ->
        MissedDoseDialog(item = target, onDismiss = { onClear(TodayDialog.MISSED_GUIDE) })
    }

    pending.fever?.let { source ->
        FeverPromptDialog(
            vm = vm,
            source = source,
            today = today,
            onRecord = { onFeverRecord(source) },
            onCancel = onFeverCancel,
        )
    }
}

/**
 * v1.3.3（审查 B15 / T13）：注射打卡前的发热软提示——只提示、不阻断。
 *
 * 体温是异步查的，打开弹层到查完之间不渲染任何内容；查完发现不该提示（体温未达阈值 /
 * 无当日记录 / 药已删除）就**自动放行原打卡路径**，不能让用户对着一个「什么都没发生」的
 * 空弹层以为打卡失败了。
 */
@Composable
private fun FeverPromptDialog(
    vm: TodayViewModel,
    source: FeverGateSource,
    today: LocalDate,
    onRecord: () -> Unit,
    onCancel: () -> Unit,
) {
    var prompt by remember(source) { mutableStateOf<InjectionFeverPrompt?>(null) }
    LaunchedEffect(source) {
        val result = when (source) {
            is FeverGateSource.Today -> vm.injectionFeverPrompt(source.item.med, today)
            is FeverGateSource.Yesterday -> vm.injectionFeverPrompt(source.pending.medId, source.pending.date)
        }
        prompt = result
        if (result == null) onRecord()
    }
    val p = prompt ?: return
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.today_fever_gate_title)) },
        text = { Text(stringResource(R.string.today_fever_gate_body, p.temperatureText)) },
        confirmButton = {
            TextButton(onClick = onRecord) { Text(stringResource(R.string.today_fever_gate_record)) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

/**
 * v1.0.65 B12：极简模式横幅（发作期输入减负，退出入口就在横幅上）。
 *
 * v1.0.87（批次 12）：自己收 `profile`（横幅文案里的「自 … 起」只在被显示时才需要）。
 * 与快捷入口行共用同一份 `uiMode` 判据（由根部算好传进来）——各收一次 profile 会出现
 * 两份真相，也会让「横幅显示了、运动入口却没隐藏」这种半截状态成为可能。
 */
@Composable
private fun MinimalModeBanner(vm: TodayViewModel, visible: Boolean) {
    val profile by vm.profile.collectAsStateWithLifecycle()
    AlertBanner(
        tone = StatusTone.Warning,
        icon = Icons.Rounded.SelfImprovement,
        title = stringResource(R.string.minimal_mode_title) +
            (profile?.minimalSince?.take(10)?.let { " · " + stringResource(R.string.minimal_mode_since, it) } ?: ""),
        body = stringResource(R.string.minimal_mode_note),
        actionLabel = stringResource(R.string.minimal_exit),
        onAction = { vm.exitMinimalMode() },
        // 不可见时整块不占位（AnimatedVisibility 收起），与旧实现的 `if (isMinimal)` 等效
        visible = visible,
    )
}

/**
 * v1.3.14（P2-7）：**通知发不出来时的常驻横幅**。
 *
 * 旧实现只在冷启动那一刻请求一次 POST_NOTIFICATIONS（被拒后不再弹窗，也不再提），
 * 用户之后只能自己想起去系统设置——「提醒没响」的根因有一半在这里。
 * 现在今日页顶部按 [NotificationHelper.canPost]（33+ 权限 + 总开关同口径）常驻一条告警，
 * 回前台（ON_RESUME）重读状态；点按钮直接进本应用的通知设置页。
 */
@Composable
private fun NotificationOffBanner() {
    val context = LocalContext.current
    val settingsOpenFailed = stringResource(R.string.settings_open_failed)
    var canPost by remember { mutableStateOf(NotificationHelper.canPost(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) canPost = NotificationHelper.canPost(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    AlertBanner(
        tone = StatusTone.Warning,
        icon = Icons.Rounded.WarningAmber,
        title = stringResource(R.string.notification_off_banner_title),
        body = stringResource(R.string.notification_off_banner_body),
        actionLabel = stringResource(R.string.notification_off_banner_action),
        onAction = {
            if (!SystemSetupGuides.openNotificationSettings(context)) {
                GlobalMessages.post(settingsOpenFailed)
            }
        },
        visible = !canPost,
    )
}

/**
 * 未读告警横幅：有告警才显示。
 *
 * v1.0.87（批次 12）：自己收 `alerts`（只有这块渲染它；告警条数变化不该带动整屏重组）。
 */
@Composable
private fun TodayAlertsSection(vm: TodayViewModel, onOpenSymptom: () -> Unit) {
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    if (alerts.isEmpty()) return

    AlertBanner(
        tone = StatusTone.Danger,
        icon = Icons.Rounded.WarningAmber,
        title = stringResource(R.string.today_alerts_count, alerts.size),
        body = alerts.first().message,
        actionLabel = stringResource(R.string.common_view),
        onAction = onOpenSymptom,
    )
}

/**
 * 两枚快捷入口大按钮（≥56dp）。
 *
 * v1.0.87（批次 12）：自己收 `symptomRecorded` 与 `exerciseDone`——它们只渲染这两个按钮上的
 * 状态行；此前挂在根部，于是每次记一条症状都会把整张药品列表一起拖进重组。
 */
@Composable
private fun QuickEntryRow(
    vm: TodayViewModel,
    isMinimal: Boolean,
    onOpenSymptom: () -> Unit,
    onOpenExercise: () -> Unit,
) {
    val symptomRecorded by vm.symptomRecorded.collectAsStateWithLifecycle()
    val exerciseDone by vm.exerciseDone.collectAsStateWithLifecycle()

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        QuickEntryButton(
            icon = Icons.Rounded.MonitorHeart,
            title = stringResource(R.string.today_log_symptom),
            status = if (symptomRecorded) {
                stringResource(R.string.today_recorded)
            } else {
                stringResource(R.string.today_not_recorded)
            },
            done = symptomRecorded,
            modifier = Modifier.weight(1f),
            onClick = onOpenSymptom,
        )
        if (!isMinimal) {
            QuickEntryButton(
                icon = Icons.Rounded.FitnessCenter,
                title = stringResource(R.string.exercise_today_title),
                status = if (exerciseDone > 0) {
                    stringResource(R.string.today_exercise_done, exerciseDone)
                } else {
                    stringResource(R.string.exercise_by_stage)
                },
                done = exerciseDone > 0,
                modifier = Modifier.weight(1f),
                onClick = onOpenExercise,
            )
        }
    }
}

/**
 * v1.0.74：跨零点补记卡（昨天已到点却没记录的剂量）在列表里的**槽位**。
 *
 * v1.0.87（批次 12）：`yesterdayPending` 由卡片自己收（本函数是普通 `LazyListScope` 扩展，
 * 而 `collectAsStateWithLifecycle` / `remember` 都是 `@Composable` 函数——**只能在
 * `item { }` 的内容 composable 里调用**，不能在列表作用域上调用）。于是这条流变化时
 * 只重组那张卡，不牵动宿主列表的其它 item。
 * 「昨天」由**入参的今天**推导（[yesterdayIso]），不从 section 里再读一次系统时钟——
 * 那正是批次 9 修掉的「卡里按系统时钟的昨天算、标题按日期流的昨天显示」的缺口。
 */
private fun LazyListScope.yesterdayPendingSection(
    vm: TodayViewModel,
    todayDate: LocalDate,
    onGate: (FeverGateSource) -> Unit,
) {
    item { YesterdayPendingCard(vm = vm, todayDate = todayDate, onGate = onGate) }
}

/** 补记卡本体：自己收 `yesterdayPending`（本批下移的六条流之一），无待补时整块不渲染。 */
@Composable
private fun YesterdayPendingCard(
    vm: TodayViewModel,
    todayDate: LocalDate,
    onGate: (FeverGateSource) -> Unit,
) {
    val pending by vm.yesterdayPending.collectAsStateWithLifecycle()
    if (pending.isEmpty()) return

    SectionCard(
        title = stringResource(R.string.today_yesterday_pending_title, pending.size),
    ) {
        Text(
            stringResource(R.string.today_yesterday_pending_hint, yesterdayIso(todayDate)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        pending.forEach { p ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(p.medName, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.today_yesterday_pending_plan, p.slotTime),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = { onGate(FeverGateSource.Yesterday(p)) },
                    modifier = Modifier.height(Size.touchMin),
                ) {
                    Text(stringResource(R.string.today_yesterday_pending_mark))
                }
            }
        }
    }
}

/**
 * 药品卡片上的五个动作（打卡 / 跳过 / 顺延 / 按需已用 / 漏服指引）。
 *
 * v1.0.87（批次 12）：收成一个参数对象，让 [medCardItems] 的形参停在 5 个——
 * 摊平就是 9 个，直接越过 detekt 的 `LongParameterList`（阈值 8）。这五个回调的共同点是
 * 「都从卡片上来、都只改根级那四个 target 之一」，与列表数据无关。
 */
private data class MedCardCallbacks(
    val onCheckIn: (TodayItem) -> Unit,
    val onSkip: (TodayItem) -> Unit,
    val onPostpone: (TodayItem) -> Unit,
    val onPrnTaken: (TodayItem) -> Unit,
    val onMissedGuide: (TodayItem) -> Unit,
)

/**
 * 药品列表在宿主 `LazyColumn` 里的**槽位登记**（空态卡或一列 [MedCheckCard]）。
 *
 * v1.0.87（批次 12）：普通 `LazyListScope` 扩展（**不能**带 `@Composable`）；它只登记 item
 * 与回调，四个弹层的状态留在根级（由调用方经 [MedCardCallbacks] 传入）。
 * 卡片必须作为宿主列表的 item 发出去，虚拟化与 `key` 都由宿主统一管理。
 */
private fun LazyListScope.medCardItems(
    vm: TodayViewModel,
    items: List<TodayItem>,
    todayDate: LocalDate,
    profileMissing: Boolean,
    onMedListNeeded: () -> Unit,
    onOpenMeds: () -> Unit,
    callbacks: MedCardCallbacks,
) {
    if (items.isEmpty()) {
        item {
            // v1.2.19：只有空态卡需要「在用药品数」，收在这里而不是根部——药单变化就只重组这一张卡。
            val activeMedCount by vm.activeMedCount.collectAsStateWithLifecycle()
            MedsEmptyCard(
                kind = TodayMedsEmpty.kindOf(profileMissing = profileMissing, activeMedCount = activeMedCount),
                onMedListNeeded = onMedListNeeded,
                onOpenMeds = onOpenMeds,
            )
        }
        return
    }
    items(items, key = { it.med.id to it.slotKey }) { item ->
        MedCheckCard(
            item = item,
            today = todayDate,
            onCheckIn = { callbacks.onCheckIn(item) },
            onSkip = { callbacks.onSkip(item) },
            onPostpone = { callbacks.onPostpone(item) },
            onPrnTaken = { callbacks.onPrnTaken(item) },
            onMissedGuide = { callbacks.onMissedGuide(item) },
        )
    }
}

/**
 * 药品列表的空态卡。
 *
 * v1.0.87（批次 12）抽成独立函数：让 [todayMedsSection] 同时容纳四个弹层的状态而不超
 * detekt 的 `LongMethod` 阈值，并把「空态文案随是否有档案分叉」这条口径收在一处。
 *
 * v1.2.19：空态从两态扩成三态（判据见 [TodayMedsEmpty.kindOf]）。旧实现把「今天不排药」
 * 也说成「当前没有在用药品」，与药单页自相矛盾——真机走查（2026-11-18，依那西普 BIW 的周三）
 * 复现。三态的文案 / 跳转出口都不同：
 *  · 缺档案 → 引导建档（旧文案 `today_build_then_add_note`）；
 *  · 无在用药品 → 引导添加（旧文案 `med_add_hint_today` + 「添加药品」）；
 *  · 有药但今天不排 → 明确「今天不用吃」，出口改成「查看用药方案」，不再劝加药。
 */
@Composable
private fun MedsEmptyCard(
    kind: TodayMedsEmpty.Kind,
    onMedListNeeded: () -> Unit,
    onOpenMeds: () -> Unit,
) {
    val nothingToday = kind == TodayMedsEmpty.Kind.NOTHING_SCHEDULED_TODAY
    SectionCard(title = stringResource(R.string.today_meds_section)) {
        EmptyState(
            icon = Icons.Rounded.Medication,
            title = stringResource(
                if (nothingToday) R.string.med_empty_nothing_today else R.string.med_empty_hint,
            ),
            body = when (kind) {
                TodayMedsEmpty.Kind.PROFILE_MISSING -> stringResource(R.string.today_build_then_add_note)
                TodayMedsEmpty.Kind.NO_ACTIVE_MEDS -> stringResource(R.string.med_add_hint_today)
                TodayMedsEmpty.Kind.NOTHING_SCHEDULED_TODAY -> stringResource(R.string.med_empty_nothing_today_body)
            },
            actionLabel = stringResource(
                if (nothingToday) R.string.med_view_regimen else R.string.med_add_medication,
            ),
            onAction = if (nothingToday) onOpenMeds else onMedListNeeded,
        )
    }
}

/**
 * 首页补剂卡（v1.2.9）。
 *
 * 背景——维护者原话（m02219）：「设置了补剂用药提示时间，但是在首页总是看不到，需要到营养与
 * 骨健康中打卡 / 之前的方案只是提供了提醒时刻」。改动前补剂只有两个出口：到点弹通知、
 * 以及「健康 → 营养与骨健康」里的档案卡；首页整屏只有一个字都不提补剂，用户设了提醒时刻
 * 却在首页找不到打卡处，自然会以为没生效。
 *
 * 口径与营养页**逐字共用**，不另写一套：
 *  · 今日状态判据 = [SupplementLogStatus.loggedForSlot]（v1.3.6 起按槽位；同一天同一槽多行取
 *    `recordedAt` 最大者，整日行兜底），格子划分 = [SupplementTodayPlan.slots]；
 *  · 状态文案 / 色调 = [SupplementLogStatus.labelRes] / [SupplementLogStatus.tone]；
 *  · 打卡写入 = `HealthRepository.checkInSupplement`，并按槽位重排提醒（见 `TodayViewModel`）。
 *
 * 自收两条流（`supplements` / `supplementLogsToday`），与首页其余卡片同构：根部不再多收一次，
 * 打卡引起的重组就只落在本卡内部。
 *
 * 空档处理：没有在用补剂时**整卡不渲染**（`return`）。营养页的空态是「这里可以记补剂」的引导，
 * 而首页是每日打卡主场——对不吃补剂的人挂一张永远空的引导卡，是往每天的必经之路上塞噪音。
 */
@Composable
private fun TodaySupplementCard(vm: TodayViewModel, todayDate: LocalDate, onOpenWellness: () -> Unit) {
    val supplements by vm.supplements.collectAsStateWithLifecycle()
    val logs by vm.supplementLogsToday.collectAsStateWithLifecycle()
    if (supplements.isEmpty()) return

    SectionCard(
        title = stringResource(R.string.today_supplement_section),
        subtitle = stringResource(R.string.today_supplement_count, supplements.size),
        action = {
            // 增删改都在营养页的补剂档案里，首页只给打卡与一个「管理」出口
            TextButton(onClick = onOpenWellness) {
                Text(stringResource(R.string.today_supplement_manage))
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            supplements.forEach { sup ->
                TodaySupplementRow(
                    name = sup.name,
                    dose = sup.dose,
                    times = SupplementReminderScheduler.parseTimes(sup.times),
                    slots = SupplementTodayPlan.slots(sup, todayDate, logs),
                    actions = SupplementCheckInActions(
                        onCheckIn = { slotKey -> vm.checkInSupplement(sup, AdherenceCalc.DONE, slotKey) },
                        onPartial = { slotKey -> vm.checkInSupplement(sup, AdherenceCalc.PARTIAL, slotKey) },
                        onSkip = { slotKey -> vm.checkInSupplement(sup, AdherenceCalc.SKIPPED, slotKey) },
                        onUndo = { slotKey -> vm.undoSupplementCheckIn(sup, slotKey) },
                    ),
                )
            }
        }
    }
}

/**
 * 首页补剂行的三个打卡动作。
 *
 * 与营养页的 `SupplementRowActions` 同构：**回调收进一个 data class**，让
 * `TodaySupplementRow` 的参数个数留在 detekt 的 `LongParameterList` 阈值（8）以内。
 * v1.3.6 起每个回调带一个 `slotKey`（`null` = 整日格）：点的是哪一格的按钮，就记哪一格的账。
 */
private data class SupplementCheckInActions(
    val onCheckIn: (String?) -> Unit,
    val onPartial: (String?) -> Unit,
    val onSkip: (String?) -> Unit,
    val onUndo: (String?) -> Unit,
)

/**
 * 补剂卡里的一行：名称 + 剂量 + 提醒时刻 + 按排期拆出的每一格（状态 / 打卡按钮）。
 *
 * 时刻文案直接显示 [SupplementReminderScheduler.parseTimes] 的结果（JSON 数组口径，与提醒
 * 排程同一份解析）——用户设的提醒时刻必须在首页看得见，否则「设了没反应」的困惑依旧存在。
 * 排期里有时刻时，副标题只留剂量，时刻写在每一格的标签上（v1.3.6：两格各有各的时刻）；
 * 未设时刻 / 按需 / 今天不排时退回整日格，副标题显式显示「不提醒」而不是留空。
 *
 * v1.2.11：未记录时给出 **三个** 入口（跳过 / 部分 / 已服），补齐数据层早已支持的 `partial` 态；
 * 三个按钮走 FlowRow 独占名称下方一行，避免把名称列压成零宽。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodaySupplementRow(
    name: String,
    dose: String,
    times: List<String>,
    slots: List<SupplementTodaySlot>,
    actions: SupplementCheckInActions,
) {
    val timed = slots.any { it.time != null }
    // v1.2.11：根改成 Column，把「名称行」与「动作行」分开。原因是补剂打卡补齐了三态
    // （已服 / 部分 / 跳过），三个按钮挤在名称右侧的 Row 里会把名称列压成零宽——这与
    // 营养页 `SupplementCardRow` 早已踩过的是同一个坑（见其 KDoc 的宽度推算）。
    Column(Modifier.fillMaxWidth().heightIn(min = Size.touchComfort)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = name, style = MaterialTheme.typography.bodyLarge)
                if (timed) {
                    if (dose.isNotBlank()) {
                        Text(
                            text = dose,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(
                        text = supplementSubtitle(dose = dose, times = times),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // v1.3.6：一槽一格，各打各的（08:00 那一格记下/跳过不会连带 20:00）。
        slots.forEach { slot ->
            TodaySupplementSlotRow(slot = slot, actions = actions)
        }
    }
}

/**
 * v1.3.6：补剂行里的一格——一个槽位（或整日兜底格）的状态 / 三个动作。
 *
 * 格子由 [SupplementTodayPlan.slots] 按 `ScheduleCalc.slotsFor` 划出：带时刻的槽位在动作行
 * 前显示计划时刻；整日格（不提醒 / 按需 / 今天不排）没有时刻标签，与旧版单行一致。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TodaySupplementSlotRow(slot: SupplementTodaySlot, actions: SupplementCheckInActions) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().heightIn(min = Size.touchComfort),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.Center,
    ) {
        if (slot.time != null) {
            Text(
                text = slot.time,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = Spacing.xs),
            )
        }
        val status = slot.status
        if (status == null) {
            // FlowRow 而不是 Row：窄屏 / 大字号下三个按钮整体折行，而不是把末尾那个挤出屏幕。
            // 文案复用 `med_history_status_partial`（「部分」），与药品历史、补剂详情弹层同源。
            TextButton(onClick = { actions.onSkip(slot.slotKey) }) {
                Text(stringResource(R.string.today_supplement_skip))
            }
            TextButton(onClick = { actions.onPartial(slot.slotKey) }) {
                Text(stringResource(R.string.med_history_status_partial))
            }
            Button(onClick = { actions.onCheckIn(slot.slotKey) }) {
                Text(stringResource(R.string.today_supplement_check_in))
            }
        } else {
            StatusChip(
                text = stringResource(SupplementLogStatus.labelRes(status)),
                tone = SupplementLogStatus.tone(status),
            )
            TextButton(onClick = { actions.onUndo(slot.slotKey) }) {
                Text(stringResource(R.string.today_supplement_undo))
            }
        }
    }
}

/**
 * 行的副标题：`剂量 · 提醒时刻`。
 *
 * 时刻为空时显式给 `today_supplement_no_reminder`（「不提醒」），**不留空**——本卡的存在理由就是
 * 让用户看见自己设的提醒时刻；如果没设与设了都显示成一片空白，用户仍然分不清「我设的没生效」
 * 和「我根本还没设」。剂量为空是正常情形(自由文本可不填)，此时就只剩时刻。
 */
@Composable
private fun supplementSubtitle(dose: String, times: List<String>): String {
    val timeText = if (times.isEmpty()) {
        stringResource(R.string.today_supplement_no_reminder)
    } else {
        times.joinToString(" / ")
    }
    return listOf(dose, timeText).filter { it.isNotBlank() }.joinToString(" · ")
}

/**
 * v1.0.65 B12：连续 3 天无核心记录 → 问原因；身体不适 / 住院 → 极简模式。
 *
 * v1.0.87（批次 12）：自己收 `minimalPrompt`，但**语句留在根部**——它不是某个分区的渲染内容，
 * 而是整页级的一次性事件（不渲染任何卡片，却必须在整页存活期间随时可弹）。前提判定
 * （已建档 / 非极简态 / 今天没问过 / 近 3 天症状记录缺失）全在 `TodayViewModel.minimalPrompt`
 * 里，本函数只负责呈现与回写答案。
 */
@Composable
private fun MinimalPromptDialog(vm: TodayViewModel) {
    val minimalPrompt by vm.minimalPrompt.collectAsStateWithLifecycle()
    if (!minimalPrompt) return

    AlertDialog(
        onDismissRequest = { /* 必须选一项：不给点外部关闭，避免留下"未回答"状态 */ },
        title = { Text(stringResource(R.string.minimal_prompt_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    stringResource(R.string.minimal_prompt_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                MinimalMode.REASONS.forEach { reason ->
                    TextButton(
                        onClick = { vm.answerMinimalPrompt(reason) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(minimalReasonLabel(reason)),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
        confirmButton = {},
    )
}

/** B12：询问原因 → 文案资源。 */
private fun minimalReasonLabel(reason: String) = when (reason) {
    MinimalMode.REASON_ILLNESS -> R.string.minimal_reason_illness
    MinimalMode.REASON_HOSPITAL -> R.string.minimal_reason_hospital
    else -> R.string.minimal_reason_other
}

/**
 * 「昨日待补」卡上显示的日期 = 今天 − 1 天。
 *
 * v1.0.84（批次 9）：必须是**入参「今天」的纯函数**。原实现在组合期直接
 * `remember { LocalDate.now().minusDays(1) }`——既绕开了 VM 的日期流（跨零点不重算，
 * 标题比卡里重算过的剂量早一天），又多出一份「读系统时钟」的真相。抽成纯函数后
 * 该口径可被单测锁住（`ui/today` 的单测）。
 */
internal fun yesterdayIso(today: LocalDate): String = today.minusDays(1).toString()

/** 今日页主角：一眼看清"今天还剩什么"。 */
@Composable
private fun HeroHeader(
    dateText: String,
    who: String,
    pendingCount: Int,
    scheduledCount: Int,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Size.heroMinHeight)
                .padding(Spacing.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    dateText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    when {
                        scheduledCount == 0 -> stringResource(R.string.today_no_med_plan)
                        pendingCount == 0 -> stringResource(R.string.today_all_done)
                        else -> stringResource(R.string.today_pending_meds, pendingCount)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    who,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (scheduledCount > 0) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                ) {
                    Text(
                        "$pendingCount",
                        style = DataLarge,
                        color = if (pendingCount == 0) {
                            Clinical.colors.success
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                    Text(
                        stringResource(R.string.common_pending_record),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** 快捷入口：≥56dp 的整块按钮，图标 + 标题 + 状态。 */
@Composable
private fun QuickEntryButton(
    icon: ImageVector,
    title: String,
    status: String,
    done: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val container = if (done) Clinical.colors.successContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (done) Clinical.colors.onSuccessContainer else MaterialTheme.colorScheme.onSecondaryContainer
    val accent = if (done) Clinical.colors.success else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(
        modifier = modifier.heightIn(min = Size.touchComfort),
        shape = MaterialTheme.shapes.medium,
        color = container,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(Size.iconMd), tint = accent)
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = content)
                Text(status, style = MaterialTheme.typography.labelSmall, color = content)
            }
        }
    }
}

/** 四态严格区分：待服 / 已服 / 已跳过 / 漏服。原实现把"已服"与"跳过"映射到同一个 surfaceVariant。 */
private data class MedStatus(
    val chip: String,
    val tone: StatusTone,
    val icon: ImageVector,
    val detail: String,
    val actionable: Boolean,
)

@Composable
private fun medStatusOf(item: TodayItem, missed: Boolean): MedStatus = when {
    item.done -> MedStatus(
        chip = stringResource(R.string.med_status_taken_short),
        tone = StatusTone.Success,
        icon = Icons.Rounded.CheckCircle,
        // v1.0.50：时刻必须解析后再格式化。原实现取 `takenAt.takeLast(5)`，
        // 而 takenAt 带小数秒时串长会浮动（见 ScheduleCalc.hhmm），
        // 于是「已服 22:31」被显示成「已服 19981」这类小数秒数字。
        // 解析不出时刻时不留下悬空的「已服 」前缀。
        detail = listOfNotNull(
            ScheduleCalc.hhmm(item.log?.takenAt)?.let { stringResource(R.string.med_taken_prefix) + it },
            if (item.isLate) stringResource(R.string.med_late_note) else null,
        ).joinToString(""),
        actionable = false,
    )
    item.skipped -> MedStatus(
        chip = stringResource(R.string.med_status_skipped),
        tone = StatusTone.Neutral,
        icon = Icons.Rounded.RemoveCircleOutline,
        detail = stringResource(R.string.backup_skipped_prefix) + skipReasonText(item),
        actionable = false,
    )
    // v1.2.9（审查答复裁决项 2 = A）：**部分完成**独立成一态，不再掉进 `missed` 分支。
    // 此前没有 partial 分支，用户记了「部分完成」看到的是红色「漏服」+ 漏服处理指引，
    // 而补记卡与提醒链都已按「已结算」处理——同一剂药三个结论。
    // 文案与历史流水（`MedsScreen` 的 `med_history_status_partial`）同源，避免两种说法。
    item.partial -> MedStatus(
        chip = stringResource(R.string.med_status_partial_short),
        tone = StatusTone.Warning,
        icon = Icons.Rounded.HourglassBottom,
        detail = stringResource(R.string.med_partial_detail) + skipReasonText(item),
        actionable = false,
    )
    missed -> MedStatus(
        chip = stringResource(R.string.med_status_missed),
        tone = StatusTone.Danger,
        icon = Icons.Rounded.ErrorOutline,
        detail = stringResource(R.string.today_plan_no_log, item.slotTime ?: ""),
        actionable = true,
    )
    else -> MedStatus(
        chip = stringResource(R.string.med_status_pending),
        tone = StatusTone.Info,
        icon = Icons.Rounded.Schedule,
        detail = stringResource(R.string.ui_today_plan_prefix, item.slotTime ?: stringResource(R.string.med_prn_short)),
        actionable = true,
    )
}

/**
 * v1.2.9（裁决项 2 = A）：跳过 / 部分完成两种状态都要显示同一个「原因」尾巴
 * （已服不留原因、部分·跳过必填原因——见 `MedicationRepository` 的修正不变量），
 * 原先把同一段 `SkipReason` 解析在 `medStatusOf` 里抄了两遍，多一个分支就顶破
 * detekt 的 `CyclomaticComplexMethod` 阈值，抽成一个私有 @Composable。
 *
 * 认不出枚举名时**回退显示原始存库值**（存库键稳定性约定：改了枚举 key 也不能让老记录消失）。
 */
@Composable
private fun skipReasonText(item: TodayItem): String =
    SkipReason.entries.firstOrNull { it.name.equals(item.log?.reason, true) }
        ?.let { stringResource(it.labelRes) }
        ?: item.log?.reason ?: ""

private fun isMissed(item: TodayItem, today: LocalDate): Boolean {
    // v1.2.9（裁决项 2 = A）：`partial` 已结算，不是漏服。
    // 此前 `TodayItem` 只有 done / skipped，partial 的剂量会走到下面变成「未记录」，
    // 再被 missed 分支渲染成红色「漏服」+ 漏服处理指引 ——
    // 而补记卡与提醒链（ReminderReceiver，已同批改）都按已结算处理，三个子系统三个结论。
    // 三个状态的合并判据收在 `TodayItem.isSettled` 一处（此前这里写四个条件，
    // 触发 detekt `ComplexCondition`，且每加一态都要改多处）。
    if (item.isPrn || item.isSettled) return false
    val t = item.slotTime ?: return false
    // v1.1.1（MEDIUM-4）：判据从「今天 == 系统日期 且 现在时刻 > 计划时刻」改为
    // **「槽位所属日 + 计划时刻」这个瞬间已经过去**——日期只来自入参（VM 的 DateProvider 日期流），
    // `LocalDateTime.now()` 只回答"此刻是几点"。
    //
    // 删掉的那句 `if (today != LocalDate.now()) return false` 是**第二个日期源**（组合期读系统时钟）：
    // 它与 VM 的日期流在跨零点 / 深睡不触发广播的窗口里会不一致，后果不是"更安全"，而是
    // **漏服标记被静默抑制**——页面显示的是 X 日的卡片，却不给 X 日到点未服的剂次标「漏服」。
    // 改成整时刻比较后，即使 VM 的日期落后一天，判据也仍然正确（昨天 08:00 的槽位当然已经过去）。
    //
    // 残余（明说）：`LocalDateTime.now()` 仍是组合期的时钟读数——「到点没到点」需要一个"此刻"，
    // 而当前没有任何分钟级的可观察时钟（DateProvider 只广播**日期**变化）。页面停留在前台
    // 且没有任何重组时，标记不会自己出现；这是既有行为，不在本批次范围内。
    val slot = runCatching { LocalTime.parse(t) }.getOrNull() ?: return false
    return LocalDateTime.now().isAfter(LocalDateTime.of(today, slot))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedCheckCard(
    item: TodayItem,
    today: LocalDate,
    onCheckIn: () -> Unit,
    onSkip: () -> Unit,
    onPostpone: () -> Unit,
    onPrnTaken: () -> Unit,
    onMissedGuide: () -> Unit,
) {
    val med: Medication = item.med
    val missed = isMissed(item, today)
    val st = medStatusOf(item, missed)

    val container = when {
        item.done -> Clinical.colors.successContainer
        // v1.3.16（P1-10）：最高档底 + onSurfaceVariant 只有 4.46:1；降一档到 High，留出 AA 余量。
        item.skipped -> MaterialTheme.colorScheme.surfaceContainerHigh
        missed -> Clinical.colors.dangerContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val onContainer = when {
        item.done -> Clinical.colors.onSuccessContainer
        item.skipped -> MaterialTheme.colorScheme.onSurfaceVariant
        missed -> Clinical.colors.onDangerContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    // v1.3.16（P1-9）：恒宽 52dp 的时间轨在 2.0× 字号下装不下「07:30 + 早餐后」。
    // 随字号放宽上限（最多 2×），正文列仍是 weight(1f)，窄屏不会溢出。
    val railWidth = Size.doseRailWidth * LocalDensity.current.fontScale.coerceIn(1f, 2f)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = container,
        // 待服：白卡 + primary 描边（唯一需要描边的状态）
        border = if (item.done || item.skipped || missed) null
        else BorderStroke(Size.divider, MaterialTheme.colorScheme.primary),
    ) {
        Column(
            Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            // ── UI 2.0 批次 D「换图」：DoseCard 时间轨（设计稿 §5.4）──────────────
            // 左侧「时间轨」= 计划时刻恒宽 52dp 右对齐（tnum）+ 脊柱线 + 状态点
            // （绿=已服 / 蓝=待服 / 红=漏服）。扫一眼就能定位「今天吃到哪了」。
            //
            // 有意保留的偏差：设计稿 demo 是「一张面板里多行」，这里仍是**一行一张卡**。
            // 每剂自己的 Surface 底色已经承载了状态语义，合成一张大面板反而要把状态色
            // 挪进行内，卡片之间也失去「各自可点」的边界。
            //
            // 脊柱 = `Modifier.height(IntrinsicSize.Min)` + `fillMaxHeight`，与
            // `ui/components/Status.kt` 里 AlertBanner 左侧 4dp 色条是同一套机制（全仓库
            // 唯一的先例）。**不引入 `Modifier.shadow`**——v1.1.6 的横带教训。
            //
            // ⚠️ 这一行里**不放 FlowRow**：FlowRow 的固有尺寸（intrinsic）在
            // foundation 1.7.3 上不参与 `minIntrinsicHeight`，会让本行量出 0 高、整张卡
            // 被 Surface 裁掉。chip 一律放到轨道下面，整宽铺开。
            Row(
                Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                // 时间轨：计划时刻 + 服法提示。PRN 没有计划时刻，用「按需」占位。
                Column(
                    Modifier.widthIn(min = Size.doseRailWidth, max = railWidth),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
                ) {
                    Text(
                        item.slotTime ?: stringResource(R.string.med_prn_short),
                        style = TimeRail,
                        color = onContainer,
                        textAlign = TextAlign.End,
                    )
                    Text(
                        railHint(med),
                        style = MaterialTheme.typography.labelSmall,
                        // v1.3.16（P1-10）：0.72 alpha 在浅/深色都跌破 4.5:1，医疗服法提示用全不透明前景。
                        color = onContainer,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // 脊柱线 + 状态点。点的颜色走 `st.tone.accent()`（Success→绿 / Info→品牌蓝 /
                // Danger→红 / Warning→琥珀 / Neutral→ink-2），与 StatusChip 共用同一套
                // 语义解析，**不另造颜色**（设计稿红线：医学警示语义只靠三色）。
                // 点宽 8dp > 脊柱 2dp，左右各溢出 3dp——Box 默认不裁剪子项，正好形成
                // 设计稿里「圆点骑在脊柱上」的观感。
                Box(
                    Modifier
                        .fillMaxHeight()
                        .width(Size.doseSpineWidth)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Box(
                        Modifier
                            .offset(y = Spacing.xs)
                            .align(Alignment.TopCenter)
                            .size(Size.doseDot)
                            .background(st.tone.accent(), CircleShape),
                    )
                }

                // 正文列：药名 + 状态文字 + 动作。状态「图标」这一环由脊柱上的点承担。
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        "${med.name} ${med.dose}",
                        style = MaterialTheme.typography.titleMedium,
                        color = onContainer,
                        textDecoration = if (item.skipped) TextDecoration.LineThrough else null,
                    )

                    // 文字一环（三重编码：色 + 图标 + 文字）
                    Text(st.detail, style = MaterialTheme.typography.bodySmall, color = onContainer)

                    // v10（C7）：漏服时给出通用处理指引入口（口服补服规则 / 注射窗口分级）
                    if (missed) {
                        TextButton(
                            onClick = onMissedGuide,
                            modifier = Modifier.heightIn(min = Size.touchMin),
                            colors = ButtonDefaults.textButtonColors(contentColor = onContainer),
                        ) { Text(stringResource(R.string.missed_dose_title)) }
                    }

                    if (item.isPrn) {
                        // v1.2.10（维护者指令）：按需药常驻首页、每天只记一次。
                        // 记过之后把「不设提醒」的说明换成「今天已记录，明天可再记」——
                        // 否则卡片显示「已服 21:03」却仍写着「记录实际使用即可」，用户不知道还能不能再点。
                        Text(
                            stringResource(if (item.done) R.string.med_prn_done_note else R.string.med_prn_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!item.done) {
                            Button(onClick = onPrnTaken, modifier = Modifier.heightIn(min = Size.touchMin)) {
                                Text(stringResource(R.string.med_record_prn_use))
                            }
                        }
                    }
                }
            }

            // v1.2.15（外部审查 §U-2）：动作按钮从正文列里搬到这里。
            // 两个原因：
            //   1. 原来三个按钮挤在一个 `Row` 里，320dp 屏 + 2× 字号时总宽超过正文列，
            //      最右边那个被挤出屏幕（或前面两个被压到文字截断）。这是本卡唯一的
            //      可执行操作，不能有任何一个跑到屏幕外 —— 改 `FlowRow` 放不下就折行。
            //   2. `FlowRow` **不能**待在下面那个 `Row(Modifier.height(IntrinsicSize.Min))`
            //      里（见 `:1046` 的教训：foundation 1.7.3 下 FlowRow 不参与
            //      `minIntrinsicHeight`，会让整行量出 0 高、卡片被裁掉）。所以它只能像
            //      chip 行一样待在外层，靠 Spacer 缩进对齐正文列。
            if (st.actionable && !item.isPrn) {
                Row {
                    Spacer(Modifier.width(railWidth + Size.doseSpineWidth + Spacing.md * 2))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Button(onClick = onCheckIn, modifier = Modifier.heightIn(min = Size.touchMin)) {
                            Text(stringResource(R.string.med_take_action))
                        }
                        OutlinedButton(onClick = onSkip, modifier = Modifier.heightIn(min = Size.touchMin)) {
                            Text(stringResource(R.string.med_skip))
                        }
                        if (med.route == "injection") {
                            OutlinedButton(onClick = onPostpone, modifier = Modifier.heightIn(min = Size.touchMin)) {
                                Text(stringResource(R.string.med_postpone))
                            }
                        }
                    }
                }
            }

            // 状态 / 储存 chip：时段与服法已经被时间轨接管，这里只留状态与储存，
            // 并与正文列左对齐（缩进 = 轨道宽 + 脊柱宽 + 两段 md 间距）。
            Row {
                Spacer(Modifier.width(railWidth + Size.doseSpineWidth + Spacing.md * 2))
                FlowRow(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    StatusChip(st.chip, st.tone, st.icon)
                    med.storage?.let { StatusChip(it, StatusTone.Warning, Icons.Rounded.AcUnit) }
                }
            }
        }
    }
}

/**
 * 时间轨下面那行提示（设计稿 §5.4 的 `.rail span`）。
 *
 * 注射写「注射」，口服写服法——原来这两条是独立的 chip，批次 D 把它们收进轨道：
 * 同一件事（这一剂怎么吃/打）只在一处编码，chip 行只留状态与储存。
 */
@Composable
private fun railHint(med: Medication): String = when {
    med.route == "injection" -> stringResource(R.string.med_route_injection)
    med.takeWithFood == "empty_stomach" -> stringResource(R.string.med_fasting)
    med.takeWithFood == "with_food" -> stringResource(R.string.med_with_meal)
    else -> stringResource(R.string.common_any)
}

@Composable
private fun SkipDialog(
    medName: String,
    onConfirm: (reason: String, note: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var reason by rememberSaveable { mutableStateOf(SkipReason.OTHER) }
    var note by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.med_skip_title, medName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.med_skip_reason_note), style = MaterialTheme.typography.bodySmall)
                SkipReason.entries.forEach { r ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = Size.touchMin)
                            // v1.3.16（P1-12）：高风险停药原因必须整行可点、读屏只报一个合并焦点。
                            .selectable(
                                selected = reason == r,
                                role = Role.RadioButton,
                                onClick = { reason = r },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = reason == r, onClick = null)
                        Text(stringResource(r.labelRes))
                    }
                }
                if (reason == SkipReason.OTHER) {
                    AshkbTextField(
                        value = note, onValueChange = { note = it },
                        label = { Text(stringResource(R.string.common_extra_notes)) }, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(reason.name, note.ifBlank { null }) }) { Text(stringResource(R.string.med_record_skip)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InjSiteDialog(
    medName: String,
    lastSite: String?,
    onConfirm: (site: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sites = InjSite.entries.map { it.key to stringResource(it.labelRes) }
    var site by rememberSaveable { mutableStateOf(sites.firstOrNull { it.first != lastSite }?.first ?: "thigh_l") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.med_injection_title, medName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                if (lastSite != null) {
                    // v1.0.49：部位映射收拢到 InjSite（此前本页私有），展示中文而非存库键
                    val lastLabel = InjSite.fromKey(lastSite)?.let { stringResource(it.labelRes) } ?: lastSite
                    Text(stringResource(R.string.med_last_site_note, lastLabel), style = MaterialTheme.typography.bodySmall)
                }
                Text(stringResource(R.string.med_inj_site_prompt), style = MaterialTheme.typography.bodyMedium)
                // FlowRow：6 个 chip 一行放不下会自动换行（旧 Row 会把后面的选项截在屏幕外）
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    sites.forEach { (key, label) ->
                        FilterChip(
                            selected = site == key,
                            onClick = { site = key },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(site) }) { Text(stringResource(R.string.med_complete_injection)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/** R17 注射顺延：锚点移至新日期，周期从新日期起算；实际注射时才写日志 */
@Composable
private fun PostponeDialog(
    medName: String,
    cycleDays: Int?,
    /** v1.1.1（MEDIUM-4）：由调用方传入的「今天」（VM 的日期流），不再自己读系统时钟。 */
    today: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var offset by rememberSaveable { mutableIntStateOf(1) }
    var custom by rememberSaveable { mutableStateOf("") }
    val customDate = runCatching { LocalDate.parse(custom.trim()) }.getOrNull()
    val target = customDate ?: today.plusDays(offset.toLong())
    val fmt = rememberDateFormatter()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.med_postpone_title, medName)) },
        text = {
            Column {
                Text(
                    buildString {
                        append(stringResource(R.string.med_postpone_anchor_note))
                        if (cycleDays != null) append(stringResource(R.string.med_cycle_note, cycleDays))
                        append(stringResource(R.string.med_postpone_reschedule_note))
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3).forEach { d ->
                        FilterChip(
                            selected = custom.isBlank() && offset == d,
                            onClick = { offset = d; custom = "" },
                            label = { Text(stringResource(R.string.med_plus_days, d)) },
                        )
                    }
                }
                AshkbTextField(
                    value = custom,
                    onValueChange = { custom = it },
                    label = { Text(stringResource(R.string.med_postpone_manual_date)) },
                    modifier = Modifier.fillMaxWidth(),
                    isError = custom.isNotBlank() && customDate == null,
                    supportingText = if (custom.isNotBlank() && customDate == null) {
                        { Text(stringResource(R.string.common_date_format_hint)) }
                    } else null,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.ui_today_target_injection_date, target.format(fmt)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.med_postpone_infection_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(target) },
                enabled = custom.isBlank() || customDate != null,
            ) { Text(stringResource(R.string.med_postpone_to_date)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/**
 * v10（C7）：漏服 / 延迟处理指引。
 *
 * 规划要求「口服按通用补服规则、注射按窗口期内补注 / 超窗联系医师分级」。
 * 文案由纯函数 `domain/MissedDose` 生成（可单测），这里只负责呈现——
 * 医疗边界：不给出个体化剂量决策，始终提示以说明书与主治医师医嘱为准。
 */
@Composable
private fun MissedDoseDialog(item: TodayItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val late = MissedDose.minutesLate(item.slotTime, LocalDateTime.now())
    // v1.3.3（审查 A3 / D5）：补注窗口可配置（默认 48 小时），设置页改 prefs 后即时生效
    val windowHours = remember { ReminderConfigRepository(context).missedInjectionWindowHours() }
    val guide = remember(item, late, windowHours) {
        MissedDose.guidanceFor(item.med, late, item.isPrn, injectionWindowHours = windowHours)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.missed_dose_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (guide == null) {
                    // 理论上入口只在漏服态出现；兜底给通用提示而不是空白弹窗
                    DisclaimerNote(detailRes = R.string.missed_dose_disclaimer)
                } else {
                    Text(
                        stringResource(
                            R.string.missed_dose_late,
                            if (late < 60) stringResource(R.string.dom_duration_minutes, late)
                            else stringResource(R.string.dom_duration_hours, String.format(Locale.US, "%.1f", late / 60.0)),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(guide.headlineRes),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (guide.contactDoctor) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                    )
                    if (guide.contactDoctor) {
                        StatusChip(
                            stringResource(R.string.missed_dose_contact_doctor),
                            StatusTone.Danger,
                            Icons.Rounded.ErrorOutline,
                        )
                    }
                    guide.steps.forEach { s ->
                        Text(
                            "· " + resTextOf(s),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    HorizontalDivider(Modifier.padding(vertical = Spacing.xs))
                    DisclaimerNote(detailRes = R.string.missed_dose_disclaimer)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) } },
    )
}

/**
 * v1.2.6（i18n）：domain 层的 [ResText] 只给「资源 id + 参数」，语言在 UI 层落地。
 * 本工程的片段最多 3 个参数，故显式展开（`*args.toTypedArray()` 会触发 detekt SpreadOperator）。
 */
@Composable
private fun resTextOf(r: ResText): String = when (r.args.size) {
    0 -> stringResource(r.res)
    1 -> stringResource(r.res, r.args[0])
    2 -> stringResource(r.res, r.args[0], r.args[1])
    else -> stringResource(r.res, r.args[0], r.args[1], r.args[2])
}
