# Physical Device Qualification Package (Pixel & Android Hardware)

**Document Date:** 2026-12-09  
**Target Hardware:** Google Pixel (Android 14–16, `arm64-v8a`, 8–16 GB RAM) and mid-range Android 12+ (`6 GB` RAM floor)  
**Qualification Evidence Status (`2026-12-09`):** **NOT YET EXECUTED — ZERO PHYSICAL PIXEL MEASUREMENTS EXIST IN THIS REPOSITORY.** Every automated test currently passing in CI runs on JVM / Python / Node or builds `app-debug-androidTest.apk` without live handset execution. All `Measured Result` cells below remain `NOT EXECUTED` until the owner runs physical qualification.

---

## 1. Prerequisites & Fresh-Install Preparation

### 1.1 Artifacts & Build Inputs
Choose **one** of the following test builds (never mix signing certificates when testing in-place upgrades):
- **Option A (CI Debug Artifact):** Download `zalmoxis-debug-apk` from [GitHub Actions -> Android build](../../.github/workflows/android-build.yml) and unzip `app-debug.apk`.
- **Option B (Persistently Signed Direct Release APK):** Download `zalmoxis-update.apk` from GitHub Pre-releases (`android-build-<N>`, available once `ZALMOXIS_SIGNING_*` secrets are configured).
- **Option C (Local Source Build):**
  ```bash
  cd android
  ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon
  ```

### 1.2 Preparing the Physical Device
1. Enable **Developer options** -> **USB debugging** (and **Stay awake** during thermal/download runs).
2. Confirm `arm64-v8a` ABI and free storage (`>= 6 GB` free recommended for testing both `qwen2.5-1.5b-instruct` ~1.60 GB and `gemma-4-e2b-it` ~2.59 GB plus `Kokoro-82M` ~295 MB):
   ```bash
   adb devices -l
   adb shell getprop ro.product.cpu.abi
   adb shell getprop ro.build.version.sdk
   adb shell getconf PAGE_SIZE
   adb shell df -h /data
   ```
3. Perform a clean fresh install (removes any stale test data or mismatched debug key):
   ```bash
   adb uninstall com.zalmoxis.app || true
   adb install android/app/build/outputs/apk/debug/app-debug.apk
   ```
4. *(Optional instrumentation check)* Install and execute `ZalmoxisInstrumentationTest`:
   ```bash
   adb install -t android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
   adb shell am instrument -w com.zalmoxis.app.test/androidx.test.runner.AndroidJUnitRunner
   ```

---

## 2. ADB Telemetry & Diagnostic Capture Commands

Run these commands from a host workstation connected to the Pixel via USB/Wireless ADB during qualification:

```bash
# 1. Clear and stream Zalmoxis + Android runtime logs during testing
adb logcat -c
adb logcat -v time -s Zalmoxis AndroidRuntime ActivityManager LiteRtLm NativeGguf

# 2. Capture native/Java crash buffer immediately after any crash or ANR
adb logcat -d -b crash > zalmoxis_crash_$(date +%Y%m%d_%H%M%S).log

# 3. Inspect live memory footprint (PSS / Native Heap / Graphics / Code) during model inference
adb shell dumpsys meminfo com.zalmoxis.app

# 4. Inspect device thermal status & power throttling during 30-min soak
adb shell dumpsys thermalservice

# 5. Inspect battery consumption after soak window (reset stats beforehand if charging)
adb shell dumpsys batterystats --reset
# ... execute 30-min soak ...
adb shell dumpsys batterystats --charged com.zalmoxis.app

# 6. Inspect active foreground services (LiveVoiceService, LocalMcpServerService, ModelDownloadJobService)
adb shell dumpsys activity services com.zalmoxis.app

# 7. Verify process-death recovery (force-kill process without wiping SQLite data)
adb shell am kill com.zalmoxis.app
```

---

## 3. Built-In Zero-PII Diagnostics JSON Export Usage

Zalmoxis ships an in-app PII-free diagnostic exporter ([`BetaFeedbackExporter.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/BetaFeedbackExporter.kt)) wired into [`TaskDashboardScreen.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/ui/TaskDashboardScreen.kt#L952-L970):

1. Open Zalmoxis -> **Workspace** tab -> scroll to **Safety, Autonomy & Audit Controls**.
2. Tap **Generate Beta Diagnostic Report (Zero PII)**.
3. The app immediately:
   - Captures live RAM (`total_ram_gb`, `available_ram_mb`), `thermal_tier`, `loaded_model`, `open_commitments_count`, `audit_head_sha256`, `masvs_passed`/`masvs_total`, and `last_inference_ms` / `last_first_token_ms`.
   - Sets `"telemetry_sent": false` and strips all memory text, fact contents, documents, secrets, and user identifiers.
   - Writes `beta_diagnostic_<timestamp>.json` to app-private `filesDir/beta_reports/` and copies the JSON to the Android clipboard for easy pasting into QA test logs.
4. Retrieve archived reports locally via `run-as` (on debuggable builds):
   ```bash
   adb shell run-as com.zalmoxis.app ls -la files/beta_reports/
   ```

---

## 4. 25-Row Physical-Device Acceptance Matrix

Record exact device model, Android OS version, build tag/SHA, `BetaFeedbackExporter` output, and measured timings for every row.

| ID | Category | Test Procedure | Exact PASS Criteria | Exact FAIL Criteria | Measured Result / Device / Build |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **PDQ-01** | Fresh Launch & Zero-Setup | Launch freshly installed app with Airplane Mode ON, no account, and no model downloaded. | Opens directly to **Today** screen in `< 5 s`; zero crash/ANR; empty state offers immediate capture/ask/reminder without forcing Settings visit. | Crash, forced login/API key screen, blank unresponsive screen, or network error modal blocking launch. | `NOT EXECUTED` |
| **PDQ-02** | Offline Skills & Commitment Loop | While in Airplane Mode, enter `"calc: 245 * 18"` and `"brain dump: send invoice Friday; review contract tomorrow"` in Chat/Today. | Instant skill returns exact `4410` (`< 100 ms`); Brain Dump creates 2 persisted commitments on **Today** with source provenance. | Missing result, crash, or network error required to parse or save commitments. | `NOT EXECUTED` |
| **PDQ-03** | Device Qualification Inspection | Open **Models** tab and compare UI Device Qualification card against `adb shell cat /proc/meminfo` & `dumpsys thermalservice`. | Total RAM tier (`6–7 GB` or `8+ GB`), available MB, battery %, and thermal tier match OS telemetry; `qwen2.5-1.5b-instruct` marked compatible (`>= 6 GB`), `gemma-4-e2b-it` gated (`>= 8 GB`). | Wrong RAM classification, missing thermal status, or offering incompatible 8 GB model as recommended on a <6 GB handset. | `NOT EXECUTED` |
| **PDQ-04** | Qwen 2.5 1.5B Download & SHA-256 | On Wi-Fi, tap download for `qwen2.5-1.5b-instruct` (~`1,597,922,856 B`); observe `ModelDownloadJobService` (API 34+) or `ModelDownloadWorker` (API 26–33). | Ongoing notification displays progress; completes cleanly; SHA-256 matches `c4a9b728...`; model listed as verified in local shelf. | Silent drop, corrupted file accepted without SHA-256 mismatch error, or uncancelable notification. | `NOT EXECUTED` |
| **PDQ-05** | Interrupted Transfer Recovery | Start model download, toggle Wi-Fi OFF / Airplane Mode ON at ~25%, wait 15 s, re-enable Wi-Fi, and resume/retry. | UI reports interrupted connection cleanly; resume/retry completes download and passes full SHA-256 check with zero duplicate/corrupt `.part` artifacts left. | App hangs, reports false `"Succeeded"`, or leaves unrecoverable broken entry blocking future downloads. | `NOT EXECUTED` |
| **PDQ-06** | Qwen 2.5 Cold Load & Warm Benchmark | Load `qwen2.5-1.5b-instruct` via `LiteRtLmRuntime`; run Chat turn + fixed warm benchmark (`runWarmBenchmark`). | Cold load completes cleanly; streams tokens to Chat UI; warm benchmark records first-token & total ms cleanly; `dumpsys meminfo` peak remains stable without OOM. | OOM crash, hang >60 s on load, or garbled/truncated output. | `NOT EXECUTED` |
| **PDQ-07** | Gemma 4 E2B Download & Compatibility Gate | On an `8+ GB` Pixel, download & load `gemma-4-e2b-it` (~`2,588,147,712 B`). Also verify rejection/warning on a `6 GB` device. | `8+ GB` device verifies SHA-256 (`18193810...`) and loads cleanly; `6 GB` device enforces RAM gate with clear user message recommending `Qwen 2.5 1.5B`. | Unhandled `OutOfMemoryError` or silent failure without fallback recommendation. | `NOT EXECUTED` |
| **PDQ-08** | Multimodal Image Input & Cleanup | With `gemma-4-e2b-it` loaded, attach a test document/receipt photo via Android photo picker (`ACTION_OPEN_DOCUMENT`) and ask a vision question. | Image inferred locally (`Content.ImageFile`); answer reflects image content; temporary cached image copy in `cacheDir` deleted after request completes; no broad storage permission requested. | Broad `READ_MEDIA_IMAGES` prompt triggered, image crash, or residual sensitive copy retained in `cacheDir`. | `NOT EXECUTED` |
| **PDQ-09** | CPU / GPU Backend Selection & Fallback | Test `LiteRtBackendPolicy` at Nominal vs Warm/Power-Saver (`Battery Saver ON`) states and observe `backendName` fallback (`GPU` -> `CPU`). | Nominal selects `GPU` (or falls back smoothly to `CPU` if GPU delegate fails); Power Saver / Warm forces `CPU` cleanly without manual intervention or crash. | App crashes on unsupported GPU delegate without attempting `CPU` fallback. | `NOT EXECUTED` |
| **PDQ-10** | `onTrimMemory` & Competing App Pressure | With a local model loaded, open camera/browser/games or dispatch `adb shell am send-trim-memory com.zalmoxis.app RUNNING_CRITICAL` / `MODERATE`. | `AdaptiveModelLoadPolicy.CompetingMemoryCoordinator` releases cached weights/auxiliary buffers; notice banner displayed; SQLite memory/commitments intact; app survives without `SIGKILL`/OOM crash. | Uncaught OOM crash, frozen UI, or corrupted SQLite database after runtime release. | `NOT EXECUTED` |
| **PDQ-11** | Load Circuit Breaker & Recovery | Intentionally trigger 2 consecutive memory/load rejections (e.g., corrupted/oversized test file or simulated low-RAM pressure), then free RAM / pick valid model. | `ModelLoadCircuitBreaker` blocks infinite retry loop after 2 failures with actionable smaller-model hint, and recovers once cooldown (`120 s`) elapses or free RAM rises `+640 MB`. | Infinite retry crash loop or permanent lockout even after restarting/freeing RAM. | `NOT EXECUTED` |
| **PDQ-12** | Native GGUF (`libzalmoxis_gguf.so`) Inference | Side-load a small valid `.gguf` chat model via SAF picker, verify `NativeGguf.probeBackend()` (`"llama.cpp/arm64-cpu-initialized"`), stream response, and tap **Stop** mid-generation. | Probe succeeds on 4 KB and 16 KB page devices; UTF-8 tokens stream cleanly; cancel (`NativeGguf.cancel`) halts decoding within `< 500 ms` with zero JNI crash (`SIGSEGV`/`SIGABRT`). | `UnsatisfiedLinkError`, 16 KB alignment linker error, JNI crash on cancel, or memory leak across 3 reloads. | `NOT EXECUTED` |
| **PDQ-13** | Document Ingestion & OCR Extraction | Import a plaintext `.txt`, `.docx`, `.eml`, `.pdf`, `.vtt` transcript, and an invoice image (ML Kit OCR) via Share Sheet (`ACTION_SEND`) and `Knowledge`. | All supported formats index locally into SQLite/FTS5; candidate commitments queue cleanly to **Today** with source excerpts and SHA-256 provenance. | Crash on compressed/encrypted PDF (must degrade cleanly via `EncryptedPdfDetector`), or untrusted injection string in document alters autonomy tier. | `NOT EXECUTED` |
| **PDQ-14** | Memory Conflict, Supersession & Hard Delete | Save `"Client rate is 100 EUR"`, save conflicting `"Client rate is 150 EUR"`, resolve via **Use new**, verify historical view, then hard-delete and inspect `DEL-CERT-*`. | Conflict quarantined in UI; resolving marks old version `historical`; hard deletion removes node from FTS5, embeddings, edges, and facts (0 search hits) and emits valid SHA-256 `DEL-CERT-*`. | Silent overwrite without quarantine, deleted text still appears in FTS/Chat context, or missing deletion certificate. | `NOT EXECUTED` |
| **PDQ-15** | Offline Speech Recognition (STT) | In Airplane Mode, tap Voice mic in EN and FR locales; also test a locale without offline pack installed (`error 12/13`). | Grants `RECORD_AUDIO` just-in-time; transcribes speech locally with zero network calls; missing locale displays honest error 12/13 guidance without falling back to cloud STT. | Requests mic permission at cold launch, crashes on error 12/13, or silently sends audio over network. | `NOT EXECUTED` |
| **PDQ-16** | Offline Speech Synthesis (TTS / Kokoro) | Install `Kokoro-82M` (~`295 MB`, SHA-256 `e7b931ee...`), test EN + FR voices, remove pack and test Android offline `TextToSpeech` fallback. | Kokoro passes `verifyForPlayback`, speaks clearly in EN/FR; removal cleanly falls back to installed non-network Android TTS voice without choosing network voices. | Silent audio failure, selection of network-required TTS voice, or linkage conflict with `LiteRT-LM`. | `NOT EXECUTED` |
| **PDQ-17** | Full-Duplex Voice Interruption (Barge-In) | Speak a multi-sentence prompt, then interrupt assistant TTS playback at start, middle, and end (`"stop"`, `"attends"`, and natural follow-up). | Speech output halts within target (`<= 200–500 ms` target; manual Stop works unconditionally if hardware AEC unavailable); echo does not self-trigger interruption; conversation context remains intact. | Assistant talks over user uninterrupted, self-triggers on its own speaker echo, or deadlocks audio session. | `NOT EXECUTED` |
| **PDQ-18** | `LiveVoiceService` FGS & Bluetooth Recovery | Start voice on Bluetooth headset/earbuds, then power off/disconnect Bluetooth mid-turn (`ACTION_AUDIO_BECOMING_NOISY`); test `Stop` notification action. | `LiveVoiceService` (`microphone` FGS) shows ongoing Stop notification; Bluetooth disconnect cleanly interrupts & restores `AudioManager` normal mode; tapping notification `Stop` ends capture immediately. | Stuck `MODE_IN_COMMUNICATION` breaking subsequent phone calls/media, or persistent phantom mic indicator after stop. | `NOT EXECUTED` |
| **PDQ-19** | Quick Settings Voice Tile | Add `Zalmoxis Voice` Quick Settings tile, tap from Home screen and lock screen. | Launches `MainActivity` with `voice_capture` quick action reliably on Android 14–16 (`PendingIntent` API 34+ `startActivityAndCollapse`). | Crashes with `PendingIntent` / background activity launch restriction on Android 14–16. | `NOT EXECUTED` |
| **PDQ-20** | Process Death & Device Reboot Persistence | Save facts, rules, commitments, Panic Stop state, and model receipt; run `adb shell am kill com.zalmoxis.app`, reopen, then reboot device completely. | 100% of facts, commitments, audit ledger chain, Panic Stop state, and verified models restore identically; `WorkManager` / `BackgroundCommitmentWorker` stays scheduled across reboot. | Lost commitments, broken SQLite audit chain, or forgotten model verification receipts. | `NOT EXECUTED` |
| **PDQ-21** | Action Approval, Biometric Gate & Panic Kill | Trigger **Follow-Up** draft (`ActionPreviewDialog`), verify payload hash; test biometric gate on device with screen lock; tap **Trigger Panic Stop** during active generation. | Biometric prompt enforces device auth; Panic Stop aborts active model/voice job immediately, blocks MCP `submit_task` (`403`), and writes hash-linked audit entry. | Email client opens without preview dialog, Panic Stop fails to halt active stream, or Panic state resets on app restart. | `NOT EXECUTED` |
| **PDQ-22** | Local Loopback MCP (`127.0.0.1:8765`) | Start Local MCP server in `Workspace -> Agent Bridge`; test unauthorized request (`401`), foreign `Origin` (`401`), `> 64 KiB` body (`413`), valid bearer `status`/`submit_task`, and Stop button. | `specialUse` FGS notification shows while running; `127.0.0.1` rejects missing token & foreign Origin; valid task queues in approval inbox; bound strictly to `127.0.0.1` (verified via `ss -tulnp` / unreachable from LAN). | Listens on `0.0.0.0` / LAN IP, accepts unauthenticated POST, or leaves server running after notification Stop. | `NOT EXECUTED` |
| **PDQ-23** | Portable JSON & `.zalmoxis` Backup Restore | Export JSON (`MemoryFactsPanel`) and `.zalmoxis` AES-256-GCM archive (`TaskDashboardScreen`), uninstall app, reinstall fresh, and re-import. | JSON export round-trips facts & commitments with recomputed vector embeddings; `.zalmoxis` file fails cleanly with wrong passphrase and decrypts with exact passphrase. | Silent truncation, encoding corruption (accented FR/RO characters broken), or unencrypted secret leakage in backup. | `NOT EXECUTED` |
| **PDQ-24** | Direct Update Continuity vs. Play Flavor Isolation | Install persistently signed Direct APK Build `N`, upgrade in-place via `AppUpdateSettings` (or `adb install -r`) to Build `N+1`; verify `com.zalmoxis.app.play` (when flavor added) installs side-by-side without conflict. | Direct `N -> N+1` upgrade preserves SQLite database & Keystore keys seamlessly; Direct and Play package IDs coexist cleanly without data bleed. | `INSTALL_FAILED_UPDATE_INCOMPATIBLE` signing mismatch or wiped local database on upgrade. | `NOT EXECUTED` |
| **PDQ-25** | 30-Minute Thermal & Battery Soak | Run continuous mixed workflow (20+ local inference turns, voice readout, document search, idle background) for 30 min on battery; inspect `dumpsys thermalservice` & `batterystats`. | Zero crashes/ANRs; `DeviceQualificationPolicy` throttles max tokens cleanly if thermal reaches `THROTTLED` and pauses heavy LLM if `CRITICAL` (`Instant Skills`/`Today` stay responsive); idle drain aligns with `< 5%` daily budget target. | Uncontrolled thermal shutdown, runaway background wake-lock drain, or deadlocked inference thread. | `NOT EXECUTED` |

---

## 5. Qualification Sign-Off Gate

Production release readiness (`release_ready: true`) requires:
1. **25/25 PASS** on at least one flagship Pixel (`8–16 GB`, Android 15/16) and core PASS (excluding 8 GB-only `Gemma 4 E2B` load) on a `6 GB` RAM device.
2. Attached `BetaFeedbackExporter` JSON reports, `dumpsys meminfo` snapshots, `logcat` crash-free captures, and real Play Store screenshots (never mockups) archived outside private user data.
3. Zero unresolved `P0` / `P1` security, memory-loss, or data-deletion regressions.
