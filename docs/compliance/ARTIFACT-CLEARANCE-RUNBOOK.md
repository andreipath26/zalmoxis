# Artifact-level license clearance

Technical control; no commercial legal approval asserted.

CI collects actual resolved npm versions and installed license metadata,
Gradle runtime artifact hashes, and APK contents. These are review inputs,
not an approved legal bill of materials. Review exact original license texts,
NOTICE files, source offers, SDK service terms, model/voice asset versions,
and origin of copied or generated code. Compare resolved artifacts against
APK contents; separately inventory native static libraries and Docker OS
packages before distributing them. The old manifest-based CycloneDX output
is only a declared-dependency inventory.

Android Settings provides bundled project notices and model license references
offline. Complete exact third-party notices before commercial clearance.

The Android push workflow builds and uploads persistently signed APK and
inventory as review artifacts, but never automatically publishes them.
The manually dispatched publication workflow downloads the exact prior
review artifact, checks its source run, and requires an authorized clearance
record in the secret ZALMOXIS_COMMERCIAL_CLEARANCE_JSON. The record must bind
the APK SHA-256, inventory SHA-256 and source revision. It must contain all
required review fields. The example record is deliberately incomplete.
Do not rebuild and reuse approval for an older binary.

The clearance gate verifies structural completeness and exact artifact
binding, not authenticity of legal opinions. Restrict repository secret
modification and publishing access to authorized maintainers. Keep private
contracts outside public CI logs. Play AAB, server and container distribution
must enforce equivalent controls before publication.

Human decisions outstanding: actual rights holder and prior grant scope,
specific existing files to release under Apache-2.0, provenance and contributor
permissions, commercial terms and trademark review. No existing code is
relicensed here. The community example remains the only explicit new
Apache grant; segregate other modules after ownership review.
