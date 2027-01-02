package com.ashkb.app.ui.emergency

import android.content.Context
import android.os.Looper
import com.ashkb.app.AshkbApplication
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.data.entity.EmergencyContact
import com.ashkb.app.data.entity.EmergencyEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * v1.3.19（P1-13）：[EmergencyViewModel] 的写路径行为测试（真实 Room + Robolectric）。
 *
 * 紧急卡是「离线也能看到」的东西：联系人新增、编辑、删除与事件记录必须真的落到
 * contacts / emergency_events 两张表，并经由 `contacts` / `events` 两条 StateFlow 回流到界面。
 * 此前这些方法只有静态护栏（launchWrite 的字符串扫描），没有一条行为测试。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AshkbApplication::class)
class EmergencyViewModelTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val db: AppDatabase get() = AppDatabase.get(ctx)

    @Before
    fun resetDbSingleton() {
        val field = AppDatabase::class.java.getDeclaredField("instance")
        field.isAccessible = true
        field.set(null, null)
    }

    @After
    fun cancelAppScope() {
        (ctx as? AshkbApplication)?.appScope?.cancel()
    }

    private fun app(): AshkbApplication = ctx as AshkbApplication

    private fun newViewModel(): EmergencyViewModel {
        runBlocking { app().startupJob?.join() }
        return EmergencyViewModel(
            ctx,
            app().healthRepository,
            app().reportRepository,
            app().medicationRepository,
            app().dateProvider,
        )
    }

    private fun <T> io(block: suspend () -> T): T = runBlocking(Dispatchers.IO) { block() }

    /**
     * 视图模型用 viewModelScope（Main.immediate）启动写协程；Robolectric 的暂停式主 Looper
     * 需要测试主动 idle 才会执行续体。这里边 idle 边轮询目标条件。
     */
    private fun awaitUntil(what: String, timeoutMs: Long = 20_000, cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            runCatching { Shadows.shadowOf(Looper.getMainLooper()).idle() }
            if (runCatching(cond).getOrDefault(false)) return
            Thread.sleep(25)
        }
        fail("等待超时：$what")
    }

    @Test
    fun saveContact_withBlankId_assignsId_andAppearsInContactsFlow() {
        val vm = newViewModel()
        val collector = CoroutineScope(Dispatchers.Default).launch { vm.contacts.collect { } }
        try {
            vm.saveContact(
                EmergencyContact(
                    id = "",
                    name = "张三",
                    relation = "配偶",
                    phone = "13800000000",
                    isEmergency = true,
                    createdAt = "",
                    updatedAt = "",
                )
            )

            awaitUntil("新建联系人应出现在 contacts StateFlow 中") {
                vm.contacts.value.any { it.name == "张三" }
            }
            val saved = vm.contacts.value.single { it.name == "张三" }
            assertTrue("应分配 ctc 前缀主键，实际=${saved.id}", saved.id.startsWith("ctc"))
            assertEquals("13800000000", saved.phone)
            assertEquals("配偶", saved.relation)
            assertTrue("新建联系人的 createdAt 应由仓库补上", saved.createdAt.isNotBlank() && saved.updatedAt.isNotBlank())
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun saveContact_withExistingId_updatesInsteadOfDuplicating() {
        val vm = newViewModel()
        val original = EmergencyContact(
            id = "ctc-existing",
            name = "李四",
            relation = "医生",
            phone = "021-00000000",
            createdAt = "2027-01-01T00:00:00",
            updatedAt = "2027-01-01T00:00:00",
        )
        io { db.contactDao().upsert(original) }

        vm.saveContact(original.copy(phone = "021-11111111", notes = "风湿科"))

        awaitUntil("编辑联系人应写回数据库") {
            io { db.contactDao().observeEmergency().first() }.single().phone == "021-11111111"
        }
        val all = io { db.contactDao().observeEmergency().first() }
        assertEquals("编辑不应多出一条联系人", 1, all.size)
        val updated = all.single()
        assertNotNull(updated.id)
        assertEquals("ctc-existing", updated.id)
        assertEquals("021-11111111", updated.phone)
        assertEquals("风湿科", updated.notes)
        assertEquals("createdAt 不应被改写", "2027-01-01T00:00:00", updated.createdAt)
    }

    @Test
    fun deleteContact_removesItFromDatabase() {
        val vm = newViewModel()
        io {
            db.contactDao().upsert(
                EmergencyContact(
                    id = "ctc-to-delete",
                    name = "待删联系人",
                    phone = "13900000000",
                    createdAt = "2027-01-01T00:00:00",
                    updatedAt = "2027-01-01T00:00:00",
                )
            )
        }
        assertEquals(1, io { db.contactDao().observeEmergency().first() }.size)

        vm.deleteContact("ctc-to-delete")

        awaitUntil("删除联系人后数据库应为空") {
            io { db.contactDao().observeEmergency().first() }.isEmpty()
        }
    }

    @Test
    fun saveEmergencyEvent_withBlankId_assignsId_andDeleteRemovesIt() {
        val vm = newViewModel()
        val collector = CoroutineScope(Dispatchers.Default).launch { vm.events.collect { } }
        try {
            vm.saveEmergencyEvent(
                EmergencyEvent(
                    id = "",
                    date = "2027-01-02",
                    recordedAt = "2027-01-02T08:00:00",
                    scene = "flare",
                    severity = "high",
                    symptoms = "关节痛加重",
                    outcome = "休息后缓解",
                )
            )

            awaitUntil("新建事件应出现在 events StateFlow 中") {
                vm.events.value.any { it.date == "2027-01-02" }
            }
            val saved = vm.events.value.single { it.date == "2027-01-02" }
            assertTrue("应分配 eev 前缀主键，实际=${saved.id}", saved.id.startsWith("eev"))
            assertEquals("flare", saved.scene)
            assertEquals("关节痛加重", saved.symptoms)

            vm.deleteEmergencyEvent(saved.id)

            awaitUntil("删除事件后 events StateFlow 应为空") {
                vm.events.value.isEmpty()
            }
            assertTrue(io { db.emergencyEventDao().observeRecent(20).first() }.isEmpty())
        } finally {
            collector.cancel()
        }
    }
}
