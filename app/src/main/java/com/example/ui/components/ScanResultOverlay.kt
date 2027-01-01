package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.i18n.LocaleManager
import com.example.data.repository.AttendanceAction
import com.example.data.repository.AttendanceRepository
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.WarningAmber
import com.example.viewmodel.PeriodScanOutcome

@Composable
fun ScanResultOverlay(
    outcome: PeriodScanOutcome,
    periodName: String,
    capturedFace: Bitmap?,
    autoCloseDurationMs: Int = 2000,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val localizedPeriod = LocaleManager.localizedPeriodName(context, periodName)

    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        when (outcome) {
            is PeriodScanOutcome.Success -> {
                val isLate = outcome.lateMinutes > 0 && outcome.action == AttendanceAction.CHECK_IN && !outcome.isRepeat
                val accent = when {
                    outcome.isRepeat -> MaterialTheme.colorScheme.primary
                    isLate -> WarningAmber
                    else -> SuccessEmerald
                }
                val title = if (outcome.action == AttendanceAction.CHECK_IN) {
                    stringResource(R.string.attendance_check_in_confirmed, outcome.studentName)
                } else {
                    stringResource(R.string.attendance_check_out_confirmed, outcome.studentName)
                }
                val badgeScale = remember { Animatable(0.4f) }
                val progress = remember { Animatable(1f) }
                LaunchedEffect(outcome) {
                    badgeScale.animateTo(
                        1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
                LaunchedEffect(outcome) {
                    progress.animateTo(
                        0f,
                        animationSpec = tween(durationMillis = autoCloseDurationMs, easing = LinearEasing)
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.extraLarge,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            if (capturedFace != null && !capturedFace.isRecycled) {
                                Image(
                                    bitmap = capturedFace.asImageBitmap(),
                                    contentDescription = stringResource(R.string.cd_captured_face),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(92.dp)
                                        .clip(CircleShape)
                                        .border(3.dp, accent, CircleShape)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .scale(badgeScale.value)
                                        .clip(CircleShape)
                                        .background(accent)
                                        .border(2.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isLate) Icons.Rounded.Schedule else Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(80.dp)
                                        .scale(badgeScale.value)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isLate) Icons.Rounded.Schedule else Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(48.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            textAlign = TextAlign.Center
                        )

                        if (localizedPeriod.isNotBlank()) {
                            Surface(
                                color = accent.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = localizedPeriod,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = AttendanceRepository.formatDisplayTimeWithSeconds(outcome.timestamp),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text("•", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${(outcome.similarity * 100f).toInt()}%",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }

                        if (outcome.isRepeat) {
                            Text(
                                text = stringResource(
                                    if (outcome.action == AttendanceAction.CHECK_IN) R.string.attendance_already_done_in
                                    else R.string.attendance_already_done_out
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        } else if (isLate) {
                            Text(
                                text = stringResource(R.string.attendance_late_badge, outcome.lateMinutes),
                                style = MaterialTheme.typography.labelLarge,
                                color = WarningAmber
                            )
                        }

                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { progress.value },
                            color = accent,
                            trackColor = accent.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                        )
                        Text(
                            text = stringResource(R.string.attendance_auto_closing),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is PeriodScanOutcome.NotCheckedInYet -> {
                ResultErrorCard(
                    icon = Icons.Rounded.WarningAmber,
                    accent = WarningAmber,
                    title = stringResource(R.string.attendance_not_checked_in_yet, outcome.studentName),
                    description = null,
                    onBack = onBack,
                    onRetry = onRetry
                )
            }

            PeriodScanOutcome.SpoofSuspect -> {
                ResultErrorCard(
                    icon = Icons.Rounded.VerifiedUser,
                    accent = ErrorCrimson,
                    title = stringResource(R.string.liveness_failed_title),
                    description = stringResource(R.string.liveness_failed_desc),
                    onBack = onBack,
                    onRetry = onRetry
                )
            }

            PeriodScanOutcome.NoMatch -> {
                ResultErrorCard(
                    icon = Icons.Rounded.ErrorOutline,
                    accent = ErrorCrimson,
                    title = stringResource(R.string.attendance_no_match_title),
                    description = stringResource(R.string.attendance_no_match_desc),
                    onBack = onBack,
                    onRetry = onRetry
                )
            }
        }
    }
}

@Composable
private fun ResultErrorCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    title: String,
    description: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.extraLarge,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(42.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text(stringResource(R.string.nav_back))
                }
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_retry))
                }
            }
        }
    }
}
