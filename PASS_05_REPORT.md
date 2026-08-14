# GasLK 0.5.0-alpha05 — Pass 05

## Цель

Первый крупный проход, выполняемый непосредственно в GitHub поверх подтверждённого компилируемого baseline `0.4.0-alpha04`/CI. Основной фокус: усиление безопасности активной сессии, полезный нативный раздел оборудования, единая безопасная обработка ошибок и задел аналитики расхода.

## Реализовано

### Session / security

- `SessionCoordinator` получил lifecycle hooks foreground/background.
- При включённой локальной блокировке приложение повторно блокирует чувствительный UI после заданного времени в фоне.
- Поддерживаемые интервалы: 0, 30, 120 и 300 секунд.
- Серверная PHP-сессия при локальной блокировке не уничтожается.
- Настройка хранит только локальный preference; биометрические данные приложение не получает.
- Вычисление момента блокировки вынесено в чистую `RelockPolicy` и покрыто unit tests.

### Equipment

Добавлен полноценный нативный экран `EquipmentScreen` внутри feature:home:

- список оборудования из реального `DashboardRepository`;
- название и тип;
- дата следующей поверки;
- визуальное выделение просроченной поверки;
- ближайшая будущая поверка в summary;
- offline indicator для сохранённых данных;
- корректная обработка session expiry;
- отдельный `EquipmentViewModel`.

Экран доступен из раздела «Ещё» → «Оборудование».

### Error handling

Добавлен `UserFacingErrorMapper`:

- session expired;
- backend compatibility;
- authentication rejected;
- missing operation context;
- backend operation failure;
- HTTP 429 / 5xx / other;
- IOException online/offline-cache variants;
- generic safe fallback.

Mapper намеренно не раскрывает HTTP status, stack trace, socket detail или backend body пользователю. Dashboard переведён на централизованный mapper. Добавлены regression unit tests.

### Consumption analytics foundation

Добавлен `ConsumptionInsightsCalculator`:

- число валидных периодов;
- суммарный расход;
- средний расход;
- максимум;
- последний/предыдущий расход;
- процент изменения последнего периода.

Отрицательные значения исключаются. Тарифы/стоимость из расхода не выводятся. Добавлены unit tests.

### Version

- `versionName = 0.5.0-alpha05`
- `versionCode = 5005`

## Release gate

Перед выдачей APK обязательны:

1. `./gradlew test :app:assembleDebug`
2. успешный GitHub Actions Android CI;
3. наличие `app-debug.apk` artifact;
4. smoke-test на устройстве: login, dashboard, Equipment, Settings re-lock, background/foreground, readings, receipts.

## Следующий проход

После device smoke-test alpha05: adaptive layout/tablet pass, визуальный polish оборудования и аналитики, расширение общего ErrorMapper на все feature ViewModel, release signing pipeline и parser fixtures на дополнительные реальные состояния backend.
