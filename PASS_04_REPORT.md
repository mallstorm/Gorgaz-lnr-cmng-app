# GasLK 0.4.0-alpha04 — Pass 04 report

## Цель прохода

Стабилизация alpha03 и углубление нативного приложения без изменения базового UI-направления и без WebView. Основной акцент: единый lifecycle сессии, локальная защита приложения, приватные документы, сервисные разделы, устойчивость backend parsing/read operations и подготовка воспроизводимой Android-сборки.

## Реализовано

- Добавлен `core:session` и единый `SessionCoordinator` со состояниями Booting / Guest / Locked / Validating / Authenticated / AuthenticatedOffline / Expired / CompatibilityError.
- Восстановленная PHP/Bitrix-сессия теперь проверяется централизованно до показа авторизованного shell.
- Добавлена опциональная локальная блокировка приложения через AndroidX Biometric / системный credential. Для Android 10 и ниже учтена отдельная compatibility-ветка device credential.
- Исправлено разделение событий `SessionExpired` и явного `LoggedOut`: они больше не сводятся к одному UI callback.
- При logout или подтверждённом истечении сессии очищаются cookies/runtime context, зашифрованный Room cache, зашифрованный архив квитанций и временные PDF.
- Добавлен нативный `feature:profile`: профиль и объект, masked ЛС по умолчанию, явное раскрытие номера, площадь/проживающие/адрес/e-mail.
- Добавлен нативный `feature:service`: центр обслуживания, `ACTION_DIAL`, история обращений, безопасный fallback при отсутствии backend-формы создания обращения.
- В `ProfilePageParser` добавлено извлечение истории обращений и обезличенный regression fixture.
- Добавлен `IdempotentRetry`: повторяются только GET/read операции при IOException/502/503/504 с 0/300/900 ms; POST-записи автоматически не повторяются.
- История показаний получила фильтры 6 месяцев / 12 месяцев / всё время; график использует выбранный диапазон.
- Реализован защищённый локальный архив PDF: AES-GCM + отдельный Android Keystore key; clear PDF материализуется только во временный cache для `PdfRenderer`/share.
- FileProvider ограничен только временным каталогом `receipt_view`, а не всем cache/files storage.
- Добавлен `DeviceUnlockPolicy`, централизующий различия Android API для app-lock.
- Навигация расширена разделами «Профиль и объект» и «Центр обслуживания», нижняя навигация остаётся из четырёх пунктов.
- Добавлен portable GitHub Actions workflow `.github/workflows/android-ci.yml` для debug APK + unit tests на Gradle 9.6/JDK 21.

## Безопасность

- Исследовательский PCAP/PCAPNG, TLS secrets, пароль, cookies, `payToken`, реальные UUID, реальные PDF и персональные данные не включены.
- UI не получает backend operation tokens.
- POST показаний/платежей/account mutation не проходят через retry policy.
- ЛС скрывается по умолчанию.
- BiometricPrompt используется только как локальный gate; приложение не получает biometric templates.
- Private receipt archive удаляется при logout/session expiry.

## Проверки этого пакета

- XML resources/manifests проверяются на well-formedness.
- `core:model` компилируется локальным `kotlinc` как чистый Kotlin-модуль.
- Выполняется статический поиск WebView, PCAP/keylog и известных персональных значений из исследовательских материалов.
- Проверяется баланс скобок/строк Kotlin-файлов и наличие всех модулей из `settings.gradle.kts`.
- Полный Android Gradle build в данной runtime-среде невозможен из-за отсутствия Android SDK/Gradle executable; поэтому APK не заявляется как собранный локально.
- Для воспроизводимого настоящего build добавлен GitHub Actions workflow и обновлён `BUILDING.md`.

## Release gate перед alpha05

1. Android CI должен пройти `:app:assembleDebug` и unit tests.
2. Установить debug APK на Android 9/10 и Android 13+ для проверки app-lock compatibility.
3. Проверить login/session restore/session expiry/logout wipe.
4. Проверить live parsing профиля/центра/обращений.
5. Скачать реальную квитанцию, перезапустить приложение, открыть её из encrypted archive и затем logout — архив должен исчезнуть.
6. Проверить history ranges и отсутствие POST retry.
