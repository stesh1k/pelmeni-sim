package com.pelmeni.sim

import android.opengl.GLES20

class Shader3D {
    val prog: Int
    val aPos: Int
    val aNorm: Int
    val uMVP: Int
    val uModel: Int
    val uNormMat: Int
    val uColor: Int
    val uCamPos: Int
    val uEmit: Int
    val uSpec: Int
    val uShine: Int
    val uHeat: Int
    val uTime: Int
    val uWave: Int

    init {
        val vs = compile(GLES20.GL_VERTEX_SHADER, VS_CODE)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, FS_CODE)
        prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)

        aPos = GLES20.glGetAttribLocation(prog, "aPos")
        aNorm = GLES20.glGetAttribLocation(prog, "aNorm")
        uMVP = GLES20.glGetUniformLocation(prog, "uMVP")
        uModel = GLES20.glGetUniformLocation(prog, "uModel")
        uNormMat = GLES20.glGetUniformLocation(prog, "uNormMat")
        uColor = GLES20.glGetUniformLocation(prog, "uColor")
        uCamPos = GLES20.glGetUniformLocation(prog, "uCamPos")
        uEmit = GLES20.glGetUniformLocation(prog, "uEmit")
        uSpec = GLES20.glGetUniformLocation(prog, "uSpec")
        uShine = GLES20.glGetUniformLocation(prog, "uShine")
        uHeat = GLES20.glGetUniformLocation(prog, "uHeat")
        uTime = GLES20.glGetUniformLocation(prog, "uTime")
        uWave = GLES20.glGetUniformLocation(prog, "uWave")
    }

    private fun compile(type: Int, src: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, src)
        GLES20.glCompileShader(id)
        return id
    }

    companion object {
        private const val VS_CODE = """
            uniform mat4 uMVP;
            uniform mat4 uModel;
            uniform mat4 uNormMat;
            uniform float uTime;
            uniform float uWave;
            attribute vec3 aPos;
            attribute vec3 aNorm;
            varying vec3 vWorldPos;
            varying vec3 vNorm;
            void main() {
                vec3 p = aPos;
                vec3 n = aNorm;
                if (uWave > 0.0001) {
                    float r = length(p.xz);
                    float w1 = sin(r * 13.0 - uTime * 6.5);
                    float w2 = cos(p.x * 8.0 + uTime * 4.5) * sin(p.z * 8.0 - uTime * 4.0);
                    p.y += (w1 * 0.65 + w2 * 0.55) * uWave;
                    float slope = -cos(r * 13.0 - uTime * 6.5) * uWave * 7.0;
                    n = normalize(vec3((p.x / (r + 0.02)) * slope, 1.0, (p.z / (r + 0.02)) * slope));
                }
                vec4 wp = uModel * vec4(p, 1.0);
                vWorldPos = wp.xyz;
                vNorm = normalize(mat3(uNormMat) * n);
                gl_Position = uMVP * vec4(p, 1.0);
            }
        """

        private const val FS_CODE = """
            precision mediump float;
            uniform vec4 uColor;
            uniform vec3 uCamPos;
            uniform vec3 uEmit;
            uniform float uSpec;
            uniform float uShine;
            uniform float uHeat;
            varying vec3 vWorldPos;
            varying vec3 vNorm;
            void main() {
                vec3 N = normalize(vNorm);
                if (!gl_FrontFacing) N = -N;
                vec3 V = normalize(uCamPos - vWorldPos);
                vec3 L1 = normalize(vec3(0.45, 0.92, 0.55));
                vec3 L2 = normalize(vec3(-0.65, 0.35, -0.45));
                float d1 = max(dot(N, L1), 0.0);
                float d2 = max(dot(N, L2), 0.0) * 0.32;
                vec3 H = normalize(L1 + V);
                float sp = pow(max(dot(N, H), 0.0), uShine) * uSpec;
                float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.22;
                float under = max(-N.y, 0.0) * uHeat * clamp(1.35 - vWorldPos.y, 0.0, 1.0);
                vec3 amb = mix(vec3(0.16, 0.17, 0.22), vec3(0.32, 0.33, 0.38), N.y * 0.5 + 0.5);
                vec3 col = uColor.rgb * (amb + vec3(0.88, 0.85, 0.80) * d1 + vec3(0.55, 0.68, 0.90) * d2);
                col += vec3(1.0, 0.96, 0.90) * sp + vec3(0.65, 0.78, 1.0) * rim;
                col += vec3(1.0, 0.35, 0.05) * under + uEmit;
                gl_FragColor = vec4(col, uColor.a);
            }
        """
    }
}
