package app.stormlight.cinema

import java.util.stream.IntStream
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Works out what a shape hides from light, so that shadows can be stored in the corners of a mesh and cost nothing
 * while a film plays. The shape's triangles are sorted into cubes of [cell] metres, which a ray steps through.
 */
class Shadows(mesh: Mesh3, private val cell: Float = cellFor(mesh)) {
  private val at = mesh.positions
  private val corners = mesh.indices
  private val low = FloatArray(3) { Float.MAX_VALUE }
  private val size = IntArray(3)

  /** The triangles in cube i are [inside] from starts[i] until starts[i + 1]. */
  private val starts: IntArray
  private val inside: IntArray

  init {
    val high = FloatArray(3) { -Float.MAX_VALUE }
    for (i in 0 until corners.size * 3) {
      val value = at[corners[i / 3] * 3 + i % 3]
      low[i % 3] = min(low[i % 3], value)
      high[i % 3] = max(high[i % 3], value)
    }
    for (k in 0..2) {
      low[k] -= 0.01f
      size[k] = ((high[k] + 0.01f - low[k]) / cell).toInt() + 1
    }
    val counts = IntArray(size[0] * size[1] * size[2] + 1)
    cubes { cube, _ -> counts[cube + 1]++ }
    for (i in 1 until counts.size) counts[i] += counts[i - 1]
    starts = counts
    inside = IntArray(counts.last())
    val next = counts.copyOf()
    cubes { cube, triangle -> inside[next[cube]++] = triangle }
  }

  private fun cubes(each: (cube: Int, triangle: Int) -> Unit) {
    for (t in corners.indices step 3) {
      val a = corners[t] * 3
      val b = corners[t + 1] * 3
      val c = corners[t + 2] * 3
      fun from(k: Int) = ((min(at[a + k], min(at[b + k], at[c + k])) - low[k]) / cell).toInt()
      fun to(k: Int) = ((max(at[a + k], max(at[b + k], at[c + k])) - low[k]) / cell).toInt()
      for (x in from(0)..to(0)) for (y in from(1)..to(1)) for (z in from(2)..to(2)) {
        each((z * size[1] + y) * size[0] + x, t)
      }
    }
  }

  /** How far a ray from ([x], [y], [z]) along (dx, dy, dz), which has a length of 1, gets: at most [reach]. */
  fun free(x: Float, y: Float, z: Float, dx: Float, dy: Float, dz: Float, reach: Float): Float {
    // The stretch of the ray within the box round everything.
    var near = 0f
    var far = reach
    for (k in 0..2) {
      val o = if (k == 0) x else if (k == 1) y else z
      val d = if (k == 0) dx else if (k == 1) dy else dz
      val high = low[k] + size[k] * cell
      if (abs(d) < 1e-6f) {
        if (o < low[k] || o >= high) return reach
      } else {
        val a = (low[k] - o) / d
        val b = (high - o) / d
        near = max(near, min(a, b))
        far = min(far, max(a, b))
      }
    }
    if (near >= far) return reach
    fun cube(value: Float, k: Int) = ((value - low[k]) / cell).toInt().coerceIn(0, size[k] - 1)
    var cx = cube(x + dx * near, 0)
    var cy = cube(y + dy * near, 1)
    var cz = cube(z + dz * near, 2)
    val sx = if (dx > 0) 1 else -1
    val sy = if (dy > 0) 1 else -1
    val sz = if (dz > 0) 1 else -1
    fun first(o: Float, d: Float, c: Int, k: Int) =
        if (abs(d) < 1e-6f) Float.MAX_VALUE else (low[k] + (c + if (d > 0) 1 else 0) * cell - o) / d
    var tx = first(x, dx, cx, 0)
    var ty = first(y, dy, cy, 1)
    var tz = first(z, dz, cz, 2)
    val gx = if (abs(dx) < 1e-6f) Float.MAX_VALUE else cell / abs(dx)
    val gy = if (abs(dy) < 1e-6f) Float.MAX_VALUE else cell / abs(dy)
    val gz = if (abs(dz) < 1e-6f) Float.MAX_VALUE else cell / abs(dz)
    var best = reach
    while (true) {
      val i = (cz * size[1] + cy) * size[0] + cx
      for (n in starts[i] until starts[i + 1]) best = min(best, hit(inside[n], x, y, z, dx, dy, dz))
      val leaves = min(tx, min(ty, tz))
      if (best <= leaves || leaves >= far) return best
      if (tx <= ty && tx <= tz) {
        cx += sx
        tx += gx
        if (cx !in 0 until size[0]) return best
      } else if (ty <= tz) {
        cy += sy
        ty += gy
        if (cy !in 0 until size[1]) return best
      } else {
        cz += sz
        tz += gz
        if (cz !in 0 until size[2]) return best
      }
    }
  }

  private fun hit(t: Int, x: Float, y: Float, z: Float, dx: Float, dy: Float, dz: Float): Float {
    val a = corners[t] * 3
    val b = corners[t + 1] * 3
    val c = corners[t + 2] * 3
    val ux = at[b] - at[a]; val uy = at[b + 1] - at[a + 1]; val uz = at[b + 2] - at[a + 2]
    val vx = at[c] - at[a]; val vy = at[c + 1] - at[a + 1]; val vz = at[c + 2] - at[a + 2]
    val px = dy * vz - dz * vy; val py = dz * vx - dx * vz; val pz = dx * vy - dy * vx
    val scale = ux * px + uy * py + uz * pz
    if (abs(scale) < 1e-10f) return Float.MAX_VALUE
    val ox = x - at[a]; val oy = y - at[a + 1]; val oz = z - at[a + 2]
    val u = (ox * px + oy * py + oz * pz) / scale
    if (u < 0f || u > 1f) return Float.MAX_VALUE
    val qx = oy * uz - oz * uy; val qy = oz * ux - ox * uz; val qz = ox * uy - oy * ux
    val v = (dx * qx + dy * qy + dz * qz) / scale
    if (v < 0f || u + v > 1f) return Float.MAX_VALUE
    val away = (vx * qx + vy * qy + vz * qz) / scale
    return if (away > 0f) away else Float.MAX_VALUE
  }

  /** How open a spot facing [n] is to light from all round, 0 to 1. Only what is within [reach] metres darkens it. */
  fun openness(p: V3, n: V3, reach: Float): Float {
    val side = n.cross(if (abs(n.y) > 0.9f) V3(1f, 0f, 0f) else V3(0f, 1f, 0f)).normalized()
    val up = side.cross(n)
    var sum = 0f
    for (way in WAYS) {
      val d = side * way.x + up * way.y + n * way.z
      val free = free(p.x + n.x * LIFT, p.y + n.y * LIFT, p.z + n.z * LIFT, d.x, d.y, d.z, reach) / reach
      sum += free * (2 - free)
    }
    return sum / WAYS.size
  }

  /** The part of [targets] that can be seen from a spot facing [n], as far as things within [reach] metres go. */
  fun seen(p: V3, n: V3, targets: List<V3>, reach: Float): Float {
    var sum = 0
    for (target in targets) {
      val from = p + n * LIFT
      val d = target - from
      val far = min(reach, d.length())
      val way = d.normalized()
      if (free(from.x, from.y, from.z, way.x, way.y, way.z, far) >= far) sum++
    }
    return sum / targets.size.toFloat()
  }

  /**
   * The part of a [lamp] that can be seen from a spot facing [n]. Lamps have a size, so shadows get soft edges.
   * The last stretch is left out: that is the lamp itself, or what it is fixed to.
   */
  fun lit(p: V3, n: V3, lamp: Lamp, many: Boolean): Float {
    val from = p + n * LIFT
    var sum = 0f
    val rays = if (many) ROUND.size else 1
    for (i in 0 until rays) {
      val d = lamp.at + (if (many) ROUND[i] * lamp.size else ORIGIN) - from
      val away = d.length()
      val far = away - lamp.clear
      if (far <= 0f) {
        sum++
        continue
      }
      if (free(from.x, from.y, from.z, d.x / away, d.y / away, d.z / away, far) >= far) sum++
    }
    return sum / rays
  }

  companion object {
    private val ORIGIN = V3(0f, 0f, 0f)

    /** The corners of a box round the middle of a lamp. */
    private val ROUND = List(8) { V3(if (it and 1 == 0) -1f else 1f, if (it and 2 == 0) -1f else 1f, if (it and 4 == 0) -1f else 1f) }

    /** Small cubes for a small shape. For a large one no more than memory allows. */
    private fun cellFor(mesh: Mesh3): Float {
      var room = 1f
      for (k in 0..2) {
        var low = Float.MAX_VALUE
        var high = -Float.MAX_VALUE
        for (i in mesh.indices) {
          low = min(low, mesh.positions[i * 3 + k])
          high = max(high, mesh.positions[i * 3 + k])
        }
        room *= high - low + 0.1f
      }
      return max(0.12f, cbrt(room / 1_500_000f))
    }

    /** Rays leave a little above a surface, so it never shades itself. */
    private const val LIFT = 0.012f

    /** Spread so that each stands for as much of the light on a surface as the others. The same everywhere, so nothing is speckled. */
    private const val RAYS = 48
    private val WAYS =
        List(RAYS) { i ->
          val out = sqrt((i + 0.5f) / RAYS)
          val angle = i * 2.399963f
          V3(cos(angle) * out, sin(angle) * out, sqrt(1 - out * out))
        }

    /** Calls [work] for each number below [count], on as many threads as there are cores to spare. */
    internal fun each(count: Int, work: (Int) -> Unit) = IntStream.range(0, count).parallel().forEach(work)

  }
}
