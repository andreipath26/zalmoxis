# Architecture Decision Record: Cross-Platform Core & KMP Shared Contracts

**Status:** Accepted  
**Date:** 2026-11-30  
**Phase:** Phase 8 (Cross-Platform Server / Desktop / Android)

## Context & Problem Statement
Zalmoxis was initially prototyped as an Android application (`android/app`). To fulfill the Phase 8 requirements for headless server daemon mode (`server/`), desktop CLI mode (`desktop/`), and cross-platform portability without duplicating core business logic, a canonical architecture is required for core contracts, schemas, and execution pipelines.

## Decision
1. **Core Independence:**
   All domain schemas, cryptographic envelopes, and validation contracts reside in `core/` independent of Android runtime libraries:
   - `core/memory/schema/memory_v2.sql`: SQLite schema with 5-layer hierarchy, Merkle ledger, conflict quarantine, and Graphiti episodic edge graph.
   - `core/ingestion/contracts/`: Canonical document metadata, extraction schemas, and parser boundaries.
   - `core/skills/contracts/`: Google Agent Skills and progressive disclosure contracts.

2. **Multiplatform Target Topology:**
   - **Android Client (`android/app`):** Jetpack Compose UI, Android Keystore, SpeechRecognizer/AudioRecord, NotificationListenerService, BiometricManager, WorkManager Sentinel Watch.
   - **Headless Server Daemon (`server/`):** Python/C++ HTTP/IPC daemon exposing localhost endpoints (`/health`, `/ingest`, `/memory/query`, `/autonomy/panic`) running under systemd or containerized edge environments.
   - **Desktop CLI (`desktop/`):** Rich terminal CLI (`zalmoxis_cli.py`) communicating with the local engine for workstation document ingestion, local vector search, and audit certificate verification.
   - **Shared KMP Contract Mapping (`core-kmp`):** Kotlin commonMain contracts mapping 1:1 to SQLite v2 memory tables and NectarLink cryptographic envelopes.

3. **Data Portability & Verifiable Deletion:**
   The SQLite v2 database and Merkle ledger format are byte-compatible across Linux (server/desktop) and Android (Bionic libc/SQLite). Exported deletion certificates and encrypted NectarLink envelopes can be audited or decrypted on any compliant target.

## Consequences & Verification
- Cross-platform server daemon verified by `server/tests/test_server_daemon.py`.
- Desktop CLI verified by `desktop/tests/test_desktop_cli.py`.
- Android platform integration verified by `android/app/src/test/kotlin/com/zalmoxis/app/` (39 unit tests).
- Zero mandatory cloud dependencies across all platforms.
