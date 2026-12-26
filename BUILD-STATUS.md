# HURRY build and feature verification

## Verified in this workspace
- Node.js syntax checks pass for the backend and Electron main, preload, and renderer files.
- Android manifest XML and desktop/backend package JSON parse successfully.
- The backend core persistence/action-queue smoke test passed in the prior validation run.
- Android wake-word and Voice Guardian microphone sequencing was updated so the wake service is stopped during speaker verification and speech capture.

## Build artifacts
The repository includes GitHub Actions workflows that build and upload:
- `HURRY-Android-APK` from `android-apk.yml`
- `HURRY-Windows-Installer` from `windows-desktop.yml`

Run each workflow from GitHub Actions (`workflow_dispatch`) after pushing the repository. The Android workflow expects optional repository secrets `HURRY_BACKEND_URL` and `HURRY_SYNC_TOKEN`; the backend still needs its own runtime configuration as described in `README.md`.

## Not represented as completed
- This workspace has no installed Gradle, Android SDK, or Android build-tools, and outbound package downloads are unavailable. Therefore an APK could not be compiled or device-tested here.
- This Linux workspace cannot produce or run a native Windows NSIS installer. The Windows build is delegated to the included Windows GitHub Actions runner.
- Windows-side voice biometric enrollment/verification is not implemented.
- Cellular phone-call audio relay is not implemented. The Android app can open the dialer for a user-reviewed call; relaying carrier-call audio to Windows requires a separate supported VoIP/SIP or carrier integration and service infrastructure.
- Android background wake listening requires the foreground microphone service and its persistent notification on supported Android versions. Silent always-on microphone listening is not claimed.

These are explicit implementation boundaries, not hidden or simulated features.
