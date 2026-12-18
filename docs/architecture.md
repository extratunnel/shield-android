# Architecture

ExtraTunnel Shield is a single Android app (`:app`) plus a chart library (`:insights`) and a small demo app for that library (`:insights-demo`). It's written in Kotlin with Jetpack Compose, targets Android 16 (API 36) and runs on Android 10 (API 29) or later. It has no HTTP library and no analytics SDK: network calls use `HttpURLConnection` and `org.json`.

## Modules

| Module | What it is | Depends on |
| --- | --- | --- |
| `:app` | The app: shields, engine, storage, UI | `:insights`, AndroidX (Compose, Room, WorkManager, CameraX, WebKit), ZXing, libphonenumber, Play Services SMS retriever |
| `:insights` | Score, trends, forecast and readiness charts as Compose components. Pure UI: no permissions, no network, no storage | AndroidX Compose |
| `:insights-demo` | Shows `:insights` with sample data, for development | `:insights` |

## Packages in `:app`

All under `app/src/main/java/ai/extratunnel/phone/`.

| Package | Responsibility |
| --- | --- |
| `shield` | `Shield` holds the app state and runs the checks: `Checks`, `DeviceProbe` (device health), `AppScanner` (risky apps), `NetProbe` (Wi-Fi and network tampering), `LanScan` (devices on your network), `DataUsage`, `Alerts`, `Demo` (debug and demo builds only) |
| `guard` | `CallGuard` (a `CallScreeningService`), `CallRules` (spoofing, premium-rate and blocked numbers), `NotifGuard` (scam notifications from chat apps) |
| `scam` | `Blocklist` (the bundled and downloaded domain lists), `ScamRules` (text scoring), `Upi` (payment QR and payee checks) |
| `browser` | The protected browser on the system WebView: `UrlGuard` (safe-link check and HTTPS upgrade), tracker blocking, downloads |
| `sms`, `dialer`, `defaults` | ExtraTunnel Messages and Phone, and the `RoleManager` flow for default apps |
| `vpn` | `TunnelService`, a local `VpnService` that answers DNS for every app and drops listed domains (`Dns`), plus the Quick Settings tile |
| `seal` | On-device sealing: `Detect` finds names, numbers and IDs, `Sealer` swaps them for placeholders and back, `SealStore` keeps the real values on the phone, `SealActivity` is the text-selection entry point |
| `ai` | `AiWatch` and `AiServices`: which apps talk to which AI services, from the DNS shield's view |
| `core` | The engine for pairing with a computer (`PhoneApi`, `LanHttp`, `PacUrl`), and the shared status types |
| `cloud` | `CloudApi` and `Auth`: optional sign-in, the intel feeds, number reports, the password range check |
| `data` | Room database (`ShieldDb`) and `Receipts`: a SHA-256 hash chain of events, each receipt signed with a key in the Android Keystore (Ed25519 from Android 13, ECDSA P-256 before) |
| `work` | `IntelWorker` (blocklist update about every 12 hours) and the daily scan, on WorkManager |
| `ui` | Compose screens and theme |

## Data flow of a check

```
 event (incoming call, text, page load, DNS query, timer)
        │
        ▼
 rules on the phone (CallRules, ScamRules, Blocklist, UrlGuard, Checks)
        │                         └── optional: caller lookup (off by default)
        ▼
 verdict ──► action (block, warn, label, allow)
        │
        ▼
 receipt (hash-chained, signed) in Room ──► Insights score and charts
        │
        └── only when signed in: check results and score to your account
```

## The DNS shield

`TunnelService` sets up a VPN interface that only carries DNS: the phone's DNS server is pointed at the interface, and other traffic doesn't enter it. Each query is matched on the phone against the bundled Phishing.Database list, the list downloaded from ExtraTunnel Cloud and your own blocks. A blocked name gets an NXDOMAIN answer; anything else is forwarded to the network's own DNS servers (Cloudflare and Google as a fallback). Per-app blocking finds the app that sent each query (`getConnectionOwnerUid`). Because only one VPN can run at a time on Android, the shield is off while another VPN app is active.

## Pairing with a computer

The desktop app shows a QR code. The phone scans it (`PairLink`), calls `/phone/v1/pair` on the computer over the local network (`LanHttp` refuses any address that isn't private) and stores a token. While connected, the phone uses a proxy auto-config file from the computer, so traffic to AI services goes through the computer's gateway, which seals prompts and puts the values back in replies. The gateway's own certificate authority is installed by the user, following Android's steps.

## Builds

| Build type | Use | Notes |
| --- | --- | --- |
| `debug` | Development | Demo mode available in Settings |
| `demo` | Screenshots and store review | A release build with the `.demo` application ID suffix: not debuggable, demo mode available |
| `release` | Published builds | Minified; signed only when `ET_RELEASE_PASSWORD` is set (see [releasing.md](releasing.md)) |

`API_BASE` in `app/build.gradle.kts` sets the ExtraTunnel Cloud address. The Cloud is open source too ([extratunnel/cloud](https://github.com/extratunnel/cloud)), so a fork can point the app at its own.
