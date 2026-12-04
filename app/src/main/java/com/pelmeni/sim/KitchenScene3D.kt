package com.pelmeni.sim

import android.opengl.GLES20
import android.opengl.Matrix
import kotlin.math.*

class KitchenScene3D {
    private val box = Mesh3D.box(1f, 1f, 1f)
    private val cyl = Mesh3D.cylinder(1f, 1f, 0f, 1f, 20)
    private val cone = Mesh3D.cylinder(0.6f, 1f, 0f, 1f, 18)
    private val sph = Mesh3D.sphere(1f, 1f, 1f, 12, 8)
    private val ring = Mesh3D.torus(1f, 0.08f, 24, 8)

    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private val invM = FloatArray(16)
    private val normM = FloatArray(16)

    fun drawKitchen(vp: FloatArray, sh: Shader3D, heat: Int) {
        GLES20.glUniform1f(sh.uHeat, 0f)

        // Столешница (тёплое дерево / камень)
        put(0f, -0.26f, -0.35f, 8.2f, 0.36f, 4.4f)
        draw(vp, sh, box, 0.44f, 0.34f, 0.26f, 0.18f, 14f)

        // Стеклокерамическая варочная панель и рамка
        put(0.25f, -0.055f, -0.20f, 3.8f, 0.06f, 3.0f)
        draw(vp, sh, box, 0.30f, 0.32f, 0.36f, 0.65f, 32f)
        put(0.25f, -0.045f, -0.20f, 3.62f, 0.062f, 2.82f)
        draw(vp, sh, box, 0.09f, 0.10f, 0.13f, 0.85f, 56f)

        // Вторая конфорка справа сзади и сенсорные ручки спереди
        put(1.18f, -0.005f, -0.82f, 0.55f, 0.18f, 0.55f)
        draw(vp, sh, ring, 0.25f, 0.26f, 0.30f, 0.4f, 20f)
        for (i in 0..3) {
            put(-0.85f + i * 0.42f, -0.01f, 1.05f, 0.12f, 0.055f, 0.12f)
            val active = (i == 0 && heat > 0)
            draw(vp, sh, cyl, 0.28f, 0.30f, 0.35f, 0.5f, 24f, if (active) 0.7f else 0f, if (active) 0.15f else 0f, 0f)
        }

        // Задняя стена и плинтус столешницы
        put(0f, 1.85f, -2.18f, 9.0f, 4.4f, 0.12f)
        draw(vp, sh, box, 0.76f, 0.73f, 0.68f, 0.08f, 8f)
        put(0f, 0.0f, -2.06f, 8.2f, 0.16f, 0.14f)
        draw(vp, sh, box, 0.52f, 0.48f, 0.44f, 0.25f, 16f)

        // Объёмный кафельный фартук (4 ряда плитки)
        for (row in 0..3) {
            for (col in -3..3) {
                val tx = col * 0.94f + if (row % 2 == 0) 0f else 0.47f
                val ty = 0.26f + row * 0.46f
                val shade = if ((row + col) % 2 == 0) 0.03f else 0f
                put(tx, ty, -2.09f, 0.88f, 0.41f, 0.05f)
                draw(vp, sh, box, 0.84f - shade, 0.87f - shade, 0.85f - shade, 0.48f, 34f)
            }
        }

        // Верхние кухонные шкафчики + подсветка снизу
        put(-1.95f, 2.75f, -1.62f, 2.5f, 1.45f, 1.05f)
        draw(vp, sh, box, 0.46f, 0.34f, 0.24f, 0.22f, 18f)
        put(-1.95f, 2.02f, -1.55f, 2.1f, 0.04f, 0.15f)
        draw(vp, sh, box, 1f, 0.95f, 0.82f, 0f, 8f, 0.75f, 0.68f, 0.48f)

        put(2.15f, 2.75f, -1.62f, 2.4f, 1.45f, 1.05f)
        draw(vp, sh, box, 0.46f, 0.34f, 0.24f, 0.22f, 18f)

        // Полка по центру со специями и баночками
        put(0.10f, 1.98f, -1.82f, 1.65f, 0.09f, 0.52f)
        draw(vp, sh, box, 0.55f, 0.40f, 0.27f, 0.20f, 14f)
        put(-0.35f, 2.03f, -1.80f, 0.16f, 0.34f, 0.16f)
        draw(vp, sh, cyl, 0.86f, 0.32f, 0.24f, 0.35f, 24f) // банка паприки
        put(0.08f, 2.03f, -1.82f, 0.14f, 0.28f, 0.14f)
        draw(vp, sh, cyl, 0.92f, 0.88f, 0.74f, 0.45f, 28f) // солонка на полке
        put(0.48f, 2.03f, -1.80f, 0.15f, 0.32f, 0.15f)
        draw(vp, sh, cyl, 0.30f, 0.52f, 0.34f, 0.35f, 24f) // травы

        // Боковая декоративная доска и миска на столе слева
        put(-2.15f, -0.03f, -0.65f, 0.78f, 0.06f, 1.15f)
        draw(vp, sh, box, 0.62f, 0.46f, 0.30f, 0.18f, 12f)
    }

    fun drawAnimatedProps(vp: FloatArray, sh: Shader3D, st: GameState, time: Float, pelmenMesh: Mesh3D, leafMesh: Mesh3D) {
        GLES20.glUniform1f(sh.uHeat, 0f)

        // 1. 3D-пачка пельменей (наклоняется и трясётся над кастрюлей)
        if (st.packAnim > 0.02f) {
            val a = st.packAnim
            val shake = sin(time * 34f) * 0.045f * a
            val px = 1.65f - a * 0.92f + shake
            val py = 2.45f - a * 0.58f + abs(shake) * 0.5f
            val tilt = 18f + a * 112f + sin(time * 28f) * 7f * a

            // Тело пачки
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, px, py, 0.05f)
            Matrix.rotateM(model, 0, tilt, 0f, 0f, 1f)
            Matrix.rotateM(model, 0, -14f, 0f, 1f, 0f)

            val saved = model.clone()
            Matrix.scaleM(model, 0, 0.52f, 0.68f, 0.24f)
            draw(vp, sh, box, 0.95f, 0.92f, 0.84f, 0.35f, 24f)

            // Красная полоса этикетки
            System.arraycopy(saved, 0, model, 0, 16)
            Matrix.scaleM(model, 0, 0.54f, 0.22f, 0.255f)
            draw(vp, sh, box, 0.82f, 0.18f, 0.16f, 0.40f, 28f)

            // Золотая полоска + открытый край пачки
            System.arraycopy(saved, 0, model, 0, 16)
            Matrix.translateM(model, 0, 0f, 0.33f, 0f)
            Matrix.scaleM(model, 0, 0.44f, 0.05f, 0.19f)
            draw(vp, sh, box, 0.15f, 0.14f, 0.16f, 0.1f, 8f)
        }

        // 2. 3D-щепотка соли (пальцы над кастрюлей перетирают соль)
        if (st.saltAnim > 0.02f) {
            val a = sin(st.saltAnim * PI.toFloat()).coerceIn(0f, 1f)
            val rub = sin(time * 42f) * 0.035f
            val hx = 0.06f + rub
            val hy = 2.15f - a * 0.35f

            // Кисть
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, hx + 0.18f, hy + 0.22f, 0.05f)
            Matrix.rotateM(model, 0, -32f, 0f, 0f, 1f)
            Matrix.scaleM(model, 0, 0.15f, 0.11f, 0.13f)
            draw(vp, sh, sph, 0.93f, 0.76f, 0.64f, 0.18f, 12f)

            // Указательный палец
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, hx + 0.02f + rub, hy + 0.04f, 0.03f)
            Matrix.rotateM(model, 0, 28f, 0f, 0f, 1f)
            Matrix.scaleM(model, 0, 0.045f, 0.14f, 0.045f)
            draw(vp, sh, sph, 0.94f, 0.77f, 0.65f, 0.18f, 12f)

            // Большой палец (трётся навстречу)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, hx - 0.04f - rub, hy + 0.02f, 0.06f)
            Matrix.rotateM(model, 0, -34f, 0f, 0f, 1f)
            Matrix.scaleM(model, 0, 0.048f, 0.12f, 0.048f)
            draw(vp, sh, sph, 0.92f, 0.74f, 0.62f, 0.18f, 12f)
        }

        // 3. 3D-чайник при наливании воды
        if (st.kettleAnim > 0.02f) {
            val a = st.kettleAnim
            val kx = 1.65f - a * 0.72f
            val ky = 2.25f - a * 0.32f
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, kx, ky, 0f)
            Matrix.rotateM(model, 0, a * 48f, 0f, 0f, 1f)
            val saved = model.clone()

            // Корпус чайника
            Matrix.translateM(model, 0, 0f, -0.32f, 0f)
            Matrix.scaleM(model, 0, 0.38f, 0.56f, 0.38f)
            draw(vp, sh, cone, 0.24f, 0.56f, 0.80f, 0.75f, 48f)

            // Носик чайника (смотрит на центр кастрюли)
            System.arraycopy(saved, 0, model, 0, 16)
            Matrix.translateM(model, 0, -0.36f, -0.05f, 0f)
            Matrix.rotateM(model, 0, 72f, 0f, 0f, 1f)
            Matrix.scaleM(model, 0, 0.07f, 0.42f, 0.07f)
            draw(vp, sh, cyl, 0.78f, 0.82f, 0.88f, 0.85f, 52f)
        }

        // 4. Падающие в воздухе 3D-пельмени
        for (fp in st.fallingPelmeni) {
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, fp.x, fp.y, fp.z)
            Matrix.rotateM(model, 0, Math.toDegrees(fp.rotY.toDouble()).toFloat(), 0f, 1f, 0f)
            Matrix.rotateM(model, 0, Math.toDegrees(fp.rotX.toDouble()).toFloat(), 1f, 0f, 0f)
            draw(vp, sh, pelmenMesh, 0.88f, 0.92f, 0.96f, 0.25f, 20f)
        }

        // 5. Падающие кристаллы соли, перец и лаврушка
        for (b in st.fallingBits) {
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, b.x, b.y, b.z)
            when (b.kind) {
                0 -> {
                    Matrix.scaleM(model, 0, 0.019f, 0.019f, 0.019f)
                    draw(vp, sh, box, 0.98f, 0.98f, 1f, 0.4f, 16f, 0.25f, 0.25f, 0.25f)
                }
                1 -> {
                    Matrix.scaleM(model, 0, 0.028f, 0.028f, 0.028f)
                    draw(vp, sh, sph, 0.14f, 0.13f, 0.15f, 0.3f, 20f)
                }
                2 -> {
                    Matrix.rotateM(model, 0, Math.toDegrees(b.rot.toDouble()).toFloat(), 0.4f, 1f, 0.3f)
                    draw(vp, sh, leafMesh, 0.30f, 0.52f, 0.12f, 0.25f, 18f)
                }
            }
        }
    }

    private fun put(x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float) {
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, x, y, z)
        Matrix.scaleM(model, 0, sx, sy, sz)
    }

    private fun draw(
        vp: FloatArray, sh: Shader3D, m: Mesh3D,
        r: Float, g: Float, b: Float, spec: Float, shine: Float,
        er: Float = 0f, eg: Float = 0f, eb: Float = 0f
    ) {
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0)
        Matrix.invertM(invM, 0, model, 0)
        Matrix.transposeM(normM, 0, invM, 0)
        GLES20.glUniformMatrix4fv(sh.uMVP, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(sh.uModel, 1, false, model, 0)
        GLES20.glUniformMatrix4fv(sh.uNormMat, 1, false, normM, 0)
        GLES20.glUniform4f(sh.uColor, r, g, b, 1f)
        GLES20.glUniform1f(sh.uSpec, spec)
        GLES20.glUniform1f(sh.uShine, shine)
        GLES20.glUniform3f(sh.uEmit, er, eg, eb)
        m.draw(sh)
    }
}
