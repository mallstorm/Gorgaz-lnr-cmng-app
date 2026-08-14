# Changelog

## 0.5.0-alpha05 — 2026-08-15

- первый крупный GitHub-native проход поверх подтверждённого зелёного CI baseline;
- versionCode 5005 / versionName 0.5.0-alpha05;
- автоматическая локальная re-lock блокировка после ухода приложения в фон;
- настраиваемый таймаут повторной разблокировки: сразу / 30 секунд / 2 минуты / 5 минут;
- отдельная чистая `RelockPolicy` с unit tests;
- новый нативный экран «Оборудование» с типами приборов, сроками поверки, offline-состоянием и ближайшей поверкой;
- отдельный `EquipmentViewModel` поверх существующего network-first `DashboardRepository`;
- централизованный безопасный `UserFacingErrorMapper` без HTTP-кодов, stack trace и backend body в UI;
- unit tests для error mapping;
- `ConsumptionInsightsCalculator`: сумма, средний/максимальный расход и изменение последнего периода;
- unit tests аналитики расхода;
- сохранена полностью нативная архитектура без WebView.

## 0.4.0-alpha04 — 2026-08-14

- единый application `SessionCoordinator`;
- состояния Guest / Locked / Validating / Authenticated / AuthenticatedOffline / CompatibilityError;
- локальная BiometricPrompt/device-credential блокировка с Android-version compatibility policy;
- разделение session-expired и explicit logout событий;
- очистка Room cache и private receipt archive при logout/session expiry;
- новый нативный `feature:profile`;
- новый нативный `feature:service`;
- parsing истории обращений + regression fixture;
- idempotent GET retry/backoff 0/300/900 ms для IOException/502/503/504;
- POST mutation без автоматического retry;
- history filters 6/12/all;
- AES-GCM protected receipt archive с отдельным Keystore key;
- минимально разрешённый FileProvider path только для transient PDF view;
- GitHub Actions Android CI workflow для debug APK и unit tests;
- документация и security model обновлены.

## 0.3.0-alpha03 — 2026-08-14

- Room offline cache;
- AES-GCM шифрование dashboard snapshot перед SQLite;
- fingerprint cache keys вместо raw account number;
- `core:data` / network-first repository + offline fallback;
- регистрация с server CAPTCHA;
- восстановление доступа;
- электронные квитанции `setEmailNotify`;
- WorkManager reminders периода 15–25;
- Android 13+ notification permission;
- payment return verification;
- parser fixtures для public auth/compatibility.

## 0.2.0-alpha02 — 2026-08-14

- runtime-only operation context;
- передача показаний;
- история/график;
- native PDF viewer/share;
- управление лицевыми счетами;
- payment link flow;
- bottom navigation.

## 0.1.0-alpha01 — 2026-08-14

- Android foundation;
- protected persistent cookies;
- login flow;
- HTML compatibility parser;
- first native dashboard;
- account switching;
- safe logout.
