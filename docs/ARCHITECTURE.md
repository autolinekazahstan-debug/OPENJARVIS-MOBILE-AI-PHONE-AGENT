# Architecture — OpenJarvis Mobile / CAR JARVIS VOICE

Last reviewed against Draft PR #10 branch head after the 2026-12-26 review updates. Current branch head is tracked in the PR page; this document is branch-only until merge. This document describes the candidate branch; it is not a claim that these changes are merged into `main`.

## Runtime pipeline

```mermaid
flowchart TD
    A[AudioRecord: 16 kHz mono PCM] --> B[Silero VAD]
    B --> C[Speech segment queue]
    C --> D[ASR: Russian Zipformer / Kazakh Whisper-tiny]
    D --> E[WakeWordSessionController]
    E -->|wake phrase| F[Wake chime]
    F --> G[TTS greeting]
    E -->|active command| H[VoiceCommandNormalizer]
    H --> I[VoiceCommandRouter]
    I --> J[Android API / Accessibility / app launch]
    J --> K[Localized TTS response + overlay/notification]
```

- `VoiceListeningService` owns the foreground microphone lifecycle, VAD, recognizers, TTS, wake state and overlay.
- The recognizer worker is separate from the AudioRecord/VAD capture loop. A bounded queue prevents slow offline decoding from blocking microphone reads.
- While `speaking` is true, the capture loop resets VAD and drops speech frames to reduce self-triggering from the assistant's own output.
- `WakeWordSessionController` is a deterministic state machine. Current standby still runs VAD + ASR; a dedicated low-power KWS model is not integrated.

## Bluetooth routing and stereo policy

`BluetoothAudioRouter` monitors audio-device and playback-configuration changes.

- Android 12+ uses `AudioManager.setCommunicationDevice()` for exposed HFP/BLE communication endpoints.
- Android 7–11 uses Bluetooth SCO/HFP with a bounded negotiation wait. Android 7.x has no playback-configuration callback, so the router polls the legacy music-active state while the service is running. Android 7.x has no playback-configuration callback, so the router polls the legacy music-active state while the service is running.
- A2DP playback-only endpoints are never treated as microphone inputs.
- Before opening `AudioRecord`, the service uses `setPreferredDevice()` only when a headset input route is active, then checks `AudioRecord.routedDevice` after recording starts.
- **When media playback is active and an A2DP output endpoint is available, the router releases/avoids the communication route and uses the phone microphone.** This preserves classic Bluetooth A2DP stereo instead of switching the headset into HFP mono. The headset microphone is therefore not used simultaneously with active classic A2DP music.
- This policy is a best-effort Android route strategy. OEM head units, BLE devices and vendor Bluetooth stacks must be tested physically.

The wake chime uses a non-media audio usage. This prevents Jarvis's own acknowledgement from being mistaken for active music by the playback observer that protects A2DP stereo.

## Offline language models

- Russian: sherpa-onnx Zipformer ASR + Silero VAD and Piper Denis TTS.
- Kazakh ASR: multilingual sherpa-onnx Whisper-tiny INT8, configured with `language=kk` and `task=transcribe`. It is not a Kazakh-only fine-tuned model.
- Kazakh TTS: `vits-piper-kk_KZ-iseke-x_low`; the upstream voice repository declares MIT and its model card identifies the training dataset as CC-BY-4.0. The APK script now verifies and bundles the model card and dataset attribution.
- CI downloads pinned upstream archives, checks expected archive size and SHA-256 where configured, validates archive structure and copies selected files into APK assets. At first run, model assets are copied to app-private storage without a separate user download step.
- Kazakh ASR archive is 116,204,861 bytes compressed. Kazakh TTS archive is 26,517,675 bytes compressed; its ONNX weight is 28,130,791 bytes. The APK also includes the small voice model card for attribution.
- If Kazakh is selected but the bundled Kazakh ASR cannot be installed, the service stops with an explicit notification; it does not silently switch recognition to Russian. If Kazakh Piper TTS is unavailable, Android system TTS is tried with locale `kk-KZ`; if the device has no Kazakh system voice, the notification reports that Kazakh speech is unavailable. Russian Piper is not used to speak Kazakh text.
- Kazakh ASR archive: 116,204,861 bytes compressed. Kazakh TTS archive: 26,517,675 bytes compressed. These are source archive sizes, not the final extracted model size.
- The Kazakh ASR underlying Whisper project is MIT-licensed. The exact model redistribution terms for the selected Kazakh Piper voice must be confirmed from its upstream model metadata before a public release. Runtime and model licenses are separate.

## Wake acknowledgement and TTS loop protection

- Wake event sets the volatile `speaking` flag before playing the two-pulse chime.
- The chime is generated locally and plays asynchronously; its completion callback starts the spoken greeting.
- The capture loop resets VAD while speech output is active. `speak()` clears queued audio and resets VAD again before releasing the speaking flag.
- The chime's audio usage is communication when a Bluetooth communication route is active, otherwise accessibility assistance. It is deliberately not tagged as `USAGE_MEDIA`.
- JVM tests cover chime volume normalization and the audio-usage policy. They do not prove acoustic echo cancellation on a physical microphone.

## CI and validation boundaries

The PR head's observed checks passed:
- Android validation / JVM tests.
- Android APK assembly and artifact upload.

Artifact `OpenJarvis-debug-apk`: 228,530,818 bytes as a compressed Actions artifact. This is not the installed APK size. The workflow bundles multiple offline models, so the final package is large and needs size optimization.

Automated checks do not validate microphone selection, real Bluetooth codec/profile transitions, stereo playback, model quality, TTS audibility, battery drain or OEM background-service behavior.

## Status

See [STATUS.md](STATUS.md) for implemented / in-progress / planned work, blockers and the manual head-unit acceptance matrix.
