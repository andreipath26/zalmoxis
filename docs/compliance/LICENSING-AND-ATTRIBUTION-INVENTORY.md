# Licensing, Third-Party Attribution Inventory & Brand Verification

**Document Date:** 2026-12-09  
**Audited Manifests:** [android/app/build.gradle.kts](../../android/app/build.gradle.kts), [android/build.gradle.kts](../../android/build.gradle.kts), [android/app/src/main/cpp/CMakeLists.txt](../../android/app/src/main/cpp/CMakeLists.txt), [bridge/auth-server/package.json](../../bridge/auth-server/package.json), [bridge/mcp-server/package.json](../../bridge/mcp-server/package.json), [ModelCatalog.kt](../../android/app/src/main/kotlin/com/zalmoxis/app/ModelCatalog.kt), [KokoroPack.kt](../../android/app/src/main/kotlin/com/zalmoxis/app/KokoroPack.kt), [ExtraVoicePacks.kt](../../android/app/src/main/kotlin/com/zalmoxis/app/ExtraVoicePacks.kt), [android/VOICE_MODEL_ATTRIBUTION.md](../../android/VOICE_MODEL_ATTRIBUTION.md)

---

## 1. Repository Project License Status (Critical Disclosure)

**No root `LICENSE` file is published in this repository as of 2026-12-09.**

As stated in [README.md](../../README.md#L281-L283):
> *"No repository-wide license has been published at this time. Public source visibility does not itself grant permission to copy, modify or redistribute this repository."*

**Important Internal Discrepancy to Resolve Before Release:**
- [docs/compliance/LICENSING-AND-CONTRIBUTOR-AGREEMENTS.md](./LICENSING-AND-CONTRIBUTOR-AGREEMENTS.md) (dated `2026-11-30`) contains an unratified draft citing **Apache License 2.0** and DCO 1.1.
- [ROADMAP.md](../../ROADMAP.md#L221-L224) outlines **AGPL-3.0-or-later** + commercial dual-licensing + Contributor CLA.
- Neither license has been formally adopted, signed off by the repository owner, or committed as a root `LICENSE` file. **No open-source or proprietary project license is effective until the repository owner explicitly approves the licensing model and publishes the canonical root `LICENSE` / `NOTICE` files (and reconciles `LICENSING-AND-CONTRIBUTOR-AGREEMENTS.md` and `README.md`).**
- **Note on Commercial Play Store Compatibility:** If `AGPL-3.0-or-later` is chosen for the community codebase while shipping proprietary Play Store features or Play Billing integration, the copyright owner must either hold sole copyright (or a CLA allowing dual-licensing) and verify compatibility with Google Play's Developer Distribution Agreement and Google APIs Terms of Service (`ML Kit`).

---

## 2. Android Gradle Dependencies Inventory (`android/app/build.gradle.kts` & `android/build.gradle.kts`)

Every declared dependency and plugin in [android/app/build.gradle.kts](../../android/app/build.gradle.kts) and [android/build.gradle.kts](../../android/build.gradle.kts) is audited below:

| Maven Coordinate / Plugin | Version | Configuration | Upstream License / Terms | Distribution Scope & Attribution Action |
| :--- | :--- | :--- | :--- | :--- |
| `com.android.application` (AGP) | `9.3.1` | Build plugin | Apache-2.0 / Android SDK License | Build toolchain only |
| `org.jetbrains.kotlin.plugin.compose` / KGP | `2.4.20` | Build plugin | Apache-2.0 | Build toolchain + Kotlin stdlib (Apache-2.0) |
| `com.squareup.okhttp3:okhttp` | `4.12.0` | `implementation` | **Apache-2.0** | Bundled in APK/AAB; include Apache-2.0 notice |
| `com.google.mlkit:text-recognition` | `16.0.1` | `implementation` | **Google APIs Terms of Service** (`developers.google.com/ml-kit/terms`) | Proprietary Google SDK wrapper; **incompatible with pure F-Droid FOSS builds** (non-free Play/ML Kit terms); requires Google attribution/ToS review for Play & Direct distribution |
| `com.google.mediapipe:tasks-text` | `0.10.32` | `implementation` | **Apache-2.0** | Bundled in APK/AAB; preserve Apache-2.0 `NOTICE` |
| `com.google.mediapipe:tasks-audio` | `1.2.2` | `implementation` | **Apache-2.0** | Bundled in APK/AAB (used by `EmbeddedKokoro`); preserve Apache-2.0 `NOTICE` |
| `org.jsoup:jsoup` | `1.21.1` | `implementation` | **MIT License** | Bundled in APK/AAB; include MIT copyright & permission notice |
| `androidx.activity:activity-compose` | `1.13.0` | `implementation` | **Apache-2.0** | Bundled in APK/AAB; preserve Apache-2.0 `NOTICE` |
| `androidx.compose:compose-bom` (`ui`, `ui-tooling-preview`, `material3`) | `2026.09.00` | `implementation` | **Apache-2.0** | Bundled in APK/AAB (includes Material 3 / Compose UI & standard icons); preserve Apache-2.0 `NOTICE` |
| `androidx.work:work-runtime-ktx` | `2.12.0` | `implementation` | **Apache-2.0** | Bundled in APK/AAB; preserve Apache-2.0 `NOTICE` |
| `com.google.ai.edge.litertlm:litertlm-android` | `0.18.1` | `implementation` | **Apache-2.0** | Bundled in APK/AAB; preserve Apache-2.0 `NOTICE` (verify transitive native `.so` alignment & third-party notices in AAR) |
| `com.google.mlkit:genai-speech-recognition` | `1.0.0-alpha2` | `implementation` | **Google APIs Terms of Service / Android ML Kit GenAI Terms** | Proprietary Google API client interacting with on-device AICore / Google Speech Services; alpha stability & commercial redistribution terms must be verified against GA release notes prior to Play Production |
| `com.google.mlkit:genai-text-to-speech` | `1.0.0-alpha1` | `implementation` | **Google APIs Terms of Service / Android ML Kit GenAI Terms** | Proprietary Google API client; alpha stability & commercial terms must be verified prior to Play Production |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` | `1.10.2` | `implementation` | **Apache-2.0** | Bundled in APK/AAB; preserve Apache-2.0 `NOTICE` |
| `io.modelcontextprotocol:kotlin-sdk-server` | `0.16.0` | `implementation` | **MIT License** | Bundled in APK/AAB; include MIT notice |
| `io.ktor:ktor-server-cio` | `3.5.2` | `implementation` | **Apache-2.0** | Bundled in APK/AAB; preserve Apache-2.0 `NOTICE` |
| `androidx.compose.ui:ui-tooling` | (via Compose BOM) | `debugImplementation` | **Apache-2.0** | Debug builds only; excluded from release APK/AAB |
| `junit:junit` | `4.13.2` | `testImplementation` | **Eclipse Public License 1.0 (EPL-1.0)** | Local/CI unit tests only; **never bundled in release APK/AAB** |
| `androidx.test.ext:junit` | `1.2.1` | `androidTestImplementation` | **Apache-2.0** | Instrumentation test APK only; **never bundled in release APK/AAB** |
| `androidx.test:runner` | `1.6.2` | `androidTestImplementation` | **Apache-2.0** | Instrumentation test APK only; **never bundled in release APK/AAB** |

**Platform & Icon Attribution:**
- Standard Android platform drawables (`android.R.drawable.ic_btn_speak_now`, `stat_notify_sync`, `stat_sys_download`) and Jetpack Compose Material 3 shapes/components are covered by the **Android SDK License / Apache-2.0**.
- Custom vector icons in [`ZalmoxisV2Icons.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/ZalmoxisV2Icons.kt) and [zalmoxis-v2-mockup.svg](../assets/zalmoxis-v2-mockup.svg) are project-authored assets governed by the repository's eventual owner-approved license.

---

## 3. Native C/C++ Dependencies (`android/app/src/main/cpp/CMakeLists.txt`)

| Component | Source & Pinned Revision | License | Linkage & Attribution Requirement |
| :--- | :--- | :--- | :--- |
| **`llama.cpp` (`ggml-org/llama.cpp`)** | Commit `a7a98e0fffed794396b3fbad4dcdbbc184963645` fetched via `CMake` `FetchContent` | **MIT License** | Statically linked (`BUILD_SHARED_LIBS OFF`) into `libzalmoxis_gguf.so`. Because compiled binaries ship inside release APK/AABs, Zalmoxis **must** include `llama.cpp`'s MIT copyright and permission notice in the app's **About / Open Source Licenses** view and repository `NOTICE` file. |
| **Android NDK (`28.2.13676358`) & C++ Standard Library** | Android NDK toolchain | **Apache-2.0 with LLVM Exception** | Compiler runtime / `libc++` linked per NDK defaults; verify `NOTICE` if `libc++_shared.so` is packaged. |

---

## 4. Hosted Bridge npm Dependencies (`bridge/auth-server` & `bridge/mcp-server`)

Audited directly from [bridge/auth-server/package.json](../../bridge/auth-server/package.json), [bridge/mcp-server/package.json](../../bridge/mcp-server/package.json), and their installed `node_modules` dependency trees:

### 4.1 Direct Dependencies

| Package | Workspace | Installed Version | License | Runtime Bundled in Cloudflare Worker? |
| :--- | :--- | :--- | :--- | :--- |
| `@cloudflare/workers-oauth-provider` | `auth-server`, `mcp-server` | `1.4.1` (`^1.2.4`) | **MIT** | Yes |
| `jose` | `auth-server` | `6.3.1` (`^6.0.0`) | **MIT** | Yes |
| `@modelcontextprotocol/server` | `mcp-server` | `2.0.0` | **MIT** | Yes |
| `agents` | `mcp-server` | `0.20.1` (`^0.20.0`) | **MIT** | Yes |
| `zod` | `mcp-server` | `4.6.7` (`^4.0.0`) | **MIT** | Yes |
| `typescript` | `auth-server`, `mcp-server` | `5.9.3` (`^5.9.0`) | **Apache-2.0** | **No** (`devDependency` build tool) |
| `wrangler` | `auth-server`, `mcp-server` | `4.172.1` (`^4.0.0`) | **MIT OR Apache-2.0** | **No** (`devDependency` CLI deploy tool) |
| `@cloudflare/workers-types` | `auth-server`, `mcp-server` | `5.20261207.1` (`^5.20261118.1`) | **MIT OR Apache-2.0** | **No** (`devDependency` type definitions) |

### 4.2 Transitive npm Tree Audit Findings
- **`bridge/auth-server`** (`86` transitive packages): `65` MIT, `7` Apache-2.0, `5` MIT OR Apache-2.0, `2` BSD-2-Clause, `1` BSD-3-Clause, `1` ISC, `1` CC0-1.0, `1` LGPL-3.0-or-later (`@img/sharp-libvips-linux-x64@1.3.4`), `3` `web-streams-polyfill` nested metadata with `UNSPECIFIED` license field.
- **`bridge/mcp-server`** (`253` transitive packages): `210` MIT, `17` ISC, `8` Apache-2.0, `5` MIT OR Apache-2.0, `4` BSD-3-Clause, `3` BSD-2-Clause, `1` CC-BY-4.0, `1` CC0-1.0, `1` LGPL-3.0-or-later (`@img/sharp-libvips-linux-x64@1.3.4`), `3` `web-streams-polyfill` nested metadata with `UNSPECIFIED` license field.
- **Compliance Assessment:** All **runtime-bundled** dependencies in both Cloudflare Workers are **MIT**. The single `LGPL-3.0-or-later` transitive package (`@img/sharp-libvips-linux-x64`) is pulled solely by the `wrangler` local development CLI (`devDependencies`) and is **not bundled or executed** inside the deployed Workers. Maintain `--no-audit --no-fund` deterministic lockfiles (`package-lock.json`) and CycloneDX SBOM generation via [.github/workflows/sbom-security.yml](../../.github/workflows/sbom-security.yml).

---

## 5. Model Weights & Voice Packs (Optional User-Initiated Data Downloads)

**Critical Architectural Rule:** Zalmoxis **never bundles** LLM weights or neural voice weights inside the APK or Play AAB. All models are downloaded directly by the user over HTTPS at runtime as optional data artifacts verified by pinned SHA-256 hashes, or side-loaded locally by the user via SAF (`LocalModelCatalog`).

| Asset ID | Upstream Source & Pinned Revision | File & Size | Upstream License | Attribution & Legal Handling |
| :--- | :--- | :--- | :--- | :--- |
| **`qwen2.5-1.5b-instruct`** | `litert-community/Qwen2.5-1.5B-Instruct` (`5e6e7a58d03777898b31330a15d2e0a5a9107de3`) | `Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm` (`1,597,922,856 B`) | **Apache-2.0** | Permissive; display upstream attribution and Apache-2.0 license link in `Models` UI. |
| **`gemma-4-e2b-it`** | `litert-community/gemma-4-E2B-it-litert-lm` (`6e5c4f1e395deb959c494953478fa5cec4b8008f`) | `gemma-4-E2B-it.litertlm` (`2,588,147,712 B`) | **Apache-2.0** (per Google AI Edge Gemma 4 Model Card & Hugging Face `litert-community` card) | **Important distinction:** Gemma 4 weights are licensed under **Apache-2.0** as recorded in [`ModelCatalog.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/ModelCatalog.kt#L51). However, any *older* Gemma 2 / Gemma 3 / FunctionGemma / EmbeddingGemma models referenced in [ROADMAP.md](../../ROADMAP.md) remain governed by the **Gemma Terms of Use** (`https://ai.google.dev/gemma/terms`, which require prohibited-use flow-down notices and redistribution disclosures). Always verify the exact upstream Hugging Face model card before adding any new model to `ModelCatalog`. |
| **`Kokoro-82M`** (`KokoroPack.kt`) | `litert-community/Kokoro-82M` (derived from `hexgrad/Kokoro-82M`) | `kokoro_int8_fp16.litertlm` (~`295 MB`, SHA-256 `e7b931ee...dbb7fa1`) | **Apache-2.0** | Self-contained 24 kHz TTS with built-in text normalization/G2P (no `espeak-ng` GPL dependency). Display Apache-2.0 attribution in `Voice` settings. |
| **`Phonon 31M`** (`ExtraVoicePacks.kt`) | `litert-community/phonon-31m-en` (Gradium) | `phonon_int8.litertlm` (~`88 MB`, SHA-256 `b33a9a0d...eabebe`) | **Apache-2.0** | Permissive; attributed in [VOICE_MODEL_ATTRIBUTION.md](../../android/VOICE_MODEL_ATTRIBUTION.md). |
| **`PocketTTS`** (`ExtraVoicePacks.kt`) | `litert-community/pocket-tts` (Kyutai + LiteRT Community conversion) | `pocket_tts_en_int8.litertlm` (~`163 MB`, SHA-256 `465e0083...a174a1`) | **CC-BY-4.0** (`creativecommons.org/licenses/by/4.0/`) | **Attribution Required:** Must display visible CC-BY-4.0 credit to Kyutai & LiteRT Community and link to the license in-app whenever PocketTTS is offered or downloaded. |
| **User Side-Loaded `.litertlm` / `.gguf`** | User local storage (SAF picker) | Arbitrary user file | `UNKNOWN` (labeled explicitly in `LocalModelCatalog`) | Zalmoxis displays `"Unknown license"` for user-imported files and does not claim distribution rights. |

---

## 6. In-App Attribution & SBOM Requirements

Before shipping either `direct` or `play` builds:
1. Add an in-app **Settings -> About & Open Source Licenses** screen listing:
   - Notice text for `llama.cpp` (MIT), `jsoup` (MIT), `kotlin-sdk-server` (MIT), `OkHttp` (Apache-2.0), `Ktor` (Apache-2.0), `LiteRT-LM` (Apache-2.0), `MediaPipe` (Apache-2.0), `AndroidX` / `Compose` / `Material 3` (Apache-2.0), Google ML Kit GenAI / Text Recognition notices, and optional downloadable models (`Qwen 2.5`, `Gemma 4`, `Kokoro-82M`, `Phonon 31M`, `PocketTTS` CC-BY-4.0).
2. Fix the CycloneDX SBOM workflow ([`.github/workflows/sbom-security.yml`](../../.github/workflows/sbom-security.yml#L52-L54)) to also emit `cmake` / `llama.cpp` commit `a7a98e0f` and `compose-bom`-managed transitive versions so the generated SBOM covers native C++ components as well as Gradle/npm manifests.
3. Explicitly exclude `junit:junit:4.13.2` (`EPL-1.0`) from any shipping artifact check (already `testImplementation` only).

---

## 7. Trademark & Branding Verification Checklist (`Zalmoxis`)

No formal trademark clearance search or filing has been completed as of **2026-12-09**. Before public marketing, Play Store publication, or paid sales in France/EU/US, complete every item below:

- [ ] **INPI France Trademark Search (`marques.inpi.fr`):** Search exact `"ZALMOXIS"` and phonetic variants (`"ZAMOLXIS"`, `"SALMOXIS"`) across Nice Classes **9** (downloadable mobile software / AI applications) and **42** (SaaS / AI software engineering / cloud bridge). Note that `ROADMAP.md` occasionally uses `"Zamolxis"` internally — standardize externally on `"Zalmoxis"` everywhere.
- [ ] **EUIPO (`euipo.europa.eu` eSearch plus) & WIPO Madrid Monitor:** Search across European Union classes 9 and 42 for identical or confusingly similar software/AI marks.
- [ ] **USPTO TESS (`tmsearch.uspto.gov`):** Search US Class 009 and 042 if distributing globally on Google Play (including the US).
- [ ] **Common-Law / App Store / GitHub / Domain Collision Check:** Search Google Play, Apple App Store, GitHub, Hugging Face, and `.app` / `.ai` / `.io` / `.fr` domains for `"Zalmoxis"` software products or prior commercial users.
- [ ] **Verify `com.zalmoxis.app` / `com.zalmoxis.app.play` Package Uniqueness:** Confirm no existing Play Console listing occupies `com.zalmoxis.*`.
- [ ] **Remove Third-Party Pop-Culture Trademarks from User-Facing UI:** In [`MainActivity.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/MainActivity.kt), [`TaskDashboardScreen.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/ui/TaskDashboardScreen.kt#L207-L225), and [`NativeActionSkills.kt`](../../android/app/src/main/kotlin/com/zalmoxis/app/skills/NativeActionSkills.kt), internal Marvel-inspired posture/persona names (`FRIDAY`, `DUME`, `KAREN`, `JARVIS`, `EDITH`) currently appear in UI chips (`FRIDAY` / `DUME` / `KAREN`). **Action required:** Replace user-facing persona labels in both Play Store metadata and public UI with generic Zalmoxis-owned names (`Assist`, `Act`, `Delegate`, `Quick Tools`, `Local Assistant`, `Scoped Helper`) to eliminate Disney/Marvel trademark infringement risk on Google Play.
- [ ] **Optional INPI Filing Decision:** File `"ZALMOXIS"` in France (Classes 9 & 42 via INPI) only after validating initial product-market demand and confirming zero prior conflicts.
