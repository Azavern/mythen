package local.mythen.trial.kotlinapp

private fun Map<*, *>.text(key: String) = this[key] as String
private fun Map<*, *>.number(key: String): Int {
    val value = this[key] as Number
    return value.toInt().also { require(it.toDouble() == value.toDouble()) }
}

/** The JVM and Android JSON adapters both pass primitive maps to this same replay. */
class RoutingFixture(source: Map<*, *>) {
    val revision = source.text("revision")
    val initial = SessionId(source.text("selected"))
    val seeds = (source["sessions"] as List<*>).map {
        val item = it as Map<*, *>
        val ref = SessionRef(
            SessionId(item.text("id")), item.text("host"), item.text("address"), item.text("account"),
            item.text("workspace"), item.text("remoteId"), item.number("hostEpoch"),
            item.number("controllerEpoch"), item.text("mode"), item.text("label")
        )
        Seed(ref, item.text("draft"))
    }
    private val steps = (source["steps"] as List<*>).map { it as Map<*, *> }
    private val expected = source["expected"] as Map<*, *>

    init {
        require(source.number("version") == 1 && source.text("scenario") == "switch_during_paste")
        require(revision == "routing-1")
    }

    fun newTrial(now: () -> Long) = Trial(seeds, initial, now)

    fun replay(): Map<String, Any?> {
        var elapsed = 0L
        val trial = newTrial { elapsed }
        for (step in steps) {
            elapsed += 100
            when (val operation = step.text("op")) {
                "send" -> check(trial.control(trial.active, ActionId(step.text("id")), step.text("text")))
                "preview" -> check(trial.preview(trial.active, Kind.PASTE, step.text("text")))
                "request" -> {
                    val target = trial.sessions.single { it.id.value == step.text("session") }
                    val before = trial.review
                    check(trial.signal(target, ActionId(step.text("id"))))
                    check(trial.review === before && trial.selected == initial && trial.focus == initial)
                }
                "rotate" -> {
                    trial.detachEditor()
                    check(trial.review?.ref == trial.active && trial.focus == initial)
                }
                "cancel" -> {
                    check(trial.review != null)
                    trial.cancel()
                }
                else -> error("Unsupported fixture step $operation")
            }
        }
        return trial.snapshot()
    }

    fun matches(actual: Map<String, Any?>) = expected == actual
}
