# GasLK 0.6.0-alpha06 — Pass 06

## Цель

Развить зелёный `0.5.0-alpha05` в сторону полноценного пользовательского клиента без изменения подтверждённого backend-протокола: adaptive UI, отдельная аналитика расхода, понятные статусы оборудования, единая безопасная обработка ошибок и безопасный путь к подписанной release-сборке.

## Реализовано

### Adaptive UI

- authenticated shell использует bottom navigation на телефоне;
- при ширине 840dp+ включается Material 3 `NavigationRail`;
- secondary screens остаются доступны без дублирования route graph;
- dashboard, analytics и equipment ограничивают ширину контента на широких экранах;
- quick actions dashboard: показания, квитанции, объекты, расход;
- compact layout использует 2×2 quick actions, wide layout — один ряд из четырёх действий.

### Consumption analytics

Добавлен `AnalyticsScreen` / `AnalyticsViewModel`:

- network-first load через существующий `DashboardRepository`;
- encrypted offline fallback через тот же repository/cache слой;
- диапазоны 6 / 12 / всё время;
- средний расход;
- последний расход;
- максимальный расход;
- суммарный расход по выбранным валидным периодам;
- изменение к предыдущему периоду;
- bar chart до 12 последних валидных периодов;
- dashboard preview с последним/средним расходом и процентным изменением.

Клиент намеренно не вычисляет тариф, денежную стоимость или прогноз будущего потребления, если таких данных нет в backend.

### Equipment verification

Добавлена чистая `EquipmentVerificationCalculator`:

- `OVERDUE`;
- `DUE_SOON` — до 90 дней включительно;
- `VALID`;
- `UNKNOWN` при отсутствии даты.

Экран оборудования показывает counts по статусам, ближайшую будущую поверку и status badge для каждого элемента. Отсутствующая дата не угадывается. Логика покрыта unit tests.

### Safe error handling

`UserFacingErrorMapper` расширен контекстными безопасными fallback-сообщениями и подключён к:

- auth;
- home/dashboard;
- readings;
- receipts/e-receipt;
- payments;
- accounts;
- profile;
- service center;
- equipment;
- analytics.

Raw HTTP code, exception message, socket/IP detail, backend body и stack trace не должны попадать в пользовательский UI.

### Backend page classification

Добавлен `BackendPageClassifier` до domain parser:

- login/auth page → `SessionExpiredException`;
- DDoS-Guard page → compatibility error;
- остальной HTML передаётся parser и всё ещё обязан пройти meaningful-profile compatibility check.

Добавлены regression fixtures/tests:

- `session_login_fixture.html`;
- `ddos_guard_fixture.html`;
- `BackendPageClassifierTest`.

Anti-bot challenge не обходится и не автоматизируется.

### Release signing pipeline

Добавлен manual-only `.github/workflows/android-release.yml`.

Required repository secrets:

- `GASLK_RELEASE_KEYSTORE_B64`;
- `GASLK_STORE_PASSWORD`;
- `GASLK_KEY_ALIAS`;
- `GASLK_KEY_PASSWORD`.

Workflow восстанавливает keystore только во временный runner path, выполняет tests + `assembleRelease`, проверяет APK через `apksigner`, считает SHA-256 и публикует APK/checksum/mapping artifact. При отсутствии secrets workflow завершается ошибкой, а не выдаёт unsigned APK под видом release.

### Version

- `versionName = 0.6.0-alpha06`
- `versionCode = 6006`

## CI gate для этого прохода

Перед выдачей debug APK:

1. итоговый код переносится из `work/pass-07-alpha06` в одну CI-ветку;
2. выполняется один плановый `.github/workflows/android-ci.yml`;
3. обязательны `test` + `:app:assembleDebug`;
4. APK забирается только из artifact с итоговым alpha06 commit SHA.

Signed release workflow в этом проходе не запускается автоматически, потому что release signing secrets не должны придумывацца или генерироваться вместо владельца проекта.

## Device smoke-test после APK

- login + session restore;
- re-lock;
- phone bottom nav;
- 840dp+ NavigationRail;
- dashboard quick actions;
- analytics 6/12/all + graph;
- equipment verification statuses;
- offline cache;
- login-page session expiry;
- receipts archive;
- logout wipe;
- live mutation flows только с допустимыми реальными данными.

## Следующий проход

После device smoke-test alpha06: accessibility/content descriptions pass, multi-account analytics scoping, UI tests/screenshot tests, notification/deep-link refinement, release-candidate hardening и фактическая signed-release проверка после настройки владельцем release keystore secrets.
