package com.mountainrider.game3d

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

fun rgba(r: Float, g: Float, b: Float, a: Float = 1f): FloatArray = floatArrayOf(r, g, b, a)

class MapPalette(
    val grass: FloatArray,
    val grassDark: FloatArray,
    val rock: FloatArray,
    val snow: FloatArray,
    val road: FloatArray,
    val leaf: FloatArray,
    val leafDark: FloatArray,
    val trunk: FloatArray,
    val skyTop: FloatArray,
    val skyHor: FloatArray,
    val fog: FloatArray,
    val snowLine: Float,
    val peak: FloatArray
)

class Obs {
    var x = 0f
    var z = 0f
    var y = 0f
    var kind = 0
    var s = 1f
}

class ChunkEntry(val cx: Int, val cz: Int, val mesh: GlMesh?)

/** Seeded procedural mountain road. Heights are analytic so chunks and collisions agree. */
class Terrain(val seed: Int, val pal: MapPalette, val density: Float) {
    private val mb = MeshBuilder()
    private val gh = FloatArray(81)
    private val obsTmp = Obs()
    val chunks = HashMap<Long, ChunkEntry>()
    val roadRows = HashMap<Int, GlMesh?>()
    val peaks = HashMap<Long, GlMesh?>()
    var clouds: GlMesh? = null
    private var cloudsBuilt = false

    companion object {
        const val CH = 32
        const val CELL = 4f

        fun key(a: Int, b: Int): Long = (a.toLong() shl 32) or (b.toLong() and 0xffffffffL)

        fun hash(x: Int, z: Int, s: Int): Float {
            var h = x * 374761393 + z * 668265263 + s * 1442695041
            h = (h xor (h ushr 13)) * 1274126177
            h = h xor (h ushr 16)
            return (h and 0x7fffffff).toFloat() / 2147483647f
        }

        private fun vnoise(x: Float, z: Float, s: Int): Float {
            val fx = floor(x)
            val fz = floor(z)
            val ix = fx.toInt()
            val iz = fz.toInt()
            val tx = x - fx
            val tz = z - fz
            val ux = tx * tx * (3f - 2f * tx)
            val uz = tz * tz * (3f - 2f * tz)
            val a = hash(ix, iz, s)
            val b = hash(ix + 1, iz, s)
            val c = hash(ix, iz + 1, s)
            val d = hash(ix + 1, iz + 1, s)
            val ab = a + (b - a) * ux
            val cd = c + (d - c) * ux
            return ab + (cd - ab) * uz
        }

        fun fbm(x: Float, z: Float, s: Int): Float {
            var sum = 0f
            var amp = 0.5f
            var f = 1f
            var norm = 0f
            for (o in 0 until 3) {
                sum += amp * vnoise(x * f, z * f, s + o * 17)
                norm += amp
                amp *= 0.5f
                f *= 2f
            }
            return sum / norm
        }

        fun roadX(z: Float): Float = 38f * sin(z * 0.011f) + 16f * sin(z * 0.0271f + 0.7f)

        fun roadDX(z: Float): Float = 38f * 0.011f * cos(z * 0.011f) + 16f * 0.0271f * cos(z * 0.0271f + 0.7f)
    }

    fun rawH(x: Float, z: Float): Float {
        val f = fbm(x * 0.0045f, z * 0.0045f, seed)
        val base = Math.pow(f.toDouble(), 2.2).toFloat() * 120f - 12f
        return base + (fbm(x * 0.03f, z * 0.03f, seed + 3) - 0.5f) * 5f
    }

    fun roadY(z: Float): Float = rawH(roadX(z), z)

    fun height(x: Float, z: Float): Float {
        val d = abs(x - roadX(z))
        val t = ((d - 6f) / 8f).coerceIn(0f, 1f)
        val s = t * t * (3f - 2f * t)
        val ry = roadY(z)
        return ry + (rawH(x, z) - ry) * s
    }

    /** Deterministic obstacle for a 4 m cell. Returns false if the cell is empty. */
    fun obsAt(ix: Int, iz: Int, out: Obs): Boolean {
        if (hash(ix, iz, seed + 101) > density * 0.10f) return false
        val ox = ix * CELL + hash(ix, iz, seed + 102) * CELL
        val oz = iz * CELL + hash(ix, iz, seed + 103) * CELL
        val dx = abs(ox - roadX(oz))
        val y = height(ox, oz)
        val rock = hash(ix, iz, seed + 104) < 0.3f
        if (rock) {
            if (dx < 5.3f) return false
        } else {
            if (dx < 7.5f || y > 95f) return false
        }
        out.x = ox
        out.z = oz
        out.y = y
        out.kind = if (rock) 1 else 0
        out.s = 0.8f + hash(ix, iz, seed + 105) * 0.6f
        return true
    }

    private fun buildChunk(cx: Int, cz: Int): GlMesh? {
        val n = 9
        for (i in 0 until n) {
            for (j in 0 until n) {
                gh[i * n + j] = height((cx * CH).toFloat() + i * CELL, (cz * CH).toFloat() + j * CELL)
            }
        }
        mb.clear()
        for (i in 0 until 8) {
            for (j in 0 until 8) {
                val x0 = (cx * CH).toFloat() + i * CELL
                val z0 = (cz * CH).toFloat() + j * CELL
                val x1 = x0 + CELL
                val z1 = z0 + CELL
                val h00 = gh[i * n + j]
                val h10 = gh[(i + 1) * n + j]
                val h01 = gh[i * n + j + 1]
                val h11 = gh[(i + 1) * n + j + 1]
                val gx = ((h10 - h00) + (h11 - h01)) * 0.5f / CELL
                val gz = ((h01 - h00) + (h11 - h10)) * 0.5f / CELL
                val slope = sqrt(gx * gx + gz * gz)
                val avg = (h00 + h10 + h01 + h11) * 0.25f
                val ix = cx * 8 + i
                val iz = cz * 8 + j
                val col = when {
                    slope > 0.85f -> pal.rock
                    avg > pal.snowLine -> pal.snow
                    hash(ix, iz, seed + 7) > 0.5f -> pal.grass
                    else -> pal.grassDark
                }
                mb.quad(x0, h00, z0, x1, h10, z0, x1, h11, z1, x0, h01, z1, col)
            }
        }
        for (i in 0 until 8) {
            for (j in 0 until 8) {
                val ix = cx * 8 + i
                val iz = cz * 8 + j
                if (obsAt(ix, iz, obsTmp)) {
                    if (obsTmp.kind == 1) {
                        mb.rock(obsTmp.x, obsTmp.y, obsTmp.z, 1.0f * obsTmp.s, obsTmp.s * 2f, pal.rock)
                    } else {
                        mb.pine(obsTmp.x, obsTmp.y, obsTmp.z, obsTmp.s, pal.leaf, pal.leafDark, pal.trunk)
                    }
                }
            }
        }
        return if (mb.n == 0) null else GlMesh(mb.buf, mb.n)
    }

    private fun buildRoad(row: Int): GlMesh? {
        mb.clear()
        val z00 = (row * CH).toFloat()
        for (k in 0 until 16) {
            val z0 = z00 + k * 2f
            val z1 = z0 + 2f
            val rx0 = roadX(z0)
            val rx1 = roadX(z1)
            val y0 = roadY(z0) + 0.3f
            val y1 = roadY(z1) + 0.3f
            mb.quad(rx0 - 4.5f, y0, z0, rx0 + 4.5f, y0, z0, rx1 + 4.5f, y1, z1, rx1 - 4.5f, y1, z1, pal.road)
            val l0 = y0 + 0.05f
            val l1 = y1 + 0.05f
            val white = LINE_COL
            mb.quad(rx0 - 4.5f, l0, z0, rx0 - 4.1f, l0, z0, rx1 - 4.1f, l1, z1, rx1 - 4.5f, l1, z1, white)
            mb.quad(rx0 + 4.1f, l0, z0, rx0 + 4.5f, l0, z0, rx1 + 4.5f, l1, z1, rx1 + 4.1f, l1, z1, white)
            if ((floor(z0 / 4f).toInt() and 1) == 0) {
                mb.quad(rx0 - 0.15f, l0, z0, rx0 + 0.15f, l0, z0, rx1 + 0.15f, l1, z1, rx1 - 0.15f, l1, z1, white)
            }
        }
        return if (mb.n == 0) null else GlMesh(mb.buf, mb.n)
    }

    private fun buildPeaks(ix: Int, iz: Int): GlMesh? {
        mb.clear()
        for (k in 0 until 2) {
            val h1 = hash(ix, iz, seed + 201 + k * 7)
            val h2 = hash(ix, iz, seed + 211 + k * 7)
            val h3 = hash(ix, iz, seed + 221 + k * 7)
            val px = ix * 240f + h1 * 240f
            val pz = iz * 240f + h2 * 240f
            if (abs(px - roadX(pz)) < 140f) continue
            val r = 55f + h3 * 45f
            val hh = 150f + h1 * 110f
            mb.cone(px, -5f, pz, r, hh, 7, pal.peak)
            mb.cone(px, -5f + 0.67f * hh, pz, r * 0.33f, hh * 0.33f, 7, pal.snow)
        }
        return if (mb.n == 0) null else GlMesh(mb.buf, mb.n)
    }

    private fun buildClouds() {
        mb.clear()
        val c = rgba(1f, 1f, 1f, 0.85f)
        for (n in 0 until 14) {
            val cxC = hash(n, 1, seed + 301) * 1200f
            val czC = hash(n, 2, seed + 302) * 1200f
            val yC = 150f + hash(n, 3, seed + 303) * 50f
            for (k in 0 until 4) {
                val ox = (hash(n, k, seed + 310) - 0.5f) * 60f
                val oz = (hash(n, k, seed + 320) - 0.5f) * 30f
                val hx = 12f + hash(n, k, seed + 330) * 10f
                mb.box(cxC + ox, yC, czC + oz, hx, 4f, hx * 0.6f, c)
            }
        }
        clouds = if (mb.n == 0) null else GlMesh(mb.buf, mb.n)
    }

    /** Builds missing pieces around the camera (budget per frame) and frees far ones. */
    fun update(camX: Float, camZ: Float, rings: Int, budget: Int) {
        var builds = 0
        val cx0 = floor(camX / CH).toInt()
        val cz0 = floor(camZ / CH).toInt()
        if (!cloudsBuilt) {
            buildClouds()
            cloudsBuilt = true
        }
        for (cz in (cz0 - 2)..(cz0 + rings + 1)) {
            for (cx in (cx0 - rings)..(cx0 + rings)) {
                val k = key(cx, cz)
                if (!chunks.containsKey(k) && builds < budget) {
                    chunks[k] = ChunkEntry(cx, cz, buildChunk(cx, cz))
                    builds++
                }
            }
            if (!roadRows.containsKey(cz) && builds < budget) {
                roadRows[cz] = buildRoad(cz)
                builds++
            }
        }
        val px0 = floor(camX / 240f).toInt()
        val pz0 = floor(camZ / 240f).toInt()
        for (ix in (px0 - 2)..(px0 + 2)) {
            for (iz in (pz0 - 2)..(pz0 + 2)) {
                val k = key(ix, iz)
                if (!peaks.containsKey(k) && builds < budget) {
                    peaks[k] = buildPeaks(ix, iz)
                    builds++
                }
            }
        }
        val itc = chunks.entries.iterator()
        while (itc.hasNext()) {
            val e = itc.next().value
            if (e.cx < cx0 - rings - 2 || e.cx > cx0 + rings + 2 || e.cz < cz0 - 3 || e.cz > cz0 + rings + 3) {
                e.mesh?.delete()
                itc.remove()
            }
        }
        val itr = roadRows.entries.iterator()
        while (itr.hasNext()) {
            val e = itr.next()
            if (e.key < cz0 - 3 || e.key > cz0 + rings + 3) {
                e.value?.delete()
                itr.remove()
            }
        }
        val itp = peaks.entries.iterator()
        while (itp.hasNext()) {
            val e = itp.next()
            val ix = (e.key shr 32).toInt()
            val iz = e.key.toInt()
            if (ix < px0 - 3 || ix > px0 + 3 || iz < pz0 - 3 || iz > pz0 + 3) {
                e.value?.delete()
                itp.remove()
            }
        }
    }

    fun release() {
        for (e in chunks.values) e.mesh?.delete()
        chunks.clear()
        for (m in roadRows.values) m?.delete()
        roadRows.clear()
        for (m in peaks.values) m?.delete()
        peaks.clear()
        clouds?.delete()
        clouds = null
        cloudsBuilt = false
    }

    private val LINE_COL = rgba(0.95f, 0.95f, 0.95f)
}
