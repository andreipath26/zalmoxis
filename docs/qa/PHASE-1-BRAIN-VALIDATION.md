# Phase 1: Local Brain — Validation Report

Date: 2026-12-08
Branch: `feat/phase-1-local-brain`

## Implemented & Verified in Code
1. **Device Qualification & Resource Budgets (`DeviceQualification.kt`)**:
   - Inspects live `ActivityManager.MemoryInfo` (total RAM GB, available RAM MB, `lowMemory`), `PowerManager` (`isPowerSaveMode`, `currentThermalStatus`), and `BatteryManager` (battery %, charging state).
   - Evaluates `InferenceBudget` (RAM tier `<6 GB`, `6–7 GB`, `8+ GB`, max turn tokens, heavy-inference pause on `CRITICAL` thermal / `<=10%` uncharging battery / low memory).
   - Wired into the `Models` tab (`MainActivity.kt`) with live `RECOMMENDED` / `EXCEEDS RAM` badges on `CatalogDownloadCard` and last-run latency/thermal telemetry.
2. **Realistic Offline Contract & Observable Capability Matrix (`OfflineContract.kt`)**:
   - Evaluates live `ConnectivityManager` network status, loaded `.litertlm` model state, speech recognition, and offline TTS readiness.
   - Explicitly publishes zero cloud telemetry and local-only crash/audit logs.
   - Wired into `V2Workspace` (`ZalmoxisV2Components.kt`) and Chat (`offline status` / `offline contract`).
3. **Three-Tier Execution Engine (`ThreeTierExecutionEngine.kt`)**:
   - **Tier 1 (`InstantSkills`)**: Sub-100ms zero-LLM math, unit conversions, and date math.
   - **Tier 2 (`DeterministicWorkflowCatalog` + `DeterministicWorkflowRunner`)**: Audited local workflows (`run daily brief`, `offline status`, `run memory backup`) with SHA-256 `auditHash` and approval gating.
   - **Tier 3 (`FunctionGemmaToolParser` + `AgentReasoningLoop`)**: Parses `call:toolName{...}` proposals from local model output, validates registered tools and required parameters, executes read-only `ASSIST` tools, and forces `ACT`/`DELEGATE` proposals through `ActionPreviewDialog` (never self-authorizing).
4. **Python Brain Evaluation Harness (`core/brain/`)**:
   - `FunctionGemmaEvaluator`, `NeedleInHaystackEvaluator`, and `DeviceQualificationGate` verified via `python3 -m unittest discover -s core/brain/tests -p "test_*.py" -v`.

## External / Hardware-Gated Items (Not Fabricated)
- **Native `llama.cpp` / KILN JNI & Maple Preview 20B-A1B**: `KilnLlamaCppRuntime` remains fail-closed (`UnsupportedOperationException`) until native C++/NDK `llama.cpp` bindings and `.gguf` weights are integrated.
- **OpenWakeWord / Whisper / Piper / Silero neural VAD / HuBERT prosody**: Require bundled native/ONNX model packs; currently Android on-device ASR, `AdaptiveVoiceGate` RMS VAD, `TurnRecovery`, and Kokoro/Android offline TTS are active.
- **Physical Target Device Performance Gate**: Real-device latency, tokens/s, RAM headroom, battery drain, and thermal throttling curves must be measured on physical target hardware.
