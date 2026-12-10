# volume-control Specification

## Purpose

Volume adjustment semantics: learning the device's system step, aligning the
value to the step grid, percentage display (0–100%), live sync with the
system state, and an internal counter fallback on firmware with decoupled
volume readback.

## Requirements

### Requirement: System step is learned at runtime

The volume step magnitude SHALL be taken from the device: it is learned at
runtime by probe adjustment via the same system API that hardware buttons
use; there are no pre-set (hardcoded) values. The probe is "net-zero": raise
followed by lower — the volume returns to its original value.

#### Scenario: Step learning

- **WHEN** adjustment is performed for the first time on a stream with an
  unknown step
- **THEN** the step is determined by probing (raise — record the delta —
  lower), and the final volume equals the previous one

#### Scenario: Target stream change

- **WHEN** the target adjustment stream changes (media ↔ call)
- **THEN** the step is learned anew for the new stream

### Requirement: Alignment to the step grid

If the volume sits exactly on a step grid division, the adjustment SHALL be
performed with the same system call as the hardware buttons. If the value is
"between divisions" (e.g. set by the system slider), a press SHALL align it
to the nearest step-multiple value in the press direction — the result is
always a multiple of the step.

#### Scenario: Value on a grid division

- **WHEN** the current volume is a multiple of the system step
- **THEN** the press uses the system volume adjustment API (the same call
  hardware buttons use)

#### Scenario: Value between divisions, «+» pressed

- **WHEN** the volume is 19 with step 10 and «+» is pressed
- **THEN** the volume becomes 30 (not 29)

#### Scenario: Value between divisions, «−» pressed

- **WHEN** the volume is 19 with step 10 and «−» is pressed
- **THEN** the volume becomes 10

### Requirement: Volume boundaries

The adjustment SHALL be bounded by the stream limits: the value does not go
below the minimum and does not rise above the maximum.

#### Scenario: Maximum reached

- **WHEN** the volume is at maximum and a «+» adjustment is performed
- **THEN** the volume remains at maximum

#### Scenario: Minimum reached

- **WHEN** the volume is at minimum and a «−» adjustment is performed
- **THEN** the volume remains at minimum

### Requirement: Volume percentage display

The value SHALL be displayed as a percentage 0–100% — round(index / max ×
100) for the current stream: one scale for every device and every stream
(media and call).

#### Scenario: Percentage by index

- **WHEN** the current volume index is half of the stream maximum
- **THEN** 50% is displayed

#### Scenario: Recalculation on stream change

- **WHEN** the target stream changes (media ↔ call)
- **THEN** the percentage is recalculated relative to the new stream's
  maximum

### Requirement: Live sync with the system

The system SHALL track volume changes made outside the app (hardware buttons,
system slider, other applications) with a light timer with a 500 ms period
(one system query per tick); the displayed value is updated on an actual
volume change or stream change.

#### Scenario: External volume change

- **WHEN** the volume is changed outside the app (hardware button, slider,
  another application)
- **THEN** the value on the overlay is updated within one sync cycle (no
  later than 500 ms)

#### Scenario: Value unchanged

- **WHEN** neither the volume nor the target stream has changed
- **THEN** the displayed value is not redrawn

### Requirement: Fallback counter on decoupled readback

On firmware where the volume readback is decoupled from the real state (the
probe and external sync see delta 0), the displayed value SHALL be kept by
an internal counter: ± one system step per press, while the real volume is
changed by the system call.

#### Scenario: Readback does not reflect the change

- **WHEN** after a press the system volume readback does not move (decoupled
  readback, MIUI/HyperOS)
- **THEN** the displayed value shifts by one system step in the press
  direction

#### Scenario: Normal firmware

- **WHEN** the system readback reflects the volume change after a press
- **THEN** the displayed value follows the system readback