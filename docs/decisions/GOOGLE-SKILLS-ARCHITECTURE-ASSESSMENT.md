# Zalmoxis Agent Skills Architecture — Google Skills Evaluation
Date: 2026-11-30  
Status: **RESEARCH EVALUATION COMPLETE; ARCHITECTURAL SPECIFICATION ADOPTED**  
Reference: https://github.com/google/skills  

---

## 1. Executive Summary

Zalmoxis requires a modular, extensible mechanism for specialized user workflows (e.g., local device diagnostics, customized coding assistance, specialized document parsing) without hardcoding custom logic into the monolithic Android application or permanently inflating LLM prompt contexts.

This document evaluates the **Google Agent Skills format (`google/skills`)** for Zalmoxis.

### Key Decisions:
1. **Adopt the Agent Skills Structural Standard:** Adopt the standard skill directory format (`SKILL.md` with YAML frontmatter metadata, accompanied by optional `scripts/`, `references/`, and `assets/`).
2. **Enforce Progressive Disclosure (Token & Memory Guard):** Baseline LLM system prompts must only receive lightweight skill metadata (`name`, `description`). Full instructions, bundled scripts, and references are pulled into working context **only upon explicit user invocation or capability activation**.
3. **Google Skills Is a Format, NOT a Security Sandbox:** Upstream Google Skills does not enforce runtime isolation or permission controls. Zalmoxis must treat all third-party skill code as untrusted. Skills must declare explicit capability manifests and run under strict capability-scoped sandboxing.
4. **Cloud Neutrality:** Zero reliance on proprietary Google or cloud-hosted agent backends; skills execute against local runtimes (LiteRT-LM / KILN / local MCP server) with cloud inference strictly optional.

---

## 2. Upstream Specification & Licensing Audit

* **Repository:** `https://github.com/google/skills`
* **License:** **Apache-2.0** (permissive open-source license; fully compatible with Zalmoxis).
* **Skill Bundle Anatomy:**
  ```
  <skill-name>/
  ├── SKILL.md          # YAML frontmatter (metadata) + Markdown body (detailed instructions)
  ├── scripts/          # Executable automation tools (e.g. bash, python, js, binary)
  ├── references/       # In-depth reference documentation loaded dynamically on demand
  └── assets/           # Templates, static assets, prompt templates
  ```
* **Frontmatter Schema:**
  ```yaml
  ---
  name: github
  description: "Work with GitHub through the official gh CLI..."
  version: 1.0.0
  author: "Zalmoxis Contributors"
  ---
  ```

---

## 3. Progressive Disclosure Architecture

On a memory- and compute-constrained mobile device (running 2B–4B on-device models with bounded context windows of 2,048–4,096 tokens), injecting dozens of full skill instructions into the system prompt would exhaust context capacity, degrade reasoning recall, and increase inference latency.

Zalmoxis implements a **four-stage progressive disclosure lifecycle**:

```
+-----------------------------------------------------------------------------------+
| 1. DISCOVERED                                                                     |
|    Skill bundle verified on disk in app-private storage: files/skills/<name>/     |
|    SHA-256 digest calculated and recorded in local catalog.                       |
+-----------------------------------------------------------------------------------+
                                         │
                                         ▼
+-----------------------------------------------------------------------------------+
| 2. METADATA_LOADED (Baseline System Prompt)                                       |
|    Only ~30-50 tokens per skill injected into LLM system prompt:                  |
|    - name: "<name>"                                                               |
|    - description: "<short trigger description>"                                   |
+-----------------------------------------------------------------------------------+
                                         │  (User prompt matches skill trigger OR
                                         │   explicit skill activation requested)
                                         ▼
+-----------------------------------------------------------------------------------+
| 3. ACTIVATED_SCOPED (Active Execution Context)                                    |
|    - Full SKILL.md body dynamically appended to turn context                      |
|    - Declared permissions checked against user authorization policy                |
|    - Tool/script access bounded strictly to declared capability grants            |
+-----------------------------------------------------------------------------------+
                                         │  (Turn completes or session ends)
                                         ▼
+-----------------------------------------------------------------------------------+
| 4. TERMINATED                                                                     |
|    - Context pruned; execution sandbox destroyed                                  |
|    - Cryptographic receipt recorded in memory_audit_ledger                        |
+-----------------------------------------------------------------------------------+
```

---

## 4. Permission Scoping & Security Sandboxing

Upstream Google Skills assumes a trusted environment with direct shell access. In Zalmoxis, third-party skills represent an adversarial attack vector (prompt injection, data exfiltration, unauthorized device modification).

### Security Requirements for Zalmoxis Skills:
1. **Extended Zalmoxis Manifest Header:**
   Skills deployed in Zalmoxis must declare a strict capabilities block:
   ```yaml
   ---
   name: local_weather
   description: Fetches current local weather forecast
   version: 1.0.0
   capabilities:
     network_domains: ["api.open-meteo.com"]
     file_access: ["cache/weather/"]
     memory_scopes: ["personal:read"] # Cannot read instruction_constraint or identity_profile
     device_hardware: []             # No camera, mic, or location without explicit grant
   ---
   ```
2. **Access Control Enforcement:**
   * **Memory Layer Boundary:** Skills are strictly forbidden from querying `instruction_constraint` (system rules) or `identity_profile` (user persona).
   * **Network Containment:** Skills cannot make arbitrary network calls. All outbound HTTP/socket connections must match pre-declared `network_domains` and require user approval if outside loopback.
   * **No Arbitrary Shell Execution on Android:** Scripts in `scripts/` cannot invoke arbitrary Android shell commands (`sh`, `exec`). On Android, skill actions map to registered, typed Kotlin/MCP tool handlers.

---

## 5. Architectural Decision & Roadmap Action

* **Decision:** Adopt the Google Agent Skills format as the standard definition for Zalmoxis specialist workflows, paired with Zalmoxis capability manifests and progressive context loading.
* **Storage Location:** App-private storage at `filesDir/skills/` (and paired desktop workstation directory for desktop MCP tools).
* **Core Contract:** Formalize the Skill Manifest and Capability Grant lifecycle in `core/permissions/contracts/SKILLS_CONTRACT.md`.
