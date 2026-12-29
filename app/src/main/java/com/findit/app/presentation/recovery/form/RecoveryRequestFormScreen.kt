package com.findit.app.presentation.recovery.form

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.presentation.components.FindItCard
import com.findit.app.presentation.components.FindItEmptyState
import com.findit.app.presentation.components.ReportKindBadge
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoveryRequestFormScreen(
    uiState: RecoveryRequestFormUiState,
    onExplanationChange: (String) -> Unit,
    onVerificationDetailsChange: (String) -> Unit,
    onAdditionalNoteChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onNavigateBack: () -> Unit,
    onSuccessHandled: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(uiState.successMessage) {
        val message = uiState.successMessage
        if (message != null) {
            onSuccessHandled(message)
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Request Recovery", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, enabled = !uiState.isSubmitting) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            uiState.eligibilityError != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(FindItSpacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    FindItEmptyState(
                        iconRes = R.drawable.ic_shield_check,
                        title = "Cannot request recovery",
                        message = uiState.eligibilityError,
                        actionLabel = "Go back",
                        onActionClick = onNavigateBack,
                    )
                }
            }

            else -> {
                val report = uiState.report
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = FindItSpacing.lg, vertical = FindItSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(FindItSpacing.md),
                ) {
                    if (report != null) {
                        FindItCard {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ReportKindBadge(kind = report.kind)
                                Text(
                                    text = report.category.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.height(FindItSpacing.sm))
                            Text(
                                text = report.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(FindItSpacing.xs))
                            Text(
                                text = report.location,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    ) {
                        Row(
                            modifier = Modifier.padding(FindItSpacing.md),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_shield_check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(FindItSpacing.sm))
                            Text(
                                text = "Private verification details are visible only to you and the item reporter. Avoid entering sensitive student ID numbers or personal contact info.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }

                    if (uiState.submitError != null) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        ) {
                            Text(
                                text = uiState.submitError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(FindItSpacing.md),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = uiState.explanation,
                        onValueChange = onExplanationChange,
                        enabled = !uiState.isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Why this item belongs to you *") },
                        placeholder = {
                            Text("Describe when and where you lost it, or how you recognize it...")
                        },
                        minLines = 3,
                        maxLines = 5,
                        isError = uiState.explanationError != null,
                        supportingText = uiState.explanationError?.let { error -> { Text(error) } },
                        shape = MaterialTheme.shapes.medium,
                    )

                    OutlinedTextField(
                        value = uiState.privateVerificationDetails,
                        onValueChange = onVerificationDetailsChange,
                        enabled = !uiState.isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Private identifying details *") },
                        placeholder = {
                            Text("Unique sticker, scratch, contents, wallpaper, or engraving...")
                        },
                        minLines = 3,
                        maxLines = 5,
                        isError = uiState.verificationError != null,
                        supportingText = {
                            Text(
                                uiState.verificationError
                                    ?: "Hidden from public listings; shared only with the reporter for verification.",
                            )
                        },
                        shape = MaterialTheme.shapes.medium,
                    )

                    OutlinedTextField(
                        value = uiState.additionalNote,
                        onValueChange = onAdditionalNoteChange,
                        enabled = !uiState.isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Additional message (optional)") },
                        placeholder = { Text("Preferred campus pickup location or availability...") },
                        minLines = 2,
                        maxLines = 4,
                        shape = MaterialTheme.shapes.medium,
                    )

                    Spacer(modifier = Modifier.height(FindItSpacing.xs))

                    Button(
                        onClick = onSubmit,
                        enabled = !uiState.isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        if (uiState.isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(modifier = Modifier.width(FindItSpacing.sm))
                            Text("Submitting request...", style = MaterialTheme.typography.labelLarge)
                        } else {
                            Text("Submit Recovery Request", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Spacer(modifier = Modifier.height(FindItSpacing.lg))
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RecoveryRequestFormScreenPreview() {
    FindItTheme {
        RecoveryRequestFormScreen(
            uiState = RecoveryRequestFormUiState(isLoading = false),
            onExplanationChange = {},
            onVerificationDetailsChange = {},
            onAdditionalNoteChange = {},
            onSubmit = {},
            onNavigateBack = {},
            onSuccessHandled = {},
        )
    }
}
