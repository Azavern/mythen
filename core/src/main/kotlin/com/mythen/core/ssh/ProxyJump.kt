package com.mythen.core.ssh

import com.jcraft.jsch.SocketFactory
import com.mythen.core.agent.LiveAgentTransport
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket

const val DEFAULT_MAX_PROXY_HOPS = 4

/**
 * Resolves the SSH ProxyJump host chain for [targetProfileId] in connection order:
 * `[outermostJump, ..., target]`. Rejects missing profiles, self-loops, multi-hop cycles,
 * and chains exceeding [maxHops] with [SshFailure] ([SshProblem.INVALID_TARGET]).
 */
fun resolveHostChain(
    catalog: ProfileCatalog,
    targetProfileId: String,
    maxHops: Int = DEFAULT_MAX_PROXY_HOPS,
): List<SshProfile> {
    require(maxHops >= 1) { "maxHops must be at least 1" }
    val profilesById = catalog.profiles.associateBy { it.id }
    val visited = HashSet<String>()
    val reversedChain = ArrayList<SshProfile>()

    var currentId: String? = targetProfileId
    while (currentId != null) {
        if (!visited.add(currentId)) {
            throw SshFailure(SshProblem.INVALID_TARGET)
        }
        val profile = profilesById[currentId] ?: throw SshFailure(SshProblem.INVALID_TARGET)
        reversedChain.add(profile)
        if (reversedChain.size > maxHops) {
            throw SshFailure(SshProblem.INVALID_TARGET)
        }
        currentId = profile.jumpProfileId
    }

    return reversedChain.asReversed()
}

/**
 * In-process JSch [SocketFactory] backed directly by an SSH `direct-tcpip` channel on an already
 * verified [jumpConnection]. Opens zero localhost TCP ports on the Android device (SEC-002, SEC-004).
 */
internal class DirectTcpIpSocketFactory(
    private val jumpConnection: SshConnection,
    private val timeoutMs: Long = 10_000L,
) : SocketFactory {
    override fun createSocket(host: String, port: Int): Socket {
        val streams = jumpConnection.openDirectTcpIp(host, port, timeoutMs)
        return TunnelSocket(streams)
    }

    override fun getInputStream(socket: Socket): InputStream = socket.getInputStream()

    override fun getOutputStream(socket: Socket): OutputStream = socket.getOutputStream()
}

/**
 * Virtual [Socket] wrapping an in-process [TunnelStreams] channel. No OS socket or local port is
 * bound; socket option calls invoked by JSch are handled safely in memory.
 */
internal class TunnelSocket(
    private val streams: TunnelStreams,
) : Socket() {
    @Volatile
    private var closed = false

    @Volatile
    private var timeoutMs = 0

    override fun getInputStream(): InputStream = streams.inputStream

    override fun getOutputStream(): OutputStream = streams.outputStream

    override fun setTcpNoDelay(on: Boolean) = Unit

    override fun getTcpNoDelay(): Boolean = true

    override fun setSoTimeout(timeout: Int) {
        timeoutMs = timeout.coerceAtLeast(0)
    }

    override fun getSoTimeout(): Int = timeoutMs

    override fun isConnected(): Boolean = !closed && streams.active

    override fun isClosed(): Boolean = closed || !streams.active

    override fun shutdownInput() {
        runCatching { streams.inputStream.close() }
    }

    override fun shutdownOutput() {
        runCatching { streams.outputStream.close() }
    }

    override fun close() {
        closed = true
        runCatching { streams.close() }
    }
}

/**
 * Wraps a target [SshConnection] reached through one or more verified jump hops. Closing this
 * connection tears down the target and every parent hop in reverse order.
 */
class ChainedSshConnection(
    private val targetConnection: SshConnection,
    private val jumpConnections: List<SshConnection>,
) : SshConnection {
    override val active: Boolean
        get() = targetConnection.active && jumpConnections.all { it.active }

    override fun inspect(): HostReport {
        if (!active) throw SshFailure(SshProblem.UNREACHABLE)
        return targetConnection.inspect()
    }

    override fun openTerminal(cols: Int, rows: Int): TerminalChannel {
        if (!active) throw SshFailure(SshProblem.UNREACHABLE)
        return targetConnection.openTerminal(cols, rows)
    }

    override fun openPtyCommand(command: String, cols: Int, rows: Int): TerminalChannel {
        if (!active) throw SshFailure(SshProblem.UNREACHABLE)
        return targetConnection.openPtyCommand(command, cols, rows)
    }

    override fun openCodexChannel(): LiveAgentTransport {
        if (!active) throw SshFailure(SshProblem.UNREACHABLE)
        return targetConnection.openCodexChannel()
    }

    override fun execCommand(
        command: String,
        stdin: ByteArray?,
        timeoutMs: Long,
        maxOutputBytes: Int,
    ): ExecResult {
        if (!active) throw SshFailure(SshProblem.UNREACHABLE)
        return targetConnection.execCommand(command, stdin, timeoutMs, maxOutputBytes)
    }

    override fun openDirectTcpIp(
        remoteHost: String,
        remotePort: Int,
        timeoutMs: Long,
    ): TunnelStreams {
        if (!active) throw SshFailure(SshProblem.UNREACHABLE)
        return targetConnection.openDirectTcpIp(remoteHost, remotePort, timeoutMs)
    }

    override fun close() {
        runCatching { targetConnection.close() }
        for (index in jumpConnections.lastIndex downTo 0) {
            runCatching { jumpConnections[index].close() }
        }
    }
}

/**
 * Probes the final target's host key through its resolved jump chain. Every intermediate jump host
 * must already have a verified [HostPin] before any credential is requested or sent (SEC-002).
 */
fun probeHostChain(
    catalog: ProfileCatalog,
    targetProfileId: String,
    transport: SshTransport,
    authForHop: (SshProfile) -> SshAuth,
    guard: SshGuard,
    maxHops: Int = DEFAULT_MAX_PROXY_HOPS,
): HostPin {
    guard.check()
    val chain = resolveHostChain(catalog, targetProfileId, maxHops)
    if (chain.size == 1) {
        return transport.probe(chain.single().target, guard)
    }
    val jumpHops = chain.subList(0, chain.lastIndex)
    val target = chain.last()
    if (jumpHops.any { it.pin == null }) {
        throw SshFailure(SshProblem.WRONG_PIN)
    }

    val openedJumps = ArrayList<SshConnection>(jumpHops.size)
    val chainGuard = ChainCancelGuard(guard, openedJumps)
    try {
        for (index in jumpHops.indices) {
            chainGuard.check()
            val hop = jumpHops[index]
            val pin = hop.pin ?: throw SshFailure(SshProblem.WRONG_PIN)
            val auth = authForHop(hop)
            val conn = try {
                if (index == 0) {
                    transport.connect(hop.target, pin, auth, chainGuard)
                } else {
                    val parent = synchronized(openedJumps) { openedJumps.last() }
                    transport.connectThroughJump(parent, hop.target, pin, auth, chainGuard)
                }
            } finally {
                runCatching { auth.close() }
            }
            synchronized(openedJumps) { openedJumps.add(conn) }
        }
        chainGuard.check()
        val lastJump = synchronized(openedJumps) { openedJumps.last() }
        return transport.probeThroughJump(lastJump, target.target, chainGuard)
    } finally {
        val toClose = synchronized(openedJumps) { openedJumps.toList() }
        for (index in toClose.lastIndex downTo 0) {
            runCatching { toClose[index].close() }
        }
    }
}

/**
 * Connects through every verified jump hop in [catalog] to [targetProfileId]. Every hop, including
 * the final target, must carry a verified [HostPin] before any hop authenticates (FR-006, FR-007,
 * FR-008, SEC-002). Any failure closes all previously opened hops cleanly.
 */
fun connectHostChain(
    catalog: ProfileCatalog,
    targetProfileId: String,
    transport: SshTransport,
    authForHop: (SshProfile) -> SshAuth,
    guard: SshGuard,
    maxHops: Int = DEFAULT_MAX_PROXY_HOPS,
): SshConnection {
    guard.check()
    val chain = resolveHostChain(catalog, targetProfileId, maxHops)
    if (chain.any { it.pin == null }) {
        throw SshFailure(SshProblem.WRONG_PIN)
    }
    if (chain.size == 1) {
        val target = chain.single()
        val pin = target.pin ?: throw SshFailure(SshProblem.WRONG_PIN)
        val auth = authForHop(target)
        return try {
            transport.connect(target.target, pin, auth, guard)
        } finally {
            runCatching { auth.close() }
        }
    }

    val opened = ArrayList<SshConnection>(chain.size)
    val chainGuard = ChainCancelGuard(guard, opened)
    try {
        for (index in chain.indices) {
            chainGuard.check()
            val hop = chain[index]
            val pin = hop.pin ?: throw SshFailure(SshProblem.WRONG_PIN)
            val auth = authForHop(hop)
            val conn = try {
                if (index == 0) {
                    transport.connect(hop.target, pin, auth, chainGuard)
                } else {
                    val parent = synchronized(opened) { opened.last() }
                    transport.connectThroughJump(parent, hop.target, pin, auth, chainGuard)
                }
            } finally {
                runCatching { auth.close() }
            }
            synchronized(opened) { opened.add(conn) }
        }
        val targetConn = synchronized(opened) { opened.removeAt(opened.lastIndex) }
        val jumps = synchronized(opened) { opened.toList() }
        return ChainedSshConnection(targetConn, jumps)
    } catch (failure: Exception) {
        val toClose = synchronized(opened) { opened.toList() }
        for (index in toClose.lastIndex downTo 0) {
            runCatching { toClose[index].close() }
        }
        throw failure
    }
}

private class ChainCancelGuard(
    private val delegate: SshGuard,
    private val opened: MutableList<SshConnection>,
) : SshGuard {
    override fun onCancel(disconnect: () -> Unit) {
        delegate.onCancel {
            runCatching { disconnect() }
            val snapshot = synchronized(opened) { opened.toList() }
            for (index in snapshot.lastIndex downTo 0) {
                runCatching { snapshot[index].close() }
            }
        }
    }

    override fun check() {
        delegate.check()
    }
}
