package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What is outside a place in the water, drawn with shaders of its own (sea.glsl), in the order of [parts]. The meshes
 * never change: the shaders move what swims, sways and rises.
 *
 * In these, a corner's colour is its own paint, stored as a square root, with its [Sea.Part] in alpha. Its texture
 * coordinates mean something else for each part.
 */
class Water(val parts: List<Part>) {
  /**
   * A mesh for one shader. A headset draws these far quicker with a small shader for each kind than with one that can do
   * everything. The order must match the kinds in sea.glsl.
   */
  enum class Kind(val clear: Boolean = false) {
    Windows, Plain, Floor, Swimming, Clear(true), Jelly(true)
  }

  /** Everything still comes in slices, so that those out of view can be skipped. */
  class Part(val kind: Kind, val mesh: Mesh3)

  /** The number of triangles in everything of these [kinds]. */
  fun triangles(vararg kinds: Kind) = parts.filter { it.kind in kinds }.sumOf { it.mesh.indices.size / 3 }
}

object Sea {
  /** What a corner belongs to. The order must match the constants in sea.glsl. */
  enum class Part {
    /** Rock, stone and metal. */
    Plain,
    /** A wall with windows. Texture coordinates count them: across, and floors up. */
    Windows,
    /** Glows by itself. */
    Neon,
    /** Sways: height above its root, and a number of its own. */
    Kelp,
    /** Catches the light that waves bend. Texture coordinates are metres. */
    Seabed,
    /** The water itself, as far as can be seen. */
    Water,
    /** Swims: its way in [SeaRoutes], and a number of its own. */
    Creature,
    /** A square that faces the viewer: which corner, and a number of its own. The red in its paint is its size. */
    Bubble,
    Mote,
    Jelly,
    /** Soft light round a lamp: from -1 to 1 both ways. */
    Halo,
    /** Condensation: beads across, and up from the foot of the glass. */
    Dew,
    /** A beam from above: from -1 to 1 across, and 0 to 1 up. */
    Shaft,
    /** A faint reflection in the glass: from -1 to 1 across, and how strong it is. */
    Sheen,
  }

  /** After this many seconds everything is back where it began. The same as in sea.glsl. */
  const val TIDE = 7200

  /** Moves the clock on, for tests that wait for a whale. */
  @Volatile var ahead = 0.0

  /** The time for the shader. By the clock, so that everyone in a room sees the same fish. */
  fun time(now: Long = System.currentTimeMillis()): Float {
    val seconds = (now % (TIDE * 1000L)) / 1000.0 + ahead
    return (seconds - floor(seconds / TIDE) * TIDE).toFloat()
  }
}

/**
 * The ways things swim round. The numbers are the same as in sea.glsl (a test compares them), and [at] works out the
 * same as its onRoute, so that tests can follow a fish for hours and see that it never meets a tower or the glass.
 */
object SeaRoutes {
  class Route(
      val middle: V3, val laps: Float,
      val reach: V3, val start: Float,
      val across: Float, val up: Float, val along: Float, val uneven: Float,
      val style: Float, val beats: Float, val length: Float, val shift: Float,
  ) {
    val numbers
      get() = listOf(
          middle.x, middle.y, middle.z, laps, reach.x, reach.y, reach.z, start,
          across, up, along, uneven, style, beats, length, shift,
      )
  }

  const val FISH = 0f
  const val WHALE = 1f
  const val RAY = 2f
  const val TURTLE = 3f

  val all =
      listOf(
          // Schools of small fish: by the windows on either side, over the roof, and further out on the left.
          Route(V3(17f, 3.2f, -6f), 60f, V3(5.5f, 0.9f, 10f), 0.10f, 0.9f, 0.55f, 0.09f, 0.16f, FISH, 1.7f, 0.24f, 0.9f),
          Route(V3(-17.5f, 4.5f, -4.5f), -52f, V3(5.5f, 1f, 10f), 0.35f, 1f, 0.6f, 0.10f, 0.16f, FISH, 1.4f, 0.30f, 0.9f),
          Route(V3(1f, 11.6f, -9.5f), 46f, V3(9f, 0.7f, 5.5f), 0.62f, 1.1f, 0.45f, 0.10f, 0.14f, FISH, 1.9f, 0.20f, 0.8f),
          Route(V3(-18.5f, 6f, -8f), 44f, V3(5f, 1f, 8f), 0.80f, 1.2f, 0.7f, 0.12f, 0.16f, FISH, 1.6f, 0.22f, 0.9f),
          // Larger ones, a few at a time.
          Route(V3(15.5f, 1.8f, -5.5f), 32f, V3(4f, 0.6f, 9f), 0.55f, 0.8f, 0.4f, 0.70f, 0.14f, FISH, 0.7f, 0.85f, 0.8f),
          Route(V3(-14.4f, 2.4f, -6f), -36f, V3(4f, 0.7f, 8.5f), 0.05f, 0.7f, 0.5f, 0.55f, 0.14f, FISH, 0.8f, 0.55f, 0.8f),
          // These keep out of the jellyfish (DeepSeaTest). A ray on the left, two turtles on the right, and two more rays over the roof.
          Route(V3(-16.5f, 9.6f, -6.5f), 40f, V3(5.5f, 1.1f, 9.5f), 0.20f, 0f, 0f, 0f, 0.12f, RAY, 0.28f, 1.70f, 0.8f),
          Route(V3(15.5f, 8f, -7.5f), 34f, V3(5f, 1.2f, 8.5f), 0.70f, 0.6f, 0.5f, 0.45f, 0.12f, TURTLE, 0.30f, 1.05f, 0.8f),
          Route(V3(0f, 15.2f, -9f), -30f, V3(15f, 0.9f, 6f), 0.45f, 1.4f, 0.4f, 0.05f, 0.08f, RAY, 0.24f, 1.90f, 0.9f),
          // A whale and a shark, far off, in the gap between the near towers and the rest.
          Route(V3(0f, 16f, -4f), 19f, V3(52f, 2.6f, 52f), 0.18f, 0f, 0f, 0f, 0.03f, WHALE, 0.10f, 13f, 1f),
          Route(V3(0f, 6.5f, -4f), -17f, V3(51.5f, 1.6f, 51.5f), 0.55f, 0f, 0f, 0f, 0.03f, FISH, 0.42f, 4.6f, 1f),
          // Jellyfish, hardly moving.
          Route(V3(12.2f, 5f, -2.5f), 11f, V3(1.8f, 1.1f, 3.6f), 0.30f, 0.6f, 0.6f, 1f, 0.16f, FISH, 0.22f, 1f, 0.4f),
          Route(V3(-12.1f, 5.5f, -9.5f), -9f, V3(1.9f, 0.9f, 3.4f), 0.75f, 0.6f, 0.6f, 1f, 0.16f, FISH, 0.19f, 1f, 0.4f),
      )

  private const val ROUND = 2 * PI.toFloat()

  /** The number of its own that [seed] gives a creature: 0 to 1, one of four. */
  fun own(seed: Int, which: Int): Float {
    val value = (seed + 1) * doubleArrayOf(0.6180340, 0.7548777, 0.5698403, 0.8191725)[which]
    return (value - floor(value)).toFloat()
  }

  /** Where the middle of creature [seed] on way [index] is after [time] seconds. */
  fun at(index: Int, seed: Int, time: Float): V3 {
    val route = all[index]
    val lap = lap(route, seed, time)
    val middle = on(route, lap, time)
    val next = on(route, lap + if (route.laps < 0) -0.0015f else 0.0015f, time)
    val ahead = (next - middle).let { V3(it.x, it.y * 0.7f, it.z) }.normalized()
    val right = V3(ahead.z, 0f, -ahead.x).normalized()
    val up = ahead.cross(right)
    val out = sqrt(own(seed, 2))
    val turn = own(seed, 1) * ROUND
    val k = ROUND * time / Sea.TIDE
    if (index >= SeaLife.JELLIES) {
      // Jellyfish hang upright, and bob.
      val often = floor(route.beats * (0.85f + 0.3f * own(seed, 3)) * Sea.TIDE + 0.5f)
      val turns = time / Sea.TIDE.toDouble() * often
      val beat = ((turns - floor(turns)) * 2 * PI).toFloat() + own(seed, 0) * ROUND
      val apart = 1 + 0.3f * sin(k * floor(150 + 260 * own(seed, 3)) + own(seed, 0) * ROUND)
      return middle + V3(cos(turn) * out * route.across * apart, sin(turn) * out * route.up * apart - 0.10f * sin(beat - 0.9f), 0f)
    }
    val breath = 1 + 0.3f * sin(k * floor(150 + 260 * own(seed, 3)) + own(seed, 0) * ROUND)
    return middle + right * (cos(turn) * out * route.across * breath) + up * (sin(turn) * out * route.up * breath)
  }

  /** How fast it goes there, in metres a second. */
  fun speed(index: Int, seed: Int, time: Float) = (at(index, seed, time + 0.5f) - at(index, seed, time)).length() * 2

  private fun lap(route: Route, seed: Int, time: Float): Float {
    val whole = time / Sea.TIDE.toDouble() * route.laps + route.start
    return (whole - floor(whole)).toFloat() + (own(seed, 0) - 0.5f) * route.along
  }

  private fun on(route: Route, lap: Float, time: Float): V3 {
    val own = route.start * 40
    val w = lap * ROUND
    val wide = 1 + route.uneven * (0.6f * sin(2 * w + own) + 0.4f * sin(3 * w + own * 1.7f))
    val k = ROUND * time / Sea.TIDE
    return route.middle +
        V3(
            route.reach.x * cos(w) * wide,
            route.reach.y * (0.6f * sin(2 * w + own * 2.3f) + 0.4f * sin(w + own * 0.7f)),
            route.reach.z * sin(w) * wide,
        ) +
        V3(sin(k * 97 + own), 0.5f * sin(k * 131 + own * 1.3f), sin(k * 113 + own * 2.1f)) * route.shift
  }
}

/** Builds a mesh for [Water]. [light] is what falls on a spot with a way it faces, before the water dims it. */
internal class SeaShape(private val light: (V3, V3) -> V3 = { _, _ -> WHITE }) {
  private var positions = FloatArray(30_000)
  private var normals = FloatArray(30_000)
  private var uvs = FloatArray(20_000)
  private var colours = IntArray(10_000)
  private var corners = IntArray(60_000)
  private var used = 0

  var count = 0
    private set

  val triangles
    get() = used / 3

  fun corner(at: V3, normal: V3, u: Float, v: Float, paint: V3, part: Sea.Part): Int {
    if (count == colours.size) {
      positions = positions.copyOf(count * 6)
      normals = normals.copyOf(count * 6)
      uvs = uvs.copyOf(count * 4)
      colours = colours.copyOf(count * 2)
    }
    val i = count++
    positions[i * 3] = at.x
    positions[i * 3 + 1] = at.y
    positions[i * 3 + 2] = at.z
    // Where all of an edge meets in one point there is no telling which way it faces.
    val faces = if (normal.length() > 0.5f) normal.normalized() else UP
    normals[i * 3] = faces.x
    normals[i * 3 + 1] = faces.y
    normals[i * 3 + 2] = faces.z
    uvs[i * 2] = u
    uvs[i * 2 + 1] = v
    // Lamps light themselves, and the shader lights what moves.
    val lit = if (part in LIT) light(at, normal) else WHITE
    fun byte(value: Float) = (sqrt(value.coerceIn(0f, 1f)) * 255 + 0.5f).toInt()
    colours[i] =
        (part.ordinal shl 24) or (byte(paint.x * lit.x) shl 16) or (byte(paint.y * lit.y) shl 8) or byte(paint.z * lit.z)
    return i
  }

  fun triangle(a: Int, b: Int, c: Int) {
    if (used + 3 > corners.size) corners = corners.copyOf(corners.size * 2)
    corners[used++] = a
    corners[used++] = b
    corners[used++] = c
  }

  /**
   * A curved sheet, as in [MeshBuilder.sheet]: [point] maps 0 to 1 both ways to a place. Its normals turn away from
   * [around] or towards [facing]. [uv] gives its texture coordinates.
   */
  fun sheet(
      columns: Int, rows: Int, paint: V3, part: Sea.Part = Sea.Part.Plain, around: V3? = null, facing: V3? = null,
      uv: (Float, Float) -> Pair<Float, Float> = { u, v -> u to v }, point: (Float, Float) -> V3,
  ) {
    val first = count
    val e = 0.002f
    for (row in 0..rows) for (column in 0..columns) {
      val u = column / columns.toFloat()
      val v = row / rows.toFloat()
      val at = point(u, v)
      fun slope(v: Float) = (point(u + e, v) - point(u - e, v)).cross(point(u, v + e) - point(u, v - e))
      var normal = slope(v)
      if (normal.length() < 1e-9f) normal = slope(v + if (v < 0.5f) 0.01f else -0.01f)
      normal = normal.normalized()
      val towards = if (facing != null) facing - at else at - (around ?: at)
      if (normal.dot(towards) < 0) normal = normal * -1f
      val (x, y) = uv(u, v)
      corner(at, normal, x, y, paint, part)
    }
    for (row in 0 until rows) for (column in 0 until columns) {
      val a = first + row * (columns + 1) + column
      val d = a + columns + 1
      triangle(a, a + 1, d + 1)
      triangle(a, d + 1, d)
    }
  }

  /** A pipe along a curve. */
  fun tube(
      steps: Int, radius: Float, paint: V3, sides: Int = 6, part: Sea.Part = Sea.Part.Plain,
      uv: (Float, Float) -> Pair<Float, Float> = { u, v -> u to v }, path: (Float) -> V3,
  ) {
    val first = count
    var last: V3? = null
    for (step in 0..steps) {
      val t = step / steps.toFloat()
      val at = path(t)
      val ahead = (path(t + 0.002f) - path(t - 0.002f)).normalized()
      val helper = if (kotlin.math.abs(ahead.y) > 0.9f) V3(1f, 0f, 0f) else V3(0f, 1f, 0f)
      val right = (last?.let { it - ahead * it.dot(ahead) } ?: ahead.cross(helper)).normalized()
      last = right
      val up = right.cross(ahead)
      for (side in 0..sides) {
        val angle = side * ROUND / sides
        val out = right * cos(angle) + up * sin(angle)
        val (x, y) = uv(side / sides.toFloat(), t)
        corner(at + out * radius, out, x, y, paint, part)
      }
    }
    for (step in 0 until steps) for (side in 0 until sides) {
      val a = first + step * (sides + 1) + side
      val d = a + sides + 1
      triangle(a, a + 1, d + 1)
      triangle(a, d + 1, d)
    }
  }

  fun ball(at: V3, radius: V3, paint: V3, detail: Int = 6, part: Sea.Part = Sea.Part.Plain) =
      sheet(detail * 2, detail, paint, part, around = at) { u, v ->
        val a = u * ROUND
        val b = v * PI.toFloat()
        at + V3(cos(a) * sin(b) * radius.x, cos(b) * radius.y, sin(a) * sin(b) * radius.z)
      }

  /** A flat four-sided piece from [at], along [across] and [up]. */
  fun flat(at: V3, across: V3, up: V3, paint: V3, part: Sea.Part, u: ClosedFloatingPointRange<Float> = 0f..1f, v: ClosedFloatingPointRange<Float> = 0f..1f) {
    val normal = across.cross(up).normalized()
    val a = corner(at, normal, u.start, v.start, paint, part)
    val b = corner(at + across, normal, u.endInclusive, v.start, paint, part)
    val c = corner(at + across + up, normal, u.endInclusive, v.endInclusive, paint, part)
    val d = corner(at + up, normal, u.start, v.endInclusive, paint, part)
    triangle(a, b, c)
    triangle(a, c, d)
  }

  /** Four corners in one place, which the shader spreads out to face the viewer. */
  fun square(at: V3, seed: Int, size: Float, part: Sea.Part) {
    val first = count
    for (k in 0..3) corner(at, UP, k.toFloat(), seed.toFloat(), V3(size * 10, 0f, 0f), part)
    triangle(first, first + 1, first + 3)
    triangle(first, first + 3, first + 2)
  }

  /** Copies [part] here, as creature [seed] on way [route]: the shader does the rest. */
  fun creature(part: SeaShape, route: Int, seed: Int, scale: Float = 1f, tint: V3 = WHITE) {
    val first = count
    for (i in 0 until part.count) {
      val colour = part.colours[i]
      fun paint(shift: Int) = ((colour ushr shift and 255) / 255f).let { it * it }
      corner(
          V3(part.positions[i * 3], part.positions[i * 3 + 1], part.positions[i * 3 + 2]) * scale,
          V3(part.normals[i * 3], part.normals[i * 3 + 1], part.normals[i * 3 + 2]),
          route.toFloat(), seed.toFloat(),
          V3(paint(16) * tint.x, paint(8) * tint.y, paint(0) * tint.z), Sea.Part.entries[colour ushr 24],
      )
    }
    for (i in 0 until part.used step 3) {
      triangle(first + part.corners[i], first + part.corners[i + 1], first + part.corners[i + 2])
    }
  }

  /**
   * The mesh, with one empty triangle that reaches [reach] metres every way. What swims is stored round the middle of
   * its own body, so a headset that skips what is out of view would otherwise look for it in the wrong place.
   */
  fun mesh(reach: Float = 170f): Mesh3 {
    val far = corner(V3(-reach, -reach, -reach), UP, 0f, 0f, BLACK, Sea.Part.Plain)
    corner(V3(reach, reach, reach), UP, 0f, 0f, BLACK, Sea.Part.Plain)
    triangle(far, far, far + 1)
    return Mesh3(
        positions.copyOf(count * 3), normals.copyOf(count * 3), uvs.copyOf(count * 2), colours.copyOf(count), corners.copyOf(used),
    )
  }

  /**
   * What is made of [these], cut like a cake into [slices] round [middle], and once across at [ring] metres, so that a
   * headset can skip what is out of view. Walls for which [seen] says no, with a spot on them and the way they face, are
   * left out: nobody in the room can ever see them.
   */
  fun cut(these: Set<Sea.Part>, slices: Int, middle: V3, ring: Float, seen: (V3, V3) -> Boolean): List<Mesh3> {
    fun spot(i: Int) = V3(positions[i * 3], positions[i * 3 + 1], positions[i * 3 + 2])
    fun normal(i: Int) = V3(normals[i * 3], normals[i * 3 + 1], normals[i * 3 + 2])
    val groups = java.util.TreeMap<Int, MutableList<Int>>()
    for (t in 0 until used step 3) {
      val (a, b, c) = List(3) { corners[t + it] }
      val part = Sea.Part.entries[colours[a] ushr 24]
      if (part !in these) continue
      var faces = (spot(b) - spot(a)).cross(spot(c) - spot(a))
      if (faces.length() < 1e-7f) continue
      if (faces.dot(normal(a) + normal(b) + normal(c)) < 0) faces = faces * -1f
      if (part in WALLS && !seen(spot(a), faces)) continue
      val at = (spot(a) + spot(b) + spot(c)) * (1 / 3f) - middle
      val slice = ((kotlin.math.atan2(at.x, at.z) / ROUND + 0.5f) * slices).toInt().coerceIn(0, slices - 1)
      val far = if (sqrt(at.x * at.x + at.z * at.z) > ring || part == Sea.Part.Water) slices else 0
      groups.getOrPut(far + slice) { ArrayList() } += t
    }
    return groups.values.map { triangles ->
      val moved = HashMap<Int, Int>()
      val indices = IntArray(triangles.size * 3) { i -> corners[triangles[i / 3] + i % 3].let { moved.getOrPut(it) { moved.size } } }
      val from = IntArray(moved.size).also { moved.forEach { (old, new) -> it[new] = old } }
      fun pick(values: FloatArray, parts: Int) = FloatArray(from.size * parts) { values[from[it / parts] * parts + it % parts] }
      Mesh3(pick(positions, 3), pick(normals, 3), pick(uvs, 2), IntArray(from.size) { colours[from[it]] }, indices)
    }
  }

  companion object {
    /** Closed shapes, of which only the near side shows. */
    private val WALLS = setOf(Sea.Part.Plain, Sea.Part.Windows, Sea.Part.Neon)
    private const val ROUND = 2 * PI.toFloat()
    val WHITE = V3(1f, 1f, 1f)
    private val LIT = setOf(Sea.Part.Plain, Sea.Part.Windows, Sea.Part.Kelp, Sea.Part.Seabed)
    val BLACK = V3(0f, 0f, 0f)
    val UP = V3(0f, 1f, 0f)
  }
}
