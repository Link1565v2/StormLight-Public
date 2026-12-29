package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

class V3(val x: Float, val y: Float, val z: Float) {
  operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)

  operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)

  operator fun times(s: Float) = V3(x * s, y * s, z * s)

  fun dot(o: V3) = x * o.x + y * o.y + z * o.z

  fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)

  fun length() = sqrt(dot(this))

  fun normalized(): V3 = length().let { if (it < 1e-12f) V3(0f, 1f, 0f) else this * (1 / it) }
}

/**
 * Triangle mesh. Texture coordinates carry the surface type instead of an image position: u is the
 * palette entry and v is how strongly the surface glows by itself. Colours carry the house lights
 * (see [MeshBuilder.build]) and, in alpha, how open the spot is to light from the screen.
 */
class Mesh3(
    val positions: FloatArray,
    val normals: FloatArray,
    val uvs: FloatArray,
    /** ARGB */
    val colors: IntArray,
    val indices: IntArray,
) {
  val vertexCount
    get() = positions.size / 3

  /** This and [other] as one mesh. */
  fun joined(other: Mesh3) =
      Mesh3(
          positions + other.positions, normals + other.normals, uvs + other.uvs, colors + other.colors,
          indices + IntArray(other.indices.size) { other.indices[it] + vertexCount },
      )

  /**
   * Cuts the mesh into blocks about [size] metres across, so a headset can skip the ones that are
   * out of view. Every triangle ends up in exactly one block.
   *
   * Viewers face +Z, so nearer things come first and large surfaces such as floors and walls last.
   * That way most of what is hidden is never shaded.
   */
  fun blocks(size: Float): List<Mesh3> {
    fun cell(corner: Int, axis: Int) =
        floor(
                (positions[indices[corner] * 3 + axis] +
                    positions[indices[corner + 1] * 3 + axis] +
                    positions[indices[corner + 2] * 3 + axis]) / 3 / size,
            )
            .toInt()
            .coerceIn(-5, 4) // Distant scenery is sparse, so it shares the outermost blocks.
    fun corner(i: Int) = indices[i].let { V3(positions[it * 3], positions[it * 3 + 1], positions[it * 3 + 2]) }
    fun large(i: Int) =
        (corner(i + 1) - corner(i)).cross(corner(i + 2) - corner(i)).length() > 0.04f
    val triangles =
        (indices.indices step 3)
            .groupBy { cell(it, 0) to cell(it, 2) }
            .toSortedMap(compareBy({ it.second }, { it.first }))
            .mapValues { (_, all) ->
              val (big, small) = all.partition(::large)
              small.sortedBy { positions[indices[it] * 3 + 2] } + big
            }
    val moved = IntArray(vertexCount)
    return triangles.values.map { corners ->
      moved.fill(-1)
      val used = Ints()
      val block = IntArray(corners.size * 3)
      corners.forEachIndexed { i, corner ->
        for (k in 0..2) {
          val vertex = indices[corner + k]
          if (moved[vertex] < 0) {
            moved[vertex] = used.size
            used.add(vertex)
          }
          block[i * 3 + k] = moved[vertex]
        }
      }
      fun pick(from: FloatArray, parts: Int) =
          FloatArray(used.size * parts) { from[used.data[it / parts] * parts + it % parts] }
      Mesh3(
          pick(positions, 3),
          pick(normals, 3),
          pick(uvs, 2),
          IntArray(used.size) { colors[used.data[it]] },
          block,
      )
    }
  }
}

/** Palette entries. The order must match PALETTE in theatreLighting.glsl. */
enum class Surface {
  Carpet,
  Wall,
  WallPanel,
  Ceiling,
  Seat,
  SeatFrame,
  Curtain,
  Mask,
  WarmLight,
  Ground,
  Gold,
  Plaster,
  Wood,
  Leather,
  VioletLight,
  Metal,
  PaintRed,
  PaintBlue,
  PaintCream,
  Glass,
  Rubber,
  Grass,
  Leaf,
  RedLight,
  GreenLight,
  PalaceCarpet,
  Popcorn,
  Canvas,
  PaintPurple,
  PlateWhite,
  Headlight,
  SeatBlue,
  Acoustic,
  BlueLight,
  Tomato,
  /** Black leather, as in a car. */
  Trim,
  /** Dark grey suede on a car's dash. */
  Suede,
  /** Gloss black plastic around a car's screens and switches. */
  GlossBlack,
  /** Timber boards running towards the screen. */
  Deck,
  Brick,
  Concrete,
  Linen,
  Teal,
  Rust,
  /** Grey couch cloth. */
  Flannel,
  Oak,
  Rug,
  /** A light wall. */
  Paint,
  /** The sky after sunset. */
  Dusk,
  /** Deep red velvet, for the Classic's seats and curtains. */
  Velvet,
  /** Upright walnut slats along a side wall. The shader gives them their depth. */
  Slats,
  /** A stage floor polished until it mirrors the screen. */
  Lacquer,
  /** Silk wallpaper with a woven pattern. */
  Damask,
  /** Dark felt panels with fine upright ribs. */
  Ribbed,
  /** Timber with its grain running across the room. */
  Plank,
  /** Gravel worn by cars. */
  Lane,
  /** A concrete floor scuffed and polished by many shoes. */
  WornFloor,
  /** Dark wood with its grain along the room, for armrests and counters. */
  Rail,
  /** Pale oak with its grain across the room, for furniture. */
  OakAcross,
  /** The Earth from orbit: seas, land, ice and clouds. */
  Earth,
  /** The same, as small as it is in the Moon's sky. */
  EarthFar,
  /** The Moon's grey dust. */
  Regolith,
  /** Dark blue cells that turn sunlight into power. */
  Solar,
  /** Dark bronze, worn bright where it catches the light. */
  Bronze,
  /** Polished stone, nearly black, with pale veins. */
  Slate,
  /** Deep green carpet woven with rows of shells. */
  Scallop,
  // The colours of people in a room (see AvatarColours).
  Skin1, Skin2, Skin3, Skin4, Skin5, Skin6, Skin7, Skin8, Skin9, Skin10, HairBlack, HairDark, HairBrown,
  HairChestnut, HairAuburn, HairGinger, HairBlond, HairPale, HairGrey, HairWhite, ClothWhite, ClothBlack, ClothGrey,
  ClothRed, ClothOrange, ClothYellow, ClothGreen, ClothTeal, ClothSky, ClothBlue, ClothPurple, ClothPink, ClothNavy,
  ClothBrown, IrisBrown, IrisHazel, IrisGreen, IrisBlue, IrisGrey, LipLight, LipDark, BlushLight, BlushDark,
  MouthInside,
}

/**
 * A house light. Brightness halves at [reach] metres. With [way] it is a spot that shines that way only (a length
 * of 1), fading from [full] to [edge], which are cosines of the angle from its middle.
 */
class Lamp(
    val at: V3,
    val colour: V3,
    val reach: Float,
    val way: V3? = null,
    val full: Float = 0.9f,
    val edge: Float = 0.5f,
    /** For shadows: how large the lamp is, and how close to it things no longer stand in its way. */
    val size: Float = 0.12f,
    val clear: Float = 0.3f,
)

private class Floats(size: Int = 4096) {
  var data = FloatArray(size)
  var size = 0

  fun add(value: Float) {
    if (size == data.size) data = data.copyOf(size * 2)
    data[size++] = value
  }
}

private class Ints(size: Int = 4096) {
  var data = IntArray(size)
  var size = 0

  fun add(value: Int) {
    if (size == data.size) data = data.copyOf(size * 2)
    data[size++] = value
  }
}

/** Builds rounded shapes with smooth normals. Triangles are meant to be drawn from both sides. */
class MeshBuilder(
    /** Below 1, curves get fewer steps. For things that are only seen from far away. */
    private val detail: Float = 1f,
) {
  private val positions = Floats()
  private val normals = Floats()
  private val uvs = Floats()
  private val open = Floats()

  /** Like [open], but to the house lights and the light all round, as [shade] finds them. */
  private val sheltered = Floats()
  private val indices = Ints()

  val vertexCount
    get() = positions.size / 3

  private fun steps(full: Int, least: Int) =
      if (full <= least) full else (full * detail).roundToInt().coerceIn(least, full)

  /** How open a spot is to its surroundings, 0 to 1. Keeps corners and gaps dark. */
  var openness: (V3) -> Float = { 1f }

  private fun vertex(p: V3, n: V3, surface: Surface, glow: Float, thin: Boolean = false): Int {
    positions.add(p.x)
    positions.add(p.y)
    positions.add(p.z)
    normals.add(n.x)
    normals.add(n.y)
    normals.add(n.z)
    uvs.add(surface.ordinal + if (thin) 0.25f else 0f) // The shader lights thin sheets from both sides.
    uvs.add(glow)
    val openness = openness(p).coerceIn(0f, 1f)
    open.add(openness)
    sheltered.add(openness)
    return vertexCount - 1
  }

  private fun cells(first: Int, columns: Int, rows: Int) {
    for (row in 0 until rows) for (column in 0 until columns) {
      val a = first + row * (columns + 1) + column
      val d = a + columns + 1
      for (i in intArrayOf(a, a + 1, d + 1, a, d + 1, d)) indices.add(i)
    }
  }

  /**
   * A curved sheet. [point] maps u and v (0 to 1) to a position. Normals turn towards [facing], or
   * away from [around] for closed shapes.
   */
  fun sheet(
      columns: Int,
      rows: Int,
      surface: Surface,
      facing: V3? = null,
      around: V3? = null,
      glow: Float = 0f,
      point: (u: Float, v: Float) -> V3,
  ) {
    val columns = steps(columns, 16) // Wheels have to stay round.
    val rows = steps(rows, 5)
    val first = vertexCount
    for (row in 0..rows) for (column in 0..columns) {
      val u = column / columns.toFloat()
      val v = row / rows.toFloat()
      val p = point(u, v)
      var normal = slope(point, u, v)
      if (normal.length() < 1e-9f) {
        // At a pole, such as the top of a sphere, borrow the direction from just beside it.
        normal = slope(point, u, v + if (v < 0.5f) 0.01f else -0.01f)
      }
      normal = normal.normalized()
      val wrong =
          if (facing != null) normal.dot(facing - p) < 0
          else around != null && normal.dot(p - around) < 0
      vertex(p, if (wrong) normal * -1f else normal, surface, glow, thin = true)
    }
    cells(first, columns, rows)
  }

  private fun slope(point: (Float, Float) -> V3, u: Float, v: Float): V3 {
    val e = 0.002f
    return (point(u + e, v) - point(u - e, v)).cross(point(u, v + e) - point(u, v - e))
  }

  /** A flat rectangle, divided so that light can vary across it. */
  fun wall(corner: V3, across: V3, up: V3, surface: Surface, facing: V3, step: Float = 0.4f) =
      sheet(
          max(1, (across.length() / step).toInt()),
          max(1, (up.length() / step).toInt()),
          surface,
          facing,
      ) { u, v ->
        corner + across * u + up * v
      }

  /**
   * A box with rounded edges. [smooth] is the number of steps around each edge, [inner] how often
   * the flat parts are divided along x, y and z. [warp] can bend the result.
   */
  fun pillow(
      centre: V3,
      half: V3,
      radius: Float,
      surface: Surface,
      smooth: Int = 2,
      inner: Triple<Int, Int, Int> = Triple(0, 0, 0),
      glow: Float = 0f,
      warp: ((V3) -> V3)? = null,
  ) {
    val smooth = steps(smooth, 1)
    val halves = floatArrayOf(half.x, half.y, half.z)
    // Without any smoothing this is a plain box, so the edges have to meet.
    val r = if (smooth == 0) 0.0005f else minOf(radius, halves.min() * 0.999f)
    val lines =
        inner.toList().map { steps(it, 2) }.mapIndexed { axis, parts ->
          val flat = halves[axis] - r
          val corner = List(smooth) { r * tan(PI.toFloat() / 4 * (1 - it / smooth.toFloat())) }
          val middle = List(parts + 2) { -flat + 2 * flat * it / (parts + 1) }
          corner.map { -flat - it } + middle + corner.reversed().map { flat + it }
        }
    for (axis in 0..2) for (side in floatArrayOf(-1f, 1f)) {
      val across = lines[(axis + 1) % 3]
      val along = lines[(axis + 2) % 3]
      val first = vertexCount
      for (b in along) for (a in across) {
        val p = FloatArray(3)
        p[axis] = side * halves[axis]
        p[(axis + 1) % 3] = a
        p[(axis + 2) % 3] = b
        val core = FloatArray(3) { p[it].coerceIn(-(halves[it] - r), halves[it] - r) }
        val n = V3(p[0] - core[0], p[1] - core[1], p[2] - core[2]).normalized()
        val at = centre + V3(core[0], core[1], core[2]) + n * r
        if (warp == null) vertex(at, n, surface, glow)
        else vertex(warp(at), bend(warp, at, n), surface, glow)
      }
      cells(first, across.size - 1, along.size - 1)
    }
  }

  /** The normal after bending, from how the bend stretches space around the point. */
  private fun bend(warp: (V3) -> V3, p: V3, n: V3): V3 {
    val e = 0.002f
    val x = warp(p + V3(e, 0f, 0f)) - warp(p - V3(e, 0f, 0f))
    val y = warp(p + V3(0f, e, 0f)) - warp(p - V3(0f, e, 0f))
    val z = warp(p + V3(0f, 0f, e)) - warp(p - V3(0f, 0f, e))
    return (y.cross(z) * n.x + z.cross(x) * n.y + x.cross(y) * n.z).normalized()
  }

  /** Like [lathe], but with a smooth curve through the profile points. */
  fun vase(
      base: V3,
      profile: List<Pair<Float, Float>>,
      surface: Surface,
      sides: Int = 18,
      glow: Float = 0f,
  ) {
    fun at(i: Int) = profile[i.coerceIn(profile.indices)].let { V3(it.first, it.second, 0f) }
    val middle = base + V3(0f, (profile.first().second + profile.last().second) / 2, 0f)
    sheet(sides, (profile.size - 1) * 4, surface, around = middle, glow = glow) { u, v ->
      val along = v.coerceIn(0f, 1f) * (profile.size - 1)
      val i = along.toInt().coerceAtMost(profile.size - 2)
      val t = along - i
      val (a, b, c, d) = listOf(at(i - 1), at(i), at(i + 1), at(i + 2))
      val bend = (a * -1f + c) * t + (a * 2f - b * 5f + c * 4f - d) * (t * t) +
          (a * -1f + b * 3f - c * 3f + d) * (t * t * t)
      val p = b + bend * 0.5f
      val angle = u * 2 * PI.toFloat()
      base + V3(p.x * cos(angle), p.y, p.x * sin(angle))
    }
  }

  /** Spins a profile of (radius, height) points around a vertical axis. */
  fun lathe(
      base: V3,
      profile: List<Pair<Float, Float>>,
      surface: Surface,
      sides: Int = 16,
      glow: Float = 0f,
      ripple: (Float) -> Float = { 1f },
  ) {
    for ((low, high) in profile.zipWithNext()) {
      val middle = base + V3(0f, (low.second + high.second) / 2, 0f)
      sheet(sides, 1, surface, around = middle, glow = glow) { u, v ->
        val angle = u * 2 * PI.toFloat()
        val radius = (low.first + (high.first - low.first) * v) * ripple(angle)
        val y = low.second + (high.second - low.second) * v
        base + V3(radius * cos(angle), y, radius * sin(angle))
      }
    }
  }

  fun ball(centre: V3, radius: V3, surface: Surface, detail: Int = 8, glow: Float = 0f) =
      sheet(detail * 2, detail, surface, around = centre, glow = glow) { u, v ->
        val a = u * 2 * PI.toFloat()
        val b = v * PI.toFloat()
        centre + V3(cos(a) * sin(b) * radius.x, cos(b) * radius.y, sin(a) * sin(b) * radius.z)
      }

  /** A pipe along a curve. */
  fun tube(
      steps: Int,
      radius: Float,
      surface: Surface,
      sides: Int = 8,
      glow: Float = 0f,
      path: (Float) -> V3,
  ) {
    val steps = steps(steps, 4)
    val sides = steps(sides, 4)
    val first = vertexCount
    // Carried along the curve, so the pipe never twists.
    var last: V3? = null
    for (step in 0..steps) {
      val t = step / steps.toFloat()
      val middle = path(t)
      val ahead = (path(t + 0.002f) - path(t - 0.002f)).normalized()
      val helper = if (abs(ahead.y) > 0.9f) V3(1f, 0f, 0f) else V3(0f, 1f, 0f)
      val right = (last?.let { it - ahead * it.dot(ahead) } ?: ahead.cross(helper)).normalized()
      last = right
      val up = right.cross(ahead)
      for (side in 0..sides) {
        val angle = side * 2 * PI.toFloat() / sides
        val out = right * cos(angle) + up * sin(angle)
        vertex(middle + out * radius, out, surface, glow)
      }
    }
    cells(first, sides, steps)
  }

  /** Copies another shape here, turned by [yaw] to the viewer's right. */
  fun add(part: MeshBuilder, at: V3, yaw: Float = 0f) {
    val c = cos(yaw)
    val s = sin(yaw)
    val first = vertexCount
    for (i in 0 until part.vertexCount) {
      for ((from, to, offset) in
          listOf(
              Triple(part.positions, positions, at),
              Triple(part.normals, normals, ORIGIN),
          )) {
        val x = from.data[i * 3]
        val z = from.data[i * 3 + 2]
        to.add(x * c + z * s + offset.x)
        to.add(from.data[i * 3 + 1] + offset.y)
        to.add(z * c - x * s + offset.z)
      }
      uvs.add(part.uvs.data[i * 2])
      uvs.add(part.uvs.data[i * 2 + 1])
      open.add(part.open.data[i])
      sheltered.add(part.sheltered.data[i])
    }
    for (i in 0 until part.indices.size) indices.add(first + part.indices.data[i])
  }

  /** Swaps every surface that has a cheaper one in [to] for that. */
  fun swap(to: Map<Surface, Surface>) {
    for (i in 0 until vertexCount) {
      val kind = uvs.data[i * 2].toInt()
      to[Surface.entries[kind]]?.let { uvs.data[i * 2] += it.ordinal - kind }
    }
  }

  /**
   * Darkens every corner by what [by] hides from it: of the screen, whose parts are at [screen], as far as
   * [reach] metres go, and of the light all round, within [near] metres. Leaves out what is further than [within]
   * from the middle. [painted] is how much of the shade painted by hand stays, 1 for all of it.
   */
  fun shade(
      by: Shadows,
      screen: List<V3>,
      reach: Float,
      near: Float,
      within: Float = Float.MAX_VALUE,
      painted: Float = 1f,
  ) {
    val spots = spots()
    Shadows.each(vertexCount) { i ->
        if (i % Baked.every != 0) return@each
        val p = V3(spots[i * 3], spots[i * 3 + 1], spots[i * 3 + 2])
        if (max(abs(p.x), abs(p.z)) > within) return@each
        if (painted != 1f) {
          open.data[i] = open.data[i].pow(painted)
          sheltered.data[i] = sheltered.data[i].pow(painted)
        }
        val n = V3(normals.data[i * 3], normals.data[i * 3 + 1], normals.data[i * 3 + 2])
        val round = by.openness(p, n, near)
        sheltered.data[i] *= round
        // Light from the screen also bounces in where the screen itself can't be seen.
        open.data[i] *= 0.3f * round + 0.7f * by.seen(p, n, screen, reach) * (0.5f + 0.5f * round)
      }
  }

  /**
   * Where to follow rays from for each corner: a little inwards from the edge of its own triangles. A corner is
   * often just inside whatever it touches, and would darken all of the surface next to it.
   */
  private fun spots(): FloatArray {
    val spots = FloatArray(vertexCount * 3)
    val shares = IntArray(vertexCount)
    for (t in 0 until indices.size step 3) for (k in 0..2) {
      val corner = indices.data[t + k]
      shares[corner]++
      for (axis in 0..2) for (other in 0..2) spots[corner * 3 + axis] += positions.data[indices.data[t + other] * 3 + axis] / 3
    }
    for (i in 0 until vertexCount) {
      val p = V3(positions.data[i * 3], positions.data[i * 3 + 1], positions.data[i * 3 + 2])
      val n = V3(normals.data[i * 3], normals.data[i * 3 + 1], normals.data[i * 3 + 2])
      val share = max(1, shares[i])
      val towards = V3(spots[i * 3] / share, spots[i * 3 + 1] / share, spots[i * 3 + 2] / share) - p
      val along = towards - n * (towards.x * n.x + towards.y * n.y + towards.z * n.z)
      val length = along.length()
      val spot = if (length < 1e-5f) p else p + along * (min(INWARDS, length * 0.4f) / length)
      spots[i * 3] = spot.x
      spots[i * 3 + 1] = spot.y
      spots[i * 3 + 2] = spot.z
    }
    return spots
  }

  /** Where in [indices] the parts from [unshaded] are: from, until. */
  private val clear = ArrayList<IntRange>()

  /** What [parts] adds throws no shadow: for things too thin for a mesh to hold their shadow in one piece. */
  fun unshaded(parts: MeshBuilder.() -> Unit) {
    val from = indices.size
    parts()
    clear += from until indices.size
  }

  /**
   * What has been built so far, without any light on it. Only what is [within] so many metres of the middle, and
   * without triangles so [tiny], in square metres, that they throw no shadow worth following a ray for.
   */
  fun shape(within: Float = Float.MAX_VALUE, tiny: Float = 0f): Mesh3 {
    val whole = finished(IntArray(vertexCount))
    if (within == Float.MAX_VALUE) return whole
    fun corner(i: Int) = V3(whole.positions[i * 3], whole.positions[i * 3 + 1], whole.positions[i * 3 + 2])
    val near = Ints()
    for (t in whole.indices.indices step 3) {
      if (clear.any { t in it }) continue
      val (a, b, c) = List(3) { corner(whole.indices[t + it]) }
      if (listOf(a, b, c).any { max(abs(it.x), abs(it.z)) > within }) continue
      if ((b - a).cross(c - a).length() / 2 < tiny) continue
      for (k in 0..2) near.add(whole.indices[t + k])
    }
    return Mesh3(whole.positions, whole.normals, whole.uvs, whole.colors, near.data.copyOf(near.size))
  }

  /** What [shade] found for each corner, to be stored: two bytes each. */
  fun shadeBytes() =
      ByteArray(vertexCount * 2) { i -> byte((if (i % 2 == 0) open else sheltered).data[i / 2]).toByte() }

  /** Takes over what [shadeBytes] gave for this same shape. */
  fun shadeFrom(bytes: ByteArray) {
    for (i in bytes.indices) (if (i % 2 == 0) open else sheltered).data[i / 2] = (bytes[i].toInt() and 255) / 255f
  }

  /**
   * Finishes the mesh and stores the light that [lamps] and the [ambient] glow of the room throw on
   * each corner. Light is stored as its square root over three, to fit in 8 bits. What is in [by] stops
   * the light of the lamps.
   */
  fun build(lamps: List<Lamp>, ambient: V3, by: Shadows? = null): Mesh3 {
    val colors = IntArray(vertexCount)
    val spots = if (by == null) null else spots()
    Shadows.each(vertexCount) { i ->
      if (by != null && i % Baked.every != 0) return@each
      val px = positions.data[i * 3]
      val py = positions.data[i * 3 + 1]
      val pz = positions.data[i * 3 + 2]
      val nx = normals.data[i * 3]
      val ny = normals.data[i * 3 + 1]
      val nz = normals.data[i * 3 + 2]
      val sky = 0.7f + 0.3f * ny + 0.12f * abs(nx) - 0.1f * nz
      var r = ambient.x * sky
      var g = ambient.y * sky
      var b = ambient.z * sky
      for (lamp in lamps) {
        val x = lamp.at.x - px
        val y = lamp.at.y - py
        val z = lamp.at.z - pz
        val squared = x * x + y * y + z * z
        val reach = lamp.reach * lamp.reach
        if (squared > reach * 60) continue
        val away = sqrt(squared + 1e-6f)
        val angle = (x * nx + y * ny + z * nz) / away
        var strength = max(0f, (angle + 0.15f) / 1.15f) * reach / (reach + squared)
        lamp.way?.let { strength *= ease(lamp.edge, lamp.full, -(x * it.x + y * it.y + z * it.z) / away) }
        if (by != null && spots != null && strength > 0.012f) {
          strength *= by.lit(V3(spots[i * 3], spots[i * 3 + 1], spots[i * 3 + 2]), V3(nx, ny, nz), lamp, many = strength > 0.05f)
        }
        r += lamp.colour.x * strength
        g += lamp.colour.y * strength
        b += lamp.colour.z * strength
      }
      val spot = sheltered.data[i]
      colors[i] =
          (byte(open.data[i]) shl 24) or
              (byte(sqrt(r * spot / 3)) shl 16) or
              (byte(sqrt(g * spot / 3)) shl 8) or
              byte(sqrt(b * spot / 3))
    }
    return finished(colors)
  }

  /** The mesh with the light on each corner already known. */
  fun finished(colors: IntArray) =
      Mesh3(
          positions.data.copyOf(positions.size),
          normals.data.copyOf(normals.size),
          uvs.data.copyOf(uvs.size),
          colors,
          indices.data.copyOf(indices.size),
      )

  fun scene(lamps: List<Lamp>, ambient: V3) = Scene(build(lamps, ambient), lamps, ambient)

  private fun byte(value: Float) = (value.coerceIn(0f, 1f) * 255 + 0.5f).toInt()

  companion object {
    val ORIGIN = V3(0f, 0f, 0f)
    private const val INWARDS = 0.03f
  }
}

/** 0 below [from], 1 above [to], and smooth between. */
internal fun ease(from: Float, to: Float, value: Float): Float {
  val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
  return t * t * (3 - 2 * t)
}
