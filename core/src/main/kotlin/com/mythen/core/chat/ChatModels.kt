package com.mythen.core.chat

import kotlinx.serialization.Serializable

data class RemoteExecOutput(
    val exitCode: Int,
    val stdout: ByteArray,
    val stderr: ByteArray,
    val truncated: Boolean = false,
) {
    fun stdoutText(): String = stdout.toString(Charsets.UTF_8)

    fun stderrText(): String = stderr.toString(Charsets.UTF_8)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RemoteExecOutput) return false
        return exitCode == other.exitCode &&
            stdout.contentEquals(other.stdout) &&
            stderr.contentEquals(other.stderr) &&
            truncated == other.truncated
    }

    override fun hashCode(): Int {
        var result = exitCode
        result = 31 * result + stdout.contentHashCode()
        result = 31 * result + stderr.contentHashCode()
        result = 31 * result + truncated.hashCode()
        return result
    }
}

fun interface RemoteCommandExecutor {
    fun run(command: String, stdin: ByteArray?, timeoutMs: Long, maxOutputBytes: Int): RemoteExecOutput
}

@Serializable
enum class ChatStoreKind {
    VPS_SQLITE,
    DEVICE_ENCRYPTED,
    VOLATILE,
}

@Serializable
data class ChatScope(
    val principal: String,
    val profileId: String,
    val workspace: String,
    val storeKind: ChatStoreKind,
    val conversationId: String,
) {
    init {
        validateIdentifier(principal, "principal")
        validateIdentifier(profileId, "profileId")
        validateIdentifier(workspace, "workspace")
        validateIdentifier(conversationId, "conversationId")
    }
}

@Serializable
enum class ChatRole {
    USER,
    ASSISTANT,
    SYSTEM,
}

@Serializable
enum class SaveState {
    SAVED,
    UNRESOLVED_SAVE,
    INCOMPLETE_STREAM,
    FAILED_SAVE,
}

@Serializable
data class ChatMessage(
    val messageId: String,
    val role: ChatRole,
    val text: String,
    val saveState: SaveState,
    val createdAtMs: Long,
    val recordedAtMs: Long? = null,
    val modelRouteId: String? = null,
    val reportedModelId: String? = null,
    val finishReason: String? = null,
    val incompleteReason: String? = null,
    val possibleCharge: Boolean = false,
) {
    init {
        validateIdentifier(messageId, "messageId")
        require(createdAtMs >= 0L) { "createdAtMs must be non-negative" }
        if (recordedAtMs != null) {
            require(recordedAtMs >= 0L) { "recordedAtMs must be non-negative" }
        }
    }

    fun matchesContent(other: ChatMessage): Boolean =
        messageId == other.messageId && role == other.role && text == other.text
}

@Serializable
data class ChatConversation(
    val scope: ChatScope,
    val title: String,
    val revision: Long = 0L,
    val modelRouteId: String? = null,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val messages: List<ChatMessage> = emptyList(),
    val active: Boolean = true,
) {
    init {
        require(title.length <= 256) { "title too long" }
        require(title.none { it.isISOControl() }) { "title must not contain control characters" }
        require(revision >= 0L) { "revision must be non-negative" }
        require(createdAtMs >= 0L) { "createdAtMs must be non-negative" }
        require(updatedAtMs >= createdAtMs) { "updatedAtMs must not precede createdAtMs" }
        require(messages.distinctBy { it.messageId }.size == messages.size) {
            "duplicate messageId inside conversation"
        }
    }
}

/**
 * Future-only chat storage preference (FR-035, DEC-008).
 * Changing [defaultStoreKind] applies only to newly created conversations and never relocates existing ones.
 */
@Serializable
data class ChatStoragePreference(
    val defaultStoreKind: ChatStoreKind = ChatStoreKind.VPS_SQLITE,
) {
    fun withDefaultStore(nextKind: ChatStoreKind): ChatStoragePreference =
        copy(defaultStoreKind = nextKind)

    fun scopeForNewConversation(
        principal: String,
        profileId: String,
        workspace: String,
        conversationId: String,
        explicitStoreKind: ChatStoreKind? = null,
    ): ChatScope = ChatScope(
        principal = principal,
        profileId = profileId,
        workspace = workspace,
        storeKind = explicitStoreKind ?: defaultStoreKind,
        conversationId = conversationId,
    )
}

@Serializable
enum class ProviderPreset {
    OPENAI,
    ANTHROPIC,
    GEMINI,
    OLLAMA,
    CUSTOM_COMPATIBLE,
}

private val safeCredentialRefRegex = Regex("^[A-Za-z0-9_.:-]{1,128}$")

@Serializable
data class ModelRouteProfile(
    val id: String,
    val preset: ProviderPreset,
    val baseUrl: String,
    val model: String,
    val credentialRefName: String? = null,
    val requiresCredential: Boolean = preset != ProviderPreset.OLLAMA,
    val verifiedAtMs: Long? = null,
    val lastVerifiedModelId: String? = null,
) {
    init {
        validateIdentifier(id, "route id", maxLen = 128)
        require(baseUrl.isNotBlank() && baseUrl.length <= 2048) { "invalid baseUrl length" }
        require(baseUrl.none { it.isISOControl() }) { "baseUrl must not contain control characters" }
        validateIdentifier(model, "model")
        if (credentialRefName != null) {
            require(safeCredentialRefRegex.matches(credentialRefName)) {
                "credentialRefName must be a safe opaque reference"
            }
        }
    }
}

/**
 * Pre-send transparency preview (FR-026, SEC-003).
 */
@Serializable
data class InferencePreview(
    val previewId: String,
    val executionHost: String,
    val processingDestination: String,
    val model: String,
    val credentialOwner: String,
    val possibleCharge: Boolean,
    val promptSummary: String,
    val createdAtMs: Long,
    val expiresAtMs: Long,
) {
    init {
        validateIdentifier(previewId, "previewId", maxLen = 128)
        require(executionHost.isNotBlank()) { "executionHost must not be blank" }
        require(processingDestination.isNotBlank()) { "processingDestination must not be blank" }
        require(model.isNotBlank()) { "model must not be blank" }
        require(expiresAtMs > createdAtMs) { "expiresAtMs must exceed createdAtMs" }
    }
}

@Serializable
enum class InferenceOutcome {
    VERIFIED_COMPLETE,
    INCOMPLETE_STREAM,
    REFUSED,
    TOOL_CALL_ONLY,
    MODEL_MISMATCH,
    REDIRECT_REJECTED,
    ERROR,
}

/**
 * Result of a single provider inference check or chat turn.
 * Model identity is taken only from structured API metadata and never inferred from generated prose.
 */
@Serializable
data class InferenceResult(
    val outcome: InferenceOutcome,
    val text: String,
    val finishReason: String? = null,
    val requestedModel: String,
    val reportedModelId: String? = null,
    val modelConfirmed: Boolean = false,
    val complete: Boolean = outcome == InferenceOutcome.VERIFIED_COMPLETE,
    val incomplete: Boolean = outcome == InferenceOutcome.INCOMPLETE_STREAM,
    val refused: Boolean = outcome in setOf(
        InferenceOutcome.REFUSED,
        InferenceOutcome.TOOL_CALL_ONLY,
        InferenceOutcome.MODEL_MISMATCH,
        InferenceOutcome.REDIRECT_REJECTED,
    ),
    val error: Boolean = outcome == InferenceOutcome.ERROR,
    val errorCode: String? = null,
    val errorMessage: String? = null,
    val possibleCharge: Boolean = true,
) {
    val verified: Boolean
        get() = complete && !incomplete && !refused && !error && text.isNotBlank()
}

data class InertChatOutput(
    val plainText: String,
    val strippedControlSequences: Int,
    val strippedLinks: Int,
    val strippedClipboardRequests: Int,
    val containsCodeOrCommandText: Boolean,
)

private val commandHintRegex = Regex(
    "(?m)(```|^\\s*\\$\\s+|\\b(rm\\s+-rf|curl\\s+|wget\\s+|chmod\\s+|sudo\\s+|bash\\s+-c|sh\\s+-c)\\b)",
)

/**
 * Renders model output inertly for Chat display (FR-018, SEC-007, SEC-010).
 * Strips terminal escape traps (OSC 52 clipboard writes, OSC 8 links, CSI/DCS/C0 controls)
 * and keeps any suggested commands as ordinary inert text without invoking tools or shells.
 */
fun renderInertChatText(raw: String): InertChatOutput {
    if (raw.isEmpty()) {
        return InertChatOutput(
            plainText = "",
            strippedControlSequences = 0,
            strippedLinks = 0,
            strippedClipboardRequests = 0,
            containsCodeOrCommandText = false,
        )
    }

    val out = StringBuilder(raw.length)
    var controls = 0
    var links = 0
    var clipboardRequests = 0
    var i = 0
    val n = raw.length

    fun skipStringTerminated(startIndex: Int): Int {
        var idx = startIndex
        while (idx < n) {
            val c = raw[idx]
            if (c == '\u0007' || c == '\u009C') return idx + 1
            if (c == '\u001B' && idx + 1 < n && raw[idx + 1] == '\\') return idx + 2
            idx++
        }
        return idx
    }

    fun consumeOsc(startIndex: Int): Int {
        var idx = startIndex
        val payloadEnd: Int
        val nextIndex: Int
        while (true) {
            if (idx >= n) {
                payloadEnd = n
                nextIndex = n
                break
            }
            val c = raw[idx]
            if (c == '\u0007' || c == '\u009C') {
                payloadEnd = idx
                nextIndex = idx + 1
                break
            }
            if (c == '\u001B' && idx + 1 < n && raw[idx + 1] == '\\') {
                payloadEnd = idx
                nextIndex = idx + 2
                break
            }
            idx++
        }
        val payload = raw.substring(startIndex, payloadEnd)
        val firstSemi = payload.indexOf(';')
        val cmd = if (firstSemi >= 0) payload.substring(0, firstSemi) else payload
        when (cmd) {
            "52" -> clipboardRequests++
            "8" -> {
                val rest = if (firstSemi >= 0) payload.substring(firstSemi + 1) else ""
                val secondSemi = rest.indexOf(';')
                val uri = if (secondSemi >= 0) rest.substring(secondSemi + 1) else ""
                if (uri.isNotEmpty()) links++ else controls++
            }
            else -> controls++
        }
        return nextIndex
    }

    fun consumeCsi(startIndex: Int): Int {
        var idx = startIndex
        while (idx < n && raw[idx].code in 0x30..0x3F) idx++
        while (idx < n && raw[idx].code in 0x20..0x2F) idx++
        if (idx < n && raw[idx].code in 0x40..0x7E) idx++
        controls++
        return idx
    }

    while (i < n) {
        when (val ch = raw[i]) {
            '\u001B' -> {
                if (i + 1 >= n) {
                    controls++
                    i++
                } else {
                    when (raw[i + 1]) {
                        ']' -> i = consumeOsc(i + 2)
                        '[' -> i = consumeCsi(i + 2)
                        'P', 'X', '^', '_' -> {
                            controls++
                            i = skipStringTerminated(i + 2)
                        }
                        '(', ')', '*', '+', '#', '%' -> {
                            controls++
                            i = (i + 3).coerceAtMost(n)
                        }
                        else -> {
                            controls++
                            val nextCode = raw[i + 1].code
                            i = if (nextCode in 0x20..0x7E) i + 2 else i + 1
                        }
                    }
                }
            }
            '\u009D' -> i = consumeOsc(i + 1)
            '\u009B' -> i = consumeCsi(i + 1)
            '\u0090', '\u0098', '\u009E', '\u009F' -> {
                controls++
                i = skipStringTerminated(i + 1)
            }
            '\r' -> {
                if (i + 1 < n && raw[i + 1] == '\n') {
                    out.append('\n')
                    i += 2
                } else {
                    i++
                }
            }
            '\n', '\t' -> {
                out.append(ch)
                i++
            }
            else -> {
                val code = ch.code
                if (code in 0x00..0x1F || code == 0x7F || code in 0x80..0x9F) {
                    controls++
                } else {
                    out.append(ch)
                }
                i++
            }
        }
    }

    val sanitized = out.toString()
    return InertChatOutput(
        plainText = sanitized,
        strippedControlSequences = controls,
        strippedLinks = links,
        strippedClipboardRequests = clipboardRequests,
        containsCodeOrCommandText = commandHintRegex.containsMatchIn(sanitized),
    )
}

internal fun validateIdentifier(value: String, label: String, maxLen: Int = 256) {
    require(value.isNotBlank()) { "$label must not be blank" }
    require(value.length <= maxLen) { "$label exceeds max length $maxLen" }
    require(value.none { it.isISOControl() }) { "$label must not contain control characters" }
}
