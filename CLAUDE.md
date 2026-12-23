# StripCheck

Android app that checks a medicine batch against CDSCO's monthly lists of drugs that failed quality tests (NSQ) or were
found spurious. Kotlin, Compose, Material 3, single module. Package `com.stripcheck.app`. The assistant is called Batch Buddy, in both languages.

## Rules that always apply

- **Safety wording.** The app and the chat never call a medicine "safe", never give doses and never tell anyone to stop a
  medicine. A batch that is not found is "not on any list we searched", because only sampled batches are tested. The result
  says which months were searched.
  Every warning says to keep taking prescribed medicine until a doctor or pharmacist advises otherwise. The not-listed state
  is blue with an info icon, never green and never a tick.
- **Answers come from the alert table.** Every match shows the alert month, the failed test and the source link. The model
  only explains; it never supplies a batch result. `SafetyGuard` checks every answer in code.
- **No emojis in the UI.** Icons are line drawings on a 24 dp grid, as vector drawables (`ln_<name>`).
- **One light theme.** Colours come from `Palette` and the glass from `Scene.kt`. Dark mode does not change the app.
- **No API key in git.** The Groq key lives in `local.properties` or the `GROQ_API_KEY` environment variable. Turn on the
  commit check with `git config core.hooksPath tools/hooks`. An APK with a built-in key must not be shared publicly.
- **Two languages.** Every string is in `values/strings.xml` and `values-hi/strings.xml`.
- **Checks work offline.** The alert table ships in the APK. Only chat, photo reading by Groq, list updates and the agents of
  "Say it back" use the network.
- **Agents ask, rules decide.** In "Say it back" an agent can only make the app ask a question. `SayBack.kt` gives the warnings, and no
  agent text is shown except quotes that are in the user's own words. Nothing goes to the server before the user has agreed.
- **The pulse is an estimate.** The app never calls it normal, high or low, and shows no number unless two ways of counting agree. Keep the
  limits in `Pulse.kt` strict.
- **Figures need a source.** Accuracy figures in the README, the film and posts come from `AccuracyTest` or a cited study. Say when a study
  tested other apps.
- **Screens are in the app only.** `server/` is a backend without pages. It stores nothing and logs no contents.

## Layout

```
app/src/main/java/com/stripcheck/app/
  data/match/      BatchNormalizer, NameSimilarity, BatchMatcher, BatchCompare, FailureReason, TabletForm, Expiry, SameMedicine (plain Kotlin)
  data/db/         Room entities, DAOs, AppDatabase (opens assets/database/alerts.db)
  data/alerts/     AlertRepository, AlertUpdates, AlertWatch, the daily worker, DataSource (feed URL)
  data/groq/       GroqClient, SseParser, ToolRunner, ChatEngine, Prompts, SafetyGuard
  data/sayback/    SayBack (word list and rules), Agents (client of the server)
  data/pulse/      PulseFinder: heart rate from the light in a fingertip (plain Kotlin)
  data/settings/   SettingsStore (DataStore), KeyStore (encrypted)
  ml/              QrReader, OcrReader, StripParser, CodeParser, VisionReader, PhotoReader, PulseCamera
  voice/           VoiceRecorder, Transcriber, Speaker
  nav/             Routes
  ui/theme/        Color, Type, Shape, Motion (every curve and duration), Haptics
  ui/components/   Scene (backdrops and glass), Page (header, tab bar), Mark (the logo, animated while busy), Foil (the drawn
                   strip), cards, buttons, sheet, result and chat parts
  ui/screens/      One file per screen, with its view model
server/                 The agents of "Say it back": agents.py (prompts), graph.py (LangGraph), app.py (FastAPI)
tools/alert_pipeline/   CDSCO files to alerts.db and feed/
tools/demo_cards/       Printable test cards
shared/                 normalizer_cases.json, run by both the Kotlin and the Python tests
feed/                   Monthly lists the app downloads
```

`AppContainer` makes the long-lived objects; there is no dependency injection library.

## Commands

```
./gradlew testDebugUnitTest assembleDebug        # unit tests and app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease                        # needs RELEASE_* in local.properties to be signed
./gradlew installDebug connectedDebugAndroidTest # on a phone or emulator
python -m pytest tools/alert_pipeline/tests
(cd server && python -m pytest)                  # a fake model, no key needed
hf upload aravsaxena884/consult server . --repo-type space   # puts the server online
```

New monthly list: see `tools/alert_pipeline/README.md`.

## Things that bite

- The Room schema in `app/schemas` is read by `build_db.py`. After changing an entity: raise the version, build, run
  `build_db.py`, commit the schema and `alerts.db` together. Otherwise `createFromAsset` refuses the file.
- `BatchNormalizer.kt` and `normalizer.py` must agree. Change both, then run `make_cases.py` and both test suites.
- `assets/demo/new_alert.json` (October 2026, state) is held back from `alerts.db` on purpose, for the live demo.
- The same batch number can belong to different makers. Only an exact batch whose name agrees is "Failed". A number with fewer than 5
  characters always needs the name, because the lists hold numbers like "35".
- CDSCO's lists have slips of the pen ("Dissolutiom", "Spuriou"). `Slips` in `FailureReason.kt` puts words about the test right, never the name of
  a medicine. The result screen quotes the laboratory as it wrote.
- `AccuracyTest` writes `app/build/accuracy.md`. After a new monthly list the figures change: update the README.
