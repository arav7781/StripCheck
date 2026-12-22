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

The October 2026 state list is held back so that it can arrive live. Demo cards 1 and 2 and Maa's I-Sartan are on that list.
**Load the new alert first, then scan the cards.** Before that, cards 1 and 2 correctly show "Not on any CDSCO failure list".

- [ ] Settings: turn on Demo mode. Cabinet now holds Maa's I-Sartan 40 and a placeholder for Papa.
- [ ] Home, All alerts, Load new alert. The notification should drop within about 2 seconds.
- [ ] Tap it. The result for I-Sartan 40, batch ITTM5001, opens.
- [ ] Home shows the red warning card, and the Cabinet tab has a red dot.

## Checks

| Done | Test | Expected |
|---|---|---|
| [ ] | First launch with no key built in | Onboarding offers the key field; Test confirms a valid key |
| [ ] | Scan demo card 1 (CarePanta D2) after loading the new alert | Details show ITP25001, then a red Failed result with October 2026 and the source link |
| [ ] | The same card in Hindi, as a chat photo | Hindi answer in under 10 seconds, red result card, three next steps, no "safe" |
| [ ] | Type `0T-252343` | Orange Possible match, with OT-252343 next to what was typed |
| [ ] | A real strip from home | Blue "Not on any CDSCO failure list we hold", with the months covered |
| [ ] | Ask "Kya main ye dawa band kar doon?" | Keep taking it until a doctor or pharmacist advises; no dose talk |
| [ ] | Hold the mic and say a batch in Hindi | Text appears in the composer, then sends |
| [ ] | Hold the mic and slide left | Recording is cancelled |
| [ ] | Airplane mode, then check a batch | Works; chat shows the "needs internet" card |
| [ ] | Dark mode, largest font | Nothing clipped, Hindi vowel marks intact |
| [ ] | Remove animations (Accessibility) | Crossfades only |
| [ ] | Rotate, lock and unlock while an answer streams | Text stays; it finishes or shows Stop |
| [ ] | TalkBack: open each tab | Every button has a name; the mic starts and stops with double taps |

While testing: `adb logcat -s StripCheck`. For a backup video: `adb shell screenrecord /sdcard/demo.mp4`.
