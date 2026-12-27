package com.mythen.android.chat

import com.mythen.core.chat.ChatStoreKind
import com.mythen.core.chat.InferenceOutcome
import com.mythen.core.chat.OriginRejectionReason
import com.mythen.core.chat.PlanBlockReason
import com.mythen.core.chat.ProviderPreset
import com.mythen.core.chat.SaveState
import com.mythen.core.chat.VpsStepKind
import com.mythen.core.chat.VpsWriterMode

internal class ChatLabels(private val id: Boolean) {
    private fun t(en: String, indonesia: String) = if (id) indonesia else en

    // Navigation and general
    val chatTitle = t("Chat", "Obrolan")
    val providersTitle = t("Model routes & setup", "Rute model & penyiapan")
    val back = t("Back", "Kembali")
    val close = t("Close", "Tutup")
    val cancel = t("Cancel", "Batal")
    val save = t("Save", "Simpan")
    val refresh = t("Refresh", "Muat ulang")
    val copy = t("Copy", "Salin")
    val copied = t("Copied", "Disalin")
    val configureRoutes = t("Model routes", "Rute model")
    val youLabel = t("You", "Anda")

    // Chat destinations and tool-free boundary (UI-08, FR-018, SEC-010)
    val executionAndDestinationLabel = t("Processing destination", "Tujuan pemrosesan")
    val storageLocationLabel = t("History location", "Lokasi riwayat")
    val loadVpsHistory = t("Load saved VPS chats", "Muat riwayat obrolan VPS")
    val activeRouteLabel = t("Selected model route", "Rute model terpilih")
    val toolFreeBadge = t("Text only (no tools)", "Hanya teks (tanpa alat)")
    val toolFreeHint = t(
        "Chat has no shell, file, or agent permissions. Any suggested command stays plain text.",
        "Obrolan tidak memiliki izin shell, file, atau agen. Perintah yang disarankan tetap berupa teks biasa.",
    )
    val suggestedCommandLabel = t(
        "Suggested command (inert text only)",
        "Perintah yang disarankan (hanya teks pasif)",
    )
    fun strippedControlsNotice(clipboard: Int, links: Int, controls: Int): String = t(
        "Stripped unsafe control sequences (clipboard: $clipboard, links: $links, controls: $controls).",
        "Urutan kontrol tidak aman dihapus (papan klip: $clipboard, tautan: $links, kontrol: $controls).",
    )

    // Storage modes (FR-035, FR-036, DEC-008)
    fun storeKindLabel(kind: ChatStoreKind): String = when (kind) {
        ChatStoreKind.VPS_SQLITE -> t("VPS SQLite", "SQLite VPS")
        ChatStoreKind.DEVICE_ENCRYPTED -> t("This device (encrypted)", "Perangkat ini (terenkripsi)")
        ChatStoreKind.VOLATILE -> t("Temporary (memory only)", "Sementara (memori saja)")
    }

    fun storeKindDescription(kind: ChatStoreKind): String = when (kind) {
        ChatStoreKind.VPS_SQLITE -> t(
            "Saved on the selected VPS so an authorized replacement phone can reopen it. The server administrator may have access.",
            "Disimpan di VPS terpilih sehingga ponsel pengganti yang terverifikasi dapat membukanya kembali. Administrator server mungkin memiliki akses.",
        )
        ChatStoreKind.DEVICE_ENCRYPTED -> t(
            "Saved in encrypted storage on this phone only. Still sends prompts via the chosen VPS. Transfer requires an explicit encrypted backup.",
            "Disimpan hanya di penyimpanan terenkripsi ponsel ini. Prompt tetap dikirim lewat VPS terpilih. Pemindahan memerlukan cadangan terenkripsi eksplisit.",
        )
        ChatStoreKind.VOLATILE -> t(
            "Kept in memory only and wiped on lock or close. Providers or your server may still retain independent records.",
            "Hanya disimpan di memori dan dihapus saat dikunci atau ditutup. Penyedia atau server Anda mungkin tetap menyimpan catatan terpisah.",
        )
    }

    val futureOnlyPreferenceTitle = t("Default for future chats", "Bawaan untuk obrolan berikutnya")
    val futureOnlyPreferenceNote = t(
        "Changing this preference applies only to future conversations. Existing conversations remain in their original store.",
        "Mengubah pilihan ini hanya berlaku untuk obrolan baru. Obrolan yang sudah ada tetap di lokasi asalnya.",
    )
    val setAsFutureDefault = t("Use as default for new chats", "Jadikan bawaan obrolan baru")
    val enabledTag = t("ON", "AKTIF")

    // Conversation lifecycle and states
    val newConversation = t("New chat", "Obrolan baru")
    val newConversationTitle = t("Start new conversation", "Mulai obrolan baru")
    val conversationTitleHint = t("Conversation title (optional)", "Judul obrolan (opsional)")
    val createConversationAction = t("Start chat", "Mulai obrolan")
    val loadingConversations = t("Loading conversations...", "Memuat obrolan...")
    val emptyConversationsTitle = t("No conversations yet", "Belum ada obrolan")
    val emptyConversationsBody = t(
        "Choose a model route and storage location to start a tool-free text conversation.",
        "Pilih rute model dan lokasi penyimpanan untuk memulai obrolan teks tanpa alat.",
    )
    val emptyMessagesHint = t(
        "Send a message to start this conversation.",
        "Kirim pesan untuk memulai obrolan ini.",
    )
    val noProfileSelected = t(
        "Select or connect a VPS profile first.",
        "Pilih atau hubungkan profil VPS terlebih dahulu.",
    )
    val noRouteSelected = t(
        "No model route selected. Configure OpenAI, Anthropic, Gemini, Ollama, or Custom HTTPS.",
        "Belum ada rute model terpilih. Siapkan OpenAI, Anthropic, Gemini, Ollama, atau Custom HTTPS.",
    )
    val vpsOfflineNotice = t(
        "VPS connection is offline. Device-encrypted and temporary chats remain usable; VPS history requires reconnection.",
        "Koneksi VPS sedang luring. Obrolan perangkat terenkripsi dan sementara tetap dapat dipakai; riwayat VPS memerlukan koneksi ulang.",
    )
    val promptPlaceholder = t("Write a message...", "Tulis pesan...")
    val send = t("Send", "Kirim")
    val sending = t("Sending...", "Mengirim...")

    fun vpsWriterStatusLabel(mode: VpsWriterMode, connected: Boolean): String = when {
        !connected -> t("VPS offline", "VPS luring")
        mode == VpsWriterMode.WRITER_AVAILABLE -> t("VPS writer ready", "Penulis VPS siap")
        mode == VpsWriterMode.READ_ONLY_WRITER_MISSING -> t("Read-only (Python/SQLite missing)", "Baca-saja (Python/SQLite tidak ada)")
        mode == VpsWriterMode.INCOMPATIBLE_SCHEMA -> t("Writes paused (incompatible schema)", "Penulisan dijeda (skema tidak cocok)")
        mode == VpsWriterMode.UNAVAILABLE -> t("VPS store unavailable", "Penyimpanan VPS tidak tersedia")
        else -> t("VPS connected", "VPS terhubung")
    }

    // Save states and reply_then_failed_save (UI-08, FR-036, DESIGN.md section 8)
    fun saveStateLabel(state: SaveState): String = when (state) {
        SaveState.SAVED -> t("Saved", "Tersimpan")
        SaveState.UNRESOLVED_SAVE -> t("Save unresolved", "Penyimpanan belum pasti")
        SaveState.INCOMPLETE_STREAM -> t("Incomplete response", "Jawaban tidak lengkap")
        SaveState.FAILED_SAVE -> t("Save failed", "Gagal menyimpan")
    }

    val unresolvedSaveBanner = t(
        "Reply received. Saving failed. Retry saving only.",
        "Jawaban diterima. Riwayat gagal disimpan. Coba simpan ulang saja.",
    )
    val unresolvedSaveDetail = t(
        "Retrying checks the original store first and never sends the prompt to the model again.",
        "Percobaan ulang memeriksa penyimpanan asal terlebih dahulu dan tidak pernah mengirim ulang prompt ke model.",
    )
    val retrySave = t("Retry save", "Coba simpan lagi")
    val retryingSave = t("Checking & saving...", "Memeriksa & menyimpan...")
    val incompleteStreamBanner = t(
        "The response ended early before normal completion. Your provider may still charge for partial generation.",
        "Jawaban berhenti sebelum selesai normal. Penyedia dapat tetap menagih untuk pembuatan parsial.",
    )
    val servingModelConfirmedPrefix = t("Model", "Model")
    val servingModelUnconfirmed = t("Serving model unconfirmed", "Model penyaji belum terkonfirmasi")

    // Provider routes and SEC-011 validation (UI-09, FR-020, FR-021)
    fun presetLabel(preset: ProviderPreset): String = when (preset) {
        ProviderPreset.OPENAI -> "OpenAI (Responses)"
        ProviderPreset.ANTHROPIC -> "Anthropic (Messages)"
        ProviderPreset.GEMINI -> "Google Gemini"
        ProviderPreset.OLLAMA -> t("Ollama (VPS local)", "Ollama (lokal VPS)")
        ProviderPreset.CUSTOM_COMPATIBLE -> t("Custom OpenAI-Compatible", "Custom Kompatibel OpenAI")
    }

    val editRoute = t("Edit route", "Ubah rute")
    val addCustomRoute = t("Add custom HTTPS route", "Tambah rute HTTPS khusus")
    val endpointUrlLabel = t("Endpoint base URL", "URL dasar endpoint")
    val modelIdLabel = t("Model ID", "ID Model")
    val credentialRefLabel = t("VPS credential reference name", "Nama referensi kredensial VPS")
    val credentialRefHint = t(
        "Opaque env/credential key name on VPS (e.g. OPENAI_API_KEY). Never enter a raw secret key here.",
        "Nama variabel/referensi kredensial di VPS (misal OPENAI_API_KEY). Jangan masukkan kunci rahasia mentah di sini.",
    )
    val originChangeWarning = t(
        "Changing the endpoint origin clears the existing credential binding and requires fresh verification.",
        "Mengubah asal endpoint akan menghapus tautan kredensial yang ada dan memerlukan verifikasi ulang.",
    )
    val verifiedBadge = t("Verified", "Terverifikasi")
    val unverifiedBadge = t("Unverified", "Belum terverifikasi")
    val testConnectionAction = t("Test connection to model", "Uji koneksi ke model")

    fun originRejectionMessage(reason: OriginRejectionReason): String = when (reason) {
        OriginRejectionReason.MALFORMED_URL -> t("Enter a valid URL without spaces or control characters.", "Masukkan URL valid tanpa spasi atau karakter kontrol.")
        OriginRejectionReason.EMBEDDED_CREDENTIALS -> t("Embedded user:pass credentials in URLs are forbidden.", "Kredensial user:pass di dalam URL dilarang.")
        OriginRejectionReason.NON_HTTPS_EXTERNAL -> t("External endpoints require HTTPS with TLS.", "Endpoint eksternal wajib menggunakan HTTPS dengan TLS.")
        OriginRejectionReason.NON_OLLAMA_LOOPBACK_HTTP -> t("Loopback HTTP is allowed only for explicit local Ollama routes.", "HTTP loopback hanya diizinkan untuk rute Ollama lokal.")
        OriginRejectionReason.FRAGMENT_NOT_ALLOWED -> t("URL fragments (#...) are not allowed.", "Fragmen URL (#...) tidak diizinkan.")
        OriginRejectionReason.MISSING_HOST -> t("URL must include a valid hostname.", "URL harus menyertakan nama host yang valid.")
        OriginRejectionReason.INVALID_PORT -> t("Port number is out of valid range (1-65535).", "Nomor port di luar rentang valid (1-65535).")
        OriginRejectionReason.REDIRECT_REJECTED -> t("Unexpected redirect rejected; credentials are never forwarded.", "Pengalihan tidak terduga ditolak; kredensial tidak pernah diteruskan.")
        OriginRejectionReason.ORIGIN_CHANGED -> t("Endpoint origin changed; reconfirm destination and credential first.", "Asal endpoint berubah; konfirmasi ulang tujuan dan kredensial terlebih dahulu.")
        OriginRejectionReason.MISSING_CREDENTIAL_REF -> t("This route requires a VPS credential reference name.", "Rute ini memerlukan nama referensi kredensial VPS.")
        OriginRejectionReason.INVALID_MODEL_IDENTIFIER -> t("Invalid model identifier format.", "Format pengenal model tidak valid.")
    }

    fun inferenceOutcomeMessage(outcome: InferenceOutcome): String = when (outcome) {
        InferenceOutcome.VERIFIED_COMPLETE -> t("Verified complete response.", "Jawaban lengkap terverifikasi.")
        InferenceOutcome.INCOMPLETE_STREAM -> t("Incomplete response before normal completion.", "Jawaban tidak lengkap sebelum selesai normal.")
        InferenceOutcome.REFUSED -> t("Provider blocked or refused the request.", "Penyedia memblokir atau menolak permintaan.")
        InferenceOutcome.TOOL_CALL_ONLY -> t("Rejected: Chat does not allow tool-call-only responses.", "Ditolak: Obrolan tidak mengizinkan jawaban panggilan alat saja.")
        InferenceOutcome.MODEL_MISMATCH -> t("Rejected: reported model ID did not match requested model.", "Ditolak: ID model yang dilaporkan tidak cocok dengan model yang diminta.")
        InferenceOutcome.REDIRECT_REJECTED -> t("Rejected: unexpected redirect or origin mismatch.", "Ditolak: pengalihan tidak terduga atau asal tidak cocok.")
        InferenceOutcome.ERROR -> t("Provider or transport request failed.", "Permintaan penyedia atau transpor gagal.")
    }

    // Pre-test preview (FR-026)
    val previewTestTitle = t("Review model test", "Tinjau pengujian model")
    val executionHostLabel = t("Execution host", "Host eksekusi")
    val credentialOwnerLabel = t("Credential owner", "Pemilik kredensial")
    val promptSummaryLabel = t("Test prompt", "Prompt uji")
    val possibleChargeWarning = t(
        "Your provider may charge for this test.",
        "Penyedia layanan dapat mengenakan biaya untuk pengujian ini.",
    )
    val localNoChargeNote = t(
        "Local VPS check only. No external API billing expected.",
        "Pemeriksaan lokal VPS saja. Tidak ada tagihan API eksternal.",
    )
    val approveOneTest = t("Approve one test", "Setujui satu pengujian")
    val cancelTest = t("Cancel test", "Batalkan pengujian")

    // Ollama VPS planner (FR-022)
    val ollamaPlannerTitle = t("Ollama VPS capacity & setup", "Kapasitas & penyiapan Ollama VPS")
    val inspectCapacity = t("Inspect VPS capacity", "Periksa kapasitas VPS")
    val inspectingCapacity = t("Inspecting VPS...", "Memeriksa VPS...")
    val archLabel = t("CPU architecture", "Arsitektur CPU")
    val ramAvailableLabel = t("Available RAM", "RAM tersedia")
    val diskFreeLabel = t("Free disk", "Disk bebas")
    val runtimeLabel = t("Ollama runtime", "Runtime Ollama")
    val notInstalledLabel = t("Not installed", "Belum terpasang")
    fun ollamaRuntimeSummary(installed: Boolean, version: String?, running: Boolean): String {
        if (!installed) return notInstalledLabel
        val ver = version?.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
        val stateText = if (running) t("running", "aktif") else t("stopped", "berhenti")
        return "Ollama$ver ($stateText)"
    }
    val installedModelsLabel = t("Installed local models", "Model lokal terpasang")
    val smallerAlternativesTitle = t("Compatible smaller models", "Model lebih kecil yang kompatibel")
    val recommendAnotherRoute = t(
        "This VPS lacks capacity for the selected model. Choose a smaller model above or configure an external HTTPS API route.",
        "VPS ini kekurangan kapasitas untuk model terpilih. Pilih model lebih kecil di atas atau gunakan rute API HTTPS eksternal.",
    )
    val reuseExistingPill = t("Reuse existing", "Pakai yang sudah ada")
    val approvalRequiredPill = t("Needs approval", "Butuh persetujuan")
    val approveThisStep = t("Approve this step", "Setujui langkah ini")
    val interruptedDownloadTitle = t(
        "Interrupted download inspection",
        "Pemeriksaan unduhan terputus",
    )

    fun blockReasonLabel(reason: PlanBlockReason): String = when (reason) {
        PlanBlockReason.UNSUPPORTED_ARCHITECTURE -> t("Unsupported CPU architecture", "Arsitektur CPU tidak didukung")
        PlanBlockReason.INSUFFICIENT_RAM -> t("Insufficient available RAM", "RAM tersedia tidak mencukupi")
        PlanBlockReason.INSUFFICIENT_DISK -> t("Insufficient free disk (with staging)", "Ruang disk bebas tidak mencukupi (termasuk staging)")
        PlanBlockReason.INSUFFICIENT_RAM_AND_DISK -> t("Insufficient RAM and free disk", "RAM dan ruang disk bebas tidak mencukupi")
        PlanBlockReason.UNKNOWN_MODEL_SPEC -> t("Model not in curated catalog", "Model tidak ada dalam katalog terkurasi")
    }

    fun stepKindLabel(kind: VpsStepKind): String = when (kind) {
        VpsStepKind.RUNTIME_CHECK_OR_INSTALL -> t("1. Runtime check / install", "1. Cek / instalasi runtime")
        VpsStepKind.SERVICE_IMPACT_AND_PRIVACY -> t("2. Local service privacy", "2. Privasi layanan lokal")
        VpsStepKind.MODEL_DOWNLOAD -> t("3. Model download", "3. Unduh model")
        VpsStepKind.SINGLE_REPLY_CHECK -> t("4. Single local reply check", "4. Satu uji balasan lokal")
    }

    // Controller notice messages
    fun noticeText(key: String, detail: String?): String = when (key) {
        "locked" -> t("Unlock Mythen before changing chat or model settings.", "Buka kunci Mythen sebelum mengubah obrolan atau pengaturan model.")
        "vps_offline" -> vpsOfflineNotice
        "route_saved" -> t("Model route updated.", "Rute model diperbarui.")
        "route_origin_cleared_cred" -> t("Destination origin changed: previous credential binding and verification were cleared.", "Asal tujuan berubah: tautan kredensial dan verifikasi sebelumnya telah dihapus.")
        "test_cancelled" -> t("Test cancelled. Zero inference requests sent.", "Pengujian dibatalkan. Tidak ada permintaan inferensi dikirim.")
        "test_verified" -> t("Route verified with complete response.", "Rute terverifikasi dengan jawaban lengkap.")
        "test_failed" -> t("Model test did not succeed (${detail ?: "error"}). Existing verified route settings were preserved.", "Pengujian model gagal (${detail ?: "error"}). Pengaturan rute terverifikasi sebelumnya dipertahankan.")
        "save_failed" -> unresolvedSaveBanner
        "save_retried_ok" -> t("Saved successfully to original store without repeating inference.", "Berhasil disimpan ke penyimpanan asal tanpa mengulang inferensi.")
        "save_already_committed" -> t("Confirmed existing commit in original store without duplicating message or inference.", "Terkonfirmasi sudah tersimpan di penyimpanan asal tanpa duplikasi pesan atau inferensi.")
        "save_retry_failed" -> t("Original store is still unavailable (${detail ?: "error"}). Message remains preserved for retry.", "Penyimpanan asal masih tidak tersedia (${detail ?: "error"}). Pesan tetap disimpan untuk dicoba lagi.")
        "volatile_wiped" -> t("Temporary chat memory cleared.", "Memori obrolan sementara dibersihkan.")
        "pref_updated" -> t("Future chat default updated. Existing conversations were not moved.", "Bawaan obrolan berikutnya diperbarui. Obrolan yang ada tidak dipindahkan.")
        "ollama_step_ok" -> t("Approved step completed (${detail ?: "ok"}).", "Langkah yang disetujui selesai (${detail ?: "ok"}).")
        "ollama_step_failed" -> t("Step did not complete (${detail ?: "error"}). Existing installation preserved.", "Langkah belum selesai (${detail ?: "error"}). Instalasi yang ada dipertahankan.")
        "no_route" -> t("No model route selected. Open Providers to configure a route first.", "Belum ada rute model yang dipilih. Buka Penyedia untuk mengatur rute terlebih dahulu.")
        "incomplete_saved" -> t("Partial reply saved as incomplete. Check the route before retrying.", "Balasan sebagian disimpan sebagai belum lengkap. Periksa rute sebelum mencoba lagi.")
        "vps_load_issue" -> t("Could not load VPS Chat history right now. Reconnect and try again.", "Riwayat Chat VPS belum dapat dimuat saat ini. Hubungkan ulang lalu coba lagi.")
        "route_invalid" -> t("Selected model route is invalid or changed. Review it in Providers.", "Rute model terpilih tidak valid atau berubah. Periksa kembali di Penyedia.")
        "rejected_before_inference" -> t("Request blocked before reaching the model. Check host, origin, and route settings.", "Permintaan diblokir sebelum dikirim ke model. Periksa host, origin, dan pengaturan rute.")
        "inference_rejected" -> t("Model request was rejected by the endpoint. Check credentials and model name.", "Permintaan model ditolak oleh endpoint. Periksa kredensial dan nama model.")
        else -> detail ?: key
    }

    fun promptSummaryText(rawSummary: String): String = when {
        !id -> rawSummary
        rawSummary.contains("Reply with READY", ignoreCase = true) ->
            "Balas dengan READY. (Tanpa berkas proyek, alat, atau riwayat chat terlampir)"
        else -> rawSummary
    }
}
