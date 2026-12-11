package com.example.exifphotoframer

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.palette.graphics.Palette
import java.io.File
import java.io.FileOutputStream

enum class FrameStyle(val label: String, val isDark: Boolean) {
    CLASSIC_WHITE("Classic White", false),
    GALLERY_CREAM("Warm Cream", false),
    STUDIO_DARK("Studio Dark", true),
    ADAPTIVE_MATTE("Adaptive Color", false)
}

enum class WatermarkLayout(val label: String) {
    CENTERED_GALLERY("Centered Card"),
    SPLIT_BAR("Leica / Split Bar")
}

enum class InstagramAspectPreset(val label: String, val description: String) {
    AUTO_IG("IG Auto (Zero Crop)", "4:5 Portrait / 1.91:1 Landscape • Max Res"),
    IG_PORTRAIT("IG 4:5 (Zero Crop)", "Max Vertical Feed • Full Sensor"),
    IG_LANDSCAPE("IG 1.91:1 (Zero Crop)", "Max Horizontal Feed • Full Sensor"),
    IG_SQUARE("IG 1:1 (Zero Crop)", "Square Feed • Full Sensor"),
    ORIGINAL("Original Ratio", "Native Photo + Border")
}

object ImageFrameProcessor {

    private data class ResolvedColors(
        val bgColor: Int,
        val primaryText: Int,
        val secondaryText: Int,
        val isDark: Boolean
    )

    private fun resolveFrameColors(style: FrameStyle, bitmap: Bitmap): ResolvedColors {
        return when (style) {
            FrameStyle.CLASSIC_WHITE -> ResolvedColors(
                bgColor = Color.WHITE,
                primaryText = Color.parseColor("#1C1C1E"),
                secondaryText = Color.parseColor("#6E6E73"),
                isDark = false
            )
            FrameStyle.GALLERY_CREAM -> ResolvedColors(
                bgColor = Color.parseColor("#F7F5F0"),
                primaryText = Color.parseColor("#2C2A29"),
                secondaryText = Color.parseColor("#7A7571"),
                isDark = false
            )
            FrameStyle.STUDIO_DARK -> ResolvedColors(
                bgColor = Color.parseColor("#161618"),
                primaryText = Color.parseColor("#F2F2F7"),
                secondaryText = Color.parseColor("#98989D"),
                isDark = true
            )
            FrameStyle.ADAPTIVE_MATTE -> {
                val palette = Palette.from(bitmap).generate()
                val rawMuted = palette.getLightMutedColor(
                    palette.getMutedColor(Color.parseColor("#F2F2F4"))
                )
                // Soften into an elegant muted gallery tint
                val pastelBg = ColorUtils.blendARGB(rawMuted, Color.WHITE, 0.68f)
                val luminance = ColorUtils.calculateLuminance(pastelBg)
                val isDark = luminance < 0.45
                ResolvedColors(
                    bgColor = pastelBg,
                    primaryText = if (isDark) Color.WHITE else Color.parseColor("#1C1C1E"),
                    secondaryText = if (isDark) Color.parseColor("#D1D1D6") else Color.parseColor("#5C5C60"),
                    isDark = isDark
                )
            }
        }
    }

    /**
     * Generates a framed bitmap at MAXIMUM sensor resolution with ZERO cropping of the source image.
     */
    fun generateFramedBitmap(
        context: Context,
        sourceUri: Uri,
        exifData: PhotoExifData,
        selection: WatermarkFieldSelection,
        selectedBrand: CameraBrand,
        style: FrameStyle = FrameStyle.CLASSIC_WHITE,
        layout: WatermarkLayout = WatermarkLayout.SPLIT_BAR,
        aspectPreset: InstagramAspectPreset = InstagramAspectPreset.AUTO_IG,
        borderScale: Float = 1.0f,
        showDropShadow: Boolean = true,
        customCameraOverride: String = "",
        customHandle: String = "",
        customLocation: String = "",
        maxDimension: Int? = null
    ): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(context.contentResolver, sourceUri)
            var sourceColorSpace: ColorSpace? = null
            val decodedBitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                sourceColorSpace = info.colorSpace
                if (maxDimension != null) {
                    val maxSide = maxOf(info.size.width, info.size.height)
                    if (maxSide > maxDimension) {
                        val ratio = maxDimension.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * ratio).toInt().coerceAtLeast(1),
                            (info.size.height * ratio).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }

            val origWidth = decodedBitmap.width
            val origHeight = decodedBitmap.height
            val colors = resolveFrameColors(style, decodedBitmap)

            // Resolve target Instagram aspect ratio (zero cropping: canvas expands around full photo)
            val targetRatio: Float? = when (aspectPreset) {
                InstagramAspectPreset.ORIGINAL -> null
                InstagramAspectPreset.AUTO_IG -> if (origHeight >= origWidth) 4f / 5f else 1.91f / 1f
                InstagramAspectPreset.IG_PORTRAIT -> 4f / 5f
                InstagramAspectPreset.IG_LANDSCAPE -> 1.91f / 1f
                InstagramAspectPreset.IG_SQUARE -> 1f / 1f
            }

            val canvasWidth: Int
            val canvasHeight: Int
            val baseUnit: Float
            val sideBorder: Int
            val topBorder: Int
            val bottomBorder: Int

            if (targetRatio == null) {
                baseUnit = minOf(origWidth, origHeight).toFloat()
                sideBorder = (baseUnit * 0.052f * borderScale).toInt()
                topBorder = (baseUnit * 0.052f * borderScale).toInt()
                bottomBorder = (baseUnit * 0.165f * borderScale).toInt().coerceAtLeast((baseUnit * 0.115f).toInt())

                canvasWidth = origWidth + (sideBorder * 2)
                canvasHeight = origHeight + topBorder + bottomBorder
            } else {
                // Guarantee the unscaled original photo fits 100% intact inside the padded slot
                val minSideRatio = 0.045f * borderScale
                val minTopRatio = 0.045f * borderScale
                val bottomFooterRatio = (0.145f * borderScale).coerceAtLeast(0.11f)

                val reqWidthFromPhotoW = origWidth / (1f - 2f * minSideRatio)
                val reqHeightFromPhotoH = origHeight / (1f - minTopRatio - bottomFooterRatio)

                val candWidthA = reqWidthFromPhotoW
                val candHeightA = candWidthA / targetRatio

                val candHeightB = reqHeightFromPhotoH
                val candWidthB = candHeightB * targetRatio

                if (candWidthA >= candWidthB) {
                    canvasWidth = candWidthA.toInt().coerceAtLeast(1440)
                    canvasHeight = candHeightA.toInt().coerceAtLeast((1440 / targetRatio).toInt())
                } else {
                    canvasWidth = candWidthB.toInt().coerceAtLeast(1440)
                    canvasHeight = candHeightB.toInt().coerceAtLeast((1440 / targetRatio).toInt())
                }

                baseUnit = minOf(canvasWidth, canvasHeight).toFloat()
                sideBorder = (canvasWidth * minSideRatio).toInt()
                topBorder = (canvasHeight * minTopRatio).toInt()
                bottomBorder = (canvasHeight * bottomFooterRatio).toInt()
            }

            val framedBitmap = createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(framedBitmap)

            // 1. Background frame fill
            canvas.drawColor(colors.bgColor)

            // 2. Fit 100% of original image inside inner slot without cropping any pixel
            val slotLeft = sideBorder.toFloat()
            val slotTop = topBorder.toFloat()
            val slotRight = (canvasWidth - sideBorder).toFloat()
            val slotBottom = (canvasHeight - bottomBorder).toFloat()
            val slotWidth = (slotRight - slotLeft).coerceAtLeast(1f)
            val slotHeight = (slotBottom - slotTop).coerceAtLeast(1f)

            val scale = minOf(slotWidth / origWidth.toFloat(), slotHeight / origHeight.toFloat())
            val drawnW = origWidth * scale
            val drawnH = origHeight * scale
            val drawLeft = slotLeft + (slotWidth - drawnW) / 2f
            val drawTop = slotTop + (slotHeight - drawnH) / 2f
            val destRect = RectF(drawLeft, drawTop, drawLeft + drawnW, drawTop + drawnH)

            // Optional realistic gallery elevation drop shadow on light mats
            if (showDropShadow && !colors.isDark) {
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colors.bgColor
                    setShadowLayer(
                        baseUnit * 0.018f,
                        0f,
                        baseUnit * 0.007f,
                        Color.argb(48, 0, 0, 0)
                    )
                }
                canvas.drawRect(destRect, shadowPaint)
            }

            val photoPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            canvas.drawBitmap(decodedBitmap, null, destRect, photoPaint)

            // Crisp 1px inner hairline border around photo edge
           val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = (baseUnit * 0.0012f).coerceAtLeast(1f)
                color = if (colors.isDark) Color.argb(40, 255, 255, 255) else Color.argb(28, 0, 0, 0)
            }
            canvas.drawRect(destRect, hairlinePaint)

            // 3. Render Watermark in bottom margin
            val bottomAreaTop = (canvasHeight - bottomBorder).toFloat()
            val bottomCenterY = bottomAreaTop + (bottomBorder / 2f)

            when (layout) {
                WatermarkLayout.CENTERED_GALLERY -> drawCenteredWatermark(
                    canvas = canvas,
                    canvasWidth = canvasWidth,
                    bottomCenterY = bottomCenterY,
                    baseUnit = baseUnit,
                    exifData = exifData,
                    selection = selection,
                    selectedBrand = selectedBrand,
                    colors = colors,
                    customCameraOverride = customCameraOverride,
                    customHandle = customHandle,
                    customLocation = customLocation
                )

                WatermarkLayout.SPLIT_BAR -> drawSplitBarWatermark(
                    canvas = canvas,
                    photoLeft = drawLeft,
                    photoRight = drawLeft + drawnW,
                    bottomCenterY = bottomCenterY,
                    baseUnit = baseUnit,
                    exifData = exifData,
                    selection = selection,
                    selectedBrand = selectedBrand,
                    colors = colors,
                    customCameraOverride = customCameraOverride,
                    customHandle = customHandle,
                    customLocation = customLocation
                )
            }

            decodedBitmap.recycle()
            framedBitmap
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun drawCenteredWatermark(
        canvas: Canvas,
        canvasWidth: Int,
        bottomCenterY: Float,
        baseUnit: Float,
        exifData: PhotoExifData,
        selection: WatermarkFieldSelection,
        selectedBrand: CameraBrand,
        colors: ResolvedColors,
        customCameraOverride: String,
        customHandle: String,
        customLocation: String
    ) {
        val primaryLine = exifData.buildPrimaryLine(selection, customCameraOverride, customHandle)
        val secondaryLine = exifData.buildSecondaryLine(selection, customLocation)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.primaryText
            textSize = (baseUnit * 0.026f).coerceAtLeast(14f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            letterSpacing = 0.03f
        }

        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.secondaryText
            textSize = (baseUnit * 0.019f).coerceAtLeast(11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
            letterSpacing = 0.02f
        }

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.secondaryText
            alpha = 95
            strokeWidth = (baseUnit * 0.0022f).coerceAtLeast(1.5f)
        }

        val showBadge = selection.showBrandLogo
        val badgeSize = baseUnit * 0.062f
        val badgeGap = baseUnit * 0.024f

        val primaryWidth = if (primaryLine.isNotEmpty()) titlePaint.measureText(primaryLine) else 0f
        val secondaryWidth = if (secondaryLine.isNotEmpty()) subtitlePaint.measureText(secondaryLine) else 0f
        val textBlockWidth = maxOf(primaryWidth, secondaryWidth)

        val totalAssemblyWidth = when {
            showBadge && textBlockWidth > 0f -> badgeSize + badgeGap + textBlockWidth
            showBadge -> badgeSize
            else -> textBlockWidth
        }

        var cursorX = (canvasWidth - totalAssemblyWidth) / 2f

        if (showBadge) {
            BrandBadgeRenderer.drawBrandEmblem(
                canvas = canvas,
                brand = selectedBrand,
                centerX = cursorX + badgeSize / 2f,
                centerY = bottomCenterY,
                size = badgeSize,
                isDarkTheme = colors.isDark,
                bgColorForCutout = colors.bgColor
            )
            cursorX += badgeSize

            if (textBlockWidth > 0f) {
                val dividerX = cursorX + (badgeGap * 0.45f)
                canvas.drawLine(
                    dividerX,
                    bottomCenterY - badgeSize * 0.42f,
                    dividerX,
                    bottomCenterY + badgeSize * 0.42f,
                    dividerPaint
                )
                cursorX += badgeGap
            }
        }

        if (textBlockWidth > 0f) {
            when {
                primaryLine.isNotEmpty() && secondaryLine.isNotEmpty() -> {
                    val lineGap = baseUnit * 0.012f
                    canvas.drawText(primaryLine, cursorX, bottomCenterY - lineGap * 0.35f, titlePaint)
                    canvas.drawText(secondaryLine, cursorX, bottomCenterY + subtitlePaint.textSize + lineGap * 0.45f, subtitlePaint)
                }
                primaryLine.isNotEmpty() -> {
                    val fm = titlePaint.fontMetrics
                    canvas.drawText(primaryLine, cursorX, bottomCenterY - (fm.ascent + fm.descent) / 2f, titlePaint)
                }
                secondaryLine.isNotEmpty() -> {
                    val fm = subtitlePaint.fontMetrics
                    canvas.drawText(secondaryLine, cursorX, bottomCenterY - (fm.ascent + fm.descent) / 2f, subtitlePaint)
                }
            }
        }
    }

    /**
     * Leica / Xiaomi signature split layout:
     * Left side: Device name + Lens/Handle
     * Right side: [Brand Emblem] | [Exposure settings + Date/Location]
     */
    private fun drawSplitBarWatermark(
        canvas: Canvas,
        photoLeft: Float,
        photoRight: Float,
        bottomCenterY: Float,
        baseUnit: Float,
        exifData: PhotoExifData,
        selection: WatermarkFieldSelection,
        selectedBrand: CameraBrand,
        colors: ResolvedColors,
        customCameraOverride: String,
        customHandle: String,
        customLocation: String
    ) {
        val leftPrimary = buildString {
            if (selection.showCameraModel) {
                val cam = customCameraOverride.trim().ifEmpty { exifData.cameraModel }
                append(cam)
            }
        }
        val leftSecondary = listOfNotNull(
            exifData.lensModel.takeIf { selection.showLensModel && it.isNotEmpty() },
            customHandle.trim().takeIf { selection.showHandle && it.isNotEmpty() }?.let {
                if (it.startsWith("@")) it else "@$it"
            }
        ).joinToString("  •  ")

        val rightPrimary = exifData.buildExposureOnlyLine(selection)
        val rightSecondary = listOfNotNull(
            exifData.dateTaken.takeIf { selection.showDate && it.isNotEmpty() },
            customLocation.trim().takeIf { selection.showLocation && it.isNotEmpty() }
        ).joinToString("  •  ")

        val leftTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.primaryText
            textSize = (baseUnit * 0.026f).coerceAtLeast(14f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            letterSpacing = 0.02f
        }
        val leftSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.secondaryText
            textSize = (baseUnit * 0.0185f).coerceAtLeast(11f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
        }

        val rightTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.primaryText
            textSize = (baseUnit * 0.022f).coerceAtLeast(12f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val rightSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.secondaryText
            textSize = (baseUnit * 0.018f).coerceAtLeast(10f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
        }

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.secondaryText
            alpha = 95
            strokeWidth = (baseUnit * 0.0022f).coerceAtLeast(1.5f)
        }

        // Draw Left Block aligned to photo's left edge
        val lineGap = baseUnit * 0.011f
        when {
            leftPrimary.isNotEmpty() && leftSecondary.isNotEmpty() -> {
                canvas.drawText(leftPrimary, photoLeft, bottomCenterY - lineGap * 0.35f, leftTitlePaint)
                canvas.drawText(leftSecondary, photoLeft, bottomCenterY + leftSubPaint.textSize + lineGap * 0.45f, leftSubPaint)
            }
            leftPrimary.isNotEmpty() -> {
                val fm = leftTitlePaint.fontMetrics
                canvas.drawText(leftPrimary, photoLeft, bottomCenterY - (fm.ascent + fm.descent) / 2f, leftTitlePaint)
            }
            leftSecondary.isNotEmpty() -> {
                val fm = leftSubPaint.fontMetrics
                canvas.drawText(leftSecondary, photoLeft, bottomCenterY - (fm.ascent + fm.descent) / 2f, leftSubPaint)
            }
        }

        // Measure Right Block and align to photo's right edge
        val rightPrimaryW = if (rightPrimary.isNotEmpty()) rightTitlePaint.measureText(rightPrimary) else 0f
        val rightSubW = if (rightSecondary.isNotEmpty()) rightSubPaint.measureText(rightSecondary) else 0f
        val rightTextW = maxOf(rightPrimaryW, rightSubW)

        val showBadge = selection.showBrandLogo
        val badgeSize = baseUnit * 0.060f
        val badgeGap = baseUnit * 0.022f

        val rightTotalW = when {
            showBadge && rightTextW > 0f -> badgeSize + badgeGap + rightTextW
            showBadge -> badgeSize
            else -> rightTextW
        }

        var cursorX = photoRight - rightTotalW

        if (showBadge) {
            BrandBadgeRenderer.drawBrandEmblem(
                canvas = canvas,
                brand = selectedBrand,
                centerX = cursorX + badgeSize / 2f,
                centerY = bottomCenterY,
                size = badgeSize,
                isDarkTheme = colors.isDark,
                bgColorForCutout = colors.bgColor
            )
            cursorX += badgeSize

            if (rightTextW > 0f) {
                val dividerX = cursorX + (badgeGap * 0.45f)
                canvas.drawLine(
                    dividerX,
                    bottomCenterY - badgeSize * 0.42f,
                    dividerX,
                    bottomCenterY + badgeSize * 0.42f,
                    dividerPaint
                )
                cursorX += badgeGap
            }
        }

        if (rightTextW > 0f) {
            when {
                rightPrimary.isNotEmpty() && rightSecondary.isNotEmpty() -> {
                    canvas.drawText(rightPrimary, cursorX, bottomCenterY - lineGap * 0.35f, rightTitlePaint)
                    canvas.drawText(rightSecondary, cursorX, bottomCenterY + rightSubPaint.textSize + lineGap * 0.45f, rightSubPaint)
                }
                rightPrimary.isNotEmpty() -> {
                    val fm = rightTitlePaint.fontMetrics
                    canvas.drawText(rightPrimary, cursorX, bottomCenterY - (fm.ascent + fm.descent) / 2f, rightTitlePaint)
                }
                rightSecondary.isNotEmpty() -> {
                    val fm = rightSubPaint.fontMetrics
                    canvas.drawText(rightSecondary, cursorX, bottomCenterY - (fm.ascent + fm.descent) / 2f, rightSubPaint)
                }
            }
        }
    }

    fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        exifData: PhotoExifData,
        customCameraOverride: String
    ): Uri? {
        return try {
            val tempFile = writeTempJpegWithExif(context, bitmap, exifData, customCameraOverride) ?: return null
            val filename = "EXIF_Frame_${System.currentTimeMillis()}.jpg"
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ExifFrames")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)

            imageUri?.let { uri ->
                resolver.openOutputStream(uri)?.use { outStream ->
                    tempFile.inputStream().use { inStream ->
                        inStream.copyTo(outStream)
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                }
            }
            tempFile.delete()
            imageUri
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun createShareableUri(
        context: Context,
        bitmap: Bitmap,
        exifData: PhotoExifData,
        customCameraOverride: String
    ): Uri? {
        val tempFile = writeTempJpegWithExif(context, bitmap, exifData, customCameraOverride) ?: return null
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
    }

    private fun writeTempJpegWithExif(
        context: Context,
        bitmap: Bitmap,
        exifData: PhotoExifData,
        customCameraOverride: String
    ): File? {
        return try {
            val dir = File(context.cacheDir, "shared_frames").apply { mkdirs() }
            val file = File(dir, "EXIF_Frame_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 98, out)
            }
            ExifExtractor.copyExifToSavedFile(file, exifData, customCameraOverride)
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
