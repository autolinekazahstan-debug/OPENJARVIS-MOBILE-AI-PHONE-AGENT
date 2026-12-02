# CAR JARVIS VOICE — open-source component review

Research checked against public GitHub repositories on 2026-12-02.

## Selected foundation

- The app keeps its existing Sherpa-ONNX offline Russian ASR/VAD and Piper-compatible offline TTS pipeline. This best fits the required Russian wake phrase and fixed Russian command set without a cloud key or account.
- The Android microphone foreground service, 3-minute session controller, overlay and command router remain native Kotlin so Android permissions and car-head-unit behavior can be handled directly.

## Repositories reviewed

| Repository | License / fit | Decision |
|---|---|---|
| https://github.com/voicute/onnx-wakeword | MIT; Android ONNX runtime; supported languages currently exclude Russian. Custom model training is a hosted service. | Do not replace the Russian wake phrase with it yet. Revisit when Russian models and licensing/cost are suitable. |
| https://github.com/msnilsen/openwakeword-android | Apache-2.0 runtime, but bundled wake-word models are CC BY-NC-SA 4.0 and the ready model is “Hey Jarvis”, not “Привет, Джарвис”. | Do not bundle the pretrained model in this release; license and phrase mismatch. |
| https://github.com/kangrio/Assistant | MIT; car/head-unit Android utility with BYD-specific integration and wake-word options. | Reviewed as a reference for car-specific setup; no BYD-only integration copied into this generic Android app. |
| https://github.com/takeoutfm/takeout_assistant | Offline Vosk Android assistant concept; no repository license file was found during review. | Do not copy source code without a clear license. |

## Important engineering limitation

The current Russian wake phrase is detected by local VAD plus Russian offline speech recognition, not a dedicated low-power Russian keyword model. It avoids cloud services and API keys, but consumes more CPU/battery than a trained keyword spotter and needs real-device tuning. Android 14+ also requires the microphone foreground service to be started from a visible user action; no normal app can guarantee microphone auto-start after force-stop or every reboot.

## Third-party license handling

Keep the existing `THIRD_PARTY_NOTICES.md` and pinned Sherpa-ONNX download script. Do not add models from repositories with incompatible or unclear licenses.
