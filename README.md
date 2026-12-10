# Tally

**An AI-powered expense tracker and sticky-note app for Android, private by design.** Tell it
what you earned and spent, ask whether you can afford something, photograph a receipt,
scribble a note with a reminder. It answers with exact numbers and keeps everything on your
phone.

**Works with any AI provider, including the free ones.** Paste a Google AI Studio key for
Gemini's free tier, an Anthropic key, or any OpenAI-compatible endpoint, and Tally understands
whatever you type. With no key at all it still works, with a simpler offline parser. There is
no Tally account, no subscription, and no server in between you and the provider you chose.

Built for one person's Pixel, installed over USB, no Play Store, no fees. Shared here in case
it's useful to you too.

## How to use it

1. **Install it** (see below), open it, and answer three screens: your first name, optional
   income and a budget or savings goal, and whether to lock the app and allow notifications.
2. **Connect an AI, if you want one.** Settings (gear on Home) → AI assistant → pick a
   provider, paste your key, choose a model from the dropdown, tap Test connection. Gemini's
   free tier is enough for daily use. Skip this and the app still works offline.
3. **Set the month's plan** on Home if you skipped it: a budget, or a savings goal with your
   expected income. The big number, safe to spend today, appears straight away.
4. **Log as you go**, in the bar on Home or on the Chat tab, in plain words:
   - `coffee 6.50` logs an expense; `got paid 2400` logs income.
   - `can I spend 80 on shoes?` gets a yes, a tight, or a no, with the numbers.
   - `call dentist tomorrow 3pm` makes a note with a reminder that rings.
   - `pay rent 1200 on the 15th` makes a note whose amount is earmarked against the budget.
   - `done dentist` ticks the note; `I paid the plumber` ticks it and logs the expense.
   - `how am I doing?` gets a summary of the month and today's notes.
5. **Receipts:** the camera button on Home, photograph it, check the review sheet, save.
6. **Subscriptions:** the Subs tab, with due dates and reminders. Charges post themselves.
7. **Let it nudge you.** A Today card and a "Your day" sheet each morning, a quiet morning
   summary, and a budget check-in every few days with a one-line AI tip. Settings →
   Notifications has a "Send a check-in now" button so you can see one without waiting.
8. **Keep it.** Back up the signing key if you built it yourself, place the widget, and export
   CSV from Settings whenever you want your data elsewhere.

## What it does

| | |
|---|---|
| **Safe to spend today** | One number on Home: what's left after upcoming subscriptions and planned payments, spread over the days remaining. It animates when you log something. |
| **Budget or savings goal** | Same arithmetic from two sides. Income − Budget = Savings goal; edit any two and the third follows. |
| **Quick-add in plain words** | `coffee 6.50`, `got paid 2400`, `can I spend 80 on shoes?`, `call dentist tomorrow 3pm`, `pay rent 1200 on the 15th`. Works offline; understands anything with an AI key. |
| **Notes that know about money** | Sticky notes with checklists, colours, due times, loud reminders, repeats. A note with an amount is earmarked against the budget until you tick it, and ticking it offers to log the expense. |
| **Your day** | A Today card with overdue and due notes, a "Your day" sheet on first open, a one-line morning notification, and a budget check-in every few days. |
| **Receipts** | System camera, on-device text recognition, AI extraction of merchant / total / date / items, a review sheet before saving. Photos are deleted after reading. |
| **Subscriptions** | Due dates, billing cycles, cancel-by reminders, monthly commitment, automatic posting of charges. Suggests charges that look recurring. |
| **Chat** | A persisted conversation with the same brain. Replies are tagged by what they did (Logged, Noted, Done, Yes, No) and every write has a one-tap Undo. |
| **Widget** | Today's safe-to-spend on the home screen. |
| **Export** | Transactions and subscriptions as CSV through the share sheet. |

Dark-first Material 3 design, about 5 MB installed.

## Principles

1. **The arithmetic is code.** Safe-to-spend, affordability verdicts and check-in text come
   from [`BudgetMath.kt`](app/src/main/java/app/tally/domain/BudgetMath.kt). The model only
   parses what you said and phrases a reply. It never computes a number that reaches the
   ledger.
2. **Everything stays on the phone.** Room database, Android file encryption, Android's own
   end-to-end encrypted backup. No account, no analytics, no server.
3. **Bring your own key.** Gemini, Anthropic or any OpenAI-compatible endpoint. The key lives
   in the Android Keystore, is excluded from backup, and the only thing a provider ever sees
   is your message and a compact summary. With no key the app still works, with a simpler
   offline parser.
4. **Light.** Compose, Room, WorkManager, the unbundled text-recognition client and nothing
   else. No DI framework, no HTTP library, no analytics SDK.

## Build

Requirements: JDK 17 and the Android SDK (platform 35). [Android Studio](https://developer.android.com/studio)
is the easiest way to get both; the command-line tools work too.

```
git clone <this repository>
cd tally
./gradlew assembleDebug          # or open the folder in Android Studio and press Run
./gradlew testDebugUnitTest      # parser tests, a few seconds
```

The first build downloads Gradle and dependencies; expect a few minutes.

## Install on a phone

1. On the phone: Settings → About phone → tap **Build number** seven times, then
   Settings → System → Developer options → **USB debugging** on.
2. Plug in, accept the "Allow USB debugging" prompt.
3. `adb install app/build/outputs/apk/debug/app-debug.apk`, or press Run in Android Studio.
4. Turn USB debugging off when you're done.

For daily use build the **release** variant: a tenth of the size, not debuggable, and the
one Android's backup restores to on a new phone. It needs a signing key once:

```
keytool -genkeypair -v -keystore tally-release.jks -alias tally -keyalg RSA -keysize 4096 -validity 10000
cp keystore.properties.example keystore.properties   # fill in the passwords
./gradlew assembleRelease
adb install app/build/outputs/apk/release/app-release.apk
```

`keystore.properties` and `*.jks` are git-ignored. **Back the keystore up**; a lost key means
no future build can update the installed app or restore its backup. Debug and release are
separate apps (`app.tally.debug` labelled "Tally (debug)", and `app.tally`) with separate
data.

## First run

Three screens: your first name (the only required field), optional monthly income with a
budget or savings goal, and the biometric lock and notification permission. Everything but
the name can be skipped and changed later in Settings.

## AI assistant

Settings → AI assistant. Pick a provider, paste a key, choose a model from the live
dropdown, tap **Test connection**. The dropdown is filled from the provider's own models
endpoint, filtered to chat models and curated to the newest per family, because model names
change too often to ship in an app.

| Provider | Notes |
|---|---|
| Gemini | Key from Google AI Studio. The free tier is plenty for one person. |
| Anthropic | Key from the Anthropic Console. Server-side fallback is enabled where supported. |
| OpenAI-compatible | Any `chat/completions` endpoint over HTTPS: OpenAI, OpenRouter, Groq, Mistral, a tunnelled Ollama. Set the endpoint field. |

How a message is handled:

1. The app builds a compact summary: budget, spent, remaining, safe-to-spend, the last eight
   transaction titles, upcoming subscriptions, open note titles, and the category list.
2. The model returns a JSON object: a short reply plus a list of actions (`add_expense`,
   `add_income`, `can_afford`, `set_budget`, `set_savings_goal`, `add_subscription`,
   `add_note`, `complete_note`).
3. The app validates and executes the actions itself and appends the exact figures.
4. If the call fails, the offline parser answers instead and says why.

Token usage per model and an estimated cost for the month are shown in Settings and on the
Chat header. Anthropic prices are built in; others are typed in from the provider's pricing
page. A monthly token cap stops calls once reached.

## Project layout

```
app/src/main/java/app/tally/
  ai/          provider adapters (Gemini, Anthropic, OpenAI-compatible), model catalog, pricing
  data/        Room entities and DAOs, repository, settings, Keystore-backed secrets, OCR, CSV
  domain/      budget math, natural-language parsers, assistant actions and executor
  notify/      channels, reminder engine, note alarms, periodic worker
  ui/          Compose screens by tab, plus onboarding, lock, widget glue
  widget/      the home-screen widget
app/src/test/  JUnit tests for the parsers
app/schemas/   exported Room schemas (migrations are auto-generated from these)
```

Dependency wiring is a single hand-written container in `AppContainer.kt`.

## Releases on GitHub

Two workflows under `.github/workflows`:

- **Build** runs on every push and pull request and uploads a debug APK as an artifact.
- **Release** runs on a `v*` tag, builds the release APK and attaches it to a GitHub Release.
  With the four secrets named at the top of `release.yml` the APK is signed with your key.

## Privacy and security

See [SECURITY.md](SECURITY.md) for the data map, network use, what the model is allowed to
do, and the permission and component list.

Tally is a personal tool, not a financial adviser. Its answers are arithmetic on the numbers
you enter; check anything important against your bank.

## Roadmap ideas

Things that would fit the principles and are not built yet: reading bank transaction
notifications on-device to offer auto-logging, a sticky-note widget, per-category budgets,
multi-currency. Issues and pull requests welcome; see [CONTRIBUTING.md](CONTRIBUTING.md).

## License

MIT. See [LICENSE](LICENSE).
