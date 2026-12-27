package com.mythen.core.chat

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class NormalizedOrigin(
    val scheme: String,
    val host: String,
    val port: Int,
) {
    val originString: String
        get() = if (':' in host) "$scheme://[$host]:$port" else "$scheme://$host:$port"
}

enum class OriginRejectionReason {
    MALFORMED_URL,
    EMBEDDED_CREDENTIALS,
    NON_HTTPS_EXTERNAL,
    NON_OLLAMA_LOOPBACK_HTTP,
    FRAGMENT_NOT_ALLOWED,
    MISSING_HOST,
    INVALID_PORT,
    REDIRECT_REJECTED,
    ORIGIN_CHANGED,
    MISSING_CREDENTIAL_REF,
    INVALID_MODEL_IDENTIFIER,
}

sealed class OriginCheckResult {
    data class Valid(
        val uri: URI,
        val origin: NormalizedOrigin,
        val isLoopback: Boolean,
        val requiresTls: Boolean,
    ) : OriginCheckResult()

    data class Rejected(
        val reason: OriginRejectionReason,
        val detail: String,
    ) : OriginCheckResult()
}

sealed class DestinationUpdateResult {
    data class Updated(
        val route: ModelRouteProfile,
        val originChanged: Boolean,
        val credentialCleared: Boolean,
    ) : DestinationUpdateResult()

    data class Rejected(
        val reason: OriginRejectionReason,
        val detail: String,
        val preservedRoute: ModelRouteProfile,
    ) : DestinationUpdateResult()
}

private val safeModelIdRegex = Regex("^[A-Za-z0-9._:-]{1,128}$")

/**
 * Enforces SEC-011 origin and URL validation across all Chat provider routes.
 * External endpoints require HTTPS + TLS. Loopback HTTP is permitted solely for explicit local OLLAMA.
 */
object OriginValidator {
    fun validate(rawUrl: String, preset: ProviderPreset): OriginCheckResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isISOControl() || it.isWhitespace() }) {
            return OriginCheckResult.Rejected(
                OriginRejectionReason.MALFORMED_URL,
                "URL must be non-empty without whitespace or control characters",
            )
        }
        val uri = try {
            URI(trimmed).parseServerAuthority()
        } catch (ex: URISyntaxException) {
            return OriginCheckResult.Rejected(
                OriginRejectionReason.MALFORMED_URL,
                "Malformed URL: ${ex.reason}",
            )
        }

        if (uri.rawUserInfo != null || uri.userInfo != null) {
            return OriginCheckResult.Rejected(
                OriginRejectionReason.EMBEDDED_CREDENTIALS,
                "Embedded credentials in URL are forbidden",
            )
        }
        val rawAuthority = uri.rawAuthority.orEmpty()
        if ('@' in rawAuthority) {
            return OriginCheckResult.Rejected(
                OriginRejectionReason.EMBEDDED_CREDENTIALS,
                "Embedded credentials in URL authority are forbidden",
            )
        }
        if (uri.rawQuery != null) {
            return OriginCheckResult.Rejected(
                OriginRejectionReason.EMBEDDED_CREDENTIALS,
                "Use a credential reference instead of URL parameters",
            )
        }
        if (uri.rawFragment != null) {
            return OriginCheckResult.Rejected(
                OriginRejectionReason.FRAGMENT_NOT_ALLOWED,
                "URL fragments are not allowed",
            )
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "https" && scheme != "http") {
            return OriginCheckResult.Rejected(
                OriginRejectionReason.NON_HTTPS_EXTERNAL,
                "Unsupported URL scheme",
            )
        }

        val rawHost = uri.host
        if (rawHost.isNullOrBlank()) {
            return OriginCheckResult.Rejected(
                OriginRejectionReason.MISSING_HOST,
                "Host is missing",
            )
        }
        val normalizedHost = rawHost.removePrefix("[").removeSuffix("]").lowercase(Locale.ROOT)
        if (normalizedHost.isBlank() || '@' in normalizedHost) {
            return OriginCheckResult.Rejected(
                OriginRejectionReason.MISSING_HOST,
                "Invalid host",
            )
        }

        val isLoopback = isLoopbackHost(normalizedHost)
        val effectivePort = if (uri.port != -1) {
            uri.port
        } else {
            if (scheme == "https") 443 else 80
        }
        if (effectivePort !in 1..65535) {
            return OriginCheckResult.Rejected(
                OriginRejectionReason.INVALID_PORT,
                "Port out of range",
            )
        }

        if (scheme == "http") {
            if (!isLoopback) {
                return OriginCheckResult.Rejected(
                    OriginRejectionReason.NON_HTTPS_EXTERNAL,
                    "Non-loopback HTTP is rejected; HTTPS with TLS is required",
                )
            }
            if (preset != ProviderPreset.OLLAMA) {
                return OriginCheckResult.Rejected(
                    OriginRejectionReason.NON_OLLAMA_LOOPBACK_HTTP,
                    "Loopback HTTP is allowed only for explicit local OLLAMA routes",
                )
            }
        }

        val origin = NormalizedOrigin(
            scheme = scheme,
            host = normalizedHost,
            port = effectivePort,
        )
        return OriginCheckResult.Valid(
            uri = uri,
            origin = origin,
            isLoopback = isLoopback,
            requiresTls = scheme == "https",
        )
    }

    fun isLoopbackHost(normalizedHost: String): Boolean =
        normalizedHost == "localhost" ||
            normalizedHost == "127.0.0.1" ||
            normalizedHost == "::1" ||
            normalizedHost == "0:0:0:0:0:0:0:1"

    /**
     * Updates a route destination safely. Any change in normalized origin or preset immediately
     * invalidates [ModelRouteProfile.credentialRefName] and prior verification metadata so an existing
     * credential is never forwarded to a changed origin (SEC-011).
     */
    fun updateDestination(
        current: ModelRouteProfile,
        newBaseUrl: String,
        newPreset: ProviderPreset = current.preset,
        newModel: String = current.model,
    ): DestinationUpdateResult {
        val nextCheck = validate(newBaseUrl, newPreset)
        if (nextCheck is OriginCheckResult.Rejected) {
            return DestinationUpdateResult.Rejected(nextCheck.reason, nextCheck.detail, current)
        }
        val validNext = nextCheck as OriginCheckResult.Valid
        if (!safeModelIdRegex.matches(newModel) || ".." in newModel) {
            return DestinationUpdateResult.Rejected(
                OriginRejectionReason.INVALID_MODEL_IDENTIFIER,
                "Invalid model identifier",
                current,
            )
        }

        val prevCheck = validate(current.baseUrl, current.preset)
        val originChanged = when (prevCheck) {
            is OriginCheckResult.Valid -> prevCheck.origin != validNext.origin ||
                prevCheck.uri.rawPath.orEmpty().trimEnd('/') != validNext.uri.rawPath.orEmpty().trimEnd('/') ||
                newPreset != current.preset
            is OriginCheckResult.Rejected -> true
        }

        val updated = if (originChanged) {
            current.copy(
                preset = newPreset,
                baseUrl = newBaseUrl.trim(),
                model = newModel,
                credentialRefName = null,
                requiresCredential = newPreset != ProviderPreset.OLLAMA,
                verifiedAtMs = null,
                lastVerifiedModelId = null,
            )
        } else {
            val routeChanged = newBaseUrl.trim() != current.baseUrl.trim() || newModel != current.model
            current.copy(
                preset = newPreset,
                baseUrl = newBaseUrl.trim(),
                model = newModel,
                verifiedAtMs = if (routeChanged) null else current.verifiedAtMs,
                lastVerifiedModelId = if (routeChanged) null else current.lastVerifiedModelId,
            )
        }

        return DestinationUpdateResult.Updated(
            route = updated,
            originChanged = originChanged,
            credentialCleared = originChanged && current.credentialRefName != null,
        )
    }
}

data class ChatPromptMessage(
    val role: ChatRole,
    val content: String,
)

data class BuiltProviderRequest(
    val preset: ProviderPreset,
    val endpointUrl: String,
    val origin: NormalizedOrigin,
    val method: String,
    val headersRedacted: Map<String, String>,
    val credentialHeaderName: String?,
    val credentialHeaderPrefix: String?,
    val credentialRefName: String?,
    val bodyJson: String,
    val requiresTls: Boolean,
    val allowsRedirects: Boolean = false,
)

sealed class RequestBuildResult {
    data class Ready(val request: BuiltProviderRequest) : RequestBuildResult()
    data class Rejected(val reason: OriginRejectionReason, val detail: String) : RequestBuildResult()
}

data class VpsHttpInvocation(
    val command: String,
    val stdinBytes: ByteArray,
    val origin: NormalizedOrigin,
    val endpointUrl: String,
    val credentialRefName: String?,
    val requiresTls: Boolean,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VpsHttpInvocation) return false
        return command == other.command &&
            stdinBytes.contentEquals(other.stdinBytes) &&
            origin == other.origin &&
            endpointUrl == other.endpointUrl &&
            credentialRefName == other.credentialRefName &&
            requiresTls == other.requiresTls
    }

    override fun hashCode(): Int {
        var result = command.hashCode()
        result = 31 * result + stdinBytes.contentHashCode()
        result = 31 * result + origin.hashCode()
        result = 31 * result + endpointUrl.hashCode()
        result = 31 * result + (credentialRefName?.hashCode() ?: 0)
        result = 31 * result + requiresTls.hashCode()
        return result
    }
}

object ProviderRequestBuilder {
    fun resolveEndpointUrl(route: ModelRouteProfile): Result<Pair<NormalizedOrigin, String>> {
        val originCheck = OriginValidator.validate(route.baseUrl, route.preset)
        if (originCheck is OriginCheckResult.Rejected) {
            return Result.failure(IllegalArgumentException("${originCheck.reason.name}:${originCheck.detail}"))
        }
        val valid = originCheck as OriginCheckResult.Valid
        if (!safeModelIdRegex.matches(route.model) || ".." in route.model) {
            return Result.failure(IllegalArgumentException("${OriginRejectionReason.INVALID_MODEL_IDENTIFIER.name}:bad_model"))
        }

        val rawPath = valid.uri.rawPath.orEmpty().trimEnd('/')
        val fullPath = when (route.preset) {
            ProviderPreset.OPENAI -> when {
                rawPath.endsWith("/responses") -> rawPath
                rawPath.endsWith("/v1") -> "$rawPath/responses"
                rawPath.isEmpty() -> "/v1/responses"
                else -> "$rawPath/v1/responses"
            }
            ProviderPreset.ANTHROPIC -> when {
                rawPath.endsWith("/messages") -> rawPath
                rawPath.endsWith("/v1") -> "$rawPath/messages"
                rawPath.isEmpty() -> "/v1/messages"
                else -> "$rawPath/v1/messages"
            }
            ProviderPreset.GEMINI -> when {
                rawPath.endsWith(":generateContent") -> rawPath
                rawPath.endsWith("/v1beta") || rawPath.endsWith("/v1") -> "$rawPath/models/${route.model}:generateContent"
                rawPath.isEmpty() -> "/v1beta/models/${route.model}:generateContent"
                else -> "$rawPath/v1beta/models/${route.model}:generateContent"
            }
            ProviderPreset.OLLAMA -> when {
                rawPath.endsWith("/api/chat") -> rawPath
                rawPath.endsWith("/api") -> "$rawPath/chat"
                rawPath.isEmpty() -> "/api/chat"
                else -> "$rawPath/api/chat"
            }
            ProviderPreset.CUSTOM_COMPATIBLE -> when {
                rawPath.endsWith("/chat/completions") -> rawPath
                rawPath.endsWith("/v1") -> "$rawPath/chat/completions"
                rawPath.isEmpty() -> "/v1/chat/completions"
                else -> "$rawPath/v1/chat/completions"
            }
        }
        return Result.success(valid.origin to "${valid.origin.originString}$fullPath")
    }

    fun build(
        route: ModelRouteProfile,
        approvedOrigin: NormalizedOrigin,
        messages: List<ChatPromptMessage>,
        stream: Boolean = false,
        maxTokens: Int = 1024,
    ): RequestBuildResult {
        val originCheck = OriginValidator.validate(route.baseUrl, route.preset)
        if (originCheck is OriginCheckResult.Rejected) {
            return RequestBuildResult.Rejected(originCheck.reason, originCheck.detail)
        }
        val valid = originCheck as OriginCheckResult.Valid
        if (valid.origin != approvedOrigin) {
            return RequestBuildResult.Rejected(
                OriginRejectionReason.ORIGIN_CHANGED,
                "Destination origin changed from approved origin",
            )
        }
        val presetHost = when (route.credentialRefName) {
            "OPENAI_API_KEY" -> "api.openai.com"
            "ANTHROPIC_API_KEY" -> "api.anthropic.com"
            "GEMINI_API_KEY", "GOOGLE_API_KEY" -> "generativelanguage.googleapis.com"
            else -> null
        }
        if (presetHost != null && valid.origin != NormalizedOrigin("https", presetHost, 443)) {
            return RequestBuildResult.Rejected(
                OriginRejectionReason.ORIGIN_CHANGED,
                "Choose a separate credential for this destination",
            )
        }
        if (route.requiresCredential && route.credentialRefName.isNullOrBlank()) {
            return RequestBuildResult.Rejected(
                OriginRejectionReason.MISSING_CREDENTIAL_REF,
                "Route requires a credential reference bound to this origin",
            )
        }
        if (!safeModelIdRegex.matches(route.model) || ".." in route.model) {
            return RequestBuildResult.Rejected(
                OriginRejectionReason.INVALID_MODEL_IDENTIFIER,
                "Invalid model identifier",
            )
        }

        val endpointUrl = resolveEndpointUrl(route).getOrElse {
            return RequestBuildResult.Rejected(OriginRejectionReason.MALFORMED_URL, it.message ?: "invalid_url")
        }.second

        val bodyJson = buildBodyJson(route, messages, stream, maxTokens)
        val headersRedacted = linkedMapOf("Content-Type" to "application/json")
        var credHeaderName: String? = null
        var credHeaderPrefix: String? = null
        val ref = route.credentialRefName

        when (route.preset) {
            ProviderPreset.OPENAI -> {
                if (ref != null) {
                    credHeaderName = "Authorization"
                    credHeaderPrefix = "Bearer "
                    headersRedacted["Authorization"] = "Bearer <ref:$ref>"
                }
            }
            ProviderPreset.ANTHROPIC -> {
                headersRedacted["anthropic-version"] = "2023-06-01"
                if (ref != null) {
                    credHeaderName = "x-api-key"
                    credHeaderPrefix = ""
                    headersRedacted["x-api-key"] = "<ref:$ref>"
                }
            }
            ProviderPreset.GEMINI -> {
                if (ref != null) {
                    credHeaderName = "x-goog-api-key"
                    credHeaderPrefix = ""
                    headersRedacted["x-goog-api-key"] = "<ref:$ref>"
                }
            }
            ProviderPreset.OLLAMA -> {
                if (ref != null) {
                    credHeaderName = "Authorization"
                    credHeaderPrefix = "Bearer "
                    headersRedacted["Authorization"] = "Bearer <ref:$ref>"
                }
            }
            ProviderPreset.CUSTOM_COMPATIBLE -> {
                if (ref != null) {
                    credHeaderName = "Authorization"
                    credHeaderPrefix = "Bearer "
                    headersRedacted["Authorization"] = "Bearer <ref:$ref>"
                }
            }
        }

        return RequestBuildResult.Ready(
            BuiltProviderRequest(
                preset = route.preset,
                endpointUrl = endpointUrl,
                origin = valid.origin,
                method = "POST",
                headersRedacted = headersRedacted,
                credentialHeaderName = credHeaderName,
                credentialHeaderPrefix = credHeaderPrefix,
                credentialRefName = ref,
                bodyJson = bodyJson,
                requiresTls = valid.requiresTls,
                allowsRedirects = false,
            ),
        )
    }

    /**
     * Builds a fixed, non-interpolated VPS Python 3 HTTP invocation where credentials are resolved
     * strictly by reference on the VPS and never passed in command-line arguments or logs.
     */
    fun buildVpsHttpInvocation(
        request: BuiltProviderRequest,
        timeoutSec: Int = 60,
        maxResponseBytes: Int = 262_144,
    ): VpsHttpInvocation {
        val staticHeaders = buildJsonObject {
            for ((k, v) in request.headersRedacted) {
                if (!k.equals(request.credentialHeaderName, ignoreCase = true)) {
                    put(k, v)
                }
            }
        }
        val envelope = buildJsonObject {
            put("url", request.endpointUrl)
            put("method", request.method)
            put("body_json", request.bodyJson)
            put("headers_static", staticHeaders)
            put("credential_header_name", request.credentialHeaderName)
            put("credential_header_prefix", request.credentialHeaderPrefix ?: "")
            put("credential_ref_name", request.credentialRefName)
            put("allow_loopback_http", request.preset == ProviderPreset.OLLAMA && !request.requiresTls)
            put("timeout_sec", timeoutSec.coerceIn(1, 300))
            put("max_response_bytes", maxResponseBytes.coerceIn(1024, 1_048_576))
        }
        return VpsHttpInvocation(
            command = FIXED_VPS_HTTP_COMMAND,
            stdinBytes = envelope.toString().toByteArray(Charsets.UTF_8),
            origin = request.origin,
            endpointUrl = request.endpointUrl,
            credentialRefName = request.credentialRefName,
            requiresTls = request.requiresTls,
        )
    }

    /**
     * Builds a human-readable redacted curl command for setup guides without embedding secret values.
     */
    fun buildRedactedCurlPreview(request: BuiltProviderRequest): String {
        val flags = mutableListOf(
            "curl",
            "-sS",
            "--max-redirs",
            "0",
        )
        if (request.requiresTls) {
            flags.add("--proto")
            flags.add("=https")
            flags.add("--tlsv1.2")
        }
        flags.add("-X")
        flags.add(request.method)
        for ((k, v) in request.headersRedacted) {
            flags.add("-H")
            flags.add("$k: $v")
        }
        flags.add("--data-binary")
        flags.add("@-")
        flags.add(request.endpointUrl)
        return flags.joinToString(" ")
    }

    private fun buildBodyJson(
        route: ModelRouteProfile,
        messages: List<ChatPromptMessage>,
        stream: Boolean,
        maxTokens: Int,
    ): String {
        return when (route.preset) {
            ProviderPreset.OPENAI -> {
                val inputArr = buildJsonArray {
                    for (m in messages) {
                        add(
                            buildJsonObject {
                                put("role", roleName(m.role))
                                put("content", m.content)
                            },
                        )
                    }
                }
                buildJsonObject {
                    put("model", route.model)
                    put("input", inputArr)
                    put("stream", stream)
                }.toString()
            }
            ProviderPreset.ANTHROPIC -> {
                val systemParts = messages.filter { it.role == ChatRole.SYSTEM }.map { it.content }
                val chatMessages = buildJsonArray {
                    for (m in messages.filter { it.role != ChatRole.SYSTEM }) {
                        add(
                            buildJsonObject {
                                put("role", if (m.role == ChatRole.ASSISTANT) "assistant" else "user")
                                put("content", m.content)
                            },
                        )
                    }
                }
                buildJsonObject {
                    put("model", route.model)
                    put("max_tokens", maxTokens.coerceIn(1, 32_768))
                    if (systemParts.isNotEmpty()) {
                        put("system", systemParts.joinToString("\n\n"))
                    }
                    put("messages", chatMessages)
                    put("stream", stream)
                }.toString()
            }
            ProviderPreset.GEMINI -> {
                val systemParts = messages.filter { it.role == ChatRole.SYSTEM }.map { it.content }
                val contents = buildJsonArray {
                    for (m in messages.filter { it.role != ChatRole.SYSTEM }) {
                        add(
                            buildJsonObject {
                                put("role", if (m.role == ChatRole.ASSISTANT) "model" else "user")
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(buildJsonObject { put("text", m.content) })
                                    },
                                )
                            },
                        )
                    }
                }
                buildJsonObject {
                    if (systemParts.isNotEmpty()) {
                        put(
                            "systemInstruction",
                            buildJsonObject {
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(buildJsonObject { put("text", systemParts.joinToString("\n\n")) })
                                    },
                                )
                            },
                        )
                    }
                    put("contents", contents)
                }.toString()
            }
            ProviderPreset.OLLAMA,
            ProviderPreset.CUSTOM_COMPATIBLE,
            -> {
                val msgArr = buildJsonArray {
                    for (m in messages) {
                        add(
                            buildJsonObject {
                                put("role", roleName(m.role))
                                put("content", m.content)
                            },
                        )
                    }
                }
                buildJsonObject {
                    put("model", route.model)
                    put("messages", msgArr)
                    put("stream", stream)
                }.toString()
            }
        }
    }

    private fun roleName(role: ChatRole): String = when (role) {
        ChatRole.USER -> "user"
        ChatRole.ASSISTANT -> "assistant"
        ChatRole.SYSTEM -> "system"
    }

    // Strictly static Python 3 HTTPS client with redirect blocking, default TLS cert validation,
    // and reference-only credential lookup (zero single quotes so POSIX sh -c needs no escaping).
    val FIXED_HTTP_PYTHON_SCRIPT: String = """
import json, os, ssl, sys, urllib.error, urllib.parse, urllib.request
def out(obj):
    sys.stdout.write(json.dumps(obj, separators=(",", ":")))
    sys.exit(0)
def fail(err, detail="", extra=None):
    res = {"ok": False, "error": err, "detail": detail}
    if extra:
        res.update(extra)
    out(res)
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        raise urllib.error.HTTPError(req.full_url, code, "redirect_rejected", headers, fp)
try:
    env = json.loads(sys.stdin.buffer.read().decode("utf-8"))
except Exception as e:
    fail("bad_request_envelope", str(e))
url = env.get("url", "")
parsed = urllib.parse.urlsplit(url)
scheme = (parsed.scheme or "").lower()
host = (parsed.hostname or "").lower()
if parsed.username or parsed.password:
    fail("embedded_credentials", "forbidden")
allow_loop = bool(env.get("allow_loopback_http", False))
if scheme == "http":
    if not (allow_loop and host in ("localhost", "127.0.0.1", "::1")):
        fail("non_https_rejected", "https_required")
elif scheme != "https":
    fail("invalid_scheme", scheme)
headers = dict(env.get("headers_static") or {})
cred_header = env.get("credential_header_name")
cred_ref = env.get("credential_ref_name")
if cred_header and cred_ref:
    secret = os.environ.get(cred_ref)
    if not secret:
        cred_file = os.path.join(os.path.expanduser("~"), ".config", "mythen", "credentials.json")
        if os.path.exists(cred_file):
            try:
                with open(cred_file, "r", encoding="utf-8") as cf:
                    secret = (json.load(cf) or {}).get(cred_ref)
            except Exception:
                secret = None
    if not isinstance(secret, str) or not secret or not secret.isprintable():
        fail("missing_credential_ref")
    headers[cred_header] = (env.get("credential_header_prefix") or "") + secret
req = urllib.request.Request(url=url, data=(env.get("body_json") or "").encode("utf-8"), headers=headers, method=env.get("method", "POST"))
handlers = [urllib.request.ProxyHandler({}), NoRedirect()]
if scheme == "https":
    ctx = ssl.create_default_context()
    ctx.check_hostname = True
    ctx.verify_mode = ssl.CERT_REQUIRED
    handlers.append(urllib.request.HTTPSHandler(context=ctx))
opener = urllib.request.build_opener(*handlers)
max_bytes = int(env.get("max_response_bytes", 262144))
timeout_sec = int(env.get("timeout_sec", 60))
try:
    with opener.open(req, timeout=timeout_sec) as resp:
        raw = resp.read(max_bytes + 1)
        trunc = len(raw) > max_bytes
        if trunc:
            raw = raw[:max_bytes]
        out({"ok": True, "status": resp.status, "final_url": resp.geturl(), "truncated": trunc, "body": raw.decode("utf-8", errors="replace")})
except urllib.error.HTTPError as he:
    if 300 <= he.code < 400:
        fail("redirect_rejected", "http_redirect_blocked", {"status": he.code})
    out({"ok": True, "status": he.code, "final_url": url, "truncated": False, "body": ""})
except Exception as e:
    fail("transport_error")
""".trim()

    val FIXED_VPS_HTTP_COMMAND: String = "python3 -c '$FIXED_HTTP_PYTHON_SCRIPT'"
}

data class RawProviderResponse(
    val httpStatus: Int,
    val body: String,
    val finalUrl: String? = null,
    val redirectedFromUrl: String? = null,
    val streamTruncated: Boolean = false,
    val transportError: String? = null,
    val modelAliases: Map<String, Set<String>> = emptyMap(),
)

/**
 * Strict response parser for all 5 provider routes (PRD section 8.2, Phase 08 exit checks, SEC-010, SEC-011).
 * Never infers model identity from generated prose and rejects tool-only, blocked, truncated,
 * error-body, redirect, or mismatched-model responses.
 */
object ProviderResponseParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    fun parse(
        route: ModelRouteProfile,
        approvedOrigin: NormalizedOrigin,
        response: RawProviderResponse,
    ): InferenceResult {
        if (response.redirectedFromUrl != null || response.httpStatus in 300..399) {
            return InferenceResult(
                outcome = InferenceOutcome.REDIRECT_REJECTED,
                text = "",
                requestedModel = route.model,
                errorCode = "redirect_rejected",
                errorMessage = "Redirects are forbidden across model routes",
                possibleCharge = route.requiresCredential,
            )
        }
        if (response.finalUrl != null) {
            val finalCheck = OriginValidator.validate(response.finalUrl, route.preset)
            if (finalCheck !is OriginCheckResult.Valid || finalCheck.origin != approvedOrigin) {
                return InferenceResult(
                    outcome = InferenceOutcome.REDIRECT_REJECTED,
                    text = "",
                    requestedModel = route.model,
                    errorCode = "origin_mismatch",
                    errorMessage = "Response final URL origin did not match approved destination",
                    possibleCharge = route.requiresCredential,
                )
            }
        }

        if (response.httpStatus !in 200..299 && response.httpStatus != 0) {
            val errDetail = "http_${response.httpStatus}"
            return InferenceResult(
                outcome = InferenceOutcome.ERROR,
                text = "",
                requestedModel = route.model,
                errorCode = "http_${response.httpStatus}",
                errorMessage = errDetail,
                possibleCharge = route.requiresCredential,
            )
        }

        val parsed = when (route.preset) {
            ProviderPreset.OPENAI -> parseOpenAiResponses(route, response)
            ProviderPreset.ANTHROPIC -> parseAnthropicMessages(route, response)
            ProviderPreset.GEMINI -> parseGeminiGenerateContent(route, response)
            ProviderPreset.OLLAMA -> parseOllamaChat(route, response)
            ProviderPreset.CUSTOM_COMPATIBLE -> parseCustomChatCompletions(route, response)
        }

        if (response.transportError != null && parsed.complete) {
            return parsed.copy(
                outcome = InferenceOutcome.INCOMPLETE_STREAM,
                complete = false,
                incomplete = true,
                errorMessage = response.transportError,
            )
        }
        if (response.transportError != null && parsed.outcome == InferenceOutcome.ERROR && parsed.text.isNotEmpty()) {
            return parsed.copy(
                outcome = InferenceOutcome.INCOMPLETE_STREAM,
                complete = false,
                incomplete = true,
                error = false,
                errorMessage = response.transportError,
            )
        }

        // Enforce structured model identity verification (never infer from prose).
        if (parsed.complete) {
            val reported = parsed.reportedModelId
            if (reported != null) {
                val aliases = response.modelAliases[route.model].orEmpty()
                val matches = reported == route.model || reported in aliases
                if (!matches) {
                    return InferenceResult(
                        outcome = InferenceOutcome.MODEL_MISMATCH,
                        text = "",
                        finishReason = parsed.finishReason,
                        requestedModel = route.model,
                        reportedModelId = reported,
                        modelConfirmed = false,
                        errorCode = "model_mismatch",
                        errorMessage = "Reported model '$reported' did not match requested '${route.model}'",
                        possibleCharge = route.requiresCredential,
                    )
                }
                return parsed.copy(modelConfirmed = true)
            }
            return parsed.copy(modelConfirmed = false)
        }

        return parsed
    }

    private fun parseOpenAiResponses(
        route: ModelRouteProfile,
        response: RawProviderResponse,
    ): InferenceResult {
        val body = response.body.trim()
        if (isSsePayload(body)) {
            return parseOpenAiResponsesSse(route, body, response)
        }
        if (body.isEmpty()) {
            return errorResult(route, "empty_response", response.transportError ?: "Empty response")
        }
        val obj = parseJsonObjectOrNull(body)
            ?: return errorResult(route, "invalid_json", "Invalid JSON from OpenAI Responses")

        if (obj["error"] != null && obj["error"] !is JsonNull) {
            val msg = extractErrorTextFromObj(obj["error"])
            return errorResult(route, "provider_error", msg ?: "OpenAI error response")
        }

        val reportedModel = obj.stringOrNull("model")
        val status = obj.stringOrNull("status")
        val outputArr = obj["output"] as? JsonArray

        val textParts = mutableListOf<String>()
        var hasToolCalls = false
        var hasRefusal = false

        if (outputArr != null) {
            for (itemEl in outputArr) {
                val item = itemEl as? JsonObject ?: continue
                val itemType = item.stringOrNull("type")
                if (itemType == "function_call" || itemType == "tool_call" || itemType == "custom_tool_call") {
                    hasToolCalls = true
                }
                val contentArr = item["content"] as? JsonArray ?: continue
                for (cEl in contentArr) {
                    val c = cEl as? JsonObject ?: continue
                    when (c.stringOrNull("type")) {
                        "output_text", "text" -> c.stringOrNull("text")?.let { if (it.isNotEmpty()) textParts.add(it) }
                        "refusal" -> hasRefusal = true
                        "tool_use", "function_call" -> hasToolCalls = true
                    }
                }
            }
        }
        if (textParts.isEmpty()) {
            obj.stringOrNull("output_text")?.let { if (it.isNotEmpty()) textParts.add(it) }
        }

        val inert = renderInertChatText(textParts.joinToString(""))
        if (hasRefusal) {
            return InferenceResult(
                outcome = InferenceOutcome.REFUSED,
                text = inert.plainText,
                finishReason = status ?: "refusal",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "refusal",
                possibleCharge = route.requiresCredential,
            )
        }
        if (hasToolCalls && inert.plainText.isBlank()) {
            return InferenceResult(
                outcome = InferenceOutcome.TOOL_CALL_ONLY,
                text = "",
                finishReason = status ?: "tool_call",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "tool_call_only",
                errorMessage = "Chat rejects tool-call-only replies",
                possibleCharge = route.requiresCredential,
            )
        }
        if (response.streamTruncated || response.transportError != null || status == "incomplete") {
            return InferenceResult(
                outcome = InferenceOutcome.INCOMPLETE_STREAM,
                text = inert.plainText,
                finishReason = status ?: "incomplete",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "incomplete_response",
                errorMessage = response.transportError ?: "Response incomplete",
                possibleCharge = route.requiresCredential,
            )
        }
        if (status != "completed") {
            return InferenceResult(
                outcome = if (inert.plainText.isNotEmpty()) InferenceOutcome.INCOMPLETE_STREAM else InferenceOutcome.ERROR,
                text = inert.plainText,
                finishReason = status,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "unexpected_status_${status ?: "missing"}",
                possibleCharge = route.requiresCredential,
            )
        }
        if (inert.plainText.isBlank()) {
            return errorResult(route, "empty_text", "No usable assistant text")
        }
        return InferenceResult(
            outcome = InferenceOutcome.VERIFIED_COMPLETE,
            text = inert.plainText,
            finishReason = "completed",
            requestedModel = route.model,
            reportedModelId = reportedModel,
            possibleCharge = route.requiresCredential,
        )
    }

    private fun parseOpenAiResponsesSse(
        route: ModelRouteProfile,
        body: String,
        response: RawProviderResponse,
    ): InferenceResult {
        val textBuffer = StringBuilder()
        var reportedModel: String? = null
        var completedSeen = false
        var failedMsg: String? = null
        var refusalSeen = false
        var toolOnlySeen = false
        var currentEventType: String? = null

        for (rawLine in body.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) {
                currentEventType = null
                continue
            }
            if (line.startsWith("event:")) {
                currentEventType = line.removePrefix("event:").trim()
                continue
            }
            if (!line.startsWith("data:")) continue
            val dataStr = line.removePrefix("data:").trim()
            if (dataStr == "[DONE]") continue
            val evObj = parseJsonObjectOrNull(dataStr) ?: continue
            val evType = evObj.stringOrNull("type") ?: currentEventType

            when (evType) {
                "response.created", "response.in_progress" -> {
                    val respObj = evObj["response"] as? JsonObject
                    if (reportedModel == null) {
                        reportedModel = respObj?.stringOrNull("model") ?: evObj.stringOrNull("model")
                    }
                }
                "response.output_text.delta" -> {
                    evObj.stringOrNull("delta")?.let { textBuffer.append(it) }
                }
                "response.output_item.done", "response.output_item.added" -> {
                    val item = evObj["item"] as? JsonObject
                    val itemType = item?.stringOrNull("type")
                    if (itemType == "function_call" || itemType == "tool_call") {
                        toolOnlySeen = true
                    }
                }
                "response.refusal.delta", "response.refusal.done" -> {
                    refusalSeen = true
                }
                "response.failed", "error" -> {
                    failedMsg = extractErrorTextFromObj(evObj["error"]) ?: "stream_failed"
                }
                "response.incomplete" -> {
                    val respObj = evObj["response"] as? JsonObject
                    if (reportedModel == null) reportedModel = respObj?.stringOrNull("model")
                    val partial = renderInertChatText(textBuffer.toString())
                    return InferenceResult(
                        outcome = InferenceOutcome.INCOMPLETE_STREAM,
                        text = partial.plainText,
                        finishReason = "incomplete",
                        requestedModel = route.model,
                        reportedModelId = reportedModel,
                        errorCode = "incomplete_stream",
                        possibleCharge = route.requiresCredential,
                    )
                }
                "response.completed" -> {
                    val respObj = evObj["response"] as? JsonObject
                    reportedModel = respObj?.stringOrNull("model") ?: reportedModel ?: evObj.stringOrNull("model")
                    val status = respObj?.stringOrNull("status") ?: "completed"
                    if (status == "completed") {
                        completedSeen = true
                        if (textBuffer.isEmpty() && respObj != null) {
                            val outputArr = respObj["output"] as? JsonArray
                            outputArr?.forEach { el ->
                                val item = el as? JsonObject ?: return@forEach
                                val itemType = item.stringOrNull("type")
                                if (itemType == "function_call" || itemType == "tool_call") {
                                    toolOnlySeen = true
                                }
                                (item["content"] as? JsonArray)?.forEach { cel ->
                                    val c = cel as? JsonObject ?: return@forEach
                                    if (c.stringOrNull("type") == "output_text") {
                                        c.stringOrNull("text")?.let { textBuffer.append(it) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val inert = renderInertChatText(textBuffer.toString())
        if (failedMsg != null) {
            return InferenceResult(
                outcome = InferenceOutcome.ERROR,
                text = inert.plainText,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "stream_error",
                errorMessage = failedMsg,
                possibleCharge = route.requiresCredential,
            )
        }
        if (refusalSeen) {
            return InferenceResult(
                outcome = InferenceOutcome.REFUSED,
                text = inert.plainText,
                finishReason = "refusal",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "refusal",
                possibleCharge = route.requiresCredential,
            )
        }
        if (toolOnlySeen && inert.plainText.isBlank()) {
            return InferenceResult(
                outcome = InferenceOutcome.TOOL_CALL_ONLY,
                text = "",
                finishReason = "tool_call",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "tool_call_only",
                possibleCharge = route.requiresCredential,
            )
        }
        if (!completedSeen || response.streamTruncated || response.transportError != null) {
            return InferenceResult(
                outcome = InferenceOutcome.INCOMPLETE_STREAM,
                text = inert.plainText,
                finishReason = null,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "stream_disconnected_before_completed",
                errorMessage = response.transportError ?: "Stream ended before response.completed",
                possibleCharge = route.requiresCredential,
            )
        }
        if (inert.plainText.isBlank()) {
            return errorResult(route, "empty_text", "No usable assistant text")
        }
        return InferenceResult(
            outcome = InferenceOutcome.VERIFIED_COMPLETE,
            text = inert.plainText,
            finishReason = "response.completed",
            requestedModel = route.model,
            reportedModelId = reportedModel,
            possibleCharge = route.requiresCredential,
        )
    }

    private fun parseAnthropicMessages(
        route: ModelRouteProfile,
        response: RawProviderResponse,
    ): InferenceResult {
        val body = response.body.trim()
        if (isSsePayload(body)) {
            return parseAnthropicSse(route, body, response)
        }
        if (body.isEmpty()) {
            return errorResult(route, "empty_response", response.transportError ?: "Empty response")
        }
        val obj = parseJsonObjectOrNull(body)
            ?: return errorResult(route, "invalid_json", "Invalid JSON from Anthropic Messages")

        if (obj.stringOrNull("type") == "error" || (obj["error"] != null && obj["error"] !is JsonNull)) {
            val msg = extractErrorTextFromObj(obj["error"])
            return errorResult(route, "provider_error", msg ?: "Anthropic error response")
        }

        val reportedModel = obj.stringOrNull("model")
        val stopReason = obj.stringOrNull("stop_reason")
        val contentArr = obj["content"] as? JsonArray ?: JsonArray(emptyList())

        val textParts = mutableListOf<String>()
        var hasToolUse = false
        for (el in contentArr) {
            val block = el as? JsonObject ?: continue
            when (block.stringOrNull("type")) {
                "text" -> block.stringOrNull("text")?.let { if (it.isNotEmpty()) textParts.add(it) }
                "tool_use", "server_tool_use" -> hasToolUse = true
            }
        }
        val inert = renderInertChatText(textParts.joinToString(""))

        if (stopReason == "tool_use" || (hasToolUse && inert.plainText.isBlank())) {
            return InferenceResult(
                outcome = InferenceOutcome.TOOL_CALL_ONLY,
                text = "",
                finishReason = stopReason ?: "tool_use",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "tool_call_only",
                possibleCharge = route.requiresCredential,
            )
        }
        if (stopReason == "refusal") {
            return InferenceResult(
                outcome = InferenceOutcome.REFUSED,
                text = inert.plainText,
                finishReason = "refusal",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "refusal",
                possibleCharge = route.requiresCredential,
            )
        }
        if (stopReason == "max_tokens" || response.streamTruncated || response.transportError != null) {
            return InferenceResult(
                outcome = InferenceOutcome.INCOMPLETE_STREAM,
                text = inert.plainText,
                finishReason = stopReason,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = if (stopReason == "max_tokens") "max_tokens" else "incomplete_stream",
                errorMessage = response.transportError ?: "Anthropic reply did not end with end_turn",
                possibleCharge = route.requiresCredential,
            )
        }
        if (stopReason != "end_turn") {
            return InferenceResult(
                outcome = if (inert.plainText.isNotEmpty()) InferenceOutcome.INCOMPLETE_STREAM else InferenceOutcome.ERROR,
                text = inert.plainText,
                finishReason = stopReason,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "unexpected_stop_reason_${stopReason ?: "missing"}",
                possibleCharge = route.requiresCredential,
            )
        }
        if (inert.plainText.isBlank()) {
            return errorResult(route, "empty_text", "No usable assistant text")
        }
        return InferenceResult(
            outcome = InferenceOutcome.VERIFIED_COMPLETE,
            text = inert.plainText,
            finishReason = "end_turn",
            requestedModel = route.model,
            reportedModelId = reportedModel,
            possibleCharge = route.requiresCredential,
        )
    }

    private fun parseAnthropicSse(
        route: ModelRouteProfile,
        body: String,
        response: RawProviderResponse,
    ): InferenceResult {
        val textBuffer = StringBuilder()
        var reportedModel: String? = null
        var stopReason: String? = null
        var messageStopSeen = false
        var toolUseSeen = false
        var errorMsg: String? = null

        for (rawLine in body.lineSequence()) {
            val line = rawLine.trim()
            if (!line.startsWith("data:")) continue
            val dataStr = line.removePrefix("data:").trim()
            val ev = parseJsonObjectOrNull(dataStr) ?: continue
            when (ev.stringOrNull("type")) {
                "message_start" -> {
                    val msgObj = ev["message"] as? JsonObject
                    if (reportedModel == null) reportedModel = msgObj?.stringOrNull("model")
                }
                "content_block_start" -> {
                    val block = ev["content_block"] as? JsonObject
                    if (block?.stringOrNull("type") == "tool_use") toolUseSeen = true
                }
                "content_block_delta" -> {
                    val delta = ev["delta"] as? JsonObject
                    if (delta?.stringOrNull("type") == "text_delta") {
                        delta.stringOrNull("text")?.let { textBuffer.append(it) }
                    }
                }
                "message_delta" -> {
                    val delta = ev["delta"] as? JsonObject
                    delta?.stringOrNull("stop_reason")?.let { stopReason = it }
                }
                "message_stop" -> messageStopSeen = true
                "error" -> errorMsg = extractErrorTextFromObj(ev["error"]) ?: "anthropic_stream_error"
            }
        }

        val inert = renderInertChatText(textBuffer.toString())
        if (errorMsg != null) {
            return errorResult(route, "stream_error", errorMsg)
        }
        if (stopReason == "tool_use" || (toolUseSeen && inert.plainText.isBlank())) {
            return InferenceResult(
                outcome = InferenceOutcome.TOOL_CALL_ONLY,
                text = "",
                finishReason = stopReason ?: "tool_use",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "tool_call_only",
                possibleCharge = route.requiresCredential,
            )
        }
        if (stopReason == "refusal") {
            return InferenceResult(
                outcome = InferenceOutcome.REFUSED,
                text = inert.plainText,
                finishReason = "refusal",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "refusal",
                possibleCharge = route.requiresCredential,
            )
        }
        if (!messageStopSeen || stopReason != "end_turn" || response.streamTruncated || response.transportError != null) {
            return InferenceResult(
                outcome = InferenceOutcome.INCOMPLETE_STREAM,
                text = inert.plainText,
                finishReason = stopReason,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = stopReason ?: "incomplete_stream",
                possibleCharge = route.requiresCredential,
            )
        }
        if (inert.plainText.isBlank()) {
            return errorResult(route, "empty_text", "No usable assistant text")
        }
        return InferenceResult(
            outcome = InferenceOutcome.VERIFIED_COMPLETE,
            text = inert.plainText,
            finishReason = "end_turn",
            requestedModel = route.model,
            reportedModelId = reportedModel,
            possibleCharge = route.requiresCredential,
        )
    }

    private fun parseGeminiGenerateContent(
        route: ModelRouteProfile,
        response: RawProviderResponse,
    ): InferenceResult {
        val body = response.body.trim()
        if (body.isEmpty()) {
            return errorResult(route, "empty_response", response.transportError ?: "Empty response")
        }
        val obj = parseJsonObjectOrNull(body)
            ?: return errorResult(route, "invalid_json", "Invalid JSON from Gemini")

        if (obj["error"] != null && obj["error"] !is JsonNull) {
            val msg = extractErrorTextFromObj(obj["error"])
            return errorResult(route, "provider_error", msg ?: "Gemini error response")
        }

        val reportedModel = obj.stringOrNull("modelVersion")
        val promptFeedback = obj["promptFeedback"] as? JsonObject
        val blockReason = promptFeedback?.stringOrNull("blockReason")
        if (blockReason != null) {
            return InferenceResult(
                outcome = InferenceOutcome.REFUSED,
                text = "",
                finishReason = blockReason,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "prompt_blocked:$blockReason",
                possibleCharge = route.requiresCredential,
            )
        }

        val candidates = obj["candidates"] as? JsonArray
        if (candidates == null || candidates.isEmpty()) {
            return InferenceResult(
                outcome = InferenceOutcome.REFUSED,
                text = "",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "no_candidates",
                errorMessage = "Gemini returned no candidates",
                possibleCharge = route.requiresCredential,
            )
        }

        val first = candidates.first() as? JsonObject
            ?: return errorResult(route, "malformed_candidate", "Invalid candidate structure")
        val finishReason = first.stringOrNull("finishReason")
        val content = first["content"] as? JsonObject
        val parts = content?.get("parts") as? JsonArray ?: JsonArray(emptyList())

        val textParts = mutableListOf<String>()
        var hasFunctionCall = false
        for (pEl in parts) {
            val p = pEl as? JsonObject ?: continue
            if (p["functionCall"] != null) {
                hasFunctionCall = true
            }
            p.stringOrNull("text")?.let { if (it.isNotEmpty()) textParts.add(it) }
        }
        val inert = renderInertChatText(textParts.joinToString(""))

        if (hasFunctionCall && inert.plainText.isBlank()) {
            return InferenceResult(
                outcome = InferenceOutcome.TOOL_CALL_ONLY,
                text = "",
                finishReason = finishReason ?: "function_call",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "tool_call_only",
                possibleCharge = route.requiresCredential,
            )
        }

        if (finishReason in setOf("SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "LANGUAGE")) {
            return InferenceResult(
                outcome = InferenceOutcome.REFUSED,
                text = "",
                finishReason = finishReason,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "candidate_blocked:$finishReason",
                possibleCharge = route.requiresCredential,
            )
        }
        if (finishReason == "MAX_TOKENS" || finishReason == null || response.streamTruncated || response.transportError != null) {
            return InferenceResult(
                outcome = InferenceOutcome.INCOMPLETE_STREAM,
                text = inert.plainText,
                finishReason = finishReason,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = finishReason ?: "incomplete_stream",
                possibleCharge = route.requiresCredential,
            )
        }
        if (finishReason != "STOP") {
            return InferenceResult(
                outcome = InferenceOutcome.REFUSED,
                text = inert.plainText,
                finishReason = finishReason,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "unexpected_finish_reason:$finishReason",
                possibleCharge = route.requiresCredential,
            )
        }
        if (inert.plainText.isBlank()) {
            return errorResult(route, "empty_text", "No usable candidate text")
        }
        return InferenceResult(
            outcome = InferenceOutcome.VERIFIED_COMPLETE,
            text = inert.plainText,
            finishReason = "STOP",
            requestedModel = route.model,
            reportedModelId = reportedModel,
            possibleCharge = route.requiresCredential,
        )
    }

    private fun parseOllamaChat(
        route: ModelRouteProfile,
        response: RawProviderResponse,
    ): InferenceResult {
        val body = response.body.trim()
        if (body.isEmpty()) {
            return errorResult(route, "empty_response", response.transportError ?: "Empty Ollama response")
        }

        val lines = body.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val textBuffer = StringBuilder()
        var reportedModel: String? = null
        var done = false
        var doneReason: String? = null
        var hasToolCalls = false

        for (line in lines) {
            val obj = parseJsonObjectOrNull(line)
                ?: return errorResult(route, "invalid_json", "Invalid JSON line from Ollama")
            if (obj["error"] != null && obj["error"] !is JsonNull) {
                val msg = extractErrorTextFromObj(obj["error"])
                return errorResult(route, "ollama_error", msg ?: "Ollama runtime error")
            }
            obj.stringOrNull("model")?.let { reportedModel = it }
            val msgObj = obj["message"] as? JsonObject
            msgObj?.stringOrNull("content")?.let { textBuffer.append(it) }
            val toolCalls = msgObj?.get("tool_calls") as? JsonArray
            if (toolCalls != null && toolCalls.isNotEmpty()) {
                hasToolCalls = true
            }
            val lineDone = (obj["done"] as? JsonPrimitive)?.booleanOrNull ?: false
            if (lineDone) {
                done = true
                doneReason = obj.stringOrNull("done_reason")
            }
        }

        val inert = renderInertChatText(textBuffer.toString())
        if (hasToolCalls && inert.plainText.isBlank()) {
            return InferenceResult(
                outcome = InferenceOutcome.TOOL_CALL_ONLY,
                text = "",
                finishReason = doneReason ?: "tool_calls",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "tool_call_only",
                possibleCharge = false,
            )
        }
        if (!done || doneReason != "stop" || response.streamTruncated || response.transportError != null) {
            return InferenceResult(
                outcome = InferenceOutcome.INCOMPLETE_STREAM,
                text = inert.plainText,
                finishReason = doneReason,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = if (!done) "incomplete_stream" else "unexpected_done_reason_${doneReason ?: "missing"}",
                possibleCharge = false,
            )
        }
        if (inert.plainText.isBlank()) {
            return errorResult(route, "empty_text", "No usable local model output")
        }
        return InferenceResult(
            outcome = InferenceOutcome.VERIFIED_COMPLETE,
            text = inert.plainText,
            finishReason = "stop",
            requestedModel = route.model,
            reportedModelId = reportedModel,
            possibleCharge = false,
        )
    }

    private fun parseCustomChatCompletions(
        route: ModelRouteProfile,
        response: RawProviderResponse,
    ): InferenceResult {
        val body = response.body.trim()
        if (isSsePayload(body)) {
            return parseCustomChatCompletionsSse(route, body, response)
        }
        if (body.isEmpty()) {
            return errorResult(route, "empty_response", response.transportError ?: "Empty response")
        }
        val obj = parseJsonObjectOrNull(body)
            ?: return errorResult(route, "invalid_json", "Invalid JSON from compatible endpoint")

        if (obj["error"] != null && obj["error"] !is JsonNull) {
            val msg = extractErrorTextFromObj(obj["error"])
            return errorResult(route, "provider_error", msg ?: "Endpoint returned error body")
        }

        val reportedModel = obj.stringOrNull("model")
        val choices = obj["choices"] as? JsonArray
        if (choices == null || choices.isEmpty()) {
            return errorResult(route, "missing_choices", "No completion choices returned")
        }

        val first = choices.first() as? JsonObject
            ?: return errorResult(route, "malformed_choice", "Invalid choice object")
        val finishReason = first.stringOrNull("finish_reason")
        val messageObj = first["message"] as? JsonObject
            ?: return errorResult(route, "missing_message", "Missing assistant message")
        val content = messageObj.stringOrNull("content").orEmpty()
        val toolCalls = messageObj["tool_calls"] as? JsonArray
        val hasToolCalls = (toolCalls != null && toolCalls.isNotEmpty()) || messageObj["function_call"] != null
        val inert = renderInertChatText(content)

        if (finishReason == "tool_calls" || finishReason == "function_call" || (hasToolCalls && inert.plainText.isBlank())) {
            return InferenceResult(
                outcome = InferenceOutcome.TOOL_CALL_ONLY,
                text = "",
                finishReason = finishReason ?: "tool_calls",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "tool_call_only",
                possibleCharge = route.requiresCredential,
            )
        }
        if (finishReason == "content_filter") {
            return InferenceResult(
                outcome = InferenceOutcome.REFUSED,
                text = inert.plainText,
                finishReason = "content_filter",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "content_filter",
                possibleCharge = route.requiresCredential,
            )
        }
        if (finishReason == "length" || finishReason == null || response.streamTruncated || response.transportError != null) {
            return InferenceResult(
                outcome = InferenceOutcome.INCOMPLETE_STREAM,
                text = inert.plainText,
                finishReason = finishReason,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = finishReason ?: "incomplete_stream",
                possibleCharge = route.requiresCredential,
            )
        }
        if (finishReason != "stop") {
            return InferenceResult(
                outcome = InferenceOutcome.REFUSED,
                text = inert.plainText,
                finishReason = finishReason,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "unexpected_finish_reason:$finishReason",
                possibleCharge = route.requiresCredential,
            )
        }
        if (inert.plainText.isBlank()) {
            return errorResult(route, "empty_text", "No usable assistant text")
        }
        return InferenceResult(
            outcome = InferenceOutcome.VERIFIED_COMPLETE,
            text = inert.plainText,
            finishReason = "stop",
            requestedModel = route.model,
            reportedModelId = reportedModel,
            possibleCharge = route.requiresCredential,
        )
    }

    private fun parseCustomChatCompletionsSse(
        route: ModelRouteProfile,
        body: String,
        response: RawProviderResponse,
    ): InferenceResult {
        val textBuffer = StringBuilder()
        var reportedModel: String? = null
        var finishReason: String? = null
        var doneSeen = false
        var toolCallsSeen = false

        for (rawLine in body.lineSequence()) {
            val line = rawLine.trim()
            if (!line.startsWith("data:")) continue
            val dataStr = line.removePrefix("data:").trim()
            if (dataStr == "[DONE]") {
                doneSeen = true
                continue
            }
            val obj = parseJsonObjectOrNull(dataStr) ?: continue
            if (obj["error"] != null && obj["error"] !is JsonNull) {
                return errorResult(route, "provider_error", extractErrorTextFromObj(obj["error"]) ?: "stream_error")
            }
            obj.stringOrNull("model")?.let { reportedModel = it }
            val choices = obj["choices"] as? JsonArray ?: continue
            val first = choices.firstOrNull() as? JsonObject ?: continue
            first.stringOrNull("finish_reason")?.let { finishReason = it }
            val delta = first["delta"] as? JsonObject ?: continue
            delta.stringOrNull("content")?.let { textBuffer.append(it) }
            val tc = delta["tool_calls"] as? JsonArray
            if (tc != null && tc.isNotEmpty()) toolCallsSeen = true
        }

        val inert = renderInertChatText(textBuffer.toString())
        if (finishReason == "tool_calls" || finishReason == "function_call" || (toolCallsSeen && inert.plainText.isBlank())) {
            return InferenceResult(
                outcome = InferenceOutcome.TOOL_CALL_ONLY,
                text = "",
                finishReason = finishReason ?: "tool_calls",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "tool_call_only",
                possibleCharge = route.requiresCredential,
            )
        }
        if (finishReason == "content_filter") {
            return InferenceResult(
                outcome = InferenceOutcome.REFUSED,
                text = inert.plainText,
                finishReason = "content_filter",
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = "content_filter",
                possibleCharge = route.requiresCredential,
            )
        }
        if (!doneSeen || finishReason != "stop" || response.streamTruncated || response.transportError != null) {
            return InferenceResult(
                outcome = InferenceOutcome.INCOMPLETE_STREAM,
                text = inert.plainText,
                finishReason = finishReason,
                requestedModel = route.model,
                reportedModelId = reportedModel,
                errorCode = finishReason ?: "incomplete_stream",
                possibleCharge = route.requiresCredential,
            )
        }
        if (inert.plainText.isBlank()) {
            return errorResult(route, "empty_text", "No usable assistant text")
        }
        return InferenceResult(
            outcome = InferenceOutcome.VERIFIED_COMPLETE,
            text = inert.plainText,
            finishReason = "stop",
            requestedModel = route.model,
            reportedModelId = reportedModel,
            possibleCharge = route.requiresCredential,
        )
    }

    private fun isSsePayload(body: String): Boolean =
        body.startsWith("event:") || body.startsWith("data:")

    private fun parseJsonObjectOrNull(raw: String): JsonObject? {
        return try {
            json.parseToJsonElement(raw) as? JsonObject
        } catch (_: Exception) {
            null
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        val prim = el as? JsonPrimitive ?: return null
        return if (prim.isString) prim.contentOrNull else prim.contentOrNull
    }

    private fun extractErrorTextFromObj(element: JsonElement?): String? {
        return when (element) {
            null, is JsonNull -> null
            is JsonPrimitive -> element.contentOrNull?.take(160)
            is JsonObject -> element.stringOrNull("message") ?: element.stringOrNull("type") ?: element.stringOrNull("code")
            is JsonArray -> element.firstOrNull()?.let { extractErrorTextFromObj(it) }
        }
    }

    private fun extractSafeErrorMessage(body: String): String? {
        val obj = parseJsonObjectOrNull(body.trim()) ?: return null
        return extractErrorTextFromObj(obj["error"]) ?: obj.stringOrNull("message")
    }

    private fun errorResult(route: ModelRouteProfile, code: String, msg: String): InferenceResult =
        InferenceResult(
            outcome = InferenceOutcome.ERROR,
            text = "",
            requestedModel = route.model,
            errorCode = code,
            errorMessage = msg,
            possibleCharge = route.requiresCredential,
        )
}

fun interface ProviderHttpTransport {
    fun send(request: BuiltProviderRequest): RawProviderResponse
}

sealed class TestExecutionOutcome {
    data class Executed(
        val preview: InferencePreview,
        val result: InferenceResult,
        val updatedRoute: ModelRouteProfile,
    ) : TestExecutionOutcome()

    data class Blocked(
        val reason: String,
        val preservedRoute: ModelRouteProfile,
    ) : TestExecutionOutcome()
}

/**
 * Enforces pre-test preview transparency (FR-026), cancel with zero calls, and origin-bound
 * single-use approval before dispatching any live model request (SEC-003, SEC-011).
 */
class ProviderTestCoordinator(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private data class BoundPreview(
        val preview: InferencePreview,
        val routeId: String,
        val baseUrl: String,
        val preset: ProviderPreset,
        val origin: NormalizedOrigin,
        val model: String,
        val credentialRefName: String?,
        var consumed: Boolean = false,
        var cancelled: Boolean = false,
    )

    private val previews = linkedMapOf<String, BoundPreview>()
    private var seq: Long = 0L

    @Synchronized
    fun prepareTestPreview(
        route: ModelRouteProfile,
        executionHost: String,
        credentialOwner: String,
        promptSummary: String = "Reply with READY. (No project files, tools, or chat history attached)",
        ttlMs: Long = 60_000L,
    ): Result<InferencePreview> {
        val originCheck = OriginValidator.validate(route.baseUrl, route.preset)
        if (originCheck is OriginCheckResult.Rejected) {
            return Result.failure(IllegalArgumentException("${originCheck.reason.name}:${originCheck.detail}"))
        }
        val valid = originCheck as OriginCheckResult.Valid
        if (route.requiresCredential && route.credentialRefName.isNullOrBlank()) {
            return Result.failure(IllegalStateException("missing_credential_ref"))
        }

        val now = clockMs()
        val id = "prov-preview-${++seq}"
        val preview = InferencePreview(
            previewId = id,
            executionHost = executionHost,
            processingDestination = valid.origin.originString,
            model = route.model,
            credentialOwner = credentialOwner,
            possibleCharge = route.requiresCredential || route.preset != ProviderPreset.OLLAMA,
            promptSummary = promptSummary,
            createdAtMs = now,
            expiresAtMs = now + ttlMs.coerceAtLeast(1L),
        )
        previews[id] = BoundPreview(
            preview = preview,
            routeId = route.id,
            baseUrl = route.baseUrl,
            preset = route.preset,
            origin = valid.origin,
            model = route.model,
            credentialRefName = route.credentialRefName,
        )
        return Result.success(preview)
    }

    @Synchronized
    fun cancelTestPreview(previewId: String): Boolean {
        val entry = previews.remove(previewId) ?: return false
        entry.cancelled = true
        return true
    }

    fun executeApprovedTest(
        previewId: String,
        currentRoute: ModelRouteProfile,
        messages: List<ChatPromptMessage> = listOf(ChatPromptMessage(ChatRole.USER, "Reply with READY.")),
        transport: ProviderHttpTransport,
    ): TestExecutionOutcome {
        // Claim once before I/O. Never hold the preview monitor while waiting on SSH.
        val entry = synchronized(this) { previews.remove(previewId) }
            ?: return TestExecutionOutcome.Blocked("preview_not_found", currentRoute)
        if (entry.cancelled) {
            return TestExecutionOutcome.Blocked("preview_cancelled", currentRoute)
        }
        if (entry.consumed) {
            return TestExecutionOutcome.Blocked("preview_already_consumed", currentRoute)
        }
        val now = clockMs()
        if (now >= entry.preview.expiresAtMs) {
            entry.consumed = true
            return TestExecutionOutcome.Blocked("preview_expired", currentRoute)
        }

        val originCheck = OriginValidator.validate(currentRoute.baseUrl, currentRoute.preset)
        if (originCheck is OriginCheckResult.Rejected) {
            entry.consumed = true
            return TestExecutionOutcome.Blocked("invalid_destination:${originCheck.reason.name}", currentRoute)
        }
        val valid = originCheck as OriginCheckResult.Valid
        if (currentRoute.id != entry.routeId ||
            currentRoute.baseUrl != entry.baseUrl ||
            currentRoute.preset != entry.preset ||
            valid.origin != entry.origin ||
            currentRoute.model != entry.model ||
            currentRoute.credentialRefName != entry.credentialRefName
        ) {
            entry.consumed = true
            return TestExecutionOutcome.Blocked("binding_mismatch_origin_or_route_changed", currentRoute)
        }

        val built = when (
            val builtRes = ProviderRequestBuilder.build(
                route = currentRoute,
                approvedOrigin = entry.origin,
                messages = messages,
                stream = false,
            )
        ) {
            is RequestBuildResult.Ready -> builtRes.request
            is RequestBuildResult.Rejected -> {
                entry.consumed = true
                return TestExecutionOutcome.Blocked("request_rejected:${builtRes.reason.name}", currentRoute)
            }
        }

        // Consume single-use consent before network dispatch so replays cannot execute twice.
        entry.consumed = true

        val rawResponse = try {
            transport.send(built)
        } catch (ex: Exception) {
            return TestExecutionOutcome.Executed(
                preview = entry.preview,
                result = InferenceResult(
                    outcome = InferenceOutcome.ERROR,
                    text = "",
                    requestedModel = currentRoute.model,
                    errorCode = "transport_exception",
                    errorMessage = ex.message ?: "transport_error",
                    possibleCharge = currentRoute.requiresCredential,
                ),
                updatedRoute = currentRoute,
            )
        }

        val parsed = ProviderResponseParser.parse(currentRoute, entry.origin, rawResponse)
        val updatedRoute = if (parsed.verified) {
            currentRoute.copy(
                verifiedAtMs = clockMs(),
                lastVerifiedModelId = parsed.reportedModelId,
            )
        } else {
            // Failed or incomplete tests preserve any previously verified route state untouched.
            currentRoute
        }
        return TestExecutionOutcome.Executed(entry.preview, parsed, updatedRoute)
    }
}
