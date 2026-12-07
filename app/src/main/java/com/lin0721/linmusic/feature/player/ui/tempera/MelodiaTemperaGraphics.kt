package com.lin0721.linmusic.feature.player.ui.tempera

import android.content.res.AssetManager
import android.graphics.BlendMode
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import dev.t1m3.qplayer.lyric.tempera.TemperaGraphics
import java.nio.file.Path as JavaPath

/** Android Canvas backend for QPlayer's Tempera engine. No Skiko, no WebView, no legacy layers. */
internal class MelodiaTemperaGraphics(assets: AssetManager) : TemperaGraphics {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val inversionPaint: Paint? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Paint().apply {
            blendMode = BlendMode.DIFFERENCE
            colorFilter = ColorMatrixColorFilter(
                floatArrayOf(
                    0f, 0f, 0f, 0f, 255f,
                    0f, 0f, 0f, 0f, 255f,
                    0f, 0f, 0f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
    } else null

    private val regular = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val bold = Typeface.Builder(assets, "SFPro-Bold.ttf").setFallback("sans-serif").build()
    private val heavy = Typeface.Builder(assets, "SFPro-Heavy.otf").setFallback("sans-serif").build()
    private var canvas: Canvas? = null

    fun bind(target: Canvas) {
        canvas = target
    }

    fun unbind() {
        canvas = null
    }

    private fun active(): Canvas = canvas ?: error("Tempera canvas is not bound")

    override fun save(): Int = active().save()

    override fun saveAlpha(left: Float, top: Float, right: Float, bottom: Float, alpha: Float): Int =
        active().saveLayerAlpha(left, top, right, bottom, opacity(alpha))

    override fun saveInversion(): Int = inversionPaint?.let { active().saveLayer(null, it) } ?: active().save()

    override fun restoreToCount(save: Int) = active().restoreToCount(save)

    override fun translate(x: Float, y: Float) = active().translate(x, y)

    override fun rotate(degrees: Float) = active().rotate(degrees)

    override fun scale(x: Float, y: Float) = active().scale(x, y)

    private class AndroidPath(evenOdd: Boolean) : TemperaGraphics.Geometry {
        val path = Path().apply {
            if (evenOdd) fillType = Path.FillType.EVEN_ODD
        }

        override fun moveTo(x: Float, y: Float) = path.moveTo(x, y)
        override fun lineTo(x: Float, y: Float) = path.lineTo(x, y)
        override fun closeContour() = path.close()
        override fun circle(x: Float, y: Float, radius: Float) {
            path.addCircle(x, y, radius, Path.Direction.CW)
        }
        override fun finish() = Unit
        override fun close() = path.reset()
    }

    private class AndroidGradient(val shader: Shader) : TemperaGraphics.Gradient {
        override fun close() = Unit
    }

    private class AndroidText(
        val text: String,
        val face: Typeface,
        val size: Float,
        val measuredWidth: Float,
        val centeredBaseline: Float
    ) : TemperaGraphics.Text {
        override fun width(): Float = measuredWidth
        override fun centeredBaseline(): Float = centeredBaseline
        override fun close() = Unit
    }

    private class AndroidImage(val bitmap: Bitmap) : TemperaGraphics.Image {
        override fun width(): Int = bitmap.width
        override fun height(): Int = bitmap.height
        override fun close() = Unit
    }

    override fun path(evenOdd: Boolean): TemperaGraphics.Geometry = AndroidPath(evenOdd)

    override fun linear(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        colors: IntArray,
        stops: FloatArray
    ): TemperaGraphics.Gradient =
        AndroidGradient(LinearGradient(x0, y0, x1, y1, colors, stops, Shader.TileMode.CLAMP))

    private fun setup(color: Int, alpha: Float, stroke: Float): Paint {
        paint.style = if (stroke > 0f) Paint.Style.STROKE else Paint.Style.FILL
        if (stroke > 0f) paint.strokeWidth = stroke
        paint.color = color
        paint.alpha = opacity(alpha)
        return paint
    }

    override fun drawPath(
        geometry: TemperaGraphics.Geometry,
        color: Int,
        alpha: Float,
        stroke: Float,
        gradient: TemperaGraphics.Gradient?
    ) {
        setup(color, alpha, stroke)
        val shader = (gradient as? AndroidGradient)?.shader
        paint.shader = shader
        try {
            active().drawPath((geometry as AndroidPath).path, paint)
        } finally {
            paint.shader = null
        }
    }

    override fun drawLines(points: FloatArray, color: Int, alpha: Float, stroke: Float) {
        active().drawLines(points, setup(color, alpha, stroke))
    }

    override fun drawRect(left: Float, top: Float, right: Float, bottom: Float, color: Int, alpha: Float) {
        active().drawRect(left, top, right, bottom, setup(color, alpha, 0f))
    }

    override fun drawRadial(
        width: Float,
        height: Float,
        cx: Float,
        cy: Float,
        radius: Float,
        colors: IntArray,
        stops: FloatArray,
        alpha: Float
    ) {
        paint.shader = RadialGradient(cx, cy, radius, colors, stops, Shader.TileMode.CLAMP)
        try {
            active().drawRect(0f, 0f, width, height, setup(Color.WHITE, alpha, 0f))
        } finally {
            paint.shader = null
        }
    }

    override fun drawImage(image: TemperaGraphics.Image, x: Float, y: Float, alpha: Float) {
        bitmapPaint.alpha = opacity(alpha)
        active().drawBitmap((image as AndroidImage).bitmap, x, y, bitmapPaint)
    }

    private fun face(weight: Int): Typeface = when {
        weight > 800 && heavy != null -> heavy
        weight > 550 -> bold
        else -> regular
    }

    private fun applyFace(face: Typeface, size: Float) {
        paint.typeface = face
        paint.textSize = size
    }

    override fun measure(weight: Int, size: Float, text: String): Float {
        applyFace(face(weight), size)
        return paint.measureText(text)
    }

    override fun shape(weight: Int, size: Float, text: String): TemperaGraphics.Text {
        val face = face(weight)
        applyFace(face, size)
        return AndroidText(
            text = text,
            face = face,
            size = size,
            measuredWidth = paint.measureText(text),
            centeredBaseline = -(paint.ascent() + paint.descent()) / 2f
        )
    }

    override fun drawText(text: TemperaGraphics.Text, x: Float, baseline: Float, color: Int, alpha: Float) {
        val line = text as AndroidText
        applyFace(line.face, line.size)
        active().drawText(line.text, x, baseline, setup(color, alpha, 0f))
    }

    override fun imageDecoder(): TemperaGraphics.ImageDecoder =
        TemperaGraphics.ImageDecoder { path -> decodeImage(path) }

    private fun decodeImage(path: JavaPath): TemperaGraphics.Image? {
        val file = path.toString()
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        options.inSampleSize = 1
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 2048) {
            options.inSampleSize *= 2
        }
        options.inJustDecodeBounds = false
        val bitmap = BitmapFactory.decodeFile(file, options) ?: return null
        bitmap.density = Bitmap.DENSITY_NONE
        return AndroidImage(bitmap)
    }

    override fun close() {
        canvas = null
    }
}

private fun opacity(alpha: Float): Int = Math.round(alpha.coerceIn(0f, 1f) * 255f)
