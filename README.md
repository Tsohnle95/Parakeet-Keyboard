# Parakeet Keyboard

Could I put a whole speech-to-text model in the keyboard on my phone and dictate a message in airplane mode?

Turns out I could. The compressed model takes up about 630 MB, which is still pretty wild to me considering what it can do entirely on my phone.

I started with [HeliBoard](https://github.com/HeliBorg/HeliBoard) because I already liked how much I could change about the keyboard. I hooked the microphone key up to NVIDIA’s Parakeet TDT model using [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx).

<p align="center">
  <img src="docs/img/recording-red-glow.png" width="420" alt="The microphone has turned into a glowing red stop button above the keys">
  <br>
  <img src="docs/img/transcribed-result.png" width="330" alt="An Android test field showing the words Parakeet typed after dictation">
</p>

## From talking to typing

Tap the mic beside the word suggestions and start talking. Tap the red stop button and your words appear wherever your cursor is. I even have it add a space at the end so I can carry on typing.

I originally put a timer where my suggestions usually go. It took up more room than I wanted, so now the button itself tells me when I’m recording.

Each recording can last up to a minute. Dismiss the keyboard to scrap one. Once the model is installed, the recording and transcription stay on your phone.

[Watch the dictation demo](https://tsohnle95.github.io/parakeet-keyboard.html)

## Try it on Android

This version takes a little setup. You’ll need **JDK 21**, **Android SDK 37**, **NDK 28.0.13004108** and **adb**. Connect a phone with USB debugging enabled. From the repo root, build and install the debug keyboard.

```sh
./gradlew :app:assembleDebugNoMinify
adb install -r app/build/outputs/apk/debugNoMinify/*.apk
```

The speech model is a separate download. Save these five files together in one folder on your computer.

- From [Parakeet TDT 0.6B v2 int8](https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8/tree/main), get `encoder.int8.onnx`, `decoder.int8.onnx`, `joiner.int8.onnx` and `tokens.txt`.
- Download [silero_vad.onnx](https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.onnx) for voice detection.

Open a terminal in that folder. These commands use the debug build’s app ID to copy the files into the keyboard’s own storage.

```sh
app=com.parakeet.keyboard.debug
model=files/models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8
adb shell run-as "$app" mkdir -p "$model"
for file in encoder.int8.onnx decoder.int8.onnx joiner.int8.onnx tokens.txt; do
  adb shell -T "run-as $app sh -c 'cat > $model/$file'" < "$file"
done
adb shell -T "run-as $app sh -c 'cat > files/models/silero_vad.onnx'" < silero_vad.onnx
```

Enable **Parakeet Keyboard** in Android’s keyboard settings, select it as your input method and allow microphone access in the app permissions. Open a text field and try a short sentence. The first one takes a little longer while the model loads.

[Implementation notes and device tests](PARAKEET.md) · [HeliBoard layouts](layouts.md)

## Licence

This fork keeps HeliBoard’s GPL-3.0-only licence. Credit to Helium314 and the HeliBoard contributors, building on AOSP LatinIME. [My changes](PARAKEET.md) use sherpa-onnx (Apache 2.0) and NVIDIA’s Parakeet model weights (CC BY 4.0).
