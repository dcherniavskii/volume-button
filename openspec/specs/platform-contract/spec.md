# platform-contract Specification

## Purpose

The app contract with its platform and environment: supported Android
versions and device classes, offline operation, the declared permissions and
their purposes, and the runtime performance and resource expectations.

## Requirements

### Requirement: Supported Android versions

The app SHALL run on Android 10 (API 29) and above as the minimum supported
version, built against target/compile SDK 34.

#### Scenario: Minimum supported OS

- **WHEN** the app is installed on a device running Android 10 (API 29) or
  newer
- **THEN** all features work as specified

#### Scenario: Installation on an older OS

- **WHEN** installation is attempted on a device running Android 9 (API 28)
  or older
- **THEN** the platform blocks the installation (minSdk 29)

### Requirement: Tablet form factor and orientations

The app SHALL support tablet screens (7–13 inches) in both landscape and
portrait orientations.

#### Scenario: Orientation change

- **WHEN** the device orientation changes between landscape and portrait
- **THEN** the overlay and the settings screen remain usable and correctly
  laid out

### Requirement: Offline operation

The app SHALL work fully without internet access; no feature depends on
network connectivity.

#### Scenario: Airplane mode

- **WHEN** the device has no internet connection (airplane mode)
- **THEN** all app features work without degradation

### Requirement: Declared permissions

The app SHALL declare only the permissions it needs, each with a specific
purpose: SYSTEM_ALERT_WINDOW (overlay), MODIFY_AUDIO_SETTINGS (volume),
READ_PHONE_STATE (call detection), RECEIVE_BOOT_COMPLETED (autostart),
POST_NOTIFICATIONS (service notification, API 33+), FOREGROUND_SERVICE +
FOREGROUND_SERVICE_SPECIAL_USE (persistent overlay service),
REQUEST_IGNORE_BATTERY_OPTIMIZATIONS (survive MIUI/HyperOS kills).

#### Scenario: Permission set

- **WHEN** the app manifest is inspected
- **THEN** it declares exactly the permissions listed above and no others

#### Scenario: Battery optimization exemption request

- **WHEN** the user requests the battery optimization exemption from the
  settings screen
- **THEN** the system dialog appears (REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
  is used only for this request)

### Requirement: Interaction performance

Button interaction SHALL feel immediate: tap response under 50 ms; overlay
animations SHALL affect the frame rate by no more than 1–2 frames.

#### Scenario: Tap response

- **WHEN** the user taps a volume button
- **THEN** the volume change and label update become visible in under 50 ms

### Requirement: Resource efficiency

The app SHALL be lightweight: CPU near 0% at idle, RAM under 60 MB.
Audio-context detection SHALL be event-driven (callbacks/listeners), and
volume monitoring SHALL use a light 500 ms timer (one binder call per tick)
without heavy polling loops.

#### Scenario: Idle footprint

- **WHEN** the app is idle with the overlay shown
- **THEN** CPU usage stays near 0% and memory stays under 60 MB

#### Scenario: No heavy polling

- **WHEN** no volume or audio-context change occurs
- **THEN** the app performs no heavy polling — only system callbacks and the
  light resync tick