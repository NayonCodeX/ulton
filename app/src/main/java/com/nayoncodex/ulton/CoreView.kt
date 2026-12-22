package com.nayoncodex.ulton

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.PowerManager
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class CoreState { IDLE, LISTENING, THINKING, SPEAKING }

class CoreView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var accent: Int = Color.rgb(0, 229, 255)
    var accentLight: Int = Color.rgb(165, 243, 255)
    var state: CoreState = CoreState.IDLE
        set(value) {
            field = value
            contentDescription = when (value) {
                CoreState.IDLE -> "Ulton Core, প্রস্তুত"
                CoreState.LISTENING -> "Ulton Core, শুনছে"
                CoreState.THINKING -> "Ulton Core, ভাবছে"
                CoreState.SPEAKING -> "Ulton Core, বলছে"
            }
            if (animating) invalidate()
        }
    private var angle = 0f
    private var pulse = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arcRect = RectF()
    private val segRect = RectF()
    private var animating = false

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        contentDescription = "Ulton Core, প্রস্তুত"
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animating = true
        invalidate()
    }

    override fun onDetachedFromWindow() {
        animating = false
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: android.view.View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        animating = visibility == VISIBLE && isShown
        if (animating) invalidate()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        animating = visibility == VISIBLE
        if (animating) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f * 0.92f
        val speed = when (state) {
            CoreState.IDLE -> 0.35f
            CoreState.LISTENING -> 1.4f
            CoreState.THINKING -> 2.6f
            CoreState.SPEAKING -> 1.0f
        }
        angle = (angle + speed) % 360f
        pulse += 0.09f
        val pulseAmp = when (state) {
            CoreState.IDLE -> 0.015f
            CoreState.LISTENING -> 0.05f
            CoreState.THINKING -> 0.03f
            CoreState.SPEAKING -> 0.07f
        }
        val pr = r * (1f + pulseAmp * sin(pulse.toDouble()).toFloat())

        // glow
        paint.style = Paint.Style.FILL
        for (i in 6 downTo 1) {
            paint.color = accent
            paint.alpha = 10
            canvas.drawCircle(cx, cy, pr * (0.45f + i * 0.09f), paint)
        }
        paint.alpha = 255

        // outer ticks
        paint.style = Paint.Style.STROKE
        paint.color = accent
        paint.strokeWidth = r * 0.012f
        for (i in 0 until 72) {
            val a = Math.toRadians((i * 5 + angle * 0.4f).toDouble())
            val r1 = pr * 0.94f
            val r2 = pr * (if (i % 6 == 0) 1.0f else 0.97f)
            canvas.drawLine(
                cx + r1 * cos(a).toFloat(), cy + r1 * sin(a).toFloat(),
                cx + r2 * cos(a).toFloat(), cy + r2 * sin(a).toFloat(), paint
            )
        }
        // thin ring
        paint.strokeWidth = r * 0.014f
        canvas.drawCircle(cx, cy, pr * 0.905f, paint)
        // thick arcs rotating
        paint.strokeWidth = r * 0.075f
        paint.strokeCap = Paint.Cap.ROUND
        arcRect.set(cx - pr * 0.79f, cy - pr * 0.79f, cx + pr * 0.79f, cy + pr * 0.79f)
        canvas.drawArc(arcRect, angle - 55f, 170f, false, paint)
        canvas.drawArc(arcRect, angle + 135f, 170f, false, paint)
        // light ring
        paint.color = accentLight
        paint.strokeWidth = r * 0.016f
        canvas.drawCircle(cx, cy, pr * 0.665f, paint)
        // segmented ring counter-rotating
        paint.color = accent
        paint.strokeWidth = r * 0.07f
        paint.strokeCap = Paint.Cap.BUTT
        segRect.set(cx - pr * 0.56f, cy - pr * 0.56f, cx + pr * 0.56f, cy + pr * 0.56f)
        for (i in 0 until 20) {
            canvas.drawArc(segRect, -angle * 1.6f + i * 18f + 3f, 11f, false, paint)
        }
        // orbit dots
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        for (i in ORBIT_DEG.indices) {
            val deg = ORBIT_DEG[i]; val rr = ORBIT_R[i]; val sz = ORBIT_S[i]
            val a = Math.toRadians((deg + angle).toDouble())
            canvas.drawCircle(
                cx + pr * rr * cos(a).toFloat(), cy + pr * rr * sin(a).toFloat(), r * sz, paint
            )
        }
        // bright core with U
        paint.color = Color.rgb(240, 253, 255)
        canvas.drawCircle(cx, cy, pr * 0.40f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = accent
        paint.strokeWidth = r * 0.018f
        canvas.drawCircle(cx, cy, pr * 0.40f, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(3, 60, 105)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = pr * 0.55f
        paint.isFakeBoldText = true
        val fm = paint.fontMetrics
        canvas.drawText("U", cx, cy - (fm.ascent + fm.descent) / 2f, paint)
        paint.isFakeBoldText = false

        if (animating && isShown) {
            val saver = try {
                (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
            } catch (e: Exception) { false }
            val delay = when {
                saver -> 200L
                state == CoreState.IDLE -> 66L
                else -> 33L
            }
            postInvalidateDelayed(delay)
        }
    }

    companion object {
        private val ORBIT_DEG = floatArrayOf(-35f, 155f, 75f)
        private val ORBIT_R = floatArrayOf(0.97f, 0.97f, 0.905f)
        private val ORBIT_S = floatArrayOf(0.032f, 0.026f, 0.022f)
    }
}

class WaveformView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {
    var accent: Int = Color.rgb(0, 229, 255)
    var active: Boolean = false
        set(value) {
            field = value
            contentDescription = if (value) "ভয়েস ওয়েভফর্ম, সক্রিয়" else "ভয়েস ওয়েভফর্ম"
            invalidate()
        }
    private var attached = false

    init { contentDescription = "ভয়েস ওয়েভফর্ম" }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        invalidate()
    }

    override fun onDetachedFromWindow() {
        attached = false
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) invalidate()
    }
    private var t = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        t += 0.22f
        val bars = 36
        val gap = width.toFloat() / bars
        paint.color = accent
        paint.strokeWidth = gap * 0.42f
        val cy = height / 2f
        for (i in 0 until bars) {
            val env = sin(Math.PI * i / (bars - 1)).toFloat()
            val amp = if (active) {
                (0.25f + 0.75f * kotlin.math.abs(sin(t + i * 0.55f))) * env
            } else 0.10f * env
            val h = maxOf(3f, amp * height * 0.46f)
            val x = gap * i + gap / 2f
            canvas.drawLine(x, cy - h, x, cy + h, paint)
        }
        if (attached && isShown && active) postInvalidateDelayed(50)
    }
}
