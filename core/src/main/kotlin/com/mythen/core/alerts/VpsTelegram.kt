package com.mythen.core.alerts

import com.mythen.core.ssh.SshConnection
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The bot credential and raw Bot API responses stay on the selected VPS. */
class VpsTelegram(private val connection: SshConnection, private val profile: String) {
    data class Binding(val recipient: Long, val revision: Long, val stamp: String, val enabled: Boolean)

    fun check(): Binding? = binding(call("check"))

    fun verify(config: Binding, challenge: PairingChallenge): Boolean {
        if (config.enabled || config.recipient != challenge.recipientId || profile != challenge.profileId) return false
        return call("verify", config) {
            put("code", challenge.code)
            put("created", challenge.createdAtMs)
            put("expires", challenge.expiresAtMs)
        } == "verified"
    }

    fun test(config: Binding, locale: AlertLocale): TransportResult =
        when (call("test", config) { put("locale", locale.name.lowercase()) }) {
            "accepted" -> TransportResult.ACCEPTED
            "rate_limited" -> TransportResult.RATE_LIMITED
            "failed" -> TransportResult.FAILED
            else -> TransportResult.TIMEOUT_UNCERTAIN
        }

    fun enable(config: Binding, events: Set<AlertEventType>, locale: AlertLocale): Binding? =
        binding(call("enable", config) {
            put("events", events.joinToString(",") { it.wireName })
            put("locale", locale.name.lowercase())
        })?.takeIf { it.enabled && it.recipient == config.recipient && it.revision == config.revision + 1 }

    fun disable(config: Binding): Boolean = call("disable", config) == "disabled"

    fun notify(config: Binding, event: ActivityEvent): TransportResult {
        val type = event.toAlertEventType() ?: return TransportResult.FAILED
        if (event.profileId != profile || !config.enabled) return TransportResult.FAILED
        return when (call("event", config) {
            put("event_type", type.wireName)
            put("event_id", event.eventId)
            put("run_id", event.runId)
            put("observed_ms", event.observedAtMs)
        }) {
            "accepted" -> TransportResult.ACCEPTED
            "rate_limited" -> TransportResult.RATE_LIMITED
            "failed" -> TransportResult.FAILED
            else -> TransportResult.TIMEOUT_UNCERTAIN
        }
    }

    private fun binding(reply: String): Binding? {
        val fields = reply.split(" ")
        if (fields.size != 4 || fields[0] !in setOf("on", "off")) return null
        val id = fields[1].toLongOrNull()?.takeIf { it > 0 } ?: return null
        val revision = fields[2].toLongOrNull()?.takeIf { it in 0..Int.MAX_VALUE.toLong() } ?: return null
        if (!fields[3].matches(Regex("[0-9.]{3,100}"))) return null
        return Binding(id, revision, fields[3], fields[0] == "on")
    }

    private fun call(operation: String, config: Binding? = null, args: JsonObjectBuilder.() -> Unit = {}): String {
        val payload = buildJsonObject {
            put("profile_id", profile)
            if (config != null) {
                put("stamp", config.stamp)
                put("recipient_id", config.recipient)
                put("route_revision", config.revision)
            }
            args()
        }.toString().encodeToByteArray()
        return try {
            val script = TelegramPython.program(operation)
            // Only static Python enters the shell. All values, including pairing codes, travel via stdin.
            require('\'' !in script)
            val result = connection.execCommand("python3 -I -c '$script'", payload, 15_000L, 256)
            if (result.truncated || result.exitCode != 0) "unknown" else result.stdout.decodeToString().trim()
        } catch (_: Exception) {
            "unknown"
        } finally {
            payload.fill(0)
        }
    }
}

/** The exported event receiver never contains the pairing or configuration commands. */
internal object TelegramPython {
    fun program(operation: String, path: String = VpsTelegramScriptGenerator.DEFAULT_CONFIG_PATH): String {
        require(operation in setOf("check", "verify", "test", "enable", "disable", "event"))
        val body = if (operation == "event") EVENT else SETUP
        return "#!/usr/bin/env python3\nOP = \"" + operation + "\"\nPATH = \"" + path + "\"\n" +
            COMMON + "\n" + body + "\n" + MAIN
    }

    private const val COMMON = """
import fcntl, hashlib, json, os, re, stat, sys, tempfile, time
import urllib.error, urllib.request

class NoRedirectHandler(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        raise ValueError()

def check(ok):
    if not ok:
        raise ValueError()

def read_private(path):
    fd = os.open(path, os.O_RDONLY | os.O_NONBLOCK | os.O_NOFOLLOW)
    with os.fdopen(fd, "rb") as f:
        st = os.fstat(fd)
        check(stat.S_ISREG(st.st_mode) and st.st_uid == os.getuid() and not st.st_mode & 0o077)
        check(st.st_size <= 65536)
        return json.loads(f.read(65537)), str(st.st_ino) + "." + str(st.st_mtime_ns)

def save_private(path, data):
    parent = os.path.dirname(path)
    fd, tmp = tempfile.mkstemp(dir=parent)
    try:
        with os.fdopen(fd, "w") as out:
            json.dump(data, out)
            out.flush()
            os.fsync(out.fileno())
        os.replace(tmp, path)
    finally:
        if os.path.exists(tmp):
            os.unlink(tmp)

def api(cfg, method, payload):
    token = cfg["bot_token"]
    url = "https://api.telegram.org/bot" + token + "/" + method
    req = urllib.request.Request(url, data=json.dumps(payload).encode(), headers={"Content-Type":"application/json"})
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirectHandler())
    with opener.open(req, timeout=8) as response:
        reply = json.loads(response.read(1048577))
        check(reply["ok"] is True)
        return reply["result"]

def send(cfg, text):
    rid = cfg["recipient_id"]
    answer = api(cfg, "sendMessage", {"chat_id":rid,"text":text,"allow_paid_broadcast":False,
                                       "disable_web_page_preview":True,"protect_content":True})
    check(answer["chat"]["type"] == "private" and answer["chat"]["id"] == rid)
    return "accepted"

def current(cfg, stamp, req):
    check(cfg["recipient_id"] == req["recipient_id"])
    check(stamp == req["stamp"])
    check(cfg.get("route_revision", 0) == req["route_revision"])

def checked_binding(cfg, stamp):
    return " ".join(("on" if cfg["enabled"] else "off", str(cfg["recipient_id"]),
                     str(cfg.get("route_revision", 0)), stamp))
"""

    private const val SETUP = """
def handle(cfg, stamp, req, path):
    if OP == "check":
        if cfg["enabled"]:
            check(cfg.get("profile_id") == req["profile_id"])
        return checked_binding(cfg, stamp)
    current(cfg, stamp, req)
    if OP == "disable":
        check(cfg["enabled"] and cfg["profile_id"] == req["profile_id"])
        cfg.update(enabled=False, enabled_events=[], route_revision=cfg["route_revision"] + 1)
        save_private(path, cfg)
        return "disabled"
    check(not cfg["enabled"])
    if OP == "verify":
        now = int(time.time() * 1000)
        check(req["created"] <= now < req["expires"] <= req["created"] + 300000)
        check(re.fullmatch("[a-f0-9]{32}", req["code"]))
        rid = cfg["recipient_id"]
        for u in api(cfg, "getUpdates", {"timeout":0, "limit":100}):
            msg = u.get("message", {})
            chat, sender = msg.get("chat", {}), msg.get("from", {})
            if (chat.get("type") == "private" and chat.get("id") == rid and sender.get("id") == rid
                and sender.get("is_bot") is False and not msg.get("forward_origin")
                and req["created"] // 1000 <= msg.get("date", 0) <= now // 1000
                and msg.get("text") == req["code"]):
                return "verified"
        return "missing"
    check(req["locale"] in ("en", "id"))
    if OP == "test":
        return send(cfg, "Pesan uji Mythen. Konfirmasi penerimaan di Mythen untuk mengaktifkan notifikasi."
                    if req["locale"] == "id" else "Mythen test alert. Confirm receipt inside Mythen to enable alerts.")
    check(OP == "enable")
    events = req["events"].split(",")
    check(events and set(events) <= {"input_requested","task_completed","task_failed"})
    cfg.update(enabled=True, profile_id=req["profile_id"], enabled_events=events,
               paired_recipient=cfg["recipient_id"], paired_bot=cfg["bot_token"].split(":")[0],
               locale=req["locale"], route_revision=cfg.get("route_revision", 0) + 1)
    save_private(path, cfg)
    return checked_binding(*read_private(path))
"""

    private const val EVENT = """
TEMPLATES = {
    "en": {
        "input_requested": "A session needs your input. Open Mythen.",
        "task_completed": "A task finished. Open Mythen for details.",
        "task_failed": "A task needs attention. Open Mythen."
    },
    "id": {
        "input_requested": "Sebuah sesi memerlukan masukan Anda. Buka Mythen.",
        "task_completed": "Sebuah tugas telah selesai. Buka Mythen untuk detail.",
        "task_failed": "Sebuah tugas memerlukan perhatian. Buka Mythen."
    }
}

def handle(cfg, stamp, req, path):
    if "stamp" in req:
        current(cfg, stamp, req)
    check(cfg["enabled"] and cfg["profile_id"] == req["profile_id"])
    check(type(req["route_revision"]) is int and cfg["route_revision"] == req["route_revision"])
    check(cfg["recipient_id"] == cfg["paired_recipient"] and cfg["paired_bot"] == cfg["bot_token"].split(":")[0])
    kind = req["event_type"]
    check(kind in cfg["enabled_events"])
    text = TEMPLATES[cfg["locale"]][kind]
    now = int(time.time()*1000)
    check(type(req["observed_ms"]) is int and 0 <= now - req["observed_ms"] < 300000)
    ids = [req["profile_id"], req["run_id"], req["event_id"]]
    check(all(re.fullmatch("[a-zA-Z0-9_.:-]{1,128}", value) for value in ids))
    digest = hashlib.sha256(json.dumps(ids + [cfg["route_revision"]]).encode()).hexdigest()
    ledger = path + ".events"
    try:
        recent = read_private(ledger)[0]
    except FileNotFoundError:
        recent = {}
    recent = {key:t for key,t in recent.items() if now-t < 300000}
    check(digest not in recent)
    if sum(1 for t in recent.values() if now-t < 60000) >= 5:
        return "rate_limited"
    # Reserve before sending. An ambiguous write cannot trigger a replay.
    recent[digest] = now
    save_private(ledger, recent)
    return send(cfg, text)
"""

    private const val MAIN = """
def main():
    if len(sys.argv) != 1:
        return "cli_args_not_allowed"
    req = json.loads(sys.stdin.buffer.read(4097))
    path = os.path.expanduser(PATH)
    folder = os.open(os.path.dirname(path), os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW)
    try:
        st = os.fstat(folder)
        check(st.st_uid == os.getuid() and not st.st_mode & 0o077)
        fcntl.flock(folder, fcntl.LOCK_EX)
        cfg, stamp = read_private(path)
        check(type(cfg["enabled"]) is bool and type(cfg["recipient_id"]) is int and cfg["recipient_id"] > 0)
        check(re.fullmatch("[0-9]+:[A-Za-z0-9_-]+", cfg["bot_token"]))
        check(type(cfg.get("route_revision", 0)) is int and 0 <= cfg.get("route_revision",0) < 2147483647)
        return handle(cfg, stamp, req, path)
    finally:
        os.close(folder)

def redact(exc):
    return "rate_limited" if isinstance(exc, urllib.error.HTTPError) and exc.code == 429 else "unknown"

if __name__ == "__main__":
    try:
        print(main())
    except Exception as exc:
        print(redact(exc))
"""
}
