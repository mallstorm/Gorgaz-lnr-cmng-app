# GasLK 0.14.6-beta19

## Fixed 1080x2400 pre-auth canvas

This release changes only the pre-authentication presentation layer.

### Login
- uses the final approved 1080x2400 gas-infrastructure artwork as a fixed full-screen canvas;
- the complete image is rendered with `ContentScale.FillBounds`, never `Crop`, so the house, meter, `ГАЗ` service building, orange pipes, blue waves and foliage remain visible on the 1080x2400 reference device;
- `ЧМНГ`, `Личный кабинет`, the login form and the separate guest-readings action remain native Compose overlays;
- login, registration, recovery, password visibility, CAPTCHA and encrypted persistent server-session behavior are unchanged.

### Guest readings
- uses the same approved full-screen background shell;
- keeps the existing real official CHMNG WebView form and its server-provided branch, management, account, reading, CAPTCHA, consent and submission flow;
- WebView HTTPS allowlist, cookies, JavaScript/DOM storage restrictions and browser fallback remain unchanged.

### Explicit non-goals
- authenticated Dashboard/personal cabinet is untouched;
- current themes, objects, equipment, finance logic, reminders, notifications, receipts, payments, settings, lock/biometrics and session persistence are untouched.

### Version
- versionName: `0.14.6-beta19`
- versionCode: `14019`
