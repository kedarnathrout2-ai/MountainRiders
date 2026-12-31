package com.mountainrider.game3d

class BikeSpec(
    val name: String,
    val kind: Int,
    val vmax: Float,
    val accel: Float,
    val handling: Float,
    val brake: Float,
    val price: Int,
    val r: Float
)

class MapInfo(val name: String, val playable: Boolean, val seed: Int, val paletteId: Int)

class Mission(val id: Int, val title: String, val desc: String, val target: Float, val reward: Int, val key: String)

object GameData {
    val BIKES = arrayOf(
        BikeSpec("Adventure", 0, 150f, 4.2f, 1.0f, 1.0f, 0, 0.36f),
        BikeSpec("Sports", 1, 200f, 6.5f, 0.9f, 1.1f, 600, 0.34f),
        BikeSpec("Dirt", 2, 130f, 5.0f, 1.25f, 0.9f, 300, 0.42f)
    )

    val PAINTS: Array<FloatArray> = arrayOf(
        rgba(0f, 0.7f, 1f),
        rgba(1f, 0.54f, 0.12f),
        rgba(0.9f, 0.15f, 0.15f),
        rgba(0.2f, 0.75f, 0.3f),
        rgba(1f, 0.85f, 0.1f),
        rgba(0.95f, 0.95f, 0.95f)
    )

    val PAINT_NAMES = arrayOf("Blue", "Orange", "Red", "Green", "Yellow", "White")

    val MAPS = arrayOf(
        MapInfo("Himalayan Roads", false, 0, 0),
        MapInfo("Snow Valley", true, 23, 1),
        MapInfo("Green Forest Mountain", true, 11, 0),
        MapInfo("Desert Mountain", false, 0, 0),
        MapInfo("Waterfall Mountain", false, 0, 0),
        MapInfo("Rocky Hill Roads", false, 0, 0),
        MapInfo("Village Mountain Roads", false, 0, 0),
        MapInfo("Sunset Highway", true, 37, 2)
    )

    val WEATHER_NAMES = arrayOf("Sunny", "Fog", "Rain", "Snow")
    val GFX_NAMES = arrayOf("Low", "Medium", "High", "Ultra")

    val MISSIONS = arrayOf(
        Mission(0, "Reach 1 km", "Go 1 km in one run", 1000f, 150, "best"),
        Mission(1, "Hit 120 km/h", "Reach 120 km/h", 120f, 150, "speed"),
        Mission(2, "Clean 3 km", "Ride 3 km without crashing", 3000f, 200, "clean"),
        Mission(3, "Nitro x3", "Use nitro 3 times in total", 3f, 100, "nitro"),
        Mission(4, "Night rider", "Ride 500 m at night in total", 500f, 200, "night")
    )

    fun upgradeCost(level: Int): Int = 150 * (level + 1)

    fun palette(id: Int): MapPalette {
        return when (id) {
            1 -> MapPalette(
                grass = rgba(0.85f, 0.9f, 0.92f),
                grassDark = rgba(0.72f, 0.8f, 0.86f),
                rock = rgba(0.5f, 0.52f, 0.56f),
                snow = rgba(1f, 1f, 1f),
                road = rgba(0.35f, 0.36f, 0.4f),
                leaf = rgba(0.2f, 0.4f, 0.3f),
                leafDark = rgba(0.12f, 0.3f, 0.24f),
                trunk = rgba(0.3f, 0.22f, 0.18f),
                skyTop = rgba(0.45f, 0.6f, 0.8f),
                skyHor = rgba(0.85f, 0.9f, 0.95f),
                fog = rgba(0.85f, 0.9f, 0.95f),
                snowLine = 45f,
                peak = rgba(0.55f, 0.6f, 0.7f)
            )
            2 -> MapPalette(
                grass = rgba(0.55f, 0.5f, 0.22f),
                grassDark = rgba(0.45f, 0.4f, 0.18f),
                rock = rgba(0.55f, 0.36f, 0.25f),
                snow = rgba(1f, 0.9f, 0.85f),
                road = rgba(0.25f, 0.2f, 0.2f),
                leaf = rgba(0.35f, 0.42f, 0.18f),
                leafDark = rgba(0.25f, 0.32f, 0.12f),
                trunk = rgba(0.3f, 0.2f, 0.12f),
                skyTop = rgba(0.25f, 0.2f, 0.45f),
                skyHor = rgba(1.0f, 0.55f, 0.25f),
                fog = rgba(0.95f, 0.6f, 0.4f),
                snowLine = 110f,
                peak = rgba(0.5f, 0.35f, 0.4f)
            )
            else -> MapPalette(
                grass = rgba(0.28f, 0.56f, 0.22f),
                grassDark = rgba(0.2f, 0.45f, 0.18f),
                rock = rgba(0.45f, 0.42f, 0.4f),
                snow = rgba(0.95f, 0.97f, 1f),
                road = rgba(0.22f, 0.22f, 0.24f),
                leaf = rgba(0.12f, 0.42f, 0.18f),
                leafDark = rgba(0.08f, 0.3f, 0.14f),
                trunk = rgba(0.36f, 0.24f, 0.14f),
                skyTop = rgba(0.22f, 0.45f, 0.85f),
                skyHor = rgba(0.72f, 0.84f, 0.95f),
                fog = rgba(0.72f, 0.84f, 0.95f),
                snowLine = 95f,
                peak = rgba(0.45f, 0.48f, 0.55f)
            )
        }
    }
}
