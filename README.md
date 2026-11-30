# clasp

[Русский](README.ru.md) · [English](README.md)

**clasp** is an unofficial Android client for [BilimClass](https://www.bilimclass.kz), built with Kotlin and Jetpack Compose. It is not affiliated with Bilim Group Ltd / BilimLand. The official APK is not modified or decompiled.

Developer: **Кирилл (121kirillmorti)** — https://github.com/121kirillmorti

## Features

- Login with your own username and password only. No hardcoded credentials, tokens or cookies.
- Schedule by date and time with lesson numbers, current-lesson highlight, bell countdown and homework markers.
- Grades shown as percentages using the official BilimClass scale (40% → 3, 65% → 4, 85% → 5) and the official FO/SOR/SOCH weighting.
- Compact marks table and an interactive grade sandbox (forecast, weights, virtual grades, "how many fives" planner).
- Personal analytics: subject and lesson averages, grade dynamics, heatmap, absences and comments.
- Growth zone: target for the term, growth points, achievements and a weekly homework plan.
- Local profile: editable name and avatar (stored on device only).
- Tools: on-device OCR of a textbook page (copy/share recognized text for any AI assistant) and an in-app WebView for downloading books from okulyk.kz.
- Material 3 Expressive design with animated tab switching, dark/light themes, AMOLED mode, text scale and shape options.
- Russian and Kazakh interface languages.
- Offline cache (Room) and encrypted session storage (EncryptedSharedPreferences).

## Tech stack

Kotlin · Jetpack Compose · MVVM + Clean Architecture · Ktor 3 (OkHttp) · Room · Coroutines + StateFlow · Navigation Compose · ML Kit Text Recognition · Coil · EncryptedSharedPreferences · Glance widget.

## Build

Requirements: JDK 17, Android SDK (API 35), Android Studio / Gradle 8.11.1.

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

## Security

- Passwords and tokens are never logged.
- Session (tokens, cookies) is stored only in `EncryptedSharedPreferences`.
- The user must sign in with their own account; there are no embedded credentials.

## Disclaimer

This is an independent, unofficial client. It is not connected to Bilim Group Ltd, BilimLand or the official BilimClass application. Use at your own risk.

## License

Personal / educational use. See repository for details.
