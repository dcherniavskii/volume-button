# Floating Volume Buttons

An Android app for tablets (Android 10+) that puts on-screen volume +/−
buttons with a live volume percentage over any app — a quick alternative to
hardware buttons and the system slider.

## What it does

- Floating overlay: volume +/− buttons and a live percentage; tap = one
  system step, hold = continuous adjust, drag = reposition (position is
  saved).
- Smart audio routing: media volume normally, call volume during an active
  call.
- Settings: master on/off switch, button size, shape, opacity and layout,
  value visibility, autostart after reboot.
- Light/dark themes follow the system; interface in Russian and English.

## Specification

The full behavior specification lives in [`openspec/`](openspec/) and is
managed with the OpenSpec workflow (spec-driven): baseline specs —
`openspec/specs/`, changes in progress — `openspec/changes/`. The former
technical assignment (`docs/TZ.md`) was removed — `openspec/` is the single
source of truth for behavior.

## Verified on

- Xiaomi Pad 5 (MIUI/HyperOS)
- Xiaomi Pad 6 (Android 15)

Build and installation instructions: see `AGENTS.md`.