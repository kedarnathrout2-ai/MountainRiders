package com.mountainrider.game3d

/**
 * Bike built from primitives, grouped by material so each group can have its own shine.
 * Local frame: forward = +z, up = +y, left = +x. Wheel centres sit at height r,
 * front at z=+1.0, rear at z=-0.9.
 *
 * kit: 0 stock, 1 sport fairing, 2 off-road (crash bars, bash plate, tall front fender).
 */
class BikeModel(kind: Int, paint: FloatArray, val r: Float, kit: Int = 0) {
    /** Body groups, drawn with the base transform. Shine per group is in bodyShine. */
    var body: Array<GlMesh>
    var bodyShine: FloatArray

    /** Fixed front parts (steer only, do not travel with the fork). */
    var frontAssem: GlMesh
    /** Fork legs and front wheel: travel up and down with suspension, steer and spin. */
    var forkSlider: GlMesh
    var frontWheel: GlMesh
    var rearWheel: GlMesh
    val shadow: GlMesh
    val underglow: GlMesh
    val beam: GlMesh
    val glow: GlMesh

    /** Lit neon colour for the underglow (rgb). */
    val glowColor: FloatArray

    init {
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

        val pb = MeshBuilder()   // paint
        val db = MeshBuilder()   // dark plastic and engine
        val cb = MeshBuilder()   // chrome and glass
        val rb = MeshBuilder()   // rider

        // Frame, engine, seat, exhaust
        db.box(0f, R + 0.22f, 0.1f, 0.05f, 0.05f, 0.7f, dark)
        db.box(0f, R, -0.5f, 0.04f, 0.04f, 0.4f, dark)
        db.box(0f, R + 0.12f, 0f, 0.2f, 0.15f, 0.3f, dark)
        db.box(0f, R + 0.62f, -0.25f, 0.16f, 0.05f, 0.35f, dark)
        cb.box(0f, R + 0.1f, 0.5f, 0.05f, 0.1f, 0.1f, chrome)
        cb.box(0.2f, R + 0.12f, -0.45f, 0.04f, 0.04f, 0.5f, chrome)
        // Cylinder fins give the engine some detail
        for (i in 0..3) {
            db.box(0f, R + 0.2f, -0.2f + i * 0.14f, 0.24f, 0.03f, 0.03f, dark)
        }

        when (kind) {
            0 -> {
                pb.box(0f, R + 0.5f, 0.25f, 0.24f, 0.14f, 0.32f, paint)
                cb.box(0f, R + 1.15f, 0.55f, 0.16f, 0.14f, 0.02f, glass)
                pb.box(-0.3f, R + 0.5f, -0.7f, 0.08f, 0.15f, 0.2f, paint)
                pb.box(0.3f, R + 0.5f, -0.7f, 0.08f, 0.15f, 0.2f, paint)
            }
            1 -> {
                pb.box(0f, R + 0.5f, 0.25f, 0.18f, 0.12f, 0.3f, paint)
                pb.box(0f, R + 0.6f, 0.45f, 0.2f, 0.18f, 0.4f, paint)
                pb.box(0f, R + 0.55f, -0.45f, 0.14f, 0.1f, 0.2f, paint)
            }
            else -> {
                pb.box(0f, R + 0.5f, 0.2f, 0.16f, 0.1f, 0.26f, paint)
                cb.box(0f, R + 0.7f, 0.0f, 0.1f, 0.08f, 0.08f, chrome)
            }
        }
        db.box(0f, R + 0.42f, -0.95f, 0.13f, 0.04f, 0.22f, dark)
        pb.box(0f, R + 0.42f, -0.95f, 0.13f, 0.03f, 0.2f, paint)

        // Body kit options
        when (kit) {
            1 -> {
                // Sport fairing: nose cowl and a tail hump
                pb.box(0f, R + 0.55f, 0.78f, 0.17f, 0.2f, 0.2f, paint)
                pb.box(0f, R + 0.38f, 0.55f, 0.2f, 0.1f, 0.2f, paint)
                pb.box(0f, R + 0.66f, -0.7f, 0.14f, 0.08f, 0.3f, paint)
            }
            2 -> {
                // Off-road: crash bars, bash plate, tall front fender
                cb.bar(-0.28f, R + 0.12f, 0.2f, R + 0.55f, 0.05f, 0.025f, chrome)
                cb.bar(0.28f, R + 0.12f, 0.2f, R + 0.55f, 0.05f, 0.025f, chrome)
                db.box(0f, R - 0.12f, 0.1f, 0.18f, 0.02f, 0.35f, dark)
                pb.box(0f, R + 0.42f, 1.0f, 0.1f, 0.03f, 0.22f, paint)
            }
            else -> Unit
        }

        // Rider: body, head, arms, legs
        rb.box(0f, R + 0.95f, -0.05f, 0.15f, 0.22f, 0.12f, paint)
        rb.box(0f, R + 1.3f, 0.05f, 0.11f, 0.12f, 0.11f, paint)
        rb.box(-0.2f, R + 1.0f, 0.35f, 0.04f, 0.04f, 0.2f, skin)
        rb.box(0.2f, R + 1.0f, 0.35f, 0.04f, 0.04f, 0.2f, skin)
        rb.box(-0.13f, R + 0.6f, -0.05f, 0.06f, 0.18f, 0.12f, jeans)
        rb.box(0.13f, R + 0.6f, -0.05f, 0.06f, 0.18f, 0.12f, jeans)

        body = arrayOf(
            GlMesh(pb.buf, pb.n),
            GlMesh(db.buf, db.n),
            GlMesh(cb.buf, cb.n),
            GlMesh(rb.buf, rb.n)
        )
        bodyShine = floatArrayOf(0.7f, 0.2f, 1.0f, 0.05f)

        // Front fixed parts: upper fork tubes, bar, lamp
        val fb = MeshBuilder()
        fb.box(-0.08f, 0.6f, 0f, 0.03f, 0.2f, 0.03f, chrome)
        fb.box(0.08f, 0.6f, 0f, 0.03f, 0.2f, 0.03f, chrome)
        fb.box(0f, 0.78f, -0.05f, 0.3f, 0.025f, 0.025f, dark)
        fb.box(0f, 0.55f, 0.08f, 0.1f, 0.07f, 0.04f, lamp)
        fb.box(0f, R + 0.06f, 0f, 0.13f, 0.02f, 0.2f, paint)
        frontAssem = GlMesh(fb.buf, fb.n)

        // Fork sliders move with the front wheel
        fb.clear()
        fb.box(-0.08f, 0.28f, 0f, 0.03f, 0.28f, 0.03f, chrome)
        fb.box(0.08f, 0.28f, 0f, 0.03f, 0.28f, 0.03f, chrome)
        forkSlider = GlMesh(fb.buf, fb.n)

        // Wheels, centred on their axle
        fb.clear()
        fb.wheel(0f, 0f, 0f, R, 0.14f, tyre, rim, marker)
        frontWheel = GlMesh(fb.buf, fb.n)
        fb.clear()
        fb.wheel(0f, 0f, 0f, R, 0.16f, tyre, rim, marker)
        rearWheel = GlMesh(fb.buf, fb.n)

        // Ground shadow (drawn at the bike's position, unlit, alpha)
        fb.clear()
        fb.quad(-1.1f, 0f, -1.3f, 1.1f, 0f, -1.3f, 1.1f, 0f, 1.3f, -1.1f, 0f, 1.3f, rgba(0f, 0f, 0f, 0.4f))
        shadow = GlMesh(fb.buf, fb.n)

        // Neon underglow: colour follows the kit, paint colour when stock
        glowColor = when (kit) {
            1 -> rgba(0.2f, 0.9f, 1f)
            2 -> rgba(1f, 0.5f, 0.1f)
            else -> rgba(paint[0], paint[1], paint[2])
        }
        fb.clear()
        fb.quad(
            -0.75f, 0.02f, -1.5f,
            0.75f, 0.02f, -1.5f,
            0.75f, 0.02f, 1.5f,
            -0.75f, 0.02f, 1.5f,
            rgba(glowColor[0], glowColor[1], glowColor[2], 0.5f)
        )
        underglow = GlMesh(fb.buf, fb.n)

        // Headlight beam on the road ahead and glow at the lamp
        fb.clear()
        fb.quad(
            -0.25f, R + 0.5f, 0.2f,
            0.25f, R + 0.5f, 0.2f,
            2.2f, 0.06f, 14f,
            -2.2f, 0.06f, 14f,
            rgba(1f, 0.95f, 0.7f, 0.35f)
        )
        beam = GlMesh(fb.buf, fb.n)
        fb.clear()
        fb.quad(
            -0.18f, R + 0.6f, 0.2f,
            0.18f, R + 0.6f, 0.2f,
            0.18f, R + 0.42f, 0.2f,
            -0.18f, R + 0.42f, 0.2f,
            rgba(1f, 0.95f, 0.6f, 0.9f)
        )
        glow = GlMesh(fb.buf, fb.n)

        // Real model from assets when it loads. Frame, forks and wheels are replaced; the rider and
        // the lights, shadow and underglow stay as built above. Any failure keeps the primitive bike.
        val real = BikeAsset.parts(r, paint)
        if (real != null) {
            val rider = body[3]
            for (i in 0..2) body[i].delete()
            frontAssem.delete()
            forkSlider.delete()
            frontWheel.delete()
            rearWheel.delete()
            body = arrayOf(GlMesh(real.body, real.body.size), rider)
            bodyShine = floatArrayOf(0.7f, 0.05f)
            frontAssem = GlMesh(FloatArray(0), 0)
            forkSlider = GlMesh(real.fork, real.fork.size)
            frontWheel = GlMesh(real.front, real.front.size)
            rearWheel = GlMesh(real.rear, real.rear.size)
        }
    }

    fun delete() {
        for (m in body) m.delete()
        frontAssem.delete()
        forkSlider.delete()
        frontWheel.delete()
        rearWheel.delete()
        shadow.delete()
        underglow.delete()
        beam.delete()
        glow.delete()
    }
}
