package com.mountainrider.game3d

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import java.util.Locale

/** Menus: main, maps, missions, settings and career. Each screen is built on demand. */
class MainActivity : Activity() {

    private lateinit var holder: FrameLayout
    private var current = "main"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Save.init(this)
        holder = FrameLayout(this)
        holder.setBackgroundColor(Ui.BG)
        setContentView(holder)
        show("main")
    }

    override fun onResume() {
        super.onResume()
        // Rebuild the current screen so coins and choices are up to date after a ride or the garage.
        show(current)
    }

    override fun onBackPressed() {
        if (current == "main") super.onBackPressed() else show("main")
    }

    private fun show(name: String) {
        current = name
        val page = when (name) {
            "maps" -> mapsPage()
            "missions" -> missionsPage()
            "settings" -> settingsPage()
            "career" -> careerPage()
            else -> mainPage()
        }
        holder.removeAllViews()
        holder.addView(page, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    private fun say(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    }

    /** A scrollable page with a title. The lambda adds the rows. */
    private fun page(title: String, build: (LinearLayout) -> Unit): View {
        val sv = ScrollView(this)
        val col = Ui.column(this)
        val pad = Ui.dp(this, 20)
        col.setPadding(pad, Ui.dp(this, 14), pad, pad)
        col.addView(Ui.text(this, title, 26f, Ui.BLUE, true))
        build(col)
        sv.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        return sv
    }

    private fun backButton(col: LinearLayout) {
        col.addView(Ui.button(this, "Back", Ui.GREY) { show("main") })
    }

    private fun km(meters: Float): String = "%.2f".format(Locale.US, meters / 1000f)

    private fun mainPage(): View = page("MOUNTAIN RIDER 3D") { col ->
        col.addView(Ui.text(this, "Coins: " + Save.coins + "   Best: " + km(Save.bestDist) + " km", 15f, Ui.ORANGE, true))
        col.addView(Ui.button(this, "START RIDE", Ui.BLUE) { GameActivity.start(this, true) })
        col.addView(Ui.button(this, "FREE RIDE", Ui.BLUE) { GameActivity.start(this, false) })
        col.addView(Ui.button(this, "CAREER MODE", Ui.ORANGE) { show("career") })
        col.addView(Ui.button(this, "BIKE GARAGE", Ui.GREY) { startActivity(Intent(this, GarageActivity::class.java)) })
        col.addView(Ui.button(this, "MAP SELECT", Ui.GREY) { show("maps") })
        col.addView(Ui.button(this, "MISSIONS", Ui.GREY) { show("missions") })
        col.addView(Ui.button(this, "SETTINGS", Ui.GREY) { show("settings") })
    }

    private fun mapsPage(): View = page("Map Select") { col ->
        col.addView(Ui.text(this, "Pick a map for your next ride.", 14f))
        GameData.MAPS.forEachIndexed { i, m ->
            val chosen = i == Save.selMap
            val label = when {
                !m.playable -> m.name + "  -  Locked: coming soon"
                chosen -> m.name + "  -  Selected"
                else -> m.name + "  -  Tap to pick"
            }
            val color = when {
                chosen -> Ui.ORANGE
                m.playable -> Ui.BLUE
                else -> Ui.GREY
            }
            col.addView(Ui.button(this, label, color) {
                if (m.playable) {
                    Save.selMap = i
                    say("Map selected")
                    show("maps")
                } else {
                    say("Locked: coming soon")
                }
            })
        }
        backButton(col)
    }

    private fun missionsPage(): View = page("Missions") { col ->
        col.addView(Ui.text(this, "Coins: " + Save.coins, 15f, Ui.ORANGE, true))
        GameData.MISSIONS.forEachIndexed { i, m ->
            val done = Save.missionDone(i)
            val now = Save.progress(m.key).coerceAtMost(m.target)
            val unit = when (m.key) {
                "speed" -> "km/h"
                "nitro" -> "uses"
                else -> "m"
            }
            val card = Ui.card(this)
            val title = if (done) m.title + "  (done)" else m.title
            card.addView(Ui.text(this, title, 17f, Ui.TEXT, true))
            card.addView(Ui.text(this, m.desc, 13f))
            card.addView(Ui.text(this, "Progress: " + now.toInt() + " / " + m.target.toInt() + " " + unit, 14f))
            card.addView(Ui.text(this, "Reward: " + m.reward + " coins", 14f, Ui.BLUE))
            col.addView(card)
        }
        backButton(col)
    }

    private fun settingsPage(): View = page("Settings") { col ->
        col.addView(Ui.text(this, "Graphics", 16f, Ui.TEXT, true))
        col.addView(Ui.choice(this, GameData.GFX_NAMES.toList(), Save.gfx, null) {
            Save.gfx = it
            show("settings")
        })
        col.addView(Ui.text(this, "Frame rate", 16f, Ui.TEXT, true))
        col.addView(Ui.choice(this, listOf("30 FPS", "60 FPS"), if (Save.fps == 30) 0 else 1, null) {
            Save.fps = if (it == 0) 30 else 60
            show("settings")
        })
        col.addView(Ui.text(this, "Sound", 16f, Ui.TEXT, true))
        col.addView(Ui.choice(this, listOf("On", "Off"), if (Save.sound) 0 else 1, null) {
            Save.sound = it == 0
            show("settings")
        })
        col.addView(Ui.text(this, "Weather", 16f, Ui.TEXT, true))
        col.addView(Ui.choice(this, GameData.WEATHER_NAMES.toList(), Save.weather, null) {
            Save.weather = it
            show("settings")
        })
        backButton(col)
    }

    private fun careerPage(): View = page("Career") { col ->
        var done = 0
        for (i in GameData.MISSIONS.indices) {
            if (Save.missionDone(i)) done++
        }
        col.addView(Ui.text(this, "Missions done: " + done + " of " + GameData.MISSIONS.size, 16f))
        col.addView(Ui.text(this, "Coins: " + Save.coins, 16f, Ui.ORANGE, true))
        col.addView(Ui.text(this, "Best distance: " + km(Save.bestDist) + " km", 16f))
        col.addView(Ui.text(this, "Top speed: " + Save.topSpeed.toInt() + " km/h", 16f))
        col.addView(Ui.text(this, "Nitro uses: " + Save.nitroTotal, 16f))
        col.addView(Ui.text(this, "Night riding: " + km(Save.nightTotal) + " km", 16f))
        col.addView(Ui.button(this, "Start career ride", Ui.BLUE) { GameActivity.start(this, true) })
        col.addView(Ui.button(this, "Missions", Ui.GREY) { show("missions") })
        backButton(col)
    }
}
