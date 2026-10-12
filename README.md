# Parakeet Keyboard

A personal fork of [HeliBoard](https://github.com/HeliBorg/HeliBoard) with **on-device
Parakeet TDT dictation** built directly into the keyboard.

Tap the mic key in the suggestion strip → the key itself becomes a **pulsing red stop
button** and records. Tap it again → your words are transcribed fully offline (NVIDIA
Parakeet TDT 0.6b via [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx)) and inserted at
the cursor. No popup, no full-screen takeover, nothing leaves the phone.

<p align="center">
  <img src="docs/img/recording-red-glow.png" alt="recording state: red stop button with glow" width="420">
</p>

## What you get

- **Everything a keyboard needs** — typing, autocorrect, suggestions, dictionaries, themes,
  layouts: all inherited from upstream HeliBoard (see its
  [README](https://github.com/HeliBorg/HeliBoard) and [docs](layouts.md)).
- **In-keyboard dictation** — the Parakeet mic lives in the suggestion strip next to the
  suggestions. The recording indicator *is* the mic button:
  - idle: normal mic
  - recording: red stop square + pulsing red glow
  - errors (no speech, no model, no permission): plain toasts, never text in the strip
- **Fully offline recognition** — Parakeet TDT 0.6b int8, ~632 MB model, 60-second max per
  dictation (model warm decode ≈ 2 s for ~8 s of speech on a Galaxy S20 FE).

## Fork delta (what changed vs upstream)

| Change | Where |
|---|---|
| Voice key runs Parakeet in-process instead of switching to a system voice IME | `latin/LatinIME.java` (`onEvent`), `helium314/keyboard/parakeet/` |
| Mic key morphs into pulsing red stop button while recording | `latin/suggestions/SuggestionStripView.kt` |
| Mic key always visible (no "shortcut IME configured" gate) and pinned by default | `latin/InputAttributes.java`, `latin/utils/ToolbarUtils.kt` |
| Suggestion truncation uses trailing `…` (Gboard-style) | `latin/suggestions/SuggestionStripLayoutHelper.java` |
| sherpa-onnx 1.13.8 AAR + `RECORD_AUDIO`/`INTERNET` permissions | `app/build.gradle.kts`, `app/libs/`, `AndroidManifest.xml` |
| App id `com.parakeet.keyboard`, label "Parakeet Keyboard" | `app/build.gradle.kts`, strings |

See [`PARAKEET.md`](PARAKEET.md) for the full write-up, model setup and verification notes.

## Model setup

The keyboard expects the model in its app data:

```
<data>/files/models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8/{encoder,decoder,joiner}.int8.onnx, tokens.txt
<data>/files/models/silero_vad.onnx
```

Download source (same files the model manager expects):
`https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8` plus
`silero_vad.onnx` from the k2-fsa sherpa-onnx release assets. On a debug build these can be
pushed with `adb` + `run-as` (debuggable), see `PARAKEET.md`.

## Build

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
./gradlew :app:assembleDebugNoMinify
# APK: app/build/outputs/apk/debugNoMinify/HeliBoard_4.2-debugNoMinify.apk
```

Needs Android SDK 37, NDK 28.0.13004108, and network access for Gradle on first run.
The sherpa-onnx AAR is committed under `app/libs/`.

## License

GPL-3.0-only, same as upstream HeliBoard (© Helium314 and contributors, based on AOSP
LatinIME). This fork keeps the license and upstream attribution; modifications are
documented in `PARAKEET.md`. sherpa-onnx is Apache-2.0; Parakeet model weights are by NVIDIA
(CC-BY-4.0).
