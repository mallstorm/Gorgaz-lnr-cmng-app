# ЧМНГ Луганск — 0.8.1-beta02

Нативный Android-клиент для существующего личного кабинета `https://luganskgaz.chmng.ru/lk/`.

Это **не WebView** и не визуальная копия сайта. Серверные HTML/JSON-ответы преобразуются в типизированные Kotlin-модели, пользовательский интерфейс полностью реализован на Jetpack Compose.

## Текущее состояние

Приложение содержит реальный login/session layer, несколько лицевых счетов, передачу и историю показаний, квитанции/PDF, payment-link flow, account management, регистрацию/CAPTCHA, восстановление доступа, e-receipt preference, encrypted offline cache, reminders, профиль/объект, центр обслуживания, приборы учёта и аналитику расхода.

Beta02 реализует утверждённую главную страницу без смены общего дизайн-языка приложения:

- заголовок главной: `ЧМНГ · Кабинет абонента`;
- launcher/app name: `ЧМНГ Луганск`;
- спокойный существующий блок `Текущий объект` сохранён без отдельной шестерни; управление объектами остаётся внутри dropdown;
- главная финансовая карточка разделена на баланс/оплату слева и сведения об абоненте справа;
- справа показываются ФИО, замаскированный ЛС и адрес текущего объекта, на фоне используется лёгкий векторный контур пламени;
- плитки-дубли `Показания / Квитанции / Объекты / Расход` удалены с главной;
- `Оборудование` заменено на `Приборы учёта` и строится только из `meters` текущего account-scoped snapshot;
- при нескольких счётчиках кнопка `Показать все N приборов учёта · текущий объект` разворачивает только приборы выбранного адреса;
- модельный `MeterVisualCatalog` позволяет назначать локальную иллюстрацию по названию прибора; для VIZAR добавлена отдельная иллюстрация, для неизвестных моделей используется нейтральный fallback;
- секция `Информация об объекте` сохранена, но строка адреса удалена как дубль; остаются площадь, проживающие и замаскированный ЛС;
- отдельный экран `Приборы учёта` также переведён на `GasMeter` текущего выбранного объекта;
- пункт `Расход газа` удалён из меню `Ещё`: история и диаграмма расхода остаются в разделе `Показания`.

Backend/mutation hardening из beta01 сохранён: POST автоматически не повторяется, неоднозначный результат требует server-state verification, payment URL проходит security policy, а selected account scope остаётся runtime-only.

## Модули

```text
app
core:model
core:security
core:network
core:database
core:data
core:reminders
core:session
core:designsystem
feature:auth
feature:home
feature:readings
feature:receipts
feature:payments
feature:accounts
feature:settings
feature:profile
feature:service
```

## Security boundaries

- пароль не сохраняется после успешного login;
- cookies хранятся только как AES-GCM ciphertext с ключом Android Keystore;
- `payToken`, UUID и operation IDs остаются runtime-only;
- selected account selector runtime-only и очищается при logout/session expiry/new login;
- offline dashboard payload шифруется до Room;
- receipt PDFs хранятся в protected archive;
- POST/mutation requests автоматически не повторяются;
- payment URL проверяется до открытия;
- UI error copy не раскрывает raw backend details;
- release keystore/private key не хранится в Git.

## Build baseline

- Android Gradle Plugin 9.3.0
- Gradle 9.5.0
- CI: JDK 21
- Kotlin / Compose plugin 2.3.21
- KSP 2.3.10
- compileSdk / targetSdk 36
- minSdk 28
- Build Tools 36.0.0
- Compose BOM 2026.06.00
- Room 2.8.4
- WorkManager 2.11.2

Для debug CI используется `.github/workflows/android-ci.yml`. Для подписанной release-сборки есть manual-only `.github/workflows/android-release.yml`.

См. `BUILDING.md`, `ARCHITECTURE.md`, `BACKEND_PROTOCOL.md`, `SECURITY.md`, `PASS_09_REPORT.md`.

## Privacy

В проект не входят исходный PCAP, SSLKEYLOGFILE, реальные пароли/cookies/tokens, реальные ФИО/адреса/номера ЛС, реальные квитанции или signing key material.
