package com.ashkb.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.ashkb.app.data.db.AppDatabase
import com.ashkb.app.reminder.DailyRescheduleAnchor
import com.ashkb.app.ui.AppShell
import com.ashkb.app.ui.theme.AshkbTheme
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A4：通知权限只请求一次——被拒后不再每次冷启动反复触发系统弹窗（可去系统设置自行开启）
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            val prefs = getSharedPreferences("app_prefs", MODE_PRIVATE)
            if (!prefs.getBoolean("notif_permission_asked", false)) {
                prefs.edit().putBoolean("notif_permission_asked", true).apply()
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        setContent {
            AshkbTheme {
                AppShell()
            }
        }
    }

    /**
     * v1.3.14（P1-1）：**每天第一次回到前台 → 补一次全量续排**。
     *
     * 每日续排锚点闹钟可能被厂商 ROM 清掉（自启动/省电策略），回前台再补一次是零成本双保险。
     * 共享 prefs 按日期节流：一天只在第一次 onResume 跑一次，不会每次切前台都全量重排。
     * 放在 appScope（IO）上执行，不阻塞主线程。
     */
    override fun onResume() {
        super.onResume()
        val today = LocalDate.now()
        if (!DailyRescheduleAnchor.claimResumeReschedule(this, today)) return
        val app = application as? AshkbApplication ?: return
        app.appScope.launch {
            runCatching {
                val db = AppDatabase.get(app)
                val meds = db.medicationDao().listActive()
                app.rescheduleAllChains(db, meds, today, LocalDateTime.now(), purgeGhostSlots = false)
            }.onFailure {
                CrashLogger.recordNonFatal(app, "回到前台每日续排失败", it)
            }
        }
    }
}
