package com.example.exifphotoframer

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface

enum class CameraBrand(val displayName: String) {
    APPLE("Apple"),
    SAMSUNG("Samsung"),
    GOOGLE("Google"),
    XIAOMI("Xiaomi"),
    LEICA("Leica"),
    ONEPLUS("OnePlus"),
    HASSELBLAD("Hasselblad"),
    VIVO("vivo"),
    ZEISS("ZEISS"),
    OPPO("OPPO"),
    SONY("Sony"),
    CANON("Canon"),
    NIKON("Nikon"),
    FUJIFILM("Fujifilm"),
    GENERIC("Camera");

    companion object {
        fun detect(make: String, model: String, lens: String): CameraBrand {
            val combined = "$make $model $lens".lowercase()
            return when {
                // Co-engineered / Optics partners checked alongside device brands
                "leica" in combined -> LEICA
                "hasselblad" in combined -> HASSELBLAD
                "zeiss" in combined -> ZEISS
                "apple" in combined || "iphone" in combined || "ipad" in combined -> APPLE
                "samsung" in combined || "sm-" in combined || "galaxy" in combined -> SAMSUNG
                "google" in combined || "pixel" in combined -> GOOGLE
                "xiaomi" in combined || "redmi" in combined || "poco" in combined || "22" in model.lowercase() && "xiaomi" in combined -> XIAOMI
                "oneplus" in combined || "cph" in combined && "oneplus" in combined -> ONEPLUS
                "vivo" in combined || "v2" in model.lowercase() && "vivo" in combined -> VIVO
                "oppo" in combined || "find x" in combined || "reno" in combined -> OPPO
                "sony" in combined || "ilce" in combined || "xperia" in combined || "dsc-" in combined -> SONY
                "canon" in combined || "eos" in combined -> CANON
                "nikon" in combined -> NIKON
                "fujifilm" in combined || "fuji" in combined || "x-t" in combined || "x100" in combined -> FUJIFILM
                else -> GENERIC
            }
        }
    }
}

object BrandBadgeRenderer {

    /**
     * Draws a crisp, vector-rendered brand emblem centered horizontally at (centerX, centerY)
     * inside a square bounding box of side `size`.
     */
    fun drawBrandEmblem(
        canvas: Canvas,
        brand: CameraBrand,
        centerX: Float,
        centerY: Float,
        size: Float,
        isDarkTheme: Boolean
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isDarkTheme) Color.WHITE else Color.parseColor("#1C1C1E")
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = size * 0.06f
            color = if (isDarkTheme) Color.WHITE else Color.parseColor("#1C1C1E")
        }

        val half = size / 2f

        when (brand) {
            CameraBrand.LEICA -> {
                // Iconic Leica Red Dot + Script Mark
                fillPaint.color = Color.parseColor("#E20613")
                canvas.drawCircle(centerX, centerY, half * 0.85f, fillPaint)

                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = size * 0.34f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
                    textAlign = Paint.Align.CENTER
                }
                val fm = textPaint.fontMetrics
                canvas.drawText("Leica", centerX, centerY - (fm.ascent + fm.descent) / 2f, textPaint)
            }

            CameraBrand.HASSELBLAD -> {
                // Hasselblad H-Mark Emblem
                fillPaint.color = Color.parseColor("#F36F21")
                val barW = size * 0.16f
                val barH = size * 0.78f
                val offset = size * 0.22f
                canvas.drawRect(centerX - offset - barW / 2f, centerY - barH / 2f, centerX - offset + barW / 2f, centerY + barH / 2f, fillPaint)
                canvas.drawRect(centerX + offset - barW / 2f, centerY - barH / 2f, centerX + offset + barW / 2f, centerY + barH / 2f, fillPaint)
                canvas.drawRect(centerX - offset, centerY - barW / 2f, centerX + offset, centerY + barW / 2f, fillPaint)
            }

            CameraBrand.ZEISS -> {
                // ZEISS Blue Square Badge
                fillPaint.color = Color.parseColor("#14387F")
                val rect = RectF(centerX - half * 0.82f, centerY - half * 0.82f, centerX + half * 0.82f, centerY + half * 0.82f)
                canvas.drawRoundRect(rect, size * 0.1f, size * 0.1f, fillPaint)

                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = size * 0.25f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val fm = textPaint.fontMetrics
                canvas.drawText("ZEISS", centerX, centerY - (fm.ascent + fm.descent) / 2f, textPaint)
            }

            CameraBrand.APPLE -> {
                // Minimalist Apple Silhouette Vector
                val r = half * 0.68f
                val bodyPath = Path().apply {
                    moveTo(centerX, centerY - r * 0.45f)
                    cubicTo(centerX + r * 0.55f, centerY - r * 0.65f, centerX + r * 0.95f, centerY - r * 0.15f, centerX + r * 0.72f, centerY + r * 0.45f)
                    cubicTo(centerX + r * 0.52f, centerY + r * 0.95f, centerX + r * 0.2f, centerY + r * 0.95f, centerX, centerY + r * 0.82f)
                    cubicTo(centerX - r * 0.2f, centerY + r * 0.95f, centerX - r * 0.52f, centerY + r * 0.95f, centerX - r * 0.72f, centerY + r * 0.45f)
                    cubicTo(centerX - r * 0.95f, centerY - r * 0.15f, centerX - r * 0.55f, centerY - r * 0.65f, centerX, centerY - r * 0.45f)
                    close()
                }
                canvas.drawPath(bodyPath, fillPaint)

                // Leaf
                val leafPath = Path().apply {
                    moveTo(centerX + r * 0.02f, centerY - r * 0.52f)
                    quadTo(centerX + r * 0.05f, centerY - r * 0.98f, centerX + r * 0.42f, centerY - r * 0.95f)
                    quadTo(centerX + r * 0.38f, centerY - r * 0.55f, centerX + r * 0.02f, centerY - r * 0.52f)
                    close()
                }
                canvas.drawPath(leafPath, fillPaint)

                // Bite cutout
                val bitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isDarkTheme) Color.parseColor("#161618") else Color.WHITE
                }
                canvas.drawCircle(centerX + r * 0.85f, centerY - r * 0.05f, r * 0.34f, bitePaint)
            }

            CameraBrand.GOOGLE -> {
                // Multi-color Google 'G' Ring
                val arcRect = RectF(centerX - half * 0.72f, centerY - half * 0.72f, centerX + half * 0.72f, centerY + half * 0.72f)
                strokePaint.strokeWidth = size * 0.16f
                strokePaint.strokeCap = Paint.Cap.BUTT

                strokePaint.color = Color.parseColor("#EA4335") // Red
                canvas.drawArc(arcRect, 200f, 115f, false, strokePaint)
                strokePaint.color = Color.parseColor("#FBBC05") // Yellow
                canvas.drawArc(arcRect, 140f, 60f, false, strokePaint)
                strokePaint.color = Color.parseColor("#34A853") // Green
                canvas.drawArc(arcRect, 45f, 95f, false, strokePaint)
                strokePaint.color = Color.parseColor("#4285F4") // Blue
                canvas.drawArc(arcRect, -20f, 65f, false, strokePaint)

                fillPaint.color = Color.parseColor("#4285F4")
                canvas.drawRect(centerX, centerY - strokePaint.strokeWidth / 2f, centerX + half * 0.78f, centerY + strokePaint.strokeWidth / 2f, fillPaint)
            }

            CameraBrand.SAMSUNG -> {
                // Samsung Tilted Oval Badge
                canvas.save()
                canvas.rotate(-10f, centerX, centerY)
                fillPaint.color = Color.parseColor("#1428A0")
                val oval = RectF(centerX - half * 0.95f, centerY - half * 0.45f, centerX + half * 0.95f, centerY + half * 0.45f)
                canvas.drawOval(oval, fillPaint)
                canvas.restore()

                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = size * 0.21f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val fm = textPaint.fontMetrics
                canvas.drawText("SAMSUNG", centerX, centerY - (fm.ascent + fm.descent) / 2f, textPaint)
            }

            CameraBrand.XIAOMI -> {
                // Xiaomi Squircle 'mi' Badge
                fillPaint.color = Color.parseColor("#FF6900")
                val rect = RectF(centerX - half * 0.8f, centerY - half * 0.8f, centerX + half * 0.8f, centerY + half * 0.8f)
                canvas.drawRoundRect(rect, size * 0.24f, size * 0.24f, fillPaint)

                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = size * 0.40f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val fm = textPaint.fontMetrics
                canvas.drawText("mi", centerX, centerY - (fm.ascent + fm.descent) / 2f, textPaint)
            }

            CameraBrand.ONEPLUS -> {
                // OnePlus [1+] Square Emblem
                strokePaint.color = Color.parseColor("#EB0028")
                strokePaint.strokeWidth = size * 0.07f
                val rect = RectF(centerX - half * 0.72f, centerY - half * 0.72f, centerX + half * 0.72f, centerY + half * 0.72f)
                canvas.drawRect(rect, strokePaint)

                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#EB0028")
                    textSize = size * 0.36f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val fm = textPaint.fontMetrics
                canvas.drawText("1+", centerX, centerY - (fm.ascent + fm.descent) / 2f, textPaint)
            }

            else -> {
                // Clean Aperture Iris Vector Icon for Sony, Canon, Nikon, Fujifilm, or Generic
                val r = half * 0.72f
                canvas.drawCircle(centerX, centerY, r, strokePaint)
                canvas.drawCircle(centerX, centerY, r * 0.36f, strokePaint)

                // 6 Aperture Blades
                for (i in 0 until 6) {
                    val angle = Math.toRadians((i * 60).toDouble())
                    val x1 = centerX + (r * 0.36f * Math.cos(angle)).toFloat()
                    val y1 = centerY + (r * 0.36f * Math.sin(angle)).toFloat()
                    val x2 = centerX + (r * Math.cos(angle + 0.55)).toFloat()
                    val y2 = centerY + (r * Math.sin(angle + 0.55)).toFloat()
                    canvas.drawLine(x1, y1, x2, y2, strokePaint)
                }
            }
        }
    }
}
