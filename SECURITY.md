# Security — GasLK 0.4.0-alpha04

## Session

- cleartext traffic запрещён;
- password не сохраняется;
- password удаляется из UI state после успешного login;
- CookieJar сохраняется только в AES/GCM ciphertext;
- AES key создаётся в Android Keystore и не экспортируется;
- logout очищает runtime operation context и cookies.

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
- signing keystore/private keys.

## Biometric app lock
The optional lock uses Android BiometricPrompt / device credential. GasLK never receives biometric templates. It gates access to a restored session but does not replace backend authorization.

## Receipt archive
Downloaded receipt PDFs are AES-GCM encrypted with a separate Android Keystore key in internal storage. Clear PDFs are transient cache artifacts only.

## Logout / expiry wipe

Подтверждённый logout и подтверждённое истечение backend session удаляют не только cookies/runtime tokens, но и encrypted Room snapshot, encrypted persistent receipt archive и transient receipt files. Обычный network outage этого не делает, чтобы offline-mode оставался доступен законному пользователю.

`FileProvider` экспортирует только transient `cache/receipt_view/`; persistent `files/receipt_archive/` через provider не доступен.
