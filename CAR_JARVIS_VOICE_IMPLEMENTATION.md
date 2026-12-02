# CAR JARVIS VOICE — implementation specification

This document changes the product direction of OpenJarvis Mobile into **CAR JARVIS VOICE**, a standalone Russian-language voice-control app for Android car head units. It is an implementation target, not a claim that the features below already work.

## Product boundary

- CAR JARVIS VOICE is a separate APK. It must not replace the head unit's launcher or the TEYES system interface.
- Use TEYES Voice as a usability reference only. Do not copy proprietary code, assets, branding, or undocumented protocols.
- Primary interaction: the driver says **«Джарвис»**, the assistant answers **«Слушаю»**, listens for the next command for several seconds, executes it, speaks a truthful result, then returns to wake-word standby.
- A floating on-screen trigger and steering-wheel button are optional secondary triggers. Steering-wheel support depends on the head unit exposing a usable key event or vendor integration.
- Russian is the primary and initial UI/voice language.

## Existing foundation (verified by source inspection)

- Kotlin Android app; current Gradle config: minSdk 24, targetSdk 35, ARMv7 + ARM64.
- Offline Russian ASR uses sherpa-onnx with Silero VAD.
- Offline Russian Piper TTS is present with Android TTS fallback.
- A deterministic router and normalizer cover the 31 commands in `VOICE_COMMANDS.md`.
- Android actions use platform APIs and an opt-in Accessibility Service.

## Critical gaps before claiming TEYES-like behavior

1. There is currently no wake-word listener. The UI only starts a one-shot recording after the user presses the microphone button.
2. There is no microphone foreground service or persistent listening state machine.
3. There is no floating overlay trigger.
4. There is no steering-wheel/vendor adapter layer.
5. No real head-unit hardware validation has been performed.

## Required wake/listen state machine

`STOPPED -> WAITING_FOR_WAKE_WORD -> WAKE_ACKNOWLEDGEMENT -> LISTENING_FOR_COMMAND -> EXECUTING -> SPEAKING_RESULT -> WAITING_FOR_WAKE_WORD`

- Wake-word detection should use a dedicated local keyword-spotting model/runtime where possible; do not continuously run a large general ASR model if a lightweight KWS model can do the job.
- After wake-up, open a bounded command window (initial target: 8 seconds, configurable), ending early on VAD silence after speech.
- Handle a combined utterance such as «Джарвис, включи YouTube» without losing the command tail.
- Ignore unrelated speech while in standby; never execute a command merely because it resembles a wake phrase.
- Prevent the assistant's own TTS output from retriggering wake detection (pause detection during speech and add a short post-TTS guard interval).
- Expose clear states and a stop control. Explain microphone use and obtain runtime permission.
- Android 10–16 background microphone restrictions must be handled by API-level-specific behavior. Start microphone foreground service only from a user-visible, permitted flow; do not promise unrestricted boot-time listening. Android 14+ requires the microphone foreground-service type and permission. Device firmware may impose additional limits.

## Execution and safety

- Preserve every original command in `VOICE_COMMANDS.md`.
- Use existing deterministic command routing; no mandatory cloud LLM or API key.
- Confirm success from platform/device state where possible. If an action is unavailable on a particular head unit, say so.
- Do not claim ordinary apps can power the device on/off. TPMS values require a real supported sensor/data source.
- Accessibility access must be explicitly enabled by the user and limited to documented actions.
- Keep the stock TEYES launcher and interface intact.

## Compatibility target

Target Android 10–16 as a product goal, with API-level checks and head-unit-specific adapters. The current minSdk 24 does not prove Android 10–16 compatibility. Validate builds against the chosen compile/target SDK and test on representative head units before advertising support.

## Delivery gates

1. Source audit and design.
2. Implement wake-word state machine and foreground microphone service.
3. Implement floating trigger and adapter interfaces.
4. Add automated tests for state transitions, wake phrase variants, command-tail extraction, and no false command execution.
5. Run GitHub Actions build and JVM tests.
6. Hardware test on at least one TEYES CC3 and one non-TEYES Android head unit.
7. Only then create the final APK; do not produce repeated interim APKs.

## Status truth

As of this specification's creation, wake-word activation, persistent listening, floating overlay, and steering-wheel integration are **not implemented or hardware-verified**. This file records the agreed target and must be updated only when code and tests substantiate a status change.
