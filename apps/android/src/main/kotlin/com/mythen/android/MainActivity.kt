package com.mythen.android

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.res.Configuration
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.mythen.android.platform.DeviceAuthHelper
import com.mythen.android.platform.KeystoreProtectedStorage
import com.mythen.android.ssh.AndroidSshController
import com.mythen.android.ssh.SshScreenState
import com.mythen.android.strings.stringsFor
import com.mythen.android.terminal.AndroidTerminalController
import com.mythen.android.ui.ConsentPreviewSheet
import com.mythen.android.ui.LockScreen
import com.mythen.android.ui.MythenTheme
import com.mythen.android.ui.OnboardingScreen
import com.mythen.android.ui.PracticeScreen
import com.mythen.android.ui.SessionSwitcherSection
import com.mythen.android.ui.SettingsHelpScreen
import com.mythen.android.ui.SshLabels
import com.mythen.android.ui.SshScreens
import com.mythen.android.ui.TerminalLabels
import com.mythen.android.ui.TerminalScreen
import com.mythen.android.ui.WorkspaceScreen
import com.mythen.android.ui.WorkspaceServerItem
import com.mythen.android.ui.destination
import com.mythen.android.ui.profileStatusMeta
import com.mythen.core.AppLocale
import com.mythen.core.ConsentOutcome
import com.mythen.core.ConsentRequest
import com.mythen.core.LaunchRoute
import com.mythen.core.MythenController
import com.mythen.core.SampleOnlyTransport
import com.mythen.core.SessionLayout
import com.mythen.core.UiState
import com.mythen.core.VersionedAppStore
import com.mythen.core.terminal.TerminalWorkspaceState
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var storage: KeystoreProtectedStorage
    private lateinit var store: VersionedAppStore
    private lateinit var transport: SampleOnlyTransport
    private lateinit var controller: MythenController
    private lateinit var sshController: AndroidSshController
    private lateinit var terminalController: AndroidTerminalController

    private var uiState by mutableStateOf<UiState?>(null)
    private var sshState by mutableStateOf(SshScreenState())
    private var terminalState by mutableStateOf(TerminalWorkspaceState())
    private var clipboardEmptyNotice by mutableStateOf(false)
    private var deviceSecure by mutableStateOf(false)
    private var showSettings by mutableStateOf(false)
    private var showSsh by mutableStateOf(false)
    private var showTerminal by mutableStateOf(false)
    private var returnToOnboarding by mutableStateOf(false)
    private var pendingKeyPickerProfileId: String? = null
    private var didEnterBackground = false
    private var consentSequence = 0L

    private val confirmCredentialLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        controller.unlock(result.resultCode == Activity.RESULT_OK)
    }

    private val pickKeyFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val profileId = pendingKeyPickerProfileId
        pendingKeyPickerProfileId = null
        if (uri != null && profileId != null) {
            sshController.onKeyFilePicked(profileId, uri)
        }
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

        sshController = AndroidSshController(
            context = applicationContext,
            isLocked = {
                val s = uiState ?: controller.state
                s.locked || s.storageUnavailable
            },
            onCopyPublicKey = { publicKeyLine ->
                val clipboard = getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText("SSH public key", publicKeyLine))
            },
            onRequestPickKeyFile = { profileId ->
                pendingKeyPickerProfileId = profileId
                pickKeyFileLauncher.launch(arrayOf("*/*"))
            },
            onStateChanged = { nextSshState ->
                sshState = nextSshState
            },
        )

        terminalController = AndroidTerminalController(
            context = applicationContext,
            connectionProvider = { profileId -> sshController.activeConnection(profileId) },
            isLocked = {
                val s = uiState ?: controller.state
                s.locked || s.storageUnavailable
            },
            onStateChanged = { nextTerminalState ->
                terminalState = nextTerminalState
            },
            onClipboardEmpty = {
                clipboardEmptyNotice = true
            },
            initialLayout = controller.state.sessionLayout,
        )
        terminalState = terminalController.state
        sshController.onProfileDisconnected = { profileId ->
            terminalController.onProfileDisconnected(profileId)
        }

        setContent {
            val currentState = uiState ?: controller.state
            val useIndonesian = resolveIndonesian(currentState.locale)
            val strings = stringsFor(
                locale = currentState.locale,
                deviceIndonesian = isDeviceIndonesian(),
            )
            val sshLabels = remember(useIndonesian) { SshLabels(useIndonesian) }
            val terminalLabels = remember(useIndonesian) { TerminalLabels(useIndonesian) }
            val configuration = LocalConfiguration.current
            LaunchedEffect(configuration.orientation) {
                val mode = if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                    "landscape"
                } else {
                    "portrait"
                }
                terminalController.rotate(mode)
            }
            val selectLayout: (SessionLayout) -> Unit = { layout ->
                controller.setSessionLayout(layout)
                terminalController.setLayout(layout)
            }
            val activeTerminalSession = terminalState.sessions.firstOrNull {
                it.identity.sessionId == terminalState.selectedSessionId
            }

            MythenTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (currentState.locked || currentState.storageUnavailable) {
                        LockScreen(
                            state = currentState,
                            strings = strings,
                            deviceSecure = deviceSecure,
                            onUnlockClick = { requestUnlock(strings.lockTitle, strings.lockSubtitle) },
                        )
                    } else if (showSettings && currentState.route != LaunchRoute.PRACTICE) {
                        SettingsHelpScreen(
                            state = currentState,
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
                                showSsh = false
                                showTerminal = false
                                controller.startPractice(isReplay = true)
                            },
                            onBack = { showSettings = false },
                        )
                    } else if (showTerminal && currentState.route != LaunchRoute.PRACTICE && activeTerminalSession != null) {
                        TerminalScreen(
                            workspaceState = terminalState,
                            session = activeTerminalSession,
                            labels = terminalLabels,
                            clipboardEmptyNotice = clipboardEmptyNotice,
                            onBack = { showTerminal = false },
                            onSelectLayout = selectLayout,
                            onSelectSession = { sessionId ->
                                clipboardEmptyNotice = false
                                terminalController.selectSession(sessionId)
                            },
                            onDraftChanged = { draft ->
                                clipboardEmptyNotice = false
                                terminalController.updateDraft(activeTerminalSession.identity.sessionId, draft)
                            },
                            onSendDraft = {
                                clipboardEmptyNotice = false
                                terminalController.sendDraft(activeTerminalSession.identity.sessionId)
                            },
                            onSendSpecialKey = { key ->
                                clipboardEmptyNotice = false
                                terminalController.sendSpecialKey(activeTerminalSession.identity.sessionId, key)
                            },
                            onSendCtrlChar = { ch ->
                                clipboardEmptyNotice = false
                                terminalController.sendCtrlChar(activeTerminalSession.identity.sessionId, ch)
                            },
                            onRequestPaste = {
                                clipboardEmptyNotice = false
                                terminalController.requestPasteFromClipboard(activeTerminalSession.identity.sessionId)
                            },
                            onConfirmPaste = {
                                clipboardEmptyNotice = false
                                terminalController.confirmPaste(activeTerminalSession.identity.sessionId)
                            },
                            onCancelPaste = {
                                clipboardEmptyNotice = false
                                terminalController.cancelPaste()
                            },
                            onDisconnect = {
                                terminalController.disconnectSession(activeTerminalSession.identity.sessionId)
                            },
                            onDismissAlert = {
                                terminalController.dismissAlert(activeTerminalSession.identity.sessionId)
                            },
                            onResize = { cols, rows ->
                                terminalController.resizeSession(activeTerminalSession.identity.sessionId, cols, rows)
                            },
                        )
                    } else {
                        val effectiveRoute = when {
                            showSsh && currentState.route != LaunchRoute.PRACTICE -> LaunchRoute.LIVE_SETUP
                            currentState.route == LaunchRoute.LIVE_SETUP && returnToOnboarding -> LaunchRoute.ONBOARDING
                            currentState.route == LaunchRoute.LIVE_SETUP && !showSsh -> LaunchRoute.WORKSPACE
                            else -> currentState.route
                        }

                        when (effectiveRoute) {
                            LaunchRoute.ONBOARDING -> OnboardingScreen(
                                state = currentState,
                                strings = strings,
                                onStartSetup = {
                                    returnToOnboarding = false
                                    showSsh = true
                                    controller.startLiveSetup()
                                },
                                onTrySimulation = {
                                    returnToOnboarding = false
                                    showSsh = false
                                    controller.startPractice(isReplay = false)
                                },
                                onSkip = {
                                    returnToOnboarding = false
                                    showSsh = false
                                    controller.selectSkipOnboarding()
                                },
                                onSelectLocale = { locale -> controller.setLocale(locale) },
                            )

                            LaunchRoute.PRACTICE -> PracticeScreen(
                                state = currentState,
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
                                state = currentState,
                                strings = strings,
                                servers = sshState.profiles.map { view ->
                                    val status = profileStatusMeta(view, sshLabels)
                                    WorkspaceServerItem(
                                        id = view.profile.id,
                                        label = view.profile.label,
                                        destination = view.profile.target.destination(),
                                        statusText = status.text,
                                        statusIcon = status.icon,
                                        statusTone = status.tone,
                                    )
                                },
                                onDraftChanged = { text -> controller.updateLiveDraft(text) },
                                onAddServer = {
                                    returnToOnboarding = false
                                    showSsh = true
                                    sshController.openAddForm()
                                    controller.startLiveSetup()
                                },
                                onSelectServer = { id ->
                                    returnToOnboarding = false
                                    showSsh = true
                                    sshController.selectProfile(id)
                                    controller.startLiveSetup()
                                },
                                onOpenSettings = { showSettings = true },
                                onOpenConsentPreview = {
                                    openSampleConsentPreview(strings.possibleCharge)
                                },
                                onTrySimulation = {
                                    showSsh = false
                                    showTerminal = false
                                    controller.startPractice(isReplay = true)
                                },
                                sessionSwitcher = if (terminalState.sessions.isNotEmpty()) {
                                    {
                                        SessionSwitcherSection(
                                            workspaceState = terminalState,
                                            labels = terminalLabels,
                                            onSelectLayout = selectLayout,
                                            onSelectSession = { sessionId ->
                                                clipboardEmptyNotice = false
                                                terminalController.selectSession(sessionId)
                                                showTerminal = true
                                            },
                                        )
                                    }
                                } else {
                                    null
                                },
                            )

                            LaunchRoute.LIVE_SETUP -> SshScreens(
                                state = sshState,
                                isIndonesian = useIndonesian,
                                actions = sshController,
                                onOpenTerminal = { profile ->
                                    clipboardEmptyNotice = false
                                    val opened = terminalController.openTerminalForProfile(profile)
                                    if (opened != null) {
                                        showTerminal = true
                                    }
                                },
                                onBack = {
                                    showSsh = false
                                    returnToOnboarding = !currentState.tutorialDismissed && sshState.profiles.isEmpty()
                                },
                            )
                        }

                        val activeConsent = currentState.activeConsent
                        if (activeConsent != null) {
                            ConsentPreviewSheet(
                                request = activeConsent,
                                strings = strings,
                                onApprove = {
                                    controller.approveActiveConsent(
                                        currentHost = activeConsent.host,
                                        currentAccount = activeConsent.account,
                                        currentArgs = activeConsent.maskedArguments,
                                        simulateOutcome = ConsentOutcome.APPROVED,
                                    )
                                },
                                onDecline = {
                                    controller.declineActiveConsent(isCancel = false)
                                },
                                onCancel = {
                                    controller.declineActiveConsent(isCancel = true)
                                },
                                onSimulateUnknown = {
                                    controller.approveActiveConsent(
                                        currentHost = activeConsent.host,
                                        currentAccount = activeConsent.account,
                                        currentArgs = activeConsent.maskedArguments,
                                        simulateOutcome = ConsentOutcome.UNKNOWN,
                                    )
                                },
                                onSimulateChangedArgs = {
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
            sshController.onLockOrBackground()
            controller.onBackgrounded()
        }
    }

    override fun onDestroy() {
        if (::terminalController.isInitialized) {
            terminalController.closeAll()
        }
        if (::sshController.isInitialized) {
            sshController.onDestroy()
        }
        super.onDestroy()
    }

    private fun openSampleConsentPreview(costNotice: String) {
        val now = System.currentTimeMillis()
        consentSequence += 1L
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

    private fun resolveIndonesian(locale: AppLocale): Boolean = when (locale) {
        AppLocale.EN -> false
        AppLocale.ID -> true
        AppLocale.SYSTEM -> isDeviceIndonesian()
    }

    private fun isDeviceIndonesian(): Boolean {
        val language = Locale.getDefault().language.lowercase(Locale.ROOT)
        return language == "id" || language == "in"
    }

    private companion object {
        const val PRACTICE_TOTAL_STEPS = 3
        const val CONSENT_PREVIEW_TTL_MS = 5 * 60_000L
    }
}
