package com.findit.app.presentation.profile

import com.findit.app.domain.model.DemoPersona
import com.findit.app.domain.model.ThemeMode

data class ProfileUiState(
    val activePersona: DemoPersona = DemoPersona.GUEST_OWNER,
    val openCount: Int = 0,
    val resolvedCount: Int = 0,
    val totalCount: Int = 0,
    val submittedRequestsCount: Int = 0,
    val incomingPendingCount: Int = 0,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val pushAlertsEnabled: Boolean = true,
)
