# overlay-settings Specification

## Purpose

The app settings screen: the overlay master switch and its availability via
the "Display over other apps" permission, runtime permission requests,
customization controls, autostart ("Start after reboot"), the "Battery &
autostart" section, settings persistence, and immediate application to the
running overlay.

## Requirements

### Requirement: Master switch "Enabled"

The settings screen SHALL contain the "Enabled" master switch (default off)
that turns the overlay on and off: enabling starts the service, disabling
stops the service and removes the overlay.

#### Scenario: Enabling

- **WHEN** the user turns on the master switch with the "Display over other
  apps" permission granted
- **THEN** the service starts and the overlay appears on screen

#### Scenario: Disabling

- **WHEN** the user turns off the master switch
- **THEN** the service stops and the overlay disappears

#### Scenario: Default state

- **WHEN** the app is launched for the first time
- **THEN** the master switch is off

### Requirement: Enabling only with the permission granted

Enabling the master switch SHALL be impossible without the "Display over
other apps" permission: on an attempt to enable, the switch reverts and a
hint is shown. When the permission is not granted, the screen shows a banner
with a button to the system permission settings; when granted, the banner is
hidden.

#### Scenario: Enabling without the permission

- **WHEN** the user turns on the switch without the "Display over other
  apps" permission
- **THEN** the switch reverts to "off" and a hint about the need to grant the
  permission is shown

#### Scenario: Banner with the permission missing

- **WHEN** the "Display over other apps" permission is not granted
- **THEN** the settings screen shows a banner with a button to the system
  overlay-permission settings

#### Scenario: Banner with the permission granted

- **WHEN** the "Display over other apps" permission is granted
- **THEN** the banner on the settings screen is hidden

### Requirement: One-time runtime permission request

On app launch, the system SHALL one-time request the dangerous runtime
permissions that are not granted: notifications (POST_NOTIFICATIONS, Android
13+) and phone state (READ_PHONE_STATE — cellular call detection).

#### Scenario: First launch without permissions

- **WHEN** the app launches and the required permissions are not granted
- **THEN** the system permission request for POST_NOTIFICATIONS (Android
  13+) and READ_PHONE_STATE is shown

#### Scenario: Permissions already granted

- **WHEN** the required permissions are already granted
- **THEN** no permission request is shown

### Requirement: Customization controls

The settings screen SHALL contain controls: button size (S/M/L), overlay
opacity (presets 20/40/60/80/100%), button shape (rounded/round), button
layout (horizontal/vertical), and volume value visibility (on/off). The
control states SHALL reflect the saved settings.

#### Scenario: States on screen open

- **WHEN** the settings screen is opened
- **THEN** all controls display the saved setting values

#### Scenario: Size change

- **WHEN** the user selects size S
- **THEN** the setting is saved and applied to the overlay

### Requirement: Immediate application of settings

Settings changes SHALL be applied to the running overlay immediately
(rebuild with the position preserved). With the master switch off, a
settings change SHALL not cause the overlay to start.

#### Scenario: Change with the overlay running

- **WHEN** a setting is changed while the overlay is active
- **THEN** the overlay is immediately rebuilt with the new setting, position
  preserved

#### Scenario: Change with the overlay disabled

- **WHEN** a setting is changed with the master switch off
- **THEN** the overlay does not start

### Requirement: "Start after reboot" switch

The settings screen SHALL contain the "Start after reboot" switch (default
off), editable only when the master switch is on; the saved autostart value
SHALL be preserved when the master switch is turned off and restored when it
is turned back on.

#### Scenario: Master switch on

- **WHEN** the "Enabled" master switch is on
- **THEN** the "Start after reboot" switch is available for editing

#### Scenario: Master switch off

- **WHEN** the master switch is off
- **THEN** the "Start after reboot" switch is disabled and shown as off, but
  the saved value is not reset

#### Scenario: Restoring the saved value

- **WHEN** the master switch is turned on again
- **THEN** the "Start after reboot" switch displays the previously saved
  value

### Requirement: "Battery & autostart" section

The settings screen SHALL contain the "Battery & autostart" section with a
button requesting the battery-optimization exemption for the app (for
MIUI/HyperOS, which aggressively kill background processes) and a button to
the system app settings.

#### Scenario: Battery optimization exemption request

- **WHEN** the user presses the "Disable battery optimization" button
- **THEN** the system request dialog is shown; if unavailable — an error hint

#### Scenario: System app settings

- **WHEN** the user presses the "Open app settings" button
- **THEN** the system app settings open together with a hint about
  MIUI/HyperOS autostart

### Requirement: Settings persistence

All settings (including the overlay position) SHALL be preserved between app
and device restarts.

#### Scenario: App restart

- **WHEN** the app is restarted
- **THEN** all settings and the overlay position are restored

### Requirement: Overlay autostart on app return

On returning to the app (resume or focus return), the system SHALL start the
overlay if the master switch is on, the "Display over other apps" permission
is granted, and the service is not running.

#### Scenario: Return with a dead service

- **WHEN** the user returns to the app, the master switch is on, the
  permission is granted, but the service is not running (e.g. the process was
  killed by the firmware)
- **THEN** the overlay starts automatically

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