package app.stormlight.party

import app.stormlight.cinema.Avatar
import app.stormlight.cinema.HandPose
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * What a room's members send each other. Every message is one binary WebSocket message: a type byte,
 * then for anything passed on to others, the sender's id (filled in by the relay), then the body.
 */
object Wire {
  const val VERSION = 2

  // To and from the relay itself.
  const val HELLO = 1
  const val WELCOME = 2
  const val REJECT = 3
  const val JOINED = 4
  const val LEFT = 5
  const val PING = 6
  const val PONG = 7
  /**
   * To a guest who knows the code: prove you can use this Plex server. Its machine id follows, then
   * [NONCE] random bytes for a [PROOF].
   */
  const val NEED_PLEX = 8
  /** The guest's answer: their own access token for that one server, checked and then forgotten. */
  const val PLEX = 9

  // Passed on to the others, with the sender's id after the type.
  const val POSE = 10
  const val VOICE = 11
  const val THROW = 12
  const val PLACE = 14
  /** From the host only: what is playing, and where. Only the host controls playback. */
  const val WATCH = 15

  /** A motion emote: [EMOTE_COUNT] and how many reps so far (0: over), [EMOTE_FINALE] and which, or [EMOTE_GESTURE].
   * Older apps take no notice. */
  const val EMOTE = 16
  const val EMOTE_COUNT = 0
  const val EMOTE_FINALE = 1
  /** A [app.stormlight.cinema.Gesture]'s number, how much of it from 0 to 100, then from where and which way, relative to the seat. */
  const val EMOTE_GESTURE = 2

  /**
   * What someone looks like ([app.stormlight.cinema.Avatar.bytes]): sent on coming in and at each change. The relay keeps the
   * last one for people who join later. Older apps take no notice, and older relays drop it.
   */
  const val AVATAR = 17

  /**
   * How each hand is held, right after a [POSE] and in the same place as it: the way it points and turns, its fingers, and what
   * it holds. Apart from the pose, whose length older apps and relays check.
   */
  const val HANDS = 18

  // Friends checking in from their own app, outside the room.
  /** First message of a check-in, instead of HELLO: version, then the person's Plex name. */
  const val LOOK = 20
  /** To someone checking in: who hosts, what's on, how many, the code, and whether they're invited. */
  const val ROOM = 21
  /** From the host only: the Plex names of everyone invited. */
  const val INVITE = 22
  /**
   * The answer to [NEED_PLEX] from the server's own account, instead of [PLEX]: [proof] of knowing
   * its token, so the token itself never leaves the device. Only a host signed in to the same Plex
   * account can check it.
   */
  const val PROOF = 23

  /** How many random bytes come with [NEED_PLEX]. */
  const val NONCE = 16

  /** The relay passes these on; anything else it answers or drops. */
  fun isPassed(type: Int) = type == POSE || type == VOICE || type == THROW || type == PLACE || type == WATCH || type == EMOTE || type == AVATAR || type == HANDS

  /**
   * True when a message a member sent (before the relay stamps it) is the size its type allows.
   * The relay drops the rest, so one bad message can't trip up everyone who would read it.
   */
  fun wellFormed(message: ByteArray): Boolean {
    val body = message.size - 1
    return when (message[0].toInt()) {
      // The place, chair and snacks, three directions, then up to two hands.
      POSE -> body >= POSE_BODY && (body - POSE_BODY) % HAND == 0 && (body - POSE_BODY) / HAND <= 2 &&
          message[POSE_BODY].toInt() == (body - POSE_BODY) / HAND
      VOICE -> body in 3..MAX_VOICE
      THROW -> body >= 1 && (body - 1) % THROWN == 0 && (body - 1) / THROWN <= MAX_THROWN &&
          (message[1].toInt() and 0xFF) == (body - 1) / THROWN
      PLACE -> body == 1
      EMOTE -> when (if (body > 0) message[1].toInt() else -1) {
        EMOTE_COUNT -> body == 3
        // Its length in two bytes, then small letters, digits and dashes.
        EMOTE_FINALE -> body in 4..3 + MAX_EMOTE && message[2].toInt() == 0 && message[3].toInt() == body - 3 &&
            (4 until message.size).all { message[it].toInt().toChar().let { c -> c in 'a'..'z' || c in '0'..'9' || c == '-' } }
        EMOTE_GESTURE -> body == 3 + 2 * 12 && message[2] >= 0 && message[3] in 0..100
        else -> false
      }
      AVATAR -> body in 2..Avatar.MOST && message[1] >= Avatar.FORMAT && message[2].toInt() == body - 2
      HANDS -> body >= 1 && message[1] in 1..2 && body == 1 + message[1] * HAND_POSE
      WATCH -> body >= 4 * 2 + 17
      else -> true
    }
  }

  private const val POSE_BODY = 1 + 2 + 1 + 3 * 12 + 1
  private const val HAND = 12 + 1
  private const val THROWN = 1 + 12 + 12
  /** Which hand, its place in millimetres, two directions, the fingers in degrees, and what it holds. */
  private const val HAND_POSE = 1 + 6 + 3 + 3 + HandPose.FINGERS + 1
  const val MAX_THROWN = 20
  private const val MAX_EMOTE = 40
  private const val MAX_VOICE = 4096

  /**
   * Proof of knowing [token] without sending it: only someone with the same token can make or
   * check it, and [nonce] makes it good for one asking only.
   */
  fun proof(token: String, nonce: ByteArray, code: String): ByteArray {
    val mac = javax.crypto.Mac.getInstance("HmacSHA256")
    mac.init(javax.crypto.spec.SecretKeySpec(token.toByteArray(), "HmacSHA256"))
    mac.update(nonce)
    return mac.doFinal(code.toByteArray())
  }

  /** Voice and poses are sent many times a second, so a slow connection can lose some. */
  fun isDroppable(type: Int) = type == POSE || type == VOICE || type == HANDS

  fun write(type: Int, body: DataOutputStream.() -> Unit): ByteArray {
    val bytes = ByteArrayOutputStream(64)
    DataOutputStream(bytes).apply {
      writeByte(type)
      body()
      flush()
    }
    return bytes.toByteArray()
  }

  fun read(message: ByteArray, from: Int = 1): DataInputStream =
      DataInputStream(ByteArrayInputStream(message, from, message.size - from))

  /** The same message with the sender's [id] put in after the type. */
  fun stamped(message: ByteArray, id: Int): ByteArray {
    val out = ByteArray(message.size + 1)
    out[0] = message[0]
    out[1] = id.toByte()
    System.arraycopy(message, 1, out, 2, message.size - 1)
    return out
  }
}
