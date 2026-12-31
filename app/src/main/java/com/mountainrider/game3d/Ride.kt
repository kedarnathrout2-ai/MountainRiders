package com.mountainrider.game3d

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object Input {
    const val STEER_L = 1
    const val STEER_R = 2
    const val HORN = 4
    const val ACCEL = 8
    const val FBRAKE = 16
    const val RBRAKE = 32
    const val NITRO = 64
}

object Session {
    @Volatile
    var bits = 0

    @Volatile
    var paused = false

    @Volatile
    var ride: Ride? = null

    @Volatile
    var completed: List<String> = emptyList()

    val actions = java.util.concurrent.ConcurrentLinkedQueue<Int>()

    @Volatile
    var camMode = 0

    @Volatile
    var headOn = true

    @Volatile
    var mapOn = true

    const val ACT_CAMERA = 1
    const val ACT_LIGHT = 2
    const val ACT_RESTART = 3
    const val ACT_MAP = 4
    const val ACT_PAUSE = 5

    fun reset() {
        bits = 0
        paused = false
        ride = null
        completed = emptyList()
        actions.clear()
        camMode = 0
        headOn = true
        mapOn = true
    }
}

class RideConfig(
    val bike: BikeSpec,
    val paint: Int,
    val engLvl: Int,
    val brkLvl: Int,
    val susLvl: Int,
    val mapIndex: Int,
    val weather: Int,
    val countdown: Boolean
)

/** Ride physics on a fixed 1/60 s step. Runs on the GL thread. */
class Ride(val terrain: Terrain, val cfg: RideConfig) {
    val bike: BikeSpec = cfg.bike
    var px = 0f
    var pz = 0f
    var py = 0f
    var heading = 0f
    var v = 0f
    var steerAng = 0f
    var lean = 0f
    var roll = 0f
    var pitch = 0f
    var frontDip = 0f
    var spin = 0f
    var bobPhase = 0f
    var bob = 0f
    var thrE = 0f
    var dist = 0f
    var nightDist = 0f
    var maxSpeed = 0f
    var nitroCount = 0
    var nitroE = 100f
    var nitroActive = false
    var fuel = 100f
    var nextFuel = 1000f
    var refills = 0
    var coinsGot = 0
    var nitroRefills = 0
    var fuelCans = 0
    var eventBits = 0
    var suspF = 0f
    var suspR = 0f
    val pickups = Pickups()
    var tod = 0.25f
    var countdownLeft = if (cfg.countdown) 3f else 0f
    var goT = 0f
    var offroad = false
    var ended = false
    var endReason = ""
    var recorded = false
    var night = false
    private var prevNitro = false
    private val obs = Obs()

    @Volatile
    var sKmh = 0f

    @Volatile
    var sGear = 1

    @Volatile
    var sFuel = 100f

    @Volatile
    var sNitro = 100f

    @Volatile
    var sDist = 0f

    @Volatile
    var sCountdown = 0f

    @Volatile
    var sGo = false

    @Volatile
    var sEnded = false

    @Volatile
    var sOffroad = false

    @Volatile
    var sNight = false

    @Volatile
    var sThrottle = 0f

    @Volatile
    var sTod = 0.25f

    @Volatile
    var sNitroCount = 0

    @Volatile
    var sRefills = 0

    @Volatile
    var sReason = ""

    @Volatile
    var sCoins = 0

    init {
        px = Terrain.roadX(0f)
        pz = 0f
        heading = atan2(Terrain.roadDX(0f), 1f)
        py = terrain.height(px, pz)
        goT = if (cfg.countdown) 0f else 1f
        publish()
    }

    companion object {
        const val DAY_SECONDS = 240f
        const val TWO_PI = 6.2831855f
        const val PI_F = 3.1415927f
        val GEAR_MUL = floatArrayOf(1.9f, 1.35f, 1.0f, 0.8f, 0.65f)

        fun gearFor(kmh: Float): Int {
            return when {
                kmh < 25f -> 1
                kmh < 50f -> 2
                kmh < 80f -> 3
                kmh < 115f -> 4
                else -> 5
            }
        }

        fun gripFor(weather: Int): Float {
            return when (weather) {
                1 -> 0.95f
                2 -> 0.78f
                3 -> 0.62f
                else -> 1f
            }
        }
    }

    fun step(dt: Float, bits: Int) {
        if (ended) {
            publish()
            return
        }
        if (countdownLeft > 0f) {
            countdownLeft -= dt
            if (countdownLeft < 0f) countdownLeft = 0f
            publish()
            return
        }
        goT += dt
        tod += dt / DAY_SECONDS
        if (tod >= 1f) tod -= 1f
        val sun = sin(TWO_PI * tod)
        night = sun < -0.1f

        val accel = (bits and Input.ACCEL) != 0
        val fb = (bits and Input.FBRAKE) != 0
        val rb = (bits and Input.RBRAKE) != 0
        val left = (bits and Input.STEER_L) != 0
        val right = (bits and Input.STEER_R) != 0
        val nitroPressed = (bits and Input.NITRO) != 0

        val thrTarget = if (accel) 1f else 0f
        thrE += (thrTarget - thrE) * min(1f, dt * 8f)

        if (nitroPressed && !prevNitro && nitroE > 5f) {
            nitroCount++
            eventBits = eventBits or Audio.EV_NITRO
        }
        prevNitro = nitroPressed
        nitroActive = nitroPressed && nitroE > 0f
        nitroE = if (nitroActive) max(0f, nitroE - 35f * dt) else min(100f, nitroE + 12f * dt)

        val rx = Terrain.roadX(pz)
        offroad = abs(px - rx) > 4.7f
        val groundY = terrain.height(px, pz)
        val hAhead = terrain.height(px + sin(heading) * 2f, pz + cos(heading) * 2f)
        val slope = (hAhead - groundY) * 0.5f
        py = groundY

        val kmh0 = v * 3.6f
        val gear = gearFor(kmh0)
        val grip = gripFor(cfg.weather) * (if (offroad) 0.7f else 1f)
        val engMul = 1f + 0.08f * cfg.engLvl
        val vTop = bike.vmax / 3.6f * engMul * (if (nitroActive) 1.25f else 1f)

        var a = 0f
        if (thrE > 0f) {
            val fall = max(0f, 1f - v / vTop)
            val shape = Math.pow(fall.toDouble(), 0.8).toFloat()
            a += bike.accel * engMul * GEAR_MUL[gear - 1] * (if (nitroActive) 1.6f else 1f) * thrE * shape
        }
        a -= 7.84f * slope
        a -= 0.0008f * v * v + 0.15f
        if (offroad) a -= (2.5f + 0.03f * v) * (1f - 0.05f * cfg.susLvl)
        val brakeF = 9f * bike.brake * (1f + 0.08f * cfg.brkLvl) * grip
        if (fb) a -= brakeF
        if (rb) a -= brakeF * 0.5f
        v += a * dt
        if (v < 0f) v = 0f
        if (offroad && v > 22f) v = 22f

        val steerIn = (if (left) 1f else 0f) - (if (right) 1f else 0f)
        steerAng += (steerIn * 0.6f - steerAng) * min(1f, dt * 6f)
        var yaw = steerAng * 1.1f / (1f + v / 12f) * bike.handling * grip * min(1f, v / 3f)
        yaw = yaw.coerceIn(-1.6f, 1.6f)
        heading += yaw * dt

        val leanT = (yaw * v * 0.025f).coerceIn(-0.5f, 0.5f)
        lean += (leanT - lean) * min(1f, dt * 5f)
        roll = lean

        if (!offroad) {
            val ra = atan2(Terrain.roadDX(pz), 1f)
            var dh = ra - heading
            while (dh > PI_F) dh -= TWO_PI
            while (dh < -PI_F) dh += TWO_PI
            heading += dh * min(1f, dt * 0.25f)
        }

        px += sin(heading) * v * dt
        pz += cos(heading) * v * dt
        if (px.isNaN() || pz.isNaN() || heading.isNaN() || v.isNaN()) {
            px = Terrain.roadX(0f)
            pz = 0f
            heading = 0f
            v = 0f
            steerAng = 0f
        }

        dist += v * dt
        if (night) nightDist += v * dt
        val kmh = v * 3.6f
        if (kmh > maxSpeed) maxSpeed = kmh

        if (hitsObstacle()) {
            ended = true
            endReason = "crash"
            v = 0f
            eventBits = eventBits or Audio.EV_CRASH
            publish()
            return
        }

        pickups.collect(px, pz)
        if (pickups.cGot > 0) {
            coinsGot += pickups.cGot
            eventBits = eventBits or Audio.EV_COIN
        }
        if (pickups.fGot > 0) {
            fuelCans += pickups.fGot
            fuel = min(100f, fuel + 25f * pickups.fGot)
            eventBits = eventBits or Audio.EV_FUEL
        }
        if (pickups.nGot > 0) {
            nitroRefills += pickups.nGot
            nitroE = min(100f, nitroE + 50f * pickups.nGot)
            eventBits = eventBits or Audio.EV_NITRO
        }

        fuel -= (0.12f + 0.25f * thrE + 0.001f * v) * dt
        if (dist >= nextFuel) {
            nextFuel += 1000f
            fuel = min(100f, fuel + 30f)
            refills++
        }
        if (fuel <= 0f) {
            fuel = 0f
            ended = true
            endReason = "fuel"
            publish()
            return
        }

        val dipT = if (fb && v > 1f) 1f else 0f
        frontDip += (dipT - frontDip) * min(1f, dt * 6f)
        pitch = -atan(slope) + frontDip * 0.08f
        spin = (spin + v / bike.r * dt) % TWO_PI
        bobPhase += dt * (6f + v * 0.3f)
        val amp = 0.02f * (if (offroad) 2.5f else 1f) * (1f - 0.1f * cfg.susLvl) * min(1f, v / 5f)
        bob = sin(bobPhase) * amp
        // Suspension travel: fork and shock move with the ground, more on rough off-road
        val travel = (if (offroad) 0.05f else 0.012f) * min(1f, v / 5f) * (cfg.susLvl * 0.1f + 0.8f)
        val tF = travel * (0.5f + 0.5f * sin(bobPhase * 1.7f)) + frontDip * 0.03f
        val tR = travel * (0.5f + 0.5f * sin(bobPhase * 1.3f + 1.2f))
        suspF += (tF - suspF) * min(1f, dt * 12f)
        suspR += (tR - suspR) * min(1f, dt * 12f)
        publish()
    }

    private fun hitsObstacle(): Boolean {
        val ci = floor(px / Terrain.CELL).toInt()
        val cj = floor(pz / Terrain.CELL).toInt()
        for (i in -1..1) {
            for (j in -1..1) {
                if (!terrain.obsAt(ci + i, cj + j, obs)) continue
                val rad = if (obs.kind == 1) obs.s * 1.0f + 0.55f else obs.s * 0.8f + 0.55f
                val dx = px - obs.x
                val dz = pz - obs.z
                if (dx * dx + dz * dz < rad * rad) return true
            }
        }
        return false
    }

    fun publish() {
        val k = v * 3.6f
        sKmh = k
        sGear = gearFor(k)
        sFuel = fuel
        sNitro = nitroE
        sDist = dist
        sCountdown = countdownLeft
        sGo = countdownLeft <= 0f && goT < 0.9f && cfg.countdown
        sEnded = ended
        sOffroad = offroad
        sNight = night
        sThrottle = thrE
        sTod = tod
        sNitroCount = nitroCount
        sRefills = refills
        sReason = endReason
        sCoins = coinsGot
    }
}
