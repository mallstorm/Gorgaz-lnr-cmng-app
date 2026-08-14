# Pass 01 report — Architecture + Network + Auth + Parsers + Dashboard

## Готово

1. Multi-module foundation.
2. Design System.
3. Encrypted persistent cookie session.
4. Real login protocol.
5. Real session validation.
6. Session-expiry and DDoS-Guard challenge classification.
7. Profile compatibility parser.
8. Balance parser.
9. Equipment parser.
10. Meter parser.
11. Reading-history parser.
12. Receipt/PDF link parser.
13. Service-center parser.
14. Multiple-account parser and account switching.
15. Native Login UI.
16. Native Dashboard UI.
17. Server + local logout.
18. Sanitized fixture tests.
19. Debug-safe network timing log without headers/query/body.

## Следующий проход

- передача показаний через `/lk/response.php`;
- строгая валидация нового значения;
- квитанции + нативный PDF viewer/download/share;
- управление ЛС;
- офлайн Room cache;
- регистрация/CAPTCHA и восстановление пароля;
- платежный gateway (СБП/card) через Custom Tabs;
- уведомления 15–25 числа.

## Проверки перед выдачей исходников

- XML resources parsed successfully.
- Kotlin source passed a syntax-oriented compiler scan; expected unresolved Android/Compose symbols remain because Android dependencies are not installed in this runtime.
- Search for values visible in the provided personal screenshots returned no matches in the project.
- No PCAP/PCAPNG/SSL key log is included in the source tree.
- No WebView implementation is present.
- Full Android compilation / APK generation is pending a runtime with Android SDK + Gradle.
