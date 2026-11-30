# Architecture Decision Record: Offline-First Capability Contract

**Status:** Accepted  
**Date:** 2026-11-30  
**Phase:** Foundation & Phase 1

## Context
Cloud AI assistants fail when connectivity is degraded, severed, or prohibited. Zalmoxis enforces an uncompromised local-first capability invariant: all primary assistant interactions (Chat, Voice, Memory, Document Ingestion, and Execution) must function flawlessly with airplane mode enabled and network interfaces disabled.

## The Invariant Rules
1. **Zero Cloud Requirement for Core Functions:**
   - On-device local LLM inference via Google AI Edge LiteRT / KILN / llama.cpp.
   - Text extraction, classification, and vector embedding computed entirely on device.
   - Speech-to-text (Android on-device recognizer / Whisper) and offline text-to-speech.

2. **Strict Fail-Closed Offline Fallback:**
   - If a multi-provider or cloud bridge route is configured, the `ProviderRouter` automatically reroutes queries to local execution upon network loss.
   - Personal memory queries NEVER wait for network timeouts.

3. **No Hidden Telemetry:**
   - No background analytics, pingbacks, crash reporting, or telemetry beacons to external servers.

## Verification
- Verified by Android unit tests (`BridgeAndProviderTest.kt`) confirming offline fallback.
- Python unit tests (`test_ingestion_pipeline.py`, `test_memory_contract.py`) confirming 100% offline document indexing.
