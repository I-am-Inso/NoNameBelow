# GitHub self-update — design

**Date:** 2026-12-13  
**Status:** implementation proposal accepted by the user's direct request to implement the feature.

## Intent

The No Name Below Bot Android app should discover its own newer APK releases from the existing private GitHub repository, download and validate the APK, then hand installation to Android. The user should not need to browse GitHub or manually download each update.

## Approaches considered

1. **Obtainium / external updater app:** proven and feature-rich, but requires installing and maintaining a second app; rejected because the user wants the bot itself to update.
2. **Public release mirror:** no credentials needed, but makes release assets public and changes the repository privacy model; rejected.
3. **Updater inside the bot (chosen):** use GitHub Releases API for the private repository, a narrowly scoped fine-grained PAT entered once and encrypted with Android Keystore, WorkManager for periodic checks, and Android's package installer for updates. No Google Play, external update server, analytics, or cloud model.

## User experience

- First launch after migration: user enters a GitHub fine-grained PAT with **Contents: read-only** access to only `I-am-Inso/NoNameBelowBot`.
- Token is encrypted with an AES key held by Android Keystore; it is never logged, uploaded, or embedded in the APK.
- The app checks on launch/manual request and schedules a best-effort background check every 24 hours on a connected network.
- When a newer release is found, the app downloads it in the background, validates its package ID, monotonic versionCode, size, and SHA-256 digest published by GitHub Releases, then notifies the user.
- The user taps Install; the app opens Android's package installer. The app does not uninstall itself or erase app data.
- Android/OEM may require the user to enable “Install unknown apps” for this app and confirm the update. No root, Shizuku, device-owner privileges, or Play services are required.

## Signing and versioning

- Android only accepts an in-place update when application ID and signing certificate match and the new versionCode is not lower.
- Current CI publishes debug APKs without a persistent signing key and uses versionCode 1. This is not a safe update channel.
- Add an optional stable CI signing configuration using GitHub Actions secrets. A PowerShell setup script creates a local keystore and configures the secrets through GitHub CLI. The keystore remains outside Git and must be backed up by the user.
- Build versionCode monotonically from GitHub Actions run number and attempt.
- Until signing secrets exist, CI may run tests/build a local debug APK but must not publish it as an auto-update release.
- The currently installed Build 127 was signed by the old CI debug key. Because that private key is not available for safe reuse, migrating to the permanent signing key will require a **one-time uninstall and reinstall**. Subsequent updates will preserve app data.

## Security and failure behavior

- HTTPS only; GitHub API authenticated only with the user-provided read-only token.
- Never send the token to redirected asset hosts; follow HTTPS redirects without forwarding Authorization to a different host.
- Reject missing/invalid SHA-256 digest, unexpected package ID, lower/equal versionCode, oversized APK, incomplete download, and malformed release metadata.
- Store downloads in app-private storage; delete temporary/invalid APKs.
- Do not install while the app is running the game bot; updates are staged and surfaced as a notification.
- If the system requires confirmation, show the normal Android installer flow. Never claim a silent install succeeded unless Android reports it.
- Background checks are best effort and may be delayed by Android battery optimization / Xiaomi background restrictions.

## Non-goals

- No silent install guarantee, root, Shizuku, device-owner mode, Play Store, or third-party update service.
- No public mirror and no automatic publication of the private repository.
- No raw screen capture or game diagnostics are uploaded.
