// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.example.daytracker.ui

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

import com.example.daytracker.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.remember
import androidx.compose.foundation.clickable
import android.net.Uri
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.sp
import com.example.daytracker.data.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.daytracker.data.Category
import com.example.daytracker.data.Event
import com.example.daytracker.util.EventInfo
import com.example.daytracker.util.bestStreak
import com.example.daytracker.util.computeInfo
import com.example.daytracker.util.daysText
import com.example.daytracker.util.elapsedDays
import com.example.daytracker.util.isLeapDay
import com.example.daytracker.util.isRunningCounter
import com.example.daytracker.util.milestoneProgress
import com.example.daytracker.util.nextMilestone
import com.example.daytracker.util.pretty
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import com.example.daytracker.reminder.ReminderPrefs
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private const val MILLIS_PER_DAY = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    initial: Event?,
    onClose: () -> Unit,
    onSave: (Event) -> Unit,
    onDelete: (Event) -> Unit,
    /** Gets the saved event and the event as edited on screen (unsaved edits included). */
    onReset: (saved: Event, edited: Event) -> Unit
) {
    val key = initial?.id ?: 0L

    var title by rememberSaveable(key) { mutableStateOf(initial?.title ?: "") }
    var epochDay by rememberSaveable(key) {
        mutableStateOf(initial?.date?.toEpochDay() ?: LocalDate.now().toEpochDay())
    }
    var category by rememberSaveable(key) { mutableStateOf(initial?.category ?: Category.BIRTHDAY.name) }
    var note by rememberSaveable(key) { mutableStateOf(initial?.note ?: "") }
    var repeats by rememberSaveable(key) { mutableStateOf(initial?.repeatsYearly ?: true) }
    var remind by rememberSaveable(key) { mutableStateOf(initial?.reminderEnabled ?: false) }
    var image by rememberSaveable(key) { mutableStateOf(initial?.image ?: "") }
    var reminderMinutes by rememberSaveable(key) { mutableStateOf(initial?.reminderMinutes ?: -1) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    /** A photo picked in this editor but not saved yet is only a temporary file: remove it. */
    fun discardIfUnsaved(name: String) {
        if (name.isNotEmpty() && name != initial?.image) ImageStore.delete(context, name)
    }

    val startDay = remember(key) { initial?.date?.toEpochDay() ?: LocalDate.now().toEpochDay() }
    val hasChanges = title != (initial?.title ?: "") ||
        epochDay != startDay ||
        category != (initial?.category ?: Category.BIRTHDAY.name) ||
        note != (initial?.note ?: "") ||
        repeats != (initial?.repeatsYearly ?: true) ||
        remind != (initial?.reminderEnabled ?: false) ||
        image != (initial?.image ?: "") ||
        reminderMinutes != (initial?.reminderMinutes ?: -1)

    /** Leaves the editor without saving: a photo picked here is only temporary, so it goes too. */
    fun closeWithoutSaving() {
        discardIfUnsaved(image)
        onClose()
    }

    /** Back button and back arrow: ask first when there is something to lose. */
    fun requestClose() {
        if (hasChanges) showDiscardDialog = true else closeWithoutSaving()
    }
    BackHandler { requestClose() }
    // The picked (or existing) photo opens in the rotate/crop screen before it is saved
    var cropUri by rememberSaveable { mutableStateOf<String?>(null) }
    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) cropUri = uri.toString()
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val date = LocalDate.ofEpochDay(epochDay)
    val today = LocalDate.now()
    val categoryType = Category.from(category)
    val untitled = stringResource(R.string.editor_untitled)
    val isCounter = categoryType.isCounter
    // Habit counters never repeat yearly
    val repeatsEffective = repeats && !isCounter
    val draft = Event(
        id = key,
        title = title.trim().ifBlank { untitled },
        date = date,
        repeatsYearly = repeatsEffective,
        category = category,
        bestStreakDays = initial?.bestStreakDays ?: 0,
        resetCount = initial?.resetCount ?: 0,
        image = image
    )

    /** The event as it is on screen right now, saved or not. */
    fun editedEvent() = Event(
        id = key,
        title = title.trim().ifBlank { initial?.title.orEmpty() },
        date = date,
        repeatsYearly = repeatsEffective,
        note = note.trim(),
        category = category,
        reminderEnabled = remind,
        reminderMinutes = reminderMinutes,
        // keep the counter history and the cloud identity when editing
        bestStreakDays = initial?.bestStreakDays ?: 0,
        resetCount = initial?.resetCount ?: 0,
        syncId = initial?.syncId ?: "",
        image = image
    )

    val dateHint = when {
        isCounter && date.isAfter(today) -> stringResource(R.string.hint_future_start)
        isCounter && categoryType == Category.QUIT -> stringResource(R.string.hint_quit_day)
        isCounter -> stringResource(R.string.hint_habit_day)
        repeats && date.isLeapDay() -> stringResource(R.string.hint_leap_yearly)
        repeats -> stringResource(
            R.string.hint_yearly,
            date.dayOfMonth,
            date.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
        )
        date.isAfter(today) -> stringResource(R.string.hint_future)
        date.isEqual(today) -> stringResource(R.string.hint_today)
        else -> stringResource(R.string.hint_past)
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (initial == null) R.string.editor_title_new else R.string.editor_title_edit)) },
                navigationIcon = {
                    IconButton(onClick = { requestClose() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (initial != null) {
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.cd_delete))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Button(
                    onClick = { onSave(editedEvent()) },
                    enabled = title.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .navigationBarsPadding()
                        .height(52.dp)
                ) {
                    Text(stringResource(if (initial == null) R.string.editor_save_new else R.string.editor_save_changes))
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HeroCard(label = stringResource(R.string.hero_preview), event = draft, info = draft.computeInfo())

            Text(
                stringResource(R.string.editor_type),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Category.entries.forEach { c ->
                    FilterChip(
                        selected = category == c.name,
                        onClick = {
                            category = c.name
                            if (c.isCounter) {
                                repeats = false
                            } else if (initial == null) {
                                // Sensible default for new events: birthdays/anniversaries repeat
                                repeats = c == Category.BIRTHDAY || c == Category.ANNIVERSARY
                            }
                        },
                        label = { Text(stringResource(R.string.editor_category_chip, c.emoji, stringResource(c.labelRes))) }
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(60) },
                label = { Text(stringResource(R.string.editor_field_title)) },
                placeholder = {
                    Text(
                        when (categoryType) {
                            Category.QUIT -> stringResource(R.string.editor_placeholder_quit)
                            Category.HABIT -> stringResource(R.string.editor_placeholder_habit)
                            else -> stringResource(R.string.editor_placeholder_other)
                        }
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { showPicker = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                ) {
                    Text(stringResource(R.string.editor_date_button, date.pretty()))
                }
                Text(
                    text = dateHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(300) },
                label = { Text(stringResource(R.string.editor_field_note)) },
                minLines = 2,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                stringResource(R.string.editor_photo_optional),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() }
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val thumb = rememberEventBitmap(image, 200)
                val viewLabel = stringResource(R.string.action_view_photo)
                var viewing by remember { mutableStateOf(false) }
                if (viewing) EventPhotoViewer(image) { viewing = false }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        .then(
                            if (thumb != null) {
                                Modifier.clickable(onClickLabel = viewLabel, role = Role.Button) { viewing = true }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = if (title.isBlank()) {
                                stringResource(R.string.cd_event_photo)
                            } else {
                                stringResource(R.string.cd_event_photo_named, title)
                            },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = categoryType.emoji,
                            fontSize = 28.sp,
                            modifier = Modifier.clearAndSetSemantics { }
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) { Text(stringResource(if (image.isEmpty()) R.string.editor_add_photo else R.string.editor_change_photo)) }
                if (image.isNotEmpty()) {
                    TextButton(onClick = { discardIfUnsaved(image); image = "" }) { Text(stringResource(R.string.action_remove)) }
                }
            }
            if (image.isNotEmpty()) {
                TextButton(onClick = {
                    cropUri = Uri.fromFile(ImageStore.file(context, image)).toString()
                }) { Text(stringResource(R.string.editor_rotate_crop)) }
            }
            Text(
                stringResource(R.string.editor_photos_backed_up),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!isCounter) {
                SettingRow(
                    title = stringResource(R.string.editor_repeat_title),
                    subtitle = stringResource(R.string.editor_repeat_subtitle),
                    checked = repeats,
                    onCheckedChange = { repeats = it }
                )
            }
            SettingRow(
                title = stringResource(R.string.editor_remind_title),
                subtitle = stringResource(
                    if (isCounter) R.string.editor_remind_subtitle_counter else R.string.editor_remind_subtitle_event
                ),
                checked = remind,
                onCheckedChange = { on ->
                    remind = on
                    if (on &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )

            if (remind) {
                val defaultTime = ReminderPrefs.time(context)
                val shown = if (reminderMinutes in 0..1439) {
                    LocalTime.of(reminderMinutes / 60, reminderMinutes % 60)
                } else {
                    defaultTime
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { showTimePicker = true }) {
                        Text(
                            stringResource(
                                R.string.editor_time_button,
                                shown.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
                            )
                        )
                    }
                    if (reminderMinutes in 0..1439) {
                        TextButton(onClick = { reminderMinutes = -1 }) { Text(stringResource(R.string.editor_use_default_time)) }
                    } else {
                        Text(
                            stringResource(R.string.editor_default_time_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Streak stats and "Start over", for saved counters that are already running
            if (initial != null) {
                val savedInfo = initial.computeInfo()
                if (initial.isRunningCounter(savedInfo)) {
                    CounterStats(
                        event = initial,
                        info = savedInfo,
                        onStartOver = { showResetDialog = true }
                    )
                }
            }
        }
    }

    cropUri?.let { picked ->
        PhotoCropDialog(
            uri = Uri.parse(picked),
            onCancel = { cropUri = null },
            onDone = { bitmap ->
                cropUri = null
                scope.launch {
                    val saved = withContext(Dispatchers.IO) { ImageStore.saveBitmap(context, bitmap) }
                    if (saved == null) {
                        Toast.makeText(context, context.getString(R.string.editor_toast_image_save_failed), Toast.LENGTH_SHORT).show()
                    } else {
                        discardIfUnsaved(image)
                        image = saved
                    }
                }
            }
        )
    }

    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = epochDay * MILLIS_PER_DAY
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { epochDay = it.floorDiv(MILLIS_PER_DAY) }
                    showPicker = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showTimePicker) {
        val current = if (reminderMinutes in 0..1439) {
            LocalTime.of(reminderMinutes / 60, reminderMinutes % 60)
        } else {
            ReminderPrefs.time(context)
        }
        val timeState = rememberTimePickerState(
            initialHour = current.hour,
            initialMinute = current.minute,
            is24Hour = android.text.format.DateFormat.is24HourFormat(context)
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.editor_reminder_time_title)) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    reminderMinutes = timeState.hour * 60 + timeState.minute
                    showTimePicker = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }

    if (showResetDialog && initial != null) {
        val streak = initial.elapsedDays(initial.computeInfo())
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.dialog_start_over_title)) },
            text = {
                Text(
                    stringResource(R.string.dialog_start_over_body, streak.daysText(context), initial.title) +
                        if (hasChanges) stringResource(R.string.dialog_start_over_unsaved) else ""
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    onReset(initial, editedEvent())
                }) { Text(stringResource(R.string.dialog_start_over_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.dialog_discard_title)) },
            text = { Text(stringResource(R.string.dialog_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    closeWithoutSaving()
                }) { Text(stringResource(R.string.dialog_discard_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text(stringResource(R.string.dialog_keep_editing)) }
            }
        )
    }

    if (showDeleteDialog && initial != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.dialog_delete_title)) },
            text = { Text(stringResource(R.string.dialog_delete_body, initial.title)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    discardIfUnsaved(image)
                    onDelete(initial)
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Current / best streak, reset count, progress to the next milestone and a "Start over" button. */
@Composable
private fun CounterStats(
    event: Event,
    info: EventInfo,
    onStartOver: () -> Unit
) {
    val context = LocalContext.current
    val elapsed = event.elapsedDays(info)
    val best = event.bestStreak(info)
    val next = nextMilestone(elapsed)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.stats_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                StatItem(stringResource(R.string.stats_current), elapsed.daysText(context), Modifier.weight(1f))
                StatItem(stringResource(R.string.stats_best), best.daysText(context), Modifier.weight(1f))
                StatItem(stringResource(R.string.stats_restarts), event.resetCount.toString(), Modifier.weight(1f))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { milestoneProgress(elapsed) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Text(
                    text = stringResource(
                        R.string.next_milestone,
                        next.daysText(context),
                        (next - elapsed).daysText(context)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onStartOver,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.stats_start_over))
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
