# Optional Magpie integration

Status: design note only. No Magpie client, network dependency, or gateway connection is added to the Android app by this document.

## Core rule

OpenJarvis fixed voice commands must continue to work locally, without internet, API keys, accounts, registration, or Magpie. The current architecture uses deterministic Kotlin command routing and a local speech engine/model path. Do not route these commands through an LLM.

## Where Magpie may be used

Magpie may later provide an optional free-form chat / planning feature, but only when:
- the user explicitly opens that feature;
- a gateway endpoint is configured and reachable;
- a currently approved free model is selected;
- the app clearly indicates when the feature is offline/unavailable.

No background polling, automatic network calls on app launch, or hidden provider account discovery from the Android app.

## Safe fallback

If Magpie is unreachable, rate-limited, returns an error, or has no approved free model:
- show a clear "AI chat temporarily unavailable" message;
- do not switch to a paid model or provider;
- keep all local voice commands and Android actions available;
- never block playback controls, navigation launch, brightness/volume actions, or other local functions while waiting for a network response.

## Android networking and security

A Magpie gateway at 127.0.0.1 is reachable only from the same Android device. It is not the user's PC, another phone, or a cloud server. A remote gateway must use a private, authenticated, encrypted connection. Do not embed provider credentials in the APK or commit them to this repository.

The Samsung Galaxy A7 SM-A710F / Android 7 target is not yet confirmed as a reliable Magpie host. Keep the app independent of that deployment decision.

## Acceptance tests before enabling the optional feature

1. Airplane mode: all fixed voice commands remain available.
2. Gateway stopped: no crash, no ANR, no effect on local commands.
3. Free provider rate-limited: chat reports unavailable; no paid fallback.
4. No provider configured: app remains fully usable.
5. Gateway reachable: optional chat works only after an explicit user action.
6. Verify that no secrets or account tokens are stored in APK resources, source control, or logs.

Related project policy: https://github.com/autolinekazahstan-debug/AI-Development-Team/blob/main/docs/MAGPIE_INTEGRATION.md
