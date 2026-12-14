# Release 1.5 — readiness check

Checked 2026-11-08 against `main` at `5ebde71`. Everything below was verified on this
machine, not remembered.

## What the build will ship

| Item | Value |
| --- | --- |
| versionCode / versionName | 5 / 1.5 |
| compileSdk / targetSdk / minSdk | 36 / 36 / 26 |
| Bundle | `app/build/outputs/bundle/release/app-release.aab`, 4.5 MB |
| Signing key | `key0`, RSA 2048, valid 2024-10-07 → 2049-10-01 |
| Lint (vital release) | 0 issues |
| Unit tests | pass |
| 16 KB page size | 8 native libs (`androidx.graphics.path`, `datastore_shared_counter`), all 16384-aligned on arm64/x86_64 — compliant |
| Minification | on: R8 + resource shrinking (4.5 MB bundle, 2.0 MB APK) |

## Fixed

### 1. Signing key location

`~/.gradle/gradle.properties` has `GEOMOCK_RELEASE_STORE_FILE=geomock_keystore.jks`, a
relative path, and `file()` in `app/build.gradle.kts` resolves it against the **app
module** — so before this was fixed the build failed with:

```
> Keystore file '/Users/bogle/.../GeoMock/app/geomock_keystore.jks' not found
```

The keystore was at the repository root. It now lives at `app/geomock_keystore.jks`, which
is where the existing relative property points, so no build-script change was needed.
`*.jks` is ignored by git, so the key is still never committed.

`:app:bundleRelease` now builds and signs with no property overrides.

### 2. Debug logging in release

`MainActivity.onCreate` planted `Timber.DebugTree()` unconditionally, so a release build
wrote mock coordinates and provider state to logcat. It is now behind
`if (BuildConfig.DEBUG)`.

### 3. Minification and resource shrinking

`isMinifyEnabled` and `isShrinkResources` are on for release. The bundle drops from 13.1 MB
to 4.5 MB, the APK to 2.0 MB, with no custom keep rules; `mapping.txt` keeps line numbers
and `uploadCrashlyticsMappingFileRelease` is part of the release build.

Checked on a Pixel 10 Pro emulator (API 37, 16 KB page-size image) with the signed release
APK: cold launch, Hilt graph and ViewModels, the `@Serializable` navigation route, map
tiles, search field, mock service start (foreground notification, fused provider reporting
`mock`), and the service stopping itself when the mock-location app-op is revoked. No
crashes and no `ClassNotFoundException` / `NoSuchMethodError` / `NoClassDefFoundError` in
logcat.

Still unverified under R8: submitting an address and rendering the geocode results — the
emulator was in use by another session and the run stopped there. Verified later on the
physical Pixel 11 Pro instead: the query returned `1 Ashburton Pl, Boston, MA 02108, USA`
and the camera moved there, so the `Geocoder` path works in the minified build.

### 4. Edge-to-edge was only nominal

The window was edge-to-edge, but `Scaffold`'s default `contentWindowInsets` padded the map
by the system bars, so the map stopped at the status and gesture bars and they showed the
window background (`Theme.Material`'s near-black) — the "dark bars" that looked like opaque
system bars. The map is now full-bleed (`contentWindowInsets = WindowInsets(0)`) and only
the overlays are inset: `statusBarsPadding()` on the search bar and the star button,
`navigationBarsPadding()` on the mock button column. `Scaffold` derives the FAB offset from
`contentWindowInsets`, so with zeroed insets that padding has to be applied explicitly.

Checked on a Pixel 11 Pro in dark mode: the map is visible behind the status bar and the
gesture bar, the search field starts below the status bar, and the mock button sits above
the gesture bar.

## Blockers

### 5. Play Console fields for this upload

Not checkable from the repository, but they block publishing:

- Release notes for 1.5 (500 chars).
- Data safety form: the merged manifest carries `AD_ID` and `ACCESS_ADSERVICES_*` from
  Firebase Analytics, so "Device or other IDs — collected" must still be declared.
- Foreground service declaration (location) — required since targetSdk 34, so 1.4 already
  had it; confirm it is still approved for the new target.
- Target API compliance: this build fixes it (36), which is why the update was blocked.

## Should fix before uploading

### 6. Tag the release

`versionCode`/`versionName` were bumped inside the "Target Android 16" commit. `v1.5` is
tagged on the commit that produced this AAB, so the shipped source is identifiable. Keep
the Play release notes next to it.

### 7. No CI

There is no `.github/` workflow, so nothing builds the release bundle on push. That is how
the signing break went unnoticed. A single job running `assembleRelease` (with the keystore
as a secret) would catch it before an upload.

## Worth testing on a device

These paths changed in 1.5 and cannot be exercised here:

- Clean install on Android 16: edge-to-edge, checklist, permission prompts
  (location + `POST_NOTIFICATIONS`), foreground service start, mock, stop.
- **Upgrade 1.4 → 1.5 with starred locations saved.** DataStore went 1.1.1 (OkioStorage)
  to 1.1.7 (FileStorage). File format is the same proto, but the upgrade is the only way to
  prove the saved stars survive; a failed read falls back to empty preferences silently.
- Deny notification permission: the mock still starts and stops.
- Remove GeoMock from "select mock location app" while mocking: service stops, no crash.
- Address search: hit, no match, airplane mode, and while mocking active.
- Back gesture while the checklist dialog is up (predictive back is on by default at
  targetSdk 36).

## Nice to have, not blocking

- `androidTest`/`test` are still the Android Studio templates except
  `LatLngPreferenceParsingTest`; the new `AddressGeocoder` has no tests, and its outcome
  mapping (`NoResults` / `Unavailable` / `Error`) is pure enough to test.
- `backup_rules.xml` and `data_extraction_rules.xml` are untouched templates with
  `allowBackup="true"`, so starred and last-known locations are backed up by default.
  Decide whether that is wanted.
- Picking a search result moves the camera but leaves the old query in the field.
- The notification channel name is the sentence "Channel used to notify the user of their
  continuously mocked location"; it is what the user sees in system settings.
