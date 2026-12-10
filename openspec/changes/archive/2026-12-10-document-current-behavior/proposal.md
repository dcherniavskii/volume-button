# Proposal

## Why

The project has no formalized behavior specification: requirements live in a
prose technical assignment (`docs/TZ.md`, rev. 5), and actual behavior is
documented only in code comments and the README. OpenSpec is initialized in
the project, but `openspec/specs/` is empty. The currently implemented
behavior (v2.2.0, versionCode 28) needs to be captured as baseline
specifications — the source of truth for future changes and the basis for
regression checks.

## What Changes

- Baseline specifications are added for seven capabilities describing the
  current system behavior: overlay, volume control, audio-stream routing,
  settings screen, service lifecycle, theming/localization, and the platform
  contract (compatibility, permissions, performance/resource expectations).
- No behavior changes: this is a documentation-only change. Code, resources,
  and the manifest are untouched; the specs describe behavior already
  implemented and verified on devices (Xiaomi Pad 5 / Xiaomi Pad 6).
- `docs/TZ.md` is removed: its essential content is migrated into the specs
  (non-functional requirements and the permissions table → `platform-contract`,
  contrast target → `theming-localization`) and into AGENTS.md (product
  boundaries, code map, releases). After synchronization, `openspec/specs/`
  becomes the working source of truth for behavior.
- The README is trimmed to the general description; operational details
  (build/install, releases, code map) move to AGENTS.md, technical behavior
  details are covered by the specs.
- Documentation language switches to English; the `openspec/config.yaml`
  context is updated accordingly.

## Capabilities

### New Capabilities

- `volume-overlay`: floating overlay — composition (two «+/−» buttons and the
  volume percentage), interactions (tap, long press, drag), position and its
  persistence, appearance per settings (size, shape, opacity, layout,
  margins, value visibility).
- `volume-control`: volume adjustment semantics — runtime learning of the
  system step (net-zero probe), alignment to the step grid, percentage
  display (0–100%), live sync with the system (resync), internal counter
  fallback on firmware with decoupled readback (MIUI).
- `audio-routing`: automatic audio-stream routing — call
  (`STREAM_VOICE_CALL`) vs media (`STREAM_MUSIC`), call priority, VoIP
  hysteresis, automatic switching on context change.
- `overlay-settings`: settings screen — master switch "Enabled" and gating by
  the "Display over other apps" permission, runtime permission requests,
  customization controls, autostart ("Start after reboot"), "Battery &
  autostart" section, settings persistence, immediate application to the
  running overlay.
- `service-lifecycle`: foreground service lifecycle — specialUse
  notification, START_STICKY, autostart after reboot, self-healing on unlock
  and missing window, stop on permission revocation.
- `theming-localization`: adaptation to system settings — DayNight theme
  (automatic, no restart, dark button background and light icons in both
  themes), contrast/readability target (WCAG AA), RU/EN localization (all
  strings in strings.xml, no hardcoding).
- `platform-contract`: contract with the platform — supported Android
  versions and device classes, offline operation, declared permissions and
  their purposes, performance and resource expectations. Migrated from the
  former TZ non-functional requirements and permissions table.

### Modified Capabilities

None — `openspec/specs/` contains no specs yet; all capabilities are
introduced for the first time.

## Impact

- App code, APIs, dependencies, permissions — untouched.
- Affected: only `openspec/` artifacts (this change) plus repository
  documentation — README.md (trimmed to the general description), AGENTS.md
  (updated: documentation policy, code map, product boundaries, releases),
  docs/TZ.md (removed).
- Risks: none — documentation/specification change only.

## Out of Scope

Product decisions excluded by the customer (migrated from TZ rev. 5,
section 6): mute button; collapsing the overlay into an icon/handle; shadows
around buttons/text; equalizer, sound presets, third-party players; voice
control; widgets; volume-value animation on stream switch; a large level
indicator near the buttons; manual theme selection; Bluetooth device
integration; the system volume slider/panel option (removed in v1.4.0 — on
MIUI/HyperOS the panel cannot be kept open). None of these SHALL be
implemented without a new customer decision.