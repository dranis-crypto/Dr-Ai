# GameAgent - Phase 3 (Android / Kotlin)

Complete Android Studio project (package com.example.gameagent, minSdk 26, compileSdk 34).
Gradle sync needs internet (downloads org.opencv:opencv:4.9.0).

## Build

Requirements: JDK 17 and Android SDK (platform 34, build-tools 34).

From Android Studio: open the `GameAgent` folder, wait for Gradle sync, then
Build -> Build Bundle(s) / APK(s) -> Build APK(s).

From the command line (with ANDROID_HOME set):

    ./gradlew assembleDebug

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Test order
1. Main screen: overlay permission, enable Accessibility, start capture, show panel.
2. Open a simple app/game menu. Panel -> "Rec". Do 3-5 taps/swipes of a short repeatable task. "Stop rec".
3. Return to the start screen of the task. Panel -> "Play". It loops up to 30 min.
   If a step's screen patch is not found within the timeout it stops and vibrates.

Files: scenarios are saved in Android/data/com.example.gameagent/files/scenarios/default/
(scenario.json + a1.png, a2.png ...). Delete a bad anchor or re-record.

## Arabic UI (v0.2.1)
All texts are in res/values/strings.xml (Arabic, RTL). If the Accessibility service is greyed out with
"restricted setting": App info -> top "\u22ee" menu -> "Allow restricted settings", then enable the service.

## Phase 3 (autonomous mode)
Main screen -> AI card: paste an Anthropic API key (console.anthropic.com) and write the task, press Save.
Panel -> "\u0630\u0643\u0627\u0621": screenshot -> Claude -> tap/swipe -> repeat (max 40 steps). On "done" the path is saved as
scenario "auto"; "\u062a\u0634\u063a\u064a\u0644" then replays it locally with no API calls. Model default: claude-sonnet-4-5 (Prefs.model).
