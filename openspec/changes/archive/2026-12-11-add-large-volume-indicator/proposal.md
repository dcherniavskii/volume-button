# Proposal

## Why

When the volume is adjusted through the app buttons, there is no immediate
large visual feedback near the buttons — the small percentage label between
the buttons is easy to miss on a tablet. A large transient percentage
readout beside the buttons, visible for a few seconds, gives quick
at-a-glance confirmation of the current level, similar to the system volume
panel. An option to disable it is needed for users who do not want the extra
element.

## What Changes

- Large volume indicator is added: when the volume changes through the app
  buttons (tap or long press), large digits showing the current volume
  percentage appear next to the buttons and disappear a few seconds after the
  last change.
- The indicator position adapts to the overlay's screen position: vertical
  layout — buttons on the left screen half → digits on the right, right half
  → digits on the left; horizontal layout — buttons in the top screen half →
  digits below, bottom half → digits above.
- The indicator opacity matches the buttons (the overlay opacity setting
  applies to it).
- A new setting enables/disables the large indicator (default: disabled);
  strings added in EN and RU.
- Volume changes not made through the app (hardware keys, system slider,
  resync) do not trigger the indicator.
- No breaking changes.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `volume-overlay`: new requirements for the large volume indicator —
  trigger on app-initiated changes only, transient display with auto-hide,
  opacity equal to the buttons, placement relative to the buttons based on
  which screen half they occupy.
- `overlay-settings`: new requirement for the large indicator on/off
  setting (default enabled, persisted, control state reflects the saved
  value).

## Impact

- `OverlayService.kt` — transient indicator window logic (show, placement,
  opacity, timer); `Prefs.kt` — new setting; `SettingsActivity.kt` — new
  switch; `strings.xml` (EN + RU) — new strings.
- `applicationId` renamed `com.dcherniavskii.floatingvolumebuttons` →
  `com.dch.floatingvolumebuttons` (requested packaging change; on the device
  it is a separate install — the previous one remains until removed).
- Version bump on commit: minor — 2.3.0 (versionCode 29).
- Process: test-first — debug build → install on tablet → user verification
  → only then release build, commit, and change archive.
- No new permissions, no new dependencies.