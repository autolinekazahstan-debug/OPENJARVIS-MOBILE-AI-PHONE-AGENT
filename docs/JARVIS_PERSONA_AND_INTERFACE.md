# CAR JARVIS VOICE — Persona, voice profiles and cockpit UI

## Product direction

Build an original in-car assistant that evokes the calm, precise, futuristic presence of a cinematic AI. Use the reference Android assistant only as inspiration for interaction patterns: immediate wake feedback, a polished live listening surface, selectable speech voices, and hands-free operation. Do not copy its branding, artwork, source, proprietary assets, or exact interface.

## Voice persona

The default persona is **JARVIS / Sir**:
- Russian-first, with Kazakh language mode retained.
- Calm, low-energy, confident, articulate and concise.
- Natural pacing with short pauses; no exaggerated robotic distortion, theatrical growling, or cartoon imitation.
- Address the driver as «сэр» in Russian mode and «мырза» in Kazakh mode where natural.
- Wake sequence: original two-note electronic chime («пунг-пунг») → «Слушаю вас, сэр» → listen for the command.
- After a completed action, give a brief truthful confirmation; never claim an action succeeded before the Android action reports success.

The film's exact actor/character voice is not a target. Do not clone a copyrighted performance or impersonate a real actor. A future custom voice must be independently created or properly licensed and consented.

## Voice selection UX

Provide a dedicated **Голос Джарвиса** settings section:
1. **JARVIS Classic (offline)** — bundled/optional Piper voice currently available in the project (Denis). This is the reliable offline default, not marketed as a cinematic clone.
2. **Голоса Android** — enumerate installed TextToSpeech engines and voices for the selected language; allow preview, selection and persistence. Show unavailable language/voice states clearly.
3. **Дополнительные голоса** — reserved for future independently created/licensed local voices. Do not show fake options that cannot be selected or played.

Voice controls:
- Voice profile selection and sample preview.
- Speech rate presets: Медленнее / Нормально / Быстрее.
- Pitch presets only where the selected engine supports them.
- Separate volume control for wake chime and spoken responses where Android audio routing permits.
- Persist settings across app restarts and make the active profile visible.
- Switching voice must not change the ASR model or command execution path.
- If a selected voice is unavailable, fall back to the configured local Piper voice or report the fallback; never silently pretend the requested voice is active.

## Implemented in the current feature branch

The current P0 implementation now includes:
- Piper offline and Android TTS profile selection.
- Runtime enumeration of installed Russian/Kazakh Android TTS voices, with a persisted selected voice.
- A speech preview action.
- Persisted speech-rate and pitch controls; Piper uses speech rate, while Android TTS uses both rate and pitch.
- A persisted wake-chime enable/disable switch and an in-app preview of the original two-tone signal.
- Shared asynchronous chime playback, so the listening worker is not held by a fixed sleep; speech starts after playback completes, with a spoken fallback if the chime cannot be played.

Still pending before P0 can be called complete:
- A wake-chime volume setting.
- Automated tests for voice preference defaults/fallback behavior.
- A user-facing message when a previously selected Android voice disappears or becomes unavailable.

## Bluetooth hands-free implementation status

The feature branch now includes a dedicated audio-route manager. It listens for Android audio-device connect/disconnect callbacks, selects only Bluetooth SCO/HFP or BLE headset communication endpoints, and deliberately rejects A2DP-only playback devices as microphone sources. Android 12+ uses `AudioManager.setCommunicationDevice`; Android 7–11 uses the legacy SCO path with a bounded connection wait. On disconnect or service shutdown, the route request is released and the prior audio mode is restored.

The microphone capture uses the communication audio source. The wake chime and Piper/system TTS switch to communication usage while a Bluetooth communication route is active; Piper/chime output is resampled to 16 kHz for headset compatibility. The foreground notification and wake overlay display the currently selected route or phone-microphone fallback. These code paths are automated-build candidates, not proof of physical headset behavior: real HFP/BLE microphone capture, OEM routing, reconnect behavior and background operation still require tests on actual devices.

## Visual direction: JARVIS Cockpit

Original visual language inspired by a high-end automotive HUD and a holographic assistant:
- Deep graphite/near-black base, restrained cyan/electric-blue light, small warm-gold status accent; avoid excessive red and rainbow neon.
- Central animated **reactor/orb waveform** as the assistant's identity, not a copied movie HUD.
- Fine concentric rings, subtle scan sweep, audio-reactive waveform and restrained glass panels.
- Large, high-contrast status labels readable from a driver's seat; minimal text and large touch targets.
- Compact states: Standby, Wake acknowledged, Listening, Processing, Executing, Completed, Error, Bluetooth route unavailable.
- Show microphone/audio route status explicitly: Head unit / Bluetooth headset / fallback.
- Motion must be subtle and battery-conscious; respect reduced-motion settings and never obscure navigation controls.
- The overlay remains compact and dismissible; the full settings screen may contain voice and appearance controls.

## Reference-inspired interaction details

- Wake chime is a short original two-tone sound, default enabled, with preview and volume setting.
- Immediately after wake acknowledgement, display a listening animation and speak «Слушаю вас, сэр».
- A small visual pulse accompanies the chime so the driver can confirm wake-up even in a noisy cabin.
- Bluetooth headset input/output routing is displayed honestly. A connected headset is not assumed to provide an available background microphone.
- The assistant must remain useful without network access after models are installed.

## Implementation order

### P0 — reliable voice UX
- Add a sound asset for the original two-tone wake chime and play it before the spoken greeting.
- Persist chime enabled/disabled and volume preferences.
- Implement voice profile settings based on actual available TTS engines/voices; preview and persist the selected voice.
- Route the wake chime and speech through Android's active communication route when a headset microphone route is selected; retain the normal accessibility route otherwise.
- Add unit tests for preference defaults, persistence mapping, and fallback selection.

### P1 — audio route and hands-free
- Detect Bluetooth device connect/disconnect and inspect available communication endpoints.
- Use SCO/HFP routing on Android 7–11 and `setCommunicationDevice` for HFP/BLE on Android 12+.
- Reject A2DP-only output devices as microphone sources and expose the selected route/fallback status.
- Do not steal audio focus or break music unnecessarily; release communication routing after speech where possible.
- Test headset microphone and output independently on real head units and earbuds.

### P2 — cockpit UI
- Replace the plain vertically stacked home screen with a polished dark cockpit dashboard.
- Add the animated orb/waveform and explicit assistant state.
- Add voice settings, voice preview, chime preview and route status.
- Preserve Russian/Kazakh language selection, the 37-command list and existing service controls.

## Acceptance criteria

- A wake event plays the double chime, then says «Слушаю вас, сэр» using the selected available voice.
- User can preview and select an installed Android voice or the offline Piper profile; the selection survives restart.
- Missing voices produce a clear fallback message.
- No option is displayed as available unless it can actually be used.
- UI state and audio route are truthful and readable.
- Existing 37 command routes and background wake/session behavior remain intact.
- Unit tests and APK workflow pass; physical microphone, speaker and Bluetooth tests are separately recorded and are not inferred from CI success.

## Constraints

- Keep the project free of mandatory paid APIs, API keys, subscriptions and account registration.
- Keep local ASR/TTS as the default path.
- Do not add a heavyweight cloud model just to make fixed car commands work.
- Do not claim universal Bluetooth background microphone support; Android OEM firmware and headset profiles vary.
- Do not release a new APK for every small edit. Build after a coherent, tested feature block.
