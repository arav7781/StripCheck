<p align="center"><img src="docs/images/banner.png" alt="StripCheck: check your medicine strip against India's lists of failed drugs"></p>

<p align="center">
  <a href="https://github.com/arav7781/StripCheck/actions/workflows/build.yml"><img src="https://github.com/arav7781/StripCheck/actions/workflows/build.yml/badge.svg" alt="Build status"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-B8502F" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/Kotlin-Compose-B8502F" alt="Kotlin and Compose">
  <img src="https://img.shields.io/badge/languages-English%20%7C%20Hindi-B8502F" alt="English and Hindi">
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-MIT-B8502F" alt="MIT licence"></a>
</p>

<p align="center"><b><a href="https://github.com/arav7781/StripCheck/releases">Download the Android app (beta)</a></b></p>

Every month India's drug regulator, CDSCO, publishes the medicine batches that failed quality tests. In October 2026 the state
laboratories' list alone had 287. It is a long table on a government website, and few people check it before taking a tablet.

**StripCheck is an Android app that does.** Scan the strip or type the batch number, and it tells you whether that batch is on any
of the lists, what failed in plain words, and where CDSCO says so.

| Failed | Possible match | Not on a list | New alert, in Hindi |
|---|---|---|---|
| ![Failed result](docs/images/failed.png) | ![Possible match](docs/images/possible.png) | ![Not listed](docs/images/not-listed.png) | ![Hindi result](docs/images/hindi.png) |

## Watch the film

<a href="docs/stripcheck-launch.mp4"><img src="docs/images/film.webp" width="400" alt="Moments from the film: tablets rain down until a counter shows 287 failed batches, the app says that a batch failed, three AI agents work on three shelves, the phone's camera reads 74 beats a minute, and one page for the pharmacist"></a>

These are ten seconds of it. [The whole film](docs/stripcheck-launch.mp4) lasts 67 seconds and has sound ([subtitles](docs/stripcheck-launch.srt)); download it to
play it. The app screens are real recordings, with an example pulse. The failed batch is real; its maker's name is left out. Every
object is 3D and made in code with Blender, and the voices are computer-made.

## Download

1. On an Android phone (8.0 or newer), open the [beta release](https://github.com/arav7781/StripCheck/releases) and
   download the `.apk` file.
2. Open it, and allow your browser to install it when Android asks. Android warns about every app that is not from the Play Store.
3. Type the batch number printed on a strip.

Checking batches needs no account, no key and no internet. Open the app online once after installing: it then fetches the newest lists,
October's 287 batches among them. The chat, Batch Buddy, needs your own [Groq](https://console.groq.com) key.
"Say it back" works on the phone alone, and better with its AI agents. The app asks you before it sends them anything.

**This is a beta.** So far it has been tested only on Android emulators (Android 11, 13, 14 and 15), not on a real phone. If something looks wrong, please
[open an issue](https://github.com/arav7781/StripCheck/issues).

## What it does

- **Check a batch.** Reads QR, Data Matrix and Code 128 codes and printed text, or takes a typed number. Works without internet.
- **Forgive misreads.** `0T-252343` still finds `OT-252343`, as a possible match to compare and never as a certain one.
- **Before you take it.** Once the app knows the printed name or date, it says whether the strip has expired, warns when a tablet
  must not be broken or crushed (slow-release and coated ones), and shows the printed strength to compare with the prescription.
  The advice on breaking links to the NHS or the FDA.
- **Say it back.** Say how you take a medicine, in Hindi, English or a mix: "main aadhi goli todkar leti hoon". The app compares
  that with what is printed on the strip, and warns you if the strip says it must be swallowed whole. [How it works](#say-it-back).
- **One page for your pharmacist** (from beta 4). The batch and its result, how you take the medicine in your own words, your pulse if you like,
  and good questions to ask. Show it or send it. The app does not save it.
- **Pulse from the camera** (from beta 4). Lay a fingertip on the camera and the flash for half a minute. The app reads the heart rate from the
  light in the finger (photoplethysmography, PPG), without internet. It is an estimate, not a medical test. No picture is kept, and if
  the signal is not clear, the app shows no number.
- **Family cabinet.** Save the medicines of Mom, Dad and yourself once. The app points out when one person has the same
  ingredient under two names, for example two brands of paracetamol.
- **Watch.** Once a day the app looks for new lists and warns you when one contains a saved batch.
- **Batch Buddy.** A chat assistant in Hindi and English that takes text, a photo of a strip or bill, or a voice note.

## What it will not do

A batch that is not listed has not been cleared by anyone, because CDSCO tests only some batches. So the app never says
"safe". That state is blue, with an info icon, and says which months were searched. The app also gives no doses and never tells
anyone to stop a medicine: every warning says to keep taking prescribed medicine until a doctor or pharmacist advises otherwise.

The language model cannot supply a batch result. It gets facts only from look-ups in the app's own table, the red badge and the
source link are drawn by the app, and every answer passes a check in code that blocks safety claims, "stop taking" and doses.

StripCheck is an independent project. It is not made or approved by CDSCO or IPC, and it is not medical advice.

## How accurate is it?

**The batch check.** Every build runs the app's own matching code on all 4,020 batches in the app
([`AccuracyTest`](app/src/test/java/com/stripcheck/app/AccuracyTest.kt)):

| Test | Result |
|---|---|
| Listed batches that the app finds | 4,020 of 4,020 |
| Made-up numbers wrongly called "failed" or "spurious" | 0 of 20,000 (168 were shown as "possible match, compare the name") |
| One look-alike character mixed up, such as O and 0: the app notices and asks | 3,997 of 3,997 |
| One wrong digit in a number with 6 or more characters: the app notices and asks | 3,484 of 3,484 |
| One wrong digit in a shorter number | **only 40 of 528** |
| Failed test explained in plain words; for the others the app quotes the laboratory | 3,831 of 4,020 |

Short batch numbers are the weak spot, so check them twice. The figures are about the look-up. They do not cover how well a photo is
read, and they do not make the lists complete: CDSCO tests only some batches.

**The pulse.** Phone cameras can count a resting pulse well: a [review of 14 studies](https://cardio.jmir.org/2018/1/e4) found a mean
difference of 0.3 beats a minute to a validated method, and [a study with 40 healthy adults](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC5368348/)
a typical error of 1.03 beats a minute against an ECG. Those studies tested other apps. StripCheck's own reading has been tested only
with simulated recordings, not yet against a medical device. It shows a number only when two ways of counting agree on a steady beat.

## The data

4,616 rows from CDSCO's public lists, December 2024 to November 2026. 4,020 of them ship inside the app; the rest arrive as
updates from [`feed/`](feed). Each row keeps the laboratory's own words and links to its source.
[How the lists are read and checked](tools/alert_pipeline/README.md).

## Build it

You need JDK 17 and the Android SDK, or Android Studio.

```
git clone https://github.com/arav7781/StripCheck.git && cd StripCheck
git config core.hooksPath tools/hooks          # refuses commits that contain a Groq key
cp local.properties.example local.properties   # optional: GROQ_API_KEY, for chat and photo reading
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Batch checks need no key. For chat, paste a [Groq](https://console.groq.com) key in the app's Settings, or build it in. **A key
built into an APK can be read out of it**, so never publish such a build.

Try it: turn on Demo mode in Settings, then Alerts, Load new alert. The real October 2026 state list arrives and the
phone warns about a saved medicine. There are [printable test cards](tools/demo_cards/demo_cards.pdf) and a
[checklist](docs/TEST_CHECKLIST.md).

## How it works

```mermaid
flowchart LR
  strip[Strip, box or bill] --> read[ML Kit on the phone,<br>then Groq vision if online]
  read --> confirm[You confirm the details]
  typed[Typed batch] --> match
  confirm --> match[BatchMatcher]
  cdsco[CDSCO monthly lists] --> pipeline[Python pipeline] --> table[(Alert table<br>in the app)]
  pipeline --> feed[feed/ on GitHub] --> watch[Daily watch] --> table
  table --> match --> result[Result with source]
  watch --> warn[Notification]
  match --> chat[Batch Buddy explains]
```

Matching runs in four steps: exact, look-alike characters (O and 0, I and 1), one slip, and cut-off numbers. Two makers can use the
same batch number, so "Failed" needs an exact batch **and** a name that agrees.

### Say it back

```mermaid
flowchart LR
  words[Your words] --> list[Word list on the phone]
  words --> listener[Listener] --> doubter[Doubter]
  photo[Photo of the strip] --> ocr[ML Kit on the phone]
  photo --> reader[Reader]
  list --> rules{{Fixed rules on the phone}}
  ocr --> rules
  doubter -- "could it mean something else?" --> ask[The app asks you]
  reader -- "a mark that only it saw" --> ask
  ask --> rules --> result[A warning, a question for<br>your pharmacist, or nothing found]
```

Three AI agents work on a small server ([`server/`](server), Python and LangGraph). The Listener gets only your words and the
Reader only the photo, so neither can find what the other one suggests. The Doubter looks for a harmless meaning: "todkar" can also mean
pressing the tablet out of the strip. **An agent can only make the app ask you a question. Only fixed rules give a warning, and an agent
cannot take one back.** Quotes that are not in your words are dropped.

The app sends your words, your voice and the photo only after you agree, and the server does not store them. Without the server, the
word list on the phone does the work. It knows fewer ways of saying things.

| Part | Built with |
|---|---|
| App | Kotlin, Jetpack Compose, Material 3, Navigation, Room with full-text search, WorkManager |
| Reading | CameraX, ML Kit barcode and text (Latin and Devanagari), Groq vision |
| Pulse | Camera2 and signal processing in plain Kotlin, after [Healix](https://github.com/arav7781/healix) by the same author |
| Assistant | Groq chat with tool calls over server-sent events, Whisper for voice notes, Android text-to-speech |
| Agents | Python, LangGraph, FastAPI, on a Hugging Face Space |
| Data | Python, pdfplumber |

`./gradlew testDebugUnitTest` runs the matcher, parser, streaming and safety tests, and `pytest` in `server/` those of the agents. CI also runs the app on an Android 13 emulator.

A release is built by [`release.yml`](.github/workflows/release.yml) when a version tag is pushed. It builds the APK without a Groq
key, tries that same file on an emulator, and only then publishes it.

## Licences

The code is under the [MIT licence](LICENSE). The fonts Newsreader, Inter, JetBrains Mono, Tiro Devanagari Hindi and Noto Sans Devanagari are under the SIL Open Font License
([texts](app/src/main/assets/licenses)). Google's ML Kit, which reads codes and print on the phone, has
[its own terms](https://developers.google.com/ml-kit/terms). The lists are published by CDSCO, Government of India.
