# Architecture — OpenJarvis Mobile / CAR JARVIS VOICE

Last verified against `main`: 2026-12-26.

This document describes the current implementation, not the full product target. The repository is a single Android application module; the package layout has not yet been split into separate domain/data/feature modules.

## Runtime overview

- `MainActivity` owns the setup UI, saved RU/KZ response-language preference, permission prompts, one-shot voice input and foreground-service launch.
- `VoiceListeningService` is a user-started microphone foreground service. It owns the long-lived `AudioRecord`, Silero VAD, local Zipformer recognizer, Piper/system TTS, wake-session state and floating overlay.
- `SherpaOfflineAsr` installs the bundled Russian ASR/VAD assets into app-private storage, creates the sherpa-onnx offline recognizer and decodes utterances.
- `SherpaOfflineTts` uses Piper phonemization plus sherpa-onnx VITS and writes generated mono float PCM to an Android `AudioTrack`.
- `WakeWordSessionController` is a pure Kotlin state machine for standby, wake-word recognition, command session and the three-minute inactivity timeout.
- `VoiceCommandNormalizer` canonicalizes Russian/Kazakh phrase variants. `VoiceCommandRouter` maps canonical Russian command strings to deterministic `VoiceCommandAction` values.
- `JarvisAccessibilityService` and Android system APIs execute the actions that the platform permits.

## Voice input and command flow

```mermaid
flowchart TD
    A[User starts foreground microphone service] --> B[AudioRecord: 16 kHz mono PCM16]
    B --> C[512-sample frames]
    C --> D[Silero VAD]
    D -->|speech segment| E[sherpa-onnx Russian Zipformer ASR]
    E --> F[WakeWordSessionController]
    F -->|standby + Jarvis phrase| G[Active command session]
    F -->|active session + known command| H[VoiceCommandNormalizer]
    G --> I[Short acknowledgement / overlay]
    H --> J[VoiceCommandRouter]
    J --> K[Android API / Accessibility / app launch / media key]
    K --> L[Localized spoken response + notification]
    G --> M[180-second inactivity deadline]
    M -->|expired| N[Return to standby]
```

The microphone is configured as `VOICE_RECOGNITION`, 16 kHz, mono, PCM 16-bit. The service reads 512-sample frames, converts them to float for Silero VAD, and sends completed speech segments to the offline recognizer. A monotonic elapsed-realtime clock controls the 180-second active command window.

**Important distinction:** standby does not currently use a dedicated low-power keyword-spotting model. The service runs VAD and sends detected speech segments through the Russian ASR model before the Kotlin state machine decides whether the phrase contains “Джарвис” or “Jarvis”. This is not true always-on KWS and may use more CPU/battery or miss speech depending on VAD/ASR quality.

The wake-session controller currently recognizes the wake tokens `джарвис` and `jarvis`. It permits a short greeting before the wake token and strips a command tail after the token. A phrase without a wake token is ignored while in standby. Commands are accepted without repeating the wake word while the session is active.

## Command routing

`VoiceCommandNormalizer` uses Unicode normalization, lowercase conversion, punctuation removal and an explicit alias table. The router is deterministic: it does not call an LLM or a network service for the approved command set.

The action executor is currently implemented inside `VoiceListeningService` rather than behind a separate interface. Actions use Android APIs, media key events, app launch intents and the optional accessibility service. Some commands are inherently limited by Android policy or device-specific head-unit APIs; a response that a media key was sent is not proof that the target app performed the action.

The authoritative command list is [VOICE_COMMANDS.md](../VOICE_COMMANDS.md).

## Speech output and language behavior

- Russian output uses Piper VITS through sherpa-onnx when the voice files exist in app-private storage.
- If Piper is unavailable, the service attempts Android system TTS.
- Kazakh output currently depends on a Kazakh system TTS voice installed on the device. The bundled ASR model is Russian-only; Kazakh speech recognition is not implemented.
- Piper output is currently generated as mono float PCM and played through a mono `AudioTrack` with `USAGE_ASSISTANCE_ACCESSIBILITY`.
- The RU/KZ response-language preference is persisted in `car_jarvis_settings`; it is not meant to be selected on every launch.

### Model packaging status

- Russian Zipformer ASR and Silero VAD are bundled as app assets and copied into private storage by `SherpaOfflineAsr.installBundledModel()`.
- The Russian Denis Piper voice is **not bundled in the current APK**. The current UI exposes a separate model download/install action. The installer downloads a pinned archive, validates its size and SHA-256, extracts an allowlist and validates the model card.
- Therefore “no manual model download” is not yet fully satisfied for Russian TTS. The architecture target is to package the voice or provide a clearly disclosed first-run setup flow; do not describe the current build as having bundled TTS.

## Background service, permissions and overlay

The listening service is started from the visible Activity after microphone permission and, on Android 13+, notification permission handling. It runs as a microphone foreground service, displays an ongoing notification, and acquires a partial wake lock while listening. A floating overlay is shown only when the user has granted overlay permission.

Android can restrict foreground microphone service startup, overlay access, accessibility actions and app launching. Force-stop, battery restrictions, vendor firmware and permission revocation can stop or limit background behavior. `START_STICKY` is not a guarantee of permanent listening.

## Bluetooth and audio routing status

The current service does not select a Bluetooth input device, start Bluetooth SCO, or call `AudioManager.setCommunicationDevice()`. `AudioRecord` uses the platform-selected input route. Therefore microphone input through a Bluetooth headset/earbud is **not guaranteed or explicitly implemented**.

The current TTS output is mono. This alone does not prove that other apps' music is being downmixed to mono: the service does not set a global mono accessibility mode or change the system output channel configuration. The reported music-stereo issue requires controlled device testing with playback before service start, during standby, during TTS, and after TTS, on both speaker and Bluetooth routes. Do not claim the stereo issue is fixed based only on source inspection.

The service now plays a short double acknowledgement using Android ToneGenerator on the current music output route, then speaks “Слушаю вас, сэр” (or the Kazakh equivalent). The chime does not request audio focus or change the system-wide channel mode. Its audibility on each Bluetooth/head-unit route still requires physical-device validation.

## Automated tests and validation boundaries

Current JVM tests cover:

- wake phrase detection in Russian and Latin spelling;
- a greeting before the wake phrase;
- a command in the same utterance as the wake phrase;
- multiple commands inside the active session;
- inactivity timeout and session reset;
- ignoring unrelated speech and unknown command tails.

The router/normalizer tests cover the deterministic phrase mapping. These JVM tests do not exercise a real microphone, VAD/ASR JNI runtime, Piper phonemizer, TTS AudioTrack, Bluetooth input/output, foreground-service restrictions, overlay permission or head-unit-specific actions.

The Android Unit Tests workflow downloads/verifies the pinned sherpa-onnx AAR and runs JVM tests. The Android APK workflow separately downloads and verifies the Russian Piper voice archive and ASR runtime/model, runs JVM tests, assembles a debug APK and uploads it as an artifact. A green unit-test workflow alone does not prove that the final APK contains all runtime models or works on a physical device.

## Open implementation work

The open draft [PR #10 — Jarvis persona, Bluetooth routing and bilingual voice](https://github.com/autolinekazahstan-debug/OPENJARVIS-MOBILE-AI-PHONE-AGENT/pull/10) contains a more complete implementation candidate than the current main branch:

- Bluetooth HFP/BLE route detection and explicit `AudioRecord.setPreferredDevice()` selection when the headset microphone is actually available.
- A policy that preserves Bluetooth A2DP stereo during active media playback by using the phone microphone instead of forcing the headset into HFP mono.
- A generated two-pulse chime with configurable volume and asynchronous playback.
- Bundled Kazakh ASR/TTS model support and voice profile selection.
- Unit tests for Bluetooth device policy, wake-chime volume policy, command routing and voice profiles.

The PR is still draft. Its latest observed unit-test and APK workflows passed on commit `061dfa1`; the APK artifact is approximately 228.5 MB as a compressed workflow artifact. This does not prove physical-device behavior, and the branch is 151 commits ahead / 4 behind main. Review and reconcile it before merge. In particular, measure final installed APK size, verify model licenses, test Bluetooth route transitions with real headsets, and ensure media playback stays stereo.

## Priority engineering work

1. Add a dedicated, efficient wake-word/KWS engine or explicitly measure the current VAD+ASR standby CPU and battery cost.
2. Resolve the product decision for Russian TTS packaging so first launch does not require a manual model download.
3. Review PR #10's Bluetooth microphone routing and stereo-preservation policy; merge only after physical-device validation. Provide a safe fallback to the built-in microphone.
4. **Implemented in source:** add a short double wake acknowledgement and spoken confirmation. Test that it is audible on the selected output route without interrupting music.
5. Investigate the reported stereo regression with reproducible device tests. Keep ASR capture mono; do not alter the system-wide audio channel mode as a workaround.
6. Extract the command executor from the Android service into testable interfaces and add execution-result/permission tests.
7. Add physical-device validation for screen-off listening, service restart, audio focus, Bluetooth route changes, RU/KZ TTS and battery use.
