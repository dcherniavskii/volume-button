# Tasks

## 1. Implementation

- [x] 1.1 Add the iOS-style show/hide animation to the large indicator in
  `OverlayService`: fade + scale-in with a gentle overshoot on show
  (properties set before `addView`), fade + scale-out after the hide delay
  then removal, smooth re-show when a volume change interrupts the fade-out,
  immediate removal on overlay rebuild/destroy, center pivot. Verification:
  `./gradlew assembleDebug` succeeds; the code matches the spec scenarios.
- [x] 1.2 Bump the version: versionCode 30, versionName 2.4.0 in
  `app/build.gradle.kts` (minor feature). Verification: the Gradle file shows
  the new values.

## 2. Test build and device check

- [x] 2.1 Build the release APK (user requested release instead of debug) and
  install it on the tablet (`adb push` + `pm install -r -g` per AGENTS.md);
  crash check (`adb logcat -d -b crash`). Verification: the app launches and
  the crash buffer is clean.

## 3. Scope extension: overlay buttons animation

- [x] 3.1 Animate the overlay buttons: appearance (buildOverlay add path —
  fade + scale-in with overshoot to the configured opacity, center pivot)
  and dismissal (master switch off — fade + scale-out, then removeOverlay +
  stopSelf); rebuilds stay instant; constants renamed to generic `ANIM_*`.
  Verification: `./gradlew assembleRelease` succeeds; the code matches the
  spec scenarios.
- [x] 3.2 Rebuild the release APK (version stays 2.4.0 / versionCode 30 —
  the bump is uncommitted) and install it on the tablet; crash check.
  Verification: the app launches and the crash buffer is clean.

## Workflow follow-up

- User verification gate: the user tests the animation on the tablet (show
  bounce, hide fade, re-show during fade-out, drag-follow unaffected).
- After confirmation: release build, GitHub release + tag, commit, sync the
  delta specs into the main specs, archive the change.