# Contributing to ExtraTunnel Shield for Android

Thank you for helping. ExtraTunnel is a small project, and every issue, test, fix and translation counts.

## Before you start

- **Security problems go to a private report, not an issue.** See [SECURITY.md](SECURITY.md).
- For anything bigger than a small fix, open an issue or a [discussion](https://github.com/extratunnel/shield-android/discussions) first, so we can agree on the approach before you spend time on it.
- Everyone taking part follows the [Code of Conduct](CODE_OF_CONDUCT.md).
- AI coding agents (and people who like a short version) read [AGENTS.md](AGENTS.md).

## Set up and run the tests

You need **JDK 21** and the **Android SDK** (platform 36): Android Studio has both, or install the command-line tools and set `ANDROID_HOME` (or write `sdk.dir=...` into `local.properties`, which git ignores).

```sh
./gradlew test assembleDebug     # unit tests of :app and :insights, then the debug APKs
./gradlew :app:lintDebug         # Android lint
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

- Tests are plain JUnit 4 on the JVM (`app/src/test/`, `insights/src/test/`). Keep rules, parsers and scoring in pure Kotlin objects so they can be tested this way.
- Debug builds have an offline demo mode in Settings, with made-up data, for working on screens without a real device history.
- To try the DNS shield, the call screen or the SMS app, use a real phone or an emulator image with Google APIs, and grant the role or permission when the app asks.
- The app talks to `api.extratunnel.ai` for optional features. To work against your own [ExtraTunnel Cloud](https://github.com/extratunnel/cloud), change `API_BASE` in `app/build.gradle.kts` (cleartext is allowed only to `localhost` and `.local` or `.lan` names).

## Pull requests

1. Fork the repository and create a branch from `main`.
2. Keep each pull request to one change, and add or update tests.
3. If you change behaviour, update the README or the docs next to the code.
4. Write user-facing text in plain language, and don't overclaim. ExtraTunnel doesn't promise that nothing leaves a device, that anything is fully private, or that anyone is compliant or certified. Say what was tested, and on what.
5. Make sure the tests pass (`./gradlew test assembleDebug`), fill in the pull request template, and sign the CLA when the bot asks.

**Review.** A maintainer reviews every pull request (see `.github/CODEOWNERS`), normally within a week. CI and the CLA check must pass. We squash-merge, so the pull request title becomes the commit message: write it as a short sentence that says what changes.

**How this repository is kept.** ExtraTunnel is developed in one private monorepo, and this repository is exported from it. Nothing changes for you: open your pull request here as usual. When it's approved, a maintainer applies it to the monorepo with your authorship kept (`git format-patch` and `git am`), and it comes back here in the next "Sync from monorepo" commit, credited to you. Your pull request is then closed with a link to that commit.

## Sign the Contributor Licence Agreement (once)

ExtraTunnel is dual-licensed: the code is open source under the [AGPL-3.0](LICENSE), and it is also offered under a [commercial licence](COMMERCIAL-LICENSE.md) to companies that can't use the AGPL. That only works if the project may offer every contribution under both. So before we can merge your first pull request, we ask you to sign the [Contributor Licence Agreement](CLA.md).

- **You keep the copyright** in your contribution. The CLA lets ExtraTunnel license your contribution under any terms, including proprietary ones, and change them later. While ExtraTunnel publishes the project as open source, your contribution stays available under an open-source licence too, and what you contributed before any change stays available under the AGPL-3.0. You also give a patent licence for it. The terms follow the Apache Software Foundation's CLA.
- **What it covers:** only what you submit for inclusion, such as pull requests and patches. Issues, comments and bug reports are not covered.
- **How to sign:** the CLA bot comments on your first pull request. Reply with `I have read the CLA Document and I hereby sign the CLA`. That covers all your future pull requests to ExtraTunnel repositories too. If the check doesn't update, comment `recheck`.
- **Contributing for your employer?** If your employer owns what you write, they sign the entity version once, by email to someet@extratunnel.ai, and list who contributes for them (CLA.md, Section B).

Signatures are stored publicly in the repository's `cla-signatures` branch. A `Signed-off-by` line isn't needed, but it's welcome.

## Licences of what you contribute

- **Code** is under the [AGPL-3.0](LICENSE) (`AGPL-3.0-only`), and, through the CLA, may also be offered under the [commercial licence](COMMERCIAL-LICENSE.md).
- **Documentation, written content, images you made and data** are under [CC BY 4.0](LICENSE-docs).
- Don't add third-party code, fonts, images, data or models unless their licence allows it. Name the source and the licence in your pull request, and add an entry to [NOTICE](NOTICE) if the files are included in the repository. Permissive licences (MIT, BSD, ISC, Apache-2.0, zlib, SIL OFL for fonts) are fine. We can't accept code under the GPL, the AGPL, the SSPL or a non-commercial licence, even though ExtraTunnel itself is AGPL: the project also has to be able to offer the code under its commercial licence. LGPL libraries used as separate, replaceable dependencies are fine; ask first.
- New source files start with the same two SPDX lines as the files around them, for example:

  ```
  # SPDX-License-Identifier: AGPL-3.0-only
  # SPDX-FileCopyrightText: 2026 ExtraTunnel (Someet Shende, Shivansh Dwivedi)
  ```

  If you add a new file of your own, you may add your name in a further `SPDX-FileCopyrightText` line.

## Don't commit

- real personal data: customers', colleagues' or your own. Use obviously fictional people ("Alex"), `example.com` addresses and phone numbers from reserved ranges (for example `+1 555 0100` to `0199`, or `+44 7700 900000` to `900999`). The synthetic generators in [extratunnel/bench](https://github.com/extratunnel/bench) make realistic test data;
- real credentials, even expired ones. Credential-shaped test strings belong in the test folders that `.gitleaks.toml` allowlists, and they should be clearly fake;
- signing keys, keystores, `.env` or `.dev.vars` files.

Run `gitleaks dir --config .gitleaks.toml .` before you push. CI runs it too.

## Forks and rebranding

You're welcome to fork ExtraTunnel. If you **distribute** a modified version, give it its own name and icon ([TRADEMARKS.md](TRADEMARKS.md)), and point it at your own servers. These are the places to change in this repository:

| What | Where |
| --- | --- |
| App name | `app/src/main/res/values/strings.xml` (`app_name` and the default-app names) |
| Icons | `app/src/main/res/mipmap-*/`, `app/src/main/res/drawable/` (generated by `scripts/gen_icons.py`) |
| Application ID | `applicationId` (and `namespace`, if you like) in `app/build.gradle.kts` |
| Server | `API_BASE` in `app/build.gradle.kts`; run your own [ExtraTunnel Cloud](https://github.com/extratunnel/cloud) |
| Links in the app | the About section in `app/src/main/java/ai/extratunnel/phone/ui/screens/Misc.kt` |
| Signing | your own keystore (see `docs/releasing.md`) |

Keep `LICENSE`, `LICENSE-docs` and `NOTICE`, and remember that the AGPL-3.0 asks you to offer the source of your version to everyone who uses it, including over a network. "Based on ExtraTunnel" in your description is fine.
