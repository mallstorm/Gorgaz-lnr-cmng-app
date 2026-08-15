# Pass 09 — 0.8.1-beta02 — Approved Home Dashboard

## Цель

Реализовать утверждённый пользователем вариант главной страницы без общего редизайна приложения и без изменения backend protocol.

## Реализовано

- приложение переименовано в `ЧМНГ Луганск`;
- заголовок главной изменён на `ЧМНГ · Кабинет абонента`;
- сохранён существующий мягкий блок `Текущий объект`; отдельная gear-кнопка не добавлялась;
- управление объектами остаётся внутри существующего dropdown;
- главная финансовая карточка переработана по утверждённому макету: баланс/оплата слева, абонент справа;
- правая часть показывает ФИО, masked ЛС и адрес текущего объекта;
- добавлен ненавязчивый Compose vector flame watermark без отдельного raster asset;
- удалены дублирующие shortcut tiles `Показания`, `Квитанции`, `Объекты`, `Расход`;
- удалены отдельные home-preview блоки расхода и счётчика, которые дублировали профильные разделы;
- добавлена home-секция `Приборы учёта`, основанная только на `DashboardSnapshot.meters` текущего account scope;
- при N > 1 приборов список разворачивается inline; count всегда относится к текущему объекту;
- `MeterVisualCatalog` сопоставляет название модели локальной иллюстрации;
- VIZAR получает dedicated vector illustration; unknown model — generic fallback;
- отдельный `EquipmentScreen` функционально превращён в экран `Приборы учёта` и также использует `GasMeter` текущего выбранного объекта;
- секция `Информация об объекте` больше не дублирует адрес; отображаются площадь, проживающие и masked ЛС;
- меню `Ещё` больше не содержит отдельный `Расход газа`; расход остаётся в разделе `Показания`;
- для узких экранов финансовая карточка переключается на вертикальный layout;
- account isolation, encrypted cache и beta01 mutation safety не изменялись.

## Scope isolation

Главная и экран приборов используют snapshot, который `DashboardRepository` получает через runtime `AccountSelectionContext`. Никакой новый глобальный список приборов не вводился. Поэтому `Всего N` и развёрнутый список относятся к текущему выбранному ЛС/объекту.

## Meter visuals

В beta02 реализована безопасная локальная модель визуализации:

1. backend `meter.name` нормализуется;
2. `MeterVisualCatalog` выбирает известную модель;
3. UI использует bundled drawable;
4. при неизвестной модели используется generic illustration.

Приложение не делает third-party image requests с главной страницы и не передаёт наружу адрес/ЛС ради получения картинки.

## Не менялось

- backend endpoints;
- authentication contract;
- cookies/session encryption;
- payment mutation policy;
- reading submission mutation policy;
- receipts/PDF protection;
- reminder mechanism;
- release signing workflow.

## Проверка перед RC

После зелёного CI beta02 требуется device smoke-test утверждённой главной, особенно:

- длинное ФИО/адрес;
- один и несколько приборов;
- переключение между двумя ЛС;
- offline snapshot после переключения;
- overdue/due-soon verification states;
- small screen и large font;
- dark theme.
