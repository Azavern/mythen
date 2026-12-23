package com.mythen.android

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.mythen.android.platform.DeviceAuthHelper
import com.mythen.android.platform.KeystoreProtectedStorage
import com.mythen.android.strings.stringsFor
import com.mythen.android.ui.ConsentPreviewSheet
import com.mythen.android.ui.LiveSetupScreen
import com.mythen.android.ui.LockScreen
import com.mythen.android.ui.MythenTheme
import com.mythen.android.ui.OnboardingScreen
import com.mythen.android.ui.PracticeScreen
import com.mythen.android.ui.SettingsHelpScreen
import com.mythen.android.ui.WorkspaceScreen
import com.mythen.core.ConsentOutcome
import com.mythen.core.ConsentRequest
import com.mythen.core.LaunchRoute
import com.mythen.core.MythenController
import com.mythen.core.RecoveryAction
import com.mythen.core.SampleOnlyTransport
import com.mythen.core.UiState
import com.mythen.core.VersionedAppStore
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var storage: KeystoreProtectedStorage
    private lateinit var store: VersionedAppStore
    private lateinit var transport: SampleOnlyTransport
    private lateinit var controller: MythenController

    private var uiState by mutableStateOf<UiState?>(null)
    private var deviceSecure by mutableStateOf(false)
    private var showSettings by mutableStateOf(false)
    private var returnFromLiveSetup by mutableStateOf(false)
    private var dismissLastOutcomeRequestId by mutableStateOf<String?>(null)
    private var didEnterBackground = false
    private var consentSequence = 0L

    private val confirmCredentialLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        controller.unlock(result.resultCode == Activity.RESULT_OK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mask screenshots and recents preview per SEC-005.
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )
        enableEdgeToEdge()

        storage = KeystoreProtectedStorage(applicationContext)
        store = VersionedAppStore(storage)
        transport = SampleOnlyTransport()
        controller = MythenController(store = store, transport = transport)
        controller.onStateChanged = { nextState ->
            uiState = nextState
        }

        deviceSecure = DeviceAuthHelper.isDeviceSecure(this)
        controller.startFreshOrReopen()
        if (uiState == null) {
            uiState = controller.state
        }

        setContent {
            val currentState = uiState ?: controller.state
            val strings = stringsFor(
                locale = currentState.locale,
                deviceIndonesian = isDeviceIndonesian(),
            )
            val displayState = if (
                dismissLastOutcomeRequestId != null &&
                currentState.lastConsentResult?.requestId == dismissLastOutcomeRequestId
            ) {
                currentState.copy(lastConsentResult = null)
            } else {
                currentState
            }

            MythenTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (currentState.locked || currentState.storageUnavailable) {
                        LockScreen(
                            state = displayState,
                            strings = strings,
                            deviceSecure = deviceSecure,
                            onUnlockClick = { requestUnlock(strings.lockTitle, strings.lockSubtitle) },
                        )
                    } else if (showSettings && currentState.route != LaunchRoute.PRACTICE) {
                        SettingsHelpScreen(
                            state = displayState,
                            strings = strings,
                            onSelectLocale = { locale -> controller.setLocale(locale) },
                            onSetLockEnabled = { enabled ->
                                controller.setLockConfig(enabled, currentState.lockTimeout)
                            },
                            onSelectLockTimeout = { timeout ->
                                controller.setLockConfig(currentState.lockEnabled, timeout)
                            },
                            onReplayTutorial = {
                                showSettings = false
                                returnFromLiveSetup = false
                                controller.startPractice(isReplay = true)
                            },
                            onBack = { showSettings = false },
                        )
                    } else {
                        val effectiveRoute = if (
                            currentState.route == LaunchRoute.LIVE_SETUP && returnFromLiveSetup
                        ) {
                            if (currentState.tutorialDismissed) {
                                LaunchRoute.WORKSPACE
                            } else {
                                LaunchRoute.ONBOARDING
                            }
                        } else {
                            currentState.route
                        }

                        when (effectiveRoute) {
                            LaunchRoute.ONBOARDING -> OnboardingScreen(
                                state = displayState,
                                strings = strings,
                                onStartSetup = {
                                    returnFromLiveSetup = false
                                    controller.startLiveSetup()
                                },
                                onTrySimulation = {
                                    returnFromLiveSetup = false
                                    controller.startPractice(isReplay = false)
                                },
                                onSkip = {
                                    returnFromLiveSetup = false
                                    controller.selectSkipOnboarding()
                                },
                                onSelectLocale = { locale -> controller.setLocale(locale) },
                            )

                            LaunchRoute.PRACTICE -> PracticeScreen(
                                state = displayState,
                                strings = strings,
                                transcript = currentState.practiceTranscript,
                                totalSteps = PRACTICE_TOTAL_STEPS,
                                onNextStep = {
                                    controller.advancePracticeStep(
                                        samplePrompt = "sample-step-${currentState.practiceStep + 1}",
                                    )
                                },
                                onFinishPractice = {
                                    if (!currentState.practiceCompleted) {
                                        controller.advancePracticeStep(
                                            samplePrompt = "sample-step-${currentState.practiceStep + 1}",
                                        )
                                    }
                                    controller.exitPractice()
                                },
                                onExitPractice = { controller.exitPractice() },
                            )

                            LaunchRoute.WORKSPACE -> WorkspaceScreen(
                                state = displayState,
                                strings = strings,
                                onDraftChanged = { text -> controller.updateLiveDraft(text) },
                                onAddServer = {
                                    returnFromLiveSetup = false
                                    controller.startLiveSetup()
                                },
                                onOpenSettings = { showSettings = true },
                                onOpenConsentPreview = {
                                    openSampleConsentPreview(strings.possibleCharge)
                                },
                            )

                            LaunchRoute.LIVE_SETUP -> LiveSetupScreen(
                                state = displayState,
                                strings = strings,
                                onPreviewSampleStep = {
                                    openSampleConsentPreview(strings.possibleCharge)
                                },
                                onSimulateDisconnect = {
                                    controller.simulateDisconnectAndReconnect(SIMULATED_DISCONNECT_MS)
                                    dismissLastOutcomeRequestId = null
                                },
                                onRecoveryAction = { action ->
                                    handleRecoveryAction(
                                        action = action,
                                        lastRequestId = currentState.lastConsentResult?.requestId,
                                        costNotice = strings.possibleCharge,
                                    )
                                },
                                onBack = { returnFromLiveSetup = true },
                            )
                        }

                        val activeConsent = currentState.activeConsent
                        if (activeConsent != null) {
                            ConsentPreviewSheet(
                                request = activeConsent,
                                strings = strings,
                                onApprove = {
                                    dismissLastOutcomeRequestId = null
                                    controller.approveActiveConsent(
                                        currentHost = activeConsent.host,
                                        currentAccount = activeConsent.account,
                                        currentArgs = activeConsent.maskedArguments,
                                        simulateOutcome = ConsentOutcome.APPROVED,
                                    )
                                },
                                onDecline = {
                                    dismissLastOutcomeRequestId = null
                                    controller.declineActiveConsent(isCancel = false)
                                },
                                onCancel = {
                                    dismissLastOutcomeRequestId = null
                                    controller.declineActiveConsent(isCancel = true)
                                },
                                onSimulateUnknown = {
                                    dismissLastOutcomeRequestId = null
                                    controller.approveActiveConsent(
                                        currentHost = activeConsent.host,
                                        currentAccount = activeConsent.account,
                                        currentArgs = activeConsent.maskedArguments,
                                        simulateOutcome = ConsentOutcome.UNKNOWN,
                                    )
                                },
                                onSimulateChangedArgs = {
                                    dismissLastOutcomeRequestId = null
                                    controller.approveActiveConsent(
                                        currentHost = activeConsent.host,
                                        currentAccount = activeConsent.account,
                                        currentArgs = "${activeConsent.maskedArguments} --changed",
                                        simulateOutcome = ConsentOutcome.APPROVED,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        deviceSecure = DeviceAuthHelper.isDeviceSecure(this)
        if (didEnterBackground) {
            didEnterBackground = false
            controller.onForegrounded()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            didEnterBackground = true
            controller.onBackgrounded()
        }
    }

    private fun openSampleConsentPreview(costNotice: String) {
        val now = System.currentTimeMillis()
        consentSequence += 1L
        dismissLastOutcomeRequestId = null
        controller.openConsentPreview(
            ConsentRequest(
                requestId = "sample-req-$consentSequence",
                host = "example-vps.invalid",
                account = "deploy-user",
                destination = "/opt/mythen-sample",
                operation = "inspect-runtime",
                expectedEffect = "Read runtime version in offline simulation only.",
                privilege = "non-root (read-only)",
                costNotice = costNotice,
                maskedArguments = "runtime --version --token=***",
                recoveryHint = "No remote change is applied. Request a fresh preview after any disconnect.",
                createdAtMs = now,
                expiresAtMs = now + CONSENT_PREVIEW_TTL_MS,
            ),
        )
    }

    private fun handleRecoveryAction(
        action: RecoveryAction,
        lastRequestId: String?,
        costNotice: String,
    ) {
        when (action) {
            RecoveryAction.RETRY_FRESH_PREVIEW -> openSampleConsentPreview(costNotice)
            RecoveryAction.INSPECT_TARGET,
            RecoveryAction.RECONNECT_AND_CHECK -> {
                controller.simulateDisconnectAndReconnect(0L)
                dismissLastOutcomeRequestId = null
            }
            RecoveryAction.DISMISS -> {
                dismissLastOutcomeRequestId = lastRequestId
            }
        }
    }

    private fun requestUnlock(title: String, description: String) {
        val currentState = uiState ?: controller.state
        if (currentState.storageUnavailable) {
            return
        }
        val secureNow = DeviceAuthHelper.isDeviceSecure(this)
        deviceSecure = secureNow
        if (!secureNow) {
            // Test devices without OS screen lock use explicit local confirmation only.
            controller.unlock(true)
            return
        }
        val intent = DeviceAuthHelper.createConfirmCredentialIntent(this, title, description)
        if (intent != null) {
            confirmCredentialLauncher.launch(intent)
        } else {
            controller.unlock(false)
        }
    }

    private fun isDeviceIndonesian(): Boolean {
        val language = Locale.getDefault().language.lowercase(Locale.ROOT)
        return language == "id" || language == "in"
    }

    private companion object {
        const val PRACTICE_TOTAL_STEPS = 3
        const val CONSENT_PREVIEW_TTL_MS = 5 * 60_000L
        const val SIMULATED_DISCONNECT_MS = 10_000L
    }
}
