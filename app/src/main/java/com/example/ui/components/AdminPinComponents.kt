package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.PeriodEntity
import com.example.data.repository.AttendanceRepository

/**
 * شاشة قفل لوحة الإدارة برمز PIN (لوحة أرقام عربية أنيقة).
 */
@Composable
fun AdminPinLockView(
    onVerifyPin: (String) -> Boolean,
    modifier: Modifier = Modifier
) {
    var entered by remember { mutableStateOf("") }
    var errorVisible by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.pin_lock_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.pin_lock_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))

        // PIN Dots
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val dotCount = entered.length.coerceAtLeast(4).coerceAtMost(6)
            for (i in 0 until dotCount) {
                val filled = i < entered.length
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            if (filled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                )
            }
        }

        if (errorVisible) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.pin_wrong_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("OK", "0", "DEL")
        )
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    row.forEach { key ->
                        when (key) {
                            "DEL" -> {
                                IconButton(
                                    onClick = {
                                        if (entered.isNotEmpty()) {
                                            entered = entered.dropLast(1)
                                            errorVisible = false
                                        }
                                    },
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                        contentDescription = stringResource(R.string.cd_pin_backspace)
                                    )
                                }
                            }
                            "OK" -> {
                                Button(
                                    onClick = {
                                        if (onVerifyPin(entered)) {
                                            entered = ""
                                            errorVisible = false
                                        } else {
                                            entered = ""
                                            errorVisible = true
                                        }
                                    },
                                    enabled = entered.length >= 4,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .testTag("pin_submit_button")
                                ) {
                                    Text("✓", style = MaterialTheme.typography.titleLarge)
                                }
                            }
                            else -> {
                                Surface(
                                    onClick = {
                                        if (entered.length < 6) {
                                            entered += key
                                            errorVisible = false
                                            if (entered.length >= 4 && onVerifyPin(entered)) {
                                                entered = ""
                                            }
                                        }
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = key,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SetAdminPinDialog(
    onSavePin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pin_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { raw ->
                        if (raw.length <= 6 && raw.all { it.isDigit() }) {
                            pin = raw
                            showError = false
                        }
                    },
                    label = { Text(stringResource(R.string.pin_dialog_hint)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text(stringResource(R.string.pin_dialog_error)) }
                    } else null,
                    modifier = Modifier.fillMaxWidth().testTag("set_pin_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (pin.length in 4..6) {
                        onSavePin(pin)
                        onDismiss()
                    } else {
                        showError = true
                    }
                },
                modifier = Modifier.testTag("confirm_set_pin_button")
            ) {
                Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun PeriodEditorDialog(
    existing: PeriodEntity?,
    onSave: (PeriodEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var inHour by remember { mutableIntStateOf(existing?.checkInHour ?: 8) }
    var inMinute by remember { mutableIntStateOf(existing?.checkInMinute ?: 0) }
    var outHour by remember { mutableIntStateOf(existing?.checkOutHour ?: 12) }
    var outMinute by remember { mutableIntStateOf(existing?.checkOutMinute ?: 0) }
    var grace by remember { mutableIntStateOf(existing?.graceMinutes ?: 15) }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (existing == null) R.string.period_new_title else R.string.period_edit_title
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    label = { Text(stringResource(R.string.period_name_label)) },
                    placeholder = { Text(stringResource(R.string.period_name_hint)) },
                    singleLine = true,
                    isError = nameError,
                    modifier = Modifier.fillMaxWidth().testTag("period_name_input")
                )

                Text(
                    text = "${stringResource(R.string.period_check_in_label)}: ${AttendanceRepository.formatHourMinute(inHour, inMinute)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogStepper(stringResource(R.string.label_hour), inHour.toString().padStart(2, '0'), { inHour = (inHour + 23) % 24 }, { inHour = (inHour + 1) % 24 }, Modifier.weight(1f))
                    DialogStepper(stringResource(R.string.label_minute), inMinute.toString().padStart(2, '0'), { inMinute = (inMinute + 55) % 60 }, { inMinute = (inMinute + 5) % 60 }, Modifier.weight(1f))
                }

                Text(
                    text = "${stringResource(R.string.period_check_out_label)}: ${AttendanceRepository.formatHourMinute(outHour, outMinute)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialogStepper(stringResource(R.string.label_hour), outHour.toString().padStart(2, '0'), { outHour = (outHour + 23) % 24 }, { outHour = (outHour + 1) % 24 }, Modifier.weight(1f))
                    DialogStepper(stringResource(R.string.label_minute), outMinute.toString().padStart(2, '0'), { outMinute = (outMinute + 55) % 60 }, { outMinute = (outMinute + 5) % 60 }, Modifier.weight(1f))
                }

                DialogStepper(
                    label = stringResource(R.string.label_grace_minutes),
                    value = "$grace",
                    onDecrement = { grace = (grace - 5).coerceAtLeast(0) },
                    onIncrement = { grace = (grace + 5).coerceAtMost(90) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val clean = name.trim()
                    if (clean.isEmpty()) {
                        nameError = true
                    } else {
                        onSave(
                            PeriodEntity(
                                id = existing?.id ?: 0L,
                                name = clean,
                                checkInHour = inHour,
                                checkInMinute = inMinute,
                                checkOutHour = outHour,
                                checkOutMinute = outMinute,
                                graceMinutes = grace,
                                sortOrder = existing?.sortOrder ?: 99
                            )
                        )
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("confirm_save_period_button")
            ) {
                Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun DialogStepper(
    label: String,
    value: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onDecrement) { Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(18.dp)) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onIncrement) { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp)) }
        }
    }
}
