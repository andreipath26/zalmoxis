# Android Device Acceptance and Emulator Host Evidence

**Status: device acceptance pending.** Android instrumentation is not complete. The hosted runs below stopped before any test method executed, and no UI screenshots were captured.

## Hosted emulator attempts

| GitHub Actions run | Host and Android image | Result |
| --- | --- | --- |
| [48377539215](https://github.com/andreipath26/zalmoxis/actions/runs/48377539215) | Ubuntu x86_64; Android 11 x86_64; TCG fallback | The emulator booted after about 398 seconds. Android settings services then became unavailable and UTP stalled installing `app-debug.apk` (`ShellCommandUnresponsiveException`). `:connectedDebugAndroidTest` failed before a test method ran; no test report or screenshot was produced. |
| [48382721479](https://github.com/andreipath26/zalmoxis/actions/runs/48382721479) | GitHub-hosted macOS 15 ARM64 host; Android 15 ARM64 | The Android AVD was created, but the emulator exited with `HVF error: HV_UNSUPPORTED` and `qemu-system-aarch64-headless: failed to initialize HVF: Invalid argument`. Device `emulator-5554` never appeared; the action timed out before Gradle tests. |
| [48387542088](https://github.com/andreipath26/zalmoxis/actions/runs/48387542088) | Ubuntu 24.04 ARM64 host; intended Android 15 ARM64 | `sdkmanager` returned `Failed to find package 'emulator'`. The acceleration check, emulator launch, and instrumentation were skipped. |

These results show that the tested GitHub-hosted configurations cannot currently provide a booted Android device: the x86_64 fallback lost Android services during APK install, the macOS ARM64 host did not expose usable HVF to the guest, and the Linux ARM64 SDK repository lacked an emulator package. No run establishes application behavior on an Android device.

## Acceptance checks after APK delivery

Record the APK artifact URL, source commit, package version, and SHA-256 before testing. Run these checks on a physical Android device; attach real device screenshots and test results.

- Install and launch the delivered APK on at least one supported ARM64 Android device. Record the device model, Android version, screen size, and app build.
- Navigate through Today, Chat, Workspace, Models, Research, and Settings using the visible controls. Confirm each destination loads and its primary action responds without a crash.
- Verify back navigation from nested Settings and other destinations returns to the expected parent or tab; verify the system back action from the root follows the app's exit behavior.
- Rotate the device, background and resume the app, then force-stop and relaunch. Check that selected destination and expected draft or view state restore without stale content.
- Inspect the primary screens at default and enlarged font scale for clipped text, overlapping controls, horizontal overflow, and reachable actions.
- With TalkBack enabled, verify controls have meaningful spoken labels, navigation order follows the visible layout, and touch targets remain operable.
- Capture unedited screenshots from the running Android app for Today, Chat, Workspace, Models, Research, and Settings; include device/build metadata with the artifact.
- With network access disabled, confirm local navigation and available local features remain usable and that no screen implies a cloud action succeeded.

Mark each check pass/fail with device and build details. Keep instrumentation, screenshot, and physical-device acceptance status pending until those results exist.
