package com.pheremsicario.apexrgs.common.drawable

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextPaint
import kotlin.math.min

/**
 * Fallback cover art when a game has no cover image: black/crimson
 * angular art treatment with the FULL title in bold italic sans.
 * Never a flat colored block with initials.
 */
class TextDrawable(
    private val text: String,
    private val accent: Int,
) : Drawable() {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create("sans-serif", Typeface.BOLD_ITALIC)
        }

    override fun draw(canvas: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val crimson = if (accent == 0) Color.rgb(225, 6, 44) else accent

        // Black-to-dark-crimson diagonal ground.
        fillPaint.shader =
            LinearGradient(
                0f,
                0f,
                w,
                h,
                intArrayOf(Color.rgb(5, 3, 4), Color.rgb(26, 5, 10), Color.rgb(58, 8, 18)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        canvas.drawRect(bounds, fillPaint)
        fillPaint.shader = null

        // Diagonal slash lines, cheap static art (no bitmap, no blur).
        linePaint.color = crimson
        linePaint.alpha = 70
        linePaint.strokeWidth = maxOf(1f, w * 0.004f)
        val slash = Path()
        var x = -h * 0.4f
        while (x < w) {
            slash.moveTo(x, h)
            slash.lineTo(x + h * 0.55f, 0f)
            x += w * 0.16f
        }
        canvas.drawPath(slash, linePaint)

        // Glowing wedge in the top corner.
        fillPaint.color = crimson
        fillPaint.alpha = 200
        val wedge = Path()
        wedge.moveTo(0f, 0f)
        wedge.lineTo(w * 0.34f, 0f)
        wedge.lineTo(0f, h * 0.22f)
        wedge.close()
        canvas.drawPath(wedge, fillPaint)
        fillPaint.alpha = 255

        // Thin crimson inset border.
        linePaint.alpha = 190
        linePaint.strokeWidth = maxOf(1f, w * 0.006f)
        val inset = w * 0.035f
        canvas.drawRect(inset, inset, w - inset, h - inset, linePaint)
        linePaint.alpha = 255

        // Full title, wrapped and shrunk to fit, anchored low-left.
        val title = text.trim().ifBlank { "?" }
        val maxWidth = w * 0.84f
        var size = min(w, h) * 0.16f
        var lines = wrap(title, maxWidth, size)
        while ((lines.size > 4 || lines.any { textPaint.measureText(it) > maxWidth }) && size > 8f) {
            size *= 0.88f
            lines = wrap(title, maxWidth, size)
        }
        textPaint.textSize = size
        val lineHeight = size * 1.12f
        val blockHeight = lineHeight * lines.size
        val left = w * 0.08f
        var baseline = h * 0.92f - blockHeight + size

        // Crimson bar above the title.
        fillPaint.color = crimson
        canvas.drawRect(left, baseline - size - h * 0.035f, left + w * 0.22f, baseline - size - h * 0.02f, fillPaint)

        textPaint.setShadowLayer(size * 0.12f, 0f, size * 0.05f, Color.BLACK)
        for (line in lines) {
            canvas.drawText(line, left, baseline, textPaint)
            baseline += lineHeight
        }
        textPaint.clearShadowLayer()
    }

    private fun wrap(
        title: String,
        maxWidth: Float,
        size: Float,
    ): List<String> {
        textPaint.textSize = size
        val lines = mutableListOf<String>()
        var current = ""
        for (word in title.split(Regex("\\s+"))) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (current.isNotEmpty() && textPaint.measureText(candidate) > maxWidth) {
                lines += current
                current = word
            } else {
                current = candidate
            }
        }
        if (current.isNotEmpty()) lines += current
        return lines.ifEmpty { listOf(title) }
    }

    override fun getOpacity(): Int = textPaint.alpha

    override fun getIntrinsicWidth(): Int = -1

    override fun getIntrinsicHeight(): Int = -1

    override fun setAlpha(alpha: Int) {
        textPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        textPaint.colorFilter = colorFilter
        invalidateSelf()
    }
}
