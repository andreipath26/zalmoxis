# Batch S1: model fit, advisor, and typed preflight

## Scope

Zalmoxis now has one typed model admission report before native model
initialization. The report is implemented in
`android/app/src/main/kotlin/com/zalmoxis/app/ModelAdmission.kt` and is used by
both `LiteRtLmRuntime.load` and `KilnLlamaCppRuntime.load`.

The report includes:

- artifact identity: name, path, byte size, format, pinned catalog ID/revision,
  and published digest when present;
- capabilities: purpose, modalities, tool-calling support, and accelerators;
- minimum catalog RAM, conservative estimated resident memory, measured total
  and available RAM, thermal state, battery/charging state, and power saver;
- the selected backend, candidate backends, and context-token budget;
- a fit classification (`IDEAL`, `WORKS`, `TIGHT`, `DOES_NOT_FIT`, or
  `UNKNOWN`) with reasons; and
- typed rejection codes instead of parsing a user-facing error as the source
  of admission truth.

The resident-memory value is deliberately an estimate. File-backed weights,
delegate allocations, and Android reclaim behavior mean it cannot guarantee a
successful native allocation.

## Integration

`ModelImportPreflight` calls the existing `AdaptiveModelLoadPolicy` before
initialization. LiteRT-LM uses its selected CPU/GPU plan and context budget;
GGUF uses the same report for its bounded context and thread plan. The existing
runtime failure handling remains responsible for native initialization failure,
GPU-to-CPU turn recovery, and circuit-breaker recording.

`ModelFitAdvisor` consumes the same preflight reports for catalog ranking, and
`ModelProvisioningManager.recommendedEntryFor` now uses it. This keeps the
automatic recommendation and the actual load admission on the same fit model.

## Verification

`ModelAdmissionTest` covers successful typed reports, reduced CPU plans under
tight memory, typed low-memory and catalog-RAM rejection, unsupported imports,
and advisor ranking independent of catalog order. Existing provisioning and
adaptive-policy tests continue to cover the surrounding load and fallback
contracts.

This batch does not claim physical-device validation. Actual delegate stability,
resident allocation, thermal behavior, and model-native support remain device
dependent.
