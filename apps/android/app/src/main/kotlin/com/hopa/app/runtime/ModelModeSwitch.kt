package com.hopa.app.runtime

import com.hopa.stores.SettingsRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps Hopa usable when Wi-Fi is turned off.
 *
 * The configured cloud/LAN model cannot be called without Wi-Fi, so Steps falls
 * back to `graph`: the deterministic anchors and hand-written graphs keep
 * working (including the System anchor that turns Wi-Fi back on). The
 * model-capable mode that was active is saved in
 * [com.hopa.stores.AppSettings.stepSourceBeforeOffline] and restored when Wi-Fi
 * is on again. A manual Steps choice clears the saved mode, so the person's
 * explicit selection is never overwritten later.
 */
class ModelModeSwitch(
    private val settings: SettingsRepository,
    private val online: () -> Boolean,
) {
    private val lock = Mutex()

    /** Apply the current connectivity state to the stored Steps mode. */
    suspend fun reconcile() = lock.withLock {
        val connected = runCatching { online() }.getOrDefault(true)
        settings.update { current ->
            if (!connected) {
                when {
                    current.stepSource == GRAPH -> current
                    current.stepSourceBeforeOffline.isNotBlank() ->
                        current.copy(stepSource = GRAPH)
                    else -> current.copy(
                        stepSource = GRAPH,
                        stepSourceBeforeOffline = current.stepSource,
                    )
                }
            } else if (current.stepSourceBeforeOffline.isNotBlank()) {
                current.copy(
                    stepSource = current.stepSourceBeforeOffline,
                    stepSourceBeforeOffline = "",
                )
            } else {
                current
            }
        }
    }

    private companion object {
        const val GRAPH = "graph"
    }
}
