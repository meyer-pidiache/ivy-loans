package com.ivy.settings

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ivy.data.drive.DriveBackups
import com.ivy.data.drive.DriveHttpError
import com.ivy.data.drive.DrivePermissionRequired
import com.ivy.data.drive.DriveStatus
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.ui.R
import com.ivy.wallet.ui.theme.Gradient
import com.ivy.wallet.ui.theme.GradientIvy
import com.ivy.wallet.ui.theme.Gray
import com.ivy.wallet.ui.theme.White
import com.ivy.wallet.ui.theme.components.IvyButton
import com.ivy.wallet.ui.theme.components.IvySwitch
import com.ivy.wallet.ui.theme.modal.IvyModal
import com.ivy.wallet.ui.theme.modal.ModalTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

private enum class BackupConfirmation { RESTORE, KEEP_LOCAL }

@Suppress("LongMethod", "CyclomaticComplexMethod")
@Composable
fun BoxWithConstraintsScope.BackupsModal(
    visible: Boolean,
    dismiss: () -> Unit,
    drive: DriveBackups,
) {
    val state by drive.state.collectAsState()
    val scope = rememberCoroutineScope()
    var awaitingConsent by rememberSaveable { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmation by rememberSaveable { mutableStateOf<BackupConfirmation?>(null) }

    val linkError = stringResource(R.string.backups_link_error)
    val linkedSuccess = stringResource(R.string.backups_linked_success)
    val permissionCancelled = stringResource(R.string.backups_permission_cancelled)
    val needsPermissionMessage = stringResource(R.string.backups_needs_permission)
    val restoreError = stringResource(R.string.backups_restore_error)
    val restoredSuccess = stringResource(R.string.backups_restored_success)
    val saveError = stringResource(R.string.backups_save_error)
    val savedSuccess = stringResource(R.string.backups_saved_success)
    val scheduleError = stringResource(R.string.backups_schedule_error)
    val unlinkError = stringResource(R.string.backups_unlink_error)
    val unlinkedSuccess = stringResource(R.string.backups_unlinked_success)

    fun perform(failure: String, action: suspend () -> Unit) {
        if (working) return
        working = true
        message = null
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: DrivePermissionRequired) {
                drive.permissionRequired()
                message = needsPermissionMessage
            } catch (e: DriveHttpError) {
                message = failure
                if (e.code == 401 || e.code == 403) drive.permissionRequired()
            } catch (_: Exception) {
                message = failure
            } finally {
                working = false
            }
        }
    }

    val consent = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) {
        awaitingConsent = false
        val data = it.data
        if (it.resultCode == Activity.RESULT_OK && data != null) {
            perform(linkError) {
                drive.link(drive.resolveLink(data))
                message = linkedSuccess
            }
        } else {
            message = permissionCancelled
        }
    }

    val needsPermission = state.status == DriveStatus.NEEDS_PERMISSION
    val canAct = !working && !awaitingConsent

    IvyModal(
        id = remember { UUID.randomUUID() },
        visible = visible,
        dismiss = dismiss,
        PrimaryAction = { },
    ) {
        Spacer(Modifier.height(32.dp))

        ModalTitle(text = stringResource(R.string.backups))

        Spacer(Modifier.height(8.dp))

        Text(
            modifier = Modifier.padding(horizontal = 32.dp),
            text = stringResource(R.string.backups_description),
            style = UI.typo.nB2.style(
                color = Gray,
                fontWeight = FontWeight.Normal
            ).copy(fontSize = 14.sp)
        )

        Spacer(Modifier.height(24.dp))

        if (!state.linked || needsPermission) {
            if (needsPermission) {
                Text(
                    modifier = Modifier.padding(horizontal = 32.dp),
                    text = needsPermissionMessage,
                    style = UI.typo.b2.style(
                        color = UI.colors.pureInverse,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(Modifier.height(12.dp))
            }

            BackupButton(
                text = stringResource(
                    if (needsPermission) {
                        R.string.backups_relink_drive
                    } else {
                        R.string.backups_link_drive
                    }
                ),
                enabled = canAct,
                backgroundGradient = GradientIvy,
            ) {
                perform(linkError) {
                    val result = drive.requestLink()
                    if (result.hasResolution()) {
                        val pending = checkNotNull(result.pendingIntent)
                        consent.launch(IntentSenderRequest.Builder(pending).build())
                        awaitingConsent = true
                    } else {
                        drive.link(result)
                        message = linkedSuccess
                    }
                }
            }

            if (state.linked) {
                Spacer(Modifier.height(8.dp))

                BackupButton(
                    text = stringResource(R.string.backups_unlink),
                    enabled = canAct,
                    backgroundGradient = Gradient.solid(UI.colors.medium),
                    textColor = UI.colors.pureInverse,
                ) {
                    perform(unlinkError) {
                        drive.disconnect()
                        message = unlinkedSuccess
                    }
                }
            }
        } else {
            state.account?.let {
                Text(
                    modifier = Modifier.padding(horizontal = 32.dp),
                    text = stringResource(R.string.backups_linked_to, it),
                    style = UI.typo.b2.style(
                        color = UI.colors.pureInverse,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(Modifier.height(4.dp))
            }

            Text(
                modifier = Modifier.padding(horizontal = 32.dp),
                text = state.lastCopy?.let {
                    stringResource(R.string.backups_last_copy, formatDate(it))
                } ?: stringResource(R.string.backups_first_copy_pending),
                style = UI.typo.nB2.style(
                    color = Gray,
                    fontWeight = FontWeight.Normal
                ).copy(fontSize = 14.sp)
            )

            Spacer(Modifier.height(16.dp))

            if (state.status == DriveStatus.REVIEW_COPY) {
                Text(
                    modifier = Modifier.padding(horizontal = 32.dp),
                    text = stringResource(R.string.backups_review_copy),
                    style = UI.typo.b2.style(
                        color = UI.colors.pureInverse,
                        fontWeight = FontWeight.Bold
                    )
                )

                Spacer(Modifier.height(12.dp))

                BackupButton(
                    text = stringResource(R.string.backups_use_this_device),
                    enabled = canAct,
                    backgroundGradient = Gradient.solid(UI.colors.medium),
                    textColor = UI.colors.pureInverse,
                ) {
                    confirmation = BackupConfirmation.KEEP_LOCAL
                }

                Spacer(Modifier.height(8.dp))

                BackupButton(
                    text = stringResource(R.string.backups_restore),
                    enabled = canAct,
                    backgroundGradient = Gradient.solid(UI.colors.medium),
                    textColor = UI.colors.pureInverse,
                ) {
                    confirmation = BackupConfirmation.RESTORE
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        modifier = Modifier.weight(1f),
                        text = stringResource(R.string.backups_automatic),
                        style = UI.typo.b2.style(
                            color = UI.colors.pureInverse,
                            fontWeight = FontWeight.Bold
                        )
                    )

                    IvySwitch(enabled = state.automatic) {
                        if (canAct) {
                            perform(scheduleError) {
                                drive.setAutomatic(it)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                BackupButton(
                    text = stringResource(R.string.backups_now),
                    enabled = canAct,
                    backgroundGradient = GradientIvy,
                ) {
                    perform(saveError) {
                        drive.keepThisDevice()
                        message = savedSuccess
                    }
                }

                Spacer(Modifier.height(8.dp))

                BackupButton(
                    text = stringResource(R.string.backups_restore),
                    enabled = canAct,
                    backgroundGradient = Gradient.solid(UI.colors.medium),
                    textColor = UI.colors.pureInverse,
                ) {
                    confirmation = BackupConfirmation.RESTORE
                }
            }

            Spacer(Modifier.height(8.dp))

            BackupButton(
                text = stringResource(R.string.backups_unlink),
                enabled = canAct,
                backgroundGradient = Gradient.solid(UI.colors.medium),
                textColor = UI.colors.pureInverse,
            ) {
                perform(unlinkError) {
                    drive.disconnect()
                    message = unlinkedSuccess
                }
            }
        }

        if (working || awaitingConsent) {
            Spacer(Modifier.height(16.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
            }
        }

        message?.let {
            Spacer(Modifier.height(16.dp))
            Text(
                modifier = Modifier.padding(horizontal = 32.dp),
                text = it,
                style = UI.typo.b2.style(
                    color = UI.colors.pureInverse,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        Spacer(Modifier.height(24.dp))
    }

    confirmation?.let { action ->
        val restore = action == BackupConfirmation.RESTORE
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = {
                Text(
                    stringResource(
                        if (restore) {
                            R.string.backups_restore_question
                        } else {
                            R.string.backups_keep_question
                        }
                    )
                )
            },
            text = {
                Text(
                    stringResource(
                        if (restore) {
                            R.string.backups_restore_warning
                        } else {
                            R.string.backups_keep_warning
                        }
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmation = null
                    perform(if (restore) restoreError else saveError) {
                        if (restore) {
                            drive.restore()
                            message = restoredSuccess
                        } else {
                            drive.keepThisDevice()
                            message = savedSuccess
                        }
                    }
                }) {
                    Text(
                        text = stringResource(
                            if (restore) {
                                R.string.backups_restore_action
                            } else {
                                R.string.backups_keep_action
                            }
                        )
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmation = null }) {
                    Text(text = stringResource(R.string.backups_cancel))
                }
            },
        )
    }
}

@Composable
private fun BackupButton(
    text: String,
    enabled: Boolean,
    backgroundGradient: Gradient,
    textColor: Color = White,
    onClick: () -> Unit,
) {
    IvyButton(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        text = text,
        backgroundGradient = backgroundGradient,
        textStyle = UI.typo.b2.style(
            color = textColor,
            fontWeight = FontWeight.Bold
        ),
        enabled = enabled,
        wrapContentMode = false,
        onClick = onClick,
    )
}

private fun formatDate(instant: Instant): String =
    DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm")
        .withZone(ZoneId.systemDefault())
        .format(instant)
