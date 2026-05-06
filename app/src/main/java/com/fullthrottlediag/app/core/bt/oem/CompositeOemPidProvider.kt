package com.fullthrottlediag.app.core.bt.oem

/**
 * Merges two [OemPidProvider]s into one unified PID list.
 *
 * [primary] (OBDb dynamic) PIDs come first.  [secondary] (static hand-coded)
 * PIDs are appended only when their [OemPid.oemKey] hasn't already been claimed
 * by the primary, so the OBDb definition wins on conflicts.
 *
 * This lets a single vehicle use both the broad OBDb PCM coverage AND the
 * battle-tested TCM/transmission DIDs from the static provider simultaneously,
 * without sending any DID twice.
 */
class CompositeOemPidProvider(
    private val primary: OemPidProvider,
    private val secondary: OemPidProvider,
) : OemPidProvider {

    override val makeFamily: String get() = primary.makeFamily
    override val displayName: String get() = "${primary.displayName}+${secondary.displayName}"
    override val wmiPrefixes: Set<String> get() = primary.wmiPrefixes + secondary.wmiPrefixes

    override val pids: List<OemPid> = buildList {
        val seen = mutableSetOf<String>()
        for (pid in primary.pids) {
            if (seen.add(pid.oemKey)) add(pid)
        }
        for (pid in secondary.pids) {
            if (seen.add(pid.oemKey)) add(pid)
        }
    }
}
