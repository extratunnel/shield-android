# AGENTS.md

Instructions for AI coding agents (and a quick orientation for people). ExtraTunnel Shield for Android is a Kotlin and Jetpack Compose app. Keep changes small, tested and honest.

## Commands

Run from the repository root with JDK 21 and the Android SDK (`ANDROID_HOME`, or `sdk.dir` in `local.properties`).

| What | Command |
| --- | --- |
| Unit tests (app and Insights) | `./gradlew test` |
| Debug build | `./gradlew assembleDebug` (APK in `app/build/outputs/apk/debug/`) |
| Both, as CI runs them | `./gradlew test assembleDebug` |
| One module's tests | `./gradlew :app:testDebugUnitTest` or `./gradlew :insights:testDebugUnitTest` |
| Android lint | `./gradlew :app:lintDebug` |
| Secret scan | `gitleaks dir --config .gitleaks.toml .` |

There is no separate formatter. Follow the style of the file you're editing (4-space indent, the existing line length, Kotlin official style).

## Layout

| Path | What |
| --- | --- |
| `app/src/main/java/ai/extratunnel/phone/` | The app. `shield/` checks and the engine, `guard/` call and notification rules, `scam/` blocklists and scam rules, `browser/`, `sms/`, `dialer/`, `defaults/` (default-app roles), `vpn/` (the DNS shield), `seal/` (on-device sealing), `ai/`, `cloud/` (optional sign-in), `data/` (Room, receipts), `ui/` |
| `app/src/test/` | Unit tests (JUnit 4). Synthetic data only |
| `app/src/main/assets/blocklists/` | The bundled phishing list (Phishing.Database, MIT) and its licence |
| `insights/` | The Insights and readiness charts, a Compose library with no system access |
| `insights-demo/` | A demo app for `insights/` with sample data |
| `scripts/` | Python helpers that generate icons and glyphs |
| `docs/` | Architecture, privacy and data flows, releasing, Play policy notes |

## Conventions

- Every new source file starts with the two SPDX lines used in the files around it (`SPDX-License-Identifier: AGPL-3.0-only`).
- Add or update a unit test for every rule or behaviour change. Tests use made-up data: `example.com` addresses, fictional people (use "Alex"), numbers from reserved ranges (`+1 555 0100` to `0199`, `+44 7700 900000` to `900999`).
- No analytics, ads or tracking SDKs. New network calls must be added to **Settings > Connections this app makes** (`PrivacyCard` in `ui/screens/Misc.kt`), to `docs/privacy.md` and to the README's "What leaves your device" table, in the same pull request.
- New dependencies: permissive licences only (Apache-2.0, MIT, BSD), from `google()` or `mavenCentral()`, with a pinned version, and a line in `NOTICE` if anything is bundled. No GPL or AGPL code, and no proprietary SDKs.
- Don't commit keystores, `local.properties`, APKs or screenshots of real devices.

## Claims and wording

ExtraTunnel is a security product, so wording is part of correctness. In UI text, docs and commit messages:

- Don't write "never", "guarantee", "100%", "fully private", "nothing leaves", "unhackable" or similar absolutes. Say what was tested, and on what.
- Say **readiness**, not compliance: the readiness map shows how a device measures up to a law's security expectations. It isn't legal advice, and ExtraTunnel doesn't make anyone compliant or certified.
- Say what leaves the device, plainly, and keep the three lists above in step with the code.
- Plain language, short sentences, no marketing superlatives.

## Pull requests

One change per pull request, tests passing (`./gradlew test assembleDebug`), and the checklist in the pull request template. A maintainer reviews every change (see `.github/CODEOWNERS`). Contributors sign the CLA once.
