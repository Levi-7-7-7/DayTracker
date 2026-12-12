package com.example.daytracker.ui

import com.example.daytracker.data.Event
import com.example.daytracker.util.EventInfo

/** An event together with its computed countdown / days-since info. */
data class EventUi(val event: Event, val info: EventInfo)

enum class Filter(val label: String) {
    ALL("All"),
    UPCOMING("Upcoming"),
    SINCE("Since")
}

data class HomeState(
    val all: List<EventUi> = emptyList(),
    val visible: List<EventUi> = emptyList(),
    val filter: Filter = Filter.ALL,
    val loaded: Boolean = false
)
