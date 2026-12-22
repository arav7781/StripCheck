StripCheck checks a medicine batch against CDSCO's monthly lists of drugs that failed quality tests. It covers December 2024
onwards and works without internet.

**This is a beta.** So far it has been tested only on Android emulators, not on a real phone. Camera scanning, voice notes and the
chat are the least tested parts. If something looks wrong, please [open an issue](https://github.com/arav7781/StripCheck/issues).

## New in this version

- **Say it back.** Say how you take a medicine, in Hindi, English or a mix, and the app compares it with what is printed on the
  strip. "Main aadhi goli todkar leti hoon" and a slow-release tablet do not go together, and the app says so.
- **Three AI agents, kept apart.** One gets only your words, one only the photo, and one looks for a harmless meaning. They can only
  make the app ask you a question. Fixed rules on the phone give the warnings.
- **You decide what leaves the phone.** The app asks before it sends your words, voice or photo to the agents' server, which does
  not store them. If you say no, a word list on the phone does the work.
- It compares only breaking, crushing, chewing, opening and the strength. If it finds nothing, that does not mean that the medicine or
  the dose is right.

## Install

1. On an Android phone (8.0 or newer), download the `.apk` file below.
2. Open it. Android asks whether your browser may install apps: allow it for this one install, then turn it off again.
3. Type the batch number printed on a strip.

Android may warn that it does not know the app, because it is not from the Play Store. Only install it from this page.

## Good to know

- **"Not on a list" does not mean safe.** Only some batches are ever tested.
- **Do not stop a prescribed medicine because of this app.** Ask your doctor or pharmacist first.
- The chat, Batch Buddy, needs your own free Groq key. Checking batches does not.
- This beta is signed with a temporary key. To move to a later version you may have to uninstall it first, and the medicines
  you saved in it will be lost.
- StripCheck is independent. It is not made or approved by CDSCO, and it is not medical advice.

To check your download, compare its SHA-256:
