package com.mountainrider.game3d

import kotlin.math.floor
import kotlin.math.max

/**
 * Coins, fuel cans and nitro refills lying on the road. Every 60 m block of road is laid out
 * from a hash of its number, so the road can go on forever without storing anything. Items
 * taken in the current run are remembered here and dropped when the run restarts.
 *
 * Slots 0..4 are coins, slot 5 a fuel can (some blocks), slot 6 a nitro refill (some blocks).
 */
class Pickups {

    companion object {
        const val BLOCK = 60f
        const val SLOTS = 7
        const val FUEL = 5
        const val NITRO = 6
        const val MAX_VIS = 160
        private const val TAKE_R = 1.7f

        fun hash(b: Int, s: Int): Int {
            var h = b * 374761393 + s * 668265263
            h = (h xor (h ushr 13)) * 1274126177
            return h xor (h ushr 16)
        }

        private fun pick3(h: Int): Int = (h and 0x7fffffff) % 3
    }

    /** Counts gathered by the last call to collect(). */
    var cGot = 0
    var fGot = 0
    var nGot = 0

    private val taken = HashSet<Int>()
    private val tmp = FloatArray(2)

    private fun present(b: Int, s: Int): Boolean {
        if (s < 5) return true
        if (s == FUEL) return (hash(b, 7) and 0x7fffffff) % 6 == 0
        return (hash(b, 9) and 0x7fffffff) % 5 == 0
    }

    /** Writes the x and z of one slot in one block into out[0] and out[1]. */
    private fun slotPos(b: Int, s: Int, out: FloatArray) {
        val z0 = b * BLOCK
        if (s < 5) {
            val z = z0 + 6f + s * 11f
            val pat = pick3(hash(b, 1))
            val lat = when (pat) {
                0 -> 0f
                1 -> if (s % 2 == 0) -2.4f else 2.4f
                else -> (pick3(hash(b, 2)) - 1) * 2.2f
            }
            out[0] = Terrain.roadX(z) + lat
            out[1] = z
        } else if (s == FUEL) {
            val z = z0 + 30f
            out[0] = Terrain.roadX(z) + (pick3(hash(b, 3)) - 1) * 2f
            out[1] = z
        } else {
            val z = z0 + 50f
            out[0] = Terrain.roadX(z)
            out[1] = z
        }
    }

    fun kindOf(s: Int): Int = if (s < 5) 0 else if (s == FUEL) 1 else 2

    /** Checks the bike against nearby items. Sets cGot, fGot and nGot for this step only. */
    fun collect(px: Float, pz: Float) {
        cGot = 0
        fGot = 0
        nGot = 0
        val b0 = max(0, floor((pz - TAKE_R) / BLOCK).toInt())
        val b1 = floor((pz + TAKE_R) / BLOCK).toInt()
        for (b in b0..b1) {
            for (s in 0 until SLOTS) {
                if (!present(b, s)) continue
                val key = b * SLOTS + s
                if (taken.contains(key)) continue
                slotPos(b, s, tmp)
                val dx = px - tmp[0]
                val dz = pz - tmp[1]
                if (dx * dx + dz * dz > TAKE_R * TAKE_R) continue
                taken.add(key)
                if (s < 5) {
                    cGot++
                } else if (s == FUEL) {
                    fGot++
                } else {
                    nGot++
                }
            }
        }
    }

    /**
     * Items still to collect from a little behind the bike to well ahead of it.
     * Writes x, z and kind (0 coin, 1 fuel, 2 nitro) per item into out and returns the count.
     */
    fun visible(pz: Float, out: FloatArray): Int {
        var n = 0
        val b0 = max(0, floor((pz - 20f) / BLOCK).toInt())
        val b1 = floor((pz + 140f) / BLOCK).toInt()
        for (b in b0..b1) {
            for (s in 0 until SLOTS) {
                if (n >= MAX_VIS) return n
                if (!present(b, s)) continue
                if (taken.contains(b * SLOTS + s)) continue
                slotPos(b, s, tmp)
                out[n * 3] = tmp[0]
                out[n * 3 + 1] = tmp[1]
                out[n * 3 + 2] = kindOf(s).toFloat()
                n++
            }
        }
        return n
    }
}
