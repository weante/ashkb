package com.ashkb.app.ui.emergency

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import com.ashkb.app.AshkbApplication
import com.ashkb.app.R
import com.ashkb.app.data.entity.EmergencyContact
import com.ashkb.app.data.entity.EmergencyEvent
import com.ashkb.app.data.entity.EmergencyScene
import com.ashkb.app.data.entity.KbEntry
import com.ashkb.app.data.entity.Medication
import com.ashkb.app.data.repo.HealthRepository
import com.ashkb.app.data.repo.MedicationRepository
import com.ashkb.app.data.repo.ReportRepository
import com.ashkb.app.domain.DateProvider
import com.ashkb.app.ui.report.ReportPdfWriter
import com.ashkb.app.ui.launchWrite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

class EmergencyViewModel(
    context: Context,
    private val repo: HealthRepository,
    private val reports: ReportRepository,
    private val medicationRepo: MedicationRepository,
    /** v1.0.86（批次 11）：全应用唯一的「今天」来源，取代此前的跨零点 ticker。 */
    private val dateProvider: DateProvider,
) : ViewModel() {

    /** 只保留 Application Context，避免 ViewModel 长期持有 Activity。 */
    @android.annotation.SuppressLint("StaticFieldLeak") // Factory 恒传 Application/applicationContext
    private val app: Context = context.applicationContext

    /**
     * 跨零点日期流：紧急卡「当前用药」的在用判断依赖今天，不能冻结在首次组合时。
     *
     * v1.0.86（批次 11）：底层改为进程级日期流（系统跨日广播驱动）——语义不变，仍是「今天」；
     * 原 ticker 走 `Handler.postDelayed`（uptimeMillis，深睡不计时），夜里跨零点不触发。
     */
    val date: StateFlow<LocalDate> = dateProvider.today

    val contacts: StateFlow<List<EmergencyContact>> = repo.observeEmergencyContacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val events: StateFlow<List<EmergencyEvent>> = repo.observeEmergencyRecent(20)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val profile: StateFlow<com.ashkb.app.data.entity.Profile?> = repo.observeProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 在用药单——供紧急卡「当前用药」自动汇总（口径见 EmergencyMeds）。 */
    val meds: StateFlow<List<Medication>> = medicationRepo.observeMedications()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveContact(contact: EmergencyContact) {
        launchWrite("EmergencyViewModel.saveContact") { repo.saveContact(contact) }
    }

    /** v10（B2）：紧急卡场景下也能给知识条目写个人备注（与知识库同一列） */
    fun saveKbNote(id: String, note: String?) {
        launchWrite("EmergencyViewModel.saveKbNote") { repo.saveKbNote(id, note) }
    }

    fun deleteContact(id: String) {
        launchWrite("EmergencyViewModel.deleteContact") { repo.deleteContact(id) }
    }

    fun saveEmergencyEvent(event: EmergencyEvent) {
        launchWrite("EmergencyViewModel.saveEmergencyEvent") { repo.saveEmergencyEvent(event) }
    }

    /**
     * v1.0.80（批次 6）：删除一条紧急事件记录（误录）。
     * 无派生数据（事件不产生警报 / 提醒），也不需要重排任何排程。
     */
    fun deleteEmergencyEvent(id: String) {
        launchWrite("EmergencyViewModel.deleteEmergencyEvent") { repo.deleteEmergencyEvent(id) }
    }

    suspend fun emergencyCards(): List<KbEntry> = repo.kbByCategory("emergency")

    /**
     * 审核卡 C2-02：五张应急场景卡的**可观察**数据源（`null` = 尚未拿到首个结果，即加载中）。
     *
     * 旧入口 [emergencyCards] 是一次性查询，页面在 `LaunchedEffect(Unit)` 里只取一次。首装后立刻打开
     * 紧急卡页时，启动期的知识库种子导入（`AshkbApplication.onCreate` 里 `appScope.launch` 的
     * `importKbSeedIfNeeded`）可能还没写完，页面拿到空列表后不会再取——五张场景卡要退出重进才出现。
     * 改为 Room Flow 后种子一写入就自动重发。排序与旧查询同一条 SQL（`KbEntryDao.observeByCategory`）。
     */
    val emergencyCardsFlow: StateFlow<List<KbEntry>?> = repo.observeKbByCategory("emergency")
        .stateIn<List<KbEntry>?>(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** M7 紧急卡打印版 PDF（供急救人员参考，白底打印友好）。 */
    fun exportCardPdf(onReady: (Intent) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                // v1.3.16（P2-13）：读库与整份 PDF 渲染都走 IO，避免 ANR/卡主线程。
                val pdf = withContext(Dispatchers.IO) {
                    val card = reports.emergencyCard()
                    ReportPdfWriter.writeEmergencyCard(app, card)
                }
                val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", pdf)
                onReady(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, File(pdf.name).nameWithoutExtension)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                )
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                onError(app.getString(R.string.vm_emergency_pdf_failed, e.message))
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = androidx.lifecycle.viewmodel.viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as AshkbApplication
                EmergencyViewModel(
                    app.applicationContext,
                    app.healthRepository,
                    app.reportRepository,
                    app.medicationRepository,
                    app.dateProvider,
                )
            }
        }
    }
}
