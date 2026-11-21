# Building ЧМНГ Луганск 0.8.1-beta02

## Toolchain

- JDK 21 в CI;
- Android SDK Platform 36;
- Android Build Tools 36.0.0;
- Android Gradle Plugin 9.3.0;
- Gradle 9.5.0;
- Kotlin / Compose plugin 2.3.21;
- KSP 2.3.10.

`minSdk 28`, `targetSdk 36`, `compileSdk 36`.

## Локальная debug-сборка

```bash
chmod +x gradlew
./gradlew --no-daemon test :app:assembleDebug
```

Windows:

```powershell
.\gradlew.bat --no-daemon test :app:assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

`.github/workflows/android-ci.yml` выполняет wrapper validation, unit tests и `:app:assembleDebug`, затем публикует APK и test reports. Workflow использует `concurrency` + `cancel-in-progress`.

`.github/workflows/android-release.yml` запускается вручную и требует repository secrets для постоянного release keystore.

## Beta02 home smoke-test

1. Проверить launcher name `ЧМНГ Луганск` и заголовок `ЧМНГ · Кабинет абонента`.
2. Блок `Текущий объект` должен сохранить прежний спокойный дизайн; отдельной шестерни на карточке нет.
3. Dropdown текущего объекта должен переключать ЛС и содержать `Управление объектами`.
4. После переключения объекта проверить ФИО/адрес/ЛС в правой части финансовой карточки.
5. Баланс, начислено, оплачено и кнопка `Оплатить` должны оставаться слева.
6. Плиток `Показания / Квитанции / Объекты / Расход` на главной быть не должно.
7. `Приборы учёта` должны показывать только `meters` выбранного объекта.
8. Если у объекта N > 1 приборов, `Показать все N приборов учёта · текущий объект` разворачивает только этот список; после смены объекта список должен смениться.
9. VIZAR должен получить dedicated local visual; неизвестная модель — generic meter visual.
10. Просроченная/скорая поверка должна отображаться по `nextVerificationDate` текущего прибора.
11. `Информация об объекте` не содержит дублирующий адрес; остаются площадь, проживающие и замаскированный ЛС.
12. В `Ещё` пункт называется `Приборы учёта`; отдельного пункта `Расход газа` больше нет.
13. Проверить узкий экран <350dp: карточка баланса корректно перестраивается вертикально и не обрезает ФИО/адрес.
14. Проверить offline snapshot после выбора другого ЛС: приборы и данные абонента не должны смешиваться между объектами.
15. Regression: reading/e-receipt/account/payment mutation policy beta01 остаётся без изменений.

## Beta02 → RC gate

До `0.9.0-rc1` обязательны:

- зелёный Android CI beta02;
- утверждённая главная проверена на реальном телефоне;
- multi-account home scope проверен минимум на двух объектах;
- приборы текущего объекта не смешиваются online/offline;
- реальные reading/e-receipt/account/payment flows проверены;
- session restore/expiry и DDoS-Guard edge cases проверены;
- signed-release workflow проверен с постоянным release keystore.


## Релизная подпись и R8

Релизная сборка (`assembleRelease`) включает R8 (`isMinifyEnabled = true`, `isShrinkResources = true`).
CI проверяет компиляцию R8 на каждом коммите (неподписанный `app-release-unsigned.apk`).

Подписанный APK собирает workflow **Android Signed Release** (Actions → Run workflow). Ему нужны
четыре repository secrets (Settings → Secrets and variables → Actions):

| Secret | Значение |
|---|---|
| `GASLK_RELEASE_KEYSTORE_B64` | keystore `gaslk-release.jks` в Base64 |
| `GASLK_STORE_PASSWORD` | пароль keystore |
| `GASLK_KEY_ALIAS` | `gaslk-release` |
| `GASLK_KEY_PASSWORD` | пароль ключа (совпадает с паролем keystore, PKCS12) |

Сертификат подписи: RSA 4096, действует до 2056 года,
SHA-256 `19:6F:AD:2D:A0:22:71:6D:E3:8C:0F:FE:0F:97:CD:89:26:A8:FA:88:F5:3C:86:AC:3C:93:3A:37:EA:FC:E2:5B`.
Keystore и пароли в репозиторий не коммитятся. Потеря keystore означает, что обновить уже
установленное приложение будет невозможно — храните резервную копию.
