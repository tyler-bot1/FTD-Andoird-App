# OBD Fixture Replay Library

Captured raw adapter responses from real vehicles. Each one becomes a regression case
the moment it lands here — `ObdProtocolFixtureTest` walks this directory, replays every
`.txt` file through the matching parser, and fails the build if anything throws.

## Why we need this

Mock data always returns clean, well-formed frames. Real vehicles return:
- multi-frame CAN VINs split across `0:`, `1:`, `2:` line prefixes
- `NO DATA` responses on PIDs the ECU doesn't support
- partial DTC payloads that exit early on the `00 00` null padding
- adapter chatter (`SEARCHING…`, `STOPPED`, `BUS INIT…`) before the real frame
- mode-09 VIN responses with garbage trailing bytes

If we don't capture these, the parser breaks silently on the first beta tester's
2009 Silverado.

## Target matrix (5 vehicles minimum before beta tablet #2)

| Slug | Vehicle | Era / protocol | Status |
|---|---|---|---|
| `pre-2008-domestic` | e.g. 2005 Ford F-150 | OBD-II ISO 9141 / J1850 | TODO |
| `late-model-can` | e.g. 2018 Toyota Camry | ISO 15765 (CAN) | TODO |
| `truck-gm` | e.g. 2014 Chevy Silverado | CAN | TODO |
| `truck-ford` | e.g. 2017 Ford F-250 | CAN | TODO |
| `euro` | e.g. 2016 VW Golf | CAN, K-Line | TODO |
| `asian` | e.g. 2019 Honda Civic | CAN | TODO |

Add more rows as you collect them.

## Capture playbook

1. **Build a debug APK with mock OFF** (default for debug already since `MOCK_OBD=false`).
2. Plug the OBDLink MX+ into the vehicle, pair the tablet, start the engine.
3. On the dev machine, tail the OBD log channel:
   ```powershell
   $adb = "C:\Users\OutcomeLabs\AppData\Local\Android\Sdk\platform-tools\adb.exe"
   & $adb logcat -s "ObdBt:*" | Tee-Object -FilePath "$env:USERPROFILE\Desktop\obd-capture.log"
   ```
4. In the app, run a full scan: VIN read → DTCs → live PID poll for ~60 seconds.
5. From the saved log, copy the **raw response** for each command into a fixture file:
   ```
   src/test/resources/obd_fixtures/<vehicle-slug>/010C.txt
   src/test/resources/obd_fixtures/<vehicle-slug>/010D.txt
   src/test/resources/obd_fixtures/<vehicle-slug>/0902.txt
   src/test/resources/obd_fixtures/<vehicle-slug>/03.txt
   ...
   ```
6. Each file should start with metadata comments:
   ```
   # Captured: 2026-04-19 14:32  vehicle=2014 Chevy Silverado 1500 5.3L
   # Engine: warm, idle. Bluetooth strength full.
   # Adapter: OBDLink MX+
   # Notes: ECU returned MAF on first try, fuel pressure NO DATA
   <raw response>
   ```
7. Run the tests: `./gradlew :app:testDebugUnitTest --tests ObdProtocolFixtureTest`

## File naming

| File | What it captures |
|---|---|
| `010C.txt` | RPM (`bytesMode01Pid` for `0C`) |
| `010D.txt` | Speed |
| `0105.txt` | Coolant temp |
| `010F.txt` | Intake temp |
| `0111.txt` | Throttle position |
| `0110.txt` | MAF |
| `0114.txt` | O2 voltage |
| `0106.txt` | STFT bank 1 |
| `0104.txt` | Engine load |
| `0142.txt` | Battery voltage |
| `0902.txt` | VIN |
| `03.txt` | Stored DTCs |
| `07.txt` | Pending DTCs |
| `0A.txt` | Permanent DTCs |
| `0101.txt` | Readiness monitors |

Anything else is ignored by the test runner.
