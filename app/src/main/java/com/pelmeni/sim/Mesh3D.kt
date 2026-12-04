package com.pelmeni.sim

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.*

class Mesh3D(data: FloatArray) {
    private val count = data.size / 6
    private val buf: FloatBuffer = ByteBuffer.allocateDirect(data.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data); position(0)
        }

    fun draw(sh: Shader3D) {
        buf.position(0)
        GLES20.glEnableVertexAttribArray(sh.aPos)
        GLES20.glVertexAttribPointer(sh.aPos, 3, GLES20.GL_FLOAT, false, 24, buf)
        buf.position(3)
        GLES20.glEnableVertexAttribArray(sh.aNorm)
        GLES20.glVertexAttribPointer(sh.aNorm, 3, GLES20.GL_FLOAT, false, 24, buf)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
    }

    companion object {
        private const val TAU = (PI * 2.0).toFloat()

        private fun grid(us: Int, vs: Int, fn: (Float, Float) -> FloatArray): FloatArray {
            val pts = Array(us + 1) { i -> Array(vs + 1) { j -> fn(i.toFloat() / us, j.toFloat() / vs) } }
            val nrm = Array(us + 1) { Array(vs + 1) { FloatArray(3) } }
            fun addN(i: Int, j: Int, c: FloatArray) {
                nrm[i][j][0] += c[0]; nrm[i][j][1] += c[1]; nrm[i][j][2] += c[2]
            }
            for (i in 0 until us) for (j in 0 until vs) {
                val a = pts[i][j]; val b = pts[i + 1][j]; val c = pts[i + 1][j + 1]; val d = pts[i][j + 1]
                val n1 = cross(a, b, c); addN(i, j, n1); addN(i + 1, j, n1); addN(i + 1, j + 1, n1)
                val n2 = cross(a, c, d); addN(i, j, n2); addN(i + 1, j + 1, n2); addN(i, j + 1, n2)
            }
            for (i in 0..us) for (j in 0..vs) {
                val v = nrm[i][j]
                val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
                if (l > 1e-5f) { v[0] /= l; v[1] /= l; v[2] /= l } else { v[1] = 1f }
            }
            val out = FloatArray(us * vs * 36)
            var k = 0
            fun put(i: Int, j: Int) {
                val p = pts[i][j]; val n = nrm[i][j]
                out[k++] = p[0]; out[k++] = p[1]; out[k++] = p[2]
                out[k++] = n[0]; out[k++] = n[1]; out[k++] = n[2]
            }
            for (i in 0 until us) for (j in 0 until vs) {
                put(i, j); put(i + 1, j); put(i + 1, j + 1)
                put(i, j); put(i + 1, j + 1); put(i, j + 1)
            }
            return out
        }

        private fun cross(a: FloatArray, b: FloatArray, c: FloatArray): FloatArray {
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
            val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
            return floatArrayOf(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx)
        }

        private fun merge(vararg parts: FloatArray): Mesh3D {
            val res = FloatArray(parts.sumOf { it.size })
            var off = 0
            for (p in parts) { System.arraycopy(p, 0, res, off, p.size); off += p.size }
            return Mesh3D(res)
        }

        fun box(w: Float = 1f, h: Float = 1f, d: Float = 1f): Mesh3D {
            val x = w * 0.5f; val y = h * 0.5f; val z = d * 0.5f
            val out = FloatArray(36 * 6)
            var k = 0
            fun v(px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float) {
                out[k++] = px; out[k++] = py; out[k++] = pz
                out[k++] = nx; out[k++] = ny; out[k++] = nz
            }
            fun quad(a: FloatArray, b: FloatArray, c: FloatArray, e: FloatArray, nx: Float, ny: Float, nz: Float) {
                v(a[0], a[1], a[2], nx, ny, nz); v(b[0], b[1], b[2], nx, ny, nz); v(c[0], c[1], c[2], nx, ny, nz)
                v(a[0], a[1], a[2], nx, ny, nz); v(c[0], c[1], c[2], nx, ny, nz); v(e[0], e[1], e[2], nx, ny, nz)
            }
            quad(floatArrayOf(-x,-y, z), floatArrayOf( x,-y, z), floatArrayOf( x, y, z), floatArrayOf(-x, y, z), 0f, 0f, 1f)
            quad(floatArrayOf( x,-y,-z), floatArrayOf(-x,-y,-z), floatArrayOf(-x, y,-z), floatArrayOf( x, y,-z), 0f, 0f,-1f)
            quad(floatArrayOf( x,-y, z), floatArrayOf( x,-y,-z), floatArrayOf( x, y,-z), floatArrayOf( x, y, z), 1f, 0f, 0f)
            quad(floatArrayOf(-x,-y,-z), floatArrayOf(-x,-y, z), floatArrayOf(-x, y, z), floatArrayOf(-x, y,-z),-1f, 0f, 0f)
            quad(floatArrayOf(-x, y, z), floatArrayOf( x, y, z), floatArrayOf( x, y,-z), floatArrayOf(-x, y,-z), 0f, 1f, 0f)
            quad(floatArrayOf(-x,-y,-z), floatArrayOf( x,-y,-z), floatArrayOf( x,-y, z), floatArrayOf(-x,-y, z), 0f,-1f, 0f)
            return Mesh3D(out)
        }

        fun cylinder(r0: Float, r1: Float, y0: Float, y1: Float, segs: Int = 32) = Mesh3D(
            grid(segs, 2) { u, v ->
                val a = u * TAU; val r = r0 + (r1 - r0) * v
                floatArrayOf(cos(a) * r, y0 + (y1 - y0) * v, sin(a) * r)
            }
        )

        fun disc(rIn: Float, rOut: Float, y: Float, segs: Int = 36, rings: Int = 1) = Mesh3D(
            grid(segs, rings) { u, v ->
                val a = u * TAU; val r = rIn + (rOut - rIn) * v
                floatArrayOf(cos(a) * r, y, sin(a) * r)
            }
        )

        fun sphere(rx: Float = 1f, ry: Float = 1f, rz: Float = 1f, segs: Int = 14, rings: Int = 10) = Mesh3D(
            grid(segs, rings) { u, v ->
                val a = u * TAU; val b = (v - 0.5f) * PI.toFloat()
                floatArrayOf(cos(b) * cos(a) * rx, sin(b) * ry, cos(b) * sin(a) * rz)
            }
        )

        fun torus(rMajor: Float, rMinor: Float, segs: Int = 36, tube: Int = 10) = Mesh3D(
            grid(segs, tube) { u, v ->
                val a = u * TAU; val b = v * TAU
                val r = rMajor + cos(b) * rMinor
                floatArrayOf(cos(a) * r, sin(b) * rMinor, sin(a) * r)
            }
        )

        fun handle(): Mesh3D = Mesh3D(
            grid(16, 8) { u, v ->
                val t = (u - 0.5f) * PI.toFloat()
                val cx = cos(t) * 0.24f; val cz = sin(t) * 0.26f
                val b = v * TAU; val rr = 0.036f
                floatArrayOf(cx + cos(t) * cos(b) * rr, sin(b) * rr, cz + sin(t) * cos(b) * rr)
            }
        )

        fun pelmen(): Mesh3D {
            val body = grid(14, 8) { u, v ->
                val a = u * TAU; val b = (v - 0.5f) * PI.toFloat()
                val x = cos(b) * cos(a) * 0.13f
                val y = sin(b) * 0.064f
                val z = cos(b) * sin(a) * 0.098f + x * x * 1.15f
                floatArrayOf(x, y, z)
            }
            val rim = grid(16, 6) { u, v ->
                val th = -0.35f + u * (PI.toFloat() + 0.7f)
                val crimp = 0.008f * sin(th * 9f)
                val taper = sin(u * PI.toFloat()).coerceAtLeast(0.25f)
                val rx = cos(th) * (0.128f + crimp)
                val rz = -sin(th) * (0.11f + crimp) + 0.025f
                val b = v * TAU
                val tr = 0.028f * taper; val ty = 0.019f * taper
                floatArrayOf(rx + cos(th) * cos(b) * tr, sin(b) * ty + 0.005f, rz - sin(th) * cos(b) * tr)
            }
            return merge(body, rim)
        }

        fun leaf(): Mesh3D = Mesh3D(
            grid(8, 5) { u, v ->
                val x = (u - 0.5f) * 0.22f
                val width = sin(u * PI.toFloat()) * 0.09f
                val z = (v - 0.5f) * width
                val y = sin(u * PI.toFloat()) * 0.018f - abs(z) * 0.15f
                floatArrayOf(x, y, z)
            }
        )
    }
}
