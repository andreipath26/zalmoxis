# Android Device Acceptance and Emulator Host Evidence

**Status: device acceptance pending.** Android instrumentation is not complete. The hosted runs below stopped before any test method executed, and no UI screenshots were captured.

## Hosted emulator attempts

| GitHub Actions run | Host and Android image | Result |
| --- | --- | --- |
| [48377539215](https://github.com/andreipath26/zalmoxis/actions/runs/48377539215) | Ubuntu x86_64; Android 11 x86_64; TCG fallback | The emulator booted after about 398 seconds. Android settings services then became unavailable and UTP stalled installing `app-debug.apk` (`ShellCommandUnresponsiveException`). `:connectedDebugAndroidTest` failed before a test method ran; no test report or screenshot was produced. |
| [48382721479](https://github.com/andreipath26/zalmoxis/actions/runs/48382721479) | GitHub-hosted macOS 15 ARM64 host; Android 15 ARM64 | The Android AVD was created, but the emulator exited with `HVF error: HV_UNSUPPORTED` and `qemu-system-aarch64-headless: failed to initialize HVF: Invalid argument`. Device `emulator-5554` never appeared; the action timed out before Gradle tests. |
| [48387542088](https://github.com/andreipath26/zalmoxis/actions/runs/48387542088) | Ubuntu 24.04 ARM64 host; intended Android 15 ARM64 | `sdkmanager` returned `Failed to find package 'emulator'`. The acceleration check, emulator launch, and instrumentation were skipped. |

These results show that the tested GitHub-hosted configurations cannot currently provide a booted Android device: the x86_64 fallback lost Android services during APK install, the macOS ARM64 host did not expose usable HVF to the guest, and the Linux ARM64 SDK repository lacked an emulator package. No run establishes application behavior on an Android device.

## Latest main APK artifact

The current main commit at inspection is `c979e8b42e5926d320f6cbcbc02a9147a7355911` (chat context recovery, web search routing, and voice playback).

Android workflow [run 48424647021](https://github.com/andreipath26/zalmoxis/actions/runs/48424647021) completed successfully. Debug APK assembly and Android unit tests passed; the instrumentation-test APK was assembled and ephemeral release-signing verification passed.

- Artifact name: `zalmoxis-debug-apk`
- Artifact ID: `16344872121`
- Download page: [main Android workflow run](https://github.com/andreipath26/zalmoxis/actions/runs/48424647021)
- Archive size: 59,694,123 bytes
- Archive SHA-256: `701306d153d7bc0ae6d298769311271b47f1da23aa224aacea6a8c50599d980c`
- Expires: 2027-03-09

The SHA-256 above is for the GitHub Actions artifact archive, not the APK file inside it. The persistently signed update APK was not produced. The debug instrumentation APK was assembled but not installed or executed.

## Current CI and acceptance status

- Main SBOM/security-transparency workflow [run 48424647006](https://github.com/andreipath26/zalmoxis/actions/runs/48424647006) failed because the ledgers contained stale evidence digests.
- PR #76 refreshed those digests. Its SBOM/security workflow [run 48536913990](https://github.com/andreipath26/zalmoxis/actions/runs/48536913990) passed roadmap/ledger validation and all Python, Node/TypeScript, PWA, and clipper suites.
- PR #76 Android workflow [run 48536913980](https://github.com/andreipath26/zalmoxis/actions/runs/48536913980) passed APK assembly, unit tests, instrumentation APK assembly, ephemeral signing verification, and Android license inventory. Its debug APK artifact is ID `16403181205`, archive SHA-256 `10af31ce996d683868af3db7aa99ed4057135738dce4fc7451c24536de1d4a0f`, expiring 2027-03-10.
- Physical-device acceptance remains pending. No device metadata, screenshots, or handset results are claimed.

## Acceptance checks after APK delivery

Install the artifact above on a physical Android device. Record the device model, Android version, screen size, package version, and SHA-256 of the APK extracted from the archive. Attach real device screenshots and test results.

- Install and launch the delivered APK on at least one supported ARM64 Android device.
- Navigate through Today, Chat, Workspace, Models, Research, and Settings using the visible controls. Confirm each destination loads and its primary action responds without a crash.
- Verify back navigation from nested Settings and other destinations returns to the expected parent or tab; verify the system back action from the root follows the app's exit behavior.
- Rotate the device, background and resume the app, then force-stop and relaunch. Check that selected destination and expected draft or view state restore without stale content.
- Inspect the primary screens at default and enlarged font scale for clipped text, overlapping controls, horizontal overflow, and reachable actions.
- With TalkBack enabled, verify controls have meaningful spoken labels, navigation order follows the visible layout, and touch targets remain operable.
- Capture unedited screenshots from the running Android app for Today, Chat, Workspace, Models, Research, and Settings; include device/build metadata with the artifact.
- With network access disabled, confirm local navigation and available local features remain usable and that no screen implies a cloud action succeeded.

Mark each check pass/fail with device and build details. Keep instrumentation, screenshot, and physical-device acceptance status pending until those results exist.
