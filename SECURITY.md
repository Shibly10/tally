# Security and privacy

Tally is a single-user app with no server of its own. This page says what it stores, where
it sends data, and what it deliberately does not do. Last reviewed 2026-12-10.

## What lives where

| Data | Where | Backed up? |
|---|---|---|
| Transactions, plans, subscriptions, notes, chat history | Room database in the app's private storage (`tally.db`), encrypted at rest by Android file-based encryption | Yes, Android auto backup, only when the device supports end-to-end encryption |
| Settings, usage counters, your name | `tally_settings.xml` in private storage | Yes, same rules |
| AI provider API keys | Encrypted with an AES-256-GCM key held in the Android Keystore (hardware-backed on Pixels); ciphertext in `tally_secrets.xml` | **No.** The backup rules are include-only and do not list this file |
| Receipt photos | A private cache file while being read, deleted immediately after | No |
| CSV exports | Private cache, replaced on the next export, shared only through the system share sheet | No |

## Network

- The only network use is the AI provider you configure. With no key saved, the app makes
  no requests at all.
- Endpoints must be `https://`. Plain HTTP is rejected in code and blocked by the platform
  (no `usesCleartextTraffic`).
- Keys are sent in request headers, never in URLs.
- What a provider sees: your message, a compact summary (budget, spent, remaining,
  safe-to-spend, the last eight transaction titles, upcoming subscriptions, open note titles)
  and, for receipts, the recognised text. Never the full database, never your name, never
  a photo.
- Model lists are fetched from the provider with the same key.

## What the model is allowed to do

The model returns a JSON object of proposed actions. The app validates each one (known
type, positive amount, closed category list) and executes it itself. The model never
performs arithmetic that reaches the ledger, and every write it causes gets a one-tap undo
in the reply. A misbehaving provider can therefore insert wrong entries, but cannot read
beyond the summary or reach anything else on the device.

## On-device protections

- Optional biometric or screen-lock gate on launch, re-locking whenever the app leaves the
  foreground. While it is on, the window is flagged secure so screenshots and the recents
  thumbnail show nothing.
- The lock is suspended for up to four minutes while the system camera or photo picker is
  open for a receipt, so the result is not lost.
- Debug builds use a separate package (`app.tally.debug`) with separate data.

## Permissions

| Permission | Why |
|---|---|
| `INTERNET` | AI provider calls only |
| `USE_BIOMETRIC` | The optional lock |
| `POST_NOTIFICATIONS` | Reminders, the morning summary and check-ins |
| `RECEIVE_BOOT_COMPLETED` | Re-set note reminder alarms after a reboot |

No camera, storage, contacts, location or SMS permissions. Photos come through the system
camera app and photo picker.

## Components

| Component | Exported | Notes |
|---|---|---|
| `MainActivity` | yes | Launcher. Reads one string extra to decide which tab to open |
| `SafeToSpendWidget` | yes | Required by the widget framework; only handles widget updates |
| `BootReceiver` | yes | Restricted to the system's `RECEIVE_BOOT_COMPLETED` permission |
| `ReminderReceiver` | no | Alarms and notification buttons |
| `FileProvider` | no | Grants per-URI read access to the camera app and the share target |

## Build and release

- Release builds are minified and signed with a key that is never in the repository.
- GitHub Actions can sign releases from repository secrets; the key material is written
  only to the runner's working directory and deleted at the end of the job.
- Dependencies come from Google's Maven repository and Maven Central only.

## Reporting

This is a personal project. Open an issue describing the problem; please do not include
your own ledger data or API keys in it.
