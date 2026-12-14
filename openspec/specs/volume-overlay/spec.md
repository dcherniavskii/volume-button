# volume-overlay Specification

## Purpose

The floating on-screen overlay with volume «+»/«−» buttons and a live volume
percentage between them: element composition, user interaction (tap, long
press, drag), overlay position, and appearance per settings.

## Requirements

### Requirement: Overlay composition

The overlay SHALL be displayed over other applications and contain two
buttons, "Volume +" and "Volume −", with the volume percentage between them.
The overlay is always expanded: collapsing into an icon/handle is not part of
the product. On secure screens the overlay is unavailable (platform
limitation).

#### Scenario: Overlay shown

- **WHEN** the master switch "Enabled" is on and the "Display over other
  apps" permission is granted
- **THEN** two buttons with the volume percentage between them are shown on
  screen

#### Scenario: Secure screen

- **WHEN** the user is on a secure screen
- **THEN** the overlay is not shown (Android platform limitation)

### Requirement: Tap on a button — one step

A tap on a button SHALL change the volume by one system step; the change is
performed on button release, so dragging the button does not cause accidental
volume steps.

#### Scenario: Tap «+»

- **WHEN** the user presses and releases the «+» button for less than the
  long-press threshold, without moving
- **THEN** the volume increases by one system step

#### Scenario: Tap «−»

- **WHEN** the user presses and releases the «−» button for less than the
  long-press threshold, without moving
- **THEN** the volume decreases by one system step

#### Scenario: Movement cancels the tap

- **WHEN** the finger moves beyond the drag threshold (8 dp)
- **THEN** no volume change happens — only the overlay is moved

### Requirement: Long press — continuous adjustment

Holding a button SHALL start continuous volume adjustment: after 400 ms of
holding — a change every 100 ms, until the button is released; at the
minimum/maximum the value stops changing.

#### Scenario: Hold «−»

- **WHEN** the «−» button is held for more than 400 ms
- **THEN** the volume decreases by one step every 100 ms

#### Scenario: Boundary reached while holding

- **WHEN** during a hold the volume reaches the minimum or maximum
- **THEN** the displayed value stops changing; the adjustment continues until
  the button is released

#### Scenario: Short press

- **WHEN** the button is released before 400 ms
- **THEN** continuous adjustment does not start — a single step (tap) is
  performed

### Requirement: Moving the overlay

The overlay SHALL be movable by dragging any button or the value text
(threshold 8 dp); the position is clamped to the screen bounds and persisted
between restarts; without a saved position the overlay is placed at the
center of the screen.

#### Scenario: Drag by button

- **WHEN** the user drags a button beyond the 8 dp threshold
- **THEN** the overlay follows the finger within the screen bounds

#### Scenario: Drag by value

- **WHEN** the user drags the volume value text
- **THEN** the overlay is moved — the value text is also a drag handle

#### Scenario: Movement below the threshold

- **WHEN** the finger movement does not exceed 8 dp
- **THEN** dragging does not start — the gesture is treated as a tap or long
  press

#### Scenario: Screen bounds

- **WHEN** dragging reaches the edge of the screen
- **THEN** the position is clamped so the overlay remains fully visible

#### Scenario: Position persistence

- **WHEN** the overlay has been moved and is then rebuilt (settings or theme
  change, service restart)
- **THEN** the overlay appears at the saved position

#### Scenario: Default position

- **WHEN** the overlay position has not been saved yet
- **THEN** the overlay is placed at the center of the screen

### Requirement: Button size

The overlay SHALL apply the button size preset from settings: S 40 dp /
M 52 dp / L 64 dp (default M). Icons scale with the button (fit-center with
proportional padding of 18% of the button size), and the value font scales
synchronously (S/M/L → 11/14/18 sp).

#### Scenario: Size change

- **WHEN** size L is selected in settings
- **THEN** the overlay buttons have size 64 dp, and the icons and value font
  are scaled accordingly

#### Scenario: Default size

- **WHEN** the button size has not been configured
- **THEN** the medium preset M (52 dp) is used

### Requirement: Button shape

The overlay SHALL apply the button shape from settings: "round" (radius equal
to half the button size) or "rounded" (HyperOS-style squircle, radius 25% of
the button size; default). Each button has its own ripple effect instance:
the press animation does not "bleed" into the neighboring button.

#### Scenario: Round buttons

- **WHEN** the "round" shape is selected in settings
- **THEN** each button's background is an oval with radius equal to half the
  button size

#### Scenario: Rounded buttons

- **WHEN** the "rounded" shape is selected in settings
- **THEN** each button's background is a rounded square with radius 25% of
  the size

#### Scenario: Independent ripple

- **WHEN** the user presses one button
- **THEN** the ripple animation is shown only on the pressed button

### Requirement: Overlay opacity

The overlay SHALL apply the opacity from settings: presets 20 / 40 / 60 / 80 /
100% (default 100%).

#### Scenario: Opacity 40%

- **WHEN** opacity 40% is selected in settings
- **THEN** the overlay is rendered with opacity 0.4

#### Scenario: Default opacity

- **WHEN** the opacity has not been configured
- **THEN** the overlay is rendered fully opaque (100%)

### Requirement: Button layout and margins

The overlay SHALL apply the button layout from settings: horizontal
("− value +") or vertical («+» on top, value in the middle, «−» at the
bottom; default vertical). Margins: 2 dp between the value and the buttons
when the value is shown; 16 dp between the buttons when the value is hidden.

#### Scenario: Horizontal layout

- **WHEN** the horizontal layout is selected in settings
- **THEN** the elements are arranged in a row: «−», value, «+»

#### Scenario: Vertical layout

- **WHEN** the vertical layout is selected in settings or has not been
  changed
- **THEN** «+» on top, value in the middle, «−» at the bottom

#### Scenario: Margins with the value shown

- **WHEN** the volume value is shown
- **THEN** the distance between the value and each button is 2 dp

#### Scenario: Margins with the value hidden

- **WHEN** the volume value is hidden
- **THEN** the distance between the buttons is 16 dp (the buttons do not
  stick together)

### Requirement: Volume value visibility

The overlay SHALL show or hide the value text between the buttons per the
"Volume value" setting (default — shown).

#### Scenario: Value shown

- **WHEN** the volume value display is enabled or the setting has not been
  changed
- **THEN** the volume percentage is displayed between the buttons

#### Scenario: Value hidden

- **WHEN** the volume value display is disabled
- **THEN** the text between the buttons is not shown, and the buttons are
  arranged with the 16 dp margin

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

### Requirement: Large indicator show/hide animation

The large digits SHALL animate in when shown — a fade-in combined with a
subtle scale-up and a gentle overshoot (iOS-style). After the hide delay
they SHALL animate out — a fade-out with a slight scale-down — before the
window is removed. The animation SHALL scale around the digits' center so
their position never shifts. A new volume change during the hide animation
SHALL smoothly restore the digits to full visibility.

#### Scenario: Show animation

- **WHEN** the indicator appears after an app-initiated volume change
- **THEN** the digits fade in while scaling up slightly with a gentle bounce

#### Scenario: Hide animation

- **WHEN** the hide delay (about 2 s) expires after the last app-initiated
  change
- **THEN** the digits fade out with a slight scale-down, then disappear

#### Scenario: Volume change during the hide animation

- **WHEN** the volume changes again while the digits are fading out
- **THEN** the fade-out is cancelled and the digits smoothly return to full
  visibility

#### Scenario: Animation does not shift the digits

- **WHEN** the show or hide animation plays
- **THEN** the digits scale around their center and stay in the same position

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

### Requirement: Overlay buttons appearance animation

When the overlay appears — service start, self-healing window rebuild,
autostart after reboot, or autostart on app return — its buttons SHALL
animate in with the same iOS-style motion as the large digits: fade-in plus
scale-up with a gentle overshoot, scaling around the overlay center. The
fade-in SHALL end at the configured overlay opacity. Overlay rebuilds caused
by settings or theme changes SHALL stay instant (no animation on
replacement).

#### Scenario: Overlay appears with animation

- **WHEN** the overlay is shown after the service starts (master switch
  enabled, boot autostart, self-heal, or autostart on app return)
- **THEN** the buttons fade in while scaling up slightly with a gentle
  bounce, ending at the configured overlay opacity

#### Scenario: Rebuild stays instant

- **WHEN** a setting or the system theme changes and the overlay is rebuilt
- **THEN** the overlay is replaced instantly, without the appearance
  animation

### Requirement: Overlay buttons dismissal animation

When the overlay is dismissed through the master switch, the buttons SHALL
animate out with the same iOS-style motion as the large digits — fade-out
plus slight scale-down — and the service SHALL stop after the animation
finishes.

#### Scenario: Master switch off

- **WHEN** the user turns the master switch off
- **THEN** the buttons fade out with a slight scale-down, then the overlay
  disappears and the service stops
