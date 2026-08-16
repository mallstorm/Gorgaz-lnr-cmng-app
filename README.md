# ЧМНГ Луганск — 0.10.0-beta06

Нативный Android-клиент для существующего личного кабинета `https://luganskgaz.chmng.ru/lk/`.

Основной личный кабинет реализован нативно на Jetpack Compose: серверные HTML/JSON-ответы преобразуются в типизированные Kotlin-модели. В `0.10.0-beta06` единственное исключение — изолированный WebView-контейнер официальной гостевой формы передачи показаний `https://www.chmng.ru/pokazania/`; он не связан с защищённой OkHttp-сессией личного кабинета и рассматривается как совместимый первый вариант до нативного Compose-экрана.

## Текущее состояние

Приложение содержит реальный login/session layer, несколько лицевых счетов, передачу и историю показаний, квитанции/PDF, payment-link flow, account management, регистрацию/CAPTCHA, восстановление доступа, e-receipt preference, encrypted offline cache, reminders, профиль/объект, центр обслуживания, приборы учёта и аналитику расхода.

Актуальная `0.10.0-beta06` включает все изменения предыдущих проходов и дополнительно:

- отдельное действие «Передать показания» без авторизации на экране входа;
- официальный гостевой процесс ЧМНГ с филиалом, управлением, 12-значным ЛС, выбором счётчика, CAPTCHA, согласием, серверной проверкой и финальным подтверждением;
- изолированный контейнер гостевой формы с HTTPS-only allowlist для `chmng.ru` и поддоменов, без file/content access, mixed content, внешних окон, загрузок и сторонних cookies;
- увеличенный просмотр CAPTCHA;
- полноэкранный просмотр квитанций с масштабированием 100–400%, перемещением увеличенной страницы и сбросом двойным касанием;
- повышенную чёткость PDF-рендеринга;
- синхронизацию раздела «Показания» с выбранным лицевым счётом и корректную работу с несколькими приборами;
- актуальную главную страницу, приборы учёта, аналитику, account-scoped данные и backend/mutation hardening.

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

## Security boundaries

- пароль не сохраняется после успешного login;
- cookies личного кабинета хранятся только как AES-GCM ciphertext с ключом Android Keystore;
- `payToken`, UUID и operation IDs остаются runtime-only;
- selected account selector runtime-only и очищается при logout/session expiry/new login;
- offline dashboard payload шифруется до Room;
- receipt PDFs хранятся в protected archive;
- POST/mutation requests автоматически не повторяются;
- payment URL проверяется до открытия;
- UI error copy не раскрывает raw backend details;
- release keystore/private key не хранится в Git;
- гостевой WebView разрешает только HTTPS `chmng.ru`/поддомены и использует отдельную cookie-сессию.

## Build baseline

- Android Gradle Plugin 9.3.0
- Gradle 9.5.0
- CI: JDK 21
- Kotlin / Compose plugin 2.3.21
- KSP 2.3.10
- compileSdk / targetSdk 36
- minSdk 28
- Build Tools 36.0.0
- Compose BOM 2026.06.00
- Room 2.8.4
- WorkManager 2.11.2

Для debug CI используется `.github/workflows/android-ci.yml`. CI выполняет unit tests и `:app:assembleDebug`, проверяет Gradle Wrapper и сохраняет debug APK/отчёты. Для подписанной release-сборки есть manual-only `.github/workflows/android-release.yml`.

См. `BUILDING.md`, `ARCHITECTURE.md`, `BACKEND_PROTOCOL.md`, `SECURITY.md`, `CHANGELOG.md`, `PASS_14_REPORT.md`.

## Privacy

В проект не входят исходный PCAP, SSLKEYLOGFILE, реальные пароли/cookies/tokens, реальные ФИО/адреса/номера ЛС, реальные квитанции или signing key material.
