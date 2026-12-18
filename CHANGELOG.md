# Changelog

All notable changes to ExtraTunnel Shield for Android. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow the app's `versionName`.

## [Unreleased]

- First public release of the source, as its own repository.

## [1.3.2] - 2026-12-18

### Added
- **Start without an account**: the first screen offers it, and phone sign-in is optional.
- Settings lists every connection the app makes (**Connections this app makes**).
- A `demo` build type (`.demo` suffix, not debuggable) for screenshots and store review.
- Unit tests for the call rules, the caller-lookup switch, the local-network client and the score.

### Changed
- Caller lookup is a setting, off by default: unknown numbers go to ExtraTunnel only when it's on. Number reports are sent only when you're signed in.
- Premium-rate rules use the real premium ranges (`+979`, `+881` to `+883`, `+1900`, `+449`, `+49900`, `+611900`); "international number you haven't called" now uses the call log.
- Cleartext traffic is allowed only to `localhost` and `.local`/`.lan` names, with a small local-network client for the paired computer.
- Extra launcher icons appear only while their default-app role is held.
- Wording: "law readiness", not compliance; "Looks good so far" while some checks are still unknown; per-app DNS blocking is named for what it does. Country-neutral demo data and ID labels.

### Removed
- The bundled tracker list (StevenBlack's unified hosts), because some of its sources don't allow commercial redistribution. Trackers now come only from the ExtraTunnel Cloud feed. The bundled Phishing.Database list (MIT) is credited in `NOTICE`, and its licence ships in the app.

## [1.3.1] - 2026-12-18

### Fixed
- Sealing on the phone.
- The Inter font is included in release builds.

## [1.3.0] - 2026-12-17

### Added
- **AI tab**: which apps talk to which AI services, as the DNS shield sees them.
- **Seal before you ask**: seal selected text on the phone, then put the real values back in the AI's answer.
- **This phone**: a page for the device itself.
- Insights in two steps: the overview first, the details on tap.

## [1.2.0] - 2026-12-17

### Added
- **Protected default apps**, each optional:
  - **ExtraTunnel Browser** on the system WebView: a safe-link check before every page (blocklists, look-alike and punycode names, newly seen domains) with a warning page and a receipt for each block; HTTPS-only with a warning page; third-party tracker blocking with a count per page; third-party cookies off; incognito in its own profile; a check of downloaded APKs; a UPI payee check.
  - **ExtraTunnel Messages** as the default SMS app: every text through the scam rules and blocklists, scams to a Blocked folder with a banner, links off until tapped twice, a warning chip on one-time codes, report a number, reply and mark-read actions.
  - **ExtraTunnel Phone** as the default phone app: an in-call screen with a verdict chip, a full-screen incoming-call notification with Block and report, keypad, recents with verdicts, contacts, and a screen-sharing warning during calls.
- Insights version 2.

## [1.0.0] - 2026-12-17

### Added
- First signed build of **ExtraTunnel Shield**: 12 shields on one engine. Call screening, a scam message and notification guard, safe links and payment QR checks, risky apps, device health, Wi-Fi and local-network checks, a DNS shield and per-app firewall in one local VPN service, identity breach checks, the AI shield, hash-chained signed receipts, optional phone and email sign-in with a debug-only demo mode, and the Insights and readiness tabs from the `:insights` library.

[Unreleased]: https://github.com/extratunnel/shield-android/compare/v1.3.2...HEAD
[1.3.2]: https://github.com/extratunnel/shield-android/releases/tag/v1.3.2
[1.3.1]: https://extratunnel.ai/changelog?utm_source=github&utm_medium=readme&utm_campaign=shield-android
[1.3.0]: https://extratunnel.ai/changelog?utm_source=github&utm_medium=readme&utm_campaign=shield-android
[1.2.0]: https://extratunnel.ai/changelog?utm_source=github&utm_medium=readme&utm_campaign=shield-android
[1.0.0]: https://extratunnel.ai/changelog?utm_source=github&utm_medium=readme&utm_campaign=shield-android
