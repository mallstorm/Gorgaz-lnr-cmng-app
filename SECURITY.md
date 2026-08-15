# Security — GasLK 0.8.0-beta01

## Session

- cleartext traffic запрещён;
- password не сохраняется и удаляется из UI state после успешного login;
- CookieJar сохраняется только в AES/GCM ciphertext;
- AES key создаётся в Android Keystore и не экспортируется;
- logout очищает runtime operation context и cookies;
- optional local re-lock не уничтожает действующую backend PHP-сессию.

## Selected account scope

`AccountSelectionContext` хранит текущий backend selector и номер ЛС **только в памяти процесса**. Selector не записывается в Room/DataStore/SharedPreferences и очищается при logout, подтверждённом session expiry и новом login.

`DashboardRepository` автоматически применяет runtime selector ко всем account-sensitive section loads. При merge частичной HTML-секции snapshots с двумя различающимися известными номерами ЛС не объединяются.

## Mutation safety

POST/mutation requests не имеют автоматического retry. HTTP 2xx сам по себе не считается подтверждением изменения.

Для JSON-операций `/lk/response.php` используется explicit acknowledgement policy: `success/result/status` должен однозначно подтверждать успех. Ошибка или отказ переводятся в rejected; незнакомый ответ считается compatibility/unknown state.

Если после отправки mutation возникает timeout, `IOException`, 5xx либо неоднозначный формат ответа, приложение исходит из того, что сервер **мог успеть выполнить запрос**. Повтор операции блокируется до свежего чтения server state. Это правило применяется к передаче показаний, e-receipt preference, управлению связанными ЛС и payment creation.

Account add/delete/make-primary после запроса перепроверяются по свежему списку объектов. Переданные показания сверяются с обновлённым счётчиком/историей. E-receipt toggle сверяется с новым preference state.

Payment creation разделён на read-only preparation и mutation phase. Неоднозначный результат mutation блокирует новую оплату до проверки баланса либо явного решения пользователя закрыть попытку. Изменение баланса не объявляется банковским подтверждением платежа.

## Payment URL boundary

Backend payment URL перед открытием проходит allow-policy:

- разрешён публичный `https://` без embedded userinfo/credentials;
- разрешён `sbp:` URI;
- запрещены cleartext HTTP, localhost/`.local`, private/link-local/loopback raw IP и очевидные локальные IPv6 destinations.

Приложение не принимает и не хранит реквизиты карты.

## Offline cache

Room не получает открытый JSON snapshot.

```text
DashboardSnapshot
 → sanitized DTO JSON
 → AES/GCM using Android Keystore
 → ciphertext
 → Room
```

В SQLite открытым текстом остаются только техническое время snapshot и SHA-256 fingerprint cache key. Raw account number не используется как Room key.

## Reminder preferences

Для состояния напоминаний и отметки «показания переданы» raw номер ЛС не сохраняется. Используется усечённый SHA-256 fingerprint. Состояние доставки первого и повторного уведомления ведётся отдельно для каждого fingerprint и календарного месяца.

Нажатие на reminder notification передаёт только фиксированную destination-константу `readings`; account number/token в `Intent` не помещаются. Если app-lock активен, destination выполняется только после локальной разблокировки/восстановления authenticated shell.

## Runtime operation secrets

Следующие данные существуют только в памяти `OperationContextStore`: `payToken`, account/user UUID, abonent UUID, equipment UUID, delete target id и другие backend operation ids. Их запрещено передавать в Compose navigation routes, analytics и persistent cache.

## Safe UI errors

Все сетевые feature ViewModel используют безопасную пользовательскую copy. В UI запрещено выводить raw HTTP status/code, exception/socket/IP details, stack trace, response body, cookie/token/operation id и backend SQL/PHP/runtime error text.

## Backend page classification

До domain parsing приложение распознаёт возврат login/auth form как session expiry и DDoS-Guard challenge как compatibility state. Anti-bot механизм не обходится. Неизвестная HTML-страница отвергается, если не содержит meaningful profile markers.

## Network logging

Debug metrics могут содержать только method, path без query secrets, HTTP status и duration. Не логировать body, cookies или payment URL.

## Receipts

PDF загружаются через авторизованный OkHttp client только с разрешённого backend host и проверяются по PDF signature/content-type. Persistent archive шифруется AES-GCM отдельным Android Keystore key; clear PDF существует только как transient view/share file через ограниченный FileProvider grant.

## CAPTCHA

CAPTCHA отображается пользователю как получено от сервера. Приложение не пытается обходить, автоматически распознавать или подменять CAPTCHA.

## Release signing

Release keystore/private key **никогда не хранится в Git**. Manual workflow `.github/workflows/android-release.yml` получает signing material только через GitHub encrypted repository secrets:

- `GASLK_RELEASE_KEYSTORE_B64`;
- `GASLK_STORE_PASSWORD`;
- `GASLK_KEY_ALIAS`;
- `GASLK_KEY_PASSWORD`.

Keystore восстанавливается только во временный `$RUNNER_TEMP` и не публикуется как artifact. Итоговый release APK обязан пройти `apksigner verify`.

## Never commit

PCAP/PCAPNG, SSLKEYLOGFILE, credentials, `PHPSESSID`, `payToken`, real UUID, реальные номера ЛС/ФИО/адреса/квитанции, signing keystore/private keys, signing passwords или Base64 keystore payload.

## Biometric app lock

Optional lock uses Android BiometricPrompt/device credential. GasLK never receives biometric templates. It gates access to a restored session but does not replace backend authorization.

## Logout / expiry wipe

Подтверждённый logout и подтверждённое истечение backend session удаляют cookies/runtime tokens, runtime account selector, encrypted Room snapshot, encrypted receipt archive и transient receipt files. Обычный network outage этого не делает.
