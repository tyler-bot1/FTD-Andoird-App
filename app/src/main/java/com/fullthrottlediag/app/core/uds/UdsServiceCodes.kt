package com.fullthrottlediag.app.core.uds

/**
 * ISO 14229 (UDS) service identifiers used by Phase 1 service procedures.
 *
 * Reference: ISO 14229-1:2020 §10–§14. Only the services we actually emit
 * from the procedure engine or expect in mock responses are listed here.
 */
object UdsServiceCodes {
    const val DiagnosticSessionControl = 0x10
    const val EcuReset = 0x11
    const val ClearDiagnosticInformation = 0x14
    const val ReadDtcInformation = 0x19
    const val ReadDataByIdentifier = 0x22
    const val SecurityAccess = 0x27
    const val CommunicationControl = 0x28
    const val WriteDataByIdentifier = 0x2E
    const val InputOutputControlByIdentifier = 0x2F
    const val RoutineControl = 0x31
    const val TesterPresent = 0x3E
    const val ControlDtcSetting = 0x85

    /** Sub-functions for [DiagnosticSessionControl]. */
    object Session {
        const val Default = 0x01
        const val Programming = 0x02
        const val Extended = 0x03
        const val SafetySystem = 0x04
    }

    /** Sub-functions for [RoutineControl]. */
    object Routine {
        const val StartRoutine = 0x01
        const val StopRoutine = 0x02
        const val RequestRoutineResults = 0x03
    }

    /** Sub-functions for [InputOutputControlByIdentifier]. */
    object Iocb {
        const val ReturnControlToEcu = 0x00
        const val ResetToDefault = 0x01
        const val FreezeCurrentState = 0x02
        const val ShortTermAdjustment = 0x03
    }
}
