package com.mythen.android

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.mythen.android.agent.AgentScreenState
import com.mythen.android.agent.AndroidAgentController
import com.mythen.android.alerts.ActivityScreen
import com.mythen.android.alerts.AlertUiState
import com.mythen.android.alerts.AndroidAlertController
import com.mythen.android.alerts.NotificationsTelegramScreen
import com.mythen.android.chat.AndroidChatController
import com.mythen.android.chat.ChatProvidersScreen
import com.mythen.android.chat.ChatScreen
import com.mythen.android.chat.ChatUiState
import com.mythen.android.platform.DeviceAuthHelper
import com.mythen.android.platform.KeystoreProtectedStorage
import com.mythen.android.recovery.AndroidRecoveryController
import com.mythen.android.recovery.BackupRestoreScreen
import com.mythen.android.recovery.RecoveryUiState
import com.mythen.android.recovery.RetentionCleanupSection
import com.mythen.android.ssh.AndroidSshController
import com.mythen.android.ssh.ProfileConnectionState
import com.mythen.android.ssh.SshScreenState
import com.mythen.android.strings.stringsFor
import com.mythen.android.terminal.AndroidTerminalController
import com.mythen.android.ui.AgentLabels
import com.mythen.android.ui.AgentSupervisionScreen
import com.mythen.android.ui.ConsentPreviewSheet
import com.mythen.android.ui.HostContextPickerScreen
import com.mythen.android.ui.HostRequiredEmptyScreen
import com.mythen.android.ui.LockScreen
import com.mythen.android.ui.MainNavTab
import com.mythen.android.ui.MythenBottomNavigationBar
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
import com.mythen.core.LaunchRoute
import com.mythen.core.MythenController
import com.mythen.core.ProtectedStorage
import com.mythen.core.SampleOnlyTransport
import com.mythen.core.SessionLayout
import com.mythen.core.StorageReadResult
import com.mythen.core.UiState
import com.mythen.core.VersionedAppStore
import com.mythen.core.alerts.ActivityEvent
import com.mythen.core.alerts.AlertLocale
import com.mythen.core.alerts.AlertStatus
import com.mythen.core.alerts.TelegramSenderTransport
import com.mythen.core.alerts.TransportResult
import com.mythen.core.chat.ChatConversation
import com.mythen.core.chat.ChatMessage
import com.mythen.core.chat.ChatRole
import com.mythen.core.chat.ChatScope
import com.mythen.core.chat.ChatStoreKind
import com.mythen.core.chat.DeviceEncryptedChatStore
import com.mythen.core.chat.RemoteCommandExecutor
import com.mythen.core.chat.RemoteExecOutput
import com.mythen.core.chat.SaveState
import com.mythen.core.chat.StoreResult
import com.mythen.core.chat.VpsAccessState
import com.mythen.core.chat.VpsSqliteChatStore
import com.mythen.core.continuity.ProcessLifetimeMode
import com.mythen.core.recovery.BackupDeviceStore
import com.mythen.core.recovery.ChatHistoryMode
import com.mythen.core.recovery.CleanupDeleteExecutor
import com.mythen.core.recovery.DeletionOutcome
import com.mythen.core.recovery.ExportChatCandidate
import com.mythen.core.recovery.PortableChatMessage
import com.mythen.core.recovery.PortableChatThread
import com.mythen.core.recovery.PortableSettings
import com.mythen.core.recovery.RestoreCommitResult
import com.mythen.core.recovery.RetentionCandidate
import com.mythen.core.ssh.SshProfile
import com.mythen.core.terminal.TerminalWorkspaceState
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.security.KeyStoreException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/**
 * Dedicated Android Keystore-backed AES-256-GCM storage for device-only Chat history (SEC-005, SEC-016).
 * Isolated from app preferences, SSH profile pins, and session continuity locators.
 * Never falls back to plaintext storage.
 */
private class KeystoreDeviceChatStorage(
    private val context: Context,
) : ProtectedStorage {

    private val lock = Any()

    override fun read(): StorageReadResult = readEncryptedFile(PRIMARY_FILE_NAME)

    override fun writeAtomic(bytes: ByteArray): Boolean =
        writeEncryptedFileAtomic(PRIMARY_FILE_NAME, PRIMARY_TEMP_FILE_NAME, bytes)

    override fun readBackup(): StorageReadResult = readEncryptedFile(BACKUP_FILE_NAME)

    override fun writeBackup(bytes: ByteArray): Boolean =
        writeEncryptedFileAtomic(BACKUP_FILE_NAME, BACKUP_TEMP_FILE_NAME, bytes)

    private fun readEncryptedFile(fileName: String): StorageReadResult = synchronized(lock) {
        val target = File(context.filesDir, fileName)
        if (!target.exists()) {
            return StorageReadResult.Missing
        }
        return try {
            if (!target.isFile) {
                return StorageReadResult.Unavailable("InvalidStorageEntry")
            }
            val blob = target.readBytes()
            val plaintext = decrypt(blob)
            StorageReadResult.Ok(plaintext)
        } catch (_: FileNotFoundException) {
            StorageReadResult.Missing
        } catch (e: Exception) {
            StorageReadResult.Unavailable(e.javaClass.simpleName.ifBlank { "StorageError" })
        }
    }

    private fun writeEncryptedFileAtomic(
        targetFileName: String,
        tempFileName: String,
        plaintext: ByteArray,
    ): Boolean = synchronized(lock) {
        val dir = context.filesDir
        val target = File(dir, targetFileName)
        val temp = File(dir, tempFileName)
        return try {
            if (!dir.exists() && !dir.mkdirs()) {
                return false
            }
            val blob = encrypt(plaintext)
            FileOutputStream(temp, false).use { out ->
                out.write(blob)
                out.flush()
                runCatching { out.fd.sync() }
            }
            moveAtomically(temp, target)
            true
        } catch (_: Exception) {
            runCatching { if (temp.exists()) temp.delete() }
            false
        }
    }

    private fun encrypt(plaintext: ByteArray): ByteArray {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        require(iv != null && iv.size == GCM_IV_LENGTH_BYTES) { "Invalid IV length" }
        val ciphertext = cipher.doFinal(plaintext)
        val blob = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, blob, 0, iv.size)
        System.arraycopy(ciphertext, 0, blob, iv.size, ciphertext.size)
        return blob
    }

    private fun decrypt(blob: ByteArray): ByteArray {
        val minSize = GCM_IV_LENGTH_BYTES + GCM_TAG_LENGTH_BYTES
        require(blob.size >= minSize) { "Truncated encrypted blob" }
        val key = getExistingKey() ?: throw KeyStoreException("Missing keystore key")
        val iv = blob.copyOfRange(0, GCM_IV_LENGTH_BYTES)
        val ciphertext = blob.copyOfRange(GCM_IV_LENGTH_BYTES, blob.size)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun getExistingKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            return null
        }
        val key = keyStore.getKey(KEY_ALIAS, null) ?: throw KeyStoreException("Null keystore entry")
        return key as? SecretKey ?: throw KeyStoreException("Unexpected key type")
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            .apply { init(spec) }
            .generateKey()
    }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "mythen.chat.device.v1"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val GCM_TAG_LENGTH_BYTES = GCM_TAG_LENGTH_BITS / 8
        private const val KEY_SIZE_BITS = 256
        private const val PRIMARY_FILE_NAME = "mythen_device_chats_v1.enc"
        private const val PRIMARY_TEMP_FILE_NAME = "mythen_device_chats_v1.tmp"
        private const val BACKUP_FILE_NAME = "mythen_device_chats_v1.bak"
        private const val BACKUP_TEMP_FILE_NAME = "mythen_device_chats_v1.bak.tmp"
    }
}

class MainActivity : ComponentActivity() {

    private lateinit var storage: KeystoreProtectedStorage
    private lateinit var chatStorage: KeystoreDeviceChatStorage
    private lateinit var deviceChatStore: DeviceEncryptedChatStore
    private lateinit var store: VersionedAppStore
    private lateinit var transport: SampleOnlyTransport
    private lateinit var controller: MythenController
    private lateinit var sshController: AndroidSshController
    private lateinit var terminalController: AndroidTerminalController
    private lateinit var agentController: AndroidAgentController
    private lateinit var chatController: AndroidChatController
    private lateinit var recoveryController: AndroidRecoveryController
    private lateinit var alertController: AndroidAlertController

    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "mythen-main-io").apply { isDaemon = true }
    }
    private val activitySeq = AtomicLong(1L)
    private val observedConnectionStates = ConcurrentHashMap<String, ProfileConnectionState>()
    private val observedAgentRequestKeys = ConcurrentHashMap.newKeySet<String>()
    private val observedFallbackRuns = ConcurrentHashMap.newKeySet<String>()
    private val observedUnresolvedSaveKeys = ConcurrentHashMap.newKeySet<String>()
    private val candidateScopesByKey = ConcurrentHashMap<String, ChatScope>()
    private val cachedVpsCandidatesByStore = ConcurrentHashMap<String, List<RetentionCandidate>>()

    private var uiState by mutableStateOf<UiState?>(null)
    private var sshState by mutableStateOf(SshScreenState())
    private var terminalState by mutableStateOf(TerminalWorkspaceState())
    private var agentState by mutableStateOf(AgentScreenState())
    private var chatState by mutableStateOf(ChatUiState())
    private var recoveryState by mutableStateOf(RecoveryUiState())
    private var alertState by mutableStateOf(AlertUiState())

    private var selectedTab by mutableStateOf(MainNavTab.SESSIONS)
    private var activeHostProfileId by mutableStateOf<String?>(null)
    private var showHostPickerForTab by mutableStateOf<MainNavTab?>(null)
    private var showSsh by mutableStateOf(false)
    private var showTerminal by mutableStateOf(false)
    private var showAgentSupervision by mutableStateOf(false)
    private var showChatProviders by mutableStateOf(false)
    private var showBackupRestore by mutableStateOf(false)
    private var showNotificationsScreen by mutableStateOf(false)
    private var returnToOnboarding by mutableStateOf(false)
    private var clipboardEmptyNotice by mutableStateOf(false)
    private var deviceSecure by mutableStateOf(false)

    private var pendingKeyPickerProfileId: String? = null
    private var pendingKeyPickerRemember: Boolean = true
    private var pendingExportPassphrase: CharArray? = null
    private var pendingImportPassphrase: CharArray? = null
    private var pendingTelegramScriptText: String? = null
    private var didEnterBackground = false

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

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val pass = pendingExportPassphrase
        pendingExportPassphrase = null
        if (uri != null && pass != null) {
            syncRecoveryContext()
            recoveryController.exportBackupToUri(contentResolver, uri, pass)
        } else {
            pass?.fill('\u0000')
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val pass = pendingImportPassphrase
        pendingImportPassphrase = null
        if (uri != null && pass != null) {
            syncRecoveryContext()
            recoveryController.previewRestoreFromUri(contentResolver, uri, pass)
        } else {
            pass?.fill('\u0000')
        }
    }

    private val exportTelegramScriptLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/x-python"),
    ) { uri ->
        val script = pendingTelegramScriptText
        pendingTelegramScriptText = null
        if (uri != null && script != null) {
            ioExecutor.execute {
                runCatching {
                    contentResolver.openOutputStream(uri, "w")?.use { out ->
                        out.write(script.toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                }
            }
        }
    }

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        if (::alertController.isInitialized) {
            alertController.refreshPermissionState(applicationContext)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mask screenshots and recents preview whenever !isDebuggable (release builds ALWAYS protected per SEC-005).
        val isDebuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebuggable) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE,
            )
        }
        enableEdgeToEdge()

        storage = KeystoreProtectedStorage(applicationContext)
        chatStorage = KeystoreDeviceChatStorage(applicationContext)
        deviceChatStore = DeviceEncryptedChatStore(chatStorage)
        store = VersionedAppStore(storage)
        transport = SampleOnlyTransport()
        controller = MythenController(store = store, transport = transport)

        var previousLocked = true
        controller.onStateChanged = { nextState ->
            val becameLocked = !previousLocked && (nextState.locked || nextState.storageUnavailable)
            val becameUnlocked = previousLocked && !nextState.locked && !nextState.storageUnavailable
            previousLocked = nextState.locked || nextState.storageUnavailable
            uiState = nextState
            if (becameLocked) {
                wipeTransientStateOnLock()
            } else if (becameUnlocked) {
                reconcileActiveHostAndSync()
            }
        }

        deviceSecure = DeviceAuthHelper.isDeviceSecure(this)
        controller.startFreshOrReopen()
        if (uiState == null) {
            uiState = controller.state
        }
        previousLocked = (uiState ?: controller.state).let { it.locked || it.storageUnavailable }

        val appIsLocked: () -> Boolean = {
            val s = uiState ?: controller.state
            s.locked || s.storageUnavailable
        }

        sshController = AndroidSshController(
            context = applicationContext,
            isLocked = appIsLocked,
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
                onSshStateObserved(nextSshState)
            },
        )

        terminalController = AndroidTerminalController(
            context = applicationContext,
            connectionProvider = { profileId -> sshController.activeConnection(profileId) },
            isLocked = appIsLocked,
            onStateChanged = { nextTerminalState ->
                terminalState = nextTerminalState
            },
            onClipboardEmpty = {
                clipboardEmptyNotice = true
            },
            initialLayout = controller.state.sessionLayout,
        )
        terminalState = terminalController.state

        agentController = AndroidAgentController(
            isLocked = appIsLocked,
            onStateChanged = { nextAgentState ->
                agentState = nextAgentState
                onAgentStateObserved(nextAgentState)
            },
            connectionProvider = { profileId -> sshController.activeConnection(profileId) },
        )
        agentState = agentController.state

        chatController = AndroidChatController(
            isLocked = appIsLocked,
            connectionExecutorProvider = { profileId -> liveRemoteExecutorFor(profileId) },
            storage = chatStorage,
            onStateChanged = { nextChatState ->
                chatState = nextChatState
                onChatStateObserved(nextChatState)
            },
        )
        chatState = chatController.state

        recoveryController = AndroidRecoveryController(
            isLocked = appIsLocked,
            onStateChanged = { nextRecoveryState ->
                recoveryState = nextRecoveryState
            },
            deleteExecutorProvider = { targetStoreId -> liveCleanupDeleteExecutorFor(targetStoreId) },
        )
        recoveryState = recoveryController.state

        alertController = AndroidAlertController(
            isLocked = appIsLocked,
            onStateChanged = { nextAlertState ->
                alertState = nextAlertState
            },
            senderTransportProvider = { profileId -> liveTelegramSenderTransportFor(profileId) },
        )
        alertController.refreshPermissionState(applicationContext)
        alertState = alertController.state

        sshController.onProfileDisconnected = { profileId ->
            terminalController.onProfileDisconnected(profileId)
            if (::agentController.isInitialized) {
                agentController.refreshConnectionStatus()
            }
            if (::chatController.isInitialized && chatState.profileId == profileId) {
                chatController.refreshConversations()
            }
            if (::recoveryController.isInitialized && recoveryState.selectedStoreId == "$VPS_STORE_PREFIX$profileId") {
                recoveryController.setHostConnected(false)
            }
        }

        if (!appIsLocked()) {
            reconcileActiveHostAndSync()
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

            val workspaceServers = remember(sshState.profiles, sshLabels) {
                sshState.profiles.map { view ->
                    val status = profileStatusMeta(view, sshLabels)
                    WorkspaceServerItem(
                        id = view.profile.id,
                        label = view.profile.label,
                        destination = view.profile.target.destination(),
                        statusText = status.text,
                        statusIcon = status.icon,
                        statusTone = status.tone,
                    )
                }
            }

            val openNewTerminal: (SshProfile) -> Unit = { profile ->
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

            val continuityState = terminalController.continuityComposeState.value
            val activeTerminalSession = terminalState.sessions.firstOrNull {
                it.identity.sessionId == terminalState.selectedSessionId
            }
            val activeHostView = remember(sshState.profiles, activeHostProfileId) {
                activeHostProfileId?.let { id -> sshState.profiles.firstOrNull { it.profile.id == id } }
                    ?: sshState.profiles.firstOrNull { it.state == ProfileConnectionState.CONNECTED }
                    ?: sshState.profiles.firstOrNull()
            }
            val activeHostProfile = activeHostView?.profile
            val activeAgentRun = agentState.agentWorkspace.runs.firstOrNull {
                it.identity.runId == agentState.agentWorkspace.selectedRunId && !it.identity.simulated
            }

            val effectiveLaunchRoute = when {
                currentState.route == LaunchRoute.PRACTICE -> LaunchRoute.PRACTICE
                currentState.route == LaunchRoute.ONBOARDING -> LaunchRoute.ONBOARDING
                currentState.route == LaunchRoute.LIVE_SETUP && returnToOnboarding -> LaunchRoute.ONBOARDING
                else -> LaunchRoute.WORKSPACE
            }

            val isLockedView = currentState.locked || currentState.storageUnavailable
            val isOnboardingView = effectiveLaunchRoute == LaunchRoute.ONBOARDING
            val isPracticeView = effectiveLaunchRoute == LaunchRoute.PRACTICE
            val isTerminalView = showTerminal && !isPracticeView && activeTerminalSession != null
            val showBottomNavigationBar = !isLockedView && !isOnboardingView && !isPracticeView && !isTerminalView

            val attentionActivityCount = remember(alertState.events) {
                alertState.events.count {
                    !it.stale && (it.status == AlertStatus.WAITING_INPUT || it.status == AlertStatus.FAILED)
                }
            }

            val jumpToAddServer: () -> Unit = {
                returnToOnboarding = false
                showHostPickerForTab = null
                showBackupRestore = false
                showNotificationsScreen = false
                showChatProviders = false
                showAgentSupervision = false
                selectedTab = MainNavTab.SESSIONS
                showSsh = true
                sshController.openAddForm()
                controller.startLiveSetup()
            }

            val startReplayWalkthrough: () -> Unit = {
                showSsh = false
                showTerminal = false
                showAgentSupervision = false
                showChatProviders = false
                showBackupRestore = false
                showNotificationsScreen = false
                showHostPickerForTab = null
                controller.startPractice(isReplay = true)
            }

            MythenTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    when {
                        isLockedView -> {
                            LockScreen(
                                state = currentState,
                                strings = strings,
                                deviceSecure = deviceSecure,
                                onUnlockClick = { requestUnlock(strings.lockTitle, strings.lockSubtitle) },
                            )
                        }

                        isOnboardingView -> {
                            OnboardingScreen(
                                state = currentState,
                                strings = strings,
                                onStartSetup = {
                                    returnToOnboarding = false
                                    selectedTab = MainNavTab.SESSIONS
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
                        }

                        isPracticeView -> {
                            PracticeScreen(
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
                        }

                        activeTerminalSession != null && isTerminalView -> {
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
                        }

                        else -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .consumeWindowInsets(NavigationBarDefaults.windowInsets),
                                ) {
                                    when (selectedTab) {
                                        MainNavTab.SESSIONS -> {
                                            if (showSsh) {
                                                SshScreens(
                                                    state = sshState,
                                                    isIndonesian = useIndonesian,
                                                    actions = sshController,
                                                    onOpenTerminal = openNewTerminal,
                                                    onOpenAiTools = { profile ->
                                                        selectActiveHostProfile(profile)
                                                        showSsh = false
                                                        showHostPickerForTab = null
                                                        selectedTab = MainNavTab.AGENTS
                                                    },
                                                    onBack = {
                                                        showSsh = false
                                                        returnToOnboarding = !currentState.tutorialDismissed && sshState.profiles.isEmpty()
                                                    },
                                                )
                                            } else {
                                                val showSwitcherOnHome =
                                                    terminalState.sessions.isNotEmpty() ||
                                                        connectedProfiles.isNotEmpty() ||
                                                        continuityState.survivingRecords.isNotEmpty() ||
                                                        continuityState.notice != null

                                                WorkspaceScreen(
                                                    state = currentState,
                                                    strings = strings,
                                                    servers = workspaceServers,
                                                    onDraftChanged = { text -> controller.updateLiveDraft(text) },
                                                    onAddServer = jumpToAddServer,
                                                    onSelectServer = { id ->
                                                        returnToOnboarding = false
                                                        sshState.profiles.firstOrNull { it.profile.id == id }?.profile?.let {
                                                            selectActiveHostProfile(it)
                                                        }
                                                        showSsh = true
                                                        sshController.selectProfile(id)
                                                        controller.startLiveSetup()
                                                    },
                                                    onOpenSettings = {
                                                        showBackupRestore = false
                                                        showNotificationsScreen = false
                                                        selectedTab = MainNavTab.SETTINGS
                                                    },
                                                    onOpenConsentPreview = startReplayWalkthrough,
                                                    onTrySimulation = startReplayWalkthrough,
                                                    showTopSettingsAction = false,
                                                    sessionSwitcher = if (showSwitcherOnHome) {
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
                                            }
                                        }

                                        MainNavTab.AGENTS -> {
                                            when {
                                                activeHostProfile == null -> {
                                                    HostRequiredEmptyScreen(
                                                        title = strings.tabAgents,
                                                        strings = strings,
                                                        onAddServer = jumpToAddServer,
                                                        onTrySimulation = startReplayWalkthrough,
                                                    )
                                                }

                                                showHostPickerForTab == MainNavTab.AGENTS && workspaceServers.size > 1 -> {
                                                    HostContextPickerScreen(
                                                        title = strings.tabAgents,
                                                        strings = strings,
                                                        servers = workspaceServers,
                                                        selectedServerId = activeHostProfile.id,
                                                        onSelectServer = { id ->
                                                            sshState.profiles.firstOrNull { it.profile.id == id }?.profile?.let {
                                                                selectActiveHostProfile(it)
                                                            }
                                                            showHostPickerForTab = null
                                                        },
                                                        onAddServer = jumpToAddServer,
                                                        onBack = { showHostPickerForTab = null },
                                                    )
                                                }

                                                showAgentSupervision && activeAgentRun != null -> {
                                                    AgentSupervisionScreen(
                                                        run = activeAgentRun,
                                                        labels = agentLabels,
                                                        lastAutonomyFeedback = agentState.lastAutonomyFeedback,
                                                        lastDecisionResult = agentState.lastDecisionResult,
                                                        lastInjectionIgnored = agentState.lastInjectionIgnored,
                                                        onBack = { showAgentSupervision = false },
                                                        onOpenTerminal = {
                                                            showAgentSupervision = false
                                                            val opened = terminalController.openTerminalForProfile(activeHostProfile)
                                                            if (opened != null) showTerminal = true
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
                                                        isLiveMode = true,
                                                        showPracticeDiagnostics = false,
                                                        tmuxAvailable = agentState.tmuxAvailable,
                                                        onOpenPersistentTmux = {
                                                            val toolName = agentState.specs
                                                                .firstOrNull { it.tool == activeAgentRun.identity.tool }
                                                                ?.displayName ?: activeAgentRun.identity.tool.name
                                                            showAgentSupervision = false
                                                            val opened = terminalController.openTerminalForProfile(
                                                                profile = activeHostProfile,
                                                                taskLabel = "$toolName (tmux)",
                                                                requestedMode = ProcessLifetimeMode.PERSISTENT,
                                                            )
                                                            if (opened != null) showTerminal = true
                                                        },
                                                    )
                                                }

                                                else -> {
                                                    ProviderCliGuideScreen(
                                                        profileId = activeHostProfile.id,
                                                        hostLabel = activeHostProfile.label,
                                                        account = activeHostProfile.target.account,
                                                        specs = agentState.specs,
                                                        routes = agentState.routes,
                                                        labels = agentLabels,
                                                        onBack = {
                                                            if (workspaceServers.size > 1) {
                                                                showHostPickerForTab = MainNavTab.AGENTS
                                                            } else {
                                                                selectedTab = MainNavTab.SESSIONS
                                                            }
                                                        },
                                                        onOpenTerminalForTool = { tool ->
                                                            val label = agentController.state.specs
                                                                .firstOrNull { it.tool == tool }?.displayName ?: tool.name
                                                            agentController.openLiveTerminalOnlyRun(tool)
                                                            showAgentSupervision = true
                                                            val opened = terminalController.openTerminalForProfile(
                                                                profile = activeHostProfile,
                                                                taskLabel = label,
                                                            )
                                                            if (opened != null) showTerminal = true
                                                        },
                                                        onMarkLoginDone = { tool -> agentController.markLoginCompleted(tool) },
                                                        onPrepareLiveTest = { tool -> agentController.prepareLiveTestPreview(tool) },
                                                        onCancelLiveTest = { tool -> agentController.cancelLiveTest(tool) },
                                                        onApproveLiveTest = { tool, previewId ->
                                                            agentController.approveLiveTest(tool, previewId)
                                                        },
                                                        onConfirmManualReply = { tool, observed ->
                                                            agentController.confirmManualReply(tool, observed)
                                                        },
                                                        onOpenAgentPreview = null,
                                                        isLiveMode = true,
                                                        hostConnected = agentState.hostConnected,
                                                        binaryDiscoveries = agentState.binaryDiscoveries,
                                                        hostTools = agentState.hostTools,
                                                        tmuxAvailable = agentState.tmuxAvailable,
                                                        discoveryInProgress = agentState.discoveryInProgress,
                                                        checkingTools = agentState.checkingTools,
                                                        discoveryError = agentState.discoveryError,
                                                        lastDiscoveryAtMs = agentState.lastDiscoveryAtMs,
                                                        onCheckInstalledClis = { agentController.checkAllInstalledClisLive() },
                                                        onCheckSingleCli = { tool -> agentController.checkCliAvailabilityLive(tool) },
                                                        onOpenPersistentTmux = { tool ->
                                                            val label = agentController.state.specs
                                                                .firstOrNull { it.tool == tool }?.displayName ?: tool.name
                                                            agentController.openLiveTerminalOnlyRun(tool)
                                                            showAgentSupervision = true
                                                            val opened = terminalController.openTerminalForProfile(
                                                                profile = activeHostProfile,
                                                                taskLabel = "$label (tmux)",
                                                                requestedMode = ProcessLifetimeMode.PERSISTENT,
                                                            )
                                                            if (opened != null) showTerminal = true
                                                        },
                                                        showPracticeDiagnostics = false,
                                                    )
                                                }
                                            }
                                        }

                                        MainNavTab.CHAT -> {
                                            when {
                                                activeHostProfile == null -> {
                                                    HostRequiredEmptyScreen(
                                                        title = strings.tabChat,
                                                        strings = strings,
                                                        onAddServer = jumpToAddServer,
                                                        onTrySimulation = startReplayWalkthrough,
                                                    )
                                                }

                                                showHostPickerForTab == MainNavTab.CHAT && workspaceServers.size > 1 -> {
                                                    HostContextPickerScreen(
                                                        title = strings.tabChat,
                                                        strings = strings,
                                                        servers = workspaceServers,
                                                        selectedServerId = activeHostProfile.id,
                                                        onSelectServer = { id ->
                                                            sshState.profiles.firstOrNull { it.profile.id == id }?.profile?.let {
                                                                selectActiveHostProfile(it)
                                                            }
                                                            showHostPickerForTab = null
                                                        },
                                                        onAddServer = jumpToAddServer,
                                                        onBack = { showHostPickerForTab = null },
                                                    )
                                                }

                                                showChatProviders -> {
                                                    ChatProvidersScreen(
                                                        state = chatState,
                                                        isIndonesian = useIndonesian,
                                                        onBack = { showChatProviders = false },
                                                        onSelectRoute = { routeId -> chatController.selectRoute(routeId) },
                                                        onSaveRoute = { routeId, preset, baseUrl, model, credRef ->
                                                            chatController.saveRoute(routeId, preset, baseUrl, model, credRef)
                                                        },
                                                        onPrepareTestPreview = { routeId ->
                                                            chatController.prepareRouteTestPreview(routeId)
                                                        },
                                                        onCancelTestPreview = { previewId ->
                                                            chatController.cancelRouteTestPreview(previewId)
                                                        },
                                                        onApproveAndRunTest = { previewId, routeId ->
                                                            chatController.approveAndRunRouteTest(previewId, routeId)
                                                        },
                                                        onSelectOllamaTargetModel = { modelName ->
                                                            chatController.setOllamaTargetModel(modelName)
                                                        },
                                                        onInspectOllamaCapacity = { modelName ->
                                                            chatController.inspectOllamaCapacity(modelName)
                                                        },
                                                        onApproveAndRunOllamaStep = { step ->
                                                            chatController.approveAndRunOllamaStep(step)
                                                        },
                                                    )
                                                }

                                                else -> {
                                                    ChatScreen(
                                                        state = chatState,
                                                        isIndonesian = useIndonesian,
                                                        onBack = {
                                                            if (workspaceServers.size > 1) {
                                                                showHostPickerForTab = MainNavTab.CHAT
                                                            } else {
                                                                selectedTab = MainNavTab.SESSIONS
                                                            }
                                                        },
                                                        onRefresh = { chatController.refreshConversations() },
                                                        onOpenProviders = { showChatProviders = true },
                                                        onSelectConversation = { scope -> chatController.selectConversation(scope) },
                                                        onCreateConversation = { title, storeKind ->
                                                            chatController.createConversation(title, storeKind)
                                                        },
                                                        onSetDefaultStorePreference = { nextKind ->
                                                            chatController.setDefaultStorePreference(nextKind)
                                                        },
                                                        onDraftChange = { convId, text ->
                                                            chatController.updateDraft(convId, text)
                                                        },
                                                        onSendMessage = { chatController.sendMessage() },
                                                        onRetrySave = { convId, msgId ->
                                                            chatController.retrySave(convId, msgId)
                                                        },
                                                    )
                                                }
                                            }
                                        }

                                        MainNavTab.ACTIVITY -> {
                                            when {
                                                showNotificationsScreen -> {
                                                    NotificationsTelegramScreen(
                                                        state = alertState,
                                                        isIndonesian = useIndonesian,
                                                        onBack = { showNotificationsScreen = false },
                                                        onRequestAndroidPermission = { requestNotificationsPermission() },
                                                        onToggleDeviceAlerts = { enabled ->
                                                            alertController.setDeviceAlertsEnabled(enabled)
                                                        },
                                                        onStartChallenge = { recipientIdText, chatType ->
                                                            alertController.startPairingChallenge(recipientIdText, chatType)
                                                        },
                                                        onVerifyChallenge = { code, observedRecipientText, chatType ->
                                                            alertController.verifyChallengeResponse(code, observedRecipientText, chatType)
                                                        },
                                                        onSendApprovedTest = { consent ->
                                                            val locale = currentAlertLocale()
                                                            ioExecutor.execute {
                                                                alertController.sendApprovedTest(consent, locale)
                                                            }
                                                        },
                                                        onConfirmReceipt = { confirmed ->
                                                            alertController.confirmReceiptInApp(confirmed)
                                                        },
                                                        onToggleEventType = { eventType ->
                                                            alertController.toggleEventType(eventType)
                                                        },
                                                        onEnableRoutineAlerts = {
                                                            alertController.enableRoutineAlerts()
                                                        },
                                                        onCancelPairing = {
                                                            alertController.cancelPairing()
                                                        },
                                                        onDisableOnline = {
                                                            val online = sshController.activeConnection(alertState.profileId) != null
                                                            alertController.disableTelegram(
                                                                vpsOnline = online,
                                                                vpsAcknowledged = online,
                                                            )
                                                        },
                                                        onDisableOffline = {
                                                            alertController.disableTelegram(
                                                                vpsOnline = false,
                                                                vpsAcknowledged = false,
                                                            )
                                                        },
                                                        onAcknowledgeDeactivation = {
                                                            if (sshController.activeConnection(alertState.profileId) != null) {
                                                                alertController.acknowledgeVpsDeactivation()
                                                            }
                                                        },
                                                        onExportSenderScript = { consent ->
                                                            alertController.exportSenderScript(explicitConsent = consent) { script ->
                                                                pendingTelegramScriptText = script
                                                                exportTelegramScriptLauncher.launch("mythen_telegram_sender.py")
                                                            }
                                                        },
                                                    )
                                                }

                                                showHostPickerForTab == MainNavTab.ACTIVITY && workspaceServers.size > 1 -> {
                                                    HostContextPickerScreen(
                                                        title = strings.tabActivity,
                                                        strings = strings,
                                                        servers = workspaceServers,
                                                        selectedServerId = activeHostProfile?.id,
                                                        onSelectServer = { id ->
                                                            sshState.profiles.firstOrNull { it.profile.id == id }?.profile?.let {
                                                                selectActiveHostProfile(it)
                                                            }
                                                            showHostPickerForTab = null
                                                        },
                                                        onAddServer = jumpToAddServer,
                                                        onBack = { showHostPickerForTab = null },
                                                    )
                                                }

                                                else -> {
                                                    ActivityScreen(
                                                        state = alertState,
                                                        isIndonesian = useIndonesian,
                                                        onBack = {
                                                            if (workspaceServers.size > 1) {
                                                                showHostPickerForTab = MainNavTab.ACTIVITY
                                                            } else {
                                                                selectedTab = MainNavTab.SESSIONS
                                                            }
                                                        },
                                                        onOpenAlert = { eventId ->
                                                            alertController.openAlert(eventId) { event ->
                                                                checkAlertFreshnessLive(event)
                                                            }
                                                        },
                                                        onCloseAlert = { alertController.closeOpenedAlert() },
                                                        onOpenNotifications = { showNotificationsScreen = true },
                                                    )
                                                }
                                            }
                                        }

                                        MainNavTab.SETTINGS -> {
                                            when {
                                                showBackupRestore -> {
                                                    BackupRestoreScreen(
                                                        state = recoveryState,
                                                        isIndonesian = useIndonesian,
                                                        onBack = { showBackupRestore = false },
                                                        onToggleExportCategory = { cat ->
                                                            recoveryController.toggleExportCategory(cat)
                                                        },
                                                        onRequestExportSaf = { passphraseChars ->
                                                            pendingExportPassphrase?.fill('\u0000')
                                                            pendingExportPassphrase = passphraseChars
                                                            exportBackupLauncher.launch("mythen-backup.mythenbak")
                                                        },
                                                        onSelectConflictPolicy = { policy ->
                                                            recoveryController.setConflictPolicy(policy)
                                                        },
                                                        onRequestImportSaf = { passphraseChars ->
                                                            pendingImportPassphrase?.fill('\u0000')
                                                            pendingImportPassphrase = passphraseChars
                                                            importBackupLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                                                        },
                                                        onToggleRestoreCategory = { cat ->
                                                            recoveryController.toggleRestoreCategory(cat)
                                                        },
                                                        onConfirmRestore = {
                                                            commitAndApplyValidatedRestore()
                                                        },
                                                        onCancelRestore = {
                                                            recoveryController.cancelRestore()
                                                        },
                                                    )
                                                }

                                                showNotificationsScreen -> {
                                                    NotificationsTelegramScreen(
                                                        state = alertState,
                                                        isIndonesian = useIndonesian,
                                                        onBack = { showNotificationsScreen = false },
                                                        onRequestAndroidPermission = { requestNotificationsPermission() },
                                                        onToggleDeviceAlerts = { enabled ->
                                                            alertController.setDeviceAlertsEnabled(enabled)
                                                        },
                                                        onStartChallenge = { recipientIdText, chatType ->
                                                            alertController.startPairingChallenge(recipientIdText, chatType)
                                                        },
                                                        onVerifyChallenge = { code, observedRecipientText, chatType ->
                                                            alertController.verifyChallengeResponse(code, observedRecipientText, chatType)
                                                        },
                                                        onSendApprovedTest = { consent ->
                                                            val locale = currentAlertLocale()
                                                            ioExecutor.execute {
                                                                alertController.sendApprovedTest(consent, locale)
                                                            }
                                                        },
                                                        onConfirmReceipt = { confirmed ->
                                                            alertController.confirmReceiptInApp(confirmed)
                                                        },
                                                        onToggleEventType = { eventType ->
                                                            alertController.toggleEventType(eventType)
                                                        },
                                                        onEnableRoutineAlerts = {
                                                            alertController.enableRoutineAlerts()
                                                        },
                                                        onCancelPairing = {
                                                            alertController.cancelPairing()
                                                        },
                                                        onDisableOnline = {
                                                            val online = sshController.activeConnection(alertState.profileId) != null
                                                            alertController.disableTelegram(
                                                                vpsOnline = online,
                                                                vpsAcknowledged = online,
                                                            )
                                                        },
                                                        onDisableOffline = {
                                                            alertController.disableTelegram(
                                                                vpsOnline = false,
                                                                vpsAcknowledged = false,
                                                            )
                                                        },
                                                        onAcknowledgeDeactivation = {
                                                            if (sshController.activeConnection(alertState.profileId) != null) {
                                                                alertController.acknowledgeVpsDeactivation()
                                                            }
                                                        },
                                                        onExportSenderScript = { consent ->
                                                            alertController.exportSenderScript(explicitConsent = consent) { script ->
                                                                pendingTelegramScriptText = script
                                                                exportTelegramScriptLauncher.launch("mythen_telegram_sender.py")
                                                            }
                                                        },
                                                    )
                                                }

                                                else -> {
                                                    SettingsHelpScreen(
                                                        state = currentState,
                                                        strings = strings,
                                                        onSelectLocale = { locale ->
                                                            controller.setLocale(locale)
                                                            syncRecoveryContext()
                                                        },
                                                        onSetLockEnabled = { enabled ->
                                                            controller.setLockConfig(enabled, currentState.lockTimeout)
                                                        },
                                                        onSelectLockTimeout = { timeout ->
                                                            controller.setLockConfig(currentState.lockEnabled, timeout)
                                                        },
                                                        onReplayTutorial = startReplayWalkthrough,
                                                        onBack = null,
                                                        onOpenBackupRestore = {
                                                            syncRecoveryContext()
                                                            showBackupRestore = true
                                                        },
                                                        onOpenNotifications = {
                                                            alertController.refreshPermissionState(applicationContext)
                                                            showNotificationsScreen = true
                                                        },
                                                        retentionSection = {
                                                            RetentionCleanupSection(
                                                                state = recoveryState,
                                                                isIndonesian = useIndonesian,
                                                                onSelectStore = { storeId ->
                                                                    recoveryController.selectStore(storeId)
                                                                    refreshStoreConnectivityAndCandidates(storeId)
                                                                },
                                                                onAgeDraftChanged = { enabled, daysText ->
                                                                    recoveryController.updateAgeLimitDraft(enabled, daysText)
                                                                },
                                                                onSizeDraftChanged = { enabled, mbText ->
                                                                    recoveryController.updateSizeLimitDraft(enabled, mbText)
                                                                },
                                                                onApplyLimits = {
                                                                    recoveryController.applyRetentionLimits()
                                                                },
                                                                onToggleAutoCleanup = { enabled ->
                                                                    recoveryController.setAutoCleanupEnabled(enabled)
                                                                },
                                                                onPreviewCleanup = {
                                                                    val storeId = recoveryState.selectedStoreId
                                                                    ioExecutor.execute {
                                                                        refreshStoreConnectivityAndCandidatesBlocking(storeId)
                                                                        recoveryController.previewCleanup()
                                                                    }
                                                                },
                                                                onConfirmCleanup = {
                                                                    ioExecutor.execute {
                                                                        val outcome = recoveryController.commitCleanupBatch(userConfirmedBatch = true)
                                                                        if (outcome != null && outcome.confirmedCount > 0) {
                                                                            chatController.refreshConversations()
                                                                            syncRecoveryContext()
                                                                        }
                                                                    }
                                                                },
                                                                onCancelPreview = {
                                                                    recoveryController.cancelCleanupPreview()
                                                                },
                                                            )
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (showBottomNavigationBar) {
                                    MythenBottomNavigationBar(
                                        selectedTab = selectedTab,
                                        strings = strings,
                                        attentionActivityCount = attentionActivityCount,
                                        onSelectTab = { nextTab ->
                                            showHostPickerForTab = null
                                            if (nextTab == selectedTab) {
                                                when (nextTab) {
                                                    MainNavTab.SESSIONS -> showSsh = false
                                                    MainNavTab.AGENTS -> showAgentSupervision = false
                                                    MainNavTab.CHAT -> showChatProviders = false
                                                    MainNavTab.ACTIVITY -> showNotificationsScreen = false
                                                    MainNavTab.SETTINGS -> {
                                                        showBackupRestore = false
                                                        showNotificationsScreen = false
                                                    }
                                                }
                                            } else {
                                                if (nextTab == MainNavTab.SETTINGS) {
                                                    showBackupRestore = false
                                                    showNotificationsScreen = false
                                                    syncRecoveryContext()
                                                } else if (nextTab == MainNavTab.ACTIVITY) {
                                                    showNotificationsScreen = false
                                                    alertController.refreshPermissionState(applicationContext)
                                                } else if (nextTab == MainNavTab.CHAT) {
                                                    chatController.refreshConversations()
                                                } else if (nextTab == MainNavTab.AGENTS) {
                                                    agentController.refreshConnectionStatus()
                                                }
                                                selectedTab = nextTab
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    val activeConsent = currentState.activeConsent
                    if (!isLockedView && activeConsent != null) {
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

    override fun onStart() {
        super.onStart()
        deviceSecure = DeviceAuthHelper.isDeviceSecure(this)
        if (::alertController.isInitialized) {
            alertController.refreshPermissionState(applicationContext)
        }
        if (didEnterBackground) {
            didEnterBackground = false
            controller.onForegrounded()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            didEnterBackground = true
            wipeTransientStateOnLock()
            controller.onBackgrounded()
        }
    }

    override fun onDestroy() {
        wipeTransientStateOnLock()
        ioExecutor.shutdownNow()
        if (::terminalController.isInitialized) {
            terminalController.closeAll()
        }
        if (::sshController.isInitialized) {
            sshController.onDestroy()
        }
        if (::chatController.isInitialized) {
            chatController.destroy()
        }
        if (::recoveryController.isInitialized) {
            recoveryController.shutdown()
        }
        super.onDestroy()
    }

    private fun wipeTransientStateOnLock() {
        pendingExportPassphrase?.fill('\u0000')
        pendingExportPassphrase = null
        pendingImportPassphrase?.fill('\u0000')
        pendingImportPassphrase = null
        pendingTelegramScriptText = null
        if (::sshController.isInitialized) {
            sshController.onLockOrBackground()
        }
        if (::chatController.isInitialized) {
            chatController.onLockOrBackground()
        }
        if (::recoveryController.isInitialized) {
            recoveryController.clearSensitiveDrafts()
        }
    }

    private fun liveRemoteExecutorFor(profileId: String): RemoteCommandExecutor? {
        if (!::sshController.isInitialized) return null
        val liveNow = sshController.activeConnection(profileId) ?: return null
        if (!liveNow.active) return null
        return RemoteCommandExecutor { command, stdin, timeoutMs, maxOutputBytes ->
            val active = sshController.activeConnection(profileId)
                ?: throw IllegalStateException("vps_offline")
            val result = active.execCommand(
                command = command,
                stdin = stdin,
                timeoutMs = timeoutMs,
                maxOutputBytes = maxOutputBytes,
            )
            RemoteExecOutput(
                exitCode = result.exitCode,
                stdout = result.stdout,
                stderr = result.stderr,
                truncated = result.truncated,
            )
        }
    }

    private fun liveCleanupDeleteExecutorFor(targetStoreId: String): CleanupDeleteExecutor? {
        if (targetStoreId == DEVICE_STORE_ID) {
            return CleanupDeleteExecutor { expected, _, _, storeId, _ ->
                val scope = candidateScopesByKey["$storeId:${expected.conversationId}"]
                    ?: findDeviceConversationScopeById(expected.conversationId)
                    ?: return@CleanupDeleteExecutor DeletionOutcome.RETAINED_CHANGED
                when (
                    deviceChatStore.deleteConversation(
                        scope = scope,
                        expectedRevision = expected.revision.toLong(),
                        authorized = true,
                    )
                ) {
                    is StoreResult.Ok -> DeletionOutcome.CONFIRMED
                    is StoreResult.Conflict -> DeletionOutcome.RETAINED_CHANGED
                    is StoreResult.Denied -> DeletionOutcome.RETAINED_SKIPPED
                    is StoreResult.ReadOnly,
                    is StoreResult.Unavailable,
                    is StoreResult.WriteFailed,
                    is StoreResult.IncompatibleSchema,
                    -> DeletionOutcome.UNKNOWN_INTERRUPTED
                }
            }
        }

        if (targetStoreId.startsWith(VPS_STORE_PREFIX)) {
            val profileId = targetStoreId.removePrefix(VPS_STORE_PREFIX)
            val profile = sshState.profiles.firstOrNull { it.profile.id == profileId }?.profile
                ?: return null
            val remoteExecutor = liveRemoteExecutorFor(profileId) ?: return null
            val vpsStore = VpsSqliteChatStore(
                executor = remoteExecutor,
                accessValidator = { _, _, workspace ->
                    VpsAccessState(
                        hostVerified = profile.pin != null,
                        accountAuthorized = true,
                        revoked = false,
                        verifiedPrincipal = profile.target.account,
                        verifiedWorkspace = workspace,
                    )
                },
            )
            return CleanupDeleteExecutor { expected, _, _, _, _ ->
                if (liveRemoteExecutorFor(profileId) == null) {
                    return@CleanupDeleteExecutor DeletionOutcome.UNKNOWN_INTERRUPTED
                }
                val scope = ChatScope(
                    principal = profile.target.account,
                    profileId = profile.id,
                    workspace = PERSONAL_WORKSPACE,
                    storeKind = ChatStoreKind.VPS_SQLITE,
                    conversationId = expected.conversationId,
                )
                when (
                    val delRes = vpsStore.deleteConversation(
                        scope = scope,
                        expectedRevision = expected.revision.toLong(),
                        authorized = true,
                    )
                ) {
                    is StoreResult.Ok -> if (delRes.value) {
                        DeletionOutcome.CONFIRMED
                    } else {
                        DeletionOutcome.RETAINED_CHANGED
                    }
                    is StoreResult.Conflict -> DeletionOutcome.RETAINED_CHANGED
                    is StoreResult.Denied -> DeletionOutcome.RETAINED_SKIPPED
                    is StoreResult.ReadOnly,
                    is StoreResult.Unavailable,
                    is StoreResult.WriteFailed,
                    is StoreResult.IncompatibleSchema,
                    -> DeletionOutcome.UNKNOWN_INTERRUPTED
                }
            }
        }

        return null
    }

    private fun liveTelegramSenderTransportFor(profileId: String): TelegramSenderTransport? {
        if (!::sshController.isInitialized) return null
        val conn = sshController.activeConnection(profileId) ?: return null
        if (!conn.active) return null
        return TelegramSenderTransport { recipientId, text ->
            val liveConn = sshController.activeConnection(profileId)
                ?: return@TelegramSenderTransport TransportResult.FAILED
            if (!liveConn.active || recipientId <= 0L) {
                return@TelegramSenderTransport TransportResult.FAILED
            }
            val stdinBytes = JSONObject()
                .put("recipient_id", recipientId)
                .put("text", text)
                .toString()
                .toByteArray(Charsets.UTF_8)
            val execOut = try {
                liveConn.execCommand(
                    command = VPS_TELEGRAM_DISPATCH_CMD,
                    stdin = stdinBytes,
                    timeoutMs = 15_000L,
                    maxOutputBytes = 16_384,
                )
            } catch (_: Exception) {
                return@TelegramSenderTransport TransportResult.TIMEOUT_UNCERTAIN
            }
            when (execOut.stdout.toString(Charsets.UTF_8).trim()) {
                "accepted" -> if (execOut.exitCode == 0) TransportResult.ACCEPTED else TransportResult.FAILED
                "rate_limited" -> TransportResult.RATE_LIMITED
                "timeout_uncertain" -> TransportResult.TIMEOUT_UNCERTAIN
                else -> TransportResult.FAILED
            }
        }
    }

    private fun selectActiveHostProfile(profile: SshProfile) {
        activeHostProfileId = profile.id
        val appLocked = (uiState ?: controller.state).let { it.locked || it.storageUnavailable }
        if (appLocked) return

        if (::agentController.isInitialized) {
            agentController.selectProfile(profile)
            agentController.refreshConnectionStatus()
        }
        if (::chatController.isInitialized) {
            val needSelect = chatState.profileId != profile.id ||
                chatState.account != profile.target.account ||
                chatState.hostLabel != profile.label
            if (needSelect) {
                chatController.selectProfile(
                    profile = profile,
                    hostVerified = profile.pin != null,
                    workspace = PERSONAL_WORKSPACE,
                )
            } else {
                chatController.refreshConversations()
            }
        }
        if (::alertController.isInitialized) {
            val safePrincipal = sanitizeAlertId(profile.target.account, "personal-owner")
            val safeProfileId = sanitizeAlertId(profile.id, "default-profile")
            if (alertState.profileId != safeProfileId || alertState.principal != safePrincipal) {
                alertController.selectContext(
                    principal = safePrincipal,
                    profileId = safeProfileId,
                )
            }
        }
        syncRecoveryContext()
    }

    private fun reconcileActiveHostAndSync() {
        val profiles = sshState.profiles
        if (profiles.isNotEmpty()) {
            migrateUnboundLocalDeviceChats(profiles.first().profile)
        }
        val selectedSshId = sshState.selectedProfileId
        val nextView = when {
            selectedSshId != null && profiles.any { it.profile.id == selectedSshId } ->
                profiles.first { it.profile.id == selectedSshId }
            activeHostProfileId != null && profiles.any { it.profile.id == activeHostProfileId } ->
                profiles.first { it.profile.id == activeHostProfileId }
            else -> profiles.firstOrNull { it.state == ProfileConnectionState.CONNECTED }
                ?: profiles.firstOrNull()
        }
        if (nextView != null) {
            selectActiveHostProfile(nextView.profile)
        } else {
            activeHostProfileId = null
            syncRecoveryContext()
        }
    }

    private fun onSshStateObserved(nextSshState: SshScreenState) {
        val currentIds = nextSshState.profiles.map { it.profile.id }.toSet()
        observedConnectionStates.keys.retainAll(currentIds)

        val appLocked = (uiState ?: controller.state).let { it.locked || it.storageUnavailable }
        for (view in nextSshState.profiles) {
            val pid = view.profile.id
            val previous = observedConnectionStates.put(pid, view.state)
            if (!appLocked && ::alertController.isInitialized && previous != null && previous != view.state) {
                when {
                    view.state == ProfileConnectionState.CONNECTED -> {
                        emitVerifiedActivityEvent(
                            profileId = pid,
                            runId = "ssh:$pid",
                            eventId = "ssh-connected-${activitySeq.getAndIncrement()}",
                            status = AlertStatus.RESOLVED,
                            summaryKey = "ssh.connection.established",
                            notifySystem = false,
                        )
                        if (::agentController.isInitialized && agentState.profileId == pid) {
                            agentController.refreshConnectionStatus()
                        }
                        if (::chatController.isInitialized && chatState.profileId == pid) {
                            chatController.selectProfile(
                                profile = view.profile,
                                hostVerified = view.profile.pin != null,
                                workspace = PERSONAL_WORKSPACE,
                            )
                        }
                        if (::recoveryController.isInitialized && recoveryState.selectedStoreId == "$VPS_STORE_PREFIX$pid") {
                            refreshStoreConnectivityAndCandidates("$VPS_STORE_PREFIX$pid")
                        }
                    }

                    previous == ProfileConnectionState.CONNECTED && view.state == ProfileConnectionState.DISCONNECTED -> {
                        emitVerifiedActivityEvent(
                            profileId = pid,
                            runId = "ssh:$pid",
                            eventId = "ssh-dropped-${activitySeq.getAndIncrement()}",
                            status = AlertStatus.FAILED,
                            summaryKey = "ssh.connection.dropped",
                            notifySystem = view.problem != null,
                        )
                    }

                    view.state == ProfileConnectionState.HOST_CHANGED -> {
                        emitVerifiedActivityEvent(
                            profileId = pid,
                            runId = "ssh:$pid",
                            eventId = "ssh-hostkey-${activitySeq.getAndIncrement()}",
                            status = AlertStatus.FAILED,
                            summaryKey = "ssh.host_identity.changed",
                            notifySystem = true,
                        )
                    }
                }
            }
        }

        if (!appLocked && ::sshController.isInitialized && ::recoveryController.isInitialized) {
            if (activeHostProfileId == null || activeHostProfileId !in currentIds) {
                reconcileActiveHostAndSync()
            } else {
                syncRecoveryContext()
            }
        }
    }

    private fun onAgentStateObserved(nextAgentState: AgentScreenState) {
        val appLocked = (uiState ?: controller.state).let { it.locked || it.storageUnavailable }
        if (appLocked || !::alertController.isInitialized) return
        val pid = nextAgentState.profileId ?: return

        for (run in nextAgentState.agentWorkspace.runs) {
            if (run.identity.simulated) continue
            for (req in run.pendingRequests) {
                val key = "${run.identity.runId}:${req.requestId}:${req.revision}"
                if (observedAgentRequestKeys.add(key)) {
                    emitVerifiedActivityEvent(
                        profileId = pid,
                        runId = run.identity.runId,
                        eventId = "agent-req-${req.requestId}-${req.revision}",
                        status = AlertStatus.WAITING_INPUT,
                        summaryKey = "agent.input.requested",
                        notifySystem = true,
                    )
                }
            }
            if (run.fallbackReason != null && observedFallbackRuns.add(run.identity.runId)) {
                emitVerifiedActivityEvent(
                    profileId = pid,
                    runId = run.identity.runId,
                    eventId = "agent-fallback-${activitySeq.getAndIncrement()}",
                    status = AlertStatus.FAILED,
                    summaryKey = "agent.adapter.fallback",
                    notifySystem = true,
                )
            }
        }
    }

    private fun onChatStateObserved(nextChatState: ChatUiState) {
        val appLocked = (uiState ?: controller.state).let { it.locked || it.storageUnavailable }
        if (appLocked) return
        val pid = nextChatState.profileId

        if (pid != null && ::alertController.isInitialized) {
            for (msg in nextChatState.selectedMessages) {
                val unresolved = msg.unresolvedRecord ?: continue
                val key = "$pid:${unresolved.scope.conversationId}:${unresolved.message.messageId}"
                if (observedUnresolvedSaveKeys.add(key)) {
                    emitVerifiedActivityEvent(
                        profileId = pid,
                        runId = "chat:$pid",
                        eventId = "chat-unresolved-${activitySeq.getAndIncrement()}",
                        status = AlertStatus.FAILED,
                        summaryKey = "chat.save.unresolved",
                        notifySystem = true,
                    )
                }
            }
            if (nextChatState.lastNotice?.messageKey == "save_retried_ok") {
                val recKey = "recovered:$pid:${nextChatState.selectedConversationScope?.conversationId}:${nextChatState.selectedConversationRevision}"
                if (observedUnresolvedSaveKeys.add(recKey)) {
                    emitVerifiedActivityEvent(
                        profileId = pid,
                        runId = "chat:$pid",
                        eventId = "chat-recovered-${activitySeq.getAndIncrement()}",
                        status = AlertStatus.COMPLETED,
                        summaryKey = "chat.save.recovered",
                        notifySystem = false,
                    )
                }
            }
        }

        if (::recoveryController.isInitialized && !nextChatState.loadingConversations && !nextChatState.sendingMessage) {
            syncRecoveryContext()
        }
    }

    private fun emitVerifiedActivityEvent(
        profileId: String,
        runId: String,
        eventId: String,
        status: AlertStatus,
        summaryKey: String,
        notifySystem: Boolean,
    ) {
        if (!::alertController.isInitialized) return
        val safeProfileId = sanitizeAlertId(profileId, "default-profile")
        val safeRunId = sanitizeAlertId(runId, "run-1")
        val safeEventId = sanitizeAlertId(eventId, "evt-${activitySeq.getAndIncrement()}")
        val event = ActivityEvent(
            eventId = safeEventId,
            runId = safeRunId,
            profileId = safeProfileId,
            observedAtMs = System.currentTimeMillis(),
            status = status,
            summaryKey = summaryKey,
        )
        alertController.recordVerifiedEvent(
            context = applicationContext,
            event = event,
            locale = currentAlertLocale(),
            explicitPermissionOverride = if (notifySystem) null else false,
        )
    }

    private fun checkAlertFreshnessLive(event: ActivityEvent): AlertStatus? {
        val connected = sshController.activeConnection(event.profileId)?.active == true
        return when {
            event.runId.startsWith("ssh:") -> {
                val view = sshState.profiles.firstOrNull { sanitizeAlertId(it.profile.id, "") == event.profileId }
                when {
                    view == null -> null
                    view.state == ProfileConnectionState.CONNECTED -> AlertStatus.RESOLVED
                    view.state == ProfileConnectionState.HOST_CHANGED -> AlertStatus.FAILED
                    else -> event.status
                }
            }

            event.runId.startsWith("chat:") -> {
                val anyUnresolved = chatState.conversations.any {
                    sanitizeAlertId(it.scope.profileId, "") == event.profileId && it.hasUnresolvedSave
                }
                if (anyUnresolved) AlertStatus.FAILED else AlertStatus.RESOLVED
            }

            else -> {
                if (!connected) {
                    null
                } else {
                    val run = agentState.agentWorkspace.runs.firstOrNull {
                        !it.identity.simulated && sanitizeAlertId(it.identity.runId, "") == event.runId
                    }
                    when {
                        run == null -> null
                        run.pendingRequests.any { it.expiresAtMs > System.currentTimeMillis() } -> AlertStatus.WAITING_INPUT
                        !run.active || run.fallbackReason != null -> AlertStatus.FAILED
                        else -> AlertStatus.RESOLVED
                    }
                }
            }
        }
    }

    private fun syncRecoveryContext() {
        if (!::recoveryController.isInitialized || !::sshController.isInitialized) return
        val currentApp = uiState ?: controller.state
        if (currentApp.locked || currentApp.storageUnavailable) return

        val nowMs = System.currentTimeMillis()
        val profiles = sshState.profiles.map { it.profile }
        val stores = buildList {
            add(DEVICE_STORE_ID)
            profiles.forEach { p -> add("$VPS_STORE_PREFIX${p.id}") }
        }

        val allDeviceConversations = loadAllDeviceConversations(profiles)
        val portableDeviceThreads = allDeviceConversations.map { conv -> conv.toPortableThread() }
        val exportCandidates = portableDeviceThreads.map { thread ->
            ExportChatCandidate(thread = thread, historyMode = ChatHistoryMode.DEVICE_ONLY)
        }

        val deviceCandidates = allDeviceConversations.map { conv ->
            val key = "$DEVICE_STORE_ID:${conv.scope.conversationId}"
            candidateScopesByKey[key] = conv.scope
            conv.toRetentionCandidate(storeId = DEVICE_STORE_ID, nowMs = nowMs)
        }.distinctBy { it.conversationId }

        val vpsCandidates = cachedVpsCandidatesByStore.values.flatten()
        val allCandidates = deviceCandidates + vpsCandidates

        val portableSettings = PortableSettings(
            locale = currentApp.locale.name,
            appearance = "SYSTEM",
            sessionLayout = currentApp.sessionLayout.name,
            retentionLimits = listOf(recoveryState.policy.copy(autoCleanupEnabled = false)),
        ).sanitized()

        val backupStore = BackupDeviceStore(
            settings = portableSettings,
            sshProfiles = profiles,
            deviceChats = portableDeviceThreads,
            autoCleanupEnabled = false,
            deviceLockEnabled = currentApp.lockEnabled,
        )

        recoveryController.configureContext(
            principal = PERSONAL_PRINCIPAL,
            workspace = PERSONAL_WORKSPACE,
            stores = stores,
            store = backupStore,
            candidates = allCandidates,
            exportChats = exportCandidates,
        )

        val selectedStore = recoveryController.state.selectedStoreId
        val selectedStoreOnline = if (selectedStore.startsWith(VPS_STORE_PREFIX)) {
            val pid = selectedStore.removePrefix(VPS_STORE_PREFIX)
            sshController.activeConnection(pid)?.active == true
        } else {
            true
        }
        if (recoveryController.state.hostConnected != selectedStoreOnline) {
            recoveryController.setHostConnected(selectedStoreOnline)
        }
    }

    private fun refreshStoreConnectivityAndCandidates(storeId: String) {
        if (!storeId.startsWith(VPS_STORE_PREFIX)) {
            recoveryController.setHostConnected(true)
            syncRecoveryContext()
            return
        }
        ioExecutor.execute {
            refreshStoreConnectivityAndCandidatesBlocking(storeId)
        }
    }

    private fun refreshStoreConnectivityAndCandidatesBlocking(storeId: String) {
        if (!storeId.startsWith(VPS_STORE_PREFIX)) {
            recoveryController.setHostConnected(true)
            syncRecoveryContext()
            return
        }
        val profileId = storeId.removePrefix(VPS_STORE_PREFIX)
        val profile = sshState.profiles.firstOrNull { it.profile.id == profileId }?.profile
        val remoteExec = liveRemoteExecutorFor(profileId)
        if (profile == null || remoteExec == null) {
            cachedVpsCandidatesByStore.remove(storeId)
            recoveryController.setHostConnected(false)
            return
        }

        val vpsStore = VpsSqliteChatStore(
            executor = remoteExec,
            accessValidator = { _, _, workspace ->
                VpsAccessState(
                    hostVerified = profile.pin != null,
                    accountAuthorized = true,
                    revoked = false,
                    verifiedPrincipal = profile.target.account,
                    verifiedWorkspace = workspace,
                )
            },
        )
        val nowMs = System.currentTimeMillis()
        when (val listed = vpsStore.listConversations(profile.target.account, profile.id, PERSONAL_WORKSPACE)) {
            is StoreResult.Ok -> {
                val mapped = listed.value.map { conv ->
                    candidateScopesByKey["$storeId:${conv.scope.conversationId}"] = conv.scope
                    conv.toRetentionCandidate(storeId = storeId, nowMs = nowMs)
                }.distinctBy { it.conversationId }
                cachedVpsCandidatesByStore[storeId] = mapped
                recoveryController.setHostConnected(true)
                syncRecoveryContext()
            }
            else -> {
                cachedVpsCandidatesByStore.remove(storeId)
                recoveryController.setHostConnected(liveRemoteExecutorFor(profileId) != null)
            }
        }
    }

    private fun commitAndApplyValidatedRestore() {
        val outcome = recoveryController.commitRestore(userConfirmed = true)
        if (outcome !is RestoreCommitResult.Committed) return

        // 1. Apply restored portable settings (never enables auto-cleanup or disables device lock).
        if (outcome.appliedSettings) {
            val applied = outcome.store.settings
            if (applied != null) {
                AppLocale.entries.firstOrNull { it.name == applied.locale }?.let { nextLocale ->
                    controller.setLocale(nextLocale)
                }
                SessionLayout.entries.firstOrNull { it.name == applied.sessionLayout }?.let { nextLayout ->
                    controller.setSessionLayout(nextLayout)
                    terminalController.setLayout(nextLayout)
                }
            }
        }

        // 2. Import restored SSH profiles strictly inactive, unpinned (pin = null), and key-free (FR-043, SEC-019).
        if (outcome.addedProfiles.isNotEmpty()) {
            for (restored in outcome.addedProfiles) {
                val p = restored.profile
                sshController.addProfile(
                    label = p.label,
                    host = p.target.host,
                    portText = p.target.port.toString(),
                    account = p.target.account,
                    jumpProfileId = null,
                )
            }
            sshController.backToList()
        }

        // 3. Persist restored device-only Chat threads into encrypted device store.
        if (outcome.addedChats.isNotEmpty()) {
            val targetProfile = activeHostProfileId?.let { id ->
                sshState.profiles.firstOrNull { it.profile.id == id }?.profile
            } ?: sshState.profiles.firstOrNull()?.profile

            val targetPrincipal = targetProfile?.target?.account ?: LOCAL_FALLBACK_PRINCIPAL
            val targetProfileId = targetProfile?.id ?: LOCAL_FALLBACK_PROFILE_ID

            for (thread in outcome.addedChats) {
                persistRestoredDeviceThread(
                    thread = thread,
                    principal = targetPrincipal,
                    profileId = targetProfileId,
                )
            }
        }

        reconcileActiveHostAndSync()
        if (::chatController.isInitialized) {
            chatController.refreshConversations()
        }
    }

    private fun persistRestoredDeviceThread(
        thread: PortableChatThread,
        principal: String,
        profileId: String,
    ) {
        val scope = try {
            ChatScope(
                principal = principal,
                profileId = profileId,
                workspace = PERSONAL_WORKSPACE,
                storeKind = ChatStoreKind.DEVICE_ENCRYPTED,
                conversationId = thread.conversationId,
            )
        } catch (_: IllegalArgumentException) {
            return
        }

        if (thread.messages.isEmpty()) return
        var expectedRev = when (val existing = deviceChatStore.loadConversation(scope)) {
            is StoreResult.Ok -> existing.value?.revision ?: 0L
            else -> 0L
        }
        for (portableMsg in thread.messages) {
            val role = ChatRole.entries.firstOrNull { it.name == portableMsg.role } ?: ChatRole.USER
            val chatMsg = try {
                ChatMessage(
                    messageId = portableMsg.messageId,
                    role = role,
                    text = portableMsg.text,
                    saveState = if (portableMsg.complete) SaveState.SAVED else SaveState.INCOMPLETE_STREAM,
                    createdAtMs = portableMsg.recordedAtMs,
                    recordedAtMs = portableMsg.recordedAtMs,
                )
            } catch (_: IllegalArgumentException) {
                continue
            }
            val appended = deviceChatStore.appendMessage(
                scope = scope,
                expectedRevision = expectedRev,
                message = chatMsg,
                title = thread.title,
                modelRouteId = null,
                nowMs = maxOf(thread.updatedAtMs, portableMsg.recordedAtMs),
            )
            if (appended is StoreResult.Ok) {
                expectedRev = appended.value.revision
            } else {
                break
            }
        }
    }

    private fun migrateUnboundLocalDeviceChats(targetProfile: SshProfile) {
        val unbound = deviceChatStore.listConversations(
            principal = LOCAL_FALLBACK_PRINCIPAL,
            profileId = LOCAL_FALLBACK_PROFILE_ID,
            workspace = PERSONAL_WORKSPACE,
        )
        if (unbound !is StoreResult.Ok || unbound.value.isEmpty()) return

        for (conv in unbound.value) {
            val newScope = try {
                ChatScope(
                    principal = targetProfile.target.account,
                    profileId = targetProfile.id,
                    workspace = PERSONAL_WORKSPACE,
                    storeKind = ChatStoreKind.DEVICE_ENCRYPTED,
                    conversationId = conv.scope.conversationId,
                )
            } catch (_: IllegalArgumentException) {
                continue
            }
            var rev = 0L
            var migratedAll = true
            for (msg in conv.messages) {
                val res = deviceChatStore.appendMessage(
                    scope = newScope,
                    expectedRevision = rev,
                    message = msg,
                    title = conv.title,
                    modelRouteId = conv.modelRouteId,
                    nowMs = conv.updatedAtMs,
                )
                if (res is StoreResult.Ok) {
                    rev = res.value.revision
                } else {
                    migratedAll = false
                    break
                }
            }
            if (migratedAll) {
                deviceChatStore.deleteConversation(
                    scope = conv.scope,
                    expectedRevision = conv.revision,
                    authorized = true,
                )
            }
        }
    }

    private fun loadAllDeviceConversations(profiles: List<SshProfile>): List<ChatConversation> {
        val byConversationId = LinkedHashMap<String, ChatConversation>()
        for (profile in profiles) {
            val res = deviceChatStore.listConversations(
                principal = profile.target.account,
                profileId = profile.id,
                workspace = PERSONAL_WORKSPACE,
            )
            if (res is StoreResult.Ok) {
                res.value.forEach { conv ->
                    byConversationId.putIfAbsent(conv.scope.conversationId, conv)
                }
            }
        }
        val unbound = deviceChatStore.listConversations(
            principal = LOCAL_FALLBACK_PRINCIPAL,
            profileId = LOCAL_FALLBACK_PROFILE_ID,
            workspace = PERSONAL_WORKSPACE,
        )
        if (unbound is StoreResult.Ok) {
            unbound.value.forEach { conv ->
                byConversationId.putIfAbsent(conv.scope.conversationId, conv)
            }
        }
        return byConversationId.values.toList()
    }

    private fun findDeviceConversationScopeById(conversationId: String): ChatScope? {
        val profiles = sshState.profiles.map { it.profile }
        return loadAllDeviceConversations(profiles)
            .firstOrNull { it.scope.conversationId == conversationId }
            ?.scope
    }

    private fun ChatConversation.toPortableThread(): PortableChatThread {
        val safeTitle = title
            .filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }
            .trim()
            .take(128)
            .ifEmpty { "Chat" }
        val portableMessages = messages.map { msg ->
            PortableChatMessage(
                messageId = msg.messageId.take(128),
                role = msg.role.name,
                text = msg.text.take(PortableChatMessage.MAX_MESSAGE_TEXT_CHARS),
                recordedAtMs = (msg.recordedAtMs ?: msg.createdAtMs).coerceAtLeast(0L),
                complete = msg.saveState == SaveState.SAVED,
            )
        }
        return PortableChatThread(
            conversationId = scope.conversationId.take(128),
            title = safeTitle,
            updatedAtMs = updatedAtMs.coerceAtLeast(0L),
            messages = portableMessages,
        )
    }

    private fun ChatConversation.toRetentionCandidate(
        storeId: String,
        nowMs: Long,
    ): RetentionCandidate {
        val estimatedBytes = (
            title.toByteArray(Charsets.UTF_8).size.toLong() +
                messages.sumOf { it.text.toByteArray(Charsets.UTF_8).size.toLong() + 64L }
            ).coerceAtLeast(1L)
        val hasDraft = !chatState.draftByConversation[scope.conversationId].isNullOrBlank()
        val hasUnresolved = chatState.conversations.any {
            it.scope == scope && it.hasUnresolvedSave
        }
        val isCurrentlySelected = chatState.selectedConversationScope == scope
        val isProtectedActive = isCurrentlySelected || hasDraft || hasUnresolved

        return RetentionCandidate(
            conversationId = scope.conversationId,
            revision = revision.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt(),
            byteSize = estimatedBytes,
            lastUpdatedMs = updatedAtMs.coerceIn(0L, nowMs),
            active = isProtectedActive,
            principal = PERSONAL_PRINCIPAL,
            workspace = PERSONAL_WORKSPACE,
            storeId = storeId,
            isTemporary = scope.storeKind == ChatStoreKind.VOLATILE,
        )
    }

    private fun requestNotificationsPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            runCatching {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                }
                startActivity(intent)
            }
            alertController.refreshPermissionState(applicationContext)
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

    private fun currentAlertLocale(): AlertLocale {
        val currentLocale = (uiState ?: controller.state).locale
        return if (resolveIndonesian(currentLocale)) AlertLocale.ID else AlertLocale.EN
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

    private fun sanitizeAlertId(raw: String, fallback: String): String {
        val cleaned = raw
            .map { ch ->
                if (ch.isLetterOrDigit() || ch == '_' || ch == '.' || ch == ':' || ch == '-') ch else '_'
            }
            .joinToString("")
            .take(128)
        return cleaned.ifEmpty { fallback }
    }

    private companion object {
        const val PRACTICE_TOTAL_STEPS = 3
        const val DEVICE_STORE_ID = "device-store"
        const val VPS_STORE_PREFIX = "vps:"
        const val PERSONAL_PRINCIPAL = "personal-owner"
        const val PERSONAL_WORKSPACE = "personal"
        const val LOCAL_FALLBACK_PRINCIPAL = "local-owner"
        const val LOCAL_FALLBACK_PROFILE_ID = "local-device"

        // Static Python 3 Telegram sender command using double quotes only (zero shell interpolation,
        // zero single quotes, bot token read exclusively from 0600 ~/.config/mythen/telegram.json on VPS).
        val VPS_TELEGRAM_DISPATCH_CMD: String = buildString {
            append("python3 -c '")
            append(
                """
import json, os, stat, sys, urllib.error, urllib.request
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        raise ValueError("redirect_blocked")
def main():
    p = os.path.expanduser("~/.config/mythen/telegram.json")
    st = os.lstat(p)
    if stat.S_ISLNK(st.st_mode) or not stat.S_ISREG(st.st_mode):
        sys.stdout.write("failed\n")
        return 1
    if st.st_uid != os.getuid() or (st.st_mode & 0o077) != 0:
        sys.stdout.write("failed\n")
        return 1
    with open(p, "r", encoding="utf-8") as fh:
        cfg = json.load(fh)
    token = cfg.get("bot_token", "")
    if not isinstance(token, str) or ":" not in token:
        sys.stdout.write("failed\n")
        return 1
    raw = sys.stdin.buffer.read(4097)
    if not raw or len(raw) > 4096:
        sys.stdout.write("failed\n")
        return 1
    inp = json.loads(raw.decode("utf-8"))
    rid = inp.get("recipient_id", 0)
    txt = inp.get("text", "")
    cfg_rid = cfg.get("recipient_id")
    if isinstance(rid, bool) or not isinstance(rid, int) or rid <= 0:
        sys.stdout.write("failed\n")
        return 1
    if cfg_rid is not None and cfg_rid != rid:
        sys.stdout.write("failed\n")
        return 1
    if not isinstance(txt, str) or not txt or len(txt) > 512:
        sys.stdout.write("failed\n")
        return 1
    body = json.dumps({"chat_id": rid, "text": txt, "allow_paid_broadcast": False, "disable_web_page_preview": True}).encode("utf-8")
    req = urllib.request.Request("https://api.telegram.org/bot" + token + "/sendMessage", data=body, headers={"Content-Type": "application/json"}, method="POST")
    opener = urllib.request.build_opener(NoRedirect())
    try:
        with opener.open(req, timeout=10) as resp:
            if 200 <= resp.status < 300:
                sys.stdout.write("accepted\n")
                return 0
            sys.stdout.write("failed\n")
            return 1
    except urllib.error.HTTPError as exc:
        if exc.code == 429:
            sys.stdout.write("rate_limited\n")
            return 1
        sys.stdout.write("failed\n")
        return 1
    except Exception:
        sys.stdout.write("timeout_uncertain\n")
        return 1
raise SystemExit(main())
""".trimIndent(),
            )
            append("'")
        }
    }
}
