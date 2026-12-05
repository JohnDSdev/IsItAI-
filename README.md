# Is It AI?

A minimalist Android app for checking English text with GPTTrace. The models run on your device with ONNX Runtime. The app only uses the network to download model weights from Hugging Face; it does not send your text anywhere.

## Install and use

1. Install the APK on a 64-bit Android device (Android 8.0 or newer).
2. Tap the gear, get a model, and select it. **150M** (151 MB) is the smaller option; **1B** (951 MB) takes more space and memory. Tap **Remove** to free the space.
3. Paste text and tap **Check**. The report shows your text and the model's AI score. Models work offline once installed.

A score is not proof of authorship or a calibrated real-world probability. The models are for English and are less reliable on very short or paraphrased text. The scanner analyzes up to 510 text tokens per check and labels truncated results.

## Build

Use JDK 17+, Android SDK 35, and Build Tools 35.0.0:

```sh
./gradlew :app:assembleDebug
```

The signed debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. The build fetches and verifies the pinned upstream tokenizer, then bundles it with the app. The two sets of weights are downloaded separately in Settings, checked against pinned SHA-256 hashes, and stored in app-private storage.

Run the screen smoke test on a clean Android device or emulator with `./gradlew :app:connectedDebugAndroidTest`. The test exercises entering text, opening a report without a model, navigating to Settings, choosing each model, and returning to the preserved draft without running inference. GitHub Actions builds the APK, runs lint, and runs the screen and tokenizer smoke tests on an Android emulator.

## Attribution

- [GPTTrace](https://github.com/andrewnakas/gpttrace) by Andrew Nakas. Official models: [Ettin-150M v5e](https://huggingface.co/nakas/gpttrace-ettin150-text-v5e) and [Ettin-1B v8s](https://huggingface.co/nakas/gpttrace-v8s-1b), CC BY-SA 4.0. The tokenizer is bundled unmodified from the pinned 1B model repository; both models use the same config and vocabulary for tokenization. Text normalization follows GPTTrace's published algorithm.
- [Pixelify Sans](https://github.com/eifetx/Pixelify-Sans), SIL Open Font License 1.1; included in the APK with its license.
- [ONNX Runtime](https://github.com/microsoft/onnxruntime), MIT.
