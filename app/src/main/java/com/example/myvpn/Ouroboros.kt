package com.example.myvpn

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Engraving-style white serpent that crawls around the power button, mouth open, about to bite
 * its own tail. Pale body with a black diamond scale lattice and outline, a head with fangs,
 * an eye and a flicking forked tongue. Drawn entirely with paths, no image assets.
 */
class OuroborosOverlay(context: Context, private val fast: Boolean = false) : View(context) {
    private val d = context.resources.displayMetrics.density
    private val twoPi = (2.0 * Math.PI).toFloat()
    private val halfPi = (Math.PI / 2.0).toFloat()
    private val n = 160
    private val rows = 84

    private fun fillPaint(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = c }
    private fun strokePaint(c: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = c
        strokeWidth = w
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private val ink = Color.rgb(8, 10, 16)
    private val fill = fillPaint(Color.rgb(234, 237, 243))
    private val black = fillPaint(Color.rgb(5, 6, 10))
    private val eyeShine = fillPaint(Color.WHITE)
    private val outline = strokePaint(ink, d * 1.3f)
    private val lattice = strokePaint(Color.argb(205, 8, 10, 16), d * 0.9f)
    private val glow = strokePaint(Color.WHITE, d * 4f).apply { alpha = 34 }
    private val halo = strokePaint(Color.WHITE, d * 24f).apply { alpha = 9 }
    private val tongue = strokePaint(Color.rgb(246, 247, 250), d * 1.5f)

    private val bodyPath = Path()
    private val mouth = Path()
    private val lower = Path()
    private val upper = Path()
    private val fang1 = Path()
    private val fang2 = Path()
    private val latBuf = FloatArray(rows * 8)
    private val tmp = FloatArray(2)
    private val headLat = FloatArray(23 * 8)

    init {
        // diagonal scale lines across the skull, in head-local coordinates
        var i = 0
        for (k in -8..14) {
            val x0 = (-18f + k * 3.4f) * d
            headLat[i++] = x0; headLat[i++] = -13f * d; headLat[i++] = x0 + 12f * d; headLat[i++] = 8f * d
            headLat[i++] = x0 + 12f * d; headLat[i++] = -13f * d; headLat[i++] = x0; headLat[i++] = 8f * d
        }
    }

    private var phase = 0f
    private var wave = 0f
    private var lastFrame = 0L
    private val choreographer by lazy { Choreographer.getInstance() }
    private val callback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow || visibility != VISIBLE) return
            val dt = if (lastFrame == 0L) 0f else ((frameTimeNanos - lastFrame) / 1e9f).coerceIn(0f, .05f)
            lastFrame = frameTimeNanos
            phase = (phase + dt * (if (fast) 54f else 26f)) % 360f
            wave += dt * 3.2f
            invalidate()
            choreographer.postFrameCallback(this)
        }
    }

    private fun radiusAt(s: Float, base: Float): Float =
        base + d * 1.2f * sin(s * 12.566f - wave) * (0.3f + 0.7f * s)

    private fun halfW(s: Float): Float {
        val a = (s / 0.5f).coerceIn(0f, 1f)
        val taper = a * a * (3f - 2f * a)
        val neck = ((s - 0.84f) / 0.16f).coerceIn(0f, 1f)
        return d * (0.6f + 6.8f * taper) * (1f - 0.12f * neck)
    }

    private fun put(buf: FloatArray, idx: Int, s: Float, lat: Float, cx: Float, cy: Float, base: Float, start: Float, sweep: Float) {
        val a = start + sweep * s
        val r = radiusAt(s, base) + lat * halfW(s)
        buf[idx] = cx + cos(a) * r
        buf[idx + 1] = cy + sin(a) * r
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val base = 101f * d
        // The snout stops ~6dp short of the tail tip: the snake is about to bite.
        val sweep = twoPi - (34f * d) / base
        val start = Math.toRadians(phase.toDouble()).toFloat()

        canvas.drawCircle(cx, cy, base, halo)

        // body outline polygon: outer edge tail -> head, inner edge head -> tail
        bodyPath.reset()
        for (i in 0..n) {
            val s = i / n.toFloat()
            put(tmp, 0, s, 1f, cx, cy, base, start, sweep)
            if (i == 0) bodyPath.moveTo(tmp[0], tmp[1]) else bodyPath.lineTo(tmp[0], tmp[1])
        }
        for (i in n downTo 0) {
            val s = i / n.toFloat()
            put(tmp, 0, s, -1f, cx, cy, base, start, sweep)
            bodyPath.lineTo(tmp[0], tmp[1])
        }
        bodyPath.close()
        canvas.drawPath(bodyPath, glow)
        canvas.drawPath(bodyPath, fill)

        // diamond scale lattice: two diagonals per row, crossing the body
        var k = 0
        val s0min = 0.02f
        val s1max = 0.965f
        for (row in 0 until rows) {
            val a0 = s0min + (s1max - s0min) * row / rows
            val a1 = s0min + (s1max - s0min) * (row + 1) / rows
            put(latBuf, k, a0, -0.92f, cx, cy, base, start, sweep)
            put(latBuf, k + 2, a1, 0.92f, cx, cy, base, start, sweep)
            k += 4
            put(latBuf, k, a0, 0.92f, cx, cy, base, start, sweep)
            put(latBuf, k + 2, a1, -0.92f, cx, cy, base, start, sweep)
            k += 4
        }
        canvas.drawLines(latBuf, 0, k, lattice)
        canvas.drawPath(bodyPath, outline)

        // head, local coordinates: +x is the direction of travel, -y is the outside of the ring
        put(tmp, 0, 1f, 0f, cx, cy, base, start, sweep)
        val u = d
        canvas.save()
        canvas.translate(tmp[0], tmp[1])
        canvas.rotate(Math.toDegrees((start + sweep + halfPi).toDouble()).toFloat())

        // open mouth
        mouth.reset()
        mouth.moveTo(0f, -2.5f * u)
        mouth.lineTo(26f * u, -3.6f * u)
        mouth.lineTo(23.5f * u, 11f * u)
        mouth.lineTo(0f, 3f * u)
        mouth.close()
        canvas.drawPath(mouth, black)

        // lower jaw
        lower.reset()
        lower.moveTo(-10f * u, 7f * u)
        lower.cubicTo(-2f * u, 11.5f * u, 12f * u, 13.6f * u, 24f * u, 13.2f * u)
        lower.quadTo(27.4f * u, 12.4f * u, 25.5f * u, 10f * u)
        lower.lineTo(2f * u, 3f * u)
        lower.lineTo(-5f * u, 3.8f * u)
        lower.close()
        canvas.drawPath(lower, fill)
        canvas.drawPath(lower, outline)

        // skull and upper jaw, with scale lattice clipped to it
        upper.reset()
        upper.moveTo(-17f * u, -6.5f * u)
        upper.cubicTo(-12f * u, -9f * u, -7f * u, -10.5f * u, 0f, -10.5f * u)
        upper.cubicTo(8f * u, -10.5f * u, 16f * u, -8.6f * u, 26f * u, -5.2f * u)
        upper.quadTo(29f * u, -3.9f * u, 26.4f * u, -2.7f * u)
        upper.lineTo(2f * u, -2.2f * u)
        upper.lineTo(-6f * u, 1.5f * u)
        upper.cubicTo(-10f * u, 4f * u, -14f * u, 5.5f * u, -17f * u, 6.5f * u)
        upper.close()
        canvas.drawPath(upper, fill)
        canvas.save()
        canvas.clipPath(upper)
        canvas.drawLines(headLat, lattice)
        canvas.restore()
        canvas.drawPath(upper, outline)

        // fangs
        fang1.reset()
        fang1.moveTo(18.6f * u, -2.9f * u)
        fang1.lineTo(21.2f * u, 5.4f * u)
        fang1.lineTo(22.6f * u, -3.1f * u)
        fang1.close()
        fang2.reset()
        fang2.moveTo(10f * u, -2.6f * u)
        fang2.lineTo(12.1f * u, 3.2f * u)
        fang2.lineTo(13.4f * u, -2.7f * u)
        fang2.close()
        canvas.drawPath(fang1, fill)
        canvas.drawPath(fang1, outline)
        canvas.drawPath(fang2, fill)
        canvas.drawPath(fang2, outline)

        // eye, brow, nostril
        canvas.drawLine(0f, -8.6f * u, 9.5f * u, -7.6f * u, outline)
        canvas.drawCircle(5f * u, -6.2f * u, 2.2f * u, black)
        canvas.drawCircle(4.3f * u, -6.9f * u, 0.7f * u, eyeShine)
        canvas.drawCircle(23f * u, -4.6f * u, 0.6f * u, black)

        // forked tongue flicking toward the tail
        val ext = max(0f, sin(wave * 1.6f))
        val x1 = (24f + ext * 11f) * u
        canvas.drawLine(7f * u, 1.6f * u, x1, 5.2f * u, tongue)
        canvas.drawLine(x1, 5.2f * u, x1 + 5f * u, 2.6f * u, tongue)
        canvas.drawLine(x1, 5.2f * u, x1 + 5f * u, 7.8f * u, tongue)

        canvas.restore()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isClickable = false
        isFocusable = false
        choreographer.postFrameCallback(callback)
    }

    override fun onDetachedFromWindow() {
        choreographer.removeFrameCallback(callback)
        lastFrame = 0L
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent?) = false
}
