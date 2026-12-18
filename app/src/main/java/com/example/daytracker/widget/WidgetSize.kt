// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.widget

/** How much the widget shows, depending on how big the person has made it. */
enum class WidgetSize {
    /** Days left/since and the event name only. */
    SMALL,
    /** Adds the label, the unit and the date. */
    MEDIUM,
    /** Adds the photo, the weekday and the extra detail line. */
    LARGE;

    companion object {
        /** [widthDp] and [heightDp] are the widget's size on the home screen, in dp. */
        fun forSize(widthDp: Int, heightDp: Int): WidgetSize = when {
            widthDp < 150 || heightDp < 100 -> SMALL
            (widthDp >= 250 && heightDp >= 120) || (widthDp >= 180 && heightDp >= 190) -> LARGE
            else -> MEDIUM
        }
    }
}
