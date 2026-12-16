// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.ui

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
    onReset: (Event) -> Unit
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

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    /** A photo picked in this editor but not saved yet is only a temporary file: remove it. */
    fun discardIfUnsaved(name: String) {
        if (name.isNotEmpty() && name != initial?.image) ImageStore.delete(context, name)
    }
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
    val isCounter = categoryType.isCounter
    // Habit counters never repeat yearly
    val repeatsEffective = repeats && !isCounter
    val draft = Event(
        id = key,
        title = title.trim().ifBlank { "Untitled" },
        date = date,
        repeatsYearly = repeatsEffective,
        category = category,
        bestStreakDays = initial?.bestStreakDays ?: 0,
        resetCount = initial?.resetCount ?: 0,
        image = image
    )

    val dateHint = when {
        isCounter && date.isAfter(today) -> "Future start date: counts down until you begin."
        isCounter && categoryType == Category.QUIT -> "The day you quit. Counts the days since."
        isCounter -> "The day you started. Counts the days since."
        repeats && date.isLeapDay() -> "Counts down to 29 February every year " +
            "(28 February in years without a leap day)."
        repeats -> "Counts down to the next ${date.dayOfMonth} " +
            "${date.month.getDisplayName(TextStyle.FULL, Locale.getDefault())}, every year."
        date.isAfter(today) -> "Future date: shows a countdown."
        date.isEqual(today) -> "That's today."
        else -> "Past date: shows how many days have passed."
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (initial == null) "New event" else "Edit event") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (initial != null) {
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete")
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
                    onClick = {
                        onSave(
                            Event(
                                id = key,
                                title = title.trim(),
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
                        )
                    },
                    enabled = title.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .navigationBarsPadding()
                        .height(52.dp)
                ) {
                    Text(if (initial == null) "Save event" else "Save changes")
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
            HeroCard(label = "PREVIEW", event = draft, info = draft.computeInfo())

            Text("Type", style = MaterialTheme.typography.titleSmall)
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
                        label = { Text("${c.emoji} ${c.label}") }
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(60) },
                label = { Text("Title") },
                placeholder = {
                    Text(
                        when (categoryType) {
                            Category.QUIT -> "e.g. Quit sugar, Quit smoking"
                            Category.HABIT -> "e.g. Morning walk, Read daily"
                            else -> "e.g. Mom's birthday, Quit sugar"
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
                        .height(56.dp)
                ) {
                    Text("📅  ${date.pretty()}")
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
                label = { Text("Note (optional)") },
                minLines = 2,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            Text("Photo (optional)", style = MaterialTheme.typography.titleSmall)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val thumb = rememberEventBitmap(image, 200)
                var viewing by remember { mutableStateOf(false) }
                if (viewing) EventPhotoViewer(image) { viewing = false }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        .then(if (thumb != null) Modifier.clickable { viewing = true } else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumb != null) {
                        Image(
                            bitmap = thumb,
                            contentDescription = "Event photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(text = categoryType.emoji, fontSize = 28.sp)
                    }
                }
                OutlinedButton(
                    onClick = {
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) { Text(if (image.isEmpty()) "Add photo" else "Change photo") }
                if (image.isNotEmpty()) {
                    TextButton(onClick = { discardIfUnsaved(image); image = "" }) { Text("Remove") }
                }
            }
            if (image.isNotEmpty()) {
                TextButton(onClick = {
                    cropUri = Uri.fromFile(ImageStore.file(context, image)).toString()
                }) { Text("Rotate / crop photo") }
            }
            Text(
                "Photos are backed up to your account when you're signed in.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!isCounter) {
                SettingRow(
                    title = "Repeat every year",
                    subtitle = "Great for birthdays and anniversaries",
                    checked = repeats,
                    onCheckedChange = { repeats = it }
                )
            }
            SettingRow(
                title = "Remind me",
                subtitle = if (isCounter) {
                    "Celebrate milestones: 1, 3, 7, 14, 30, 90 days and more"
                } else {
                    "Day before, on the day, and every 100 days for past dates, at the time you pick"
                },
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { showTimePicker = true }) {
                        Text("\u23F0  " + shown.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)))
                    }
                    if (reminderMinutes in 0..1439) {
                        TextButton(onClick = { reminderMinutes = -1 }) { Text("Use default time") }
                    } else {
                        Text(
                            "Default time. Change it in Account & backup.",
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
                        Toast.makeText(context, "Couldn't save that image", Toast.LENGTH_SHORT).show()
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
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Cancel") }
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
            title = { Text("Reminder time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    reminderMinutes = timeState.hour * 60 + timeState.minute
                    showTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } }
        )
    }

    if (showResetDialog && initial != null) {
        val streak = initial.elapsedDays(initial.computeInfo())
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Start over?") },
            text = {
                Text(
                    "Your ${streak.daysText()} on \"${initial.title}\" will be kept in your " +
                        "best streak, and the counter restarts from today. You can undo right after."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showResetDialog = false
                    onReset(initial)
                }) { Text("Start over") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteDialog && initial != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete this event?") },
            text = { Text("\"${initial.title}\" will be removed. You can undo right after.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    onDelete(initial)
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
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
        modifier = Modifier.fillMaxWidth(),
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
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Current / best streak, reset count, progress to the next milestone and a "Start over" button. */
@Composable
private fun CounterStats(
    event: Event,
    info: EventInfo,
    onStartOver: () -> Unit
) {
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
                text = "Your streak",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                StatItem("Current", elapsed.daysText(), Modifier.weight(1f))
                StatItem("Best", best.daysText(), Modifier.weight(1f))
                StatItem("Restarts", event.resetCount.toString(), Modifier.weight(1f))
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
                    text = "Next milestone: ${next.daysText()} · ${(next - elapsed).daysText()} to go",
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
                Text("Start over from today")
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
