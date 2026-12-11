# Design

## Context

The large indicator is a transient fixed-size overlay window (see the
archived change `add-large-volume-indicator`). It is currently added and
removed abruptly. Motivation — see proposal.md (Why).

## Goals / Non-Goals

**Goals:** iOS-style fade + scale in/out; smooth re-show when a volume change
interrupts the fade-out; keep the fixed-position guarantee.

**Non-Goals:** no changes to placement/opacity/size logic; no reduce-motion
handling; no animation for the small value label.

## Decisions

1. **ViewPropertyAnimator on the indicator view** (alpha, scaleX/Y) — no new
   dependencies, hardware-accelerated, works on overlay windows.
   Alternative considered: window-level animations (rejected — limited API
   surface for overlay windows).
2. **Show**: set alpha 0 / scale 0.8 before `addView` (no first-frame flash),
   then animate to 1.0 over ~220 ms with `OvershootInterpolator(1.2f)` — a
   subtle iOS-like bounce. Pivot set to the window center.
3. **Hide**: after the existing ~2 s delay, animate alpha→0 and scale→0.92
   over ~200 ms (`AccelerateDecelerateInterpolator`), then
   `removeViewImmediate` in `withEndAction`.
4. **Re-show during hide**: cancel the running animation and animate back to
   alpha 1 / scale 1 (no snap); during long-press ticks on a visible view the
   same call is a visual no-op.
5. **Rebuild / destroy path**: `removeOverlay()` removes the indicator
   immediately (cancel + `removeViewImmediate`) — no animation while the main
   overlay is being rebuilt.
6. **Constants**: `ANIM_IN_MS` 220, `ANIM_OUT_MS` 200, scale-in 0.8,
   scale-out 0.92 — generic names shared by the indicator and the overlay
   buttons (renamed from `INDICATOR_*` during the scope extension); tunable
   after tablet testing.
7. **Overlay buttons** (scope extension): the same ViewPropertyAnimator
   treatment. Appearance: `buildOverlay(animate = true)` sets alpha 0 /
   scale 0.8 before `addView` and animates to alpha = the configured overlay
   opacity (the view alpha IS the opacity mechanism here) and scale 1.0;
   the default pivot is the view center. `rebuildOverlay()` passes
   `animate = false` — settings/theme replacements stay instant.
   Dismissal: `ACTION_STOP` runs `dismissOverlayWithAnimation()` — fade-out
   + scale to 0.92, then `removeOverlay()` + `stopSelf()` in
   `withEndAction`; with no window attached the service stops immediately.
   Destroy/rebuild paths remove the window without animation.

## Risks / Trade-offs

- [Animation on a second overlay window on MIUI] → animations are
  view-property based; the worst case is an instant show/hide (current
  behavior).
- [Assumed timings and scales] → tunable after testing; the spec words them
  as approximate values.

## Migration Plan

None — visual behavior only.

## Open Questions

None blocking; animation parameters are flagged for validation during tablet
testing.