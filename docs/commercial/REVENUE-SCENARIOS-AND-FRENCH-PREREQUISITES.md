# Revenue Scenarios, Unit Economics & French Business Prerequisites

**Document Date:** 2026-12-09  
**Validation Status:** **UNVALIDATED PRICING & CONVERSION HYPOTHESES** (`strategic.007`–`011` at `0%` in [ROADMAP.md](../../ROADMAP.md#L2133-L2137))  
**Scope:** Editable financial sensitivity modeling and factual French administrative/tax verification checklist (strictly general regulatory reference; zero personal circumstances, registrations, or commercial commitments implied or made).

---

## 1. Explicit Epistemic Warning on Commercial Hypotheses

As of **2026-12-09**:
- **Willingness-to-pay (WTP), install-to-paid conversion rate, churn rate, and refund rate for Zalmoxis are UNKNOWN.** Zero customer discovery interviews and zero live monetization tests have been completed.
- Earlier planning notes ([CUSTOMER-DISCOVERY-AND-PRICING.md](./CUSTOMER-DISCOVERY-AND-PRICING.md) proposing `$19/mo` and [ROADMAP.md](../../ROADMAP.md#L201-L207) proposing `$10–15/mo`) predated market comparison against free local LLM apps (PocketPal AI, Google AI Edge Gallery) and one-time Android utilities (Layla `$19.99`, Tasker `$3.50`, MacroDroid `~$7`).
- Because on-device inference incurs **zero variable LLM API COGS for the developer**, charging a recurring monthly subscription solely for offline local execution creates avoidable subscription friction. The working hypotheses to test are therefore:

| Tier Hypothesis | Proposed Retail Price (EU Incl. VAT) | Scope Hypothesis | Cost / Margin Rationale | Validation Gate |
| :--- | :--- | :--- | :--- | :--- |
| **Free** | **EUR 0** | Full local-first core: `Today` commitments & focus blocks, local SQLite/FTS5/graph memory, provenance inspection, cryptographic deletion certificates, Instant Skills, on-device LiteRT-LM/GGUF chat & document ingestion, offline voice, JSON export | Zero inference COGS; establishes trust and zero-account trial (`ZeroAccountTrialPolicy`) | Must deliver complete MVP value without paywalling basic privacy or memory deletion |
| **Pro (One-Time Unlock Hypothesis)** | **EUR 19.99** one-time (Google Play IAP / entitlement) | Power-user local capabilities: multi-vault/client workspace partitions, automated background Knowledge evolution (`Dream Cycle` / FSRS), expanded batch ingestion formats, custom local workflow templates, encrypted `.zalmoxis` migration packs | Zero ongoing server COGS; aligns with one-time Layla / Android power-tool buyer expectations | Unvalidated; test in discovery interviews & Play Billing closed/open beta |
| **Connect (Optional Relay Subscription — ONLY When Justified)** | **EUR 4.99 / month** (only if launched) | Managed Cloudflare Workers / OAuth 2.1 / D1 E2EE multi-device sync & external AI agent bridge (for users who do not wish to self-host `bridge/`) | Covers recurring Cloudflare Workers/D1/Access infrastructure, monitoring, GDPR compliance, and support | **Do not launch** until (a) D1 E2EE is implemented & audited, (b) `bridge/` passes live multi-provider soak tests, and (c) real users request managed relay over self-hosting |

---

## 2. Editable Unit-Economics & Financial Sensitivity Model

### 2.1 Model Assumptions & Formulas (Editable Inputs)

Every number below is an arithmetic illustration using explicit assumptions—**not a forecast**:

| Parameter | Baseline Input | Sensitivity / Notes |
| :--- | :--- | :--- |
| **Pro Retail Price (TTC / Incl. VAT)** | `EUR 19.99` | Consumer price displayed in EU/France (incl. 20% French/EU standard VAT) |
| **Effective Ex-VAT Net (`HT`)** | `EUR 16.66` | `= 19.99 / 1.20` (for EEA B2C Play sales where Google acts as Merchant of Record / deemed supplier and remits local VAT; non-EU or lower-VAT countries slightly alter average ex-VAT price) |
| **Google Play Service Fee** | **15%** (Tier 1) vs **30%** (Standard) | **15%** applies to the first `$1M USD` annual developer earnings after enrolling in Play Console's 15% Account Group tier; **30%** shown as conservative sensitivity upper bound |
| **Refunds & Chargebacks** | **2%** (low) vs **5%** (high) | Accounts for EU 14-day statutory withdrawal & compatibility refunds (higher if hardware RAM mismatch causes poor UX) |
| **Net Payout per Pro Sale (After VAT, Play Fee & Refunds)** | **15% fee, 2% refund:** `EUR 13.88`<br>**15% fee, 5% refund:** `EUR 13.45`<br>**30% fee, 5% refund:** `EUR 11.08` | Formula: `ExVAT * (1 - PlayFee) * (1 - RefundRate)`<br>e.g. `16.66 * 0.85 * 0.98 = 13.88` (note: exact Play invoice mechanics vary slightly depending on whether Play applies fee on gross vs ex-VAT and whether fee rate is 10%/15%/30% under EEA DMA rules—verify Play Payout Report) |
| **URSSAF Micro-Entrepreneur Social Charges (2026)** | **25.6%** of gross cash receipts (`CA encaissé`) | 2026 general rate for *autres prestations de services* (BIC/BNC) reported on `autoentrepreneur.urssaf.fr` (excludes optional ACRE Year-1 25% reduction if eligible, and excludes optional `versement libératoire` 2.2% IR or progressive income tax after statutory abattement) |
| **Fixed / Semi-Variable Operating Overhead (Annualized)** | Play Console `$25` one-time (~`EUR 23`);<br>Domain + static privacy/docs hosting `~EUR 15–50/yr`;<br>Cloudflare Workers Paid (only if Connect exceeds free tier) `$5/mo` (`~EUR 55/yr`) + D1/KV usage;<br>CFE (`Cotisation Foncière des Entreprises`) after Year 1 exemption (`EUR 0` Year 1; variable `EUR 230–600+/yr` thereafter depending on French commune & CA > `5,000 EUR` exemption threshold) | **Important:** Keep fixed cash burn near zero until conversion is proven |

### 2.2 Pro One-Time (`EUR 19.99`) Sensitivity Table (Annual Cohort Illustration)

| Cumulative Downloads | Paid Conversion Rate | Gross Paid Purchases | Gross Consumer Spend (`TTC`, EUR) | Net Ex-VAT Base (`HT`, EUR) | Play Payout @ 15% Fee & 2% Refund (`EUR`) | Play Payout @ 15% Fee & 5% Refund (`EUR`) | Play Payout @ 30% Fee & 5% Refund (`EUR`) | Est. URSSAF @ 25.6% on Payout (`15%/2%` case, EUR) | Pre-Income-Tax Net Cash (`15%/2%` case, before CFE/infra, EUR) |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| **1,000** | 1% | 10 | 200 | 167 | 139 | 135 | 111 | 36 | **103** |
| **1,000** | 2% | 20 | 400 | 333 | 278 | 269 | 222 | 71 | **207** |
| **1,000** | 5% | 50 | 1,000 | 833 | 694 | 673 | 554 | 178 | **516** |
| **1,000** | 8% | 80 | 1,599 | 1,333 | 1,110 | 1,076 | 886 | 284 | **826** |
| **5,000** | 1% | 50 | 1,000 | 833 | 694 | 673 | 554 | 178 | **516** |
| **5,000** | 2% | 100 | 1,999 | 1,666 | 1,388 | 1,345 | 1,108 | 355 | **1,033** |
| **5,000** | 5% | 250 | 4,998 | 4,165 | 3,469 | 3,363 | 2,770 | 888 | **2,581** |
| **5,000** | 8% | 400 | 7,996 | 6,663 | 5,551 | 5,381 | 4,431 | 1,421 | **4,130** |
| **25,000** | 1% | 250 | 4,998 | 4,165 | 3,469 | 3,363 | 2,770 | 888 | **2,581** |
| **25,000** | 2% | 500 | 9,995 | 8,329 | 6,938 | 6,726 | 5,539 | 1,776 | **5,162** |
| **25,000** | 5% | 1,250 | 24,988 | 20,823 | 17,346 | 16,815 | 13,848 | 4,441 | **12,905** |
| **25,000** | 8% | 2,000 | 39,980 | 33,317 | 27,753 | 26,904 | 22,156 | 7,105 | **20,648** |
| **100,000** | 1% | 1,000 | 19,990 | 16,658 | 13,877 | 13,452 | 11,078 | 3,553 | **10,324** |
| **100,000** | 2% | 2,000 | 39,980 | 33,317 | 27,753 | 26,904 | 22,156 | 7,105 | **20,648** |
| **100,000** | 5% | 5,000 | 99,950 | 83,292 | 69,383 | 67,259 | 55,390 | 17,762 | **51,621** |
| **100,000** | 8% | 8,000 | 159,920 | 133,267 | 111,012 | 107,614 | 88,624 | 28,419 | **82,593** |

*Critical Threshold Note:* Notice that at `100,000` downloads and `5%` conversion (`5,000` Pro sales), Play payouts (`~67,259–69,383 EUR`) cross the **37,500 EUR / 41,250 EUR** French *franchise en base de TVA* services ceiling (requiring VAT registration/reverse-charge invoice verification for B2B Google Ireland payouts) while staying below the **83,600 EUR** 2026 micro-entrepreneur services turnover cap (`micro-BNC`/`micro-BIC`). At `100,000` downloads and `8%` conversion (`~107,614–111,012 EUR`), turnover exceeds **83,600 EUR** for two consecutive years and would require transitioning out of the micro-entrepreneur regime (EURL/SASU or EI réel).

### 2.3 Optional Connect Subscription (`EUR 4.99/mo`) Unit Economics (Per Active Subscriber-Month)

| Component | 15% Play Fee / 2% Refund | 30% Play Fee / 5% Refund | Notes |
| :--- | ---: | ---: | :--- |
| Gross Retail (`TTC`) | EUR 4.99 | EUR 4.99 | Monthly recurring user charge |
| Ex-VAT (`HT`, 20% VAT) | EUR 4.16 | EUR 4.16 | `4.99 / 1.20` |
| Net Play Payout to Developer | **EUR 3.47** | **EUR 2.77** | After Play fee & refund/churn reserve |
| Direct Cloudflare D1/Worker COGS (est.) | -EUR 0.05 to -0.25 | -EUR 0.05 to -0.25 | Depends heavily on D1 read/write poll frequency (15s UI poll vs push) & user volume |
| Gross Margin Before URSSAF & Support | **EUR 3.22–3.42** | **EUR 2.52–2.72** | Must justify ongoing support, security updates, and GDPR obligations |

---

## 3. Factual French Business, Tax & Consumer Compliance Checklist (Pre-Monetization)

**Scope Notice:** This checklist summarizes general public French and EU rules verified as of **2026-12-09**. No business entity has been registered, no commitments have been made, and zero personal circumstances are recorded in this repository. Verify every rate and threshold against official portals (`service-public.gouv.fr`, `autoentrepreneur.urssaf.fr`, `impots.gouv.fr`) or a qualified *expert-comptable* prior to commercial launch.

### 3.1 Entity Creation & Social Classification (INPI & URSSAF)
- [ ] **INPI Guichet Unique (`procedures.inpi.fr`):** Declare *Entrepreneur Individuel (EI)* under the *micro-entrepreneur* tax/social regime before issuing paid commercial releases (or verify existing SIREN activity scope if already operating).
- [ ] **Activity / APE Code Classification:** Verify accurate classification with INSEE/URSSAF for software publishing / mobile application development (commonly `5829C` *Édition de logiciels applicatifs* or `6201Z` *Programmation informatique*; confirm whether treated as *prestations de services commerciales BIC* or *BNC* liberal activity under CIPAV/SSI).
- [ ] **2026 Micro-Entrepreneur Turnover Ceiling:** Verify the annual receipts limit (**83,600 EUR** in 2026 for *prestations de services BIC/BNC*, prorated in the opening calendar year if created mid-year).
- [ ] **2026 URSSAF Social Contribution Rate:** Confirm applicable rate on `autoentrepreneur.urssaf.fr` (**25.6%** effective 2026 for *autres prestations de services* BIC/BNC). Confirm filing cadence (monthly or quarterly) and declare **0 EUR** during zero-revenue months to avoid flat penalties.
- [ ] **ACRE Verification:** If eligible for *Aide à la création ou à la reprise d'une entreprise* (25% reduction in social contributions during initial quarters, i.e., paying 75% of standard rate), note that post-Jan 1, 2026 rules require explicitly submitting the ACRE application immediately upon/within the statutory window after INPI registration (and starting at the beginning of a calendar quarter maximizes duration).
- [ ] **Income Tax Option (`Versement Libératoire` vs. Barème Progressif):** Verify household *Revenu Fiscal de Référence* eligibility before opting into `2.2%` (BNC) or `1.7%` (BIC services) *versement libératoire*, versus standard progressive income tax after statutory abattement (`34%` BNC / `50%` BIC services).

### 3.2 VAT (`TVA`), Intra-EU Play Billing & Invoicing Rules
- [ ] **Domestic `Franchise en Base de TVA` Thresholds (2026):** Confirm the applicable French services thresholds on `entreprendre.service-public.gouv.fr/vosdroits/F21746` (**37,500 EUR** base / **41,250 EUR** tolerance threshold for general services under current 2026 guidance; verify Finance Law updates for 2027).
- [ ] **Intra-EU Google Play B2B Mechanics (`Google Commerce Limited`, Ireland):**
  - On Google Play in the EU/EEA, Google typically acts as deemed supplier / Merchant of Record toward end consumers and pays out developer earnings net of VAT and Play service fees.
  - **Mandatory Check:** Even while benefiting from French *franchise en base de TVA*, supplying electronic B2B services to an EU taxable counterparty in Ireland requires requesting a **numéro de TVA intracommunautaire** from your *Service des Impôts des Entreprises (SIE)* via `impots.gouv.fr` **before** receiving cross-border EU platform payouts, filing monthly **DES (*Déclaration Européenne de Services*)** on `douane.gouv.fr`, and issuing compliant internal/B2B accounting invoices (`Autoliquidation` / Art. 283-2 or Art. 196 Directive 2006/112/EC—confirm exact invoice wording and Play payout gross vs net reporting rules with an accountant, noting URSSAF turnover is typically based on *chiffre d'affaires encaissé* / platform gross-vs-net rules verified with URSSAF).
- [ ] **Mandatory Accounting & Invoicing Hygiene:**
  - Maintain a chronological **Livre des recettes** recording every Play payout date, reference, amount, and client/platform.
  - Open a dedicated bank account for business cash flows (legally mandatory once annual turnover exceeds 10,000 EUR for two consecutive years; strongly recommended from day one).
  - Include mandatory French sole-trader mentions on any direct invoices (`"EI"` / `"Entrepreneur Individuel"`, SIREN, invoice number, `"TVA non applicable, art. 293 B du CGI"` if domestic B2C under franchise, or reverse-charge note for EU B2B).
  - Check French **e-invoicing / e-reporting (`facturation électronique`)** phased mandate timeline (2026–2027 reception/emission readiness via certified *PDP*).

### 3.3 EU Consumer Law & Google Play DSA Trader Obligations
- [ ] **EU Consumer Rights Directive (2011/83/EU & Directive (EU) 2023/2673):** EEA consumers have a statutory **14-day right of withdrawal** for digital services/content unless, for immediate digital content performance, the consumer gives express prior consent and acknowledges losing the withdrawal right upon performance. Inside Google Play, Google presents EEA refund/withdrawal flows—ensure Zalmoxis's Play Store description, Terms, and support refund workflow align cleanly with Google Play's EEA refund rules (`support.google.com/googleplay/answer/15576634`).
- [ ] **Google Play DSA Trader Status Declaration:** Complete Google Play Console's EEA/UK Trader vs. Non-Trader declaration (mandatory deadline **Feb 1, 2027**). Declare **Non-trader** only while distributing purely free software without commercial intent; switch to **Trader** and provide verified business contact details before enabling any paid IAP or subscription.

### 3.4 France Travail Pre-Trading Verification (Neutral Checklist)
- [ ] **Verify Public Benefits Interaction Prior to Any Commercial Registration:** Any French resident registered with *France Travail* (or receiving/eligible for ARE, ARCE, or creation support) must consult their advisor and verify current rules on *cumul ARE / activité non salariée*, *plafond*, mandatory monthly *actualisation*, and *attestation de création / justificatif de revenus* **before** registering an enterprise on INPI Guichet Unique, opening paid billing in Play Console, or accepting commercial revenue.
