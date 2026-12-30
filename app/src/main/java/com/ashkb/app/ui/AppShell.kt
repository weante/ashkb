package com.ashkb.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Emergency
import androidx.compose.material.icons.rounded.MedicalInformation
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import java.util.Locale

import com.ashkb.app.CrashLogger
import com.ashkb.app.R
import com.ashkb.app.data.entity.Vitals
import com.ashkb.app.data.entity.WeightLog
import com.ashkb.app.data.repo.DisclaimerStore
import com.ashkb.app.domain.ClinicalThresholds
import com.ashkb.app.ui.backup.BackupScreen
import com.ashkb.app.ui.backup.BackupViewModel
import com.ashkb.app.ui.checkup.CheckupScreen
import com.ashkb.app.ui.checkup.CheckupViewModel
import com.ashkb.app.ui.components.NavRow
import com.ashkb.app.ui.components.SectionCard
import com.ashkb.app.ui.components.StatTile
import com.ashkb.app.ui.components.stackStatGrid
import com.ashkb.app.ui.emergency.EmergencyScreen
import com.ashkb.app.ui.emergency.EmergencyViewModel
import com.ashkb.app.ui.exercise.ExercisePlansScreen
import com.ashkb.app.ui.exercise.ExercisePlansViewModel
import com.ashkb.app.ui.exercise.ExerciseScreen
import com.ashkb.app.ui.exercise.ExerciseViewModel
import com.ashkb.app.ui.knowledge.KnowledgeScreen
import com.ashkb.app.ui.knowledge.KnowledgeViewModel
import com.ashkb.app.ui.me.LabToleranceScreen
import com.ashkb.app.ui.me.MeScreen
import com.ashkb.app.ui.me.MeViewModel
import com.ashkb.app.ui.me.MedEditScreen
import com.ashkb.app.ui.me.MedsScreen
import com.ashkb.app.ui.me.ProfileEditScreen
import com.ashkb.app.ui.me.ReminderCheckScreen
import com.ashkb.app.ui.navigation.Backup
import com.ashkb.app.ui.navigation.Checkup
import com.ashkb.app.ui.navigation.Emergency
import com.ashkb.app.ui.navigation.Exercise
import com.ashkb.app.ui.navigation.ExercisePlans
import com.ashkb.app.ui.navigation.Health
import com.ashkb.app.ui.navigation.Knowledge
import com.ashkb.app.ui.navigation.LabTolerance
import com.ashkb.app.ui.navigation.Me
import com.ashkb.app.ui.navigation.MedEdit
import com.ashkb.app.ui.navigation.Meds
import com.ashkb.app.ui.navigation.ProfileEdit
import com.ashkb.app.ui.navigation.ReminderCheck
import com.ashkb.app.ui.navigation.Recipes
import com.ashkb.app.ui.navigation.Report
import com.ashkb.app.ui.navigation.Symptom
import com.ashkb.app.ui.navigation.topTabs
import com.ashkb.app.ui.navigation.Today
import com.ashkb.app.ui.navigation.Wellness
import com.ashkb.app.ui.report.ReportScreen
import com.ashkb.app.ui.report.ReportViewModel
import com.ashkb.app.ui.symptom.SymptomScreen
import com.ashkb.app.ui.symptom.SymptomViewModel
import com.ashkb.app.ui.theme.Motion
import com.ashkb.app.ui.theme.Size
import com.ashkb.app.ui.theme.Spacing
import com.ashkb.app.ui.theme.StatusTone
import com.ashkb.app.ui.today.TodayScreen
import com.ashkb.app.ui.today.TodayViewModel
import com.ashkb.app.ui.wellness.RecipesScreen
import com.ashkb.app.ui.wellness.RecipesViewModel
import com.ashkb.app.ui.wellness.WellnessScreen
import com.ashkb.app.ui.wellness.WellnessViewModel
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.ashkb.app.ui.theme.Glass
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
/**
 * 应用骨架。
 *
 * 修掉此前的三个结构性 bug：
 * 1. 子页靠 early `return` 渲染，`Scaffold` / `NavigationBar` 根本没被 compose（底栏消失）；
 * 2. `WellnessScreen` 无顶栏且 `onBack` 从不调用，其余 L2 页顶栏无返回箭头（进得去出不来）；
 * 3. 无 `rememberSaveable` / 无 Navigation-Compose，转屏回到初始 tab（状态全丢）。
 *
 * 现在：`Scaffold` 常驻，底栏可见性由当前路由层级决定（L1 显示、L2/L3 隐藏）。
 */
@Composable
fun AppShell() {
    // v1.0.63 C12：首启免责声明门禁——未确认前不创建任何 ViewModel（也就不会打开数据库）。
    val shellContext = LocalContext.current
    var disclaimerAccepted by rememberSaveable {
        mutableStateOf(DisclaimerStore.isAccepted(shellContext))
    }
    if (!disclaimerAccepted) {
        FirstLaunchDisclaimer(
            onAccept = {
                DisclaimerStore.accept(shellContext)
                disclaimerAccepted = true
            },
        )
        return
    }

    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }

    val backStackEntry by nav.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val tabs = topTabs()
    val topTab = tabs.firstOrNull { t ->
        destination?.hierarchy?.any { it.hasRoute(t.route::class) } == true
    }
    val showBottomBar = topTab != null

    // ViewModel 一次性消息 → Snackbar（替代"每个操作都要点一次知道了"的阻塞弹窗）
    LaunchedEffect(Unit) {
        GlobalMessages.events.collect { snackbar.showSnackbar(it) }
    }

    // v1.0.40：上次启动若有未捕获异常，本次启动弹一条摘要（便于截图反馈）；读后即清，不重复打扰。
    // 完整堆栈留在 filesDir/last_crash.txt（adb pull 可取）。
    // v1.2.10（审查第二批 HIGH-5）：takeLast 已改为挂起 + Dispatchers.IO——本处原本在冷启动的
    // 帧渲染路径上做文件 IO（两个文件各一轮 exists/readText/delete）。
    val appContext = LocalContext.current.applicationContext
    LaunchedEffect(Unit) {
        CrashLogger.takeLast(appContext)?.let { log ->
            // v1.2.6（i18n）：LaunchedEffect 内不是 Composable 作用域，故用 appContext.getString
            snackbar.showSnackbar(
                appContext.getString(R.string.ui_appshell_last_crash, CrashLogger.summary(log).take(600)),
            )
        }
    }

    // v1.0.86（批次 11）：**只保留"构造即有代价且必须跨页共用"的 VM**。
    //
    // 下沉判据（三条全中才动，保守优先）：
    //   ① 该 VM 只被**一个**路由使用（否则下沉会变成多实例，导航/作用域语义就变了）；
    //   ② 构造期有真实代价（起协程 / 查库 / 解 Keystore），放在这里等于每次冷启动白付；
    //   ③ 下沉后创建时机仍在该路由的 NavBackStackEntry 作用域内（viewModel() 在 composable<X>
    //      里取到的 owner 就是这条目的 entry），返回栈语义不变。
    //
    // 已下沉（6 个）：Today / Symptom / Exercise / Knowledge / Report / Backup——都只属于一个路由，
    // 且构造期分别有「起协程查库」「起 ticker 协程」「解 Keystore 读凭据」等真实代价。
    // 保留在这里（4 个）：
    //   · MeViewModel——被 Me / Meds / MedEdit **三个**路由共用，下沉会分裂成三份实例，
    //     药单页与编辑页读到的 profile / meds 流各自独立（违反判据 ①）；
    //   · Wellness / Checkup / EmergencyViewModel——除各自二级页外，还被 L1 的 HealthHub
    //     （composable<Health>）用来渲染实时摘要副标题，同样多路由共用（判据 ①）。
    // 保留这 4 个的代价：批次 11 之后**构造期已无任何协程 / 查库**（ticker 收归 DateProvider，
    // 各流都是 WhileSubscribed 懒启动），只剩 MeViewModel 零成本、其余三个各持一份轻量对象。
    val meVm: MeViewModel = viewModel(factory = MeViewModel.Factory)
    val wellnessVm: WellnessViewModel = viewModel(factory = WellnessViewModel.Factory)
    val checkupVm: CheckupViewModel = viewModel(factory = CheckupViewModel.Factory)
    val emergencyVm: EmergencyViewModel = viewModel(factory = EmergencyViewModel.Factory)
    // v1.0.40：Recipes / ExercisePlans 两个 VM 改为**进页面才创建**（见下方 L2 注册）。
    // 这两个 VM 的属性初始化会即时创建 Room Flow（进而触发数据库打开），放在这里会让冷启动
    // 多背两份构建成本与失败面；移入路由后，冷启动与它们彻底解耦。

    Scaffold(
        // v1.1.6：**容器透明**。`Scaffold` 默认用 `colorScheme.background` 铺满整个区域
        // （含 bottomBar 槽位下方那段系统手势区）。置零 contentWindowInsets 只去掉了
        // "额外留白"，但**槽位本身仍被 background 铺满**——维护者截图里那条横带（实测
        // y≈3087..3200，高 113px ≈ 41dp，正是手势区高度）就是它。
        // 透明之后，页面背景由各页面自己提供，dock 下方露出的就是页面本色。
        containerColor = Color.Transparent,
        // V-1（外部 UI 审查）：显式声明内容前景色。
        // 不写 `contentColor` 时 `Scaffold` 吃的是 `LocalContentColor`（由主题 surface 派生），
        // 而这里 `containerColor` 传的是 `Color.Transparent` —— 底色被页面自己接管了，
        // 前景色却仍按 surface 走，两者不同源。绝大多数页面都显式写了 `color = …`，
        // 但「没写」的地方会吃到这条隐式色，与页面自绘的 background 底色对不齐。
        // 写成 onBackground，让「默认前景」与「默认底色」同源。
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                // v1.1.6：导航栏改用「半透明底 + 顶部 1dp 高光」的玻璃表层。
                // 为什么不是真 backdrop-blur：Compose 没有 backdrop-filter（Modifier.blur 模糊的是
                // 自己），真模糊背后要 RenderEffect = API 31+，而本应用 minSdk 26 且维护者要求
                // 顾及其他机型 —— 见 ui/theme/Color.kt 的 Glass 注释。
                // 为什么导航栏合适：它是唯一**完全静止**的全宽表层（内容从它下面滚过、它自己不动），
                // 半透明能让人看见"内容还在继续"，而它一帧都不用重算。
                // 浅色 / 深色判定只算一次：两处表层色与高光色必须同源，各算一次可能不一致
                val isLightSurface = MaterialTheme.colorScheme.background.luminance() > 0.5f
                // v1.1.6：**iOS 式悬浮 dock**——不再全宽贴底，而是留出外边距的圆角矩形。
                // 维护者原话：「需要向 iOS 一样圆角矩形，而不是像现在一样直接贴合在最底层无边框」。
                // 三件套缺一不可：① 外侧留白（左右 + 底部）② 大圆角 ③ 柔和投影（浮起来）。
                val barShape = RoundedCornerShape(Size.dockCorner)
                Box(
                    Modifier
                        .fillMaxWidth()
                        // 手势区避让由这里承担（NavigationBar 的 windowInsets 已置零）：
                        // 底部 10dp 比顶部 8dp 略多，让 dock 与屏幕下缘有呼吸感。
                        // 底部 = 系统手势区高度 + 10dp 呼吸感（Scaffold 的 inset 已置零，
                        // 这里成为唯一的底部避让点——置零而不补，dock 会压在手势条上）。
                        .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.sm)
                        .padding(bottom = 10.dp)
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            // ⚠️ v1.1.6 定案：**不能用 `Modifier.shadow`**。
                            //
                            // 像素采样证明（维护者第五次反馈"横带还在"）：`elevation = 10dp`
                            // 会在 dock 下方投出一条 y=3110..3140 的**渐变灰带**（采样 203→234、
                            // 整宽均匀）。前四次我分别怀疑过 NavigationBar 的 windowInsets、
                            // NavigationBar 自带高度、Scaffold 的 contentWindowInsets、Scaffold 的
                            // containerColor —— 全错。定位靠的是**采样像素的渐变形**（底色带颜色
                            // 均匀，投影才渐变），不是读代码推理。
                            //
                            // 附带事实：y=3140..3200 那段是**系统手势条**（dumpsys window 实测
                            // `navigationBars frame=[0,3140][1440,3200]`），应用改不了它；
                            // 能消的只有我们自己投影的这 30px。
                            //
                            // 替代：画一圈极淡轮廓代替真实投影——分层观感保留，下方不再有灰带。
                            .drawBehind {
                                drawRoundRect(
                                    color = Color.Black.copy(alpha = 0.04f),
                                    topLeft = Offset(0f, 1.dp.toPx()),
                                    // ⚠️ 这里的 Size 是 Compose 几何类型，与项目 theme.Size
                                    // （度量对象）同名，故用全限定名避免歧义。
                                    size = androidx.compose.ui.geometry.Size(size.width, size.height),
                                    cornerRadius = CornerRadius(
                                        com.ashkb.app.ui.theme.Size.dockCorner.toPx(),
                                        com.ashkb.app.ui.theme.Size.dockCorner.toPx(),
                                    ),
                                )
                            }
                            .clip(barShape)
                            .background(if (isLightSurface) Glass.surfaceLight else Glass.surfaceDark)
                            .border(
                                width = 1.dp,
                                color = if (isLightSurface) Glass.borderLight else Glass.borderDark,
                                shape = barShape,
                            ),
                    ) {
                        // v1.1.6：**不再用 Material3 的 `NavigationBar`**，改用手写 Row。
                        //
                        // 为什么换掉（维护者截图："有个奇怪的阴影"）：`NavigationBar` **自带高度**
                        // （80dp 容器 + 可被 windowInsets 撑高），它内部还有自己的占位与底色。
                        // 外边再套圆角玻璃底时，两者高度对不齐 → 出现一条"上边缘硬、下边缘带阴影"
                        // 的横带。关掉 windowInsets 只解决了它撑高的问题，**没解决容器自带留白**。
                        // 手写 Row 后：高度由我们的内边距决定，圆角/边框/投影三者共用同一条边界，
                        // 不再有任何"对不齐"的可能。
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(barShape)
                                .padding(vertical = Spacing.xs),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            tabs.forEach { t ->
                                val selected = topTab == t
                                // U-01：选中态由「瞬时切换」改为「连续过渡」。
                                // 参考 Kubai《999 个小技巧》015 期「连续性」的标签栏判据：用户点到的元素
                                // 不应消失再重新出现，而是直接过渡成下一个状态。
                                // 时长取 Motion.FastMs（150ms）+ EaseOut：点击即落位的小元素用
                                // strong ease-out，绝不用 overshoot —— 胶囊是大面板底色，
                                // 回弹会读成"抖一下"，与医疗数据场景的克制基调相反。
                                // 注意 targetValue 的「未选中」不是 Color.Transparent，而是
                                // primaryContainer.copy(alpha = 0f)：Compose 的 Color 插值走
                                // Oklab，若目标给透明黑，过渡中段会先脏成灰再淡出（dock 底下是
                                // 玻璃，那层灰会很明显）。保持同一 RGB、只动 alpha 才是干净淡出。
                                val capsuleColor by animateColorAsState(
                                    targetValue = if (selected) {
                                        // v1.2.10（UI 2.0 批次 C「换件」）：选中胶囊由
                                        // secondaryContainer（旧配色下是大地色）改为
                                        // primaryContainer（= 设计稿 brand-soft），
                                        // 与全 App 其它选中态统一。
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0f)
                                    },
                                    animationSpec = tween(Motion.FastMs, easing = EaseOut),
                                    label = "dockCapsule",
                                )
                                // 图标色与胶囊底色同一时长：两者一起走，才不会出现
                                // 「底已经变完、图标还在半路」的错位感。
                                val iconTint by animateColorAsState(
                                    targetValue = if (selected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    animationSpec = tween(Motion.FastMs, easing = EaseOut),
                                    label = "dockIconTint",
                                )
                                // 单 tab：图标 + 文字竖排；选中态是**内缩的胶囊**（iOS 那种），
                                // 而不是 NavigationBarItem 默认的整格高亮 —— 整格高亮会一路顶到
                                // dock 边缘，把圆角吃出一个方角。
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(Size.dockItemCorner))
                                        .background(capsuleColor)
                                        // v1.2.15（外部审查 §U-1）：`clickable` 只告诉读屏
                                        // 「这是一个可点击元素」，不告诉它「这是一组页签里的
                                        // 第几个、当前选中的是哪个」。改用 `selectable(role
                                        // = Role.Tab)`：TalkBack 会读「已选中 / 未选中」，
                                        // 并且在页签组里上下滑动可以逐项跳。视觉零变化。
                                        .selectable(
                                            selected = selected,
                                            role = Role.Tab,
                                        ) {
                                            // v1.3.16（P2-18）：当前页签不能是 enabled=false——TalkBack 会把
                                            // 它读成「不可用」并禁用激活；改为始终可用、仅在已选中时不重复导航。
                                            if (!selected) {
                                                nav.navigate(t.route) {
                                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            }
                                        }
                                        .padding(vertical = Spacing.xs)
                                        .heightIn(min = Size.touchMin),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = if (selected) t.selectedIcon else t.icon,
                                        contentDescription = null,   // 装饰性：label 已承载语义
                                        modifier = Modifier.size(Size.iconMd),
                                        // v1.2.10（UI 2.0 批次 C「换件」3.7③）：未选中图标由默认
                                        // onSurface 改为 **onSurfaceVariant**（设计稿 §5.11 的 ink-2）。
                                        // 旧实现不传 tint，图标吃的是 LocalContentColor = onSurface，
                                        // 与选中态图标同一个明度——「选中」只剩胶囊底色一处编码，
                                        // 在深色主题下尤其难分。选中态保持 onSurface（胶囊底是
                                        // primaryContainer，前景由 M3 派生，不动）。
                                        // U-01：颜色改由 iconTint 提供（与胶囊同一时长过渡），
                                        // 取值仍是上面注释里定的那两个色，语义不变。
                                        tint = iconTint,
                                    )
                                    Spacer(Modifier.height(Spacing.xxs))
                                    Text(
                                        t.label,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Today,
            modifier = Modifier.padding(padding),
            // U-02：进/出不再共用同一条 250ms 曲线。
            // 入场用 EaseOut（快起慢收，读成「页面就位」）；退场用 FastMs + EaseIn
            // （慢起快收，读成「让位」）——出比进短 100ms，是「离开要干脆、
            // 到来才值得等」的通行做法（011 期节奏表：ease-out 入场 / ease-in 退场）。
            enterTransition = { fadeIn(tween(Motion.NormalMs, easing = EaseOut)) },
            exitTransition = { fadeOut(tween(Motion.FastMs, easing = EaseIn)) },
        ) {
            // ---- L1 ----
            composable<Today> {
                // v1.0.86（批次 11）：本 VM 构造时即起协程算一次「昨天未记录」（查库），
                // 而它只被今日页使用——故下沉到路由内，冷启动不再白付。
                TodayScreen(
                    vm = viewModel(factory = TodayViewModel.Factory),
                    onMedListNeeded = { nav.navigate(MedEdit()) },   // 修：直达表单，不再只切 tab
                    // v1.2.19：「有药但今天不排」的空态出口去药单管理，而不是新增表单
                    onOpenMeds = { nav.navigate(Meds) },
                    onOpenSymptom = { nav.navigate(Symptom) },
                    onOpenExercise = { nav.navigate(Exercise) },
                    // v1.2.9：首页补剂卡的「管理」入口 → 补剂档案（增删改都在营养页）
                    onOpenWellness = { nav.navigate(Wellness) },
                )
            }
            composable<Health> {
                HealthHub(
                    wellnessVm = wellnessVm,
                    checkupVm = checkupVm,
                    emergencyVm = emergencyVm,
                    onOpenWellness = { nav.navigate(Wellness) },
                    onOpenCheckup = { nav.navigate(Checkup) },
                    onOpenEmergency = { nav.navigate(Emergency) },
                )
            }
            composable<Report> {
                ReportScreen(
                    // v1.0.86（批次 11）：报表 VM 只被本路由使用——下沉后冷启动不再为它查库
                    // （取数时机同时从 init 改为首次进入本页，见 ReportViewModel.loadOnce）。
                    vm = viewModel(factory = ReportViewModel.Factory),
                    onOpenBackup = { nav.navigate(Backup) },
                )
            }
            composable<Knowledge> {
                KnowledgeScreen(vm = viewModel(factory = KnowledgeViewModel.Factory))
            }
            composable<Me> {
                MeScreen(
                    vm = meVm,
                    onOpenMeds = { nav.navigate(Meds) },
                    onOpenBackup = { nav.navigate(Backup) },
                    onEditProfile = { nav.navigate(ProfileEdit) },
                    onOpenReminderCheck = { nav.navigate(ReminderCheck) },
                    onOpenLabTolerance = { nav.navigate(LabTolerance) },
                )
            }

            // ---- L2 ----
            composable<Symptom> {
                SymptomScreen(vm = viewModel(factory = SymptomViewModel.Factory), onBack = { nav.popBackStack() })
            }
            composable<Exercise> {
                ExerciseScreen(
                    vm = viewModel(factory = ExerciseViewModel.Factory),
                    onOpenPlans = { nav.navigate(ExercisePlans) },
                    onBack = { nav.popBackStack() },
                )
            }
            composable<Wellness> {
                WellnessScreen(
                    vm = wellnessVm,
                    onOpenRecipes = { nav.navigate(Recipes) },
                    onBack = { nav.popBackStack() },
                )
            }
            composable<Checkup> { CheckupScreen(vm = checkupVm, onBack = { nav.popBackStack() }) }
            composable<Emergency> { EmergencyScreen(vm = emergencyVm, onBack = { nav.popBackStack() }) }
            // v1.0.72：提醒可靠性自检（从「我的」入口进入的二级页）
            composable<ReminderCheck> { ReminderCheckScreen(onBack = { nav.popBackStack() }) }
            // v1.2.13（医学缺口③）：临界容差按化验项配置（同属一次性设置，二级页）
            composable<LabTolerance> { LabToleranceScreen(onBack = { nav.popBackStack() }) }
            composable<Backup> {
                BackupScreen(
                    // v1.0.86（批次 11）：备份页 VM 只被本路由使用；其构造期要解 Keystore 读
                    // WebDAV 凭据（webdavConfig），下沉后冷启动不再白付这一次解密。
                    vm = viewModel(factory = BackupViewModel.Factory),
                    onBack = { nav.popBackStack() },
                )
            }
            composable<Meds> {
                MedsScreen(
                    vm = meVm,
                    onAdd = { nav.navigate(MedEdit()) },
                    onEdit = { nav.navigate(MedEdit(it.id)) },
                    onBack = { nav.popBackStack() },
                )
            }

            composable<Recipes> {
                RecipesScreen(
                    vm = viewModel(factory = RecipesViewModel.Factory),
                    onBack = { nav.popBackStack() },
                )
            }
            composable<ExercisePlans> {
                ExercisePlansScreen(
                    vm = viewModel(factory = ExercisePlansViewModel.Factory),
                    onBack = { nav.popBackStack() },
                )
            }

            // ---- L3 ----
            composable<MedEdit> { entry ->
                MedEditScreen(
                    vm = meVm,
                    editId = entry.toRoute<MedEdit>().id,
                    onSaved = { nav.popBackStack() },
                    onBack = { nav.popBackStack() },
                )
            }
            composable<ProfileEdit> {
                val profile by meVm.profile.collectAsStateWithLifecycle()
                ProfileEditScreen(
                    initial = profile,
                    onSave = {
                        meVm.saveProfile(it)
                        nav.popBackStack()
                    },
                    onBack = { nav.popBackStack() },
                )
            }
        }
    }
}

/** 健康 hub：三张入口卡改为 NavRow，副标题放实时摘要（不点进去也知道状态）。 */
@Composable
private fun HealthHub(
    wellnessVm: WellnessViewModel,
    checkupVm: CheckupViewModel,
    emergencyVm: EmergencyViewModel,
    onOpenWellness: () -> Unit,
    onOpenCheckup: () -> Unit,
    onOpenEmergency: () -> Unit,
) {
    val vitals by wellnessVm.vitalsToday.collectAsStateWithLifecycle()
    val weight by wellnessVm.weightToday.collectAsStateWithLifecycle()
    val checkupItems by checkupVm.checkupItems.collectAsStateWithLifecycle()
    // v1.0.87（批次 13）：摘要报的是**总数**，不是化验列表分页窗口的长度——
    // 旧口径（labRecent.size）在库里化验 ≥100 行时恒为 100，且删掉几行也不变（维护者真机反馈）
    val labTotal by checkupVm.labTotal.collectAsStateWithLifecycle()
    val contacts by emergencyVm.contacts.collectAsStateWithLifecycle()

    val wellnessSub = buildList {
        add(if (vitals != null) stringResource(R.string.vitals_today_recorded) else stringResource(R.string.vitals_today_not_recorded))
        add(if (weight != null) stringResource(R.string.vitals_weight_recorded) else stringResource(R.string.vitals_weight_not_recorded))
    }.joinToString(" · ")

    val checkupSub = stringResource(R.string.health_badge_checkup_lab, checkupItems.size, labTotal)

    val emergencySub = if (contacts.isEmpty()) {
        stringResource(R.string.emergency_no_contacts)
    } else {
        stringResource(R.string.health_badge_contacts_ready, contacts.size)
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item {
            Column(Modifier.padding(top = Spacing.xxl), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(stringResource(R.string.me_health_manage), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.me_health_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // v1.3.16（P1-11）：急性发作时从健康 Tab 进急救卡要多滚过体征/营养/复诊三块；
        // 把唯一的安全出口提到 Hub 第一项（仍在首屏顶部标题之后，不改变底部导航结构）。
        item {
            NavRow(
                icon = Icons.Rounded.Emergency,
                title = stringResource(R.string.emergency_card_title),
                subtitle = emergencySub,
                tone = StatusTone.Danger,
                onClick = onOpenEmergency,
            )
        }

        // 今日体征面板：不点进二级页也能看到核心数值（设计稿 §06 ③「Hub 首屏新增今日体征面板」）
        item {
            VitalsPanel(
                vitals = vitals,
                weight = weight,
                onOpen = onOpenWellness,
            )
        }

        // M2/M3 营养与骨健康
        item {
            NavRow(
                icon = Icons.Rounded.Restaurant,
                title = stringResource(R.string.nutrition_bone_health_title),
                subtitle = wellnessSub,
                onClick = onOpenWellness,
            )
        }

        // M6 复诊管理
        item {
            NavRow(
                icon = Icons.Rounded.MedicalInformation,
                title = stringResource(R.string.checkup_manage_title),
                subtitle = checkupSub,
                onClick = onOpenCheckup,
            )
        }

        item { Spacer(Modifier.height(Spacing.xxl)) }
    }
}

/**
 * 健康 Hub 首屏的「今日体征」面板（设计稿 §06 ③ 的建议项）。
 *
 * 四格数值：体温 / 血压 / 心率 / 体重——前三格来自今日体征记录，体重格来自今日体重记录
 * （两者是两张表，各自独立记录）。没记的格显示「未记录」而非隐藏：面板的价值是让用户
 * 一眼看出「哪项今天还没量」，留白反而看不出缺口。
 *
 * 判色沿用 `WellnessScreen.kt` 的 [VitalsHero] 同一套 [ClinicalThresholds] 阈值
 * （体温 ≥38.5 危险 / ≥37.3 提醒；血压 ≥140/90 危险、收缩压 ≤90 提醒；心率越界提醒）。
 * 方向着色遵医学语义：数值正常给 Success，越界给 Warning/Danger，**没有记录给 Neutral**
 * （未记录不是"坏消息"，不该染成警示色）。
 *
 * 右上角按钮进的是二级页 [WellnessScreen]（体征与体重的录入表单都在那里），
 * 所以文案用「记录 / 编辑」而不是「查看」。
 */
@Composable
private fun VitalsPanel(vitals: Vitals?, weight: WeightLog?, onOpen: () -> Unit) {
    val notRecorded = stringResource(R.string.common_not_recorded)
    val tiles = listOf(
        VitalsTileSpec(
            label = stringResource(R.string.vitals_bp),
            value = bloodPressureText(vitals) ?: notRecorded,
            tone = bloodPressureTone(vitals?.bpSys, vitals?.bpDia),
        ),
        VitalsTileSpec(
            label = stringResource(R.string.vitals_heart_rate),
            value = vitals?.heartRate?.toString() ?: notRecorded,
            unit = vitals?.heartRate?.let { stringResource(R.string.vitals_bpm_unit) },
            tone = heartRateTone(vitals?.heartRate),
        ),
        VitalsTileSpec(
            label = stringResource(R.string.vitals_temperature_short),
            value = vitals?.temperature?.let { String.format(Locale.US, "%.1f", it) } ?: notRecorded,
            unit = vitals?.temperature?.let { "℃" },
            tone = temperatureTone(vitals?.temperature),
        ),
        VitalsTileSpec(
            label = stringResource(R.string.vitals_today_weight),
            value = weight?.weightKg?.let { String.format(Locale.US, "%.1f", it) } ?: notRecorded,
            unit = weight?.let { "kg" },
        ),
    )

    SectionCard(
        title = stringResource(R.string.vitals_today_title),
        action = {
            FilledTonalButton(onClick = onOpen) {
                Text(if (vitals != null) stringResource(R.string.common_edit) else stringResource(R.string.common_record))
            }
        },
    ) {
        VitalsGrid(tiles)
    }
}

/** 两列 × 两行（设计稿 §06 ③）；320dp / 2.0× 下改单列堆叠（v1.3.16 P2-21）。 */
@Composable
private fun VitalsGrid(tiles: List<VitalsTileSpec>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = stackStatGrid(maxWidth, LocalDensity.current.fontScale, columns = 2)
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                tiles.forEach { tile ->
                    Box(Modifier.fillMaxWidth()) {
                        StatTile(label = tile.label, value = tile.value, unit = tile.unit, tone = tile.tone)
                    }
                }
            }
        } else {
            tiles.chunked(2).forEachIndexed { index, rowTiles ->
                if (index > 0) Spacer(Modifier.height(Spacing.md))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    rowTiles.forEach { tile ->
                        Box(Modifier.weight(1f)) {
                            StatTile(label = tile.label, value = tile.value, unit = tile.unit, tone = tile.tone)
                        }
                    }
                }
            }
        }
    }
}

private data class VitalsTileSpec(
    val label: String,
    val value: String,
    val unit: String? = null,
    val tone: StatusTone = StatusTone.Neutral,
)

/** 血压格显示值：两值都有才显示 `收缩/舒张`，缺一即为 null（调用方回退「未记录」）。 */
private fun bloodPressureText(vitals: Vitals?): String? =
    if (vitals?.bpSys != null && vitals.bpDia != null) "${vitals.bpSys}/${vitals.bpDia}" else null

/** 体温判色（与 `WellnessScreen.VitalsHero` 同一口径）。 */
private fun temperatureTone(temp: Double?): StatusTone = when {
    temp == null -> StatusTone.Neutral
    temp >= ClinicalThresholds.FEVER_ALERT -> StatusTone.Danger
    temp >= ClinicalThresholds.FEVER_LOW -> StatusTone.Warning
    else -> StatusTone.Success
}

/** 血压判色（与 `WellnessScreen.VitalsHero` 同一口径）。 */
private fun bloodPressureTone(sys: Int?, dia: Int?): StatusTone = when {
    sys == null || dia == null -> StatusTone.Neutral
    sys >= ClinicalThresholds.BP_HIGH_SYS || dia >= ClinicalThresholds.BP_HIGH_DIA -> StatusTone.Danger
    sys <= ClinicalThresholds.BP_LOW_SYS -> StatusTone.Warning
    else -> StatusTone.Success
}

/** 心率判色（与 `WellnessScreen.VitalsHero` 同一口径）。 */
private fun heartRateTone(hr: Int?): StatusTone = when {
    hr == null -> StatusTone.Neutral
    hr > ClinicalThresholds.HR_HIGH || hr < ClinicalThresholds.HR_LOW -> StatusTone.Warning
    else -> StatusTone.Success
}
