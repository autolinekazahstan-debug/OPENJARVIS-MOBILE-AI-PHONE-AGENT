# CAR JARVIS VOICE — wake-word listening

## Implemented in this branch
- `WakeWordSessionController`: deterministic session logic for the Russian wake phrase `Джарвис`, a 7-second command window, and combined wake phrase + command utterances.
- `VoiceListeningService`: user-started microphone foreground service with a single long-lived `AudioRecord`, Silero VAD speech segmentation, and local Russian Zipformer decoding.
- Android manifest declares microphone foreground-service permissions, microphone service type, and wake lock.
- Main screen starts/stops the listening service; the persistent notification also has a stop action.
- Commands are routed locally. Media, volume, YouTube, navigation, camera, accessibility actions and brightness have handlers with Android/OEM limitations reported to the user.
- Piper TTS speaks the wake response and command result when the local Russian voice model is installed. Buffered playback audio is discarded before listening resumes.

## How to use
1. Open CAR JARVIS VOICE.
2. Install the Russian offline recognition model and the Russian Piper voice.
3. Grant microphone permission. Enable the Jarvis Accessibility service and write-settings permission only if you need those corresponding actions.
4. Tap **Запустить «Джарвис»** while the app is visible. Android 14+ restricts starting microphone foreground services from the background.
5. Say **«Джарвис»**, wait for **«Слушаю»**, then say one of the supported commands. Stop from the app or persistent notification.

## Important limits
- Wake-word detection is based on local speech recognition of VAD-delimited utterances, not a dedicated acoustic keyword-spotting model. False activations and missed activations are possible; CPU load depends on the head unit.
- The service is not auto-started after boot. The user must start it from the visible app because Android restricts background microphone-service starts.
- Screen wake, phone power-off, radio app selection, and tire pressure cannot be guaranteed by an ordinary app on every device. Tire pressure requires compatible TPMS/OBD hardware. Some actions require the user-enabled Accessibility service or WRITE_SETTINGS access.
- Android OEM power management may still stop long-running work. Test on the actual TEYES CC3 hardware before calling it production-ready.

## Verification status
- The Kotlin service and manifest changes are committed to this branch.
- A successful CI run for the earlier state-machine-only commit does **not** validate this service implementation. A fresh GitHub Actions run for the current head commit is still required.
- No final APK has been published from this change. Physical microphone, wake-word accuracy, audio echo, command execution and screen-off behavior still require device testing.
