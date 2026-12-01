# Android APK

This project wraps the offline web studio in an Android WebView and runs the HTTP service inside the APK.

## Build

```bash
cd android
./gradlew assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

The APK targets Android 15, supports Android 7.0+, launches in landscape immersive mode, advertises itself as both a normal and Android TV/launcher application, and attempts to launch after boot.

On every cold launch with an internet connection, the app checks the HTTPS OTA manifest. A newer version opens a bilingual native dialog with Update Now, Remind Me Later, and Skip This Version. Skipping is stored by version code, so a later release will still be offered.

## Projector deployment notes

- Install with `adb install -r app-debug.apk`, or copy the APK to USB storage and use the projector's package installer.
- Enable the projector hotspot before launching. The projected QR uses the first active IPv4 address.
- A regular APK cannot silently enable tethering on stock Android. An OEM-signed build can replace the settings handoff with `TetheringManager` or the vendor hotspot SDK.
- Some firmware blocks activities launched from `BOOT_COMPLETED`. For factory firmware, allowlist this package or configure it as the launcher/device-owner app.
