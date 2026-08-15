# Building GasLK 0.8.0-beta01

## Toolchain

- JDK 21 в CI;
- Android SDK Platform 36;
- Android Build Tools 36.0.0;
- Android Gradle Plugin 9.3.0;
- Gradle 9.5.0;
- Kotlin / Compose plugin 2.3.21;
- KSP 2.3.10.

`minSdk 28`, `targetSdk 36`, `compileSdk 36`.

API 36 закреплён как воспроизводимый stable CI baseline.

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

`.github/workflows/android-release.yml` запускается вручную и требует repository secrets:

- `GASLK_RELEASE_KEYSTORE_B64`;
- `GASLK_STORE_PASSWORD`;
- `GASLK_KEY_ALIAS`;
- `GASLK_KEY_PASSWORD`.

Signed workflow временно восстанавливает keystore в `$RUNNER_TEMP`, запускает tests + `assembleRelease`, проверяет APK через `apksigner verify`, считает SHA-256 и публикует APK/checksum/mapping.

## Beta01 mutation smoke-test

Mutation tests выполнять только на допустимых реальных данных и **не повторять запрос вслепую после timeout**.

1. Login, session restore и выбранный ЛС должны работать как в alpha07.
2. Передача показаний: после серверного acknowledgement приложение обновляет историю. Если refresh не подтвердил новое значение, UI предупреждает не отправлять его повторно.
3. Имитировать потерю сети во время/сразу после submit: кнопка повторной передачи должна оставаться заблокированной до успешного refresh.
4. E-receipt toggle: после изменения проверить, что обновлённый backend state совпадает с requested state. Неоднозначный результат блокирует повторный toggle до refresh.
5. Add account: после формы новый ЛС должен реально появиться в свежем списке; только это считается окончательным подтверждением.
6. Delete account: после формы удалённый ЛС должен исчезнуть из свежего списка.
7. Make primary: свежий список должен пометить выбранный ЛС как основной.
8. При timeout/5xx/unknown response любой account mutation должен заблокировать следующие изменения до refresh списка.
9. Payment QR и Card: перед mutation выполняется fresh read. После получения URL новая оплата блокируется до возврата/проверки предыдущей попытки.
10. При timeout/5xx после payment-create POST новая оплата должна быть заблокирована как ambiguous attempt.
11. «Проверить ещё раз» только обновляет баланс и **не** создаёт второй payment request.
12. «Закрыть попытку» требует отдельного предупреждения о риске двойной оплаты.
13. Payment URL: проверить HTTPS flow и `sbp:` intent; HTTP/local/private destinations должны быть отклонены до открытия.
14. Изменение баланса показывается как изменение данных ЛК, а не как банковский чек.
15. Expired session во время любого mutation/read переводит приложение в повторную авторизацию; DDoS-Guard не обходится и показывается как compatibility state.
16. Проверить offline cache, PDF archive, logout wipe, TalkBack и large-font regression из alpha07.

## Beta → RC release gate

До `0.9.0-rc1` обязательны:

- зелёный Android CI beta01;
- beta APK установлен минимум на двух Android API generations;
- реальные reading/e-receipt/account/payment flows проверены на устройстве;
- ни один mutation не сообщает success без явного acknowledgement и/или post-state verification;
- ambiguous mutation нельзя случайно повторить одним нажатием;
- multi-account isolation проверена online/offline;
- login/session expiry/DDoS-Guard/parser edge cases проверены;
- receipt archive не оставляет clear PDF в persistent storage;
- SQLite/Logcat inspection не раскрывает PII/tokens;
- signed-release workflow проверен с постоянным release keystore перед RC.
