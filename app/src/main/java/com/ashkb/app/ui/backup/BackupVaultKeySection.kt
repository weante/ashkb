package com.ashkb.app.ui.backup

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ashkb.app.R
import com.ashkb.app.data.backup.VaultKeyStore
import com.ashkb.app.ui.components.SectionCard
import com.ashkb.app.ui.theme.Size
import com.ashkb.app.ui.theme.Spacing

/**
 * v1.3.15（P1-7）：本机附件密钥卡。
 *
 * 旧流程的隐式 `getOrCreate()` 会让新设备在第一次本机备份 / WebDAV 备份 / 恢复演练 /
 * 附件同步时悄悄生成一把新密钥，之后旧手机 v3 备份恢复被密钥域校验拦下，且无路可退。
 *
 * 这里把三个选择分开摆在用户面前：
 *  - ABSENT：明示「新设备请先恢复」；只有用户点「创建本机密钥」并确认才生成（全新开始）。
 *  - PRESENT / UNREADABLE：不提供换钥匙；仅当仓库层确认**空库且无任何附件**时，才显示
 *    「重置本机密钥」，并要连续两次确认（不可撤销、旧密钥本机备份将无法解开）。
 *  - null：密钥状态还在 IO 上读取，先不渲染，避免把「未知」误显示成「未创建」。
 */
@Composable
internal fun VaultKeySection(vm: BackupViewModel, busy: Boolean) {
    val state by vm.vaultKeyState.collectAsStateWithLifecycle()
    val resetAllowed by vm.vaultResetAllowed.collectAsStateWithLifecycle()
    val keyState = state ?: return
    var showInitConfirm by remember { mutableStateOf(false) }
    var resetStep by remember { mutableIntStateOf(0) }

    VaultKeyCard(
        keyState = keyState,
        resetAllowed = resetAllowed,
        busy = busy,
        onInit = { showInitConfirm = true },
        onReset = { resetStep = 1 },
    )
    if (showInitConfirm) {
        VaultKeyDialog(
            title = R.string.backup_vault_init_confirm_title,
            body = R.string.backup_vault_init_confirm_body,
            confirmLabel = R.string.backup_vault_init_button,
            busy = busy,
            onDismissRequest = { if (!busy) showInitConfirm = false },
            onConfirm = { showInitConfirm = false; vm.initializeVaultKey() },
            onDismiss = { showInitConfirm = false },
        )
    }
    when (resetStep) {
        1 -> VaultKeyDialog(
            title = R.string.backup_vault_reset_confirm1_title,
            body = R.string.backup_vault_reset_confirm1_body,
            confirmLabel = R.string.backup_vault_reset_action,
            busy = busy,
            onDismissRequest = { if (!busy) resetStep = 0 },
            onConfirm = { resetStep = 2 },
            onDismiss = { resetStep = 0 },
        )
        2 -> VaultKeyDialog(
            title = R.string.backup_vault_reset_confirm2_title,
            body = R.string.backup_vault_reset_confirm2_body,
            confirmLabel = R.string.backup_vault_reset_action,
            busy = busy,
            onDismissRequest = { if (!busy) resetStep = 0 },
            onConfirm = { resetStep = 0; vm.resetVaultKeyForFreshDevice() },
            onDismiss = { resetStep = 0 },
        )
    }
}

@Composable
private fun VaultKeyCard(
    keyState: VaultKeyStore.KeyState,
    resetAllowed: Boolean,
    busy: Boolean,
    onInit: () -> Unit,
    onReset: () -> Unit,
) {
    SectionCard(title = stringResource(R.string.backup_vault_title)) {
        Text(
            stringResource(
                when (keyState) {
                    VaultKeyStore.KeyState.ABSENT -> R.string.backup_vault_state_absent
                    VaultKeyStore.KeyState.PRESENT -> R.string.backup_vault_state_present
                    VaultKeyStore.KeyState.UNREADABLE -> R.string.backup_vault_state_unreadable
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = if (keyState == VaultKeyStore.KeyState.UNREADABLE) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        if (keyState == VaultKeyStore.KeyState.ABSENT) {
            Spacer(Modifier.height(Spacing.sm))
            OutlinedButton(
                onClick = onInit,
                enabled = !busy,
                modifier = Modifier.heightIn(min = Size.touchMin),
            ) { Text(stringResource(R.string.backup_vault_init_button)) }
        } else if (resetAllowed) {
            Spacer(Modifier.height(Spacing.sm))
            TextButton(
                onClick = onReset,
                enabled = !busy,
                modifier = Modifier.heightIn(min = Size.touchMin),
            ) { Text(stringResource(R.string.backup_vault_reset_button)) }
        }
    }
}

@Composable
private fun VaultKeyDialog(
    title: Int,
    body: Int,
    confirmLabel: Int,
    busy: Boolean,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(body)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !busy,
                modifier = Modifier.heightIn(min = Size.touchMin),
            ) { Text(stringResource(confirmLabel)) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier.heightIn(min = Size.touchMin),
            ) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}
