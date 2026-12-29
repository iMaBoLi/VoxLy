package ir.voxly.app.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.SystemClock
import android.view.View
import ir.voxly.app.asr.InternalAudio
import ir.voxly.app.data.Palette

/**
 * The button above the microphone: is the phone's own sound written too, or only the outside sound.
 * Drawn like the microphone (glass core, turning light ring). Always the same size; only on or off.
 */
@SuppressLint("ViewConstructor")
class SoundBubble(context: Context) : View(context) {
    var scale = 1f
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }
    var accent = "violet"
        set(value) {
            field = value
            invalidate()
        }

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val turn = Matrix()

    init {
        isClickable = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = (SIDE * dp * scale).toInt()
        setMeasuredDimension(size, size)
    }

    override fun performClick(): Boolean {
        super.performClick()
        InternalAudio.toggle(context)
        invalidate()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        val on = InternalAudio.on
        contentDescription = if (on) "Stop writing the phone's sound" else "Also write the phone's sound"
        val moving = ValueAnimator.areAnimatorsEnabled()
        val side = SIDE * dp
        canvas.scale(width / side, height / side)
        val c = side / 2

        val palette = Palette.of(accent)
        val main = palette.main.toInt()
        val second = palette.second.toInt()
        val end = palette.buttonEnd.toInt()

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(
            c - 7 * dp, c - 9 * dp, 34 * dp,
            if (on) main else 0xFF2A2F55.toInt(), if (on) end else 0xFF0B0E26.toInt(), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(c, c, 21 * dp, paint)

        val ring = SweepGradient(c, c, intArrayOf(main, second, -1, end, main), floatArrayOf(0f, 0.3f, 0.45f, 0.7f, 1f))
        turn.setRotate(if (moving) SystemClock.uptimeMillis() % 5143 * 0.07f else 0f, c, c)
        ring.setLocalMatrix(turn)
        paint.shader = ring
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f * dp
        canvas.drawCircle(c, c, 22.5f * dp, paint)

        // A speaker: with sound waves when on, crossed out when off.
        paint.shader = null
        paint.color = -1
        paint.style = Paint.Style.FILL
        path.rewind()
        path.moveTo(c - 11 * dp, c - 4 * dp)
        path.lineTo(c - 6 * dp, c - 4 * dp)
        path.lineTo(c, c - 10 * dp)
        path.lineTo(c, c + 10 * dp)
        path.lineTo(c - 6 * dp, c + 4 * dp)
        path.lineTo(c - 11 * dp, c + 4 * dp)
        path.close()
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * dp
        paint.strokeCap = Paint.Cap.ROUND
        if (on) {
            for (r in floatArrayOf(5f, 9.5f)) {
                canvas.drawArc(c + 1 * dp - r * dp, c - r * dp, c + 1 * dp + r * dp, c + r * dp, -48f, 96f, false, paint)
            }
        } else {
            canvas.drawLine(c + 4 * dp, c - 4 * dp, c + 11 * dp, c + 4 * dp, paint)
            canvas.drawLine(c + 11 * dp, c - 4 * dp, c + 4 * dp, c + 4 * dp, paint)
        }

        if (moving) postInvalidateDelayed(33)
    }

    private companion object {
        const val SIDE = 52 // dp
    }
}
