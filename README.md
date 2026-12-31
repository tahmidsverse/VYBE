# VYBE
Music without limits.

Android player (Kotlin, Compose, Media3) for music on the phone and openly licensed recordings from the Internet Archive.

- **APK:** open Releases and download `VYBE.apk`. Allow "install unknown apps" when asked.
- **Build:** `./gradlew assembleRelease` (APK in `app/build/outputs/apk/release/`).
- **Tests:** `./gradlew testReleaseUnitTest connectedDebugAndroidTest`
- **Signing:** `signing/vybe.jks` is a personal key kept here so updates install over each other. Keep this repository private.
