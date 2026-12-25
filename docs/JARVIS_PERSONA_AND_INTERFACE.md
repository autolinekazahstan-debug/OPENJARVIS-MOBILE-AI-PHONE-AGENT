# CAR JARVIS VOICE — Persona, voice profiles and cockpit UI

## Product direction

Build an original in-car assistant with a calm, precise, futuristic presence. Reference products may inform interaction patterns only; do not copy branding, artwork, proprietary assets or exact interface.

## Voice persona

- Russian-first, with Kazakh response mode retained.
- Calm, clear, confident and concise.
- Russian greeting: «Слушаю вас, сэр». Kazakh greeting: «Тыңдап тұрмын, мырза».
- Wake sequence: «Джарвис» → two distinct short electronic beeps («пип-пип») → spoken greeting → command capture. The two beeps confirm wake detection and finish before the greeting.
- Confirm only actions that Android actually reports as successful. State limitations honestly.
- Do not clone a film actor's performance or use unlicensed voice samples.

## Voice selection UX

- **JARVIS Classic (offline):** local Piper voice Denis; not marketed as a cinematic voice clone.
- **Android voices:** enumerate installed TTS voices, preview and persist the selected voice.
- Persist speech rate, pitch (where supported), chime enabled state and chime volume.
- If a saved Android voice disappears, report the fallback and use Piper when it is installed and applicable.
- Kazakh TTS availability depends on the installed Android engine and voice data.

## Implemented in feature/jarvis-persona-voice-ui

The following are present in the current branch and passed the latest automated build:
- Piper and Android TTS profile selection.
- Runtime enumeration and selection of installed Android TTS voices.
- Speech preview and persisted speech rate/pitch.
- Original generated two-tone wake chime, preview, enable/disable and persisted volume.
- Asynchronous chime playback before the spoken wake greeting.
- Fallback handling when a previously selected Android voice is unavailable.
- Bluetooth communication-route manager: Android 12+ communication-device selection, legacy SCO/HFP path on Android 7–11, and rejection of A2DP-only devices as microphone sources.
- Communication-route status in the foreground notification and wake overlay.
- Offline Russian ASR, Silero VAD, four-minute command session and deterministic command router are retained.

Latest automated validation for commit 6108e89e8dc0acb54baf635e3888ae04d695afe1:
- Android Unit Tests: successful, workflow run 51648874919.
- Android APK: successful, workflow run 51648874970.
- Debug APK artifact: OpenJarvis-debug-apk, artifact 17794461433.
These results prove compilation, configured asset checks and JVM tests only. They do not prove real microphone capture, wake recognition, Bluetooth routing or command execution on a physical head unit.

## Remaining work and acceptance gates

### Command session timing
- A wake phrase opens a four-minute command session; every recognized supported command refreshes the inactivity deadline.
- During the session, accept commands without repeating «Джарвис».
- Four minutes without a new supported command closes only the command session, speaks «До свидания, сэр» and returns to wake-word standby.
- Saying «Отдохни» or «До свидания, сэр» also closes only the command session. It must not stop the foreground microphone service, AudioRecord, VAD or ASR.
- Standby keeps the foreground microphone service active and continuously accepts a fresh «Привет, Джарвис» wake phrase. A new wake phrase plays the two-tone chime and greeting, then opens a fresh four-minute command session without reopening the app.
- The floating J button remains available during standby. The user can explicitly stop the microphone service from its notification.
- Unknown speech does not refresh the timer.

### P0 — real-world voice reliability (not yet accepted)
- Test the always-on microphone loop on the actual target Android phone/head unit.
- Verify wake phrase detection, chime timing, greeting, command capture and four-minute timeout/re-arm.
- Confirm service recovery, notification controls, permission handling and behavior after screen-off/app switching.
- Check false wakeups, missed wakeups, CPU load, heat and battery consumption.
- Fix any reproducible device-specific defects before calling the voice loop complete.

### P1 — Bluetooth hands-free (code implemented; hardware acceptance pending)
- Verify Bluetooth HFP microphone input and audio output independently on at least one headset and the target head unit.
- Test connection before service start, hot-connect, disconnect/reconnect, route loss during capture and fallback to the device microphone.
- Record the actual selected input/output route; a connected Bluetooth audio device is not proof that its microphone is active.
- Test Android 7–11 SCO and Android 12+ communication-device behavior on representative hardware.
- Confirm music/audio focus is restored correctly after speech and service shutdown.

### P2 — product UI and usability
- Replace the plain settings-first screen with the original JARVIS Cockpit dashboard.
- Add clear Standby / Listening / Processing / Executing / Completed / Error states and a restrained reactor/orb waveform.
- Keep large readable controls, compact overlay, route status and reduced-motion/battery-conscious animation.
- Preserve command list, language settings, voice preview and service controls.

### Language support
- Current bundled offline ASR is Russian. Kazakh TTS may use an installed Android voice, but this is not Kazakh speech recognition.
- Add and validate a compatible offline Kazakh ASR model before advertising Kazakh voice-command support.
- Do not silently claim that Russian recognition understands Kazakh commands.

### Wake-word architecture
- Current wake detection uses VAD plus local ASR, not a dedicated low-power keyword-spotting model.
- Evaluate a lightweight offline KWS model for «Джарвис» after baseline reliability and battery measurements.
- Until then, document false-trigger and battery trade-offs; do not imply that VAD is equivalent to a dedicated wake-word engine.

## Constraints

- No mandatory paid APIs, API keys, cloud services or account registration.
- Keep ASR/TTS local after model installation.
- Do not add an LLM server for the fixed 37-command router.
- Do not claim universal Bluetooth or background-microphone support. Android versions, OEM firmware and headset profiles differ.
- Keep PR #10 in Draft until physical device acceptance is recorded.
- Do not publish a new APK for every small edit. Build after a coherent, tested feature block.
