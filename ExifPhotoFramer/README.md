# EXIF Photo Framer v2.0 (Android)

An Android application built with Kotlin and Jetpack Compose that frames user-selected photos, automatically recognizes phone/camera/lens brands from EXIF metadata to render vector brand emblems, and lets you toggle individual EXIF parameters.

## New in v2.0
- **Automatic Phone & Lens Brand Recognition (`BrandBadgeRenderer.kt`)**:
  - Parses `TAG_MAKE`, `TAG_MODEL`, and `TAG_LENS_MODEL` to automatically detect **Apple**, **Samsung**, **Google Pixel**, **Xiaomi**, **OnePlus**, **OPPO**, **vivo**, **Sony**, **Canon**, **Nikon**, **Fujifilm**, as well as co-engineered optics partners (**Leica**, **Hasselblad**, **ZEISS**).
  - Renders crisp vector emblems on the high-resolution canvas alongside a vertical divider and your EXIF metadata, with an override dropdown if you want to switch badges manually.
- **Selectable EXIF Parameter Chips**:
  - Toggle individual fields on or off using Material 3 `FilterChip` pills: **Brand Logo**, **Device**, **Lens**, **Focal Length**, **Aperture**, **Shutter Speed**, **ISO**, and **Date**.

## How to Build & Run
1. Unzip `ExifPhotoFramer_v2.zip`.
2. Open **Android Studio** and select **File > Open**, choosing the extracted `ExifPhotoFramer` folder.
3. Let Gradle sync finish, then press **Run** (or **Build > Build Bundle(s) / APK(s) > Build APK(s)** to generate `app-debug.apk`).
