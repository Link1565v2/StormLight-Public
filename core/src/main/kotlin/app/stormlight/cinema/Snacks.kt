package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Things to throw, and what holds them. */
enum class Snack(val radius: Float) {
  Tomato(0.036f),
  Popcorn(0.013f),
  /** A squashed tomato, flat against whatever it hit. */
  Splat(0f),
  /** A bowl that hands out tomatoes. */
  Basket(0.12f),
  /** A tub that hands out popcorn. */
  Tub(0.1f),
  // Rooms send a thing as its number, so new ones go last. An older app takes no notice of a number it doesn't know.
  FoamBall(0.042f),
  PaperPlane(0.028f),
  BeachBall(0.15f),
  Duck(0.045f),
  Cushion(0.05f),
  Pie(0.036f),
  WaterBalloon(0.048f),
  Confetti(0.006f),
  GlowStick(0.011f),
  Cup(0.041f),
  /** What a pie leaves, and a water balloon, and the drops that fly off it. */
  Cream(0f),
  Wet(0f),
  Drop(0.008f),
  Bra(0.02f),
  Panties(0.012f),
  Dildo(0.034f),
  PocketPussy(0.041f),
  SuctionDildo(0.045f),
  InflatableDoll(0.115f),
  CreamCan(0.035f),
  PinkCuffs(0.018f),
  CreamPuff(0.018f);

  /** A mark, flat against whatever was hit. */
  val isMark
    get() = this == Splat || this == Cream || this == Wet
}

/**
 * Something to draw: model [kind] at [at], turned by [roll] about its own forward axis, then [pitch]
 * degrees up and [yaw] degrees to the right, and scaled by [scale]: a splat shrinks away.
 */
class Shown(
    val kind: Snack,
    val at: V3,
    val yaw: Float,
    val pitch: Float,
    val roll: Float,
    val scale: Float = 1f,
    /** For clothing, which has a shape of its own: ready to draw round [at], unturned. */
    val cloth: Cloth? = null,
    val flex: Int = 4,
) {
  /** Where a point of the model ends up. */
  fun place(p: V3): V3 {
    val r = roll * DEGREES
    val rolled = V3(p.x * cos(r) - p.y * sin(r), p.x * sin(r) + p.y * cos(r), p.z) * scale
    return at + CinemaLayout.turn(rolled, yaw, pitch)
  }

  fun turn(n: V3): V3 {
    val r = roll * DEGREES
    return CinemaLayout.turn(V3(n.x * cos(r) - n.y * sin(r), n.x * sin(r) + n.y * cos(r), n.z), yaw, pitch)
  }
}

private const val DEGREES = PI.toFloat() / 180
private const val TURN = 2 * PI.toFloat()
/** A ball that comes down slower than this, in metres a second, stays down and rolls, and loses this much speed each second. */
private const val LANDS = 0.5f
private const val ROLL_SLOWS = 0.3f

/** The models, each around its own origin. A splat faces +Z; the basket and tub stand on y = 0. */
object SnackModels {
  /** Lit as if by a dim room, since they move about; the film lights them as well. */
  private val ambient = V3(0.45f, 0.42f, 0.4f)

  val tomato: Mesh3 by lazy {
    MeshBuilder()
        .apply {
          tomato(V3(0f, 0f, 0f), 1f)
        }
        .build(emptyList(), ambient)
  }

  val popcorn: Mesh3 by lazy {
    MeshBuilder()
        .apply {
          openness = { 1f }
          ball(V3(0f, 0f, 0f), V3(0.009f, 0.008f, 0.009f), Surface.Popcorn, 4)
          ball(V3(0.006f, 0.004f, 0.002f), V3(0.007f, 0.006f, 0.007f), Surface.Popcorn, 3)
          ball(V3(-0.004f, 0.005f, -0.004f), V3(0.0065f, 0.006f, 0.006f), Surface.Popcorn, 3)
          ball(V3(0.001f, -0.005f, 0.005f), V3(0.006f, 0.005f, 0.006f), Surface.Popcorn, 3)
        }
        .build(emptyList(), ambient)
  }

  val splat: Mesh3 by lazy {
    MeshBuilder()
        .apply {
          openness = { 1f }
          // A lumpy blob with a few drips around it, slightly domed so it never sinks into a curve.
          sheet(20, 3, Surface.Tomato, facing = V3(0f, 0f, 9f)) { u, v ->
            val a = u * TURN
            val edge = 0.07f * (1 + 0.22f * sin(5 * a) + 0.12f * sin(9 * a + 1f))
            V3(cos(a) * edge * v, sin(a) * edge * v, 0.006f * (1 - v * v))
          }
          for (i in 0 until 5) {
            val a = i * 1.3f + 0.4f
            val at = V3(cos(a), sin(a), 0f) * (0.09f + 0.015f * (i % 2))
            sheet(8, 1, Surface.Tomato, facing = V3(0f, 0f, 9f)) { u, v ->
              val b = u * TURN
              at + V3(cos(b) * 0.012f * v, sin(b) * 0.012f * v, 0.003f * (1 - v))
            }
          }
        }
        .build(emptyList(), ambient)
  }

  val basket: Mesh3 by lazy {
    MeshBuilder()
        .apply {
          openness = { 0.4f + 0.6f * ease(0f, 0.08f, it.y) }
          lathe(V3(0f, 0f, 0f), listOf(0f to 0f, 0.07f to 0f, 0.11f to 0.06f, 0.115f to 0.065f), Surface.Wood, 20)
          openness = { 1f }
          for (i in 0 until 5) {
            val a = i * TURN / 5
            tomato(V3(cos(a) * 0.055f, 0.06f, sin(a) * 0.055f), 0.95f)
          }
          tomato(V3(0f, 0.09f, 0f), 1f)
        }
        .build(emptyList(), ambient)
  }

  val tub: Mesh3 by lazy {
    MeshBuilder()
        .apply {
          val random = Random(5)
          openness = { 1f }
          lathe(V3(0f, 0f, 0f), listOf(0f to 0f, 0.06f to 0f, 0.085f to 0.18f), Surface.PaintRed, 20)
          lathe(V3(0f, 0.178f, 0f), listOf(0.087f to 0f, 0.089f to 0.008f), Surface.PaintCream, 20)
          ball(V3(0f, 0.182f, 0f), V3(0.079f, 0.03f, 0.079f), Surface.Popcorn, 6)
          repeat(60) {
            val angle = random.nextFloat() * TURN
            val radius = 0.075f * sqrt(random.nextFloat())
            val at =
                V3(cos(angle) * radius, 0.19f + 0.03f * (1 - radius / 0.075f) + 0.01f * random.nextFloat(), sin(angle) * radius)
            ball(at, V3(0.014f, 0.012f, 0.014f), Surface.Popcorn, 4)
          }
        }
        .build(emptyList(), ambient)
  }

  fun of(kind: Snack): Mesh3 =
      when (kind) {
        Snack.Tomato -> tomato
        Snack.Popcorn -> popcorn
        Snack.Splat -> splat
        Snack.Basket -> basket
        Snack.Tub -> tub
        Snack.FoamBall -> ItemModels.foamBall
        Snack.PaperPlane -> ItemModels.paperPlane
        Snack.BeachBall -> ItemModels.beachBall
        Snack.Duck -> ItemModels.duck
        Snack.Cushion -> ItemModels.cushion
        Snack.Pie -> ItemModels.pie
        Snack.WaterBalloon -> ItemModels.waterBalloon
        Snack.Confetti -> ItemModels.confetti
        Snack.GlowStick -> ItemModels.glowStick
        Snack.Cup -> ItemModels.cup
        Snack.Cream -> ItemModels.cream
        Snack.Wet -> ItemModels.wet
        Snack.Drop -> ItemModels.drop
        Snack.Bra -> ItemModels.bra
        Snack.Panties -> ItemModels.panties
        Snack.Dildo -> ItemModels.dildo
        Snack.PocketPussy -> ItemModels.pocketPussy
        Snack.SuctionDildo -> ItemModels.suctionDildo
        Snack.InflatableDoll -> ItemModels.doll
        Snack.CreamCan -> ItemModels.creamCan
        Snack.PinkCuffs -> ItemModels.cuffs
        Snack.CreamPuff -> ItemModels.puff
      }

  private fun MeshBuilder.tomato(at: V3, size: Float) {
    openness = { 1f }
    val r = Snack.Tomato.radius * size
    // Slightly flattened, with shallow lobes.
    sheet(16, 10, Surface.Tomato, around = at) { u, v ->
      val a = u * TURN
      val b = v * PI.toFloat()
      val lobe = 1 + 0.05f * sin(5 * a) * sin(b)
      at + V3(cos(a) * sin(b) * r * lobe, cos(b) * r * 0.82f, sin(a) * sin(b) * r * lobe)
    }
    // The green star on top.
    for (i in 0 until 5) {
      val a = i * TURN / 5
      val tip = V3(cos(a), 0f, sin(a)) * (r * 0.55f)
      tube(2, r * 0.07f, Surface.Leaf, 4) { at + V3(0f, r * 0.8f, 0f) + tip * it + V3(0f, -r * 0.08f * it, 0f) }
    }
    tube(2, r * 0.07f, Surface.Leaf, 4) { at + V3(0f, r * (0.8f + 0.25f * it), 0f) }
  }

  /** All of [shown] as one mesh, for the PC, which draws them in one go. */
  fun combine(shown: List<Shown>): Mesh3 = Figure.combine(shown.map(Figure::of))
}

/** Where a pointer or a flying thing meets a surface. */
class Contact(val point: V3, val normal: V3, val along: Float)

/**
 * The triangles of a place, sorted into cells so that a short path only checks the few nearby.
 * Built once per place, away from the main thread.
 */
class Collider(mesh: Mesh3, private val cell: Float = 0.6f) {
  /** All of a place, with what is there but never drawn. */
  constructor(scene: Scene) : this(with(scene) { unseen?.let(mesh::joined) ?: mesh })

  private val positions = mesh.positions
  private val indices = mesh.indices
  private val cells = HashMap<Long, IntArray>()

  init {
    val lists = HashMap<Long, Ints>()
    for (t in indices.indices step 3) {
      var lowX = Float.MAX_VALUE
      var lowY = Float.MAX_VALUE
      var lowZ = Float.MAX_VALUE
      var highX = -Float.MAX_VALUE
      var highY = -Float.MAX_VALUE
      var highZ = -Float.MAX_VALUE
      for (k in 0..2) {
        val i = indices[t + k] * 3
        lowX = min(lowX, positions[i]); highX = max(highX, positions[i])
        lowY = min(lowY, positions[i + 1]); highY = max(highY, positions[i + 1])
        lowZ = min(lowZ, positions[i + 2]); highZ = max(highZ, positions[i + 2])
      }
      // Far-off scenery is never reached.
      if (lowX > REACH || highX < -REACH || lowZ > REACH || highZ < -REACH || lowY > 30f) continue
      for (x in index(lowX)..index(highX)) for (y in index(lowY)..index(highY)) for (z in index(lowZ)..index(highZ)) {
        lists.getOrPut(key(x, y, z)) { Ints() }.add(t)
      }
    }
    for ((key, list) in lists) cells[key] = list.data.copyOf(list.size)
  }

  private fun index(value: Float) = floor(value.coerceIn(-REACH, REACH) / cell).toInt()

  private fun key(x: Int, y: Int, z: Int): Long =
      ((x + 1024).toLong() shl 42) or ((y + 1024).toLong() shl 21) or (z + 1024).toLong()

  /** The first surface on the way from [from] to [to], with its normal turned towards [from]. */
  fun hit(from: V3, to: V3): Contact? {
    var best: Contact? = null
    val way = to - from
    if (!(way.length() < 5f)) return null // Nothing moves that far in a frame.
    for (x in index(min(from.x, to.x))..index(max(from.x, to.x)))
      for (y in index(min(from.y, to.y))..index(max(from.y, to.y)))
        for (z in index(min(from.z, to.z))..index(max(from.z, to.z))) {
          val triangles = cells[key(x, y, z)] ?: continue
          // A triangle in several cells is checked more than once, which is cheaper than keeping track.
          for (t in triangles) {
            val along = cross(from, way, t) ?: continue
            if (along < (best?.along ?: 1f)) best = Contact(from + way * along, normal(t, way), along)
          }
        }
    return best
  }

  /** Calls [each] with every triangle that reaches into this box: more than once for one in several cells. */
  fun within(lowX: Float, lowY: Float, lowZ: Float, highX: Float, highY: Float, highZ: Float, each: (Int) -> Unit) {
    for (x in index(lowX)..index(highX)) for (y in index(lowY)..index(highY)) for (z in index(lowZ)..index(highZ)) {
      val triangles = cells[key(x, y, z)] ?: continue
      for (t in triangles) {
        val a = corner(t, 0)
        val b = corner(t, 1)
        val c = corner(t, 2)
        if (min(positions[a], min(positions[b], positions[c])) > highX || max(positions[a], max(positions[b], positions[c])) < lowX) continue
        if (min(positions[a + 1], min(positions[b + 1], positions[c + 1])) > highY || max(positions[a + 1], max(positions[b + 1], positions[c + 1])) < lowY) continue
        if (min(positions[a + 2], min(positions[b + 2], positions[c + 2])) > highZ || max(positions[a + 2], max(positions[b + 2], positions[c + 2])) < lowZ) continue
        each(t)
      }
    }
  }

  /** Writes triangle [t] to [data] from [k], as [Near] has them. False for one with no surface. */
  fun write(t: Int, data: FloatArray, k: Int): Boolean {
    val a = corner(t, 0)
    val b = corner(t, 1)
    val c = corner(t, 2)
    for (i in 0..2) {
      data[k + i] = positions[a + i]
      data[k + 3 + i] = positions[b + i] - positions[a + i]
      data[k + 6 + i] = positions[c + i] - positions[a + i]
      data[k + 12 + i] = min(positions[a + i], min(positions[b + i], positions[c + i]))
      data[k + 15 + i] = max(positions[a + i], max(positions[b + i], positions[c + i]))
    }
    val x = data[k + 4] * data[k + 8] - data[k + 5] * data[k + 7]
    val y = data[k + 5] * data[k + 6] - data[k + 3] * data[k + 8]
    val z = data[k + 3] * data[k + 7] - data[k + 4] * data[k + 6]
    val size = sqrt(x * x + y * y + z * z)
    if (size < 1e-9f) return false
    data[k + 9] = x / size
    data[k + 10] = y / size
    data[k + 11] = z / size
    return true
  }

  /** The nearest surface less than [radius] from [centre], with its normal towards it, or null. */
  fun touch(centre: V3, radius: Float): Contact? {
    var best = radius * radius
    var point: V3? = null
    var side = V3(0f, 1f, 0f)
    for (x in index(centre.x - radius)..index(centre.x + radius))
      for (y in index(centre.y - radius)..index(centre.y + radius))
        for (z in index(centre.z - radius)..index(centre.z + radius)) {
          val triangles = cells[key(x, y, z)] ?: continue
          for (t in triangles) {
            if (apart(centre, t, radius)) continue
            val near = nearest(centre, t)
            val away = centre - near
            val far = away.dot(away)
            if (far >= best) continue
            best = far
            point = near
            // (Right on the surface there is no way to it, but the surface has one of its own.)
            side = if (far > 1e-10f) away.normalized() else normal(t, V3(0f, -1f, 0f))
          }
        }
    return point?.let { Contact(it, side, 0f) }
  }

  /** Whether triangle [t] is further than [radius] from [p] along any axis, which most are. */
  private fun apart(p: V3, t: Int, radius: Float): Boolean {
    val a = corner(t, 0)
    val b = corner(t, 1)
    val c = corner(t, 2)
    fun beyond(at: Float, k: Int): Boolean {
      val low = min(positions[a + k], min(positions[b + k], positions[c + k]))
      val high = max(positions[a + k], max(positions[b + k], positions[c + k]))
      return at < low - radius || at > high + radius
    }
    return beyond(p.x, 0) || beyond(p.y, 1) || beyond(p.z, 2)
  }

  private fun at(i: Int) = V3(positions[i], positions[i + 1], positions[i + 2])

  /** The point of triangle [t] nearest to [p]. */
  private fun nearest(p: V3, t: Int): V3 {
    val a = at(corner(t, 0))
    val b = at(corner(t, 1))
    val c = at(corner(t, 2))
    val n = (b - a).cross(c - a)
    val size = n.dot(n)
    if (size > 1e-14f) {
      val flat = p - n * ((p - a).dot(n) / size)
      if ((b - a).cross(flat - a).dot(n) >= 0 && (c - b).cross(flat - b).dot(n) >= 0 && (a - c).cross(flat - c).dot(n) >= 0) return flat
    }
    fun edge(from: V3, to: V3): V3 {
      val way = to - from
      return from + way * ((p - from).dot(way) / max(way.dot(way), 1e-12f)).coerceIn(0f, 1f)
    }
    var best = edge(a, b)
    for (other in listOf(edge(b, c), edge(c, a))) if ((p - other).length() < (p - best).length()) best = other
    return best
  }

  private fun corner(t: Int, k: Int) = indices[t + k] * 3

  private fun normal(t: Int, way: V3): V3 {
    val a = corner(t, 0)
    val b = corner(t, 1)
    val c = corner(t, 2)
    val ab = V3(positions[b] - positions[a], positions[b + 1] - positions[a + 1], positions[b + 2] - positions[a + 2])
    val ac = V3(positions[c] - positions[a], positions[c + 1] - positions[a + 1], positions[c + 2] - positions[a + 2])
    val n = ab.cross(ac).normalized()
    return if (n.dot(way) > 0) n * -1f else n
  }

  /** How far along [way] it meets triangle [t] (from 0 to 1), or null. Both sides count. */
  private fun cross(from: V3, way: V3, t: Int): Float? {
    val a = corner(t, 0)
    val b = corner(t, 1)
    val c = corner(t, 2)
    val e1x = positions[b] - positions[a]
    val e1y = positions[b + 1] - positions[a + 1]
    val e1z = positions[b + 2] - positions[a + 2]
    val e2x = positions[c] - positions[a]
    val e2y = positions[c + 1] - positions[a + 1]
    val e2z = positions[c + 2] - positions[a + 2]
    val px = way.y * e2z - way.z * e2y
    val py = way.z * e2x - way.x * e2z
    val pz = way.x * e2y - way.y * e2x
    val det = e1x * px + e1y * py + e1z * pz
    if (abs(det) < 1e-10f) return null
    val inv = 1 / det
    val tx = from.x - positions[a]
    val ty = from.y - positions[a + 1]
    val tz = from.z - positions[a + 2]
    val u = (tx * px + ty * py + tz * pz) * inv
    if (u < 0 || u > 1) return null
    val qx = ty * e1z - tz * e1y
    val qy = tz * e1x - tx * e1z
    val qz = tx * e1y - ty * e1x
    val v = (way.x * qx + way.y * qy + way.z * qz) * inv
    if (v < 0 || u + v > 1) return null
    val along = (e2x * qx + e2y * qy + e2z * qz) * inv
    return along.takeIf { it in 0f..1f }
  }

  private class Ints {
    var data = IntArray(16)
    var size = 0

    fun add(value: Int) {
      if (size == data.size) data = data.copyOf(size * 2)
      data[size++] = value
    }
  }

  companion object {
    private const val REACH = 60f
  }
}

/** Where the path from [from] to [to] meets the front of the film, or null. */
fun ScreenPlacement.hit(from: V3, to: V3): Contact? {
  if (yaw != 0f || pitch != 0f) {
    // Moved by the viewer, where it floats: met as if it were straight ahead, and turned back.
    val centre = V3(x, y, z)
    fun straight(p: V3) = CinemaLayout.turn(CinemaLayout.turn(p - centre, -yaw, 0f), 0f, -pitch)
    val met = copy(x = 0f, y = 0f, z = 0f, yaw = 0f, pitch = 0f).hit(straight(from), straight(to)) ?: return null
    return Contact(centre + CinemaLayout.turn(met.point, yaw, pitch), CinemaLayout.turn(met.normal, yaw, pitch), met.along)
  }
  val way = to - from
  val radius = radius
  if (radius == null) {
    // Flat, facing the viewer at z.
    if (from.z > z || to.z < z || way.z <= 0f) return null
    val along = (z - from.z) / way.z
    val point = from + way * along
    if (abs(point.x - x) > width / 2 || abs(point.y - y) > height / 2) return null
    return Contact(point, V3(0f, 0f, -1f), along)
  }
  // Curved round a vertical axis behind the viewer, so it is met from the inside on the way out.
  val cx = x
  val cz = z - radius
  val ox = from.x - cx
  val oz = from.z - cz
  val a = way.x * way.x + way.z * way.z
  if (a < 1e-9f) return null
  val b = 2 * (ox * way.x + oz * way.z)
  val c = ox * ox + oz * oz - radius * radius
  if (c > 0f) return null // Already beyond it.
  val along = (-b + sqrt(max(0f, b * b - 4 * a * c))) / (2 * a)
  if (along !in 0f..1f) return null
  val point = from + way * along
  val angle = atan2(point.x - cx, point.z - cz)
  if (abs(angle) * radius > width / 2 || abs(point.y - y) > height / 2) return null
  return Contact(point, V3(cx - point.x, 0f, cz - point.z).normalized(), along)
}

/**
 * A hand, as it is this frame. A tracked hand with no controller in it is [bare]: it shakes more,
 * so it reaches a little further. [tracked]: its fingers are only seen by the headset's cameras,
 * which notice them open late and lose sight of them at times.
 */
class Hand(
    val id: Int,
    val at: V3,
    val grip: Boolean,
    val bare: Boolean = false,
    val tracked: Boolean = false,
    /** Things in the air bounce off it. (A mouse's hand isn't really anywhere: it hits what it clicks.) */
    val solid: Boolean = true,
    /** Its fingers begin to come off what it holds, though the headset still takes it for closed (see [LetGo]). */
    val loosens: Boolean = false,
    /** How it is held, for friends in a room to see, where that is known. */
    val pose: HandPose? = null,
    val spray: Boolean = false,
) {
  fun posed(pose: HandPose?) = Hand(id, at, grip, bare, tracked, solid, loosens, pose, spray)
}

/**
 * Something let go of: what it is, where, and how fast it went. Everyone in a room knows it by this, so [was] tells which
 * one a hand hit, and now flies like this instead; and one that is [gone] was taken in someone's hand.
 */
class Thrown(val kind: Snack, val at: V3, val velocity: V3, val was: Thrown? = null, val gone: Boolean = false) {
  fun same(other: Thrown?) = other != null && alike(at, other.at) && alike(velocity, other.velocity)

  /** Two people hit it at the same moment: whose hit counts, the same for everyone. */
  fun beats(other: Thrown?) = other == null || score() > other.score()

  private fun score() = ((velocity.x * 31 + velocity.y) * 31 + velocity.z) * 31 + at.x

  private fun alike(a: V3, b: V3) = a.x == b.x && a.y == b.y && a.z == b.z
}

/**
 * Tomatoes, popcorn and what else the Items menu has ([Items]): picked up with the grip button, or put in a hand by the
 * menu ([give]), and thrown by letting go. How each flies and lands is its [Motion]: some leave a mark on what they hit
 * hard, others bounce and settle. Nothing here ever touches the film.
 */
class Snacks(private val random: Random = Random(11)) {
  private class Piece(val kind: Snack, var at: V3) {
    var velocity = V3(0f, 0f, 0f)
    var angles = V3(random(360f), random(360f), random(360f))
    var spin = V3(0f, 0f, 0f)
    /** The hand holding it, and where in that hand. */
    var hand: Int? = null
    var grip = V3(0f, 0f, 0f)
    var still = 0f
    var age = 0f
    var resting = false
    /** For a splat: the way it faces, and how big it is. */
    var facing = V3(0f, 0f, -1f)
    var size = 1f
    /** Where it was let go, which a splat on the far-off film is made bigger for. */
    var thrownFrom = V3(0f, 0f, 0f)
    /** Thrown by someone else in the room. */
    var remote = false
    /** What the room knows it by, and knew it by before the last hit. Null for one the room hasn't seen fly. */
    var origin: Thrown? = null
    var before: Thrown? = null
    /** When a hand last hit it or let go of it, and when the room was last told. */
    var struck = -1f
    var told = -1f
    val motion = Motion.of(kind)
    /** For a mark: on the film, which can move or go away. */
    var onScreen = false
    /** Which way it curves or sways, the same for everyone who sees it thrown. */
    var sway = 0f
    var nextSpray = 0f
    /** For clothing: how it hangs and folds. */
    var cloth: Cloth? = null

    companion object {
      private val angleRandom = Random(3)

      fun random(range: Float) = angleRandom.nextFloat() * range
    }
  }

  private val pieces = ArrayList<Piece>()
  private val gripping = HashMap<Int, Boolean>()
  private val trails = HashMap<Int, ArrayDeque<Pair<Float, V3>>>()
  private var time = 0f
  /** Hands without a controller, which are seen late and lose their way more. */
  private val tracked = HashSet<Int>()
  /** Since when such a hand has been open, or out of sight, while it still holds on. */
  private val opened = HashMap<Int, Float>()
  private val lost = HashMap<Int, Float>()
  /** When each hand last closed on something. */
  private val grabbed = HashMap<Int, Float>()

  /** Hands the menu put something in that haven't closed on it yet, and how long each has been open since, in seconds. */
  private val given = HashMap<Int, Float>()
  /** Since when such a hand is out of sight. What it holds is too, until it is back. */
  private val hidden = HashMap<Int, Float>()

  /** How fast the last thing let go of here went, in metres a second. */
  var lastThrow = 0f
    private set

  /** What a hand here threw last, rather than only put down. */
  var lastThrown: Snack? = null
    private set

  /** Whether anything looks different from when [figures] was last made. */
  private var changed = true

  /** The way the viewer looks, which throws are helped towards. */
  var look: V3? = null

  /** The basket and the tub, beside the viewer. Null where there are none. */
  var tray: Pair<Shown, Shown>? = null
    set(value) {
      if (value !== field) changed = true
      field = value
    }

  /** The surfaces things land on. Null until the place is ready, and while it is, nothing flies. */
  var collider: Collider? = null

  /** How high the floor is where there is nothing else to land on: in the voids, and the viewer's own room. */
  var floor: Float? = null

  /** The film, which tomatoes splat on. */
  var screen: ScreenPlacement? = null
    set(value) {
      if (value != field && pieces.removeAll { it.onScreen }) changed = true // They would hang in the air.
      field = value
    }

  /** Whether things can fly here now. */
  private val ready
    get() = on && (collider != null || floor != null)

  private var on = true
  private var cinema: CinemaSettings? = null

  /**
   * Once a frame, before [step]: the place as it is now, the same in every version. [shows]: the place itself is seen,
   * rather than a 180 or 360 degree film or just the film.
   */
  fun arrange(settings: CinemaSettings, shows: Boolean, collider: Collider?, screen: ScreenPlacement?) {
    val old = cinema
    val moved = old == null || old.environment != settings.environment
    if (moved || (old!!.snacks && !settings.snacks)) clear()
    // Whatever was held stays where it was.
    if (moved || old!!.chair != settings.chair || old.seat != settings.seat) drop()
    val placed = Venue.of(settings.environment) != null
    if (settings !== old || (tray != null) != (shows && settings.snacks && placed)) {
      tray = if (shows && settings.snacks && placed) tray(settings) else null
    }
    if (on != shows) changed = true
    on = shows
    cinema = settings
    this.collider = collider
    floor = if (settings.environment.hasScenery) null else CinemaLayout.floor(settings).y
    this.screen = screen
  }

  /** Told about everything thrown here, so others in the room see it fly. */
  var onThrow: ((List<Thrown>) -> Unit)? = null

  /** Throws what someone else threw. */
  fun launch(thrown: List<Thrown>) {
    if (!ready || cinema?.snacks == false) return
    for (t in thrown) {
      if (t.gone) {
        if (pieces.removeAll { it.hand == null && t.same(it.origin) }) changed = true
        continue
      }
      if (!Items.throwable(t.kind)) continue
      val was = t.was
      if (was != null) {
        val hit = pieces.find { it.kind == t.kind && was.same(it.origin) }
        // Hit here as well, before this was heard.
        val both = if (hit == null) pieces.find { it.kind == t.kind && was.same(it.before) } else null
        if (hit?.hand != null || (both != null && (both.hand != null || !t.beats(both.origin)))) continue
        val piece = hit ?: both
        if (piece != null) {
          piece.before = was
          piece.origin = t
          send(piece, t.at, t.velocity)
          continue
        }
      }
      val piece = add(t.kind, t.at)
      piece.remote = true
      piece.origin = t
      piece.thrownFrom = t.at
      set(piece, t.velocity, t.velocity.length() > 1f)
    }
  }

  // ---- Hitting what is in the air ----

  /** Something that lies or flies goes off again from [at] at [velocity]. */
  private fun send(piece: Piece, at: V3, velocity: V3) {
    changed = true
    piece.cloth?.shift(at - piece.at, collider)
    piece.at = at
    piece.thrownFrom = at
    piece.resting = false
    piece.still = 0f
    piece.age = 0f
    piece.struck = time
    set(piece, velocity, velocity.length() > 2.5f)
  }

  /** The same, by a hand here, which the room hears about. */
  private fun strike(piece: Piece, at: V3, velocity: V3) {
    send(piece, at, velocity)
    val was = piece.origin
    val now = Thrown(piece.kind, at, velocity, was)
    piece.before = was
    piece.origin = now
    piece.told = time
    onThrow?.invoke(listOf(now))
  }

  private fun hittable(piece: Piece) =
      piece.hand == null && piece.motion.handful == 1 && !piece.kind.isMark && piece.kind != Snack.Drop && piece.kind != Snack.CreamPuff

  /** How far from its middle a hand meets it: flat things are met at about their edge. */
  private fun girth(kind: Snack) = max(kind.radius, Items.reach(kind) * 0.7f)

  /** Bats away what [hand], or what it holds, runs into. */
  private fun hit(hand: Hand, dt: Float) {
    val trail = trails[hand.id] ?: return
    if (!hand.solid || trail.size < 3) return
    val (since, from) = trail[trail.size - 2]
    if (time - since > 0.1f) return // Only just seen again, maybe somewhere else.
    var way: V3? = null
    var size = 0f
    for (i in pieces.indices) {
      val piece = pieces[i]
      if (!hittable(piece) || time - piece.struck < AGAIN) continue
      val start = piece.at - from
      if (start.length() > 1.5f) continue
      val v = way ?: velocity(trail, span = 0.05f).also {
        way = it
        size = holding(hand.id)?.let { held -> max(PALM, girth(held) * 0.8f) } ?: PALM
      }
      val swing = v.length()
      // A hand that reaches for something lying there doesn't push it away.
      if (piece.resting && swing < 1.2f) continue
      val reach = size + girth(piece.kind)
      // Both move during the frame: where they first touch.
      val path = piece.velocity * dt - (hand.at - from)
      val met = meets(start, path, reach) ?: continue
      val apart = start + path * met
      val n = if (apart.length() > 1e-3f) apart.normalized() else V3(0f, 1f, 0f)
      val into = (piece.velocity - v).dot(n)
      if (into > -0.05f) continue
      var out = piece.velocity - n * (into * (1 + max(0.3f, piece.motion.bounce)))
      // It goes where the hand swings, more than where it happened to be touched.
      val fast = out.length()
      if (swing > 0.8f && fast > 0.1f) {
        val turned = out * (0.6f / fast) + v * (0.4f / swing)
        if (turned.length() > 0.1f) out = turned.normalized() * fast
      }
      if (fast > MAX_HIT) out = out * (MAX_HIT / fast)
      val clear = hand.at + n * (reach * 1.02f)
      val at = if (collider?.hit(piece.at, clear) == null) clear else piece.at
      if (into < -0.6f || time - piece.told > 0.5f) strike(piece, at, out)
      else {
        // It only lies on the hand, more or less: nothing to tell every time.
        changed = true
        piece.cloth?.let {
          it.shift(at - piece.at, collider)
          it.send(out, V3(0f, 0f, 0f))
        }
        piece.at = at
        piece.velocity = out
        piece.resting = false
        piece.age = 0f
      }
    }
  }

  /** How far along [path], from 0 to 1, something at [start] comes within [reach], or null when it doesn't. */
  private fun meets(start: V3, path: V3, reach: Float): Float? {
    val c = start.dot(start) - reach * reach
    if (c <= 0f) return 0f
    val a = path.dot(path)
    val b = start.dot(path)
    if (a < 1e-9f || b >= 0f) return null
    val root = b * b - a * c
    if (root < 0f) return null
    return ((-b - sqrt(root)) / a).takeIf { it <= 1f }
  }

  /** What a pointer from [from] along [way] is on, of all that can be hit. */
  private fun pointed(from: V3, way: V3): Piece? {
    if (!ready) return null
    var best: Piece? = null
    var nearest = POINT_FAR
    for (i in pieces.indices) {
      val piece = pieces[i]
      if (!hittable(piece) || time - piece.struck < AGAIN) continue
      val along = (piece.at - from).dot(way)
      if (along < 0.2f || along > nearest) continue
      // Easier to hit in the air, when it is small and moving.
      val loose = girth(piece.kind) + if (piece.resting) 0f else 0.02f + along * 0.012f
      if ((from + way * along - piece.at).length() > loose) continue
      if (collider?.hit(from, from + way * (along - girth(piece.kind)).coerceAtLeast(0f)) != null) continue
      best = piece
      nearest = along
    }
    return best
  }

  /** Whether a click there would hit something: see [tap]. */
  fun canTap(from: V3, way: V3) = pointed(from, way) != null

  /** A mouse clicks on something, which knocks it up into the air, and to the side away from where it was clicked. */
  fun tap(from: V3, way: V3): Boolean {
    val piece = pointed(from, way) ?: return false
    val motion = piece.motion
    if (motion.glides) {
      strike(piece, piece.at, V3(way.x, 0f, way.z).normalized() * 6f + V3(0f, 1.5f, 0f))
      return true
    }
    val up = sqrt(2 * 9.8f * motion.gravity * RISE) * (1 + motion.drag * 1.5f)
    val off = piece.at - (from + way * (piece.at - from).dot(way))
    val side = V3(off.x, 0f, off.z) * (1 / girth(piece.kind))
    val push = V3(way.x, 0f, way.z) * 0.25f + side * (0.6f / max(1f, side.length()))
    strike(piece, piece.at, push * (up * 0.5f) + V3(0f, up, 0f))
    return true
  }

  /** Sends [piece] off at [velocity], spinning unless it was only dropped. */
  private fun set(piece: Piece, velocity: V3, hard: Boolean) {
    piece.onScreen = false
    piece.velocity = velocity
    piece.spin = V3(spread(500f), spread(500f), spread(500f)) * if (hard) 1f else 0.2f
    // From where it starts, which everyone in a room is told, so that it curves the same for all.
    piece.sway = sin((piece.at.x + piece.at.y * 3 + velocity.x * 5 + velocity.z) * 40)
    if (piece.motion.glides) piece.spin = V3(0f, 0f, 0f)
    piece.cloth?.send(piece.velocity, piece.spin)
  }

  /**
   * Puts [kind] from the menu in [hand]. It stays there, however open the hand, until it grips and lets go, or a bare hand
   * swings as if to throw.
   */
  fun give(kind: Snack, hand: Hand) {
    if (!ready) return
    takeAway(hand.id)
    val motion = Motion.of(kind)
    repeat(motion.handful) {
      // (Something big lies on the hand, not round it.)
      val offset =
          if (motion.handful == 1) V3(0f, if (kind.radius > 0.045f) kind.radius * 0.7f else 0f, 0f)
          else V3(spread(0.03f), spread(0.02f), spread(0.03f))
      val piece = add(kind, hand.at + offset)
      // Side on, so that something long shows what it is.
      piece.angles = V3(0f, (look?.let { atan2(it.x, it.z) / DEGREES } ?: 0f) + 65f, 0f)
      piece.cloth?.hang(hand.at + offset, piece.angles.y - 65f)
      hold(piece, hand, offset)
    }
    given[hand.id] = 0f
    grabbed[hand.id] = time
  }

  /** Whether hand [id] has something from the menu that it hasn't closed on yet. */
  fun waits(id: Int) = given.containsKey(id)

  /** Whether any hand of the viewer's has something, or is about to: also one that is out of sight now. */
  val carries
    get() = given.isNotEmpty() || pieces.any { it.hand != null }

  /** What hand [id] holds is gone, unthrown. */
  fun takeAway(id: Int) {
    if (pieces.removeAll { it.hand == id }) changed = true
    given.remove(id)
    hidden.remove(id)
  }

  /** Whether a bare hand that closes at [at] takes hold of something, or has done already, rather than pointing. */
  fun takes(id: Int, at: V3) = waits(id) || gripping(id) || canGrab(at, bare = true)

  /** What hand [id] holds, if anything. */
  fun holding(id: Int): Snack? =
      pieces.firstOrNull { it.hand == id && it.kind == Snack.Tomato }?.kind
          ?: pieces.firstOrNull { it.hand == id }?.kind

  val isEmpty
    get() = pieces.isEmpty()

  fun clear() {
    changed = true
    pieces.clear()
    given.clear()
    hidden.clear()
  }

  /** Lets go of everything held, without throwing it. (What the menu put in a hand goes along with it.) */
  fun drop() {
    changed = true
    for (piece in pieces) if (piece.hand?.let(::waits) != true) piece.hand = null
  }

  /** Moves everything on by [seconds], with the hands as they are now. */
  fun step(hands: List<Hand>, seconds: Float) {
    val dt = seconds.coerceIn(0f, 0.05f)
    time += dt
    for (hand in hands) handle(hand, dt)
    for (hand in hands) if (hand.spray) {
      val can = pieces.find { it.hand == hand.id && it.kind == Snack.CreamCan } ?: continue
      if (time < can.nextSpray) continue
      can.nextSpray = time + 0.065f
      val aim = (hand.pose?.forward ?: look ?: V3(0f, 0f, 1f)).normalized()
      val puff = add(Snack.CreamPuff, can.at + aim * 0.112f)
      puff.thrownFrom = can.at
      puff.velocity = aim * 7f + V3(spread(0.23f), 0.35f + spread(0.2f), spread(0.23f))
    }
    if (given.isNotEmpty()) keepHidden(hands)
    // A hand that goes out of sight mid-throw, as tracked hands do, throws at the speed it last had.
    // It gets a moment to come back first: hands are often lost behind the head as they wind up.
    for (id in gripping.keys.toList()) {
      if (hands.any { it.id == id } || waits(id)) continue
      if (id in tracked && holding(id) != null && time - lost.getOrPut(id) { time } < LOST) continue
      lost.remove(id)
      opened.remove(id)
      var v = trails[id]?.let { throwing(id, it) } ?: V3(0f, 0f, 0f)
      // Never seen again after winding up, so not on its way down: it was thrown where the viewer looks.
      val ahead = ahead()
      if (id in tracked && ahead != null && v.length() > 1.2f && v.dot(ahead) < 0f && v.y > -0.3f * v.length()) {
        v = ahead * max(v.length(), REAL_THROW + 1f)
      }
      release(id, v, aims = true)
    }
    if (ready) for (hand in hands) hit(hand, dt)
    // One step a frame on the headset: paths are checked from end to end, so nothing slips through.
    val steps = max(1, (dt / 0.015f).toInt())
    repeat(steps) { move(dt / steps) }
    age(dt)
  }

  /** A hand with something from the menu that isn't seen takes it out of sight, and after a while away. */
  private fun keepHidden(hands: List<Hand>) {
    for (id in given.keys.toList()) {
      if (hands.any { it.id == id }) {
        if (hidden.remove(id) != null) changed = true
      } else if (time - hidden.getOrPut(id) { changed = true; time } > AWAY) takeAway(id)
    }
  }

  private fun handle(hand: Hand, dt: Float) {
    lost.remove(hand.id)
    if (hand.tracked) tracked += hand.id else tracked -= hand.id
    val trail = trails.getOrPut(hand.id) { ArrayDeque() }
    // (What was given is only thrown by a swing seen from its start.)
    if (waits(hand.id) && trail.isNotEmpty() && time - trail.last().first > UNSEEN) grabbed[hand.id] = time
    trail.addLast(time to hand.at)
    while (trail.size > 2 && time - trail.first().first > MEMORY) trail.removeFirst()
    var was = gripping[hand.id] ?: false
    val open = given[hand.id]
    var grips = hand.grip
    if (open != null) {
      // The press that chose it doesn't take hold as well, nor one so soon that it is the same one flickering.
      was = false
      if (open < SETTLED) {
        given[hand.id] = if (grips) 0f else open + dt
        grips = false
      }
      gripping[hand.id] = false
    }
    if (open != null && !grips && hand.tracked && time - (grabbed[hand.id] ?: 0f) > SETTLED && swung(hand.id, trail, OPEN_SWING) && !jumped(trail)) {
      // Whoever swings like that throws, whether or not the headset saw the fingers close first.
      given.remove(hand.id)
      release(hand.id, throwing(hand.id, trail), aims = true)
      gripping[hand.id] = hand.grip // Nothing new is picked up until it opens.
    } else if (grips) {
      opened.remove(hand.id)
      gripping[hand.id] = true
      if (!was) {
        grabbed[hand.id] = time
        if (given.remove(hand.id) == null) grab(hand)
      } else if (hand.tracked && holding(hand.id) != null && (swung(hand.id, trail, SWING) || (hand.loosens && swings(hand.id, trail)))) {
        // Fingers are seen to open well after they do, so a swing that is over has thrown, and so has one in which they
        // only begin to.
        release(hand.id, throwing(hand.id, trail), aims = true)
        gripping[hand.id] = true // Nothing new is picked up until it opens.
      }
    } else if (was) {
      // A moving hand can seem to open for a frame: only one that stays open lets go.
      val since = opened.getOrPut(hand.id) { time }
      if (!hand.tracked || time - since >= OPEN) {
        release(hand.id, throwing(hand.id, trail), aims = true)
        gripping[hand.id] = false
      }
    }
    for (i in pieces.indices) {
      val piece = pieces[i]
      if (piece.hand != hand.id) continue
      changed = true
      piece.at = hand.at + piece.grip
      piece.resting = false
      piece.still = 0f
      val look = look
      if (piece.kind == Snack.CreamCan) {
        val aim = (hand.pose?.forward ?: look ?: V3(0f, 0f, 1f)).normalized()
        piece.angles = V3(asin(aim.y.coerceIn(-1f, 1f)) / DEGREES, atan2(aim.x, aim.z) / DEGREES, 0f)
        continue
      }
      if (piece.motion.posed && look != null) piece.angles = V3(0f, atan2(look.x, look.z) / DEGREES, 0f)
    }
  }

  /** The way the viewer looks along the ground, or null when that isn't known. */
  private fun ahead(): V3? = look?.let { V3(it.x, 0f, it.z) }?.takeIf { it.length() > 0.05f }?.normalized()

  /** How fast the hand went over the [span] seconds up to sample [end] of its [trail]. */
  private fun velocity(trail: ArrayDeque<Pair<Float, V3>>, end: Int = trail.size - 1, span: Float = 0.09f): V3 {
    if (end < 1) return V3(0f, 0f, 0f)
    val (t1, p1) = trail[end]
    var start = end - 1
    while (start > 0 && t1 - trail[start - 1].first <= span) start--
    val (t0, p0) = trail[start]
    val dt = t1 - t0
    if (dt < 0.02f) return V3(0f, 0f, 0f)
    // Faster than anyone throws is a jump in tracking, not a throw.
    val v = (p1 - p0) * (1 / dt)
    return if (v.length() > MAX_THROW) v * (MAX_THROW / v.length()) else v
  }

  /** The fastest the hand went towards where the viewer looks, in the moments just past. */
  private fun peak(id: Int, trail: ArrayDeque<Pair<Float, V3>>, ahead: V3): V3 {
    // Reaching for something isn't part of the throw that follows.
    val since = (grabbed[id] ?: 0f) + 0.07f
    return (1 until trail.size)
        .filter { trail[it].first > since }
        .map { velocity(trail, it, 0.07f) }
        .maxByOrNull { it.dot(ahead) } ?: V3(0f, 0f, 0f)
  }

  /**
   * The speed a throw leaves at. People let go late, when the hand already swings down or comes
   * back, so a swing forwards just before counts rather than that.
   */
  private fun throwing(id: Int, trail: ArrayDeque<Pair<Float, V3>>): V3 {
    val now = velocity(trail)
    val ahead = ahead() ?: return now
    val best = peak(id, trail, ahead)
    val forward = best.dot(ahead)
    return if (forward > 1f && now.dot(ahead) < forward * 0.8f) best else now
  }

  /** Whether the hand is in the middle of a throw, or just was: forwards, or any way fast. */
  private fun swings(id: Int, trail: ArrayDeque<Pair<Float, V3>>): Boolean {
    if (time - (grabbed[id] ?: 0f) < SETTLED) return false
    val ahead = ahead()
    return (ahead != null && peak(id, trail, ahead).dot(ahead) > LOOSE_SWING) || (velocity(trail).let { it.length() > SWING && (ahead == null || it.dot(ahead) > -0.3f * it.length()) })
  }

  /** Whether the hand got where it is in one leap, as when the headset loses it for a moment, rather than by moving. */
  private fun jumped(trail: ArrayDeque<Pair<Float, V3>>): Boolean {
    val steps = (1 until trail.size).map { (trail[it].second - trail[it - 1].second).length() }
    return (steps.maxOrNull() ?: 0f) > 0.5f * steps.sum()
  }

  /** Whether the hand has swung forwards at more than [least], as if to throw, and is slowing down again. */
  private fun swung(id: Int, trail: ArrayDeque<Pair<Float, V3>>, least: Float): Boolean {
    val ahead = ahead() ?: return false
    val best = peak(id, trail, ahead).dot(ahead)
    return best > least && velocity(trail, span = 0.05f).dot(ahead) < best * 0.7f
  }

  /** Turns a throw that is roughly forwards some of the way to where the viewer looks, and helps it get there. */
  private fun aimed(v: V3, kind: Snack, from: V3): V3 {
    val look = look?.normalized() ?: return v
    val ahead = ahead() ?: return v
    val speed = v.length()
    val along = V3(v.x, 0f, v.z)
    if (speed < 1.2f || along.dot(ahead) < along.length() * 0.3f) return v
    val way = (along.normalized() + ahead).normalized()
    val motion = Motion.of(kind)
    val aim = asin(look.y.coerceIn(-1f, 1f)) + 8 * DEGREES // Things fall on the way.
    var rise = max((atan2(v.y, along.length()) + aim) / 2, aim - 12 * DEGREES)
    var fast = speed * if (kind == Snack.Popcorn) 1.15f else 1.3f
    if (motion.glides) {
      // A wing needs little help, and stalls when it is thrown at the ceiling.
      rise = (aim - 4 * DEGREES).coerceIn(-0.6f, 0.5f)
      fast = fast.coerceIn(5f, motion.fastest)
    }
    // Arms are weaker than cinemas are long: a real throw at the film gets the speed to reach it.
    val spot = if (speed > REAL_THROW && motion.reaches) screen?.hit(from, from + look * 60f)?.point else null
    if (spot != null) {
      val far = V3(spot.x - from.x, 0f, spot.z - from.z).length()
      val high = spot.y - from.y
      rise = rise.coerceIn(atan2(high, far) + 6 * DEGREES, atan2(high, far) + 25 * DEGREES)
      fast = max(fast, min(speedTo(kind, far, high, rise), speed * if (motion.drag > 0.05f) 6f else 4f))
    }
    return way * (cos(rise) * fast) + V3(0f, sin(rise) * fast, 0f)
  }

  /** Whether a hand at [at] would pick something up if it closed now. */
  fun canGrab(at: V3, bare: Boolean): Boolean {
    if (!ready) return false
    val more = if (bare) BARE else 1f
    for (i in pieces.indices) if (within(pieces[i], at, more)) return true
    val (basket, tub) = tray ?: return false
    return (at - top(basket)).length() < TRAY_REACH * more || (at - top(tub)).length() < TRAY_REACH * more
  }

  private fun within(piece: Piece, at: V3, more: Float) =
      loose(piece) && (piece.at - at).length() < REACH * more + max(0f, piece.kind.radius - 0.045f)

  /** Whether [id] is holding on, even with nothing in it. */
  fun gripping(id: Int) = gripping[id] == true

  /** (A handful is only for whoever threw it: a friend's popcorn stays theirs.) */
  private fun loose(piece: Piece) = piece.hand == null && (!piece.remote || piece.motion.handful == 1) && !piece.kind.isMark && piece.kind != Snack.Drop && piece.kind != Snack.CreamPuff

  private fun grab(hand: Hand) {
    if (!ready) return
    val more = if (hand.bare) BARE else 1f
    // Something already lying there comes first, then the tray.
    val near = pieces.filter { within(it, hand.at, more) }
    val one = near.filter { it.motion.handful == 1 }.minByOrNull { (it.at - hand.at).length() }
    val (basket, tub) = tray ?: (null to null)
    when {
      one != null -> {
        // The others don't go on seeing it where it was.
        one.origin?.let { onThrow?.invoke(listOf(Thrown(one.kind, it.at, it.velocity, gone = true))) }
        one.origin = null
        one.before = null
        one.remote = false
        hold(one, hand, V3(0f, 0f, 0f))
      }
      near.isNotEmpty() -> near.take(HANDFUL).forEach { hold(it, hand, it.at - hand.at) }
      basket != null && (hand.at - top(basket)).length() < TRAY_REACH * more -> {
        hold(add(Snack.Tomato, hand.at), hand, V3(0f, 0f, 0f))
      }
      tub != null && (hand.at - top(tub)).length() < TRAY_REACH * more -> {
        repeat(HANDFUL) {
          val offset = V3(spread(0.03f), spread(0.02f), spread(0.03f))
          hold(add(Snack.Popcorn, hand.at + offset), hand, offset)
        }
      }
    }
  }

  /** Where a hand reaches into the basket and the tub, or nothing where there are none. */
  fun reachSpots(): List<V3> = tray?.toList()?.map(::top) ?: emptyList()

  private fun top(item: Shown) = item.at + V3(0f, 0.08f, 0f)

  private fun spread(by: Float) = (random.nextFloat() * 2 - 1) * by

  private fun hold(piece: Piece, hand: Hand, offset: V3) {
    piece.onScreen = false
    piece.hand = hand.id
    piece.grip = offset
    piece.resting = false
    piece.age = 0f
  }

  private fun add(kind: Snack, at: V3): Piece {
    val piece = Piece(kind, at)
    if (piece.motion.cloth) {
      var slot = 0
      while (pieces.any { it.kind == kind && it.cloth?.slot == slot }) slot++
      piece.cloth = Cloth(kind, slot).also {
        val turned = Shown(kind, at, piece.angles.y, piece.angles.x, piece.angles.z)
        it.spread(at, turned.turn(V3(1f, 0f, 0f)), turned.turn(V3(0f, 0f, 1f)))
      }
    }
    pieces += piece
    trim(kind)
    return piece
  }

  /** Too many slow the headset down, so the oldest go first: of their own kind, and then of all. */
  private fun trim(kind: Snack) {
    changed = true
    val marks = kind.isMark
    var same = 0
    var all = 0
    for (i in pieces.indices) {
      val piece = pieces[i]
      if (piece.hand != null) continue
      all++
      if (if (marks) piece.kind.isMark else piece.kind == kind) same++
    }
    val limit = if (marks) MAX_SPLATS else Motion.of(kind).most
    repeat(same - limit) { removeOldest { if (marks) it.isMark else it == kind } }
    repeat(all - max(0, same - limit) - MAX_ALL) { removeOldest { true } }
  }

  private inline fun removeOldest(which: (Snack) -> Boolean) {
    var oldest = -1
    for (i in pieces.indices) {
      if (pieces[i].hand == null && which(pieces[i].kind) && (oldest < 0 || pieces[i].age > pieces[oldest].age)) oldest = i
    }
    if (oldest >= 0) pieces.removeAt(oldest)
  }

  /**
   * Lets go of what hand [id] holds at [velocity], for a mouse, which aims rather than swings. The
   * flick a hand would add is taken off, so things leave at [velocity].
   */
  fun fling(id: Int, velocity: V3) {
    val boost = holding(id)?.let { Motion.of(it).boost } ?: 1f
    given.remove(id)
    release(id, velocity * (1 / boost))
  }

  /** [aims]: a hand threw it, which gets some help. */
  private fun release(id: Int, velocity: V3, aims: Boolean = false) {
    gripping.remove(id)
    val thrown = ArrayList<Thrown>()
    for (piece in pieces) if (piece.hand == id) {
      piece.hand = null
      piece.cloth?.let {
        // It hung from the hand, and flies about its middle.
        it.clear(piece.at, collider)
        piece.at = it.middle()
      }
      piece.thrownFrom = piece.at
      // A flick sends things further than the hand alone would.
      val boost = piece.motion.boost
      val scatter = velocity.length() * piece.motion.scatter
      val v = if (aims) aimed(velocity * boost, piece.kind, piece.at) else velocity * boost
      set(piece, v + V3(spread(scatter), spread(scatter), spread(scatter)), velocity.length() > 1f)
      piece.struck = time + LEAVES // (It is still in that hand for a moment.)
      piece.told = time
      thrown += Thrown(piece.kind, piece.at, piece.velocity).also { piece.origin = it }
    }
    if (thrown.isEmpty()) return
    lastThrow = velocity.length()
    if (lastThrow > 1f) lastThrown = thrown[0].kind
    onThrow?.invoke(thrown)
    trim(thrown[0].kind)
  }

  private fun move(dt: Float) {
    if (!ready) return
    var broken: ArrayList<Piece>? = null
    for (i in pieces.indices) {
      val piece = pieces[i]
      val cloth = piece.cloth
      if (cloth != null) {
        if (!piece.resting) drape(piece, cloth, dt)
        continue
      }
      if (piece.hand != null || piece.resting || piece.kind.isMark) continue
      changed = true
      val motion = piece.motion
      if (motion.rolls) {
        roll(piece, dt)
        continue
      }
      // Worked out so that it slows things down however fast they go, and never flips them round.
      var next = flown(piece, dt)
      val from = piece.at
      var to = from + next * dt
      val ahead = to + next.normalized() * piece.kind.radius
      val hitScreen = screen?.hit(from, ahead)
      val hitRoom = collider.let { if (it != null) it.hit(from, ahead) else hitFloor(from, ahead) }
      val contact = if (hitRoom == null || (hitScreen != null && hitScreen.along <= hitRoom.along)) hitScreen else hitRoom
      if (contact != null) {
        val n = contact.normal
        val into = -next.dot(n)
        if (piece.kind == Snack.SuctionDildo) {
          piece.onScreen = contact === hitScreen
          piece.at = contact.point + n * 0.106f
          piece.angles = V3(asin(n.y.coerceIn(-1f, 1f)) / DEGREES, atan2(n.x, n.z) / DEGREES, 0f)
          piece.velocity = V3(0f, 0f, 0f)
          piece.spin = piece.velocity
          piece.resting = true
          continue
        }
        if (piece.kind == Snack.Drop) {
          piece.age = Float.MAX_VALUE
          continue
        }
        if (motion.mark != null && into > motion.breaks) {
          broken = (broken ?: ArrayList()).also { it += piece }
          piece.onScreen = contact === hitScreen
          // Clear of the surface, so the two never fight over which is in front.
          piece.at = contact.point + n * if (piece.onScreen) SCREEN_GAP else 0.012f
          piece.facing = n
          piece.velocity = next
          // Bigger on the film the further it went, or it would be a dot from the seats.
          piece.size =
              if (piece.onScreen) ((1f + (piece.at - piece.thrownFrom).length() / 5f) * sqrt(motion.markSize)).coerceAtMost(4f)
              else 1.5f * motion.markSize
          continue
        }
        val normal = n * next.dot(n)
        val along = next - normal
        // (A ball that hardly bounces any more lies still.)
        next = along * motion.slide - normal * if (into < 0.5f && motion.bounce > 0.4f) 0f else motion.bounce
        to = contact.point + n * piece.kind.radius
        piece.spin = piece.spin * 0.6f
        if (motion.posed) settle(piece, 0.3f)
      }
      piece.velocity = next
      piece.at = to
      if (motion.glides && next.length() > 0.5f) {
        val bank = piece.sway * sin(piece.age * 1.3f + piece.sway * 3) * -35f
        piece.angles = V3(asin((next.y / next.length()).coerceIn(-1f, 1f)) / DEGREES, atan2(next.x, next.z) / DEGREES, bank)
      } else piece.angles = piece.angles + piece.spin * dt
      // At rest once it has hardly moved for a moment.
      if (next.length() < 0.12f) {
        piece.still += dt
        if (motion.posed) settle(piece, 0.12f)
      } else piece.still = 0f
      if (piece.still > 0.4f) {
        piece.resting = true
        piece.velocity = V3(0f, 0f, 0f)
        if (motion.posed || motion.flutters) piece.angles = V3(0f, piece.angles.y, 0f)
      }
      if (piece.at.y < -20f) piece.age = Float.MAX_VALUE
    }
    broken?.forEach(::burst)
  }

  /** Moves clothing: it hangs from a hand, or flies, folds and comes to lie over whatever is there. */
  private fun drape(piece: Piece, cloth: Cloth, dt: Float) {
    changed = true
    if (piece.hand != null) {
      cloth.step(dt, piece.motion, piece.at, null, null, null)
      return
    }
    cloth.step(dt, piece.motion, null, collider, floor, screen)
    piece.at = cloth.middle()
    piece.velocity = cloth.velocity()
    val quiet = cloth.touching && piece.velocity.length() < 0.12f
    if (quiet) piece.still += dt else piece.still = 0f
    // (A corner that goes on swinging a little doesn't keep it going for ever.)
    if (piece.still > 0.4f && cloth.pace < 0.08f || piece.still > 2.5f) {
      piece.resting = true
      piece.velocity = V3(0f, 0f, 0f)
      cloth.rest()
      piece.at = cloth.heart()
    }
    if (piece.at.y < -20f) piece.age = Float.MAX_VALUE
  }

  /** Moves a ball. It touches things with all of its round side, bounces off them, and rolls along what it lies on. */
  private fun roll(piece: Piece, dt: Float) {
    val radius = piece.kind.radius
    val from = piece.at
    var next = flown(piece, dt)
    var to = from + next * dt

    fun meet(point: V3, n: V3) {
      // Moved straight out, so that it neither sinks in nor jumps ahead.
      to = to + n * (radius - (to - point).dot(n)).coerceAtLeast(0f)
      val into = -next.dot(n)
      if (into < 0) return
      val bounces = into >= LANDS
      var along = next + n * into
      val speed = along.length()
      along =
          if (bounces) along * piece.motion.slide
          else along * (if (speed < 1e-4f) 0f else (1 - ROLL_SLOWS * dt / speed).coerceAtLeast(0f))
      next = along + n * if (bounces) into * piece.motion.bounce else 0f
      // Turning as fast as it moves along. One bounce only gets it some of the way there.
      piece.spin = piece.spin + (n.cross(along) * (1 / (radius * DEGREES)) - piece.spin) * if (bounces) 0.6f else min(1f, 15 * dt)
    }

    screen?.hit(from, to + next.normalized() * radius)?.let { meet(it.point, it.normal) }
    val room = collider
    if (room == null) {
      val level = floor
      if (level != null && from.y >= level && to.y < level + radius) meet(V3(to.x, level, to.z), V3(0f, 1f, 0f))
    } else {
      // Its middle must never get through, however fast it is.
      room.hit(from, to)?.let {
        to = it.point
        meet(it.point, it.normal)
      }
      // In a corner it touches more than one thing.
      for (i in 0 until 3) {
        val contact = room.touch(to, radius) ?: break
        meet(contact.point, contact.normal)
      }
      // Pushed out of one thing and into another, it stays where it was.
      if (room.hit(from, to) != null) {
        to = from
        next = next * 0.5f
      }
    }
    piece.velocity = next
    piece.at = to
    turn(piece, dt)
    if (next.length() < 0.12f) piece.still += dt else piece.still = 0f
    if (piece.still > 0.4f) {
      piece.resting = true
      piece.velocity = V3(0f, 0f, 0f)
    }
    if (piece.at.y < -20f) piece.age = Float.MAX_VALUE
  }

  /** Turns a ball about its spin, which way round it is already making no difference. */
  private fun turn(piece: Piece, dt: Float) {
    val angle = piece.spin.length() * DEGREES * dt
    if (angle < 1e-6f) return
    val axis = piece.spin.normalized()
    fun turned(v: V3) = v * cos(angle) + axis.cross(v) * sin(angle) + axis * (axis.dot(v) * (1 - cos(angle)))
    val shown = Shown(piece.kind, piece.at, piece.angles.y, piece.angles.x, piece.angles.z)
    val right = turned(shown.turn(V3(1f, 0f, 0f)))
    val up = turned(shown.turn(V3(0f, 1f, 0f)))
    val ahead = turned(shown.turn(V3(0f, 0f, 1f)))
    piece.angles =
        V3(asin(ahead.y.coerceIn(-1f, 1f)) / DEGREES, atan2(ahead.x, ahead.z) / DEGREES, atan2(right.y, up.y) / DEGREES)
  }

  /** How fast [piece] goes after another [dt] seconds in the air. */
  private fun flown(piece: Piece, dt: Float): V3 {
    val v = piece.velocity
    val motion = piece.motion
    val slowed = 1 / (1 + motion.drag * v.length() * dt)
    if (motion.glides) {
      // The faster, the more its wings carry it, down to a slow sinking. Slow, it drops its nose.
      val lift = min(1f, (v.x * v.x + v.z * v.z) / 16f)
      val turn = piece.sway * sin(piece.age * 1.3f + piece.sway * 3) * 0.35f * lift * dt
      val y = v.y + (-0.6f - v.y) * lift * min(1f, 1.6f * dt) - 9.8f * (1 - lift) * dt
      return V3((v.x + v.z * turn) * slowed, y * slowed, (v.z - v.x * turn) * slowed)
    }
    var x = v.x
    var z = v.z
    if (motion.flutters) {
      x += sin(piece.age * 7 + piece.sway * 9) * 4f * dt
      z += cos(piece.age * 6 + piece.sway * 7) * 4f * dt
    }
    return V3(x * slowed, (v.y - 9.8f * motion.gravity * dt) * slowed, z * slowed)
  }

  /** Turns [piece] a [share] of the way to upright, the short way round. */
  private fun settle(piece: Piece, share: Float) {
    fun near(angle: Float) = ((angle % 360 + 540) % 360 - 180) * (1 - share)
    piece.angles = V3(near(piece.angles.x), piece.angles.y, near(piece.angles.z))
    piece.spin = V3(0f, piece.spin.y * (1 - share), 0f)
  }

  /** The floor of a place with nothing in it. */
  private fun hitFloor(from: V3, to: V3): Contact? {
    val level = floor ?: return null
    if (from.y < level || to.y >= level) return null
    val along = (from.y - level) / (from.y - to.y)
    return Contact(from + (to - from) * along, V3(0f, 1f, 0f), along)
  }

  /** A mark where [piece] was, and what flies off it. */
  private fun burst(piece: Piece) {
    pieces.remove(piece)
    val kind = piece.motion.mark ?: return
    val mark = add(kind, piece.at)
    mark.facing = piece.facing
    mark.size = piece.size
    mark.onScreen = piece.onScreen
    mark.angles = V3(0f, 0f, random.nextFloat() * 360f)
    val n = piece.facing
    val back = piece.velocity - n * (1.35f * piece.velocity.dot(n))
    repeat(piece.motion.drops) {
      val drop = add(Snack.Drop, piece.at + n * 0.03f)
      drop.velocity = back * 0.25f + n * (0.8f + random.nextFloat()) + V3(spread(1.6f), spread(1.6f) + 0.6f, spread(1.6f))
    }
  }

  private fun age(dt: Float) {
    var i = 0
    while (i < pieces.size) {
      val piece = pieces[i]
      if (piece.hand == null) {
        piece.age += dt
        if (piece.kind.isMark) {
          if (piece.age > piece.motion.life - FADE) changed = true
          // Cream is slow to stay put.
          if (piece.kind == Snack.Cream && piece.onScreen && piece.age < 6f) {
            piece.at = piece.at + V3(0f, -0.02f * piece.size * dt, 0f)
            changed = true
          }
        }
        if (piece.age > piece.motion.life) {
          pieces.removeAt(i)
          changed = true
          continue
        }
      }
      i++
    }
  }

  private var drawn: List<Figure> = emptyList()

  /** Everything to draw this frame. The same list as before while nothing has moved. */
  fun figures(): List<Figure> {
    if (changed) {
      changed = false
      drawn = if (on) shown().map(Figure::of) else emptyList()
    }
    return drawn
  }

  /** Everything there is this frame. */
  fun shown(): List<Shown> {
    val list = ArrayList<Shown>(pieces.size + 2)
    tray?.let {
      list += it.first
      list += it.second
    }
    for (piece in pieces) {
      if (piece.hand?.let(hidden::containsKey) == true) continue
      list +=
          if (piece.kind.isMark) {
            val n = piece.facing
            val fade = ((piece.motion.life - piece.age) / FADE).coerceIn(0.05f, 1f)
            Shown(
                piece.kind, piece.at,
                atan2(n.x, n.z) / DEGREES, asin(n.y.coerceIn(-1f, 1f)) / DEGREES, piece.angles.z,
                fade * piece.size,
            )
          } else if (piece.cloth != null) {
            piece.cloth?.shape(piece.at)
            Shown(piece.kind, piece.at, 0f, 0f, 0f, cloth = piece.cloth)
          } else {
            val flex = when {
              piece.resting -> 4
              piece.kind == Snack.PinkCuffs -> 4 + (4f * sin(time * 8f)).toInt()
              piece.kind == Snack.InflatableDoll && piece.hand == null ->
                  4 + (min(4f, piece.velocity.length()) * sin(piece.age * 11f)).toInt()
              else -> 4
            }
            Shown(piece.kind, piece.at, piece.angles.y, piece.angles.x, piece.angles.z, flex = flex)
          }
    }
    return list
  }

  companion object {
    private val GRAVITY = V3(0f, -9.8f, 0f)
    private const val MAX_THROW = 25f
    /** How long a hand's way is remembered, how long it must stay open, and may be out of sight, in seconds. */
    private const val MEMORY = 0.45f
    private const val OPEN = 0.05f
    private const val LOST = 0.3f
    /** A hand that goes this fast forwards, in metres a second, and slows down again has thrown. */
    private const val SWING = 1.5f
    /** The same for an open hand, which may only be waving, and for one whose fingers begin to open. */
    private const val OPEN_SWING = 1.8f
    private const val LOOSE_SWING = 0.8f
    /** A hand not seen for this long, in seconds, begins its swing anew. */
    private const val UNSEEN = 0.1f
    /** A throw at least this fast, in metres a second, is meant to go far. */
    private const val REAL_THROW = 3f
    private const val REACH = 0.13f
    private const val TRAY_REACH = 0.17f
    /** How much further a bare hand reaches. Only a little: a pinch beside the armrest is for pointing. */
    private const val BARE = 1.1f
    private const val HANDFUL = 7
    /** How big a hand is that hits something, in metres, and the fastest it sends anything. */
    private const val PALM = 0.08f
    private const val MAX_HIT = 12f
    /** How soon the same thing can be hit again, in seconds, and how much later once it is let go of. */
    private const val AGAIN = 0.15f
    private const val LEAVES = 0.15f
    /** How high a click knocks something, about, and how far off that works, in metres. */
    private const val RISE = 1.6f
    private const val POINT_FAR = 30f
    /** How long a mark takes to shrink away, in seconds. */
    private const val FADE = 2f
    /** How long a hand must be open, after the menu put something in it, before closing takes hold of that. */
    private const val SETTLED = 0.15f
    /** How long something the menu gave waits for its hand to be seen again. */
    private const val AWAY = 8f
    /** In front of the film, so the splat is never behind it or touching it. */
    const val SCREEN_GAP = 0.06f

    /** How fast [kind] must leave, [rise] radians up, to pass [high] metres up at [far] metres away: at most [Motion.fastest]. */
    private fun speedTo(kind: Snack, far: Float, high: Float, rise: Float): Float {
      val motion = Motion.of(kind)
      fun reaches(speed: Float): Boolean {
        var v = V3(0f, sin(rise), cos(rise)) * speed
        var at = V3(0f, 0f, 0f)
        repeat(400) {
          v = (v + GRAVITY * (motion.gravity * 0.0125f)) * (1 / (1 + motion.drag * v.length() * 0.0125f))
          at += v * 0.0125f
          if (at.z >= far) return at.y >= high
          if (v.y < 0f && at.y < high) return false
        }
        return false
      }
      var low = 0f
      var top = motion.fastest
      repeat(12) { ((low + top) / 2).let { if (reaches(it)) top = it else low = it } }
      return top
    }

    /** How to throw [kind] from [from] so that it lands on [target], or falls short of it when that is too far. */
    fun lob(kind: Snack, from: V3, target: V3): V3 {
      val way = V3(target.x - from.x, 0f, target.z - from.z)
      val far = way.length()
      if (far < 0.3f) return (target - from).normalized() * 3f
      val high = target.y - from.y
      val motion = Motion.of(kind)
      // Straight at it, but for what a wing sinks on the way; and scraps of paper go nowhere much.
      val rise =
          if (motion.glides) atan2(high + far * 0.05f, far).coerceIn(-1f, 0.7f)
          else (atan2(high, far) + 14 * DEGREES).coerceAtMost(80 * DEGREES)
      val speed = if (motion.reaches) speedTo(kind, far, high, rise) else motion.fastest
      return way.normalized() * (cos(rise) * speed) + V3(0f, sin(rise) * speed, 0f)
    }
    const val MAX_TOMATOES = 14
    const val MAX_POPCORN = 150
    const val MAX_SPLATS = 24
    /** Of everything together: no more than tomatoes and popcorn alone could come to. */
    const val MAX_ALL = 185

    /** The basket and tub on the armrests of chair [index], or null where there are none. */
    fun tray(settings: CinemaSettings): Pair<Shown, Shown>? {
      val venue = Venue.of(settings.environment) ?: return null
      val chair = CinemaLayout.chair(settings)
      val floor = venue.chairs.getOrNull(chair) ?: return null
      val yaw = venue.chairYaw(chair)
      val rest = venue.armrestAt(chair)
      fun at(side: Float): V3 {
        val x = rest.x * side
        val c = cos(yaw)
        val s = sin(yaw)
        // Just clear of what it stands on, which would flicker through its foot.
        return floor + V3(x * c + rest.z * s, rest.y + 0.004f, rest.z * c - x * s)
      }
      val facing = CinemaLayout.facing(settings)
      return Shown(Snack.Basket, at(-1f), facing, 0f, 0f) to Shown(Snack.Tub, at(1f), facing, 0f, 0f)
    }
  }
}
