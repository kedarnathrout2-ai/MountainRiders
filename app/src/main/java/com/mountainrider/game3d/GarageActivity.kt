package com.mountainrider.game3d

import android.app.Activity
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/** Draws the bike being edited, slowly turning when the player drags. GL thread only, apart from the setters. */
class GarageRenderer : GLSurfaceView.Renderer {
    @Volatile
    var yaw = 0.6f

    @Volatile
    private var bikeIdx = 0

    @Volatile
    private var paintIdx = 0

    @Volatile
    private var dirty = true

    private var sp: SceneProg? = null
    private var bike: BikeModel? = null
    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val mId = FloatArray(16)
    private val mT = FloatArray(16)
    private val mW = FloatArray(16)

    init {
        Mat.identity(mId)
    }

    /** Called from the UI thread. The model is rebuilt on the GL thread on the next frame. */
    fun setBike(index: Int, paint: Int) {
        bikeIdx = index
        paintIdx = paint
        dirty = true
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.043f, 0.063f, 0.125f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        sp = SceneProg()
        // Buffers from an old context are gone, so just forget them.
        bike = null
        dirty = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width.coerceAtLeast(1), height.coerceAtLeast(1))
        val aspect = width.coerceAtLeast(1).toFloat() / height.coerceAtLeast(1).toFloat()
        Mat.perspective(proj, 0.9f, aspect, 0.1f, 50f)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (dirty) {
            dirty = false
            bike?.delete()
            bike = null
            val spec = GameData.BIKES[bikeIdx.coerceIn(0, GameData.BIKES.size - 1)]
            val paint = GameData.PAINTS[paintIdx.coerceIn(0, GameData.PAINTS.size - 1)]
            bike = BikeModel(spec.kind, paint, spec.r, Save.kit)
        }
        val p = sp ?: return
        val bk = bike ?: return

        val ex = sin(yaw) * 4.2f
        val ez = cos(yaw) * 4.2f
        val ey = 1.4f
        Mat.lookAt(view, ex, ey, ez, 0f, 0.5f, 0f)
        Mat.mul(vp, proj, view)

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(p.id)
        GLES20.glUniformMatrix4fv(p.uVP, 1, false, vp, 0)
        GLES20.glUniform3f(p.uEye, ex, ey, ez)
        GLES20.glUniform3f(p.uLightDir, 0.505f, 0.808f, 0.303f)
        GLES20.glUniform3f(p.uLightCol, 1f, 0.97f, 0.9f)
        GLES20.glUniform1f(p.uAmbient, 0.4f)
        GLES20.glUniform3f(p.uFogColor, 0.043f, 0.063f, 0.125f)
        GLES20.glUniform1f(p.uFogOn, 0f)
        GLES20.glUniform1f(p.uFogNear, 0f)
        GLES20.glUniform1f(p.uFogFar, 1f)
        GLES20.glUniform1f(p.uLit, 1f)
        GLES20.glUniform1f(p.uAlpha, 1f)

        val r = bk.r
        val shineOn = Save.gfx >= 1
        for (i in bk.body.indices) {
            GLES20.glUniform1f(p.uShine, if (shineOn) bk.bodyShine[i] else 0f)
            draw(p, bk.body[i], mId)
        }
        GLES20.glUniform1f(p.uShine, 0f)
        Mat.translate(mW, 0f, r, 1f)
        draw(p, bk.frontAssem, mW)
        draw(p, bk.forkSlider, mW)
        draw(p, bk.frontWheel, mW)
        Mat.translate(mT, 0f, r, -0.9f)
        draw(p, bk.rearWheel, mT)

        if (Save.gfx >= 1) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
            GLES20.glDepthMask(false)
            GLES20.glUniform1f(p.uEmit, 1f)
            GLES20.glUniform1f(p.uLit, 0f)
            draw(p, bk.underglow, mId)
            GLES20.glUniform1f(p.uEmit, 0f)
            GLES20.glUniform1f(p.uLit, 1f)
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }
    }

    private fun draw(p: SceneProg, m: GlMesh, model: FloatArray) {
        GLES20.glUniformMatrix4fv(p.uModel, 1, false, model, 0)
        m.bind(p.aPos, p.aNormal, p.aColor)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, m.vertexCount)
    }
}

/** Bike garage: 3D preview on the left, bikes, paint, buying and upgrades on the right. */
class GarageActivity : Activity() {

    private lateinit var glView: GLSurfaceView
    private lateinit var renderer: GarageRenderer
    private lateinit var side: LinearLayout
    private var cur = 0
    private var lastX = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Save.init(this)
        BikeAsset.preload(this)
        cur = Save.selBike.coerceIn(0, GameData.BIKES.size - 1)

        renderer = GarageRenderer()
        renderer.setBike(cur, Save.paint(cur))
        glView = GLSurfaceView(this)
        glView.setEGLContextClientVersion(2)
        glView.setEGLConfigChooser(8, 8, 8, 8, 24, 0)
        glView.setRenderer(renderer)
        glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        glView.setOnTouchListener { _, e -> onPreviewTouch(e) }

        side = Ui.column(this)
        val sv = ScrollView(this)
        sv.setBackgroundColor(Ui.PANEL)
        sv.addView(side, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))

        val root = LinearLayout(this)
        root.orientation = LinearLayout.HORIZONTAL
        root.setBackgroundColor(Ui.BG)
        root.addView(glView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        root.addView(sv, LinearLayout.LayoutParams(Ui.dp(this, 360), LinearLayout.LayoutParams.MATCH_PARENT))
        setContentView(root)
        renderSide()
    }

    override fun onResume() {
        super.onResume()
        glView.onResume()
    }

    override fun onPause() {
        glView.onPause()
        super.onPause()
    }

    private fun onPreviewTouch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> lastX = e.x
            MotionEvent.ACTION_MOVE -> {
                renderer.yaw = renderer.yaw + (e.x - lastX) * 0.01f
                lastX = e.x
            }
        }
        return true
    }

    private fun say(s: String) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    }

    private fun pick(i: Int) {
        cur = i
        renderer.setBike(cur, Save.paint(cur))
        renderSide()
    }

    private fun buy() {
        val price = GameData.BIKES[cur].price
        if (Save.coins < price) {
            say("Need " + (price - Save.coins) + " more coins")
            return
        }
        Save.coins = Save.coins - price
        Save.unlock(cur)
        say("Bike unlocked")
        renderSide()
    }

    private fun upgrade(key: String, lvl: Int) {
        if (!Save.unlocked(cur)) {
            say("Buy this bike first")
            return
        }
        val cost = GameData.upgradeCost(lvl)
        if (Save.coins < cost) {
            say("Need " + (cost - Save.coins) + " more coins")
            return
        }
        Save.coins = Save.coins - cost
        Save.setLevel(key, cur, lvl + 1)
        renderSide()
    }

    private fun renderSide() {
        side.removeAllViews()
        val pad = Ui.dp(this, 14)
        side.setPadding(pad, pad, pad, pad)
        side.addView(Ui.text(this, "Bike Garage", 24f, Ui.BLUE, true))
        side.addView(Ui.text(this, "Coins: " + Save.coins, 16f, Ui.ORANGE, true))
        side.addView(Ui.text(this, "Drag the bike on the left to turn it.", 13f))

        // Bike cards
        for (i in GameData.BIKES.indices) {
            val b = GameData.BIKES[i]
            val owned = Save.unlocked(i)
            val status = when {
                owned && Save.selBike == i -> "in use"
                owned -> "owned"
                else -> "locked, " + b.price + " coins"
            }
            val marker = if (i == cur) "> " else ""
            val card = Ui.card(this)
            card.addView(Ui.text(this, marker + b.name + " (" + status + ")", 16f, Ui.TEXT, true))
            card.addView(Ui.text(this, "Top speed " + b.vmax.toInt() + " km/h, speed-up " + b.accel +
                ", turning " + b.handling + ", brakes " + b.brake, 12f))
            card.setOnClickListener { pick(i) }
            side.addView(card)
        }

        // Buy or select the chosen bike
        if (Save.unlocked(cur)) {
            if (Save.selBike == cur) {
                side.addView(Ui.button(this, "Selected for rides", Ui.GREY) {})
            } else {
                side.addView(Ui.button(this, "Use this bike for rides", Ui.BLUE) {
                    Save.selBike = cur
                    say("Bike selected")
                    renderSide()
                })
            }
        } else {
            side.addView(Ui.button(this, "Buy for " + GameData.BIKES[cur].price + " coins", Ui.ORANGE) { buy() })
        }

        // Body kit: stock, sport fairing or off-road parts. Cycles and rebuilds the preview.
        val kitNames = listOf("Stock", "Sport fairing", "Off-road")
        side.addView(Ui.button(this, "Body kit: " + kitNames[Save.kit.coerceIn(0, kitNames.size - 1)], Ui.BLUE) {
            Save.kit = (Save.kit + 1) % kitNames.size
            renderer.setBike(cur, Save.paint(cur))
            renderSide()
        })

        // Paint, 6 colours in two rows
        side.addView(Ui.text(this, "Paint", 16f, Ui.TEXT, true))
        val names = GameData.PAINT_NAMES.toList()
        val sel = Save.paint(cur)
        for (offset in listOf(0, 3)) {
            val labels = names.subList(offset, offset + 3)
            val local = if (sel >= offset && sel < offset + 3) sel - offset else -1
            side.addView(Ui.choice(this, labels, local, null) { k ->
                Save.setPaint(cur, offset + k)
                renderer.setBike(cur, offset + k)
                renderSide()
            })
        }

        // Upgrades
        side.addView(Ui.text(this, "Upgrades", 16f, Ui.TEXT, true))
        val stats = listOf(Pair("eng", "Engine"), Pair("brk", "Brakes"), Pair("sus", "Suspension"))
        for (s in stats) {
            val key = s.first
            val lvl = Save.level(key, cur)
            val row = Ui.card(this)
            row.addView(Ui.text(this, s.second + "  level " + lvl + " of 3", 15f))
            if (lvl >= 3) {
                row.addView(Ui.text(this, "Max level", 14f, Ui.ORANGE, true))
            } else {
                val cost = GameData.upgradeCost(lvl)
                row.addView(Ui.button(this, "Upgrade for " + cost + " coins", Ui.BLUE) { upgrade(key, lvl) })
            }
            side.addView(row)
        }

        side.addView(Ui.button(this, "Back", Ui.GREY) { finish() })
    }
}
