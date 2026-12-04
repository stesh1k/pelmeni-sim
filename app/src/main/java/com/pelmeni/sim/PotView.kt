package com.pelmeni.sim

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

class PotView(ctx: Context, private val st: GameState) : View(ctx) {
    var onStir: (() -> Unit)? = null

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val potClip = Path()
    private val pelmenPath = Path().apply {
        addArc(-14f, -14f, 14f, 14f, 175f, 190f)
        quadTo(11f, 9f, 0f, 7f)
        quadTo(-11f, 9f, -14f, 1.2f)
        close()
    }

    private var cx = 0f; private var cy = 0f; private var potR = 100f; private var sc = 1f
    private var rimShader: Shader? = null
    private var innerShader: Shader? = null
    private var burnShader: Shader? = null
    private var glowShaders = arrayOfNulls<Shader>(4)

    private var stirring = false
    private var lastX = 0f; private var lastY = 0f
    private var spoonX = 0f; private var spoonY = 0f

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        cx = w / 2f; cy = h / 2f
        potR = min(w * 0.39f, h * 0.43f)
        sc = potR / 100f
        potClip.reset()
        potClip.addCircle(cx, cy, potR - 1f, Path.Direction.CW)

        rimShader = LinearGradient(cx - potR, cy - potR, cx + potR, cy + potR,
            intArrayOf(0xFFA1A8BC.toInt(), 0xFF4B5063.toInt(), 0xFF8C94A8.toInt()), null, Shader.TileMode.CLAMP)
        innerShader = RadialGradient(cx - potR * 0.2f, cy - potR * 0.2f, potR,
            0xFF505568.toInt(), 0xFF2B2E3A.toInt(), Shader.TileMode.CLAMP)
        burnShader = RadialGradient(cx, cy, potR, 0xFF5A3A2E.toInt(), 0xFF241816.toInt(), Shader.TileMode.CLAMP)

        val cols = intArrayOf(0, 0x66F59E0B, 0x99EA580C.toInt(), 0xCCEF4444.toInt())
        for (i in 1..3) {
            glowShaders[i] = RadialGradient(cx, cy, potR + (24f + i * 7f) * sc,
                cols[i], 0x00000000, Shader.TileMode.CLAMP)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (st.finished) { stirring = false; return false }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (hypot(e.x - cx, e.y - cy) <= potR * 1.15f) {
                    stirring = true; lastX = e.x; lastY = e.y; spoonX = e.x; spoonY = e.y
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> if (stirring) {
                val nx = (e.x - cx) / sc; val ny = (e.y - cy) / sc
                val dx = (e.x - lastX) / sc; val dy = (e.y - lastY) / sc
                st.stir(nx, ny, dx, dy)
                if (hypot(dx, dy) > 2f && st.water > 10f) onStir?.invoke()
                lastX = e.x; lastY = e.y; spoonX = e.x; spoonY = e.y
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> stirring = false
        }
        return super.onTouchEvent(e)
    }

    override fun onDraw(c: Canvas) {
        // 1. Свечение конфорки
        if (st.heat in 1..3) {
            fill.shader = glowShaders[st.heat]
            c.drawCircle(cx, cy, potR + 46f * sc, fill)
            fill.shader = null
        }

        // 2. Ручки и корпус кастрюли
        val hw = 22f * sc; val hh = 18f * sc
        fill.color = 0xFF3B3F4F.toInt()
        c.drawRoundRect(cx - potR - hw, cy - hh, cx - potR + 4f * sc, cy + hh, 9f * sc, 9f * sc, fill)
        c.drawRoundRect(cx + potR - 4f * sc, cy - hh, cx + potR + hw, cy + hh, 9f * sc, 9f * sc, fill)

        fill.shader = rimShader
        c.drawCircle(cx, cy, potR + 8f * sc, fill)
        fill.shader = if (st.potBurn > 10f) burnShader else innerShader
        c.drawCircle(cx, cy, potR, fill)
        fill.shader = null

        // 3. Содержимое кастрюли
        c.save()
        c.clipPath(potClip)

        if (st.water > 1f) {
            val a = ((0.22f + (st.water.coerceAtMost(100f) / 100f) * 0.58f) * 255).toInt().coerceIn(0, 255)
            val cl = if (st.dropped) (st.cookTime / 25f).coerceAtMost(1f) else 0f
            fill.color = Color.argb(a, (56 + cl * 125).toInt(), (165 + cl * 30).toInt(), (225 - cl * 15).toInt())
            c.drawCircle(cx, cy, potR, fill)

            if (st.swirl > 0.3f) {
                stroke.color = Color.argb((st.swirl * 16f).toInt().coerceAtMost(75), 255, 255, 255)
                stroke.strokeWidth = 2f * sc
                val base = (System.currentTimeMillis() % 10000L) * 0.22f * st.swirlDir
                for (k in 0..2) {
                    val rr = potR * (0.35f + k * 0.22f)
                    c.drawArc(cx - rr, cy - rr, cx + rr, cy + rr, base + k * 115f, 80f, false, stroke)
                }
            }
        }

        // Пельмени
        for (p in st.pelmeni.sortedBy { it.buoyancy }) drawPelmen(c, p)

        // Специи
        for (sp in st.spiceItems) {
            val sx = cx + cos(sp.angle) * sp.dist * sc
            val sy = cy + sin(sp.angle) * sp.dist * sc
            if (sp.leaf) {
                c.save(); c.translate(sx, sy); c.rotate(Math.toDegrees(sp.rot.toDouble()).toFloat())
                fill.color = 0xFF4D7C0F.toInt()
                c.drawOval(-11f * sc, -5f * sc, 11f * sc, 5f * sc, fill)
                stroke.color = 0xFF84CC16.toInt(); stroke.strokeWidth = 1.2f * sc
                c.drawLine(-9f * sc, 0f, 9f * sc, 0f, stroke)
                c.restore()
            } else {
                fill.color = 0xFF18181B.toInt()
                c.drawCircle(sx, sy, 2.6f * sc, fill)
            }
        }

        // Пузыри и всплески
        for (b in st.bubbles) {
            stroke.color = Color.argb((b.life * 180).toInt().coerceIn(0, 255), 255, 255, 255)
            stroke.strokeWidth = 1.4f * sc
            c.drawCircle(cx + b.x * sc, cy + b.y * sc, b.r * sc, stroke)
        }
        for (sp in st.splashes) {
            stroke.color = (sp.color and 0x00FFFFFF) or (((sp.alpha * 255).toInt().coerceIn(0, 255)) shl 24)
            stroke.strokeWidth = 1.6f * sc
            c.drawCircle(cx + sp.x * sc, cy + sp.y * sc, sp.r * sc, stroke)
        }

        // Пена
        if (st.foam > 2f) {
            val fw = (st.foam / 100f) * potR * 0.45f
            stroke.color = Color.argb(((0.35f + st.foam / 180f) * 255).toInt().coerceAtMost(235), 250, 250, 255)
            stroke.strokeWidth = fw
            c.drawCircle(cx, cy, potR - fw * 0.35f, stroke)
        }
        c.restore()

        // 4. Деревянная ложка под пальцем
        if (stirring) {
            stroke.color = 0xFFD4A373.toInt(); stroke.strokeWidth = 7f * sc; stroke.strokeCap = Paint.Cap.ROUND
            c.drawLine(spoonX, spoonY, spoonX + 38f * sc, spoonY - 44f * sc, stroke)
            fill.color = 0xFFE6CCB2.toInt()
            c.save(); c.translate(spoonX, spoonY); c.rotate(-40f)
            c.drawOval(-12f * sc, -8f * sc, 12f * sc, 8f * sc, fill)
            c.restore()
        }

        // 5. Пар / дым
        for (s in st.puffs) {
            val a = (s.alpha * 255).toInt().coerceIn(0, 255)
            fill.color = if (s.smoke) Color.argb(a, 95, 95, 105) else Color.argb(a, 255, 255, 255)
            c.drawCircle(cx + s.x * sc, cy + s.y * sc, s.r * sc, fill)
        }
    }

    private fun drawPelmen(c: Canvas, p: Pelmen) {
        c.save()
        c.translate(cx + p.x * sc, cy + p.y * sc)
        c.rotate(Math.toDegrees(p.rot.toDouble()).toFloat())
        val ps = (0.86f + p.buoyancy * 0.22f + if (p.cook > 110f) 0.08f else 0f) * sc
        c.scale(ps, ps)

        fill.color = Color.argb(((0.18f + (1f - p.buoyancy) * 0.22f) * 255).toInt(), 0, 0, 0)
        c.drawOval(-13f, -7f, 17f, 15f, fill)

        val t = (p.cook / 100f).coerceIn(0f, 1f)
        fill.color = Color.rgb((226 + t * 22).toInt(), (234 - t * 14).toInt(), (244 - t * 68).toInt())
        c.drawPath(pelmenPath, fill)

        stroke.color = Color.argb(((0.35f + t * 0.25f) * 255).toInt(), 160, 130, 90)
        stroke.strokeWidth = 1.6f
        c.drawArc(-11.5f, -11.5f, 11.5f, 11.5f, 190f, 160f, false, stroke)

        fill.color = Color.argb(((0.22f + p.buoyancy * 0.2f) * 255).toInt(), 255, 255, 255)
        c.drawOval(-7f, -6f, 7f, 4f, fill)

        if (p.burst) {
            fill.color = 0xFF7C4A3A.toInt()
            c.drawOval(-3f, -3f, 8f, 5f, fill)
        }
        if (p.stuck > 0.45f) {
            stroke.color = Color.argb((p.stuck * 205).toInt(), 239, 68, 68)
            stroke.strokeWidth = 2.2f
            c.drawPath(pelmenPath, stroke)
        }
        c.restore()
    }
}
