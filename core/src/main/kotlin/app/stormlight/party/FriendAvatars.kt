package app.stormlight.party

import app.stormlight.cinema.Avatar
import app.stormlight.cinema.AvatarHand
import app.stormlight.cinema.AvatarModel
import app.stormlight.cinema.AvatarPicture
import app.stormlight.cinema.Cloth
import app.stormlight.cinema.Figure
import app.stormlight.cinema.HandPose
import app.stormlight.cinema.Items
import app.stormlight.cinema.Mesh3
import app.stormlight.cinema.Motion
import app.stormlight.cinema.Snack
import app.stormlight.cinema.SnackModels
import app.stormlight.cinema.V3
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/**
 * The others in the room as people: what each looks like, and their heads, bodies and floating hands to draw. Looks are
 * heard on any thread and made on [make]'s, away from the drawing; all of the drawing is on one thread.
 */
internal class FriendAvatars(private val make: (() -> Unit) -> Unit) {
  /** Hide NSFW is on: some things friends hold aren't drawn. */
  var hides = true

  /** A finished look. [serial] tells it from every other, so that a mesh of the same size and name is filled again. */
  private class Dressed(val avatar: Avatar, val model: AvatarModel, val serial: Int)

  private class Friend {
    @Volatile var wanted: Avatar? = null
    @Volatile var dressed: Dressed? = null
    // Only for the thread that draws.
    val hands = listOf(AvatarHand(false), AvatarHand(true))
    val held = arrayOfNulls<HandPose>(2)
    var far = false
    var look = AvatarModel.Look.Calm
    var lookedAt = 0L
  }

  /** Somebody this frame. [hands]: the poses their app sent, each with what it holds; none for a phone or a window. */
  class Seen(
      val head: V3, val yaw: Float, val pitch: Float, val roll: Float, val flat: V3, val floor: Float, val standing: Boolean,
      val hands: List<Pair<HandPose, Snack?>>, val loudness: Float,
  )

  private val friends = ConcurrentHashMap<Int, Friend>()
  private val serials = java.util.concurrent.atomic.AtomicInteger()

  /** [id] looks like this from now on, as soon as it is made. */
  fun dress(id: Int, avatar: Avatar) {
    val friend = friends.getOrPut(id) { Friend() }
    if (friend.wanted == avatar) return
    friend.wanted = avatar
    make {
      // (Only the latest of several quick changes.)
      if (friend.wanted == avatar) {
        val made = Dressed(avatar, AvatarModel.of(avatar).prepare(), serials.incrementAndGet())
        if (friend.wanted == avatar) friend.dressed = made
      }
    }
  }

  fun gone(id: Int) {
    friends.remove(id)
  }

  fun clear() = friends.clear()

  /** Adds [id] to [out], [seconds] after the last frame, for a viewer at [viewer]. */
  fun draw(id: Int, seen: Seen, now: Long, smooth: Float, viewer: V3, out: MutableList<Figure>) {
    val friend = friends[id] ?: return
    val dressed = friend.dressed ?: return
    val model = dressed.model
    val away = (seen.head - viewer).length()
    friend.far = away > if (friend.far) NEAR else FAR
    fun add(part: String, mesh: Mesh3, at: V3, yaw: Float, pitch: Float, roll: Float) {
      // Meshes come in a few sizes, so that another look fits where the last one was (see AvatarModel).
      out += Figure("$part$id.${mesh.vertexCount}.${mesh.indices.size}", mesh, at, yaw, pitch, roll, version = dressed.serial)
    }
    val look = look(friend, id, now, seen.loudness)
    if (friend.far) add("headFar", model.farHead, seen.head, seen.yaw, seen.pitch, seen.roll)
    else add("head${look.ordinal}:", model.head(look), seen.head, seen.yaw, seen.pitch, seen.roll)
    // The body hangs below the head and turns with it, without leaning.
    val spine = seen.head - seen.flat * AvatarModel.BEHIND
    add(if (friend.far) "bodyFar" else "body", if (friend.far) model.farBody else model.body, spine - V3(0f, AvatarModel.SHOULDERS, 0f), seen.yaw, 0f, 0f)
    // Whoever stands has their feet on the floor (or through it, crouching).
    val hips = if (seen.standing) min(seen.head.y - AvatarModel.HIPS, seen.floor + AvatarModel.LEGS) else seen.head.y - AvatarModel.HIPS
    add(if (seen.standing) "legs" else "lap", if (seen.standing) model.standing else model.seated, V3(spine.x, hips, spine.z), seen.yaw, 0f, 0f)
    for (side in 0..1) hand(friend, id, side, seen, spine, model, smooth, out)
  }

  /** Both hands always show: one that isn't sent rests by the body, and goes there smoothly. */
  private fun hand(friend: Friend, id: Int, side: Int, seen: Seen, spine: V3, model: AvatarModel, smooth: Float, out: MutableList<Figure>) {
    val right = side == 1
    val sent = seen.hands.firstOrNull { it.first.right == right }
    val wanted = sent?.first ?: rest(right, seen, spine)
    val pose = friend.held[side]?.let { HandPose.mix(it, wanted, if (sent == null) smooth * 0.4f else smooth) } ?: wanted
    friend.held[side] = pose
    val hand = friend.hands[side]
    hand.pose(pose.fingers, model.skin)
    out += AvatarPicture.figure(hand, pose, model.hands, "hand$id.$side")
    val holding = sent?.second ?: return
    if (hides && Items.adult(holding)) return
    val palm = pose.at + pose.forward * 0.022f
    val under = pose.back * -1f
    when {
      holding == Snack.Popcorn -> for (k in 0 until 3) {
        out += Figure("Popcorn", SnackModels.popcorn, palm + under * 0.046f + pose.forward * (0.013f * (k - 1)), seen.yaw + k * 70f, 20f)
      }
      Motion.of(holding).cloth -> out += Figure("${holding.name}Held", Cloth.hanging(holding), palm + under * 0.022f, seen.yaw, 0f)
      // (Never a mark or a bowl, whatever an app says it holds.)
      holding == Snack.Tomato || Items.throwable(holding) ->
          out += Figure(holding.name, SnackModels.of(holding), palm + under * (0.018f + holding.radius * 0.95f), seen.yaw, 0f)
    }
  }

  private fun rest(right: Boolean, seen: Seen, spine: V3): HandPose {
    val side = V3(seen.flat.z, 0f, -seen.flat.x) * if (right) 1f else -1f
    val down = V3(0f, -1f, 0f)
    return if (seen.standing)
        HandPose(right, spine + side * 0.225f + down * 0.60f + seen.flat * 0.05f, (down + seen.flat * 0.22f + side * 0.06f).normalized(), (side + seen.flat * 0.25f).normalized())
    // In the lap, palms down.
    else HandPose(right, spine + side * 0.105f + down * 0.530f + seen.flat * 0.225f, (seen.flat + down * 0.10f - side * 0.18f).normalized(), V3(0f, 1f, 0f))
  }

  /** Eyes that blink now and then, each person's in their own time, and a mouth that moves with the voice. */
  private fun look(friend: Friend, id: Int, now: Long, loudness: Float): AvatarModel.Look {
    val wanted =
        when {
          loudness > LOUD -> AvatarModel.Look.Loud
          loudness > QUIET -> AvatarModel.Look.Talk
          (now + id * 977L) % (3_600L + id * 311L % 1_900L) < BLINK -> AvatarModel.Look.Blink
          else -> AvatarModel.Look.Calm
        }
    if (wanted != friend.look && now - friend.lookedAt >= HOLD) {
      friend.look = wanted
      friend.lookedAt = now
    }
    return friend.look
  }

  companion object {
    /** From here on a simpler model does, and from this near the full one is back. */
    private const val FAR = 4.4f
    private const val NEAR = 4.0f
    private const val BLINK = 130L
    private const val HOLD = 90L
    private const val QUIET = 450f
    private const val LOUD = 2_400f
  }
}
