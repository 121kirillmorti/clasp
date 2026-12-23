<p align="center">
  <img src="docs/logo.png" width="120" alt="Clasp logo" />
</p>

<h1 align="center">clasp</h1>

<p align="center">
  <a href="README.ru.md">Русский</a> · <a href="README.md">English</a>
</p>

**clasp** is an unofficial Android client for [BilimClass](https://www.bilimclass.kz), built with Kotlin and Jetpack Compose. It is not affiliated with Bilim Group Ltd / BilimLand. The official APK is not modified or decompiled.

Developer: **Кирилл (121kirillmorti)** — https://github.com/121kirillmorti

## Screenshots

<p align="center">
  <img src="docs/screenshots/home.png" width="19%" alt="Home" />
  <img src="docs/screenshots/schedule.png" width="19%" alt="Schedule" />
  <img src="docs/screenshots/subjects.png" width="19%" alt="Subjects" />
  <img src="docs/screenshots/analytics.png" width="19%" alt="Analytics" />
  <img src="docs/screenshots/growth.png" width="19%" alt="Growth" />
</p>
<p align="center">
  <img src="docs/screenshots/settings.png" width="24%" alt="Settings" />
  <img src="docs/screenshots/ocr.png" width="24%" alt="OCR" />
  <img src="docs/screenshots/books.png" width="24%" alt="Books" />
  <img src="docs/screenshots/more.png" width="24%" alt="More" />
</p>

## Features

- Sign in with your own account through the official BilimClass login page, so Cloudflare Turnstile is handled by the site itself. No hardcoded credentials, tokens or cookies.
- Six tabs: Home, Schedule, Subjects, Analytics, Growth and More.
- Schedule by date and time with lesson numbers, current-lesson highlight, bell countdown and homework markers.
- Grades shown as percentages using the official BilimClass scale (40% → 3, 65% → 4, 85% → 5) and the official FO/SOR/SOCH weighting.
- Compact marks table and an interactive grade sandbox (forecast, weights, virtual grades, "how many fives" planner).
- Personal analytics: subject and lesson averages, grade dynamics, heatmap, absences and comments.
- Growth zone: target for the term, growth points, achievements and a weekly homework plan.
- Local profile: editable name and avatar (stored on device only).
- Tools: on-device OCR of a textbook page (Russian + Kazakh, copy/share the recognized text with any AI assistant), a PDF library with page rendering, and an in-app WebView for downloading books from okulyk.kz.
- Material 3 Expressive design with animated tab switching, dark/light themes, AMOLED mode, text scale and shape options.
- Russian and Kazakh interface languages.
- Offline cache (Room) and encrypted session storage (EncryptedSharedPreferences).

## Tech stack

Kotlin · Jetpack Compose · MVVM + Clean Architecture · Ktor 3 (OkHttp) · Room · Coroutines + StateFlow · Navigation Compose · Tesseract 4 (rus + kaz) on-device OCR · PdfRenderer · Coil · EncryptedSharedPreferences · Glance widget.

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
- Cookies received from the login WebView are sanitized before they are sent to the API (non-latin-1 values are dropped).

## Disclaimer

This is an independent, unofficial client. It is not connected to Bilim Group Ltd, BilimLand or the official BilimClass application. Use at your own risk.

## License

[MIT](LICENSE). The Tesseract language data in `app/src/main/assets/tessdata` is distributed under its own [Apache 2.0 license](app/src/main/assets/tessdata/LICENSE.tessdata.txt).
