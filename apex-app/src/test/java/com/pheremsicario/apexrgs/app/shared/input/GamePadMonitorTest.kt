package com.pheremsicario.apexrgs.app.shared.input

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class GamePadMonitorTest {
    @Test
    fun simultaneousObserversShareOneListenerAndRestartWithFreshData() =
        runBlocking {
            val scope = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                withTimeout(5000) {
                    var starts = 0
                    val stopped = CompletableDeferred<Unit>()
                    val ready = CompletableDeferred<Unit>()
                    val devices =
                        flow {
                            try {
                                emit(++starts)
                                awaitCancellation()
                            } finally {
                                stopped.complete(Unit)
                            }
                        }.shareDeviceState(scope)
                    val first = launch { devices.collect { ready.complete(Unit) } }
                    ready.await()
                    assertEquals(1, devices.first())
                    assertEquals(1, starts)
                    first.cancelAndJoin()
                    stopped.await()
                    assertEquals(2, devices.first())
                }
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun unchangedSnapshotsAreSuppressedButDisconnectStillArrives() =
        runBlocking {
            val scope = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                val devices =
                    flow {
                        emit(listOf(5))
                        emit(listOf(5))
                        emit(emptyList<Int>())
                    }.shareDeviceState(scope)
                val observed = withTimeout(5000) { devices.take(2).toList() }
                assertEquals(listOf(listOf(5), emptyList()), observed)
            } finally {
                scope.cancel()
            }
        }
}
