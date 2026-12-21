# Dual Speaker
Status: source not yet compiled or device-tested.

## Build
- Android Studio: open the folder (Gradle 8.9, JDK 17), then Build > Build APK(s).
- No PC setup: upload the folder to a GitHub repo (keep .github), open Actions > Build APK, download the artifact.

## Limits
Public Android APIs cannot connect A2DP devices or force two A2DP sinks. The app can only request
separate outputs when Android exposes two. Shizuku is not used. Playback is not a background service.
Only paired devices are listed, so BLUETOOTH_SCAN is not needed.

## Tests on the Nord 3 (judge by ear)
1. Each speaker alone: play; sound comes from it.
2. Only one connected: card 2 says Not connected.
3. Both connected: note the status line. Success = audible sound from BOTH. Two "Connected" cards alone is a fail.
4. Switch one off during playback: app pauses.
5. Switch it on again: cards update; press Play and repeat test 3.
6. If both play, stand between them and listen for echo.
