package com.fullthrottlediag.app.feature.hub

/**
 * Phase 6 (follow-up / stub) — per-vehicle [PidGroup] overrides.
 *
 * Today every group ships the same set of [PidGroup.pidKeys] regardless of vehicle
 * config. That's "good enough" — but a few rough edges:
 *  - The Misfire group lists 8 cylinders. On an I4 (4 cyl) the chart shows 4 empty
 *    rows; on a 6-cyl V it's 2 empty rows. Cosmetic but noisy.
 *  - The Turbo / Boost group is shown on naturally-aspirated vehicles where it can
 *    never light up. Tap = empty chart.
 *  - Hybrid-specific groups (HV battery temps, motor torque) aren't expressed at
 *    all yet.
 *
 * Until vehicle profile data flows down from the backend NHTSA decode (cylinder
 * count, induction type, drivetrain), the trim is best-effort heuristic. This
 * file is the planned home for that logic — kept as an empty pass-through for now
 * so callers can wire it up without a refactor when real per-vehicle data lands.
 *
 * Implementation sketch:
 *
 *  1. Add `vehicleProfile: VehicleProfile?` parameter (cylinder count, induction,
 *     drivetrain, presence of HV battery, transmission type).
 *  2. For Misfire group: `pidKeys.filter { !it.startsWith("misfireCyl") || cylNumOf(it) <= cylinderCount }`.
 *  3. For Boost group: omit entirely when `induction != "turbo" && induction != "supercharged"`.
 *  4. For Trans group: swap CVT vs step-AT pid sets when needed.
 *  5. For HEV: register a new HV_BATTERY group with motor torque, SOC, regen %.
 *
 * The backend already returns enough VIN decode info via `NhtsaVinRepository` to
 * source most of this — the missing piece is plumbing it into the hub view model
 * and threading the [VehicleProfile] through to [PidGroups.adjustForVehicle].
 */
data class VehicleProfile(
    val cylinderCount: Int? = null,        // 3, 4, 6, 8, 10, 12
    val induction: String? = null,          // "naturally_aspirated" | "turbo" | "supercharged" | "twin_turbo"
    val drivetrain: String? = null,         // "fwd" | "rwd" | "awd" | "4wd"
    val hasHybridBattery: Boolean = false,
    val transmissionType: String? = null,   // "manual" | "automatic" | "cvt" | "dct"
)

/**
 * Stub — returns the group untouched. Hook the real per-vehicle filter logic
 * here once [VehicleProfile] is plumbed through. Calling this everywhere we
 * surface a group today (chip row, suggestions, descriptors) keeps the wiring
 * in place so Phase 6 is a single-file change.
 */
fun PidGroup.adjustForVehicle(profile: VehicleProfile?): PidGroup = this
