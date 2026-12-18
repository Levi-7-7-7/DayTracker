// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.ui

import com.example.daytracker.data.CalendarSync
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.daytracker.cloud.CloudRepository
import com.example.daytracker.data.AppDatabase
import com.example.daytracker.data.Event
import com.example.daytracker.data.ImageStore
import com.example.daytracker.reminder.ReminderScheduler
import com.example.daytracker.util.bestStreak
import com.example.daytracker.util.computeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.UUID
import kotlin.math.abs

class EventViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).eventDao()
    private val cloud = CloudRepository.get(app)

    private val filter = MutableStateFlow(Filter.ALL)

    init {
        // Clean up photo files that no live event uses (cancelled edits, deleted events)
        viewModelScope.launch(Dispatchers.IO) {
            val keep = dao.getAll().map { it.image }.filter { it.isNotEmpty() }.toSet()
            ImageStore.prune(app, keep)
        }
    }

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

    /** New events get a sync id; every change is stamped so the newest edit wins when syncing. */
    fun save(event: Event) {
        viewModelScope.launch {
            val stamped = event.copy(
                syncId = event.syncId.ifBlank { UUID.randomUUID().toString() },
                updatedAt = System.currentTimeMillis(),
                deleted = false
            )
            if (event.id == 0L) {
                dao.insert(stamped)
            } else {
                // A replaced or removed photo: delete the old file
                val old = dao.getBySyncId(stamped.syncId)?.image.orEmpty()
                dao.update(stamped)
                if (old.isNotEmpty() && old != stamped.image) {
                    withContext(Dispatchers.IO) { ImageStore.delete(getApplication<Application>(), old) }
                    cloud.forgetPhoto(old)
                }
            }
            cloud.requestSync()
            ReminderScheduler.reschedule(getApplication<Application>())
            CalendarSync.run(getApplication<Application>())
        }
    }

    /** Hides the event instead of erasing it, so the deletion can reach other devices. */
    fun delete(event: Event) {
        viewModelScope.launch {
            dao.update(event.copy(deleted = true, updatedAt = System.currentTimeMillis()))
            cloud.requestSync()
            ReminderScheduler.reschedule(getApplication<Application>())
            CalendarSync.run(getApplication<Application>())
        }
    }

    /**
     * Starts a habit counter over from today. The run that just ended is kept as the
     * best streak if it was the longest, and the reset is counted.
     */
    fun reset(event: Event, edited: Event = event) {
        val today = LocalDate.now()
        // The streak comes from the saved event; every other field comes from what is on screen,
        // so edits that were not saved yet are kept instead of being thrown away.
        val restarted = edited.copy(
            id = event.id,
            syncId = event.syncId,
            date = today,
            bestStreakDays = event.bestStreak(event.computeInfo(today)),
            resetCount = event.resetCount + 1,
            updatedAt = System.currentTimeMillis(),
            deleted = false
        )
        viewModelScope.launch {
            dao.update(restarted)
            if (event.image.isNotEmpty() && event.image != restarted.image) {
                withContext(Dispatchers.IO) { ImageStore.delete(getApplication<Application>(), event.image) }
                cloud.forgetPhoto(event.image)
            }
            cloud.requestSync()
            ReminderScheduler.reschedule(getApplication<Application>())
            CalendarSync.run(getApplication<Application>())
        }
    }

    /** Used by "Undo" after a delete or reset; puts the original back as the newest change. */
    fun restore(event: Event) {
        viewModelScope.launch {
            dao.insert(event.copy(deleted = false, updatedAt = System.currentTimeMillis()))
            cloud.requestSync()
            ReminderScheduler.reschedule(getApplication<Application>())
            CalendarSync.run(getApplication<Application>())
        }
    }
}
