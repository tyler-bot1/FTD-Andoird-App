package com.fullthrottlediag.app.core.bt.oem

import com.fullthrottlediag.app.core.bt.oem.db.OemPidDatabase
import timber.log.Timber

/**
 * Registry that picks an [OemPidProvider] for a given VIN.
 *
 * Lookup order:
 *  1. Narrow static overrides (e.g. MY09-14 Ford trucks)
 *  2. OBDb-derived PID database (data-driven, no Kotlin per vehicle)
 *  3. Static WMI-prefix providers (legacy fallback)
 *
 * Returns null when nothing matches — caller falls back to standard
 * mode-01-only polling.
 */
object OemProviderRegistry {

    private const val TAG = "OemRegistry"

    private val staticProviders: List<OemPidProvider> = listOf(
        GmEnhancedProvider,
        FordEnhancedProvider,
        BmwEnhancedProvider,
        VagEnhancedProvider,
        ToyotaEnhancedProvider,
        HondaEnhancedProvider,
        NissanEnhancedProvider,
        HyundaiKiaEnhancedProvider,
        ChryslerEnhancedProvider,
    )

    /**
     * Resolve the best [OemPidProvider] for a given VIN.
     *
     * @param vin       Full 17-character VIN (or at least 3 for WMI fallback).
     * @param make      Decoded make from NHTSA (e.g. "Ford", "Toyota"). Improves DB match.
     * @param model     Decoded model from NHTSA (e.g. "F-150", "Camry"). Improves DB match.
     * @param modelYear Decoded model year (e.g. 2018). Enables per-year command filtering.
     */
    fun forVin(
        vin: String?,
        make: String? = null,
        model: String? = null,
        modelYear: Int? = null,
    ): OemPidProvider? {
        if (vin.isNullOrBlank() || vin.length < 3) return null
        val wmi = vin.substring(0, 3).uppercase()

        // 1. Narrow static override — MY09-14 F-Series / Lincoln LT PCM profile.
        //    Also merge with OBDb dynamic data when make/model are available so
        //    all 93 PCM commands (engine RPM, coolant temp, cam position, oil
        //    pressure, etc.) are probed in addition to the hand-coded TCM set.
        if (FordPickupLegacy914EnhancedProvider.matchesVin(vin)) {
            val year2 = modelYear ?: northAmericanModelYearFromVin(vin)
            val obdbDynamic = if (make != null && model != null && year2 != null) {
                OemPidDatabase.lookup(make, model, year2)?.let { DynamicOemPidProvider(it) }
            } else null

            val provider: OemPidProvider = if (obdbDynamic != null) {
                // OBDb is primary (broader coverage, correct formulas for CGEA 1.2 PCM).
                // Legacy is secondary (adds TCM 7E1 DIDs, cat temps, fan duty, etc.).
                CompositeOemPidProvider(primary = obdbDynamic, secondary = FordPickupLegacy914EnhancedProvider)
            } else {
                FordPickupLegacy914EnhancedProvider
            }
            Timber.tag(TAG).i(
                "OEM provider: ${FordPickupLegacy914EnhancedProvider.displayName} " +
                "(OBDb merged=${obdbDynamic != null}, total PIDs=${provider.pids.size})"
            )
            return provider
        }

        // 2. OBDb-derived database (data-driven)
        val year = modelYear ?: northAmericanModelYearFromVin(vin)
        if (make != null && model != null && year != null) {
            val vehicleDef = OemPidDatabase.lookup(make, model, year)
            if (vehicleDef != null) {
                val dynamic = DynamicOemPidProvider(vehicleDef)
                // Merge with the static WMI provider (if any) so we get OBDb's broad PCM
                // coverage AND the hand-coded TCM/transmission DIDs in one pass.
                val staticMatch = staticProviders.firstOrNull { wmi in it.wmiPrefixes }
                val provider: OemPidProvider = if (staticMatch != null) {
                    CompositeOemPidProvider(primary = dynamic, secondary = staticMatch)
                } else {
                    dynamic
                }
                Timber.tag(TAG).i(
                    "OEM DB provider: ${provider.displayName} " +
                    "(${provider.pids.size} pids, ${vehicleDef.commands.size} OBDb commands)"
                )
                return provider
            }
        }

        // 3. Static WMI-prefix fallback
        val match = staticProviders.firstOrNull { wmi in it.wmiPrefixes }
        if (match != null) {
            Timber.tag(TAG).i("OEM static provider: ${match.displayName} (WMI=$wmi)")
        } else {
            Timber.tag(TAG).d("No OEM provider for WMI=$wmi — standard mode 01 only")
        }
        return match
    }

    fun all(): List<OemPidProvider> = staticProviders
}
