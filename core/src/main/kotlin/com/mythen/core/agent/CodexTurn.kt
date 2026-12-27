package com.mythen.core.agent

import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.serialization.json.*

enum class CodexPhase { STARTING, READY, SUBMITTED, RUNNING, REVIEW, SENT, RESOLVED, FINISHED, INTERRUPTED, FAILED, UNKNOWN }

class CommandReview internal constructor(
    internal val rpcId: JsonPrimitive,
    val command: String,
    val project: String,
    val expiresAt: Long,
)

data class CodexView(
    val phase: CodexPhase = CodexPhase.STARTING,
    val model: String = "",
    val provider: String = "",
    val project: String = "",
    val message: String = "",
    val review: CommandReview? = null,
    val lastCommandStatus: String? = null,
)

/**
 * One private stdio process, one ephemeral thread, one user turn. Never reconnect this
 * object. A reply is keyed by the in-memory review instance as well as the RPC id.
 * All calls except close run on workers. Only the reader calls run().
 */
class CodexTurn(
    private val channel: LiveAgentTransport,
    private val project: String,
    private val ask: Boolean,
    private val current: () -> Boolean,
    private val publish: (CodexView) -> Unit,
    private val now: () -> Long = { System.nanoTime() / 1_000_000L },
) : Closeable {
    private val stopped = AtomicBoolean()
    private val policy = if (ask) "untrusted" else "never"
    private var view = CodexView()
    private var threadId: String? = null
    private var turnId: String? = null
    private val commands = mutableSetOf<String>()
    private val seen = mutableSetOf<JsonPrimitive>()
    private var awaiting: JsonPrimitive? = null
    private var initialized = false
    private var finished = false

    private fun show(next: CodexView) {
        view = next
        if (current() && !stopped.get()) publish(next)
    }

    private fun send(frame: JsonObject) {
        check(current() && !stopped.get() && channel.active)
        channel.writeLine(frame.toString())
    }

    private fun rpc(method: String, id: Int?, params: JsonObject = buildJsonObject {}) {
        send(buildJsonObject {
            put("method", method)
            if (id != null) put("id", id)
            put("params", params)
        })
    }

    fun run() {
        try {
            require(project.startsWith("/") && project.safe(1024) && project.split('/').none { it == ".." })
            rpc("initialize", 1, buildJsonObject {
                put("clientInfo", buildJsonObject {
                    put("name", "mythen")
                    put("title", "Mythen")
                    put("version", "1.0.0-rc.1")
                })
            })
            while (!stopped.get() && current() && !finished) {
                val line = channel.readLine() ?: break
                require(line.length <= 1_048_576 && boundedDepth(line))
                receive(Json.parseToJsonElement(line).jsonObject)
            }
        } catch (_: Exception) {
            // An RPC error can contain credentials or arbitrary output. Keep only local status.
        } finally {
            synchronized(this) {
                if (!finished) end(if (view.phase in setOf(CodexPhase.STARTING, CodexPhase.READY)) CodexPhase.FAILED else CodexPhase.UNKNOWN)
            }
            close()
        }
    }

    @Synchronized
    fun submit(prompt: String) {
        if (view.phase != CodexPhase.READY || stopped.get() || !current() ||
            prompt.isBlank() || prompt.length > 8192) return
        show(view.copy(phase = CodexPhase.SUBMITTED))
        try {
            rpc("turn/start", 3, buildJsonObject {
                put("threadId", threadId)
                put("approvalPolicy", policy)
                put("approvalsReviewer", "user")
                put("sandboxPolicy", buildJsonObject { put("type", "readOnly"); put("networkAccess", false) })
                put("input", buildJsonArray {
                    add(buildJsonObject { put("type", "text"); put("text", prompt); put("text_elements", buildJsonArray {}) })
                })
            })
        } catch (_: Exception) {
            end(CodexPhase.UNKNOWN)
            close()
        }
    }

    @Synchronized
    fun decide(review: CommandReview, allow: Boolean) {
        if (view.review !== review || view.phase != CodexPhase.REVIEW || stopped.get() || !current()) return
        if (now() >= review.expiresAt) {
            end(CodexPhase.UNKNOWN)
            close()
            return
        }
        awaiting = review.rpcId
        show(view.copy(phase = CodexPhase.SENT, review = null))
        try {
            send(buildJsonObject {
                put("id", review.rpcId)
                put("result", buildJsonObject { put("decision", if (allow) "accept" else "decline") })
            })
        } catch (_: Exception) {
            end(CodexPhase.UNKNOWN)
            close()
        }
    }

    @Synchronized
    private fun receive(frame: JsonObject) {
        check(current() && !stopped.get() && !finished && "error" !in frame)
        val method = frame["method"]?.jsonPrimitive?.content
        if (method == null) {
            val result = frame.getValue("result").jsonObject
            when (frame["id"]) {
                JsonPrimitive(1) -> {
                    check(!initialized && result.str("userAgent").substringBefore(' ') == "mythen/0.172.0")
                    initialized = true
                    rpc("initialized", null)
                    rpc("thread/start", 2, buildJsonObject {
                        put("cwd", project)
                        put("ephemeral", true)
                        put("sandbox", "read-only")
                        put("approvalPolicy", policy)
                        put("approvalsReviewer", "user")
                    })
                }
                JsonPrimitive(2) -> {
                    check(initialized && threadId == null && result.str("approvalPolicy") == policy &&
                        result.str("approvalsReviewer") == "user" && result.str("cwd") == project)
                    val sandbox = result.getValue("sandbox").jsonObject
                    check(sandbox.str("type") == "readOnly" && sandbox["networkAccess"] == JsonPrimitive(false))
                    threadId = result.getValue("thread").jsonObject.str("id")
                    show(CodexView(CodexPhase.READY, result.str("model"), result.str("modelProvider"), project))
                }
                JsonPrimitive(3) -> {
                    check(view.phase == CodexPhase.SUBMITTED && turnId == null)
                    turnId = result.getValue("turn").jsonObject.str("id")
                    show(view.copy(phase = CodexPhase.RUNNING))
                }
                else -> error("Unexpected reply")
            }
            return
        }
        val p = frame["params"] as? JsonObject ?: return check("id" !in frame)
        if ("id" in frame) {
            check(method == "item/commandExecution/requestApproval" && ask && view.review == null && awaiting == null)
            val id = frame.getValue("id").jsonPrimitive
            check((id.isString && id.content.safe(128) || id.longOrNull != null) && seen.size < 128 && seen.add(id))
            check(p.str("threadId") == threadId && p.str("turnId") == turnId && p.str("itemId") in commands)
            check(p.str("kind") == "command" && p.str("cwd") == project && p["networkApprovalContext"].absent())
            val allowed = p["availableDecisions"] as? JsonArray
            if (allowed != null) check(JsonPrimitive("accept") in allowed && JsonPrimitive("decline") in allowed)
            val review = CommandReview(id, p.str("command", 4096), project, now() + 60_000)
            show(view.copy(phase = CodexPhase.REVIEW, review = review))
            return
        }
        if (method == "error") error("Remote failure")
        if (method !in setOf("turn/completed", "item/started", "item/completed", "serverRequest/resolved")) return
        check(p.str("threadId") == threadId && turnId != null)
        if (method == "serverRequest/resolved") {
            val id = p["requestId"]
            check(id != null && (id == awaiting || id == view.review?.rpcId))
            awaiting = null
            show(view.copy(phase = CodexPhase.RESOLVED, review = null))
        } else if (method == "turn/completed") {
            val turn = p.getValue("turn").jsonObject
            check(turn.str("id") == turnId)
            end(when (turn.str("status")) {
                "completed" -> CodexPhase.FINISHED
                "interrupted" -> CodexPhase.INTERRUPTED
                else -> CodexPhase.FAILED
            })
        } else {
            check(p.str("turnId") == turnId)
            val item = p.getValue("item").jsonObject
            when (item.str("type")) {
                "commandExecution" -> {
                    val id = item.str("id")
                    if (method == "item/started") check(commands.size < 128 && commands.add(id))
                    else {
                        commands.remove(id)
                        check(view.review == null)
                        show(view.copy(lastCommandStatus = item.str("status")))
                    }
                }
                "agentMessage" -> if (method == "item/completed") {
                    val text = item.getValue("text").jsonPrimitive.content
                    show(view.copy(message = (view.message + "\n" + text).trim().takeLast(32_768)))
                }
            }
        }
    }

    private fun end(phase: CodexPhase) {
        finished = true
        show(view.copy(phase = phase, review = null))
    }

    override fun close() {
        if (stopped.compareAndSet(false, true)) runCatching { channel.close() }
    }

    private fun JsonObject.str(key: String, limit: Int = 1024): String {
        val value = getValue(key).jsonPrimitive
        require(value.isString && value.content.safe(limit))
        return value.content
    }

    private fun String.safe(limit: Int) = isNotBlank() && length <= limit &&
        none { it.isISOControl() || it.category == CharCategory.FORMAT || it == '\u2028' || it == '\u2029' }

    private fun JsonElement?.absent() = this == null || this == JsonNull

    private fun boundedDepth(line: String): Boolean {
        var quoted = false
        var escaped = false
        var depth = 0
        for (ch in line) when {
            escaped -> escaped = false
            quoted && ch == '\\' -> escaped = true
            ch == '"' -> quoted = !quoted
            !quoted && (ch == '{' || ch == '[') -> if (++depth > 48) return false
            !quoted && (ch == '}' || ch == ']') -> if (--depth < 0) return false
        }
        return depth == 0 && !quoted
    }
}
