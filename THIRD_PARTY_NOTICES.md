# Third-party notices

OpenJarvis Mobile uses or plans to use the following independently licensed components. The license of one component does not relicense the others.

## sherpa-onnx Android runtime 2.0.3
- Project: https://github.com/k2-fsa/sherpa-onnx
- License: Apache License 2.0.
- The pinned Android AAR is downloaded from the official sherpa-onnx GitHub release and SHA-256 checked by `scripts/fetch_sherpa_onnx.sh`.

## Piper phonemizer Android 1.6.1
- Project: https://github.com/csukuangfj/piper-phonemize
- Dependency: `com.github.csukuangfj.piper-phonemize:piper-phonemize:v1.6.1`.
- License: GPL-3.0-or-later, as stated by the upstream project because of its espeak-ng dependency.
- Used to convert Russian text into phoneme codepoints before passing them to sherpa-onnx TTS.
- This copyleft license is an intentional open-source dependency and must be preserved in any redistribution. The final release must include the applicable license text and notices for the exact resolved artifact and its bundled native/data components.

## Russian Piper voice
- Model: `vits-piper-ru_RU-denis-medium`.
- Only the pinned Denis model card revision and CC0 retrained weights are accepted by the installer; see `ENGINE_SELECTION.md`.
- Model terms are distinct from the phonemizer and runtime licenses.

## Other models
- The Russian ASR model and Silero VAD retain their own upstream license terms. See `ENGINE_SELECTION.md` for the selected model identities and sources.

## Kazakh offline ASR model
- Model package: `sherpa-onnx-whisper-tiny` multilingual ONNX export from the official sherpa-onnx ASR model release.
- Underlying Whisper model: OpenAI Whisper, MIT license; model files are distributed by the sherpa-onnx project for use with its runtime. Preserve upstream model/runtime notices when redistributing.
- The decoder is configured with language `kk` and task `transcribe`. This is the multilingual base model, not the separately fine-tuned Kazakh-only `akuzdeuov/whisper-base.kk` checkpoint.
- Sources: https://github.com/openai/whisper and https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models.

## Kazakh Piper voice
- Model: `vits-piper-kk_KZ-iseke-x_low`.
- Source: official sherpa-onnx TTS model release.
- Model terms and upstream voice metadata must be retained with the packaged model; the engine/runtime license does not replace the model's own terms.
- Source: https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models.
