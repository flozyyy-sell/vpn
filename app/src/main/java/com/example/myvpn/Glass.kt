package com.example.myvpn

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View

/**
 * Frosted "liquid glass" panel, like the reference: the blurred scene behind it shows through,
 * lightened by a white veil, with a thin bright rim (strongest top-left and bottom-right)
 * and a faint inner edge. No glare, no gloss.
 *
 * Layers (bottom to top): blurred backdrop (see [GlassBackdrop]), white veil, tint,
 * inner edge, rim. Accent-filled controls ([strong]) also get a soft top sheen.
 */
class GlassDrawable(
    private val tint: Int,
    private val radius: Float,
    private val oval: Boolean,
    private val ring: Int,
    private val density: Float,
    private val strong: Boolean,
    private val useBackdrop: Boolean = true
) : Drawable() {
    private val backPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        isFilterBitmap = true
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.15f) })
    }
    private val wash = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(if (strong) 0 else 44, 255, 255, 255) }
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val outer = RectF()
    private val inner = RectF()
    private val ringRect = RectF()
    private val backM = Matrix()
    private val loc = IntArray(2)
    private var backShader: BitmapShader? = null
    private var backBitmap: Bitmap? = null
    private var corner = 0f

    private fun mix(c: Int, to: Int, f: Float): Int = Color.argb(
        Color.alpha(c),
        (Color.red(c) + (Color.red(to) - Color.red(c)) * f).toInt(),
        (Color.green(c) + (Color.green(to) - Color.green(c)) * f).toInt(),
        (Color.blue(c) + (Color.blue(to) - Color.blue(c)) * f).toInt()
    )

    override fun onBoundsChange(b: Rect) {
        super.onBoundsChange(b)
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val l = b.left.toFloat()
        val t = b.top.toFloat()
        val r = b.right.toFloat()
        val bt = b.bottom.toFloat()
        val sw = density * 1.2f
        corner = minOf(radius, minOf(w, h) / 2f)
        outer.set(l + sw / 2f, t + sw / 2f, r - sw / 2f, bt - sw / 2f)
        inner.set(l + sw * 2.2f, t + sw * 2.2f, r - sw * 2.2f, bt - sw * 2.2f)
        ringRect.set(l + density, t + density, r - density, bt - density)

        body.shader = LinearGradient(
            0f, t, 0f, bt,
            mix(tint, Color.WHITE, 0.10f), tint,
            Shader.TileMode.CLAMP
        )
        if (strong) {
            sheen.shader = LinearGradient(
                0f, t, 0f, t + h * 0.55f,
                Color.argb(70, 255, 255, 255), Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }
        // faint inner edge: the glass looks thick at its border
        edge.strokeWidth = sw * 2.4f
        edge.shader = LinearGradient(
            l, t, r, bt,
            intArrayOf(
                Color.argb(90, 255, 255, 255), Color.argb(34, 255, 255, 255),
                Color.argb(34, 255, 255, 255), Color.argb(70, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.35f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        // thin rim around the whole panel, strongest top-left and bottom-right
        rim.strokeWidth = sw
        rim.shader = LinearGradient(
            l, t, r, bt,
            intArrayOf(
                Color.argb(235, 255, 255, 255), Color.argb(110, 255, 255, 255),
                Color.argb(110, 255, 255, 255), Color.argb(195, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.3f, 0.7f, 1f),
            Shader.TileMode.CLAMP
        )
        if (ring != 0) {
            ringPaint.color = ring
            ringPaint.strokeWidth = density * (if (Color.alpha(ring) == 255) 2f else 1f)
        }
    }

    private fun shape(c: Canvas, r: RectF, p: Paint) {
        if (oval) {
            c.drawOval(r, p)
        } else {
            val cr = minOf(corner, minOf(r.width(), r.height()) / 2f)
            c.drawRoundRect(r, cr, cr, p)
        }
    }

    /** Frosted glass: the blurred scene that sits behind the UI, cropped to where this surface is on screen. */
    private fun drawBackdrop(canvas: Canvas) {
        if (!useBackdrop) return
        val bmp = GlassBackdrop.bitmap ?: return
        val v = callback as? View ?: return
        if (backBitmap !== bmp) {
            val s = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            backShader = s
            backBitmap = bmp
            backPaint.shader = s
        }
        v.getLocationInWindow(loc)
        backM.setScale(GlassBackdrop.w / bmp.width.toFloat(), GlassBackdrop.h / bmp.height.toFloat())
        backM.postTranslate((GlassBackdrop.ox - loc[0]).toFloat(), (GlassBackdrop.oy - loc[1]).toFloat())
        backShader?.setLocalMatrix(backM)
        shape(canvas, outer, backPaint)
    }

    override fun draw(canvas: Canvas) {
        if (outer.isEmpty()) return
        drawBackdrop(canvas)
        shape(canvas, outer, wash)
        shape(canvas, outer, body)
        if (strong) shape(canvas, outer, sheen)
        shape(canvas, inner, edge)
        shape(canvas, outer, rim)
        if (ring != 0) shape(canvas, ringRect, ringPaint)
    }

    /** Shared by the drawable itself and by the blur wrapper that clips to the same shape. */
    fun outlineFor(w: Int, h: Int, outline: Outline) {
        if (oval) {
            outline.setOval(0, 0, w, h)
        } else {
            outline.setRoundRect(0, 0, w, h, minOf(radius, minOf(w, h) / 2f))
        }
    }

    override fun getOutline(outline: Outline) {
        outlineFor(bounds.width(), bounds.height(), outline)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Kept for compatibility, no longer used by the main screen (see BlobOverlay). */
class OrbOverlay(context: Context, private val color: Int, private val color2: Int = color) : View(context) {
    private val p1 = Paint(Paint.ANTI_ALIAS_FLAG)
    private val p2 = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        p1.shader = RadialGradient(
            w * 0.95f, h * 0.10f, w * 0.95f,
            Color.argb(74, Color.red(color), Color.green(color), Color.blue(color)),
            Color.argb(0, Color.red(color), Color.green(color), Color.blue(color)),
            Shader.TileMode.CLAMP
        )
        p2.shader = RadialGradient(
            w * 0.02f, h * 0.64f, w * 0.85f,
            Color.argb(52, Color.red(color2), Color.green(color2), Color.blue(color2)),
            Color.argb(0, Color.red(color2), Color.green(color2), Color.blue(color2)),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p1)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p2)
    }
}
