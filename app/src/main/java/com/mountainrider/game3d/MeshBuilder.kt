package com.mountainrider.game3d

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/** CPU mesh builder with flat normals. Reuse one instance; clear() between meshes. */
class MeshBuilder {
    var buf = FloatArray(1 shl 14)
    var n = 0

    fun clear() {
        n = 0
    }

    private fun ensure(extra: Int) {
        if (n + extra > buf.size) {
            var s = buf.size * 2
            while (s < n + extra) s *= 2
            buf = buf.copyOf(s)
        }
    }

    fun vtx(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, c: FloatArray) {
        ensure(10)
        buf[n] = x
        buf[n + 1] = y
        buf[n + 2] = z
        buf[n + 3] = nx
        buf[n + 4] = ny
        buf[n + 5] = nz
        buf[n + 6] = c[0]
        buf[n + 7] = c[1]
        buf[n + 8] = c[2]
        buf[n + 9] = c[3]
        n += 10
    }

    fun tri(
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float,
        c: FloatArray
    ) {
        val ux = bx - ax
        val uy = by - ay
        val uz = bz - az
        val vx = cx - ax
        val vy = cy - ay
        val vz = cz - az
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len < 1e-7f) return
        nx /= len
        ny /= len
        nz /= len
        vtx(ax, ay, az, nx, ny, nz, c)
        vtx(bx, by, bz, nx, ny, nz, c)
        vtx(cx, cy, cz, nx, ny, nz, c)
    }

    fun quad(
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float,
        dx: Float, dy: Float, dz: Float,
        c: FloatArray
    ) {
        tri(ax, ay, az, bx, by, bz, cx, cy, cz, c)
        tri(ax, ay, az, cx, cy, cz, dx, dy, dz, c)
    }

    fun box(cx: Float, cy: Float, cz: Float, hx: Float, hy: Float, hz: Float, c: FloatArray) {
        val x0 = cx - hx
        val x1 = cx + hx
        val y0 = cy - hy
        val y1 = cy + hy
        val z0 = cz - hz
        val z1 = cz + hz
        quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, c)
        quad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, c)
        quad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, c)
        quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, c)
        quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, c)
        quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, c)
    }

    /** Cone standing on (cx,cy,cz), side faces only. */
    fun cone(cx: Float, cy: Float, cz: Float, r: Float, h: Float, sides: Int, c: FloatArray) {
        for (i in 0 until sides) {
            val a0 = TWO_PI * i / sides
            val a1 = TWO_PI * (i + 1) / sides
            tri(
                cx + r * cos(a0), cy, cz + r * sin(a0),
                cx + r * cos(a1), cy, cz + r * sin(a1),
                cx, cy + h, cz,
                c
            )
        }
    }

    /** Pine tree: trunk plus three stacked cones. s scales the whole tree. */
    fun pine(cx: Float, cy: Float, cz: Float, s: Float, leaf: FloatArray, leafDark: FloatArray, trunk: FloatArray) {
        box(cx, cy + 0.7f * s, cz, 0.18f * s, 0.7f * s, 0.18f * s, trunk)
        cone(cx, cy + 1.0f * s, cz, 1.7f * s, 2.2f * s, 6, leafDark)
        cone(cx, cy + 2.3f * s, cz, 1.3f * s, 2.0f * s, 6, leaf)
        cone(cx, cy + 3.5f * s, cz, 0.8f * s, 1.7f * s, 6, leaf)
    }

    /** Low-poly rock resting on the ground at (cx,cy,cz). */
    fun rock(cx: Float, cy: Float, cz: Float, r: Float, j: Float, c: FloatArray) {
        val ring = 5
        val px = FloatArray(ring)
        val pz = FloatArray(ring)
        for (i in 0 until ring) {
            val a = TWO_PI * i / ring + j
            val f = frac(sin(i * 12.9898f + j * 78.233f) * 43758.5453f)
            val rr = r * (0.8f + 0.35f * f)
            px[i] = cx + rr * cos(a)
            pz[i] = cz + rr * sin(a)
        }
        val topY = cy + r * 0.95f
        val ringY = cy + r * 0.25f
        for (i in 0 until ring) {
            val k = (i + 1) % ring
            tri(cx, topY, cz, px[i], ringY, pz[i], px[k], ringY, pz[k], c)
        }
        // Side walls down to the ground
        for (i in 0 until ring) {
            val k = (i + 1) % ring
            tri(px[i], ringY, pz[i], px[i], cy, pz[i], px[k], cy, pz[k], c)
            tri(px[i], ringY, pz[i], px[k], cy, pz[k], px[k], ringY, pz[k], c)
        }
    }

    /** Wheel with its axle along X, centred at (cx,cy,cz). */
    fun wheel(
        cx: Float, cy: Float, cz: Float, r: Float, w: Float,
        tyre: FloatArray, rim: FloatArray, marker: FloatArray
    ) {
        val n = 14
        val hx = w * 0.5f
        for (i in 0 until n) {
            val a0 = TWO_PI * i / n
            val a1 = TWO_PI * (i + 1) / n
            val y0 = cy + r * cos(a0)
            val z0 = cz + r * sin(a0)
            val y1 = cy + r * cos(a1)
            val z1 = cz + r * sin(a1)
            quad(cx - hx, y0, z0, cx + hx, y0, z0, cx + hx, y1, z1, cx - hx, y1, z1, tyre)
            for (s in 0..1) {
                val xs = if (s == 0) cx - hx else cx + hx
                tri(xs, cy, cz, xs, y0, z0, xs, y1, z1, rim)
            }
        }
        for (s in 0..1) {
            val xs = if (s == 0) cx - hx - 0.004f else cx + hx + 0.004f
            quad(
                xs, cy + 0.12f * r, cz - 0.07f * r,
                xs, cy + 0.12f * r, cz + 0.07f * r,
                xs, cy + 0.95f * r, cz + 0.07f * r,
                xs, cy + 0.95f * r, cz - 0.07f * r,
                marker
            )
        }
    }

    /** Thin flat box-like strip for handlebars and such, between two points in the YZ plane. */
    fun bar(x: Float, y0: Float, z0: Float, y1: Float, z1: Float, thick: Float, c: FloatArray) {
        val dy = y1 - y0
        val dz = z1 - z0
        val len = sqrt(dy * dy + dz * dz)
        if (len < 1e-5f) return
        // perpendicular in YZ
        val py = -dz / len * thick
        val pz = dy / len * thick
        val ax = x - thick
        val bx = x + thick
        quad(ax, y0 + py, z0 + pz, bx, y0 + py, z0 + pz, bx, y1 + py, z1 + pz, ax, y1 + py, z1 + pz, c)
        quad(ax, y0 - py, z0 - pz, bx, y0 - py, z0 - pz, bx, y1 - py, z1 - pz, ax, y1 - py, z1 - pz, c)
        quad(ax, y0 + py, z0 + pz, ax, y0 - py, z0 - pz, ax, y1 - py, z1 - pz, ax, y1 + py, z1 + pz, c)
        quad(bx, y0 + py, z0 + pz, bx, y0 - py, z0 - pz, bx, y1 - py, z1 - pz, bx, y1 + py, z1 + pz, c)
    }

    companion object {
        const val TWO_PI = 6.2831855f

        fun frac(x: Float): Float = x - floor(x)
    }
}
