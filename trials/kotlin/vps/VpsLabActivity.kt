package local.mythen.trial.kotlinapp

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.EditText
import java.util.Arrays
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Temporary real-VPS SSH trial. Credentials live in memory only, never touch disk or logs,
 * and are wiped whenever the app goes to background or disconnects.
 */
class VpsLabActivity : Activity() {
    private enum class Stage { FORM, VERIFY, CONNECTED }

    private var stage = Stage.FORM
    private var indonesian = Locale.getDefault().language in setOf("id", "in")
    private var useKeyAuth = false
    private var hostText = ""
    private var portText = "22"
    private var userText = ""
    private var passwordChars: CharArray? = null
    private var privateKeyText: String? = null
    private var passphraseChars: CharArray? = null
    private var draftCommand = ""
    private var probe: HostProbe? = null
    private var link: VpsLink? = null
    private var busy = false
    private var notice = ""
    private var transcript = ""
    private var uncertainCommand: String? = null
    private var frame = 0

    private var hostField: EditText? = null
    private var portField: EditText? = null
    private var userField: EditText? = null
    private var passField: EditText? = null
    private var keyField: EditText? = null
    private var passphraseField: EditText? = null
    private var cmdField: EditText? = null

    private fun t(en: String, id: String) = if (indonesian) id else en

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onStart() {
        super.onStart()
        draw()
    }

    override fun onStop() {
        frame++
        disconnectAndWipe()
        super.onStop()
    }

    private fun wipeSecrets() {
        passwordChars?.let { Arrays.fill(it, '\u0000') }
        passwordChars = null
        privateKeyText = null
        passphraseChars?.let { Arrays.fill(it, '\u0000') }
        passphraseChars = null
        passField?.setText("")
        keyField?.setText("")
        passphraseField?.setText("")
    }

    private fun disconnectAndWipe() {
        val active = link
        link = null
        if (active != null) {
            active.cancel()
            thread { active.close() }
        }
        probe = null
        busy = false
        uncertainCommand = null
        draftCommand = ""
        wipeSecrets()
        stage = Stage.FORM
    }

    private fun captureFormFields() {
        hostField?.let { hostText = it.text.toString().trim() }
        portField?.let { portText = it.text.toString().trim() }
        userField?.let { userText = it.text.toString().trim() }
        passField?.let {
            val editable = it.text
            passwordChars?.let { old -> Arrays.fill(old, '\u0000') }
            passwordChars = if (editable.isNotEmpty()) {
                CharArray(editable.length) { i -> editable[i] }
            } else null
        }
        keyField?.let {
            privateKeyText = it.text.toString().takeIf { s -> s.isNotBlank() }
        }
        passphraseField?.let {
            val editable = it.text
            passphraseChars?.let { old -> Arrays.fill(old, '\u0000') }
            passphraseChars = if (editable.isNotEmpty()) {
                CharArray(editable.length) { i -> editable[i] }
            } else null
        }
        cmdField?.let { draftCommand = it.text.toString() }
    }

    private fun clearFieldRefs() {
        hostField = null
        portField = null
        userField = null
        passField = null
        keyField = null
        passphraseField = null
        cmdField = null
    }

    private fun startProbe() {
        captureFormFields()
        val host = hostText
        val port = portText.toIntOrNull()
        val user = userText
        if (host.isEmpty() || user.isEmpty() || port == null || port !in 1..65535) {
            notice = t("Enter valid host, port (1-65535), and username.", "Isi host, port (1-65535), dan username yang valid.")
            draw()
            return
        }
        if (!useKeyAuth && (passwordChars == null || passwordChars!!.isEmpty())) {
            notice = t("Enter password before checking host key.", "Isi password sebelum memeriksa kunci host.")
            draw()
            return
        }
        if (useKeyAuth && privateKeyText.isNullOrBlank()) {
            notice = t("Paste SSH private key before checking host key.", "Tempel SSH private key sebelum memeriksa kunci host.")
            draw()
            return
        }
        val currentFrame = frame
        busy = true
        notice = ""
        draw()
        thread(name = "vps-probe") {
            val result = runCatching { probeHostKey(host, port, user) }
            runOnUiThread {
                if (frame != currentFrame && stage != Stage.FORM) return@runOnUiThread
                busy = false
                if (result.isSuccess) {
                    probe = result.getOrThrow()
                    stage = Stage.VERIFY
                    notice = ""
                } else {
                    val reason = safeErrorSummary(result.exceptionOrNull() ?: IllegalStateException())
                    notice = t(
                        "Host check failed: $reason",
                        "Pemeriksaan host gagal: $reason"
                    )
                }
                draw()
            }
        }
    }

    private fun trustAndConnect() {
        val currentProbe = probe ?: return
        val user = userText
        val pw = passwordChars?.copyOf()
        val keyPem = privateKeyText?.toByteArray(Charsets.UTF_8)
        val phrase = passphraseChars?.let { String(it).toByteArray(Charsets.UTF_8) }
        val newLink = VpsLink(currentProbe.host, currentProbe.port, user, currentProbe.rawKey)
        link = newLink
        busy = true
        notice = ""
        draw()
        thread(name = "vps-connect") {
            val result = runCatching {
                if (useKeyAuth) {
                    val keyBytes = keyPem ?: error("missing key")
                    newLink.connectWithKey(keyBytes, phrase)
                } else {
                    val pass = pw ?: error("missing password")
                    newLink.connectWithPassword(pass)
                }
            }
            if (result.isFailure) newLink.close()
            runOnUiThread {
                if (link !== newLink) return@runOnUiThread
                busy = false
                if (result.isSuccess) {
                    wipeSecrets()
                    stage = Stage.CONNECTED
                    transcript = ""
                    uncertainCommand = null
                    notice = ""
                } else {
                    val reason = safeErrorSummary(result.exceptionOrNull() ?: IllegalStateException())
                    link = null
                    stage = Stage.FORM
                    notice = t(
                        "Connect failed: $reason. Nothing saved to disk.",
                        "Gagal terhubung: $reason. Tidak ada data disimpan ke disk."
                    )
                }
                draw()
            }
        }
    }

    private fun runCommand(command: String) {
        val active = link ?: return
        if (busy || uncertainCommand != null) return
        val trimmed = command.trim()
        if (trimmed.isEmpty() || trimmed.length > 512) {
            notice = t("Enter 1-512 characters.", "Masukkan 1-512 karakter.")
            draw()
            return
        }
        draftCommand = ""
        busy = true
        notice = ""
        draw()
        thread(name = "vps-exec") {
            val result = runCatching { active.exec(trimmed) }
            if (result.isFailure) active.close()
            runOnUiThread {
                if (link !== active) return@runOnUiThread
                busy = false
                if (result.isSuccess) {
                    val res = result.getOrThrow()
                    val header = "$ $trimmed  [exit ${res.exitCode}]"
                    val body = if (res.output.isNotEmpty()) "\n" + res.output else ""
                    transcript = (transcript + header + body + "\n\n").takeLast(8000)
                } else {
                    link = null
                    uncertainCommand = trimmed
                    notice = t(
                        "Connection interrupted during command. Result is unknown.",
                        "Koneksi terputus saat perintah berjalan. Hasil belum pasti."
                    )
                }
                draw()
            }
        }
    }

    private fun styleField(field: EditText, hintText: String, multiline: Boolean = false, masked: Boolean = false) {
        field.apply {
            isSaveEnabled = false
            isSingleLine = !multiline
            hint = hintText
            setTextColor(Ink.primary)
            setHintTextColor(Ink.secondary)
            inputType = when {
                masked -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                multiline -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
            if (multiline) {
                minLines = 3
                maxLines = 6
            }
        }
    }

    private fun draw() {
        val version = ++frame
        clearFieldRefs()
        val screen = Surface(this) { frame == version }
        if (Build.VERSION.SDK_INT >= 35) {
            screen.scroll.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                WindowInsets.CONSUMED
            }
        }
        with(screen) {
            with(content) {
                val head = group(row = true)
                head.label("Mythen  ·  VPS", size = 21, bold = true, weight = 2.5f)
                head.action(if (indonesian) "EN" else "ID") {
                    captureFormFields()
                    indonesian = !indonesian
                    draw()
                }
                label(t("TEMPORARY VPS SSH TRIAL", "UJI SSH VPS SEMENTARA"), Ink.teal, 13, bold = true)
                label(
                    t(
                        "Credentials stay in memory only and wipe on background or disconnect.",
                        "Kredensial hanya ada di memori dan dihapus saat keluar latar atau putus."
                    ),
                    Ink.secondary,
                    13
                )
                if (notice.isNotEmpty()) {
                    val warn = group(card = true)
                    warn.label(notice, Ink.amber, 14)
                }
                when (stage) {
                    Stage.FORM -> {
                        val card = group(card = true, gap = 10)
                        val hostInput = EditText(this@VpsLabActivity).also {
                            styleField(it, t("Host or IP", "Host atau IP"))
                            it.setText(hostText)
                            it.setSelection(it.text.length)
                        }
                        val portInput = EditText(this@VpsLabActivity).also {
                            styleField(it, "Port (22)")
                            it.inputType = InputType.TYPE_CLASS_NUMBER
                            it.setText(portText)
                            it.setSelection(it.text.length)
                        }
                        val userInput = EditText(this@VpsLabActivity).also {
                            styleField(it, "Username")
                            it.setText(userText)
                            it.setSelection(it.text.length)
                        }
                        hostField = hostInput
                        portField = portInput
                        userField = userInput
                        card.label(t("Server", "Server"), Ink.secondary, 13, bold = true)
                        card.addView(hostInput)
                        card.addView(portInput)
                        card.addView(userInput)
                        val modeRow = card.group(row = true, gap = 8)
                        modeRow.action("Password", !useKeyAuth) {
                            captureFormFields()
                            useKeyAuth = false
                            draw()
                        }
                        modeRow.action("SSH Key", useKeyAuth) {
                            captureFormFields()
                            useKeyAuth = true
                            draw()
                        }
                        if (!useKeyAuth) {
                            val passInput = EditText(this@VpsLabActivity).also {
                                styleField(it, "Password", masked = true)
                                passwordChars?.let { pw -> it.setText(String(pw)) }
                            }
                            passField = passInput
                            card.addView(passInput)
                        } else {
                            val keyInput = EditText(this@VpsLabActivity).also {
                                styleField(it, t("Paste OpenSSH / PEM private key", "Tempel private key OpenSSH / PEM"), multiline = true)
                                privateKeyText?.let { k -> it.setText(k) }
                            }
                            val phraseInput = EditText(this@VpsLabActivity).also {
                                styleField(it, t("Passphrase (optional)", "Passphrase (opsional)"), masked = true)
                                passphraseChars?.let { p -> it.setText(String(p)) }
                            }
                            keyField = keyInput
                            passphraseField = phraseInput
                            card.addView(keyInput)
                            card.addView(phraseInput)
                        }
                        if (busy) {
                            card.label(t("Checking host key...", "Memeriksa kunci host..."), Ink.amber, 14)
                        } else {
                            card.action(t("Check host key", "Periksa kunci host"), true) { startProbe() }
                        }
                    }
                    Stage.VERIFY -> {
                        val p = probe ?: return
                        val card = group(card = true, gap = 10)
                        card.label(t("VERIFY HOST IDENTITY", "VERIFIKASI IDENTITAS HOST"), Ink.amber, 13, bold = true)
                        card.label("${p.host}:${p.port}", Ink.teal, 16, bold = true, mono = true)
                        card.label("${t("Algorithm", "Algoritma")}: ${p.algorithm}", Ink.secondary, 14, mono = true)
                        card.label(p.sha256, Ink.primary, 15, bold = true, mono = true)
                        card.label(
                            t(
                                "Compare this fingerprint with your VPS console before connecting. Zero credentials have been sent yet.\nConsole command: ssh-keygen -lf /etc/ssh/ssh_host_*_key.pub",
                                "Bandingkan fingerprint ini dengan console VPS sebelum masuk. Belum ada kredensial yang dikirim.\nPerintah console: ssh-keygen -lf /etc/ssh/ssh_host_*_key.pub"
                            ),
                            Ink.secondary,
                            13
                        )
                        if (busy) {
                            card.label(t("Authenticating...", "Mengautentikasi..."), Ink.amber, 14)
                        } else {
                            card.action(t("Trust & Connect", "Percayai & Hubungkan"), true) { trustAndConnect() }
                            card.action(t("Cancel", "Batal"), ink = Ink.amber) {
                                probe = null
                                stage = Stage.FORM
                                draw()
                            }
                        }
                    }
                    Stage.CONNECTED -> {
                        val active = link
                        val card = group(card = true, gap = 10)
                        if (active != null) {
                            card.label("${active.username}@${active.host}:${active.port}", Ink.teal, 16, bold = true, mono = true)
                            card.label("${t("Pinned", "Pin")}: ${active.fingerprintPrefix}", Ink.secondary, 13, mono = true)
                        }
                        if (transcript.isNotEmpty()) {
                            card.label(transcript.trimEnd(), Ink.primary, 13, mono = true)
                        }
                        uncertainCommand?.let { cmd ->
                            card.label("$ $cmd", Ink.amber, 14, mono = true)
                            card.action(t("I checked the result", "Saya sudah memeriksa hasilnya")) {
                                uncertainCommand = null
                                disconnectAndWipe()
                                draw()
                            }
                        }
                        if (active != null && !busy && uncertainCommand == null) {
                            val quick = card.group(row = true, gap = 6)
                            quick.action("whoami") { captureFormFields(); runCommand("whoami") }
                            quick.action("pwd") { captureFormFields(); runCommand("pwd") }
                            quick.action("uname -a") { captureFormFields(); runCommand("uname -a") }
                            val field = EditText(this@VpsLabActivity).also {
                                styleField(it, t("Command (exec, max 512 chars)", "Perintah (exec, maks 512 karakter)"))
                                it.setText(draftCommand)
                                it.setSelection(it.text.length)
                            }
                            cmdField = field
                            card.addView(field)
                            card.action(t("Send", "Kirim"), true) {
                                captureFormFields()
                                runCommand(draftCommand)
                            }
                        } else if (busy) {
                            card.label(t("Running command...", "Menjalankan perintah..."), Ink.amber, 14)
                        }
                        card.action(t("Disconnect", "Putuskan"), ink = Ink.amber) {
                            disconnectAndWipe()
                            draw()
                        }
                    }
                }
            }
            setContentView(scroll)
        }
    }
}
