# Spec Delta

## ADDED Requirements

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