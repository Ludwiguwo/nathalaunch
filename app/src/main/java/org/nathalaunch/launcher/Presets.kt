package org.nathalaunch.launcher

/** All presets use built-in resources, including fonts and fallback icons. */
internal val builtInThemes = linkedMapOf(
    "Still water" to Look(),
    "Sparrow" to Look(background = Background.Sparrow, icons = IconStyle.Symbols,
        font = FontStyle.Rounded, clock = ClockStyle.Bold, clockSize = 50),
    "Afterglow" to Look(background = Background.Dusk, icons = IconStyle.Symbols, font = FontStyle.Rounded),
    "Sandstone" to Look(background = Background.Paper, lightText = false, clock = ClockStyle.Bold,
        icons = IconStyle.Letters),
    "Evergreen" to Look(background = Background.Pine, clock = ClockStyle.Classic, icons = IconStyle.Themed,
        font = FontStyle.Serif),
    "Orbit" to Look(background = Background.Orbit, clock = ClockStyle.Digital, clockSize = 48,
        icons = IconStyle.Themed, font = FontStyle.Condensed, iconSize = 38),
    "Porcelain" to Look(background = Background.Porcelain, lightText = false, icons = IconStyle.Symbols,
        clock = ClockStyle.Light, clockSize = 60, font = FontStyle.Condensed),
    "Aurora" to Look(background = Background.Aurora, clock = ClockStyle.Stacked, clockSize = 48,
        icons = IconStyle.Colors, rowHeight = 54),
    "Bloom" to Look(background = Background.Bloom, lightText = false, clock = ClockStyle.Classic,
        font = FontStyle.Serif, icons = IconStyle.Hidden, fontSize = 20, rowHeight = 52),
    "Midnight" to Look(background = Background.Ink, clock = ClockStyle.Digital, icons = IconStyle.Dots,
        font = FontStyle.Mono, rowHeight = 53),
)

internal fun Background.title(): String =
    builtInThemes.entries.firstOrNull { it.value.background == this }?.key ?: name

/** Switching palettes should not move the alphabet, hide controls or change the user's time format. */
internal fun Look.withPreset(preset: Look) = preset.copy(
    format = format, showDate = showDate, battery = battery, topSpace = topSpace,
    alphabet = alphabet, statusBar = statusBar, quickButton = quickButton,
    labels = labels || preset.icons == IconStyle.Hidden, matchIcons = matchIcons,
)
