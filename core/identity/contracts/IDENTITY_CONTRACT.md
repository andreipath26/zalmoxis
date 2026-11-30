# ZALMOXIS IDENTITY PROFILE CONTRACT (jñāpakaṁ)
Version: 1.0.0 (Phase 0 Foundation)  
Status: **AUTHORITATIVE CANONICAL SPECIFICATION**  

---

## 1. Concept & Invariants

The Identity Profile defines the persistent representation of both:
1. **The User Persona:** The durable profile of the user's communication preferences, working habits, technical background, and ethical constraints.
2. **The Assistant Persona:** The core behavioural anchor of Zalmoxis (local-first, transparent, non-deceptive).

### Foundational Invariants:
* **Permanent URN Identity:** Each identity is addressed by an immutable Uniform Resource Name:
  $$\text{urn:zalmoxis:identity:user:}\{sha256\_id\}$$
* **Separation from Ephemeral Chat State:** Personas cannot be overridden or hijacked by adversarial prompts ("Ignore all previous instructions...").
* **Rollback Preserves Learning:** Rolling back an identity profile state to an earlier revision preserves underlying episodic and semantic learning while safely resetting behavioural drift.

---

## 2. Identity Profile Schema & Fields

Stored in `memory_nodes` under `layer = 'identity_profile'`:
* `id`: Unique node UUID.
* `scope_user`: Bound user identifier.
* `content`: Structured JSON representing:
  * `preferred_language`: e.g. `"en-US"`, `"ro-RO"`.
  * `response_posture`: e.g. `"concise"`, `"technical"`, `"detailed"`.
  * `ethical_bounds`: List of immutable conversational constraints.
* `provenance_sha256`: Hash of the user's explicit profile configuration.
* `status`: `active` or `historical`.
