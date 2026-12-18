# ExtraTunnel for Android: permissions and Google Play declarations

Why each sensitive permission is in `app/src/main/AndroidManifest.xml`, and what to declare in the Play Console.
Other shields (VPN, QUERY_ALL_PACKAGES, usage access, location for Wi-Fi checks) belong in their own sections here.

## Default apps: ExtraTunnel Browser, Messages and Phone

The person can make ExtraTunnel the system **browser**, **SMS app** and **phone app** (Settings, or the
"Set as default" pills in Shields > Protected default apps, which use `RoleManager.createRequestRoleIntent`).
Code: `ai.extratunnel.phone.defaults`, `.browser`, `.sms`, `.dialer`.

### Permissions added

| Permission | Used by | Why |
|---|---|---|
| `READ_SMS`, `SEND_SMS`, `RECEIVE_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH` | Messages | Show conversations, send texts, receive texts and MMS notifications. Granted with the SMS role. |
| `READ_CONTACTS` | Messages, Phone | Names instead of numbers; a contact counts as "Verified" and lowers a text's scam score. |
| `CALL_PHONE` | Phone | Place calls from the keypad, recents and contacts (`TelecomManager.placeCall`). |
| `READ_CALL_LOG`, `WRITE_CALL_LOG` | Phone | Recents with a verdict on each number. Granted with the dialer role. |
| `READ_PHONE_STATE` | Phone, Messages | Which SIM a text or call is on. |
| `USE_FULL_SCREEN_INTENT` | Phone | The incoming-call screen over the lock screen. |

Components with system permissions (only Android can call them): `SmsDeliverReceiver` (`BROADCAST_SMS`),
`MmsReceiver` (`BROADCAST_WAP_PUSH`), `RespondService` (`SEND_RESPOND_VIA_MESSAGE`), `EtInCallService`
(`BIND_INCALL_SERVICE`, with `android.telecom.IN_CALL_SERVICE_UI`). The browser needs no new permission.

### Play declarations

- **SMS and Call Log permissions form.** Play allows SMS and Call Log permissions for an app that is, or asks to
  be, the **default SMS handler** or the **default Phone handler**. That is ExtraTunnel's core use for these
  permissions here: declare "Default SMS handler" and "Default Phone handler". The app only reads SMS and the
  call log while it holds the matching role; when it doesn't, it shows the "Set as default" card and nothing else.
  The existing call shield keeps using `CallScreeningService` (no Call Log permission) when ExtraTunnel is not
  the default phone app, and the message shield keeps using notification access.
- **Full-screen intent (Android 14+).** Declare "Calling" as the use of `USE_FULL_SCREEN_INTENT` (incoming calls
  for the default phone app). Play grants it to calling apps.
- **Contacts.** Disclose in the Data safety form: contacts are read on the phone to show names and to mark known
  callers; they never leave the phone.
- **Prominent disclosure.** The default-app cards say what each role does in one line before the system dialog.

### What leaves the phone

Nothing from texts, calls or browsing, except:
- **Report scam** (Messages or Block & report on a call) sends the sender's number and the word "scam" to
  `POST /v1/intel/number/report`. The person taps it; it is never automatic.
- **Number lookup** for an incoming call from a number that isn't a contact: `GET /v1/intel/number/{e164}`
  (the number only, 2.5 s timeout; the call is never delayed for it).
- The browser loads the pages the person opens. Its phishing and tracker checks run on the phone against the
  bundled lists and the `/v1/intel/domains` feed.

Message text, the call log, contacts and browsing history stay on the phone. Each block writes a signed,
hash-chained receipt on the phone (the existing receipts store).

### Honest limits

- **MMS:** ExtraTunnel Messages stores an incoming MMS notification in the system provider and says "MMS
  received: open it in your previous app". It does not download picture messages itself yet. Pictures already
  in the provider (received by the earlier app) are shown.
- **Incognito:** on WebView 123+ incognito tabs run in their own WebView profile, which is deleted when the last
  incognito tab closes. On older WebView they run without cache or DOM storage, and only session cookies are
  cleared on close.
- **Screen-sharing warning during calls** needs usage access (granted in Settings) to see that AnyDesk,
  TeamViewer and similar apps are running.

## AI on this phone: AI calls, sealing, and "This phone"

The AI tab works without a computer. Pairing with ExtraTunnel on a computer ("Also protect your computer") is
optional. Code: `ai.extratunnel.phone.ai` (AI service list, AI call log), `.seal` (detectors, sealer, vault,
`SealActivity`), `ui/screens/AiTab.kt`, `ui/screens/ThisPhone.kt`, `shield/PhoneInfo.kt`.

### Permissions and components added

| Permission or component | Used by | Why |
|---|---|---|
| `READ_PHONE_NUMBERS` | This phone (Settings > This phone, Device shield) | Show the phone number of each SIM (`SubscriptionManager.getPhoneNumber`). Asked only when the person taps "Allow phone numbers" on that screen, after a line that says why. |
| `READ_PHONE_STATE` (already declared) | This phone | Per-SIM carrier, country and data network type. Asked together with the above, at the same moment. |
| `ACCESS_FINE_LOCATION` (already declared) | This phone | Android only gives the Wi-Fi name and router address to apps with location. Asked on "Allow location". |
| `SealActivity` with `ACTION_PROCESS_TEXT` ("Seal with ExtraTunnel"), alias `RestoreText` ("Restore with ExtraTunnel") | Text selection menu in any app | Seal the selected text in place (when the field is editable) or show the sealed text with Copy; restore stand-ins in an answer. No permission needed. |
| alias `SealShare` with `ACTION_SEND text/*` ("Seal & share") | Share sheet | Seal shared text or a small plain-text file, then open the system share sheet with the sealed text. No permission needed. |
| `<queries>` for ChatGPT, Claude, Gemini, Copilot, Perplexity, DeepSeek, Le Chat, Grok, Character.ai apps | AI tab "Open in" | Open the installed AI app with the sealed text; otherwise the website. |

IMEI, serial number and the Wi-Fi MAC address are not read: Android does not give them to regular apps. The
"This phone" screen says so and offers the person's own ways to see them (dial `*#06#`, Settings > About phone).

### Play declarations

- **Phone numbers.** Disclose in the Data safety form under "Personal info > Phone number": collected? No (it is
  read and shown on the phone, not sent). It appears in "Export as text" only when the person exports and picks
  where to send it.
- **Device or other IDs.** The Android ID is shown on "This phone" and is not sent anywhere by this feature.
- **App activity > Other actions (AI calls).** The AI tab records which app looked up which AI service and when,
  from the DNS shield's own lookups (the VPN is DNS-only). Stored in the on-phone database for 30 days, then
  deleted. Not sent. It does not see what was typed or answered.
- **Sealed details.** The originals behind stand-ins are kept in `seal_vault.bin`, encrypted with an AES-GCM key
  held in Android Keystore, so answers can be restored. Not sent; "Forget them" in the AI tab deletes the vault.
  The app sets `allowBackup="false"`, so the vault (and the AI call log) are not in device backups; the Keystore
  key cannot be exported either.
- **VPN service declaration.** Unchanged in kind: the DNS shield now also labels lookups that go to AI services.
  Mention it in the VpnService declaration text ("shows which apps reach AI services").

### Honest limits

- AI calls are seen from DNS lookups: a cached lookup, Private DNS set to a provider, or an app with its own DNS
  can hide a call. Lookups by the same app for the same service within a minute count as one call.
- Detection is pattern-based (with checksums for cards, IBAN, Aadhaar, SSN rules, PAN shape). It can miss
  details written in unusual ways, and names are found only next to labels like "Name:" or greetings.
- `READ_PHONE_NUMBERS` can return an empty number: many carriers do not write it to the SIM.
