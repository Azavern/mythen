package com.mythen.android

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.mythen.android.recovery.ArchivePasswordDialog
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
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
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
    private var codexTarget by mutableStateOf<SshProfile?>(null)
    private var showAgentSupervision by mutableStateOf(false)
    private var showChatProviders by mutableStateOf(false)
    private var showBackupRestore by mutableStateOf(false)
    private var showNotificationsScreen by mutableStateOf(false)
    private var returnToOnboarding by mutableStateOf(false)
    private var clipboardEmptyNotice by mutableStateOf(false)
    private var deviceSecure by mutableStateOf(false)

    private var pendingKeyPickerProfileId: String? = null
    private var pendingKeyPickerRemember: Boolean = true
    private data class ArchiveRequest(val uri: Uri, val export: Boolean)
    private var archiveRequest by mutableStateOf<ArchiveRequest?>(null)
    private var pendingTelegramScriptText: String? = null
    @Volatile private var didEnterBackground = false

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
        archiveRequest = uri?.takeIf { it.scheme == "content" && showBackupRestore }
            ?.let { ArchiveRequest(it, export = true) }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        archiveRequest = uri?.takeIf { it.scheme == "content" && showBackupRestore }
            ?.let { ArchiveRequest(it, export = false) }
    }

    private val exportTelegramScriptLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/x-python"),
    ) { uri ->
        val script = pendingTelegramScriptText
        pendingTelegramScriptText = null
        if (uri?.scheme == "content" && script != null && !controller.state.locked) {
            ioExecutor.execute {
                runCatching {
                    contentResolver.openOutputStream(uri, "wt")?.use { out ->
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

        // SEC-005: Always enforce FLAG_SECURE in release builds; allow screencap in debuggable builds for QA verification.
        val isDebuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebuggable) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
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
            sharedDeviceStore = deviceChatStore,
            onStateChanged = { nextChatState ->
                chatState = nextChatState
                onChatStateObserved(nextChatState)
            },
        )
        chatState = chatController.state

        recoveryController = AndroidRecoveryController(
            policyPreferences = getSharedPreferences("mythen.retention.v1", MODE_PRIVATE),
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
            connectionProvider = { id -> if (canUseLiveConnection()) sshController.activeConnection(id) else null },
        )
        alertController.refreshPermissionState(applicationContext)
        alertState = alertController.state

        sshController.onProfileDisconnected = { profileId ->
            terminalController.onProfileDisconnected(profileId)
            if (::agentController.isInitialized) {
                agentController.onProfileDisconnected(profileId)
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
            val showBottomNavigationBar = !isLockedView && !isOnboardingView && !isPracticeView && !isTerminalView && codexTarget == null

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

                        codexTarget != null -> {
                            val target = requireNotNull(codexTarget)
                            androidx.compose.runtime.key(target.id) {
                                val conn = sshController.activeConnection(target.id)
                                com.mythen.android.ui.CodexSessionScreen(
                                    profile = target,
                                    owner = this@MainActivity,
                                    id = useIndonesian,
                                    connection = conn,
                                    isCurrent = {
                                        canUseLiveConnection() && codexTarget === target &&
                                            activeHostProfileId == target.id && conn != null &&
                                            sshController.activeConnection(target.id) === conn
                                    },
                                    onBack = { codexTarget = null },
                                )
                            }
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
                            androidx.compose.runtime.CompositionLocalProvider(
                                com.mythen.android.ui.LocalBottomOverlayPadding provides if (showBottomNavigationBar) 88.dp else 0.dp,
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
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
                                                        onBack = null,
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
                                                        onOpenCodex = {
                                                            if (activeHostProfileId == activeHostProfile.id &&
                                                                sshController.activeConnection(activeHostProfile.id) != null &&
                                                                sshState.profiles.any { it.profile == activeHostProfile }
                                                            ) codexTarget = activeHostProfile
                                                        },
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
                                                        onSwitchServer = if (workspaceServers.size > 1) {
                                                            { showHostPickerForTab = MainNavTab.AGENTS }
                                                        } else null,
                                                        onOpenSessions = { selectedTab = MainNavTab.SESSIONS },
                                                        showPracticeDiagnostics = false,
                                                    )
                                                }
                                            }
                                        }

                                        MainNavTab.CHAT -> {
                                            when {
                                                activeHostProfile == null && chatState.conversations.none { it.scope.profileId == LOCAL_FALLBACK_PROFILE_ID } -> {
                                                    HostRequiredEmptyScreen(
                                                        title = strings.tabChat,
                                                        strings = strings,
                                                        onAddServer = jumpToAddServer,
                                                        onTrySimulation = startReplayWalkthrough,
                                                    )
                                                }

                                                activeHostProfile != null && showHostPickerForTab == MainNavTab.CHAT && workspaceServers.size > 1 -> {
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
                                                    val displayedChat = chatState
                                                    ChatScreen(
                                                        state = displayedChat,
                                                        isIndonesian = useIndonesian,
                                                        onBack = null,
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
                                                        onLoadVpsHistory = { chatController.loadVpsHistory(displayedChat.historyRequest) },
                                                        onCloseConversation = { scope -> chatController.closeConversation(scope) },
                                                        onSendMessage = {
                                                            chatController.sendMessage(
                                                                expectedScope = displayedChat.selectedConversationScope,
                                                                expectedRouteId = displayedChat.selectedRouteId,
                                                            )
                                                        },
                                                        onRetrySave = { convId, msgId ->
                                                            chatController.retrySave(convId, msgId)
                                                        },
                                                        onSwitchServer = if (workspaceServers.size > 1) {
                                                            { showHostPickerForTab = MainNavTab.CHAT }
                                                        } else null,
                                                        onOpenSessions = { selectedTab = MainNavTab.SESSIONS },
                                                    )
                                                }
                                            }
                                        }

                                        MainNavTab.ACTIVITY -> {
                                            when {
                                                showNotificationsScreen -> {
                                                    NotificationSettings(useIndonesian)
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
                                                        onBack = null,
                                                        onOpenAlert = { eventId ->
                                                            alertController.openAlert(eventId) { event ->
                                                                checkAlertFreshnessLive(event)
                                                            }
                                                        },
                                                        onCloseAlert = { alertController.closeOpenedAlert() },
                                                        onOpenNotifications = { showNotificationsScreen = true },
                                                        onSwitchServer = if (workspaceServers.size > 1) {
                                                            { showHostPickerForTab = MainNavTab.ACTIVITY }
                                                        } else null,
                                                    )
                                                }
                                            }
                                        }

                                        MainNavTab.SETTINGS -> {
                                            when {
                                                showBackupRestore -> {
                                                    archiveRequest?.let { request ->
                                                        ArchivePasswordDialog(
                                                            isIndonesian = useIndonesian,
                                                            exporting = request.export,
                                                            onDismiss = { archiveRequest = null },
                                                            onConfirm = { chars ->
                                                                if (archiveRequest !== request || appIsLocked()) {
                                                                    chars.fill(0.toChar())
                                                                } else {
                                                                    archiveRequest = null
                                                                    syncRecoveryContext()
                                                                    if (request.export) {
                                                                        recoveryController.exportBackupToUri(contentResolver, request.uri, chars)
                                                                    } else {
                                                                        recoveryController.previewRestoreFromUri(contentResolver, request.uri, chars)
                                                                    }
                                                                }
                                                            },
                                                        )
                                                    }
                                                    BackupRestoreScreen(
                                                        state = recoveryState,
                                                        isIndonesian = useIndonesian,
                                                        onBack = { showBackupRestore = false },
                                                        onToggleExportCategory = { cat ->
                                                            recoveryController.toggleExportCategory(cat)
                                                        },
                                                        onRequestExportSaf = {
                                                            exportBackupLauncher.launch("mythen-backup.mythenbak")
                                                        },
                                                        onSelectConflictPolicy = { policy ->
                                                            recoveryController.setConflictPolicy(policy)
                                                        },
                                                        onRequestImportSaf = {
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
                                                    NotificationSettings(useIndonesian)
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
                                                            val friendlyStoreNames = buildMap {
                                                                put(DEVICE_STORE_ID, if (useIndonesian) "Perangkat ini" else "This device")
                                                                sshState.profiles.forEach { p ->
                                                                    put("$VPS_STORE_PREFIX${p.profile.id}", p.profile.label)
                                                                }
                                                            }
                                                            RetentionCleanupSection(
                                                                state = recoveryState,
                                                                isIndonesian = useIndonesian,
                                                                storeDisplayNames = friendlyStoreNames,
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
                                                                onRunAutoCleanup = {
                                                                    val storeId = recoveryState.selectedStoreId
                                                                    ioExecutor.execute {
                                                                        refreshStoreConnectivityAndCandidatesBlocking(storeId)
                                                                        val outcome = recoveryController.runAutomaticCleanup()
                                                                        if (outcome != null && outcome.confirmedCount > 0) {
                                                                            chatController.refreshConversations()
                                                                            syncRecoveryContext()
                                                                        }
                                                                    }
                                                                },
                                                                onPreviewCleanup = {
                                                                    val storeId = recoveryState.selectedStoreId
                                                                    ioExecutor.execute {
                                                                        refreshStoreConnectivityAndCandidatesBlocking(storeId)
                                                                        recoveryController.previewCleanup()
                                                                    }
                                                                },
                                                                onConfirmCleanup = confirm@{
                                                                    val expectedToken = recoveryState.cleanupPreview?.tokenId ?: return@confirm
                                                                    ioExecutor.execute {
                                                                        val outcome = recoveryController.commitCleanupBatch(userConfirmedBatch = true, expectedTokenId = expectedToken)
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
                                        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter),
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
        codexTarget = null
        archiveRequest = null
        if (::alertController.isInitialized) alertController.onLockOrBackground()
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

    private fun canUseLiveConnection(): Boolean {
        val current = uiState ?: return false
        return !didEnterBackground && !current.locked && !current.storageUnavailable && !isDestroyed
    }

    private fun liveRemoteExecutorFor(profileId: String): RemoteCommandExecutor? {
        if (!::sshController.isInitialized) return null
        val liveNow = sshController.activeConnection(profileId) ?: return null
        if (!liveNow.active) return null
        return RemoteCommandExecutor { command, stdin, timeoutMs, maxOutputBytes ->
            val active = sshController.activeConnection(profileId)
                ?: throw IllegalStateException("vps_offline")
            if (active !== liveNow || !active.active || !canUseLiveConnection()) {
                throw IllegalStateException("vps_offline")
            }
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
            val boundScopes = candidateScopesByKey.toMap()
            return CleanupDeleteExecutor { expected, _, _, storeId, _ ->
                val scope = boundScopes["$storeId:${expected.conversationId}"]
                    ?.takeIf { it != chatState.selectedConversationScope && chatState.draftByConversation[it.conversationId].isNullOrBlank() }
                    ?: return@CleanupDeleteExecutor DeletionOutcome.RETAINED_CHANGED
                when (
                    val deleted = deviceChatStore.deleteConversation(
                        scope = scope,
                        expectedRevision = expected.revision.toLong(),
                        authorized = true,
                    )
                ) {
                    is StoreResult.Ok -> if (deleted.value) DeletionOutcome.CONFIRMED else DeletionOutcome.RETAINED_CHANGED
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
            val remoteExecutor = cleanupExecutors[targetStoreId] ?: return null
            val vpsStore = VpsSqliteChatStore(
                verifiedProfile = profile,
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
                if (cleanupExecutors[targetStoreId] !== remoteExecutor || liveRemoteExecutorFor(profileId) == null) {
                    return@CleanupDeleteExecutor DeletionOutcome.UNKNOWN_INTERRUPTED
                }
                val scope = ChatScope(
                    principal = profile.target.account,
                    profileId = profile.id,
                    workspace = PERSONAL_WORKSPACE,
                    storeKind = ChatStoreKind.VPS_SQLITE,
                    conversationId = expected.conversationId,
                )
                if (chatState.selectedConversationScope == scope || !chatState.draftByConversation[scope.conversationId].isNullOrBlank()) return@CleanupDeleteExecutor DeletionOutcome.RETAINED_CHANGED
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

    @androidx.compose.runtime.Composable
    private fun NotificationSettings(useIndonesian: Boolean) {
        val target = sshState.profiles.firstOrNull { it.profile.id == alertState.profileId }?.profile?.target
        NotificationsTelegramScreen(
            state = alertState,
            isIndonesian = useIndonesian,
            serverLabel = target?.let { "${it.account}@${it.host}:${it.port}" }.orEmpty(),
            onBack = { showNotificationsScreen = false },
            onRequestAndroidPermission = { requestNotificationsPermission() },
            onToggleDeviceAlerts = { alertController.setDeviceAlertsEnabled(it) },
            onCheckSender = { alertController.checkSender() },
            onStartChallenge = { id, type -> alertController.startPairingChallenge(id, type) },
            onVerifyChallenge = { challengeId -> alertController.verifyChallengeResponse(challengeId) },
            onSendApprovedTest = { alertController.sendApprovedTest(it, currentAlertLocale()) },
            onConfirmReceipt = { alertController.confirmReceiptInApp(it) },
            onToggleEventType = { alertController.toggleEventType(it) },
            onEnableRoutineAlerts = { alertController.enableRoutineAlerts() },
            onCancelPairing = { alertController.cancelPairing() },
            onDisableOnline = {
                alertController.disableTelegram(vpsOnline = true, vpsAcknowledged = false)
            },
            onDisableOffline = { alertController.disableTelegram(vpsOnline = false, vpsAcknowledged = false) },
            onAcknowledgeDeactivation = { alertController.checkDisabled() },
            onExportSenderScript = { consent ->
                alertController.exportSenderScript(explicitConsent = consent) { script ->
                    pendingTelegramScriptText = script
                    exportTelegramScriptLauncher.launch("mythen_telegram_sender.py")
                }
            },
        )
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
            val needSelect = !chatController.matchesProfile(profile) ||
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
            if (::chatController.isInitialized) chatController.refreshConversations()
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
                            recoveryController.setHostConnected(true)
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

    private val cleanupExecutors = ConcurrentHashMap<String, RemoteCommandExecutor>()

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

        val allDeviceConversations = loadAllDeviceConversations(profiles) ?: run {
            recoveryController.invalidateUnavailableStore()
            return
        }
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
            retentionLimits = recoveryController.portableLimits(stores),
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
        val connection = sshController.activeConnection(profileId)
        cleanupExecutors.remove(storeId)
        if (profile?.pin == null || connection == null) {
            cachedVpsCandidatesByStore.remove(storeId)
            recoveryController.setHostConnected(false)
            return
        }

        val remoteExec = RemoteCommandExecutor { command, stdin, timeoutMs, maxOutputBytes ->
            check(canUseLiveConnection() && sshController.activeConnection(profileId) === connection)
            val result = connection.execCommand(
                command = command, stdin = stdin, timeoutMs = timeoutMs, maxOutputBytes = maxOutputBytes,
            )
            RemoteExecOutput(
                exitCode = result.exitCode, stdout = result.stdout, stderr = result.stderr, truncated = result.truncated,
            )
        }
        val vpsStore = VpsSqliteChatStore(
            verifiedProfile = profile,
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
                if (recoveryController.state.selectedStoreId != storeId ||
                    sshController.activeConnection(profileId) !== connection
                ) return
                cleanupExecutors[storeId] = remoteExec
                cachedVpsCandidatesByStore[storeId] = mapped
                recoveryController.setHostConnected(true)
                syncRecoveryContext()
            }
            else -> {
                cachedVpsCandidatesByStore.remove(storeId)
                if (recoveryController.state.selectedStoreId == storeId) recoveryController.setHostConnected(false)
            }
        }
    }

    private fun commitAndApplyValidatedRestore() {
        val previousLocale = controller.state.locale
        val previousLayout = controller.state.sessionLayout
        recoveryController.commitRestore(userConfirmed = true) { outcome ->
            // Validate every thread before writing anything. Never bind a portable thread to
            // the selected VPS or reuse a device key alias supplied by an archive.
            val threads = try {
                outcome.addedChats.map { thread ->
                    val messages = thread.messages.map { item ->
                        ChatMessage(
                            messageId = item.messageId,
                            role = ChatRole.valueOf(item.role),
                            text = item.text,
                            saveState = if (item.complete) SaveState.SAVED else SaveState.INCOMPLETE_STREAM,
                            createdAtMs = item.recordedAtMs,
                            recordedAtMs = item.recordedAtMs,
                        )
                    }
                    ChatConversation(
                        scope = ChatScope(
                            principal = LOCAL_FALLBACK_PRINCIPAL,
                            profileId = LOCAL_FALLBACK_PROFILE_ID,
                            workspace = PERSONAL_WORKSPACE,
                            storeKind = ChatStoreKind.DEVICE_ENCRYPTED,
                            conversationId = thread.conversationId,
                        ),
                        title = thread.title,
                        revision = maxOf(1L, messages.size.toLong()),
                        createdAtMs = minOf(thread.updatedAtMs, messages.minOfOrNull { it.createdAtMs } ?: thread.updatedAtMs),
                        updatedAtMs = thread.updatedAtMs,
                        messages = messages,
                        active = false,
                    )
                }
            } catch (_: Exception) {
                return@commitRestore false
            }

            // Pre-validate settings enums before mutating any persistent store.
            val settings = outcome.store.settings
            val nextLocaleAndLayout = if (outcome.appliedSettings && settings != null) {
                try {
                    AppLocale.valueOf(settings.locale) to SessionLayout.valueOf(settings.sessionLayout)
                } catch (_: Exception) {
                    return@commitRestore false
                }
            } else {
                null
            }

            val addedScopes = threads.mapTo(mutableSetOf()) { it.scope }
            if (threads.isNotEmpty() && deviceChatStore.importDeviceThreads(threads) !is StoreResult.Ok) {
                return@commitRestore false
            }

            val addedProfileIds = sshController.importInactiveProfilesReturningIds(
                outcome.addedProfiles.map { it.profile },
            )
            if (addedProfileIds == null) {
                deviceChatStore.removeImportedThreads(addedScopes)
                return@commitRestore false
            }

            if (nextLocaleAndLayout != null) {
                val (locale, layout) = nextLocaleAndLayout
                val applied = try {
                    controller.setLocale(locale)
                    controller.setSessionLayout(layout)
                    terminalController.setLayout(layout)
                    !controller.state.storageUnavailable
                } catch (_: Exception) {
                    false
                }
                if (!applied) {
                    runCatching {
                        controller.setLocale(previousLocale)
                        controller.setSessionLayout(previousLayout)
                        terminalController.setLayout(previousLayout)
                    }
                    sshController.rollbackImportedProfiles(addedProfileIds.toSet())
                    deviceChatStore.removeImportedThreads(addedScopes)
                    return@commitRestore false
                }
            }
            true
        } ?: return
        syncRecoveryContext()
        if (::chatController.isInitialized) chatController.refreshConversations()
    }

    private fun loadAllDeviceConversations(profiles: List<SshProfile>): List<ChatConversation>? {
        val all = mutableListOf<ChatConversation>()
        val scopes = profiles.map { it.target.account to it.id } + (LOCAL_FALLBACK_PRINCIPAL to LOCAL_FALLBACK_PROFILE_ID)
        for ((principal, profileId) in scopes) {
            val result = deviceChatStore.listConversations(principal, profileId, PERSONAL_WORKSPACE)
            if (result !is StoreResult.Ok) return null
            all.addAll(result.value)
        }
        // Refuse incomplete archives and ambiguous deletion when v1 cannot represent a thread.
        if (all.distinctBy { it.scope.conversationId }.size != all.size ||
            all.any { thread ->
                thread.scope.conversationId.length > 128 ||
                    thread.messages.any { it.messageId.length > 128 || it.text.length > PortableChatMessage.MAX_MESSAGE_TEXT_CHARS }
            }
        ) return null
        return all
    }

    private fun ChatConversation.toPortableThread(): PortableChatThread {
        val safeTitle = title
            .filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }
            .trim()
            .take(128)
            .ifEmpty { "Chat" }
        val portableMessages = messages.map { msg ->
            PortableChatMessage(
                messageId = msg.messageId,
                role = msg.role.name,
                text = msg.text,
                recordedAtMs = (msg.recordedAtMs ?: msg.createdAtMs).coerceAtLeast(0L),
                complete = msg.saveState == SaveState.SAVED,
            )
        }
        return PortableChatThread(
            conversationId = scope.conversationId,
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
        val isProtectedActive = active || isCurrentlySelected || hasDraft || hasUnresolved || revision !in 1L..Int.MAX_VALUE.toLong()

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
            // Return to the lock screen after setup. Successful device authentication is still required.
            runCatching { startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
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

    }
}
