# CAR JARVIS VOICE — Russian Wake Phrase Training Brief

**Status:** implementation brief; not a trained or validated acoustic model.  
**Target phrase:** «Привет, Джарвис».  
**Fallback phrase:** «Джарвис».  
**Response:** short confirmation «Слушаю».  
**Language:** Russian (ru-RU), with optional Russian speakers from Kazakhstan and other Russian-speaking regions.

## Goal

Create a small, fully offline wake-phrase detector for the Android foreground microphone service. It must wake the assistant when a person says «Привет, Джарвис» while another app is on screen, without requiring a tap or opening the main activity. After wake-up, the existing Russian offline ASR handles commands. The wake detector must not replace command recognition.

The detector must run locally, with no API key, account, paid inference service, or network dependency. Model files and licenses must be documented. Keep the current VAD + Russian offline ASR wake phrase path as a working fallback until the new model passes the acceptance tests.

## Exact phrase and pronunciation coverage

Positive phrase set:
- «Привет, Джарвис»
- «Привет Джарвис»
- «Эй, Джарвис»
- «Джарвис» (fallback; separately calibrated and optionally disabled by default to reduce false wakes)

Accept natural Russian pronunciation differences:
- soft/hard articulation of «дж»
- reduced unstressed vowels in «привет»
- different speaking speeds and intonation
- male and female voices, adult age ranges, low/high pitch
- neutral Russian pronunciation and common Russian-speaking Kazakhstan accents

Do not accept English-only “Hey Jarvis” as the sole wake phrase. Do not treat the word «Джарвис» inside unrelated longer speech as a wake event unless the wake detector's confidence and phrase boundary checks pass.

## Data generation brief

Create a reproducible local dataset; do not use copyrighted voice samples without permission.

1. Positive audio: target at least 1,500–3,000 varied utterances before attempting production deployment. Use multiple legally usable Russian multi-speaker TTS voices plus consenting human recordings. Include natural speed/pitch variation, microphone distance, quiet cabin, ventilation, road noise, radio/music in the background, and low-volume speech.
2. Negative audio: collect at least 10–20 hours of varied Russian speech and non-speech for robust evaluation, including confusable words and phrases such as «привет», «да, Джарвис», «включи», «навигатор», «радио», «сервис», «дворники», «держи», «гараж», and unrelated conversation. These are hard negatives, not wake triggers.
3. Split by speaker and recording session, not random adjacent clips: train/validation/test must not share the same speaker recording session.
4. Preserve 16 kHz mono PCM WAV source clips for training and evaluation. Store generated audio provenance, TTS model/license, speaker identity pseudonym, noise type, SNR, and split in a manifest CSV.
5. Avoid making the positive set only from one TTS voice. Synthetic data is for breadth, not proof of real-world accuracy.

Suggested synthetic prompt template for a licensed Russian TTS:
«Произнеси фразу “Привет, Джарвис” естественно, как водитель обращается к автомобильному помощнику. Не добавляй других слов. Создай варианты: спокойно, тихо, громче, быстро, медленно, с вопросительной интонацией, с разной дистанцией до микрофона. Не меняй текст фразы».
Generate independent utterances, not one long recording repeated with trivial speed changes.

## Runtime architecture

Preferred evaluation path:
- Inspect sherpa-onnx keyword-spotting support and available Russian-compatible acoustic/token models.
- Use sherpa-onnx KWS only if a compatible Russian model/token set is actually available and its license permits redistribution.
- If no compatible Russian KWS model is available, do not pretend that an English model understands Russian. Continue using current local VAD + Russian ASR wake detection while building/evaluating a Russian KWS model.
- Keep the wake detector small, streaming, stateful, and separate from the full command ASR.
- After wake event: show the small non-focus-stealing overlay, speak «Слушаю», accept consecutive commands, and return to standby after 180 seconds of inactivity without stopping the foreground microphone service.
- Prevent self-triggering from Jarvis TTS: pause detection while assistant speech plays, then resume with a short audio-tail guard.
- Add a short cooldown after wake and after TTS to prevent duplicate activations.
- No cloud calls.

## Evaluation gates — must pass before replacing fallback

Run tests on actual Android devices/head units, not only desktop audio:
- Android 10, 11, 12, 13, 14, 15 and 16 where available.
- At least 3 different microphones/head units and representative car cabin noise.
- At least 95% wake recall at 1–3 metres in quiet conditions and at least 85% in representative cabin noise; report actual measured numbers, do not infer them.
- False wake rate target: no more than 1 per 8 hours of representative negative audio; publish measured hours and false-trigger count.
- Wake latency target: under 1.0 second after phrase completion on target head-unit hardware.
- CPU and battery use measured over a 60-minute standby run.
- Confirm that music/radio audio, navigation prompts, assistant TTS, and ordinary Russian conversation do not cause repeated false wakes.
- If any gate fails, keep the current ASR/VAD fallback and mark the model experimental.

## Build and delivery requirements

- Put the trained model, tokenizer/config, checksums, model card, license, training manifest, and evaluation report in a versioned release or downloadable artifact.
- Never commit large model weights into Git history; use GitHub release assets or an approved model hosting location with pinned checksums.
- The APK must still build and work when no network is available after models have been installed.
- CI must run unit tests, Android lint where configured, and assembleDebug. Attach APK only from a successful run.
- Do not label a build “production-ready” until the real-device evaluation gates pass.

## Engineering task order

1. Audit current Russian ASR model and verify wake phrase recognition on the actual service audio format.
2. Add a small wake-detector interface so Sherpa KWS can be plugged in without rewriting the command session.
3. Prototype and benchmark a Russian KWS model using a licensed corpus and the dataset plan above.
4. Integrate only after model quality and Android runtime compatibility are proven.
5. Keep the three-minute multi-command session and overlay behavior unchanged.
6. Produce a signed/release APK only after CI passes; provide exact tested Android versions and known limitations.

## Open-source references reviewed

- Sherpa-ONNX: https://github.com/k2-fsa/sherpa-onnx — offline Android speech toolkit with keyword-spotting functionality. A Russian-compatible KWS model and license must be verified separately; the runtime alone does not create a Russian wake model.
- openWakeWord: https://github.com/dscripka/openWakeWord — open-source wake-word training/runtime reference. Its synthetic-data guidance is useful, but do not assume its pretrained English-oriented feature/model stack detects Russian accurately. Validate multilingual compatibility before using it.
- openWakeWord synthetic data notes: https://github.com/dscripka/openWakeWord/blob/main/docs/synthetic_data_generation.md

## Non-negotiable

Do not change the user's wake phrase without asking. Do not remove the Russian offline command recognizer. Do not add a paid service, API key, required registration, or cloud dependency. Do not claim a model or APK works until measured tests prove it.
