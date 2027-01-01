package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FilePresent
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AdminSettings
import com.example.data.local.PeriodEntity
import com.example.data.local.StudentEntity
import com.example.data.repository.AttendanceRepository
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocaleManager
import com.example.ui.components.AdminPinLockView
import com.example.ui.components.LanguageSelectorCard
import com.example.ui.components.PeriodEditorDialog
import com.example.ui.components.ReportShareHelper
import com.example.ui.components.SetAdminPinDialog
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.WarningAmber
import com.example.viewmodel.MainUiState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ReportsScreen(
    uiState: MainUiState,
    activeLanguage: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit,
    onVerifyPin: (String) -> Boolean,
    onSetPin: (String) -> Unit,
    onClearPin: () -> Unit,
    onLockAdmin: () -> Unit,
    onAddPeriod: (PeriodEntity) -> Unit,
    onUpdatePeriod: (PeriodEntity) -> Unit,
    onDeletePeriod: (PeriodEntity) -> Unit,
    onStudentClick: (StudentEntity) -> Unit,
    onBuildReportText: () -> String,
    onBuildReportSubject: () -> String,
    onCreateShareableCsvUri: () -> Uri?,
    onCreateShareableMarkdownUri: () -> Uri?,
    onExportMarkdownToUri: (Uri) -> Unit,
    onSaveSettings: (AdminSettings) -> Unit,
    onOpenModelGuide: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    // إذا كان رمز PIN مفعلاً ولوحة الإدارة مقفلة → اعرض شاشة القفل
    if (uiState.adminSettings.hasPinSet && !uiState.isAdminUnlocked) {
        AdminPinLockView(
            onVerifyPin = onVerifyPin,
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val settings = uiState.adminSettings

    var academyName by remember(settings.academyName) { mutableStateOf(settings.academyName) }
    var adminName by remember(settings.adminName) { mutableStateOf(settings.adminName) }
    var managerName by remember(settings.managerName) { mutableStateOf(settings.managerName) }
    var managerEmail by remember(settings.managerEmail) { mutableStateOf(settings.managerEmail) }
    var managerPhone by remember(settings.managerPhone) { mutableStateOf(settings.managerPhone) }
    var matchThreshold by remember(settings.matchThreshold) { mutableFloatStateOf(settings.matchThreshold) }
    var autoCapture by remember(settings.autoCaptureEnabled) { mutableStateOf(settings.autoCaptureEnabled) }
    var soundFeedback by remember(settings.feedbackSoundEnabled) { mutableStateOf(settings.feedbackSoundEnabled) }
    var soundVolume by remember(settings.feedbackVolumePercent) { mutableFloatStateOf(settings.feedbackVolumePercent / 100f) }
    var hapticsEnabled by remember(settings.hapticsEnabled) { mutableStateOf(settings.hapticsEnabled) }
    var livenessEnabled by remember(settings.livenessCheckEnabled) { mutableStateOf(settings.livenessCheckEnabled) }
    var showPreview by remember { mutableStateOf(false) }

    var showSetPinDialog by remember { mutableStateOf(false) }
    var editingPeriod by remember { mutableStateOf<PeriodEntity?>(null) }
    var showNewPeriodDialog by remember { mutableStateOf(false) }
    var pendingDeletePeriod by remember { mutableStateOf<PeriodEntity?>(null) }

    val mdSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri -> if (uri != null) onExportMarkdownToUri(uri) }

    LaunchedEffect(settings) {
        academyName = settings.academyName
        adminName = settings.adminName
        managerName = settings.managerName
        managerEmail = settings.managerEmail
        managerPhone = settings.managerPhone
        matchThreshold = settings.matchThreshold
        autoCapture = settings.autoCaptureEnabled
        soundFeedback = settings.feedbackSoundEnabled
        soundVolume = settings.feedbackVolumePercent / 100f
        hapticsEnabled = settings.hapticsEnabled
        livenessEnabled = settings.livenessCheckEnabled
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item(key = "reports_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.reports_title),
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = stringResource(R.string.reports_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (settings.hasPinSet) {
                        IconButton(
                            onClick = onLockAdmin,
                            modifier = Modifier.testTag("lock_admin_button")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = stringResource(R.string.pin_lock_now))
                        }
                    }
                }
            }

            // PIN Setup / Status Card
            item(key = "pin_banner") {
                Surface(
                    color = if (settings.hasPinSet) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (settings.hasPinSet) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = if (settings.hasPinSet) MaterialTheme.colorScheme.primary else WarningAmber
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(
                                    if (settings.hasPinSet) R.string.pin_lock_title else R.string.pin_setup_banner_title
                                ),
                                style = MaterialTheme.typography.labelLarge
                            )
                            if (!settings.hasPinSet) {
                                Text(
                                    text = stringResource(R.string.pin_setup_banner_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (settings.hasPinSet) {
                            TextButton(onClick = { showSetPinDialog = true }) {
                                Text(stringResource(R.string.pin_change_button))
                            }
                            TextButton(onClick = onClearPin) {
                                Text(stringResource(R.string.pin_remove_button), color = MaterialTheme.colorScheme.error)
                            }
                        } else {
                            TextButton(
                                onClick = { showSetPinDialog = true },
                                modifier = Modifier.testTag("open_set_pin_button")
                            ) {
                                Text(stringResource(R.string.pin_set_button), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Executive Daily Summary Donut Card
            item(key = "summary_card") {
                ExecutiveSummaryCard(uiState = uiState)
            }

            // Student Leaderboard Ranked to the Exact Second
            item(key = "leaderboard_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.leaderboard_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (uiState.studentRankings.isEmpty()) {
                            Text(
                                text = stringResource(R.string.leaderboard_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            uiState.studentRankings.forEach { item ->
                                val medal = when (item.rank) {
                                    1 -> "🥇"
                                    2 -> "🥈"
                                    3 -> "🥉"
                                    else -> "#${item.rank}"
                                }
                                val delayStr = if (item.avgDelaySeconds == Double.MAX_VALUE) "—"
                                else AttendanceRepository.formatDelaySecondsShort(item.avgDelaySeconds.toLong())

                                Surface(
                                    onClick = { onStudentClick(item.student) },
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = medal,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.width(34.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.student.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${String.format(Locale.US, "%.0f", item.attendancePercent)}% • $delayStr",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                                            Text(
                                                text = String.format(Locale.US, "%.1f", item.score),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Periods Manager Card (Add / Edit / Delete Morning, Evening, custom periods)
            item(key = "periods_manager_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(stringResource(R.string.period_manage_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = { showNewPeriodDialog = true },
                                modifier = Modifier.testTag("add_period_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.period_add_button))
                            }
                        }

                        uiState.periods.forEach { period ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(period.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = stringResource(
                                                R.string.period_time_range,
                                                AttendanceRepository.formatHourMinute(period.checkInHour, period.checkInMinute),
                                                AttendanceRepository.formatHourMinute(period.checkOutHour, period.checkOutMinute)
                                            ) + " • " + stringResource(R.string.period_grace_badge, period.graceMinutes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { editingPeriod = period }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.cd_edit_period), modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { pendingDeletePeriod = period }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.cd_delete_period), tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Export & Send Reports Card (Email, Share, CSV Excel, Markdown, Copy)
            item(key = "send_report_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.reports_send_section_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { showPreview = !showPreview }) {
                                Text(stringResource(R.string.report_preview_title))
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val ok = ReportShareHelper.sendReportByEmail(
                                        context = context,
                                        recipientEmail = settings.managerEmail,
                                        subject = onBuildReportSubject(),
                                        body = onBuildReportText(),
                                        csvAttachmentUri = onCreateShareableCsvUri()
                                    )
                                    if (!ok) onShowMessage(context.getString(R.string.report_no_app_error))
                                },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.report_send_email), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = {
                                    val ok = ReportShareHelper.shareReportText(context, onBuildReportSubject(), onBuildReportText())
                                    if (!ok) onShowMessage(context.getString(R.string.report_no_app_error))
                                },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.report_share_manager), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val csvUri = onCreateShareableCsvUri()
                                    if (csvUri == null) {
                                        onShowMessage(context.getString(R.string.log_export_empty))
                                    } else {
                                        val ok = ReportShareHelper.shareCsvFile(context, onBuildReportSubject(), onBuildReportText(), csvUri)
                                        if (!ok) onShowMessage(context.getString(R.string.report_no_app_error))
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(Icons.Rounded.FilePresent, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.report_send_csv_manager), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { mdSaveLauncher.launch(AttendanceRepository.defaultMarkdownFileName()) },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("export_markdown_button"),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.report_send_markdown), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                ReportShareHelper.copyReportToClipboard(context, onBuildReportSubject(), onBuildReportText())
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.report_copy_text))
                        }

                        if (showPreview) {
                            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                                Text(onBuildReportText(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(14.dp))
                            }
                        }
                    }
                }
            }

            // Language Settings Card (Active UI + Organization Default)
            item(key = "language_settings_card") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LanguageSelectorCard(
                        title = stringResource(R.string.language_picker_title),
                        selectedLanguage = activeLanguage,
                        onSelect = onLanguageSelected
                    )
                    LanguageSelectorCard(
                        title = stringResource(R.string.org_default_language_label),
                        selectedLanguage = AppLanguage.fromCode(settings.defaultLanguageCode),
                        onSelect = { orgLang ->
                            LocaleManager.setOrgDefaultLanguage(context, orgLang)
                            onSaveSettings(settings.copy(defaultLanguageCode = orgLang.code))
                        }
                    )
                }
            }

            // Smart Threshold & Admin Profile Card
            item(key = "settings_and_profile_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.smart_settings_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }

                        val thresholdPct = (matchThreshold * 100f).roundToInt()
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.label_threshold_slider, thresholdPct), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Slider(
                                value = matchThreshold,
                                onValueChange = { matchThreshold = (it * 100f).roundToInt() / 100f },
                                valueRange = 0.45f..0.85f
                            )
                            Text(stringResource(R.string.label_threshold_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.label_auto_capture_toggle), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(checked = autoCapture, onCheckedChange = { autoCapture = it })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.label_sound_feedback_toggle), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(checked = soundFeedback, onCheckedChange = { soundFeedback = it })
                        }
                        if (soundFeedback) {
                            val volPct = (soundVolume * 100f).roundToInt()
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(stringResource(R.string.label_sound_volume_slider, volPct), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Slider(
                                    value = soundVolume,
                                    onValueChange = { soundVolume = it },
                                    valueRange = 0f..1f
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.label_haptics_toggle), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(checked = hapticsEnabled, onCheckedChange = { hapticsEnabled = it })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.label_liveness_toggle), style = MaterialTheme.typography.bodyMedium)
                                Text(stringResource(R.string.label_liveness_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = livenessEnabled, onCheckedChange = { livenessEnabled = it })
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.admin_settings_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }

                        OutlinedTextField(value = academyName, onValueChange = { academyName = it }, label = { Text(stringResource(R.string.label_academy_name)) }, leadingIcon = { Icon(Icons.Rounded.Business, contentDescription = null) }, singleLine = true, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = adminName, onValueChange = { adminName = it }, label = { Text(stringResource(R.string.label_admin_name)) }, leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) }, singleLine = true, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = managerName, onValueChange = { managerName = it }, label = { Text(stringResource(R.string.label_manager_name)) }, leadingIcon = { Icon(Icons.Rounded.SupervisorAccount, contentDescription = null) }, singleLine = true, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = managerEmail, onValueChange = { managerEmail = it }, label = { Text(stringResource(R.string.label_manager_email)) }, leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = managerPhone, onValueChange = { managerPhone = it }, label = { Text(stringResource(R.string.label_manager_phone)) }, leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())

                        Button(
                            onClick = {
                                onSaveSettings(
                                    settings.copy(
                                        academyName = academyName,
                                        adminName = adminName,
                                        managerName = managerName,
                                        managerEmail = managerEmail,
                                        managerPhone = managerPhone,
                                        matchThreshold = matchThreshold,
                                        autoCaptureEnabled = autoCapture,
                                        feedbackSoundEnabled = soundFeedback,
                                        feedbackVolumePercent = (soundVolume * 100f).roundToInt(),
                                        hapticsEnabled = hapticsEnabled,
                                        livenessCheckEnabled = livenessEnabled
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_admin_settings_button"),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_save), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Model Status Footer
            item(key = "model_status_footer") {
                Surface(
                    color = if (uiState.isModelAvailable) SuccessEmerald.copy(alpha = 0.12f) else MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (uiState.isModelAvailable) Icons.Rounded.CheckCircle else Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = if (uiState.isModelAvailable) SuccessEmerald else WarningAmber
                            )
                            Text(
                                stringResource(if (uiState.isModelAvailable) R.string.model_status_ready_title else R.string.model_status_missing_title),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        TextButton(onClick = onOpenModelGuide) {
                            Text(stringResource(R.string.model_guide_button))
                        }
                    }
                }
            }
        }
    }

    if (showSetPinDialog) {
        SetAdminPinDialog(onSavePin = onSetPin, onDismiss = { showSetPinDialog = false })
    }
    if (showNewPeriodDialog) {
        PeriodEditorDialog(existing = null, onSave = onAddPeriod, onDismiss = { showNewPeriodDialog = false })
    }
    editingPeriod?.let { period ->
        PeriodEditorDialog(existing = period, onSave = onUpdatePeriod, onDismiss = { editingPeriod = null })
    }
    pendingDeletePeriod?.let { period ->
        AlertDialog(
            onDismissRequest = { pendingDeletePeriod = null },
            title = { Text(stringResource(R.string.action_delete)) },
            text = { Text(stringResource(R.string.period_delete_confirm, period.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePeriod(period)
                        pendingDeletePeriod = null
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePeriod = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ExecutiveSummaryCard(uiState: MainUiState) {
    val total = uiState.students.size
    val onTime = uiState.onTimeCountToday
    val late = uiState.lateCountToday
    val absent = uiState.absentStudentsToday.size
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.reports_summary_card_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(50)) {
                    Text(
                        text = "${uiState.averageMatchPercentToday}% ${stringResource(R.string.reports_avg_accuracy)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Box(modifier = Modifier.size(110.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 13.dp.toPx()
                        drawArc(color = trackColor, startAngle = 0f, sweepAngle = 360f, useCenter = false, style = Stroke(width = stroke, cap = StrokeCap.Round))
                        if (total > 0) {
                            var start = -90f
                            val onTimeSweep = (onTime.toFloat() / total) * 360f
                            val lateSweep = (late.toFloat() / total) * 360f
                            val absentSweep = (absent.toFloat() / total) * 360f
                            if (onTimeSweep > 0f) {
                                drawArc(SuccessEmerald, start, onTimeSweep, false, style = Stroke(stroke))
                                start += onTimeSweep
                            }
                            if (lateSweep > 0f) {
                                drawArc(WarningAmber, start, lateSweep, false, style = Stroke(stroke))
                                start += lateSweep
                            }
                            if (absentSweep > 0f) {
                                drawArc(ErrorCrimson.copy(alpha = 0.72f), start, absentSweep, false, style = Stroke(stroke))
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${uiState.attendanceRatePercent}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("${onTime + late}/$total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LegendRow(SuccessEmerald, stringResource(R.string.reports_on_time), onTime)
                    LegendRow(WarningAmber, stringResource(R.string.reports_late), late)
                    LegendRow(ErrorCrimson, stringResource(R.string.reports_absent), absent)
                }
            }
        }
    }
}

@Composable
private fun LegendRow(color: Color, label: String, count: Int) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        Text(count.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
}
