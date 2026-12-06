package com.lyldz.cuha.render

enum class TableTheme(
    val key: String,
    val feltRgb: FloatArray,
    val cushionRgb: FloatArray,
    val woodLightRgb: FloatArray,
    val woodDarkRgb: FloatArray,
    val metalRgb: FloatArray,
    val diamondRgb: FloatArray,
    val accentHex: Long
) {
    CLASSIC_EMERALD(
        key = "emerald",
        feltRgb = floatArrayOf(0.055f, 0.345f, 0.195f),
        cushionRgb = floatArrayOf(0.045f, 0.285f, 0.160f),
        woodLightRgb = floatArrayOf(0.32f, 0.14f, 0.07f),
        woodDarkRgb = floatArrayOf(0.18f, 0.07f, 0.035f),
        metalRgb = floatArrayOf(0.76f, 0.62f, 0.26f),
        diamondRgb = floatArrayOf(0.93f, 0.90f, 0.80f),
        accentHex = 0xFFD4AF37L
    ),
    TOURNAMENT_BLUE(
        key = "blue",
        feltRgb = floatArrayOf(0.060f, 0.285f, 0.455f),
        cushionRgb = floatArrayOf(0.048f, 0.235f, 0.385f),
        woodLightRgb = floatArrayOf(0.28f, 0.19f, 0.12f),
        woodDarkRgb = floatArrayOf(0.14f, 0.095f, 0.06f),
        metalRgb = floatArrayOf(0.76f, 0.78f, 0.82f),
        diamondRgb = floatArrayOf(0.94f, 0.95f, 0.97f),
        accentHex = 0xFF7DD3FCL
    ),
    BURGUNDY_EBONY(
        key = "burgundy",
        feltRgb = floatArrayOf(0.375f, 0.070f, 0.115f),
        cushionRgb = floatArrayOf(0.305f, 0.055f, 0.095f),
        woodLightRgb = floatArrayOf(0.14f, 0.12f, 0.11f),
        woodDarkRgb = floatArrayOf(0.06f, 0.055f, 0.05f),
        metalRgb = floatArrayOf(0.78f, 0.64f, 0.30f),
        diamondRgb = floatArrayOf(0.92f, 0.87f, 0.74f),
        accentHex = 0xFFE6B86AL
    )
}
