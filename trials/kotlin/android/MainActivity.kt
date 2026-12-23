package local.mythen.trial.kotlinapp

import android.app.Activity
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import java.util.Locale
import kotlin.concurrent.thread

private enum class Result { READY, RUNNING, PASS, FAIL }

private class Demo(val fixture: RoutingFixture) {
    val trial = fixture.newTrial { SystemClock.elapsedRealtime() }
    var indonesian = Locale.getDefault().language in setOf("id", "in")
    var replay = Result.READY
    @Volatile var signing = Result.READY
    val selection = mutableMapOf<SessionRef, Pair<Int, Int>>()
    var restoreEditor = false
    var newProcess = false
    var newline = false
}

class MainActivity : Activity() {
    private lateinit var demo: Demo
    private val trial get() = demo.trial
    private var generation = 0
    private var editor: EditText? = null

    private fun t(en: String, id: String) = if (demo.indonesian) id else en
    private val agent get() = trial.sessions.single { it.mode == "agent" }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        demo = lastNonConfigurationInstance as? Demo ?: Demo(loadFixture(assets)).also {
            if (savedInstanceState != null) {
                it.newProcess = true
                it.trial.lock()
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) {
                goBack()
            }
        }
        render()
    }

    override fun onRetainNonConfigurationInstance(): Any {
        rememberEditor()
        trial.detachEditor()
        return demo
    }

    private fun rememberEditor() {
        editor?.let {
            if (it.selectionStart >= 0 && it.selectionEnd >= 0) {
                demo.selection[trial.active] = it.selectionStart to it.selectionEnd
            }
            demo.restoreEditor = it.hasFocus()
        }
    }

    override fun onStop() {
        rememberEditor()
        if (!isChangingConfigurations) {
            trial.lock()
            generation++
        }
        super.onStop()
    }

    override fun onRestart() {
        super.onRestart()
        render()
    }

    override fun onDestroy() {
        generation++
        super.onDestroy()
    }

    @Deprecated("Legacy navigation on API 26 to 32")
    override fun onBackPressed() = goBack()

    private fun goBack() {
        if (trial.review == null) {
            finish()
        } else {
            trial.cancel()
            render()
        }
    }

    private fun render(message: String = "") {
        val version = ++generation
        val screen = Surface(this) { generation == version }
        editor = null
        with(screen) {
            if (Build.VERSION.SDK_INT >= 35) {
                scroll.setOnApplyWindowInsetsListener { view, insets ->
                    val bars = insets.getInsets(
                        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()
                    )
                    view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                    WindowInsets.CONSUMED
                }
            }
            with(content) {
                val top = group(row = true, gap = 0)
                top.label("Mythen", size = 22, bold = true, weight = 1.8f)
                top.action(if (demo.indonesian) "EN" else "ID") {
                    rememberEditor()
                    demo.indonesian = !demo.indonesian
                    render()
                }.contentDescription = if (demo.indonesian) "English" else "Bahasa Indonesia"
                if (!trial.locked) top.action(t("Lock", "Kunci")) {
                    rememberEditor()
                    trial.lock()
                    render()
                }
                label(t("OFFLINE TRIAL  /  KOTLIN", "UJI LURING  /  KOTLIN"), Ink.teal, 13, bold = true)
                if (trial.locked) {
                    group(card = true, gap = 24).apply {
                        label(t("Demo locked", "Demo terkunci"), size = 21, bold = true)
                        label(
                            if (demo.newProcess) t("Demo restarted. In-memory drafts have expired.",
                                "Demo dimulai ulang. Draf dalam memori telah hilang.")
                            else t("Open the simulation and review any pending action again.",
                                "Buka simulasi dan tinjau ulang tindakan yang menunggu.")
                        )
                        action(t("Unlock demo", "Buka demo"), filled = true) {
                            trial.unlock()
                            demo.newProcess = false
                            render()
                        }
                    }
                } else {
                    val review = trial.review
                    if (review == null) {
                        checks(screen)
                        sessions(screen)
                        if (message.isNotEmpty()) label(message, Ink.amber).apply {
                            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                        }
                        workspace(screen, trial.active)
                    } else {
                        reviewPanel(screen, review)
                    }
                }
            }
            setContentView(scroll)
        }
    }

    private fun LinearLayout.checks(ui: Surface) = with(ui) {
        val buttons = group(row = true, gap = 2)
        buttons.action(t("Replay fixture", "Putar ulang uji")) {
            rememberEditor()
            val matches = runCatching { demo.fixture.matches(demo.fixture.replay()) }.getOrDefault(false)
            demo.replay = if (matches) Result.PASS else Result.FAIL
            render()
        }
        buttons.action(t("Test Keystore", "Uji Keystore")) {
            if (demo.signing != Result.RUNNING) {
                rememberEditor()
                val state = demo
                state.signing = Result.RUNNING
                thread(name = "trial-signing") {
                    state.signing = if (runCatching { testSigning() }.getOrDefault(false)) Result.PASS else Result.FAIL
                }
                render()
            }
        }.isEnabled = demo.signing != Result.RUNNING
        fun showResult(result: Result, name: String): TextView {
            val status = if (result == Result.RUNNING) t("Testing", "Menguji") else result.name
            return label("$status · $name", if (result == Result.FAIL) Ink.red else Ink.teal, 15).apply {
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
        }
        if (demo.replay != Result.READY) showResult(demo.replay, demo.fixture.revision)
        val signing = demo.signing
        if (signing != Result.READY) {
            val result = showResult(signing, "Android Keystore")
            if (signing == Result.RUNNING) {
                val poll = object : Runnable {
                    override fun run() {
                        if (!current()) return
                        val status = demo.signing
                        if (status == Result.RUNNING) {
                            result.postDelayed(this, 100)
                        } else {
                            result.text = "$status · Android Keystore"
                            result.setTextColor(if (status == Result.PASS) Ink.teal else Ink.red)
                            buttons.getChildAt(1).isEnabled = true
                        }
                    }
                }
                result.post(poll)
            }
        }
    }

    private fun LinearLayout.sessions(ui: Surface) = with(ui) {
        val tabs = group(row = true)
        for (ref in trial.sessions) {
            val selected = trial.active == ref
            val waiting = trial.requestFor(ref) != null
            val marker = if (!trial.available(ref)) " ×" else if (waiting) " !" else ""
            val caption = ref.id.value + marker + "\n" + ref.label
            tabs.action(caption, selected, if (marker.isEmpty()) Ink.teal else Ink.amber) {
                rememberEditor()
                if (trial.select(ref)) {
                    demo.restoreEditor = false
                    render()
                }
            }.isSelected = selected
        }
    }

    private fun LinearLayout.workspace(ui: Surface, ref: SessionRef) = with(ui) {
        val panel = group(card = true)
        val title = if (ref.mode == "terminal") "Terminal" else "Agent"
        panel.label("$title  /  ${ref.id.value}  ·  ${ref.label}", size = 20, bold = true)
        panel.label("${ref.account}@${ref.address}\n${ref.workspace}  ·  ${ref.remoteId}", Ink.secondary, 15, mono = true)
        val hold = trial.hold(ref)
        if (hold != null) {
            panel.label(when (hold) {
                Hold.KEY_CHANGED -> t("Host identity changed. Input blocked.", "Identitas host berubah. Input diblokir.")
                Hold.SESSION_CHANGED -> t("Session changed. Input blocked.", "Sesi berubah. Input diblokir.")
                Hold.DISCONNECTED -> t("Disconnected. Check this session.", "Terputus. Periksa sesi ini.")
                Hold.RECHECK -> t("Check this session before continuing.", "Periksa sesi ini sebelum melanjutkan.")
            }, Ink.red)
            val restore = if (hold == Hold.KEY_CHANGED) t("Restore original host", "Pulihkan host awal")
                else t("Check session", "Periksa sesi")
            panel.action(restore) {
                trial.reconnect(ref, ref, keyMatches = true)
                render()
            }
            return@with
        }
        val last = trial.journal.lastOrNull { it.session == ref.id }
        panel.label(
            when (last?.kind) {
                "decision" -> if (last.text == "approve") t("Approved once", "Disetujui sekali") else t("Denied", "Ditolak")
                "paste" -> t("Paste recorded locally", "Tempelan dicatat secara lokal")
                "setup" -> t("Sample step completed", "Langkah contoh selesai")
                else -> t("Sample identity verified", "Identitas contoh terverifikasi")
            }, Ink.teal, 14
        )
        if (ref.mode == "terminal") {
            panel.label("$ pwd\n/home/${ref.account}/${ref.workspace}\n$ ", Ink.primary, 15, mono = true, gap = 12)
                .setTextIsSelectable(true)
        }
        panel.label(t("Draft · no real commands", "Draf · tanpa eksekusi nyata"), Ink.secondary, 14, gap = 12)
        val input = draftField(ui, ref)
        panel.addView(input)
        editor = input
        if (demo.restoreEditor) input.requestFocus()
        if (ref.mode == "terminal") {
            panel.action(t("Review paste", "Tinjau tempelan"), filled = true) {
                rememberEditor()
                demo.newline = false
                if (trial.preview(ref, Kind.PASTE, trial.draft(ref))) render()
                else input.error = t("Enter a sample first", "Masukkan contoh dahulu")
            }
        }
        requestActions(ui, ref, panel)
    }

    private fun draftField(ui: Surface, ref: SessionRef): EditText = with(ui) {
        val update = trial.bindEditor(ref)
        EditText(this@MainActivity).apply {
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                isSaveEnabled = false
                imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                    InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                maxLines = 5
                minHeight = dp(48)
                textSize = 16f
                typeface = Typeface.MONOSPACE
                setTextColor(Ink.primary)
                hint = t("Draft", "Draf") + " " + ref.id.value
                setText(trial.draft(ref))
                val range = demo.selection[ref] ?: (length() to length())
                setSelection(range.first.coerceIn(0, length()), range.second.coerceIn(0, length()))
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, i: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, i: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: Editable?) {
                        if (current()) update(s.toString())
                    }
                })
        }
    }

    private fun LinearLayout.requestActions(ui: Surface, ref: SessionRef, panel: LinearLayout) = with(ui) {
        val request = trial.requestFor(agent)
        if (request == null && trial.available(agent)) {
            action(t("Simulate A2 alert", "Simulasikan peringatan A2")) {
                if (trial.signal(agent)) {
                    rememberEditor()
                    render()
                } else render(t("Host A unavailable", "Host A tidak tersedia"))
            }
        } else if (request == null) {
            label(t("Select A2 to check its session.", "Pilih A2 untuk memeriksa sesinya."), Ink.amber)
        } else if (ref.mode == "agent") {
            panel.label(t("!  A2 is waiting for a decision", "!  A2 menunggu keputusan"), Ink.amber)
            panel.action(t("Review request", "Tinjau permintaan"), filled = true) {
                rememberEditor()
                if (trial.preview(ref, Kind.DECISION)) render()
                else render(t("Request expired", "Permintaan kedaluwarsa"))
            }
        } else {
            label(t("!  A2 is waiting. Select A2 to review.", "!  A2 menunggu. Pilih A2 untuk meninjau."), Ink.amber)
                .accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        group(row = true).apply {
            action(t("Setup step", "Langkah penyiapan")) {
                rememberEditor()
                if (trial.preview(ref, Kind.SETUP)) render()
            }
            action(t("Change host key", "Ubah kunci host"), ink = Ink.amber) {
                rememberEditor()
                trial.reconnect(ref, ref, keyMatches = false)
                render()
            }
        }
        action(t("Disconnect host", "Putuskan koneksi host")) {
            rememberEditor()
            trial.disconnect(ref.host)
            render()
        }
    }

    private fun LinearLayout.reviewPanel(ui: Surface, ticket: Review) = with(ui) {
        val ref = ticket.ref
        val card = group(card = true, gap = 16)
        card.label(when (ticket.kind) {
            Kind.PASTE -> t("Review paste", "Tinjau tempelan")
            Kind.DECISION -> t("Review request", "Tinjau permintaan")
            Kind.SETUP -> t("Setup step", "Langkah penyiapan")
        }, size = 22, bold = true)
        card.label("${ref.id.value}  ·  ${ref.account}@${ref.address}\n${ref.workspace}  ·  ${ref.remoteId}",
            Ink.teal, 15, mono = true)
        card.label(ticket.text, mono = true, gap = 16).setTextIsSelectable(true)
        card.label(t("This records a local sample only. Expires after 60 seconds.",
            "Hanya mencatat contoh lokal. Kedaluwarsa setelah 60 detik."), Ink.secondary, gap = 12)
        if (ticket.kind == Kind.PASTE) {
            card.action(if (demo.newline) t("✓  Add newline", "✓  Tambah baris baru")
                else t("Add newline", "Tambah baris baru")) {
                demo.newline = !demo.newline
                render()
            }.isSelected = demo.newline
            if (!trial.available(agent)) {
                card.label(t("A2 needs a session check", "Sesi A2 perlu diperiksa"), Ink.amber)
            } else if (trial.requestFor(agent) == null) {
                card.action(t("Simulate A2 alert", "Simulasikan peringatan A2")) {
                    if (trial.signal(agent)) render()
                }
            } else {
                card.label(t("!  A2 is waiting", "!  A2 menunggu"), Ink.amber)
            }
        }
        fun decide(approve: Boolean) {
            val accepted = trial.commit(ticket, approve, demo.newline)
            render(if (accepted) "" else t("Expired or changed. Review again.", "Kedaluwarsa atau berubah. Tinjau ulang."))
        }
        action(t("Cancel", "Batal")) { goBack() }
        if (ticket.kind == Kind.DECISION) {
            action(t("Deny", "Tolak"), ink = Ink.red) { decide(false) }
        }
        action(when (ticket.kind) {
            Kind.PASTE -> t("Confirm sample paste", "Konfirmasi tempelan contoh")
            Kind.SETUP -> t("Approve this step", "Setujui langkah ini")
            Kind.DECISION -> t("Approve once", "Setujui sekali")
        }, filled = true) { decide(true) }
    }
}
