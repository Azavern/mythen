package com.mythen.core.ssh

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class CodexStdioTest {
    @Test
    fun segmentedUtf8AndDistinctFramesSurviveWhileDamagedFramesTerminateTheChannel() {
        val sent = ByteArrayOutputStream()
        val frame = """{"text":"🔐"}"""
        CodexStdio(sent, { true }, {}).use { channel ->
            channel.writeLine(frame)
            assertArrayEquals("$frame\n".encodeToByteArray(), sent.toByteArray())
            for (byte in "$frame\r\n{}\n".encodeToByteArray()) channel.stdout.write(byte.toInt())
            assertEquals(frame, channel.readLine())
            assertEquals("{}", channel.readLine())
            channel.stdout.close()
            assertNull(channel.readLine())
        }

        for (bad in listOf(
            "{}".encodeToByteArray(), // EOF before newline
            "{\r}\n".encodeToByteArray(),
            byteArrayOf(0xC3.toByte(), 0x28, 10), // invalid UTF-8
            ByteArray(1_048_577) { 65 },
        )) {
            val channel = CodexStdio(sent, { true }, {})
            channel.stdout.write(bad)
            channel.stdout.close()
            assertThrows(IOException::class.java) { channel.readLine() }
            assertFalse(channel.active)
        }
    }

    @Test
    fun cancellationReleasesTheReaderAndDoesNotReplayOrAllowFrameInjection() {
        val sent = ByteArrayOutputStream()
        var closed = 0
        val channel = CodexStdio(sent, { true }, { closed++ })
        val reader = FutureTask { channel.readLine() }
        Thread(reader).apply { isDaemon = true }.start()
        assertThrows(IOException::class.java) { channel.writeLine("{}\n{}") }
        assertNull(reader.get(2, TimeUnit.SECONDS))
        assertThrows(IOException::class.java) { channel.writeLine("{}") }
        assertEquals(1, closed)
        assertEquals(0, sent.size())
    }
}
