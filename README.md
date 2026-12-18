# AUREON TV – Android TV project

Target: Android TV / Google TV devices, including the Telekom MagentaTV Stick (2nd generation).

## Included source
- Kotlin + Jetpack Compose TV-oriented interface
- Xtream-compatible playlist loading
- M3U import
- Media3 / ExoPlayer playback
- XMLTV EPG import and current/next guide
- Favorites and navigation

## Build an APK
Open this project in Android Studio (JDK 17 recommended), install Android SDK 35, allow Gradle sync, then run:
`./gradlew :app:assembleDebug`

The APK output will be:
`app/build/outputs/apk/debug/app-debug.apk`

This delivery is source code, not a compiled or device-tested APK. The current execution environment has no Android SDK or Gradle installation, so APK compilation could not be performed here. Test playback and remote-control behavior on the MagentaTV Stick with your authorized provider before relying on it.
