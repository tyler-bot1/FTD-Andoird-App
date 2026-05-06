package com.fullthrottlediag.app.core.bt.oem

import com.fullthrottlediag.app.core.db.dao.OemPidSupportDao
import com.fullthrottlediag.app.core.db.entity.OemPidSupportEntity
import timber.log.Timber

/**
 * Bounded one-shot capability probe that tests which OEM DIDs respond
 * on the current vehicle before the live polling loop begins.
 *
 * The probe walks the active provider's PID list, sends each DID once,
 * classifies the response, and persists results so subsequent sessions
 * with the same VIN skip known-bad DIDs immediately.
 */
object CapabilityProbe {

    private const val TAG = "OemProbe"
    private const val MAX_PROBE_MS = 45_000L  // 135 DIDs × ~200ms = ~27s; 45s gives headroom

    private fun craForHeader(atsh: String): String? {
        val hex = atsh.removePrefix("ATSH").removePrefix("atsh").trim()
        if (hex.equals("7DF", ignoreCase = true)) return null
        val addr = hex.toIntOrNull(16) ?: return null
        return "ATCRA${"%03X".format(addr + 8)}"
    }

    data class ProbeResult(
        val verified: Set<String>,
        val rejected: Set<String>,
        val unknown: Set<String>,
        val durationMs: Long,
    )

    /**
     * Run the capability probe.
     *
     * @param provider      The active OEM PID provider.
     * @param vin           17-char VIN for persistence.
     * @param dao           Room DAO for persisting results (null = don't persist).
     * @param sendSequence  Closure that sends a list of AT/UDS commands **atomically**
     *                      (caller holds the adapter lock for the entire batch) and
     *                      returns the response to the **last** command in the list.
     *                      This prevents the poll loop from changing ATSH/ATCRA between
     *                      the header setup and the DID request.
     * @param priorRejects  OEM keys already marked rejected from a prior session.
     */
    suspend fun run(
        provider: OemPidProvider,
        vin: String,
        dao: OemPidSupportDao?,
        sendSequence: (List<String>) -> String?,
        priorRejects: Set<String> = emptySet(),
    ): ProbeResult {
        val start = System.currentTimeMillis()
        val verified = mutableSetOf<String>()
        val rejected = mutableSetOf<String>()
        val unknown = mutableSetOf<String>()
        val entities = mutableListOf<OemPidSupportEntity>()

        var lastHeader: String? = null
        var consecutiveNoData = 0

        for (pid in provider.pids) {
            if (System.currentTimeMillis() - start > MAX_PROBE_MS) {
                Timber.tag(TAG).w("Probe time-boxed at ${MAX_PROBE_MS}ms — ${provider.pids.size - verified.size - rejected.size} DIDs untested")
                break
            }

            if (pid.oemKey in priorRejects) {
                rejected.add(pid.oemKey)
                continue
            }

            val header = pid.commands.firstOrNull { it.startsWith("ATSH", ignoreCase = true) }
            val request = pid.commands.last()
            val did = if (request.length >= 6) request.drop(2) else request

            val batch = mutableListOf<String>()
            if (header != null && header != lastHeader) {
                batch.add(header)
                val cra = craForHeader(header)
                batch.add(cra ?: "ATAR")
                lastHeader = header
            }
            batch.add(request)

            val raw = sendSequence(batch)
            if (raw == null) {
                unknown.add(pid.oemKey)
                continue
            }

            val result = udsResultParse(raw, did)
            when (result) {
                is UdsResult.Ok -> {
                    consecutiveNoData = 0
                    verified.add(pid.oemKey)
                    entities.add(OemPidSupportEntity(vin, pid.oemKey, "verified"))
                    Timber.tag(TAG).d("Probe verified: ${pid.oemKey} did=$did hdr=$header")
                }
                is UdsResult.NegativeResponse -> {
                    consecutiveNoData = 0
                    if (result.isPermanentReject()) {
                        rejected.add(pid.oemKey)
                        entities.add(OemPidSupportEntity(vin, pid.oemKey, "rejected", nrc = result.nrc))
                        Timber.tag(TAG).d("Probe reject: ${pid.oemKey} NRC=${result.nrcName}")
                    } else {
                        unknown.add(pid.oemKey)
                        Timber.tag(TAG).d("Probe deferred: ${pid.oemKey} NRC=${result.nrcName}")
                    }
                }
                is UdsResult.NoData -> {
                    consecutiveNoData++
                    Timber.tag(TAG).d("Probe nodata: ${pid.oemKey} did=$did hdr=$header (cascade=$consecutiveNoData)")
                    if (consecutiveNoData >= 3) {
                        Timber.tag(TAG).w("Probe recovery: $consecutiveNoData consecutive NO DATA — resetting adapter")
                        sendSequence(listOf("ATSP0", "ATSH7DF", "ATAR"))
                        lastHeader = null
                        consecutiveNoData = 0
                    }
                    // NO DATA = ECU didn't answer; classify as unknown so the live
                    // poll loop can still try. Only NRC 0x31 is a definitive reject.
                    unknown.add(pid.oemKey)
                }
                else -> unknown.add(pid.oemKey)
            }
        }

        // Reset header to broadcast and clear CRA filter
        if (lastHeader != null) {
            sendSequence(listOf("ATSH7DF", "ATAR"))
        }

        val duration = System.currentTimeMillis() - start
        Timber.tag(TAG).i(
            "Probe complete for ${provider.displayName}: " +
            "${verified.size} verified, ${rejected.size} rejected, ${unknown.size} unknown " +
            "in ${duration}ms"
        )

        if (entities.isNotEmpty() && dao != null) {
            try {
                dao.upsert(entities)
                Timber.tag(TAG).d("Persisted ${entities.size} probe results for VIN=***${vin.takeLast(4)}")
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Failed to persist probe results")
            }
        }

        return ProbeResult(verified, rejected, unknown, duration)
    }
}
