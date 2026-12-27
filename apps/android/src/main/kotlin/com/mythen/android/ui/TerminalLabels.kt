package com.mythen.android.ui

import com.mythen.android.terminal.ContinuityBannerNotice
import com.mythen.android.terminal.ContinuityNoticeKind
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
    val persistentBadge = t("Persistent (tmux)", "Tetap (tmux)")
    val persistentHint = t(
        "Runs inside tmux on your VPS. Disconnecting keeps commands alive for later reattachment.",
        "Berjalan di dalam tmux pada VPS Anda. Memutus tampilan membiarkan perintah tetap jalan untuk disambung lagi.",
    )
    val temporaryBadge = t("Temporary", "Sementara")
    val temporaryHint = t(
        "Disconnect may end this session. Reattach is not guaranteed.",
        "Memutus koneksi dapat mengakhiri sesi ini. Sambung ulang tidak dijamin.",
    )
    val writerBadge = t("Active controller", "Pengendali aktif")
    val readOnlyRoleBadge = t("Read-only view", "Tampilan hanya baca")
    val claimController = t("Claim writer", "Ambil kendali")
    val releaseController = t("Release writer", "Lepas kendali")
    val readOnlyControllerNotice = t(
        "Another controller is active or write control was released. This view is strictly read-only until control is transferred at idle.",
        "Pengendali lain sedang aktif atau kendali tulis telah dilepas. Tampilan ini hanya baca sampai kendali dialihkan saat sesi diam.",
    )

    // Launch mode choice and FR-046 temporary fallback
    val launchModeTitle = t("Choose session lifetime", "Pilih masa hidup sesi")
    val launchProbingTmux = t("Checking tmux availability on server…", "Memeriksa ketersediaan tmux di server…")
    fun launchTmuxVerified(version: String) = t(
        "$version verified. Persistent sessions survive network drops and phone restarts.",
        "$version terverifikasi. Sesi tetap bertahan saat jaringan putus atau aplikasi dimulai ulang.",
    )
    val launchTmuxMissing = t(
        "tmux was not detected on this server. Mythen never installs packages without separate setup approval.",
        "tmux tidak terdeteksi di server ini. Mythen tidak pernah memasang paket tanpa persetujuan penyiapan terpisah.",
    )
    val launchTaskLabel = t("Session label (optional)", "Label sesi (opsional)")
    val launchTaskPlaceholder = t("Build, Codex, Logs…", "Build, Codex, Log…")
    val launchPersistentAction = t("Start persistent (tmux)", "Mulai sesi tetap (tmux)")
    val launchTemporaryAction = t("Start temporary shell", "Mulai shell sementara")
    val fallbackDialogTitle = t("Persistent tmux unavailable", "Sesi tetap tmux belum tersedia")
    val fallbackDialogBody = t(
        "tmux could not be verified on this server. A temporary session may stop running work if your phone disconnects. Mythen will not install tmux automatically.",
        "tmux belum dapat diverifikasi di server ini. Sesi sementara dapat menghentikan pekerjaan jika koneksi HP terputus. Mythen tidak memasang tmux secara otomatis.",
    )
    val fallbackConfirmTemporary = t("Continue with temporary session", "Lanjutkan dengan sesi sementara")

    // Surviving sessions reattach banner
    val survivingTitle = t("Surviving tmux sessions", "Sesi tmux yang bertahan")
    val survivingSubtitle = t(
        "Reconnect and verify host identity before reattaching. Uncertain previous sends are never replayed.",
        "Hubungkan server dan verifikasi identitas sebelum menyambung ulang. Input sebelumnya yang belum pasti tidak pernah dikirim ulang.",
    )
    val survivingConnectFirst = t("Sign in to server first", "Masuk ke server lebih dulu")
    val reattachAction = t("Reattach", "Sambung ulang")
    val reattachAllAction = t("Reattach all", "Sambung ulang semua")
    val dismissLocator = t("Forget locator", "Hapus penanda")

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

    // VT100 / TUI display controls
    val fullScreenEnter = t("Full screen", "Layar penuh")
    val fullScreenExit = t("Exit full screen", "Keluar layar penuh")
    val selectCopyModeOn = t("Copy view", "Mode salin")
    val selectCopyModeOff = t("TUI grid", "Layar TUI")
    val fitWidthOn = t("Fit width", "Pas lebar")
    val fitWidthOff = t("Pan 100 cols", "Geser 100 kol")
    val fontSmaller = t("Decrease terminal font size", "Perkecil huruf terminal")
    val fontLarger = t("Increase terminal font size", "Perbesar huruf terminal")
    val altScreenPill = t("TUI alt screen", "Layar TUI penuh")
    val appCursorPill = t("App cursor", "Kursor aplikasi")
    val bracketPastePill = t("Bracket paste", "Tempel terkurung")
    val showComposer = t("Show input box", "Tampilkan kotak ketik")
    val hideComposer = t("Hide input box", "Sembunyikan kotak ketik")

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
    val keyCtrlActive = t("Ctrl on (type next key)", "Ctrl aktif (ketik tombol berikutnya)")
    val keyAlt = "Alt"
    val keyAltActive = t("Alt on (prefixes ESC)", "Alt aktif (awalan ESC)")
    val keyCtrlAltActive = t("Ctrl+Alt on", "Ctrl+Alt aktif")
    val keyCtrlC = "Ctrl+C"
    val keyCtrlD = "Ctrl+D"
    val keyHome = "Home"
    val keyEnd = "End"
    val keyPgUp = "PgUp"
    val keyPgDn = "PgDn"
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

    // Disconnect vs End remote session confirmation (FR-047)
    val disconnect = t("Disconnect", "Putuskan")
    val disconnectDialogTitle = t("Disconnect terminal?", "Putuskan terminal?")
    val persistentDisconnectDialogTitle = t("Disconnect or end tmux session?", "Putuskan tampilan atau akhiri sesi tmux?")
    val persistentDisconnectDialogBody = t(
        "Disconnecting detaches only this phone and leaves the remote tmux session running so you can reattach later. Ending sends tmux kill-session to stop the remote session.",
        "Memutus koneksi hanya melepas tampilan di HP ini dan membiarkan sesi tmux di VPS tetap berjalan agar bisa disambung lagi nanti. Mengakhiri sesi mengirim tmux kill-session untuk menghentikan sesi di server.",
    )
    val detachKeepRunning = t("Disconnect (keep running in tmux)", "Putuskan (tetap jalan di tmux)")
    val detachAndHideCard = t("Disconnect & close card (keep running)", "Putuskan & tutup kartu (tetap jalan)")
    val endRemoteSessionAction = t("End remote session (stop tmux)", "Akhiri sesi di server (hentikan tmux)")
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

    fun continuityNoticeText(notice: ContinuityBannerNotice): String {
        val target = "${notice.hostLabel} / ${notice.taskLabel}"
        return when (notice.kind) {
            ContinuityNoticeKind.REATTACHED_READ_ONLY -> t(
                "$target reattached in read-only mode because another controller is active.",
                "$target disambung ulang dalam mode hanya baca karena pengendali lain sedang aktif.",
            )
            ContinuityNoticeKind.REATTACHED_UNCERTAIN_NOT_REPLAYED -> t(
                "$target reattached. Previous input with uncertain delivery was not replayed.",
                "$target disambung ulang. Input sebelumnya yang belum pasti terkirim tidak dikirim ulang.",
            )
            ContinuityNoticeKind.REATTACH_REBOOTED -> t(
                "$target was invalidated because the server rebooted. Refused reattach to protect against reused names.",
                "$target tidak lagi berlaku karena server dimulai ulang. Sambung ulang ditolak demi mencegah salah sasaran.",
            )
            ContinuityNoticeKind.REATTACH_PIN_MISMATCH -> t(
                "Refused reattach to $target because the server fingerprint changed. Verify host identity first.",
                "Sambung ulang ke $target ditolak karena sidik jari server berubah. Verifikasi identitas server lebih dulu.",
            )
            ContinuityNoticeKind.REATTACH_IDENTITY_MISMATCH -> t(
                "Refused reattach to $target because the remote tmux session identity no longer matches.",
                "Sambung ulang ke $target ditolak karena identitas sesi tmux di server tidak lagi cocok.",
            )
            ContinuityNoticeKind.REATTACH_ENDED -> t(
                "$target has already ended on the server.",
                "$target sudah berakhir di server.",
            )
            ContinuityNoticeKind.REATTACH_UNREACHABLE -> t(
                "Could not verify $target right now. Check the SSH connection and try reattaching again.",
                "Belum dapat memverifikasi $target saat ini. Periksa koneksi SSH lalu coba sambung ulang lagi.",
            )
            ContinuityNoticeKind.STOP_CONFIRMED -> t(
                "$target was stopped on the server. Detached background child processes outside tmux may survive.",
                "$target telah dihentikan di server. Proses latar belakang di luar tmux mungkin masih berjalan.",
            )
            ContinuityNoticeKind.STOP_UNKNOWN -> t(
                "Connection dropped before stop confirmation for $target. Remote status is unknown; reconnect to check whether tmux is still running.",
                "Koneksi terputus sebelum konfirmasi penghentian $target diterima. Status di server belum diketahui; hubungkan ulang untuk memeriksa apakah tmux masih berjalan.",
            )
            ContinuityNoticeKind.STOP_REFUSED_READ_ONLY -> t(
                "Cannot end $target from a read-only view. Claim active controller authority at idle first.",
                "Tidak dapat mengakhiri $target dari tampilan hanya baca. Ambil kendali aktif saat sesi diam terlebih dahulu.",
            )
            ContinuityNoticeKind.STOP_REFUSED_REBOOTED -> t(
                "Server reboot detected for $target. Refused kill command on a potentially reused session name.",
                "Server terdeteksi telah dimulai ulang untuk $target. Perintah henti ditolak agar tidak mengenai nama sesi yang dipakai ulang.",
            )
            ContinuityNoticeKind.STOP_FAILED -> t(
                "Could not confirm termination of $target. Reconnect and inspect the server.",
                "Tidak dapat mengonfirmasi penghentian $target. Hubungkan ulang dan periksa server.",
            )
            ContinuityNoticeKind.CONTROLLER_CLAIMED -> t(
                "This phone is now the active writer for $target.",
                "HP ini sekarang menjadi pengendali tulis aktif untuk $target.",
            )
            ContinuityNoticeKind.CONTROLLER_RELEASED -> t(
                "Write control released for $target. This view is now read-only.",
                "Kendali tulis dilepas untuk $target. Tampilan ini sekarang hanya baca.",
            )
            ContinuityNoticeKind.CONTROLLER_REFUSED_BUSY -> t(
                "Cannot claim writer control while another client or pending input is active on $target.",
                "Belum dapat mengambil kendali tulis selama klien lain atau antrean input masih aktif pada $target.",
            )
        }
    }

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
