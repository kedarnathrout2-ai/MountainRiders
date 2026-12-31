package com.mountainrider.game3d

import android.content.Context
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Real bike model, baked offline from a free CC0 low-poly bike (see README for the source).
 * File: assets/bike.bin, made by the bake script. Its local frame matches BikeModel:
 * forward +z, up +y, wheel axles along x, front axle at z=+1.0, rear at z=-0.9.
 *
 * If the file is missing or cannot be read, BikeModel keeps the built-in primitive bike.
 */
object BikeAsset {
    private const val MAGIC = "MRB1"
    private const val AXLE_MID_Z = 0.05f

    @Volatile
    private var bytes: ByteArray? = null

    /** Read the asset once. Call from an activity before any bike is built. */
    fun preload(ctx: Context) {
        if (bytes != null) return
        bytes = try {
            ctx.applicationContext.assets.open("bike.bin").use { it.readBytes() }
        } catch (e: Exception) {
            null
        }
    }

    /** Interleaved mesh data: 10 floats per vertex (pos, normal, rgba). Counts are float counts. */
    class Parts(
        val body: FloatArray,
        val fork: FloatArray,
        val front: FloatArray,
        val rear: FloatArray
    )

    /** Null when the asset is missing or broken, so the caller falls back to primitives. */
    fun parts(r: Float, paint: FloatArray): Parts? {
        val data = bytes ?: return null
        return try {
            parse(data, r, paint)
        } catch (e: Exception) {
            null
        }
    }

    private fun parse(data: ByteArray, r: Float, paint: FloatArray): Parts {
        require(data.size > 12 && String(data, 0, 4, Charsets.US_ASCII) == MAGIC) { "bad bike file" }
        val bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        bb.position(4)
        val radLocal = bb.float
        val groups = bb.int
        require(radLocal > 0f && groups == 4) { "bad bike header" }
        val k = r / radLocal            // wheel scale so the wheel radius matches the bike config
        val out = arrayOfNulls<FloatArray>(4)

        for (g in 0 until groups) {
            val gid = bb.int
            val tris = bb.int
            require(gid in 0..3 && tris > 0 && bb.remaining() >= tris * 52) { "bad bike group" }
            val arr = FloatArray(tris * 30)
            var o = 0
            val p = FloatArray(9)
            val n = FloatArray(3)
            for (t in 0 until tris) {
                for (i in 0 until 9) p[i] = bb.float
                for (i in 0 until 3) n[i] = bb.float
                val cr = (bb.get().toInt() and 255) / 255f
                val cg = (bb.get().toInt() and 255) / 255f
                val cb = (bb.get().toInt() and 255) / 255f
                bb.get() // pad
                val lum = (cr + cg + cb) / 3f
                // Frame takes the paint colour, lit by the texture's brightness; other parts keep their texture colour.
                val colR: Float
                val colG: Float
                val colB: Float
                if (gid == 0) {
                    val shade = minOf(1f, 0.15f + 1.6f * lum)
                    colR = paint[0] * shade
                    colG = paint[1] * shade
                    colB = paint[2] * shade
                } else {
                    colR = maxOf(cr, 0.06f)
                    colG = maxOf(cg, 0.06f)
                    colB = maxOf(cb, 0.06f)
                }
                for (v in 0 until 3) {
                    var x = p[v * 3]
                    var y = p[v * 3 + 1]
                    var z = p[v * 3 + 2]
                    when (gid) {
                        0 -> {
                            y += r
                            z += AXLE_MID_Z
                        }
                        2, 3 -> {
                            x *= k
                            y *= k
                            z *= k
                        }
                    }
                    arr[o++] = x
                    arr[o++] = y
                    arr[o++] = z
                    arr[o++] = n[0]
                    arr[o++] = n[1]
                    arr[o++] = n[2]
                    arr[o++] = colR
                    arr[o++] = colG
                    arr[o++] = colB
                    arr[o++] = 1f
                }
            }
            out[gid] = arr
        }
        return Parts(
            body = out[0] ?: throw IllegalStateException("no body"),
            fork = out[1] ?: throw IllegalStateException("no fork"),
            front = out[2] ?: throw IllegalStateException("no front wheel"),
            rear = out[3] ?: throw IllegalStateException("no rear wheel")
        )
    }
}
