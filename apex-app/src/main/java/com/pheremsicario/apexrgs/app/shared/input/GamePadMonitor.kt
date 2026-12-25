package com.pheremsicario.apexrgs.app.shared.input

import android.hardware.input.InputManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.job

/** Register before taking the initial snapshot. Collapse bursts of hotplug callbacks into one refresh. */
internal fun InputManager.deviceChanges(): Flow<Unit> =
    callbackFlow {
        val listener =
            object : InputManager.InputDeviceListener {
                override fun onInputDeviceAdded(deviceId: Int) {
                    trySend(Unit)
                }

                override fun onInputDeviceChanged(deviceId: Int) {
                    trySend(Unit)
                }

                override fun onInputDeviceRemoved(deviceId: Int) {
                    trySend(Unit)
                }
            }
        registerInputDeviceListener(listener, null)
        trySend(Unit)
        awaitClose { unregisterInputDeviceListener(listener) }
    }.conflate()

/** Clear the last snapshot when idle. A disconnected pad must not be replayed on the next launch. */
internal fun <T> Flow<T>.shareDeviceState(scope: CoroutineScope): Flow<T> =
    distinctUntilChanged()
        // WhileSubscribed clears replay only after the upstream listener finishes unregistering.
        // Ignore snapshots from a cancelled listener even if a new collector arrives during teardown.
        .map { currentCoroutineContext().job to it }
        .shareIn(scope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)
        .filterNot { (listener, _) -> listener.isCancelled }
        .map { (_, devices) -> devices }
