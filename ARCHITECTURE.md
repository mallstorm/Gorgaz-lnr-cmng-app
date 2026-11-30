# Architecture — GasLK

```text
app
 ├─ root auth navigation
 ├─ authenticated shell
 ├─ bottom navigation
 └─ Hilt composition root

feature:auth
feature:home
feature:readings
feature:receipts
feature:payments
feature:accounts
feature:settings
        │
        ▼
core:data
 └─ DashboardRepository
      ├─ network-first
      ├─ encrypted offline fallback
      └─ section snapshot merge
        │
   ┌────┴─────────┐
   ▼              ▼
core:network   core:database
   │              │
   │              ├─ file cache (one file per account)
   │              └─ encrypted dashboard payload
   │
   ├─ AuthGateway
   ├─ ProfileGateway
   ├─ ReadingGateway
   ├─ ReceiptGateway
   ├─ ElectronicReceiptGateway
   ├─ PaymentGateway
   ├─ AccountGateway
   ├─ ResponsePhpClient
   ├─ PersistentCookieJar
   ├─ SessionContext
   ├─ OperationContextStore
   └─ parsers/
       ├─ ProfilePageParser
       └─ PublicAuthPageParser

core:reminders
 ├─ ReminderSettingsStore
 ├─ ReminderScheduler
 └─ ReadingReminderWorker

core:security
 └─ Android Keystore AES/GCM
```

## Hard boundaries

1. Compose UI не получает HTML.
2. UI не получает `payToken`, backend UUID, delete target ID или session cookie.
3. `ProfilePageParser` разделяет результат на:
   - `DashboardSnapshot` для UI/domain;
   - `BackendOperationContext` только для runtime gateways.
4. `OperationContextStore` не сохраняется на диск.
5. Offline cache не содержит operation tokens.
6. Файловый кэш хранит зашифрованный snapshot payload; ключ шифрования находится в Android Keystore.
7. Имя файла кэша — SHA-256 fingerprint, а не raw account selector/номер ЛС.
8. Запись на backend всегда network-only. Offline cache предназначен только для чтения.

## Offline strategy

```text
Feature
  ↓
DashboardRepository
  ↓ network attempt
ProfileGateway
  ↓
success ────────→ encrypted cache update → UI NETWORK
  │
  └ IOException / HTTP 5xx
           ↓
      encrypted cache
           ↓
        UI CACHE
```

`SessionExpiredException` и `BackendCompatibilityException` **не маскируются** кэшем: пользователь должен либо перелогиниться, либо получить явное сообщение об изменении backend format.

Section pages (`pokazaniya`, `kvitanciya`, `addaccount`) могут содержать частичный snapshot. Перед сохранением Repository объединяет непустые section-данные с последним cached snapshot, чтобы не разрушать offline dashboard.

## Reading flow

```text
ReadingsScreen
 → network snapshot + runtime meter context
 → local validation
 → confirmation
 → ReadingGateway
 → POST /lk/response.php
 → require explicit backend success
 → mark local reminder progress
 → force network reload
 → update encrypted cache
```

В offline state кнопка отправки отключена.

## Electronic receipt flow

```text
GET profile.php?open=kvitanciya
 → parse preference + runtime operation context
 → Switch
 → ElectronicReceiptGateway
 → POST response.php setEmailNotify
 → force reload receipt section
```

## Payment flow

```text
PaymentsScreen
 → force live profile refresh
 → obtain fresh runtime payment context
 → create payment URL
 → Custom Tab / banking app
 → app resume
 → force live profile refresh
 → compare server balance with baseline
```

Возврат из внешнего приложения не считается банковским подтверждением.

## Registration flow

```text
GET /lk/
 → parse captcha_code + image URL
 → authenticated-cookie image GET
 → user manually enters CAPTCHA
 → POST public registration form
```

Автоматическое распознавание/обход CAPTCHA отсутствует.

## Reminder flow

WorkManager выполняет daily reliability check. Уведомления показываются только в пределах 15–25 числа, сейчас в два контрольных дня (15 и 23), если текущий объект не отмечен локально как успешно отправивший показания в этом месяце.

В preferences хранится только one-way fingerprint текущего ЛС.

## Pass 04 additions
`core:session` owns the application login lifecycle. `feature:profile` and `feature:service` are native Compose features. Receipt PDFs are encrypted at rest and materialized only into transient cache for rendering/sharing. Idempotent GET retry policy is isolated from write operations.

## Session cleanup boundary (alpha04 hardening)

`SessionCoordinator` также владеет очисткой локального приватного состояния. При явном logout или подтверждённом `SessionExpiredException` выполняются:

```text
AuthGateway.clearLocalSession()
        ↓
DashboardCacheStore.clear()
        ↓
PrivateFilesCleaner.clear()
        ↓
Guest
```

Это не выполняется при обычном сетевом timeout: в этом случае сессия переходит в `AuthenticatedOffline`, и зашифрованный cache остаётся доступным.

## Device unlock compatibility

`core:security/DeviceUnlockPolicy` изолирует различия Android API. На Android 11+ используется `BIOMETRIC_STRONG | DEVICE_CREDENTIAL`; на более старых поддерживаемых API используется совместимый device-credential/biometric flow. Приложение никогда не получает biometric template.

## CI build gate

`.github/workflows/android-ci.yml` поднимает JDK/Gradle, запускает debug assemble и parser/model tests и публикует debug APK только после успешной компиляции.
