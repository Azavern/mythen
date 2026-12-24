package com.mythen.android

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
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
import com.mythen.android.agent.AgentScreenState
import com.mythen.android.agent.AndroidAgentController
import com.mythen.android.platform.DeviceAuthHelper
import com.mythen.android.platform.KeystoreProtectedStorage
import com.mythen.android.ssh.AndroidSshController
import com.mythen.android.ssh.ProfileConnectionState
import com.mythen.android.ssh.SshScreenState
import com.mythen.android.strings.stringsFor
import com.mythen.android.terminal.AndroidTerminalController
import com.mythen.android.ui.AgentLabels
import com.mythen.android.ui.AgentSupervisionScreen
import com.mythen.android.ui.ConsentPreviewSheet
import com.mythen.android.ui.LockScreen
import com.mythen.android.ui.MythenTheme
import com.mythen.android.ui.OnboardingScreen
import com.mythen.android.ui.PracticeScreen
import com.mythen.android.ui.ProviderCliGuideScreen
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
    private lateinit var agentController: AndroidAgentController

    private var uiState by mutableStateOf<UiState?>(null)
    private var sshState by mutableStateOf(SshScreenState())
    private var terminalState by mutableStateOf(TerminalWorkspaceState())
    private var agentState by mutableStateOf(AgentScreenState())
    private var clipboardEmptyNotice by mutableStateOf(false)
    private var deviceSecure by mutableStateOf(false)
    private var showSettings by mutableStateOf(false)
    private var showSsh by mutableStateOf(false)
    private var showTerminal by mutableStateOf(false)
    private var showCliGuides by mutableStateOf(false)
    private var showAgentSupervision by mutableStateOf(false)
    private var returnToOnboarding by mutableStateOf(false)
    private var pendingKeyPickerProfileId: String? = null
    private var pendingKeyPickerRemember: Boolean = true
    private var didEnterBackground = false
    private var consentSequence = 0L

    private class PersistableOpenDocument : ActivityResultContracts.OpenDocument() {
        override fun createIntent(context: Context, input: Array<String>): Intent {
            return super.createIntent(context, input).apply {
                addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
                )
            }
        }
    }

    private val confirmCredentialLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        controller.unlock(result.resultCode == Activity.RESULT_OK)
    }

    private val pickKeyFileLauncher = registerForActivityResult(
        PersistableOpenDocument(),
    ) { uri ->
        val profileId = pendingKeyPickerProfileId
        val rememberLocation = pendingKeyPickerRemember
        pendingKeyPickerProfileId = null
        pendingKeyPickerRemember = true
        if (uri != null && profileId != null) {
            sshController.onKeyFilePicked(profileId, uri, rememberLocation)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mask screenshots and recents preview in release builds per SEC-005.
        // Debuggable builds allow screenshots so the owner and reviewers can inspect the UI.
        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebuggable) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE,
            )
        }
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
            onRequestPickKeyFile = { profileId, rememberLocation ->
                pendingKeyPickerProfileId = profileId
                pendingKeyPickerRemember = rememberLocation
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

        agentController = AndroidAgentController(
            isLocked = {
                val s = uiState ?: controller.state
                s.locked || s.storageUnavailable
            },
            onStateChanged = { nextAgentState ->
                agentState = nextAgentState
            },
        )
        agentState = agentController.state

        setContent {
            val currentState = uiState ?: controller.state
            val useIndonesian = resolveIndonesian(currentState.locale)
            val strings = stringsFor(
                locale = currentState.locale,
                deviceIndonesian = isDeviceIndonesian(),
            )
            val sshLabels = remember(useIndonesian) { SshLabels(useIndonesian) }
            val terminalLabels = remember(useIndonesian) { TerminalLabels(useIndonesian) }
            val agentLabels = remember(useIndonesian) { AgentLabels(useIndonesian) }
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
            val connectedProfiles = sshState.profiles
                .filter { it.state == ProfileConnectionState.CONNECTED }
                .map { it.profile }
            val openNewTerminal: (com.mythen.core.ssh.SshProfile) -> Unit = { profile ->
                clipboardEmptyNotice = false
                val opened = terminalController.openTerminalForProfile(profile)
                if (opened != null) {
                    showTerminal = true
                }
            }
            val removeTerminalSession: (String) -> Unit = { sessionId ->
                val wasViewing = showTerminal && terminalState.selectedSessionId == sessionId
                terminalController.removeSession(sessionId)
                if (wasViewing) {
                    val remaining = terminalController.state.sessions
                    if (remaining.isEmpty()) {
                        showTerminal = false
                    } else {
                        val nextId = terminalController.state.selectedSessionId
                            ?: remaining.first().identity.sessionId
                        terminalController.selectSession(nextId)
                    }
                }
            }
            val activeTerminalSession = terminalState.sessions.firstOrNull {
                it.identity.sessionId == terminalState.selectedSessionId
            }
            val activeAgentRun = agentState.agentWorkspace.runs.firstOrNull {
                it.identity.runId == agentState.agentWorkspace.selectedRunId
            }
            val activeAgentProfile = agentState.profileId?.let { pid ->
                sshState.profiles.firstOrNull { it.profile.id == pid }?.profile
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
                                showCliGuides = false
                                showAgentSupervision = false
                                controller.startPractice(isReplay = true)
                            },
                            onBack = { showSettings = false },
                        )
                    } else if (showAgentSupervision && currentState.route != LaunchRoute.PRACTICE && activeAgentRun != null) {
                        AgentSupervisionScreen(
                            run = activeAgentRun,
                            labels = agentLabels,
                            lastAutonomyFeedback = agentState.lastAutonomyFeedback,
                            lastDecisionResult = agentState.lastDecisionResult,
                            lastInjectionIgnored = agentState.lastInjectionIgnored,
                            onBack = { showAgentSupervision = false },
                            onOpenTerminal = {
                                val targetProfile = activeAgentProfile
                                if (targetProfile != null) {
                                    showAgentSupervision = false
                                    showCliGuides = false
                                    val opened = terminalController.openTerminalForProfile(targetProfile)
                                    if (opened != null) showTerminal = true
                                }
                            },
                            onSelectAutonomy = { level ->
                                agentController.setAutonomyLevel(activeAgentRun.identity.runId, level)
                            },
                            onDecide = { request, decision, consent ->
                                agentController.decide(activeAgentRun.identity.runId, request, decision, consent)
                            },
                            onRefresh = {
                                agentController.refreshRun(activeAgentRun.identity.runId)
                            },
                            onAddSampleRequest = { forbidden, isSetup ->
                                agentController.addSimulatedRequest(activeAgentRun.identity.runId, forbidden, isSetup)
                            },
                            onTestPromptInjection = {
                                agentController.testPromptLineInjection(activeAgentRun.identity.runId)
                            },
                            onSimulateAdapterDisconnect = {
                                agentController.simulateAdapterDisconnect(activeAgentRun.identity.runId)
                            },
                        )
                    } else if (showCliGuides && currentState.route != LaunchRoute.PRACTICE && activeAgentProfile != null) {
                        ProviderCliGuideScreen(
                            profileId = activeAgentProfile.id,
                            hostLabel = activeAgentProfile.label,
                            account = activeAgentProfile.target.account,
                            specs = agentState.specs,
                            routes = agentState.routes,
                            labels = agentLabels,
                            onBack = { showCliGuides = false },
                            onOpenTerminalForTool = { tool ->
                                val label = agentController.state.specs
                                    .firstOrNull { it.tool == tool }?.displayName ?: tool.name
                                showCliGuides = false
                                val opened = terminalController.openTerminalForProfile(activeAgentProfile, taskLabel = label)
                                if (opened != null) showTerminal = true
                            },
                            onMarkLoginDone = { tool -> agentController.markLoginCompleted(tool) },
                            onPrepareLiveTest = { tool -> agentController.prepareLiveTestPreview(tool) },
                            onCancelLiveTest = { tool -> agentController.cancelLiveTest(tool) },
                            onApproveLiveTest = { tool, previewId -> agentController.approveLiveTest(tool, previewId) },
                            onConfirmManualReply = { tool, observed -> agentController.confirmManualReply(tool, observed) },
                            onOpenAgentPreview = { tool ->
                                val run = agentController.startSimulatedRun(tool, structuredControl = true)
                                if (run != null) showAgentSupervision = true
                            },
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
                            connectedProfiles = connectedProfiles,
                            onNewTerminal = openNewTerminal,
                            onClearTerminal = {
                                terminalController.clearTerminal(activeTerminalSession.identity.sessionId)
                            },
                            onDisconnectSession = { sessionId ->
                                terminalController.disconnectSession(sessionId)
                            },
                            onDisconnectAndRemove = {
                                val id = activeTerminalSession.identity.sessionId
                                terminalController.disconnectSession(id)
                                removeTerminalSession(id)
                            },
                            onRemoveSession = removeTerminalSession,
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
                                sessionSwitcher = if (terminalState.sessions.isNotEmpty() || connectedProfiles.isNotEmpty()) {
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
                                            connectedProfiles = connectedProfiles,
                                            collapsible = true,
                                            onNewTerminal = openNewTerminal,
                                            onDisconnectSession = { sessionId ->
                                                terminalController.disconnectSession(sessionId)
                                            },
                                            onRemoveSession = removeTerminalSession,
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
                                onOpenTerminal = openNewTerminal,
                                onOpenAiTools = { profile ->
                                    agentController.selectProfile(profile)
                                    showCliGuides = true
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
