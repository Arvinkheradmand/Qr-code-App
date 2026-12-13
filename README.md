# QR Studio

A modern Android QR creator and scanner built with **Kotlin + Jetpack Compose** and a native **C++17 / ZXing-C++** encoding engine.

## Features
- QR generation for text, links, email, phone, SMS, Wi-Fi, contacts and map coordinates.
- Long text is split into numbered QR pages without breaking UTF-8 characters.
- Live QR preview with six color presets.
- Scan QR and common barcodes with Google Code Scanner.
- Save generated QR images to the device gallery and share them.
- Local generation history.
- Persian/English-ready UI foundation and responsive Material 3 layout.
- Native C++ QR encoding through JNI.

## Build
Open the project in Android Studio (Hedgehog or newer), or run:

```bash
gradle :app:assembleDebug
```

The GitHub Actions workflow builds a debug APK on pushes to `main` and uploads it as an artifact.

## Architecture
- `app/src/main/java`: Android UI, app state, scanner, persistence and export.
- `app/src/main/cpp`: C++ QR engine using ZXing-C++ 2.3.0 via CMake FetchContent.

## Notes
The scanner uses Google Play services' Code Scanner UI. On devices without a compatible Google Play services installation, scanning may not be available. The QR generation engine itself runs locally and does not upload QR contents.
