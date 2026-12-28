# Solus vs Zalmoxis maturity audit

Scope: public evidence for [ShounakPatra/Solus](https://github.com/ShounakPatra/Solus) compared with the checked-out Zalmoxis source. Solus claims and implementation details are treated as claims unless independently verified in source or tests.

| Area | Solus | Zalmoxis | Assessment |
| --- | --- | --- | --- |
| Backup / portability | Public documentation describes history and backup attachment handling, plus atomic model-artifact manifests with per-file checksums. A complete user-data backup/restore contract is not evident from the public material reviewed. | Encrypted AES-GCM settings and conversation exports, bounded readers, schema validation, and explicit restore scope. The formats are separate rather than a single portable backup manifest. | Zalmoxis is more mature for tested user-data protection; Solus is stronger on model-artifact portability. |
| Voice | Solus advertises hands-free voice with Silero VAD, Whisper, and barge-in. | On-device STT/TTS, duplex microphone routing, sentence streaming, voice-pack integrity/policy tests, and barge-in controls. | Comparable feature direction; Zalmoxis has broader policy/test scaffolding, while Solus has a clearer published hands-free stack. |
| RAG | Solus has Rust RAG and optional `bge-small-en-v1.5` int8 ONNX neural embeddings; public evidence highlights the recent neural-RAG addition. | SQLite/FTS5 plus vector and recursive graph retrieval, provenance, scoping, conflict quarantine, hard-delete certificates, and Python reliability tests. | Zalmoxis is more mature for governed, inspectable memory; Solus is competitive on lightweight on-device embedding execution. |
| API | Solus publishes a free local API claim, but the reviewed public material does not expose a stable endpoint/version/auth contract. | Headless HTTP JSON API with loopback binding, bearer auth, DNS-rebinding guard, bounded request bodies, memory search/store/delete, ingestion, and federated endpoints. | Zalmoxis has the stronger documented security baseline. This change adds bounded pagination metadata to memory reads. |

## Implemented improvement

`GET /memory/nodes` now accepts bounded `limit` (1–50) and `offset` parameters and returns `limit`, `offset`, and `has_more`. `GET /memory/search` accepts the same bounded `limit` and returns `limit` and `has_more`. Invalid values fail with HTTP 400 instead of silently falling back to an arbitrary page size. The underlying memory query now supports validated offsets.

This is deliberately server/API-only; no UI, inference runtime, or tool-routing code was changed.

## Evidence notes

- Solus repository metadata describes an offline Android app, hands-free voice, Rust RAG, and a free local API: [GitHub](https://github.com/ShounakPatra/Solus) and [XERJ corpus snapshot](https://hub.xerj.org/corpus/shounakpatra--solus).
- The XERJ snapshot records the optional `bge-small-en-v1.5 int8 ONNX` neural-RAG change and notes that its pinned snapshot is behind the live `main`; this audit avoids treating that snapshot as a current full-state guarantee.
- Solus's portable-model documentation describes atomic artifact bundles and per-artifact checksums, and explicitly notes that generated images use existing history/backup attachment handling.
