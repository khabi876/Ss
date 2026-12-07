package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.icons.LucideIcons
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardWhite
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ErrorRedContainer
import com.example.ui.theme.LightBlue
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftSurfaceTint
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.InAppUpdateState
import com.example.ui.viewmodel.UpdateViewModel
import java.util.Locale

@Composable
fun AppUpdateDialog(
    updateState: InAppUpdateState,
    configuredRepo: String,
    currentVersionLabel: String,
    viewModel: UpdateViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var repoInput by remember(configuredRepo) { mutableStateOf(configuredRepo) }
    var repoError by remember { mutableStateOf<String?>(null) }
    var showRepoEditor by remember(updateState) {
        mutableStateOf(updateState is InAppUpdateState.RepoNotConfigured)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onInstallPermissionResumeCheck()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Dialog(onDismissRequest = {
        if (updateState !is InAppUpdateState.Downloading) onDismiss()
    }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("in_app_update_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = CardWhite,
            border = BorderStroke(1.dp, BorderSlate)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(shape = RoundedCornerShape(12.dp), color = LightBlue) {
                            Icon(
                                imageVector = LucideIcons.FileDown,
                                contentDescription = null,
                                tint = RoyalBlue,
                                modifier = Modifier.padding(10.dp).size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "GitHub App Updates",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Current: $currentVersionLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    if (updateState !is InAppUpdateState.Downloading) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(LucideIcons.X, contentDescription = "Close update dialog", tint = TextSecondary)
                        }
                    }
                }

                when (updateState) {
                    is InAppUpdateState.Checking -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = RoyalBlue, strokeWidth = 2.5.dp)
                            Text(
                                text = "Checking GitHub Releases for new APK...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }

                    is InAppUpdateState.Available -> {
                        val release = updateState.release
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = SoftSurfaceTint,
                            border = BorderStroke(1.dp, BorderSlate)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = release.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = NavyPrimary
                                    )
                                    if (release.apkSizeBytes > 0L) {
                                        Text(
                                            text = formatApkSize(release.apkSizeBytes),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RoyalBlue
                                        )
                                    }
                                }
                                Text(
                                    text = release.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        Button(
                            onClick = { viewModel.startDownloadAndInstall(release) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("download_install_update_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalBlue,
                                contentColor = CardWhite
                            )
                        ) {
                            Icon(LucideIcons.FileDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Download & Install Update")
                        }
                    }

                    is InAppUpdateState.Downloading -> {
                        val pct = (updateState.progress.coerceIn(0f, 1f) * 100f).toInt()
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Downloading ${updateState.release.tagName}...",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = RoyalBlue
                                )
                            }
                            LinearProgressIndicator(
                                progress = { updateState.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = RoyalBlue,
                                trackColor = LightBlue,
                                strokeCap = StrokeCap.Round
                            )
                            Text(
                                text = "${formatApkSize(updateState.downloadedBytes)} / ${formatApkSize(updateState.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            OutlinedButton(
                                onClick = viewModel::cancelDownload,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Cancel Download")
                            }
                        }
                    }

                    is InAppUpdateState.ReadyToInstall -> {
                        if (updateState.needsInstallPermission) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = LightBlue
                            ) {
                                Text(
                                    text = "APK downloaded! Allow 'Install unknown apps' once for Saqib Public High School to install updates directly inside the app.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NavyPrimary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(viewModel.unknownSourcesSettingsIntent())
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = CardWhite)
                            ) {
                                Text("Allow In-App Install Permission")
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SuccessGreenContainer
                            ) {
                                Text(
                                    text = "Update APK ready. Tap Install below if the system prompt did not open automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SuccessGreen,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Button(
                                onClick = viewModel::triggerReadyInstall,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = CardWhite)
                            ) {
                                Text("Install Update Now")
                            }
                        }
                    }

                    is InAppUpdateState.UpToDate -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = SuccessGreenContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(LucideIcons.CheckCircle2, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(20.dp))
                                Text(
                                    text = if (updateState.latestTag != null) {
                                        "You are on the latest version (${updateState.latestTag})."
                                    } else {
                                        "App is up to date (no newer GitHub APK release published yet)."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SuccessGreen
                                )
                            }
                        }
                    }

                    is InAppUpdateState.Error -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = ErrorRedContainer
                        ) {
                            Text(
                                text = updateState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = ErrorRed,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        if (updateState.release != null) {
                            Button(
                                onClick = { viewModel.startDownloadAndInstall(updateState.release) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = CardWhite)
                            ) {
                                Text("Retry Update Download")
                            }
                        }
                    }

                    InAppUpdateState.RepoNotConfigured, InAppUpdateState.Idle -> {
                        Text(
                            text = "Link your GitHub repository (e.g. username/Saqib-Public-High-School) to automatically check and install APK updates inside the app. APKs built by GitHub Actions link automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                if (showRepoEditor && updateState !is InAppUpdateState.Downloading) {
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = {
                            repoInput = it
                            repoError = null
                        },
                        label = { Text("GitHub Repository (owner/repo)") },
                        placeholder = { Text("e.g. khubaib/saqib-public-high-school") },
                        singleLine = true,
                        isError = repoError != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RoyalBlue,
                            unfocusedBorderColor = BorderSlate
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (repoError != null) {
                        Text(repoError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = ErrorRed)
                    }
                    Button(
                        onClick = {
                            repoError = viewModel.saveGitHubRepoAndCheck(repoInput)
                            if (repoError == null) showRepoEditor = false
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = CardWhite)
                    ) {
                        Text("Save Repo & Check for Updates")
                    }
                } else if (updateState !is InAppUpdateState.Downloading && updateState !is InAppUpdateState.Checking) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showRepoEditor = true }) {
                            Text(
                                text = if (configuredRepo.isBlank()) "Set GitHub Repo" else "Repo: $configuredRepo",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                        TextButton(onClick = { viewModel.checkNow() }) {
                            Text("Check Again", color = RoyalBlue)
                        }
                    }
                }
            }
        }
    }
}

private fun formatApkSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
