# Privacy and data flows

This page lists every connection the app makes, what it sends, and the code that makes it. It matches **Settings > Connections this app makes** in the app (`PrivacyCard` in `app/src/main/java/ai/extratunnel/phone/ui/screens/Misc.kt`) and the [privacy policy](https://extratunnel.ai/legal/privacy?utm_source=github&utm_medium=readme&utm_campaign=shield-android). If you find a connection that isn't listed here, please [report it](../SECURITY.md): we treat it as a bug.

## On the phone only

These are read and judged on the phone, and aren't sent anywhere by the app: your messages and notifications, your call log and contacts, the list of installed apps, your browsing, your DNS lookups, Wi-Fi and network details, device settings, and the real values behind sealed text. Receipts and history are kept in the app's own Room database and are deleted when you uninstall the app.

## Connections

| Connection | What is sent | When | Code (under `app/src/main/java/ai/extratunnel/phone/`) |
| --- | --- | --- | --- |
| Blocklist update, `GET api.extratunnel.ai/v1/intel/domains` | Your IP address and the version of the list you have | About every 12 hours (WorkManager, on any network) | `work/IntelWorker.kt`, `cloud/CloudApi.kt` (`domains`) |
| Network checks: HTTPS to `www.google.com`, `one.one.one.one`, `api.extratunnel.ai`; DNS lookups of `one.one.one.one` and `dns.google` | Your IP address; ordinary HTTPS and DNS requests | When a Wi-Fi or network check runs, to compare certificates and DNS answers with what's expected | `shield/NetProbe.kt` |
| DNS shield upstream | The DNS questions of your apps that aren't blocked | While the DNS shield is on. They go to your network's DNS servers, or Cloudflare `1.1.1.1` and Google `8.8.8.8` if it has none; not to ExtraTunnel | `vpn/TunnelService.kt` |
| Password check, `api.pwnedpasswords.com/range/<5 characters>` | The first 5 of the 40 hexadecimal characters of the password's SHA-1 hash (k-anonymity). The password and the rest of the hash stay on the phone | Only when you tap Check | `cloud/CloudApi.kt` |
| Caller lookup, `GET api.extratunnel.ai/v1/intel/number/<number>` | The caller's number | Only if you turn on **Look up unknown callers** (off by default), and not for your contacts | `guard/CallGuard.kt`, `dialer/CallHub.kt`, `CallerLookup` in `guard/CallRules.kt` |
| Sign-in, `api.extratunnel.ai/v1/auth/*` | Your phone number, then a one-time code; then your name and email, and the email code | Only if you choose to sign in | `cloud/CloudApi.kt`, `cloud/Auth.kt` |
| Device registration and posture, `api.extratunnel.ai/v1/devices` | Platform, device model, Android version, app version, a device name ("Android phone" unless you turn on **Use my name for this phone**) and a random install ID; then the result of each check (for example `screen_lock: ok`) and the score | Only when signed in: at sign-in, then about once an hour | `shield/Shield.kt`, `cloud/CloudApi.kt` (`registerDevice`, `posture`) |
| Number report, `POST api.extratunnel.ai/v1/intel/number/report` | The number and the category you chose | Only when you tap Report while signed in | `cloud/CloudApi.kt` (`reportNumber`) |
| Account deletion, `DELETE api.extratunnel.ai/v1/me` | Your sign-in token | When you tap Delete account | `cloud/CloudApi.kt` (`deleteMe`) |
| Your own computer, `/phone/v1/*` on the address in the pairing QR code | When pairing: the phone's name and model. While connected: the traffic of AI apps and sites, through a proxy auto-config file | Only after you pair with a computer running ExtraTunnel, and only while connected. Local-network addresses only, unless you pair with a computer elsewhere over HTTPS | `core/PhoneApi.kt`, `core/LanHttp.kt`, `core/Engine.kt` |
| Browser | The pages you open, as any browser does. Third-party trackers on the blocklist are blocked | When you use ExtraTunnel Browser | `browser/` |

All `api.extratunnel.ai` connections go to [ExtraTunnel Cloud](https://github.com/extratunnel/cloud), which runs on Cloudflare. The server's own data handling, retention and subprocessors are in the [privacy policy](https://extratunnel.ai/legal/privacy?utm_source=github&utm_medium=readme&utm_campaign=shield-android).

## Not in the app

- No email breach check yet. `CloudApi.breaches` exists for it, but the app doesn't call it in this version.

- No analytics, crash-reporting or advertising SDKs. Google Play Services is used only for the SMS Retriever API, which reads the one-time sign-in code without the SMS permission.
- No upload of messages, contacts, call logs, app lists, files or browsing history.
- No background location. Location permission is asked only where Android requires it to read the Wi-Fi network name.

## Permissions

Why each sensitive permission is requested, and how it's declared to Google Play, is in [play-policy.md](play-policy.md).

## Keeping this page true

A pull request that adds a network call updates, in the same change: this page, the README's "What leaves your device" table, and the list in `PrivacyCard`. Reviewers check all three.
