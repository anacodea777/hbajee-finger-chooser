package com.hbajee.chooser

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.max
import kotlin.math.sin

/**
 * Full-screen touch area. Every finger gets a coloured, pulsing circle. When the set of
 * fingers has not changed for [TOTAL_MS], one finger is picked (or the fingers are split
 * into teams). Uses only plain circles and lines so it stays smooth on low-end phones.
 */
class ChooserView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    enum class Mode { SINGLE, TEAMS }

    private enum class Phase { IDLE, SETTLING, COUNTDOWN, RESULT }

    private class Finger(val id: Int, var x: Float, var y: Float, val color: Int, val born: Long) {
        var down = true
        var team = -1
        var winner = false
        var goneAt = 0L
    }

    var mode = Mode.SINGLE
        set(value) {
            if (field != value) { field = value; reset() }
        }

    var teamCount = 2
        set(value) {
            val v = value.coerceIn(2, MAX_TEAMS)
            if (field != v) { field = v; reset() }
        }

    /** Debug screenshots only: pins the countdown clock at this many milliseconds. */
    var frozenElapsed: Long? = null

    private val fingers = LinkedHashMap<Int, Finger>()
    private val fading = ArrayList<Finger>()
    private var phase = Phase.IDLE
    private var stableSince = 0L
    private var resultAt = 0L
    private var digit = 0
    private var progress = 0f

    private val dp = resources.displayMetrics.density
    private val sp = resources.displayMetrics.scaledDensity
    private val baseRadius = 46 * dp

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dashed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3 * dp
        color = 0xFFE6A8FF.toInt()
        pathEffect = DashPathEffect(floatArrayOf(10 * dp, 8 * dp), 0f)
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
    }
    private val glow = Paint()
    private val arc = RectF()
    private val layouts = HashMap<String, StaticLayout>()

    private val minFingers get() = if (mode == Mode.TEAMS) teamCount + 1 else 2

    // ---- Public API ---------------------------------------------------------

    fun reset() {
        fingers.clear()
        fading.clear()
        phase = Phase.IDLE
        invalidate()
    }

    /** Adds a finger that is not backed by a real touch (used by debug screenshots). */
    fun addFinger(id: Int, x: Float, y: Float) {
        fingerDown(id, x, y)
        invalidate()
    }

    // ---- Touch --------------------------------------------------------------

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                fingerDown(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> {
                if (phase != Phase.RESULT) {
                    for (i in 0 until e.pointerCount) {
                        fingers[e.getPointerId(i)]?.let { it.x = e.getX(i); it.y = e.getY(i) }
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP ->
                fingerUp(e.getPointerId(e.actionIndex))
            MotionEvent.ACTION_CANCEL ->
                if (phase == Phase.RESULT) fingers.values.forEach { it.down = false } else reset()
        }
        invalidate()
        return true
    }

    private fun fingerDown(id: Int, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        if (phase == Phase.RESULT) {
            // Keep the result on screen until everybody has let go.
            if (fingers.values.any { it.down }) return
            fingers.clear()
            phase = Phase.IDLE
        }
        if (fingers.size >= MAX_FINGERS) return
        fingers[id] = Finger(id, x, y, nextColor(), now)
        haptic(HapticFeedbackConstants.VIRTUAL_KEY)
        onFingersChanged(now)
    }

    private fun fingerUp(id: Int) {
        val f = fingers[id] ?: return
        val now = SystemClock.uptimeMillis()
        if (phase == Phase.RESULT) {
            f.down = false
            return
        }
        fingers.remove(id)
        f.goneAt = now
        fading += f
        onFingersChanged(now)
    }

    private fun onFingersChanged(now: Long) {
        stableSince = now
        digit = 0
        progress = 0f
        phase = if (fingers.size >= minFingers) Phase.SETTLING else Phase.IDLE
    }

    private fun nextColor(): Int {
        val used = fingers.values.map { it.color }.toSet()
        return PALETTE.firstOrNull { it !in used } ?: PALETTE[fingers.size % PALETTE.size]
    }

    private fun haptic(type: Int) {
        performHapticFeedback(type)
    }

    // ---- Game clock ---------------------------------------------------------

    private fun update(now: Long) {
        fading.removeAll { now - it.goneAt > FADE_MS }
        if (phase != Phase.SETTLING && phase != Phase.COUNTDOWN) return
        val elapsed = frozenElapsed ?: (now - stableSince)
        progress = (elapsed / TOTAL_MS.toFloat()).coerceIn(0f, 1f)
        if (elapsed >= TOTAL_MS) {
            pick(now)
            return
        }
        if (elapsed >= SETTLE_MS) {
            phase = Phase.COUNTDOWN
            val d = 3 - ((elapsed - SETTLE_MS) / STEP_MS).toInt()
            if (d != digit) {
                digit = d
                haptic(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        }
    }

    private fun pick(now: Long) {
        phase = Phase.RESULT
        resultAt = now
        val shuffled = fingers.values.shuffled()
        if (mode == Mode.SINGLE) {
            shuffled.first().winner = true
        } else {
            // Round-robin over a shuffled list gives random, balanced teams.
            shuffled.forEachIndexed { i, f -> f.team = i % teamCount }
        }
        haptic(
            if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
            else HapticFeedbackConstants.LONG_PRESS
        )
    }

    // ---- Drawing ------------------------------------------------------------

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        glow.shader = RadialGradient(
            w / 2f, h * 0.5f, max(w, h) * 0.6f,
            intArrayOf(0x552A0E5A, 0x00000000), null, Shader.TileMode.CLAMP,
        )
        layouts.clear()
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        update(now)

        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glow)
        val resultT = if (phase == Phase.RESULT) ease(((now - resultAt) / 600f).coerceIn(0f, 1f)) else 0f
        val winner = fingers.values.firstOrNull { it.winner }
        if (winner != null) {
            canvas.drawColor(ColorUtils.setAlphaComponent(winner.color, (60 * resultT).toInt()))
        }
        if (phase == Phase.IDLE && fingers.isEmpty() && fading.isEmpty()) drawIdle(canvas)

        if (phase == Phase.RESULT && mode == Mode.TEAMS) drawTeamLinks(canvas, resultT)
        for (f in fading) drawFinger(canvas, f, now, resultT)
        for (f in fingers.values) if (!f.winner) drawFinger(canvas, f, now, resultT)
        winner?.let { drawFinger(canvas, it, now, resultT) }

        val top = 44 * dp
        when (phase) {
            Phase.IDLE -> if (fingers.isNotEmpty()) {
                drawText(canvas, context.getString(R.string.need_more, minFingers), top, 20f, Color.WHITE)
            }
            Phase.SETTLING -> drawText(canvas, context.getString(R.string.hold_still), top, 20f, Color.WHITE)
            Phase.COUNTDOWN -> {
                drawText(canvas, context.getString(R.string.hold_still), top, 20f, Color.WHITE)
                drawText(canvas, number(digit), top + 34 * dp, 84f, 0xFFE6A8FF.toInt())
            }
            Phase.RESULT -> {
                val title = if (mode == Mode.SINGLE) R.string.winner else R.string.teams_ready
                drawText(canvas, context.getString(title), top, 30f, Color.WHITE)
                drawText(canvas, context.getString(R.string.play_again), height - 44 * dp, 15f, 0xFFB8A8CC.toInt())
            }
        }

        if (fingers.isNotEmpty() || fading.isNotEmpty()) postInvalidateOnAnimation()
    }

    private fun drawIdle(canvas: Canvas) {
        val cx = width / 2f
        val cy = height * 0.42f
        dashed.alpha = 200
        canvas.drawCircle(cx, cy, baseRadius * 1.3f, dashed)
        fill.color = 0xFF9B3DF0.toInt()
        fill.alpha = 70
        canvas.drawCircle(cx, cy, baseRadius * 0.8f, fill)
        drawText(canvas, context.getString(R.string.hint), cy + baseRadius * 1.3f + 28 * dp, 22f, Color.WHITE)
    }

    private fun drawFinger(canvas: Canvas, f: Finger, now: Long, resultT: Float) {
        val age = now - f.born
        var scale = easeOutBack((age / 260f).coerceIn(0f, 1f))
        var alpha = 1f
        var color = f.color
        val pulse = 1f + 0.05f * sin(age / 140f)

        if (f.goneAt > 0) {
            val t = ((now - f.goneAt) / FADE_MS.toFloat()).coerceIn(0f, 1f)
            alpha = 1f - t
            scale *= 1f - 0.4f * t
        } else if (phase == Phase.RESULT) {
            val raw = ((now - resultAt) / 600f).coerceIn(0f, 1f)
            if (mode == Mode.SINGLE) {
                if (f.winner) scale *= 1f + 0.9f * easeOutBack(raw)
                else { alpha = 1f - 0.82f * resultT; scale *= 1f - 0.35f * resultT }
            } else if (f.team >= 0) {
                color = ColorUtils.blendARGB(f.color, TEAM_COLORS[f.team], resultT)
            }
        }

        val r = baseRadius * scale * pulse
        if (r <= 0f || alpha <= 0f) return
        fill.color = color
        fill.alpha = (45 * alpha).toInt()
        canvas.drawCircle(f.x, f.y, r * 1.6f, fill)
        fill.alpha = (80 * alpha).toInt()
        canvas.drawCircle(f.x, f.y, r * 1.28f, fill)
        fill.alpha = (240 * alpha).toInt()
        canvas.drawCircle(f.x, f.y, r, fill)
        stroke.color = Color.WHITE
        stroke.alpha = (255 * alpha).toInt()
        stroke.strokeWidth = 4 * dp
        canvas.drawCircle(f.x, f.y, r, stroke)

        if (f.goneAt == 0L && (phase == Phase.SETTLING || phase == Phase.COUNTDOWN)) {
            val ar = r * 1.42f
            arc.set(f.x - ar, f.y - ar, f.x + ar, f.y + ar)
            stroke.strokeWidth = 5 * dp
            stroke.alpha = 230
            canvas.drawArc(arc, -90f, 360f * progress, false, stroke)
        }

        if (phase == Phase.RESULT && f.winner) {
            for (k in 0..1) {
                val t = ((now - resultAt + k * 700) % 1400) / 1400f
                stroke.color = Color.WHITE
                stroke.alpha = ((1f - t) * 190).toInt()
                stroke.strokeWidth = 3 * dp
                canvas.drawCircle(f.x, f.y, r * (1.05f + 0.7f * t), stroke)
            }
        }

        if (phase == Phase.RESULT && mode == Mode.TEAMS && f.team >= 0 && f.goneAt == 0L) {
            label.textSize = r * 0.95f
            label.alpha = (255 * resultT).toInt()
            canvas.drawText(number(f.team + 1), f.x, f.y - (label.descent() + label.ascent()) / 2, label)
        }
    }

    private fun drawTeamLinks(canvas: Canvas, t: Float) {
        for (team in 0 until teamCount) {
            val members = fingers.values.filter { it.team == team }
            if (members.size < 2) continue
            val cx = members.map { it.x }.average().toFloat()
            val cy = members.map { it.y }.average().toFloat()
            stroke.color = TEAM_COLORS[team]
            stroke.alpha = (170 * t).toInt()
            stroke.strokeWidth = 6 * dp
            for (m in members) canvas.drawLine(cx, cy, m.x, m.y, stroke)
            fill.color = TEAM_COLORS[team]
            fill.alpha = (220 * t).toInt()
            canvas.drawCircle(cx, cy, 7 * dp, fill)
        }
    }

    /** Draws centred text, wrapped to the view width, with its first line's top at [y]. */
    private fun drawText(canvas: Canvas, s: String, y: Float, sizeSp: Float, color: Int) {
        val width = (width - 48 * dp).toInt().coerceAtLeast(1)
        val layout = layouts.getOrPut("$sizeSp|$color|$s") {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = sizeSp * sp
                this.color = color
                typeface = Typeface.DEFAULT_BOLD
                setShadowLayer(6 * dp, 0f, 2 * dp, 0xCC000000.toInt())
            }
            StaticLayout.Builder.obtain(s, 0, s.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
        }
        canvas.save()
        canvas.translate(24 * dp, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun number(n: Int) = String.format(resources.configuration.locales[0], "%d", n)

    private fun ease(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)

    private fun easeOutBack(t: Float): Float {
        val c1 = 1.70158f
        val c3 = c1 + 1f
        val u = t - 1f
        return 1f + c3 * u * u * u + c1 * u * u
    }

    companion object {
        const val MAX_FINGERS = 10
        const val MAX_TEAMS = 3
        private const val SETTLE_MS = 900L
        private const val STEP_MS = 700L
        private const val TOTAL_MS = SETTLE_MS + 3 * STEP_MS
        private const val FADE_MS = 260L

        private val PALETTE = intArrayOf(
            0xFFA040FF.toInt(), // violet
            0xFF3DDCFF.toInt(), // cyan
            0xFFFF4FD8.toInt(), // pink
            0xFFFFD23F.toInt(), // yellow
            0xFF4DFF91.toInt(), // green
            0xFFFF7A3D.toInt(), // orange
            0xFF6E5BFF.toInt(), // indigo
            0xFFFF4F6D.toInt(), // red
            0xFFE6A8FF.toInt(), // lilac
            0xFF00E5B0.toInt(), // teal
        )

        private val TEAM_COLORS = intArrayOf(
            0xFF9B3DF0.toInt(), // purple
            0xFF22C8FF.toInt(), // cyan
            0xFFFFC21F.toInt(), // gold
        )
    }
}
