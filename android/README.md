# Zalmoxis Android foundation

This Android app adapts Google AI Edge Gallery's local model workflow behind
Zalmoxis's on-device runtime interface. LiteRT-LM is the first runtime adapter.

## What is present

- Jetpack Compose screens for Chat, Voice, Models, Knowledge, Workspace, and
  Today. This Gallery parity work does not change screen layout or styling.
- Local model import through Android's document picker into private app storage.
- A LiteRT-LM adapter that follows each Gallery model's configured accelerator
  order, tries GPU where configured (including Pixel 10), and falls back when
  engine initialization fails. It streams text and uses Gallery's TGA image
  encoding after bounded image decoding.
- One native LiteRT conversation per UI conversation. Saved complete turns are
  restored only into a new native conversation and are trimmed against the
  active model's native token count and context budget.
- Gallery 1.0.24's five LiteRT-LM chat models with pinned revisions, sizes,
  minimum-RAM metadata, sampler defaults, and accelerator order. Gemma 4 E2B is
  the default required model. Catalog identity is checked against the local
  provenance receipt before Gallery-specific settings are applied.
- Verified private model storage, explicit license/source labels, and the
  existing Android 14+ user-initiated transfer and WorkManager download
  adapters.
- On-device speech dictation through ML Kit GenAI where available, with Android
  on-device recognition fallback and no network recognizer fallback.
- User-triggered speech output through ML Kit GenAI TTS, Android offline TTS,
  and installed local voice packs. ML Kit audio events are streamed to PCM
  playback using Gallery's media audio attributes, chunk size, and bounded drain.
- First-text latency and elapsed-time metrics, plus the existing fixed-prompt
  benchmark and JSON export.
- Zalmoxis's separate public-web research, MCP, memory, and workspace
  capabilities remain governed by their existing settings and approval paths;
  they are not executed by the LiteRT chat adapter.
- `ModelImportPreflight` is the shared typed admission boundary for LiteRT-LM
  and GGUF. It records artifact identity, format, capabilities, catalog RAM
  requirements, conservative resident-memory estimate, device memory/thermal/
  battery state, selected backend, context budget, fit level, and typed
  rejection reasons before native initialization. `ModelFitAdvisor` uses the
  same report to rank compatible catalog models by fit, speed, quality, and
  chat suitability.

The report is an estimate, not a guarantee of successful allocation or speed.
LiteRT-LM and GGUF both run through the same admission policy; LiteRT-LM then
uses the selected backend/context plan for initialization. Native failures are
still handled by each runtime's existing recovery and circuit-breaker logic.

## Build

Use JDK 17 and the Android SDK version configured in `app/build.gradle.kts`.
From this directory, build the debug APK:

    ./gradlew :app:assembleDebug

The Android GitHub Actions workflow runs the debug build, unit tests, and
instrumentation-test APK assembly.

## Device acceptance

Install the pinned Gemma 4 E2B model from Models, connect the target Android
device with USB debugging enabled, then run:

    ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.zalmoxis.app.GalleryRuntimeDeviceAcceptanceTest

The Gemma chat acceptance test skips when the pinned model is absent. The
offline speech acceptance test checks that synthesis completes through the
device's offline speech path. GitHub Actions can assemble these tests but cannot
verify model inference or audible playback on a physical Pixel.
