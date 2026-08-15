# GasLK 0.8.0-beta01 — Pass 08

## Цель

Перевести зелёный `0.7.0-alpha07` в первую beta без расширения неподтверждённого backend contract. Основная задача — сделать mutating flows безопасными при timeout, 5xx, задержанном обновлении HTML и неизвестном server acknowledgement.

## Реализовано

### Explicit mutation acknowledgement

`MutationResponseClassifier` классифицирует JSON response.php как `SUCCESS / REJECTED / UNKNOWN`. HTTP 2xx и отсутствие `error` больше не считаются доказательством успеха. Reading, e-receipt и make-primary требуют explicit positive acknowledgement.

### Reading stabilization

- submit остаётся без auto-retry;
- после acknowledgement выполняется fresh readings refresh;
- `ReadingMutationVerifier` ищет submitted value в meter state/history;
- acknowledged request не превращается в ложную ошибку только из-за failed follow-up refresh;
- timeout/unknown acknowledgement блокирует повторный submit до refresh;
- reminder suppression выполняется только после positive server acknowledgement.

### Electronic receipt stabilization

- toggle требует explicit acknowledgement;
- новое состояние сверяется fresh receipts state;
- unknown mutation result либо failed verification включает `preferenceRequiresRefresh`;
- повторный toggle блокируется до refresh.

### Account mutations

- add/delete server-rendered reply обрабатывается `AccountFormResponseClassifier`;
- нейтральный HTML reload больше не считается успехом;
- add/delete/make-primary перепроверяются fresh account list через `AccountMutationVerifier`;
- timeout/5xx/unknown response включает `requiresRefreshBeforeMutation`;
- UI блокирует дальнейшие account changes до refresh.

### Payment safety

- create flow разделён на read-only preparation и mutating phase;
- после ambiguous failure во второй фазе новая оплата блокируется;
- `verifyAgain()` только читает баланс и не создаёт новый payment request;
- пользователь может закрыть unresolved attempt только через отдельное предупреждение;
- `PaymentLinkPolicy` разрешает public HTTPS либо `sbp:` и отбрасывает HTTP, embedded credentials и local/private destinations;
- изменение balance не называется банковским подтверждением.

### Shared mutation failure policy

`MutationFailurePolicy` считает outcome потенциально неизвестным для `IOException`, compatibility/unknown acknowledgement и backend 5xx. Явный backend rejection и обычный 4xx не маскируются под unknown success.

### Tests

Добавлены/расширены tests:

- `MutationResponseClassifierTest`;
- `ResponsePhpClientTest` explicit ack;
- `AccountFormResponseClassifierTest`;
- `AccountMutationVerifierTest`;
- `ReadingMutationVerifierTest`;
- `PaymentLinkPolicyTest`;
- `MutationFailurePolicyTest`.

Все fixtures/tests обезличены; real PCAP/session/token/account data в репозиторий не добавляются.

## Версия

- `versionCode = 8001`
- `versionName = 0.8.0-beta01`

## CI gate

Перед выдачей beta APK весь пакет остаётся в `work/pass-09-beta01`. После diff-аудита итоговый SHA переносится одной CI-веткой `feature/pass-09-beta01`, после чего выполняется один плановый Android CI: unit tests + `:app:assembleDebug` + artifacts.

## Что нельзя считать проверенным одним CI

CI подтверждает компиляцию и автоматические regression tests, но не может доказать фактический production result серверных mutation без допустимой live-операции пользователя. Перед RC нужны device smoke tests reading/e-receipt/add/delete/make-primary/payment на реальном кабинете.

## Следующий проход

После beta01 device/live validation: `0.9.0-rc1` — release-candidate hardening, постоянный release keystore, signed release workflow, R8/release runtime проверка, security/privacy audit, upgrade/install matrix и финальный regression cycle.
