# Газ ЛК — 0.6.0-alpha06

Нативный Android-клиент для существующего личного кабинета `https://luganskgaz.chmng.ru/lk/`.

Это **не WebView** и не визуальная копия сайта. Серверные HTML/JSON-ответы преобразуются в типизированные Kotlin-модели, пользовательский интерфейс полностью реализован на Jetpack Compose.

## Текущее состояние

Приложение содержит реальный login/session layer, нативный dashboard, несколько лицевых счетов, показания и историю, отправку показаний, квитанции и нативный PDF viewer, protected PDF archive, payment-link flow, account management, регистрацию/CAPTCHA, восстановление доступа, e-receipt preference, encrypted offline cache, reminders, профиль/объект, центр обслуживания, историю обращений, оборудование и отдельную аналитику расхода.

Alpha06 добавляет adaptive UI: на телефоне сохраняется нижняя навигация, а на широких экранах используется NavigationRail и ограниченная удобная ширина контента. Dashboard получил responsive quick actions и preview расхода. Экран «Расход газа» показывает 6/12/все периоды, среднее, максимум, сумму, последний расход, изменение к предыдущему периоду и график без попытки вычислять тариф или будущую стоимость.

Оборудование теперь классифицируется по сроку поверки: просрочено / до 90 дней / в норме / дата отсутствует. Единый `UserFacingErrorMapper` используется во всех сетевых feature ViewModel и не выводит raw HTTP-коды, stack trace, socket detail или backend body. Transport-level classifier отдельно распознаёт возврат login-страницы и DDoS-Guard challenge до domain parser.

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

## Основные security boundaries

- пароль не сохраняется после успешного login;
- cookies хранятся только как AES-GCM ciphertext с ключом Android Keystore;
- `payToken`, UUID и другие operation IDs остаются runtime-only;
- offline dashboard payload шифруется до записи в Room;
- receipt PDFs хранятся в private archive в зашифрованном виде;
- clear PDF создаётся только временно для просмотра/шаринга;
- logout/session expiry очищают private cache/archive;
- локальная re-lock блокировка не уничтожает PHP-сессию и не хранит biometric templates;
- UI error copy не раскрывает raw backend details;
- release network logging не содержит body/cookies/tokens;
- release keystore/private key не хранится в репозитории и передаётся manual GitHub Actions workflow только через encrypted repository secrets.

## Build baseline

- Android Gradle Plugin 9.3.0
- Gradle 9.5.0
- CI: JDK 21
- Kotlin / Compose plugin 2.3.21
- KSP 2.3.10
- compileSdk 36
- targetSdk 36
- minSdk 28
- Build Tools 36.0.0
- Compose BOM 2026.06.00
- Room 2.8.4
- WorkManager 2.11.2
- AndroidX Biometric 1.1.0

API 36 используется как воспроизводимый stable CI baseline. Переход на API 37 будет отдельным controlled upgrade после стабильной доступности SDK/совместимых зависимостей на hosted runners.

Для обычной проверки используется `.github/workflows/android-ci.yml`. Для подписанной release-сборки добавлен отдельный manual-only `.github/workflows/android-release.yml`; он требует заранее настроенные GitHub Secrets и дополнительно проверяет итоговый APK через `apksigner`.

См. `BUILDING.md`, `ARCHITECTURE.md`, `BACKEND_PROTOCOL.md`, `SECURITY.md`, `PASS_06_REPORT.md`.

## Privacy

В проект не входят исходный PCAP, SSLKEYLOGFILE, реальные пароли/cookies/tokens, реальные ФИО/адреса/номера ЛС, реальные квитанции или signing key material.
