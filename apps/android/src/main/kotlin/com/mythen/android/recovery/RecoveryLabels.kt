package com.mythen.android.recovery

import com.mythen.core.recovery.ArchiveError
import com.mythen.core.recovery.BackupCategory
import com.mythen.core.recovery.CleanupCommitStatus
import com.mythen.core.recovery.CleanupRejectionReason
import com.mythen.core.recovery.RestoreConflictPolicy

internal class RecoveryLabels(private val id: Boolean) {
    private fun t(en: String, indonesia: String) = if (id) indonesia else en

    val back = t("Back", "Kembali")
    val cancel = t("Cancel", "Batal")

    // UI-12 Retention and cleanup
    val retentionHeading = t("Personal Chat history limits", "Batas riwayat Chat pribadi")
    val retentionIntro = t(
        "Limits are off initially. Only closed personal chats in the selected store are eligible. Active threads, temporary chats, audit logs, and shared data stay protected.",
        "Batas mati secara bawaan. Hanya obrolan pribadi yang sudah ditutup di penyimpanan terpilih yang memenuhi syarat. Sesi aktif, chat sementara, catatan audit, dan data bersama tetap dilindungi.",
    )
    val storeLabel = t("History store", "Penyimpanan riwayat")
    val hostOnlinePill = t("Store reachable", "Penyimpanan terhubung")
    val hostOfflinePill = t("Offline (estimate stale)", "Offline (estimasi usang)")
    val ageLimitLabel = t("Time limit (days)", "Batas waktu (hari)")
    val ageLimitHint = t("Example: 30", "Contoh: 30")
    val sizeLimitLabel = t("Storage limit (MB)", "Batas ruang (MB)")
    val sizeLimitHint = t("Example: 100", "Contoh: 100")
    val saveLimits = t("Save limits", "Simpan batas")
    val limitsOffSummary = t(
        "No history limit is active. Available space depends on this device or server.",
        "Tidak ada batas riwayat yang aktif. Ruang tersedia bergantung pada perangkat atau server ini.",
    )
    val cleanupModeLabel = t("Cleanup mode", "Mode pembersihan")
    val askEveryTime = t("Ask every time", "Tanya setiap kali")
    val automaticCleanup = t("Automatic cleanup", "Pembersihan otomatis")
    val autoCleanupWarning = t(
        "Automatic cleanup applies only to this store and current limits. Disabling or changing limits stops future automatic removals immediately.",
        "Pembersihan otomatis hanya berlaku untuk penyimpanan dan batas ini. Mematikan atau mengubah batas langsung menghentikan penghapusan otomatis berikutnya.",
    )
    val revokeAutoNow = t("Revoke automatic cleanup", "Cabut pembersihan otomatis")
    val runAutoCleanupNow = t("Run automatic cleanup now", "Jalankan pembersihan otomatis sekarang")
    val previewCleanup = t("Preview cleanup", "Pratinjau pembersihan")
    val confirmDeleteBatch = t("Delete selected chats", "Hapus chat terpilih")
    val previewTitle = t("Cleanup preview", "Pratinjau pembersihan")
    val selectedChatsCount = t("Selected closed chats", "Chat tertutup terpilih")
    val totalUsage = t("Current usage", "Pemakaian saat ini")
    val recoverableSpace = t("Recoverable space", "Ruang dapat dipulihkan")
    val projectedRemaining = t("Projected remaining", "Perkiraan tersisa")
    val unresolvedExcess = t("Unresolved excess (protected)", "Kelebihan tersisa (dilindungi)")
    val noEligibleChats = t("No closed chats qualify for cleanup.", "Tidak ada chat tertutup yang memenuhi syarat.")
    val confirmedLabel = t("Confirmed removed", "Terkonfirmasi dihapus")
    val retainedLabel = t("Retained", "Dipertahankan")
    val unknownLabel = t("Unknown", "Tidak diketahui")
    val lastResultHeading = t("Last cleanup result", "Hasil pembersihan terakhir")

    fun rejectionReasonText(reason: CleanupRejectionReason): String = when (reason) {
        CleanupRejectionReason.INVALID_POLICY -> t("History limit rule is invalid.", "Aturan batas riwayat tidak valid.")
        CleanupRejectionReason.UNRELIABLE_TIMESTAMP -> t("Timestamps are unreliable. Cleanup paused.", "Waktu pesan tidak dapat diandalkan. Pembersihan dijeda.")
        CleanupRejectionReason.UNRELIABLE_SIZE -> t("Sizes are unreliable. Cleanup paused.", "Ukuran data tidak dapat diandalkan. Pembersihan dijeda.")
        CleanupRejectionReason.ACTIVE_THREAD -> t("Active chats stay protected.", "Obrolan aktif tetap dilindungi.")
        CleanupRejectionReason.WRONG_PRINCIPAL -> t("Account does not match the preview.", "Akun tidak sesuai dengan pratinjau.")
        CleanupRejectionReason.WRONG_WORKSPACE -> t("Workspace does not match the preview.", "Ruang kerja tidak sesuai dengan pratinjau.")
        CleanupRejectionReason.WRONG_STORE -> t("Store does not match the preview.", "Penyimpanan tidak sesuai dengan pratinjau.")
        CleanupRejectionReason.TEMPORARY_EXCLUDED -> t("Temporary chats are excluded from cleanup.", "Chat sementara dikecualikan dari pembersihan.")
        CleanupRejectionReason.AUDIT_EXCLUDED -> t("Audit logs are excluded from cleanup.", "Catatan audit dikecualikan dari pembersihan.")
        CleanupRejectionReason.SHARED_EXCLUDED -> t("Shared chats are excluded from cleanup.", "Chat bersama dikecualikan dari pembersihan.")
        CleanupRejectionReason.CHANGED_BATCH -> t("Chat list changed since preview. Refresh preview.", "Daftar chat berubah sejak pratinjau. Muat ulang pratinjau.")
        CleanupRejectionReason.EXPIRED_TOKEN -> t("Preview expired. Create a new preview.", "Pratinjau kedaluwarsa. Buat pratinjau baru.")
        CleanupRejectionReason.CANCELLED_OR_USED_TOKEN -> t("Preview was cancelled or already used.", "Pratinjau dibatalkan atau sudah dipakai.")
        CleanupRejectionReason.DISCONNECTED -> t("Store is offline. Reconnect first.", "Penyimpanan sedang offline. Sambungkan ulang dulu.")
        CleanupRejectionReason.CONSENT_REVOKED -> t("Cleanup permission is not active.", "Izin pembersihan tidak aktif.")
        CleanupRejectionReason.POLICY_REVISION_CHANGED -> t("Limits changed since preview. Create a new preview.", "Batas berubah sejak pratinjau. Buat pratinjau baru.")
        CleanupRejectionReason.MULTI_CLIENT_UNCHECKED -> t("Cannot verify other clients' activity. Automatic cleanup paused.", "Aktivitas klien lain belum dapat dipastikan. Pembersihan otomatis dijeda.")
    }

    fun cleanupStatusText(status: CleanupCommitStatus): String = when (status) {
        CleanupCommitStatus.NO_ELIGIBLE -> t("Nothing to remove.", "Tidak ada yang dihapus.")
        CleanupCommitStatus.COMMITTED -> t("Cleanup completed.", "Pembersihan selesai.")
        CleanupCommitStatus.PARTIAL_REVOKED -> t(
            "Stopped after revocation. Remaining chats were kept.",
            "Dihentikan setelah pencabutan. Sisa chat dipertahankan.",
        )
        CleanupCommitStatus.PARTIAL_INTERRUPTED -> t(
            "Interrupted. Review confirmed, retained, and unknown counts.",
            "Terputus. Periksa jumlah terkonfirmasi, dipertahankan, dan tidak diketahui.",
        )
        CleanupCommitStatus.REJECTED_CHANGED_BATCH -> t(
            "Preview is out of date because a chat or rule changed. Create a new preview.",
            "Pratinjau sudah usang karena chat atau aturan berubah. Buat pratinjau baru.",
        )
        CleanupCommitStatus.REJECTED_EXPIRED -> t(
            "Preview expired or was cancelled. Nothing was deleted.",
            "Pratinjau kedaluwarsa atau dibatalkan. Tidak ada yang dihapus.",
        )
        CleanupCommitStatus.REJECTED_WRONG_SCOPE -> t(
            "Account or store changed. Nothing was deleted.",
            "Akun atau penyimpanan berubah. Tidak ada yang dihapus.",
        )
        CleanupCommitStatus.REJECTED_DISCONNECTED -> t(
            "Store is offline. Reconnect before cleaning up.",
            "Penyimpanan sedang offline. Sambungkan ulang sebelum membersihkan.",
        )
        CleanupCommitStatus.REJECTED_REVOKED -> t(
            "Confirmation or automatic consent is not active.",
            "Konfirmasi atau izin otomatis tidak aktif.",
        )
        CleanupCommitStatus.REJECTED_UNRELIABLE -> t(
            "Timestamps or sizes are unreliable. Cleanup paused.",
            "Waktu atau ukuran tidak dapat diandalkan. Pembersihan dijeda.",
        )
        CleanupCommitStatus.REJECTED_UNVERIFIED_MULTI_CLIENT -> t(
            "Cannot verify activity from other clients. Automatic cleanup paused.",
            "Aktivitas dari klien lain belum dapat dipastikan. Pembersihan otomatis dijeda.",
        )
    }

    // UI-15 Backup and restore
    val backupScreenTitle = t("Backup and restore", "Cadangan dan pemulihan")
    val createBackupHeading = t("Create encrypted backup", "Buat cadangan terenkripsi")
    val createBackupIntro = t(
        "The entire archive and manifest are encrypted with Argon2id and AES-256-GCM. No plaintext copy is staged on disk.",
        "Seluruh arsip dan manifes dienkripsi dengan Argon2id dan AES-256-GCM. Tidak ada salinan teks biasa di disk.",
    )
    val categoryLabel = t("Categories to include", "Kategori yang disertakan")
    val localChatsUncheckedNote = t(
        "Device-only chats stay unchecked by default. Review transcripts for pasted secrets before exporting.",
        "Chat khusus perangkat tidak dicentang secara bawaan. Periksa isi percakapan dari teks rahasia sebelum mengekspor.",
    )
    val sensitiveTextWarning = t(
        "Warning: selected local chats may contain secrets you pasted yourself. Mythen cannot guarantee detection inside free text.",
        "Peringatan: chat lokal terpilih mungkin berisi rahasia yang Anda tempel sendiri. Mythen tidak dapat menjamin deteksi dalam teks bebas.",
    )
    val excludedSummaryNote = t(
        "Always excluded: passwords, private keys, passphrases, saved key refs, host pins, bot tokens, session handles, automation grants, lock bypass, and pending approvals.",
        "Selalu dikecualikan: kata sandi, kunci privat, passphrase, referensi kunci tersimpan, pin host, token bot, handle sesi, izin otomatisasi, pintasan kunci, dan persetujuan tertunda.",
    )
    val passphraseLabel = t("Backup passphrase (min 10 characters)", "Passphrase cadangan (min 10 karakter)")
    val passphraseLostWarning = t(
        "Mythen has no master recovery key. If you lose this passphrase, the backup cannot be opened.",
        "Mythen tidak punya kunci pemulihan utama. Jika passphrase ini hilang, cadangan tidak dapat dibuka.",
    )
    val exportButton = t("Export encrypted backup", "Ekspor cadangan terenkripsi")
    val exportingText = t("Encrypting backup...", "Mengenkripsi cadangan...")

    val restoreHeading = t("Restore from backup", "Pulihkan dari cadangan")
    val restoreIntro = t(
        "Validate an encrypted backup before changing any data. Restored VPS profiles always stay inactive and require fresh host verification and sign-in.",
        "Validasi cadangan terenkripsi sebelum mengubah data apa pun. Profil VPS yang dipulihkan selalu nonaktif dan memerlukan verifikasi host serta masuk ulang.",
    )
    val conflictPolicyLabel = t("When an item already exists", "Jika item sudah ada")
    val openArchiveButton = t("Open encrypted backup", "Buka cadangan terenkripsi")
    val validatingText = t("Validating archive...", "Memvalidasi arsip...")
    val reviewRestoreTitle = t("Review restore", "Tinjau pemulihan")
    val restoreCountsLabel = t("Available items", "Item tersedia")
    val restoreExclusionsLabel = t("Excluded by security policy", "Dikecualikan oleh kebijakan keamanan")
    val strippedFieldsLabel = t("Stripped untrusted fields", "Field tidak tepercaya yang dibuang")
    val collisionsLabel = t("Conflicts detected", "Konflik terdeteksi")
    val safetyGuaranteeNote = t(
        "Connections started: 0 · Host pins restored: 0 · Credentials restored: 0 · Approvals restored: 0 · Auto-cleanup grants: 0",
        "Koneksi dimulai: 0 · Pin host dipulihkan: 0 · Kredensial dipulihkan: 0 · Persetujuan dipulihkan: 0 · Izin otomatis: 0",
    )
    val confirmRestore = t("Restore selected categories", "Pulihkan kategori terpilih")
    val restoreEmptyHint = t(
        "Select at least one category to export or restore.",
        "Pilih minimal satu kategori untuk mengekspor atau memulihkan.",
    )
    val partialFileWarning = t(
        "Write did not finish. A partial file may remain at the chosen destination; it is not a valid backup.",
        "Penulisan tidak selesai. File sebagian mungkin tersisa di lokasi tujuan dan bukan cadangan yang valid.",
    )
    val restoreSuccessNote = t(
        "Restore finished. Existing data was protected and imported profiles remain disconnected until you verify each server.",
        "Pemulihan selesai. Data yang ada tetap terlindungi dan profil impor tetap terputus sampai Anda memverifikasi tiap server.",
    )
    val restoreCancelledNote = t(
        "Restore cancelled. Your existing data is unchanged.",
        "Pemulihan dibatalkan. Data Anda tidak berubah.",
    )
    val exportSuccessNote = t(
        "Encrypted backup saved to the chosen destination.",
        "Cadangan terenkripsi berhasil disimpan ke lokasi tujuan.",
    )

    fun categoryTitle(category: BackupCategory): String = when (category) {
        BackupCategory.SETTINGS -> t("App settings", "Pengaturan aplikasi")
        BackupCategory.SSH_PROFILES -> t("VPS profiles (no keys or pins)", "Profil VPS (tanpa kunci atau pin)")
        BackupCategory.DEVICE_CHATS -> t("Device-only Chat history", "Riwayat Chat khusus perangkat")
    }

    fun conflictPolicyTitle(policy: RestoreConflictPolicy): String = when (policy) {
        RestoreConflictPolicy.KEEP_EXISTING -> t("Keep existing", "Pertahankan")
        RestoreConflictPolicy.SKIP_IDENTICAL -> t("Skip identical", "Lewati sama")
        RestoreConflictPolicy.IMPORT_COPY -> t("Import copy", "Impor salinan")
    }

    fun archiveErrorText(error: ArchiveError): String = when (error) {
        ArchiveError.EMPTY_CATEGORY_SELECTION -> t(
            "Select at least one category.",
            "Pilih minimal satu kategori.",
        )
        ArchiveError.WEAK_PASSPHRASE -> t(
            "Use a passphrase with at least 10 characters and varied symbols.",
            "Gunakan passphrase minimal 10 karakter dengan variasi karakter.",
        )
        ArchiveError.OVERSIZED_INPUT -> t(
            "This file exceeds the safe size limit and was rejected before unlocking.",
            "File ini melewati batas ukuran aman dan ditolak sebelum dibuka.",
        )
        ArchiveError.TRUNCATED_ARCHIVE -> t(
            "This backup file is incomplete or truncated. Existing data is unchanged.",
            "File cadangan tidak lengkap atau terpotong. Data Anda tidak berubah.",
        )
        ArchiveError.INVALID_MAGIC -> t(
            "This file is not a supported Mythen encrypted backup.",
            "File ini bukan cadangan terenkripsi Mythen yang didukung.",
        )
        ArchiveError.UNSUPPORTED_VERSION -> t(
            "This backup version is not supported by this build.",
            "Versi cadangan ini tidak didukung oleh versi aplikasi ini.",
        )
        ArchiveError.INVALID_KDF_PARAMS -> t(
            "Archive security parameters are invalid or unsafe.",
            "Parameter keamanan arsip tidak valid atau tidak aman.",
        )
        ArchiveError.AUTHENTICATION_FAILED -> t(
            "We could not open this backup. Check the file and passphrase. Your existing data is unchanged.",
            "Cadangan ini tidak dapat dibuka. Periksa file dan passphrase. Data Anda tidak berubah.",
        )
        ArchiveError.CORRUPT_PAYLOAD,
        ArchiveError.FORBIDDEN_STRUCTURE,
        -> t(
            "Backup contents failed validation. Existing data is unchanged.",
            "Isi cadangan gagal divalidasi. Data Anda tidak berubah.",
        )
        ArchiveError.WRITE_FAILED -> t(
            "Storage operation incomplete. Check the file and imported categories before retrying. Some items may already be saved.",
            "Penyimpanan belum selesai. Periksa berkas dan kategori impor sebelum mencoba lagi. Sebagian data mungkin sudah tersimpan.",
        )
        ArchiveError.CANCELLED,
        ArchiveError.INTERRUPTED,
        -> t(
            "Operation was cancelled or interrupted. Existing data is unchanged.",
            "Operasi dibatalkan atau terputus. Data Anda tidak berubah.",
        )
    }

    fun retentionErrorText(key: String): String = when (key) {
        "limit_write_failed" -> t("Could not save limits.", "Batas tidak dapat disimpan.")
        "max_age_days_must_be_positive", "invalid_age_limit" -> t(
            "Enter a positive whole number of days.",
            "Masukkan jumlah hari bulat positif.",
        )
        "max_total_bytes_must_be_positive", "invalid_size_limit" -> t(
            "Enter a positive storage limit in MB.",
            "Masukkan batas penyimpanan positif dalam MB.",
        )
        "enable_limit_before_auto" -> t(
            "Enable and save at least one limit before turning on automatic cleanup.",
            "Aktifkan dan simpan minimal satu batas sebelum menyalakan pembersihan otomatis.",
        )
        "REJECTED_REVOKED" -> t(
            "Automatic cleanup is off. Preview and confirm cleanup manually.",
            "Pembersihan otomatis mati. Pratinjau dan konfirmasi pembersihan secara manual.",
        )
        else -> t("Retention check failed: $key", "Pemeriksaan batas gagal: $key")
    }

    fun exclusionLabel(key: String): String = when (key) {
        "credentials", "passwords", "ssh_passwords" -> t("passwords", "kata sandi")
        "private_keys" -> t("private keys", "kunci privat")
        "passphrases" -> t("passphrases", "passphrase")
        "saved_key_uris", "saved_key_refs" -> t("saved key locations", "lokasi kunci tersimpan")
        "host_pins" -> t("host pins", "pin host")
        "bot_tokens" -> t("bot tokens", "token bot")
        "session_handles" -> t("session handles", "handle sesi")
        "automation_grants", "auto_cleanup_grants" -> t("automation grants", "izin otomatisasi")
        "lock_bypass" -> t("lock bypass", "pintasan kunci")
        "pending_approvals" -> t("pending approvals", "persetujuan tertunda")
        "vps_chats" -> t("VPS chats", "chat VPS")
        "temporary_chats" -> t("temporary chats", "chat sementara")
        else -> key.replace('_', ' ')
    }

    fun conflictResolutionLabel(resolution: String): String = when (resolution) {
        "KEEP_EXISTING" -> conflictPolicyTitle(RestoreConflictPolicy.KEEP_EXISTING)
        "SKIP_IDENTICAL" -> conflictPolicyTitle(RestoreConflictPolicy.SKIP_IDENTICAL)
        "IMPORT_COPY" -> conflictPolicyTitle(RestoreConflictPolicy.IMPORT_COPY)
        else -> resolution.replace('_', ' ').lowercase()
    }

    fun formatMb(bytes: Long): String {
        val mb = bytes.toDouble() / 1_000_000.0
        return String.format(java.util.Locale.ROOT, "%.1f MB", mb)
    }
}
