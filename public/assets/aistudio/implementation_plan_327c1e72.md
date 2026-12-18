# oniPlayer — Player Navigation, Settings Overhaul, Widgets & Pro Features Plan

This plan restores the bottom navigation bar on the Player screen by default, performs a full audit and pro-level overhaul of every Settings category (fixing several concrete data-loss and responsiveness bugs along the way), rebuilds and expands the home-screen widget suite with a new Compact Queue widget, and delivers your selected new features across playback, library insights, audio tools, and lyrics.

---

## User Review & Critical Decisions

Confirmed decisions from your answers:
- **Player screen bottom navigation bar**: Visible by default, keeping the Appearance toggle to hide it for a full-screen canvas experience.
- **Settings overhaul scope**: Full overhaul with new pro-level controls, plus auditing and fixing every existing option.
- **Home-screen widgets**: Fix state sync, action handling, and layout bugs; polish all 4 existing widget styles; add Shuffle, Repeat, and Favorite controls; add a new **Compact Queue (Up Next)** widget.
- **New feature categories**: All 4 selected — Playback tools (A-B loop & smart sleep timer), Library insights (duplicate & missing-art finder), Audio tools (stereo balance, crossfade curves, presets), and Lyrics tools (offset sync & quick sharing).

No further blocking decisions are needed before building. One UX note worth confirming if you have a preference:
- For **existing users** whose preference store already saved the hidden bottom-nav flag from the previous build, we plan to migrate/default the Player bottom navigation bar to **visible** once so the fix takes effect immediately, after which toggling it off stays respected.

---

## 1. Overview & Core Concept

### Goals
1. **Fix the Player bottom navigation bar regression** immediately so navigating between Library, Player, and Discover/Search always feels effortless on phones, while honoring the Appearance preference for users who prefer an uncluttered full-screen canvas.
2. **Audit and upgrade every Settings category** so zero options are incomplete, misleading, or silently ignored by backup/reset flows, and add pro-grade audio, playback, library, lyrics, storage, and gesture controls.
3. **Elevate the Home-Screen Widget Suite** while strictly preserving `oniPlayer`'s single-source-of-truth playback architecture and visually distinct widget roles—plus a brand-new **Compact Queue / Up Next** widget.
4. **Ship cohesive, high-value new features** integrated naturally into existing screens and design tokens without adding clutter or duplicate state systems.

### Architecture at a Glance

```
┌─────────────────────────────────────────────────────────────────────┐
│                     Single Authoritative Core                       │
│  ┌──────────────────────┐    ┌───────────────────────────────────┐  │
│  │  PlaybackController  │───▶│  Unified State & Preferences      │  │
│  │  (Media3 + Audio FX  │    │  • Playback, Queue, Favorites     │  │
│  │   + Crossfade Curves │    │  • Appearance, Skin & Lyrics      │  │
│  │   + A-B Loop + Timer)│    │  • Widget & Backup Snapshot       │  │
│  └──────────┬───────────┘    └─────────────────┬─────────────────┘  │
└─────────────┼──────────────────────────────────┼────────────────────┘
              │                                  │
     ┌────────┴────────┐               ┌─────────┴──────────┐
     ▼                 ▼               ▼                    ▼
┌──────────┐    ┌────────────┐   ┌───────────┐    ┌──────────────────┐
│ Player   │    │ Overhauled │   │ Library   │    │ 5 Distinct Home  │
│ Screen + │    │ Settings   │   │ Insights  │    │ Screen Widgets   │
│ Restored │    │ (Pro Audio │   │ & Cleanup │    │ • Mini Player    │
│ Nav Bar  │    │  & Backup) │   │ Suite     │    │ • Now Playing    │
└──────────┘    └────────────┘   └───────────┘    │ • Dynamic Album  │
                                                  │ • Lyrics         │
                                                  │ • Compact Queue  │
                                                  └──────────────────┘
```

---

## 2. User Experience & Visual Design

### Player Screen Bottom Navigation Bar
- Bottom navigation bar appears **by default** on phones when viewing the Player screen.
- Existing **Appearance → Layout → Show Bottom Navigation on Player** toggle remains available for users who want an edge-to-edge canvas view.
- Spacing, mini-controls, and seek bar insets automatically adapt cleanly whether the bottom bar is shown or hidden—no clipped buttons or overlapping lyric lines.

### Full Settings Audit & Overhaul

Every category is audited for correctness, clarity, and real functionality. Help icons stay hidden until explicitly toggled on.

| Category | Current Issues Found | Planned Action (Keep / Fix / Edit / Add) |
| :--- | :--- | :--- |
| **Appearance** | Bottom nav defaulted hidden; skin/AMOLED/glass/accent parity missing in widgets | **Fix** bottom nav default to `true` (with safe migration); **keep** all working theme, accent, seek bar, visualizer, and font-scale controls; **add** quick preview jump to Widgets appearance sync. |
| **Playback** | Pause-between-songs jumps in coarse 10-second steps (`0..600s`), making common 1–5s pauses impossible; Crossfade and Pause-between-songs can be turned on together with no guidance | **Upgrade** Pause-between-songs with quick presets (`Off, 1s, 2s, 3s, 5s, 10s, 15s, 30s, 60s`) plus fine slider; **add** conflict hint when both Crossfade and Pause-between-songs are active; **add** Crossfade Curve selector, Gapless toggle, Bluetooth auto-resume toggle, and playback speed presets with pitch lock. |
| **Audio & Equalizer** | Basic 5-band EQ, bass boost, and virtualizer only | **Add** Stereo L/R Balance slider, ReplayGain / loudness normalization mode (`Off`, `Track`, `Album`), preamp / limiter headroom safety, and per-output preset auto-switching (Speaker, Wired, Bluetooth). |
| **Library & Metadata** | Very sparse; no scan filtering or health insights | **Add** Library Insights card (lossless vs. lossy breakdown, missing artwork count, missing lyrics count, duplicate candidates), scan exclusion filters (skip short clips/ringtones under a configurable threshold, excluded folders), default sort order, and direct launch into the Advanced Tag Suite. |
| **Lyrics** | System overlay permission state is read once and stays stale after returning from Android settings | **Fix** overlay permission refresh on screen resume; **add** global & per-song LRC timing offset sync (`±` ms nudges with reset), lyric card sharing style defaults, font/alignment presets, and auto-scroll smoothness control. |
| **Storage & Cache** | No breakdown by cache type or cleanup visibility | **Add** categorized storage usage (album artwork thumbnails, online metadata/lyrics cache, temp files), one-tap orphaned thumbnail cleanup, and database health/compact status. |
| **Interaction & Gestures** | Gesture list is static/read-only | **Verify** start screen and keep-screen-on (both confirmed wired); **add** customizable swipe/double-tap seek intervals (`5s / 10s / 15s / 30s`), swipe-to-open-queue toggle, and haptic feedback toggle. |
| **Backup & Reset** | **Major bug**: Backup only saves basic player flags and playlists—completely omitting Appearance, Lyrics, Widgets, Crossfade/Delay, and custom EQ presets. Reset also leaves half the app untouched | **Fix** Backup & Restore to export/import a complete, versioned snapshot covering all preferences, custom EQ presets, lyrics settings, widget toggles, and playlists (with selective restore checkboxes and missing-track reporting); **fix** Reset to cleanly restore all sections with clear confirmation options. |
| **Widgets Manager** | No previews, no manual refresh trigger, no pin-to-launcher action, missing 5th widget controls | **Add** live mini previews for all 5 widgets, a **Force Refresh All Widgets** action, a **Pin to Home Screen** shortcut (where supported by the device launcher), and individual enable/disable & density controls synced immediately. |
| **Help & About** | Copy predates new help-icon toggle, updated backup scope, and widget troubleshooting | **Edit** FAQ & troubleshooting guidance to cover widget refresh/pinning, backup contents, and new pro controls. |

All new settings remain searchable via the existing Settings search bar with accurate keywords and live summary subtitles.

### Home-Screen Widget Suite (5 Differentiated Designs)

Each widget keeps its own intentional composition—never one layout stretched to fit different sizes:

```
┌──────────────────┐  ┌──────────────────────────────┐  ┌──────────────────┐
│   MINI PLAYER    │  │         NOW PLAYING          │  │  DYNAMIC ALBUM   │
│  Transport-first │  │      Flagship playback       │  │  Artwork-first   │
│ [Art] Title      │  │ [Art]  Title / Artist  [♥]   │  │ ┌──────────────┐ │
│ [Prev][▶][Next]  │  │ ━━━━━━━━━━ progress ━━━━━━━━ │  │ │ Full Artwork │ │
│ [⇄]  [♥]  [↻]    │  │ [⇄] [Prev] [ ▶ ] [Next] [↻]  │  │ │ [♥]  [ ▶ ]   │ │
└──────────────────┘  └──────────────────────────────┘  └──────────────────┘

┌──────────────────────────────┐  ┌──────────────────────────────┐
│            LYRICS            │  │    COMPACT QUEUE (UP NEXT)   │
│         Lyric-first          │  │      Queue-first (NEW)       │
│   Previous lyric (dimmed)    │  │ [▶] Current Track       [♥]  │
│ ► Active lyric (accent)      │  │  1. Next song — Artist       │
│   Next lyric (dimmed)        │  │  2. Following — Artist       │
│ [Prev] [▶] [Next]  [♥]       │  │  3. Upcoming — Artist        │
└──────────────────────────────┘  └──────────────────────────────┘
```

- **Concrete Widget Bugs Being Fixed**:
  1. **Dynamic Album missing from action refreshes**: Every widget control callback now refreshes *all 5* widgets consistently.
  2. **Stale state flash after button taps**: Action callbacks now push the updated state snapshot into Glance preferences *before* triggering redraws, eliminating sluggish/stale button states.
  3. **Pause-between-songs countdown bug in widgets**: Tapping play/pause on a widget during a between-songs delay now cancels the timer and stays paused (matching the in-app button fix) instead of accidentally starting playback.
  4. **Repeat mode desync (`ALL` vs `ONE` vs `OFF`)**: Replace the boolean repeat flag with the full 3-state repeat mode so widgets stay accurate and cycle cleanly.
  5. **Favorite state sync**: Add favorite status to widget state and a working toggle action across widgets.
  6. **Individual widget toggle sync**: Toggling any widget on/off or changing refresh interval in settings now updates affected widgets immediately.
  7. **Full skin parity**: Resolve Material You, artwork accent colors, AMOLED pure black override, corner radius, glass/transparency levels, and typography consistently inside widget rendering.
  8. **Resilient error fallback**: Wire the existing fallback view so any unexpected rendering failure degrades gracefully instead of crashing the widget slot.
  9. **Safe artwork downsampling**: Cap decoded widget artwork dimensions properly to prevent launcher binder size errors (`TransactionTooLargeException`) on high-resolution album covers while keeping covers crisp.
  10. **Metadata sizing correction**: Fix the flagship Now Playing default cell height (`4×2` target height instead of `4×1`) so launchers place it with balanced proportions out of the box.

- **Visual Polish & New Controls**:
  - Add **Shuffle**, **3-state Repeat** (`OFF / ALL / ONE`), and **Favorite** buttons with clear active-accent states and comfortable launcher touch targets.
  - Tighten typographic hierarchy, progress rail styling, frosted/AMOLED contrast, and adaptive visibility rules so controls never crowd or clip on narrower launcher grids.
  - Launch the **Compact Queue (Up Next)** widget showing the currently playing track plus the next 3–4 upcoming tracks (with tap-to-jump-to-track action, play/pause, and favorite toggle).

---

## 3. Suggested New Features (All 4 Selected Categories)

### 1. Playback Tools
- **A-B Loop**: Set Point A and Point B directly from the Player overflow/tools sheet, display subtle loop bracket markers right on the modern seek bar, toggle repeat on/off, and clear with one tap.
- **Smart Sleep Timer**: Choose fixed durations, **End of Current Track**, or **Finish Queue**, with optional **gentle audio fade-out** (15s–60s) and quick `+5 min` extension from the timer badge.
- **Fine-Grained Pause Between Songs**: Instant presets (`Off, 1s, 2s, 3s, 5s, 10s, 15s, 30s, 60s`) alongside a smooth slider and clearer interaction with Crossfade.

### 2. Library Insights & Cleanup
- **Library Insights Dashboard**: Visual summary card showing total duration, lossless vs. lossy ratio, codec distribution, tracks missing artwork, tracks missing lyrics, and album/artist counts.
- **Duplicate Track Finder**: Groups likely duplicates using smart multi-signal matching (normalized title + artist + similar duration, plus file size comparison)—strictly read-only/non-destructive with user-confirmed inspection before any removal or playlist cleanup.
- **Missing Artwork & Metadata Finder**: Filterable list of tracks needing cover art or tags, linking straight into the **Advanced Tag Suite** for batch fixing.
- **Scan Filters**: Exclude short audio clips (configurable minimum seconds) and specific folders from library scans so ringtones and voice notes stay out of your music library.

### 3. Audio Tools
- **Stereo L/R Balance**: Smooth channel balance slider with center detent and instant reset, applied directly inside the audio engine.
- **Crossfade Curves**: Choose between `Linear`, `Equal Power`, `Slow Fade`, and `Fast Cut` fade shapes for smoother track transitions.
- **Loudness / ReplayGain Normalization**: Support `Off`, `Track`, and `Album` modes (gracefully reading embedded tags when available, with safe headroom limiting).
- **Per-Output EQ Auto-Switch**: Remember preferred EQ presets separately for device Speaker, Wired Headphones, and Bluetooth devices and swap automatically on route change.

### 4. Lyrics Tools
- **LRC Timing Offset Sync**: Global and per-song offset controls (`-50ms`, `+50ms`, `-250ms`, `+250ms`, live tap-to-sync, and reset) persisted cleanly and reflected in both the Player and the Lyrics widget.
- **Quick Lyric Card Sharing**: Select 1–4 lyric lines (or the current active line) to render a styled, artwork-tinted shareable card (choice of clean presets: Minimal, Artwork Blur, High-Contrast AMOLED) and share via the standard Android share sheet.
- **Lyric Display & Scroll Polish**: Adjustable lyric alignment, font size preset, and auto-scroll smoothness option in Lyrics settings.

---

## 4. Key Product Decisions & Trade-Offs

- **Single Playback State Source**: A-B loop, smart sleep timer fade-out, crossfade curves, stereo balance, and widget actions all run through the existing playback controller—zero duplicate state loops in UI or widgets.
- **Glance / RemoteViews Constraints**: Home-screen widgets rely on Android `RemoteViews` (via Glance `1.1.1`), which limits continuous frame-by-frame animations and arbitrary vector masks. We design crisp static/state-driven layouts with properly sized rounded bitmaps, clear active states, and reliable refresh throttling to protect battery life.
- **Widget Acceptance Verification**: In addition to compilation and unit tests, full acceptance for the widget rebuild requires real launcher/emulator validation (adding, resizing, tapping controls during playback and delay countdown, switching AMOLED/accent skins, and verifying Up Next queue jumps).
- **Backup Compatibility**: Versioned JSON backup keeps backward compatibility with older backup files (gracefully filling defaults for newly added sections) so existing exports stay restorable.
- **Audio Hardware Variance**: Some Android devices restrict hardware EQ/balance/loudness APIs; controls degrade gracefully with clear status labels when a device reports no support.
- **Non-Destructive Library Cleanup**: Duplicate detection never deletes or merges tracks automatically—it highlights candidates side by side with bitrate/size/format metadata so you stay in control.

---

## 5. Technical Architecture & Data Strategy

### Phased Rollout Order
1. **Phase 1 — Player Bottom Nav & Settings Bug Fixes**: Restore `playerBottomNav` default to visible (preserving the toggle), fix overlay permission `ON_RESUME` refresh, upgrade pause-between-songs presets, and complete full Backup & Reset coverage.
2. **Phase 2 — Widget Core Fixes & 5th Widget**: Fix action refreshes, pre-write state updates, countdown-aware toggle, 3-state repeat, favorite sync, safe artwork sizing, full skin/AMOLED parity, error fallback, and launch the **Compact Queue (Up Next)** widget.
3. **Phase 3 — Widget Polish & Manager Upgrade**: Refine layouts across all 5 widgets with Shuffle/Repeat/Favorite buttons, fix Now Playing default cell sizing, and add live previews, Force Refresh, and Pin-to-Home-Screen in Widgets Settings.
4. **Phase 4 — Audio & Playback Pro Features**: Implement A-B loop (with seek bar markers), Smart Sleep Timer (end-of-track + fade-out), Stereo Balance, Crossfade Curves, ReplayGain mode, and per-output EQ preset switching.
5. **Phase 5 — Library Insights, Storage & Lyrics Tools**: Build Library Insights, Duplicate & Missing-Art Finder, Scan Filters, Storage breakdown & orphan thumbnail cleanup, LRC Timing Offset Sync (shared with Lyrics widget), and Quick Lyric Card Share.
6. **Phase 6 — Verification & Hardening**: Unit tests for backup/restore round-tripping, A-B loop bounds, crossfade curve math, duplicate grouping, LRC offset calculation, widget state mapping (including 3-state repeat and delay-countdown toggle); full build compile; and checklist for launcher/device widget verification.

### Persistence Strategy
- **Existing local DataStore stores** handle lightweight preferences (appearance, playback, audio tools, lyrics global defaults, widget settings, per-output EQ preset mapping) so everything remains instant and offline-first.
- **Existing local database** stores durable user-authored/curated records where appropriate (per-song lyric timing offsets, custom EQ presets, playlists) without modifying any existing local playback behavior.
- **Local media safety**: All online metadata/provider isolation rules stay intact—every new feature in this plan works 100% offline.

### Validation Plan
- Compile & unit test suite covering state transitions, backup schema migration, widget state adapters, and audio math helpers.
- Explicit **device/launcher verification checklist** for all 5 widgets (placement, resize breakpoints, play/pause during delay countdown, shuffle/3-state repeat/favorite sync, Up Next track jumping, AMOLED/accent skin switching, and Force Refresh / Pin flow).
