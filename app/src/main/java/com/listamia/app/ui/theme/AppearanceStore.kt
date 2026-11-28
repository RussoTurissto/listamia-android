package com.listamia.app.ui.theme

import android.content.Context

class AppearanceStore(context: Context) {
    private val prefs = context.getSharedPreferences("listamia_appearance", Context.MODE_PRIVATE)
    private fun color(key: String): Int? = if (prefs.contains(key)) prefs.getInt(key, 0) else null
    fun read() = Appearance(
        theme = ThemeChoice.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeChoice.LIGHT,
        density = DensityChoice.entries.firstOrNull { it.name == prefs.getString("density", null) } ?: DensityChoice.COMPACT,
        style = DiaryStyle.entries.firstOrNull { it.name == prefs.getString("style", null) } ?: DiaryStyle.CLASSIC,
        paper = PaperChoice.entries.firstOrNull { it.name == prefs.getString("paper", null) } ?: PaperChoice.LINED,
        ink = InkChoice.entries.firstOrNull { it.name == prefs.getString("ink", null) } ?: InkChoice.DEFAULT,
        paperTexture = prefs.getBoolean("paperTexture", true),
        animations = prefs.getBoolean("animations", true),
        font = DiaryFont.entries.firstOrNull { it.name == prefs.getString("font", null) } ?: DiaryFont.PRINT,
        headingFont = DiaryFont.entries.firstOrNull { it.name == prefs.getString("headingFont", null) } ?: DiaryFont.PRINT,
        header = HeaderChoice.entries.firstOrNull { it.name == prefs.getString("header", null) } ?: HeaderChoice.MOUNTAINS,
        headerHeight = HeaderHeight.entries.firstOrNull { it.name == prefs.getString("headerHeight", null) } ?: HeaderHeight.COMPACT,
        headingColorMode = HeadingColorMode.entries.firstOrNull { it.name == prefs.getString("headingColorMode", null) } ?: HeadingColorMode.UNIFORM,
        headingColor = color("headingColor"), priorityColor = color("priorityColor"), workColor = color("workColor"),
        personalColor = color("personalColor"), notesColor = color("notesColor"),
    )
    fun write(value: Appearance) {
        prefs.edit().putString("theme", value.theme.name).putString("density", value.density.name)
            .putString("style", value.style.name).putString("paper", value.paper.name)
            .putString("ink", value.ink.name).putBoolean("paperTexture", value.paperTexture)
            .putBoolean("animations", value.animations).putString("font", value.font.name)
            .putString("headingFont", value.headingFont.name).putString("header", value.header.name)
            .putString("headerHeight", value.headerHeight.name).putString("headingColorMode", value.headingColorMode.name)
            .apply {
                mapOf("headingColor" to value.headingColor, "priorityColor" to value.priorityColor,
                    "workColor" to value.workColor, "personalColor" to value.personalColor, "notesColor" to value.notesColor).forEach { (key, color) ->
                    if (color == null) remove(key) else putInt(key, color)
                }
            }.apply()
    }
}
