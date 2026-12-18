# Releasing (for maintainers)

How a version of ExtraTunnel Shield for Android is cut, signed and published. Contributors don't need any of this: `./gradlew test assembleDebug` needs no key.

## Where changes come from

This repository is exported from ExtraTunnel's private monorepo, which is the source of truth (see [CONTRIBUTING.md](../CONTRIBUTING.md#pull-requests)). Releases are tagged here, on a "Sync from monorepo" commit.

## Checklist

1. **Version.** In `app/build.gradle.kts`, raise `versionCode` by one and set `versionName` (semantic versioning: `1.3.2` to `1.3.3` for fixes, `1.4.0` for features).
2. **Changelog.** Move the `Unreleased` entries in [CHANGELOG.md](../CHANGELOG.md) under the new version and date, and add the comparison link at the bottom.
3. **Privacy.** If a network call changed, check that [privacy.md](privacy.md), the README table and **Settings > Connections this app makes** agree.
4. **Tests.** `./gradlew test assembleDebug` passes, and CI is green on `main`.
5. **Build and sign** the release (below), then install it on a real phone and walk through onboarding, each shield's main screen, and Settings.
6. **Tag and publish.** Tag the commit `v<versionName>` and create a GitHub release from the tag, with the changelog section as notes and the signed APK and its SHA-256 attached. Then update the download on extratunnel.ai.

## Signing

Release signing is set up only when `ET_RELEASE_PASSWORD` is in the environment. Without it, `assembleRelease` builds an unsigned APK, and debug builds and tests are unaffected.

| Variable | Meaning | Default |
| --- | --- | --- |
| `ET_RELEASE_PASSWORD` | Keystore and key password | none: release builds are unsigned |
| `ET_RELEASE_KEYSTORE` | Path to the keystore | `~/.extratunnel-signing/android/release.jks` |
| `ET_RELEASE_ALIAS` | Key alias | `extratunnel` |

The keystore and its password are kept outside every repository, and backed up offline. Keep the password in a password manager or the system keychain, and pass it only to the build, for example on macOS:

```sh
export ET_RELEASE_PASSWORD="$(security find-generic-password -s <keychain item> -w)"
./gradlew clean test assembleRelease
unset ET_RELEASE_PASSWORD
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
shasum -a 256 app/build/outputs/apk/release/app-release.apk
```

Losing the key means existing installs can't update to new builds, so check the backup before each release.

**Forks** must use their own key, application ID and name (see [CONTRIBUTING.md](../CONTRIBUTING.md#forks-and-rebranding)).

## The demo build

`./gradlew assembleDemo` makes `ai.extratunnel.phone.demo`: a release build (not debuggable) that can show the offline demo mode, for screenshots and store review. It installs beside the real app. Every screen in demo mode is labelled.

## One-time repository setup

- **CLA signatures:** create the `cla-signatures` branch (`git switch --orphan cla-signatures && git commit --allow-empty -m "CLA signatures" && git push origin cla-signatures`), protect it from force-pushes and deletion without requiring pull requests, and allow Actions read and write permissions (see `.github/workflows/cla.yml`).
- **Required checks on `main`:** CI and `CLAAssistant`.
- **Private vulnerability reporting:** on, in Settings > Code security.
