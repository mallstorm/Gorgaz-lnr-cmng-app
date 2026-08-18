# ЧМНГ Луганск — 0.11.0-beta07

Нативный Android-клиент для существующего личного кабинета `https://luganskgaz.chmng.ru/lk/` и официального публичного сервиса передачи показаний ЧМНГ.

Основной личный кабинет и гостевая передача показаний реализованы нативно на Jetpack Compose. Серверные HTML/JSON-ответы преобразуются в типизированные Kotlin-модели; WebView больше не участвует в основном гостевом сценарии. Если недокументированный публичный контракт становится несовместимым, приложение прекращает операцию до финальной отправки и предлагает открыть официальный сайт в системном браузере.

## Текущее состояние

Приложение содержит реальный login/session layer, несколько лицевых счетов, передачу и историю показаний, квитанции/PDF, payment-link flow, account management, регистрацию/CAPTCHA, восстановление доступа, e-receipt preference, encrypted offline cache, reminders, профиль/объект, центр обслуживания, приборы учёта и аналитику расхода.

Актуальная `0.11.0-beta07` дополнительно включает:

- полностью нативный Compose-сценарий передачи показаний без авторизации;
- разбор актуальной публичной HTML-формы: филиалы, управления/участки, имена полей и CAPTCHA descriptor;
- отдельную in-memory cookie-сессию публичного сервиса, не связанную с защищённой сессией личного кабинета;
- получение списка счётчиков через `POST /pokazania/response.php`;
- серверную предварительную проверку показаний с обязательными `abonentUuid`, `equipmUuid`, `beforeValue` и runtime `pay`;
- отдельный экран подтверждения со старым и новым показанием до финальной отправки;
- explicit-success gate для финальной mutation и блокировку автоматического повтора при неоднозначном результате;
- HTTPS allowlist `chmng.ru`/поддомены для формы, JSON endpoint и CAPTCHA;
- fail-closed contract parsing: неизвестный/неполный ответ не трактуется как успех;
- безопасный fallback только в системный браузер на официальный URL;
- parser, payload, response, endpoint, cookie-session и validation regression tests;
- полноэкранный просмотр квитанций с масштабированием 100–400% и повышенной чёткостью PDF-рендеринга;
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
- публичная guest-сессия использует отдельный `GuestReadingsCookieJar` только в памяти процесса;
- `payToken`, UUID и operation IDs личного кабинета остаются runtime-only;
- guest `abonentUuid`, `equipmUuid`, `pay` и CAPTCHA token также runtime-only;
- selected account selector runtime-only и очищается при logout/session expiry/new login;
- offline dashboard payload шифруется до Room;
- receipt PDFs хранятся в protected archive;
- POST/mutation requests автоматически не повторяются;
- неоднозначная финальная guest mutation блокирует повтор в текущем сценарии;
- payment URL проверяется до открытия;
- UI error copy не раскрывает raw backend details;
- release keystore/private key не хранится в Git;
- публичный guest network разрешает только HTTPS `chmng.ru`/поддомены.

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

См. `BUILDING.md`, `ARCHITECTURE.md`, `BACKEND_PROTOCOL.md`, `SECURITY.md`, `CHANGELOG.md`, `PASS_15_REPORT.md`.

## Privacy

В проект не входят исходный PCAP, SSLKEYLOGFILE, реальные пароли/cookies/tokens, реальные ФИО/адреса/номера ЛС, реальные квитанции или signing key material.
