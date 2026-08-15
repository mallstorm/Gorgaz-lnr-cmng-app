# GasLK 0.7.0-alpha07 — Pass 07

## Цель

Device & UX validation pass поверх зелёного `0.6.0-alpha06`: убрать риск смешивания связанных лицевых счетов, сделать напоминания устойчивыми к реальному поведению Android/WorkManager, улучшить accessibility и подготовить проект к beta stabilization без изменения подтверждённого backend-протокола.

## Реализовано

### Multi-account runtime scope

Добавлен `AccountSelectionContext`:

- выбранный backend selector существует только в памяти процесса;
- после переключения объекта все последующие `DashboardRepository` section loads автоматически используют тот же selector;
- scope распространяется на аналитику, показания, квитанции, профильные section refresh и платежный refresh, потому что они используют общий repository;
- новый login, logout и подтверждённый session expiry очищают selector;
- raw selector не сохраняется в Room/DataStore/SharedPreferences.

`DashboardRepository` дополнительно проверяет известный `profile.accountNumber` перед merge частичного snapshot. Данные двух разных известных ЛС не объединяются.

### Reminder reliability + navigation

- reminder policy вынесен в чистый `ReminderDecision`;
- первое уведомление может быть доставлено при фактическом daily worker run в окне 15–22, а не только ровно 15-го;
- follow-up может быть доставлен в окне 23–25, а не только ровно 23-го;
- это защищает от Doze, выключенного телефона, поздней установки и сдвига WorkManager;
- delivery state хранится отдельно для первого/follow-up reminder, account fingerprint и месяца;
- после подтверждённой передачи показаний reminders остаются подавлены для текущего account fingerprint;
- notification содержит только фиксированный internal target, без account/token data;
- нажатие открывает нативный раздел «Показания»;
- при app-lock target ждёт восстановления authenticated shell и выполняется после разблокировки.

### Accessibility / UX

- bottom navigation использует tab/selectable semantics;
- progress indicators важных загрузок получили понятные accessibility descriptions;
- Canvas-графики аналитики и истории имеют текстовое семантическое представление значений;
- аналитика и показания показывают объект и замаскированный ЛС, чтобы пользователь видел scope данных;
- экран настроек переведён с непрокручиваемого `Column` на `LazyColumn`;
- элементы настроек адаптированы к крупному шрифту/малой высоте;
- Switch напоминаний и app-lock получили явные accessibility descriptions;
- status в истории показаний отображается как неинтерактивный badge вместо кнопкоподобного chip.

### Regression tests

Добавлены unit tests:

- `AccountSelectionContextTest` — удержание selector в рамках одного ЛС, сброс stale selector при смене account identity, clear;
- `ReminderDecisionTest` — 15-е, delayed first reminder, 23–25 follow-up, suppression after submit, suppression after delivery и выход за окно.

### Version

- `versionName = 0.7.0-alpha07`
- `versionCode = 7007`

## CI gate

Перед выдачей APK:

1. весь проход выполняется в `work/pass-08-alpha07`, которая не запускает CI;
2. итоговый HEAD переносится в одну `feature/pass-08-alpha07`;
3. выполняется один плановый Android CI;
4. обязательны все unit tests + `:app:assembleDebug`;
5. APK забирается только из artifact итогового SHA.

## Device smoke-test alpha07

1. Login и session restore.
2. Переключить объект A → B; открыть аналитику, показания и квитанции и убедиться, что отображается B.
3. Отключить сеть после переключения и убедиться, что offline snapshot не возвращается к объекту A.
4. Проверить analytics 6/12/all и TalkBack-описание графика.
5. Проверить history graph с TalkBack.
6. Увеличить системный font scale и пройти Settings до самого низа.
7. Включить reminders, проверить permission flow.
8. Нажать тестовое reminder notification: открывается «Показания».
9. Повторить пункт 8 при включённом app-lock: сначала unlock, затем «Показания».
10. Проверить re-lock, logout wipe и session expiry.
11. Live mutation flows выполнять только с допустимыми реальными данными.

## Следующий проход

`0.8.0-beta01`: backend/production stabilization — реальный live smoke всех mutation flows, parser fixtures по фактическим ответам, payment return edge cases, account attach/delete/make-primary verification, receipt/e-receipt verification, network recovery/race-condition pass и beta release hardening.
