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

    fun summaryText(summaryKey: String): String = when (summaryKey) {
        "ssh.connection.established" -> t("SSH connection established", "Koneksi SSH terhubung")
        "ssh.connection.dropped" -> t("SSH connection dropped", "Koneksi SSH terputus")
        "ssh.host_identity.changed" -> t("Host identity changed; login stopped", "Identitas host berubah; login dihentikan")
        "agent.input.requested" -> t("Agent waiting for your input", "Agen menunggu masukan Anda")
        "agent.adapter.fallback" -> t("Agent returned to terminal mode", "Agen kembali ke mode terminal")
        "chat.save.unresolved" -> t("Chat reply not yet saved", "Balasan Chat belum tersimpan")
        "chat.save.recovered" -> t("Chat reply saved on retry", "Balasan Chat tersimpan saat dicoba ulang")
        else -> summaryKey
    }

    val senderConfigLabel = t("sender.py (0600 config)", "sender.py (konfigurasi 0600)")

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
        "Telegram stays off by default. Your bot sends generic messages directly from your VPS. Telegram sees delivery metadata and timing.",
        "Telegram nonaktif secara bawaan. Bot Anda mengirim pesan umum langsung dari VPS. Telegram dapat melihat metadata dan waktu pengiriman.",
    )
    val server = t("Selected VPS", "VPS terpilih")
    val noServer = t("Connect a VPS in Sessions first.", "Hubungkan VPS di Sesi terlebih dahulu.")
    val recipientIdLabel = t("Private chat ID", "ID chat pribadi")
    val check = t("Check configuration on the VPS", "Periksa konfigurasi di VPS")
    val checkAgain = t(
        "Reconnect and check the VPS configuration. An interrupted operation may have taken effect. Do not repeat a test without checking Telegram.",
        "Sambungkan ulang dan periksa konfigurasi VPS. Operasi yang terputus mungkin sudah berjalan. Periksa Telegram sebelum mengulang uji.",
    )
    val remoteActive = t(
        "Delivery is already enabled on the VPS. To pair again, disable this route first. This phone has not adopted its permissions.",
        "Pengiriman sudah aktif di VPS. Matikan jalur ini sebelum memasangkan ulang. HP ini belum mengambil alih izin pengirimannya.",
    )
    val pending = t("The VPS has not confirmed deactivation.", "VPS belum mengonfirmasi penonaktifan.")
    val checking = t("Waiting for the VPS…", "Menunggu VPS…")
    val startVerification = t("Create one-use code", "Buat kode sekali pakai")
    val challengeCodeLabel = t("One-use code", "Kode sekali pakai")
    val enterChallengeInput = t(
        "Send just this code to your dedicated bot in a private Telegram chat within five minutes. Return and check. The VPS reads the first 100 pending bot updates without clearing them. It checks the sender and code locally.",
        "Kirim hanya kode ini ke bot khusus Anda dalam chat pribadi Telegram dalam lima menit. Kembali lalu periksa. VPS membaca 100 pembaruan bot pertama yang tertunda tanpa menghapusnya. Pengirim dan kode diperiksa di VPS.",
    )
    val proofMissing = t(
        "No matching private message found. Check the account, code and bot. A webhook or another reader may prevent verification.",
        "Pesan pribadi yang sesuai belum ditemukan. Periksa akun, kode, dan bot. Webhook atau pembaca lain dapat menghalangi verifikasi.",
    )
    val verifyChallenge = t("Check private message on VPS", "Periksa pesan pribadi di VPS")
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
    val disableAlertsOnline = t("Disable alerts on VPS", "Matikan notifikasi di VPS")
    val disableAlertsOffline = t("Disable while offline", "Matikan saat offline")
    val pendingDeactivationWarning = t(
        "Alerts may continue. Set enabled to false in ~/.config/mythen/telegram.json on the VPS, then check server status. You can also revoke the bot token via BotFather.",
        "Notifikasi mungkin masih terkirim. Atur enabled menjadi false di ~/.config/mythen/telegram.json pada VPS, lalu periksa status server. Anda juga bisa mencabut token bot lewat BotFather.",
    )
    val acknowledgeDeactivation = t("Check server status", "Periksa status server")
    val needsVerifiedHook = t(
        "1. Create a dedicated bot in BotFather, without a webhook. Prepare Python 3 on the selected Linux VPS.\n2. In its private console create ~/.config/mythen (0700) and telegram.json (0600). Use a JSON object with bot_token (string), recipient_id (your positive numeric private chat ID) and enabled (false). Never paste the token in Mythen.\n3. Check the file over SSH. Only the configuration status and private ID return to this phone.",
        "1. Buat bot khusus di BotFather tanpa webhook. Siapkan Python 3 di VPS Linux terpilih.\n2. Di konsol privatnya buat ~/.config/mythen (0700) dan telegram.json (0600). Isi objek JSON dengan bot_token (teks), recipient_id (angka positif ID chat pribadi Anda) dan enabled (false). Jangan masukkan token ke Mythen.\n3. Periksa berkas lewat SSH. Hanya status konfigurasi dan ID pribadi yang ditampilkan di HP.",
    )
    val enableScope = t(
        "Enabling updates telegram.json on this VPS for the selected events and records delivery IDs in telegram.json.events. Device events require this verified SSH connection. With Mythen closed, only your separately configured VPS event hook can send alerts. Disable to revoke the route.",
        "Aktivasi memperbarui telegram.json di VPS untuk peristiwa terpilih dan mencatat ID pengiriman di telegram.json.events. Peristiwa HP memerlukan koneksi SSH ini. Saat Mythen ditutup, hanya pemicu peristiwa yang Anda pasang sendiri di VPS yang dapat mengirim notifikasi. Matikan untuk mencabut izin.",
    )
    val disableScope = t(
        "Online disable changes enabled to false in telegram.json and invalidates pending deliveries. Previous messages may remain in Telegram.",
        "Penonaktifan daring mengubah enabled ke false di telegram.json dan membatalkan pengiriman tertunda. Pesan sebelumnya mungkin tetap ada di Telegram.",
    )
    val uncertain = t("Delivery uncertain. Check Telegram before retrying.", "Pengiriman belum pasti. Periksa Telegram sebelum mencoba lagi.")
    val limited = t("Rate limited. No automatic retry.", "Batas pengiriman tercapai. Tidak diulang otomatis.")
    val accepted = t("Accepted by Telegram. Receipt unconfirmed.", "Diterima layanan Telegram. Penerimaan di chat belum dikonfirmasi.")
    val failed = t("Delivery failed. Check the configuration before trying again.", "Pengiriman gagal. Periksa konfigurasi sebelum mencoba lagi.")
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
