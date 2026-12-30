# Aliogarazh — RS Call Recorder

Android Kotlin prototype. The current recorder captures the microphone only; it does not guarantee recording both sides of cellular or VoIP calls. Bluetooth hands-free compatibility requires real-device testing and depends on Android/OEM audio restrictions.

## Recording storage

- Recordings are saved in the shared public music folder: `Music/Aliogarazh`.
- On Android 10 and newer, the app creates files through MediaStore and uses the `Music/Aliogarazh` relative path.
- On Android 9 and older, the app writes to the public Music directory and requests legacy external-storage permission.
- Files in this shared folder are not deleted when the app is uninstalled.
- Recordings are unencrypted, as requested. Anyone with suitable access to the unlocked phone or its shared storage may be able to open, copy, or share them.
- No cloud upload or app backend is implemented. The app manifest does not request the Android Internet permission.

## Audio format status

The current prototype still records AAC audio in an M4A container. It does not create MP3 files yet. A genuine MP3 encoder must be integrated and tested before the output extension or MIME type is changed; an AAC file must never be renamed to `.mp3`.

## Build

GitHub Actions is configured to build a debug APK on pushes to `main`.
