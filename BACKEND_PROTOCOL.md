# Backend protocol — sanitized

Compatibility id: `CHMNG_LK_2026_09_NATIVE_02`.

Исходные реальные значения удалены. Документ описывает только структуру протокола, необходимую клиенту.

## Base/session

```text
https://luganskgaz.chmng.ru
```

Server session: PHP/Bitrix cookies over HTTPS.

## Login

```http
GET /lk/
POST /lk/?login=yes
Content-Type: application/x-www-form-urlencoded

AUTH_FORM=Y
TYPE=AUTH
backurl=/lk/
USER_LOGIN=<login>
USER_PASSWORD=<password>
Login=Войти
```

Успешный flow приводит к `/lk/profile.php`.

## Public registration

Landing page содержит registration form и CAPTCHA.

Recovered field contract:

```text
loginUser
passwrd
passwordRetype
captcha_code
captcha_word
consent
register=1
```

CAPTCHA descriptor извлекается из `GET /lk/`; image обычно находится в Bitrix captcha endpoint. Финальное поведение registration POST должно быть подтверждено live smoke-test до release promotion.

## Password recovery

Recovered form fields:

```text
changePassword=1
changePasswordLogin=<email>
```

Клиент показывает нейтральное сообщение после запроса восстановления.

## Read pages

```http
GET /lk/profile.php
GET /lk/profile.php?account=<selector>
GET /lk/pokazania.php?account=<selector>
GET /lk/kvitanci.php?account=<selector>
GET /lk/edit_profile.php?account=<selector>
GET /lk/profile.php?open=centr
```

## Current cabinet mutations

```http
POST /lk/backend_functions.php
```

Meter reading JSON fields: `action=submit_meter_reading`, `abonent_uuid`,
`equipment_uuid`, `meter_value`.

Receipt form fields: `action=get_receipt`, `uuid`, `date` (`YYYY-MM`). The
successful JSON response contains Base64 field `receipt`; decoded bytes must
start with `%PDF`.

Payment form fields are posted to `/lk/profile.php`: `action=create_payment`,
`payment_type=qr|card`, `amount`, `uuid`, `num_lk`, `sber_phone`. A successful
response must contain an allowed payment `link`.

## JSON endpoint

```http
POST /lk/response.php
Content-Type: application/json
```

### Meter reading

```json
{
  "meter-new": "<new reading>",
  "equipmUuid": "<runtime>",
  "abonentUuid": "<runtime>",
  "sendEquipments": "1",
  "payToken": "<runtime>"
}
```

UI сообщает об успешной передаче только после явного success response.

### Payment link

```json
{
  "setPay": "1",
  "UserID": "<runtime>",
  "payToken": "<runtime>",
  "UUID": "<runtime>",
  "NUMLK": "<current account>",
  "amount": "<decimal>",
  "typePay": "qr | card"
}
```

Expected response: object containing `link`.

### Electronic receipt preference

Текущее состояние читается из checkbox `#emailToggle` на `/lk/kvitanci.php`.
Изменение повторяет подтверждённый браузерный двухэтапный контракт:

```text
POST /lk/backend_functions.php
action=update_profile
notify_enable=0|1
notify_email=<profile email or empty>

POST /lk/backend_functions.php
action=update_notifications
account=<current account>
abonent_uuid=<currentUserData.uuid>
email=<profile email>
enable=0|1
```

### Make account primary

```json
{
  "numLK": "<account>",
  "userId": "<runtime>",
  "payToken": "<runtime>",
  "updateChiefLK": "1"
}
```

## Account forms

Attach:

```text
iduser
osnovNum
numLK
address
numPU
```

Delete:

```text
idLKforDelete
deleteAccount=1
```

`idLKforDelete` никогда не вычисляется из номера ЛС — он должен быть получен со страницы управления.

## Public guest readings — native contract

Публичный процесс использует отдельный origin/session и не связан с `/lk/`:

```text
https://www.chmng.ru/pokazania/
```

### Bootstrap

```http
GET /pokazania/
```

HTML используется только как contract descriptor. Native parser извлекает:

- список филиалов и их backend values/base scope;
- список управлений/участков;
- фактические `name` обязательных form fields;
- 12-значный account field;
- current-reading field;
- meter selector field;
- `captcha_code`, CAPTCHA image URL и user CAPTCHA field;
- consent field/value.

Если обязательный semantic marker исчезает, операция останавливается fail-closed.

### Meter lookup

```http
POST /pokazania/response.php
Content-Type: application/json
```

```json
{
  "listMeters": 1,
  "<account-field-from-form>": "<12 digits>",
  "base": "<selected branch base>"
}
```

Expected response:

```json
{
  "meters": [
    { "uuid": "<runtime>", "name": "<display>", "serial": "<display>" }
  ]
}
```

### Verification

Первый mutation не является финальной отправкой. Он передаёт значения полей официальной формы, выбранный `equipmUuid`, CAPTCHA/consent и `base`.

Успешный verification обязан вернуть минимум:

```json
{
  "abonentUuid": "<runtime>",
  "equipmUuid": "<runtime>",
  "beforeValue": "<previous reading>",
  "pay": "<runtime>"
}
```

`date` используется из ответа, когда присутствует; иначе native client формирует текущую дату в формате `dd.MM.yyyy` для confirmation/final contract.

### Final submission

Только после отдельного пользовательского подтверждения:

```json
{
  "meter-before": "<verified old>",
  "meter-new": "<verified new>",
  "date": "<verification date>",
  "abonentUuid": "<runtime>",
  "equipmUuid": "<runtime>",
  "sendEquipments": 1,
  "base": "<selected branch base>"
}
```

Финальная операция считается успешной только при явном positive acknowledgement (`success`, `result` или `status`). HTTP 2xx без такого маркера = compatibility/unknown, не success.

При IOException, HTTP 5xx или неизвестном ответе после final POST повтор блокируется: сервер мог выполнить запрос до разрыва соединения.

### Guest session boundary

- отдельный memory-only CookieJar;
- не используется `PersistentCookieJar` личного кабинета;
- HTTPS only;
- host allowlist: `chmng.ru` и поддомены;
- redirects запрещены;
- CAPTCHA не распознаётся автоматически;
- guest cookies очищаются при выходе из flow;
- guest account/UUID/pay/CAPTCHA token не записываются в Room/DataStore/SharedPreferences.

## PDF

Receipt URL берётся из authenticated HTML. Клиент проверяет backend host и PDF signature.

## Beta verification note

Registration, password recovery, e-receipt toggle, account add/delete, payment creation и native guest readings должны пройти live device smoke-test перед release promotion: наличие поля в recovered/web contract не заменяет проверку реального серверного результата.

## Service-center parsing

`profile.php?open=centr` is parsed for service-center name/phones and, when present, the appeal-history table. The app does not invent an online appeal submission endpoint when the backend page does not expose one.
