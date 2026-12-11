package com.example.exifphotoframer

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.graphics.createBitmap

enum class FrameStyle(val label: String, val bgColor: Int, val primaryTextColor: Int, val secondaryTextColor: Int) {
    CLASSIC_WHITE("Classic White", Color.WHITE, Color.parseColor("#1C1C1E"), Color.parseColor("#6E6E73")),
    GALLERY_CREAM("Warm Cream", Color.parseColor("#F7F5F0"), Color.parseColor("#2C2A29"), Color.parseColor("#7A7571")),
    STUDIO_DARK("Studio Dark", Color.parseColor("#161618"), Color.parseColor("#F2F2F7"), Color.parseColor("#98989D"))
}

object ImageFrameProcessor {

    fun generateFramedBitmap(
        context: Context,
        sourceUri: Uri,
        exifData: PhotoExifData,
        selection: WatermarkFieldSelection,
        selectedBrand: CameraBrand,
        style: FrameStyle = FrameStyle.CLASSIC_WHITE,
        borderScale: Float = 1.0f,
        customCameraOverride: String = "",
        maxDimension: Int? = null
    ): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(context.contentResolver, sourceUri)
            val originalBitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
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

            val origWidth = originalBitmap.width
            val origHeight = originalBitmap.height

            val baseUnit = minOf(origWidth, origHeight).toFloat()
            val sideBorder = (baseUnit * 0.055f * borderScale).toInt()
            val topBorder = (baseUnit * 0.055f * borderScale).toInt()
            val bottomBorder = (baseUnit * 0.175f * borderScale).toInt().coerceAtLeast((baseUnit * 0.12f).toInt())

            val newWidth = origWidth + (sideBorder * 2)
            val newHeight = origHeight + topBorder + bottomBorder

            val framedBitmap = createBitmap(newWidth, newHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(framedBitmap)

            // 1. Background frame
            canvas.drawColor(style.bgColor)

            // 2. Original photo
            canvas.drawBitmap(originalBitmap, sideBorder.toFloat(), topBorder.toFloat(), null)

            // 3. Build selected watermark lines
            val primaryLine = exifData.buildPrimaryLine(selection, customCameraOverride)
            val secondaryLine = exifData.buildSecondaryLine(selection)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = style.primaryTextColor
                textSize = (baseUnit * 0.028f).coerceAtLeast(14f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.LEFT
                letterSpacing = 0.03f
            }

            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = style.secondaryTextColor
                textSize = (baseUnit * 0.020f).coerceAtLeast(11f)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                textAlign = Paint.Align.LEFT
                letterSpacing = 0.02f
            }

            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = style.secondaryTextColor
                alpha = 90
                strokeWidth = (baseUnit * 0.0022f).coerceAtLeast(1.5f)
            }

            val bottomAreaTop = (origHeight + topBorder).toFloat()
            val bottomCenterY = bottomAreaTop + (bottomBorder / 2f)

            val showBadge = selection.showBrandLogo
            val badgeSize = baseUnit * 0.068f
            val badgeGap = baseUnit * 0.026f

            // Measure total block width to center the [Logo | Text Block] assembly
            val primaryWidth = if (primaryLine.isNotEmpty()) titlePaint.measureText(primaryLine) else 0f
            val secondaryWidth = if (secondaryLine.isNotEmpty()) subtitlePaint.measureText(secondaryLine) else 0f
            val textBlockWidth = maxOf(primaryWidth, secondaryWidth)

            val totalAssemblyWidth = when {
                showBadge && textBlockWidth > 0f -> badgeSize + badgeGap + textBlockWidth
                showBadge -> badgeSize
                else -> textBlockWidth
            }

            var cursorX = (newWidth - totalAssemblyWidth) / 2f

            // Draw Brand Emblem if enabled
            if (showBadge) {
                BrandBadgeRenderer.drawBrandEmblem(
                    canvas = canvas,
                    brand = selectedBrand,
                    centerX = cursorX + badgeSize / 2f,
                    centerY = bottomCenterY,
                    size = badgeSize,
                    isDarkTheme = style == FrameStyle.STUDIO_DARK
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

            // Draw Text Lines next to the emblem (or centered if emblem is off)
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

            originalBitmap.recycle()
            framedBitmap
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun saveBitmapToGallery(context: Context, bitmap: Bitmap): Uri? {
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
            resolver.openOutputStream(uri)?.use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 96, stream)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }
        }
        return imageUri
    }
}
