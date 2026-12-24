package com.mythen.core

import kotlinx.serialization.Serializable

const val CURRENT_SCHEMA_VERSION = 1

enum class AppLocale {
    SYSTEM,
    EN,
    ID,
}

enum class LockTimeout(val seconds: Long?) {
    IMMEDIATE(0L),
    ONE_MINUTE(60L),
    FIVE_MINUTES(300L),
    OFF(null),
}

enum class LaunchRoute {
    ONBOARDING,
    WORKSPACE,
    PRACTICE,
    LIVE_SETUP,
}

enum class SessionLayout {
    GROUPED_PANEL,
    QUICK_TABS,
    PERSISTENT_LIST,
}

enum class ConsentOutcome {
    PENDING,
    APPROVED,
    CANCELLED,
    REFUSED,
    EXPIRED,
    FAILED,
    UNKNOWN,
}

enum class RecoveryAction {
    DISMISS,
    RETRY_FRESH_PREVIEW,
    INSPECT_TARGET,
    RECONNECT_AND_CHECK,
}

@Serializable
data class RedactedEvent(
    val event: String,
    val atEpochMs: Long,
    val correlation: String,
    val principal: String,
    val scope: String,
    val policyRevision: Int,
    val reason: String,
    val effectCount: Int?,
)

data class SessionSnapshot(
    val sessionId: String,
    val hostLabel: String,
    val draftText: String,
    val completedSetupSteps: Set<String>,
)

data class ConsentRequest(
    val requestId: String,
    val host: String,
    val account: String,
    val destination: String,
    val operation: String,
    val expectedEffect: String,
    val privilege: String,
    val costNotice: String,
    val maskedArguments: String,
    val recoveryHint: String,
    val createdAtMs: Long,
    val expiresAtMs: Long,
)

data class ConsentResult(
    val requestId: String,
    val outcome: ConsentOutcome,
    val effectCount: Int?,
    val recoveryAction: RecoveryAction,
    val messageKey: String,
)

@Serializable
data class PersistedAppState(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val tutorialCompletedOrDismissed: Boolean = false,
    val locale: String = "SYSTEM",
    val lockEnabled: Boolean = true,
    val lockTimeout: String = "ONE_MINUTE",
    val completedSetupSteps: List<String> = emptyList(),
    val sessionLayout: String = "GROUPED_PANEL",
)
