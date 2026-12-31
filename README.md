# VYBE
Music without limits.

Android player (Kotlin, Compose, Media3) for music on the phone and openly licensed recordings from the Internet Archive.

- **APK:** open Releases and download `VYBE.apk`. Allow "install unknown apps" when asked.
- **Build:** `./gradlew assembleRelease` (APK in `app/build/outputs/apk/release/`).
- **Tests:** `./gradlew testReleaseUnitTest connectedDebugAndroidTest`
- **Signing:** set the GitHub Actions secrets `VYBE_KEYSTORE_BASE64` and `VYBE_STORE_PASSWORD` (key alias `vybe`). Without them, builds use a throwaway debug key and no release is published. Never commit a keystore.
