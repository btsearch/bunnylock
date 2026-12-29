package dev.ririxi.bunnylock.root

import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.SystemClock
import android.system.Os
import dev.ririxi.bunnylock.modem.R
import java.io.DataOutputStream
import java.io.File
import java.io.IOException

/** The vendor rild-atci socket takes a big-endian length followed by a CR-terminated AT command. */
internal object AtciSocket {
    const val NODE = "/dev/socket/rild-atci"
    const val SECOND_SIM_NODE = "$NODE:2"
    val NODES = listOf(NODE, SECOND_SIM_NODE)

    private const val SLOT_PROPERTY = "persist.vendor.service.atci.sim"
    private const val MULTI_SIM_PROPERTY = "persist.radio.multisim.config"
    private val MULTI_SIM_CONFIGS = setOf("dsds", "dsda", "tsts")
    private const val MAX_REPLY_CHARS = 65536

    fun available(node: String): Boolean = Os.getuid() == 0 && File(NODE).exists() && (node == NODE || hasSecondSlot())

    private fun hasSecondSlot() = Sys.prop(MULTI_SIM_PROPERTY) in MULTI_SIM_CONFIGS

    fun send(
        node: String,
        command: String,
        timeoutMs: Int,
    ): String = withSlot(node) { exchange(node, command, timeoutMs) }

    // The RIL reads the property again for every command, and takes an unset one as slot 0.
    private fun withSlot(
        node: String,
        block: () -> String,
    ): String {
        val slot = if (node == SECOND_SIM_NODE) "1" else "0"
        val previous = Sys.prop(SLOT_PROPERTY)
        if (previous.ifEmpty { "0" } == slot) return block()
        try {
            Sys.setProp(SLOT_PROPERTY, slot)
        } catch (e: Exception) {
            fail(R.string.at_open_failed, node, e.toText())
        }
        try {
            return block()
        } finally {
            runCatching { Sys.setProp(SLOT_PROPERTY, previous) }
        }
    }

    private fun exchange(
        node: String,
        command: String,
        timeoutMs: Int,
    ): String {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        LocalSocket().use { socket ->
            try {
                socket.connect(LocalSocketAddress(NODE, LocalSocketAddress.Namespace.FILESYSTEM))
            } catch (e: IOException) {
                fail(R.string.at_open_failed, node, e.toText())
            }
            val bytes = (command + "\r").toByteArray()
            try {
                DataOutputStream(socket.outputStream).run {
                    writeInt(bytes.size)
                    write(bytes)
                    flush()
                }
            } catch (e: IOException) {
                fail(R.string.at_read_failed, node, e.toText())
            }
            return readReply(socket, node, deadline)
        }
    }

    private fun readReply(
        socket: LocalSocket,
        node: String,
        deadline: Long,
    ): String {
        val reply = StringBuilder()
        val buffer = ByteArray(4096)
        while (reply.length < MAX_REPLY_CHARS && !endsWithFinalResult(reply)) {
            val remainingMs = deadline - SystemClock.elapsedRealtime()
            if (remainingMs <= 0) break
            socket.soTimeout = remainingMs.toInt()
            val count =
                try {
                    socket.inputStream.read(buffer)
                } catch (e: IOException) {
                    if (SystemClock.elapsedRealtime() >= deadline) break
                    fail(R.string.at_read_failed, node, e.toText())
                }
            if (count <= 0) break
            reply.append(String(buffer, 0, count, Charsets.ISO_8859_1))
        }
        return reply.toString()
    }

    private fun endsWithFinalResult(reply: CharSequence): Boolean {
        val lastLineEnd = reply.lastIndexOfAny(charArrayOf('\r', '\n'))
        return lastLineEnd >= 0 && At.hasFinalResult(reply.subSequence(0, lastLineEnd))
    }
}
