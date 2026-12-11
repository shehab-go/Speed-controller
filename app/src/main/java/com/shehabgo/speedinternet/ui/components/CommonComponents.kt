package com.shehabgo.speedinternet.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.shehabgo.speedinternet.R
import com.shehabgo.speedinternet.core.model.SpeedHistory
import com.shehabgo.speedinternet.ui.theme.Radius300
import com.shehabgo.speedinternet.ui.theme.Radius400
import com.shehabgo.speedinternet.ui.theme.Radius500
import com.shehabgo.speedinternet.ui.theme.Radius600
import com.shehabgo.speedinternet.ui.theme.SpacingTokens
import com.shehabgo.speedinternet.ui.theme.SpeedInternetTheme
import kotlin.math.max

@Composable
fun ErrorActionBanner(
    message: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
) {
    DsToastAlert(
        message = message,
        variant = DsAlertVariant.Error,
        actionLabel = actionLabel,
        onAction = onActionClick,
        onDismiss = onDismiss,
        modifier = modifier,
    )
}

@Composable
fun EmptyStateCard(
    @DrawableRes iconRes: Int,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val shadowTint = scheme.onSurface.copy(alpha = 0.07f)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = SpacingTokens.CardElevation,
                shape = Radius500,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            ),
        colors = CardDefaults.cardColors(
            containerColor = scheme.surface,
        ),
        shape = Radius500,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(scheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onActionClick != null) {
                Spacer(modifier = Modifier.height(4.dp))
                DsButton(
                    text = actionLabel,
                    onClick = onActionClick,
                    size = DsButtonSize.Medium,
                    variant = DsButtonVariant.Filled,
                )
            }
        }
    }
}

@Composable
fun ShimmerListPlaceholder(
    itemCount: Int,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "shimmerAlpha",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Split metric card geometry placeholder
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp),
            shape = Radius500,
            color = MaterialTheme.colorScheme.surface.copy(alpha = alpha),
        ) {}

        // Gauge / hero block geometry placeholder
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp),
            shape = Radius500,
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = alpha),
        ) {}

        // Floating pill row geometry placeholders
        repeat((itemCount - 1).coerceAtLeast(1)) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                shape = Radius400,
                color = MaterialTheme.colorScheme.surface.copy(alpha = alpha),
            ) {}
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeedSparklineCard(
    history: SpeedHistory,
    totalDownloadedFormatted: String,
    totalUploadedFormatted: String,
    activeSessions: Int,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val dlColor = scheme.primary
    val ulColor = scheme.secondary
    val gridColor = scheme.outlineVariant
    val shadowTint = scheme.onSurface.copy(alpha = 0.07f)
    val dlStroke = remember { Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val ulStroke = remember { Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    val chartDescription = stringResource(
        R.string.label_live_traffic,
    ) + ": " + totalDownloadedFormatted + " / " + totalUploadedFormatted

    Card(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = SpacingTokens.CardElevation,
                shape = Radius500,
                ambientColor = shadowTint,
                spotColor = shadowTint,
            ),
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        shape = Radius500,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.label_live_traffic),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                )
                Surface(
                    color = scheme.primaryContainer,
                    shape = CircleShape,
                ) {
                    Text(
                        text = "${stringResource(R.string.label_active_sessions)}: $activeSessions",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = scheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    .semantics { contentDescription = chartDescription },
            ) {
                val dlSamples = history.downloadSamplesBytesPerSec
                val ulSamples = history.uploadSamplesBytesPerSec

                for (i in 1..2) {
                    val y = size.height * (i / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.5f,
                    )
                }

                val peak = max(
                    1024L,
                    max(
                        dlSamples.maxOrNull() ?: 0L,
                        ulSamples.maxOrNull() ?: 0L,
                    ),
                ).toFloat()

                fun buildLinePath(samples: List<Long>): Path {
                    val path = Path()
                    if (samples.isEmpty()) return path
                    val count = samples.size
                    val stepX = if (count <= 1) size.width else size.width / (count - 1).toFloat()
                    samples.forEachIndexed { index, value ->
                        val x = index * stepX
                        val norm = (value.toFloat() / peak).coerceIn(0f, 1f)
                        val y = size.height - (norm * (size.height - 12f)) - 6f
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    return path
                }

                if (dlSamples.size >= 2) {
                    val dlPath = buildLinePath(dlSamples)
                    val fillPath = Path().apply {
                        addPath(dlPath)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(dlColor.copy(alpha = 0.22f), dlColor.copy(alpha = 0f)),
                        ),
                    )
                    drawPath(path = dlPath, color = dlColor, style = dlStroke)
                }

                if (ulSamples.size >= 2) {
                    val ulPath = buildLinePath(ulSamples)
                    drawPath(path = ulPath, color = ulColor, style = ulStroke)
                }
            }

            PocketHairlineDivider()

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_downward),
                        contentDescription = null,
                        tint = dlColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${stringResource(R.string.label_session_total)} · $totalDownloadedFormatted",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_upward),
                        contentDescription = null,
                        tint = ulColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${stringResource(R.string.label_upload)} · $totalUploadedFormatted",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
fun PrivacyPolicyDialog(
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = Radius600,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_shield),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.privacy_policy_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.privacy_policy_full_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = Radius400,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(
                    text = stringResource(R.string.settings_done),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    )
}

@Composable
fun VpnDisclosureDialog(
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    readOnlyMode: Boolean = false,
) {
    var showPrivacyPolicy by remember { mutableStateOf(false) }

    if (showPrivacyPolicy) {
        PrivacyPolicyDialog(
            onDismiss = { showPrivacyPolicy = false },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = Radius600,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_shield),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.disclosure_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.disclosure_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                DisclosureBullet(text = stringResource(R.string.disclosure_bullet_local))
                DisclosureBullet(text = stringResource(R.string.disclosure_bullet_privacy))
                DisclosureBullet(text = stringResource(R.string.disclosure_bullet_control))

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = Radius300,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.disclosure_system_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(
                        onClick = { showPrivacyPolicy = true },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_shield),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.label_privacy_policy),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                shape = Radius400,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(
                    text = stringResource(
                        if (readOnlyMode) R.string.action_apply else R.string.action_grant_and_continue,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        dismissButton = if (readOnlyMode) {
            null
        } else {
            {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    )
}

@Composable
private fun DisclosureBullet(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SparklinePreview() {
    SpeedInternetTheme {
        SpeedSparklineCard(
            history = SpeedHistory(
                downloadSamplesBytesPerSec = listOf(120_000L, 450_000L, 980_000L, 860_000L, 1_024_000L),
                uploadSamplesBytesPerSec = listOf(45_000L, 110_000L, 260_000L, 180_000L, 220_000L),
            ),
            totalDownloadedFormatted = "42.5 MB",
            totalUploadedFormatted = "6.4 MB",
            activeSessions = 8,
            modifier = Modifier.padding(16.dp),
        )
    }
}
