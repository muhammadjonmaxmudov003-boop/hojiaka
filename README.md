# Hojiaka

An Android voice assistant that understands Uzbek. Say "Hojiaka", it answers "Hov, labbay!", listens to your question and replies out loud.

**Status:** in development. A personal project by Muhammadjon Makhmudov, built with AI coding tools.

[Download the latest APK](https://github.com/muhammadjonmaxmudov003-boop/hojiaka/releases/latest) · [O'zbekcha](#ozbekcha)

## What it does

- **Hears its name offline.** A small Uzbek [Vosk](https://alphacephei.com/vosk/) model runs on the phone and waits for "Hojiaka".
- **Knows its owner.** After five voice samples it compares each speaker with the owner and ignores other people.
- **Answers with AI.** The question goes to Claude or Gemini, using an API key you enter yourself.
- **Works from the lock screen.** The answer appears on a small card and is read aloud.
- **Remembers.** It keeps the facts you ask it to remember. You can clear them at any time.

## Install

1. You need Android 8.0 or newer.
2. Download and open `Hojiaka.apk`.
3. Follow the steps in the app: download the voice models (about 62 MB), record your voice, add a Claude or Gemini API key, allow the permissions.

If version 1.0.5 or older is installed, uninstall it first. The signing key was replaced in December 2026.

## Privacy

- The API key, voice profile and memory are stored only on the phone.
- Waiting for the wake word needs no internet. After that, the phone's own speech service turns the question into text.
- The question, the last few messages and the remembered facts are sent to the AI you chose.

## Code

Kotlin, about 1,000 lines, no UI framework.

| File | Role |
| --- | --- |
| `WakeService.kt` | Listens in the background and checks the speaker |
| `Voice.kt` | Voice models, wake word matching, voice comparison |
| `AnswerActivity.kt` | The answer card: listens, shows and speaks |
| `Brain.kt` | Talks to Claude or Gemini and keeps the memory |
| `MainActivity.kt` | Setup screen |

GitHub Actions builds every push and starts the app in an emulator. A release is published only from `main` and only with the private signing key, which is kept in the `SIGNING_KEY` repository secret. Signing keys do not belong in this repository.

## O'zbekcha

Hojiaka o'zbekcha tushunadigan ovozli yordamchi. "Hojiaka" desangiz, "Hov, labbay!" deb javob beradi, savolingizni eshitadi va ovoz chiqarib javob qaytaradi.

- O'z ismini internetsiz eshitadi.
- Ovozingizni taniydi, begonalarga javob bermaydi.
- Savolga Claude yoki Gemini orqali javob beradi. Kalitni ilovaga o'zingiz kiritasiz.
- Kalit, ovoz namunasi va xotira telefoningizda saqlanadi. Savol, oxirgi suhbat va eslab qolingan ma'lumotlar siz tanlagan AI'ga yuboriladi.

**O'rnatish:** [oxirgi versiyadan](https://github.com/muhammadjonmaxmudov003-boop/hojiaka/releases/latest) `Hojiaka.apk` ni yuklab oling (Android 8.0 yoki yangiroq). 1.0.5 yoki undan eski versiya o'rnatilgan bo'lsa, avval uni o'chiring.
