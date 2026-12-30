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
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import ir.voxly.app.R
import ir.voxly.app.data.Palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * The floating microphone, drawn as a living orb: tap to start or stop, drag to move.
 * Idle it breathes under a turning light ring; listening it turns liquid and follows the voice.
 */
class MicBubble(context: Context, private val onDrag: (dx: Int, dy: Int) -> Unit) : View(context) {
    var recording = false
        set(value) {
            field = value
            contentDescription = if (value) "Stop dictation" else "Start dictation"
            invalidate()
        }
    var level = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    var scale = 1f
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
            invalidate()
        }
    var accent = "violet"
        set(value) {
            field = value
            invalidate()
        }

    /** The finger let go after moving the button. */
    var onDrop: () -> Unit = {}

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val turn = Matrix()
    private val mic = context.getDrawable(R.drawable.ic_mic)!!.mutate()
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var touching = false

    // Animation state, eased a little on every frame.
    private var last = 0L
    private var shownAt = 0L
    private var time = 0f // seconds of motion
    private var angle = 0f // of the light ring, in degrees
    private var mix = 0f // 0 idle, 1 listening
    private var voice = 0f // smoothed level
    private var press = 0f
    private var speed = 0f // spring velocity of press

    // Shaders are rebuilt only when the colours change.
    private var colourKey = ""
    private var ring: Shader? = null
    private var glow: Shader? = null
    private var liquid: Shader? = null

    init {
        contentDescription = "Start dictation"
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = (SIDE * dp * scale).toInt()
        setMeasuredDimension(size, size)
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) {
            shownAt = SystemClock.uptimeMillis()
            last = 0L
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val moving = ValueAnimator.areAnimatorsEnabled() // off when the phone has animations removed
        step(moving)
        val side = SIDE * dp // drawn at this size, then scaled
        canvas.scale(width / side, height / side)
        val c = side / 2f

        // Pops in with a small overshoot each time it appears; squashes under the finger.
        val t = if (moving) min(1f, (SystemClock.uptimeMillis() - shownAt) / 450f) - 1f else 0f
        val pop = 1f + t * t * (2.7f * t + 1.7f)
        val size = pop * (1f - 0.14f * press)
        canvas.scale(size, size, c, c)

        colours(c)
        val breath = sin(time * 2.2f)

        // Halo
        paint.style = Paint.Style.FILL
        paint.shader = glow
        paint.alpha = (150 + 40 * breath + 60 * voice).toInt().coerceIn(0, 255)
        canvas.drawCircle(c, c, 40 * dp, paint)

        // Listening: sound rings travel outwards and two liquid layers follow the voice.
        if (mix > 0.01f) {
            paint.shader = ring
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f * dp
            for (i in 0..2) {
                val p = (time * 0.7f + i / 3f) % 1f
                paint.alpha = (190 * (1f - p) * mix).toInt()
                canvas.drawCircle(c, c, (26 + 13 * p) * dp, paint)
            }
            paint.style = Paint.Style.FILL
            paint.alpha = (80 * mix).toInt()
            blob(canvas, c, (28 + 7 * voice) * dp, (1.5f + 3.5f * voice) * dp, time * 3f)
            paint.alpha = (130 * mix).toInt()
            blob(canvas, c, (26.5f + 5 * voice) * dp, (1f + 3f * voice) * dp, -time * 4f)
        }

        // Core: coloured glass with a highlight
        val core = (24 + 0.6f * breath + 2f * voice * mix) * dp
        paint.shader = liquid
        paint.alpha = 255
        canvas.drawCircle(c, c, core, paint)
        paint.shader = null
        paint.color = 0x2EFFFFFF
        canvas.drawOval(c - core * 0.62f, c - core * 0.86f, c + core * 0.62f, c - core * 0.18f, paint)

        // Turning light ring
        turn.setRotate(angle, c, c)
        ring?.setLocalMatrix(turn)
        paint.shader = ring
        paint.alpha = 255
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f * dp
        canvas.drawCircle(c, c, core + 1.5f * dp, paint)
        paint.style = Paint.Style.FILL

        // Two sparks orbit while idle
        paint.shader = null
        for (i in 0..1) {
            val a = time * (1.1f + 0.5f * i) + i * PI.toFloat()
            paint.color = -1
            paint.alpha = ((150 + 100 * sin(time * 3f + i * 2f)) * (1f - mix)).toInt().coerceIn(0, 255)
            val far = core + (6 + 2 * i) * dp
            canvas.drawCircle(c + far * cos(a), c + far * sin(a), (2f - 0.5f * i) * dp, paint)
        }

        // The mic shrinks away as the equaliser grows in.
        if (mix < 0.99f) {
            val half = (13 * dp * (1f - 0.5f * mix)).toInt()
            val mid = c.toInt()
            mic.setBounds(mid - half, mid - half, mid + half, mid + half)
            mic.alpha = (255 * (1f - mix)).toInt()
            mic.draw(canvas)
        }
        if (mix > 0.01f) {
            paint.color = -1
            paint.alpha = (255 * mix).toInt()
            for (i in -2..2) {
                val wave = 0.5f + 0.5f * sin(time * 9f + i * 1.3f)
                val tall = (2.5f + (2f + 9f * voice) * wave * (1f - 0.18f * abs(i))) * dp * mix
                val x = c + i * 6 * dp
                canvas.drawRoundRect(x - 1.8f * dp, c - tall, x + 1.8f * dp, c + tall, 2 * dp, 2 * dp, paint)
            }
        }

        // Next frame: full rate when something is happening, about 30 fps when idle to save battery.
        // A hidden view is not drawn, so the loop stops by itself.
        if (moving) {
            val busy = recording || touching || mix > 0.01f || abs(press) > 0.01f ||
                SystemClock.uptimeMillis() - shownAt < 500
            if (busy) postInvalidateOnAnimation() else postInvalidateDelayed(33)
        }
    }

    private fun step(moving: Boolean) {
        val now = SystemClock.uptimeMillis()
        val dt = if (last == 0L) 0.016f else min(0.05f, (now - last) / 1000f)
        last = now
        val target = if (recording) 1f else 0f
        if (!moving) {
            mix = target
            voice = if (recording) level else 0f
            press = 0f
            return
        }
        time += dt
        angle = (angle + dt * (70 + 130 * mix)) % 360
        mix += (target - mix) * (1f - exp(-10f * dt))
        voice += ((if (recording) level else 0f) - voice) * (1f - exp(-18f * dt))
        // A spring, so letting go bounces.
        speed += (((if (touching) 1f else 0f) - press) * 420f - speed * 18f) * dt
        press += speed * dt
    }

    private fun colours(c: Float) {
        val step = (mix * 20).toInt()
        val key = "$accent/$step"
        if (key == colourKey) return
        colourKey = key
        val palette = Palette.of(accent)
        val f = step / 20f
        val first = blend(palette.main.toInt(), 0xFFFF4D6D.toInt(), f)
        val second = blend(palette.second.toInt(), 0xFFFFB454.toInt(), f)
        val end = blend(palette.buttonEnd.toInt(), 0xFFB5179E.toInt(), f)
        ring = SweepGradient(c, c, intArrayOf(first, second, -1, end, first), floatArrayOf(0f, 0.3f, 0.45f, 0.7f, 1f))
        glow = RadialGradient(c, c, 40 * dp, intArrayOf(first, first, first and 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        liquid = RadialGradient(c - 10 * dp, c - 12 * dp, 44 * dp, first, end, Shader.TileMode.CLAMP)
    }

    private fun blend(a: Int, b: Int, f: Float): Int {
        fun channel(shift: Int): Int {
            val from = a shr shift and 0xFF
            return (from + ((b shr shift and 0xFF) - from) * f).toInt() shl shift
        }
        return channel(24) or channel(16) or channel(8) or channel(0)
    }

    private fun blob(canvas: Canvas, c: Float, radius: Float, wobble: Float, phase: Float) {
        path.rewind()
        for (i in 0 until 60) {
            val a = i * (2f * PI.toFloat() / 60)
            val r = radius + wobble * (sin(3 * a + phase) + 0.6f * sin(5 * a - phase * 1.4f)) / 1.6f
            val x = c + r * cos(a)
            val y = c + r * sin(a)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    // The window moves under the finger, so positions are tracked in screen coordinates.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                dragging = false
                touching = true
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (dragging || abs(dx) > slop || abs(dy) > slop) {
                    dragging = true
                    onDrag(dx.toInt(), dy.toInt())
                    downX += dx.toInt()
                    downY += dy.toInt()
                }
            }
            MotionEvent.ACTION_UP -> {
                touching = false
                invalidate()
                if (dragging) onDrop() else performClick()
            }
            MotionEvent.ACTION_CANCEL -> {
                touching = false
                invalidate()
            }
        }
        return true
    }

    private companion object {
        const val SIDE = 80 // dp
    }
}
