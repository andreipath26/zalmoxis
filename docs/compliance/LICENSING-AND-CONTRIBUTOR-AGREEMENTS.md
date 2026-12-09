# Licensing, contributor agreements and upstream IP audit

Status: prospective policy implemented; commercial clearance incomplete.
Audit baseline: be80bf82b3e3e762149471c83c64d16633b6e91f. Date: 2026-12-09.

The new policy is in /LICENSE and /LICENSE-SCOPE.md. The complete Apache
2.0 text and commercial, consumer and contributor draft terms are under
/LICENSES. /THIRD_PARTY_NOTICES.md records preliminary dependency and model
findings. /CONTRIBUTING.md governs future submissions.

## Audit results

- No top-level LICENSE existed at the baseline.
- README said no repository-wide license was published.
- The previous compliance document nevertheless asserted Apache-2.0 for core,
  Android, server and desktop. The conflict is resolved prospectively by an
  explicit mixed-license policy, without claiming earlier rights are revoked.
  The original document remains in GitHub history at the audit baseline.
- 341 available main-branch commits were inspected for author attribution;
  all were attributed to andreipath26. This is not a chain-of-title certificate
  or a full source similarity scan.
- Exact pinned llama.cpp license verified. Gallery, LiteRT-LM, KILN,
  Aletheia Framework, Agent Reach and MCP current upstream texts inspected.
  AIR and AI-ASSISTANT license files were not found in inspected trees.
- MCP licensing transition invalidates blanket MIT assumptions. Resolve exact
  package licenses rather than copying main-branch terms indiscriminately.
- Model downloads and ML Kit service terms require separate verification.

## Release clearance remains open

1. Confirm rights holder/legal trader identity, employee/contractor and
   AI-assisted code provenance, prior Apache grant scope and contributed rights.
2. Map each existing file to its exact origin and license; explicitly select
   cleared community modules and physically segregate original premium code.
3. Resolve transitive Gradle/Maven, npm, native and container dependencies and
   all model/voice/artwork assets against actual built variants.
4. Produce exact license/NOTICE bundle, in-app notices and model-license UI.
   Preserve third-party grants, notices and reciprocal obligations.
5. Implement a release license gate based on actual resolved artifacts and
   clearance records, not dependency names or hashes alone.
6. Obtain French/EU IP and consumer-law review of the proposed agreements,
   prior grants, trademark clearance and commercial terms before launch.
7. Record signed contribution permissions for applicable future contributions.
8. Do not publish a commercial APK/AAB until rights, notices and required
   release acceptance are established.

No registrations, legal filings, contracts, payments or commercial releases
were performed. Proposed terms are drafts, not binding consumer agreements.
