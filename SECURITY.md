# Security — GasLK 0.14.12-beta26

## Session

- cleartext traffic запрещён;
- после успешного login логин и пароль сохраняются только в AES/GCM ciphertext в private SharedPreferences; AES key создаётся в Android Keystore и не экспортируется;
- открытый пароль удаляется из UI state после успешного login и загружается из ciphertext только на время автоматической повторной авторизации;
- CookieJar личного кабинета сохраняется только в AES/GCM ciphertext;
- AES key создаётся в Android Keystore и не экспортируется;
- logout очищает runtime operation context, cookies и сохранённые учётные данные;
- optional local re-lock не уничтожает действующую backend PHP-сессию.

## Public guest readings session

Публичная передача показаний имеет отдельную security boundary:

- `GuestReadingsCookieJar` существует только в памяти процесса;
- он никогда не объединяется с `PersistentCookieJar` `/lk/`;
- разрешены только HTTPS `chmng.ru` и поддомены;
- redirects запрещены;
- guest cookies очищаются при выходе/`ViewModel.onCleared()`;
- номер ЛС, CAPTCHA token/word, `abonentUuid`, `equipmUuid` и `pay` не сохраняются на диск;
- WebView не используется в основном guest flow;
- системный браузер может открываться только как explicit fallback на фиксированный официальный URL.

## Selected account scope

`AccountSelectionContext` хранит текущий backend selector и номер ЛС **только в памяти процесса**. Selector не записывается в Room/DataStore/SharedPreferences и очищается при logout, подтверждённом session expiry и новом login.

`DashboardRepository` автоматически применяет runtime selector ко всем account-sensitive section loads. При merge частичной HTML-секции snapshots с двумя различающимися известными номерами ЛС не объединяются.

## Mutation safety

POST/mutation requests не имеют автоматического retry. HTTP 2xx сам по себе не считается подтверждением изменения.

Для JSON-операций используется explicit acknowledgement policy: `success/result/status` должен однозначно подтверждать успех. Ошибка или отказ переводятся в rejected; незнакомый ответ считается compatibility/unknown state.

Если после финального guest POST возникает timeout, `IOException`, 5xx либо неоднозначный формат ответа, приложение исходит из того, что сервер **мог успеть выполнить запрос**. `retryOnConnectionFailure(false)` отключает транспортный replay, а UI блокирует повтор в текущем confirmation state.

Для authenticated mutations сохраняется прежняя verification policy: account add/delete/make-primary перепроверяются по свежему списку объектов, показания — по свежему счётчику/истории, e-receipt toggle — по preference state.

Payment creation разделён на read-only preparation и mutation phase. Неоднозначный результат mutation блокирует новую оплату до проверки баланса либо явного решения пользователя закрыть попытку. Изменение баланса не объявляется банковским подтверждением платежа.

## Payment URL boundary

Backend payment URL перед открытием проходит allow-policy:

- разрешён публичный `https://` без embedded userinfo/credentials;
- разрешён `sbp:` URI;
- запрещены cleartext HTTP, localhost/`.local`, private/link-local/loopback raw IP и очевидные локальные IPv6 destinations.

Приложение не принимает и не хранит реквизиты карты.

## Offline cache

Файловый кэш (`noBackupFilesDir/dashboard_cache`) не получает открытый JSON snapshot.

```text
DashboardSnapshot
 → sanitized DTO JSON
 → AES/GCM using Android Keystore
 → ciphertext
 → <fingerprint>.cache (atomic rename)
```

Открытым текстом остаются только техническое время snapshot (первая строка файла) и SHA-256 fingerprint в имени файла. Raw account number в имени не используется.

## Reminder preferences

Для состояния напоминаний и отметки «показания переданы» raw номер ЛС не сохраняется. Используется усечённый SHA-256 fingerprint. Состояние доставки первого и повторного уведомления ведётся отдельно для каждого fingerprint и календарного месяца.

Нажатие на reminder notification передаёт только фиксированную destination-константу `readings`; account number/token в `Intent` не помещаются. Если app-lock активен, destination выполняется только после локальной разблокировки/восстановления authenticated shell.

## Runtime operation secrets

Следующие authenticated данные существуют только в памяти `OperationContextStore`: `payToken`, account/user UUID, abonent UUID, equipment UUID, delete target id и другие backend operation ids.

Public guest runtime values (`abonentUuid`, `equipmUuid`, `pay`, CAPTCHA token) существуют только в `GuestReadingsViewModel`/gateway flow. Их запрещено передавать в navigation routes, analytics или persistent cache.

## Safe UI errors

Все сетевые feature ViewModel используют безопасную пользовательскую copy. В UI запрещено выводить raw HTTP status/code, exception/socket/IP details, stack trace, response body, cookie/token/operation id и backend SQL/PHP/runtime error text.

## Backend page classification

До domain parsing приложение распознаёт DDoS-Guard challenge как compatibility state. Anti-bot механизм не обходится. Guest parser требует обязательные semantic markers публичной формы и fail-closed при несовместимости.

## Network logging

Debug metrics могут содержать только method, path без query secrets, HTTP status и duration. Не логировать body, cookies, guest form values или payment URL.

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

PCAP/PCAPNG, SSLKEYLOGFILE, credentials, `PHPSESSID`, guest cookies, CAPTCHA answers, `payToken`, real UUID, реальные номера ЛС/ФИО/адреса/квитанции, signing keystore/private keys, signing passwords или Base64 keystore payload.

## Biometric app lock

Optional lock uses Android BiometricPrompt/device credential. GasLK never receives biometric templates. It gates access to a restored session but does not replace backend authorization.

## Logout / expiry wipe

Ручной logout и подтверждённый отказ автоматической авторизации удаляют cookies/runtime tokens, сохранённые учётные данные, runtime account selector, encrypted Room snapshot, encrypted receipt archive и transient receipt files. Истечение backend cookie сначала запускает автоматический вход по локальному ciphertext и само по себе не удаляет данные. Обычный network outage, 5xx или compatibility challenge сохранённый вход не стирают. Guest cookies очищаются независимо при завершении публичного flow.
