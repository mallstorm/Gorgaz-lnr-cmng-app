# Building GasLK 0.6.0-alpha06

## Toolchain

- JDK 21 в CI;
- Android SDK Platform 36;
- Android Build Tools 36.0.0;
- Android Gradle Plugin 9.3.0;
- Gradle 9.5.0;
- Kotlin / Compose plugin 2.3.21;
- KSP 2.3.10.

`minSdk 28`, `targetSdk 36`, `compileSdk 36`.

API 36 закреплён как воспроизводимый stable CI baseline. Переход на API 37 выполняется отдельным controlled upgrade после стабильной доступности SDK и совместимых AndroidX-линий на hosted runners.

## Локальная debug-сборка

Репозиторий содержит проверенный Gradle Wrapper 9.5.0. Дополнительная генерация wrapper не требуется.

Linux/macOS:

```bash
chmod +x gradlew
./gradlew --no-daemon test :app:assembleDebug
```

Windows:

```powershell
.\gradlew.bat --no-daemon test :app:assembleDebug
```

Debug APK после успешной сборки:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## GitHub Actions: debug CI

`.github/workflows/android-ci.yml`:

1. checkout;
2. JDK 21;
3. Android SDK Platform 36 + Build Tools 36.0.0;
4. проверка Gradle Wrapper;
5. `test :app:assembleDebug`;
6. публикация `app-debug.apk` как workflow artifact;
7. публикация test reports.

Workflow использует `concurrency` с `cancel-in-progress`, поэтому устаревший запуск той же ветки не должен продолжать расходовать время после нового push.

## GitHub Actions: signed release

`.github/workflows/android-release.yml` запускается **только вручную** через `workflow_dispatch`. Keystore в репозиторий не добавляется.

Перед первым запуском необходимо настроить repository secrets:

- `GASLK_RELEASE_KEYSTORE_B64` — release keystore целиком в Base64;
- `GASLK_STORE_PASSWORD` — пароль keystore;
- `GASLK_KEY_ALIAS` — alias ключа;
- `GASLK_KEY_PASSWORD` — пароль ключа.

Workflow:

1. проверяет наличие всех четырёх secrets;
2. временно восстанавливает keystore в `$RUNNER_TEMP`;
3. передаёт путь/пароли Gradle только через environment;
4. выполняет `test :app:assembleRelease`;
5. проверяет APK через Build Tools `apksigner verify --verbose --print-certs`;
6. считает SHA-256;
7. публикует APK, checksum и R8 mapping как artifact.

Если secrets не настроены, signed-release workflow завершается ошибкой до сборки. Это намеренно: он не должен молча выдавать неподписанный APK как release.

Локально те же переменные окружения могут быть заданы перед `:app:assembleRelease`:

```text
GASLK_KEYSTORE_PATH
GASLK_STORE_PASSWORD
GASLK_KEY_ALIAS
GASLK_KEY_PASSWORD
```

Без полного набора переменных обычная debug-сборка не затрагивается.

## Alpha06 smoke-test

1. Clean install и login существующего аккаунта.
2. Перезапуск приложения с сохранённой сессией.
3. Проверить app-lock/re-lock после ухода в фон.
4. На телефоне проверить нижнюю навигацию; на планшете/эмуляторе шириной 840dp+ — NavigationRail.
5. Dashboard: проверить responsive quick actions и preview расхода.
6. «Расход газа»: проверить диапазоны 6 / 12 / всё, summary, график и изменение последнего периода.
7. «Оборудование»: проверить статусы просрочено / скоро / в норме / без даты и ближайшую поверку.
8. Отключить сеть: dashboard, analytics и equipment должны использовать encrypted cache только если он существует; write actions не должны имитировать успех.
9. Проверить login/session expiry: возврат login-страницы backend должен переводить приложение в повторную авторизацию.
10. Проверить DDoS-Guard/compatibility state без показа backend body в UI.
11. Скачать квитанцию и открыть её из encrypted archive после перезапуска.
12. Выполнить logout: cookies, Room snapshot и private PDF archive должны быть удалены.
13. Live reading/payment/account mutation выполнять только с реальными допустимыми данными; POST не должен автоматически повторяться после timeout.

## Release gate

Не повышать alpha06 до release candidate, пока:

- Android CI не зелёный;
- debug APK не установлен минимум на двух Android API generations;
- phone + wide-screen navigation проверены;
- login/session restore/re-lock/logout/session-expiry проверены;
- parser/network/security/model unit tests проходят;
- receipt archive действительно не оставляет clear PDF в private persistent storage;
- SQLite/Logcat inspection не раскрывает PII/tokens;
- reading/e-receipt/account/payment live operations подтверждены backend;
- signed-release workflow проверен на настоящем release keystore и итоговая подпись подтверждена `apksigner`.
