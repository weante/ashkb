# ASHKB 状态交接文档

> **时点快照**：截至 **v1.3.2（versionCode 135）· 发布提交以 tag `v1.3.2` 为准 · 代码基线见 `git log -1 --oneline`（v1.3.0 补记功能发版，见 §7-D）**，**工作树干净**（发版提交见 `CHANGELOG.md` 的 `[v1.2.19]`）。v1.2.19 是**首页「今日用药」空态文案修正**——非用药日（如依那西普 BIW 的周三）`today` 为空时，卡片不再说「当前没有在用药品」，改为「今天没有需要服用的药」并说明「按当前用药方案，今天不是用药日」，出口从「添加药品」换成「查看用药方案」；判据抽成纯函数 `domain/TodayMedsEmpty.kt`（三态 `Kind`）并加 5 条 JVM 单测；`TodayViewModel` 新增 `activeMedCount`，只在空态卡内收集；中英各新增 3 条 strings；**无库结构变更**（`ASHKB_DB_VERSION` 仍 **21**）。上一版 **v1.2.18（versionCode 130）· 2026-11-18** 是**Compose 性能收尾 + 知识库导入去重**——三屏深层 Flow 下沉（`CheckupScreen` 8→1 / `SymptomScreen` 6→2 / `ExerciseScreen` 5→1）、`verticalScroll` **26 处 / 18 文件**清点并用 `VerticalScrollInventoryTest` 钉住分布、「多路 `MutableStateFlow` 合并」**论证后判定不做**（`ReportScreen` 已按 tab 收集，合并会让任何一次加载全页重组）；知识库导入按「分类 + 标题 + 正文」去重（重复数并入 `skipped`）；**无库结构变更**（`ASHKB_DB_VERSION` 仍 **21**）、**无新增 strings**；论证与分类表见 `docs/v1218-perf-audit.md`。上一版 **v1.2.17（versionCode 129）· 2026-11-18** 是**恢复演练的两处修正**（来源：`v1.2.15` 九条真机验收的用例 ① / ⑦，也是那一轮唯一的真缺陷）——① **`drill()` 补重入闸**：闸位在 `viewModelScope.launch` **之前同步翻转**（缺陷原状写在协程体内，真机连点两次各跑一遍，台账出现两条演练；`doRestore` 有仓库层 `RestoreGate` 的 Mutex 兜底，`drill()` 没有，所以闸必须同步）；② **补可见反馈**：进度块移入演练卡、按钮文案变「演练中…」（页尾 `BusyFooter` 在滚动容器最末、视口外，这正是历史「首次点击无反应」的成因）；新增 `BackupBatch2GuardTest` 三条静态守卫；**无库结构变更**（`ASHKB_DB_VERSION` 仍 **21**）。上一版 **v1.2.16（versionCode 128）· 2026-11-17** 是**知识库「个人条目」：完整编辑器 + 内容导入导出**——知识库从「只读的 48 条种子」变成「种子 + 我自己写的条目」，**无库结构变更**（`ASHKB_DB_VERSION` 仍 **21**），覆盖安装不需要跑迁移。上一版 **v1.2.15（versionCode 127）· 2026-11-05** 是**外部 UI 审查报告 `ASHKB-UI修改建议-v1.2.14.md` 的四批落地**（报告基线 `ab0b622`，作者无 JDK/Gradle/ADB、未构建未真机）：① **批次 1 P0-1 / P0-2 / P0-3**（提交 `5f98023`）——AI 导入 sheet 跨类型串味（另一类型的 `*_parsed` 仍为真时会把当前文本按另一种格式解析）、导入失败无 `try/catch` 致 `viewModelScope` 崩溃且顺手清掉草稿、急救二维码静默截断过敏（`MAX_ALLERGIES = 4`）；② **批次 2 P1-4 / P1-5 / P1-6**（提交 `3c9b1e0`）——附件同步与校验两入口共用互斥闸（原闸位在 `launch` 体内，协程调度空窗里两次点击都能穿过）、快照撤销的待确认块渲染在另一张卡内部（点下去像没反应），改为按 `RestoreOrigin` 由发起方自己渲染、病程删除补确认弹窗；③ **批次 3 U-1～U-5**（提交 `38c106d`）——输入框 / 底部 dock / 分段控件的读屏语义，图表与大字号自适应（`GridCells.Adaptive` + 三连格 `BoxWithConstraints` + 按钮 `FlowRow` + 四处弹层 `verticalScroll`），统计页 Loading/Error/Content 三态，疼痛单位与血压配色口径，容差页丢稿；④ **批次 4 V-1 / V-3**（提交 `a8bdff9`）——根 `Scaffold` 补 `contentColor`、趋势图补「逐日数值」可展开文本列表（新组件 `DailyValuesList`）。**报告里 V-2 与 V-4 经逐条核实不成立，未改**（V-2 引的代码本就在 `PrescriptionHero` 内部、处方确实是首屏第一个块；V-4 要的「step 2 返回先回 step 1」在 `MedEditScreen.goBackStep()` 里早已实现）。**无库结构变更**（`ASHKB_DB_VERSION` 仍 **21**），覆盖安装不需要跑迁移。上一版 **v1.2.14（versionCode 126）· 2026-11-04** 是**两个已提交但未发版的补丁首次对外交付**：① S-6 系统云备份整域排除（`backup_rules.xml` 与 `data_extraction_rules.xml` 的 `cloud-backup` / `device-transfer` 两段都改为五域 `path="."`，+ `BackupRulesCoverageTest` 5 条）；② 补记卡不随药单变化刷新（`TodayViewModel.init` 订阅 `observeMedications()`，+ `TodayYesterdayPendingRefreshTest` 5 条）；两者都漏在 v1.2.13 的发布提交 `373f4a9` 之外，故补发。上一版 **v1.2.13（versionCode 125）· 2026-11-01** 是三批攒着的改动一次发出（Compose 性能审查 ① 拆分 `BackupScreen` / B6 钥匙扣二维码从零重写 / 审查 §十 五问落地），发布提交 `373f4a9`，release id `430379076`。⚠️ v1.2.13 起有两条破坏性提示仍有效：① 备份 KDF 由 PBKDF2 换成 Argon2id，**旧版 App 打不开新备份**（旧备份在新版仍可打开）；② 库结构 **20 → 21**（`supplements` 加一列可空 `daily_max_unit`），从 v1.2.13 之前的版本直接升上来会一次跑完该迁移，**升级前请先做一份备份**。更早版本：v1.2.12（124，release `427925638`）、v1.2.11（123，release `424324363`，库结构 19→20）、v1.2.10（122，release `416558911`）、v1.2.9（121，release `410782041`）、v1.2.8（120，release `408053469`）。
> **v1.2.13 的三批内容**（原先各自未发版，本版合并）——① Compose 性能审查 ①：`BackupScreen` 从 1325 行拆成 8 个文件（纯结构动作、无行为变更）；② **B6 钥匙扣二维码从零重写**（7 个新 `domain/` 文件 + `QrPngWriter` + 三处接入，第四批 C2）；③ **审查 §十 五问的落地**：锁屏卡改 PRIVATE + publicVersion、三个医学缺口（活疫苗×免疫抑制药 / 补剂上限单位含 v20→**v21** 迁移 / 临界容差按项可配）、备份 KDF 换 Argon2id、恢复码查看前验设备凭证 + 剪贴板 60 秒清除。三者门禁分别 1137 / 1154 / **1210 条 / 145 文件**（detekt 0、lint 171 = 0 Error、verifySpecSync 过）。
> 本文按「**已完成 / 未验证 / 未实现 / 踩坑**」四桶组织，用于快速交接。
> ⚠️ **权威来源**：工程约定、交付流程、签名、GitHub 同步、逐版本回归清单以 `HANDOFF.md` 为准；版本历史以 `CHANGELOG.md` 为准；版本号以 `app/build.gradle.kts` 为准（v1.2.9 起**不再把单测条数抄进文档**，见根 `build.gradle.kts` 里 `verifySpecSync` 的注释）。
> **本文是快照，不是副本**——新增版本时只需更新本文件的「快照头」与第 2 节，**不要**在此重复维护约定性内容，避免又多一处需要同步的副本。

---

## 0. 交付状态速览

| 项 | 结果 |
|---|---|
| 工作树 | **干净，全部已在 `origin/main`**：代码基线 `2a2934b`（四阶段升级收官，其后仅有文档提交；HEAD 以 `git log -1 --oneline` 现查为准）；发布基线仍 `v1.2.19` / `eea5705`，代码基线之后的 lint 清零 / CI 提速 / 测试补强 / 依赖升级**均未发版**。历史：v1.2.13 发布提交 `373f4a9`（`release: v1.2.13 —— 三批改动一次发出`，含版本 bump + CHANGELOG + README + HANDOFF-STATUS + NEXT-SESSION）；此前 `5a3064c`（审查 §十 落地）、`82e661c`（C2 二维码）、`06628fc`（C1-① 拆分）、`7802220`（行数修正）、`b249190`（§7 / §3.2 口径重写）。附注标签 `v1.2.13`（tag 对象 `90e29f9`）→ `373f4a9`（远端已验证）。历史：v1.2.10 发布提交 `45b0435`（106 files / +7097 / −2044）；此前 `5ecbf33`（v1.2.9 裁决项 1）、`6285d69`、`86e50df`、`c0ee3b1`、`f68350b`、`b1781c8`（裁决项 3）。附注标签 `v1.2.10`（tag 对象 `0649fb2`）→ `45b0435`，`v1.2.9` → `c0ee3b1`（远端 `refs/tags/v1.2.10^{}` / `v1.2.9^{}` 均已核对）。发布记录回填（本行所在提交）随后推送 |
| 全量单测 | **全绿**（截至代码基线 `2a2934b`，其后仅有文档提交：163 类 / 1342 条 / 0 失败 / 0 错误 / 1 跳过；**2026-11-22 独立审查修复（含 F1/F4/F3/F6/F2/F5/F7/S1）后为 168 类 / 1373 条 / 0 失败 / 0 错误 / 1 跳过（未发版）**；以 CI 为准）；恢复失败注入（`RestoreRollbackTest` 4 条）、迁移路径反向证明（`MigrationPathProofTest` 15 条，变异探针实测 2 fail）、DateProvider 广播、WebDAV 凭据迁移、附件级联删除均已覆盖（见 §7-D 第 7 条）。历史：v1.2.9 起文档不写死条数；含 13 条 `MigrationPathProofTest`（起点 4..16 → 19）；androidTest 源集首个用例 `RealDatabaseSchemaTest` |
| 构建 | `testDebugUnitTest detekt verifySpecSync assembleRelease assembleDebugAndroidTest --no-parallel` → **BUILD SUCCESSFUL**（lintDebug 单独跑 0 issue；同一次并行调用会因 KSP 生成目录竞争报 `FileNotFoundException`，见 §7-D 第 7 条）。历史写法：`testDebugUnitTest assembleRelease assembleDebug` → BUILD SUCCESSFUL |
| APK 版本 | **v1.2.20 已由 CI tag 构建并发布（GitHub Latest）**：versionCode 132 / versionName 1.2.20，资产 5,591,577 B，sha256 `AE2CD0FB…D5F3B26`（CI 产物；本地同配置构建 5,591,577 B、`F784FAE5…B343F5B7`，仅签名时间戳不同）；上一版 v1.2.19 为 versionCode 131 / versionName 1.2.19，5,432,552 B，sha256 `F84955F8…5D58`，正式证书 `38ca80a6…d7d`。历史：v1.2.14 曾由 CI 构建并发布，`aapt2 dump badging` 核对 versionCode 126 / versionName 1.2.14，正式证书 `38ca80a6…d7d`（`apksigner --print-certs` 实测），**5,304,200 B**，sha256 `F864F93B…4735`（`gh api` 回读 `assets[].digest` = `sha256:f864f93b…4735` 逐字一致）。⚠️ 本地同源码构建的 `app-release.apk` 是 **5,304,204 B / sha256 `E84905BF…42F5`**——差 4 字节、摘要不同，签名块时间戳 + 打包顺序所致，不代表内容有差异；发布用 CI 产物。上一版 **v1.2.13** 为 versionCode 125 / 1.2.13（**5,304,008 B**，sha256 `9B06296F…D1B0`，本地同源码为 5,304,012 B / `6DDF9BF2…9565`）。上一版 **v1.2.11** 为 versionCode 123 / 1.2.11（**5,277,782 B**，sha256 `280EFC55…1938`；本地同源码为 `D66CF5A8…FB93A`）：`aapt dump badging` 核对为 versionCode 123 / versionName 1.2.11，正式证书 `38ca80a6…d7d`（`apksigner --print-certs` 实测，未回退 debug 签名）。⚠️ 本地同源码构建的 `app-release.apk` 是 **5,277,782 B / sha256 `D66CF5A8…FB93A`**——**体积相同、摘要不同**，因为 APK 内嵌 `META-INF` 签名块带时间戳、且 Gradle 打包顺序受文件系统枚举影响，**这不代表内容有差异**；发布用的是 CI 产物（C04 保证其证书摘要正确）。上一版 v1.2.10 为 versionCode 122 / versionName 1.2.10（本地构建，5,213,292 B） |
| 本版版本 | **versionCode 135 / versionName 1.3.2**；`ASHKB_DB_VERSION` **22**（v1.3.1 是库结构 **21 → 22**：`supplements` 加 `weekly_weekday` / `weekly_weekday2` / `cycle_days` / `start_date` 四列，并新增 `planned_supplement_slots` 表，迁移 `MIGRATION_21_22`；升级前请先备份） |
| 本版内容（v1.2.13） | **三批合并发布**（详见各行与文末三节）。上一版 v1.2.12 内容为：**C01 口令标签遗留修正**（v1.2.11 装机走查照出）：`backup_password_field` 中英标签由写死的「≥6 位」改为占位符 `%1$d`、调用点传 `BackupPasswordRules.MIN_LENGTH`，新增 `backup_password_too_short` 中英两条（口令不足就地红字说明，不再只是静默变灰），`BackupPasswordRulesTest` 补 1 条守卫（标签/提示不得写死数字 + 调用点必须传常量，只改字符串会缺格式化参数在运行期崩）。门禁 `E:\ASHKB\v1212-gate1.log` 全绿（**1137 条 / 136 文件**，detekt 0，lint 184 = 0 Error，verifySpecSync 过），真机复核标签已变「≥12 位」 |
| 已发布的历史改动（勿当未发布） | 以下三项均已随 v1.2.13 及之后版本发布，不是当前工作树的未发布改动。**① 补记卡不随药单变化刷新**（2026-11-03，真机反馈）：`TodayViewModel.init` 新增 `repo.observeMedications().collect { refreshYesterdayPending() }`——此前 `_yesterdayPending` 只在构造 / 跨日 / 本页打卡时重算，在别的页面停用或删除药品后补记卡仍挂着那支药（真机实证：删掉 `TestDrugB2` 后卡片仍在，重启才消失）。新增 `TodayYesterdayPendingRefreshTest` 5 条 + 负向对照；门禁 `E:\ASHKB\stale-pending-gate1.log` 全绿 **1220 条 / 147 文件**。**② 审查 S-6：系统云备份改整域排除 + README 知情披露**（2026-11-01）。`res/xml/backup_rules.xml` 原只有 `<exclude domain="database" path="ashkb.db" />` 一条，含义是「除 `ashkb.db` 外全都随系统备份走」——而 `shared_prefs/vault_config`（恢复码密文）、`webdav_config`（WebDAV 账号）、`files/backups/`、`files/checkup_attachments/`（**明文**附件）、`files/exports/`（**明文** PDF 与二维码 PNG）、崩溃日志全在范围内；现改为对 `database` / `sharedpref` / `file` / `root` / `external` 五域写 `path="."`，且 `data_extraction_rules.xml` 的 `cloud-backup` 与 `device-transfer` **两段都覆盖**。新增 `BackupRulesCoverageTest`（5 条纯静态解析：全域覆盖 / 两段都覆盖 / 禁 `<include>`（会覆盖同域 `exclude`）/ 清单仍 `allowBackup="false"` 且仍引用两文件 / 域名取值合法）；两次负向对照均命中。README 新增「已知的边界与取舍（知情披露）」五条：Argon2id 反向不兼容、S-2 单一 vault key 且改口令不换数据密钥、S-4 活动库明文（不防拿到已解锁设备的人）、S-6 云备份关闭、恢复码需设备凭证 + 剪贴板 60 秒清除。门禁 `E:\ASHKB\s6-gate1.log` 全绿 **146 文件 / 1215 条**（detekt 0、lint 171 = 0 Error）。当时未 bump 版本号（仍 125 / "1.2.13"），现已随 v1.2.13 / v1.2.14 发布 |
| 本版三批之一 | **C1-① `BackupScreen` 拆分**（2026-10-31，纯结构动作）：`ui/backup/BackupScreen.kt` **1325 → 332 行**，按分区拆出 7 个新文件（`BackupRestoreSection.kt` 306 / `BackupSyncSection.kt` 246 / `BackupSheets.kt` 181 / `BackupRecoverySection.kt` 179 / `BackupLocalSection.kt` 153 / `BackupLedgerSection.kt` 124 / `BackupFormat.kt` 26）；13 个跨文件符号 `private` → `internal`；detekt 基线 307 → 301（删掉 6 条：4 条 `MagicNumber` + 2 条 `MaxLineLength`，都是本次在代码里修掉/改名的条目失效，**没有新增豁免**）；`BackupPasswordRulesTest` 的源码断言由「读单个文件」改为「扫 `ui/backup` 整个目录」。门禁 `E:\ASHKB\c1-split-gate1.log` 全绿。已随 **v1.2.13** 发布。同批还有 **C2 B6 钥匙扣二维码从零重写**（7 个 `domain/` 文件 + `QrPngWriter` + 导出页卡片 / 紧急卡 PDF / 系统分享三处接入，门禁 `E:\ASHKB\c2-qr-gate2.log` 全绿 1154 条 / 138 文件）。**第三批（2026-11-01）：审查 §十 五问的落地**——锁屏卡 PRIVATE + publicVersion、三个医学缺口（活疫苗×免疫抑制药 / 补剂上限单位 + `ASHKB_DB_VERSION` 20→21 / 临界容差按项可配）、备份 KDF 换 Argon2id、恢复码查看前验设备凭证 + 剪贴板 60 秒清除；门禁 `E:\ASHKB\medgap-gate3.log` 全绿 **1210 条 / 145 文件**（detekt 0、lint 171 = 0 Error）。详见文末「审查 §十 落地」节 |
| 审查裁决进度 | **裁决项 1、2 已落地并发布（v1.2.9）；裁决项 3 已落地（随 v1.2.13 发布）**。① 对乙酰氨基酚 `MedClass.NSAID` → 新增 `MedClass.ANALGESIC`，`DrugInteractionKeys` 的 `nsaid`/`nsaid_longterm` 摘除 acetaminophen，新增 2 条回归（`MedicationInteractionChainTest`）；②「已结算」统一到 `AdherenceCalc.SETTLED_STATUSES` 唯一口径——删掉 `MedicationRepository.doneSlotRefs`、`ReminderReceiver` 改引 `settledSlotRefs`、`TodayItem` 新增 `partial`/`isSettled`、今日页 partial 不再显示成「漏服」也不计入待办，连带按铁律重写 4 条 detekt 复杂度（不进基线）并清掉 2 条签名过期的基线条目；③ **口服不再提供「每两周」**——新增 `ui/me/MedEditSections.kt` 的 `routeVisible`（chips 按 route 过滤 + 保留当前值逃生口）、`MedEditScreen.onPrimary()` 提交拦截 + `med_route_frequency_error` 红字，**domain 层刻意不动**（`ScheduleCalc.isCycleGatedBy` 只加 KDoc），新增 10 条回归（`MedRouteFrequencyGuardTest`）。其余 5 项待裁决；其中**裁决项 6、7 与审查第二、三批（含 §6.7）已落地、门禁全绿、未发版**（见文末「批次 B」）；另按维护者指令（m00936）落地**按需用药常驻首页 + 每天只记一次**（见文末「批次 C」） |
| B6 二维码 | **第一版已完整回退（回退后 grep 零命中），第二版从零重写完成、已随 v1.2.13 发布**（2026-10-31）：`domain/` 新增 `QrBitBuffer` / `QrSegment` / `QrEcc` / `QrReedSolomon` / `QrTables` / `QrCode`（552 行）/ `EmergencyQr` 共 7 个纯 Kotlin 文件（零第三方依赖），`ui/report/QrPngWriter` 负责矩阵 → PNG（含 4 模块静区）。验证双轨：Nayuki 参考实现 **27 组黄金向量逐格一致** + ZXing 3.5.3 **端到端解码 5/5 通过**；负向对照三层（改常量位 ⇒ 3 红 / 去 `distinct()` ⇒ 1 红 / 翻转 35×35 数据区 ⇒ 解码 `NotFoundException`）。原四缺陷（`placeSeparators` 漏两带、`writeFormatBits` 位映射、N3、N4）全部修正。详见文末「C2」节 |
| GitHub 正式版（Latest） | **v1.2.19**（2026-11-18，发布提交 `eea5705`，versionCode 131，资产 `app-release.apk` 5,432,552 B，sha256 `F84955F8…5D58`，CI 正式签名 `38ca80a6…d7d`）。四阶段依赖升级与 lint/CI 改进的后续文档提交**均未发版**。历史：**v1.2.15**（2026-11-05，release id `434532657`，资产 `ashkb-1.2.15-release.apk` 5,325,000 B，sha256 `0A9214B7…CF3F`，附注标签 `v1.2.15`（tag 对象 `f3ab84a4`）→ `7a00cc8`，**CI tag 构建、正式签名**（证书 `38ca80a6…d7d`），`release` job 3m38s 全绿、含 `Assert release signature matches expected SHA-256`，`build-and-test` 同轮 success）；上一版 **v1.2.14**（2026-11-04，release id `433414032`，资产 `ashkb-1.2.14-release.apk` 5,304,200 B，sha256 `F864F93B…4735`，附注标签 `v1.2.14`（tag 对象 `30f704b`）→ `0be35d8`）；上一版 **v1.2.13**（2026-11-01，release id `430379076`，资产 `ashkb-1.2.13-release.apk` 5,304,008 B，sha256 `9B06296F…D1B0`，附注标签 `v1.2.13`（tag 对象 `90e29f9`）→ `373f4a9`，**CI tag 构建、正式签名**，`build-and-test` 与 `release` 两条流水线分别 success——tag 触发的 `release` job 走正式签名并逐字比对 `ASHKB_EXPECTED_CERT_SHA256`）；上一版 **v1.2.12**（2026-10-29，release id `427925638`，资产 `ashkb-1.2.12-release.apk` 5,278,382 B，sha256 `F54DE718…E7DE`，附注标签 `v1.2.12` → `f39dead`）；上一版 **v1.2.11**（2026-10-26，release id `424324363`，资产 `ashkb-1.2.11-release.apk` 5,277,782 B，sha256 `280efc55…1938`，**由 tag 触发的 CI 正式签名构建产出**，`apksigner` 证书摘要 `38ca80a6…d7d` 与 `ASHKB_EXPECTED_CERT_SHA256` 逐字一致）；上一版 **v1.2.10**（id `416558911`，5213292 B，`109909e0…0186`）、**v1.2.9**（id `410782041`，5224936 B，`413f82b8…`）、**v1.2.8**（id `408053469`，5220504 B，`ece175f8…`）、**v1.2.7**（id `407916739`，5220504 B，`e09e6990…`）、**v1.2.6**（id `407329934`，5219392 B）与 **v1.2.5**（id `407329822`，5084704 B）——v1.2.11 的摘要取自**上传前对同一份 CI 产物**的 `Get-FileHash`（发布后 `gh api` 回读 `assets[].digest` 逐字一致）；v1.2.10 及更早六版为**本地构建**，摘要与本地 `Get-FileHash` **逐字节一致** |
| GitHub 预发布 | 无（v1.2.0 / v1.2.2 / v1.2.3 / v1.2.4 / v1.2.5 / v1.2.6 / v1.2.7 / v1.2.8 均已转正式版；历史预发布 v1.0.61 ~ v1.0.70 各页带「已被取代」横幅） |

> **最关键的一句话**：真机走查（Xiaomi 15 Pro / Android 16，被测制品 = v1.0.70 发布资产，SHA-256 逐字节一致）已完成：
> **Android 16 WebDAV 反射回归 / 8 通道 / 电池白名单 / 锁屏紧急卡 / 测试提醒 / 冷启动五 Tab 全部结项**；
> 走查发现的 3 处缺陷与新增的「删除已停用药品」随 **v1.0.71** 发布，真机复验 4 项全部正常，已转正（现已被 v1.0.72 取代）。
> **v1.0.72（现行 Latest）**：按小米官方《适配常见问题》§9/§10/§11/§12 落地权限引导与官方 action；并把真机定论的「**悬浮通知**（横幅）/「**在锁定屏幕上 → 显示通知及其内容**」（锁屏）」两个**每通道开关**路径写进 App；提醒自检整块移入二级页。
> **2026-09-27 22:10 追加**：**末级强提醒全屏已在小米上闭环**（锁屏亮屏全屏 + 通知挂 `fullscreenIntent` + 闹钟正常消耗）；横幅与锁屏可见由用户打开小米通道页两个开关后恢复，且**扛住版本升级**。
> 尚未走完的项：久坐窗口 / 免打扰静默与折叠 / 极简模式 / 运动页两块视觉确认 / 骶髂分期在档案卡与 PDF 的显示 + 档案 JSON 往返。

---

## 1. 已完成 · 已验证 · 已发布

**正式版基线 = v1.0.60**。

| 版本 | 内容 | 验证 |
|---|---|---|
| v1.0.58 | 趋势页拖动读数报出同日全部值 + 小多图收尾 | ☑ 2026-09-25 用户确认转正 |
| v1.0.59 | B5 多源提醒（复诊 / BASDAI / 运动三源独立 Scheduler + 3 通道 + 提醒设置面板） | ☑ 转正 |
| v1.0.60 | B8 免打扰时段 + 同时段多提醒合并推送（`DndWindow` 跨午夜纯函数 + 静默通道 + 通知组 summary） | ☑ 转正 |
| v1.0.43 / v1.0.52 | 升级链「取消-重建」修复 / 计划用药时间改时间选择器 | ☑ 已验（历史版本） |
| v1.0.35 / v1.0.36 | 附件接入 WebDAV 备份（v3 格式）/ 远端校验与补传 | ☑ 已验 |

**规划缺口池已全部结项**（逐条台账见 `HANDOFF-ARCHIVE.md` §三）：

- **A 类安全**：A1 紧急卡当前用药（v1.0.26）· A2 备份恢复码 v2 信封双密钥槽（v1.0.27）· A3 KDF 决策文档化（不引入 Argon2id，架构已铺路）
- **B 类功能**：B2 / B3 / B4 / B5 / B7 / B8 / B9 / B10 / B11 / B12 / B13 **全部落地**；**B1 已取消**（用户拍板）
- **C 类弱化实现**：C1 ~ C12 **全部落地**
- **D 类种子挂点悬空**：**已全部了结**（v1.0.64 补齐 `edu-003` 置顶）

---

## 2. 已完成实现 · **未真机验证**（本仓最大的一块待办）

以下 10 个版本**代码已写完、单测已覆盖、APK 已构建并上传 Release**，但都挂着 Pre-release。

| 版本 | 功能 | 真机验证要点 | 结构变更 |
|---|---|---|---|
| **v1.0.61** | B9 升级链第三级「强提醒（全屏）」 | 用药链末级是否拉起全屏 Activity；**Android 14+ 需 `USE_FULL_SCREEN_INTENT` 授权**，未授权应优雅降级为横幅；DND 静默时段**不应**升级全屏 | 无 |
| **v1.0.62** | C11 提醒可靠性收口 | 电池白名单真实状态 + 一键加入；各厂商自启动跳转（小米 / 华为 / 荣耀 / OPPO / vivo / 三星 / 魅族…）；**「发送测试提醒」10 秒后到点**端到端；从系统设置返回后自检状态应刷新 | 无 |
| **v1.0.63** | C12 首启免责声明门禁 | 首次安装全屏声明，**确认前不得进主界面**；确认后不再出现；三处自动提示统一前缀 | 无 |
| **v1.0.64** | B13 生活方式画像 | 建档表单可采集吸烟 / 久坐 / 睡眠 / 运动习惯；运动页出现「生活方式提示」块；登记吸烟后知识库「全部」视图置顶 `edu-003` | 无 |
| **v1.0.65** | B12 极简模式状态机 | 连续 3 天未记症状 → 弹原因询问（**不可点外部关闭**）；选「身体不适 / 住院」进极简（横幅 + 退出按钮，隐藏运动入口、保留告警与用药）；`ui_mode` 与 `minimal_since` 成对维护 | ⚠️ **Room v15→v16** |
| **v1.0.66** | B6a 锁屏紧急信息 | 开关（默认关）开启后，**锁屏界面**应看到常驻紧急通知（公开可见、不响不震）；关掉或无可显示内容则撤下；改数据后即时同步 | 无 |
| **v1.0.67** | C1 骶髂关节影像分期 | 建档表单 chips（未评估 + 0–IV）；「我的」档案卡 + 复诊报告 PDF 显示「III 中度」等；**档案 JSON 导出再导入不丢该字段** | ⚠️ **Room v16→v17** |
| **v1.0.68** | C8a 久坐起身提醒 | 提醒设置开开关（默认关）+ 间隔 30/45；**仅在 9:00–18:00 窗口内触发**；改窄窗口后陈旧闹钟应静默丢弃但**链不能断**；重启手机后仍连续 | 无 |
| **v1.0.69** | C8b 晨僵热身序列 | 昨日晨僵 <15 min 不展示；15–29 min 给一轮 L1 轻柔项（≤4 条）；≥30 min 加「明显延长 + 常提示炎症活动」；处方无 L1 项时给非处方通用提示 | 无 |
| **v1.0.70** | C8c 姿势 / 睡姿建议 | 运动页处方 hero 出现「姿势 / 睡姿建议」块（日常姿势 2 条 + 睡姿卧具 3 条 + 来源行 + 免责前缀）；睡眠时长登记后知识库置顶 `edu-005` | 无 |

**转正命令**（真机确认后）：

```powershell
gh release edit v1.0.70 --prerelease=false --latest
```

> ⚠️ `--latest` **必须显式加**——从预发布翻转时 GitHub **不会**自动接管 Latest 标记（v1.0.35 踩过）。

**另一批「本机无法完成、必须真机」的验证项**（`HANDOFF.md` §9.8）：

- **Android 15 / 16 WebDAV 反射回归**——`WebDavClient.forceMethod()` 反射改 `HttpURLConnection.method` 内部字段，换新设备须验 PROPFIND / MKCOL（无替代方案，属设计取舍）
- P5 手册 A 组（三机型提醒可靠性）/ B 组（全模块走查）/ C 组（数据自主与安全）完整回填
- **BASDAI 打分滑杆手势**——`ScoreInput` 的拖动 / 点按轨道 / 点按当前值 / 慢拖路径，**只能真机验证**

---

## 3. 未实现 / 未完成

### 3.1 B6「钥匙扣二维码模板」——第一版**已回退**，第二版**已于 2026-10-31 从零重写（未发版）**

唯一被打回的功能项。B6 主项「锁屏紧急信息」已于 v1.0.66 落地，只剩二维码模板。
**第二版已重写完成并双重独立验证通过，详见文末「C2 B6 钥匙扣二维码（第二版）」一节**；下面保留第一版的失败记录作为对照。

- **需求**：紧急卡生成可打印 / 贴钥匙扣的二维码
- **硬约束**：零第三方依赖 → 必须**从零手写 QR 编码器**

**已做到**（代码已回退，结论保留）：字节模式编码、字符计数、GF(256) Reed-Solomon（本原多项式 `0x11D`）、8 种掩码、格式信息 BCH(15,5)、版本信息 BCH(18,6)；**23 条权威单测通过**（含 ISO/IEC 18004 表 C.1 / D.1 黄金向量）。

**被打回原因**：与参考实现 **segno 1.6.6 逐格比对**时，多字节输入存在**数据码字级差异**——图案「看起来像二维码但扫不出来」。医疗急救卡上扫不出的二维码不可接受。

**本轮定位到的 4 处真实缺陷（下次重做的起点）**：

1. `placeSeparators` 覆盖不全——只在左上 + 部分右 / 下带打分隔符，漏了右上 / 左下带 → v1 保留格 219（应 233）、数据模块 222（应 208），**数据位流整体错位**
2. `writeFormatInfo` 位置映射错误——第一 / 二份格式信息位摆放与规范不符（读回 `decMask=1` 而编码 `encMask=3`）
3. `penaltyRule3`（N3）口径错误——应查 7 模块核心 `1011101` + 判断贴边或前后 4 格全浅；原按 11 模块完整模式匹配
4. `penaltyRule4`（N4）口径错误——应 `k = floor(|占比百分比-50|/5)`、得分 `k×10`；原用「相邻 5% 档到 50 的距离取小」

> **方法论教训**：自写编解码器「自己编、自己解」回读自测**无法排除「编解码犯同一个错」**。验证必须用**独立参考实现**（segno）逐格比对。

### 3.2 其他未实现项

| 项 | 状态 | 说明 |
|---|---|---|
| **R16 批量 CSV / JSON 导入**（模板 + 导入预检） | ❌ **正式关闭（2026-11-22 拍板：不做）** | v2.1 定为 P1，但 **v3 需求表已不继承**（R14 / R15 / R16 均未继承）；维护者 2026-11-22 拍板不做，勿再排期或自行开工 |
| **趋势页方案 B「总览 + 展开」** | ❌ **不做（2026-11-22 拍板：保持现状）** | 方案 A 已落 v1.0.45、方案 C 已落 v1.0.54（点格展开大图）；不再新增「总览 + 展开」入口，避免两套详情入口重复，勿再自行开工 |
| **Compose 性能审查剩余结构性重构** | **7 项中 5 项已完成 / 2 项判定不做 / 0 项未做**（2026-11-18 收尾：② 已下沉、⑥ 已清点、③ 判定不做；2026-10-31 曾逐项实测更新，旧版把这 7 项一概写成「未做」是错的，旧计数口径也有误） | ① ✅ **已完成**（2026-10-31，C1-①，见文末小节）：MedEdit 早已拆（`ui/me/MedEditSections.kt` 739 行 / `ui/me/MedEditScreen.kt` 425 行）；Backup 也已拆——`ui/backup/BackupScreen.kt` **1325 → 332 行**，按分区新增 7 个文件（`BackupRestoreSection.kt` 306 / `BackupSyncSection.kt` 246 / `BackupSheets.kt` 181 / `BackupRecoverySection.kt` 179 / `BackupLocalSection.kt` 153 / `BackupLedgerSection.kt` 124 / `BackupFormat.kt` 26）。② ✅ **已完成**（v1.2.18）：`CheckupScreen` **8→1**、`SymptomScreen` **6→2**、`ExerciseScreen` **5→1**（收集点下沉到最靠近使用点的区块 composable；两处条件区块空时留 0 高 item、多 12dp 留白，已留注释；详见 `docs/v1218-perf-audit.md`）。改前 root `collectAsState` 实测 `CheckupScreen` 10 / `SymptomScreen` 6 / `ExerciseScreen` 5 / `BackupScreen` 4（拆分后这 4 条就在根函数 `BackupScreen` 自己身上，已达标）/ `KnowledgeScreen` 3 / `TodayScreen` 3（`EmergencyScreen` / `MedEditScreen` / `ProfileEditScreen` / `ReminderCheckScreen` / `WellnessScreen` 的 root 函数为 0，已由子 Composable 各自收集）。③ ❌ **已判定不做**（v1.2.18 论证，理由见 `docs/v1218-perf-audit.md` §三）：`BackupViewModel.kt` 实为 **30 个** `StateFlow`（`ui/backup/*.kt` 34 处消费）、`ReportViewModel.kt` 实为 **8 个**（`ReportScreen.kt` 已按 tab 分别收集，根部只有 `busy`/`message`）。合并成单一 `UiState` 会把「按 tab 重组」变成「任何一次加载都全页重组」；备份/附件同步时 `stage` 每秒变，还会拉着备份页 + 5 个 sheet 一起重组——只增风险、无收益。④ ✅ **已完成**（v1.0.40 + 批次 11）：`AppShell.kt` 只剩 `meVm` / `wellnessVm` / `checkupVm` / `emergencyVm` 四个在 shell 里创建，且每个都有**多路由共用**的硬理由（`AppShell.kt:189-212` 的注释逐条写了三条下沉判据）；其余 8 个 VM 全部在各自的 `composable<X>` 里 `viewModel(factory = ...)` 取，返回栈语义不变。⑤ ❌ **已判定不做**：项目既有先例一律是「默认截断 5 条 + 显式展开」，改成进父 `LazyListScope` 的 `LazyColumn` 会破坏 `DividerList` 现用的 `RowScope` 契约。⑥ ✅ **已清点、判定不改代码**（v1.2.18）：实际 **26 处 / 18 文件**（旧口径「14 文件 20 处」偏小，且不含 v1.2.15 新增的 `DailyValuesList` 与 `CheckupLabImaging` 几处），逐处判定全部正确、没有一处该换 `LazyColumn`（对话框正文 7 / sheet 正文 10 / 整页单列 5 / 刻意限高内滚 3 / 预览兜底 1）；新增 `app/src/test/java/com/ashkb/app/ui/VerticalScrollInventoryTest.kt` 钉住分布，分类表见 `docs/v1218-perf-audit.md`。原清单：14 个文件共 20 处 `verticalScroll` **真实调用**（`CheckupLabImaging.kt` 5、`BackupSheets.kt` 2、`SymptomDialogs.kt` 2，其余各 1：`BackupScreen.kt` / `DisclaimerScreen` / `AttachmentSheet` / `EmergencyEventSheet` / `ExerciseScreen` / `KbDetailDialog` / `MedEditScreen` / `ProfileEditScreen` / `ReminderCheckScreen` / `RecipesScreen` / `WellnessScreen`）。⚠️ 旧版写「37 处」是**关键字计数口径**（把注释与 `import` 一起数了，全仓关键字出现 40 次）；拆分后 backup 目录只剩 3 处真实调用（`BackupScreen.kt:209`、`BackupSheets.kt:61` / `:117`），与拆分前 `.orig` 逐处对应，零丢失。⑦ ✅ **已完成**（v1.0.86 / 批次 11）：`domain/DateProvider.kt` 已是进程级单例，改监听 `ACTION_DATE_CHANGED` / `ACTION_TIME_CHANGED` / `ACTION_TIMEZONE_CHANGED` 三条系统广播（**不再用 `delay` 推算零点**——`postDelayed` 按 `uptimeMillis` 计时，深睡不计时，夜里会漏跨日），注册 `RECEIVER_NOT_EXPORTED`（API 33+），并保留 `refreshIfStale()` 供各页 `ON_RESUME` 兜底；7 个 VM 已全部改用它 |
| **S1b 滑杆手势回归测试** | ❌ **已实测证伪，不落地** | Robolectric 能注入触摸，但**裸 M3 `Slider` 也拖不动**——环境能力边界，不是应用缺陷。**勿再起这个坑** |
| **知识库完整编辑器 / 内容导入导出** | ✅ **已实现，随 v1.2.16 发布（2026-11-17）** | 原先记「后移阶段 2 之后」，2026-11-15 已落地：个人条目（`usr-` 前缀 / `USR` 证据层级）新建·编辑·删除 + 个人条目 JSON 导入导出。**不动库结构**（仍 `ASHKB_DB_VERSION=21`，无迁移、无 schema 导出），条目与种子共表、以 id 前缀区分；种子刷新只遍历种子清单，永不触碰 `usr-` 行。细节见 `CHANGELOG.md` 顶部「知识库个人条目」节 |
| **文档不一致** | 已修（本次） | 见本文件末尾「本次复验修正」 |

---

## 4. 明确「取消 / 不做 / 后移」——**勿重复盘**

**整体不做**：M8 家属协作全部（家属端 / 共享子集 / 设备令牌 / 命令协议 / 冲突裁决）、R13 + M11 打卡连击与阶段目标激励、R23 豁免日、M2 三餐打卡、WebDAV 升级通知家属、iOS、紧急警报短信通道。

**系统边界六条**：不做诊断决策 / 不做医生侧 / **不上架商店** / 无账号与自建服务器 / 不做医疗器械级监测 / 无社交商业化。

**流程项（非代码）**：安全内容主治医师线下过目。

**已拍板的技术「不做」**：

- **B1 AS 专项体征**（胸廓扩张度 / 枕墙距 / 指地距 / Schober）——四项均须诊室测量，自测误差大易误导，用户 2026-09-21 拍板取消
- **FTS4 中文检索**——实测对中文子串**零命中**（详见踩坑表 D 组）
- **Argon2id KDF**——Android 无内置 + BouncyCastle 冲突史 + native +1MB APK；v2 信封每槽自带 KDF 参数，将来可无破坏切换

---

## 5. 项目中遇到的坑（分类速查）

> 完整叙述与判据见 `HANDOFF.md` §7（约 50 条）。此处按类别给出**可检索的摘要 + 一句话对策**。

### A. 构建 / 工具链

| 坑 | 对策 |
|---|---|
| Gradle 守护进程原生内存崩溃（`malloc failed` → `daemon disappeared`），**且 assemble 可能已拷出旧 APK** | 构建前看可用内存；出包后**必须 `aapt dump badging` 核对 versionCode**，不能只看 BUILD SUCCESSFUL |
| 增量编译误判 up-to-date（删了 `outputs/apk/debug` 仍报成功却不产 APK） | `--rerun-tasks` 强制重跑；或删 `outputs/apk/debug` + `intermediates/apk/debug` |
| Kotlin 编译守护进程启动失败（exit 1 / 错误码 268435466） | `gradle.bat --stop` **不回收 Kotlin 守护进程**；按命令行含 `org.jetbrains.kotlin` 结束它 |
| APK 产物走 junction 路径 | 以 `6aabebcc1ea7bba8391224c2\patient-health-app\app\build\outputs\apk\...` 为准（注意 `6aabeb**cc**1` 两个 c） |
| R8 混淆后崩溃直读 `K1.n` | `mapping.txt` 反查；`dexdump` 判断类是否真在 dex；**不要拿「字符串里出现过该类型」当证据** |

### B. 数据 / 备份 / 加密

| 坑 | 对策 |
|---|---|
| **长期保存的密文不能用「每次随机」的密钥**（v2 随机 DEK → 改口令后云端附件全废） | 稳定 vault key（Keystore 保护、永不更换）+ 备份 v3 密钥槽包装；payload 与附件**共用同一密钥域** |
| **密钥「存在」≠「可用」**（只判 `prefs.contains` → Keystore 解不开时静默生成新密钥 = 数据销毁） | 区分 `ABSENT / PRESENT / UNREADABLE`，仅 `ABSENT` 才生成 |
| 恢复时密钥采纳必须「仅当本机没有」 | `adoptIfAbsent` 不覆盖，否则旧备份会冲掉本机 key |
| 新增列与备份恢复的兼容判据 | **该列是否参与 WHERE 过滤**：参与（`search_text`）→ 恢复后必须回填；仅展示（`user_note` / `weight_target_*`）→ NULL 是合法业务态，**无需回填** |
| 新增表无需处理 | 备份走 `sqlite_master` 动态发现 + 白名单自动放行 |
| **外键列存在 ≠ 有关系**（`lab_results.checkup_id` 自 v4 就有但写入写死 `null` → 死列） | **新增外键列必须同时落地写入路径**；核对时 grep 写入点而非只看实体定义 |
| 「以本地记录为准删远端」必须限定形状 | 清理集合过 `isManagedRemotePath`（合法日期目录 + `.enc`），否则会误删用户在网页端放的文件 |

### C. 平台 / 系统 API

| 坑 | 对策 |
|---|---|
| **WebDAV HTTPS 反射**（`method` 在 `delegate` 上；直接反射包装类会命中**无效影子字段**并静默失败 → MKCOL 按 GET 发出报 404） | `forceMethod()` 先解引用 delegate 再沿类层级找字段；**Android 15+ 仍需回归** |
| `uploads.github.com` 上 `Invoke-RestMethod` 被断连 | 必须 `curl.exe` |
| Android 14+ `USE_FULL_SCREEN_INTENT` 默认不授予 | 自检卡给授权引导，未授予优雅降级为横幅（v1.0.61） |
| **Android 无面向普通应用的自定义锁屏控件**（锁屏 Widget 已废弃） | `VISIBILITY_PUBLIC` 常驻通知是唯一受支持途径（v1.0.66） |
| 系统无公开「自启动是否开启」查询接口 | 只能按厂商组件名尽力跳转，**刻意不做状态行**（v1.0.62） |

### D. Android 运行时 vs JVM（最贵的一类）

| 坑 | 对策 |
|---|---|
| **⚠️ 正则存在 Java 与 Android(ICU) 方言差异**：孤立 `}` 在 ICU 是语法错误 → `PatternSyntaxException` → `ExceptionInInitializerError` → 启动期被 `runCatching` 吞掉 → 二次触碰 `NoClassDefFoundError`（表现为闪退，看不到正则）。**曾白烧两轮误判成 R8** | ① 解析自己产出的固定格式**手写解析**不用正则 ② 正则花括号只能是合法量词 ③ **不要用 JVM 的 `Pattern.compile` 去「验证」正则可用性**——那正是误判来源 ④ 永久守卫：`RegexLiteralGuardTest` 静态扫描 |
| Robolectric 的 `Pattern` 走 JVM 语义 | 用它做探针检出率为 **0**——「装上工具」≠「工具能解决这个问题」 |
| `java.time` 挂钟不可控（`ShadowSystemClock` 只管 `SystemClock`） | 被测对象**注入「现在」**（带默认值参数） |
| **不要用 `assumeTrue` 静默跳过时间敏感测试** | 整类 9 条悄悄 skipped 而「全绿」结论毫无异常——**回归锁静默失效比红灯更危险**；宁可用会失败的断言 |
| Robolectric 驱动不了 M3 `Slider` 拖动（裸 Slider 也拖不动） | 环境能力边界；判断「环境能否承担验证」必须做**对照探针** |

### E. Kotlin / Compose

| 坑 | 对策 |
|---|---|
| **⚠️ `init` 块读「声明在其后」的字段 = 构造期 NPE**（`viewModelScope` 用 `Main.immediate` + `StateFlow` 首发射不挂起），**149 条单测完全拦不住** | `init` 要用的字段声明在 `init` **之前**；更稳：逻辑放 `delay(...)` 之后或 `LaunchedEffect` |
| **`HorizontalPager` 回收销毁普通 `remember`**（动画每次切回重播） | 跨页签状态一律 `rememberSaveable`；动画 key 用**数据内容 hash** 而非 List 实例 |
| **同级重叠只有 z 序最高者算命中**（透明覆盖层让滑杆拖动**失效潜伏 29 版**） | 旁听手势挂**祖先**，不挂同级；拖动判定用**累计**位移 |
| `LazyColumn` key 不要用字符串拼接 | 用 `key = { a to b }`（Pair 有稳定 equals/hashCode） |
| VM 内不要缓存 StateFlow（无界增长 / 非线程安全） | VM 返回冷 `Flow`，调用点 `remember(id) { vm.flowFor(id) }` |
| 同包重名遮蔽是静默的（报 `Unresolved reference` 指向成员名而非遮蔽） | 新增顶层类型前 grep 同名符号（含嵌套类） |
| 把 composable 抽成独立函数会丢作用域（`weight` 等是 `RowScope`/`ColumnScope` 成员） | 声明成作用域扩展 `private fun RowScope.XxxRow(...)` |
| Kotlin 块注释可嵌套（注释里写 URL 触发 `Unclosed comment`，行号指向文件末尾） | 注释里写 `/*` `*/` 要留意 |
| Compose Strong Skipping 在 Kotlin 2.0.20+ **已默认开启** | **勿再**加 `composeCompiler { featureFlags = ... }`，也**勿**手工 memoize lambda |
| `Canvas` 绘制 lambda 内新建 `Path`/`Brush`/`textMeasurer.measure` | 必须 `remember` 到绘制外 |

### F. 「静默的谎言」类业务逻辑坑（本项目最多的一类）

| 坑 | 通用判据 |
|---|---|
| 时间序列横轴用数组下标 | 横轴必须由**日期**决定；脏日期回退等距 |
| 小多图各格按自己范围铺开横轴 | 先问「各图坐标轴是不是同一把尺子」；窗口由日期**并集**算一次全格共用 |
| 共享时间轴但采样频率差 1~2 个数量级 | 先问「采样频率在同一量级吗」，不在就分区各自一根轴 |
| 靠枚举「写法」永远会漏（漏了真实数据「红细胞沉降率测定」） | 用**有界规则**（剥尾限定词 + 去括号）覆盖整类，但**仍命中显式别名表** |
| 同一蛋白的不同检测合并（hs-CRP 0.4 与 CRP 36.33 同日合并 → 图上画成 0.4） | 量级差一个数量级的检测**必须各自成序列** |
| **「从多条里挑一条」这个动作本身可能就是错的**（连修三版才到位） | 先问「能不能不取？把冲突原样呈现出来是不是更好？」**用户的数据决定让用户自己做** |
| 数据结构从「一对一」放宽到「一对多」后消费方未同步改（线画对了但读数仍只报最小那条，**看起来像修好了**） | 放宽后 grep 所有「按 key 取单值」的调用点 |
| 「图上没有」被读成「没测过」 | 凡「因为不确定所以没画」的**必须把它存在过这件事说出来** |
| 对「图上已经看得到」的事实再加一行文字 | 文字补注只用于**图上看不出来的事** |
| **给「安全相关」参数配默认值 = 允许调用方忘记它**（`doneSlotRefs = emptySet()` → BootReceiver 漏传 → 已服药仍被追问） | 凡「缺失导致**静默错误行为**（而非编译失败）」的，**一律不给默认值** |
| 「只重排未来」会顺手清掉「今天稍后还要用的」 | 「取消未来 + 重排」的入参必须能区分**已过点未完成 / 已过点已完成 / 未到点**三态 |
| 从「在用」流里按 id 取单条 = 记录归档后永久挂起（且重试保存产生重复药） | 编辑态一律**按 id 直查**，不限「在用」 |
| 给只读列表加「编辑」入口未定义字段间不变量（出现「已服 + 原因=遗忘」；`@Upsert` 是 REPLACE，改身份字段撞键会**静默删记录**） | 编辑 = 把**写入侧不变量**重走一遍；身份字段设为只读 |
| 未在本表单呈现的字段被静默重置为实体默认值 | grep 该实体所有构造点逐一核对，未呈现字段从 `initial` 透传 |
| 字段只在一条分支里渲染 → 另一条分支被静默写入表单默认值 | `buildXxx()` 里每个字段都要能回答「用户在哪里能看到 / 改到它」 |
| 用「固定候选 + 选中态」表达可自由取值的字段（值不在候选里就完全看不出来） | 可自由取值的字段，UI 必须把**当前值作文本直接显示** |
| 从 ISO 时刻串**尾部**截取时刻（串长在 19/23/26 浮动 → 「已服 19981」） | 要么解析、要么**从头截**；凡按固定位置截取都要问「这个串长度固定吗」 |
| 整数除法截断吃掉边界（48h+1min → 误判仍在窗口内） | 阈值比较**保留原始精度单位** |
| 枚举 `key` 属于数据格式（改了老记录映射不到中文且不报错） | 必须有「存库键稳定性」单测；映射不到时**回退显示原始值** |
| `if (dao.count() > 0) return` 让老设备永远拿不到种子更新（完全静默） | `KB_SEED_VERSION` 闸门 + 按 id 比对；每次增补 / 修订种子**必须 bump 版本** |
| 崩溃留档只记未捕获异常会**丢掉被 `runCatching` 吞掉的根因**；摘要按未混淆包名过滤在 release 下**恒为空** | `recordNonFatal()` 也落盘；摘要 = 异常首行 + `Caused by` 首行 + 前 4 条栈帧；**任何 catch 兜底要么留档要么上抛** |
| 崩溃留档的隐私边界 | 凭据一律不入盘；`allowBackup=false`、永不上报 |

### G. 发布流程 / PowerShell

| 坑 | 对策 |
|---|---|
| **⚠️ PS 5.1 按 GBK 解析无 BOM 的 .ps1（三个变体）**：① 内联中文变乱码写进 release body ② **注释行末中文字尾字节吃掉换行符** → 下一行被并进注释 → `Unexpected token '}'` 行号指向无关位置 ③ 合并管道 `gh … 2>$null \| ConvertFrom-Json` 在 EAP=Stop 下**静默吞掉 stdout**（退出码 0、无异常） | **铁律：`.ps1` 一律 ASCII-only（注释也不许中文）**；中文走外部 UTF-8 文件运行时读入；gh/curl 调用后**显式判 `$LASTEXITCODE`**；写操作后**必须回读比对**；`"$t: 文本"` → 用 `"${t}: …"` |
| `gh release create --title "中文"` 标题乱码（argv 走 GBK） | 标题走 `gh api -X PATCH --input <utf8 json>`；读 gh 输出前设 `[Console]::OutputEncoding = UTF8` |
| **批量修正不要做成泛化改写**（「修标题」时按规则把 v1.0.1–34 正常标题一起覆盖） | 先**显式列出目标集合**并保留原值，只改目标项；改完全量核对，越界即整体回滚 |
| 资产名替换漏项（v1.0.70 release 上曾挂 `ashkb-1.0.69-*.apk`） | 派生脚本后逐字核对资产名；传完下载回来**逐字节比对 SHA256** |
| `$id` 被 jq `.[]` 遮蔽 | 改用 `$relid` |
| **从预发布转正不会自动接管 Latest** | `--prerelease=false` **还须再加 `--latest`** |
| github.com 直连超时（`api.github.com` 可通） | 走 gh API 逐文件上远端（blobs → trees → commits → PATCH refs）；**tree SHA 必须与本地 commit 的 tree 一致**，否则文件清单有漏 |
| 请求体走 stdin 会损坏（PS 5.1 长 JSON → 全部 400） | 一律写临时文件 + `gh api --input` |
| 网络偶发 500 / 超时 / 422 | 重试即过；422「tag already exists」说明其实已成功 |

### H. 文档 / 流程

| 坑 | 对策 |
|---|---|
| **测试条数有多处副本** | 改一处必须同改；**交付前用 `app\build\test-results\testDebugUnitTest\*.xml` 汇总实际条数再回填** |
| README 里写 `./gradlew`——本仓库不存在 | 用 `build-env\gradle-8.13\bin\gradle.bat -p patient-health-app` |
| `.kt` 是 **LF**、`strings.xml` 是 **CRLF**（批量脚本按 `\r\n` 切分会让替换静默不生效；行尾转换制造误导性 diff） | 先归一化再处理、写完还原；`strings.xml` 必须写 `\r\n`；用 `git diff --numstat` 验证（期望纯增、0 删） |
| 一个文件可能有两段 import 块 | 按块处理会给两块各插一次 → import 重复 |
| 用户在 TRAE 手机端看不到工作区文件、也收不到聊天附件 | **唯一可下载渠道是 GitHub Release 资产链接**；release 必须挂在已推送的 commit 上 |

---

## 6. 本次复验修正（2026-09-27）

`HANDOFF.md` 中以下过期 / 不一致事实已就地修正：

| 位置 | 原值 | 改为 |
|---|---|---|
| §8 首行 | 「最新版：v1.0.58（versionCode 63）」 | v1.0.70 / versionCode 75，并注明 GitHub 正式版仍为 v1.0.60 |
| §8 测试基线 | 「45 个测试文件」 | 「48 个测试文件」 |
| §9.6 标题 | 「v1.0.20 → v1.0.28」 | 「v1.0.20 → v1.0.58；v1.0.29 起逐条标注」 |
| §9.8 | 「v1.0.25 / 26 / 27 / 28 装机结果待反馈」 | v1.0.61 ~ v1.0.70 为预发布待真机 |

---

## 7. 接手建议（按优先级）

> **2026-10-31 重写**：本节原来写的是 v1.0.70 时代的待办（「推 v1.0.70 转正」「跑 P5 手册 A/B/C 三组」），早已失效——v1.0.70 之后又发了 v1.2.0 ~ v1.2.12 共十余版，P5 手册也已不是当前交付路径。下面按「谁来定 / 需不需要真机」重排。

**A. 只有维护者能拍板（做完前不要自行决定）**

1. ✅ **审查报告 §十 的 5 条医学规则澄清**——**2026-11-01 维护者已作答**（原件 `C:\Users\weant\Documents\Qoder\2026-09-28\a6159f90\ASHKB-代码审查报告.md:260-266`）。裁决：①审查目的权重 = 自用可靠性优先；②医疗规则处置权 = 允许把安全默认值改保守；③备份威胁模型 = **不信任 WebDAV 服务商**（⇒ S-1 Argon2id 升 P1、S-3 恢复码保护升 P1）；④锁屏急救卡 = **只公开标题、详情需解锁**；⑤改造预算 = 第 3 批医学规则可以动。**其中 3、4 与三条医学缺口已落地（见文末「审查 §十 落地」节）；这条闸门已解除。** 下面 2、3 已于 2026-11-22 拍板不做，4 已实现；本节无未决裁决项。
2. ~~**R16 批量导入**是否纳入 v3~~ —— **2026-11-22 拍板：不做，正式关闭**（v3 需求表未继承 R14 / R15 / R16），见 §3.2。
3. ~~**趋势页方案 B** 是否要做~~ —— **2026-11-22 拍板：不做，保持现状**（方案 C 的点格展开大图已覆盖需求），见 §3.2。
4. ~~**知识库完整编辑器**~~ —— **2026-11-15 已实现，随 v1.2.16（2026-11-17）发布**，不再是裁决项：个人条目新建 / 编辑 / 删除 + JSON 导入导出，见 §3.2 与 `CHANGELOG.md` 顶部「知识库个人条目」节。

**B. 需要真机（设备开无线调试即可，代码侧已就绪）**

> 📋 **这一节的操作步骤已整理成可执行清单**：`docs/v1215-device-acceptance.md`（9 个用例、每条带可判定判据、实际执行顺序 4→1→3→5→2→6→7→8→9）。下面 B-1～B-7 是「验什么」的索引，那份文件是「怎么验、怎么判」。其中 ⑦ 恢复演练有单独的排查记录 `docs/v1215-repro-⑦-drill-first-click.md`（含五个可证伪假设与取数命令——注意 `BackupRepository.kt` / `BackupViewModel.kt` 的 `Log.*` 调用数是 **0**，所以「logcat 里没异常」从来不是证据）。另注意：备份页调了 `SecureWindow()`（FLAG_SECURE），截图必然全黑，只能靠 `uiautomator dump`。

1. ~~**裁决项 5「临界」的真机观感**~~ —— **2026-12-02 已通过**：真实化验 `红细胞分布宽度-CV(RDW-CV) 11.9 % 临界` 显示琥珀胶囊，同屏正常项无胶囊，截图 `v132-14-lab-near.png`。详见 `docs/v1215-acceptance/2026-12-02-v132-device-pass.md`。
2. `WellnessScreen` 下半屏 / `KeyValueRow` 新对齐 —— **2026-12-02 已通过**（补剂卡四按钮、健康档案 12 行值列右对齐一致）。`MedEditScreen` 保存路径仍未做（会写真实药单，需维护者同意）。另发现营养页「今日时间表」把非当日给药方案也列进来的真 bug，**2026-12-03 已修**（改走 `ScheduleCalc.slotsFor`，`WellnessTimelineDateTest` 4 条 + 门禁 1407 条全绿；真机目视待设备上线），详见 `docs/v1215-acceptance/2026-12-02-v132-device-pass.md`。
3. ~~`restoreMutex` 真机双击（并发恢复互斥）~~ —— **已通过**（`docs/v1215-acceptance/SUMMARY.md:12`：连点 3 次台账仅 1 条）；不再挂账。
4. WebDAV 真实网络 20 MB 附件往返 —— **部分通过**：上传 / 远端核对 / 清理已过（见 `docs/v1215-acceptance/SUMMARY.md:14`），**只剩取回侧 sha256 比对**待手机返修后补。
5. ~~`DateProvider` 的 `start` / `stop` **广播注册**分支~~ —— **2026-11-21 已补 JVM 覆盖**（`app/src/test/java/com/ashkb/app/domain/DateProviderTest.kt` 8 条，Robolectric 挂在真 `Context` 上：构造取时钟 / `start` 立即对齐 / `ACTION_DATE_CHANGED`、`ACTION_TIME_CHANGED`、`ACTION_TIMEZONE_CHANGED` 三条广播推进 / 同值广播空操作 / `stop` 后不推进 / `stop` 重复安全 / 监听器可反注册）。仍需真机跨零点的只剩「深睡后醒来是否漏跨日」的体感，功能分支本身已有证据。
6. ~~级联删除的附件分支~~ —— **2026-11-21 已补 JVM 覆盖**（`app/src/test/java/com/ashkb/app/data/repo/AttachmentCascadeDeleteTest.kt` 4 条：同步关 → 物理删行、删行阶段不动磁盘、提交后删字节 / 有远端副本且同步开 → 只置墓碑（`deleted_at` 非空、`listByCheckup` 为空）且本地字节仍删 / 混合状态各走各分支 / 文件不存在不抛）。
7. 批次 B 的四个小看点 —— **2026-12-02 代码级通过**（64 MiB 上限流式读取与文案、档案 JSON 导出 17 键含 `ui_mode`/`minimal_since`、用药史 90 天窗、运动反馈无代号）；64 MiB 提示与 JSON 真机往返未构造样本实测。详见 `docs/v1215-acceptance/2026-12-02-v132-device-pass.md`。
8. ~~**时钟回拨 / 跨时区后的提醒重放**~~ —— **2026-12-03 真机通过**：`cmd alarm set-timezone` / `cmd alarm set-time`（shell 具 SET_TIME 权限，无需 root）实测——① 时区往返 Asia/Tokyo→Asia/Shanghai：提醒按本地钟点 07:00/09:00/20:00 重建（+1h 是正确行为非缺陷）；② 时钟回拨 12-03→12-02 09:00：`TIME_SET` 送达，Sedentary/Basdai/Supplement 全部落在严格晚于回拨点的下一网格（如 09:45），今日页日期/无药口径正确；③ 跨时区 Etc/GMT+12：日期回退到 12-01，RTC epoch 不变（语义正确）；全程无 FATAL/ANR。**顺带真机发现并修复 B-8 邻域缺陷**：`BasdaiReminderScheduler.cancelAllFuture` 原先只按新 dueDate 取消，回拨窗口内同一时刻遗留两条 PendingIntent（`12-04 20:00` 真机实测并存）——已改为日期窗扫掠并新增回归测试（`BasdaiReminderSchedulerTest`），见 CHANGELOG 与提交 `b8-basdai`。

**C. 可自行开工（无需外部输入）**

1. ~~**Compose 性能重构剩下的 2 项**（§3.2 那行）~~ —— **2026-11-18 已结清（v1.2.18，论证与分类表见 `docs/v1218-perf-audit.md`）**：① ~~`BackupScreen` 字段级拆分~~ 已于 2026-10-31 完成（1325 → 332 行 + 7 个分区文件，见文末小节）；② 深层 Flow 下沉 **已完成**（`CheckupScreen` 8→1 / `SymptomScreen` 6→2 / `ExerciseScreen` 5→1）；③ 多流合并 **判定不做**（`ReportScreen` 已按 tab 收集，合并会让任何一次加载全页重组；`BackupViewModel` 实为 30 个 `StateFlow`、34 处消费，属备份恢复关键路径）；⑥ `verticalScroll` **已清点**（26 处 / 18 文件，全部正确，`VerticalScrollInventoryTest` 钉住分布）。⚠️ 注意 `BackupScreen` 根函数的 4 条 Flow 已随拆分落到位，不要再按旧口径重复做。
2. ✅ **B6 钥匙扣二维码重做** —— **已于 2026-10-31 完成**（§3.1 的 4 处缺陷全部修正，见文末「C2」节）。验证改用 **Nayuki QR-Code-generator 逐格比对（27 组黄金向量全部一致）+ ZXing 3.5.3 端到端解码（5/5 通过）**，三层负向对照均能变红。⚠️ 原定的 segno 1.6.6 在本机不可用（无 Python 运行时）。
3. ~~`DividerList` 展平~~ —— 已判定不做（见 §3.2 ⑤）。

**D. 卫生（低风险，建议随手做）**

1. `E:\ASHKB` 根目录清理（已于 2026-10-31 归档，见根 `NEXT-SESSION.md`）。
2. 本文件 §7 与 §3.2 的口径同步（**本次已完成**）。
3. ~~首页「今日用药」卡的空态文案~~ —— **2026-11-18 已修并随 v1.2.19 发布**：非用药日（如 BIW 的周三）没有当日剂量时，卡片不再说「当前没有在用药品」，改为「今天没有需要服用的药」并说明「按当前用药方案，今天不是用药日」，出口从「添加药品」换成「查看用药方案」。判据抽成 `domain/TodayMedsEmpty.kt`（`kindOf(profileMissing, activeMedCount)` 三态）并加 5 条 JVM 单测（`TodayMedsEmptyTest`）；涉及 `ui/today/TodayScreen.kt` 的 `MedsEmptyCard`、`TodayViewModel.activeMedCount` 与 `res/values/strings.xml` 新增 3 条（中英成对）。真机已验证（周三非用药日 → 「今天没有需要服用的药」，出口落到药单管理）。
4. **Android Lint 清零（2026-11-21）** —— 169 warning + 8 information 全部结清：57 条改代码（`ObsoleteSdkInt` 14 / `AutoboxingStateCreation` 8 / `StaticFieldLeak` 4 / `UnusedResources` 4 / `InlinedApi` 3 / `ModifierParameter` 2 / `ComposableNaming` 1 / `MonochromeLauncherIcon` 1 / `UnusedAttribute` 1），7 类 151 条写进新建的仓库根 `lint.xml` 并逐条注明理由（`PluralsCandidate` 85 与中英逐条对齐冲突、依赖/AGP 升级需单独排期、日期与范围里的连字符是正文语义、Play 政策类不上架）。门禁 `lintDebug` 现为 **0 issue**；详见 CHANGELOG 顶部 `[未发布]` 节。⚠️ 未 bump 版本号、未上真机。
5. **CI 提速（2026-11-21）** —— 原 `build-and-test` 单 job 串行跑五件事（关键路径 288~461 s，冷缓存 380 s），拆成三条并行 job：`unit-tests`（单测 + detekt + `verifySpecSync` + schema 漂移门）、`lint`（`lintDebug`，不再分析 release 变体）、`package`（`assembleRelease` + 验签冒烟）。另加：删掉 CI 从不使用的 `assembleDebug`、`lint { checkReleaseBuilds = false }` 去掉 `lintVitalRelease` 重复、`actions/cache` 缓存 Robolectric 约 140 MB 的 `android-all-instrumented`、`maxParallelForks = 2`、`org.gradle.caching/parallel` + `--build-cache`。**实测关键路径 137 s（2 分 17 秒）**，run 44912505838；六道门与 tag 发布流水线均未让步。`ReleaseSigningWorkflowTest` 相应改为「凡产出 APK 的非 tag job 必须带 `ASHKB_ALLOW_DEBUG_SIGNING`」，并新增守卫测试「CI 拆分后仍覆盖全部六道门」。
6. **依赖 / R8 / APK 体积评估（2026-11-21，只读）** —— 见 `docs/v1219-dependency-r8-size-audit.md`：当前 release APK **5,572,961 B（5.32 MiB）**（dex 74.54% / resources.arsc 19.72% / assets 压缩后 3.37%），Compose 占 R8 映射类 **2,625 / 4,940（53.1%）**、双语字符串池 **1,886 × 2** 是 arsc 主体；升级前基线的 `-repackageclasses ''` 实验只省约 0.6%（当前基线未重跑），不建议；剪 schema/ABI/图标均 <100 KB，不建议。结论：不砍体积，改为按四阶段排期升级依赖（androidx.test → 工具链/compileSdk 36 → Compose BOM → Room 2.8 + KSP2 + Kotlin 2.2）。**第 1 步已完成（2026-11-21）**：`androidx.test.ext:junit` 1.1.5→**1.3.0**、`androidx.test:runner` 1.5.0→**1.7.0**，仅测试侧；`assembleDebugAndroidTest` 可编译，单测 1342 条全绿。 **第 2 步已完成（2026-11-21）**：Gradle 8.7→**8.13**、AGP 8.5.2→**8.13.2**、compileSdk/targetSdk 34→**36**、build-tools 钉 **36.0.0**；新增 `robolectric.properties`（sdk=34）与 `lint.xml` 的 UseKtx 豁免；门禁全绿，release APK 5,247,592 B（较升级前小 3.4%），16 KB 对齐与正式签名校验通过；待真机回归返回键与系统栏避让。 **第 3 步已完成（2026-11-21）**：Compose BOM 2024.09.03→**2026.06.01**（UI/Foundation/Runtime 1.11.4、Material3 1.4.0）；2026.08+ 要求 compileSdk 37 / AGP 9.1，故止于 06.01。修掉新 lint 引入的 23 条 `LocalContextGetResourceValueCall`（改 `LocalResources.current`/`stringResource`，不豁免）；门禁全绿、APK 5,568,309 B；待真机走查滚动/弹层/焦点。另发现 `-dontwarn org.bouncycastle.**` 是死规则（classpath 0 命中），可删。 **第 4 步已完成（2026-11-21）**：Kotlin 2.0.20→**2.2.20**、KSP→**2.2.20-2.0.4**、Room 2.6.1→**2.8.5**；`MigrationPathProofTest` 改用 `getDatabasePath(...).absolutePath` 适配 Room 2.8 的 SupportSQLiteDriver；门禁全绿（1342 条 / lint 0 / detekt 0 / verifySpecSync 过），APK 5,572,961 B；detekt 1.23.7 实测兼容 Kotlin 2.2，暂不升级。四阶段依赖升级至此全部完成，待真机回归。
7. **可靠性证明（原 M0 两条，2026-11-21 已结清）** —— ① **恢复失败必回滚**：`app/src/test/java/com/ashkb/app/data/backup/RestoreRollbackTest.kt` 4 条，覆盖未篡改对照、SHA 篡改（`rowsOk=false`，逐表行数与 canary 不变）、备份 schema 更高、未知表 `evil_table` 两条抛 `BackupException` 且零写入；② **迁移路径反向证明**：`app/src/test/java/com/ashkb/app/data/db/MigrationPathProofTest.kt` 从 13 条扩到 15 条，新增 v8 旧行升级后 `search_text` 回填与 MIGRATION_8_9 源码守卫，真实变异探针（临时删掉回填 UPDATE）实测 **15 tests / 2 failed**、报 `expected:<旧条目标题\n旧条目摘要\n{"content":"旧正文"}> but was:<null>`，恢复后全绿且无残留。两条均随提交 `ceef94f test(backup,db): 恢复失败必回滚 + 迁移回填负向断言` 推送，CI [run 44564676217](https://github.com/weante/ashkb/actions/runs/44564676217) success（六道门全过）。**不要再按旧待办重复实现**；仍缺的真机项只在 §7-B，不在这两条内。
8. **文档卫生（2026-11-21）** —— `docs/v1215-acceptance/` 的未取证项统一标注「待手机返修后」；`NEXT-SESSION.md` 当前状态与续作线索重写到四阶段升级后的 HEAD；仓库根与本文件版本号仍不一致的历史行保留为历史事实，不逐行追改。
9. **两项旧候选销账（2026-11-22）** —— 维护者拍板：R16 批量 CSV / JSON 导入 **不做、正式关闭**（v3 需求表未继承）；趋势页方案 B **不做、保持现状**（方案 C 的点格展开大图已覆盖）。§3.2 与 §7-A 已同步，勿再排期。
10. **旧候选逐条销账（2026-11-22）** —— 以下都不是当前待办；如要重开必须重新拍板并写进本文件，勿按旧聊天记录自行开工。

| 旧候选 | 结论 | 理由 / 重开条件 |
|---|---|---|
| 药单 `endDate` 无 UI 入口 | **不做，保持现状** | `Entities.kt:264` 有 `end_date`，`ui/me` 无入口；疗程结束目前靠「停用」表达，再开一个日期字段会与停用状态竞争语义。数据列保留兼容既有备份 / 迁移；若要做「到期自动结束」，按新需求连提醒与依从性一起设计 |
| 提醒调度器时钟回拨 / 跨时区重启重放 | **代码侧已覆盖；仅真机待验** | `BootReceiver.kt:17-27` 处理 `TIME_CHANGED` / `TIMEZONE_CHANGED` 并重建精确闹钟，`DateProviderTest` 有两条广播用例；真机跨时区 / 锁屏久睡重放列入本节 B-8，手机返修后验 |
| 通知点击深链（提醒 / 紧急卡 / 备份导出） | **不做** | `NotificationHelper.kt:640-647` 目前仅带 `requestCode` 打开主页；深链要定义每类落点与返回栈，收益未证，另起需求再拍板 |
| R5 不同 vault key 换机恢复 | **不做（设计边界）** | 单一 vault key 是 README:91 已披露的 S-2 取舍；换机迁移走知识库 JSON / 档案导出导入，不扩密钥托管 / 恢复模型 |
| detekt 基线收缩（原 A~F 菜单 C） | **不做** | 当前 detekt 0 issue、基线只作历史豁免；逐条收缩收益低且要改老代码，按独立排期处理 |

11. **独立审查报告四项修复（2026-11-22，未发版）** —— 来源 `ASHKB-独立审查报告-2026-11-22.md`（基线 `18b35e0`），按项目自身威胁模型「诱导用户导入攻击者提供、口令已知的备份」评级。
    - **F1（高·条件触发）附件本地文件名无路径约束**：`checkup_attachments.file_name` 是备份里的外部输入，此前只有远端路径校验、本地零校验，`File(dir, fileName)` 可被 `../../databases/ashkb.db` 拼出附件目录之外——v2 备份（`backupKey == null` 直接放行）可删任意私有文件，新机采纳攻击者密钥后可读+写+删。修法：恢复侧在 `beginTransaction` **之前**按 `catt-<纯数字>.<1–5 位字母数字>` 白名单整体拒绝（`backup_err_engine_bad_attachment_name`，零写入）；`AttachmentRepository.fileOf()` 增加安全单段校验 + canonical 父目录复核，不合法退化为永不创建的占位文件；`importFromUri` 扩展名过滤为非字母数字。测试：`AttachmentPathTest` +3、`RestoreRollbackTest` +2（越界名整体拒绝且零写入 / 合法名不被误杀）。
    - **F4（低中）恢复失败不回滚新采纳的 vault key**：先在写库前采纳备份密钥是必要的（否则 pre-restore 快照无密钥可加密），但旧实现丢弃 `adoptIfAbsent` 返回值，写库失败后库回滚、密钥留下 → 本机锁进错误密钥域、后续恢复一律 MISMATCH、`generate()` 拒绝覆盖且 App 内无清除出口。修法：记录本次采纳的 key，失败时 `VaultKeyStore.rollbackAdoptionIfCurrent()` 精确回滚；pre-restore 快照的导出/加密/写盘一并纳入同一 `try`。新增 `VaultKeyStoreTest` 6 条。
    - **F3（中低）本机 64 MiB 与 WebDAV 6 MiB 上限不对称**：6–64 MiB 备份「传得上去、取不下来」，且回读超限时 `upload()` 只覆盖 SHA 不匹配分支 → 远端留孤儿。修法：新增 `WebDavClient.BACKUP_RESPONSE_LIMIT = BackupEngine.PICK_LIMIT_BYTES`，`download()` 与上传回读都用它；回读任何失败先清远端再抛（用 `try/finally` 而非逐个 `catch`，避免 detekt `ThrowsCount`）。`BINARY_RESPONSE_LIMIT` 保持 6 MiB，既有三处断言不变；`BackupPickLimitTest` +1 条对齐守卫。
    - **F6（低）文档-代码漂移六处**：`AppDatabase` 版本史补 20→21（`supplements.daily_max_unit`）；README 的 PBKDF2→Argon2id、Room v20→v21、单测「近 900 条」→「1300+ 条」；`Color.kt` 的 `minSdk = 26`→31 并改写理由；`GlassSheet` KDoc 与纯透传实现对齐；`BackupPasswordRules` 改 Argon2id 口径、删「136 ms」。
    - 门禁：`testDebugUnitTest detekt lintDebug verifySpecSync --no-parallel` → BUILD SUCCESSFUL；**164 类 / 1354 条 / 0 失败 / 0 错误 / 1 跳过**；lint 0 issue；detekt 0（79 B）；verifySpecSync 通过；版本与库结构均未动（仍 1.2.19 / 131、`ASHKB_DB_VERSION` 21）。
    - 本轮不做（报告中的其余项）：F7 Argon2id 读侧上界偏宽（m≤256 MiB / t≤16 / p≤8）、S1 WebDAV 重定向与 Basic 凭据跨主机（待验证）、S2 targetSdk 36 / Compose 1.11 / Kotlin 2.2 真机回归（待手机返修）。F2 与 F5 已随下一条结清。
12. **独立审查 F2 / F5 修复（2026-11-22，未发版）** —— 接着上一条的两项。
    - **F2（中）锁屏全屏强提醒直接显示药名与剂量，无隐私开关**：末级强提醒用 `fullScreenIntent` 拉起全屏页盖在锁屏上，旧实现把「药名 + 剂量」明文画在最显眼处（生物制剂等于自曝病情）。修法：新增「我的 → 提醒设置 → 锁屏强提醒显示药名」开关（`ReminderConfigRepository.strongReminderShowMedication()`，prefs `reminder_config` / `strong_reminder_show_medication`，**默认显示**——保持末级强提醒「是哪种药漏服了」的即时信息，不擅自改变既有行为）；关闭后全屏页只写「该服药了」，强提醒通知标题换成不带药名的「请立即处理用药」。口径与「锁屏紧急信息卡」刻意不同（后者默认关：那是「要不要出现卡片」）。打卡不受影响——全屏页与通知的动作按钮都按 Intent 里的 `med_id` 写回。边界：普通与升级提醒的**通知栏**标题仍带药名（不在锁屏路径上）。
    - **F5（低）非致命留档并发写竞态**：`recordNonFatal` 每次调用都在 `Dispatchers.IO` 多线程池上起独立协程，落盘是「读 → 拼 → 写回」三步；两个失败同时发生会读到同一份旧内容各自写回（**丢记录**），或两次 `appendText` 交错（内容半截）。修法：`ioScope` 改 `Dispatchers.IO.limitedParallelism(1)`，加一把 `ReentrantLock` 覆盖三处写盘——后台追加、`takeLast` 的读并清空、崩溃线程上的致命日志（用 `ReentrantLock` 而非协程 `Mutex`，因崩溃线程那条路非挂起）。
    - 测试：新增 `StrongReminderPrivacyTest`（6 条）、`ReminderConfigStrongPrivacyTest`（4 条）、`CrashLoggerConcurrencyTest`（2 条）。门禁 `testDebugUnitTest detekt lintDebug verifySpecSync --no-parallel` → BUILD SUCCESSFUL；**167 类 / 1366 条 / 0 失败 / 0 错误 / 1 跳过**；lint 0 issue；detekt 0（79 B）；verifySpecSync 通过；版本与库结构均未动（仍 1.2.19 / 131、`ASHKB_DB_VERSION` 21）。⚠️ 锁屏观感需真机验证（开关关掉后全屏页是否只剩标题、打卡按钮是否照常）。
13. **独立审查 F7 / S1 修复（2026-11-22，未发版）** —— 报告里标为「待验证」的两项，本轮落了实现；至此报告八项（F1/F4/F3/F6/F2/F5/F7/S1）全部落地，只剩 S2 真机回归。
    - **F7（中低）Argon2id 读侧参数上界偏宽**：备份密钥槽头的 `m`/`t`/`p` 由文件自带，读取侧原先允许 `m ≤ 256 MiB`、`t ≤ 16`、`p ≤ 8`，远宽于本机写出的 `m=19,456 KiB / t=2 / p=1`。恶意槽头能让一次恢复申请 256 MiB 内存并跑 16 遍派生，低端机 OOM；且 Argon2id 工作区分配超限抛 `OutOfMemoryError` 而非可读的 `VaultException`，等于闪退。修法：上界改为**生产者参数的两倍**（`ARGON2_PARAM_MAX_MULTIPLIER = 2` → `m ≤ 38,912 KiB`、`t ≤ 4`、`p ≤ 2`），下界 `m ≥ 8,192 KiB` 不变；校验点本就在分配内存之前（`argon2ParametersOrThrow`），改上界即生效。真实备份（v1.2.13 之后写出的）永远落在区间内。
    - **S1（待验证）WebDAV 重定向与 Basic 凭据跨主机**：`HttpURLConnection` 默认 `instanceFollowRedirects = true`，而请求发出前已挂 `Authorization: Basic`；服务器回 302，客户端就带着凭据去访问 `Location`。跨主机时 JDK/Android 会剥头，但**同主机路径跳转仍带凭据**，而 WebDAV 基址是用户手填的。修法：显式 `instanceFollowRedirects = false`；`mkcol`/`propfind`/`put`/`get`/`delete` 五条读响应码的路径统一过 `rejectRedirect()` 闸门，3xx 一律报错并复用既有文案 `backup_err_dav_3xx`（提示改填最终地址）。
    - 测试：`VaultKdfMigrationTest` +4 条（钉死「上界 = 生产者值的两倍」，以及内存 / 并行度 / 遍数各「刚超过上界即被拒绝」）；新增 `WebDavRedirectGuardTest` 3 条（3xx 边界分类、源码确实关闭自动跟随、每个读响应码方法都过闸门；源码守卫与 `KbTierLabelGuardTest` / `VerticalScrollInventoryTest` 同风格）。⚠️ 守卫测试**不能替代真机联调**——真实跳转服务器上的端到端行为仍待验证。
    - 门禁：`testDebugUnitTest detekt lintDebug verifySpecSync --no-parallel` → BUILD SUCCESSFUL；**168 类 / 1373 条 / 0 失败 / 0 错误 / 1 跳过**；lint 0 issue；detekt 0（79 B）；verifySpecSync 通过；版本与库结构均未动（仍 1.2.19 / 131、`ASHKB_DB_VERSION` 21）。

---

## v1.0.73 批次 1「看不见的失效」——待真机人工验证的 7 项

> 客观项已由 agent 在 Xiaomi 15 Pro / Android 16 上跑完（覆盖安装 ✓ / versionCode 78 ✓ / 冷启动 216ms 无崩溃 ✓ / WAKE_LOCK: allow; time=+8s ago 证明唤醒锁真被申请 ✓ / 在册闹钟均 xactAllowReason=permission ✓ / 4 条提醒链齐备 ✓ / 设备 ase.apk 与交付 APK 逐字节一致 ✓）。以下 7 项**只能人工点按**：

| # | 操作 | 预期 |
|---|---|---|
| 1 | 「我的 → 提醒可靠性自检」 | 第 5 行「闹钟注册（最近一次重排）」显示「尝试注册 N 个 · 无失败」；入口摘要为 
/5（release 包不可 
un-as，台账文件无法脚本读取） |
| 2 | 复诊页新增疫苗记录 | 「医生确认」默认＝**待确认**；存**活疫苗**后应出现 high 级安全警报（改前永不触发） |
| 3 | 体征弹层：留空保存 / 填 体温 99 | 保存按钮禁用 + 提示；越界被拦（改前空表单可直接覆盖当天数据） |
| 4 | 打开备份页（恢复码弹窗 / WebDAV 口令 Sheet） | 该窗口 FLAG_SECURE 生效（dumpsys window 可查），离开后清除 |
| 5 | 点一次「测试提醒」 | 10 秒后正常收到（回归确认通知链未被本批改动破坏） |
| 6 | 临时加 **23:55** 测试药（验完删） | 次日 00:25 / 00:55 两个跨零点升级闹钟在册，且锚在**当天**槽位日（P1-4 主验收点） |
| 7 | 若出现末级全屏，点「稍后」 | 真排 **+15 分钟** snooze 闹钟（改前该按钮无任何副作用） |
### v1.0.74（2026-10-01，**已发布为 GitHub 正式版 / Latest**）

> **含四项**：① 跨零点追问链重建（v1.0.73 引入的回归，**已由维护者真机实证**：时钟跳到 00:24 触发
> TIME_SET 全量重排后，00:25 的追问仍准时弹出）；② 「关于」卡不再缓存版本号；③ **新增今日页
> 「昨天还有 N 剂未记录」补记卡**（写入槽位所属日）；④ PendingDoses 的 startDate 防假阳性。
> 单测 **527 条全绿**；APK shkb-1.0.74-release.apk（sha256 606f70aa…）。

- 修 v1.0.73 引入的回归：cancelAllFuture 扫 	oday-1 后，昨天跨零点的追问链会被重排清空且不重建 → 
escheduleAll 新增第 3 步重建「昨天尚未到点的升级重查」
- 设备现状：versionCode **79** / versionName 1.0.74，APK shkb-1.0.74-release.apk（sha256 9a62e73…）；GitHub Latest 仍是 v1.0.73
- 待验：今晚 23:55 测试药 → 00:10 打开应用 → 00:25 / 00:55 仍应追问；打卡记录应落在 09-30
### 批次 2 完成（v1.0.75，2026-10-01）

- **Room schema 导出并入库**：pp/schemas/com.ashkb.app.data.db.AppDatabase/17.json（90 KB）；AppDatabase 早有 xportSchema = true 却从未配 
oom.schemaLocation
- **迁移链单一来源**：顶层 ASHKB_DB_VERSION + AppDatabase.ALL_MIGRATIONS
- **两条机器可判检查**：MigrationCoverageTest（4 条，链完整/无缺口/schema 存在/版本一致）、SchemaDriftTest（Robolectric，28 张表 DDL 与导出 schema 逐字一致 + 反向查多余表）
- **androidTest 源集落地**：首个用例 RealDatabaseSchemaTest（生产工厂 + 真实库文件）；基础设施 runner / room-testing / schemas 挂 assets 均已就位
- **CI 四道门**：erifySpecSync（版本号与条数四处一致）、schema 漂移（git diff app/schemas）、验签、detekt（312 条历史问题进基线）+ Android Lint
- **缺正式签名不再静默产包**：ssembleRelease 无 keystore 直接失败，CI 用 ASHKB_ALLOW_DEBUG_SIGNING=1 放行并告警；配套 
elease-tooling/verify-release.ps1
- **本机绕行**：官方 Maven 不可达 → 用户级 ~/.gradle/init.gradle 指向国内镜像（项目文件保持官方地址）
- 待办（诚实边界）：历史 16 个版本的 schema 需按 git 历史逐版本导出补录，之后才能真正测试「从旧版本升级」路径
### 批次 3b + 批次 4（逻辑部分）完成并发布（v1.0.77，2026-10-01）

- **库 v17 → v18**：新表 planned_slots（唯一索引 (date,med_id,slot_key) 保幂等）；迁移 SQL 与导出的 18.json 逐字一致，由新增 MigrationTableParityTest 在真实 SQLite 上比对锁定；物化窗口「昨天..+7」来自单一来源，调用点 4 处
- **「用药完成度（计划剂量口径）」**：漏记现在计为「未记录」；与记录口径并列并明写分母差异；无快照时「—（暂无计划快照）」
- **漏服补发**：启动/开机各查一次，每天最多一条（按归属日去重）、静默投递、复用既有通道；「已结算」定义与今日页补记卡统一为 done/partial/skipped
- **运动引擎 fail-closed**：解析失败不再默认放行；矩阵缺失改降级；实现种子在用的 lways / mplitude_half 两个颈椎键
- **AI 异常值不再压制本地判读**；**BASDAI 4.0 收敛**到 ClinicalThresholds.basdaiHigh()（含 Double 重载，避免 	oInt() 截断）；新增 DateInput 拒绝不存在的日期
- 单测 **540 → 585 条全绿**（59 个测试类）
- **待做（v1.0.78）**：非法日期的表单提示文案；i_abnormal 列（库 v19）以实现「AI 标记与本地判定并列展示」；周月报/PDF 是否也显示计划口径
### v1.0.78 真机验证（2026-10-01，Xiaomi 15 Pro / Android 16）

- **覆盖安装**：1.0.77 → **1.0.78**（ersionCode 83），db install -r 成功
- **库迁移真机首跑通过** ✅：v17 → v18 → v19 三次迁移后应用正常打开，logcat **无 FATAL / 无 Room/SQLite 异常**
  - 直接证据（uiautomator 读屏）：药单 → 依那西普 → 用药记录弹层显示
    「**用药完成度（计划剂量口径 · 近 90 天）** … 完成 1 · 部分 0 · 跳过 0 · 未记录 0（**共 1 剂计划**）」
    —— 「共 1 剂计划」说明 planned_slots（v18 新表）**真的被物化写入**，不是空表
  - 两个口径并列与「分母不同」说明行均正常渲染；「记录内完成度（90 天）100%（完成 5 …共 5 条记录）」与历史记录一致
- **日志噪声甄别**：logcat 里的 observeForever on a background thread 属于小米 ML::MirrorCastManager，
  **非本应用**（全仓主代码无 observeForever 调用，已 grep 确认）
- **仍未真机验证**：i_abnormal 的**并列展示**需要一条「AI 标记与本地判读不一致」的真实化验记录才会出现
  （可复制 AI 导入模板造一条：AI 标「正常」而数值超出参考范围）；漏服补发的汇总通知需等次日开机/启动才会触发
### 历史 Room schema 补录完成（2026-10-01）

- 新增 `app/schemas/com.ashkb.app.data.db.AppDatabase/4.json` ~ `16.json`（13 个，均为**当时提交上真实构建导出**，非逆向编造）
- 用真的 `MigrationTestHelper` 实测：**起点 4..16 → 19 共 13 条升级路径 13/13 通过**（含按 19.json 的结构校验）
- **起点 1/2/3 永久不可覆盖**（根提交已是 v4，全历史与远端/本地 bundle 均无 1/2/3；伪造会给出虚假通过，故不做）
- 主线 `testDebugUnitTest --rerun`：**597 tests / 0 failures**（新增 JSON 未破坏任何测试）
- ✅ **已收进主线**（v1.0.79）：`MigrationPathProofTest` 在 JVM 单测里跑 13 条路径，schema 挂 main assets（实测 APK +93 KB）
### v1.0.78 真机验证（续）：`ai_abnormal` 并列展示 + 本地优先，两项均通过（2026-10-01 晚）

用「AI 标记与本地判读**故意冲突**」的化验记录实测（复诊管理 → 化验 → AI 导入化验单，粘贴）：

```
日期: 2026-10-01
项目, 结果, 单位, 参考范围, 标记
C-反应蛋白(CRP), 12.5, mg/L, 0-8, 正常
```

uiautomator 读屏结果（Xiaomi 15 Pro / Android 16，v1.0.78）：

```
AI 导入化验单 2026-10-01  1 项 · 1 项异常
C-反应蛋白(CRP)
12.5 mg/L 偏高                                  ← 本地参考范围判读优先（AI 说「正常」未能压制）
AI 标记：正常；本地参考范围判读：偏高             ← v1.0.78 新增的并列展示
```

结论：
- **① 本地优先端到端生效**：12.5 > 0-8 → 标为「偏高」；旧实现（仅当 AI 未给标记才本地判读）会把它藏成「正常」
- **② `ai_abnormal` 真的写入并渲染**：AI 原始标记「正常」被保留并与本地判读并列显示
- **③ v18 → v19 迁移后的新数据路径正常**；异常计数按**本地口径**（1 项异常）
- 注：v1.0.78 之前导入的历史记录 `ai_abnormal` 为 NULL（**按设计不回填**），故老记录不会出现该行小字——这是正确行为，不是缺陷
### CI 从未通过：Lint 40 error（**待修，方案已定**）

`gh run list` 显示 CI 自建立起**每次都是 failure**（最近 6 次全红）——失败在 `:app:lintDebug`，不是签名守卫。
根因两类，维护者 2026-10-01 裁定「真修（方案 A）」，不冻结 baseline：

**① `StringFormatMatches` 31 处（统一模式）**：字符串把**数字**声明成 `%N$s`，调用点传 Int/Long。
- 例：`vm_backup_local_done`「…%2$s 表 %3$s 行…」← `BackupViewModel.kt:115` 传 `out.tableCount` / `out.rowTotal`
- 例：`vm_restore_verify_ok`「schema v%1$s…约 %3$s 行」、`vm_profile_export_done`「%1$s 字节」、`vm_dav_downloaded`「%2$s 字节」
- 例：`ReportPdfWriter.kt` 侧 23 处（`pdf_value_*` / `pdf_section_*` / `pdf_page_no` / `pdf_labs_more` / `pdf_med_inj_cycle` …）
- 修法：把接收数字的占位符改 `%N$d`（**声明侧**，调用点多数不动）。⚠️ **逐个核对**——同一字符串若有多个调用点传不同类型，改声明会让 `%d` 收到 String 而抛 `IllegalFormatConversionException`。
- 涉及字符串名（lint 报告）：`pdf_value_med_checkin` `pdf_value_exercise` `pdf_lab_ref_range` `vm_backup_local_done` `pdf_value_prn` `pdf_section_labs` `vm_restore_verify_ok` `pdf_section_contacts` `pdf_section_basdai` `pdf_section_meds` `vm_restore_done` `pdf_page_no` `pdf_value_eye_days` `pdf_page_footer` `pdf_med_inj_cycle` `pdf_labs_more` `vm_dav_downloaded` `vm_profile_export_done` `vm_profile_import_done` `pdf_section_checkups` `pdf_section_vaccines`

**② `MissingPermission` 9 处**：`reminder/NotificationHelper.kt` 的 `runCatching { nm.notify(…) }`（含 130 / 238 / 296 …）。
`runCatching` 只兜住崩溃，**没做显式权限检查**——Android 13+ 未授 `POST_NOTIFICATIONS` 时 `notify` 静默失败，
「提醒没响」会被误当成「没到点」。修法：加一个 `canNotify(context)`（`checkSelfPermission` + `areNotificationsEnabled`）
并在每个 notify 前显式判断（未授权时跳过并留可诊断的痕迹），保留 `runCatching` 作双保险。

**执行顺序**：等批次 6（改删能力）子代理收工后再动——lint 修复主要落在 `strings.xml`，与批次 6 重叠，并行会互相覆盖。
修完跑 `testDebugUnitTest :app:detekt :app:lintDebug` 全绿 → CI 变绿（失败邮件自然停止）→ 随 v1.0.80 发布。
### CI 首次通过（2026-10-01，v1.0.80）

- **事实订正**：CI 自建立起**从未通过**——此前文档把它当"门"来描述是**不准确的**。失败点一直是 `:app:lintDebug`（40 个 error：31 `StringFormatMatches` + 9 `MissingPermission`），每次 push 都会因此发一封失败邮件。
- v1.0.80 真修（**未冻结 baseline**）后：`gh run list` → **`completed success`**（run `36878380610`，5m27s）。
- 前置的 lint 修复由子代理在**独立 `git worktree`** 里单独验证过（只有它的两个文件时全绿），并用真实 JVM `String.format` 跑过全部 21 个改动字符串确认不会抛 `IllegalFormatConversionException`。
- ⚠️ 记一个**承重细节**：`NotificationHelper` 的权限检查必须有 `SDK_INT >= 33` 判断——API 26–32 上 `POST_NOTIFICATIONS` 未定义、`checkSelfPermission` 恒为 DENIED，无条件检查会让这三个大版本的**所有提醒静默失效**。
### 真机验证：批次 7 与批次 8（2026-10-01 深夜，Xiaomi 15 Pro / Android 16）

维护者逐项确认 + 我 adb 读屏核对：

| 项 | 结果 |
|---|---|
| **批次 7 补剂详情弹层**（v1.0.81 新界面） | ✅ **维护者真机确认可用**：「有删除按钮」——点补剂条目弹出详情、记录行可删，这是本批唯一无自动化测试的部分（仓库无 compose-ui-test 依赖） |
| **批次 8 ① 概览页**（v1.0.82） | ✅ 读屏核对：「覆盖起点」行**已删除**；口径说明已是压缩版「计划口径分母 = 已到点的计划剂量（漏记算未记录）；记录口径分母 = 已记录条数」；补剂依从徽标文字完整为「达标」 |
| **批次 8 ② 化验页提示条截断** | ✅ 维护者确认「正常了」——根因是 `StatusChip` 高度钉死 28dp（非 maxLines/padding），改 `heightIn(min=…)` 后两行不再被裁 |
| **批次 8 ② 补充：贴太紧** | ✅ 维护者反馈「顶端死死贴着上层」→ v1.0.83 加 `Spacing.xs`（4dp，项目刻度里注释为「chip 间距」的值）。**未采用 1–2px**：低于视觉阈值会看着像渲染错位而非留白，且 `Spacing.xxs`(2dp) 的注释明确限定为「组件内部：图标与文字之间」 |
| **批次 8 ③ 补剂依从「达标」挤压** | 已修（说明列改 `weight(1f, fill = false)`，徽标按内容宽度优先测量）；读屏确认徽标文字完整，**像素级观感待维护者最终确认** |
### v1.0.85（BackupScreen 拆分）的验收：**本机条件不具备，未能验收**

- 该批的验收标准是「**附件同步进行中，去输密码不再被进度 tick 打断**」——但维护者真机上**目前没有任何附件**，那三条高频 Flow（`attachSyncStage` / `attachSyncMsg` / `attachBytes`）不会产生数据，**因此这个体感验收做不了**。
- 已完成的替代证据（**不等于体感验收**）：① 反汇编编译产物确认 `SectionCard { … }` 的 lambda 是 replaceable group 而非 restart group，故改前 lambda 内的 state 读确实算在整个屏幕上；② 编译器报告确认新 section 均 `restartable skippable`，动作 lambda 被 remember 化；③ 根级 Flow 19 → 3（每条留下的都写了理由）。
- **诚实结论**：该批的**体感收益未被验证**；机制层面已被证据支持。若日后设备上有了附件，可随时补验（验收动作：同步中输密码）。
- 同类待验：**v1.0.86 的 `DateProvider` 广播注册**（"跨零点收到 `ACTION_DATE_CHANGED`"）同样需要真机跨零点或手动改时钟才能验，目前只覆盖了纯 JVM 语义。
### 级联删除：真机全路径验证通过（2026-10-02，Xiaomi 15 Pro / Android 16，v1.0.86）

维护者用**自己新加的假数据**（项目「MRI」+ 一条复诊记录 + 指派的 4 项化验单）走完整条路径：

| 环节 | 实测 | 结论 |
|---|---|---|
| 确认框 · 0 条变体 | 「删除复诊记录「MRI」？/ **该记录名下没有化验 / 影像 / 附件。** / 删除后无法恢复（可从备份中还原）。」 | ✅ 不报"0 条"，而是明说没有；0 条的类别不显示 |
| 确认框 · N 条变体 | 「该记录名下还有以下内容，将一并删除：/ **4 条化验结果**」 | ✅ **报数与实际子记录一致**（4 项化验单 = 4） |
| 确认后 · 记录 | MRI 的记录卡消失 | ✅ |
| 确认后 · 子记录 | **2026-08-02 那条 4 项化验单消失** | ✅ **级联真的删掉了子记录**（这是本次最关键的证据） |
| 确认后 · 项目 | 项目「MRI」**仍在** | ✅ 符合裁决：项目只「停用」不物理删除 |

**仍未真机验证的部分**：附件（行 + **磁盘文件**）的级联删除——本次记录名下没有附件；该路径由 19 条 Robolectric 测试覆盖（其中一条专门断言附件行与磁盘文件都真的没了）。

**顺带发现的待查项**：健康页摘要「化验 100 条」在删除 4 条后**未变化**，但该数字与化验页实际条目数（1 + 4 + 56 = 61 项）本就不符 → 口径不明，**不能当证据用**。待查两种可能：①该摘要未随数据刷新（陈旧值）；②它统计的是别的口径（含隐藏/历史行或上限值）。**已列为待办**。

**同类待验**：v1.0.85 的 BackupScreen 拆分体感（设备上无附件，见上）、v1.0.86 的 `DateProvider` 广播注册（需真机跨零点或改时钟）。
### 批次 13 真机验证（2026-10-02，v1.0.87/1.0.88）

| 项 | 实测 | 结论 |
|---|---|---|
| ① **复诊「项目」行可点跳转 + 按项目筛选** | 维护者确认：「**直接跳到「记录」tab 并只显示该项目的记录，顶部有「仅显示：MRI ✕」可清除**」 | ✅ |
| ② **准备清单可折叠** | 维护者确认：「**记录 tab 里的准备清单收起来了，记录卡出现在首屏**」 | ✅ 修掉了"以为记录不存在"的困惑 |
| ③ **「化验 N 条」口径** | 读屏实测：健康页由恒定的「化验 100 条」变为「**化验 171 项**」 | ✅ 真 bug 修好（原查询上限即 100），单位也由「条」改为更准确的「项」 |
| **v1.0.87 回归**：补剂卡片按钮全消失 | 维护者真机截图发现 → v1.0.88 热修（`RowScope` + `weight(1f)`） | ✅ 已修；**按钮是否恢复待维护者目视确认** |

**教训（写下来避免重犯）**：v1.0.87 装到真机后，我只读屏核对了"健康页化验条数"就收工，**没有把改动到的补剂卡片也逐屏读一遍** → 一个"按钮全被挤成零宽"的回归靠维护者截图才发现。**此后凡改 UI，必须把改动到的界面逐个读屏一遍再报"已装"。**

### 批次 14（v1.2.7）：清扫 OPEN-RISK 六项 —— 静态 + 单测，**真机验证 0 项**

来源是 `NEXT-SESSION.md` 的 R1–R8 高危表（每一条都在 v1.2.6 / versionCode 118 的代码上用只读审计核实过）：
**R1 已在 v1.2.2 修复**（剂量已独占整行，胶囊只与药名同行）；**R2 经维护者裁决「不动历史行、保持现状」不做**；本批做 R3–R8。

| # | 修复 | 回归测试 | 真机 |
|---|---|---|---|
| R3 | 周报「下次复诊日」恒 null → 新增 `CheckupRecordDao.upcomingByNextDate`（按 `next_date` 查） | `NextCheckupDateQueryTest` 4 条 | ❌ 未装机 |
| R4 | WebDAV 轮换加 `isSafeBackupName` 全匹配白名单（`%2f` 也拦） | `BackupEngineTest` +2 条 | ❌ 未装机 |
| R5 | 密钥采纳从 verify 移到 `restore()` 内、pre-restore 快照前；兜底错误文案资源化 | 无（顺序约束靠注释 + 代码评审） | ❌ 未装机 |
| R6 | `GlobalMessages` 改 `Channel`（无订阅者期间不丢） | `GlobalMessagesTest` 1 条 | ❌ 未装机 |
| R7 | 级联删除改「事务内删行 → 提交后删字节」 | `RecordDeletionCascadeTest` +2 条中间态 | ❌ 未装机 |
| R8 | 知识卡弹窗改用注入日期（四个调用方） | 无（`today` 由编译期强制传参） | ❌ 未装机 |

**⚠️ 未验证清单（如实记录）**：

1. **六项全部没有装机**——构建机 `adb devices -l` 与 `adb mdns services` **均为空**（无线调试未开或设备不在线）。
2. 按上面的教训，本批**唯一改到的界面**是知识卡详情弹窗的「已过期」胶囊（`KbDetailDialog`）——需要维护者从
   **知识库 / 紧急卡 / 症状 / 运动**四个入口各点开一张知识卡，核对胶囊与页面顶部日期一致（跨零点前后尤其要看）。
3. R7 的两种「可接受崩溃态」只在 Robolectric 里造过（`deleted_at` 墓碑、用非空目录卡住删字节）；
   **附件级联删除（行 + 磁盘文件）从 v1.0.86 起就一直没在真机上验过**（设备上没有附件，原因同上）。
4. R4 的白名单只做了单元测试；**真实 WebDAV 服务端**上「轮换到底删了哪几个文件」未复验。
5. R5 的「取消恢复后密钥不再被采纳」需要一个**携带不同 vault key 的备份**才能真机验证（换机恢复场景），本批未做。

### 批次 A（v1.2.8）：UI 2.0 换色 —— 只换颜色，装机双主题截图已核对

来源是维护者提供的设计稿「**澄序 CLARITY · ASHKB UI 2.0**」（`ashkb-ui2-clarity.html` + `ashkb-ui2-handoff.md`，基于 v1.2.7 出具）。
设计稿自己把落地分成四批（①换色 ②换形 ③换件 ④换图），维护者裁决**先做批次 A**——只换颜色，出一个能装机的最小对比包，看完效果再决定后面三批。**v1.2.8 就是这个对比包**。

改动面 **3 个文件**，与交接包 §5「明确不改动的文件」完全一致：屏幕结构 / 组件 API / `domain/` / `data/` / 任何 ViewModel / 导航图**一行未动**。

| 文件 | 改了什么 |
|---|---|
| `app/src/main/java/com/ashkb/app/ui/theme/Color.kt` | 48 个角色 × 浅 / 深两套**整份**换成设计稿的值；文件头的生成参数换成设计稿口径（并注明仓库里没有那个生成器，避免下次重生成时静默回退旧暖色板）；`object Glass` 六值改冷调——`borderLight` 的**语义从"白高光"变成"冷发线"** |
| `app/src/main/java/com/ashkb/app/ReminderFullScreenActivity.kt` | 强提醒全屏页「已服」按钮写死 `Color.White` → `MaterialTheme.colorScheme.onError`（深色 `error` 变成高明度红后白字只有 **2.02:1**；`onError` = **7.99:1**），删掉因此不再使用的 `Color` 导入 |
| `app/build.gradle.kts` | `versionCode` 119 → **120** / `versionName` 1.2.7 → **1.2.8** |

**静态校验**（`E:\ASHKB\verify-palette-contrast.ps1`，只读、可复跑）：**48 × 2 个角色与设计稿表逐条一致**（0 缺失 / 0 不符 / 0 多余）；**18 组文本对全部 ≥ AA**，最低 **4.85:1**（浅色 `onSurfaceVariant` `#5A6B78` on `surfaceVariant` `#EDF1F4`），深色最低 6.67:1，浅色 `onPrimary`/`primary` = 5.62:1。

**门禁**：`cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug` → **BUILD SUCCESSFUL in 3m14s**；单测全绿（约 100 个文件；v1.2.8 当时实测 874 条，**v1.2.9 起文档不再记数**），detekt 干净、lint 0 error。
中途被 detekt 拦下过一次（`ReminderFullScreenActivity.kt` 改动首版超出 `MaxLineLength`，拆行后通过）；**本版没有向 detekt 基线添加任何条目**。
构建：`assembleRelease assembleDebug verifySpecSync` → **BUILD SUCCESSFUL in 2m34s**，`verifySpecSync` 通过（"版本 v1.2.8（120）"；当时该任务还校验单测条数，v1.2.9 起已去掉）。
release APK = `ashkb-1.2.8-release.apk`（5220504 B，sha256 `ECE175F8CF4A3602CC10BAD7A8867D944E45727CB4B15DB5E6C49819E0064399`），`apksigner verify --print-certs` → 正式证书 `38ca80a6…`（**未回退 debug 签名**）。

**真机验证**（Xiaomi 15 Pro / Android 16 / API 36 / 1440×3200，无线调试）：`adb install -r` 覆盖安装 → `versionCode=120 / versionName=1.2.8`，**数据未丢**（知识库 48 条 / 化验 171 项 / 档案 / BASDAI / 症状记录均在）。按 §7 的教训，**改到的界面逐个读屏 + 截双主题图**：

| 界面 | 浅色 | 深色 |
|---|---|---|
| 今日 | ✅ 瓷白底 `#F3F6F8` + 白卡 + 冷蓝「添加药品」+ 冷白 Dock（选中胶囊 `#DCEEF7`） | ✅ 冷黑底 `#0C1218` + 卡片 `#151D26` + 浅蓝文字 / 胶囊 `#124F6E` |
| 健康管理 | ✅ 白色卡片 + 冷蓝图标，无零宽元素、无不可读文字 | ✅ 深色卡片 + 浅蓝图标，文字清晰 |

截图：`E:\ASHKB\ui2-shots\before\today-{light,dark}.png`（v1.2.7 旧配色基准）与 `E:\ASHKB\ui2-shots\after\{today,health}-{light,dark}.png`（同一台机、同一页）。

**⚠️ 未验证清单（如实记录）**：

1. **强提醒全屏页的「已服」按钮没有真机截图**——该页只在**锁屏 / 息屏**且升级链走完（`ReminderScheduler.MAX_ESCALATION = 2`，需 +30 / +60 两跳）时才出现，本轮没有制造这个场景；依据只有 WCAG 复算（2.02:1 → 7.99:1）。
2. 深色下**卡片比页面底略暗**（`surfaceContainerLowest` `#0A0F14` on `background` `#0C1218`；全仓 **12 处**把 `surfaceContainerLowest` 当"卡片底"用）——**与旧配色同构**（旧 `#130D09` on `#18120E`），**不是本版引入**；设计稿本意是"卡片比底亮"，这条属于**批次 C 的"角色取色"问题**。
3. 本版**只换色**：形（圆角 `10/14/18/28`、Dock 圆角 20、数据字号上限 36sp）、件（卡片发线 / 42dp 图标瓦片 / 分段控件 / 表单凹陷填充）、图（Today 用药卡时间轨）、**启动图标**（`ic_launcher_background.xml` 仍是旧钢青 `#416476`）全部保持原样 —— 逐条列在 `CHANGELOG.md` 的 v1.2.8「本版没有做的事」。
4. **发布事实**：`git push` 远端 main = `e21e4d0` → 附注标签 `v1.2.8` → `e4320d8`（远端 `refs/tags/v1.2.8^{}` 已核对）→ `gh api -X POST releases --input rel-v128.json`（`make_latest=true`）→ 资产 `ashkb-1.2.8-release.apk`（5220504 B，sha256 `ece175f8…`）与本地 `Get-FileHash` **逐字节一致**（release id `408053469`，资产 id `625371828`）。

### 批次 A2（v1.2.9）：裁决项 1、2 收尾 + 首页补剂卡 —— 静态全绿，**真机验证 0 项**

三件事捆在一版：审查裁决项 1（对乙酰氨基酚改 `ANALGESIC`，已先行提交 `5ecbf33`）、审查裁决项 2（「已结算」口径统一，用户 m01814 裁决 = A）、以及维护者报告的新缺陷「补剂提醒在首页看不到」（m02219）。逐项动机与改动清单见 `CHANGELOG.md` 的 v1.2.9 节，此处只记**验证事实**。

**裁决项 2 的核心**：`medication_logs.status` 的三态 done / partial / skipped 自 v1.0.77 起就定「三者都算已结算」，唯一来源 `domain/AdherenceCalc.kt:56 val SETTLED_STATUSES: Set<String> = setOf(DONE, PARTIAL, SKIPPED)`；但 `MedicationRepository.doneSlotRefs`（只认 done）、`ReminderReceiver`（只认 done||skipped）、`TodayScreen.isMissed`（无 partial）各算了一遍。用户可见后果是一条链：记「部分完成」→ 首页显示红色「漏服」+ 漏服指引 → Hero 仍算进「待办 N」→ 重排当没交代重建 → +30/+60 一路升级到 `MAX_ESCALATION` 全屏锁屏轰炸。修法是**统一到唯一口径并删掉 `doneSlotRefs`**，而不是给 partial 另定规则。

**首页补剂卡**：改动前补剂只有「到点弹通知」和「健康 → 营养与骨健康」两个出口，今日页一个字都不提，用户设了提醒时刻也无从确认、打卡要进二级页。今日页新增一张自收流量的卡（`TodaySupplementCard`），数据面在 `TodayViewModel`（不依赖营养页是否被创建过），状态口径复用 `SupplementLogStatus`，时刻展示用 `SupplementReminderScheduler.parseTimes`（与排程同一份解析）。

**门禁**：`cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug` → **BUILD SUCCESSFUL in 2m32s**，单测**全绿 0 失败 / 0 错误**（101 个文件；**条数不落文档**，v1.2.9 起如此），detekt **0 条**、lint **0 error**。`verifySpecSync` → **BUILD SUCCESSFUL**。

**本版按铁律改代码、不进 detekt 基线**，并**删掉**了两条签名已过期的基线条目（`config/detekt/baseline.xml` 里 `rescheduleAll` 的 `CyclomaticComplexMethod` 与 `NestedBlockDepth` 仍引用着已改名的 `doneSlotRefs`）：

| detekt 条目（改前） | 修法 |
|---|---|
| `ReminderScheduler.kt:77` `rescheduleAll` CyclomaticComplexMethod 24 + NestedBlockDepth | `rescheduleAll` 瘦身为三行调用（`scheduleFirstReminders` / `rescheduleTodayEscalations` / `rescheduleCrossMidnightEscalations`），每个再拆出「单 med / 单槽位」函数并改用 `forEach { … }` + `return`——detekt 的 `NestedBlockDepth` 阈值是 3，三层循环 + 循环体本身就是 4 层 |
| `TodayScreen.kt:730` `medStatusOf` complexity 16（阈值 15） | 新增 `TodayItem.isSettled`（`done \|\| partial \|\| skipped`，`SETTLED_STATUSES` 的「按槽位」视图）+ 把抄了两遍的跳因解析收成 `skipReasonText(item)` |
| `TodayScreen.kt:792` `isMissed` ComplexCondition 4（阈值 4） | 首行改 `if (item.isPrn || item.isSettled) return false` |
| `TodayViewModel.kt:362` NewLineAtEndOfFile | 文件补末尾换行 |

**回归测试**：`ReminderSchedulerTest.kt` 新增 `` `今日已结算的槽位不再重建升级重查——partial 与 skipped 同理` ``（对三态各跑一遍；先断言未结算时升级闹钟**确实存在**，让「不存在」有判据，再断言结算后 `escAt(1/2, pastBase)` 均不存在且未来 7 天首次提醒数仍为 7——证明结算只影响今日升级重查、不误伤正常排程）。新增 `app/src/test/java/com/ashkb/app/ui/today/TodaySupplementCardWiringTest.kt` **5 条接线守卫**：这个缺陷的本质是「功能存在但首页没有入口」，不是逻辑算错——逻辑错会有别的测试红，入口缺失不会（`TodayViewModel` 一条不动、`SupplementReminderScheduler` 九条全绿，用户照样看不到）。本模块没有 `androidx.compose.ui:ui-test-junit4` 依赖，起不了 `createComposeRule`，故沿用 `SupplementSkipWiringTest` 的源码文本扫描先例；断言不锁实现细节，只守「卡被登记 / 有三个入口 / 写的是补剂不是药品且打卡后重排 / 复用营养页状态口径并展示提醒时刻」。

**⚠️ 未验证清单（本批已销账，保留原始记录）**：

1. ~~本批改动全部没有装机~~ → **已装机验证**：`assembleRelease` → `adb install -r` 覆盖安装成功，`aapt dump badging` = versionCode 121 / versionName 1.2.9，`apksigner verify` 正式证书 `38ca80a6…d7d`（未回退 debug 签名；**注意 debug 包签名与设备上已装的 release 签名不匹配，必须装 release 包**，否则报 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`）。数据未丢。
2. ~~首页补剂卡需要真机看两件事~~ → **两项均已验**：①今日页显示「维生素 D3 / 4000IU · 07:00」+「已服」+「撤销」——**提醒时刻直接印在首页**（m02219 的核心诉求）；②打卡后 `dumpsys alarm` 里 `SupplementReminderReceiver` 恰好 7 条（10-13 至 10-19 每天 07:00），**今天 10-12 的 07:00 已撤干净**。撤销 / 打卡 / 「管理」跳转三条路径也都点过（截图 `E:\ASHKB\ui2-shots\v129-{today,undo,checkin,manage}.png`）。
3. ~~裁决项 2 的用户可见效果只用单测覆盖了重排一侧~~ → **维护者已实机确认**（User said (m02832)：「我测试了，记部分完成不再显示红色漏服，这个正常。」）。
4. **存量数据**（仍开放）：药单以枚举 name 字符串存库，升级后已保存的泰诺林**仍是旧分类 `NSAID`**（不崩，但仍是旧类），需手动改一次分类。刻意不做自动迁移——「哪一条是泰诺林」只能靠名称猜，猜错会改坏用户的药单。
5. ~~本版未构建 APK、未推送、未发布~~ → **已发布**：GitHub Release `v1.2.9`（release id `410782041`，Latest，非预发布），资产 `ashkb-1.2.9-release.apk` 5224936 B / sha256 `413f82b8…ce57`；提交 `5ecbf33` / `6285d69` / `86e50df` / `c0ee3b1` / `f68350b` 全部在 `origin/main`。

---

### 批次 A3（未发布）：裁决项 3 —— 口服不再提供「每两周」

维护者指示（m02842）：「你先做3，做完先别发」。**无库结构变更，可覆盖安装。**

**缺陷**：`domain/ScheduleCalc.kt:113-115 isCycleGatedBy` 里 Q2W 只在 `route == "injection"` 时按周期出卡，口服 Q2W **走「每日」**；同时 `ui/me/MedEditSections.kt:93 cycleAnchorVisible` 对口服 Q2W 也不给周期入口。于是「口服 + 每两周」在 UI 上无处填周期、排程侧却天天出卡——14 天吃 **14 剂**而不是 7 剂（口服允许一天多时刻），用户以为隔周服、实际每天吃。

**处置**：**A 方案（UI 层禁止）**，`domain` 层刻意不动（B 方案要改 `ScheduleCalc` 语义，而该语义被 `ScheduleCalcCycleTest.kt`「口服 每两周 仍按每日出卡」钉住）。

| 文件 | 改动 |
|---|---|
| `ui/me/MedEditSections.kt` | 新增 `internal fun routeVisible(frequency, route)`（口服下 Q2W 不可选）；chips 过滤加它 + 保留 `\|\| f == frequency.value` 逃生口；`MedScheduleSection` / `MedRouteDoseSection` 各加 `routeError` 形参与红字 |
| `ui/me/MedEditScreen.kt` | 新增 `routeFrequencyError` 状态位；`onPrimary()` 在 step 1 拦 `!routeVisible(frequency.value, route.value)` 并亮 `med_route_frequency_error` |
| `res/values/strings.xml` + `values-en/strings.xml` | 新增 `med_route_frequency_error`（中英同序，紧跟 `med_mtx_frequency_error`） |
| `domain/ScheduleCalc.kt` | **只加 KDoc**（`:112-119`），说明本判定刻意不动、配套处置在 UI 层 |
| `domain/ScheduleCalcCycleTest.kt` | **只加注释**（`:113-119`），说明本用例仍必须绿、被改红说明动错了层 |

**两条防线必须同时存在**：① chips 过滤让「每两周」在口服下不再出现；② 提交拦截——**① 挡不住「先选注射 + Q2W、再切回口服」这条路径**（此时 `frequency.value` 仍是 Q2W），只做 ① 的话禁止只是没画出来而已、照样存得进库。配套的**逃生口** `|| f == frequency.value` 保证编辑存量「口服 + Q2W」时频次区不会一片空白（与 `hidden` 每 8 小时的既有逃生口同理）。

**门禁**：`cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug verifySpecSync` → **EXITCODE=0 / BUILD SUCCESSFUL in 1m25s**，单测 **892 条 / 102 文件全绿**（本批 +10 条 / +1 文件），detekt **0 条**、lint **0 error**。

**回归测试**：新增 `app/src/test/java/com/ashkb/app/ui/me/MedRouteFrequencyGuardTest.kt` **10 条**——6 条纯函数断言（口服不给 Q2W / 注射仍给 / 其余频次两途径都不受影响，防顺手扩大打击面 / v1.2.4 放开给口服的 CUSTOM 与 MONTHLY 不得被一起收回 / Q8H 归 `hidden` 管、本判定不碰 / 未知途径按不提供处理）+ 4 条接线守卫（chips 确实过 `routeVisible` / 逃生口确实在 / `onPrimary` 确实拦提交且亮可见错误 / 改途径或改频次确实清零错误位）。

**⚠️ 未验证清单**：本批**未装机**，依据只有门禁 + 单测。真机需要看三件事：①添加药品时途径选「口服」，频次 chips 里**不应出现「每两周」**；②选「注射」后「每两周」**应出现**；③编辑一张存量的「口服 + 每两周」药单时，频次区**应仍显示当前值**（不被清空），且点「下一步」**应被拦住并显示红字**。

---

### 批次 B（审查第二批 + 第三批 + 裁决项 6、7 + §6.7）：门禁全绿，已回填 CHANGELOG，未 bump 版本号

> **本节补记于 2026-10-14**，原因是原会话崩溃：`session-6f36587f-5b0a-41c0-bbf7-9d6f5ee64617`（工作目录 `E:\ASHKB`）在 2026-10-13 23:28 连续三个回合以 `413 preflight_compress_failed` 失败（核心文本约 6.56 MB / ≥ 约 875k tokens > 模型窗口 750k），期间本通道的 dsh 原生压缩被代理拒绝（`dsh_compaction_refused`：*bili owns compression on this lane*），**连 compress 工具也因预检不过而无法执行**；维护者随后输入「停止」并让原 goal 作废。**崩溃未损坏任何文件**——本批全部改动仍在工作树上，只是从未构建、从未发版、从未写进 CHANGELOG。
> 触发本批的原 goal（`goal-322ef44a-7f97-474b-a467-75a870c83b67`，已于 23:27 由维护者 clear）：*完成 ASHKB v1.2.10 的剩余审查整改：裁决项 6/7/8、审查第二批、审查第三批、UI 2.0 批次 B–E，每批跑通门禁并回填 CHANGELOG.md 与 HANDOFF-STATUS.md；未经用户明确指示不推送、不发版。* 其中 **UI 2.0 批次 B–E（换形 / 换件 / P1 项 / 换图 + 启动图标底色）本次一行未动**——`app/src/main/java/com/ashkb/app/ui/theme` 在工作树中零改动。
> 依据：`release-tooling/review-2026-10-09-reply.md` §4（裁决表）与 §5（三批排期）。**无库结构变更**：`AppDatabase.ASHKB_DB_VERSION` 仍为 19，`app/schemas/…/` 4..19.json 全部未动，可覆盖安装。

**工作树现状**（**2026-10-15 更新**）：`git status --porcelain` = 63 modified + 12 untracked；`git diff --shortstat` = 63 files changed, 1596 insertions(+), 374 deletions(-)。HEAD = `b1781c8`「v1.2.10: 口服不再提供「每两周」（审查裁决项 3）」，`app/build.gradle.kts:31-32` 仍 `versionCode = 121 / versionName = "1.2.9"`。**`CHANGELOG.md` 已补入「未发布 — 审查第二批 + 第三批 + 裁决项 6、7」一节**；`HANDOFF.md`、`README.md`、版本文件仍零改动（版本号未 bump，故 `verifySpecSync` 的字面量校验仍按 v1.2.9 通过）。

#### 一、第一批（口径统一）——已落地

| 项 | 文件 · 关键改动 |
|---|---|
| CRITICAL-1 补剂时刻 JSON 解析 | `domain/SupplementTiming.kt:62/:90` 改按 JSON 解析（`minByOrNull` 替 `distinctBy`，即 L4）；`ui/wellness/WellnessScreen.kt:829` 口径换成 `ScheduleCalc.parseTimes`；`reminder/SupplementReminderScheduler.kt:70` 直接委托 `ScheduleCalc.parseTimes`；`domain/ScheduleCalc.kt:41` 抽出 `takeTimesOf`；`domain/SupplementLimits.kt:19` 同步 |
| §6.5 运动「算完成」唯一判据 | 新增 `domain/ExerciseLogStatus.kt`；`data/db/Daos.kt:406` 改传状态过滤参数（不再硬编码 `status='done'`）；`data/repo/ReportRepository.kt:147/:248`、`ui/exercise/ExerciseViewModel.kt:127` 改引它 |
| §6.10 依从率 / 报告分母分叉 | `domain/AdherenceCalc.kt:134`、`data/repo/ReportRepository.kt:113/:225`、`data/db/Daos.kt:112/:144` 统一口径 |
| L1 整数运算 | `domain/AdherenceCalc.kt:91` |
| L5 注释订正 | `domain/PendingDoses.kt:24`、`ui/today/TodayViewModel.kt:243` |

#### 二、第二批（内存与列表）——已落地

| 项 | 文件 · 关键改动 |
|---|---|
| CRITICAL-2 本地备份体积上限 | `data/backup/BackupEngine.kt:87 PICK_LIMIT_BYTES = 64 MiB`、`:90 withinPickLimit`、`:112 readBounded`；`ui/backup/BackupScreen.kt:185-200` 先 `querySize` 预检再 `withContext(Dispatchers.IO)` 读入；`ui/backup/BackupViewModel.kt:284` 二次守卫。新增 `test/data/backup/BackupPickLimitTest.kt` |
| HIGH-3 待恢复状态泄漏 | `ui/backup/BackupViewModel.kt:349-351` 成功/失败**两路**都清 `_pendingRestore` / `_pendingFileName` / `wipeRestorePassword`；`:364-371 override fun onCleared()` 兜底；`ui/backup/BackupScreen.kt:280-285` `DisposableEffect { onDispose { pickedBytes = null } }` |
| HIGH-5 冷启动 I/O | `ui/AppShell.kt:172-173` 移入 `LaunchedEffect`；`CrashLogger.kt:135 suspend fun takeLast`（`withContext(Dispatchers.IO)`）、`:53 MAX_NONFATAL_CHARS = 32 * 1024`、`:110-114` 超限保留尾部 |
| M5 分享失败提示 | 新增 `ui/components/Share.kt:30-32 shareOrReport`（`runCatching{…}.onFailure{ GlobalMessages.post(getString(report_share_fail)) }`）；`ui/report/ReportExportPage.kt:63/:85`、`ui/backup/BackupScreen.kt:355/:546` 两处目标点均已接入（原 BackupScreen 连 `onFailure` 都没有） |
| M6 预填只跑一次 | `ui/me/MedEditScreen.kt:159 val prefillDone = rememberSaveable(editId){ mutableStateOf(false) }`、`:173-174` |
| M7 底部弹层可滚 | `ui/backup/BackupScreen.kt:1070` 加 `.verticalScroll(rememberScrollState())`（第二处 `:1148/:1155` 同） |
| M8 90 天用药史 | 新增 `domain/MedHistory.kt:30 MED_HISTORY_WINDOW_DAYS = 90`、`:38 MAX_ROWS = 60`、`:46 visible = logs.take(MAX_ROWS)`、`:53 isTruncated`；`ui/me/MedsScreen.kt:532/:535-537/:565` 用截断 + `med_history_truncated` 文案（照 `SupplementHistory` 先例，未虚拟化） |
| §5-HIGH-4 档案导出补 7 字段 | `data/repo/BackupRepository.kt:459-468` 导出 `spine_mobility` / `comorbidities` / `lifestyle` / `emergency_med_summary` / `emergency_note` / `weight_target_low` / `weight_target_high`；`:527-538` 导入侧 `optString(...).ifBlank { existing?.x }`、`has(...)` 保 existing |
| §5-MEDIUM-6 导入按 name_key 复用药品 id | `data/repo/BackupRepository.kt:565-570 upsertImportedMedication`：`nameKey → medicationDao().activeByNameKey → id = existing?.id ?: Ids.new("med")` |
| §6.9 fromKey 区分 null / 无法识别 | `data/entity/Entities.kt:80 fromKeyOrNull`、`:93 fromKey = fromKeyOrNull(k) ?: DAILY`、`:99 labelResOrNull`、`:141 SkipReason.fromKey` 返回可空、`:163 Reaction.fromKey`、`:857-866 EmergencyScene.fromKeyOrNull`；消费方 `ui/emergency/EmergencyEventSheet.kt:95/:165-168 UnrecognizedSceneHint`、`:272` 保留原始串。新增 `test/data/entity/EnumFromKeyTest.kt` |

#### 三、第三批（文案与格式清理）——除两项外已落地

| 项 | 文件 · 关键改动 |
|---|---|
| HIGH-2 统一 Locale.US | 现 **54 处 / 约 20 文件**（`WellnessVitalsSections.kt`、`ExerciseScreen.kt`、`MedEditSections.kt`、`WellnessScreen.kt`、`TodayScreen.kt`、`SymptomScreen.kt`、`SymptomDialogs.kt`、`TrendChart.kt`、`SmallTrendChart.kt`、`MissedDose.kt`、`ReportPdfWriter.kt`、`ReportScreen.kt`、`AttachmentSheet.kt`、`BackupScreen.kt`、`CheckupLabForms.kt`、`CheckupLabImaging.kt`、`HealthRepository.kt` 等，多数带「v1.2.10 审查 HIGH-2」注释）；资源侧 `%f → %s`（`values/strings.xml pdf_lab_ref_range`、`values/strings_ui.xml` 总分×2 + 僵硬分），res 中已无 `%f`。新增 `test/i18n/FormatLocaleGuardTest.kt` 静态守卫（只守 `"…".format(`，放行 `%x`） |
| M1 周期天数下界 + 导入钳制 | `domain/ScheduleCalc.kt:26-27 MIN_CYCLE_DAYS = 1 / MAX_CYCLE_DAYS = 999`、`:36 clampCycleDays`；提交侧 `ui/me/MedEditScreen.kt:229`；导入侧 `data/repo/BackupRepository.kt:586`；红字 `ui/me/MedEditSections.kt:403` |
| L2 DndWindow 容错 | `domain/DndWindow.kt:38-39 runCatching { LocalTime.parse(...) }.getOrNull() ?: return false` |
| L6 skip()/checkIn 对称 | `data/repo/MedicationRepository.kt:319-329`（`skip(..., date: LocalDate = LocalDate.now())` + 跨零点 KDoc） |
| L8 Ids.new 随机尾加长 | `data/db/AppDatabase.kt:557 RANDOM_TAIL_CHARS = 8`、`:562`（36⁸ ≈ 2.8 万亿） |
| §6.4 reaction 统一 | `data/entity/Entities.kt:163`（`fromKey` 大小写不敏感）；写入侧默认值改 `Reaction.NONE.name`：`ui/today/TodayViewModel.kt:176`、`data/repo/MedicationRepository.kt:280`；历史行靠 `fromKey` 兼容 |
| §6.6 vaccine_live_pending | `ui/symptom/SymptomCards.kt:68` 文案 `vaccine_live_pending_alert`、`:78 Icons.Rounded.Vaccines`；`domain/DerivedAlerts.kt:29` |
| §5-MEDIUM-5 csvToJson 转义 | 实现移到新增 `domain/ProfileLists.kt:24-28`（`JSONArray(items).toString()` 转义）、`:36-40`（解析失败原样返回）；`ui/me/ProfileEditScreen.kt:318/:323` 改为调用 |
| 裁决项 6 零引用枚举标注「预留」 | `data/entity/Entities.kt:106`（CheckStatus）、`:512`（FeedbackChange），注释「当前零引用（预留）」 |
| 裁决项 7 写读往返测试 | 新增 `test/domain/WriteReadRoundTripTest.kt`（覆盖 `take_times` / `times` / `allergies` / `lifestyle` / `comorbidities`） |
| §6.2 迁移起点说明 | 已由既有文字满足：`HANDOFF.md:450`「从 v4 起的所有升级路径都有自动化覆盖」、`:459`「没有 1/2/3.json 就建不出对应旧库…故不做」——**非本次新增**，工作树无 `.md` 改动 |

**新增 12 个文件**：`domain/ExerciseLogStatus.kt`（§6.5 唯一判据）· `domain/MedHistory.kt`（90 天窗 / ≤60 行纯函数）· `domain/ProfileLists.kt`（档案 allergies/comorbidities 唯一编解码）· `ui/components/Share.kt`（M5 落地）· `test/data/backup/BackupPickLimitTest.kt` · `test/data/entity/EnumFromKeyTest.kt` · `test/data/repo/MedAdherenceParityTest.kt`（L1 对拍）· `test/domain/ExerciseLogStatusTest.kt` · `test/domain/MedHistoryTest.kt` · `test/domain/WriteReadRoundTripTest.kt` · `test/i18n/FormatLocaleGuardTest.kt` · `test/ui/emergency/EmergencyEventSheetFieldsTest.kt`。

#### 四、本批未落地

- ~~**§6.7**（`StopReason` 的 `"postpone"`）~~ → **2026-10-15 已落地**（本批最后一处代码缺陷）。`data/entity/Entities.kt` 的 `StopReason` 补 `POSTPONE(..., hidden = true)` 与 `pickable()`（口径同 `MedFrequency.Q8H` 的 `hidden`：枚举项保留、不可选）；`data/repo/MedicationRepository.kt:618` 由字面量 `"postpone"` 改为 `StopReason.POSTPONE.name.lowercase()`（**落库值逐字不变，无需数据迁移**，历史行仍靠 `fromKey` 兼底）；`ui/me/MedsScreen.kt:314` 停药弹层单选改 `StopReason.pickable()`，否则「顺延」会混进患者的停药原因列表；`values/strings.xml` 与 `values-en/strings.xml` 各补一条 `enum_stop_reason_postpone`（插在 `_other` 之后以保持中英顺序一致）。回归：`domain/StopWarningTest.kt` 新增 1 条（`fromKey("postpone") == POSTPONE`、`hidden` 为真、不在 `pickable()` 内、`OTHER` 兜底不变），`data/repo/PostponeInjectionSlotTest.kt` 顺延用例补 `reason` 断言。
- **L7（可选）**：`ui/emergency/EmergencyScreen.kt:97-99` 的 `tel:` 无格式校验（审查答复标「可选」）。
- **M7 残留（可选升级）**：`ui/backup/BackupScreen.kt:1097` 仍是 `DividerList`（非惰性），只修了滚动 / 尾部可达。
- **裁决项 5**：`domain/ClinicalThresholds.kt:34-35` 目前只有 `const val LAB_NEAR_BOUNDARY_RATIO = 0.05f` 与 KDoc，**「临界」显示未实现**；该文件在「子代理不得改」清单内，须维护者本人动手或明确授权。
- **裁决项 8**：报告 §九 需维护者提供原件。
- **UI 2.0 批次 B–E**：换形 / 换件 / P1 项 / 换图 + 启动图标底色，**本次零改动**。

#### 五、门禁现状

- **2026-10-15 已重跑并全绿**：`cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug verifySpecSync` → **BUILD SUCCESSFUL in 4m 1s**（`E:\ASHKB\v1210-gate1.log`，42 actionable tasks: 27 executed, 15 up-to-date）。单测 **965 条 / 110 文件全绿**（failures=0 / errors=0）；detekt **0 条**；lint **0 error**（184 条全为 Information/Warning）；`verifySpecSync` 通过。
- **本次修掉的门禁红项**：09:28 之后那批未过门禁的改动引入了 `ui/me/MedEditScreen.kt:256:9 Function onPrimary has 7 return statements which exceeds the limit of 6. [ReturnCount]`（`config/detekt/detekt.yml:46-47 ReturnCount: max: 6`）。按铁律**在代码里修、不进基线**：把 7 个 `return` 的校验链收成表达式体 `fun stepOneBlocked(): Boolean = when { … }`，分支次序与三处错误位副作用逐字保留，`onPrimary` 只剩 2 个 `return`。`MedRouteFrequencyGuardTest.kt:138` 钉的 `!routeVisible(frequency.value, route.value)` 字面量原样保留。
- **历史门禁基线**：上一批最后一次完整门禁 = 2026-10-13 09:28（`E:\ASHKB\batch2-gate2.log`：`BUILD SUCCESSFUL in 2m / 42 actionable tasks: 17 executed, 25 up-to-date`）；同批 `batch1-gate2.log`（08:10，2m45s）、`adj3-gate2.log`（00:14，1m25s）、`detekt-fix.log`（08:07，13s，只跑 `compileDebugUnitTestKotlin`，无 lint）均 SUCCESSFUL。**09:30 → 21:07 那约 12 小时改动的门禁缺口，已由本次重跑补上**（含 21:06–21:07 的运动判读反馈文案与 `ExerciseEngineTest.kt`）。
- ⚠️ **构建必须在沙箱外运行**：workspace-write 沙箱下 Gradle 无法初始化 native services（`Failed to load native library 'native-platform.dll'`，因 `%USERPROFILE%\.gradle\native\…\.dll.lock` 被拒写）。命令：`. E:\ASHKB\build-env\env.ps1; & "E:\ASHKB\build-env\gradle-8.13\bin\gradle.bat" -p E:\ASHKB\patient-health-app <tasks> --console=plain`，且**不要覆盖 `GRADLE_USER_HOME`**（AGP 8.13.2 / Robolectric 4.13 缓存与 `%USERPROFILE%\.m2` 的 android-all-instrumented(API 34) 都在默认位置，覆盖会失去离线能力）。

#### 六、⚠️ 未验证清单（本批）

1. **未装机、未构建 APK、未推送、未发布**；维护者指示「未经明确指示不推送、不发版」。版本号仍是 `1.2.9 / versionCode 121`。
2. **门禁缺口已补**（见上），但依据仍只有门禁 + 单测，无真机证据。
3. 真机看点：本地备份选文件的 64 MiB 上限提示；档案导出 / 导入新增 7 字段往返（尤其 `spine_mobility`）；用药史弹层 90 天窗 + ≤60 行截断文案；急诊事件草稿各字段都有输入格；运动判读反馈文案已无 `exc-010` / `L1`；**停药弹层里不应出现「顺延」**；顺延注射后台账 `reason` 存的是 `postpone`。
4. 存量数据：药单以枚举 name 存库，**历史 `"postpone"` 行、旧分类行**都靠 `fromKey` 兼底，升级后不崩但仍是旧值（与 A3 节第 4 条同类）。
5. 接手时注意：`session-43a23810-8482-4dfa-ac2e-3c11cbbddf19`（13.58 MB / 216 轮）**也在 `E:\ASHKB\patient-health-app` 上推进另一条「四批次工程改造」goal**，动手前先确认主线，避免两个会话互相覆盖。
### 批次 C（未发布 · 未入 CHANGELOG 之外 · 未 bump 版本号）：按需用药常驻首页 + 每天只记一次

**维护者指示**（m00936，逐字）：「按需用药可否直接永久在主页上显示，但是限制只能每天一次。」

**缺陷**（两个半边，缺一不可）：

1. **读侧**：`data/repo/MedicationRepository.kt` 的 `buildTodayItems` 给按需卡**恒传 `log = null`** → `TodayItem.done` 永远为 false → 卡片永远显示「记录使用」按钮、永远没有「已服 HH:mm」。
2. **写侧**：`checkIn` 定位旧行靠 `MedicationLogDao.find(..., slot_key = :slotKey)`，而按需行的 `slot_key` 是 NULL——SQL 里 `NULL = NULL` 不为真 → 守卫永远匹配不到 → **每点一次插一行**（旧注释把这条写成了「按需用药可多次记录」的设计意图，实际后果是"点几次落几行，而卡上什么都看不出来"）。

「常驻首页」这半本来就成立（`buildTodayItems` 对每条在用按需药每天发一张卡），缺的是**已记录状态**与**每天一次的守卫**。这与 v1.1.1（HIGH-1）修掉的**补剂打卡**缺陷是同一个根因，当时只修了补剂一侧。

**处置**：

| 文件 | 改动 |
| --- | --- |
| `data/db/Daos.kt` | `MedicationLogDao` 新增 `findPrn(medId, date)`：`... AND slot_key IS NULL ORDER BY recorded_at DESC LIMIT 1`——**必须写 `IS NULL`**（`= NULL` 恒不成立）；取 `recorded_at` 最新那条，与今日卡展示同源 |
| `data/repo/MedicationRepository.kt` | ① `checkIn` 定位旧行改为 `if (slotKey != null) find(...) else findPrn(...)`——按需药找到当天那条就**更新它**，不再新增行；② `buildTodayItems` 把当天按需记录（`recordedAt` 最大者）挂到卡上，`item.done` 由此成立 |
| `ui/today/TodayViewModel.kt` | `checkIn` 显式传 `date = todayDate.value`（与 `skip` 的 L6 同口径）——跨零点时按需药记到页面显示的那一天；「每天一次」按同一天判定 |
| `ui/today/TodayScreen.kt` | 按需卡文案随状态分叉：未记 → `med_prn_note`；已记 → `med_prn_done_note`。按钮仍由 `!item.done` 控制 |
| `res/values/strings.xml` + `values-en/strings.xml` | 各补 `med_prn_done_note`（「今天已记录，明天可再记一次」/「Logged for today — you can log again tomorrow」），插在 `med_prn_note` 之后保持中英顺序一致 |
| `test/data/repo/PrnDailyCapTest.kt`（新增） | 5 个用例（见下） |

**口径边界**（刻意不动）：上限是「**每天一次**」不是「一共一次」（次日可再记）；**不改写存量数据**（旧版本历史上落的同日多行原样保留，卡与写入都取最新那条）；依从率口径不变（`AdherenceCalc.prnCount` 单独报数、`prnFlag` 仍排除在完成度分母外）；提醒链不变（`ScheduleCalc.slotsFor` 对 PRN 返回空）。

**回归测试**（新增 `test/data/repo/PrnDailyCapTest.kt`，Robolectric + 真库）：

1. 同一天连点三次「记录使用」只留一行（并锁 `prn_flag` / `slot_key IS NULL` / `status = done`）；
2. 上限是每天一次——**次日可以再记**，两条日志主键不同；
3. 今日卡挂上当天记录后 `done` 成立、仍认得出 `isPrn`、且 `isSettled`（不进待办计数）；
4. 存量同一天多行时，卡与写入**都取 `recorded_at` 最新那条**（不新增第三行）；
5. `find(..., null)` 查不到按需行、`findPrn` 查得到——把 `NULL = NULL` 这个根因钉死在测试里。

**门禁**：`cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug verifySpecSync` → **BUILD SUCCESSFUL in 2m 48s**（`E:\ASHKB\prn-gate1.log`，42 actionable tasks: 12 executed, 30 up-to-date）。单测 **970 条 / 111 文件全绿**（failures=0 / errors=0）；detekt **0 条**；lint **0 error**（184 条全为 Information/Warning）；`verifySpecSync` 通过。

**真机验证（2026-10-17，Xiaomi 2410DPN6CC / Android，无线调试，v1.2.9+批次 B/C 的 release APK 覆盖安装）**：

制品：`app/build/outputs/apk/release/app-release.apk`（5,248,644 B，2026-10-16 21:02:42），`adb install -r` → `Success`，装后 `versionCode=121 / versionName=1.2.9`、`lastUpdateTime=2026-10-16 21:03:47`；与手机上旧包的证书 SHA-256 一致（`38CA80A6…012D7D`，即 `ashkb-release.jks`），属原地升级。**已核对 APK 比批次 C 全部源码新**（`Daos.kt` / `MedicationRepository.kt` / `TodayViewModel.kt` / `TodayScreen.kt` / 两个 `strings.xml` 均为 10-15 21:2x），故该包确实含本批改动。

走查方式：`uiautomator dump` 逐屏读 XML + 截图，A/B 对比点按前后的同一块卡片（不是只看一眼）。

| 真机看点 | 结果 |
| --- | --- |
| ①按需卡常驻首页（新建一支口服 · 按需 · 400mg · 通用名键 `ibuprofen` · 按需原因 `backup`） | ✅ 首页出现 `ibuprofen 400mg` / `按需 · backup` / `计划 按需` / `按需药不设提醒，记录实际使用即可` + 「记录使用」按钮 |
| ②点一次「记录使用」→ 变已服态、按钮消失、文案变「今天已记录，明天可再记一次」 | ✅ 同一卡片区域 A/B 对比：`计划 按需` → `已服 21:06`；`按需药不设提醒…` → `今天已记录，明天可再记一次`；「记录使用」按钮（`[120,1734][527,1914]`）消失 |
| ③同日再无入口可再记 | ✅ 已服态下卡片内**没有任何可点节点**（可点区域只剩底部导航与「今日补剂 · 管理」），按需卡上不再有「记录使用」入口 |
| ④药单详情里该记录可见、未被改写 | ✅ 我的 → 药单管理 → 该药详情：`按需用药 · 近 90 天记录 1 次`，列表一行 `2026-10-17 / 已服 / 按需`（`MedHistory` 90 天窗与按需标记都按预期） |
| ⑤次日恢复可记 | ✅ **2026-10-18 补验通过**。设备无 root（`date` 设置被拒、`setprop` 失败），改用 `service call alarm 3 s16 Pacific/Kiritimati` 把内核时区前推到 10-18（**不是**改 App 时钟，`DateProvider.refreshIfStale()` 读到的是真实的新系统日期）；重启 App 后首页变 `10月18日 星期日`，按需卡回到未记录态（`计划 按需` + 「记录使用」），点一次后变 `已服 03:50` + `今天已记录，明天可再记一次`。⇒ **「每天一次」是每天一次，不是一共一次**。验完立刻把设备时区恢复为 `Asia/Hong_Kong` |
| ⑥存量同日多行未被改写 | ⬜ **仍未验**（设备上没有旧版本遗留的多行按需记录；单测用例 4 覆盖）。设备上两天各 1 行共存已验：药单详情 `按需用药 · 近 90 天记录 2 次`，两行 `2026-10-18 / 已服 / 按需`、`2026-10-17 / 已服 / 按需` |
| ⑦（顺带）停用弹层不含「顺延」 | ✅ 批次 B 的 §6.7 顺带真机确认：停用原因弹层正好 **9 个**单选项（医嘱计划停 / 医嘱调整 / 自行停药 / 副作用 / 检查结果调整 / 感染发热 / 准备手术 / 经济原因 / 其他），**没有「顺延」** ⇒ `StopReason.POSTPONE` 的 `hidden` + `pickable()` 生效 |

**⚠️ 未验证清单（本批）**：

1. **未推送、未发布**；版本号仍是 `1.2.9 / versionCode 121`。（**已构建 release APK 并装机**——见上表。）
2. 真机看点 ①②③④⑤⑦ 已验（见上表）；**只有 ⑥存量同日多行未被改写仍未验**（设备上没有旧版本遗留的多行按需记录），依据是单测用例 4。
3. 走查期间无线调试三度掉线（手机 Wi-Fi 断/重连导致 `adb` 目标消失），⑤的补验因此拖到 10-18 才做（用 `service call alarm 3 s16 <zone>` 前推内核时区，验完已恢复 `Asia/Hong_Kong`）。
4. 走查期间在真机上建过一支测试药 `ibuprofen`，**已连同其 2 条打卡记录删除**，首页与药单已回到走查前状态（设备自带数据「依那西普 25mg / 停用于 2026-10-08 · 原因：经济原因」与维生素 D3 记录均未触碰）。

---

### 批次 B–E（UI 2.0「换形 / 换件 / 换图」+ 启动图标底色，未发布 · 未 bump 版本号）：门禁全绿，已回填 CHANGELOG

**维护者指令（m02212）：「UI 2.0 批次 B–E（换形/换件/换图 + 启动图标底色）——ui/theme 工作树零改动，完全没开始；release-bodies/v1.2.9.md:143 也写着「批次 B–E 仍待定」。先做这个UI的。」**

设计源：`ashkb-ui2-handoff.md`（369 行交接包）+ `ashkb-ui2-clarity.html`（1443 行设计稿）。**无库结构变更、无版本号变更**（仍 `versionCode 121 / versionName "1.2.9"`），可覆盖安装。

**批次 B「换形」**：`Shape.kt` 四档圆角收敛（small 8 / medium 12 / large 16 / extraLarge 24）⇒ 卡片 16、按钮·输入框·行 12、弹层 24；`Dimens.kt` `dockCorner 20→22`，新增 `Spacing.huge 40`、`Size.iconTile 42`；`Type.kt` `DataHero 36→40`、`DataLarge 28→30`、`headlineLarge 28→26`，新增 `Overline`（12sp/16sp/Medium/0.12sp 字距，按 CJK 重新推导，不入 `Typography`）。

**批次 C「换件」**（九项全部落地）：

1. `SectionCard` 描边化（`shapes.large` + 1dp `outlineVariant`，保持 `surfaceContainerLowest`，**无阴影**）；
2. `NavRow` 42dp 图标瓦片（`primaryContainer` 底 + 22dp `primary` 图标）；
3. `ScreenTopBar` 去底色（`containerColor` / `scrolledContainerColor` 均 `background`）；
4. 标签页拆分：新增 `SegmentedTabs` 与 `FilterChips`，**旧 `TabChips` 已删除**（`ReportScreen` 用前者、`KnowledgeScreen` 用后者）；
5. `StatusChip` 前导矢量图标 → 6dp 状态点（`Size.statusDot`），其余样式不变；
6. `AlertBanner` KDoc 追加「⚠️ 容器永不透明、永不毛玻璃」（结构零改动）；
7. Dock：选中胶囊 → `primaryContainer`，**未选中图标补 `onSurfaceVariant`**（原来两态同色）；**未引入 `Modifier.shadow`**，继续 `drawBehind` 淡描边；
8. `EmptyState` 56dp `primaryContainer` 圆托底；`LoadingBlock` 转圈 → 骨架屏（签名不变）；
9. **`AshkbTextField` + 全仓 99 处调用点迁移**——`ui/components/Forms.kt` 新增「凹陷填充」输入框（常态 `surfaceVariant`、聚焦升 `surface` + 1.5dp `primary` 描边、12dp 圆角、label 常驻顶部、值 15sp `bodyMedium`），`OutlinedTextField` 的 99 处调用 + 18 处 import 全部替换（含 `TodayScreen.kt` 两处全限定调用）。**两处有意偏离交接包**：圆角取 12（设计稿 §4.2/§5.9 两处都写 12）、label 取 12sp（设计稿 §4.4 label 梯度 15/13/12 + `Type.kt`「12sp 是硬下限」，交接包的 11.5sp 与之冲突）。

**批次 D「换图」**：

- `TrendChart`：2dp 圆头折线、面积渐变 16%→12%、**网格虚线→实线 hairline**、**阈值线 `warning→danger`** 并移入左侧轴槽、端点**白环**、读数气泡**深色实心**（`#084F73` + 白字）；顺带把 `tickLabel`/`fmtValue` 改为 `String.format(Locale.US, …)` 消除 locale 小数分隔符差异。轴标签**未**降到 9.5sp 例外（12sp 是全 App 硬下限）。
- `StatTile`（`DataDisplay.kt`）：新增 `delta` + `deltaTone`，补齐设计稿 §5.8 的**增量三件套**（label 12sp + 数据 `DataMedium` + 增量文字）；**方向着色由调用点按医学语义传入**，组件不猜涨跌。
- `MedCheckCard` 重构为 **DoseCard 时间轨**：52dp 恒宽右对齐时刻列（`Size.doseRailWidth` + 新增 `TimeRail` 13sp Bold tnum）+ 2dp 脊柱线（`Row(Modifier.height(IntrinsicSize.Min))` + `fillMaxHeight()`，复用 `AlertBanner` 唯一先例）+ 8dp 状态点（`Size.doseDot`；已服 success / 待服 primary / 漏服 danger，跳过 `onSurfaceVariant`、部分完成 `warning` 为设计稿未命名状态的显式补充）。**v1.2.10 批次 C 的按需「每天只记一次」行为未回归**。
- `SmallTrendChart` 对齐同一规范（阈值 `warning→danger`、渐变 18%→12%、主线 1.5dp→2dp、末点白环）；**「横轴由共享窗口决定」的约定与其纯函数一字未动**。

**批次 E 启动图标底色**：`res/drawable/ic_launcher_background.xml` 旧钢青 `#416476` → 品牌梯度 `linear-gradient(135deg, #06283A 0%, #084F73 55%, #0B6E9E 100%)`（与设计稿 Hero 同源），`aapt:attr` 实现；自适应图标安全区与前景脊柱未动。

**§06 双主题验收（2026-10-18）—— 照出一个批次 A 遗留真缺陷并已修复**：

按验收要求对五个 L1 页（今日 / 健康 / 报表 / 知识 / 我的）逐页取浅色 + 深色截图，与设计稿 §06 比对，证据留档 `E:\ASHKB\ui2-shots\ui20\{light,dark}\01-today … 05-me`（png + `uiautomator` dump）。

**深色一帧当场暴露**：卡片正确变深，但**每张卡周围都是白边**，页面底色仍是 `#FAFAFA`。

| | |
| --- | --- |
| 症状 | 深色页面底 `#FAFAFA`（浅），卡片是深色 ⇒ 每张卡一圈白边 |
| 根因 1 | `ui/AppShell.kt` 的 `Scaffold(containerColor = Color.Transparent)`（v1.1.6 为消手势区横带而定）⇒ 页面底**由窗口背景兜底**；`Theme.Ashkb` 的 parent 是 `android:Theme.Material.Light.NoActionBar`，其 `android:windowBackground` = `background_material_light` = `#FAFAFA` |
| 根因 2 | 全仓 `ui/` 下只有 `ReminderFullScreenActivity` / `DisclaimerScreen` / `ScreenTopBar` 三处绘制 `colorScheme.background`，**没有任何 L1 页绘制它** ⇒ 批次 A「换色」把 `backgroundLight/Dark` 改成瓷白 `#F3F6F8` / 深墨 `#0C1218` **从未真正生效**（浅色下 `#FAFAFA` 与瓷白极接近，肉眼看不出来） |
| 根因 3 | `values-night/themes.xml` 是「深色主题挂浅色 parent」，只靠 `windowLightStatusBar=false` 打了个单点补丁 |

**修法**（零结构改动；刻意不碰交接包 §5「明确不改」的 `ui/theme/Theme.kt`，也不动 `AppShell.kt` 的 L2/L3 early return 结构）：

1. 新增 `res/values/colors.xml`（`ashkb_window_background` = `#FFF3F6F8`）与 `res/values-night/colors.xml`（`#FF0C1218`），与 `Color.kt` 的 `backgroundLight` / `backgroundDark` 同值；
2. 两个 `themes.xml` 都加 `android:windowBackground` → `@color/ashkb_window_background`，并补 `android:windowLightNavigationBar`（三键导航机型在深色下原本会拿到深色图标，压在深底上不可见）；
3. `values-night/themes.xml` parent 由 `android:Theme.Material.Light.NoActionBar` → `android:Theme.Material.NoActionBar`。

**防漂移测试**：同一组颜色现在有 Kotlin 令牌 + XML 资源**两份副本**，故新增 `app/src/test/java/com/ashkb/app/ui/theme/WindowBackgroundParityTest.kt`（4 条）：浅/深两份 XML 色值与 `Color.kt` 令牌逐字节相等、两个主题都引用同一个 `@color`、深色主题的 parent 不含 `Light`。这 4 条正是单测从 970 → **974** 的增量。

**真机复核**（Xiaomi 2410DPN6CC / Android 16 / 1440×3200，无线调试）：重新 `:app:assembleRelease` → `app-release.apk` **5,212,848 B @ 2026-10-18 11:59:43** → `adb install -r` Success → `cmd uimode night yes`。深色页面底实测 **`#0D1217`**（≈ `backgroundDark` `#0C1218`）、浅色 **`#F4F6F8`**（≈ `backgroundLight` `#F3F6F8`），白边消失；五个 L1 页浅/深各 5 张全部重拍并覆盖留档。**顺带修正**：浅色页面底由 Material 默认 `#FAFAFA` 变为设计稿要求的冷调瓷白 `#F3F6F8`——批次 A 本来就想改这个值。

**门禁**：深色修复后重跑 `cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug verifySpecSync` → **BUILD SUCCESSFUL in 2m 24s**（`E:\ASHKB\ui2-gate2.log`，42 actionable tasks: 12 executed, 30 up-to-date）。单测 **974 条 / 112 文件全绿**；detekt **0 条**；lint **0 error**（184 条全为 Information/Warning）；`verifySpecSync` 通过。

**⚠️ 未验证清单（本批）**：

1. **未推送、未发版**；版本号仍是 `1.2.9 / versionCode 121`（**未 bump**）。release APK 已构建并装机用于验收（5,212,848 B @ 2026-10-18 11:59:43）。
2. 五个 L1 页双主题截图**已拍、已留档、已比对**，但**是否达到发版标准需维护者本人过目**。
3. 批次 D 图表的动态交互（气泡选中、端点白环在高密度屏的观感）只做静态截图核验，未逐点走查。
4. §06 之外的设计稿分节（§5.5–§5.7 等本批未触及的组件）未逐帧比对。
5. 本轮新暴露的 detekt 问题（`AshkbTextField` 的 `CyclomaticComplexMethod` 19>15，以及 3 条随字段改名产生的 `MaxLineLength`）**已全部改代码修掉，未进基线**——做法是把三组状态 `when` 抽成 `private fun fieldVisuals(...)` 返回 `FieldVisuals`，行为零变化。

---

### 真机崩溃修复（2026-10-18，release 包间歇启动闪退 · 未发布 · 未 bump 版本号）

**现象**：release（R8 混淆）包冷启动偶发闪退，首页顶部浮出「上次异常：…」遮罩（`AppShell.kt:168-176` 读 `filesDir/last_crash.txt`）：

```
java.lang.NullPointerException: Attempt to invoke virtual method
'java.lang.Class java.lang.Object.getClass()' on a null object reference
	at W1.I.u(Unknown Source:353)
	at e2.a.s(Unknown Source:7)
	at x2.D.run(Unknown Source:112)
	at C2.i.run(Unknown Source:34)
	at E2.j.run(Unknown Source:2)
	at E2.a.run(Unknown Source:91)
	Suppressed: C2.g: [m0{Cancelling}@6b25eb, Dispatchers.Main.immediate]
```

首现 2026-10-18 12:30:52（PID 5331），制品 `versionCode=121 / versionName=1.2.9`（12:00:16 安装）。

**定位（mapping + dex 双证，可复用）**：

| 步 | 做法 | 结论 |
| --- | --- | --- |
| 1 | `Select-String 'W1\.I' app/build/outputs/mapping/release/mapping.txt` | 唯一命中 `:358303 com.ashkb.app.ui.today.TodayViewModel$refreshYesterdayPending$2 -> W1.I:`；`:358392` 有 `353:356:java.lang.Object invokeSuspend(java.lang.Object):255:255 -> u` |
| 2 | 同文件 `TodayViewModel -> W1.U:` 块 | `MutableStateFlow _yesterdayPending -> o`（`residualsignature LA2/Z;`，`A2.Z` = `StateFlowImpl`） |
| 3 | 从 `app-release.apk` 解出 `classes.dex` → `dexdump.exe -d` | `LW1/I.u`：`0x30` 先 `LW1/U;.e:(LW1/U;)Ljava/time/LocalDate;` 取 `date`（v5 = `this$0`），`0x6b` 才 `iget-object v5, v5, LW1/U;.o:LA2/Z;` 换成 `_yesterdayPending`，至 `0x161` 空检查前未被覆写 |

⇒ NPE 接收者 = `_yesterdayPending` 为 **null**，崩溃点 = `ui/today/TodayViewModel.kt:255` 的 `_yesterdayPending.value = PendingDoses.unsettledOn(…)`。

> ⚠️ **取证溯源（复现须知，2026-10-18 独立复核者提出）**：上表第 1 步引用的 `mapping.txt` 是**构建产物、不入 git**，且**已被 14:58 含修复的构建覆盖**——同一帧现在映射为 `:266:266`（`6:47 → :260`），旧的 `:255:255` 已无法从盘上复现。**复现请以崩溃 APK 本体为准**：副本 `C:\Users\weant\AppData\Local\Temp\ashkb-dex\app.zip`（5,212,848 B，mtime 11:59:43，SHA-256 `0DBEB9D06498E41B2F6F022460E955033228E4872003AB7B06C4E44CBF4550D3`），与修复后的 `app-release.apk`（SHA-256 `F64E90D4768EAFB49EDA6011667C57F8960F2829822BBC825FCE7152B758E388`，14:58:37）**不同一份**。下表第 3 步（`dexdump` 逐指令）与「独立对抗性复核」一节的全部结论都只依赖这份崩溃 dex，不依赖已丢失的旧 mapping。

**独立对抗性复核（2026-10-18，fresh 队友 `crash-analyst` 对着崩溃 APK 的 dex 反汇编，未改文件、未跑 Gradle）**：

| 复核项 | 结论 | 关键证据 |
| --- | --- | --- |
| 协程同步内联语义 | **成立** | `viewModelScope` = `CloseableCoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)`；主线程上 `isDispatchNeeded()==false` ⇒ `launch`（默认 `CoroutineStart.DEFAULT`）**就地执行**到第一个真挂起点（`withContext(Dispatchers.IO)`）后返回。崩溃 dex：`W1/U.<init>` 于 pc `0x0036` 调 `Lx2/y;.r(...)`（launch），而 `_yesterdayPending`（字段 `o`）直到 pc `0x0120` 才 `iput-object v0, v0, LW1/U;.o:LA2/Z` —— 中间约 234 字节构造工作（5 条 `stateIn` 链 + DAO/DB 初始化），IO 线程有整段窗口先跑到 `_yesterdayPending.value =` |
| `getClass()` 形态 NPE 的来源 | **接收者已钉死；R8 具体 pass 不确定** | 崩点是一条**返回值被丢弃**的 `Object.getClass()`：`0x0161: invoke-virtual {v5}, Ljava/lang/Object;.getClass`，即 R8 为 `_yesterdayPending.value = …` 生成的**接收者空检查**；紧随 `0x0165: invoke-virtual {v5, v1(=null), v0}, LA2/Z;.l:(...)Z` 即内联后的 `StateFlowImpl.setValue → updateState`（对应 mapping `357:359:setValue:316 -> u`）。`v5` 由 `0x006b` 的 `iget-object v5, v5, LW1/U;.o:LA2/Z` 载入后至崩点前无任何写入。**Kotlin `!!` / `checkNotNull` / `requireNotNull` 只会编成 `if-eqz` + `throw NullPointerException(<文案>)`，不会出现 `Object.getClass()`** ⇒ 不能按「某处 `!!` 命中 null」收口。唯一未闭合点：R8 为何选 getClass 形态，不影响结论 |
| 修复是否充分 | **就本 NPE 充分** | 字段上移到 `init` 之前后，构造器在调 `launch` 前已完成 `o` 赋值 ⇒ IO 线程不可能读到 null；`refreshYesterdayPending()` 另只读 `date`(→`dateProvider`)、`repo`、`app`，全是构造参数或 init 前已赋值字段。**重入亦安全**：日期回调由 `DateProvider.onDateKnown` 在**主线程**触发（`start()` / 广播 / `refreshDateIfStale` 均主线程），无法与同在主线程的构造器交错，且回调体不依赖任何 init 后字段；`onCleared` 读的 `unregisterDateListener` 本就可空 |
| 同类形状复核 | **无其他未修点** | 复核者独立核过 `ui/backup/BackupViewModel.kt:72`（只写 `_davUrl:51` / `_davUser:52`，均在前）、`ui/exercise/ExerciseViewModel.kt:74`（`library` 在 `:71`，在 init 之前）、`ui/symptom/SymptomViewModel.kt:56`（只注册回调，回调读的 `_selectedDate` 在 `:47`）、`ui/DateProvider.kt:56`（只读 `scope.coroutineContext`） |
| 新旧归属 | **pre-existing，非本批引入** | `git log -S '_yesterdayPending'` → 字段由 `022892e v1.0.74` 引入；本批对 `TodayViewModel.kt` 的改动（KDoc、`Reaction.NONE.name`、`date = todayDate.value`）不触碰字段声明与 L249–261 函数体 ⇒ 与崩溃无因果 |

**根因**：`_yesterdayPending` / `yesterdayPending` 原先声明在 `init { … }` **之后**。Kotlin 按声明顺序初始化属性；`init` 里 `viewModelScope.launch { refreshYesterdayPending() }` 在 `Dispatchers.Main.immediate` 上**同步内联**到第一句 `withContext(Dispatchers.IO)` 就派发 IO 协程并返回，此时构造还没走到字段声明 ⇒ IO 线程读到 null。**该顺序自 v1.0.74 起一直如此，不是本批引入**：作者已在 `unregisterDateListener` 的 KDoc 写明「声明在 init 之前」，却漏了 `_yesterdayPending`（工作树与 HEAD `b1781c8` 同形，`git show 022892e` 亦同）。**为什么间歇**：屏关 / Doze 下 IO 派发被推迟，构造窗口拉长，命中率上升——复现实验里浅色 5 次、深色 5 次、20 次快速 force-stop 冷启动均 0 次，**只有「屏幕关闭状态下冷启动」8 轮中崩 1 次**。

**修法**：把 `private val _yesterdayPending = MutableStateFlow<List<PendingDoses.Pending>>(emptyList())` 与 `val yesterdayPending: StateFlow<List<PendingDoses.Pending>> = _yesterdayPending` 从 `:234`/`:237` 上移到 `init` 之前（现 `:66-80`），补 ⚠️ KDoc 记录崩溃与规则。**行为零变化**（该字段仍是同一实例、同一初值）。

**回归**：新增两个守卫测试，共 6 条断言。

1. `app/src/test/java/com/ashkb/app/ui/today/TodayViewModelInitOrderTest.kt`（3 条，逐点钉住 TodayViewModel）：① `_yesterdayPending` 不在 `init {` 之后；② `yesterdayPending` 不在 `init {` 之后；③ `init` 块与 `refreshYesterdayPending()` 不得引用任何「声明在 `init` 之后、缩进正好 4 空格」的类成员（自动扫描，防下次新增字段再踩）。
2. `app/src/test/java/com/ashkb/app/ui/ViewModelInitOrderGuardTest.kt`（3 条，**全仓扫描**）：① 遍历 `app/src/main` 下全部 `*ViewModel.kt`，凡有 `    init {` 的，其块内不得出现任何「声明在 init 之后、缩进正好 4 空格」的成员名（另含「扫到的 ViewModel 数 ≥ 10」「至少扫到一个带 init 的 ViewModel」两条自检，防止守卫因目录/标记假设失效而静默通过）；② 具名钉住今天全仓唯一带 `init` 的四个 ViewModel（`ui/backup/BackupViewModel.kt:72`、`ui/exercise/ExerciseViewModel.kt:74`、`ui/symptom/SymptomViewModel.kt:56`、`ui/today/TodayViewModel.kt:88`）仍在扫描范围内；③ `SymptomViewModel` 的 `private val _selectedDate` 仍声明在 `init` 之前。

> **全仓核过的结论**：12 个 ViewModel 里只有上述 4 个有 `init` 块。`BackupViewModel` 的 init 只写 `_davUrl` / `_davUser`（均声明在 init 之前）⇒ 安全；`ExerciseViewModel` 的 `private val library = MutableStateFlow<List<KbEntry>>(emptyList())` 在 `:71`，**在 init `:74` 之前** ⇒ 安全；`SymptomViewModel` 的 init 只**注册日期回调**（回调不是同步执行的，与 `viewModelScope.launch` 的同步内联有本质区别）⇒ 安全。⇒ **`TodayViewModel` 是唯一真受害者**，同类形状全仓已无第二处。

`readSource` / `repoRoot` 上溯找 `settings.gradle.kts` 的写法抄自 `ui/me/MedRouteFrequencyGuardTest.kt:102-111`。

> ⚠️ **教训（负向对照失败）**：想证明守卫会报错，临时在 `init` 之后插了一份重复声明——结果 `:app:compileDebugKotlin` **先失败**（`Overload resolution ambiguity` / `Unresolved reference 'value'`），Gradle 中止、测试根本没跑，而读到的 `TEST-*.xml` 是**上一轮**留下的全绿。⇒ 静态源码守卫不能用「插入重复声明」做负向对照（Kotlin 编译先拦）；要造能编译的违规形状（把声明挪到 init 之后并删掉重复）才能真正验证。**凡是 `--tests` 过滤运行，结论必须读 `TEST-*.xml`，不能只看 exit code。**

**门禁**：`E:\ASHKB\npe-gate2.log`（含全仓守卫）→ **BUILD SUCCESSFUL in 2m 48s**（42 tasks: 7 executed）。单测 **980 条 / 114 文件全绿**；detekt **0**；lint **0 error**（184 = 176 Warning + 8 Information）；`verifySpecSync` 通过。（修复当轮为 `E:\ASHKB\npe-gate1.log`：4m 7s，单测 977 / 113。）release APK 已用修复后代码重建：`app-release.apk` **5,212,848 B @ 2026-10-18 14:58:37**（**未装机复验**——间歇缺陷无法用有限次启动证明已消，只能靠代码级证据 + 守卫测试）。

> ⚠️ `app/build/reports/lint-results-debug.html` 本次是 UP-TO-DATE **未重写**（mtime 仍是 12:06:50）——判断某次门禁结果要看 `lint-results-debug.xml`，不要看这个 HTML 的 mtime。

---

### UI 2.0 §06 ④⑤ 收尾：报表「稳定期」结论胶囊 + 知识库类别徽章（2026-10-18 · 未发布 · 未 bump 版本号）

**背景**：§06 双主题验收比对设计稿还剩两块缺口——④ 报表页 BASDAI 走势卡缺设计稿要求的「稳定期」状态胶囊（当时只有 ≥4.0 的高危胶囊），⑤ 知识库条目的类别标签渲染成了卡片内左上角的胶囊，而设计稿要的是**行右侧的软底小徽章**。维护者裁决（m05521）两项都做。**复核后推翻了此前「这两块要先解除 `domain/`+`data/` 禁改」的判断**：所需数据（`KbEntry.category`、`BasdaiRecord.total`）与阈值常量（`ClinicalThresholds.BASDAI_HIGH` / `basdaiHigh`）**在现有模型里全都已经存在**，两块都只改 `ui/` 层。

| 项 | 设计稿 §06 要求 | 落地 | 证据 |
| --- | --- | --- | --- |
| ④「稳定期」胶囊 | 报表 BASDAI 走势卡标题行右侧一个 `st st-ok` 胶囊（`ok-soft` 底 + `ok-on` 字 + 前置圆点） | `SmallTrendChart` 新增末位可选形参 `trailing: (@Composable () -> Unit)? = null`，在标题行 `Row(…, verticalAlignment = Alignment.Bottom)` 的 `if (lastLabel != null)` 之后 `trailing?.invoke()`；`MiniSeries` 加 `badge: String? = null`（存**文案**不存资源 id），`MiniSeriesCell` 传 `trailing = { StatusChip(text = s.badge, tone = StatusTone.Success) }` | `ui/components/SmallTrendChart.kt:72`（形参）、`:130`（调用）；`ui/report/ReportScreen.kt` 的 `MiniSeries` / `MiniSeriesCell` |
| ④ 判据 | 走势给出「当前区间」结论 | `val basdaiStable = t.basdai.lastOrNull()?.let { !ClinicalThresholds.basdaiHigh(it.total) } == true` ⇒ 取**最近一次** BASDAI 与 `BASDAI_HIGH (4.0)` 比较；同时把 BASDAI 高危胶囊原来的裸字面量 `total >= 4.0` 收敛为 `ClinicalThresholds.basdaiHigh(...)`，两处同源 | 新增串 `report_basdai_stable`（`稳定期` / `Stable`），**插在 `report_basdai_section` 与 `report_basdai_trend` 之间**，中英同名同序 |
| ④ 为何不复用既有串 | —— | ⚠️ `stage_stable`（`缓解期` / `Remission`）是 profile 的**病情分期**字段，与「BASDAI 走势当前区间」不是同一概念；`dom_thr_adherence_good`（`达标`）是**用药依从率 ≥90%** 的判定 ⇒ 两者都不可复用，必须新增 | 全仓此前无「稳定期」串 |
| ⑤ 类别徽章位置 | 条目**行右侧**的软底小徽章（`.kb` flex 行 + `.tier` 尾部 `flex:none`） | `KnowledgeScreen` 新增 `@Composable private fun CategoryBadge(category: String)`；`KbListCard` 把类别胶囊**从 `FlowRow` 移出**，改为标题行 `Row(verticalAlignment = Alignment.CenterVertically)`：标题 `Text(…, Modifier.weight(1f))` + 徽章非权重排在其后 | `ui/knowledge/KnowledgeScreen.kt` 的 `CategoryBadge` 与 `KbListCard` |
| ⑤ 徽章形态 | `.tier{font-size:10px; font-weight:800; padding:3px 8px; border-radius:6px}` 三色（指南 brand-soft / 相互作用 warn-soft / 应急 bad-soft） | `Box(clip(shapes.extraSmall).background(tone.colors().first).padding(horizontal = Spacing.sm, vertical = Spacing.xxs))` + `labelSmall.copy(fontWeight = FontWeight.Bold)`；颜色一律走 `StatusTone.colors()`（`Tone.kt` KDoc 明令「禁止各屏幕自己写 `when (tone)`」）。**字号取 12sp 而非设计稿 10px**（`Type.kt` 12sp 是硬下限）；**刻意不复用 `StatusChip`**（它是 `CircleShape` + 28dp 下限的胶囊，挂标题行右侧会比标题还重、并顶起行高） | 设计稿三色与项目 `successContainerLight`/`onSuccessContainerLight` 等**逐字节同值** ⇒ 零新增颜色令牌 |
| ⑤ 保留项 | 设计稿要加类别徽章，不是替换证据等级 | 条目底部 `"${tierShortLabel(entry.sourceTier)} · ${entry.sourceName}"` 证据等级行**原样保留**；`FlowRow` 现只剩三枚状态胶囊（高风险 / 有备注 / 已过复核日） | —— |
| 附带还掉一处基线豁免 | —— | `categoryLabel` 原来 6 支 `when` 有 3 支挤在同一行（超 140 字符，是 `baseline.xml` 的一条 `MaxLineLength`），本次重排为**每支一行** ⇒ 该旧条目因文本形态改变而失配，且新行都远短于 140 ⇒ **不会被重新上报** | —— |

**回归**：新增 `app/src/test/java/com/ashkb/app/ui/Ui2ConclusionBadgesTest.kt`（6 条静态源码断言，沿用 `HealthHubVitalsPanelTest.kt` 的 `readSource` 上溯 `settings.gradle.kts` 写法）：① 标题行保留结论槽且 `trailing?.invoke()` 落在标题行内、权重标题列在其**之前**；② 「稳定期」只在 `!basdaiHigh(it.total)` 时挂上；③ 高危胶囊判据已收敛到 `basdaiHigh` 且**裸字面量 `total >= 4.0` 不得回潮**；④ 类别徽章在标题行右侧、标题 index < 徽章 index，且 `FlowRow` 内不得再有 `categoryLabel(entry.category)`；⑤ 徽章走 `shapes.extraSmall` + `labelSmall`+Bold + `categoryTone(category).colors()`，**徽章实现内不得出现 `StatusChip(`**；⑥ 证据等级行原样保留。

> ⚠️ **负向对照已做两轮（都是「能编译的违规形状」，即 `:799` 教训的正解）**：把 `CategoryBadge(entry.category)` 换成 `CategoryBadge("")` ⇒ 6 条里**正好 1 条 FAIL**、正是「行右侧徽章」那条；把 `trailing?.invoke()` 注释掉 ⇒ **正好 1 条 FAIL**、正是「trailing 必须真的渲染」那条。两轮其余 5 条仍 pass ⇒ 守卫钉住目标形状且无过宽误报，标记随后已核为零命中。

**detekt 基线记账（重要：这是「同步既存条目签名」，不是「新增豁免」）**：首轮门禁 `E:\ASHKB\ui2-45-gate1.log` 在 detekt 失败（BUILD FAILED in 21s）——`SmallTrendChart.kt:60:5` 报 `LongMethod (131 > 80)` 与 `CyclomaticComplexMethod (complexity 17 > 15)`。**这两条本来就是 `config/detekt/baseline.xml:31` / `:80` 的既存豁免**，只因加了 `trailing` 形参使**签名漂移**而失配、于是老问题重新上报（`trailing?.invoke()` 让复杂度 16→17）。按 `release-tooling/release-bodies/v1.2.7.md:86-92` 的既有先例（`KbDetailDialog` 加 `today: String` 后同步更新基线签名字串、**未新增任何豁免条目**），本次只把那两条 ID 的**签名字符串同步**加上 `trailing: (@Composable () -> Unit)? = null,`。对照改动前的备份 `E:\ASHKB\_baseline-before.xml`：**diff 恰为这 2 行**，基线 316 → 316 行、42502 → 42596 B、**零新增条目**（核对通过后该临时备份已删除）。同时把 `trailing` 的文档从「形参内嵌注释」改为规范 `@param`（KDoc 内嵌注释会**逐字进入基线 ID**，把文档写进基线不可接受）。

**门禁**：`E:\ASHKB\ui2-45-gate2.log` → **BUILD SUCCESSFUL in 3m 17s**（42 tasks: 15 executed, 27 up-to-date）。单测 **993 条 / 116 文件全绿**（`failures=0 errors=0 skipped=0`；987 → 993 的增量就是新增的 6 条）；detekt **0**；lint **0 error**（184 = 176 Warning + 8 Information）；`verifySpecSync` 通过。

**仍未做**：这两块的**真机观感**需维护者本人过目（设备侧无线调试未开，本轮未装机）；**未推送、未发版**；版本号仍 `versionCode 121 / versionName "1.2.9"`。release APK 已随本批重建：`app/build/outputs/apk/release/app-release.apk` **5,213,288 B @ 2026-10-18 22:17:53**，SHA-256 `4F0FC93B890F830FC93624D985762738BFCF531E5FB6E7B753634DC40CFFD8F8`（日志 `E:\ASHKB\ui2-45-apk1.log`，4m 8s）。

---

### 健康 Hub「今日体征」面板 + 紧急卡 danger-soft 瓦片（2026-10-18，UI 2.0 §06 ③ 收尾 · 未发布 · 未 bump 版本号）

**背景**：§06 双主题验收比对设计稿时，健康 Hub（③）还差两块——首屏没有「今日体征」面板，三个入口瓦片里**紧急卡没做 danger-soft**。维护者裁决（m05132）只做这两项、**不碰 `domain/` 与 `data/`**，其余缺口（报表「稳定期」胶囊、知识库信源等级徽章）暂缓。

| 项 | 设计稿 §06 ③ 要求 | 落地 | 证据 |
| --- | --- | --- | --- |
| 「今日体征」面板 | Hub 首屏新增四格（血压 / 心率 / 体温 / 体重），不点进二级页也能看到核心数值 | `ui/AppShell.kt` 的 `HealthHub` 在标题栏 item 之后插入 `item { VitalsPanel(…) }`；文件末新增 `@Composable private fun VitalsPanel(vitals: Vitals?, weight: WeightLog?, onOpen: () -> Unit)`，复用既有 `SectionCard` + `StatTile`（零新组件、零新令牌），**两列 × 两行**、格子顺序照设计稿 `grid-template-columns:1fr 1fr`（血压 / 心率 → 体温 / 体重） | `AppShell.kt:539-546`（调用点）、`:599` 起（`VitalsPanel`） |
| 四格判色 | 与体征二级页同一口径 | 抽成三个纯函数 `temperatureTone` / `bloodPressureTone` / `heartRateTone`，**逐支照抄** `WellnessScreen.VitalsHero`，全部引用 `domain/ClinicalThresholds` 具名常量（`FEVER_ALERT 38.5` / `FEVER_LOW 37.3` / `BP_HIGH_SYS 140` / `BP_HIGH_DIA 90` / `BP_LOW_SYS 90` / `HR_LOW 60` / `HR_HIGH 100`）⇒ UI 层无魔数；**未记录给 Neutral**（不染警示色） | 抽出纯函数的理由：三组 `when` 内联会让 `CyclomaticComplexMethod` 超阈值 15，与批次 C `AshkbTextField`（19>15）同一失败模式 |
| 未记录态 | —— | 没记的格显示「未记录」而**不隐藏**：面板的价值是让用户看出「哪项今天还没量」，留白反而看不出缺口；四格取数统一 `?: notRecorded` | 复用 `common_not_recorded` |
| 浮点渲染 | —— | `String.format(Locale.US, "%.1f", …)`（`FormatLocaleGuardTest` 只拦 `"…".format(` 隐式 locale，显式 Locale.US 才保证法语等区域不出现逗号小数点）；单位沿用项目既有硬编码惯例 `"℃"` / `"kg"`（同 `WellnessVitalsSections.kt` 的 `WeightCard`）；血压 `"$sys/$dia"` | —— |
| 紧急卡 danger-soft | 紧急卡用 danger-soft 瓦片提示其特殊地位 | `HealthHub` 的紧急卡 `NavRow` 加 `tone = StatusTone.Danger` ⇒ 走 `Tone.kt:23` 的 `dangerContainer to onDangerContainer`，**零新令牌**（`NavRow` 的 `tone` 参数本就是为这类「入口本身有语义」的场合而加） | `AppShell.kt:574` |
| 另两个入口 | —— | 营养与骨健康 / 复诊管理**保持默认 primaryContainer 配色**——语义色只留给紧急卡，否则「特殊地位」不成立（已加**反向断言**钉住） | —— |

**零新增字符串资源**：四格标题与「记录 / 编辑」按钮全部复用既有串（`vitals_today_title` / `vitals_temperature_short` / `vitals_bp` / `vitals_heart_rate` / `vitals_today_weight` / `vitals_bpm_unit` / `common_not_recorded` / `common_edit` / `common_record`）⇒ `EnglishStringsParityTest` / `SeedStringsParityTest` 天然不受影响；也未改任何 XML ⇒ `WindowBackgroundParityTest` / `MigrationTableParityTest` 不受影响。

**回归**：新增 `app/src/test/java/com/ashkb/app/ui/HealthHubVitalsPanelTest.kt`（7 条静态源码断言，`readSource` 上溯 `settings.gradle.kts` 的写法抄自 `ui/me/MedRouteFrequencyGuardTest.kt:102-111`）：① `HealthHub` 里真的调用了 `VitalsPanel` 且标题用 `vitals_today_title`；② 四格标题资源都在；③ 四格取数都有 `?: notRecorded` 回退；④ 判色引用全部 7 个 `ClinicalThresholds` 具名常量且含 `StatusTone.Neutral`；⑤ 紧急卡 `NavRow` 含 `tone = StatusTone.Danger`；⑥ **反向断言**另两个入口不含 `tone =`；⑦ 体温/体重走 `String.format(Locale.US, "%.1f", it)`。

> ⚠️ **负向对照已做（这次做对了，正是上一节教训的正解）**：按 `:799` 记下的教训——静态守卫不能用「插入重复声明」做负向对照（Kotlin 编译会先拦），要造**能编译的违规形状**。做法是临时删掉紧急卡那行 `tone = StatusTone.Danger`（可编译），过滤跑 `--tests HealthHubVitalsPanelTest` ⇒ **7 条里正好 1 条 FAIL、就是「紧急卡是 danger-soft 瓦片」那条**（结果文件 tests=7 failures=1 errors=0），其余 6 条仍 pass ⇒ 守卫确实钉住了目标形状、且没有过宽误报。随后恢复该行（`NEGATIVE-CONTROL-TEMP` 标记已核为零命中）。

**门禁**：`E:\ASHKB\ui2-hub-gate3.log` → **BUILD SUCCESSFUL in 1m 56s**（42 tasks: 16 executed）。单测 **987 条 / 115 文件全绿**（`failures=0 errors=0 skipped=0`；980 → 987 的增量就是新增的 7 条）；detekt **0**；lint **0 error**（184 = 176 Warning + 8 Information）；`verifySpecSync` 通过。（首次落地后未加守卫那轮为 `E:\ASHKB\ui2-hub-gate1.log`：3m 46s，单测 980 / 114；加守卫后改布局前为 `E:\ASHKB\ui2-hub-gate2.log`：1m 43s，单测 987 / 115。）

> ⚠️ 同上节：判断门禁结果看 `lint-results-debug.xml`，不要看 `lint-results-debug.html` 的 mtime（该 HTML 本轮仍 UP-TO-DATE 未重写）。

**仍未做**：这两个缺口的**真机观感**需维护者本人过目（设备侧链路断，本轮未装机）；**未推送、未发版**；版本号仍 `versionCode 121 / versionName "1.2.9"`。release APK 当时为 **5,212,848 B @ 2026-10-18 17:50:49**、SHA-256 `32A844FA018BA4713A58F525A7C75E0E99DADD0BD123404FC765CEF93DE980DF`（`E:\ASHKB\ui2-hub-apk1.log`，1m 47s）；**其后 §06 ④⑤ 那批又重建过一次，当前盘上 APK 以 `:829` 的 5,213,288 B / `4F0FC93B…` 为准**。

---

### 裁决项 8 结项：审查报告 §九「无法从代码判定的事项」七条答复（2026-10-18）

**背景**：审查报告原件 `C:\Users\weant\Documents\Qoder\2026-09-28\a6159f90\ASHKB-代码审查报告.md:248-256`（维护者 m04098 提供），其 §九 列出 7 条「仅凭代码无法判定」的事项。此前文档里一直记「报告正文只有『见对话正文』，需要原件」；**原件已到手，七条全部给出取证结论，裁决项 8 据此销项。**

| # | 报告原文（§九） | 取证结论 | 证据 / 方法 |
| --- | --- | --- | --- |
| 1 | 目标设备（Xiaomi/HyperOS）上 MIUI appops 10014/10020/10021 的**实际**默认值与拦截时机；对齐唤醒/Doze 顺延策略；force-stop 后闹钟是否被清除 | `MIUIOP(10020)=allow`、`MIUIOP(10021)=allow`；**10014 在该机型上不存在**；应用已在电池优化白名单内；闹钟全部为 `RTC_WAKEUP`；**force-stop 后闹钟未被清除**（HyperOS 只杀进程） | 真机 `appops get com.ashkb.app` / `dumpsys deviceidle whitelist`（含 `user,com.ashkb.app,10490`）/ `dumpsys alarm` 过滤本应用 |
| 2 | 出厂 APK 是否真用正式 keystore 构建（CI 不验签，无从证明） | **CI 产物确为 debug 签名**：`.github/workflows/ci.yml:14-15` 显式设 `ASHKB_ALLOW_DEBUG_SIGNING=1`，且只打印证书不严格比对；本机 release 用 `ashkb-release.jks`，SHA-256 `38ca80a61760208e1f0c9d81c2caf5c7c90da0e3bd759150ccdf641ec9012d7d`（DN `CN=ASHKB, OU=Personal, O=weante, L=Shenzhen, ST=Guangdong, C=CN`）⇒ 已发布的正式版资产须以本地 `Get-FileHash` 与 `apksigner verify --print-certs` 为准，不能信 CI | 读 `.github/workflows/ci.yml`；`keytool`/`apksigner` 查本机 keystore |
| 3 | Android 目标 ROM 上 `HttpURLConnection` 跨主机重定向是否转发 `Authorization`（S-8 因此标记为待验证） | **跨主机重定向不转发 `Authorization`**：本机双 loopback 端口实验（8091 → 302 → 8092 回显请求头）证明 `HttpURLConnection` 默认 follow 重定向但**丢弃** `Authorization`；且 `WebDavClient.kt:68-83` 从未调用 `setInstanceFollowRedirects` ⇒ S-8 的「重定向后凭据丢失」成立（**同主机**重定向不受影响） | 宿主双端口 HTTP 回显实验（可复用；Android 侧 dex 因设备掉线未补跑，见下方未完成项） |
| 4 | Keystore 密钥是否硬件背书 / 是否可证明（无 attestation） | **无 attestation、无 StrongBox 请求**：`KeystoreCipher.kt` 只 `setBlockModes(GCM)` / `setKeySize(256)` / `setRandomizedEncryptionRequired`；而设备 `pm list features` 同时具备 `hardware_keystore=300` 与 `strongbox_keystore=300` ⇒ **硬件能力具备，但代码不可证明**（要证明须加 `setIsStrongBoxBacked(true)` + attestation 链校验） | 读 `KeystoreCipher.kt`；真机 `pm list features` |
| 5 | 120k 次 PBKDF2 在目标 SoC 上的真实耗时（影响是否敢继续提高迭代数） | **实测 136 ms**（SM8750 真机，120k 迭代）；200k = 226 ms、600k = 687 ms；宿主 x86 为 46 ms ⇒ **迭代数有充足余量可提高**，远未逼近 `BackupRepository.kt:193` 的 `withTimeout(120_000)` | 一次性 Java 基准 dex：`javac --release 17` → `d8.bat --lib <android.jar> --min-api 31` → push → `dalvikvm -cp /data/local/tmp/x/classes.dex <Main>`（⚠️ 用 `dalvikvm`，`app_process` 会崩） |
| 6 | `webdav_config` 历史明文凭据的迁移是否曾对真实用户跑过（缺文件） | **2026-11-21 更新：迁移代码已有 JVM 覆盖，不再零测试**——`app/src/test/java/com/ashkb/app/data/repo/BackupWebdavConfigMigrationTest.kt` 7 条（https 迁移并删旧键、落盘是密文 / http、ftp、畸形 scheme 一律丢弃 / 仅残留部分键也清理 / 已加密往返与覆盖 / 坏密文读空不抛 / 保存 http 被 HTTPS 白名单拦下）。为能在 JVM 上跑，`BackupRepository` 构造器注入 `encryptCredential` / `decryptCredential`（默认 `KeystoreCipher`，生产调用点不传参、行为不变）。**仍缺**：真实用户 `webdav_config` 历史键的真机取证（需 debug 包 + `run-as` 或 root） | 读 `BackupRepository.kt:82-101`；跑 `BackupWebdavConfigMigrationTest`；真机 `run-as` 不可用（release） |
| 7 | 是否存在应用锁 / 生物解锁（代码中未找到） | **不存在**：全仓 grep `BiometricPrompt` / `KeyguardManager` / `setUserAuthenticationRequired` **零命中**；`SecureWindow.kt` 只用 `FLAG_SECURE` 禁截屏，**那是防泄露不是身份认证** ⇒ 报告判定成立 | 全仓 grep |

**未完成的两条尾巴**（设备侧链路断，非代码问题）：

1. **第 3 条的 Android 侧复核**：宿主实验已证明 `HttpURLConnection` 语义，但「目标 ROM 上是否同样」需在真机跑同一实验；dex 已备好 `E:\ASHKB\.tmp-soC\dex3\classes.dex`，**设备回来后补跑**。
2. **第 6 条的真机 prefs 取证**：release 包不可调试、设备亦掉线；须用 debug 包 + `run-as` 或 root 才能读到 `webdav_config` 历史键，**设备回来后补跑**。

> 上述 7 条中，1 / 4 / 5 是**真机实测**，2 / 3 / 6 / 7 是**代码 + 宿主实验**。第 3、6 条的真机侧补跑不改变结论方向（宿主实验与代码已足够定性），只影响「目标 ROM 是否与宿主一致」的强度。

---

### v1.2.10 发布记录（2026-10-19 · 已发布为 GitHub Latest）

**一次把六批积压改动合并发版**：审查第二/三批 + 裁决项 3、6、7 + §6.7、按需用药每天一次、UI 2.0 批次 B–E、§06 三块收尾（③ 体征面板 + danger-soft 瓦片、④ 稳定期胶囊、⑤ 类别徽章）、真机启动崩溃修复。**上线理由：线上 v1.2.9 带着那个间歇启动崩溃。**

| 项 | 事实 |
| --- | --- |
| 发布提交 | `45b0435c617cd946a8eb1cb7e64ec129ee04ba41`「v1.2.10: 合并发布积压的七批改动（含真机启动崩溃修复）」——**106 files / +7097 / −2044**；`f68350b..45b0435` 已推 `origin/main` |
| 版本 | `app/build.gradle.kts` `versionCode 122` / `versionName "1.2.10"`；`ASHKB_DB_VERSION` 仍 **19**（无库结构变更，可覆盖安装） |
| 门禁 | `E:\ASHKB\v1210-release-gate1.log` → **BUILD SUCCESSFUL in 2m 54s**；单测 **116 文件 / 993 条**（failures=0 errors=0 skipped=0）；detekt **0**；lint **184 = 0 Error** + 176 Warning + 8 Information；`verifySpecSync` 通过 |
| APK | `ashkb-1.2.10-release.apk` **5,213,292 B**；`aapt dump badging` = versionCode 122 / versionName 1.2.10；`apksigner verify --print-certs` = `CN=ASHKB, OU=Personal, O=weante, L=Shenzhen, ST=Guangdong, C=CN`，证书 SHA-256 `38ca80a6…d7d`（未回退 debug 签名）；`Get-FileHash -Algorithm SHA256` = `109909E04EE16320B7976E1AFC19D840FD10CD9BD040BDC54B2C18E8F1170186`，仓库根副本与 `app/build/outputs/apk/release/app-release.apk` **逐字节一致** |
| GitHub Release | release id **`416558911`**，**Latest**，非预发布、非 draft；`target_commitish` = `45b0435`；唯一资产 `ashkb-1.2.10-release.apk`（5,213,292 B，sha256 `109909e0…0186`，`state=uploaded`） |
| 标签 | 附注标签 `v1.2.10`（tag 对象 `0649fb2`）→ `45b0435`；远端 `refs/tags/v1.2.10` = `0649fb2`、`refs/tags/v1.2.10^{}` = `45b0435`（已核对，与 v1.2.8/v1.2.9 记账形态一致） |
| Release notes | `E:\ASHKB\release-tooling\release-bodies\v1.2.10.md`（本版正文，五节 + 测试 + 已知范围说明） |

⚠️ **本次踩到并修好的一个坑**：`gh release create --target <sha>` 建的是**轻量标签**（远端 `refs/tags/v1.2.10` 直接指向 commit），而历史版本全是**附注标签**（远端多一条 `^{}`）。已本地 `git tag -a v1.2.10 -m "…" 45b0435` 补建并 `push --force origin refs/tags/v1.2.10` 覆盖。**下次发版：先本地 `git tag -a`、`git push origin <tag>`，再 `gh release create --verify-tag` 或直接不带 `--target`。**

⚠️ **网络**：直连 `github.com` 超时（20s），但 `api.github.com` 直连 200；推送与 Release 全程走系统代理 `http://127.0.0.1:7897` + `--http1.1`。一次 `ls-remote` 报 `TLS connect error: unexpected eof while reading`，**重试即成功** ⇒ 代理链路偶发，失败先重试再判定。

**本版仍未做**（与上一节「UI 2.0 §06 ④⑤ 收尾」的记载一致）：§06 六帧的**真机观感**待维护者本人过目（设备侧无线调试未开）；裁决项 5（`domain/ClinicalThresholds.kt` 在子代理禁改清单）与审查报告 §十 三条澄清仍挂账。

---

### v1.2.10 发布后真机验收 + 一处回归的修复（2026-10-21）

**真机环境**：Xiaomi 2410DPN6CC（haotian，Android 16，1440×3200 / density 600），无线调试经 `adb pair`（配对码 945418）连到 `192.168.68.64`；`adb install -r ashkb-1.2.10-release.apk` 覆盖安装 ⇒ `versionCode=122 / versionName=1.2.10`，**数据保留**（印证无库结构变更）。截图留档 `E:\ASHKB\ui2-shots\ui20\v1210\{light,dark}-*.png` + 同名 `.xml`。

**① 崩溃修复的 30 轮屏关冷启动复验（`E:\ASHKB\npe-verify1.log`）**：每轮 `am force-stop` → 关屏 → 冷启动 → 唤醒 → 查 `logcat -d -b crash`。结果 **FATAL EXCEPTION 0 条、crash buffer 全空**；events buffer 反复出现 `am_proc_start … com.ashkb.app/com.ashkb.app.MainActivity` ⇒ 冷启动路径真实执行过。

> ⚠️ **该轮复验有一项无效，须如实记下**：循环期间设备处于**锁屏 + AOD**（`dumpsys trust` → `deviceLocked=1`；`dumpsys window` → `isKeyguardShowing=true`），每轮 `uiautomator dump` 抓到的都是锁屏界面（包名全是 `com.android.systemui` / `com.miui.aod`）⇒ **`mask=False` 不能作为「首页没浮出遮罩」的证据**。MIUI 密码锁无法用 adb 绕过（`locksettings set-disabled true` 回显成功但 `get-disabled` 仍 false；`keyevent 82` 只拉通知栏；`pkill systemui` 无权限），**只能让用户手动解锁**。故「遮罩项」仍待解锁亮屏下重跑。

> ✅ **遮罩项已于 2026-10-24 在解锁亮屏下重跑通过（`E:\ASHKB\npe-mask-verify2.log`）**：维护者解锁后，改用**不碰电源键**的方式制造复现条件——每轮 `am force-stop` → `dumpsys deviceidle force-idle`（强制进 deep idle，等价于屏幕关闭/Doze 的进程压力）→ 冷启动 → `dumpsys deviceidle unforce`，**全程不发 `input keyevent 26`**，因此设备不再上锁。30 轮结果：**validDumps=30 / invalidDumps=0 / maskYes=0 / maskNo=30 / lockedRounds=0 / crashBufferLines=0 / fatalCount=0**，每轮 `uiautomator dump` 的包名都是 `com.ashkb.app`（真实抓到首页，不是锁屏）。⇒ **「上次异常」遮罩 30 轮零复现，崩溃修复的真机验证完成**。
>
> ⚠️ **上一轮失败的根因是我的方法错了，不是设备的问题**：我拿 `input keyevent 26`（电源键）关屏，这在有密码的设备上**必然重新上锁**，之后任何 `swipe`/`keyevent 82` 都无法真正解锁（`keyevent 82` 只会拉下通知栏）。`deviceLocked=0` 偶尔出现只是设备恰好处于未锁定窗口的巧合。**教训：在带密码锁的设备上做「屏幕关闭态」复验，应该用 `dumpsys deviceidle force-idle` 而不是电源键**；这样既不锁屏、又能压出 Doze 下的冷启动条件。

**② §06 双主题真机观感（结论：③⑤ 通过，④ 有回归）**：

| 帧 | 结论 | 证据 |
| --- | --- | --- |
| ③ 健康 Hub「今日体征」面板 | ✅ 通过 | 两列两行、顺序 血压/心率 → 体温/今日体重，四项全「未记录」且**不隐藏**；紧急卡瓦片 **danger-soft**（浅色粉底 + 深红 `*`），另两个入口仍 primaryContainer 蓝底 |
| ⑤ 知识库类别徽章 | ✅ 通过 | 「教育」徽章在**标题行右侧**、软底小圆角；长标题正常两行；底部 `S2 期刊开放获取全文 · Agca R et al. Heart 2021` 证据等级行**原样保留** |
| 深色页面底 | ✅ 通过 | 四帧页面底均匀深色、**无白边** ⇒ 批次 A 的 `windowBackground` 修复在 v1.2.10 上仍有效 |
| ④ 报表「稳定期」胶囊 | ❌ **回归** | 趋势页 BASDAI 卡标题被截断成「BASDAI 总…」、末值 `1` 紧贴胶囊（`light-03b-report-trend.png` / `dark-03-report.png` 双主题同形） |

**③ 回归的修复（已落地并过门禁）**：把胶囊从「两列小多图的单格（约 170dp）」挪到**概览页全宽 `SectionCard` 的 `action` 槽**，`SmallTrendChart` 删除 `trailing` 形参、`MiniSeries` 删除 `badge` 字段、`MiniSeriesCell` 删除传参；判据与颜色不变。`config/detekt/baseline.xml` 的 `:31`/`:80` 两条既存豁免同步去掉 `trailing` 片段，恢复到 42502 B / 316 行 / 309 条 `<ID>` 原样（`git diff --numstat` = `2 2`，零净增）。守卫 `Ui2ConclusionBadgesTest` 改写为 6 条（含 3 条**反向断言**钉住 `trailing` / `badge` / 传参不得回潮），两轮负向对照各只 1 条 FAIL 且正是目标断言。

**门禁**：`E:\ASHKB\ui2-fix-basdai-gate1.log` → **BUILD SUCCESSFUL in 3m 18s**；单测 **993 / 116** 全绿；detekt **0**；lint **184 = 0 Error**；`verifySpecSync` 通过。APK 重建 **5,213,292 B @ 2026-10-21 23:37:17**，sha256 `9C03C5184B8E540ABB98B66A3408D29D91730583DAC613B1FA7D9E28AE61FF89`。

> ⚠️ **教训（写进文档）**：**静态断言只能证明「槽位存在、顺序正确」，证明不了「放得下」**。§06 ④ 的初版 6 条断言全绿，真机上标题却已截断 —— 结论类徽章应挂在**宽卡标题行**，不要塞进两列网格的迷你格。

**④ 修复后的真机复验（2026-10-21，通过）**：`adb install -r` ⇒ `versionCode=122 / versionName=1.2.10`，数据保留。**深色**趋势页标题完整「BASDAI 总分走势」、末值 `1` 独立右置、窄格无胶囊（`fix-light-03b-report-trend.png`）；**深色/浅色**概览页 BASDAI 宽卡标题行右侧分别是**深绿底 / 浅绿底 `● 稳定期`** 胶囊，标题「疾病活动度（BASDAI）」完整（`fix-dark-03-report-overview2.png` / `fix-light-03-report-overview.png`）。两主题 `uiautomator dump` 均把「疾病活动度（BASDAI）」与「稳定期」解析为**两个独立节点** ⇒ 胶囊确在宽卡标题行。设备已还原（`uimode night no` / `auto_time_zone 1` / `Asia/Hong_Kong`）。

**发布决定（维护者裁决 m14246）**：**就地重做 v1.2.10** —— 不 bump 版本号，重建 APK 覆盖 GitHub Release 资产与附注标签。理由：这是 v1.2.10 自身带出去的 UI 回归，发布历史保持单条更干净。

**仍未做**：~~`dark-05-me.png` 是 0 字节损坏文件需重拍~~（**2026-10-24 已重拍，246,280 B，深色「我的」页正常**）；~~「上次异常」遮罩项需解锁亮屏重跑~~（**2026-10-24 已通过，30 轮零复现，见上**）；~~裁决项 8 第 3、6 条的真机侧尾巴~~（**2026-10-22 已补完**，见下一节）；裁决项 5；审查报告 §十 三条澄清。**修复已推送，并按维护者裁决就地重做 v1.2.10（覆盖 Release 资产与标签，版本号不变），详见下一节。**

---

### v1.2.10 就地重做（2026-10-21 · 版本号不变，覆盖 Release 资产与标签）

**维护者裁决（m14246）**：**就地重做 v1.2.10**，不 bump 版本号——这是 v1.2.10 自身带出去的 UI 回归，发布历史保持单条更干净；并且**先真机验证再发**。

| 项 | 事实 |
| --- | --- |
| 修复提交 | `0c33bf43810b111f36c6bcc2b417e3233e0ada52`「v1.2.10 修正：BASDAI「稳定期」胶囊改挂全宽卡（修发布后真机发现的标题截断）」——**6 files / +132 / −54**；`5c1e4cd..0c33bf4` 已推 `origin/main` |
| 版本 | **不变**：`versionCode 122` / `versionName "1.2.10"`；`ASHKB_DB_VERSION` 仍 **19** |
| 门禁 | `E:\ASHKB\ui2-fix-basdai-gate1.log` → **BUILD SUCCESSFUL in 3m 18s**；单测 **993 / 116** 全绿；detekt **0**；lint **184 = 0 Error** + 176 Warning + 8 Information；`verifySpecSync` 通过 |
| 新 APK | `ashkb-1.2.10-release.apk` **5,213,292 B @ 2026-10-21 23:37:17**，sha256 `9C03C5184B8E540ABB98B66A3408D29D91730583DAC613B1FA7D9E28AE61FF89`；正式证书 `38ca80a6…d7d`（未回退 debug 签名）；仓库根副本与 build 产物逐字节一致 |
| Release 资产 | `gh release upload v1.2.10 --clobber` ⇒ `state=uploaded`、`digest=sha256:9c03c518…ff89`、size 5,213,292（旧 `109909e0…0186` 已被替换） |
| 标签 | 附注标签重建：tag 对象 **`acaedcf`** → `0c33bf4`（`+ 0649fb2...acaedcf (forced update)`）；远端 `refs/tags/v1.2.10` = `acaedcf`、`refs/tags/v1.2.10^{}` = `0c33bf4`（已 `ls-remote` 核对） |
| Release 元数据 | `target_commitish` 由 `45b0435` 改为 `0c33bf4`（`gh api -X PATCH`）；id `416558911`、**Latest**、非 draft / 非 prerelease 不变 |
| Release notes | `E:\ASHKB\release-tooling\release-bodies\v1.2.10.md`（185 行 / 11,141 B），新增「本资产于 2026-10-21 就地重做过一次」提示与「就地重做记账」表；已 `gh release edit --notes-file` 同步，远端 body 6,651 字符 / 186 行 |
| 真机复验 | **深色**：趋势页标题完整「BASDAI 总分走势」、末值 `1` 独立右置、窄格无胶囊；概览页 BASDAI 宽卡标题行右侧**深绿底 `● 稳定期`**。**浅色**：同位置**浅绿底 `● 稳定期`**、标题「疾病活动度（BASDAI）」完整。两主题 `uiautomator dump` 把标题与胶囊解析为**两个独立节点** ⇒ 胶囊确在宽卡标题行。截图 `E:\ASHKB\ui2-shots\ui20\v1210\fix-*.png` |

**设备侧还原**：`cmd uimode night no`、`settings put global auto_time_zone 1`、时区 `Asia/Hong_Kong`（`service call alarm 3 s16` 修回）。

### 裁决项 8 第 3、6 条：Android 侧真机取证补完（2026-10-22）

设备（Xiaomi 2410DPN6CC / haotian，Android 16）在 v1.2.10 装机状态下补跑了两条尾巴。

| 条目 | 结论 | 证据 |
| --- | --- | --- |
| 第 3 条 跨主机重定向不转发 Authorization | **DROPPED 确认（Android 真机实测，非仅本机 JVM）** | `E:\ASHKB\.tmp-soC\dex3\classes.dex`（5,528 B，`RedirectLab`）push 到 `/data/local/tmp/rdlab/` 后 `dalvikvm -cp … RedirectLab` 运行：A(8091) 回 302 → B(8092)。**B 实际收到的头**只有 `GET /target HTTP/1.1` / `User-Agent: ASHKB-RedirectLab/1.0` / `Host: localhost:8092` / `Connection: Keep-Alive` / `Accept-Encoding: gzip` —— **无 Authorization**。`final code = 200`、`final url = http://localhost:8092/target`、`auto-follow = true` ⇒ 跟随成立、凭据被丢弃。这坐实了 `WebDavClient.kt:68-83` 从未设 `setInstanceFollowRedirects` 的风险面：跨主机 302 时凭据不会外泄，但请求会静默打到新地址。 |
| 第 6 条 明文凭据迁移（prefs）取证 | **无法取证，与审查报告「缺文件」判定一致** | `dumpsys package com.ashkb.app` ⇒ `flags=0x0`、**无 `DEBUGGABLE`**、`versionCode=122 versionName=1.2.10`；`run-as com.ashkb.app` ⇒ `run-as: package not debuggable`；`ls /data/data/com.ashkb.app/shared_prefs/` ⇒ `Permission denied`；`id` ⇒ `uid=2000(shell)` **无 root**。⇒ release 包 prefs 在无 root 设备上不可读，**该条只能靠代码审读 + 单测，不能靠真机取证**。既有结论不变：`BackupRepository.kt:62-81` 的旧键（url/user/pass）→ 仅 https 迁移 → 删旧键逻辑存在，但**零测试覆盖**。 |

**复现方法（可复用）**：`javac --release 17` → `d8.bat --lib <android.jar> --min-api 31 --output <已存在目录>` → `adb push` → **`dalvikvm -cp /data/local/tmp/<dir>/classes.dex <Main>`**（`app_process` 会崩）。⚠️ 运行时会先打印一段 `InvocationTargetException / UnsatisfiedLinkError: android.os.SystemProperties.native_get` 的**无害噪声**（okhttp 静态初始化在 dalvikvm 下取不到系统属性），`System.exit(0)` 前的主逻辑照常执行完毕。

⚠️ **重做踩坑**：`gh release create --target` 建轻量标签的老坑之外，这次还发现 `gh release upload --clobber` **只换资产不改 `target_commitish`** —— 必须另外 `gh api -X PATCH .../releases/<id> -f target_commitish=<sha>`，否则 Release 页面仍指向旧提交。下次重做记得三条一起做：`git tag -a` 重建 + `push --force`、`upload --clobber`、`api PATCH target_commitish`。

### 体验与结构整理（2026-10-24 · 未发版 · 未 bump 版本号）

发布后回补的一批「不改变行为」的整理。全部只动 `ui/` 层与资源；`domain/`、`data/`、ViewModel 对外接口零改动。

| 项 | 原状 | 落地 | 证据 |
|---|---|---|---|
| 补剂「部分完成」入口 | 首页与营养页各只有「已服 / 跳过」两键，`AdherenceCalc.PARTIAL` 在 UI 上不可达 | 两处各加「部分」按钮，均写入 `AdherenceCalc.PARTIAL` | `ui/today/TodayScreen.kt` 的 `SupplementCheckInActions`、`ui/wellness/WellnessScreen.kt` 的 `onPartial`；`SupplementPartialEntryTest` 5 条 |
| 回调参数膨胀 | `TodaySupplementRow` 加一个回调就 9 个参数，踩 detekt `LongParameterList` 阈值 8 | 收进 `private data class SupplementCheckInActions`，降为 5 参数 | 首轮门禁 `supp-partial-gate1.log` 报 `LongParameterList`，收拢后 `supp-partial-gate2.log` 绿 |
| 文案来源 | — | 复用既有 `R.string.med_history_status_partial`（部分 / Partial），与药品历史同源 | 本批**零新增字符串** |
| 长列表 `DividerList` | `Column + forEachIndexed` 全量组合；台账展开后可上百行 | 按项目既有先例改「默认截断 + 显式展开」，**未引入 `LazyColumn`** | `ui/backup/BackupScreen.kt` 台账与 DAV 弹层两处 |
| `ReportScreen` | 835 行，根函数收 8 个 `collectAsState` | 各页子 composable 自收 flow，根函数只留 2 个读点 | `ui/report/ReportScreen.kt` |
| `EmergencyScreen` | 772 行，根函数收 6 个 `collectAsState` | 拆成 `EmergencyCallBar` / `EmergencySceneCards` / `EmergencyLockscreenCard` / `EmergencyContactsCard` / `EmergencyProfileCard` / `ProfileKeyValues` / `EmergencyMedsList` / `EmergencyEventsCard` 八个子 composable | `ui/emergency/EmergencyScreen.kt` |
| 基线豁免 | `EmergencyScreen` 的 `LongMethod` / `CyclomaticComplexMethod` 两条既存豁免 | 拆完后已不再需要，**按 v1.2.2 先例删掉**（316 → 314 行，42596 → 42165 B） | `Compare-Object` diff 恰为这 2 行 |
| 孤儿字符串 | 16 条零引用（中英成对） | 全部删除 | lint 由 184 降到 166（`UnusedResources` 随之消失），`EnglishStringsParityTest` 仍绿 |
| 恢复失败文案 | `BackupEngine.kt` 把 `e.message` 原样拼进用户可见串 | 改为固定中文串，原始异常走日志 | `data/backup/BackupEngine.kt` |

**回归与门禁**

- 新增 `app/src/test/java/com/ashkb/app/ui/SupplementPartialEntryTest.kt`（5 条静态断言）。负向对照两轮（把「部分」的 `onClick` 改接 `onCheckIn`）⇒ 每轮**正好 1 条 FAIL**，其余 pass。
- `E:\ASHKB\supp-partial-gate2.log`：2m 15s，单测 117 文件 / 998 条，detekt 0，lint 166 = 0 Error。
- `E:\ASHKB\agroup-gate1.log`：1m 29s，单测 **118 文件 / 1003 条**，detekt 0，lint **167**（159 Warning + 8 Information，**0 Error**），`verifySpecSync` 通过。
- 本批**未发版、未 bump**（仍 `versionCode 122 / versionName "1.2.10"`，`ASHKB_DB_VERSION` 19），**未装机**（设备无线调试未开，`adb devices` 与 `adb mdns services` 均空）。

### R1 + R2：急救卡药名行改换行、清理存量顺延幽灵槽位（2026-10-24 · 未发版 · 未 bump 版本号）

维护者裁决（m15462）：「R1胶囊换行 / R2 同意」。**R2 此前多轮裁决都是「不做」**（清理属删用户数据），本次明确同意后才落地。

| 项 | 原状 | 落地 | 证据 |
|---|---|---|---|
| R1 急救卡药名被压竖排 | 药名与「免疫抑制」胶囊是 `Row` + 药名 `weight(1f)`：胶囊按固有宽先占位，药名只吃剩下的；320dp × 2.0× 字号下药名被压成竖排 | 药名行改 `FlowRow`：放不下就把胶囊折到下一行，药名按固有宽测量 | `ui/emergency/EmergencyScreen.kt:490` 起；代价是药名短时胶囊不再右对齐（急救场景「读得到药名」优先） |
| R2 存量顺延幽灵槽位 | v1.1.1 之前顺延只改 `startDate` 不清行，旧锚点物化的行永久残留 → 被 `AdherenceCalc.doseCompletion` 计为永久漏服、`MissedDoses.unsettled` 天天提示 | 按每条顺延审计行删 `[recordedAt 日期, effectiveDate)` 半开区间内的 `planned_slots` 行 | 纯函数 `domain/PostponeGhostSlots.kt`；DAO `PlannedSlotDao.deleteOfMedInRange` / `MedicationChangeDao.listPostpones`；执行点 `MedicationRepository.purgePostponeGhostSlots()` |
| 一次性闸门 | 无 | `AshkbApplication` 在启动期**物化之前**调用一次，`app_prefs` 的 `ghost_slot_purged_v1` 布尔闸门 | 闸门在**成功返回后**才写：抛异常留给下次启动重试（与 `importKbSeedIfNeeded` 同口径） |

**为什么判据是 `[R, D)` 而不是「按当前锚点重算对不上」**：后者会连正常改时刻 / 改频次留下的历史行一起误杀——它们与当前锚点同样对不上，但都是当时真实发生过的计划。`date < R` 是顺延前真实历史（保留）、`date >= D` 是新锚点领地（物化会写），只有 `[R, D)` 是「用户明确决定往后推、按新锚点本就不该有槽位」的幽灵。典型「今天→明天」时区间只有 `R` 当天。

**回归与门禁**

- 新增 `app/src/test/java/com/ashkb/app/domain/PostponeGhostSlotsTest.kt`（6 条）：今天→明天只删今天、今天→两周后覆盖整段但**不含生效日**、顺延到当天/更早时区间为空、带小数秒的 `recordedAt` 仍能取日期、脏串不动。
- 负向对照（造「能编译」的违规形状）：把 `range` 的 `to` 改成 `to.plusDays(1)` 破坏半开区间 ⇒ 6 条里**正好 3 条 FAIL**，失败信息即区间边界；恢复后 6/6 全绿。
- `E:\ASHKB\r1r2-gate1.log`：2m 51s，单测 **119 文件 / 1009 条**，detekt **0**，lint **167**（159 Warning + 8 Information，**0 Error**，且无一条落在本轮改动的文件上），`verifySpecSync` 通过。
- 本批**未发版、未 bump**（仍 `versionCode 122 / versionName "1.2.10"`，`ASHKB_DB_VERSION` 19）。
- **R1 真机复验通过（2026-10-24）**：`wm density 720`（320dp 等效宽）+ `settings put system font_scale 2.0` 后，急救卡「当前用药」药名完整显示为两行 `Etanercept（Enbrel）`，「免疫抑制」胶囊折到下一行。uiautomator dump 里药名节点 `[144,2087][1296,2477]`、胶囊节点 `[279,2504][742,2660]`，y 区间不重叠 ⇒ 确实分行、药名不再被压成竖排。证据 `E:\ASHKB\ui2-shots\r1\r1-320dp-2x-emergency-meds.png` + 同名 `.xml`。验完已还原 density（600）/ font_scale（1.0）/ IME，并删除测试药。
- **R2 未构造历史幽灵数据验证**：清理只在启动时跑一次，本次装机启动已执行（`app_prefs` 闸门 `ghost_slot_purged_v1` 已置真）；判据正确性由 `PostponeGhostSlotsTest` 的 6 条覆盖。
### 裁决项 5：「临界」第四态落地（2026-10-24 · 未发版 · 未 bump 版本号）

`ClinicalThresholds.LAB_NEAR_BOUNDARY_RATIO` 此前是**零引用死常量**（KDoc 承诺「距边界 ≤5% 量程视为临界」，代码从未使用）。维护者 m16211 四项裁决后落地：

| 项 | 裁决 | 落地 |
|---|---|---|
| 量程基准 | 参考区间宽度 × 5% | `labSpan`：两侧都有 `refHigh-refLow`；单侧取该侧值 |
| 呈现形态 | 独立第四态胶囊「临界」，Warning、无趋势箭头 | `LabValue(near=…)` 的 `near ->` 分支 |
| 异常计数 | 不计入异常，单独统计；PDF 独立分段 | `nearCount` + `lab_count_near`/`lab_count_abnormal_near` + `pdf_section_labs_near` |
| 冲突优先级 | **越界优先** | `near ->` 排在 `high`/`low` 之后；`labNearBoundary` 先判越界 |

**判据**：`value` 非空、至少一侧有参考范围、未越界、`span > 0`、且距最近边界 ≤ `span × 5%`。脏数据（`span <= 0`、下限 ≥ 上限）一律 false。

**落点**：`domain/ClinicalThresholds.kt`（判据 + 两个私有辅助，为压 detekt 圈复杂度/ReturnCount 而拆）；`ui/checkup/CheckupLabImaging.kt`（`LabValue` 第四分支、`LabRow` 接线、导入预览同判据、日期分组临界计数）；`ui/report/ReportPdfWriter.kt`（独立临界分段，排除已越界行）；中英各 5 条新字符串。

**回归 15 条**：`LabNearBoundaryTest.kt`（10 条纯 JVM，覆盖 5% 两侧/单侧、越界优先、null、无范围、span≤0、恰在边界含等于）+ `LabNearBoundaryWiringTest.kt`（5 条静态断言，钉四处接线与分支顺序）。

**负向对照两轮**（造「能编译的违规形状」）：把 `near = lab.isNearBoundary()` 改 `near = false` ⇒ 正好 1 条 FAIL；把 `near ->` 挪到 `high` 之前 ⇒ 正好 1 条 FAIL。恢复后 `NEGATIVE-CONTROL-TEMP` 零残留。

**门禁**：`E:\ASHKB\near-gate2.log` 2m 50s，单测 **1024 条 / 121 文件**全绿，detekt 0，lint 168 = 0 Error 且无一条落在改动文件上，`verifySpecSync` 通过。

**未做**：真机复验（需要一条距边界 ≤5% 的真实化验值；设备无线调试状态未知）；未发版、未 bump。

### 缺陷工单第 1 批：10 项不需 schema 的修复（2026-10-25 · 未发版 · 未 bump 版本号）

工单《ASHKB 缺陷修复执行工单-724cf39.md》分两批：本批 **10 项不动 Room schema**（A02 / A03 / A05 / A07 / B02 / B03 / B04 / B06 / C01 / C05），
第 2 批 A01 / A04 / A06 / B01 需要一次 v19→v20 迁移，另开一笔。

| 项 | 原状 | 落地 | 证据 |
| --- | --- | --- | --- |
| A02 | 眼部与发热共用 `symptom_abnormal`，`insertAlertOnce` 按 `(type, ref_date)` 去重 ⇒ 同日眼部警报被吞 | 新增 `DerivedAlerts.EYE_RED_FLAG`；`FEVER_ALERT` 保持原值不迁移存量；`SymptomCards` 补 label / icon 分支 | `RecordDeletionCascadeTest` 新增「同日发热与眼部各自成一条警报不被去重吞掉」 |
| A03 | 把症状 / 体征改回正常后旧红旗仍在（撤销逻辑散落且漏路径） | `HealthRepository.reconcileRedFlags(date)` 成为唯一入口，三通道独立判定 + 撤销；`evaluateSymptomAlerts` / `evaluateVitalsAlerts` / `vitalsStillFever` 整体删除 | 4 条新测（改回正常 / 取消勾选 / 降温 / 删记录各一条撤销） |
| A05 | 跨 vault 恢复继续用本机密钥，附件必然解密失败且无提示 | `domain/VaultKeyDomain.kt` 三态判定（`ADOPT`/`PROCEED`/`MISMATCH`），`restore` 在 `adoptIfAbsent` **之前**阻断并抛 `backup_err_vault_key_mismatch` | `VaultKeyDomainTest` 6 条 + 负向对照 |
| A07 | `LabDraft.toRecord` 丢掉 `existing.abnormal`；反向区间能存进去并算出伪异常 | `abnormal = existing?.abnormal` 原样带过；新增 `ui/checkup/LabDraftRules.kt`（非法数字 / 反向区间），红框、说明、保存按钮共用同一组判据 | `LabDraftRulesTest`；表单抽 `LabReferenceRangeRow` 以回到 detekt 80 行内 |
| B02 | 复诊 PDF 的 upcoming 按 `date` 查，把已过去的就诊日当未来项 | 改按 `next_date` | `CheckupUpcomingPdfTest` |
| B03 | 停药多步写入非原子（归档 / 清槽位 / 变更记录） | 整段 `db.withTransaction` | 既有停药测试 |
| B04 | 按需打卡 find-then-upsert 有并发重复窗口 | 查-写包进事务 | `PrnDailyCapTest` |
| B06 | 关闭安全弹窗会解除父页面 `FLAG_SECURE` | 新增 `ui/components/SecureFlagScope.kt`，每个 effect 只还原本 effect 加过的标志 | `SecureFlagScopeTest` |
| C01 | 新备份口令最短 6 位 | `domain/BackupPasswordRules.kt`（≥12），VM 两处 + UI 两处接线，中英文案说明理由；**恢复侧刻意不引用该规则** | `BackupPasswordRulesTest` 4 条（含源码断言：`verifyBackup` 区间内不得出现 `BackupPasswordRules`） |
| C05 | 批量闹钟循环在主 dispatcher | 7 个 ViewModel 移进 `withContext(Dispatchers.IO)`；`ReminderSettingsSheet` 三处本已在 IO，未改 | `AlarmCallsOffMainThreadTest`（补充守卫，含自证判据用例） |

**负向对照三组**（均造「能编译的违规形状」）：注释掉 4 处 `alertDao.deleteUnackedByRef(` ⇒ `RecordDeletionCascadeTest` 28 条里 6 条 FAIL；`localKey == null -> ADOPT` 改 `PROCEED` ⇒ `VaultKeyDomainTest` 6 条里 1 条 FAIL；拆掉 `MeViewModel.saveMedication` 的 IO 包装 ⇒ `AlarmCallsOffMainThreadTest` 精确报 `MeViewModel.kt:52 Scheduler.cancelAllFuture`。

**门禁** `E:\ASHKB\batch1-gate2.log`：BUILD SUCCESSFUL in 2m 50s；单测 **127 文件 / 1061 条** failures=0 errors=0 skipped=0；detekt **0**；lint total **168** = **0 Error** + 160 Warning + 8 Information，**本轮改动文件零命中**；`verifySpecSync` 通过。

**仍未做**：第 2 批 A01 / A04 / A06 / B01（需 v19→v20 一次性迁移）；B05 / B07 / B08 / B09 / C02 / C03 / C04 / C06；本批未装机（设备无线调试未开）。

### 缺陷工单第 2 批：四项需 v19→v20 迁移的修复（2026-10-25 · 未发版 · 未 bump 版本号）

工单 `ASHKB-缺陷修复执行工单-724cf39.md` 剩下四项都要落库结构配合，按维护者裁决「先做不需 schema 的 10 项、再单独一笔 v20 做剩 4 项」集中在这一批。**库版本 19 → 20**：`lab_results` 加 `ref_low_inclusive` / `ref_high_inclusive` 两列，新增 `report_import_batches` 表（`fingerprint` 唯一索引）；`MIGRATION_19_20` 已注册进 `ALL_MIGRATIONS`，schema 快照 `app/schemas/com.ashkb.app.data.db.AppDatabase/20.json` 已导出入库。

| 项 | 原状 | 落地 | 证据 |
|---|---|---|---|
| A01 补剂改计划后旧时刻闹钟仍会响 | `cancelAllFuture` 只遍历**当前** `times`；接收器不看时刻是否仍合法 | ①持久化已注册槽位键（`SharedPreferences("supplement_alarms")`，键 `supId\|yyyy-MM-dd\|HH:mm`），`cancelAllFuture` 改**两段式**（先按记录取消、再按当前定义扫一遍、最后清空）；②接收器加 `isCurrentSlot(sup, time)` 第四道校验 | `SupplementReminderScheduler.kt` / `SupplementReminderReceiver.kt`；`SupplementReminderSchedulerTest` 新增 3 条 |
| A04 档案 JSON 非全量保真 + 导入半完成 | 导出漏 12 个药品字段与 `ui_mode`/`minimal_since`；导入不在事务里、不重建槽位 | ①导出补齐 profile 全字段 + 药品全部持久化字段 + `format_version = 2`；②导入整体包 `db.withTransaction`；③导入成功后按新药单 `materializePlannedSlots`（回看 1 天 / 前瞻 7 天）再重排提醒 | `BackupRepository.exportProfileJson` / `importProfileJson`；`BackupViewModel.kt:464`；`BackupProfileJsonTest` 6 条 |
| A06 `<`/`>` 严格边界被存成包含边界 | `parseRange` 把 `<5` 与 `≤5` 都变 `refHigh=5.0`，判读只用 `>` ⇒ 5 永远不算偏高 | ①加两列 `*_inclusive`（默认 1 = 包含，保存量与旧备份语义）；②解析侧 `^[<＜]`/`^[>＞]` 存 `false`；③判读收敛到 `domain/LabBoundary.kt` 单一实现，`saveLabResult`/`labNearBoundary`/`isNearBoundary`/导入预览/`ReportPdfWriter` 全走它 | `LabBoundaryInclusiveTest` 7 条；`ReportImportParserTest` 新增 `parseLab_strictAndInclusiveBoundariesAreDistinct` |
| B01 AI 报告重复导入重复写全部记录 | 每次导入新 id、无批次身份 ⇒ 同一份报告拖两次行数翻倍 | ①`ImportFingerprint` 对「类型 + 规范化完整内容」算 SHA-256（字段 `\u001F`、行 `\u001E`，null 与空串同值，`skippedLines` 不参与）；②新增 `report_import_batches` 登记；③查重 + 登记 + 写行**同一事务**，命中返回 `ImportResult.AlreadyImported`；④`insert` 用 `ABORT` 而非 `REPLACE` | `ImportFingerprintTest` 10 条；`CheckupViewModel` 回显「此前已导入」（中英各 4 条新串） |

**顺手做的结构整理**：`HealthRepository` 因本批代码增长被 detekt `LargeClass` 判超阈值——判断不是「有坏味道」，而是「导入一份外部报告」这件事塞进了本来就最大的类。抽出 `data/repo/AiReportImporter.kt`（指纹 + 批次 + 逐行写入，自带事务），`importLabReport` / `importImagingReport` 变一行委托。**没有放宽任何阈值、没有新增基线条目**。

**负向对照四组**（均造「能编译的违规形状」）：去掉 `withTransaction` ⇒ 1 条 FAIL；`inclusive` 写死 `true` ⇒ 2 条 FAIL；去掉指纹查重 ⇒ 1 条 FAIL；去掉 `isCurrentSlot` 校验 ⇒ 1 条 FAIL。恢复后全绿，`NEGATIVE-CONTROL-TEMP` 残留 0。

**门禁** `E:\ASHKB\batch2-gate2.log`：BUILD SUCCESSFUL in 3m 48s；单测 **130 文件 / 1088 条** failures=0 errors=0 skipped=0；detekt **0**；lint total **169** = **0 Error** + 161 Warning + 8 Information；`verifySpecSync` 通过。

**仍未做**：第 2 批之外的 B05 / B07 / B08 / B09 / C02 / C03 / C04 / C06；本批未装机（设备无线调试未开）；`versionCode` / `versionName` 仍 122 / "1.2.10"。

### 缺陷工单第 3 批：C02 / C03 / C06（2026-10-25 · 未发版 · 未 bump 版本号）

工单 `ASHKB-缺陷修复执行工单-724cf39.md` 里三项**不动库结构**的加固与文档一致性。第 1 批（A02/A03/A05/A07/B02/B03/B04/B06/C01/C05）与第 2 批（A01/A04/A06/B01）见上两节；本批之后工单还剩 **B05 / B07 / B08 / B09 / C04**。

| 项 | 原状 | 落地 | 证据 |
|---|---|---|---|
| C02 恶意备份用大量密钥槽放大 KDF | `iter` 有 MIN/MAX 区间，但**槽数量无上限**；解密是「候选秘密 × 槽」双层循环，每槽一次 PBKDF2（120k），恢复码场景候选翻倍 ⇒ 几百槽可把恢复拖到「看起来卡死」 | `VaultCipher` 加 `internal const val MAX_SLOTS = 16`，在**任何 PBKDF2 之前**校验 `slots.length() > MAX_SLOTS` ⇒ `VaultException("密钥槽数量异常：N > 16", resId = R.string.backup_err_vault_too_many_slots, resArgs = listOf(N, MAX_SLOTS))`。中英各 1 条新串 | `VaultSlotLimitTest` 4 条（含**顺序证明**：17 槽且 kdf 全非法 ⇒ 必报数量异常而非「不支持的 KDF」） |
| C03 附件导入先全量落盘再判大小 | `importFromUri` 用 `input.copyTo(out)` 整段写完才查 `sizeBytes > MAX_BYTES`；误选 2 GB 视频会把 2 GB 真切写进内部存储。且**没有清理路径**：读中途失败 / DAO 写失败都会留下无 DB 行指向的明文残片 | ①新增 `internal fun copyBounded(input, out): Long`，`while (total <= MAX_BYTES)` 最多读 `MAX_BYTES + 1` 即停手（多读 1 字节是判据关键，恰好上限的合法文件不会被误判）；②读取中途异常 ⇒ 删半截文件；③`dao.upsert` 失败 ⇒ 删文件。两处均用 `runCatching{}.onFailure{}` 而非裸 `catch (e: Exception)`（不吞异常 + 不触发 detekt `TooGenericExceptionCaught`） | `AttachmentCopyBoundedTest` 5 条（含「恰好等于上限不被截断」边界） |
| C06 文档与实现不一致（五处） | ①README 称活疫苗「× 生物制剂**强制**医生确认」；②README 称「恢复前自动快照**可撤销**」；③HANDOFF 称「缺签名**自动回退 debug**（构建不会报错）」；④NEXT-SESSION 写死单测条数 / lint 计数 / `origin/main` 固定 SHA；⑤HANDOFF「超 ~500 行应拆分」被写成已完成事实 | ①改为「活疫苗且医生确认状态为**待确认**时显示安全警报；**当前不读取生物制剂药单、不阻止保存**」（依据 `VaccineSafety.kt:28` + `HealthRepository.kt:984`，实际只 `insertAlertOnce`）；②改为「pre-restore 快照已落盘，**应用内撤销入口尚未实现**」（B07 未做）；③改为「**缺正式签名时 release 构建直接失败**（`GradleException`，v1.0.75 S-13 起），只有显式 `ASHKB_ALLOW_DEBUG_SIGNING=1` 才允许 debug 签名冒烟包」（依据 `app/build.gradle.kts:158-176`）；④改为「以当前源码与 CI 为准」；⑤补「**这是待落实规范，不是已完成事实**」+ 列 11 个超标文件。顺带修 `README` 的 `Room（v19）` 与 `NEXT-SESSION` 的 `ASHKB_DB_VERSION = 19` 两处过期陈述 | 只改文档，未动实现与版本号 |

**负向对照两轮**（均造「能编译的违规形状」）：C02 闸门放宽成 `MAX_SLOTS * 100` ⇒ `槽数量超限时不应先跑 PBKDF2` FAIL；C03 的 `while (total <= MAX_BYTES)` 改成 `while (true)` ⇒ `超限文件在读到上限之后立刻停手` FAIL。恢复后全绿，`NEGATIVE-CONTROL-TEMP` 残留 0。

**门禁** `E:\ASHKB\batch3-gate2.log`：BUILD SUCCESSFUL in 1m；单测 **132 文件 / 1097 条** failures=0 errors=0 skipped=0；detekt **0**；lint total **169** = **0 Error** + 161 Warning + 8 Information；`verifySpecSync` 通过。

**仍未做**：B05 / B07 / B08 / B09 / C04；本批未装机（设备无线调试未开）；`versionCode` / `versionName` 仍 122 / "1.2.10"。

### 缺陷工单第 4 批：B09 / B08（2026-10-25 · 未发版 · 未 bump 版本号）

两项不动库结构的修复。第 1~3 批见上三节；本批之后工单只剩 **B05 / B07 / C04**。

| 项 | 原状 | 落地 | 证据 |
|---|---|---|---|
| B09 保存后的提醒重排异常被静默吞掉 | 三段叠加：①`AlarmRegister.set` 的 `Boolean` 返回值在 8 个调度器里**全部被丢弃**；②六条 `rescheduleAll` 返回 `Unit`；③UI 保存路径整段 `runCatching` 掉——`WellnessViewModel` / `TodayViewModel` 的补剂重排**连 `runCatching` 都没有**，异常直接抛进 `scope.launch` 终止进程。症状：数据存进去了，闹钟一条没排上，全程无声 | ①`AlarmRegister` 加 `internal class RunTally`（attempted/failed/aborted/firstError）与 `fun reschedule(context, source, block): RunReport`：`CancellationException` 原样抛出、其它异常记 `aborted=true` + `CrashLogger.recordNonFatal` 而**不向外抛**，`finally` 恢复上层计数；②六条 `rescheduleAll`（用药/补剂/复诊/运动/久坐/BASDAI）改返回 `RunReport`；③`RunReport` 加 `aborted`，`ok` 从 `failed == 0` 收紧为 `failed == 0 && !aborted`（**整轮被异常打断时 `failed` 可能仍是 0**）；④新增 `ui/ReminderNotice.kt` 的 `postIfFailed`，成功（含无槽位可排）直接返回，失败经 `GlobalMessages` 提示「数据已保存，但提醒重排失败（…）——请进入「我的 → 提醒可靠性自检」检查后重试」（错误摘 60 字，完整堆栈在 `last_nonfatal.txt`）；⑤接线 9 个文件（`MeViewModel` / `TodayViewModel` 两条 / `WellnessViewModel` / `CheckupViewModel` / `ExerciseViewModel` / `ExercisePlansViewModel` / `SymptomViewModel` / `BackupViewModel` / `ReminderSettingsSheet` 四处），启动期与 `BootReceiver` **刻意不提示**（用户不在操作中）；⑥`BackupViewModel.rematerializeAfterImport` 口径变更：物化失败仍只记日志，**重排失败明确提示**（原先「重进应用会补上」的理由不成立——启动期重排同样可能失败，而恢复档案正是提醒最易全丢的时点） | `ReminderRescheduleReportTest` 9 条（报告语义 3 + 真实注册路径 3 + 静态守卫 3，含「`ui` 层每处 `rescheduleAll` 都把报告交给了 `ReminderNotice`」） |
| B08 AI 导入草稿转屏即失 | `AiImportSheet` 的 `pasted` / `labImport` / `imagingImport` / `error` 全是普通 `remember`，转屏或进程重建后**草稿凭空消失**；`CheckupScreen` 的 `showLabImport` / `showImagingImport` 也是普通 `remember`，转屏后 sheet 直接关掉 | 草稿上移到 `CheckupViewModel`（`AppShell` 里常驻，不进 Bundle、不随 sheet 卸载丢失），抽成可单测的 `AiImportDraftStore`（四个 `MutableStateFlow` + `setDraft`/`markParsed`/`clearDraft`）。**不用 `rememberSaveable`**：工单同时要求「大数据不进无界 Bundle」，而粘贴文本体量无上界（影像报告几十 KB），放进 Bundle 有 `TransactionTooLargeException` 风险；代价是进程被杀时草稿也没，与工单「超大草稿不能可靠保存就明确提示并安全丢弃」一致。三条不变量：**超限拒收并保留原草稿**（`MAX_CHARS = 200_000`，静默截断会解析出缺行的化验单）、**草稿一变就作废预览**、**入库即清草稿**（重复导入也算已入库，留着草稿会诱发真的重复写——B01 教训）。预览**从草稿重算**而非另存解析结果（两个 `Import` 类都不是 `Parcelable`，解析是纯函数），「点过解析」由 `*_parsed` 标志承载 ⇒ 转屏后预览照旧在。`showLabImport` / `showImagingImport` 改 `rememberSaveable`。中英各 1 条新串 `ai_import_draft_too_long` | `AiImportDraftTest` 12 条 |

**负向对照四轮**（均造「能编译的违规形状」）：`RunReport.ok` 去掉 `!aborted` ⇒ 2 条红；删掉 `SymptomViewModel` 的一处 `ReminderNotice.postIfFailed` ⇒ 1 条红（静态守卫）；删掉 `setDraft` 的超限检查 ⇒ 1 条红；注释掉 `importLabReport` 的 `clearDraft` ⇒ 1 条红。每轮只红目标那几条，恢复后全绿，`.negctl` 备份残留 0。

**门禁** `E:\ASHKB\batch4-gate1.log`：BUILD SUCCESSFUL in 2m 14s；单测 **134 文件 / 1118 条** failures=0 errors=0 skipped=0；detekt **0**；lint total **169** = **0 Error** + 161 Warning + 8 Information；`verifySpecSync` 通过。

**仍未做**：B05 / B07 / C04；本批未装机（设备无线调试未开）；`versionCode` / `versionName` 仍 122 / "1.2.10"。

### 缺陷工单第 5 批：B05 / B07 / C04（2026-10-26 · 未发版 · 未 bump 版本号）

工单**最后三项**，本批之后 **22 项全部落地**。三项都不动库结构（仍 `ASHKB_DB_VERSION = 20`）。
第 1~4 批见上四节。

| 项 | 原状 | 落地 | 证据 |
|---|---|---|---|
| B05 恢复成功后运行态与提醒不刷新 | `BackupViewModel.doRestore()` 里 `repo.restore()` 写库成功后**只回显结果**：首页卡片与闹钟仍是恢复前的，进程若一直存活要等下次重启才对上 | ①把 `AshkbApplication.onCreate()` 的启动期刷新抽成 `internal suspend fun rescheduleAllChains(db, meds, today, now, purgeGhostSlots)`（`invalidationTracker.refreshVersionsAsync()` → 六条提醒链重排 → `purgeGhostSlots`），启动期与恢复后**共用同一段代码**（否则会长出第二套刷新逻辑）；②`doRestore()` 在 `v.rowsOk` 时调新 `refreshRuntimeAfterRestore()`，失败经 B09 的 `ReminderNotice.postIfFailed` 提示。**为什么放 Application**：重排要 `today`/`now`/`meds` 三个运行态入参与 Application 级 context，放在这里两条路径的参数天然一致 | 既有 `ReminderRescheduleReportTest` 覆盖 `RunReport` 语义；本批未新增专属测试（该路径需真实 Application + 六个调度器） |
| B07 pre-restore 快照「退路存在但不可达」 | `restore()` 每次都写 `files/backups/pre-restore-<yyyyMMdd-HHmmss>.ashkb`，那是误恢复后**唯一**退路；但备份页从不列出、无任何入口，用户只能进私有目录（做不到）。**更隐蔽**：命名只到秒，同一秒两次恢复会**静默覆盖**先写的那份 | ①新建 `data/repo/PreRestoreSnapshot.kt`：命名常量、`uniquePreRestoreName`（撞了追加 `-2`/`-3`…，绝不覆盖；极端退到毫秒）、`parsePreRestoreStamp`/`preRestoreCollisionIndex`/`isPreRestoreName`（**路径穿越拒绝**：含 `/`、`\`、`..` 一律不认）、`sortPreRestoreNames`（最近在前，同秒按序号倒序）、`PreRestoreStore`（`list`/`latest`/`read` 有界读）；②`restore()` 改用 `uniquePreRestoreName`，**落库值与命名逐字不变**，历史快照仍可读；③VM 新增 `_preRestoreSnapshot` + `refreshPreRestoreSnapshot()` + `undoFromPreRestoreSnapshot(password)`，后者把字节交给新抽的 `verifyBytes()`——与普通恢复**同一条**解密/自校验/密钥域检查路径（工单第 2 条明确要求复用），之后完全复用既有 `doRestore()`；④备份页新增 `PreRestoreSnapshotSection`（**无可用快照则不渲染**，不显示空入口）+ 口令框 + 「用该快照撤销」+ 提示「撤销本身也是一次恢复，执行前会再留一份快照，因此还能再撤回来」；⑤中英各 8 条 `backup_snapshot_*`。**口令不保存**：快照用当时那次恢复的口令加密，必须重输，只进内存态 `restorePassword`（`doRestore` 用毕清零） | `PreRestoreSnapshotTest` 13 条（命名解析 5 / 列举排序 4 / 读取 4，含「时间戳合法但含路径成分的名字必须被显式拒绝」「同秒碰撞追加后缀且绝不覆盖」「超上限标不可用」） |
| C04 CI 只打印签名，不能证明发布签名身份 | `.github/workflows/ci.yml` 只有一条 `build-and-test` 且**无条件** `ASHKB_ALLOW_DEBUG_SIGNING=1`，验签仅在配了可选 secret 时才严格比对 ⇒ **任何 tag 都能产出 debug 签名的"正式包"**，CI 还绿着 | 拆两条：①`build-and-test`（`if: !startsWith(github.ref, 'refs/tags/')`）保留 debug 冒烟 + 可选比对，文件头写明「这类 APK 不得对外发布」；②`release`（`if: startsWith(github.ref, 'refs/tags/')`）**先验依赖**——keystore/三个口令缺任一即 `::error::`+`exit 1`，`ASHKB_EXPECTED_CERT_SHA256` **未配置直接失败**（不再是 `[ -n ]` 跳过），落 keystore 与 `local.properties` 后 `clean assembleRelease`，再 `apksigner verify --print-certs` 取 SHA-256 **逐字比对**。该 job **刻意不设** `ASHKB_ALLOW_DEBUG_SIGNING`：keystore 缺失/无效时 `app/build.gradle.kts` 的 taskGraph 钩子直接抛异常，不会安静产出 debug 签名的"正式包" | `ReleaseSigningWorkflowTest` 5 条静态守卫（正向 tag 触发 / 不得放行 debug / 摘要必填且不得 `[ -n ]` 跳过 / main 仍 debug 且排除 tag / 写明冒烟包不得发布） |

**负向对照四轮**（均造「能解析的违规形状」）：给 `release` 加 `ASHKB_ALLOW_DEBUG_SIGNING` ⇒ 1 条红；
`if [ -z "$EXPECTED" ]` 改 `[ -n ... ]` ⇒ 1 条红；release 的 `if` 取反 ⇒ 3 条红；删 main 的 `ASHKB_ALLOW_DEBUG_SIGNING` ⇒ 2 条红。
每轮只红目标那几条，恢复后全绿，`.negctl` 残留 0。

**守卫自身修过两次**（教训）：①第一版用「job 文本含不含 `refs/tags/`」识别发布 job，把**取反**的 `build-and-test`
认成了 tag job（子串同样命中）⇒ 判据改为看 `if:` 行的**方向**；②第二版用具体变量名 `$ASHKB_EXPECTED_CERT_SHA256` 做判据，
被负向对照用 `$EXPECTED` 绕过 ⇒ 改成语义正则 `^\s*if\s+\[\s*-n\s+"\$[A-Za-z_]+"\s*\]`，并**先剥注释**
（`ci.yml` 里「这里刻意不设 …」这句说明文字否则会把自己判成违规）。

**门禁** `E:\ASHKB\batch5-gate2.log`：BUILD SUCCESSFUL in 2m 13s；单测 **136 文件 / 1136 条** failures=0 errors=0 skipped=0；
detekt **0**；lint total **169** = **0 Error** + 161 Warning + 8 Information；`verifySpecSync` 通过。
首次 `batch5-gate1.log` 因 7 条 `MagicNumber`（`PreRestoreSnapshot.kt:90/91/107/108` 裸 `15`/`16`）失败 ⇒ 抽 `STAMP_LENGTH` 后绿。

**C04 已在真 GitHub 流水线闭环（2026-10-26）**：5 个 secret 已配（`ASHKB_KEYSTORE_BASE64` / `ASHKB_STORE_PASSWORD` /
`ASHKB_KEY_ALIAS=ashkb` / `ASHKB_KEY_PASSWORD` / `ASHKB_EXPECTED_CERT_SHA256=38ca80a6…d7d`，与本机
`apksigner verify --print-certs` 的 `CN=ASHKB, OU=Personal, O=weante, L=Shenzhen, ST=Guangdong, C=CN` 摘要逐字一致）。
三次一次性探针 tag（**验证后已全部删除，远端 `git ls-remote --tags` 零残留，三次 run 已 `gh run delete`**）：
①正常 tag ⇒ `release` **success** + `build-and-test` **skipped**（路由正确），验签步 `V2 Signer` DN 与正式证书一致，
末行 `✅ 正式签名身份已验证`；②预期摘要换全零 ⇒ `release` **failure**，
`签名摘要不匹配：实际 38ca80a6…d7d，预期 ***`；③删掉预期摘要 secret ⇒ `release` **failure**，
在「Require release signing material」步即失败（**排在 assembleRelease 之前，秒级失败不白烧 4 分钟构建**），
`未配置 secret ASHKB_EXPECTED_CERT_SHA256——tag 构建必须能证明签名身份，不允许跳过比对`。
⇒ 工单 C04 验收条件「模拟 tag 时缺 secret / 错误 digest / debug 签名均失败，正确 digest 才通过」**已闭环**。

**本批真机复验（2026-10-27/28/30，Xiaomi 2410DPN6CC，无线调试）**：v1.2.11（versionCode 123）`adb install -r` 覆盖安装后，**B07 撤销入口**、**B05 恢复后运行态刷新**、**B01 重复导入提示** 三项全部真机通过 —— 逐条取证见文末「第 5 批真机复验」一节。本批代码随 **v1.2.11** 发布（`versionCode 123` / `versionName "1.2.11"`），随后 C01 遗留文案修正随 **v1.2.12** 发布（124 / "1.2.12"）。
---

## 第 5 批真机复验（B05 / B07 / B01）· 2026-10-27 / 28 / 30 · Xiaomi 2410DPN6CC

被测制品：v1.2.11 发布资产 `ashkb-1.2.11-release.apk`（5,277,782 B，sha256 `280EFC55…1938`，CI tag 构建，正式签名），
`adb install -r` 覆盖安装成功，`versionCode 123` / `versionName 1.2.11`，证书与旧包一致。设备 Android 16，无线调试
（`adb-4873ed3c-8pcg7J._adb-tls-connect._tcp`）。库版本 19 → 20，首次启动跑 `MIGRATION_19_20` 后**数据完整**
（药品 / 打卡 / 化验 / 档案均在）。

| 项 | 结论 | 真机取证 |
|---|---|---|
| **B07** 撤销入口 | ✅ 通过 | 备份页「上一次恢复前的自动快照」块完整渲染：`pre-restore-20260921-122043.ashkb · 222 KB · 来源：本机恢复前自动留存` + `可用` + 快照口令输入框（标签「快照口令（当时那次恢复所用的口令）」）+「用该快照撤销」按钮；说明行「撤销本身也是一次恢复：执行前会先为当前状态再留一份快照，因此还能再撤回来。」**无可用快照时不渲染空入口**（装机首次进入时该块不显示）。执行一次恢复后再回看，块内容换成新快照 `pre-restore-20261030-215309.ashkb · 305 KB`，台账同步记 `恢复 · restore · 成功` ⇒ 命名/列举/刷新链路都对 |
| **B05** 恢复后运行态刷新 | ✅ 通过 | 关键判据是**进程不重启**：恢复前 `pidof com.ashkb.app` = `12798`，恢复完成后仍为 `12798`（`ps -A -o PID,ETIME,NAME` 显示 `12798 01:16:04 com.ashkb.app`，ETIME 持续增长），而界面上的运行态已即时对上备份时点——「我的」页药单摘要从「1 种 TestDrugB05」变回「当前没有在用药品」，提醒自检仍 `5/5 项已就绪`，且 `dumpsys alarm` 中 `com.ashkb.app` 的登记条目在恢复后**被重新写了一遍**（不是停留在恢复前的注册结果）⇒ `refreshRuntimeAfterRestore()` → `rescheduleAllChains()` 确实在恢复成功后被调用，不是靠下次冷启动才对上 |
| **B01** 重复导入提示 | ✅ 通过 | 用同一份粘贴文本（`Date:2026-10-30 / Hospital:TestClinic / ESR,15,mm/h`）第二次「解析」→「保存」，Snackbar 弹出 **「这份报告【此前已导入】过，本次没有新增任何记录」**（`R.string.lab_ai_import_duplicate`），化验总数保持 **172**（未变 173）⇒ 指纹查重 + 登记 + 写行同事务生效，重复导入既不新增也不改数 |

**同轮顺带确认（v1.2.11 装机走查项）**：**裁决项 5「临界」** 第四态真机可见（化验页记录摘要出现「56 项 · 10 项异常 · **5 项临界**」）；
**深色主题**页面底均匀、**无白边**；**B08 旋转不丢草稿**（AI 导入预览在横竖屏切换后仍在）。

**走查期间照出的缺陷（已修，不在本批验收范围内）**：备份口令字段标签仍写死「≥6 位」而新建备份实限已是 12 位 ⇒
C01 遗留，修复后随 **v1.2.12** 发布（`backup_password_field` 改占位符 `%1$d`、调用点传 `BackupPasswordRules.MIN_LENGTH`，
新增 `backup_password_too_short` 就地红字；`BackupPasswordRulesTest` 补 1 条守卫）。详见上文 v1.2.12 相关小节。

**测试数据已回滚**：走查期间新建的 `TestDrugB05 20mg` 及其打卡记录、以及那次恢复产生的测试化验记录均已删除；
设备最终状态 = 走查前（只剩真实药品「依那西普 25mg · 停用于 2026-10-08 · 原因：经济原因」）。
**设备侧设置已还原**：`uimode night no`、`auto_time_zone 1`、`time_zone Asia/Hong_Kong`、`wm density reset`、`font_scale 1.0`。
---

## C1-① `BackupScreen` 字段级拆分（2026-10-31 · 未发版 · 未 bump 版本号）

**性质**：纯结构动作——签名、注解、文案、状态来源、业务逻辑**一律未改**；无库结构变更、无新迁移、无 `strings.xml` 改动。

| 文件 | 行数 | 说明 |
|---|---|---|
| `ui/backup/BackupScreen.kt` | **1325 → 332** | 只剩根 Composable + 分区装配 |
| `ui/backup/BackupRestoreSection.kt` | 306 | 恢复区 |
| `ui/backup/BackupSyncSection.kt` | 246 | WebDAV 同步区 |
| `ui/backup/BackupSheets.kt` | 181 | `WebDavSheet` / `DavBackupPickerSheet` / `DavBackupRow` |
| `ui/backup/BackupRecoverySection.kt` | 179 | 恢复码区 |
| `ui/backup/BackupLocalSection.kt` | 153 | 本机备份区 |
| `ui/backup/BackupLedgerSection.kt` | 124 | 台账区 |
| `ui/backup/BackupFormat.kt` | 26 | `formatFileSize` / `formatBytes` |

`BackupViewModel.kt`（703 行）未动。

**连带处理三件事**：

1. **源码静态断言放宽路径范围**——`BackupPasswordRulesTest` 原本 `readSource(".../ui/backup/BackupScreen.kt")`，断言的两处调用点拆分后落在 `BackupLocalSection.kt:114` / `:121`。改为 `readSourcesUnder("app/src/main/java/com/ashkb/app/ui/backup")`（递归拼所有 `.kt`）。理由写进测试注释：断言本意是「调用点确实存在」，不是「它恰好在某个具体文件里」。
2. **消掉两条历史问题**（按项目铁律：历史问题进基线、基线外新问题改代码）——`BackupFormat.kt` 把 `1_024` / `1_048_576` 提成 `BYTES_PER_KB` / `BYTES_PER_MB` 常量；台账那条 150 列长行折成 `val label = if (...) {...} else {...}` + `Text(label)`。baseline 里按「文件名 + 字面量」登记的 4 条 `MagicNumber:BackupScreen.kt$1_024.0/...` 与 2 条 `MaxLineLength` 因此失配，一并删除（307 → **301** 条），**没有新增任何豁免**。保留 `CyclomaticComplexMethod` / `LongMethod` 两条——签名未变、根函数体仍 241 行，问题真实存在。
3. **逐行核对零丢失**——从 `.orig` 按 28 个声明区间取正文，归一化（`internal`→`private`、去掉新增常量与注释）后与新版全集比对：**丢失 0 行**；多出 27 行全是上述两处重写。26 个未改动声明逐行 100% 一致。

**负向对照**（决定性）：把 `BackupLocalSection.kt` 里 `R.string.backup_password_field` 的 `BackupPasswordRules.MIN_LENGTH` 实参去掉 ⇒ `BackupPasswordRulesTest` 5 条里**正好 1 条红**，其余 4 条过；恢复后 5 条全绿，`.negctl` 残留 0。

**门禁**（`E:\ASHKB\c1-split-gate1.log`）：`BUILD SUCCESSFUL in 2m 34s`；单测 **136 文件 / 1137 条**全绿；detekt 0；lint **171** = 0 Error + 163 Warning + 8 Information（比上版少 13）；`verifySpecSync` 通过。

**踩到的坑（下次拆分复用）**：
- `by` 委托靠 `androidx.compose.runtime.getValue` / `setValue` 展开，这两个名字**在正文字面里从不出现**——按「符号名出现在正文」自动挑 import 必然丢掉它们，表现为 `Type 'State<...>' has no method 'getValue(Nothing?, KProperty0<*>)'`。生成脚本必须：正文里出现 `^\s*(val|var)\s+\w+\s+by\s` 就强制补这两个 import。
- 任何按「文件名 + 字面量/签名」登记的 detekt 基线条目，**拆分改名后都会失配并重新上报**；涉及改名时必须同步剪枝基线，否则门禁假红。
- 任何「静态读某个具体源码文件做断言」的测试，**拆分改名后都会失效**；优先改成语义范围（扫目录），而不是把路径改成新文件名。

---

## C2 B6 钥匙扣二维码（第二版）· 2026-10-31 · 未发版 · 未 bump 版本号

第一版因「图案看起来像二维码但扫不出来」被完整回退（§3.1 保留其失败记录）。本次从零重写，**核心变化是验证方法**：不再自编自解自测，改用两重互相独立的验证。

**新增生产代码（全部零第三方依赖，`app/src/main/java/com/ashkb/app/`）**

| 文件 | 行数 | 职责 |
|---|---|---|
| `domain/QrBitBuffer.kt` | 85 | 位缓冲（appendBits / appendBytes / 大端切字节） |
| `domain/QrSegment.kt` | 210 | 数字 / 字母数字 / 字节三模式分段与字符计数位 |
| `domain/QrEcc.kt` | 36 | 四种纠错等级（ordinal 用于查表，`formatBits` 是规范编码顺序 M=0 L=1 H=2 Q=3） |
| `domain/QrReedSolomon.kt` | 89 | GF(256) 上的生成多项式与余式（本原多项式 `0x11D`） |
| `domain/QrTables.kt` | 180 | v1–v40 容量表 / 纠错块表 / 对齐图案位置 / 原始数据模块数 |
| `domain/QrCode.kt` | 552 | 功能图案、码字铺放、八种掩码、罚分（N1–N4）、格式与版本信息 |
| `domain/EmergencyQr.kt` | 106 | 急救卡正文组装（纯函数，不碰 `Context`） |
| `ui/report/QrPngWriter.kt` | 80 | 矩阵 → ARGB_8888 位图，含 **4 模块静区**（ISO/IEC 18004 §6.3.6） |

**三处接入**：①导出页新增「钥匙扣二维码」卡片（整卡是独立 `QrCard` composable，避免 `ExportPage` 触发 `LongMethod`）；②紧急卡打印版 PDF 末尾并入二维码，打印边长 `QR_PRINT_SIDE_PT = 110f`（≈38.8mm；v8 的 49 模块 + 8 静区 = 57 模块 ⇒ 每模块约 0.68mm，高于约 0.5mm 可读下限）；③生成后走 `shareOrReport` 系统分享。

**正文格式**（扫码即读，无需安装本应用、无需解锁手机）：首行 `ASHKB`，其后 `血型:B` / `诊断:…` / `过敏:青霉素、磺胺` / `急救电话:…`。过敏最多 4 条、去重、并列分隔符**按语言注入**（中文「、」/ 英文「, 」）。**四项全缺时不生成**——只有「ASHKB」五个字母的贴纸对急救毫无价值。

**验证一：与独立参考实现逐格比对**
- 对照物 = **Nayuki QR-Code-generator**（MIT，仅作测试期对照，**不进 App 依赖**）。
- 27 组黄金向量存 `app/src/test/resources/qr/vectors.txt`（48,796 B），覆盖 v1 / v2 / v4 / v7+ / v10+ / v15+ 与四种等级，含中文急救卡、英文同义、长重复串、纯数字、空串。
- `QrGoldenVectorsTest` 6 条断言：**27/27 逐模块完全一致**，含「自动选掩码的结果与参考实现相同」。

**验证二：第三方解码器端到端**
- 把编码器产出的矩阵渲染成带静区的 PNG（模拟真实贴纸），用 **ZXing 3.5.3** 走完整图像识别链路解码。
- 5 组样本（v1 / v5 / v8 / v10 / v11，含中文与纯数字）：**正文逐字相同，5/5 通过**。

**负向对照（三层，证明验证手段不是空转）**
1. 把 `drawFormatBits` 的常量改错一位 ⇒ 3 条断言变红。
2. 去掉过敏 `distinct()` ⇒ 只有「去重」那条变红。**这条最初没变红**：原断言用 `contains`，「青霉素、磺胺」作为**前缀**照样命中；已改成整行相等。
3. 把 35×35 数据区整块翻转 ⇒ ZXing 解码抛 `NotFoundException`。（单模块翻转会被 ECC=H 纠回、仍 PASS —— 这是正确行为，所以负向对照必须破坏到超出纠错容量。）

**第一版四处缺陷的修正方式**
1. `placeSeparators` 覆盖不全 → 改为三处定位图案统一绘制 + 时序图案，不再单独打「分隔符」。
2. `writeFormatInfo` 位置映射错 → `drawFormatBits` 的 **bit6/7/8 走时序缺口**（(8,7)/(8,8)/(7,8)），第二份格式信息**横排 8 位 + 竖排 7 位**，「恒深」模块在 (8, size-8)。
3. `penaltyRule3`（N3）→ 只查 7 模块核心 `1011101`，再判贴边或前后 4 格全浅（`countQuietSides`）。
4. `penaltyRule4`（N4）→ `k = (|dark*20 − total*10| + total − 1) / total − 1`，得分 `k × 10`。

**detekt**：首跑报 **48 条**（MagicNumber 36 / MaxLineLength 8 / NestedBlockDepth 1 / SpreadOperator 1 / LongMethod 1 / ComplexCondition 1），**全部改代码消掉、零进基线**：抽 20 余个命名常量、`drawCodewords` 拆出 `drawColumnPair` / `drawPairRow`、`countQuietSides` 独立、二维码卡片抽成 `QrCard`。**重构铺码主链后重跑黄金向量，27 组仍逐格一致**。

**门禁**（`E:\ASHKB\c2-qr-gate2.log`）：`BUILD SUCCESSFUL in 2m 41s`；单测 **1154 条 / 138 文件**全绿；detekt 0；lint **171** = 0 Error + 163 Warning + 8 Information；`verifySpecSync` 通过。

**本批无库结构变更**（`ASHKB_DB_VERSION` 仍 20），未改 `versionCode` / `versionName`（仍 124 / "1.2.12"）。

**如何复跑这两重验证（临时对照物已清理，按此重建）**
1. 逐格比对：从 `https://github.com/nayuki/QR-Code-generator` 取 `java/src/main/java/io/nayuki/qrcodegen/{QrCode,QrSegment,BitBuffer,DataTooLongException}.java`，`javac -encoding UTF-8 -d out`。生成向量时**必须**用 `QrCode.encodeSegments(QrSegment.makeSegments(text), ecc, MIN_VERSION, MAX_VERSION, -1, false)`（`mask=-1` 自动选、`boostEcl=false`），否则与 `QrGoldenVectorsTest` 的期望不一致。
2. 端到端解码：从 Maven Central 取 `com.google.zxing:core:3.5.3` 与 `com.google.zxing:javase:3.5.3` 两个 jar，把模块矩阵按每模块 8 px、静区 4 模块渲染成 PNG，再用 `MultiFormatReader` + `HybridBinarizer` + `BufferedImageLuminanceSource` 解码，比对正文逐字相同。
3. 负向对照：**单模块翻转会被 ECC=H 纠回、仍 PASS**（正确行为），必须破坏到超出纠错容量才能验证解码断言不是空转——实测翻转 35×35 数据区可稳定得到 `NotFoundException`。
---

## 审查 §十 落地（2026-11-01 · 未发版 · 未 bump 版本号）

维护者对审查报告 §十 五问作答后，本批把其中还悬着的部分全部落完。**§十 的闸门已解除。**
逐条取证见 `CHANGELOG.md` 顶部同日期小节；本节只记「做了什么、为什么这么做、怎么验的」。

| 项 | 落点 | 判据 |
|---|---|---|
| 锁屏卡只公开标题 | `reminder/NotificationHelper.kt`（PRIVATE + `setPublicVersion`）、`values*/strings_domain.xml` 两条固定文案 | `LockscreenPrivacyTest` 4 条；负向对照删 `setPublicVersion` ⇒ 1 红 |
| 缺口① 活疫苗 × 免疫抑制药 | `domain/VaccineSafety.kt`（`ActiveDrug` / `immunosuppressantDrugs`）、`HealthRepository.liveVaccineAlertMessage` | `VaccineSafetyTest` 15 条 + `VaccineLiveAlertMessageTest` 3 条（Robolectric 真库）；两次负向对照均命中 |
| 缺口② 补剂上限单位 | `supplements.daily_max_unit`（`ASHKB_DB_VERSION` 20 → **21**）、`domain/SupplementLimits.kt` 三态 `UnitMatch`、`WellnessScreen` 三处 | `SupplementLimitsTest` 10 条；负向对照删 MISMATCH 早退 ⇒ 1 红 |
| 缺口③ 临界容差按项可配 | `domain/LabBoundaryTolerance.kt`（新）、`ClinicalThresholds.labNearBoundary(ratio=)`、`ui/me/LabToleranceScreen.kt`（新） | `LabBoundaryToleranceTest` 11 条；两次负向对照均命中 |
| S-1 备份 KDF → Argon2id | `domain/Argon2id.kt`（新 826 行）、`VaultCipher.deriveKeyFor` 按槽头分派 | `Argon2idTest` 7 条（RFC 9106 + 20 组黄金向量）、`VaultKdfMigrationTest` 8 条；两次负向对照（回落 PBKDF2 ⇒ 1 红 / 声明与实现不一致 ⇒ 11 红） |
| S-3 恢复码保护 | `ui/backup/RecoveryRevealGuard.kt`、`RecoveryClipboard.kt`（均新）、`BackupRecoverySection.kt` 三处改动 | `RecoveryClipboardTest` 7 条、`RecoveryRevealWiringTest` 5 条；负向对照 2 次均命中 |

**三条刻意不做的取舍（都被写进对应 KDoc，改动前必须读）**

1. **不给 `ashkb_prefs_key` 加 `setUserAuthenticationRequired`**——它同时解密 WebDAV 账号密码，加认证
   会让所有凭据读取都弹系统验证；已生成的密钥不能原地改属性，要轮换（旧凭据全部作废）。
2. **不用「备份口令」验恢复码查看**——口令不落盘，验它只能拿真实备份试解，而恢复码存在的意义正是
   「忘了口令时的退路」。改用设备凭证（`KeyguardManager.createConfirmDeviceCredentialIntent`）；
   本机没设锁屏时放行（那时本机本无身份屏障，单拦恢复码不增加安全性）。
3. **不把糖皮质激素算进「免疫抑制」**——AS 常见低剂量泼尼松，`Medication.dose` 是自由文本拿不到可靠
   剂量判定，计进去会淹没真正的警示。

**发布时必须写明的两件事**

- **新备份的 KDF 已改为 Argon2id，旧版 App 打不开新备份**（旧备份在新版仍可打开）。
- 本批含库结构变更：`ASHKB_DB_VERSION` 20 → **21**（`MIGRATION_20_21` 只加一列 `daily_max_unit TEXT`），
  首次启动跑迁移，升级前建议备份。

**怎么复跑这些验证**

- 全门禁：`. E:\ASHKB\build-env\env.ps1; & "E:\ASHKB\build-env\gradle-8.13\bin\gradle.bat" -p E:\ASHKB\patient-health-app cleanTestDebugUnitTest testDebugUnitTest :app:detekt :app:lintDebug verifySpecSync --console=plain`
- Argon2id 性能那档默认跳过（`assumeTrue`），要看数字必须先 `$env:ARGON2_BENCH="1"`。
- 剪贴板 / 设备凭证两条走 Robolectric，**不需要真机**；但「系统验证界面长什么样」只能在真机看。

---

## S-6 系统云备份改整域排除 + README 知情披露（2026-11-01 · 未发版 · 未 bump 版本号）

### 改了什么

| 文件 | 改动 |
|---|---|
| `app/src/main/res/xml/backup_rules.xml` | 单条 `ashkb.db` 排除 → `database` / `sharedpref` / `file` / `root` / `external` 五域各一条 `path="."`（整域），KDoc 式注释说明为什么是整域而非逐项 |
| `app/src/main/res/xml/data_extraction_rules.xml` | `cloud-backup` 与 `device-transfer` **两段**都写同一组五域排除（换新手机整包搬迁同样会搬走明文附件） |
| `app/src/test/java/com/ashkb/app/data/backup/BackupRulesCoverageTest.kt` | 新增 5 条静态解析测试 |
| `README.md` | 「数据与隐私」节新增「已知的边界与取舍（知情披露）」五条 |

### 为什么是整域排除而不是补几条路径

逐项列举的问题不是这次漏了哪个，而是**每新增一个导出目录或一份偏好文件都得记得回来加一条**，而漏掉时不会有任何报错——只会安静地把 PHI 送上云。本应用的数据迁移能力由应用内加密备份（`VaultCipher` + Argon2id + 恢复码）承担，系统云备份不承担任何数据，关掉它不减少任何可用能力。

这不是「已经泄露」而是「一道闸失效即泄露」：`AndroidManifest.xml` 的 `allowBackup="false"` 仍是第一道闸，规则文件是第二道。只要有人把 allowBackup 改回 true、用 debug 构建、或上架要求打开备份，第二道闸仍然什么都不放行。

### 守卫测试钉住的四件事

1. 两个规则文件对五个域全覆盖，且每条都是 `path="."`；
2. `cloud-backup` 与 `device-transfer` 两段都覆盖；
3. **不得出现 `<include>`**——按 AOSP 语义 `include` 会覆盖同一域上的 `exclude`，是"改对了却仍漏"的最隐蔽写法；
4. `AndroidManifest.xml` 仍写 `android:allowBackup="false"` 且仍引用这两个规则文件（否则规则写了没人读）。
   另有一条校验域取值都在平台支持的五个之内（写错域名如 `sharedprefs` 不会报错，那条规则会被静默忽略）。

用 `DocumentBuilderFactory` 解 XML 而不是字符串匹配，是为了让注释里出现 `domain="file"` 这类举例不会误判——本文件与 `backup_rules.xml` 的注释正是大量举例。

### 负向对照（两次，均命中）

1. 从 `backup_rules.xml` 删掉 `sharedpref` 那一行 ⇒ 「全量备份规则覆盖全部五个域且都是整域排除」红，其余 4 条绿；
2. 加一条 `<include domain="sharedpref" path="vault_config.xml" />` ⇒ 该条与「不许出现 include 元素」两条同时红。
   恢复后 5 条全绿，`NEGCTL` 残留 0。

### README 知情披露的五条（维护者裁决：S-2 / S-4 只披露、不改代码）

1. 备份口令 KDF 是 Argon2id（m=19456 / t=2 / p=1，槽头记 `kdf`/`iter`/`m`/`p`），旧文件按自己头里的参数解；**反向不成立**——新版写出的备份旧版打不开；
2. **S-2**：全历史共用一把 vault key（v3 不再每文件生成 DEK），「改口令」只重包槽、**不轮换数据密钥**；彻底修需密钥轮换 + 重加密云端附件或 per-attachment 密钥环，属产品级改造；
3. **S-4**：活动库是明文 SQLite，加密只覆盖导出/同步那一刻 ⇒ **本 App 不防「拿到已解锁设备的人」，防的是「拿到备份文件/云盘的人」**；
4. **S-6**：系统云备份整体关闭，迁移只走「导出档案 / 导入档案」或加密备份；
5. 恢复码查看需设备凭证（`createConfirmDeviceCredentialIntent`，未设锁屏则不拦），复制到剪贴板打敏感标记 + 60 秒后自动清除。

### 门禁

`E:\ASHKB\s6-gate1.log`：**BUILD SUCCESSFUL in 5m 5s**；单测 **146 文件 / 1215 条 / 0 失败 / 0 错误 / 1 跳过**（1210 → 1215）；detekt 0 issues；lint **171 = 0 Error + 163 Warning + 8 Information**；`verifySpecSync` 通过。**未改** `versionCode` / `versionName`（仍 125 / "1.2.13"）。

---

## v1.2.13 + S-6 真机复验（2026-11-02 · Xiaomi 2410DPN6CC / Android 16 / 1440x3200 density 600）

被测制品 = 当前工作树 `43043d1` 本地构建的 release APK（`versionCode 125` / `versionName 1.2.13`，正式证书 `38ca80a6…d7d`），从设备上的 v1.2.12（124）覆盖安装。

### 七项通过

| 项目 | 证据（真机实测原文） |
|---|---|
| **装机 + 库迁移** | `install -r` Success；`dumpsys package` = `versionCode=125 / versionName=1.2.13`。库从 **v19/v20 双跳到 v21** 后首页数据完整：档案「曾庆城 · 强直性脊柱炎」、补剂「维生素 D3 4000IU」、化验「172 项」、体重「近 30 天 6 条记录 / 均值 71.2」全在 |
| **S-6 备份规则** | 不是读源码，而是**解 APK 里编译后的 XML**：`aapt2 dump xmltree --file AndroidManifest.xml` 得 `allowBackup=false`；`res/Qq.xml`（full-backup）五域各 `path="."`；`res/4j.xml`（data-extraction）的 `cloud-backup` 与 `device-transfer` **两段都覆盖五域** |
| **B2 MedEdit 保存路径** | 新建 `TestDrugB2 40mg`（NSAIDs / 口服 / 每日）→ 核对页「保存入库」→ 药单立即出现「在用药品（1）」+「核对待办」标记 → 首页立即出现 `计划 09:00 · 尚未记录` ⇒ 保存 → 建槽 → 排提醒链路通 |
| **B3 Wellness 下半屏** | 饮食画像 `KeyValueRow` 三行（饮食模式=杂食 / 海鱼摄入=经常 / 乳制品=不耐受）标签左对齐、值右对齐，无错位 |
| **B6 WebDAV 20MB 附件** | 造 20MB PDF 上传为附件 → 备份页「本地 1 个 · 已同步 0 · **待传 1**」→ 点同步 → **已同步 1**；「校验远端」回读「附件同步完成：上传 1 / 待传 1；远端清理 0 / 待删 0」 |
| **级联删除附件** | 删除复诊记录时确认框写明「**1 个附件（连磁盘文件一起删除）**」→ 删后「本地 0 个 · 0 KB · **待清理 1**」（同步开启 + 有远端副本 ⇒ 留墓碑而非物理删行，与单测口径一致）→ 再点同步得「**远端清理 1 / 待删 1**」→ 待清理 0 |
| **DateProvider 广播** | `service call alarm 3 s16 Pacific/Kiritimati` 把设备推到 11-03 → 首页立即变「11月3日 星期二」并正确提示「昨天还有 1 剂未记录（补记会写入 2026-11-02 的用药记录，不会算作今天）」⇒ `ACTION_TIMEZONE_CHANGED` → `DateProvider` → 各 ViewModel 全链生效 |

### 附带验证

- **恢复演练**：点「执行恢复演练」得「恢复演练通过：加密链路✓ 解密✓ 恢复双校验✓ 复核一致✓；**30 表 448 行**（旁路副本，生产库零写入）」，台账记 `演练 · drill / 成功`。
- **§6.7 顺延键**：停用药品时的原因列表里**没有「顺延」**（`StopReason.pickable()` 在真机生效）。
- **FLAG_SECURE**：备份页 `screencap` 全黑 —— `SecureWindow` 生效的正常表现（不是缺陷）。

### 两项未定论（不写成通过）

1. **B5 `restoreMutex` 真机验不到**：`BackupViewModel.doRestore()` 首行 `if (_busy.value) return` 让双击第二次根本进不来，UI 层就把并发挡住了，仓库层 Mutex 无法从真机触发。**该层目前 `app/src/test` 零覆盖**（全仓 `restoreMutex` 仅 3 处引用，均在 `BackupRepository.kt`）⇒ 应改用并发单测验证，不是真机项。
2. **「执行恢复演练」首次点击无反应**：连点 3 次无反应、进程存活（pid 未变）、无崩溃日志，第 4 次成功。可能与 `uiautomator dump` 抢焦点有关，未能定论。

### 测试数据回滚与设备还原（已完成）

- 测试药品 `TestDrugB2 40mg`：停用后从「已停用药品」永久删除 → 已停用列表回到 1 个（只剩真实的「依那西普 25mg · 停用于 2026-10-08 · 原因：经济原因」）。
- 测试复诊记录 `CascadeFileTest` 及其 20MB 附件：已随级联删除清空（本地 0 个 / 远端清理 1）。
- 设备上 `/sdcard/Download/big20.pdf`：已删。
- 设备设置还原：`default_input_method` 回微信输入法（`com.tencent.wetype/.plugin.hld.WxHldService`）、`screen_off_timeout` 回 30000、`time_zone` = `Asia/Hong_Kong`、`auto_time_zone` = 1。

### 遗留（不影响结论）

- 本机备份文件 `ashkb-2026-11-02.ashkb` 与 WebDAV 上的 `ashkb-backup-2026-11-02-230216.ashkb` 仍在：**应用当前没有「删除某一份备份」的 UI 入口**（本机文件在 `filesDir/backups/`，`run-as` 对 release 包不可用），故这两份留在设备/云盘上。

---

## 补记卡不随药单变化刷新（2026-11-03 · 未发版 · 未 bump 版本号）

真机复验当场查出的缺陷。维护者原话：「我今日页怎么有个未记录的，你没删除，TestDrugB2」。

### 缺陷与根因

在「我的 → 药单管理」把药停用并从「已停用药品」永久删除后，回到今日页补记卡仍显示 `TestDrugB2 · 计划 09:00 · 补记已服`；`force-stop` 重启进程才消失。

`TodayViewModel._yesterdayPending` 只有三个重算时机（构造 / 跨日广播 / 本页打卡跳过），「在别的页面改了药单」不在其中。删除动作本身是干净的（`deleteArchivedMedication` 同一事务删 logs + changes + planned_slots + 药档），所以这是**展示层陈旧缓存**而非数据残留。

### 修法与守卫

`TodayViewModel.init` 增一条 `viewModelScope.launch { repo.observeMedications().collect { refreshYesterdayPending() } }`。选观察而不是「删药后通知」的理由：停用与删除写的是同一张 `medications` 表，Room 的 InvalidationTracker 都会让 `observeActive()` 重发——一处订阅盖住两条路径；靠调用方记得通知就是这次漏掉的那种写法。

`TodayYesterdayPendingRefreshTest`（5 条）钉住：init 订阅了活跃药单且 collect 里重算 / 重算读 `listActive()` 而非全量 / 停用与删除都会让活跃药单发新值 / 补记卡仍走 `PendingDoses.unsettledOn` 唯一口径 + 药单为空则补记卡为空。负向对照：删掉 collect 行 ⇒ 目标条红、其余 4 条绿。

门禁 `E:\ASHKB\stale-pending-gate1.log` 全绿（147 文件 / 1220 条、detekt 0、lint 171 = 0 Error、verifySpecSync 过）。
