package com.mythen.android.alerts

import com.mythen.core.alerts.AlertEventType
import com.mythen.core.alerts.AlertStatus
import com.mythen.core.alerts.PairingRejectionReason
import com.mythen.core.alerts.TelegramChatType
import com.mythen.core.alerts.TelegramRouteState

internal class AlertLabels(private val id: Boolean) {
    private fun t(en: String, indonesia: String) = if (id) indonesia else en

    val back = t("Back", "Kembali")
    val cancel = t("Cancel", "Batal")
    val close = t("Close", "Tutup")
    val refresh = t("Refresh", "Muat ulang")

    // UI-11 Activity
    val activityTitle = t("Activity", "Aktivitas")
    val openNotificationSettings = t("Notifications and Telegram", "Notifikasi dan Telegram")
    val activityEmpty = t(
        "No verified events recorded yet. Events appear here even when Android notifications are denied.",
        "Belum ada event terverifikasi. Event tetap tercatat di sini walau izin notifikasi Android ditolak.",
    )
    val lastObserved = t("Last observed", "Terakhir terpantau")
    val staleRefreshNote = t(
        "This observation may be out of date. Reconnect and refresh from the original session.",
        "Pantauan ini mungkin sudah usang. Sambungkan ulang dan perbarui dari sesi asal.",
    )
    val noApprovalButtonsNote = t(
        "Alerts never include approval buttons. Unlock and open the original session controller to review any active request.",
        "Notifikasi tidak pernah menampilkan tombol persetujuan. Buka kunci dan periksa sesi asal untuk meninjau permintaan aktif.",
    )
    val unlockRequiredAlert = t(
        "Unlock Mythen before checking live session status.",
        "Buka kunci Mythen sebelum memeriksa status sesi langsung.",
    )
    val alertDetailHeading = t("Alert status check", "Pemeriksaan status notifikasi")
    val openEvent = t("Check status", "Periksa status")

    fun alertStatusText(status: AlertStatus): String = when (status) {
        AlertStatus.WAITING_INPUT -> t("Needs input", "Perlu masukan")
        AlertStatus.COMPLETED -> t("Completed", "Selesai")
        AlertStatus.FAILED -> t("Needs attention", "Perlu perhatian")
        AlertStatus.RESOLVED -> t("Resolved", "Sudah selesai")
        AlertStatus.UNKNOWN -> t("Unknown", "Tidak diketahui")
        AlertStatus.STALE -> t("Stale", "Usang")
    }

    fun alertMessageText(key: String): String = when (key) {
        "unlock_required_before_check" -> unlockRequiredAlert
        "source_unavailable_stale" -> t(
            "Source is unavailable. Marked stale and needs refresh.",
            "Sumber tidak tersedia. Ditandai usang dan perlu diperbarui.",
        )
        "open_original_session_to_review" -> t(
            "Still waiting in the original session. Open that session controller to respond.",
            "Masih menunggu di sesi asal. Buka pengendali sesi tersebut untuk merespons.",
        )
        "already_resolved_no_action" -> t(
            "Already resolved elsewhere. No action needed.",
            "Sudah diselesaikan di tempat lain. Tidak perlu tindakan.",
        )
        "task_completed_no_action" -> t(
            "Task completed. No pending action.",
            "Tugas telah selesai. Tidak ada tindakan tertunda.",
        )
        "task_failed_inspect_session" -> t(
            "Task failed. Inspect the original session for details.",
            "Tugas gagal. Periksa sesi asal untuk detail.",
        )
        else -> t(
            "Status is unknown. Refresh when connected.",
            "Status belum diketahui. Perbarui saat terhubung.",
        )
    }

    // UI-16 Notifications and optional Telegram
    val notificationsTitle = t("Notifications", "Notifikasi")
    val androidAlertsHeading = t("Android device alerts", "Notifikasi perangkat Android")
    val permissionGranted = t("Permission granted", "Izin diberikan")
    val permissionDenied = t("Permission denied", "Izin ditolak")
    val requestPermission = t("Enable notification permission", "Izinkan notifikasi")
    val deviceAlertsToggle = t("Show generic local alerts", "Tampilkan notifikasi lokal umum")
    val privacyNoteAndroid = t(
        "Notifications use generic lock-screen text only: no hostnames, prompts, commands, secrets, or approval buttons. Activity stays available even when permission is denied.",
        "Notifikasi hanya memakai teks umum di layar kunci: tanpa nama host, prompt, perintah, rahasia, atau tombol persetujuan. Aktivitas tetap tersedia walau izin ditolak.",
    )

    val telegramHeading = t("Optional Telegram alerts (VPS)", "Notifikasi Telegram opsional (VPS)")
    val telegramDisclosure = t(
        "Telegram stays off by default. Your own bot sends generic messages directly from your VPS; Telegram can observe delivery metadata and timing. Keep the bot token only in a 0600 file on your VPS.",
        "Telegram mati secara bawaan. Bot milik Anda mengirim pesan umum langsung dari VPS; Telegram dapat melihat metadata dan waktu pengiriman. Simpan token bot hanya di file 0600 pada VPS Anda.",
    )
    val recipientIdLabel = t("Private chat ID (positive integer)", "ID chat pribadi (angka positif)")
    val chatTypeLabel = t("Chat type", "Jenis chat")
    val startVerification = t("Start verification", "Mulai verifikasi")
    val challengeCodeLabel = t("One-use challenge code", "Kode tantangan sekali pakai")
    val enterChallengeInput = t("Enter observed challenge code", "Masukkan kode tantangan yang diterima")
    val verifyChallenge = t("Verify challenge", "Verifikasi tantangan")
    val testPreviewLabel = t("Exact generic test message", "Teks pesan uji umum persis")
    val sendApprovedTest = t("Send approved test", "Kirim uji yang disetujui")
    val confirmReceipt = t("Confirm receipt", "Konfirmasi penerimaan")
    val didNotArrive = t("Did not arrive (cancel)", "Tidak diterima (batalkan)")
    val waitingReceiptNote = t(
        "Check your private chat. Did the test message arrive? Routine alerts remain off until you confirm inside Mythen.",
        "Periksa chat pribadi Anda. Apakah pesan uji tiba? Notifikasi rutin tetap mati sampai Anda mengonfirmasi di Mythen.",
    )
    val eventTypesLabel = t("Select events to send", "Pilih jenis event yang dikirim")
    val enableAlerts = t("Enable Telegram alerts", "Aktifkan notifikasi Telegram")
    val disableAlertsOnline = t("Disable alerts (VPS confirmed)", "Matikan notifikasi (VPS terkonfirmasi)")
    val disableAlertsOffline = t("Disable while offline", "Matikan saat offline")
    val pendingDeactivationWarning = t(
        "The VPS has not confirmed this change. Alerts may continue until confirmed. You can also revoke the bot token independently via BotFather.",
        "VPS belum mengonfirmasi perubahan ini. Notifikasi mungkin masih terkirim sampai terkonfirmasi. Anda juga dapat mencabut token bot secara terpisah lewat BotFather.",
    )
    val acknowledgeDeactivation = t("Confirm VPS deactivation", "Konfirmasi penonaktifan VPS")
    val exportScriptHeading = t("Optional VPS Python 3 sender script", "Skrip pengirim Python 3 opsional (VPS)")
    val exportScriptNote = t(
        "Generates a token-free stdlib Python 3 script that reads bot_token from a 0600 JSON config file on your VPS, blocks redirects, disables paid broadcasts, and rejects inbound commands.",
        "Membuat skrip Python 3 tanpa token yang membaca bot_token dari file konfigurasi JSON 0600 di VPS Anda, memblokir redirect, mematikan siaran berbayar, dan menolak perintah masuk.",
    )
    val exportScriptConsent = t("I reviewed the script scope", "Saya telah meninjau cakupan skrip")
    val exportScriptButton = t("Generate VPS sender script", "Buat skrip pengirim VPS")

    fun routeStateLabel(state: TelegramRouteState): String = when (state) {
        TelegramRouteState.DISABLED -> t("Disabled", "Nonaktif")
        TelegramRouteState.SETUP_INCOMPLETE -> t("Setup incomplete", "Penyiapan belum lengkap")
        TelegramRouteState.CHALLENGE_PENDING -> t("Challenge pending", "Menunggu tantangan")
        TelegramRouteState.TEST_SENT -> t("Test sent", "Uji terkirim")
        TelegramRouteState.RECEIPT_CONFIRMED -> t("Receipt confirmed", "Penerimaan dikonfirmasi")
        TelegramRouteState.ENABLED -> t("Enabled", "Aktif")
        TelegramRouteState.UNAVAILABLE -> t("Unavailable", "Tidak tersedia")
        TelegramRouteState.PENDING_DEACTIVATION -> t("Pending deactivation", "Menunggu penonaktifan")
    }

    fun chatTypeLabel(type: TelegramChatType): String = when (type) {
        TelegramChatType.PRIVATE -> t("Private", "Pribadi")
        TelegramChatType.GROUP -> t("Group", "Grup")
        TelegramChatType.SUPERGROUP -> t("Supergroup", "Supergrup")
        TelegramChatType.CHANNEL -> t("Channel", "Kanal")
        TelegramChatType.UNKNOWN -> t("Unknown", "Tidak diketahui")
    }

    fun eventTypeLabel(type: AlertEventType): String = when (type) {
        AlertEventType.INPUT_REQUESTED -> t("Input requested", "Memerlukan masukan")
        AlertEventType.TASK_COMPLETED -> t("Task completed", "Tugas selesai")
        AlertEventType.TASK_FAILED -> t("Task failed", "Tugas gagal")
    }

    fun rejectionLabel(reason: PairingRejectionReason): String = when (reason) {
        PairingRejectionReason.SETUP_INCOMPLETE -> t(
            "Complete the previous verification step first.",
            "Selesaikan langkah verifikasi sebelumnya terlebih dahulu.",
        )
        PairingRejectionReason.NON_PRIVATE_RECIPIENT -> t(
            "Only a private user chat is allowed. Groups and channels are rejected.",
            "Hanya chat pribadi yang diizinkan. Grup dan kanal ditolak.",
        )
        PairingRejectionReason.INVALID_RECIPIENT_ID -> t(
            "Enter a positive numeric private chat ID.",
            "Masukkan ID chat pribadi berupa angka positif.",
        )
        PairingRejectionReason.NO_ACTIVE_CHALLENGE -> t(
            "No active pairing challenge. Start verification first.",
            "Tidak ada tantangan aktif. Mulai verifikasi terlebih dahulu.",
        )
        PairingRejectionReason.CHALLENGE_EXPIRED -> t(
            "Pairing challenge expired. Start a new verification.",
            "Tantangan verifikasi kedaluwarsa. Mulai verifikasi baru.",
        )
        PairingRejectionReason.CHALLENGE_REPLAYED -> t(
            "That challenge was already used and cannot be replayed.",
            "Tantangan tersebut sudah digunakan dan tidak dapat dipakai ulang.",
        )
        PairingRejectionReason.WRONG_PRINCIPAL -> t(
            "Principal mismatch. Pairing rejected.",
            "Identitas pengguna tidak cocok. Pemasangan ditolak.",
        )
        PairingRejectionReason.WRONG_PROFILE -> t(
            "Profile mismatch. Pairing rejected.",
            "Profil server tidak cocok. Pemasangan ditolak.",
        )
        PairingRejectionReason.WRONG_RECIPIENT -> t(
            "Recipient ID does not match the active challenge.",
            "ID penerima tidak cocok dengan tantangan aktif.",
        )
        PairingRejectionReason.WRONG_CODE -> t(
            "Challenge code did not match.",
            "Kode tantangan tidak cocok.",
        )
        PairingRejectionReason.SEPARATE_TEST_CONSENT_REQUIRED -> t(
            "Approve the generic test message separately before sending.",
            "Setujui pesan uji umum secara terpisah sebelum mengirim.",
        )
        PairingRejectionReason.RECEIPT_NOT_CONFIRMED -> t(
            "Confirm receipt inside Mythen before enabling routine alerts.",
            "Konfirmasi penerimaan di Mythen sebelum mengaktifkan notifikasi rutin.",
        )
        PairingRejectionReason.EMPTY_EVENT_SELECTION -> t(
            "Select at least one event type.",
            "Pilih minimal satu jenis event.",
        )
        PairingRejectionReason.TEST_SEND_FAILED -> t(
            "Test message could not be sent.",
            "Pesan uji tidak dapat dikirim.",
        )
    }
}
