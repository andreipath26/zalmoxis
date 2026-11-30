# Zalmoxis Knowledge & Retrieval Architecture — XERJ and RAGFlow Evaluation
Date: 2026-11-30  
Status: **RESEARCH EVALUATION COMPLETE; ARCHITECTURAL GUIDANCE RECORDED**  
References:
* XERJ: https://github.com/xerj-org/xerj (Apache-2.0)
* RAGFlow: https://github.com/infiniflow/ragflow (Apache-2.0)

---

## 1. Executive Summary

This document records the architectural evaluation of two external retrieval candidates prioritized in `ROADMAP.md`:
1. **XERJ (P1):** Single-binary Rust search engine and MCP server providing BM25, hybrid search, and passage-level line citations over code and documents.
2. **RAGFlow / DeepDoc (P2):** Deep document understanding platform specializing in complex multi-column layout analysis, OCR, and table extraction.

### Core Architectural Decisions:
* **XERJ:** **REJECTED FOR MAIN ANDROID APK; ACCEPTED AS DESKTOP-SIDE MCP RETRIEVAL PROVIDER.** On-device indexing will continue using native SQLite FTS5 to preserve battery, storage, and APK size. XERJ is approved as an external desktop search engine accessible through the authenticated NectarLink / MCP bridge for indexing large developer repositories.
* **RAGFlow:** **REJECTED AS AN ON-DEVICE RUNTIME (INCOMPATIBLE RESOURCE FOOTPRINT); ACCEPTED ONLY AS AN OPTIONAL SELF-HOSTED DOCUMENT EXTRACTOR.** Requiring 16+ GB RAM, Go/Python daemons, and Docker infrastructure, RAGFlow cannot run on Android. It may be used only as an optional user-hosted home-lab service for difficult scanned PDFs or financial tables, subject to explicit per-document user consent and SHA-256 provenance receipts before ingestion into Personal Knowledge.

---

## 2. Comparative Evaluation Matrix

| Criterion | Zalmoxis Native Knowledge | XERJ (`xerj-org/xerj`) | RAGFlow (`infiniflow/ragflow`) |
| :--- | :--- | :--- | :--- |
| **Primary Domain** | App-private text, Markdown, memory facts | Code repositories, docs, logs, CSV | Complex PDFs, scans, office docs, tables |
| **Language & Engine** | Kotlin / SQLite FTS5 | Rust (single static binary) | Go backend + Python/vision (DeepDoc) |
| **License** | Project native (Apache/MIT compatible) | **Apache-2.0** | **Apache-2.0** (code and DeepDoc weights) |
| **Hardware Footprint** | ~2–5 MB RAM, negligible battery | ~50–150 MB RAM, low CPU | **16+ GB RAM**, 4+ cores, 50 GB disk, Docker |
| **Android Suitability** | Native Android platform support | Requires NDK/Rust JNI daemon; battery cost | **Completely unsuitable for Android** |
| **Citation Precision** | Source file + SHA-256 receipt | Exact `file:line` passage citations | Chunk-level citations with bounding boxes |
| **MCP Integration** | Embedded Android MCP server | Built-in MCP server (`xerj_search`) | MCP server + REST/Dify API |

---

## 3. Deep Architectural Analysis

### 3.1 XERJ Evaluation (P1)

#### Strengths
* **Passage Extraction vs. Whole-File Ingestion:** XERJ indexes code and serves only the relevant snippet with exact line numbers. Upstream benchmarks show up to 2.7x reduction in output tokens and 26x reduction in context tokens compared to grep/file-dumping.
* **Rust-Native & Apache-2.0:** Single binary with no JVM or heavy runtime. Exposes both Elasticsearch-compatible REST endpoints and native MCP tools (`xerj_search`, `xerj autoindex`).
* **High Retrieval Recall:** Supports BM25 full-text indexing, vector search, and hybrid fusion.

#### Limitations & Android Realities
* **Storage and Flash Endurance:** Running a full continuous file-watcher and auto-indexer on an Android handset degrades NAND flash endurance and impacts battery life.
* **Redundancy with SQLite FTS5:** Android already includes SQLite with FTS5 in the OS framework, which indexes local Markdown and knowledge notes in milliseconds with zero extra APK weight.

#### Zalmoxis Integration Boundary:
```
[Android Handset - Zalmoxis]
       │
       ▼ (Encrypted QUIC via NectarLink Bridge)
[Desktop PC - Local Workstation]
       │
       ├── Desktop LLM (KILN / Ollama / LiteRT)
       └── XERJ Search Engine (Rust binary, port 8765)
             ├── Codebase Indexing (git repos, docs)
             └── Exposes `xerj_search` tool over MCP
```
* When connected to a paired desktop PC via NectarLink, Zalmoxis can discover and query XERJ as a registered remote MCP tool, giving the mobile assistant deep codebase search capabilities without mobile bloat.

---

### 3.2 RAGFlow / DeepDoc Evaluation (P2)

#### Strengths
* **Deep Document Understanding (DDU):** DeepDoc utilizes vision models for layout analysis (reading order, header/footer filtering, caption association) and table structure recognition (converting complex grid structures to structured Markdown/HTML).
* **Multi-Format Ingestion:** Excellent support for scanned documents, PDF forms, Excel spreadsheets, and PowerPoint decks.

#### Limitations & Non-Viability for On-Device Mobile
* **Massive Resource Requirements:** Recommends at least 4 CPU cores, 16 GB RAM, and a full Docker Compose environment (Infinity/Elasticsearch, Redis, MinIO, Go server, Python OCR workers). This is fundamentally impossible to run inside an Android APK.
* **DeepDoc Vision Model Overhead:** Running full-page vision OCR models on a phone GPU competes directly with LiteRT-LM language model execution.

#### Threat Model & Privacy Governance:
* **No Automatic Cloud Forwarding:** Zalmoxis strictly forbids silently transmitting personal files or knowledge notes to external services.
* **Governed Extraction Flow:**
  1. If native on-device extraction cannot parse a complex table or PDF, Zalmoxis prompts the user: *"Document requires deep table extraction. Send to your self-hosted RAGFlow server at [User URL]?"*
  2. With explicit user consent, the document is transmitted over TLS.
  3. Structured chunks returned by RAGFlow are verified, hashed (SHA-256), and stored in app-private Personal Knowledge with an audit log entry.

---

## 4. Final Recommendation & Roadmap Action

1. **Mark P1 XERJ evaluation complete:** Preserve native SQLite FTS5 for on-device mobile search; document XERJ as the recommended desktop MCP search backend over NectarLink.
2. **Mark P2 RAGFlow evaluation complete:** Formally reject on-device RAGFlow runtime due to hardware constraints; reserve as an optional self-hosted document intelligence bridge with strict per-file consent.
3. **Preserve 100x Engineer Evidence Discipline:** Ensure all future external integration boundaries enforce cryptographic receipts and fail-closed security.
