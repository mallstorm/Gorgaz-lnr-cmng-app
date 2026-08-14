# Pass 03 report — Offline + Public auth + E-receipts + Reminders + Payment hardening

## Implemented

1. `core:database` module.
2. Room `dashboard_cache`.
3. AES-GCM encryption before Room persistence.
4. SHA-256 cache-key fingerprints instead of raw account selector.
5. `core:data` module.
6. Network-first `DashboardRepository`.
7. Offline fallback only for connectivity/HTTP 5xx failures.
8. No cache masking for session expiry or compatibility failure.
9. Partial section snapshot merge.
10. Offline indicator + timestamp on Dashboard.
11. Offline Readings/History view.
12. Offline Receipt list.
13. Server mutations blocked from offline state.
14. Public registration mode in Auth feature.
15. Server CAPTCHA descriptor parser.
16. CAPTCHA image retrieval in same cookie session.
17. Manual CAPTCHA input; no bypass/recognition.
18. Password recovery mode.
19. `PublicAuthPageParser` sanitized fixture/test.
20. `ElectronicReceiptPreference` domain model.
21. Runtime-only e-receipt operation context.
22. `ElectronicReceiptGateway` / `setEmailNotify`.
23. Native e-receipt Switch in receipts UI.
24. `core:reminders` module.
25. WorkManager daily scheduler.
26. 15–25 period guard.
27. First/reminder checkpoints (15 and 23).
28. Android 13+ notification permission UI.
29. Local successful-reading suppression.
30. SHA-256 account fingerprint in reminder preferences.
31. Settings feature module.
32. Payment operation forces live token/context refresh immediately before URL creation.
33. Payment return compares fresh server balance with baseline.
34. Explicit states: awaiting / balance changed / not confirmed / check failed.
35. Retry server verification without creating a second payment.
36. Parser compatibility regression test.
37. Electronic receipt parser assertions in sanitized profile fixture.
38. PII regression grep against supplied real values.
39. Coroutine cancellation is rethrown across repository/ViewModel error paths so lifecycle cancellation is not converted into a fake network/cache error.

## Verification performed in this runtime

- all 25 XML files parsed successfully;
- `core:model` compiled successfully with local `kotlinc`;
- project-wide Kotlin parser scan produced zero lexical/structural parser diagnostics (unresolved Android/Compose/dependency symbols are expected without Android classpath);
- source search confirmed real account numbers, name/address fragments, meter serial and reading from supplied screenshots are absent;
- no PCAP/PCAPNG/keylog/signing key is included in the project;
- no WebView implementation was added.

## Not production-confirmed yet

This runtime still lacks Android SDK + Gradle executable, so a full Android APK is not claimed built here.

The following must be confirmed on-device before release promotion:

- public registration POST;
- password recovery POST;
- e-receipt `setEmailNotify` semantics;
- Room/KSP Android compilation;
- WorkManager scheduling behavior on OEM battery managers;
- meter submit against live backend;
- account add/delete;
- payment link creation and delayed balance settlement.

## Next logical pass

`0.4.0-alpha04` should focus on build/device stabilization and professional UX depth:

- first real Android Gradle/APK build and compile-fix pass;
- biometric local app unlock;
- explicit session-state coordinator;
- encrypted persistent PDF archive (optional user save) instead of only private temp cache;
- profile/object details screen;
- service-center and appeal screen;
- 6/12/all history filters;
- accessibility/TalkBack audit;
- responsive tablet layouts;
- parser fixtures captured separately for every authenticated section;
- network retry/backoff policy and server maintenance UX;
- release diagnostics screen with secret redaction.
