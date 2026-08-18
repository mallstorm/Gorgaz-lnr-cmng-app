# Pass 15 — Native Guest Readings / 0.11.0-beta07

## Цель

Заменить WebView в гостевой передаче показаний полноценным нативным Compose-сценарием, сохранив официальный серверный процесс ЧМНГ и усилив защиту от изменения недокументированного backend contract.

## Что реализовано

### 1. Native Compose flow

`GuestReadingsScreen` больше не создаёт `WebView`, `CookieManager`, `WebViewClient` или `AndroidView`.

Сценарий выполняется нативно:

```text
GET /pokazania/
  ↓
выбор филиала
  ↓
выбор управления / участка
  ↓
12-значный лицевой счёт + новое показание
  ↓
POST response.php { listMeters = 1, account-number, base }
  ↓
выбор счётчика
  ↓
CAPTCHA + consent
  ↓
server verification
  ↓
экран «Проверьте данные»
  ↓ explicit user confirmation
final POST sendEquipments = 1
  ↓ explicit success acknowledgement
успех
```

На экране предварительной проверки показываются филиал, управление, ЛС, предыдущее показание, новое показание и дата. Финальный POST не выполняется до отдельного нажатия «Отправить».

### 2. Public network boundary

Добавлен `GuestReadingsGateway` с отдельным `GuestReadingsCookieJar`.

- cookies guest-процесса хранятся только в памяти;
- cookies никогда не попадают в `PersistentCookieJar` личного кабинета;
- разрешён только HTTPS;
- разрешён только `chmng.ru` и его поддомены;
- redirects отключены и считаются compatibility change;
- финальный mutation client использует `retryOnConnectionFailure(false)`;
- CAPTCHA загружается той же in-memory guest-сессией;
- закрытие guest flow очищает guest cookies.

### 3. Contract parser

`GuestReadingsPageParser` извлекает из актуальной HTML-формы:

- филиалы;
- управления / участки;
- backend field names;
- branch/base mapping;
- поле 12-значного ЛС;
- поле текущего показания;
- selector счётчика;
- CAPTCHA token и image URL;
- consent field/value.

Это уменьшает зависимость от косметических изменений DOM. При исчезновении обязательного semantic marker parser завершает сценарий `BackendCompatibilityException` и ничего не отправляет.

### 4. JSON contract

`GuestReadingsPayloadFactory` фиксирует три стадии публичного API:

1. meter lookup — `listMeters`, account field, `base`;
2. verification — значения полей, полученных из официальной формы, `equipmUuid`, CAPTCHA, consent, `base`;
3. final submission — `meter-before`, `meter-new`, `date`, `abonentUuid`, `equipmUuid`, `sendEquipments = 1`, `base`.

`GuestReadingsResponseParser` требует:

- непустой список meters с UUID;
- для verification: `abonentUuid`, `equipmUuid`, `beforeValue`, `pay`;
- для финальной отправки: явный positive acknowledgement (`success/result/status`).

HTTP 2xx без явного подтверждения не считается успехом.

### 5. Ambiguous mutation protection

Если после финальной отправки возникает timeout/IOException, HTTP 5xx либо неизвестный response format, приложение считает результат **неопределённым**: сервер мог успеть принять запрос.

В этом состоянии:

- автоматический retry отсутствует;
- кнопка повторной отправки блокируется;
- возврат к редактированию внутри текущего confirmation state блокируется;
- пользователь может выйти из guest flow и проверить ситуацию через официальный сервис.

### 6. CAPTCHA

CAPTCHA остаётся полностью серверной:

- изображение загружается нативно;
- доступен крупный просмотр;
- пользователь вводит значение вручную;
- OCR/обход/подмена отсутствуют;
- после отклонённой verification приложение получает свежую CAPTCHA.

### 7. WebView removal

Удалены устаревшие `GuestReadingsPolicy.kt` и `GuestReadingsNavigationPolicyTest.kt`. В `feature:auth` основной guest flow больше не использует `android.webkit.*` и `AndroidView`.

Системный браузер оставлен только как fail-safe fallback на фиксированный официальный URL `https://www.chmng.ru/pokazania/`.

## Тесты

Добавлены regression tests:

- `GuestReadingsPageParserTest`;
- `GuestReadingsResponseParserTest`;
- `GuestReadingsPayloadFactoryTest`;
- `GuestReadingsEndpointPolicyTest`;
- `GuestReadingsCookieJarTest`;
- `GuestReadingsValidationTest`.

Fixture не содержит реальных ЛС, UUID, cookies или CAPTCHA.

## Release gate

Перед promotion из beta необходим device smoke-test на официальном сервисе:

1. загрузка формы и CAPTCHA;
2. выбор `Луганскгаз` и реального управления;
3. поиск счётчиков по тестовому/разрешённому ЛС;
4. verification без финальной отправки для проверки `beforeValue`;
5. одна контролируемая финальная отправка только с разрешения владельца ЛС;
6. проверка поведения при неверной CAPTCHA;
7. проверка fail-closed состояния на искусственно сломанном fixture;
8. проверка отсутствия WebView в guest flow.

## Версия

- `versionName = 0.11.0-beta07`
- `versionCode = 11007`
