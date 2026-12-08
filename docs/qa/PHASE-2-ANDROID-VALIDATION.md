# Phase 2: Android Layer — Validation Report

Date: 2026-12-08
Branch: `feat/phase-2-android-layer`

## Implemented & Verified in Code
1. **Document Ingestion & Knowledge Indexing (`DocumentIngestion.kt`, `KnowledgeWorkspace.kt`, `LocalMemoryCore.kt`)**:
   - Added real `parseDocxBytes` (`ZipInputStream` `word/document.xml` parsing) and `parsePdfBytes` (`Tj`/`TJ` text operator extraction) in `DocumentIngestionPolicy`.
   - Wired `.docx` and `.pdf` text extraction into `LocalKnowledgeVault.readIndexedText` and `LocalKnowledgeVault.search`.
   - Upgraded `LocalMemoryCore` SQLite schema to **v5** with `CREATE VIRTUAL TABLE IF NOT EXISTS memory_fts USING fts5(node_id UNINDEXED, content)`, automatic sync on insert/update, `searchFts(...)` scoped by `scope_user` and `scope_client`, and purge in `hardDeleteNodeWithCertificate`.
2. **Native Device Skills, Skill Routing & Scoped Personas (`NativeDeviceSkillsBridge.kt`, `MainActivity.kt`)**:
   - Wired Calendar (`CalendarSkill` + `CalendarContract.Events.CONTENT_URI`), Alarms (`AlarmReminderSkill` + `AlarmClock.ACTION_SET_ALARM`), Email Drafting (`EmailDraftingSkill` + `Intent.ACTION_SENDTO`, never auto-sent), and Scoped File Management (`FileManagementSkill` inside private `workspace_files` with canonical path-traversal blocking) into Chat.
   - Enforced `SkillPersona` (`F.R.I.D.A.Y.`, `D.U.M.-E`, `Karen`) capability boundaries and routed consequential actions through `ActionPreviewDialog` with SHA-256 payload digests.
   - Added `SkillComposer` (`composePlan`) for multi-step native skill chains.
3. **Permissions Dashboard (`TaskDashboardScreen.kt`)**:
   - Added live **Permissions Dashboard & Scoped Personas** card showing `RECORD_AUDIO`, `POST_NOTIFICATIONS`, disabled-by-default `NotificationListenerService` and `AccessibilityService` states, and persisted active persona switching.
4. **Accessibility-Based UI Automation (`ZalmoxisAccessibilityService.kt`, `AndroidManifest.xml`, `zalmoxis_accessibility_config.xml`)**:
   - Implemented `ZalmoxisAccessibilityService` (disabled by default in `AndroidManifest.xml`) and `AccessibilityAutomationPolicy` with strict password-node redaction (`[REDACTED_PASSWORD]`) and mandatory approval gating for interactive UI actions.

## Deployment / External Prerequisites
- **Release APK Signing (`phase-2-android.028`)**: CI debug APK builds cleanly (`assembleDebug`); release APK signing and GitHub Release publishing require repository signing keystore secrets (`KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) not present in this environment.
- **Physical Device / Vendor OEM Matrix Testing (`phase-2-android.008`)**: Accessibility TalkBack, Pixel/Samsung/Xiaomi OEM battery behavior, and live Intent round-trips require physical Android hardware.
