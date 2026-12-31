package com.mountainrider.game3d

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences

/** Local save in SharedPreferences. Coins are virtual. */
object Save {
    private const val NAME = "mr3d_save"
    private var prefs: SharedPreferences? = null
    private var defGfx = 1

    fun init(ctx: Context) {
        if (prefs != null) return
        val app = ctx.applicationContext
        prefs = app.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        defGfx = if (am != null && am.isLowRamDevice) 0 else 1
    }

    private fun p(): SharedPreferences = prefs!!

    private fun put(key: String, v: Any) {
        val e = p().edit()
        when (v) {
            is Int -> e.putInt(key, v)
            is Float -> e.putFloat(key, v)
            is Boolean -> e.putBoolean(key, v)
        }
        e.apply()
    }

    var coins: Int
        get() = p().getInt("coins", 0)
        set(v) = put("coins", v)

    var bestDist: Float
        get() = p().getFloat("bestDist", 0f)
        set(v) = put("bestDist", v)

    var bestClean: Float
        get() = p().getFloat("bestClean", 0f)
        set(v) = put("bestClean", v)

    var topSpeed: Float
        get() = p().getFloat("topSpeed", 0f)
        set(v) = put("topSpeed", v)

    var nitroTotal: Int
        get() = p().getInt("nitroTotal", 0)
        set(v) = put("nitroTotal", v)

    var nightTotal: Float
        get() = p().getFloat("nightTotal", 0f)
        set(v) = put("nightTotal", v)

    var selBike: Int
        get() = p().getInt("selBike", 0)
        set(v) = put("selBike", v)

    /** Body kit for the selected bike: 0 stock, 1 sport fairing, 2 off-road. */
    var kit: Int
        get() = p().getInt("kit", 0)
        set(v) = put("kit", v)

    var selMap: Int
        get() = p().getInt("selMap", 2)
        set(v) = put("selMap", v)

    var gfx: Int
        get() = p().getInt("gfx", defGfx)
        set(v) = put("gfx", v)

    var fps: Int
        get() = p().getInt("fps", 60)
        set(v) = put("fps", v)

    var sound: Boolean
        get() = p().getBoolean("sound", true)
        set(v) = put("sound", v)

    var weather: Int
        get() = p().getInt("weather", 0)
        set(v) = put("weather", v)

    fun unlocked(i: Int): Boolean = i == 0 || p().getBoolean("unlocked_$i", false)

    fun unlock(i: Int) = put("unlocked_$i", true)

    fun level(stat: String, i: Int): Int = p().getInt("${stat}_$i", 0)

    fun setLevel(stat: String, i: Int, v: Int) = put("${stat}_$i", v)

    fun paint(i: Int): Int = p().getInt("paint_$i", 0)

    fun setPaint(i: Int, v: Int) = put("paint_$i", v)

    fun missionDone(i: Int): Boolean = p().getBoolean("mdone_$i", false)

    fun progress(key: String): Float {
        return when (key) {
            "best" -> bestDist
            "speed" -> topSpeed
            "clean" -> bestClean
            "nitro" -> nitroTotal.toFloat()
            "night" -> nightTotal
            else -> 0f
        }
    }

    /** Saves one finished run once. Returns titles of missions completed by it. */
    fun recordRun(r: Ride): List<String> {
        if (r.recorded) return emptyList()
        r.recorded = true
        val done = ArrayList<String>()
        val d = r.dist
        coins = coins + (d / 100f).toInt() + r.coinsGot
        if (d > bestDist) bestDist = d
        if (r.endReason != "crash" && d > bestClean) bestClean = d
        if (r.maxSpeed > topSpeed) topSpeed = r.maxSpeed
        nitroTotal = nitroTotal + r.nitroCount
        nightTotal = nightTotal + r.nightDist
        for (m in GameData.MISSIONS) {
            if (!missionDone(m.id) && progress(m.key) >= m.target) {
                put("mdone_${m.id}", true)
                coins = coins + m.reward
                done.add(m.title)
            }
        }
        return done
    }
}
