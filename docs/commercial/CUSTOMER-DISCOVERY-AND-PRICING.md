# Customer Discovery, Target Personas & Monetization Architecture

**Document Version:** 1.0  
**Phase:** Foundation & Strategic Proof Gates  
**Status:** Canonical Reference

---

## 1. Customer Discovery & Target Personas

### Persona A: The Privacy-Conscious Executive / Professional
- **Pain Point:** Cannot paste confidential business documents, contracts, or financial statements into cloud AI providers (OpenAI, Anthropic, Google) due to corporate IP loss, NDA violations, and regulatory scrutiny.
- **Solution:** 100% on-device Zalmoxis inference, local SQLite vector memory, and zero telemetry.
- **Willingness to Pay (WTP):** \$20–\$50 / month for verified local security, document parsing, and offline voice capability.

### Persona B: Tactical Edge & Defense Field Operator
- **Pain Point:** Deployed in remote or contested environments with zero cellular/satellite connectivity or strict radio silence (EMCON).
- **Solution:** Air-gapped tactical edge profile (`DEFENSE-AIRGAP-TACTICAL-EDGE.md`), hardware zeroization wipe protocols, sub-100ms deterministic skills.
- **Willingness to Pay (WTP):** Government / defense contracts (\$500–\$2,000 / seat / year).

### Persona C: Technical Power User / Self-Hoster
- **Pain Point:** Frustrated by subscription churn, model lobotomies, and cloud latency; wants local memory federation with Home Assistant.
- **Solution:** Wyoming protocol integration, desktop CLI, open MCP bridges, and local GGUF/LiteRT model import.
- **Willingness to Pay (WTP):** One-time perpetual license (\$79–\$149) or open-core self-hosted model.

---

## 2. Pricing & Tier Structure

1. **Community Edition (Open Source):**
   - Core on-device memory v2, local model execution (.litertlm and .gguf), basic document ingestion (Plaintext, Markdown), D.U.M.-E instant skills.
   - Cost: Free (Apache-2.0 / MIT compatible core).

2. **Pro / Personal Enterprise ($19 / month or $190 / year):**
   - Advanced multi-format ingestion (DOCX, PDF, OCR image processing, RFC822 email parsing).
   - Dream Cycle offline memory consolidation, FSRS retention engine, and Hermes skill extraction.
   - NectarLink authenticated E2EE dual-MCP bridge and cross-device desktop CLI synchronization.

3. **Air-Gapped Sovereign / Defense:**
   - Custom hardware zeroization wipe protocol, tactical airgap qualification, and dedicated procurement compliance.
