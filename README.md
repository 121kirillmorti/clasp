<p align="center">
  <img src="docs/logo.png" width="120" alt="Clasp logo" />
</p>

<h1 align="center">clasp</h1>

<p align="center">
  <a href="README.ru.md">Русский</a> · <a href="README.md">English</a>
</p>

**clasp** is an unofficial Android client for [BilimClass](https://www.bilimclass.kz), built with Kotlin and Jetpack Compose. It is not affiliated with Bilim Group Ltd / BilimLand. clasp contains no code from the official app; its package was only examined to learn request addresses.

Developer: **Кирилл (121kirillmorti)** — https://github.com/121kirillmorti

## Screenshots

<p align="center">
  <img src="docs/screenshots/home.png" width="32%" alt="Home" />
  <img src="docs/screenshots/schedule.png" width="32%" alt="Schedule" />
  <img src="docs/screenshots/bells.png" width="32%" alt="Lesson times" />
</p>
<p align="center">
  <img src="docs/screenshots/books.png" width="32%" alt="Textbooks" />
  <img src="docs/screenshots/more.png" width="32%" alt="More" />
  <img src="docs/screenshots/settings.png" width="32%" alt="Settings" />
</p>

## Features

- Sign in with your own account through the official BilimClass login page, so Cloudflare Turnstile is handled by the site itself. No hardcoded credentials, tokens or cookies.
- Six tabs: Home, Schedule, Subjects, Analytics, Growth and More.
- Schedule by date and time with lesson numbers, current-lesson highlight, bell countdown and homework markers.
- Grades shown as percentages using the official BilimClass scale (40% → 3, 65% → 4, 85% → 5) and the official FO/SOR/SOCH weighting.
- Compact marks table and an interactive grade sandbox (forecast, weights, virtual grades, "how many fives" planner).
- Your own timetable: weekly and one-off lessons, copy of the current week. Useful when the server sends nothing.
- Lesson times by number in Settings, for your own bell schedule.
- Term and year report with absences, monthly homework with files, chats (read-only), class and family, account sign-ins, news.
- The official website inside the app for everything without a native screen.
- Personal analytics: subject and lesson averages, grade dynamics, heatmap, absences and comments.
- Growth zone: target for the term, growth points, achievements and a weekly homework plan.
- Local profile: editable name and avatar (stored on device only).
- Tools: on-device OCR of a textbook page (Russian + Kazakh, copy/share the recognized text with any AI assistant), an okulyk.kz textbook catalogue (grade, language, search) that downloads straight to the shelf, and a PDF library.
- Material 3 Expressive design with a shape-morphing navigation bar, six colour themes including wallpaper colours, dark/light themes, AMOLED mode, text scale and shape options.
- Russian and Kazakh interface languages.
- Offline cache (Room) and encrypted session storage (EncryptedSharedPreferences).

## Limitations

- Comparing grades with the class (how many pupils got which grade) works only in the official app: the server does not give this data to third-party software. A lesson card can open the official app if it is installed.
- Some okulyk.kz textbooks have no PDF and are distributed only by the publisher.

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
