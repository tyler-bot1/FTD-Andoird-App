# FTD Android Native — Claude Code Rules

**FTD AI agent stack (team standard):** [../docs/ftd-ai-agent-stack.md](../docs/ftd-ai-agent-stack.md)

## Always give next steps after writing code

After every coding session where files were modified or an APK was built, end the response with a **Next Steps** section:
1. **How to verify** — sideload APK, connect adapter, check Grafana logs, etc.
2. **Known gaps** — anything deferred
3. **Logical follow-on work** — 2–3 highest-value items

## Android-specific

- Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`
- Build command: `./gradlew assembleDebug`
- Branch target: always `dev` (see project-level git rules in the parent FTD Diag CLAUDE.md)
- Backend API: `https://full-throttle-diag-app1-dev.up.railway.app/api/`
- Debug package ID: `com.fullthrottlediag.app.debug` (not `com.fullthrottlediag.app`)
- Launch activity: `com.fullthrottlediag.app.MainActivity`
- compileSdk: 36, minSdk: 26, targetSdk: 35

## Key Architecture

- **AI agent UI:** All AI flows route to **`LeroyScreen`** (`feature/leroy/`). Legacy DeepDive/Investigation routes have been removed.
- **Feature packages:** `admin`, `ai` (→Leroy), `auth`, `dashboard`, `deepdive` (→Leroy), `dtc`, `hub`, `investigation` (→Leroy), `leroy`, `live`, `sessions`, `settings`, `vinscan`, `workflow`
- **Bottom nav:** Home (Dashboard), Sessions, Scan (DiagnosticHub), Codes (DtcLookup), Settings
- **Repositories:** `DiagnosticRepository`, `AuthRepository`, `NhtsaVinRepository`, `DtcRepository`
- **VIN scanning:** CameraX + ML Kit (text recognition + barcode) in `feature/vinscan/`
- **Telemetry:** `FtdTelemetry` (OTLP), `FtdScreenLogger`, `ApiInstrumentInterceptor`, `AiUsageTelemetry`

## Workflow States (sealed class in `WorkflowState.kt`)

`Idle` → `AdapterDetected` → `VehiclePowerDetected` → `VehicleIdentified` / `ManualVehicleSelection` → `SessionCreated` → `InitialScanRunning` → `LiveDataActive` → `AiAnalysisRunning` → `LeroyActive` → `SessionReview` → `SessionClosed`

Also: `Paused` (BT_LOST | IGNITION_OFF | APP_BACKGROUNDED | ECU_TIMEOUT), `Reconnecting`, `ConnectionError` (recoverable flag)

---

## Troubleshooting — Where to get logs

### Rule: always check Loki via Grafana BEFORE asking the user to reproduce

If a bug is reported, pull Grafana logs first. Only fall back to `adb logcat` for emulator-only issues or build-time errors. Do not ask the user to reproduce something without checking logs first.

| Scenario | Use |
|---|---|
| Crash / error on real device | Grafana → Loki |
| API call failure | Grafana → Loki |
| OBD / Bluetooth problem | Grafana → Loki |
| Emulator crash right now | `adb logcat` |
| Build or compile error | Terminal output |

### Grafana
- **URL:** https://ftd-grafana-production.up.railway.app
- **API token:** `glsa_Uy2wymNeFgFACey3iiPU6sgjAWU0ziKY_0d2e39f0`
- **All Logs dashboard:** https://ftd-grafana-production.up.railway.app/d/ffis1qt52rsowe
- **Errors & Crashes dashboard:** https://ftd-grafana-production.up.railway.app/d/dfis1rg1rqygwf
- **API Monitor dashboard:** https://ftd-grafana-production.up.railway.app/d/dfis1s2b36br4a

### Log structure
Each log line is JSON: `body`, `severity`, `attributes.screen`, `attributes.tag`, `attributes.user`, `resources.device.label`, `resources.device.model`

Key tags: `API` = network calls · `ObdBt` = Bluetooth/OBD · `Auth` = login/token · `App` = startup · `DTC` = fault codes

### Curl template — PowerShell (Windows)
```powershell
$GRAFANA = "https://ftd-grafana-production.up.railway.app"
$TOKEN   = "glsa_Uy2wymNeFgFACey3iiPU6sgjAWU0ziKY_0d2e39f0"
$start   = ([int][double]::Parse((Get-Date -UFormat %s)) - 1800).ToString() + "000000000"
$end     = [int][double]::Parse((Get-Date -UFormat %s)).ToString() + "000000000"

curl -sk "$GRAFANA/api/datasources/proxy/uid/loki/loki/api/v1/query_range" `
  -H "Authorization: Bearer $TOKEN" `
  -G `
  --data-urlencode "query={service_name=`"ftd-android`"} | json" `
  --data-urlencode "start=$start" `
  --data-urlencode "end=$end" `
  --data-urlencode "limit=50"
```

### adb logcat — emulator only
```powershell
$adb = "C:\Users\OutcomeLabs\AppData\Local\Android\Sdk\platform-tools\adb.exe"
& $adb logcat -s "AndroidRuntime:E" "*:F" | Select-String "fullthrottlediag"
```

### Common troubleshooting queries

| Symptom | LogQL |
|---|---|
| Login / auth failure | `{service_name="ftd-android"} \| json \| attributes_tag="Auth"` |
| Any API errors | `{service_name="ftd-android", level=~"WARN\|ERROR"} \| json \| attributes_tag="API"` |
| Crashes / stack traces | `{service_name="ftd-android", level="FATAL"} \| json` |
| Bluetooth / OBD issues | `{service_name="ftd-android"} \| json \| attributes_tag="ObdBt"` |
| DTC read results | `{service_name="ftd-android"} \| json \| attributes_tag="DTC"` |
| Specific screen | `{service_name="ftd-android"} \| json \| attributes_screen="login"` |
| Tablet only | `{service_name="ftd-android"} \| json \| resources_device_label="testing-tablet"` |

### What to look for
- **`Cannot POST /path`** → wrong API base URL or route not registered on backend
- **`401`** → token expired or wrong credentials
- **`404`** → endpoint path mismatch (check `/api/` prefix)
- **`5xx`** → backend crash — check Railway deploy logs
- **`FATAL` + stack trace** → app crash on device
- **`BT connection failed`** → adapter not paired or out of range
