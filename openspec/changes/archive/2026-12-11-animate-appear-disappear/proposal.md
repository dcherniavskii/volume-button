# Proposal

## Why

The large volume digits appear and disappear abruptly (instant window
add/remove). An iOS-style show/hide animation — a fade with a subtle scale
bounce — would make the indicator feel polished and native next to the system
volume UI, matching the app's attention to visual detail.

## What Changes

- The large indicator animates in when shown: fade-in plus scale-up
  (0.8 → 1.0) with a gentle overshoot (~220 ms).
- It animates out after the hide delay: fade-out plus slight scale-down
  (~200 ms), then the window is removed.
- A new volume change during the hide animation smoothly restores the digits.
- The animation scales around the window center — the fixed-position behavior
  (no drifting while the value updates) is preserved.
- Overlay rebuild / service destroy removes the indicator immediately (no
  animation).
- Scope extension (same request round): the overlay buttons get the same
  treatment — they animate in when the overlay appears (service start,
  self-heal, boot autostart, autostart on app return) and animate out when
  the overlay is dismissed via the master switch (the service stops after
  the animation finishes).
- Overlay rebuilds (settings or theme changes) stay instant — the animation
  applies to real appearance/dismissal, not to replacement.
- Version bump on commit: minor — 2.4.0 (versionCode 30).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `volume-overlay`: new requirement "Large indicator show/hide animation" —
  iOS-style fade + scale in/out, smooth re-show when a volume change
  interrupts the fade-out, center-anchored scaling that keeps the fixed
  position. Plus new requirements for the overlay buttons' appearance and
  dismissal animation (same motion; rebuilds stay instant).

## Impact

- `OverlayService.kt` — animation on the indicator window (show/hide/resume
  paths); new timing/scale constants.
- No settings changes, no new strings, no new permissions.
- Process: test-first — debug build → tablet verification → after
  confirmation: release build, GitHub release, commit, change archive.