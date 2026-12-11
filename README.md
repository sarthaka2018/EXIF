# EXIF Photo Framer v4.0 (Android)

## What's New in v4.0 (Zero-Crop Instagram Edition)
- **Strict Zero-Crop Instagram Canvas Presets**:
  - **IG Auto (Zero Crop)**: Automatically selects **4:5** for portrait photos and **1.91:1** for landscape photos, expanding the gallery frame outward around 100% of your original uncropped pixels at full sensor resolution (minimum 1440px+ width, 98% JPEG quality).
  - Also supports dedicated **IG 4:5**, **IG 1.91:1**, **IG 1:1**, and **Original Ratio** modes.
- **Leica / Xiaomi Split Bar & Centered Gallery Layouts**: Switch between a two-sided split footer (`Device` left-aligned, `Brand Emblem | Exposure & Date/Location` right-aligned) and the centered gallery card style.
- **Adaptive Dominant-Color Matte & Gallery Drop Shadow**: Uses `androidx.palette` to sample a soft pastel tint from your photo's tones alongside Classic White, Warm Cream, and Studio Dark, plus a realistic drop shadow and 1px hairline border.
- **GPS City Geocoding & Instagram `@Handle` Tag**: Automatically resolves city/country from EXIF GPS coordinates when present and lets you add your `@handle` to the watermark.
- **Multi-Photo Carousel Batch Export**: Select multiple photos at once (`GetMultipleContents` or `ACTION_SEND_MULTIPLE`), preview each slide, and export the entire carousel with uniform zero-crop Instagram framing in one tap.
