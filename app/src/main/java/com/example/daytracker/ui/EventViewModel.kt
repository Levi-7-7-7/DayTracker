package com.example.daytracker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.daytracker.data.AppDatabase
import com.example.daytracker.data.Event
import com.example.daytracker.util.bestStreak
import com.example.daytracker.util.computeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

class EventViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).eventDao()

    private val filter = MutableStateFlow(Filter.ALL)

    // Re-checks the date every minute so counts roll over at midnight while the app is open.
    private val today = flow {
        while (true) {
            emit(LocalDate.now())
            delay(60_000)
        }
    }.distinctUntilChanged()

    val state: StateFlow<HomeState> = combine(dao.observeAll(), filter, today) { events, selected, now ->
        // Upcoming first (soonest on top), then past events (most recent start on top)
        val all = events
            .map { EventUi(it, it.computeInfo(now)) }
            .sortedWith(compareBy<EventUi>({ !it.isUpcoming }, { abs(it.info.days) }))
        val visible = when (selected) {
            Filter.ALL -> all
            Filter.UPCOMING -> all.filter { it.isUpcoming }
            Filter.SINCE -> all.filter { !it.isUpcoming }
        }
        HomeState(all = all, visible = visible, filter = selected, loaded = true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    fun setFilter(value: Filter) {
        filter.value = value
    }

    fun save(event: Event) {
        viewModelScope.launch {
            if (event.id == 0L) dao.insert(event) else dao.update(event)
        }
    }

    fun delete(event: Event) {
        viewModelScope.launch { dao.delete(event) }
    }

    /**
     * Starts a habit counter over from today. The run that just ended is kept as the
     * best streak if it was the longest, and the reset is counted.
     */
    fun reset(event: Event) {
        val today = LocalDate.now()
        val restarted = event.copy(
            date = today,
            bestStreakDays = event.bestStreak(event.computeInfo(today)),
            resetCount = event.resetCount + 1
        )
        viewModelScope.launch { dao.update(restarted) }
    }

    /** Used by "Undo" after a delete or reset; keeps the original id. */
    fun restore(event: Event) {
        viewModelScope.launch { dao.insert(event) }
    }
}
