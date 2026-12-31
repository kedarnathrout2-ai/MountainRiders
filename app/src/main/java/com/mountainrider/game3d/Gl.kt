package com.mountainrider.game3d

import android.opengl.GLES20
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

object Shaders {
    val SCENE_VS = """
attribute vec3 aPos;
attribute vec3 aNormal;
attribute vec4 aColor;
uniform mat4 uVP;
uniform mat4 uModel;
uniform vec3 uEye;
uniform vec3 uLightDir;
uniform vec3 uLightCol;
uniform float uAmbient;
uniform vec3 uFogColor;
uniform float uFogNear;
uniform float uFogFar;
uniform float uFogOn;
uniform float uLit;
uniform float uAlpha;
uniform float uShine;
uniform float uEmit;
varying vec4 vColor;
void main() {
    vec4 wp = uModel * vec4(aPos, 1.0);
    gl_Position = uVP * wp;
    vec3 n = normalize(mat3(uModel) * aNormal);
    float lam = abs(dot(n, uLightDir));
    vec3 lit = (uLit > 0.5) ? (vec3(uAmbient) + uLightCol * lam) : vec3(1.0);
    vec3 col = aColor.rgb * lit;
    if (uLit > 0.5 && uShine > 0.0) {
        vec3 V = normalize(uEye - wp.xyz);
        vec3 H = normalize(uLightDir + V);
        float spec = pow(max(abs(dot(n, H)), 0.0), 18.0 + 60.0 * uShine);
        float rim = pow(1.0 - max(abs(dot(n, V)), 0.0), 3.0);
        col += uLightCol * spec * uShine * 0.8 + vec3(0.1) * rim * uShine;
    }
    col += aColor.rgb * uEmit;
    float d = distance(wp.xyz, uEye);
    float f = (uFogOn > 0.5) ? clamp((d - uFogNear) / (uFogFar - uFogNear), 0.0, 1.0) : 0.0;
    vColor = vec4(mix(col, uFogColor, f), aColor.a * uAlpha);
}
"""

    val SCENE_FS = """
precision mediump float;
varying vec4 vColor;
void main() {
    gl_FragColor = vColor;
}
"""

    val SKY_VS = """
attribute vec3 aPos;
uniform mat4 uVP;
uniform vec3 uEye;
uniform vec3 uHor;
uniform vec3 uTop;
varying vec3 vCol;
void main() {
    vec4 p = uVP * vec4(aPos + uEye, 1.0);
    gl_Position = p.xyww;
    float h = clamp(aPos.y / 1500.0, 0.0, 1.0);
    vCol = mix(uHor, uTop, sqrt(h));
}
"""

    val SKY_FS = """
precision mediump float;
varying vec3 vCol;
void main() {
    gl_FragColor = vec4(vCol, 1.0);
}
"""
}

object Gl {
    private const val TAG = "MR3D"

    fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val st = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, st, 0)
        if (st[0] == 0) {
            Log.e(TAG, "shader compile failed: " + GLES20.glGetShaderInfoLog(s))
        }
        return s
    }

    fun program(vs: String, fs: String): Int {
        val v = compile(GLES20.GL_VERTEX_SHADER, vs)
        val f = compile(GLES20.GL_FRAGMENT_SHADER, fs)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, v)
        GLES20.glAttachShader(p, f)
        GLES20.glLinkProgram(p)
        val st = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, st, 0)
        if (st[0] == 0) {
            Log.e(TAG, "program link failed: " + GLES20.glGetProgramInfoLog(p))
        }
        return p
    }

    fun newBuffer(): Int {
        val a = IntArray(1)
        GLES20.glGenBuffers(1, a, 0)
        return a[0]
    }
}

/** Scene program: aPos, aNormal, aColor. */
class SceneProg {
    val id: Int = Gl.program(Shaders.SCENE_VS, Shaders.SCENE_FS)
    val aPos = GLES20.glGetAttribLocation(id, "aPos")
    val aNormal = GLES20.glGetAttribLocation(id, "aNormal")
    val aColor = GLES20.glGetAttribLocation(id, "aColor")
    val uVP = GLES20.glGetUniformLocation(id, "uVP")
    val uModel = GLES20.glGetUniformLocation(id, "uModel")
    val uEye = GLES20.glGetUniformLocation(id, "uEye")
    val uLightDir = GLES20.glGetUniformLocation(id, "uLightDir")
    val uLightCol = GLES20.glGetUniformLocation(id, "uLightCol")
    val uAmbient = GLES20.glGetUniformLocation(id, "uAmbient")
    val uFogColor = GLES20.glGetUniformLocation(id, "uFogColor")
    val uFogNear = GLES20.glGetUniformLocation(id, "uFogNear")
    val uFogFar = GLES20.glGetUniformLocation(id, "uFogFar")
    val uFogOn = GLES20.glGetUniformLocation(id, "uFogOn")
    val uLit = GLES20.glGetUniformLocation(id, "uLit")
    val uAlpha = GLES20.glGetUniformLocation(id, "uAlpha")
    val uShine = GLES20.glGetUniformLocation(id, "uShine")
    val uEmit = GLES20.glGetUniformLocation(id, "uEmit")
}

/** Sky program: aPos only. */
class SkyProg {
    val id: Int = Gl.program(Shaders.SKY_VS, Shaders.SKY_FS)
    val aPos = GLES20.glGetAttribLocation(id, "aPos")
    val uVP = GLES20.glGetUniformLocation(id, "uVP")
    val uEye = GLES20.glGetUniformLocation(id, "uEye")
    val uHor = GLES20.glGetUniformLocation(id, "uHor")
    val uTop = GLES20.glGetUniformLocation(id, "uTop")
}

/** Static vertex buffer. Layout per vertex: pos(3) normal(3) colour(4) = 10 floats. */
class GlMesh(data: FloatArray, count: Int) {
    private val vbo: Int = Gl.newBuffer()
    val vertexCount: Int = count / 10

    init {
        val bb = ByteBuffer.allocateDirect(maxOf(count, 1) * 4).order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        fb.put(data, 0, count)
        fb.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, count * 4, fb, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
    }

    fun bind(aPos: Int, aNormal: Int, aColor: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        if (aPos >= 0) {
            GLES20.glEnableVertexAttribArray(aPos)
            GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 40, 0)
        }
        if (aNormal >= 0) {
            GLES20.glEnableVertexAttribArray(aNormal)
            GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, 40, 12)
        }
        if (aColor >= 0) {
            GLES20.glEnableVertexAttribArray(aColor)
            GLES20.glVertexAttribPointer(aColor, 4, GLES20.GL_FLOAT, false, 40, 24)
        }
    }

    fun delete() {
        val a = intArrayOf(vbo)
        GLES20.glDeleteBuffers(1, a, 0)
    }
}

/** Reusable dynamic buffer for particles, re-uploaded each frame. */
class DynMesh(initialFloats: Int) {
    private val vbo: Int = Gl.newBuffer()
    private var bb: ByteBuffer = ByteBuffer.allocateDirect(initialFloats * 4).order(ByteOrder.nativeOrder())
    private var fb: FloatBuffer = bb.asFloatBuffer()
    var vertexCount = 0

    fun upload(data: FloatArray, count: Int) {
        if (count * 4 > bb.capacity()) {
            bb = ByteBuffer.allocateDirect(count * 4 * 2).order(ByteOrder.nativeOrder())
            fb = bb.asFloatBuffer()
        }
        fb.clear()
        fb.put(data, 0, count)
        fb.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, count * 4, fb, GLES20.GL_DYNAMIC_DRAW)
        vertexCount = count / 10
    }

    fun bind(aPos: Int, aNormal: Int, aColor: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        if (aPos >= 0) {
            GLES20.glEnableVertexAttribArray(aPos)
            GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 40, 0)
        }
        if (aNormal >= 0) {
            GLES20.glEnableVertexAttribArray(aNormal)
            GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, 40, 12)
        }
        if (aColor >= 0) {
            GLES20.glEnableVertexAttribArray(aColor)
            GLES20.glVertexAttribPointer(aColor, 4, GLES20.GL_FLOAT, false, 40, 24)
        }
    }
}
