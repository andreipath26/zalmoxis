# Zalmoxis Android foundation

This is the first Android application foundation. It adapts Google AI Edge
Gallery's local model workflow behind a Zalmoxis-owned on-device runtime
interface; LiteRT-LM is the first runtime adapter.

## What is present

- A Jetpack Compose Android shell with a KILN-inspired charcoal-and-lime dark theme and separate Chat, Downloads, and Settings tabs. Chat, model management, and diagnostics stay in separate spaces while sharing the active runtime and in-progress state.
- Local model import through Android's document picker into private app storage.
- An OnDeviceInferenceRuntime contract and LiteRT-LM adapter that follows the model accelerator order, tries GPU where configured (including Pixel 10), and falls back on initialization failure; chat supports streaming text and Gallery-compatible TGA image input.
- A private local model shelf with size and SHA-256 display, selection, deletion, last-model restoration, local digest verification before loading, and explicit unknown-license labeling for local imports. Invalid receipts keep the model visible for replacement but disable loading. The digest identifies the local file but does not authenticate its publisher.
- Gallery 1.0.24's five LiteRT-LM chat models are catalogued with the source revisions, file sizes, minimum-RAM metadata, sampler defaults, and accelerator order. Gemma 4 E2B is the default required model; other catalog choices remain optional. Downloads keep the existing Android 14+ User-Initiated Data Transfer and WorkManager adapters. Published catalog hashes are checked; models without an upstream hash receive a local SHA-256 receipt after their pinned-size check. The existing Compose controls and screen layout are unchanged.
- Image selection through Android's document picker, copied to private cache and deleted after the request; no broad photo permission.
- On-device speech dictation through Android's on-device recognizer where available; microphone permission is requested only when dictation starts, with no network recognizer fallback.
- User-triggered speech output through ML Kit GenAI TTS audio playback, Android offline TTS fallback, and installed local voice packs; network-required Android voices are never selected. Gallery's TtsTextNormalizer is used for speech segmentation and text cleanup.
- Basic per-turn first-text latency and elapsed-time measurements.
- A fixed-prompt benchmark with one warm-up and three measured runs; raw results are saved as JSON with device and model metadata and can be exported through Android's document picker on explicit request.
- Network access downloads only the pinned public model artifacts from Hugging Face; prompts, inference, and benchmark reports stay on device. No account sign-in, analytics SDK, MCP client, or model-provided tool execution is enabled.
- The model is instructed that it can propose actions but has no tools.

## Build

Use JDK 17 and Android SDK 36. From this directory run:

    ./gradlew :app:assembleDebug

Android SDK 36 was unavailable and the Gradle distribution could not be fetched in the implementation workspace. The branch includes a GitHub Actions workflow configured to assemble the debug APK. Its first two attempts failed before a runner was assigned, so no APK has been produced. Select a compatible LiteRT-LM model
file on-device to use the chat screen. Model architecture, hardware support,
licensing, and redistribution rights are model-specific; inspect those before
packaging model weights.

## Gallery reuse

Reference: https://github.com/google-ai-edge/gallery (Apache-2.0).
Its local model loading, streaming inference, and device-side workflow informed
this foundation. The app calls the standalone LiteRT-LM Kotlin API, which is
also the engine used by Gallery for local inference:
https://github.com/google-ai-edge/LiteRT-LM

Gallery-specific agent tools and non-download network integrations are not wired into Zalmoxis. INTERNET permission is limited to allowlisted public model downloads; prompts, inference, and benchmark reports stay local. Android build and on-device transfer validation remain outstanding.
The Zalmoxis permission engine must remain deterministic and outside the model.
Any future tool call must be represented as a proposal, evaluated against exact
parameters and an expiring grant, and recorded before execution.
