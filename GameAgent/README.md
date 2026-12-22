# GameAgent (v0.4) - full Gradle project

## Build the APK in the cloud (GitHub Actions)
1. Push this folder to the repository (branch `main`).
2. Open the "Actions" tab -> "Build GameAgent APK" -> wait for the green check.
   If it did not start: Actions -> Build GameAgent APK -> "Run workflow".
3. Open the finished run -> Artifacts -> "GameAgent-debug-apk" (zip) -> extract -> app-debug.apk -> install.
   A GitHub Release named `gameagent-build-<run number>` also contains the APK.

## Build with Android Studio on a PC
File -> Open -> select this folder -> wait for Gradle sync -> Build -> Build APK(s).

Notes: debug build only (not for the Play Store).
