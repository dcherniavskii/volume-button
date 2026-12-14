# Design

## Context

See proposal.md — Why. Current state (see `openspec/specs/volume-overlay/`):
the large digits live in their own `TYPE_APPLICATION_OVERLAY` window created
in `OverlayService` (`indicatorView`, a `TextView` inflated from
`overlay_indicator.xml`, cached and reused across shows). The window is
fixed-size (widest readout + shadow padding) and currently carries
`FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE | FLAG_LAYOUT_IN_SCREEN`. Volume
changes already go through `adjustVolume(direction)` — learned system step,
grid alignment, boundaries, fallback counter — and end with
`updateVolumeText()` + `showLargeIndicator()` (which restarts the ~2 s hide
timer). Button layout orientation is `prefs.orientation`
(vertical = «+» top / «−» bottom; horizontal = «−» left / value / «+» right).

## Goals / Non-Goals

**Goals:**

- Make the indicator window receive touches while the digits are shown and
  turn movement along the layout axis into volume steps.
- Reuse the existing adjustment path so swipe steps behave exactly like
  button taps (step learning, grid snap, boundaries, decoupled-readback
  counter).

**Non-Goals:**

- No new settings (no toggle, no adjustable swipe distance).
- No changes to indicator placement, sizing, opacity, or animations.
- No changes to `volume-control` semantics — swipe is just another trigger
  of `adjustVolume()`.

## Decisions

1. **Drop `FLAG_NOT_TOUCHABLE` from the indicator window.** The digits become
   a gesture surface; touches inside the window are consumed by it, touches
   outside pass through as before. The overlay buttons are a separate window,
   so their tap/long-press/drag logic is untouched. Alternative (a separate
   transparent touch-proxy window) was rejected as unnecessary complexity.

2. **Touch listener set once at inflation.** `indicatorView` is cached and
   reused across shows; the listener is attached where the view is inflated
   in `showLargeIndicator()`, not per show.

3. **Gesture axis comes from `prefs.orientation` at `ACTION_DOWN`** —
   vertical layout → Y axis, horizontal layout → X axis. This matches the
   user-facing rule and the existing placement logic. Alternative (lock the
   axis by the first dominant movement direction) was rejected: the axis must
   be predictable and tied to the layout, per the requirement.

4. **Direction maps to the «+» button side:** swipe up (vertical) / right
   (horizontal) = raise; down / left = lower. Matches the physical direction
   of «+» and standard slider conventions.

5. **Distance-consumption accumulation.** Keep the gesture start coordinate
   and the signed delta along the axis. While `|delta| >= stepPx` (16 dp ×
   density), fire `adjustVolume(±1)` and subtract one step distance from the
   delta (advance the virtual start). Crossing back re-fires in the opposite
   direction after the distance is consumed again — no double-fire from
   jitter around the threshold. Alternative (delta since the last event) was
   rejected: it double-counts small back-and-forth jitter.

6. **Each step calls the existing `adjustVolume(direction)`.** It already
   ends with `showLargeIndicator()`, which restarts the hide timer and
   smoothly restores the digits if they were mid-fade-out — swipe-visible
   behavior comes for free. No new volume logic.

7. **New constant `INDICATOR_SWIPE_STEP_DP = 16`** in the companion object,
   next to the other indicator constants.

## Risks / Trade-offs

- [While the digits are shown they swallow touches inside their own small
  window (≈ digits + 8 px shadow padding) for up to ~2 s] → Accepted: area
  is tiny and transient; the window is removed right after the hide
  animation. Alternative (shrinking the touch area to the glyph bounds) was
  rejected as fiddly for negligible benefit.
- [If the indicator window overlaps the overlay buttons (screen-edge
  clamping), taps on the covered button area land on the digits instead] →
  Accepted: rare, transient; the digits disappear after the delay. The
  indicator is added after the overlay, so it is on top where they overlap.
- [16 dp per step is a fixed feel; a full 0→100 sweep needs a long drag on
  streams with many steps] → Accepted per user decision (continuous,
  "за пальцем"); the constant is easy to tune later.

## Migration Plan

None — new additive behavior, no settings or data changes. Version bump
minor: 2.5.0 (versionCode 31), committed together with the change.

## Open Questions

None.
