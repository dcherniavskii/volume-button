# volume-button repository rules

## Documentation

- The source of truth for application behavior is OpenSpec in `openspec/`:
  baseline specs in `openspec/specs/`, unfinished changes in
  `openspec/changes/`.
- All documentation (specs, README, this file) is written in English.
- The project technical assignment (`docs/TZ.md`) was removed: functional
  requirements now live in the `openspec/` specs, non-functional requirements
  and permissions — in the `platform-contract` capability, product exclusions
  — in the "Product boundaries" section below.
- Operational details (build, installation, releases, code map) live in this
  file.

## Code map

```
app/src/main/java/com/volumebutton/
├── OverlayService.kt   # foreground service: overlay, buttons, drag, value, resync
├── AudioRouter.kt      # active audio stream detection (call/media)
├── SettingsActivity.kt # settings screen (Enabled, autostart, size,
│                       #   opacity, shape, layout, value display)
├── BootReceiver.kt     # autostart after BOOT_COMPLETED + self-healing on unlock
└── Prefs.kt            # settings storage (SharedPreferences)
```

## Versioning

- Every committed change to the app code/configuration is accompanied by a
  version bump:
  - `versionCode` += 1 and `versionName` by semver in `app/build.gradle.kts`
    (patch — fixes, minor — new features, major — breaking changes);
  - the version bump goes into the same commit as the change itself (or is the
    first commit of a change series);
  - the version is never lowered and never "reused".
- Documentation/specs-only changes (README, AGENTS.md, `openspec/`) do not
  require an app version bump.

## Build and installation

- Build: `./gradlew assembleDebug` (JDK 17, Android SDK 34). If `java` is not
  on PATH: `JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`.
- Installing on devices (MIUI/HyperOS blocks `adb install`):
  `adb push <apk> /data/local/tmp/vb.apk && adb shell pm install -r -g /data/local/tmp/vb.apk`.
- If `pm install` fails with `INSTALL_FAILED_USER_RESTRICTED` on MIUI: enable
  "Install via USB" and "USB debugging (security settings)" in the device's
  Developer options (a Mi account may be required), then retry.
- Crash check after installation: `adb logcat -d -b crash`.

## Releases

- APKs published to GitHub Releases under the recognizable name
  `FloatingVolumeButtons-<version>-release.apk` (the name is set when
  uploading the asset via the API; the build artifact is `app-release.apk`).

## Product boundaries (out of scope)

Exclusions by customer decisions — do not implement without a new customer
decision (migrated from the removed TZ, rev. 5, section 6):

- Mute button;
- collapsing the overlay into an icon handle;
- shadows around buttons/text (experiment rolled back);
- equalizer, sound presets, third-party players;
- voice control, widgets;
- volume-value animation on stream switch;
- a large level indicator near the buttons;
- manual theme selection (follow the system theme only);
- Bluetooth device integration (handled system-side);
- the system slider/volume panel option for button-driven changes (removed in
  v1.4.0: on MIUI/HyperOS the panel cannot be kept open).

## Known limitations

- On some MIUI builds the volume readback is decoupled from the real state:
  probe/external sync see delta 0; the displayed percentage is kept by an
  internal press counter while the real volume is changed via the system
  call. Details — in the `volume-control` spec (requirement "Fallback counter
  on decoupled readback").
