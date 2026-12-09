# Release 1.6 — readiness check

Checked 2026-12-09 on `fix/checklist-android-17-developer-options` (fix in `07d193d`,
version bump in the follow-up commit). Everything below was verified on this machine.

## What the build will ship

| Item | Value |
| --- | --- |
| versionCode / versionName | 6 / 1.6 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 26 |
| Bundle | `app/build/outputs/bundle/release/app-release.aab`, 4.69 MB |
| APK | `app/build/outputs/apk/release/app-release.apk`, 2.06 MB |
| Signing key | `key0`, CN=Jonathan Bogle, SHA-256 `33331dac…ef293` — same key as 1.5 |
| Lint (vital release) | No issues found |
| Unit tests | 10 pass, 0 failures |
| Minification | unchanged from 1.5: R8 + resource shrinking |

Dependencies did not change, so the 16 KB page-size compliance checked for 1.5 still holds.

## Changed in 1.6

### 1. Onboarding could never complete on Android 17

`ChecklistViewModel` gated on `Settings.Global.DEVELOPMENT_SETTINGS_ENABLED`. Android 17
marks that key `@Readable(redactedValue = "0")`, so it reads `0` for every third-party app
and the checklist stayed incomplete forever — the setup dialog blocked the app.

The read is gone. The dialog now has two steps: location permission, and "Developer options
must be on and GeoMock chosen as the mock location app", which completes off the
`android:mock_location` app-op (only grantable while developer options are on).

Tapping that step with developer options off hands over to Settings, which shows
"Please enable developer options first." and closes. Checked on a Pixel 10 Pro emulator
(API 37): the dialog returns with the step still marked, and granting
`appops set me.bogle.geomock android:mock_location allow` closes it.

## Verified

- Release build signs with the existing keystore and no property overrides.
- `assembleRelease`, `bundleRelease`, `testReleaseUnitTest`, `lintVitalRelease` all pass.
- Two physical Pixels (9 Pro and 11 Pro, both Android 17) were installed the branch build
  over adb. Both had the Play-signed copy removed first, so these are locally signed installs.

## Not verified

- Completing the checklist on a physical device: both phones were locked before the final
  pass, so only the emulator run above covers the new flow.
- 1.5 → 1.6 in-place upgrade through Play. No data migration is involved (DataStore and the
  preferences schema are untouched since 1.5), but the Play-signed upgrade is the only way
  to prove it.
- Address search under R8: unchanged this release; covered on the Pixel 11 Pro for 1.5.

## Play Console fields for this upload

- Release notes, 500 characters:

  > Fixes setup on Android 17, where the app could not see that developer options were
  > enabled and kept showing the onboarding dialog, blocking the app. Setup is now two
  > steps: location access, and choosing GeoMock as the mock location app. If developer
  > options are off, tapping that step opens Settings, which asks you to enable them first.

- Data safety: no new permissions or SDKs, so the 1.5 answers stand — Firebase Analytics
  keeps `AD_ID` and `ACCESS_ADSERVICES_*` in the merged manifest, so "Device or other IDs —
  collected" stays declared.
- Foreground service declaration (location) and target API 36 are unchanged.

## Tag

`v1.6` is tagged on the commit that produced this AAB.
