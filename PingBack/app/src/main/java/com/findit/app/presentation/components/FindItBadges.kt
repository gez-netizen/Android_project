package com.findit.app.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.findit.app.domain.model.RecoveryRequestStatus
import com.findit.app.domain.model.ReportKind
import com.findit.app.domain.model.ReportStatus
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.findItStatusColors

@Composable
fun ReportKindBadge(
    kind: ReportKind,
    modifier: Modifier = Modifier,
) {
    val statusColors = findItStatusColors()
    val (bg, fg, dot, label) = when (kind) {
        ReportKind.LOST -> BadgePalette(
            background = statusColors.warningContainer,
            foreground = statusColors.onWarningContainer,
            dot = statusColors.warning,
            label = "Lost",
        )
        ReportKind.FOUND -> BadgePalette(
            background = statusColors.successContainer,
            foreground = statusColors.onSuccessContainer,
            dot = statusColors.success,
            label = "Found",
        )
    }

    FindItPillBadge(
        label = label,
        backgroundColor = bg,
        contentColor = fg,
        dotColor = dot,
        modifier = modifier,
    )
}

@Composable
fun ReportStatusBadge(
    status: ReportStatus,
    modifier: Modifier = Modifier,
) {
    val statusColors = findItStatusColors()
    val (bg, fg, label) = when (status) {
        ReportStatus.OPEN -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            "Open",
        )
        ReportStatus.RESOLVED -> Triple(
            statusColors.successContainer,
            statusColors.onSuccessContainer,
            "Resolved",
        )
    }

    FindItPillBadge(
        label = label,
        backgroundColor = bg,
        contentColor = fg,
        modifier = modifier,
    )
}

@Composable
fun RecoveryRequestStatusBadge(
    status: RecoveryRequestStatus,
    modifier: Modifier = Modifier,
) {
    val statusColors = findItStatusColors()
    val palette = when (status) {
        RecoveryRequestStatus.PENDING -> BadgePalette(
            background = statusColors.warningContainer,
            foreground = statusColors.onWarningContainer,
            dot = statusColors.warning,
            label = status.label,
        )
        RecoveryRequestStatus.APPROVED -> BadgePalette(
            background = MaterialTheme.colorScheme.primaryContainer,
            foreground = MaterialTheme.colorScheme.onPrimaryContainer,
            dot = MaterialTheme.colorScheme.primary,
            label = status.label,
        )
        RecoveryRequestStatus.REJECTED -> BadgePalette(
            background = MaterialTheme.colorScheme.errorContainer,
            foreground = MaterialTheme.colorScheme.onErrorContainer,
            dot = MaterialTheme.colorScheme.error,
            label = status.label,
        )
        RecoveryRequestStatus.COMPLETED -> BadgePalette(
            background = statusColors.successContainer,
            foreground = statusColors.onSuccessContainer,
            dot = statusColors.success,
            label = status.label,
        )
    }

    FindItPillBadge(
        label = palette.label,
        backgroundColor = palette.background,
        contentColor = palette.foreground,
        dotColor = palette.dot,
        modifier = modifier,
    )
}

@Composable
fun FindItPillBadge(
    label: String,
    backgroundColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
) {
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(backgroundColor)
            .padding(horizontal = FindItSpacing.sm, vertical = FindItSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
        )
    }
}

private data class BadgePalette(
    val background: Color,
    val foreground: Color,
    val dot: Color,
    val label: String,
)
