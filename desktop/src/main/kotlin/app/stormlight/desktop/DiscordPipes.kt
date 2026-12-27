package app.stormlight.desktop

import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinBase
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.ptr.IntByReference
import java.io.File
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel
import java.nio.file.Files

/**
 * Discord's pipes on Windows, discord-ipc-0 to 9. Read only once something is known to be there: Windows lets one side
 * of such a pipe wait for a read or write, never both, so a read left waiting would keep every write from going.
 */
internal class WindowsDiscordPipe private constructor(private val handle: WinNT.HANDLE) : DiscordPipe {
  override fun write(bytes: ByteArray) {
    val done = IntByReference()
    if (!Kernel32.INSTANCE.WriteFile(handle, bytes, bytes.size, done, null) || done.value != bytes.size) throw gone()
  }

  override fun read(): ByteArray {
    val waiting = IntByReference()
    if (!Kernel32.INSTANCE.PeekNamedPipe(handle, null, 0, null, waiting, null)) throw gone()
    if (waiting.value == 0) return ByteArray(0)
    val bytes = ByteArray(waiting.value.coerceAtMost(1 shl 16))
    val done = IntByReference()
    if (!Kernel32.INSTANCE.ReadFile(handle, bytes, bytes.size, done, null)) throw gone()
    return bytes.copyOf(done.value)
  }

  override fun close() {
    Kernel32.INSTANCE.CloseHandle(handle)
  }

  private fun gone() = IOException("Discord's pipe closed (${Kernel32.INSTANCE.GetLastError()})")

  companion object {
    /** The program at the other end isn't let act as this user. */
    private const val ANONYMOUS = 0x00100000

    fun all(name: String = "discord-ipc-"): Sequence<DiscordPipe> =
        (0..9).asSequence().mapNotNull { n ->
          Kernel32.INSTANCE.CreateFile(
                  "\\\\.\\pipe\\$name$n", WinNT.GENERIC_READ or WinNT.GENERIC_WRITE, 0, null, WinNT.OPEN_EXISTING, ANONYMOUS, null)
              .takeIf { it != WinBase.INVALID_HANDLE_VALUE }
              ?.let(::WindowsDiscordPipe)
        }
  }
}

/** The same on Linux: a socket in the user's own runtime folder, or in the Snap's or Flatpak's part of it. */
internal class UnixDiscordPipe private constructor(private val channel: SocketChannel) : DiscordPipe {
  override fun write(bytes: ByteArray) {
    val left = ByteBuffer.wrap(bytes)
    val until = System.nanoTime() + 5_000_000_000
    while (left.hasRemaining()) {
      if (channel.write(left) == 0) {
        if (System.nanoTime() > until) throw IOException("Discord isn't reading")
        Thread.sleep(20)
      }
    }
  }

  override fun read(): ByteArray {
    val into = ByteBuffer.allocate(1 shl 16)
    if (channel.read(into) < 0) throw IOException("Discord closed its socket")
    return into.array().copyOf(into.position())
  }

  override fun close() = channel.close()

  companion object {
    fun folders(environment: Map<String, String> = System.getenv()): List<File> {
      val temporary = listOfNotNull(environment["TMPDIR"], environment["TMP"], environment["TEMP"], "/tmp").map(::File)
      val run = environment["XDG_RUNTIME_DIR"]?.takeIf { it.isNotEmpty() }?.let(::File) ?: return temporary.distinct()
      val inside =
          listOf(
              "snap.discord", "app/com.discordapp.Discord", "app/com.discordapp.DiscordCanary", "app/dev.vencord.Vesktop",
              ".flatpak/com.discordapp.Discord/xdg-run", ".flatpak/dev.vencord.Vesktop/xdg-run")
      return (listOf(run) + inside.map { File(run, it) } + temporary).distinct()
    }

    fun all(folders: List<File> = folders()): Sequence<DiscordPipe> =
        folders.asSequence().flatMap { folder -> (0..9).asSequence().map { File(folder, "discord-ipc-$it") } }
            .filter { it.exists() && isOurs(it) }
            .mapNotNull { file ->
              runCatching {
                    val channel = SocketChannel.open(StandardProtocolFamily.UNIX)
                    try {
                      channel.connect(UnixDomainSocketAddress.of(file.toPath()))
                      channel.configureBlocking(false)
                      UnixDiscordPipe(channel)
                    } catch (e: Exception) {
                      channel.close()
                      throw e
                    }
                  }
                  .getOrNull()
            }

    /** Anybody can put a socket in /tmp: only this user's own Discord is told anything. */
    private fun isOurs(file: File) =
        runCatching { Files.getOwner(file.toPath()) == Files.getOwner(File(System.getProperty("user.home")).toPath()) }.getOrDefault(false)
  }
}
