# GasLK 0.4.0-alpha04 — Static checks

Date: 2026-08-14

- XML well-formedness: PASS (28 files)
- Kotlin/KTS lightweight lexical balance: PASS (87 files)
- Declared Gradle modules exist: PASS (18 modules)
- Pure Kotlin `core:model` compile with local `kotlinc`: PASS
- WebView/android.webkit scan: PASS (none)
- PCAP/PCAPNG/SSLKEYLOG/signing-keystore artifact scan: PASS (none)
- Known PII values from research screenshots/capture: PASS (none)
- Production Kotlin cleartext payment URL scheme scan: PASS
- Source file count before manifest: 134

## Not performed locally

A full Android/AGP compile was not possible in this runtime because Android SDK/Gradle executable are absent. `.github/workflows/android-ci.yml` is included as the reproducible compile/test gate.
