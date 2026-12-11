package com.example.exifphotoframer

import android.content.Context
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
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
    val showDate: Boolean = true
)

data class PhotoExifData(
    val make: String = "",
    val model: String = "",
    val cameraModel: String = "Shot on Mobile",
    val lensModel: String = "",
    val focalLength: String = "",
    val aperture: String = "",
    val shutterSpeed: String = "",
    val iso: String = "",
    val dateTaken: String = "",
    val detectedBrand: CameraBrand = CameraBrand.GENERIC
) {
    fun buildPrimaryLine(selection: WatermarkFieldSelection, customCameraOverride: String): String {
        val parts = mutableListOf<String>()
        if (selection.showCameraModel) {
            val cam = customCameraOverride.trim().ifEmpty { cameraModel }
            if (cam.isNotEmpty()) parts.add(cam)
        }
        if (selection.showLensModel && lensModel.isNotEmpty()) {
            parts.add(lensModel)
        }
        return parts.joinToString("  •  ")
    }

    fun buildSecondaryLine(selection: WatermarkFieldSelection): String {
        val exposureParts = listOfNotNull(
            focalLength.takeIf { selection.showFocalLength && it.isNotEmpty() },
            aperture.takeIf { selection.showAperture && it.isNotEmpty() },
            shutterSpeed.takeIf { selection.showShutterSpeed && it.isNotEmpty() },
            iso.takeIf { selection.showIso && it.isNotEmpty() }
        ).joinToString("   ")

        val datePart = dateTaken.takeIf { selection.showDate && it.isNotEmpty() } ?: ""

        return when {
            exposureParts.isNotEmpty() && datePart.isNotEmpty() -> "$exposureParts   |   $datePart"
            exposureParts.isNotEmpty() -> exposureParts
            datePart.isNotEmpty() -> datePart
            else -> ""
        }
    }
}

object ExifExtractor {
    fun extract(context: Context, uri: Uri): PhotoExifData {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                val exif = ExifInterface(inputStream)

                val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim() ?: ""
                val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim() ?: ""
                val camera = when {
                    model.isEmpty() && make.isEmpty() -> "Shot on Mobile"
                    model.startsWith(make, ignoreCase = true) -> model
                    else -> "$make $model".trim()
                }

                val lens = exif.getAttribute(ExifInterface.TAG_LENS_MODEL)?.trim() ?: ""

                val focal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)
                    .takeIf { it > 0 }?.let { "${it.toInt()}mm" } ?: ""

                val fNumber = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0)
                    .takeIf { it > 0 }?.let { String.format(Locale.US, "f/%.1f", it).replace(".0", "") } ?: ""

                val exposure = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, -1.0)
                    .takeIf { it > 0 }?.let { formatShutterSpeed(it) } ?: ""

                val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                    ?.let { "ISO $it" } ?: ""

                val rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: ""
                val formattedDate = formatExifDate(rawDate)

                val brand = CameraBrand.detect(make, model, lens)

                PhotoExifData(
                    make = make,
                    model = model,
                    cameraModel = camera,
                    lensModel = lens,
                    focalLength = focal,
                    aperture = fNumber,
                    shutterSpeed = exposure,
                    iso = iso,
                    dateTaken = formattedDate,
                    detectedBrand = brand
                )
            } ?: PhotoExifData()
        } catch (e: Exception) {
            e.printStackTrace()
            PhotoExifData()
        }
    }

    private fun formatShutterSpeed(seconds: Double): String {
        return if (seconds >= 1.0) {
            String.format(Locale.US, "%.1fs", seconds).replace(".0s", "s")
        } else {
            val denominator = (1.0 / seconds).roundToLong()
            "1/${denominator}s"
        }
    }

    private fun formatExifDate(rawDate: String): String {
        if (rawDate.length < 10) return ""
        return rawDate.substring(0, 10).replace(":", ".")
    }
}
