package com.example.exifphotoframer

import android.content.Context
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.util.Locale
import kotlin.math.roundToLong

data class WatermarkFieldSelection(
    val showBrandLogo: Boolean = true,
    val showCameraModel: Boolean = true,
    val showLensModel: Boolean = true,
    val showFocalLength: Boolean = true,
    val showAperture: Boolean = true,
    val showShutterSpeed: Boolean = true,
    val showIso: Boolean = true,
    val showDate: Boolean = true,
    val showLocation: Boolean = true,
    val showHandle: Boolean = true
)

data class PhotoExifData(
    val make: String = "",
    val model: String = "",
    val cameraModel: String = "Shot on Mobile",
    val lensModel: String = "",
    val focalLength: String = "",
    val focalLength35mm: String = "",
    val aperture: String = "",
    val shutterSpeed: String = "",
    val iso: String = "",
    val dateTaken: String = "",
    val locationLabel: String = "",
    val rawMake: String = "",
    val rawModel: String = "",
    val rawLensModel: String = "",
    val rawFocalLength: String = "",
    val rawFNumber: String = "",
    val rawExposureTime: String = "",
    val rawIso: String = "",
    val rawDateTimeOriginal: String = "",
    val detectedBrand: CameraBrand = CameraBrand.GENERIC,
    val hasAnyExif: Boolean = false
) {
    fun buildPrimaryLine(
        selection: WatermarkFieldSelection,
        customCameraOverride: String,
        customHandle: String
    ): String {
        val parts = mutableListOf<String>()
        if (selection.showCameraModel) {
            val cam = customCameraOverride.trim().ifEmpty { cameraModel }
            if (cam.isNotEmpty()) parts.add(cam)
        }
        if (selection.showLensModel && lensModel.isNotEmpty()) {
            parts.add(lensModel)
        }
        if (selection.showHandle && customHandle.trim().isNotEmpty()) {
            val handle = customHandle.trim().let { if (it.startsWith("@")) it else "@$it" }
            parts.add(handle)
        }
        return parts.joinToString("  •  ")
    }

    fun buildExposureOnlyLine(selection: WatermarkFieldSelection): String {
        val effectiveFocal = focalLength35mm.ifEmpty { focalLength }
        return listOfNotNull(
            effectiveFocal.takeIf { selection.showFocalLength && it.isNotEmpty() },
            aperture.takeIf { selection.showAperture && it.isNotEmpty() },
            shutterSpeed.takeIf { selection.showShutterSpeed && it.isNotEmpty() },
            iso.takeIf { selection.showIso && it.isNotEmpty() }
        ).joinToString("   ")
    }

    fun buildSecondaryLine(selection: WatermarkFieldSelection, customLocation: String): String {
        val exposureParts = buildExposureOnlyLine(selection)
        val datePart = dateTaken.takeIf { selection.showDate && it.isNotEmpty() } ?: ""
        val locPart = customLocation.trim().takeIf { selection.showLocation && it.isNotEmpty() } ?: ""

        val tailParts = listOfNotNull(
            datePart.takeIf { it.isNotEmpty() },
            locPart.takeIf { it.isNotEmpty() }
        ).joinToString("  •  ")

        return when {
            exposureParts.isNotEmpty() && tailParts.isNotEmpty() -> "$exposureParts   |   $tailParts"
            exposureParts.isNotEmpty() -> exposureParts
            tailParts.isNotEmpty() -> tailParts
            else -> ""
        }
    }
}

object ExifExtractor {

    fun extract(context: Context, uri: Uri): PhotoExifData {
        return try {
            val readableUri = resolveOriginalUri(context, uri)
            val exif = openExifInterface(context, readableUri) ?: openExifInterface(context, uri)
                ?: return PhotoExifData()

            val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim() ?: ""
            val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim() ?: ""
            val camera = when {
                model.isEmpty() && make.isEmpty() -> "Shot on Mobile"
                model.startsWith(make, ignoreCase = true) -> model
                else -> "$make $model".trim()
            }

            val lens = exif.getAttribute(ExifInterface.TAG_LENS_MODEL)?.trim()
                ?: exif.getAttribute(ExifInterface.TAG_LENS_SPECIFICATION)?.trim()
                ?: ""

            val focalDouble = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)
            val focal = focalDouble.takeIf { it > 0 }?.let {
                if (it < 10.0) String.format(Locale.US, "%.1fmm", it).replace(".0mm", "mm")
                else "${it.toInt()}mm"
            } ?: ""

            val focal35Int = exif.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, -1)
            val focal35 = focal35Int.takeIf { it > 0 }?.let { "${it}mm" } ?: ""

            val fNumDouble = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0).let {
                if (it > 0) it else exif.getAttributeDouble(ExifInterface.TAG_APERTURE_VALUE, -1.0)
            }
            val fNumber = fNumDouble.takeIf { it > 0 }?.let {
                String.format(Locale.US, "f/%.1f", it).replace(".0", "")
            } ?: ""

            val exposureDouble = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, -1.0).let {
                if (it > 0) it else {
                    val apex = exif.getAttributeDouble(ExifInterface.TAG_SHUTTER_SPEED_VALUE, Double.NaN)
                    if (!apex.isNaN()) Math.pow(2.0, -apex) else -1.0
                }
            }
            val exposure = exposureDouble.takeIf { it > 0 }?.let { formatShutterSpeed(it) } ?: ""

            val rawIsoVal = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                ?: exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)
                ?: exif.getAttribute(ExifInterface.TAG_RECOMMENDED_EXPOSURE_INDEX)
                ?: ""
            val cleanIsoDigits = rawIsoVal.trim().split(",", " ").firstOrNull()?.trim() ?: ""
            val iso = cleanIsoDigits.takeIf { it.isNotEmpty() }?.let { "ISO $it" } ?: ""

            val rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                ?: ""
            val formattedDate = formatExifDate(rawDate)

            // Reverse-geocode GPS coordinates if present in EXIF
            val latLong = exif.latLong
            val resolvedLocation = if (latLong != null) {
                reverseGeocodeCity(context, latLong[0], latLong[1])
            } else ""

            val brand = CameraBrand.detect(make, model, lens)
            val hasAny = listOf(make, model, lens, focal, focal35, fNumber, exposure, iso, formattedDate).any { it.isNotEmpty() }

            PhotoExifData(
                make = make,
                model = model,
                cameraModel = camera,
                lensModel = lens,
                focalLength = focal,
                focalLength35mm = focal35,
                aperture = fNumber,
                shutterSpeed = exposure,
                iso = iso,
                dateTaken = formattedDate,
                locationLabel = resolvedLocation,
                rawMake = make,
                rawModel = model,
                rawLensModel = lens,
                rawFocalLength = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH) ?: "",
                rawFNumber = exif.getAttribute(ExifInterface.TAG_F_NUMBER) ?: "",
                rawExposureTime = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME) ?: "",
                rawIso = cleanIsoDigits,
                rawDateTimeOriginal = rawDate,
                detectedBrand = brand,
                hasAnyExif = hasAny
            )
        } catch (e: Exception) {
            e.printStackTrace()
            PhotoExifData()
        }
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocodeCity(context: Context, lat: Double, lon: Double): String {
        return try {
            if (!Geocoder.isPresent()) return ""
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = geocoder.getFromLocation(lat, lon, 1)
            val addr = addresses?.firstOrNull() ?: return ""
            val city = addr.locality ?: addr.subAdminArea ?: ""
            val country = addr.countryName ?: ""
            listOf(city, country).filter { it.isNotEmpty() }.joinToString(", ")
        } catch (_: Exception) {
            ""
        }
    }

    fun copyExifToSavedFile(file: File, exifData: PhotoExifData, customCameraName: String) {
        try {
            val outExif = ExifInterface(file.absolutePath)
            if (exifData.rawMake.isNotEmpty()) outExif.setAttribute(ExifInterface.TAG_MAKE, exifData.rawMake)
            val finalModel = customCameraName.trim().ifEmpty { exifData.rawModel }
            if (finalModel.isNotEmpty()) outExif.setAttribute(ExifInterface.TAG_MODEL, finalModel)
            if (exifData.rawLensModel.isNotEmpty()) outExif.setAttribute(ExifInterface.TAG_LENS_MODEL, exifData.rawLensModel)
            if (exifData.rawFocalLength.isNotEmpty()) outExif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, exifData.rawFocalLength)
            if (exifData.rawFNumber.isNotEmpty()) outExif.setAttribute(ExifInterface.TAG_F_NUMBER, exifData.rawFNumber)
            if (exifData.rawExposureTime.isNotEmpty()) outExif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, exifData.rawExposureTime)
            if (exifData.rawIso.isNotEmpty()) outExif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, exifData.rawIso)
            if (exifData.rawDateTimeOriginal.isNotEmpty()) outExif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifData.rawDateTimeOriginal)
            outExif.setAttribute(ExifInterface.TAG_SOFTWARE, "EXIF Photo Framer")
            outExif.saveAttributes()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun resolveOriginalUri(context: Context, uri: Uri): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.authority == MediaStore.AUTHORITY) {
            try {
                MediaStore.setRequireOriginal(uri)
            } catch (_: Exception) {
                uri
            }
        } else {
            uri
        }
    }

    private fun openExifInterface(context: Context, uri: Uri): ExifInterface? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun formatShutterSpeed(seconds: Double): String {
        return if (seconds >= 1.0) {
            String.format(Locale.US, "%.1fs", seconds).replace(".0s", "s")
        } else {
            val denominator = (1.0 / seconds).roundToLong().coerceAtLeast(1L)
            "1/${denominator}s"
        }
    }

    private fun formatExifDate(rawDate: String): String {
        if (rawDate.length < 10) return ""
        return rawDate.substring(0, 10).replace(":", ".")
    }
}
