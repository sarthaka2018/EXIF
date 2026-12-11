# EXIF Photo Framer v3.0 (Android)

## What's Fixed & Added in v3.0
1. **EXIF Metadata Extraction & File Header Preservation Fix**:
   - Switched from `PickVisualMedia()` to `ActivityResultContracts.GetContent()` + `MediaStore.setRequireOriginal()` and `ACCESS_MEDIA_LOCATION` so Android 10–16 Scoped Storage does not redact camera, lens, focal length, aperture, shutter speed, or ISO metadata.
   - Added fallback EXIF tag lookups (`TAG_FOCAL_LENGTH_IN_35MM_FILM`, `TAG_APERTURE_VALUE`, `TAG_SHUTTER_SPEED_VALUE`, `TAG_ISO_SPEED_RATINGS`).
   - Added `ExifExtractor.copyExifToSavedFile()` so exported JPEGs retain full EXIF metadata inside the file header as well as visually on the border.
2. **Instagram Max-Resolution Aspect Ratios & Fit/Crop Modes**:
   - Choose between **Original**, **IG 4:5 (Max Feed)**, **IG 3:4 (Tall Feed)**, **IG 1:1 (Square)**, and **IG 9:16 (Story/Reel)**.
   - Computes canvas dimensions upward from your full sensor resolution (never downscaling below your original photo's resolution and guaranteeing at least 1080px+ width) so the photo + border + EXIF bar fit Instagram's exact aspect ratios cleanly.
   - Toggle between **Fit (No Crop)** (pads inside the frame) and **Fill (Crop)** (center-crops the photo to fill the Instagram border slot).
3. **Additional Quality-of-Life Improvements**:
   - **Direct Android Share Sheet (`Intent.ACTION_SEND`)**: Share straight from any Gallery/Google Photos app *into* EXIF Photo Framer, and tap **Share** inside the app to send directly to Instagram Feed or Stories without cluttering your gallery.
   - **Manual EXIF Editor**: Auto-expands if an image has stripped metadata (such as WhatsApp downloads) so you can type or tweak Focal Length, Aperture, Shutter Speed, and ISO manually.
