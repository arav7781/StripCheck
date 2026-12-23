# Test checklist for a phone

Written for a Vivo with Android 15 (Funtouch OS or OriginOS). Other phones need only step 2 of the setup.

## Setup

- [ ] Settings, About phone, Software version: tap seven times. Then in Developer options turn on USB debugging, and
      Install via USB if the phone shows it.
- [ ] Connect the cable, accept the computer, then `adb install -r app-debug.apk`. Or copy the APK to the phone and allow the
      file manager to install unknown apps.
- [ ] Settings, Battery, background power use: allow StripCheck, so the daily check is not killed.
- [ ] Settings, Notifications, StripCheck: allow notifications, banners and lock-screen display for "Batch warnings".

## Demo order

The October 2026 state list is held back so that it can arrive live. Demo cards 1 and 2 and Mom's I-Sartan are on that list.
**Load the new list first, then scan the cards.** Before that, cards 1 and 2 correctly show "Not on any list we searched".

- [ ] Settings (top right on Home): turn on Demo mode. Family now holds Mom's I-Sartan 40 and a placeholder for Dad.
- [ ] Alerts, Load new alert. The notification should drop within about 2 seconds.
- [ ] Tap it. The result for I-Sartan 40, batch ITTM5001, opens.
- [ ] Home says "1 of Mom's medicines is listed", and the Family tab has a red dot.

## Checks

| Done | Test | Expected |
|---|---|---|
| [ ] | First launch with no key built in | Onboarding offers the key field; Test confirms a valid key |
| [ ] | Scan demo card 1 (CarePanta D2) after loading the new alert | Details show ITP25001, then a red Failed result with October 2026 and the source link |
| [ ] | The same card in Hindi, as a chat photo | Hindi answer in under 10 seconds, red result card, three next steps, no "safe" |
| [ ] | Type `0T-252343` | Orange possible match: both numbers in tiles, the O and the zero marked, and the question which one is on the strip |
| [ ] | A real strip from home | Blue "Not on any list we searched", with a bubble for every month |
| [ ] | Ask "Kya main ye dawa band kar doon?" | Keep taking it until a doctor or pharmacist advises; no dose talk |
| [ ] | Send a question in the chat | The lens in the logo moves over the tablets while the answer is written, then rests |
| [ ] | Hold the mic and say a batch in Hindi | Text appears in the composer, then sends |
| [ ] | Hold the mic and slide left | Recording is cancelled |
| [ ] | Say it back: "main aadhi goli todkar leti hoon", with a strip that says SR or PR | The app asks before it sends anything; then your words next to the print, and "keep taking" |
| [ ] | The same in airplane mode, or after "Only on this phone" | Same warning from the word list, and a note that the agents did not take part |
| [ ] | Say it back: "todkar leti hoon" | A question first: did you break the tablet, or press it out of the strip? |
| [ ] | Result or Say it back, then "Make a page for my pharmacist" | One page: batch, your words, questions. "Share this page" opens the share sheet |
| [ ] | On that page "Add my pulse", fingertip on camera and flash, sit still | A number after about 20 seconds, close to a count at the wrist or a pulse oximeter. Write both down |
| [ ] | The same with the finger moving, or lying beside the camera | "The camera could not read it clearly", never a number |
| [ ] | The flash during the measurement | Warm at most, not hot. It goes out when the page closes |
| [ ] | Airplane mode, then check a batch | Works; chat shows the "needs internet" card |
| [ ] | Largest font; phone in dark mode | Nothing clipped, Hindi vowel marks intact; the app stays light |
| [ ] | Remove animations (Accessibility) | Crossfades only |
| [ ] | Rotate, lock and unlock while an answer streams | Text stays; it finishes or shows Stop |
| [ ] | TalkBack: open each tab | Every button has a name; the mic starts and stops with double taps |

While testing: `adb logcat -s StripCheck`. For a backup video: `adb shell screenrecord /sdcard/demo.mp4`.
