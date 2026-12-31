package com.mountainrider.game3d

/**
 * Low-poly bike built from primitives. Local frame: forward = +z, up = +y, left = +x.
 * Wheel centres sit at height r, front at z=+1.0, rear at z=-0.9.
 */
class BikeModel(kind: Int, paint: FloatArray, val r: Float) {
    val body: GlMesh
    val frontAssem: GlMesh
    val frontWheel: GlMesh
    val rearWheel: GlMesh
    val shadow: GlMesh
    val beam: GlMesh
    val glow: GlMesh

    init {
        val mb = MeshBuilder()
        val dark = rgba(0.12f, 0.12f, 0.14f)
        val chrome = rgba(0.7f, 0.72f, 0.76f)
        val tyre = rgba(0.08f, 0.08f, 0.09f)
        val rim = rgba(0.75f, 0.75f, 0.78f)
        val marker = rgba(1f, 0.85f, 0.2f)
        val skin = rgba(0.85f, 0.65f, 0.5f)
        val jeans = rgba(0.18f, 0.25f, 0.45f)
        val glass = rgba(0.45f, 0.7f, 0.9f, 0.8f)
        val lamp = rgba(1f, 1f, 0.9f)
        val R = r

        // Body: frame, engine, tank, seat, rider
        mb.clear()
        mb.box(0f, R + 0.22f, 0.1f, 0.05f, 0.05f, 0.7f, dark)
        mb.box(0f, R, -0.5f, 0.04f, 0.04f, 0.4f, dark)
        mb.box(0f, R + 0.12f, 0f, 0.2f, 0.15f, 0.3f, dark)
        mb.box(0f, R + 0.1f, 0.5f, 0.05f, 0.1f, 0.1f, chrome)
        when (kind) {
            0 -> {
                mb.box(0f, R + 0.5f, 0.25f, 0.24f, 0.14f, 0.32f, paint)
                mb.box(0f, R + 1.15f, 0.55f, 0.16f, 0.14f, 0.02f, glass)
                mb.box(-0.3f, R + 0.5f, -0.7f, 0.08f, 0.15f, 0.2f, paint)
                mb.box(0.3f, R + 0.5f, -0.7f, 0.08f, 0.15f, 0.2f, paint)
            }
            1 -> {
                mb.box(0f, R + 0.5f, 0.25f, 0.18f, 0.12f, 0.3f, paint)
                mb.box(0f, R + 0.6f, 0.45f, 0.2f, 0.18f, 0.4f, paint)
                mb.box(0f, R + 0.55f, -0.45f, 0.14f, 0.1f, 0.2f, paint)
            }
            else -> {
                mb.box(0f, R + 0.5f, 0.2f, 0.16f, 0.1f, 0.26f, paint)
                mb.box(0f, R + 0.7f, 0.0f, 0.1f, 0.08f, 0.08f, chrome)
            }
        }
        mb.box(0f, R + 0.62f, -0.25f, 0.16f, 0.05f, 0.35f, dark)
        mb.box(0f, R + 0.42f, -0.95f, 0.13f, 0.04f, 0.22f, paint)
        // rider
        mb.box(0f, R + 0.95f, -0.05f, 0.15f, 0.22f, 0.12f, paint)
        mb.box(0f, R + 1.3f, 0.05f, 0.11f, 0.12f, 0.11f, paint)
        mb.box(-0.2f, R + 1.0f, 0.35f, 0.04f, 0.04f, 0.2f, skin)
        mb.box(0.2f, R + 1.0f, 0.35f, 0.04f, 0.04f, 0.2f, skin)
        mb.box(-0.13f, R + 0.6f, -0.05f, 0.06f, 0.18f, 0.12f, jeans)
        mb.box(0.13f, R + 0.6f, -0.05f, 0.06f, 0.18f, 0.12f, jeans)
        body = GlMesh(mb.buf, mb.n)

        // Front assembly: relative to the front axle centre (steers, does not spin)
        mb.clear()
        mb.box(-0.08f, 0.37f, 0f, 0.03f, 0.38f, 0.03f, chrome)
        mb.box(0.08f, 0.37f, 0f, 0.03f, 0.38f, 0.03f, chrome)
        mb.box(0f, 0.78f, -0.05f, 0.3f, 0.025f, 0.025f, dark)
        mb.box(0f, 0.55f, 0.08f, 0.1f, 0.07f, 0.04f, lamp)
        mb.box(0f, R + 0.06f, 0f, 0.13f, 0.02f, 0.2f, paint)
        frontAssem = GlMesh(mb.buf, mb.n)

        // Wheels, centred on their axle
        mb.clear()
        mb.wheel(0f, 0f, 0f, R, 0.14f, tyre, rim, marker)
        frontWheel = GlMesh(mb.buf, mb.n)
        mb.clear()
        mb.wheel(0f, 0f, 0f, R, 0.16f, tyre, rim, marker)
        rearWheel = GlMesh(mb.buf, mb.n)

        // Ground shadow (drawn at the bike's position, unlit, alpha)
        mb.clear()
        mb.quad(-1.1f, 0f, -1.3f, 1.1f, 0f, -1.3f, 1.1f, 0f, 1.3f, -1.1f, 0f, 1.3f, rgba(0f, 0f, 0f, 0.4f))
        shadow = GlMesh(mb.buf, mb.n)

        // Headlight beam on the road ahead and glow at the lamp
        mb.clear()
        mb.quad(
            -0.25f, R + 0.5f, 0.2f,
            0.25f, R + 0.5f, 0.2f,
            2.2f, 0.06f, 14f,
            -2.2f, 0.06f, 14f,
            rgba(1f, 0.95f, 0.7f, 0.35f)
        )
        beam = GlMesh(mb.buf, mb.n)
        mb.clear()
        mb.quad(
            -0.18f, R + 0.6f, 0.2f,
            0.18f, R + 0.6f, 0.2f,
            0.18f, R + 0.42f, 0.2f,
            -0.18f, R + 0.42f, 0.2f,
            rgba(1f, 0.95f, 0.6f, 0.9f)
        )
        glow = GlMesh(mb.buf, mb.n)
    }

    fun delete() {
        body.delete()
        frontAssem.delete()
        frontWheel.delete()
        rearWheel.delete()
        shadow.delete()
        beam.delete()
        glow.delete()
    }
}
