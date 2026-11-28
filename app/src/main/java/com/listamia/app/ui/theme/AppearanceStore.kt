package com.listamia.app.ui.theme

import android.content.Context

class AppearanceStore(context: Context) {
    private val prefs = context.getSharedPreferences("listamia_appearance", Context.MODE_PRIVATE)
    fun read() = Appearance(
        ThemeChoice.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeChoice.LIGHT,
        DensityChoice.entries.firstOrNull { it.name == prefs.getString("density", null) } ?: DensityChoice.COMPACT,
    )
    fun write(value: Appearance) {
        prefs.edit().putString("theme", value.theme.name).putString("density", value.density.name).apply()
    }
}
