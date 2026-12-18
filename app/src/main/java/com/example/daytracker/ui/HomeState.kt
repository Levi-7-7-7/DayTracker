// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.ui

import com.example.daytracker.R
import androidx.annotation.StringRes
import com.example.daytracker.data.Event
import com.example.daytracker.util.EventInfo
import com.example.daytracker.util.isRunningCounter

/** An event together with its computed countdown / days-since info. */
data class EventUi(val event: Event, val info: EventInfo) {
    /** A habit counter that has started (even today) belongs under "Since", not "Upcoming". */
    val isUpcoming: Boolean get() = info.isUpcoming && !event.isRunningCounter(info)
}

enum class Filter(@StringRes val labelRes: Int) {
    ALL(R.string.filter_all),
    UPCOMING(R.string.filter_upcoming),
    SINCE(R.string.filter_since)
}

data class HomeState(
    val all: List<EventUi> = emptyList(),
    val visible: List<EventUi> = emptyList(),
    val filter: Filter = Filter.ALL,
    val loaded: Boolean = false
)
