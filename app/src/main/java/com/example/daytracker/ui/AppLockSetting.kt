// Day Tracker - Copyright (c) 2026 Lijo Thomas. Released under the MIT License (see LICENSE).
package com.example.daytracker.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.daytracker.R
import com.example.daytracker.applock.AppLock
import com.example.daytracker.applock.AppLockAuth

/**
 * "App lock" switch in Account and backup. Turning it on or off asks for the fingerprint / screen
 * lock first, so someone holding an unlocked phone cannot switch it off.
 */
@Composable
fun AppLockSetting() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(AppLock.isEnabled(context)) }

    fun change(want: Boolean) {
        val activity = context.findFragmentActivity() ?: return
        val canAsk = AppLockAuth.available(context)
        if (!canAsk) {
            if (want) {
                Toast.makeText(context, context.getString(R.string.app_lock_setup_needed), Toast.LENGTH_LONG).show()
            } else {
                // The phone's own lock was removed, so there is nothing to ask: just switch it off
                AppLock.setEnabled(context, false)
                on = false
            }
            return
        }
        AppLockAuth.authenticate(
            activity = activity,
            title = context.getString(if (want) R.string.app_lock_confirm_on else R.string.app_lock_confirm_off),
            subtitle = null,
            onSuccess = {
                AppLock.setEnabled(context, want)
                on = want
            }
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = on, role = Role.Switch, onValueChange = { change(it) }),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.app_lock_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                stringResource(R.string.app_lock_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = on, onCheckedChange = null)
    }
}
