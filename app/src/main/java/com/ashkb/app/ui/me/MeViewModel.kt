package com.ashkb.app.ui.me

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import com.ashkb.app.AshkbApplication
import com.ashkb.app.data.entity.KbEntry
import com.ashkb.app.data.entity.Medication
import com.ashkb.app.data.entity.MedicationLog
import com.ashkb.app.data.entity.PlannedSlot
import com.ashkb.app.data.entity.Profile
import com.ashkb.app.data.repo.MedicationRepository
import com.ashkb.app.domain.AdherenceCalc
import com.ashkb.app.domain.MedicationBackfill
import com.ashkb.app.reminder.ReminderScheduler
import com.ashkb.app.ui.ReminderNotice
import com.ashkb.app.ui.launchWrite
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MeViewModel(private val app: Context, private val repo: MedicationRepository) : ViewModel() {

    val profile: StateFlow<Profile?> =
        repo.observeProfile().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val meds: StateFlow<List<Medication>> =
        repo.observeMedications().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveProfile(p: Profile) = launchWrite("MeViewModel.saveProfile") { repo.saveProfile(p) }

    /**
     * 保存药品（新增 / 编辑）并重排提醒。
     *
     * v1.0.80（批次 6）：**先按改动前的药单取消一次**再保存。
     *
     * 为什么非有这一步不可：闹钟的 request code 由「槽位（medId + slotKey + 槽位日期）+ 级数」派生，
     * 而槽位键就是服药时刻（`08:00` / `20:00`）。把时刻从 08:00 改成 20:00 之后，
     * 再用**新**药单去 `cancelAllFuture` 只能算出 20:00 那套码——**08:00 的旧闹钟谁也没取消**，
     * 它会继续在每天早上 8 点响，而那条药已经改成晚上了（幽灵提醒，且用户完全无从解释）。
     * 与 `stopMedication` 同款做法（那里也是先单独取消该药全部闹钟再重排）。
     */
    fun saveMedication(context: android.content.Context, med: Medication) =
        launchWrite("MeViewModel.saveMedication") {
        // C05（缺陷工单）：取消 / 重排都是「药 × 槽 × 3 次 binder」量级的 AlarmManager 调用，
        // 整段放 IO——保存药单是热路径，在主线程上会卡到可感知甚至 ANR。
        withContext(Dispatchers.IO) {
            val before = repo.medicationById(med.id)
            // v1.3.8（审查 B5）：**先落库、再取消旧闹钟**。原顺序（先取消旧闹钟再保存）一旦
            // `saveMedication` 抛异常（磁盘满 / 约束冲突），旧时刻的闹钟已经被取消、新药又没写进去
            // ——用户看到保存失败，连原来那条药的提醒也一起没了。现在保存失败时旧闹钟原样保留。
            // 保存成功后再按「改动前」的药单取消一次：槽位键是服药时刻，改成新时刻后
            // 用新药单只能算出新时刻的 request code（见上方 v1.0.80 注释），旧时刻必须用旧快照取消。
            repo.saveMedication(med)
            if (before != null) ReminderScheduler.cancelAllFuture(context, listOf(before))
            rescheduleReminders(context)
        }
    }

    fun stopMedication(context: android.content.Context, med: Medication, reason: String, note: String?) =
        launchWrite("MeViewModel.stopMedication") {
            // C05（缺陷工单）：同上，取消 + 重排整段放 IO。
            withContext(Dispatchers.IO) {
                repo.stopMedication(med, reason, note)
                // R6 治本：归档≠删除，rescheduleAll 只遍历活跃药、取消不到被停药的未来闹钟——
                // 先单独取消该药全部闹钟（slotsFor 不查归档标志，request code 仍可算对），再重排活跃药
                ReminderScheduler.cancelAllFuture(context, listOf(med))
                rescheduleReminders(context)
            }
        }

    /**
     * 重排提醒。v1.0.43：一并传入「今日已打卡槽位」——`rescheduleAll` 会重建今日未打卡槽位
     * 尚未到时的升级重查，若不传会让已打卡槽位也重建出无用的重查闹钟。
     */
    private suspend fun rescheduleReminders(context: android.content.Context) {
        // v1.0.73（P1-17）：整段移出主线程——重排是「药 × 槽 × 3 次 binder」量级
        // （约 8 天窗口），在保存药物/停药这条热路径上会造成可感知卡顿。
        withContext(Dispatchers.IO) {
            val list = com.ashkb.app.data.db.AppDatabase.get(context).medicationDao().listActive()
            val today = LocalDate.now()
            // v1.2.9（审查答复裁决项 2 = A）：传**已结算**集合（done / partial / skipped）——
            // 用户记过「部分完成 / 跳过」的槽位不该被重排重建升级重查。
            val report = ReminderScheduler.rescheduleAll(context, list, repo.settledSlotRefs(today))
            // v1.2.11（缺陷工单 B09）：本方法是工单点名的两处之一。药单已存下，但提醒若没排上，
            // 用户必须当场知道——否则「改了时刻、闹钟还是旧的」这类问题永远无从发现。
            ReminderNotice.postIfFailed(context, report)
            // v1.0.77（批次 3b）：与提醒同批物化计划槽位快照。改药单（改时刻 / 换频次 / 新增）与
            // 停药都走这里，新的计划从今天起就能被计划口径的完成度看见（停药时另有清理，见 repo）。
            val win = repo.plannedSlotWindow(today)
            repo.materializePlannedSlots(list, win.from, win.to)
        }
    }

    /** A3（v1.0.43）：按 id 直接查（不限于「在用」）——编辑页预填用，避免在 meds 流上无限等待 */
    suspend fun medicationById(id: String): Medication? = repo.medicationById(id)

    /** v1.0.48：某条药的用药记录流（近 90 天），药单点开查看流水 */
    fun observeLogsForMed(medId: String): Flow<List<MedicationLog>> = repo.observeLogsForMed(medId)

    /**
     * v1.0.77（批次 3b）：某条药近 [days] 天的**计划槽位快照**（弹层里与日志配对算计划口径完成度）。
     *
     * 与 [observeLogsForMed] 同为 90 天窗口、**同一个闭区间**（`[今天-(days-1), 今天]`）——
     * 两个列表窗口若不重合，算出来的「未记录」会凭空多出几天。
     *
     * 已滤掉**今天还没到点**的槽位（[AdherenceCalc.isDue]）：否则每天上午的完成度都会因为
     * 「晚上那剂还没到点」而假性掉一截，随当天陆续打卡再爬回来——那是噪声，不是依从率。
     */
    suspend fun plannedSlotsForMed(medId: String, days: Int): List<PlannedSlot> {
        val to = LocalDate.now()
        val now = LocalDateTime.now()
        return repo.plannedSlotsForMed(medId, to.minusDays((days - 1).toLong()), to)
            .filter { AdherenceCalc.isDue(it, now) }
    }

    /** v1.0.49：手动修正某条用药记录（药单「用药记录」弹层里改） */
    fun updateLog(log: MedicationLog, status: String, reason: String?, injSite: String?, notes: String?) =
        launchWrite("MeViewModel.updateLog") { repo.updateLog(log, status, reason, injSite, notes) }
    /** 补记历史用药第一步：该药在区间内按排期缺失的槛位（供补记弹层展示勾选项）。 */
    suspend fun backfillCandidates(med: Medication, from: LocalDate, to: LocalDate): List<MedicationBackfill.Candidate> =
        repo.candidatesForBackfill(med, from, to)

    /** 补记历史用药第二步：提交勾选结果，写入记录并补齐该区间的计划快照。 */
    fun backfillLogs(med: Medication, from: LocalDate, to: LocalDate, entries: List<MedicationBackfill.Entry>) {
        launchWrite("MeViewModel.backfillLogs") { repo.backfillLogs(med, from, to, entries) }
    }

    /** v1.0.48：已停用药品（含停药原因 / 生效日 / 备注），药单底部「已停用药品」折叠区 */
    val archivedMeds: StateFlow<List<MedicationRepository.ArchivedMedication>> =
        repo.observeArchivedMedications()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * v1.0.71：删除已停用药品（连带其打卡记录与变更记录）。
     *
     * 只在「已停用药品」折叠区提供入口；repo 侧对「仍在用」的药直接拒绝并**不做任何改动**
     * （返回 null），故这里无需再判一次。
     */
    fun deleteArchivedMedication(id: String) {
        launchWrite("MeViewModel.deleteArchivedMedication") { repo.deleteArchivedMedication(id) }
    }

    /** R03：新增药核对清单查询（suspend 由 UI 协程调用） */
    suspend fun interactionsFor(med: Medication): List<KbEntry> = repo.interactionsFor(med)

    companion object {
        val Factory: ViewModelProvider.Factory = androidx.lifecycle.viewmodel.viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as AshkbApplication
                MeViewModel(app, app.medicationRepository)
            }
        }
    }
}
