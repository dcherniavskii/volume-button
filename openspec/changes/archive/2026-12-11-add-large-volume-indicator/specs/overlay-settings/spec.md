# Spec Delta

## ADDED Requirements

### Requirement: Large indicator on/off setting

The settings screen SHALL contain a switch that enables and disables the
large volume indicator (default — disabled). The saved value SHALL persist
between restarts, and the control state SHALL reflect the saved setting.
When the setting is disabled, app-initiated volume changes SHALL NOT show
the large digits.

#### Scenario: Switch reflects the saved setting

- **WHEN** the settings screen is opened
- **THEN** the large indicator switch shows the saved setting (disabled by
  default on first launch)

#### Scenario: Disabled indicator

- **WHEN** the setting is disabled and the user changes the volume through
  the app buttons
- **THEN** the large digits do not appear

#### Scenario: Persistence

- **WHEN** the app or the device restarts
- **THEN** the saved setting is restored