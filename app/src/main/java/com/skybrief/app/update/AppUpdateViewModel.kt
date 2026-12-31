package com.skybrief.app.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppUpdateUiState(
    val currentVersionName: String,
    val isCheckingManually: Boolean = false,
    val manualStatusMessage: String? = null,
    val isManualError: Boolean = false,
    val pendingDialogRelease: AppReleaseInfo? = null,
    val dismissedSessionTag: String? = null,
)

class AppUpdateViewModel(
    private val updateChecker: UpdateChecker,
    private val currentVersionName: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppUpdateUiState(currentVersionName = currentVersionName))
    val uiState: StateFlow<AppUpdateUiState> = _uiState.asStateFlow()

    private var hasRunStartupCheck = false
    private var checkJob: Job? = null

    fun checkSilentlyOnStartup() {
        if (hasRunStartupCheck) return
        hasRunStartupCheck = true
        viewModelScope.launch {
            val result = runCatching { updateChecker.checkForUpdate(currentVersionName) }
                .getOrDefault(UpdateCheckResult.Error)
            if (result is UpdateCheckResult.UpdateAvailable) {
                val normalizedTag = AppVersionComparator.normalize(result.release.tagName)
                val dismissed = _uiState.value.dismissedSessionTag
                if (dismissed != normalizedTag) {
                    _uiState.update { it.copy(pendingDialogRelease = result.release) }
                }
            }
            // Silent check intentionally does NOTHING when up-to-date or on error
        }
    }

    fun checkManually() {
        if (_uiState.value.isCheckingManually) return
        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingManually = true,
                    manualStatusMessage = null,
                    isManualError = false,
                )
            }
            val result = runCatching { updateChecker.checkForUpdate(currentVersionName) }
                .getOrDefault(UpdateCheckResult.Error)

            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            isCheckingManually = false,
                            manualStatusMessage = "發現新版本 ${result.release.displayVersion}",
                            isManualError = false,
                            pendingDialogRelease = result.release,
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    val displayCurrent = AppVersionComparator.formatDisplayVersion(currentVersionName)
                    _uiState.update {
                        it.copy(
                            isCheckingManually = false,
                            manualStatusMessage = "已是最新版本 $displayCurrent",
                            isManualError = false,
                        )
                    }
                }
                UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingManually = false,
                            manualStatusMessage = ERROR_MESSAGE,
                            isManualError = true,
                        )
                    }
                }
            }
        }
    }

    fun dismissUpdateDialogForSession() {
        _uiState.update { state ->
            val tagToDismiss = state.pendingDialogRelease?.tagName?.let {
                AppVersionComparator.normalize(it)
            } ?: state.dismissedSessionTag
            state.copy(
                pendingDialogRelease = null,
                dismissedSessionTag = tagToDismiss,
            )
        }
    }

    fun clearManualStatus() {
        _uiState.update { it.copy(manualStatusMessage = null, isManualError = false) }
    }

    companion object {
        const val ERROR_MESSAGE = "暫時檢查唔到更新，請遲啲再試"

        fun factory(
            updateChecker: UpdateChecker,
            currentVersionName: String,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AppUpdateViewModel(updateChecker, currentVersionName) as T
            }
        }
    }
}
