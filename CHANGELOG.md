## [v1.3.19] — 2027-01-02 · P1-10 Token 层边缘配对收尾 + P1-13 关键链路行为测试（首批）

收尾 v1.3.16 的 P1-10 遗留，并为提醒 / 通知 / 紧急卡写路径补上首批行为测试。库结构不变（`ASHKB_DB_VERSION` 仍 22）；`KB_SEED_VERSION` 不变；版本 1.3.18 / 151 → **1.3.19 / 152**，README、README.en、HANDOFF-STATUS 同步。本版为部分完成，未修项见下与 KNOWN-GAPS。

- **P1-10 医疗文本对比度（Token 层边缘配对，完成）**：`ui/theme/Tone.kt` 的 `StatusTone.accent()` 改为按实际配色收敛——原色压在 M3 的 10 个 surface 角色 + StatusTone 的 6 个容器（去重后 15 块底色）上若不能**全部**达到 WCAG AA 4.5:1，则浅底向黑 / 深底向白按 1% 步进混色，凑到 4.55:1（含 8 位量化余量）即停；已全部达标的原色原样返回。审计点名的浅色 Info 4.24 / Brand 4.46 / Success 4.45（accent 压同色容器）、深色 `onSurfaceVariant` 压 `primaryContainer` 3.85、深色 Danger 压 `primaryContainer` 均由收敛消除。`colors()` 的容器前景对拆成纯函数 `toneColors()` 供单测直喂两套配色，取值未变；`accentBackgrounds` / `relativeLuminance` / `contrastRatio` / `ensureContrast` 为 `internal`，不对外暴露。`verify-palette-contrast.ps1` 仍只校验 M3 的 18 对 `on*/container`，本项改由 JVM 单测钉住。
- **P1-13 关键业务链路行为测试（首批）**：新增 5 个行为测试类（共 29 条）与 1 个对比度测试类，全部走真实 Room / Robolectric 或纯函数，不做源码正则：
  - `ReminderReceiverTest`（9 条）：到点未结算 → 发 CHANNEL_MED 并排下一级升级重查；settled（已服/部分/跳过）逐状态撤通知且不再排闹钟；已归档药、不在今日计划内的陈旧槽位、末级升级（只通知不再升级）、snooze 到末级不按强提醒、静音时段普通提醒走静音通道而末级强提醒仍走用药通道、跨零点按槽位所属日结算。
  - `CheckInActionReceiverTest`（3 条）：通知「已服用」免开应用写日志 → 撤该槽位后续升级/snooze 闹钟 → 撤通知；触发日已跨日时仍记到槽位所属日期；未知药品写库失败时保留通知待重试。
  - `SupplementReminderSchedulerBehaviorTest`（6 条）：补剂 8 天 × 每日时刻全量排程（16 个闹钟）/ 已结算槽位只丢该槽位 / 改时刻后旧时段闹钟被撤 / `cancelAllFuture` 清空 / 已归档不排 / 今日已过时刻不补排。
  - `NotificationHelperTest`（7 条）：无 POST_NOTIFICATIONS 时一条通知都不发；普通提醒文案与「已服用」动作；升级提醒换「仍未确认」文案；静音时段走静音通道；隐私开关关闭时末级强提醒标题与锁屏 `publicVersion` 均不含药名/剂量（开启时含药名剂量且不套公开版）；两条提醒生成走 CHANNEL_MED 的组摘要，撤到一条时摘要收起。
  - `EmergencyViewModelTest`（4 条）：紧急联系人新增（补 `ctc` 主键并回流 `contacts` StateFlow）/ 同 id 编辑不重复且保留 `createdAt` / 删除 / 紧急事件新增（`eev` 主键）与删除（回流 `events` StateFlow）。
- **补记**：P1-10 的 Token 层边缘配对在 v1.3.16 的 CHANGELOG 与审查记录里写的是「未改」，但 v1.3.17 / v1.3.18 的「仍余 / 未修」清单都漏掉了这一项；本版已在 KNOWN-GAPS 与 `ashkb-review-merged.md`（§15）补回并标记完成。
- **测试**：新增 `ToneContrastTest`（5 条：WCAG 基准值与审计原文四个原始数字对齐、两套主题每个 accent 压全部 15 块底色 ≥ AA、6 个 tone 的前景压自己容器 ≥ AA、审计点名配对原值确实不达标而收敛结果达标、已达标原样返回且深底向白/浅底向黑方向正确）。门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → BUILD SUCCESSFUL；**221 个测试类 / 1687 条 / 0 失败 / 0 错误 / 1 跳过**（v1.3.18 为 215 / 1653；+6 类 / +34 条）。
- **未修（仍在单上）**：P1-13 的其余关键链路（备份 / 恢复 ViewModel、AI 导入、档案导入等）；P2-24 detekt 基线；P2-25 God class 大重构；P2-26 androidTest CI 接入；P3-9 BootReceiver WakeLock 10s 广播超时（需平台确认）；P3-10 DST；P3-18 的 `outline` / `outlineVariant` 对比度；P3-20 正则 Guard 拆真行为测试；P1-9 / P2-23 的其余项。v1.3.19 仅过 JVM 门禁，未做真机验收。

## [v1.3.18] — 2026-12-31 · Zcode 审计续修：体征判色单源、大字号图表/圆环与标题语义

续修审计残余中可安全落地的部分。库结构不变（`ASHKB_DB_VERSION` 仍 22）；`KB_SEED_VERSION` 不变；版本 1.3.17 / 150 → **1.3.18 / 151**，README、README.en、HANDOFF-STATUS 同步。本版为部分完成，未修项见下与 KNOWN-GAPS。

- **P3-19 重复逻辑（续）**：新增 `ui/theme/VitalTone.kt` 的 `temperatureTone` / `bloodPressureTone` / `heartRateTone` 作为唯一判色口径，`AppShell.kt` 与 `WellnessScreen.kt` 的两份逐字重复 when 删除并改调共享函数。`ClinicalThresholds` 新增 `AdherenceTier` 与 `completionTier(rate)`，`DoseCompletionBlock.completionTone` 与 `ReportPdfWriter.ringColorFor` 不再各写一份 90/70 分档；`adherenceLabel` 复用同一 tier。`HealthRepository.FEVER_THRESHOLD` 改为引用 `ClinicalThresholds.FEVER_ALERT`，`emergency_fever_threshold_note` 改 `%1$s` 占位由 `SymptomForm` 传值（不再中英文各写死 38.5）。删掉 `AiReportImporter` 与 `BackupRepository` 的私有时间戳函数，统一使用同包的 `nowIso()`。
- **P3-18 大字号固定圆与粘性头（部分）**：`DoseRatioRing` 的 90dp 画布与 10dp 环宽随 `fontScale`（封顶 1.6×）放大；`KbDetailDialog.ActionList` 的 22dp 序号圆同样缩放，2.0× 下两位数字不再顶出圆点。`WellnessGroupHeader` 粘性头底色由 `surface` 改为不透明 `background`，深色下不再出现异色色带。`outline/outlineVariant` 的对比度配对需设计确认，未改。
- **P1-9 图表轴槽（部分）**：`TrendChart` 的 X 轴底部预留改为按实际刻度文字高度 + `Spacing.xs` 计算，不再写死 24dp；`SmallTrendChart` 的 92dp 小图高度随 `fontScale`（封顶 1.6×）放大，Y 轴槽由固定 40dp 改为 `widthIn(min = 40.dp)`（大字号 / 4 位数值时自动撑开），轴标签禁止折行。其它非权重行未逐一改。
- **P2-23 标题语义与截断（部分）**：`ScreenTopBar` 的页面标题补 `heading()` 语义；`SmallTrendChart` 标题允许 2 行再省略；`CheckupLabImaging` 的影像结论补显式 `TextOverflow.Ellipsis` 并补 import。
- **测试**：新增 `VitalToneTest`（3 条：体温/血压/心率阈值边界与空值）；`HealthHubVitalsPanelTest` 的判色口径断言改为检查共享 `VitalTone` 函数调用与 `ClinicalThresholds` 常量。门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → BUILD SUCCESSFUL；**215 个测试类 / 1653 条 / 0 失败 / 0 错误 / 1 跳过**（v1.3.17 为 214 / 1650；+3 为 VitalToneTest）。
- **未修（仍在单上）**：P1-13 关键业务链路行为测试；P2-24 detekt 基线（300 条）；P2-25 God class 大重构；P2-26 androidTest CI 接入；P3-9 BootReceiver WakeLock 10s 广播超时（需平台确认）；P3-10 DST；P3-18 的 outline/outlineVariant 对比度；P3-20 正则 Guard 拆真行为测试；P1-9 / P2-23 的其余项。v1.3.18 仅过 JVM 门禁，未做真机 TalkBack / 2.0× 字号 / 深色粘性头验收。

## [v1.3.17] — 2026-12-31 · Zcode 审计收尾：提醒撤销、诊断并发与体征/迁移护栏

续修 Zcode 审计剩余项中能安全落地的部分。库结构不变（`ASHKB_DB_VERSION` 仍 22）；`KB_SEED_VERSION` 不变；版本 1.3.16 / 149 → **1.3.17 / 150**，README、README.en、HANDOFF-STATUS 同步。

- **P3-11 已处理槽位仍残留预排闹钟**：`TodayViewModel.skip` 在撤通知之外新增 `ReminderScheduler.cancelSlotFuture`（该槽位的升级重查 / snooze 一起撤，不再空跑）；`ReminderFullScreenActivity` 的「已服用」走新增 `StrongReminderActionRunner.submitTaken`，成功后取消该槽位未来闹钟；「稍后」仍走 `submit` + `scheduleSnooze`。检查 `CheckInActionReceiver` 的通知动作此前已有同等取消。
- **P3-12 诊断计数线程安全**：`AlarmRegister.RunTally.record/abort/toReport` 加 `@Synchronized`，外层线程并发回填与读取时不再丢 attempted/failed 计数。
- **P2-25 体征空表单 / 无区间校验**：`BodyLimits` 新增 `bpSysMinHg = 50..300`、`bpDiaMinHg = 30..200`、`heartRateBpm = 20..250` 与统一 `vitalsOk`（至少一项、体温 30–45 ℃、收缩压 > 舒张压）；`HealthRepository.saveVitals` 先 `require` 再写库，空表单不再覆盖当天已有读数，离谱值不再进趋势/报告；`WellnessScreen` 的 `VitalsSheet` 复用同一判定，删掉手抄区间。新增 `BodyRangeGuardTest` 两条（拒绝并消息含「体征」；边界值可保存）。
- **P2-26 迁移与测试护栏（部分）**：`MigrationPathProofTest` 新增 v7 带 3 条 `profile` 数据（active/flare/unknown）经 v7→v8 后正确回填 controlled/flare/unknown 的测试，避免「空库跑通」假覆盖；新增 `RobolectricAnnotationGuardTest` 扫描 `src/test/java`（>150 个 .kt），任何 `import android.` 却无 `RobolectricTestRunner` 的 JVM 测试直接失败。androidTest CI 接线仍未做。
- **P3-19 重复逻辑（部分）**：`ReportPdfWriter.freq` 删掉手抄 10 分支 when，改由 `MedFrequency.fromKeyOrNull(k)?.plainRes` 取唯一映射；其它重复逻辑与正则 Guard 拆行为测试仍留残余。
- **BootReceiverTest 基线稳定（仅测试）**：release CI 两次在同一前置断言（boot 前派生警报应为 0）偶发失败；`BootReceiverTest` 现在 `@After` 取消本示例 `appScope`，并在夹具后、`boot()` 前清理可能由同 worker 前一条 Robolectric 测试后台启动收尾留下的派生警报 / 闹钟 / 通知。生产逻辑不变，1650 条测试全过。
- **未修（见 KNOWN-GAPS）**：P3-18 配色/2.0x 重叠（需设计确认）、P3-9 WakeLock 60s vs 广播 10s（待平台确认）、P1-13 / P2-24 / P2-25 重构 / P2-26 CI 接入 / P3-20。本版仅过 JVM 门禁，未做真机验收。
- 门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → BUILD SUCCESSFUL；**214 个测试类 / 1650 条 / 0 失败 / 0 错误 / 1 跳过**（v1.3.16 为 213 / 1645；+5：BodyRangeGuard 2、MigrationPathProof 1、RobolectricAnnotationGuard 2）。

## [v1.3.16] — 2026-12-30 · Zcode 审计续修：无障碍、IME 与崩溃边界（P1-9 部分 / P1-10 / P1-11 / P1-12 / P2-10~P2-23 部分 / P3-18 未修）

续修 Zcode 审计的「无障碍、交互与崩溃边界」一组。库结构不变（`ASHKB_DB_VERSION` 仍 22）；`KB_SEED_VERSION` 不变；版本 1.3.15 / 148 → **1.3.16 / 149**，README、README.en、HANDOFF-STATUS 同步。本批只完成审计单上的部分条目，残余见下与 KNOWN-GAPS。

- **P2-10 快速双击漏存**：新增用药编辑的草稿 id 改用 `rememberSaveable(editId)` 稳定生成（此前每次重组/每次点击 `Ids.new("med")`），退场动画内第二次点保存不会再生成第二个 id；保存按钮防重复。
- **P2-11 `insertAlertOnce` 非事务**：查重（`countByRef`）与 `insert` 收进 `db.withTransaction`，启动期与开机广播并发时不再各插一条重复派生警报。
- **P2-12 旧派生警报残留**：`evaluateBasdaiAlert(record)` 改为 `reconcileBasdaiAlert()`，按库内最近两条 BASDAI 整体重算——持续高分不再成立（改低/删掉）时回收全部未确认 `basdai_high`，持续成立时清掉挂旧日期的未确认项并保留已确认留痕；`AlertDao` 新增 `deleteUnackedByType` / `deleteUnackedByTypeExcept`；红旗警报同样走重算。
- **P2-13 PDF 主线程生成**：`EmergencyViewModel.exportCardPdf` 把读库 + `ReportPdfWriter.writeEmergencyCard` 整段移入 `withContext(Dispatchers.IO)`，导出急救卡 PDF 不再卡主线程；Complete 回调仍在主线程发 Intent。
- **P2-14 发作起止日期非法**：`FlareEditSheet` 增加逻辑校验（开始日不得晚于今天、结束日不得早于开始日），不合法时显示 `flare_date_range_invalid` 并禁用保存；`SymptomViewModel` / 读侧也 clamp 未来开始日（防负数「发作第 N 天」），不再只信格式正则。日期校验拆为 `flareDateRangeOk` 纯函数并补测。
- **P2-15 急救卡二维码超出版本 40**：`EmergencyQr` 为自由文本加字符硬上限（`MAX_BLOOD_CHARS=16`、`MAX_DIAGNOSIS_CHARS=80`、`MAX_PHONE_CHARS=24`、`MAX_ALLERGY_ITEM_CHARS=24`），`Payload.truncated` 标记是否被截断；UI 在分享/导出时提示 `emergency_qr_truncated_note`（PDF 走 warn 行）；编码仍失败时改为可捕获失败提示，不再崩溃。
- **P2-16 写库已提交却被误报保存失败**：`launchWrite` 新增 `afterWrite` 阶段——数据库写入成功后才执行提醒重排 / 槽位物化 / 界面刷新，后续失败走 `WriteFailures.reportAfterWrite` 提示「已保存，刷新失败」并记非致命日志，不再让外层 catch 说「没有保存成功」；写入失败则不执行 afterWrite。用于 Today 打卡/跳过/顺延、复诊记录保存/删除、备份恢复/档案导入后的刷新；新增 `vm_restore_done_refresh_failed` / `vm_profile_import_refresh_failed` 等中英文案与 `WriteGuardTest` 行为测试。
- **P1-9 大字号裁切（部分）**：强提醒全屏页改为 `verticalScroll`、两个固定 56dp 改为 `heightIn(min=56.dp)`；今日用药卡时间轨由恒宽 52dp 改为 `52dp × fontScale(1..2)`、缩进随轨宽；急救卡拨号按钮 64dp→`heightIn(min)`，`ContactRow` 拨号按钮移到名称/关系下方避免 11 位号码挤扁联系人名；其余涉及固定 dp 图表轴槽、部分非权重行 / 补记弹窗的改法未全做（见 KNOWN-GAPS）。
- **P1-10 医疗文本对比度**：今日跳过卡底色从 `surfaceContainerHighest` 降至 `surfaceContainerHigh`、正文改 `onSurface` 余量，去掉服法提示的 `alpha = 0.72f`（改全不透明 `onContainer`）；漏服卡「漏服处理指引」与 `AlertCard` 高危告警按钮显式 `contentColor = tone.accent()`。Token 层边缘配对未改。
- **P1-11 急救卡入口过深**：`HealthHub` 中 `Emergency` NavRow 从第 3 项上移到第 1 项；未加今日页顶部捷径（产品取舍）。
- **P1-12 10 处复选框/单选/开关语义合并**：MedEditSections 停药原因、ReminderSettingsSheet 周期、MedsScreen 跳过原因、TodayScreen 跳过原因、SymptomForm/SymptomDialogs 诱因与动作、EmergencyScreen 锁屏开关、BackupSyncSection 同步开关、AttachmentSheet 选择行、SymptomForm 等改为整行 `selectable` / `toggleable`，子控件回调置 `null`，文字可点且 TalkBack 单一焦点；`SkipReasonRow` 抽为可复用行。
- **P2-17 触控目标**：`FilterChips` / 可点 `StatusChip` 恢复 48dp（`Size.touchMin`；只读胶囊保持 28dp），`DestructiveAction` 确认按钮等 `heightIn(min = touchMin)`，多处按钮对称补齐 48dp 下限。
- **P2-18 底栏与折叠行语义**：底栏当前页签不再 `enabled = false`（改 `selectable`），读屏可正确播报「当前选中」；可展开行的状态用 `stateDescription`（`common_expanded` / `common_collapsed`）并且展开后名称仍在语义树里；`MedsScreen`、`ExercisePlansScreen`、`CheckupLists` 同步。
- **P2-19 异常只靠颜色**：`StatTile` 新增 `statToneState` → 需要时 `stateDescription`（`stat_tone_warning` / `stat_tone_danger` / `stat_tone_success` 等，中英文）；BASDAI 列表总分按阈值给出 `basdai_score_state_high` / `basdai_score_state_normal` 状态描述。
- **P2-20 动态告警缺 liveRegion**：`Status.AlertBanner`、`appAlertCard`、`SymptomCards.AlertCard`、强提醒错误区、附件上传失败等动态消息加 `Modifier.semantics { liveRegion = LiveRegionMode.Polite/Assertive }`，读屏会自动播报新告警与失败。
- **P2-21 多列统计格自适应**：`AdaptiveLayout` 新增 `stackStatGrid(availableWidth, fontScale, columns)`（`stackThreeStats` 委托它）；`AppShell` 的今日 2×2 体征、`ReportScreen` 的 2/3 列概览（新增 `AdaptiveStatGrid` + `StatSpec`）、`ExerciseScreen` 的昨日三项症状改为大字号/窄屏自动单列；`SectionCard` 在 `fontScale > 1.3` 时把 action 折到标题下方（`stackActions`）。`AdaptiveLayoutTest` 补 2 列/3 列阈值测试。
- **P2-22 IME 与手抖友好输入**：`MedEditScreen`、`BackupScreen`、`SymptomScreen` 等全屏表单根布局加 `imePadding()`；`MedEditSections` 服药时间在表盘之外增加可点的时间替代输入（`TimeInput`），`DateField` 增加打开 `DatePicker` 的按钮作为纯文本 `YYYY-MM-DD` 之外的替代输入；`SymptomDialogs` 等日期字段同步。
- **P2-23 标题语义（部分）**：`SectionCard` 的标题加 `Modifier.semantics { heading() }`，`PageChrome` 顶部标题加 `heading()`，`MedEditSections` 的 Sheet 标题加 `paneTitle`；其余自定义标题与多处 `maxLines` / 省略号截断未全改。
- **未修（仍在单上）**：**P3-18**（胶囊边界对比度、固定环/序号圆 2.0x 重叠、粘性头深色色带）未做；P1-9 的图表轴槽与部分非权重行、P1-10 的 Token 层边缘配对、P2-23 的其余标题/截断为部分完成；P1-13、P2-24~P2-26、P3-9~P3-12、P3-19~P3-20 未做。本批未做真机 TalkBack / 大字号走查。
- 测试：`WriteGuardTest` 扩 4 组（afterWrite 成功/失败、中英字符串对称、today/checkup/backup 走 afterWrite），`AdaptiveLayoutTest` 补 2 列/3 列自适应，`VerticalScrollInventoryTest` 清单由 26 处/18 文件更新为 27 处/19 文件（新增 `ReminderFullScreenActivity.kt`，强提醒整页滚动）。
- 门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → BUILD SUCCESSFUL；**213 个测试类 / 1645 条 / 0 失败 / 0 错误 / 1 跳过**（v1.3.15 为 213 / 1640）。首次 gate 的 2 条失败均因新增 `verticalScroll` 触发的清单测试，同步清单后通过；detekt 0、lint 0、verifySpecSync 通过。

## [v1.3.15] — 2026-12-29 · Zcode 审计续修批次 2：数据安全与备份（密钥域、恢复内存与 P3 数据卫生）

续修 Zcode 审计的「数据安全与备份」组：P1-7、P2-3、P3-1~P3-8、P3-13~P3-17（P2-2 复核为 v1.3.9 C9 已修，无额外改动）。库结构不变（`ASHKB_DB_VERSION` 仍 22）；`KB_SEED_VERSION` 不变（仍 17）；版本 1.3.14 / 147 → **1.3.15 / 148**，README、README.en、HANDOFF-STATUS 同步。

- **P1-7 新设备不再隐式占坑 vault key**：`VaultKeyStore` 删除 `getOrCreate()`，改为 `initializeIfAbsent()`（仅用户明确操作才生成）；`BackupRepository.vaultKeyOrThrow()` 在 `ABSENT` 时抛「新设备请先恢复」的 `backup_err_vault_key_absent`，不再在首次备份 / WebDAV / 恢复演练 / 附件同步时自动造一把新密钥让旧手机的 v3 备份恢复被拒。备份页新增「本机附件密钥」卡（`BackupVaultKeySection` + `BackupViewModel.vaultKeyState/initializeVaultKey/resetVaultKeyForFreshDevice`）：显式「创建本机密钥」；仅当 26 张用户数据表皆空且无附件行（含软删）/ 本地文件时，经两次确认才可「重置本机密钥」回到 `ABSENT`；`RESET_EMPTINESS_TABLES` 刻意不列知识库种子 / 食谱模板 / 备份台账。v1/v2 恢复不受影响。
- **P2-3 恢复不再二次解析整棵树**：`BackupRepository.DecryptedFile` 新增 `root: JSONObject?`，`decryptAndSelfCheck` 把自己校验用过的根对象留下，`parsedRoot()` 供恢复复用；`BackupEngine.restore(context, db, root, mode)` 新重载直接收 `JSONObject`，不再把最长 64 MiB 的明文字符串重新装成第二棵 DOM。旧 `payload` 字符串仍保留（v1/v2 及既有调用兼容）。
- **P3-1 WebDAV 备份名统一白名单**：`WebDavClient.isSafeBackupName` 整串校验（拒绝 `%`、`..`、`/`、`\`、`?`、`#` 等），列表解析 / 上传 / 下载 / 轮换删除全部走同一份；旧的「只查前后缀」可把 `ashkb-backup-../../x.ashkb` 收进列表并参与 GET/DELETE 的漏洞封堵。
- **P3-2 WebDAV 内嵌凭据不再泄露**：`WebDavClient.url()` 与 `BackupRepository.requireHttps` 拒绝带 `user:pass@` 的 URL（凭据只能走 Authorization 头，错误文案新增 `backup_err_dav_userinfo`）；「展示用」路径改走 `displayBaseUrl()` 剥离 userinfo，页面副标题 / 异常文案 / 台账不再回显内嵌凭据。
- **P3-3 明文导出物不再只等冷启动清理**：`AshkbApplication` 注册 `ActivityLifecycleCallbacks`，页面进入后台 5 分钟后清空 `files/exports`（再次停靠重新计时）；冷启动清理复用同一 `sweepExports()`，档案 JSON / 报告 PDF / 急救卡 PDF 不再常驻数日。
- **P3-4 普通 / 升级用药提醒补锁屏公开版**：`NotificationHelper` 在 `!strongShowMedication` 时对普通与升级提醒设置 `setPublicVersion`（固定蒙版标题 + 文案，不含药名剂量），锁屏不再绕过隐私开关。
- **P3-5 首次密钥生成竞态**：`KeystoreCipher.key()` 与 `VaultKeyStore` 的 `current/state/initializeIfAbsent/generate/adoptIfAbsent/rollbackAdoptionIfCurrent/clearForEmptyDeviceReset` 加 `@Synchronized`；两个线程同时首次加密不会互相覆盖 Keystore 别名 / 首次密钥。
- **P3-6 pre-restore 快照原子写 + 可用性验头**：`BackupRepository.writeAtomically` 同目录临时文件 + `fd.sync()` + `ATOMIC_MOVE`（不支持时回退 `REPLACE_EXISTING`）并清理临时文件；本机 / WebDAV 备份与恢复前快照均改用它。新增 `VaultCipher.hasPlausibleHeader(file)`（只读前缀和长度，不解密）校验魔术 / 头长 / GCM tag 下界；`PreRestoreStore` 列表的 `available` 不再只按非空且不超限。
- **P3-7 附件懒下载核对 SHA-256**：`BackupRepository.downloadAttachmentIfMissing` 在解密前比较 `BackupEngine.sha256Hex(blob)` 与 `remoteSha256`（忽略大小写）；不一致抛内部 `AttachmentContentMismatchException` 并提示 `attach_download_corrupt`，截断 / 被替换的远端密文不会写进本地缓存。
- **P3-8 杂项**：`BackupEngine.insertTable` 对 BLOB 列改 `bindBlob(Base64 解码)`（旧实现落 `bindString` 会丢字节类型；非法值抛 `BackupException`）；`RecoveryClipboard` 的敏感标记去掉 API 33 守卫，Android 12/12L 恢复码也不进剪贴板预览；`AndroidManifest` 显式 `android:usesCleartextTraffic="false"`。未做「口令泄露后轮换 vault key 并重传」（审计原文注明大 / 需人工确认，留待决策）。
- **P3-13 过期表单快照不再整行回写**：`MedicationRepository.saveMedication` 先 `check` 不允许把已停用药表单复活，并以库中最新 `riskTags/duration/endDate/injSites/injLastSite/notes/createdAt` 合并后再 upsert；`postponeInjection` 改 `MedicationDao.postponeInjection` 局部 `UPDATE ... WHERE id = :id AND is_archived = 0`（只改 `start_date`/`updated_at`），不再 `med.copy` 覆盖注射部位或复活停用药。
- **P3-14 / P3-15 发作天数与脏日期**：`SymptomViewModel.flareDays` 与 `HealthRepository` 告警统一为「含当天」的第 N 天（`between(start, today) + 1`、两者都 `runCatching { LocalDate.parse(...) }` 脏日期不崩）；`ReportImport.parseLab/parseImaging` 明确写了非法日期（或日历不存在）时返回 null，不静默当今天；`AiReportImporter` 对非法 `import.date` / `examDate` 抛带 `date_field_invalid` 的 `IllegalArgumentException` 并在导入入口留档为失败，不再用 1970 或今天顶替。
- **P3-16 补剂上限浮点等值**：`SupplementLimits` 新增 `DOSE_EPSILON = 1e-9`，`exceedsDailyMax` 用 `total > max + DOSE_EPSILON`，`0.1 mg × 3 = 0.30000000000000004` 不再误报超上限。
- **P3-17 其他数值 / 日期 / 存储卫生**：`BodyLimits` 新增 `feverTempC = 30.0..45.0` 与 `morningStiffnessMin = 0..1440`，`HealthRepository.saveSymptom` / `saveBasdai` 校验晨僵、体温、BASDAI 六项 0..10；症状表单不合范围即禁用保存并提示（`symptom_invalid_stiffness` / `symptom_invalid_fever`，中英）；`ExercisePlanProgress` 周数 `coerceIn(1, MAX_WEEKS=104)` 防 LocalDate 溢出；`DateProvider` 监听器逐个 `runCatching`，一个抛异常不截断其余；`AttachmentRepository.newAttachmentFile` 同毫秒唯一（内存内推进 + `exists()` 兜底，`@Synchronized`）；删除附件改为先处理数据库行再删本地文件（避免指向缺失文件的幽灵行）；`MedicationRepository.saveMedication(..., rematerializeSlots)` 与 `MeViewModel` 把「删旧槽 + 按新药单重物化」并入同一事务，回调重排提醒仍在提交后。
- 测试：新增 / 扩展 `BodyLimitsTest`（体温、晨僵、NaN / 边界）、`BodyRangeGuardTest`（saveSymptom / saveBasdai 超范围拒绝）、`ExercisePlanProgressTest`、`DateProviderTest`、`ReportImportParserTest`、`AiReportImporterDateGuardTest`、`AttachmentCameraMimeTest`、`VaultKeyStoreTest`、`CrossDeviceRestoreTest`（空设备报错 / 显式创建 / 空库重置 / 不复活 / v3 换机）、`PreRestoreSnapshotTest`、`WriteGuardTest` 等。
- 门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → BUILD SUCCESSFUL；**213 个测试类 / 1640 条 / 0 失败 / 0 错误 / 1 跳过**（v1.3.14 为 212 / 1621），detekt 0、lint 0、verifySpecSync 通过。
## [v1.3.14] — 2026-12-28 · Zcode 审计续修批次 1：提醒续排锚点、过点补发与提醒自检

续修 Zcode 审计的「提醒可靠性」组 8 项（P1-1、P1-2、P2-4~P2-9）。库结构不变（`ASHKB_DB_VERSION` 仍 22）；`KB_SEED_VERSION` 不变（仍 17）；版本 1.3.13 / 146 → **1.3.14 / 147**，README、README.en、HANDOFF-STATUS 同步。

- **P1-1 每日续排锚点**：新增 `DailyRescheduleAnchor` + `DailyAnchorReceiver`（Manifest 注册，requestCode 0x4153480B）：每日 00:30 的 `setExactAndAllowWhileIdle` 锚点（无精确权限时 `setAndAllowWhileIdle` 回退，不走 AlarmRegister 台账），触发后 `app.rescheduleAllChains(...)` 并重注册下一次。`AshkbApplication.rescheduleAllChains` 末尾 `DailyRescheduleAnchor.schedule(this, now)`；`MainActivity.onResume` 每日首次回前台（`claimResumeReschedule` 共享 prefs 按日期节流）补一次全量续排；`BootReceiver` 加 `ACTION_DATE_CHANGED`。堵住 7 天滚动窗口滑完后无人续排、提醒链断掉的口子。
- **P1-2 过点未结算槽位补发**：`ReminderScheduler.CATCHUP_GRACE_HOURS = 6L`；`rescheduleTodayEscalations` 当整条升级链都已过点（`base + ESCALATION_STEP_MINUTES * MAX_ESCALATION` 早于 `now`）且 `now <= base + 6h` 时，立刻 `schedule(..., at = now, escalation = 0)` 补发一次；`reminder_catchup` prefs 的 `"$date|$medId|$slotKey"` 闸门保证同槽同日只补一次。重启后首次解锁晚于服药时刻也能收到补发。
- **P2-4 重排不再「先全量取消、再全量重建」**：`ReminderScheduler.rescheduleAll` 去掉开头的 `cancelAllFuture`，改为读上一轮登记表（`app_prefs` / `alarm_roster_med`）——首次无表才走旧的全量清扫；本轮用 `ThreadLocal` 的 `roundCodes` 收集成功登记的 requestCode，`cancelRetired(prev − round)` 只取消上一轮有、这一轮没有的已淘汰槽位，最后写回本轮 roster（稳定 requestCode + `FLAG_UPDATE_CURRENT` 重设）。`AshkbApplication` 新增 `rescheduleGate` Mutex，串行化开机广播 / 冷启动 / 回前台几条并发重排路径。`MedEditDerivedDataTest` 的旧断言按新语义反转（`按上一轮登记表重排，仅用新药单也能淘汰旧时刻闹钟`）。
- **P2-5 跨日 Doze 宽限**：新增 `TriggerGrace`（`WINDOW_MINUTES = 90`，`within(scheduled, now)`）。`ExerciseReminderReceiver` 用新增的 `ExerciseReminderScheduler.scheduledAt(parsedDate, escalation)` 判「`dateStr != today` 且不在宽限窗内」才当跨日残留，已打卡按 `dateStr` 的日期查；`SupplementReminderReceiver` 解析 `parsedDate` 与 `time`，`isCurrentSlot(sup, time, parsedDate)` / `isSettledBy(..., parsedDate)` 改用槽位日。
- **P2-6 提醒自检按轮落盘 + 渠道静音 / 回退可见**：`ReminderHealth` 改 `persistRound(context, source, report)`（`last_round_at/source/attempted/failed/aborted/error/fallback`），`Snapshot` 加 `aborted`、`fallback`，`hasFailure = failed > 0 || aborted`；删掉 `AlarmRegister` 的跨轮累计计数与逐次 `persist`，`RunTally` / `RunReport` 加 `fallback`（`record(ok, error, degraded)`，`exact=false` 或 `SecurityException` 当场降级都算）。`ReminderCheckScreen` 新增「提醒渠道」CheckRow（`NotificationHelper.silencedChannelNames` 查 7 个渠道 importance==NONE，`channelsOk`，总项数 5→6）、`health.fallback > 0` 的「闹钟精度：部分回退为不精确」行；「尚未重排过」改判 `health.at == null`。中英各新增 7 条字符串。
- **P2-7 通知关闭常驻横幅**：`TodayScreen` 顶部（HeroHeader 后）新增 `NotificationOffBanner()`：`!NotificationHelper.canPost(context)` 时显示 warning AlertBanner，`ON_RESUME` 重读；按钮调新增的 `SystemSetupGuides.openNotificationSettings(context)`（`ACTION_APP_NOTIFICATION_SETTINGS` + `EXTRA_APP_PACKAGE`）直达本应用通知设置，失败 `GlobalMessages.post(settings_open_failed)`。
- **P2-8 免打扰不再压掉末级强提醒**：`ReminderReceiver` 先算 `strong = !snooze && isStrongEscalation(escalation)`，再 `val silent = !strong && NotificationHelper.isInDndNow(context)`。
- **P2-9 提醒组摘要改到 CHANNEL_MED**：`NotificationHelper` 的 `GROUP_ALERT_SUMMARY` 摘要由 `CHANNEL_SYS`（IMPORTANCE_DEFAULT）改 `CHANNEL_MED`（IMPORTANCE_HIGH），多条折叠时摘要也会响铃 / 震动。
- 测试：没有新增测试文件；既有 `MedEditDerivedDataTest` 的旧断言随 P2-4 语义反转更新（测试名改为 `按上一轮登记表重排，仅用新药单也能淘汰旧时刻闹钟`，断言 `assertFalse(... 08:00 ...)` + `assertTrue(... 20:00 ...)`）。
- 门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → BUILD SUCCESSFUL；**212 个测试类 / 1621 条 / 0 失败 / 0 错误 / 1 跳过**，detekt 0、lint 0、verifySpecSync 通过。
## [v1.3.13] — 2026-12-27 · Zcode 独立审计批次：4 个 P0 + 5 个 P1 + 1 个 P2 修复

采纳第三方（Zcode）独立审计里「不需要用户决定、可直接修」的 10 项：BASDAI 量表锚点与升级链验真、Android 12 提醒通知闸门、远端校验误删附件、提醒可靠性（精确闹钟降级 / Receiver 唤醒锁与留档 / snooze 被重排清掉）、按表合并语义、非有限数值入库存库、恢复临时库冷启动清扫。库结构不变（仍 v22）；`KB_SEED_VERSION` 不变（仍 17）；版本 1.3.12 / 145 → **1.3.13 / 146**，README、README.en、HANDOFF-STATUS 同步。

- **P0-1 BASDAI Q6 晨僵时长锚点**：量表原写「10=全天」，标准口径是「10=≥2 小时」。`basdai_q6_stiffness` 改为「Q6 晨僵时长（0=无，10=2 小时或以上）」，新增 `basdai_q6_scale_high`「≥2 小时」作为量表高端标签；`ScoreRow` 增加 `highLabel` 参数（Q6 传高端标签），`basdai_weekly_note` 补一句「第 6 题问的是晨僵持续时长，不是严重程度」；中英同步。新增 `BasdaiStiffnessAnchorGuardTest`。
- **P0-2 `NotificationHelper.canPost()` 版本守卫**：原实现只查 `POST_NOTIFICATIONS` 权限（API 33+），Android 12/12L 上直接走不到正确分支，全部提醒可能一条都发不出。改为与投递闸门共用同一份判据 `canNotify`（含 `SDK_INT < 33` 守卫与系统通知总开关），`ReminderCheckScreen` 的自检也用同一判据。新增 `NotificationGateVersionGuardTest`。
- **P0-3 远端校验不再自动删除远端附件**：旧逻辑在恢复较旧备份 24 小时后点「远端校验」，会把服务器上真实存在、但本地已无记录的附件永久删掉。`verifyAttachments` 现在只**列出**远端多余文件（`attachOrphans`，`attach_verify_note` 文案同步），新增 `deleteRemoteOrphans(paths)` 需用户在同步区看到清单后点删除并二次确认（`BackupViewModel.deleteRemoteOrphans` + `AttachOrphanCleanup`）；自动删除路径与 24h 宽限逻辑移除。
- **P0-4 BASDAI 升级链验真**：旧验真拿 `nextDueDate`（逾期 / 未评估时返回今天）与 extra 的 dueDate 直接比较，导致 +1 / +2 天升级重查被自己必然取消。新增纯函数 `BasdaiReminderScheduler.slotStillValid(latest, cycleDays, dueDate, today)`：同日仍按 `nextDueDate` 比对，跨日升级重查按「这次周期内没有新记录」判有效；`BasdaiReminderReceiver` 改用它。新增 `BasdaiSlotValidityTest`。
- **P1-3 精确闹钟权限降级与撤权竞态**：`AlarmRegister` 在无 `SCHEDULE_EXACT_ALARM`（Android 13+ 默认）时，旧实现用 `setWindow`（不是 AllowWhileIdle，Doze 里会推迟很久）；改为 `setAndAllowWhileIdle`，仍能在 Doze 下响。授权在「查 canScheduleExactAlarms」到「真正注册」之间被收回时不再静默丢注册（重查 / 留档）。新增 `ReminderAlarmFallbackTest`。
- **P1-4 Receiver 异步工作统一入口**：新增 `BroadcastReceiver.goAsyncWithWake`（`goAsync` + 唤醒锁 + 异常 `CrashLogger.recordNonFatal` 留档 + `finally` 必释放）；7 个异步 Receiver 全部改用它（4 个原本没持 WakeLock 的也有了）；`ReminderReceiver` 改为先排下一级升级重查再发通知（旧顺序下通知抛异常会阻断其余 7 条链）；同步 Receiver 的异常也统一留档。新增 `ReminderDurabilityGuardTest`。
- **P1-5 重排不再取消在途 snooze**：`ReminderScheduler` 的 `cancelAllFuture` 不再顺手清掉用户刚点「稍后」排下的一次性 snooze（改由 snooze 自身的触发 / 结算路径处理）；`SlotCancelFutureTest` 期望同步更新。
- **P1-6 「按表合并」语义与恢复演练**：`MERGE_TABLES` 按 UI 承诺实现为「备份里包含的表整表覆盖（先清空再写回），备份里没有的表保持现状」；旧实现是「按表合并且必然回滚」，与文案相反。`backup_restore_mode_merge_desc` 文案中英同步；恢复演练改走生产 `FULL_ROLLBACK` 路径（`BackupEngine.restore`）。新增 `MergeRestoreOverwriteTest`。
- **P1-8 非有限数值 / 超可信区间**：新建 `domain/StrictNumber.kt`（`toFiniteDoubleOrNull` / `toFiniteFloatOrNull`：只认十进制字面、整串匹配、拒绝 NaN / ±Infinity / 1e999 / 0x…），8 个数值输入入口全部换用；`LabBoundary.judge` 对非有限值返回 null。新建 `domain/BodyLimits.kt`（体重 20–500 kg、身高 50–250 cm、腰围 / 臀围 30–300 cm、BMI 8–100），`HealthRepository.saveWeight` / `saveBodyMeasure` 开头 `require`；Wellness 体重与体测表单不合格时禁用保存并提示（`vitals_invalid_weight` / `vitals_invalid_body_range`）。`TrendChart` / `SmallTrendChart` 先 `filter { it.value.isFinite() }`，历史脏数据不再让 `roundToInt()` 崩。新增 `StrictNumberTest`、`BodyLimitsTest`、`BodyRangeGuardTest`、`ChartFiniteFilterWiringTest`。
- **P2-1 残留明文临时库冷启动清扫**：`RestoreTempDatabase.sweepStale(context)` 在 `AshkbApplication.onCreate` 调用，删掉上次进程被杀 / 崩溃残留的恢复临时库（只认 `RestoreTempDatabase` 自己的文件名前缀，不碰主库与用户文件）。新增 `RestoreTempSweepTest`。
- 顺带：`BackupRepository` 里的顶层 `nowIso()` 与 `MedicationRepository` 包级 `nowIso()` 重名，改名 `backupNowIso()`；`BackupRepository` 的附件 / 合并小工具挪到文件级让成员函数数回到 detekt 阈值内。
- **未做**：Zcode 审计其余项（P1-1 / P1-2 每日锚点与重启宽限、P1-7、P1-9–P1-13、P2 余项、P3）留待后续批次；处理记录见 `ashkb-review-merged.md` 新增的第 9 节。
- 门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → BUILD SUCCESSFUL；**212 个测试类 / 1621 条 / 0 失败 / 0 错误 / 1 跳过**（v1.3.12 为 201 / 1576），detekt 0、lint 0、verifySpecSync 通过。
## [v1.3.12] — 2026-12-27 · B17 余量：51 条知识库的「app 行为承诺」逐条核对，47 条空头文案改为如实描述

继续处理审查 B 档余量里的 B17：v1.3.8 只改了已确认的 `emr-002` / `itx-010`，其余条目里仍写着没有入口的「复诊议题 / 忌口清单种子 / 食谱标签 / 运动分区 / 自动弹卡」。这一版把 5 个中文种子 + 5 个英文种子共 51 条逐条对照代码核对，按「最小修改」改了 47 条、共 92 处用户可见文案（中英同步）。库结构、条数、来源链接未动；`KB_SEED_VERSION` 16 → 17（已装用户下次冷启动会走一次种子核对），版本 1.3.11 / 144 → **1.3.12 / 145**，README、README.en、HANDOFF-STATUS 同步。

- **核对口径**：对每条 KB 的 `payload.action[*]` / `payload.steps[*]` / `payload.condition` / `payload.note` / `payload.red_flag[*]` / `payload.app_link`，逐一对照 Kotlin 实现判断「应用是否真的这样做」。结论：OK 4 条（`edu-th-002`、`edu-ask-003`、`exc-004`、`itx-001`），WRONG 47 条，共 92 处问题字段。核对依据：复诊议题 / 复诊准备页没有实现；`ScreeningSeeds` 只有 4 项复诊清单种子且需在复诊页手动一键添加；没有 `food_avoid_items` / `diet_logs` / `avoid_hit_keys` 数据；食谱标签只有 `anti_inflammatory` / `gut_friendly` / `calorie_control`；运动模板没有分区 / 剂量 / ≥48h 约束；`app_link` 只是种子元数据、不渲染（详情弹窗的 `action` 列表在空数组时直接不显示该节）。
- **删除型（21 处 × 中英）**：没有入口的引导句直接删掉 —— 极简模式 >10 天升级、R17 停药分类、久坐提醒、激素漏服 ≥2 日自动弹卡、力量日 ≥48h 硬约束、酒精 strict 种子、食谱高钾 / 高钙 / 高蛋白标签、JAK → 葡萄柚忌口、护胃提示组、磺胺交叉过敏提示等；`fdg-004` 三条 action 全删后为空数组（合法 JSON，UI 隐藏该节）。
- **替换型（71 处 × 中英）**：没有入口的承诺改成如实描述（如「应用不自动生成化验项 / 提醒」「无复诊议题」）；`itx-012` 的「非活疫苗提示」保留为医嘱提醒句（不删）；`app_link` 全部改为「应用现状」（元数据，不渲染）。其中 `itx-007` / `itx-010` / `itx-012` 的 3 条 action 新文案里带了条目 id（`itx-005` 等），被 `KbSeedCopyHygieneTest` 拦下后改写为不含内部标识的人话。
- **版本闸门**：`KB_SEED_VERSION` 16 → 17，`KbSeedVersionGateTest` 指纹表加 `17 to fd66a2e68761491c5f29f1f229215666f98043b4d4cd5ecf94de74f1b37a2919`（中英 10 个种子文件全部有改动）。
- 测试：`KbSeedVersionGateTest`、`KbSeedCopyHygieneTest`、`KbSeedEnglishParityTest`、`KbSeedRefreshTest`、`MedicalRulingSeedTest`、`DoctorQuestionSeedTest` 全部通过；中英结构对齐（51 条 × 2 语言同 id / 同 payload 键 / 同数组长度），92 处改动逐字段与预期比对一致（102 个条目比对全过）。核对明细见本地审计报告 `kb-promise-audit.md`（`build-env`，不随仓库分发）。
- `KNOWN-GAPS.md`：补一条「知识库行为承诺核对（v1.3.12，B17 余量）」。
- 门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → BUILD SUCCESSFUL；**201 个测试类 / 1576 条 / 0 失败 / 0 错误 / 1 跳过**，detekt 0、lint 0、verifySpecSync 通过。
## [v1.3.11] — 2026-12-27 · B8 余量：待确认的备份只留密文，不再常驻整库明文

继续处理审查 B 档余量里的 B8 后半段：v1.3.8 修了主线程 IO 与二次解析，但「验真通过 → 用户点执行恢复」这段等待里，解密出来的整库明文一直挂在 `BackupViewModel._pendingRestore` 上。这一版把它改成只持密文原件，并顺手把整表摘要与解密中间副本的额外内存开销去掉。库结构不变（`ASHKB_DB_VERSION` 仍 22）；版本 1.3.10 / 143 → **1.3.11 / 144**，README、README.en、HANDOFF-STATUS 同步。

- **待确认态只持密文**（`BackupRepository.PendingBackup` / `BackupViewModel`）：
  - 新增 `BackupRepository.PendingBackup(bytes, schemaVersion, createdAt, totalRows)`：只放密文原件（用户刚选 / 刚撤的那份字节）与待确认块要展示的三项摘要。
  - `_pendingRestore` / `pendingRestore` 的类型由 `DecryptedFile?` 改为 `PendingBackup?`；`verifyBytes` 不再把 `decryptAndSelfCheck` 返回的 `DecryptedFile` 整个存进状态（`d.payload` 随函数返回失去引用）。
  - `doRestore()` 用同一份密文 + 口令重新走 `repo.decryptAndSelfCheck(pending.bytes, pass)` 再 `repo.restore(d, pass, mode)`：明文只在恢复那一段存在，解出来立刻交给 `restore`，不再写进任何状态。验真与执行之间改的只是「待确认时不保留明文」，格式 / 自校验 / 密钥域检查一字未动。
  - `BackupRestoreSection.RestorePendingBlock` 入参同步改为 `PendingBackup`；`finally` / `onCleared()` 的清理与注释同步（密文与口令一并放掉）。
- **整表摘要流式化**（`BackupEngine.sortedLinesSha256`）：`tableSha` / `canonicalTableSha` / `decryptAndSelfCheck` 的整表 SHA 不再先 `sorted().joinToString("\n").toByteArray()`（为了取摘要再拼出整表 String + UTF-8 字节数组两份副本），改为排序后逐行喂 `MessageDigest`（行间补 `'\n'`）；与旧算法逐字节等价，老备份的 `table_sha` 照旧对得上。
- **解密中间副本用完即清**（`VaultCipher`）：`decryptV1` / `decryptSlotted` 在 `String(plain, UTF_8)` 造好后立刻 `plain.fill(0)`，不让明文字节数组作为第二份明文继续留在堆上。
- **pre-restore 快照的明文尽早出作用域**（`BackupRepository.restore`）：整库明文快照限定在 `run { … }` 块内，加密成密文后立刻释放；不再与后面的恢复（再解析一棵树）同时压在堆上。
- 测试：新增 `BackupPendingMemoryTest`（7 条）：流式摘要与旧 `joinToString("\n")` 算法逐字节等价（空表 / 单行 / 乱序 / 重复行 / 中文与转义 / 行内换行）、与输入顺序无关、`PendingBackup` 无 `payload` 字段、`_pendingRestore` 类型为 `PendingBackup?` 且 `verifyBytes` 不再存 `d`、`doRestore` 先用 `pending.bytes` 重新解密再 `restore`、`VaultCipher` 两处 `plain.fill(0)`、`BackupEngine` 不再出现整表 join 串。
- `KNOWN-GAPS.md`：B8 说明更新。
- 门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → BUILD SUCCESSFUL；**201 个测试类 / 1576 条 / 0 失败 / 0 错误 / 1 跳过**，detekt 0、lint 0、verifySpecSync 通过。

## [v1.3.10] — 2026-12-27 · B20 补剂计划槽位接进报表（计划口径成为主指标）

继续处理审查 B 档余量里的 B20：`planned_supplement_slots` 自建库起只写不读（死表），补剂完成度一直拿「已记录条数」当分母，漏记的剂数不进统计。这一版把物化、改排期作废、报表读取接上，报表补剂卡与用药卡统一用 `DoseCompletionBlock`。库结构不变（`ASHKB_DB_VERSION` 仍 22）；版本 1.3.9 / 142 → **1.3.10 / 143**，README、README.en、HANDOFF-STATUS 同步。

- **B20 计划槽位滚动窗口物化**（`HealthRepository`）：
  - 新增 `plannedSupplementSlotWindow(today)`（回看 1 天 + 往前到 `ReminderScheduler.HORIZON_DAYS` = 7 天，与用药侧 `plannedSlotWindow` 同一头一尾）与 `refreshPlannedSupplementSlots(today = LocalDate.now())`——取 `supplementDao.listActive()` 按窗口物化进 `planned_supplement_slots`（幂等：`INSERT OR IGNORE` + 唯一索引 `(date, sup_id, slot_key)`）。
  - 调用点与提醒重排同一批：`AshkbApplication.onCreate`、`TodayViewModel.rescheduleSupplementReminders`、`WellnessViewModel.rescheduleSupplementReminders`（保存 / 归档 / 打卡 / 撤销后都会走）、`BackupViewModel.rematerializeAfterImport`（档案导入恢复后按新档案物化）。
  - `saveSupplement(supp, today = LocalDate.now())` 与 `archiveSupplement(id, today = LocalDate.now())` 在**同一事务**内先 `plannedSupplementSlotDao.deleteOfSupFrom(id, today)` 再写档案 / 归档：历史行不动，今天起按新排期重物化（否则 08:00 改 20:00 后旧行仍留在分母，`INSERT OR IGNORE` 挡不住换键）；归档 / 删除的补剂不再每天被算成假漏服。`deleteSupplement` 级联清掉该补剂的全部计划槽位。
- **计划口径完成度**（`AdherenceCalc`）：
  - 新增 `supplementDoseCompletion(planned, logs): DoseCompletion`——逐 `(date, supId, slotKey)` 配对，三态与用药 `doseCompletion` 一致：done 完成、partial 部分、skipped 已交代（不计完成也不计漏服）、其余（含完全没记录）算漏服。配对先认槽位自己的记录（`status in SETTLED_STATUSES`），没有则回退整日行（`slotKey == null`）——与 `SupplementLogStatus.loggedForSlot` / 卡片显示同判据，不会「卡片说吃了、报表说漏服」；未知状态视同没有记录。
  - 新增 `isDue(PlannedSupplementSlot, now): Boolean`（用药 `isDue(PlannedSlot, now)` 的补剂重载，判据一致：`date` + `slot_time` 不晚于 `now` 才算到点；时刻解析失败按已到点）。
  - `SupplementLogStatus.latestPerDay` 的分组键加 `slotKey`（`Triple(date, supId ?: supName, slotKey)`）：同一支补剂同一天的 08:00 / 20:00 两格各算一条，记录口径的分母不再把后面的格当重复行丢掉；`slotKey == null` 的整日行分组与旧实现一致。
- **报表**（`ReportRepository` / `ReportScreen`）：`SupplementAdherence` 新增 `plan: AdherenceCalc.DoseCompletion`；`overview()` 同事务内取 `plannedSupplementSlotDao().between(f, t)`，先滤掉今天还没到点的槽位（`isDue(it, planNow)`），再由 `supplementDoseCompletion(supPlanned, supSettled)` 得出计划口径。`ReportScreen` 的补剂卡改为调用 `DoseCompletionBlock(dose = sup.plan, record = Completion(supDone, supPartial, supSkipped, supTotal), days, showTitle = false, useRingIndicator = true)`：主指标是计划口径（环 + 完成 / 部分 / 跳过 / 未记录），记录内口径作为次级说明行；`plan.hasPlan == false` 时组件的「—（暂无计划快照）」统一兜底，不给百分比。原内联的 `LinearProgressIndicator` 补剂卡一并删掉。`periodicReport` 的周期性报表补剂一行仍是记录内完成度（与同屏用药一行口径一致，未动）。
- 测试：新增 `SupplementPlanCompletionTest`（8 条：无记录槽位算漏服、同天两槽各算各的、别的日期/补剂不串、整日行回退、槽位自己记录优先、未知状态、无计划不给结论、已到点判据与用药同款）与 `PlannedSupplementSlotMaterializationTest`（6 条真库：滚动窗口物化且反复刷新不重复、报表主指标改读计划口径后漏记一剂不再满分、改排期从今天起作废旧时刻且历史保留、归档清今天起且不再物化、删除级联清空、同天两槽位在记录口径里各算一条），共 14 条新测试。
- `KNOWN-GAPS.md`：补 B20 的计划口径取舍（整日行回退、窗口回看/前看、`periodicReport` 保持记录口径的缘由）。
- 门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → BUILD SUCCESSFUL；**200 个测试类 / 1569 条 / 0 失败 / 0 错误 / 1 跳过**，detekt 0、lint 0、verifySpecSync 通过。

## [v1.3.9] — 2026-12-27 · B14 旋转/重建丢输入 + C7–C11 校验收紧

承接上一批，做「便宜且用户可感知」的 B14（转屏 / 进程重建后表单输入与弹层丢失）以及审查 C 档里几行就能修的校验项。库结构不变（`ASHKB_DB_VERSION` 仍 22）；版本 1.3.8 / 141 → **1.3.9 / 142**，README、README.en、HANDOFF-STATUS 同步。

- **B14 转屏 / 重建后表单输入与弹层不再丢**：
  - `AndroidManifest.xml` 的 `MainActivity` 增加 `configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden"`：转屏 / 分屏 / 窗口尺寸变化不再重建 Activity，由对象（不可保存）控制的弹层（`skipTarget` / `checkInTarget` / `editSup` 等）与表单内容一起存活。
  - 23 个界面文件里约 180 处表单输入状态与弹层布尔门由 `remember { mutableStateOf(…) }` 改为 `rememberSaveable { mutableStateOf(…) }`（备份、复诊 / 化验、运动、知识库、用药、个人资料、提醒、症状、今日、补剂 / 食谱、紧急事件等屏）；`WellnessSheetState` 改为实现 `java.io.Serializable`，`sheets` 槽位可随 Bundle 保存。进程被杀后重建同样恢复输入。
  - 对象目标（`editSup`、`skipTarget` 等不可 Saveable 的引用）保持 `remember`，不在本次范围。
  - 新增 `RotationFormStateGuardTest`（4 条：Manifest 的 configChanges 五项；35 条关键表单字段断言为 `rememberSaveable`；全仓 `ui/**/*.kt` 不得再有「字符串初值 + 普通 remember」的表单状态；`WellnessSheetState` 可序列化且无 `@Transient`）。
- **C7 WebDAV 异常文案不再带出内嵌凭据**（`WebDavClient`）：`mkcol` 失败文案只带相对 `path`，不再拼完整 URL；`probe()` 的 404 文案改用新的 `displayUrl()`（只保留 `scheme://host[:port]/path`，去掉 `user:info@`）。这些文案会落进 `backup_ledger.detail`。
- **C8 PBKDF2 迭代次数区间收紧 + v2/v3 槽校验**（`VaultCipher`）：`MIN_ITER` 1_000 → 100_000、`MAX_ITER` 10_000_000 → 1_000_000（生产者自 v1 起一直写 120_000）；`deriveKeyFor` 的 PBKDF2 分支（此前完全没校验）现在与 v1 分支同口径，越界报 `backup_err_vault_kdf_iter`。
- **C9 文件头长度比较改用 Long**（`VaultCipher.decrypt`）：`12 + headerLen` 在 `headerLen = Int.MAX_VALUE` 时会溢出成负数绕过校验、随后 `copyOfRange` 抛 `IllegalArgumentException`；现用 `HEADER_PREFIX_LEN.toLong() + headerLen.toLong() >= file.size.toLong()` 比较。
- **C10 Keystore 密文最短长度**（`KeystoreCipher.decryptFromB64`）：`> IV_LEN`（12）改为 `>= IV_LEN + TAG_LEN`（28）——iv 之后至少要有 16 字节 GCM tag，截断密文不再通过校验后在 `doFinal` 抛裸异常。
- **C11 附件删除返回值与相机 MIME**（`AttachmentRepository`）：`delete()` 不再恒返回 `true`，只有本地文件已不存在（删成功或本来就没有）且行已物理删除 / 已打墓碑才返回 true；`registerCameraFile` 按文件头魔数识别 JPEG / PNG / WebP / HEIC / HEIF（`sniffImageMime`），认不出就删文件并拒绝，不再无条件写 `image/jpeg`。
- 测试：新增 `VaultHeaderBoundsTest`（12 条：PBKDF2 iter 区间边界、`Int.MAX_VALUE`、v3 PBKDF2 槽、v1 历史分支、headerLen 溢出 / 负 / 等于剩余字节 / 超剩余）、`KeystoreCipherLengthTest`（4 条）、`WebDavErrorMessageTest`（5 条）、`AttachmentCameraMimeTest`（10 条）、`RotationFormStateGuardTest`（4 条），共 35 条新测试。随本轮改动更新两处既有静态断言：`VaultKdfMigrationTest`（把 argon2id 槽头伪造回 pbkdf2 后先被 C8 区间拦下；另补 iter 填成合法值时仍解不开）、`WellnessScreenStateScopeTest`（`rootStates` 正则接受 `rememberSaveable`，`sheets` 断言改 `rememberSaveable`）。
- 门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → BUILD SUCCESSFUL；**198 个测试类 / 1555 条 / 0 失败 / 0 错误 / 1 跳过**，detekt 0、lint 0、verifySpecSync 通过。

## [v1.3.8] — 2026-12-27 · 「便宜且用户可感知」第二批：B5 / B8 / B11 / B17 / B18 / B19

接着上一批（v1.3.7）做审查 B 档里成本低、用户可感知的六项。库结构不变（`ASHKB_DB_VERSION` 仍 22）；版本 1.3.7 / 140 → **1.3.8 / 141**，README、README.en、HANDOFF-STATUS 同步。

- **B5 ViewModel 写操作统一异常护栏**：新增 `ui/WriteGuard.kt`——`ViewModel.launchWrite(label) { … }` 把写协程包进 `try/catch`：`CancellationException` 原样抛出，其余异常 `CrashLogger.recordNonFatal(ctx, "write:$label", e)` 留一条非致命日志，并经 `GlobalMessages` 弹新文案 `vm_write_failed`（「操作没有保存成功，请重试。」/ 英文同名），界面不再被 DB / IO 异常打崩。`AshkbApplication.onCreate` 调 `WriteFailures.init(this)`；各 ViewModel 的写库 `viewModelScope.launch` 改用 `launchWrite("XxxViewModel.方法")`（读流与已在内部 `try/catch` 并给出专门文案的长流程保持原样，`BackupViewModel` 经白名单豁免）。`MeViewModel.saveMedication` 改为**先把药写进库再取消旧闹钟**——保存失败时旧闹钟还在，不再「药没保存、提醒先没了」。新增 `WriteGuardTest`（5 条：抛普通异常不崩溃并提示 / 取消异常不被吞 / 全仓 ViewModel 写操作都已改用 launchWrite（含白名单反向断言）/ saveMedication 先写库后取消闹钟 / 中英文案存在）。
- **B8 主线程 IO**：`BackupViewModel.exportProfileJson` 的 `writeText` 与 `file.length()` 连同文件创建一起挪进 `withContext(Dispatchers.IO)`；`KnowledgeViewModel.exportUserEntries` 的序列化、计数、建文件、写文件整段进 IO；`BackupViewModel` 核验页的总行数改用 `DecryptedFile.totalRows`——由 `decryptAndSelfCheck` 的自校验循环顺手累加，删掉「再解析一遍整棵 JSON 树」的第二次遍历。
- **B11 档案 JSON 导入边界**（`BackupRepository`）：
  - `pickText` / `pickInt` / `pickDouble` / `pickBool` 遇显式 JSON `null` 不再落成字面量 `"null"`（v2 当空、v1 保旧值，与缺键同义）；`display_name` / `diagnosis` / `hla_b27` 改走 `pickText`，缺键不再抛裸 `JSONException`（前两者落空串，`hla_b27` 缺省 `unknown`）。
  - 枚举字段白名单 `canonicalChoice`（大小写不敏感、落 canonical 名）：`disease_stage`（`stable/controlled/flare/unknown`，旧 `active`→`controlled`）、`ui_mode`（`normal/minimal`）、药品 `med_class`（`MedClass` 全部枚举）、`route`（`oral/injection`）、`frequency`（`MedFrequency` 全部枚举）。非法值 → `backup_err_profile_json_field`（带字段名与值），导入取消、本机数据不动；空 / 缺键才用默认值（`unknown` / `normal` / `OTHER` / `oral` / `DAILY`）。
  - 药品缺 `name` → 可读提示 `backup_err_profile_json_med_name`（第 N 支），整次导入事务回滚；`name_key` 显式 null / 空白回退为小写药名。
  - `decryptAndSelfCheck` 现在要求 `manifest` 与 `tables` 的表清单**一一对应**（旧实现只遍历 manifest，tables 里多出的表既不校验行数也不校验 SHA、恢复时却会被写进主库）→ 不一致报 `backup_err_selfcheck_manifest`。
  - 新增中英文案 4 条（`vm_write_failed` + 上述 `backup_err_*` 3 条）；`BackupProfileJsonTest` 补 5 条、`CrossDeviceRestoreTest` 补 1 条（表清单不一致被拒）、`ReportImportParserTest` 补 2 条（见下）。
- **B18 化验报告按表头列名取数**（`ReportImportParser.parseLab`）：识别带「项目 + 结果」两列的表头行（中英别名，大小写 / 空白归一），按列名定位 name / value / unit / ref / mark，列序与模板不同不再错位（如「项目, 单位, 结果, 参考范围」）；没有表头时退回旧的按列位口径。新增 `parseLab_headerWithSwappedColumns`、`parseLab_englishHeaderWithoutUnitColumn`。
- **B17 知识库空头承诺**（`kb_seed_emr.json` / `en` 的 `emr-002`）：删去「药物暂停状态（medication_changes：pause，source=hospital）」与 app_link 里的 `medication_changes(pause)`——应用只写 `stop` / `schedule_change`，没有 `pause` 登记入口（`emergency_events` 登记、阈值联动、注射日发热提示真实存在，保留）。行动步骤改为「就诊后登记本次紧急事件（日期、是否就诊、医院与经过）」，中英同步。
- **B19 JAK 抑制剂命中 `itx-010` 的窗口文案**（`kb_seed_itx.json` / `en`）：JAK 药单经 `biologic` 家族键命中本条（v1.1.3 有意保留），旧文案只写 TNF 的「接种前暂停 1 个给药间隔、接种后 4 周」。现标题 / 摘要 / 适用场景 / effect / mechanism / action 覆盖两类药：TNF 抑制剂接种前暂停 1 个给药间隔、JAK 抑制剂暂停 1 周、接种后均暂停 4 周；evidence 补一行 ACR 2022 Table 5（JAK inhibitors：before 1 week / after 4 weeks）；effect 注明 FDA 标签是阿达木单抗（TNF）。匹配逻辑与 `itx-002` / `itx-015` 边界未动。`KB_SEED_VERSION` 15→16，`KbSeedVersionGateTest` 指纹表登记 16（新指纹覆盖中英 5 对种子）。
- `KNOWN-GAPS.md`：补 B11 白名单与 B17/B19 文案裁决的口径说明。
- 门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → BUILD SUCCESSFUL；**193 个测试类 / 1520 条 / 0 失败 / 0 错误 / 1 跳过**，detekt 0、lint 0、verifySpecSync 通过。两处既有测试随本轮改动同步：`MedicationInteractionChainTest` 里「旧实现的失效路径」证据测试——B19 给 itx-010 补上「JAK」文案后，旧 LIKE 路径（键含 medClass.name `JAK`）在改前种子上零命中、现在会偶然命中 itx-010，断言如实钉住当前结果并注明缘由（新实现的 JAK 判据另有用例，未动）；`SupplementUndoCancelWiringTest` 接受 `launchWrite(...)` 作为 viewModelScope 的启动方式（WriteGuard 统一入口）。

## [v1.3.7] — 2026-12-26 · 「便宜且用户可感知」一批：B9 / B10 / B12 / B13 / B16

承接审查 B 档里成本低、用户能直接感知的五项。库结构不变（`ASHKB_DB_VERSION` 仍 22）；版本 1.3.6 / 139 → **1.3.7 / 140**，README、README.en、HANDOFF-STATUS 同步。

- **B9 排期时刻解析（`ScheduleCalc.parseTimes`）**：只有 `JSONArray(raw)` 整体不是合法 JSON 才退化为空；合法数组逐元素取值，某个元素不是字符串（数字 / 布尔 / 对象 / null）只丢那一个，同组其余合法 `HH:mm` 不再被一起吞掉。`SupplementTimingTest` 补「非字符串元素只丢自己 不连坐同组合法时刻」。
- **B10 今日清单排序（`MedicationRepository.buildTodayItems`）**：待办区判定由 `!done && !skipped` 改为 `it.isSettled`——「部分服用」也算已结算，不再排到未记录槽位前面。新增 `TodaySettledSortTest`。
- **B12 趋势图阈值「含等于」（`TrendChart` / `ReportScreen` / `LabTrend`）**：`TrendChart` 新增 `thresholdInclusive = false` 参数，滑动摘要里的「超阈值 n/N 次」按 `>=` 计数（默认仍严格大于）。报告大图与各页同口径：BASDAI ≥ 4.0、疼痛 ≥ 7、收缩压 ≥ 140 传 `thresholdInclusive = true`；化验序列按 `refHighInclusive` 传递——`refHighInclusive = true`（参考范围上限闭合，等于上限仍正常）时不算超，`refHighInclusive = false` 时等于上限即算超，与 `LabBoundary` 判读一致。`LabTrend` 新增 `refHighInclusive`（取提供最新参考值那一行的口径）与 `thresholdInclusive`。新增 `LabTrendThresholdInclusiveTest`、`TrendThresholdInclusiveWiringTest`，`TrendChartAxisTest` 补含等于 / 无阈值两条摘要断言。
- **B13 PDF 长值折行（`ReportPdfWriter.kv`）**：值列按实际字宽（`PW - M - valueX`）折行——首行与标签同行，续行对齐值列，每行都走 `ensure()` 可跨页；保留值里的强制 `\n`；空值与旧版一样画一个空行。折行逻辑抽成纯函数 `wrapPdfText(value, maxWidth, widthOf)`。新增 `ReportPdfWriterWrapTest`。
- **B16 药物相互作用**：审查所说「新增药不查相互作用」不成立——新增与编辑走同一个入口（`onPrimary → vm.interactionsFor(draft)`）。但顺手修了一个真问题：编辑时草稿与药单快照里同一支药的**旧值**并存，旧键会一起参与匹配；`MedicationRepository.interactionsFor` 现在从快照里剔除 `id == med.id` 的那条。`MedicationInteractionChainTest` 补「编辑某支药时旧快照不参与相互作用核对」。
- `config/detekt/baseline.xml`：`TrendChart` 加了参数后签名变化，仅同步其 2 条既有 `LongMethod` / `CyclomaticComplexMethod` 豁免文本，未新增豁免。
- 门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → 全绿。

## [v1.3.6] — 2026-12-26 · 补剂按槽位打卡 UI + 补齐五项风险区测试

补上「补剂按槽位打卡的 UI」缺口（v1.3.1 起提醒已能按槽位撤防，但卡片仍只给整支补剂一个全天开关），并按用户点名的五个零覆盖风险区补测试。库结构不变（`ASHKB_DB_VERSION` 仍 22）；版本 1.3.5 / 138 → **1.3.6 / 139**，README、README.en、HANDOFF-STATUS 同步。

**补剂按槽位打卡（功能缺口）**
- 新增 `domain/SupplementTodayPlan.kt`：`SupplementTodaySlot(slotKey, time, status)` + `slots(sup, date, logs)`，与 `ScheduleCalc.slotsFor` 同源——有排期时刻就一槽一格（按 key 去重），没有（不提醒 / 按需 / 今天不排）则退回唯一整日格（`slotKey = null`、`time = null`）。
- `SupplementLogStatus` 新增 `loggedForSlot(logs, supId, slotKey)`（槽位自己的记录优先、取 `recordedAt` 最大者；没有则回退整日行；`slotKey = null` 只认整日行）与 `undoCoversSlot(logSlotKey, slotKey)`（撤销槽位格删本槽位行 + 整日行；撤销整日格只删整日行）。
- `TodayScreen` 与 `WellnessScreen`：补剂卡按格子渲染——带时刻的格显示计划时刻 + 三按钮（跳过 / 部分 / 已服），已记录格显示状态胶囊 +「撤销」。`TodayViewModel.checkInSupplement(sup, status, slotKey = null)` 与 `WellnessViewModel.checkInSupplement(..., slotKey = null)` 把 `slotKey` / `scheduledTime` 写入记录，不再让仓库层按「离此刻最近」去猜；`undoSupplementCheckIn(sup, slotKey = null)` 只删这一格覆盖的行并重排提醒。整日格（`slotKey == null`）仍走仓库层就近绑定，与旧行为一致。
- 测试：新增 `SupplementTodayPlanTest`（17 条：`loggedForSlot` / `undoCoversSlot` / `SupplementTodayPlan.slots`）；更新 `TodaySupplementCardWiringTest`、`SupplementPartialEntryTest`、`SupplementSkipWiringTest` 的静态断言到槽位级调用。

**风险区测试（原覆盖为零）**
- 新增 `RestoreFailureInjectionTest`（5 条）：用 SQLite 触发器在仓库自己的事务里注入真实约束错误——主库写回中途 ABORT → 整次回滚（行数 / canary 内容 / 原库 payload / 临时库清理全查）；写回后逐表摘要自证发现静默丢行 → 回滚；临时库写入阶段损坏 → 改写为 `backup_err_engine_write_failed` 且 cause 保留；`MERGE_TABLES` 写回失败同样整体回滚。
- 新增 `CrossDeviceRestoreTest`（2 条）：设备 A 真实 v3 加密备份 → 设备 B 解密自校验并采纳密钥恢复 → 库里数据与附件密文可读、B 再备份仍在同一密钥域；B 已有另一把密钥时在任何写入前被拒（`backup_err_vault_key_mismatch`），库 / 密钥 / 快照都不变。
- 其余三项核对为已有覆盖：`BackupWebdavConfigMigrationTest`（7 条）、`AttachmentCascadeDeleteTest`（4 条）、`DateProviderTest`（8 条）。
- `KNOWN-GAPS.md`：删掉「补剂按槽位打卡 UI 尚未实现」与「覆盖为零的风险区」清单，改为风险区测试对照，并记下整日旧记录对槽位的兜底口径。
- 门禁：`gradle testDebugUnitTest detekt lint verifySpecSync` → 全绿；**188 个测试类 / 1490 条 / 0 失败 / 0 错误 / 1 跳过**（v1.3.5 为 1466 条；+24 = 补剂槽位 17 + 风险区 7），detekt 0。

## [v1.3.5] — 2026-12-24 · 审查修复批次收官：恢复改走临时库 + Room 迁移链

承接 `ashkb-review-merged.md` 的 B1 / T19，把恢复路径从「当前库逐表覆盖 + 手抄回填 SQL」重构为「按备份 schema 建临时库 → 跑与老用户升级**同一条** Room 迁移链 → 原子写回主库」。库结构不变（`ASHKB_DB_VERSION` 仍 22）；版本 1.3.4 / 137 → **1.3.5 / 138**，README、README.en、HANDOFF-STATUS 同步。

- **根除 A1 复发链路（T19 / B1）**：新增 `RestoreTempDatabase`，按备份 `schema_version` 从打包的 `4.json`–`22.json` Room 导出 schema 建临时库，跑 `AppDatabase.ALL_MIGRATIONS` 升到当前版本，再由 `BackupEngine.restore` 写回主库。备份原文的双校验（行数 / SHA）留在迁移**之前**；写回后按规范化列名摘要逐表自证，任一不符整次回滚。原先手抄的三条回填 SQL（active→controlled、search_text、supplements.start_date）全部删除；`AppDatabase.backfillSupplementSchedule` 成为 `MIGRATION_21_22` 与恢复链路共用的唯一回填口径（同时兜住全新安装 v22 备份里 `start_date=''` 的情形）。
- **`SELECT *` 陈旧列缓存防护**：`BackupEngine.readTable` 改为按 `PRAGMA table_info` 显式列名查询，避免迁移链大量 `ALTER TABLE` 之后部分 SQLite 实现继续返回旧列集；`canonicalTableSha` 按列名排序，兼容迁移库与 Room 新装库列序差异。
- **端到端回归**：新增 `RestoreMigrationChainTest`（4.json–21.json 每版造真备份恢复到当前版本、三条历史回填、篡改旧备份零写入、临时库清理），`RestoreRollbackTest` / `MigrationPathProofTest` 同步更新。`verifySpecSync testDebugUnitTest detekt assembleRelease` → BUILD SUCCESSFUL，**1466 条 / 0 失败 / 1 跳过**，detekt 0。

## [v1.3.4] — 2026-12-24 · 审查修复批次续：注射日发热软提示与待问医生显式条目

承接 v1.3.3 合并审查顺延的两项：T13（注射日发热软提示，审查 B15）、T14 第二半（三条待问医生显式条目）。库结构不变（`ASHKB_DB_VERSION` 仍 22）；版本 1.3.3 / 136 → **1.3.4 / 137**，README、README.en、HANDOFF-STATUS 同步。

**临床指引**
- **注射打卡前的发热软提示（T13 / B15）**：新增 `domain/InjectionFever.kt` 与 `HealthRepository.temperatureOn`（只看所选日期的体温读数，取最高值 ≥ 38.5℃）；今日卡 / 补记卡上的注射剂（含 PRN）打卡前先弹「发热软提示」，只提示不阻断，选「取消」不写打卡、选「仍然记录」回到原打卡路径（排定注射选部位 / PRN 直接记录）。提示状态放在根级 `TodayScreenStateScope`，保证弹层路由下仍可显示。新增 `InjectionFeverPromptTest`。
- **三条显式「待问医生」条目（T14 第二半）**：`kb_seed_edu.json` 与 `en/kb_seed_edu.json` 各追加 `edu-ask-001`（生物制剂漏针补注窗口，App 默认 48h / 可设 24/48/72h）、`edu-ask-002`（生物制剂与活疫苗停药窗口，引自 ACR 2022 通用表格）、`edu-ask-003`（化验参考与预警阈值，ESR 20 / CRP 8 / 38.5℃ / BASDAI 4.0 为通用兜底）；全部 `SYS` 层级、明确「AI 整理 · 未经临床复核」、每条 3 条可直接照做的动作。种子总量 48 → 51，`KB_SEED_VERSION` 14 → 15（中英指纹同步登记）。新增 `DoctorQuestionSeedTest` 4 条守卫。

## [v1.3.3] — 2026-12-24 · 审查修复批次：数据安全、提醒可靠性、临床指引与文档卫生

把 `ashkb-review-merged.md` 的合并审查落地为代码：T01–T12、T14 第一半、T15–T17 已完成；T13 与 T14 第二半顺延到 v1.3.4；T18（通知药名，D1 保持明文）、T19（恢复改走临时库，大工程）不做。库结构不变（`ASHKB_DB_VERSION` 仍 22）；版本 1.3.2 / 135 → **1.3.3 / 136**，README、README.en、HANDOFF-STATUS 同步。

**数据安全**
- 恢复旧备份时回填 `supplements.start_date`（空串会让每月 / Q2W 排程解析不出锚点），并给当前库 NOT NULL / 无默认值的列补位——旧备份缺列不再导致整次恢复失败（A1）。
- `21→22` 迁移补升级实证（B2）；档案 JSON 导入后重建计划槽位（A7）。
- 恢复成功后给远端附件清理开 24 小时保护期（`AttachmentOrphanGrace`），刚恢复时不会把备份之后新增的附件误判成孤儿删掉（A8）。
- 报表 overview 在一个事务内读，读到同一快照（A9）；打卡不再整行覆盖 `Medication`，注射部位改走 `updateInjSite`、只改本次变动的列（A10）。
- 备份轮换加最少保留份数：日期窗口之外无条件保留按文件名时间最新的 3 份（`WebDavClient.rotationKeep` / `MIN_ROTATION_KEEP`），时钟回拨或系统时间错误时不再把远端备份整批 DELETE（B3 / T17）；新增 `BackupRotationKeepTest` 5 条（含「远端 5 份、时钟回拨 1 年 → 仍留最近 3 份」）。

**提醒可靠性**
- 升级链下一级时刻改为 `max(原定, now) + 步长`（A2）。
- `BootReceiver` 改为复用 `AshkbApplication.rescheduleAllChains` 的启动编排（A5）。
- 运动提醒同时排 today + tomorrow（A4）。
- 全屏强提醒写入完成后再关闭，协程改用 `lifecycleScope`（A6）；打卡成功后取消该槽位后续的升级重查闹钟与 snooze（B6）。

**临床指引**
- 漏服指引改为按完整时间戳计算（跨零点不再误判 / 静默消失），注射「超窗」分支可达（A3）。
- 注射漏服补注窗口可配置（24 / 48 / 72 小时，默认 48，D5），设置页即时生效。
- 知识库种子条目在列表与详情常驻「AI 整理 · 未经临床复核」标签，详情另补一句说明；个人条目不打此标签（T14 / D4）。

**工程与发版**
- `tools/verify-doc-hygiene.ps1`：存为带 BOM 的 UTF-8（PowerShell 5.1 可解析）；DB 版本从 `AppDatabase.kt` 的 `ASHKB_DB_VERSION` 读取（不再硬编码 22）；白名单去掉已删除的 `HANDOFF.md`；`KNOWN-GAPS.md` 入 inner 仓库，指针不再悬空（C16）。PS 5.1 与 pwsh 7 均 exit 0。
- 新增测试：`BootReceiverTest`、`SlotCancelFutureTest`、`CheckInPartialUpdateTest`、`ReportOverviewSnapshotTest`、`AttachmentOrphanGraceTest`、`KbAiLabelGuardTest` 等。
- 门禁：`verifySpecSync testDebugUnitTest detekt assembleRelease` → BUILD SUCCESSFUL，**182 类 / 1450 条 / 0 失败 / 0 错误 / 1 跳过**，detekt 0；`tools/verify-doc-hygiene.ps1` 在 PS 5.1 与 pwsh 7 均 PASS（0 violations）。

## [未发布] — 2026-12-03 · 时钟回拨后 BASDAI 残留闹钟不再跨重排存活（B-8 真机发现）

不动版本号与库结构（仍 1.3.2 / 135）。来源：§7-B 第 8 条真机验收——改时钟 / 换时区触发 `ACTION_TIME_CHANGED` 整批重建，`BasdaiReminderScheduler.cancelAllFuture` 原实现只按「新算 dueDate」的 requestCode 取消（老 dueDate 残留由 `BasdaiReminderReceiver` 触发时验真丢弃），回拨窗口内会出现同一时刻两条 PendingIntent（真机实测 `12-04 20:00` 两条并存：旧 `(due=12-02, esc=2)` 与新 `(due=12-04, esc=0)`）。残留不会重复弹通知，但白留一次精确唤醒。

- **取消范围改为「日期窗」扫掠**：`BasdaiReminderScheduler.cancelAllFuture` 由「只取消 `nextDueDate` 的 0..MAX_ESCALATION 三档」改为扫 `[min(today,due)-MAX_ESCALATION, max(today,due)+MAX_ESCALATION]` 每日 0..MAX_ESCALATION 全部 requestCode——闹钟尚在册即 fire 未过点，故所有可能残留的 dueDate 必落在 `today-MAX_ESCALATION` 之后；窗口两侧各含 escalation 上界，扫荡不漏。
- **新增回归测试** `BasdaiReminderSchedulerTest`：`dueDate 前移后重排 不残留旧 dueDate 落在同一时刻的闹钟`——第一轮 due=12-02 排 3 档，第二轮时钟推进一天 due=12-03（12-03 20:00 已过点），断言只剩 12-04 / 12-05 两条。旧实现在该用例下必然失败（残留 `(12-02, esc=2)`），属真红测。
- 门禁：`testDebugUnitTest detekt assembleRelease` → BUILD SUCCESSFUL，**175 类 / 1415 条 / 0 失败 / 1 跳过**，detekt 0。真机（Xiaomi 模拟时钟回拨后恢复）装新包验证：Basdai 只剩 `12-04 20:00`、`12-05 20:00` 各一条，同刻两条已随安装重建扫清。
## [未发布] — 2026-12-03 · 底部 dock 与页面切换的「连续性」动效（U-01 / U-02）

不动版本号与库结构（仍 1.3.2 / 135、`ASHKB_DB_VERSION` 22）。来源：`docs/ASHKB UI 连续性动效 · Android落地任务卡.md`（Kubai《999 个小技巧》015 期「连续性」+ 011 期节奏表）。只改 `ui/AppShell.kt` 一个文件。

- **U-01 dock 选中胶囊不再瞬切**：选中底色与图标色由「`if (selected)` 直接换值」改为 `animateColorAsState(tween(Motion.FastMs, EaseOut))`，150ms 落位——015 期的判据是「用户点到的元素不消失重来，而是过渡成下一个状态」，标签栏是最便宜的一处。**未选中目标取 `primaryContainer.copy(alpha = 0f)` 而不是 `Color.Transparent`**：Compose 的 Color 插值走 Oklab，插到透明黑会在中段先脏成灰再淡出，dock 底下是玻璃会看得见；保持同一 RGB 只动 alpha 才是干净淡出。
- **U-02 进/出不再共用一条曲线**：`enterTransition` 由 `fadeIn(tween(250))` 改 `fadeIn(tween(250, EaseOut))`，`exitTransition` 由 `fadeOut(tween(250))` 改 `fadeOut(tween(150, EaseIn))`——出比进短 100ms，按 011 期节奏表 ease-out 入场 / ease-in 退场。三处无障碍语义（`selectable(role = Role.Tab)`、`contentColor`、`containerColor`）与守卫测试字符串一字未动。
- **不做的事**：不上 spring/overshoot（胶囊是大面板底色，回弹会读成抖）；不动 `Dimens.kt` 的 `Motion` 定义；不做整块滑动指示器（那要重写 dock 结构，另批）；`SharedTransitionLayout` 一类的共享元素**本批不做**——知识库详情是独立 window 的 `Dialog`、报表展开是 `ModalBottomSheet`，`sharedBounds` 跨不过 window 边界，要先改「详情路由化」才有意义。
- 门禁：`testDebugUnitTest detekt lintDebug verifySpecSync` → BUILD SUCCESSFUL，**175 类 / 1414 条 / 0 失败 / 0 错误 / 1 跳过**，detekt 0，verifySpecSync 通过。**真机（Xiaomi 2410DPN6CC，Android 17，无线调试）装 release 包后逐帧实测**：dock 选中胶囊 150ms 内 9 帧单调落位、旧胶囊沿同色系淡出（绝无「先脏成灰再淡出」的中间态，`copy(alpha=0f)` 设计生效）、无过冲回弹，EaseOut 形状可辨；页面切换进/出交叉淡化 ~310ms 与 250/150ms 设计一致；系统「移除动画」（三项 scale=0）下选中态 1 帧瞬切到位。过渡证据见任务卡执行记录的 GIF。

## [未发布] — 2026-12-03 · 走查三处小瑕疵（报表换行 / 化验单位占位 / 备份注释）

- **报表概览的完成度拆分不再把数字撕成孤行**：`DoseCompletionBlock.DoseRateSummaryRow` 原先把「完成 20 · 部分 1 · 跳过 7 · 未记录 0（共 5 剂计划）」塞进 `WeightedTrailingRow` 的正文列（整行宽 − 90dp 环 − 徽标），窄屏只剩一百多 dp，真机折成「跳过」/「7」两行。现在环形/百分比与「达标」徽标独占一行，拆分文案改走整行宽度，并在「未记录」前显式换行（`dose_completion_plan_breakdown` 中英两侧同改）。
- **无单位化验项不再显示成「0.7 - 偏低」**：导入侧用 `-` 占位「没有单位」，`LabValue` 却把它当单位拼上。新增 `CheckupLabImaging.displayUnit()` 只清空串与 `-`/`—` 纯占位（`mg-` 这种怪单位原样保留），数值行与参考区间行共用；新增 `LabUnitDisplayTest` 2 条。
- **备份注释纠偏**：`BackupRepository.exportProfileJson()` 的 KDoc 仍写「20 个字段只导 15 个 / `ui_mode`、`minimal_since` 不导出」，实际 v1.2.11（A04）起两者已导出 → 更正为「导出 17 个，不导 `id`/`created_at`/`updated_at`」。
- 门禁：`testDebugUnitTest detekt assembleRelease` → BUILD SUCCESSFUL，**174 类 / 1409 条 / 0 失败 / 0 错误 / 1 跳过**，detekt 0。真机目视待设备上线（与上一批知识库重设计一起看）。
## [未发布] — 2026-12-03 · 今日时间表按当日排程过滤（§7-B 真机发现）

- **真 bug：营养页「今日服药 / 补剂时间表」把非给药日的药也列进「今日」**。真机首页写「按当前用药方案，今天不是用药日」，同机营养页却列 `20:00 依那西普`（BIW，周三无槽位）+ `07:00 维生素 D3`。根因：`ui/wellness/WellnessScreen.kt` 的 `mergedTimeline()` 只按 `ScheduleCalc.parseTimes(raw)` 展平 `takeTimes`，不看今天是不是给药日。现在改为对药与补剂统一走 `ScheduleCalc.slotsFor(spec, today)`——也就是首页「今日卡」判有无槽位的同一个函数，两张卡同一口径；PRN 返回空、注射取首选计划时刻、非法时刻继续丢弃不抛异常。
- 日期来源改为可观察：`WellnessViewModel.todayFlow`（`dateProvider.today`，受系统跨日/时区广播驱动）替代一次性 getter `vm.date`，`remember(medications, supplements, today)` 保证跨零点后表会刷新。
- 测试：新增 `app/src/test/java/com/ashkb/app/ui/wellness/WellnessTimelineDateTest.kt` 4 条——BIW 非给药日不出现/给药日出现、Q2W 周期日才出现、每日药与补剂按时刻合并排序、PRN 不靠 `takeTimes` 漏进今日表。
- 门禁：`testDebugUnitTest detekt assembleRelease` → BUILD SUCCESSFUL，**173 类 / 1407 条 / 0 失败 / 0 错误 / 1 跳过**，detekt 0，release 包 5673687 B。真机覆盖安装待设备重新上线（本轮 adb 已找不到设备）；新 UI 与时间表仍需真机目视核对。
## [未发布] — 2026-12-03 · 知识库文案卫生 + 结果卡片/筛选页重设计

不动版本号与库结构（仍 1.3.2 / 135、`ASHKB_DB_VERSION` 22）。

- **种子文案卫生（面向患者）**：`kb_seed_{edu,itx,fdg,emr,exc}.json` 与 `assets/en/` 同名 5 份共 60+ 处替换：去掉 `**…**`、`✅`、`⚠️` 等 Markdown/校对符号；把 `checkup_items`、`profile.smoking`、`vaccine_records.type=live`、`R25 doctor_confirm`、`v1.1.3 批次 19 · J-3`、条目互引编号、维护者裁决等内部标识改成患者能懂的说法；英文侧同义改写且不引入中文。渲染字段（标题/摘要/来源/处置/证据/备注）复扫 0 违规；不渲染的内部键（`app_link`、`applicable_scene`、`effect`、`mechanism`）保留原样。
- 种子内容变了 ⇒ `KB_SEED_VERSION` 13 → 14，并在 `KbSeedVersionGateTest` 登记新指纹；新增 `KbSeedCopyHygieneTest` 两条守卫（禁用符号 + 渲染字段内部标识），zh/en 对等门与受保护键门继续通过。`MedicalRulingSeedTest` 的 J-3 断言按新文案改成核对「资料没解释差异 + 没有改分期表」，裁决事实不变。
- **知识库列表页**：搜索框换成灰底搜索条（放大镜 + 有内容时 × 清空），分类 chips 收紧到 36dp，备注/我的条目计数合并一行；卡片标题升到 `titleMedium`、摘要压到 2 行、状态胶囊只留状态点，底部证据等级改成描边小徽标 + 来源名。`FilterChips` 增加 `dense` 开关（仅知识库使用）。
- **条目详情卡片**：`AlertDialog` 换成 90% 高的底部抽屉——抓手条、类别徽标 + 关闭、大标题 + 状态胶囊、细分隔线分出「摘要 / 我的备注 / 处置与建议 / 依据与出处」、圆形序号的处置列表、竖线引用块、底部常驻编辑/删除/关闭。备注编辑状态机、渲染白名单与全部文案键不变；`Icons.Rounded.OpenInNew` 换 `AutoMirrored` 消除废弃警告。
- 门禁：`testDebugUnitTest detekt` → BUILD SUCCESSFUL，**172 类 / 1403 条 / 0 失败 / 0 错误 / 1 跳过**；`assembleRelease` BUILD SUCCESSFUL（5,673,687 B）。release 已覆盖安装到真机 1.3.2，但当时手机锁屏，**新 UI 尚未截图核对**，留待晚间真机确认。
## [未发布] — 2026-12-02 · 独立审查（v1.3.2 基线）§4.1：恢复失败时回滚本次采纳的 vault key

代码改动，不动版本号与库结构（仍 1.3.2 / 135、`ASHKB_DB_VERSION` 22）。来源：`ashkb-code-review.md`（基线 `main@2af579a`、v1.3.2）§4.1，报告评级「高（静默失败）」。

- **§4.1（高·静默失败）双校验失败时不回滚新采纳的 vault key**：`BackupRepository.restore()` 在写库前采纳备份携带的 vault key（换机恢复能解开附件的唯一入口），但旧实现只有 `catch` 分支回滚它；`BackupEngine.restore()` 双校验失败时是**正常返回**（`rowsOk=false`，事务整体回滚，不抛异常），于是最需要回滚的那条路径恰好不回滚——本机 key 停在备份那把上，之后本机备份/附件都落到新密钥域，原设备的备份再进来一律 MISMATCH（`VaultKeyDomain`），`generate()` 又拒绝覆盖，App 内没有清除出口，只能清应用数据。现在在 `verify` 之后显式判 `!verify.rowsOk` 并退回本次采纳的 key，与 `catch` 分支共用 `rollbackAdoptedKey()`：内部只用 `rollbackAdoptionIfCurrent`（当前 key 逐字节相等才移除，不误删恢复期间被别的流程换上的 key），回滚本身失败被吞掉，不覆盖真正的失败原因。采纳时机、异常类型与用户可见文案全部不变，`BackupViewModel` 仍按 `rowsOk` 走既有的「校验未通过」分支。
- **可测性注入（仅测试，生产不传）**：`BackupRepository` 构造器新增两个带默认值的参数——`vaultKeyStore: VaultKeyStore? = null`（默认仍 `VaultKeyStore(context)` → AndroidKeyStore，理由同既有的凭据加解密注入：Keystore 在 JVM 上必然抛 `AndroidKeyStore not found`）与 `db: AppDatabase = AppDatabase.get(context)`（默认即生产单例；注入 `db` 是因为 Robolectric 的 legacy SQLite 影子把连接绑到线程，Room 默认多线程 Executor 下恢复会撞 `Illegal connection pointer`，与 `AttachmentRepository` 已有的注入口同因同口径）。`attachments` 改为 `AttachmentRepository(context, db)`，对象图与生产完全一致。
- 测试：新增 `app/src/test/java/com/ashkb/app/data/repo/RestoreVaultKeyRollbackTest.kt` 3 条——双校验失败退回本次采纳的 key（`KeyState.ABSENT`）、恢复成功保留采纳的 key（`PRESENT` 且与备份 key 逐字节相同）、本次未采纳（`VaultKeyDomain.PROCEED`）时失败不得删除本机已有 key。**变异验证**：临时把 `if (!verify.rowsOk) rollbackAdoptedKey(...)` 换成 `Unit` 后该用例实测 `AssertionError` FAILED，恢复实现后转绿——证明它咬住的是这条路径，不是空断言。
- 门禁 `testDebugUnitTest detekt verifySpecSync --no-daemon --rerun-tasks` → BUILD SUCCESSFUL，**171 类 / 1401 条 / 0 失败 / 0 错误 / 1 跳过**，detekt 0、verifySpecSync 通过。
- 边界：未上真机。结论来自 Robolectric 单测与静态门禁；「换机恢复 → 校验失败 → 再用原设备备份恢复成功」的端到端仍待手机返修后验证（与 §7-B 的既有真机欠账同批）。


## [v1.2.20] — 2026-11-22 · 工程健康合集：独立审查八项修复 + 四阶段依赖升级 + Lint 清零 + CI 提速

> 本版不含新功能，全部是工程质量与安全加固。**未真机验证**：手机自 2026-11-21 起送修，本版只有 JVM 单测、lint、detekt 与静态门禁（168 类 / 1373 条 / 0 失败 / 0 错误 / 1 跳过）。真机回归（targetSdk 36 / Compose 1.11 / Kotlin 2.2 的行为变化、锁屏强提醒观感、WebDAV 跳转服务器端到端）留到手机返修后。版本号 131 → 132，库结构不变（`ASHKB_DB_VERSION` 仍 21）。

下面各节按开发顺序逆序排列，每节独立成条：

### 2026-11-22 · 独立审查修复（收官）：Argon2id 读侧上界收紧 + WebDAV 禁止跟随重定向

代码改动，不动版本号与库结构（仍 1.2.19 / 131、`ASHKB_DB_VERSION` 21）。来源：`ASHKB-独立审查报告-2026-11-22.md`（基线 `18b35e0`）的 F7 与 S1 —— 报告里标为「待验证」的两项，本轮都落了实现。

- **F7（中低）Argon2id 读侧参数上界偏宽**：备份密钥槽头的 `m` / `t` / `p` 由文件自带，读取侧原先允许 `m ≤ 256 MiB`、`t ≤ 16`、`p ≤ 8`，远宽于本机写出的 `m=19,456 KiB / t=2 / p=1`。恶意或畸形槽头能让一次恢复申请 256 MiB 内存并跑 16 遍派生，低端机直接 OOM；更糟的是 Argon2id 工作区分配超限抛的是 `OutOfMemoryError` 而不是可读的 `VaultException`，等于闪退而不是「提示文件损坏」。现在上界改为**生产者参数的两倍**（`ARGON2_PARAM_MAX_MULTIPLIER = 2` → `m ≤ 38,912 KiB`、`t ≤ 4`、`p ≤ 2`），下界 `m ≥ 8,192 KiB` 不变。校验点本来就在分配内存之前（`argon2ParametersOrThrow`），所以只改上界即生效；真实备份（v1.2.13 之后写出的）永远落在区间内，兼容性不受影响。
- **S1（待验证）WebDAV 重定向与 Basic 凭据跨主机**：`HttpURLConnection` 默认 `instanceFollowRedirects = true`，而请求发出前就已经把 `Authorization: Basic` 挂到头上；服务器回一个 302，客户端就自己带着凭据去访问 `Location`。跨主机时 JDK/Android 会剥掉该头，但**同一主机的路径跳转仍带着凭据**——而 WebDAV 基址是用户手填的，不能假设「跳过去的地方」就是他填的地方。现在 `WebDavClient` 显式 `instanceFollowRedirects = false`，并把 `mkcol` / `propfind` / `put` / `get` / `delete` 五条读响应码的路径统一过 `rejectRedirect()` 闸门，3xx 一律报错并复用既有文案 `backup_err_dav_3xx`（提示改填最终地址），不再静默跟随。
- 测试：`VaultKdfMigrationTest` +4 条（把「上界 = 生产者值的两倍」这个设计决定钉死，以及内存 / 并行度 / 遍数各「刚超过上界即被拒绝」）；新增 `WebDavRedirectGuardTest` 3 条（3xx 边界分类不摇摆、源码里确实关掉了自动跟随、每个读响应码的方法都过闸门）。守卫测试用源码断言（与本仓 `KbTierLabelGuardTest` / `VerticalScrollInventoryTest` 同风格），**不能替代真机联调**：真实跳转服务器上的端到端行为仍待验证。
- 门禁 `testDebugUnitTest detekt lintDebug verifySpecSync --no-parallel` → BUILD SUCCESSFUL；**168 类 / 1373 条 / 0 失败 / 0 错误 / 1 跳过**；lint 0 issue、detekt 0（79 B）、verifySpecSync 通过；版本与库结构均未动（仍 1.2.19 / 131、`ASHKB_DB_VERSION` 21）。
- 至此独立审查报告的 **F1 / F4 / F3 / F6 / F2 / F5 / F7 / S1 八项全部落地**；报告里剩下的只有 **S2 真机回归**（targetSdk 36 / Compose 1.11 / Kotlin 2.2 的行为变化），需等手机返修。

### 2026-11-22 · 独立审查修复（续）：锁屏强提醒药名隐私 + 崩溃日志写盘串行化

代码改动，不动版本号与库结构（仍 1.2.19 / 131、`ASHKB_DB_VERSION` 21）。来源：`ASHKB-独立审查报告-2026-11-22.md`（基线 `18b35e0`）的 F2 与 F5。

- **F2（中）锁屏全屏强提醒直接显示药名与剂量，无隐私开关**：末级强提醒用 `fullScreenIntent` 拉起全屏页盖在锁屏上，原实现把「药名 + 剂量」明文画在最显眼处——生物制剂等对 AS 患者等于自曝病情。现在新增「我的 → 提醒设置 → 锁屏强提醒显示药名」开关（`ReminderConfigRepository.strongReminderShowMedication()`，prefs `reminder_config` / `strong_reminder_show_medication`）。**默认显示**（保持末级强提醒「是哪种药漏服了」的即时信息，不擅自改变既有行为），由用户按自身暴露风险显式关闭；关闭后全屏页只写「该服药了」，强提醒通知标题也换成不带药名的「请立即处理用药」。口径与「锁屏紧急信息卡」刻意不同（后者默认关，因为那是「要不要出现卡片」）。打卡不受影响：全屏页与通知的动作按钮都按 Intent 里的 `med_id` 写回，不依赖文案。
- **F5（低）非致命留档并发写竞态**：`CrashLogger.recordNonFatal` 每次调用都在 `Dispatchers.IO` 多线程池上起独立协程，落盘是「读现有内容 → 拼接 → 写回」三步；两个失败同时发生会读到同一份旧内容各自写回（**丢记录**），或两次 `appendText` 交错（内容半截）。现在 `ioScope` 改为 `Dispatchers.IO.limitedParallelism(1)`，并加一把 `ReentrantLock` 覆盖三处写盘：后台追加、`takeLast` 的读并清空、崩溃线程上的致命日志写入（用 `ReentrantLock` 而非协程 `Mutex`，因为崩溃线程那条路是非挂起的）。
- 测试：新增 `StrongReminderPrivacyTest`（6 条，纯函数口径）、`ReminderConfigStrongPrivacyTest`（4 条，默认值与往返）、`CrashLoggerConcurrencyTest`（2 条，8 线程 × 5 条并发不丢不重、`takeLast` 读走并清空）。门禁 `testDebugUnitTest detekt lintDebug verifySpecSync --no-parallel` → BUILD SUCCESSFUL，**167 类 / 1366 条 / 0 失败 / 0 错误 / 1 跳过**，lint 0 issue、detekt 0（79 B）、verifySpecSync 通过。
- 本轮边界：普通与升级提醒的**通知栏**标题仍带药名（不在锁屏路径上）；F7 Argon2id 读侧上界、S1 WebDAV 重定向与 Basic 凭据跨主机、S2 真机回归仍未做。

### 2026-11-22 · 独立审查修复：附件路径约束、恢复密钥回滚、WebDAV 上限对齐与文档漂移

代码与文档改动，不动版本号与库结构（仍 1.2.19 / 131、`ASHKB_DB_VERSION` 21）。来源：`ASHKB-独立审查报告-2026-11-22.md`（基线 `18b35e0`），按项目自身威胁模型「诱导用户导入攻击者提供、口令已知的备份」评级。

- **F1（高·条件触发）附件本地文件名无路径约束**：`checkup_attachments.file_name` 来自备份属外部输入，此前只有远端路径校验、本地零校验，`File(dir, fileName)` 可被 `../../databases/ashkb.db` 拼出附件目录之外——v2 备份（`backupKey == null` 直接放行）可删任意私有文件，新机采纳攻击者密钥后可读+写+删。现在恢复侧在 `beginTransaction` 之前按 `catt-<纯数字>.<1–5 位字母数字>` 白名单整体拒绝（`backup_err_engine_bad_attachment_name`，零写入）；`AttachmentRepository.fileOf()` 增加安全单段校验与 canonical 父目录复核，不合法退化为永不创建的占位文件；`importFromUri` 扩展名过滤为非字母数字。
- **F4（低中）恢复失败不回滚新采纳的 vault key**：在写库前采纳备份密钥是必要的（否则 pre-restore 快照无密钥可加密），但旧实现丢弃 `adoptIfAbsent` 返回值，写库失败后库回滚、密钥留下 → 本机被锁进错误密钥域，后续恢复一律 MISMATCH 被拒、`generate()` 拒绝覆盖且 App 内无清除出口。现在记录本次采纳的 key，失败时 `VaultKeyStore.rollbackAdoptionIfCurrent()` 精确回滚；pre-restore 快照的导出/加密/写盘一并纳入同一 `try`。
- **F3（中低）本机 64 MiB 与 WebDAV 6 MiB 上限不对称**：6–64 MiB 备份「传得上去、取不下来」，且回读超限时 `upload()` 只覆盖 SHA 不匹配分支 → 远端留孤儿。现在新增 `WebDavClient.BACKUP_RESPONSE_LIMIT = BackupEngine.PICK_LIMIT_BYTES`，`download()` 与上传回读都用它；回读任何失败先清远端再抛。`BINARY_RESPONSE_LIMIT` 保持 6 MiB。
- **F6（低）文档-代码漂移六处**：`AppDatabase` 版本史补 20→21（`supplements.daily_max_unit`）；README 的 PBKDF2→Argon2id、Room v20→v21、单测「近 900 条」→「1300+ 条」；`Color.kt` 的 `minSdk = 26`→31 并改写理由；`GlassSheet` KDoc 与纯透传实现对齐；`BackupPasswordRules` 改 Argon2id 口径、删「136 ms」。
- 测试：`AttachmentPathTest` +3（18 条）、`RestoreRollbackTest` +2（6 条）、新增 `VaultKeyStoreTest`（6 条）、`BackupPickLimitTest` +1。门禁 `testDebugUnitTest detekt lintDebug verifySpecSync --no-parallel` → BUILD SUCCESSFUL，**164 类 / 1354 条 / 0 失败 / 0 错误 / 1 跳过**，lint 0、detekt 0、verifySpecSync 通过。

### 2026-11-22 · 文档快照去自引用、体积报告回写与旧候选销账

纯文档改动，不动代码、不改版本号与库结构。

- `HANDOFF-STATUS.md` / `NEXT-SESSION.md`：当前状态不再写死工程 HEAD（避免文档提交本身让 HEAD 落后一个提交），改为「代码基线 `2a2934b`，HEAD 以 `git log -1 --oneline` 现查为准；发布基线 v1.2.19 / `eea5705`」；§7-B 补入时钟回拨 / 跨时区提醒重放的真机待验项。
- `docs/v1219-dependency-r8-size-audit.md`：正文数字全部回写为四阶段升级后的 release 构建：APK 5,572,961 B、`classes.dex` 4,153,824 B（74.54%）、`resources.arsc` 1,099,088 B（19.72%）、R8 映射 4,940 类、aapt2 资源 2,095 项（`string` 1,886）；升级前数字不再作为当前值出现。
- `HANDOFF-STATUS.md` §7-D 第 10 条：药单 `endDate` UI、通知点击深链、R5 不同 vault key 换机恢复、detekt 基线收缩逐条写明「不做 / 已覆盖 / 重开条件」，旧候选不再挂账。

### 2026-11-22 · 旧候选销账与文档对齐

纯文档改动，不动代码、不改版本号与库结构。

- `HANDOFF-STATUS.md`：维护者拍板 R16 批量 CSV/JSON 导入「不做、正式关闭」（v3 需求表未继承）、趋势页方案 B「不做、保持方案 C 现状」；§3.2 与 §7-A 同步，§7-B 的 restoreMutex 标为已通过、WebDAV 20 MB 标为仅剩取回侧待验，§0 时点快照 / 工作树 / 单测 / 构建 / GitHub Latest 五行更新到当时的工程 HEAD `5fafca9`（后续文档提交不再写死 HEAD）。
- `docs/v1219-dependency-r8-size-audit.md`：§0 补记四阶段升级后的 APK 5,572,961 B 与三次中间值，旧数保留为基线方法学示例。
- `NEXT-SESSION.md`：标题 / 当前状态 / 门禁基线与「已拍板关闭」同步到当时的工程 HEAD `5fafca9` 与两项裁决。

### 2026-11-21 · 文档卫生：可靠性证明归档、未取证标注与接手状态更新

纯文档改动，不动代码、不改版本号与库结构。

- `HANDOFF-STATUS.md`：在 §7-D 补记原 M0 两条已结清——`RestoreRollbackTest` 4 条（恢复失败必回滚、篡改 / 更高 schema / 未知表均零写入）与 `MigrationPathProofTest` 15 条（v8 旧行回填 + 源码守卫；真实变异探针删除回填后 2 fail），提交 `ceef94f`、CI [run 44564676217](https://github.com/weante/ashkb/actions/runs/44564676217) success；同时把 §0 时点快照、工作树、单测、构建、GitHub Latest 五行从 v1.2.13/v1.2.15 的旧口径更新到「发布基线 v1.2.19 / 当时的工程 HEAD `2a2934b`（未发版）」。
- `docs/v1215-acceptance/results.md` 与 `SUMMARY.md`：把报表 Error 态、2× 待服药折行、输入弹层键盘遮挡、20 MB 附件取回侧、演练文案取证五项逐一标注「**待手机返修后**」；设备自 2026-11-21 起送修，本机无 emulator / system image，不把「无法判定」写成「通过」。
- `NEXT-SESSION.md`：标题、当前状态与「续作线索」重写到当时的工程 HEAD `2a2934b`，补齐 lint 清零、CI 提速、四阶段依赖升级、可靠性测试与真机遗留项；保留旧探针 `.probe-mig.py` 与 Devin 邀约的「不要重做」提醒。

### 2026-11-21 · 依赖升级第 4 步：Room 2.8.5 + Kotlin 2.2.20 + KSP2

四阶段依赖升级的最后一步。三处版本同时上调，只动构建配置与一处测试适配，产品代码未改。

| 依赖 | 旧 | 新 |
|---|---|---|
| Kotlin（含 Compose 编译器 / serialization 插件） | 2.0.20 | **2.2.20** |
| KSP | 2.0.20-1.0.25 | **2.2.20-2.0.4** |
| Room（runtime / ktx / compiler / testing） | 2.6.1 | **2.8.5** |

### 配套修复

- `MigrationPathProofTest` 在 Room 2.8 下 14 条迁移用例报 `IllegalArgumentException: This driver is configured to open a database named ... but ... was requested`：Room 2.8 的 `SupportSQLiteDriver` 要求**库名与传给 `createDatabase` 的字符串完全一致**，而旧代码传的是相对名，helper 实际打开的是绝对路径。改成统一用 `targetContext.getDatabasePath(name).absolutePath` 后全绿；生产迁移本身没问题。
- `detekt` 仍是 1.23.7（Maven Central 上 1.23.8 是最后一版），实测与 Kotlin 2.2.20 兼容，暂不换 detekt 2.x。
- Kotlin 2.2 新增 `KT-73255`（注解默认目标将来会同时应用到字段）等编译告警，均为警告不影响构建；未逐个加 `@param:`，避免机械改写。
- 本地把 lint、单测、打包放在**同一次 Gradle 调用**且 `org.gradle.parallel=true` 时，`lintAnalyzeDebugUnitTest` 会因 KSP 生成的 release Java 文件被并发重写而 `FileNotFoundException`。CI 已把三条检查拆成独立 job，不受影响；本地验证请分开跑或加 `--no-parallel`。

### 验证

- `testDebugUnitTest`：163 类 / **1342 条 / 0 失败 / 0 错误 / 1 跳过**；`detekt`：0（79 字节空报告）；`verifySpecSync` 通过（版本仍 1.2.19 / 131，库仍 21，schema 目录零改动）。
- `lintDebug`（单独跑、`--no-parallel`）**0 issue**；`assembleRelease` + `assembleDebugAndroidTest` BUILD SUCCESSFUL。
- release APK **5,572,961 B**（升级前 5,568,309 B，+4,652 B ≈ +0.08%）。

### 未做

- 真机回归（手机维修中）：Kotlin 2.2 编译器与 Room 2.8 运行时行为、Compose 1.11 滚动/弹层/焦点仍需实机确认；未 bump 版本号、未发版。

### 2026-11-21 · 依赖升级第 3 步：Compose BOM 2024.09.03 → 2026.06.01

按四阶段排期做第 3 步：Compose 全家桶升到当前工具链能承载的最新稳定 BOM。

| 项 | 旧 | 新 |
|---|---|---|
| Compose BOM | 2024.09.03 | **2026.06.01** |
| Compose UI / Foundation / Runtime / Animation | 1.6.x | **1.11.4** |
| Material3 | 1.2.1 | **1.4.0** |
| material-icons-extended | 1.6.x | **1.7.8** |

**为什么不取最新的 2026.11.01**：实测 2026.08.00 / 2026.09.00 / 2026.11.01 的 AAR 要求 `compileSdk 37` 与 AGP 9.1.0（当前是 36 / AGP 8.13.2），2026.06.01 是现工具链能编译通过的最新版。再往上必须另做一次 AGP 9.x + SDK 37 工具链升级，风险量级不同，未在本步做。

**配套修复（23 条 lint error，改代码不豁免）**：新 Compose lint 增加 `LocalContextGetResourceValueCall` —— 配置变更后 `LocalContext.current.getString()` 不会失效，可能显示旧语言文案；本 App 支持应用内切语言，属真实风险。7 个文件的 23 处改为 `LocalResources.current`（回调中取字符串）或 `stringResource`（组合内），涉及备份/恢复、附件归属、紧急卡、知识库导入导出、化验耐受、提醒自检。

**验证**
- `testDebugUnitTest detekt lintDebug verifySpecSync assembleRelease assembleDebugAndroidTest` → **BUILD SUCCESSFUL**；单测 **163 类 / 1342 条 / 0 失败 / 0 错误 / 1 跳过**；lint **0 issue**；detekt **0**；`verifySpecSync` 通过（版本号仍 1.2.19 / 131，库结构仍 21）。
- release APK **5,568,309 B**（旧 BOM 为 5,247,592 B，**+320,717 B ≈ +6.1%**，新运行时的体积成本）。
- Kotlin 编译只剩既有 deprecation 告警（`AutoMirrored` 图标、`ScrollableTabRow`、`LocalClipboardManager`、`KeyboardOptions` 等），未处理。

**未做**：真机回归（手机维修中）——Compose 1.11 的滚动、弹层与焦点行为可能有差异，建议装机走查知识库编辑弹层、备份页、提醒自检、长列表滚动；未 bump 版本号、未发版。

### 2026-11-21 · 依赖升级第 2 步：工具链 Gradle 8.13 + AGP 8.13.2 + compileSdk/targetSdk 36

按 `docs/v1219-dependency-r8-size-audit.md` §7 的四阶段排期，第 2 步把编译工具链提到 Android 16（API 36）。

| 项 | 旧 | 新 |
|---|---|---|
| Gradle | 8.7 | **8.13** |
| AGP | 8.5.2 | **8.13.2** |
| compileSdk / targetSdk | 34 / 34 | **36 / 36** |
| build-tools | 34.0.0（AGP 默认） | **36.0.0（显式钉住）** |

- `gradle/libs.versions.toml`：`agp` 8.5.2 → 8.13.2。
- `app/build.gradle.kts`：`compileSdk = 36`、`targetSdk = 36`，新增 `buildToolsVersion = "36.0.0"`。
- `.github/workflows/ci.yml`：四处 `gradle-version: '8.7'` → `'8.13'`（AGP 8.13 的最低要求）。
- 本机 `build-env/env.ps1` 的 `GRADLE_HOME` 指向新解压的 `gradle-8.13`（脚本在仓库外，不入库）。

**配套修复（都由升级直接引出）**
- 新增 `app/src/test/resources/robolectric.properties`（`sdk=34`）：Robolectric 4.13 最高支持 SDK 35，`targetSdk` 提到 36 后 18 个没写 `@Config(sdk=[34])` 的测试类在初始化阶段抛 `IllegalArgumentException`（`DefaultSdkPicker`）。统一钉 34，与既有 35 个显式声明的测试保持一致。
- `lint.xml` 新增 `UseKtx` 豁免：新版 lint（AGP 8.13 附带）新增的纯风格建议，命中 34 处 SharedPreferences 写入（备份/恢复、提醒配置等持久化关键路径）；保留显式 `apply()/commit()` 便于审计提交时机。
- 本机 `local.properties` 的 `sdk.dir` 改为转义盘符（`E\:/...`），否则新 lint 报 `PropertyEscape` 错误；该文件不入库。

**验证**
- `testDebugUnitTest detekt lintDebug verifySpecSync` → **BUILD SUCCESSFUL**；单测 **163 类 / 1342 条 / 0 失败 / 0 错误 / 1 跳过**；lint **0 issue**；detekt **0**；`verifySpecSync` 通过（版本号仍 1.2.19 / 131，库结构仍 21）。
- `assembleRelease assembleDebugAndroidTest` → **BUILD SUCCESSFUL**；APK **5,247,592 B**（比升级前的 5,431,160 B **小 183,568 B ≈ 3.4%**，新 R8 收缩更好）；`aapt` 确认 `compileSdkVersion='36'` / `targetSdkVersion='36'`；`zipalign -c -P 16` 通过（16 KB 页对齐）；`apksigner` 证书仍是 `38CA80A6…9012D7D`（正式签名）。

**行为风险（未真机验证）**：targetSdk 36 意味着 Android 16 的强制 edge-to-edge（App 已在 `MainActivity` 调 `enableEdgeToEdge()`，主题已是透明系统栏）、predictive back 默认开启、16 KB 页大小支持（已通过 zipalign 校验）。需真机回归：三键/手势返回、状态栏与导航栏避让、通知权限与全屏提醒。

### 2026-11-21 · 依赖升级第 1 步：androidx.test 两个包（仅测试侧）

按 `docs/v1219-dependency-r8-size-audit.md` §7 的四阶段排期，先做风险最低的第 1 步——只动 instrumented 测试的两个依赖，**产品代码、`compileSdk`、版本号、库结构全部不变**。

| 依赖 | 旧版 | 新版 |
|---|---|---|
| `androidx.test.ext:junit` | 1.1.5 | **1.3.0** |
| `androidx.test:runner` | 1.5.0 | **1.7.0** |

- 传递依赖自动对齐到 `androidx.test:core 1.7.0` / `monitor 1.8.0` / `services:storage 1.6.0`，无需额外声明。
- 验证：`testDebugUnitTest detekt lintDebug verifySpecSync assembleDebugAndroidTest` → BUILD SUCCESSFUL；单测 **163 类 / 1342 条 / 0 失败 / 0 错误 / 1 跳过**；lint 0 issue；detekt 0；instrumented 测试 APK 能正常编译打包（`assembleDebugAndroidTest` 通过，说明新版 AAR 不要求 compileSdk 36）。
- 未做真机 instrumented 运行（当前手机在维修）；后续真机可用时建议补跑一次 `connectedDebugAndroidTest`。

### 2026-11-21 · CI 提速：一条串行流水线拆成三条并行 job

原 `.github/workflows/ci.yml` 只有一条 `build-and-test`，把 `assembleDebug`、`assembleRelease`、`testDebugUnitTest`、`detekt`、`lint` 全塞进同一个 job 串行跑，**单线程排队**是主要成本。本轮按依赖关系拆成三条互不依赖的并行 job，并去掉两处重复劳动。**无产品代码变更**、**无库结构变更**（`ASHKB_DB_VERSION` 仍 **21**）、**无版本号变更**。

### 1. 瓶颈与处置

| 观察 | 处置 |
|---|---|
| 一个 job 串行跑五项任务 | 拆成 `unit-tests`（单测 + detekt + `verifySpecSync` + schema 漂移门）、`lint`（`lintDebug`）、`package`（`assembleRelease` + 验签冒烟）三条并行 job |
| `lint`（不带变体）会把 release 变体也分析一遍 | 改 `lintDebug`：issue 集完全相同，少分析一整个变体 |
| `assembleRelease` 内嵌 `lintVitalRelease` 与 `lintDebug` 重复 | `android { lint { checkReleaseBuilds = false } }`，全量 issue 仍由 `lintDebug` 把守 |
| `assembleDebug` 在 CI 从未被使用 | 删除（单测只需编译 debug 类，不需要打 debug 包） |
| Robolectric 首次下载约 140 MB 的 `android-all-instrumented` jar | `actions/cache@v4` 缓存 `~/.m2/repository/org/robolectric`（key 含 Robolectric 版本与 instrumentation 版本） |
| 单测单进程跑满一核 | `testOptions.unitTests.all { it.maxParallelForks = 2 }`（fork 是独立 JVM，Room/DateProvider 单例不受影响） |
| Gradle 未开构建缓存与并行 | `org.gradle.caching=true`、`org.gradle.parallel=true`，CI 命令统一加 `--build-cache` |

### 2. 实测（GitHub Actions 记录的真实秒数）

| 形态 | 关键路径 | 说明 |
|---|---|---|
| 改前 `build-and-test` 单 job（热缓存） | **288 s** | run 44907506938，gradle 步 252 s |
| 改前（冷缓存，全新 runner 重下 140 MB） | **380 s** | run 44564676217，gradle 步 338 s |
| 改前（含 lint 全量重跑） | **461 s** | run 44910211994，gradle 步 408 s |
| 拆两条 job（`unit-tests` / `lint-and-package`） | **420 s** | run 44911766870 —— lint 与打包仍串在一条 job 里，尾巴没剪掉 |
| **拆三条 job（最终）** | **137 s（2 分 17 秒）** | run 44912505838：lint 66 s、package 49 s、unit-tests 134 s（其中单测步 89 s），三条并行 |

### 3. 纪律没有让步

- **六道门全保留**：`testDebugUnitTest`、`detekt`、`lintDebug`、`verifySpecSync`、`git diff --exit-code -- app/schemas`、`apksigner verify`。
- **tag 发布流水线一字未动**（`release` job 仍强制正式签名 + 必需 `ASHKB_EXPECTED_CERT_SHA256`）。
- `ReleaseSigningWorkflowTest` 相应改了两处并**加了一条新守卫**：`CI 拆分后仍覆盖全部六道门`（job 拆分是结构变化，不能顺手把某道门弄丢）；签名放行断言从「写死 `build-and-test`」改成「凡产出 APK 的非 tag job 必须带 `ASHKB_ALLOW_DEBUG_SIGNING`」，并仍逐条校验每个非 tag job 的 `if:` 取反、tag job 不得带该变量。
- 本地全量门禁 `testDebugUnitTest detekt lintDebug verifySpecSync --build-cache`：**BUILD SUCCESSFUL 1m50s**；单测 **163 类 / 1342 条 / 0 失败 / 0 错误 / 1 跳过**（新增 1 条 CI 守卫 `CI 拆分后仍覆盖全部六道门`）；lint 0 issue、detekt 0。

### 4. 未做与后续

- 未引入远程构建缓存（Gradle Develocity 之类）：三条 job 各自下载依赖仍有约 20 s 固定开销，若以后要压到 1 分半再考虑。
- 首跑仍慢于热跑（要建立 `setup-gradle` 与 Robolectric 缓存）；对 PR 首次触发，预计 3~4 分钟。

### 2026-11-21 · Lint 全清零：169 warning → 0（57 条改代码，7 类写明理由豁免）

`app/build/reports/lint-results-debug.xml` 原有 **169 warning + 8 information**，本轮全部结清：**57 条真改代码**，**7 类共 151 条**写进新建的 `lint.xml` 并逐条注明理由。**无库结构变更**（`ASHKB_DB_VERSION` 仍 **21**）、**无版本号变更**、**无用户可见行为变更**。

### 1. 改代码的 57 条

| 检查项 | 条数 | 处理 |
|---|---|---|
| `ObsoleteSdkInt` | 14 | minSdk 31 ⇒ 删掉 13 处恒真守卫（`SDK_INT >= 31` 共 11 处：7 个 Reminder*Scheduler + BootReceiver + ReminderCheckScreen 两处；`>= 28` 的 `longVersionCode` 分支；`>= 27` 的 `setShowWhenLocked/setTurnScreenOn`）；`res/mipmap-anydpi-v26/` 合并进 `res/mipmap-anydpi/`（API 26 限定符已多余） |
| `AutoboxingStateCreation` | 8 | `mutableStateOf(0/1/…)` → `mutableIntStateOf`：MedEditScreen 的 `step`/`weekday`/`weekday2`、ReminderCheckScreen 的 `refreshTick`、ReminderSettingsSheet 的 `basdaiCycle`(Long)/`sedentaryInterval`、TodayScreen 的 `offset`、TrendChart 的 `playedKey`；随之把 16 处 `x.value` 改成 `x.intValue`（否则触发 `AutoboxingStateValueProperty`） |
| `StaticFieldLeak` | 4 | Backup / Emergency / Knowledge / Report 四个 ViewModel：构造参数改为 `context`，内部 `private val app: Context = context.applicationContext`，并加 `@SuppressLint("StaticFieldLeak")` 注明「Factory 恒传 Application/applicationContext」 |
| `UnusedResources` | 4 | 删除 `exercise_minutes`、`lab_mark_near`、`attach_add`、`dom_lock_unspecified`（中英各一条，`R.string` 引用数为 0，中英顺序同步） |
| `InlinedApi` | 3 | `POST_NOTIFICATIONS`(33)、`ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`(34) 都是**编译期常量字符串**，运行时不会解析字段：加 `@SuppressLint("InlinedApi")` 并把理由写在注解旁（`NotificationHelper.canPost`、`SystemSetupGuides.openFullScreenIntentSettings`、`ReminderCheckScreen.readReminderCheckState`） |
| `ModifierParameter` | 2 | `DisclaimerNote` / `TrendChart` 的 `modifier` 提前到首个可选参数位；`DisclaimerNote` 三处按位置传 `detailRes` 的调用点改具名；detekt baseline 里 TrendChart 两条按完整签名登记的豁免同步改写 |
| `ComposableNaming` | 1 | `Routes.kt` 的 `TABS()` → `topTabs()`（它返回 `List<TopTab>`，本身不是 Composable） |
| `MonochromeLauncherIcon` | 1 | 自适应图标补 `<monochrome android:drawable="@drawable/ic_launcher_foreground" />` |
| `UnusedAttribute` | 1 | Manifest 的 `android:localeConfig` 加 `tools:ignore="UnusedAttribute"`（同时补 `xmlns:tools` 命名空间） |

### 2. 写进 `lint.xml` 的 7 类（151 条）与理由

| 检查项 | 条数 | 为什么不改 |
|---|---|---|
| `PluralsCandidate` | 85 | 检查器把 values-en 里「`%d` + 英文词」建议改成 `<plurals>`。但中英资源必须逐条同名同序（`EnglishStringsParityTest` 强制），改成 plurals 会破坏对齐；且这些句子都只有单一数量语境，不是真正的复数资源 |
| `GradleDependency` + `AndroidGradlePluginVersion` | 39 | 只是「有新版本」提示。依赖/AGP 升级要连 compileSdk、Compose 编译器、回归验证一起排期，不属于静态清理 |
| `TypographyDashes` | 11 | 命中的是日期（`2026-09-01`）、参考范围（`0-20`）与中文破折号（`——`），是正文语义；换 en dash 会改原意 |
| `TypographyFractions` | 2 | 食谱里的 `1/4` 茶匙，改成 `¼` 会与中文原文口径不一致 |
| `BatteryLife` | 1 | 本应用靠 `AlarmManager` 提醒，国产 ROM 的后台管控会直接掐掉闹钟；引导加入电池白名单是功能刚需，且不上架 Google Play |
| `AppBundleLocaleChanges` | 1 | 应用内有语言开关，分发方式是 GitHub Release APK（非 Play App Bundle），不存在该限制 |

### 3. 门禁

`testDebugUnitTest detekt lintDebug verifySpecSync` → **BUILD SUCCESSFUL**；单测 **163 类 / 1341 条 / 0 失败 / 0 错误 / 1 跳过**；**lint 0 error / 0 warning / 0 information**（`lint-results-debug.xml` 从 21 条降到 0 条 issue）；detekt **0**（`detekt.xml` 79 字节）；`verifySpecSync` 通过。

⚠️ 未 bump 版本号、未发版、未上真机：本轮只动版本守卫、参数顺序、状态容器与资源清理，理论上无行为变更，但仍建议装机冒烟一次——提醒可靠性自检、药单编辑器、趋势图、知识库、备份/紧急/报表四页各点一遍。

### 2026-11-21 · 测试补强：恢复回滚 / 迁移回填 / 三处零覆盖分支

`HANDOFF-STATUS.md` 里记着的几条「有代码、无证据」这次一并补上。**只加测试与可测性注入，不改任何业务行为**；无库结构变更（`ASHKB_DB_VERSION` 仍 **21**）、无版本号变更、无新增 strings。

### 1. 恢复失败必回滚（`RestoreRollbackTest`，4 条）

`BackupEngine.restore(...)` 的失败语义此前只有代码没有证据。新增 `app/src/test/java/com/ashkb/app/data/backup/RestoreRollbackTest.kt`：

| 用例 | 断言 |
|---|---|
| 未篡改的备份 | 恢复成功，`rowsOk` / `shaOk` 均为真 |
| 某表首行字段被改（SHA 不符） | `rowsOk=false`，**逐表行数不变**，canary 行仍是原值（事务整体回滚的证据） |
| 备份 schema 版本更高 | 抛 `BackupException`（`backup_err_engine_schema_newer`），**零写入** |
| 备份里带未知表 `evil_table` | 抛 `BackupException`，**零写入** |

### 2. 迁移回填的负向断言（`MigrationPathProofTest` 13 → 15 条）

- 新增真迁移用例 `upgrade from v8 backfills search_text for pre-existing rows`：用 v8 真建库、插一行，升到当前版本后断言 `search_text` 恰等于 `KbSearch.searchText(title, summary, payload)`——这是 v9 起全文检索的唯一依据，回填漏了会让老条目**永久搜不到**；
- 新增源码守卫 `MIGRATION_8_9 still backfills search_text`（空白压缩后断言 `ADD COLUMN search_text`、`UPDATE kb_entries SET search_text`、`title || char(10) || summary || char(10) || payload` 三段都在）；
- **变异探针实测**：临时删掉 `AppDatabase.kt` 里 `MIGRATION_8_9` 的 `UPDATE` → `15 tests completed, 2 failed`（报 `expected:<旧条目标题\n旧条目摘要\n{"content":"旧正文"}> but was:<null>`）；改回后全绿，`git diff` 无残留。

### 3. 三处零覆盖分支

| 分支 | 新测试 | 为什么值得钉 |
|---|---|---|
| `DateProvider` 的 `start`/`stop` 广播注册 | `app/src/test/java/com/ashkb/app/domain/DateProviderTest.kt`（8 条） | 跨日靠 `ACTION_DATE_CHANGED` / `TIME_CHANGED` / `TIMEZONE_CHANGED` 三条广播推进（`postDelayed` 深睡不计时，夜里会漏跨日）；含「同值广播不通知」「stop 后不推进」「stop 重复安全」「监听器可反注册」 |
| `webdav_config` 历史明文凭据迁移 | `app/src/test/java/com/ashkb/app/data/repo/BackupWebdavConfigMigrationTest.kt`（7 条） | https 旧键 → 加密写 `*_v2` **并删旧键**（不删等于没加密）；`http` / `ftp` / 畸形 scheme **一律丢弃**；坏密文读空不抛 |
| 附件级联删除的磁盘分支 | `app/src/test/java/com/ashkb/app/data/repo/AttachmentCascadeDeleteTest.kt`（4 条） | 「事务内删行 → 提交后删字节」的顺序：先删行就再也找不到文件名，留下永久孤儿；有远端副本且同步开 → **只置墓碑不物理删** |

### 4. 两处可测性注入（行为不变）

- `data/repo/BackupRepository.kt`：构造器新增 `encryptCredential` / `decryptCredential`，默认仍是 `KeystoreCipher::encryptToB64` / `decryptFromB64`。理由：`AndroidKeyStore` 在 JVM 上直接抛 `KeyStoreException: AndroidKeyStore not found`，迁移分支此前**根本跑不起来**。生产调用点（`AshkbApplication.kt:56`）不传参。
- `data/repo/AttachmentRepository.kt`：构造器新增 `db: AppDatabase = AppDatabase.get(context)`。理由：Robolectric 的 legacy SQLite 影子把连接绑定到线程，而 Room 默认查询执行器是多线程池，跨线程 prepare/execute 会报 `Illegal connection pointer`；测试注入单线程执行器的库即可复现真实语义（Room 在真机上也是串行访问）。

### 5. 门禁

`testDebugUnitTest detekt lintDebug verifySpecSync` → **BUILD SUCCESSFUL in 2m38s**；单测 **163 类 / 1341 条 / 0 失败 / 0 错误 / 1 跳过**；lint **0 error / 169 warning**；detekt **0**（`detekt.xml` 79 字节）；`verifySpecSync` 通过。

⚠️ 本轮未 bump 版本号、未发版（暂无用户可见变更）；真机侧仍缺 `webdav_config` 历史键取证（需 debug 包 + `run-as`）。
## [v1.2.19] — 2026-11-18 · 首页「今日用药」空态文案：今天不排药 ≠ 没有药品

真机走查 v1.2.18 时发现的**既有文案缺陷**（非本版引入）：非用药日（依那西普 BIW 的周三）首页「今日用药」卡写「当前没有在用药品」，而「我的 → 药单管理」显示「在用 1 种 · 依那西普」，两句话自相矛盾。**无库结构变更**（`ASHKB_DB_VERSION` 仍 **21**）。

### 1. 根因

`ui/today/TodayScreen.kt` 的 `medCardItems` 在 `items.isEmpty()` 时只有一条路径：`MedsEmptyCard(profileMissing = …)`。它只按「有没有档案」分叉，于是「今天没有该服的药」（有药、今天不排）被说成了「没有任何在用药品」。

### 2. 修法（三态）

| 情形 | 标题 | 正文 | 出口 |
|---|---|---|---|
| 档案缺失 | 当前没有在用药品 | 建档后添加药品…（不变） | 添加药品 |
| 无在用药品 | 当前没有在用药品 | 添加后这里会显示今天该服用的药（不变） | 添加药品 |
| 有药但今天不排 | **今天没有需要服用的药** | **按当前用药方案，今天不是用药日（如隔日给药），不需要打卡。** | **查看用药方案** |

- 「今天不排药」那一态的出口单独走 `TodayScreen` 的新回调 `onOpenMeds`（`AppShell` 接到 `Meds` 路由）——旧的 `onMedListNeeded` 是直达 `MedEdit()` 新增表单，对「有药只是今天不排」的人是错的落点；
- 判据抽成纯函数 `domain/TodayMedsEmpty.kt`（`kindOf(profileMissing, activeMedCount)`，三种 `Kind`），文案与图标留在 UI 层；
- `TodayViewModel` 新增 `activeMedCount`（订阅 `observeMedications()`，与 `refreshYesterdayPending` 同一条流，不会出现两个口径）；该流只在空态卡的 `item { }` 内收集，药单变化只重组这一张卡；
- 中英 strings 成对新增 3 条：`med_empty_nothing_today` / `med_empty_nothing_today_body` / `med_view_regimen`。

### 3. 验证

- 新增 `app/src/test/java/com/ashkb/app/domain/TodayMedsEmptyTest.kt`（5 条：缺档案优先、无药、今天不排药、负数防御）；
- 门禁（`testDebugUnitTest detekt lintDebug verifySpecSync`）**BUILD SUCCESSFUL**：单测 **160 类 / 1321 条 / 0 失败 / 0 错误 / 1 跳过**，lint **0 error**（169 warning），detekt **0**，verifySpecSync 通过；
- **真机验证（Xiaomi 2410DPN6CC / Android 16，覆盖安装 131）**：周三（依那西普 BIW 非用药日）首页「今日用药」卡显示「今天没有需要服用的药 / 按当前用药方案，今天不是用药日（如隔日给药），不需要打卡。」；按钮「查看用药方案」落到**药单管理**（在用药品 1 · 依那西普 25 mg · 每周两次 · 注射），不再落到新增药品表单。截图 `E:\ASHKB\.shots\v1219\home-1.2.19.png` / `meds-list.png`；
- 发布：versionCode **131** / versionName **1.2.19**，APK **5,432,552 B**，sha256 `F84955F8890C13C98A5C1186D99B9C0170547EB33494624A4861E177585B5D58`；覆盖安装后数据无损（药单「在用 1 种 · 依那西普」、提醒自检 5/5）。

## [v1.2.18] — 2026-11-18 · Compose 性能收尾（三屏 Flow 下沉 + verticalScroll 清点）+ 知识库导入去重

`HANDOFF-STATUS.md` §3.2「Compose 性能审查剩余结构性重构」里剩下的两项与「20 处 verticalScroll 未整理」这一次一并结清，另收掉知识库个人条目两个小尾巴里的一个。**无库结构变更**（`ASHKB_DB_VERSION` 仍 **21**）、**无新增 strings**、可覆盖安装。论证与分类表见 `docs/v1218-perf-audit.md`。

### 1. 深层 Flow 下沉（代码 · 三屏）

页根 `collectAsStateWithLifecycle` 的每一路只要出一个新值，整个页面重组——LazyColumn 的 `content` lambda 重新执行、每个 item 重新求 key。

| 页面 | 改前 | 改后 | 留在根部的（原因） |
|---|---|---|---|
| `ui/checkup/CheckupScreen.kt` | 8 | **1** | `items`（记录 tab 的 `filterItem` 解析、记录表单项目预填都要它） |
| `ui/symptom/SymptomScreen.kt` | 6 | **2** | `selectedDate`、`alerts`（决定警报区那个 item 是否存在） |
| `ui/exercise/ExerciseScreen.kt` | 5 | **1** | `ui`（`ExerciseUiState`，黑榜与处方列表都由它驱动） |

- Checkup 新增 `CheckupItemsTab` / `CheckupRecordsTab` / `CheckupLabsTab` / `CheckupImagingTab` / `CheckupVaccinesTab` + `LabAttachSheetHost` / `LabsLinkPickerHost` / `ImagingLinkPickerHost`；「记录」tab 的 6 个回调收进 `private class RecordsTabActions`（避开 `detekt.yml` 的 `LongParameterList.functionThreshold = 8`）。`itemRecordsFlow`（记录按项目筛选的冷 Flow）随之下沉到 `CheckupRecordsTab`。
- Symptom 新增 `FlareSection` / `DailySymptomSection` / `BasdaiSection` / `FlareHistorySection` / `BasdaiDialogHost`。
- Exercise 新增 `PrescriptionHeroHost`（收 `yesterdaySymptom` + `warmup`）/ `PendingFeedbackSection` / `TodayLogsSection`。
- 收益形态：打卡一次只重组「今日已打卡」那一块，不再连带动黑榜、处方 hero、次日反馈；化验「加载更多」只影响化验 tab。
- **已知取舍**：两处条件区块由 `if (list.isNotEmpty()) { item { … } }` 改为 `item { Section() }` + 区块内 `if (isEmpty) return`。空列表时 LazyColumn 留一个 0 高 item、多出 12dp（与卡片块间距同宽）。保留 `if` 就必须把 list 收集回根部，等于放弃下沉——两者只能选一个，这里选了后者并留注释。

### 2. `verticalScroll` 清点（只加测试与文档 · 不改代码）

backlog 写「14 文件 20 处」，**实际 26 处 / 18 文件**。逐处看过，**没有一处该换成 `LazyColumn`**：对话框正文 7、`ModalBottomSheet` 正文与骨架 10、条目数固定的整页单列 5、刻意限高内滚 3（`DailyValuesList` 的 `heightIn(max = 220dp)`、AI 导入模板预览的 `heightIn(max = 160.dp)`）、导入预览兜底 1。真正的长列表（知识库 48 条、化验 50 条、复诊记录、运动库）早已是 `LazyColumn`。

新增 `app/src/test/java/com/ashkb/app/ui/VerticalScrollInventoryTest.kt`：记录「文件 → 处数」清单并断言与源码一致（共 2 条测试）。以后往页面级容器上加 `verticalScroll`、或把某处悄悄换成 `LazyColumn`，测试会红，必须回来更新清单并写理由。

### 3. 「多路 `MutableStateFlow` 合并成单一 `UiState`」判定不做（只写文档）

三条理由（详见 `docs/v1218-perf-audit.md` §三）：① 实测数量与 backlog 不符——`BackupViewModel` 是 **30 个** `StateFlow`（backlog 写 20）、`ReportViewModel` 是 **8 个**（写 7）；② `ReportScreen.kt:145` 是 `HorizontalPager`，四个 tab **已经各自收集**（`OverviewTab:166` / `TrendsTab:197` / `PeriodicTab:206` / `ExportTab:219`），合并后任何一次加载都会让根部重组、四个 tab 全重走，**比现在更差**；③ `ui/backup/*.kt` 34 处消费，`stage`/`attachSyncStage` 每秒在变，合并后会把备份页 + 5 个 sheet 拉着一起重组，而这条路径刚在 v1.2.15 / v1.2.17 做过真机验收——纯结构改写属只增风险、无收益。

### 4. 知识库导入去重（代码）

同一份导出文件导入两次、或两台设备互导，此前每次都整批新增，列表出现成对重复条目且没有批量删除入口。新增 `KbUserEntry.dedupeKey` / `dropDuplicates`（去重键 = 分类 + 标题 + 正文；**只按标题去重会吃掉「同名不同场景」的正常用法，所以不做**），`HealthRepository.importKbUserJson` 在写入前与存量个人条目比对，重复条数计入 `skipped`（与「不合规被跳过」共用同一个计数与同一句提示，未新增文案）。新增 5 条单测（批内重复、与存量重复、种子行不参与、同名不同正文保留、同正文不同分类保留）。

### 5. 「备份不区分 `usr-` 来源」保持现状（明确不做）

整机备份走的是整库快照，恢复即整库覆盖，这是 `.ashkb` 格式自 v1.0 以来的语义；要让「恢复时保留备份之后新建的个人条目」等于给恢复加一层合并规则，会破坏「恢复 = 回到那个时间点」的可预期性，且与 `RestoreGate` / 演练 / 撤销快照的现有假设纠缠。**维护者 2026-11-18 拍板：保持现状**，不擅自改。

### 真机验证（三屏视觉复核 · 2026-11-18）

同一台设备（Xiaomi 2410DPN6CC / Android 16）覆盖安装后逐屏看过：**症状与自评**（发作登记卡 → 记录日期 → 今日症状卡，间距均匀、无缺失区块）、**今日运动**（红榜卡 → 今日推荐处方卡，卡片间距一致）、**复诊管理五个 tab**（项目/记录/化验 228 项/影像/疫苗全部正常渲染，记录 tab 的「复诊准备」卡与记录卡都在）、**健康 Hub**（今日体征 2×2 + 三张入口卡）均正常。改动引入的唯一观感变化是「条件区块为空时留一个 0 高 item、多 12dp 留白」，真机上看不出差别。截图见 `E:\ASHKB\.shots\v1218\`。

顺带发现一处**既有**文案问题（非本版引入，未改）：非用药日的首页「今日用药」卡在没有当日剂量时显示「当前没有在用药品」，与「我的 → 药单管理 · 在用 1 种」矛盾——真实的空态应是「今天没有需要服用的药」。已记入 `HANDOFF-STATUS.md` §7-D 第 3 条待办，待下一轮连同文案一起处理。

### 门禁（2026-11-18）

`testDebugUnitTest detekt lintDebug verifySpecSync assembleRelease` → **BUILD SUCCESSFUL**；单测 **159 个类 / 1316 条 / 0 失败 / 0 错误 / 1 跳过**（较 v1.2.17 的 1309 条 +7：去重 5 条 + `verticalScroll` 清单 2 条）；lint **0 error / 169 warning / 8 info**（177 issues）；detekt **0 issues**（`reports/detekt/detekt.xml` 79 字节）；`verifySpecSync` 通过（版本 `1.2.18 / 130` 已同步到 `README.md` 与 `HANDOFF-STATUS.md`，`ASHKB_DB_VERSION` 仍 **21**）。`assembleRelease` 产出 `app-release.apk` **5,431,024 B**，sha256 `088BB99C…A14FE`，`aapt dump badging` = versionCode **130** / versionName **1.2.18**。

## [v1.2.17] — 2026-11-18 · 恢复演练：重入闸 + 卡内进度反馈

修的是 `v1.2.15` 九条真机验收里**唯一的真缺陷**（用例 ① / ⑦「恢复演练首次点击无反应」）。**无库结构变更**（`ASHKB_DB_VERSION` 仍 **21**），覆盖安装。

### 改了什么

1. **`drill()` 补重入闸，且闸位同步翻转在 `viewModelScope.launch` 之前**（`app/src/main/java/com/ashkb/app/ui/backup/BackupViewModel.kt`）。缺陷原状是 `_busy.value = true` 写在协程体内，而 `launch` 只是排队——从点击到协程真正执行之间有一段空窗，期间的第二次点击同样能穿过（UI 的 `enabled = !busy` 也在组合期读取、重组异步）。真机实测：连点两次「执行恢复演练」→ 台账出现**两条**演练记录（两次并发跑完）。与 `doRestore` 的差别在于恢复在仓库层有 `RestoreGate` 的 Mutex 兜底，`drill()` 没有，所以这里的闸必须同步占位。
2. **补可见的执行中反馈**：新增 `_drillStage`（`String?`）与 `DrillSection` 组合（`app/src/main/java/com/ashkb/app/ui/backup/BackupScreen.kt`）。演练期间进度块渲染**在演练卡内部**、按钮文案变「演练中…」。此前进度块只在页尾 `BusyFooter`，而它在滚动容器最末、视口外——这正是历史记录「首次点击无反应」的真实成因：**反馈不可见，不是功能失效**。
3. **新增 3 条静态守卫**（`app/src/test/java/com/ashkb/app/ui/backup/BackupBatch2GuardTest.kt`）：闸必须在 `launch` 之前、`finally` 必须复位 `_busy` 与 `_drillStage`、进度必须渲染在演练卡内。`BackupViewModel` 的构造要 `AshkbApplication` + 真 `BackupRepository`，JVM 上搭不出来，故沿用该项目既有的静态断言做法。
4. **中英 strings 各 +2 条**（`backup_drill_running`、`vm_drill_stage`），同名同序同占位符。

### 真机验证（用例 ① 复跑）

同一台设备（Xiaomi 2410DPN6CC / Android 16，v1.2.17 / 129 覆盖安装）：在**一次 `adb shell` 里连发 4 次 tap（间隔约 0.1 s）→ 台账只新增 1 条**（`演练 · drill / 成功 / 2026-11-18 22:27:35　568 行`），重入闸生效。此前用两次独立的 `adb shell input tap` 得到 2 条，是每次 adb 调用的进程开销把真实间隔拉到了 1.5–2 s、演练已在中间跑完，属先后两次而非并发。
未取证项：单次演练 1–3 s 即结束，而 `uiautomator dump` 一轮约 2.5 s、备份页又是 FLAG_SECURE（截图全黑），所以「演练中…」文案与卡内进度块**没能截到图**；该切换由 3 条静态守卫测试覆盖。复验在真机台账里留下 3 条演练记录（22:26:29 / 22:26:30 / 22:27:35），台账无删除入口。

## [v1.2.17] 附 · v1.2.15 九条真机验收清单执行结果（2026-11-17/18）

在 `v1.2.16（versionCode 128）` 上按 `docs/v1215-device-acceptance.md` 原判据跑完九条（设备 Xiaomi 2410DPN6CC / Android 16）。明细见 `ui2-shots/v1215-device/results.md`，汇总见 `ui2-shots/v1215-device/SUMMARY.md`。

- **通过 5 条**：④升级兼容、③restoreMutex 三连点（3 击 → 台账仅 1 条）、⑤紧急二维码不完整提示（6 项过敏时 Snackbar + PDF 同句提示、PDF 印全 6 项；3 项时无提示）、⑨逐日数值列表（默认收起、展开 6 行、220 dp 内内部滚动）、⑧深色观感取证（无肉眼可辨的对比不足）。
- **真缺陷 1 条（已在 v1.2.17 修复）**：**恢复演练缺重入守卫**。连点两次「执行恢复演练」→ 台账出现 **2 条**演练记录（两次并发跑完）。根因 `app/src/main/java/com/ashkb/app/ui/backup/BackupViewModel.kt:495-507` 的 `drill()` 首行即 `viewModelScope.launch { _busy.value = true … }`，没有 `if (_busy.value) return`。观感侧同时缺反馈：演练全程按钮 `enabled=true`、进度块（BusyFooter）位于滚动容器最末、视口外——这正是历史记录「首次点击无反应」的真实成因（反馈不可见，而非功能失效）。修法见上方 `[v1.2.17]` 节。
- **部分通过 3 条**：⑥报表三态（Content 正常；Loading 窗口 <2 s 未捕到；Error 为本地 Room 查询、无法构造，记「无法判定」）、⑦320 dp + 2.0×（体征 2×2 与三格上下排、dock、自检页均正常；报表页签变每字一行竖排，记观察项；趋势小多图无数据、待服药卡片当天无用药计划、带键盘输入弹层均无法构造）、②WebDAV 20 MB 附件往返（上传侧通过：20 MB 附件上传后「已同步 3 · 待传 0」、远端校验「远端 3 个文件；缺 0」，删除后「清理多余 1 / 共 1」；**取回侧未验证**——release 包 `run-as`/`su` 均不可用，无法读私有目录做 sha256 比对）。
- 测试数据已全部清理：健康档案「过敏史」还原「未填」、big20.pdf 附件与 `/sdcard/Download/big20.*` 已删、`wm size/density/font_scale/uimode` 已恢复默认。

## [v1.2.16] — 2026-11-17 · 知识库个人条目：编辑器 + 导入导出

**知识库从「只读的 48 条种子」变成「种子 + 我自己写的条目」。** 这是 `HANDOFF-STATUS.md` §3.2 里挂了很久的「知识库完整编辑器 / 内容导入导出（后移阶段 2 之后）」，本次落地。**无库结构变更**（`ASHKB_DB_VERSION` 仍 **21**，无新迁移、无 schema 导出、四份文档版本行不动），可覆盖安装。

### 三个不动库结构的设计决定（以及各自的理由）

1. **用户条目用 `id` 前缀 `usr-` 区分，不加 `is_user` 列。** 加列要付：`ASHKB_DB_VERSION` 21 → 22、`MIGRATION_21_22`、导出 schema、`ALL_MIGRATIONS`、备份按名回填、四份文档同步（`verifySpecSync` 会红）。而 `id` 命名空间本来就是这个库表达「这一类行是什么」的既有手段（`itx-` / `exc-` / `fdg-` / `emr-` / `edu-` 五个种子前缀），`usr-` 与之天然不冲突。由此得到一条**结构性保证**（不靠任何调用方自觉）：`KbSeedRefresh.plan` 只遍历种子清单，**`usr-` 条目永远不会被种子刷新新增 / 覆盖 / 删除**。
2. **层级记新档 `USR`，不借用 `S1–S4` 或 `SYS`。** 层级表达的是「内容可信度来源」，用户自建内容没有外部来源，借用任何一档都是不实陈述（与 v1.1.3 给无来源的系统内置单列 `SYS` 同一个理由）。`USR` 只在 `KbSourceTiers` 里有释义，`KbTierLabelGuardTest` 的正则不受影响。
3. **`review_due` 记 `9999-12-31`。** 复核到期是**种子**的维护机制（外部来源会过期）。个人条目没有可复核的外部来源，若给近期日期，会在知识库顶部顶出一条「N 条待复核」的假告警并写进 `alerts` 表。用一个永不到期的日期，让既有的 `reviewDue < today` 判定自然为 false，**读取侧一行特判都不用加**。

### 这一版里有什么

| 层 | 文件 | 内容 |
|---|---|---|
| domain | **新增** `domain/KbUserEntry.kt`（287 行） | `Draft`（UI ↔ 领域唯一传参形状）、`Error` 12 项校验、`ImportError` 4 项、`ImportPlan`（`Ready`/`Rejected`）、`normalize` / `validate` / `payloadOf` / `draftOf` / `toEntry` / `exportJson` / `parseExport`，全是纯函数，不持 Context |
| data | `data/db/Daos.kt` | 新增 `insertUserEntry`（`@Insert(REPLACE)`）/ `updateUserEntry` / `deleteById` / `listUserEntries` / `observeUserCount`；`observeAll` / `search` / `observeByCategory` / `listByCategory` 排序统一加 `CASE WHEN id LIKE 'usr-%' THEN 0 ELSE 1 END`（个人条目排前面）；`exercises()` 排除 `usr-`（运动库按 `grade_matrix` 渲染，个人条目没有这个字段，混进去会渲染成空卡） |
| data | `data/repo/HealthRepository.kt` | `createKbUserEntry` / `updateKbUserEntry` / `deleteKbUserEntry` / `listKbUserEntries` / `observeKbUserCount` / `exportKbUserJson` / `importKbUserJson`（导入**整批一个事务**，一条不留就全不写） |
| ui | `ui/knowledge/KnowledgeViewModel.kt` | 类签名加 `app: Context`（导出要写 `files/exports/`、分享要 `FileProvider`）；`userCount`；四个 CRUD + `exportUserEntries` + `importUserEntries`，结果一律走 `GlobalMessages` |
| ui | **新增** `ui/knowledge/KbEditSheet.kt` | `ModalBottomSheet` 表单：标题 / 摘要 / 分类 / 风险 / 正文 / 要点（逐行）/ 依据（逐行）/ 来源名 / 来源链接；**校验两段式**——点保存后才标红，不在打字过程中骂人 |
| ui | `ui/knowledge/KnowledgeScreen.kt` | 页头 `actions`：`+` 新建、`⋮` 菜单（导入条目 / 导出我的条目）；个人条目在列表胶囊区显示「我的」徽章；计数行显示「我的条目 N 条」 |
| ui | `ui/knowledge/KbDetailDialog.kt` | 对个人条目显示「编辑 / 删除」（删除走既有的 `DestructiveAction` 二次确认）；个人条目不显示证据元信息（`reviewDue` 是 `9999-12-31` 占位，显示出来是假数据） |
| ui | `ui/knowledge/KbSourceTiers.kt` | 增 `USR` 一档的中英释义 |
| ui | `ui/components/PageChrome.kt` | `FilterChips` 改 `LazyRow` + 选中项自动滚动（真机走查发现「选中的分类 chip 停在屏幕外」） |
| res | `values/strings.xml` + `values-en/strings.xml` | 成对同序新增 48 条（含 4 条导入失败原因 + 9 条编辑校验错误），英文无 CJK、无全角 |
| test | **新增** `domain/KbUserEntryTest.kt` | 15 组用例：身份前缀、normalize、长度边界（恰好上限通过 / +1 报错）、要点+依据共用 20 条预算、URL 必须 http(s)、payload 往返、坏 payload 不抛、`toEntry` 的版本自增与 `userNote` 保留、导出只导 `usr-`、导出→导入往返、裸数组、坏 JSON / 空 / 超量三种拒绝、脏条目只跳过 |

### 导入文件的宽容度是刻意的

顶层**既接受** `{"format":"ashkb-kb-user","entries":[...]}`（导出的形状）**也接受裸数组**（方便用户拿文本编辑器手写几条）；但**单条必须过 `validate`**，不合规的条目只计入 `skipped`，不阻断其余条目——一次导入因为一条脏数据整份失败，对批量搬运是灾难性体验。整份文件级的拒绝只有四种：体积 > 2M 字符、不是 JSON、没有任何条目、条目 > 200 条。

`payload` 只写详情页**已经会渲染**的三个键（`content` / `action` / `evidence`），不发明新键——这样加这一类条目**不需要改详情页渲染路径**，也不会出现「存了但看不见」的字段。

### 边界（必须说清）

- **真机走查只做了深色模式这一条线**（结果见下节）。编译、单测、detekt、lint 全绿（见「门禁」）；真机上已实测导入 SAF 选文件、新建/编辑表单渲染、编辑保存、删除二次确认、列表「我写的」徽章、详情弹层。**仍未实测**：软键盘遮挡（自动注入的中文会走输入法拼音组合，只能绕开）、大字 2.0× 窄屏。
- **导入不做去重。** 同一份文件连导两次 = 两批条目（id 每次新生成）。「按标题去重」看着合理，但用户完全可能想要两条同名不同内容的条目，静默合并比重复更坏；若真需要，是后续显式加「查重预览」的事。
- **备份/恢复不区分来源。** 整库回填照旧会带上 `usr-` 条目——恢复=整机状态，这是既有语义，不是本次改动。
- **本版是 v1.2.16（versionCode 128）**，库结构不变（仍 21），覆盖安装不需要跑迁移。

### 真机冒烟（2026-11-16 · Xiaomi 2410DPN6CC / Android 16 / 深色模式）

用工作树构建的正式签名包 `adb install -r` 覆盖安装（`versionCode` 仍 127，库仍 21，数据无损），随后在真机上逐项走查：

- **通过**：导入（SAF 选 `Downloads/*.json`，文件里 2 条有效 + 1 条缺正文 → 落地 2 条、跳过 1 条，列表 48 → 50）；列表「我写的」徽章与「USR 我自己写的条目 · 来源」行；详情弹层（我的备注 / 处置与建议 / 证据原文 / 要点 / USR 来源块 / 编辑-删除-关闭）；编辑保存（横幅「已保存到我的知识库」）；删除二次确认与删除（50 → 49 → 48）；种子条目详情仍只有「关闭」，没有编辑/删除入口。
- **对比度**：主按钮「保存」在深色下是深字浅底（`#8DC6EA` 底 / `#153248` 字），实测 **7.21:1**（AAA），不是截图缩略看起来的「白字浅底」。
- **修掉 1 处观感问题**：编辑一条「教育」分类的条目时，分类 chip 行不会自动滚到选中项，选中 chip 停在屏幕右缘外，用户看不出当前分类。修法落在**共享组件** `ui/components/PageChrome.kt`：`FilterChips` 从 `Row + horizontalScroll` 换成 `LazyRow` + `LaunchedEffect(selectedIndex)` → `animateScrollToItem(selectedIndex)`，于是**所有用它的筛选行一并受益**（知识库列表的分类筛选、编辑弹层的分类与风险级别）。改后真机复验：点「应急」→ 整行自动滚动、点「教育」→ 选中 chip 完整停在可视区内。
- **FileProvider 分享（2026-11-16 补测，通过）**：导出后系统分享面板正常弹出，文件卡片是 `ashkb-kb-user-2026-11-16.json`；选 **WPS Office** → 它直接打开了这份 JSON，内容完整（`format` / `format_version` / `exported_at` / `count` / `entries` 都在），证明 `content://com.ashkb.app.fileprovider/exports/…` 的读授权对第三方应用真的有效——logcat 里能看到 `clip={application/json {U(content)}}`，**无 `SecurityException`**。选 **微信** → 微信弹出「发送给朋友 / 添加到微信收藏」两个入口，说明微信侧也接受这个 Intent；**未真正发送**（不代用户往聊天里发东西），要不要发由用户自己点。
- **未覆盖**：软键盘遮挡、大字 2.0× 窄屏；校验错误态的红色提示文字也没能在真机上截到（自动输入法干扰）。

### 门禁

`gradle testDebugUnitTest lintDebug detekt verifySpecSync` → **BUILD SUCCESSFUL**：单测 **158 个类 / 1306 条 / 0 失败 / 0 错误 / 1 跳过**（含新增 `KbUserEntryTest`，以及既有 `EnglishStringsParityTest` / `KbTierLabelGuardTest` 全绿——后两者正是这次最容易被新字符串与新层级档撞坏的两条）；lint **0 error** / 169 warning（与改前同一批既有告警，无新增）；detekt **0 issues**；`verifySpecSync` 通过（四份文档的版本锚点与 schema 一致）。原始日志见 `E:\ASHKB\v1216-kbuser-gate1.log`。

## [v1.2.16] 附 · 真机验收清单与 ⑦ 复现手册入库（2026-11-05）

**没有改一行代码，入库的是两份「怎么验」的文档。** 加 `docs/` 目录（仓库此前没有这个目录）。

### 为什么现在写这两份

`HANDOFF-STATUS.md` §2 与 §7-B 里堆着一批「需要真机」的待办，但它们长期是一句话（「WebDAV 真实网络 20 MB 附件往返」），没有判据，于是每轮真机走查都能得出「装上、点两下、说不清」的结果。更具体的教训是 `⑦ 恢复演练首次点击无反应`：`BackupRepository.kt` 与 `BackupViewModel.kt` 的 `Log.*` 调用数**是 0**（全项目只有 4 个文件用 `Log`），所以当年「logcat 里没看到异常」是**空证据**——这条缺陷记了这么久，其实从来没有过判定依据。

### 新增文件

- **`docs/v1215-device-acceptance.md`**（415 行）：9 个真机用例，按「失败代价从高到低」编号，但给出实际执行顺序 **4 → 1 → 3 → 5 → 2 → 6 → 7 → 8 → 9**（升级兼容必须先做；#3 会真覆盖库、#5 会改档案；#1 与 #3 同页）。每条都带**可判定判据**而不是「看看有没有问题」：⑦ 的判定表是「`_busy` 是否翻转 × 台账演练条数」，四格各自对应「通过 / 真缺陷（无守卫）/ 真缺陷（没进函数）/ 无法判定」；⑧ 给了超时与截断各自的失败签名；⑥ 明确写了**报表统计全是本地 Room 查询，飞行模式造不出失败**，所以 Error 态建议记「无法判定」而不是为它去动数据库。
- **`docs/v1215-repro-⑦-drill-first-click.md`**（145 行）：⑦ 的静态排查记录 + 五个可证伪假设（H1 已进入但无反馈 / H2 无守卫导致重复演练 / H3 注入坐标假象 / H4 被前一操作占住 / H5 `wal_checkpoint(TRUNCATE)` 同步阻塞），每个给判据与 PowerShell 取数步骤。**故意没改代码**——改了会改变 H1/H2 的观测结果，得先取基线。

### 入库前做了脱敏

仓库是 **PUBLIC**，而验收清单里原本写着本机 WebDAV 靶机的临时隧道地址与测试口令，已替换成 `<TUNNEL_URL>` / `<TEST_PASSWORD>` 两个占位符，并在 0.3 节加了「这是占位符，不是漏填」的说明与现取命令（隧道每次重启都换地址，口令在 `dav-harness/wsgidav.yaml` 的 `simple_dc.user_mapping` 里）。真实值只留在本地 `E:\ASHKB\release-tooling\dav-harness\`（不入库）。

### 顺带记下的三条环境事实

1. **项目没有 gradle wrapper**——必须 `. E:\ASHKB\build-env\env.ps1` 后 `gradle -p E:\ASHKB\patient-health-app …`。
2. **备份页截图必然全黑**：`BackupScreen.kt:72` / `BackupRecoverySection.kt:155` / `BackupSheets.kt:57` 调了 `SecureWindow()`（FLAG_SECURE）。这不是 bug，`uiautomator dump` 不受影响——清单里的两个助手函数 `Get-UiDump` / `Find-UiNode` 就是为此写的。
3. **自签名证书这条路走不通**：app 用默认 `SSLContext` 且 `targetSdk=34`，Android 7+ 不信任用户安装的 CA ⇒ 必然 `SSLHandshakeException`。靶机改成本机明文 HTTP + cloudflared quick tunnel 在前面终止 TLS，对外是 `*.trycloudflare.com` 的真证书，**不改一行 app 代码**。

## [v1.2.15] — 2026-11-05

**一份外部 UI 审查报告的完整落地，外加一个此前只补了测试没进发布产物的诚实说明。** 无库结构变更（`ASHKB_DB_VERSION` 仍 21），可覆盖安装。

### 这一版里有什么

来源是外部审查报告 `C:\Users\weant\Documents\Qoder\2026-09-28\a6159f90\ASHKB-UI修改建议-v1.2.14.md`（基线 `ab0b622`，作者环境无 JDK/Gradle/ADB，未构建未真机）。报告列了 18 项主张，我**先逐条对源码核实再动手**——报告自己就写着「不能用旧截图直接判定当前版本仍有同样问题」。核实的结论是：**14 项成立、2 项不成立、2 项描述有偏差但缺陷真实**。

按报告建议的四批顺序落地，每批一次提交、各自跑门禁与负向对照：

| 批次 | 项 | 提交 | 一句话 |
|---|---|---|---|
| 1 | P0-1 / P0-2 / P0-3 | `5f98023` | AI 导入会串类型、导入失败会崩进程还吞掉原文、急救二维码静默截断过敏 |
| 2 | P1-4 / P1-5 / P1-6 | `3c9b1e0` | 附件同步与校验能并发进入、快照撤销的确认块渲染在看不见的地方、病程删除不确认就落库 |
| 3 | U-1～U-5 | `38c106d` | 读屏听不到 / 大字号把数挤坏 / 统计失败后永远转圈 / 疼痛用分钟做单位 / 校验失败也擦掉输入 |
| 4 | V-1 / V-3 | `a8bdff9` | 根容器前景与底色不同源、趋势图只有手势能读到单日数值 |

另有 **`061473f`**（HIGH-4 恢复互斥补测试）：`restore()` 的 `Mutex` 早就存在但零测试覆盖，这个提交把**锁本身**抽成 `domain/RestoreGate.kt` 并补了 9 条测试。它落在 v1.2.14 的发布提交 `0be35d8` **之后**，所以**是随本版第一次对外交付**。行为零变更，只是把「至多一个临界区」从注释变成断言。

### 经核实不成立、因此没改的两项

- **V-2**（「运动页把首要任务后置」）：报告引的 `ExerciseScreen.kt:360-422` 是 `PrescriptionHero` **内部**的 warmup → lifestyleNotes → posture，本来就长在处方 hero 里；而 hero 是 `LazyColumn` 的第一个块（`ExerciseScreen.kt:116-118`），处方的确是首屏第一眼看到的东西。不成立。
- **V-4**（「长编辑页返回会丢未保存内容」）：报告要的「药品多步编辑 step 2 按返回先去 step 1」在 `MedEditScreen.goBackStep()` 里早已实现（`step.value == 1` 才真正 `onBack()`）。缺的只是「有未保存改动时确认」这一层，而全项目本来就没有 `BackHandler`，属另一件事，不在本版范围。

### 描述有偏差、但缺陷真实的两项

- **U-5**：报告说「只要百分比能解析就清空输入」——实际清空条件是有条件的 `if (parsed != null)`。但**缺陷是真的**：名称留空或百分比越界时 `parsed` 同样能解析，于是校验失败也会把用户输入擦掉，而那是屏幕上唯一的一处原文。
- **P0-1**：报告说「会保存两份旧预览」——实际更糟：两个 `remember` 都用**当前 kind 的** `pasted` 重算，若另一类型的 `*_parsed` 仍为真，会**把当前类型文本当另一种格式解析**，预览是错的、保存按钮被误启用，点下去两份错误数据一起落库。

### 必须说清的边界

- **V-1 只是「显式化」，不是「修好了深色对比度」**。报告要求改后用 v1.2.14 深色截图验证导航文字、报表标题、分隔线，并强调未复验前不得写成确定回归。本环境**没有设备、没有截图**：`onBackgroundDark = 0xFFE7EEF3` 与 `onSurface` 明度差很小，视觉风险在代码层面无法证伪。**深色下是否真有文字过暗，仍待真机截图确认。**
- **`restore()` 的五步业务本身仍无 JVM 测试**，真机路径依旧未验；`061473f` 只补上互斥这一层。
- **`webdav_config` 明文凭据迁移（`BackupRepository.kt:62-81`）仍零测试覆盖**，性质相同（受 `AndroidKeyStore` 限制，JVM 验不了）。

### 门禁

`E:\ASHKB\v1215-release-gate1.log`：`gradle testDebugUnitTest detekt lint verifySpecSync` → 结果见发布提交。四次批次门禁分别在 `v1215-p0-gate1.log` / `v1215-p1-gate1.log` / `v1215-u-gate4.log` / `v1215-v-gate1.log`，**detekt 全程 0 issues 且未新增任何基线条目**（每次撞到 `LongMethod` 都是拆函数改代码，不是往 baseline 里塞豁免）。

四批合计 **33 条负向对照全部实测变红**（批次 1 六条 / 批次 2 六条 / 批次 3 十一条 / 批次 4 七条；外加 HIGH-4 的三条，见下方对应小节）。做法一律是改坏代码 → 跑测试 → 确认有测试变红 → 还原，脚本在 `finally` 里全量还原并事后 `git status` 复核。

### 为什么单测从 1220 涨到 1288

新增 68 条，全部是守卫：AI 导入的 kind 隔离与异常兜底、急救二维码省略数、附件同步互斥闸、恢复来源归属、删除确认、输入框与 dock 的读屏语义、图表的自适应判据（`AdaptiveLayoutTest` 12 条纯函数）、Loading/Error/Content 三态、逐日数值列表的两条排版规则。其中相当一部分是**源码静态断言**——因为 Compose 渲染、深色外观、真实 `AndroidKeyStore` 在 JVM 上都观测不到，但「有人把 `catch` 里的 `clearDraft` 加回来」「有人把 `GridCells.Adaptive` 改回 `Fixed(2)`」这类退化可以在源码层面钉住。

写这类测试时踩到一个值得记的坑：`contains` 只能证明「字还在」，不能证明「它管用」——把 `if (origin == X)` 改成 `if (false && origin == X)` 时子串断言照样绿。所以关键断言改成了**整行相等**。

## [v1.2.14] — 2026-11-04

**两个已经写完、过了门禁、但漏在 v1.2.13 发布提交之外的补丁，本版补发。** 无功能新增、无库结构变更（`ASHKB_DB_VERSION` 仍 21）。

### 为什么要发这一版

`git log` 的实际形状是：v1.2.13 的发布提交 `373f4a9` 之后，`main` 上又落了 `43043d1`（S-6）与 `86579d4`（补记卡）两个补丁——两个都在文档里被记作「未发版」，但**都已经提交并推送**，于是 `HEAD` 与 `v1.2.13` 之间隔了两个从未对外交付的修复。

逐条核对 `373f4a9` 时点后确认：**线上 v1.2.13 拿到的是旧的备份规则**（`backup_rules.xml` 里仍然只有 `<exclude domain="database" path="ashkb.db" />`），S-6 指出的数据外流面在已发布版本里是真实存在的。所以这一版的主项是一个**安全修复**，而不是常规迭代。

### S-6：系统云备份改为整域排除（提交 `43043d1`）

`res/xml/backup_rules.xml` 与 `res/xml/data_extraction_rules.xml` 都改为对 `database` / `sharedpref` / `file` / `root` / `external` **五域整域** `path="."` 排除，且 `data_extraction_rules.xml` 的 `cloud-backup` 与 `device-transfer` **两段都覆盖**（换机整包搬迁同样会搬走明文附件）。

原来那条 `<exclude domain="database" path="ashkb.db" />` 的含义是「除 `ashkb.db` 外其余全随系统备份走」，实际落在范围内的高敏内容至少还包括：`shared_prefs/vault_config`（恢复码的 Keystore 密文）、`shared_prefs/webdav_config`（WebDAV 地址与账号）、`files/checkup_attachments/`（**明文**化验与影像附件）、`files/exports/`（**明文**报告 PDF 与钥匙扣二维码 PNG）、崩溃日志与 `-wal` / `-shm` 旁文件。

守卫：`BackupRulesCoverageTest` 5 条纯静态解析（全域覆盖 / 两段都覆盖 / 禁 `<include>` / 清单仍 `allowBackup="false"` 且仍引用两文件 / 域名取值合法），两次负向对照均命中。README 同步补「已知的边界与取舍（知情披露）」五条（Argon2id 反向不兼容、S-2 单一 vault key、S-4 活动库明文、S-6 云备份关闭、恢复码需设备凭证 + 剪贴板 60 秒清除）。

### 补记卡不随药单变化刷新（提交 `86579d4`）

在「我的 → 药单管理」停用并永久删除某支药后，今日页「昨天还有 1 剂未记录」补记卡仍挂着那支药，要 `force-stop` 重启才消失。根因是 `TodayViewModel._yesterdayPending` 只在构造 / 跨日广播 / 本页打卡跳过时重算，「在别的页面改了药单」不在其中；而 `refreshYesterdayPending()` 读的正是 `listActive()`。

修法是在 `init` 里订阅活跃药单：

```kotlin
viewModelScope.launch {
    repo.observeMedications().collect { refreshYesterdayPending() }
}
```

选「观察活跃药单」而不是「删药后通知一次」的理由：停用（`UPDATE medications SET is_archived = 1`）与删除（`DELETE FROM medications`）写的是同一张表，Room 的 `InvalidationTracker` 都会让 `observeActive()` 重发新值，一处订阅盖住两条路径。

守卫：`TodayYesterdayPendingRefreshTest` 5 条（init 订阅 + collect 重算 / 重算读 `listActive()` / 停用与删除都会发新值 / 补记卡仍走 `PendingDoses.unsettledOn` 唯一口径 + 空药单空卡），负向对照命中。

### 门禁

- 两个补丁各自的门禁：`E:\ASHKB\s6-gate1.log` 全绿 146 文件 / 1215 条；`E:\ASHKB\stale-pending-gate1.log` 全绿 147 文件 / 1220 条（detekt 0、lint 171 = 0 Error、verifySpecSync 过）。
- 本版 bump 后重跑：见 `E:\ASHKB\v1214-gate1.log`。
- **无库结构变更**，`ASHKB_DB_VERSION` 仍 **21**，可覆盖安装。

## [未发布] — 2026-11-04 · 外部 UI 审查批次 4（V-1 / V-3）

（**已随 v1.2.15 发布**；本小节保留落地时的原始记录。）

**这是外部审查报告的最后一批。** 报告 §三 的 V-1～V-4 四条「视觉」项里，V-2 与 V-4 经核实**不成立**（见批次 1 的核实记录：V-2 引的 `ExerciseScreen.kt:360-422` 本来就在 `PrescriptionHero` 内部，处方的确是首屏第一个块；V-4 要的「step 2 返回先去 step 1」在 `MedEditScreen.goBackStep()` 里早已实现），所以真正落地的是两条。

### V-1：根 `Scaffold` 显式声明内容前景色（`AppShell.kt`）

**缺陷形态**：`AppShell.kt:217` 的根 `Scaffold` 只传了 `containerColor = Color.Transparent`，没传 `contentColor`。不传时 `Scaffold` 从 `LocalContentColor`（由主题 `surface` 派生）取默认前景，而这个容器的**底色已经被页面自己接管**（透明的意义就在这里，见该处 v1.1.6 的注释）。前景按 surface 走、底色按页面走，两者不同源。绝大多数页面都显式写了 `color = …`，所以肉眼几乎看不出；真正受影响的是「没写」的地方——那里会吃到这条隐式前景色。

**修法**：补 `contentColor = MaterialTheme.colorScheme.onBackground`，让「默认前景」与「默认底色」同源。改动 7 行（1 行代码 + 6 行注释写清为什么）。

**必须说明的边界**：报告要求改后用 v1.2.14 的**深色截图**验证导航文字、报表原始标题、分隔线，并强调「未复验前不得写成当前版本的确定回归」。本环境**没有设备、没有截图**，因此：
- 这条改动是**显式化**，不是「修好了一个可见的对比度缺陷」——`onBackgroundDark = 0xFFE7EEF3` 与 `onSurface` 的明度差很小，视觉风险在代码层面无法证伪；
- 深色下是否真有文字过暗，**仍然待真机截图确认**，本条不做结论。

### V-3：图表补「逐日数值」文本列表（新组件 `DailyValuesList.kt`）

**缺陷形态**：完整趋势图（`ui/components/TrendChart.kt`）只有**拖动手势**能读到单个点——`.pointerInput { detectHorizontalDragGestures(...) }` 在 `:250-261`，`.semantics { contentDescription = a11y }` 只给一句整段摘要。读屏用户听不到逐日值；手指粗或抖的人也停不住。图上方那行 `ReadoutRow` 只有「当前 / 较首次 / 均值 / 超阈值次数」，不含任何一天的具体数值。

**修法**：新增 `app/src/main/java/com/ashkb/app/ui/components/DailyValuesList.kt`（141 行，全 LF）：

- 一个 `TextButton`（`heightIn(min = 48.dp)`，文案自带天数：`逐日数值（%1$d 天）` / `收起逐日数值（%1$d 天）`），默认**收起**；
- 展开后按行列出 `MM-dd` + 数值 + 单位，行高 ≥ 40dp，整行 `.semantics(mergeDescendants = true) { contentDescription = "$fullDate $text" }` —— 读屏一次读完「完整日期 + 数值 + 单位」；
- 展开态列表自身 `.heightIn(max = LIST_MAX_HEIGHT /* 220.dp */).verticalScroll(...)`：外面是 `ModalBottomSheet` 的普通不可滚 `Column`，三十天以上的数据不设上限会把整张 sheet 顶出屏幕、连收起按钮都够不到；
- 折叠状态用 `rememberSaveable`：展开到一半转屏又收起来，等于白点。

两处调用点（同数据源、同单位，不做二次取数）：
- `ui/report/ReportScreen.kt` 的展开 sheet，紧跟 `TrendChart(...)` 之后：`DailyValuesList(points = s.points, unit = s.unit)`；
- `ui/wellness/WellnessVitalsSections.kt` 的体重卡：`DailyValuesList(points = points, unit = "kg")`。

**为什么不塞进 `TrendChart`**（本批次唯一的架构约束）：`config/detekt/baseline.xml` 里 `TrendChart` 的 `LongMethod` / `CyclomaticComplexMethod` 是按**完整签名**登记的，加一个形参就会让基线失配、旧问题重新冒出来——批次 3 在 `OverviewPage` 上已经踩过一次。所以 `TrendChart.kt` 本轮**一个字都没改**（`git diff` 为空），新组件由调用点各取所需。

**数值/单位排版**（`internal fun dailyValueText`）：整数不补 `.0`（`7` 而非 `7.0`）、小数保留一位、`/10` 这类后缀式单位直接贴（`7/10`）、`kg` 这类词式单位留一个空格（`65.2 kg`）、`" mmHg"` 这种自带前导空格的先 `trim()` 再拼，避免双空格。日期口径 `dailyDateText` 与坐标轴刻度一致取 `MM-dd`（完整年份在语义描述里）。

### 新增字符串（按字节插入、CRLF 保留）

`values/strings.xml`（现 CRLF=1549 / LF=1552）与 `values-en/strings.xml`（现 CRLF=1475 / LF=1478）各 2 条，按 name 字母序插在 `trend_down_to` 之前：`trend_daily_hide`（zh「收起逐日数值（%1$d 天）」/ en「Hide daily values (%1$d days)」）、`trend_daily_values`（zh「逐日数值（%1$d 天）」/ en「Daily values (%1$d days)」）。

### 新增测试（13 条）

`app/src/test/java/com/ashkb/app/ui/components/DailyValuesListTest.kt`（70 行，全 LF，**8 条**）——测两个纯函数：整数不补小数点 / 小数保留一位 / 后缀式单位粘贴 / 词式单位留空格 / 空与空白单位退化 / 完整日期取月日 / 跨年取月日 / 非标准长度原样返回不崩。

`app/src/test/java/com/ashkb/app/ui/UiUxBatch4GuardTest.kt`（120 行，全 LF，**5 条**）——源码静态断言（V-1 与 V-3 都要真机渲染才能观测，但退化能在源码层面钉住）：
1. 根 `Scaffold` 必须含 `contentColor = MaterialTheme.colorScheme.onBackground`，且 `containerColor = Color.Transparent` 这条前提仍在（前提变了要重新评估）；
2. 报告页展开 sheet 里 `TrendChart` 之后必须有 `DailyValuesList(points = s.points, unit = s.unit)`；
3. 体重卡必须有 `DailyValuesList(points = points, unit = "kg")`；
4. **不许把逐日列表塞进 `TrendChart`**（不含 `dailyValues: Boolean` 形参、不含 `DailyValuesList(` 调用）；
5. 默认必须收起（`mutableStateOf(false)`）、必须用 `rememberSaveable`、展开后必须限高滚动。

辅助函数说明：`body()` 把**换行也压成单空格**再找锚点——Compose 的调用点几乎都是多行写的，用带 `\n` 的字面锚点在不同文件里必然 0 命中（这个坑在批次 3 的负向脚本里踩过）；`code()` 剥掉纯注释行，因为改动的注释里会引用旧写法。

### 七条负向对照（全部实测变红，日志 `E:\ASHKB\v1215-v-negctl.log`）

| 变异 | 变红的测试 |
|---|---|
| V-1 删掉 `contentColor` | `根 Scaffold 必须显式声明内容前景色…` |
| V-3 报告页摘掉 `DailyValuesList` | `报告页展开图必须有逐日数值列表，且与图表同数据源同单位` |
| V-3 体重卡摘掉 `DailyValuesList` | `体重卡也必须有逐日数值列表` |
| V-3 默认展开（`mutableStateOf(true)`） | `逐日列表必须默认收起…` |
| V-3 展开列表去掉 `.heightIn(max = …)` | `逐日列表必须默认收起…` |
| V-3 把 `DailyValuesList` 塞进 `TrendChart` | `不许把逐日列表塞进 TrendChart，那会让 detekt 基线失配` |
| 数值排版退回 `value.toString()` | `后缀式单位直接贴上去` |

脚本 `E:\ASHKB\.tmp-negctl-b4.py`：备份到 `.tmp-negctl-b4-bak\`，`finally` 里 `shutil.copy2` 全量还原；判「是否捕获」**解析 `app/build/test-results/testDebugUnitTest/*.xml` 的 `failure`/`error` 子节点**，不靠 stdout 的 `FAILED` 行（中文用例名在 GBK 控制台是乱码）；每轮跑前先删该目录避免上一轮残留误判。跑完 `git status` 复核：七个锚点原状全部 `True`。

### 门禁 `E:\ASHKB\v1215-v-gate1.log`

`gradle testDebugUnitTest detekt lint verifySpecSync` → **BUILD SUCCESSFUL in 1m 51s**。单测 **157 文件 / 1288 条 / 0 失败 / 0 错误 / 1 跳过**（1275 → 1288，新增 13）；`detekt.xml` 仅空 `<checkstyle version="4.3"></checkstyle>`（0 issues，**未动基线**）；lint **138 issues / 0 errors / 130 warnings / 8 information**（128 → 130，新增 2 条都是 `PluralsCandidate`，落在 `trend_daily_values`/`trend_daily_hide` 的 `%1$d 天` 上——全项目 81 条同类警告都用 `%d` 单串，属既有口径，本轮不单开先例）；`verifySpecSync` 通过。版本号**未 bump**（仍 `versionCode = 126` / `versionName = "1.2.14"`，无功能新增、无库结构变更）。

### 外部审查报告至此全部处理完毕

| 批次 | 项 | 结果 |
|---|---|---|
| 1 | P0-1 / P0-2 / P0-3 | 已落地 |
| 2 | P1-4 / P1-5 / P1-6 | 已落地 |
| 3 | U-1 / U-2 / U-3 / U-4 / U-5 | 已落地（U-5 报告机制写错但缺陷真实） |
| 4 | V-1 / V-3 | 本轮落地（V-1 需真机深色截图复验） |
| — | V-2 / V-4 | 经核实**不成立**，不改 |

仍未做（与前几批一致，属真机欠账）：`restore()` 五步真机路径、`webdav_config` 明文凭据迁移的测试、恢复演练首次点击无反应（待办 ⑦）、WebDAV 20MB 附件真实下载（待办 ⑧）。

## [未发布] — 2026-11-04 · 外部 UI 审查批次 3（U-1～U-5）

（**已随 v1.2.15 发布**；本小节保留落地时的原始记录。）

**无障碍与大字号：读屏拿不到的表单语义、被硬编码列数挤坏的图表、失败后就永久转圈的统计页、两处用错单位/颜色的序列、以及一处「校验没过也把用户输入擦掉」。** 无库结构变更（`ASHKB_DB_VERSION` 仍 **21**）、无版本号 bump。

本批是同一份外部审查报告（`ASHKB-UI修改建议-v1.2.14.md`）的第三批。与前两批一样：先逐条对源码核实。U-1～U-5 **五项全部成立**，但 U-5 的机制与报告描述不同（见下）。

### U-4：疼痛评分用了「分钟」作单位，血压整条序列是报错色（`ReportScreen.kt`）

两处都是真错，且都在趋势页的迷你图上：

- 疼痛是 0–10 分的自评，`unit` 却传了 `R.string.exercise_minute_suffix`（`" 分"`）——读出来是「疼痛评分 6 分」还是「6 分钟」，取决于用户自己猜。概览页同一个数字写的是 `"%.1f/10"`，两处口径本来就不一致。改为 `unit = "/10"`。
- 收缩压整条序列传 `accent = cs.error`——**正常血压也画成红色**，于是「红色 = 出问题」这个约定在血压卡上彻底失效。更糟的是 `threshold = null`，即连阈值虚线都没有，用户没有任何参照能判断这条红线到底红在哪。改为 `accent = cs.tertiary`（与心率同类的中性序列色）+ `threshold = ClinicalThresholds.BP_HIGH_SYS.toFloat()`。

顺带给疼痛也补了 `threshold = ClinicalThresholds.PAIN_SEVERE.toFloat()`（7 分，医学上有据）。

**为什么没做成「只有超阈值的点用危险色」**：那需要改 `TrendChart` 的绘制逻辑（按点着色，而不是整条线一个 `accent`），改动面比调用点大得多，且这一批的定位是「先消掉主要误导」。整条中性色 + 阈值虚线已经让「哪一点越线」可读。

副作用：`exercise_minute_suffix` 从此全项目无引用，lint 报 `UnusedResources`，已从 `values` / `values-en` 两个 `strings.xml` 删掉。`exercise_minute_space_suffix`（晨僵在用）保留。

### U-3：统计加载失败后，页面永远停在「统计加载中…」（`ReportViewModel.kt` / `ReportScreen.kt`）

`refresh()` 失败时只往 `_message` 塞一条一次性 Snackbar，**没有任何状态位记录「这次失败了」**。而 `OverviewPage` / `TrendsPage` 的唯一判据是「数据是否为 null」，于是加载失败和「还没加载完」在界面上完全一样——用户等到的是一个永不结束的转圈。

修法是给 ViewModel 增加一条独立的状态：

```kotlin
private val _loadFailed = MutableStateFlow<String?>(null)
val loadFailed: StateFlow<String?> = _loadFailed
```

`refresh()` 开头清空、成功清空、失败写入。界面按「有没有旧数据」分两种：

- **首次失败**（`o == null` 且 `loadFailed != null`）→ 内联错误块 `StatsErrorBlock`（警示图标 + 原因 + 「重试」按钮），不再是加载骨架。
- **有旧数据时刷新失败** → 保留旧数据（清空更糟），但列表顶部钉一条 `StatsStaleNote`：「这次刷新失败了，下面的数字可能不是最新的。」+ 重试入口。

`StatsStaleNote` 特意放在 `LazyColumn` **外面**（`Column` 的第一行）而不是作为第一个 item：它是「这些数字现在能不能信」的依据，随列表滚走之后，用户只会看到一串毫无标记的旧数字。

### U-2：窄屏/大字号下被挤坏的三处（`ReportScreen.kt` / `TodayScreen.kt` / `WellnessScreen.kt`）

- **趋势小多图**：`GridCells.Fixed(2)` 硬编码两列。320dp 屏上每格只剩 ~138dp，标题与数值互相压。改为 `GridCells.Adaptive(minSize = trendGridMinCell(fontScale))`，跨列 item 用的 `GridItemSpan(maxLineSpan)` 语义不受影响。
- **体征三连格**（体温 / 血压 / 心率）：一行三个 `Box(weight(1f))`，字号放大后数值被压成竖排。改为按可用宽度与 `fontScale` 判据决定「一行三格」还是「上下排三行」。
- **服药操作按钮**（服用 / 跳过 / 顺延）：`Row` 里三个按钮，窄屏 + 大字号下会被挤出屏幕。改为 `FlowRow` 折行。

前两处共用新文件 `ui/components/AdaptiveLayout.kt` 里的两个**纯函数**：

```kotlin
internal fun trendGridMinCell(fontScale: Float): Dp   // 150.dp × fontScale.coerceIn(1.0f, 1.5f)
internal fun stackThreeStats(availableWidth: Dp, fontScale: Float): Boolean
```

写成纯函数而不是直接写进 composable，是为了能单测——判据本身（阈值、上下限）才是容易改错的地方，版式不是。上限 1.5× / 2.0× 的理由写在 KDoc 里：再往上抬，宽屏也会退成一列，留白没有任何收益。

**FlowRow 的坑（重要）**：`TodayScreen.kt:1046` 早就有一条注释记着「FlowRow 不能放进 `Row(Modifier.height(IntrinsicSize.Min))`」——foundation 1.7.3 下 `FlowRow` 不参与 `minIntrinsicHeight`，整行会量出 0 高、卡片被 `Surface` 裁掉。所以这次不是就地替换，而是把动作按钮**整块搬出**那个 `Row`，靠 `Spacer(Modifier.width(Size.doseRailWidth + Size.doseSpineWidth + Spacing.md * 2))` 缩进对齐。先试过直接替换，编译能过但违反了那条已知约束，已自行撤回重做。

另外按报告要求补齐了四个弹层的正文滚动（`ReminderSettingsSheet` / `LabDetailDialog` / 紧急联系人 `AlertDialog` / 运动打卡 `AlertDialog`），其中两个带输入框的同时加 `.imePadding()`。已核查 `BackupSheets` / `EmergencyEventSheet` / `AttachmentSheet` / `RecipesScreen` / `SupplementDetailSheet` **本来就有**（前两个还带 `imePadding`），未动。

### U-1：读屏拿不到「这是什么字段」和「我选中了哪个页签」（`Forms.kt` / `AppShell.kt` / `PageChrome.kt`）

- **`AshkbTextField`**：label 是一个独立兄弟节点，`BasicTextField` 自己没有 `semantics`，`isError` 只改边框与文字颜色。对读屏来说，聚焦到输入框听到的是一段没有名字的「编辑框」，字段错了也不知道错在哪。修法：给内层 `Column` 加 `.semantics(mergeDescendants = true) { if (isError) error(invalidText) }`，把 label + 输入框 + 尾部图标并成一个节点；`supportingText` 那一层加 `liveRegion = LiveRegionMode.Polite`，错误原因出现时会被朗读而不是静默。组件里**不重复**错误文案——`supportingText` 仍是唯一来源。
- **底部 dock**：每一项是 `.clickable(enabled = !selected)`，告诉读屏「这是可点击元素」，但不告诉它「这是一组页签里的第几个、当前选中哪个」。改为 `.selectable(selected = selected, enabled = !selected, role = Role.Tab)`。视觉零变化。
- **`SegmentedTabs`**：同一类缺陷（报告只点了 dock，但这是同一件事），一并改为 `.selectable(selected = on, role = Role.Tab)`。

### U-5：容差页「校验没过也把用户刚填的两格擦掉」（`LabToleranceScreen.kt`）

报告的结论对，但描述的机制不对——它说「只要百分比能解析就清空」。实际代码是 `if (parsed != null) { name = ""; percent = "" }`，而 `parsed` 只表示「这串能不能转成数字」，与校验是否通过无关。所以**名称为空、百分比越界这两种情况同样会清空**：用户正对着化验单慢慢录入，填错一次，两格就没了。

修法：`ToleranceAddCard` 的 `onAdd` 改成返回 `Boolean`（是否真的加进去了），`ToleranceAddRow` 内改为 `if (onAdd(name, parsed)) { name = ""; percent = "" }`。另一个缺陷是两格用的是 `remember` 而非 `rememberSaveable`——转屏 / 分屏 / 系统回收进程就丢稿，而这一页正好是「慢慢对照化验单一项项录入」的场景，改为 `rememberSaveable`。

### 新增测试（27 条）

`app/src/test/java/com/ashkb/app/ui/components/AdaptiveLayoutTest.kt`（12 条）：两个纯函数的边界（150dp 基准 / 360dp 两列 / 320dp 一列 / 1.3× 时 360dp 也降一列 / 上下限钳制 / 阈值处严格小于 / 2.0× 与 2.5× 同结果）。浮点比较用 `assertNear`（容差 0.01），并附 `cellWidth(available) = (available - 12f) / 2f` 把「可用宽 → 单格宽」的换算写死在一处。

`app/src/test/java/com/ashkb/app/ui/UiUxBatch3GuardTest.kt`（15 条）：源码静态断言，一次钉住 U-1～U-5 五项。理由同前两批（这些界面组件的依赖在 JVM 里搭不出来）。两个文本助手值得留意：

```kotlin
private fun norm(text: String): String = text.replace("\r\n", "\n").replace(Regex("[ \t]+"), " ")
private fun code(text: String): String =
    norm(text).lines().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")
```

`code()` 不是洁癖：本轮每处改动都在注释里引用了**旧写法**（「原来 `GridCells.Fixed(2)` 会…」），`assertFalse(contains(...))` 会命中注释而不是代码。**负向断言必须先去掉注释。**

### 负向对照（十一条，均实测变红后恢复）

| 变异 | 变红的测试 |
|---|---|
| U-4 疼痛单位改回运动分钟 | `疼痛评分的单位不能是运动分钟` |
| U-4 血压 `accent` 改回 `cs.error` | `血压整条序列不能用错误色` |
| U-4 血压 `threshold` 改回 `null` | `血压整条序列不能用错误色` |
| U-3 删掉 `_loadFailed.value = text` | `统计刷新失败必须单独建模，不能只发一条一次性提示` |
| U-1 dock 退回 `clickable(enabled = !selected)`（同时改 import） | `底部 dock 与分段控件要声明自己是 Tab 且带选中态` |
| U-1 把 `if (isError) error(...)` 改成 `if (false) error(...)` | `输入框要把 label 与错误并成一个读屏节点` |
| U-2 趋势小多图退回 `GridCells.Fixed(2)` | `趋势小多图不能硬编码两列` |
| U-2 服药按钮退回 `Row` | `服药操作按钮要能折行` |
| U-2 提醒设置去掉 `.verticalScroll(...)` | `已知会溢出屏幕的弹层正文必须可滚` |
| U-5 清空条件退回 `parsed != null` | `清空输入的条件必须是「父级接收了」，不是「百分比能解析」` |
| U-5 `rememberSaveable` 退回 `remember` | `容差页两格要用 rememberSaveable` |

负向对照脚本本身也踩了三个坑，记在这里免得下次重犯：① 锚点换行类型不匹配（`ReportScreen.kt` / `EmergencyScreen.kt` 是 CRLF，手写 `\r\n` 锚点在不同文件里命中 0 次）——加 `match_eol(data, s)` 按目标文件实际换行归一；② `accent = cs.tertiary,` 在文件里命中 2 次（血压与心率），必须带上 `threshold` 那一行才唯一；③ **判「是否被捕获」不能靠 stdout 里的 `FAILED` 行**（格式会变、中文名在 GBK 控制台是乱码），要解析 `app/build/test-results/testDebugUnitTest/*.xml` 里 `testcase` 下有没有 `failure` / `error` 子节点，且每轮跑前先删旧 xml。

### 门禁与状态

- 全门禁见 `E:\ASHKB\v1215-u-gate3.log`：BUILD SUCCESSFUL，**155 文件 / 1275 条单测，0 失败 0 错误 1 跳过**（1248 → 1275，新增 27 条）；detekt 0（`detekt.xml` 仅空 checkstyle 根）；lint **0 errors, 128 warnings, 8 information**；`verifySpecSync` 通过。
- 首跑 `v1215-u-gate1.log` 因 detekt 4 条失败：`OverviewPage` 加形参后**签名变化使基线两条 ID 失配**（`config/detekt/baseline.xml` 的 ID 写死完整签名），`VitalsHero` 涨到 86 行、`ContactFormDialog` 涨到 82 行。按「改代码、不新增基线」处理：三态上移到 `OverviewTab`（`OverviewPage` 签名恢复原样）、三格摆放抽成 `VitalsStatGrid`、两个复选行抽成 `ContactToggleRow`。
- 中途还撞到一个 Kotlin 约束：`val x by flow.collectAsStateWithLifecycle()` 是**委派属性**，`if (x != null)` 之后**不能智能转型**（`Smart cast to 'kotlin.String' is impossible`），得先 `.value` 取成局部值再用。
- 剩余批次：V-1（深色模式 `Scaffold` 未传 `contentColor`，**需截图才能定**）/ V-3（图表只有拖动手势，没有逐日数值文本列表）。V-2 / V-4 经核实不成立，不改。

## [未发布] — 2026-11-04 · 外部 UI 审查批次 2（P1-4 / P1-5 / P1-6）

（**已随 v1.2.15 发布**；本小节保留落地时的原始记录。）

**三处「按下去像没反应」的交互缺陷。** 无库结构变更（`ASHKB_DB_VERSION` 仍 **21**）、无版本号 bump、无新增字符串（全部复用既有文案）。

### P1-4：附件同步与校验没有互斥，双击会跑两遍（`BackupViewModel.kt` / `BackupSyncSection.kt`）

`syncAttachments()` 与 `verifyAttachments()` 都是「`viewModelScope.launch { … }` 里第一句才把进度态置空」。而 `viewModelScope.launch` 只把协程**排队**，从点击到协程真正执行之间有一段空窗——这段时间里按钮读到的 `running`（由 `attachSyncStage != null` 派生）仍是旧值。于是快速双击、或「点完同步在首个进度回调前再点校验」，两次都能穿过界面上的门。附件同步是逐字节上传，跑两遍不只是浪费流量，日志与计数也会对不上。

修法：新增独立的 `_attachOperationRunning: MutableStateFlow<Boolean>`，两个入口在**调用线程上同步**（即在 `viewModelScope.launch` 之前）`if (_attachOperationRunning.value) return` + 置 true，两处 `finally` 复位。按钮的 `running` 改由它派生，`attachSyncStage` 退回只负责进度文案。

这样闸落在 ViewModel 层，不依赖 Compose 的重组时序——**能测的也正是这一层**。

### P1-5：从「用该快照撤销」发起的恢复，确认步骤在屏幕外（`BackupViewModel.kt` / `BackupRestoreSection.kt`）

恢复是两步：先解密校验，再在**待确认块**里选模式并点「执行恢复」。这个待确认块过去固定渲染在恢复卡内部末尾，而「用该快照撤销」按钮所在的快照卡片排在恢复卡**下方**。从下方点撤销，待确认块出现在**上方那张卡里**——用户视角是「点了没反应」，然后重复点。

报告给了两种改法：把按钮改名成「校验快照…」，或把待确认块挪到页面顶层。前者与 `backup_snapshot_note`「撤销本身也是一次恢复」的口径打架；后者挪到哪都会坑到另一条路径。采用的第三条：**谁发起、谁显示**——新增 `enum class RestoreOrigin { PICKED_FILE, SNAPSHOT_UNDO }`，`verifyBytes` 多一个 `origin` 参数并写入 VM（两入口都经过它，三者一次性覆盖，所以不存在「两个入口同时推进」），恢复卡只在 `PICKED_FILE` 时渲染待确认块与结果行，`UndoSnapshotBlock` 自己渲染 `SNAPSHOT_UNDO` 的那一份。`cancelRestore()` 一并复位来源，否则下一次「选了文件、还没解密」的空窗里归属会停在上一次的撤销入口。

顺带把 `UndoSnapshotBlock` 的入参从 `onUndo: (String) -> Unit` 改成 `vm: BackupViewModel`——它现在要读五条 flow，再让父级转发反而更绕。

### P1-6：发作历史的删除按钮不问就删（`SymptomCards.kt`）

`FlareHistoryList` 的删除是一颗裸 `TextButton(onClick = { onDelete(f) })`，点下去 `vm.deleteFlare(it.id)` 立即落库。而同一屏的 `BasdaiList` 早就在用 `DestructiveAction`——两个删除按钮一个问一个不问，纯属历史遗留。

改为复用 `DestructiveAction`，文案全部沿用既有串：`flare_delete_confirm`（说清删的是哪一次发作）、`flare_delete_note`（连带撤销「已第 7 天」提醒）、`common_delete_irreversible`。**无需新增字符串。**

### 新增测试（8 条，均为源码静态断言）

`BackupBatch2GuardTest`（新建，6 条）：闸必须在起协程**之前**翻转、闸必须在 `finally` 里复位、按钮运行态必须由闸派生（不许退回 `attachSyncStage != null`）、待确认块只在发起它的那张卡里渲染、两处入口各自把来源写进 VM、取消恢复要把来源一并复位。

`FlareDeleteConfirmGuardTest`（新建，2 条）：删除必须走确认弹窗而不是直接回调落库、确认文案必须说清删的是哪一次发作以及连带后果。

静态断言的理由与批次 1 相同：`BackupViewModel` 的构造要 `AshkbApplication` / 仓库三件套 / `DateProvider`，JVM 里搭不出来；而真正会退化的是「闸的位置挪了一行」「`finally` 里漏了复位」这种一句话级别的改动。

其中 P1-5 那两条**最初写成 `contains` 断言，实测抓不住变异**——把条件改成 `if (false && restoreOrigin == …)` 时守卫仍然绿：子串意义上它确实「含有」该条件，但渲染被短路了。改成**整行相等**断言（`linesOf(...).contains("if (restoreOrigin == RestoreOrigin.SNAPSHOT_UNDO) {")`）后才真正变红。这条教训值得记住：`contains` 只能证明「字还在」，不能证明「它管用」。

### 负向对照（六条，均实测变红后恢复）

| 变异 | 变红的测试 |
|---|---|
| 把闸挪进 `launch` 体内（回到缺陷原状） | `互斥闸必须在起协程之前翻转，否则双击仍会一起穿过` |
| verify 的 `finally` 不复位闸 | `闸必须在 finally 里复位，否则一次失败就把按钮永久锁死` |
| `running` 退回 `attachSyncStage != null` | `按钮的运行态必须由闸派生，不能退回进度文案` |
| 撤销块不渲染待确认块（`if (false && …)`） | `待确认块只在发起它的那张卡里渲染` |
| 恢复卡不再按来源收窄（`if (pending != null)`） | 同上 |
| 删除退回裸 `TextButton(onClick = { onDelete(f) })` | `发作删除必须走确认弹窗` + `确认文案必须说清删的是哪一次发作`（2 条） |

### 门禁与状态

- 全门禁见 `E:\ASHKB\v1215-p1-gate1.log`：BUILD SUCCESSFUL，**153 文件 / 1248 条单测，0 失败 0 错误 1 跳过**（1240 → 1248，新增 8 条）；detekt 0（`detekt.xml` 仅空 checkstyle 根）；lint **0 errors, 128 warnings, 8 information**（136 issues，与批次 1 完全一致，无新增）；`verifySpecSync` 通过。
- 剩余批次：U-1～U-5（无障碍与大字体）、V-1 / V-3（视觉，V-1 需截图才能定）。

## [未发布] — 2026-11-04 · 外部 UI 审查批次 1（P0-1 / P0-2 / P0-3）

（**已随 v1.2.15 发布**；本小节保留落地时的原始记录。）

**三个「会让人看到错的数、丢数据、或者放心地依赖一张不完整的纸」的缺陷。** 无库结构变更（`ASHKB_DB_VERSION` 仍 **21**）、无版本号 bump。

来源是一份外部审查报告（`ASHKB-UI修改建议-v1.2.14.md`，基线 `ab0b622` = v1.2.14），作者环境无 JDK / Gradle / ADB，未构建也未真机。所以本轮**先把报告 18 项逐条对源码核实**，再只落地经核实成立的；报告里 V-2 与 V-4 经核实**不成立**（详见「核实结论」），一律不改。

### 核实结论（18 项）

- **成立**：P0-1、P0-2、P0-3、P1-4、P1-5、P1-6、U-1、U-2、U-3、U-4、V-3。
- **不成立**：**V-2**——报告引的 `ExerciseScreen.kt:360-422` 是 `PrescriptionHero` **内部**（warmup → lifestyleNotes → posture），而当日处方 hero 本身在 `:116-118`，位于这些内容**之前**，「首要任务被辅助信息后置」不成立。**V-4**——全项目 `BackHandler` 零匹配属实，但报告要求的「药品多步编辑 step 2 返回时先回 step 1」**已经实现**（`MeEditScreen.kt:104` `rememberSaveable` 的 `step` + `:316-318` `goBackStep()`，返回键与顶栏都走它），缺的只是「有未保存改动时确认」这一层，且报告把它描述成完全没做。
- **描述有偏差**：**U-5**——`LabToleranceScreen.kt:195-206` 的「清空输入」是有条件的（`if (parsed != null)`），并非「只要百分比能解析就清空」；真实缺陷是 `onAdd(name, parsed)` 无校验，外加 `name`/`percent` 用了 `remember` 而非 `rememberSaveable`（旋转丢稿属实）。
- **需实测才能定**：**V-1**——`AppShell.kt:216-223` 确实没给 `Scaffold` 传 `contentColor`，但是否真导致深色下文字过暗要截图比对，报告自己也说「需先验证」。

### P0-1：AI 导入的两个预览会互相污染（`CheckupLabImaging.kt`）

`AiImportDraftStore` 里 `labParsed` / `imagingParsed` 是**两个互相独立**的常驻标志（`AiImportDraft.kt:67-127`，`setDraft`/`clearDraft` 都只碰本 kind）。而 sheet 里的 `pasted` 是「**当前 kind 的**草稿」：

```kotlin
val pasted = if (kind == ImportKind.LAB) labDraft else imagingDraft
val labImport = remember(pasted, labParsed) { if (labParsed) parseLab(pasted) … else null }
```

旧写法只判自己的标志、不看 kind。于是「先在化验入口解析过一份化验单 → 关掉 → 再打开影像入口」时，`pasted` 已经是影像文本，`labParsed` 却仍是 true，这段 remember 会**把影像文本当化验单解析**。后果不只是「预览驴唇不对马嘴」：`SheetSaveButton` 的 `enabled = labImport != null || imagingImport != null` 因此变可用，点下去 `labImport?.let { importLabReport(it) }` 与 `imagingImport?.let { … }` **两个 import 一起落库**。

修法：两个 `remember` 的键都加上 `kind`，体内各加一个 `kind == ImportKind.X` 判断。收窄后只有当前 kind 自己的标志能唤起它自己的预览。

### P0-2：AI 导入失败会掀翻进程，且顺手删掉用户原文（`CheckupViewModel.kt`）

`CheckupLabImaging.kt:872-882` 起协程后立刻 `onDismiss()`，而 `importLabReport` / `importImagingReport` 的 `viewModelScope.launch` **没有 try/catch** —— 仓库层任何异常都走默认处理器，直接终止进程。用户看到的是「点保存，App 没了」。

更糟的是草稿：旧代码无论成败都 `clearDraft(kind)`，一旦失败，那份几十行、用户刚从别处粘过来的原文就没了。

修法：两个入口的 `launch` 体整体包 `try`，先 `catch (e: CancellationException) { throw e }`（取消不是失败，与 `AlarmRegister.kt:109-111` 同口径），再 `catch (expected: Exception)` 发一条 Snackbar。**失败分支不清草稿**——那是用户唯一还能拿回原文的地方；成功路径仍清，且只清本 kind。

`onDismiss()` 抢在异步完成之前执行是既有设计，不改：改成「等结果再关」会让 sheet 在网络或大量写入时卡住，而 Snackbar 本来就能回显。

### P0-3：急救二维码静默丢掉超出上限的过敏（`EmergencyQr.kt` / `ReportViewModel.kt` / `ReportPdfWriter.kt`）

`EmergencyQr.MAX_ALLERGIES = 4`，`allergiesOf` 末尾 `.take(MAX_ALLERGIES)` **静默截断**，而 `payload()` 返回 `String?` ——「截掉了几条」在类型上根本无法表达。于是 PNG 与打印版 PDF 都毫无提示，用户拿到的是一张**看起来完整**的贴纸。

（报告没提的一点：`ReportPdfWriter.kt` 的打印版嵌的是**同一个**被截断的二维码，所以报告建议的「完整信息见 PDF」那句文案在事实上是错的——PDF 里并没有完整的二维码。）

修法：
- 新增 `data class Payload(val text: String, val omittedAllergies: Int)` 与 `payloadWithMeta(...)`；`payload(...)` 保留为薄包装，既有 11 条测试与其它调用点零改动。
- `allergiesOf` 改为**先去重再截断**（「青霉素」写两遍不该白挤掉一条真过敏），返回 `AllergySelection(kept, omitted)`。正文里**不出现**省略数——扫码的是急救人员，不是来对账的。
- PNG 侧：`generateEmergencyQrPng` 加第四个回调 `onPartial(omitted, limit)`，**先于 `onReady` 调用**（分享面板是系统界面，会盖住 Snackbar）。
- PDF 侧：二维码下方印一行 `emergency_qr_partial_note`（`warn = true`），文案指向「本页上方印的是完整过敏清单」——那行 `:425` 确实是完整原文。

### 新增测试（11 条）

- `EmergencyQrTest` +4：省略数如实上报（且正文不出现省略数）/ 未超上限时为 0 / **重复条目先去掉再算上限** / 全缺时 `payloadWithMeta` 也返回 null。
- `AiImportKindGuardTest`（新建，3 条，源码静态断言）：两个 `remember` **键里必须有 kind**、**体内必须有 kind 判断**、**两条收窄条件互斥**（否则保存按钮会同时触发两个 import）。
- `AiImportFailureGuardTest`（新建，4 条，源码静态断言）：两个入口必须捕获异常、必须有用户可见回显、取消要原样抛出、**失败分支不许出现 `clearDraft` 且成功路径仍要有**。

两处写成静态断言的理由相同，且与 HIGH-4 那条一脉相承：`CheckupViewModel` 的构造要 `AshkbApplication` / `HealthRepository` / `AttachmentRepository` / `BackupRepository` / `DateProvider`，JVM 里搭不出来；而真正会退化的不是「异常会不会抛」，是「catch 里多了或少了一句 `clearDraft`」。其中 `AiImportFailureGuardTest` 第 4 条正是钉住「有人图省事把清理挪进 `finally`」这种看起来更整洁的改法。

### 负向对照（六条，均实测变红后恢复）

| 变异 | 变红的测试 |
|---|---|
| 去掉 `kind == ImportKind.LAB` 判断（回到旧写法） | `化验预览必须同时按 kind 与 labParsed 收窄` + `两个预览的收窄条件互斥`（2 条） |
| 从 `remember` 的键里去掉 `kind` | `化验预览必须同时按 kind 与 labParsed 收窄`（`AiImportKindGuardTest.kt:30`） |
| 删掉影像导入的 `catch (expected: Exception)` | `影像导入失败时必须捕获异常` + `失败分支不许清草稿`（2 条） |
| 在失败分支里补回 `clearDraft(ImportKind.IMAGING)` | `失败分支不许清草稿——那是用户唯一还能拿回原文的地方`（`AiImportFailureGuardTest.kt:74`） |
| `omitted = 0`（截断重新静默） | `超出上限时把省略条数报给调用方` + `重复条目先去掉再算上限`（2 条） |
| 去掉 `.distinct()`（重复条目占用名额） | 同上（2 条） |

### 门禁与状态

- 全门禁见 `E:\ASHKB\v1215-p0-gate1.log`：BUILD SUCCESSFUL，**151 文件 / 1240 条单测，0 失败 0 错误 1 跳过**；detekt 0（`detekt.xml` 仅空 checkstyle 根）；lint **0 errors, 128 warnings**（既有 127 + 新增 1 条 `PluralsCandidate`：`emergency_qr_partial_note` 里的 `%d ... allergies` 在英文里需要复数形式，属**既有口径**——全项目 81 条同类警告都用 `%d` 单串，本轮不单开先例）；`verifySpecSync` 通过。
- 中途 detekt 报过一次 `writeEmergencyCard is too long (88). The maximum length is 80`（把二维码那段内联进去后超了）。修法是把二维码那一段抽成 `private fun writeEmergencyQr(context, d, c)` —— 与「新问题改代码，不进基线」的口径一致。
- 剩余批次（P1-4～P1-6、U-1～U-5、V-1、V-3）尚未开始。

## [未发布] — 2026-11-04 · HIGH-4 的恢复互斥补上真测试（此前零覆盖）

（**已随 v1.2.15 发布**；本小节保留落地时的原始记录。）

**行为零变更的测试补强**：`restore()` 的串行化从「注释里写着有锁」变成「机器守着这条性质」。无库结构变更、无版本号 bump。

### 缺陷形态（不是代码 bug，是证据缺口）

HIGH-4 早在 v1.1.1 就修了——`BackupRepository.restore()` 是全应用唯一「清表 + 重写全部医疗记录」的路径，并发两次会互相拍到对方写到一半的库，于是加了一把 `Mutex`。**但这把锁一条测试都没有**，原因很实在：

```
KeyStoreException: AndroidKeyStore not found
```

`restore()` 起手就是 `VaultKeyStore.getOrCreate()`（走 `AndroidKeyStore`），外加真实 Room 库与 `filesDir/backups` 下要落盘的加密快照。本机 JVM 上实测直接抛上面那句，一行都进不去。于是「并发两次恢复会不会把库写坏」这件事，只能靠人读代码相信——而这恰好是本项目最不该靠相信的一条路径。

### 修法：把锁本身抽出来，业务一行不动

新增 `app/src/main/java/com/ashkb/app/domain/RestoreGate.kt`：

```kotlin
internal class RestoreGate {
    private val mutex = Mutex()
    suspend fun <T> run(block: suspend () -> T): T = mutex.withLock { block() }
}
```

`BackupRepository` 的 `private val restoreMutex = Mutex()` 换成 `private val restoreGate = RestoreGate()`，调用点 `restoreMutex.withLock { … }` 换成 `restoreGate.run { … }`。**五步业务（pre-restore 快照 → 覆盖写入 → 双校验 → 台账登记）一个字没改**，锁的顺序与范围也没变。

为什么抽出的只是锁、不是整个恢复流程：可测的那部分是「任意时刻至多一个临界区」，不可测的那部分是「五步业务是否全对」——后者要真机，抽多少层都变不出来。抽锁把前者从注释变成断言，这是能在 JVM 上拿到的全部收益。

### 新增 `RestoreGateTest`（6 条）

- **并发不重叠**：16 个任务用 `Dispatchers.Default` 真实线程同时冲闸门，临界区内自旋 50 次 `yield()`（交线程但**不释放锁**，让重叠有机会发生），断言并发峰值恰为 1、16 个任务全部跑完、退出计数归零。
- **不丢事**：8 次调用必须执行 8 次——后到者排队而非被丢弃（对应 `restore()` KDoc 里的明确取舍：用户点了「恢复」，就该恢复完）。
- **异常不粘锁**：临界区抛 `IllegalStateException` 后，异常原样抛出，且第二次进得去（`withTimeout(5s)` 兜底，避免挂死整个套件）。这是用户最想重试的时刻。
- **取消不粘锁**：`CancellationException` 路径下锁同样释放——钉住 `withLock` 的 `finally` 语义，防止将来被「优化」成手写 `lock()/unlock()`。
- **返回值原样透传**：闸门是纯包装，不吞值、不改类型。
- **负向对照**：用**完全相同**的测量方法跑一遍无锁版本，峰值必须 > 1。没有这一段，前面那条 `assertEquals(1, peak)` 可能只是因为「测试没能让任务重叠」而恒真。

### 新增 `RestoreCallSiteGuardTest`（3 条）

行为测试证明不了「恢复用了闸门」——两者差一次误删的距离：有人为「简化嵌套层级」把 `restoreGate.run { … }` 拆掉，`RestoreGateTest` 依旧全绿，而线上那条路径重新变回无互斥。故补源码级守卫（本项目已有先例：`BackupPasswordRulesTest` 对恢复路径的负向断言）：

- `restore()` 的函数体必须开口在 `= restoreGate.run {` 上；
- `restore()` 内不得再出现 `Mutex(`（避免两把锁各锁一半，「快照在内侧还是外侧」变得难以推理）；
- `RestoreGate.run` 必须真的含 `mutex.withLock`（防止被改成直通后所有行为测试假绿）。

### 负向对照（三条，均实测变红后恢复）

| 变异 | 变红的测试 |
|---|---|
| 删掉 `mutex.withLock`，`run` 直通 | `并发任务在临界区内绝不重叠` |
| 改成手写 `mutex.lock()` / `mutex.unlock()`（不在 `finally`） | `临界区抛异常后闸门必须可再次进入` + `临界区被取消后闸门必须可再次进入`（2 条同时红） |
| 把调用点 `restoreGate.run` 拆成 `run` | `恢复入口必须经由 RestoreGate` |

第三条尤其说明为什么两类测试都要：锁的实现是对的、锁的测试是全绿的，**只要调用点不用它，保护就是零**。

### 门禁与状态

- 全门禁见 `E:\ASHKB\v1215-gate1.log`。
- `restore()` 的五步业务本身**仍无 JVM 测试**（受 AndroidKeyStore 限制），真机路径依旧未验；本条只补上互斥这一层。

## [未发布] — 2026-11-03 · 真机反馈：补记卡不随药单变化刷新

**v1.2.13 真机复验顺带查出的缺陷**（维护者当场发现：「我今日页怎么有个未记录的，你没删除，TestDrugB2」）。

### 缺陷形态

在「我的 → 药单管理」里把某支药停用、并从「已停用药品」永久删除后，回到今日页，「昨天还有 1 剂未记录」补记卡**仍然挂着那支药**（真机原文：`TestDrugB2 · 计划 09:00 · 补记已服`）。`force-stop` 重启进程后才消失。

### 根因

`TodayViewModel._yesterdayPending` 只有三个重算时机：**构造 VM**、**跨日广播**、**本页打卡 / 跳过**。「在别的页面改了药单」不在其中。

而 `refreshYesterdayPending()` 读的正是 `medicationDao.listActive()`——它本就该跟着药单走，只是没有人订阅药单的变化。删除动作本身是干净的（`deleteArchivedMedication` 在同一事务里删掉 logs / changes / planned_slots / 药档），所以这是纯粹的**展示层陈旧缓存**，不是数据残留。

### 修法

`E:\ASHKB\patient-health-app\app\src\main\java\com\ashkb\app\ui\today\TodayViewModel.kt` 的 `init` 里加一条订阅：

```kotlin
viewModelScope.launch {
    repo.observeMedications().collect { refreshYesterdayPending() }
}
```

为什么是「观察活跃药单」而不是「删药后通知一次」：停用（归档 → `UPDATE medications SET is_archived = 1`）与删除（`DELETE FROM medications`）写的是同一张表，Room 的 InvalidationTracker 都会让 `observeActive()` 重发新值——一处订阅同时盖住两条路径。反之，靠调用方记得来通知一次，就是这次漏掉的那种写法。

### 新增 `TodayYesterdayPendingRefreshTest`（5 条）

钉住四件事：①`init` 里确实订阅了 `observeMedications()` 且 `collect` 里调 `refreshYesterdayPending()`；②重算读的是 `listActive()`（不是全量）；③停用与删除都会让活跃药单发新值（守「一处订阅盖两条路径」这个前提）；④补记卡仍走 `PendingDoses.unsettledOn` 唯一口径（不另算一份），并直接断言「药单为空 ⇒ 补记卡为空」。

**负向对照**：删掉那条 `collect` 行 ⇒ 「init 里订阅了活跃药单」红、其余 4 条绿；恢复后 5 条全绿，`NEGCTL` 残留 0。

### 门禁与状态

- 全门禁 `E:\ASHKB\stale-pending-gate1.log`：**BUILD SUCCESSFUL in 2m 53s**；单测 **147 文件 / 1220 条 / 0 失败 / 0 错误 / 1 跳过**（1215 → 1220，增量就是新增的 5 条）；detekt 0 issues；lint **171 = 0 Error + 163 Warning + 8 Information**；`verifySpecSync` 通过。
- 本批**未改** `versionCode` / `versionName`（仍 125 / "1.2.13"）。
## [未发布] — 2026-11-01 · 审查 S-6：系统云备份改整域排除 + README 知情披露

**纯配置与文档改动，零代码逻辑变更。** 修审查报告 S-6（`ASHKB-代码审查报告.md:129`），并按维护者裁决（2026-11-01）把 S-2 / S-4 改为 README 知情披露、不改代码。

### S-6：备份规则从「只排除一个文件」改为整域排除

改动前 `res/xml/backup_rules.xml` 只有一条 `<exclude domain="database" path="ashkb.db" />`，`data_extraction_rules.xml` 是两条同样的排除。这个写法的含义是「除了 `ashkb.db`，其余全都会随系统备份走」——而实际上落在备份范围内的高敏内容至少还有：`shared_prefs/vault_config`（恢复码的 Keystore 密文）、`shared_prefs/webdav_config`（WebDAV 地址与账号）、`shared_prefs/app_prefs`、`files/backups/`（加密备份本体与恢复前快照）、`files/checkup_attachments/`（**明文**化验与影像附件）、`files/exports/`（**明文**报告 PDF 与钥匙扣二维码 PNG）、崩溃日志，以及 `ashkb.db-wal` / `-shm` 旁文件。

现在两个文件都对 `database` / `sharedpref` / `file` / `root` / `external` 五个域写 `path="."`（整域），并且 `data_extraction_rules.xml` 的 **`cloud-backup` 与 `device-transfer` 两段都覆盖**——换新手机时整包搬迁同样会搬走明文附件。

为什么是整域而不是补几条具体路径：漏项不会有任何报错，只会安静地把 PHI 送上云；而每新增一个导出目录就得记得回来加一条，这个约束守不住。

这不是「已经泄露」而是「一道闸失效即泄露」：`AndroidManifest.xml` 的 `allowBackup="false"` 仍是第一道闸，规则文件是第二道。本应用的数据迁移能力由**应用内加密备份**（`VaultCipher` + Argon2id + 恢复码）承担，系统云备份不承担任何数据，关掉它不减少任何可用能力。

### 新增 `BackupRulesCoverageTest`（5 条，纯静态解析）

用 `DocumentBuilderFactory` 解 XML 而不是字符串匹配，这样注释里出现 `domain="file"` 这类举例不会误判。钉住四件事：①两个文件对五个域全覆盖且每条都是 `path="."`；②`cloud-backup` 与 `device-transfer` 两段都要覆盖；③不得出现 `<include>`——按 AOSP 语义 `include` 会覆盖同一域上的 `exclude`，是"改对了却仍漏"的最隐蔽写法；④`AndroidManifest.xml` 仍写 `allowBackup="false"` 且仍引用这两个规则文件，否则规则写了没人读。另有一条校验域取值都在平台支持的五个之内（写错域名如 `sharedprefs` 不会报错，那条规则会被静默忽略）。

**两次负向对照**（均命中目标用例，恢复后 5 条全绿、`NEGCTL` 残留 0）：①从 `backup_rules.xml` 删掉 `sharedpref` 那一行 ⇒ 「全量备份规则覆盖全部五个域」红；②加一条 `<include domain="sharedpref" path="vault_config.xml" />` ⇒ 同一条与「不许出现 include」两条同时红。

### README「已知的边界与取舍（知情披露）」

在「数据与隐私」节下新增五条：①KDF 现在是 Argon2id（m=19456 / t=2 / p=1），旧文件按自己头里的参数解，**反向不成立**——新版写出的备份旧版打不开；②S-2 全历史共用一把 vault key，「改口令」只重包槽、不轮换数据密钥；③S-4 活动库是明文 SQLite，加密只覆盖导出/同步那一刻，**本 App 不防"拿到已解锁设备的人"，防的是"拿到备份文件/云盘的人"**；④S-6 系统云备份整体关闭；⑤恢复码查看需设备凭证、剪贴板敏感标记 + 60 秒清除。

### 门禁与状态

- 全门禁 `E:\ASHKB\s6-gate1.log`：**BUILD SUCCESSFUL in 5m 5s**；单测 **146 文件 / 1215 条 / 0 失败 / 0 错误 / 1 跳过**（1210 → 1215，增量就是新增的 5 条守卫）；detekt 0 issues；lint **171 = 0 Error + 163 Warning + 8 Information**；`verifySpecSync` 通过。
- 本批**未改** `versionCode` / `versionName`（仍 125 / "1.2.13"）——属已发布版本的补丁，随下一个版本发出。
## [v1.2.13] — 2026-11-01

**三批各自独立的工作合并成一版**。v1.2.12 之后工作树上先后落了三批改动，都过了全门禁但按维护者裁决攒着没发版；本版一次性发出去。

⚠️ **发版前必须看这两条**：

1. **新备份的 KDF 已由 PBKDF2 换成 Argon2id，旧版 App 打不开新备份**（反向没问题：旧 PBKDF2 备份在新版仍能打开）。如果要在别的设备上用旧版 App 读备份，先用旧版做一份。
2. **库结构 `ASHKB_DB_VERSION` 20 → 21**（只给 `supplements` 加一列可空 `daily_max_unit TEXT`），首次启动跑 `MIGRATION_20_21`。升级前照例建议先备份。

三块内容：审查报告 §十 五问裁决后的落地（三个医学缺口 + 备份威胁模型）、B6 钥匙扣二维码从零重写（第二版）、Compose 性能审查 ①「`BackupScreen` 拆分」。

### 一、审查 §十 五问的落地：三个医学缺口 + 备份威胁模型


维护者对审查报告 §十 五问给出裁决后，本批落地其中真正还悬着的部分。三条流水线互不相干，分开记。

#### 一、锁屏急救卡只承认「这张卡存在」（§十 第 4 问裁决：详情需解锁）

- `reminder/NotificationHelper.kt`：`postLockscreenEmergencyCard` 的通知级可见性由 `VISIBILITY_PUBLIC` 改为
  `VISIBILITY_PRIVATE`，并挂上 `setPublicVersion(lockscreenPublicVersion(context))`；新增私有函数
  `lockscreenPublicVersion` 只写两条**固定文案**（`dom_lock_public_title`「有健康急救信息」/
  `dom_lock_public_text`「解锁手机后可查看血型、过敏与急救电话」），不含任何用户数据、不设 contentIntent。
- 通道的 `lockscreenVisibility` 同步改为 `VISIBILITY_PRIVATE`，但注释写明**不依赖它**：通道一旦创建
  就不可修改，老用户机器上仍是旧值；真正漏到锁屏的是通知级 `setPublicVersion`。
- 取舍写进 `domain/EmergencyLockscreen.kt` 的 KDoc：原 PUBLIC 只在「手机正握在救命的人手里」成立，
  同一张卡在地铁、办公桌上等于把诊断与家属电话广播出去。
- 新增 `LockscreenPrivacyTest`（4 条静态源码断言）：主通知必须 PRIVATE 且不得出现 PUBLIC 字面量、
  必须挂 publicVersion、publicVersion 块内不得引用 `lines`/`body` 或任何用户数据资源、
  两条锁屏文案本身不得含占位符。负向对照：删掉 `setPublicVersion` 行 ⇒ 4 条里 1 红。

#### 二、医学缺口①：活疫苗 × 免疫抑制药交叉校验（原先文案自称核对过，代码从未核）

- `domain/VaccineSafety.kt`：新增 `data class ActiveDrug(name, medClass)` 与
  `fun immunosuppressantDrugs(active): List<ActiveDrug>`——生物制剂（BIOLOGIC）/ JAK 抑制剂 / csDMARD
  三类算免疫抑制，`MAX_NAMED_DRUGS = 3` 上限、同名去重、空名丢弃、分类比较大小写无关。
- **刻意不做的三件事**（KDoc 已写明，改动前必读）：①不改变「要不要报警」——用免疫抑制状态做开关会
  造成「停药后警报消失」的漏报；②不在「没在用」时声称「没在用」——返回空只代表药单里没有；
  ③不把糖皮质激素算进来——AS 常见低剂量泼尼松，`dose` 是自由文本拿不到可靠剂量判定，计进去会淹没真正警示。
- `data/repo/HealthRepository.kt`：新增 `private val medDao = db.medicationDao()` 与
  `liveVaccineAlertMessage(record)`；`saveVaccineRecord` 的警报文案改为走它，命中免疫抑制时用新串
  `ui_alert_live_vaccine_on_immunosuppressant`（点名药名），否则沿用原串。读药单失败用 `runCatching`
  兜底成通用文案——**保存路径在事务里，读药单失败不该让疫苗记录存不进去**。
- `refreshVaccineLiveAlert` 的 KDoc 补注「已存在的警报文案不改写」：`insertAlertOnce` 见同
  `(type, ref_date)` 即跳过，警报是那一刻的留痕，事后悄悄改掉用户读过的那句比不改更让人困惑。
- 测试：`VaccineSafetyTest` 8 → 15 条；新增 `VaccineLiveAlertMessageTest`（Robolectric + 真库，3 条），
  断言一律看**落库的 message 文本**而不是纯函数返回值——「判定对了但仓储没接上」正是这类改动最容易
  漏掉的形态。负向对照各一次，均命中。

#### 三、医学缺口②：补剂每日上限没有单位（`ASHKB_DB_VERSION` 20 → 21）

- 原实现 `exceedsDailyMax` 直接 `dailyTotal > dailyMax`，而 `dailyMax` 是裸 `Double?`，UI 把同一个
  `doseUnit` 同时贴给累计与上限两处 ⇒「每次 1 粒 / 上限 1000 mg」算成 `1 > 1000` 永远静默通过，
  「每次 500 mg / 上限 2 粒」算成 `500 > 2` 报无意义超限。**单位不同时比较不是精度问题，是类型错误。**
- `data/entity/Entities.kt`：`Supplement` 新增 `@ColumnInfo(name = "daily_max_unit") val dailyMaxUnit: String? = null`；
  `AppDatabase` 版本 20 → 21，新增 `MIGRATION_20_21`（一条 `ALTER TABLE supplements ADD COLUMN daily_max_unit TEXT`，
  只加可空列、不设默认值——`IS NULL` 正是「沿用单次剂量单位」的判据，写空串反而要多归一化）。
  导出 schema `21.json` 入库。`BackupEngine` 无需改（备份恢复按 `PRAGMA table_info` 动态绑定）。
- `domain/SupplementLimits.kt` 重写：新增 `enum class UnitMatch { SAME, ASSUMED, MISMATCH }` 与
  `unitMatch(sup)` / `limitUnitLabel(sup)`；`exceedsDailyMax` 首行 `if (unitMatch(sup) == MISMATCH) return null`
  ——**返回 null 而不是 false**（false 的含义是「比过了，没超」；null 的含义是「没法比」）。
  刻意不做同义词映射（mg↔毫克、IU↔国际单位）：本地无权威换算表，猜错就是在剂量上给错结论。
- UI 三处：卡片警示改为 `when` 三分支（真超限红字四参数 / MISMATCH 明说单位不一致 / 其它静默）、
  编辑表单新增「上限单位（可留空）」输入框（留空 = 沿用单次剂量单位，且**不替用户猜一个填进去**）、
  保存写 `dailyMaxUnit`。字符串 `supp_over_limit` 由三参数改为四参数。
- 测试：`SupplementLimitsTest` 7 → 10 条；负向对照删掉 MISMATCH 早退行 ⇒ 1 红。

#### 四、医学缺口③：临界容差可按化验项配置

- 新增 `domain/LabBoundaryTolerance.kt`（SharedPreferences 存储，**不进库**）：容差是展示口径、不参与
  诊断与 PDF 异常计数、不改 `lab_results.abnormal`；为几条容差加表要连带一次迁移，代价与收益不成比例。
  代价已写进 KDoc：SharedPreferences 不随备份走，换机恢复后回默认 5%。
- `domain/ClinicalThresholds.kt`：`labNearBoundary` 末尾新增 `ratio: Float = LAB_NEAR_BOUNDARY_RATIO` 参数
  （必须带默认值：3 个生产点 + 14 条既有判据测试直接调用）；末行改用 `ratio`，并加
  `if (!ratio.isFinite() || ratio <= 0f) return false`——NaN 参与比较恒为 false，会**静默**抹掉整类临界。
- 接线三处：列表（`CheckupLabImaging.kt` 逐层下传 `ratios`，在 `LabsList` 里 collect 一次）、
  AI 导入预览（否则同一行保存前后「预览里临界、列表里正常」）、紧急卡以外的 PDF 临界段
  （屏幕两项临界、打印一项是同一类不一致）。
- 新增二级页 `ui/me/LabToleranceScreen.kt`（路由 `LabTolerance`，入口在「我的」），可增删「指标名 = 百分比」；
  容差区间 `0.5% ~ 20%`，越界在界面报错而不是夹到边界。**刻意不提供「关掉临界」**——那等于作废
  v1.2.10 的裁决项 5，想让某项不显示就调到 0.5%。
- 测试：新增 `LabBoundaryToleranceTest`（11 条，含「按项容差真的会改变临界判定」）；
  同步 `LabNearBoundaryWiringTest` 的 4 条静态断言（调用点已有第 6 实参）。两次负向对照均命中。

#### 五、S-1：备份 KDF 换 Argon2id（§十 第 3 问裁决：不信任 WebDAV 服务商）

- 新增 `domain/Argon2id.kt`（826 行纯 Kotlin，零第三方依赖）：Argon2id 全流程 + Blake2b 变长哈希 +
  引用实现；参数校验 `salt ≥ 8 字节` / `tagLength ≥ 4` / `memoryKiB ≥ 8×parallelism`。
- `data/backup/VaultCipher.kt`：新增 `KDF_ARGON2ID` 与 RFC 9106 §4 第二推荐档参数
  （`m=19456 KiB` / `t=2` / `p=1`），`wrapSlot` 写 `kdf=argon2id` 与 `iter/m/p`；
  读侧新增 `deriveKeyFor(slot, ...)` 按槽头 `kdf` 分派，**未知 KDF 一律拒绝、绝不回落 PBKDF2**
  （静默回落会让伪造槽头把强度降回去）；`argon2ParametersOrThrow` 在**分配内存之前**校验 m/p 区间
  （`m=4 GiB` 的伪造头能让恢复直接 OOM）。`decryptV1` 分支未动（历史文件只有 pbkdf2）。
- 新增 `Argon2idTest`（7 条，含 RFC 9106 三组官方向量 + 20 组 @noble/hashes 黄金向量；性能实测那条
  以 `ARGON2_BENCH=1` 为开关跳过，日常单测不被拖慢）与 `VaultKdfMigrationTest`（8 条：旧 PBKDF2
  双槽文件仍可解、新文件槽头声明 argon2id、把槽头改回 pbkdf2 就解不开、未知 KDF 拒绝、m/p/iter 越界拒绝）。
- 两次负向对照：回落 PBKDF2 ⇒ 1 红；密钥派生改回 PBKDF2 但槽头仍写 argon2id ⇒ backup 包 104 条里 11 红。

#### 六、S-3：恢复码再显示前要求设备凭证 + 剪贴板保护

- 新增 `ui/backup/RecoveryRevealGuard.kt`：`hasSecureLock` / `deviceCredentialPrompt`（走平台
  `KeyguardManager.createConfirmDeviceCredentialIntent`，不引 androidx.biometric）。
  **为什么不用「备份口令」验证**：口令本身不落盘，想验只能拿真实备份试解——而恢复码存在的全部意义
  就是「忘了口令时的退路」，那样等于自己堵死退路；设备凭证验的是「能解锁这台手机的人」，恰好是对的门槛。
  本机没设锁屏时 `deviceCredentialPrompt` 返回 null 并放行（那时本机本来就没有身份屏障，单拦恢复码
  不增加安全性，只会制造「自己的码自己看不到」）。
- 刻意**不**给 `ashkb_prefs_key` 加 `setUserAuthenticationRequired`：那把密钥同时解密 WebDAV 账号密码，
  加认证要求会让所有凭据读取都弹系统验证；且已生成的密钥不能原地改属性，要轮换（旧凭据全部作废）。
- `ui/backup/BackupRecoverySection.kt`：「查看」按钮改为先过设备凭证（`StartActivityForResult`，
  `RESULT_OK` 才 reveal；启动失败走 `GlobalMessages` 明说「系统验证界面无法打开」而不是静默）；
  弹窗去掉 `SelectionContainer`（否则长按选中即可把明文塞进系统剪贴板，绕过下面两道保护）；
  复制改走新增的 `ui/backup/RecoveryClipboard.kt`——API 33+ 给剪贴板条目打 `IS_SENSITIVE`
  （不进剪贴板历史/跨设备同步），并在 60 秒后**仅当内容仍是这段码时**清空。
- 新增 `RecoveryClipboardTest`（7 条，走 Robolectric 真剪贴板）与 `RecoveryRevealWiringTest`（5 条，
  含「reveal 不得被 onClick 直接调用」「弹窗不得再出现 SelectionContainer」「guard 不得调
  `setUserAuthenticationRequired(`」）。两次负向对照均命中。
### 二、B6 钥匙扣二维码（从零重写，第二版）

**这是第二次实现。** 第一版被完整回退，原因不是「不好看」而是**扫不出来**：自写编解码器用「自己编、自己解」回读自测，
无法排除编解码犯同一个错。本次从零重写，并改用**独立参考实现逐格比对 + 第三方解码器端到端解码**两重验证。

- 新增 `domain/` 下 7 个纯 Kotlin 文件（零第三方依赖，生产侧编码器全部手写）：`QrBitBuffer.kt` 85 行、
  `QrSegment.kt` 210 行（数字/字母数字/字节三模式）、`QrEcc.kt` 36 行、`QrReedSolomon.kt` 89 行、
  `QrTables.kt` 180 行（版本容量表 + 纠错块表 + 对齐图案位置）、`QrCode.kt` 552 行（功能图案 / 码字铺放 / 八种掩码 / 罚分）、
  `EmergencyQr.kt` 106 行（急救卡正文组装）。版本 1–40、四种纠错等级全支持。
- 新增 `ui/report/QrPngWriter.kt` 80 行：模块矩阵 → ARGB_8888 位图，含 **4 模块静区**（ISO/IEC 18004 §6.3.6，
  少了静区扫码器无法定位符号边界），写入 `filesDir/exports/`（`file_paths.xml` 已覆盖）。**这是本仓库第一次产出位图。**
- 三处接入：①导出页新增「钥匙扣二维码」卡片，生成后走系统分享（`shareOrReport`）；②紧急卡打印版 PDF 末尾并入二维码
  （打印尺寸 `QR_PRINT_SIDE_PT = 110f` ≈ 38.8mm，v8 的 49 模块 + 8 静区 = 57 模块 ⇒ 每模块约 0.68mm，高于约 0.5mm 可读下限）；
  ③`ReportViewModel.generateEmergencyQrPng` 统一组装，档案四项（血型/诊断/过敏/急救电话）**全缺时不生成**——
  一张只有「ASHKB」五个字母的贴纸对急救毫无价值。
- 正文格式（扫码即读，无需安装本应用）：首行 `ASHKB`，其后 `血型:B` / `诊断:…` / `过敏:青霉素、磺胺` / `急救电话:…`。
  过敏最多 4 条、去重、并列分隔符**按语言注入**（中文「、」/英文「, 」），避免英文界面的扫码结果出现中文顿号。
- **验证一：独立参考实现逐格比对。** 用 Nayuki QR-Code-generator（MIT，仅作测试期对照物、不进 App 依赖）生成 27 组
  黄金向量（覆盖 v1–v40、四种纠错等级、中文急救卡、纯数字、空串），存 `app/src/test/resources/qr/vectors.txt`（48,796 B），
  `QrGoldenVectorsTest` 6 条断言逐模块比对 **27/27 全部一致**（含自动选掩码的结果）。
- **验证二：第三方解码器端到端。** 把编码器产出的矩阵渲染成带静区的 PNG，用 ZXing 3.5.3（与本实现无关的第三方）
  走完整图像识别链路解码，5 组样本（v1/v5/v8/v10/v11）**正文逐字相同 5/5 通过**。
- **负向对照做过三层**：①把 `drawFormatBits` 的常量改错一位 ⇒ 3 条断言变红；②去掉过敏 `distinct()` ⇒ 只有「去重」那条变红
  （这条最初**没变红**——原断言用 `contains`，「青霉素、磺胺」作为前缀照样命中；已改成整行相等）；
  ③把 35×35 数据区整块翻转 ⇒ ZXing 解码抛 `NotFoundException`。
- **第一版四处缺陷本次全部修对**：①`placeSeparators` 覆盖不全（漏右上/左下带）→ 改为三处定位图案统一绘制 + 时序图案；
  ②`writeFormatBits` 位置映射错（读回 `decMask=1` 却编 `encMask=3`）→ `drawFormatBits` 的 bit6/7/8 走时序缺口、第二份 format
  信息横排 8 位 + 竖排 7 位；③`penaltyRule3`（N3）→ 只查 7 模块核心 `1011101` 再判前后 4 格；
  ④`penaltyRule4`（N4）→ `k = (|dark*20 − total*10| + total − 1) / total − 1`，得分 `k × 10`。
- detekt 首跑报 **48 条**（MagicNumber 36 / MaxLineLength 8 / NestedBlockDepth 1 / SpreadOperator 1 / LongMethod 1 / ComplexCondition 1），
  **全部改代码消掉、零进基线**：抽 20 余个命名常量（`SIZE_PER_VERSION`、`BITS_PER_CODEWORD`、`FIELD_TOP_BIT` 等）、
  `drawCodewords` 拆出 `drawColumnPair`/`drawPairRow`、`countQuietSides` 独立、二维码卡片抽成 `QrCard` composable。
  **重构铺码主链后重跑黄金向量，27 组仍逐格一致**（重构不是「只要 detekt 绿就算过」）。
- 门禁 `E:\ASHKB\c2-qr-gate2.log`：`BUILD SUCCESSFUL in 2m 41s`，单测 **1154 条 / 138 文件**全绿，detekt 0，
  lint 171 = 0 Error + 163 Warning + 8 Information，`verifySpecSync` 通过。
- 本批**无库结构变更**，也未改 `versionCode` / `versionName`（仍 124 / "1.2.12"）——按裁决先攒着，全部做完一次性发版。

# Changelog

ASHKB（Ankylosing Spondylitis Health Knowledge Base）版本变更记录。面向强直性脊柱炎患者的离线优先个人健康管理应用。

> ⚠️ **免责声明**：本应用为个人健康管理记录工具，不构成任何医疗建议，不能替代医生诊疗。用药与治疗方案请始终遵医嘱。
### 三、Compose 性能审查 ①：拆分 `BackupScreen`

**纯结构改动，零行为变化。** `ui/backup/BackupScreen.kt` 原本一个文件 1325 行，把六个业务分区（恢复码 / 本机备份 / 同步 / 恢复 / 台账 / 弹层）
全塞在一起。按 `ui/me/MedEditScreen` + `MedEditSections` 的既有先例拆成 8 个文件，每块只重组自己那份状态。

- 拆分结果（行数）：`BackupScreen.kt` 1325 → **332**（根函数 + `queryName`/`querySize`），新增
  `BackupLocalSection.kt` 153 · `BackupRecoverySection.kt` 179 · `BackupSyncSection.kt` 246 ·
  `BackupRestoreSection.kt` 306 · `BackupLedgerSection.kt` 124 · `BackupSheets.kt` 181 · `BackupFormat.kt` 26。
- 跨文件被引用的 13 个符号由 `private` 改 `internal`（`SecretField`、五个 Section、`UndoSnapshotBlock`、
  `LedgerSection`、`BusyFooter`、`DavBackupPickerSheet`、`WebDavSheet`、`formatFileSize`、`formatBytes`）；
  文件内私有的 `PassKeyboard` / `RecoveryCodeDialog` / `RecoveryRegenDialog` / `AttachSync*` / `LedgerRow` /
  `DavBackupRow` / `verifyIssueText` 保持 `private`。
- **顺手消掉两条历史问题**（按项目口径：历史问题进基线、基线外新问题改代码。文件改名会让按「文件名 + 字面量」
  登记的基线条目失配，所以这里不改基线而是把问题本身消掉）：`formatFileSize`/`formatBytes` 里的
  `1_024`/`1_048_576` 提成 `BYTES_PER_KB`/`BYTES_PER_MB` 命名常量；台账「展开全部」那条 150 列长行折行。
- `config/detekt/baseline.xml` 307 条 → **301** 条（删掉已失效的 4 条 `MagicNumber` + 2 条 `MaxLineLength`；
  `BackupScreen` 的 `CyclomaticComplexMethod` / `LongMethod` 两条**保留**——函数签名没变、函数体仍 241 行，问题真实存在）。
- 回归断言放宽并加负向对照：`BackupPasswordRulesTest` 原来写死读 `BackupScreen.kt` 单文件，拆完必然失配，改为扫整个
  `ui/backup` 目录（断言本意是「调用点存在」，不是「它恰好在某个具体文件」）。负向对照实测：把
  `R.string.backup_password_field, BackupPasswordRules.MIN_LENGTH` 的实参去掉，该文件 5 条里正好 1 条红，恢复后 5 条全绿。
- 逐行核对：26 个未改动的声明（含 KDoc、注解、注释）与拆分前**逐行 100% 一致，丢失 0 行**；总行数增量全部是新的
  文件头、import 与上面两处有意改动。
- 门禁 `E:\ASHKB\c1-split-gate1.log`：`BUILD SUCCESSFUL in 2m 34s`，单测 **1137 条 / 136 文件**全绿，detekt 0，
  lint 171 = 0 Error + 163 Warning + 8 Information，`verifySpecSync` 通过。
- 本批**无库结构变更**，也未改 `versionCode` / `versionName`（仍 124 / "1.2.12"）——按裁决先攒着，全部做完一次性发版。
### 门禁与状态

- 全门禁 `cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug verifySpecSync`
  → **BUILD SUCCESSFUL in 2m 21s**（日志 `E:\ASHKB\medgap-gate3.log`）；单测
  **145 文件 / 1210 条 / 0 失败 / 0 错误 / 1 跳过**（唯一跳过是 `Argon2idTest` 的性能实测，
  `assumeTrue(System.getenv("ARGON2_BENCH") == "1")` 设计如此）；detekt 0 issues；
  lint **171 = 0 Error + 163 Warning + 8 Information**；`verifySpecSync` 通过。
- 版本号 versionCode 124 → **125**、versionName "1.2.12" → **"1.2.13"**。
- 本版含一次库结构变更（20 → 21）；三批合计新增单测 73 条（1137 → 1210）。

## [v1.2.12] — 2026-10-29

**v1.2.11 装机复验照出的一处误导性文案，本版单独修掉。** 备份页新建口令的字段标签仍写「备份口令（≥6 位）」，
而第 1 批 C01 已把新建下限提到 12 位。后果不是难看而是**误导**——照着「≥6 位」敲 8 位，
两个按钮静默变灰、屏幕上没有任何一行字解释为什么点不动。

- `backup_password_field`（中英）的位数改为占位符 `%1$d`，调用点传 `BackupPasswordRules.MIN_LENGTH`；
  新增 `backup_password_too_short`（中英），口令不足时就地红字说明「至少 N 位才能新建备份（恢复旧备份不受此限）」。
- 新增回归 1 条（`BackupPasswordRulesTest`）：断言标签与提示都不写死数字、且调用点确实把常量传进占位符
  （只改字符串不改调用点会缺格式化参数、在运行期崩）。
- 门禁 `E:\ASHKB\v1212-gate1.log`：`BUILD SUCCESSFUL in 3m 20s`，单测 **1137 条 / 136 文件**全绿，
  detekt 0，lint 184 = 0 Error + 176 Warning + 8 Information，`verifySpecSync` 通过。真机已复核标签变「≥12 位」。
- 本版**无库结构变更**（`ASHKB_DB_VERSION` 仍 **20**，无新迁移）；版本号 versionCode 123 → **124**、versionName 1.2.11 → **1.2.12**。

## [v1.2.11] — 2026-10-26

**v1.2.10 之后逐批落地、一直没发版的八批改动，本版一次发出。** 依次是：体验与结构整理（补剂「部分完成」入口、孤儿字符串清理）、
R1 + R2（急救卡药名行改换行、清理存量顺延幽灵槽位）、化验「临界」第四态、缺陷修复执行工单的**全部 22 项**（分五批：第 1 批 10 项、
第 2 批 4 项需迁移、第 3 批 3 项、第 4 批 2 项、第 5 批 3 项）。

**⚠️ 本版有库结构变更**：`ASHKB_DB_VERSION` **19 → 20**（第 2 批的 `*_inclusive` 两列 + `ai_abnormal` 列，`MIGRATION_19_20` 已入库，
导出 schema `app/schemas/com.ashkb.app.data.db.AppDatabase/20.json` 已提交）。首次启动会跑迁移，**升级前请照例先做一份备份**。

**⚠️ 本版起 CI 能证明发布签名身份**（C04）：tag 构建必须配齐 5 个 secret，`apksigner` 读出的证书 SHA-256 与
`ASHKB_EXPECTED_CERT_SHA256` 逐字比对，不一致即失败；main / PR 的分支流水线仍用 debug 签名冒烟、且已显式排除 tag。
本机已实测三次探针 tag 闭环（正例成功、错摘要失败、缺 secret 秒级失败），探针与 run 均已清理。

**工单 22 项全部落地并推送**：第 1 批 `28d0a30`、第 2 批 `1f92cdc`、第 3 批 `a59286e`、第 4 批 `60d1391`、第 5 批 `dedabee`
（+ 文档补记 `4856235` / `da2cb4d`）。每批都过了完整门禁（`batch1-gate2` … `batch5-gate2`），最后一次
**136 测试文件 / 1136 条全绿、detekt 0、lint 0 Error**。

> 说明：下列「九 ~ 十六」各节写于每批落地当时，正文里的「本批未发版 / 未 bump」是**当时的状态记录**，原样保留；
> 现在它们随本版一起发布，因此标题里的「· 未发版」已去掉。

### 九、体验与结构整理（2026-10-24 · 随 v1.2.11 发布）

发布后回补的一批「不改变行为」的整理，全部只动 `ui/` 层与资源，不动 `domain/`、`data/`、ViewModel 的对外接口。

**一、补剂「部分完成」入口补齐**（此前数据层与判据齐备，只差 UI）

- `app/src/main/java/com/ashkb/app/ui/today/TodayScreen.kt`：`TodaySupplementRow` 由「名称列 + 已服/跳过两个按钮」改为「名称行 + `FlowRow` 三按钮（跳过 / 部分 / 已服）」；四个回调收进新增的 `private data class SupplementCheckInActions(onCheckIn, onPartial, onSkip, onUndo)`，把参数个数从 9 压回 5 —— 收拢而不是放宽 detekt `LongParameterList` 阈值，因为「阈值一放宽，下一个函数还会踩线」。
- `app/src/main/java/com/ashkb/app/ui/wellness/WellnessScreen.kt`：`SupplementCardRow` 加 `onPartial: () -> Unit`，三按钮同构。
- 文案复用既有 `R.string.med_history_status_partial`（中文「部分」/ 英文 `Partial`），与药品历史、补剂详情弹层同源，**未新增任何字符串**。
- 为什么两处一起改：首页与营养页是同一个数据的两条入口，只改一处会让「部分」在另一处不可达，口径迟早漂移。

**二、`DividerList` 两处长列表改为截断先例**（`app/src/main/java/com/ashkb/app/ui/backup/BackupScreen.kt`）

- 取证结论推翻了原计划的「真虚拟化」：`DividerList` 是 `Column + forEachIndexed`，而**项目内所有长列表的既有先例都是「截断 + 展开」而不是 `LazyColumn`**（台账、事件、药品历史皆如此），且这两处（台账 `:989`、DAV 备份选择弹层 `:1097`）都不是无限滚动列表。
- 因此按既有先例改为「默认只渲染前 N 条 + 显式展开」，避免为一个非滚动列表引入 `LazyColumn` 带来的嵌套滚动与 `RowScope` 签名冲突。

**三、A 组拆分：两屏瘦身**（只拆函数、不改行为）

- `app/src/main/java/com/ashkb/app/ui/report/ReportScreen.kt`：835 行 / 根函数收 8 个 `collectAsState` → 拆出各页自己的子 composable，根函数只留 2 个读点。
- `app/src/main/java/com/ashkb/app/ui/emergency/EmergencyScreen.kt`：772 行 / 根函数收 6 个 `collectAsState` → 拆成 `EmergencyCallBar` / `EmergencySceneCards` / `EmergencyLockscreenCard` / `EmergencyContactsCard` / `EmergencyProfileCard` / `ProfileKeyValues` / `EmergencyMedsList` / `EmergencyEventsCard` 八个子 composable，每个自己收自己需要的 flow；根函数只留 `Scaffold` 骨架与 `ContactFormDialog` 的开关状态。
- 拆完后 `EmergencyScreen` 的 `LongMethod` / `CyclomaticComplexMethod` 两条**既存基线豁免已不再需要**，按 `release-bodies/v1.2.2.md:64-65` 的「还掉一处基线豁免」先例**删掉这两条**（基线 316 → 314 行，42596 → 42165 B），而不是留着占位。

**四、孤儿字符串与异常原文**

- 删掉 16 条零引用的字符串（中英成对）：`attach_count` / `attach_of_record` / `attach_state_remote_only` / `attach_sync_running` / `basdai_total_score` / `common_score_range` / `forms_tap_to_answer` / `forms_tap_to_answer_severe` / `kb_note_saved` / `meds_archived_empty` / `reminder_sedentary_window_label` / `report_adherence_breakdown` / `report_completion_breakdown` / `report_completion_empty_note` / `report_threshold_note2` / `weight_target_not_set`。删后 lint 总数由 184 降到 166（`UnusedResources` 随之消失），`EnglishStringsParityTest` 仍绿。
- `app/src/main/java/com/ashkb/app/data/backup/BackupEngine.kt`：恢复失败时不再把 `e.message` 原样拼进用户可见文案（可能是文件系统路径或底层英文异常），改为只报固定中文串 + 原始异常走日志。

**回归与门禁**

- 新增 `app/src/test/java/com/ashkb/app/ui/SupplementPartialEntryTest.kt`（5 条静态断言）：两处入口都提供「部分」、都真的写入 `AdherenceCalc.PARTIAL`、三按钮不再挤在名称右侧同一行、状态文案与色调仍走 `SupplementLogStatus` 唯一实现（并反向断言没有新的 `when (status)`）。
- 负向对照两轮（均造「能编译」的违规形状）：把「部分」按钮的 `onClick` 改接 `onCheckIn` ⇒ 5 条里**正好 1 条 FAIL**，其余 4 条 pass。
- 完整门禁 `E:\ASHKB\supp-partial-gate2.log`：BUILD SUCCESSFUL in 2m 15s；单测 117 文件 / 998 条全绿；detekt 0；lint 166 = 0 Error + 158 Warning + 8 Information。
- 拆分后完整门禁 `E:\ASHKB\agroup-gate1.log`：BUILD SUCCESSFUL in 1m 29s；单测 **118 文件 / 1003 条**全绿；detekt 0；lint **167**（159 Warning + 8 Information，**0 Error**）；`verifySpecSync` 通过。
- 本批**未发版、未 bump 版本号**（仍 `versionCode 122 / versionName "1.2.10"`，`ASHKB_DB_VERSION` 19），未装机（设备无线调试未开）。

### 十、R1 + R2：急救卡药名行改换行、清理存量顺延幽灵槽位（2026-10-24 · 随 v1.2.11 发布）

维护者裁决（m15462）：「R1胶囊换行 / R2 同意」——**R2 此前多轮裁决都是「不做」**（清理属删用户数据），本次明确同意，故落地。

**一、R1：急救卡「当前用药」的药名行由 `Row` 改 `FlowRow`**

- `app/src/main/java/com/ashkb/app/ui/emergency/EmergencyScreen.kt:490` 起：药名与「免疫抑制」胶囊原本是 `Row` + 药名 `weight(1f)`——胶囊按固有宽先占位，药名只能吃剩下的。维护者在 **320dp 窄屏 + 2.0× 字号**下看到药名被压成竖排。v1.2.2 已把剂量说明拆到独占行，剩下「药名 + 胶囊」仍是这个结构。
- 改成 `FlowRow`：放不下就把胶囊折到下一行，药名按自己的固有宽测量、不再被挤压。代价是药名较短时胶囊不再被推到行尾（左对齐紧跟药名）——在急救卡上「读得到药名」远比「右对齐好看」重要。
- 该函数加 `@OptIn(ExperimentalLayoutApi::class)`（`FlowRow` 需要），**不在 detekt 基线里**，故无签名漂移。
- **真机复验通过（2026-10-24）**：`wm density 720`（320dp 等效宽）+ `font_scale 2.0` 后，急救卡「当前用药」里药名完整显示为两行 `Etanercept（Enbrel）`，「免疫抑制」胶囊折到下一行、不再把药名压成竖排。证据 `E:\ASHKB\ui2-shots\r1\r1-320dp-2x-emergency-meds.png` + 同名 `.xml`（uiautomator dump 里药名节点 `[144,2087][1296,2477]`、胶囊节点 `[279,2504][742,2660]`，两者 y 区间不重叠 ⇒ 确实分行）。验完已还原 density / font_scale / IME，并删除测试药。

**二、R2：清理 v1.1.1 之前顺延留下的存量幽灵计划槽位**

- **问题**：`postponeInjection` 把注射锚点从「今天」挪到新日期，旧锚点在物化窗口（今天-1..今天+7）里已经写过行，而物化是 `INSERT OR IGNORE`（只加不删）。v1.1.1 之前顺延只改 `startDate`、不清行 → 那些行永久残留：新锚点算不出它们，它们也不会被覆盖，却被 `AdherenceCalc.doseCompletion` 配上永远不会存在的日志 → **该剂量在其落入的每个报表窗口里都被永久计为漏服**，`MissedDoses.unsettled` 还会每天提示。
- v1.1.1 补的 `deleteOfMedFrom(medId, today)` 只防**新增**；升级前已顺延过的用户，那些行日期如今都在过去，`deleteOfMedFrom` 永远碰不到。
- **判据**：对每条顺延审计行（`change_type='schedule_change' AND reason='postpone'`），取操作发生日 `R = recordedAt 的日期`、生效日 `D = effectiveDate`，删除 `planned_slots` 中该药 **`[R, D)` 半开区间**内的行。`date < R` 是顺延前的真实历史（保留）、`date >= D` 是新锚点领地（物化会写）、只有 `[R, D)` 是「用户明确决定往后推、按新锚点本就不该有槽位」的幽灵。典型情形「今天→明天」时区间只有 `R` 当天，窗口极窄。
- **为什么不按「当前锚点重算对不上」判**：那会连正常改时刻 / 改频次留下的历史行一起误杀——它们与当前锚点同样对不上，但都是当时真实发生过的计划。
- 新增纯函数 `app/src/main/java/com/ashkb/app/domain/PostponeGhostSlots.kt`（`range(recordedAt, effectiveDate): Pair<String, String>?` + `dateOf`），无 Android 依赖、可直接单测。日期取 `iso.take(10)` 而不是解析完整时刻：`nowIso()` 用 `ISO_LOCAL_DATE_TIME`，**纳秒非零时会追加小数秒**，但 ISO 8601 的日期永远在前 10 个字符。
- 新增 DAO：`PlannedSlotDao.deleteOfMedInRange(medId, fromDate, toDate): Int`（半开区间，返回实际删除行数——一次性静默动作若连行数都不留，事后无法回答「它到底删了什么」）；`MedicationChangeDao.listPostpones()`（按 `reason` 而非 `change_type` 筛：后者还涵盖改时刻/改频次，一刀切会把正常改动的历史卷进来）。
- 执行点 `MedicationRepository.purgePostponeGhostSlots()`，由 `AshkbApplication` 在启动期**物化之前**调用一次，`app_prefs` 的 `ghost_slot_purged_v1` 布尔闸门保证只跑一次（先删、再由物化按当前锚点补回该有的行）。**闸门在成功返回后才写**：抛异常时留给下次启动重试，否则一次瞬时失败会让清理永久不跑且无从察觉（与 `importKbSeedIfNeeded` 同口径）。

**回归与门禁**

- 新增 `app/src/test/java/com/ashkb/app/domain/PostponeGhostSlotsTest.kt`（6 条）：今天→明天只删今天、今天→两周后覆盖整段但**不含生效日**、顺延到当天/更早时区间为空（不删）、带小数秒的 `recordedAt` 仍能取日期、脏串不动。
- 负向对照（造「能编译」的违规形状）：把 `range` 的 `to` 改成 `to.plusDays(1)`（破坏半开区间）⇒ 6 条里**正好 3 条 FAIL**，失败信息即区间边界 `expected:<(2026-10-15, 2026-10-16)> but was:<(2026-10-15, 2026-10-17)>`；恢复后 6/6 全绿。
- 完整门禁 `E:\ASHKB\r1r2-gate1.log`：BUILD SUCCESSFUL in 2m 51s；单测 **119 文件 / 1009 条**全绿；detekt **0**；lint **167**（159 Warning + 8 Information，**0 Error**，且无一条落在本轮改动的文件上）；`verifySpecSync` 通过。
- 本批**未发版、未 bump 版本号**（仍 `versionCode 122 / versionName "1.2.10"`，`ASHKB_DB_VERSION` 19）。R1 已装机真机复验（见上）；R2 的清理只在启动时跑一次，本次装机启动已执行（`app_prefs` 闸门 `ghost_slot_purged_v1` 已置真），未单独构造历史幽灵数据验证。

### 十一、「临界」第四态：化验值距参考边界 ≤5% 量程时单独标注（2026-10-24 · 随 v1.2.11 发布）

审查裁决项 5 的落地。此前 `ClinicalThresholds.LAB_NEAR_BOUNDARY_RATIO` 是**零引用死常量**——KDoc 写着「距任一参考边界 ≤ 5% 量程视为临界」，但代码里从没用过，化验判读只有偏高 / 偏低 / 正常三态。

维护者裁决（m16211，四项全选推荐项）：

1. **量程基准**：参考区间宽度 × 5%。两侧都有范围时 `(refHigh − refLow) × 5%`；只有上限时 `refHigh × 5%`；只有下限时 `refLow × 5%`。
2. **呈现形态**：独立第四态胶囊「临界」，与「偏高」「偏低」并列；**Warning** 色调、**不带趋势箭头**（临界不是方向性结论，箭头会把它读成「偏高/偏低的弱化版」）。
3. **是否算异常**：**不计入**「异常」计数与 PDF 异常标记，单独统计（「N 项临界」）；PDF 用独立标记与独立分段。
4. **冲突优先级**：**越界优先**——已越界又落在 5% 容差内时仍显示「偏高/偏低」，临界只在参考范围内的正常值上判定。

#### 改动

- `domain/ClinicalThresholds.kt`：实现 `fun labNearBoundary(value: Double?, refLow: Double?, refHigh: Double?): Boolean`。为把圈复杂度留在 detekt 阈值内，量程与距离各拆一个私有函数（`labSpan` / `labBoundaryDistance`），并把两个越界判断合并成一次 `outOfRange`（否则 `ReturnCount` 会超 6）。脏数据（`span <= 0`、`value == null`、无参考范围）一律返回 false。
- `res/values/strings.xml` + `res/values-en/strings.xml`：新增 `lab_value_near`（`%1$s 临界` / `%1$s borderline`）、`lab_count_near`、`lab_count_abnormal_near`、`pdf_section_labs_near`、`pdf_lab_flag_near`，中英同名同序。
- `ui/checkup/CheckupLabImaging.kt`：
  - `LabValue` 新增 `near: Boolean = false` 形参，`when` 里加 `near ->` 分支（**排在 high/low 之后**，落实越界优先），Warning 色调、无 icon。
  - `LabRow` 传 `near = lab.isNearBoundary()`；`LabResult.isNearBoundary()` 是新增的扩展，内部走 `ClinicalThresholds.labNearBoundary`。
  - 导入预览行同样标临界，避免「保存前后观感不一致」。
  - 日期分组副标题新增临界计数：`nearCount = rows.count { it.isNearBoundary() }`，有临界时走 `lab_count_near` / `lab_count_abnormal_near`；`abnormalCount` 仍只数 `isAbnormal()`（**临界不混入异常计数**）。
- `ui/report/ReportPdfWriter.kt`：新增「临界」独立分段（`pdf_section_labs_near`），过滤条件走 `ClinicalThresholds.labNearBoundary` 且 `ab == null || ab == "normal"`（排除已越界行）；异常段的过滤条件保持不变。

#### 回归（15 条）

- `app/src/test/java/com/ashkb/app/domain/LabNearBoundaryTest.kt`（**10 条**，纯 JVM）：5% 量程两侧 / 单侧上下限、越界优先、`null` 值、无参考范围、`span` 为 0 或负数（下限 ≥ 上限的脏数据）、恰好落在 5% 边界上（含等于，`<=`）。
- `app/src/test/java/com/ashkb/app/ui/checkup/LabNearBoundaryWiringTest.kt`（**5 条**，静态读源码）：列表行接了 `near = lab.isNearBoundary()`、导入预览走同一判据、`LabValue` 的 `near ->` 分支排在 high/low 之后且用 Warning 且无 icon、临界单独计数不混入异常、PDF 临界段存在且排除已越界行。

#### 负向对照（两轮，均造「能编译的违规形状」）

1. 把 `near = lab.isNearBoundary()` 改成 `near = false` ⇒ 5 条里**正好 1 条 FAIL**（「列表行的数值胶囊接了临界态」），其余 4 条 pass。
2. 把 `near ->` 分支挪到 `abnormal == "high"` 之前 ⇒ **正好 1 条 FAIL**（「LabValue 的临界分支排在越界分支之后」），其余 4 条 pass。

两轮之后均恢复现场并核过 `NEGATIVE-CONTROL-TEMP` 零残留。

#### 门禁

`E:\ASHKB\near-gate2.log` ⇒ **BUILD SUCCESSFUL in 2m 50s**；单测 **121 文件 / tests=1024 / failures=0 / errors=0 / skipped=0**（1009 → 1024，即新增 15 条）；detekt issues **0**；lint total **168** = 160 Warning + 8 Information + **0 Error**，且无一条落在本轮改动的三个文件上；`verifySpecSync` 通过。

#### 未做

- **未真机复验**：需要一条参考范围内、距边界 ≤5% 的真实化验值才看得出效果；设备当前无线调试状态未知。
- 未发版、未 bump 版本号。
### 十二、缺陷工单第 1 批（10 项不需 schema 的修复）· 2026-10-25 · 随 v1.2.11 发布

工单《ASHKB 缺陷修复执行工单-724cf39.md》第 1 批：**不动 Room schema** 的 10 项。
第 2 批（A01 / A04 / A06 / B01）需要一次 v19→v20 迁移，另开一笔。

每项都留了会在撤销修复后失败的行为测试；纯静态守卫只作为补充，不当行为证据。

#### A02 发热与眼部红旗共用去重键 → 拆开
`DerivedAlerts` 新增 `EYE_RED_FLAG = "eye_red_flag"`。此前眼部与发热共用 `symptom_abnormal`，
而 `insertAlertOnce` 按 `(type, ref_date)` 去重 ⇒ **同一天既有发热又有眼部症状时，眼部那条被吞掉**。
`FEVER_ALERT` 保持原值 `"symptom_abnormal"`（存量警报不迁移），另加 `SYMPTOM_ABNORMAL` 兼容别名。
`SymptomCards` 的 `alertLabel` / `alertIcon` 各补 `EYE_RED_FLAG` 分支（`ui_alert_eye` + `Visibility`）。

#### A03 编辑症状 / 体征为正常后旧红旗仍保留 → 唯一重算入口
`HealthRepository` 新增 `reconcileRedFlags(date)`：一次读当日症状 + 体征，三通道独立判定，
**撤销也在这里**（不成立就 `deleteUnackedByRef`，已 ack 的不动）。
四个写入口（`saveSymptom` / `deleteSymptom` / `saveVitals` / `deleteVitals`）全部改走它；
原先三个函数 `evaluateSymptomAlerts` / `evaluateVitalsAlerts` / `vitalsStillFever` 整体删除。
`VitalsDao` 新增 `byId(id)`，`deleteVitals` 需要它拿到日期。

#### A05 跨 vault 恢复继续用本机密钥 → 恢复前阻断
新增 `domain/VaultKeyDomain.kt`（纯函数）：`ADOPT` / `PROCEED` / `MISMATCH` 三态，
用 `MessageDigest.isEqual` 比密钥。`BackupRepository.restore` 在 `adoptIfAbsent` **之前**判定，
`MISMATCH` 直接抛 `BackupException` 并提示 `backup_err_vault_key_mismatch`（中英各一条）。
此前换过密钥的机器恢复旧备份，附件必然解密失败且用户看不到原因。

#### A07 编辑无参考范围的化验记录会清掉异常兜底
两处：`LabDraft.toRecord` 的 `abnormal = existing?.abnormal`（原来直接丢掉）、
新增 `ui/checkup/LabDraftRules.kt` 校验非法数字与反向区间。
反向区间此前能存进去，`saveLabResult` 会拿反向边界算出「凭空偏高」的伪异常。
表单红框、下方说明、保存按钮启用条件**共用同一组判据**（否则会出现「框红了却还能存」）。
「单位与参考范围不一致」刻意不判——单位是自由文本，本地没有权威映射能区分「写错」与「罕见」。

#### B02 复诊 PDF 的 upcoming 查询按错日期列
`ReportRepository` 的 upcoming 改按 `next_date`（原按 `date`，把「已过去的就诊日」当成未来项）。

#### B03 停药与导入的多步写入不是原子操作
`stopMedication` 整段进 `db.withTransaction`（归档 + 清槽位 + 写变更记录一次提交）。
中途崩溃此前会留下「已归档但没有变更记录」或「有变更记录但槽位还在」的半成品。

#### B04 按需打卡 find-then-upsert 存在并发重复窗口
`checkIn` 的查-写两步包进事务。

#### B06 关闭安全弹窗会解除父页面的 FLAG_SECURE
新增 `ui/components/SecureFlagScope.kt`：每个 `SecureWindow()` effect 只记录**自己加过的**标志，
`onDispose` 只还原本 effect 拥有的部分。此前无条件 `clearFlags`，
「备份页（自身有保护）→ 开恢复码弹窗 → 关弹窗」会把父页面保护一并解掉。

#### C01 新备份口令最短长度不足 → 6 位提到 12 位
新增 `domain/BackupPasswordRules.kt`（`newBackupOk` = 长度 ≥ 12）。
`BackupViewModel` 两处、`BackupScreen` 两处启用条件全部改走它，中英文案同步说明理由。
**恢复侧刻意完全不引用这条规则**——旧 6 位口令建的备份必须还能解开；
这条边界由 `BackupPasswordRulesTest` 的源码断言钉住（`verifyBackup` 区间内不得出现 `BackupPasswordRules`）。

#### C05 大规模闹钟循环仍在主 dispatcher 执行
7 个 ViewModel 的批量闹钟调用全部移进 `withContext(Dispatchers.IO)`：
`MeViewModel`（保存药单 / 停药）、`WellnessViewModel`、`SymptomViewModel`、`CheckupViewModel`、
`ExerciseViewModel`、`ExercisePlansViewModel`、`TodayViewModel`（补剂打卡的取消）。
`ReminderSettingsSheet` 三处**本来就已经**在 IO 块内，未改。
新增 `ui/AlarmCallsOffMainThreadTest` 作为补充守卫（含一条自证判据能区分块内 / 块外的用例）。

#### 回归与门禁

- 新增测试 6 个文件：`VaultKeyDomainTest`(6) / `BackupPasswordRulesTest`(4) /
  `LabDraftRulesTest` / `SecureFlagScopeTest` / `CheckupUpcomingPdfTest` /
  `AlarmCallsOffMainThreadTest`(2)；`RecordDeletionCascadeTest` 增 6 条（现 28 条）。
- **负向对照三组**（都造「能编译的违规形状」，确认守卫真的会红）：
  1. 注释掉 4 处 `alertDao.deleteUnackedByRef(` ⇒ `RecordDeletionCascadeTest` 28 条里 6 条 FAIL；
  2. `VaultKeyDomain.decide` 的 `localKey == null -> ADOPT` 改 `PROCEED` ⇒ 6 条里 1 条 FAIL；
  3. `MeViewModel.saveMedication` 拆掉 IO 包装 ⇒ `AlarmCallsOffMainThreadTest` 精确报
     `MeViewModel.kt:52 Scheduler.cancelAllFuture`。
- 全门禁 `E:\ASHKB\batch1-gate2.log`：**BUILD SUCCESSFUL in 2m 50s**；
  单测 **127 文件 / 1061 条** failures=0 errors=0 skipped=0；
  detekt **0**；lint total **168** = **0 Error** + 160 Warning + 8 Information，
  **本轮改动文件零命中**；`verifySpecSync` 通过。
- 本批**未改** `versionCode` / `versionName`（仍 122 / "1.2.10"），未发版。
### 十三、缺陷工单第 2 批：四项需 v19→v20 迁移的修复 · 2026-10-25 · 随 v1.2.11 发布

工单 `ASHKB-缺陷修复执行工单-724cf39.md` 里剩下的四项（A01 / A04 / A06 / B01）都需要落库结构配合，
按维护者裁决「先做不需 schema 的 10 项、再单独一笔 v20 做剩 4 项」放在这一批。**库版本 19 → 20**，
新增两列一张表，迁移 `MIGRATION_19_20` 已在 `AppDatabase.ALL_MIGRATIONS` 注册；schema 快照
`app/schemas/com.ashkb.app.data.db.AppDatabase/20.json` 已由构建导出并入库
（`MigrationCoverageTest` 会检查「当前版本必须有对应 schema 文件」）。

#### A01：补剂改计划后旧时刻的闹钟仍会响

改前 `SupplementReminderScheduler.cancelAllFuture` 只遍历**当前** `sup.times` 里的时刻，
而闹钟的身份是 `supId|date|time`。把 08:00 改成 20:00 之后，08:00 那条闹钟已经不在
`times` 里、取消不到，于是**用户改完时间仍会在旧时刻被提醒**；接收器也只看「是不是今天、
有没有打过卡」，不看「这个时刻还是不是当前计划的一部分」。

改法两层：

1. **持久化已注册的槽位键**（`SharedPreferences("supplement_alarms")` 里的字符串集合，
   键格式 `supId|yyyy-MM-dd|HH:mm`）。`rescheduleAll` 排程时把每个槽位记进去；
   `cancelAllFuture` 改**两段式**——先按记录取消（与当前 `times` 无关，这正是能捞回
   08:00 的原因），再按当前定义扫一遍（覆盖这套机制上线前的历史闹钟），最后清空记录。
   为什么不用系统闹钟列表反查：`AlarmManager` 没有「按 PendingIntent 前缀枚举」的公开 API，
   而「记下来再取消」是简单、可迁移、进程重启也不丢的做法。
2. **接收器加第四道校验**：`SupplementReminderScheduler.isCurrentSlot(sup, time)` ——
   已归档 / 非每日 / 时刻不在当前 `times` 里，任何一条成立就静默 `return`。
   闹钟取消可能因进程被杀、prefs 写入失败、用户清数据而漏掉，**宁可静默不响，
   也不要发出「已经不需要」的提醒**。

两条补剂同刻不会互相覆盖：闹钟 `reqCode` 是 `("sup|$supId|$date|$time").hashCode()`，
已含 `supId`。

#### A04：档案 JSON 不是全量保真，且导入半完成

改前 `exportProfileJson` 的 profile 块漏 `ui_mode` / `minimal_since`，medications 块只导 14 键
——`risk_tags` / `dose_state` / `taper_note` / `prn_reason` / `duration` / `inj_sites` /
`inj_last_site` / `storage` / `take_with_food` / `check_doctor_told` / `check_leaflet_read` /
`interaction_check_date` 全丢。导入侧 `upsertImportedMedication` 逐条写、**不在事务里**，
中途失败会留下「档案已改、药品写了一半」的状态；导入成功后也**不重建计划槽位、不重排提醒**，
新药单要等到下次冷启动才进计划。

改法：

- 导出补齐 profile 全字段（含 `ui_mode` / `minimal_since`）与 medications 全部持久化字段，
  并加 `format_version`（当前 `2`）。`format_version` 只增不改语义：旧版导出没有这个键，
  导入时按「缺失键不得清空本机已有值」处理。
- 导入整体包 `db.withTransaction`：Profile + 全部药品要么全成、要么全不动。
- 导入成功后 `BackupViewModel` 调 `materializePlannedSlots` 按新药单重建窗口
  （回看 1 天 / 前瞻 7 天，与 `AshkbApplication` 启动期物化同一口径），再重排提醒。
- 同名药仍按 `nameKey` 复用 id、保留 `createdAt`，这条语义没变。

#### A06：`<` / `>` 严格边界被存成了包含边界

改前 `ReportImport.parseRange` 把 `<5` 和 `≤5` 都变成 `refHigh = 5.0`，判读又只用 `>`，
于是「<5 时 5 应当算偏高」这件事**永远判不出来**。

改法（工单明确禁止用 `nextUp/nextDown` 或加减 epsilon 去改用户填的参考值）：

- `lab_results` 加两列 `ref_low_inclusive` / `ref_high_inclusive`（`INTEGER NOT NULL DEFAULT 1`）。
  默认 `1`（包含）是为了让存量数据与旧备份保持原语义。
- 解析侧 `parseLabRow` 用 `^[<＜]` / `^[>＞]` 判严格，存 `inclusive = false`；`≤` / `≥` 存 `true`。
- 判读侧收敛到 `LabBoundary.kt` 的单一实现：`overHigh` 用 `>` 还是 `>=` 由 `refHighInclusive` 决定，
  `underLow` 同理。`HealthRepository.saveLabResult`、`ClinicalThresholds.labNearBoundary`、
  `CheckupLabImaging.isNearBoundary`、导入预览、`ReportPdfWriter` 全部走同一处判定。
- 手工表单（`LabDraft.toRecord`）没有 `<` / `≤` 输入位，改数值即回「包含」语义。
- `ReportImportParserTest` 原有的 `parseRange_variants` 断言 `parseRange("≤5") == parseRange("<5")`
  **保留**（在 `parseRange` 这一层它们确实同值），另加一条
  `parseLab_strictAndInclusiveBoundariesAreDistinct` 钉住「语义差别在 `parseLabRow` 落成标志」。

#### B01：AI 报告重复导入会重复写全部记录

改前每次导入都生成新 id，同一份报告拖两次就有两份行，报表与计数全翻倍。

改法：

- 为「报告类型 + 规范化后的完整内容」算 SHA-256 指纹（`ImportFingerprint`）：字段间用
  `\u001F`、行间用 `\u001E` 分隔，`null` 与空串视为同一值，各字段 `trim()`。
  **不按「日期 + 指标 + 数值」全局去重**——真实场景里同一天测两次同一指标很正常，
  工单明确要求区分「同一份报告」与「同值不同报告」。
- 新增 `report_import_batches` 表（`fingerprint` 唯一索引）登记已导入批次。
  查重 + 批次登记 + 数据行写入**同一事务**；命中时整批跳过、返回 `ImportResult.AlreadyImported`。
- `ReportImportBatchDao.insert` 用 `OnConflictStrategy.ABORT` 而非 `REPLACE`：并发导入撞唯一索引
  直接抛异常、整事务回滚，`REPLACE` 会让重复防护失效。
- 影像导入同样包事务（一次一行，但批次登记与那一行必须同时成立）。
- UI 侧 `CheckupViewModel` 把结果回显：`lab_ai_import_done`（已导入 N 项）/
  `lab_ai_import_duplicate`（此前已导入，本次没有新增任何记录）/ 影像同形两条，中英各四条。
- `skippedLines`（解析器诊断信息）**不参与指纹**，否则同一份报告换个解析器版本就被当成新报告。

#### 顺手做的一处结构整理

`HealthRepository` 因 A06/B01 的代码增长被 detekt `LargeClass` 判超阈值。判断：这不是「有坏味道」，
而是把「导入一份外部报告」这件事塞进了本来就最大的类里——于是把导入逻辑抽成
`data/repo/AiReportImporter.kt`（指纹 + 批次 + 逐行写入，含自己的事务），
`HealthRepository.importLabReport` / `importImagingReport` 变成一行委托。
没有放宽任何 detekt 阈值、没有新增基线条目。

#### 回归与门禁

- 新增 `LabBoundaryInclusiveTest`（7 条，严格/包含 × 上界/下界 + 旧数据默认包含 +
  临界与越界判据同源不矛盾）、`ImportFingerprintTest`（10 条，同内容同指纹 / 64 位小写十六进制 /
  改数值·改边界语义·改医院日期·改行序各不同 / null 与空串同 / 空白归一化 / lab 与 imaging 域互不干扰 /
  `skippedLines` 不参与）、`BackupProfileJsonTest`（6 条，覆盖导出全字段 + 导入事务 + 缺键保原值）。
- `SupplementReminderSchedulerTest` 新增 3 条：`20:00` 合法而 `08:00` 已不合法 / 归档或非每日任何时刻都不合法 /
  时刻被删空后任何时刻都不合法。
- 负向对照（均造「能编译的违规形状」）：A04 去掉 `withTransaction` ⇒ 1 条 FAIL；
  A06 把 `inclusive` 判断写死为 `true` ⇒ 2 条 FAIL；B01 去掉指纹查重 ⇒ 1 条 FAIL；
  A01 去掉 `isCurrentSlot` 校验 ⇒ 1 条 FAIL。恢复后全绿，`NEGATIVE-CONTROL-TEMP` 残留 0。
- 全门禁 `E:\ASHKB\batch2-gate2.log`：**BUILD SUCCESSFUL in 3m 48s**；
  单测 **130 文件 / 1088 条** failures=0 errors=0 skipped=0；
  detekt **0**；lint total **169** = **0 Error** + 161 Warning + 8 Information；`verifySpecSync` 通过。
- 本批**未改** `versionCode` / `versionName`（仍 122 / "1.2.10"），未发版。

### 十四、缺陷工单第 3 批：C02 / C03 / C06 · 2026-10-25 · 随 v1.2.11 发布

工单里三项**不动库结构**的加固与文档一致性。第 1 批（A02/A03/A05/A07/B02/B03/B04/B06/C01/C05）、
第 2 批（A01/A04/A06/B01）见上两节；本批之后工单还剩 B05 / B07 / B08 / B09 / C04。

#### C02：恶意备份用大量密钥槽放大 KDF 工作量

备份文件是**外部输入**（可以来自任何来源，包括别人发来的）。`iter` 早有 MIN/MAX 区间保护，
但**密钥槽数量**从来没有约束。解密是「候选秘密 × 槽」的双层循环，每个槽跑一次 PBKDF2
（默认 120k 迭代）；恢复码场景下候选秘密还会翻倍。一个塞进几百个槽的恶意文件因此能把恢复耗时
线性放大到「看起来卡死」——与 iter DoS 是同一类问题，只是换了个维度。

改法：`VaultCipher` 新增 `internal const val MAX_SLOTS = 16`，在**任何 PBKDF2 之前**校验
`slots.length() > MAX_SLOTS` ⇒ 抛 `VaultException("密钥槽数量异常：N > 16", resId =
R.string.backup_err_vault_too_many_slots, resArgs = listOf(N, MAX_SLOTS))`。中英各 1 条新字符串。

**为什么闸门必须排在循环之前**：如果放在循环之后（或干脆没有），恶意文件仍会先跑完
`min(候选数 × 槽数, …)` 次 KDF 才报错，DoS 的目的已经达到。回归用例用「所有槽的 kdf 都写成非法值」
来证明顺序——只有闸在前，才会稳定报槽数量异常而不是「不支持的 KDF」。

#### C03：附件导入先全量落盘再判大小

`AttachmentRepository.importFromUri` 原来用 `input.copyTo(out)` 把选择器的内容**整段写完**，
落完才检查 `sizeBytes > MAX_BYTES`。用户误选一个 2 GB 的视频时，这 2 GB 会真切写进内部存储，
低端机上可能直接写满磁盘、把应用其他文件挤爆；即便随后删掉，全量写的代价也已经付过了。

改法：新增 `internal fun copyBounded(input, out): Long`，`while (total <= MAX_BYTES)` 循环、
最多读 `MAX_BYTES + 1` 字节即停手（多读 1 字节是判据关键：读到 `MAX_BYTES + 1` 才说明确实超限，
恰好 `MAX_BYTES` 的合法文件读满即止、不会被误判）。超限 ⇒ 删文件、返回 null。

同时补了两条**清理路径**（原代码没有）：读取中途抛异常（URI 失效 / 存储拔出 / 写入失败）⇒ 删掉
半截文件，否则留下一个没有任何 DB 行指向的明文残片；`dao.upsert` 失败 ⇒ 同样删文件，否则库外留
一个界面上看不到、用户也删不掉的孤儿字节。两处都用 `runCatching{}.onFailure{}` 而不是裸
`catch (e: Exception)`（既不吞异常，也不触发 detekt `TooGenericExceptionCaught`）。

#### C06：文档与实现不一致（五处）

只改文档，不动实现、不动版本号：

1. `README.md` 活疫苗描述：原「活疫苗 × 生物制剂**强制**医生确认」⇒ 改为「活疫苗且医生确认状态为
   **待确认**时显示安全警报；**当前不读取生物制剂药单、不阻止保存**」。依据
   `domain/VaccineSafety.kt:28` 与 `data/repo/HealthRepository.kt:984`——实际行为只是
   `insertAlertOnce(severity = "high")` 加一条警报，既没有读药单也没有拦保存。
2. `README.md` 「恢复前自动快照可撤销」⇒ 改为「恢复前自动写入 pre-restore 快照（**快照文件已落盘，
   应用内「撤销这次恢复」入口尚未实现**）」。撤销入口是工单 B07，本批未做，不得继续宣称已可用。
3. `HANDOFF.md` 签名回退：原「缺失时自动回退 debug 签名（构建不会报错）」⇒ 改为「**缺正式签名时
   release 构建直接失败**（`GradleException`，v1.0.75 S-13 起）；只有显式
   `ASHKB_ALLOW_DEBUG_SIGNING=1` 才允许产出 debug 签名的冒烟包」。依据
   `app/build.gradle.kts:158-176` 的 `gradle.taskGraph.whenReady` 分支——文档落后了 30 多个版本。
4. `NEXT-SESSION.md` 删除写死的单测条数、lint 计数与 `origin/main` 固定 SHA ⇒ 改为「以当前源码与
   CI 为准」。这类数字每次改动都会变，写死必然过期（本次核对时已发现第 2 批那一行还写着
   「未提交」，而它其实早已推送）。
5. `HANDOFF.md` 「单文件超 ~500 行的 Screen 按职责拆分」⇒ 补一句「**这是待落实规范，不是已完成
   事实**」并列出当前 11 个超标文件（`WellnessScreen.kt` 1425 行 … `BackupViewModel.kt` 580 行）。

顺带修掉 `README.md` 的 `Room（v19，含 1→19 链式迁移）` 与 `NEXT-SESSION.md` 的
`ASHKB_DB_VERSION = 19` 两处过期陈述（第 2 批已升到 20）。

#### 回归与门禁

- 新增 `VaultSlotLimitTest`（4 条，纯 JVM）：17 槽 + 全部 kdf 非法 ⇒ 报槽数量异常（**顺序证明**）；
  恰好 16 槽不被数量闸拦下、走到口令判定；正常双槽往返不受影响；`resArgs` 逐项相等。
- 新增 `AttachmentCopyBoundedTest`（5 条，纯 JVM）：小文件完整复制；**恰好等于上限的文件不被截断**
  （判据若写成 `>=` 就会误伤合法 20 MB 文件）；超限文件读到上限即停手（断言写入 ≤ 上限 + 一个缓冲区、
  读取次数远小于源可用次数）；读中途抛异常时异常向上抛且已写字节留在流里（由调用方删文件）；
  空流不产生内容。
- 负向对照两轮（均造「能编译的违规形状」）：把 C02 闸门放宽成 `MAX_SLOTS * 100` ⇒
  `槽数量超限时不应先跑 PBKDF2` FAIL；把 C03 的 `while (total <= MAX_BYTES)` 改成 `while (true)` ⇒
  `超限文件在读到上限之后立刻停手` FAIL。恢复后全绿，`NEGATIVE-CONTROL-TEMP` 残留 0。
- 全门禁 `E:\ASHKB\batch3-gate2.log`：**BUILD SUCCESSFUL in 1m**；
  单测 **132 文件 / 1097 条** failures=0 errors=0 skipped=0；
  detekt **0**；lint total **169** = **0 Error** + 161 Warning + 8 Information；`verifySpecSync` 通过。
- 本批**未改** `versionCode` / `versionName`（仍 122 / "1.2.10"），未发版。

### 十五、缺陷工单第 4 批：B09 / B08 · 2026-10-25 · 随 v1.2.11 发布

两项**不动库结构**的修复：把「保存成功、提醒却没排上」从无声变成可操作提示，把 AI 导入的
粘贴草稿从「转屏即失」变成常驻 ViewModel。第 1~3 批见上三节；本批之后工单只剩 **B05 / B07 / C04**。

#### B09：保存后的提醒重排异常被静默吞掉

症状：改药单时刻 / 开关提醒 / 恢复档案之后，数据确实存进去了，但闹钟一条都没排上，
**全程无声**。用户第二天什么也没响，也无从知道该去哪里查。

根因是三段叠起来：① `AlarmRegister.set` 的 `Boolean` 返回值在 8 个调度器里**全部被丢弃**；
② 六条 `rescheduleAll` 返回 `Unit`；③ UI 层的保存路径把它们整段 `runCatching` 掉——
`WellnessViewModel` 与 `TodayViewModel` 的补剂重排连 `runCatching` 都没有，
异常直接抛进 `scope.launch` 终止进程。

改法（四层，逐层都不改闹钟的身份 / 顺序 / 取消语义）：

1. `AlarmRegister` 新增 `internal class RunTally`（`attempted` / `failed` / `aborted` /
   `firstError`）与 `fun reschedule(context, source, block): ReminderHealth.RunReport`：
   把一段重排当**一轮**执行，`CancellationException` 原样抛出、其它异常记
   `aborted = true` + `CrashLogger.recordNonFatal` 而**不向外抛**（数据已保存，
   不能因为提醒排不上就报成保存失败），`finally` 恢复上一层的计数器。
2. 六条 `rescheduleAll`（用药 / 补剂 / 复诊 / 运动 / 久坐 / BASDAI）改为返回
   `ReminderHealth.RunReport`，内部改用 `AlarmRegister.reschedule`。
3. `ReminderHealth.RunReport` 加 `aborted: Boolean = false`，`ok` 的判据从
   `failed == 0` 收紧为 `failed == 0 && !aborted`——**整轮被异常打断时 `failed` 可能仍是 0**
   （第一个槽位就抛），只数 `failed` 会把「一条都没排上」误报成正常。
4. 新增 `ui/ReminderNotice.kt`：`postIfFailed(context, report)`，成功（含「没有槽位可排」）
   直接返回，失败时经 `GlobalMessages` 投递「**数据已保存，但提醒重排失败（…）——
   请进入「我的 → 提醒可靠性自检」检查后重试**」（错误摘录截 60 字，完整堆栈在
   `CrashLogger` 的 `last_nonfatal.txt`）。接线到 9 个文件：`MeViewModel`、
   `TodayViewModel`（用药 + 补剂两条）、`WellnessViewModel`、`CheckupViewModel`、
   `ExerciseViewModel`、`ExercisePlansViewModel`、`SymptomViewModel`、`BackupViewModel`、
   `ReminderSettingsSheet`（复诊 / 运动 / 久坐开关与间隔 / BASDAI 周期）。
   启动期与开机广播的路径（`AshkbApplication`、`BootReceiver`）**刻意不提示**——
   用户不在操作中，弹一句只会打扰。

文案首句固定是「数据已保存」：写库与重排本来就是两段，提示也必须分开说，
否则用户会以为刚才那次修改没生效而重复操作。

`BackupViewModel.rematerializeAfterImport` 的**口径变更**：原先「重排失败只记日志、
不阻断导入成功提示」，理由是「用户重进应用时启动期重排会补上」——但启动期重排同样可能失败，
而恢复档案恰恰是提醒最容易全丢的时点（旧行被清、新行刚物化）。现在物化失败仍只记日志
（数据问题另行处理），**重排失败明确告诉用户**，并说清可以重进应用补排。

#### B08：AI 导入草稿转屏即失

`AiImportSheet` 把粘贴文本、解析结果、错误全放在普通 `remember` 里，于是转屏 / 进程重建后
**草稿凭空消失**：用户刚把一份几十行的化验单粘进去、点完解析，屏幕一转，白忙一场。

改法：草稿上移到 `CheckupViewModel`（它在 `AppShell` 里是**常驻**的，不进 Bundle、
不随 sheet 卸载丢失），抽成可单测的 `AiImportDraftStore`（四个 `MutableStateFlow` +
`setDraft` / `markParsed` / `clearDraft`）。

为什么不是 `rememberSaveable`：工单同时要求「大数据不要放进无界 Bundle」，
而粘贴文本正是**体量无上界**的那一类（一份影像报告含所见/结论能到几十 KB），
放进 Bundle 有 `TransactionTooLargeException` 风险。代价是进程被杀时草稿也会没——
这与工单「进程被杀后的超大草稿若不能可靠保存，应明确提示并安全丢弃」一致，
因为本方案根本不会把超大数据写进去。

三条不变量（也是回归用例的落点）：**超限拒收**（超过 `MAX_CHARS = 200_000` 的写入被整体
拒绝并**保留原草稿**，静默截断会解析出缺行的化验单）、**草稿一变就作废预览**（改了几个字
却还挂着旧预览会误导用户）、**入库即清草稿**（重复导入也算已入库，留着草稿会让用户以为
还有未保存内容，再点保存就真的重复写了——B01 的教训）。

预览**从草稿重算**而不是另存一份解析结果：`LabImport` / `ImagingImport` 都不是 `Parcelable`，
塞 Bundle 既不合规也没必要；解析是纯函数，文本还在就能原样重建，「点过解析」这个事实
由 `*_parsed` 标志承载，于是转屏后预览照旧在。`CheckupScreen` 的 `showLabImport` /
`showImagingImport` 同时改 `rememberSaveable`，转屏后 sheet 不再被关掉。
超限时提示「粘贴的内容过长（超过 20 万字），已丢弃本次粘贴。请只粘贴报告正文。」（中英各 1 条）。

#### 回归与门禁

- 新增 `ReminderRescheduleReportTest`（9 条）：报告语义三条（没排任何槽位**不算**失败 /
  整轮被异常中断**必须**算失败 / 有失败就不是 ok）；真实注册路径三条（注册被系统拒绝时
  计入失败并保留首个错误、`CancellationException` 不记成重排失败、成功一轮的计数与闹钟数一致）；
  静态守卫三条（**`ui` 层每处 `rescheduleAll` 都把报告交给了 `ReminderNotice`**、
  守卫的判据能被反例证伪、扫描到的调用点数量足以证明守卫没空转）。
- 新增 `AiImportDraftTest`（12 条）：超限写入整体拒收且保留原草稿、草稿一变作废旧预览、
  入库后清对应草稿、化验与影像两份草稿互不覆盖、`clearDraft` 只清指定种类等。
- 负向对照**四轮**（均造「能编译的违规形状」）：`RunReport.ok` 去掉 `!aborted` ⇒ 2 条红；
  删掉 `SymptomViewModel` 的一处 `ReminderNotice.postIfFailed` ⇒ 1 条红（静态守卫）；
  删掉 `setDraft` 的超限检查 ⇒ 1 条红；注释掉 `importLabReport` 的 `clearDraft` ⇒ 1 条红。
  每轮都只红目标那几条，恢复后全绿，`.negctl` 备份残留 0。
- 全门禁 `E:\ASHKB\batch4-gate1.log`：**BUILD SUCCESSFUL in 2m 14s**；
  单测 **134 文件 / 1118 条** failures=0 errors=0 skipped=0；
  detekt **0**；lint total **169** = **0 Error** + 161 Warning + 8 Information；`verifySpecSync` 通过。
- 本批**未改** `versionCode` / `versionName`（仍 122 / "1.2.10"），未发版。

### 十六、缺陷工单第 5 批：B05 / B07 / C04 · 2026-10-26 · 随 v1.2.11 发布

工单最后三项。**不动库结构**（仍 `ASHKB_DB_VERSION = 20`，本批三处改动都不碰 schema）。
第 1~4 批见上四节；本批之后**工单 22 项全部落地**。

#### B05：恢复成功后运行态与提醒不刷新

- **原状**：`BackupViewModel.doRestore()` 里 `restore()` 写库成功后只回显结果，**运行态与提醒都不重排**——
  用户恢复完档案，首页卡片与闹钟仍是恢复前的（进程若一直存活，可能要等到下次重启才对上）。
- **落地**：把 `AshkbApplication.onCreate()` 里那段启动期刷新（`invalidationTracker.refreshVersionsAsync()`
  → 六条提醒链重排 → `purgeGhostSlots`）抽成 `internal suspend fun rescheduleAllChains(db, meds, today, now, purgeGhostSlots)`，
  启动期与恢复后**共用同一段代码**（否则会出现第二套刷新逻辑，两处慢慢漂移）。
  `doRestore()` 在 `v.rowsOk` 时调 `refreshRuntimeAfterRestore()`：先刷 Room 失效器（否则 UI 仍读旧缓存），
  再重排六条链，失败经 `ReminderNotice.postIfFailed` 提示（B09 已有通道）。
- **为什么抽到 `AshkbApplication` 而不是 `BackupRepository`**：重排需要 `today`/`now`/`meds` 三个运行态入参，
  且六个调度器都依赖 `Application` 级 context；放在 Application 上，启动与恢复后两条路径的参数天然一致。

#### B07：pre-restore 快照「退路存在但不可达」

- **原状**：`BackupRepository.restore()` 每次恢复前都会把当前库导出一份加密快照写到
  `files/backups/pre-restore-<yyyyMMdd-HHmmss>.ashkb`——那是误恢复后**唯一**的退路。但备份页从不列出它、
  也没有任何入口能选它；用户只能靠文件管理器进私有目录（做不到），或重新恢复另一份备份（手上未必有）。
  另有一个更隐蔽的问题：命名只到秒，**同一秒内两次恢复后写的会静默覆盖先写的**，而被覆盖的那份恰好是退路。
- **落地**：
  1. 新建 `data/repo/PreRestoreSnapshot.kt`：命名规则（`PRE_RESTORE_PREFIX` / `PRE_RESTORE_SUFFIX` /
     `PRE_RESTORE_STAMP`）、碰撞后缀 `uniquePreRestoreName(stamp, exists)`（撞了就追加 `-2`/`-3`…，绝不覆盖；
     极端情形退到毫秒级时间戳）、读侧解析 `parsePreRestoreStamp` / `preRestoreCollisionIndex` /
     `isPreRestoreName`（**含路径穿越拒绝**：名字里带 `/`、`\`、`..` 一律不认）、`sortPreRestoreNames`（最近在前，
     同秒按碰撞序号倒序）、`PreRestoreStore`（`list` / `latest` / `read`，有界读）。
  2. `BackupRepository.restore()` 的快照写入改用 `uniquePreRestoreName`；**落库与命名逐字不变**，历史快照仍可读。
  3. `BackupViewModel` 新增 `_preRestoreSnapshot` + `refreshPreRestoreSnapshot()` + `undoFromPreRestoreSnapshot(password)`；
     后者把快照字节交给新抽出的 `verifyBytes()`——与普通恢复**同一条**解密 / 自校验 / 密钥域检查路径
     （工单第 2 条明确要求复用），之后的确认与执行完全复用既有 `doRestore()`。
  4. 备份页 `RestoreSection` 之前新增 `PreRestoreSnapshotSection`：有可用快照才渲染（无快照**不显示空入口**），
     显示文件名 / 时间 / 来源说明、口令输入框、「用该快照撤销」按钮，以及一句关键提示
     「撤销本身也是一次恢复：执行前会先为当前状态再留一份快照，因此还能再撤回来」。
  5. 中英各 8 条新串（`backup_snapshot_*`），插在 `strings_backup.xml` 末尾。
- **口令语义**：快照是用**当时那次恢复的口令**加密的，应用**不保存**它，用户必须重新输入；
  输入后只进内存态 `restorePassword`，`doRestore` 用毕清零（与既有恢复链一致）。
- **为什么不新造第二条恢复链**：两条链必然漂移（一条改了密钥域检查、另一条忘改就是安全洞）。
  撤销与恢复的差别只有「字节从哪来」，其余必须逐字相同。

#### C04：CI 只打印签名，不能证明发布签名身份

- **原状**：`.github/workflows/ci.yml` 只有一条 `build-and-test`，且**无条件** `ASHKB_ALLOW_DEBUG_SIGNING=1`；
  验签步骤仅在「配置了可选 secret」时才严格比对。结果：**任何一个 tag 都能产出一个 debug 签名的"正式包"**，而 CI 是绿的。
- **落地**：拆成两条流水线——
  - `build-and-test`（main / PR）：`if: !startsWith(github.ref, 'refs/tags/')`，保留 `ASHKB_ALLOW_DEBUG_SIGNING=1` 冒烟，
    摘要比对保持**可选**语义（配了才比）。文件头写明「这类 debug 签名的 APK 不得对外发布」。
  - `release`（仅 `refs/tags/`）：`if: startsWith(github.ref, 'refs/tags/')`。**先验外部依赖**——
    keystore / 三个口令 secret 缺任一即 `::error::` + `exit 1`；`ASHKB_EXPECTED_CERT_SHA256` **未配置直接失败**
    （不再是 `[ -n ]` 跳过）。然后落 keystore 与 `local.properties`，`gradle clean assembleRelease`，
    最后 `apksigner verify --print-certs` 取 SHA-256 与预期**逐字比对**，不一致即失败。
    这条 job **刻意不设** `ASHKB_ALLOW_DEBUG_SIGNING`：keystore 一旦缺失/无效，`app/build.gradle.kts` 的
    taskGraph 钩子会直接抛异常，而不是安静产出一个 debug 签名的"正式包"。
- **README**：C06 时改的「应用内撤销入口尚未实现」随本批改为「备份页可用它撤销上一次恢复，撤销本身也会先留一份新快照」。
- **真流水线验证（2026-10-26，三次一次性探针 tag，验证后全部删除，远端 `git ls-remote --tags` 确认零残留）**：
  先按本机 `ashkb-release.jks` 配好 5 个 secret（`ASHKB_KEYSTORE_BASE64` = keystore 的 base64、
  `ASHKB_STORE_PASSWORD` / `ASHKB_KEY_PASSWORD`、`ASHKB_KEY_ALIAS=ashkb`、
  `ASHKB_EXPECTED_CERT_SHA256=38ca80a6…d7d`——与本机 `apksigner verify --print-certs` 读出的
  `CN=ASHKB, OU=Personal, O=weante, L=Shenzhen, ST=Guangdong, C=CN` 证书摘要逐字一致），然后：
  ① 正常 tag ⇒ `release` job **success**、`build-and-test` **skipped**（路由正确），验签步读到的
  `V2 Signer` 证书 DN 与正式证书一致，日志末行 `✅ 正式签名身份已验证`；
  ② 把预期摘要换成全零 ⇒ `release` **failure**，报
  `签名摘要不匹配：实际 38ca80a6…d7d，预期 ***（debug 签名或错误的 keystore 一律失败）`；
  ③ 删掉预期摘要 secret ⇒ `release` **failure**，在「Require release signing material」步即失败，
  报 `未配置 secret ASHKB_EXPECTED_CERT_SHA256——tag 构建必须能证明签名身份，不允许跳过比对`。
  **缺 secret 是秒级失败、不白烧 4 分钟构建**，因为该步刻意排在 `assembleRelease` 之前。
  三次 run 已 `gh run delete` 清除，不把失败探针留在工作流历史里。
  ⇒ C04 验收条件「模拟 tag 时缺 secret / 错误 digest / debug 签名均失败，正确 digest 才通过」**已在真 GitHub 流水线闭环**。

#### 回归与门禁

- 新增 `PreRestoreSnapshotTest`（13 条）：命名与解析（写侧格式能被读侧原样解析回来、碰撞后缀仍解析回同一时间戳、
  同秒追加后缀且绝不覆盖、非法名字一律不认、**时间戳合法但含路径成分的名字必须被显式拒绝**）、
  列举排序（最近在前、同秒带后缀的在前、只列本应用快照、没有快照时 `latest` 为 null 且不创建目录）、
  读取（逐字节一致、空文件标不可用且 `latest` 跳过它、超上限标不可用、拒绝非法名与不存在文件）。
- 新增 `ReleaseSigningWorkflowTest`（5 条静态守卫）：存在**正向** tag 触发的发布 job、该 job 不得放行 debug 签名、
  该 job 必须要求预期摘要（不得 `if [ -n "$VAR" ]` 跳过，必须 `[ -z "$VAR" ]` ⇒ `::error::` ⇒ `exit 1`）、
  普通 main CI 仍用 debug 签名且显式排除 tag、文件头写明冒烟包不得发布。
- 负向对照**四轮**（均造「能编译/能解析的违规形状」）：
  ① 给 `release` job 加 `ASHKB_ALLOW_DEBUG_SIGNING` ⇒ `tag job 不得放行 debug 签名` 红；
  ② 把 `if [ -z "$EXPECTED" ]` 改成 `if [ -n "$EXPECTED" ]` ⇒ `tag job 必须要求预期签名摘要而不是可选比对` 红；
  ③ 把 release 的 `if` 取反 ⇒ 3 条红（发布 job 不存在 / 不得放行 debug 签名 / 摘要必填）；
  ④ 删掉 main job 的 `ASHKB_ALLOW_DEBUG_SIGNING` ⇒ 2 条红。
  每轮只红目标那几条，恢复后全绿，`.negctl` 备份残留 0。
- **守卫自身修过一次**（值得记）：第一版用「job 文本含不含 `refs/tags/`」识别发布 job，
  把取反的 `build-and-test` 认成了 tag job；第二版又用「job 里出现 `[ -n "$ASHKB_EXPECTED_CERT_SHA256" ]`」做判据，
  被负向对照用 `$EXPECTED` 绕过。最终判据改成**语义匹配**：`^\s*if\s+\[\s*-n\s+"\$[A-Za-z_]+"\s*\]`，
  且**先剥注释**（`ci.yml` 里「这里刻意不设 ASHKB_ALLOW_DEBUG_SIGNING」这句说明文字否则会把自己判成违规）。
- 全门禁 `E:\ASHKB\batch5-gate2.log`：**BUILD SUCCESSFUL in 2m 13s**；
  单测 **136 文件 / 1136 条** failures=0 errors=0 skipped=0；detekt **0**；
  lint total **169** = **0 Error** + 161 Warning + 8 Information；`verifySpecSync` 通过。
  首次门禁 `batch5-gate1.log` 因 7 条 `MagicNumber`（`PreRestoreSnapshot.kt:90/91/107/108` 裸 `15`/`16`）失败 ⇒
  抽 `STAMP_LENGTH` 常量后重跑绿。
- 本批**未改** `versionCode` / `versionName`（仍 122 / "1.2.10"），未发版、未装机。

---

## [v1.2.10] — 2026-10-19

**七批积压改动合并发布。** v1.2.9 之后陆续落地的工作一直没有单独发版：审查第二、三批（含 §6.7 顺延键）与裁决项 3、6、7，按需用药常驻首页 + 每天只记一次，UI 2.0 批次 B–E（换形 / 换件 / 换图 + 启动图标底色），§06 双主题验收的三块收尾（健康 Hub「今日体征」面板 + 紧急卡 danger-soft 瓦片、报表「稳定期」结论胶囊、知识库类别徽章），以及 2026-10-18 定位并修掉的真机间歇启动崩溃。本版一次发出。

**⚠️ 为什么这一版值得升**：线上 **v1.2.9 带着那个间歇启动崩溃**——`TodayViewModel` 的 `_yesterdayPending` 声明在 `init` 之后，而主线程上 `viewModelScope.launch` 默认 `CoroutineStart.DEFAULT` 会**同步内联执行到第一个真挂起点**，于是 `init` 里那次 `refreshYesterdayPending()` 读到尚未赋值的字段。**本版已修**（字段前置 + 静态守卫 + 全仓同类形状扫描）。

**无库结构变更**（`ASHKB_DB_VERSION` 仍 19），可直接覆盖安装；无迁移、无数据改写。

**本版未做**：§06 六帧的**真机观感**在发布前未逐帧装机复核（设备侧无线调试未开）；**发布后已补做，并因此抓到一个回归**——见下方「### 一」里的「⚠️ 发布后回退」段。裁决项 5（化验临界值显示，`domain/ClinicalThresholds.kt` 在子代理禁改清单）与审查报告 §十 三条澄清仍挂账。

### 〇、发布后回退：BASDAI「稳定期」胶囊从迷你图卡挪到全宽卡

**问题（真机实证，浅深双主题均复现）**：v1.2.10 发布后按 §06 六帧做真机双主题验收，报表「趋势」页的 **BASDAI 走势卡标题被截断成「BASDAI 总…」**，末值 `1` 紧贴「稳定期」胶囊、几乎粘连。根因：`SmallTrendChart` 的标题行是「`weight(1f)` 标题 + 末值 + `trailing` 胶囊」三段，而**两列小多图的单格只有约 170dp**——装不下 7 个字的标题加两段尾部内容，标题列被压到只剩省略号。**这是 §06 ④ 落地时引入的回归**，`Ui2ConclusionBadgesTest` 的 6 条静态断言（只验槽位存在与顺序）**没有覆盖实际渲染宽度**，所以测试全绿而真机可见。

**修法（改挂宿主，不改判据）**：
- `app/src/main/java/com/ashkb/app/ui/components/SmallTrendChart.kt`：**删除** `trailing` 形参与其 `trailing?.invoke()` 调用，标题行恢复「`weight(1f)` 标题 + 末值」两段；KDoc 补一段 ⚠️ 说明「这里刻意没有结论槽」及原因。
- `app/src/main/java/com/ashkb/app/ui/report/ReportScreen.kt`：`MiniSeries` **删除** `badge` 字段、`TrendCharts` 删除 `basdaiStable` 与 `badge = …` 传参、`MiniSeriesCell` 删除 `trailing = …`；改为在**概览页那张全宽 `SectionCard`** 上用 `action = if (basdaiStable) { { StatusChip(…) } }` 渲染同一枚胶囊（`SectionCard.action` 是 `@Composable RowScope.() -> Unit`，标题列已 `weight(1f)`、动作区非权重排在之后，正是设计稿 `p-head` 右侧 `st st-ok` 的位置）。
- 判据不变，仍是 `!ClinicalThresholds.basdaiHigh(o.basdaiLatest.total)` 且要求 `o.basdaiLatest != null`；颜色仍走 `StatusTone.Success`；字符串仍是 `report_basdai_stable`。
- **`config/detekt/baseline.xml` 同步回退**：`:31`/`:80` 两条既存豁免的签名去掉 `trailing: (@Composable () -> Unit)? = null,`，恢复到 v1.2.10 之前那份 42502 B / 316 行 / 309 条 `<ID>` 的原样（`git diff --numstat` = `2 2`，即正好这两行的往返，**零新增、零净增条目**）。

**回归**：`app/src/test/java/com/ashkb/app/ui/Ui2ConclusionBadgesTest.kt` 改写为 6 条：`稳定期胶囊挂在全宽 BASDAI 卡的标题行右侧`（在 `OverviewPage` 区间内取 BASDAI 卡，断言 `action = if (basdaiStable)`、`R.string.report_basdai_stable`、`!ClinicalThresholds.basdaiHigh(o.basdaiLatest.total)`、`tone = StatusTone.Success`）+ `迷你图卡不再承载结论胶囊`（**反向断言** `trailing` 形参 / `val badge` / `trailing = if (s.badge != null)` 三者均不得回潮，且标题行仍是「权重标题 → `Text(lastLabel`」的顺序）+ 原有 4 条。类 KDoc 补一段「静态断言的边界」：能证明槽位存在、证明不了放得下。

> ⚠️ **负向对照两轮（都是「能编译的违规形状」）**：①把 `action = if (basdaiStable)` 改成 `action = if (false)` ⇒ 6 条里**正好 1 条 FAIL**（「稳定期胶囊挂在全宽 BASDAI 卡的标题行右侧」）；②把 `val badge: String? = null` 加回 `MiniSeries` ⇒ **正好 1 条 FAIL**（「迷你图卡不再承载结论胶囊」）。两轮其余 5 条仍 pass，`NEGATIVE-CONTROL-TEMP` 标记随后核为零命中。

**门禁**：`E:\ASHKB\ui2-fix-basdai-gate1.log` → **BUILD SUCCESSFUL in 3m 18s**（42 tasks: 17 executed, 25 up-to-date）。单测 **993 条 / 116 文件全绿**；detekt **0**；lint **0 error**（184 = 176 Warning + 8 Information）；`verifySpecSync` 通过。release APK 重建：`app/build/outputs/apk/release/app-release.apk` **5,213,292 B @ 2026-10-21 23:37:17**，SHA-256 `9C03C5184B8E540ABB98B66A3408D29D91730583DAC613B1FA7D9E28AE61FF89`（`E:\ASHKB\ui2-fix-basdai-apk1.log`，1m 49s）。

**教训（写进文档以免重犯）**：**静态断言只能证明「槽位存在、顺序正确」，证明不了「放得下」**。凡新增「标题 + 数值 + 徽章」这类三段式布局，必须真机看一眼；窄格（两列网格的单格）尤其危险——把结论类徽章挂在宽卡标题行，而不是塞进迷你图。

**真机复验（2026-10-21，修复后装机）**：`adb install -r` 覆盖安装 ⇒ `versionCode=122 / versionName=1.2.10`，数据保留。**深色**：趋势页 BASDAI 卡标题完整显示「BASDAI 总分走势」、末值 `1` 右侧独立、窄格内无胶囊（`fix-light-03b-report-trend.png`）；概览页 BASDAI 宽卡标题行右侧为**深绿底 `● 稳定期`** 胶囊（`fix-dark-03-report-overview2.png`）。**浅色**：概览页同一位置为**浅绿底 `● 稳定期`** 胶囊、标题「疾病活动度（BASDAI）」完整不截断（`fix-light-03-report-overview.png`）。两主题 `uiautomator dump` 均含 `text="疾病活动度（BASDAI）"` 与 `text="稳定期"` 两个独立节点 ⇒ 胶囊确在宽卡标题行、非窄格内。截图留档 `E:\ASHKB\ui2-shots\ui20\v1210\fix-*.png` + 同名 `.xml`。设备已还原（`uimode night no`、`auto_time_zone 1`、时区 `Asia/Hong_Kong`）。

### 一、UI 2.0 §06 ④⑤ 收尾：报表「稳定期」结论胶囊 + 知识库类别徽章

> ⚠️ **本节的 ④（结论胶囊）在发布后已回退改挂全宽卡**：下方描述的是发布时的形态（挂在 `SmallTrendChart.trailing`），真机验收发现窄格截断，现改为 `SectionCard.action`。以「### 〇、发布后回退」为准；本节保留发布时的原始记录，便于回溯。

**背景**：§06 双主题验收还剩两块缺口——④ 报表页 BASDAI 走势卡缺设计稿要求的「稳定期」状态胶囊（当时只有 ≥4.0 的高危胶囊），⑤ 知识库条目的类别标签渲染成了卡片内左上角的胶囊，而设计稿要的是**行右侧的软底小徽章**。维护者裁决（m05521）两项都做。**复核后推翻了此前「这两块要先解除 `domain/`+`data/` 禁改」的判断**：所需数据（`KbEntry.category`、`BasdaiRecord.total`）与阈值常量（`ClinicalThresholds.BASDAI_HIGH`/`basdaiHigh`）**在现有模型里全都已经存在**，两块都只改 `ui/` 层。

**改动（全部在 `ui/` 层，无新 ViewModel / 无 domain / 无 data 改动、无库结构变更、无版本号变更）**：

- `app/src/main/java/com/ashkb/app/ui/components/SmallTrendChart.kt`：新增末位可选形参 `trailing: (@Composable () -> Unit)? = null`（标题行右侧的结论槽），在标题行 `Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom)` 的 `if (lastLabel != null)` 之后调用 `trailing?.invoke()`。该 `Row` 以 `Modifier.weight(1f)` 的标题列开头、尾部再挂非权重子项，**不会**触发 v1.0.90 记下的「元素被挤成零宽」问题（那条教训说的是权重子项排在非权重尾部元素**之前**）。空数据分支会 `return@Column` 提前返回，故无数据时不渲染结论槽（调用方保证）。
- `app/src/main/java/com/ashkb/app/ui/report/ReportScreen.kt`：`MiniSeries` 新增末位字段 `val badge: String? = null`（存**文案**而非资源 id，守住「资源在组合期解析」的既有约定）；`TrendCharts` 里新增 `val basdaiStable = t.basdai.lastOrNull()?.let { !ClinicalThresholds.basdaiHigh(it.total) } == true`，BASDAI 那一格的 `MiniSeries` 传 `badge = if (basdaiStable) stringResource(R.string.report_basdai_stable) else null`；`MiniSeriesCell` 据此传 `trailing = { StatusChip(text = s.badge, tone = StatusTone.Success) }`。选 `StatusChip` 而非自绘，因为设计稿 `.st-ok`（`background:var(--ok-soft); color:var(--ok-on)` + 前置 `<i></i>` 圆点）与它逐项对应，且 `ok-soft`/`ok-on` 与项目 `successContainerLight`/`onSuccessContainerLight` **逐字节同值** ⇒ **零新增颜色令牌**。
- **顺手收敛一处魔数**：`ReportScreen.kt` 里 BASDAI 高危胶囊原写裸字面量 `if (o.basdaiLatest.total >= 4.0)`，改为 `if (ClinicalThresholds.basdaiHigh(o.basdaiLatest.total))`——该文件同时新增了 `< 阈值` 的「稳定期」判定，两处口径必须同源，否则日后调阈值会只改一处。
- `app/src/main/res/values/strings.xml` / `values-en/strings.xml`：新增 `report_basdai_stable`（`稳定期` / `Stable`），**插在 `report_basdai_section` 与 `report_basdai_trend` 之间**，中英同名同序（`EnglishStringsParityTest` 要求）。⚠️ **不能复用 `stage_stable`（`缓解期` / `Remission`）**——那是 profile 的**病情分期**字段，与「BASDAI 走势当前区间」不是同一概念；也不能复用 `dom_thr_adherence_good`（`达标`），那是**用药依从率 ≥90%** 的判定。全仓此前无「稳定期」串。
- `app/src/main/java/com/ashkb/app/ui/knowledge/KnowledgeScreen.kt`：新增 `@Composable private fun CategoryBadge(category: String)`——`Box(clip(shapes.extraSmall).background(tone.colors().first).padding(horizontal = Spacing.sm, vertical = Spacing.xxs))` + `labelSmall.copy(fontWeight = FontWeight.Bold)` 文字，颜色一律走 `StatusTone.colors()`（`Tone.kt` KDoc 明令「禁止各屏幕自己写 `when (tone)`」）。`KbListCard` 里把类别胶囊**从 `FlowRow` 移出**，改为标题行 `Row(verticalAlignment = Alignment.CenterVertically)`：标题 `Text(…, modifier = Modifier.weight(1f))` + 徽章非权重排在其后；`FlowRow` 现只剩三枚状态胶囊（高风险 / 有备注 / 已过复核日）。
- **徽章形态的取舍（记一笔，避免日后被「统一成 StatusChip」）**：设计稿 `.tier` 是 `font-size:10px; font-weight:800; padding:3px 8px; border-radius:6px`。项目里 12sp 是硬下限（`Type.kt`），故字号取 `labelSmall`(12sp)+Bold 而非 10px；圆角取 `shapes.extraSmall`(6dp) 对齐设计稿。**刻意不复用 `StatusChip`**：它是 `CircleShape` + `Size.chipHeight`(28dp) 下限的胶囊，挂在标题行右侧会显得比标题还重、并把行高顶起来。
- **`categoryLabel` 折行**：原来 6 支 `when` 有 3 支挤在同一行（超 140 字符，是 `config/detekt/baseline.xml` 的一条 `MaxLineLength` 条目）。本次重排为**每支一行**，该旧条目因文本形态改变而失配——但它**不会被重新上报**（新行都远短于 140 字符），即顺带还掉一处历史豁免。
- 知识库条目底部的证据等级行 `"${tierShortLabel(entry.sourceTier)} · ${entry.sourceName}"` **原样保留**（设计稿要加的是类别徽章，不是替换证据等级）。

**回归**：新增 `app/src/test/java/com/ashkb/app/ui/Ui2ConclusionBadgesTest.kt`（6 条静态源码断言，沿用 `HealthHubVitalsPanelTest.kt` 的 `readSource` 上溯 `settings.gradle.kts` 写法）：① `SmallTrendChart` 标题行保留结论槽且 `trailing?.invoke()` 落在标题行内、权重标题列在其**之前**；② 「稳定期」只在 `!ClinicalThresholds.basdaiHigh(it.total)` 时挂上；③ BASDAI 高危胶囊判据已收敛到 `basdaiHigh` 且**裸字面量 `total >= 4.0` 不得回潮**；④ 类别徽章在标题行右侧、标题 index < 徽章 index，且 `FlowRow` 内不得再有 `categoryLabel(entry.category)`（三枚状态胶囊仍在）；⑤ 徽章走 `shapes.extraSmall` + `labelSmall`+Bold + `categoryTone(category).colors()`，**徽章实现内不得出现 `StatusChip(`**；⑥ 证据等级行原样保留。

> ⚠️ **负向对照已做两轮（都是「能编译的违规形状」）**：把 `CategoryBadge(entry.category)` 换成 `CategoryBadge("")` ⇒ 6 条里**正好 1 条 FAIL**、正是「行右侧徽章」那条；把 `trailing?.invoke()` 注释掉 ⇒ **正好 1 条 FAIL**、正是「trailing 必须真的渲染」那条。两轮其余 5 条仍 pass ⇒ 守卫钉住了目标形状且无过宽误报，标记随后已核为零命中。

**detekt 基线记账（重要，非「新增豁免」）**：首轮门禁在 detekt 失败——`SmallTrendChart.kt:60:5` 报 `LongMethod (131 > 80)` 与 `CyclomaticComplexMethod (complexity 17 > 15)`，**这两条本来就是 `config/detekt/baseline.xml:31`/`:80` 里的既存豁免**，只因加了 `trailing` 形参使**签名漂移**而失配、于是老问题重新上报（`trailing?.invoke()` 让复杂度 16→17）。按 `release-bodies/v1.2.7.md:86-92` 的既有先例（`KbDetailDialog` 加 `today: String` 后同步更新基线签名字串、**未新增任何豁免条目**），本次只把那两条 ID 的**签名字符串同步**加上 `trailing: (@Composable () -> Unit)? = null,`，基线 316 → 316 行、净增 2 处文本改写、**零新增条目**（改动前已备份到 `E:\ASHKB\_baseline-before.xml`，`Compare-Object` 显示 diff 恰为这 2 行；核对通过后该临时备份已删除）。同时把 `SmallTrendChart` 的 `trailing` 文档从「形参内嵌注释」改为规范 `@param`（KDoc 内嵌注释会**逐字进入基线 ID**，把文档写进基线是不可接受的）。

**门禁**：`E:\ASHKB\ui2-45-gate2.log` → **BUILD SUCCESSFUL in 3m 17s**（42 tasks: 15 executed, 27 up-to-date）。单测 **993 条 / 116 文件全绿**（`failures=0 errors=0 skipped=0`；987 → 993 的增量就是新增的 6 条）；detekt **0**；lint **0 error**（184 = 176 Warning + 8 Information）；`verifySpecSync` 通过。（首轮失败轮为 `E:\ASHKB\ui2-45-gate1.log`：BUILD FAILED in 21s，仅 detekt 那 2 条。）

**仍未做**：这两块的**真机观感**需维护者本人过目（设备侧无线调试未开，本轮未装机）；当时未推送、未发版；**这批改动随 v1.2.10 一并发布**。release APK 已随本批重建：`app/build/outputs/apk/release/app-release.apk` **5,213,288 B @ 2026-10-18 22:17:53**，SHA-256 `4F0FC93B890F830FC93624D985762738BFCF531E5FB6E7B753634DC40CFFD8F8`（日志 `E:\ASHKB\ui2-45-apk1.log`，4m 8s）。

### 二、健康 Hub 首屏「今日体征」面板 + 紧急卡 danger-soft 瓦片（UI 2.0 §06 ③ 收尾）

**背景**：§06 双主题验收比对设计稿时，健康 Hub（③）还差两块——首屏没有「今日体征」面板（不点进二级页看不到核心数值），以及三个入口瓦片里**紧急卡没做 danger-soft**。维护者裁决（m05132）只做这两项、**不碰 `domain/` 与 `data/`**，其余缺口（报表「稳定期」胶囊、知识库信源等级徽章）暂缓。

**改动（全部在 `ui/` 层，无新 ViewModel / 无 domain / 无 data 改动、无库结构变更、无版本号变更）**：

- `app/src/main/java/com/ashkb/app/ui/AppShell.kt`：`HealthHub` 在标题栏 item 之后插入 `item { VitalsPanel(vitals = vitals, weight = weight, onOpen = onOpenWellness) }`；文件末新增 `@Composable private fun VitalsPanel(vitals: Vitals?, weight: WeightLog?, onOpen: () -> Unit)`，四格复用既有 `SectionCard` + `StatTile`（**两列 × 两行**，格子顺序照设计稿 `grid-template-columns:1fr 1fr`：血压 / 心率 → 体温 / 体重）。
- 判色与体征二级页 `WellnessScreen.VitalsHero` **逐支一致**：抽成三个纯函数 `temperatureTone` / `bloodPressureTone` / `heartRateTone`，全部引用 `domain/ClinicalThresholds` 具名常量（`FEVER_ALERT 38.5` / `FEVER_LOW 37.3` / `BP_HIGH_SYS 140` / `BP_HIGH_DIA 90` / `BP_LOW_SYS 90` / `HR_LOW 60` / `HR_HIGH 100`），UI 层不写魔数。**未记录给 Neutral**（不染警示色——未记录不是坏消息），数值正常给 `Success`，越界给 `Warning`/`Danger`。
- **为何把判色抽成三个函数**：三组 `when` 内联会让 `VitalsPanel` 的 `CyclomaticComplexMethod` 超阈值 15——与批次 C `AshkbTextField`（19>15）同一失败模式；抽出后 `VitalsPanel` 只剩 3 支，三个 helper 各 3–4 支。
- **没记的格显示「未记录」而非隐藏**：面板的价值是让用户一眼看出「哪项今天还没量」，留白反而看不出缺口；四格取数统一 `?: notRecorded` 回退。
- 体温 / 体重浮点渲染用 `String.format(Locale.US, "%.1f", …)`（`FormatLocaleGuardTest` 只拦 `"…".format(` 隐式 locale，显式 Locale.US 才保证法语等区域不出现逗号小数点），单位沿用项目既有的硬编码字面量惯例（`"℃"` / `"kg"`，与 `WellnessVitalsSections.kt` 的 `WeightCard` 一致），血压 `"$sys/$dia"`。
- `HealthHub` 的紧急卡 `NavRow` 加 `tone = StatusTone.Danger` ⇒ 走 `Tone.kt:23` 的 `dangerContainer to onDangerContainer`，即设计稿要求的 **danger-soft 瓦片**，**零新令牌**（`NavRow` 的 `tone` 参数本就是为这类「入口本身有语义」的场合而加）。另两个入口（营养与骨健康 / 复诊管理）**保持默认 primaryContainer 配色**——语义色只留给紧急卡，否则「特殊地位」不成立。
- **零新增字符串资源**：四格标题与「记录 / 编辑」按钮全部复用既有串（`vitals_today_title` / `vitals_temperature_short` / `vitals_bp` / `vitals_heart_rate` / `vitals_today_weight` / `vitals_bpm_unit` / `common_not_recorded` / `common_edit` / `common_record`），故 `EnglishStringsParityTest` 天然不受影响。

**回归**：新增 `app/src/test/java/com/ashkb/app/ui/HealthHubVitalsPanelTest.kt`（7 条静态源码断言，与 `ui/me/MedRouteFrequencyGuardTest.kt` 同一套 `readSource` 上溯 `settings.gradle.kts` 的写法）：① `HealthHub` 里真的调用了 `VitalsPanel` 且标题用 `vitals_today_title`；② 四格标题资源都在；③ 四格取数都有 `?: notRecorded` 回退；④ 判色引用全部 7 个 `ClinicalThresholds` 具名常量且含 `StatusTone.Neutral`；⑤ 紧急卡 `NavRow` 含 `tone = StatusTone.Danger`；⑥ **反向断言**另两个入口不含 `tone =`；⑦ 体温/体重走 `String.format(Locale.US, "%.1f", it)`。

> ⚠️ **负向对照已做（这次做对了）**：按 `HANDOFF-STATUS.md:799` 记下的教训——静态守卫不能用「插入重复声明」做负向对照（Kotlin 编译会先拦），要造**能编译的违规形状**。做法是临时删掉紧急卡那行 `tone = StatusTone.Danger`（可编译），过滤跑 `--tests HealthHubVitalsPanelTest` ⇒ **7 条里正好 1 条 FAIL、就是「紧急卡是 danger-soft 瓦片」那条**（`TEST-com.ashkb.app.ui.HealthHubVitalsPanelTest.xml` tests=7 failures=1 errors=0），其余 6 条仍 pass ⇒ 守卫确实钉住了目标形状、且没有过宽误报。随后恢复该行（`NEGATIVE-CONTROL-TEMP` 标记已核为零命中）。

**门禁**：`E:\ASHKB\ui2-hub-gate3.log` → **BUILD SUCCESSFUL in 1m 56s**（42 tasks: 16 executed）。单测 **987 条 / 115 文件全绿**（`failures=0 errors=0 skipped=0`；980 → 987 的增量就是新增的 7 条）；detekt **0**；lint **0 error**（184 = 176 Warning + 8 Information）；`verifySpecSync` 通过。（首次落地后未加守卫那轮为 `E:\ASHKB\ui2-hub-gate1.log`：3m 46s，单测 980 / 114；加守卫后改布局前为 `E:\ASHKB\ui2-hub-gate2.log`：1m 43s，单测 987 / 115。）

**仍未做**：这两个缺口的**真机观感**需维护者本人过目（设备侧链路断，本轮未装机）；当时未推送、未发版；**这批改动随 v1.2.10 一并发布**。release APK 当时为 **5,212,848 B @ 2026-10-18 17:50:49**、SHA-256 `32A844FA018BA4713A58F525A7C75E0E99DADD0BD123404FC765CEF93DE980DF`（`E:\ASHKB\ui2-hub-apk1.log`，1m 47s）；**其后 §06 ④⑤ 那批又重建过一次，当前盘上 APK 以该批记录的 5,213,288 B / `4F0FC93B…` 为准**。

### 三、修复 2026-10-18 真机间歇启动崩溃（`TodayViewModel` 属性声明顺序）

**症状**：release 包冷启动偶发闪退，首页顶部浮出「上次异常」遮罩：

```
java.lang.NullPointerException: Attempt to invoke virtual method
'java.lang.Class java.lang.Object.getClass()' on a null object reference
	at W1.I.u(Unknown Source:353)
	at e2.a.s(Unknown Source:7)          # BaseContinuationImpl
	at x2.D.run(Unknown Source:112)      # DispatchedTask
	at C2.i.run(Unknown Source:34)       # LimitedDispatcher$Worker
```

**定位**（R8 mapping + `dexdump -d` 双证）：`W1.I` = `TodayViewModel$refreshYesterdayPending$2`，偏移 353 落在 `invokeSuspend` 的 `:255:255` ⇒ 崩溃点是 `_yesterdayPending.value = PendingDoses.unsettledOn(…)`。反汇编确认该帧里 v5 在 `0x6b` 才被换成 `_yesterdayPending`（`iget-object v5, v5, LW1/U;.o:LA2/Z;`），到 `0x161` 的空检查前未被覆写 ⇒ **NPE 接收者就是 `_yesterdayPending` 为 null**。

> ⚠️ **取证溯源（复现须知）**：上面引用的 `:255:255` 来自**修复前**那份 `mapping.txt`，而 mapping 是构建产物、不入 git——它已被 14:58 含修复的构建**覆盖**，现在同一帧映射为 `:266:266`。因此**复现请以崩溃 APK 本体为准**，不要依赖盘上的 mapping：崩溃包副本 `C:\Users\weant\AppData\Local\Temp\ashkb-dex\app.zip`（5,212,848 B，mtime 11:59:43，SHA-256 `0DBEB9D06498E41B2F6F022460E955033228E4872003AB7B06C4E44CBF4550D3`），与修复后的 `app-release.apk`（SHA-256 `F64E90D4768EAFB49EDA6011667C57F8960F2829822BBC825FCE7152B758E388`，14:58:37）**不是同一份**。下面的反汇编结论（`0x006b` 载入字段 `o`、`0x0161` 结果被丢弃的 `getClass()`、`0x0120` 才 `iput-object` 赋值）全部是对这份崩溃 dex 逐指令得出的，不依赖已丢失的旧 mapping。

**根因**：`_yesterdayPending` / `yesterdayPending` 原先声明在 `init { … }` **之后**（`:234`/`:237`）。Kotlin 按声明顺序初始化属性，而 `init` 里的 `viewModelScope.launch { refreshYesterdayPending() }` 在 `Dispatchers.Main.immediate` 上**同步内联**到第一句 `withContext(Dispatchers.IO)` 便派发 IO 协程并返回——构造尚未走到字段声明，IO 线程读到 null。**该顺序从 v1.0.74 起一直如此，不是本批引入**（作者在 `unregisterDateListener` 的 KDoc 里写明了「必须声明在 init 之前」，却漏了 `_yesterdayPending`）。屏关 / Doze 下 IO 派发被推迟，构造窗口被拉长，命中概率上升——这是它「间歇」且只在冷启动出现的原因。

**修法**：把两个字段上移到 `init` 之前（`:66-80`），并补 ⚠️ KDoc 记录该崩溃与规则；行为零变化。

**回归**：新增两个守卫测试共 6 条断言——`app/src/test/java/com/ashkb/app/ui/today/TodayViewModelInitOrderTest.kt`（3 条，逐点钉住 TodayViewModel：两个字段均不在 `init {` 之后；`init` 块与 `refreshYesterdayPending()` 不得引用任何「声明在 init 之后、缩进正好 4 空格」的成员）与 `app/src/test/java/com/ashkb/app/ui/ViewModelInitOrderGuardTest.kt`（3 条，**全仓扫描**：遍历 `app/src/main` 全部 `*ViewModel.kt` 做同一条检查，另具名钉住今天全仓唯一带 `init` 的四个 ViewModel 仍在扫描范围内、`SymptomViewModel._selectedDate` 仍声明在 init 之前）。**全仓核过**：12 个 ViewModel 里只有 4 个有 `init`，逐个查过引用后确认 **`TodayViewModel` 是唯一真受害者**，同类形状无第二处。门禁 `E:\ASHKB\npe-gate2.log` 全绿（单测 **980 / 114 文件**，detekt 0，lint 0 error，`verifySpecSync` 通过）。

**独立对抗性复核（2026-10-18，对着崩溃 APK 的 dex 反汇编，未改任何文件）**：三点全部确认——① **协程同步内联成立**：`W1/U.<init>` 在 pc `0x0036` 调 `launch`（默认 start），而 `_yesterdayPending`（字段 `o`）直到 pc `0x0120` 才 `iput-object`，中间还有约 234 字节构造工作（5 条 `stateIn` 链 + DAO/DB 初始化），IO 线程有整段窗口先跑到 `_yesterdayPending.value =`；② **`getClass()` 形态的接收者已钉死**：崩点是一条**返回值被丢弃**的 `Object.getClass()`（`0x0161`），即 R8 为 `_yesterdayPending.value = …` 生成的接收者空检查，紧随的 `A2/Z.l` 就是内联后的 `StateFlowImpl.setValue → updateState`；`v5` 由 `0x006b` 的 `iget-object …, LW1/U;.o` 载入后到崩点前无任何写入（**唯一未闭合点**：R8 为何选 getClass 而非 `throw NullPointerException(文案)` 形态，不影响结论）；③ **修复充分**：字段在 `launch` 前已赋值，`refreshYesterdayPending()` 只读构造参数与 init 前字段；日期回调在主线程触发，无法与同在主线程的构造器交错 ⇒ 无重入路径。复核者另独立核了 `BackupViewModel.kt:72`、`ExerciseViewModel.kt:74`（`library` 在 `:71`，在 init 之前）、`SymptomViewModel.kt:56`、`DateProvider.kt:56`，确认无同类未修点。

### 四、UI 2.0 批次 B「换形」+ 批次 C「换件」+ 批次 D「换图」+ 批次 E 启动图标底色

**维护者指令（m02212）：「UI 2.0 批次 B–E（换形/换件/换图 + 启动图标底色）……先做这个UI的。」** 无库结构变更，可覆盖安装。**这批改动随 v1.2.10 一并发布**（release APK 已构建并装机做过 §06 双主题验收）。

设计源：`ashkb-ui2-handoff.md`（369 行交接包）与 `ashkb-ui2-clarity.html`（1443 行设计稿）。红线一律遵守：`lintDebug` 0 error、detekt 新问题只改代码不进基线、一次只跑一个 Gradle 构建、`strings.xml` 字节安全、**列表/导航组件禁用 `Modifier.shadow`**（v1.1.6 横带教训）、半透明只允许 Dock 与弹层。

#### 一、批次 B「换形」（圆角 / 字号 / 间距刻度）

- `ui/theme/Shape.kt`：`small 10→8`、`medium 14→12`、`large 18→16`、`extraLarge 28→24`（`extraSmall 6` 不变）⇒ 全 App **卡片圆角 16 / 按钮·输入框·行 12 / 弹层 24**；
- `ui/theme/Dimens.kt`：`dockCorner 20→22`（Dock 外框）；新增 `Spacing.huge = 40.dp`、`Size.iconTile = 42.dp`；
- `ui/theme/Type.kt`：`DataHero 36→40`、`DataLarge 28→30`、`headlineLarge 28→26`（`headlineSmall 24` 不变）；新增 `Overline`（12sp / 16sp / Medium / 字距 0.12sp）——设计稿的 `0.12em` 对中文会散字，故按 CJK 重新推导，**不入 `Typography`**，与 `Data*` 系列同级导出。

#### 二、批次 C「换件」

1. **3.1 卡片描边化**（`ui/components/Cards.kt`）：`SectionCard` 由阴影卡改为 `shapes.large` + `1dp outlineVariant` 描边，底色仍 `surfaceContainerLowest`，**无阴影**；
2. **3.2 导航行图标瓦片**（`ui/components/Navigation.kt`）：42dp 瓦片（`Size.iconTile`）+ `shapes.small` 圆角 + `primaryContainer` 底 + 22dp `primary` 图标；
3. **3.3 顶栏去底色**：`containerColor` / `scrolledContainerColor` 均改 `background`，去掉滚动变色；
4. **3.4 标签页拆分**（`ui/components/PageChrome.kt`）：新增 `SegmentedTabs`（`surfaceVariant` 槽 + 白色滑块）与 `FilterChips`（选中态实心 `primary` + 白字，去渐变）；旧 `TabChips` **已移除**，调用点改为 `ReportScreen` 用 `SegmentedTabs`、`KnowledgeScreen` 用 `FilterChips`；
5. **3.5 状态胶囊状态点**（`ui/components/Status.kt`）：前导矢量图标改为 6dp 圆点（`Size.statusDot`），高度 / 圆角 / 底色 / 文案样式全不变；
6. **3.6 告警横幅注释**：`AlertBanner` KDoc 追加「⚠️ 容器永不透明、永不毛玻璃」，结构零改动；
7. **3.7 Dock**（`ui/AppShell.kt`）：底色已是 92% 冷白 `Glass.surfaceLight`；选中胶囊 `secondaryContainer→primaryContainer`；未选中图标补 `onSurfaceVariant` 着色（原来两态同色，"选中"只剩胶囊底色一处编码）；**未引入 `Modifier.shadow`**，继续用 `drawBehind` 淡描边；
8. **3.8 空状态 / 骨架屏**（`ui/components/Cards.kt`）：`EmptyState` 图标加 56dp `primaryContainer` 圆形托底；`LoadingBlock` 由转圈改为骨架屏（`surfaceVariant` 圆角条 + 透明度呼吸动画），函数签名不变；
9. **3.9 表单字段迁移 —— 本批次最大的一处**：`ui/components/Forms.kt` 新增 `AshkbTextField`（「凹陷填充」形态：常态 `surfaceVariant` 底、聚焦升 `surface` + 1.5dp `primary` 描边、`shapes.medium` 12dp 圆角、label 常驻顶部不浮动、值字号 `bodyMedium` 15sp），并把全仓 **99 处 `OutlinedTextField` 调用点 + 18 处 import 全部换掉**（`ui/today/TodayScreen.kt` 两处全限定调用一并处理）。迁移后 `app/src` 中 `OutlinedTextField` 仅剩 6 处**注释/文档**引用。
   - 与交接包 §3.9 的两处**有意偏离**（已写进组件 KDoc）：圆角取 **12**（交接包写 8，但设计稿 §4.2 圆角刻度表与 §5.9 演示说明两处都写 12，交接包本身要求以设计稿为准）；label 取 **12sp**（交接包写 11.5sp，与设计稿 §4.4 的 label 梯度 15/13/12 及 `Type.kt` 的「12sp 是硬下限」冲突）。

#### 三、批次 D「换图」

1. **TrendChart 规范**（`ui/components/TrendChart.kt`）：主系列 2dp 圆头折线（`StrokeCap.Round` / `StrokeJoin.Round`）；面积渐变 `16%→12%`；**网格由虚线改实线 hairline**（`outlineVariant`，虚线在高密度屏会与圆头数据线混淆）；**阈值线 `warning→danger` 虚线**（设计稿 §5.10 与红线 2 都要求 danger——阈值是"越过去就不正常"的界线，与"提醒注意"的 warning 是两个语义），数值标签移入左侧轴槽；端点改**白环强调**（`surfaceContainerLowest` 外环 + 主题色内芯）；**读数气泡改深色实心**（brand-strong `#084F73` + 白字，深浅两主题同值）；顺带修掉一处 locale 依赖——`tickLabel` / `fmtValue` 改用 `String.format(Locale.US, "%.1f", v)`，避免小数分隔符随系统语言变化。
   - 轴标签**未**降到设计稿允许的 9.5sp 例外：`Type.kt` 的「12sp 是全 App 字号硬下限」与设计稿 §3 的同一句话都禁止再小，故保持 `labelSmall` 12sp。
2. **StatTile 增量三件套**（`ui/components/DataDisplay.kt`）：新增 `delta: String?` 与 `deltaTone: StatusTone`，渲染 label（12sp `labelSmall`）+ 数据（`DataMedium`）+ **增量文字**（`labelSmall`，颜色取 `deltaTone.accent()`）三件套；增量方向着色由调用点按**医学语义**（症状下降标绿=好转，血压升高标红）传 `deltaTone` 决定，组件不猜涨跌。
3. **DoseCard 时间轨**（`ui/today/TodayScreen.kt` 的 `MedCheckCard` 重构）：卡片左侧新增 **52dp 恒宽右对齐时刻列**（`Size.doseRailWidth` + `TimeRail` 13sp Bold tnum）+ **2dp 脊柱线**（`Size.doseSpineWidth`，用 `Row(Modifier.height(IntrinsicSize.Min))` + `fillMaxHeight()`，复用 `AlertBanner` 已有的唯一先例）+ **8dp 状态点**（`Size.doseDot`：已服 `success` / 待服 `primary` / 漏服 `danger`，跳过 `onSurfaceVariant`、部分完成 `warning` 为设计稿未命名状态的显式补充）。PRN 无计划时刻（`slotTime == null`），时刻列回落为「按需」。**v1.2.10 批次 C 的按需「每天只记一次」行为未回归**。
4. **SmallTrendChart 对齐**（`ui/components/SmallTrendChart.kt`）：阈值线 `warning→danger`、面积渐变 `18%→12%`、主线 `1.5dp→2dp`、末点补白环强调。**「横轴由共享窗口决定」的既有约定与其纯函数（`sharedWindow` / `xFraction` / `miniPointsOf`）一字未动**，13 条轴测试原样通过。
5. `StatTile` 的三个调用点补上真实增量文案（运动执行、症状均值「较上月」）。

#### 四、批次 E「换图 · 启动图标底色」

`res/drawable/ic_launcher_background.xml`：旧钢青 `#416476`（设计稿 §2.1 点名的"现行钢青"）退役，换成品牌梯度 `linear-gradient(135deg, #06283A 0%, #084F73 55%, #0B6E9E 100%)`——与设计稿 Hero 同源（brand-ink → brand-strong → brand），保留「水」的家族感，白色前景在浅端仍 ≥5.6:1。用 `aapt:attr` 渐变实现，自适应图标安全区（中央 72dp）与前景脊柱一字未动。

#### 五、§06 双主题验收 —— 发现并修复「页面底色从未被绘制」

设计稿 §7.3 与交接包 §4 红线都要求「**深色主题必须双主题截图核验**」。2026-10-18 按验收要求对五个 L1 页逐页取浅色 + 深色截图（存 `E:\ASHKB\ui2-shots\ui20\{light,dark}\`），**深色一帧当场照出一个批次 A 遗留的真缺陷**：

- **症状**：深色下卡片正确变深，但**每张卡周围都是白边**——页面底色仍是 `#FAFAFA`。
- **根因**：`ui/AppShell.kt` 的 `Scaffold(containerColor = Color.Transparent)`（v1.1.6 为消掉手势区横带而定）之后，页面背景**由窗口背景兜底**；而 `Theme.Ashkb` 的 parent 是 `android:Theme.Material.Light.NoActionBar`，其 `android:windowBackground` = `background_material_light` = **`#FAFAFA`**。`ui/` 下只有 `ReminderFullScreenActivity` / `DisclaimerScreen` / `ScreenTopBar` 三处绘制 `colorScheme.background`，**没有任何 L1 页绘制它**，所以批次 A「换色」把 `backgroundLight/Dark` 改成瓷白 / 深墨**从未真正生效**——浅色下 `#FAFAFA` 与瓷白 `#F3F6F8` 极接近，肉眼看不出来；深色下才暴露。`values-night/themes.xml` 又是「深色主题挂浅色 parent」，只靠 `windowLightStatusBar=false` 打了个单点补丁。
- **修法**（零结构改动，且不碰交接包 §5「明确不改」的 `ui/theme/Theme.kt`）：
  1. 新增 `res/values/colors.xml` 与 `res/values-night/colors.xml`，`ashkb_window_background` = `#FFF3F6F8` / `#FF0C1218`，与 `Color.kt` 的 `backgroundLight` / `backgroundDark` 同值；
  2. 两个 `themes.xml` 都加 `android:windowBackground` → `@color/ashkb_window_background`，并补 `android:windowLightNavigationBar`（三键导航机型在深色下原本会拿到深色图标）；
  3. `values-night/themes.xml` 的 parent 由 `android:Theme.Material.Light.NoActionBar` 改为 `android:Theme.Material.NoActionBar`（深色主题挂深色 parent）。
- **防漂移**：同一组颜色现在有 Kotlin 令牌 + XML 资源两份副本，故新增 `app/src/test/java/com/ashkb/app/ui/theme/WindowBackgroundParityTest.kt`（4 条）断言：浅/深两份 XML 色值与 `Color.kt` 令牌逐字节相等、两个主题都引用同一个 `@color`、深色主题的 parent 不含 `Light`。
- **真机复核**（Xiaomi 2410DPN6CC / Android 16，`adb install -r` 新包后 `cmd uimode night yes`）：深色页面底 `#0D1217`（≈ `backgroundDark`）、浅色 `#F4F6F8`（≈ `backgroundLight`），白边消失；五个 L1 页浅/深各 5 张全部重拍。
- **顺带修正**：浅色页面底由 `#FAFAFA`（Material 默认）变为设计稿要求的冷调瓷白 `#F3F6F8` —— 这是批次 A 本来就想改的值，只是从未生效。

#### 六、门禁

`cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug verifySpecSync`：

- 批次 B–E 首次全绿：**BUILD SUCCESSFUL in 1m 37s**（`E:\ASHKB\ui2-gate1.log`，42 actionable tasks: 18 executed, 24 up-to-date），单测 **970 条 / 111 文件**；
- 深色缺陷修复后重跑：**BUILD SUCCESSFUL in 2m 24s**（`E:\ASHKB\ui2-gate2.log`，42 actionable tasks: 12 executed, 30 up-to-date），单测 **974 条 / 112 文件全绿**（新增的 4 条即 `WindowBackgroundParityTest`）；
- 两轮均：detekt **0 条**、lint **0 error**（184 条全部为 Information/Warning）、`verifySpecSync` 通过。
- 首次门禁新暴露的 `CyclomaticComplexMethod`（`AshkbTextField` 复杂度 19）与 3 条 `MaxLineLength` 已**改代码**修掉，未进基线。

#### 七、⚠️ 未验证清单

- 当时未推送、未发版；**这批改动随 v1.2.10 一并发布**。release APK 已重新构建并覆盖安装用于验收：`app/build/outputs/apk/release/app-release.apk`（5,212,848 B，2026-10-18 11:59:43）；
- 五个 L1 页双主题截图已比对设计稿 §06 并留档，但**结论需维护者本人过目**才能定是否发版；
- 批次 D 图表的动态交互（气泡选中、端点白环在真机高密度屏的观感）只做了静态截图核验，未逐点走查；
- §06 之外的设计稿分节（§5.5–§5.7 等本批未触及的组件）未逐帧比对。

### 五、按需用药常驻首页 + 每天只记一次

**维护者指令（m00936）：「按需用药可否直接永久在主页上显示，但是限制只能每天一次。」** 无库结构变更（不新增列，只新增一条 DAO 查询），可覆盖安装。**当时尚未构建 APK、未 bump 版本号；这批改动随 v1.2.10 一并发布。**

#### 一、缺陷：卡片永远一副「还没记」的样子，点几次就落几行

按需（PRN）药**本来就已经**常驻首页——`MedicationRepository.buildTodayItems` 对每条在用按需药每天都会发一张卡（`slotKey == null`）。真正的问题在两个半边：

| 半边 | 形态 |
| --- | --- |
| 读侧 | `buildTodayItems` 给按需卡**恒传 `log = null`** → `TodayItem.done` 永远为 false → 卡片永远显示「记录使用」按钮、永远没有「已服 HH:mm」，用户看不出自己已经记过 |
| 写侧 | `checkIn` 定位旧行靠 `MedicationLogDao.find(..., slot_key = :slotKey)`，而按需行的 `slot_key` 是 NULL——SQL 里 `NULL = NULL` 不为真 → 守卫永远匹配不到 → **每点一次就插一行**（旧注释把这条写成了「按需用药可多次记录」的设计意图，实际后果是"用户手速能直接改写自己的按需记录数"） |

两侧叠加：点几次落几行，而卡上什么都看不出来，用户自然会再点。这与 v1.1.1（HIGH-1）修掉的**补剂打卡**缺陷是同一个根因（`slot_key = NULL` 判等），当时只修了补剂一侧。

#### 二、处置

| 文件 | 改动 |
| --- | --- |
| `data/db/Daos.kt` | `MedicationLogDao` 新增 `findPrn(medId, date)`：`... AND slot_key IS NULL ORDER BY recorded_at DESC LIMIT 1`——**必须写 `IS NULL`**，`= NULL` 恒不成立；取 `recorded_at` 最新那条，与今日卡展示的那条同源 |
| `data/repo/MedicationRepository.kt` | ① `checkIn` 定位旧行改为 `if (slotKey != null) find(...) else findPrn(...)`——按需药**找到当天那条就更新它**，不再新增行（存量多行不改写，只是从此不再增长）；② `buildTodayItems` 把当天按需记录挂到卡上（取 `recordedAt` 最大者，与写入侧同一条），`item.done` 由此成立 |
| `ui/today/TodayViewModel.kt` | `checkIn` 显式传 `date = todayDate.value`（与 `skip` 的 L6 同口径）——跨零点时按需药记到页面显示的那一天，而不是系统次日；「每天一次」的判定按同一天找 |
| `ui/today/TodayScreen.kt` | 按需卡文案随状态分叉：未记 → `med_prn_note`（不设提醒）；已记 → `med_prn_done_note`（今天已记录，明天可再记一次）。按钮仍由 `!item.done` 控制（记过即撤） |
| `res/values/strings.xml` + `values-en/strings.xml` | 各补一条 `med_prn_done_note`（「今天已记录，明天可再记一次」/「Logged for today — you can log again tomorrow」），插在 `med_prn_note` 之后以保持中英条目顺序一致 |

**口径边界**（刻意不动）：

- 上限是「**每天一次**」，不是「一共一次」——次日是新的一天，照常可再记；
- **不改写存量数据**：旧版本在历史上落下的同日多行原样保留，卡与写入都取最新那条；
- 依从率口径不变：按需记录仍由 `AdherenceCalc.prnCount` 单独报数、整体排除在完成度分母之外（`prnFlag` 不变）；
- 提醒链不变：按需药本就不排提醒（`ScheduleCalc.slotsFor` 对 PRN 返回空）。

#### 三、回归测试

新增 `data/repo/PrnDailyCapTest.kt`（Robolectric + 真库，5 个用例）：

1. 同一天连点三次「记录使用」**只留一行**（并锁 `prn_flag` / `slot_key IS NULL` / `status = done`）；
2. 上限是每天一次——**次日可以再记**，且两条日志主键不同（不会互相覆盖）；
3. 今日卡挂上当天记录后 `done` 成立、仍认得出 `isPrn`、且 `isSettled`（不进待办计数）；
4. 存量同一天多行时，卡与写入**都取 `recorded_at` 最新那条**（不新增第三行）；
5. `find(..., null)` 查不到按需行、`findPrn` 查得到——把 `NULL = NULL` 这个根因钉死在测试里。

#### 四、门禁

`cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug verifySpecSync` → **BUILD SUCCESSFUL in 2m 48s**（`E:\ASHKB\prn-gate1.log`，42 actionable tasks: 12 executed, 30 up-to-date）。

- 单测 **970 条 / 111 文件全绿**（failures=0 errors=0）；
- detekt **0 条**；
- lint **0 error**（184 条全部为 Information/Warning）；
- `verifySpecSync` 通过。

#### 五、⚠️ 未验证清单

- 当时未装机、未构建 APK；**这批改动随 v1.2.10 一并发布**。
- 真机看点：①首页按需卡点一次「记录使用」后变成「已服 HH:mm」且按钮消失，文案变成「今天已记录，明天可再记一次」；②同日再想记只能等到次日（今日页已无入口）；③次日按需卡恢复成可记状态；④药单详情里昨天的旧多行记录仍在，未被改写。

---

### 六、审查第二批 + 第三批 + 裁决项 6、7

**按 `release-tooling/review-2026-10-09-reply.md` §5 的三批排期收口：第二批（内存与列表）、第三批（文案与格式清理）、裁决项 6（零引用枚举标注「预留」）、裁决项 7（写侧产物 → 读侧解析的往返测试）。** 无库结构变更（新增的 `StopReason.POSTPONE` 是枚举项而非列），可覆盖安装。**当时尚未构建 APK、未 bump 版本号；这批改动随 v1.2.10 一并发布。**

#### 一、第二批：内存与列表

| 项 | 处置 |
| --- | --- |
| CRITICAL-2 本地备份体积上限 | `data/backup/BackupEngine.kt:87` 新增 `PICK_LIMIT_BYTES = 64 MiB` 与 `withinPickLimit`；`ui/backup/BackupScreen.kt` 选文件前先 `querySize` 预检，超限即拒并提示；读入走 `readBounded` + `withContext(Dispatchers.IO)`，不再把整份文件读进内存 |
| HIGH-3 敏感状态泄漏 | `ui/backup/BackupViewModel.kt` 成功/失败**两条路径都清** `_pendingRestore`/`_pendingFileName`/密码，并补 `onCleared()` 兜底；`BackupScreen.kt` 离开页面时 `DisposableEffect { onDispose { pickedBytes = null } }` |
| HIGH-5 冷启动 I/O | `CrashLogger` 改 `suspend takeLast()` + `Dispatchers.IO`，`last_nonfatal.txt` 加 32 KiB 上限与保尾截断；`ui/AppShell.kt` 用 `LaunchedEffect` 调用 |
| M5 分享失败无提示 | 新增 `ui/components/Share.kt` 的 `shareOrReport`，失败经 `GlobalMessages.post` 提示；`ReportExportPage.kt` 与 `BackupScreen.kt` 两处接入 |
| M6 预填「只跑一次」 | `ui/me/MedEditScreen.kt` 用 `rememberSaveable(editId)` 标记，转屏不再覆盖已填的 19 个字段 |
| M7 底部弹层不可滚动 | `BackupScreen.kt` 的 `ModalBottomSheet` 加 `verticalScroll`，尾部选项可达 |
| M8 90 天历史非惰性 | 新增 `domain/MedHistory.kt`（窗口 90 天、上限 60 行、`isTruncated`），`MedsScreen.kt` 按 `SupplementHistory` 先例**截断**而非虚拟化 |
| §5-HIGH-4 档案导出字段 | `BackupRepository.kt` 导出补齐 7 个字段（含 `spine_mobility`）；导入侧对缺失键保留既有值 |
| §5-MEDIUM-6 药品 id 复用 | 导入按 `name_key` 查既有药品并复用 id，不再每次新建 |
| §6.9 `fromKey` 区分 null / 无法识别 | `Entities.kt` 为 `MedFrequency` 补 `fromKeyOrNull`/`labelResOrNull`，`EmergencyScene` 补 `fromKeyOrNull`；新增 `data/entity/EnumFromKeyTest.kt` 锁死语义 |

#### 二、第三批：文案与格式清理

| 项 | 处置 |
| --- | --- |
| HIGH-2 隐式 Locale | 全库统一 `Locale.US`（约 20 个文件、50+ 处，含 6 个原本的锁定点）；`values/strings.xml` 与 `strings_ui.xml` 的 `%f` 改 `%s`；新增 `i18n/FormatLocaleGuardTest.kt` 静态守卫 |
| M1 周期天数下界 | `domain/ScheduleCalc.kt:26-27` 增 `MIN_CYCLE_DAYS = 1` / `MAX_CYCLE_DAYS = 999` 与 `clampCycleDays`；提交侧与**导入侧**（`BackupRepository.kt`）都钳制，输入框亮红字 |
| L2 `DndWindow` 解析崩溃 | `domain/DndWindow.kt` 加 `runCatching { LocalTime.parse(...) }.getOrNull() ?: return false` |
| L6 `skip()` 与 `checkIn` 对称 | `MedicationRepository.skip(...)` 补 `date: LocalDate = LocalDate.now()` 形参与跨午夜 KDoc |
| L8 `Ids.new` 随机尾过短 | `data/db/AppDatabase.kt` 随机尾由 3 位扩到 8 位（36³≈4.7 万 → 36⁸≈2.8 万亿） |
| §6.4 reaction 统一 | 写侧默认值改用 `Reaction.NONE.name`（原为字面量 `"none"`），`fromKey` 大小写不敏感 |
| §6.6 `vaccine_live_pending` | `SymptomCards.kt` 接入 `DerivedAlerts.VACCINE_LIVE_PENDING` 文案与疫苗图标 |
| §5-MEDIUM-5 `csvToJson` 转义 | 新增 `domain/ProfileLists.kt` 统一 `JSONArray` 编解码（转义正确），`ProfileEditScreen.kt` 改为委托它 |
| §6.2 文档补一句 | 已由 `HANDOFF.md:450/:459` 覆盖（「从 v4 起的所有升级路径都有自动化覆盖」），本批无 .md 改动 |

#### 三、裁决项 6、7

- **裁决项 6**：`CheckStatus` / `FeedbackChange` 零引用枚举保留，并在 `Entities.kt` 注明「当前零引用（预留）」。
- **裁决项 7**：新增 `test/domain/WriteReadRoundTripTest.kt`，覆盖写侧产物 → 读侧解析（`take_times` / `times` / `allergies` / `lifestyle` / `comorbidities`）的往返一致性。

#### 四、§6.7：`postpone` 映射（本批最后一处代码缺陷）

**缺陷**：`reason` 一列按 `Entities.kt` 注释只应存 `StopReason` 的小写名，而 `MedicationRepository.postponeInjection` 直接写字面量 `"postpone"`——该 key 不在枚举里，`fromKey` 会静默兜底成 `OTHER`，把「顺延」读成「其他」。

**处置**（`key` 属数据格式，历史行仍是 `"postpone"`，故**不改历史行**，只补枚举项 + 靠 `fromKey` 兼底）：

| 文件 | 改动 |
| --- | --- |
| `data/entity/Entities.kt` | `StopReason` 补 `POSTPONE(..., hidden = true)` 成员（口径同 `MedFrequency.Q8H` 的 `hidden`：枚举项保留、但不可选），并新增 `pickable(): List<StopReason> = entries.filter { !it.hidden }` |
| `data/repo/MedicationRepository.kt:618` | `reason = "postpone"` → `reason = StopReason.POSTPONE.name.lowercase()`（落库值逐字不变，无需迁移） |
| `ui/me/MedsScreen.kt:314` | 停药弹层单选列表由 `StopReason.entries` 改为 `StopReason.pickable()`——否则「顺延」会作为停药原因出现在患者面前 |
| `res/values/strings.xml` + `values-en/strings.xml` | 各补一条 `enum_stop_reason_postpone`（「顺延」/「Postponed」），插在 `enum_stop_reason_other` 之后以保持中英条目顺序一致 |

**回归测试**：`domain/StopWarningTest.kt` 新增 `postpone key resolves to its own member and stays out of the picker`（`fromKey("postpone") == POSTPONE`、`hidden` 为真、不在 `pickable()` 里、`pickable().size == entries.size - 1`、原有 `OTHER` 兜底语义不变）；`data/repo/PostponeInjectionSlotTest.kt` 顺延用例补断言 `reason` 落在枚举词汇表内。

#### 五、门禁

`cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug verifySpecSync` → **BUILD SUCCESSFUL in 4m 1s**（`E:\ASHKB\v1210-gate1.log`，42 actionable tasks: 27 executed, 15 up-to-date）。

- 单测 **965 条 / 110 文件全绿**（failures=0 errors=0）；
- detekt **0 条**——同时修掉了 09:28 之后未过门禁那批引入的 `MedEditScreen.kt:256 ReturnCount`（7 个 `return` 超上限 6），改法是把校验链收成表达式体 `stepOneBlocked(): Boolean`，**未进基线**；
- lint **0 error**（184 条全部为 Information/Warning）；
- `verifySpecSync` 通过（版本号、schema、两份文档版本字面量一致）。

#### 六、⚠️ 未验证清单

- 当时未装机、未构建 APK（按维护者指示「做完先别发」）；**这批改动随 v1.2.10 一并发布**。
- 真机看点：①停药弹层里**没有**「顺延」这一项；②顺延注射后台账 `reason` 存的是 `postpone`；③备份选超过 64 MiB 的文件会被挡下并给提示；④档案导出/导入往返后 7 个新字段与药品 id 保持正确。

---

### 七、裁决项 3：口服不再提供「每两周」

**UI 层禁止「口服 + 每两周」。** 无库结构变更，可覆盖安装。**维护者指示（m02842）：「你先做3，做完先别发」——本节已入代码与测试，当时尚未构建 APK；这批改动随 v1.2.10 一并发布。**

#### 一、缺陷：一个「选了等于没选、还选错量级」的组合

排程侧的真实行为写在 `domain/ScheduleCalc.kt:113-115`：

```kotlin
isCycleGatedBy(freq, route) = CUSTOM || MONTHLY || (Q2W && route == "injection")
```

**Q2W 只在注射时按周期出卡；口服 Q2W 走的是「每日」。** 同时 `ui/me/MedEditSections.kt` 的
`cycleAnchorVisible` 对口服 Q2W 也不给周期入口（`:93 MedFrequency.Q2W -> route == "injection"`）。

于是「口服 + 每两周」这个组合：**UI 上没有任何地方能填周期天数与锚点日期，排程侧却天天出卡**。
量级是错的——一个标着「每两周」的口服药，14 天吃 **14 剂**而不是 7 剂
（口服允许一天多个时刻，见 `MedScheduleSection` 的 `single = route != "oral"`）。
用户以为自己在隔周服药，实际每天都在吃。

#### 二、为什么是「UI 禁止」而不是「补周期入口」

审查答复 §4 给了三个选项：A. UI 层禁止；B. 给它补周期入口并按周期出卡；C. 保持现状但把口径写进 KDoc。

**取 A**，理由写在 `routeVisible` 的 KDoc 里：B 要改 `ScheduleCalc` 的既有语义，而那条语义被
`app/src/test/java/com/ashkb/app/domain/ScheduleCalcCycleTest.kt`「口服 每两周 仍按每日出卡」钉成预期行为，
改它等于同时改动「存量药单怎么排程」，风险高于收益。A 消除认知错位即可。

#### 三、改动清单

| 文件 | 改动 |
|---|---|
| `ui/me/MedEditSections.kt` | 新增 `internal fun routeVisible(frequency, route): Boolean` —— 口服下 Q2W 不可选；频次 chips 的过滤加上它 |
| `ui/me/MedEditSections.kt` | `MedScheduleSection` 加 `routeError` 形参 + 红字提示；`MedRouteDoseSection` 加 `routeError`，切途径时清零 |
| `ui/me/MedEditScreen.kt` | 加 `routeFrequencyError` 状态位；`onPrimary()` 在 step 1 拦 `!routeVisible(...)` 并亮错误 |
| `res/values/strings.xml` + `values-en/strings.xml` | 新增 `med_route_frequency_error`（中英同序，紧跟 `med_mtx_frequency_error`） |
| `domain/ScheduleCalc.kt` | **只加 KDoc**，明确本判定刻意不动、配套处置在 UI 层 |
| `domain/ScheduleCalcCycleTest.kt` | **只加注释**，说明本用例仍必须绿——若被改红说明动错了层 |

#### 四、两条必须一起存在的防线

**① chips 过滤**（`routeVisible`）——让「每两周」在口服下不再出现。

**② 提交拦截**（`onPrimary`）——**因为 ① 挡不住一条路径**：先把途径选成注射、选好 Q2W，
再切回口服，此时 `frequency.value` 仍然是 Q2W。只做 ① 的话，「禁止」只是没画出来而已，照样存得进库。

配套的是**逃生口**：过滤条件里保留 `|| f == frequency.value`。存量药单里可能已经有「口服 + Q2W」
（旧版本允许选），若只按 `routeVisible` 过滤，编辑它时频次区会**一片空白**——用户看不出它现在是什么，
一保存还可能被别的选项顶掉。这与 `hidden`（每 8 小时）的既有逃生口是同一个道理。

#### 五、回归测试

新增 `app/src/test/java/com/ashkb/app/ui/me/MedRouteFrequencyGuardTest.kt`（**10 条**）：

- 纯函数断言（直接调 `routeVisible`）：口服不给 Q2W / 注射仍给 / **其余频次两种途径下都不受影响**
  （防止顺手扩大打击面）/ v1.2.4 特意放开给口服的 CUSTOM 与 MONTHLY **不得被一起收回去** /
  Q8H 的可见性归 `hidden` 管、本判定不碰它 / 未知途径串按「不提供」处理；
- 接线守卫（源码文本扫描，理由与 `ui/today/TodaySupplementCardWiringTest.kt` 相同——
  本模块没有 `ui-test-junit4` 依赖，起不了 `createComposeRule`）：chips 确实过了 `routeVisible` /
  逃生口确实在 / `onPrimary` 确实拦了提交且亮了可见错误 / 改途径或改频次确实清零错误位。

---

### 八、版本、门禁与发布

`versionCode 122` / `versionName 1.2.10`。`ASHKB_DB_VERSION` 仍 **19**（本版**无库结构变更**，
可直接覆盖安装，无迁移、无数据改写）。

**门禁**（`E:\ASHKB\v1210-release-gate1.log`，沙箱外跑，Gradle 8.7 + JDK 21）
`cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug verifySpecSync` →
**BUILD SUCCESSFUL in 2m 54s**（42 tasks: 18 executed, 24 up-to-date）。
结果口径一律读 XML 而非 HTML 的 mtime：单测 **116 文件 / 993 条 / failures=0 / errors=0 / skipped=0**；
`app/build/reports/detekt/detekt.xml` issues **0**（该文件本轮为 UP-TO-DATE，仍是 2026-10-18 21:57 的空报告）；
`app/build/reports/lint-results-debug.xml` total **184** = **0 Error** + 176 Warning + 8 Information；
`verifySpecSync` 通过（版本号三处断言 + `ASHKB_DB_VERSION` 的 schema json 存在）。

**release APK**（`E:\ASHKB\v1210-release-apk1.log`，`assembleRelease` → 1m 2s）
`ashkb-1.2.10-release.apk` **5,213,292 B**；`aapt dump badging` = `versionCode='122' versionName='1.2.10'`；
`apksigner verify --print-certs` = `CN=ASHKB, OU=Personal, O=weante, L=Shenzhen, ST=Guangdong, C=CN`，
证书 SHA-256 `38ca80a61760208e1f0c9d81c2caf5c7c90da0e3bd759150ccdf641ec9012d7d`（**未回退 debug 签名**）；
`Get-FileHash -Algorithm SHA256` = `109909E04EE16320B7976E1AFC19D840FD10CD9BD040BDC54B2C18E8F1170186`
（仓库根同名副本与 `app/build/outputs/apk/release/app-release.apk` 逐字节一致）。

**已发布**：GitHub Release `v1.2.10`（release id **`416558911`**，**Latest**，非预发布），
资产 `ashkb-1.2.10-release.apk`（**5,213,292 B**，sha256 `109909e04ee16320b7976e1afc19d840fd10cd9bd040bdc54b2c18e8f1170186`，
与本地 `Get-FileHash` 逐字节一致），`target_commitish` = `45b0435`。
附注标签 `v1.2.10`（tag 对象 `0649fb2`）指向 `45b0435c617cd946a8eb1cb7e64ec129ee04ba41`
（已核对远端 `refs/tags/v1.2.10^{}` = 本地 commit）。`origin/main` 已到 `45b0435`
（`f68350b..45b0435`；本次推送走代理 `--http1.1`，直连 github.com 超时）。

> **就地重做（2026-10-21，维护者裁决 m14246）**：发布后真机验收发现本版带出一个 UI 回归
> （报表 BASDAI 标题截断，见「### 〇」）。**不 bump 版本号**，改后重建 APK
> **5,213,292 B @ 2026-10-21 23:37:17**、sha256 `9C03C5184B8E540ABB98B66A3408D29D91730583DAC613B1FA7D9E28AE61FF89`
> （门禁 `E:\ASHKB\ui2-fix-basdai-gate1.log`，3m 18s，单测 993/116 全绿、detekt 0、lint 0 Error），
> 覆盖 Release 资产与 `v1.2.10` 附注标签（指向新的修复提交）。**版本号不变，内容以本条为准。**

⚠️ **标签记账踩坑**：`gh release create ... --target <sha>` 建的是**轻量标签**（远端 `refs/tags/v1.2.10`
直接指向 commit `45b0435`），而历史版本（`v1.2.8` / `v1.2.9`）都是**附注标签**（远端多一条
`refs/tags/vX^{}`）。已本地 `git tag -a` 补建并 `push --force refs/tags/v1.2.10` 覆盖，
现远端同时有 `refs/tags/v1.2.10` = `0649fb2`（tag 对象）与 `refs/tags/v1.2.10^{}` = `45b0435`（commit），
与 v1.2.8/v1.2.9 的记账形态一致。**下次发版：先 `git tag -a` 再 `git push origin <tag>`，不要依赖
`gh release create --target` 建标签。**

---

## [v1.2.9] — 2026-10-10

**两件事：①审查裁决项 2（「已结算」口径三处打架）统一；②首页补剂卡——补剂提醒/打卡从二级页搬到今日页。** 无库结构变更（枚举与状态都存字符串），可覆盖安装。

维护者裁决（m01794）：「A」（裁决项 1）；维护者裁决（m01814）：「A」（裁决项 2）；维护者反馈（m02219）：「设置了补剂用药提示时间，但是在首页总是看不到，需要到营养与骨健康中打卡 / 之前的方案只是提供了提醒时刻」。

---

### 裁决项 1：对乙酰氨基酚（泰诺林/扑热息痛）从 NSAID 改为 `ANALGESIC`（解热镇痛药）

审查答复 §4 裁决项 1 = A。

#### 一、为什么改

对乙酰氨基酚是**中枢**作用解热镇痛药，**无抗炎活性**、无 NSAID 的胃肠/血小板风险——把它归入 NSAID 在药理学上是错的。此前两份独立医学报告与第三方代码审查（旧账 P-08/09/10）三方同此结论。

错分类的**真实后果**（相互作用检查器的假阳性）：

- 「塞来昔布 + 泰诺林」这种「1 支真 NSAID + 1 支非抗炎镇痛药」的组合会误触发 `nsaid` 家族条目；
- itx-009（多药叠加，抗炎药 ≥2 种才报）的抗炎药计数会把泰诺林多算一支；
- itx-014（长期/高危 NSAID 使用）会把泰诺林也算进去。

#### 二、改动清单

| 文件 | 改动 |
|---|---|
| `data/entity/Entities.kt` | `MedClass` 新增 `ANALGESIC`（`R.string.enum_med_class_analgesic`），置于 NSAID 之后 |
| `res/values/strings.xml` / `values-en/strings.xml` | 新增 `enum_med_class_analgesic` =「解热镇痛药」/ "Analgesic (acetaminophen)" |
| `domain/DrugKeyCatalog.kt:85`（原行号） | `acetaminophen` 条目 `MedClass.NSAID` → `MedClass.ANALGESIC`（附裁决理由注释） |
| `domain/DrugInteractionKeys.kt` | `nsaid` 家族与 `nsaid_longterm` 名单摘除 `acetaminophen`（各附注释）；`DrugKeyCatalog.kt:102` 的【类别】条目不动 |
| `MedicationInteractionChainTest.kt` | 新增 2 条回归：`对乙酰氨基酚不再算作 NSAID`（单用泰诺林不命中 itx-004/009/011/013/014；塞来昔布+泰诺林不触发 itx-009/014）、`泰诺林的别名都解析到 acetaminophen 键`（5 个别名全落 acetaminophen 且不落 nsaid） |

影响面核对：单药不触发任何规则（泰诺林没有专属 itx 条目），急救卡「不可骤停」标注只看 `EmergencyMeds` 的四类白名单、不受影响；手工录入「泰诺林」的相互作用提示从「误报 nsaid 家族条目」变为「不误报」。

⚠️ **存量数据**：药单以枚举 name 字符串存库，升级后已保存的泰诺林**仍是旧分类 `NSAID`**（不会崩，但仍是旧类）——需要手动改一次分类。选择不动库、不做自动迁移，是因为「哪一条是泰诺林」只能靠名称匹配猜，猜错会改坏用户的药单。

---

### 裁决项 2：「已结算」只有一份定义

审查答复 §4 裁决项 2 = A（HIGH-1 + M10 + §6.3）。

#### 一、缺陷：同一条状态，四处各算各的

`medication_logs.status` 是三态 `done` / `partial` / `skipped`，项目自 v1.0.77 起就定了「**三者都算已结算**」，唯一来源是：

```
domain/AdherenceCalc.kt:56  val SETTLED_STATUSES: Set<String> = setOf(DONE, PARTIAL, SKIPPED)
```

但代码里三处各自重算了一遍，口径互相打架：

| 位置 | 改前认哪些 | 后果 |
|---|---|---|
| `MedicationRepository.settledSlotRefs` | done + partial + skipped（对） | 补记卡、漏服补发正确 |
| `MedicationRepository.doneSlotRefs`（4 个重排调用点用） | **只认 done** | 重排把 partial 当没交代（M10） |
| `reminder/ReminderReceiver.kt:71-75` | **只认 done \|\| skipped** | 到点不认为已结算（HIGH-1） |
| `ui/today/TodayScreen.kt` 的 `isMissed` + missed 分支 | **无 partial** | 今日页把 partial 显示成红色「漏服」（§6.3） |

叠加起来是一条完整的用户可见缺陷链：**用户记「部分完成」→ 首页显示红色「漏服」+ 漏服处理指引 → Hero 仍把这一剂算进「待办 N」→ 重排把这剂当没交代重建 → 到点后 +30/+60 一路升级到 `MAX_ESCALATION` 全屏锁屏轰炸。** 同一剂药，卡片说「漏服」、补记卡说「已结算」、提醒链说「没交代」——三个结论。

#### 二、为什么选「统一」而不是「给 partial 单独定口径」

不选「把 partial 从已结算里摘出去」：partial 是用户**已经表过态**的状态（「吃了一部分」），依从率、补记卡、历史流三处早就按已结算处理且行为正确；改它会推翻三处正确实现去迁就两处错误的。真正的缺陷是**代码里有四份判据**，不是判据选错了。所以修法是让所有点都引用同一份定义，并把「同义的第二个函数」删掉——留着 `doneSlotRefs` 就是给口径分叉留后门。

#### 三、改动清单

| 文件 | 改动 |
|---|---|
| `reminder/ReminderReceiver.kt:71-80` | 内联 `(it.status == DONE \|\| it.status == SKIPPED)` → `it.status in AdherenceCalc.SETTLED_STATUSES`；KDoc 补「partial 也是已结算，漏它会让用户记了部分完成仍被一路升级到全屏锁屏」 |
| `data/repo/MedicationRepository.kt` | **删掉 `suspend fun doneSlotRefs(date)`**，只留 `settledSlotRefs(date)`（KDoc：保留两个近义函数就是给口径分叉留后门）。`data class TodayItem` 新增 `val partial: Boolean get() = log?.status == AdherenceCalc.PARTIAL` 与 `val isSettled: Boolean get() = done \|\| partial \|\| skipped`（后者是 `SETTLED_STATUSES` 的「按槽位」视图，抽出来让「进不进待办」「算不算漏服」只写一次） |
| `reminder/ReminderScheduler.kt` | 形参 `doneSlotRefs` → `settledSlotRefs`（现签名 `fun rescheduleAll(context: Context, meds: List<Medication>, settledSlotRefs: Set<String>, now: LocalDateTime = LocalDateTime.now())`）；`if (slotRef(med.id, slot.key) in settledSlotRefs) continue`。**刻意不给默认值**（v1.0.44 N1 教训：给 `emptySet()` 默认值会让开机广播漏传） |
| 4 个重排调用点 | `AshkbApplication.kt:93`、`reminder/BootReceiver.kt:47`（局部变量 `doneRefs`→`settledRefs`）、`ui/today/TodayViewModel.kt:205`、`ui/me/MeViewModel.kt:71`——全部由 `doneSlotRefs(` 改 `settledSlotRefs(`（位置传参，改名安全） |
| `ui/today/TodayScreen.kt:181` | `pendingCount = items.count { !it.isSettled && !it.isPrn }`（partial 不再计入待办） |
| `ui/today/TodayScreen.kt` | `medStatusOf` 在 `item.skipped ->` 之后、`missed ->` 之前插入 `item.partial -> MedStatus(chip = R.string.med_status_partial_short, tone = StatusTone.Warning, icon = Icons.Rounded.HourglassBottom, detail = R.string.med_partial_detail + …)`，`actionable = false`；`isMissed` 首行改 `if (item.isPrn || item.isSettled) return false`；新增 `skipReasonText(item)` 把原先抄了两遍的原因解析收成一处 |
| `res/values/strings.xml` / `values-en/strings.xml` | 紧随 `med_history_status_skipped` 之后**同序**新增 `med_status_partial_short`（部分 / "Partial"）、`med_partial_detail`（已记为部分完成，不再提醒 / "Recorded as partially taken — no more reminders"）——同序是为过 `EnglishStringsParityTest` |

#### 四、detekt 复杂度重构（连带）

本批在各加一个分支后触发 4 条 detekt，按铁律**改代码、不进基线**：

- `ReminderScheduler.kt:77` `rescheduleAll` CyclomaticComplexMethod complexity 24 + NestedBlockDepth；
- `TodayScreen.kt:730` `medStatusOf` complexity 16（阈值 15）；
- `TodayScreen.kt:792` `isMissed` ComplexCondition 4（阈值 4）。

修法：`rescheduleAll` 瘦身为三行调用 `scheduleFirstReminders(…)` / `rescheduleTodayEscalations(…)` / `rescheduleCrossMidnightEscalations(…)`，每个再拆出「单 med / 单槽位」函数并改用 `forEach { … }` + `return`（detekt 的 `NestedBlockDepth` 阈值是 3，三层循环 + 循环体本身就是 4 层）；`TodayScreen` 侧靠上面新增的 `TodayItem.isSettled` 与 `skipReasonText` 降复杂度。同时清掉 `config/detekt/baseline.xml` 里两条**签名已过期**的 `rescheduleAll` 条目（还引用着已改名的 `doneSlotRefs`）。

#### 五、回归测试

`app/src/test/java/com/ashkb/app/reminder/ReminderSchedulerTest.kt` 新增 `` `今日已结算的槽位不再重建升级重查——partial 与 skipped 同理` ``：对 `DONE`/`PARTIAL`/`SKIPPED` 三态各跑一遍，先断言未结算时升级闹钟**确实存在**（让「不存在」有判据），再断言结算后 `escAt(1/2, pastBase)` 均不存在、且未来 7 天首次提醒数不变（`assertEquals(7, times.size)`，证明结算只影响今日升级重查、不误伤正常排程）。

---

### 首页补剂卡

#### 一、缺陷：设了提醒时刻，首页却什么都看不到

维护者原话（m02219）：「设置了补剂用药提示时间，但是在首页总是看不到，需要到营养与骨健康中打卡 / 之前的方案只是提供了提醒时刻」。

改动前补剂只有两个出口：**到点弹一条通知**，以及「健康 → 营养与骨健康」里的档案卡。今日页（用户每天真正打开的那一屏）整屏一个字都不提补剂。于是「我设了提醒时刻」和「首页什么也没有」并存，用户无从确认提醒到底生效没有，打卡还得先进二级页。

#### 二、改动清单

| 文件 | 改动 |
|---|---|
| `ui/today/TodayViewModel.kt` | 新增 `val supplements: StateFlow<List<Supplement>>`（`SupplementDao.observeActive()`）与 `val supplementLogsToday: StateFlow<List<SupplementLog>>`（`todayDate.flatMapLatest { supplementLogDao.observeByDate(it) }`）；新增 `checkInSupplement(sup, status)` 与 `undoSupplementCheckIn(sup)`，写入路径与 `WellnessViewModel` **逐字一致**（`supKey = sup.id`、`takenAt` 仅在 DONE 时落），写完调 `SupplementReminderScheduler.cancelAllFuture` + 重排；`private suspend fun rescheduleSupplementReminders()` 整段在 IO 线程（`rescheduleAll` 是「补剂 × 7 天 × 时刻」量级的 AlarmManager binder 调用） |
| `ui/today/TodayScreen.kt` | 新增 `TodaySupplementCard(vm, onOpenWellness)`（`SectionCard` + 每人一行）、`TodaySupplementRow(name, dose, times, status, onCheckIn, onSkip, onUndo)`、`supplementSubtitle(dose, times)`；`TodayScreen` 新增形参 `onOpenWellness: () -> Unit = {}` |
| `ui/AppShell.kt` | `TodayScreen(…)` 传入 `onOpenWellness = { nav.navigate(Wellness) }` |
| `res/values/strings.xml` / `values-en/strings.xml` | 新增 `today_supplement_section`（今日补剂 / "Today's supplements"）、`today_supplement_count`（%1$d 种）、`today_supplement_manage`（管理 / Manage）、`today_supplement_check_in`（已服 / Taken）、`today_supplement_skip`（跳过 / Skip）、`today_supplement_undo`（撤销 / Undo） |
| `app/src/test/java/com/ashkb/app/ui/today/TodaySupplementCardWiringTest.kt` | **新增 5 条接线守卫**（见下） |

#### 三、几个刻意的取舍

- **数据直读 DAO，不复用根级 `WellnessViewModel`。** 今日页与营养页是两个独立可进入的界面，今日页不该因为「营养页没被创建过」而拿不到数据。重复订阅同一条 Room `Flow` 的成本由 `InvalidationTracker` 摊薄，不新增查询。
- **不改导航结构**，只在今日页补一张卡。改造面最小，也与既有的「流下沉到卡片自收」约定一致。
- **状态口径不另写一套**：今日状态判据 = `SupplementLogStatus.loggedToday`，文案/色调 = 它的 `labelRes`/`tone`。营养页与首页必须逐字一致，否则「首页说已服、营养页说跳过」这类漂移迟早出现（`SupplementLogStatus` 的类注释就是为这个而写）。
- **时刻展示用 `SupplementReminderScheduler.parseTimes`**（JSON 口径，与排程同一份解析）而不是自己 `split(',')`。营养页的 `mergedTimeline` 用的是 CSV 口径——**同库两套解析**是审查 CRITICAL-1 的同源问题，本批不动它，但首页这张卡从一开始就不引入第三套。
- **没有在用补剂时整卡不渲染**（`return`）。营养页的空态是「这里可以记补剂」的引导；首页是每日打卡主场，对不吃补剂的人挂一张永远空的引导卡，是往每天的必经之路上塞噪音。
- **时刻没设时显示「不提醒」而不是留空**，让「到底设没设」一眼可辨。

#### 四、为什么补一条「源码文本扫描」测试

这个缺陷的本质是「**功能存在，但首页没有任何入口**」——不是逻辑算错。逻辑错会有别的测试红；入口缺失不会：`TodayViewModel` 一条不动、`SupplementReminderScheduler` 九条全绿，用户照样在首页看不到补剂。所以必须守住接线本身。

本模块**没有** `androidx.compose.ui:ui-test-junit4` 依赖（测试依赖只有 junit / json / robolectric / room-testing），起不了 `createComposeRule`；同款做法的先例是 `ui/wellness/SupplementSkipWiringTest.kt`（其类注释给了完全相同的理由）。断言刻意不锁实现细节（不查函数名、行号、具体控件类型），只守四件事：①今日页确实登记了这张卡；②卡上有打卡/跳过/撤销三个入口；③写入的是**补剂**（`SupplementLog`）不是药品，且打卡后重排补剂提醒；④复用营养页的状态口径、并展示提醒时刻。

---

### 版本

`versionCode 121` / `versionName 1.2.9`。提交前门禁见 HANDOFF-STATUS.md 批次 A2 节。

**已发布**：GitHub Release `v1.2.9`（release id `410782041`，**Latest**，非预发布），资产 `ashkb-1.2.9-release.apk`（5224936 B，sha256 `413f82b80afd095b70f46710e28c19e62bc2a90bafa3b7ac0e62f33ba298ce57`，与本地 `Get-FileHash` 逐字节一致）。附注标签 `v1.2.9` 指向 `c0ee3b1`（已核对远端 `refs/tags/v1.2.9^{}` = 本地 commit）。

### 顺带：`verifySpecSync` 不再校验单测条数

条数是**构建产物**（`app/build/test-results/` 被 `.gitignore` 忽略，`gradle clean` 即消失），抄进人写文档只会造出必然腐烂的副本——历史上 `README` 同页曾并存 114 / 205 两个矛盾数，也长期停在 264 而别处已到 339。该检查整段删除，`verifySpecSync` 从 3 条降为 2 条（①`README.md` 与 `HANDOFF-STATUS.md` 的版本号必须与 `app/build.gradle.kts` 一致；②`ASHKB_DB_VERSION` 必须有对应 schema json），副产品是不再依赖构建产物、可脱离构建独立运行。文档里的条数一律改为「实际条数以 CI 为准」。

---

## [v1.2.8] — 2026-10-09

**UI 2.0 批次 A：整份换色——从「暖纸底 + 钢青 + 大地色」换成「冷调瓷白 + 单一临床蓝」。** 无库结构变更，可覆盖安装。

这一版是设计稿「**澄序 CLARITY · ASHKB UI 2.0**」（维护者提供，基于 v1.2.7 出具）四批里的**第一批：只换颜色**，目的是先看到一个可装机的最小对比包，再决定后面三批。批次划分来自交接包本身：①换色 ②换形 ③换件 ④换图。

维护者诉求（m01085）：「@ashkb-ui2-clarity.html @ashkb-ui2-handoff.md 如果我想按这个UI设计稿修改APP的UI，你有什么建议吗」

**范围纪律**（照交接包 §5「明确不改动的文件」）：**不动**屏幕结构、组件 API、`domain/`、`data/`、任何 ViewModel、导航图。全版只改 3 个文件。

**已发布**：GitHub Release `v1.2.8`（release id `408053469`，**Latest**，非预发布），资产 `ashkb-1.2.8-release.apk`（5220504 B，sha256 `ece175f8cf4a3602cc10bad7a8867d944e45727cb4b15db5e6c49819e0064399`，与本地 `Get-FileHash` 逐字节一致）。附注标签 `v1.2.8` 指向 `e4320d8`（已核对远端 `refs/tags/v1.2.8^{}` = 本地 commit）。

### 一、`ui/theme/Color.kt`：48 个角色 × 浅/深两套，逐条照设计稿换值

| 角色 | 浅色（旧 → 新） | 深色（旧 → 新） |
|---|---|---|
| `primary` | `#416476` 钢青 → `#0B6E9E` 品牌蓝 | `#A7CDE2` → `#7BC8EE` |
| `primaryContainer` | `#C2E9FF` → `#C7E4F5` | `#294C5D` → `#124F6E` |
| `secondaryContainer` | `#EFE0C8` 米黄 → `#DCEEF7`（选中胶囊底） | `#514531` → `#1B4558` |
| `tertiary` | `#785641` 棕 → `#5A6B78` 冷灰 | `#E4BDA6` → `#9DADBA` |
| `background` | `#FFF8F4` 暖米 → `#F3F6F8` 冷瓷白 | `#18120E` 暖黑 → `#0C1218` |
| `surface` | `#FFF8F4` → `#FFFFFF` | `#18120E` → `#151D26`（比底亮约 6%） |
| `outlineVariant` | `#D1C4BC` 暖线 → `#E2E8ED` 冷发线 | `#51433B` → `#27333F` |
| `success` / `warning` / `danger` | `#506644` / `#755A03` / `#A92138` → `#157A52` / `#96610A` / `#C0283C` | `#B6D0A9` / `#E4C36F` / `#FFADAF` → `#7CC9A5` / `#E5B760` / `#F2A0A9` |

（表里只是差异最大的几行，**48 个角色全部**按设计稿 §1.1 / §1.2 的表逐条改过；`outline`、`inverseSurface`、`scrim`、五档 `surfaceContainer*`、`surfaceDim/Bright/Tint` 同样换值。）

`ui/theme/Tone.kt` 与 `ui/theme/Semantics.kt` **零改动**：六态语义（正常 / 注意 / 警告 / 危险 / 成功 / 中性）与 `ClinicalColors` 结构不变，只换了它们引用的色值 —— 所以「发热 / 漏服 / 相互作用 / 黑框警告 / 级联删除确认」这些安全语义的**判定与文案一个字没动**。

### 二、`object Glass`：暖调半透明 → 冷调

| 成员 | 旧值 | 新值 | 说明 |
|---|---|---|---|
| `surfaceLight` | `0x85FFF8F4`（52% 暖白） | `0xEAFFFFFF`（92% 冷白） | 页面底换成冷瓷白后，暖白玻璃压上去会发黄 |
| `surfaceDark` | `0x85151210`（52% 暖深） | `0xF0151D26`（94% 深底） | 同上 |
| `borderLight` | `0xBFFFFFFF`（75% 白高光） | `0xFFE2E8ED`（冷发线） | **语义变了**：不再是"玻璃边缘高光"，而是与卡片同款的发线 |
| `borderDark` / 两道 `highlight*` | — | 不变 | 深色下 18% 白边框本来就够淡，顶部高光属于光照模拟，与色温无关 |

### 三、一处必修的对比度回归（不在设计稿清单里，是核对时发现的）

`ReminderFullScreenActivity.kt` 强提醒全屏页的「已服」按钮把文字写死成 `Color.White`，压在 `colorScheme.error` 上。旧配色浅色 `error` 是深红，白字没问题；**新配色的深色 `error` 是高明度红 `#F2A0A9`，白字只有 2.02:1**（AA 要求 4.5:1，等于锁屏上最关键的那个按钮几乎读不清）。改用 `colorScheme.onError`：深色 `#4A0010` = **7.99:1**，浅色下 `onError` 就是白字（5.82:1）。同时删掉因此不再使用的 `Color` 导入。

### 四、校验（可复跑，只读）

`E:\ASHKB\verify-palette-contrast.ps1` 从 `Color.kt` 里解析全部色值再与设计稿的表逐条比对、并按 WCAG 公式复算每一组前景/背景：

- **48 个角色 × 浅/深两套 = 与设计稿逐条一致**（0 缺失 / 0 不符 / 0 多余）；
- **18 组文本对全部 ≥ AA**：最低 **4.85:1**（浅色 `onSurfaceVariant` / `surfaceVariant`），深色最低 6.67:1；浅色 `onPrimary`/`primary` = 5.62:1，深色 `onBackground`/`background` = 16.07:1；
- `object Glass` 的 8 个成员逐一命中设计稿值。

### 五、本版**没有**做的事（避免误读）

- **形**没换：圆角仍是 `small 10 / medium 14 / large 18 / extraLarge 28`（设计稿要 8 / 12 / 16 / 24），`dockCorner` 仍是 20（设计稿要 22），数据字号上限仍是 36sp（设计稿要 40sp）。
- **件**没换：卡片仍是"表面色阶 + 无边框"，没有加 1dp `outlineVariant` 发线；`NavRow` 没有 42dp 图标瓦片；`TabChips` 仍是品牌渐变的胶囊页签（设计稿要拆成 `SegmentedTabs` + 实心 `FilterChips`）；表单仍是 `OutlinedTextField`（设计稿要凹陷填充，那涉及全仓约 100 个调用点，会单独成批）。
- **图**没换：`TodayScreen` 的用药卡仍是旧结构，没有改设计稿的 `DoseCard` 时间轨。
- **启动图标**没换：`res/drawable/ic_launcher_background.xml` 的底色仍是旧钢青 `#416476`（图标资源不在批次 A 的范围里）。

### 六、门禁与真机验证

- `cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug` → **BUILD SUCCESSFUL**（3m14s）；单测 **874 条 / 100 个文件全绿**（本版不改任何逻辑，条数与 v1.2.7 相同），**detekt 干净、lint 0 error**。
- 中途被 detekt 拦下过一次：`ReminderFullScreenActivity.kt` 那处改动最初的写法超出了 `MaxLineLength`，拆行后通过 —— **本版没有向 detekt 基线添加任何条目**。
- 装机对比：`adb install -r` 覆盖安装到 Xiaomi 15 Pro（Android 16 / API 36 / 1440×3200），**数据未丢**；浅色 / 深色各截一张 Today 页（对比图与逐项核对见 `HANDOFF-STATUS.md` 的「批次 A」一节）。

## [v1.2.7] — 2026-10-09

**批次 14：清扫 OPEN-RISK 六项（R3–R8）——把「改法早就写好了、但一直没动」的六处失效一次性收口。** 无库结构变更，可覆盖安装。

范围为 `NEXT-SESSION.md` 的 R1–R8 高危表（逐条在 v1.2.6 / versionCode 118 的代码上用只读审计核实过）。
**R1 已在 v1.2.2 修复**（紧急卡剂量独占整行、胶囊只与药名同行）；**R2「停药后的历史幽灵行」经维护者裁决「不动历史行、保持现状」不做**
（清理 `date < today` 的行等于删用户的历史数据，现有防护已保证不再新增）。本版实际落地 **R3 / R4 / R5 / R6 / R7 / R8**。

**已发布**：GitHub Release `v1.2.7`（release id `407916739`，Latest），资产 `ashkb-1.2.7-release.apk`（5220504 B，sha256 `e09e6990…`，与本地 `Get-FileHash` 逐字节一致）。附注标签 `v1.2.7` 指向 `d8f371b`（已核对远端 `refs/tags/v1.2.7^{}` = 本地 commit）。

### 一、R3 周报「下次复诊日」恒为 null

`ReportRepository.periodicReport` 用 `checkupRecordDao.between(f, t)` 找下次复诊，而 `between` 过滤的是 **`date` 列（就诊日）**——
「就诊日已经过去、`next_date` 在将来」的记录全部落在窗口外，那栏于是**永远是空的**（不是偶发，是恒空）。

新增 `CheckupRecordDao.upcomingByNextDate(from, to)`：`next_date IS NOT NULL AND next_date != ''` + `BETWEEN` + 按 `next_date` 升序，
`periodicReport` 改调它。消费方 `ReportScreen` 本来就只在非空时显示这一行，无需改动。

### 二、R4 WebDAV 轮换可能删到备份目录之外

`WebDavClient.rotate()` 把 PROPFIND 回显的文件名**直接拼进** `open("ashkb/backup/$name", "DELETE")`，
原先只校验 `startsWith("ashkb-backup-") && endsWith(".ashkb")`——一个形如 `ashkb-backup-%2e%2e%2f…` 的名字
（服务端会解码 `%2f`）就能让 DELETE 落到目录之外。**远端目录列表是外部输入**。

新增 `WebDavClient.isSafeBackupName()`（`Regex("ashkb-backup-[0-9A-Za-z._-]+\.ashkb")` **全匹配**），
`parseBackupFileNames` 与删除循环**都**过这道闸——与 `domain/AttachmentPath.kt` 早就用上的段白名单同源。
守卫测试把 `ashkb-backup-.ashkb`、`ashkb-backup-x.ashkb.bak`、`notes-ashkb-backup-x.ashkb`、裸 `../../x` 一并拒绝。

### 三、R5 取消恢复也会留下备份携带的 vault key

`adoptIfAbsent` 原先在 `decryptAndSelfCheck` 里执行——那是**用户点「确认恢复」之前**的 verify 阶段，
于是「看一眼备份就返回」也会把备份携带的 vault key 采纳进本机，**取消恢复不回滚**。

现在移到 `restore()` 内部，带两条顺序硬约束：
**① 必须在用户确认之后**（verify 只是看一眼）；**② 必须在 pre-restore 快照之前**——
快照走 `VaultCipher.encryptV3(vaultKeyOrThrow(), …)`，换机恢复时本机此刻还没有密钥。
（`vaultKeyOrThrow() = vaultKeys.getOrCreate()`，**缺密钥会自建**，故不存在「没密钥导致快照失败」。）

同版顺带：`BackupViewModel` 的兜底错误文案不再把原始异常文本（会带 `java.io.FileNotFoundException: /data/user/0/…`）直接糊到提示条，
改为 `vm_err_unknown` + `vm_err_unknown_detail`（原文只作为排查附注），zh / en 两侧同序新增。

### 四、R6 全局提示在无订阅者期间被静默丢弃

`GlobalMessages` 原为 `MutableSharedFlow(replay = 0, extraBufferCapacity = 8, DROP_OLDEST)` + `tryEmit`——
**没有订阅者时投递直接消失**（受 `AppShell` 组合时序影响）。改为
`Channel<String>(capacity = 8, onBufferOverflow = DROP_OLDEST)` + `receiveAsFlow()`（`post` = `trySend`），
订阅之前投递的消息会等订阅者来取。唯一订阅者 `AppShell` 的 `.collect` 不用改。

### 五、R7 级联删除附件的顺序反了（本批唯一不可恢复的失败模式）

旧顺序：**先**逐条 `attachmentRepo.delete()`（**先删磁盘字节**，再删行 / 标墓碑，各自独立提交），**再**开事务删化验 / 影像 / 记录。
两步之间崩溃 → **文件已经没了、附件行还在**：用户点开就失败，而且**没有任何入口能把它清掉**（级联那一次已经失败，
记录还在，但附件已经烂了）。

现在：事务内 `deleteRowsForCascade`（只动行，按 `remotePath != null && isSyncEnabled()` 决定墓碑还是物理删）
+ 化验 / 影像 / 记录**同一个事务**，**提交之后**才 `deleteLocalFiles` 删字节。崩溃只可能停在两种可接受态：
① 事务之前——什么都没变；② 提交后、删字节前——**孤儿字节**（占空间，不影响任何界面）。
单条用户删除路径（`AttachmentRepository.delete`）**刻意保持原样**。

### 六、R8 知识卡详情弹窗自己读系统时钟

`KbDetailDialog` 里 `val overdue = entry.reviewDue < LocalDate.now().toString()`——
跨零点前后，「已过期」小胶囊可能与页面顶部日期**差一天**（原注释里早就写明「不是忘了，是改签名会撞 detekt 基线」）。

本版加 `today: String` 形参，**四个调用方全部传入注入的 `DateProvider` 日期**：
`KnowledgeScreen`（`vm.date`）、`EmergencyScreen`（`vm.date`）、`SymptomScreen`（`vm.today`）、
`ExerciseViewModel.today`（本版新增，该 VM 此前没有公开的「今天」）。`config/detekt/baseline.xml` 里那条
`LongMethod:KbDetailDialog.kt$…` 的**签名字串同步更新**（既存豁免，**未新增豁免条目**）。

### 新守卫（+9 条，共 874 条 / 100 个文件全绿）

`NextCheckupDateQueryTest` 4 条（就诊日已过但 `next_date` 在未来仍要报出 / 多条待复诊取最近一次 / 已错过的不报 / 超出 120 天视野不报）、
`GlobalMessagesTest` 1 条（**先 `post` 再订阅**，旧实现下这条会超时收不到）、
`RecordDeletionCascadeTest` +2 条（同步开启且有远端副本时**留墓碑而不是物理删行** / 附件字节删不掉（非空目录）**不能让级联半途而废**）、
`BackupEngineTest` +2 条（白名单放行与拒绝清单 / PROPFIND 回显里的越界名不进删除名单）。

单测 **874 条 / 100 个文件全绿**；detekt 干净、lint 0 error。

### ⚠️ 真机验证：本批 0 项

构建机 `adb devices -l` / `adb mdns services` **均为空**（无线调试未开或设备不在线），故只做了静态审查与单测验证，**没有装机**。
本批唯一改到的界面是知识卡详情弹窗的「已过期」胶囊，需维护者从知识库 / 紧急卡 / 症状 / 运动四个入口各点开一张知识卡核对；
R7 的真机附件级联删除（行 + 磁盘文件）自 v1.0.86 起一直未验（设备上没有附件）。详见 `HANDOFF-STATUS.md` 的批次 14 一节。

## [v1.2.6] — 2026-10-09

**英文支持第三层：domain 文案层 + 散落 UI 文案 + 种子内容。** 无库结构变更，可覆盖安装。

**已发布**：GitHub Release `v1.2.6`（release id `407329934`，Latest），资产 `ashkb-1.2.6-release.apk`（5219392 B，
sha256 `b3455fe8aa5c15364f53cd35fa86b33a93535d78512775a961617729e510ae94`，与本地 `Get-FileHash` 逐字节一致）。
同批发布 `v1.2.5`（id `407329822`，`ashkb-1.2.5-release.apk` 5084704 B，由提交 `93f41ed` 的 worktree 重建）。

维护者诉求（m00655）：「新增对英文的支持，并增加英文README，简体中文为默认页」。
前两层（v1.2.4 界面字符串、v1.2.5 知识库正文 + 枚举 + 备份层）之后，本版清掉最后三处中文来源。

### 一、domain 文案层 105 条（`values/strings_domain.xml` / `values-en/strings_domain.xml`）

`Labels` / `MissedDose` / `EmergencyLockscreen` / `LifestylePrescription` / `ClinicalThresholds` /
`MorningWarmup` / `CheckupPrep` / `Disclaimer` / `PostureAdvice` / `LabIndicator` 十个文件。

- **API 形态变了**：这些函数现在返回 `@StringRes Int` 而非 `String`，由调用方 `stringResource` / `context.getString` 落地。
  带插值或成组传递的走 `domain/Labels.kt` 的 `data class ResText(@StringRes val res: Int, val args: List<Any> = emptyList())`。
- ⚠️ `MissedDose.Guidance` 字段是 **`headlineRes`**（不是 `headline`）；`MorningWarmup.Sequence` 是 `headline: ResText` + `noteRes`。
- ⚠️ `MissedDose` 资源里**保留字面 `**`**（加粗标记），UI 侧必须继续 `.replace("**", "")`。
- ⚠️ **`Disclaimer` 的 `const val` 全部改成 `val`**——AGP 8 起 `R` 字段不是编译期常量，`const val` 编译不过。
- ⚠️ **匹配键一律不翻译**：`LabIndicator.aliases`（「血沉」「c反应蛋白」）、`QUALIFIERS`、`ReportImport.kt` 的中文解析键、
  `SupplementTiming.kt` 的药名关键词、`DateInput.kt:23` 的正则——它们比对的是**用户导入的原文**，翻译了就再也匹配不上。

### 二、散落 UI 文案 51 条（`values/strings_ui.xml` / `values-en/strings_ui.xml`）

`ReportImport` / `ExerciseEngine` / `SupplementTiming` / `TrendChart` / `SymptomCards` / `TodayScreen` /
`XiaomiCompat` / `MedicationRepository` / `ScheduleCalc` / `CrashLogger` / `NotificationHelper` 等。
`ExerciseEngine.ExerciseCard.hint: String` → `hintParts: List<TextPart>`。
`ScheduleCalc.slotLabel()` 删除，「 · 晨起空腹」改由 `MedicationRepository.buildTodayItems` 拼接。

### 三、种子内容 72 条（`values/strings_seed.xml` / `values-en/strings_seed.xml`）

食谱 30 + 标签 3 + 出处说明 9 + 免责声明 1 + 筛查项 8 + 周期模板 21。

这四条内容会**写进数据库**（`recipes.title` / `checkup_items.name` / `exercise_plans.week_structure`），
所以另开一对文件，与界面文案分开演进。

- `RecipeSeeds.Seed` → `titleRes` / `ingredientsRes` / `stepsRes`；`tagLabelRes(tag): Int?`（未知 tag 返回 `null`，调用方回退原文）。
- `RecipeSources.Source` → `noteRes`；`DISCLAIMER` → `@StringRes`。
  ⚠️ **`citation`（文献题录）不翻译**——翻译后无法按题名检索。
- `ScreeningSeeds.Seed` → `nameRes` / `notesRes`；`pending` 必须**比对所有已知语言**，否则中文用户切英文会被重复种入一份。
- `ExercisePlanTemplates` 拆成 `WeekSpecRes`（模板定义，文案是资源 id）与 `WeekSpec`（落库形态，文案是文本），
  由新增的 `materialize(template, note)` 连接；`toJson` / `parse` / `targetDays` / `pending` 签名与行为一字未改。

### 四、语言感知重种

新增 `data/repo/SeedLocales.kt`（`ALL = [SIMPLIFIED_CHINESE, ENGLISH]`，用 `createConfigurationContext` 取词，
**不改进程 Locale**——项目多处刻意锁 `Locale.US` 防小数点变逗号）。三个仓储在种入后按语言刷新**用户没编辑过的**种子行。

- ⚠️ **判据是内容比对，不是时间戳**——`updated_at` 会被「收藏」这类非内容操作顶掉。
- ⚠️ `checkup_items` **没有 `isSeed` 列**，只能按「名称 + 备注与某一已知语言逐字相同」认定未编辑。

### 五、新守卫（改资源 id 时把多条指向同一资源，编译器不报错，界面只会静默退化）

`i18n/SeedStringsParityTest`（条数 / 顺序 / 英文侧零 CJK）、`LabelsTest`「五个分期 key 指向五条不同资源」、
`AdherenceTest`「三档判定指向三条不同资源」、`DisclaimerTest`「四条要点必须互不相同」、
`RecipeSeedsTest`「30 个资源 id 互不相同」、`ScreeningSeedsTest`「跨语言判重」、
`ExercisePlanTemplatesTest`「标题互不相同 + 周说明合计 18 条」。

### 六、顺带修掉的三处旧文案问题

- 影像 / 化验导入落库时并入备注的 `"医院：$it"` / `"对比：$it"` 改走资源（患者可见）。
- 药单空态「还没有添加药品」→「**当前没有在用药品**」——有**已停用**药品时原措辞不成立。
- 生活方式行的字段与取值连接符改走 `profile_field_value`（中文全角冒号 / 英文半角冒号+空格）——
  原先硬编码一个空格，英文下成了 `Smoking Never`，读起来像一个词。

单测 **865 条 / 98 个文件全绿**；detekt 干净、lint 0 error。

## 补记：v1.1.2 – v1.2.5（此前条目缺失，2026-10-09 补齐）

逐版细节见 `HANDOFF.md` 的「最新版 / 上一版」链与 `release-tooling/release-bodies/`。

| 版本 | versionCode | 一句话 |
|---|---|---|
| v1.1.2 | 110 | 食谱出处编号 `S1`…`S9` → `R1`…`R9`（与知识库证据层级 `S1`–`S4` 撞名） |
| v1.1.3 | 111 | 5 条医学裁决 + 3 个商品名更正；BASDAI 六题未答不出分（J-6） |
| v1.1.4 | — | 极简模式提示答完后不刷新（`answeredTick` 参与 `combine`） |
| v1.1.5 | — | 知识库 12 条来源分级（S1–S4）重定 |
| v1.1.6 | — | iOS 式悬浮 Dock、弹层回归原生 `ModalBottomSheet`、**minSdk 26 → 31** |
| v1.1.7 | — | 知识库审计问题 5/6/7/8 收口 |
| v1.1.8 | — | 知识库审计问题 2：20 条链接补齐第二来源 |
| v1.1.9 | — | 36 条外部链接全部真机可打开（`exc-008` 的 NASS 路径 404 → 换 EULAR 2018） |
| v1.2.0 | 112 | 知识库审计 10/10 全部关闭 |
| v1.2.1 | 113 | `ReportScreen` / `EmergencyScreen` 拆屏，并**还掉一处 detekt 基线豁免** |
| v1.2.2 | 114 | 急救卡「依那西普 25mg · 每周两次（如依那西普，选两个星期）」文案 + 剂量被挤压 |
| v1.2.3 | 115 | 自评列表行高压缩 + 生活方式拆行 + `PageChrome`（标题卡片 / 胶囊页签）+ BASDAI「其余按无记」 |
| v1.2.4 | 116 | 英文支持第一层：`values-en` 1289 条 + `locale_config`（简中默认）+ `README.en.md`；另含提醒频次修正与补剂每日提醒 |
| v1.2.5 | 117 | 英文支持第二层：知识库 48 条正文英文种子 + 语言感知载入闸门 + 19 个枚举 113 条 + 备份层 87 条 |

## v1.1.6 — iOS 式悬浮 Dock、弹层回归原生、minSdk 提到 31

维护者连续截图暴露的问题，逐个改用**像素采样**定位（此前五轮都是"读代码猜"，全错）。

- **Dock**：从全宽贴底改为 iOS 式**圆角悬浮矩形**（左右 16dp 留白、20dp 圆角、1dp 玻璃边框、选中态内缩胶囊）。
- **"横带"真凶**：`Modifier.shadow(elevation = 10dp)` 向下投出的渐变灰带（实测 `y=3110..3140`、采样 `203→234`）。
  前四次分别怀疑过 `NavigationBar` 的 windowInsets / 自带高度 / `Scaffold` 的 contentWindowInsets /
  containerColor —— 全错。改用 `drawBehind` 画极淡轮廓后实测 `250,250,250` 均匀。
  ⚠️ 附带事实：`y=3140..3200` 是**系统手势条**（`navigationBars frame=[0,3140][1440,3200]`），应用改不了。
- **弹层回归原生**：`GlassSheet` 连改四版（52% 玻璃 → 无遮罩 → 全黑 → 透明容器自绘）后确认
  **原生 `ModalBottomSheet` 本来就是对的**，包装现在只做"直接调用、什么都不传"。
- **minSdk 26 → 31**：维护者裁决。代价是 Android 8–11 无法安装 ⚠️。

单测 822 条全绿。

## [v1.1.1] — 2026-10-03

**三份第三方审查报告：逐条核实后修复 13 处（含 3 处我方回归）。** 无库结构变更，可覆盖安装。

**纪律**：**不照抄审查结论**——每条先对照当前代码核实。结果：报告 1 的 **7 条指控全部为真**；报告 2 追加 6 条成立项；**证伪 1 条**。

### ⚠️ 三处是我方引入的回归（如实认下）

| 级别 | 问题 | 来源 |
|---|---|---|
| **CRITICAL** | `KeyValueRow` **把"尾部胶囊被压成 0 宽"重新引入** | **v1.0.95**（为修观感去掉数值列权重时引入）。KDoc 里"trailing 是非权重兄弟 → 按序测量先拿到固有宽度"**那句是错的** |
| **HIGH** | **6–20 MB 附件传得上去、永远取不下来** | **v1.0.86**（WebDAV 读取上限 6 MiB 是唯一读取路径，挡住 8MB MRI 照片） |
| **HIGH** | **恢复备份后报表仍是恢复前的数字** | **v1.0.86**（`loadOnce()` 未在恢复后失效；VM 由返回栈条目持有，返回时仍存活） |

### 13 处修复

① **CRITICAL** 胶囊被压 → 结构改为 `外层 Row[ 主体 Row(weight)[标签, 数值列(weight, Arrangement.End)], 胶囊 ]`：**胶囊成为外层唯一非权重子项 → 固有宽无条件成立**，数值列权重 + 末端对齐**同时**满足"长值折行 + 短值靠右"。
② **HIGH** 补剂打卡幂等守卫恒失效（`NULL = NULL` 不为真）→ **每次点击都插一行**、分母按行虚增 → 改 `slot_key IS :slotKey`；新增 `between()` 取整行、**删除**按行计数的 `countBetweenStatus`；`latestPerDay()` 按「天 × 补剂」取最新。
③ **HIGH** 大附件取不下来 → `get(path, maxBytes)` 参数化 + `ATTACHMENT_RESPONSE_LIMIT = 21 MiB`（备份/回读仍 6 MiB）。
④ **HIGH** 恢复后报表不刷新 → 删 `loadOnce` → `onEnterReport()` 每次重进重查，并让周月报参数级去重一并失效。
⑤ 时间源补 3/4 处：`CheckupViewModel.date` 改 `StateFlow`；`isMissed` 改「槽位所属日 + 计划时刻是否已过」（**删掉第二个日期源反而修好"漏服标记被静默抑制"**）。
⑥ 裸字面量 `"done"` → `AdherenceCalc.DONE`；守卫测试纳入 `WellnessViewModel.kt`。
⑦ 备份校验可被 manifest 键绕过 → 遍历**已过白名单**的 `tables` 键，manifest 只作期望值；缺条目判**不通过**。
⑧ `postponeInjection` 幽灵槽位 → 补清今天起槽位 + 审计行。
⑨ **CRP 阈值线 10× 单位错** → refHigh 与数据点用**同一 unitFactor**。
⑩ 破坏性恢复无重入保护 → `doRestore` 守卫 + `restoreMutex` 串行化。
⑪ 跨午夜螯合提醒静默失效 → `circularGapMinutes` 改**环形距离**（23:50↔00:15 = 25 分钟，旧给 1415）。

### 证伪一条（不照改）

**「BIW 可选两天同一星期几」不成立**——`MedEditScreen.kt:231-234` 已有校验并**直接阻断保存**。另：「运动反馈静默丢弃」**部分成立**（写死昨天 + 静默 return 属实，但唯一调用点的列表来源就是昨天 → 当前不可达）；「PendingIntent 缺 `FLAG_ONE_SHOT`」**不建议照改**（request code 复用，加了有让**下一条提醒按钮失效**的风险）。

### 验证

- 单测 **736 → 768 条全绿**（+32），含**本项目首个驱动真实 ViewModel + 真实 Room 的测试**、**真造 20MB → 加密 → 逐字节读回**、真库真 SQL 的幂等测试
- `detekt` **0 findings**（未动基线，2 条新问题**改代码**修掉）· **`:app:lintDebug` 0 error** · `verifySpecSync` 通过
- release / debug 均 versionCode **103 / 1.1.1**

### 未修（改法已给）

周报「下次复诊日」恒空（窗口写错，**2 行可修**）· 附件级联在事务外销毁字节 · `GlobalMessages` 一次性事件 · `verifyBackup` 半提交 + 原始异常给用户 · 急救卡列表只加载一次 · WebDAV 并发不串行（有意）· 备份文件名只过滤前后缀就做**破坏性 DELETE** · `KbDetailDialog` 第四个时钟（改签名会撞 detekt 基线，代码里已写明"明说的残留"）。**已列入 `NEXT-SESSION.md` 的 OPEN-RISK 一节**。

### 留给维护者的决定

**大字号 + 窄屏（2.0× / 320dp）下药名 + 剂量 + 胶囊三者算术上无法共存**（2.0× 时胶囊占行宽 57%）。可选：(a) 胶囊换行 (b) 缩短文案 (c) 维持现状。**旧版牺牲的是胶囊**（安全标记消失），**新版牺牲的是数值列**。

## 补记：v1.0.91 – v1.1.0（此前条目缺失，2026-10-03 补齐）

> 这 10 个版本的完整发布说明见 GitHub Releases（各 tag 下）与 `release-tooling/release-bodies/`。

| 版本 | 内容 |
|---|---|
| v1.0.91 | `WellnessScreen` 拆分：根级 Flow **10 → 0**、state 10 → 4 |
| v1.0.92 | `MedEditScreen` 拆分：根级**读点 24 → 0**；急救事件卡动作行改 `FlowRow` |
| v1.0.93 | 热修：`KeyValueRow` 短值恢复靠右（v1.0.90 引入的观感回归） |
| v1.0.94 | `KeyValueRow` 数值起点对齐（标签列固定 128dp）——**方向错了，见 v1.0.95** |
| v1.0.95 | `KeyValueRow` 按文本量自适应（让内容自己决定）——**同时引入了 v1.1.1 修的 CRITICAL** |
| v1.0.96 | 急救卡 `trailing` 行豁免标签下限（剂量说明不再 6 行） |
| v1.1.0 | **里程碑**：记录全生命周期 · 补剂跳过 · 四屏拆分 · CI 全绿 · 挤压缺陷体系化（汇总 1.0.x） |
| v1.0.85–90 | BackupScreen 19→3 · 冷启动/IO + WebDAV 上限 · 补剂跳过 + TodayScreen 8→3 · 补剂卡两次回归修复 · 挤压 7 处（含更正 `fill = false` 无效处方） |
## [v1.0.90] — 2026-10-02

**批次 15：布局挤压缺陷 7 处（来自只读审计）+ 一处"我上次只修了一半"的更正。** 无库结构变更，可覆盖安装。

### ⚠️ 最重要的一条：v1.0.82 的修复只对了一半

审计建议"把 `ReportScreen` 里已验证的 `weight(1f, fill = false)` 写法搬进共用组件"。**反编译 Compose foundation-layout 1.7.3 的字节码后确认这个处方是错的**：

- `Row` 先测**非权重**子项，再把剩余分给权重子项
- 权重子项的宽度上限由 `fill` 决定：**`fill = true`** → 约束被收紧成"分给它的那一份"；**`fill = false`** → **约束仍是父级传来的整行宽**（字节码里直接跳到传原始 `mainAxisMax`）

所以 `fill = false` 的正文列**照样能按固有宽度吃满整行**，排在它后面的非权重徽标仍会掉到 0 宽。
**v1.0.82 真正救回徽标的是"把 `Spacer(weight(1f))` 换成固定间距"那一半，`fill = false` 那一半是无效的。** 本次用 **`fill = true`** 实现，并把这条反面教训写进组件 KDoc（避免下一个人照抄无效写法）。

### 7 处修复

| # | 位置 | 修法 |
|---|---|---|
| ① | **`DoseCompletionBlock`（共用组件）**「达标」徽标恒为 0 宽 | 新增 `WeightedTrailingRow`（正文列 `weight(1f)` + 徽标前固定间距）；`ReportScreen` 的**内联重复实现删除**，统一到该组件——**宽度规则现在只有一处**，不会再有"只修一份" |
| ② | 影像卡动作行：4 项需 374dp / 容器 296dp → 末位按钮塌成 **6dp**（归属后必然发生） | `Row` → `FlowRow` |
| ③ | 化验日期分组动作行：308 > 296 | `Row` → `FlowRow` |
| ④ | 知识库 4 胶囊 + `Spacer(weight)`：最坏 335 > 296 | `Row` → `FlowRow`，删 Spacer |
| ⑤ | 药单名称列内 2 胶囊：213 > 206 | `Row` → `FlowRow` |
| ⑥ | `KeyValueRow`（急救）尾部胶囊被压 | 数值列 `weight(1f)` + 删 `Spacer(weight)` + `SpaceBetween` |
| ⑦ | 急救联系人行按钮被压 | 抽出 `ContactRow`，内层动作行 → `FlowRow` + 48dp 保底 |

**②③ 为什么选 `FlowRow` 而不是把胶囊移出**：胶囊是**状态**、按钮是**动作**，拆两行会多占高度并把"已归属"与"改归属"的入口拉开；`FlowRow` 只在真放不下时折行，宽屏观感与原样逐像素一致（本仓库已有 4 处同一成例）。

**⑦ 的因果更正**：电话按钮在外层 Row、编辑/删除在内层列，**不是同层兄弟**。真实机制是外层非权重先测电话按钮（长号码 ≈150–196dp）→ 内层列只剩 ≈22–46dp → 内层按钮被压到 19–28dp / 0–32dp。修法是内层动作行改 `FlowRow`（保底 48dp），**电话按钮保持无权重**（号码是该行最有用的信息，不能为排版让位）。

### 最窄宽度复算（改后）

- ①：容器 296 − 前导「100%」63 − gap 16 − 固定间距 8 = 正文列**精确 163dp**（`fill = true` 钉死），文案折 2 行；徽标「达标」拿固有 **≈46dp**（不再是 0）；320dp 屏：正文 123dp / 徽标 46dp 仍成立
- ②③④⑤⑦：`FlowRow` 每项按**整行宽**测量（不被兄弟挤），**任何一项都不再低于固有宽度**；320dp 屏折行、**永不逐字折行**
- ⑥：「免疫抑制」胶囊 ≈68dp，不再被压成 2.5dp

### 验证

- 单测 **728 条全绿**；`detekt` 0 findings；**`:app:lintDebug` 0 error**；`verifySpecSync` 通过
- release / debug 均 versionCode **95 / 1.0.90**

### 无法静态确认

- 本模块**无 Compose UI 测试依赖**。子代理曾**临时**加 `ui-test-junit4` 写探针测试，但实测 **Robolectric 环境字体度量失真**（`Text("达标")` 量得 1.0dp、35 字中文串量得 17.5dp）→ 宽度断言无意义，**探针与依赖已全部删除还原**（`build.gradle.kts` diff 为空）。故上述宽度结论来自**字节码机制 + 静态推算**，非运行时实测
- 需真机看：① 报表首卡/药单弹层的徽标是否完整 · ②③ 动作行折行后的行高与节奏 · ④ 知识库胶囊折 3 行时的卡片高度 · ⑤「减量中」折行 · ⑦ 长号码下按钮是否 48dp 可点

### 另一个同类风险（本轮未处理，供裁决）

`EmergencyScreen` 事件卡（`DividerList` 内 `Column(weight(1f))` + 尾部 `StatusChip("已转归")`）与联系人行同形；目前余量足够，但列变窄时同一机制可复发。
## [v1.0.89] — 2026-10-02

**补剂卡片：动作挪到名称下一行（维护者反馈：四个按钮把名称挤没了）。** 无库结构变更，可覆盖安装。

### 症状与根因

v1.0.88 修好"按钮被挤成零宽"后，四个按钮横排占约 **280dp**，而屏幕可用内宽约 **296dp**（360dp 屏 − 页面边距 − 卡片内边距）→ **名称只剩约 60dp，被挤没**。

根因与前面几次同类：`DividerList` 的 `itemContent` 是 **`RowScope.(T) -> Unit`**——名称与按钮**都是那个横向 Row 的直接子项**，只能争同一行宽度。

### 修法

把这一行的根改成 **`Column(Modifier.fillMaxWidth())`**（它现在是那个横向 Row 的**唯一子项**，`fillMaxWidth()` 不再与任何兄弟争宽）：

1. **可点内容列**（名称 + 剂量 / 类别·品牌 / 超量警示）——「点整行开详情」的触达区现在**是整行宽度**（比之前的 `weight(1f)` 更大）
2. **动作行**（`FlowRow`，位于名称下方）：未打卡 = `[打卡][跳过][编辑][删除]`；已打卡/已跳过 = `[状态胶囊][撤销打卡][编辑][删除]`

**最窄情况是实算过的**（不是"看着差不多"）：`TextButton` 固有宽 = max(58dp, 文字 + 内边距×2)；未打卡 4×58 + 3×4 = **244dp**；最坏（已打卡）74 + 80.6 + 58 + 58 + 3×4 ≈ **282.6dp** → 360dp 屏放得下（余 ~13dp）；**320dp 机型只有 256dp → `FlowRow` 自动折行，永不截断**（这也是选 `FlowRow` 而非 `Row` 的原因；系统字号 >1.3x 时折成两行属**预期降级**而非溢出）。

### 顺带修掉一处触达区欠账

「编辑」按钮此前只有 `TextButton` 默认高度（约 40dp），**低于 48dp 触达区下限**——本次一并补 `heightIn(min = Size.touchMin)`；状态胶囊改用 `SupplementStatusSlot`（48dp 等高槽 + 居中）→ **四项等高**，折行与否都不会错位。

### 验证

- 单测 **728 条全绿**；`detekt` 基线外 0 新问题；**`:app:lintDebug` 0 error**；`verifySpecSync` 通过
- release / debug 均 versionCode **94 / 1.0.89**

### 无法确认

- 本模块**无 Compose UI 测试依赖** → **真机实际观感（单行是否恰好放下、折行后的行距、视觉居中）只能真机确认**；上面的宽度是 Material3 默认字号下的估算
## [v1.0.88] — 2026-10-02

**热修：补剂卡片上的按钮全部消失（v1.0.87 引入的回归）。** 无库结构变更，可覆盖安装。

### 症状（维护者真机截图）

补剂档案里那一行只剩「名称 / 类别」，**「打卡 / 跳过 / 撤销 / 编辑 / 删除」全部不见了**。

### 根因

`DividerList` 的 `itemContent` 是 **`RowScope.(T) -> Unit`**（`DividerList.kt:27`）。v1.0.87 为了让「点整行打开补剂详情」有足够触达区，给内容 `Column` 加了 **`Modifier.fillMaxWidth()`** → 它**吃掉整行宽度**，后面的兄弟（状态胶囊与那几个按钮）**全被挤成零宽** → 渲染出来就是"什么都没有"。

这是本项目**同一个挤压缺陷的第 3 次出现**：① 报表「补剂依从」的「达标」徽标（说明列未加权 → 徽标被挤）② 化验页提示条（`StatusChip` 高度钉死 28dp）③ 本次。**共同点：在 Row 作用域里让某个子项无限扩张，其它子项没有保底宽度。**

### 修法

`SupplementCardRow` 改为 **`RowScope` 扩展**，内容 `Column` 用 **`Modifier.weight(1f)`** 取代 `fillMaxWidth()`：
- 既保留「点整行开详情」的触达区（`weight(1f)` 仍占满剩余宽度）
- 又给后面的按钮**留下自己的固有宽度**

### 系统排查（同类写法还有没有）

全仓扫描 `Modifier.fillMaxWidth().clickable`：**仅此一处**，已修。19 处 `DividerList` 调用点中无其它同款写法。

### 验证

- 单测 **728 条全绿**；`detekt` 通过；**`:app:lintDebug` 0 error**；`verifySpecSync` 通过
- release / debug 均 versionCode **93 / 1.0.88**
## [v1.0.87] — 2026-10-02

**批次 12 + 13：补剂「跳过」· `TodayScreen` 拆分 · 复诊可发现性 · 化验计数口径（含一个真 bug）。** 无库结构变更，可覆盖安装。

### 批次 12 · A：补剂打卡支持「跳过」

- 卡片未打卡时给**两个动作**：「打卡」与「跳过」（跳过**不弹表单、不填理由**，写 `AdherenceCalc.SKIPPED`）
- **历史流改为同时包含 done 与 skipped**：`SupplementLogDao.observeHistoryFor` 的 `status = 'done'` → `status IN (:statuses)`，过滤值直接引用 `AdherenceCalc.SETTLED_STATUSES`（**不再在 SQL 里抄第二份**）
- 详情胶囊新增 `domain/SupplementLogStatus`（`loggedToday` / `labelRes` / `tone`）作为唯一实现，与药品侧逐字同词；跳过行用新串「跳过记录于 %1$s」（跳过的 `takenAt` 为 null，沿用旧句会把跳过说成服用）
- **撤销**天然覆盖两种状态（原逻辑按 `supId` 过滤、不按状态过滤）
- **依从率与药品完全同口径**：跳过**进分母、不进分子、不算漏服**（`ratePct(done, partial, done+partial+skipped)`，与药品 `doseCompletion` 的 `SKIPPED -> Unit` 一致），**未改任何公式**
- **补剂根本不在漏服通知路径上**（`MissedDoseReminder` 只读计划槽位与用药记录）→「跳过不算漏服」天然成立
- **老数据回归锁三重**：纯算术把旧补剂分支原样跑一遍逐位比对 · 真库 SQL 断言条数/倒序不变 · 未知状态仍不进历史

### 批次 12 · B：`TodayScreen` 拆分（根级 Flow 8 → 3）

- 下移 `alerts` / `symptomRecorded` / `exerciseDone` / `minimalPrompt` / `yesterdayPending` 五条；消除派生值 `yesterdayDate`
- **留根级三条各有硬理由**：`profile`（三处共用 + 派生 `isMinimal`）· **`todayDate`**（Hero 标题 / 漏服判定 / 补记卡必须是**同一个「今天」**——批次 9 刚修过"两处各读系统时钟→跨零点差一天"，绝不允许各 section 各收一份）· `today`（药品列表内容，须由根 `LazyColumn` 亲自发出）
- **实测出的硬边界**：四个弹层 target **下不去**——`LazyListScope.item { }` 只在列表作用域解析得到，而 `remember`/`collectAsStateWithLifecycle` 只在组合上下文可用（标普通扩展报"必须加 @Composable"，标 `@Composable LazyListScope.` 又在 `LazyColumn` 内容 lambda 里报"调用点不是组合上下文"；两条绕法——嵌套 LazyColumn、整列表塞一个 item——都被否掉）。它们是 `remember` 槽位、**不是 Flow**
- 新增静态守卫 `TodayScreenStateScopeTest`（白名单 + 下移反查 + 根级 `mutableStateOf` 恰好 4 个 + 日期流全页只收一次 + 全文件只允许一个 `LazyColumn`）；**它只证明"代码里怎么写的"，不证明"运行时只重组那块"**，且只认 `collectAsStateWithLifecycle` 一种写法（已写进用例注释）

### 批次 13：三处"找得到东西 / 数字说得准"

1. **复诊「项目」行可点** → 跳到「记录」tab 并**按该项目筛选**（此前整行不可点，点「MRI」毫无反应）；筛选时顶部显示可清除的「仅显示：MRI ✕」，筛选状态 `rememberSaveable`
2. **「准备清单」可折叠**：不再把复诊记录卡挤出首屏（此前维护者因此以为"记录不存在"）
3. **「化验 100 条」的真 bug**：该摘要用的查询**上限就是 100**——`Daos.kt` 注释自己写着「库里行数 ≥ 窗口时它**恒等于窗口值（初值 100）**」→ 只要化验 ≥ 100 条就永远显示 100（维护者删掉 4 条后数字不变，正是这个原因）。新增真 `COUNT`（`HealthRepository.observeLabCount()` → `labResultDao.observeCount()`），`AppShell` 改用 `checkupVm.labTotal`

### 另修：一处自相矛盾的文案

`DestructiveAction` 新增 `confirmLabel` 参数（**默认仍是「删除」**，其它调用点行为不变）；复诊项目的停用确认改说「**停用**」——此前标题问「停用该项目？」而按钮写「删除」，用户会以为整条项目连同历史都被删掉。

### 测试与构建

- 单测 **691 → 728 条全绿**；`detekt` 通过（批次 12 过程中报出的 4 条新问题**全部改代码修掉**）；**`:app:lintDebug` 0 error**
- release / debug 均 versionCode **92 / 1.0.87**

### 未做 / 残余

- **本模块无 Compose UI 测试依赖**：`TodayScreen` 拆分与三处可发现性改动的**运行时行为无法用组合测试证明**，替代证据是静态守卫 + 编译证据；真机目视由维护者进行
- 补剂 `partial`（部分完成）**没有写入路径**（卡片只给已服/跳过，与药品一致）——若日后要加，`SupplementLogStatus` 与依从率已就位
- 老数据为**空**时补剂报表仍给 `0`（`ratePct`），而「记录内完成度」对空数据给 `null`——两者是不同指标，已在 `SupplementAdherenceParityTest` 里单列用例写明边界
## [v1.0.86] — 2026-10-02

**批次 11：冷启动/IO 小优化 6 项 + WebDAV 读取上限（D6）。** 无库结构变更，可覆盖安装。

### B 组：冷启动与 IO

- **B1 报表不再"白查库"**：`ReportViewModel` 原在 `init` 里就 `refresh()`，而 `AppShell` **应用启动即 eager 创建它** → 即使从不看报表，冷启动也查一次库。现删 `init`、新增 `loadOnce()`（判据 `overview == null && !busy`，并发双击也不会放两次查询），由报表页 `LaunchedEffect` 触发；**并把该 VM 下沉到报表路由内**
- **B2 AppShell 的 10 个 VM 下沉 6 个**（Today / Symptom / Exercise / Knowledge / Report / Backup）——判据三条全中才动：①只被一个路由使用 ②构造期有真实代价 ③下沉后创建时机仍在路由作用域内、返回栈语义不变。**保留 4 个**（Me / Wellness / Checkup / Emergency）：被多个路由共用（如 HealthHub 读其摘要副标题），下沉会分裂成多份实例；且构造期代价在 B3 之后已归零
- **B3 `DateProvider` 单例：7 份重复 ticker 收敛为 1，并真正修掉深睡坑**：原先各 VM 用协程 `delay` → Android 落 `Handler.postDelayed`，按 **uptimeMillis** 计时、**深睡不计时** → 夜里手机睡着时跨零点不触发，可能早上才补跑。现改为**订阅系统日期变更广播**（`ACTION_DATE_CHANGED` / `TIME_CHANGED` / `TIMEZONE_CHANGED`，API 33+ 带 `RECEIVER_NOT_EXPORTED`）——**系统在跨日那一刻主动送达**，而非"醒来后补偿"；`ON_RESUME` 的 `refreshIfStale()` 保留为第二道防线。**7 个 VM 逐一核对日期语义：全部是「今天」，无「窗口起点」，语义未变**；Today/Symptom 在 `onCleared` 反注册（日期源是进程级单例，否则会持有已销毁的 VM）
- **B4** `MedEditScreen` 的 `DrugKeyCatalog.suggest` 包 `remember`（key 取单一字符串——它已把"用哪个字段查"折进自身，两个输入任一变必然变 key；用字符串而非 Pair，避免每次重组新建 Pair 让 remember 失效）
- **B5** `loadPeriodic` 参数级去重：`loadedPeriodDays`（手上这份数据是哪段）与 `_periodDays`（用户现在选的）分开；同窗口跳过、**参数变了必重载**、**失败不推进缓存**（下次仍重试）；另加慢查询保护（快速连点 7→30 时不让旧窗口数据覆盖新窗口）
- **B6 报告此条不成立**：`AttachmentSheet` 该处**已有 key**（L236 `rows.forEach { a -> key(a.id) { … } }`，注释写明是 v1.0.43 的修复）；报告指的 L231 是空态 `Text`。**未改动**

### F 组：WebDAV 读取大小上限（D6）

- **上限**：二进制响应（GET 单文件）**6 MiB**；XML/文本（PROPFIND 列表）**1 MiB**。依据：DB 备份是"全库导出 + AES-256-GCM 的 JSON 文本"，正常几百 KB；附件实测区间 100 KB–5 MB（另有 20 MB 硬闸门）。6 MiB 覆盖"真实备份 + 真实大附件"并把"远端被换成超大文件"挡在读入内存之前。**说明**：本机无真机 `/data/data` 访问权，体积为**仓库内既有口径的量级估算**，代码注释已如实标注
- **绝不静默截断**：新增 `DavResponseTooLargeException(path, actualBytes, limitBytes)`，实读超限**立刻抛出**；判定完全基于**实读字节数**（不报长度、谎报长度都挡得住）
- **覆盖全部读路径**（`grep readBytes` 已 0 命中）：备份下载 / 附件懒下载 / 上传后回读校验（共用同一收口）· 附件目录列举 · 恢复列表 · 轮换列举——**其中轮换列举原有 `catch(Exception) { emptyList() }` 会把超限吞成"远端一份都没有"**，已改为显式重抛
- 错误文案走 `strings.xml`（无 BOM 断言 + 3 条锚点唯一匹配 + 同一编码写回；CRLF +6 只来自新增行，**LF-only 600 不变**）；附件懒下载返回类型 `Boolean` → `Int?`，UI 可区分"太大"与"云端没有"

### 测试与构建

- 单测 **678 → 691 条全绿**；`detekt` 中途报的 10 条新问题**全部改代码修掉而非进基线**；**`:app:lintDebug` 0 error**
- 新增 `WebDavBoundedReadTest` 8 条 · `DateProviderTest` 5 条
- release / debug 均 versionCode **91 / 1.0.86**

### 未做 / 残余风险

- **`DateProvider.start()` 的广播注册未写 Robolectric 测试**（只测纯 JVM 推进/通知语义）：注册路径需真机验证"跨零点收到 `ACTION_DATE_CHANGED`"，已在注释写明残余风险 + `ON_RESUME` 兜底
- **B5 取舍**：同窗口内数据变了不会自动重载（参数变了才重载）；报表页"刷新"按钮行为未变
- **F 组上限依据是量级估算而非真机实测**；若手上有实际备份体积建议核对一次 6 MiB
## [v1.0.85] — 2026-10-02

**批次 10：`BackupScreen` 拆分（第二批第 1 块）——根级 Flow 19 → 3。** 纯重构，无库结构变更、无行为改动，可覆盖安装。

### 为什么先做这个屏幕

第四轮性能审查报告 P1-6：附件同步期间 `attachSyncStage` / `attachSyncMsg` / `attachBytes` 三条 Flow **每秒发射多次**，而它们在**屏幕根部**收集 → **每个进度 tick 都重组整个 876 行屏幕**（含两个密码输入区）→ **输密码时被进度 tick 打断**。这是报告里**唯一用户可感知**的卡顿。

### 做了什么（唯一改动文件 `ui/backup/BackupScreen.kt`）

按 section 收口，各自在**内部**收集自己需要的 Flow：
`AttachSyncSection`（7 条，★主目标，内部再拆 Toggle / Stats / Actions / Status 四个纯值子块）· `RecoveryCodeSection`（2）· `LocalBackupSection`（0 条 Flow，收的是**逐字输入的密码 state**）· `WebDavSection`（2）· `RestoreSection`（5，含逐字输入的恢复口令 state）· `LedgerSection`（1）· `BusyFooter`（1）· `WebDavSheet`（2）

**根级只留 3 条，各有硬理由**：
- `busy`：8 处共用的**整屏锁**，只在开/停两次翻转，留在根部让"整屏在忙"只有一处真相
- `message`：屏级 Snackbar 通道，一次性事件，必与 busy 翻转同帧
- `davPicked`：跨分区胶水（远程下载完成 → 喂恢复区 + 关远程列表 sheet），天然不属于任何单一 section

### 一条硬证据（顺带验证了报告诊断是否成立）

反汇编本文件编译产物后确认：`SectionCard { … }` 这类**非 inline composable lambda 是 replaceable group（只有 startReplaceGroup/endReplaceGroup），不是 restart group**（`BackupScreenKt$AttachSyncSection$1` 等的 invoke 里没有任何 startRestartGroup/updateScope）。所以 lambda 内的 state 读会算到**最近的外层 restartable 函数**——**改前确实是整个屏幕**，报告的说法成立，本次拆分真修掉了它。改后 7 条 Flow 的读点落在 `AttachSyncSection`（编译器报告确认该函数 `restartable skippable`）。

### 行为等价性怎么保证的（本模块无 compose-ui-test 依赖，故是推理而非断言）

1. **首帧值**：19 条全是 `StateFlow`，刻意沿用**与原来逐字相同的无参重载** `vm.x.collectAsStateWithLifecycle()`（初始值即首帧 `flow.value`），未手写 initialValue；所有 section 在同一次组合中急切组合（普通 `Column + verticalScroll`，非 Lazy）
2. **节点序**：按 20 个区块做「归一化代码行多重集比对 + 逐块顺序比对」，差异只有回调外提与参数改名两类
3. **逻辑等价**：`running = stage != null` 的取反、两个逐字输入 state 的读写点仍只在各自区内
4. **结构等价**：新 section 均 `restartable skippable`，AttachSyncSection 的 3 个动作 lambda 被编译器 remember 化 → tick 时只有 AttachSyncStatus 重组

**明确无法确认的**（不回避）：无 UI 自动化测试 → **渲染等价是推理不是断言**；重组次数未实测（无 Layout Inspector/tracing）；`LaunchedEffect(recoveryReveal)` 移入子 section 后 4 条 effect 的注册顺序变了；`davUrl` 现在 4 处各自 collect（同帧竞态窗口极小，未实测）；`BusyFooter` 现在**无条件**收集 `stage`（读 StateFlow 无副作用，但收集生命周期确实变了）。

### 判断「不该拆」的地方

加密说明卡 / 恢复演练卡 / 档案 JSON 卡（只吃已在根级的 `busy`，拆出去是 0 收益纯搬运；JSON 卡的导入 launcher 在根部注册，搬进去要连 launcher 一起搬）；`LaunchedEffect(Unit) { refreshAttachStats() }` 留在根级（"进页面"事件、不读 state、零重组代价）；`DavBackupPickerSheet` 本就内部自收。

### 测试与构建

- 单测 **678 条全绿**（数量不变——纯重构）；`detekt` 0 findings；**`:app:lintDebug` 0 error**（`BackupScreen.kt` 命中 0 条）
- release / debug 均 versionCode **90 / 1.0.85**
- 文件 876 → 1118 行（+242 来自 section 签名/入参与「为什么」注释；根函数 164 行）——**本批目标是重组范围，不是行数**
## [v1.0.84] — 2026-10-02

**批次 9：Compose 性能第一批（第四轮性能审查报告的前 5 项 ROI）。** 无库结构变更，可覆盖安装。

### ① 修掉一个真实的跨零点错误（正确性，不只是性能）

`TodayScreen.kt:100` 的 `yesterdayDate = remember { LocalDate.now().minusDays(1)… }` **无 key → 永不重算**：跨零点后「昨日待补」指向的是**前天**。v1.0.74 修过 ViewModel 的日期 ticker，Screen 层这行漏了。

- 改用 VM 既有 ticker 驱动的日期流（**没有新起 ticker**——那正是报告 #12 批评的「7 份重复 ticker」），并新增可单测的纯函数 `yesterdayIso(today)`
- **额外加固（超出报告，已采纳）**：VM 的跨零点 ticker 是协程 `delay` → Android 上落 `Handler.postDelayed`，按 **uptimeMillis** 计时、**深睡不计时**——夜里手机睡着（本应用常态）时跨零点不会触发，可能早上才补跑。故加 `refreshDateIfStale()` + `ON_RESUME` 刷新（复用既有写法，非新 ticker）

### ② 消除组合期重复磁盘 IO

`ReminderCheckScreen` 里 `readReminderCheckState(context)` 内部已调过 `ReminderHealth.snapshot(context)`（SharedPreferences + AlarmManager），渲染时**又单独调一次** → 每次组合两次**主线程同步 IO**。改为随状态带回快照、`remember(refreshTick)` 只读一次。

### ③ `SmallTrendChart` 每帧解析日期 + 分配 Path

`ReportScreen` 趋势网格有 10+ 个 mini cell，滚动时每帧 10×(每个点 3 次 `LocalDate.parse` + 2 个 `Path` + 1 个 List)。照搬 `TrendChart` 既有的零分配模式：坐标与 Path 提到 Canvas 外 `remember`，draw 里只剩乘加 + `reset()` 重填。

**视觉等价用「逐点数学对拍」保证**（本模块无 Compose UI 测试依赖）：新函数与**旧的逐帧公式**在同一运算顺序下逐点比对，另加 6 条单测（含脏点跳过、窗口夹边、y 轴朝向、量程退化不产 NaN）。

### ④ 两个小项

- `RecipeView` 加 `@Immutable`：字段逐一核对为不可变类型（编译器报告确认 `RecipeCard` 的参数从 unstable view 变为 stable view）。**收益边界要说清**：因为 Strong Skipping 本就开着，改前改后都可 skip；真实收益是参数变 stable 后**用 `equals` 而非实例相等比较**，于是 Room 重发整个列表时内容未变的卡片能真正 skip
- `ExercisePlansScreen` 的 `expandedIds`：**`mutableStateSetOf` 在 compose-runtime 1.7.3 不存在**（BOM 2024.09.03 锁 1.7.3，该 API 是 1.8 才有，已用 javap 核实）→ 按 fallback 用 `mutableStateMapOf`。**诚实说明**：实际收益是「每次点击不再整份复制 Set」（省分配），**不是**重组范围的改变——不要当成重组优化

### ⑤ 核实结论：审查报告的 ROI 第 1 条（开启 Strong Skipping）**无效**

**Kotlin 2.0.20 的 Compose 编译器已默认开启 Strong Skipping**，无需任何配置：
- 编译器自己的 metrics 记录 `"featureFlags": { "StrongSkipping": true, … }`——**而我们没有配任何 flag**
- 带**不稳定参数**的 composable 已被标 skippable（如 `SmallTrendChart(stable title, unstable points: List<TrendPoint>)`）；非 Strong Skipping 下这不可能
- 旁证：插件里 `enableStrongSkippingMode` 已 `@Deprecated`，而 `ComposeFeatureFlag` 只暴露 `.disabled()`——2.0.20 只能「关」

**因此未加任何 featureFlags 配置**。另外**刻意没做**报告建议的「skippable 计数 CI 门」：metrics 只反映**最后一次**编译，增量编译 81 total / 全量 1210 total（实测差 15 倍），阈值必然抖动——**脆弱门比没有门更糟**。

（`app/build.gradle.kts` 保留了 `composeCompiler { reportsDestination/metricsDestination }` 诊断块，让上述结论可复算；报告写在 build/ 下、不入库。）

### 测试与构建

- 单测 **668 → 678 条全绿**（70 个 suite）；`detekt` 通过；**`:app:lintDebug` 0 error**
- release / debug 均 versionCode **89 / 1.0.84**

### 未做

- 第 3 项**无像素级比对**（本模块无 compose-ui-test 依赖）；保证来自「公式逐点等价 + 绘制顺序不变 + 单测对拍」
- 第 1 项跨零点行为**无 UI 层测试**（只覆盖纯函数）；「日期流变化 → 重组」由 remember key 保证，本环境无法断言
- 审查报告建议的**大文件拆分**（WellnessScreen 1123 行等）留待后续：本项目无 UI 自动化测试，纯重构除了眼睛没有别的验证手段，故**一次一个屏幕、一版一个**
## [v1.0.83] — 2026-10-01

**批次 8 补充：化验页提示条与上方元素贴太紧。** 无库结构变更，可覆盖安装。

- v1.0.82 把 StatusChip 的高度从**固定**改为**下限**后，两行提示不再被裁，但**紧贴上方元素**（维护者真机反馈）
- 给该提示条上方加 **Spacing.xs（4dp）**——这是项目刻度里注释为「chip 间距」的值；**不用 1–2px**：低于视觉阈值会看着像渲染错位而非留白，且 Spacing.xxs（2dp）的注释明确是「仅组件内部：图标与文字之间」
- 单测 **668 条全绿**（数量不变，纯布局）；detekt 0 findings；:app:lintDebug 0 error
## [v1.0.82] — 2026-10-01

**批次 8：界面观感修复（维护者逐张截图反馈）。** 无库结构变更，无口径逻辑改动，可覆盖安装。

### ① 报表「概览」页用药完成度卡太啰嗦

- **删掉重复标题**：卡片头部已有「用药完成度（计划剂量口径 · 近 30 天）」，卡内**又印了一遍同样标题**。给共用组件加 showTitle 参数——报表侧传 false，**药单弹层侧保持显示**（弹层顶部只有「药名 + 剂量」，不交代百分比口径，标题必须由组件自印）
- **删掉「覆盖起点：自 v1.0.77（批次 3b）起…」整行**（含字符串资源）
- **口径说明从 85 字压到 39 字**（**没有整段删除**——删了两个百分比会互相打架）：
  > 计划口径分母 = 已到点的计划剂量（漏记算未记录）；记录口径分母 = 已记录条数

### ② 化验页黄色提示条文字被截断

**根因不是 maxLines 或 padding**，而是共用组件 StatusChip 把高度**钉死在 28dp**，而两行文案需要约 36dp → 第二行被硬约束裁掉（截图里「接比较」被切一半）。
修法：height(Size.chipHeight) → heightIn(min = Size.chipHeight) + 内层加水平/垂直内边距。**单行 chip 高度分毫不变**（28dp 下限托底），多行按内容长高；**其它长文案 chip 的同类潜在截断一并消除**。顺带精简文案。

### ③ 「补剂依从」卡的绿色「达标」标签被挤压

**根因**：该行里中间的说明列**不参与权重分配**，会按内容宽度吃掉整行，右侧徽标只剩被挤压的残宽 → 两字被迫竖排后被裁。
修法：说明列改为 Modifier.weight(1f, fill = false)（按剩余空间收缩），徽标前的 Spacer(weight(1f)) 换成固定间距——**徽标按自身内容宽度优先测量**，窄屏不再被挤没。

### 测试与构建

- 单测 **668 条全绿**（数量不变——本批只改展示）；detekt 0 findings；**:app:lintDebug 0 error**
- release / debug 均 versionCode **87 / 1.0.82**

### 未做

- 三处均为**纯布局/文案**改动，**无 UI 自动化测试**（仓库无 compose-ui-test 依赖）；真机截图复核由维护者进行
- 附带发现（未改，属既存问题）：StatusChip 可点击变体（化验行内高/低值胶囊）单行仍 28dp，低于 48dp 触达区建议；改动会影响化验列表行密度，留待后续裁决
## [v1.0.81] — 2026-10-01

**批次 7：补剂的「最近服用记录」与逐条删除（维护者需求）。** 无库结构变更，可覆盖安装。

### 需求原话与问题本质

> 「在补剂档案 维生素D3 —— 编辑隔壁的删除，提示删除整个补剂，后续都不能打卡，我的需求其实是点击补剂弹出最近服用记录，可以删除具体哪天的服用记录。」

问题不只是缺功能，而是**两个删除的语义没有区分开**：列表行上的删除是**删整个补剂条目**，而用户要的是**删某一天的那条记录**。本版补齐并把两者在文案上彻底分开。

### 做了什么

- **点击补剂条目 → 「补剂详情」弹层**：显示最近服用记录（日期倒序，**最近 90 天、最多 30 条**，超出时提示「仅列出最近 N 条」）；无记录时显示空态
- **记录行右侧删除 → 二次确认 → 只删该条**：「仅删除该日期的这一条服用记录；补剂本身与其它日期的记录不受影响」
- **删整个补剂条目**：确认框现在会**报出将连带删除的记录条数**（「已有的服用记录也会一并删除（共 N 条）」），与 v1.0.80 复诊记录的级联删除同口径；条数未取到前按钮禁用
- **级联范围不限 90 天窗口**：删条目会删掉它**全部**历史记录（有测试专门钉住这点，避免"窗口外残留"）
- 保留 v1.0.80 的「撤销打卡」（针对今天）
- 删除旧文案 
utrition_supplement_delete_note——它写的是「已产生的服用记录仍保留」，与本版实现的**级联删除正好相反**，留着会误导

### 测试与构建

- 单测 **644 → 668 条全绿**（65 → 69 个测试文件）；detekt 0 条；**:app:lintDebug 0 error**；erifySpecSync 门通过
- 新增：SupplementDeletionTest 4（文案变体与负数兜底）· SupplementHistoryTest 5（90 天窗口、30 条截断、空列表仍为空）· SupplementDeletionCascadeTest 8（**删单条只删该条**、删条目级联删全部含窗口外、不越界、报数=实删数）· SupplementHistoryQueryTest 7（空态、倒序、同日按记录时间倒序、窗口边界、sup_id 为空按名称快照兜底）
- release / debug 均 versionCode **86 / 1.0.81**

### 未做

- **UI 层无自动化测试**：本仓库无 compose-ui-test 依赖，弹层渲染与点击只做了代码审查 + 数据层覆盖；**真机肉眼验证由维护者进行**
- 补剂**打卡**仍只有「已服」一态，故不支持"改成跳过"（v1.0.80 已记录该裁决）
## [v1.0.80] — 2026-10-01

**批次 6「所有录入记录都能修改与删除」+ CI 首次变绿（Lint 40 error 修复）。**

⚠️ 无库结构变更。可覆盖安装，数据保留。

### A. 全量记录可改可删（维护者需求）

| 记录类型 | 改 | 删 |
|---|---|---|
| 复诊记录 / **化验** / **影像** / **疫苗** | ✅ 新 | ✅ 新（复诊为**级联**） |
| 症状 / BASDAI / 发作 / 运动打卡 | ✅ | ✅ 新 |
| 紧急联系人 / 紧急事件 / 忌口 / 身体围度 | ✅ 新 | ✅ |
| 复诊项目 | ✅ 新 | ⛔ 仅「停用」（见下） |
| 补剂打卡 | ⛔ 仅「撤销」 | ✅ 新 |
| 药品 / 用药记录 / 补剂档案 / 体征 / 体重 / 画像 / 食谱 / 附件 | ✅ 原有 | ✅ 原有（食谱补了二次确认） |

**级联规则**（删复诊记录时逐类报数，0 条不显示；条数取到前确认按钮禁用）：
「将一并删除：N 条化验结果 / N 条影像记录 / N 个附件（**连磁盘文件一起删除**）」，并统一追加「删除后无法恢复」。

**删除会连带撤销由它触发的警报**（这是本批最容易被忽略的部分）：
- 疫苗 → 重算该接种日的「活疫苗待确认」（当天还有另一针则保留）；改成灭活或「医生同意」也会撤销
- 症状 → 清该日未确认的红旗警报（**已 ack 的保留**——删了等于销毁用户已确认的信息）
- BASDAI → 清该日未确认的高活动度警报 + 重排提醒
- 发作 → 清该发作窗口内、且不被其它发作覆盖的「已第 7 天」警报
- 运动打卡 → 重排运动提醒

**编辑会重算派生数据**：改化验数值/参考范围 → 走 saveLabResult（本地判读优先；表单刻意不回传 bnormal，iAbnormal 只读带回）；改药品用法/时间 → 清今日起计划槽位 + 重排提醒 + 重物化。

### B. 顺手修掉的四个真实缺陷（都是在实现改删时暴露出来的）

1. **改药品时刻后旧闹钟成孤儿**：闹钟 request code 由槽位（含时刻）派生，只用新药单算不出旧时刻的码 → 旧闹钟会继续按旧时刻响。现在先按**改动前**药单取消一次
2. **物化会补出「假计划」**：materializePlannedSlots 现在**不物化药档最后修改日之前的日期**（否则昨天会被按新定义补出一剂 → 假漏服 + 假补发通知）。取舍：宁可少催一次，也不凭空多出一剂
3. **疫苗警报只有「加」没有「撤」**：新增/编辑统一走 efreshVaccineLiveAlert（改成灭活或「医生同意」即撤销）
4. **身体围度同日改一次多一行**：改为同日覆盖

### C. CI 首次变绿（Lint 40 error）

CI 自建立起**从未通过**（此前 HANDOFF 把它当"门"来描述是不准确的）：失败在 :app:lintDebug 的 40 个 error，每次 push 都会因此发一封失败邮件。本版真修（**不冻结 baseline**）：
- **31 处 StringFormatMatches**：字符串把数字声明成 %N 而调用点传 Int/Long → 改为 %N（**逐个核对全部调用点**，避免 %d 收到 String 抛 IllegalFormatConversionException）。唯一偏差：pdf_lab_ref_range 两个参数是 Double，改用 %1$.2f（渲染 参考 3.50–9.00，与同行化验值的格式一致）
- **9 处 MissingPermission**：NotificationHelper 的 
otify 缺显式权限检查——Android 13+ 未授权时**静默失败**，「提醒没响」会被误当成「没到点」。9 个通知点收敛到一个 postNotification(...)，在同一方法体内做规范检查
  - ⚠️ **SDK_INT >= 33 判断是承重的**：API 26–32 上 POST_NOTIFICATIONS 未定义、checkSelfPermission 恒返回 DENIED，**无条件检查会让这三个大版本上的所有提醒静默失效**

### 测试与构建

- 单测 **610 → 644 条全绿**（65 个测试类）；detekt 通过；**:app:lintDebug 0 error**；erifySpecSync 门通过
- 新增测试：RecordDeletionRulesTest 12 · RecordDeletionCascadeTest 19（Robolectric 真库：级联真删到**附件文件**、改化验重判且不覆盖 AI 标记、同日 BASDAI 不变量、警报撤销/保留、围度同日一行）· MedEditDerivedDataTest 3（改时刻后槽位与闹钟都跟着变）
- release / debug 均 versionCode **85 / 1.0.80**

### 本批未做（维护者裁决项）

- **复诊项目不做物理删除**：checkup_records.item_id 弱引用它、历史靠 item_name 快照自持，物理删会让「按项目查记录」出现指向空项目的行；「停用」已是其生命周期终点。要真删需同时决定历史记录的 item_id 如何处置
- **补剂打卡不做「改成跳过」**：打卡 UI 只有「已服」一态，改成 skipped 等于替用户声称「我决定不吃」；撤销回未记录态才是误点的正确语义
## [v1.0.79] — 2026-10-01

**批次 5「工程化与文档一致性」收口 + 历史迁移实证进 CI。无运行时行为变化。**

⚠️ **APK 体积增加约 93 KB**（实测 2,581,526 → 2,674,592 B）：16 个 Room schema JSON 作为 assets 打进包里（未压缩合计 1.34 MB，APK 内压缩后约 90 KB）——见下。可覆盖安装，数据保留。

### A. 历史 Room schema 补录（批次 2 遗留的诚实边界）

- 新增 pp/schemas/…/4.json ~ 16.json（13 个），**每个都是在「该版本号存续期最后一个提交」上真实构建导出**，非逆向编造
- **起点 1/2/3 是永久缺口，不是待办**：根提交就已是 ersion = 4；119 个提交只出现 4–17；本地 bundle、GitHub 远端（最早 tag v1.0.1）、全盘 7 处 AppDatabase.kt 均无 1/2/3。**伪造 schema 会让迁移测试虚假通过，比没有测试更糟**——故记为永久不可覆盖（HANDOFF §9.8b 已改写，避免以后重复尝试）

### B. 迁移实证进 CI

- 新增 MigrationPathProofTest：用真的 MigrationTestHelper 对**起点 4..16 各自** createDatabase(N) → unMigrationsAndValidate(19, …)
- **13 条升级路径 13/13 通过**，含 Room 按 19.json 的结构校验
- 为让它在 **JVM 单测**（而非只能真机跑的 androidTest）里可用，schema 同时挂到 **main assets**——这是 **APK +93 KB** 的原因（实测：未压缩 1.34 MB，压缩后 90 KB，JSON 压缩比约 15×）；维护者选择用体积换 CI 覆盖
- 现在**可测**：起点 4–18 → 19 全覆盖；**不可测**：起点 1/2/3

### C. version catalog（依赖版本单一来源）

- 新增 gradle/libs.versions.toml：根构建脚本 **6/6** 插件、app 构建脚本 **25/25** 依赖全部改走 libs.*，脚本里**硬编码版本号归零**
- 此前 16 个版本号散落在 plugins/dependencies 两处，"哪个库配哪个版本"只存在于人脑里

### 测试与构建

- 单测 **597 → 610 条全绿**（62 个测试类）；detekt 通过；erifySpecSync 门通过
- release / debug 均 versionCode **84 / 1.0.79**

### 本批未做

- 起点 1/2/3 的迁移覆盖（**永久不可能**，原因见 A）
## [v1.0.78] — 2026-10-01

**批次 4 收尾：AI 标记与本地判读「并列展示」+ 表单日期校验落地。**

⚠️ **含数据库结构变更：Room v18 → v19**（lab_results 新增 i_abnormal 列，**加列型迁移，不动既有数据**）。可覆盖安装，数据保留。

### A. i_abnormal：AI 原始标记只读留档，与本地判读并列展示

v1.0.77 已让「本地参考范围判定优先」，但当时**把 AI 的原始标记覆盖掉了**——而维护者批的口径是「本地优先 + **AI 标记并列展示**」。本版补完：

- LabResult 新增 i_abnormal 列（库 v19）；只有 **AI 导入路径**写它，手工录入恒为 NULL
- saveLabResult 的本地判读**只覆盖 bnormal，绝不碰 iAbnormal**；无参考范围时 bnormal 沿用 AI 值兜底
- **旧行不回填**：NULL = 非 AI 导入或 AI 未给标记（合法业务态）；回填会把本地判读伪造成「AI 当初也这么标」
- **界面并列展示**（LabRow，化验列表与详情弹窗共用）：仅当 AI 标记与本地判读**不一致**时显示一行小字「AI 标记：正常；本地参考范围判读：偏高」；一致或缺一侧**整行不渲染**（不占位、无噪声）
- 刻意**不加**的地方及理由：日期分组的「N 项异常」计数（按本地口径统计，正是要的结论）；AI 导入确认页（入库前两者必然相同，该页要展示的就是 AI 原文）；PDF 化验节（刻意「只列异常项」的医生向结论文本，塞入导入链路中间态会引入医生无法解释的概念）；趋势图（只用数值，无标记可并列）

### B. 表单日期校验（7 处自由文本日期输入，改了 5 处零校验的）

- 复诊记录表单：检查日期（必填）/ 下次日期（可选）；疫苗表单：接种日期（必填）/ 加强日期（可选）；药单编辑：注射周期锚点日期（必填）
- 统一走 DateInput.normalizeOrNull：**输入框提示与保存按钮 enabled 共用同一判定**（不会出现「提示说不行、按钮还能点」），非法时红框 + supportingText + 保存置灰 + onClick 二次拦截，落库前规范化为 ISO
- 可选字段**留空合法**（存 NULL）；必填字段留空视为非法
- 未改 EmergencyScreen / TodayScreen 两处：它们本就有 isError + supportingText + nabled，且用严格 ISO 解析，与其提示文案自洽（改成宽松口径只会扩大行为变更面）

### 测试与构建

- 单测 **585 → 597 条全绿**（61 个测试类）；detekt **0 code smells**；erifySpecSync 门通过
- 新增：LabAbnormalPriorityTest 4 条（真 Room + 真仓库：不一致时两列都保留 / 本地判读不覆盖 AI 留档 / 无参考范围沿用 AI 兜底 / 手工录入不产生 AI 标记）、DateFieldRulesTest 6 条、迁移逐列一致 1 条、parser 留档 1 条
- 迁移自证：MigrationCoverageTest（链 1→19 无缺口）+ SchemaDriftTest（实体↔新库建表逐表一致）+ 新增「加列型迁移与 19.json 逐列一致」（按 18.json 建老库 → 跑 18→19 → PRAGMA table_info 与 19.json 声明逐列比对）
- release / debug 均 versionCode **83 / 1.0.78**

### 本批未做

- version catalog（gradle/libs.versions.toml）已写好但**尚未被构建脚本引用**——切换需改 uild.gradle.kts，留待下一版一并验证
- 历史 16 个版本的 schema 补录（方案见 HANDOFF.md §9.8b）
## [v1.0.77] — 2026-10-01

**批次 3b「计划槽位快照」+ 批次 4「医学规则（仅安全默认值方向）」的合并发布。**

⚠️ **含数据库结构变更：Room v17 → v18**（新增 planned_slots 表 + 2 个索引），可覆盖安装，**数据保留**（迁移只建新表，不动既有表）。

### 批次 3b：真正的「用药完成度」与漏服补发

- **新增 planned_slots 表（Room v18）**：把「计划剂量」物化成快照——(date, medId, slotKey) 唯一索引保证幂等；窗口 昨天 .. +7 天，与提醒的 HORIZON_DAYS 一致
  - 物化调用点 4 处：应用启动、开机广播、今日页重排、药单页重排（与 escheduleAll 同一批调用方）
  - 迁移 SQL 与 Room 导出的 18.json **逐字一致**，由新增的 MigrationTableParityTest 守着
- **新增「用药完成度（计划剂量口径）」**：AdherenceCalc.doseCompletion(planned, logs)——分母是**计划剂量**（不再受漏记影响），与 v1.0.76 的「记录内完成度」并列展示；快照覆盖不足时显示「—（暂无计划快照）」，不给百分比与判定
  - 用户明确「跳过」的剂量既不计完成、**也不计漏服**
- **漏服补发汇总提醒**：启动与开机时，若昨天有计划剂量未记录 → 发**一条**汇总通知（点击进应用补记）；**每天最多一条**（按归属日去重落盘）、免打扰时段静默投递、复用既有通道（不新建通道，避免用户重新授权一遍）
- 新增测试：DoseCompletionTest 18 条、MissedDosesTest 11 条、MigrationTableParityTest 1 条

### 批次 4（仅安全默认值方向）：把「读不懂的数据」一律往保守方向落

- **运动引擎 fail-closed**：payload 解析失败**不再退化成空 JSON**（那会让红榜拿到默认 llow，**禁忌动作反被推荐**）；现在按「禁止」处理并给出可见提示
- **矩阵缺失不再默认放行**：红榜缺 grade_matrix → **降级执行**（种子里 15 条运动条目全部带该键，缺失只可能是数据损坏）
- **实现两个此前被静默忽略的颈椎键**（种子在用）：cervical_condition: "always" → 颈椎受累者**一律拦截**（与分期无关）；"amplitude_half" → **至多降级**，且不会把已更保守的判定改宽
- **AI 异常值不再压制本地判读**：saveLabResult 只要**有参考范围**就一律本地判读（原 bnormal == null 才判 → AI 说「正常」就再也不判，真实异常值从趋势图与 PDF 消失）
- **阈值收敛**：4 处散落的 >= 4.0（报告页 / PDF / 症状弹窗 / 症状卡）全部改走 ClinicalThresholds.basdaiHigh()，删除重复常量 BASDAI_THRESHOLD；补 Double 重载以免调用点 	oInt() 静默截断
- **日期边界校验**：新增 domain/DateInput.kt——2026-13-45、2026-02-31、平年 2/29 **一律拒绝**（原实现正则取数后 %02d 直接拼，脏日期可入库）；兼容「日期带时刻」（2026-07-31 14:30）；导入路径改走它

### 测试与构建

- 单测 **540 → 585 条全绿**（59 个测试类）；detekt 通过；erifySpecSync 门通过
- release / debug 均 versionCode **82 / 1.0.77**

### 本批未做（留待 v1.0.78）

- 表单里**非法日期的用户提示文案**（需要新增字符串资源）
- 「AI 标记与本地判定**并列展示**」需要新增一列 i_abnormal（库 v19）——当前只做到「AI 不压制本地」
- 补剂指标是否统一改名仍待维护者口径
## [v1.0.76] — 2026-10-01

**批次 3a「依从率口径」：让指标名副其实——显示分母、零分母不给判定、按需用药移出。**

⚠️ **无数据库结构变更**（仍为 Room v17），可覆盖安装。含 v1.0.44 ~ v1.0.75 全部内容。

依据：维护者 2026-09-29 的口径裁决（PRN 移出依从率单独统计）+ 本人审查报告对「指标虚高」的复核。

### 为什么要改

原「服药依从」**分母是"已记录条数"而不是"计划剂量数"**：完全漏记（一次都没打卡）不会让它下降，
指标只会虚高；零记录时还会给出 0% 或 100% 与「达标」绿标——**没有数据却给结论**。
按需用药（PRN）一天多次打卡是正常行为，混在同一指标里既抬高又稀释。

### 改了什么

- **改名**：「服药依从（N 天）」→「**记录内完成度（N 天）**」（药单弹层 / 报表卡片 / 周月报 / PDF 四处同步）
- **显示分母**：卡片「共 N 条记录 · 部分完成按 0.5 计」；弹层「完成 x · 部分 y · 跳过 z（共 N 条记录）」；周月报「85%（完成 3 · 部分 1 · 跳过 0，共 4 条记录）」；PDF「3 完成 / 1 部分 / 0 跳过（共 4 条记录）」
- **零分母**：显示「**—（暂无记录）**」+「没有已记录的用药打卡，暂无法计算完成度」，**不给百分比、不给进度条、不给达标/需关注标**
  - 领域层表达为 Completion.ratePct: Int?（无记录 = 
ull，不是 0 也不是 100）+ ClinicalThresholds.completionLabel(Int?)（null 入参 → null）
- **PRN 移出**：领域层按记录自带的 prnFlag 排除（过滤规则只此一处），取数侧用 SQL prn_flag 谓词保持同源
  - 按需药本身：「按需用药 · 近 90 天记录 N 次」（不给百分比/判定）；有历史计划打卡另加一行说明
  - 普通药混有按需记录：追加「另有按需用药记录 N 次，不计入完成度」；周月报与 PDF 各单列一行
- 附带一致性：删除确认框「历史依从率会随之变化」→「历史完成度统计会随之变化」

### 测试

- AdherenceTest **10 → 18 条**（新增 13 条中文用例：零分母不给百分比/不给判定/不等于全跳过、PRN 不计入、混合时只统计计划打卡、分母是记录条数而非计划剂量数、未知状态计入分母不计完成、与顺序无关、90/70 边界各降一档等）
- 单测 **532 → 540 条全绿**；detekt 通过（新指标位抽成独立 @Composable，未引入基线外告警）

### 本批未做（留待 3b）

- **计划槽位快照**（Room v18）：有了它才能算出真正的「用药完成度」（分母＝计划剂量数），本批只是把现有口径改名并显式化
- **漏服补发汇总提醒**（重启/开机后对「已过点未记录」的槽位补一条汇总提醒）
- 补剂指标仍叫「补剂依从」（同一套公式，零分母已不给判定）——是否统一改名待维护者口径
## [v1.0.75] — 2026-10-01

**批次 2「测试安全网」：把「迁移是否真的改对了库」变成机器可判，并给 CI 装上四道门。**

⚠️ **无数据库结构变更**（仍为 Room v17），可覆盖安装。含 v1.0.44 ~ v1.0.74 全部内容。

依据：第三份审查报告 P0-4 / P1-12 / P1-16 / S-13 与第四份报告的 CI 规范门建议；维护者已批准「投入半天到一天 + 允许 test-only 依赖」。

### 1. Room schema 导出并入库（P0-4 的核心）

- pp/build.gradle.kts 增加 ksp { arg("room.schemaLocation", …) }——此前 xportSchema = true 但**从未配置位置**，仓库里一个 schema 文件都没有
- 导出 pp/schemas/com.ashkb.app.data.db.AppDatabase/17.json（90 KB）并入库：此后任何实体改动都会在 git 里留下结构 diff
- 迁移清单与版本号收敛为**单一来源**：顶层常量 ASHKB_DB_VERSION + AppDatabase.ALL_MIGRATIONS（此前内联在 ddMigrations(...) 里，测试看不到，也无法校验完整性）

### 2. 迁移安全网（两条机器可判的检查）

- **MigrationCoverageTest（4 条，纯 JVM）**：迁移链 1→17 逐级无缺口、无重复/乱序、当前版本 schema 已导出、schema 内版本号与常量一致
- **`SchemaDriftTest`（Robolectric 单测，进 CI）**：新建库后把**真实建表语句**与导出 schema 逐表比对（28 张表逐字一致，仅抹平 `IF NOT EXISTS` 这类语义等价的书写差异）——「实体改了、迁移没跟上」从「用户升级时才崩」提前到**每次 CI**。另在 androidTest 源集落地首个用例 `RealDatabaseSchemaTest`，用**生产工厂 + 真实库文件**再验一遍
- 诚实边界：历史 16 个版本的 schema 无法凭空重建，故「从旧版本升级」的路径仍需按 git 历史逐版本导出补录（方案见 HANDOFF.md §9）

### 3. CI 四道门 + 静态分析

- **规范一致性门 erifySpecSync**（新增 Gradle 任务）：版本号 / 单测条数在 pp/build.gradle.kts、README.md、HANDOFF.md、HANDOFF-STATUS.md 四处必须一致，库版本必须有对应 schema 文件——把每次发版的人工核对变成机器门
- **schema 漂移门**：CI 里 git diff --exit-code app/schemas，改了实体不提交 schema 直接失败
- **验签门**：CI 打印签名摘要；配置 ASHKB_EXPECTED_CERT_SHA256 后严格比对
- **detekt**：继承官方规则集 + 项目化让步，历史问题全部进基线（config/detekt/baseline.xml），**基线之外的新问题让构建失败**
- **Android Lint** 纳入 CI（错误即失败）
- 配套 elease-tooling/verify-release.ps1：交付前把 APK 的签名证书摘要与 local.properties 里的期望值比对

### 4. 不再静默用 debug 签名（S-13）

- 此前 local.properties 缺 keystore 时，ssembleRelease 会安静产出一个 **debug 签名的「正式包」**：它无法覆盖安装正式版（用户只能卸载重装、丢数据），而交付者不逐字节验签根本发现不了
- 现在产出 release 包时缺签名**直接构建失败**；CI 显式设置 ASHKB_ALLOW_DEBUG_SIGNING=1 放行并打印醒目告警

### 5. 本机构建绕行（环境说明，不入库）

- 本机到官方 Maven 仓库（repo1 / dl.google.com / plugins.gradle.org）连接被重置，改用**用户级** ~/.gradle/init.gradle 指向国内镜像；**项目文件保持官方仓库地址**（可移植，不影响 CI）

### 测试与构建

- 单测 **527 → 532 条全绿**（新增 `MigrationCoverageTest` 4 条 + `SchemaDriftTest` 1 条）；androidTest 源集首个用例 `RealDatabaseSchemaTest`
- release / debug 均 versionCode **80 / 1.0.75**
## [v1.0.74] — 2026-09-30

**批次 1 补漏：跨零点的追问链不再被一次重排清空。**

⚠️ 无数据库结构变更，可覆盖安装。**本版尚未发布**（GitHub Latest 仍为 v1.0.73）。

### 背景：这是 v1.0.73 自己引入的回归

v1.0.73 修 D2（孤儿闹钟）时把 cancelAllFuture 的扫描窗口从 	oday..+7 扩到 **	oday-1..+7**——这本是对的，但 escheduleAll 只重建 **today 起**的槽位，于是：

> 23:55 那剂药的 00:25 / 00:55 两个升级闹钟，会在**任何一次重排**（打开应用、打卡任何一剂、改药单、开机）时被取消，**且不再重建**。
> 用户在 00:10 打开一次应用，跨零点的追问链就彻底消失——**比修复前的孤儿闹钟更糟**（旧行为至少还能响一次）。

这是自用可靠性最不能接受的一类失效：**沉默地少提醒一次**。

### 修复

- ReminderScheduler.rescheduleAll 新增第 3 步：重建**昨天跨零点过来的、尚未到点的**升级重查（slotDate = 昨天）
- 刻意**不新增**「昨天已打卡槽位」参数：是否该静默由接收器在触发时刻按 slotDate 查库决定（ReminderReceiver 的 settled 判定）——避免 4 处调用点各算一遍、再犯 v1.0.44「漏传导致误提醒」的 N1 教训。代价是可能为已结算槽位多排一个闹钟，触发时静默取消
- 与「漏服补发」裁决一致：昨天漏服的药，其追问会跨越零点继续

### 新增：跨零点「昨天未记录」补记入口（2026-09-30 真机实测暴露的缺口）

**实测场景**：23:55 那剂的追问落在**次日 00:25**，用户被提醒后**回到应用**打卡——但今日页显示的是
**今天**的计划，于是记录被写成「10-01 · 计划 23:55」（提前 23 小时），而**昨天那剂仍然算没吃**，
且应用里**没有任何入口**能补记（只有通知上的「已服用」会写回槽位所属日，v1.0.73 修的正是那条路径）。

- 新增 domain/PendingDoses.kt（纯函数）：列出某日「已到点却既未已服也未跳过」的槽位
- 新增 MedicationRepository.settledSlotRefs(date)：**已结算**口径（done + skipped）——用 done-only 会让
  用户昨天明确跳过（写了原因）的剂量天天挂卡催补
- 今日页顶部新增「**昨天还有 N 剂未记录**」卡 + 每剂一个「补记已服」按钮，**写入槽位所属日**
- 防假阳性：按 startDate 过滤——ScheduleCalc.slotsFor 刻意不按日期过滤（调度器只排未来），
  若不判，**今天新建的药会让今日页立刻冒出「昨天还有 1 剂未记录」**（构建过程中自查发现并锁进测试）
- 测试：PendingDosesTest 8 条（归属日、已结算、未到点、PRN、排序、脏时刻、startDate 正反两面）

### 顺带修掉：「关于」卡版本号会显示过期（维护者 2026-09-30 实测发现）

覆盖安装后，若进程**未被系统杀掉**（HyperOS 上 `adb install -r` 实测如此：装机时刻 22:07:32，而进程启动于 21:56:21），
已组合过的「关于」卡因 `remember` 缓存会**继续显示旧版本号**——维护者据此以为「没装上 v1.0.74」。
现改为**逐次现取**（`getPackageInfo` 走 PackageManager 进程内缓存，代价可忽略），版本号不可能再过期。

> 📌 **由此得到一条装机纪律**（已写入 `HANDOFF.md` §7）：**覆盖安装后必须 `adb shell am force-stop <pkg>` 再启动**，
> 否则可能仍在跑旧代码——「装了新版却没生效」这类误判几乎都源于此。

### 验证

- 单测 **519 条仍全绿**（含 5 个调度器测试）；已装机（versionCode **79**，Xiaomi 15 Pro / Android 16，冷启动正常）
- 真机验收点：今晚 23:55 加一条测试药，**00:10 左右打开一次应用**（关键动作），00:25 / 00:55 仍应各收到一条追问；在其上点「已服用」，记录日期应为**槽位所属日 09-30**（而非次日）
## [v1.0.73] — 2026-09-29

**批次 1「看不见的失效」：把静默失效改成可见、把安全默认值改回保守、把跨零点身份锚回槽位。**

⚠️ **无数据库结构变更**（仍为 Room v17），可覆盖安装。**含 v1.0.44 ~ v1.0.72 全部内容。**

依据：三份外部审查报告的 P0/P1 条目 + 维护者 2026-09-29 的 9 项裁决（自用可靠性优先；医学规则**只改安全默认值方向**；备份威胁模型＝防设备丢失；锁屏卡保留现状；跨零点日志记**槽位所属日**；PRN 移出依从率、体征保留多条；漏服要补发；测试安全网投入半天到一天；AI 异常值**本地优先**）。

### P0-1 闹钟注册失败不再静默（新增可观测层）

- 新增 `reminder/AlarmRegister.kt`：6 处重复的 `runCatching { setExactAndAllowWhileIdle / setWindow }` 收敛为**唯一注册入口**——失败即 `CrashLogger.recordNonFatal` 留档 + 计数 + 来源标签（med / checkup / basdai / exercise / sedentary / test）
- 新增 `reminder/ReminderHealth.kt`：注册台账（尝试 / 失败 / 最近错误 / 时间）落 SharedPreferences，**纯本地不上报**
- 自检页新增第 5 项「**闹钟注册（最近一次重排）**」：无失败显示「尝试注册 N 个 · 无失败」，有失败显示红项 + 最近错误 + 排查指引；「我的」入口摘要随之变为 `n/5`
- **为什么必须做**：`canScheduleExactAlarms()` 返回 true **不等于系统放行**——小米 `MIUIOP(10014)`（精确闹钟）默认 `ignore`（见 `WALKTHROUGH-v1.0.72.md`），此前会出现「自检页显示已授权、用户一条提醒都收不到」的自相矛盾状态

### P0-2 活疫苗安全警报的「默认值反转」（三处一起修）

- `Entities.kt`：`doctorConfirm` 默认值由小写 `"pending"` 改为 `DoctorConfirm.PENDING.name`（消除裸字符串契约，杜绝再次漂移）
- `CheckupForms.kt`：表单默认由 `CONFIRMED` 改为 **`PENDING`**——此前患者登记活疫苗时**不动 chip 就被静默记成「医生已同意」**，high 级安全警报形同虚设（README 还把这条当卖点）
- 判定抽到 `domain/VaccineSafety.kt`（纯函数、枚举比较、未知取值**保守兜底**为待确认），`HealthRepository` 改为调用它
- 新增 `VaccineSafetyTest` 7 条——其中「小写 `pending` 也触发警报」正是被修掉的回归点

### P0-3 末级强提醒不再「假装能全屏」

- 投递前检查 `canUseFullScreenIntent()`（API 34+）：未授予时**不再挂一个会被系统静默忽略的 FSI**，改为**明确降级**——常驻提醒（`setOngoing`，不处理就不消失）+ 文案写明「未授予全屏权限、已用常驻提醒代替」+ 指向自检页
- 打卡 / 跳过 / 全屏页「已服用」三条路径都会撤掉它，故不会赖着不走

### P1-1 / P1-2 / P1-3

- **P1-1**：升级链判据由 `status == "done"` 改为 **done 或 skipped 都算已结算**——用户主动「跳过（有原因）」后不再被 +30/+60 加急（原路径是「骚扰 → 关通知权限 → 提醒彻底失效」）；判定走 `AdherenceCalc` 常量
- **P1-2**：「稍后」不再是无副作用按钮——真排一次 **snooze**（默认 +15 分钟、esc=1「仍未确认」文案、**不升级全屏、不再上链**）；`cancelAllFuture` 一并取消 snooze 闹钟
- **P1-3**：新增 `WAKE_LOCK` 权限与 `reminder/WakeLock.kt`；`ReminderReceiver` / `CheckInActionReceiver` / `BootReceiver` 三个 `goAsync()` 接收器**持锁**（60 秒上限）并在 `finally` 释放——此前若 CPU 在协程中途休眠，通知会丢失**且下一级升级闹钟排不上**，链条一直断到下次打开应用

### P1-4 跨零点身份锚回「槽位所属日」（本批最实质的结构性修复）

- `ReminderScheduler`：排程新增 `slotDate` 参数并随 intent 透传（`EXTRA_SLOT_DATE`）；升级链 / 通知动作 / 全屏页 / 打卡写入**全部按槽位所属日归集**
- `ReminderReceiver`：已结算校验改查 **`slotDate` 那天**——原用 `LocalDate.now()`，跨零点时已是次日 → 查不到 23:50 槽位的打卡 → **对已服的药补发提醒**，而打卡日志又被写到次日 → 原槽位永远空缺、依从率虚低
- `MedicationRepository.checkIn` / `checkInByMedId`：新增 `date` 参数（默认今天＝应用内打卡；通知路径传**槽位日**）
- `cancelAllFuture`：扫描窗口由 `today..+7` 扩为 **`today-1..+7`**——跨零点的 +30/+60 属于**前一天**的槽位，此前永远取消不掉（孤儿闹钟，每次冷启动都清不掉）

### P1-5 闹钟身份改为 SHA-256 派生

- `reqCode` 由 `String.hashCode()` 改为 **SHA-256 前 32 位**，身份锚定「medId + slotKey + **槽位日期** + 级数 + snooze 标志」：分布均匀，且与取消路径落在同一维度上（原实现把 `fireAt` 的日期当身份，跨零点即错位）

### D3 / D4（本人审查发现，三份外部报告均未覆盖）

- **D3**：复诊报告 / 急救卡 PDF 生成移入 `Dispatchers.IO`——原先在 `viewModelScope`（＝Main.immediate）里做多页 Canvas 绘制与文件写入
- **D4**：体征录入加**保存门禁**——至少一项数值，且体温 30–45 ℃ / 收缩压 50–300 / 舒张压 30–200 / 心率 20–250 / 收缩压 > 舒张压；并以 `remember(current?.id)` 修正冷启动回填竞态。此前空表单可直接提交，而 `saveVitals` 是**同日覆盖** → 一次误提交即抹掉当天已录数据

### P1-17 重排离开主线程

- 今日页打卡 / 跳过 / 顺延后的重排**折进 ViewModel 同一协程**（消除「写入未提交就读 `doneSlotRefs`」的竞态），并下 IO；`MeViewModel` 的保存 / 停药重排同样下 IO；UI 侧 5 处独立的 `vm.reschedule(context)` 调用删除

### 口令 / 恢复码页面禁截屏（维护者口径：只加在这类页面）

- 新增 `ui/components/SecureWindow.kt`——同时覆盖 **Activity 窗口**与 **AlertDialog / ModalBottomSheet 自身窗口**（后两者是独立窗口，给 Activity 设标志管不到），离开组合即清除
- 应用于备份页、恢复码展示弹窗、WebDAV 口令 Sheet

### 测试与构建

- 新增 `VaccineSafetyTest` 7 条；单测总数 **512 → 519 条全绿**；release / debug 均 versionCode **78**、真密钥签名

### 刻意不做（本批边界）

- 未把通知 id 全量换新（会让已存在的旧 id 通知无法被取消）；`notifId` 保持原方案，仅闹钟 requestCode 换为 SHA-256 派生
- 依从率口径改造（PRN 移出 / 计划槽位快照 / 漏服补发 / 无数据态）与迁移测试安全网属**批次 2 / 3**，本批不动数据模型
- 其余 4 个 VM（复诊 / 运动 / 运动计划 / BASDAI）的重排仍在主线程，随批次 2 一并处理

## [v1.0.72] — 2026-09-27

**小米 / HyperOS 适配收口：依据小米官方文档补齐「锁屏显示 / 后台弹出界面 / 自启动」引导，自启动跳转改用官方 action。**

⚠️ **无数据库结构变更**（仍为 Room v17），可覆盖安装。**含 v1.0.44 ~ v1.0.71 全部内容。**

### 依据（小米官方《开发最佳实践与兼容性建议（适配常见问题）》）

> 抓自 `dev.mi.com/docs/appsmarket/technical_docs/adaptation_FAQ/`（真机走查后逐条核对原文）：
> 「9、为什么不能在锁屏显示 Activity」「10、如何获取某项权限是否开启？」「11、为什么我的 Alarm 不太精确？」「12、我的应用为什么不能自启动？」

| 官方条目 | 原文要点 | 对本应用的含义 |
|---|---|---|
| **§9 不能在锁屏显示 Activity** | MIUI 引入了**锁屏显示窗口权限控制**，**默认不能在锁屏上显示 Activity**（`WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD`），需要用户主动授予 | v1.0.61 的**末级强提醒全屏**（锁屏上拉起 `ReminderFullScreenActivity`）与 v1.0.66 的**锁屏紧急信息**都受此约束 |
| **§10 如何获取某项权限是否开启** | **暂时没有这个查询接口**……可引导用户跳转应用权限管理页面手动开启：`miui.intent.action.APP_PERM_EDITOR` + `extra_pkgname` | 只能**给指引 + 跳转按钮**，**不做状态行**（与 v1.0.62 对自启动的立场一致） |
| **§12 我的应用为什么不能自启动** | MIUI 上自启动由用户控制，**默认不开放**；自启动**包含开机自启动与接收系统广播** | `BootReceiver` 重排闹钟依赖它 → 跳转改用官方 action `miui.intent.action.OP_AUTO_START` |
| **§11 为什么我的 Alarm 不太精确** | Google 与 MIUI 均启用**对齐唤醒**，会把一小段时间内的 Alarm 对齐到某个时间点一起执行（省电） | 解释真机走查里「末级提醒晚了几分钟」——属系统省电策略，**非缺陷** |

真机实测补充（`adb shell cmd appops get <pkg>`）：MIUI 私有 appops **`MIUIOP(10020)` = 锁屏显示内容**、**`MIUIOP(10021)` = 后台弹出界面**、`MIUIOP(10014)` = 精确闹钟，**默认均为 `ignore`**。也就是说小米上要把「锁屏上显示 Activity」跑通，除 AOSP 的 `USE_FULL_SCREEN_INTENT` 之外**还得过 MIUI 这两道私有开关**，而它们**没有查询接口**。

### 改动

- 新增 `domain/XiaomiCompat.kt`（纯函数）：小米系判定（Xiaomi / Redmi / POCO，品牌或厂商任一命中，大小写与空白无关）+ 需要用户手动开启的开关清单（锁屏显示 → 后台弹出界面 → 自启动，顺序即重要性）
- `reminder/SystemSetupGuides.kt`
  - 新增 `openMiuiPermissionEditor()`：按官方写法用 `miui.intent.action.APP_PERM_EDITOR` + `CATEGORY_DEFAULT` + `extra_pkgname`；**先 `resolveActivity` 判断**（不按品牌硬判，换皮 ROM 也能命中），解析不到兜底应用详情页
  - `openAutoStartSettings()`：**先试官方 action `miui.intent.action.OP_AUTO_START`**，再走原有厂商组件名，最后兜底
  - 抽出 `openAppDetails()` 供四处复用（原为两处各自内联）
- `ui/me/MeScreen.kt`（提醒可靠性自检卡）：小米设备上新增「小米 / HyperOS 额外设置」区块——一段说明 + 「打开小米权限管理」按钮
- `ui/emergency/EmergencyScreen.kt`（锁屏紧急信息块）：小米专属一句提示 + 同一按钮
- `strings.xml` 新增 4 条文案（`reminder_miui_title` / `reminder_miui_hint` / `reminder_miui_open` / `emergency_lockscreen_miui_hint`）

### 改动（UI：自检整块移入二级页）

「我的」页此前把**提醒可靠性自检**整块摊平：4 行状态 + 最多 5 个跳转按钮 + 自启动引导 + 测试提醒 + 小米区块——都是**一次性设置**，却占着主页最显眼的位置（用户反馈「塞太多无用的一次性测试权限列表」）。现改为：

- 新增二级页 `ui/me/ReminderCheckScreen.kt`（路由 `ReminderCheck`）：原有内容与行为**逐项照搬**（v1.0.61 强提醒授权引导、v1.0.62 回前台刷新与测试提醒、v1.0.71 的 `data=package:` 修复、v1.0.72 的小米专属区块），只是换了承载位置
- 「我的」页只留**一行入口**（`NavRow`，图标 + 「提醒可靠性自检」+ 摘要「n/4 项已就绪 · 点开逐项处理」），未就绪时带数量 badge
- 状态读取抽成 `rememberReminderCheckState()`（`internal`），入口行与二级页**共用**，避免两处各写一遍而漂移；回前台重读（v1.0.62 的修复）随之复用
- `MeScreen.kt`：**424 → 227 行**，清掉 17 个因搬迁而失效的 import（`getValue`/`setValue` 保留——属性委托编译期必需）
- 新增文案 `reminder_check_states`（各项状态）、`reminder_selfcheck_summary`（`%1$d/%2$d 项已就绪 · 点开逐项处理`）

刻意**没有**改变任何权限判定逻辑与跳转目标——本次纯粹是信息架构调整。

### 追查：不弹横幅 + 不上锁屏 —— 定论与修复路径（用户亲测）

**定论**：两个症状来自**同一页里的两个小米通道开关**，而它们**默认都不给第三方应用开**：

> **设置 → 应用设置 → ASHKB → 通知管理 → 锁屏紧急信息**
> ① 打开 **「悬浮通知」** ⇒ **横幅恢复**
> ② 把 **「在锁定屏幕上」** 设为 **「显示通知及其内容」** ⇒ **锁屏恢复**
>
> （用户 2026-09-27 依次打开，两项均恢复正常；此前两者都没有。）

**为什么 App 侧改不动**：`NotificationHelper` 早在 v1.0.66 就写了 `lockscreenVisibility = PUBLIC`，但 `dumpsys notification` 里该通道**改动前后都是 `mLockscreenVisibility=-1000`（NO_OVERRIDE）**——MIUI 把每通道的这两项存在**它自己的存储**里，既不读也不回写 AOSP 的通道字段（通道 `mImportance=4` 同样是 MIUI 自己提的）。⇒ 当通道参数与通知 `vis=PUBLIC` 全部正确、却既不弹横幅又不上锁屏时，**别再查通道参数**，直接引导用户去这一页开两个开关。

**背景机制（非决定性闸门）：MIUI 的「通知过滤」分级（FBO）**

| 证据 | 内容 |
|---|---|
| `settings get secure KEY_FBO_DATA` | `{"groupIndex":2,"level1":[微信/QQ/微博/小红书/mi health/WhatsApp…],"level2":[…支付宝/滴滴…],"level3":[…QQ音乐…],"startLevelTime":[3 个时间戳]}` —— 每个 level 恰好 9 个包、带轮换时间戳；**不在任何 level 的包按「不重要」处理**（本应用即属此类） |
| SystemUI 原文日志 | `strings MiuiSystemUI.apk \| grep -i unimportant` → `"No heads up: unimportant notification:"` |
| 系统聚合条目 | `NotificationRecord(pkg=com.android.systemui … tag=UNIMPORTANT channel=id_aggregate)`，对应 `unimportant_entrance` / `unimportant_notification.xml` / `ClickSetUnimportant(pkg=…)` / `miui.util.NotificationFilterHelper` |
| 时间线吻合 | 21:11:03 点「发送测试提醒」→ 同一秒生成该聚合条目 |

⇒ 这解释了「为什么本应用会被判定为次要、通知会被折叠」，但**通道页那两个开关可以直接覆盖它**——所以它不是不可绕过的闸门，此处只作背景记录。

本版据此改动：

- `emergency_lockscreen_miui_hint`：写明上面**两个开关**与验证结论
- `reminder_miui_hint`：同样写明，并区分「横幅＝悬浮通知」「锁屏＝在锁定屏幕上」
- `emergency_lockscreen_desc`：不再承诺「显示在锁屏上，无需解锁即可查看」，改为说明由系统决定
- `NotificationHelper` 通道创建处加注释：AOSP 的 `lockscreenVisibility` 在 MIUI 上不生效（保留仍正确——Pixel 等原生系统按此显示）

**一处自我纠错**：早先把 `mUserLockedFields=4` 读作「MIUI 锁定了重要性」是**误读**——该位是 `USER_LOCKED_VIBRATION`（振动）。「重要性被 MIUI 提到 4」仍成立（`mImportance=4` vs `mOriginalImp=2`），但两者都与本问题无关。

**刻意不做**：不把通知伪装成 `CATEGORY_MESSAGE` / conversation 去骗过系统分类器（语义不实，且属对抗系统行为）。

**✅ 追加结论（2026-09-27 22:10 实测，v1.0.72 装机后）**：这道过滤**不会压掉 `fullScreenIntent`**——末级强提醒在小米上**闭环**：闹钟被正常消耗、通知记录确实挂着 `fullscreenIntent=PendingIntent{… startActivity}`、用户看到 **22:10 亮屏全屏**（「该服药了 / 测试-全屏 1000mg / 计划时间 21:10」+「已服用」「稍后处理」）。前提是通道页那两个开关已打开；且该设置**扛住了版本升级**（v1.0.71 → v1.0.72 覆盖安装后仍生效）。
### 刻意不做

- **不做「小米权限是否已开」的状态行**：官方明确**没有查询接口**，假装能查到就是欺骗用户
- **不改通知通道参数**：`emergency_lockscreen` 通道已随 v1.0.66 发布，通道重要性一经创建即由用户掌控；本轮先给指引，待真机确认「锁屏可见性是否还受通道重要性影响」后再决定是否新建通道

### 测试

- 新增 `XiaomiCompatTest` 8 条（小米/红米/POCO 命中、厂商兜底、大小写与空白不敏感、其它厂商不命中、空值不命中、开关清单恰为三项、锁屏显示排首位）
- 单测总数 **504 → 512 条全绿**

## [v1.0.71] — 2026-09-27

**v1.0.70 真机走查修复版：两处系统设置跳转缺陷（含一个「点了没反应」的死按钮）+ 一处 chip 组溢出缺陷；另按需求新增「删除已停用药品」。**

⚠️ **无数据库结构变更**（仍为 Room v17），可覆盖安装。**含 v1.0.44 ~ v1.0.70 全部内容。**

### 真机走查背景

在 **Xiaomi 15 Pro / Android 16 (API 36) / HyperOS OS3.0.308** 上，对 GitHub pre-release v1.0.70 资产
（与手机内 `base.apk` 的 SHA-256 逐字节一致）做了逐项走查。**已通过项**：Android 16 的 WebDAV 反射回归
（PROPFIND / MKCOL / PUT 全部正常，`HANDOFF.md` §9.8 结项）、8 个通知通道、电池白名单、锁屏紧急卡
（系统级核实 `ONGOING_EVENT` + `VISIBILITY_PUBLIC`）、测试提醒端到端、冷启动与五 Tab。

### 修复（按影响分级）

| 级别 | 问题 | 根因 | 修法 |
|---|---|---|---|
| **中危** | 「允许强提醒」按钮点了**毫无反应**（无跳转、无提示、不崩溃） | 原实现 `runCatching { startActivity(Intent(ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)) }`：① **漏 `data=package:`**（该 action 的 intent-filter 要求 package 数据，不带即 `No activity found`）② 异常被 `runCatching` **静默吞掉** | 新增 `SystemSetupGuides.openFullScreenIntentSettings()`：带 package 数据 → 失败兜底应用详情页 → 仍失败**给文字提示**，绝不静默 |
| **低危** | 「申请精确闹钟」跳到「**全部应用**」的闹钟列表，需自己找 ASHKB | 同根因（漏 `data=package:`）：不带 → `AlarmsAndRemindersActivity`；带上 → `AlarmsAndRemindersAppActivity` | 同上，新增 `openExactAlarmSettings()` |
| **中危** | 骶髂关节影像分期 **6 个 chip 溢出**：「III 中度」「IV 重度」被挤出屏幕外，**根本选不到** | 该组用 `Row` 且无换行/滚动（6 项合计超屏宽）。**同一个坑项目里修过一次**（`TodayScreen` 注射部位那组的注释即为「旧 Row 会把后面的选项截在屏幕外」），v1.0.67 新增该分组时回退成了 `Row`，且漏了最小触摸目标 | `Row` → `FlowRow` + `verticalArrangement`，补 `heightIn(min = Size.touchMin)` |

### 新增：删除已停用药品（用户需求）

- 「已停用药品」折叠区每行新增「删除」入口（**只有在用→停用过的药才可删**，DAO 里另有 `is_archived = 1` 的 SQL 门禁）
- **连带删除**该药的打卡记录与变更记录（事务内四步：计数 → 删日志 → 删变更 → 删药档）
- 确认框**按有无打卡记录分两版**，有记录时**必须报出条数**，并与「历史依从率会随之变化」一并说明——
  不可逆操作不把「删掉多少」讲清楚就是骗用户（判定见 `domain/MedDeletion`）
- 边界：仍在用的药**没有入口**（必须先走「停用」，留下停药原因与生效日）

### 实现细节

- `data/db/Daos.kt`：`MedicationDao.deleteArchived`（带 `is_archived = 1` 门禁）、`MedicationLogDao.countOfMed` / `deleteOfMed`、`MedicationChangeDao.deleteOfMed`
- `data/repo/MedicationRepository.kt`：`deleteArchivedMedication(medId): Int?`（`withTransaction`；仍在用或不存在 → 返回 null 且**不做任何改动**）；`ArchivedMedication` 增 `logCount`
- `domain/MedDeletion.kt`：纯函数（`canDelete` / `variant` / `normalizeCount`）
- `ui/me/MedsScreen.kt`：`ArchivedRow` 接入既有破坏性操作形态 `DestructiveAction`
- `reminder/SystemSetupGuides.kt`：两个设置跳转 + 统一私有 `openAppSettings`
- `ui/me/ProfileEditScreen.kt`、`ui/me/MeScreen.kt`：上表三处修复

### 测试

- 新增 `MedDeletionTest` 6 条（在用不可删 / 已停用可删 / 有记录走报条数变体 / 无记录走另一变体 / 负数按 0 处理且不进报条数分支 / 正数原样返回）
- 单测总数 **498 → 504 条全绿**

## [v1.0.70] — 2026-09-27

**C8c 姿势 / 睡姿建议：C8 最后一项子需求收口——建议以带出处的知识条目落地，不硬编码文案。**

⚠️ **无数据库结构变更**（仍为 Room v17），可覆盖安装。**含 v1.0.44 ~ v1.0.69 全部内容。**

### 姿势 / 睡姿建议

- 运动页处方 hero 新增「姿势 / 睡姿建议」块（处方非空即展示）：
  - **日常姿势**：保持脊柱中立位、避免长时间固定一种屈曲姿势（含胸驼背久坐 / 低头看手机）；坐硬椅 + 腰后小枕维持腰椎前凸
  - **睡姿 / 卧具**：优先仰卧或侧卧；枕头不宜过高（侧卧约与单侧肩宽相当，仰卧用薄枕）；床垫宜较硬；**不建议俯卧**（趴睡需扭转颈部且不利于脊柱伸展）
- 附**来源行**（NASS axSpA 体位教育）与统一免责前缀，与运动处方其余提示一致

### 落地方式（不新造医学建议）

- 正文与依据落在知识库条目 **`edu-005`**（`assets/kb_seed_edu.json`，`payload.key = posture_sleep_advice`，来源 NASS axSpA 运动与体位患者教育 / ASAS-EULAR 2022）
- `domain/PostureAdvice.kt` **只做展示位拆分**（日常姿势 2 条 / 睡姿卧具 3 条 + `shouldShow(plan)`），不新增任何医学说法；完整正文与出处由知识库条目承载
- 知识库联动：`Lifestyle.pinnedKbIds()` 在**睡眠时长登记**后追加置顶 `edu-005`（睡姿是该条目核心内容），与既有吸烟置顶 `edu-003` 同一机制

### 测试

- 新增 `PostureAdviceTest` 9 条（条目 id 一致性 / DAILY 与 SLEEP 拼接稳定 / 要点去重 / 明确包含避免俯卧 / 处方空与非空判定 / 睡眠画像置顶与不置顶）
- 单测总数 **498 条全绿**

## [v1.0.69] — 2026-09-26

**C8b 晨僵时长驱动的起床热身序列：把此前只当「判读依据」展示的晨僵真正接进运动处方。**

⚠️ **无数据库结构变更**（仍为 Room v17），可覆盖安装。**含 v1.0.44 ~ v1.0.68 全部内容。**

### 热身序列

- 运动页处方 hero 新增「起床热身序列」块（仅在有参考价值时出现——晨僵 <15 分钟不打扰）
- **动作不新造**：直接取当日处方里的 **L1 轻柔项**（R27 矩阵已判定「今日可做」且已排除 pause / 拦截项），最多列 4 条
- 处方里没有 L1 项时只给**非处方的通用提示**（缓慢起床 / 室内慢走，以疼痛不加重为界）

### 阈值分档（App 启发式，非指南硬指标）

| 昨日晨僵 | 提示 |
|---|---|
| 未记录 / <15 min | 不展示（避免噪音） |
| 15–29 min | 「起床后先做一轮轻柔项，等僵硬缓解再进入当日处方」 |
| ≥30 min | 加「明显延长」标记 + **常提示炎症活动**，并提示连续多日如此需复诊时告知医生 |

- 与既有 `ExerciseEngine.interpretFeedback` 的「晨僵加重——可能提示炎症活动」**同一口径**，不引入新说法

### 实现细节

- 新增 `domain/MorningWarmup.kt` 纯函数 `build(minutes, plan)`（阈值分档 + 只取 L1 + 封顶 4 条）
- `ExerciseViewModel` 新增 `warmup` 流（`combine(uiState, yesterdaySymptom)`）
- `ExerciseScreen` 的 `PrescriptionHero` 接受 `warmup` 并渲染
- 单测 480 → 489 条（`MorningWarmupTest` 9）
- ⚠️ **C8 只剩「姿势 / 睡姿建议」一项未做**

## [v1.0.68] — 2026-09-26

**C8a 久坐起身提醒：活动时段内按固定间隔提醒起身走动（提醒链第四源）。**

⚠️ **无数据库结构变更**（仍为 Room v17），可覆盖安装。**含 v1.0.44 ~ v1.0.67 全部内容。**

### 久坐起身提醒

- 「提醒设置」面板新增开关（**默认关闭**——一天最多十几次，必须用户显式开启）+ 间隔选择（每 30 / 45 分钟）
- 只在**活动时段 9:00–18:00** 内触发；按固定网格：9:00 / 9:45 / … / 17:30
- 免打扰时段（v1.0.60 B8）内**静默投递**，与其它提醒口径一致
- 通知为**固定 ID 单条覆盖**——十几次提醒叠成一堆没有意义

### 链式单发调度

- 任何时刻**只有一个待触发闹钟**；触发后由 Receiver 排下一个，窗口走完则排**次日窗口起点**
  → 天然连续，不需要每日重新武装
- 不用 `setRepeating`：API 19 起一律不精确，且改配置后取消不干净
- **陈旧闹钟兜底**：用户改窄窗口后，早先排下的闹钟可能落在窗口外——
  Receiver 验真发现不在窗口内就静默丢弃，但**仍要把下一棒交出去**（否则链断掉、永久失效）
- `AshkbApplication` 启动 + `BootReceiver`（开机 / 改时钟 / 换时区 / 权限回授）各重排一次

### 实现细节

- 新增 `domain/SedentaryReminder.kt`（纯函数 `nextFire` / `isWithinWindow` / `isValidWindow`）
- 新增 `reminder/SedentaryReminderScheduler.kt`（链式单发）+ `reminder/SedentaryReminderReceiver.kt`
- `ReminderConfigRepository` 加 4 项配置（开关 / 间隔 / 起止小时）；间隔与起止小时**已备好**
  但本版 UI 只暴露开关与间隔，活动时段固定 9:00–18:00 只读展示
- `NotificationHelper` 加通道 `sedentary_reminders`（IMPORTANCE_DEFAULT）
- 单测 471 → 480 条（`SedentaryReminderTest` 9）
- ⚠️ **C8 只落「久坐起身提醒」一项**；「姿势 / 睡姿建议」「晨僵时长驱动起床热身序列」仍未做

## [v1.0.67] — 2026-09-26

**C1 骶髂关节影像分期：补齐规划 M0「诊断信息全量」缺的最后一项档案字段。**

⚠️ **含数据库迁移 Room v16 → v17**（`profile` 新增 `sacroiliitis_grade` 列），**可覆盖安装**，迁移自动执行。**含 v1.0.44 ~ v1.0.66 全部内容。**

### 档案新字段

- 建档 / 编辑表单新增「骶髂关节影像分期」（改良纽约标准 mNY，X 线 **0–IV**）+ 分级说明
- 选项：未评估 / 0 正常 / I 可疑 / II 轻度 / III 中度 / IV 重度（强直）
- 「我的」档案卡展示该字段
- **复诊报告 PDF** 基本信息区新增该行（诊断信息全量，便于复诊沟通）

### 刻意不加的地方

- **打印版应急卡 PDF 不加**——急救场景只保留即刻相关信息（血型 / 过敏 / 用药 / 联系人）；影像分期属慢性期资料，加进去只是噪音
- **锁屏紧急卡同样不加**（同上理由）

### 档案 JSON 导入导出同步

- `档案 JSON 明文导出 / 导入`（换机建档用）是**独立于 DB 快照的一份字段清单**，本次同步补上 `sacroiliitis_grade`——漏掉它会导致「导出再导入后分期丢失」

### 实现细节

- `Profile` 加 `sacroiliitis_grade`；`MIGRATION_16_17`
- `Labels` 加 `SACROILIITIS_KEYS` + `sacroiliitisGrade()`（key 不出现在 UI，罗马数字在标签里）
- `BackupRepository` 档案 JSON 双方向各加一行
- 单测 467 → 471 条（`LabelsTest` 4）

## [v1.0.66] — 2026-09-26

**B6a 锁屏紧急信息：把急救最需要的信息放到锁屏上，无需解锁即可查看。**

⚠️ **无数据库结构变更**（仍为 Room v16），可覆盖安装。**含 v1.0.44 ~ v1.0.65 全部内容。**

### 锁屏可见的常驻紧急卡

- 紧急卡页新增「锁屏显示紧急信息」开关（**默认关闭**）
- 开启后以**常驻通知**显示：血型 · 诊断 ｜ 过敏 ｜ 关键用药（免疫抑制类标注感染风险）｜ 家属 / 医生电话
- 通知为 `VISIBILITY_PUBLIC`，**锁屏上直接显示完整内容、无需解锁**；`setOngoing` 不可被划掉（避免家人误清）
- 通道 `emergency_lockscreen`（IMPORTANCE_LOW）：**不响不震**——常驻卡不是"提醒"

### 为什么用常驻通知

Android 没有面向普通应用的「自定义锁屏控件」（锁屏 Widget 早已废弃）；
官方唯一受支持的途径就是 `VISIBILITY_PUBLIC` 的常驻通知——锁屏直读、各厂商 ROM 行为一致。

### 刷新时机（不做后台轮询）

- **应用启动**：兜住「改完数据后一直没进紧急卡页」的情况
- **紧急卡页打开期间数据变化**：编辑联系人 / 档案 / 药单时即时同步
- **切换开关时**
- 本应用无后台服务与 WorkManager（离线优先 + 零第三方依赖），故不做定时轮询
- 开关关闭或无可显示内容时**撤下通知**——急救场景里过期/错误信息比没有信息更危险

### 隐私取舍

健康信息上锁屏属敏感操作，因此：**默认关闭** + 页面上有明确隐私提醒（红色小字）+ 用户可随时关闭。

### 实现细节

- 新增 `domain/EmergencyLockscreen.kt`（纯函数构建文案：JSON 数组展平为顿号、免疫抑制标记、用药封顶 4 条并报总数、家属优先于医生、非紧急联系人不进锁屏）
- 新增 `data/repo/EmergencyLockscreenStore.kt`（`app_prefs` 开关）+ `reminder/EmergencyLockscreenPublisher.kt`（读库 → 构建 → 投递）
- `NotificationHelper` 加通道 + `postLockscreenEmergencyCard` / `cancelLockscreenEmergencyCard`
- `AshkbApplication` 启动期同步一次；`EmergencyScreen` 加开关与页面内同步
- 单测 458 → 467 条（`EmergencyLockscreenTest` 9）
- ⚠️ **本版只落 B6 的「锁屏集成」一项；「钥匙扣二维码模板」仍未做**（QR 生成需自写编码器，留作独立增量）

## [v1.0.65] — 2026-09-26

**B12 极简模式状态机（红线三 e2：发作期输入减负）：连续 3 天无核心记录 → 问原因 → 身体不适/住院切极简。**

⚠️ **含数据库迁移 Room v15 → v16**（`profile` 新增 `minimal_since` 列），**可覆盖安装**，迁移自动执行。**含 v1.0.44 ~ v1.0.64 全部内容。**

### 状态机

- **判定**：连续 **3 天**没有「核心记录」→ 触发询问
- **核心记录 = 症状日记录**（`symptom_daily`）。理由：它是本 App 唯一「每日必填且与用药清单无关」的自评入口，客观可判定。**刻意不选「用药打卡」**——无在用药品时它天然为空，会把「没药可吃」误判成「没记录」；也不选「运动打卡」——运动本就非每日必做
- **询问**：三项 —— 身体不适 / 住院 / 其他原因
- **切换**：只有「身体不适 / 住院」进极简模式；「其他原因」**不改界面**——否则会掩盖真实的数据缺口
- **去重**：同一天只问一次（`app_prefs`），次日若仍无记录继续累积

### 极简模式界面

- 今日页顶部横幅：「极简模式 · 自 YYYY-MM-DD 起」+ **退出极简模式** 按钮
- 输入减负：隐藏「运动」快捷入口，只留核心的「症状记录」；告警与用药打卡**照常保留**（安全相关不降级）

### 数据一致性（关键）

- `ui_mode` 与 `minimal_since` **成对维护**：极简态必须有进入时刻，退出必须清空。`MinimalMode.isConsistent` 把这条不变式写成可测断言
- **建档表单补透传** `minimalSince`——否则编辑档案会把极简态重置成「有 ui_mode 无 minimal_since」的不一致状态

### 实现细节

- 新增 `domain/MinimalMode.kt`（纯函数状态机 + 封顶计数的连续缺失判定）+ `data/repo/MinimalPromptStore.kt`
- `HealthRepository` 加 `symptomDatesBetween`（区间日期集合）与 `setMinimalMode`（成对写入）
- `TodayViewModel` 加 `app`（读 prefs）+ `minimalPrompt` 流 + `answerMinimalPrompt` / `exitMinimalMode`
- `AppDatabase` 加 `MIGRATION_15_16`；备份/恢复引擎**无需改动**（表名走 `sqlite_master` 动态发现、列名走 `PRAGMA table_info` 动态校验）
- 单测 450 → 458 条（`MinimalModeTest` 8）

## [v1.0.64] — 2026-09-26

**B13 生活方式画像：采集「吸烟 / 久坐 / 运动习惯 / 睡眠」并驱动运动处方个性化 + 修掉知识库悬空挂点。**

⚠️ **无数据库结构变更**（仍为 Room v15，复用闲置的 `profile.lifestyle` 列），可覆盖安装。**含 v1.0.44 ~ v1.0.63 全部内容。**

### 采集与展示

- 建档 / 编辑表单新增「生活方式」区块：吸烟（从不 / 已戒 / 现吸 / 不确定）、运动习惯（无 / 偶尔 / 规律 / 不确定）、久坐与睡眠（小时/天，可留空）
- 「我的」档案卡新增「生活方式」一行摘要（只列已登记项，全空显示「未填」）
- `profile.lifestyle` 此前**只被透传、从未采集**（列存在但读不出内容）——本版补齐闭环

### 驱动运动处方个性化

- 新增 `domain/LifestylePrescription.kt`：画像 → 个性化提示（戒烟 / 每 30–45 分钟起身 / 睡眠不足不宜过量 / 从 L1 起步或按进展原则加量）
- 运动页处方 hero 在「判读依据」下新增「生活方式提示」区块
- **边界（刻意）**：生活方式**只影响提示，不改红黑榜过滤**——过滤依据是疾病分期与脊柱活动度（医学判据）；吸烟 / 久坐 / 睡眠不构成排除某项运动的依据，硬塞进过滤器属无依据的医学决策

### 修掉知识库悬空挂点（HANDOFF §D 最后一项）

- `kb_seed_edu.json` 的 `edu-003`（吸烟条目）`applicable_scene` 写着「profile 吸烟状态登记后知识库置顶」，但 `lifestyle` 从未采集 → **该联动此前永远不触发**
- 现登记吸烟（现吸或已戒）后，知识库「全部」视图将 `edu-003` 置顶；检索结果与分类视图**不置顶**（保留用户自己的排序意图）

### 实现细节

- 新增 `domain/Lifestyle.kt`（扁平 JSON 手写编解码 + `pinnedKbIds()`；零第三方依赖，domain 纯 JVM）
- `KnowledgeViewModel` 的 `uiState` 由 4 路 `combine` 扩为 5 路（并入 `observeProfile()`）
- `ExerciseUiState` 加 `lifestyleNotes`；运动页提示块复用 v1.0.63 的 `DisclaimerNote` 统一免责前缀
- 单测 435 → 450 条（`LifestyleTest` 7 + `LifestylePrescriptionTest` 8）

## [v1.0.63] — 2026-09-26

**C12 免责声明收口：首启声明门禁（显著位置）+ 自动提示统一前缀。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.62 全部内容。**

### 首启声明门禁

- 首次启动全屏展示免责声明，**点「我已阅读并理解」前不进入应用本体**；确认后写入 `app_prefs`
- 四条要点：非医疗建议 / 不替代诊疗 · 用药与调整以主治医师医嘱为准 · 数据仅存本机不上传 · 不是医疗器械
- **门禁在创建任何 ViewModel 之前**——未确认前不会打开数据库
- prefs 不跨备份恢复，换机后需重新确认（合规上期望如此）

### 自动提示统一前缀

- 新增唯一文案来源 `domain/Disclaimer.kt`（`PREFIX` = 「仅供参考，以主治医师医嘱为准。」），
  与 `RecipeSources.DISCLAIMER` 同理放 domain：**合规底线措辞必须能被单测锁定**
- 新增共享组件 `DisclaimerNote`，应用于三处**自动生成**的健康提示：
  漏服处理指引 / 复诊准备清单 / 跨院化验提示
- 连带把三处提示各自的「以…为准」措辞收敛，避免与统一前缀重复：
  `missed_dose_disclaimer`（去「与主治医师医嘱」——前缀已覆盖）、
  `checkup_prep_disclaimer`（去「与主治医师」）、
  `lab_unit_group_hint`（去「仅供参考」）

### 保留不变（刻意）

- 知识库 / 食谱的**条目级**声明与 PDF 页脚**保持自足完整文本**——它们要脱离 App 被阅读，
  不能依赖统一前缀
- 「关于」卡原有的 `me_license_note`（含完整免责声明）不动

### 实现细节

- 新增 `domain/Disclaimer.kt` + `data/repo/DisclaimerStore.kt` + `ui/DisclaimerScreen.kt` + `ui/components/DisclaimerNote.kt`
- `AppShell` 顶部加门禁早返回（`rememberSaveable` + prefs）
- 单测 429 → 435 条（`DisclaimerTest` 6 条锁定措辞）

## [v1.0.62] — 2026-09-26

**C11 提醒可靠性收口：电池白名单 / 自启动引导 + 端到端「测试提醒」验证。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.61 全部内容。**

### 电池白名单

- 自检卡新增「电池白名单」一行，用官方接口（`PowerManager.isIgnoringBatteryOptimizations`）显示**真实状态**
- 未加入时给「加入电池白名单」按钮：优先官方直连弹窗，ROM 不支持则兜底到电池优化列表页
- Manifest 加 `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`

### 自启动引导

- 新增「自启动」区块 + 「打开自启动设置」按钮：按厂商（小米 / 华为 / 荣耀 / OPPO / 一加 / realme / vivo / iQOO / 三星 / 魅族）组件名**尽力跳转**，全部失败兜底到应用详情页
- **刻意不做状态行**——系统未提供任何公开查询接口，假装能查到状态是欺骗用户

### 测试提醒（端到端链路验证）

- 新增「发送测试提醒」按钮：**真排一个 10 秒后的精确闹钟** → `TestReminderReceiver` → 发通知
- 验证的是整条链路（权限 + 精确闹钟 + 通知通道 + 投递），而不只是权限状态——「权限全给了但厂商后台策略掐掉闹钟」这类故障只有这样才暴露
- 同样尊重免打扰时段（DND 时静默投递）

### 其他修复

- **自检卡状态从系统设置页返回后自动刷新**：此前各项状态只在首次组合时读一次，用户刚授予权限、切回来仍是旧值（用 `ON_RESUME` 生命周期观察者触发重读）

### 实现细节

- 新增 `reminder/ReminderTest.kt`（`nowMs` 可注入）+ `reminder/TestReminderReceiver.kt` + `reminder/SystemSetupGuides.kt`
- `NotificationHelper.postTestReminder`（走 `sys_notices` 通道，**刻意不归入提醒折叠组**）
- 动作按钮由横向 `Row` 改纵向满宽 `Column`（按钮从 2 个增到最多 4 个，横排会溢出）
- 单测 425 → 429 条（`ReminderTestSchedulerTest` 4 条）

## [v1.0.61] — 2026-09-26

**B9 升级链第三级「强提醒」：用药漏服的最后一道防线——末级升级改用全屏 Intent 唤醒锁屏。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.60 全部内容。**

### 强提醒（全屏）

- 用药升级链的**末级**（+60 分钟仍未确认）从「普通重复提醒」升级为**强提醒**：以 `fullScreenIntent` 拉起全屏界面，锁屏时可直接唤醒亮屏并覆盖锁屏
- 全屏界面显示药名 + 剂量 + 计划时间，两个操作：**已服用**（免开应用直接写库打卡）/ **稍后处理**
- **仅用药链启用**——BASDAI / 运动为非紧急源，全屏会过度打扰
- **免打扰时段内不升级全屏**（V1.0.60 DND 的静默投递优先级更高）

### Android 14 适配

- 新增 `USE_FULL_SCREEN_INTENT` 权限；Android 14+ 该系统权限**默认不授予**非通话/闹钟类应用
- 「提醒可靠性自检」卡新增「强提醒（全屏）」一行，未授予时给「允许强提醒」按钮跳系统设置（`ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`）
- 未授予时**优雅降级**为横幅（HIGH 通道仍有效），不报错、不丢提醒

### 实现细节

- 新增 `ReminderFullScreenActivity`（`showWhenLocked` + `turnScreenOn` + 独立任务栈不进最近任务；API 27 边界守卫）
- `ReminderScheduler.isStrongEscalation(escalation)` 纯函数判定末级（含单测）
- `NotificationHelper.postMedReminder` 加 `strong` 参数 + `setFullScreenIntent`
- 单测 424 → 425 条

## [v1.0.60] — 2026-09-26

**B8 免打扰时段 + 同时段多提醒合并推送：四源提醒叠加后的体验补丁。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.59 全部内容。**

### 免打扰时段

- 我的页「提醒设置」新增免打扰开关 + 起止时间选择（默认 22:00–07:00，跨午夜）
- 时段内所有提醒**静默投递**：不响铃、不震动，通知栏仍可见（用户醒后可见）
- 用药提醒也静默投递（不顺延，避免漏服窗口问题）
- 开关 / 时间变更只写 prefs，**无需重排闹钟**——Receiver 触发时实时读配置

### 同时段多提醒合并推送

- 所有提醒通知归入同一通知组 `ashkb_reminders`
- 2+ 条提醒同时存在时自动折叠为 summary（"您有 N 条待处理提醒"），仅 summary 发声
- 单条提醒时无 summary，自身正常发声

### 实现细节

- 新增 `domain/DndWindow.kt` 纯函数（跨午夜支持，左闭右开），12 条单测
- 新增静默通道 `reminder_silent`（IMPORTANCE_LOW，无振动无声音）
- `NotificationHelper.postXxxReminder` 加 `silent` 参数 + `setGroup` + `updateGroupSummary`
- 4 个 Receiver 触发时调用 `NotificationHelper.isInDndNow(context)` 决定通道
- 单测 412 → 424 条

## [v1.0.59] — 2026-09-26

**B5 多源提醒：提醒链从「仅用药」扩到「用药 + 复诊 + BASDAI 问卷 + 运动」四源同台。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.58 全部内容。**

### 三源新提醒

- **复诊提醒**：`nextDate` 提前 1 天（09:00）+ 当日（09:00）各 1 次，无升级链
- **BASDAI 问卷**：评估日 20:00 + +1/+2 天 20:00 升级重查（周期可配：每周 / 每两周 / 每四周（默认）/ 每八周 / 每十二周）
- **运动提醒**：18:00 首次 + 20:00 / 22:00 升级（今日已打卡则不排）

### 三源独立通道

`checkup_reminders`（HIGH）/ `questionnaire_reminders`（DEFAULT）/ `exercise_reminders`（DEFAULT）——让用户可分别静音。

### 设置入口

「我的」页新增「提醒设置」卡：复诊 / 运动开关 + BASDAI 周期单选。每次变更即时写入并重排（开关关闭则 cancelAllFuture）。

### 实现细节

- 三源 Scheduler 各为独立 object，复用 `setExactAndAllowWhileIdle` 降级 `setWindow` 模式
- requestCode 命名空间隔离（`chk|` / `bas|` / `exc|`），通知 ID 前缀防与用药撞
- `BootReceiver` / `AshkbApplication` 启动期 + 4 个 ViewModel 数据变更点（saveCheckupRecord / saveBasdai / checkIn / activate-deactivate）即时 reschedule
- 18 条单测（CheckupReminderScheduler 6 + BasdaiReminderScheduler 5 + ExerciseReminderScheduler 7），覆盖 7 天窗口 / 升级链 / 幂等 / 取消语义

## [v1.0.58] — 2026-09-25

**v1.0.57 的收尾：拖动读数不再只报一条（同日多值全部报出）；并按用户要求撤掉小图下那行「同日多条数值」说明。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.57 全部内容。**

### 缺陷一：拖到 03-13 仍只读到 0.4

v1.0.57 已把同日的两条 CRP（36.33 与 0.4）**都画了出来**（图上是一段竖线），
但**拖动读数气泡仍只报一条**，且报的恰是较小的 0.4（用户实测：「手指拖动到 3.13 的时候还是显示 0.4」）。

根因：`nearestIndex` 找最近点用**严格小于**比较，命中同日**第一个**下标；
而同日多值在 `points` 里按数值**升序**排列 —— 于是永远报到较小的那条。

**这说明「把图改对」不等于「把读数也改对」**：一个 x 对应多个 y 之后，所有「先用 x 定位、再取第 i 个点」
的消费方都得同步改，否则会留下「线画对了、读数还是错的」这种一半对一半错的混合状态。

修法：新增纯函数 `sameDateIndices(points, index)`，一次取出**该日的全部下标**，
高亮（该日每个值各画一个圆点）与读数都不再只报一条；气泡文案由纯函数 `selectionText` 生成，
同日多值**全部列出且从大到小**——与图上竖线自上而下一致，偏高的异常值先被看到。

### 缺陷二：小图下那行说明破坏整体性

v1.0.57 在化验小图下加了一行「有 N 个日期存在多条不同数值（均已画出）」。
但那些值**本来就已经全部画出来了**——图上一段竖线已把话说清楚；
再挂一行文字只会把该格撑高、与左侧「血沉」格不齐，破坏 2 列小多图的整齐（用户实测反馈）。

故撤掉该文案，并删除只服务于它的 `LabTrend.conflictDates` 与字符串 `report_lab_same_date_conflict`。
`hasCaveat` 只保留「有数据被排除在外」（单位认不出 / 缺失）——那才是**图上看不出来**、必须说明的情况。

**判据沉淀**：文字补注只应用于「图上看不出来的事」；能被图形本身表达的，就不要再写一遍。

### 验证

- 单测 **394 条全过，0 skipped**（389 + 5）。新增 5 条覆盖两个新纯函数：
  `same date indices returns every point of that day`、`same date indices handles empty list and out of range index`、
  `selection text lists every value of the day largest first`、`selection text stays a single value when the day has one point`、
  `selection text shows the full date across year boundary`。
  `LabTrendTest` 相应去掉 `conflictDates` 断言，回归锁仍锁定「36.33 与 0.4 两个值都必须在图上」。
  （气泡文案断言刻意避开小数分隔符，防止 locale 差异造成假红。）
- `aapt dump badging` 核实 `versionCode=63 / versionName=1.0.58`；release APK 验签
  SHA-256 `38CA80A6…012D7D`，与历史版本一致，可覆盖升级。

## [v1.0.57] — 2026-09-24

**真正的修法：同日多值不再「取一条」，全部画出；并按用户要求移除 hs-CRP。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.56 全部内容。**

### 前两版为什么没修对

用户反馈「3.13 的数据 C反应蛋白明显是 36.33，折线图里却不是」。
- v1.0.54：把 **hs-CRP** 并入 CRP 序列 → 猜错方向（真正原因是同日有**两条 CRP**）。
- v1.0.56：把 hs-CRP 拆成独立指标 + 加了「同日不同值」计数提示。**提示确实生效了**
  （用户截图里出现了「同日有 1 条不同数值，已取最近录入的一条」），
  但**数值仍然是 0.4** —— 因为 v1.0.54–v1.0.56 一直沿用同一条规则：
  「同一日期保留 `recordedAt` 最新的一条」，而那一版选中了 0.4、丢掉了 36.33。

**根子在于：「从多条里挑一条」这个动作本身就是错的。** 无论挑哪一条，都可能与用户手上的
化验单不一致；而用户既不知道该日有两条记录，也无从判断我们挑了哪条。加提示只解决了
「看不出来」，没解决「数值仍然是错的」。

### 修法

- **同日多值全部画出，一个不丢**：`LabTrends.buildOne` 去掉「取其一」，
  同一日期出现多个不同数值时**全部保留**（完全相同数值仍只留一个——同 x 同 y，无信息损失）。
  图为在同一横坐标上表现出一段竖线，用户一眼能看出「这天有两条记录」。
  **要不要清理重复记录是用户的数据决定，不由我们替他做。**
- `LabTrend`: `sameDateConflict`（条数）改为 `conflictDates`（**日期数**），文案相应改为
  「有 N 个日期存在多条不同数值（**均已画出**）」——语义从「我们丢了 N 条」变成「这天有多个值」。
  参考上限仍取该日最新一条自带的 `refHigh`（只用于画阈值线，不参与取值）。
- **移除 hs-CRP**（用户要求「hs-CRP 不要」）：`LabIndicator.HSCRP` 与 `HSCRP_HIGH` 一并删除，
  CRP 别名表**不含**任何「超敏 / hs-CRP」写法 → 这类记录**不参与任何趋势**（既不混进 CRP，也不单独成格）。
  `LabIndicator` 只剩 ESR 与 CRP 两项，`alwaysShow` 参数随之删除（无使用者）。

### 验证

- 单测 **389 条全过，0 skipped**（390 → 先删 hs-CRP 相关 2 条、再加 1 条）。
  **回归锁直接用用户那组真实数据**：`同日两条不同 CRP 全部画出 36点33 不会再被顶掉`——
  同一日期 CRP 36.33 与 0.4 两个值都必须在图上、`conflictDates == 1`、阈值取单据自带的 6。
  另加：`同日多条不同值全部保留 并计数冲突日期`、`同一天重复录入同一个值合并为一个点`、
  `超敏 CRP 记录不参与任何趋势`。
- `aapt dump badging` 核实 `versionCode=62 / versionName=1.0.57`；release APK 验签
  SHA-256 `38CA80A6…012D7D`，可覆盖升级。

## [v1.0.56] — 2026-09-24

**修一处会画出错误数值的缺陷：hs-CRP 被并进 CRP，导致趋势图上 CRP 显示 0.4、而化验单上是 36.33。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.55 全部内容。**

### 缺陷（用户实测：图与化验单直接矛盾）

用户 2026-03-13 的化验单：**C反应蛋白(CRP) = 36.33 mg/L**（参考 0–6，偏高）。
而趋势页把该日画成 **0.4**，均值 0.4、超阈值 0/4 次——**CRP 的 36.33 根本没进图**。

**根因**：同一份 43 项化验单里通常**同时**有 CRP 与**超敏 C 反应蛋白（hs-CRP）**，
而 v1.0.54 把 hs-CRP 的写法并进了 CRP 序列。于是同一日期出现两条 CRP 记录
（36.33 与 0.4），按日期去重时**选中了 hs-CRP 的 0.4**。
hs-CRP 0.4 mg/L 属正常，躺在化验单折叠的「正常项」里，用户不易察觉——
**图与单据不一致却毫无提示**，正是本项目最忌讳的那类错误。

**这是一条设计错误，不是实现失误**：hs-CRP 与 CRP 是**同一蛋白的不同检测**，
但量级差约一个数量级（炎症期 CRP 36.33 vs hs-CRP 0.4），
「同一个蛋白」不等于「同一个检测」——**量级不同的两项永远不要合并成一条序列**。

### 修法

- **hs-CRP 独立成第三项指标**（`LabIndicator.HSCRP`，`超敏C反应蛋白`）：CRP 的别名表
  移除全部「超敏 / hs-CRP」写法，HSCRP 单列自己的写法；两者**互不匹配**（单测双向锁定，
  否则同一行会被画两遍）。阈值各取自己那份化验单的 `refHigh`（本例 CRP 6、hs-CRP 1）。
- **二级指标只在有数据时占格**：新增 `LabIndicator.alwaysShow`，ESR / CRP 恒占位（让用户知道
  该功能存在），hs-CRP 只在真有记录时才出现，避免给不测这项的人留一个永久空格子。
- **同日冲突不再静默丢弃**（安全网）：同一指标同一天若出现**不同数值**，新增
  `LabTrend.sameDateConflict` 计数，UI 显示「同日有 N 条不同数值，已取最近录入的一条」。
  值相同的重复录入不计（无信息损失）。这条专治「悄悄取其一」这一类问题。
- `LabResultDao.allOrdered()` 的排序补 `recorded_at, id`，让同日多条的选择**可复现**。

### 验证

- 单测 **390 条全过，0 skipped**（386 → +4）。**回归锁直接用用户那组真实数据**：
  `同日 CRP 与超敏 CRP 各归各的 不会互相顶掉`——同一日期 CRP 36.33 + hs-CRP 0.4，
  断言 CRP 序列是 `[36.33]`、hs-CRP 序列是 `[0.4]`、阈值分别 6 与 1、且都不算冲突。
  另加：`超敏C反应蛋白自成一项 绝不再并入常规 CRP`（双向）、`超敏 CRP 是二级指标`、
  `同一天重复录入同一个值不算冲突`、`同一天多条…并如实计数冲突`。
- `aapt dump badging` 核实 `versionCode=61 / versionName=1.0.56`；release APK 验签
  SHA-256 `38CA80A6…012D7D`，可覆盖升级。

## [v1.0.55] — 2026-09-24

**修 v1.0.54 炎症指标的四问题：化验不再套 7/30/90 天窗口、识别「红细胞沉降率测定」等真实写法、空格子文案与标题截断。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.54 全部内容。**

### 用户实测反馈（两个）

1. **抽血化验不该按 7/30/90 天画**——「我是隔三个月验血一次」。
   确实：默认 30 天窗口下，季度化验的项目**几乎永远是空的**（或只有一个点），
   而用户真正想看的是「这一年几次化验的趋势」。
2. **ESR 识别不到**——复诊管理 → 化验里存的名字是**「红细胞沉降率测定」**，
   而 v1.0.54 的别名表只有「红细胞沉降率」，于是**一个点都认不出来**。

### 修法

- **化验不设日期界**：`ReportRepository.trends` 改调 `LabResultDao.allOrdered()`，
  `LabTrends.build(rows)`（窗口参数改为**可选**，`null` = 不设界）。
- **两套独立的时间轴**（这是上一条的必要配套）：化验几个月一次、日常指标每天/每周一次，
  采样频率差 1~2 个数量级，**放在同一根轴上必然一方被压扁**
  （化验挤成右侧一个点，或日常指标压成左侧一条线）。故日常 6 格共用一个轴（跟随 7/30/90 天），
  炎症 2 格单独一个轴（展示全部记录）。两区各有自己的时间轴说明行。
- **名称识别改为「有界变形 + 命中别名表」**：先归一（大小写 / 全角括号 / 空白），
  再逐层剥掉尾限定词（`测定`/`定量`/`检测`/`检验`/`检查`/`试验`/`法`）与去括号，
  逐个形态去比别名表。**仍然不是自由 `contains` 匹配**——配错（把别的指标画进来）比漏配危险得多。
  **教训：靠枚举写法永远会漏**（v1.0.54 枚举了「血沉测定」却漏了用户真实数据里的
  「红细胞沉降率测定」），要用有限规则覆盖整类变化。
- **空格子文案按分组给**：v1.0.54 把「暂无化验数据」写死在格子组件里，
  于是**收缩压 / 心率**这些非化验指标的空格子也在说「暂无化验数据」（截图可见）。
  改为由调用方传入（日常用「暂无数据」，化验用「暂无化验数据」）。
- **格子标题不再被挤成省略号**：格子窄，「C反应蛋白 CRP」+ 右侧数值会截成
  「C反应蛋白 C...0.4 mg/L」。格子里只显示中文名，英文缩写放到**展开后的大图标题**与无障碍描述里。

### 验证

- 单测 **386 条全过，0 skipped**（381 → +5）：
  新增「尾限定词/括号的有限变形都能匹配」（11 种写法）、「不相关指标带限定词也不会被误配」、
  「变形集合的边界行为」、「不传窗口时取全部记录」、「红细胞沉降率测定与其它真实写法都能成图」。
- `aapt dump badging` 核实 `versionCode=60 / versionName=1.0.55`；release APK 验签
  SHA-256 `38CA80A6…012D7D`，可覆盖升级。

## [v1.0.54] — 2026-09-24

**趋势页方案 C：8 个指标压成 2 列小多图同屏（共享时间轴），并新增 ESR / CRP 客观炎症指标。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.53 全部内容。**

### 为什么做这个

趋势页原本 6 个指标各占一张大图，要滚很久才能对「这几周是不是一起动的」有个大概印象——
而那恰恰是趋势页最该回答的问题。更关键的是**炎症指标根本没进趋势页**：
ESR / CRP 一直存在 `lab_results` 里，却是强直随访最该看的客观指标，
此前只能在复检记录里逐条翻。

### 小多图（2 列同屏）

- 6 个原有指标 + 2 个炎症指标，共 8 格同屏；每格保留**末值、阈值虚线、逐点标记**。
- **共享时间轴**（本方案成败所在）：窗口由**全部序列日期的并集**算一次、全格共用，
  相对坐标按 `(日期 − 窗口起) / 窗口长度` 定位。若各格按自己的数据范围铺开横轴，
  各格 0%–100% 对应的日期就不同，「同一时间点上下对齐着看」这个前提直接失效——
  **而图画出来依然很好看**，属于本项目最忌讳的那类「静默说谎」。
- 左槽只标「上界 / 下界」两个数（小图不标全刻度）。
- **代价与补偿**：小图不能拖动读数。为不丢 v1.0.45 的能力，**点任一格展开成大图**
  （原 `TrendChart`，含拖动读数与读数摘要）。

### 新增炎症指标（ESR / CRP）

- 新 `domain/LabIndicator`：**指标目录 + 名称归一 + 单位换算**。
  此前 `lab_results.test_name` 是自由文本、`observeTrend` 是精确等值匹配，
  于是 `"血沉(ESR)"` 与 `"ESR"` 会变成两条互不相干的序列。
  归一处理大小写、全角括号、中英文空格；**刻意不做模糊匹配**——
  宁可漏配（表现为「暂无数据」）也不要配错（把别的指标画进来）。
- 新 `domain/LabTrend`：`lab_results` 行 → 序列的纯函数。三类容易静默出错的口径都在这里挡住：
  - **单位**：CRP 的 `mg/dL` 按 ×10 换算成 `mg/L`（不换算会凭空多出一次「骤降」）；
    认不出的单位**不纳入**并**计数**；单位缺失的按规范单位计也**单独计数**——
    两种计数都会显示在图下（「另有 N 条…未纳入」），绝不让人把「图上没有」读成「没测过」。
  - **窗口**：闭区间过滤；只有文字结果（无数值）的行不生成点。
  - **同日多条**：只留 `recordedAt` 最新的一条（重复抽血 / 重复导入）。
- 阈值：优先用**化验单自带的 `refHigh`**（取最新一条非空），否则回退
  `ClinicalThresholds.ESR_HIGH / CRP_HIGH`。界值随实验室、性别、检测方法而变
  （超敏 CRP 的界值远严于常规 CRP），用死值判「超标」会把正常结果标成异常。
- 炎症指标的**值域**独立（各格各自量程），与共享横轴不冲突。

### 验证

- 单测 **381 条全过，0 skipped**（348 → **+33**）：指标名归一（该认的 12 种写法 / 不该认的 8 个近似名 /
  **断言不做模糊匹配**）、单位换算（含 `mg/dL`→`mg/L`、大小写与结尾点）、认不出与缺失单位分别计数、
  窗口闭区间、同日去重、升序输出、`refHigh` 优先级与兜底、共享窗口并集（含脏日期）、
  窗口相对坐标（含单日窗口除零、跨月、越界夹紧）。
- `aapt dump badging` 核实 `versionCode=59 / versionName=1.0.54`；release APK 验签
  SHA-256 `38CA80A6…012D7D`，可覆盖升级。

## [v1.0.53] — 2026-09-24

**S1 落地：提醒链第一次有了自动化回归测试（Robolectric + `AlarmManager`）。S1b 手脚势测试已实测证伪、不予落地。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.52 全部内容。**

### 背景：为什么提醒链一直没有测试

`ReminderScheduler` 的全部行为都落在 `AlarmManager` 上，而纯 JVM 单测
（`isReturnDefaultValues = true`）下 `android.*` 是空实现——闹钟排了没排、排了几次、
有没有被清掉，**一个字都验不了**。于是 A1（开机后误提醒）、N1（开机广播漏传 `doneRefs`
导致已服药槽位仍排升级提醒）这类缺陷只能靠真机发现。S1 就是补上这一层。

### 落地内容

- **引入 Robolectric 4.13**（仅测试期依赖）。已确认其 instrumented `android-all(API 34)`、
  `shadows-framework`、`androidx.test:monitor` 等全部命中本机 Gradle / Maven 缓存，可离线跑。
- **`ReminderSchedulerTest`，9 条**，断言「闹钟触发时刻集合」这一对外唯一可观察效果：
  未来 7 天各排首次提醒 / 今日已过点未打卡**会**重建 +30 与 +60 / 今日**已打卡**的槽位
  **不再**重建（N1 回归锁）/ 未到点的槽位不排升级重查 / 重复重排幂等（不累积）/
  `cancelAllFuture` 能**精确清空** `rescheduleAll` 排出的全部闹钟（取消-重建对称性）/
  停药显式取消后不留残留（R6）/ Q2W 注射药只在注射日排 / `slotRef` 维度正确。
- **`rescheduleAll` / `cancelAllFuture` 增加可注入的 `now` / `today` 参数**（均有默认值，
  对生产调用方零影响）：本方法的可观察效果完全由「现在」决定，而 Robolectric **改不动
  `java.time` 的挂钟**（`ShadowSystemClock` 只影响 `SystemClock`，实测 `advanceBy` 后
  `LocalDateTime.now()` 不变）。注入「现在」后测试可在**任何时刻**运行且结果一致——
  这与 `ScheduleCalc.slotsFor(med, date)` 显式传日期的既有风格一致。

### 单测 348 条全过（339 → +9）

### S1b（滑杆手势回归）——**已实测证伪，不予落地**

原计划用 Robolectric + `compose-ui-test` 真实派发触摸事件，锁住「拖动彻底失效」
（横跨 v1.0.17–v1.0.46 共 29 个版本）那类手势缺陷。写完 4 条断言后**3 条失败**，
于是做了两个探针来区分「应用缺陷」与「环境假红」：

| 探针 | 结果 |
|---|---|
| 最小 `pointerInput` 盒子能否收到注入的 down | ✅ 收到（`downs>0`）→ 本环境**能**注入触摸事件 |
| **裸 M3 `Slider`**（无 `ScoreInput` 包装、无祖先旁听）能否被拖动 | ❌ 拖不动（`v` 恒为 0） |

**结论**：Robolectric 能注入触摸，但**驱动不了 M3 `Slider` 的拖动**，与 `ScoreInput`
的写法无关——那 3 条失败是**环境假红**，**不能**据此判定应用缺陷。故 S1b 不落地，
并在 `build.gradle.kts` 就地记明原因，避免后人重蹈。**滑杆手势仍只能真机验证。**

### 注意（需真机确认）

本版改动了提醒调度的生产代码（只加了有默认值的参数，行为应完全不变）。
请重点确认**提醒仍然照常触发**：打卡一条药、进药单改一支药的时刻，
然后确认到点提醒与 +30 分钟升级提醒都正常。

## [v1.0.52] — 2026-09-23

**「计划用药时间」改用真正的时间选择器（不再给固定候选），且始终显示当前已设时刻。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.51 全部内容。**

### 背景

v1.0.51 给注射类补上了「计划用药时间」，但用的是一排固定候选 chip
（06:30 / 08:00 / 12:00 / 18:00 / 21:00）+ 一个「自定义 HH:mm」输入框。用户反馈两点：

1. **不要固定候选，要一个单独的时间选项**；
2. **编辑已有药品时要能显示当前设置的时间点**——第 2 点其实是旧实现的一个真实缺陷：
   当前值是用 chip 的**选中态**表达的，只要存的时刻**不在那 5 个候选里**（如 07:30），
   编辑页上**没有任何 chip 被选中**，用户看不到自己设过什么，也无从判断该不该改。

### 修复

- **改用 M3 `TimePicker`（24 小时制）**，点开即选任意时刻；固定候选 chip 与
  「自定义 HH:mm」输入框一并删除（`med_custom_time` 字符串已无引用，随之移除）。
- **当前时刻始终以文本显示**：注射类只有一行（点它即改，`08:00` 这样的值直接看得见）；
  口服可多选，已选时刻逐个列出——**点它改、点 ✕ 删，另有「添加时刻」**。
- **选择器初始值 = 该行当前已设时刻**，新增 `ScheduleCalc.timeParts()` 容错解析
  （`07:30` 这类不在候选里的值当然能显示；脏数据 `25:99` 则夹回默认，不让 `TimePicker`
  收到 25 点 / 99 分）。
- **统一默认时刻为唯一常量** `ScheduleCalc.DEFAULT_PLAN_TIME`：此前表单默认写 08:00、
  而 `slotsFor` 兜底 09:00，两者不一致——编辑一支没存过时刻的老药时，表单显示的
  并不是它实际生效的时刻。现两处共用同一常量（值取 09:00，即原 `slotsFor` 的兜底）。

### 验证

- 单测 **339 条全过**（336 → +3：`timeParts` 如实解析任意已设时刻 / 解析不了与越界回退默认 /
  默认时刻本身合法，其中第一条即本次缺陷的回归锁）。
- `aapt dump badging` 核实 `versionCode=57 / versionName=1.0.52`；release APK 验签
  SHA-256 `38CA80A6…012D7D`，可覆盖升级。

### 注意（需真机确认）

`TimePicker` 的**表盘**需要约 256dp 宽，放在 `AlertDialog` 里是官方推荐用法，
但在**很窄的屏幕**（≤320dp）上可能偏挤。请在真机上确认表盘完整可见、可拖动；
若确实偏挤，下一版改为底部弹层承载（弹层是整屏宽）。

## [v1.0.51] — 2026-09-23

**注射类药品补上「计划用药时间」（此前既设不了、也看不到）；口服那个字段改名，便于找到。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.50 全部内容。**

### 背景：用户问「计划用药时间在哪部分？我添加药品也没见到」

排查后确认这是**两个叠加的问题**，用户的感受是准确的：

1. **注射类药品根本没有「计划用药时间」入口**。添加/编辑药品表单里，时刻选择只在
   `route == "oral"` 分支中渲染；选「注射」后，表单只给「注射周期 + 周期锚点日期」
   （且仅 Q2W / 自定义周期才有），或一句说明。而 `buildMed()` 对注射仍会写
   `takeTimes = times.take(1)`——`times` 是表单默认值 `["08:00"]`，**用户从未见过它**。
   于是每一支注射药的计划时刻都被静默固定为 **08:00**。
2. **该时刻在全应用都无处可见**。今日卡的 chip 显示 `PlanSlot.label`，而注射槽位的
   label 被写死为「注射」（口服则是时刻本身），所以卡片上只有一个「注射」标签；
   药单行也只显示频次 + 「· 注射」。结果：**计划时刻只参与「是否晚点」的计算，从不显示**。

另外，注射表单里那句说明写的是「默认 09:00 提醒」，但实际生效的是 08:00（表单默认值），
**文案与行为不一致**——按说明去找也找不到能改 09:00 的地方。

### 修复

- **注射类新增「计划用药时间」**：把口服的时刻选择器抽成共用组件 `PlanTimePicker`，
  注射分支同样渲染（放在周期参数之后）。口服可多选（一天多次），**注射单选**——
  一针只有一个时刻，且单选态下点「已选中」的时刻**不做取消**，避免退化成「零个时刻」
  后 `take_times` 变 null、计划时刻静默回退到 09:00。
- **字段改名**：`服药时刻（本地提醒时刻）` → **`计划用药时间（到点提醒）`**。
  用户找的是「计划用药时间」这个词，原来的名字里没有它。
- **注射槽位 label 改为计划时刻**：今日卡上直接显示 `08:00` 这类时刻，
  与口服卡片一致；「注射」二字由卡片上原有的给药途径 chip 承担，不再重复。
- **修正不实文案**：「默认 09:00 提醒」→「提醒时刻取上方『计划用药时间』」。
- 顺带：自定义时刻的校验由 `\d{2}:\d{2}` 改为 `ScheduleCalc.TIME_PATTERN`（合法 00:00–23:59）。
  原来会放行 `25:99`——它被加进「已选时刻」看起来生效了，存库后又被 `takeTimesOf` 过滤掉，
  **用户以为设了时刻，其实那个槽位根本不存在**，且毫无提示。

### 验证

- 单测 **336 条全过**（332 → +4：注射槽位标签 = 计划时刻（Q2W 自定义时刻 / 无时刻回退 /
  BIW 两针）/ 口服槽位标签同为计划时刻，其中第一条即本次缺陷的回归锁）。
- `aapt dump badging` 核实 `versionCode=56 / versionName=1.0.51`；release APK 验签
  SHA-256 `38CA80A6…012D7D`，可覆盖升级。

### 对既有数据的影响

已存在的注射药，其 `take_times` 仍是当初被静默写入的 `["08:00"]`（**没有丢数据**），
现在可以直接在编辑页看到并修改它。若不改，行为与之前完全一致。

## [v1.0.50] — 2026-09-23

**修复今日页「已服」后面显示一串数字（如「已服 19981」）。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.49 全部内容。**

### 缺陷

今日页已服药卡片上写着「**已服 19981**（晚于计划 30 分钟以上）」——`19981` 不是任何有意义的值，
它就是**小数秒的数字**被当成时刻显示了出来。

**根因**：`nowIso()` 用 `DateTimeFormatter.ISO_LOCAL_DATE_TIME` 写库，该格式在
**纳秒非零时会追加小数秒**，于是 `taken_at` 的串长在 19 / 23 / 26 之间浮动：

| 实际时刻 | 存库串 | 旧实现 `takeLast(5)` |
|---|---|---|
| 22:31:15.000000000 | `2026-09-23T22:31:15` | `31:15` ✅ |
| 22:31:15.019981 | `2026-09-23T22:31:15.019981` | `19981` ❌ |
| 22:31:15.199 | `2026-09-23T22:31:15.199` | `5.199` ❌ |

而展示侧是 `stringResource(med_taken_prefix) + takenAt.takeLast(5)`——**从串尾截 5 个字符**
来「取 HH:mm」。串长一旦浮动，截到的就是小数秒。已用 JDK 实测复现：
`LocalDateTime.of(2026,9,23,22,31,15,19981000).format(ISO_LOCAL_DATE_TIME)` →
`2026-09-23T22:31:15.019981` → `takeLast(5)` = **`19981`**（与截图完全一致）。

因为 `LocalDateTime.now()` 的纳秒几乎从不为 0，这个显示**长期就是坏的**，只是不报错、不影响逻辑，
所以一直没被发现（`isLate` 走的是 `LocalDateTime.parse`，解析正确，所以「晚于计划 30 分钟以上」是对的）。

### 修复

新增 `ScheduleCalc.hhmm(iso)`：**解析**后再格式化成 `HH:mm`，解析不了返回 null；
今日页改用它，且解析不出时刻时不再留下悬空的「已服 」前缀。

顺带把 `isLate` 里的 `java.time.LocalDateTime` 全限定名改为已 import 的短名（同文件内一致）。

**判据（已写入交接文档 §7）**：凡是要从 ISO 时刻串里取「时刻」，
必须**解析**或**从头截**（`take(16)` 取到分钟），**不能从尾截**——
`ISO_LOCAL_DATE_TIME` 的串长不固定。全库排查确认：其余取用点
（`WellnessScreen` 的 `take(16)`、`BackupScreen` 的 `take(19)`、`AttachmentPath` 的 `take(10)`）
都是**从头截**，安全；`TrendChart` 的 `takeLast(5)` 作用于纯日期串（无小数秒），也安全。

### 验证

- 单测 **332 条全过**（328 → +4：`hhmm` 秒精度 / 带小数秒（6·3·9 位）/ 前导零 / 非法输入，
  其中带小数秒那条即本次缺陷的回归锁）。
- `aapt dump badging` 核实 `versionCode=55 / versionName=1.0.50`；release APK 验签
  SHA-256 `38CA80A6…012D7D`，可覆盖升级。

## [v1.0.49] — 2026-09-23

**用药记录可手动修正；注射部位改显示中文。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 ~ v1.0.48 全部内容。**

### 新增 1：用药记录里可以改（记错了手动修正）

v1.0.48 刚把「用药记录」做出来，但那是**只读**的——记错一条（比如明明是跳过却记成了已服、
注射部位选错）就只能将错就错。本版每条记录右侧加铅笔图标，可改：

- **服药状态**：已服 / 部分 / 跳过（此前 App 从不写「部分」，只有报表在读它，这次给了写入入口）；
- **原因**（状态为部分 / 跳过时出现，单选，含「其他 + 补充说明」）；
- **注射部位**（该药是注射类且状态为「已服」时出现）；
- **备注**。

**归属日与计划时刻是只读的**，弹层里明确写了原因：`(date, med_id, slot_key)` 是唯一索引，
改它们等于换一条记录，而 `upsert` 是 REPLACE 语义——**撞键会静默删掉被撞的那条**，
等于把用户的另一条记录吃掉。

### 新增 2：注射部位显示中文

记录里的注射部位此前显示的是**存库值**（`thigh_l`、`abdomen_r` 这种英文键），
因为「键 → 中文」这层映射只存在于「今日打卡」的部位选择器里（`TodayScreen` 的私有 `injSites()`），
药单看不到它。

现收拢为 [InjSite] 枚举（`key` = 存库值，`label` = 中文），选择侧与展示侧共用一份映射；
随之删掉了 `med_site_*` 这 6 条字符串资源（已无引用）与那个私有函数。
未知键（老数据 / 手工导入）回退显示原始字符串，**不猜成某个部位**——猜错等于替用户改了注射部位。

### 顺带：把「编辑」的不变量抽成纯函数

编辑是最容易破坏数据不变量的入口：把「跳过」改成「已服」若不把原因清掉，
报表里就会出现「已服 + 原因=遗忘」这种自相矛盾的行；反过来把「已服」改成「跳过」却不填原因，
就会出现一条无原因的跳过（违反红线三）。两者都会污染依从率口径。

故新增 `domain/MedLogEdit`，把「已服不留原因 / 部分·跳过必填原因 / 部位仅已服有意义」
写成纯函数，弹层只负责收集、不自己发明规则；保存按钮也据此禁用（没选原因就不给存）。

### 验证

- 单测 **328 条全过**（315 → +13：编辑不变量 9 条 + 注射部位映射 4 条，
  含「存库键稳定性」的回归锁——改了键历史记录就再也映射不到中文）。
- `aapt dump badging` 核实 `versionCode=54 / versionName=1.0.49`；release APK 验签
  SHA-256 `38CA80A6…012D7D`，可覆盖升级。

## [v1.0.48] — 2026-09-23

**药单新增「用药记录」与「已停用药品」——把此前查不到的用药流水补上。**

⚠️ **无数据库结构变更**（仍为 Room v15，只新增只读查询），可覆盖安装。
**含 v1.0.44 / v1.0.45 / v1.0.46 / v1.0.47 全部内容。**

### 背景：药品此前看不到「流水」

补剂早就能逐条回看（营养页点某个补剂 → 近 90 天服用记录），**药品却只能看报表汇总**：
看不到「哪天哪一次打了没有、跳过的原因是什么」。而药单只列**在用**药品，一停用就查无此药，
停用时填的原因也没地方回看。本版补齐这两块。

### 新增 1：点药名 → 「用药记录」弹层

- 药单里点任一条药（含已停用的）→ 弹出近 **90 天**逐条记录，倒序：
  **日期 + 状态（已服 / 部分 / 跳过）+ 计划时刻 + 注射部位 + 跳过原因 + 备注**；
- 顶部给出该药 90 天**依从率**与完成/部分/跳过拆分，配色阈值与报表同一套（90 / 70）；
- 状态「跳过」用**中性色**而非红色——遵医嘱暂停不算「错误」，不该报警；
- 药名后带一个历史图标作可点提示（否则「点药名能看记录」完全不可发现），
  并给 `clickable` 设了 `onClickLabel`，读屏会念出「查看用药记录」。

### 新增 2：药单底部「已停用药品」折叠区

- 显示**停药日期 + 停药原因 + 备注**（原因取自 `medication_changes` 的 stop 记录——
  它不在 `medications` 表上，那里只有 `is_archived` 一个布尔）；
- 点任一条同样可打开该药的用药记录（归档不改写历史日志，所以停用前的流水能查全）；
- 默认收起；**无归档药时整段不显示**（「已停用（0）」只是噪声）；
- 该区放在列表层级而非「在用」分支内——**全部药都停用时它仍要显示**，
  否则停药后就再也找不到那条药了；
- 查不到停药变更记录时只写「停用原因无记录」，不臆测原因（老数据 / 恢复的旧备份）。

### 顺带：把依从率公式收拢成唯一实现

「依从率 =（完成 + 部分×0.5）÷ 已打卡数」这句此前在 `ReportRepository` 内联了 **4 遍**
（概览的用药与补剂、周月报的用药与补剂），本次药单又要第 5 遍——同一指标写在多处必然漂移
（改一处忘一处，两个页面给出不同百分比）。现收拢为 `domain/AdherenceCalc`，报表四处一并改用它。

口径未变：只在**已打卡**的槽位上计算（未打卡不计入，不惩罚漏记）；部分完成按 0.5 计；
**无打卡时返回 0 而非 100**（「没有记录」不能被显示成「完全依从」）。

### 验证

- 单测 **315 条全过**（305 → +10：依从率与汇总口径，含「与收拢前内联公式逐例对齐」的回归锁）。
- `aapt dump badging` 核实 `versionCode=53 / versionName=1.0.48`；release APK 验签
  SHA-256 `38CA80A6…012D7D`，可覆盖升级。

### 过程中踩到并已修掉的两个编译期错误（都是真问题，不是风格问题）

1. **同名遮蔽**：新对象命名为 `Adherence` 时，`ReportRepository` 内部的嵌套 `data class Adherence`
   （汇总 DTO）会**遮蔽**它，导致仓库里 `Adherence.ratePct` 解析失败。改名 `AdherenceCalc`
   （后缀风格与既有 `ScheduleCalc` 一致），并把原因写进该对象的 KDoc，避免后人再踩。
2. **`Modifier.weight` 越域**：把行内容抽成独立 composable 后 `RowScope` 不在作用域内，
   `Modifier.weight(1f)` 编译失败。改为 `RowScope.ArchivedRow` / `RowScope.MedicationLogRow` 扩展。

### 教训

- **同名遮蔽是静默的**：`import` 不会报冲突，只是让调用点解析到另一个类型——错误信息
  （「Unresolved reference 'ratePct'」）指向成员名而不指向遮蔽本身，容易误判成「新文件没编译」。
  给新类型起名前，先 `grep` 一下同名符号是否存在（含嵌套类）。
- **抽 composable 会丢掉作用域**：`weight` / `align` / `matchParentSize` 这些
  `RowScope` / `ColumnScope` 成员，一旦把内容搬进独立函数就失效——需要把函数声明成作用域扩展，
  或者保留内联。这也解释了为什么补剂那套历史是内联写的。

## [v1.0.47] — 2026-09-22

**修复打分滑杆「完全无法拖动」（v1.0.17 引入，已存在 29 个版本）。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 / v1.0.45 / v1.0.46 全部内容。**

### 缺陷

临床评分滑杆（BASDAI 自评、症状与自评里的 0–10 打分）**横向拖动完全无反应**，
只能靠 +/− 按钮或点一下轨道改值。

**根因**：v1.0.17（`d546494`，提交信息为「BASDAI滑杆0直选（旁听手势）」）为了修「点按落在当前值
上不回调」，在滑杆**同级**叠了一层 `matchParentSize()` 的透明覆盖层并挂上 `pointerInput`。
但 Compose 的命中测试规则是——**同一层级上只有 z 序最高的可组合项算命中**
（[官方文档·事件调度和点击测试](https://developer.android.google.cn/develop/ui/compose/touch-input/pointer-input/understand-gestures)）：

- 覆盖层（后绘制 → z 序更高）**独占了命中**，滑杆自身**收不到任何指针事件**，拖动因此彻底失效；
- 覆盖层自己只处理点按（判定「位移小于阈值」才提交），拖动它什么也不做 → 拖了等于没拖；
- 点按之所以一直正常，是因为覆盖层自己实现了点按 → **这正是缺陷潜伏 29 个版本未被发现的原因**；
- 原注释里「从不 consume，所以与滑杆互不干扰」的前提是错的：**消费与否发生在命中测试之后**，
  没被命中就谈不上消费。

### 修复（方案 B：把旁听手势从「同级覆盖层」改为「祖先旁听」）

- **删除同级透明覆盖层**，滑杆恢复为父 `Box` 的直接子项 → 拖动恢复（子节点正常收到事件）。
- **点按旁听改挂在滑杆的父 `Box`（祖先）上**：祖先与子节点同处一条命中链，
  子节点先处理事件，父节点只旁听、**从不 consume**，这才是旁听手势的正确写法。
- 旁听只补 M3 滑杆**不产生任何回调**的那一种情形（点按落在当前值上，`dispatchRawDelta` 值相等
  即丢弃），即落点换算值恰等于当前值时才显式提交，用于把该题标记为已作答。
  落点值不同时 M3 自带的点按跳转已经提交过，此时不再写第二次——避免与 M3 的坐标换算打架
  （两者对同一点的换算可能差一格，重复写会造成「点拇指却跳一格」）。
- 顺带修掉原旁听逻辑的一处判定缺陷：拖动判定从「逐事件位移 > 触摸阈值」改为
  **「相对按下点的累计位移 > 触摸阈值」**——慢拖时单个事件的位移可能始终小于阈值，
  旧判定会把拖动误判成点按。

### 关于 M3 滑杆「点按跳转」的核实（不靠猜）

反编译本地 material3 **1.3.0**（BOM 2024.09.03）确认：

- `sliderTapModifier(Modifier, SliderState, MutableInteractionSource, boolean)` **存在** →
  滑杆自带点按跳转，删掉覆盖层不会丢「点一下改值」的能力；
- 但 `SliderState.valueFromOffset` 与 `rememberSliderState` **不是公开 API**
  （反编译仅见 `getCoercedValueAsFraction$material3_release` 等 internal 成员），
  因此旁听层无法复用 M3 的精确换算，只能用「按宽度比例换算 + 仅补 M3 不响应的情形」这一公开 API 方案。

### 已知残留（可接受，且有兜底）

点按位置恰落在「本层比例换算」与「M3 轨道换算」相差一格的窄带上、且 M3 恰好算出当前值时，
该次点按无动作（需再点一次）。0 / 满分两端不受影响——v1.0.18 起「无 / 最严重」两个标签可点，
是 100% 可靠的入口。

### 验证

- 单测 **305 条全过**（本缺陷属手势命中行为，纯 JVM 单测覆盖不到；见下「待办」）。
- `aapt dump badging` 核实 `versionCode=52 / versionName=1.0.47`；release APK 验签
  SHA-256 `38CA80A6…012D7D`，可覆盖升级。
- **待办**：补一条 Compose UI 回归测试（Robolectric + `performTouchInput { swipe() }` 断言滑杆值
  真的变化）。本次未落地——Robolectric 需在测试期联网下载 `android-all-instrumented` 大包，
  本机 `api.github.com` / Maven 当晚多次抖动，故先交付真机验证版，测试项记入 HANDOFF §8。

### 教训

- **「不消费事件」不等于「不干扰」**：Compose 的命中测试在事件分发**之前**完成，
  同级重叠时只有 z 序最高的可组合项进入命中链。想在别人的手势上「旁听」，
  必须挂在**祖先**（同处命中链）上，不能挂在**同级**覆盖层上。
- **覆盖层的隐蔽性来自「它自己也能用」**：覆盖层实现了点按，于是「点一下能改值」让缺陷看起来
  像「只是拖不动」。评估手势缺陷时要逐条列出**每种手势路径**（拖动 / 点按 / 长按 / 两端标签），
  而不是「能改值就算正常」。
- **潜伏期长 ≠ 改动新**：本缺陷横跨 29 个版本，只有 `git log -S` 定位到引入点才敢下结论；
  「我记得之前可以」是有效线索，但必须用提交历史坐实到具体版本。

## [v1.0.46] — 2026-09-22

**v1.0.44 / v1.0.45 的代码审查修复：v1.0.45 趋势图改造的 4 处缺陷 + 1 处竞态。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。**含 v1.0.44 / v1.0.45 全部内容，
两者（均为未验证预发布）请直接跳过本版。**

> 审查范围：v1.0.43（`b4dd74f`）已被第三轮审查报告逐条核验过，本轮审其后的全部增量——
> v1.0.44（N1–N3 / S3–S5 落地，核对无误）与 v1.0.45（趋势页改造，**4 处真缺陷全部在后者**）。

### 修复（均为 v1.0.45 引入的缺陷）

1. **拖动读数选错点**。X 轴改为按日期间隔定位后，`nearestIndex` 仍按「序号比例」映射——
   日期间隔不均时（如偏移 [0,1,2,20]），手指按在 60% 宽度处会选中画在 10% 位置的点，
   读数气泡跳到离手指很远的地方。改为与绘制**同一套日期定位**取最近点（新增 3 条回归单测）。
2. **入场动画期间末点数值提前出现**。折线从左到右扫出时，末点圆与数值气泡无条件绘制，
   会提前悬在终点位置。改为动画播完后（`visible >= points.size`）才画。
3. **阈值标签在量程边缘垂直溢出**。阈值恰为最大/最小值时标签会画出画布——旧 chip 实现有
   clamp，v1.0.45 重写时丢了，补回（`coerceIn(top, bottom - 字高)`）。
4. **`xAt` 对未排序日期无防御**。中段出现比末点更晚的日期会画到绘图区右边界之外
   （数据层目前均升序，纯防御性 clamp）。
5. **`setTrendDays` 过期响应竞态**。快速连点 7→30 天时，若 7 天查询后返回，会把图换成旧窗口
   数据而 chip 仍显示 30 天。查询返回后校验 `_trendDays` 未变才回写。

### 加固与清理

- **正则守卫补覆盖面告警**：`RegexLiteralGuardTest` 此前只认 `Regex("字面量")` 形态，
  出现 `.toRegex()` / `Pattern.compile` 会**静默漏检**。现改为大声失败（提示先扩展提取器），
  并修掉提取器把 `.toRegex()` 误当 `Regex(` 抓取的隐患。实测主源码当前零使用。
- 删除死资源 `report_activity_level`（v1.0.45 移除阈值 chip 文案后唯一引用即消失，全仓 0 引用）。

### 审查中核对无误的部分（未改动）

- v1.0.44：`doneSlotRefs` 唯一实现 + 无默认值、`KbSeedRefresh` 增量刷新判定（含 user_note
  保留与字段级比对）、`CrashLogger` 凭据脱敏、`VaultKeyStore` ABSENT 守卫、`BackupEngine.asNumber`——
  均与第三轮报告的建议一致，实现正确。
- v1.0.45：`dayOffsetsOf` 同日多点的堆叠行为**核实为安全**（`saveVitals` 同日仅保留最新一条，
  其余序列也均一日一行）；`niceScale` 预算下限 2 的数学依据成立（单测覆盖）。
- 预存问题（**不在本轮范围，仅记录**）：`setPeriodDays`（v1.0.38）存在与第 5 条同型的竞态，
  影响低（本地查询极快），未动。

### 验证

- 单测 **305 条全过**（新增 3 条 nearestIndex 回归：日期定位命中 / 无偏移回退 / 越界 clamp）。
- `aapt dump badging` 核实 `versionCode=51 / versionName=1.0.46`；release APK 验签
  SHA-256 `38CA80A6…012D7D`，可覆盖升级。

### 教训

- **「改了绘制定位，就必须同步改命中测试」**：X 轴换成日期定位后，拖动命中还停在序号映射——
  两套坐标系并存必然选错点。凡是「同一几何有两处消费」的，要么抽一个函数共用，要么在单测里
  把两者钉在一起。
- **重写比新写更容易丢细节**：v1.0.45 重写 TrendChart 时丢了旧实现的阈值边缘 clamp——
  重写前应先列出旧实现的**防御性分支清单**（coerce / clamp / fallback），逐条核对去向。
- **守卫类测试要防「覆盖面悄悄变窄」**：正则守卫只认一种构造形态，新代码用 `.toRegex()` 就
  完全绕过。守卫必须对「已知未覆盖的形态」大声失败，而不是假装看不见。

## [v1.0.45] — 2026-09-21

**趋势页改造（方案 A：精准修复）+ 时间范围 7 / 30 / 90 天切换。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。仅新增一个只读查询，不涉及迁移。

### 1. X 轴改为**按日期真实间隔**定位（此前在骗人）

旧实现按「第几个点」等距铺开（`i / (size-1)`），于是**「隔 3 天测一次」与「隔 3 小时测一次」
画出来一样长**——一条平坦的线可能只是这几周没记录，而不是病情平稳。
现在按各点相对首点的**天数偏移**定位；任一日无法解析为 ISO 日期时**回退等距**（不会因一行脏数据
整张图不出）。跨年、同一天多条记录都能正确处理。

### 2. 刻度数按**可用高度与实测字高**自适应

旧实现固定按 `(hi - lo) / 4` 取 4 段，与画布高度、系统字号都无关——矮画布或大字号下
5 个以上的刻度标签必然互相压叠。现在按「画布净高 ÷ (实测字高 + 间隙)」算出预算（2~5 段），
再从 nice 阶梯（1 / 2 / 2.5 / 5 / 10 × 10ⁿ）里挑满足预算的步长。

### 3. 画布高度确定化

`heightIn(min = chartHeight)` 改为 `height(chartHeight)`：不再依赖父级约束是否给足，
消除卡片里的大片不明空白（原实现的实际绘制高度会随父级约束浮动）。

### 4. 数据点可见 + 末点直接标数值

每点画标记、末点高亮并在旁边标出数值——**不拖动也能读到当前值**。
点过密时（相邻间距 < 3 倍点半径，如 90 天日更）自动只保留末点，避免圆点糊成一条粗带。

### 5. 阈值标签移出数据区

原先阈值 chip 画在绘图区**右侧、压着数据**。现在进入**左侧轴槽**（与 Y 刻度同列），
且其宽度参与轴宽计算；当某刻度与阈值同高时，让位给阈值标签（避免两层文字叠在一起）。
BASDAI 的语义（「阈值以上为高活动度」）由卡片副标题承担，轴上只留数值。

### 6. 图上方读数摘要行

新增「当前值 + 较首次变化」与「均值 · 超阈值 n/m 次」。方向**刻意不做配色**——
同一段组件既画 BASDAI 也画体重，「升」并不总是坏。

### 7. 时间范围 7 / 30 / 90 天切换

- 趋势页顶部固定一排 FilterChip（不随图滚走）；
- `ReportRepository.trends(rangeDays)` 窗口参数化，四个序列统一闭区间 `[to-(n-1), to]`；
- **顺手修了两处口径不一致**：体重原先用 `recent(60)` 取「最近 60 条」而与窗口无关
  （切到 7 天视图仍会带回更早数据）→ 改为按日期区间查询；BASDAI 原先 `.takeLast(12)`，
  90 天视图会被**静默截断**成 12 个点 → 取消该上限。
- 页面副标题去掉写死的「近 30 天」（该数字只对概览页成立，趋势页现在可切换）。

### 验证

- 单测 **302 条全过**（新增 12 条：真实日期偏移 / 跨年 / 脏日期回退 / 日期中点取刻度 /
  自适应刻度间隔数不超预算 / 阈值必入量程 / 读数口径与严格大于判定）。
- `aapt dump badging` 核实 `versionCode=50 / versionName=1.0.45`；
  release APK 验签 SHA-256 `38CA80A6…012D7D`，可覆盖升级。

### 说明与教训

- **我无法从源码解释用户截图里「图被压扁成一条黑带」的观感**：`chartHeight = 200.dp`
  自查证以来（v1.0.7）从未变过，v1.0.43 打包时也是 200dp，按此推算刻度间距本不该互压。
  因此本版没有去「猜一个原因」，而是把**刻度间距改为按实测字高与净高计算**、
  **高度改为确定值**——让这类挤压在结构上不可能发生；最终观感仍需真机核对。
- **等距铺点是一种「沉默的谎言」**：它不报错、不崩溃，只是让时间轴失去意义。
  凡是「时间序列」的图，横轴必须由日期决定，不能由数组下标决定。
- 固定刻度段数（`(hi-lo)/4`）与画布高度解耦，是把「布局可用性」写死在了数据侧——
  刻度数量应当由**可用高度 ÷ 单标签高度**导出，而不是由数据范围导出。

## [v1.0.44] — 2026-09-21

**第三轮审查报告的 N1–N3 修复 + S3/S4/S5 加固 + 正则花括号静态守卫。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。

### N1 开机广播重排漏传「已打卡槽位」→ 重启后误提醒

v1.0.43 给 `rescheduleAll` 加了 `doneSlotRefs`，但**给了 `emptySet()` 默认值**，于是 4 个调用点里
开机广播那条（`BootReceiver`）漏传：手机重启若落在「已打卡槽位的 +30 / +60 尚未到点」窗口内，
会给**已经吃过药**的槽位重建升级重查 → 用户收到「未服药」误提醒。

修复分两层：
1. 把「今日已打卡槽位」的构造抽成 `MedicationRepository.doneSlotRefs(date)` 一处实现
   （此前在 Application / TodayViewModel / MeViewModel 各写一遍，漏改是必然）；
2. **删掉 `doneSlotRefs` 的默认值**——任何新增调用点都必须显式想一次「今天哪些槽位已完成」。
   这正是「把纪律升级为代码」：默认值让「忘记」变成了合法编译。

### N3 种子 `count>0` 短路 → 老设备永远拿不到种子增补与修订

原实现 `if (dao.count() > 0) return`：库里只要有任意一条就整体跳过。后果是**任何早于首次导入的
设备，此后所有种子增补都进不来**（v1.0.20 以来知识条目多次扩充），而且完全静默。属结构性数据缺口。

改为**版本化增量刷新**（`KB_SEED_VERSION` 闸门 + 按 id 比对）：
- 本机缺失的种子 → 补入（固定 id + `INSERT IGNORE`，幂等）；
- 内容被修订的 → 只更新**种子列**，并把 `user_note` 从旧行拷回——个人备注层永不因种子更新被覆盖；
- 修订判定既看条目 `version`，也做**字段级比对**（安全网：改了文案却忘记 bump version 时仍能刷新）；
- 顺带修复「`search_text` 未回填」的历史行（旧备份恢复后可能为 NULL）。

判定逻辑放在 `domain/KbSeedRefresh`（纯函数）以便单测；导入动作依赖 Context，测不到，故只留执行。

**这条一并了结了 v1.0.43 遗留的 exc-004 文案残留**：老设备这次会拿到改写后的文案。

### N2 README 过期信息（比报告指出的多两处）

- `./gradlew ...` **在本仓库根本不存在**（无 wrapper 脚本），三条命令全是跑不了的 → 改为 `gradle`
  并说明版本要求与 wrapper 缺失；
- 测试数两处互相矛盾（`114 条` / `205 条`）→ 统一为实测值；
- 版本号 `v1.0.35 (40)` → 更新。

### S3 / S4 / S5 加固

1. **S3** `VaultKeyStore.generate()` 加 `require(state() == ABSENT)`：把「不要覆盖已有密钥」
   从注释升级为机器约束。该方法本就是「覆盖落盘」语义，与 B5 修掉的是同一类威胁——
   同一文件里留一个无防护的覆盖入口逻辑上自相矛盾。
2. **S4** `BackupEngine` 的 `(v as Number)` 改走 `asNumber(table, col, v)`：INT/REAL 列收到非数值
   时抛 `BackupException("备份数据类型不符：表.列 …")`，而不是让裸 `ClassCastException` 被外层
   包成「恢复写入失败」（安全性不变，仍在事务内整体回滚；只是可定位性大幅提升）。
3. **S5** `CrashLogger` 落盘前做**凭据脱敏**：`scheme://user:pass@host` → `scheme://***@host`。
   留档只写 app 私有目录（`allowBackup=false`）且永不上报，但医疗类应用应主动划清边界——
   凭据一律不入盘。Logcat 那一路仍是原始堆栈（瞬时、非特权读不到）。

### S1 / S2 可行性验证：**Robolectric 方案被实测证伪**

第三轮审查建议「用 Robolectric 触发含正则的 object 初始化即可暴露 v1.0.39–42 的崩溃」。
该建议依赖一个未经验证的前提：Robolectric 里的 `java.util.regex.Pattern` 走 Android ICU 语义。

**实测结论：不是。** 装上 Robolectric 4.13（依赖可正常解析，Maven Central 可达），
用**当年的真实缺陷模式**做探针，在 sdk=34 下得到：

```
PROBE sdkInt=34 java=21.0.12.1
PROBE_RESULT=JVM_LIKE          ← 含孤立 `}` 的模式正常编译通过
PROBE_SANITY_QUANTIFIER_OK=true
```

即该方案对本类 bug 的**检出率为 0**——「JVM 语义全绿」正是当年真机崩溃的根因。
探针已删除（未留在交付代码里）。

**改用静态守卫**（S2 的实际落地）：新增 `RegexLiteralGuardTest`，扫描主源码里的正则字面量，
只允许 ICU 也接受的合法量词 `{\d+}` / `{\d+,\d*}`，其余花括号一律判失败；
字符类 `[...]` 内与 `\X` 转义对内的花括号视为字面量（不误报）。
它随 `testDebugUnitTest` 一起跑，**CI 无需改动**即获得这道防线，且用历史缺陷模式做了回归用例。

### 验证

- 单测 **290 条全过**（新增 22 条：种子增量刷新判定 8 / 崩溃留档脱敏 6 / 正则花括号守卫 8）。
- release APK 验签：证书 SHA-256 `38CA80A6…012D7D`，与历史版本一致，可覆盖升级；
  `aapt dump badging` 确认 `versionCode=49 / versionName=1.0.44`；debug dex 中可见
  `KbSeedRefresh` / `scrubCredentials` / `kb_seed_version` 等新符号。

### 教训

- **给「安全相关」的参数配默认值，等于允许调用方忘记它**。`doneSlotRefs = emptySet()` 让漏传
  成了合法编译，于是 4 条路径漏了 1 条。凡参数缺失会导致**静默错误行为**（而非编译失败）的，
  一律不给默认值。
- **「装上工具」不等于「工具能解决这个问题」**：Robolectric 能装、能跑、能模拟 `AlarmManager`，
  但它**不模拟 ICU 正则**。可行性验证必须用「目标 bug 的真实样本」去测检出能力，
  而不是测「依赖能否安装」——后者是必要不充分条件。
- 同理，`java.util.regex` 的方言差异（v1.0.42）**只能靠静态检查或真机**发现；
  任何「在 JVM 上跑一遍」的方案（含 Robolectric）对它天然免疫。这道结论已固化为
  `RegexLiteralGuardTest` 里的守卫。

## [v1.0.43] — 2026-09-21

**代码审查后的 A / B 类问题集中修复，外加口令框「长按显明文」。**

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。

### A 类：功能性缺陷

1. **A1 冷启动把当天的升级提醒链清空**。`ReminderScheduler.rescheduleAll` 每次冷启动都
   `cancelAllFuture` 后只重排 `esc=0`，于是「当天已过点但**尚未打卡**」的 `+30 / +60` 追问
   被一并清掉——用户点「稍后提醒」后再冷启动，就再也收不到追问。
   现改为：调用方传入「今日已打卡槽位」集合（`slotRef = medId|slotKey`），对当天**已过点且未打卡**
   的槽位重建**尚未到时**的升级链。`MAX_ESCALATION` / `ESCALATION_STEP_MINUTES` 上提到
   `ReminderScheduler`，`ReminderReceiver` 复用同一份常量，避免两处漂移。
2. **A2 恢复码状态误报**。`hasRecoveryCode()` 原用 `vaultPrefs.contains(...)`，只要键存在就认为
   「已设置」，与「能否解密 / 是否真的写入备份」脱节。改为 `recoveryCode() != null`。
3. **A3 编辑药品可能永久挂起并产生重复药**。编辑页原用 `vm.meds.first { it.id == editId }` 从
   「在用药品流」取记录：药一旦停用 / 归档，`first` 永不返回 → 页面卡死 → 用户重试保存即产生重复。
   改为按 id 直查（`medicationById`，不限「在用」）；查不到时明确提示并禁用保存；
   保存时保留 `isArchived`，**避免把已归档的药重新激活**。
4. **A4 附件删除确认可能串行**。`AttachmentSheet` 列表未加 `key()`，`DestructiveAction` 的
   `remember` 确认态会串到相邻行。补 `key(a.id)`（含导入项）。

### B 类：健壮性与安全加固

1. **B1 远端附件路径校验收紧**。`AttachmentPath` 新增严格段白名单（`[A-Za-z0-9._-]+`，排除
   `% ? #` 与空白，防 URL 编码穿越与查询串注入）；`isManagedRemotePath` 直接复用该校验；
   `WebDavClient.requirePath` 改用 `isManagedRemotePath`。
2. **B2 备份恢复列名白名单**。`BackupEngine.insertTable` 对备份文件中的列名做白名单校验，
   未知列直接报错（原 `colTypes[col] ?: "TEXT"` 会把任意列名拼进 SQL）。
3. **B3 https 白名单**。`requireHttps` 改为显式 `https://` 前缀白名单；`WebDavClient.url()`
   自校验协议，非 https 抛 `DavException`（纵深防御，防止绕过配置层直接构造 URL）。
4. **B4 KDF 参数上下界**。`VaultCipher` 对迭代次数加 `[1e3, 1e7]` 区间校验；v1 格式补齐
   salt / iv 长度校验，异常统一转 `VaultException`（防畸形备份触发超大 KDF 迭代 DoS 或越界）。
5. **B5 本机附件密钥不再静默轮换**。`VaultKeyStore` 区分 `ABSENT / PRESENT / UNREADABLE`：
   密钥存在但**无法解密**（系统密钥库异常 / 换机丢失）时**不再生成新密钥**，而是抛出可操作错误
   「请先恢复一份本机或云端的 v3 备份以取回密钥」。原行为会静默换新密钥，导致云端已上传的附件
   **永久不可解**。

### C0：口令框长按显明文

WebDAV 配置 / 本机备份 / 恢复三处口令框统一封装为 `SecretField`：默认掩码，右侧「眼睛」图标
**长按**显示明文、松手立即恢复掩码（带无障碍描述）。用于输错口令时当场核对，避免「输错即不可挽回」。

### 验证

- 单测 **268 条全过**（新增 3 条附件路径校验用例：百分号编码穿越 / URL 分隔符与空白 / 裸 `.enc`）。
- release APK 验签通过：证书 SHA-256 `38CA80A6…012D7D`，与历史版本一致，可覆盖升级。

### 教训

- 「只重排未来」的清理逻辑很容易顺手把「今天稍后还要用的」一起清掉——重排类函数必须显式区分
  **已过点未完成** 与 **未到点** 两种状态，并把「已完成」作为入参传入。
- 从「在用」流里按 id 取单条记录做编辑，天然会在记录被归档后挂起；编辑态一律走**按 id 直查**。

## [v1.0.42] — 2026-09-21

**真正修复「康复计划 → 添加模板」闪退**（v1.0.41 的 R8 结论是错的）。

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。

### 真因：正则方言差异（Java 通过 / Android 报错）

v1.0.41 改进后的崩溃留档一次就给出了完整链条（这正是 v1.0.41 那两处留档改动的价值）：

```
java.lang.ExceptionInInitializerError
Caused by: java.util.regex.PatternSyntaxException: Syntax error in regexp pattern near index 83
```

`ExercisePlanTemplates` 的 `WEEK_RE` 模式长度为 84，**index 83 正是末尾那个未转义的 `}`**：

```
\{"week":(\d+),"grade":"((?:[^"\\]|\\.)*)","days":(\d+),"note":"((?:[^"\\]|\\.)*)"}
                                                                                  ^ index 83
```

- **Java 的 `java.util.regex.Pattern`** 把孤立的 `}` 当普通字符 ⇒ 编译通过
  （所以我先前在 JVM 上「验证通过」是**误导性**的，并据此得出了错误的 R8 结论）；
- **Android 的 ICU 正则引擎**视其为**语法错误** ⇒ `Pattern.compile` 抛 `PatternSyntaxException`。

于是：类初始化失败（`ExceptionInInitializerError`）→ 启动期被兜底吞掉 → 点「添加模板」二次触碰
抛 `NoClassDefFoundError: K1.n` → 闪退。**与 v1.0.39 的冷启动闪退是同一个根因。**

### 修复

1. **`ExercisePlanTemplates.parse` 移除正则，改为逐字符扫描**（先按深度配平找对象边界——字符串内的
   转义与花括号不参与配平——再按字段名取值）。该 JSON 由本对象自己产出、格式固定，无需正则。
   ⇒ **不再依赖任何正则引擎的方言差异。**
2. `esc` 一并转义 `\n` / `\r` / `\t`，保持单行且可逆（旧数据仍可解析）。
3. v1.0.41 的两条 `proguard -keep` **保留**（属防御性，与本根因无关），注释已更正为如实描述。
4. 复核全项目其余 16 处 `Regex(...)`：**仅此一处含孤立 `}`**，其余为成对量词（`{4}` / `{2}`）或
   不含花括号，无需改动。

### 验证

- 单测新增「说明含花括号 / 换行 / 制表」往返用例（旧正则版会漏配或崩）。
- 装机：康复计划 → 添加模板，应提示「已添加 3 个模板」且不闪退。

### 教训

- **JVM 单测无法覆盖正则方言差异**：解析「自己产出的固定格式」时优先手写解析；
  必须用正则时，避免孤立 `{` / `}` 这类 Java 与 ICU 语义不一致的写法。
- 真机崩 + JVM 测试全绿 + 异常为 `NoClassDefFoundError` 时，**不要急着归因 R8**：
  先用 `mapping.txt` 反查类名，再拿**首因异常**（`Caused by`）说话——这正是 v1.0.41 补上
  `recordNonFatal` 与「摘要带 Caused by/栈帧」后，一轮就定位的原因。

## [v1.0.41] — 2026-09-21

**修复「康复计划 → 添加模板」闪退**（真机留档：`java.lang.NoClassDefFoundError: K1.n`）。

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。

### 根因（v1.0.40 只是掩盖，并未修复）

用本次 release 的 `mapping.txt` 反查混淆名：`K1.n` = `com.ashkb.app.domain.ExercisePlanTemplates`
（B7 周期康复计划模板对象）。逐层排除：

- 该类**及其嵌套类 `$Template` / `$WeekSpec` 都在 dex 里**（`dexdump` 列出全部 4022 个类定义，
  `LK1/n;` / `LK1/l;` / `LK1/m;` 均存在）⇒ 不是「被裁剪」；
- 类内 `<clinit>` 只有 `listOf(...)` 与 `Regex(...)`，且 **JVM 单测 `ExercisePlanTemplatesTest` 全绿**
  ⇒ 不是逻辑错误。

R8 产物 `usage.txt` 显示该类的 `INSTANCE` 字段被删除、`pending` / `toJson` / `esc` / `unesc` /
`targetDays` 被**静态化**，`<clinit>` 亦进入处理清单；同时唯一以 `ExercisePlanTemplates.WeekSpec`
作签名类型的 `ExercisePlanProgress` 被 R8 **整类删除并内联**。
⇒ **R8 对 Kotlin `object` 单例（含嵌套 data class）的激进优化**，产出的类在 ART 上无法完成初始化。

失败链条（与真机现象完全吻合）：

1. **启动时** `AshkbApplication` 调用 `seedExercisePlans()` 首次触碰该类 → 初始化失败；
2. 该异常被 v1.0.40 新增的启动兜底 `runCatching{}.onFailure{Log.w}` **静默吞掉** → 进程存活，
   但 ART 已把该类标记为「错误状态」；
3. 点「添加模板」二次触碰 → 抛 `NoClassDefFoundError` → 未捕获 → 闪退。

⇒ **v1.0.40 的启动兜底把 v1.0.39 的冷启动闪退"藏"了起来**（崩溃从冷启动挪到了点击），
并非真正修复；此前将 v1.0.39 闪退归因于「数据库迁移竞态」的判断是**错误的**。

### 修复

1. **`proguard-rules.pro` 完整保留该组领域类（治本）**：`ExercisePlanTemplates` 与
   `ExercisePlanProgress` 及其嵌套类 `-keep { *; }`，禁止裁剪 / 优化 / 改名。
2. **启动期被吞掉的异常也留档**：新增 `CrashLogger.recordNonFatal()`（写 `last_nonfatal.txt`），
   `AshkbApplication.onFailure` 除 Logcat 外同步留档——不再丢掉「首次失败」。
3. **崩溃摘要带 `Caused by` 与栈帧**：release 包类名经混淆，原先按 `at com.ashkb` 过滤在混淆后
   恒为空、摘要退化成一行；现取「异常首行 + Caused by 首行 + 前 4 帧」，可用 `mapping.txt` 反查。

### 验证

- 单测 264 全绿；release 构建后复核 `usage.txt`：该组类不再出现在 R8 处理清单中。
- 装机：康复计划 → 添加模板，应正常种入 4 / 8 / 12 周模板且不闪退。

## [v1.0.40] — 2026-09-21

**热修：v1.0.39 冷启动闪退**，并加入崩溃日志留档，便于定位此类问题。

⚠️ **无数据库结构变更**（仍为 Room v15），可覆盖安装。

### 根因

v1.0.39 在 `AppShell` 组合期**即时创建** `RecipesViewModel` / `ExercisePlansViewModel`。这两个 VM 的
属性初始化会立刻建立 Room `Flow`（进而触发**数据库首次打开**），于是**主线程**与
`AshkbApplication` 启动协程（IO）**并发打开数据库并执行 v14→v15 迁移**——首次打开与迁移被两个线程
同时触发，是本次冷启动闪退的来源（v1.0.38 无迁移，同样并发但无害）。

### 修复（三层，覆盖全部冷启动失败面）

1. **两个新 VM 改为「进页面才创建」**：`viewModel(factory = ...)` 移入各自的 `composable<...>`，
   冷启动不再触碰它们 → 消除主线程与 IO 并发打开数据库
2. **启动期例行工作整体兜底**：`AshkbApplication.onCreate` 的协程体包 `runCatching`
   ——协程内的未捕获异常会直接冒泡杀进程（这正是表现为「闪退」而不是「报错」的原因）
3. **崩溃留档**：新增 `CrashLogger`——未捕获异常写入 `filesDir/last_crash.txt`（`adb pull` 可取），
   并在**下次启动**以 Snackbar 摘要提示，便于截图反馈（只写本地 + Logcat，**不上报**，与零网络红线一致）

### 测试

单测 264 条全绿（热修，未新增测试）

## [v1.0.39] — 2026-09-21

**推荐食谱库 + 周期康复计划**：B3 食谱库（10 条带出处的参考食谱，可按标签筛选 / 收藏 / 自建）；B7 4–12 周周期康复计划模板（按周递进 + 完成度追踪）。

⚠️ **含数据库结构变更（Room v14 → v15，新增 2 张表）**，可覆盖安装；旧备份恢复不受影响（新表为空属预期）。

### B3 · 推荐食谱库

- 新增 `recipes` 表 + **10 条种子食谱**（抗炎 / 胃肠友好 / 控热量三类标签），启动时按固定 id 幂等种入
- **出处只显示编号**（S1…S9），**点开某条食谱才在详情里展开完整题录**——列表不占版面；出处台账见 `domain/RecipeSources`
- 支持标签筛选、收藏置顶、自建 / 编辑 / 删除；自建食谱无出处
- 详情固定展示免责声明：参考食谱、非医疗建议、不能替代药物
- ⚠️ 内容口径经用户逐条核对：第 6 条**弱化**为「减少精制淀粉」而非「低淀粉疗法」（S2 指出 AS 膳食证据极为有限且不确定）

### B7 · 4–12 周周期康复计划

- 新增 `exercise_plans` 表 + **3 个模板**（4 周起步 / 8 周强化 / 12 周维持），启动时幂等种入
- `week_structure` 存每周「强度级别 + 目标天数 + 提示」；动作仍由 `ExerciseEngine` 按当日分期从运动库过滤生成（不与 R27 矩阵产生第二份真相）
- **完成度由 `exercise_logs` 反算**（去重日期，不另存进度）：本周进度 + 周期累计 + 百分比
- 同一时刻只启用一个计划；启用即重新起算周次
- 补齐知识库种子 `kb_seed_exc.json` 里对 `exercise_plans.week_structure` 的引用（原为悬空挂点）

### 测试

单测 244 → 264（新增 `RecipeSeedsTest` 5 / `RecipeSourcesTest` 4 / `ExercisePlanTemplatesTest` 5 / `ExercisePlanProgressTest` 6）

## [v1.0.38] — 2026-09-21

**营养素精细化 + 周月报**：补剂可量化剂量并设每日参考上限（超限警示）、与用药时间错开提醒、服药/补剂合并时间表；报表新增「周月报」页签。

⚠️ **含数据库结构变更（Room v13 → v14）**，可覆盖安装；旧备份恢复不受影响（新增列可空，无需回填）。

### B11 · 营养素上限 / 错开提醒 / 合并视图

- `supplements` 新增 `dose_amount` / `dose_unit` / `daily_max`（均可空）；补剂表单新增「单次剂量（数值）/ 单位 / 每日参考上限」
- **每日上限警示**：当日累计 = 单次剂量 × 每日次数，超过用户设定的上限时提示
  - ⚠️ **刻意不内置任何医学上限数值**——上限由用户 / 医生 / 营养师填写，App 只做算术比较，不代替专业判断
- **与用药时间错开提醒**：钙等矿物类补剂与左甲状腺素 / 四环素类 / 喹诺酮类 / 铁剂等螯合类用药同服且间隔 < 2 小时时提示
- **服药 / 补剂合并时间表**：今日药单与补剂按时刻合并成一条时间线（药 / 补标签区分）

### B4 · 报表新增「周月报」

- `ReportRepository.periodicReport(days)`：用药/补剂依从、运动天数与时长、症状均值、BASDAI、体重、发作、复诊与下次复诊
- 「报表」页新增第 4 个页签「周月报」，支持近 7 天 / 近 30 天切换
- 口径与「概览」一致（部分完成计 0.5）；无数据的指标显示「暂无」而非 0

### 测试

单测 231 → 244（新增 `SupplementLimitsTest` 6 / `SupplementTimingTest` 7）

## [v1.0.37] — 2026-09-21

**用药精细化 + 化验与筛查**：停药/漏服原因对齐规划口径、新增「减量中」服药态并豁免医嘱减量警示、报表补补剂依从、化验按单位分组 + 跨院提示、生物制剂筛查/续方节点一键种入。

⚠️ **含数据库结构变更（Room v12 → v13）**，可覆盖安装；旧备份恢复不受影响（新增列可空，无需回填）。

### C5 · 停药 / 漏服原因对齐规划口径

- 停药原因新增：**感染发热 / 准备手术 / 经济原因**，各带针对性提示（感染期需暂缓免疫抑制、术前需错开停药窗口、经济原因建议与医生沟通替代方案）
- 漏服原因新增：**遗忘 / 外出 / 药物用完**
- 旧枚举 key 全部保留，历史日志解析不受影响

### C6 · 服药三态「固定 / 按需 / 减量中」

- `medications` 新增 `dose_state` + `taper_note`（均可空）
- 药品编辑表单新增「服药状态」选择器；选「减量中」时可填减量方案备注
- **医生批准的减量方案不触发停药警示**：`domain/StopWarning` 在「减量中」且原因为「自行停药」时豁免警示（含生物制剂的强化警示），副作用 / 感染 / 手术等提示照常
- 未显式设置时按 frequency 推断（PRN → 按需，其余 → 固定），旧数据与旧备份恢复后仍正确

### C2 · 报表补「补剂（营养）依从」

- `ReportRepository.overview()` 新增 `supplement` 统计（与用药同口径：部分完成计 0.5）
- 「概览」页新增补剂依从卡片（阈值配色与用药卡一致；无记录时不摆 0% 假进度条）

### C3 · 化验按单位分组 + 跨院提示

- `domain/LabUnits` 纯函数：按「项目名 + 单位」分组、识别同一项目的多单位
- 化验列表：跨单位项目单独标注单位，并在顶部提示「同一项目存在多个单位（跨院 / 换设备），数值不可直接比较，仅供参考」
- 异常置顶与正常项折叠交互不变

### C10 · 生物制剂筛查 / 续方节点

- `domain/ScreeningSeeds` + `HealthRepository.seedBiologicScreeningItems()`：一键种入**结核 / 乙肝 / 丙肝筛查**（周期 365 天）+ **生物制剂续方 / 门诊随访**（周期 90 天）
- 幂等：按名称去重，重复点击不会建重复条目
- 复诊项目卡片内新增入口与结果反馈

### 测试

单测 215 → 231（新增 `StopWarningTest` 7 / `LabUnitsTest` 5 / `ScreeningSeedsTest` 4）

## [v1.0.36] — 2026-09-21

**附件远端校验与补传**：新增「校验远端」动作——比对服务器上 `ashkb/attachments/` 的实际文件集与本地记录，**远端缺失的自动补传**、**远端多余（本地已无记录）的一并清理**。

无数据库结构变更（沿用 Room v12）、无备份格式变更，可覆盖安装。

### 新增 · 备份页「校验远端」

解决两类远端/本地不一致：

1. **远端被手动删除**（网页端误删 / 服务商清理）→ 本地有记录、远端没有 → **重新上传**
2. **换机后远端残留**（旧设备已删附件、或恢复后本地无对应行）→ 远端有文件、本地无记录 → **清理**

顺带收尾软删除墓碑行（远端已确认不在 → 物理删行）。清理走服务器 DELETE，**坚果云可在回收站找回**。

### 安全边界（只碰自己的文件）

`ashkb/attachments/` 是专用目录，但用户完全可能在网页端往里放别的东西，因此**清理严格限定在可管理形状**：

- 只处理 `ashkb/attachments/<合法日期目录>/<附件id>.enc`
- 日期目录必须是 `YYYY-MM-DD` 或脏数据占位目录 `0000-00-00`
- 非日期目录、非 `.enc` 文件（如 `readme.txt`）**一律不碰**
- 所有远端路径先过 `AttachmentPath.isManagedRemotePath`（含路径穿越 / 绝对路径防护）

### 实现要点

- `WebDavClient.listAttachmentRemotePaths()`：两级 `PROPFIND Depth:1`（先列日期子目录，再逐个列文件）——坚果云等对 `Depth:infinity` 支持不一；目录不存在（404）返回空集（「从未同步过」是正常态）
- `WebDavClient.parseDavEntries()`：集合判定同时看 href 尾斜杠与 `<resourcetype><collection/>`（服务器实现差异）
- `AttachmentPath.reconcile()`：纯函数差集（missing / orphans），可单测
- 抽出 `clearTombstones()` 供「同步附件」与「校验远端」共用

### 测试

单测 205 → 215（`AttachmentPathTest` 增 5 条 + 新增 `WebDavClientParseTest` 5 条）

## [v1.0.35] — 2026-09-21

**附件接入 WebDAV 备份**：附件加密后**逐个**上传到服务器（按日期分目录），换机时**按需懒取回**；配套同步开关与同步删除。

⚠️ **含数据库结构变更（Room v11 → v12）** 与**备份格式升级（v2 → v3）**，可覆盖安装；**旧备份（v1/v2）永久可读**。

### 关键设计 · 稳定 vault key（为什么必须先做这一步）

原实现每次备份都**新生成随机 DEK**（`VaultCipher.encrypt`）。附件要长期存在云端，若用它加密：
改口令 / 重生成恢复码后旧附件**全部解不开**；且同一附件可能被不同密钥加密而无法管理。

因此引入**稳定 vault key**（32 字节随机，Keystore 保护，落 `vault_config` prefs，**永不更换**）：

- 备份 payload 与**所有附件共用**这把 key → 备份格式升 **v3**（`ASHKBAK3`），密钥槽包装的就是它
- 换机恢复：从备份的密钥槽解出 vault key 并采纳到本机 → **DB 与附件一起可读**
- 改口令 / 重生成恢复码 = **只重包装密钥槽**，云端附件密文不用重传
- 采纳规则：**仅当本机没有密钥时**才采纳备份里的——否则一次旧备份恢复会把本机密钥冲掉，
  当前设备已上传的附件立刻解不开
- 安全性不降：槽仍由 PBKDF2(口令/恢复码) 保护，与 v2 同构

### 新增 · 附件同步（备份页）

- **开关**「同步附件到 WebDAV」（默认**关**）：关闭时新附件不上传、删除不动远端
- **「同步附件」按钮**（批量补传）：待传队列 = 所有未上传附件；进度实时显示；**幂等可中断**（重跑继续）
- **摘要**：本地 N 个 · 已同步 M · 待传 K · 待清理 J + 本地占用
- 与 DB 备份**分开操作**——DB 备份有 120s 超时，附件几百 MB 远超，混在一起必然失败
- 台账新增 `附件同步` 类型登记

### 新增 · 远端目录与命名

```
ashkb/attachments/2026-09-21/catt-m1abc2x3y4z.enc
```

- 日期文件夹取**附件内容日期**（与 App 内列表排序一致，网页端浏览也直观）
- 文件名 = 附件 id + `.enc`，**刻意不含原始文件名**——「化验单-类风湿因子-张三.pdf」这种明文名
  即使内容加密也已泄露病情，故远端一律不可读命名，浏览走 App
- 附件密文格式：`[8B "ASHKBATT"][12B iv][ct+tag]`，AES-256-GCM，**AAD 绑定附件 id**
  （即便有人能写服务器，也无法把 A 的密文冒充成 B）
- 上传**不做回读**（逐个回读流量翻倍），改为记录本地密文 SHA-256 供后续校验

### 新增 · 懒下载与同步删除

- **懒下载**：附件列表点「查看」时，本地文件缺失但有远端副本 → 自动取回并解密再打开；
  失败明确提示（"云端未找到该附件，或网络异常"）。**恢复后无需批量下载**，按需取用
- **同步删除**：本地删除 → 有远端副本且开关开启 → 置**软删除墓碑**（`deleted_at`），
  下次同步时 `DELETE` 远端成功后物理删行；失败则留墓碑重试（坚果云回收站兜底）
- 墓碑行对用户不可见（列表/详情查询均已过滤）

### 数据库 v11 → v12

`checkup_attachments` 加 `remote_path` / `remote_sha256` / `synced_at` / `deleted_at` + `remote_path` 索引。
全部可空 → 旧备份恢复后 = 未上传 / 未删除，合法业务态，**无需回填**。

### 未做（已列入下版本计划）

「校验并补传 / 清理远端孤儿」：远端被手动删除、或本地有而远端缺时，需 PROPFIND 列目录与 DB 比对。
本版先保证主链路（上传 / 懒下载 / 同步删除）稳定。

### 验证

- 单测 **180 → 205**（新增 `VaultCipherV3Test` 18 条：v3 往返与密钥一致性 / 恢复码槽 / 错密钥与篡改拒绝 /
  v1·v2 兼容且不误采纳密钥 / 附件密文往返·随机 iv·AAD 防冒充·空文件；新增 `AttachmentPathTest` 7 条：
  日期口径 / 脏数据兜底 / 路径拼接 / **路径穿越与绝对路径拒绝**）
- release / debug 双包构建成功 + 正式签名验签
- **装机回归重点**：①备份页开启「同步附件到 WebDAV」→ 点「同步附件」→ 摘要从「待传 N」变为「已同步 N」；
  服务器 `ashkb/attachments/<日期>/` 下出现 `.enc` 文件 ②关闭开关时按钮不可点并有提示
  ③删除一个已同步附件 → 服务器上对应文件消失 ④**换机恢复**：恢复 DB 备份后附件列表完整可见，
  点「查看」能自动取回并打开 ⑤旧备份（v1/v2 文件）恢复不受影响

## [v1.0.34] — 2026-09-21

B10 附件归档**后续增强**：化验 / 影像记录可**归属**到复诊记录，并在两个 Tab 直接归档附件（用户选定的 B 方案 + 手动选择归属）。

⚠️ **含数据库结构变更（Room v10 → v11）**，可覆盖安装。**旧备份仍可恢复**（新列可空 = 尚未归属）。

### 背景 · 此前化验 / 影像与复诊记录之间没有任何关联

- `lab_results.checkup_id` 字段**存在**，但 AI 导入时**恒写 null**（`importLabReport` 里写死）
- `imaging_records` **连字段都没有**
- 后果：附件无法归档到对应复诊；且**既有缺陷**——「复诊记录 → 查看化验」永远查不到数据（该弹窗按 `checkup_id` 查，而导入的化验该列全是 null）

### 新增 · 归属复诊记录（手动选择，不按日期自动猜）

- **化验 Tab**：每个日期分组新增「归属复诊记录」→ 选择器 → 把该日全部化验归属到所选复诊；已归属时显示标记
- **影像 Tab**：每条影像记录新增「归属复诊记录」→ 选择器 → 归属该条
- **选择器**：列出最近 50 条复诊记录（`日期 · 项目名`），含「不关联」选项可解除归属；**不预选、不猜测**（用户拍板：避免按日期配错）
- **连带修复**：「记录」Tab 点「查看化验」现在能看到 AI 导入的化验数据（因为 `checkup_id` 终于被写入）

### 新增 · 化验 / 影像 Tab 直接归档附件

- 两个 Tab 的每一条都新增「附件归档」入口，进弹层即可拍照 / 相册 / PDF
- 弹层内**也带归属选择器**：若该化验/影像尚未归属，可当场选一条复诊记录——**附件与来源记录一起归属**，不会产生"孤儿附件"
- **全部附件总览**：「记录」Tab 顶部新增「附件归档」入口，打开不绑定记录的弹层（未归属附件在这里可见、可逐条补归属）——这是未归属附件唯一的可见入口，避免数据"沉底"

### 数据库 v10 → v11

- `imaging_records` 加 `checkup_id TEXT`（与 `lab_results.checkup_id` 对称）+ 索引
- 可空：旧备份无此列 → 恢复后 NULL = 尚未归属，合法业务态，**无需回填**

### 验证

- 180 条单测全过 + release / debug 双包构建成功 + 正式签名验签
- **装机回归重点**：①化验 Tab 某日期 →「归属复诊记录」→ 选一条 → 出现已归属标记；「记录」Tab 该复诊 →「查看化验」应看到这批化验 ②影像 Tab 同理 ③两个 Tab 的「附件归档」→ 拍照 / 相册 / PDF 均可用 ④**未归属时先选归属再添加附件** → 附件与化验/影像一起归入该复诊 ⑤「记录」Tab 顶部「附件归档」→ 能看到全部附件（含未归属的），可逐条补归属 ⑥旧备份恢复后数据完整

## [v1.0.33] — 2026-09-21

规划文档需求缺口**第二批**（5 项，用户指定）：C4 复诊前准备清单 / B2 知识库个人备注层 / C7 漏服处理指引 / C9 体重目标区间 / B10 复诊附件归档（支持拍照、相册、PDF）。

⚠️ **含数据库结构变更（Room v9 → v10）**，可覆盖安装（迁移自动执行，数据保留）。**旧版本备份仍可恢复**（新增列可空，恢复后为「未设置」态）。

### 新增 · B10 复诊附件归档（化验单 / 影像报告拍照或上传）

- **入口**：「复诊记录」每条记录的卡片内新增「附件归档」→ 底部弹层
- **三种来源**：拍照（`TakePicture`，经 FileProvider 写内部存储）/ 从相册选（`PickVisualMedia`）/ 选 PDF（`OpenDocument`，限 `application/pdf`）
- **列表**：显示类型、大小、时间；可「查看」（`ACTION_VIEW` 交给系统图片查看器 / PDF 阅读器）与「删除」（二次确认，文件同步移除）
- **存储**：文件落 `filesDir/checkup_attachments/`（非缓存目录，不会被系统回收），DB 只存元数据；单文件上限 20 MB（防误选超大文件）
- ⚠️ **附件不随数据库备份**：备份导出的是各表 JSON，不含二进制文件——换机恢复后附件需重新导入。这是为保住备份轻量（WebDAV 上传 120s 超时）的取舍，已在界面与文档明示

### 新增 · C4 复诊前准备清单

- 「复诊记录」页顶部新增准备卡：**距下次复诊倒计时**（从各记录的未来 `next_date` 取最近一条）+ **本次需做的检查项目**（在用复诊项目）+ **建议携带清单**
- **空腹提示**：在用项目含化验类（LAB）时自动标注「需空腹」并给出具体说明（前一晚禁食 8–12 小时）；含影像类时补「去除金属饰品、携带既往片子」
- 未设下次复诊时间时给出引导（在复诊记录里填「下次复诊」即可生成），不显示空卡

### 新增 · C7 漏服 / 延迟处理指引

- 今日页漏服（已过计划时刻且未打卡）的药品卡新增「漏服处理指引」入口
- **口服**：≤2 小时 → 可尽快补服（提示若已接近下次服药则跳过）；>2 小时 → 建议跳过本次，**明示切勿加倍剂量**
- **注射**：≤48 小时 → 窗口期内尽快补注，之后按原周期顺延；**>48 小时 → 超窗，提示先联系风湿科医生**，并给出「联系医生」红色标记
- 免疫抑制 / 生物制剂类在窗口内也附加「先咨询医生」提示
- 边界：全程只给通用安全提示，**不做个体化剂量决策**（医疗边界，v2 §1.7），弹窗内明示以说明书与主治医师医嘱为准

### 新增 · B2 知识库「个人备注层」

- 落实 v3 规划的「双层结构」：只读种子层（47 条）+ **个人备注层**（新增 `kb_entries.user_note` 列）
- 条目详情弹窗内「我的备注」区块：写 / 改 / 清除；列表行对有备注的条目标「有备注」，页面顶部显示「N 条有我的备注」
- **只更新 `user_note` 一列**——种子内容（标题 / 摘要 / payload）不受影响，条目随版本更新也不会覆盖个人备注
- 备注在知识库、紧急卡、运动处方、症状警报依据四处弹窗均可编辑（同一列）

### 新增 · C9 体重目标区间

- 档案编辑页新增「体重目标区间」上下限输入（kg，可留空，容忍上下限填反——自动交换）
- 体重卡显示状态：**在目标区间内**（绿）/ **低于 / 高于目标 x kg**（黄，附区间提示）/ 只填一侧时提示补全
- 未设目标时不显示任何提示（不打扰）

### 数据库 v9 → v10

- `kb_entries` 加 `user_note TEXT`（可空）
- `profile` 加 `weight_target_low REAL` / `weight_target_high REAL`（可空）
- 新表 `checkup_attachments`（id / checkup_id / kind / file_name / mime / size_bytes / display_name / note / created_at）+ 2 个索引
- **备份兼容**：`BackupEngine` 按 `sqlite_master` 动态发现表、按备份自身列集校验 SHA——加表加列天然兼容，旧备份可恢复。三个新列 NULL 都是合法业务态（未写备注 / 未设目标），**无需恢复后回填**（与 v9 `search_text` 不同）

### 修复 · 顺带发现的两个既有缺陷

- **`ProfileEditScreen` 保存会重置未呈现字段**：表单未包含 `lifestyle` / `uiMode` / `emergency_med_summary` / `emergency_note`，保存时未透传 → 被重置为实体默认值（潜在数据丢失，本次新增的体重目标若也漏传就会立刻显形）。已改为从 `initial` 透传
- **注射超窗判定精度**：`MissedDose` 初版先把分钟整除成小时再比较，导致 48h+1min 被截断成 48h 而误判「仍在窗口内」。已改为按分钟直接比较（单测覆盖 48h 边界两侧）

### 验证

- 单测 **149 → 180**（新增 `WeightTargetTest` 8 条 / `MissedDoseTest` 13 条 / `CheckupPrepTest` 10 条）
- release / debug 双包构建成功 + 正式签名验签
- **装机回归重点**：①档案填体重目标 → 体重卡出现状态提示 ②知识库任一条目写备注 → 列表出现「有备注」标记，杀进程重进仍在 ③复诊记录填「下次复诊」→ 准备卡出现倒计时；有化验项目时出现「需空腹」 ④今日页漏服卡片点「漏服处理指引」→ 口服 / 注射文案分级正确 ⑤复诊记录 →「附件归档」→ 拍照 / 相册 / PDF 三种方式均能保存与查看 ⑥**旧备份恢复后数据完整**（新列为「未设置」态）

## [v1.0.32] — 2026-09-20

「我的」页新增**关于卡**（用户需求）+ 记录 v1.0.31 装机验证结果（冷启动 / 五 Tab / 症状页 Chip 全部通过✓）。v1.0.31 可直接覆盖安装（无数据库结构变更）。

### 新增 · 「我的」页关于卡（版本号 + MIT 协议 + 全局免责声明）

- **版本号**：显示 `v1.0.32 (37)` 形式（versionName + versionCode），用 `PackageManager` 取值（不动 `buildFeatures.buildConfig`——AGP 8 默认关闭）；用户无需进系统设置即可核对当前版本，装机验证时直接对照
- **开源协议**：MIT + 仓库地址（github.com/weante/ashkb）
- **全局免责声明**（顺带关闭规划缺口 C12 的「显著位置全局声明」）：「本应用为个人健康管理记录工具，不构成任何医疗建议，不能替代医生诊疗；用药与治疗方案请始终遵医嘱」——此前仅 CHANGELOG / PDF 页脚 / 知识库条目级有声明，应用内无显著全局位置
- 位置：备份入口之下、页面底部

## [v1.0.31] — 2026-09-20

药单管理新增**在用药品编辑**（用户需求）。v1.0.29 可直接覆盖安装（无数据库结构变更）。本版与 v1.0.30（趋势图动画重播修复，代码已先行合入 main）一并生效——从 v1.0.29 直接升级即同时获得两版修复。

### 新增 · 在用药品编辑

- **背景**：药单管理此前只有「停用」操作——剂量调整、换时刻、改频次、注射周期变更等只能停药重建，历史打卡的 `medId` 关联随之断裂。路由 `MedEdit(id)` 其实早已预留参数位但从未接线
- **入口**：药单管理每行新增编辑按钮（铅笔图标，位于停用左侧）→ 进入既有两步表单，**全部参数预填**（药名 / 商品名 / 通用名键 / 类别 / 途径 / 剂量 / 频次 / 时刻 / 星期 / 注射周期 / 餐食关系 / PRN 原因 / 贮存 / 起始日 / 核对勾选）
- **保存语义**：仓库层 `upsert` 保留原 `id` 与 `createdAt`（`updatedAt` 自动刷新）——**历史打卡记录的关联不丢**；`interactionCheckDate` 保留原值（原为空才在过第二步时记当天）；顶栏显示「编辑药品」
- **第二步（R03 核对）同样保留**：预填原勾选状态，可改；相互作用查询按编辑后的参数重新执行
- **保存后提醒自动重排**：`saveMedication` 既有逻辑（upsert → `ReminderScheduler.rescheduleAll`）——改时刻 / 改频次 / 改周期后提醒即时按新参数生效
- 预填时刻解析复用 `ScheduleCalc.takeTimesOf`（含非法时刻过滤，脏数据不进表单）；预填仅按 `editId` 执行一次（`LaunchedEffect(editId)`），不覆盖用户后续输入；`meds` 流用 `first{}` 兜底冷直达时的加载等待
- **验收**：①药单管理 → 点铅笔 → 表单预填该药全部参数 ②改剂量 / 时刻 → 下一步 → 保存 → 列表行参数更新 ③今日页打卡计划按新时刻出现 ④提醒闹钟按新时刻触发（下次到点验证）⑤历史打卡记录不受影响（服药历史 / 报表统计不变）⑥停用流程不受影响

## [v1.0.30] — 2026-09-20

装机反馈修复（v1.0.29 装机验证结果：**0 点跨零点测试通过**✓；趋势页签发现动画回归）。v1.0.29 可直接覆盖安装（无数据库结构变更）。

### 修复 · 报表趋势图每次切换页签都重播入场动画

- **现象**：报表页切到「趋势」页签，6 个折线图的描线入场动画每次都从头播放
- **根因**：趋势页是 `HorizontalPager` 的页面——切走即滑出视口被 Pager 回收，切回时重新组合；`TrendChart` 的动画进度是普通 `remember { Animatable(0f) }`，组合销毁即丢失，回来必然从 0 重播。v1.0.25 只把 `points` remember 住了（防同屏重组重播），防不了页面级回收
- **修复**（`TrendChart` 内部一处，6 个图全生效）：「已为该数据集播过」标志用 `rememberSaveable` 跨组合保存，动画以数据**内容 hash** 为 key——页签切换 / 旋转屏回来时内容未变则直接呈现终态；数据真正变化（新记录写入）才重播入场。顺带覆盖「上游 Room 流重发内容相同的新 List 实例」场景
- **验收**：报表页在「概览 ⇄ 趋势 ⇄ 导出」间反复切换，图表应立即完整显示、无动画重播；新增一条 BASDAI / 症状记录后回到趋势页，对应图重播一次入场动画

## [v1.0.29] — 2026-09-20

**紧急热修：v1.0.28 启动即闪退。** v1.0.28 引入了严重缺陷，请务必升级本版（v1.0.28 无法降级——versionCode 已递增，Android 不允许用低版本覆盖）。数据库结构无变更，直接覆盖安装即可，数据完整保留。

### 根因 · `SymptomViewModel` 属性初始化顺序错误（NPE）

v1.0.28 为修「症状页所选日期跨零点悬空」，在 `init` 块里加了一个 `_date.collect { ... }` 去读 `_selectedDate`——但 `_selectedDate` **声明在 `init` 块之后**：

```kotlin
init {
    viewModelScope.launch { /* ticker */ }
    viewModelScope.launch {
        _date.collect { d ->            // StateFlow.collect 首个发射不挂起
            _selectedDate.value          // ← 此刻 _selectedDate 尚未初始化 = null → NPE
        }
    }
}
private val _selectedDate = MutableStateFlow(today)   // ← 声明在后面
```

- Kotlin 的属性初始化器与 `init` 块**按声明顺序执行**；
- `viewModelScope` 使用 `Dispatchers.Main.immediate`——已在主线程时 `launch` 体**同步执行到第一个挂起点**，而 `StateFlow.collect` 的首个发射**不挂起**，于是直接读到尚未赋值的字段；
- `AppShell` 在启动时一次性创建全部 10 个 ViewModel（含 `SymptomViewModel`），因此**每次冷启动必崩**。

### 修复

- `_selectedDate` 上移到 `init` 之前（语义正确）；
- 更关键的是**不再依赖声明顺序**：把跨零点回落逻辑合并进 ticker 协程内、写在 `delay(...)` **之后**——此时构造早已完成，字段必然可用。少一个常驻协程，也消除这类脆弱性。
- 顺带清理不再使用的 `kotlinx.coroutines.flow.collect` import。

### 排查过程（为何单测没拦住）

本批改动全是结构性 / 时序修复，无新增可单测的纯函数；且 149 条单测**不覆盖 ViewModel 构造**（`HealthRepository` 需 Android `Context`，测试用 `isReturnDefaultValues = true` 只跑 domain 纯逻辑）。这类「构造期 NPE」只能靠装机发现——已记入 HANDOFF §7 教训。

### 验证

- 149 条单测全过 + release / debug 双包构建成功 + 正式签名验签
- **已逐个人工核对全部 10 个 ViewModel 的 `init` 块**，确认仅 `SymptomViewModel` 存在「init 读后置字段」问题；其余 6 个带 ticker 的 VM（Today / Wellness / Exercise / Checkup / Emergency / Knowledge）`_date` 均声明在 `init` 之前且 `init` 不触碰后续字段
- 装机验证重点：**冷启动不崩** → 五 Tab 正常切换 → 症状页「今天 / 昨天」日期 Chip 正常

## [v1.0.28] — 2026-09-19

> ⚠️ **本版存在启动即闪退缺陷，已被 v1.0.29 修复，请勿安装本版。**（原因见 v1.0.29 条目：`SymptomViewModel` 属性初始化顺序 NPE）

Compose 性能审查**第二批**：按第二轮审查报告的建议顺序，先做「低风险、高收益」的一组——1 个潜在崩溃、1 个无界缓存（内存泄漏）、3 处跨零点日期错误、搜索框敲键整屏重组、1 处 O(N·M) 扫描。v1.0.27 可直接覆盖安装（无数据库结构变更）。

### 修复 · 潜在崩溃与内存泄漏

- **Today 页打卡列表 key 冲突（潜在崩溃）**：`items(key = { med.id + slotKey })` 用字符串拼接做 key——同一药品若出现重复时间槽（旧数据 / 导入数据里 `take_times` 有重复值）会产生重复 key，LazyColumn 抛 `IllegalArgumentException` 直接崩溃。改为 `med.id to slotKey`（`Pair` 有稳定 `equals`/`hashCode`，Compose 接受任意类型作 key），顺带去掉每帧新建 String 的分配
- **化验详情按复诊缓存 StateFlow 无界增长**：`CheckupViewModel.labByCheckup` 每打开一条复诊详情就新增一个 entry（浏览 100 条 = 常驻 100 个 StateFlow），且 `mutableMapOf` 非线程安全、`onCleared` 不清理。改为 VM 返回**冷 Flow**，由调用点 `remember(record.id)` 记住订阅（状态在 UI 层记住）——无泄漏、无并发写、切换记录自动重订阅

### 修复 · 跨零点日期正确性（急救 + 知识库 + 症状）

- **紧急卡「当前用药」跨零点仍显示昨天的在用判断**：`EmergencyScreen` 的 `medsSummary` 用 `remember(meds) { summarize(meds, LocalDate.now()) }`——日期被冻结在首次求值（23:59 打开，过零点后仍按昨天算「在用」）。`EmergencyViewModel` 补日期 ticker，页面改用 `vm.date` 驱动重算（急救场景日期错误不可容忍）
- **知识库「复核到期」计数跨零点错误**：`KnowledgeViewModel.today` 是构造时的 `LocalDate.now()` 字符串。补 ticker，`overdue` 改由 `combine(observeKbAll(), _date)` 驱动重算；`KnowledgeScreen` 的条目到期标记同步改用 `vm.date`
- **症状页「所选日期」跨零点悬空**：23:50 点「昨天」后过零点，`_selectedDate` 既不是今天也不是昨天 → 两个日期 Chip 都不选中。`_date` 变化时若所选日期不再合法则回落到今天

### 优化 · 重组与计算

- **知识库搜索框敲键整屏重组**：VM 里的防抖只护住了 DAO 查询，`uiState` 的 combine 仍随原始 query 立即重算 → 每敲一键，顶栏计数 / Chip 行 / 告警 Banner / 列表全部重组。搜索框改为**本地 state + 防抖后再推 VM**（`LaunchedEffect(queryText)` + `delay(DEBOUNCE_MS)`），敲键期间只有输入框自身重组
- **知识库冗余 Flow 清理**：`overdue` 的 `combine(flowOf(Unit))` 等价于 `map`，改为 `combine(observeKbAll(), _date)`（同时修了上一条的日期冻结）；`uiState` 里对分类结果的 `filter { it.category == c }` 属冗余（分类已走 `observeKbByCategory`，DAO SQL 自带 `WHERE category`），去掉
- **补剂打卡 O(N·M) 扫描**：`WellnessScreen` 每个补剂行都对全部 `supLogs` 做 `any {}` 线性扫描（15×15=225 次比较/帧）。改为外层一次性算 `doneIds: Set`，行内改 `in` 查询
- **运动处方组合在主线程**：`ExerciseViewModel.uiState` 的 `ExerciseEngine.todayPlan`（含 filter + sort）加 `.flowOn(Dispatchers.Default)`，KB 扩容后不阻塞主线程；`feedbackPending` 的双层 `flatMapLatest` 简化为 `combine(_date, feedbackRefresh)` + 单层

### 对第二轮审查报告的三处更正（实测 / 查证）

1. **Strong Skipping 无需开启**：报告建议在 `build.gradle.kts` 加 `composeCompiler { featureFlags = setOf(StrongSkipping) }`——本仓库 Kotlin **2.0.20 已默认开启 Strong Skipping**（JetBrains 2.0.20 发布说明 + Android 官方文档均确认），无需配置；lambda 已由编译器自动 memoize，报告建议的 `rememberUpdatedState` 亦非必需
2. **Today 页 key 崩溃的真实路径**：报告称「同一药品的多个 PRN 项会 key 冲突」——实测 `MedicationRepository.buildTodayItems` 对每个 PRN 药只产出 **1 条**（`slotKey = null`），不会因此冲突；真实路径是同一药品**重复时间槽**（`take_times` 有重复值，旧 / 导入数据可能造成）。修法（`Pair` key）两者都覆盖
3. **ReportViewModel 无需日期 ticker**：`ReportRepository.overview()/trends()` 内部各自取 `LocalDate.now()`，且只在 `refresh()`（含 init）时求值——不存在「冻结在组合时」的问题（跨零点不自动刷新属可接受行为，非缺陷）

### 验证

- 单测 **149 条全过**（本批为纯结构性 / 时序修复，无新增可单测的纯函数；报告建议的 PDF 运算符优先级回归测试因需 Android `Context` 暂缓）
- release / debug 双包构建成功 + 正式签名验签
- 装机回归重点：①知识库搜索框敲键是否顺滑 ②复诊详情依次打开多条（内存无持续增长）③紧急卡用药区（若有结束日为昨天的药，跨零点后应消失）④补记症状后跨零点日期 Chip 状态 ⑤旧版备份恢复不受影响
- **仍在报告待办池**（改动面大的结构性重构，留待下一批）：6 个屏幕顶层 Flow 收集下沉到叶子、`MedEditScreen` 字段级拆分、`BackupScreen` 密码框拆分、`AppShell` 按需创建 ViewModel、`DateProvider` 抽象

## [v1.0.27] — 2026-09-19

补上规划缺口 A2：**备份恢复码**——口令遗忘的最后退路（此前口令遗忘 = 数据永久不可恢复）。v1.0.26 可直接覆盖安装（无数据库结构变更）。

### 新增 · 备份恢复码（信封加密 + 双密钥槽）

- **背景**：v1 备份格式口令直接派生密钥，别无退路——规划中恢复码是砍掉设备层后仅存的两层密钥之一，但一直未实现（`恢复码` 全库零命中）
- **机制**：备份文件升级为 **v2 信封格式（magic `ASHKBAK2`）**——随机 256-bit 数据密钥 DEK 加密内容；DEK 再分别被「口令」与「恢复码」包装进两个密钥槽（类似 LUKS keyslot），**任一可解**。槽 id 进 AAD 防槽交换攻击
- **码形**：160-bit SecureRandom → Base32 恰 32 字符，按 4 字符分组展示（8 组）；熵足够对离线暴力破解免疫，且不依赖用户选择强度
- **入口**：备份页新增「备份恢复码」卡片——生成 / 查看 / 重新生成（重生成有二次确认，仅影响之后的新备份）；弹窗等宽分组展示 + 可选中复制 + 抄写提示
- **存储**：恢复码经 Android Keystore AES-256-GCM 加密落盘（同 WebDAV 凭据模式），不随备份文件上传——本机丢失后靠抄写的那份
- **恢复入口**：恢复口令框直接输恢复码即可（解密时先按原样逐槽尝试，输入形似恢复码时再按归一化形态兜底——**小写、漏连字符、多空格等任意抄写形态均可解**）
- **兼容**：v1.0.5–v1.0.26 的旧备份（`ASHKBAK1`）永久兼容读取；pre-restore 快照同样带恢复码槽（用恢复码恢复时，快照仍可用同一恢复码解开）
- 未设恢复码时新备份为 v2 单口令槽（格式统一，之后设置恢复码零格式变更）

### A3（KDF 为 PBKDF2 而非规划写的 Argon2id）同批评估结论文档化

不引入 Argon2id：Android 无内置实现，引入 Bouncy Castle 有 provider 冲突史 / argon2 native 库需 +1MB APK；且 v2 格式每槽自带 `kdf`/`iter` 参数——**将来如需升级可在新槽内无破坏切换**，旧文件按头内参数解。PBKDF2-SHA256 ×120k 对自用场景边际收益小。架构铺路已完成，实现延后（HANDOFF 有决策记录）。

### 验证

- 单测 130 → **149**（`VaultCipherTest` 9→18：双槽口令/恢复码/任意抄写形态可解、伪恢复码不放行、槽交换被拒、v1 永久兼容、v2 槽结构；新增 `RecoveryCodeTest` 10 条：码形/归一化/字母表边界/Base32 已知向量）
- release / debug 双包构建成功 + 正式签名验签
- 装机回归重点：①生成恢复码 → 抄写 → 备份 → 故意输错口令 → 输恢复码应能解密 ②小写无连字符形态的恢复码也应可解 ③旧版本备份（v1 文件）恢复不受影响 ④一键恢复演练仍通过

## [v1.0.26] — 2026-09-18

补上规划缺口 A1：**紧急卡「当前用药」**（v3 M7 要求紧急信息卡含「过敏史 / 血型 / 用药 / 诊断」）。v1.0.25 可直接覆盖安装（无数据库结构变更）。

### 新增 · 紧急卡「当前用药」（自动汇总药单）

- **背景**：规划明确要求紧急信息卡含「用药」，但此前**紧急卡页面与打印版都不显示任何用药信息**——`Profile.emergency_med_summary` 字段有定义却无任何读写，等于完全没实现。急救场景最需要知道的「患者是否在用免疫抑制剂 / 生物制剂」恰恰缺失
- **做法**（用户拍板：自动汇总，不手工维护）：从在用药单自动生成清单，**免疫抑制相关类别——生物制剂 / JAK 抑制剂 / 传统 DMARD / 糖皮质激素——置顶并标注「免疫抑制」**，急救人员一眼即可看到感染风险来源
- **收录口径**：未归档且未过结束日期（结束日当天仍算在用）；每行显示 药名（含商品名）· 剂量 · 频次，注射药附注射周期
- **两处都补**：紧急卡页面（信息卡区，此前完全无用药行）+ 紧急卡打印版 PDF（增「当前用药」分区）。`EmergencyCard` 增 `meds` 字段，`ReportViewModel` 与 `EmergencyViewModel` 两处导出同时生效
- **未建档也显示**：用药与健康档案相互独立——档案为空时仍完整显示药单（急救场景尤甚）
- **单页保护**：最多列 12 条，超出显示「另有 N 种未列出」；PDF 侧单行超长以省略号收尾，保住「打印版一页可读」的设计前提
- 存在免疫抑制类用药时，分区末尾附一行提示：「含免疫抑制 / 生物制剂类用药，感染风险较高——就诊时请告知医生。」

### 实现

- 新增纯函数 `domain/EmergencyMeds.kt`：活跃药物筛选（未归档 + 结束日期口径）/ 免疫抑制判定 / 置顶汇总 / 条数封顶，无 Android 依赖、可单测
- 新增 5 条文案：`emergency_meds_section` / `_tag_immunosuppressant` / `_empty` / `_more` / `_note`

### 验证

- 单测 114 → **130**（新增 `EmergencyMedsTest` 16 条：归档与结束日期口径、四类免疫抑制标注、置顶与截断优先、商品名拼接、剂量频次文案、空药单）
- release / debug 双包构建成功 + 正式签名验签
- 装机回归重点：①紧急卡页面应出现「当前用药」，生物制剂等条目带「免疫抑制」标签 ②打印版紧急卡 PDF 应有同一分区与提示行 ③药单清空后显示「（无在用药物记录）」 ④未建档时用药仍应显示

## [v1.0.25] — 2026-09-18

依据《ashkb Compose/UI 性能审查报告》（基线 v1.0.23）执行第一批：**用户可感知的功能性缺陷 + 低风险性能项**。v1.0.24 可直接覆盖安装（无数据库与功能变更）。

### 修复 · 跨零点日期冻结（5 个 ViewModel）

- **现象**：晚上打开 App 放到零点之后回来，「今日」页仍是**昨天**的日程 / 打卡 / 运动计划；症状、复诊页同理
- **根因**：`TodayViewModel` / `WellnessViewModel` / `ExerciseViewModel` / `CheckupViewModel` / `SymptomViewModel` 都在**构造时**求值 `val date: LocalDate = LocalDate.now()`，而 ViewModel 绑定 Activity，进程存活期间该值永不更新
- **修复**：改为 `MutableStateFlow<LocalDate>` + `init` 内的**到下一零点触发并循环**的 ticker；所有依赖日期的查询流走 `_date.flatMapLatest { ... }`。对外 `date` 仍是同名取值属性，调用点无需改动
- 注：审查报告只列了 3 个 VM，实测本库有 **5 个**（复诊、症状两处一并修掉）

### 修复 · 换药表单旋转屏幕丢输入（MedEditScreen）

- 17 个表单字段原先全是 `remember { mutableStateOf(...) }`——旋转屏幕即清空全部已填内容，医疗录入场景属严重体验缺陷
- 改为 `rememberSaveable`（共 21 处，含后续新增字段），旋转 / 系统回收后输入保留

### 修复 · 药品列表溢出屏幕且不可滚动（MedsScreen）

- 药品列表原先用普通 `Column` + `forEachIndexed`，**既无虚拟化也无滚动容器**——药品超过一屏即溢出，后面的药看不到也点不到
- 改用 `LazyColumn` + `items(meds, key = { it.id })`

### 修复 · 列表 item 缺 key（CheckupLists）

- 化验 / 复诊 / 疫苗三处 `items(...)` 未指定 key，补 `key = { it.id }`——避免列表状态错位，也为后续增删动画留出正确语义

### 改进 · 67 处 `collectAsState()` → `collectAsStateWithLifecycle()`（13 个文件）

- 原先所有屏幕用 `collectAsState()`，**不感知生命周期**：App 进后台后 Room 的 InvalidationTracker 观察者仍在收流，回前台时多条流同时发射触发重组风暴
- 依赖 `androidx.lifecycle:lifecycle-runtime-compose` 早已引入，无需新增依赖；带 `initial` 参数的调用点同步改为 `initialValue =`

### 改进 · TrendChart 绘制期零分配

- Canvas 绘制 lambda 内原先每帧新建 2 个 `Path`、1 个 `Brush`、`ticks.size` 个 `PathEffect`，并调 5 次 `textMeasurer.measure`（走 Skia paragraph 构建，最贵）——动画期 60fps 下必然掉帧，报表页 6 图并排时最明显
- 全部提到绘制外并用 `remember` 缓存（虚线样式、折线/填充 Path 复用 + `reset()`、填充 Brush、Y/X 轴刻度文本布局、阈值 chip 与选中气泡文本）；绘制结果与原实现逐字符等价，**函数签名与调用点未变**

### 改进 · 图表数据源 remember（修复折线图入场动画反复重播）

- `ReportScreen` 6 处 `TrendPoint` 映射与 `WellnessScreen` 体重点集原先未 `remember`——`List.map` 每次返回新实例，而 `TrendChart` 的入场动画以 `points` 为 key，导致任意一次父级重组都会让图表**从头重播动画**（表现为闪烁）
- 各自 `remember(源数据) { ... }` 包一层

### 改进 · 化验页派生计算 remember

- `CheckupLabImaging` 的 `groupBy` / `maxOfOrNull`（上一版新增的日期分组折叠代码）与 `partition` 原先每次重组重跑；前者还写在 `LazyListScope` 内（非 Composable 作用域），现上提到 `LazyColumn` 之外并 `remember`
- `CheckupViewModel.labResultsFor(id)` 原先每次调用返回**新冷流**，导致化验详情对话框列表在父级任何状态变化时闪一下；改为按 id 缓存的 `StateFlow`

### 审查报告事实更正（据实测）

- Room 版本：报告写「v6」，实为 **v9**（报告自身架构图处又写「v9 迁移」，前后矛盾）
- 实体数：报告写 27，实为 **25**
- 冻结日期的 ViewModel：报告列 3 个，实为 **5 个**
- 「任意一次数据变化都重组整个屏幕」略有夸大——Compose 仍会跳过参数未变的子 Composable，准确说法是父函数体每次重跑（含列表构造、闭包构造、派生计算）

### 本批未做（属结构性重构，另行排期）

MedEdit / Backup / Knowledge 的字段级 Composable 拆分、`BackupViewModel`/`ReportViewModel` 合并为单一 UiState、Compose Strong Skipping Mode、`DividerList` 展平进父 `LazyListScope`、Sheet 内嵌套滚动改造、`AppShell` 按需创建 ViewModel。

### 验证

- 既有 114 条单测全部通过；release / debug 双包构建成功 + 正式签名验签
- 装机回归重点：①零点后（或把系统时间调过零点）回 App，今日页应切到新的一天 ②换药表单填一半旋转屏幕，内容不丢 ③药品列表超过一屏时可滚动 ④报表页 6 个折线图入场动画只播一次、不闪烁
- 说明：本次改动以 UI 结构为主，属设备实测项，建议装机后按上述四点验证

## [v1.0.24] — 2026-09-18

文案资源化收尾（v1.0.10 §遗留项）：通知 / ViewModel / PDF 三层硬编码中文下沉 strings.xml；顺带修复 PDF 用药行打印 `null` 的缺陷。v1.0.23 可直接覆盖安装（无数据库与功能变更）。

### 修复 · 复诊报告 PDF 口服药行打印字面量 `null`

- **现象**：复诊报告 PDF 的「当前用药」区，成分为口服的药（以及未设注射周期的注射药）会打印成 `· 甲氨蝶呤｜10mg｜每日两次｜口服null`
- **根因**：`x + y + z?.let{…} ?: ""` 中 `+` 的优先级**高于** `?:`，实际解析为 `(x + y + z?.let{…}) ?: ""`——elvis 作用于整个拼接结果（恒非空）从不触发；`injCycleDays` 为 null 时 Kotlin 的 `String.plus(Any?)` 把字面量 `"null"` 拼了进去
- **修复**：注射周期段先落成局部值再拼接。**这是打印给医生的报告，属影响输出正确性的缺陷**

### 改进 · 文案资源化（三层共 124 条下沉 strings.xml）

- **通知层**（`NotificationHelper`，9 条，`notif_` 前缀）：渠道名称 / 描述、服药提醒标题与正文（含加急态）、「已服用」动作按钮
- **ViewModel 层**（`Backup` / `Report` / `Knowledge` / `Emergency`，36 条，`vm_` 前缀）：全部 snackbar 提示（备份 / WebDAV / 恢复五步 / 演练 / 档案 JSON / 报表与紧急卡 PDF 失败）
  - `KnowledgeViewModel` 无 Context，其分类标签 `KB_CATEGORIES` 改存资源 ID（Int），在 `KnowledgeScreen` 的 `FilterChip` 内用 `stringResource` 解析——与 v1.0.10 对「底栏 Tab / 复诊五 Tab」的处置方式一致
  - `vm_emergency_pdf_failed` 被 `ReportViewModel` 与 `EmergencyViewModel` 两处复用（原文相同，合并为一条）
- **PDF 层**（`ReportPdfWriter`，79 条，`pdf_` 前缀）：复诊报告与紧急卡的全部标题 / 字段名 / 分节标题 / 空态说明 / 免责声明，以及分期与用药频次的映射文案
- **保持不变**（非 UI 文案，属标识符而非可翻译文本）：MIME 类型、`exports` 目录与文件名、FileProvider authority、通知渠道 ID、DB 枚举比较键（`injection`/`high`/`stable` 等）、`joinToString("；")` 的数据分隔符、KDoc 与注释
- PDF 版式零影响：79 条资源的渲染结果与原字面量逐字符等价（含分隔符与空格位置），行数 / 分页点 / 折行位置均不变

### 边界说明

`data/` 与 `domain/` 层的异常消息与领域标签（如 `WebDavClient` 的 `DavException` 文案、`Labels` 枚举标签、`ClinicalThresholds` 说明、AI 导入模板）**未资源化**，原因：①domain 层按设计保持纯 JVM（无 Android 依赖、可单测），注入 Context 会破坏该边界 ②AI 导入模板是提示词文本而非界面文案 ③种子数据与枚举键是数据而非 UI。

### 验证

- 既有 114 条单测全部通过（本次为文案搬迁 + 一处缺陷修复，无新可测纯逻辑）
- release / debug 双包构建成功 + 正式签名验签
- 装机回归重点：导出复诊报告 PDF，确认「当前用药」口服药行**不再出现 `null`**；服药提醒通知（含加急重复提醒）文案正常；备份 / WebDAV / 恢复 / 档案导入导出的提示文案与 v1.0.23 一致

## [v1.0.23] — 2026-09-18

体验优化：化验 Tab 日期分组折叠（HANDOFF 待办池遗留项）。v1.0.22 可直接覆盖安装（无数据库与功能变更）。

### 改进 · 化验列表日期分组折叠

- **背景**：化验 Tab 此前按日期分组、全部展开（组内异常置顶 + 正常项折叠 + 翻页均为 v1.0.7 已做）——历史化验次数多后，每次进页面都被几十个全展开的旧日期撑得很长，翻屏找最近的报告很费劲
- **改法**：每个日期分组卡片头部新增「展开 / 收起」按钮（图标 + 文字），收起时只剩日期 + 「N 项 · M 项异常」一行摘要
- **默认展开规则贴合复诊沟通导向**：**有异常项的日期** 或 **最近一次化验日期** 默认展开，其余默认收起——进页面第一屏即是要紧内容
- 折叠状态用 `rememberSaveable` + 稳定 item key 保持：翻页加载更早记录、列表滚动回收、旋转屏后展开/收起状态不丢失
- 「记录」Tab 的化验详情弹窗（单次化验）不涉及日期分组，不受影响

### 验证

- 既有 114 条单测全部通过（纯 UI 层改动，无新可测纯逻辑，不新增测试）
- release / debug 双包构建成功 + 正式签名验签
- 装机回归重点：进化验 Tab 应见有异常/最近一次的日期展开、纯正常的旧日期收起；点「展开 / 收起」切换后，翻页加载更早记录再回来状态应保持

## [v1.0.22] — 2026-09-18

技术债清理：ViewModel 状态流封装（代码审查报告 P2 项）。v1.0.21 可直接覆盖安装（无数据库与功能变更）。

### 改进 · 清除 `as MutableStateFlow` 强转（44 处）

- **背景**：`BackupViewModel` 与 `ReportViewModel` 此前的写法是 `val busy: StateFlow<Boolean> = MutableStateFlow(false)`——声明为只读类型、实参是可变实例，写入时再 `(busy as MutableStateFlow).value = true` 向下强转。这是运行时非受检转型：一旦有人把声明改成真正的只读实现（如 `stateIn` 产物），写入处会直接抛 `ClassCastException`，而编译期毫无提示
- **改法**：统一为 MVVM 惯用的「私有可变 + 公开只读」——`private val _busy = MutableStateFlow(false)` 搭配 `val busy: StateFlow<Boolean> = _busy`，写入走 `_busy.value`。与既有 `_stage` / `_davUrl` 等正确写法对齐，外部（Screen）只能 collect 只读流，可变性收口在 VM 内部
- 涉及 `BackupViewModel`（busy / message / davBackups / pendingRestore / pendingFileName / restoreResult，28 处）与 `ReportViewModel`（overview / trends / busy / message，16 处）；纯结构性重写，所有业务逻辑、消息文案、执行顺序逐行保持不变

### 验证

- 既有 114 条单测全部通过（本项为纯内部结构改动，无新可测纯逻辑，不新增测试）
- release / debug 双包构建成功 + 正式签名验签；装机回归重点：备份 / WebDAV / 恢复 / 报表 PDF 各入口的 busy 与提示行为应与 v1.0.21 完全一致

## [v1.0.21] — 2026-09-18

技术债清理：知识库检索优化（代码审查报告 P1 项）。v1.0.20 可直接覆盖安装（Room v8→v9 自动迁移）。

### 结论先行：不迁 FTS4（实证会让中文搜索失效）

- 审查建议「迁 Room FTS4 虚表或对 title 建索引」。**经本机 SQLite 实测，FTS4 会使中文子串搜索直接失效**：FTS4 内置分词器（simple / unicode61）按「字母数字连续段」切词，中文无空格分隔，一整句会变成一个 token——对「强直性脊柱炎患者用药注意事项」执行 `MATCH '强直'` 命中 **0** 条，而现状 `LIKE '%强直%'` 命中 1 条；`MATCH '强直*'` 仅在查询恰为句首时命中
- Room 只提供 `@Fts4`（无 `@Fts5`）；FTS5 的 `trigram` 分词器虽支持 CJK 子串，但依赖 SQLite 版本，minSdk 26（Android 8）不可靠
- 另：知识库为**固定 47 条种子、无用户新增入口**，种子 JSON 合计 93 KB——原「数据量增长后会变慢」的前提不成立；真正的开销来自**逐键查库**这一调用方式，而非缺少索引（`LIKE '%x%'` 前导通配符本就用不上索引）
- 故保留 LIKE 子串语义，改从三处降开销（见下）

### 改进 · 单列检索文本替代三列 OR

- `kb_entries` 新增 `search_text` 列（`title` + `summary` + `payload` 换行拼接）——每行谓词求值由 3 次降为 1 次
- 迁移 v8→v9：`ALTER TABLE` 加列并回填存量 47 条；种子导入同步写入（口径统一收口在 `domain/KbSearch`）
- **旧备份兼容**：恢复按「备份自身的列集」按名 INSERT（R9 机制），故旧备份（无此列）仍可正常恢复；恢复流程在双校验通过后、提交前按当前口径回填 `search_text`，等价于补跑 v8→v9——不回填会导致恢复后知识库搜索整库失配
- 检索文本不预先转小写：SQLite 的 `LIKE` 默认对 ASCII 大小写不敏感（`case_sensitive_like` 默认 OFF），小写化无必要且会引入 Kotlin（Unicode 折叠）与 SQLite `lower()`（仅 ASCII）的语义漂移

### 改进 · 查询防抖 + 结果上限

- 搜索框逐键查库改为**输入停顿 250ms 后查一次**（`KnowledgeViewModel` 在 query 流上加延迟分支，清空输入不进延迟、立即回落列表/分类视图）
- 查询加 `LIMIT 200` 安全上限（知识库规模远小于此，正常不触发）

### 验证

- 单测 107 → 114（新增 `KbSearchTest` 7 条：检索文本口径、中文子串命中、ASCII 大小写不敏感、空查询/未回填不命中、换行分隔防跨字段假匹配、常量约束）
- 全部测试通过；release / debug 双包构建成功 + 正式签名验签

## [v1.0.20] — 2026-09-18

装机冒烟反馈第五批（X 系列，3 项）。v1.0.19 可直接覆盖安装（无数据库结构变更）。

### 化验 · 偏高/偏低点击看参考范围（X1）

- 化验列表与化验详情弹窗中，点击「偏高 ↑」「偏低 ↓」彩色胶囊即在该行下方展开参考范围（如「参考范围 2.9 – 8.2 mg/L」）；只有单侧界限时按「≥x / ≤x」表述；未记录参考范围时如实说明
- 复诊沟通场景：医生问「正常值是多少」点一下就有，不用翻化验单原件

### WebDAV · 备份文件名带时间戳（X2）

- **背景**：原文件名按日命名（ashkb-backup-2026-09-18.ashkb），同一天第二次备份 PUT 同名文件直接覆盖——白天多次备份只有最后一份存活
- 文件名改为 `ashkb-backup-YYYY-MM-DD-HHmmss.ashkb`，同天多份互不覆盖
- 轮换策略适配：按「日 7 + 周 4 + 月 6」保留集合内每天只留最晚一份（同日旧份在下次轮换时清理，总量语义不变）；旧按日命名的存量文件照常列出/下载/轮换，视为当日 00:00:00
- 远程恢复列表排序修正：混合新旧格式时按规范化时间键排序，旧格式不再错误地排在新文件之前

### WebDAV · 新机直接恢复引导（X3）

- 「从 WebDAV 恢复」按钮在未配置 WebDAV 时，恢复区显示引导文案：换新机先「配置 WebDAV」登录同一账号，即可直接拉取服务器历史备份恢复，无需先在本机生成任何备份（v1.0.19 已支持该流程，本次补引导消除疑惑）

### 验收

- X1：化验 Tab / 记录 Tab 化验详情 → 点偏高/偏低胶囊 → 展开参考范围
- X2：同一天两次「备份到 WebDAV」→ 服务器 /ashkb/backup/ 出现两份带时间戳的文件；「从 WebDAV 恢复」列表两份都在、排序正确
- X3：新机（或清除数据后）→ 配置 WebDAV → 「从 WebDAV 恢复」直接列出旧备份并可下载恢复

## [v1.0.19] — 2026-09-18

装机冒烟反馈第四批（W 系列续，1 项新功能）。v1.0.18 可直接覆盖安装（无数据库结构变更）。

### WebDAV · 远程备份列表恢复（W4）

- **背景**：恢复此前只支持本地选 .ashkb 文件——换机 / 本地文件丢失后，明明 WebDAV 上有备份却取不回来
- **功能**：恢复区新增「从 WebDAV 恢复」按钮（配置 WebDAV 后可用）——打开即拉取服务器 /ashkb/backup/ 下的备份列表（PROPFIND Depth:1，含文件大小，按日期倒序最新在前），点击某份即下载到本机，随后走既有旁路解密五步恢复（口令校验 → pre-restore 快照 → 覆盖写入 → 双校验）
- **安全**：下载前对文件名做形状校验（仅放行 ashkb-backup-*.ashkb 且无路径字符）；沿用强制 HTTPS 与 Basic 认证；列表/下载失败给出明确原因（非静默）
- **验收**：配置好 WebDAV → 备份到 WebDAV 生成至少一份 → 「从 WebDAV 恢复」应列出该文件 → 点击下载 → 输入备份口令旁路解密 → 执行恢复

## [v1.0.18] — 2026-09-18

装机冒烟反馈第三批（W 系列，3 项修复）。v1.0.17 可直接覆盖安装（无数据库结构变更）。

### WebDAV · 轮换清理重写 + 全程阶段反馈（W1 / W2）

- **根因**：备份到 WebDAV 尾部的轮换清理原实现逐日盲发 173 个 DELETE（过去 180 天每天一发，绝大多数 404）——每个 404 也要一次完整 TLS 握手，坚果云上耗时数分钟；期间 busy 状态卡死全部按钮（含「测试连接」入口），用户既等不到反馈也无法再次操作
- **修复**：轮换改为 PROPFIND Depth:1 一次列目录，只 DELETE 服务器上真实存在且超窗的备份（请求数 173 → 1 + 实际过期数，通常 0–2 个）；列目录失败（服务器禁列）本轮跳过清理，不阻塞备份
- **阶段反馈**：备份全程分步显示当前动作（导出快照 → AES-256-GCM 加密 → 上传 → 清理过期备份），不再是干等一条静态「处理中…」
- **兜底**：备份全链路 120 秒总超时（防任何未预期挂起），连接 / 读取超时收紧（10s / 20s）——最坏情况下两分钟内必然出结果，busy 必然复位，全部按钮恢复可用
- **验收**：正常网络备份应在数秒到数十秒内完成并显示每一步；拔网线场景 120s 内报错且可再次测试连接

### BASDAI · 未作答按 0 提交 + 「无」可点（W3）

- **背景**：滑杆「点当前值零回调」缺陷两轮手势修复（v1.0.11 / v1.0.17）真机仍不可靠——用户实测「只有疲劳感、没有疼痛感」时，其余五题答不上 0、提交按钮不亮
- **修复（提交语义）**：BASDAI 语境 0 = 无症状——未作答的题按 0 计入总分，**至少作答一题即可提交**（防空记录）；「只有疲劳感」= 答 Q1 后直接提交，其余按 0 等价于逐题答 0。对话框内明示「已作答 N/6 题，未作答的按 0（无症状）计入总分」，总分实时预览（含按 0 补全）
- **修复（输入路径）**：评分控件两端标签可点——点「无」显式答 0、点「最重」设满分（当前值命中端点时标签高亮）；提供一条不依赖滑杆手势的 100% 命中路径，每日症状评分同步受益
- **验收**：新建 BASDAI 只答 Q1 即可提交，总分 = Q1/5；点「无」立即把该题记为 0（数字位从「—」变「0」）

## [v1.0.17] — 2026-09-18

装机冒烟反馈第二批（U 系列，7 项修复）。v1.0.16 可直接覆盖安装（无数据库结构变更）。

### 补剂 · 档案删除 + 服用历史查询（U1 / U3）

- **删除**：补剂档案每项新增「删除」入口（二次确认）——补剂从档案移除；已产生的服用记录快照自持、继续保留（可在备份中追溯），今日打卡状态不受影响
- **历史**：点击补剂行打开「服用记录」sheet——近 90 天已服次数 + 按日倒序的打卡时刻列表，「我什么时候吃过」一查即知；按 sup_id 弱引用或名称快照双路匹配，补剂删除后历史依然可查

### 营养与骨健康 · 记录删除（U4，误录场景）

- 体征：录入 sheet 底部「删除今日体征记录」（确认后当日回到未记录态）
- 体重：体重卡新增「管理」入口——近 30 天记录逐条删除（每条独立确认，说明对趋势图的影响）
- 身体指标：sheet 底部「删除这条记录」（删后回退到上一条）
- 饮食画像：sheet 底部「清除饮食画像」（回到未设置态，可重填）
- 忌口清单本就有删除，保持不变

### BMI 自动计算（U2）

- 身体指标 sheet：身高 + 最新体重齐备时 BMI 自动回填（按最新一条体重记录计算，身高 50–250cm 合理区间外不参与），下方注明计算依据；仍可手动覆盖，无体重时提示先记录体重

### BASDAI 评分 0 直选（U5）

- 根因：M3 Slider 对「落在当前值上的点按」不产生任何回调——未作答态滑杆停在 0，直接点 0 永远无响应，只能先动一下再归零
- 修复：滑杆上叠一层不消费事件的旁听手势，真点按（位移小于触摸阈值）按落点换算刻度并显式提交；未作答态点滑杆最左端即答 0，症状页全部评分控件同步受益；拖动 / 点轨道跳转行为不变

### 备份口令密码键盘（U6）

- 备份口令 / 恢复口令 / WebDAV 密码三处输入框统一 `KeyboardType.Password` + 关闭自动纠错——输入法（含微信输入法中英文键盘）不再出候选词，均为单行

### 复诊报告 PDF · 化验仅列异常项（U8）

- 近 180 天化验段从「全量前 20 项」改为「仅异常项」（高 ↑ / 低 ↓ / 异常 ⚠），标题标注「异常 X / 共 Y 项」；全部正常时明确说明，医生关注点直接聚焦

## [v1.0.16] — 2026-09-18

待办池清理第二批（C 组）：release 开启 R8 混淆与资源压缩。v1.0.15 可直接覆盖安装（无数据库与功能变更）。

### 构建 · release 开启 R8 混淆 + 资源压缩（C1 · 上架前必做）

- release 构建 `isMinifyEnabled` + `isShrinkResources` 双开：代码混淆（类 / 方法重命名）+ 死代码裁剪 + 资源压缩——逆向分析门槛显著提高，医疗数据类 App 上架前标配
- keep 规则（proguard-rules.pro）三层覆盖：
  - Room 实体全保留——备份引擎按「表列名 = 实体字段名」读写、种子 JSON 按字段名解析，字段名即磁盘数据格式，混淆即损坏
  - kotlinx.serialization 官方规则——Navigation-Compose 类型安全路由（Routes.kt 全部 @Serializable）经 `$$serializer` 合成方法反射查找，混淆会在运行时导航崩溃
  - Room / Compose / Navigation 由各自 AAR 自带 consumer rules 覆盖；manifest 组件 AGP 自动 keep；枚举常量名 R8 不混淆（`valueOf` 语义）
- 产物：mapping.txt 随构建生成于 `outputs/mapping/release/`（崩溃堆栈还原用，不随 APK 分发）
- 装机冒烟验证点（上架前必验）：冷启动 → 五 Tab 导航与二级页（路由反射）→ 备份导出 / 恢复演练 → WebDAV 探针 → PDF 导出

## [v1.0.15] — 2026-09-18

待办池清理第一批（A 组小修 + README 对齐）。v1.0.14 可直接覆盖安装。

### 修复 · 恢复双校验失败无自动回滚（审查 P2）

- **风险**：双校验发生在事务提交之后——校验失败时脏数据已落库，只能靠 pre-restore 快照人工找回
- **修复**：双校验移入恢复事务内，任一表行数或 SHA-256 不匹配即不提交、事务整体回滚——库保持恢复前状态；恢复台账与结果消息同步新语义（校验失败登记 FAILED 并注明已回滚）
- **顺带修复 v1.0.14 回归**：恢复旧备份（disease_stage=active）时，归一化 UPDATE 先于校验执行导致 profile 表 SHA 必不匹配、恢复被误报为校验失败；现校验针对备份原文，归一化（与 Room 迁移 v7→v8 同义）移至校验通过后、提交前——恢复旧备份 = 恢复 + 补跑数据迁移

### 隐私 · 分享产物残留清理

- 明文档案 JSON / 复诊报告 PDF / 紧急卡 PDF 写入 files/exports 后原本无限期残留；现应用启动时自动清空该目录（分享动作本身不受影响，导出物在分享时仍存在，下次启动清除）

### 修复 · 通知权限反复弹窗

- 每次冷启动无条件申请 POST_NOTIFICATIONS，被拒后仍反复触发系统弹窗；现仅首次冷启动请求一次（落「已询问」标记），此后不再打扰，可随时在系统设置中自行开启

### 代码清理与文档

- 删除 MeViewModel.saveMedication 中未收集的死代码 Flow
- README 对齐现状：版本号 / 97 条单测 / Room v8（25 实体表） / 运动判读口径修正（疾病分期三态 + 脊柱活动度判读，疼痛 / 晨僵 / 体温为参考展示）；备份说明文案表数修正（27 → 25）

## [v1.0.14] — 2026-09-18

修复计划第三批（R1 / R8）：疾病分期三态化、恢复表名白名单。v1.0.13 可直接覆盖安装（数据库自动迁移 v7→v8）。

### 改进 · 疾病分期三态化（R1 · P0）

- **背景**：原分期只有「活动期 / 缓解期」二态，药物控制下的稳定与急性发作无法区分——两类人群被压进同一档保守过滤，控制中用户被过度限制
- **改进**：分期改为三态——**缓解期（stable）/ 控制中（controlled）/ 发作期（flare）**，档案编辑页三选一；「未评估」仍单独存在，引擎按发作期保守处理
- 运动引擎按三态取矩阵键（不再二值化）；**发作期当日处方只出 L1 轻柔项，红榜 L2/L3 一律暂停**（引擎级兜底，矩阵放行也拦）；控制中继承原「活动期」行为
- 存量数据自动迁移（Room v7→v8）：原「活动期」并入「控制中」，语义无损；旧备份恢复与档案 JSON 导入时同样归一化
- 兼容旧种子：v8 之前安装的运动知识条目矩阵只有 stable/active 两键，引擎回退按 active 键判读（行为不变）
- 「我」页、运动处方色带（三色区分）、PDF 报告同步三态文案
- **验收**：发作期当日处方只剩 L1；控制中行为与原活动期一致；新装 / 覆盖安装各验证一遍

### 安全 · 恢复表名白名单（R8 · P2）

- **风险**：恢复引擎逐表 DELETE + INSERT 时表名直接拼接 SQL——构造恶意备份携带任意表名（含反引号逃逸）可向任意表写入数据
- **修复**：恢复前校验备份中每个表名 ∈ 当前库真实表清单（sqlite_master 动态发现，随 schema 演进自动更新）；任一未知表名即整体拒绝恢复（事务开始前校验，拒绝时零写入）
- **验收**：构造含未知表名的备份恢复被拒且库无变化；正常备份恢复不受影响；本批共新增 9 条单测固化（共 97 条）

## [v1.0.13] — 2026-09-17

修复计划第二批（R2 / R3 / R4）：恢复语义二选一、WebDAV 强制 HTTPS、AI 导入未识别行提示。v1.0.12 可直接覆盖安装。

### 改进 · 恢复语义 UI 明示 + 二选一（R2 · P2）

- **背景**：原恢复为「按表覆盖」——备份里有的表整表替换，没有的表保留当前数据；旧备份恢复后并非回到备份时点，用户无感知
- **改进**：恢复确认页新增「恢复方式（二选一）」：**完整回滚**（默认——先清空全部用户表再按备份重建，真正回到备份时点）与**按表合并**（只覆盖备份里包含的表，其余保持现状 = 原行为），两种模式的后果文案写清
- 恢复台账与结果消息注明本次模式；取消恢复后选择重置为默认「完整回滚」
- pre-restore 快照两种模式均照常生成（误恢复退路不变）
- **验收**：用 v6 旧备份（无 imaging_records 表）恢复——选「完整回滚」影像记录清空、选「按表合并」影像记录保留

### 安全 · WebDAV 强制 HTTPS（R3 · P2）

- **风险**：全局 `usesCleartextTraffic="true"` 为兼容明文 http 服务器而开；WebDAV 走 Basic 认证，账号密码若经明文链路传输会被链路上任何人截获
- **修复**：①删除全局明文流量开关（targetSdk 34 默认即禁止明文）；②保存 / 测试连接 / 备份入口一律校验，`http://` 地址直接拒绝并提示「仅支持 https:// 地址」；③v1.0.5 及以前的旧明文配置若为 http:// 不再迁移，删除即失效
- README「数据与隐私」一节同步说明
- **验收**：填 `http://` 地址无法保存且提示明确；坚果云 https 链路 probe / 上传 / 回读比对 / 轮换全通

### 改进 · AI 导入「N 行未识别」提示（R4 · P2）

- **背景**：解析器对无法识别的行静默丢弃——AI 复读模板说明、格式漂移、空结果行都会被丢，用户不知道哪几项没进库
- **改进**：`parseLab` / `parseImaging` 返回结构新增 `skippedLines`（未识别行原文）；导入确认页显示「已导入 N 项 · M 行未识别」，点按可展开查看原始行，方便手动补录
- 影像解析：首个键值行之前无法归入任何字段的行计入（键行之后视为多行字段值，不计入）
- **验收**：粘贴含噪声的化验文本，M 与实际噪声行数一致且展开内容与原文一致；新增 2 条单测固化（共 88 条）

## [v1.0.12] — 2026-09-17

修复计划第一批（R6 / R5 / R7）：停药孤儿闹钟、演练写生产库、备份 schema 标签脱节。v1.0.11 可直接覆盖安装。

### 修复 · 停药后仍收服药提醒（R6 · P1，治本+兜底）

- **现象**：停用药品后，未来 7 天内仍按原计划弹出该药的服药提醒与升级重查
- **根因**：`stopMedication()` 归档后调 `rescheduleAll(活跃列表)`，而取消闹钟的 `cancelAllFuture()` 只遍历传入的活跃药——被停药品的闹钟无人取消；闹钟触发时 `medicationById` 能取到归档药（归档≠删除）、`slotsFor()` 又不检查归档标志，提醒照发
- **治本**：停药时先单独取消该药全部未来闹钟（request code 算法对归档药同样成立），再重排活跃药
- **兜底**：闹钟触发时查库发现药品已归档 → 静默取消通知并终止，防任何其他路径残留的孤儿闹钟（含重启后 BootReceiver 无法取消的场景）
- **验收**：停用每日口服药后，未来 7 天不再收到该药任何提醒与重查（`adb shell dumpsys alarm` 无该 medId 残留闹钟）

### 修复 · 恢复演练对生产库全量覆盖丢数据（R5 · P1，方案A旁路副本）

- **现象**：演练流程为「导出 → 加密 → 解密 → **真实写回生产库** → 复核」；导出到写回的窗口内，通知栏打卡 / 闹钟 / BootReceiver 的任何写入会被恢复的 DELETE 抹掉，且复核的两份快照都不含该行——**数据丢了，演练还报告成功**
- **修复**：演练前生产库 WAL checkpoint 后整库复制为临时副本（独立 Room 实例打开），导出→加密→解密→恢复→双校验→复核全程在副本上跑；结束关闭并删除副本，**生产库零写入、可正常使用**（对齐备份协议 §6「演练用旁路模式」的既有规定）
- 台账照旧登记 DRILL；演练详情注明「旁路副本，生产库零写入」
- **验收**：演练进行中从通知栏点「已服用」，打卡记录不丢；副本文件无残留

### 修复 · 备份 schema 标签与 Room 版本脱节（R7 · P2）

- **现象**：备份头写 `schema_version=6`，但 Room 已是 7（v7 加了 imaging_records 表）——标签失真，未来版本兼容判断会误判
- **修复**：标签改为运行时从 `PRAGMA user_version` 派生（即 Room 当前版本），随迁移自动演进，**杜绝再次脱节**；恢复/导入的版本闸门同步改用派生值
- 兼容性：v6 旧备份仍可正常恢复（6 ≤ 7，列集兼容逻辑已在 verifyAgainst 实现）；未来 R1 升 v8 时备份标签自动跟随
- 单测：VaultCipherTest 改用本地 schema 值（派生函数依赖 SupportSQLiteDatabase，纯 JVM 不可构造）

## [v1.0.11] — 2026-09-17

修复评分滑杆「答 0 无法提交」的输入缺陷（BASDAI 六题必须全部作答，0 选不上）。v1.0.10 可直接覆盖安装。

### 修复 · 评分滑杆点按当前值不落账

- **现象**：今日症状自评 BASDAI 每个选项都作了答、写了备注，提交按钮仍不亮；实际是每个选项都得选 1-10，「0」永远选不上
- **根因**：Material3 Slider 对「落在当前值上的点按」不回调 `onValueChange`（值未变化即丢弃）。评分未作答时滑杆显示 0，患者答 0 点在滑杆左端 → 点按被静默吞掉 → 该题保持「未记录」→ 提交按钮因校验不过而禁用
- **修复**：记录手势期最近原始值，以 `onValueChangeFinished`（任何点按 / 拖动收尾必回调）兜底提交——点在 0 上即记录为 0，与 1-10 行为一致
- **顺带**：未作答态数字位显示「—」替代「0」，「未记录」与「记录为 0」不再混淆
- 影响范围：BASDAI 六题、每日症状（夜间痛 / 整体疼痛 / 心情 / 睡眠 / 疲乏）、发作峰值疼痛

## [v1.0.10] — 2026-09-17

UI 文案资源化（UI 改版方案 PR4）：硬编码中文抽取至 strings.xml。v1.0.9 可直接覆盖安装。

### 改进 · 文案资源化（国际化基建）

- UI 层约 680 处硬编码中文文案抽取为 `stringResource` 调用，`strings.xml` 收录 650 条资源（含插值模板 `%n$s` 占位符），后续多语言 / 文案统一维护不再需要逐文件改代码
- 覆盖范围：静态文案（581 条）+ 简单插值模板（66 处，如「注射 药名」「备份台账（N）」）+ 语义描述（滑杆 contentDescription）等特例
- 结构性适配：底栏 Tab、复诊五 Tab、AI 导入枚举等由「构造期固定文案」改为 `@Composable` 标签函数，遵循 Compose 资源加载约定

### 修复 · 备份解密契约

- `VaultCipher.decrypt` 对损坏文件头的 JSON / Base64 解析异常未兜底为 `VaultException`，特定篡改下会以运行时异常逃逸（单测「AAD 绑定防跨协议改头」间歇性暴露）；现统一转译为「文件头损坏」

### 遗留

- ViewModel 层消息（snackbar 文案）、NotificationHelper 通知文案、PDF 直绘文本仍为硬编码，留待后续版本（需注入 context，模式不同）

## [v1.0.9] — 2026-09-17

UI 改版方案收尾：启动图标品牌色同步与文案细节。v1.0.8 可直接覆盖安装。

### 改进 · 启动图标品牌色同步

- v1.0.7 起应用主色已由 teal（#0E7A6E）换为深灰蓝（#416476），但启动图标背景仍为旧 teal，本次同步为新主色，桌面图标与应用内主题观感一致（UI 改版方案 §14 品牌一致性遗留项）

### 改进 · 文案细节

- 发作历史列表日期范围连接符由「→」改为「至」，进行中的发作显示「起始日 至今」（UI 改版方案 §4.1：禁止用字符排版）

## [v1.0.8] — 2026-09-17

化验单展示面向复诊沟通优化。v1.0.7 可直接覆盖安装。

### 改进 · 报表页数据备份入口

- 「数据备份（R20）」由纯文字说明改为可点击导航行，直达「备份与数据」页（原需绕道「我的」页）

### 改进 · 化验单展示（复诊 / 医生沟通）

- **异常项置顶**：每个日期分组内偏高 / 偏低指标排在最前（复诊时先看要紧的）
- **正常项默认折叠**：正常指标收进「展开正常项（N）」，点按可展开 / 收起；异常与正常区之间加分隔线
- **翻页加载**：化验列表默认显示最近 100 行，底部「加载更早的化验记录」每次追加 100 行，全部加载完按钮自动隐藏（数据本身全量永久保存在库里，仅列表有显示窗口）
- 「化验」Tab 各日期分组与「记录」Tab 的化验详情弹窗同步生效；AI 导入的解析预览保持报告原顺序（便于与纸质单核对）

## [v1.0.7] — 2026-09-16

按《ASHKB UI 改版方案》落地设计系统与主要页面重构；修复注射部位无法选上臂的问题。v1.0.6（正式签名）可直接覆盖安装。

### 修复 · 注射部位选择

- 生物制剂（依那西普等）注射部位新增「左上臂 / 右上臂」（原仅大腿 / 腹部共 4 个部位）
- 部位选项改自动换行布局（FlowRow），窄屏下不再截断

### 修复 · WebDAV 连接测试失败（HTTPS 下 MKCOL 实际未发出）

- **根因**：Android 的 `HttpsURLConnectionImpl` 把真实实现藏在 `delegate` 字段指向的 `HttpURLConnectionImpl` 里，原反射覆写直接在包装类上找 `method` 字段，找的是无效影子字段且失败被静默吞掉——MKCOL 请求实际按 **GET** 发出，服务器自然返回 404「资源不存在」。地址与密码都对也照样报「MKCOL 失败：HTTP 404」
- 修复反射逻辑：先解引用 `delegate` 再沿类层级找 `method` 字段覆写，失败时明确报错而非静默降级
- 测试连接改为先 PROPFIND 检查服务器地址，按状态码区分原因：404 = 地址在服务器上不存在（附坚果云正确地址示例）、401 = 账号或应用密码错误、403 = 无权限、3xx = 需改用跳转后的最终地址

### 新增 · 设计系统与导航架构

- **设计 token 主题**（`ui/theme`）：间距 / 圆角 / 字阶 / 色调 / 触控尺寸统一收口，新增深色模式（`values-night`）
- **统一组件库**（`ui/components`）：SectionCard、StatusChip / AlertBanner（状态三重编码：文字 + 图标 + 颜色）、TrendChart（坐标轴 / 整数刻度 / 阈值线 / 拖动读数）、DividerList、表单与导航组件等
- **Navigation-Compose 路由**：二级页真正独立成页，页面切换不再丢失底栏导航状态
- **全局消息总线**（GlobalMessages → Snackbar）：操作提示不再逐条弹窗打断
- **领域收口**：临床阈值集中 `ClinicalThresholds`（依从 90/70、BASDAI ≥ 4 等）；枚举标签统一 `Labels`，界面不再出现英文枚举 key

### 页面重构

- **紧急卡**：反向设计——「120 急救」大按钮固定底部常驻；黑名单场景置顶横幅；事件记录迁 ModalBottomSheet；页面内可直接导出紧急卡 PDF
- **运动**：处方 hero 区（结合昨日疼痛 / 晨僵 / 体温展示判读依据）；黑榜拦截项置顶横幅；次日反馈表单迁 ModalBottomSheet
- **营养与骨健康**：体征 hero 区；体征 / 身体成分 / 饮食三组吸顶分组头；体重趋势图（TrendChart）
- **知识库**：搜索框与分类筛选吸顶；条目卡改为可点击 Surface；分类标签 StatusChip 化；详情「查看原文」改为按钮
- **症状与自评**：警报卡 StatusChip 三重编码；发作 / BASDAI 历史列表改 DividerList
- **复诊管理**：化验 / 影像 AI 导入迁 ModalBottomSheet；异常值区分偏高 / 偏低并三重编码
- **我的**：药单独立成页，药品与健康档案编辑从弹窗改为整页编辑
- **备份**：WebDAV 配置迁 ModalBottomSheet；恢复台账「查看全部」；校验结果 ✓ / ✗ 图标化
- **报表**：操作提示改全局 Snackbar；警告条 StatusChip 化

### 可及性

- 可点击元素最小 48×48dp；全部图标显式 contentDescription（装饰性图标由相邻文字承载语义）
- 状态展示三重编码（文字 + 图标 + 颜色），不单靠颜色区分
- Compose 层不再覆盖 FontWeight、不再使用魔法 dp，统一走主题排版与 Spacing token

### 验证

- 全量 86 条单元测试通过；release（正式签名）与 debug 包均构建成功

## [v1.0.6] — 2026-09-15

安全加固与健壮性（依据 v1.0.5 代码审查报告 P0/P1 项）。

### ⚠️ 升级须知（正式签名切换）

- **本版起 release 包改用正式签名**（独立 RSA-2048 密钥库，密码存 `local.properties` 不入库），此后所有版本均用该签名覆盖安装
- **手机上已装的 v1.0.5（旧 debug 签名）无法直接覆盖安装本版**：请先在旧版「我的 → 备份」完成一次全量加密备份（导出 `.ashkb` 文件并妥善保存），卸载旧版，安装 v1.0.6，再用备份文件恢复数据
- 密钥库 `ashkb-release.jks` 与密码请离线备份（密码管理器 / iCloud）——**丢失后应用将永远无法覆盖升级**

### 安全（P0）

- **WebDAV 凭据加密存储**：服务器地址 / 账号 / 密码改经 Android Keystore AES-256-GCM 加密后落盘（密钥保存在设备安全硬件中、不可导出），首次启动自动迁移旧明文配置并删除明文
- **pre-restore 快照口令去硬编码**：恢复前的退路快照改用与主备份相同的口令加密（原为 APK 内可反编译提取的固定常量）；新版生成的退路文件可直接用当时恢复所用的备份口令解开
- **release 正式签名**：生成独立密钥库并接入构建（见上方升级须知），`local.properties` 缺失时自动回退 debug 签名保证可构建

### 健壮性（P1）

- **多步写操作事务化**（`HealthRepository`）：症状保存 + 警报评估、BASDAI 覆盖 + 历史收敛 + 警报、发作开始 / 缓解、运动次日反馈、补剂打卡、体征 / 体重保存、疫苗保存 + 活疫苗警报、化验单 AI 批量导入等改为单事务原子完成，中途失败不再留下半写状态
- **备份导出读事务**（`BackupEngine.export`）：全库导出锁定同一快照，避免导出期间被并发打卡写入污染

### 代码质量（P1）

- 拆分超长 Composable（纯移动、零逻辑改动）：`CheckupScreen.kt` 946 行 → 主框架 / 列表 / 表单 / 化验影像 4 文件；`SymptomScreen.kt` 628 行 → 主框架 / 表单 / 卡片 / 弹窗 4 文件

### 验证

- 全量 86 条单元测试通过；release（正式签名）与 debug 包均构建成功

## [v1.0.5] — 2026-09-15

全局界面排版排查修复：消除各页面文字零间距、拥挤甚至堆叠的问题。

### 修复 · 表单弹窗间距

- **健康档案建档 / 编辑**：整列表单零间距 → 统一 8dp 行距（称呼、诊断、年份、B27、分期、脊柱活动度、过敏史、血型、合并症）
- **添加药品（两步）**：字段 / 标签 / 选项条整列零间距 → 统一 8dp；药品匹配建议列表 4dp 行距；「已选时刻」由逐行堆叠改为一行汇总展示

### 修复 · 页面卡片与列表间距

- **紧急卡**：⚠ 图标与标题、事件日期与场景之间的水平间距（原先 Row 内误用竖向 Spacer 导致零间距）；「应急处理卡」标题与说明包裹容器不再堆叠；「我的信息」五行信息 3dp 行距；联系人姓名与关系 2dp
- **健康 Tab 首页**：标题与副标题包裹容器；入口卡图标与文字水平间距 14dp（原为零间距）
- **运动页**：「今日处方」「黑榜」标题与说明包裹容器；次日反馈弹窗标签与选项、两处分组间距
- **复诊管理**：复诊记录卡、疫苗卡、影像卡、化验卡统一 4dp 行内间距（原先日期 / 名称 / 医院 / 结论等零间距堆叠）
- **报表页**：统计单元格数值与标签、依从率明细两行、趋势图与日期轴间距
- **我的**：药单药品名与频次说明、提醒自检项目行间距
- **症状页**：登记发作弹窗（诱因 / 处理选项分组间距）、发作历史与 BASDAI 历史行内两行间距
- **今日用药**：跳过原因弹窗、注射部位选择弹窗分组间距
- **知识库详情**：标签与内容 2dp 间距、来源卡两行间距
- **备份页**：加密说明标题与正文间距

### 验证

- 全量 86 条单元测试通过；编译零错误（无新增警告）

## [v1.0.4] — 2026-09-15

检查报告 AI 导入：化验单 / 影像报告拍照发给 AI，按模板整理后粘贴回 App 即可入库。

### 新增 · 化验数据 AI 导入（复诊管理 → 化验 Tab）

- **AI 导入流程**：点「AI 导入化验单」→ 复制内置模板 → 连同检验报告照片发给任意 AI 助手（豆包 / ChatGPT 等）→ 把 AI 回复原文粘贴回来 → 解析预览 → 保存入库
- **解析能力**：逐项提取项目名、数值 / 文本结果（阴性 / ↑20 等）、单位、参考范围（支持 `2.9-8.2`、`≤5`、`9–50` 等全半角写法）、偏高 / 偏低标记；日期支持 `2026/7/31`、`2026年7月31日` 等写法自动归一
- **化验 Tab 总览**：按检查日期分组展示全部化验指标（含复诊记录关联项与 AI 导入项），异常项红色加粗，卡片头部汇总「N 项 · M 项异常」，医院名随导入保存
- **自动判读**：导入时按参考范围自动判读 high / low / normal（AI 标记优先），异常值红色高亮

### 新增 · 影像报告 AI 导入（复诊管理 → 影像 Tab）

- **支持类型**：MRI / 磁共振、CT、X 线 / X 光 / DR / 平片，报告类型自动归一
- **字段提取**：类型、日期、医院、部位、检查所见（多行）、结论 / 印象、与前片对比；「对比」自动并入备注
- **影像 Tab**：卡片显示日期 · 类型 · 集中部位 · 医院，结论首行预览；点开查看完整所见与结论；补录的历史报告带「（补）」标记

### 数据层

- 新增 `imaging_records` 表（数据库 v6→v7 自动迁移，旧数据无损），`imaging_records` 随备份引擎动态枚举自动纳入备份 / 恢复
- AI 导入解析器（`ReportImportParser`）为纯函数、无 Android 依赖，模板说明行 / 表头复读自动跳过

### 验证

- 新增 11 条解析器单元测试（化验 / 影像 / 参考范围 / 模态归一），累计 86 条全部通过

## [v1.0.3] — 2026-09-15

昨日自评可反复修改。

### 优化 · BASDAI 自评可编辑、可多次提交

- **同日覆盖语义**：同一天多次提交 BASDAI 不再产生重复记录，后一次覆盖前一次（主键复用，与每日症状一致）
- **编辑回显**：选中「今天 / 昨天」后若当日已有自评，对话框自动回显原值，修改后点「更新」覆盖
- **状态提示**：自评卡显示「<所选日期> 已记录（总分 X.X）」；按钮按状态显示「开始 / 修改 / 补写 + 今日 / 昨日自评」
- **补写标记**：非当天提交的自评带 `backfill` 标记，历史列表日期后显示「（补）」
- **重复行清理**：修复历史遗留的同日多条记录（保存时自动收敛为一条），避免趋势图出现同日双点、虚增「14 天内 ≥2 次 ≥4.0」复诊提醒计数
- 影响范围：BASDAI 弹窗与历史列表；数据库结构无变化（`backfill` 列为既有字段，本次启用）

### 验证

- 75 条单元测试回归通过

## [v1.0.2] — 2026-09-15

症状自评支持补写昨天。

### 新增 · 症状自评按日补写

- 「症状与自评」页新增记录日期选择：今天 / 昨天（补写），影响每日症状与 BASDAI 自评的回显与保存
- 漏记场景：昨天忘了记，切到「昨天」补写即可；已记录的昨日内容也可再修改（同日保存为覆盖更新，主键复用）
- 补写数据自动进入报表统计（依从率窗口、症状均值、趋势图均按记录日期聚合）
- 发作登记（开始 / 缓解）仍固定按实际当天记录，不受日期选择影响
- 覆盖昨天的发热 ≥38.5℃ / 眼部 / 神经红旗症状时，警报规则同样生效（按记录日期去重）

### 其他

- 切换记录日期时症状表单草稿重置，避免今天的半成品误存到昨天
- 75 条单元测试回归通过

## [v1.0.1] — 2026-09-10

首个公开发布版本。新增「每周两次」用药频次与通用名键自动匹配，修复注射类药品按周提醒静默失效问题，加固备份跨版本恢复兼容；75 条单元测试全部通过。

### 新增 · 每周两次（BIW）用药频次

- 适用场景：依那西普（恩利）25mg 每周两针、周一 / 周四固定日方案等医嘱；此前只能用「自定义周期 3 天」近似，与医嘱对不上
- 录入方式：频次选「每周两次」，分别选定两个注射星期（默认周一 / 周四）；两针星期相同时表单拦截提示
- 提醒行为：每个选定星期自动出注射卡 + 提醒（默认 09:00，可自定义时刻）；打卡支持部位轮换与批次号
- 数据层：`medications` 新增 `weekly_weekday2` 列，数据库 v5→v6 自动迁移，旧数据无损
- 降级保护：仅配置第一星期时仍按单星期出针，不会静默失效

### 新增 · 通用名键自动匹配

- 内置 38 条药品目录（通用名键 / 中文通用名 / 商品名 / 别名），覆盖 TNF 抑制剂、IL-17 / IL-23 生物制剂、传统 DMARD、NSAID、JAK 抑制剂、糖皮质激素、骨健康辅助用药及类别键（`nsaid`、`biologic` 等）
- 「通用名键」字段输入任意中英文实时建议；该字段为空时按「药品名」反向推荐
- 一键回填：通用名键 + 空缺的药品名 / 商品名 / 药物类别，用药核对清单随之立即生效
- 未收录词不显示建议、不瞎猜，保留手填兜底

### 修复 · 注射药「每周一次」不生成卡片

- 原行为：「每周一次」按口服甲氨蝶呤场景设计，注射途径选中后今日卡片与提醒均静默缺失
- 现行为：按所选固定星期正常生成注射槽位与提醒
- 影响面：其他频次录入的注射药不受影响；既有的注射 + 每周配置升级后自动生效

### 加固 · 备份跨版本恢复兼容

- 问题：数据库新增列（v6）后按当前库全列校验，恢复旧版本（v5 及以前）的加密备份会被 SHA-256 误判为损坏
- 方案：恢复校验改按「备份文件自身的列集」重算摘要；备份容器 SCHEMA_VERSION 升至 6
- 效果：v1.0.0 及更早版本创建的加密备份、WebDAV 云备份均可正常恢复

### 其他

- 复诊报告 PDF 频次映射支持「每周两次」
- 档案 JSON 导出 / 导入覆盖 `weekly_weekday2`

### 质量验证

75 条 JVM 单元测试全部通过，其中新增 19 条（BIW 排程 7 条、通用名目录 12 条）。

| 测试套件 | 用例数 | 覆盖范围 |
|---|---:|---|
| ScheduleCalcTest | 26 | 计划槽位：每日 / 每周 / 每周两次 / 每两周 / 自定义周期 / 按需，注射周期与 late 容差边界 |
| ExerciseEngineTest | 23 | R27 运动分级矩阵三分期判定、黑榜拦截、反馈判读 |
| DrugKeyCatalogTest | 12 | 通用名目录检索（中英文 / 别名 / 大小写）、建议上限、精确键、回填信息（新增） |
| BackupVaultCipherTest | 9 | AES-256-GCM 加解密往返、错误口令、密文与明文头篡改、中文明文无损 |
| BackupEngineTest | 5 | 备份逐表 SHA-256 清单、行序稳定性 |

单元测试覆盖 domain 纯函数逻辑；真机三机型提醒可靠性实测按 P5 自用验证手册进行中。

### 安装与升级

1. 从 [Release v1.0.1](https://github.com/weante/ashkb/releases/tag/v1.0.1) 下载 `ashkb-1.0.1-release.apk`（11.0 MB）
2. 直接覆盖安装，本地数据（药单、打卡、体征、备份台账等）全部保留
3. 首次打开确认提醒权限；精确闹钟权限重新授权后提醒自动重排

> 升级建议：在「我的 → 备份与数据」先执行一次本地加密备份（或 WebDAV 上传），并可通过一键恢复演练验证备份可用性。

`ashkb-1.0.1-debug.apk`（16.2 MB）含完整日志，仅建议问题排查时使用。

## [v1.0.0] — 2026-08-31

1.0 定版：完成 P0~P5 全部功能开发。

- 今日：药单管理（口服 / 注射 / 按需多频次）、今日打卡（餐前餐后、注射部位轮换、批次号）、精确闹钟提醒、用药核对清单
- 健康：体征记录、体重围度、补剂档案、饮食画像与忌口、复诊管理、紧急卡
- 报表：30 天依从率、BASDAI 走势与活动度阈值、自绘趋势图、复诊报告 / 紧急卡 PDF 导出
- 运动：R27 分级矩阵（三分期判定、黑榜拦截、运动后反馈）
- 知识：内置种子医学知识库，本地检索
- 我的：AES-256-GCM 加密备份、WebDAV 云备份、档案 JSON 导出 / 导入、备份台账、一键恢复演练
- 质量：56 条单元测试；测试中发现并修复 2 个真实缺陷（late 判定失效、非法时刻致提醒全灭）；提醒对开机 / 时区变更 / 权限回授自动重排
