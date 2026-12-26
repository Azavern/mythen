package com.mythen.android.ui

import com.mythen.android.ssh.LoginMethod
import com.mythen.core.ssh.KeyBoundaryStatus
import com.mythen.core.ssh.SshProblem

internal class SshLabels(private val id: Boolean) {
    private fun t(en: String, indonesia: String) = if (id) indonesia else en

    val back = t("Back", "Kembali")
    val cancel = t("Cancel", "Batal")
    val servers = t("SSH servers", "Server SSH")
    val existing = t("Use an existing VPS", "Gunakan VPS yang ada")
    val add = t("Add server", "Tambah server")
    val newProfile = t("New SSH profile", "Profil SSH baru")
    val editProfile = t("Edit SSH profile", "Ubah profil SSH")
    val editAction = t("Edit profile", "Ubah profil")
    val saveChanges = t("Save changes", "Simpan perubahan")
    val jumpHostLabel = t("ProxyJump / Bastion (optional)", "ProxyJump / Bastion (opsional)")
    val jumpNone = t("Direct connection (no jump host)", "Koneksi langsung (tanpa perantara)")
    val jumpChooseTitle = t("Choose ProxyJump / Bastion", "Pilih ProxyJump / Bastion")
    val jumpHint = t(
        "Tunnel through a verified bastion profile using in-process SSH forwarding (zero local ports opened).",
        "Teruskan koneksi melalui profil bastion terverifikasi di dalam aplikasi (tanpa membuka porta lokal).",
    )
    fun jumpVia(jumpLabel: String) = t("Via $jumpLabel", "Melalui $jumpLabel")
    val jumpPinReady = t("Bastion fingerprint verified", "Sidik jari bastion terverifikasi")
    val jumpPinMissing = t(
        "Verify the bastion server fingerprint before probing or signing in through this jump route.",
        "Verifikasi sidik jari server bastion sebelum meminta sidik jari atau masuk melalui jalur ini.",
    )
    val jumpCycleFiltered = t(
        "Profiles that already route through this server are hidden to prevent loops.",
        "Profil yang sudah melewati server ini disembunyikan agar tidak terjadi putaran.",
    )
    val editPinResetWarning = t(
        "Changing the host address or SSH port clears the saved server fingerprint. You will verify the new server identity before signing in.",
        "Mengubah alamat host atau porta SSH akan menghapus sidik jari server tersimpan. Anda perlu memverifikasi identitas server baru sebelum masuk.",
    )
    val empty = t("Connect to a server you control. Each profile keeps its own account and connection.",
        "Hubungkan server yang Anda kelola. Tiap profil memiliki akun dan koneksi tersendiri.")
    val guide = t("How do I get a VPS?", "Bagaimana cara mendapatkan VPS?")
    val steps = listOf(
        t("A VPS is a rented server. Check monthly fees, backups and cancellation terms before ordering from a provider.",
            "VPS adalah server sewaan. Periksa biaya bulanan, cadangan, dan syarat pembatalan sebelum memesan ke penyedia."),
        t("Choose Ubuntu LTS or Debian Stable for guided setup. Other Linux systems use manual setup. Running a model on the VPS needs enough RAM and disk space for that model.",
            "Pilih Ubuntu LTS atau Debian Stable untuk panduan penyiapan. Linux lain memakai cara manual. Jika model dijalankan di VPS, sesuaikan RAM dan ruang disk dengan kebutuhan model."),
        t("Secure your provider account with two-factor authentication. Test the recovery console before relying on SSH.",
            "Aktifkan autentikasi dua faktor pada akun penyedia. Uji konsol pemulihan sebelum mengandalkan SSH."),
        t("Create the server once. Keep its address, SSH port and account. Check that your phone can reach SSH, including any required VPN.",
            "Buat server satu kali. Catat alamat, porta SSH, dan nama pengguna. Pastikan HP dapat menjangkau SSH, termasuk lewat VPN jika diperlukan."),
        t("Return here with the address and account. Verify the host fingerprint, then register a public key for that account.",
            "Kembali ke sini dengan alamat dan akun. Verifikasi sidik jari server, lalu daftarkan kunci publik untuk akun itu."),
    )
    val localOnly = t("Save the profile on this phone. You can check the server in the next step.",
        "Simpan profil di HP ini. Anda bisa memeriksa server pada langkah berikutnya.")
    val label = t("Profile name", "Nama profil")
    val host = t("Host name or IP address", "Nama host atau alamat IP")
    val port = t("SSH port", "Porta SSH")
    val account = t("SSH account", "Akun SSH")
    val save = t("Save profile", "Simpan profil")
    val connected = t("Connected", "Terhubung")
    val working = t("Working…", "Sedang diproses…")
    val unverified = t("Verify server identity", "Verifikasi identitas server")
    val offline = t("Disconnected", "Terputus")
    val changed = t("Server identity changed. Sign-in blocked.", "Identitas server berubah. Proses masuk diblokir.")
    val probe = t("Request fingerprint", "Minta sidik jari")
    val probeNote = t("Contact this address for its SSH host key. No sign-in details are sent.",
        "Hubungi alamat ini untuk meminta kunci host SSH. Data masuk tidak dikirim.")
    val saved = t("Saved fingerprint", "Sidik jari tersimpan")
    val observed = t("Fingerprint from server", "Sidik jari dari server")
    val compare = t("Ask the server administrator or use your provider’s independent console to get the full SHA256 fingerprint for this algorithm. Stop if you cannot verify it.",
        "Minta sidik jari SHA256 lengkap untuk algoritma ini kepada admin server atau gunakan konsol terpisah dari penyedia. Hentikan jika Anda tidak bisa memverifikasinya.")
    val independent = t("Fingerprint from trusted source", "Sidik jari dari sumber tepercaya")
    val trust = t("Verify and save", "Verifikasi dan simpan")
    val replace = t("Replace saved identity", "Ganti identitas tersimpan")
    val replaceNote = t("Check why the server key changed. Replacing it requires a new sign-in. Revoke the old device key on the previous server.",
        "Periksa penyebab perubahan kunci server. Anda perlu masuk lagi setelah penggantian. Cabut akses kunci perangkat lama di server sebelumnya.")
    val auth = t("Sign-in method", "Metode masuk")
    val noFallback = t("Mythen checks the saved fingerprint at each sign-in. It never switches to a password automatically.",
        "Mythen memeriksa sidik jari tersimpan setiap kali Anda masuk. Mythen tidak pernah beralih ke kata sandi secara otomatis.")
    val generate = t("Create a key on this phone", "Buat kunci di HP ini")
    val deviceNote = t("Use a key just for this profile. Its private part stays in Android Keystore.",
        "Gunakan kunci khusus untuk profil ini. Bagian privatnya tetap di Android Keystore.")
    val enroll = t("Use the provider console to add this public key to the selected account’s authorized_keys. Keep another way to recover access.",
        "Melalui konsol penyedia, tambahkan kunci publik ini ke authorized_keys akun yang dipilih. Siapkan cara lain untuk memulihkan akses.")
    val copy = t("Copy public key", "Salin kunci publik")
    val copied = t("Public key copied", "Kunci publik disalin")
    val enrollCommandTitle = t("Ready-to-paste VPS command", "Perintah siap tempel ke VPS")
    val copyCommand = t("Copy command", "Salin perintah")
    val copiedCommand = t("Command copied", "Perintah disalin")
    val publicKeyOnlyTitle = t("Public key only", "Kunci publik saja")
    fun enrollCommandHint(account: String) = t(
        "Run this on your VPS while signed in as $account (no sudo needed).",
        "Jalankan perintah ini di VPS saat masuk sebagai akun $account (tidak perlu sudo).",
    )
    val pick = t("Choose private key file", "Pilih berkas kunci privat")
    val rememberKeyFile = t(
        "Remember key file location",
        "Simpan lokasi berkas kunci",
    )
    val rememberKeyFileHint = t(
        "Encrypted file reference only. Passphrases are never saved.",
        "Hanya referensi berkas terenkripsi. Frasa sandi tidak disimpan.",
    )
    val tryAnotherWay = t("Try another way", "Coba cara lain")
    val chooseSignInMethod = t("Choose sign-in method", "Pilih metode masuk")
    val quickEncryptedHint = t("Key encrypted? Enter passphrase", "Kunci terenkripsi? Masukkan frasa sandi")
    val showSavedFingerprint = t("Saved fingerprint", "Sidik jari tersimpan")
    fun methodSubtitle(value: LoginMethod, savedKeyName: String?, hasDeviceKey: Boolean) = when (value) {
        LoginMethod.QUICK -> when {
            !savedKeyName.isNullOrBlank() -> savedKeyName
            hasDeviceKey -> t("Android Keystore key", "Kunci Android Keystore")
            else -> t("Saved credential", "Kredensial tersimpan")
        }
        LoginMethod.DEVICE -> t("Protected in Android Keystore", "Dilindungi di Android Keystore")
        LoginMethod.FILE -> t("OpenSSH or PEM file", "Berkas OpenSSH atau PEM")
        LoginMethod.PASSWORD -> t("Not saved after sign-in", "Tidak disimpan setelah masuk")
    }
    val savedKeyReady = t(
        "Saved key ready for quick sign-in",
        "Kunci tersimpan siap untuk login cepat",
    )
    val changeKeyFile = t("Change key file", "Ganti berkas kunci")
    val forgetSavedKey = t("Forget saved location", "Hapus lokasi tersimpan")
    val savedKeyUnavailable = t(
        "Saved key file could not be read. Re-select the private key file.",
        "Berkas kunci tersimpan tidak dapat dibaca. Pilih ulang berkas kunci privat.",
    )
    val file = t("Select a complete OpenSSH or PEM file including BEGIN and END. Choose it again for each sign-in.",
        "Pilih berkas OpenSSH atau PEM lengkap dengan baris BEGIN dan END. Pilih ulang berkas setiap kali masuk.")
    val passphrase = t("Key passphrase, if encrypted", "Frasa sandi jika kunci terenkripsi")
    val password = t("SSH password", "Kata sandi SSH")
    val transient = t("Used for this sign-in only. You will need to enter it again.",
        "Hanya untuk sekali masuk. Anda perlu memasukkannya kembali.")
    val login = t("Sign in", "Masuk")
    val disconnect = t("Disconnect", "Putuskan koneksi")
    val remove = t("Remove local profile", "Hapus profil lokal")
    val removeNote = t("This disconnects the profile and removes its local key. First ensure you have another way in. To revoke access on the server, remove the public key and close old sessions there.",
        "Koneksi profil akan diputus dan kunci lokalnya dihapus. Pastikan ada jalur masuk lain. Untuk mencabut akses di server, hapus kunci publik dan tutup sesi lama di sana.")
    val inspect = t("Review server check", "Tinjau pemeriksaan server")
    val inspectInfo = t("About server check", "Info pemeriksaan server")
    val close = t("Close", "Tutup")
    val confirm = t("Approve this step", "Setujui langkah ini")
    val inspectNote = t("Read the OS, version, architecture and account through the current SSH shell. Check SFTP availability. No administrator rights, file transfer or installation requested.",
        "Baca sistem operasi, versi, arsitektur, dan akun melalui shell SSH saat ini. Periksa ketersediaan SFTP. Tidak ada permintaan hak admin, transfer berkas, atau instalasi.")
    val inspectLimit = t("Network charges may apply. This approval expires in one minute. If interrupted, review the check again.",
        "Biaya jaringan dapat berlaku. Persetujuan kedaluwarsa dalam satu menit. Jika terputus, tinjau ulang pemeriksaan.")
    val expired = t("Review expired. Start a new review.", "Waktu peninjauan habis. Mulai tinjauan baru.")
    val report = t("Server response", "Respons server")
    val os = t("Operating system", "Sistem operasi")
    val arch = t("Architecture", "Arsitektur")
    val sftpOk = t("SFTP available", "SFTP tersedia")
    val sftpMissing = t("SFTP unavailable or unconfirmed", "SFTP tidak tersedia atau belum terkonfirmasi")
    val guidedModeLabel = t("Guided setup supported", "Penyiapan terpandu didukung")
    val manualModeLabel = t("Manual setup mode", "Mode penyiapan manual")
    val capabilityShell = t("Shell", "Shell")
    val capabilityPackage = t("Package info", "Info paket")
    val capabilitySftp = t("SFTP", "SFTP")
    val capabilityAvailable = t("Available", "Tersedia")
    val capabilityUnavailable = t("Unavailable", "Tidak tersedia")
    val keyOnPhoneRecommended = t("Recommended", "Disarankan")
    val copyPublicKey = copy
    val copiedNotice = copied
    val deleteDeviceKey = t("Delete device key", "Hapus kunci perangkat")
    val pickKeyFile = pick
    val passphraseOptional = t("Passphrase (optional)", "Frasa sandi (opsional)")
    val showPassword = t("Show", "Tampilkan")
    val hidePassword = t("Hide", "Sembunyikan")
    val showAllHosts = t("Show all host addresses", "Tampilkan semua alamat host")
    val hideAllHosts = t("Hide all host addresses", "Sembunyikan semua alamat host")
    val showHostAddress = t("Show host address", "Tampilkan alamat host")
    val hideHostAddress = t("Hide host address", "Sembunyikan alamat host")
    val connectButton = login
    val disconnectButton = disconnect
    val cancelButton = cancel
    val inspectPreviewButton = inspect
    val approveInspect = confirm
    val declineInspect = t("Decline", "Tolak")
    val revocationHint = t(
        "If this phone is lost or replaced, remove its public key from authorized_keys on your server and close any active SSH sessions.",
        "Jika HP ini hilang atau diganti, hapus kunci publiknya dari authorized_keys di server Anda dan tutup sesi SSH yang masih aktif.",
    )
    val savedPinLabel = saved
    val observedPinLabel = observed
    val hostChangedWarning = changed

    fun keyBoundaryError(status: KeyBoundaryStatus) = when (status) {
        KeyBoundaryStatus.OK -> ""
        KeyBoundaryStatus.EMPTY -> t(
            "The selected file is empty or could not be read. Choose a valid private key file.",
            "Berkas yang dipilih kosong atau tidak dapat dibaca. Pilih berkas kunci privat yang valid.",
        )
        KeyBoundaryStatus.TOO_LARGE -> t(
            "The selected file is too large for an SSH private key. Choose a valid OpenSSH or PEM key file.",
            "Berkas yang dipilih terlalu besar untuk kunci privat SSH. Pilih berkas kunci OpenSSH atau PEM yang valid.",
        )
        KeyBoundaryStatus.MISSING_BOUNDARIES -> t(
            "Missing BEGIN and END header lines. Select a complete OpenSSH or PEM private key file, not just the base64 body.",
            "Baris header BEGIN dan END tidak ditemukan. Pilih berkas kunci privat OpenSSH atau PEM yang lengkap, bukan hanya isi base64.",
        )
    }

    fun method(value: LoginMethod) = when (value) {
        LoginMethod.QUICK -> t("Quick sign-in", "Login cepat")
        LoginMethod.DEVICE -> t("Phone key", "Kunci di HP ini")
        LoginMethod.FILE -> t("Attach file", "Lampirkan berkas")
        LoginMethod.PASSWORD -> password
    }

    fun problem(value: SshProblem) = when (value) {
        SshProblem.UNREACHABLE -> t("Server unreachable. Check the address, port and network.", "Server tidak terjangkau. Periksa alamat, porta, dan jaringan.")
        SshProblem.HOST_CHANGED -> changed
        SshProblem.DENIED -> t("Sign-in denied. Check the account and its permitted sign-in methods.", "Akses ditolak. Periksa akun dan metode masuk yang diizinkan.")
        SshProblem.INVALID_KEY -> t("Check the private key file, BEGIN and END lines, and passphrase.", "Periksa berkas kunci privat, baris BEGIN dan END, serta frasa sandi.")
        SshProblem.SHELL_DENIED -> t("Shell unavailable. Check account permissions.", "Shell tidak tersedia. Periksa izin akun.")
        SshProblem.UNSUPPORTED -> t("This server or sign-in method is unsupported.", "Server atau metode masuk ini belum didukung.")
        SshProblem.CANCELLED -> t("Cancelled. Start again when ready.", "Dibatalkan. Mulai lagi saat siap.")
        SshProblem.STORAGE -> t("Protected storage unavailable. Unlock your phone and try again.", "Penyimpanan terlindungi tidak tersedia. Buka kunci HP dan coba lagi.")
        SshProblem.TIMEOUT -> t("No response in time. Check the connection.", "Waktu tunggu habis. Periksa koneksi.")
        SshProblem.INVALID_TARGET -> t("Check the profile name, address, port and account.", "Periksa nama profil, alamat, porta, dan akun.")
        SshProblem.WRONG_PIN -> t("Fingerprints do not match. Check with a trusted source.", "Sidik jari berbeda. Periksa sumber tepercaya.")
        SshProblem.DUPLICATE -> t("A profile for this server and account already exists.", "Profil untuk server dan akun ini sudah ada.")
    }
}
