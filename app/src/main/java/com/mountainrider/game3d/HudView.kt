package com.mountainrider.game3d

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.min

/** On-screen controls and dashboard drawn over the 3D view. Touch is multi-finger. */
class HudView(ctx: Context) : View(ctx) {

    private class Btn(
        val x0: Float,
        val x1: Float,
        val y0: Float,
        val y1: Float,
        val label: String,
        val bit: Int,
        val action: Int
    )

    // Held controls: active while a finger is on them.
    private val holds = listOf(
        Btn(0.02f, 0.20f, 0.60f, 0.92f, "Steer Left", Input.STEER_L, 0),
        Btn(0.22f, 0.40f, 0.60f, 0.92f, "Steer Right", Input.STEER_R, 0),
        Btn(0.02f, 0.20f, 0.36f, 0.56f, "Horn", Input.HORN, 0),
        Btn(0.60f, 0.76f, 0.60f, 0.76f, "Front Brake", Input.FBRAKE, 0),
        Btn(0.60f, 0.76f, 0.78f, 0.94f, "Rear Brake", Input.RBRAKE, 0),
        Btn(0.80f, 0.98f, 0.38f, 0.56f, "Nitro", Input.NITRO, 0),
        Btn(0.80f, 0.98f, 0.58f, 0.94f, "Accelerator", Input.ACCEL, 0)
    )

    // Top bar: each tap fires one action.
    private val tops = listOf(
        Btn(0.40f, 0.51f, 0.02f, 0.14f, "Camera", 0, Session.ACT_CAMERA),
        Btn(0.515f, 0.625f, 0.02f, 0.14f, "Light", 0, Session.ACT_LIGHT),
        Btn(0.63f, 0.74f, 0.02f, 0.14f, "Pause", 0, Session.ACT_PAUSE),
        Btn(0.745f, 0.855f, 0.02f, 0.14f, "Restart", 0, Session.ACT_RESTART),
        Btn(0.87f, 0.98f, 0.02f, 0.14f, "Map", 0, Session.ACT_MAP)
    )

    private val active = HashMap<Int, Btn>()
    private var dp = 1f
    private val rect = RectF()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arcP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    private val tick = object : Runnable {
        override fun run() {
            invalidate()
            postDelayed(this, 50L)
        }
    }

    init {
        setWillNotDraw(false)
        dp = resources.displayMetrics.density
        stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = 1.5f * dp
        stroke.color = Ui.BLUE
        txt.color = Color.WHITE
        txt.textAlign = Paint.Align.CENTER
        txt.typeface = Typeface.DEFAULT_BOLD
        arcP.style = Paint.Style.STROKE
        arcP.strokeWidth = 8f * dp
        arcP.strokeCap = Paint.Cap.ROUND
        linePaint.style = Paint.Style.STROKE
        linePaint.strokeWidth = 2f * dp
        linePaint.color = Ui.TEXT
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        active.clear()
        Session.bits = 0
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = e.actionIndex
                press(e.getPointerId(idx), e.getX(idx) / w, e.getY(idx) / h)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    val pid = e.getPointerId(i)
                    val b = hit(e.getX(i) / w, e.getY(i) / h, holds)
                    if (b == null) active.remove(pid) else active[pid] = b
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                active.remove(e.getPointerId(e.actionIndex))
            }
            MotionEvent.ACTION_CANCEL -> active.clear()
        }
        var bits = 0
        for (b in active.values) bits = bits or b.bit
        Session.bits = bits
        return true
    }

    private fun press(pid: Int, x: Float, y: Float) {
        val t = hit(x, y, tops)
        if (t != null) {
            Session.actions.add(t.action)
            return
        }
        val b = hit(x, y, holds)
        if (b == null) active.remove(pid) else active[pid] = b
    }

    private fun hit(x: Float, y: Float, list: List<Btn>): Btn? {
        for (b in list) {
            if (x >= b.x0 && x <= b.x1 && y >= b.y0 && y <= b.y1) return b
        }
        return null
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w < 1f || h < 1f) return
        val bits = Session.bits
        for (b in tops) drawBtn(c, b, w, h, topOn(b))
        for (b in holds) drawBtn(c, b, w, h, (bits and b.bit) != 0)

        val r = Session.ride ?: return
        drawStats(c, w, h, r)
        drawDial(c, w, h, r)
        if (Session.mapOn) drawMap(c, w, h, r)

        if (r.sCountdown > 0f) {
            txt.textSize = 90f * dp
            txt.color = Ui.ORANGE
            c.drawText(ceil(r.sCountdown).toInt().toString(), w * 0.5f, h * 0.42f, txt)
            txt.color = Color.WHITE
        } else if (r.sGo) {
            txt.textSize = 70f * dp
            txt.color = Ui.ORANGE
            c.drawText("GO!", w * 0.5f, h * 0.42f, txt)
            txt.color = Color.WHITE
        }
        if (r.sOffroad && r.sCountdown <= 0f) {
            txt.textSize = 16f * dp
            txt.color = Ui.ORANGE
            c.drawText("Off road: slow down", w * 0.5f, h * 0.56f, txt)
            txt.color = Color.WHITE
        }
    }

    private fun topOn(b: Btn): Boolean = when (b.action) {
        Session.ACT_LIGHT -> Session.headOn
        Session.ACT_MAP -> Session.mapOn
        Session.ACT_PAUSE -> Session.paused
        else -> false
    }

    private fun drawBtn(c: Canvas, b: Btn, w: Float, h: Float, on: Boolean) {
        rect.set(b.x0 * w, b.y0 * h, b.x1 * w, b.y1 * h)
        val rad = 12f * dp
        fill.style = Paint.Style.FILL
        fill.color = if (on) Ui.ORANGE else Color.argb(160, 20, 28, 51)
        c.drawRoundRect(rect, rad, rad, fill)
        c.drawRoundRect(rect, rad, rad, stroke)
        txt.textSize = 15f * dp
        txt.color = Color.WHITE
        val label = when (b.action) {
            Session.ACT_LIGHT -> if (Session.headOn) "Light On" else "Light Off"
            Session.ACT_MAP -> if (Session.mapOn) "Map On" else "Map Off"
            else -> b.label
        }
        c.drawText(label, rect.centerX(), rect.centerY() + txt.textSize * 0.35f, txt)
    }

    private fun drawStats(c: Canvas, w: Float, h: Float, r: Ride) {
        val x = 12f * dp
        val y0 = h * 0.17f
        txt.textAlign = Paint.Align.LEFT
        txt.textSize = 18f * dp
        txt.color = Color.WHITE
        c.drawText("Distance " + "%.2f km".format(Locale.US, r.sDist / 1000f), x, y0, txt)
        bar(c, x, y0 + 22f * dp, 150f * dp, 10f * dp, r.sFuel / 100f,
            if (r.sFuel < 20f) Color.RED else Color.rgb(90, 220, 120), "Fuel")
        bar(c, x, y0 + 48f * dp, 150f * dp, 10f * dp, r.sNitro / 100f, Ui.BLUE, "Nitro")
        c.drawText("Coins " + r.sCoins, x, y0 + 80f * dp, txt)
        txt.textAlign = Paint.Align.CENTER
    }

    private fun bar(c: Canvas, x: Float, y: Float, len: Float, th: Float, frac: Float, col: Int, label: String) {
        txt.textSize = 12f * dp
        txt.color = Color.WHITE
        txt.textAlign = Paint.Align.LEFT
        c.drawText(label, x, y, txt)
        val top = y + 4f * dp
        rect.set(x, top, x + len, top + th)
        fill.color = Color.argb(140, 20, 28, 51)
        c.drawRoundRect(rect, th / 2f, th / 2f, fill)
        rect.set(x, top, x + len * frac.coerceIn(0f, 1f), top + th)
        if (rect.width() > 0f) {
            fill.color = col
            c.drawRoundRect(rect, th / 2f, th / 2f, fill)
        }
    }

    private fun drawDial(c: Canvas, w: Float, h: Float, r: Ride) {
        val cx = w * 0.5f
        val cy = h * 0.84f
        val rad = min(w * 0.09f, h * 0.16f)
        rect.set(cx - rad, cy - rad, cx + rad, cy + rad)
        fill.style = Paint.Style.FILL
        fill.color = Color.argb(170, 20, 28, 51)
        c.drawOval(rect, fill)
        val inset = 8f * dp
        rect.set(cx - rad + inset, cy - rad + inset, cx + rad - inset, cy + rad - inset)
        arcP.color = Color.argb(60, 255, 255, 255)
        c.drawArc(rect, 135f, 270f, false, arcP)
        val frac = (r.sKmh / r.bike.vmax).coerceIn(0f, 1f)
        arcP.color = Ui.ORANGE
        c.drawArc(rect, 135f, 270f * frac, false, arcP)
        txt.textAlign = Paint.Align.CENTER
        txt.color = Color.WHITE
        txt.textSize = rad * 0.45f
        c.drawText(r.sKmh.toInt().toString(), cx, cy + rad * 0.1f, txt)
        txt.textSize = 12f * dp
        c.drawText("km/h", cx, cy + rad * 0.5f, txt)
        c.drawText("Gear " + r.sGear, cx, cy - rad * 0.45f, txt)
    }

    private fun drawMap(c: Canvas, w: Float, h: Float, r: Ride) {
        val size = 80f * dp
        val mx0 = w - 12f * dp - size
        val my0 = h * 0.17f
        rect.set(mx0, my0, mx0 + size, my0 + size)
        fill.style = Paint.Style.FILL
        fill.color = Color.argb(150, 20, 28, 51)
        c.drawRoundRect(rect, 8f * dp, 8f * dp, fill)
        c.save()
        c.clipRect(rect)
        val s = size / 120f
        val cx = mx0 + size / 2f
        val cy = my0 + size / 2f
        path.reset()
        var z = r.pz - 60f
        var first = true
        while (z <= r.pz + 60f) {
            val px = cx + (Terrain.roadX(z) - r.px) * s
            val py = cy - (z - r.pz) * s
            if (first) {
                path.moveTo(px, py)
                first = false
            } else {
                path.lineTo(px, py)
            }
            z += 3f
        }
        c.drawPath(path, linePaint)
        fill.color = Ui.BLUE
        c.drawCircle(cx, cy, 4f * dp, fill)
        c.restore()
    }
}
