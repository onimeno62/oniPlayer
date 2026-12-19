# Release Engineering & Stability Notes (Phase A)

## Versioning
`app/build.gradle.kts` now supports optional build-time overrides while defaulting safely to `versionCode = 1` and `versionName = "1.0"`:

- Gradle properties: `./gradlew :app:assembleDebug -PversionCode=2 -PversionName=1.1.0`
- Environment variables: `ONI_VERSION_CODE=2 ONI_VERSION_NAME=1.1.0 ./gradlew :app:assembleDebug`

## Signing Continuity
- Never change `applicationId` (`com.aistudio.oniplayer.mxvpxz`) without an explicit migration strategy and user approval.
- Do not generate a fresh random debug keystore per CI run — that breaks in-place APK upgrades on user devices.
- `.github/workflows/experimental-release.yml` now restores `debug.keystore` from the GitHub repository secret `ONIPLAYER_DEBUG_KEYSTORE_BASE64`:
  1. Locally encode your existing stable debug keystore (do **not** commit it):
     `base64 -w0 debug.keystore`
  2. Add that value as GitHub repository secret `ONIPLAYER_DEBUG_KEYSTORE_BASE64`.
- Release builds continue to read `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` from the environment (never commit `.jks` files or passwords).

## Room Schema Export & Migrations
- `OniDatabase` (`version = 9`) now exports Room schemas to `app/schemas/` via KSP (`room.schemaLocation`).
- `.fallbackToDestructiveMigration()` has been removed so user playlists, favorites, ratings, lyrics, and custom tags are never silently wiped on schema mismatch.
- `OniDatabase.ALL_MIGRATIONS` exposes migrations `5→6`, `6→7`, `7→8`, and `8→9`, covered by `OniDatabaseMigrationTest`.

## R8 / ProGuard
- `app/proguard-rules.pro` keeps `MusicPlaybackService`, `FloatingLyricsService`, Glance `*WidgetReceiver` classes, all `ActionCallback` implementations, Room entities, and Moshi adapters under `android.enableR8.fullMode=true`.

## Workflow Handoff
GitHub Actions cannot be triggered from this workspace. After transferring changes to GitHub:
1. Ensure `ONIPLAYER_DEBUG_KEYSTORE_BASE64` is configured in Repository Secrets.
2. Run **Experimental APK Release** via `workflow_dispatch` (or push workflow change to `main`).
3. Verify the uploaded `oniPlayer-experimental-<sha>.apk` against `SHA256SUMS.txt`.
