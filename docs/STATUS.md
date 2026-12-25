# Project status — OpenJarvis Mobile / CAR JARVIS VOICE

Last reviewed: 2026-12-26. Scope: `main` plus open Draft PR #10; branch-only changes are not merged. Items below distinguish merged implementation from branch-only work.

## Реализовано в main

- Android foreground microphone service with a persistent `AudioRecord`.
- Russian offline VAD + Zipformer ASR and deterministic command routing.
- Russian TTS fallback path and the approved command set.
- Base wake/session state machine and wake acknowledgement changes already merged to `main`.
- JVM tests for command normalization/routing and wake-session state.

## В работе — Draft PR #10

- Explicit Bluetooth HFP/BLE communication route selection and verification of the actual `AudioRecord.routedDevice`.
- Stereo-preservation policy: while media playback is active and an A2DP output device is available, do not request HFP; keep Bluetooth A2DP stereo and capture commands using the phone microphone. This is a deliberate classic-Bluetooth trade-off, not simultaneous headset-mic + A2DP stereo.
- Kazakh Whisper-tiny ASR (`language=kk`) and Kazakh Piper TTS bundled into the APK.
- Two-pulse asynchronous wake chime, voice profiles and draggable overlay.
- Additional JVM tests for routing policy, chime policy, profiles and command aliases.

## Запланировано

- Efficient dedicated KWS instead of continuously running VAD + full ASR in standby.
- Measure CPU, RAM, battery drain and Kazakh ASR latency on the target head unit.
- Reduce installed APK footprint, potentially by offering optional language packs without breaking offline-first operation.
- Expand PCM/audio routing tests and add a repeatable device diagnostics screen.
- Validate real command execution and app/media compatibility on supported head units.

## Блокеры

- PR #10 remains Draft, changes 34 files and is 6 commits behind main; GitHub currently reports mergeable=false. The live PR page is the source of truth for its continuously changing commit count. It must be reviewed as a large integration, not merged wholesale without inspection.
- The PR description has been refreshed with the current head and evidence. Latest successful checks remain on earlier head `061dfa15954fa772464c95ad9205c4bba5cee5fb`; no new visible Actions run exists for the latest review commits.
- The last successful PR checks on the earlier head passed Android validation and APK build; its compressed workflow artifact was 228,530,818 bytes. This is not the installed APK size and does not validate the current head.
- Kazakh ASR is multilingual Whisper-tiny with a forced `kk` language, not a Kazakh-only fine-tune. Real conversational accuracy is unverified.
- The Kazakh TTS model repository declares MIT; the model card identifies its training dataset as CC-BY-4.0. The build now verifies and packages that card. Final redistribution/attribution review remains open.
- Bluetooth HFP/BLE microphone selection, A2DP stereo continuity, wake detection, chime audibility, TTS echo suppression and battery use have not been tested on a real head unit.
- No physical-device or long-duration standby test has been performed in this workflow.

## Manual head-unit validation matrix

| Scenario | Expected result | Evidence to record |
|---|---|---|
| BT music OFF + supported HFP/BLE headset connected | Jarvis may select headset microphone; verify actual input route | Notification route + `AudioRecord.routedDevice` |
| BT music ON over classic A2DP | A2DP stereo remains active; Jarvis captures from phone mic | Left/right test track remains stereo; route shows phone mic |
| BT music ON + headset mic requested | HFP is not enabled while media playback is active and an A2DP output device is available | No HFP route transition; no mono collapse |
| BT music OFF after playback stops | Router may switch to headset mic after endpoint negotiation | Route transition and recorded voice sample |
| Wake phrase «Джарвис» | Two distinct tones, then «Слушаю вас, сэр» | Video/audio recording; verify one wake per utterance |
| Speak while Jarvis TTS is playing | Assistant's own output is not re-recognized as a command | No self-trigger or repeated wake loop |
| Kazakh language selected | Offline Kazakh ASR/TTS works without network or external language pack | Test phrase set, latency, intelligibility |
| 30–60 min standby | No crash, thermal issue or unacceptable battery drain | Battery %, CPU/RAM samples, device temperature |
| Screen off / app in background | Foreground service remains active within Android/OEM limits | Screen-off test and notification state |

## Merge gate

Do not merge PR #10 until the latest head has green CI, the artifact is retained, model notices are reviewed, the documentation is current, and the manual matrix is completed on the target hardware. Merge requires explicit owner approval.
