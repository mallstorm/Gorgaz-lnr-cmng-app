# Газ ЛК — 0.7.0-alpha07

Нативный Android-клиент для существующего личного кабинета `https://luganskgaz.chmng.ru/lk/`.

Это **не WebView** и не визуальная копия сайта. Серверные HTML/JSON-ответы преобразуются в типизированные Kotlin-модели, пользовательский интерфейс полностью реализован на Jetpack Compose.

## Текущее состояние

Приложение содержит реальный login/session layer, нативный dashboard, несколько лицевых счетов, показания и историю, отправку показаний, квитанции и нативный PDF viewer, protected PDF archive, payment-link flow, account management, регистрацию/CAPTCHA, восстановление доступа, e-receipt preference, encrypted offline cache, reminders, профиль/объект, центр обслуживания, историю обращений, оборудование и отдельную аналитику расхода.

Alpha07 переводит проект из функционального alpha в этап device/UX validation. Выбранный объект теперь закрепляется в runtime-only account scope и автоматически применяется к account-sensitive repository calls, поэтому аналитика, показания, квитанции и платежные refresh не должны смешивать данные разных связанных ЛС. Offline merge дополнительно запрещает слияние snapshots с различающимися известными номерами ЛС.

Напоминания 15–25 стали устойчивыми к задержке WorkManager: первое и повторное уведомления срабатывают внутри своих окон, а не только в точную дату. Дедупликация ведётся отдельно для каждого связанного объекта по необратимому fingerprint, а нажатие на уведомление открывает нативный экран «Показания» после восстановления/разблокировки сессии.

Accessibility pass добавляет семантику для графиков и навигации, экран настроек теперь прокручивается при больших шрифтах/малой высоте, а аналитика и показания явно показывают замаскированный текущий ЛС и объект.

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
- выбранный account selector также runtime-only и очищается при logout/session expiry/new login;
- offline dashboard payload шифруется до записи в Room;
- cache keys строятся через fingerprint, а не raw account number;
- receipt PDFs хранятся в private archive в зашифрованном виде;
- clear PDF создаётся только временно для просмотра/шаринга;
- logout/session expiry очищают private cache/archive;
- локальная re-lock блокировка не уничтожает PHP-сессию и не хранит biometric templates;
- UI error copy не раскрывает raw backend details;
- release network logging не содержит body/cookies/tokens;
- release keystore/private key не хранится в репозитории и передаётся manual GitHub Actions workflow только через encrypted repository secrets.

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

Для обычной проверки используется `.github/workflows/android-ci.yml`. Для подписанной release-сборки есть отдельный manual-only `.github/workflows/android-release.yml`; он требует заранее настроенные GitHub Secrets и дополнительно проверяет итоговый APK через `apksigner`.

См. `BUILDING.md`, `ARCHITECTURE.md`, `BACKEND_PROTOCOL.md`, `SECURITY.md`, `PASS_07_REPORT.md`.

## Privacy

В проект не входят исходный PCAP, SSLKEYLOGFILE, реальные пароли/cookies/tokens, реальные ФИО/адреса/номера ЛС, реальные квитанции или signing key material.
