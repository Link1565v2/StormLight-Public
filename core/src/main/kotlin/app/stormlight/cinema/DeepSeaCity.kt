package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val TURN = 2 * PI.toFloat()

/** The city on the sea floor round the Deep sea place. Its shapes come from shells and sea urchins. */
internal object DeepSeaCity {
  /** The middle of everything: the middle of the room, on the floor. */
  val MIDDLE = V3(0f, 0f, -4f)

  /** How many slices all this is cut into, and how far out the near towers end. */
  private const val SLICES = 10
  private const val RING = 60f

  /** What stands on the sea floor, as an upright cylinder, so that tests can keep the creatures out of it. */
  class Tower(val x: Float, val z: Float, val radius: Float, val top: Float)

  val towers = ArrayList<Tower>()

  private val STONE = V3(0.42f, 0.44f, 0.40f)
  private val PALE = V3(0.60f, 0.57f, 0.48f)
  private val DARK = V3(0.16f, 0.18f, 0.18f)
  private val BRONZE = V3(0.44f, 0.27f, 0.13f)
  private val VERDIGRIS = V3(0.20f, 0.42f, 0.36f)
  private val SAND = V3(0.46f, 0.43f, 0.33f)

  private val CORAL = V3(1f, 0.24f, 0.17f)
  private val AMBER = V3(1f, 0.52f, 0.12f)
  private val JADE = V3(0.16f, 0.95f, 0.50f)
  private val GLOBE = V3(1f, 0.74f, 0.42f)

  private class Glow(val at: V3, val colour: V3, val reach: Float)

  private val glows = ArrayList<Glow>()

  /** All the glows are in the list, so towers don't add theirs again. */
  private var known = false

  private fun glow(at: V3, colour: V3, reach: Float) {
    if (!known) glows += Glow(at, colour, reach)
  }

  /** The light in the water: from far above, and near a lamp or a sign from that. */
  private fun light(at: V3, normal: V3): V3 {
    val over = 0.5f + 0.5f * normal.y
    val high = 0.75f + 0.45f * (at.y / 30f).coerceIn(0f, 1f)
    var sum = V3(0.055f, 0.17f, 0.19f) * ((0.25f + 0.75f * over * over) * high)
    // Streets glow at the foot of the towers.
    val away = sqrt((at.x - MIDDLE.x).pow(2) + (at.z - MIDDLE.z).pow(2))
    sum += V3(0.17f, 0.11f, 0.055f) * (ease(24f, 32f, away) * (1 - ease(0f, 9f, at.y - floor(at.x, at.z))) * (0.6f - 0.4f * normal.y).coerceAtLeast(0f))
    for (glow in glows) {
      val to = glow.at - at
      val squared = to.dot(to)
      if (squared > glow.reach * glow.reach * 40) continue
      val facing = max(0f, (to.dot(normal) / sqrt(squared + 1e-6f) + 0.25f) / 1.25f)
      sum += glow.colour * (facing * glow.reach * glow.reach / (glow.reach * glow.reach + squared))
    }
    return sum
  }

  /** The height of the sea floor. Low and level near the room, with ridges further out. */
  fun floor(x: Float, z: Float): Float {
    val away = sqrt((x - MIDDLE.x).pow(2) + (z - MIDDLE.z).pow(2))
    val waves = sin(x * 0.11f + 1.3f) * cos(z * 0.13f) + 0.5f * sin(x * 0.27f) * sin(z * 0.23f + 2f)
    return -1.5f + 0.35f * waves * ease(7f, 16f, away) + 0.9f * waves * ease(40f, 110f, away) - 0.8f * ease(12f, 26f, away)
  }

  private fun spot(angle: Float, away: Float) =
      (angle * PI.toFloat() / 180).let { V3(MIDDLE.x + sin(it) * away, 0f, MIDDLE.z + cos(it) * away) }

  fun build(): Water {
    towers.clear()
    glows.clear()
    known = false
    val signs =
        listOf(
            Sign("LAMPFISH", spot(-79f, 31.1f) + V3(0f, 17.6f, 0f), 1.55f, true, CORAL),
            Sign("HALF TIDE", spot(66f, 33f) + V3(0f, 12.2f, 0f), 1.45f, false, AMBER),
            Sign("OPEN LATE", spot(101f, 31.6f) + V3(0f, 7.6f, 0f), 1.05f, false, JADE),
        )
    for (sign in signs) glows += Glow(sign.at + (MIDDLE - sign.at).let { V3(it.x, 0f, it.z) }.normalized() * 1.2f, sign.colour * 0.75f, 3.4f)
    val lamps = globes()
    for (lamp in lamps) glows += Glow(lamp, GLOBE * 0.6f, 1.3f)

    val solid = SeaShape(::light)
    val clear = SeaShape()
    // Built twice: the first time only to learn where all the lanterns glow, so that the light doesn't depend on which
    // tower comes first.
    with(SeaShape()) {
      near()
      middle()
    }
    towers.clear()
    known = true
    with(solid) {
      near()
      middle()
      far()
      walkways()
      for (sign in signs) sign(sign, clear)
      for (lamp in lamps) globe(lamp, clear)
      rocks()
      kelp()
      seabed()
      // Last, as nearly everything hides some of it.
      // Down to where the sea floor ends, and a good way further: below that nobody can see it.
      sheet(48, 14, SeaShape.WHITE, Sea.Part.Water, facing = MIDDLE) { u, v ->
        val high = v * 14 / 24 * PI.toFloat()
        MIDDLE + V3(sin(u * TURN) * sin(high), cos(high), cos(u * TURN) * sin(high)) * 165f
      }
    }
    with(clear) {
      shafts()
      motes()
      bubbles()
      DeepSea.dew(this)
      DeepSea.sheen(this)
    }
    val swimming = SeaShape()
    val jellies = SeaShape()
    SeaLife.addTo(swimming, jellies)
    val windows = solid.cut(setOf(Sea.Part.Windows), SLICES, MIDDLE, RING, DeepSea::canBeSeen)
    val plain = solid.cut(setOf(Sea.Part.Plain, Sea.Part.Neon, Sea.Part.Kelp, Sea.Part.Water), SLICES, MIDDLE, RING, DeepSea::canBeSeen)
    val ground = solid.cut(setOf(Sea.Part.Seabed), SLICES, MIDDLE, RING, DeepSea::canBeSeen)
    return Water(
        windows.map { Water.Part(Water.Kind.Windows, it) } +
            plain.map { Water.Part(Water.Kind.Plain, it) } +
            ground.map { Water.Part(Water.Kind.Floor, it) } +
            Water.Part(Water.Kind.Swimming, swimming.mesh()) +
            Water.Part(Water.Kind.Clear, clear.mesh()) +
            Water.Part(Water.Kind.Jelly, jellies.mesh()),
    )
  }

  // ---- Towers ----

  /**
   * Spins a profile round an upright line. Each step of [profile] is a radius and a height, and what the wall up to the
   * next one is: null for plain stone, or how many windows go round it. [ribs] waves the wall in and out.
   */
  private class Step(val radius: Float, val height: Float, val windows: Int? = null, val paint: V3? = null)

  private fun SeaShape.spun(
      at: V3, profile: List<Step>, paint: V3, sides: Int, ribs: Int = 0, deep: Float = 0f, twist: Float = 0f, storey: Float = 0.82f, off: Int = 0,
  ) {
    for ((low, high) in profile.zipWithNext()) {
      val tall = high.height - low.height
      val rows = if (tall > 5f) (tall / 4f).toInt() else 1
      val part = if (low.windows != null) Sea.Part.Windows else Sea.Part.Plain
      val floors = max(1, (tall / storey).toInt()).toFloat()
      // Whole windows only, or there would be a seam where the wall meets itself.
      sheet(
          sides, rows, low.paint ?: paint, part, around = at + V3(0f, low.height + tall * (if (abs(high.radius - low.radius) > tall) -2f else 0.5f), 0f),
          uv = { u, v -> u * ((low.windows ?: 0) * 3 / 2) + off * 31 to v * floors + off * 17 },
      ) { u, v ->
        val y = low.height + tall * v
        val angle = u * TURN
        val wave = if (ribs == 0) 1f else 1f + deep * abs(cos(ribs * (angle + twist * y) / 2)).pow(0.7f) - deep * 0.5f
        val r = (low.radius + (high.radius - low.radius) * v) * wave
        at + V3(cos(angle) * r, y, sin(angle) * r)
      }
    }
  }

  private fun stand(x: Float, z: Float, radius: Float, top: Float): V3 {
    val low = floor(x, z) - 1.2f
    towers += Tower(x, z, radius, low + top)
    return V3(x, low, z)
  }

  /** A spire like a turret shell: whorls that shrink as they climb. */
  private fun SeaShape.turret(at: V3, wide: Float, whorls: Int, seed: Int, sides: Int = 32) {
    val steps = ArrayList<Step>()
    var y = 0f
    var r = wide
    repeat(whorls) { i ->
      val tall = r * 1.02f + 1.3f
      steps += Step(r * 0.90f, y, null, DARK)
      steps += Step(r * 0.98f, y + tall * 0.14f, max(8, (r * 6).toInt()))
      steps += Step(r * 0.98f, y + tall * 0.74f, null, PALE)
      steps += Step(r * 0.86f, y + tall * 0.90f, null, PALE)
      y += tall
      r *= if (i == 0) 0.80f else 0.79f
    }
    steps += Step(r * 0.7f, y, null, BRONZE)
    steps += Step(0.05f, y + r * 3.2f)
    val foot = stand(at.x, at.z, wide * 1.03f, y + r * 3.2f)
    spun(foot, steps, STONE, sides, ribs = if (sides > 20) 12 else 0, deep = 0.045f, twist = 0.05f, off = seed)
  }

  /** A slim ribbed shaft that carries a glowing lantern. */
  private fun SeaShape.lantern(at: V3, wide: Float, tall: Float, seed: Int, sides: Int = 32) {
    val foot = stand(at.x, at.z, wide * 1.6f, tall + wide * 4.4f)
    spun(foot, listOf(Step(wide * 1.6f, 0f), Step(wide * 1.6f, 2.4f, null, BRONZE), Step(wide * 1.15f, 3.0f), Step(wide, 3.4f, (wide * 7).toInt()), Step(wide * 0.86f, tall, null, BRONZE), Step(wide * 1.35f, tall + 0.7f)), STONE, sides, 10, 0.08f, off = seed)
    // The lantern itself, like a buoy: glazed all round between bronze ribs.
    val bulb = (0..8).map { i ->
      val t = i / 8f
      Step(wide * (0.55f + 1.05f * sin((0.16f + 0.80f * t) * PI.toFloat())), tall + 0.7f + wide * 2.6f * t, (wide * 9).toInt(), PALE)
    }
    spun(foot, bulb, PALE, sides, off = seed + 3, storey = 0.42f)
    spun(foot, listOf(Step(wide * 0.68f, tall + 0.7f + wide * 2.6f, null, BRONZE), Step(wide * 0.5f, tall + 1f + wide * 2.8f, null, BRONZE), Step(0.05f, tall + wide * 4.4f)), BRONZE, 12)
    for (k in 0 until 8) {
      val angle = (k + 0.5f) * TURN / 8
      tube(8, 0.10f, BRONZE, 4) { t ->
        val r = wide * (0.57f + 1.07f * sin((0.16f + 0.80f * t) * PI.toFloat()))
        foot + V3(cos(angle) * r, tall + 0.7f + wide * 2.6f * t, sin(angle) * r)
      }
    }
    glow(foot + V3(0f, tall + 0.7f + wide * 1.3f, 0f), GLOBE * 0.4f, wide * 1.6f)
  }

  /** A slab like a scallop shell stood on end, with ribs that spread from its foot. It faces the room. */
  private fun SeaShape.fan(at: V3, wide: Float, seed: Int, columns: Int = 66) {
    val hub = 0.36f
    val foot = stand(at.x, at.z, wide * 0.98f, wide * 2.05f)
    val out = (MIDDLE - at).let { V3(it.x, 0f, it.z) }.normalized()
    val right = V3(out.z, 0f, -out.x)
    val middle = foot + V3(0f, wide * 0.72f, 0f)
    val ribs = 11
    fun edge(turn: Float) = wide * (0.94f + 0.055f * abs(cos(turn * ribs)).pow(0.6f))
    fun at(turn: Float, r: Float, thick: Float): V3 = middle + right * (sin(turn) * r) + V3(0f, cos(turn) * r * 1.28f, 0f) + out * thick
    val spread = 2.0f
    for (side in floatArrayOf(-1f, 1f)) {
      fun front(turn: Float, r: Float) = at(turn, edge(turn) * r, side * wide * (0.17f + 0.045f * abs(cos(turn * ribs)).pow(0.6f)) * (1.17f - 0.4375f * r))
      // The front is ribbed; windows run up between the ribs. None near the middle, where they would be so narrow that
      // they sparkle in a headset.
      sheet(columns, 4, PALE, Sea.Part.Windows, facing = middle + out * (side * 90f), uv = { u, v -> u * 44 + seed * 13 to v * (wide * 1.25f).toInt() + seed * 7 + if (side > 0) 0f else 40f }) { u, v ->
        front((u * 2 - 1) * spread, hub + (0.96f - hub) * v)
      }
      // Closed, as the lit passages end in here.
      sheet(44, 2, PALE, facing = middle + out * (side * 90f)) { u, v -> front((u * 2 - 1) * PI.toFloat(), hub * (0.02f + 0.98f * v)) }
    }
    sheet(44, 1, BRONZE, around = middle) { u, v ->
      val turn = (u * 2 - 1) * PI.toFloat()
      at(turn, edge(turn) * hub, (v * 2 - 1) * wide * 0.17f)
    }
    // A bronze shell on it, on the side the room sees.
    fun raised(turn: Float, r: Float) = at(turn, edge(turn) * r, wide * (0.17f + 0.045f * abs(cos(turn * ribs)).pow(0.6f)) * (1.17f - 0.4375f * r) + 0.04f)
    tube(33, wide * 0.030f, BRONZE, 4) { raised((it * 2 - 1) * spread, hub) }
    for (k in -4..4) tube(2, wide * 0.020f, BRONZE, 4) { raised(k * spread / 4.5f, hub * (0.12f + 0.88f * it)) }
    sheet(columns, 1, BRONZE, around = middle) { u, v ->
      val turn = (u * 2 - 1) * spread
      at(turn, edge(turn) * 0.985f, (v * 2 - 1) * wide * 0.165f)
    }
    spun(foot, listOf(Step(wide * 0.62f, 0f, (wide * 4).toInt()), Step(wide * 0.60f, wide * 0.34f, null, BRONZE), Step(wide * 0.42f, wide * 0.44f)), STONE, 28, off = seed)
  }

  /** A place on the edge of a [fan], [turn] round from its top. */
  private fun fanRim(at: V3, wide: Float, turn: Float): V3 {
    val out = (MIDDLE - at).let { V3(it.x, 0f, it.z) }.normalized()
    val r = wide * 0.95f
    return V3(at.x, floor(at.x, at.z) - 1.2f + wide * 0.72f + cos(turn) * r * 1.28f, at.z) + V3(out.z, 0f, -out.x) * (sin(turn) * r)
  }

  /** Round drums stacked off centre, with a terrace on each. */
  private fun SeaShape.drums(at: V3, wide: Float, seed: Int, floors: Int = 4, sides: Int = 32) {
    val random = Random(seed)
    var y = 0f
    var r = wide
    var x = at.x
    var z = at.z
    val low = floor(at.x, at.z) - 1.2f
    repeat(floors) { i ->
      val tall = (2.6f + 3.4f * random.nextFloat()) * (wide / 4f).coerceIn(0.8f, 1.5f)
      val here = V3(x, low, z)
      spun(here, listOf(Step(r, y, (r * 6).toInt()), Step(r, y + tall, null, PALE), Step(r * 1.07f, y + tall + 0.12f, null, PALE), Step(r * 1.07f, y + tall + 0.5f, null, DARK), Step(0.02f, y + tall + 0.55f)), if (i % 2 == 0) STONE else VERDIGRIS, sides, off = seed + i)
      y += tall + 0.45f
      val shift = random.nextFloat() * TURN
      val next = r * (0.66f + 0.12f * random.nextFloat())
      x += cos(shift) * (r - next) * 0.75f
      z += sin(shift) * (r - next) * 0.75f
      r = next
    }
    val top = V3(x, low, z)
    spun(top, listOf(Step(r * 0.5f, y, null, BRONZE), Step(r * 0.42f, y + r * 0.7f, null, BRONZE), Step(0.04f, y + r * 2.2f)), BRONZE, 12)
    towers += Tower(at.x, at.z, wide * 1.12f, low + y + r * 2.2f)
  }

  /** A low dome ribbed like a sea urchin, with a ring of spines. */
  private fun SeaShape.urchin(at: V3, wide: Float, seed: Int, sides: Int = 48) {
    val foot = stand(at.x, at.z, wide * 1.05f, wide * 1.15f)
    val steps = (0..7).map { i ->
      val a = i / 7f * PI.toFloat() / 2
      Step(wide * cos(a).coerceAtLeast(0.03f), 1.2f + wide * 0.62f * sin(a), if (i in 1..3) (wide * 5).toInt() else null)
    }
    spun(foot, listOf(Step(wide * 1.03f, 0f, null, DARK), Step(wide * 1.03f, 1.2f, null, BRONZE)) + steps, VERDIGRIS, sides, 16, 0.06f, off = seed, storey = 0.6f)
    for (k in 0 until 9) {
      val angle = k * TURN / 9
      val out = V3(cos(angle), 0f, sin(angle))
      val from = foot + out * (wide * 0.30f) + V3(0f, 1.2f + wide * 0.58f, 0f)
      tube(1, 0.07f, BRONZE, 4) { from + (out * 0.5f + V3(0f, 1f, 0f)) * (it * wide * 0.42f) }
    }
  }

  /** Two tall sails that lean together. */
  private fun SeaShape.sails(at: V3, wide: Float, tall: Float, seed: Int) {
    val foot = stand(at.x, at.z, wide * 1.15f, tall)
    val out = (MIDDLE - at).let { V3(it.x, 0f, it.z) }.normalized()
    val right = V3(out.z, 0f, -out.x)
    for (side in floatArrayOf(-1f, 1f)) for (face in floatArrayOf(-1f, 1f)) {
      val high = if (side < 0) tall else tall * 0.82f
      sheet(12, 12, if (side < 0) STONE else PALE, Sea.Part.Windows, facing = foot + out * (face * 90f) + V3(0f, tall / 2, 0f), uv = { u, v -> u * (wide * 3.6f).toInt() + seed * 9 to v * (high / 0.85f).toInt() + seed * 5 + side * 50 + face * 90 + 200 }) { u, v ->
        val full = sqrt((1 - v * v).coerceAtLeast(0f)) * 0.96f + 0.04f
        val x = side * (0.12f + u * full * 0.95f) * wide
        val belly = face * wide * 0.30f * full * sin(u * PI.toFloat()).coerceAtLeast(0f).pow(0.6f)
        foot + right * x + out * belly + V3(0f, v * high, 0f)
      }
    }
    for (side in floatArrayOf(-1f, 1f)) {
      val high = if (side < 0) tall else tall * 0.82f
      tube(12, 0.16f, BRONZE, 5) { t -> foot + right * (side * wide * (0.12f + 0.95f * (sqrt((1 - t * t).coerceAtLeast(0f)) * 0.96f + 0.04f))) + V3(0f, t * high, 0f) }
      tube(3, 0.18f, BRONZE, 5) { t -> foot + right * (side * wide * 0.10f) + V3(0f, t * high, 0f) }
    }
    spun(foot, listOf(Step(wide * 1.1f, 0f, (wide * 6).toInt()), Step(wide * 1.1f, 2.6f, null, BRONZE), Step(wide * 0.9f, 3.0f)), STONE, 28, off = seed)
  }

  /** Within about 41 metres, in the most detail. Nothing tall stands right behind the screen. */
  private fun SeaShape.near() {
    lantern(spot(-79f, 34.6f), 1.75f, 16f, 1)
    turret(spot(-57f, 37f), 4.3f, 6, 2)
    urchin(spot(-98f, 37f), 4.2f, 3)
    drums(spot(-119f, 37.5f), 4.0f, 14)
    sails(spot(-35f, 38f), 3.4f, 19f, 5)
    fan(spot(82f, 37.6f), 4.4f, 6)
    drums(spot(63f, 36.6f), 3.8f, 27, 4)
    turret(spot(103f, 36.8f), 3.9f, 6, 8)
    lantern(spot(40f, 37.5f), 1.6f, 13f, 9)
    urchin(spot(122f, 37.5f), 4.0f, 10)
    urchin(spot(17f, 38f), 3.6f, 11)
  }

  private fun SeaShape.middle() {
    val random = Random(77)
    for ((i, angle) in listOf(-131f, -110f, -91f, -73f, -58f, -44f, -29f, -14f, 3f, 21f, 34f, 50f, 68f, 86f, 104f, 126f).withIndex()) {
      val at = spot(angle, 66f + 17f * random.nextFloat())
      val wide = 4.6f + 2.2f * random.nextFloat()
      when (i % 5) {
        0 -> turret(at, wide, 7, 30 + i, 14)
        1 -> drums(at, wide, 40 + i, 5, 16)
        2 -> sails(at, wide * 0.9f, 25f + 9f * random.nextFloat(), 50 + i)
        3 -> lantern(at, wide * 0.44f, 21f + 10f * random.nextFloat(), 60 + i, 14)
        else -> fan(at, wide * 1.25f, 70 + i, 44)
      }
    }
  }

  /** Little more than shapes with lights in them. */
  private fun SeaShape.far() {
    val random = Random(5)
    for (k in 0 until 26) {
      val angle = -140f + 280f * (k + 0.8f * random.nextFloat()) / 26
      val at = spot(angle, 97f + 38f * random.nextFloat())
      val wide = 5f + 5f * random.nextFloat()
      val tall = 22f + 34f * random.nextFloat() * random.nextFloat() + 6f
      val foot = stand(at.x, at.z, wide * 1.1f, tall * 1.2f)
      val around = (wide * 4).toInt()
      spun(
          foot,
          if (k % 2 == 0) listOf(Step(wide, 0f, around), Step(wide * 0.94f, tall * 0.55f, around), Step(wide * 0.62f, tall * 0.62f, around), Step(wide * 0.5f, tall, null, BRONZE), Step(0.1f, tall * 1.2f))
          else listOf(Step(wide * 0.8f, 0f, around), Step(wide * 0.66f, tall * 0.8f, around), Step(wide * 0.95f, tall * 0.9f, around), Step(wide * 0.7f, tall, null, BRONZE), Step(0.1f, tall * 1.12f)),
          STONE, 14, off = 100 + k, storey = 1.15f,
      )
    }
  }

  /** Lit glass passages from tower to tower, on the near side of the whale's way. */
  private fun SeaShape.walkways() {
    fun passage(from: V3, to: V3): (Float) -> V3 {
      val along = to - from
      val long = along.length()
      val path = { t: Float -> from + along * t + V3(0f, 0.7f * sin(t.coerceIn(0f, 1f) * PI.toFloat()), 0f) }
      tube(max(4, (long / 2.5f).toInt()), 0.72f, DARK, 10, Sea.Part.Windows, uv = { u, v -> u * 5 + 0.5f to v * (long / 0.9f).toInt() }, path = path)
      val rings = (long / 2.2f).toInt()
      for (k in 1 until rings) {
        val t = k / rings.toFloat()
        val ahead = along.normalized()
        tube(1, 0.86f, BRONZE, 10) { path(t) + ahead * ((it - 0.5f) * 0.22f) }
      }
      return path
    }
    fun high(at: V3, y: Float) = at + V3(0f, y, 0f)
    passage(high(spot(-79f, 34.6f), 6.2f), high(spot(-57f, 37f), 6.6f))
    // A round joint where one ends at something it can't run into. In the thin shell its side would lie almost in the
    // shell's own face, and two surfaces that close flicker.
    // Each bridge comes out of it through a sleeve, so that no lit window meets it either.
    fun joint(at: V3, vararg bridges: (Float) -> V3) {
      ball(at, V3(1.05f, 1.05f, 1.05f), BRONZE, 7)
      for (bridge in bridges) (1.45f / (bridge(0f) - at).length()).let { long -> tube(2, 0.86f, BRONZE, 10) { bridge(1 - long * it) } }
    }
    val drum = high(spot(63f, 36.6f), 3.6f)
    val turret = high(spot(103f, 36.8f), 5.0f)
    for (from in listOf(drum, turret)) {
      val shell = floatArrayOf(-0.72f, 0.72f).map { fanRim(spot(82f, 37.6f), 4.4f, it) }.minBy { (it - from).length() }
      joint(shell, passage(from, shell))
    }
    // Over the domes, on a post.
    val left = high(spot(-98f, 37f), 1.4f)
    val right = high(spot(122f, 37.5f), 1.0f)
    for ((dome, towers) in listOf(left to listOf(high(spot(-79f, 34.6f), 3.0f), high(spot(-119f, 37.5f), 2.4f)), right to listOf(high(spot(103f, 36.8f), 2.2f)))) {
      joint(dome, *towers.map { passage(it, dome) }.toTypedArray())
      tube(1, 0.34f, BRONZE, 8) { dome + V3(0f, -3.2f * it, 0f) }
    }
  }

  // ---- Signs and lamps ----

  private class Sign(val text: String, val at: V3, val size: Float, val upright: Boolean, val colour: V3)

  /** The strokes of a letter: lists of points, x 0 to 1 and y 0 to 1.5, with round parts as short lines. */
  private fun strokes(letter: Char): List<List<Pair<Float, Float>>> {
    fun arc(x: Float, y: Float, rx: Float, ry: Float, from: Float, to: Float, steps: Int = 8) =
        (0..steps).map { ((from + (to - from) * it / steps) * TURN).let { a -> x + cos(a) * rx to y + sin(a) * ry } }
    return when (letter) {
      'A' -> listOf(listOf(0f to 0f, 0.5f to 1.5f, 1f to 0f), listOf(0.17f to 0.5f, 0.83f to 0.5f))
      'D' -> listOf(listOf(0f to 0f, 0f to 1.5f, 0.35f to 1.5f) + arc(0.35f, 0.75f, 0.62f, 0.75f, 0.25f, -0.25f) + listOf(0f to 0f))
      'E' -> listOf(listOf(0.85f to 0f, 0f to 0f, 0f to 1.5f, 0.85f to 1.5f), listOf(0f to 0.75f, 0.68f to 0.75f))
      'F' -> listOf(listOf(0f to 0f, 0f to 1.5f, 0.85f to 1.5f), listOf(0f to 0.75f, 0.68f to 0.75f))
      'H' -> listOf(listOf(0f to 0f, 0f to 1.5f), listOf(0.95f to 0f, 0.95f to 1.5f), listOf(0f to 0.75f, 0.95f to 0.75f))
      'I' -> listOf(listOf(0.5f to 0f, 0.5f to 1.5f))
      'L' -> listOf(listOf(0f to 1.5f, 0f to 0f, 0.8f to 0f))
      'M' -> listOf(listOf(0f to 0f, 0f to 1.5f, 0.5f to 0.6f, 1f to 1.5f, 1f to 0f))
      'N' -> listOf(listOf(0f to 0f, 0f to 1.5f, 0.95f to 0f, 0.95f to 1.5f))
      'O' -> listOf(arc(0.5f, 0.75f, 0.5f, 0.75f, 0f, 1f, 14))
      'P' -> listOf(listOf(0f to 0f, 0f to 1.5f, 0.45f to 1.5f) + arc(0.45f, 1.1f, 0.42f, 0.4f, 0.25f, -0.25f) + listOf(0f to 0.7f))
      'S' -> listOf(arc(0.47f, 1.12f, 0.40f, 0.38f, 0.08f, 0.75f) + arc(0.47f, 0.37f, 0.43f, 0.37f, 0.25f, -0.42f))
      'T' -> listOf(listOf(0f to 1.5f, 1f to 1.5f), listOf(0.5f to 1.5f, 0.5f to 0f))
      else -> emptyList()
    }
  }

  /** Glass tubes bent into letters, on a dark board, with a soft glow in the water in front of it. */
  private fun SeaShape.sign(sign: Sign, clear: SeaShape) {
    val out = (MIDDLE - sign.at).let { V3(it.x, 0f, it.z) }.normalized()
    // To the right for someone who looks at it from the room.
    val right = V3(-out.z, 0f, out.x)
    val up = V3(0f, 1f, 0f)
    val s = sign.size
    val letters = sign.text.length
    val step = if (sign.upright) 1.95f else 1.38f
    val long = letters * step
    fun at(x: Float, y: Float, o: Float) = sign.at + right * (x * s) + up * (y * s) + out * o
    val halfX = if (sign.upright) 0.95f else long / 2 + 0.35f
    val halfY = if (sign.upright) long / 2 + 0.3f else 1.2f
    for (face in floatArrayOf(-1f, 1f)) flat(at(halfX * face, -halfY, 0.06f * face), right * (-2 * halfX * s * face), up * (2 * halfY * s), DARK, Sea.Part.Plain)
    val rim = listOf(-halfX to -halfY, halfX to -halfY, halfX to halfY, -halfX to halfY, -halfX to -halfY)
    for ((a, b) in rim.zipWithNext()) tube(1, 0.13f, BRONZE, 5) { at(a.first + (b.first - a.first) * it, a.second + (b.second - a.second) * it, 0f) }
    // What holds it to the tower behind.
    for (y in floatArrayOf(-0.6f, 0.6f)) tube(1, 0.10f, DARK, 4) { at(0f, halfY * y, -3.6f * it) }
    // An upright one is taller than its tower, so a mast on the tower's tip carries the upper end.
    if (sign.upright) tube(1, 0.16f, BRONZE, 6) { at(0f, halfY * (0.20f + 0.45f * it), -3.5f) }
    for ((i, letter) in sign.text.withIndex()) {
      val x = if (sign.upright) -0.5f else (i - (letters - 1) / 2f) * step - 0.5f
      val y = if (sign.upright) ((letters - 1) / 2f - i) * step - 0.75f else -0.75f
      for (stroke in strokes(letter)) for ((a, b) in stroke.zipWithNext()) {
        tube(1, 0.062f * s, sign.colour, 5, Sea.Part.Neon) { at(x + a.first + (b.first - a.first) * it, y + a.second + (b.second - a.second) * it, 0.30f) }
      }
    }
    halo(clear, sign.at + out * 0.9f, halfX * s * 1.9f + 1.4f, halfY * s * 1.5f + 1.4f, sign.colour * 0.13f)
  }

  /** Light spread by the water round something bright, facing the room. */
  private fun halo(clear: SeaShape, at: V3, wide: Float, high: Float, colour: V3) {
    // Upright, so that it stays in front of a tall sign.
    val out = (MIDDLE - at).let { V3(it.x, 0f, it.z) }.normalized()
    val right = V3(out.z, 0f, -out.x).normalized()
    val up = out.cross(right)
    clear.flat(at - right * wide - up * high, right * (2 * wide), up * (2 * high), colour, Sea.Part.Halo, -1f..1f, -1f..1f)
  }

  /** Where the lamps along the paths stand: two winding lines from the room towards the city. */
  private fun globes() =
      buildList {
        for (side in floatArrayOf(-1f, 1f)) for (k in 0..6) {
          val away = 10.5f + k * 3.3f
          val angle = side * (96f - 9f * sin(k * 0.8f) + 1.5f * k)
          for (across in floatArrayOf(-1.3f, 1.3f)) {
            val at = spot(angle, away) + V3(0f, 0f, across)
            add(V3(at.x, floor(at.x, at.z) + 1.15f, at.z))
          }
        }
      }

  private fun SeaShape.globe(at: V3, clear: SeaShape) {
    ball(at, V3(0.13f, 0.13f, 0.13f), GLOBE * 0.55f, 4, Sea.Part.Neon)
    tube(1, 0.035f, BRONZE, 5) { at + V3(0f, -1.3f + 1.2f * it, 0f) }
    spun(at + V3(0f, -1.25f, 0f), listOf(Step(0.16f, 0f), Step(0.13f, 0.10f), Step(0.04f, 0.16f)), BRONZE, 8)
    halo(clear, at + (MIDDLE - at).normalized() * 0.2f, 0.75f, 0.75f, GLOBE * 0.10f)
  }

  // ---- The sea floor ----

  private fun SeaShape.seabed() {
    sheet(64, 34, SAND, Sea.Part.Seabed, facing = V3(0f, 900f, 0f), uv = { u, v -> ground(u, v).let { it.x to it.z } }) { u, v -> ground(u, v) }
  }

  private fun ground(u: Float, v: Float): V3 {
    val t = v.coerceIn(0f, 1f)
    val at = spot(u * 360f, 4.5f + 22f * t + 135f * t * t * t)
    return V3(at.x, floor(at.x, at.z), at.z)
  }

  private fun SeaShape.rocks() {
    val random = Random(19)
    repeat(46) { i ->
      val angle = random.nextFloat() * 360f
      val away = if (i < 26) 10.5f + 12f * random.nextFloat() else 23f + 20f * random.nextFloat()
      val at = spot(angle, away)
      // Not right in front of the paths, and none behind the wall at the back.
      val turned = abs(((angle + 180f) % 360f) - 180f)
      if (turned in 84f..112f && away < 34f || turned > 150f) return@repeat
      val size = (0.35f + 0.9f * random.nextFloat() * random.nextFloat()) * if (i < 26) 1f else 1.8f
      val a = random.nextFloat() * TURN
      val foot = V3(at.x, floor(at.x, at.z) + size * 0.15f, at.z)
      sheet(10, 6, if (i % 3 == 0) DARK * 1.4f else STONE * 0.7f, around = foot) { u, v ->
        val x = u * TURN
        val y = v * PI.toFloat()
        val bump = 1 + 0.20f * sin(2 * x + a) * sin(3 * y + a) + 0.13f * sin(5 * x + a * 2) * sin(2 * y)
        foot + V3(cos(x) * sin(y) * 1.35f, cos(y) * 0.72f, sin(x) * sin(y)) * (size * bump)
      }
      if (i % 2 == 0) coral(foot + V3(size * 0.4f, size * 0.55f, -size * 0.3f), 0.35f + 0.5f * random.nextFloat(), i)
    }
  }

  /** A sea fan: a flat, branching coral. */
  private fun SeaShape.coral(at: V3, size: Float, seed: Int) {
    val paint = listOf(V3(0.62f, 0.20f, 0.22f), V3(0.55f, 0.36f, 0.14f), V3(0.38f, 0.22f, 0.50f))[seed / 2 % 3]
    val turn = seed * 1.7f
    val right = V3(cos(turn), 0f, sin(turn))
    for (k in -3..3) {
      val lean = k * 0.30f
      tube(4, 0.030f * size + 0.008f, paint, 4) { t ->
        at + right * (sin(lean) * size * t * (1 + 0.25f * sin(t * 5 + k))) + V3(0f, (cos(lean * 1.15f)) * size * t * 1.25f - 0.08f, 0.05f * sin(t * 4 + k))
      }
    }
  }

  private fun SeaShape.kelp() {
    val random = Random(23)
    // Clumps to either side, clear of the way to the city and of everything that swims near them.
    for ((angle, away) in listOf(-62f to 10.4f, -128f to 10.6f, 60f to 10.2f, 127f to 10.8f, -44f to 13f, 47f to 13.4f, 139f to 15f, -140f to 14f)) {
      val clump = spot(angle, away)
      repeat(8) {
        val x = clump.x + (random.nextFloat() - 0.5f) * 1.9f
        val z = clump.z + (random.nextFloat() - 0.5f) * 1.9f
        val foot = V3(x, floor(x, z) - 0.1f, z)
        frond(foot, 2.6f + 3.6f * random.nextFloat(), random.nextFloat() * TURN, random.nextFloat() * 6f, 0.8f + 0.5f * random.nextFloat())
      }
    }
  }

  /** One plant: a stem with long blades on either side. It is made straight, and the shader sways it. */
  private fun SeaShape.frond(foot: V3, tall: Float, turn: Float, seed: Float, green: Float) {
    val right = V3(cos(turn), 0f, sin(turn))
    val out = V3(-right.z, 0f, right.x)
    val paint = V3(0.20f, 0.26f, 0.07f) * green
    fun at(x: Float, y: Float, o: Float) = foot + right * x + V3(0f, y, 0f) + out * o
    val rows = (tall * 1.6f).toInt() + 2
    sheet(1, rows, paint, Sea.Part.Kelp, facing = foot + out * 90f, uv = { _, v -> v * tall to seed }) { u, v -> at((u - 0.5f) * 0.05f, v * tall, 0f) }
    val blades = (tall * 2.6f).toInt()
    for (k in 1..blades) {
      val y = tall * k / blades
      val side = if (k % 2 == 0) 1f else -1f
      val long = 0.62f * (1f - 0.35f * k / blades)
      sheet(1, 3, paint * 1.25f, Sea.Part.Kelp, facing = foot + out * 90f + V3(0f, y + 40f, 0f), uv = { _, v -> y + v * long * 0.5f to seed }) { u, v ->
        val wide = 0.055f * sin((0.12f + 0.88f * v.coerceIn(0f, 1f)) * PI.toFloat())
        at(side * long * v * 0.85f, y + long * (0.55f * v) + (u * 2 - 1) * wide, 0.10f * sin(k * 2.1f) * v)
      }
    }
  }

  // ---- What can be seen through ----

  private fun SeaShape.shafts() {
    for ((k, angle) in listOf(-112f, -84f, -49f, 54f, 91f, 117f).withIndex()) {
      val at = spot(angle, 23f + 2f * (k % 3))
      val out = (MIDDLE - at).normalized()
      val right = V3(out.z, 0f, -out.x)
      val lean = right * (if (k % 2 == 0) 3f else 4.5f)
      // Each spreads as it comes down, some more than others.
      val foot = 1.7f + 0.55f * (k * 5 % 4)
      val top = foot * (0.30f + 0.12f * (k * 3 % 4))
      val tall = 19f + 2.6f * (k * 7 % 5)
      sheet(1, 5, V3(0.1f + 0.13f * k, 0f, 0f), Sea.Part.Shaft, facing = MIDDLE, uv = { u, v -> u * 2 - 1 to v }) { u, v ->
        at + V3(0f, -1f + tall * v, 0f) + lean * v + right * ((u * 2 - 1) * (foot + (top - foot) * v))
      }
    }
  }

  private fun SeaShape.motes() {
    val random = Random(31)
    var made = 0
    while (made < 420) {
      val at = V3((random.nextFloat() - 0.5f) * 40f, -1f + 12.5f * random.nextFloat(), -21f + 34f * random.nextFloat())
      // In the water and never in the room, nor between the viewers and the city behind the screen.
      if (DeepSea.outside(at) < 1.1f || abs(at.x) < 5.5f && at.z > 0f) continue
      square(at, made++, 0.012f + 0.016f * random.nextFloat(), Sea.Part.Mote)
    }
  }

  private fun SeaShape.bubbles() {
    var seed = 0
    for ((angle, away) in listOf(-73f to 11.2f, -107f to 11.8f, 74f to 11.4f, 112f to 11f, -88f to 19f, 84f to 20f)) {
      val at = spot(angle, away)
      repeat(16) {
        val spread = 0.10f + 0.02f * (it % 5)
        val x = at.x + spread * cos(it * 2.4f)
        val z = at.z + spread * sin(it * 2.4f)
        square(V3(x, floor(x, z), z), seed++, 0.018f + 0.020f * SeaRoutes.own(it, 2), Sea.Part.Bubble)
      }
    }
  }

  /** The way from the middle to [at], in degrees to the right of the screen. */
  fun angle(at: V3) = atan2(at.x - MIDDLE.x, at.z - MIDDLE.z) * 180 / PI.toFloat()

  /** How far the nearest tower's wall is from [at], or less than 0 in one. */
  fun clearOf(at: V3) = towers.minOf { t ->
    val beside = sqrt((at.x - t.x).pow(2) + (at.z - t.z).pow(2)) - t.radius
    if (at.y < t.top) beside else sqrt(max(beside, 0f).pow(2) + (at.y - t.top).pow(2)).let { if (beside < 0) min(it, at.y - t.top) else it }
  }
}
