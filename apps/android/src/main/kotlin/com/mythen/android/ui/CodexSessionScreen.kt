package com.mythen.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.mythen.core.agent.CodexPhase
import com.mythen.core.agent.CodexTurn
import com.mythen.core.agent.CodexView
import com.mythen.core.ssh.SshConnection
import com.mythen.core.ssh.SshProfile
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.concurrent.thread

@Composable
internal fun CodexSessionScreen(
    profile: SshProfile,
    owner: LifecycleOwner,
    id: Boolean,
    connection: SshConnection?,
    isCurrent: () -> Boolean,
    onBack: () -> Unit,
) {
    fun t(en: String, indonesian: String) = if (id) indonesian else en
    val target = profile.target
    val destination = "${target.account}@${target.host}:${target.port}"
    val scope = rememberCoroutineScope()
    val authorized = remember { AtomicBoolean(true) }
    var turn by remember { mutableStateOf<CodexTurn?>(null) }
    var state by remember { mutableStateOf<CodexView?>(null) }
    var project by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf(true) }
    var confirmExit by remember { mutableStateOf(false) }
    val live = state?.phase in setOf(CodexPhase.SUBMITTED, CodexPhase.RUNNING, CodexPhase.REVIEW,
        CodexPhase.SENT, CodexPhase.RESOLVED)

    fun leave() {
        if (!authorized.getAndSet(false)) return
        prompt = ""
        val previous = turn
        if (previous != null) thread(isDaemon = true) { previous.close() }
    }

    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                leave()
                onBack()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            leave()
        }
    }

    fun back() {
        if (live) confirmExit = true else { leave(); onBack() }
    }
    BackHandler { back() }
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text(t("Disconnect Codex?", "Putuskan Codex?")) },
            text = { Text(t("Remote work may continue. Check the VPS before retrying.",
                "Pekerjaan di VPS mungkin berlanjut. Periksa VPS sebelum mencoba lagi.")) },
            confirmButton = { TextButton(onClick = { leave(); onBack() }) { Text(t("Disconnect", "Putuskan")) } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text(t("Stay", "Tetap di sini")) } },
        )
    }
    val snapshot = state
    val start = snapshot?.phase == CodexPhase.STARTING
    LaunchedEffect(start) {
        if (start) {
            delay(30_000)
            if (state?.phase == CodexPhase.STARTING) {
                leave()
                state = CodexView(CodexPhase.FAILED)
            }
        }
    }

    MythenScaffold(
        title = t("Supervise Codex", "Awasi Codex"),
        onBack = ::back,
        backLabel = t("Back", "Kembali"),
        showDivider = true,
    ) {
        Text(destination, style = MaterialTheme.typography.titleMedium)
        if (connection == null || profile.pin == null) {
            Text(t("Reconnect to this VPS first.", "Hubungkan kembali VPS ini terlebih dahulu."))
            return@MythenScaffold
        }
        if (snapshot == null) {
            Text(t("Start a temporary Codex CLI 0.172.0 session on this VPS. It uses the account configured there. Check your project and trust its configuration before starting.",
                "Mulai sesi sementara Codex CLI 0.172.0 di VPS ini dengan akun yang sudah dikonfigurasi. Pastikan proyek dan konfigurasinya tepercaya."))
            OutlinedTextField(value = project, onValueChange = { project = it.take(1024) },
                label = { Text(t("Absolute project path", "Lokasi lengkap proyek")) },
                placeholder = { Text("/home/user/project") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text(t("Read-only sandbox. Codex may run trusted commands. Choose how to handle requests for extra access.",
                "Mode baca saja. Codex dapat menjalankan perintah tepercaya. Pilih cara menangani permintaan akses tambahan."))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf(t("Ask me", "Tanya saya"), t("Never escalate", "Tanpa eskalasi")).forEachIndexed { index, title ->
                    SegmentedButton(
                        selected = ask == (index == 0),
                        onClick = { ask = index == 0 },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                    ) { Text(title) }
                }
            }
            Text(t("One turn only. Leaving this screen or backgrounding Mythen disconnects supervision. Check the VPS before repeating any work.",
                "Hanya satu giliran. Pengawasan terputus saat Anda keluar dari layar atau meninggalkan Mythen. Periksa VPS sebelum mengulangi pekerjaan."))
            PrimaryButton(
                text = t("Start and check configuration", "Mulai dan periksa konfigurasi"),
                enabled = project.startsWith("/") && project != "/" && ".." !in project.split('/') && project.isNotBlank(),
                onClick = {
                    if (state != null || !authorized.get() || !isCurrent()) return@PrimaryButton
                    val path = project
                    val askFirst = ask
                    state = CodexView()
                    scope.launch(Dispatchers.IO) {
                        try {
                            if (!authorized.get() || !isCurrent()) return@launch
                            val channel = connection.openCodexChannel()
                            val worker = CodexTurn(channel, path, askFirst,
                                current = { authorized.get() && isCurrent() },
                                publish = { next -> if (authorized.get()) state = next })
                            turn = worker
                            if (authorized.get() && isCurrent()) worker.run() else worker.close()
                        } catch (_: Exception) {
                            if (authorized.get()) state = CodexView(CodexPhase.FAILED)
                        }
                    }
                },
            )
        } else {
            if (snapshot.model.isNotEmpty()) {
                Text("${snapshot.provider} · ${snapshot.model}\n${snapshot.project}")
            }
            val status = when (snapshot.phase) {
                CodexPhase.STARTING -> t("Checking Codex…", "Memeriksa Codex…")
                CodexPhase.READY -> t("The provider above receives your prompt and project context. Charges may apply.",
                    "Penyedia di atas menerima instruksi dan konteks proyek Anda. Biaya mungkin berlaku.")
                CodexPhase.SUBMITTED -> t("Waiting for the turn…", "Menunggu giliran…")
                CodexPhase.RUNNING -> t("Codex is working…", "Codex sedang bekerja…")
                CodexPhase.REVIEW -> t("Review the exact command", "Tinjau perintah lengkap")
                CodexPhase.SENT -> t("Decision sent. Waiting for confirmation.", "Keputusan dikirim. Menunggu konfirmasi.")
                CodexPhase.RESOLVED -> t("Request resolved. Waiting for the result.", "Permintaan ditangani. Menunggu hasil.")
                CodexPhase.FINISHED -> t("Turn completed", "Giliran selesai")
                CodexPhase.INTERRUPTED -> t("Turn interrupted", "Giliran terputus")
                CodexPhase.FAILED -> t("Could not complete this session. Check the CLI version, path, sign-in and policy in Terminal.",
                    "Sesi gagal. Periksa versi CLI, lokasi, login, dan kebijakan melalui Terminal.")
                CodexPhase.UNKNOWN -> t("Outcome unknown. Check the VPS. Nothing was replayed.",
                    "Hasil belum pasti. Periksa VPS. Tidak ada pengiriman ulang.")
            }
            Text(status, style = MaterialTheme.typography.titleSmall)
            if (snapshot.phase == CodexPhase.READY) {
                OutlinedTextField(value = prompt, onValueChange = { prompt = it.take(8192) },
                    label = { Text(t("Task", "Tugas")) }, minLines = 3, modifier = Modifier.fillMaxWidth())
                PrimaryButton(text = t("Send this task", "Kirim tugas ini"), enabled = prompt.isNotBlank(), onClick = {
                    val text = prompt
                    prompt = ""
                    scope.launch(Dispatchers.IO) { turn?.submit(text) }
                })
            }
            snapshot.review?.let { request ->
                var remaining by remember(request) { mutableLongStateOf(60L) }
                LaunchedEffect(request) {
                    do {
                        remaining = ((request.expiresAt - System.nanoTime() / 1_000_000L + 999) / 1000).coerceAtLeast(0)
                        if (remaining > 0) delay(250)
                    } while (remaining > 0)
                    if (state?.review === request) {
                        leave()
                        state = snapshot.copy(phase = CodexPhase.UNKNOWN, review = null)
                    }
                }
                SurfaceCard {
                    Text(t("This may run outside the sandbox with the VPS account's permissions. Only approve a command you understand.",
                        "Perintah dapat berjalan di luar batas mode baca dengan izin akun VPS. Setujui hanya jika Anda memahami dampaknya."))
                    Text(request.command, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                    Text(t("Expires in $remaining s", "Kedaluwarsa dalam $remaining dtk"))
                    PrimaryButton(text = t("Decline", "Tolak"), enabled = remaining > 0,
                        onClick = { scope.launch(Dispatchers.IO) { turn?.decide(request, false) } })
                    SecondaryTonalButton(text = t("Allow once", "Izinkan sekali"), enabled = remaining > 0,
                        onClick = { scope.launch(Dispatchers.IO) { turn?.decide(request, true) } })
                }
            }
            snapshot.lastCommandStatus?.let { Text(t("Command result", "Hasil perintah") + " · " + it) }
            if (snapshot.message.isNotBlank()) Text(snapshot.message)
            if (live) SecondaryTonalButton(text = t("Disconnect", "Putuskan"), onClick = ::back)
        }
    }
}
