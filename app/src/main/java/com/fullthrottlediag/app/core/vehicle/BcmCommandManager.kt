package com.fullthrottlediag.app.core.vehicle

import com.fullthrottlediag.app.core.bt.ObdConnectionManager
import com.fullthrottlediag.app.core.debug.DebugNdjson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

private data class QueuedWork(
    val command: VehicleRawCommand,
    val continuation: CompletableDeferred<Result<VehicleCommandResult>>,
)

/**
 * FIFO queue for raw ELM/UDS-style lines with timeouts and optional response validation.
 * Serializes with the same [ObdConnectionManager.sendRawLine] path as live OBD polling.
 */
@Singleton
class BcmCommandManager @Inject constructor(
    private val connectionManager: ObdConnectionManager,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val channel = Channel<QueuedWork>(Channel.UNLIMITED)
    private val enqueueMutex = Mutex()

    private val pendingCount = AtomicInteger(0)
    private val _lastResult = MutableStateFlow<VehicleCommandResult?>(null)
    val lastResult: StateFlow<VehicleCommandResult?> = _lastResult.asStateFlow()

    private val _queueDepth = MutableStateFlow(0)
    val queueDepth: StateFlow<Int> = _queueDepth.asStateFlow()

    init {
        scope.launch {
            for (work in channel) {
                try {
                    processOne(work)
                } finally {
                    pendingCount.decrementAndGet()
                    _queueDepth.value = pendingCount.get()
                }
            }
        }
    }

    private suspend fun processOne(work: QueuedWork) {
        val start = System.currentTimeMillis()
        if (!connectionManager.isTransportConnected()) {
            // #region agent log
            DebugNdjson.log(
                location = "BcmCommandManager.kt:processOne",
                message = "transport_not_connected",
                hypothesisId = "H4",
                data = mapOf("lineCount" to work.command.lines.size),
            )
            // #endregion
            val err = VehicleCommandResult(
                success = false,
                responses = emptyList(),
                error = "OBD transport not connected",
                durationMs = System.currentTimeMillis() - start,
            )
            _lastResult.value = err
            work.continuation.complete(Result.failure(IllegalStateException(err.error)))
            return
        }

        val responses = mutableListOf<String>()
        for (line in work.command.lines) {
            val r = connectionManager.sendRawLine(line, work.command.timeoutMsPerLine)
            if (r == null) {
                val fail = VehicleCommandResult(
                    success = false,
                    responses = responses,
                    error = "Timeout or no response for: $line",
                    durationMs = System.currentTimeMillis() - start,
                )
                _lastResult.value = fail
                work.continuation.complete(Result.failure(IllegalStateException(fail.error)))
                return
            }
            responses.add(r)
        }

        if (!work.command.validate(responses)) {
            val fail = VehicleCommandResult(
                success = false,
                responses = responses,
                error = "Response validation failed",
                durationMs = System.currentTimeMillis() - start,
            )
            _lastResult.value = fail
            work.continuation.complete(Result.failure(IllegalStateException(fail.error)))
            return
        }

        val ok = VehicleCommandResult(
            success = true,
            responses = responses,
            error = null,
            durationMs = System.currentTimeMillis() - start,
        )
        _lastResult.value = ok
        work.continuation.complete(Result.success(ok))
    }

    /**
     * Enqueue command; suspends until processed (FIFO).
     */
    suspend fun enqueue(command: VehicleRawCommand): Result<VehicleCommandResult> = enqueueMutex.withLock {
        val deferred = CompletableDeferred<Result<VehicleCommandResult>>()
        pendingCount.incrementAndGet()
        _queueDepth.value = pendingCount.get()
        channel.send(QueuedWork(command, deferred))
        deferred.await()
    }
}
