// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.example.daytracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role

import com.example.daytracker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.daytracker.data.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.daytracker.data.Event
import com.example.daytracker.data.categoryType
import com.example.daytracker.ui.theme.HeroBrush
import com.example.daytracker.util.EventInfo
import com.example.daytracker.util.breakdown
import com.example.daytracker.util.daysText
import com.example.daytracker.util.displayNumber
import com.example.daytracker.util.displayUnit
import com.example.daytracker.util.elapsedDays
import com.example.daytracker.util.isRunningCounter
import com.example.daytracker.util.nextMilestone
import com.example.daytracker.util.pretty

/** Loads an event's photo off the main thread. Null while loading or when there is none. */
@Composable
fun rememberEventBitmap(name: String, maxSide: Int): ImageBitmap? {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, name) {
        value = if (name.isBlank()) null else withContext(Dispatchers.IO) {
            ImageStore.load(context, name, maxSide)?.asImageBitmap()
        }
    }
    return bitmap
}

/** True when the person has set the system font size well above normal; layouts then let text wrap. */
@Composable
fun isLargeText(): Boolean = LocalDensity.current.fontScale > 1.3f

/** Large gradient card showing one event's count. Used on the home screen and as the editor preview. */
@Composable
fun HeroCard(
    label: String,
    event: Event,
    info: EventInfo,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val onHero = Color.White
    val photo = rememberEventBitmap(event.image, 200)
    val viewLabel = stringResource(R.string.action_view_photo)
    val largeText = isLargeText()
    var viewing by remember { mutableStateOf(false) }
    if (viewing) EventPhotoViewer(event.image) { viewing = false }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(HeroBrush)
            .padding(20.dp)
    ) {
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = stringResource(R.string.cd_event_photo_named, event.title),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(64.dp)
                    .clip(CircleShape)
                    .border(2.dp, onHero.copy(alpha = 0.6f), CircleShape)
                    .clickable(onClickLabel = viewLabel, role = Role.Button) { viewing = true }
            )
        }
        Column(modifier = Modifier.padding(end = if (photo != null) 76.dp else 0.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = onHero.copy(alpha = 0.8f)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${event.categoryType().emoji}  ${event.title}",
                style = MaterialTheme.typography.titleLarge,
                color = onHero,
                maxLines = if (largeText) 3 else 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = event.displayNumber(context, info),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = onHero
                )
                val unit = event.displayUnit(context, info)
                if (unit.isNotEmpty()) {
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.titleMedium,
                        color = onHero.copy(alpha = 0.9f),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
            }
            val detail = info.breakdown(context)
            Text(
                text = if (detail != null) "$detail  ·  ${info.target.pretty()}" else info.target.pretty(),
                style = MaterialTheme.typography.bodyMedium,
                color = onHero.copy(alpha = 0.8f)
            )
            if (event.isRunningCounter(info)) {
                val elapsed = event.elapsedDays(info)
                val next = nextMilestone(elapsed)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.next_milestone,
                        next.daysText(context),
                        (next - elapsed).daysText(context)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = onHero.copy(alpha = 0.8f)
                )
            }
        }
    }
}
