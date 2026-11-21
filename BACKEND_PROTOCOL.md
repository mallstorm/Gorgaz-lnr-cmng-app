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

## Public guest readings — native contract (captured from the live page, 2026-11-21)

Отдельный origin/session, не связан с `/lk/`:

```text
https://www.chmng.ru/pokazania/            (страница формы, assets/scripts/send-form.js)
https://www.chmng.ru/pokazania/response.php (JSON endpoint)
```

### Страница формы

- Филиал: `input[name=branch]` + `ul > li[data-id][data-value]` (combobox, не `<select>`):
  `luganskgaz`, `hersongaz`, `zaporozhgaz`, `donbassgaz`.
- `base` вычисляется скриптом по названию: Луганскгаз → `luganskgaz`, Херсонгаз → `hersongaz`,
  Запорожгаз → `zapozhgaz` (так в скрипте сайта), Донбассгаз → `donbassgaz`.
- Управление (только для `luganskgaz`): `input[name=uch]` + `li[data-value]`;
  `onclick="changePlaceholder('81010ХХХХХХХ …')"` даёт префикс ЛС участка.
- ЛС `account-number` (12 цифр для `luganskgaz`), показание `meter-reading`,
  `equipmUuid`, `captcha_code` (hidden) + `captcha_word`, картинка `/bitrix/tools/captcha.php?captcha_code=…`,
  `consent=1`.

### Список счётчиков

```json
{ "listMeters": 1, "account-number": "<ЛС>", "base": "<base>" }
→ { "meters": [ { "uuid": "…", "name": "…", "serial": "…" } ] }
```

Если счётчик один (или ни одного), `equipmUuid` заполняется автоматически (или остаётся пустым).

### Проверка (шаг 1)

```json
{ "branch": "«Луганскгаз» филиал ООО «ЧМНГ»", "uch": "<управление или пусто>",
  "account-number": "…", "meter-reading": "…", "equipmUuid": "…",
  "captcha_code": "…", "captcha_word": "…", "consent": "1", "base": "luganskgaz" }
```

Успех (HTTP 2xx): `{ "result": "success", "abonentUuid", "equipmUuid", "beforeValue", "pay" }`
(`pay` — задолженность (>0) или переплата (<0) на 1-е число месяца).
Ошибка (HTTP 4xx): `{ "error": "<текст>", "captcha_code": "<новый>", "link": "<url картинки>" }`.

### Отправка (шаг 2)

```json
{ "branch": "…", "uch": "…", "account-number": "…", "meter-old": "<beforeValue>",
  "meter-new": "<показание>", "data": "dd.MM.yyyy", "equipmUuid": "…",
  "abonentUuid": "…", "sendEquipments": "1", "base": "…" }
```

Сайт показывает «Ваши показания приняты!» на любой JSON-ответ с HTTP 2xx или 400. Приложение
дополнительно показывает текст `error`, если он пришёл. При обрыве связи после отправки повтор
блокируется.

## PDF

Receipt URL берётся из authenticated HTML. Клиент проверяет backend host и PDF signature.

## Beta verification note

Registration, password recovery, e-receipt toggle, account add/delete, payment creation и native guest readings должны пройти live device smoke-test перед release promotion: наличие поля в recovered/web contract не заменяет проверку реального серверного результата.

## Service-center parsing

`profile.php?open=centr` is parsed for service-center name/phones and, when present, the appeal-history table. The app does not invent an online appeal submission endpoint when the backend page does not expose one.
