package com.ashkb.app.ui.wellness

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import com.ashkb.app.AshkbApplication
import com.ashkb.app.data.entity.BodyMeasure
import com.ashkb.app.data.entity.DietProfile
import com.ashkb.app.data.entity.FoodAvoidItem
import com.ashkb.app.data.entity.Medication
import com.ashkb.app.data.entity.Supplement
import com.ashkb.app.data.entity.SupplementLog
import com.ashkb.app.data.entity.VaccineRecord
import com.ashkb.app.data.entity.Vitals
import com.ashkb.app.data.entity.WeightLog
import com.ashkb.app.data.repo.HealthRepository
import com.ashkb.app.data.repo.MedicationRepository
import com.ashkb.app.data.repo.nowIso
import com.ashkb.app.domain.AdherenceCalc
import com.ashkb.app.domain.SupplementBackfill
import com.ashkb.app.domain.DateProvider
import com.ashkb.app.domain.ScheduleCalc
import com.ashkb.app.domain.SupplementLogStatus
import com.ashkb.app.domain.toScheduleSpec
import com.ashkb.app.reminder.SupplementReminderScheduler
import com.ashkb.app.ui.ReminderNotice
import com.ashkb.app.ui.launchWrite
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class WellnessViewModel(
    private val repo: HealthRepository,
    /** v1.0.38（B11）：药单仓储——补剂「时间错开」提醒与合并时间表需要今日服药时刻 */
    private val medRepo: MedicationRepository,
    /** v1.0.86（批次 11）：全应用唯一的「今天」来源，取代此前的跨零点 ticker。 */
    private val dateProvider: DateProvider,
    /**
     * v1.2.4：补剂提醒重排需要 Context（AlarmManager / PendingIntent）。
     *
     * 为什么放在 VM 而不是仓储：既有依赖方向是 reminder → repo，仓储反向依赖提醒层会造成
     * 包级回环；而且既有范式就是 **ViewModel 调调度器**（`CheckupViewModel` / `ExerciseViewModel`
     * / `SymptomViewModel` / `TodayViewModel` / `MeViewModel` 都是这么做的）。
     */
    private val app: AshkbApplication,
) : ViewModel() {
    /**
     * 语义与批次 10 完全一致：**今天**（今日体征 / 体重 / 补剂记录流都相对它取窗口，
     * 写入时也用它当 `date`）。
     *
     * v1.0.86（批次 11）：底层改为进程级日期流（系统跨日广播驱动）——原 ticker 走
     * `Handler.postDelayed`（uptimeMillis，深睡不计时），夜里跨零点不触发。
     */
    private val dateStr: String get() = dateProvider.today.value.toString()

    /** 今日日期（与批次 10 同为公开 getter，语义不变：**今天**）。 */
    val date: java.time.LocalDate get() = dateProvider.today.value

    /**
     * 同上，但可观察：跨零点 / 改时区时 `DateProvider` 会推进，"今日时间表"这类按日过滤的
     * UI 必须收这个流，不能用一次性 getter（否则屏幕不重组就一直显示昨天的排程）。
     */
    val todayFlow: StateFlow<java.time.LocalDate> = dateProvider.today

    // ---- 观察 ----
    /** v10（C9）：体重目标区间取自档案，体重卡据此提示是否在区间内 */
    val profile: StateFlow<com.ashkb.app.data.entity.Profile?> = repo.observeProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val vitalsToday: StateFlow<Vitals?> = dateProvider.today.flatMapLatest { repo.observeVitals(it.toString()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val weightToday: StateFlow<WeightLog?> = dateProvider.today.flatMapLatest { repo.observeWeightToday(it.toString()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val weightRecent: StateFlow<List<WeightLog>> = repo.observeWeightRecent(30)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bodyMeasureLatest: StateFlow<BodyMeasure?> = repo.observeBodyMeasureLatest()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val supplements: StateFlow<List<Supplement>> = repo.observeSupplements()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val supplementLogsToday: StateFlow<List<SupplementLog>> = dateProvider.today.flatMapLatest { repo.observeSupplementLogs(it.toString()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** v1.0.38（B11）：在用药单（已归档过滤），供补剂错开提醒与合并时间表使用 */
    val medications: StateFlow<List<Medication>> = medRepo.observeMedications()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dietProfile: StateFlow<DietProfile?> = repo.observeDietProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val foodAvoidItems: StateFlow<List<FoodAvoidItem>> = repo.observeFoodAvoidAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ---- 体征 ----
    fun saveVitals(
        temperature: Double?,
        bpSys: Int?,
        bpDia: Int?,
        heartRate: Int?,
        notes: String?,
    ) {
        launchWrite("WellnessViewModel.saveVitals") {
            repo.saveVitals(
                Vitals(
                    id = "", date = dateStr, recordedAt = nowIso(),
                    temperature = temperature, bpSys = bpSys, bpDia = bpDia,
                    heartRate = heartRate, notes = notes,
                )
            )
        }
    }

    /** U4 删除今日体征（误录） */
    fun deleteVitalsToday() {
        launchWrite("WellnessViewModel.deleteVitalsToday") { vitalsToday.value?.let { repo.deleteVitals(it.id) } }
    }

    // ---- 体重 ----
    fun saveWeight(weightKg: Double, notes: String?) {
        launchWrite("WellnessViewModel.saveWeight") { repo.saveWeight(dateStr, weightKg, notes) }
    }

    /** U4 删除单条体重记录（误录） */
    fun deleteWeight(id: String) {
        launchWrite("WellnessViewModel.deleteWeight") { repo.deleteWeight(id) }
    }

    // ---- 身体指标 ----
    fun saveBodyMeasure(heightCm: Double?, waistCm: Double?, hipCm: Double?, bmi: Double?, notes: String?) {
        launchWrite("WellnessViewModel.saveBodyMeasure") {
            repo.saveBodyMeasure(
                BodyMeasure(
                    id = "", date = dateStr, recordedAt = nowIso(),
                    heightCm = heightCm, waistCm = waistCm, hipCm = hipCm,
                    bmi = bmi, notes = notes,
                )
            )
        }
    }

    /** U4 删除最新一条身体指标（误录） */
    fun deleteBodyMeasureLatest() {
        launchWrite("WellnessViewModel.deleteBodyMeasureLatest") { bodyMeasureLatest.value?.let { repo.deleteBodyMeasure(it.id) } }
    }

    // ---- 补剂 ----

    /**
     * v1.2.4：补剂提醒重排的**唯一入口**。
     *
     * 补剂的每一个会改变提醒的写操作（新增 / 编辑 / 归档 / 删除 / 打卡 / 撤销 / 删记录）都调它，
     * 于是「改了时刻但闹钟还是旧的」「打了卡却还在提醒」这两类不一致没有藏身处。
     *
     * 为什么不挂在仓储的写入里：见构造参数 [app] 的说明（依赖方向）。
     * `runCatching` 包住：提醒是附加能力，排不上不该让「保存补剂」本身失败。
     */
    private suspend fun rescheduleSupplementReminders() {
        // C05（缺陷工单）：重排是「补剂 × 7 天 × 时刻」量级的 AlarmManager binder 调用，
        // 整段放 IO；与 TodayViewModel.rescheduleSupplementReminders 同口径。
        //
        // v1.2.11（缺陷工单 B09）：不再 `runCatching` 整段吞掉——重排失败留档并提示用户
        // （补剂已存下，但提醒没排上）。成功路径一声不响。
        withContext(Dispatchers.IO) {
            val today = dateProvider.today.value
            val report = SupplementReminderScheduler.rescheduleAll(
                app,
                repo.listActiveSupplements(),
                SupplementReminderScheduler.settledOf(repo.supplementLogsOn(today.toString())),
                today,
                LocalDateTime.now(),
            )
            // v1.3.10（审查 B20）：与提醒同批物化补剂计划槽位（保存/归档/打卡/撤销后都走这里），
            // 于是报表的计划口径读得到行；幂等（IGNORE），且窗口与提醒完全一致。
            repo.refreshPlannedSupplementSlots(today)
            ReminderNotice.postIfFailed(app, report)
        }
    }

    /**
     * v1.3.1（C6-05）：把补剂提醒**对齐到数据库当前应有的状态**。
     *
     * 为什么需要一个对外的入口：补剂打卡的那一刻就被撤掉了该时刻的闹钟（v1.3.1 的 P1 修复
     * 按槽位撤防）。用户随后点「撤销打卡」、在确认框里又点「取消」——数据库没变，但闹钟
     * 已经停在「撤掉了」的状态。于是「取消」也得触发一次重排：闹钟回到数据库描述的样子，
     * 而不是靠下一次无关的写操作顺手带回来。
     *
     * 幂等：重排本身是「全撤再按当前状态排」，重复调用不产生副作用。
     */
    fun rescheduleSupplementAlarms() {
        launchWrite("WellnessViewModel.rescheduleSupplementAlarms") { rescheduleSupplementReminders() }
    }

    fun saveSupplement(supp: Supplement) {
        launchWrite("WellnessViewModel.saveSupplement") {
            repo.saveSupplement(supp)
            rescheduleSupplementReminders()
        }
    }

    fun archiveSupplement(id: String) {
        launchWrite("WellnessViewModel.archiveSupplement") {
            repo.archiveSupplement(id)
            rescheduleSupplementReminders()
        }
    }

    /**
     * v1.0.81（批次 7）：删除整个补剂条目。
     *
     * 语义边界（文案上必须与详情里的逐条删除区分开）：**连带删除它名下的全部服用记录**，
     * 理由与确认框报数口径见 `domain/SupplementDeletion`。
     */
    fun deleteSupplement(id: String) {
        launchWrite("WellnessViewModel.deleteSupplement") {
            repo.deleteSupplement(id)
            rescheduleSupplementReminders()
        }
    }

    /**
     * v1.0.81（批次 7）：删除整个补剂时，确认框要报出的「将一并删除的服用记录条数」。
     *
     * 打开确认框时查一次；失败返回 null，UI 据此**禁用确认按钮**——
     * 宁可让用户再点一次，也不能让他删掉自己还没看清条数的一批记录（与批次 6 的复诊删除同款）。
     */
    suspend fun supplementLogCount(id: String): Int? =
        runCatching { repo.countSupplementLogs(id) }.getOrNull()

    /**
     * U3 单个补剂的服用历史流（近 90 天）。
     *
     * v1.0.87（批次 12）：**已结算状态全取**（done / partial / skipped）——卡片新增「跳过」后，
     * 「哪天跳过了」和「哪天吃了」一样是补剂历史的一部分（口径同 `AdherenceCalc.SETTLED_STATUSES`）。
     */
    fun observeSupplementHistory(sup: Supplement) =
        repo.observeSupplementHistory(sup.id, sup.name)

    /** 补记历史服用第一步：该补剂在区间内缺失记录的日期（供补记弹层展示勾选项）。 */
    suspend fun backfillSupplementCandidates(sup: Supplement, from: LocalDate, to: LocalDate): List<SupplementBackfill.Candidate> =
        repo.candidatesForSupplementBackfill(sup, from, to)

    /** 补记历史服用第二步：提交勾选结果，写入记录。 */
    fun backfillSupplementLogs(sup: Supplement, from: LocalDate, to: LocalDate, entries: List<SupplementBackfill.Entry>) {
        launchWrite("WellnessViewModel.backfillSupplementLogs") { repo.backfillSupplementLogs(sup, from, to, entries) }
    }

    /**
     * v1.1.1（MEDIUM-6）：`takenAt` 的判据由裸字面量 `"done"` 改为 [AdherenceCalc.DONE]。
     *
     * 为什么这不是洁癖：本方法写错状态词不会编译失败，只会让 skipped 行**带上服用时刻**
     * （详情弹层于是把一次跳过描述成一次服用）。此前 `SupplementSkipWiringTest` 只扫
     * `WellnessScreen.kt` 与 `SupplementDetailSheet.kt`，**扫不到本文件**——写错了没有任何
     * 门会红。本批次把本文件也纳入该守卫的扫描范围，并把这里的字面量换成常量。
     *
     * v1.3.6：补剂打卡按槽位（`slotKey` 由卡片上的那一格给出；`null` = 整日格 / 无槽位）。
     *
     * 写库前把它换回该槽位的计划时刻（`scheduledTime`），与 `ScheduleCalc.slotsFor` 同源；
     * 槽位键本身原样落库，不再让仓库层按「离此刻最近」去猜。`slotKey == null` 时仍不绑定
     * （按需 / 不提醒的补剂本来就是整日一次）。
     */
    fun checkInSupplement(supp: Supplement, status: String, reason: String?, notes: String?, slotKey: String? = null) {
        val slot = slotKey?.let { key ->
            ScheduleCalc.slotsFor(supp.toScheduleSpec(), date).firstOrNull { it.key == key }
        }
        launchWrite("WellnessViewModel.checkInSupplement") {
            repo.checkInSupplement(
                SupplementLog(
                    id = "", date = dateStr, recordedAt = nowIso(),
                    supId = supp.id, supKey = supp.id, supName = supp.name,
                    doseSnapshot = supp.dose, scheduledTime = slot?.time, slotKey = slot?.key,
                    status = status, reason = reason,
                    takenAt = if (status == AdherenceCalc.DONE) nowIso() else null,
                    notes = notes,
                )
            )
            // v1.2.4：打卡后要把提醒重排一次。
            // v1.3.1（P1 修复）：重排只撤**被结算的那一剂**——其余时刻的闹钟照旧保留（以前是整天一起撤）。
            // v1.3.6：结算的是卡片上点的那一格（slotKey 已带）；仅整日格（slotKey == null）才由
            // `HealthRepository.checkInSupplement` 按「离此刻最近」绑定。
            rescheduleSupplementReminders()
        }
    }

    /**
     * v1.0.80（批次 6）：撤销今天的补剂打卡（误点）。
     *
     * v1.3.6：**按槽位撤销**（`slotKey` 为卡片上那一格；`null` = 整日格）。只删这一格覆盖到的行
     * （该槽位自己的行 + 覆盖所有槽位的整日行；整日格则只删整日行），不再把同一天别的槽位
     * 已记下的打卡一起抹掉——`SupplementLogStatus.undoCoversSlot` 是这条口径的唯一实现。
     *
     * 为什么还要连整日行一起删：`loggedForSlot` 把 `slotKey == null` 的行当作该补剂所有槽位的
     * 兜底记录（与提醒撤防同口径）；不删它的话撤销后胶囊仍然挂着，用户会以为撤销没生效。
     *
     * 删除会触发 `supplementLogsToday` 流重组：卡片按新状态立刻回到「未记录」那三按钮。
     */
    fun undoSupplementCheckIn(supp: Supplement, slotKey: String? = null) {
        launchWrite("WellnessViewModel.undoSupplementCheckIn") {
            supplementLogsToday.value
                .filter { it.supId == supp.id && SupplementLogStatus.undoCoversSlot(it.slotKey, slotKey) }
                .forEach { repo.deleteSupplementLog(it.id) }
            // v1.2.4：撤销打卡 → 该补剂今天又「没记过」了，剩余时刻的提醒要重新排上
            rescheduleSupplementReminders()
        }
    }

    /**
     * v1.0.81（批次 7）：在补剂详情里**只删这一条**服用记录（某一天记错了）。
     *
     * 与 [undoSupplementCheckIn] 的分工：那个只面向「今天」、且要删掉当天的**全部**行
     * （撤销打卡 = 回到未记录态，删一行救不回卡片上的「已服用」胶囊）；这里是用户在详情里
     * 指着某一行点删除，删的就是那一行——即使同一天因连点留下多行，其余行也不是他要删的。
     *
     * 无派生数据：补剂打卡不参与排程与警报，删完不需要重排提醒或重算警报。
     */
    fun deleteSupplementLog(id: String) {
        launchWrite("WellnessViewModel.deleteSupplementLog") {
            repo.deleteSupplementLog(id)
            // v1.2.4：删掉的是「某一天」的记录，只有删到今天的才影响提醒——重排是幂等的，不必再判
            rescheduleSupplementReminders()
        }
    }

    // ---- 饮食画像 ----
    fun saveDietProfile(profile: DietProfile) {
        launchWrite("WellnessViewModel.saveDietProfile") { repo.saveDietProfile(profile) }
    }

    /** U4 清除饮食画像（回到未设置态） */
    fun deleteDietProfile() {
        launchWrite("WellnessViewModel.deleteDietProfile") { repo.deleteDietProfile() }
    }

    // ---- 忌口清单 ----
    fun saveFoodAvoid(item: FoodAvoidItem) {
        launchWrite("WellnessViewModel.saveFoodAvoid") { repo.saveFoodAvoid(item) }
    }

    fun deleteFoodAvoid(id: String) {
        launchWrite("WellnessViewModel.deleteFoodAvoid") { repo.deleteFoodAvoid(id) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = androidx.lifecycle.viewmodel.viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as AshkbApplication
                WellnessViewModel(app.healthRepository, app.medicationRepository, app.dateProvider, app)
            }
        }
    }
}
