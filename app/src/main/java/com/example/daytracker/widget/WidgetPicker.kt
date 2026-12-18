// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.widget

import com.example.daytracker.data.Event
import com.example.daytracker.util.EventInfo
import com.example.daytracker.util.computeInfo
import com.example.daytracker.util.isRunningCounter
import java.time.LocalDate

enum class WidgetKind { NEXT_UP, LONGEST_RUNNING }

data class WidgetPick(val event: Event, val info: EventInfo, val kind: WidgetKind)

/**
 * The event the home-screen widget shows: the soonest upcoming one, otherwise the one that has been
 * running longest. Same rule as the hero card at the top of the home screen.
 * Returns null when there are no events.
 */
fun pickWidgetEvent(events: List<Event>, today: LocalDate = LocalDate.now()): WidgetPick? {
    val all = events.map { it to it.computeInfo(today) }
    // A habit counter that has started (even today) counts as "since", not "upcoming"
    val (upcoming, since) = all.partition { (event, info) -> info.isUpcoming && !event.isRunningCounter(info) }

    upcoming.minByOrNull { it.second.days }?.let { (event, info) ->
        return WidgetPick(event, info, WidgetKind.NEXT_UP)
    }
    since.maxByOrNull { -it.second.days }?.let { (event, info) ->
        return WidgetPick(event, info, WidgetKind.LONGEST_RUNNING)
    }
    return null
}
