package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.update.GitHubAppUpdater
import com.example.update.GitHubReleaseInfo
import com.example.update.UpdateCheckResult
import com.example.update.UpdateVersionComparator
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface InAppUpdateState {
    data object Idle : InAppUpdateState
    data object Checking : InAppUpdateState
    data object RepoNotConfigured : InAppUpdateState
    data class UpToDate(val currentVersion: String, val latestTag: String?) : InAppUpdateState
    data class Available(val release: GitHubReleaseInfo) : InAppUpdateState
    data class Downloading(
        val release: GitHubReleaseInfo,
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : InAppUpdateState
    data class ReadyToInstall(
        val release: GitHubReleaseInfo,
        val apkFile: File,
        val needsInstallPermission: Boolean
    ) : InAppUpdateState
    data class Error(val message: String, val release: GitHubReleaseInfo? = null) : InAppUpdateState
}

class UpdateViewModel(context: Context) : ViewModel() {

    private val updater = GitHubAppUpdater(context.applicationContext)

    private val _configuredRepo = MutableStateFlow(updater.getConfiguredRepo())
    val configuredRepo: StateFlow<String> = _configuredRepo.asStateFlow()

    private val _updateState = MutableStateFlow<InAppUpdateState>(InAppUpdateState.Idle)
    val updateState: StateFlow<InAppUpdateState> = _updateState.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _availableReleaseBanner = MutableStateFlow<GitHubReleaseInfo?>(null)
    val availableReleaseBanner: StateFlow<GitHubReleaseInfo?> = _availableReleaseBanner.asStateFlow()

    private var initialCheckDone = false
    private var downloadJob: Job? = null

    val currentVersionLabel: String = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"

    fun checkOnceOnAppLaunch() {
        if (initialCheckDone) return
        initialCheckDone = true
        if (_configuredRepo.value.isBlank()) return

        viewModelScope.launch {
            val result = updater.checkForUpdate()
            if (result is UpdateCheckResult.UpdateAvailable) {
                _availableReleaseBanner.value = result.release
                _updateState.value = InAppUpdateState.Available(result.release)
                _showUpdateDialog.value = true
            }
        }
    }

    fun openUpdateDialogAndCheck() {
        _showUpdateDialog.value = true
        val cur = _updateState.value
        if (cur is InAppUpdateState.Downloading || cur is InAppUpdateState.ReadyToInstall) {
            return
        }
        checkNow()
    }

    fun checkNow(repoOverride: String? = null) {
        viewModelScope.launch {
            _updateState.value = InAppUpdateState.Checking
            when (val result = updater.checkForUpdate(repoOverride)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _availableReleaseBanner.value = result.release
                    _updateState.value = InAppUpdateState.Available(result.release)
                }
                is UpdateCheckResult.UpToDate -> {
                    _availableReleaseBanner.value = null
                    _updateState.value = InAppUpdateState.UpToDate(result.currentVersion, result.latestTag)
                }
                is UpdateCheckResult.RepoNotConfigured -> {
                    _updateState.value = InAppUpdateState.RepoNotConfigured
                }
                is UpdateCheckResult.Error -> {
                    _updateState.value = InAppUpdateState.Error(result.message)
                }
            }
        }
    }

    fun saveGitHubRepoAndCheck(rawInput: String): String? {
        val normalized = updater.saveConfiguredRepo(rawInput)
            ?: return "Enter a valid GitHub repository like owner/repo or https://github.com/owner/repo."
        _configuredRepo.value = normalized
        checkNow(normalized)
        return null
    }

    fun startDownloadAndInstall(release: GitHubReleaseInfo) {
        if (downloadJob?.isActive == true) return
        downloadJob = viewModelScope.launch {
            _updateState.value = InAppUpdateState.Downloading(
                release = release,
                progress = 0.02f,
                downloadedBytes = 0L,
                totalBytes = release.apkSizeBytes
            )
            val result = updater.downloadApk(
                downloadUrl = release.apkDownloadUrl,
                expectedSizeBytes = release.apkSizeBytes
            ) { progress, downloaded, total ->
                _updateState.value = InAppUpdateState.Downloading(
                    release = release,
                    progress = progress,
                    downloadedBytes = downloaded,
                    totalBytes = total
                )
            }
            result.fold(
                onSuccess = { apkFile ->
                    val needsPerm = !updater.canInstallPackages()
                    _updateState.value = InAppUpdateState.ReadyToInstall(
                        release = release,
                        apkFile = apkFile,
                        needsInstallPermission = needsPerm
                    )
                    if (!needsPerm) {
                        updater.launchInAppInstall(apkFile).onFailure { err ->
                            _updateState.value = InAppUpdateState.Error(
                                err.message ?: "Unable to launch Android package installer.",
                                release = release
                            )
                        }
                    }
                },
                onFailure = { err ->
                    _updateState.value = InAppUpdateState.Error(
                        err.message ?: "APK download failed.",
                        release = release
                    )
                }
            )
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val banner = _availableReleaseBanner.value
        _updateState.value = if (banner != null) InAppUpdateState.Available(banner) else InAppUpdateState.Idle
    }

    fun onInstallPermissionResumeCheck() {
        val ready = _updateState.value as? InAppUpdateState.ReadyToInstall ?: return
        val needsPerm = !updater.canInstallPackages()
        if (!needsPerm && ready.needsInstallPermission) {
            _updateState.value = ready.copy(needsInstallPermission = false)
            updater.launchInAppInstall(ready.apkFile)
        }
    }

    fun triggerReadyInstall() {
        val ready = _updateState.value as? InAppUpdateState.ReadyToInstall ?: return
        if (!updater.canInstallPackages()) {
            _updateState.value = ready.copy(needsInstallPermission = true)
            return
        }
        updater.launchInAppInstall(ready.apkFile).onFailure { err ->
            _updateState.value = InAppUpdateState.Error(
                err.message ?: "Unable to launch package installer.",
                release = ready.release
            )
        }
    }

    fun unknownSourcesSettingsIntent() = updater.createUnknownSourcesSettingsIntent()

    fun dismissDialog() {
        _showUpdateDialog.value = false
    }

    fun normalizePreview(raw: String): String? = UpdateVersionComparator.normalizeRepoSlug(raw)
}
