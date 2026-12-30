package app.stormlight

import app.stormlight.discord.DiscordShown
import app.stormlight.discord.DiscordSink
import app.stormlight.discord.HouseReceiver
import app.stormlight.discord.HouseReceiver.Pairing
import app.stormlight.discord.HouseSender
import app.stormlight.discord.HouseState
import app.stormlight.discord.PcDiscord
import app.stormlight.party.RoomAnnounce
import java.io.Closeable
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** All on this computer's own loopback address: nothing goes out on the network, or to Discord. */
class HouseDiscordTest {
  private class Kept : Store {
    val values = ConcurrentHashMap<String, String>()

    override fun get(key: String) = values[key]

    override fun set(key: String, value: String?) {
      if (value == null) values.remove(key) else values[key] = value
    }
  }

  private class Sink : DiscordSink {
    val said = CopyOnWriteArrayList<Pair<Boolean, DiscordShown?>>()

    override fun show(allowed: Boolean, shown: DiscordShown?) {
      said += allowed to shown
    }

    val title
      get() = said.lastOrNull()?.second?.title
  }

  private val open = ArrayList<Closeable>()

  @After fun tidy() = open.asReversed().forEach(Closeable::close)

  private fun until(what: String, test: () -> Boolean) {
    repeat(400) {
      if (test()) return
      Thread.sleep(20)
    }
    throw AssertionError("never happened: $what")
  }

  private val pcStore = Kept()
  private val sink = Sink()

  private fun pc(store: Store = pcStore, port: Int = 0, silence: Long = 1500, sink: DiscordSink = this.sink) =
      HouseReceiver(store, sink, { PcDiscord.Connected }, port, silence).also { open += it }

  private fun device(port: Int, store: Store = Kept(), name: String = "Quest 2") =
      HouseSender(
              store, name, port, HouseSender.Pace(status = 200, hello = 100, reveal = 80, lost = 900, stale = 600, wait = 5000)) {
                listOf(InetAddress.getLoopbackAddress())
              }
          .also { open += it }

  private fun film(title: String = "The Long Night", key: String = "11", playing: Boolean = true) =
      DiscordShown(key, false, title, "1999", startedAt = System.currentTimeMillis() - 60_000, durationMs = 600_000, playing = playing)

  private fun connect(pc: HouseReceiver, device: HouseSender) {
    pc.pair()
    until("both show a code") { pc.pairing.value is Pairing.Matching && device.state.value is HouseState.Matching }
    assertEquals((pc.pairing.value as Pairing.Matching).code, (device.state.value as HouseState.Matching).code)
    pc.allow()
    device.matches()
    until("connected") { device.state.value is HouseState.Connected && (pc.pairing.value as? Pairing.Allowed)?.done == true }
    pc.stopPairing()
  }

  @Test
  fun connectedOnceThenShownAndTakenOff() {
    val pc = pc()
    val kept = Kept()
    val device = device(pc.port, kept)
    device.show(true, film())
    until("looking") { device.state.value == HouseState.Looking }
    Thread.sleep(300)
    assertTrue("a stranger is never shown", sink.said.isEmpty())
    connect(pc, device)
    until("shown") { sink.title == "The Long Night" }
    val shown = sink.said.last().second!!
    assertEquals("1999", shown.under)
    assertEquals(600_000, shown.durationMs)
    assertTrue(kotlin.math.abs(System.currentTimeMillis() - 60_000 - shown.startedAt) < 5000)
    assertNotEquals("Plex's key stays on the device", "11", shown.key)
    assertEquals(HouseState.Connected(PcDiscord.Connected), device.state.value)
    device.show(true, null)
    until("nothing plays") { sink.said.last() == true to null }
    device.show(true, film("Another", "12"))
    until("the next") { sink.title == "Another" }
    device.show(false, null)
    until("off") { sink.said.last() == false to null }
    until("the device is off") { device.state.value == HouseState.Off }
    device.show(true, film("Third", "13"))
    until("on again, with no code") { sink.title == "Third" }
  }

  @Test
  fun bothMustSayYes() {
    val pc = pc()
    val device = device(pc.port)
    device.show(true, film())
    pc.pair()
    until("codes") { pc.pairing.value is Pairing.Matching && device.state.value is HouseState.Matching }
    device.matches()
    Thread.sleep(500)
    assertTrue("not before the PC's yes", sink.said.isEmpty())
    pc.allow()
    until("shown") { sink.title == "The Long Night" }

    val other = device(pc.port)
    other.show(true, film("Other", "2"))
    pc.pair()
    until("codes") { pc.pairing.value is Pairing.Matching && other.state.value is HouseState.Matching }
    pc.allow()
    Thread.sleep(500)
    assertFalse("not before the device's yes", sink.said.any { it.second?.title == "Other" })
  }

  @Test
  fun eitherSideCanStartAgain() {
    val pc = pc()
    val port = pc.port
    val kept = Kept()
    val device = device(port, kept)
    device.show(true, film())
    connect(pc, device)
    pc.close()
    until("lost") { device.state.value == HouseState.Lost }
    val again = Sink()
    pc(port = port, sink = again)
    until("back by itself") { again.title == "The Long Night" }
    // The app on the headset starts again: it counts from the beginning, and is still heard.
    device.close()
    until("goodbye") { again.said.last() == false to null }
    device(port, kept).show(true, film("After", "3"))
    until("heard") { again.title == "After" }
  }

  @Test
  fun aDeviceThatGoesQuietComesOff() {
    val pc = pc(silence = 700)
    var reach = pc.port
    val device =
        HouseSender(Kept(), "Quest", pc.port, HouseSender.Pace(status = 200, hello = 100, reveal = 80, lost = 400)) {
              if (reach == 0) emptyList() else listOf(InetAddress.getLoopbackAddress())
            }
            .also { open += it }
    device.show(true, film())
    connect(pc, device)
    until("shown") { sink.title == "The Long Night" }
    pc.forgetAll()
    until("taken off") { sink.said.last() == false to null }
    reach = 0
    assertEquals(0, pc.connected)
  }

  @Test
  fun somethingInBetweenMakesTheCodesDiffer() {
    val pc = pc()
    // Between the two: answers the device as if it were the PC, and the PC as if it were the device.
    val falsePc = HouseReceiver(Kept(), Sink(), { PcDiscord.Connected }, 0).also { open += it }
    val falseDevice = device(pc.port)
    val device = device(falsePc.port)
    device.show(true, film())
    falseDevice.show(true, null)
    pc.pair()
    falsePc.pair()
    until("codes") { pc.pairing.value is Pairing.Matching && device.state.value is HouseState.Matching }
    assertNotEquals((pc.pairing.value as Pairing.Matching).code, (device.state.value as HouseState.Matching).code)
  }

  @Test
  fun nothingReadableCrossesAndNothingOldCounts() {
    val pc = pc()
    // Sees everything that passes, both ways.
    val seen = CopyOnWriteArrayList<ByteArray>()
    val tap = DatagramSocket(InetSocketAddress(InetAddress.getLoopbackAddress(), 0)).also { open += it }
    val out = DatagramSocket(InetSocketAddress(InetAddress.getLoopbackAddress(), 0)).also { open += it }
    var from: java.net.SocketAddress? = null
    fun pass(a: DatagramSocket, b: DatagramSocket, keep: Boolean, to: () -> java.net.SocketAddress?) =
        thread(isDaemon = true) {
          val packet = DatagramPacket(ByteArray(2000), 2000)
          while (true) {
            packet.length = 2000
            try {
              a.receive(packet)
            } catch (_: Exception) {
              break
            }
            val data = packet.data.copyOf(packet.length)
            if (keep) from = packet.socketAddress
            seen += data
            to()?.let { runCatching { b.send(DatagramPacket(data, data.size, it)) } }
          }
        }
    pass(tap, out, true) { InetSocketAddress(InetAddress.getLoopbackAddress(), pc.port) }
    pass(out, tap, false) { from }
    val device = device(tap.localPort)
    device.show(true, film("Secret Film"))
    connect(pc, device)
    until("shown") { sink.title == "Secret Film" }
    assertFalse(seen.any { "Secret" in String(it, Charsets.ISO_8859_1) })
    val old = seen.toList()
    device.show(true, film("Newer", "2"))
    until("newer") { sink.title == "Newer" }
    val before = sink.said.count { it.second?.title == "Secret Film" }
    DatagramSocket().use { s -> old.forEach { s.send(DatagramPacket(it, it.size, InetAddress.getLoopbackAddress(), pc.port)) } }
    // Noise is nothing either.
    DatagramSocket().use { s -> for (n in 0..60) s.send(DatagramPacket(ByteArray(n) { 83 }, n, InetAddress.getLoopbackAddress(), pc.port)) }
    Thread.sleep(300)
    assertEquals(before, sink.said.count { it.second?.title == "Secret Film" })
    assertEquals("Newer", sink.title)
  }

  /** Plex gives each device a token of its own, so a headset's room is known by what the two agreed on instead. */
  @Test
  fun aConnectedDevicesRoomsAreKnownThoughItsPlexTokenIsAnother() {
    val pc = pc()
    val kept = Kept()
    val device = device(pc.port, kept)
    device.show(true, null)
    assertNull("not connected yet", HouseSender.roomKey(kept))
    assertTrue(pc.roomKeys().isEmpty())
    fun heard(sent: ByteArray, keys: List<ByteArray>) = keys.firstNotNullOfOrNull { RoomAnnounce.decode(it, sent) }
    val before = RoomAnnounce.encode(RoomAnnounce.key("the headset's token"), 8790, "server-1", true)
    assertNull(heard(before, listOf(RoomAnnounce.key("the PC's token"))))

    connect(pc, device)
    val key = HouseSender.roomKey(kept)!!
    val sent = RoomAnnounce.encode(key, 8790, "server-1", true)
    assertEquals("server-1", heard(sent, pc.roomKeys())?.machine)
    assertFalse("never the shared key itself", kept.values.values.any { key.joinToString("") { b -> "%02x".format(b) } in it })
    // Someone else's connected headset isn't this one.
    val other = Kept()
    val theirs = device(pc.port, other, "Another")
    theirs.show(true, null)
    connect(pc, theirs)
    assertEquals(2, pc.roomKeys().size)
    assertNull(RoomAnnounce.decode(HouseSender.roomKey(other)!!, sent))
    // It lasts with Show on Discord off, and as a cinema without a tray reads it.
    device.show(false, null)
    assertTrue(key.contentEquals(HouseSender.roomKey(kept)))
    assertEquals("server-1", heard(sent, HouseReceiver.roomKeys(pcStore))?.machine)
    pc.forgetAll()
    assertNull("disconnected", heard(sent, pc.roomKeys() + HouseReceiver.roomKeys(pcStore)))
  }

  @Test
  fun offMeansNothingIsSentAtAll() {
    val ear = DatagramSocket(InetSocketAddress(InetAddress.getLoopbackAddress(), 0)).also { open += it }
    ear.soTimeout = 500
    val device = device(ear.localPort)
    device.show(false, film())
    device.show(false, null)
    assertNull(runCatching { ear.receive(DatagramPacket(ByteArray(10), 10)) }.getOrNull())
    assertEquals(HouseState.Off, device.state.value)
  }
}
