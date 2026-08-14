# Газ ЛК — 0.5.0-alpha05

Нативный Android-клиент для существующего личного кабинета `https://luganskgaz.chmng.ru/lk/`.

Это **не WebView** и не визуальная копия сайта. Серверные HTML/JSON-ответы преобразуются в типизированные Kotlin-модели, пользовательский интерфейс полностью реализован на Jetpack Compose.

## Текущее состояние

Приложение содержит реальный login/session layer, нативный dashboard, несколько лицевых счетов, показания и историю, отправку показаний, квитанции и нативный PDF viewer, protected PDF archive, payment-link flow, account management, регистрацию/CAPTCHA, восстановление доступа, e-receipt preference, encrypted offline cache, reminders, профиль/объект, центр обслуживания и историю обращений.

Alpha05 добавляет повторную локальную блокировку чувствительного интерфейса после ухода в фон с настраиваемым таймаутом, отдельный нативный экран оборудования, централизованный безопасный ErrorMapper и тестируемый слой аналитики расхода. Серверная сессия при локальной re-lock блокировке сохраняется.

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
- локальная re-lock блокировка не уничтожает PHP-сессию и не хранит biometric templates;
- release network logging не содержит body/cookies/tokens.

## Build baseline

- Android Gradle Plugin 9.3.0
- Gradle 9.5.0
- CI: JDK 21
- Kotlin / Compose plugin 2.3.21
- KSP 2.3.10
- compileSdk 36
- targetSdk 36
- minSdk 28
- Build Tools 36.0.0
- Compose BOM 2026.06.00
- Room 2.8.4
- WorkManager 2.11.2
- AndroidX Biometric 1.1.0

API 36 используется как воспроизводимый stable CI baseline. Переход на API 37 будет отдельным controlled upgrade после стабильной доступности SDK/совместимых зависимостей на hosted runners.

См. `BUILDING.md`, `ARCHITECTURE.md`, `BACKEND_PROTOCOL.md`, `SECURITY.md`, `PASS_05_REPORT.md`.

## Privacy

В проект не входят исходный PCAP, SSLKEYLOGFILE, реальные пароли/cookies/tokens, реальные ФИО/адреса/номера ЛС и реальные квитанции.
