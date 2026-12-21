# GameAgent — Phase 2

Android app prototype for assisted screen capture, gesture recording, visual anchor matching, and gesture replay.

## Project status

Phase 2 is a **record-and-replay prototype**, not an autonomous game-playing AI. It does not yet understand game semantics, plan actions, or learn policies from outcomes.

## Requirements

- Android Studio with JDK 17
- Android SDK 34
- Gradle 8.7 / Android Gradle Plugin 8.5.2
- Kotlin 1.9.24

## Build

```bash
gradle :app:assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions builds it on pushes and pull requests and uploads it as a workflow artifact.

## First run

1. Install and open GameAgent.
2. Grant the overlay permission.
3. Enable the GameAgent Accessibility service.
4. Start screen capture and approve Android's screen-capture prompt.
5. Show the floating panel.
6. Open a simple menu, record a short sequence, stop recording, return to the initial state, and play it back.

Scenarios are stored in the app-specific external files directory under `scenarios/default/`.

## Current limitations

- Single-finger taps and swipes only; no multi-touch, sustained hold, or continuous joystick input.
- Playback depends on visual template matching and can fail when the screen changes significantly.
- No semantic UI/game understanding, autonomous planning, reinforcement learning, or demonstration-learning model is implemented.
- Android may restrict screen capture and accessibility gestures depending on OS version and app policy.
