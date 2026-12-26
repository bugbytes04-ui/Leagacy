# Deploying the signed APK to the client

This app has been configured for a proper release (client-side) install.
**It must NOT be built with the debug key** — the release build now warns/leaves
the APK unsigned if no keystore is configured, instead of silently signing with
the debug certificate.

## Keystore (secrets, gitignored)

- `keystore/release.keystore` — dedicated release key (alias `legacyrelease`, valid 10,000 days).
- `keystore.properties` — credentials for signing (copy from `keystore.properties.template`).

**Back these two files up somewhere safe and DO NOT commit them.**
If lost, you cannot publish updates that users can install over the old APK.

## Building the signed release APK

Open the project in Android Studio, then:

1. `Build` → `Generate Signed App Bundle / APK` → choose **APK**.
2. It picks up the signing config from `keystore.properties` automatically.
3. Output: `app/build/outputs/apk/release/app-release.apk`

Or from a terminal with the Android toolchain (gradle/SDK):

```
./gradlew assembleRelease
```

`assembleRelease` now runs R8 minify + resource shrink, and signs with the real
release key.

## Sending to the client (India)

- Share `app-release.apk` directly (WhatsApp / Drive / email).
- Android may warn "install unknown apps" — that is normal; the APK is signed
  with a proper non-debug certificate, so on most Indian OEM devices
  (Xiaomi/Realme/Oppo/Vivo) it installs with the usual "allow from this source"
  permission for that messenger/browser.
- For repeat installs (v1.8+, etc.) the SAME keystore must be kept, else the
  device will refuse the update and ask to uninstall first.

## Notes

- App label shown to users: **Legacy Billing India**.
- Internal package id is `com.example.secureapp` (not user-visible; safe to leave).
- `versionCode 13` / `versionName 1.7` — bump these on every release.