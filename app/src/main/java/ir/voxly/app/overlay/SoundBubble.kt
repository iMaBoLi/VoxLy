package ir.voxly.app.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.media.AudioManager
import android.os.SystemClock
import android.view.View
import ir.voxly.app.asr.InternalAudio
import ir.voxly.app.data.Palette
import kotlin.math.abs
import kotlin.math.sin

/**
 * The small orb above the microphone that switches the phone's own sound on and off, drawn in the same
 * language: halo, turning light ring, glass core. Faint while the phone is quiet, awake when it plays.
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
    private val audio = context.getSystemService(AudioManager::class.java)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val turn = Matrix()
    private var awake = 0f // 0 faint, 1 fully shown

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

    init {
        isClickable = true
    }

    override fun onDraw(canvas: Canvas) {
        val on = InternalAudio.on
        contentDescription = if (on) "Stop writing the phone's sound" else "Also write the phone's sound"
        val playing = audio.isMusicActive
        val moving = ValueAnimator.areAnimatorsEnabled()
        val target = if (playing || isPressed) 1f else if (on) 0.6f else 0f
        awake = if (moving) awake + (target - awake) * 0.15f else target
        val time = if (moving) (SystemClock.uptimeMillis() % 3_600_000) / 1000f else 0f

        val side = SIDE * dp
        canvas.scale(width / side, height / side)
        val c = side / 2
        val size = (0.72f + 0.28f * awake) * (if (isPressed) 0.9f else 1f)
        canvas.scale(size, size, c, c)
        val opacity = 0.4f + 0.6f * awake

        val palette = Palette.of(accent)
        val main = palette.main.toInt()
        val second = palette.second.toInt()
        val end = palette.buttonEnd.toInt()

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(c, c, c, main, main and 0x00FFFFFF, Shader.TileMode.CLAMP)
        paint.alpha = (200 * awake).toInt()
        canvas.drawCircle(c, c, c, paint)

        if (on && playing) {
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f * dp
            paint.color = second
            for (i in 0..1) {
                val p = (time * 0.8f + i / 2f) % 1f
                paint.alpha = (200 * (1 - p)).toInt()
                canvas.drawCircle(c, c, (17 + 9 * p) * dp, paint)
            }
            paint.style = Paint.Style.FILL
        }

        paint.shader = RadialGradient(c - 6 * dp, c - 8 * dp, 28 * dp, if (on) main else 0xFF2A2F55.toInt(), if (on) end else 0xFF0B0E26.toInt(), Shader.TileMode.CLAMP)
        paint.alpha = (255 * opacity).toInt()
        canvas.drawCircle(c, c, 17 * dp, paint)

        val ring = SweepGradient(c, c, intArrayOf(main, second, -1, end, main), floatArrayOf(0f, 0.3f, 0.45f, 0.7f, 1f))
        turn.setRotate(time * (if (playing) 150f else 50f) % 360, c, c)
        ring.setLocalMatrix(turn)
        paint.shader = ring
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * dp
        paint.alpha = (255 * opacity).toInt()
        canvas.drawCircle(c, c, 18 * dp, paint)

        // A little phone with sound bars inside it; a slash while off.
        paint.shader = null
        paint.color = -1
        paint.alpha = (255 * opacity).toInt()
        paint.strokeWidth = 1.6f * dp
        canvas.drawRoundRect(c - 7 * dp, c - 10 * dp, c + 7 * dp, c + 10 * dp, 3 * dp, 3 * dp, paint)
        paint.style = Paint.Style.FILL
        for (i in -1..1) {
            val wave = if (playing) 0.5f + 0.5f * abs(sin(time * 7 + i * 1.4f)) else 0.45f
            val tall = (if (i == 0) 6f else 4f) * wave * dp
            val x = c + i * 3.6f * dp
            canvas.drawRoundRect(x - dp, c - tall, x + dp, c + tall, dp, dp, paint)
        }
        if (!on) {
            paint.strokeWidth = 2 * dp
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(c - 10 * dp, c + 10 * dp, c + 10 * dp, c - 10 * dp, paint)
        }

        if (moving) postInvalidateDelayed(if (playing || abs(target - awake) > 0.02f) 33 else 500)
    }

    private companion object {
        const val SIDE = 52 // dp
    }
}
