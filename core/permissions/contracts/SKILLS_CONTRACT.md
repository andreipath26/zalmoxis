# ZALMOXIS AGENT SKILLS CONTRACT
Version: 1.0.0 (Phase 0 Foundation)  
Status: **AUTHORITATIVE CANONICAL SPECIFICATION**  
Reference: [`docs/decisions/GOOGLE-SKILLS-ARCHITECTURE-ASSESSMENT.md`](../../../docs/decisions/GOOGLE-SKILLS-ARCHITECTURE-ASSESSMENT.md)

---

## 1. Skill Manifest Data Contract

Every Zalmoxis Skill is packaged as an isolated directory conforming to the Agent Skills standard, containing a root `SKILL.md` with YAML frontmatter.

### Canonical Manifest Schema

```yaml
---
name: string                # Unique identifier: lowercase alphanumeric + hyphens (1–64 chars)
description: string         # Short summary injected into baseline prompt (10–300 chars)
version: string             # Semantic version (e.g., "1.0.0")
author: string              # Author or vendor identifier
license: string             # SPDX license identifier (e.g., "Apache-2.0", "MIT")

capabilities:
  network_domains:          # Whitelist of allowed remote hosts (empty by default)
    - string
  file_access:              # Whitelist of relative workspace paths (scoped to app-private storage)
    - string
  memory_scopes:            # Permitted Memory Core read/write scopes
    - string                # e.g., "personal:read". "instruction_constraint" and "identity_profile" are strictly FORBIDDEN
  device_hardware:          # Sensitive Android hardware grants (requires runtime user prompt)
    - string                # e.g., "camera", "microphone", "bluetooth"

entrypoints:
  mcp_tool_name: string     # Optional registered MCP tool name mapped to this skill
  handler_script: string    # Optional relative path in scripts/ (e.g., "scripts/analyze.sh")
---
```

---

## 2. Progressive Disclosure State Machine

To enforce token efficiency on mobile edge devices, skill instructions and assets must transition through four explicit states:

```
[ DISCOVERED ]
      │  Verified on disk; SHA-256 registered in catalog
      ▼
[ METADATA_LOADED ]
      │  Only `name` and `description` injected into system prompt (~30-50 tokens)
      ▼ (Intent detected OR explicit user command)
[ ACTIVATED_SCOPED ]
      │  Full Markdown body and declared capabilities loaded into turn context
      ▼ (Turn execution complete OR session reset)
[ TERMINATED ]
         Memory and tool sandbox deallocated; audit receipt recorded
```

### Invariants:
1. **Token Ceiling:** A dormant skill in state `METADATA_LOADED` must never consume more than 60 prompt tokens in the primary conversation loop.
2. **Deterministic Pruning:** Once a skill turn finishes, active instructions and tool context are dropped from the active context buffer to prevent context pollution and token exhaustion.

---

## 3. Capability-Scoped Activation & Boundary Enforcement

1. **Memory Isolation Invariant:**
   * Skills **MUST NEVER** receive access to `instruction_constraint` (system guardrails) or `identity_profile` (user persona).
   * Any skill attempting to query or modify these reserved layers via SQL or tool calling is terminated immediately with security violation `ERR_UNAUTHORIZED_MEMORY_ACCESS`.
2. **Network Isolation Invariant:**
   * All outbound network requests must match entries in `capabilities.network_domains`.
   * Unlisted domains or wildcards (`"*"`) are rejected at validation time.
   * On mobile, non-loopback network calls prompt the user for interactive authorization unless running under an active `Delegate` authorization grant.
3. **Execution Containment Invariant:**
   * On Android, shell command execution (`sh`, `exec`, `Runtime.getRuntime()`) is prohibited.
   * Actions must be dispatched via type-safe registered Kotlin handlers or MCP JSON-RPC tool invocations.
