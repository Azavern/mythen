package local.mythen.trial.kotlinapp

@JvmInline value class SessionId(val value: String)
@JvmInline value class ActionId(val value: String)

data class SessionRef(
    val id: SessionId,
    val host: String,
    val address: String,
    val account: String,
    val workspace: String,
    val remoteId: String,
    val hostEpoch: Int,
    val controllerEpoch: Int,
    val mode: String,
    val label: String
)

data class Seed(val ref: SessionRef, val draft: String)
data class Effect(val session: SessionId, val id: ActionId, val kind: String, val text: String)
data class Request(val ref: SessionRef, val id: ActionId, val expires: Long)
enum class Kind { PASTE, SETUP, DECISION }
enum class Hold { RECHECK, DISCONNECTED, KEY_CHANGED, SESSION_CHANGED }

data class Review(
    val ref: SessionRef,
    val id: ActionId,
    val kind: Kind,
    val text: String,
    val expires: Long
)

/** In-memory simulator. No adapter here can launch a process, open a socket or read the clipboard. */
class Trial(seeds: List<Seed>, initial: SessionId, private val now: () -> Long) {
    private val routes = seeds.associate { it.ref.id to it.ref }.toMutableMap()
    private val drafts = seeds.associate { it.ref.id to it.draft }.toMutableMap()
    // The simulated issuer can withdraw a request while the client has no current observation.
    private val issued = mutableMapOf<SessionId, Request>()
    private val observed = mutableMapOf<SessionId, Request>()
    private val reserved = mutableSetOf<ActionId>()
    private val effects = mutableListOf<Effect>()
    private val holds = mutableMapOf<SessionId, Hold>()
    private var sequence = 0L
    private var editorGeneration = 0L

    init {
        require(routes.size == seeds.size && initial in routes)
    }

    var selected = initial
        private set
    var focus = initial
        private set
    var review: Review? = null
        private set
    var locked = false
        private set

    val sessions get() = routes.values.toList()
    val active get() = routes.getValue(selected)
    val journal get() = effects.toList()

    fun draft(ref: SessionRef): String {
        check(available(ref))
        return drafts.getValue(ref.id)
    }

    fun requestFor(ref: SessionRef) = observed[ref.id]?.takeIf {
        available(ref) && it.ref == ref && issued[ref.id] == it && it.expires > now()
    }

    fun hold(ref: SessionRef) = holds[ref.id]
    fun available(ref: SessionRef) = !locked && hold(ref) == null && routes[ref.id] == ref
    private fun actionable(ref: SessionRef) = available(ref) && ref == active
    private fun nextId(): ActionId {
        var id: ActionId
        do {
            id = ActionId("local-${++sequence}")
        } while (id in reserved)
        return id
    }

    fun select(ref: SessionRef): Boolean {
        if (locked || routes[ref.id] != ref) return false
        cancel()
        selected = ref.id
        focus = selected
        return true
    }

    fun detachEditor() {
        editorGeneration++
    }

    // Late IME callbacks may arrive after rotation, including after returning to the same session.
    fun bindEditor(ref: SessionRef): (String) -> Boolean {
        check(actionable(ref) && review == null)
        val binding = ++editorGeneration
        return { text ->
            val current = binding == editorGeneration && actionable(ref) && review == null
            if (current) drafts[ref.id] = text
            current
        }
    }

    fun signal(ref: SessionRef, id: ActionId = nextId()): Boolean {
        if (!available(ref) || ref.mode != "agent" || requestFor(ref) != null) return false
        if (!reserved.add(id)) return false
        val request = Request(ref, id, now() + 60_000)
        issued[ref.id] = request
        observed[ref.id] = request
        return true
    }

    fun withdraw(request: Request) {
        if (issued[request.ref.id] == request) issued.remove(request.ref.id)
    }

    // Fixture control sends are separate from editing or committing a draft.
    fun control(ref: SessionRef, id: ActionId, text: String): Boolean {
        if (!actionable(ref) || ref.mode != "terminal" || review != null || !reserved.add(id)) return false
        effects += Effect(ref.id, id, "send", text)
        return true
    }

    fun preview(ref: SessionRef, kind: Kind, text: String = ""): Boolean {
        if (!actionable(ref) || review != null) return false
        review = when (kind) {
            Kind.PASTE -> {
                if (ref.mode != "terminal" || text.isEmpty()) return false
                Review(ref, nextId(), kind, text, now() + 60_000)
            }
            Kind.SETUP -> Review(ref, nextId(), kind, "check workspace", now() + 60_000)
            Kind.DECISION -> {
                val request = requestFor(ref) ?: return false
                Review(ref, request.id, kind, "edit README.md", request.expires)
            }
        }
        reserved.add(checkNotNull(review).id)
        detachEditor()
        return true
    }

    fun cancel() {
        detachEditor()
        review = null
        focus = selected
    }

    fun commit(ticket: Review, approve: Boolean, newline: Boolean = false): Boolean {
        // Only the displayed ticket may be consumed. A delayed callback cannot close its successor.
        if (ticket !== review || !actionable(ticket.ref)) return false
        cancel()
        val ref = ticket.ref
        if (ticket.expires <= now()) return false
        val result = when (ticket.kind) {
            Kind.DECISION -> {
                val request = requestFor(ref) ?: return false
                if (request.id != ticket.id) return false
                issued.remove(ref.id)
                observed.remove(ref.id)
                Effect(ref.id, ticket.id, "decision", if (approve) "approve" else "deny")
            }
            Kind.SETUP -> {
                if (!approve) return false
                Effect(ref.id, ticket.id, "setup", ticket.text)
            }
            Kind.PASTE -> {
                if (!approve) return false
                Effect(ref.id, ticket.id, "paste", ticket.text + if (newline) "\n" else "")
            }
        }
        effects += result
        return true
    }

    fun lock() {
        cancel()
        for (id in routes.keys) holds.putIfAbsent(id, Hold.RECHECK)
        observed.clear()
        locked = true
    }

    fun unlock() {
        locked = false
    }

    fun disconnect(host: String) = blockHost(host, Hold.DISCONNECTED)

    private fun blockHost(host: String, reason: Hold) {
        for (ref in routes.values) {
            if (ref.host != host) continue
            holds[ref.id] = reason
            observed.remove(ref.id)
        }
        if (active.host == host) cancel()
    }

    // Independently simulate the host key check and the authenticated session observation.
    fun reconnect(ref: SessionRef, remote: SessionRef, keyMatches: Boolean): Boolean {
        if (locked || routes[ref.id] != ref) return false
        if (!keyMatches || remote.hostEpoch != ref.hostEpoch) {
            blockHost(ref.host, if (keyMatches) Hold.SESSION_CHANGED else Hold.KEY_CHANGED)
            return false
        }
        if (ref == active) cancel()
        observed.remove(ref.id)
        if (remote != ref) {
            holds[ref.id] = Hold.SESSION_CHANGED
            return false
        }
        holds.remove(ref.id)
        val current = issued[ref.id]
        if (current != null && current.ref == remote && current.expires > now()) {
            observed[ref.id] = current
        }
        return true
    }

    fun replaceController(ref: SessionRef) {
        require(routes[ref.id] == ref)
        if (ref == active) cancel()
        observed.remove(ref.id)
        issued.remove(ref.id)
        routes[ref.id] = ref.copy(controllerEpoch = ref.controllerEpoch + 1)
    }

    fun snapshot(): Map<String, Any?> = mapOf(
        "selected" to selected.value,
        "focus" to focus.value,
        "drafts" to drafts.mapKeys { it.key.value },
        "pending" to sessions.mapNotNull { ref ->
            requestFor(ref)?.let { ref.id.value to it.id.value }
        }.toMap(),
        "preview" to review?.text,
        "journal" to effects.map {
            mapOf("session" to it.session.value, "id" to it.id.value, "kind" to it.kind, "text" to it.text)
        }
    )
}
