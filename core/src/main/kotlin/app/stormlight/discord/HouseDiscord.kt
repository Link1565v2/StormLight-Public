package app.stormlight.discord

import app.stormlight.Store
import app.stormlight.TestBuild
import app.stormlight.party.RoomAnnounce
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Show on Discord for headsets and phones, which have no Discord app beside them to tell: they tell StormLight on a PC
 * in the house, and it tells the Discord there.
 *
 * The two are connected once, by the viewer seeing the same six digits on both. The digits come from both sides' keys,
 * and the device commits to its own before it sees the PC's, so something in between can't make them match. After that
 * everything is encrypted, and each knows the other by the key they agreed on. All of it is small UDP packets on the
 * home network: a status every few seconds, and the PC's answer. A status not heard for a while comes off.
 *
 * The key also signs the rooms a device hosts ([HouseSender.roomKey]), so the PC knows whose they are.
 */
object HouseDiscord {
  /** StormLight Test has a port of its own, so that it never talks to the real one. */
  val PORT: Int
    get() = if (TestBuild.on) 8796 else 8795

  private const val MAGIC = 0x534C4443 // "SLDC"
  private const val VERSION = 1
  internal const val HELLO = 1
  internal const val ANSWER = 2
  internal const val REVEAL = 3
  internal const val STATUS = 4
  internal const val ACK = 5
  internal const val ID = 16
  internal const val NONCE = 16
  private const val IV = 12
  internal const val MAX_PACKET = 1400

  internal val random = SecureRandom()

  internal fun bytes(count: Int) = ByteArray(count).also(random::nextBytes)

  internal fun hash(vararg parts: ByteArray): ByteArray =
      MessageDigest.getInstance("SHA-256").apply { parts.forEach { update(it) } }.digest()

  internal fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

  internal fun unhex(text: String): ByteArray? =
      if (text.length % 2 != 0) null else runCatching { ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() } }.getOrNull()

  private fun head(kind: Int, id: ByteArray): ByteArray = write {
    writeInt(MAGIC)
    writeByte(VERSION)
    writeByte(kind)
    write(id)
  }

  internal inline fun write(what: DataOutputStream.() -> Unit): ByteArray =
      ByteArrayOutputStream().also { DataOutputStream(it).what() }.toByteArray()

  internal fun packet(kind: Int, id: ByteArray, body: ByteArray) = head(kind, id) + body

  internal class Heard(val kind: Int, val id: ByteArray, val body: ByteArray)

  internal fun read(data: ByteArray, length: Int): Heard? {
    if (length < 6 + ID) return null
    val input = DataInputStream(ByteArrayInputStream(data, 0, length))
    if (input.readInt() != MAGIC || input.readUnsignedByte() != VERSION) return null
    val kind = input.readUnsignedByte()
    return Heard(kind, ByteArray(ID).also(input::readFully), ByteArray(length - 6 - ID).also(input::readFully))
  }

  /** The kind and the device are signed along with it, so that one kind of packet can't pass for another. */
  internal fun seal(key: ByteArray, kind: Int, id: ByteArray, plain: ByteArray): ByteArray {
    val iv = bytes(IV)
    val head = head(kind, id)
    return head + iv + cipher(Cipher.ENCRYPT_MODE, key, iv, head).doFinal(plain)
  }

  internal fun open(key: ByteArray, heard: Heard): ByteArray? =
      try {
        if (heard.body.size <= IV) null
        else cipher(Cipher.DECRYPT_MODE, key, heard.body.copyOf(IV), head(heard.kind, heard.id)).doFinal(heard.body, IV, heard.body.size - IV)
      } catch (_: GeneralSecurityException) {
        null
      }

  private fun cipher(mode: Int, key: ByteArray, iv: ByteArray, head: ByteArray) =
      Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        updateAAD(head)
      }

  /** One side's part in connecting, made afresh for every try. */
  internal class Half {
    private val private: PrivateKey
    val public: ByteArray
    val nonce = bytes(NONCE)

    init {
      val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
      private = pair.private
      public = pair.public.encoded
    }

    val commitment
      get() = hash(public, nonce)

    /** What both sides come to, or null when [theirs] isn't a key. */
    fun agree(theirs: ByteArray, transcript: ByteArray): Agreed? =
        try {
          val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(theirs))
          val secret = KeyAgreement.getInstance("ECDH").run {
            init(private)
            doPhase(key, true)
            generateSecret()
          }
          val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(hash(secret), "HmacSHA256")) }
          val digits = hash("StormLight code\n".toByteArray(), transcript)
          val number = DataInputStream(ByteArrayInputStream(digits)).readInt().toLong() and 0xFFFFFFFFL
          Agreed(mac.doFinal("StormLight key\n".toByteArray() + transcript), (number % 1_000_000).toString().padStart(6, '0').chunked(3).joinToString(" "))
        } catch (_: GeneralSecurityException) {
          null
        }
  }

  internal class Agreed(val key: ByteArray, val code: String)

  internal fun transcript(id: ByteArray, devicePublic: ByteArray, deviceNonce: ByteArray, pcPublic: ByteArray, pcNonce: ByteArray) =
      hash(id, hash(devicePublic), deviceNonce, hash(pcPublic), pcNonce)

  internal fun key(public: ByteArray, nonce: ByteArray) = write {
    write(nonce)
    writeShort(public.size)
    write(public)
  }

  /** The nonce and the key, as [key] wrote them. */
  internal fun readKey(body: ByteArray): Pair<ByteArray, ByteArray>? =
      try {
        DataInputStream(ByteArrayInputStream(body)).run {
          val nonce = ByteArray(NONCE).also(::readFully)
          val size = readUnsignedShort()
          if (size > 200) null else nonce to ByteArray(size).also(::readFully)
        }
      } catch (_: IOException) {
        null
      }

  /** For signing rooms: made from the shared [key], which itself only ever encrypts. */
  internal fun roomKey(key: ByteArray): ByteArray = RoomAnnounce.key(hex(key))

  /** Only the home network is ever talked to or heard. */
  internal fun near(address: InetAddress) = address.isSiteLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress

  /** What plays, as it crosses the house: how far in it is rather than when it began, as clocks differ. */
  internal fun DataOutputStream.shown(shown: DiscordShown?, now: Long) {
    writeBoolean(shown != null)
    if (shown == null) return
    // Plex's own key stays here: all the PC needs is whether it's the same thing as before.
    write(hash(shown.key.toByteArray()).copyOf(8))
    writeBoolean(shown.listening)
    writeUTF(shown.title.take(MOST))
    writeUTF(shown.under.take(MOST))
    writeUTF(shown.album.take(MOST))
    writeLong(now - shown.startedAt)
    writeLong(shown.durationMs)
    writeBoolean(shown.playing)
    writeBoolean(shown.loading)
  }

  internal fun DataInputStream.shown(now: Long): DiscordShown? {
    if (!readBoolean()) return null
    val key = hex(ByteArray(8).also(::readFully))
    return DiscordShown(key, readBoolean(), readUTF(), readUTF(), readUTF(), now - readLong(), readLong().coerceIn(0, 7 * 86_400_000L), readBoolean(), readBoolean())
        .takeIf { it.title.isNotBlank() }
  }

  /** Three of these at three bytes a letter still fit in one packet. (Discord shows 128.) */
  private const val MOST = 130
}

/** How Discord is on the PC, told to the device. */
enum class PcDiscord {
  Waiting,
  Connected,
  Refused,
}

/** How a headset or phone stands with the PC. */
sealed interface HouseState {
  data object Off : HouseState

  /** Never connected: a PC that is asked to connect one is looked for. */
  data object Looking : HouseState

  /** The PC should show the same [code]. [yes]: the viewer says it does, and the PC's own yes is waited for. */
  data class Matching(val code: String, val yes: Boolean) : HouseState

  /** Connected before, but the PC doesn't answer now. */
  data object Lost : HouseState

  data class Connected(val discord: PcDiscord) : HouseState
}

/** The headset's or phone's side. Has a thread only while it's switched on. */
class HouseSender(
    private val store: Store,
    /** What the PC calls it. */
    private val name: String,
    private val port: Int = HouseDiscord.PORT,
    private val pace: Pace = Pace(),
    private val targets: () -> List<InetAddress> = ::everywhere,
) : DiscordSink, Closeable {
  /** In milliseconds. */
  class Pace(val status: Long = 5000, val hello: Long = 3000, val reveal: Long = 1000, val lost: Long = 16_000, val stale: Long = 8000, val wait: Long = 120_000)

  private class Known(val id: ByteArray, val key: ByteArray)

  /** One try at connecting. Only the first PC to answer it counts, so none can choose its key by what the device's was. */
  private class Attempt {
    val id = HouseDiscord.bytes(HouseDiscord.ID)
    val half = HouseDiscord.Half()
    var pc: ByteArray? = null
    var agreed: HouseDiscord.Agreed? = null
    var heardAt = 0L
    var yesAt: Long? = null
  }

  private val _state = MutableStateFlow<HouseState>(HouseState.Off)
  val state: StateFlow<HouseState> = _state.asStateFlow()

  private val lock = Any()
  private var allowed = false
  private var shown: DiscordShown? = null
  private var changed = false
  private var yes = false
  private var closed = false
  private var thread: Thread? = null

  override fun show(allowed: Boolean, shown: DiscordShown?) {
    synchronized(lock) {
      if (closed || !allowed && !this.allowed) return
      val next = shown.takeIf { allowed }
      if (allowed != this.allowed || isNews(this.shown, next)) changed = true
      this.allowed = allowed
      this.shown = next
      if (thread == null && allowed) thread = thread(name = "discord", isDaemon = true) { run() }
    }
  }

  /** What only ticks on waits for the next status. */
  private fun isNews(before: DiscordShown?, next: DiscordShown?) =
      if (before == null || next == null) before != next
      else next.copy(startedAt = before.startedAt) != before || next.playing && kotlin.math.abs(next.startedAt - before.startedAt) > 3000

  /** The viewer says the PC shows the same code. */
  fun matches() = synchronized(lock) { yes = true }

  /** Lets the PC know in passing; nothing waits for it. */
  override fun close() = synchronized(lock) {
    allowed = false
    shown = null
    changed = true
    closed = true
  }

  // ---- The thread ----

  private fun now() = System.nanoTime() / 1_000_000

  private fun known() = known(store)

  private fun run() {
    while (true) {
      try {
        DatagramSocket().use { socket ->
          socket.broadcast = true
          socket.soTimeout = 200
          talk(socket)
        }
      } catch (_: Exception) { // No network, or it changed: again in a moment.
        Thread.sleep(1000)
      }
      synchronized(lock) {
        if (!allowed) {
          thread = null
          _state.value = HouseState.Off
          return
        }
      }
    }
  }

  private fun talk(socket: DatagramSocket) {
    var known = known()
    var attempt: Attempt? = null
    var session = 0L
    var count = 0L
    var peer: InetAddress? = null
    var ackAt: Long? = null
    val began = now()
    var statusAt: Long? = null
    var helloAt: Long? = null
    var revealAt = 0L
    var goodbyes = 0
    var discord = PcDiscord.Waiting
    val packet = DatagramPacket(ByteArray(HouseDiscord.MAX_PACKET), HouseDiscord.MAX_PACKET)

    fun send(bytes: ByteArray, to: List<InetAddress>) {
      for (address in to) runCatching { socket.send(DatagramPacket(bytes, bytes.size, address, port)) }
    }

    fun status(to: Known, on: Boolean, what: DiscordShown?) {
      count++
      val body =
          HouseDiscord.write {
            writeLong(session)
            writeLong(count)
            writeBoolean(on)
            with(HouseDiscord) { shown(what, System.currentTimeMillis()) }
          }
      send(HouseDiscord.seal(to.key, HouseDiscord.STATUS, to.id, body), peer?.let(::listOf) ?: targets())
    }

    while (true) {
      val time = now()
      val on: Boolean
      val what: DiscordShown?
      val news: Boolean
      val said: Boolean
      synchronized(lock) {
        on = allowed
        what = shown
        news = changed
        said = yes
        changed = false
        yes = false
      }
      val connected = ackAt?.let { time - it < pace.lost } == true
      if (!connected) peer = null // It may have another address now.

      if (!on) {
        // Said a few times, as any one may be lost. (If all are, the PC takes it off by itself soon.)
        val to = known
        if (to == null || goodbyes++ >= 3) return
        status(to, false, null)
      } else {
        goodbyes = 0
        val trying = attempt
        if (said && trying?.agreed != null && trying.yesAt == null) trying.yesAt = time
        // A connection just agreed to is tried until the PC's yes; one that was already there goes on meanwhile.
        val use = trying?.takeIf { it.yesAt != null }?.let { Known(it.id, it.agreed!!.key) } ?: known
        if (use != null && (news || statusAt.let { it == null || time - it >= (if (trying?.yesAt != null) pace.reveal else pace.status) })) {
          status(use, true, what)
          statusAt = time
        }
        if (!connected) {
          if (trying != null && trying.agreed != null) {
            val over = trying.yesAt?.let { time - it > pace.wait } ?: (time - trying.heardAt > pace.stale)
            if (over) attempt = null
            else if (time - revealAt >= pace.reveal) {
              send(HouseDiscord.packet(HouseDiscord.REVEAL, trying.id, HouseDiscord.key(trying.half.public, trying.half.nonce)), targets())
              revealAt = time
            }
          } else if (helloAt.let { it == null || time - it >= (if (time - began < pace.wait) pace.hello else pace.hello * 5) }) {
            val fresh = trying ?: Attempt().also { attempt = it }
            send(
                HouseDiscord.packet(HouseDiscord.HELLO, fresh.id, HouseDiscord.write {
                  write(fresh.half.commitment)
                  writeUTF(name.take(60))
                }),
                targets())
            helloAt = time
          }
        }
        val matching = attempt?.agreed
        _state.value =
            when {
              connected -> HouseState.Connected(discord)
              matching != null -> HouseState.Matching(matching.code, attempt?.yesAt != null)
              known == null -> HouseState.Looking
              // Not said before the PC has had time to answer.
              ackAt == null && time - began < pace.hello -> _state.value.takeIf { it != HouseState.Off } ?: HouseState.Connected(PcDiscord.Waiting)
              else -> HouseState.Lost
            }
      }

      packet.length = HouseDiscord.MAX_PACKET
      try {
        socket.receive(packet)
      } catch (_: SocketTimeoutException) {
        continue
      }
      if (!HouseDiscord.near(packet.address)) continue
      val heard = HouseDiscord.read(packet.data, packet.length) ?: continue
      val trying = attempt
      when (heard.kind) {
        HouseDiscord.ANSWER -> {
          if (trying == null || !heard.id.contentEquals(trying.id)) continue
          val first = trying.pc
          if (first == null) {
            val (nonce, public) = HouseDiscord.readKey(heard.body) ?: continue
            trying.agreed =
                trying.half.agree(public, HouseDiscord.transcript(trying.id, trying.half.public, trying.half.nonce, public, nonce)) ?: continue
            trying.pc = heard.body
          } else if (!first.contentEquals(heard.body)) continue
          trying.heardAt = now()
        }
        HouseDiscord.ACK -> {
          val fresh = trying?.takeIf { it.yesAt != null && heard.id.contentEquals(it.id) }?.let { Known(it.id, it.agreed!!.key) }
          val from = fresh ?: known?.takeIf { heard.id.contentEquals(it.id) } ?: continue
          val body = HouseDiscord.open(from.key, heard) ?: continue
          val input = DataInputStream(ByteArrayInputStream(body))
          val theirs: Long
          val answered: Long
          val last: Long
          val how: Int
          try {
            theirs = input.readLong()
            answered = input.readLong()
            last = input.readLong()
            how = input.readUnsignedByte()
          } catch (_: IOException) {
            continue
          }
          if (answered != count) continue // An old one, perhaps sent again by something else.
          if (theirs != session || last > count) {
            // One of the two started since. The PC takes nothing that isn't meant for this run of it, nor anything
            // numbered lower than what it has had.
            session = theirs
            count = maxOf(count, last)
            synchronized(lock) { changed = true }
          }
          discord = PcDiscord.entries.getOrElse(how) { PcDiscord.Waiting }
          peer = packet.address
          ackAt = now()
          if (fresh != null) {
            store.set(KEY, HouseDiscord.hex(fresh.id) + ":" + HouseDiscord.hex(fresh.key))
            known = fresh
          }
          attempt = null
        }
      }
    }
  }

  companion object {
    const val KEY = "discord-pc"

    private fun known(store: Store): Known? {
      val parts = store.get(KEY)?.split(':') ?: return null
      val id = HouseDiscord.unhex(parts[0])?.takeIf { it.size == HouseDiscord.ID } ?: return null
      return Known(id, parts.getOrNull(1)?.let(HouseDiscord::unhex)?.takeIf { it.size == 32 } ?: return null)
    }

    /**
     * What this device signs the rooms it hosts with, so the PC it's connected to passes friends on to them
     * ([HouseReceiver.roomKeys]). Null when it was never connected to one. Holds with Show on Discord off too.
     */
    fun roomKey(store: Store): ByteArray? = known(store)?.let { HouseDiscord.roomKey(it.key) }

    private fun everywhere(): List<InetAddress> =
        (RoomAnnounce.broadcasts().map { it.second } + InetAddress.getByName("255.255.255.255")).distinct()
  }
}

/** The PC's side: hears the devices connected to it and passes on what one of them plays. */
class HouseReceiver(
    /** The devices let in, and nothing else. */
    private val store: Store,
    private val sink: DiscordSink,
    private val discord: () -> PcDiscord,
    port: Int = HouseDiscord.PORT,
    /** In milliseconds: how long a device may be silent before what it plays comes off. */
    private val silence: Long = 20_000,
) : Closeable {
  private class Device(val id: ByteArray, val key: ByteArray, val name: String) {
    var count = 0L
    var heardAt: Long? = null
    var on = false
    var shown: DiscordShown? = null
    /** When it last began something, so the newest of two is the one shown. */
    var newsAt = 0L
  }

  /** A device being connected. */
  private class Candidate(val id: ByteArray, val commitment: ByteArray, val name: String) {
    val half = HouseDiscord.Half()
    var agreed: HouseDiscord.Agreed? = null
    var heardAt = 0L
    var allowed = false
  }

  /** What the window for connecting shows. */
  sealed interface Pairing {
    data object Closed : Pairing

    data object Looking : Pairing

    data class Matching(val name: String, val code: String) : Pairing

    /** Allowed here. [done]: allowed on the device too, and heard from. */
    data class Allowed(val name: String, val code: String, val done: Boolean) : Pairing
  }

  private val _pairing = MutableStateFlow<Pairing>(Pairing.Closed)
  val pairing: StateFlow<Pairing> = _pairing.asStateFlow()

  private val lock = Any()
  private var candidate: Candidate? = null
  private var devices: List<Device> = load()
  /** Tells this run from the last, so nothing recorded earlier counts. */
  private val session = HouseDiscord.random.nextLong()
  private var telling = false
  @Volatile private var open = true

  private val socket =
      DatagramSocket(null).apply {
        soTimeout = 500
        bind(InetSocketAddress(port))
      }
  val port: Int = socket.localPort

  /** How many devices are let in. */
  val connected: Int
    get() = synchronized(lock) { devices.size }

  /** What the devices let in sign the rooms they host with ([HouseSender.roomKey]). */
  fun roomKeys(): List<ByteArray> = synchronized(lock) { devices.map { HouseDiscord.roomKey(it.key) } }

  init {
    thread(name = "StormLight devices' Discord", isDaemon = true) { listen() }
  }

  private fun now() = System.nanoTime() / 1_000_000

  /** Looks for a device to connect. Only then is a stranger answered at all. */
  fun pair() = synchronized(lock) {
    candidate = null
    _pairing.value = Pairing.Looking
  }

  /** The person here says the device shows the same code. */
  fun allow() {
    synchronized(lock) {
      val found = candidate ?: return
      val agreed = found.agreed ?: return
      if (found.allowed || _pairing.value !is Pairing.Matching) return
      found.allowed = true
      devices = (devices + Device(found.id, agreed.key, found.name)).takeLast(MOST_DEVICES)
      save()
      _pairing.value = Pairing.Allowed(found.name, agreed.code, false)
    }
  }

  /** Stops looking. A device already allowed may still say yes for itself. */
  fun stopPairing() = synchronized(lock) {
    if (candidate?.allowed != true) candidate = null
    _pairing.value = Pairing.Closed
  }

  fun forgetAll() = synchronized(lock) {
    devices = emptyList()
    candidate = null
    save()
    tell()
  }

  private fun listen() {
    val packet = DatagramPacket(ByteArray(HouseDiscord.MAX_PACKET), HouseDiscord.MAX_PACKET)
    while (open) {
      packet.length = HouseDiscord.MAX_PACKET
      val came =
          try {
            socket.receive(packet)
            true
          } catch (_: SocketTimeoutException) {
            false
          } catch (_: IOException) {
            if (!open) return
            Thread.sleep(500)
            false
          }
      val answer =
          synchronized(lock) {
            val answer = if (came && HouseDiscord.near(packet.address)) runCatching { hear(packet) }.getOrNull() else null
            tidy()
            answer
          } ?: continue
      runCatching { socket.send(DatagramPacket(answer, answer.size, packet.socketAddress)) }
    }
  }

  private fun tidy() {
    val time = now()
    val quiet = devices.filter { it.on && time - (it.heardAt ?: 0) > silence }
    for (device in quiet) {
      device.on = false
      device.shown = null
    }
    if (quiet.isNotEmpty()) tell()
    val found = candidate ?: return
    if (!found.allowed && time - found.heardAt > GONE) {
      candidate = null
      if (_pairing.value != Pairing.Closed) _pairing.value = Pairing.Looking
    }
  }

  private fun hear(packet: DatagramPacket): ByteArray? {
    val heard = HouseDiscord.read(packet.data, packet.length) ?: return null
    return when (heard.kind) {
      HouseDiscord.HELLO -> hello(heard)
      HouseDiscord.REVEAL -> reveal(heard)
      HouseDiscord.STATUS -> status(heard)
      else -> null
    }
  }

  private fun answer(to: Candidate): ByteArray {
    to.heardAt = now()
    return HouseDiscord.packet(HouseDiscord.ANSWER, to.id, HouseDiscord.key(to.half.public, to.half.nonce))
  }

  private fun hello(heard: HouseDiscord.Heard): ByteArray? {
    val found = candidate
    if (found != null) return if (found.id.contentEquals(heard.id)) answer(found) else null
    if (_pairing.value != Pairing.Looking) return null
    val input = DataInputStream(ByteArrayInputStream(heard.body))
    val commitment = ByteArray(32).also(input::readFully)
    val name = input.readUTF().filter { !it.isISOControl() }.trim().take(60).ifEmpty { "A device" }
    return answer(Candidate(heard.id, commitment, name).also { candidate = it })
  }

  private fun reveal(heard: HouseDiscord.Heard): ByteArray? {
    val found = candidate?.takeIf { it.id.contentEquals(heard.id) } ?: return null
    if (found.agreed == null) {
      val (nonce, public) = HouseDiscord.readKey(heard.body) ?: return null
      // Its key must be the one it named before it saw ours.
      if (!MessageDigest.isEqual(HouseDiscord.hash(public, nonce), found.commitment)) return null
      val agreed = found.half.agree(public, HouseDiscord.transcript(found.id, public, nonce, found.half.public, found.half.nonce)) ?: return null
      found.agreed = agreed
      if (_pairing.value == Pairing.Looking) _pairing.value = Pairing.Matching(found.name, agreed.code)
    }
    return answer(found)
  }

  private fun status(heard: HouseDiscord.Heard): ByteArray? {
    val device = devices.find { it.id.contentEquals(heard.id) } ?: return null
    val input = DataInputStream(ByteArrayInputStream(HouseDiscord.open(device.key, heard) ?: return null))
    val theirs = input.readLong()
    val count = input.readLong()
    if (theirs == session && count > device.count) {
      val on = input.readBoolean()
      val shown = with(HouseDiscord) { input.shown(System.currentTimeMillis()) }.takeIf { on }
      if (shown?.key != device.shown?.key || shown?.playing != device.shown?.playing) device.newsAt = now()
      device.count = count
      device.heardAt = now()
      device.on = on
      device.shown = shown
      tell()
      val found = candidate
      if (found != null && found.allowed && found.id.contentEquals(device.id)) {
        candidate = null
        (_pairing.value as? Pairing.Allowed)?.let { _pairing.value = it.copy(done = true) }
      }
    }
    return HouseDiscord.seal(device.key, HouseDiscord.ACK, device.id, HouseDiscord.write {
      writeLong(session)
      writeLong(count)
      writeLong(device.count)
      writeByte(discord().ordinal)
    })
  }

  private fun tell() {
    val on = devices.filter { it.on }
    if (on.isEmpty() && !telling) return
    telling = on.isNotEmpty()
    val playing = on.filter { it.shown != null }
    sink.show(telling, (playing.filter { it.shown!!.playing }.ifEmpty { playing }).maxByOrNull { it.newsAt }?.shown)
  }

  private fun load() = load(store)

  private fun save() =
      store.set(KEY, devices.joinToString("\n") { "${HouseDiscord.hex(it.id)}\t${HouseDiscord.hex(it.key)}\t${it.name}" }.ifEmpty { null })

  override fun close() {
    open = false
    socket.close()
  }

  companion object {
    private const val KEY = "devices"
    private const val MOST_DEVICES = 8
    /** A device that stops asking while being connected has gone. */
    private const val GONE = 15_000L

    /** [roomKeys] of the devices let in, from what [store] keeps of them. */
    fun roomKeys(store: Store): List<ByteArray> = load(store).map { HouseDiscord.roomKey(it.key) }

    private fun load(store: Store): List<Device> =
        store.get(KEY).orEmpty().lines().mapNotNull { line ->
          val parts = line.split('\t')
          if (parts.size != 3) return@mapNotNull null
          val id = HouseDiscord.unhex(parts[0])?.takeIf { it.size == HouseDiscord.ID } ?: return@mapNotNull null
          val key = HouseDiscord.unhex(parts[1])?.takeIf { it.size == 32 } ?: return@mapNotNull null
          Device(id, key, parts[2])
        }
  }
}
