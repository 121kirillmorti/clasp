<p align="center">
  <img src="docs/logo.png" width="120" alt="Логотип Clasp" />
</p>

<h1 align="center">clasp</h1>

<p align="center">
  <a href="README.ru.md">Русский</a> · <a href="README.md">English</a>
</p>

**clasp** — неофициальный Android-клиент для [BilimClass](https://www.bilimclass.kz), написанный на Kotlin и Jetpack Compose. Приложение не связано с Bilim Group Ltd / BilimLand. Официальный APK не модифицировался и не декомпилировался.

Разработчик: **Кирилл (121kirillmorti)** — https://github.com/121kirillmorti

## Скриншоты

<p align="center">
  <img src="docs/screenshots/home.png" width="19%" alt="Главная" />
  <img src="docs/screenshots/schedule.png" width="19%" alt="Расписание" />
  <img src="docs/screenshots/subjects.png" width="19%" alt="Предметы" />
  <img src="docs/screenshots/analytics.png" width="19%" alt="Аналитика" />
  <img src="docs/screenshots/growth.png" width="19%" alt="Рост" />
</p>
<p align="center">
  <img src="docs/screenshots/settings.png" width="24%" alt="Настройки" />
  <img src="docs/screenshots/ocr.png" width="24%" alt="Распознавание текста" />
  <img src="docs/screenshots/books.png" width="24%" alt="Книги" />
  <img src="docs/screenshots/more.png" width="24%" alt="Ещё" />
</p>

## Возможности

- Вход только по своему логину и паролю через официальную страницу BilimClass — Cloudflare Turnstile проходит сам сайт. Никаких захардкоженных паролей, токенов или cookie.
- Шесть вкладок: Главная, Расписание, Предметы, Аналитика, Рост и Ещё.
- Расписание по датам и времени: номера уроков, подсветка текущего урока, таймер до звонка, отметки домашки.
- Оценки в процентах по официальной шкале BilimClass (40% → 3, 65% → 4, 85% → 5) и формуле ФО 25% / СОР 25% / СОЧ 50%.
- Компактная таблица оценок и интерактивная «песочница»: прогноз, веса, виртуальные оценки, план «сколько пятёрок нужно».
- Личная аналитика: средние баллы по предметам и урокам, динамика, тепловая карта, пропуски и комментарии.
- Зона роста: цель на четверть, точки роста, достижения, план домашки на неделю.
- Локальный профиль: имя и аватар редактируются и хранятся только на устройстве.
- Инструменты: OCR страницы учебника по фото (русский + казахский, текст можно скопировать/отправить в любую нейросеть), библиотека PDF с отрисовкой страниц и встроенный браузер для скачивания книг с okulyk.kz.
- Дизайн Material 3 Expressive: анимированное переключение вкладок, тёмная/светлая темы, AMOLED, масштаб текста и фигурные формы.
- Интерфейс на русском и казахском языках.
- Офлайн-кэш (Room) и зашифрованное хранилище сессии (EncryptedSharedPreferences).

## Стек

Kotlin · Jetpack Compose · MVVM + Clean Architecture · Ktor 3 (OkHttp) · Room · Coroutines + StateFlow · Navigation Compose · Tesseract 4 (rus + kaz), OCR на устройстве · PdfRenderer · Coil · EncryptedSharedPreferences · Glance-виджет.

## Сборка

Нужны JDK 17, Android SDK (API 35), Gradle 8.11.1.

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

## Безопасность

- Пароли и токены не попадают в логи.
- Сессия хранится только в `EncryptedSharedPreferences`.
- В приложении нет встроенных учётных данных — пользователь всегда входит сам.
- Cookie, полученные из WebView после входа, очищаются перед отправкой в API (значения не в latin-1 отбрасываются).

## Дисклеймер

Это независимый неофициальный клиент. Он не имеет отношения к Bilim Group Ltd, BilimLand и официальному приложению BilimClass. Используйте на свой страх и риск.

## Лицензия

[MIT](LICENSE). Языковые данные Tesseract в `app/src/main/assets/tessdata` распространяются под своей [лицензией Apache 2.0](app/src/main/assets/tessdata/LICENSE.tessdata.txt).
