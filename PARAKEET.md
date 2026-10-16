# Parakeet integration (this fork's delta over HeliBoard)

This repository is a fork of [HeliBoard](https://github.com/HeliBorg/HeliBoard) (GPL-3.0)
rebranded to **Parakeet Keyboard** (`com.parakeet.keyboard`) with NVIDIA **Parakeet TDT 0.6b**
on-device dictation wired directly into the keyboard.

## What's different from upstream

| Change | Where |
|---|---|
| Tap the mic key -> record **inside the keyboard** (no system voice IME, no activity, nothing takes over the screen) | `latin/LatinIME.java` (`onEvent` VOICE_INPUT branch), `helium314/keyboard/parakeet/ParakeetIntegration.kt` |
| Recording state UI: mic key morphs to a **pulsing stop icon**, suggestion strip shows `Listening… 0:07` / `Transcribing…`; tap the strip or mic to stop | `latin/suggestions/SuggestionStripView.kt` (`onParakeetState`, `setVoiceKeysRecording`) |
| In-process capture + offline decode | `helium314/keyboard/parakeet/ParakeetVoiceController.kt` |
| Model discovery + recognizer caching (sherpa-onnx, int8, CPU, 2 threads) | `helium314/keyboard/parakeet/ParakeetModelManager.kt` |
| App id / label | `applicationId = "com.parakeet.keyboard"` (debug suffix `.debug`), label "Parakeet Keyboard" |
| Mic key pinned into the suggestion strip by default (always visible, no toolbar expand needed) | `latin/utils/ToolbarUtils.kt` (`defaultPinnedToolbarPref`) |
| sherpa-onnx 1.13.8 Android AAR | `app/libs/sherpa-onnx-1.13.8.aar` (fetched from k2-fsa GitHub releases; arm64 + armv7 + x86 libs inside) |
| Permissions | `RECORD_AUDIO`, `INTERNET` in `AndroidManifest.xml` |

Existing HeliBoard features (autocorrect, suggestions, dictionaries, themes, layouts) are untouched.

## Behavior

- Mic key tap -> start listening. The mic key itself becomes the indicator: it turns into a
  **red stop square with a pulsing red glow** (no popup, no status text anywhere).
- Tap it again (or wait for the 60 s cap) -> transcribe -> text is inserted at the cursor
  (committed with a trailing space).
- Recording is cancelled automatically if the input view closes (app switch, keyboard switch).
- If the mic permission is missing or the model isn't installed, the key shows a toast and
  stays in the keyboard. It never launches a system shortcut IME.
- Errors (e.g. no speech detected) surface as toasts, never as text in the suggestion strip.

## Verified on the phone (2026-10-12)

- Mic key is pinned into the suggestion strip and visible out of the box. (Upstream hides it
  unless a system shortcut IME is configured — that gate was removed in this fork,
  `InputAttributes.java`.)
- End-to-end: tap mic -> `Listening… 0:01` + pulsing stop icon -> tap stop -> transcribe ->
  text inserted. Verified with speech played at the phone: 8 s of audio decoded in ~2.2 s with
  a warm model; first (cold) decode takes a few seconds extra while the ~600 MB int8 model
  loads into memory (~1 GB RSS under load, 2 CPU threads).
- Silence correctly yields `No speech detected`; the 60 s cap was verified live: it stops,
  transcribes the full buffer and inserts the text (fixed a threading bug where the cap path
  errored out instead).

## Model setup (on the phone)

The keyboard expects the model where the original Parakeet Voice app kept it, but in **this**
app's data dir:

```
<data>/files/models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8/{encoder,decoder,joiner}.int8.onnx, tokens.txt
<data>/files/models/silero_vad.onnx
```

Restore from the Mac backup (`~/.local/share/parakeet-voice/models-backup/models.tar`) with the
per-file streaming recipe in `../parakeet-voice/docs/DEPLOY.md` (replace the package name with
`com.parakeet.keyboard.debug`; the debug build is debuggable, so `run-as` works).

## Build / install / test

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
./gradlew :app:assembleDebugNoMinify
# APK: app/build/outputs/apk/debugNoMinify/app-debugNoMinify.apk

ADB=~/Library/Android/sdk/platform-tools/adb
"$ADB" install -r app/build/outputs/apk/debugNoMinify/app-debugNoMinify.apk
"$ADB" shell ime enable com.parakeet.keyboard.debug/helium314.keyboard.latin.LatinIME
"$ADB" shell ime set   com.parakeet.keyboard.debug/helium314.keyboard.latin.LatinIME
```

Toolchain on this Mac: JDK 21, Android SDK at `~/Library/Android/sdk`
(platforms android-37.0 + build-tools 37.0.0 + NDK 28.0.13004108 installed via `sdkmanager --channel=3`),
Gradle wrapper 9.7.1. `local.properties` points at the SDK (gitignored).

## Roadmap

- [ ] Model download/import UI in settings (port `ModelManager` downloader; today: adb push).
- [ ] Silence auto-stop via the bundled Silero VAD (`silero_vad.onnx` already expected).
- [ ] Live audio level in the status strip.
- [ ] Theming polish for a minimal default look (key borders off, dark default, fewer bars).
- [ ] Optional: word-timing-aware capitalization/punctuation cleanup.

## License / attribution

Fork of HeliBoard (GPL-3.0). This fork keeps the same license and attribution; modifications are
documented in this file. sherpa-onnx is Apache-2.0. Parakeet TDT model weights: NVIDIA (CC-BY-4.0).
