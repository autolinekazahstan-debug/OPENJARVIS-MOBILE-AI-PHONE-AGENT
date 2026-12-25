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
- Model: `vits-piper-kk_KZ-iseke-x_low`, converted from `rhasspy/piper-voices/kk/kk_KZ/iseke/x_low` by sherpa-onnx.
- The Hugging Face model repository declares MIT. Its `MODEL_CARD` identifies the training dataset as `IS2AI/Kazakh_TTS` under CC-BY-4.0. These are distinct notices; preserve the model repository license metadata and the dataset attribution/terms when redistributing.
- The APK build script verifies the upstream model archive by SHA-256 and separately fetches, size-checks and MD5-checks the 239-byte upstream `MODEL_CARD`, verifies its dataset/license markers, and bundles the card beside the model.
- Voice model source: https://huggingface.co/rhasspy/piper-voices/tree/main/kk/kk_KZ/iseke/x_low
- Voice card: https://huggingface.co/rhasspy/piper-voices/blob/main/kk/kk_KZ/iseke/x_low/MODEL_CARD
- Dataset: https://github.com/IS2AI/Kazakh_TTS
- Converted model archive: https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models.
