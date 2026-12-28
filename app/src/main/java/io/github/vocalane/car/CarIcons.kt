package io.github.vocalane.car

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import io.github.vocalane.ui.AvatarPalette
import kotlin.math.cos
import kotlin.math.sin

/** Coloured initials for the car display. */
object CarIcons {
    private const val SIZE = 128
    private val bitmaps = HashMap<String, Bitmap>()

    fun avatarBitmap(name: String, favorite: Boolean): Bitmap = synchronized(bitmaps) {
        bitmaps.getOrPut("$favorite|$name") { drawAvatar(name, favorite) }
    }

    private fun drawAvatar(name: String, favorite: Boolean): Bitmap {
        val bitmap = createBitmap(SIZE, SIZE)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = AvatarPalette.colorFor(name)
        canvas.drawCircle(SIZE / 2f, SIZE / 2f, SIZE / 2f, paint)

        val initials = AvatarPalette.initials(name)
        paint.color = 0xFFFFFFFF.toInt()
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = if (initials.length > 1) SIZE * 0.40f else SIZE * 0.48f
        val baseline = SIZE / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(initials, SIZE / 2f, baseline, paint)

        if (favorite) {
            val cx = SIZE * 0.80f
            val cy = SIZE * 0.80f
            paint.color = 0xFFFFC107.toInt()
            canvas.drawCircle(cx, cy, SIZE * 0.19f, paint)
            paint.color = 0xFFFFFFFF.toInt()
            canvas.drawPath(star(cx, cy, SIZE * 0.13f), paint)
        }
        return bitmap
    }

    private fun star(cx: Float, cy: Float, radius: Float): Path = Path().apply {
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) radius else radius * 0.45f
            val angle = Math.toRadians(-90.0 + i * 36.0)
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}
