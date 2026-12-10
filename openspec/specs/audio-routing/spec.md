# audio-routing Specification

## Purpose

Automatic detection of the active audio context and routing of the volume
adjustment to the corresponding stream: an active call takes priority over
media, and switching happens without user action.

## Requirements

### Requirement: Target stream is determined by the audio context

The system SHALL adjust the call stream (STREAM_VOICE_CALL) during an active
call and the media stream (STREAM_MUSIC) during media playback, or when
neither is active (default stream).

#### Scenario: Media playback

- **WHEN** music or video is playing and there is no call
- **THEN** the target stream is STREAM_MUSIC

#### Scenario: Active call

- **WHEN** an active call is in progress (voice communication: cellular,
  VoIP, wired/BT headset)
- **THEN** the target stream is STREAM_VOICE_CALL

#### Scenario: Nothing active

- **WHEN** there is neither a call nor media playback
- **THEN** the target stream is STREAM_MUSIC (default)

### Requirement: Call detection sources

A call SHALL be considered active by any of three independent sources:
telephony state (RINGING/OFFHOOK), active voice-communication audio
sessions, and the system audio mode MODE_IN_COMMUNICATION.

#### Scenario: Cellular call

- **WHEN** telephony reports the RINGING or OFFHOOK state (READ_PHONE_STATE
  permission granted)
- **THEN** the call is considered active

#### Scenario: VoIP call

- **WHEN** there is an active audio session with voice-communication usage
- **THEN** the call is considered active (including without the telephony
  permission)

#### Scenario: Communication audio mode

- **WHEN** the system audio mode is MODE_IN_COMMUNICATION
- **THEN** the call is considered active

#### Scenario: Device without telephony

- **WHEN** the device has no telephony or the READ_PHONE_STATE permission is
  not granted
- **THEN** call detection works via audio sessions and audio mode; without a
  call the target stream is STREAM_MUSIC

### Requirement: Call priority over media

When a call and background media playback occur simultaneously, the call
SHALL take priority; after the call ends the system SHALL automatically
return to media.

#### Scenario: Call during background playback

- **WHEN** a call is in progress and media plays in parallel
- **THEN** the target stream is STREAM_VOICE_CALL

#### Scenario: Return to media after the call

- **WHEN** the call has ended and media continues to play
- **THEN** the target stream automatically returns to STREAM_MUSIC without
  user action

### Requirement: VoIP hysteresis

After the last voice-communication session, the system SHALL keep the call
state for a 1-second grace period (VoIP applications pause tracks during
silence — the state must not "flap"); the grace period expires by time even
without new playback events.

#### Scenario: VoIP silence pause

- **WHEN** a VoIP application temporarily pauses playback
- **THEN** the target stream remains STREAM_VOICE_CALL during the grace
  period

#### Scenario: Grace period expiry

- **WHEN** 1 second has passed since the last voice-communication session
  and there is no call
- **THEN** the target stream returns to STREAM_MUSIC, even if no new
  playback events arrived

### Requirement: Automatic stream switching

On audio context change, the system SHALL switch the target stream
automatically; the overlay updates the displayed value for the new stream.

#### Scenario: Audio context change

- **WHEN** the audio context changes (a call starts or ends)
- **THEN** the target stream switches automatically, and the value on the
  overlay is recalculated for the new stream without user action