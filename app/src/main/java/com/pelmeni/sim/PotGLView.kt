package com.pelmeni.sim

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.MotionEvent
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

class PotGLView(ctx: Context, private val st: GameState) : GLSurfaceView(ctx), GLSurfaceView.Renderer {
    var onBubble: (() -> Unit)? = null
    var onBoilOver: (() -> Unit)? = null
    var onBurn: (() -> Unit)? = null
    var onStir: (() -> Unit)? = null
    var onSplash: (() -> Unit)? = null

    @Volatile var pouringWater = false
    @Volatile var pouringPelmeni = false

    private lateinit var sh: Shader3D
    private lateinit var kitchen: KitchenScene3D
    private lateinit var burner: Mesh3D
    private lateinit var potOut: Mesh3D
    private lateinit var potIn: Mesh3D
    private lateinit var potBot: Mesh3D
    private lateinit var potRim: Mesh3D
    private lateinit var handle: Mesh3D
    private lateinit var waterTop: Mesh3D
    private lateinit var waterSide: Mesh3D
    private lateinit var stream: Mesh3D
    private lateinit var pelmen: Mesh3D
    private lateinit var sphere: Mesh3D
    private lateinit var ring: Mesh3D
    private lateinit var flame: Mesh3D
    private lateinit var leaf: Mesh3D
    private lateinit var stick: Mesh3D

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val invVp = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private val invM = FloatArray(16)
    private val normM = FloatArray(16)
    private val camPos = FloatArray(3)

    @Volatile private var camYaw = 0f
    @Volatile private var camPitch = 0.72f
    @Volatile private var camDist = 4.05f
    private var presetIdx = 0

    private var lastNs = 0L
    private var animTime = 0f
    private var viewW = 1f; private var viewH = 1f

    @Volatile private var stirring = false
    @Volatile private var spoonX = 0f; @Volatile private var spoonZ = 0f
    private var lastNx = 0f; private var lastNy = 0f
    private var orbiting = false
    private var orbX = 0f; private var orbY = 0f

    init {
        setEGLContextClientVersion(2)
        setRenderer(this)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun nextCameraPreset() {
        presetIdx = (presetIdx + 1) % 3
        when (presetIdx) {
            0 -> { camYaw = 0f; camPitch = 0.72f; camDist = 4.05f }     // Общий вид кухни
            1 -> { camYaw = 0.36f; camPitch = 0.52f; camDist = 3.55f }  // Сбоку у плиты
            2 -> { camYaw = 0f; camPitch = 1.24f; camDist = 3.45f }     // Сверху в кастрюлю
        }
    }

    override fun onSurfaceCreated(gl: GL10?, cfg: EGLConfig?) {
        GLES20.glClearColor(0.24f, 0.22f, 0.21f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        sh = Shader3D()
        kitchen = KitchenScene3D()
        burner = Mesh3D.torus(0.76f, 0.06f, 32, 10)
        potOut = Mesh3D.cylinder(0.98f, 1.06f, 0f, 1.08f, 40)
        potIn = Mesh3D.cylinder(0.93f, 1.00f, 0.04f, 1.08f, 40)
        potBot = Mesh3D.disc(0f, 0.94f, 0.04f, 36, 2)
        potRim = Mesh3D.torus(1.035f, 0.042f, 40, 12)
        handle = Mesh3D.handle()
        waterTop = Mesh3D.disc(0f, 0.99f, 0f, 36, 7)
        waterSide = Mesh3D.cylinder(0.92f, 0.98f, 0f, 1f, 36)
        stream = Mesh3D.cylinder(0.05f, 0.075f, 0f, 1.55f, 14)
        pelmen = Mesh3D.pelmen()
        sphere = Mesh3D.sphere(1f, 1f, 1f, 14, 10)
        ring = Mesh3D.torus(1f, 0.09f, 24, 8)
        flame = Mesh3D.cylinder(0.08f, 0.005f, 0f, 0.24f, 8)
        leaf = Mesh3D.leaf()
        stick = Mesh3D.cylinder(0.028f, 0.036f, 0f, 1.45f, 12)
        lastNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        GLES20.glViewport(0, 0, w, h)
        viewW = w.toFloat().coerceAtLeast(1f)
        viewH = h.toFloat().coerceAtLeast(1f)
        Matrix.perspectiveM(proj, 0, 42f, viewW / viewH, 0.2f, 30f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastNs) / 1e9f).coerceIn(0.001f, 0.05f)
        lastNs = now
        animTime += dt

        synchronized(st) {
            st.update(
                dt, pouringWater, pouringPelmeni,
                onBubble = { onBubble?.invoke() },
                onBoilOver = { onBoilOver?.invoke() },
                onBurn = { onBurn?.invoke() },
                onSplash = { onSplash?.invoke() }
            )
            renderScene()
        }
    }

    private fun renderScene() {
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(sh.prog)

        val targetY = 0.62f
        camPos[0] = sin(camYaw) * cos(camPitch) * camDist
        camPos[1] = targetY + sin(camPitch) * camDist
        camPos[2] = cos(camYaw) * cos(camPitch) * camDist
        Matrix.setLookAtM(view, 0, camPos[0], camPos[1], camPos[2], 0f, targetY, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        Matrix.invertM(invVp, 0, vp, 0)

        GLES20.glUniform3fv(sh.uCamPos, 1, camPos, 0)
        GLES20.glUniform1f(sh.uTime, animTime)
        GLES20.glUniform1f(sh.uWave, 0f)

        // 1. Задний фон — 3D-кухня
        kitchen.drawKitchen(vp, sh, st.heat)

        // 2. Конфорка, пламя и кастрюля
        val heatGlow = st.heat / 3f
        GLES20.glUniform1f(sh.uHeat, heatGlow * 0.95f)

        ident(); Matrix.translateM(model, 0, 0f, 0.0f, 0f)
        draw(burner, 0.25f, 0.24f, 0.27f, 1f, 0.2f, 16f, heatGlow * 0.95f, heatGlow * 0.25f, 0.02f)

        if (st.heat > 0) {
            val scF = 0.65f + st.heat * 0.28f
            for (i in 0 until 14) {
                val a = i * (6.283f / 14f)
                val flick = 0.85f + 0.25f * sin(animTime * 18f + i * 2.1f)
                ident()
                Matrix.translateM(model, 0, cos(a) * 0.92f, -0.01f, sin(a) * 0.92f)
                Matrix.rotateM(model, 0, Math.toDegrees(-a.toDouble()).toFloat(), 0f, 1f, 0f)
                Matrix.rotateM(model, 0, -28f, 0f, 0f, 1f)
                Matrix.scaleM(model, 0, scF, scF * flick, scF)
                draw(flame, 1f, 0.45f, 0.1f, 1f, 0f, 8f, 0.95f, 0.35f + st.heat * 0.08f, 0.08f)
            }
        }

        ident(); draw(potOut, 0.72f, 0.76f, 0.82f, 1f, 0.85f, 52f)
        ident(); draw(potIn, 0.42f, 0.45f, 0.51f, 1f, 0.45f, 32f)
        val bT = (st.potBurn / 100f).coerceIn(0f, 1f)
        ident(); draw(potBot, 0.36f - bT * 0.12f, 0.38f - bT * 0.23f, 0.43f - bT * 0.30f, 1f, 0.3f, 20f, bT * 0.35f, bT * 0.08f, 0f)
        ident(); Matrix.translateM(model, 0, 0f, 1.08f, 0f)
        draw(potRim, 0.80f, 0.84f, 0.90f, 1f, 0.95f, 64f)

        for (side in floatArrayOf(-1f, 1f)) {
            ident()
            Matrix.translateM(model, 0, side * 1.02f, 0.84f, 0f)
            if (side < 0f) Matrix.rotateM(model, 0, 180f, 0f, 1f, 0f)
            draw(handle, 0.18f, 0.20f, 0.25f, 1f, 0.35f, 24f)
        }

        // 3. Пельмени в кастрюле
        val wy = st.waterY()
        for ((idx, p) in st.pelmeni.withIndex()) {
            val py = (0.11f + p.buoyancy * (wy - 0.14f)).coerceAtLeast(0.10f)
            val bob = if (st.temp > 82f) sin(animTime * 5f + idx * 1.3f) * 0.015f * (0.4f + p.buoyancy) else 0f
            val ps = 0.92f + p.buoyancy * 0.14f + if (p.cook > 110f) 0.07f else 0f
            val t = (p.cook / 100f).coerceIn(0f, 1f)
            ident()
            Matrix.translateM(model, 0, p.x / 100f, py + bob, p.y / 100f)
            Matrix.rotateM(model, 0, Math.toDegrees(p.rot.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(model, 0, sin(animTime * 3.2f + idx) * 10f * p.buoyancy, 1f, 0f, 0f)
            Matrix.scaleM(model, 0, ps, ps, ps)
            val stickRed = if (p.stuck > 0.45f) (p.stuck - 0.45f) * 0.65f else 0f
            draw(pelmen, 0.88f + t * 0.10f, 0.92f - t * 0.05f, 0.96f - t * 0.26f, 1f, 0.25f + t * 0.35f, 24f, stickRed, 0f, 0f)
            if (p.burst) {
                Matrix.translateM(model, 0, 0.02f, 0.045f, 0.01f)
                Matrix.scaleM(model, 0, 0.055f, 0.042f, 0.048f)
                draw(sphere, 0.48f, 0.28f, 0.22f, 1f, 0.15f, 12f)
            }
        }

        // 4. Специи в воде
        for (sp in st.spiceItems) {
            val sx = cos(sp.angle) * (sp.dist / 100f); val sz = sin(sp.angle) * (sp.dist / 100f)
            ident(); Matrix.translateM(model, 0, sx, (wy - 0.01f).coerceAtLeast(0.08f), sz)
            if (sp.leaf) {
                Matrix.rotateM(model, 0, Math.toDegrees(sp.rot.toDouble()).toFloat(), 0f, 1f, 0f)
                draw(leaf, 0.30f, 0.50f, 0.12f, 1f, 0.25f, 18f)
            } else {
                Matrix.scaleM(model, 0, 0.028f, 0.028f, 0.028f)
                draw(sphere, 0.12f, 0.11f, 0.13f, 1f, 0.3f, 20f)
            }
        }

        // 5. Анимированные 3D-предметы (пачка, рука с солью, чайник, падающие объекты)
        kitchen.drawAnimatedProps(vp, sh, st, animTime, pelmen, leaf)

        // 6. Деревянная ложка
        if (stirring) {
            ident()
            Matrix.translateM(model, 0, spoonX, (wy - 0.14f).coerceAtLeast(0.14f), spoonZ)
            Matrix.rotateM(model, 0, -26f, 0f, 0f, 1f)
            Matrix.rotateM(model, 0, 14f, 1f, 0f, 0f)
            draw(stick, 0.80f, 0.60f, 0.40f, 1f, 0.2f, 16f)
            Matrix.scaleM(model, 0, 0.11f, 0.045f, 0.15f)
            draw(sphere, 0.86f, 0.68f, 0.48f, 1f, 0.25f, 18f)
        }

        // 7. Полупрозрачные слои: вода, струя, пузыри, пена, пар
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)

        if (st.water > 2f) {
            val cl = if (st.pelmeni.isNotEmpty()) (st.cookTime / 25f).coerceAtMost(1f) else 0f
            val wr = 0.20f + cl * 0.46f; val wg = 0.62f + cl * 0.14f; val wb = 0.88f - cl * 0.08f
            val wh = (wy - 0.05f).coerceAtLeast(0.02f)

            ident(); Matrix.translateM(model, 0, 0f, 0.05f, 0f); Matrix.scaleM(model, 0, 1f, wh, 1f)
            draw(waterSide, wr, wg, wb, 0.18f, 0.1f, 12f)

            val wave = ((if (st.temp > 75f) (st.temp - 75f) / 25f * 0.018f else 0f) + st.swirl * 0.005f).coerceAtMost(0.032f)
            GLES20.glUniform1f(sh.uWave, wave)
            ident(); Matrix.translateM(model, 0, 0f, wy, 0f)
            Matrix.rotateM(model, 0, animTime * 35f * st.swirlDir * (0.2f + st.swirl), 0f, 1f, 0f)
            draw(waterTop, wr, wg, wb, 0.42f + cl * 0.16f, 0.85f, 48f)
            GLES20.glUniform1f(sh.uWave, 0f)
        }

        if (st.kettleAnim > 0.45f) {
            ident()
            Matrix.translateM(model, 0, 0.26f, wy, 0f)
            Matrix.rotateM(model, 0, -10f, 0f, 0f, 1f)
            draw(stream, 0.50f, 0.85f, 1f, 0.65f * st.kettleAnim, 0.9f, 48f)
        }

        for (b in st.bubbles) {
            val by = 0.08f + (1f - b.life) * (wy - 0.08f).coerceAtLeast(0.05f)
            val br = (b.r / 120f).coerceIn(0.012f, 0.06f)
            ident(); Matrix.translateM(model, 0, b.x / 100f, by, b.y / 100f); Matrix.scaleM(model, 0, br, br, br)
            draw(sphere, 0.92f, 0.97f, 1f, b.life * 0.55f, 0.8f, 40f)
        }

        for (sp in st.splashes) {
            val sr = (sp.r / 100f).coerceAtLeast(0.02f)
            ident(); Matrix.translateM(model, 0, sp.x / 100f, wy + 0.01f, sp.y / 100f); Matrix.scaleM(model, 0, sr, 0.18f, sr)
            draw(ring, 0.92f, 0.97f, 1f, sp.alpha * 0.65f, 0.4f, 16f)
        }

        if (st.foam > 2f) {
            val f = st.foam / 100f
            ident(); Matrix.translateM(model, 0, 0f, wy + 0.02f + f * 0.11f, 0f)
            Matrix.scaleM(model, 0, 0.92f - f * 0.18f, 0.55f + f * 1.1f, 0.92f - f * 0.18f)
            draw(ring, 0.98f, 0.98f, 1f, 0.42f + f * 0.48f, 0.25f, 16f)
        }

        for (s in st.puffs) {
            val rise = if (s.smoke) (0.48f - s.alpha) * 2.5f else (0.24f - s.alpha) * 4.4f
            val pr = (s.r / 130f).coerceAtLeast(0.05f)
            ident(); Matrix.translateM(model, 0, s.x / 130f, wy + rise.coerceAtLeast(0f), sin(s.x) * 0.35f)
            Matrix.scaleM(model, 0, pr, pr * 0.85f, pr)
            if (s.smoke) draw(sphere, 0.32f, 0.32f, 0.36f, s.alpha * 0.8f, 0f, 8f)
            else draw(sphere, 0.95f, 0.97f, 1f, s.alpha * 0.7f, 0f, 8f)
        }
        GLES20.glDepthMask(true)
    }

    private fun ident() = Matrix.setIdentityM(model, 0)

    private fun draw(
        m: Mesh3D, r: Float, g: Float, b: Float, a: Float,
        spec: Float, shine: Float, er: Float = 0f, eg: Float = 0f, eb: Float = 0f
    ) {
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0)
        Matrix.invertM(invM, 0, model, 0)
        Matrix.transposeM(normM, 0, invM, 0)
        GLES20.glUniformMatrix4fv(sh.uMVP, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(sh.uModel, 1, false, model, 0)
        GLES20.glUniformMatrix4fv(sh.uNormMat, 1, false, normM, 0)
        GLES20.glUniform4f(sh.uColor, r, g, b, a)
        GLES20.glUniform1f(sh.uSpec, spec)
        GLES20.glUniform1f(sh.uShine, shine)
        GLES20.glUniform3f(sh.uEmit, er, eg, eb)
        m.draw(sh)
    }

    private fun rayToWater(sx: Float, sy: Float): FloatArray? {
        val nx = (2f * sx / viewW) - 1f
        val ny = 1f - (2f * sy / viewH)
        val n = FloatArray(4); val f = FloatArray(4)
        Matrix.multiplyMV(n, 0, invVp, 0, floatArrayOf(nx, ny, -1f, 1f), 0)
        Matrix.multiplyMV(f, 0, invVp, 0, floatArrayOf(nx, ny, 1f, 1f), 0)
        if (abs(n[3]) < 1e-5f || abs(f[3]) < 1e-5f) return null
        val x0 = n[0] / n[3]; val y0 = n[1] / n[3]; val z0 = n[2] / n[3]
        val dy = (f[1] / f[3]) - y0
        if (abs(dy) < 1e-4f) return null
        val wy = synchronized(st) { st.waterY() }
        val t = (wy - y0) / dy
        if (t <= 0f) return null
        return floatArrayOf(x0 + ((f[0] / f[3]) - x0) * t, z0 + ((f[2] / f[3]) - z0) * t)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.pointerCount >= 2) {
            stirring = false
            val mx = (e.getX(0) + e.getX(1)) * 0.5f
            val my = (e.getY(0) + e.getY(1)) * 0.5f
            if (!orbiting) { orbiting = true; orbX = mx; orbY = my }
            else {
                camYaw = (camYaw - (mx - orbX) * 0.008f).coerceIn(-1.12f, 1.12f)
                camPitch = (camPitch + (my - orbY) * 0.006f).coerceIn(0.32f, 1.38f)
                orbX = mx; orbY = my
            }
            return true
        }
        orbiting = false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val hit = rayToWater(e.x, e.y) ?: return true
                if (hypot(hit[0], hit[1]) <= 1.25f) {
                    stirring = true; spoonX = hit[0].coerceIn(-0.88f, 0.88f); spoonZ = hit[1].coerceIn(-0.88f, 0.88f)
                    lastNx = hit[0] * 100f; lastNy = hit[1] * 100f
                }
            }
            MotionEvent.ACTION_MOVE -> if (stirring) {
                val hit = rayToWater(e.x, e.y) ?: return true
                val r = hypot(hit[0], hit[1])
                val k = if (r > 0.88f) 0.88f / r else 1f
                spoonX = hit[0] * k; spoonZ = hit[1] * k
                val nx = spoonX * 100f; val ny = spoonZ * 100f
                val dx = nx - lastNx; val dy = ny - lastNy
                val hasWater = synchronized(st) { st.stir(nx, ny, dx, dy); st.water > 10f }
                if (hypot(dx, dy) > 2f && hasWater) onStir?.invoke()
                lastNx = nx; lastNy = ny
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> stirring = false
        }
        return true
    }
}
