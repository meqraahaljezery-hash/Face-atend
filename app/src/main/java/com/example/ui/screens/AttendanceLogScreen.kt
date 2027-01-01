package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import com.example.core.i18n.LocaleManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AttendanceEntity
import com.example.data.local.StudentEntity
import com.example.data.repository.AttendanceRepository
import com.example.ui.components.ReportShareHelper
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.WarningAmber
import com.example.viewmodel.LogFilter
import com.example.viewmodel.MainUiState

@Composable
fun AttendanceLogScreen(
    uiState: MainUiState,
    onFilterChange: (LogFilter) -> Unit,
    onSearchChange: (String) -> Unit,
    onExportCsvToUri: (android.net.Uri) -> Unit,
    onExportMarkdownToUri: (android.net.Uri) -> Unit,
    onBuildReportText: () -> String,
    onBuildReportSubject: () -> String,
    onClearToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showClearDialog by remember { mutableStateOf(false) }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> if (uri != null) onExportCsvToUri(uri) }

    val mdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri -> if (uri != null) onExportMarkdownToUri(uri) }

    val showingAbsent = uiState.logFilter == LogFilter.ABSENT
    val displayCount = if (showingAbsent) uiState.filteredAbsentStudents.size else uiState.visibleAttendanceLogs.size

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "log_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(stringResource(R.string.log_title), style = MaterialTheme.typography.headlineMedium)
                        Text(stringResource(R.string.log_records_count, displayCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (uiState.todayAttendance.isNotEmpty() && uiState.logFilter == LogFilter.TODAY) {
                        IconButton(onClick = { showClearDialog = true }, modifier = Modifier.testTag("clear_today_logs_button")) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(R.string.log_clear_today), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            item(key = "export_row") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { csvLauncher.launch(AttendanceRepository.defaultCsvFileName()) },
                        enabled = uiState.todayAttendance.isNotEmpty() || uiState.allAttendance.isNotEmpty() || uiState.absentStudentsToday.isNotEmpty(),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("export_csv_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(stringResource(R.string.log_export_csv), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { mdLauncher.launch(AttendanceRepository.defaultMarkdownFileName()) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(stringResource(R.string.log_export_md), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(
                        onClick = { ReportShareHelper.shareReportText(context, onBuildReportSubject(), onBuildReportText()) },
                        modifier = Modifier.size(48.dp).testTag("quick_share_manager_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.log_share_quick), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            item(key = "filter_chips") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(selected = uiState.logFilter == LogFilter.TODAY, onClick = { onFilterChange(LogFilter.TODAY) }, label = { Text("${stringResource(R.string.log_filter_today)} (${uiState.todayAttendance.size})") }) }
                    item { FilterChip(selected = uiState.logFilter == LogFilter.LATE, onClick = { onFilterChange(LogFilter.LATE) }, label = { Text("${stringResource(R.string.log_filter_late)} (${uiState.lateCountToday})") }) }
                    item { FilterChip(selected = uiState.logFilter == LogFilter.ABSENT, onClick = { onFilterChange(LogFilter.ABSENT) }, label = { Text("${stringResource(R.string.log_filter_absent)} (${uiState.absentStudentsToday.size})") }) }
                    item { FilterChip(selected = uiState.logFilter == LogFilter.ALL, onClick = { onFilterChange(LogFilter.ALL) }, label = { Text(stringResource(R.string.log_filter_all)) }) }
                }
            }

            if (uiState.allAttendance.isNotEmpty() || uiState.absentStudentsToday.isNotEmpty()) {
                item(key = "log_search") {
                    OutlinedTextField(
                        value = uiState.logSearchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text(stringResource(R.string.search_students_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (uiState.logSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_search_clear))
                                }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (showingAbsent) {
                if (uiState.filteredAbsentStudents.isEmpty()) {
                    item(key = "no_absent") {
                        Surface(color = SuccessEmerald.copy(alpha = 0.12f), shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SuccessEmerald, modifier = Modifier.size(40.dp))
                                Text(stringResource(R.string.log_all_present_title), style = MaterialTheme.typography.titleMedium, color = SuccessEmerald, textAlign = TextAlign.Center)
                                Text(stringResource(R.string.log_all_present_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            }
                        }
                    }
                } else {
                    items(items = uiState.filteredAbsentStudents, key = { "absent_${it.id}" }) { student ->
                        AbsentStudentCard(student = student)
                    }
                }
            } else if (uiState.visibleAttendanceLogs.isEmpty()) {
                item(key = "empty_logs") {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(modifier = Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                            }
                            Text(stringResource(R.string.log_empty_title), style = MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.log_empty_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                    }
                }
            } else {
                items(items = uiState.visibleAttendanceLogs, key = { it.id }) { record ->
                    AttendanceRecordCard(record = record, showFullDate = uiState.logFilter == LogFilter.ALL)
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.log_clear_today)) },
            text = { Text(stringResource(R.string.log_clear_confirm)) },
            confirmButton = {
                TextButton(onClick = { onClearToday(); showClearDialog = false }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun AttendanceRecordCard(record: AttendanceEntity, showFullDate: Boolean) {
    val inTime = if (showFullDate) AttendanceRepository.formatDisplayDateTime(record.checkInTimestamp)
    else AttendanceRepository.formatDisplayTimeWithSeconds(record.checkInTimestamp)
    val outTime = record.checkOutTimestamp?.let { AttendanceRepository.formatDisplayTimeWithSeconds(it) }
        ?: stringResource(R.string.student_not_checked_out)
    val percent = (record.similarityScore * 100f).toInt().coerceIn(0, 100)
    val accentColor = if (record.isLate) WarningAmber else SuccessEmerald

    Card(
        modifier = Modifier.fillMaxWidth().testTag("attendance_record_${record.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(record.studentName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val context = androidx.compose.ui.platform.LocalContext.current
                    Text(
                        LocaleManager.localizedPeriodName(context, record.periodName.ifBlank { record.sessionName }),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Surface(color = accentColor.copy(alpha = 0.14f), shape = RoundedCornerShape(50)) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val statusLabel = if (record.lateMinutes > 0) {
                        stringResource(R.string.attendance_late_badge, record.lateMinutes)
                    } else {
                        LocaleManager.localizedStatus(context, record.status)
                    }
                    Text(statusLabel, style = MaterialTheme.typography.labelMedium, color = accentColor, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, tint = SuccessEmerald, modifier = Modifier.size(14.dp))
                    Text(inTime, style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(14.dp))
                    Text(outTime, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                    Text(AttendanceRepository.formatDelaySecondsShort(record.checkInDelaySeconds), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("$percent% • ${record.workedMinutes}m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AbsentStudentCard(student: StudentEntity) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.25f)),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(ErrorCrimson.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PersonOff, contentDescription = null, tint = ErrorCrimson, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(student.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.student_reg_number, student.registrationNumber), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(color = ErrorCrimson.copy(alpha = 0.12f), shape = RoundedCornerShape(50)) {
                Text(stringResource(R.string.attendance_status_absent), style = MaterialTheme.typography.labelMedium, color = ErrorCrimson, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
            }
        }
    }
}
