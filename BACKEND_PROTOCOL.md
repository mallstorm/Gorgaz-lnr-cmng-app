# Backend protocol — sanitized

Compatibility id: `CHMNG_LK_2026_08`.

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
GET /lk/profile.php?open=pokazaniya
GET /lk/profile.php?open=kvitanciya
GET /lk/profile.php?open=centr
GET /lk/profile.php?open=addaccount
```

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

```json
{
  "setEmailNotify": "1",
  "isNotify": "0 | 1",
  "userID": "<runtime>",
  "payToken": "<runtime>",
  "abonent_uuid": "<runtime>",
  "numLK": "<current account>",
  "email": "<profile email>"
}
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

## PDF

Receipt URL берётся из authenticated HTML. Клиент проверяет backend host и PDF signature.

## Alpha verification note

Registration, password recovery, e-receipt toggle, account add/delete and payment creation должны пройти live device smoke-test перед release promotion: наличие поля в захваченном/web contract не заменяет проверку реального серверного результата.

## Service-center parsing
`profile.php?open=centr` is parsed for service-center name/phones and, when present, the appeal-history table. The app does not invent an online appeal submission endpoint when the backend page does not expose one.
