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
- **Chat.** A persisted conversation with the assistant. Offline it understands short
  phrases; with an AI provider connected it understands anything, and can log expenses and
  income, answer "can I afford X", set a budget or savings goal, and add subscriptions.
  Every reply that writes to the ledger has a one-tap Undo.
- **Receipts.** Camera button on Home, or the small camera button on Activity. The system
  camera takes the photo (no camera permission needed), on-device text recognition reads
  it, and the AI (or the offline parser without a key) extracts merchant, total, date,
  category and line items. You check a review sheet before anything is saved. The photo
  is deleted after reading; the items go into the transaction note.
- **Notes.** Sticky notes that know about money. A note can be a task, a checklist, a timed
  reminder, or a planned payment. Type “call dentist tomorrow 3pm” on Home and it
  becomes a note with a reminder; “pay plumber $120 friday” is earmarked against the
  budget until you tick it, and ticking it offers to log the expense. Repeating notes roll
  forward. Photograph a handwritten list to turn it into a checklist. Long-press the app icon
  for a new note.
- **Your day.** A Today card on Home with overdue and due notes plus today's charges, a
  “Your day” sheet the first time you open the app each day when something is due,
  and an optional one-line morning notification.
- **Check-in card.** The periodic financial guidance, always on Home: where the month stands
  in plain words, plus the latest one-line AI tip with a button for a fresh one.
- **Quiet notifications.** Subscription reminders a few days before each charge, cancel-by
  reminders, and a budget check-in every few days between 9am and 9pm. Both channels are
  low importance: a status-bar icon, no pop-up, no sound. A background job runs every six
  hours to post due charges and send these without the app being opened.
- **Widget.** A home-screen card with today's safe-to-spend, refreshed when you leave the
  app and by the background job.
- **Looks recurring.** The Subs tab suggests expenses that repeat at a steady interval and
  amount and are not tracked yet; one tap turns a suggestion into a subscription.
- **Export.** Transactions and subscriptions as CSV through the share sheet.
- **AI cost.** Token usage per model and an estimated dollar cost for the month, shown in
  Settings and on the Chat chip. Anthropic prices are built in; others are typed in from
  the provider's pricing page.
- **Settings.** Monthly budget *or* savings goal (same math, two views), rollover, and a
  biometric lock.
- **Backup.** Android auto backup is enabled for the database and settings, and only when
  the device can encrypt it end to end.

All budget arithmetic is deterministic code in `BudgetMath.kt`. The AI, once added, only
phrases answers and parses input; it never computes your numbers.

## Roadmap

| Phase | Scope |
|---|---|
| 1 | Ledger, plan, subscriptions, biometric lock, backup *(done)* |
| 2 | Pluggable AI providers (Gemini, Anthropic, OpenAI-compatible) with structured actions *(done)* |
| 3 | Receipt capture: on-device OCR, then the model extracts merchant / total / items *(done)* |
| 4 | Quiet notifications for due subscriptions and periodic budget check-ins; home-screen widget *(done)* |
| 5 | Recurring-charge detection, CSV export, GitHub release pipeline *(done)* |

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

Debug and release are separate apps (`app.tally.debug` labelled "Tally (debug)" and
`app.tally`), with separate data. Use the release one day to day.

## Releases on GitHub

Two workflows under `.github/workflows`:

- **Build** runs on every push and pull request and uploads a debug APK as an artifact.
- **Release** runs when you push a tag like `v0.5.0`, builds the release APK and attaches
  it to a GitHub Release. Add the four secrets named at the top of `release.yml` and the
  APK is signed with your key; without them it is unsigned.

## AI assistant (bring your own key)

Settings → AI assistant. Pick a provider, paste a key, choose a model from the dropdown,
tap **Test connection**.

Model names change too often to ship in an app, so the dropdown is filled from the
provider's own models endpoint using your key. If the saved model is no longer listed, the
app picks a sensible one (a flash / opus / mini model). You can still type any id.

| Provider | Notes |
|---|---|
| Gemini | Key from Google AI Studio. The free tier is enough for one person. |
| Anthropic | Key from the Anthropic Console. Server-side fallback is enabled on models that support it. |
| OpenAI-compatible | Any `chat/completions` endpoint over HTTPS: OpenAI, OpenRouter, Groq, Mistral, a tunnelled Ollama. Set the endpoint field. |

How a message is handled:

1. The app builds a compact summary: budget, spent, remaining, safe-to-spend, the last
   eight transaction titles, upcoming subscriptions, and the category list.
2. The model returns a JSON object: a short reply plus a list of actions
   (`add_expense`, `add_income`, `can_afford`, `set_budget`, `set_savings_goal`,
   `add_subscription`).
3. The app executes the actions itself and appends the exact figures. The model never
   computes a total or a verdict, and never sees the full database.
4. If the call fails for any reason, the offline parser answers instead and says why.

A monthly token cap in Settings stops calls once reached. Usage for the month is shown
next to it.

## First run

Three short screens: your first name (the only required field), optional monthly income and
a budget or savings goal, and the biometric lock and notification permission. Everything
except the name can be skipped and changed later in Settings.

## Privacy and security

Full write-up in [SECURITY.md](SECURITY.md). In short:

- Data is stored in the app's private sandbox, which Android encrypts at rest.
- Optional biometric / screen-lock gate on launch.
- Receipt photos never leave the phone: text recognition runs on-device through Google Play
  services, and only the recognised text is sent to your AI provider, if one is set.
- The only network use is the AI provider you configure. API keys are encrypted with a
  hardware-backed Android Keystore key and kept in a preferences file that the backup rules
  exclude, so a key never leaves the phone and is never in the repository.
- Only `https://` endpoints are accepted.
- Cloud backup is refused by the manifest rules unless the device supports end-to-end
  encrypted backup.

Tally is a personal tool, not a financial adviser. Check anything important against your
bank.

## License

MIT. See `LICENSE`.
