# Spec Delta

## ADDED Requirements

### Requirement: Large volume indicator on app-initiated changes

When the volume changes through the app buttons (tap or long press), the
system SHALL show large digits with the current volume percentage next to the
buttons — large, bold, light-colored digits with a halo shadow for
legibility. The digits SHALL disappear a few seconds (about 2 s) after the
last app-initiated change. Volume changes not made through the app (hardware
keys, system slider, resync) SHALL NOT trigger the indicator.

#### Scenario: Tap shows the indicator

- **WHEN** the user taps a volume button
- **THEN** large digits with the current volume percentage appear next to the
  buttons

#### Scenario: Long press keeps the indicator updated

- **WHEN** the user holds a button and the volume changes continuously
- **THEN** the large digits update with each step and stay visible a few
  seconds after the button is released

#### Scenario: Auto-hide

- **WHEN** no app-initiated volume change has occurred for a few seconds
- **THEN** the large digits disappear

#### Scenario: External changes do not trigger the indicator

- **WHEN** the volume changes outside the app (hardware keys, system slider,
  resync update)
- **THEN** the large digits do not appear

### Requirement: Large indicator opacity

The large digits SHALL render with the same opacity as the buttons: the
overlay opacity setting applies to them exactly as it does to the buttons.

#### Scenario: Reduced overlay opacity

- **WHEN** the overlay opacity is set below 100%
- **THEN** the large digits appear with the same transparency as the buttons

### Requirement: Large indicator size

The large digits SHALL scale with the button size preset: S / M / L button
sizes produce S / M / L digit sizes (36 / 48 / 60 sp), so the indicator
grows and shrinks together with the buttons.

#### Scenario: Size follows the button preset

- **WHEN** the user changes the button size preset and the indicator is
  shown again
- **THEN** the digits use the matching size (S 36 sp / M 48 sp / L 60 sp)

### Requirement: Large indicator placement

The large digits SHALL be placed relative to the buttons according to the
overlay's screen position. Vertical button layout: buttons on the left half
of the screen → digits on the right of the buttons; buttons on the right
half → digits on the left. Horizontal layout: buttons in the top half of the
screen → digits below the buttons; buttons in the bottom half → digits above.
The digits SHALL stay within the screen bounds.

#### Scenario: Vertical layout, left side

- **WHEN** the buttons use the vertical layout and sit on the left half of
  the screen
- **THEN** the large digits appear to the right of the buttons

#### Scenario: Vertical layout, right side

- **WHEN** the buttons use the vertical layout and sit on the right half of
  the screen
- **THEN** the large digits appear to the left of the buttons

#### Scenario: Horizontal layout, top side

- **WHEN** the buttons use the horizontal layout and sit in the top half of
  the screen
- **THEN** the large digits appear below the buttons

#### Scenario: Horizontal layout, bottom side

- **WHEN** the buttons use the horizontal layout and sit in the bottom half
  of the screen
- **THEN** the large digits appear above the buttons

#### Scenario: Placement follows the dragged position

- **WHEN** the user drags the overlay to the opposite screen half and then
  changes the volume
- **THEN** the digits appear on the other side accordingly

### Requirement: Digits follow the overlay while dragging

While the overlay is dragged with the digits shown, the digits SHALL move
together with the buttons and keep their side relative to the overlay;
dragging to another screen half flips the side.

#### Scenario: Digits move with the dragged overlay

- **WHEN** the overlay is dragged while the large digits are shown
- **THEN** the digits move together with the buttons and stay on their side
  relative to the overlay

### Requirement: Stable indicator position during changes

While the volume changes, the large digits SHALL keep a fixed position: the
indicator window has a fixed size (sized for the widest readout, "100%",
with the text centered inside), so a changing text width never shifts the
indicator.

#### Scenario: No jumping during long press

- **WHEN** the volume changes continuously during a long press
- **THEN** the digits stay in the same place while their value updates