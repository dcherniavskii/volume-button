# Tasks

## 1. Implementation

- [x] 1.1 Add the large indicator setting: `Prefs.showLargeIndicator`
  (default enabled) and a switch on the settings screen near "Volume value";
  EN + RU strings in `strings.xml`. Verification: the switch shows the
  saved/default state and persists across an app restart.
- [x] 1.2 Implement the large indicator in `OverlayService`: a transient
  non-touchable overlay window with large bold percentage digits (light
  color, halo shadow, ~48 sp), shown on app-initiated volume changes (the
  `adjustVolume` path) and updated on each long-press tick; auto-hide ~2 s
  after the last change; window alpha = overlay opacity; placement per screen
  side (vertical: left→right, right→left; horizontal: top→below,
  bottom→above; ~16 dp margin, clamped to screen bounds); removed on overlay
  rebuild. Verification: `./gradlew assembleDebug` succeeds; the code matches
  the spec scenarios.
- [x] 1.3 Bump the version: versionCode 29, versionName 2.3.0 in
  `app/build.gradle.kts` (minor feature). Verification: the Gradle file shows
  the new values.

## 2. Test build and device check

- [x] 2.1 Build the debug APK and install it on the tablet (`adb push` +
  `pm install -r -g` per AGENTS.md); check there are no crashes after
  installation (`adb logcat -d -b crash`). Verification: the app launches and
  the crash buffer is clean.

## 3. Review fixes (tablet testing round 1)

- [x] 3.1 Scale the large digits with the button size preset (S 36 sp /
  M 48 sp / L 60 sp) instead of a fixed size. Verification: the digit size
  changes with the preset on the next shown indicator.
- [x] 3.2 Default the large indicator to disabled (`show_large_indicator`
  default `false`). Verification: a fresh install shows no digits until the
  switch is enabled.
- [x] 3.3 Keep the digits in a fixed position while the volume changes:
  fixed-size indicator window (widest readout, centered text, shadow buffer).
  Verification: no left/right jumping during tap/long-press on the tablet.

## 4. Review fixes (tablet testing round 2)

- [x] 4.1 The large digits follow the overlay while it is dragged: shared
  placement helper (`applyIndicatorPosition`), recomputed on every drag move
  (`moveIndicatorWithOverlay`). Verification: dragging with the digits shown
  moves them together; `assembleDebug` succeeds.

## Workflow follow-up

- User verification gate: the user tests the debug build on the tablet (large
  digits on tap/long press, ~2 s auto-hide, side placement in both layouts,
  opacity matching the buttons, toggle off hides the digits, external volume
  changes do not trigger the digits).
- After confirmation: build the release (`./gradlew assembleRelease`), commit
  code + version bump, sync the delta specs into the main specs, and archive
  the change.