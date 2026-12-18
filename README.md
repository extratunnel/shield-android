<!-- readme:hero -->
<div align="center">

<!-- art:start -->
<p align="center">
<a href="https://extratunnel.ai/?utm_source=github&utm_medium=readme&utm_campaign=shield-android"><picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/hero.svg"><img alt="ExtraTunnel Shield for Android: Calls, texts, links. Checked on your phone. Free, open-source phone security. Checks run on the device. Caller lookup is off by default." src=".github/readme/light/hero.svg" width="100%"></picture></a>
</p>
<!-- art:end -->

**An open-source security app for your phone: it screens calls and texts, blocks phishing and trackers on the device, checks your apps, Wi-Fi and settings, and seals private text before you paste it into an AI.**

<!-- art:start -->
<p align="center">
<a href="https://extratunnel.ai/download?utm_source=github&utm_medium=readme&utm_campaign=shield-android"><picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/btn-download.svg"><img alt="Download for Android" src=".github/readme/light/btn-download.svg" height="44"></picture></a>
<a href="#build-from-source"><picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/btn-source.svg"><img alt="Build from source" src=".github/readme/light/btn-source.svg" height="44"></picture></a>
<a href="https://extratunnel.ai/contact-sales?utm_source=github&utm_medium=readme&utm_campaign=shield-android"><picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/btn-companies.svg"><img alt="For companies" src=".github/readme/light/btn-companies.svg" height="44"></picture></a>
</p>

<p align="center">
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/screens.svg"><img alt="Screenshots: Calls, Unknown callers, with a tip; Texts, Scams flagged, links off; Links, Blocked before they load; AI, Sealed before you ask; DNS shield, Filters on the phone. Sample data." src=".github/readme/light/screens.svg" width="100%"></picture>
</p>
<!-- art:end -->

[![License: AGPL-3.0](https://img.shields.io/badge/license-AGPL--3.0-0c0c0d.svg)](LICENSE)
[![CI](https://github.com/extratunnel/shield-android/actions/workflows/ci.yml/badge.svg)](https://github.com/extratunnel/shield-android/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/extratunnel/shield-android?include_prereleases&label=release&color=ff5a1f)](https://github.com/extratunnel/shield-android/releases)
[![Android 10+](https://img.shields.io/badge/Android-10%2B-0c0c0d.svg)](#build-from-source)

[Download](https://extratunnel.ai/download?utm_source=github&utm_medium=readme&utm_campaign=shield-android) · [Build from source](#build-from-source) · [How it works](#how-it-works) · [What leaves your device](#what-leaves-your-device) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md)

</div>

<!-- readme:h:what-it-does -->
<!-- art:start -->
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-what-it-does.svg"><img alt="What it does: Every way a scam reaches your phone." src=".github/readme/light/h-what-it-does.svg" width="100%"></picture>

<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/features.svg"><img alt="What it does: Calls: A verdict on every call. Caller lookup is optional and off by default.; Texts: Scam and phishing texts are flagged and moved to Blocked.; Protected browser: Phishing pages are stopped before they load.; DNS shield: Filtering and per-app blocking through a local VPN on the phone.; Device checks: Screen lock, updates and risky settings, each with a fix.; Leaked passwords: k-anonymity: 5 of 40 hash characters leave the phone.; AI tab: Which apps reach AI services. Private details sealed on the phone.; Insights: Score, predictions, calls, apps, network and identity in one place.; Law readiness: A readiness map for 16 privacy laws, and what each device needs." src=".github/readme/light/features.svg" width="100%"></picture>
<!-- art:end -->
<a id="what-it-does"></a><!-- art:heading ## What it does -->

ExtraTunnel Shield is one app with a set of shields. Every check runs on the phone, and an account is optional.

| Shield | What it does |
| --- | --- |
| **Calls** | A verdict on every incoming call: spoofed caller IDs, premium-rate numbers and numbers you've blocked. It can be your default phone app, with its own in-call screen |
| **Messages** | Scam and phishing texts go to a Blocked folder with their links switched off. It can be your default SMS app; a notification guard covers chat apps |
| **Browser** | A protected browser that stops listed phishing pages before they load, blocks third-party trackers, keeps incognito tabs in their own profile and checks downloads |
| **DNS shield and firewall** | Blocks listed phishing, malware, scam and tracker domains for every app, on the phone (a local VPN that filters DNS, so your traffic isn't sent to us). Per-app DNS blocking |
| **Wi-Fi and network** | Open or risky Wi-Fi, changed DNS answers, interception of secure connections, unknown devices on your network |
| **Apps** | Risky permissions, where each app came from, screen-sharing warnings |
| **Device health** | Screen lock, encryption, patch level and risky settings, each with a fix |
| **Leaked passwords** | Checks a password against Have I Been Pwned with k-anonymity: only 5 characters of its hash leave the phone |
| **AI** | Which apps talk to which AI services, as the DNS shield sees them. **Seal before you ask**: select text in any app, seal it on the phone, paste the sealed text into an AI, then put the real values back in the answer |
| **Insights and readiness** | A security score, trends, a 7-day forecast, and a readiness map that shows how the phone measures up to the security expectations of 16 privacy laws and frameworks (readiness, not legal advice) |
| **Receipts** | A hash-chained, signed record of what was checked, blocked and sealed |

<p align="center">
<img src="docs/images/android-ai.png" width="200" alt="The AI tab: AI calls on this phone and the Seal before you ask pad">&nbsp;
<img src="docs/images/android-seal.png" width="200" alt="A message sealed on the phone: names and numbers replaced by placeholders before it goes to an AI">&nbsp;
<img src="docs/images/android-laws.png" width="200" alt="Readiness for 16 privacy laws on a world map">
</p>

The screenshots use the app's demo mode, which shows made-up data and is labelled on screen.

<!-- readme:h:install -->
<!-- art:start -->
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-install.svg"><img alt="Install: Get the app." src=".github/readme/light/h-install.svg" width="100%"></picture>
<!-- art:end -->
<a id="install"></a><!-- art:heading ## Install -->

- **Preview builds:** [extratunnel.ai/download](https://extratunnel.ai/download?utm_source=github&utm_medium=readme&utm_campaign=shield-android) (Android 10 or later). Builds are signed by ExtraTunnel; install the APK and allow the permissions each shield asks for.
- **From source:** see [Build from source](#build-from-source). A debug build needs no signing key.

Google Play and F-Droid listings are on the roadmap, not live yet.

<!-- readme:cta -->
<!-- art:start -->
<p>
<a href="https://extratunnel.ai/contact-sales?utm_source=github&utm_medium=readme&utm_campaign=shield-android"><picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/btn-talk.svg"><img alt="Talk to us" src=".github/readme/light/btn-talk.svg" height="44"></picture></a>
<a href="https://extratunnel.ai/get-demo?utm_source=github&utm_medium=readme&utm_campaign=shield-android"><picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/btn-backtest.svg"><img alt="Back-test your files" src=".github/readme/light/btn-backtest.svg" height="44"></picture></a>
</p>
<!-- art:end -->

<!-- readme:h:build-from-source -->
<!-- art:start -->
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-build-from-source.svg"><img alt="Build from source: Read it, build it, run it." src=".github/readme/light/h-build-from-source.svg" width="100%"></picture>
<!-- art:end -->
<a id="build-from-source"></a><!-- art:heading ## Build from source -->

You need **JDK 21** and the **Android SDK** (platform 36). Android Studio has both; or install the command-line tools and set `ANDROID_HOME`.

```sh
git clone https://github.com/extratunnel/shield-android.git
cd shield-android
export JAVA_HOME=/path/to/jdk-21            # macOS: export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export ANDROID_HOME=$HOME/Library/Android/sdk   # or write sdk.dir=... into local.properties
./gradlew test assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew test` runs the unit tests of the app and of the Insights library. `assembleDebug` builds `app-debug.apk` (and the Insights demo app). No signing key is needed: release signing is only set up when `ET_RELEASE_PASSWORD` is in the environment (see [docs/releasing.md](docs/releasing.md)).

Debug builds can show an offline demo mode (Settings), clearly labelled; release builds can't.

<!-- readme:h:how-it-works -->
<!-- art:start -->
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-how-it-works.svg"><img alt="How it works: On the device first." src=".github/readme/light/h-how-it-works.svg" width="100%"></picture>
<!-- art:end -->
<a id="how-it-works"></a><!-- art:heading ## How it works -->

```
                      Your phone
 ┌──────────────────────────────────────────────────────────┐
 │  :app (Kotlin, Jetpack Compose)                           │
 │                                                           │
 │   Calls ─┐   Messages ─┐   Browser ─┐   Apps · Device ─┐  │
 │          ▼             ▼            ▼                  ▼  │
 │   rules engine (scam, call and URL rules, blocklists)     │
 │          │                                                │
 │   DNS shield: a local VpnService that answers DNS         │
 │   and drops listed domains, per app                       │
 │          │                                                │
 │   Seal: on-device detector → placeholders → restore       │
 │          │                                                │
 │   Room database: receipts, verdicts, history              │
 │          ▼                                                │
 │  :insights (Compose library): score, charts, forecast,    │
 │   readiness map                                           │
 └───────────────┬──────────────────────────┬───────────────┘
                 │ optional                 │ optional
                 ▼                          ▼
   api.extratunnel.ai              Your computer (paired by QR)
   blocklist download,             the desktop gateway, for the
   sign-in, caller lookup          AI shield
```

- `app/`: the app. Packages: `shield` (checks and the engine), `guard` (call and notification rules), `scam` (blocklists and scam rules), `browser`, `sms`, `dialer`, `defaults` (default-app roles), `vpn` (the DNS shield), `seal` (on-device sealing), `ai` (AI-call watch), `cloud` (optional sign-in), `data` (Room and receipts), `ui`.
- `insights/`: the Insights and readiness charts as a Compose library with no system access; `insights-demo/` shows it with sample data.
- A bundled blocklist (about 44,000 phishing domains from Phishing.Database, MIT) works offline; updates come from ExtraTunnel Cloud about every 12 hours.

More in [docs/architecture.md](docs/architecture.md).

<!-- readme:h:what-leaves-your-device -->
<!-- art:start -->
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-what-leaves-your-device.svg"><img alt="What leaves your device: Short, specific, and written down." src=".github/readme/light/h-what-leaves-your-device.svg" width="100%"></picture>
<!-- art:end -->
<a id="what-leaves-your-device"></a><!-- art:heading ## What leaves your device -->

The checks of calls, texts, links, apps, networks and settings run on the phone. This is everything the app sends, matching the list in **Settings > Connections this app makes** and the [privacy policy](https://extratunnel.ai/legal/privacy?utm_source=github&utm_medium=readme&utm_campaign=shield-android):

| What | Where to | When |
| --- | --- | --- |
| Your IP address, when fetching the blocklist | `api.extratunnel.ai` | About every 12 hours. Your DNS lookups are matched on the phone and aren't sent |
| Your IP address, during network checks | `www.google.com`, `one.one.one.one`, `api.extratunnel.ai`, and DNS lookups of `one.one.one.one` and `dns.google` | When a Wi-Fi or network check runs, to see whether connections are tampered with |
| DNS questions from your apps | Your network's own DNS servers (Cloudflare `1.1.1.1` and Google `8.8.8.8` if it has none) | While the DNS shield is on. Not through ExtraTunnel |
| The first 5 of 40 characters of a password's SHA-1 hash | Have I Been Pwned (`api.pwnedpasswords.com`) | Only when you tap Check. The password stays on the phone |
| An unknown caller's number | `api.extratunnel.ai` | Only if you turn on **Look up unknown callers** (off by default) |
| Your phone number or email | `api.extratunnel.ai` | Only if you sign in. Sign-in is optional |
| Device model, Android version, app version, a device name and an install ID, plus check results and a score | `api.extratunnel.ai` | Only when signed in, about once an hour. The name is "Android phone" unless you turn on **Use my name for this phone** |
| A number you report, and its category | `api.extratunnel.ai` | Only when you tap Report while signed in |
| The phone's name and model; then the traffic of AI apps and sites, through a proxy setting | Your own computer running ExtraTunnel, paired by QR code | Only while you're connected to a paired computer. Your computer seals prompts before they go on to the AI service; this traffic doesn't pass through ExtraTunnel's servers |
| Sealed text | Wherever you paste it | Only what you choose to paste. Real values stay in the phone's vault |

No analytics or advertising SDKs are in the app. Details and the code behind each row: [docs/privacy.md](docs/privacy.md).

<!-- readme:h:status-and-roadmap -->
<!-- art:start -->
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-status-and-roadmap.svg"><img alt="Status and roadmap: What works today, and what is next." src=".github/readme/light/h-status-and-roadmap.svg" width="100%"></picture>
<!-- art:end -->
<a id="status-and-roadmap"></a><!-- art:heading ## Status and roadmap -->

**Preview (1.3.x).** Built by a small team and released in December 2026.

- **Tested:** unit tests for the rules, the sealer, the score and the Insights library (run in CI on every change), and by hand on emulators and real phones.
- **Not done yet:** an independent security audit; Google Play and F-Droid listings; a `foss` build without the Google Play Services SMS library (needed for F-Droid); breach checks for your own email (needs a breach-data provider); a configurable server address in Settings.
- **Coming:** an iPhone app is planned. The hardware ExtraTunnel Key is in design.

ExtraTunnel lowers risk; it can't remove it. See [CHANGELOG.md](CHANGELOG.md) for what changed in each version.

<!-- readme:h:what-are-we-selling -->
<!-- art:start -->
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-what-are-we-selling.svg"><img alt="What are we selling?: Free apps. Paid help for companies." src=".github/readme/light/h-what-are-we-selling.svg" width="100%"></picture>
<!-- art:end -->
<a id="what-are-we-selling"></a><!-- art:heading ## What are we selling? -->

ExtraTunnel is **open core**, and we'd rather say so plainly:

- **Free:** this app, the desktop app, the browser extension and the benchmark, under the AGPL-3.0. Use them, change them, ship your changes under the same licence.
- **Paid:** [ExtraTunnel Cloud](https://extratunnel.ai/pricing?utm_source=github&utm_medium=readme&utm_campaign=shield-android) for teams (hosted API, console, team policies, fleet reports and support), and a [commercial licence](COMMERCIAL-LICENSE.md) for companies that want to embed ExtraTunnel in a closed product or can't accept the AGPL. The Cloud's code is open too ([extratunnel/cloud](https://github.com/extratunnel/cloud)), so you can run it yourself.

There are no ads, and we don't sell data. Every shield in this app works without an account.

<!-- readme:h:extratunnel-repositories -->
<!-- art:start -->
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-extratunnel-repositories.svg"><img alt="ExtraTunnel repositories: Five repos, one idea." src=".github/readme/light/h-extratunnel-repositories.svg" width="100%"></picture>
<!-- art:end -->
<a id="extratunnel-repositories"></a><!-- art:heading ## ExtraTunnel repositories -->

| Repository | What it is |
| --- | --- |
| **[shield-android](https://github.com/extratunnel/shield-android)** | This app |
| [desktop](https://github.com/extratunnel/desktop) | The Mac and Windows app, and the sealing engine and gateway |
| [browser-extension](https://github.com/extratunnel/browser-extension) | Seals chats in ChatGPT, Claude and Gemini through the desktop gateway |
| [cloud](https://github.com/extratunnel/cloud) | ExtraTunnel Cloud: the API and console on Cloudflare Workers, self-hostable |
| [bench](https://github.com/extratunnel/bench) | The detection benchmark and its held-out data |

<!-- readme:h:contributing -->
<!-- art:start -->
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-contributing.svg"><img alt="Contributing: Help us catch more." src=".github/readme/light/h-contributing.svg" width="100%"></picture>
<!-- art:end -->
<a id="contributing"></a><!-- art:heading ## Contributing -->

Bug reports, new scam rules, country formats, translations and fixes are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md); AI coding agents read [AGENTS.md](AGENTS.md). Before your first pull request is merged you sign the [Contributor Licence Agreement](CLA.md) by replying to the CLA bot: you keep your copyright, and ExtraTunnel may offer your contribution under the AGPL-3.0 and under its commercial licence. Everyone follows the [Code of Conduct](CODE_OF_CONDUCT.md).

<!-- readme:h:security -->
<!-- art:start -->
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-security.svg"><img alt="Security: Found a hole? Tell us privately." src=".github/readme/light/h-security.svg" width="100%"></picture>
<!-- art:end -->
<a id="security"></a><!-- art:heading ## Security -->

Found a vulnerability? Please don't open a public issue. Report it privately through [GitHub](https://github.com/extratunnel/shield-android/security/advisories/new) or email **someet@extratunnel.ai**. We confirm within 3 working days. See [SECURITY.md](SECURITY.md).

<!-- readme:h:license -->
<!-- art:start -->
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-license.svg"><img alt="License: AGPL-3.0, or a commercial licence." src=".github/readme/light/h-license.svg" width="100%"></picture>
<!-- art:end -->
<a id="license"></a><!-- art:heading ## License -->

- **Code:** [GNU Affero General Public License v3.0 only](LICENSE). If you run a changed version as a network service, offer its source to its users.
- **Commercial licence:** for closed products and enterprise terms, see [COMMERCIAL-LICENSE.md](COMMERCIAL-LICENSE.md) or email someet@extratunnel.ai.
- **Docs and screenshots:** [CC BY 4.0](LICENSE-docs).
- **Third-party material** (Phishing.Database, the Inter font, AndroidX and others) keeps its own licence: see [NOTICE](NOTICE).

<!-- readme:h:trademarks-and-forks -->
<!-- art:start -->
<picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/h-trademarks-and-forks.svg"><img alt="Trademarks and forks: Fork the code, not the name." src=".github/readme/light/h-trademarks-and-forks.svg" width="100%"></picture>
<!-- art:end -->
<a id="trademarks-and-forks"></a><!-- art:heading ## Trademarks and forks -->

Forks are welcome. "ExtraTunnel", the logo and the app icons are trademarks and aren't covered by the licences above, so **a fork you distribute needs its own name, icon and application ID**, and should point at its own servers (`API_BASE` in `app/build.gradle.kts`). [CONTRIBUTING.md](CONTRIBUTING.md#forks-and-rebranding) lists the places to change, and [TRADEMARKS.md](TRADEMARKS.md) has the full policy. "Based on ExtraTunnel" is fine.

<!-- readme:footer -->
<!-- art:start -->
<a href="https://extratunnel.ai/?utm_source=github&utm_medium=readme&utm_campaign=shield-android"><picture><source media="(prefers-color-scheme: dark)" srcset=".github/readme/dark/footer.svg"><img alt="ExtraTunnel. Calls, texts, links. Checked on your phone. extratunnel.ai" src=".github/readme/light/footer.svg" width="100%"></picture></a>
<!-- art:end -->
