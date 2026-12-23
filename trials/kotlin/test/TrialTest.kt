package local.mythen.trial.kotlinapp

import com.google.gson.Gson
import java.io.File

private fun Trial.restore(ref: SessionRef) = reconnect(ref, ref, keyMatches = true)

fun main(args: Array<String>) {
    val source = File(args.single()).reader().use { Gson().fromJson(it, Map::class.java) }
    val fixture = RoutingFixture(source)
    val actual = fixture.replay()
    check(fixture.matches(actual))
    println("PASS ${fixture.revision} · all expected fields")

    val sent = (actual.getValue("journal") as List<*>).single() as Map<*, *>
    val mutations = mapOf(
        "wrong destination" to listOf(sent + ("session" to "A1")),
        "duplicate" to listOf(sent, sent),
        "lost input" to emptyList()
    )
    for ((name, journal) in mutations) {
        check(!fixture.matches(actual + ("journal" to journal)))
        println("PASS rejected $name")
    }
    for (key in actual.keys) check(!fixture.matches(actual - key))

    staleRequestChecks(fixture)
    interruptionChecks(fixture)

    var now = 0L
    val trial = fixture.newTrial { now }
    val b = trial.active
    val a = trial.sessions.single { it.label == b.label && it.host != b.host }
    val agent = trial.sessions.single { it.mode == "agent" }
    val editB = trial.bindEditor(b)
    check(editB("draft B"))
    check(trial.preview(b, Kind.PASTE, "one\ntwo"))
    val paste = checkNotNull(trial.review)
    check(trial.select(a) && trial.bindEditor(a)("draft A"))
    check(!trial.commit(paste, true) && !editB("wrong"))
    check(trial.draft(b) == "draft B" && trial.draft(a) == "draft A")
    check(trial.journal.isEmpty())
    check(trial.preview(a, Kind.PASTE, "one\ntwo"))
    val fresh = checkNotNull(trial.review)
    check(!trial.commit(paste, true))
    check(trial.commit(fresh, true, newline = true))
    check(trial.journal.single().text == "one\ntwo\n")
    check(!trial.commit(fresh, true))
    println("PASS paste binding, draft isolation, newline and single effect")

    val id = ActionId("agent-request")
    check(trial.signal(agent, id) && trial.select(agent) && trial.preview(agent, Kind.DECISION))
    val beforeLock = checkNotNull(trial.review)
    trial.lock()
    check(!trial.commit(beforeLock, true) && !trial.preview(agent, Kind.DECISION))
    trial.unlock()
    check(!trial.preview(agent, Kind.DECISION) && trial.restore(agent))
    check(trial.preview(agent, Kind.DECISION))
    check(!trial.commit(beforeLock, true))
    val denial = checkNotNull(trial.review)
    check(trial.commit(denial, false) && !trial.commit(denial, true))
    check(!trial.signal(agent, id))
    check(trial.journal.last() == Effect(agent.id, id, "decision", "deny"))
    check(trial.signal(agent) && trial.preview(agent, Kind.DECISION))
    val replaced = checkNotNull(trial.review)
    trial.replaceController(agent)
    check(!trial.commit(replaced, true) && !trial.signal(agent))
    check(trial.signal(trial.active) && trial.preview(trial.active, Kind.DECISION))
    val approval = checkNotNull(trial.review)
    check(trial.commit(approval, true) && !trial.commit(approval, false))
    check(trial.journal.size == 3 && trial.journal.last().text == "approve")
    println("PASS lock, denial, stale controller and fresh approval")

    check(trial.select(a) && trial.restore(a) && trial.restore(b))
    check(!trial.reconnect(a, a, keyMatches = false))
    check(!trial.control(a, ActionId("denied"), "wrong host"))
    check(trial.select(b))
    val start = now
    repeat(10) {
        val marker = ActionId("ack-$it")
        check(trial.control(b, marker, "control"))
        check(!trial.control(b, marker, "control"))
        now += 6_000
    }
    check(now - start == 60_000L && trial.journal.takeLast(10).all { it.session == b.id })
    check(!trial.available(a) && trial.restore(a))
    check(trial.select(a) && trial.control(a, ActionId("after"), "control"))
    println("PASS changed host blocked while B receives 10 controls over 60 simulated seconds")

    val previous = trial.journal.size
    repeat(10) {
        check(trial.preview(a, Kind.SETUP))
        val expired = checkNotNull(trial.review)
        trial.disconnect(a.host)
        now += 60_000
        check(trial.restore(a))
        check(!trial.commit(expired, true))
    }
    check(trial.preview(a, Kind.SETUP))
    now += 60_000
    check(!trial.commit(checkNotNull(trial.review), true))
    check(trial.journal.size == previous)
    check(trial.preview(a, Kind.SETUP))
    check(trial.commit(checkNotNull(trial.review), true))
    check(trial.journal.size == previous + 1)
    println("PASS 10 interrupted previews, expiry boundary and fresh consent")
    selectionWorkload(fixture, a, b, agent)
}

private fun staleRequestChecks(fixture: RoutingFixture) {
    var now = 0L
    val failures = mutableListOf<String>()
    fun expectBlocked(name: String, attempt: () -> Boolean) {
        if (attempt()) failures += name
    }
    val trial = fixture.newTrial { now }
    val agent = trial.sessions.single { it.mode == "agent" }
    val a = trial.sessions.single { it.host == agent.host && it.mode == "terminal" }
    val b = trial.active
    val id = ActionId("remote-1")
    check(trial.signal(agent, id) && trial.select(agent) && trial.preview(agent, Kind.DECISION))
    val first = checkNotNull(trial.review)
    trial.lock()
    trial.unlock()
    expectBlocked("stale after unlock") { trial.preview(agent, Kind.DECISION) }
    check(!trial.commit(first, true))
    trial.cancel()
    check(trial.restore(agent) && trial.preview(agent, Kind.DECISION))
    val second = checkNotNull(trial.review)
    trial.disconnect(agent.host)
    check(!trial.commit(second, true))
    check(trial.restore(b) && trial.restore(a))
    expectBlocked("A1 refreshed A2") { trial.preview(agent, Kind.DECISION) }
    trial.cancel()
    check(trial.restore(agent))
    check(trial.preview(agent, Kind.DECISION))
    val current = checkNotNull(trial.review)
    check(!trial.commit(second, true) && trial.review === current)
    check(!trial.signal(agent, id))
    check(trial.commit(current, false) && !trial.commit(current, false))
    check(trial.journal == listOf(Effect(agent.id, id, "decision", "deny")))
    val expired = ActionId("remote-2")
    check(trial.signal(agent, expired))
    now += 60_000
    expectBlocked("duplicate after expiry") { trial.signal(agent, expired) }
    trial.replaceController(agent)
    expectBlocked("duplicate after handoff") { trial.signal(trial.active, expired) }
    check(failures.isEmpty()) { "Unexpected acceptance: $failures" }
    println("PASS individual session recheck, stale reviews and duplicate request IDs")
}

private fun interruptionChecks(fixture: RoutingFixture) {
    var now = 0L
    val trial = fixture.newTrial { now }
    val b = trial.active
    val a = trial.sessions.single { it.label == b.label && it.host != b.host }
    val agent = trial.sessions.single { it.mode == "agent" }
    val oldEditor = trial.bindEditor(b)
    check(oldEditor("draft B"))
    check(trial.preview(b, Kind.PASTE, "cancelled"))
    val cancelled = checkNotNull(trial.review)
    trial.cancel()
    check(trial.select(a) && trial.select(b))
    val edit = trial.bindEditor(b)
    check(!oldEditor("late input") && edit("new draft"))
    check(trial.preview(b, Kind.PASTE, "fresh"))
    val current = checkNotNull(trial.review)
    check(!trial.commit(cancelled, true) && trial.review === current)
    trial.disconnect(b.host)
    check(trial.restore(b) && !trial.commit(current, true) && !edit("stale"))
    check(trial.draft(b) == "new draft" && trial.journal.isEmpty())
    check(trial.preview(b, Kind.PASTE, "fresh") && trial.commit(checkNotNull(trial.review), true))
    check(trial.journal.single().text == "fresh")
    println("PASS cancelled paste, reselection, disconnect and fresh paste")

    check(trial.signal(agent, ActionId("local-4")))
    check(!trial.control(b, ActionId("local-4"), "collision"))
    check(trial.preview(b, Kind.SETUP))
    check(checkNotNull(trial.review).id != ActionId("local-4"))
    trial.cancel()
    val issued = checkNotNull(trial.requestFor(agent))
    check(trial.select(agent) && trial.preview(agent, Kind.DECISION))
    val waiting = checkNotNull(trial.review)
    trial.disconnect(agent.host)
    trial.withdraw(issued)
    check(trial.restore(agent) && !trial.preview(agent, Kind.DECISION) && !trial.commit(waiting, true))
    check(!trial.signal(agent, issued.id))
    check(trial.signal(agent) && trial.preview(agent, Kind.DECISION))
    val toExpire = checkNotNull(trial.review)
    trial.lock()
    check(!trial.restore(agent))
    now += 60_000
    trial.unlock()
    check(trial.restore(agent) && !trial.preview(agent, Kind.DECISION) && !trial.commit(toExpire, true))
    check(trial.journal.size == 1)
    println("PASS reserved IDs, withdrawn request and expiry during lock")

    for (changed in listOf(
        agent.copy(address = b.address), agent.copy(account = b.account), agent.copy(workspace = b.workspace),
        agent.copy(id = a.id), agent.copy(remoteId = a.remoteId), agent.copy(hostEpoch = agent.hostEpoch + 1),
        agent.copy(controllerEpoch = agent.controllerEpoch + 1)
    )) {
        check(trial.signal(agent) && trial.preview(agent, Kind.DECISION))
        val before = checkNotNull(trial.review)
        check(!trial.reconnect(agent, changed, keyMatches = true))
        check(!trial.commit(before, true) && !trial.available(agent))
        check(trial.restore(agent) && !trial.commit(before, true))
        check(trial.preview(agent, Kind.DECISION) && trial.commit(checkNotNull(trial.review), false))
    }
    check(trial.journal.drop(1).size == 7 && trial.journal.drop(1).all { it.text == "deny" })
    println("PASS rejected seven changed identity fields and accepted only fresh denials")
}

private fun selectionWorkload(fixture: RoutingFixture, a: SessionRef, b: SessionRef, agent: SessionRef) {
    val trial = fixture.newTrial { 0L }
    val expected = mutableListOf<Effect>()
    val drafts = trial.sessions.associateWith { trial.draft(it) }.toMutableMap()
    check(a.label == b.label && a.host != b.host)
    check(trial.signal(agent, ActionId("waiting")))
    var staleEditor = trial.bindEditor(b)
    repeat(100) { index ->
        val target = if (index % 2 == 0) a else b
        val marker = "marker-$index"
        check(trial.select(target))
        val beforeRotation = trial.bindEditor(target)
        check(!staleEditor("stale input"))
        val input = "Halo e\u0301 👩‍💻\n$marker"
        check(beforeRotation(input))
        drafts[target] = input
        trial.detachEditor()
        val afterRotation = trial.bindEditor(target)
        check(!beforeRotation("late composition"))
        check(trial.draft(target) == input && trial.focus == target.id)
        check(drafts.all { (ref, text) -> trial.draft(ref) == text })
        val id = ActionId("send-$index")
        check(trial.control(target, id, marker))
        expected += Effect(target.id, id, "send", marker)
        staleEditor = afterRotation
    }
    check(trial.journal == expected)
    check(trial.requestFor(agent)?.id == ActionId("waiting"))
    trial.lock()
    trial.unlock()
    check(!trial.available(b) && trial.restore(b))
    check(!staleEditor("late unlocked callback") && trial.draft(b) == drafts[b])
    println("PASS 100 duplicate-label switches, ordered sends and stale editor rejection (simulation)")
}
