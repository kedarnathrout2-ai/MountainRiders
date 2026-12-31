package com.mountainrider.game3d

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/** One ride: 3D view, HUD, pause and end panels. */
class GameActivity : Activity() {

    companion object {
        fun start(ctx: Context, countdown: Boolean) {
            val i = Intent(ctx, GameActivity::class.java)
            i.putExtra("bike", Save.selBike)
            i.putExtra("map", Save.selMap)
            i.putExtra("countdown", countdown)
            ctx.startActivity(i)
        }
    }

    private lateinit var glView: GLSurfaceView
    private lateinit var renderer: GameRenderer
    private lateinit var pausePanel: View
    private lateinit var endPanel: View
    private lateinit var endText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Save.init(this)
        BikeAsset.preload(this)
        Session.reset()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val b = intent.getIntExtra("bike", 0).coerceIn(0, GameData.BIKES.size - 1)
        var mapIdx = intent.getIntExtra("map", 2).coerceIn(0, GameData.MAPS.size - 1)
        if (!GameData.MAPS[mapIdx].playable) mapIdx = 2
        val cfg = RideConfig(
            GameData.BIKES[b],
            Save.paint(b),
            Save.level("eng", b),
            Save.level("brk", b),
            Save.level("sus", b),
            mapIdx,
            Save.weather,
            intent.getBooleanExtra("countdown", true)
        )

        glView = GLSurfaceView(this)
        glView.setEGLContextClientVersion(2)
        glView.setEGLConfigChooser(8, 8, 8, 8, 24, 0)
        renderer = GameRenderer(cfg, Save.gfx, Save.fps) { ev ->
            runOnUiThread { onGameEvent(ev) }
        }
        glView.setRenderer(renderer)
        glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY

        // Lower resolution on the low graphics settings to keep the frame rate up.
        val scale = when (Save.gfx) {
            0 -> 0.6f
            1 -> 0.8f
            else -> 1f
        }
        if (scale < 1f) {
            glView.post {
                val w = (glView.width * scale).toInt().coerceAtLeast(1)
                val h = (glView.height * scale).toInt().coerceAtLeast(1)
                glView.holder.setFixedSize(w, h)
            }
        }

        pausePanel = buildPausePanel()
        pausePanel.visibility = View.GONE
        endPanel = buildEndPanel()
        endPanel.visibility = View.GONE

        val root = FrameLayout(this)
        root.setBackgroundColor(Ui.BG)
        root.addView(glView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        root.addView(HudView(this), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        root.addView(pausePanel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        root.addView(endPanel, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(root)
        immersive()
    }

    private fun immersive() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }

    override fun onResume() {
        super.onResume()
        immersive()
        glView.onResume()
        if (Save.sound) renderer.audio = Audio(GameData.BIKES[Save.selBike.coerceIn(0, GameData.BIKES.size - 1)].kind).also { it.start() }
    }

    override fun onPause() {
        val a = renderer.audio
        renderer.audio = null
        a?.stop()
        // Leaving the screen pauses the ride, so a phone call or lock does not run it.
        if (!Session.paused && Session.ride?.ended != true) Session.actions.add(Session.ACT_PAUSE)
        glView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        // Save whatever distance was covered, once.
        if (isFinishing && this::renderer.isInitialized) renderer.finishRide()
        super.onDestroy()
    }

    override fun onBackPressed() {
        when {
            pausePanel.visibility == View.VISIBLE -> resumeRide()
            endPanel.visibility == View.VISIBLE -> leaveToMenu()
            else -> pauseRide()
        }
    }

    private fun onGameEvent(ev: String) {
        when (ev) {
            "ended" -> showEnd()
            "missions" -> {
                val names = Session.completed
                if (names.isNotEmpty()) {
                    Toast.makeText(this, "Mission complete: " + names.joinToString(", "), Toast.LENGTH_LONG).show()
                }
            }
            "pause" -> pausePanel.visibility = if (Session.paused) View.VISIBLE else View.GONE
        }
    }

    private fun showEnd() {
        val r = Session.ride
        val why = when (r?.sReason) {
            "crash" -> "You crashed into something."
            "fuel" -> "You ran out of fuel."
            else -> "Ride over."
        }
        val km = "%.2f km".format(Locale.US, (r?.sDist ?: 0f) / 1000f)
        endText.text = why + "\nDistance: " + km
        pausePanel.visibility = View.GONE
        endPanel.visibility = View.VISIBLE
    }

    private fun pauseRide() {
        if (!Session.paused) Session.actions.add(Session.ACT_PAUSE)
        pausePanel.visibility = View.VISIBLE
    }

    private fun resumeRide() {
        if (Session.paused) Session.actions.add(Session.ACT_PAUSE)
        pausePanel.visibility = View.GONE
    }

    private fun restartFromPanel() {
        Session.actions.add(Session.ACT_RESTART)
        pausePanel.visibility = View.GONE
        endPanel.visibility = View.GONE
    }

    private fun leaveToMenu() {
        finish()
    }

    private fun buildPausePanel(): View {
        val wrap = FrameLayout(this)
        wrap.setBackgroundColor(Color.argb(200, 11, 16, 32))
        wrap.isClickable = true
        val card = Ui.card(this)
        card.addView(Ui.text(this, "Paused", 26f, Ui.TEXT, true))
        card.addView(Ui.button(this, "Resume", Ui.BLUE) { resumeRide() })
        card.addView(Ui.button(this, "Restart", Ui.ORANGE) { restartFromPanel() })
        card.addView(Ui.button(this, "Main menu", Ui.GREY) { leaveToMenu() })
        wrap.addView(card, FrameLayout.LayoutParams(Ui.dp(this, 320), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        return wrap
    }

    private fun buildEndPanel(): View {
        val wrap = FrameLayout(this)
        wrap.setBackgroundColor(Color.argb(200, 11, 16, 32))
        wrap.isClickable = true
        val card = Ui.card(this)
        card.addView(Ui.text(this, "Ride over", 26f, Ui.TEXT, true))
        endText = Ui.text(this, "", 16f)
        card.addView(endText)
        card.addView(Ui.button(this, "Restart", Ui.ORANGE) { restartFromPanel() })
        card.addView(Ui.button(this, "Main menu", Ui.GREY) { leaveToMenu() })
        wrap.addView(card, FrameLayout.LayoutParams(Ui.dp(this, 320), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        return wrap
    }
}
