# Third-party notices and clearance inventory

Preliminary source-level inventory, 2026-12-09. Not the final notices for an
actual APK/AAB, container or hosted build. Preserve each applicable original
copyright statement, LICENSE, NOTICE and required attribution in distributed
artifacts and an accessible in-app legal screen.

| Component | Source / observed evidence | Status |
|---|---|---|
| Google AI Edge Gallery | https://github.com/google-ai-edge/gallery/tree/f897c22cb4a09a5b1f6746407ce5bf6573872436 | Apache-2.0; ImageUtils.encodeTga and TtsTextNormalizer copied/adapted in Android sources; preserve upstream notice |
| LiteRT-LM 0.20.1 | https://github.com/google-ai-edge/LiteRT-LM/blob/main/LICENSE | Apache-2.0 upstream; verify resolved artifact |
| llama.cpp | https://github.com/ggml-org/llama.cpp/blob/a7a98e0fffed794396b3fbad4dcdbbc184963645/LICENSE | MIT at exact CMake pin; full text included |
| KILN | https://github.com/andreipath26/KILN/blob/main/LICENSE | MIT upstream; map incorporated files |
| Aletheia Framework | https://github.com/andreipath26/aletheia-framework/blob/main/LICENSE | MIT upstream; map incorporated files |
| Agent Reach | https://github.com/Panniantong/Agent-Reach/blob/main/LICENSE | MIT upstream; distinguish reference from copied source |
| AIR / AI-ASSISTANT | https://github.com/andreipath26/Air ; https://github.com/andreipath26/AI-ASSISTANT | No license file located in inspected trees; verify ownership/lineage |
| MCP Kotlin SDK 0.16.0 and TypeScript server 2.0.0 | https://github.com/modelcontextprotocol/kotlin-sdk ; https://github.com/modelcontextprotocol/typescript-sdk | Current upstream texts indicate MIT/Apache transition; exact package terms and notices unresolved |
| Kotlin, Compose, AndroidX, coroutines, OkHttp, jsoup, MediaPipe | android/app/build.gradle.kts | Common upstream permissive licenses; exact resolved direct/transitive/native artifacts not yet inventoried |
| ML Kit OCR and GenAI speech | https://developers.google.com/ml-kit/terms ; https://developers.google.com/ml-kit/genai-terms | Service/API terms separate from Apache source licenses; review applicable speech preview and distribution restrictions |
| Cloudflare Agents, OAuth provider, jose, zod, Wrangler, TypeScript, workers types | bridge/*/package.json | Resolve exact package versions, licenses and transitive dependencies |
| Python base image / OS packages | server/Dockerfile (python:3.12-slim) | Pin digest and inventory actual container packages including reciprocal obligations |
| Gradle wrapper JAR and build tools | android/gradle/wrapper/gradle-wrapper.jar | Verify binary origin and exact license obligations |
| NectarLink | https://github.com/thtbee/nectarlink | Internal assessment reports CC-BY protocol, MPL library, GPL app; verify actual copied material; do not assume GPL code is absent without provenance audit |
| XERJ, RAGFlow and other reference repos | docs/decisions/ | Distinguish design references, separately deployed tools and incorporated code |
| UI artwork, SVG mockup, fonts and other assets | docs/assets and Android resources | Verify creator rights and exact source; no blanket claim |

Upstream license copies in LICENSES/third-party are reference records. MCP
main-branch reference copies are not substitutes for version-specific licenses.

## Downloadable model inventory

| Artifact | Source | Current review |
|---|---|---|
| Gemma 4 E2B IT | https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/tree/6e5c4f1e395deb959c494953478fa5cec4b8008f | Gallery 1.0.24 catalog; Apache-2.0 model card; pinned revision and size |
| Gemma 4 E4B IT | https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/tree/28299f30ee4d43294517a4ac93abd6163412f07f | Gallery 1.0.24 catalog; Apache-2.0 model card; pinned revision and size |
| Gemma 3n E2B IT | https://huggingface.co/google/gemma-3n-E2B-it-litert-lm/tree/ba9ca88da013b537b6ed38108be609b8db1c3a16 | Gallery 1.0.24 catalog; Gemma terms; pinned revision and size |
| Gemma 3n E4B IT | https://huggingface.co/google/gemma-3n-E4B-it-litert-lm/tree/297ed75955702dec3503e00c2c2ecbbf475300bc | Gallery 1.0.24 catalog; Gemma terms; pinned revision and size |
| Gemma 3 1B IT | https://huggingface.co/litert-community/Gemma3-1B-IT/tree/42d538a932e8d5b12e6b3b455f5572560bd60b2c | Gallery 1.0.24 catalog; Gemma terms; pinned revision and size |
| Legacy Qwen2.5 1.5B Instruct | https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/tree/19edb84c69a0212f29a6ef17ba0d6f278b6a1614 | Removed from the built-in Gallery-aligned catalog; existing imported copies remain user-managed |
| Kokoro-82M | https://huggingface.co/litert-community/Kokoro-82M | Upstream weights Apache-2.0; verify exact digest/revision, voice assets and attribution |
| Phonon 31M | https://huggingface.co/litert-community/phonon-31m-en | Internal attribution labels Apache-2.0; verify codec, voice assets and exact conversion |
| PocketTTS | https://huggingface.co/litert-community/pocket-tts | CC-BY-4.0 model card; credit Kyutai, conversion and modifications, link https://creativecommons.org/licenses/by/4.0/; verify exact artifact |
| Imported GGUF/LiteRT and other models | User-supplied | Unknown until individual provenance/terms established; no redistribution clearance implied |

The current voice pack URLs use mutable main revisions with pinned hashes.
Pin immutable revisions and record source/terms snapshots before distribution.
Model hashes establish identity, not rights. Do not market, bundle or mirror
unreviewed assets as commercially cleared. Model downloads and remote provider
use require applicable terms review even when not bundled.

## Release obligations

Produce artifact-specific resolved dependency/SBOM inventory, including native
statically linked code, resources, transitive libraries and container packages.
Collect exact licenses and notices, check source-offer/copyleft requirements,
verify rights to all models and assets and expose notices to recipients. An
unresolved license, incompatible dependency or unknown provenance blocks
commercial publication of the affected artifact. Preserve statutory exceptions
and all independent third-party grants.
