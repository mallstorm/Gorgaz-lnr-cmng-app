# Building GasLK 0.7.0-alpha07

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

Репозиторий содержит проверенный Gradle Wrapper 9.5.0.

Linux/macOS:

```bash
chmod +x gradlew
./gradlew --no-daemon test :app:assembleDebug
```

Windows:

```powershell
.\gradlew.bat --no-daemon test :app:assembleDebug
```

Debug APK:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## GitHub Actions: debug CI

`.github/workflows/android-ci.yml` выполняет checkout, JDK 21, Android SDK 36/Build Tools 36.0.0, Gradle Wrapper validation, `test :app:assembleDebug` и публикует APK/test reports.

Workflow использует `concurrency` + `cancel-in-progress`, поэтому устаревший запуск той же ветки отменяется при новом push.

## GitHub Actions: signed release

`.github/workflows/android-release.yml` запускается **только вручную** через `workflow_dispatch`. Keystore в репозиторий не добавляется.

Repository secrets:

- `GASLK_RELEASE_KEYSTORE_B64`;
- `GASLK_STORE_PASSWORD`;
- `GASLK_KEY_ALIAS`;
- `GASLK_KEY_PASSWORD`.

Workflow временно восстанавливает keystore в `$RUNNER_TEMP`, выполняет `test :app:assembleRelease`, проверяет APK через `apksigner verify`, считает SHA-256 и публикует APK/checksum/mapping. Без полного набора secrets workflow завершается до release build.

## Alpha07 smoke-test

1. Clean install и login существующего аккаунта.
2. Перезапустить приложение и проверить восстановление сессии/re-lock.
3. При нескольких ЛС переключить объект A → B.
4. После переключения открыть «Расход газа», «Показания», «Квитанции» и «Оплата»: данные/refresh должны оставаться в scope объекта B.
5. После пункта 3 отключить сеть: cached snapshot не должен возвращаться к объекту A.
6. Проверить analytics 6/12/all; объект и замаскированный ЛС должны быть видны вверху.
7. Включить TalkBack: график analytics и график истории показаний должны иметь текстовое описание.
8. Проверить bottom navigation как tabs; на 840dp+ остаётся NavigationRail.
9. Установить увеличенный системный font scale и полностью прокрутить Settings.
10. Включить reminders и предоставить notification permission.
11. Проверить reminder в первом окне 15–22 и follow-up 23–25; повторное выполнение worker не должно дублировать уже доставленный вид уведомления для того же ЛС.
12. Нажать reminder notification: приложение должно открыть «Показания».
13. Повторить пункт 12 с активным app-lock: сначала системная разблокировка, затем переход в «Показания».
14. После подтверждённой передачи показаний reminder текущего ЛС в этом месяце должен быть подавлен.
15. Logout/session expiry должны очистить runtime account selector вместе с cookies/cache/private PDF state.
16. Live reading/payment/account mutation выполнять только с реальными допустимыми данными; POST не должен автоматически повторяться после timeout.

## Release gate

До `0.8.0-beta01` обязательны:

- зелёный Android CI alpha07;
- alpha07 APK установлен минимум на двух Android API generations;
- multi-account scope проверен online + offline;
- TalkBack/large-font smoke пройден;
- notification tap/app-lock route проверен;
- login/session restore/re-lock/logout/session-expiry проверены;
- parser/network/security/model/reminder unit tests проходят;
- receipt archive не оставляет clear PDF в persistent storage;
- SQLite/Logcat inspection не раскрывает PII/tokens;
- reading/e-receipt/account/payment live operations подтверждены backend;
- signed-release workflow позднее проверен на постоянном release keystore перед RC.
