package ir.voxly.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import ir.voxly.app.R
import ir.voxly.app.data.Palette
import kotlin.math.abs

/** The floating microphone: tap to start or stop, drag to move. */
class MicBubble(context: Context, private val onDrag: (dx: Int, dy: Int) -> Unit) : View(context) {
    var recording = false
        set(value) {
            field = value
            contentDescription = if (value) "Stop dictation" else "Start dictation"
            invalidate()
        }
    var level = 0f
        set(value) {
            field = value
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

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mic = context.getDrawable(R.drawable.ic_mic)!!
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var dragging = false

    init {
        contentDescription = "Start dictation"
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = (80 * dp * scale).toInt()
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        val side = 80 * dp // drawn at this size, then scaled
        canvas.scale(width / side, height / side)
        val c = side / 2f
        val palette = Palette.of(accent)
        paint.color = if (recording) 0xFFFF5A5F.toInt() else palette.main.toInt()
        paint.shader = null
        if (recording) {
            paint.alpha = 70
            canvas.drawCircle(c, c, (28 + 12 * level) * dp, paint)
            paint.alpha = 255
        }
        val end = if (recording) 0xFFC2307A.toInt() else palette.buttonEnd.toInt()
        paint.shader = LinearGradient(0f, 0f, side, side, paint.color, end, Shader.TileMode.CLAMP)
        canvas.drawCircle(c, c, 28 * dp, paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * dp
        paint.color = palette.second.toInt()
        canvas.drawCircle(c, c, 28 * dp, paint)
        paint.style = Paint.Style.FILL
        if (recording) {
            paint.color = 0xFFFFFFFF.toInt()
            val half = 9 * dp
            canvas.drawRoundRect(c - half, c - half, c + half, c + half, 3 * dp, 3 * dp, paint)
        } else {
            val half = (14 * dp).toInt()
            val mid = c.toInt()
            mic.setBounds(mid - half, mid - half, mid + half, mid + half)
            mic.draw(canvas)
        }
    }

    // The window moves under the finger, so positions are tracked in screen coordinates.
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                dragging = false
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
            MotionEvent.ACTION_UP -> if (!dragging) performClick()
        }
        return true
    }
}
