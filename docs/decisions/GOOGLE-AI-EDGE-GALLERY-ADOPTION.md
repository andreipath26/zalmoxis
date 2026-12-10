# Google AI Edge Gallery 1.0.24 capability parity

**Reference release:** Android 1.0.24, commit `f897c22cb4a09a5b1f6746407ce5bf6573872436`, live catalog `model_allowlists/1_0_24.json`. This section is the current parity target and supersedes older “two pinned models” and “no tools” statements lower in this historical adoption record.

## Catalog coverage target

The official 1.0.24 catalog contains 16 source entries; the table below covers the 15 entries adopted by Zalmoxis. They are task engines, not 15 general chat models. A downloaded model must be routed only to the compatible runtime and task UI.

| Official entry | Gallery task | Catalog size | Zalmoxis status on this branch |
|---|---|---:|---|
| Gemma-4-E2B-it | Chat, Prompt Lab, images/audio, Agent Skills, MCP | 2.59 GB | Updated MTP model is pinned; multimodal chat and shared app-tool routing are wired, with an MTP on/off setting; build/device validation pending |
| Gemma-4-E4B-it | Same tasks as E2B | 3.66 GB | Updated MTP model is pinned; multimodal chat and shared app-tool routing are wired, with an MTP on/off setting; build/device validation pending |
| Gemma-3n-E2B-it | Chat, Prompt Lab, Ask Image, Audio Scribe | 3.66 GB | Chat catalog, image/audio input, Prompt Lab, and shared app-tool fallback are wired; build/device validation pending |
| Gemma-3n-E4B-it | Same task coverage as E2B | 4.92 GB | Chat catalog, image/audio input, Prompt Lab, and shared app-tool fallback are wired; build/device validation pending |
| Gemma3-1B-IT | Text chat, Prompt Lab | 584 MB | Text chat catalog and Prompt Lab are wired; build/device validation pending |
| EmbeddingGemma-2 740M | Text/image/audio embeddings; semantic photo/video search; Decision Lab | 485 MB | Downloadable task model, text/image/audio embedding runtime, local photo/video search, and local Decision Lab UI are present; audio search lacks a user flow; build/device validation pending |
| MobileActions-270M | Seven predefined Android actions | 289 MB | FunctionGemma runtime proposes all seven actions; app previews and consent-gates execution; build/device validation pending |
| Magic touch | Interactive image segmentation | 31 MB | Downloadable task model and interactive image pick/tap/cutout/save flow are present; build/device validation pending |
| ML Kit ASR (Basic) | Device-managed dictation | System-managed | Basic profile is requested when Advanced is unavailable; runtime downloads models when offered; device availability/voice UI validation pending |
| ML Kit ASR (Advanced) | Device-managed dictation on supported devices | System-managed | Advanced profile is attempted first and downloaded when available; Basic is the fallback; device availability/voice UI validation pending |
| Parakeet TDT 0.6B ASR v3 | Local ASR, including Romanian | 615 MB | Downloadable model and offline dictation path are wired for its declared languages; build/device validation pending |
| ML Kit TTS | Device-managed speech synthesis | System-managed | ML Kit on-device synthesis and system offline TTS paths are available; installed voice profile varies by device |
| Kokoro 82M | Local multilingual speech synthesis | 295 MB | Downloadable model is routed into the MediaPipe Kokoro runtime for matching locales; build/device validation pending |
| PocketTTS 100M | Local speech synthesis | 760 MB | Downloadable model is routed into the MediaPipe TTS runtime for matching locales; build/device validation pending |
| Phonon 31M | US-English speech synthesis | 87 MB | Downloadable model is routed into the MediaPipe TTS runtime for English (US); build/device validation pending |

The displayed row sizes are the base catalog sizes; Gemma 4 downloads pin Gallery's updated MTP file revisions (2.583 GB E2B and 3.654 GB E4B) and expose the on/off setting for new conversations. Sizes are rounded decimal catalog sizes, not RAM requirements. Gemma 4 E2B’s catalog minimum is 8 GB RAM and E4B’s is 12 GB. Gallery also publishes faster decoding model variants for selected workloads; variant availability must follow its current catalog/settings data rather than being inferred from these base entries.

## Separate Android and special-demo capabilities

Gallery also uses Android’s default speech recognizer and system TTS, whose languages depend on installed device services and voices. On eligible hardware/builds it uses Gemini Nano through AICore for on-device chat, XR Language Teacher, and Decision Lab. A separate fixed-question document demo uses MedGemma 2 E4B with EmbeddingGemma 2; that is document retrieval, not general web search. Compatible sideloads are an import path, not additional official catalog entries.

Web search/research is a tool capability, not a model weight: keyword search requires a search-capable app/MCP tool, and known-URL retrieval requires a fetch tool. Gemma 4 Agent Skills can invoke configured Wikipedia/MCP tools; loading the same weights into plain chat does not provide web access. In Zalmoxis, model selection and tool availability must remain separate, with app-owned tools exposed to every compatible local chat model through either its native API or the bounded app-side fallback.

## Official speech language profiles

- **ML Kit ASR Basic:** English (US), French, Italian, German, Spanish (Spain), Hindi, Japanese, Portuguese (Brazil), Turkish, Polish, Mandarin (Simplified and Traditional), Korean, Russian, Vietnamese.
- **ML Kit ASR Advanced:** English (US), Korean, Spanish (Spain), French, German, Italian, Portuguese (Portugal), Mandarin (Simplified and Traditional), Japanese, Thai, Russian, Dutch, Danish, Swedish, Polish, Hindi, Vietnamese, Indonesian, Arabic (Saudi Arabia), Turkish.
- **Parakeet TDT v3:** Bulgarian, Croatian, Czech, Danish, Dutch, English (US), Estonian, Finnish, French, German, Greek, Hungarian, Italian, Latvian, Lithuanian, Maltese, Polish, Portuguese (Portugal), Romanian, Russian, Slovak, Slovenian, Spanish (Spain), Swedish, Ukrainian.
- **ML Kit TTS:** Danish, German, English (UK/US), Spanish (Spain/US), French (Canada/France), Hindi, Indonesian, Italian, Japanese, Korean, Norwegian Bokmål, Dutch, Polish, Portuguese (Brazil), Russian, Swedish, Turkish.
- **Kokoro 82M:** English (UK/US), Spanish (Spain), French, Hindi, Italian, Portuguese (Brazil), Japanese, Chinese (China).
- **PocketTTS 100M:** English (US), French, German, Spanish (Spain), Italian, Portuguese (Brazil), Dutch.
- **Phonon 31M:** English (US) only.

For Romanian dictation, Parakeet is the explicit Gallery match. None of the listed neural TTS engines advertises Romanian; the Android system TTS voice inventory must be checked on-device. Gemma 4’s multilingual model-card languages do not imply matching mic-recognition or speech-synthesis coverage. XR Language Teacher lists English, Chinese, French, Spanish, Korean, Hindi, Japanese, German, Italian, Portuguese, Thai, Vietnamese, Arabic, and Russian, filtered by available ASR/TTS engines.

## Completion gates

- Every in-scope official catalog entry has a typed task/runtime registration, model provenance and licensing review, compatible download/install route (where it is a downloadable model), and an explicit device qualification rule.
- Every task has an accessible user flow: chat/Prompt Lab, image/audio tasks, embeddings and media search, Android actions, segmentation, ASR, or TTS as appropriate.
- ASR/TTS language availability comes from the actual selected engine and device support, not from the chat model’s language claims.
- The model selector exposes task-compatible models and never offers ASR, TTS, embedding, action, or segmentation weights as chat models.
- App tools (web/MCP/search/memory/workspace/actions) are available across local chat models without weakening existing approvals, egress checks, or Emergency Stop.
- AICore prompt generation, system-managed AICore Decision Lab, and a phone-based language-practice flow are present. XR glasses projection/relay remains hardware-specific. The fixed-question document demo uses user-imported MedGemma with EmbeddingGemma retrieval over a selected local text document; no BMBL source file is bundled, and this is not general search.
- Dictation UI lists the catalog language profiles; actual availability is determined at run time by the installed engine/model.
- CI builds all included runtimes; device acceptance covers download, load, task invocation, interruption/cancellation, storage/RAM, and offline behavior.

---
# Historical implementation record

**Status:** implementation baseline started, 2026-11-23.

## Adopted now

- LiteRT-LM Android runtime, pinned to com.google.ai.edge.litertlm:litertlm-android:0.18.1. Kotlin 2.3.20 is selected because LiteRT-LM 0.18.x publishes Kotlin 2.4 metadata and its current getting-started guide requires Kotlin 2.3 or newer.
- Gallery's local model flow: explicit local file selection, import into app-private storage, background initialization, and streaming text display.
- Gallery's model-manager pattern: a private model shelf with selection, deletion, and restoration of the last-used model.
- Local model provenance: imports receive a private SHA-256 receipt, selected-file source label, import time, and explicit unknown-license state; the digest is checked before load. It identifies the local artifact but does not authenticate the publisher or validate licensing.
- Gallery's inference observability pattern: show first-text latency, total generation time, and stream-event counts. Stream events are not presented as a benchmark token count.
- A repeatable warm benchmark: one discarded warm-up, then three fresh-conversation measurements on a fixed prompt; device, model SHA-256, runtime/backend, latency, elapsed time, and event counts are saved to a private JSON report that the user can export through Android's document picker.
- Gallery's device-first inference shape: the initial runtime uses CPU as a universal fallback. The adapter can grow backend selection and measurement after checking supported hardware/model combinations.
- Voice input/output: on-device Android speech recognition and user-triggered Android TTS that selects an installed voice reporting no network requirement.

## Build and measurement

The app includes a fixed-prompt warm benchmark that saves raw local JSON samples, model SHA-256, and device metadata; the report can be exported by explicit user action. A branch-scoped GitHub Actions workflow is configured to install Android SDK 36, assemble a debug APK, and upload it as an artifact. The first two attempts failed before a runner was assigned, so the build remains unverified.

## Security boundary

Gemma 4 currently receives LiteRT-LM native tools. PR #78 adds a bounded app-side tool protocol for other local chat models and routes calls through the same typed handlers, approval broker, egress policy, and Emergency Stop checks. A model proposal never authorizes or executes a consequential action by itself. MCP submissions are queued for user review; Gallery's automatic execution and “always allow” behavior are not adopted.

Zalmoxis includes public research and other explicitly enabled network flows in addition to model downloads; prompts remain on-device unless the user selects an enabled cloud provider and accepts its existing disclosure and policy checks. Gallery's Firebase analytics/messaging and Hugging Face OAuth setup are not adopted. Each new model revision and bundled weight still requires source-integrity, model compatibility, licensing, and redistribution review.

## Gallery capability adoption map

This map covers the rest of the Gallery surface found in its current Android source and project README. The entries extend the integration plan; they do not remove or rewrite Zalmoxis roadmap requirements.

| Gallery capability | Zalmoxis use | Current state / integration boundary |
|---|---|---|
| LiteRT-LM local model inference | Local chat, later image/audio-capable model sessions | An OnDeviceInferenceRuntime contract and LiteRT-LM CPU adapter are implemented. Add accelerator selection only with device/model measurements. |
| Model discovery and downloads | Discover compatible local models and manage them | The local shelf and two pinned public catalog entries are implemented. Catalog metadata binds repository, immutable revision, exact filename, size, SHA-256, Apache-2.0 label, RAM guidance, and modality. The shared verified transfer engine routes API 34+ user-initiated work to UIDT and API 26–33 to WorkManager; the Compose controls show progress, allow cancellation/retry, and refresh the shelf only after verified install. Local receipt verification still detects file changes but does not authenticate the publisher or grant runtime compatibility. Build and device transfer remain unverified. |
| Model benchmark and device metrics | Target-phone model gate and reproducible performance records | Fixed-prompt warm benchmark is implemented with first-text latency, elapsed time, and stream events. Extend with engine-reported token counts, prefill/decode measurements, memory, temperature, and battery where the runtime exposes them; do not infer tok/s from event count. |
| Image and audio input | Local document/photo/audio workflows | Image attachment is implemented through Android's document picker and a private temporary file, with no broad media permission; models must support vision. Speech-to-text dictation uses Android's available on-device recognition service. Direct audio-to-model input remains a separate model capability and needs explicit permission/capability checks. |
| Speech recognition and synthesis | Voice interaction in the roadmap | On-device dictation uses Android SpeechRecognizer on API 31+ when available; RECORD_AUDIO is requested only after a tap and there is no network-recognition fallback. Offline speech output is user-triggered and filters installed Android TTS voices to those reporting that network access is not required. Voice inventory and quality still vary by device; model-based ASR remains a separate capability. |
| Embeddings and semantic media search | Provenance-aware memory and document retrieval | Gallery's on-device embedding and media-search flows are a strong implementation reference for local embedding, index creation, and retrieval evaluation. Integrate behind a Zalmoxis memory-provider contract and compare relevance, deletion, identity isolation, latency, and storage use. |
| Agent skills, MCP, JavaScript, and Android intents | Future bounded workflows and integrations | Reuse typed schemas, status presentation, and consent UX as design references. Keep tools unregistered in the base conversation. Every future invocation must pass Zalmoxis's exact-parameter policy gate and audit path; never accept Gallery's automatic execution or “always allow” as the authority. |
| Mobile Actions and FunctionGemma demos | Local function-call experiments | Useful as a controlled simulator for measuring proposal quality and malformed calls. It does not replace Android platform permission checks or Zalmoxis authorization. |
| Prompt Lab | Prompt and model regression workflow | Build a local prompt-evaluation screen on top of the current benchmark/report format, with versioned prompt cases and explicit memory/privacy assertions. |
| DataStore, WorkManager, and model-download workers | Persist settings and run user-visible transfers | Use pinned public catalog entries, expected size and SHA-256, license metadata, storage preflight, resumable Range transfer, visible progress/cancel/retry, and verified atomic install with provenance. Keep credentials out of durable work input; do not run inference or consequential actions as invisible background work. |
| Firebase analytics and messaging | No current Zalmoxis requirement | No Firebase SDK, telemetry, or messaging is present. The INTERNET permission is limited to allowlisted public model downloads. Any later telemetry or push behavior needs an explicit product and privacy decision. |
| XR, video moments, and media cards | Possible multimodal workflows | Gallery proves these are buildable on-device experiences; map them to concrete Zalmoxis memory or ingestion tasks before adding their UI and dependencies. |

The Gallery repository is an experimental application, not a drop-in library module. The reusable technical seam is LiteRT-LM plus selected model-management, streaming, device-measurement, and media-processing patterns. Zalmoxis remains a separate app and retains its own runtime, memory, policy, and audit contracts.

## Sources

- AI Edge Gallery source and Apache-2.0 license: https://github.com/google-ai-edge/gallery
- Gallery Android app build: https://github.com/google-ai-edge/gallery/blob/main/Android/src/app/build.gradle.kts
- LiteRT-LM Kotlin getting started: https://github.com/google-ai-edge/LiteRT-LM/blob/main/docs/api/kotlin/getting_started.md
- LiteRT-LM Android artifacts: https://maven.google.com/web/index.html#com.google.ai.edge.litertlm:litertlm-android

## Follow-on integration boundaries

1. The pinned public model catalog, shared verified transfer engine, and Compose controls are implemented in source. The coordinator routes API 34+ user-initiated transfers to UIDT and API 26–33 to WorkManager; source/revision, integrity, license, progress, cancellation, retry, and private shelf installation are covered. Android build and device transfer validation remain outstanding. Future catalog entries, gated sources, or bundled weights still require separate model compatibility, source-integrity, license, and redistribution review.
2. The runtime interface is in place. Implement and compare a KILN/llama.cpp adapter on target phones and supported model formats before claiming Android GGUF/KILN support.
3. Keep all action proposals in a deterministic authorization pipeline; never register an automatically executed tool with model inference.
4. Preserve Gallery's device/performance visibility and connect it to measured phone acceptance gates.

## Pinned model-download integration (2026-11-23)

The first catalog batch is limited to public LiteRT-LM artifacts with a pinned repository commit, exact filename, expected byte count, SHA-256, and Apache-2.0 label. Candidate entries:

| Catalog entry | Source | Artifact | Size | RAM / modality | SHA-256 |
|---|---|---|---:|---|---|
| Qwen2.5 1.5B Instruct | [litert-community/Qwen2.5-1.5B-Instruct](https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/tree/5e6e7a58d03777898b31330a15d2e0a5a9107de3) at revision `5e6e7a58d03777898b31330a15d2e0a5a9107de3` | `Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm` | 1,597,922,856 bytes | 6 GB guidance / text | `c4a9b7289365ab80fe599b844b77ad253eb3c53fb0e5d963d699146a6f01255e` |
| Gemma 4 E2B Instruct | [litert-community/gemma-4-E2B-it-litert-lm](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/tree/6e5c4f1e395deb959c494953478fa5cec4b8008f) at revision `6e5c4f1e395deb959c494953478fa5cec4b8008f` | `gemma-4-E2B-it.litertlm` | 2,588,147,712 bytes | 8 GB guidance / text, image, audio | `181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c` |

The listed sizes and digests pin the expected artifacts; they do not replace checking each upstream model card and license. Catalog downloads contact Hugging Face. Model prompts, inference, imported files, and benchmark reports remain on-device; no prompts or reports are uploaded by the downloader. The Compose catalog controls let the user start a transfer, cancel it while queued or running, review byte progress, and retry a failed or cancelled transfer. The button shows “Installed” after verified installation; the user then chooses “Load” from the model shelf. A transfer never starts inference automatically.

The transfer worker must accept only a catalog identifier, construct URLs from allowlisted fields, follow HTTPS redirects only to Hugging Face hosts, preflight app-private storage, resume only after validating HTTP range metadata, and check exact size and SHA-256 before atomically installing the file with a provenance receipt. Partial files must not appear in the loadable model shelf. No bearer token belongs in persisted WorkManager input; this first catalog contains public entries only.

The implemented coordinator routes API 34+ user-initiated downloads through Android User-Initiated Data Transfer jobs and uses WorkManager on API 26–33. It exposes one observable state contract for progress, cancellation, retry, and errors. Android 16's JobScheduler quota caveat is addressed by the API 34+ route for long user-started transfers; the fallback remains for older supported devices. The Compose catalog controls are now wired to this coordinator and refresh the private model shelf after verified install. This source is not release-verified until the Android build and an on-device transfer both succeed.

## Additional model-source references

- Qwen model card: https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct
- Gemma 4 model card: https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm
- Android long-running WorkManager guidance: https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running
- Android User-Initiated Data Transfer guidance: https://developer.android.com/develop/background-work/background-tasks/uidt
