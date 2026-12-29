package com.findit.app.presentation.reportform

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.findit.app.R
import com.findit.app.domain.model.ItemCategory
import com.findit.app.domain.model.ReportKind
import com.findit.app.presentation.components.FindItCard
import com.findit.app.presentation.components.FindItEmptyState
import com.findit.app.presentation.components.FindItReportImage
import com.findit.app.presentation.components.ReportKindBadge
import com.findit.app.presentation.theme.FindItSpacing
import com.findit.app.presentation.theme.FindItTheme
import com.findit.app.presentation.util.formatReportDate
import com.findit.app.presentation.util.localMillisToUtcPickerMillis
import com.findit.app.presentation.util.utcDateMillisToLocalStartOfDay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportFormScreen(
    uiState: ReportFormUiState,
    onTitleChange: (String) -> Unit,
    onCategoryChange: (ItemCategory) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onLocationChange: (String) -> Unit,
    onEventDateChange: (Long) -> Unit,
    onCharacteristicsChange: (String) -> Unit,
    onRewardChange: (String) -> Unit,
    onImageSelected: (String?) -> Unit,
    onRemoveImage: () -> Unit,
    onSubmit: () -> Unit,
    onNavigateBack: () -> Unit,
    onSuccessHandled: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDatePicker by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onImageSelected(uri.toString())
        }
    }

    LaunchedEffect(uiState.submissionSuccessMessage) {
        val message = uiState.submissionSuccessMessage
        if (message != null) {
            onSuccessHandled(message)
        }
    }

    if (showDatePicker) {
        val todayUtcEnd = remember { localMillisToUtcPickerMillis(System.currentTimeMillis()) + 86_399_999L }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = localMillisToUtcPickerMillis(uiState.eventDateEpochMillis),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis <= todayUtcEnd
                }
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedUtc ->
                            onEventDateChange(utcDateMillisToLocalStartOfDay(selectedUtc))
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val screenTitle = when {
        uiState.isEditMode -> "Edit Report"
        uiState.kind == ReportKind.LOST -> "Report Lost Item"
        else -> "Report Found Item"
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                    ) {
                        Text(screenTitle, style = MaterialTheme.typography.titleLarge)
                        ReportKindBadge(kind = uiState.kind)
                    }
                },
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
        if (uiState.isLoadingReport) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        if (uiState.authorizationError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(FindItSpacing.lg),
                contentAlignment = Alignment.Center,
            ) {
                FindItEmptyState(
                    iconRes = R.drawable.ic_shield_check,
                    title = "Cannot edit report",
                    message = uiState.authorizationError,
                    actionLabel = "Go back",
                    onActionClick = onNavigateBack,
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FindItSpacing.lg, vertical = FindItSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FindItSpacing.md),
        ) {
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
                value = uiState.title,
                onValueChange = onTitleChange,
                enabled = !uiState.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Item title *") },
                placeholder = {
                    Text(
                        if (uiState.kind == ReportKind.LOST) {
                            "e.g., Space Gray MacBook Air"
                        } else {
                            "e.g., Black Sony Headphones Case"
                        },
                    )
                },
                singleLine = true,
                isError = uiState.titleError != null,
                supportingText = uiState.titleError?.let { error -> { Text(error) } },
                shape = MaterialTheme.shapes.medium,
            )

            Column(verticalArrangement = Arrangement.spacedBy(FindItSpacing.sm)) {
                Text(
                    text = "Category *",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(FindItSpacing.xs),
                ) {
                    ItemCategory.entries.forEach { category ->
                        FilterChip(
                            selected = uiState.category == category,
                            onClick = { if (!uiState.isSubmitting) onCategoryChange(category) },
                            label = { Text(category.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = uiState.description,
                onValueChange = onDescriptionChange,
                enabled = !uiState.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Description *") },
                placeholder = { Text("Color, brand, contents, or helpful context...") },
                minLines = 3,
                maxLines = 5,
                isError = uiState.descriptionError != null,
                supportingText = uiState.descriptionError?.let { error -> { Text(error) } },
                shape = MaterialTheme.shapes.medium,
            )

            OutlinedTextField(
                value = uiState.location,
                onValueChange = onLocationChange,
                enabled = !uiState.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(
                        if (uiState.kind == ReportKind.LOST) "Last seen location *" else "Found location *",
                    )
                },
                placeholder = { Text("e.g., Central Library, 2nd Floor") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_findit_pin),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                singleLine = true,
                isError = uiState.locationError != null,
                supportingText = uiState.locationError?.let { error -> { Text(error) } },
                shape = MaterialTheme.shapes.medium,
            )

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = formatReportDate(uiState.eventDateEpochMillis),
                    onValueChange = {},
                    readOnly = true,
                    enabled = !uiState.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(if (uiState.kind == ReportKind.LOST) "Date lost *" else "Date found *")
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_calendar),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    isError = uiState.eventDateError != null,
                    supportingText = uiState.eventDateError?.let { error -> { Text(error) } },
                    shape = MaterialTheme.shapes.medium,
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable(enabled = !uiState.isSubmitting) { showDatePicker = true },
                )
            }

            OutlinedTextField(
                value = uiState.identifyingCharacteristics,
                onValueChange = onCharacteristicsChange,
                enabled = !uiState.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Identifying characteristics (optional)") },
                placeholder = { Text("Stickers, engraving, serial suffix, scratches...") },
                minLines = 2,
                maxLines = 3,
                shape = MaterialTheme.shapes.medium,
            )

            if (uiState.kind == ReportKind.LOST) {
                OutlinedTextField(
                    value = uiState.reward,
                    onValueChange = onRewardChange,
                    enabled = !uiState.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Reward (optional)") },
                    placeholder = { Text("e.g., $20 or Coffee thank-you") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                )
            }

            FindItCard {
                Text(
                    text = "Item photo (optional)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(FindItSpacing.xs))
                Text(
                    text = "Photos are copied safely into app storage so they stay available offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(FindItSpacing.md))

                FindItReportImage(
                    imageUri = uiState.imageUri,
                    kind = uiState.kind,
                    contentDescription = "Selected item photo",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp),
                )

                Spacer(modifier = Modifier.height(FindItSpacing.md))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(FindItSpacing.sm),
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        enabled = !uiState.isSubmitting,
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_photo),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(FindItSpacing.xs))
                        Text(if (uiState.imageUri == null) "Choose photo" else "Change photo")
                    }

                    if (uiState.imageUri != null) {
                        OutlinedButton(
                            onClick = onRemoveImage,
                            enabled = !uiState.isSubmitting,
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Text("Remove")
                        }
                    }
                }
            }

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
                    Text(
                        text = if (uiState.isEditMode) "Saving changes..." else "Submitting report...",
                        style = MaterialTheme.typography.labelLarge,
                    )
                } else {
                    Text(
                        text = when {
                            uiState.isEditMode -> "Save Changes"
                            uiState.kind == ReportKind.LOST -> "Submit Lost Report"
                            else -> "Submit Found Report"
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Spacer(modifier = Modifier.height(FindItSpacing.lg))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ReportFormScreenPreview() {
    FindItTheme {
        ReportFormScreen(
            uiState = ReportFormUiState(kind = ReportKind.LOST),
            onTitleChange = {},
            onCategoryChange = {},
            onDescriptionChange = {},
            onLocationChange = {},
            onEventDateChange = {},
            onCharacteristicsChange = {},
            onRewardChange = {},
            onImageSelected = {},
            onRemoveImage = {},
            onSubmit = {},
            onNavigateBack = {},
            onSuccessHandled = {},
        )
    }
}
