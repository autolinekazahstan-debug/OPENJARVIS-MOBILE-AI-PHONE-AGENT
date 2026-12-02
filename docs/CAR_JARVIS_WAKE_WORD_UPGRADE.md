# CAR JARVIS Voice — wake-word session upgrade

This branch adds the first isolated, testable part of the wake-word flow.

## Added
- `WakeWordSessionController`: deterministic session state machine.
- Recognizes the normalized wake phrase `Джарвис`.
- Opens a configurable 7-second command window.
- Accepts the command as the next recognized phrase, or accepts a combined phrase such as `Джарвис, включи музыку`.
- Returns to idle after a command or timeout.
- Uses an injected monotonic timestamp so tests do not depend on wall-clock time.

## Important limitation
This is **not yet always-listening audio**. It does not open the microphone, detect the acoustic wake word, run a foreground microphone service, or execute commands. Those pieces must be connected to the existing Sherpa-ONNX audio pipeline after confirming the exact installed runtime API and a suitable Russian wake-word model. The current app still starts recording from its button.

## Verification
Four JVM unit tests cover wake-up, command delivery, timeout, combined wake-word-plus-command, and ignoring unrelated phrases. Run:

```bash
./gradlew :app:testDebugUnitTest
```

The final APK is intentionally not built in this step.
