# Building GasLK 0.4.0-alpha04

## Toolchain

- JDK 17+; JDK 21 подходит и используется в CI;
- Android SDK Platform 37;
- Android Gradle Plugin 9.4.0;
- Gradle 9.6.0;
- Kotlin / Compose plugin 2.3.21;
- KSP 2.3.10.

`minSdk 28`, `targetSdk 36`, `compileSdk 37`.

## Локальная сборка

В исходном пакете intentionally нет бинарного `gradle-wrapper.jar`. Если Gradle 9.6 уже установлен:

```bash
gradle wrapper --gradle-version 9.6.0
./gradlew clean :app:assembleDebug :core:network:testDebugUnitTest :core:model:testDebugUnitTest
```

Windows:

```powershell
gradle wrapper --gradle-version 9.6.0
.\gradlew.bat clean :app:assembleDebug :core:network:testDebugUnitTest :core:model:testDebugUnitTest
```

Debug APK после успешной сборки:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## GitHub Actions

В проект добавлен `.github/workflows/android-ci.yml`. Он:

1. поднимает JDK 21;
2. устанавливает Gradle 9.6.0;
3. выполняет debug assemble + unit tests;
4. публикует `app-debug.apk` как workflow artifact.

Это не заменяет device smoke-test, но даёт воспроизводимый compile gate без необходимости хранить wrapper binary в исходном пакете.

## Alpha04 smoke-test

1. Clean install и login существующего аккаунта.
2. Перезапуск приложения с сохранённой сессией.
3. Включить app-lock, закрыть процесс и убедиться, что восстановленная сессия закрыта системной разблокировкой.
4. Проверить Android 9/10 и Android 13+ отдельно.
5. Отключить сеть: dashboard должен перейти на encrypted cached copy, но write actions не должны имитировать успех.
6. Открыть «Профиль и объект»: ЛС скрыт, раскрывается только по явному действию.
7. Открыть «Центр обслуживания»: проверить номера телефона и history обращений.
8. Проверить фильтры истории 6 / 12 / всё время.
9. Скачать квитанцию, открыть её, перезапустить приложение и открыть из encrypted archive.
10. Выполнить logout: cookies, Room snapshot и private PDF archive должны быть удалены.
11. Проверить session expiry тем же образом.
12. Live reading/payment/account mutation выполнять только с реальными допустимыми данными; POST не должен автоматически повторяться после timeout.

## Release gate

Не повышать alpha04 до следующей кандидатной версии, пока:

- Android CI не зелёный;
- debug APK не установлен минимум на двух Android API generations;
- login/session restore/app-lock/logout/session-expiry проверены;
- parser tests проходят;
- receipt archive действительно не оставляет clear PDF в private persistent storage;
- SQLite/Logcat inspection не раскрывает PII/tokens;
- reading/e-receipt/account/payment live operations подтверждены на backend.
