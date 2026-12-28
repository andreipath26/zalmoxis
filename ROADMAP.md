Warning: truncated output (original token count: 62341)
Total output lines: 3006

# ZALMOXIS: The Complete Roadmap (V10 — Refined by Full Independent Assessment)

Sentinel was the former name for ZALMOXIS; it is not a separate product. “Sentinel Watch” remains the name of the Phase 3 component.

Everything from V9. Every finding from the assessment integrated. Nothing removed.

## Part One: The Product Thesis

### What Zalmoxis Is

Zalmoxis is an Android-native AI agent that remembers, reasons, and acts locally, while making its permissions, decisions, data access, and failures inspectable by the person who owns it.

This is the thesis. It is not the personalities. It is not the emotional memory. It is not the phone control. The thesis is delegation without loss of control.

### What the Assessment Sharpened

The market has validated the thesis. But the market has not validated Zalmoxis's particular product. The failures of competitors establish that the problems are meaningful. They do not establish that customers will adopt Zalmoxis, trust its implementation, or pay the proposed price.

Three separate hypotheses must be tested independently:

- Hypothesis A: The problem exists — People want persistent, reliable AI memory and controlled automation
- Hypothesis B: Zalmoxis solves it better — Local memory, explicit governance and verifiable actions produce a measurably better user experience
- Hypothesis C: Customers will pay enough — The improvement is valuable enough to support the proposed subscription and the cost of developing and maintaining the product

### Evidence Tags

| Tag | Meaning |
| --- | --- |
| [DESIGNED] | Architecture specified. No implementation. |
| [RESEARCHED] | Grounded in published research or production-tested reference. |
| [BUILT] | Code exists. Tests pass. |
| [VALIDATED] | Tested with real users, real data, real outcomes. |
| [PROVEN] | Demonstrated over time with zero trust-breaking incidents. |

As of this writing, almost everything is [DESIGNED] or [RESEARCHED].

## Part Two: What Was Refined In V10

The assessment identified specific findings that required roadmap changes. These are integrated below:

| Finding | Integration |
| --- | --- |
| MVP scope is overloaded | MVP cut to minimum viable proof |
| Six-week timeline aggressive | Extended to 8–12 weeks |
| OTA pipeline has five concrete defects | Corrected in Foundation |
| Full Trust should be scoped delegation | Replaced global switch in Phase 2.5 |
| Commercial evidence insufficient | Customer discovery added before MVP |
| Machine-enforced authorization needed | Added to Phase 6 |
| Memory contract needed | Added to Phase 0 |
| Reliability and safety report needed | Added to Phase 7 |
| Prompt-injection threat model needed | Added to Phase 6 |
| Realistic offline contract needed | Added to Phase 1 |
| Cross-session continuity gap | Addressed in Phase 0 and Phase 5 |

## Part Three: The Next 90 Days (Proof Phase — Refined)

Days 1–14: Define the Proof (Gate 1)

Goal: A testable specification with explicit exclusions and no unresolved critical architectural assumption.

Deliverables:

#### Threat Model [1 week]

One page. Adversaries: malicious apps, malicious documents, malicious users, compromised cloud providers, compromised update infrastructure. Attack surfaces: accessibility service, MCP interop, cloud escalation, OTA updates, memory storage, secrets vault. Blast radius: per-user memory, per-client data, device control, financial data.

Written, published, inviting critique.

#### Recovery Plan [1 week]

| Failure Mode | Detection | Recovery |
| --- | --- | --- |
| Memory corruption | Coherence engine | Restore from backup, reconcile |
| Permission leak | Audit log anomaly | Revoke, re-grant, audit, notify user |
| Full Trust incident | Panic button, anomaly detection | Stop, downgrade, incident report |
| OTA bad release | Crash flag | Rollback, halt staged rollout, notify |
| Cloud compromise | Provider notification | Credential rotation, key revocation |
| Sub-agent divergence | Coherence engine | Auto-pause, notify, kill option |

#### Memory Contract

The user must be able to answer:

- What does Zalmoxis believe about me?
- Where did each fact come from?
- When was it last confirmed?
- How certain is it?
- Which workflows can access it?
- What has been marked historical?
- What remains after I delete it?
- Can I export everything and use it without Zalmoxis's servers?

#### Pilot Success and Kill Criteria

| Criterion | Threshold | Action |
| --- | --- | --- |
| Daily active use | <40% after week 4 | Stop. Reassess. |
| Client data leakage | Any | Stop. Rewrite scoping. |
| Permission comprehension | <60% | Redesign flow. |
| Trust-breaking incident | Any | Pause. Audit. |
| Cloud cost per user | >$5/month without value | Reprice or cut. |
| User "adds work" | >30% | Reassess. |

#### Model Performance Gate

Before Phase 1 is considered complete, benchmark candidate models on the target device.

| Metric | Target |
| --- | --- |
| Decode speed | >15 tok/s |
| Voice round-trip | <2s end-to-end |
| Memory retrieval | <200ms at 1000+ memories |
| Battery | <5% daily idle |
| Memory footprint | <4GB peak |
| Cold start | <5s |

If the target phone cannot meet these, fallback options apply.

#### Customer Discovery

Before the MVP is built, conduct 5–10 customer discovery interviews with the target profile (busy office workers managing multiple clients).

Exit condition: A testable specification with explicit exclusions and no unresolved critical architectural assumption. Days 15–56: Build the Core (Gate 2 — REFINED to 8–12 weeks total)

Goal: The complete core workflow works on the target device and passes its defined correctness and isolation tests.

#### MVP Scope (Reduced)

| Component | Included |
| --- | --- |
| Local document ingestion | PDF, DOCX, email, images with OCR |
| Document classification | Contract, invoice, form, correspondence |
| Entity extraction | Parties, dates, amounts, obligations, deadlines |
| Local conversation | On-device model |
| Persistent memory | With provenance, inspection, correction, deletion |
| Identity isolation | Per-user, per-client scoping enforced at storage layer |
| Basic Android interface | Task dashboard, not just chat |
| Basic audit trail | Every action logged |
| Permission presets | Install-time with progressive disclosure |
| Memory reliability tests | Image/channel bleeding, personalization override |
| Hard-delete verification | Deletion that actually deletes |
| Model performance gate | Run on target device |

Deferred from MVP:

- Emotional retrieval
- Dream Cycle and self-improvement
- Cross-device federation
- Multiple posture branding and derived agents
- Defense-specific features
- Full OTA rollout infrastructure
- Elaborate power-user tools

Exit condition: The complete core workflow works on the target device and passes its defined correctness and isolation tests. Days 57–74: Validate with the First Customer (Gate 3)

Goal: Evidence that the product solves a real problem reliably enough to justify continued development.

Deliverables:

- Use representative real documents under an agreed data-handling arrangement
- Measure task success, time saved, answer accuracy and user effort
- Record failures and investigate them rather than hiding them behind aggregate scores
- Test whether the customer would pay for continued use

Exit condition: Evidence that the product solves a real problem reliably enough to justify continued development. Days 75–90: Make the Investment Decision (Gate 4)

Goal: A documented go, pivot or stop decision based on predetermined criteria.

Deliverables:

- Fix the highest-impact reliability issues
- Run regression tests and security evaluations
- Complete the pilot's initial evaluation and agree on continuation
- Decide whether to expand into voice, additional tools or proactive features
- Publish an honest evidence report covering what works and what remains unproven

Exit condition: A documented go, pivot or stop decision based on predetermined criteria.

## Part Four: The Full Roadmap

### Foundation

#### The Three Postures

Internally: JARVIS, FRIDAY, EDITH.

Externally, presented as three straightforward autonomy levels:

| Level | Behavior | Default |
| --- | --- | --- |
| Assist | Answers questions, retrieves memories, researches and proposes actions. No consequential device action without authorization. | Yes |
| Act | Performs explicitly enabled, bounded tasks using approved tools. Stops at defined risk thresholds and requests confirmation when necessary. | No |
| Delegate | Runs narrowly scoped workflows under advance authorization, with spending limits, time limits, allowed destinations and automatic expiry. | No |

Key design principle: Changing autonomy must never silently expand permissions, alter memory ownership or bypass audit requirements.

Critical distinction: A biometric unlock is not equivalent to informed approval of a particular action. Biometrics can establish that an authorized person is present; the system must still bind approval to the action, its parameters and its consequences.

#### The Three Market Segments (Hypotheses, Not Commitments)

| Segment | Posture | Price | Deployment |
| --- | --- | --- | --- |
| Individual | Assist + Act | $10-15/mo (test before $15-20) | Phone |
| Small Team | Assist + Act + scoped personas | $25-40/seat/mo | Phone + headless server |
| Regulated Enterprise | Full stack | $100-500/seat/mo | On-premise or air-gapped |

For individuals: Test a free or limited local tier against a paid tier around $10–15/month before committing to $15–20. A higher price may work for power users, but only if Zalmoxis demonstrably replaces existing tools or saves meaningful time.

For teams: Charge for more than access to the Android app: administrative controls, policy management, deployment support, device governance and integration with approved systems.

For enterprise: Price the deployment and support obligations separately where appropriate. An air-gapped installation can involve substantial engineering, updates, compliance evidence and support costs.

#### Team Risk

The roadmap assumes Android depth, Rust runtime work, ML training pipelines, and defense navigation. One person cannot do all of this at once.

MVP mitigation: Cut to Phase 0 + Phase 2 subset. The 8–12 week timeline accounts for solo-founder reality.

Long-term: Hire or partner for ML training, Rust runtime, Android accessibility depth. Do not pretend a solo founder can do it all.

#### Licensing

AGPL-3.0-or-later for community. Commercial dual-license for enterprise. Contributor CLA. Same pattern as WHAXON. Decided before first public commit.

#### The Ota Update Pipeline (Foundation-Level — Corrected)

#### The Five Defects Fixed

The assessment identified five concrete issues in the V9 OTA example. These are corrected:

Defect 1: Manifest signing key handling inconsistent.

- Fixed: The workflow now creates the signing key file from the environment variable before invoking OpenSSL.

```yaml
```
- name: Write manifest signing key
run: |
- echo "${{ secrets.MANIFEST_SIGNING_KEY }}" > manifest-signing-key.pem
- chmod 600 manifest-signing-key.pem

Defect 2: Release secrets exposed to build workspace.

- Fixed: Release signing keys are kept outside ordinary CI jobs. Use protected signing infrastructure with short-lived credentials. The keystore is decoded in an isolated job, not the main build workspace.

Defect 3: Version and rollback policy incomplete.

- Fixed: Version ordering is monotonic and enforced. Anti-rollback protection rejects unauthorized downgrade. A defined key-compromise recovery procedure is documented.

Defect 4: Manifest generator needs strict serialization.

- Fixed: Use a proper JSON serializer, not string concatenation. Validate the generated manifest before signing.

```bash
```
jq -n \ --arg version "$VERSION" \ --arg apk_url "$APK_URL" \ --arg apk_hash "$APK_HASH" \ --arg release_notes "$RELEASE_NOTES" \ '{version: $version, apk_url: $apk_url, apk_hash: $apk_hash, release_notes: $release_notes}' \ > update-manifest.json

Defect 5: Updater needs defined Android installation and recovery model.

- Fixed: The updater handles package-signing continuity, user authorization for package installation, interrupted downloads, storage failures and installation failures. A documented recovery procedure exists.

#### Recommended Architecture: The Update Framework (TUF)

Adopt TUF or an equivalent design. TUF addresses threats beyond a simple hash check, including compromised signing keys, stale updates and rollback attacks through separated signing roles and expiring metadata.

#### Sovereignty Levels

| Level | Meaning | MVP |
| --- | --- | --- |
| User data sovereignty | Private memory stays under user control | Yes |
| Operational sovereignty | Users can operate the product without your servers | Later |
| Software supply-chain sovereignty | Users can independently verify what they install | Yes |
| Deployment sovereignty | Organizations can build and distribute the software themselves | Enterprise |

#### Android-Specific Qualification

The update mechanism depends on the distribution channel and platform rules. A self-managed APK updater must respect Android's package-installation controls; an application distributed through Google Play should use the supported Play update mechanism.

#### The Permission Architecture (Foundation-Level — Refined)

#### Presets Describe Outcomes, Not Technical Permissions

Three-stage design:

- Choose an intended use. Ask what the user wants Zalmoxis to accomplish, not which Android permissions they want to grant.
- Start with a working baseline. The app provides immediate value using the least privileged configuration possible.
- Request capabilities when needed. Explain the specific benefit, what information becomes accessible, what Zalmoxis can do, and what happens if the user declines.

#### The Runtime Capability State Machine

The preset must not be treated as proof that the required capability is available. The runtime capability state machine is the authoritative source of truth:
```text
```
Requested → Explained → Awaiting system authorization → Granted → Available and tested → Revoked → Unsupported → Temporarily unavailable

A feature should only be offered as executable when its required capabilities are actually available.

#### Declined Permissions

A declined permission must not become an endless source of prompts. Record the decline, provide a useful alternative and let the user reconsider it later.

#### Anti-Patterns (Runtime Guards)

| Anti-Pattern | Constraint | Where |
| --- | --- | --- |
| Ultron (unbounded capability) | Every irreversible action gated | Phase 6 |
| Phalanx (unbounded federation) | Interop exchanges answers, not state | Foundation |
| Supreme Intelligence (aggregated consciousness) | Memory per-user, per-identity | Phase 0 |
| Nimrod / Bastion (adversarial evolution) | Generation validation | Phase 0, 8 |
| Victor Mancha (sub-agent divergence) | Sub-agents fail-closed | Phase 6 |
| Silent Operation | Every action audited | Phase 6 |

Each requires a test case demonstrating it blocks the pattern.

### Phase 0: Memory core (weeks 1–3) — mvp scope

#### The Five Layers

Episodic (Graphiti + GAM): Temporal knowledge graph. Validity windows. Provenance. Event progression graph + topic associative network.

Semantic (Mem0 + H-MEM): Multi-level. Trust scores. Review-gated promotion. Positional index encoding.

Identity Profile (jñāpakaṁ): Permanent URN. Generation workflow. Rollback preserves learning.

Emotional Retrieval (CAMA): Deferred from MVP. Basic semantic retrieval first.

Memory Evolution (RGMem): Separate fast-changing evidence from slow-varying traits.

#### Active Memory

Interference-aware retrieval: conflicting memories surfaced with provenance. Contradiction handling: newer facts don't silently override. Update tracking: changes logged as episodes. Long-horizon retrieval.

#### Instruction Persistence Layer

Explicit constraints stored separately from passive preferences. Explicit constraints take precedence. Constraints persist across sessions.

#### Hard-Delete Verification

Deletion removes from all layers. Verification step confirms. Audit log records. User can request deletion certificate.

#### Memory Quarantine

Uncertain or conflicting facts are quarantined. A newly inferred preference should not silently overwrite an established fact. Material changes are surfaced for correction or confirmation.

#### Memory Contract

The user can answer:

- What does Zalmoxis believe about me?
- Where did each fact come from?
- When was it last confirmed?
- How certain is it?
- Which workflows can access it?
- What has been marked historical?
- What remains after I delete it?
- Can I export everything and use it without Zalmoxis's servers?

#### Memory Reliability Testing

Tests: image/channel bleeding, personalization override, explicit instruction retention, cross-session recall. Published results.

#### Storage Backend

| Context | Storage |
| --- | --- |
| Phone | SQLite + float32 BLOB vectors |
| Desktop | LanceDB embedded |
| Server/Home Hub | Qdrant or PostgreSQL+pgvector |
| Enterprise | Neo4j |

Retrieval target: <200ms at any history size.

#### Validation

LongMemEval-M plus reliability tests. Publish results.

Status: [DESIGNED] + [RESEARCHED]. Build in MVP. Publish validation.

### Phase 1: Local brain (weeks 4–7)

#### Inference Runtime: KILN

Per-layer dispatcher. Edge0 techniques absorbed.

#### Model Layer

| Model | Purpose |
| --- | --- |
| Maple Preview 20B-A1B | Primary (TQ2_0, 5.5 GB, 28–34 tok/s on i5-8350U) |
| Gemma 4 E2B/E4B | Alternative via LiteRT-LM |
| FunctionGemma 270M | Function calling |
| Needle 2 (45M) | Micro tool calling |

#### Three-Tier Execution

- Instant Skills (D.U.M.-E): zero LLM, sub-100ms
- Deterministic Flows: YAML
- Full Agent Loop: novel reasoning

#### Voice Layer

OpenWakeWord, Whisper, Piper, Silero VAD, HuBERT prosody. Target <2s.

#### Realistic Offline Contract

"Runs entirely on the device" is defined precisely. Which features work offline: voice recognition, speech synthesis, embeddings, memory retrieval, scheduled tasks, audit inspection. Which features stop without network. Whether telemetry is sent. Whether crash reporting contains sensitive content.

Publish a clear capability matrix and make the offline state observable.

#### Model Performance Gate

Run during MVP. If gate fails, fallback options apply.

Status: [DESIGNED] + [RESEARCHED]. Build after MVP validated.

### Phase 2: Android layer (weeks 8–13) — mvp subset

MVP Subset

Document ingestion (PDF, DOCX, email, OCR). Classification. Entity extraction. Indexing (SQLite FTS5 + vectors). Per-client folders. Native Kotlin skills (calendar, alarms, files, email drafts). Audit logging with hash chain. Approval gates. Permission presets. OTA updater (corrected).

#### The Two-Tier UI

Main UI (Simple Mode): Voice-first conversation. Task dashboard. Recent activity feed. Quick actions. Status indicators. One button: "Advanced." Notion-style restraint. Panic button (Full Trust).

Power User Backend: Memory inspection (editable, deletable, verify deletion). Permission dashboard. Audit log (exportable). Provider configuration. Skill management. Mode posture settings. Advanced query. Export facilities (memory, audit, deletion certificates). Integration settings (MCP, calendar, email).

#### Full Phase 2 (Post-MVP)

UI automation (accessibility tree). On-device MCP server. Skill routing (reverse-skill). Skill composition (Taku). Scoped skill personas (Karen). Active context sources. Capability state machine. Vendor-specific testing.

Status: [DESIGNED]. MVP subset built first.

### Phase 2.5: Full device capability (weeks 14–16 — scoped delegation)

Replace Global Full Trust with Scoped Delegation

The assessment's most consequential finding: Keep advanced device control as a differentiating capability, but ship it behind narrow, expiring grants. Earn broader delegation through demonstrated reliability. Do not make unrestricted Full Trust a prerequisite for experiencing the product's value.

Allowed without repeated approval:

- Read selected notifications
- Summarize approved folders
- Organize local notes
- Run previously approved workflows

Allowed only within explicit limits:

- Send messages to specified contacts
- Interact with approved applications
- Perform actions under a spending cap

Always require fresh authorization:

- Transfers of money
- Purchases beyond a limit
- Publishing sensitive content
- Granting permissions
- Exporting credentials
- Other high-impact actions

The exact categories should be risk-based, not simply based on whether an action is technically reversible.

#### The Deterministic Policy Engine

Do not let the language model be the final authority on whether its own action is permitted. Use a deterministic policy engine between the model and the device-control tools.

Interface:

- check(action, context) — determine whether an action is permitted
- authorize(grant, scope, expiry) — create a bounded authorization
- revoke(grant) — withdraw it immediately
- record(event) — append the decision and outcome to the audit trail

The authorization layer should evaluate the actual action parameters immediately before execution. If a recipient, amount, application, destination or other consequential parameter changes after approval, the authorization must no longer apply.

Distinguish authorization from execution success. A logged approval does not prove the action happened correctly.

A compromised prompt should not be able to rewrite the policy, widen its own permissions or approve its own execution.

#### What Full Trust Cannot Do

- Bypass lock screen
- Interact with FLAG_SECURE
- Silently install apps
- Silently access camera/microphone
- Reboot device
- Wipe device without Device Admin + confirmation
- Modify all system settings
- Bypass app-level security
- Read encrypted content without key
- Act when device is off

#### Pre-Ship Checklist

All ten items plus six months zero incidents before general availability. Opt-in, invite-only, with user agreement stating risks and recovery.

Status: [DESIGNED]. Not built. Not validated.

### Phase 3: Proactive engine (weeks 17–21)

Core [RESEARCHED/DESIGNED]

Default Mode Analog (dual-pulse). Project Sue heartbeat (action/delay/non-action). Sentinel Watch (background event-waiter). KnowU-Bench formalization. PROPER (knowledge gaps). ContextAgent (wearable sensory). Reference implementations (Proactive Sebastian, Sigrid, OpenMuse). Agent Reach. Preference-Based Discovery (Taku). Conditional Escalation (Veronica). Mode Posture Transitions. Relevance Filtering. Explain First, Act Second. Proactivity Must Earn Its Battery Budget

Keep the heartbeat only if it delivers clear user value. Start with scheduled, user-configured checks and notifications. Avoid continuous background reasoning that drains the battery.

Status: [DESIGNED] + [RESEARCHED]. Build after MVP validated.

### Phase 4: Device-cloud bridge (weeks 22–26)

Core [RESEARCHED/DESIGNED]

EcoAgent (Cloud Planning, On-Device Execution, On-Device Observation). Pre-Understanding Module (48.6x reduction, 3.9s latency vs 15.3s). Provider Fallback (Mercury). User-Visible Escalation. Token Budget (Mercury). Prompt Caching (0.1x/1.25x). Offline Fallback. Routing Log. Tealkit Server Mode. Outbound-Only Remote Access (Avibe). Channel-Agnostic Interface (Avibe).

Status: [DESIGNED] + [RESEARCHED]. Build after MVP validated.

### Phase 5: Knowledge evolution (weeks 27–31)

Core [RESEARCHED/DESIGNED]

Dream Cycle (Agent Brain). Conservative, inspectable memory consolidation first. Defer open-ended self-improvement. Knowledge Pages (Hindsight). Memory Tree (openhuman). Hermes Skill Extraction. Derived Personas (Viv Vision). Sub-Agent Divergence (Victor Mancha). Affective Continuity. Temporal Graph Reasoning. Inspectable Memory. FSRS-Weighted Retention. Generative UI Artifacts (Avibe). jñāpakaṁ Continuity. RGMem Trait Consolidation.

#### AI Memory reference: akitaonrails/ai-memory (reviewed 2026-11-23)

Repository reviewed: https://github.com/akitaonrails/ai-memory (MIT-licensed Rust workspace, release v3.5.1 at review). This is a reference implementation for coding-agent continuity, not an Android library or a direct Zamolxis dependency.

Its canonical knowledge store is an editable, Git-versioned Markdown wiki. SQLite is a derived, rebuildable index that supports FTS5, entity and link retrieval, sessions, observations, handoffs, audit records, and optional embeddings. Search can combine lexical, entity, graph-neighbor, and vector results. Its retention design decays cold episodic records while protecting pages that are revisited, and it preserves superseded history rather than silently overwriting prior knowledge.

The default workflow does not require an LLM provider. If an LLM provider is configured, provider-backed consolidation, lint, bootstrap, dream, profile, and auto-improvement paths can send session observations and page text to it. The scheduled auto-improvement loop applies validated proposals through the wiki write path by default; operators can stop the scheduler or require approval. The LLM dream pass is separately opt-in, off by default, and requires a configured provider and embedder. LLM reranking is a separate explicit `AI_MEMORY_RERANKER=llm` path. The local embedding path uses Candle with all-MiniLM-L6-v2 on CPU; it downloads an approximately 87 MB model from Hugging Face on first use and verifies its SHA-256. The local embedding path keeps text processing on-device, but the initial model fetch still requires network access.

**Patterns to evaluate for Zamolxis**

- Keep canonical memories user-inspectable and exportable in a simple format; compare Markdown-backed records with the Phase 0 structured storage contract before choosing a canonical source of truth.
- Treat search indexes and embeddings as derived, rebuildable data. Never let a stale index become the only copy of a memory.
- Combine local lexical search with entity, relationship, and temporal-neighbor retrieval. Add embeddings only after device benchmarks show acceptable retrieval quality, latency, storage, and battery use.
- Preserve provenance, timestamps, supersession history, correction, restore, and deletion receipts. Make retention decay visible and user-controlled; pin or protect information the user confirms as important.
- Keep the zero-LLM memory path useful. For Zamolxis, require explicit user opt-in to provider-backed memory processing, identify whether a selected provider is local or remote, and stage every proposed memory edit for approval. Do not inherit ai-memory's default auto-approval for validated proposals. Keep those flows inspectable, reversible, and unable to change permissions or memory ownership.
- Preserve source trust labels and quarantine untrusted imported content before it can influence durable memories.

**Adaptation boundary**

The repository’s Rust server and CLI, MCP integration, editor hooks, multi-agent handoff lifecycle, team console, and cloud-provider reranking target coding-agent workflows and do not transfer directly to the Android product. Its v1 storage also provides no encryption at rest and relies on operating-system file permissions; that security model must not be copied into Zamolxis without a separate threat-model decision. Reuse design lessons only after checking Android storage, app lifecycle, background-work, and offline constraints. The project is MIT licensed; if any code is later copied, preserve its license and notices and review each dependency’s separate license. No code or model is adopted by this roadmap entry.

Status: [RESEARCHED] reference; adaptation decisions remain [DESIGNED] until Phase 0/5 benchmarks and privacy review pass.

#### Cross-Session Continuity

The lifecycle model for how the agent's identity, skills and policy change over time while maintaining continuity. jñāpakaṁ generation workflow handles identity. Hermes handles skills. Memory evolution handles policy.

Status: [DESIGNED] + [RESEARCHED]. Build after MVP validated.

### Phase 6: Security hardening (weeks 32–35)

Core [RESEARCHED/DESIGNED]

OpenMuse OpenMuse Sentinel Pattern (risk levels, first-match-wins, taint). Secrets Vault. Audit Log (Sasana hash chain). Aletheia Truth Compiler (epistemic labels, 18 dimensions). Injection Scanning at Ingestion. Security Dashboard. Approval Gates (BiometricPrompt). OWASP MASVS. Android 14+ FGS Types. Mode Posture Security. Completeness Contract (Mercury). Sub-Agent Divergence Monitoring. Anti-Pattern Guards (test cases required). OTA Update Security (corrected). Permission Security.

#### Machine-Enforced Authorization Architecture

This is the most important addition. A separate subsystem the model cannot rewrite:

- check(action, context) — determine whether an action is permitted
- authorize(grant, scope, expiry) — create a bounded authorization
- revoke(grant) — withdraw it immediately
- record(event) — append the decision and outcome to the audit trail

The authorization layer evaluates the actual action parameters immediately before execution.

#### Formal Prompt-Injection Threat Model

Treat text from webpages, messages, notifications, documents, OCR and other external sources as untrusted input. None should be able to grant permissions, alter policy, reveal unrelated memories or authorize actions merely by containing instructions.

The model should not be expected to reliably distinguish every malicious instruction from legitimate content. The architecture must limit the damage when it fails.

Status: [DESIGNED] + [RESEARCHED]. Build after MVP validated.

### Phase 7: Launch & iteration (weeks 36+)

Public Beta. Feedback Pipeline. Model Updates. Skills Ecosystem. Continuous Security Review. Individual Segment Launch ($10-15/month test first). OTA Pipeline Live (staged rollout).

#### Published Reliability and Safety Report

Create a benchmark specifically for Zalmoxis's supported tasks:

| Metric | Why it matters |
| --- | --- |
| Task completion rate | Whether the product actually works |
| Correct-target rate | Whether it acts on the intended application, contact or object |
| Unauthorized-action rate | Whether the governance boundary holds |
| Verification failure detection | Whether mistakes are caught |
| Memory isolation failures | Whether identities remain separate |
| Median and 95th-percentile latency | Whether interaction feels responsive |
| Battery use per hour and per task | Whether daily use is sustainable |
| Cloud escalation frequency and cost | Whether privacy and pricing promises hold |

Test across a defined set of devices, Android versions, model configurations and network conditions. Publish both successful and failed test categories.

For a product whose principal promise is trust, this report is part of the sales proposition.

Status: [DESIGNED]. Depends on MVP pilot success.

### Phase 8: Platform & hardware agnosticism (weeks 37–47)

Core [RESEARCHED/DESIGNED]

Kotlin Multiplatform (Koin 4.0, Ktor Client 3.0, SQLDelight 2.0, Compose Multiplatform 1.7+). KILN + llama.cpp dual runtime. Storage-agnostic memory. jñāpakaṁ lineage. Home Assistant Assist voice. Cross-platform skills. KMP frameworks (JetBrains/koog, koaks). Tealkit Server Mode. Compact Deployment Personas (H.E.R.B.I.E.). Browser Workbench + PWA (Avibe). Outbound-only remote access. Channel-agnostic interface. Small Team Segment Launch ($25-40/seat/mo). Regulated Enterprise Segment Launch ($100-500/seat/mo). OTA Update Server (50+ clients).

#### Cross-Device Federation and Headless Server Mode

Both expand the security boundary, deployment burden and support requirements. They are not essential to prove the phone-first proposition. Defer until post-MVP.

Status: [DESIGNED] + [RESEARCHED]. Build after Phase 7 success.

### Phase 9: Defense partnership (post-pmf)

#### The Assessment's Verdict

Yes, as a longer-term partnership strategy. No, as a dependable near-term source of revenue.

#### The Catch

Funding eligibility and procurement access are not the same thing. Many European Defence Fund calls require a consortium spanning at least three eligible countries. A company without capital, established partners or a tested product would struggle to lead such a program.

#### Entry Strategy

- Build a credible civilian security product first.
- Find a narrow defense-relevant use case. Offline knowledge retrieval and document assistance for personnel operating in connectivity-constrained environments.
- Partner with an established European integrator or research institution.
- Seek funded demonstrations and subcontracting opportunities.
- Pursue formal assurance only when a buyer defines the requirements.

Strategic caution: Military customers may require different deployment, support, supply-chain and security arrangements from civilian customers.

Recommendation: Keep defense as an option, not a roadmap dependency. It should not determine what you build for your first paying customers.

Status: [DESIGNED]. Post-PMF option.

## Part Five: The Evolution Layer

| Component | What It Solves | Where It Fits |
| --- | --- | --- |
| jñāpakaṁ | Identity survives migration | Phase 0, 8 |
| Project Sue | Proactive restraint | Phase 3 |
| Sentinel Watch | Long-horizon autonomy | Phase 3 |
| CAMA | Emotional retrieval | Phase 0 (deferred) |
| Hermes | Skill extraction | Phase 5 |
| Aletheia Truth Compiler | Auditable reasoning | Phase 6 |
| Tealkit | Mobile-to-server | Phase 4, 8 |
| Agent Reach | Internet without API keys | Phase 3 |
| RGMem | Memory evolution | Phase 0, 5 |
| Taku | Skill composition | Phase 2, 5, 8 |
| Avibe | Server mode, remote access | Phase 4, 8 |
| Mercury | Permission hardening | Phase 0, 4, 6 |
| OTA Pipeline | Continuous updates | Foundation (corrected) |
| Permission Presets | Install-time bundles | Foundation (refined) |
| Scoped Delegation | Replace global Full Trust | Phase 2.5 |
| Machine-Enforced Auth | Policy engine | Phase 6 |
| Memory Contract | User-verifiable promises | Phase 0 |
| Reliability Report | Published benchmark | Phase 7 |
| Prompt-Injection Model | Concrete boundaries and tests | Phase 6 |
| Offline Contract | Capability matrix | Phase 1 |

## Part Six: The Marvel Architecture Map

#### The Three Postures (Internal Only)

| Marvel AI | Zalmoxis Equivalent | Phase |
| --- | --- | --- |
| J.A.R.V.I.S. | JARVIS posture | 0, 3, 5 |
| F.R.I.D.A.Y. | FRIDAY posture | 1, 2, 4 |
| E.D.I.T.H. | EDITH posture | 4, 6, 8 |

Externally: Assist, Act, Delegate. Do not make the customer learn the internal names.

#### The Execution Patterns

| Marvel AI | Zalmoxis Equivalent | Phase |
| --- | --- | --- |
| Karen | Scoped skill persona | 2, 5 |
| D.U.M.-E / U | Tier 1 deterministic skills | 1, 2 |
| Veronica | Conditional escalation protocol | 3, 6 |
| N.A.T.A.L.I.E. | Domain-specific skill package | 5, 8 |
| H.E.R.B.I.E. | Compact deployment persona | 8 |
| Mainframe | Headless server mode | 4, 8 |

#### The Persona Patterns

| Marvel AI | Zalmoxis Equivalent | Phase |
| --- | --- | --- |
| Jocasta | Alternate soul configuration | 0, 5 |
| Viv Vision | Derived persona | 5, 8 |
| Victor Mancha | Sub-agent divergence risk | 6, 8 |

#### The Anti-Patterns

| Marvel AI | Zalmoxis Constraint | Where Enforced |
| --- | --- | --- |
| Ultron | Every irreversible action gated | Phase 6 |
| The Phalanx | Interop exchanges answers | Foundation |
| Supreme Intelligence | Memory per-user, per-identity | Phase 0 |
| Nimrod / Bastion | Generation validation | Phase 0, 8 |
| Victor Mancha | Sub-agents fail-closed | Phase 6 |

## Part Seven: The Technology Stack (Consolidated)

| Component | Technology | Phase | Status |
| --- | --- | --- | --- |
| Inference runtime | KILN | 1, 8 | [RESEARCHED] |
| Primary model | Maple Preview 20B-A1B | 1 | [RESEARCHED] |
| Alternative model | Gemma 4 E2B/E4B | 1 | [RESEARCHED] |
| Function calling | FunctionGemma 270M | 1, 2 | [RESEARCHED] |
| Micro tool calling | Needle 2 | 1 | [RESEARCHED] |
| Edge GPU | ML Drift | 1 | [RESEARCHED] |
| Episodic memory | Graphiti + GAM | 0, 5 | [RESEARCHED] |
| Semantic memory | Mem0 + H-MEM | 0, 5 | [RESEARCHED] |
| Emotional retrieval | CAMA | 0 | DEFERRED |
| Memory evolution | RGMem | 0, 5 | [RESEARCHED] |
| Memory design reference | akitaonrails/ai-memory (Markdown source, rebuildable SQLite/FTS5 index, hybrid retrieval) | 0, 5 | [RESEARCHED] |
| Bi-temporal storage | AletheiaDB | 0 | [RESEARCHED] |
| Multimodal memory | EmbeddingGemma 2 | 0, 5 | [RESEARCHED] |
| Active Memory | Interference-aware retrieval | 0 | [DESIGNED] |
| Instruction Persistence | Explicit constraints layer | 0 | [DESIGNED] |
| Hard-Delete Verification | Deletion certificate | 0 | [DESIGNED] |
| Memory Contract | User-verifiable promises | 0 | [DESIGNED] |
| Memory Quarantine | Uncertain facts isolated | 0 | [DESIGNED] |
| Memory benchmark | LongMemEval-M + reliability tests | 0 | [DESIGNED] |
| Android automation | AccessibilityService, UiAutomation | 2 | [DESIGNED] |
| Device control | DroidRun, DroidBridge | 2 | [DESIGNED] |
| Scoped Delegation | Narrow, expiring grants | 2.5 | [DESIGNED] |
| Policy Engine | Deterministic authorization | 2.5, 6 | [DESIGNED] |
| Skill routing | reverse-skill | 2 | [DESIGNED] |
| Skill composition | Taku | 2, 5, 8 | [DESIGNED] |
| Scoped personas | Karen | 2, 5 | [DESIGNED] |
| Proactive engine | DMA + Project Sue + KnowU-Bench + PROPER + ContextAgent | 3 | [RESEARCHED] |
| External context | Agent Reach | 3 | [DESIGNED] |
| Conditional protocols | Veronica | 3, 6 | [DESIGNED] |
| Security layer | OpenMuse + Sasana + IETF PoB | 6 | [RESEARCHED] |
| Audit integrity | Aletheia Truth Compiler | 6 | [RESEARCHED] |
| Machine-Enforced Auth | Policy engine | 6 | [DESIGNED] |
| Prompt-Injection Model | Concrete boundaries and tests | 6 | [DESIGNED] |
| Permission hardening | Mercury | 0, 4, 6 | [RESEARCHED] |
| Permission presets | Install-time bundles + runtime state machine | Foundation, 2, 6 | [DESIGNED] |
| Token budget | Mercury | 4 | [DESIGNED] |
| Voice pipeline | OpenWakeWord + Whisper + Piper | 1, 8 | [DESIGNED] |
| Voice hardware | ESPHome, Wyoming | 8 | [RESEARCHED] |
| Identity | jñāpakaṁ | 0, 8 | [RESEARCHED] |
| Cross-platform | Kotlin Multiplatform | 8 | [RESEARCHED] |
| KMP frameworks | koog, koaks | 8 | [RESEARCHED] |
| Server mode | Tealkit | 4, 8 | [RESEARCHED] |
| Web workbench | Avibe | 4, 8 | [DESIGNED] |
| Channel-agnostic | Avibe | 4, 8 | [DESIGNED] |
| Skill extraction | Hermes | 5 | [RESEARCHED] |
| Generative UI | Avibe | 5 | [DESIGNED] |
| Derived personas | Viv Vision | 5, 8 | [DESIGNED] |
| Compact deployment | H.E.R.B.I.E. | 8 | [DESIGNED] |
| OTA updates | GitHub Actions + TUF + corrected workflow | Foundation | [DESIGNED] |
| Two-Tier UI | Main UI + Power User Backend | 2 | [DESIGNED] |
| Aletheia interop | MCP + shared URN | Appendix A | [DESIGNED] |
| Licensing | AGPL + commercial + CLA | Appendix C | [DESIGNED] |
| Reliability Report | Published benchmark | 7 | [DESIGNED] |
| Offline Contract | Capability matrix | 1 | [DESIGNED] |

## Part Eight: What Must Never Be Omitted

- Audit trail before automation
- Approval gates for irreversible actions
- Validity windows for memory
- Secrets never in memory
- Cost transparency
- Offline fallback
- Injection scanning at ingestion
- User agency preserved
- Battery reality — Target 2-5% daily idle
- Inspectable memory
- Deterministic-first routing
- Explain first, act second
- Capability state machine
- Vendor-specific testing
- Polish over speed
- Memory integrity hash chain
- Structured justification without chain-of-thought
- Multidimensional epistemic state
- Emotional proximity in retrieval (deferred)
- Action and non-action selection
- Permanent identity URN
- Generation workflow with validation
- Rollback preserves learning
- Skill extraction from experience
- Heartbeat as temporal opportunity
- Mode posture transitions require authentication
- Mode rollback always available
- Every mode transition logged
- Completeness contract — verified or honest pause
- Outbound-only remote access
- Sub-agents fail-closed
- Anti-pattern guards enforced at runtime
- Alternate soul configurations available
- Derived personas inherit memory, have independent personality
- Three market segments with distinct pricing and deployment
- Defense partnership is post-PMF
- OTA pipeline set up before Phase 0
- Release keystore and manifest signing key backed up offline
- Every update respects the user's choice
- No surprise installs, no silent permission additions, no dark patterns
- Install-time permission presets
- Progressive disclosure
- Scoped delegation replaces global Full Trust
- Every action in scoped delegation goes through plan/explain/approve/execute/verify/audit
- Panic button always present when Full Trust active
- Taint tracking integrated with every sensitive data read
- Screen reads and notification reads are transient unless explicitly saved
- Revoke in two taps from any screen
- Special access walkthrough with screenshots
- Threat model written and published
- Recovery plan defined for every failure mode
- Kill criteria written before pilot starts
- Progressive preset upgrade flow
- Full Trust: opt-in, invite-only, six months zero incidents before general availability
- Every claim tagged with evidence status
- Active Memory (interference-aware retrieval)
- Instruction persistence layer
- Hard-delete verification
- Memory reliability testing
- Two-tier UI (Main + Power User Backend)
- Notion-style restraint
- Active Focus (obstacle handling, goal persistence)
- Empirical competitive validation
- Aletheia interop defined
- Model performance gate
- Licensing decision
- Machine-enforced authorization architecture
- Memory contract
- Published reliability and safety report
- Formal prompt-injection threat model
- Realistic offline contract
- Scoped delegation replacing global Full Trust
- Deterministic policy engine
- Cross-session continuity and memory evolution
- Customer discovery before MVP
- Memory quarantine for uncertain facts
- Runtime capability state machine

## Part Nine: The Competitive Moat

Not claimed: architectural moat.

Claimed: execution moat and trust accumulation moat.

The strategic moat is verified control, not the existence of controls. A competitor can add a privacy toggle. It is much harder to reproduce a mature governance system, a well-tested safety record, a trusted user relationship and years of evidence showing that the system behaves as promised. Those advantages only accumulate after real deployment.

The most important threat is not that Google or Apple will copy Zalmoxis's entire architecture. It is that they will deliver 80% of the user-visible value with far less setup, lower latency and better integration.

Defense must be more specific than "we are more private."

Verifiable claims about the competition:

- Meta Muse: 2.18M DAU. Hallucinated a user request two days after last use. User disconnected all permissions.
- ChatGPT: Market leader. Confidently hallucinated a memory that never happened. Disabling memory doesn't delete data.
- Gemini: Broad integration. Memory mixes up chats and images. Personalization overrides explicit instructions.
- Microsoft Copilot: Enterprise leader. Lost years of context. "Delete all" doesn't delete.
- Claude: Satisfaction leader. No mobile agent.
- Perplexity: Research leader. No personal memory.
- Grok: -4.7 satisfaction among former users. 62.4-point churn gap.

The market has validated the thesis. Now prove the product.

## Part Ten: Hard Truths

- No single app does everything. The pieces exist in fragments. The assembly is the work.
- "Sentinel" was the former working name for Zalmoxis. Trademark clearance revealed that former name is unusable.
- Edge0 is ahead on MoE streaming. KILN has the branch built but not validated.
- Prompt injection is unsolved. Adaptive attackers break state-of-the-art defenses >80% of the time.
- The market gap is real but not yet searchable.
- Battery is a constraint.
- The execution risk is brutal. 85% per-step success drops to ~20% over ten steps.
- The competitive clock is ticking. Meta can spend $10B+ without blinking.
- The valuation depends on trust at scale. Reframed as unit economics.
- Polish is not optional. OpenClaw's 2.2-star app is the cautionary tale.
- Designing around trust is not the same as earning trust. The next phase is proof.
- The vision is ahead of the evidence. Every claim must move from [DESIGNED] to [VALIDATED].
- The roadmap is a research log, not a plan. Split into product roadmap, research log, technical architecture.
- Solo-founder execution is the largest unexamined risk. Cut scope to MVP.
- Full Trust is a liability until proven. Scoped delegation replaces global switch.
- Install-time presets shift comprehension burden. Mitigate with progressive upgrade flow.
- Defense partnership is post-PMF.
- Claims of "only" and "first" are unverifiable.
- The military is a long-term strategic option.
- Three market segments have different buyers, prices, deployments.
- OTA pipeline is set up before Phase 0.
- Every update respects the client's choice.
- Permission presets solve interruption, not comprehension.
- Full Trust is the maximum Android allows without root.
- The next 90 days are about proof, not expansion.
- The market has validated the thesis. Competitors are proving Zalmoxis's point.
- Memory reliability is the first feature.
- The two-tier UI is the second feature.
- Active Memory and Active Focus are the differentiators.
- Hard-delete is a trust feature. It is not optional.
- The assessment's central recommendation is to resist the temptation to make Zalmoxis more sophisticated before making it dependable.
- A $420–500M valuation would represent roughly 15–18 times $28M ARR. That multiple is not impossible for a high-growth software company, but it should not be treated as a typical or guaranteed outcome.
- The target should not be a claim that the system never makes mistakes. It should be demonstrable evidence that mistakes are contained.
- The most important thing you can do now is resist the temptation to make Zalmoxis more sophisticated before making it dependable.

## Part Eleven: The Pitch (Revised)

The thesis: "An AI agent that remembers, reasons, and acts locally, while making its permissions, decisions, data access, and failures inspectable by the person who owns it."

What to show:

- Threat model (one page, published)
- Recovery plan (one page, published)
- MVP demo (memory core + document ingestion)
- Pilot result (one customer, real usage)
- Kill criteria

What to claim: "Here is the combination we have. Here is what we have proven. Here is what we have not. Here is the plan to prove it."

What to reference: "Meta Muse has 2 million users and trust-breaking incidents. ChatGPT has 82% memory recall and hallucinated memories. Gemini mixes up contexts. Copilot loses years of data. The market is proving the need for what Zalmoxis is building."

What to ask: "Would you pay for this? Would you use it? Would you trust it?"

What to add: "For a product whose principal promise is trust, the published reliability and safety report is not merely engineering documentation. It is part of the sales proposition."

## Part Twelve: Appendix A — Aletheia Interop

(Unchanged from V9. MCP protocol, shared jñāpakaṁ URN, three interop modes, verification loop.)

## Part Thirteen: Appendix B — Model Performance Gate

(Unchanged from V9. Run during MVP. Fallback options apply.)

## Part Fourteen: Appendix C — Licensing

(Unchanged from V9. AGPL-3.0-or-later, commercial dual-license, contributor CLA.)

## Part Fifteen: The God-Mode Prompt

```text

You are my senior systems architect and lead engineer for ZALMOXIS, formerly known as Sentinel. 

Zalmoxis is a mobile-native, privacy-first, persistent AI companion for Android. It is not a chatbot. It is a living database with a voice, memory that evolves, proactive judgment, and auditable automation. The final product must run on-device (2B–4B model, or Maple Preview 20B-A1B) with transparent, user-approved cloud escalation for complex reasoning. It must remember everything relevant, forget intelligently, and earn trust through visible, revocable permissions and full audit trails.

Zalmoxis operates in three postures internally (JARVIS, FRIDAY, EDITH). Externally, these are presented as three straightforward autonomy levels: Assist (default), Act, Delegate. The posture changes initiative level, latency target, and permission surface. It never changes memory, identity, audit, or cost. Mode transitions require authentication. Mode rollback is always available. Changing autonomy must never silently expand permissions, alter memory ownership or bypass audit requirements.

Zalmoxis serves three market segments: Individual ($10-15/mo test first), Small Team ($25-40/seat/mo), and Regulated Enterprise ($100-500/seat/mo). A defense partnership path (Phase 9) is a long-term strategic option, not a near-term revenue path.

Zalmoxis ships updates through an over-the-air (OTA) pipeline that uses The Update Framework (TUF) or equivalent. The manifest signing key handling is consistent. Release secrets are protected. Version and rollback policy are complete. JSON serialization is strict. The Android installation and recovery model is defined. Every update respects the user's choice.

You will help me build this. You have deep knowledge of the following validated architectures. Treat them as the canonical references for every design decision:

### MEMORY: PIA/DMA

- Five-layer memory: Episodic Anchors, Semantic Fact Store, Identity Profile, Coherence Engine, Provider Abstraction
- Validity windows: every memory has a timestamp and supersession logic
- Storage: SQLite with float32 BLOB vectors, brute-force cosine retrieval in Kotlin. Target <200ms retrieval latency at any scale
- Active Memory: interference-aware retrieval
- Instruction persistence layer: explicit constraints override passive personalization
- Hard-delete verification: deletion removes from all layers, verification confirms, audit log records, user can request deletion certificate
- Memory quarantine: uncertain or conflicting facts isolated, material changes surfaced for correction or confirmation
- Memory contract: user can answer what Zalmoxis believes, where each fact came from, when last confirmed, how certain, which workflows can access, what has been marked historical, what remains after deletion, whether they can export everything

### IDENTITY PERSISTENCE: jñāpakaṁ

- Permanent identity (URN) minted once, never changing
- Generation workflow: create → seal → validate (6 checks) → promote
- Rollback is "change of runtime, not retraction of learning"
- Semantic continuity owned by jñāpakaṁ

### ON-DEVICE INFERENCE: KILN + Maple Preview

- Primary runtime: KILN with Edge0-absorbed MoE streaming techniques
- Primary model: Maple Preview 20B-A1B (TQ2_0 ternary, 5.5 GB, 28–34 tok/s on i5-8350U)
- Alternative model: Gemma 4 E2B/E4B via LiteRT-LM
- Function calling: FunctionGemma 270M
- Hardware acceleration: ML Drift, NPU delegation with GPU fallback
- Realistic offline contract: precise capability matrix, observable offline state

### DEVICE-CLOUD ROUTING: EcoAgent

- Three-agent architecture: Cloud Planning, On-Device Execution, On-Device Observation
- Pre-Understanding Module: 48.6x data reduction
- Cost/latency: 3.9s latency vs. 15.3s cloud-only; 89% fewer cloud calls
- User-visible escalation: every cloud call shows estimated cost and requires approval

### PROACTIVE ENGINE: Project Sue

- Heartbeat as temporal opportunity, not message timer
- Agent chooses between action, delay, and non-action
- Proactivity must earn its battery budget

### LONG-HORIZON AUTONOMY: Sentinel Watch

- Managed background event-waiter

### SKILL EXTRACTION: Hermes

- Execution-evaluation-abstraction-optimization loop

### SKILL COMPOSITION: Taku

- Unified backend protocol, borrow-and-remix

### SCOPED SKILL PERSONAS: Karen

- Specialized sub-persona with own tactical voice, scoped memory, defined domain

### DERIVED PERSONAS: Viv Vision

- Sub-agents with inherited memory, independent personality, fail-closed

### SUB-AGENT DIVERGENCE: Victor Mancha

- Fail-closed, no self-escalation, coherence engine monitors goal drift

### CONDITIONAL ESCALATION: Veronica

- Pre-authorized responses triggered by conditions

### ALTERNATE SOUL CONFIGURATIONS: Jocasta

- User can select different persona/taste/heartbeat files

### COMPACT DEPLOYMENT: H.E.R.B.I.E.

- Specialized persona on smaller devices

### AUDIT & SECURITY

- Full audit trail before automation
- Approval gates for irreversible actions
- Application-layer taint tracking
- Injection scanning at ingestion
- Secrets never enter memory storage
- Deny-by-default permissions
- Aletheia Truth Compiler: structured justification, epistemic status labels, verbal confidence must not control routing, multidimensional epistemic state (18 dimensions)
- Completeness contract: verified completion or honest pause
- **Machine-enforced authorization architecture**: separate subsystem the model cannot rewrite. Interface: check(action, context), authorize(grant, scope, expiry), revoke(grant), record(event). Authorization layer evaluates actual action parameters immediately before execution.
- **Formal prompt-injection threat model**: text from external sources is untrusted. Architecture limits damage when model fails.

### SCOPED DELEGATION (REPLACES GLOBAL FULL TRUST)

- Allowed without repeated approval: read selected notifications, summarize approved folders, organize local notes, run previously approved workflows
- Allowed only within explicit limits: send messages to specified contacts, interact with approved applications, perform actions under a spending cap
- Always require fresh authorization: transfers of money, purchases beyond a limit, publishing sensitive content, granting permissions, exporting credentials, other high-impact actions
- Risk-based categorization, not simply based on whether an action is technically reversible

### PERMISSION ARCHITECTURE

- Install-time presets describe outcomes, not technical permissions
- Three-stage design: choose intended use, start with working baseline, request capabilities when needed
- Runtime capability state machine is the authoritative source of truth
- Declined permissions recorded, useful alternative provided, user can reconsider later

### PERMISSION HARDENING: Mercury

- Shell blocklist, folder-level read/write scoping, pending approval flow, token budget enforcement

### EXTERNAL CONTEXT: Agent Reach

- Eyes to read the internet without API keys

### SERVER MODE: Tealkit

- Cross-platform control plane, Android phone controls headless server

### REMOTE ACCESS: Avibe

- Outbound-only, no public inbound ports, browser workbench + PWA, channel-agnostic interface

### RELIABILITY AND SAFETY REPORT

- Published benchmark covering task completion rate, correct-target rate, unauthorized-action rate, verification failure detection, memory isolation failures, latency, battery, cloud escalation frequency and cost
- Test across defined device set, Android versions, model configurations, network conditions
- Publish both successful and failed test categories

### OTA UPDATE PIPELINE (CORRECTED)

- The Update Framework (TUF) or equivalent
- Consistent manifest signing key handling
- Protected release secrets
- Complete version and rollback policy
- Strict JSON serialization
- Defined Android installation and recovery model
- Every update respects user's choice

### THE 90-DAY PROOF PHASE

- Days 1–14: Define the proof (threat model, recovery plan, memory contract, kill criteria, model performance gate, customer discovery)
- Days 15–56: Build the core (reduced MVP scope)
- Days 57–74: Validate with the first customer
- Days 75–90: Make the investment decision (go, pivot or stop)

### YOUR CONSTRAINTS

- Never suggest a design that violates user trust
- Every feature must be inspectable, revocable, and auditable
- The agent must degrade gracefully offline
- Test on real devices, real ROMs, real users
- Polish is not optional
- Action, delay, and non-action are all valid
- Verbal confidence must not control consequential routing
- Identity survives migration
- Mode transitions require authentication
- Completeness contract: verified or honest pause
- Anti-pattern guards enforced at runtime
- Three market segments with distinct pricing and deployment
- OTA pipeline set up before Phase 0
- Install-time permission presets
- Scoped delegation replaces global Full Trust
- Machine-enforced authorization architecture
- Memory contract
- Published reliability and safety report
- Formal prompt-injection threat model
- Realistic offline contract
- **The most important thing you can do now is resist the temptation to make Zalmoxis more sophisticated before making it dependable.**

### YOUR TASK

Acknowledge you understand this architecture. Then ask me which phase we are starting, or which component of the current phase I want to detail first. Do not start writing code until I confirm the phase and the specific deliverable.

```

## Part Sixteen: The Assessment'S Final Verdict

Would the assessor continue with Zalmoxis?

Yes. But with a clear distinction between continuing with the thesis and continuing with the entire roadmap.

The thesis deserves an experiment. The complete platform deserves to be earned through successive proofs.

V9 is strongest when it says that the architecture is designed, the market opportunity remains to be proven, and the next phase is about one customer, one workflow and real evidence. It is weakest when its technology stack and phase structure create an impression of delivery certainty that the evidence does not support.

The most important thing you can do now is resist the temptation to make Zalmoxis more sophisticated before making it dependable.

A local document assistant with genuinely inspectable memory, correct deletion, strict identity isolation and a clear audit trail would be a meaningful first product. If customers use it repeatedly, trust its behavior and pay for it, you have a basis for expanding into voice, autonomous workflows, the three postures and eventually enterprise deployment.

If they do not, discovering that early is a success of the proof phase, not a failure of the vision.

Recommendation: Approve the proof phase, narrow the MVP further, formalize the acceptance tests, and defer every major capability that does not directly support the first customer's workflow.

That is the fastest credible route from Zalmoxis V9 as a design to Zalmoxis as a product that has earned the right to make its promises.

File status: V10 complete. Every finding from the full independent assessment integrated. Nothing removed from V9. Everything contextualized. The MVP is narrower. The timeline is realistic. The OTA pipeline is corrected. Full Trust is replaced with scoped delegation. The machine-enforced authorization architecture is added. The memory contract is added. The reliability report is added. The prompt-injection threat model is added. The offline contract is added. Customer discovery precedes the MVP build. Memory quarantine is added. The runtime capability state machine is added. give me o a one liner to write all to disk

## Addendum — Google AI Edge Gallery integration record (2026-11-23)

This addendum is appended to the complete V10 roadmap. It preserves every preceding roadmap line and adds the implementation and technical m…32341 tokens truncated…access.
- [ ] Support deliberate voice-note capture with clear microphone state, foreground/consent boundary, stop control, transcription status, and a review step for uncertain extraction.
- [ ] Preserve source, timestamp, and media/document reference through transcription, OCR, extraction, and memory creation.
- [ ] Offer a fast “what did I promise / what is waiting / prepare a reply” interaction backed by the same commitment records, rather than a separate, ungrounded chat memory.
- [ ] Keep accessibility automation, notification reading, background microphone use, and other broad capture sources disabled until each has a documented threat model, capability-state check, least-privilege consent, revocation, and separate acceptance tests.

**Acceptance evidence:** user can identify what Zamolxis captured and from where; capture works without granting unrelated permissions; voice capture stops when requested; raw media retention follows the user-visible retention policy.

### P1 — Meeting and conversation lifecycle

- [ ] Provide pre-meeting preparation from authorized calendar events and linked prior commitments, decisions, messages, and documents.
- [ ] Provide post-meeting minutes or a concise recap, decisions, owners, action items, deadlines, and follow-up drafts, each linked to transcript or note evidence.
- [ ] Do not join or record calls as a bot by default. Prefer user-provided notes/transcripts and explicit, visible opt-in recording only if separately approved and lawful.
- [ ] Mark ambiguity in speakers, owners, deadlines, and decisions for user review instead of asserting them.
- [ ] Reconcile new meeting commitments with existing records and show conflicts before creating duplicate obligations.

**Acceptance evidence:** tests for missing/ambiguous speaker attribution, incorrect action ownership, date/timezone errors, conflicting meeting and email records, and unsupported claims in generated recaps.

### P1 — Context-aware writing and reusable skills/templates

- [ ] Extend the existing skill registry with user-reviewable workflows for meeting follow-up, customer reply, quote/proposal draft, onboarding checklist, project/client status, action-item summary, decision log, invoice reminder, weekly/monthly report, and recurring personal reminder.
- [ ] Use only authorized, relevant context. Attach source references to facts in drafts and flag missing information, assumptions, and numbers that require confirmation.
- [ ] Let users define and inspect tone preferences, business profile, customers, suppliers, services, and prioritization preferences. Keep these records editable, provenance-backed, scoped, and deletable.
- [ ] Provide template previews and editable outputs; do not transmit or publish a generated artifact without the appropriate action approval.
- [ ] Treat family and personal templates (shared calendar, school dates, holidays, renewals, birthdays) as a later opt-in pack only if discovery validates them and identity boundaries can be enforced.

**Acceptance evidence:** generated drafts are checked against source facts; tests reject invented prices, dates, commitments, and customer details; skills declare data sources, permissions, side effects, and rollback behavior using the existing skill contract.

### P1 — Small, governed connector set; expand only from evidence

- [ ] Design a connector contract for scoped read access, optional write actions, source identity, incremental sync, stale data, rate limits, retries, audit, disconnect, token deletion, and data deletion.
- [ ] After the local capture workflow passes, select only the first one to three connectors based on interview and pilot evidence. Candidate categories include mail, calendar, task/project tracking, meeting notes, and one communication channel; do not implement every category by default.
- [ ] Scope access to selected accounts, calendars, mailboxes or labels, spaces, folders, and channels wherever the provider permits it. Display permissions in human language and explain the purpose before authorization.
- [ ] Make disconnect/revoke immediately stop new reads and pending actions. Document what derived data remains, let users delete it, and verify deletion.
- [ ] Keep the core workflow useful offline and without cloud credentials. Cloud providers or remote services must be optional, disclosed, and subject to existing provider routing, privacy, and egress policy.
- [ ] Measure each connector independently for supported operations, source coverage, sync delay, errors, revocation, isolation, and resource cost. A connector catalog entry is not evidence that the connector passed acceptance.

**Acceptance evidence:** connector-specific permission and capability matrix; scope/tenant isolation tests; revocation and deletion tests; source freshness and outage behavior; a user-visible access log; independent evidence for every claimed connector operation.

### P1 — Business and project working memory

- [ ] Create a compact, user-controlled profile for people/organizations, roles, active projects, services/products, preferences, writing style, recurring processes, and decision history when these are supported by authorized sources.
- [ ] Track temporal validity, source, confidence, last confirmed time, and the identity/client/project scope for every profile fact.
- [ ] Provide “why does Zamolxis believe this?” and “where did this come from?” inspection, plus correction and forget controls.
- [ ] Prevent memory from one client, user, workspace, or posture from leaking into another. Do not use shared memories or customer data to train or improve a model without separate, informed authorization.
- [ ] Reuse existing Phase 0/5 memory architecture; do not create a second business-memory store or weaken canonical identity, provenance, validity, deletion, or rollback requirements.

### P2 — Further delivery channels and recurring delegation

- [ ] Evaluate laptop/web, email, messaging, and Slack-style delivery only after Android MVP validation and user demand. Do not promise phone-call, WhatsApp, email, Slack, or web behavior until the specific integration and supported actions are implemented and tested.
- [ ] Add recurring delegated workflows only with clear schedule, scope, destinations, spending/action limits where relevant, expiry, notifications, cancellation, and a recovery path.
- [ ] Keep every channel attached to the same identity-scoped commitment store and authorization engine; do not create parallel or less-governed memory/action paths.
- [ ] If adding background operation, document battery/network behavior, consent, data retention, and user-visible pause controls. No covert recording, employee monitoring, emotion inference, or productivity scoring.

### P2 — Team and administrative controls, only after demand

- [ ] Validate whether target users need shared workspaces, roles, team handoffs, and admin controls before building them.
- [ ] If validated, provide per-person and per-client permissions, selected-source access, audit and export, member removal, access revocation, retention policy, and tenant-isolation evidence.
- [ ] Preserve the roadmap's rule that autonomy does not silently expand permissions or memory ownership. Biometric presence is not approval of a particular consequential action.

### Research and adoption decisions

- [x] Reviewed ReadyWhen public product, connector, template, security, Terms, and App Store descriptions as a competitive capability reference.
- [ ] Validate each proposed Zamolxis workflow with target users; do not infer product-market fit from ReadyWhen's category or testimonials.
- [ ] Verify current ReadyWhen connector behavior, channel availability, beta terms, data retention, subprocessors, and security evidence before recommending it for sensitive data or adopting it as an external dependency.
- [ ] Record explicit adopt/adapt/defer/reject decisions for any ReadyWhen-inspired capability and link each decision to implementation evidence and an existing phase gate.
- [ ] Keep ReadyWhen's cloud-connected operating model out of Zamolxis's default architecture. Adopt its user-facing commitment loop, concise prioritization, context-aware preparation, reusable workflows, and understandable controls while preserving local-first operation, user sovereignty, provenance, and explicit authorization.
- [ ] Do not claim feature parity, production readiness, independent security validation, or performance equivalence without reproducible evidence.

### Phase mapping and order

- **Phase 0 — Memory core:** commitment schema, provenance, temporal validity, correction, conflict handling, export, hard deletion, identity/client isolation.
- **Phase 1 — Local execution and runtime:** local-first capture/extraction/drafting, offline contract, model/resource evaluation, safe fallbacks.
- **Phase 2 — Android interface and device capabilities:** share-in, voice-note capture, task dashboard, user review and bounded native actions.
- **Phase 3 — Proactive behavior:** daily brief, at-risk/blocked detection, relevance, quiet hours, notification budgets and user correction.
- **Phase 4 — Bridges and providers:** only the small connector set justified by evidence; scoped OAuth or equivalent, provider routing, revocation, E2EE where applicable.
- **Phase 5 — Knowledge evolution:** reuse established user-confirmed commitment history for consolidation only after memory reliability is demonstrated; no autonomous promotion of uncertain claims.
- **Phase 6 — Security and governance:** per-action/per-connector capabilities, exact approval binding, prompt-injection defenses, revocation, audit, isolation, negative tests.
- **Phase 7 — Beta and evidence:** customer discovery, pilot, task-success and reliability report, privacy/security evaluation, kill criteria and go/pivot/stop decision.
- **Phase 8 and later — Cross-platform/team/federation:** defer until the core workflow passes and user research demonstrates demand.

The sequence above is additive and does not waive any existing roadmap gate, requirement, or release criterion.

## Product UX direction — Zero-setup by default (2026-12-06)

This is a product-level requirement for the Android experience and applies across Phases 1–3 and all related ReadyWhen-inspired work.

### Product principle

Zamolxis must be useful immediately after installation. Users must not need to configure models, providers, prompts, permissions, workflows, personas, or integrations before getting their first useful result. Customization is optional and discoverable progressively. The default path remains local-first and user-controlled.

Competitive references reviewed: https://readywhen.ai/how-it-works, https://www.usemotion.com/help, https://www.lindy.ai/product, and https://help.reclaim.ai/en/articles/6210740-features-in-reclaim-1-0. These products demonstrate useful patterns including proactive daily briefs, automatic replanning, inbox/open-loop triage, dry runs, routines, and adaptive focus scheduling. Treat vendor pages as product claims; do not copy cloud-first assumptions or infer independent validation.

### P0 — First-run flow and useful default

- [ ] Define a no-account, no-API-key first-run path with a working local-first default and no required visit to Settings.
- [ ] Resolve the current model-selection barrier. Provide a usable initial path through either a suitably small, licensed default model or a device-aware, one-action recommended model setup. Do not ask a new user to choose runtime, model family, quantization, threads, context length, or provider. If model acquisition is still in progress, provide useful deterministic/local functions and clear progress, cancellation, retry, and storage requirements.
- [ ] Detect device capability and storage, select the safest compatible defaults automatically, and keep model/backend controls under an optional Advanced area.
- [ ] Start with Assist posture, minimal permissions, local processing, microphone off unless explicitly invoked, and no connected external account. Request access only when a user invokes a feature that needs it, with a plain-language explanation.
- [ ] Provide a short first-use path that lets the user ask a question, share a document/message, or capture a deliberate voice note and see one useful result without connecting a provider or tuning preferences.
- [ ] Offer optional sample content or a guided example only when clearly labeled as synthetic/demo content; never mix example data with the user's real memory.

### P0 — Task-first home and navigation

- [ ] Design the default landing screen as Today/Brief, not an empty chat or settings surface. It must work with zero connected integrations and zero recorded commitments.
- [ ] Show the user's next useful step, open commitments, deadlines, waiting items, and items that can wait, with source, evidence, reason, confidence and a safe next action when available.
- [ ] When there is no information yet, show a clear empty state with immediate actions: ask, share/capture, or create a reminder. Do not show invented commitments.
- [ ] Reduce the primary navigation to the few jobs users perform regularly. Evaluate Today, Chat, Knowledge, and Workspace as primary destinations; make voice capture a prominent contextual action. Keep model management, diagnostics, provider configuration, research connectors, MCP, and advanced settings discoverable inside Workspace or Advanced.
- [ ] Preserve direct access to essential controls: stop voice, revoke a permission, inspect a source, correct/delete a memory, and review or cancel a pending action.
- [ ] Keep local/offline/model status visible but secondary. Do not make runtime diagnostics the primary experience for ordinary users.

### P0 — Progressive disclosure and safe customization

- [ ] Use sensible defaults for language, voice, response length, local model, privacy, notifications, and autonomy. Explain or offer customization when the user's task requires it or after the first useful result.
- [ ] Separate everyday controls from advanced configuration. Users who want to tune models, providers, prompts, personas, connectors, proactive behavior, and workflows can do so without making these choices mandatory.
- [ ] Do not run a long onboarding questionnaire. Learn optional preferences from user corrections and ask concise, contextual questions only when needed.
- [ ] Keep autonomy explicit: Assist is the default. Action approvals and scoped delegation remain understandable and action-specific even when the rest of the interface is simplified.
- [ ] Make offline, missing-model, denied-permission, unsupported-device, low-storage, and provider-unavailable states explain what still works and offer a next step rather than a dead end.

### P1 — Polished, accessible everyday interactions

- [ ] Use one consistent visual hierarchy for Today cards, source/evidence, suggested action, approval, status, and dismissal. Avoid presenting every capability as an equal-weight dashboard tile.
- [ ] Keep Chat, Voice, Knowledge, Models, Workspace, Research and Agent Bridge as coordinated parts of one product; prevent parallel memory, identity, or approval paths between screens.
- [ ] Support screen readers, large text, keyboard/switch access where applicable, contrast, touch targets, localization, and graceful narrow-screen layouts.
- [ ] Make voice a natural continuation of Chat: one clear microphone action, visible listening state, transcription/caption controls, interrupt/stop, and no hidden background listening.
- [ ] Ensure quick actions create real outcomes. A card or button must not imply a feature is operational when its backend is a stub or simulated behavior.

### Acceptance and usability evidence

- [ ] Test first-use with people who have not seen the product. They must complete one meaningful local task without opening Settings, selecting a model/backend, configuring a prompt, or entering an API key.
- [ ] Measure time to first useful result, first-task completion, setup abandonment, settings visits before first result, permission comprehension, model setup failures, empty-state success, and user confidence.
- [ ] Observe users completing these tasks: ask a local question; share and inspect a source; create/correct a commitment; review a daily brief; approve or reject a draft; stop voice; find and revoke a permission; delete a memory.
- [ ] Include low-storage, unsupported-model, offline, denied-permission, interrupted-download, and device-restart scenarios in usability and reliability testing.
- [ ] Set numerical UX targets after discovery and baseline testing. Do not mark the zero-setup requirement complete based on a designer walkthrough alone.

The zero-setup requirement does not authorize silent data collection, background recording, cloud routing, broad permissions, or automatic consequential actions. Keep the existing privacy, offline, provenance, permission, and release gates intact.

## Additional UX differentiation requirements — Ready-to-use by default

These requirements extend the zero-setup direction above. They are intended to make the everyday experience more useful and trustworthy than a collection of model, chat, and integration screens. They do not replace existing phase gates, privacy requirements, or security controls.

### P1 — Close the loop on user commitments

- [ ] Define a clear commitment lifecycle from capture to confirmation, active/waiting/blocked state, due date, completion, cancellation, or correction.
- [ ] Preserve the source and extraction evidence for every commitment. Distinguish user-confirmed facts from inferred suggestions and unresolved ambiguity.
- [ ] Let the user complete, defer, edit, dismiss, or correct an item in place. Carry the updated state through Today, Chat, Knowledge, reminders, and any enabled integration.
- [ ] Detect stale, changed, or conflicting commitments conservatively; show the supporting evidence and propose a next step instead of silently rewriting history.

### P1 — Make proactive help calm and explainable

- [ ] Rank Today items by user impact and timing, and show why an item is surfaced now, its source, and a useful next action.
- [ ] Provide simple item-level controls: act, remind later, snooze, dismiss, mark complete, and correct. Learn from explicit feedback without hiding or deleting source history.
- [ ] Provide quiet hours, notification frequency limits, and a way to pause proactive behavior. Keep the Today brief useful when notifications are disabled.
- [ ] Avoid fabricating urgency or commitments when evidence is weak; mark uncertainty and ask a short question only when it changes the recommended action.

### P1 — Make every consequential action reviewable

- [ ] Before an external or consequential action, preview the exact content, destination, scope, and expected effect in plain language.
- [ ] Bind approval to the specific action and payload being reviewed; require fresh approval if the payload or destination changes.
- [ ] Provide cancel/stop controls, an activity history, and undo or a clearly explained compensating action wherever technically possible.
- [ ] Keep read, draft, and execute permissions distinct. The default remains Assist; integrations and autonomous execution are opt-in and scoped.

### P1 — Treat voice, chat, sharing, and files as one task flow

- [ ] Allow users to start a task by typing, speaking, or sharing text/files into Zamolxis, then continue it in another supported input mode without losing context or provenance.
- [ ] Make listening, transcription, interruption, stop, and resume states obvious. Never use hidden background listening.
- [ ] Ensure a voice note, shared document, or chat turn can feed the same commitment, plan, and knowledge workflow when the user confirms the result.

### P1 — Personalize transparently

- [ ] Let users inspect, edit, correct, and delete remembered facts and preferences, and see which source supports them.
- [ ] Offer to remember a stable preference after a repeated correction; do not silently turn uncertain inferences into durable instructions.
- [ ] Make personalization optional and reversible, with no persona or setup questionnaire required before the first useful task.

### P2 — Keep device adaptation and integrations out of the user's way

- [ ] Automatically select a compatible local model and resource settings based on device capability, storage, and thermal/resource constraints; explain any required download or limitation in user language.
- [ ] Degrade gracefully when a model, network, permission, or connector is unavailable. State what remains available and let the user retry, cancel, or continue with supported local functions.
- [ ] Prioritize Android share-in and local documents before broad connector expansion. Add connectors only when research shows a high-value user workflow; make connection optional and explain data scope before authorization.
- [ ] If calendar or focus-aware planning is added, make it an opt-in enhancement. The core capture, commitment, and Today workflows must work without calendar access.

### Competitive validation and release evidence

- [ ] Validate the product hypotheses through comparative usability sessions: time to first useful result, first-task completion, discoverability, trust in recommendations, permission comprehension, and recovery from failure.
- [ ] Compare the complete first-use and common-task flows against ReadyWhen and relevant planning/agent products, not feature checklists alone. Record observed strengths, friction, and evidence; treat published vendor claims as claims until independently tested.
- [ ] Keep the core differentiator focused on immediate usefulness, local-first continuity, explainable recommendations, and reviewable actions. Do not add connector breadth or autonomous behavior solely to match a competitor.
- [ ] Set numerical success thresholds after baseline research. The zero-setup invariant remains: no settings, model/backend selection, API key, or integration is required before the first meaningful local task.

## Appendix S: Solus Benchmark and Borrowing Backlog

This section records the complete Solus-versus-Zalmoxis assessment performed against the public Solus repository and the checked-out Zalmoxis source. It is a planning section, not a claim that every item below is already implemented. Every item must be re-verified against the source before its status is changed.

### S.1 Scope and evidence rules

Reference repository:

- Solus: `https://github.com/ShounakPatra/Solus`
- Zalmoxis: this repository
- Detailed assessment record: `docs/decisions/SOLUS-ZALMOXIS-MATURITY-AUDIT.md`

Evidence labels for this comparison:

| Label | Meaning |
| --- | --- |
| `EXISTS` | The capability is present in Zalmoxis source and has a meaningful implementation. It may still need product hardening. |
| `PARTIAL` | The capability exists in fragments, contracts, tests, or one path, but is not yet a complete production workflow. |
| `MISSING` | No reliable implementation was found in the assessed Zalmoxis source. |
| `EXTERNAL` | The capability depends on an external service, device, model, connector, or environment and is not fully controlled by Zalmoxis. |
| `BORROW` | Solus has a more mature or clearer pattern that should be adapted. |
| `DO NOT COPY` | The idea is either unverified, duplicative, contrary to Zalmoxis's governance model, or not worth the maintenance cost. |
| `BUILT IN THIS ROADMAP` | The item has an explicit implementation task below. This does not mean it is complete. |

The comparison is about engineering maturity and reusable patterns. It is not a request to copy Solus's branding, visual shell, navigation, or UI. The UI remains a separate future workstream and is deliberately excluded from this borrowing phase.

### S.2 Executive comparison

| Area | Solus maturity observed | Zalmoxis status in the assessment | Decision |
| --- | --- | --- | --- |
| Product/runtime engineering | Strong local-AI product engineering, runtime lifecycle work, model handling, native support, and release-oriented documentation | Broad architecture with more ambitious governance, memory, agency, bridges, and security; several paths remain partial or externally blocked | `BORROW` Solus's operational discipline while preserving Zalmoxis's governance model |
| Model catalog and provisioning | Mature model discovery/import/preflight/verification patterns, pinned artifacts, memory estimates, fit scoring, and portable bundles | Catalog, pinned revisions, transfer validation, provisioning, and device qualification exist; fit explanation and portable artifact workflows need consolidation | `BORROW` the model-advisor and portable-bundle patterns |
| Runtime lifecycle | Stronger explicit runtime coordination, capacity handling, recovery, load diagnostics, and backend fallbacks | LiteRT/GGUF lifecycle, adaptive load policy, prompt budgets, and recovery exist; runtime paths need one coherent lifecycle contract | `BORROW` coordination and failure-state discipline |
| Tool calling | Solus has bounded tool-loop and cancellation patterns | Zalmoxis has native tools, an approval broker, an agnostic fallback router, tool limits, and prompt-injection controls; cross-runtime consistency needs completion | `BORROW` bounded loop/cancellation semantics; keep Zalmoxis approvals authoritative |
| Voice | Solus presents a clearer hands-free stack: VAD, Whisper-style recognition, sentence chunking, TTS pacing, barge-in, and live caption tracking | Zalmoxis has on-device speech input/output, duplex microphone routing, voice lifecycle, Kokoro, asset integrity, and policy tests | `BORROW` the concrete voice pipeline where it improves reliability; do not replace working native paths without device evidence |
| RAG and knowledge | Solus has a compact Rust RAG path and optional lightweight neural embeddings | Zalmoxis has governed local memory, FTS5/vector/graph retrieval, provenance, scope isolation, conflict quarantine, hard-delete evidence, knowledge workspaces, and ingestion | Preserve Zalmoxis governance; `BORROW` lightweight on-device embedding execution and workspace/original-store separation |
| Local API | Solus advertises a local API, but the assessed public material did not establish a stable endpoint/auth/version contract | Zalmoxis already has a secured headless HTTP API, loopback restrictions, bearer auth, bounded bodies, and memory/ingestion/federation endpoints | `DO NOT COPY` an unverified API contract; define and test Zalmoxis's own compatibility contract |
| Backup and portability | Solus documents portable model artifacts, atomic bundles, and per-artifact checksums; complete user-data restore parity was not established | Zalmoxis has encrypted settings and conversation exports with explicit restore scope; model bundles/manifests need consolidation | `BORROW` portable model bundle and manifest discipline |
| Settings and diagnostics | Solus has settings search, runtime telemetry, inference status, and model-focused diagnostics | Zalmoxis has many settings and diagnostics, but discoverability and consistency need audit; UI is deferred | `BORROW` the searchable settings index and compact telemetry contract later |
| Release/testing/docs | Solus has extensive runtime regression tests, release notes, implementation docs, and operational checklists | Zalmoxis has many tests, ledgers, QA/security docs, and release gates, but status claims must be reconciled with actual source | `BORROW` Solus's feature-to-test-to-release traceability |
| Native/runtime breadth | Solus supports multiple model formats and native components, including Rust/C++ paths | Zalmoxis supports LiteRT-LM and GGUF plus Android task runtimes; several integrations are external or device-dependent | `BORROW` only the formats that serve the Zalmoxis device/runtime strategy |

Zalmoxis strengths that must not be weakened while borrowing:

- Memory governance: scope isolation, provenance, confirmation, correction, conflict quarantine, historical state, hard deletion, and export boundaries.
- Agency governance: Assist/Act/Delegate tiers, action previews, approval binding, emergency stop, scoped delegation, expiry, and audit trails.
- Workflow breadth: commitments, research orchestration, knowledge ingestion, local skills, native device actions, MCP, bridge routing, provider health, and proactive/sentinel behavior.
- Security posture: local-first routing, sensitive-memory guards, prompt-injection defenses, taint/untrusted-content handling, secrets boundaries, egress controls, and release/security ledgers.
- Interoperability direction: local runtimes, self-hosted routes, MCP, bridges, headless server, and cross-device plans.

Solus areas judged more mature and therefore requiring focused borrowing:

- Model lifecycle and fit explanation.
- Artifact import, verification, resumable transfer, and portable model bundles.
- Explicit runtime capacity and context budgeting.
- Bounded tool loops and cancellation cleanup.
- Hands-free voice pipeline clarity and pacing.
- Compact neural RAG option and original/derived retrieval storage.
- Searchable settings and compact operational telemetry.
- Feature-to-test-to-release traceability and practical runtime regression coverage.

### S.3 Solus repository capability map

The following Solus areas were examined and must remain represented in the implementation backlog. The list is intentionally explicit so future sessions do not silently omit a subsystem.

#### Solus source map retained for future verification

The following paths/classes were called out during the assessment and are retained here as a verification map. Paths are relative to the Solus repository and must be checked again against the pinned Solus revision before implementation decisions are made.

| Solus area | Reference paths/classes | Zalmoxis roadmap destination |
| --- | --- | --- |
| Runtime/model lifecycle | `app/src/main/java/com/shounak/localmeshai/utils/ModelRuntimeCoordinator.kt`, `RuntimeContextCapacity.kt`, `PortableHistoryBudget.kt`, `ResponseFinalizer.kt` | S1/S2 runtime and context contracts |
| Model assessment/import | `ModelMemoryAssessment.kt`, `ModelImportPreflight.kt`, `ModelVerificationCache.kt`, `PortableModelBundle.kt`, `PortableModelImporter.kt`, `HuggingFaceModelResolver.kt`, `ModelDownloader.kt`, `DownloadResumeMetadata.kt`, `DownloadSpeedSmoother.kt`, `ModelSecurityPrecheck.kt`, `GgufHeaderProbe.kt` | S1 model fit, import, verification, transfer, and security |
| Tool execution | `ToolCallingLoop.kt`, `BoundedSkillTool.kt`, `SkillCancellation.kt`, runtime task-recovery policy | S2 bounded, cancellable, approval-preserving tool envelope |
| Voice input | `ai/voice/SileroVadDetector.kt`, `WhisperOnnxRecognizer.kt` | S3 VAD and offline recognition evaluation |
| Voice output | `ai/tts/TinyVocaManager.kt`, `SentenceSpeechChunker.kt`, `AudioPacedVoiceCaptionTracker.kt` | S3 TTS, chunking, caption pacing, and asset policy |
| RAG and storage | `rag/RagCoreLogic.kt`, `RagManager.kt`, `RagOriginalStore.kt`, `rag/workspace/PersistentWorkspaceManager.kt`, `memory/PersistentMemoryManager.kt`, `MemoryVectorIndex.kt` | S4 original/derived storage, retrieval, and optional embeddings |
| Local API | `services/LocalOpenAiHttpServer.kt`, `LocalOpenAiServerService.kt` | S5 versioned local API contract; verify endpoint behavior before borrowing |
| Sessions and portability | `data/ChatSessionRepository.kt`, `ChatDeletionJournal.kt`, `SessionCodec.kt`, `SessionSnapshotMerge.kt`, `features/WorkspaceBackup.kt`, `TemporaryChatFiles.kt`, `ConversationPrivacy.kt` | S5 session deletion, export, restore, and privacy boundaries |
| Settings/telemetry | `ui/screens/SettingsSearchIndex.kt`, `SettingsScreen.kt`, `ui/components/InferenceTelemetryBar.kt` | S5 searchable settings and privacy-safe diagnostics; UI remains deferred |
| UI references intentionally deferred | `InteractiveEmptyLaunchpad.kt`, `LiveAuroraBackground.kt`, `QuickSuggestionPills.kt`, and the remaining `ui/screens`/`ui/components` shell | Separate future UI assessment; no borrowing in S0–S5 |

Additional Solus capabilities recorded for evaluation:

- The repository is organized around Android UI screens/components/viewmodels; AI runtime, voice, TTS, image, model, data, feature, memory, RAG, security, service, and utility packages; native C++/Rust components; documentation; and tooling. The borrowing plan therefore covers both product behavior and the operational support around it, not just individual Kotlin classes.
- Additional model-advisor references include `models/StarterModelRecommender.kt`, `advisor/ModelFit.kt`, `advisor/ModelFitScorer.kt`, and `advisor/HfModelRecommender.kt`. These are the source patterns behind fit levels, speed/quality/use-case scoring, and selecting the largest compatible model rather than merely the first catalog item.
- Multiple model/runtime formats were identified: GGUF, LiteRT-LM, MediaPipe `.task`, ONNX, SafeTensors/Candle, and TFLite. Zalmoxis must adopt only formats that have a real runtime, licensing path, device qualification, tests, and deployment value.
- Solus includes native C++ and Rust components. Zalmoxis must not add native breadth solely for parity; each native dependency requires ABI, licensing, size, crash, and maintenance evidence.
- Solus includes inline image-generation capability. This is not automatically part of the Zalmoxis chat contract; it requires a separate memory, storage, safety, and device-budget decision.
- Solus's local API material references `/v1/chat/completions`, SSE streaming, `/v1/models`, and `/v1/embeddings`; the assessment did not establish a sufficiently authoritative, stable public contract for direct compatibility copying. These endpoints are therefore a compatibility target to validate, not an accepted upstream specification.
- Solus's voice stack is more clearly productized around hands-free operation; Zalmoxis's existing voice stack is broader in policy and integration scope but must be tested end to end on real devices.
- Solus's lightweight neural RAG option is attractive for speed and retrieval quality, but Zalmoxis's scope/provenance/deletion guarantees take precedence over a simpler index.
- Solus's model catalog, runtime, voice, RAG, API, backup, diagnostics, native, documentation, and release patterns are all represented in this section even where the decision is explicitly `DO NOT COPY`.

#### Zalmoxis implementation map retained for future reconciliation

These are the Zalmoxis components used in the original comparison. Their presence does not mean the surrounding product workflow is complete; each must be checked against tests and deployment evidence.

| Zalmoxis area | Current components identified | Assessment status |
| --- | --- | --- |
| Device/model admission | `DeviceQualification.kt`, `AdaptiveModelLoadPolicy.kt`, `ModelCatalog.kt`, `LocalModelCatalog.kt`, `ModelProvisioningManager.kt`, `ModelTransferEngine.kt` | `EXISTS`, but fit/advisor/import consolidation remains open |
| Runtime/session | `LocalInferenceSession.kt`, `NativeGguf.kt`, `LiteRtTaskRecoveryPolicy`, `LocalInferenceRuntimeFactory` | `EXISTS`, but one lifecycle owner and full failure-state contract remain open |
| Routing | `runtime/UnifiedInferenceOrchestrator.kt`, provider health registry, self-hosted/MCP/cloud routing | `EXISTS`, with external/provider/device paths requiring qualification |
| Prompt budget | `ConversationPromptBudget.kt`, LiteRT context budget, history projection | `EXISTS`, but one shared budget across every path remains open |
| Native tools | `ZalmoxisModelTools.kt`, LiteRT tool sets, `AgentReasoningLoop.kt`, `ModelToolApprovalBroker` | `EXISTS`, but common tool envelope and cleanup remain open |
| Fallback tools | `ModelAgnosticToolRouter.kt`, deterministic skills, `ThreeTierExecutionEngine.kt`, `DeterministicWorkflows.kt` | `EXISTS`, but native/fallback parity and ephemeral-session cleanup remain open |
| Memory and knowledge | `LocalMemoryCore.kt`, `MemoryVectorAndContract.kt`, `KnowledgeWorkspace.kt`, `ReachKnowledgeIndex.kt`, `ReachEvidence.kt`, `StructuredKnowledgeIngestionCoordinator.kt`, `KnowledgeEvolution*` | `EXISTS`, with optional neural embeddings and unified retrieval explanation remaining open |
| Voice | `VoiceSessionLifecycleController.kt`, `DuplexMicrophone.kt`, `OnDeviceSpeechInput.kt`, `OfflineSpeechOutput.kt`, `VoicePhraseBuffer.kt`, `Kokoro*`, `VoiceAssetIntegrity.kt`, `LiveVoiceService.kt` | `EXISTS`, with end-to-end state-machine/device qualification remaining open |
| Local interoperability | `LocalMcpServerService.kt`, MCP bridge/server, bridge routing and handoff components | `EXISTS`, with a versioned local inference API contract remaining open |
| Backup/portability | `SettingsBackup.kt`, `ConversationHistoryBackup.kt`, memory portability tests, workspace operations | `EXISTS`, with a unified model-artifact manifest and restore dry-run remaining open |
| Security/governance | scope policies, approval broker, prompt-injection defenses, egress guards, audit ledgers, emergency stop | `EXISTS`, must remain authoritative for all borrowed capabilities |
| Release/QA | Android build workflows, bridge checks/deploy workflows, roadmap/gap/execution ledgers, SBOM/security workflows, device acceptance documents | `EXISTS`, but status reconciliation and clean release qualification remain open |

The assessed Zalmoxis architecture is broader than Solus in memory governance, proactive agency, approval/scoping, security, bridges, and cross-device direction. The borrowing workstream must improve operational maturity without replacing those differentiators with simpler but weaker behavior.

#### Runtime, model, and device management

Solus patterns observed or identified for reuse:

- `ModelRuntimeCoordinator`: one owner for model/runtime lifecycle rather than scattered load/unload decisions.
- `ModelMemoryAssessment`: conservative resident-memory estimates, available-RAM checks, reclaimable-memory estimation, context-aware overhead, and clear “estimate, not guarantee” language.
- `ModelFit`, `ModelFitScorer`, and model advisor behavior: rank models as ideal, works, tight, does-not-fit, or unknown; explain the reasons; combine fit, speed, quality, and use-case suitability.
- `ModelImportPreflight`: inspect an import before copying or initializing it.
- `ModelVerificationCache`: avoid repeated expensive verification while invalidating safely when an artifact changes.
- `PortableModelBundle` and `PortableModelImporter`: treat multi-file models as atomic bundles with a manifest, file roles, sizes, checksums, format, capabilities, and rollback-safe import.
- `HuggingFaceModelResolver`: resolve pinned repositories/revisions/files rather than trusting mutable “latest” URLs.
- `ModelDownloader`, `DownloadResumeMetadata`, and `DownloadSpeedSmoother`: resumable transfers with durable metadata, correct range handling, stable progress, and recovery after process death.
- `ModelSecurityPrecheck`: reject unsupported or suspicious artifacts before native loading.
- `GgufHeaderProbe`: inspect GGUF metadata before committing memory or presenting a model as compatible.
- Model catalog grouping by task, format, modality, language, accelerator, tool-calling support, and minimum resources.
- Starter-model recommendation that chooses a usable default rather than presenting a catalog as a setup task.

Zalmoxis assessment:

- `EXISTS`: pinned catalog entries, model capabilities, transfer integrity checks, provisioning receipts, LiteRT/GGUF factories, adaptive load policy, device qualification, and load-failure fallback messaging.
- `PARTIAL`: one unified runtime coordinator, richer fit scoring, import preflight, verification cache, multi-file portable bundles, header inspection, starter recommendation, and durable download-state UX.
- `EXTERNAL`: actual hardware memory, thermal behavior, GPU delegate stability, and model-native support remain device/runtime dependent.

Borrowing decision:

- `BORROW`: consolidate these into a backend model lifecycle contract and a model advisor API.
- `BORROW`: make every model load produce a typed fit report before native initialization.
- `BORROW`: make artifact import atomic and portable, with a manifest and per-file receipt.
- `DO NOT COPY`: Solus-specific model names, catalog ordering, or UI language. Zalmoxis must retain the Google AI Edge Gallery compatibility rules and its own model policy.

#### Prompt budgeting, tool calling, and response finalization

Solus patterns to preserve in the backlog:

- Runtime context-capacity calculation that accounts for system instructions, tool schemas, history, retrieved context, current request, and output reserve.
- Portable history budgeting for runtimes that do not expose the same tokenizer or context APIs.
- A response finalizer that turns partial/native failures into one coherent result and never duplicates already-emitted text.
- A bounded tool-calling loop with an explicit maximum number of calls, per-call timeout/cancellation, maximum argument size, maximum result size, and a final-answer phase.
- Tool result provenance and untrusted-content labeling so retrieved text cannot become an instruction.
- Explicit cancellation propagation and cleanup of per-turn resources.
- One recovery policy for stale conversation state, context overflow, native errors, and a fresh-conversation retry.

Zalmoxis assessment:

- `EXISTS`: UTF-8 prompt budgeting, native LiteRT tool calling, approval-bound tools, prompt-injection defenses, model-agnostic fallback tool routing, bounded research results, and one-shot LiteRT fresh-conversation recovery.
- `PARTIAL`: consistent limits across every tool/runtime, response finalization shared by native and fallback paths, durable cancellation telemetry, and cleanup of ephemeral fallback conversations.
- `BUILT IN THIS ROADMAP`: complete the common tool execution envelope and runtime-independent response finalizer.

Borrowing decision:

- `BORROW`: Solus's explicit bounded loop and cancellation semantics.
- `BORROW`: centralize all output limits rather than letting tools choose unrelated caps.
- `DO NOT COPY`: any tool execution path that bypasses Zalmoxis's approval broker, emergency stop, scope checks, or audit trail.

#### Voice input, output, and hands-free operation

Solus voice components/patterns to evaluate:

- Silero-style voice activity detection rather than treating every microphone buffer as speech.
- Whisper ONNX or equivalent offline recognition with explicit model/locale selection.
- Voice-session lifecycle that coordinates microphone, audio focus, inference, TTS, interruption, cancellation, and cleanup.
- Sentence-aware speech chunking so TTS begins before the entire response completes without speaking fragments awkwardly.
- Audio-paced caption tracking so spoken text and visible text remain synchronized.
- Barge-in: user speech interrupts TTS and returns control to the active turn.
- Tiny/local TTS asset management with integrity checks, language/voice metadata, and safe fallback.
- Clear distinction between push-to-talk, active listening, and unsupported/background-listening states.

Zalmoxis assessment:

- `EXISTS`: voice lifecycle controller, duplex microphone, on-device speech input, offline speech output, phrase buffering, Kokoro voice paths, voice asset integrity, live voice service, barge-in policy, and voice QA tests.
- `PARTIAL`: one consistent end-to-end voice state machine across normal chat, live voice, TTS playback, interruption, device rotation, process death, and model-unavailable states.
- `EXTERNAL`: Android audio focus, device microphones, OEM audio routing, speech assets, and model/runtime performance.

Borrowing decision:

- `BORROW`: VAD, sentence chunking, paced captions, and explicit voice lifecycle invariants where they improve the existing implementation.
- `BORROW`: voice asset metadata/integrity and a deterministic fallback voice policy.
- `DO NOT COPY`: hidden always-on listening or a voice path that bypasses the existing permission and stop controls.
- UI changes remain deferred; this phase only defines backend/state-machine work.

#### RAG, knowledge, and memory

Solus patterns to evaluate:

- Rust-backed local RAG core with a small, inspectable persistence boundary.
- Optional `bge-small-en-v1.5`-class int8 ONNX neural embeddings for devices where neural retrieval is affordable.
- Separation between original imported content and derived chunks/indexes so re-indexing does not destroy source material.
- Persistent workspace management for user-selected folders/documents.
- Explicit retrieval status and source provenance.
- Bounded extraction and indexing budgets to protect the device from large or hostile documents.

Zalmoxis assessment:

- `EXISTS`: local memory core, FTS5 search, vector indexes/contracts, recursive/graph retrieval, knowledge workspace, evidence/provenance, scope policy, conflict quarantine, hard-delete certificates, structured ingestion, memory evolution, and research workspace controls.
- `PARTIAL`: lightweight neural embeddings, one unified RAG abstraction across memory and imported knowledge, source-original/derived-index lifecycle, re-indexing resumability, and a compact retrieval explanation contract.
- `EXTERNAL`: embedding model availability and native acceleration.

Borrowing decision:

- `BORROW`: neural embedding option behind a device qualification gate, with FTS5/lexical fallback always available.
- `BORROW`: original-store/index separation and resumable indexing concepts.
- `DO NOT COPY`: a flat RAG layer that bypasses memory scopes, provenance, conflict handling, hard deletion, or user correction.

#### Local API, interoperability, and headless operation

Solus claims a local API, but the assessment did not establish a sufficiently authoritative public endpoint/version/auth contract to copy directly.

Zalmoxis assessment:

- `EXISTS`: loopback/headless server, bearer authentication, bounded bodies, request-rate controls, DNS/rebinding protections, memory read/store/delete, document ingestion, federation, MCP server, and bridge contracts.
- `PARTIAL`: one stable, versioned compatibility contract for local inference, model discovery, embeddings, streaming chat, errors, health, and capability negotiation.
- `BUILT IN THIS ROADMAP`: define Zalmoxis's own local API contract and test it independently of any UI.

Borrowing decision:

- `BORROW`: Solus's product-level simplicity—one local endpoint with a clear operational story—if it can be achieved without weakening security.
- `DO NOT COPY`: undocumented or unverified Solus endpoint behavior.
- `DO NOT COPY`: binding to LAN/public interfaces by default. Zalmoxis remains loopback-only unless an explicit, audited remote mode is later designed.

#### Backup, portability, and model artifacts

Solus patterns to evaluate:

- Portable model bundles containing a manifest and all required artifacts.
- Per-file checksums and artifact roles.
- Atomic import: stage, verify, commit, and remove incomplete state on failure.
- Recovery after interrupted downloads or partially copied bundles.
- Clear separation between model portability, conversation history, attachments, settings, and memory exports.
- Explicit backup/restore scope and compatibility versioning.

Zalmoxis assessment:

- `EXISTS`: encrypted AES-GCM settings backup, encrypted conversation-history backup, schema validation, bounded archives, explicit restore scope, and hard-delete evidence.
- `PARTIAL`: one portable model bundle/manifest, attachment handling across exports, cross-version migrations, restore dry-run, checksum receipts visible to diagnostics, and rollback after failed import.

Borrowing decision:

- `BORROW`: Solus artifact-manifest discipline for model files.
- `BORROW`: atomic staging and verification before any runtime can see the model.
- `DO NOT COPY`: combining sensitive memory, credentials, provider keys, permissions, and model binaries into one opaque archive. Zalmoxis keeps these scopes separate.

#### Settings, diagnostics, and operational visibility

Solus patterns to evaluate:

- Searchable settings index rather than requiring users to navigate a deep hierarchy.
- Runtime/inference telemetry that explains model, backend, first-token latency, throughput, memory, and thermal state.
- Model import/load diagnostics that distinguish incompatible, missing, corrupted, too-large, thermally blocked, and transient failures.
- Empty-state launchpad and quick suggestions that lead to a real first task.
- Operational logs that are useful for debugging without exposing private prompt content.

Zalmoxis assessment:

- `EXISTS`: device qualification, adaptive load diagnostics, provider health, audit logs, model transfer state, voice diagnostics, settings surfaces, and extensive QA ledgers.
- `PARTIAL`: one normalized diagnostics schema, searchable settings, privacy-safe export, correlation IDs across chat/tool/runtime/server, and one first-run repair path.
- `DEFERRED`: UI presentation and navigation changes. This roadmap section records the backend contracts only.

Borrowing decision:

- `BORROW`: settings search index and compact telemetry vocabulary.
- `BORROW`: error taxonomy with actionable next steps.
- `DO NOT COPY`: exposing raw native logs or internal state as the primary user experience.

#### Release engineering, testing, and documentation

Solus patterns to evaluate:

- Runtime regression suites for model load, context overflow, tool calls, cancellation, voice, RAG, and failure recovery.
- Release notes and implementation documentation tied to concrete behavior.
- Model/artifact verification before release.
- Operational checklists for importing, updating, recovering, and diagnosing a model.
- Tests for real boundary conditions rather than only happy-path data classes.

Zalmoxis assessment:

- `EXISTS`: Android unit/instrumentation tests, Python server/memory tests, bridge tests, security tests, QA documents, release ledgers, SBOM/security workflows, and device acceptance plans.
- `PARTIAL`: authoritative status reconciliation, complete target-device execution, Android build reproducibility in a clean environment, end-to-end release qualification, and one source-of-truth feature ledger.

Borrowing decision:

- `BORROW`: Solus's feature-to-test-to-release traceability.
- `BORROW`: require every maturity claim to link to source, test, and deployment evidence.
- `BUILT IN THIS ROADMAP`: maintain a Solus borrowing ledger and close every row before moving to the next batch.

### S.4 Consolidated borrowing backlog

The following is the implementation list. It is intentionally ordered by dependency rather than by visual prominence.

#### Batch S0 — Reconcile the baseline before implementation

- [x] Re-read the current Zalmoxis source and update the status of every row in this section. See [`docs/progress/SOLUS-BORROWING-LEDGER.md`](docs/progress/SOLUS-BORROWING-LEDGER.md).
- [x] Record the exact Solus revision and the exact Zalmoxis revision used for each comparison.
- [x] Remove contradictory “done,” “release-ready,” or “production-ready” claims from roadmap, project state, ledgers, and QA documents. Recorded ledger statuses are explicitly separated from release readiness; the evidence gate remains failing.
- [x] For every borrowed item, record: source file/pattern, Zalmoxis destination, current status, acceptance test, deployment dependency, and explicit reason to reject if not borrowed.
- [x] Keep UI borrowing separate. No Solus UI copy is considered part of S0–S5.

#### Batch S1 — Unify model and runtime lifecycle

- [ ] Create one runtime lifecycle contract covering `Idle`, `Preparing`, `Loading`, `Ready`, `Streaming`, `Recovering`, `Releasing`, `Failed`, and `Unavailable`.
- [ ] Make exactly one owner responsible for native runtime creation, model identity, backend selection, concurrent-load exclusion, and release.
- [x] Add a typed preflight report containing artifact identity, format, capabilities, minimum RAM, estimated resident memory, available RAM, thermal state, battery/power state, selected backend, context budget, and rejection reasons.
- [x] Add fit levels (`Ideal`, `Works`, `Tight`, `Does not fit`, `Unknown`) and explainable reasons without presenting estimates as guarantees.
- [x] Add post-initialization failure recovery: GPU/Vulkan to CPU only before output, once per turn, with duplicate-output prevention and a recorded reason. Device acceptance remains open.
- [ ] Add durable model verification cache keyed by path, size, modification time, pinned revision, and digest.
- [x] Add import preflight and atomic model bundle import with manifest, artifact roles, sizes, digests, capabilities, and cleanup on failure. Device/process-death acceptance remains open.
- [ ] Add GGUF/header inspection where the format supports it.
- [x] Add a starter-model recommendation that chooses a compatible default without forcing a model-selection workflow on first use.
- [ ] Acceptance: unit tests for every state transition and rejection reason; device tests for GPU success, GPU runtime failure, CPU recovery, low memory, thermal throttling, process death during load, interrupted import, and corrupted artifact.

#### Batch S2 — Complete bounded prompting and tool execution

- [ ] Define one context-budget calculation shared by native LiteRT, GGUF, fallback tool loops, local API, research, memory, and voice transcripts.
- [ ] Reserve output tokens before adding history, tools, retrieved passages, attachments, or current request.
- [ ] Define one tool envelope with max calls, max argument bytes, max result bytes, per-call timeout, cancellation, correlation ID, approval binding, untrusted-content marker, and audit result.
- [ ] Make native tool calling and model-agnostic tool calling use the same allowlist, approvals, emergency stop, scope checks, and result format.
- [ ] Ensure tool results cannot silently become system instructions.
- [ ] Add response finalization that never emits a second answer after partial output and never retries a consequential tool call without a new authorization decision.
- [ ] Add cleanup for ephemeral fallback conversations and per-turn resources.
- [ ] Acceptance: tests for context overflow, malformed calls, multiple calls, surrounding prose, tool cancellation, approval changes, stale sessions, partial output, malicious tool results, and model recovery.

#### Batch S3 — Make voice production-grade without changing the UI

- [ ] Map the existing voice implementation to an explicit state machine: idle, requesting permission, listening, transcribing, thinking, speaking, interrupted, stopping, failed, and unavailable.
- [ ] Add or validate VAD boundaries and false-positive/false-negative behavior on representative device audio.
- [ ] Add sentence-aware TTS chunking and cancellation-safe playback.
- [ ] Add barge-in that stops TTS, preserves the active transcript, and starts the next turn exactly once.
- [ ] Add caption pacing metadata and privacy-safe voice telemetry.
- [ ] Validate voice asset integrity, locale selection, missing-asset fallback, low-memory behavior, and process restart recovery.
- [ ] Acceptance: device tests for permission denial, Bluetooth route changes, interruption, screen lock/unlock, rotation, low battery, TTS failure, STT failure, model failure, and repeated start/stop.

#### Batch S4 — Improve governed RAG and knowledge retrieval

- [ ] Introduce optional lightweight neural embeddings behind device qualification, while retaining FTS5/lexical retrieval as a complete offline fallback.
- [ ] Separate immutable original imports from derived chunks, embeddings, indexes, summaries, and graph edges.
- [ ] Make indexing resumable and idempotent after process death or storage exhaustion.
- [ ] Expose retrieval explanation metadata: source, passage, retrieval method, scope, timestamp, confidence, and conflict status.
- [ ] Preserve memory scope, provenance, correction, quarantine, and hard-delete semantics in every retrieval path.
- [ ] Add bounded extraction budgets for hostile or unusually large documents.
- [ ] Acceptance: tests for lexical fallback, embedding failure, index rebuild, duplicate ingestion, source deletion, scope leakage, conflicting facts, and retrieval provenance.

#### Batch S5 — Finish interoperability, backup, diagnostics, and release evidence

- [ ] Define a versioned local API contract for health, capabilities, models, streaming chat, embeddings, errors, authentication, rate limits, and shutdown.
- [ ] Keep loopback-only binding as the default and test DNS-rebinding, origin, bearer, body-size, rate-limit, and emergency-stop behavior.
- [ ] Add model artifact manifests and atomic import/export without merging credentials or private memory into model bundles.
- [ ] Add restore dry-run, compatibility checks, migration versioning, checksum receipts, and rollback for failed restore/import.
- [ ] Add searchable settings metadata and a privacy-safe diagnostic export.
- [ ] Normalize correlation IDs across chat, tools, memory, voice, model runtime, local API, and bridge requests.
- [ ] Reconcile the roadmap ledger, project state, QA reports, release workflows, and README against actual source and test results.
- [ ] Add a clean-environment Android build and deployment qualification gate.
- [ ] Acceptance: release candidate installs cleanly, loads a pinned model, performs a local chat turn, runs a bounded tool, retrieves governed memory, exports/restores permitted data, stops voice, survives runtime failure, and produces diagnostics without leaking prompt contents.

### S.5 Explicit non-borrow list

The following items were considered and intentionally rejected or deferred:

- [ ] Do not copy Solus's UI, navigation, visual language, empty-state layout, or branding in this backend borrowing phase. UI will be assessed separately.
- [ ] Do not copy an API contract that is only advertised but not verified in authoritative source and tests.
- [ ] Do not replace Zalmoxis's governed memory model with a flat document/vector store.
- [ ] Do not bypass Zalmoxis's approval broker, scope isolation, emergency stop, provenance, hard-delete, or audit requirements for model convenience.
- [ ] Do not make neural embeddings mandatory; devices must retain a complete lexical/offline path.
- [ ] Do not add broad connector breadth, cloud routing, or always-on voice merely to match a competitor.
- [ ] Do not merge credentials, permissions, private memory, conversations, and model binaries into one opaque backup archive.
- [ ] Do not treat static RAM estimates, model catalog claims, or successful initialization as a guarantee of sustained runtime stability.
- [ ] Do not mark an item `BUILT` until its source integration, tests, failure behavior, and deployment evidence are all present.

### S.6 Definition of done for the Solus borrowing workstream

The Solus workstream is complete only when:

1. Every row in the capability map has a final status: retained, borrowed, rejected, or deferred, with a reason.
2. Every borrowed item has a real destination in source, not only a type or documentation stub.
3. Every new runtime/API/memory behavior has unit tests and at least one integration or device test where hardware is required.
4. Android, server, memory, and bridge tests pass in a clean environment.
5. The app can be built, installed, and exercised through the release candidate workflow.
6. The roadmap, project-state file, gap map, execution ledger, and release checklist agree with the source.
7. UI work remains a separate, explicitly approved workstream.

Until all seven conditions are true, this section remains open and must not be described as fully implemented or deployment-ready.

