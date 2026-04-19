package com.fullthrottlediag.app.core.uds

/**
 * ISO 14229-1 §A.1 Negative Response Code (NRC) table.
 *
 * The technician copy is intentionally written for someone with their head
 * under a hood, not a protocol specialist — "Security access denied" beats
 * "0x33 NRC" in a shop. [hint] gives an actionable next step where one is
 * obvious; null means "we honestly don't know what to suggest".
 */
enum class NegativeResponseCode(
    val code: Int,
    val tag: String,
    val technicianCopy: String,
    val hint: String? = null,
) {
    GeneralReject(0x10, "GENERAL_REJECT", "ECU rejected the request without giving a specific reason.", "Try the procedure again. If it keeps failing, the ECU may need to be in a specific session level."),
    ServiceNotSupported(0x11, "SERVICE_NOT_SUPPORTED", "This ECU doesn't support the diagnostic service used by this procedure.", "Confirm the procedure script targets the correct ECU for this vehicle."),
    SubFunctionNotSupported(0x12, "SUBFUNCTION_NOT_SUPPORTED", "ECU doesn't support this variant of the service.", "Procedure script may need to be updated for this model year."),
    IncorrectMessageLengthOrFormat(0x13, "INCORRECT_LENGTH", "Request message length is wrong for what the ECU expects.", "Re-check the procedure script byte count."),
    ResponseTooLong(0x14, "RESPONSE_TOO_LONG", "ECU's response wouldn't fit in a single frame.", null),
    BusyRepeatRequest(0x21, "BUSY_REPEAT", "ECU is busy. Try again in a moment.", "Wait 2 seconds and re-run."),
    ConditionsNotCorrect(0x22, "CONDITIONS_NOT_CORRECT", "Vehicle is not in the right state for this procedure.", "Re-check prerequisites: ignition position, engine off/on, vehicle stopped, parking brake."),
    RequestSequenceError(0x24, "REQUEST_SEQUENCE_ERROR", "Steps are out of order — usually a missing SecurityAccess unlock.", "Procedure must run start-to-finish; do not abort and resume mid-sequence."),
    NoResponseFromSubnetComponent(0x25, "NO_SUBNET_RESPONSE", "Target sub-module didn't reply on its private network.", "Check sub-bus wiring (MS-CAN / SW-CAN / LIN)."),
    FailurePreventsExecution(0x26, "FAILURE_PREVENTS_EXEC", "Active fault on the target system blocks this procedure.", "Clear DTCs on the affected module first, then retry."),
    RequestOutOfRange(0x31, "REQUEST_OUT_OF_RANGE", "Identifier or parameter is not valid for this ECU.", "Procedure script DID may be wrong for this model year."),
    SecurityAccessDenied(0x33, "SECURITY_ACCESS_DENIED", "ECU requires a SecurityAccess unlock that was not granted.", "Procedure needs a seed/key recipe for this OEM. Check that the recipe is published."),
    InvalidKey(0x35, "INVALID_KEY", "Wrong SecurityAccess key — seed/key calculation produced the wrong answer.", "Seed-key recipe is incorrect for this ECU. Report this — Phase 2 may need to add a per-model variant."),
    ExceededNumberOfAttempts(0x36, "EXCEEDED_ATTEMPTS", "Too many bad SecurityAccess attempts. ECU has locked out further unlocks.", "Cycle the ignition key off for 10 minutes, then try again."),
    RequiredTimeDelayNotExpired(0x37, "TIME_DELAY_NOT_EXPIRED", "ECU is enforcing a wait between SecurityAccess attempts.", "Wait 10–60 seconds and try again."),
    UploadDownloadNotAccepted(0x70, "UPLOAD_DOWNLOAD_NOT_ACCEPTED", "ECU rejected the data transfer.", null),
    TransferDataSuspended(0x71, "TRANSFER_DATA_SUSPENDED", "ECU paused an in-flight data transfer.", null),
    GeneralProgrammingFailure(0x72, "GENERAL_PROGRAMMING_FAILURE", "ECU could not write the requested value.", "May indicate a flash hardware issue — do not retry repeatedly."),
    WrongBlockSequenceCounter(0x73, "WRONG_BLOCK_SEQUENCE", "Programming block counter mismatched.", null),
    RequestCorrectlyReceivedResponsePending(0x78, "RESPONSE_PENDING", "ECU is still working — full answer is on the way.", "Engine will hold for the next response; no action needed."),
    SubFunctionNotSupportedInActiveSession(0x7E, "SUBFN_NOT_IN_SESSION", "Service variant isn't allowed in the current diagnostic session.", "Procedure should switch to Extended Session (10 03) before this step."),
    ServiceNotSupportedInActiveSession(0x7F, "SERVICE_NOT_IN_SESSION", "Service isn't allowed in the current diagnostic session.", "Procedure should switch to Extended Session (10 03) before this step."),
    RpmTooHigh(0x81, "RPM_TOO_HIGH", "Engine RPM exceeds the procedure's allowed range.", "Bring engine to idle (or shut off) and retry."),
    RpmTooLow(0x82, "RPM_TOO_LOW", "Engine RPM is below the required range.", "Start the engine if the procedure requires it running."),
    EngineIsRunning(0x83, "ENGINE_IS_RUNNING", "Procedure requires engine off but engine is running.", "Shut the engine off (key on, engine off) and retry."),
    EngineIsNotRunning(0x84, "ENGINE_IS_NOT_RUNNING", "Procedure requires engine on but engine is off.", "Start the engine and retry."),
    EngineRunTimeTooLow(0x85, "ENGINE_RUN_TIME_TOO_LOW", "Engine has not run long enough — needs to warm up first.", "Run engine until coolant is at operating temp, then retry."),
    TemperatureTooHigh(0x86, "TEMPERATURE_TOO_HIGH", "Engine temperature is above procedure limit.", "Let the engine cool, then retry."),
    TemperatureTooLow(0x87, "TEMPERATURE_TOO_LOW", "Engine temperature is below procedure limit.", "Warm engine to operating temperature."),
    VehicleSpeedTooHigh(0x88, "SPEED_TOO_HIGH", "Vehicle is moving too fast for this procedure.", "Bring vehicle to a stop and retry."),
    VehicleSpeedTooLow(0x89, "SPEED_TOO_LOW", "Procedure requires vehicle moving above a minimum speed.", null),
    ThrottlePedalTooHigh(0x8A, "THROTTLE_TOO_HIGH", "Throttle is open — close it before this step.", "Release the accelerator pedal."),
    ThrottlePedalTooLow(0x8B, "THROTTLE_TOO_LOW", "Throttle position is below the procedure minimum."),
    TransmissionRangeNotInNeutral(0x8C, "RANGE_NOT_NEUTRAL", "Transmission must be in Neutral.", "Shift to Neutral, set parking brake, retry."),
    TransmissionRangeNotInGear(0x8D, "RANGE_NOT_IN_GEAR", "Transmission must be in gear.", null),
    BrakeSwitchesNotClosed(0x8F, "BRAKE_NOT_CLOSED", "Brake pedal must be pressed.", "Press and hold the brake pedal during this step."),
    ShifterLeverNotInPark(0x90, "SHIFTER_NOT_IN_PARK", "Selector must be in Park.", "Shift to Park, set parking brake, retry."),
    TorqueConverterClutchLocked(0x91, "TCC_LOCKED", "Torque converter clutch must be unlocked.", null),
    VoltageTooHigh(0x92, "VOLTAGE_TOO_HIGH", "Battery / supply voltage is above the procedure limit.", "Stop the engine to drop voltage; ensure no aggressive battery charger is connected."),
    VoltageTooLow(0x93, "VOLTAGE_TOO_LOW", "Battery / supply voltage is too low for safe write.", "Connect a maintainer (13.5V) before re-running. Never write modules below 12.0V."),
    Unknown(0xFF, "UNKNOWN", "ECU returned an unrecognized error code.", null);

    fun describe(): String = technicianCopy.ifBlank { "ECU returned NRC 0x${"%02X".format(code)}." }

    companion object {
        fun fromCode(code: Int): NegativeResponseCode {
            val masked = code and 0xFF
            return entries.firstOrNull { it.code == masked } ?: Unknown
        }
    }
}
