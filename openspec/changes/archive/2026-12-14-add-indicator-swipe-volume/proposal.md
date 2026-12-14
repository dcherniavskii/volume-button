# Proposal

## Why

The large volume digits appear next to the overlay for a couple of seconds
after an app-initiated volume change, but they are purely informational —
their window is not touchable. Turning them into a gesture surface gives the
user a fast, direct way to keep adjusting the volume while the digits are on
screen, without hunting for the small buttons.

## What Changes

- While the large indicator is visible, swiping over the digits changes the
  volume continuously: the volume follows the finger, one system step per a
  fixed swipe distance (~16 dp along the gesture axis). A short flick steps
  once; a longer drag steps repeatedly, in both directions.
- The gesture axis follows the button layout: vertical layout → swipe up /
  down; horizontal layout → swipe left / right. Swiping toward the «+» button
  (up in vertical layout, right in horizontal layout) raises the volume; the
  opposite direction lowers it.
- Each step uses the existing adjustment semantics (learned system step,
  grid alignment, boundaries, fallback counter) — no new volume logic.
- The indicator window becomes touchable; while the digits are shown they
  receive touches within their own small window area only. The hide timer
  restarts on every swipe step, so the digits stay visible while swiping and
  for the usual delay after the last step.
- No new setting: the gesture is always active whenever the large indicator
  is shown.

## Capabilities

### New Capabilities

(none)

### Modified Capabilities

- `volume-overlay`: the large indicator gains a new interaction — swipe over
  the digits adjusts the volume by system steps (new requirement); the
  indicator window becomes touchable while shown (affects the "Stable
  indicator position during changes" area only in that the window now also
  receives touches; placement, sizing and animation behavior are unchanged).

## Impact

- `app/src/main/java/com/volumebutton/OverlayService.kt` — indicator window
  flags (drop `FLAG_NOT_TOUCHABLE`), a touch listener on the indicator view,
  swipe accumulation state, reuse of `adjustVolume()` for each step.
- No layout/XML changes expected; no new permissions; no settings changes.
- Version bump: minor (new feature) — 2.5.0, versionCode 31.
