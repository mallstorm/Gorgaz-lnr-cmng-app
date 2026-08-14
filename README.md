# Газ ЛК — 0.4.0-alpha04

Нативный Android-клиент для существующего личного кабинета `https://luganskgaz.chmng.ru/lk/`.

Это **не WebView** и не визуальная копия сайта. Серверные HTML/JSON-ответы преобразуются в типизированные Kotlin-модели, пользовательский интерфейс полностью реализован на Jetpack Compose.

## Текущее состояние

Приложение уже содержит реальный login/session layer, нативный dashboard, несколько лицевых счетов, показания и историю, отправку показаний, квитанции и нативный PDF viewer, protected PDF archive, payment-link flow, account management, регистрацию/CAPTCHA, восстановление доступа, e-receipt preference, offline cache, reminders, профиль/объект, центр обслуживания и history обращений.

Alpha04 добавляет единый application session lifecycle, optional app-lock через системную разблокировку, очистку приватного локального состояния при logout/expiry, GET retry policy, диапазоны истории и CI-путь к первой воспроизводимой APK-сборке.

## Модули

```text
app
core:model
core:security
core:network
core:database
core:data
core:reminders
core:session
core:designsystem
feature:auth
feature:home
feature:readings
feature:receipts
feature:payments
feature:accounts
feature:settings
feature:profile
feature:service
```

## Основные security boundaries

- пароль не сохраняется после успешного login;
- cookies хранятся только как AES-GCM ciphertext с ключом Android Keystore;
- `payToken`, UUID и другие operation IDs остаются runtime-only;
- offline dashboard payload шифруется до записи в Room;
- receipt PDFs хранятся в private archive в зашифрованном виде;
- clear PDF создаётся только временно для просмотра/шаринга;
- logout/session expiry очищают private cache/archive;
- release network logging не содержит body/cookies/tokens.

## Build baseline

- AGP 9.4.0
- Gradle 9.6.0
- JDK 17+ (CI: JDK 21)
- Kotlin / Compose plugin 2.3.21
- KSP 2.3.10
- compileSdk 37
- targetSdk 36
- minSdk 28
- Compose BOM 2026.06.00
- Room 2.8.4
- WorkManager 2.11.2
- AndroidX Biometric 1.1.0

См. `BUILDING.md`, `ARCHITECTURE.md`, `BACKEND_PROTOCOL.md`, `SECURITY.md`, `PASS_04_REPORT.md`.

## Privacy

В проект не входят исходный PCAP, SSLKEYLOGFILE, реальные пароли/cookies/tokens, реальные ФИО/адреса/номера ЛС и реальные квитанции.
