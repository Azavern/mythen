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
    val openTerminalSignIn = t("Open terminal to sign in", "Buka terminal untuk masuk")
    val checkInstalled = t("Check CLI availability", "Cek ketersediaan CLI")
    val previewLiveTest = t("Test connection to model", "Uji koneksi ke model")
    val confirmLiveTest = t("Approve one test", "Setujui satu pengujian")
    val cancelTest = t("Cancel test", "Batalkan pengujian")
    val markLoginDone = t("I signed in in terminal", "Saya sudah masuk di terminal")
    val confirmManualReply = t("Confirm manual reply", "Konfirmasi balasan manual")
    val openAgentPreview = t("Open supervision preview", "Buka pratinjau pengawasan")
    val simulatedBadge = t("Simulated", "Simulasi")
    val simulatedNote = t(
        "Uses local contract events only. Connect a supported adapter on your VPS for live supervision.",
        "Hanya memakai event kontrak lokal. Hubungkan adapter yang didukung di VPS untuk pengawasan langsung.",
    )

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
    val simulateRequest = t("Add sample request", "Tambah permintaan contoh")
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
}
