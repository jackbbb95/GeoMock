# Release 1.7 — readiness check

Checked 2026-12-14 on `fix/geocoder-platform-crash` (fix in `f53447c`, version bump in the
follow-up commit). Everything below was verified on this machine.

## What the build will ship

| Item | Value |
| --- | --- |
| versionCode / versionName | 7 / 1.7 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 26 |
| Bundle | `app/build/outputs/bundle/release/app-release.aab`, 4,694,393 bytes |
| APK | `app/build/outputs/apk/release/app-release.apk`, 2,059,551 bytes |
| Signing key | `key0`, CN=Jonathan Bogle, SHA-256 `33331dac…ef293` — same key as 1.5 and 1.6 |
| Lint (vital release) | No fatal issues |
| Unit tests | 10 pass, 0 failures |
| Minification | unchanged from 1.6: R8 + resource shrinking |

Dependencies and native libraries did not change, so the 16 KB page-size compliance checked
for 1.5 still holds.

## Changed in 1.7

### 1. Crash in address search

Crashlytics, issue `AddressGeocoder.geocodeAsync`: 26 fatal events from one user on 1.6,
`java.lang.NullPointerException` — `LocationSnapshot.setPosSource(String) on a null object
reference`, thrown out of `Geocoder.getFromLocationName`.

The null is inside the platform geocoder; `android.os.Parcel.createExceptionOrNull` at the
top of the stack means the exception was raised on the far side of the Binder call and
rethrown in the app. No query, bound or API level avoids it. The app only caught `IOException`
and `IllegalArgumentException`, so the NPE escaped `geocodeOrNull`, left the
`viewModelScope.launch` block uncaught and killed the process.

`AddressGeocoder.geocodeOrNull` now catches `RuntimeException` as well and treats it as a
failed lookup, so the search reports "Couldn't reach the address service" instead of closing
the app. The message is unchanged in this release.

## Verified

- `assembleRelease`, `bundleRelease`, `testReleaseUnitTest`, `lintVitalRelease` all pass.
- The release APK verifies against the existing keystore with no property overrides and
  reports `versionCode='7' versionName='1.7'`.
- By reading, not by test: the new `catch` returns `null`, which `search` maps to
  `GeocodeOutcome.Error`. No unit test covers it — `Geocoder` is framework code and the module
  has only `junit`, so the behaviour is a code path, not a test.

## Not verified

- The crash itself: it comes from an OEM geocoder service and was not reproducible without
  the reporting device. The fix is proven to compile and to map the failure to an error
  state, not to make that device's address search work.
- 1.6 → 1.7 in-place upgrade through Play. Nothing touches persisted data (DataStore and the
  preferences schema are untouched since 1.5), but the Play-signed upgrade is the only way
  to prove it.
- Address search on 1.6's tested devices was not re-run; the changed code runs only on the
  failure path.

## Play Console fields for this upload

- Release notes, 500 characters:

  > Fixes a crash when searching for an address. On some devices the system geocoder fails
  > with an error of its own, and the app closed instead of showing the failure. A search
  > that cannot complete now shows an error message.

- Data safety: no new permissions or SDKs, so the 1.6 answers stand — Firebase Analytics
  keeps `AD_ID` and `ACCESS_ADSERVICES_*` in the merged manifest, so "Device or other IDs —
  collected" stays declared.
- Foreground service declaration (location) and target API 36 are unchanged.

## Tag

`v1.7` goes on the commit that produced this AAB.
