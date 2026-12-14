# Spec Delta

## ADDED Requirements

### Requirement: Swipe on the large indicator adjusts the volume

While the large digits are shown, swiping over them SHALL change the volume
continuously: the volume follows the finger with the default system step —
one step per a fixed swipe distance (about 16 dp along the gesture axis).
Every step SHALL use the same adjustment semantics as the buttons (learned
system step, grid alignment, boundaries, fallback counter) and restart the
hide delay.

#### Scenario: Volume follows the finger

- **WHEN** the digits are shown and the user drags along the gesture axis
- **THEN** the volume changes by one system step per the fixed swipe
  distance, tracking the finger's movement

#### Scenario: Short flick is one step

- **WHEN** the user flicks over the digits without crossing the full fixed
  distance
- **THEN** the volume changes by exactly one system step in the flick
  direction

#### Scenario: Digits stay visible while swiping

- **WHEN** the user swipes over the digits
- **THEN** the hide delay restarts on every step — the digits remain visible
  during the swipe and for the usual delay after the last step

#### Scenario: Swipe at a boundary

- **WHEN** the user keeps swiping in a direction while the volume is at its
  minimum or maximum
- **THEN** the volume stops changing at the boundary while the digits stay
  visible

### Requirement: Swipe axis and direction follow the button layout

The swipe axis SHALL follow the button layout: vertical layout — swipe up /
down; horizontal layout — swipe left / right. Swiping toward the «+» button
(up in the vertical layout, right in the horizontal layout) SHALL raise the
volume; the opposite direction SHALL lower it.

#### Scenario: Swipe up in the vertical layout

- **WHEN** the digits are shown, the buttons use the vertical layout, and the
  user swipes up over the digits
- **THEN** the volume rises

#### Scenario: Swipe down in the vertical layout

- **WHEN** the digits are shown, the buttons use the vertical layout, and the
  user swipes down over the digits
- **THEN** the volume falls

#### Scenario: Swipe right in the horizontal layout

- **WHEN** the digits are shown, the buttons use the horizontal layout, and
  the user swipes right over the digits
- **THEN** the volume rises

#### Scenario: Swipe left in the horizontal layout

- **WHEN** the digits are shown, the buttons use the horizontal layout, and
  the user swipes left over the digits
- **THEN** the volume falls

### Requirement: Indicator touches are confined to the digits window

While the digits are shown, touches SHALL be received by the indicator only
within the indicator's own window area; touches outside it SHALL pass
through as before, and the overlay buttons SHALL keep working independently.

#### Scenario: Touches land on the digits

- **WHEN** the user touches the area of the shown digits
- **THEN** the swipe gesture is handled by the indicator — the touch does not
  reach the app below or the overlay buttons

#### Scenario: Touches outside pass through

- **WHEN** the user touches anywhere outside the indicator window while the
  digits are shown
- **THEN** the touch is delivered as usual (app below or overlay buttons)
