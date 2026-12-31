package com.mountainrider.game3d

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Column-major 4x4 matrix helpers. Used on the GL thread, no per-call allocation. */
object Mat {
    private val tmp = FloatArray(16)

    fun identity(m: FloatArray) {
        for (i in 0 until 16) m[i] = 0f
        m[0] = 1f
        m[5] = 1f
        m[10] = 1f
        m[15] = 1f
    }

    /** out = a * b */
    fun mul(out: FloatArray, a: FloatArray, b: FloatArray) {
        for (c in 0 until 4) {
            for (r in 0 until 4) {
                var s = 0f
                for (k in 0 until 4) s += a[k * 4 + r] * b[c * 4 + k]
                tmp[c * 4 + r] = s
            }
        }
        System.arraycopy(tmp, 0, out, 0, 16)
    }

    fun translate(m: FloatArray, x: Float, y: Float, z: Float) {
        identity(m)
        m[12] = x
        m[13] = y
        m[14] = z
    }

    fun rotX(m: FloatArray, a: Float) {
        identity(m)
        val c = cos(a)
        val s = sin(a)
        m[5] = c
        m[6] = s
        m[9] = -s
        m[10] = c
    }

    fun rotY(m: FloatArray, a: Float) {
        identity(m)
        val c = cos(a)
        val s = sin(a)
        m[0] = c
        m[2] = -s
        m[8] = s
        m[10] = c
    }

    fun rotZ(m: FloatArray, a: Float) {
        identity(m)
        val c = cos(a)
        val s = sin(a)
        m[0] = c
        m[1] = s
        m[4] = -s
        m[5] = c
    }

    fun perspective(m: FloatArray, fovy: Float, aspect: Float, near: Float, far: Float) {
        for (i in 0 until 16) m[i] = 0f
        val f = 1f / tan(fovy * 0.5f)
        m[0] = f / aspect
        m[5] = f
        m[10] = (far + near) / (near - far)
        m[11] = -1f
        m[14] = (2f * far * near) / (near - far)
    }

    fun lookAt(m: FloatArray, ex: Float, ey: Float, ez: Float, tx: Float, ty: Float, tz: Float) {
        var fx = tx - ex
        var fy = ty - ey
        var fz = tz - ez
        var fl = sqrt(fx * fx + fy * fy + fz * fz)
        if (fl < 1e-6f) fl = 1e-6f
        fx /= fl
        fy /= fl
        fz /= fl
        // s = normalize(cross(f, up)), up = (0,1,0)
        var sx = -fz
        var sz = fx
        var sl = sqrt(sx * sx + sz * sz)
        if (sl < 1e-6f) {
            sx = 1f
            sz = 0f
            sl = 1f
        }
        sx /= sl
        sz /= sl
        val sy = 0f
        // u = cross(s, f)
        val ux = sy * fz - sz * fy
        val uy = sz * fx - sx * fz
        val uz = sx * fy - sy * fx
        m[0] = sx
        m[4] = sy
        m[8] = sz
        m[12] = -(sx * ex + sy * ey + sz * ez)
        m[1] = ux
        m[5] = uy
        m[9] = uz
        m[13] = -(ux * ex + uy * ey + uz * ez)
        m[2] = -fx
        m[6] = -fy
        m[10] = -fz
        m[14] = fx * ex + fy * ey + fz * ez
        m[3] = 0f
        m[7] = 0f
        m[11] = 0f
        m[15] = 1f
    }
}
