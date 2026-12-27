package com.zykrave.yorune.data.local

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.onboardingDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "yorune_onboarding"
)

enum class SetupState {
    LOADING,
    SHOW_WELCOME,
    COMPLETED
}

/**
 * Pure decision logic for the first-launch welcome flow.
 *
 * - If a stored decision already exists, honor it directly.
 * - Otherwise, treat `firstInstallTime == lastUpdateTime` as a fresh install
 *   ([SetupState.SHOW_WELCOME]); any difference means an update from an older
 *   version ([SetupState.COMPLETED]).
 */
fun resolveInitialSetupState(
    storedCompleted: Boolean?,
    firstInstallTime: Long,
    lastUpdateTime: Long
): SetupState = when (storedCompleted) {
    true -> SetupState.COMPLETED
    false -> SetupState.SHOW_WELCOME
    null -> if (firstInstallTime == lastUpdateTime) {
        SetupState.SHOW_WELCOME
    } else {
        SetupState.COMPLETED
    }
}

/**
 * Stores onboarding state in its own DataStore file (`yorune_onboarding.preferences_pb`),
 * excluded from Android backup and device transfer in backup_rules.xml and data_extraction_rules.xml.
 */
class OnboardingStore(private val context: Context) {

    private val appContext = context.applicationContext

    suspend fun loadAndPersistInitialState(): SetupState {
        val prefs = appContext.onboardingDataStore.data.first()
        val stored = prefs[KEY_SETUP_COMPLETED]
        if (stored != null) {
            return if (stored) SetupState.COMPLETED else SetupState.SHOW_WELCOME
        }

        val (firstInstall, lastUpdate) = readInstallTimestamps()
        val resolved = resolveInitialSetupState(
            storedCompleted = null,
            firstInstallTime = firstInstall,
            lastUpdateTime = lastUpdate
        )
        // Persist the initial decision immediately so updating before finishing setup
        // does not lose the pending SHOW_WELCOME state.
        appContext.onboardingDataStore.edit { p ->
            if (p[KEY_SETUP_COMPLETED] == null) {
                p[KEY_SETUP_COMPLETED] = (resolved == SetupState.COMPLETED)
            }
        }
        return resolved
    }

    suspend fun markSetupCompleted() {
        appContext.onboardingDataStore.edit { p ->
            p[KEY_SETUP_COMPLETED] = true
        }
    }

    private fun readInstallTimestamps(): Pair<Long, Long> = runCatching {
        val pm = appContext.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(appContext.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(appContext.packageName, 0)
        }
        info.firstInstallTime to info.lastUpdateTime
    }.getOrDefault(0L to 1L) // Fail closed (treat as completed) if PackageInfo is unavailable

    companion object {
        const val DATASTORE_FILE_NAME = "yorune_onboarding.preferences_pb"
        private val KEY_SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
    }
}
