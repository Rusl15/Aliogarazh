# Aliogarazh — RS Call Recorder

Android Kotlin starter project. This prototype is microphone-only and does not guarantee recording both sides of cellular or VoIP calls. Bluetooth hands-free compatibility requires real-device testing and depends on Android/OEM audio restrictions.

## Privacy and storage

- Recordings are written to the app's private internal storage (`filesDir/recordings`), not to a public music/downloads folder.
- The app manifest disables Android app backup (`allowBackup=false`).
- The prototype does not request the Android Internet permission and contains no cloud-upload feature.
- Other ordinary apps cannot directly browse the app-private directory. Root access, a compromised device, malicious software with elevated access, physical access while the device is unlocked, or a future app change can still expose data.
- Uninstalling the app normally removes its private app data. Exported copies are no longer protected by the app's private storage boundary.

## Build

GitHub Actions builds a debug APK on pushes to main.

## Audio format

The current prototype still records AAC inside an M4A container. MP3 encoding is a separate implementation task; the file extension will not be changed until a real MP3 encoder is integrated and the output is verified.
