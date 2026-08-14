# Building GasLK 0.5.0-alpha05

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

## Локальная сборка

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

## GitHub Actions

`.github/workflows/android-ci.yml`:

1. checkout;
2. JDK 21;
3. Android SDK Platform 36 + Build Tools 36.0.0;
4. проверка Gradle Wrapper;
5. `test :app:assembleDebug`;
6. публикация `app-debug.apk` как workflow artifact;
7. публикация test reports.

Workflow использует `concurrency` с `cancel-in-progress`, поэтому устаревший запуск той же ветки не должен продолжать расходовать время после нового push.

## Alpha05 smoke-test

1. Clean install и login существующего аккаунта.
2. Перезапуск приложения с сохранённой сессией.
3. Включить app-lock и проверить восстановление через системную разблокировку.
4. Проверить re-lock после ухода в фон для режимов «Сразу», 30 секунд, 2 минуты и 5 минут.
5. Убедиться, что re-lock не удаляет PHP-сессию и не сбрасывает offline cache.
6. Отключить сеть: dashboard должен перейти на encrypted cached copy, но write actions не должны имитировать успех.
7. Открыть «Оборудование»: проверить список, тип, дату поверки, ближайшую поверку и offline banner.
8. Открыть «Профиль и объект»: ЛС скрыт и раскрывается только по явному действию.
9. Открыть «Центр обслуживания»: проверить номера телефона и историю обращений.
10. Проверить фильтры истории 6 / 12 / всё время.
11. Скачать квитанцию, открыть её, перезапустить приложение и открыть из encrypted archive.
12. Выполнить logout: cookies, Room snapshot и private PDF archive должны быть удалены.
13. Проверить session expiry тем же образом.
14. Live reading/payment/account mutation выполнять только с реальными допустимыми данными; POST не должен автоматически повторяться после timeout.

## Release gate

Не повышать alpha05 до следующей кандидатной версии, пока:

- Android CI не зелёный;
- debug APK не установлен минимум на двух Android API generations;
- login/session restore/re-lock/logout/session-expiry проверены;
- parser tests и security/model unit tests проходят;
- receipt archive действительно не оставляет clear PDF в private persistent storage;
- SQLite/Logcat inspection не раскрывает PII/tokens;
- reading/e-receipt/account/payment live operations подтверждены backend.
