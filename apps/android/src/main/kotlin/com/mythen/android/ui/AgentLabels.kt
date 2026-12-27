package com.mythen.android.ui

import com.mythen.core.agent.*

internal class AgentLabels(private val id: Boolean) {
    private fun t(en: String, indonesia: String) = if (id) indonesia else en

    // Entry points and headers
    val openEntry = t("AI CLI & agents", "CLI AI & agen")
    val cliGuideTitle = t("AI CLI guides", "Panduan CLI AI")
    val agentSupervisionTitle = t("Agent supervision", "Pengawasan agen")
    val back = t("Back", "Kembali")
    val close = t("Close", "Tutup")
    val cancel = t("Cancel", "Batal")
    val openTerminal = t("Open terminal", "Buka terminal")
    val openCodex = t("Supervise one Codex task", "Awasi satu tugas Codex")
    val openPersistentTmux = t("Open in persistent tmux", "Buka di tmux persisten")
    val openTerminalSignIn = t("Open terminal to sign in", "Buka terminal untuk masuk")
    val checkInstalled = t("Check installed CLIs", "Periksa CLI terpasang")
    val checkingInstalled = t("Checking host CLIs...", "Memeriksa CLI di host...")
    val checkSingleCli = t("Check CLI", "Periksa CLI")
    val retryCheck = t("Retry check", "Periksa ulang")
    val previewLiveTest = t("Test connection to model", "Uji koneksi ke model")
    val confirmLiveTest = t("Approve one test", "Setujui satu pengujian")
    val cancelTest = t("Cancel test", "Batalkan pengujian")
    val markLoginDone = t("I signed in in terminal", "Saya sudah masuk di terminal")
    val confirmManualReply = t("Confirm manual reply", "Konfirmasi balasan manual")
    val openAgentPreview = t("Practice / Diagnostic preview", "Pratinjau Latihan / Diagnostik")
    val liveModeBadge = t("Live SSH", "SSH langsung")
    val simulatedBadge = t("Practice / Diagnostic", "Latihan / Diagnostik")
    val simulatedNote = t(
        "Practice / Diagnostic mode uses local contract events only and never represents a live VPS agent.",
        "Mode Latihan / Diagnostik hanya memakai event kontrak lokal dan tidak mewakili agen VPS langsung.",
    )

    // Live binary discovery & host runtime status
    val hostDiscoveryHeading = t("Installed host tools", "Alat terpasang di host")
    val hostOfflineBanner = t(
        "Host is not connected. Connect this SSH profile to check installed CLIs on your VPS.",
        "Host belum terhubung. Hubungkan profil SSH ini untuk memeriksa CLI yang terpasang di VPS Anda.",
    )
    val emptyDiscoveryHint = t(
        "Run a read-only check to inspect installed CLIs and tmux support on this host.",
        "Jalankan pemeriksaan baca-saja untuk melihat CLI terpasang dan dukungan tmux di host ini.",
    )
    val discoveryErrorPrefix = t("CLI check failed", "Pemeriksaan CLI gagal")
    val binaryFoundBadge = t("Installed", "Terpasang")
    val binaryMissingBadge = t("Not found", "Tidak ditemukan")
    val versionPrefix = t("Version", "Versi")
    val pathLabel = t("Path", "Lokasi")
    val lastCheckedLabel = t("Checked at", "Diperiksa pukul")
    val tmuxReadyNote = t(
        "tmux verified on host: persistent terminal sessions can survive phone disconnects.",
        "tmux terverifikasi di host: sesi terminal persisten dapat bertahan saat ponsel terputus.",
    )
    val tmuxMissingNote = t(
        "tmux not found on host: terminal sessions open in temporary mode.",
        "tmux tidak ditemukan di host: sesi terminal dibuka dalam mode sementara.",
    )
    val terminalOnlyBadge = t("Terminal only", "Hanya terminal")
    val terminalOnlyCliNote = t(
        "Interactive CLI runs directly in Terminal. No structured approval adapter is connected on this host.",
        "CLI interaktif berjalan langsung di Terminal. Belum ada adapter persetujuan terstruktur yang terhubung di host ini.",
    )

    fun discoveryErrorText(code: String): String = when {
        code == "host_offline" || code == "host_disconnected" -> hostOfflineBanner
        code.startsWith("ssh_timeout") -> t(
            "Timed out while probing CLIs over SSH. Check network stability and retry.",
            "Waktu habis saat memeriksa CLI melalui SSH. Periksa koneksi lalu coba lagi.",
        )
        code.startsWith("ssh_unreachable") -> t(
            "SSH connection dropped during CLI check. Reconnect the host and retry.",
            "Koneksi SSH terputus saat memeriksa CLI. Hubungkan ulang host lalu coba lagi.",
        )
        code.startsWith("ssh_shell_denied") || code.startsWith("probe_exit_") -> t(
            "Host refused read-only command execution. Use manual terminal verification instead.",
            "Host menolak eksekusi perintah baca-saja. Gunakan pemeriksaan manual di terminal.",
        )
        else -> "$discoveryErrorPrefix: $code"
    }

    // Route status labels (CliRouteStatus)
    fun statusLabel(status: CliRouteStatus): String = when (status) {
        CliRouteStatus.NOT_CHECKED -> t("Not checked", "Belum diperiksa")
        CliRouteStatus.CLI_MISSING -> t("CLI not found", "CLI tidak ditemukan")
        CliRouteStatus.LOGGED_IN_UNVERIFIED -> t(
            "Signed in (unverified)",
            "Sudah masuk (belum terverifikasi)",
        )
        CliRouteStatus.MANUAL_CONFIRMED -> t("Confirmed manually", "Dikonfirmasi manual")
        CliRouteStatus.VERIFIED_STRUCTURED -> t(
            "Verified structured",
            "Terverifikasi terstruktur",
        )
        CliRouteStatus.UNAVAILABLE -> t("Unavailable", "Tidak tersedia")
    }

    // Cost and destination preview (FR-026)
    val testPreviewTitle = t("Review test request", "Tinjau permintaan uji")
    val executionHost = t("Execution host", "Host eksekusi")
    val processingDestination = t("Processing destination", "Tujuan pemrosesan")
    val modelLabel = t("Model", "Model")
    val credentialAccount = t("Credential owner", "Pemilik kredensial")
    val possibleChargeWarning = t(
        "Your provider may charge for this single test request.",
        "Penyedia dapat mengenakan biaya untuk satu permintaan uji ini.",
    )
    val noChargeNote = t(
        "No external billing expected for this local check.",
        "Tidak ada tagihan eksternal untuk pemeriksaan lokal ini.",
    )

    // Rollback and info popup
    val toolInfo = t("Tool details and removal", "Detail dan penghapusan alat")
    val officialDocsLabel = t("Official documentation", "Dokumentasi resmi")
    val loginSeparationLabel = t("Account separation", "Pemisahan akun")
    val removalLabel = t("Removal and rollback", "Penghapusan dan pemulihan")
    val experimentLabel = t("Integration status", "Status integrasi")
    val verifiedDateLabel = t("Checked", "Diperiksa")
    val installNotice = t(
        "Mythen never installs packages or captures CLI tokens automatically.",
        "Mythen tidak pernah menginstal paket atau mengambil token CLI secara otomatis.",
    )

    // UI-07 Agent supervision
    val autonomyLabel = t("Autonomy level", "Tingkat otonomi")
    fun autonomyLevel(level: AutonomyLevel): String = when (level) {
        AutonomyLevel.STRICT -> t("Strict", "Ketat")
        AutonomyLevel.BALANCED -> t("Balanced", "Seimbang")
        AutonomyLevel.AUTOMATIC -> t("Automatic", "Otomatis")
    }
    val autonomyNote = t(
        "Changing level applies only to future requests and never waives setup consent.",
        "Perubahan tingkat hanya berlaku untuk permintaan berikutnya dan tidak melewati persetujuan penyiapan.",
    )
    val capabilitiesLabel = t("Capabilities", "Kapabilitas")
    val capProgress = t("Progress", "Progres")
    val capChanges = t("Proposed changes", "Perubahan diusulkan")
    val capDecision = t("Approvals", "Persetujuan")
    val capCancel = t("Cancel run", "Batalkan proses")
    val capRecovery = t("Live recovery", "Pemulihan langsung")
    val capAvailable = t("Available", "Tersedia")
    val capUnavailable = t("Unavailable", "Tidak tersedia")
    val fallbackTitle = t("Terminal only", "Hanya terminal")
    val fallbackBody = t(
        "Structured approval events are unavailable for this route. Mythen will not guess approvals from terminal output.",
        "Event persetujuan terstruktur belum tersedia untuk rute ini. Mythen tidak akan menebak persetujuan dari output terminal.",
    )
    val reviewRequest = t("Review request", "Tinjau permintaan")
    val pendingRequests = t("Pending requests", "Permintaan tertunda")
    val noPendingRequests = t("No pending requests.", "Tidak ada permintaan tertunda.")
    val timelineTitle = t("Observed events", "Event terpantau")
    val allowAction = t("Allow", "Izinkan")
    val denyAction = t("Deny", "Tolak")
    val refreshAction = t("Refresh", "Muat ulang")
    val simulateRequest = t("Practice / Diagnostic sample request", "Permintaan contoh Latihan / Diagnostik")
    val simulatePromptInjection = t(
        "Test terminal-line injection",
        "Uji injeksi baris terminal",
    )
    val simulateLostAdapter = t(
        "Simulate adapter disconnect",
        "Simulasikan putusnya adapter",
    )
    val destinationLabel = t("Destination", "Tujuan")
    val projectLabel = t("Project", "Proyek")
    val scopeLabel = t("Scope", "Cakupan")
    val changeLabel = t("Proposed change", "Perubahan yang diusulkan")

    fun decisionLabel(status: DecisionStatus): String = when (status) {
        DecisionStatus.ACKNOWLEDGED -> t("Decision recorded", "Keputusan tercatat")
        DecisionStatus.COMPLETED -> t("Completed", "Selesai")
        DecisionStatus.DENIED -> t("Denied", "Ditolak")
        DecisionStatus.EXPIRED -> t("Expired", "Kedaluwarsa")
        DecisionStatus.REJECTED_STALE -> t("Rejected (stale)", "Ditolak (usang)")
        DecisionStatus.BLOCKED_POLICY -> t("Blocked by policy", "Diblokir kebijakan")
        DecisionStatus.CONFLICTING_REUSE -> t("Conflicting request ID", "ID permintaan bertentangan")
        DecisionStatus.NOT_FOUND -> t("Request not found", "Permintaan tidak ditemukan")
    }

    val forbiddenBadge = t("Blocked by policy", "Diblokir kebijakan")
    val setupStepBadge = t("Setup consent required", "Butuh persetujuan penyiapan")

    fun experimentSummary(spec: CliCapabilitySpec): String = when (spec.tool) {
        CliTool.CODEX -> t("App Server over stdio (user CLI login)", "App Server lewat stdio (login CLI pengguna)")
        CliTool.CLAUDE_CODE -> t("Interactive CLI separate from SDK callback", "CLI interaktif terpisah dari callback SDK")
        CliTool.ANTIGRAVITY -> t("Interactive CLI separate from ACP session", "CLI interaktif terpisah dari sesi ACP")
    }

    fun loginSeparationNote(spec: CliCapabilitySpec): String = when (spec.tool) {
        CliTool.CODEX -> t(
            "Separate CLI login on the host from OpenAI API Chat credentials. Never transfer phone browser sessions or reuse this login for Chat API calls.",
            "Pisahkan login CLI di host dari kredensial Chat API OpenAI. Jangan memindahkan sesi peramban ponsel atau memakai ulang login ini untuk panggilan Chat API.",
        )
        CliTool.CLAUDE_CODE -> t(
            "Separate CLI login on the host from Anthropic API Chat credentials. Never capture CLI tokens or reuse this login for Chat API calls.",
            "Pisahkan login CLI di host dari kredensial Chat API Anthropic. Jangan menangkap token CLI atau memakai ulang login ini untuk panggilan Chat API.",
        )
        CliTool.ANTIGRAVITY -> t(
            "Separate Antigravity login on the host from Gemini API Chat credentials. Keep account login distinct from API keys.",
            "Pisahkan login Antigravity di host dari kredensial Chat API Gemini. Jaga login akun tetap terpisah dari kunci API.",
        )
    }

    fun uninstallHint(spec: CliCapabilitySpec): String = when (spec.tool) {
        CliTool.CODEX -> t(
            "Check how Codex was installed on the host and remove it explicitly with the same package manager only after user approval.",
            "Periksa cara Codex dipasang di host lalu hapus secara eksplisit dengan pengelola paket yang sama hanya setelah persetujuan pengguna.",
        )
        CliTool.CLAUDE_CODE -> t(
            "Check how Claude Code was installed on the host and remove it explicitly with its installer or package manager only after user approval.",
            "Periksa cara Claude Code dipasang di host lalu hapus secara eksplisit dengan penginstal atau pengelola paketnya hanya setelah persetujuan pengguna.",
        )
        CliTool.ANTIGRAVITY -> t(
            "Check how Antigravity CLI was installed on the host and remove it explicitly with its installer or package manager only after user approval.",
            "Periksa cara Antigravity CLI dipasang di host lalu hapus secara eksplisit dengan penginstal atau pengelola paketnya hanya setelah persetujuan pengguna.",
        )
    }

    fun routeNoteText(rawNote: String?): String = when {
        rawNote.isNullOrBlank() -> terminalOnlyCliNote
        !id -> rawNote
        rawNote.contains("CLI binary detected; login and reply remain separate checks", ignoreCase = true) ->
            "Biner CLI terdeteksi; login dan balasan tetap diperiksa terpisah."
        rawNote.contains("CLI binary not found", ignoreCase = true) ->
            "Biner CLI tidak ditemukan pada PATH host ini."
        else -> rawNote
    }

    fun fallbackReasonText(rawReason: String?): String = when {
        rawReason.isNullOrBlank() -> fallbackBody
        !id -> rawReason
        rawReason.contains("Structured decision interface unavailable", ignoreCase = true) ->
            "Antarmuka keputusan terstruktur tidak tersedia; gunakan Terminal secara manual."
        else -> rawReason
    }

    fun promptSummaryText(rawSummary: String): String = when {
        !id -> rawSummary
        rawSummary.contains("Reply with READY", ignoreCase = true) ->
            "Balas dengan READY. (Tanpa berkas proyek, alat, atau riwayat chat terlampir)"
        else -> rawSummary
    }

    fun autonomyReasonText(rawReason: String?): String = when {
        rawReason.isNullOrBlank() -> autonomyNote
        !id -> rawReason
        rawReason.contains("outside verified limits", ignoreCase = true) ->
            "Tingkat otonomi yang diminta di luar batas yang terverifikasi untuk rute ini."
        else -> rawReason
    }

    fun decisionReasonText(rawReason: String): String = when {
        !id -> rawReason
        rawReason.equals("Action denied", ignoreCase = true) -> "Tindakan ditolak."
        rawReason.contains("expired", ignoreCase = true) -> "Permintaan persetujuan sudah kedaluwarsa."
        rawReason.contains("stale", ignoreCase = true) -> "Permintaan sudah usang karena status berubah."
        rawReason.contains("not found", ignoreCase = true) -> "Permintaan persetujuan tidak ditemukan."
        rawReason.contains("policy", ignoreCase = true) -> "Diblokir oleh kebijakan keamanan."
        else -> rawReason
    }
}
