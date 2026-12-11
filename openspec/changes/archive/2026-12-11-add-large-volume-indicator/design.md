# Design

## Context

The overlay is a WRAP_CONTENT `WindowManager` window (`TYPE_APPLICATION_OVERLAY`)
anchored at absolute top-left coordinates; the small percentage label lives
inside the overlay layout. The new large indicator must appear next to the
buttons without moving them. Motivation — see proposal.md (Why).

## Goals / Non-Goals

**Goals:**

- Transient large percentage digits next to the overlay, triggered only by
  app-initiated volume changes (tap, long press).
- Side-aware placement (vertical: left→digits right, right→digits left;
  horizontal: top→digits below, bottom→digits above).
- Opacity equal to the buttons; settings toggle.

**Non-Goals:**

- No indicator for external volume changes (hardware keys, slider, resync).
- No changes to the existing small label, drag, or step behavior.
- No new permissions or dependencies.

## Decisions

1. **Separate overlay window for the digits** — a second, non-focusable and
   non-touchable `WindowManager` view, added on first show and removed on
   hide. Rationale: the main window is WRAP_CONTENT; adding the digits inside
   it would change window bounds and shift/clip the buttons, and anchoring to
   the correct side in both orientations would complicate the layout.
   Alternative considered: embed in the main layout (rejected — reflow and
   anchoring complexity). The digits window itself has a **fixed size**
   (width of the widest readout `100%`, text centered, small shadow buffer):
   a wrap-content digits window shifted with the text width and made the
   digits jump while the volume changed (tablet testing round 1).

2. **Trigger inside `adjustVolume()`** — the button path (tap + each
   long-press repeat tick), not `updateVolumeText()`, which is also called by
   resync and stream changes and would wrongly trigger on external changes.

3. **Hide timer** — single-shot runnable ~2000 ms after the last
   app-initiated change; each new change refreshes the text and resets the
   timer. During a long press the digits update on every 100 ms repeat tick.

4. **Placement math** — compare the overlay center (`lp.x + width/2`,
   `lp.y + height/2`) with the screen center. Vertical layout: left half →
   digits to the right of the overlay (x = overlay right edge + margin),
   right half → to the left (x = overlay left edge − digit width − margin);
   y centered against the overlay. Horizontal layout: top half → below (y =
   overlay bottom + margin), bottom half → above; x centered against the
   overlay. Margin ~16 dp; digits clamped to screen bounds; placement
   recomputed on every show, so dragging to the opposite half flips the side.
   While the overlay is dragged with the digits shown, the position is
   recomputed on every move event (shared placement helper) so the digits
   follow the buttons (testing round 2).

5. **Opacity** — digits window alpha = the same `prefs.opacity / 100` as the
   main overlay, i.e. identical to the buttons.

6. **Style** — bold, `on_overlay` (light) color, halo shadow like the value
   text. Digit size follows the button size preset (S 36 sp / M 48 sp /
   L 60 sp — testing round 1: the size must depend on the button preset).
   Margin ~16 dp and duration ~2 s remain adjustable assumptions.

7. **Setting** — new `Prefs.showLargeIndicator` (default `false` — testing
   round 1: off by default) plus a
   MaterialSwitch on the settings screen near "Volume value"; EN + RU
   strings. The switch follows the existing save-then-apply pattern; no
   overlay rebuild is required for the toggle (the indicator is transient and
   checks the setting at show time).

8. **Rebuild / theme change** — `rebuildOverlay()` removes any visible
   digits window; the indicator reappears on the next volume change, styled
   from current resources.

## Risks / Trade-offs

- [Second overlay window on MIUI/HyperOS] → the indicator is transient; the
  worst case is that it disappears early. Main-overlay self-healing is
  unchanged.
- [Digits near screen edges could leave the screen] → placement clamps to
  screen bounds.
- [Assumed values: ~2 s duration, ~16 dp margin] → tunable after device
  testing; the spec words the duration as "about 2 s". Round 1 feedback
  already adjusted the digit size (preset-scaled) and the default (off).

## Migration Plan

None — the new setting defaults to enabled; no data migration.

## Open Questions

None blocking. The tunable values (duration, size, margin, default state)
are flagged for validation during tablet testing.