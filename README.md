# ЧМНГ Луганск — 0.12.0-beta08

Нативный Android-клиент для существующего личного кабинета `https://luganskgaz.chmng.ru/lk/` и официального публичного сервиса передачи показаний ЧМНГ.

Основной личный кабинет и гостевая передача показаний реализованы нативно на Jetpack Compose. Серверные HTML/JSON-ответы преобразуются в типизированные Kotlin-модели; WebView больше не участвует в основном гостевом сценарии. Если недокументированный публичный контракт становится несовместимым, приложение прекращает операцию до финальной отправки и предлагает открыть официальный сайт в системном браузере.

## Текущее состояние

Приложение содержит реальный login/session layer, несколько лицевых счетов, передачу и историю показаний, квитанции/PDF, payment-link flow, account management, регистрацию/CAPTCHA, восстановление доступа, e-receipt preference, encrypted offline cache, reminders, профиль/объект, центр обслуживания, приборы учёта, аналитику расхода и три пользовательские темы оформления.

Актуальная `0.12.0-beta08` включает всё из beta07 и дополнительно:

- сохранённую без удаления классическую тему приложения;
- новую тему `Арктический синий` с глубокой холодной синей финансовой карточкой и светлой CTA-кнопкой;
- новую тему `Ледяной светлый` с морозной светло-голубой glass-композицией и синей CTA-кнопкой;
- отдельный theme-layer с `AppThemeMode`, Material3 palettes и расширенными visual tokens;
- мгновенное переключение темы в `Настройки → Оформление`;
- сохранение выбранной темы между перезапусками приложения;
- тематизацию общего background/surface/primary/secondary/tertiary, section cards и селектора текущего объекта;
- отдельные адаптивные финансовые hero-компоновки для двух новых тем;
- корректную семантику финансового состояния: `Переплата`, `Задолженность`, `Оплачено полностью`, `Расчёты` вместо двусмысленного общего `Баланс`;
- отдельные показатели `Начислено`, `Оплачено`, `К оплате`;
- обязательную большую кнопку `Оплатить` в обеих новых финансовых карточках;
- сохранённую классическую компоновку как baseline;
- durable восстановление зашифрованной серверной cookie-сессии после закрытия/перезапуска приложения;
- полностью нативный Compose-сценарий передачи показаний без авторизации;
- hardening живой AJAX-разметки публичной формы и CAPTCHA descriptor;
- explicit-success gate для финальной guest mutation и блокировку автоматического повтора при неоднозначном результате;
- HTTPS allowlist `chmng.ru`/поддомены и системный браузер только как fail-safe.

## Темы приложения

В `Настройки → Оформление` доступны:

1. **Классическая** — исходное оформление приложения, оставленное как безопасный baseline.
2. **Арктический синий** — насыщенный кобальтово-синий/циановый интерфейс по утверждённому тёмно-синему макету.
3. **Ледяной светлый** — светлый морозный голубовато-белый интерфейс по утверждённому glass-макету.

Выбранная тема применяется сразу в Compose и сохраняется локально. Тема меняет Material3 palette и расширенные design tokens, а не набор разрозненных hardcoded цветов экранов.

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
- сохранение критического cookie snapshot выполняется надёжно до перехода в восстановленную авторизованную сессию;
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

См. `BUILDING.md`, `ARCHITECTURE.md`, `BACKEND_PROTOCOL.md`, `SECURITY.md`, `CHANGELOG.md`, `PASS_15_REPORT.md`, `PASS_16_REPORT.md`.

## Privacy

В проект не входят исходный PCAP, SSLKEYLOGFILE, реальные пароли/cookies/tokens, реальные ФИО/адреса/номера ЛС, реальные квитанции или signing key material.
