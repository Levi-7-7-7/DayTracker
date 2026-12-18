// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.example.daytracker.ui

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.stringResource
import com.example.daytracker.R
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.daytracker.cloud.CloudRepository
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.daytracker.data.categoryType
import com.example.daytracker.util.bestStreak
import com.example.daytracker.util.breakdown
import com.example.daytracker.util.displayNumber
import com.example.daytracker.util.displayUnit
import com.example.daytracker.util.elapsedDays
import com.example.daytracker.util.isRunningCounter
import com.example.daytracker.util.pretty
import com.example.daytracker.util.yearsText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeState,
    snackbarHostState: SnackbarHostState,
    onFilter: (Filter) -> Unit,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    onAccount: () -> Unit,
    notificationsBlocked: Boolean = false,
    onFixNotifications: () -> Unit = {}
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.new_event)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Header(state, onAccount) }

            if (notificationsBlocked) {
                item { NotificationBanner(onFixNotifications) }
            }

            if (state.loaded && state.all.isEmpty()) {
                item { EmptyState(onAdd) }
            } else {
                item { FilterRow(state, onFilter) }
                if (state.loaded && state.visible.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.home_nothing_in_list),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                }
                items(state.visible, key = { it.event.id }) { ui ->
                    EventCard(ui = ui, onClick = { onEdit(ui.event.id) })
                }
            }
            item {
                Text(
                    text = stringResource(R.string.made_by, stringResource(R.string.developer_name)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                )
            }
        }
    }
}

/** Shown when an event has a reminder but notifications are blocked, so it could never fire. */
@Composable
private fun NotificationBanner(onFix: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.notif_banner_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = stringResource(R.string.notif_banner_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Button(onClick = onFix) { Text(stringResource(R.string.notif_banner_button)) }
        }
    }
}

@Composable
private fun Header(state: HomeState, onAccount: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.home_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val cloud = CloudRepository.get(LocalContext.current)
            val account by cloud.user.collectAsStateWithLifecycle()
            if (account != null) AccountAvatar(cloud, 36.dp, onNoPhoto = onAccount)
            IconButton(onClick = onAccount) {
                Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.cd_account_backup))
            }
        }

        val next = state.all.firstOrNull { it.isUpcoming }
        val longest = state.all.filter { !it.isUpcoming }.maxByOrNull { -it.info.days }
        when {
            next != null -> HeroCard(stringResource(R.string.hero_next_up), next.event, next.info)
            longest != null -> HeroCard(stringResource(R.string.hero_longest_running), longest.event, longest.info)
            else -> Unit
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterRow(state: HomeState, onFilter: (Filter) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Filter.entries.forEach { filter ->
            val count = when (filter) {
                Filter.ALL -> state.all.size
                Filter.UPCOMING -> state.all.count { it.isUpcoming }
                Filter.SINCE -> state.all.count { !it.isUpcoming }
            }
            FilterChip(
                selected = state.filter == filter,
                onClick = { onFilter(filter) },
                label = { Text(stringResource(R.string.filter_chip_label, stringResource(filter.labelRes), count)) }
            )
        }
    }
}

@Composable
private fun EventCard(ui: EventUi, onClick: () -> Unit) {
    val event = ui.event
    val info = ui.info
    val context = LocalContext.current
    val largeText = isLargeText()
    val viewLabel = stringResource(R.string.action_view_photo)
    val numberColor = when {
        info.days == 0L -> MaterialTheme.colorScheme.tertiary
        info.isUpcoming -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val photo = rememberEventBitmap(event.image, 160)
            var viewing by remember { mutableStateOf(false) }
            if (viewing) EventPhotoViewer(event.image) { viewing = false }
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    .then(
                        if (photo != null) {
                            Modifier.clickable(onClickLabel = viewLabel, role = Role.Button) { viewing = true }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (photo != null) {
                    Image(
                        bitmap = photo,
                        contentDescription = stringResource(R.string.cd_event_photo_named, event.title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = event.categoryType().emoji,
                        fontSize = 24.sp,
                        modifier = Modifier.clearAndSetSemantics { }
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (largeText) 3 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                val isCounter = event.isRunningCounter(info)
                Text(
                    text = if (isCounter) {
                        stringResource(R.string.card_since_date, event.date.pretty())
                    } else {
                        listOfNotNull(event.yearsText(context, info), event.date.pretty()).joinToString(" · ")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (largeText) 3 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                // For counters, also mention an earlier run that was longer than the current one
                val best = event.bestStreak(info)
                val detail = listOfNotNull(
                    info.breakdown(context),
                    if (isCounter && best > event.elapsedDays(info)) {
                        context.getString(R.string.card_best_days, best.toInt())
                    } else {
                        null
                    }
                ).joinToString(" · ").ifEmpty { null }
                if (detail != null) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = event.displayNumber(context, info),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = numberColor
                )
                val unit = event.displayUnit(context, info)
                if (unit.isNotEmpty()) {
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = "⏳", fontSize = 56.sp, modifier = Modifier.clearAndSetSemantics { })
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.empty_body),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onAdd) { Text(stringResource(R.string.empty_button)) }
    }
}
