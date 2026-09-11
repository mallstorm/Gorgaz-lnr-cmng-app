# Pass 16 — Theme system / 0.12.0-beta08

## Goal

Добавить две утверждённые темы интерфейса, не удаляя и не ломая исходную классическую тему приложения.

## Result

В приложении теперь три пользовательских темы:

1. `CLASSIC` — исходная тема и исходная финансовая компоновка.
2. `ARCTIC_BLUE` — глубокий холодный кобальтово-синий/циановый вариант по утверждённому макету №1.
3. `ICE_GLASS` — светлый морозный blue-glass вариант по утверждённому макету №2.

## Theme architecture

Theme layer расположен в `core:designsystem` и содержит:

- `AppThemeMode` — стабильные идентификаторы тем;
- `AppThemeDecor` — расширенные design tokens для hero/cards/navigation accents;
- отдельные Material3 color schemes;
- `LocalAppThemeMode` и `LocalAppThemeDecor`;
- `AppThemeController` — сохранение/восстановление выбора и Compose State для мгновенного применения;
- `GasTheme` как единый root provider.

Текущая classic theme не удалена. Для неё по-прежнему поддерживается прежняя system dark/light схема. Две утверждённые темы намеренно соответствуют светлым макетам и используют собственные холодные палитры.

## Settings

В `Настройки → Оформление` добавлен theme picker:

- Классическая;
- Арктический синий;
- Ледяной светлый.

Каждый вариант имеет цветное preview. Выбор применяется сразу, без logout и без пересоздания пользовательской сессии, и сохраняется между запусками приложения.

## Financial hero

Classic theme оставляет существующий hero-layout как baseline.

Для `ARCTIC_BLUE` и `ICE_GLASS` добавлена отдельная адаптивная компоновка:

- увеличенная по высоте карточка;
- состояние расчётов и крупная сумма;
- отдельный блок абонента;
- лицевой счёт с копированием;
- адрес объекта;
- `Начислено`;
- `Оплачено`;
- `К оплате`;
- обязательная широкая кнопка `Оплатить`;
- responsive fallback для узких экранов.

### Correct financial semantics

Общий неоднозначный заголовок `Баланс` больше не используется как fallback финансового статуса.

Отображаются состояния:

- `Задолженность` — сервер указал debt;
- `Переплата` — сервер указал overpayment;
- `Оплачено полностью` — серверное zero state;
- `Расчёты` — неизвестный тип без выдумывания задолженности.

`К оплате` берётся из подтверждённого debt headline только для `BalanceKind.DEBT`. Для overpayment/zero/unknown приложение не вычисляет долг по формуле `начислено - оплачено`, потому что такая формула может проигнорировать старые долги, авансы и перерасчёты.

## Shared themed surfaces

Через MaterialTheme и extended tokens автоматически тематизируются:

- background;
- top bars;
- text fields and standard controls;
- primary/secondary/tertiary actions;
- section cards;
- current-object selector;
- status containers;
- meter section;
- navigation accents.

`SectionCard` теперь использует theme decor container/outline tokens. Ice Glass получает более выраженную холодную границу/воздушность, Arctic — более нейтральную поверхность вокруг насыщенного hero.

## Preservation / safety

- authentication/session logic не менялась;
- guest readings network contract не менялся;
- payment backend flow не менялся;
- `Оплатить` продолжает вести в существующий native payment flow;
- никакие реальные ФИО, ЛС, cookies или tokens в theme settings не сохраняются;
- тема не влияет на persistent authenticated cookie session.

## Version

- `versionName = 0.12.0-beta08`
- `versionCode = 12008`

## Release gate

Итоговый PR направлен в `main`, чтобы штатный `pull_request` workflow репозитория запускал полный GitHub Actions gate.

Перед promotion необходимо:

1. зелёный `test :app:assembleDebug` в GitHub Actions;
2. установить beta08 поверх beta07 и убедиться, что сохранённая auth session не удалена;
3. переключить все три темы и перезапустить приложение после каждого выбора;
4. проверить главный экран на узком и обычном телефоне;
5. открыть payment flow из обеих новых тем;
6. проверить Settings, Readings, Receipts и More на читаемость;
7. повторно проверить нативную guest readings форму.
