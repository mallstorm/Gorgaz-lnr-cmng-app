# Changelog

## 0.14.43-beta58 — 2026-09-27

- Поля входа помечены стандартными Android Autofill semantics для менеджеров паролей.
- Поле «E-mail / логин» объявляется как username + email, поле пароля — как password.
- Для регистрации используются NewUsername/NewPassword, восстановление доступа получает username/email autofill hints.
- Для поля пароля добавлен Password keyboard type.
- versionCode 14058 / versionName 0.14.43-beta58.

## 0.14.42-beta57 — 2026-09-27

- Гостевая форма передачи показаний больше не оставляет нижнюю кнопку за границей видимой области после раскрытия филиала/управления.
- В WebView добавлен локальный наблюдатель за динамическим изменением формы: после выбора в выпадающем списке выполняется только необходимый мягкий доскролл.
- Добавлен небольшой нижний резерв прокрутки, чтобы полностью видеть кнопку «ПЕРЕДАТЬ ПОКАЗАНИЯ» и нижнее скругление официальной формы.
- versionCode 14057 / versionName 0.14.42-beta57.

## 0.14.13-beta27 — 2026-09-24

- Cache-first загрузка главной, показаний и квитанций с фоновым обновлением.
- Исключён немедленный повторный `profile.php` после подтверждённого входа.
- Ограничены повторы/таймауты GET, отмена вкладки отменяет её сетевой вызов.
- Кэш и архив PDF перенесены с UI-потока; ограничена память предпросмотра квитанций.
- versionCode 14027 / versionName 0.14.13-beta27.

## 0.14.12-beta26 — 2026-09-23

- исправлено определение актуального серверного переключателя `#emailToggle`: включение и отключение электронных квитанций снова доступно из приложения;
- добавлены регрессионные тесты включённого и выключенного состояния настройки электронной квитанции;
- добавлено локальное сохранение логина и пароля в AES-GCM ciphertext с ключом Android Keystore;
- при истечении PHP/cookie-сессии приложение автоматически выполняет повторный вход и не показывает форму авторизации;
- автоматический вход выполняется только после системной разблокировки, если включена локальная биометрическая защита;
- ручной выход и подтверждённый отказ авторизации удаляют сохранённые учётные данные; временная сеть, 5xx и compatibility challenge их не стирают;
- добавлены темы «Мягкий салатовый» и «Серебристый блеск»;
- versionCode 14026 / versionName 0.14.12-beta26.

## 0.14.11-beta25 — 2026-09-22

- протокол нового ЛК подтверждён по TLS-decrypted Chrome capture без сохранения пользовательских cookies и идентификаторов;
- показания закреплены за `/lk/pokazania.php` и `submit_meter_reading` с `abonent_uuid`, `equipment_uuid`, `meter_value`;
- квитанции закреплены за `/lk/kvitanci.php`; `get_receipt` проверяется как Base64 и PDF до открытия;
- создание оплаты использует фактический контракт `create_payment` с `payment_type`, `amount`, `uuid`, `num_lk`, `sber_phone`;
- runtime operation context хранится раздельно по каждому ЛС и merge-ится между показаниями, квитанциями и оплатой, поэтому фоновые загрузки экранов больше не обнуляют UUID соседнего раздела;
- UUID квитанции извлекается приоритетно из `currentUserData`, показаний — из `profileData`/`pokazaniaData`;
- подразделение разбирается из `.service-info` и `tel:`-ссылок; 12-значные лицевые счета больше не попадают в список телефонов;
- referer для квитанций и электронных уведомлений совпадает с фактическим браузерным разделом;
- добавлены regression-тесты account-scoped operation context, нового JS-object contract и фильтра телефонов;
- versionCode 14025 / versionName 0.14.11-beta25.

## 0.10.0-beta06 — 2026-08-16

- на экране входа добавлено отдельное действие «Передать показания» без авторизации;
- гостевая форма открывается внутри приложения на отдельном экране;
- используется официальный сервис `https://www.chmng.ru/pokazania/` без копирования или подмены серверного процесса;
- сохранены обязательные филиал, управление, 12-значный ЛС, показание, выбор счётчика, CAPTCHA, согласие и серверное подтверждение;
- встроенная навигация разрешает только HTTPS-хосты `chmng.ru` и его поддомены;
- отключены файловый доступ, mixed content, автоматические окна, загрузки и сторонние cookies;
- добавлены повторная загрузка, возврат по истории формы и безопасный fallback в системный браузер;
- добавлены unit-тесты доменной allowlist-политики;
- CAPTCHA регистрации масштабируется по ширине контейнера без обрезания;
- по нажатию доступен увеличенный просмотр CAPTCHA с сохранением чётких пикселей;
- полноэкранный просмотр квитанций поддерживает увеличение двумя пальцами от 100% до 400%, перемещение увеличенной страницы и сброс двойным касанием;
- PDF-страницы рендерятся с повышенной чёткостью для комфортного чтения после увеличения;
- служебная плашка над гостевой формой удалена: официальный экран открывается сразу на всю доступную ширину, а начальная позиция возвращается к полному логотипу;
- versionCode 10006 / versionName 0.10.0-beta06.

## 0.9.0-beta05 — 2026-08-16

- раздел «Показания» реактивно синхронизируется с выбранным на главной лицевым счётом;
- при смене объекта принудительно обновляются snapshot и runtime operation context;
- одинаково названные приборы больше не объединяются в один счётчик;
- добавлен разбор всех meter cards по отдельным equipment markers;
- история показаний определяется по семантическим заголовкам колонок;
- исправлена ошибка `23 732 → 23732`: фактическое показание остаётся `732`;
- в scope-панели показаны абонент, адрес, замаскированный ЛС и количество приборов;
- добавлен информативный выбор нескольких приборов с номером и последним показанием;
- добавлены account-selection и multi-meter regression tests;
- versionCode 9005 / versionName 0.9.0-beta05.

## 0.8.1-beta02 — 2026-08-15

- launcher/app name изменён на `ЧМНГ Луганск`, заголовок главной — `ЧМНГ · Кабинет абонента`;
- утверждённый дизайн главной реализован без смены общего Material 3 визуального языка приложения;
- `Текущий объект` сохранён в прежнем спокойном виде; управление объектами остаётся внутри dropdown, отдельная шестерня не добавляется;
- финансовая карточка разделена на баланс/оплату слева и сведения об абоненте справа;
- справа показываются ФИО, замаскированный ЛС и адрес выбранного объекта; добавлен лёгкий векторный контур пламени;
- плитки-дубли `Показания`, `Квитанции`, `Объекты`, `Расход` удалены с главной;
- секция `Оборудование` на главной заменена на `Приборы учёта` и использует только `GasMeter` текущего account-scoped snapshot;
- при нескольких приборах список разворачивается inline и не смешивает приборы других адресов;
- добавлен `MeterVisualCatalog`: VIZAR получает dedicated local illustration, неизвестные модели — generic fallback;
- отдельный экран `Приборы учёта` также переведён на текущий account-scoped `meters`;
- `Информация об объекте` больше не дублирует адрес; остаются площадь, проживающие и замаскированный ЛС;
- пункт `Расход газа` удалён из `Ещё`, поскольку история/график доступны в `Показания`;
- добавлены unit tests модельного visual mapping;
- versionCode 8102 / versionName 0.8.1-beta02.

## 0.8.0-beta01 — 2026-08-15

- первый beta-проход: backend/production stabilization без изменения подтверждённого server contract;
- `/lk/response.php` mutations требуют явного positive acknowledgement; HTTP 2xx без подтверждения больше не считается успехом;
- добавлены `MutationResponseClassifier` и regression tests для success/rejected/unknown JSON replies;
- передача показаний после acknowledgement перепроверяется свежей историей/состоянием счётчика;
- при timeout/неоднозначном ответе повторная передача показаний блокируется до refresh, чтобы исключить дубль;
- e-receipt toggle после mutation перепроверяется свежим receipts state и блокируется до refresh при неизвестном результате;
- add/delete/make-primary ЛС теперь подтверждаются свежим account list, а server-rendered form reply классифицируется отдельно;
- account mutations получают verification gate после timeout/5xx/неоднозначного ответа;
- payment create разделён на read-only preparation и mutating phase;
- после неоднозначного create-payment result новая оплата блокируется до проверки баланса либо явного пользовательского закрытия попытки;
- payment URL проходит policy: HTTPS без embedded credentials/private-local host либо `sbp:` URI;
- изменение баланса не выдаётся за банковский чек;
- добавлены `AccountMutationVerifier`, `ReadingMutationVerifier`, `MutationFailurePolicy`, `PaymentLinkPolicy` и unit tests;
- versionCode 8001 / versionName 0.8.0-beta01.

## 0.7.0-alpha07 — 2026-08-15

- runtime-only `AccountSelectionContext` закрепляет выбранный объект между account-sensitive экранами;
- `DashboardRepository` автоматически применяет выбранный selector и не merge-ит snapshots разных известных ЛС;
- account selector очищается при новом login, logout и подтверждённом session expiry;
- аналитика и показания явно показывают текущий объект и только замаскированный номер ЛС;
- reminder policy больше не зависит от точного запуска WorkManager 15-го/23-го: уведомления доставляются внутри окон 15–22 и 23–25;
- состояние первого/повторного reminder хранится отдельно для каждого account fingerprint и месяца;
- нажатие на reminder notification открывает нативный экран «Показания» после восстановления/разблокировки сессии;
- добавлены unit tests account scope и delayed reminder policy;
- accessibility pass: семантика графиков, progress state и bottom navigation tabs;
- settings переведён на прокручиваемый LazyColumn для больших шрифтов и малой высоты экрана;
- неинтерактивный статус истории показаний больше не маскируется под clickable chip;
- versionCode 7007 / versionName 0.7.0-alpha07.

## 0.6.0-alpha06 — 2026-08-15

- adaptive authenticated shell: bottom navigation на телефоне и NavigationRail на ширине 840dp+;
- responsive dashboard с ограниченной шириной контента на больших экранах;
- быстрые действия dashboard расширены до показаний / квитанций / объектов / аналитики;
- новый нативный экран «Расход газа» с периодами 6 / 12 / всё время;
- summary расхода: среднее, последний период, максимум, сумма и изменение к предыдущему периоду;
- график динамики расхода без вычисления тарифов, стоимости или прогноза;
- экран оборудования получил статусы поверки: просрочено / до 90 дней / в норме / без даты;
- добавлена чистая `EquipmentVerificationCalculator` и unit tests;
- `UserFacingErrorMapper` расширен контекстной безопасной copy и подключён ко всем сетевым feature ViewModel;
- raw HTTP-коды/backend exception messages больше не должны попадать в пользовательский UI;
- добавлен `BackendPageClassifier` для возврата login-страницы и DDoS-Guard challenge до domain parser;
- добавлены regression fixtures/tests для login-page и anti-bot состояний;
- добавлен manual-only signed release workflow с GitHub Secrets, `apksigner verify` и SHA-256;
- release signing material не хранится в репозитории;
- versionCode 6006 / versionName 0.6.0-alpha06.

## 0.5.0-alpha05 — 2026-08-15

- первый крупный GitHub-native проход поверх подтверждённого зелёного CI baseline;
- versionCode 5005 / versionName 0.5.0-alpha05;
- автоматическая локальная re-lock блокировка после ухода приложения в фон;
- настраиваемый таймаут повторной разблокировки: сразу / 30 секунд / 2 минуты / 5 минут;
- отдельная чистая `RelockPolicy` с unit tests;
- новый нативный экран «Оборудование» с типами приборов, сроками поверки, offline-состоянием и ближайшей поверкой;
- отдельный `EquipmentViewModel` поверх существующего network-first `DashboardRepository`;
- централизованный безопасный `UserFacingErrorMapper` без HTTP-кодов, stack trace и backend body в UI;
- unit tests для error mapping;
- `ConsumptionInsightsCalculator`: сумма, средний/максимальный расход и изменение последнего периода;
- unit tests аналитики расхода;
- сохранена полностью нативная архитектура без WebView.

## 0.4.0-alpha04 — 2026-08-14

- единый application `SessionCoordinator`;
- состояния Guest / Locked / Validating / Authenticated / AuthenticatedOffline / CompatibilityError;
- локальная BiometricPrompt/device-credential блокировка с Android-version compatibility policy;
- разделение session-expired и explicit logout событий;
- очистка Room cache и private receipt archive при logout/session expiry;
- новый нативный `feature:profile`;
- новый нативный `feature:service`;
- parsing истории обращений + regression fixture;
- idempotent GET retry/backoff 0/300/900 ms для IOException/502/503/504;
- POST mutation без автоматического retry;
- history filters 6/12/all;
- AES-GCM protected receipt archive с отдельным Keystore key;
- минимально разрешённый FileProvider path только для transient PDF view;
- GitHub Actions Android CI workflow для debug APK и unit tests;
- документация и security model обновлены.

## 0.3.0-alpha03 — 2026-08-14

- Room offline cache;
- AES-GCM шифрование dashboard snapshot перед SQLite;
- fingerprint cache keys вместо raw account number;
- `core:data` / network-first repository + offline fallback;
- регистрация с server CAPTCHA;
- восстановление доступа;
- электронные квитанции `setEmailNotify`;
- WorkManager reminders периода 15–25;
- Android 13+ notification permission;
- payment return verification;
- parser fixtures для public auth/compatibility.

## 0.2.0-alpha02 — 2026-08-14

- runtime-only operation context;
- передача показаний;
- история/график;
- native PDF viewer/share;
- управление лицевыми счетами;
- payment link flow;
- bottom navigation.

## 0.1.0-alpha01 — 2026-08-14

- Android foundation;
- protected persistent cookies;
- login flow;
- HTML compatibility parser;
- first native dashboard;
- account switching;
- safe logout.
