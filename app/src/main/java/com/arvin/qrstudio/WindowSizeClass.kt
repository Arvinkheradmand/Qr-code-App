package com.arvin.qrstudio

/**
 * Width classes are based on the available app window in dp, not device model.
 * This keeps layouts correct in split-screen, foldable and resizable windows.
 */
enum class WindowSizeClass { COMPACT, MEDIUM, EXPANDED, LARGE }

fun windowSizeClass(widthDp: Int): WindowSizeClass = when {
    widthDp < 600 -> WindowSizeClass.COMPACT
    widthDp < 840 -> WindowSizeClass.MEDIUM
    widthDp < 1200 -> WindowSizeClass.EXPANDED
    else -> WindowSizeClass.LARGE
}
