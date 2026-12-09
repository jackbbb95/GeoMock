package me.bogle.geomock.ui.checklist

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.bogle.geomock.location.MockLocationProviderManager
import me.bogle.geomock.location.MockLocationProviderState
import me.bogle.geomock.ui.checklist.SettingsConstants.EXTRA_FRAGMENT_ARG_KEY
import me.bogle.geomock.ui.checklist.SettingsConstants.EXTRA_MOCK_LOCATION_APP
import me.bogle.geomock.ui.checklist.SettingsConstants.EXTRA_SHOW_FRAGMENT_ARGUMENTS
import timber.log.Timber
import javax.inject.Inject


@HiltViewModel
class ChecklistViewModel @Inject constructor(
    private val mockLocationProviderManager: MockLocationProviderManager
) : ViewModel() {

    private val _uiState = MutableStateFlow<ChecklistState>(ChecklistState.Loading)
    val uiState: StateFlow<ChecklistState> = _uiState
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ChecklistState.Loading
        )

    private var startupCheckJob: Job? = null

    fun performStartupCheck(context: Context) {
        // A new check supersedes any that is still running, so a slow, outdated result can't
        // overwrite a newer one (e.g. when returning from the developer settings)
        startupCheckJob?.cancel()
        startupCheckJob = viewModelScope.launch {
            _uiState.update { ChecklistState.Loading }

            val hasFineLocationPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

            // Developer options cannot be detected: since Android 17
            // Settings.Global.DEVELOPMENT_SETTINGS_ENABLED is @Readable(redactedValue = "0") and
            // always reads 0 for third-party apps. Selecting GeoMock as the mock location app
            // requires them, so the app-op below stands in for both steps and the dialog can
            // still complete.

            // Minimum load time
            delay(1000)

            val isSetAsMockLocationProvider =
                mockLocationProviderManager.checkMockLocationProviderState() == MockLocationProviderState.IsSetAsMockLocationProvider

            val state = ChecklistState.Incomplete(
                permissionsItem = ChecklistItem(
                    type = ChecklistItemType.PERMISSIONS,
                    description = "Location permissions are required",
                    completionState = if (hasFineLocationPermission) ChecklistItemState.COMPLETE else ChecklistItemState.INCOMPLETE
                ),
                mockLocationProviderItem = ChecklistItem(
                    type = ChecklistItemType.MOCK_LOCATION_PROVIDER,
                    description = "Developer options must be on and GeoMock chosen as the mock location app",
                    completionState = when {
                        !hasFineLocationPermission -> ChecklistItemState.LOCKED
                        isSetAsMockLocationProvider -> ChecklistItemState.COMPLETE
                        else -> ChecklistItemState.INCOMPLETE
                    }
                )
            )

            reduceState(state)
        }
    }

    fun handleChecklistItemAction(
        context: Context,
        checklistItemType: ChecklistItemType,
        onRequestPermissions: () -> Unit
    ) {
        when (checklistItemType) {
            ChecklistItemType.PERMISSIONS -> handleAskingForPermissions(onRequestPermissions)
            ChecklistItemType.MOCK_LOCATION_PROVIDER -> handleSettingMockLocationProvider(context)
        }
    }

    private fun handleAskingForPermissions(onRequestPermissions: () -> Unit) {
        viewModelScope.launch {
            (_uiState.value as? ChecklistState.Incomplete)?.let { current ->
                reduceState(
                    newState = current.copy(
                        permissionsItem = current.permissionsItem.copy(
                            completionState = ChecklistItemState.IN_PROGRESS
                        )
                    )
                )

                onRequestPermissions()

                // New state will be reduced in ON_RESUME
            }
        }
    }

    private fun handleSettingMockLocationProvider(context: Context) {
        viewModelScope.launch {
            (_uiState.value as? ChecklistState.Incomplete)?.let { current ->
                reduceState(
                    newState = current.copy(
                        mockLocationProviderItem = current.mockLocationProviderItem.copy(
                            completionState = ChecklistItemState.IN_PROGRESS
                        )
                    )
                )

                val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                    val bundle = bundleOf(EXTRA_FRAGMENT_ARG_KEY to EXTRA_MOCK_LOCATION_APP)
                    putExtra(EXTRA_SHOW_FRAGMENT_ARGUMENTS, bundle)
                }

                context.startActivitySafely(intent)

                // New state will be reduced in ON_RESUME
            }
        }
    }

    private fun reduceState(newState: ChecklistState.Incomplete) {
        _uiState.update {
            if (
                newState.permissionsItem.completionState == ChecklistItemState.COMPLETE &&
                newState.mockLocationProviderItem.completionState == ChecklistItemState.COMPLETE

            ) {
                ChecklistState.Complete
            } else {
                newState
            }
        }
    }
}

/**
 * Opens a Settings screen, tolerating devices that do not expose one (restricted profiles and
 * some OEM builds). Otherwise the ActivityNotFoundException surfaced from viewModelScope and
 * killed the app.
 */
private fun Context.startActivitySafely(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Timber.e(e, "No activity found to handle ${intent.action}")
    }
}

sealed interface ChecklistState {
    data object Loading : ChecklistState
    data class Incomplete(
        val permissionsItem: ChecklistItem,
        val mockLocationProviderItem: ChecklistItem
    ) : ChecklistState

    data object Complete : ChecklistState
}

data class ChecklistItem(
    val type: ChecklistItemType,
    val description: String,
    val completionState: ChecklistItemState = ChecklistItemState.INCOMPLETE
)

enum class ChecklistItemType {
    PERMISSIONS, MOCK_LOCATION_PROVIDER
}

enum class ChecklistItemState {
    INCOMPLETE, IN_PROGRESS, LOCKED, COMPLETE
}

private object SettingsConstants {
    const val EXTRA_FRAGMENT_ARG_KEY = ":settings:fragment_args_key"
    const val EXTRA_SHOW_FRAGMENT_ARGUMENTS = ":settings:show_fragment_args"

    const val EXTRA_MOCK_LOCATION_APP = "mock_location_app"
}
