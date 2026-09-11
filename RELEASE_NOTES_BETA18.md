# GasLK 0.14.5-beta18

## Approved auth + guest composition correction

This pass corrects the visual mismatch seen on a real phone in beta17.

### Login screen
- rebuilt as independent composition layers instead of one full-screen stretched illustration;
- detailed house / gas meter / orange pipeline stay anchored in a dedicated hero area on the right;
- CHMNG flame + `ЧМНГ` + `Личный кабинет` stay native and independently positioned on the left;
- the login card overlaps the hero at a stable location across phone aspect ratios;
- the guest-reading action remains a separate card below the login form;
- bottom blue waves / orange utility pipe remain decorative background elements;
- login, registration, recovery, CAPTCHA and encrypted-session behavior are unchanged.

### Guest readings
- uses the same independent hero composition;
- keeps the real official CHMNG WebView form unchanged;
- keeps branch, management, account, meter reading, CAPTCHA, consent and final submission inside the official service;
- navigation allowlist, cookies, JavaScript and browser fallback remain unchanged.

### Release
- versionName: `0.14.5-beta18`
- versionCode: `14018`
- release gate: `./gradlew --no-daemon --stacktrace test :app:assembleDebug`
