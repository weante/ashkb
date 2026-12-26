package com.ashkb.app.ui.wellness

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.1（C6-05）：补剂「撤销打卡 → 取消」必须把闹钟对齐回数据库当前状态的**接线守卫**
 * （纯静态扫描，随 `testDebugUnitTest` 一起跑）。
 *
 * ### 它挡的是哪一类错（本条来自维护者的真机事故）
 * 补剂打卡的那一刻就会把该时刻的闹钟撤下（v1.3.1 的 P1 修复改成**按槽位撤防**）。用户随后
 * 点「撤销打卡」、又在确认框里点「取消」——数据库一行没动，可闹钟还停在「已撤下」的状态：
 * 这一声提醒就再也不会响，直到下一次别的写操作顺手把它排回来。
 *
 * 修法（维护者选定的方案 2，成本最低）：**「取消」也触发一次重排**，让闹钟回到数据库
 * 描述的样子。重排本身是「全撤再按当前状态排」，幂等、重复调用不产生副作用。
 *
 * ### 为什么是静态扫描
 * 本模块没有 Compose UI 测试依赖（见 `SupplementSkipWiringTest` 的同类说明），
 * 「点取消会不会调重排」这件事无法用组合测试钉住，只能把主源码当文本断言。
 * 局限同样明说：它证明的是「代码里怎么写的」，不是「运行时真的这样」。
 *
 * ### 它具体锁住三件事
 * ① `DestructiveAction` 必须真的把 `onCancel` 接到**两个**退出路径上
 *    （`onDismissRequest` 与「取消」按钮）——只接一处，另一种关法就又漏了。
 * ② 补剂撤销那一处调用点必须传入 `onCancel`，而且指向 ViewModel 的重排入口。
 * ③ ViewModel 必须有一个**对外**的 `rescheduleSupplementAlarms()`，且它确实走既有重排逻辑，
 *    而不是自己另写一份（否则「全撤再排」的幂等口径会出现第二份实现）。
 */
class SupplementUndoCancelWiringTest {

    /** 主源码路径：单测工作目录是模块根（`app/`），两种布局都试一次（与其它静态守卫同款）。 */
    private val sourceRoot: File =
        listOf(File("src/main/java"), File("app/src/main/java")).firstOrNull { it.isDirectory }
            ?: error("未找到主源码目录（工作目录=${File(".").absolutePath}）")

    private fun source(relative: String): String {
        val f = File(sourceRoot, relative)
        assertTrue("主源码不存在：${f.path}", f.isFile)
        return f.readText()
    }

    private val forms get() = source("com/ashkb/app/ui/components/Forms.kt")
    private val wellnessScreen get() = source("com/ashkb/app/ui/wellness/WellnessScreen.kt")
    private val wellnessVm get() = source("com/ashkb/app/ui/wellness/WellnessViewModel.kt")

    @Test
    fun `DestructiveAction 取消时也会回调 onCancel`() {
        val src = forms

        assertTrue(
            "DestructiveAction 必须提供可选参数 onCancel（默认 null ＝旧行为不变）",
            src.contains("onCancel: (() -> Unit)? = null"),
        )
        assertEquals(
            "两条退出路径（点外部关闭 + 「取消」按钮）都必须调用 onCancel，缺一条就有一半关法漏掉重排",
            2,
            Regex("onCancel\\?\\.invoke\\(\\)").findAll(src).count(),
        )
        assertEquals(
            "确认按钮必须且只能调用一次 onConfirm（确认走的是破坏性动作，不该被这条改动带偏）",
            1,
            Regex("onConfirm\\(\\)").findAll(src).count(),
        )
    }

    @Test
    fun `补剂撤销的确认框把取消接到重排`() {
        val src = wellnessScreen

        assertTrue(
            "补剂撤销的 DestructiveAction 必须传 onCancel = onCancelUndo（否则点「取消」闹钟不恢复）",
            src.contains("onCancel = onCancelUndo,"),
        )
        assertTrue(
            "调用点必须把 onCancelUndo 接到 ViewModel 的重排入口",
            src.contains("onCancelUndo = { vm.rescheduleSupplementAlarms() },"),
        )
        assertTrue(
            "SupplementCardRow 必须声明 onCancelUndo 参数（透传到 DestructiveAction）",
            src.contains("onCancelUndo: (() -> Unit)? = null,"),
        )
    }

    @Test
    fun `ViewModel 提供对外重排入口且复用既有重排`() {
        val src = wellnessVm

        assertTrue(
            "WellnessViewModel 必须暴露 rescheduleSupplementAlarms()（UI 才能调用）",
            src.contains("fun rescheduleSupplementAlarms()"),
        )
        // 取该方法的方法体，断言它只是转调既有的私有重排，而不是另写一份「全撤再排」。
        val start = src.indexOf("fun rescheduleSupplementAlarms()")
        assertTrue("找不到 rescheduleSupplementAlarms 的定义", start >= 0)
        val body = src.substring(start, minOf(src.length, start + 400))
        assertTrue(
            "必须复用 rescheduleSupplementReminders()（重排口径只允许一份实现）",
            body.contains("rescheduleSupplementReminders()"),
        )
        assertTrue(
            "必须切到 viewModelScope（suspend 重排不能阻塞点击回调；v1.3.8 起统一经 launchWrite）",
            body.contains("launchWrite(") || body.contains("viewModelScope.launch"),
        )
    }
}
