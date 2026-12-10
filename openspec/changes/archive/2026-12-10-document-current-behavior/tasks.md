# Tasks

## 1. Spec verification against code

- [x] 1.1 Verify `volume-overlay` against `OverlayService.kt` and
  `res/layout/overlay_volume.xml`: every requirement and scenario in
  `specs/volume-overlay/spec.md` traces to code (tap/long-press/drag,
  position and its persistence, size/shape/opacity/layout/margins, value
  visibility). Fix discrepancies in the spec (the code is the source of
  truth). Verification: every scenario is confirmed by code, or the
  discrepancy is fixed in the spec.
- [x] 1.2 Verify `volume-control` against `OverlayService.kt` (`probeStep`,
  `systemStep`, `adjustVolume`, `updateVolumeText`, `volumeSyncRunnable`,
  `shownIndex`): net-zero probe, grid alignment (19→30/10 with step 10),
  boundaries, percentage round(index/max×100), resync 500 ms, fallback
  counter. Verification: the numeric examples and timings in the spec match
  the code.
- [x] 1.3 Verify `audio-routing` against `AudioRouter.kt`: three
  call-detection sources, call priority, the 1 s grace period and its
  time-based expiry, return to STREAM_MUSIC, behavior without telephony.
  Verification: the `resolveStream()` logic and hysteresis match the spec
  scenarios.
- [x] 1.4 Verify `overlay-settings` against `SettingsActivity.kt`,
  `Prefs.kt`, and `res/layout/activity_settings.xml`: master switch and
  revert without permission, banner, one-time runtime permission request,
  customization controls and their defaults, autostart (availability and
  value preservation), "Battery & autostart" section, immediate application,
  autostart on app return. Verification: the defaults and conditions in the
  spec match `Prefs.kt` and the screen code.
- [x] 1.5 Verify `service-lifecycle` against the lifecycle part of
  `OverlayService.kt`, `BootReceiver.kt`, and `AndroidManifest.xml`:
  foreground specialUse and repeated startForeground, START_STICKY, window
  self-healing, BOOT_COMPLETED (enabled && autoStart), USER_PRESENT/
  SCREEN_ON, stop without permission. Verification: the receiver filters and
  `onStartCommand` branches match the scenarios.
- [x] 1.6 Verify `theming-localization` against `res/values/themes.xml`,
  `values/colors.xml`, `values-night/colors.xml`, `values/strings.xml`,
  `values-ru/strings.xml`: DayNight without manual choice, dark button
  background and light icons in both themes, halo shadow, WCAG AA target,
  all strings in strings.xml, RU+EN. Verification: the palettes and string
  sets confirm the requirements; no hardcoded user-facing strings in code.
- [x] 1.7 Verify `platform-contract` against `AndroidManifest.xml` and
  `app/build.gradle.kts`: the permission list and purposes, minSdk 29 /
  targetSdk 34, no network permissions. Verification: the manifest and Gradle
  config match the spec requirements.

## 2. Validation

- [x] 2.1 Run `openspec validate document-current-behavior --strict` and fix
  all remarks (including those found during verification) until it passes
  fully. Verification: the command completes without errors or warnings.

## Workflow follow-up

- Sync the delta specs into the main `openspec/specs/` (openspec-sync-specs
  workflow): after syncing, `openspec list --specs` shows all seven
  capabilities of the baseline documentation.
- Archive the change (openspec-archive-change workflow): the change moves to
  `openspec/changes/archive/`, and the baseline specs are fixed as the source
  of truth.