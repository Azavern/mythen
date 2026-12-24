package com.mythen.android.ui

import com.mythen.core.ssh.SshProblem

internal class TerminalLabels(private val id: Boolean) {
    private fun t(en: String, indonesia: String) = if (id) indonesia else en

    // Navigation and entry points
    val openTerminal = t("Open terminal", "Buka terminal")
    val newTerminal = t("New terminal", "Terminal baru")
    val back = t("Back", "Kembali")
    val switchSession = t("Switch session", "Ganti sesi")
    val sessions = t("Active sessions", "Sesi aktif")
    val expandSessions = t("Expand active sessions", "Bentangkan sesi aktif")
    val collapseSessions = t("Collapse active sessions", "Ciutkan sesi aktif")
    val noSessions = t("No terminal sessions open yet.", "Belum ada sesi terminal yang terbuka.")
    val chooseServerForTerminal = t("Open new terminal on", "Buka terminal baru di")

    // UI-06 layout picker and labels
    val layoutLabel = t("Session layout", "Tata letak sesi")
    val layoutGrouped = t("Grouped panel", "Panel terkelompok")
    val layoutTabs = t("Quick tabs", "Tab cepat")
    val layoutList = t("Persistent list", "Daftar tetap")
    val alertWaiting = t("Attention needed", "Perlu perhatian")
    fun hostGroupFormat(host: String) = t("Host: $host", "Host: $host")
    val accountPrefix = t("Account", "Akun")
    val taskPrefix = t("Task", "Tugas")

    // UI-05 status and lifetime notices
    val temporaryBadge = t("Temporary", "Sementara")
    val temporaryHint = t(
        "Disconnect may end this session. Reattach is not guaranteed.",
        "Memutus koneksi dapat mengakhiri sesi ini. Sambung ulang tidak dijamin.",
    )
    val statusOpening = t("Opening…", "Membuka…")
    val statusActive = t("Active", "Aktif")
    val statusDisconnected = t("Disconnected (read-only)", "Terputus (hanya baca)")
    val statusEnded = t("Ended (read-only)", "Berakhir (hanya baca)")
    val statusFailed = t("Failed to open", "Gagal membuka")
    val readOnlyNotice = t(
        "This session is read-only. Input is not replayed automatically.",
        "Sesi ini hanya baca. Input tidak dikirim ulang secara otomatis.",
    )
    val autoScrollOn = t("Follow output", "Ikuti output")
    val autoScrollOff = t("Scroll paused", "Gulir dijeda")
    val emptyOutput = t(
        "Terminal ready. Enter a command below.",
        "Terminal siap. Ketik perintah di bawah.",
    )
    fun truncatedNotice(droppedLines: Long, droppedBytes: Long) = t(
        "Older output trimmed ($droppedLines line(s), $droppedBytes byte(s) dropped).",
        "Output lama dipangkas ($droppedLines baris, $droppedBytes byte dihapus).",
    )
    fun sanitizedNotice(clipboardCount: Int, linkCount: Int, controlCount: Int): String {
        val parts = buildList {
            if (clipboardCount > 0) {
                add(t("$clipboardCount clipboard sequence(s)", "$clipboardCount urutan papan klip"))
            }
            if (linkCount > 0) {
                add(t("$linkCount link(s)", "$linkCount tautan"))
            }
            if (controlCount > 0) {
                add(t("$controlCount control sequence(s)", "$controlCount urutan kontrol"))
            }
        }
        val detail = if (parts.isEmpty()) "" else " (${parts.joinToString(", ")})"
        return t(
            "Unsafe terminal sequences blocked$detail.",
            "Urutan terminal tidak aman diblokir$detail.",
        )
    }
    val inputPausedNotice = t(
        "Input queue is full. Wait before sending more.",
        "Antrean input penuh. Tunggu sebelum mengirim lagi.",
    )
    val copyOutput = t(
        "Select text in the output pane to copy",
        "Pilih teks di layar output untuk menyalin",
    )
    val clearScreen = t("Clear", "Bersihkan")
    val clearScreenContentDescription = t("Clear terminal screen", "Bersihkan layar terminal")

    // Input and special keys
    val commandHint = t("Type command or text…", "Ketik perintah atau teks…")
    val send = t("Send", "Kirim")
    val sendContentDescription = t("Send input to this terminal", "Kirim input ke terminal ini")
    val keyEsc = "Esc"
    val keyTab = "Tab"
    val keyCtrl = "Ctrl"
    val keyCtrlActive = t("Ctrl on", "Ctrl aktif")
    val keyCtrlC = "Ctrl+C"
    val keyUp = t("Up arrow", "Panah atas")
    val keyDown = t("Down arrow", "Panah bawah")
    val keyLeft = t("Left arrow", "Panah kiri")
    val keyRight = t("Right arrow", "Panah kanan")
    val keyPaste = t("Paste", "Tempel")
    val clipboardEmpty = t("Clipboard is empty", "Papan klip kosong")
    val resizeLabel = t("Resize", "Ubah ukuran")

    // Paste preview and frozen paste safety
    val pastePreviewTitle = t("Preview paste", "Pratinjau tempel")
    val pasteTargetLabel = t("Destination", "Tujuan")
    fun pasteLinesLabel(count: Int) = t("$count line(s)", "$count baris")
    val pasteConfirm = t("Send paste", "Kirim tempel")
    val pasteCancel = t("Cancel", "Batal")
    val pasteFrozenTitle = t("Paste paused after switch", "Tempel dijeda setelah pindah sesi")
    val pasteFrozenBody = t(
        "You switched away while this paste was waiting. Return to the target session to review or cancel it. Nothing was sent.",
        "Anda berpindah sesi saat tempel ini menunggu. Kembali ke sesi tujuan untuk meninjau atau membatalkannya. Tidak ada teks yang dikirim.",
    )
    val pasteReturnToTarget = t("Return to target", "Kembali ke sesi tujuan")

    // Disconnect confirmation
    val disconnect = t("Disconnect", "Putuskan")
    val disconnectDialogTitle = t("Disconnect terminal?", "Putuskan terminal?")
    val disconnectDialogBody = t(
        "Disconnecting closes the temporary shell process on the VPS, so running work may stop. Choose whether to remove this session from the list or keep its output read-only.",
        "Memutus koneksi akan menutup proses shell sementara di VPS sehingga pekerjaan yang berjalan dapat berhenti. Pilih untuk menghapus sesi ini dari daftar atau menyimpan outputnya sebagai hanya baca.",
    )
    val confirmDisconnect = t("Disconnect session", "Putuskan sesi")
    val disconnectAndRemove = t("Disconnect & remove", "Putuskan & hapus")
    val keepReadOnly = t("Disconnect only (read-only)", "Putuskan saja (hanya baca)")
    val removeSession = t("Remove session", "Hapus sesi")
    val removeSessionContentDescription = t("Remove terminal session", "Hapus sesi terminal")
    val cancel = t("Cancel", "Batal")

    // Host privacy labels
    val showAllHosts = t("Show all host addresses", "Tampilkan semua alamat host")
    val hideAllHosts = t("Hide all host addresses", "Sembunyikan semua alamat host")
    val showHostAddress = t("Show host address", "Tampilkan alamat host")
    val hideHostAddress = t("Hide host address", "Sembunyikan alamat host")

    fun errorText(problem: SshProblem) = when (problem) {
        SshProblem.UNREACHABLE -> t(
            "Server unreachable. Check the address, port and network.",
            "Server tidak terjangkau. Periksa alamat, porta, dan jaringan.",
        )
        SshProblem.SHELL_DENIED -> t(
            "Shell unavailable. Check account permissions.",
            "Shell tidak tersedia. Periksa izin akun.",
        )
        SshProblem.CANCELLED -> t(
            "Cancelled. Start again when ready.",
            "Dibatalkan. Mulai lagi saat siap.",
        )
        SshProblem.TIMEOUT -> t(
            "No response in time. Check the connection.",
            "Waktu tunggu habis. Periksa koneksi.",
        )
        SshProblem.UNSUPPORTED -> t(
            "This server or terminal feature is unsupported.",
            "Server atau fitur terminal ini belum didukung.",
        )
        else -> t(
            "Could not complete the terminal action. Check the connection and try again.",
            "Tidak dapat menyelesaikan tindakan terminal. Periksa koneksi dan coba lagi.",
        )
    }
}
