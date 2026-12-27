package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

private const val TURN = 2 * PI.toFloat()

/**
 * A purple Australian sports ute, facing +Z with the middle of the car at the origin. The body is a
 * set of curves along the car, so panels, lights and grilles all sit on the same skin.
 */
internal fun ute(detail: Float = 1f, inside: Boolean = false): MeshBuilder = Ute(detail, inside).build()

/**
 * [inside]: for a viewer in the driver's seat. The cabin gets its interior, and the windows are
 * down: glass here is a dark solid tint, which nobody could see out through.
 */
private class Ute(private val detail: Float, private val inside: Boolean) {
  private val m = MeshBuilder(detail)
  private val paint = Surface.PaintPurple
  private val centre = V3(0f, 0.6f, 0f)

  fun build(): MeshBuilder {
    m.openness = { 0.25f + 0.75f * ease(0.05f, 0.6f, it.y) }
    panels()
    cabin()
    if (inside) interior()
    tray()
    front()
    rear()
    for (side in floatArrayOf(-1f, 1f)) {
      sideDetails(side)
      for (z in floatArrayOf(REAR_AXLE, FRONT_AXLE)) wheel(side, z)
    }
    return m
  }

  // These panels already split at each crease. Thin the spans between them.
  private fun span(full: Int, minimum: Int = 1) =
      (full * detail + 0.5f).toInt().coerceIn(minimum, full)

  // ---- The skin ----

  /** A smooth line through measured points, given as place along the car, then height. */
  private fun curve(points: List<Pair<Float, Float>>, z: Float): Float {
    if (z <= points.first().first) return points.first().second
    if (z >= points.last().first) return points.last().second
    val i = points.indexOfLast { it.first <= z }.coerceAtMost(points.size - 2)
    fun slope(a: Int, b: Int) = (points[b].second - points[a].second) / (points[b].first - points[a].first)
    fun tangent(k: Int) =
        when (k) {
          0 -> slope(0, 1)
          points.size - 1 -> slope(k - 1, k)
          else -> {
            val before = slope(k - 1, k)
            val after = slope(k, k + 1)
            // Level at peaks and dips, so the line never overshoots.
            if (before * after <= 0) 0f else 2 * before * after / (before + after)
          }
        }
    val (z0, y0) = points[i]
    val (z1, y1) = points[i + 1]
    val gap = z1 - z0
    val t = (z - z0) / gap
    val t2 = t * t
    val t3 = t2 * t
    return (2 * t3 - 3 * t2 + 1) * y0 + (t3 - 2 * t2 + t) * gap * tangent(i) +
        (3 * t2 - 2 * t3) * y1 + (t3 - t2) * gap * tangent(i + 1)
  }

  /** Height of the top of the side panels: tray rail, window line, then front guard. */
  private fun belt(z: Float): Float = curve(BELT, z)

  /** The bumper sweeps up behind the rear wheels. */
  private fun bottom(z: Float) = SILL + (0.08f + 0.07f * ease(-1.75f, -2.36f, z)) * ease(-1.0f, -1.7f, z)

  private fun halfWidth(z: Float): Float {
    val front = ((z - 1.2f) / 0.92f).coerceAtLeast(0f).pow(2.2f)
    val back = ((-1.7f - z) / 0.66f).coerceAtLeast(0f).pow(2f)
    return 0.945f - 0.105f * front - 0.07f * back
  }

  /** Half the body's width at a height: tucked in at the sill, rounded at the shoulder. */
  private fun bodyX(z: Float, y: Float): Float {
    val v = ((y - SILL) / (belt(z) - SILL)).coerceIn(0f, 1.1f)
    val profile =
        if (v < 0.35f) 1 - 0.05f * (1 - v / 0.35f).pow(2) else 1 - 0.055f * ((v - 0.35f) / 0.65f).pow(2.5f)
    var flare = 0f
    for (axle in floatArrayOf(REAR_AXLE, FRONT_AXLE)) {
      val away = sqrt((z - axle).pow(2) + (y - HUB).pow(2))
      flare += 0.022f * exp(-((away - ARCH) / 0.045f).pow(2))
      flare += 0.028f * exp(-((z - axle) / 0.40f).pow(2) - ((y - 0.80f) / 0.11f).pow(2))
    }
    // A shallow scoop along the doors, above the skirt.
    val scoop = 0.026f * exp(-((y - 0.40f) / 0.055f).pow(2)) * ease(1.2f, 0.9f, z) * ease(-0.95f, -0.7f, z)
    return halfWidth(z) * profile + flare - scoop
  }

  private fun outerX(z: Float, y: Float): Float {
    val top = belt(z)
    val fade = ease(top, top - 0.09f, y) * ease(TAIL, TAIL + 0.12f, z) * ease(NOSE, NOSE - 0.09f, z)
    val axle = if (z > 0f) FRONT_AXLE else REAR_AXLE
    val dz = z - axle
    val dy = y - HUB
    val radius = sqrt((dz * dz + dy * dy).coerceAtLeast(0f))
    val offset = (radius - ARCH - 0.017f) / if (axle < 0f) 0.122f else 0.100f
    val swelling = 0.044f * exp(-offset * offset)
    // Replace the narrow lip and the separate bump above it with one rolled pressing.
    val oldLip = 0.022f * exp(-((radius - ARCH) / 0.045f).pow(2))
    val oldCrown = 0.028f * exp(-(dz / 0.40f).pow(2) - ((y - 0.80f) / 0.11f).pow(2))
    val shoulder = 0.011f * (1 - ease(0f, 0.09f, abs(y - top + 0.16f)))
    val crease = 0.014f * (1 - ease(0f, 0.045f, abs(y - 0.38f))) * ease(1.2f, 0.9f, abs(z))
    return bodyX(z, y) + fade * (swelling - oldLip - oldCrown + shoulder - crease)
  }

  /** Lower edge of a panel over the wheel nearest to [z]. */
  private fun archEdge(z: Float): Float {
    val away = z - if (z > 0) FRONT_AXLE else REAR_AXLE
    return HUB + sqrt((ARCH * ARCH - away * away).coerceAtLeast(0f))
  }

  /** Spreads 0-1 across the nose, with more detail where it turns the corners. */
  private fun round(u: Float) = sin((u.coerceIn(0f, 1f) - 0.5f) * PI.toFloat())

  /** Top edge of the nose: the guards stand higher than the middle of the bonnet. */
  private fun noseTop(s: Float) = belt(NOSE) - 0.065f * (1 - abs(s).pow(2.2f))

  private fun noseZ(x: Float, y: Float): Float {
    val h = (y - SILL) / (belt(NOSE) - SILL)
    val lean = 0.10f * ((h - 0.55f) / 0.45f).coerceAtLeast(0f).pow(2)
    val chin = 0.05f * ease(0.34f, 0.0f, h)
    val across = (abs(x) / bodyX(NOSE, y)).coerceAtMost(1f)
    return NOSE + (0.44f - lean - chin) * (1 - across.pow(2.2f)).coerceAtLeast(0f).pow(0.6f)
  }

  private fun tailZ(x: Float, y: Float): Float {
    val bumper = 0.055f * ease(0.62f, 0.55f, y) - 0.05f * ease(0.46f, 0.34f, y)
    val crease = 0.022f * ease(1.03f, 1.10f, y)
    val across = (abs(x) / bodyX(TAIL, y)).coerceAtMost(1f)
    return TAIL - (0.13f + bumper + crease) * (1 - across.pow(4f)).coerceAtLeast(0f).pow(0.5f)
  }

  /**
   * A point on the front ([end] = 1) or back (-1) of the car. [s] runs from the middle (0) to the
   * corner (1) and on along the side, in metres. Negative is the left side.
   */
  private fun skin(end: Float, s: Float, y: Float): V3 {
    val start = if (end > 0) NOSE else TAIL
    val beyond = abs(s) - 1
    if (beyond <= 0) {
      val x = s * bodyX(start, y)
      return V3(x, y, if (end > 0) noseZ(x, y) else tailZ(x, y))
    }
    val z = start - end * beyond
    return V3(sign(s) * outerX(z, y), y, z)
  }

  private fun lifted(end: Float, s: Float, y: Float, lift: Float): V3 {
    val e = 0.01f
    val p = skin(end, s, y)
    val n = (skin(end, s + e, y) - skin(end, s - e, y))
        .cross(skin(end, s, y + e) - skin(end, s, y - e)).normalized()
    val out = if (n.dot(p - centre) < 0) n * -1f else n
    return p + out * lift
  }

  /** A patch on the front or back. [shape] maps 0-1 to a place on the skin. */
  private fun patch(
      end: Float,
      surface: Surface,
      lift: Float = 0.006f,
      glow: Float = 0f,
      columns: Int = 14,
      rows: Int = 6,
      sunk: Float = 0.35f,
      shape: (Float, Float) -> Pair<Float, Float>,
  ) =
      m.sheet(columns, rows, surface, around = centre, glow = glow) { u, v ->
        val (s, y) = shape(u, v)
        // Edges meet the body, so a patch looks set in instead of stuck on.
        val edge = minOf(u, 1 - u, v, 1 - v).coerceIn(0f, 0.1f) / 0.1f
        lifted(end, s, y, lift * (sunk + (1 - sunk) * edge))
      }

  private fun line(end: Float, radius: Float, surface: Surface, steps: Int = 24, at: (Float) -> Pair<Float, Float>) =
      m.tube(steps, radius, surface, 6) { t ->
        val (s, y) = at(t.coerceIn(0f, 1f))
        lifted(end, s, y, 0.004f)
      }

  private fun seam(side: Float, from: V3, to: V3) =
      m.tube(14, 0.0035f, Surface.Rubber, 4) {
        val p = from + (to - from) * it
        V3(side * (outerX(p.z, p.y) + 0.0005f), p.y, p.z)
      }

  // ---- Panels ----

  private fun forEachPanelBand(columns: Int, grip: Boolean, door: Boolean, gap: Boolean, rows: Int, point: (Float, Float) -> V3) {
    val bands = listOf(0f, 0.032f, 0.102f, 0.17f, 0.23f, 0.64f, 0.79f, 1f)
    for (i in 0 until bands.lastIndex) {
      if (grip && i == 6) {
        // Pin the cup perimeter and floor in the door mesh at all detail levels.
        val lengths = listOf(0f, 0.05f, 0.18f, 0.50f, 0.82f, 0.95f, 1f)
        for ((from, to) in lengths.zipWithNext()) for (row in 0..3) {
          fun stamp(u: Float, r: Int): V3 {
            val t = from + (to - from) * u
            val height = 0.042f * sqrt((1 - (2 * t - 1) * (2 * t - 1)).coerceAtLeast(0f))
            val low = point(t, 0.79f)
            val top = point(t, 1f)
            val y = when (r) {
              0 -> low.y
              1 -> 0.89f - height
              2 -> 0.89f
              3 -> 0.89f + height
              else -> top.y
            }
            val p = point(t, 0.79f + 0.21f * (y - low.y) / (top.y - low.y))
            val depth = if (r == 2) 0.024f * height / 0.042f else 0f
            return V3(p.x - sign(p.x) * depth, y, p.z)
          }
          m.sheet(2, 1, if (row in 1..2) Surface.Trim else paint, around = centre) { u, v ->
            val a = stamp(u, row)
            a + (stamp(u, row + 1) - a) * v
          }
        }
      } else if (door && i == 2) {
        for ((from, to) in listOf(bands[i] to 0.164f, 0.164f to bands[i + 1])) {
          m.sheet(columns, 1, if (from == 0.164f) Surface.Mask else paint, around = centre) { u, v ->
            point(u, from + (to - from) * v)
          }
        }
      } else {
        val kind = if (gap && i >= 3) Surface.Mask else paint
        m.sheet(columns, if (i == 4 || i == 6) span(rows) else if (i == 5) span(rows / 3) else 1, kind, around = centre) { u, v ->
          point(u, bands[i] + (bands[i + 1] - bands[i]) * v)
        }
      }
    }
  }

  private fun panels() {
    for (side in floatArrayOf(-1f, 1f)) {
      fun strip(from: Float, to: Float, columns: Int, arch: Boolean) {
        fun panel(u: Float, v: Float): V3 {
          // Closer together at the ends, where the arch is steep.
          val t = if (arch) u - 0.13f * sin(u * TURN) else u
          val z = from + (to - from) * t
          val low = if (arch) archEdge(z).coerceAtLeast(bottom(z)) else bottom(z)
          val rocker = if (!arch && from >= REAR_AXLE + ARCH && to <= FRONT_AXLE - ARCH)
              ease(REAR_AXLE + ARCH, REAR_AXLE + ARCH + 0.065f, z) *
                  ease(FRONT_AXLE - ARCH, FRONT_AXLE - ARCH - 0.065f, z) else 0f
          val sill = low - 0.023f * rocker
          val y = sill + (belt(z) - sill) * v
          val lip = rocker * (0.027f * (1 - ease(0.26f, 0.325f, y)) - 0.023f * (1 - ease(sill, sill + 0.022f, y)))
          val back = 1 - ease(0.004f, 0.080f, abs(z + 0.23f))
          val front = 1 - ease(0.004f, 0.105f, abs(z - 0.94f))
          val station = z + (0.060f * back + 0.020f * front) * (1 - ease(0.31f, belt(z), y))
          return V3(side * (outerX(station, y) + lip), y, station)
        }
        val gap = from == -0.233f || from == 0.937f
        forEachPanelBand(columns, from == -0.136f, from >= -0.233f && to <= 0.943f, gap, if (arch) 14 else 6, ::panel)
        // Close the underside to the wheel wells and rocker using their own stations.
        m.sheet(columns, 1, Surface.Rubber, facing = V3(0f, -4f, 0f)) { u, v ->
          val p = panel(u, 0f)
          val z = from + (to - from) * (if (arch) u - 0.13f * sin(u * TURN) else u)
          val x = if (arch) side * 0.56f else p.x
          val y = if (arch) bottom(z) else p.y
          V3(x * (1 - v), y + (bottom(z) - y) * v, p.z + (z - p.z) * v)
        }
        if (arch) m.sheet(columns, 1, Surface.Rubber, facing = V3(side * 4f, HUB, from)) { u, v ->
          val p = panel(u, 0f)
          V3(side * 0.56f, p.y + (bottom(p.z) - p.y) * v, p.z)
        }
      }
      strip(TAIL, REAR_AXLE - ARCH, 8, false)
      strip(REAR_AXLE - ARCH, REAR_AXLE + ARCH, 28, true)
      strip(REAR_AXLE + ARCH, -0.233f, 14, false)
      strip(-0.233f, -0.227f, 1, false)
      strip(-0.227f, -0.136f, 4, false)
      strip(-0.136f, 0.056f, 6, false)
      strip(0.056f, 0.937f, 16, false)
      strip(0.937f, 0.943f, 1, false)
      strip(0.943f, FRONT_AXLE - ARCH, 8, false)
      strip(FRONT_AXLE - ARCH, FRONT_AXLE + ARCH, 28, true)
      strip(FRONT_AXLE + ARCH, NOSE, 6, false)
      for (axle in floatArrayOf(REAR_AXLE, FRONT_AXLE)) {
        // Use the guard's own stations so the liner meets its edge at every detail.
        fun liner(z: Float, y: Float, v: Float) =
            V3(side * (outerX(z, y) * (1 - v) + 0.56f * v), y, z)
        m.sheet(28, 1, Surface.Rubber, facing = V3(side * 0.7f, HUB, axle)) { u, v ->
          val z = axle - ARCH + 2 * ARCH * (u - 0.13f * sin(u * TURN))
          liner(z, archEdge(z).coerceAtLeast(bottom(z)), v)
        }
        for (z in listOf(axle - ARCH, axle + ARCH)) {
          m.sheet(1, 1, Surface.Rubber, facing = V3(side * 0.7f, HUB, axle)) { u, v ->
            liner(z, bottom(z) + (archEdge(z).coerceAtLeast(bottom(z)) - bottom(z)) * u, v)
          }
        }
      }
    }
    // Follow each press line with an edge even at the coarsest detail.
    val folds = listOf(0f, 0.34f, 0.39f, 0.67f, 0.73f, 0.94f, 0.947f, 1f)
    val cuts = listOf(0.012f, 0.014f, 0.034f, 0.024f, 0.009f, 0.003f, 0.003f, 0f)
    for (side in floatArrayOf(-1f, 1f)) for (i in 0 until folds.lastIndex) {
      fun bonnet(u: Float, v: Float): V3 {
        val a = folds[i] + (folds[i + 1] - folds[i]) * u
        val along = v.coerceIn(0f, 1f)
        val cowl = 1.15f + 0.13f * (1 - a * a)
        val s = side * (a + 0.11f * sin(a * PI.toFloat()) * along)
        val bulge = noseZ(s * bodyX(NOSE, noseTop(s)), noseTop(s)) - NOSE
        // Trim the original crown at the cowl. The folds only take height away.
        val run = NOSE - BONNET
        val gap = cowl - BONNET
        val start = 2 * gap / (run + sqrt((run * run + 4 * bulge * gap).coerceAtLeast(0f)))
        val t = start + (1 - start) * along
        val zs = BONNET + run * t
        val dip = (belt(NOSE) - noseTop(s)) * t * t * t
        val x = s * bodyX(zs, belt(zs) - dip)
        val crown = 0.05f * (1 - abs(s).pow(3)) * (1 - t.coerceAtLeast(0f).pow(4))
        val cut = cuts[i] + (cuts[i + 1] - cuts[i]) * u
        val y = belt(zs) - dip + crown - cut * (1 - along) * (1 - 0.5f * along)
        val join = 1 - ease(0f, 0.18f, along)
        val footY = roof(1.15f) + 0.028f * (1 - 0.9f * a * a)
        val footX = side * a * cabinX(1.15f, roof(1.15f))
        return V3(x + (footX - x) * join, y + (minOf(footY, y) - y) * join,
            zs + bulge * t * t)
      }
      m.sheet(4, 1, Surface.Rubber, facing = V3(0f, 2f, -4f)) { u, v ->
        val edge = bonnet(u, 0f)
        val a = folds[i] + (folds[i + 1] - folds[i]) * u
        val y = roof(1.15f) + 0.028f * (1 - 0.9f * a * a)
        V3(edge.x, edge.y + (y - edge.y) * v, edge.z)
      }
      for ((from, to) in listOf(0f to 0.006f, 0.006f to 0.995f, 0.995f to 1f)) {
        val cover = if (i == 5 || i < 5 && (from == 0f || to == 1f)) Surface.Rubber else paint
        m.sheet(4, if (from == 0.006f) 16 else 1, cover, facing = V3(0f, 60f, 2f)) { u, v ->
          bonnet(u, from + (to - from) * v)
        }
      }
    }
    // The shelf, gate, plate pocket and cap share edges in the rear pressing.
    val heights = listOf(bottom(TAIL), 0.46f, 0.545f, 0.568f, 0.576f, 0.649f,
        0.669f, 0.892f, 0.912f, 1.075f, 1.084f, belt(TAIL))
    for (side in floatArrayOf(-1f, 1f)) for (i in 0 until heights.lastIndex) {
      fun rearPoint(row: Int, column: Int, u: Float): V3 {
        val y = heights[row]
        val pocket = 0.453f + 0.104f * ease(0.649f, 0.912f, y)
        val widths = listOf(0f, pocket - 0.043f, pocket, 0.779f, 0.788f, 1f)
        val s = widths[column] + (widths[column + 1] - widths[column]) * u
        val corner = ease(0.66f, 0.88f, s) * (1 - ease(0.89f, 1f, s))
        val rise = if (row in 1..4) 0.068f * ease(0.70f, 0.91f, s) else 0f
        val p = skin(-1f, side * s, y + rise)
        val gate = 1 - ease(0.779f, 0.788f, s)
        val cut = if (row == 0) 0.057f * (1 - ease(0.092f, 0.134f, abs(abs(p.x) - 0.55f))) else 0f
        val depth = when (row) {
          1 -> -0.018f
          2 -> -0.035f
          3 -> -0.010f
          6, 7 -> 0.026f * (1 - ease(pocket - 0.043f, pocket, s))
          9 -> 0.012f
          else -> 0f
        }
        val flare = if (row in 1..3) 0.026f * corner else 0f
        return V3(p.x, p.y + cut, p.z + gate * depth - flare)
      }
      for (j in 0..4) {
        val surface = if (((i == 3 || i == 9) && j < 4) || (j == 3 && i in 4..9)) Surface.Rubber else paint
        m.sheet(if (j == 1) 4 else if (j == 3) 1 else span(12, 4), if (i < 3) 3 else 1, surface, around = centre) { u, v ->
          val a = rearPoint(i, j, u)
          val p = a + (rearPoint(i + 1, j, u) - a) * v
          val roll = if (i in 0..2) 0.010f * (1 - ease(0.74f, 0.87f, abs(p.x))) else 0f
          V3(p.x, p.y, p.z - roll * sin(PI.toFloat() * v))
        }
      }
    }
    for (side in floatArrayOf(-1f, 1f)) m.sheet(32, 1, paint, facing = V3(0f, -4f, -2f)) { u, v ->
      val p = skin(-1f, side * u, bottom(TAIL))
      val cut = 0.057f * (1 - ease(0.092f, 0.134f, abs(abs(p.x) - 0.55f)))
      V3(p.x, p.y + cut * (1 - v), p.z + (TAIL - p.z) * v)
    }
  }

  // ---- Cabin ----

  /** The edge of the roof: up the windscreen, over the top and down the sails to the tray. */
  private fun roof(z: Float): Float = curve(ROOF, z)

  /** The cabin's sides start flush with the doors and lean in towards the roof. */
  private fun cabinX(z: Float, y: Float): Float {
    val foot = belt(z)
    val wide = bodyX(z, foot)
    return wide - (wide - 0.60f) * ((y - foot) / (1.46f - foot)).coerceIn(0f, 1.1f).pow(1.3f)
  }

  private fun cabin() {
    val inside = V3(0f, 1.1f, 0f)
    val open = this.inside
    for (side in floatArrayOf(-1f, 1f)) {
      /** The cabin's side from [from] to [to] along the car, from the waist to the roof. */
      fun cabinSide(from: Float, to: Float, surface: Surface) =
          m.sheet(maxOf(4, (72 * (to - from) / 1.95f).toInt()), 10, surface, around = inside) { u, v ->
            val z = from + (to - from) * u
            val y = belt(z) + (roof(z) - belt(z)).coerceAtLeast(0f) * v
            V3(side * cabinX(z, y), y, z)
          }
      if (!open) {
        // The seals and glass use the same side panel, so the glass has no backing sheet.
        val bands = listOf(0f, 0.018f, 0.044f, 0.87f, 0.909f, 1f)
        for (j in 0 until bands.lastIndex) for (i in 0..8) {
          val material = when {
            j == 0 || j == 4 || i == 0 || i == 8 -> paint
            j == 2 && (i == 2 || i == 6) -> Surface.Glass
            else -> Surface.Rubber
          }
          m.sheet(if (i == 6) span(24, 10) else span(6, 2), if (j == 2) span(8, 3) else 1, material, around = inside) { u, t ->
            val v = bands[j] + (bands[j + 1] - bands[j]) * t
            val back = -0.50f + 0.145f * v * v
            val front = 1.0f - 0.15f * v
            val pillar = -0.284f + 0.030f * v
            val edges = listOf(SAIL_END, back, back + 0.021f, pillar, pillar + 0.008f,
                pillar + 0.072f, pillar + 0.080f, front - 0.035f, front, 1.15f)
            val z = edges[i] + (edges[i + 1] - edges[i]) * u
            val y = belt(z) + (roof(z) - belt(z)).coerceAtLeast(0f) * v
            V3(side * cabinX(z, y), y, z)
          }
        }
      } else {
        cabinSide(SAIL_END, -0.47f, Surface.Trim)
        cabinSide(-0.29f, -0.19f, Surface.Trim)
        cabinSide(0.93f, 1.15f, Surface.Trim)
      }
      // The sail between the rear window and the tray.
      m.sheet(24, 4, paint, facing = V3(0f, 20f, -9f)) { u, v ->
        val z = ROOF_END + (SAIL_END - ROOF_END) * u
        val y = roof(z)
        V3(side * (cabinX(z, y) - 0.10f * v), y + 0.010f * sin(v * PI.toFloat()), z)
      }
      m.sheet(24, 4, paint, facing = V3(0f, 1.2f, -2f)) { u, v ->
        val z = ROOF_END + (SAIL_END - ROOF_END) * u
        V3(side * (cabinX(z, roof(z)) - 0.10f), roof(z) + (1.08f - roof(z)) * v, z)
      }
    }
    m.sheet(24, 18, paint, facing = V3(0f, 60f, 0f)) { u, v ->
      val s = u * 2 - 1
      val z = SCREEN_TOP + (ROOF_END - SCREEN_TOP) * v
      V3(s * cabinX(z, roof(z)), roof(z) + 0.028f * (1 - s * s), z)
    }
    fun screen(lift: Float, sides: Float, inset: Float, surface: Surface, from: Float = 0f, to: Float = 1f, low: Float = 0f, high: Float = 1f,
        columns: Int = 24, rows: Int = 14) =
        m.sheet(columns, rows, surface, facing = V3(0f, 12f, 20f)) { u0, v0 ->
          val u = from + (to - from) * u0
          val v = low + (high - low) * v0
          val s = (u * 2 - 1) * (1 - sides)
          val up = inset + (1 - 2 * inset) * v
          val z = 1.15f - (1.15f - SCREEN_TOP) * up
          val y = roof(z)
          V3(s * cabinX(z, y), y + (0.028f + lift) * (1 - s * s * 0.9f), z + 0.13f * (1 - s * s) * (1 - up) + lift)
        }
    if (!open) {
      val widths = listOf(0f, 0.0375f, 0.0525f, 0.9475f, 0.9625f, 1f)
      val heights = listOf(0f, 0.005f, 0.035f, 0.965f, 0.995f, 1f)
      for (i in 0..4) for (j in 0..4) {
        val surface = when {
          i == 0 || i == 4 || j == 0 || j == 4 -> paint
          i == 2 && j == 2 -> Surface.Glass
          else -> Surface.Rubber
        }
        screen(0f, 0f, 0f, surface, widths[i], widths[i + 1], heights[j], heights[j + 1],
            if (i == 2) 24 else 2, if (j == 2) 14 else 1)
      }
    } else {
      // No windscreen: its frame, a header along the top and the pillars at the sides.
      screen(0f, 0f, 0f, Surface.Trim, low = 0.9f)
      screen(0f, 0f, 0f, Surface.Trim, to = 0.07f)
      screen(0f, 0f, 0f, Surface.Trim, from = 0.93f)
    }
    for ((x, reach) in listOf(-0.62f to 0.60f, 0.02f to 0.50f)) { // Wipers.
      m.tube(6, 0.008f, Surface.Rubber, 5) {
        val across = x + reach * it
        val up = 0.11f + 0.06f * it
        val z = 1.15f - (1.15f - SCREEN_TOP) * up
        val s = across / cabinX(z, roof(z))
        V3(across, roof(z) + 0.044f * (1 - s * s * 0.9f), z + 0.13f * (1 - s * s) * (1 - up) + 0.016f)
      }
    }
    // Rear window, set between the sails.
    if (!open) {
      val edges = listOf(0f, 0.035f, 0.965f, 1f)
      val levels = listOf(0f, 0.07f, 0.93f, 1f)
      for (i in 0..2) for (j in 0..2) {
        val cover = if (i == 1 && j == 1) Surface.Glass else paint
        m.sheet(if (i == 1) 16 else 2, if (j == 1) 6 else 1, cover, facing = V3(0f, 2f, -30f)) { u, v ->
          val s = 2 * (edges[i] + (edges[i + 1] - edges[i]) * u) - 1
          val up = levels[j] + (levels[j + 1] - levels[j]) * v
          val z = -0.72f + (ROOF_END + 0.72f) * up
          val half = cabinX(z, roof(z)) - 0.10f
          // Its top edge is the roof's own, so nothing shows between them.
          val wide = s * half / (half + 0.10f)
          V3(s * half, 1.08f + (roof(ROOF_END) - 1.08f) * up + 0.028f * up * (1 - wide * wide),
              z - 0.03f * (1 - s * s) * (1 - up))
        }
      }
    }
    m.tube(6, 0.004f, Surface.Rubber, 5) { V3(0f, 1.49f + 0.24f * it, -0.27f - 0.10f * it) }
    m.ball(V3(0f, 1.50f, -0.27f), V3(0.02f, 0.018f, 0.045f), Surface.Rubber, 5)
  }

  // ---- Interior, for a viewer in the driver's seat ----

  /** A flat place in the cabin: [centre], with [right] and [up] across it and [toward] the driver. */
  private class Plate(val centre: V3, val right: V3, val up: V3) {
    val toward = up.cross(right).normalized()

    fun at(x: Float, y: Float, d: Float = 0f) = centre + right * x + up * y + toward * d

    /** Maps a point given across the plate (x, y, and d towards the driver) to the cabin. */
    val warp: (V3) -> V3 = { at(it.x, it.y, it.z) }
  }

  /** Tilted back by [lean] radians from upright, about a line along x through ([y], [z]). */
  private fun tilted(centre: V3, lean: Float) =
      Plate(centre, V3(1f, 0f, 0f), V3(0f, cos(lean), sin(lean)))

  private fun loop(plate: Plate, x: Float, y: Float, rx: Float, ry: Float, d: Float, radius: Float, surface: Surface, glow: Float = 0f, round: Float = 1f, sweep: Float = 1f, start: Float = 0f) =
      m.tube(40, radius, surface, 6, glow) {
        val a = (start + it * sweep) * TURN
        fun soft(value: Float) = sign(value) * abs(value).pow(round)
        plate.at(x + soft(cos(a)) * rx, y + soft(sin(a)) * ry, d)
      }

  private fun disc(plate: Plate, x: Float, y: Float, r: Float, d: Float, surface: Surface, glow: Float = 0f) =
      m.sheet(24, 2, surface, facing = plate.at(x, y, d + 1f), glow = glow) { u, v ->
        val a = u * TURN
        plate.at(x + cos(a) * r * v, y + sin(a) * r * v, d)
      }

  private fun box(plate: Plate, x: Float, y: Float, d: Float, half: V3, radius: Float, surface: Surface, glow: Float = 0f) =
      m.pillow(V3(x, y, d), half, radius, surface, 2, glow = glow, warp = plate.warp)

  /** Pen strokes on a plate, in a box [size] across centred on ([x], [y]). */
  private fun strokes(plate: Plate, x: Float, y: Float, size: Float, d: Float, lines: List<List<Pair<Float, Float>>>, radius: Float, surface: Surface, glow: Float = 0f) {
    for (line in lines) {
      m.tube((line.size - 1) * 4, radius, surface, 5, glow) { t ->
        val along = t * (line.size - 1)
        val i = along.toInt().coerceAtMost(line.size - 2)
        val f = along - i
        val (ax, ay) = line[i]
        val (bx, by) = line[i + 1]
        plate.at(x + (ax + (bx - ax) * f) * size, y + (ay + (by - ay) * f) * size, d)
      }
    }
  }

  private fun interior() {
    m.openness = { 0.3f + 0.7f * ease(0.3f, 1.25f, it.y) }
    val trim = Surface.Trim
    val inward = V3(0f, 0.8f, 0f)
    // The floor, the wall behind the seats and the lining under the roof.
    fun foot(z: Float) = bodyX(z, 0.30f) - 0.055f
    m.sheet(6, 40, Surface.Acoustic, facing = inward) { u, v ->
      val z = -0.745f + 1.85f * v
      V3((2 * u - 1) * foot(z), 0.30f, z)
    }
    for (z in floatArrayOf(-0.745f, 1.105f)) {
      val high = if (z < 0f) 1.12f else 1.0f
      m.sheet(8, 12, trim, facing = inward) { u, v ->
        val y = 0.30f + (high - 0.30f) * v
        V3((2 * u - 1) * (bodyX(z, y) - 0.050f), y, z)
      }
    }
    m.sheet(24, 12, Surface.Acoustic, facing = inward) { u, v ->
      val s = u * 2 - 1
      val z = -0.47f + (SCREEN_TOP + 0.04f + 0.47f) * v
      V3(s * (cabinX(z, roof(z)) - 0.02f), roof(z) - 0.03f + 0.022f * (1 - s * s), z)
    }
    doors()
    dash()
    cluster()
    wheel()
    stack()
    console()
    for (side in floatArrayOf(-1f, 1f)) seat(side * 0.37f)
    // The mirror, hung from the top of the windscreen.
    m.tube(3, 0.008f, Surface.GlossBlack, 6) { V3(0f, 1.37f - 0.06f * it, 0.38f - 0.02f * it) }
    m.pillow(V3(0f, 1.28f, 0.355f), V3(0.115f, 0.035f, 0.014f), 0.012f, Surface.GlossBlack, 2)
  }

  private fun doors() {
    for (side in floatArrayOf(-1f, 1f)) {
      m.sheet(40, 10, Surface.Trim, facing = V3(0f, 0.7f, 0.2f)) { u, v ->
        val z = -0.75f + 1.86f * u
        val top = belt(z) + 0.002f
        val y = 0.285f + (top - 0.285f) * v
        V3(side * (bodyX(z, y) - 0.065f), y, z)
      }
      // Roll the top of the card over to the window seal.
      m.sheet(40, 4, Surface.Trim, facing = V3(0f, 1.3f, 0f)) { u, v ->
        val z = -0.75f + 1.86f * u
        val y = belt(z) + 0.002f
        V3(side * (bodyX(z, y) - 0.065f + 0.064f * v), y + 0.010f * sin(v * PI.toFloat()), z)
      }
      fun upper(z: Float, v: Float): V3 {
        val low = 0.793f + 0.064f * ease(-0.28f, 0.52f, z)
        val y = low + (belt(z) - 0.009f - low) * v
        return V3(side * (bodyX(z, y) - 0.064f - 0.024f * sin(v * PI.toFloat())), y, z)
      }
      val eye = V3(0f, 1.1f, 0f)
      for (strip in 0..2) {
        val edges = listOf(0f, 0.14f, 0.32f, 1f)
        val material = if (strip == 1) Surface.GlossBlack else Surface.Trim
        m.sheet(24, 3, material, facing = eye) { u, v ->
          upper(-0.747f + 1.33f * u, edges[strip] + (edges[strip + 1] - edges[strip]) * v)
        }
      }
      m.tube(32, 0.004f, Surface.Metal, 5) { upper(-0.747f + 1.33f * it, 0.14f) }
      for (i in 0..39) m.tube(1, 0.0028f, Surface.Acoustic, 4) {
        upper(-0.74f + 1.31f * (i + it * 0.72f) / 40, 0.77f) + V3(-side * 0.0015f, 0f, 0f)
      }
      // A moulded pocket curls in from the lower card and returns at either end.
      m.sheet(28, 8, Surface.SeatFrame, facing = V3(0f, 0.9f, 0f)) { u, v ->
        val z = -0.41f + 0.93f * u
        val bulge = sin(PI.toFloat() * u).coerceAtLeast(0f)
        val y = 0.37f + (0.09f + 0.06f * u) * sin(v * PI.toFloat() * 0.78f)
        val depth = bulge * (0.064f * sin(v * PI.toFloat()) + 0.019f * v)
        V3(side * (bodyX(z, y) - 0.062f - depth), y, z)
      }
      m.sheet(28, 2, Surface.Rubber, facing = V3(0f, 1.2f, 0f)) { u, v ->
        val z = -0.41f + 0.93f * u
        val y = 0.37f + (0.09f + 0.06f * u) * sin(PI.toFloat() * 0.78f) - 0.018f * v
        val lip = 0.019f * sin(PI.toFloat() * u)
        V3(side * (bodyX(z, y) - 0.062f - lip * (1 - v)), y, z)
      }
      fun rise(z: Float) = 0.16f * ease(0.18f, 0.55f, z)
      // Keep a level landing for the tub, with a soft return to the narrow elbow rest.
      fun inner(z: Float): Float {
        val landing = if (side > 0) 1 - ease(0.080f, 0.21f, abs(z + 0.28f)) else 0f
        return 0.784f - 0.155f * landing
      }
      val bends = listOf(-0.475f, -0.36f, -0.20f, -0.055f, 0.18f, 0.55f)
      fun rest(z: Float, ring: Float): V3 {
        val a = ring * TURN
        val c = cos(a)
        val h = sin(a)
        val left = inner(z)
        val across = 0.5f + 0.5f * sign(c) * abs(c).pow(0.34f)
        val level = 0.620f + rise(z)
        // The top quarter is flat across the tub's full foot.
        val y = level - 0.030f + 0.030f * (sign(h) * abs(h).pow(0.34f) / 0.71f).coerceIn(-1f, 1f)
        return V3(side * (left + (0.892f - left) * across), y, z)
      }
      for ((from, to) in bends.zipWithNext()) {
        m.sheet(16, 8, Surface.Trim, around = V3(side * 0.84f, 0.59f, from)) { u, v ->
          rest(from + (to - from) * v, u)
        }
      }
      for (z in listOf(bends.first(), bends.last())) {
        val centre = V3(side * (inner(z) + 0.892f) / 2, 0.590f + rise(z), z)
        m.sheet(16, 1, Surface.Trim, facing = centre + V3(0f, 0f, sign(z))) { u, v ->
          centre + (rest(z, u) - centre) * v
        }
      }
      m.tube(28, 0.004f, Surface.Acoustic, 5) {
        val z = -0.44f + 0.95f * it
        V3(side * inner(z), 0.596f + rise(z), z)
      }
      m.pillow(V3(side * 0.835f, 0.801f, 0.49f), V3(0.057f, 0.048f, 0.093f), 0.032f, Surface.Mask, 2)
      m.tube(12, 0.010f, Surface.Metal, 8) {
        V3(side * (0.790f - 0.023f * sin(PI.toFloat() * it)), 0.79f + 0.021f * it, 0.43f + 0.12f * it)
      }
      m.pillow(V3(side * 0.824f, 0.620f, 0.095f), V3(0.041f, 0.009f, 0.081f), 0.008f, Surface.GlossBlack, 2)
      for (i in 0 until (if (side > 0f) 4 else 1)) {
        m.pillow(V3(side * (0.807f + i % 2 * 0.033f), 0.630f, 0.058f + i / 2 * 0.061f),
            V3(0.013f, 0.007f, 0.021f), 0.005f, Surface.SeatFrame, 1)
      }
    }
  }

  /** The dash, seen from the side: the windscreen's foot, over the top and down to the floor. */
  private val dashProfile =
      listOf(
          1.13f to 1.02f, 0.95f to 1.005f, 0.78f to 0.995f, 0.66f to 0.985f, 0.615f to 0.97f, 0.592f to 0.93f,
          0.585f to 0.84f, 0.585f to 0.74f, 0.61f to 0.62f, 0.68f to 0.52f, 0.80f to 0.42f, 0.98f to 0.33f)

  private fun dash() {
    m.sheet(48, 44, Surface.Trim, facing = V3(0f, 0.9f, -0.3f)) { u, v ->
      val x = (u * 2 - 1) * 0.87f
      val along = v * (dashProfile.size - 1)
      val i = along.toInt().coerceAtMost(dashProfile.size - 2)
      val f = along - i
      val (z0, y0) = dashProfile[i]
      val (z1, y1) = dashProfile[i + 1]
      // The ends curve back to meet the doors.
      val wrap = 0.05f * ease(0.6f, 0.8f, abs(x))
      V3(x, y0 + (y1 - y0) * f, z0 + (z1 - z0) * f - wrap)
    }
    fun faceZ(x: Float) = 0.585f - 0.05f * ease(0.6f, 0.8f, abs(x))
    fun band(x: Float) = 0.766f + 0.080f * ease(-0.22f, -0.78f, x)
    fun fascia(t: Float, v: Float): V3 {
      val x = -0.870f + 0.746f * t
      val turn = ease(-0.33f, -0.124f, x)
      val y = band(x) - 0.129f * turn
      return V3(x - 0.018f * turn * v, y + (0.050f - 0.034f * turn) * v,
          faceZ(x) - 0.012f - 0.103f * turn - 0.006f * sin(PI.toFloat() * v))
    }
    m.sheet(40, 5, Surface.GlossBlack, facing = V3(0f, 0.9f, -1f)) { u, v -> fascia(u, v) }
    for (edge in floatArrayOf(0f, 1f)) {
      m.tube(40, 0.0045f, Surface.Metal, 5) { fascia(it, edge) }
      m.sheet(40, 1, Surface.Trim, facing = V3(0f, edge + 0.3f, -1f)) { u, v ->
        fascia(u, edge) + V3(0f, 0f, 0.14f * v)
      }
    }
    m.tube(24, 0.004f, Surface.Rubber, 5) {
      val x = -0.74f + 0.47f * it
      V3(x, 0.747f + 0.015f * (1 - it), faceZ(x) - 0.0015f)
    }
    for (side in floatArrayOf(-1f, 1f)) {
      val x = side * 0.723f
      m.pillow(V3(x, 0.911f, 0f), V3(0.052f, 0.034f, 0.018f), 0.009f, Surface.Mask, 2,
          Triple(5, 0, 0)) { it + V3(0f, 0f, faceZ(it.x)) }
      for (i in -1..1) m.tube(10, 0.0045f, Surface.SeatFrame, 6) {
        val at = x + 0.090f * (it - 0.5f)
        V3(at, 0.911f + 0.015f * i, faceZ(at) - 0.020f)
      }
    }
  }

  private fun cluster() {
    val face = tilted(V3(0.37f, 0.943f, 0.518f), 0.19f)
    box(face, 0f, 0f, -0.058f, V3(0.206f, 0.084f, 0.072f), 0.032f, Surface.Trim)
    m.pillow(V3(0.37f, 1.048f, 0.584f), V3(0.21f, 0.022f, 0.074f), 0.021f, Surface.Trim, 2,
        Triple(8, 0, 0)) { it + V3(0f, -0.42f * (it.x - 0.37f).pow(2), 0f) }
    for (side in floatArrayOf(-1f, 1f)) {
      val x = side * 0.099f
      disc(face, x, 0f, 0.067f, 0.016f, Surface.Mask)
      m.sheet(40, 2, Surface.SeatFrame, facing = face.at(x, 0f, 1f)) { u, v ->
        val r = 0.063f + 0.007f * v
        face.at(x + r * cos(TURN * u), r * sin(TURN * u), 0.016f + 0.018f * v)
      }
      m.sheet(40, 1, Surface.Trim, facing = face.at(x, 0f, 1f)) { u, v ->
        val r = 0.070f + 0.008f * v
        face.at(x + r * cos(TURN * u), r * sin(TURN * u), 0.034f - 0.042f * v)
      }
      loop(face, x, 0f, 0.070f, 0.070f, 0.034f, 0.003f, Surface.Trim)
      for (i in 0..28) {
        val a = TURN * (0.625f - 0.75f * i / 28)
        val ink = if (i >= 23) Surface.RedLight else Surface.PlateWhite
        m.sheet(2, 1, ink, facing = face.at(x, 0f, 1f), glow = 0.09f) { u, v ->
          val r = 0.058f - v * (if (i % 4 == 0) 0.012f else 0.006f)
          val off = (u - 0.5f) * 0.003f
          face.at(x + r * cos(a) - off * sin(a), r * sin(a) + off * cos(a), 0.016f + 0.005f * sin(u * PI.toFloat()))
        }
      }
      m.tube(4, 0.003f, Surface.PaintRed, 5) { face.at(x - 0.037f * it, -0.031f * it, 0.018f) }
      m.ball(face.at(x, 0f, 0.019f), V3(0.007f, 0.007f, 0.007f), Surface.Trim, 4)
    }
    box(face, 0f, 0f, 0.012f, V3(0.026f, 0.034f, 0.008f), 0.004f, Surface.Glass)
    for (i in 0..2) box(face, 0f, 0.014f - i * 0.012f, 0.020f,
        V3(if (i == 1) 0.008f else 0.017f, 0.002f, 0.005f), 0.002f, Surface.Canvas)
  }

  private fun wheel() {
    val w = tilted(V3(0.37f, 0.89f, 0.30f), 0.38f)
    // A flat-bottomed rim.
    m.tube(72, 0.018f, Surface.Trim, 8) {
      val a = it * TURN
      w.at(cos(a) * 0.185f, max(sin(a) * 0.185f, -0.158f), 0f)
    }
    for (side in floatArrayOf(-1f, 1f)) {
      m.pillow(V3(side * 0.118f, -0.009f, 0.004f), V3(0.067f, 0.031f, 0.014f), 0.013f, Surface.Trim, 2) {
        w.at(it.x, it.y + 0.16f * (abs(it.x) - 0.115f), it.z)
      }
      box(w, side * 0.105f, -0.004f, 0.019f, V3(0.032f, 0.017f, 0.004f), 0.004f, Surface.GlossBlack)
      for (i in 0..2) {
        m.pillow(V3(side * (0.088f + 0.017f * i), -0.004f, 0.023f),
            V3(0.006f, 0.009f, 0.005f), 0.004f, Surface.SeatFrame, 1, warp = w.warp)
      }
      m.tube(10, 0.0045f, Surface.Metal, 5) {
        val x = 0.062f + 0.112f * it
        w.at(side * x, -0.034f + 0.16f * (x - 0.115f), 0.016f)
      }
    }
    m.pillow(V3(0f, -0.112f, 0.004f), V3(0.042f, 0.051f, 0.014f), 0.013f, Surface.Trim, 2) {
      w.at(it.x * (1.2f + 3f * it.y), it.y, it.z)
    }
    m.pillow(V3(0f, -0.012f, 0.012f), V3(0.086f, 0.078f, 0.03f), 0.029f, Surface.Trim, 3) {
      w.at(it.x * (0.94f + it.y), it.y, it.z)
    }
    // The badge: a lion with a stone, in a bright ring.
    disc(w, 0f, 0f, 0.031f, 0.043f, Surface.GlossBlack)
    loop(w, 0f, 0f, 0.031f, 0.031f, 0.044f, 0.0035f, Surface.Metal)
    strokes(w, 0f, 0f, 0.024f, 0.045f, LION, 0.0022f, Surface.Metal)
    m.ball(w.at(0.004f, -0.012f, 0.045f), V3(0.0045f, 0.0045f, 0.0045f), Surface.Metal, 4)
    // The column, back into the dash.
    m.tube(4, 0.035f, Surface.Rubber, 8) { w.at(0f, -0.11f * it, -0.04f - 0.3f * it) }
  }

  private fun stack() {
    val s = tilted(V3(-0.035f, 0.846f, 0.531f), 0.19f)
    box(s, 0f, 0f, -0.046f, V3(0.191f, 0.119f, 0.065f), 0.018f, Surface.SeatFrame)
    loop(s, 0f, 0f, 0.181f, 0.109f, 0.018f, 0.005f, Surface.Metal, round = 0.34f)
    // Each scan line changes material at the symbol edge, all on one plane.
    val symbols = listOf(
        listOf("00100", "01110", "11111", "01010", "01110"),
        listOf("00011", "01111", "01001", "11011", "11011"),
        listOf("01110", "10001", "10101", "10010", "01101"),
        listOf("00100", "01110", "10101", "00100", "00100"))
    fun pixels(left: Float, right: Float, low: Float, high: Float, ink: Surface) {
      m.sheet(1, 1, ink, facing = s.at(0f, 0f, 1f), glow = 0.24f) { u, v ->
        s.at(left + (right - left) * u, low + (high - low) * v, 0.036f)
      }
    }
    val red = Surface.Curtain
    pixels(-0.09f, 0.09f, 0.055f, 0.062f, Surface.PaintBlue)
    for (column in symbols.indices) {
      val left = -0.09f + column * 0.045f
      val high = 0.016f
      val pitch = 0.0034f
      pixels(left, left + 0.045f, high, 0.055f, red)
      pixels(left, left + 0.045f, -0.050f, high - 5 * pitch, red)
      for ((row, bits) in symbols[column].withIndex()) {
        val top = high - row * pitch
        val start = left + (0.045f - 5 * pitch) / 2
        var from = left
        var ink = red
        for (i in 0..bits.length) {
          val next = if (i < bits.length && bits[i] == '1') Surface.PlateWhite else red
          if (next != ink) {
            val to = start + i * pitch
            pixels(from, to, top - pitch, top, ink)
            from = to
            ink = next
          }
        }
        pixels(from, left + 0.045f, top - pitch, top, red)
      }
    }
    // Four shoulders meet the display at its perimeter.
    for (edge in 0..3) m.sheet(1, 1, Surface.Glass, facing = s.at(0f, 0f, 1f)) { u, v ->
      val along = 2 * u - 1
      val x = if (edge < 2) along else if (edge == 2) -1f else 1f
      val y = if (edge >= 2) along else if (edge == 0) -1f else 1f
      s.at(x * (0.09f + 0.007f * v), 0.006f + y * (0.056f + 0.007f * v), 0.036f - 0.019f * v)
    }
    for (side in floatArrayOf(-1f, 1f)) {
      val x = side * 0.139f
      box(s, x, 0f, 0.018f, V3(0.026f, 0.069f, 0.008f), 0.008f, Surface.Mask)
      for (i in -2..2) box(s, x, i * 0.021f, 0.026f, V3(0.023f, 0.003f, 0.006f), 0.003f, Surface.Trim)
      m.ball(s.at(side * 0.074f, -0.080f, 0.022f), V3(0.012f, 0.012f, 0.015f), Surface.Metal, 5)
    }
    // The climate controls below: two knobs with blue read-outs and a red button between.
    val c = tilted(V3(0f, 0.676f, 0.513f), 0.22f)
    box(c, 0f, 0f, 0f, V3(0.13f, 0.059f, 0.024f), 0.01f, Surface.GlossBlack)
    for (side in floatArrayOf(-1f, 1f)) {
      box(c, side * 0.085f, 0f, 0.023f, V3(0.025f, 0.025f, 0.012f), 0.012f, Surface.Trim)
      loop(c, side * 0.085f, 0f, 0.025f, 0.025f, 0.035f, 0.005f, Surface.Metal)
      disc(c, side * 0.085f, 0f, 0.019f, 0.036f, Surface.SeatBlue, glow = 0.18f)
      box(c, side * 0.04f, 0f, 0.025f, V3(0.014f, 0.01f, 0.003f), 0.003f, Surface.Metal)
    }
    m.ball(c.at(0f, 0f, 0.027f), V3(0.011f, 0.011f, 0.011f), Surface.RedLight, 5, glow = 0.5f)
  }

  private fun console() {
    fun height(z: Float) = 0.570f + 0.145f * ease(0.38f, 0.54f, z)
    fun width(z: Float) = 0.126f + 0.025f * ease(0.38f, 0.54f, z)
    val facing = V3(0f, 1.3f, -0.28f)
    val stations = listOf(-0.52f, -0.105f, 0.075f, 0.38f, 0.54f, 0.64f)
    for ((from, to) in stations.zipWithNext()) {
      fun along(t: Float) = from + (to - from) * t
      for (side in floatArrayOf(-1f, 1f)) {
        m.sheet(16, 3, Surface.Trim, facing = V3(side, 0.6f, 0f)) { u, v ->
          val z = along(u)
          V3(side * width(z), 0.295f + (height(z) - 0.295f) * v, z)
        }
      }
      // The cup insert fills this opening down to its moulded floor.
      if (from != -0.105f) m.sheet(16, 4, Surface.GlossBlack, facing = facing) { u, v ->
        val z = along(u)
        V3((2 * v - 1) * width(z), height(z), z)
      }
    }
    m.wall(V3(-0.126f, 0.295f, -0.52f), V3(0.252f, 0f, 0f), V3(0f, 0.275f, 0f),
        Surface.Trim, V3(0f, 0.6f, -1f))
    val cupZ = -0.015f
    fun lip(t: Float): V3 {
      val phase = (t - kotlin.math.floor(t)) * 4
      val quadrant = phase.toInt().coerceAtMost(3)
      val part = phase - quadrant
      val q = if (quadrant % 2 == 0) part else 1 - part
      val r = 0.056f
      val offset = 0.051f
      val fillet = offset * sqrt(2f) - r
      val arc = 0.84f
      val x: Float
      val z: Float
      if (q <= arc) {
        val angle = 0.375f * TURN * q / arc
        x = offset + r * cos(angle)
        z = r * sin(angle)
      } else {
        val angle = TURN * (-0.125f - 0.125f * (q - arc) / (1 - arc))
        x = fillet * cos(angle)
        z = offset + fillet * sin(angle)
      }
      return V3(if (quadrant == 1 || quadrant == 2) -x else x, 0.570f,
          cupZ + if (quadrant >= 2) -z else z)
    }
    for (octant in 0..7) m.sheet(10, 1, Surface.GlossBlack, facing = facing) { t, v ->
      val u = (octant + t) / 8
      val edge = lip(u)
      // Eight straight half-edges put a vertex at each corner of the opening.
      val a = cos(TURN * u)
      val b = sin(TURN * u)
      val scale = max(abs(a), abs(b))
      val outer = V3(0.126f * a / scale, 0.570f, cupZ + 0.090f * b / scale)
      edge + (outer - edge) * v
    }
    val bottom = V3(0f, 0.472f, cupZ)
    for (octant in 0..7) m.sheet(10, 2, Surface.Trim, facing = facing) { t, v ->
      val u = (octant + t) / 8
      val edge = lip(u)
      val foot = V3(edge.x * 0.88f, bottom.y, cupZ + (edge.z - cupZ) * 0.83f)
      edge + (foot - edge) * v
    }
    for (octant in 0..7) m.sheet(10, 1, Surface.Rubber, facing = facing) { t, v ->
      val u = (octant + t) / 8
      val edge = lip(u)
      bottom + V3(edge.x * 0.88f, 0f, (edge.z - cupZ) * 0.83f) * v
    }
    for (octant in 0..7) m.tube(10, 0.0045f, Surface.Metal, 6) {
      lip((octant + it) / 8) + V3(0f, 0.0015f, 0f)
    }
    for (side in floatArrayOf(-1f, 1f)) {
      m.tube(32, 0.006f, Surface.Metal, 6) {
        val z = 0.080f + 0.452f * it
        V3(side * (width(z) - 0.004f), height(z) + 0.002f, z)
      }
    }
    m.pillow(V3(0f, 0.571f, 0.275f), V3(0.083f, 0.009f, 0.10f), 0.008f, Surface.GlossBlack, 2)
    val gate = Plate(V3(0f, 0.579f, 0.275f), V3(1f, 0f, 0f), V3(0f, 0f, 1f))
    loop(gate, 0f, 0f, 0.078f, 0.095f, 0.001f, 0.0045f, Surface.Metal, round = 0.30f)
    m.vase(V3(0f, 0.577f, 0.27f), listOf(0.055f to 0f, 0.048f to 0.019f, 0.034f to 0.050f,
        0.027f to 0.056f, 0.021f to 0.081f, 0.015f to 0.096f), Surface.Trim, 16)
    m.lathe(V3(0f, 0.668f, 0.27f), listOf(0.016f to 0f, 0.016f to 0.036f), Surface.Metal, 16)
    val grip = V3(0f, 0.714f, 0.27f)
    for (part in 0..1) {
      val cover = if (part == 0) Surface.Metal else Surface.Trim
      m.sheet(24, 5, cover, around = grip) { u, v ->
        val a = u * TURN
        val seam = 1.32f - 0.63f * sin(a)
        val b = if (part == 0) seam * v else seam + (PI.toFloat() - seam) * v
        grip + V3(0.027f * cos(a) * sin(b), 0.033f * cos(b), 0.033f * sin(a) * sin(b))
      }
    }
    // The bowl footprint is x -0.08..0.16, z -0.40..-0.16.
    m.pillow(V3(0.026f, 0.576f, -0.308f), V3(0.155f, 0.044f, 0.198f), 0.017f, Surface.Trim, 3)
  }

  private fun seat(x: Float) {
    val lean: (V3) -> V3 = { V3(it.x, it.y, it.z - (it.y - 0.58f) * 0.26f) }
    m.pillow(V3(x, 0.38f, -0.12f), V3(0.2f, 0.06f, 0.22f), 0.03f, Surface.Rubber, 1)
    // One closed skin per pad. All upholstery cuts use the same cross-section.
    for (back in listOf(false, true)) {
      val half = if (back) 0.249f else 0.255f
      val cuts = listOf(-half, -0.165f, -0.039f, -0.024f, 0.024f, 0.039f, 0.165f, half)
      val thickness = if (back) 0.118f else 0.14f
      fun pad(dx: Float, t: Float, depth: Float = 0f): V3 {
        val shoulder = ease(0.15f, 0.203f, abs(dx)) - ease(0.212f, half, abs(dx))
        val end = ease(0.82f, 1f, t) + ease(0.14f, 0f, t)
        val crown = (0.044f * shoulder * (1f - 0.34f * end) - 0.017f * end) * (1 - depth / thickness)
        return if (back) lean(V3(x + dx, 0.575f + 0.605f * t, -0.363f + crown - depth))
        else V3(x + dx, 0.565f + crown - depth, -0.392f + 0.548f * t)
      }
      for (i in 0 until cuts.lastIndex) {
        val cover = when (i) {
          0, 6 -> Surface.Trim
          2, 4 -> Surface.Acoustic
          else -> Surface.Suede
        }
        fun across(u: Float) = cuts[i] + (cuts[i + 1] - cuts[i]) * u
        val steps = if (cover == Surface.Trim) 8 else 1
        m.sheet(steps, 8, cover, facing = V3(x, 1.5f, 1f)) { u, v -> pad(across(u), v) }
        for (end in floatArrayOf(0f, 1f)) {
          m.sheet(steps, 3, Surface.Trim, around = pad(0f, 0.5f, thickness / 2)) { u, v ->
            val roll = (2 * end - 1) * 0.010f * sin(PI.toFloat() * v) * (1 - ease(0.21f, half, abs(across(u))))
            pad(across(u), end, thickness * v) + if (back) V3(0f, roll, -0.26f * roll)
                else V3(0f, 0f, roll)
          }
        }
        m.sheet(1, 1, Surface.Trim, around = pad(0f, 0.5f)) { u, v -> pad(across(u), v, thickness) }
      }
      for (side in floatArrayOf(-1f, 1f)) {
        m.sheet(8, 2, Surface.Trim, around = pad(0f, 0.5f)) { u, v -> pad(side * half, u, thickness * v) }
        // Square-ended thread runs follow the insert right through the roll at either end.
        for (i in 0..23) m.tube(1, 0.0028f, Surface.Flannel, 4) {
          pad(side * 0.041f, (i + 0.12f + 0.72f * it) / 24, -0.0015f)
        }
      }
    }
    val buckle = x - sign(x) * 0.211f
    m.pillow(V3(buckle, 0.586f, -0.093f), V3(0.019f, 0.036f, 0.026f), 0.009f, Surface.Rubber, 2)
    m.pillow(V3(buckle, 0.622f, -0.093f), V3(0.014f, 0.006f, 0.020f), 0.005f, Surface.PaintRed, 1)
    m.pillow(V3(x, 1.30f, -0.40f), V3(0.13f, 0.085f, 0.055f), 0.04f, Surface.Trim, 2, warp = lean)
    for (side in floatArrayOf(-1f, 1f)) {
      m.tube(3, 0.006f, Surface.Metal, 5) { lean(V3(x + side * 0.06f, 1.17f + 0.06f * it, -0.42f)) }
    }
  }

  // ---- Tray ----

  private fun tray() {
    val liner = Surface.Rubber
    val inside = V3(0f, 0.9f, -1.6f)
    m.wall(V3(-0.70f, 0.58f, -2.42f), V3(1.40f, 0f, 0f), V3(0f, 0f, 1.65f), liner, V3(0f, 9f, -1.6f), 0.2f)
    m.wall(V3(-0.70f, 0.58f, -0.78f), V3(1.40f, 0f, 0f), V3(0f, 0.52f, 0f), liner, inside, 0.2f)
    m.wall(V3(-0.70f, 0.58f, -2.41f), V3(1.40f, 0f, 0f), V3(0f, 0.545f, 0f), liner, inside, 0.2f)
    for (i in -5..5) { // Ribs in the floor.
      m.pillow(V3(i * 0.115f, 0.583f, -1.58f), V3(0.028f, 0.012f, 0.76f), 0.01f, liner, 2)
    }
    for (side in floatArrayOf(-1f, 1f)) {
      m.wall(V3(side * 0.69f, 0.58f, -2.42f), V3(0f, 0f, 1.66f), V3(0f, 0.545f, 0f), liner, inside, 0.2f)
      m.sheet(24, 4, paint, facing = V3(0f, 60f, -1.6f)) { u, v ->
        val z = TAIL + (-0.78f - TAIL) * u
        val outer = bodyX(z, belt(z))
        V3(side * (outer + (0.68f - outer) * v), belt(z) + 0.012f * sin(v * PI.toFloat()), z)
      }
      m.tube(8, 0.012f, liner, 6) { V3(side * 0.69f, 1.140f, -2.40f + 1.5f * it) }
      for (z in floatArrayOf(-2.1f, -1.6f, -1.1f)) { // Tie-down points: a plate with a ring that hangs from it.
        m.pillow(V3(side * 0.685f, 1.04f, z), V3(0.008f, 0.03f, 0.035f), 0.007f, Surface.Metal, 1)
        m.pillow(V3(side * 0.672f, 1.04f, z), V3(0.012f, 0.009f, 0.029f), 0.008f, Surface.Metal, 1)
        m.tube(10, 0.005f, Surface.Metal, 6) {
          val a = PI.toFloat() * it
          V3(side * 0.663f, 1.04f - 0.046f * sin(a).coerceAtLeast(0f).pow(0.6f), z - 0.023f * cos(a))
        }
      }
      clippedCup(side, -1.1f) // Ahead of the snacks on the chair, which would hide it.
    }
    m.sheet(48, 3, paint, facing = V3(0f, 60f, TAIL)) { u, v ->
      val outer = skin(-1f, round(u), belt(TAIL))
      V3(outer.x * (1 - 0.1f * v), belt(TAIL) + 0.01f * sin(v * PI.toFloat()), outer.z + (-2.40f - outer.z) * v)
    }
  }

  /** A cup holder hooked over the ring of the tie-down at [z], beside whoever sits in the tray, and resting on the wall. */
  private fun clippedCup(side: Float, z: Float) {
    val cup = V3(side * 0.6f, 0.962f, z)
    m.hungCupHolder(cup, 18)
    // A steel strap up the cup's back, bent over the bottom of the ring and down behind it.
    m.pillow(V3(side * 0.6535f, 0.95f, z), V3(0.003f, 0.052f, 0.011f), 0.002f, Surface.Metal, 1)
    m.pillow(V3(side * 0.6625f, 1.003f, z), V3(0.012f, 0.003f, 0.011f), 0.002f, Surface.Metal, 1)
    m.pillow(V3(side * 0.6725f, 0.991f, z), V3(0.002f, 0.013f, 0.011f), 0.0015f, Surface.Metal, 1)
    // The band that holds the cup to it, and a rubber foot that keeps it upright against the wall.
    m.lathe(cup, listOf(0.0475f to -0.047f, 0.0525f to -0.046f, 0.0545f to -0.028f, 0.049f to -0.027f), Surface.Metal, 18)
    m.pillow(V3(side * 0.668f, 0.905f, z), V3(0.024f, 0.012f, 0.016f), 0.006f, Surface.Rubber, 1)
  }

  // ---- Front ----

  private fun front() {
    val dark = Surface.Rubber
    m.sheet(48, 22, paint, around = centre) { u, v ->
      val s = round(u)
      skin(1f, s, SILL + (noseTop(s) - SILL) * v)
    }
    m.sheet(48, 1, Surface.Rubber, facing = V3(0f, -4f, 2f)) { u, v -> // Its underside.
      val p = skin(1f, round(u), SILL)
      V3(p.x, p.y, p.z + (NOSE - p.z) * v)
    }
    /** A grille with slanted ends. [point] is how far its lower edge dips in the middle. */
    fun grille(low: Float, high: Float, half: (Float) -> Float, point: Float, bars: Int) {
      fun place(u: Float, v: Float): Pair<Float, Float> {
        val s = (u * 2 - 1) * half(v)
        return s to low + (high - low) * v - point * (1 - abs(u * 2 - 1)) * (1 - v)
      }
      patch(1f, dark, 0.004f, columns = 24, rows = 14) { u, v -> place(u, v) }
      for (i in 1..bars) line(1f, 0.006f, Surface.SeatFrame, 20) { place(0.02f + 0.96f * it, i / (bars + 1f)) }
      line(1f, 0.011f, Surface.Metal, 88) { t ->
        when {
          t < 0.4f -> place(t / 0.4f, 0f)
          t < 0.5f -> place(1f, (t - 0.4f) * 10)
          t < 0.9f -> place(1 - (t - 0.5f) / 0.4f, 1f)
          else -> place(0f, 1 - (t - 0.9f) * 10)
        }
      }
    }
    /** Widest at [waist], narrowing above and below it. */
    fun sides(low: Float, wide: Float, high: Float, waist: Float): (Float) -> Float = { v ->
      if (v < waist) low + (wide - low) * (v / waist) else wide + (high - wide) * ((v - waist) / (1 - waist))
    }
    grille(0.655f, 0.772f, sides(0.40f, 0.535f, 0.505f, 0.72f), 0.022f, 4)
    val mouth = sides(0.43f, 0.605f, 0.53f, 0.70f)
    grille(0.265f, 0.575f, mouth, 0.02f, 0)
    // The lower one is split by a gloss black bar that holds the plate.
    patch(1f, Surface.Glass, 0.013f) { u, v -> (u * 2 - 1) * (mouth(0.34f + 0.37f * v) - 0.02f) to 0.37f + 0.115f * v }
    for (y in floatArrayOf(0.30f, 0.335f, 0.515f, 0.545f)) {
      line(1f, 0.005f, Surface.SeatFrame) { (it * 2 - 1) * (mouth((y - 0.265f) / 0.31f) - 0.025f) to y }
    }
    plate(V3(0f, 0.425f, noseZ(0f, 0.425f) + 0.022f), end = 1f)

    // The round badge.
    val badge = lifted(1f, 0f, 0.715f, 0.016f)
    m.ball(badge, V3(0.056f, 0.056f, 0.010f), Surface.SeatFrame, 8)
    m.tube(28, 0.007f, Surface.Metal, 6) { badge + V3(0.058f * cos(it * TURN), 0.058f * sin(it * TURN), 0.006f) }
    m.ball(badge + V3(0.004f, 0.006f, 0.008f), V3(0.026f, 0.034f, 0.010f), Surface.Metal, 6)
    m.ball(badge + V3(-0.016f, -0.022f, 0.008f), V3(0.018f, 0.016f, 0.010f), Surface.Metal, 5)

    for (side in floatArrayOf(-1f, 1f)) {
      headlight(side)
      // Vents below them, with a bright blade.
      patch(1f, dark, 0.005f) { u, v ->
        side * (0.68f + 0.31f * u) to 0.30f + 0.02f * u + (0.10f + 0.10f * u) * v
      }
      line(1f, 0.008f, Surface.Metal) { side * (0.71f + 0.26f * it) to 0.335f + 0.035f * it }
      line(1f, 0.010f, paint) { side * (0.66f + 0.40f * it) to 0.285f + 0.02f * it }
    }
    line(1f, 0.013f, paint, 40) { (it * 2 - 1) * 1.05f to 0.235f } // Chin spoiler.
  }

  /**
   * Traced from photos: a blunt, leaning edge beside the grille, a nearly flat bottom that curls up
   * at the corner, and a top that climbs with the bonnet to a rounded end just past the corner.
   */
  private fun headlight(side: Float) {
    fun trace(points: List<Pair<Float, Float>>, t: Float): Pair<Float, Float> {
      val at = t.coerceIn(0f, 1f) * (points.size - 1)
      val i = at.toInt().coerceAtMost(points.size - 2)
      val f = at - i
      fun mix(pick: (Pair<Float, Float>) -> Float): Float {
        val p1 = pick(points[i])
        val p2 = pick(points[i + 1])
        val p0 = if (i > 0) pick(points[i - 1]) else 2 * p1 - p2
        val p3 = if (i < points.size - 2) pick(points[i + 2]) else 2 * p2 - p1
        return p1 + 0.5f * f * (p2 - p0 + f * (2 * p0 - 5 * p1 + 4 * p2 - p3 + f * (3 * (p1 - p2) + p3 - p0)))
      }
      return mix { it.first } to mix { it.second }
    }
    /** [u] runs from the grille to the side, [v] from the bottom to the top. */
    fun shape(u: Float, v: Float): Pair<Float, Float> {
      val (bs, by) = trace(LAMP_BOTTOM, u)
      val (ts, ty) = trace(LAMP_TOP, u)
      return side * (bs + (ts - bs) * v) to by + (ty - by) * v
    }
    fun part(
        surface: Surface, lift: Float, from: Float, to: Float, low: (Float) -> Float, high: (Float) -> Float,
        glow: Float = 0f, rows: Int = 6,
    ) =
        patch(1f, surface, lift, glow, 40, rows, sunk = 0.9f) { a, b ->
          val u = from + (to - from) * a
          shape(u, low(u) + (high(u) - low(u)) * b)
        }

    fun wire(radius: Float, lift: Float, steps: Int, at: (Float) -> Pair<Float, Float>) =
        m.tube(steps, radius, Surface.Metal, 6) { t ->
          val (s, y) = at(t.coerceIn(0f, 1f))
          lifted(1f, s, y, lift)
        }

    // Black gap, then the clear lens over a silver housing.
    patch(1f, Surface.Rubber, 0.003f, columns = 48, rows = 10) { u, v ->
      val (s, y) = shape(u, v)
      side * 0.87f + (s - side * 0.87f) * 1.03f to 0.755f + (y - 0.755f) * 1.07f
    }
    part(Surface.Headlight, 0.006f, 0f, 1f, { 0f }, { 1f }, 0.03f, 10)
    // Dark inside, from the grille to just behind the projector.
    part(Surface.Mask, 0.009f, 0.03f, 0.50f, { 0.09f }, { 0.80f - 0.12f * it })
    // The pale light band under the bonnet line, and the bright lower lip.
    part(Surface.PlateWhite, 0.010f, 0.02f, 0.93f, { 0.85f - 0.12f * it }, { 0.96f }, 0.12f, 3)
    wire(0.003f, 0.008f, 40) { shape(0.02f + 0.92f * it, 0.05f) }

    fun disc(s: Float, y: Float, radius: Float, dome: Float, surface: Surface, lift: Float, glow: Float = 0f) =
        m.sheet(28, 5, surface, around = centre, glow = glow) { u, v ->
          val r = radius * (1 - v)
          lifted(1f, side * (s + r * cos(u * TURN) / 1.1f), y + r * sin(u * TURN), lift + dome * (1 - (1 - v) * (1 - v)))
        }
    // Projector: a silver bowl, chrome ring, dark well and clear round lens.
    disc(0.920f, 0.727f, 0.061f, -0.001f, Surface.SeatFrame, 0.0105f)
    disc(0.920f, 0.727f, 0.040f, 0.002f, Surface.Metal, 0.012f)
    disc(0.920f, 0.727f, 0.032f, 0.002f, Surface.Mask, 0.014f)
    disc(0.920f, 0.727f, 0.026f, 0.005f, Surface.Glass, 0.015f, 0.01f)
    disc(0.914f, 0.737f, 0.005f, 0.001f, Surface.Headlight, 0.0205f, 0.08f)
    // High beam: upright facets of a reflector, catching the light differently.
    for (i in 0..4) {
      val facet = if (i % 2 == 0) Surface.SeatFrame else Surface.Metal
      val drop = 0.05f * abs(i - 2)
      part(facet, 0.011f, 0.15f + 0.034f * i, 0.182f + 0.034f * i, { 0.26f + drop }, { 0.70f - drop }, rows = 3)
    }
    // The chrome eyebrow, from the light band down between the two.
    wire(0.0035f, 0.013f, 24) { t ->
      val angle = (0.45f + 0.60f * t) * PI.toFloat()
      side * (0.920f + 0.092f * cos(angle)) to 0.716f + 0.074f * sin(angle)
    }
    // Ribbed clear corner with a hint of the amber bulb behind it.
    for (i in 0..4) wire(0.0016f, 0.007f, 10) { shape(0.74f + 0.035f * i, 0.16f + 0.56f * it) }
    part(Surface.Gold, 0.0085f, 0.685f, 0.715f, { 0.20f }, { 0.42f }, 0.02f, 4)
  }

  // ---- Back ----

  private fun rear() {
    for (side in floatArrayOf(-1f, 1f)) {
      val bands = listOf(0f, 0.018f, 0.18f, 0.42f, 0.657f, 0.704f, 0.982f, 1f)
      val across = listOf(0f, 0.018f, 0.14f, 0.88f, 0.982f, 1f)
      fun lens(u: Float, v: Float, lift: Float): V3 {
        val corner = (1 - ease(0f, 0.16f, minOf(v, 1 - v))) * 0.027f
        val s = 0.794f + corner + (0.433f - 2 * corner - 0.068f * v) * u
        val y = 0.714f + 0.313f * v + 0.016f * u
        return lifted(-1f, side * s, y, lift)
      }
      for (i in 0 until bands.lastIndex) for (j in 0 until across.lastIndex) {
        val surface = when {
          i == 0 || i == bands.lastIndex - 1 || j == 0 || j == across.lastIndex - 1 -> Surface.Rubber
          i == 2 && j in 1..2 -> Surface.Headlight
          else -> Surface.PaintRed
        }
        val bar = i == 4 && j == 2
        m.sheet(if (j == 2) span(20, 10) else span(4, 2), span(6, 2), surface, around = centre,
            glow = if (bar) 0.10f else 0f) { a, b ->
          val u = across[j] + (across[j + 1] - across[j]) * a
          val v = bands[i] + (bands[i + 1] - bands[i]) * b
          val bead = if (bar) 0.002f * sin(PI.toFloat() * b) * sin(PI.toFloat() * a) else 0f
          lens(u, v, 0.013f + 0.006f * sin(v * PI.toFloat()) + bead)
        }
      }
      for (edge in 0..3) m.sheet(32, 1, Surface.Rubber, around = centre) { t, v ->
        lens(if (edge < 2) t else (edge - 2).toFloat(), if (edge >= 2) t else edge.toFloat(),
            -0.010f + 0.023f * v + 0.006f * sin((if (edge >= 2) t else edge.toFloat()) * PI.toFloat()) * v)
      }
      for (x in floatArrayOf(0.495f, 0.605f)) pipe(V3(side * x, 0.345f, tailZ(x, 0.37f)))
    }
    m.pillow(
        V3(0f, 0.918f, 0f), V3(0.43f, 0.025f, 0.026f), 0.019f, paint, 2, Triple(14, 0, 0)) {
          V3(it.x, it.y - 0.05f * it.x * it.x, it.z + tailZ(it.x, 0.918f) - 0.012f)
        }
    plate(V3(0f, 0.790f, tailZ(0f, 0.790f) + 0.014f), end = -1f)
  }

  private fun pipe(at: V3) {
    val steel = Surface.SeatFrame
    m.sheet(20, 1, steel, around = at) { u, v ->
      at + V3(0.047f * cos(u * TURN), 0.047f * sin(u * TURN), 0.16f - 0.21f * v)
    }
    m.tube(20, 0.005f, steel, 6) { at + V3(0.045f * cos(it * TURN), 0.045f * sin(it * TURN), -0.05f) }
    m.sheet(20, 3, Surface.Mask, facing = at + V3(0f, 0f, -5f)) { u, v ->
      at + V3(0.041f * cos(u * TURN), 0.041f * sin(u * TURN), 0f) * (1 - v) + V3(0f, 0f, -0.048f + 0.1f * v)
    }
  }

  // ---- Plates ----

  /** Black with white characters. The number is made up. */
  private fun plate(at: V3, end: Float) {
    val face = at + V3(0f, 0f, end * 0.002f)
    m.pillow(face, V3(0.183f, 0.065f, 0.005f), 0.0045f, Surface.Mask, 1)
    // A white rim around the black, not behind it, where it could show through.
    for (side in floatArrayOf(-1f, 1f)) {
      m.pillow(face + V3(0f, side * 0.067f, 0f), V3(0.188f, 0.003f, 0.005f), 0.002f, Surface.PlateWhite, 1, glow = 0.02f)
      m.pillow(face + V3(side * 0.185f, 0f, 0f), V3(0.003f, 0.065f, 0.005f), 0.002f, Surface.PlateWhite, 1, glow = 0.02f)
    }
    // Right is +x when you look at the back of the car, and -x at the front.
    val right = -end
    fun write(text: String, middle: Float, base: Float, width: Float, height: Float, gap: Float, thick: Float) {
      val step = width + gap
      text.forEachIndexed { i, letter ->
        val left = middle + (i - (text.length - 1) / 2f) * step - width / 2
        for (stroke in GLYPHS.getValue(letter)) {
          m.tube((stroke.size - 1) * 3, thick, Surface.PlateWhite, 5, glow = 0.05f) { t ->
            val place = t.coerceIn(0f, 1f) * (stroke.size - 1)
            val n = place.toInt().coerceAtMost(stroke.size - 2)
            val (ax, ay) = stroke[n]
            val (bx, by) = stroke[n + 1]
            val x = left + width * (ax + (bx - ax) * (place - n))
            val y = base + height * (ay + (by - ay) * (place - n))
            // Half a stroke stands out from the plate.
            at + V3(right * x, y, end * 0.0075f)
          }
        }
      }
    }
    val stacked = end > 0
    val shift = if (stacked) 0.013f else 0f
    val size = if (stacked) 0.033f else 0.036f
    write("000", -0.092f * size / 0.036f + shift, -0.050f + shift, size, 0.076f, 0.018f, 0.0052f)
    write("PLX", 0.092f * size / 0.036f + shift, -0.050f + shift, size, 0.076f, 0.018f, 0.0052f)
    if (stacked) "QLD".forEachIndexed { i, letter -> write("$letter", -0.165f, 0.018f - 0.030f * i, 0.015f, 0.022f, 0f, 0.002f) }
    else write("QLD", 0f, 0.037f, 0.010f, 0.016f, 0.006f, 0.0016f)
    m.ball(at + V3(right * shift, shift - 0.012f, end * 0.007f), V3(0.005f, 0.005f, 0.003f), Surface.PlateWhite, 4, 0.05f)
  }

  // ---- Sides ----

  private fun sideDetails(side: Float) {
    val ventRows = listOf(0f, 0.055f, 0.64f, 0.71f, 0.95f, 1f)
    val ventCols = listOf(0f, 0.12f, 0.88f, 1f)
    fun vent(u: Float, v: Float, lift: Float): V3 {
      val y = 0.37f + 0.365f * v
      val z = 1.034f + 0.113f * v + (2 * u - 1) * (0.039f + 0.022f * v)
      return V3(side * (outerX(z, y) + lift), y, z)
    }
    for (i in 0 until ventRows.lastIndex) for (j in 0..2) {
      val slot = j == 1 && (i == 1 || i == 3)
      fun point(a: Float, b: Float, depth: Float) = vent(
          ventCols[j] + (ventCols[j + 1] - ventCols[j]) * a,
          ventRows[i] + (ventRows[i + 1] - ventRows[i]) * b, depth)
      m.sheet(2, span(4), if (slot) Surface.Mask else Surface.Metal, around = centre) { a, b ->
        point(a, b, if (slot) 0.013f else 0.024f)
      }
      if (slot) for (edge in 0..3) m.sheet(4, 1, Surface.SeatFrame, around = centre) { t, v ->
        point(if (edge < 2) t else (edge - 2).toFloat(), if (edge >= 2) t else edge.toFloat(), 0.013f + 0.011f * v)
      }
    }
    for (edge in 0..3) m.sheet(6, 1, Surface.SeatFrame, around = centre) { t, v ->
      vent(if (edge < 2) t else (edge - 2).toFloat(), if (edge >= 2) t else edge.toFloat(), -0.008f + 0.032f * v)
    }

    // Door and fuel flap gaps.
    seam(side, V3(0f, 0.690f, TAIL), V3(0f, 0.665f, REAR_AXLE - ARCH + 0.16f))
    if (side > 0) {
      m.tube(28, 0.003f, Surface.Rubber, 4) {
        val y = 0.925f + 0.085f * sin(it * TURN)
        val z = -1.69f + 0.085f * cos(it * TURN)
        V3(side * (outerX(z, y) + 0.003f), y, z)
      }
    }
    val grip = V3(0f, 0.890f, -0.04f)
    m.pillow(V3(side * (outerX(grip.z, grip.y) + 0.023f), grip.y, grip.z),
        V3(0.012f, 0.014f, 0.105f), 0.010f, paint, 2) {
      it + V3(-side * 0.021f * ease(0.062f, 0.10f, abs(it.z - grip.z)), 0f, 0f)
    }

    val mirror = V3(side * 1.02f, 1.050f, 0.70f)
    fun mirrorPoint(u: Float, ring: Int): V3 {
      val angle = u * TURN
      fun corner(x: Float) = sign(x) * abs(x).coerceAtLeast(0f).pow(0.40f)
      val width = when (ring) { 0 -> 0.071f; 3 -> 0.093f; else -> 0.105f }
      val height = when (ring) { 0 -> 0.034f; 3 -> 0.047f; else -> 0.058f }
      val x = width * corner(cos(angle))
      val y = height * corner(sin(angle))
      val z = when (ring) { 0 -> 0.071f; 1 -> 0.041f; 2 -> -0.068f; else -> -0.062f }
      return mirror + V3(side * x, y - 0.10f * z, z - 0.18f * x)
    }
    for (ring in 0..2) m.sheet(32, 1, if (ring == 2) Surface.Trim else paint, around = mirror) { u, v ->
      val a = mirrorPoint(u, ring)
      a + (mirrorPoint(u, ring + 1) - a) * v
    }
    for (ring in listOf(0, 3)) {
      val mid = (mirrorPoint(0f, ring) + mirrorPoint(0.5f, ring)) * 0.5f
      m.sheet(32, 1, if (ring == 0) paint else Surface.Glass, around = mirror) { u, v ->
        mid + (mirrorPoint(u, ring) - mid) * v
      }
    }
    m.pillow(V3(side * 0.898f, 1.017f, 0.736f), V3(0.057f, 0.035f, 0.063f),
        0.012f, Surface.GlossBlack, 1) {
      it + V3(0f, 0.14f * (abs(it.x) - 0.898f), 0.35f * (it.y - 1.017f))
    }
  }

  private fun wheel(side: Float, z: Float) {
    val at = V3(side * 0.80f, HUB, z)
    fun ring(u: Float, radius: Float, x: Float) =
        at + V3(side * x, radius * cos(u * TURN), radius * sin(u * TURN))
    // Close the inner bead against the wheel well.
    m.sheet(36, 1, Surface.Mask, facing = at - V3(side, 0f, 0f)) { u, v ->
      ring(u, 0.251f * v, -0.118f)
    }
    // Low-profile tyre with a square shoulder.
    m.sheet(36, 8, Surface.Rubber, around = at) { u, v ->
      val angle = v * PI.toFloat()
      val x = -cos(angle).let { sign(it) * abs(it).pow(0.45f) } * 0.118f
      ring(u, 0.251f + 0.086f * sin(angle).coerceAtLeast(0f).pow(0.45f), x)
    }
    m.sheet(36, 1, Surface.GlossBlack, facing = at) { u, v -> ring(u, 0.245f, 0.116f - 0.136f * v) }
    m.sheet(36, 1, Surface.Mask, facing = at + V3(side * 9f, 0f, 0f)) { u, v -> ring(u, 0.245f * (1 - v), -0.02f) }
    m.sheet(24, 1, Surface.SeatFrame, facing = at + V3(side * 9f, 0f, 0f)) { u, v -> // Brake disc.
      ring(u, 0.127f - 0.067f * v, 0.0f)
    }
    m.sheet(36, 1, Surface.Metal, facing = at + V3(side * 9f, 0f, 0f)) { u, v ->
      ring(u, 0.245f + 0.006f * v, 0.116f + 0.002f * v)
    }
    // Five pairs of spokes: machined faces on dark sides.
    for (i in 0 until 5) for (twin in floatArrayOf(-1f, 1f)) {
      val turn = i * TURN / 5
      fun blade(radius: Float) = 0.010f + 0.017f * ease(0.045f, 0.24f, radius)
      fun spoke(radius: Float, across: Float, x: Float): V3 {
        val off = twin * (0.016f + 0.16f * (radius - 0.045f)) + across * blade(radius)
        val along = sqrt((radius * radius - off * off).coerceAtLeast(0f))
        return at + V3(side * x, along * cos(turn) - off * sin(turn), along * sin(turn) + off * cos(turn))
      }
      fun face(radius: Float) = 0.083f + 0.12f * radius
      for (edge in floatArrayOf(-1f, 1f)) {
        m.sheet(3, 1, Surface.GlossBlack, around = spoke(0.15f, 0f, 0.07f)) { u, v ->
          val radius = 0.032f + 0.213f * u
          spoke(radius, edge, face(radius) - 0.05f * v)
        }
      }
      m.sheet(3, 1, Surface.Metal, facing = at + V3(side * 9f, 0f, 0f)) { u, v ->
        val radius = 0.032f + 0.213f * u
        val across = v * 2 - 1
        spoke(radius, across, face(radius))
      }
    }
    m.ball(at + V3(side * 0.085f, 0f, 0f), V3(0.016f, 0.045f, 0.045f), Surface.SeatFrame, 5)
    m.ball(at + V3(side * 0.094f, 0f, 0f), V3(0.012f, 0.026f, 0.026f), Surface.Metal, 5)
    for (i in 0 until 5) {
      val angle = (i + 0.5f) / 5
      m.ball(ring(angle, 0.058f, 0.083f), V3(0.012f, 0.009f, 0.009f), Surface.Metal, 4)
    }
  }

  private companion object {
    const val SILL = 0.21f
    const val HUB = 0.337f
    const val ARCH = 0.385f
    const val FRONT_AXLE = 1.64f
    const val REAR_AXLE = -1.37f
    const val NOSE = 2.17f
    const val TAIL = -2.36f
    const val BONNET = 1.08f
    const val SCREEN_TOP = 0.36f
    const val ROOF_END = -0.42f
    const val SAIL_END = -0.80f

    /** Measured from side-on photos: place along the car, then height, in metres. */
    val BELT =
        listOf(
            -2.36f to 1.125f, -1.6f to 1.135f, -0.80f to 1.135f, -0.50f to 1.065f, -0.20f to 1.035f,
            0.40f to 0.995f, 0.92f to 0.975f, 1.18f to 1.030f, 1.55f to 1.000f, 1.80f to 0.945f,
            2.05f to 0.888f, 2.17f to 0.855f)
    val ROOF =
        listOf(
            -0.80f to 1.135f, -0.74f to 1.170f, -0.66f to 1.270f, -0.57f to 1.370f, -0.47f to 1.430f,
            -0.35f to 1.459f, -0.18f to 1.468f, 0.02f to 1.460f, 0.20f to 1.427f, 0.38f to 1.370f,
            0.67f to 1.252f, 0.96f to 1.115f, 1.15f to 1.028f)

    /** Headlight edges from the grille outwards: place along the nose, then height. */
    val LAMP_BOTTOM =
        listOf(
            0.605f to 0.660f, 0.690f to 0.660f, 0.775f to 0.657f, 0.855f to 0.652f, 0.930f to 0.658f,
            0.995f to 0.680f, 1.050f to 0.712f, 1.095f to 0.752f, 1.130f to 0.805f)
    val LAMP_TOP =
        listOf(
            0.655f to 0.758f, 0.725f to 0.776f, 0.795f to 0.792f, 0.865f to 0.807f, 0.930f to 0.820f,
            0.990f to 0.831f, 1.045f to 0.840f, 1.095f to 0.845f, 1.130f to 0.830f)

    /** A lion holding a stone, in a box from -1 to 1. */
    val LION: List<List<Pair<Float, Float>>> =
        listOf(
            listOf(-0.6f to -0.05f, -0.3f to 0.18f, 0.1f to 0.22f, 0.45f to 0.12f), // Back.
            listOf(0.35f to 0.2f, 0.42f to 0.52f, 0.68f to 0.6f, 0.82f to 0.38f, 0.7f to 0.15f, 0.48f to 0.08f), // Mane.
            listOf(0.5f to 0.1f, 0.35f to -0.15f, 0.12f to -0.32f), // A paw reaching for the stone.
            listOf(-0.42f to 0.05f, -0.5f to -0.3f, -0.62f to -0.55f), // Back legs.
            listOf(-0.2f to 0.1f, -0.15f to -0.25f, -0.2f to -0.55f),
            listOf(-0.6f to -0.05f, -0.82f to 0.22f, -0.7f to 0.5f, -0.55f to 0.42f), // Tail.
            listOf(0.05f to -0.4f, 0.0f to -0.55f, -0.08f to -0.48f, -0.04f to -0.36f, 0.05f to -0.4f), // Stone.
        )

    /** Letters as pen strokes in a 1 by 1 box, with y up. */
    val GLYPHS: Map<Char, List<List<Pair<Float, Float>>>> = run {
      val round =
          List(21) {
            val a = it * TURN / 20
            fun soft(value: Float) = sign(value) * abs(value).pow(0.55f)
            0.5f + 0.5f * soft(cos(a)) to 0.5f + 0.5f * soft(sin(a))
          }
      mapOf(
          '0' to listOf(round),
          'Q' to listOf(round, listOf(0.6f to 0.3f, 1.05f to -0.08f)),
          'P' to
              listOf(
                  listOf(0f to 0f, 0f to 1f),
                  listOf(0f to 1f, 0.6f to 1f, 0.9f to 0.92f, 1f to 0.75f, 0.9f to 0.56f, 0.6f to 0.48f, 0f to 0.48f),
              ),
          'L' to listOf(listOf(0f to 1f, 0f to 0f), listOf(0f to 0f, 0.95f to 0f)),
          'X' to listOf(listOf(0f to 0f, 1f to 1f), listOf(0f to 1f, 1f to 0f)),
          'D' to
              listOf(
                  listOf(0f to 0f, 0f to 1f),
                  listOf(0f to 1f, 0.5f to 1f, 0.9f to 0.85f, 1f to 0.5f, 0.9f to 0.15f, 0.5f to 0f, 0f to 0f),
              ),
      )
    }
  }
}
