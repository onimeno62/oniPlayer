# oniPlayer Local-First Audit & Validation Summary

## Product Scope
- **Local-first music player only.** Phase E (Discover, Audius, MusicBrainz provider architecture, online browsing/streaming ecosystems) is permanently excluded and was not added or restored.
- **No direct GitHub operations** were executed from this environment. Transfer changes manually to GitHub and trigger Actions there.

## Completed Phases

### Phase A — Stability & Release Engineering
- `settings.gradle.kts`: aligned `rootProject.name = "OniPlayer"` with `strings.xml` and `metadata.json`.
- `app/build.gradle.kts`: parameterized `versionCode` / `versionName` via optional `-PversionCode` / `-PversionName` or `ONI_VERSION_CODE` / `ONI_VERSION_NAME` (defaulting safely to `1` / `"1.0"`). Configured KSP `room.schemaLocation` -> `app/schemas/`. Did **not** modify `applicationId`, `signingConfigs`, `minSdk`, `targetSdk`, or `compileSdk`.
- `OniDatabase.kt`: enabled `exportSchema = true`, removed `.fallbackToDestructiveMigration()` so user data cannot be silently wiped, and exposed `ALL_MIGRATIONS` (`5→6`, `6→7`, `7→8`, `8→9`).
- `app/proguard-rules.pro`: added R8 fullMode keep rules for `FloatingLyricsService`, Glance `*WidgetReceiver`, and all `ActionCallback` implementations.
- `.github/workflows/experimental-release.yml`: switched to pinned `./gradlew`, stopped generating a throwaway random keystore per run, and restored signing continuity from GitHub secret `ONIPLAYER_DEBUG_KEYSTORE_BASE64`. Runs `:app:testDebugUnitTest` and `:app:assembleDebug`.
- Added `app/src/test/java/com/example/data/database/OniDatabaseMigrationTest.kt` and `docs/RELEASE_ENGINEERING.md`.

### Phase B — Storage & Library Reliability
- Added `app/src/main/java/com/example/data/storage/MediaStoreStorageHelper.kt`:
  - `PendingCleanupStore`: durable `SharedPreferences`-backed store replacing the volatile in-memory set so interrupted cleanup paths cannot re-enter as duplicates after process death.
  - `MediaStoreStorageHelper`: SDK-branched delete & rename (`API 24–28` direct `File` + MediaStore sync, `API 29` `RecoverableSecurityException` consent, `API 30+` `MediaStore.createDeleteRequest` / `createWriteRequest`).
  - Removed destructive `FileOutputStream(oldFile).write(ByteArray(0))` truncation and `System.gc(); System.runFinalization()` loops.
- `MusicRepository.kt`: persisted pending cleanup paths, stopped silent background `contentResolver.delete(...)` without consent, added API-safe `MIME_TYPE`, `DATE_ADDED`, and `BITRATE` (API 30+) columns, and skipped `content://` SAF URIs during stale-file `File.exists()` pruning.
- `MusicPlayerViewModel.kt` + `MainActivity.kt`: fixed `deleteSongPhysically` so Room DB deletion waits for `Deleted`/`NotFound` or granted user consent (`RESULT_OK`), and routed `renameSongFile` through `MediaStoreStorageHelper` with consent retry.
- Added `app/src/test/java/com/example/data/storage/MediaStoreStorageHelperTest.kt`.

### Phase C — Playback Quality & Audio Engine
- `MusicPlaybackService.kt`: replaced the continuous 250ms/500ms polling loop with reactive `controller.state.collect` updates plus a lightweight 1s progress/lyrics ticker active **only while playing**.
- `AudioTransitionMath.kt`: added `replayGainDbToMultiplier(gainDb, preampDb, peak)` with peak clipping protection.
- Added `app/src/test/java/com/example/playback/ReplayGainMathTest.kt`.

### Phase D — Advanced Local Library & Queue Features
- Added `app/src/main/java/com/example/data/playlist/PlaylistCodec.kt`: offline M3U/M3U8 & PLS parser, exporter, and non-destructive library matcher (exact path → case-insensitive path → filename → normalized title+artist).
- Fixed `LibraryExtensions.kt`: replaced the fake in-memory M3U export `Toast` with a real SAF `ActivityResultContracts.CreateDocument("audio/x-mpegurl")` writer using `PlaylistCodec.exportM3u8(...)`, and upgraded import matching to `PlaylistCodec`.
- Added `app/src/main/java/com/example/data/preferences/PlaybackBookmarksStore.kt`: durable local store for playback bookmarks and multiple saved playback queues, wired into `MusicPlayerViewModel`, `PlayerQueueSheet` (save/restore/delete queues), `PlayerMenuModal`, and `PlayerBookmarksDialog`.
- Added `PlaylistCodecTest.kt` and `BookmarksAndQueuesStoreTest.kt`.

### Phase F — UI/UX, Accessibility & Performance Audit
- Verified zero missing `LazyColumn`/`LazyVerticalGrid` `key =` values across `ui/library/` and `LibraryScreen.kt`.
- Verified zero Discover, Audius, Analyzer Pulse, or Motion & Glow UI remnants.
- Fixed Player Sleep Timer button/menu labels showing `"0m"` during End-of-Track / Finish-Queue modes (now displays `"Active"` / `"Timer Active"`).
- Upgraded `PlayerQueueSheet` drag handle and remove-from-queue button touch targets from `36.dp` to `48.dp`.

## Items Requiring Explicit User Approval (Not Modified)
1. **Empty-library SoundHelix preview tracks** (`MusicRepository.kt:getPreviewStreamingTracks()`): still retained when local storage is empty to avoid silently deleting existing behavior. Approve if you want these removed for strict offline-only behavior.
2. **Legacy MusicBrainz tag lookup in `GeminiMusicService.kt`**: retained because it powers the existing Tag Suite lookup tab, not a Discover screen. Approve if you want online tag lookup removed.
3. **Room migrations 1→5**: only migrations `5→6→7→8→9` exist; ancient v1–v4 databases would now throw rather than destructively wipe data.
4. **`android:usesCleartextTraffic="true"`** in `AndroidManifest.xml`: retained pending confirmation no local HTTP stream/artwork relies on it.
5. **Backup folders** (`app_backup_before_sync_repair/`, `gradle_backup_before_sync_repair/`): untouched in workspace root.

## Validation Notes (Cannot Run in Container)
Please verify on a physical device / launcher:
- Scoped storage delete/rename consent dialogs on API 29 and API 30+, plus removable SD card access.
- Real SAF `.m3u8` export and re-import across storage providers.
- Home-screen widget placement, resizing, controls, and theme sync.
- Bluetooth/wired headset reconnect, audio focus ducking/pause, and background playback.
- Sleep timer countdown and fade-out behavior when the Activity is closed.
