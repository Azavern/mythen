package local.mythen.trial.kotlinapp

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.EditText
import java.util.Locale
import kotlin.concurrent.thread

/** Optional USB loopback terminal. The standard APK has no network permission. */
class SshLabActivity : Activity() {
    private class Pane(val endpoint: Endpoint) {
        var link: LabLink? = null
        var busy = false
        var pending: String? = null
        var uncertain: String? = null
        var draft = ""
        var history = ""
        var notice = ""
        fun append(text: String) { history = (history + text + "\n").takeLast(4000) }
    }

    private val panes = Endpoint.values().map { Pane(it) }
    private var selected = panes.first()
    private var indonesian = Locale.getDefault().language in setOf("id", "in")
    private var input: EditText? = null
    private var frame = 0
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
        saveDraft()
        frame++
        panes.forEach { detach(it) }
        super.onStop()
    }

    private fun saveDraft() {
        input?.let { selected.draft = it.text.toString() }
        input = null
    }

    private fun detach(pane: Pane) {
        val old = pane.link ?: return
        old.cancel()
        pane.link = null
        pane.pending?.let { pane.uncertain = it }
        pane.pending = null
        pane.notice = ""
        pane.busy = false
        thread { old.close() }
    }

    private fun submit(pane: Pane, command: String?) {
        if (pane.busy || selected !== pane) return
        val opening = command == null
        if (opening && pane.link != null) return
        if (!opening && pane.uncertain != null) return
        if (command != null && (command.length !in 1..96 || command.any { it !in ' '..'~' })) {
            pane.notice = t("Use 1–96 printable ASCII characters.", "Gunakan 1–96 karakter ASCII cetak.")
            draw()
            return
        }
        val link = if (opening) {
            try {
                assets.open("known_hosts").use { LabLink(pane.endpoint, it) }.also { pane.link = it }
            } catch (_: Exception) {
                pane.notice = t("No trusted profile.", "Profil tepercaya tidak tersedia.")
                draw()
                return
            }
        } else pane.link ?: return
        pane.busy = true
        pane.pending = command
        if (command == pane.draft) pane.draft = ""
        pane.notice = ""
        draw()
        thread(name = "lab-" + pane.endpoint.name) {
            val result = runCatching { if (command == null) link.connect() else link.exchange(command) }
            if (result.isFailure) link.close()
            runOnUiThread {
                if (pane.link !== link) return@runOnUiThread
                pane.busy = false
                pane.pending = null
                if (result.isSuccess) {
                    pane.append("$ " + (command ?: "whoami") + "\n" + result.getOrThrow())
                } else {
                    pane.link = null
                    if (opening) pane.notice = t("Connection or host check failed.", "Koneksi atau verifikasi host gagal.")
                    else pane.uncertain = command
                }
                if (selected === pane) draw()
            }
        }
    }

    private fun draw() {
        val pane = selected
        val version = ++frame
        input = null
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
                head.label("Mythen  /  SSH", size = 21, bold = true, weight = 2.5f)
                head.action(if (indonesian) "EN" else "ID") {
                    saveDraft()
                    indonesian = !indonesian
                    draw()
                }
                label(t("LOCAL SSH LAB  ·  TEMPORARY", "LAB SSH LOKAL  ·  SEMENTARA"), Ink.teal, 13, bold = true)
                label(t("Two test hosts on this PC. No real shell. Backgrounding disconnects both. Use sample text only.",
                    "Dua host uji di PC ini. Shell terbatas. Kedua koneksi putus saat aplikasi ditinggalkan. Gunakan teks contoh."), Ink.secondary, 14)
                val tabs = group(row = true)
                for (candidate in panes) {
                    tabs.action(candidate.endpoint.name + "  ·  Build", candidate === pane) {
                        saveDraft()
                        selected = candidate
                        draw()
                    }.isSelected = candidate === pane
                }
                val box = group(card = true, gap = 12)
                box.label(pane.endpoint.account + "@127.0.0.1:" + pane.endpoint.port, Ink.teal, 16, mono = true)
                if (pane.history.isNotEmpty()) box.label(pane.history.trimEnd(), mono = true, size = 15)
                if (pane.notice.isNotEmpty()) box.label(pane.notice, Ink.amber)
                pane.uncertain?.let { line ->
                    box.label(t("Result unknown. Check before sending again.",
                        "Hasil belum pasti. Periksa sebelum mengirim lagi.") + "\n$ " + line, Ink.amber)
                    box.action(t("I checked the result", "Saya sudah memeriksa hasilnya")) {
                        pane.uncertain = null
                        draw()
                    }
                }
                if (pane.link == null) {
                    box.label(t("Check pinned host key and request whoami.", "Periksa kunci host lalu jalankan whoami."), Ink.secondary, 14)
                    box.action(t("Connect", "Hubungkan"), true) { submit(pane, null) }
                } else {
                    if (pane.busy) {
                        box.label(t("Waiting for host…", "Menunggu host…"), Ink.amber)
                    } else if (pane.uncertain == null) {
                        box.label("help  /  pwd  /  whoami  /  echo", Ink.secondary, 14)
                        val field = EditText(this@SshLabActivity).apply {
                            isSingleLine = true
                            isSaveEnabled = false
                            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                            hint = t("Sample command", "Perintah contoh")
                            setTextColor(Ink.primary)
                            setHintTextColor(Ink.secondary)
                            setText(pane.draft)
                            setSelection(text.length)
                        }
                        input = field
                        box.addView(field)
                        val row = box.group(row = true)
                        row.action("pwd") { saveDraft(); submit(pane, "pwd") }
                        row.action(t("Send", "Kirim"), true) { saveDraft(); submit(pane, pane.draft) }
                    }
                    box.action(t("Disconnect", "Putuskan"), ink = Ink.amber) {
                        saveDraft()
                        detach(pane)
                        draw()
                    }
                }
            }
            setContentView(scroll)
        }
    }
}
