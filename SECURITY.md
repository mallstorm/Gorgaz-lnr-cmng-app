# Security — GasLK 0.6.0-alpha06

## Session

- cleartext traffic запрещён;
- password не сохраняется;
- password удаляется из UI state после успешного login;
- CookieJar сохраняется только в AES/GCM ciphertext;
- AES key создаётся в Android Keystore и не экспортируется;
- logout очищает runtime operation context и cookies;
- optional local re-lock не уничтожает действующую backend PHP-сессию.

## Offline cache

Room не получает открытый JSON snapshot.

```text
DashboardSnapshot
 → sanitized DTO JSON
 → AES/GCM using Android Keystore
 → ciphertext
 → Room
```

В SQLite открытым текстом остаются только техническое время snapshot и SHA-256 fingerprint cache key.

Raw account number не используется как Room key.

## Reminder preferences

Для отметки «показания переданы в этом месяце» номер ЛС не сохраняется. Используется усечённый SHA-256 fingerprint.

## Runtime operation secrets

Следующие данные существуют только в памяти `OperationContextStore`:

- `payToken`;
- account/user UUID;
- abonent UUID;
- equipment UUID;
- delete target id;
- другие backend operation ids.

Их запрещено передавать в Compose navigation routes, analytics и persistent cache.

## Safe UI errors

Все сетевые feature ViewModel используют `UserFacingErrorMapper` либо фиксированные безопасные сообщения для session-expiry flow.

В пользовательский UI запрещено выводить:

- raw HTTP status/code;
- exception class/message;
- socket/IP detail;
- stack trace;
- response body;
- cookie/token/operation id;
- backend SQL/PHP/runtime error text.

Feature-модуль может передать mapper только заранее определённую контекстную copy.

## Backend page classification

До domain parsing приложение отдельно распознаёт:

- возврат login/auth form вместо profile page → backend session считается завершённой;
- DDoS-Guard challenge → compatibility state, без попытки обхода anti-bot механизма.

Неизвестная HTML-страница передаётся domain parser и должна быть отвергнута как incompatible, если не содержит meaningful profile markers.

## Network logging

Debug metrics могут содержать только:

- method;
- path без query secrets;
- HTTP status;
- duration.

Не логировать body, cookies или payment URL.

## Receipts

PDF загружаются через авторизованный OkHttp client только с разрешённого backend host и проверяются по PDF signature/content-type. Файлы находятся в private application cache и раздаются наружу только через временный FileProvider grant.

## CAPTCHA

CAPTCHA отображается пользователю как получено от сервера. Приложение не пытается обходить, автоматически распознавать или подменять CAPTCHA.

## Release signing

Release keystore/private key **никогда не хранится в Git**. Manual workflow `.github/workflows/android-release.yml` получает signing material только через GitHub encrypted repository secrets:

- `GASLK_RELEASE_KEYSTORE_B64`;
- `GASLK_STORE_PASSWORD`;
- `GASLK_KEY_ALIAS`;
- `GASLK_KEY_PASSWORD`.

Keystore восстанавливается только во временный `$RUNNER_TEMP`, получает restrictive permissions и не публикуется как artifact. Итоговый release APK обязан пройти `apksigner verify` до публикации artifact.

## Never commit

- PCAP / PCAPNG;
- SSLKEYLOGFILE;
- credentials;
- `PHPSESSID`;
- `payToken`;
- real UUID;
- real account numbers;
- ФИО/адрес;
- real receipt PDF;
- signing keystore/private keys;
- signing passwords or Base64 keystore payload.

## Biometric app lock

The optional lock uses Android BiometricPrompt / device credential. GasLK never receives biometric templates. It gates access to a restored session but does not replace backend authorization.

## Receipt archive

Downloaded receipt PDFs are AES-GCM encrypted with a separate Android Keystore key in internal storage. Clear PDFs are transient cache artifacts only.

## Logout / expiry wipe

Подтверждённый logout и подтверждённое истечение backend session удаляют не только cookies/runtime tokens, но и encrypted Room snapshot, encrypted persistent receipt archive и transient receipt files. Обычный network outage этого не делает, чтобы offline-mode оставался доступен законному пользователю.

`FileProvider` экспортирует только transient `cache/receipt_view/`; persistent `files/receipt_archive/` через provider не доступен.
