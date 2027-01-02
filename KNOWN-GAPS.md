# KNOWN-GAPS — 无法从代码或测试推导的判断类约束

只记三类东西：设备/平台行为、已裁决的取舍、以及测试覆盖为零的风险区。凡是能写成断言的一律不写在这里。

## 设备 / 平台行为（代码里看不出，必须靠实机）
- 小米/MIUI：每个通知渠道需要**两个**开关分别打开；MIUIOP 的 appop `10020`（锁屏显示）/ `10021`（后台弹出界面）/ `10014`（自启动）默认是 Uid-mode ignore，必须用户手动放行。
- `fullScreenIntent` 只在锁屏状态下才会接管亮屏；权限「已授予」不等于「已生效」，需实测。
- PowerShell 5.1 下加载**含中文**的脚本必须存成带 BOM 的 UTF-8（否则按 GBK 代码页解析失败，如 tools/verify-doc-hygiene.ps1）。
- v1.3.16 的无障碍改动只过了编译、单测、detekt、lint；未做真机 TalkBack 朗读 / 1.5x–2.0x 字号走查，实际截断、焦点顺序与 liveRegion 播报仍需人工确认。

## 已裁决的取舍（有原因的「不做」）
- U-03：`KbDetailDialog` 是独立 Window 的 Dialog，`sharedBounds` 无法跨窗口共享元素，因此该动效不做。
- U-04：玻璃拟态要求「自绘 + 动画 + 模糊」三者叠加，该组合在当前实现下不可行，因此不做。
- 复诊报告 PDF「严重偏离」阈值 `20%` 是**工程占位值**，需维护者/医学确认，不是医学结论。
- 补剂按槽位打卡（v1.3.6）后，v1.3.1 之前写下的整日记录（`slot_key = NULL`）仍被每个槽位当作兜底状态显示（与提醒撤防同口径）；撤销某个槽位会一并删掉这条整日行，撤销整日格则只删整日行、不动各槽位自己的记录。
- 趋势图「超阈值 n/N 次」的含等号口径（v1.3.7）由调用方按序列传 `thresholdInclusive`：临床症状阈值（BASDAI ≥ 4.0、疼痛 ≥ 7、收缩压 ≥ 140）含等于；化验单默认参考范围上限是闭合的（`refHighInclusive = true`，等于上限仍判正常），所以严格大于，只有参考范围上限不含等号时才把等于上限计为超；无参考范围时的 ESR / CRP 兜底阈值保持严格大于。
- 档案 JSON 导入白名单（v1.3.8，B11）：`disease_stage` / `ui_mode` / `med_class` / `route` / `frequency` 只接受代码里的枚举 canonical 名（大小写不敏感；旧档 `active`→`controlled` 归一）；非法值整次导入取消并指明字段与值，不原样入库。`display_name` / `diagnosis` 缺键落空串，`hla_b27` 缺省 `unknown`。
- 知识库 `itx-010` 同时覆盖 TNF 抑制剂与 JAK 抑制剂两类（JAK 药单经 `biologic` 家族键命中，v1.1.3 有意保留）：TNF 接种前暂停 1 个给药间隔、JAK 暂停 1 周、接种后均 4 周（ACR 2022 Table 5）。`emr-002` 只承诺真实存在的入口（`emergency_events` 登记），不再提 `medication_changes(pause)` 快捷登记。
- 旋转 / 分屏（v1.3.9，B14）：`MainActivity` 声明 `configChanges` 五项，转屏 / 窗口尺寸变化不重建 Activity（由对象控制、不可 Saveable 的弹层与 `editSup` / `skipTarget` 之类引用因此存活）；`rememberSaveable` 负责进程被杀后的重建与其余配置变化。对象引用本身仍是 `remember`，重建后由界面状态重新进入。
- 备份 KDF 参数区间（v1.3.9，C8）：PBKDF2 槽与 v1 历史分支只接受 `100_000..1_000_000`（生产者自 v1 起写 120_000）；Argon2id 的 `iter` 是遍数 `t`，走 `1..ARGON2_MAX_ITERATIONS` 另一套区间，不套 `MIN_ITER`。
- WebDAV 异常文案（v1.3.9，C7）：`mkcol` 只展示相对 path、`probe` 404 展示去掉 userinfo 的 `scheme://host[:port]/path`；凭据不进 `backup_ledger.detail`。
- 备份待确认态只持密文（v1.3.11，B8 余量）：`BackupViewModel._pendingRestore` 从 `DecryptedFile` 改为 `BackupRepository.PendingBackup`（密文原件 + schemaVersion / createdAt / totalRows 摘要），用户确认后 `doRestore` 用同一密文 + 口令再走一次 `decryptAndSelfCheck` 拿明文立刻交给 `restore`——所以确认前改口令 / 换备份不生效（口令在 `restorePassword`，待确认期间无输入入口）；代价是恢复时多一次解密（Argon2id，与验真同量级）。导出仍在内存里构建整库 JSON（未动，属于已知上限内的大内存点）。
- 知识库行为承诺核对（v1.3.12，B17 余量）：51 条（5 个中文种子 + 5 个英文种子同名文件）逐条对照 Kotlin 实现核对 `action` / `steps` / `condition` / `note` / `red_flag` / `app_link`，结论 OK 4 / WRONG 47，共 92 处按「最小修改」改文案（21 处删除入口不存在的引导句 + 71 处改为如实描述，含 `itx-012` 非活疫苗提示保留为医嘱句；`fdg-004` 的 action 删空为空数组，UI 隐藏该节）。`app_link`、`applicable_scene` 是**不渲染**的元数据字段（`KbDetailDialog` 的 `PayloadBody` 白名单与 `KbSeedCopyHygieneTest.renderedPayloadKeys` 为准），不在用户可见卫生检查内；`applicable_scene` 里仍有少量旧的「复诊议题 / 忌口清单种子」式场景描述未逐条改（只用于种子元数据，任何界面不展示，不影响运行）。审计明细在本地 `build-env/kb-promise-audit.md`，未随仓库分发。
- 补剂计划口径完成度（v1.3.10，B20）：报表补剂卡的主指标改为计划槽位口径（分母 = 报表窗口内**已到点**的计划槽位数），记录内完成度降为块内次级说明行；`periodicReport`（周 / 月报）的补剂一行仍是记录内完成度，与同屏用药一行同口径，未改。计划快照只物化 `[昨天, 今天 + 7 天]`（`HealthRepository.plannedSupplementSlotWindow`），报表窗口里更早的槽位只有当时物化的历史行；改排期 / 归档只从今天起作废旧行，历史保留。配对先认槽位自己的记录（`done` / `partial` / `skipped` / 未知状态），没有自己的记录则回退整日行（`slot_key = NULL`，v1.3.6 之前的打卡与无时刻补剂），与卡片显示同判据；无记录算漏服，`skipped` 算已交代，未知状态视同没有记录。
- 第三方（Zcode）审计采纳范围（v1.3.16）：v1.3.13 已修 P0-1~P0-4、P1-3~P1-6、P1-8、P2-1（细节见 CHANGELOG v1.3.13）；v1.3.14 续修 P1-1 每日续排锚点、P1-2 过点未结算槽位补发、P2-4~P2-9（细节见 CHANGELOG v1.3.14）；v1.3.15 续修 P1-7、P2-3、P3-1~P3-8、P3-13~P3-17（细节见 CHANGELOG v1.3.15；P2-2 经复核已由 v1.3.9 C9 修复）；v1.3.16 续修 P2-10~P2-16、P1-10、P1-12、P2-17~P2-22，P1-11 仅把急救入口在 HealthHub 上移到首位（未加今日页顶部捷径），P1-9 仅修强提醒整页滚动、按钮最小高度、今日时间轨动态宽与急救卡拨号布局（图表轴槽与部分非权重行未改），P2-23 仅加 SectionCard / PageChrome 的 heading 与编辑 Sheet 的 paneTitle（其余自定义标题与 maxLines 截断未改）。**截至 v1.3.16 未修**：P1-9 的其余项、P1-13、P2-23 的其余项、P2-24~P2-26、P3-9~P3-12、P3-18~P3-20。v1.3.15 只做了覆盖安装 + 冷启动存活冒烟；v1.3.16 仅过 JVM 门禁，未做真机 TalkBack / 大字号走查。
- 第三方审计残余（v1.3.17）：本版续修 P3-11（今日跳过、全屏强提醒「已服用」后也撤销该槽位预排的升级重查 / snooze）、P3-12（`RunTally` 的 `record/abort/toReport` 加 `@Synchronized`）、P2-25 的体征空表单与可信区间仓储兜底（与 `VitalsSheet` 共用 `BodyLimits.vitalsOk`，血压收缩压须高于舒张压）、P2-26 的 v7→v8 带数据迁移测试与「JVM 测试 import android 必须声明 RobolectricRunner」守护测试、P3-19 的 PDF 用药频次映射收敛到 `MedFrequency`。**仍余**：P1-9 图表轴槽与部分非权重行、P1-13（关键链路行为测试）、P2-23 其余标题/截断、P2-24 detekt 基线、P2-25 大表面积重构、P2-26 CI/androidTest 接入、P3-9（BootReceiver WakeLock 10s 广播超时，属平台行为待确认）、P3-18（胶囊边界对比度、2.0x 固定环/序号圆重叠、深色粘性头，需设计/真机确认）、P3-20 拆真行为测试。v1.3.17 仅过 JVM 门禁，未做真机验收。
- 第三方审计残余（v1.3.18）：本版续修 P3-19 的体征判色三份重复（新增 `ui/theme/VitalTone.kt` 共享函数；`AdherenceTier.completionTier` 统一完成度档位；`FEVER_THRESHOLD` 引用 `ClinicalThresholds.FEVER_ALERT`；`nowIso()` 收敛到 `MedicationRepository` 同包顶层函数）、P3-18 的固定环/序号圆随 `fontScale` 放大与粘性头 `background`、P1-9 的 `TrendChart` X 轴槽按实测刻度高度与 `SmallTrendChart` 高度/轴宽、P2-23 的 `ScreenTopBar` heading 与 `SmallTrendChart` 标题 2 行 / `CheckupLabImaging` 结论省略号。**仍余**：P1-9 / P2-23 的其余非权重行；P1-13 关键链路行为测试；P2-24 detekt 基线；P2-25 God class 重构；P2-26 androidTest CI 接入；P3-9 BootReceiver WakeLock 超时（需平台确认）；P3-10 DST；P3-18 的 `outline/outlineVariant` 对比度（需设计确认）；P3-20 正则 Guard 拆真行为测试。v1.3.18 仅过 JVM 门禁，未做真机 TalkBack / 2.0× 字号 / 深色粘性头验收。
- 第三方审计残余（v1.3.19）：**订正（P1-10 漏记）**——P1-10 的「Token 层边缘配对」在 v1.3.16 的 CHANGELOG 与审查记录 §12 里写明「未改」，但 v1.3.17 / v1.3.18 的「仍余 / 未修」清单都漏掉了这一项（那两版不代表已修）。本版已修完：`StatusTone.accent()` 改按实际配色收敛，保证压在 M3 的十个 surface 角色 + 六个 tone 容器（去重后 15 块底色）上都 ≥ WCAG AA 4.5:1（浅底向黑 / 深底向白 1% 步进，凑到 4.55:1 即停；已达标原样返回）；`colors()` 的前景对拆成纯函数 `toneColors()`，取值未变；新增 `ToneContrastTest` 5 条钉住双主题整张矩阵（`verify-palette-contrast.ps1` 仍只校验 M3 的 18 对 `on*/container`，不覆盖本项）。P1-13 补首批关键链路行为测试：`ReminderReceiverTest` 9、`CheckInActionReceiverTest` 3、`SupplementReminderSchedulerBehaviorTest` 6、`NotificationHelperTest` 7、`EmergencyViewModelTest` 4（+ `ToneContrastTest` 5，合计 +34 条 / +6 测试类）。**仍余**：P1-13 的其余关键链路（备份 / 恢复 ViewModel、AI 导入、档案导入等）；P2-24 detekt 基线；P2-25 God class 重构；P2-26 androidTest CI 接入；P3-9 BootReceiver WakeLock 超时（需平台确认）；P3-10 DST；P3-18 的 `outline/outlineVariant` 对比度（需设计确认）；P3-20 正则 Guard 拆真行为测试；P1-9 / P2-23 的其余项。v1.3.19 仅过 JVM 门禁，未做真机验收。
- 口令泄露后的密钥轮换（2026-12-30 用户裁决）：P3-8 中「轮换 vault key 并重传远端备份」**不做**，不提供入口；怀疑口令泄露时不通过应用内轮换补救。
- 密钥域与恢复内存取舍（v1.3.15）：`VaultKeyStore.getOrCreate()` 删除后，新设备（vault key ABSENT）必须先显式「创建本机密钥」或从旧设备备份恢复（仅 v3 需要 key；v1/v2 仍可直接恢复）；「重置本机密钥」只允许 26 张用户数据表全空且无附件行（含软删）/ 本地文件时、经两次确认执行，不列知识种子 / 食谱模板 / 闹钟 / 备份台账（用户可能刚为确认空库做过一次备份）。P2-3 只是复用自校验时已解析的同一棵 `JSONObject`，解密出的明文 `String`、`payload.toString()` 生成的建库语句仍各有一份整树内存，并非流式解析，64 MiB 上限不变；附件上传 / 下载同样整块在内存中（未改）。
- 提醒补发宽限（v1.3.14）：P1-2 的 6 小时宽限窗（`CATCHUP_GRACE_HOURS`，自槽位原定时刻起算，同槽同日只补一次）与 P2-5 的 90 分钟跨日宽限（`TriggerGrace.WINDOW_MINUTES`）是工程取值（前者沿用 Zcode 建议的 6h），不是医学或系统标准。Direct Boot（LOCKED_BOOT_COMPLETED）未做：重启后的补发仍依赖 BOOT_COMPLETED 或回前台 `MainActivity.onResume` 触发的重排。

## 风险区测试（原「覆盖为零」，v1.3.6 已补齐）
- `restore()` 的失败注入分支 → `RestoreFailureInjectionTest`（5 条：主库写到一半触发器中止整次回滚、写回后摘要自证失败回滚、临时库写入阶段损坏改写为 `backup_err_engine_write_failed`、`MERGE_TABLES` 写回失败回滚）
- `webdav_config` 明文凭据迁移 → `BackupWebdavConfigMigrationTest`（7 条）
- 跨设备恢复 → `CrossDeviceRestoreTest`（2 条：设备 A 备份 → 设备 B 解密自校验并采纳密钥恢复；B 已有另一把密钥时任何写入前拒绝）
- 附件级联删除的磁盘分支 → `AttachmentCascadeDeleteTest`（4 条）
- `DateProvider` start/stop 广播 → `DateProviderTest`（8 条）
- 提醒接收 / 通知 / 补剂排程 / 紧急卡写路径（v1.3.19）→ `ReminderReceiverTest`（9 条）、`CheckInActionReceiverTest`（3 条）、`SupplementReminderSchedulerBehaviorTest`（6 条）、`NotificationHelperTest`（7 条）、`EmergencyViewModelTest`（4 条）
- 语义色 Token 对比度（v1.3.19）→ `ToneContrastTest`（5 条：双主题 × 6 个 tone × 15 块底色全部 ≥ AA，含审计点名的边缘配对）

## 发布流程（非代码知识）
- 用 annotated tag + `gh` CLI；本机需代理 `127.0.0.1:7897` 且 HTTP/1.1。
- release 构建必须有真实 keystore，除非显式设置 `ASHKB_ALLOW_DEBUG_SIGNING=1`（会直接被 `taskGraph.whenReady` 拦下）。
