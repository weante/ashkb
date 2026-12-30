package com.ashkb.app.ui.checkup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import com.ashkb.app.AshkbApplication
import com.ashkb.app.R
import com.ashkb.app.data.entity.CheckupItem
import com.ashkb.app.data.entity.CheckupRecord
import com.ashkb.app.data.entity.CheckupType
import com.ashkb.app.data.entity.ImagingRecord
import com.ashkb.app.data.entity.LabResult
import com.ashkb.app.data.entity.VaccineRecord
import com.ashkb.app.data.repo.HealthRepository
import com.ashkb.app.data.repo.ReminderConfigRepository
import com.ashkb.app.domain.CheckupDeletion
import com.ashkb.app.domain.DateProvider
import com.ashkb.app.domain.ImagingImport
import com.ashkb.app.domain.ImportResult
import com.ashkb.app.domain.LabImport
import com.ashkb.app.reminder.CheckupReminderScheduler
import com.ashkb.app.ui.GlobalMessages
import com.ashkb.app.ui.ReminderNotice
import com.ashkb.app.ui.launchWrite
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CheckupViewModel(
    private val repo: HealthRepository,
    private val attachmentRepo: com.ashkb.app.data.repo.AttachmentRepository,
    private val backupRepo: com.ashkb.app.data.repo.BackupRepository,
    private val app: AshkbApplication,
    /** v1.0.86（批次 11）：全应用唯一的「今天」来源，取代此前的跨零点 ticker。 */
    private val dateProvider: DateProvider,
) : ViewModel() {
    /**
     * 语义与批次 10 完全一致：**今天**（`CheckupPrepCard` 据此算「下次复诊还有几天」）。
     *
     * v1.0.86（批次 11）：底层改为进程级日期流（系统跨日广播驱动）——原 ticker 走
     * `Handler.postDelayed`（uptimeMillis，深睡不计时），夜里跨零点不触发。
     *
     * v1.1.1（MEDIUM-4）：暴露成 **StateFlow 而不是 `get() = today.value`**。
     * 原来的写法只把日期流"读了一次"：UI 侧 `CheckupPrepCard(items, records, vm.date)` 里
     * `remember(items, records, today)` 的键在**跨零点后不会变**（日期不是可观察状态，组合不会
     * 因为日期变化而重跑），于是「还有 N 天」一直冻在前一天，直到 items/records 恰好有一次写入。
     * 现在 `date` 是可观察的，日期一变就重组、`remember` 的键跟着变。
     */
    val date: StateFlow<LocalDate> = dateProvider.today

    val checkupItems: StateFlow<List<CheckupItem>> = repo.observeCheckupItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val checkupRecords: StateFlow<List<CheckupRecord>> = repo.observeCheckupRecent(RECORDS_WINDOW)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * v1.0.87（批次 13）：某个复诊项目名下的记录——「项目」tab 点一行 →「记录」tab 只看它。
     *
     * 冷 Flow、由调用点 `remember(item)` 记住订阅（与 [labResultsFor] / [imagingFor] 同一约定：
     * 筛选状态在 UI 层记住，VM 不缓存列表）。窗口与未筛选列表一致，避免两条路径给出不同长度。
     */
    fun checkupRecordsForItem(item: CheckupItem): Flow<List<CheckupRecord>> =
        repo.observeCheckupByItem(item.id, item.name, RECORDS_WINDOW)

    val vaccineRecords: StateFlow<List<VaccineRecord>> = repo.observeVaccinesAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _labLimit = MutableStateFlow(100)
    val labLimit: StateFlow<Int> = _labLimit.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val labRecent: StateFlow<List<LabResult>> = _labLimit
        .flatMapLatest { repo.observeLabRecent(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * v1.0.87（批次 13）：化验**总条数**（健康页摘要「化验 N 项」的口径）。
     *
     * 与 [labRecent] 的区别是这一条的全部意义：`labRecent` 是**分页窗口**（初值 100，
     * 「加载更早」再加 100），窗口装满时它的长度恒等于窗口值——拿它当总数，数字会卡在 100
     * 不动，删掉几行也不变（维护者真机反馈）。总数只能由 COUNT(*) 给出。
     */
    val labTotal: StateFlow<Int> = repo.observeLabCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val imagingRecords: StateFlow<List<ImagingRecord>> = repo.observeImagingRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ---- 复诊项目 ----
    fun saveCheckupItem(item: CheckupItem) {
        launchWrite("CheckupViewModel.saveCheckupItem") { repo.saveCheckupItem(item) }
    }

    fun deactivateCheckupItem(id: String) {
        launchWrite("CheckupViewModel.deactivateCheckupItem") { repo.deactivateCheckupItem(id) }
    }

    // ---- C10 生物制剂筛查 / 续方节点一键种入 ----
    // 结果暴露 Int? 而非文案：本 VM 不持有 Context，文案由 UI 侧 stringResource 组装，
    // 语言区域切换时无需重建 VM 也能正确取词。
    private val _seedResult = MutableStateFlow<Int?>(null)
    val seedResult: StateFlow<Int?> = _seedResult.asStateFlow()

    /** 幂等种入结核 / 乙肝 / 丙肝筛查 + 生物制剂续方随访节点，结果为本次新增条数。 */
    fun seedBiologicScreening() {
        // 先清旧结果：连点按钮时不会残留上一次的"已添加 N 个节点"
        _seedResult.value = null
        launchWrite("CheckupViewModel.seedBiologicScreening") { _seedResult.value = repo.seedBiologicScreeningItems() }
    }

    /** UI 展示过结果后清空（本页退出时调用），避免下次进入看到过期文案。 */
    fun consumeSeedResult() {
        _seedResult.value = null
    }

    // ---- 复诊记录 ----
    fun saveCheckupRecord(record: CheckupRecord) {
        launchWrite(
            "CheckupViewModel.saveCheckupRecord",
            afterWrite = { rescheduleCheckupReminders() },
        ) {
            repo.saveCheckupRecord(record)
        }
    }

    /**
     * v1.0.80（批次 6）：删除复诊记录（**级联**删掉名下化验 / 影像 / 附件）。
     *
     * 删完必须重排提醒：复诊提醒是由记录的 `nextDate` 推出来的（见 [CheckupReminderScheduler]），
     * 记录没了而闹钟还在，用户会在「下次复诊日」收到一条指向已删记录的提醒——典型的派生数据没跟着重算。
     */
    fun deleteCheckupRecord(id: String) {
        launchWrite(
            "CheckupViewModel.deleteCheckupRecord",
            afterWrite = { rescheduleCheckupReminders() },
        ) {
            repo.deleteCheckupRecord(id)
        }
    }

    /** 删除确认框要报出的级联条数（打开确认框时查一次；失败返回 null，UI 保持确认按钮禁用）。 */
    suspend fun checkupDeletionCounts(id: String): CheckupDeletion.Counts? =
        runCatching { repo.checkupDeletionCounts(id) }.getOrNull()

    /**
     * 复诊提醒重排：增 / 改 / 删复诊记录后都要走这里。
     * 三条路径各写一遍必然漏改一处，而漏改的症状是「提醒与记录不一致」——从界面上看不出来。
     */
    private suspend fun rescheduleCheckupReminders() {
        // C05（缺陷工单）：闹钟重排是 binder 量级调用，整段放 IO。
        withContext(Dispatchers.IO) {
            val cfg = ReminderConfigRepository(app)
            val all = com.ashkb.app.data.db.AppDatabase.get(app).checkupRecordDao().listAll()
            if (cfg.checkupEnabled()) {
                // v1.2.11（缺陷工单 B09）：不再 `runCatching` 整段吞掉——复诊记录已存下，
                // 但提醒若没排上，用户必须当场知道（否则「记录在、提醒不来」只能靠猜）。
                val report = CheckupReminderScheduler.rescheduleAll(
                    app, all, date.value, LocalDateTime.now(),
                )
                ReminderNotice.postIfFailed(app, report)
            } else {
                CheckupReminderScheduler.cancelAllFuture(app, all)
            }
        }
    }

    // ---- 化验结果 ----
    // v1.0.28：不再在 VM 内缓存 StateFlow（原实现无界增长 + 非线程安全 + onCleared 不清理）。
    // 改为返回冷 Flow，由调用点 remember(record.id) 记住订阅——符合「状态在 UI 层记住」的 Compose 哲学，
    // 也保证同一条记录 Flow identity 稳定、切换记录时自动重订阅。
    fun labResultsFor(checkupId: String): Flow<List<LabResult>> =
        repo.observeLabByCheckup(checkupId)

    fun saveLabResult(result: LabResult) {
        launchWrite("CheckupViewModel.saveLabResult") { repo.saveLabResult(result) }
    }

    /**
     * v1.0.80（批次 6）：删除单条化验结果。
     * 无派生数据（`abnormal` 是这一行自己的字段、化验不产生警报），故不需要任何重算。
     */
    fun deleteLabResult(id: String) {
        launchWrite("CheckupViewModel.deleteLabResult") { repo.deleteLabResult(id) }
    }

    fun loadMoreLabs() {
        _labLimit.value += 100
    }

    // ---- v1.2.11（缺陷工单 B08）：AI 导入草稿 ----

    /**
     * 化验 / 影像两个入口的粘贴草稿。
     *
     * 存在常驻 ViewModel 而不是 sheet 的 `remember`：转屏 / sheet 重开都不丢，且**不进 Bundle**
     * （粘贴文本没有合理上界，塞 `rememberSaveable` 会撞 1 MB 事务上限）。状态机本身抽在
     * [AiImportDraftStore] 里，见那里的三条不变量与「为什么选 ViewModel」。
     */
    private val drafts = AiImportDraftStore()

    val labDraft: StateFlow<String> = drafts.labDraft
    val imagingDraft: StateFlow<String> = drafts.imagingDraft
    val labParsed: StateFlow<Boolean> = drafts.labParsed
    val imagingParsed: StateFlow<Boolean> = drafts.imagingParsed

    /**
     * 写入草稿；超过 [AiImportDraft.MAX_CHARS] 时**拒收并保留原草稿**。
     *
     * @return true = 已收下；false = 超限被拒（调用方据此提示用户，而不是静默截断——
     *   截断后的化验单解析出来会缺行，用户根本看不出少了什么）。
     */
    internal fun setDraft(kind: ImportKind, text: String): Boolean = drafts.setDraft(kind, text)

    /** 记下「这份草稿已解析」——旋转后据此重建预览。 */
    internal fun markParsed(kind: ImportKind) = drafts.markParsed(kind)

    /** 清空草稿（入库完成 / 用户主动放弃时调用）。 */
    internal fun clearDraft(kind: ImportKind) = drafts.clearDraft(kind)

    /**
     * v1.2.11（缺陷工单 B01）：导入后**必须告诉用户这次到底写没写**。
     *
     * 旧实现导入后弹「已导入 N 项」，用户把同一张报告粘两次会看到两条一模一样的成功提示，
     * 无从判断第二次是否重复；而真实情况是重复写了、数据翻倍。
     * 现在按 [ImportResult] 分两支回显，重复时明确说「此前已导入」。
     *
     * v1.2.15（外部 UI 审查 P0-2）：**必须兜住异常**。
     * 调用点（`CheckupLabImaging.kt` 的 `SheetSaveButton`）在起协程后立刻 `onDismiss()`，
     * 这里抛出去就是 `viewModelScope` 的默认处理器，Android 上等于进程终止——
     * 用户看到的是「点保存，App 直接没了」。而丢的正是他刚粘贴的报告原文。
     * 因此失败分支**不清草稿**：原文还在，重开 sheet 就能再来一次。
     * [CancellationException] 原样抛出（协程取消不是导入失败，和 `AlarmRegister` 同一口径）。
     */
    fun importLabReport(import: LabImport) {
        launchWrite("CheckupViewModel.importLabReport") {
            try {
                when (val result = repo.importLabReport(import)) {
                    is ImportResult.Imported -> GlobalMessages.post(
                        app.getString(R.string.lab_ai_import_done, result.count),
                    )
                    ImportResult.AlreadyImported -> GlobalMessages.post(
                        app.getString(R.string.lab_ai_import_duplicate),
                    )
                }
                // v1.2.11（缺陷工单 B08）：已入库就清草稿。两种结果都清——
                // 重复导入同样意味着「这份报告已经在库里了」，留着草稿只会让用户下次打开
                // sheet 又看到上次那份原文，误以为还有没保存的内容。
                clearDraft(ImportKind.LAB)
            } catch (e: CancellationException) {
                throw e
            } catch (expected: Exception) {
                // 不清草稿：这是用户唯一还能拿回原文的地方。
                GlobalMessages.post(app.getString(R.string.lab_ai_import_failed, expected.message ?: ""))
            }
        }
    }

    // ---- 影像记录（v1.0.4 AI 导入） ----
    fun saveImagingRecord(record: ImagingRecord) {
        launchWrite("CheckupViewModel.saveImagingRecord") { repo.saveImagingRecord(record) }
    }

    /** v1.0.80（批次 6）：删除单条影像记录（附件挂复诊记录，不挂影像，故无级联）。 */
    fun deleteImagingRecord(id: String) {
        launchWrite("CheckupViewModel.deleteImagingRecord") { repo.deleteImagingRecord(id) }
    }

    /** v1.2.11（缺陷工单 B01）：同 [importLabReport]，影像导入也要把「此前已导入」说清楚。 */
    fun importImagingReport(import: ImagingImport) {
        launchWrite("CheckupViewModel.importImagingReport") {
            try {
                when (repo.importImagingReport(import)) {
                    is ImportResult.Imported -> GlobalMessages.post(
                        app.getString(R.string.imaging_ai_import_done),
                    )
                    ImportResult.AlreadyImported -> GlobalMessages.post(
                        app.getString(R.string.imaging_ai_import_duplicate),
                    )
                }
                // v1.2.11（缺陷工单 B08）：同 [importLabReport]，已入库即清草稿。
                clearDraft(ImportKind.IMAGING)
            } catch (e: CancellationException) {
                throw e
            } catch (expected: Exception) {
                // v1.2.15（外部 UI 审查 P0-2）：同 [importLabReport]——抛出去就是进程终止。
                GlobalMessages.post(app.getString(R.string.imaging_ai_import_failed, expected.message ?: ""))
            }
        }
    }

    // ---- 疫苗记录 ----
    fun saveVaccineRecord(record: VaccineRecord) {
        launchWrite("CheckupViewModel.saveVaccineRecord") { repo.saveVaccineRecord(record) }
    }

    /**
     * v1.0.80（批次 6）：删除疫苗记录。
     * 仓库层会**重算**该接种日的活疫苗安全警报（当天还有别的活疫苗待确认时保留，见 repo 注释），
     * 故这里不需要额外处理。
     */
    fun deleteVaccineRecord(id: String) {
        launchWrite("CheckupViewModel.deleteVaccineRecord") { repo.deleteVaccineRecord(id) }
    }

    // ---- v10（B10）复诊附件归档：拍照 / 相册 / PDF ----
    val attachments: StateFlow<List<com.ashkb.app.data.entity.CheckupAttachment>> =
        attachmentRepo.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 某条复诊记录下的附件（冷 Flow，调用点 remember(id) 记住） */
    fun attachmentsFor(checkupId: String): Flow<List<com.ashkb.app.data.entity.CheckupAttachment>> =
        attachmentRepo.observeByCheckup(checkupId)

    /** 相机目标文件 + 其 content URI（交给 TakePicture 契约写入） */
    fun newCameraTarget(): Pair<java.io.File, android.net.Uri> = attachmentRepo.newCameraTarget()

    fun discardCameraFile(file: java.io.File) = attachmentRepo.discardCameraFile(file)

    /** 拍照成功后入库；返回 null = 失败（空文件 / 超限） */
    suspend fun registerCameraPhoto(
        file: java.io.File,
        checkupId: String?,
    ): com.ashkb.app.data.entity.CheckupAttachment? =
        attachmentRepo.registerCameraFile(file, checkupId)

    /** 相册图片 / PDF 导入；返回 null = 失败 */
    suspend fun importAttachment(
        uri: android.net.Uri,
        kind: String,
        checkupId: String?,
        displayName: String?,
    ): com.ashkb.app.data.entity.CheckupAttachment? =
        attachmentRepo.importFromUri(uri, kind, checkupId, displayName)

    fun deleteAttachment(attachment: com.ashkb.app.data.entity.CheckupAttachment) {
        launchWrite("CheckupViewModel.deleteAttachment") { attachmentRepo.delete(attachment) }
    }

    /** 供分享 / 外部查看的 content URI */
    fun attachmentUri(attachment: com.ashkb.app.data.entity.CheckupAttachment): android.net.Uri =
        attachmentRepo.uriOf(attachment)

    // ---- v11：化验 / 影像归属复诊记录（手动选择，不按日期自动猜） ----

    /** 把某一天的全部化验归属到复诊记录（null = 解除归属） */
    fun linkLabsByDate(date: String, checkupId: String?) {
        launchWrite("CheckupViewModel.linkLabsByDate") { repo.linkLabsByDate(date, checkupId) }
    }

    /** 把某条影像归属到复诊记录（null = 解除归属） */
    fun linkImaging(imagingId: String, checkupId: String?) {
        launchWrite("CheckupViewModel.linkImaging") { repo.linkImagingToCheckup(imagingId, checkupId) }
    }

    /** 改附件归属（null = 解除归属） */
    fun linkAttachment(attachmentId: String, checkupId: String?) {
        launchWrite("CheckupViewModel.linkAttachment") { attachmentRepo.linkToCheckup(attachmentId, checkupId) }
    }

    /** 某条复诊记录下的影像（冷 Flow，调用点 remember(id) 记住） */
    fun imagingFor(checkupId: String): Flow<List<ImagingRecord>> = repo.observeImagingByCheckup(checkupId)

    // ---- v12（v1.0.35）附件同步：本地缺失时按需从云端取回 ----

    /** 本地是否已有该附件文件（否则「查看」需先懒下载）。 */
    fun attachmentHasLocal(a: com.ashkb.app.data.entity.CheckupAttachment): Boolean =
        attachmentRepo.hasLocalFile(a)

    /** 附件同步开关（只读，用于列表状态标记）。 */
    fun attachmentSyncOn(): Boolean = backupRepo.attachmentSyncEnabled()

    /**
     * 懒下载：本地文件缺失且已有远端副本时按需取回并解密。
     * @return `null` = 本地已可用（原本就在 / 刚取回）；非 null = 失败原因对应的文案资源 id
     *   （v1.0.86 批次 11：超限与"云端没有"不再共用一句笼统提示）
     */
    suspend fun ensureAttachmentLocal(a: com.ashkb.app.data.entity.CheckupAttachment): Int? =
        backupRepo.downloadAttachmentIfMissing(a)

    companion object {
        /**
         * v1.0.87（批次 13）：复诊记录列表的窗口大小——未筛选与「按项目筛选」共用同一个值，
         * 否则同一批数据在两条路径下会给出不同的长度上限。
         */
        private const val RECORDS_WINDOW = 50

        val Factory: ViewModelProvider.Factory = androidx.lifecycle.viewmodel.viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as AshkbApplication
                CheckupViewModel(app.healthRepository, app.attachmentRepository, app.backupRepository, app, app.dateProvider)
            }
        }
    }
}
