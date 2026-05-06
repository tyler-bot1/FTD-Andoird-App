package com.fullthrottlediag.app.core.dtc

/**
 * Offline lookup for generic OBD-II Diagnostic Trouble Code descriptions.
 *
 * The technician should never have to wait for a network call (or worse — an LLM)
 * to know what `P0301` means. This table covers the SAE J2012 generic powertrain
 * codes, common ISO 15031-6 body / chassis / network codes, and a handful of the
 * most-seen manufacturer-specific entries. The full enhanced description (severity,
 * causes, AI analysis) still comes from the backend on tap, but the one-line
 * "what does this code mean" is shown immediately on the collapsed card.
 *
 * Coverage targets:
 *  - All P0xxx generic powertrain codes that the SAE spec defines
 *  - Common P1xxx / P2xxx / P3xxx manufacturer-specific patterns
 *  - Generic B0xxx / C0xxx / U0xxx ranges
 *
 * For codes outside the table we fall back to a category label derived from the
 * prefix so the card never says "no description" — the tech still gets context.
 */
object DtcDescriptions {

    /** Returns a short human-readable description, or a category-derived fallback. */
    fun describe(code: String): String {
        val normalized = code.trim().uppercase()
        STATIC[normalized]?.let { return it }
        // Try common "P03xx" → cylinder misfire family fallback
        cylinderMisfireFallback(normalized)?.let { return it }
        return categoryFallback(normalized)
    }

    /** Returns true when [code] has a specific (non-fallback) description. */
    fun hasSpecificDescription(code: String): Boolean =
        STATIC.containsKey(code.trim().uppercase())

    private fun cylinderMisfireFallback(code: String): String? {
        if (!code.startsWith("P030")) return null
        val cyl = code.removePrefix("P030").toIntOrNull() ?: return null
        if (cyl in 1..12) return "Cylinder $cyl Misfire Detected"
        return null
    }

    private fun categoryFallback(code: String): String {
        if (code.length < 2) return "Diagnostic Trouble Code"
        val prefix = code.first().uppercaseChar()
        val secondDigit = code.getOrNull(1)
        val isManufacturer = secondDigit == '1' || secondDigit == '3'
        val systemLabel = when (prefix) {
            'P' -> "Powertrain"
            'B' -> "Body"
            'C' -> "Chassis"
            'U' -> "Network / Communication"
            else -> "Generic"
        }
        val mfg = if (isManufacturer) " (manufacturer-specific)" else ""
        return "$systemLabel fault$mfg — tap for full description"
    }

    private val STATIC: Map<String, String> = buildMap {
        // ── P00xx — Fuel and air metering, auxiliary emission controls ────────
        put("P0010", "A Camshaft Position Actuator Circuit (Bank 1)")
        put("P0011", "A Camshaft Position - Timing Over-Advanced or System Performance (Bank 1)")
        put("P0012", "A Camshaft Position - Timing Over-Retarded (Bank 1)")
        put("P0013", "B Camshaft Position Actuator Circuit (Bank 1)")
        put("P0014", "B Camshaft Position - Timing Over-Advanced (Bank 1)")
        put("P0015", "B Camshaft Position - Timing Over-Retarded (Bank 1)")
        put("P0016", "Crankshaft Position - Camshaft Position Correlation (Bank 1 Sensor A)")
        put("P0017", "Crankshaft Position - Camshaft Position Correlation (Bank 1 Sensor B)")
        put("P0018", "Crankshaft Position - Camshaft Position Correlation (Bank 2 Sensor A)")
        put("P0019", "Crankshaft Position - Camshaft Position Correlation (Bank 2 Sensor B)")
        put("P0020", "A Camshaft Position Actuator Circuit (Bank 2)")
        put("P0021", "A Camshaft Position - Timing Over-Advanced (Bank 2)")
        put("P0022", "A Camshaft Position - Timing Over-Retarded (Bank 2)")
        put("P0030", "HO2S Heater Control Circuit (Bank 1 Sensor 1)")
        put("P0031", "HO2S Heater Control Circuit Low (Bank 1 Sensor 1)")
        put("P0032", "HO2S Heater Control Circuit High (Bank 1 Sensor 1)")
        put("P0036", "HO2S Heater Control Circuit (Bank 1 Sensor 2)")
        put("P0037", "HO2S Heater Control Circuit Low (Bank 1 Sensor 2)")
        put("P0038", "HO2S Heater Control Circuit High (Bank 1 Sensor 2)")
        put("P0050", "HO2S Heater Control Circuit (Bank 2 Sensor 1)")
        put("P0053", "HO2S Heater Resistance (Bank 1 Sensor 1)")
        put("P0054", "HO2S Heater Resistance (Bank 1 Sensor 2)")
        put("P0068", "MAP / MAF - Throttle Position Correlation")
        put("P0070", "Ambient Air Temperature Sensor Circuit")
        put("P0071", "Ambient Air Temperature Sensor Range/Performance")
        put("P0073", "Ambient Air Temperature Sensor Circuit High")
        put("P0087", "Fuel Rail/System Pressure - Too Low")
        put("P0088", "Fuel Rail/System Pressure - Too High")
        put("P0089", "Fuel Pressure Regulator 1 Performance")
        put("P0090", "Fuel Pressure Regulator 1 Control Circuit")
        put("P0096", "Intake Air Temperature Sensor 2 Range/Performance")
        put("P0097", "Intake Air Temperature Sensor 2 Low")
        put("P0098", "Intake Air Temperature Sensor 2 High")

        // ── P01xx — Fuel and air metering ─────────────────────────────────────
        put("P0100", "Mass or Volume Air Flow Circuit Malfunction")
        put("P0101", "Mass or Volume Air Flow Circuit Range/Performance")
        put("P0102", "Mass or Volume Air Flow Circuit Low Input")
        put("P0103", "Mass or Volume Air Flow Circuit High Input")
        put("P0104", "Mass or Volume Air Flow Circuit Intermittent")
        put("P0105", "Manifold Absolute Pressure / Barometric Pressure Circuit")
        put("P0106", "MAP / Barometric Pressure Circuit Range/Performance")
        put("P0107", "MAP / Barometric Pressure Circuit Low Input")
        put("P0108", "MAP / Barometric Pressure Circuit High Input")
        put("P0109", "MAP / Barometric Pressure Circuit Intermittent")
        put("P0110", "Intake Air Temperature Circuit")
        put("P0111", "Intake Air Temperature Circuit Range/Performance")
        put("P0112", "Intake Air Temperature Circuit Low Input")
        put("P0113", "Intake Air Temperature Circuit High Input")
        put("P0114", "Intake Air Temperature Circuit Intermittent")
        put("P0115", "Engine Coolant Temperature Circuit")
        put("P0116", "Engine Coolant Temperature Circuit Range/Performance")
        put("P0117", "Engine Coolant Temperature Circuit Low Input")
        put("P0118", "Engine Coolant Temperature Circuit High Input")
        put("P0119", "Engine Coolant Temperature Circuit Intermittent")
        put("P0120", "Throttle/Pedal Position Sensor/Switch A Circuit")
        put("P0121", "Throttle/Pedal Position Sensor A Range/Performance")
        put("P0122", "Throttle/Pedal Position Sensor A Low Input")
        put("P0123", "Throttle/Pedal Position Sensor A High Input")
        put("P0124", "Throttle/Pedal Position Sensor A Intermittent")
        put("P0125", "Insufficient Coolant Temp for Closed Loop Fuel Control")
        put("P0128", "Coolant Thermostat (Below Regulating Temperature)")
        put("P0130", "O2 Sensor Circuit (Bank 1 Sensor 1)")
        put("P0131", "O2 Sensor Circuit Low Voltage (Bank 1 Sensor 1)")
        put("P0132", "O2 Sensor Circuit High Voltage (Bank 1 Sensor 1)")
        put("P0133", "O2 Sensor Circuit Slow Response (Bank 1 Sensor 1)")
        put("P0134", "O2 Sensor Circuit No Activity Detected (Bank 1 Sensor 1)")
        put("P0135", "O2 Sensor Heater Circuit (Bank 1 Sensor 1)")
        put("P0136", "O2 Sensor Circuit (Bank 1 Sensor 2)")
        put("P0137", "O2 Sensor Circuit Low Voltage (Bank 1 Sensor 2)")
        put("P0138", "O2 Sensor Circuit High Voltage (Bank 1 Sensor 2)")
        put("P0139", "O2 Sensor Circuit Slow Response (Bank 1 Sensor 2)")
        put("P0140", "O2 Sensor Circuit No Activity Detected (Bank 1 Sensor 2)")
        put("P0141", "O2 Sensor Heater Circuit (Bank 1 Sensor 2)")
        put("P0150", "O2 Sensor Circuit (Bank 2 Sensor 1)")
        put("P0151", "O2 Sensor Circuit Low Voltage (Bank 2 Sensor 1)")
        put("P0152", "O2 Sensor Circuit High Voltage (Bank 2 Sensor 1)")
        put("P0153", "O2 Sensor Circuit Slow Response (Bank 2 Sensor 1)")
        put("P0154", "O2 Sensor Circuit No Activity Detected (Bank 2 Sensor 1)")
        put("P0155", "O2 Sensor Heater Circuit (Bank 2 Sensor 1)")
        put("P0156", "O2 Sensor Circuit (Bank 2 Sensor 2)")
        put("P0157", "O2 Sensor Circuit Low Voltage (Bank 2 Sensor 2)")
        put("P0158", "O2 Sensor Circuit High Voltage (Bank 2 Sensor 2)")
        put("P0159", "O2 Sensor Circuit Slow Response (Bank 2 Sensor 2)")
        put("P0160", "O2 Sensor Circuit No Activity Detected (Bank 2 Sensor 2)")
        put("P0161", "O2 Sensor Heater Circuit (Bank 2 Sensor 2)")
        put("P0170", "Fuel Trim Malfunction (Bank 1)")
        put("P0171", "System Too Lean (Bank 1)")
        put("P0172", "System Too Rich (Bank 1)")
        put("P0173", "Fuel Trim Malfunction (Bank 2)")
        put("P0174", "System Too Lean (Bank 2)")
        put("P0175", "System Too Rich (Bank 2)")
        put("P0180", "Fuel Temperature Sensor A Circuit")
        put("P0190", "Fuel Rail Pressure Sensor Circuit")
        put("P0191", "Fuel Rail Pressure Sensor Range/Performance")
        put("P0192", "Fuel Rail Pressure Sensor Low")
        put("P0193", "Fuel Rail Pressure Sensor High")
        put("P0194", "Fuel Rail Pressure Sensor Intermittent")

        // ── P02xx — Fuel and air metering (injector circuits + boost) ────────
        put("P0200", "Injector Circuit Malfunction")
        put("P0201", "Injector Circuit Malfunction - Cylinder 1")
        put("P0202", "Injector Circuit Malfunction - Cylinder 2")
        put("P0203", "Injector Circuit Malfunction - Cylinder 3")
        put("P0204", "Injector Circuit Malfunction - Cylinder 4")
        put("P0205", "Injector Circuit Malfunction - Cylinder 5")
        put("P0206", "Injector Circuit Malfunction - Cylinder 6")
        put("P0207", "Injector Circuit Malfunction - Cylinder 7")
        put("P0208", "Injector Circuit Malfunction - Cylinder 8")
        put("P0218", "Transmission Over Temperature Condition")
        put("P0219", "Engine Overspeed Condition")
        put("P0220", "Throttle/Pedal Position Sensor B Circuit")
        put("P0221", "Throttle/Pedal Position Sensor B Range/Performance")
        put("P0222", "Throttle/Pedal Position Sensor B Low Input")
        put("P0223", "Throttle/Pedal Position Sensor B High Input")
        put("P0234", "Turbo / Supercharger Overboost Condition")
        put("P0235", "Turbo / Supercharger Boost Sensor A Circuit")
        put("P0236", "Turbo / Supercharger Boost Sensor A Range/Performance")
        put("P0237", "Turbo / Supercharger Boost Sensor A Low")
        put("P0238", "Turbo / Supercharger Boost Sensor A High")
        put("P0245", "Turbo / Supercharger Wastegate Solenoid A Low")
        put("P0246", "Turbo / Supercharger Wastegate Solenoid A High")
        put("P0299", "Turbo / Supercharger Underboost Condition")

        // ── P03xx — Ignition system / misfire ─────────────────────────────────
        put("P0300", "Random/Multiple Cylinder Misfire Detected")
        put("P0301", "Cylinder 1 Misfire Detected")
        put("P0302", "Cylinder 2 Misfire Detected")
        put("P0303", "Cylinder 3 Misfire Detected")
        put("P0304", "Cylinder 4 Misfire Detected")
        put("P0305", "Cylinder 5 Misfire Detected")
        put("P0306", "Cylinder 6 Misfire Detected")
        put("P0307", "Cylinder 7 Misfire Detected")
        put("P0308", "Cylinder 8 Misfire Detected")
        put("P0309", "Cylinder 9 Misfire Detected")
        put("P0310", "Cylinder 10 Misfire Detected")
        put("P0311", "Cylinder 11 Misfire Detected")
        put("P0312", "Cylinder 12 Misfire Detected")
        put("P0315", "Crankshaft Position System Variation Not Learned")
        put("P0320", "Ignition / Distributor Engine Speed Input Circuit")
        put("P0325", "Knock Sensor 1 Circuit (Bank 1)")
        put("P0326", "Knock Sensor 1 Circuit Range/Performance (Bank 1)")
        put("P0327", "Knock Sensor 1 Circuit Low Input (Bank 1)")
        put("P0328", "Knock Sensor 1 Circuit High Input (Bank 1)")
        put("P0330", "Knock Sensor 2 Circuit (Bank 2)")
        put("P0335", "Crankshaft Position Sensor A Circuit")
        put("P0336", "Crankshaft Position Sensor A Circuit Range/Performance")
        put("P0337", "Crankshaft Position Sensor A Circuit Low")
        put("P0338", "Crankshaft Position Sensor A Circuit High")
        put("P0340", "Camshaft Position Sensor A Circuit (Bank 1)")
        put("P0341", "Camshaft Position Sensor A Range/Performance (Bank 1)")
        put("P0342", "Camshaft Position Sensor A Low Input (Bank 1)")
        put("P0343", "Camshaft Position Sensor A High Input (Bank 1)")
        put("P0344", "Camshaft Position Sensor A Intermittent (Bank 1)")
        put("P0345", "Camshaft Position Sensor A Circuit (Bank 2)")
        put("P0351", "Ignition Coil A Primary/Secondary Circuit")
        put("P0352", "Ignition Coil B Primary/Secondary Circuit")
        put("P0353", "Ignition Coil C Primary/Secondary Circuit")
        put("P0354", "Ignition Coil D Primary/Secondary Circuit")
        put("P0355", "Ignition Coil E Primary/Secondary Circuit")
        put("P0356", "Ignition Coil F Primary/Secondary Circuit")
        put("P0357", "Ignition Coil G Primary/Secondary Circuit")
        put("P0358", "Ignition Coil H Primary/Secondary Circuit")

        // ── P04xx — Auxiliary emissions controls ──────────────────────────────
        put("P0400", "Exhaust Gas Recirculation Flow Malfunction")
        put("P0401", "Exhaust Gas Recirculation Flow Insufficient Detected")
        put("P0402", "Exhaust Gas Recirculation Flow Excessive Detected")
        put("P0403", "Exhaust Gas Recirculation Circuit Malfunction")
        put("P0404", "Exhaust Gas Recirculation Circuit Range/Performance")
        put("P0405", "Exhaust Gas Recirculation Sensor A Circuit Low")
        put("P0406", "Exhaust Gas Recirculation Sensor A Circuit High")
        put("P0420", "Catalyst System Efficiency Below Threshold (Bank 1)")
        put("P0421", "Warm Up Catalyst Efficiency Below Threshold (Bank 1)")
        put("P0422", "Main Catalyst Efficiency Below Threshold (Bank 1)")
        put("P0430", "Catalyst System Efficiency Below Threshold (Bank 2)")
        put("P0431", "Warm Up Catalyst Efficiency Below Threshold (Bank 2)")
        put("P0440", "Evaporative Emission Control System Malfunction")
        put("P0441", "Evaporative Emission Control System Incorrect Purge Flow")
        put("P0442", "Evaporative Emission Control System Leak Detected (Small Leak)")
        put("P0443", "Evaporative Emission Control System Purge Control Valve Circuit")
        put("P0445", "Evaporative Emission Control System Purge Control Valve Shorted")
        put("P0446", "Evaporative Emission Control System Vent Control Circuit")
        put("P0449", "Evaporative Emission Control System Vent Valve Circuit")
        put("P0451", "Evaporative Emission Control System Pressure Sensor Range/Performance")
        put("P0452", "Evaporative Emission Control System Pressure Sensor Low Input")
        put("P0453", "Evaporative Emission Control System Pressure Sensor High Input")
        put("P0455", "Evaporative Emission Control System Leak Detected (Large Leak / Loose Cap)")
        put("P0456", "Evaporative Emission Control System Leak Detected (Very Small Leak)")
        put("P0457", "Evaporative Emission System Leak Detected (Fuel Cap Loose / Off)")
        put("P0461", "Fuel Level Sensor Circuit Range/Performance")
        put("P0462", "Fuel Level Sensor Circuit Low Input")
        put("P0463", "Fuel Level Sensor Circuit High Input")
        put("P0480", "Cooling Fan 1 Control Circuit")
        put("P0481", "Cooling Fan 2 Control Circuit")

        // ── P05xx — Vehicle speed, idle control, auxiliary ───────────────────
        put("P0500", "Vehicle Speed Sensor Malfunction")
        put("P0501", "Vehicle Speed Sensor Range/Performance")
        put("P0506", "Idle Control System RPM Lower than Expected")
        put("P0507", "Idle Control System RPM Higher than Expected")
        put("P0511", "Idle Air Control Circuit")
        put("P0520", "Engine Oil Pressure Sensor/Switch Circuit")
        put("P0521", "Engine Oil Pressure Sensor/Switch Range/Performance")
        put("P0522", "Engine Oil Pressure Sensor/Switch Low Voltage")
        put("P0523", "Engine Oil Pressure Sensor/Switch High Voltage")
        put("P0524", "Engine Oil Pressure Too Low")
        put("P0532", "A/C Refrigerant Pressure Sensor Circuit Low")
        put("P0533", "A/C Refrigerant Pressure Sensor Circuit High")
        put("P0560", "System Voltage Malfunction")
        put("P0562", "System Voltage Low")
        put("P0563", "System Voltage High")
        put("P0571", "Cruise Control / Brake Switch A Circuit")
        put("P0597", "Thermostat Heater Control Circuit / Open")

        // ── P06xx — Computer & auxiliary outputs ─────────────────────────────
        put("P0601", "Internal Control Module Memory Check Sum Error")
        put("P0602", "Control Module Programming Error")
        put("P0603", "Internal Control Module KAM Error")
        put("P0604", "Internal Control Module RAM Error")
        put("P0605", "Internal Control Module ROM Error")
        put("P0606", "PCM Processor Fault")
        put("P0607", "Control Module Performance")
        put("P0610", "Control Module Vehicle Options Error")
        put("P0615", "Starter Relay Circuit")
        put("P0625", "Generator Field Terminal Circuit Low")
        put("P0626", "Generator Field Terminal Circuit High")
        put("P0627", "Fuel Pump A Control Circuit / Open")
        put("P0628", "Fuel Pump A Control Circuit Low")
        put("P0629", "Fuel Pump A Control Circuit High")
        put("P0641", "Sensor Reference Voltage A Circuit / Open")
        put("P0645", "A/C Clutch Relay Control Circuit")
        put("P0651", "Sensor Reference Voltage B Circuit / Open")

        // ── P07xx — Transmission ─────────────────────────────────────────────
        put("P0700", "Transmission Control System Malfunction")
        put("P0701", "Transmission Control System Range/Performance")
        put("P0702", "Transmission Control System Electrical")
        put("P0703", "Torque Converter / Brake Switch B Circuit")
        put("P0705", "Transmission Range Sensor Circuit Malfunction (PRNDL Input)")
        put("P0706", "Transmission Range Sensor Circuit Range/Performance")
        put("P0710", "Transmission Fluid Temperature Sensor Circuit")
        put("P0711", "Transmission Fluid Temperature Sensor Range/Performance")
        put("P0715", "Input/Turbine Speed Sensor Circuit")
        put("P0717", "Input/Turbine Speed Sensor Circuit No Signal")
        put("P0720", "Output Speed Sensor Circuit")
        put("P0722", "Output Speed Sensor Circuit No Signal")
        put("P0730", "Incorrect Gear Ratio")
        put("P0731", "Gear 1 Incorrect Ratio")
        put("P0732", "Gear 2 Incorrect Ratio")
        put("P0733", "Gear 3 Incorrect Ratio")
        put("P0734", "Gear 4 Incorrect Ratio")
        put("P0735", "Gear 5 Incorrect Ratio")
        put("P0736", "Reverse Incorrect Ratio")
        put("P0740", "Torque Converter Clutch Circuit Malfunction")
        put("P0741", "Torque Converter Clutch Circuit Performance / Stuck Off")
        put("P0742", "Torque Converter Clutch Circuit Stuck On")
        put("P0743", "Torque Converter Clutch Circuit Electrical")
        put("P0750", "Shift Solenoid A Malfunction")
        put("P0751", "Shift Solenoid A Performance / Stuck Off")
        put("P0755", "Shift Solenoid B Malfunction")
        put("P0760", "Shift Solenoid C Malfunction")
        put("P0765", "Shift Solenoid D Malfunction")
        put("P0770", "Shift Solenoid E Malfunction")

        // ── B-series — common body codes ──────────────────────────────────────
        put("B0001", "Driver Frontal Stage 1 Deployment Control")
        put("B0002", "Driver Frontal Stage 2 Deployment Control")
        put("B0010", "Passenger Frontal Stage 1 Deployment Control")
        put("B1000", "ECU Malfunction")
        put("B1318", "Battery Voltage Low")
        put("B1342", "ECU is Defective")

        // ── C-series — common chassis codes ───────────────────────────────────
        put("C0035", "Left Front Wheel Speed Circuit Malfunction")
        put("C0040", "Right Front Wheel Speed Circuit Malfunction")
        put("C0045", "Left Rear Wheel Speed Circuit Malfunction")
        put("C0050", "Right Rear Wheel Speed Circuit Malfunction")
        put("C0110", "Pump Motor Circuit Malfunction")
        put("C0121", "Valve Relay Circuit Malfunction")
        put("C0265", "EBCM Relay Circuit")
        put("C0561", "ABS Disabled — System Function Loss")

        // ── U-series — network / communication ───────────────────────────────
        put("U0001", "High Speed CAN Communication Bus")
        put("U0002", "High Speed CAN Communication Bus Performance")
        put("U0073", "Control Module Communication Bus A Off")
        put("U0100", "Lost Communication With ECM/PCM A")
        put("U0101", "Lost Communication with TCM")
        put("U0121", "Lost Communication with ABS Control Module")
        put("U0140", "Lost Communication with Body Control Module")
        put("U0155", "Lost Communication with Instrument Panel Cluster")
        put("U0401", "Invalid Data Received from ECM/PCM A")
        put("U0402", "Invalid Data Received from TCM")
        put("U0415", "Invalid Data Received from ABS Control Module")
    }
}
