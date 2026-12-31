package com.mountainrider.game3d

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Owns the simulation and drawing for one ride. Everything here runs on the GL thread,
 * except finishRide(), which is synchronised because the activity calls it on exit.
 * onEvent runs on the GL thread and reports "ended", "missions" or "pause".
 */
class GameRenderer(
    private val cfg: RideConfig,
    gfx: Int,
    private val fps: Int,
    private val onEvent: (String) -> Unit
) : GLSurfaceView.Renderer {

    companion object {
        const val STEP = 1f / 60f
        const val TWO_PI = 6.2831855f
        const val HALF_PI = 1.5707964f
        const val FOV_NORMAL = 1.0471976f
        const val FOV_WIDE = 1.2217305f
        const val SKY_R = 1500f
        val RINGS = intArrayOf(3, 4, 5, 6)
        val DENSITY = floatArrayOf(0.5f, 0.75f, 1f, 1.3f)
        val PARTS = intArrayOf(150, 250, 350, 450)
        val WEATHER_FOG = floatArrayOf(1f, 0.45f, 0.75f, 0.65f)
        val WEATHER_TINT = floatArrayOf(0f, 0.35f, 0.5f, 0.45f)
        val GRAY = floatArrayOf(0.72f, 0.75f, 0.8f)
        val NIGHT_FOG = floatArrayOf(0.03f, 0.04f, 0.09f)
        val NIGHT_TOP = floatArrayOf(0.02f, 0.03f, 0.08f)
        val NIGHT_LIGHT = floatArrayOf(0.4f, 0.45f, 0.7f)
        val DAY_LIGHT = floatArrayOf(1f, 0.97f, 0.9f)
        val WARM_LIGHT = floatArrayOf(1f, 0.6f, 0.35f)
    }

    private val gq = gfx.coerceIn(0, 3)
    private val rings = RINGS[gq]
    private val partCount = PARTS[gq]
    private val mapInfo = GameData.MAPS[cfg.mapIndex]
    private val pal = GameData.palette(mapInfo.paletteId)
    private val terrain = Terrain(mapInfo.seed, pal, DENSITY[gq])

    @Volatile
    var ride: Ride = Ride(terrain, cfg)

    @Volatile
    var audio: Audio? = null

    private var endSent = false
    private var acc = 0f
    private var camSnap = true
    private var lift = 0f
    private var partT = 0f
    private var orbitT = 0f
    private var ambient = 0.3f
    private var surfW = 1
    private var surfH = 1
    private var lastNs = 0L

    private var ex = 0f
    private var ey = 0f
    private var ez = 0f
    private var tx = 0f
    private var ty = 0f
    private var tz = 0f

    private val mView = FloatArray(16)
    private val mProj = FloatArray(16)
    private val mVP = FloatArray(16)
    private val mM = FloatArray(16)
    private val mBase = FloatArray(16)
    private val mA = FloatArray(16)
    private val mB = FloatArray(16)
    private val mC = FloatArray(16)
    private val mT = FloatArray(16)
    private val mW = FloatArray(16)
    private val camTmp = FloatArray(6)
    private val lightDir = FloatArray(3)
    private val lightCol = FloatArray(3)
    private val fogCol = FloatArray(3)
    private val topCol = FloatArray(3)
    private val skyQ = Array(4) { FloatArray(3) }
    private val partSeed = FloatArray(partCount * 3)

    private var sp: SceneProg? = null
    private var kp: SkyProg? = null
    private var sky: GlMesh? = null
    private var bike: BikeModel? = null
    private var pkDyn: DynMesh? = null
    private val pkBuf = FloatArray(Pickups.MAX_VIS * 3)
    private var spinT = 0f
    private val COIN_C = rgba(1f, 0.82f, 0.2f)
    private val FUEL_C = rgba(0.9f, 0.2f, 0.1f)
    private val NITRO_C = rgba(0.2f, 0.7f, 1f)
    private var dyn: DynMesh? = null
    private val mb = MeshBuilder()

    init {
        val rnd = java.util.Random(7L)
        for (i in partSeed.indices) partSeed[i] = rnd.nextFloat()
        Session.ride = ride
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // Buffers from a previous context are gone: drop the cached terrain and rebuild it.
        terrain.release()
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        sp = SceneProg()
        kp = SkyProg()
        sky = buildSky()
        bike = BikeModel(cfg.bike.kind, GameData.PAINTS[cfg.paint], cfg.bike.r, Save.kit)
        dyn = DynMesh(partCount * 60)
        pkDyn = DynMesh(1 shl 15)
        lastNs = 0L
        camSnap = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfW = max(1, width)
        surfH = max(1, height)
        GLES20.glViewport(0, 0, surfW, surfH)
    }

    override fun onDrawFrame(gl: GL10?) {
        val t0 = System.nanoTime()
        var dt = if (lastNs == 0L) 0.016f else ((t0 - lastNs) / 1e9).toFloat()
        lastNs = t0
        dt = dt.coerceIn(0f, 0.05f)

        val program = sp ?: return
        val skyP = kp ?: return
        val skyM = sky ?: return
        val bk = bike ?: return
        val dynM = dyn ?: return

        drainActions()
        val r = ride
        if (!Session.paused && !r.ended) {
            acc += dt
            var n = 0
            while (acc >= STEP && n < 6) {
                r.step(STEP, Session.bits)
                acc -= STEP
                n++
            }
            if (n >= 6) acc = 0f
        } else {
            acc = 0f
            r.publish()
        }
        if (r.ended && !endSent) {
            endSent = true
            val done = finishRide()
            onEvent("ended")
            if (done.isNotEmpty()) onEvent("missions")
        }

        terrain.update(r.px, r.pz, rings, 6)
        lift += ((if (r.offroad) 0f else 0.3f) - lift) * min(1f, dt * 10f)
        updateCamera(r, dt)
        computeLight(r)
        drawScene(r, program, skyP, skyM, bk, dynM, dt)
        updateAudio(r)

        val spent = System.nanoTime() - t0
        val budget = 1_000_000_000L / max(1, fps)
        if (spent < budget) Thread.sleep((budget - spent) / 1_000_000L)
    }

    /** Saves the current run once and returns the titles of any missions it completed. */
    @Synchronized
    fun finishRide(): List<String> {
        val done = Save.recordRun(ride)
        if (done.isNotEmpty()) Session.completed = done
        return done
    }

    private fun drainActions() {
        while (true) {
            val a = Session.actions.poll() ?: break
            when (a) {
                Session.ACT_CAMERA -> {
                    Session.camMode = (Session.camMode + 1) % 5
                    camSnap = true
                }
                Session.ACT_LIGHT -> Session.headOn = !Session.headOn
                Session.ACT_RESTART -> restartRide()
                Session.ACT_MAP -> Session.mapOn = !Session.mapOn
                Session.ACT_PAUSE -> {
                    Session.paused = !Session.paused
                    onEvent("pause")
                }
            }
        }
    }

    private fun restartRide() {
        val done = finishRide()
        if (done.isNotEmpty()) onEvent("missions")
        val nr = Ride(terrain, cfg)
        ride = nr
        Session.ride = nr
        Session.paused = false
        endSent = false
        acc = 0f
        camSnap = true
    }

    private fun updateAudio(r: Ride) {
        val a = audio ?: return
        val horn = (Session.bits and Input.HORN) != 0
        val silent = !Save.sound || Session.paused || r.ended || r.countdownLeft > 0f
        val braking = (Session.bits and (Input.FBRAKE or Input.RBRAKE)) != 0
        a.update(
            r.v * 3.6f, r.thrE, horn, silent, r.sGear, r.offroad,
            r.nitroActive, braking && r.v > 2f, cfg.weather == 2 || cfg.weather == 3
        )
        if (r.eventBits != 0) {
            a.event(r.eventBits)
            r.eventBits = 0
        }
    }

    private fun updateCamera(r: Ride, dt: Float) {
        val h = r.heading
        val fx = sin(h)
        val fz = cos(h)
        val lx = cos(h)
        val lz = -sin(h)
        val bx = r.px
        val bY = r.py + lift + r.bob
        val bz = r.pz
        val mode = Session.camMode
        val c = camTmp
        when (mode) {
            0 -> {
                c[0] = bx - fx * 7.5f; c[1] = bY + 2.8f; c[2] = bz - fz * 7.5f
                c[3] = bx + fx * 5f; c[4] = bY + 0.9f; c[5] = bz + fz * 5f
            }
            1 -> {
                c[0] = bx + fx * 0.25f; c[1] = bY + 1.25f; c[2] = bz + fz * 0.25f
                c[3] = bx + fx * 10f; c[4] = bY + 1f; c[5] = bz + fz * 10f
            }
            2 -> {
                c[0] = bx + fx * 0.9f; c[1] = bY + 1.15f; c[2] = bz + fz * 0.9f
                c[3] = bx + fx * 14f; c[4] = bY + 0.8f; c[5] = bz + fz * 14f
            }
            3 -> {
                c[0] = bx + lx * 7.5f; c[1] = bY + 2.2f; c[2] = bz + lz * 7.5f
                c[3] = bx; c[4] = bY + 0.9f; c[5] = bz
            }
            else -> {
                orbitT += dt
                val an = orbitT * 0.35f
                c[0] = bx + cos(an) * 9f; c[1] = bY + 3.2f; c[2] = bz + sin(an) * 9f
                c[3] = bx; c[4] = bY + 0.9f; c[5] = bz
            }
        }
        val k = if (camSnap || mode == 1 || mode == 2) 1f else min(1f, dt * 8f)
        camSnap = false
        ex += (c[0] - ex) * k
        ey += (c[1] - ey) * k
        ez += (c[2] - ez) * k
        tx += (c[3] - tx) * k
        ty += (c[4] - ty) * k
        tz += (c[5] - tz) * k
        val fov = if (mode == 1 || mode == 2) FOV_WIDE else FOV_NORMAL
        Mat.perspective(mProj, fov, surfW.toFloat() / surfH.toFloat(), 0.2f, 2000f)
        Mat.lookAt(mView, ex, ey, ez, tx, ty, tz)
        Mat.mul(mVP, mProj, mView)
    }

    private fun computeLight(r: Ride) {
        val ang = TWO_PI * r.tod
        val sunY = sin(ang)
        val sunX = 0.6f * cos(ang)
        val len = sqrt(sunX * sunX + sunY * sunY + 0.1225f)
        lightDir[0] = sunX / len
        lightDir[1] = sunY / len
        lightDir[2] = 0.35f / len

        val dayF = ((sunY + 0.1f) / 0.4f).coerceIn(0f, 1f)
        val nightK = ((-sunY - 0.1f) / 0.2f).coerceIn(0f, 1f)
        val warm = (1f - abs(sunY) / 0.3f).coerceIn(0f, 1f) * 0.6f
        for (i in 0..2) {
            val base = NIGHT_LIGHT[i] + (DAY_LIGHT[i] - NIGHT_LIGHT[i]) * dayF
            lightCol[i] = base + (WARM_LIGHT[i] - base) * warm
        }
        ambient = 0.22f + 0.2f * dayF + (if (r.night && Session.headOn) 0.1f else 0f)

        val tint = WEATHER_TINT[cfg.weather.coerceIn(0, 3)]
        for (i in 0..2) {
            val fd = pal.fog[i] + (GRAY[i] - pal.fog[i]) * tint
            fogCol[i] = fd + (NIGHT_FOG[i] - fd) * nightK * 0.85f
            val td = pal.skyTop[i] + (GRAY[i] - pal.skyTop[i]) * tint * 0.6f
            topCol[i] = td + (NIGHT_TOP[i] - td) * nightK
        }
    }

    private fun drawScene(r: Ride, p: SceneProg, k: SkyProg, skyM: GlMesh, bk: BikeModel, dynM: DynMesh, dt: Float) {
        val fogFar = rings * 32f * 0.95f * WEATHER_FOG[cfg.weather.coerceIn(0, 3)]
        val fogNear = fogFar * 0.5f

        GLES20.glClearColor(fogCol[0], fogCol[1], fogCol[2], 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // Sky dome, drawn first with depth test off
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(k.id)
        GLES20.glUniformMatrix4fv(k.uVP, 1, false, mVP, 0)
        GLES20.glUniform3f(k.uEye, ex, ey, ez)
        GLES20.glUniform3f(k.uHor, fogCol[0], fogCol[1], fogCol[2])
        GLES20.glUniform3f(k.uTop, topCol[0], topCol[1], topCol[2])
        skyM.bind(k.aPos, -1, -1)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, skyM.vertexCount)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)

        GLES20.glUseProgram(p.id)
        GLES20.glUniformMatrix4fv(p.uVP, 1, false, mVP, 0)
        GLES20.glUniform3f(p.uEye, ex, ey, ez)
        GLES20.glUniform3f(p.uLightDir, lightDir[0], lightDir[1], lightDir[2])
        GLES20.glUniform3f(p.uLightCol, lightCol[0], lightCol[1], lightCol[2])
        GLES20.glUniform1f(p.uAmbient, ambient)
        GLES20.glUniform3f(p.uFogColor, fogCol[0], fogCol[1], fogCol[2])
        Mat.identity(mM)

        // Clouds: blended, no fog
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        setFlags(p, true, false, 0f, 1f, 1f)
        val cl = terrain.clouds
        if (cl != null) {
            val ox = floor(r.px / 1200f) * 1200f
            val oz = floor(r.pz / 1200f) * 1200f
            for (ix in -1..1) {
                for (iz in -1..1) {
                    Mat.translate(mT, ox + ix * 1200f, 0f, oz + iz * 1200f)
                    drawMesh(p, cl, mT)
                }
            }
        }
        GLES20.glDisable(GLES20.GL_BLEND)

        // Terrain and road
        setFlags(p, true, true, fogNear, fogFar, 1f)
        for (e in terrain.chunks.values) {
            val m = e.mesh ?: continue
            drawMesh(p, m, mM)
        }
        for (m in terrain.roadRows.values) {
            if (m != null) drawMesh(p, m, mM)
        }
        setFlags(p, true, true, 300f, 1000f, 1f)
        for (m in terrain.peaks.values) {
            if (m != null) drawMesh(p, m, mM)
        }

        // Bike: base transform = translate * rotY(heading) * rotX(pitch) * rotZ(-roll)
        val R = cfg.bike.r
        val h = r.heading
        val baseY = r.py + lift + r.bob
        Mat.rotY(mA, h)
        Mat.rotX(mB, r.pitch)
        Mat.rotZ(mC, -r.roll)
        Mat.mul(mB, mB, mC)
        Mat.mul(mA, mA, mB)
        Mat.translate(mT, r.px, baseY, r.pz)
        Mat.mul(mBase, mT, mA)

        spinT += dt
        setFlags(p, true, true, fogNear, fogFar, 1f)
        for (i in bk.body.indices) {
            setShine(p, bk.bodyShine[i], 0f)
            drawMesh(p, bk.body[i], mBase)
        }
        setShine(p, 0f, 0f)

        // Front: steer about the axle pivot. Fixed parts steer only; fork legs and wheel also
        // travel with the suspension, then the wheel spins.
        Mat.rotY(mC, r.steerAng * 0.5f)
        Mat.translate(mT, 0f, R, 1f)
        Mat.mul(mT, mT, mC)
        Mat.mul(mW, mBase, mT)
        drawMesh(p, bk.frontAssem, mW)
        Mat.translate(mT, 0f, r.suspF, 0f)
        Mat.mul(mC, mW, mT)
        drawMesh(p, bk.forkSlider, mC)
        Mat.rotX(mT, r.spin)
        Mat.mul(mC, mC, mT)
        drawMesh(p, bk.frontWheel, mC)

        // Rear wheel with its own suspension travel
        Mat.translate(mT, 0f, R + r.suspR, -0.9f)
        Mat.mul(mT, mBase, mT)
        Mat.rotX(mC, r.spin)
        Mat.mul(mC, mT, mC)
        drawMesh(p, bk.rearWheel, mC)

        // Neon underglow on the road under the bike (mid and high graphics only)
        if (gq >= 1) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
            GLES20.glDepthMask(false)
            setFlags(p, false, true, fogNear, fogFar, 1f)
            setShine(p, 0f, 1f)
            Mat.translate(mT, 0f, 0.06f, 0f)
            Mat.mul(mC, mBase, mT)
            drawMesh(p, bk.underglow, mC)
            setShine(p, 0f, 0f)
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }

        // Fake ground shadow, sits just above the tarmac
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        setFlags(p, false, true, fogNear, fogFar, 1f)
        Mat.translate(mT, r.px, r.py + lift + 0.04f, r.pz)
        Mat.rotY(mC, h)
        Mat.mul(mT, mT, mC)
        drawMesh(p, bk.shadow, mT)

        if (Session.headOn) {
            setFlags(p, false, true, fogNear, fogFar, 1f)
            drawMesh(p, bk.beam, mBase)
            drawMesh(p, bk.glow, mBase)
        }
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)

        // Coins, fuel cans and nitro refills still on the road ahead
        val pk = pkDyn
        val pn = r.pickups.visible(r.pz, pkBuf)
        if (pk != null && pn > 0) {
            mb.clear()
            for (i in 0 until pn) {
                val x = pkBuf[i * 3]
                val z = pkBuf[i * 3 + 1]
                val kind = pkBuf[i * 3 + 2].toInt()
                val gy = terrain.height(x, z)
                if (kind == 0) {
                    // Coins spin about the vertical axis: width follows the cosine of the spin
                    val bob = 0.95f + 0.12f * sin(spinT * 3f + i)
                    val w = 0.05f + 0.3f * abs(cos(spinT * 4f + i))
                    mb.box(x, gy + bob, z, w, 0.3f, 0.05f, COIN_C)
                } else if (kind == 1) {
                    mb.box(x, gy + 0.45f, z, 0.28f, 0.42f, 0.22f, FUEL_C)
                } else {
                    mb.box(x, gy + 0.45f, z, 0.25f, 0.35f, 0.25f, NITRO_C)
                }
            }
            if (mb.n > 0) {
                pk.upload(mb.buf, mb.n)
                setFlags(p, true, true, fogNear, fogFar, 1f)
                setShine(p, 0.4f, 0.25f)
                GLES20.glUniformMatrix4fv(p.uModel, 1, false, mM, 0)
                pk.bind(p.aPos, p.aNormal, p.aColor)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, pk.vertexCount)
                setShine(p, 0f, 0f)
            }
        }

        // Rain or snow around the camera
        if (cfg.weather == 2 || cfg.weather == 3) {
            buildParticles(cfg.weather == 2, dt)
            if (mb.n > 0) {
                dynM.upload(mb.buf, mb.n)
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                setFlags(p, false, false, 0f, 1f, 1f)
                GLES20.glUniformMatrix4fv(p.uModel, 1, false, mM, 0)
                dynM.bind(p.aPos, p.aNormal, p.aColor)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, dynM.vertexCount)
                GLES20.glDisable(GLES20.GL_BLEND)
            }
        }
    }

    private fun buildSky(): GlMesh {
        mb.clear()
        val c = rgba(1f, 1f, 1f)
        val rings = 8
        val seg = 24
        for (ri in 0 until rings) {
            for (s in 0 until seg) {
                val a0 = HALF_PI * ri / rings
                val a1 = HALF_PI * (ri + 1) / rings
                val b0 = TWO_PI * s / seg
                val b1 = TWO_PI * (s + 1) / seg
                skyPt(a0, b0, skyQ[0])
                skyPt(a0, b1, skyQ[1])
                skyPt(a1, b1, skyQ[2])
                skyPt(a1, b0, skyQ[3])
                val q0 = skyQ[0]
                val q1 = skyQ[1]
                val q2 = skyQ[2]
                val q3 = skyQ[3]
                mb.quad(
                    q0[0], q0[1], q0[2],
                    q1[0], q1[1], q1[2],
                    q2[0], q2[1], q2[2],
                    q3[0], q3[1], q3[2],
                    c
                )
            }
        }
        return GlMesh(mb.buf, mb.n)
    }

    private fun skyPt(a: Float, b: Float, out: FloatArray) {
        val ca = cos(a)
        out[0] = SKY_R * ca * cos(b)
        out[1] = SKY_R * sin(a)
        out[2] = SKY_R * ca * sin(b)
    }

    private fun buildParticles(rain: Boolean, dt: Float) {
        partT += dt
        mb.clear()
        val speed = if (rain) 16f else 1.8f
        val col = if (rain) rgba(0.75f, 0.85f, 1f, 0.55f) else rgba(1f, 1f, 1f, 0.9f)
        for (i in 0 until partCount) {
            val a = partSeed[i * 3]
            val b = partSeed[i * 3 + 1]
            val c = partSeed[i * 3 + 2]
            var x = ex + (a * 50f - 25f)
            var z = ez + (c * 50f - 25f)
            val fy = frac(b - partT * speed / 25f)
            val y = ey - 6f + fy * 25f
            if (!rain) {
                x += sin(partT * 0.8f + a * TWO_PI) * 0.6f
                z += cos(partT * 0.7f + c * TWO_PI) * 0.6f
                mb.quad(
                    x - 0.07f, y, z - 0.07f,
                    x + 0.07f, y, z - 0.07f,
                    x + 0.07f, y, z + 0.07f,
                    x - 0.07f, y, z + 0.07f,
                    col
                )
            } else {
                mb.quad(
                    x - 0.03f, y - 0.5f, z,
                    x + 0.03f, y - 0.5f, z,
                    x + 0.03f, y + 0.5f, z,
                    x - 0.03f, y + 0.5f, z,
                    col
                )
            }
        }
    }

    private fun frac(x: Float): Float = x - floor(x)

    private fun setFlags(p: SceneProg, lit: Boolean, fog: Boolean, near: Float, far: Float, alpha: Float) {
        GLES20.glUniform1f(p.uLit, if (lit) 1f else 0f)
        GLES20.glUniform1f(p.uFogOn, if (fog) 1f else 0f)
        GLES20.glUniform1f(p.uFogNear, near)
        GLES20.glUniform1f(p.uFogFar, far)
        GLES20.glUniform1f(p.uAlpha, alpha)
    }

    /** Specular shine and self-light. Shine only runs on Medium and above. */
    private fun setShine(p: SceneProg, shine: Float, emit: Float) {
        GLES20.glUniform1f(p.uShine, if (gq >= 1) shine else 0f)
        GLES20.glUniform1f(p.uEmit, emit)
    }

    private fun drawMesh(p: SceneProg, m: GlMesh, model: FloatArray) {
        GLES20.glUniformMatrix4fv(p.uModel, 1, false, model, 0)
        m.bind(p.aPos, p.aNormal, p.aColor)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, m.vertexCount)
    }
}
