# theming-localization Specification

## Purpose

Adaptation of the app interface to system settings: dark and light themes
(DayNight, automatic, without restart) and the interface language — Russian
and English per the system locale.

## Requirements

### Requirement: Automatic DayNight theme

The overlay and the settings screen SHALL follow the system dark/light theme
automatically (DayNight), without an app restart. On system theme change,
the active overlay SHALL be rebuilt in the new theme. Manual theme selection
is not provided — following the system is the only behavior.

#### Scenario: System theme change

- **WHEN** the user switches the system theme to dark or light
- **THEN** the app interface updates automatically, without a restart

#### Scenario: Theme change with the overlay active

- **WHEN** the system theme changes while the overlay is active
- **THEN** the overlay is rebuilt in the new theme with the position
  preserved

### Requirement: Overlay colors in both themes

In both themes, the overlay buttons SHALL have a dark background with light
icons and text (in the dark theme the background is darker). The value text
between the buttons is displayed without a background.

#### Scenario: Light theme

- **WHEN** the light theme is active
- **THEN** the buttons have a dark background, and the icons and text are
  light

#### Scenario: Dark theme

- **WHEN** the dark theme is active
- **THEN** the buttons have an even darker background, and the icons and text
  are light

### Requirement: Readability and contrast

The interface SHALL keep text readable in all conditions: the overlay value
text uses a halo shadow instead of a background, so it stays legible over
arbitrary app screens, and the UI colors target the WCAG AA contrast level.

#### Scenario: Overlay over a bright screen

- **WHEN** the overlay is displayed over a bright or visually complex app
  screen
- **THEN** the value text remains readable — the halo shadow provides the
  contrast

#### Scenario: Theme contrast

- **WHEN** either the light or the dark theme is active
- **THEN** the text and icons meet the WCAG AA contrast target against their
  backgrounds

### Requirement: RU/EN localization

All user-facing strings SHALL be taken from strings.xml without hardcoding in
code; the app SHALL be available in Russian and English per the device
system locale.

#### Scenario: Russian locale

- **WHEN** the device system language is Russian
- **THEN** the entire app interface is displayed in Russian

#### Scenario: English locale

- **WHEN** the device system language is English
- **THEN** the entire app interface is displayed in English