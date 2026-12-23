package local.mythen.trial.kotlinapp

import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

// No address, key, credential or shell command can enter from an Intent.
internal enum class Endpoint(val port: Int, val account: String) {
    A1(24681, "alpha"), B1(24682, "bravo")
}

internal class LabLink(val endpoint: Endpoint, pins: InputStream) : Closeable {
    private val session: Session
    private lateinit var channel: ChannelShell
    private lateinit var input: InputStream
    private lateinit var output: OutputStream
    private val closed = AtomicBoolean()

    init {
        val client = JSch()
        client.setKnownHosts(pins)
        session = client.getSession(endpoint.account, "127.0.0.1", endpoint.port)
        session.setConfig("StrictHostKeyChecking", "yes")
        session.setConfig("server_host_key", "ecdsa-sha2-nistp256")
        session.setConfig("PreferredAuthentications", "none")
    }

    fun connect(): String {
        check(!closed.get())
        session.connect(6000)
        if (closed.get()) {
            session.disconnect()
            error("closed")
        }
        channel = session.openChannel("shell") as ChannelShell
        channel.setPtyType("xterm", 80, 24, 0, 0)
        input = channel.inputStream
        output = channel.outputStream
        channel.connect(5000)
        return exchange("whoami").also { check(it == endpoint.account) }
    }

    fun exchange(line: String): String {
        require(line.length in 1..96 && line.all { it in ' '..'~' })
        val deadline = timer.schedule({ close() }, 7, TimeUnit.SECONDS)
        try {
            // Check cancellation on the worker at dispatch, even if it was queued before detach.
            check(channel.isConnected && !closed.get())
            output.write((line + "\n").toByteArray(Charsets.US_ASCII))
            output.flush()
            val response = StringBuilder()
            while (response.length <= 256) {
                val byte = input.read()
                if (byte == 10) {
                    val prefix = endpoint.name + " "
                    check(response.startsWith(prefix))
                    return response.removePrefix(prefix).toString().trimEnd()
                }
                check(byte in 32..126 || byte == 13)
                if (byte != 13) response.append(byte.toChar())
            }
            error("overlong response")
        } finally {
            deadline.cancel(false)
        }
    }

    fun cancel() { closed.set(true) }

    override fun close() {
        cancel()
        session.disconnect()
    }

    private companion object {
        val timer = Executors.newSingleThreadScheduledExecutor()
    }
}
