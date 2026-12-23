StripCheck checks a medicine batch against CDSCO's monthly lists of drugs that failed quality tests. It covers December 2024
onwards and works without internet.

**This is a beta.** So far it has been tested only on Android emulators, not on a real phone. Camera scanning, voice notes and the
chat are the least tested parts. If something looks wrong, please [open an issue](https://github.com/arav7781/StripCheck/issues).

[See the film](https://github.com/arav7781/StripCheck#watch-the-film): 67 seconds that show what the app does.

## New in this version

- **One page for your pharmacist.** The medicine, the batch result, how you take it, your pulse and the questions to ask, on one page
  that you can show or share. The app does not save it.
- **Your heart rate from the camera (PPG).** Lay a fingertip over the back camera and its light, and keep still. The phone counts the beats
  from the light in your finger; no picture leaves it. This is an estimate, not a medical test: the app shows no number when the beat
  is not clear, and never says that a number is normal, high or low. It has been tested only with simulated recordings so far.
- **More answers to "what failed?"** 279 more failed batches are explained in plain words. Two batches that their laboratories declared
  spurious, and CDSCO's lists misspell, are now marked as spurious.
- **Short batch numbers need the name.** The lists hold numbers like "35". With fewer than 5 characters, the app now asks for the name of
  the medicine before it says "failed".
- The buttons stay in reach when the keyboard is open.
- Fixed: after a very quick "Undo", a saved medicine could stay hidden until the page was opened again.
- Fixed: up to Android 14, black bars covered the top and the bottom of the screen while a sheet was open.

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
