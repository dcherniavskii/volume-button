# service-lifecycle Specification

## Purpose

The lifecycle of the foreground service that maintains the overlay:
persistent specialUse notification, resilience to system restrictions
(process kill, freeze while locked), autostart after device reboot, and
overlay self-healing.

## Requirements

### Requirement: Foreground service with a persistent notification

The overlay service SHALL run as a specialUse-type foreground service with a
persistent notification (low importance, ongoing). The foreground state
SHALL be re-asserted on every service start — even when the service is
already running (Android 12+ requirement: 5 seconds are allotted for each
start).

#### Scenario: Service start

- **WHEN** the overlay service is started
- **THEN** it enters the foreground state and shows the persistent
  notification about the volume controls being active

#### Scenario: Re-start of a running service

- **WHEN** a start command is delivered to the service while it is already
  running
- **THEN** the foreground state is re-asserted, and no second overlay is
  created

### Requirement: System restart and window self-healing

The service SHALL carry the START_STICKY flag: after the process is killed,
the system restarts the service. On a service start without an overlay
window, the window SHALL be rebuilt — self-healing after the firmware
(MIUI/HyperOS) freezes or kills the process while the device is locked.

#### Scenario: Process killed by the system

- **WHEN** the system kills the app process with the overlay enabled
- **THEN** the service is restarted by the system, and the overlay is
  restored

#### Scenario: Start without an overlay window

- **WHEN** the service is started but the overlay window is missing (not
  attached to the window manager)
- **THEN** the overlay window is rebuilt

### Requirement: Autostart after device reboot

After a device reboot (BOOT_COMPLETED), the overlay SHALL be restored only
if the "Enabled" master switch is on and the autostart setting is enabled;
the position and settings are restored.

#### Scenario: Autostart enabled

- **WHEN** the device reboots with the master switch on and autostart
  enabled
- **THEN** the overlay appears automatically at the saved position

#### Scenario: Autostart disabled

- **WHEN** the device reboots and the autostart setting is disabled
- **THEN** the overlay does not appear after the reboot

#### Scenario: Master switch off

- **WHEN** the device reboots with the master switch off
- **THEN** the overlay does not appear, even if autostart is saved as
  enabled

### Requirement: Self-healing on unlock and screen on

On unlock (USER_PRESENT) and screen-on (SCREEN_ON) events, the system
SHALL idempotently re-run the service start when the master switch is on:
the firmware may have frozen or killed the overlay process while the device
was locked.

#### Scenario: Device unlock

- **WHEN** the screen is unlocked with the master switch on
- **THEN** the service is re-started; if the window is missing, the overlay
  is rebuilt

#### Scenario: Master switch off

- **WHEN** the screen is unlocked or turned on with the master switch off
- **THEN** the service does not start

### Requirement: Stop on permission revocation

If the "Display over other apps" permission is revoked, the service SHALL
stop: the overlay cannot be shown without this permission.

#### Scenario: Permission revoked

- **WHEN** the service builds the overlay while the "Display over other
  apps" permission is not granted (revoked)
- **THEN** the service stops itself, and the overlay is not shown