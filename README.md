# Tally

A small, private budgeting app for Android. Everything lives on your phone: no account,
no server, no bank linking. You tell it what you earned and spent, it tells you what is
safe to spend today.

Built for personal use on a Pixel and installed over USB. No Play Store, no fees.

## What it does (phase 1)

- **Home.** Safe-to-spend-today, month progress, income / spent / left, and a quick-add
  bar that understands lines like `coffee 6.50`, `got paid 2400`, `uber 14 yesterday` and
  `can I spend 80 on shoes?`
- **Activity.** Every transaction by month, grouped by day, with add / edit / delete.
- **Subscriptions.** Recurring charges with next due date, billing cycle, cancel-by date
  and a monthly-commitment total. Charges are posted to the ledger automatically on the
  due date.
- **Chat.** Same quick-add brain in a conversation. An LLM provider slots in here in phase 2.
- **Settings.** Monthly budget *or* savings goal (same math, two views), rollover, and a
  biometric lock.
- **Backup.** Android auto backup is enabled for the database and settings, and only when
  the device can encrypt it end to end.

All budget arithmetic is deterministic code in `BudgetMath.kt`. The AI, once added, only
phrases answers and parses input; it never computes your numbers.

## Roadmap

| Phase | Scope |
|---|---|
| 1 | Ledger, plan, subscriptions, biometric lock, backup *(this release)* |
| 2 | Pluggable AI providers (Gemini, Anthropic, OpenAI-compatible) with structured actions |
| 3 | Receipt capture: on-device OCR, then the model extracts merchant / total / items |
| 4 | Quiet notifications for due subscriptions and periodic budget nudges; home-screen widget |
| 5 | Recurring-charge detection, CSV export, GitHub release pipeline |

## Build

Requirements: JDK 17 and the Android SDK (platform 35). The easiest way to get both is
[Android Studio](https://developer.android.com/studio), which is free.

```
git clone <this repo>
cd Tally
./gradlew assembleDebug        # or open the folder in Android Studio and press Run
```

The first build downloads Gradle and dependencies; expect a few minutes.

## Install on your phone

1. On the phone: Settings → About phone → tap **Build number** seven times, then
   Settings → System → Developer options → enable **USB debugging**.
2. Plug in the cable and accept the "Allow USB debugging" prompt on the phone.
3. `adb install app/build/outputs/apk/debug/app-debug.apk` (or press Run in Android Studio).
4. Turn USB debugging off again when you are done.

For day-to-day use build the **release** variant instead: it is smaller, not debuggable,
and is what auto backup restores to on a new phone. That needs a signing key once:

```
keytool -genkeypair -v -keystore tally-release.jks -alias tally -keyalg RSA -keysize 4096 -validity 10000
cp keystore.properties.example keystore.properties   # then fill it in
./gradlew assembleRelease
adb install app/build/outputs/apk/release/app-release.apk
```

`keystore.properties` and `*.jks` are git-ignored. Back the keystore up somewhere safe; a
lost key means a future build cannot update the installed app.

## Privacy and security

- Data is stored in the app's private sandbox, which Android encrypts at rest.
- Optional biometric / screen-lock gate on launch.
- No network permission in phase 1. Phase 2 adds it only for the AI provider you configure,
  and API keys will be stored in the Android Keystore, never in files or the repository.
- Cloud backup is refused by the manifest rules unless the device supports end-to-end
  encrypted backup.

Tally is a personal tool, not a financial adviser. Check anything important against your
bank.

## License

MIT. See `LICENSE`.
