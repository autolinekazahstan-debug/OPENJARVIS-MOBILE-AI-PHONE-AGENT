# JARVIS KZ — Cosmic HUD visual specification

Status: approved visual direction for implementation. This document extends the product requirements; it does not claim that the UI is already implemented.

## Visual identity
- Deep graphite/near-black base (#080B12 to #111722). Avoid busy starfields, decorative dashboards and excessive glass effects.
- Primary identity: a precise luminous orbital ring around a clear central "J". The ring is the state indicator, not an independent logo animation.
- Gold is reserved for the JARVIS KZ identity and rare important status accents. Red indicates wake/attention and errors. Turquoise indicates active listening and confirmed connectivity. Muted cool blue indicates standby.
- Glow is restrained and only appears on active elements. Motion is smooth, low-amplitude and non-flashing.
- Keep the display readable at automotive viewing distance. No paragraphs or tiny controls.

## Three primary states

### 1. Standby
- Compact central J mark with a slow, breathing orbital ring.
- Cool blue/steel-blue light, low brightness, no aggressive movement.
- Full interface label: "Ожидание" with hint "Скажите: «Привет, Джарвис»".
- Compact overlay: only J and a subtle ring.

### 2. Wake acknowledgement
- On confirmed wake-word detection, transition the ring outward with a brief controlled expansion.
- Play an original short two-pulse low/mid-frequency acknowledgement sound ("пунг-пунг"), not copied from a film or existing character recording.
- Use a brief red accent, then show "Слушаю вас, сэр" or the approved Kazakh equivalent.
- Never show the wake animation unless the detector reports a real wake event.

### 3. Listening
- Turquoise/cyan ring with a restrained waveform or segmented orbit.
- Motion responds to actual microphone amplitude/VAD input. If unavailable, use a calm static listening indicator; never fake voice-reactive movement.
- Show concise "Слушаю..." label.
- Show processing/executing only when those states are exposed by the service. Do not imply success before command confirmation.

## Honest system states
- Missing microphone permission: muted red warning and explicit permission guidance.
- Microphone unavailable/capture failed: show "Микрофон недоступен"; do not remain visually in Listening.
- Bluetooth output-only: distinguish output from microphone input. Never label headset microphone active unless Android confirms that input route.
- Bluetooth route changed/disconnected: show confirmed route and fallback state.
- Missing overlay permission: explain in app; do not claim floating indicator is active.
- Service stopped: show stopped, not standby.
- Model unavailable: show actual model/language limitation; do not claim offline recognition is ready.

## Layout and interaction
- Full app screen: centered orb, concise state text, only necessary setup/language/voice/permission controls.
- Floating overlay: small draggable J/orbit indicator above other apps. Tap may expand a compact status panel; hide must not stop microphone service.
- Position near upper or lower safe area, avoiding navigation controls, map guidance and touch targets. Keep within screen bounds after resolution/orientation changes.
- No flashing, rapid pulsing or obstruction of maps. Prefer low-motion behavior when Android animation scale is reduced.
- Support Russian and Kazakh strings; never mix languages in one state.
- Accessibility: meaningful content descriptions and state text; do not encode state by color alone.

## State contract for implementation
The visual layer must receive explicit state events from the voice service, not guess from translated status strings:
- STANDBY
- WAKING
- ACKNOWLEDGING
- LISTENING
- PROCESSING (only while actual processing is occurring)
- EXECUTING (only while a command is being dispatched)
- ERROR
- STOPPED

Each event may carry a short localized status and confirmed audio-route metadata. The service remains the source of truth; the UI is a projection of service state. Missing events must not be interpreted as success.

## Acceptance criteria
1. Standby is calm and recognizably different from listening.
2. Wake animation and acknowledgement sound occur only after a real wake event.
3. Listening animation uses real microphone/VAD activity, or remains static when unavailable.
4. Bluetooth input and output are displayed separately and only when confirmed by Android.
5. Permission, microphone, model, overlay and service failures are visibly distinct and actionable.
6. Compact overlay remains legible, draggable where supported, and does not block primary app controls.
7. Russian and Kazakh labels are complete and consistent.
8. Unit tests cover state-to-visual mapping; device acceptance covers microphone, overlay, Bluetooth routing, screen sizes and battery use.
9. No claim of physical-device compatibility until tested on the target head unit.

## Implementation order
1. Introduce a typed state model shared between foreground voice service and UI.
2. Build the orb renderer and standby/wake/listening/error transitions.
3. Connect real wake, VAD, command and route events.
4. Add the compact overlay projection of the same state model.
5. Add localization and accessibility.
6. Add unit tests, run Android CI and produce an APK artifact.
7. Test on the actual head unit and Bluetooth headset before calling release complete.
