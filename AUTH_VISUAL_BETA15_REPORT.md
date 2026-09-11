# 0.14.2-beta15 — visual authentication pass

## Scope

- Illustrated native login, registration and password recovery shell.
- Shared gas-utility artwork rendered locally with Compose primitives.
- Blue utility flow, warm orange gas/energy accent and small green accent.
- Guest readings entry promoted to a dedicated card.
- Guest readings WebView contract preserved and wrapped in a styled native shell.
- beta14 lock-screen and complete-account-list fixes are included unchanged.

## Safety / behavior preserved

- Password is not persisted.
- Authenticated server session remains encrypted at rest.
- Registration CAPTCHA remains server-sourced and manually entered.
- Guest readings remain restricted by the existing navigation policy.
- External browser fallback remains explicit.
- No remote artwork or image CDN is required.

## Device smoke checklist

1. Login screen fits without clipping on a typical 360–430dp phone width.
2. Keyboard + small-height devices can scroll to the submit button.
3. Registration CAPTCHA and consent remain reachable.
4. Password recovery remains reachable.
5. Guest readings card opens the styled guest shell.
6. Official guest form still loads and remains usable inside WebView.
7. Back navigation returns from guest mode to login.
