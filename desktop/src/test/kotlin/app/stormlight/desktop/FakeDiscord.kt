package app.stormlight.desktop

import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinBase
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.ptr.IntByReference
import java.io.EOFException
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.ServerSocketChannel
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * A stand-in for the Discord app: listens where [where] says (part of a pipe's name on Windows, a folder elsewhere),
 * takes one program at a time, and keeps what it is told. It can be run by hand too, printing it (see the guide).
 */
class FakeDiscord(private val where: String, private val refuses: Boolean = false, private val heard: (Int, JsonObject) -> Unit = { _, _ -> }) : AutoCloseable {
  private interface Line : AutoCloseable {
    fun read(size: Int): ByteArray

    fun write(bytes: ByteArray)
  }

  val said = CopyOnWriteArrayList<Pair<Int, JsonObject>>()

  /** Every status it was given, in order; null where one was taken off. */
  val statuses
    get() = said.filter { it.first == 1 }.map { it.second.getValue("args").jsonObject["activity"] as? JsonObject }

  @Volatile private var line: Line? = null
  @Volatile private var closed = false
  private val windows = System.getProperty("os.name").startsWith("Windows")
  private val socket = File(where, "discord-ipc-0")
  private val server = if (windows) null else ServerSocketChannel.open(StandardProtocolFamily.UNIX).apply { socket.delete(); bind(UnixDomainSocketAddress.of(socket.path)) }
  private var next: WinNT.HANDLE? = if (windows) pipe() else null
  private val thread = Thread(::serve, "fake discord").apply { isDaemon = true; start() }

  private fun pipe() =
      Kernel32.INSTANCE.CreateNamedPipe(
          "\\\\.\\pipe\\${where}0", WinBase.PIPE_ACCESS_DUPLEX, WinBase.PIPE_TYPE_BYTE or WinBase.PIPE_WAIT, 4, 65536, 65536, 0, null)
          .also { check(it != WinBase.INVALID_HANDLE_VALUE) }

  private fun waitForOne(): Line {
    if (server != null) {
      val channel = server.accept()
      return object : Line {
        override fun read(size: Int): ByteArray {
          val into = ByteBuffer.allocate(size)
          while (into.hasRemaining()) if (channel.read(into) < 0) throw EOFException()
          return into.array()
        }

        override fun write(bytes: ByteArray) {
          channel.write(ByteBuffer.wrap(bytes))
        }

        override fun close() = channel.close()
      }
    }
    val handle = next ?: pipe()
    next = null
    Kernel32.INSTANCE.ConnectNamedPipe(handle, null)
    return object : Line {
      override fun read(size: Int): ByteArray {
        val all = ByteArray(size)
        var at = 0
        while (at < size) {
          // (never left waiting in a read, which would hold up a write or the closing)
          val there = IntByReference()
          if (closed || !Kernel32.INSTANCE.PeekNamedPipe(handle, null, 0, null, there, null)) throw EOFException()
          if (there.value == 0) {
            Thread.sleep(5)
            continue
          }
          val part = ByteArray(minOf(there.value, size - at))
          val done = IntByReference()
          if (!Kernel32.INSTANCE.ReadFile(handle, part, part.size, done, null)) throw EOFException()
          part.copyInto(all, at, 0, done.value)
          at += done.value
        }
        return all
      }

      override fun write(bytes: ByteArray) {
        Kernel32.INSTANCE.WriteFile(handle, bytes, bytes.size, IntByReference(), null)
      }

      override fun close() {
        Kernel32.INSTANCE.CloseHandle(handle)
      }
    }
  }

  private fun serve() {
    while (!closed) {
      runCatching {
        waitForOne().use { one ->
          line = one
          while (true) {
            val head = ByteBuffer.wrap(one.read(8)).order(ByteOrder.LITTLE_ENDIAN)
            val kind = head.getInt()
            val text = String(one.read(head.getInt()))
            val body = Json.parseToJsonElement(text).jsonObject
            said += kind to body
            heard(kind, body)
            when {
              kind == 0 && refuses -> {
                send(2, """{"code":4000,"message":"Invalid Client ID"}""")
                Thread.sleep(200)
                return@use
              }
              kind == 0 -> send(1, """{"cmd":"DISPATCH","evt":"READY","data":{"v":1}}""")
              kind == 1 -> send(1, text)
            }
          }
        }
      }
      line = null
      heard(-1, JsonObject(emptyMap()))
    }
  }

  fun send(kind: Int, text: String) {
    val bytes = text.toByteArray()
    line!!.write(ByteBuffer.allocate(8 + bytes.size).order(ByteOrder.LITTLE_ENDIAN).putInt(kind).putInt(bytes.size).put(bytes).array())
  }

  override fun close() {
    closed = true
    server?.close()
    runCatching { if (server != null) line?.close() }
    // (one still waiting for somebody to come is let go by coming)
    if (windows && line == null) WindowsDiscordPipe.all(where).firstOrNull()?.close()
    thread.join(2000)
    socket.takeIf { !windows }?.delete()
  }
}

fun main(args: Array<String>) {
  FakeDiscord(args[0]) { kind, body -> println(if (kind < 0) "gone" else "$kind $body") }
  Thread.sleep(Long.MAX_VALUE)
}
