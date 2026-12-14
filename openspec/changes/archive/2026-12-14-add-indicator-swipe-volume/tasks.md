# Tasks

## 1. Indicator swipe gesture

- [x] 1.1 Make the indicator window touchable and add the swipe-step constant: drop `FLAG_NOT_TOUCHABLE` from the indicator `WindowManager.LayoutParams` in `buildIndicatorParams()`, add `INDICATOR_SWIPE_STEP_DP = 16` to the companion object; verify with `./gradlew assembleDebug`.
- [x] 1.2 Attach a touch listener to the indicator view where it is inflated in `showLargeIndicator()` (set once per cached view): on `ACTION_DOWN` record the start coordinate and pick the axis from `prefs.orientation` (vertical → Y, horizontal → X); on `ACTION_MOVE` consume distance — while `|delta| >= stepPx`, call `adjustVolume(±1)` (up/right = raise) and subtract one step distance; verify by code review against design.md decisions 3–6 and `./gradlew assembleDebug`.

## 2. Verification

- [x] 2.1 Full build: `./gradlew assembleDebug` succeeds without warnings in the changed code.
- [ ] 2.2 On-device manual check (if a device is connected): tap a button so the digits appear, then swipe up/down (vertical layout) and left/right (horizontal layout) over the digits — volume follows the finger one step per ~16 dp; a short flick steps once; digits stay visible while swiping and hide ~2 s after the last step; at min/max the value stops; overlay buttons still tap/long-press/drag normally; `adb logcat -d -b crash` is clean.

## 3. Release prep

- [x] 3.1 Bump the version in `app/build.gradle.kts`: versionCode 30 → 31, versionName 2.4.0 → 2.5.0 (minor — new feature), per the repo versioning rule.

## Workflow follow-up

- Sync the delta spec into `openspec/specs/volume-overlay/spec.md` and archive the change (OpenSpec workflow).
- Commit the change together with the version bump; do not include the unrelated `.gitignore` edit.
