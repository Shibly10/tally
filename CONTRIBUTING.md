# Contributing

Thanks for looking. Tally is a small personal project, so the bar is low and the style is
simple.

## Ground rules

- **Keep the arithmetic in code.** Anything that changes a number the user sees belongs in
  `domain/BudgetMath.kt` or the executor, with a test. The AI only parses and phrases.
- **Nothing leaves the phone** except the configured AI call. No analytics, no crash
  reporting services, no new network destinations.
- **Stay light.** Before adding a dependency, ask whether the platform already does it. The
  app has no DI framework or HTTP library on purpose.
- **Quiet by default.** New notifications go on a low-importance channel unless the user
  explicitly asked for that specific alert.

## Workflow

1. Open an issue first for anything beyond a small fix, so we agree on the shape.
2. Branch from `main`, keep commits focused, write the message in the imperative.
3. `./gradlew testDebugUnitTest` must pass. Add a test when you touch a parser.
4. `./gradlew assembleDebug` must build with no new warnings.
5. Open a pull request. The Build workflow runs automatically.

## Code style

Kotlin official style, Compose for all UI, Material 3 components from the theme in
`ui/theme`. Comments explain *why*, not what. No `Log` calls in shipped code.

## Reporting a security issue

See [SECURITY.md](SECURITY.md). Please do not include your own ledger data or API keys in
an issue.
