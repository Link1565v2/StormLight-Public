package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val TURN = 2 * PI.toFloat()
private const val HALF = PI.toFloat() / 2
private val LIGHT = V3(0.46f, 0.44f, 0.41f)

/** Everyone is as easy to see in the dark as this makes them. */
private const val GLOW = 0.12f

/**
 * One avatar's meshes, made once and shared by all that is drawn of it. The head faces +Z and is centred between the
 * eyes; the body has its shoulders at y = 0; the legs are described at each. Making them takes a moment: not while drawing.
 */
class AvatarModel(val avatar: Avatar) {
  private val shape = HeadShape(avatar)

  /** By [Look]. */
  private val made = Look.entries.map { lazy { HeadBuilder(avatar, shape, it, 1f).build().roomy() } }

  /** For each [Look]. (Each part is made when it is first wanted: the editor's little pictures need only some.) */
  val heads: List<Mesh3>
    get() = made.map { it.value }

  fun head(look: Look): Mesh3 = made[look.ordinal].value

  val body: Mesh3 by lazy { AvatarBody.top(avatar, 1f).roomy() }
  /** The same with fewer corners, for people some rows away. */
  val farHead: Mesh3 by lazy { HeadBuilder(avatar, shape, Look.Calm, ROUGH).build().roomy() }
  val farBody: Mesh3 by lazy { AvatarBody.top(avatar, 0.62f).roomy() }
  /** From the hips at y = 0 down to the floor [LEGS] below, for people who stand. */
  val standing: Mesh3 by lazy { AvatarBody.legs(avatar, seated = false).roomy() }
  /** The same for people who sit: the knees forward, and the feet down. */
  val seated: Mesh3 by lazy { AvatarBody.legs(avatar, seated = true).roomy() }

  /** Makes all of it now, so that nothing is left to make while drawing. */
  fun prepare(): AvatarModel {
    heads
    listOf(body, farHead, farBody, standing, seated)
    return this
  }
  val skin: Surface = avatar.colour(AvatarPart.Skin)
  val hands = 0.94f + 0.03f * avatar[AvatarPart.Build]

  /** What a face does: most of the time nothing, a blink, or a mouth half or wide open to talk. */
  enum class Look { Calm, Blink, Talk, Loud }

  companion object {
    /** How long the legs are, and how far under a head they begin: just inside the body. */
    const val LEGS = 1.04f
    const val HIPS = 0.58f
    /** How far under the eyes the shoulders are, and how far behind them. */
    const val SHOULDERS = 0.185f
    const val BEHIND = 0.07f

    private const val ROUGH = 0.42f
    private const val CORNERS = 384
    private const val ORDER = 2304

    /**
     * With room to spare up to the next of a few sizes, which is never drawn: a headset can then put someone's new look in
     * the meshes it has for them, instead of making and keeping more.
     */
    private fun Mesh3.roomy(): Mesh3 {
      val corners = (vertexCount + CORNERS - 1) / CORNERS * CORNERS
      return Mesh3(
          positions.copyOf(corners * 3), FloatArray(corners * 3) { normals.getOrElse(it) { _ -> if (it % 3 == 1) 1f else 0f } },
          uvs.copyOf(corners * 2), colors.copyOf(corners), indices.copyOf((indices.size + ORDER - 1) / ORDER * ORDER))
    }

    private const val KEPT = 24
    private val made = object : LinkedHashMap<Avatar, AvatarModel>(16, 0.75f, true) {
      override fun removeEldestEntry(eldest: Map.Entry<Avatar, AvatarModel>) = size > KEPT
    }

    /** [avatar]'s meshes, made now unless they were not long ago. The oldest are let go. */
    fun of(avatar: Avatar): AvatarModel {
      synchronized(made) { made[avatar] }?.let { return it }
      val model = AvatarModel(avatar)
      return synchronized(made) { made.getOrPut(avatar) { model } }
    }
  }
}

/** The surface of a head, for everything else to sit on. Angles: [a] round from the front to +X, [b] down from the top. */
internal class HeadShape(avatar: Avatar) {
  private val face = avatar[AvatarPart.Face]
  private val size = 1.03f - 0.02f * avatar[AvatarPart.Height] + 0.01f * avatar[AvatarPart.Build]
  val rx = size * floatArrayOf(0.126f, 0.116f, 0.118f, 0.122f, 0.108f, 0.124f)[face]
  val ry = size * floatArrayOf(0.134f, 0.146f, 0.142f, 0.144f, 0.156f, 0.142f)[face]
  val rz = size * 0.126f
  /** Below the middle: how square it is, and how much it narrows to the chin. */
  private val square = floatArrayOf(2.15f, 2.1f, 3.3f, 1.9f, 2.4f, 2.9f)[face]
  private val narrows = floatArrayOf(0f, 0.06f, 0.05f, 0.24f, 0.08f, -0.07f)[face]
  val middle = V3(0f, 0.012f, 0.066f - rz)

  private fun wide(b: Float): Float {
    if (b <= HALF) return sin(max(b, 0f))
    val t = -cos(min(b, PI.toFloat()))
    return (1 - t.pow(square)).coerceAtLeast(0f).pow(1 / 2.15f) * (1 - narrows * t * t * (3 - 2 * t))
  }

  fun at(a: Float, b: Float, lift: Float = 0f): V3 {
    val w = wide(b)
    // Hair and hats stand off sideways and up from an egg like this, whatever the jaw does.
    val out = V3(sin(a) * sin(b), cos(b), cos(a) * sin(b))
    return middle + V3(sin(a) * w * rx, cos(b) * ry, cos(a) * w * rz) + out * lift
  }

  /** The angle down to height [y]. */
  fun down(y: Float) = acos(((y - middle.y) / ry).coerceIn(-1f, 1f))

  /** The spot on the face [x] to the side and [y] up from between the eyes, [lift] in front of the skin. */
  fun face(x: Float, y: Float, lift: Float = 0f): V3 {
    val b = down(y)
    val w = wide(b).coerceAtLeast(0.02f)
    val a = asin((x / (w * rx)).coerceIn(-0.98f, 0.98f))
    val p = at(a, b)
    val e = 0.004f
    val n = (at(a + e, b) - at(a - e, b)).cross(at(a, b + e) - at(a, b - e)).normalized()
    return p + (if (n.dot(p - middle) < 0) n * -1f else n) * lift
  }
}

private class HeadBuilder(private val avatar: Avatar, private val head: HeadShape, private val look: AvatarModel.Look, private val detail: Float) {
  private val mesh = MeshBuilder(detail)
  private val skin = avatar.colour(AvatarPart.Skin)
  private val tone = AvatarColours.tone(avatar[AvatarPart.Skin])
  private val shade = tone.shade
  /** For closed eyes, which are black on every skin that shows it. */
  private val lash = if (skin == Surface.ClothBlack) tone.ink else Surface.HairBlack
  private val hair = avatar.colour(AvatarPart.HairColour)
  private val hat = Hat.entries[avatar[AvatarPart.Hat]]
  private val hatColour = avatar.colour(AvatarPart.HatColour)
  private val style = avatar[AvatarPart.Hair]
  private val gap = 0.037f + 0.0032f * avatar[AvatarPart.EyeGap]

  /** In the order of [AvatarPart.Hat]. [line]: how high above the eyes it sits, for the hair to stay under it. */
  private enum class Hat(val line: Float = 9f, val covers: Boolean = false) {
    None, Cap(0.066f), Beanie(0.058f), Sun(0.070f), Top(0.078f), Band, Phones, Scarf(covers = true), Turban(0.056f, covers = true), Crown, Party
  }

  fun build(): Mesh3 {
    mesh.openness = { 1f }
    mesh.sheet(22, 15, skin, around = head.middle, glow = GLOW) { u, v -> head.at(u * TURN, v * PI.toFloat()) }
    if (hat != Hat.Scarf) for (side in SIDES) ear(side)
    cheeks()
    for (side in SIDES) {
      eye(side)
      brow(side)
    }
    nose()
    beard()
    mouth()
    if (!hat.covers) hair()
    glasses()
    hat()
    return mesh.build(emptyList(), LIGHT)
  }

  // ---- Drawing on the face ----

  private val ahead = V3(0f, 0f, 9f)

  /** A flat shape on the face. [edge]: how far each way from its middle at each angle. */
  private fun spot(x: Float, y: Float, surface: Surface, lift: Float, parts: Int = 14, rings: Int = 2, glow: Float = GLOW, edge: (Float) -> Pair<Float, Float>) =
      mesh.sheet(parts, rings, surface, facing = ahead, glow = glow) { u, v ->
        val (ex, ey) = edge(u * TURN)
        head.face(x + ex * v, y + ey * v, lift)
      }

  private fun oval(x: Float, y: Float, w: Float, h: Float, surface: Surface, lift: Float, parts: Int = 14, glow: Float = GLOW) =
      spot(x, y, surface, lift, parts, glow = glow) { cos(it) * w to sin(it) * h }

  /** A line on the face along [way], [thick] at each spot. Rounded: it stands out in the middle. */
  private fun line(parts: Int, surface: Surface, lift: Float, thick: (Float) -> Float, bulge: Float = 0f, way: (Float) -> Pair<Float, Float>) =
      mesh.sheet(parts, if (bulge > 0) 4 else 2, surface, facing = ahead, glow = GLOW) { u, v ->
        val (x, y) = way(u)
        val (x1, y1) = way(u + 0.01f)
        val (x0, y0) = way(u - 0.01f)
        val long = sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0)).coerceAtLeast(1e-6f)
        val across = (v * 2 - 1) * thick(u)
        head.face(x - (y1 - y0) / long * across, y + (x1 - x0) / long * across, lift + bulge * (1 - (v * 2 - 1) * (v * 2 - 1)))
      }

  /** Thick in the middle of a line and round at its ends. */
  private fun round(thick: Float): (Float) -> Float = { u -> thick * sqrt((1 - (2 * u - 1).pow(6)).coerceAtLeast(0f)) }

  private fun ear(side: Float) {
    val a = side * HALF * 1.04f
    val at = head.at(a, head.down(-0.012f), -0.001f)
    mesh.ball(at, V3(0.013f, 0.027f, 0.018f), skin, 5, GLOW)
    mesh.ball(at + V3(side * 0.0085f, 0f, 0.003f), V3(0.006f, 0.017f, 0.011f), shade, 4, GLOW)
  }

  private fun cheeks() {
    val kind = avatar[AvatarPart.Cheeks]
    if (kind == 1 || kind == 3) for (side in SIDES) spot(side * 0.062f, -0.036f, if (tone.darkBlush) Surface.BlushDark else Surface.BlushLight, 0.0024f, 14, 3) { cos(it) * 0.0155f to sin(it) * 0.0100f }
    if (kind == 2 || kind == 3) for (side in SIDES) for ((x, y) in listOf(0.046f to -0.024f, 0.058f to -0.021f, 0.070f to -0.025f, 0.052f to -0.034f, 0.064f to -0.034f))
        oval(side * x, y, 0.0023f, 0.0023f, tone.spots, 0.0034f, 7)
    if (kind == 4) oval(0.044f, -0.050f, 0.003f, 0.003f, Surface.HairDark, 0.0016f, 8)
  }

  private fun eye(side: Float) {
    val kind = avatar[AvatarPart.Eyes]
    val x = side * gap
    if (look == AvatarModel.Look.Blink || kind == 4) {
      // Closed: the lid's line hangs down in a blink, and up when it smiles.
      val up = if (kind == 4) 0.011f else -0.007f
      line(10, lash, 0.0024f, round(0.0027f)) { u -> x + (u - 0.5f) * 0.036f to -0.002f + up * (1 - (2 * u - 1) * (2 * u - 1)) - up * 0.4f }
      return
    }
    if (kind == 1) {
      oval(x, 0f, 0.0088f, 0.0125f, Surface.HairBlack, 0.0024f)
      oval(x + 0.003f, 0.0048f, 0.0027f, 0.0032f, Surface.PlateWhite, 0.0036f, 8, 0.5f)
      return
    }
    class Kind(val w: Float, val h: Float, val iris: Float, val lid: Float = 1f, val tilt: Float = 0f, val lash: Float = 0.0022f, val pointed: Float = 1f)
    val it = when (kind) {
      2 -> Kind(0.0195f, 0.0130f, 0.0098f, 0.92f, 0.10f, pointed = 1.5f)
      3 -> Kind(0.0180f, 0.0150f, 0.0100f, 0.10f, -0.06f, 0.0030f)
      5 -> Kind(0.0195f, 0.0225f, 0.0135f)
      6 -> Kind(0.0180f, 0.0180f, 0.0115f, 0.95f, 0.08f, 0.0036f)
      7 -> Kind(0.0200f, 0.0098f, 0.0088f, 0.75f, 0.14f, 0.0026f, 1.6f)
      else -> Kind(0.0172f, 0.0190f, 0.0116f)
    }
    val lean = it.tilt * side
    fun edge(angle: Float, grow: Float = 0f): Pair<Float, Float> {
      val c = cos(angle)
      val s = sin(angle)
      val w = (it.w + grow) * c
      val h = min((it.h + grow) * abs(s).pow(it.pointed) * (if (s < 0) -0.92f else 1f), it.h * it.lid + grow)
      return w to h + w * lean
    }
    spot(x, 0f, Surface.PlateWhite, 0.0014f, 18, glow = 0.3f) { a -> edge(a) }
    // The iris stays within the lids.
    fun within(w: Float, h: Float, dx: Float = 0f, dy: Float = 0f): (Float) -> Pair<Float, Float> = { a ->
      val ix = dx + cos(a) * w
      val across = (ix / it.w).coerceIn(-1f, 1f)
      val tall = it.h * sqrt(1 - across * across).pow(it.pointed)
      ix - dx to (dy + sin(a) * h).coerceIn(-tall * 0.92f + ix * lean, min(tall, it.h * it.lid) + ix * lean) - dy
    }
    // (Eyes that look a little inward meet the viewer's.)
    val inward = -side * 0.0016f
    spot(x + inward, 0f, avatar.colour(AvatarPart.EyeColour), 0.0024f, 14, edge = within(it.iris, it.iris * 1.08f, inward))
    spot(x + inward, 0f, Surface.HairBlack, 0.0032f, 12, edge = within(it.iris * 0.56f, it.iris * 0.62f, inward))
    oval(x + inward + 0.0036f, min(0.0046f, it.h * it.lid - 0.0030f), 0.0027f, 0.0027f, Surface.PlateWhite, 0.0041f, 8, 0.6f)
    // The upper lid's edge, which makes an eye of it.
    line(10, Surface.HairBlack, 0.0036f, { u -> it.lash * (0.55f + 0.45f * sin(u.coerceIn(0f, 1f) * PI.toFloat())) }) { u ->
      val (ex, ey) = edge(PI.toFloat() * (1 - u.coerceIn(0.02f, 0.98f)), 0.0008f)
      x + ex to ey
    }
    if (kind == 6) for (k in 0..2) {
      val from = edge(HALF - side * (0.75f + 0.33f * k), 0.0008f)
      val long = 0.0085f - 0.001f * k
      val way = 0.95f - 0.32f * k
      line(3, Surface.HairBlack, 0.0036f, { u -> 0.0017f * (1.15f - u.coerceIn(0f, 1f)) }) { u -> x + from.first + side * cos(way) * long * u to from.second + sin(way) * long * u }
    }
  }

  private fun brow(side: Float) {
    val kind = avatar[AvatarPart.Brows]
    if (kind == 6) return
    val eyes = avatar[AvatarPart.Eyes]
    val y = if (eyes == 5) 0.038f else if (eyes == 7 || eyes == 3) 0.028f else 0.034f
    // How far the middle rises, how far the outer end is above the inner one, and how thick it is.
    val (arch, slant, thick) = listOf(
        Triple(0.0045f, -0.001f, 0.0030f), Triple(0.0095f, -0.001f, 0.0026f), Triple(0.0006f, 0f, 0.0032f), Triple(0.0045f, 0.001f, 0.0054f),
        Triple(0.0015f, 0.0105f, 0.0036f), Triple(0.0020f, -0.0110f, 0.0030f))[kind]
    val colour = if (style == 0 && hair == Surface.HairWhite) Surface.HairGrey else hair
    line(9, colour, 0.0016f, { u -> thick * (0.25f + 0.75f * sqrt((1 - (1.7f * u.coerceIn(0f, 1f) - 0.7f).pow(4)).coerceAtLeast(0f))) }, 0.0022f) { u ->
      side * (gap - 0.0185f + u * 0.039f) to y + arch * sin(u * PI.toFloat()) + slant * (u - 0.5f)
    }
  }

  private fun nose() {
    val y = -0.029f
    fun lump(x: Float, y: Float, w: Float, h: Float, deep: Float, sunk: Float = 0.35f) =
        mesh.ball(head.face(x, y, deep * (1 - sunk * 2)), V3(w, h, deep), skin, 6, GLOW)
    when (avatar[AvatarPart.Nose]) {
      0 -> lump(0f, y, 0.0115f, 0.0095f, 0.0120f)
      1 -> lump(0f, y - 0.001f, 0.0160f, 0.0140f, 0.0170f)
      2 -> bridge(0.0100f, 0.0125f, 0.0190f, 0.044f)
      3 -> {
        lump(0f, y, 0.0130f, 0.0120f, 0.0150f)
        for (side in SIDES) lump(side * 0.0125f, y - 0.003f, 0.0090f, 0.0080f, 0.0095f)
      }
      4 -> bridge(0.0075f, 0.0085f, 0.0240f, 0.036f)
      5 -> lump(0f, y + 0.002f, 0.0070f, 0.0055f, 0.0075f)
    }
  }

  /** A nose that begins between the eyes and comes out to its tip. */
  private fun bridge(w: Float, round: Float, deep: Float, long: Float) {
    val top = -0.036f + long
    mesh.sheet(12, 10, skin, around = head.face(0f, -0.024f, -0.01f), glow = GLOW) { u, v ->
      val down = v.coerceIn(0f, 1f)
      // The tip is well down, with the underside tucked in below it.
      val out = if (down < 0.78f) ease(0f, 0.78f, down) * 0.85f + 0.15f * down / 0.78f else sqrt((1 - ((down - 0.78f) / 0.22f).pow(2)).coerceAtLeast(0f))
      val wide = (w * 0.55f + (round - w * 0.55f) * ease(0.2f, 0.8f, down)) * if (down > 0.8f) sqrt((1 - ((down - 0.8f) / 0.2f).pow(2)).coerceAtLeast(0f)) else 1f
      val a = u * PI.toFloat()
      head.face(cos(a) * wide, top - long * down, sin(a) * deep * out - 0.0015f)
    }
  }

  private val mouthAt = -0.064f

  private fun mouth() {
    val kind = avatar[AvatarPart.Mouth]
    val lip = if (tone.darkLips) Surface.LipDark else Surface.LipLight
    if (look == AvatarModel.Look.Talk || look == AvatarModel.Look.Loud) {
      val wide = if (look == AvatarModel.Look.Loud) 0.0190f else 0.0165f
      val tall = if (look == AvatarModel.Look.Loud) 0.0165f else 0.0085f
      if (kind == 5) oval(0f, mouthAt, wide + 0.0042f, tall + 0.0042f, lip, 0.0034f, 18)
      oval(0f, mouthAt, wide, tall, Surface.MouthInside, 0.0046f, 18)
      spot(0f, mouthAt, Surface.LipLight, 0.0056f, 12) { cos(it) * wide * 0.62f to min(sin(it) * tall * 0.9f, -tall * 0.35f) }
      return
    }
    val ink = tone.ink
    fun smile(half: Float, deep: Float, thick: Float, lean: Float = 0f) =
        line(14, ink, 0.0046f, round(thick)) { u ->
          val t = 2 * u - 1
          t * half to mouthAt - deep * (1 - t * t) + deep * 0.5f + lean * t
        }
    when (kind) {
      0 -> smile(0.0270f, 0.0125f, 0.0021f)
      1, 6 -> {
        val half = if (kind == 1) 0.0300f else 0.0200f
        val deep = if (kind == 1) 0.0200f else 0.0220f
        // The top is nearly straight, and the bottom hangs from it.
        fun open(a: Float, by: Float): Pair<Float, Float> = cos(a) * (half - by) to (if (sin(a) > 0) sin(a) * 0.0025f - by else sin(a) * (deep - by)) + deep * 0.4f
        spot(0f, mouthAt, Surface.MouthInside, 0.0044f, 20, 3) { open(it, 0f) }
        spot(0f, mouthAt, Surface.PlateWhite, 0.0054f, 18, 2, 0.3f) { a -> open(a, 0.0022f).let { (x, y) -> x to max(y, deep * 0.4f - deep * 0.36f) } }
        if (kind == 6) spot(0f, mouthAt, Surface.LipLight, 0.0054f, 12) { a -> cos(a) * half * 0.6f to min(sin(a) * deep * 0.52f, -deep * 0.24f) }
      }
      2 -> smile(0.0240f, 0.0080f, 0.0021f, 0.0055f)
      3 -> smile(0.0210f, 0.0005f, 0.0021f)
      4 -> smile(0.0125f, 0.0055f, 0.0022f)
      5 -> {
        spot(0f, mouthAt, lip, 0.0040f, 22, 3) { a ->
          val x = cos(a)
          val upper = 0.0078f * (1 - x * x).pow(0.8f) * (1 - 0.32f * kotlin.math.exp(-x * x * 30))
          x * 0.0235f to if (sin(a) > 0) upper else -0.0098f * (1 - x * x).pow(0.7f)
        }
        line(12, Surface.MouthInside, 0.0056f, round(0.0011f)) { u -> (2 * u - 1) * 0.0215f to mouthAt - 0.0018f * sin(u * PI.toFloat()) + 0.0008f }
      }
    }
  }

  // ---- Hair ----

  /** Hair under a hat lies flat. */
  private fun under(p: V3, lift: Float): Float = if (hat.line > 1f) lift else min(lift, 0.003f + max(0f, hat.line - 0.012f - p.y) * 0.34f)

  /**
   * A cap of hair from the crown down to [hem] at each angle round, [thick] there. Beyond [falls] down it hangs straight
   * instead of following the jaw.
   */
  private fun cap(hem: (Float) -> Float, falls: Float = 9f, columns: Int = 30, rows: Int = 9, surface: Surface = hair, thick: (a: Float, b: Float) -> Float) =
      mesh.sheet(columns, rows, surface, around = head.middle - V3(0f, 0.04f, 0f), glow = GLOW * 0.7f) { u, v ->
        val a = (u - 0.5f) * TURN
        val b = v.coerceAtLeast(0f) * hem(a)
        // The last row tucks in under the edge.
        val tuck = ((v - (1 - 1f / rows)) * rows).coerceIn(0f, 1f)
        val on = head.at(a, min(b, falls))
        val lift = under(on, thick(a, b)) * (1 - tuck) - 0.005f * tuck
        val p = head.at(a, min(b, falls), lift)
        if (b > falls) p - V3(0f, (b - falls) * head.ry, 0f) else p
      }

  /** Where hair ends: [front] over the forehead, [side] by the ears and [back] at the neck, as heights above the eyes. */
  private fun hem(front: Float, side: Float, back: Float, temple: Float = 0.95f): (Float) -> Float {
    val f = head.down(front)
    fun deep(y: Float) = if (y > head.middle.y - head.ry * 0.6f) head.down(y) else head.down(head.middle.y - head.ry * 0.6f) + (head.middle.y - head.ry * 0.6f - y) / head.ry
    val s = deep(side)
    val k = deep(back)
    return { a ->
      val x = abs(a)
      if (x < 1.75f) f + (s - f) * ease(temple - 0.22f, temple + 0.22f, x) else s + (k - s) * ease(1.75f, 2.35f, x)
    }
  }

  private fun lock(from: V3, to: V3, bend: V3, thick: Float, tip: Float = 0.15f, parts: Int = 7, tail: Boolean = false) {
    val middle = (from + to) * 0.5f + bend
    mesh.sheet(8, parts, hair, around = middle - bend * 0.3f, glow = GLOW * 0.7f) { u, v ->
      val t = v.coerceIn(0f, 1f)
      fun path(t: Float) = from * ((1 - t) * (1 - t)) + middle * (2 * t * (1 - t)) + to * (t * t)
      val way = (path(t + 0.02f) - path(t - 0.02f)).normalized()
      val side = way.cross(if (abs(way.y) > 0.85f) V3(0f, 0f, 1f) else V3(0f, 1f, 0f)).normalized()
      val up = side.cross(way)
      // A lock is thickest where it grows, and a tied tail in its middle.
      val r =
          if (tail) thick * (0.42f + 0.58f * ease(0f, 0.35f, t)) * (1 - 0.75f * ease(0.45f, 1f, t)) * sqrt((1 - (2 * t - 1).pow(14)).coerceAtLeast(0f))
          else thick * (tip + (1 - tip) * (1 - t).pow(0.6f)) * sqrt((1 - (2 * t - 1).pow(12)).coerceAtLeast(0f))
      path(t) + side * (cos(u * TURN) * r) + up * (sin(u * TURN) * r)
    }
  }

  private val usualHem by lazy { hem(0.070f, -0.004f, -0.078f) }

  /** The part in front of the ear, narrow and short, so that no hair floats on the cheek. */
  private fun hair() {
    when (style) {
      0 -> return
      1 -> cap(hem(0.074f, 0.006f, -0.070f)) { _, b -> 0.0045f * ease(0f, 0.4f, usualHem(0f) + 0.5f - b * 0.5f) }
      2 -> {
        // Combed over from a parting on one side.
        cap(hem(0.068f, -0.002f, -0.078f)) { a, b ->
          0.011f + 0.012f * ease(-0.7f, 0.5f, sin(a - 0.35f)) * (1 - ease(0.8f, 1.7f, b)) - 0.007f * kotlin.math.exp(-((a + 0.55f) * (a + 0.55f)) * 26) * (if (b < 1.2f) 1f else 0f)
        }
        if (hat.line > 1f) for (k in 0..3) lock(
            head.face(-0.046f, 0.082f, 0.012f), head.face(0.018f + 0.016f * k, 0.070f - 0.005f * k, 0.007f), V3(-0.004f, 0.012f + 0.004f * k, 0.014f), 0.0165f)
      }
      3 -> {
        cap(hem(0.076f, 0.000f, -0.074f)) { a, b -> 0.008f + 0.020f * max(0f, cos(a)) * ease(0f, 0.5f, b) * (1 - ease(1.0f, 1.5f, b)) }
        if (hat.line > 1f) for (k in -2..2) lock(
            head.face(k * 0.023f, 0.080f, 0.002f), head.at(k * 0.28f + 0.10f, 0.26f + 0.04f * abs(k), 0.034f - 0.003f * k * k), V3(k * 0.002f, 0.018f, 0.016f), 0.0300f, 0.30f)
      }
      4 -> {
        cap(hem(0.076f, 0.004f, -0.072f)) { _, _ -> 0.0085f }
        if (hat.line > 1f) for (ring in 0..2) {
          val count = intArrayOf(5, 8, 9)[ring]
          val b = floatArrayOf(0.36f, 0.78f, 1.22f)[ring]
          for (k in 0 until count) {
            val a = (k + 0.5f * (ring % 2)) * TURN / count
            if (ring == 2 && cos(a) > 0.35f) continue
            lock(head.at(a, b, 0.002f), head.at(a, max(0.05f, b - 0.10f), 0.050f), V3(0f, 0f, 0f), 0.0270f, 0.04f, 5)
          }
        } else for (k in -2..2) lock(head.face(k * 0.017f, 0.052f, 0.003f), head.face(k * 0.020f, 0.036f, 0.006f), V3(0f, 0f, 0.004f), 0.008f, 0.05f, 4)
        if (hat.line > 1f) for (k in -2..2) lock(head.face(k * 0.018f, 0.082f, 0.003f), head.face(k * 0.026f, 0.106f, 0.034f), V3(0f, 0f, 0.006f), 0.0195f, 0.04f, 5)
      }
      5 -> {
        cap(hem(0.070f, -0.004f, -0.080f), columns = 22, rows = 6) { _, _ -> 0.012f }
        curls(0.0275f, 0.014f, listOf(0f to 1, 0.50f to 6, 0.95f to 10, 1.38f to 12, 1.80f to 12), 0.062f)
      }
      6 -> {
        // One round shape all about the head, open for the face, a little uneven as tight curls are.
        val end = hem(0.068f, -0.050f, -0.092f, 1.0f)
        val centre = V3(0f, 0.040f, head.middle.z - 0.010f)
        cap(end, columns = 36, rows = 12) { a, b ->
          val on = head.at(a, b)
          val out = V3(sin(a) * sin(b), cos(b), cos(a) * sin(b))
          // How far along [out] a ball round the head is.
          val from = on - centre
          val along = from.dot(out)
          val far = -along + sqrt((along * along - from.dot(from) + 0.178f * 0.178f).coerceAtLeast(0f))
          val edge = (b / end(a)).coerceIn(0f, 1f)
          far.coerceIn(0.004f, 0.075f) * sqrt(1 - edge.pow(7) * 0.80f) + 0.0024f * sin(a * 12) * sin(b * 11)
        }
      }
      7 -> {
        // A straight fringe to just over the brows.
        cap(hem(0.040f, -0.026f, -0.088f, 0.86f), falls = 2.0f) { a, b -> 0.0165f + 0.0014f * cos(a * 16) * ease(0.5f, 1.1f, b) }
      }
      8 -> cap(hem(0.064f, -0.092f, -0.104f, 0.80f), falls = 1.72f, rows = 11) { a, b -> 0.018f + 0.012f * ease(1.4f, 2.2f, b) + 0.004f * sin(a - 0.6f) * (1 - ease(0.6f, 1.2f, b)) }
      9 -> long(-0.225f) { _, _ -> 0f }
      10 -> long(-0.200f) { a, b -> 0.0085f * sin(b * 9f + 1.5f * sin(a * 3)) * ease(1.1f, 1.8f, b) }
      11, 12, 13, 14 -> {
        cap(hem(0.071f, 0.000f, -0.072f)) { a, b -> 0.0105f + 0.0010f * cos(a * 14) * ease(0.3f, 0.8f, b) }
        val back = head.at(PI.toFloat(), if (hat.line < 1f) 1.62f else 1.05f, 0.012f)
        when (style) {
          11 -> {
            mesh.ball(back, V3(0.018f, 0.018f, 0.018f), hatColour.takeIf { hat != Hat.None } ?: avatar.colour(AvatarPart.TopColour), 6, GLOW)
            lock(back + V3(0f, 0f, -0.004f), back + V3(0f, -0.205f, -0.030f), V3(0f, 0.055f, -0.075f), 0.040f, 0.2f, 12, tail = true)
          }
          12 -> if (hat.line > 1f) mesh.ball(head.at(PI.toFloat(), 0.42f, 0.030f), V3(0.044f, 0.040f, 0.044f), hair, 9, GLOW * 0.7f) else mesh.ball(back, V3(0.036f, 0.034f, 0.032f), hair, 8, GLOW * 0.7f)
          13 -> for (side in SIDES) {
            val from = head.at(side * 1.95f, 1.25f, 0.016f)
            mesh.ball(from, V3(0.014f, 0.014f, 0.014f), avatar.colour(AvatarPart.TopColour), 6, GLOW)
            lock(from, from + V3(side * 0.045f, -0.150f, -0.010f), V3(side * 0.060f, 0.035f, -0.005f), 0.034f, 0.15f, 10, tail = true)
          }
          14 -> for (side in SIDES) {
            // Plaits over the shoulders.
            val from = head.at(side * 1.95f, 1.58f, 0.013f)
            for (k in 0..6) mesh.ball(from + V3(side * (0.010f + 0.004f * sin(k * 0.6f)), -0.012f - 0.0235f * k, 0.004f * k), V3(0.0200f - 0.0011f * k, 0.0175f, 0.0190f - 0.0011f * k), hair, 6, GLOW * 0.7f)
            val end = from + V3(side * 0.010f, -0.172f, 0.027f)
            mesh.ball(end, V3(0.010f, 0.006f, 0.010f), avatar.colour(AvatarPart.TopColour), 5, GLOW)
            mesh.ball(end - V3(0f, 0.014f, 0f), V3(0.009f, 0.014f, 0.009f), hair, 5, GLOW * 0.7f)
          }
        }
      }
      15 -> {
        cap(hem(0.074f, 0.004f, -0.070f)) { _, _ -> 0.0035f }
        if (hat.line > 1f) mesh.sheet(10, 16, hair, around = head.middle, glow = GLOW * 0.7f) { u, v ->
          // A fin over the middle of the head, front to back.
          val along = -1.02f + v.coerceIn(0f, 1f) * 2.75f
          val tall = 0.056f * sqrt((1 - (2 * v.coerceIn(0f, 1f) - 1).pow(4)).coerceAtLeast(0f)) * (1 + 0.10f * cos(v * 44))
          val base = head.at(if (along < 0) 0f else PI.toFloat(), abs(along), 0f)
          val out = (base - head.middle).normalized()
          val w = u * TURN
          base + out * (tall * (0.5f + 0.5f * cos(w)) - 0.004f) + V3(sin(w) * 0.0230f * (1 - 0.45f * (0.5f + 0.5f * cos(w))) * min(1f, tall * 40), 0f, 0f)
        }
      }
    }
  }

  private fun long(end: Float, wave: (Float, Float) -> Float) =
      cap(hem(0.066f, end, end - 0.012f, 0.84f), falls = 1.62f, columns = 34, rows = 14) { a, b ->
        0.016f + 0.014f * ease(1.3f, 2.4f, b) + wave(a, b) - 0.006f * kotlin.math.exp(-a * a * 60) * (if (b < 1f) 1f else 0f)
      }

  /** Balls of hair in rings down from the crown, but not over the face below [front]. */
  private fun curls(size: Float, lift: Float, rings: List<Pair<Float, Int>>, front: Float) {
    for ((r, ring) in rings.withIndex()) for (k in 0 until ring.second) {
      val a = (k + 0.5f * (r % 2)) * TURN / ring.second
      val on = head.at(a, ring.first)
      if (cos(a) > 0.30f && on.y < front || abs(sin(a)) > 0.8f && on.y < -0.012f) continue
      if (on.y > hat.line - 0.02f) continue
      val wobble = 1 + 0.14f * sin(k * 2.4f + r * 1.7f)
      mesh.ball(head.at(a, ring.first, lift), V3(size * wobble, size * wobble, size * wobble), hair, if (detail < 1) 4 else 5, GLOW * 0.7f)
    }
  }

  private fun beard() {
    val kind = avatar[AvatarPart.Beard]
    fun tache(half: Float, thick: Float, curl: Float) {
        for (side in SIDES) line(9, hair, 0.0030f, { u -> thick * (0.12f + 0.88f * sqrt((1 - u.coerceIn(0f, 1f).pow(2.2f)).coerceAtLeast(0f))) }, 0.0060f) { u ->
          side * (0.0005f + half * u) to -0.0480f - 0.0085f * sin(u * 1.9f) + curl * u * u * u
        }
    }
    /** Round the jaw, from [top] at the ears, and below the mouth in front. */
    fun jaw(thick: Float, below: Float, surface: Surface, front: Float) =
        mesh.sheet(24, 8, surface, around = head.middle, glow = GLOW * 0.7f) { u, v ->
          val a = (u - 0.5f) * 2 * 1.52f
          val high = -0.010f + (front + 0.010f) * ease(0f, 0.75f, 1 - abs(a) / 1.52f)
          val from = head.down(high)
          val b = from + (2.92f - from) * v.coerceIn(0f, 1f)
          val soft = ease(0f, 0.22f, v) * ease(0f, 0.16f, 1 - abs(2 * u - 1))
          val p = head.at(a, b, thick * soft + 0.0014f * ease(0f, 0.05f, v))
          p - V3(0f, below * ease(0.35f, 1f, v) * (0.5f + 0.5f * cos(a)), 0f)
        }
    when (kind) {
      1 -> {
        // Only a shadow of one: the skin's next darker shade.
        jaw(0.0006f, 0f, shade, -0.082f)
        for (side in SIDES) line(6, shade, 0.0018f, { 0.0055f }) { u -> side * 0.027f * u to -0.0490f - 0.010f * u * u }
      }
      2 -> tache(0.0300f, 0.0078f, 0f)
      3 -> tache(0.0390f, 0.0068f, 0.0150f)
      4 -> {
        tache(0.0245f, 0.0050f, -0.004f)
        mesh.ball(head.face(0f, -0.104f, 0.002f) , V3(0.0215f, 0.0230f, 0.0160f), hair, 8, GLOW * 0.7f)
      }
      5 -> {
        jaw(0.0060f, 0.003f, hair, -0.083f)
        tache(0.0290f, 0.0058f, -0.012f)
      }
      6 -> {
        jaw(0.0170f, 0.040f, hair, -0.082f)
        tache(0.0340f, 0.0085f, -0.012f)
      }
    }
  }

  // ---- Glasses ----

  private fun glasses() {
    val kind = avatar[AvatarPart.Glasses]
    if (kind == 0) return
    val colour = avatar.colour(AvatarPart.GlassesColour)
    val out = 0.0125f
    val w = floatArrayOf(0f, 0.0265f, 0.0290f, 0.0275f, 0.0300f, 0.0320f)[kind]
    val h = floatArrayOf(0f, 0.0265f, 0.0215f, 0.0215f, 0.0225f, 0.0230f)[kind]
    val power = floatArrayOf(2f, 2f, 5f, 3f, 2.7f, 7f)[kind]
    val apart = max(gap + 0.0005f, w + 0.0045f)
    /** Flat in front of the face rather than bent round it. */
    fun rim(side: Float, angle: Float, grow: Float = 0f): V3 {
      val c = cos(angle)
      val s = sin(angle)
      val r = (abs(c).pow(power) + abs(s).pow(power)).pow(-1 / power)
      val x = side * apart + (w + grow) * r * c
      val y = -0.001f + (h + grow) * r * s
      return V3(x, y, head.face(0f, 0.006f).z + out - 1.6f * x * x)
    }
    for (side in SIDES) {
      if (kind == 3) mesh.tube(12, 0.0022f, colour, 6, GLOW) { rim(side, it * PI.toFloat()) }
      else mesh.tube(22, if (kind >= 4) 0.0026f else 0.0021f, colour, 6, GLOW) { rim(side, it * TURN) }
      if (kind >= 4) {
        val lens = if (kind == 4) Surface.ClothBlack else if (side < 0) Surface.ClothRed else Surface.ClothSky
        mesh.sheet(18, 2, lens, facing = ahead, glow = if (kind == 4) 0.02f else GLOW) { u, v ->
          val middle = rim(side, 0f, -w) + V3(0f, 0f, 0f)
          middle + (rim(side, u * TURN) - middle) * v
        }
      }
      // Back over the ear.
      val hinge = rim(side, if (side > 0) 0.35f else PI.toFloat() - 0.35f)
      val ear = head.at(side * HALF * 1.12f, head.down(0.014f), 0.007f)
      mesh.tube(6, 0.0021f, colour, 5, GLOW) { t ->
        val s = t.coerceIn(0f, 1f)
        val p = hinge + (ear - hinge) * s
        val least = head.at(side * HALF, head.down(p.y)).x
        V3(if (side > 0) max(p.x, least * ease(0f, 0.7f, s) + 0.0040f) else min(p.x, least * ease(0f, 0.7f, s) - 0.0040f), p.y, p.z)
      }
    }
    mesh.tube(5, 0.0021f, colour, 6, GLOW) { t ->
      val from = rim(-1f, 0.25f)
      val to = rim(1f, PI.toFloat() - 0.25f)
      from + (to - from) * t + V3(0f, 0.0035f * sin(t * PI.toFloat()), 0.002f)
    }
  }

  // ---- Headwear ----

  /** How much room hair takes under a hat. */
  private val puff = if (style == 0) 0.004f else 0.008f

  /** A shell round the top of the head down to [low] above the eyes, [tall] times as high. */
  private fun crown(low: Float, thick: Float, surface: Surface, tall: Float = 1f, rows: Int = 8, drop: Float = 0f, more: (Float, Float) -> Float = { _, _ -> 0f }) =
      mesh.sheet(28, rows, surface, around = head.middle, glow = GLOW) { u, v ->
        val a = u * TURN
        // It comes [drop] further down behind.
        val low = low - drop * (0.5f - 0.5f * cos(a)).pow(1.5f)
        val end = head.down(low)
        val tuck = ((v - (1 - 1f / rows)) * rows).coerceIn(0f, 1f)
        val b = v.coerceAtLeast(0f) * end
        val p = head.at(a, b, (thick + more(a, b)) * (1 - tuck) + 0.001f * tuck)
        V3(p.x, low + (p.y - low) * tall, p.z)
      }

  /** A roll round the head at height [y]. */
  private fun roll(y: Float, thick: Float, tall: Float, surface: Surface, tilt: Float = 0f, lift: Float = puff) =
      mesh.sheet(28, 8, surface, around = V3(0f, y, head.middle.z), glow = GLOW) { u, v ->
        val a = u * TURN
        val b = head.down(y)
        val from = head.at(a, b, lift)
        // Outwards from this ring only: seen from its own middle, so its inside doesn't show.
        val out = V3(sin(a), 0f, cos(a))
        from + out * (cos(v * TURN) * thick) + V3(0f, sin(v * TURN) * tall + tilt * cos(a), 0f)
      }

  private fun brim(y: Float, wide: Float, surface: Surface, droop: Float) =
      mesh.sheet(28, 6, surface, around = V3(0f, y - 0.2f, head.middle.z), glow = GLOW) { u, v ->
        val a = u * TURN
        val t = v.coerceIn(0f, 1f)
        val from = head.at(a, head.down(y), 0.004f)
        val out = V3(sin(a), 0f, cos(a))
        from + out * (wide * t) - V3(0f, droop * t * t - 0.004f * sin(t * PI.toFloat()), 0f)
      }

  private fun hat() {
    val white = if (hatColour == Surface.ClothWhite) Surface.ClothGrey else Surface.ClothWhite
    when (hat) {
      Hat.None -> {}
      Hat.Cap -> {
        crown(hat.line, 0.011f + puff, hatColour, 1.06f)
        // The peak: out over the brow, bent down at its sides.
        for (under in listOf(0f, 0.0035f)) mesh.sheet(14, 6, if (under == 0f) hatColour else white, facing = V3(0f, if (under == 0f) 3f else -3f, 0.1f), glow = GLOW) { u, v ->
          val a = (u - 0.5f) * 1.9f
          val from = head.at(a, head.down(hat.line + 0.003f), 0.009f + puff)
          val long = 0.074f * v.coerceIn(0f, 1f) * sqrt((1 - (a / 0.98f).pow(4)).coerceAtLeast(0f))
          from + V3(sin(a) * long * 0.25f, -long * 0.20f - 0.55f * from.x * from.x * v - under, long)
        }
        mesh.ball(head.at(0f, 0f, 0.012f + puff) + V3(0f, (head.middle.y + head.ry - hat.line) * 0.06f, 0f), V3(0.009f, 0.005f, 0.009f), white, 5, GLOW)
      }
      Hat.Beanie -> {
        crown(hat.line, 0.013f + puff, hatColour, 1.10f, 9) { a, b -> 0.0016f * cos(a * 20) * ease(0.2f, 0.6f, b) }
        roll(hat.line + 0.010f, 0.0085f, 0.0185f, hatColour, lift = puff + 0.008f)
        mesh.ball(head.at(0f, 0f, 0.034f + puff), V3(0.025f, 0.024f, 0.025f), white, 8, GLOW)
      }
      Hat.Sun -> {
        crown(hat.line, 0.011f + puff, hatColour, 1.02f)
        brim(hat.line + 0.002f, 0.098f, hatColour, 0.030f)
        roll(hat.line + 0.012f, 0.0045f, 0.0110f, white, lift = puff + 0.0105f)
      }
      Hat.Top -> {
        val y = hat.line
        val c = V3(0f, y, head.middle.z)
        val r = head.at(HALF, head.down(y), puff + 0.006f).x
        mesh.lathe(c, listOf(r to 0f, r * 0.95f to 0.055f, r * 1.05f to 0.118f, r * 1.03f to 0.122f, 0f to 0.123f), hatColour, 24, GLOW)
        mesh.lathe(c, listOf(r + 0.0025f to 0.004f, r * 0.965f + 0.0025f to 0.026f), white, 24, GLOW)
        mesh.lathe(c, listOf(r - 0.004f to 0.001f, r + 0.036f to 0.005f, r + 0.040f to 0.009f, r + 0.034f to 0.010f, r - 0.004f to 0.004f), hatColour, 26, GLOW)
      }
      Hat.Band -> roll(0.074f, 0.0050f, 0.0135f, hatColour, lift = hairLift(0.074f) + 0.003f)
      Hat.Phones -> {
        val b = head.down(-0.010f)
        val over = max(0.014f, hairLift(0.14f) + 0.004f)
        mesh.tube(18, 0.0075f, hatColour, 7, GLOW) { t ->
          val way = -1f + 2 * t
          head.at(if (way < 0) -HALF else HALF, abs(way) * b * 0.94f, over)
        }
        for (side in SIDES) {
          val at = head.at(side * HALF, b, 0.012f)
          mesh.ball(at, V3(0.017f, 0.034f, 0.031f), hatColour, 8, GLOW)
          mesh.ball(at - V3(side * 0.009f, 0f, 0f), V3(0.013f, 0.030f, 0.027f), Surface.ClothBlack, 7, GLOW)
          mesh.ball(at + V3(side * 0.012f, 0f, 0f), V3(0.0075f, 0.018f, 0.017f), white, 7, GLOW)
        }
      }
      Hat.Scarf -> {
        // Round the face from forehead to chin, close at the sides, and down over the neck.
        val face = { a: Float -> abs(a) }
        mesh.sheet(34, 13, hatColour, around = head.middle - V3(0f, 0.05f, 0f), glow = GLOW) { u, v ->
          // From round the face (v = 0) to the back of the head.
          val round = u * TURN
          val t = v.coerceIn(0f, 1f)
          val x = sin(round)
          val y = cos(round)
          val at = V3(x, y, 0f)
          // An opening a little smaller than the face, then back over the head as a hood.
          val open = 1.02f - 0.05f * face(y)
          val turn = open + (PI.toFloat() - open) * t
          val way = V3(at.x * sin(turn), at.y * sin(turn), cos(turn))
          val lift = 0.014f - 0.012f * (1 - ease(0f, 0.12f, t)) + 0.0025f * sin(round * 9) * ease(0.1f, 0.4f, t) * (1 - ease(0.7f, 1f, t))
          val p = head.middle + V3(way.x * (head.rx + lift), way.y * (head.ry + lift), way.z * (head.rz + lift))
          p
        }
        // What drapes under the chin and over the shoulders.
        mesh.sheet(30, 8, hatColour, around = V3(0f, -0.15f, head.middle.z), glow = GLOW) { u, v ->
          val a = u * TURN
          val t = v.coerceIn(0f, 1f)
          val r = 0.090f + 0.052f * t * t + 0.0040f * sin(a * 8 + t * 3) * t
          V3(sin(a) * r * 1.08f, -0.086f - 0.140f * t - 0.028f * t * max(0f, cos(a)), head.middle.z + cos(a) * r * 0.98f)
        }
      }
      Hat.Turban -> {
        crown(hat.line, 0.026f, hatColour, 1.08f, 10, 0.085f) { _, b -> 0.010f * ease(0.5f, 1.2f, b) }
        // Folds that cross over the forehead.
        for (k in 0..3) for (side in SIDES) mesh.sheet(26, 6, hatColour, around = head.middle, glow = GLOW) { u, v ->
          val a = (u - 0.5f) * TURN
          val y = hat.line + 0.010f + 0.019f * k + side * 0.020f * sin(a * 0.5f) * (1 - 0.15f * k) - (0.070f - 0.014f * k) * (0.5f - 0.5f * cos(a)).pow(1.5f)
          val from = head.at(a, head.down(min(y, head.middle.y + head.ry * 0.93f)), 0.029f - 0.0015f * k - 0.016f * (0.5f - 0.5f * cos(a)).pow(2f))
          val w = v * TURN
          from + V3(sin(a), 0f, cos(a)) * (cos(w) * 0.0080f) + V3(0f, sin(w) * 0.0130f, 0f)
        }
        mesh.ball(head.face(0f, hat.line + 0.030f, 0.036f), V3(0.0095f, 0.0120f, 0.0060f), Surface.Gold, 7, GLOW)
      }
      Hat.Crown -> {
        val y = head.middle.y + head.ry * 0.60f + if (style == 6) 0.052f else 0f
        val r = if (style == 6) 0.112f else head.at(HALF, head.down(y), 0f).x + min(hairLift(y), 0.020f) + 0.002f
        val c = V3(0f, y, head.middle.z)
        mesh.sheet(60, 3, Surface.Gold, around = c + V3(0f, 0.02f, 0f), glow = GLOW) { u, v ->
          val t = v.coerceIn(0f, 1f)
          val points = abs(((u * 6) % 1f + 1f) % 1f - 0.5f) * 2
          c + V3(sin(u * TURN) * (r + 0.006f * t), (0.026f + 0.030f * points) * t, cos(u * TURN) * (r + 0.006f * t))
        }
        mesh.lathe(c, listOf(r + 0.001f to -0.004f, r + 0.0055f to 0f, r + 0.0055f to 0.006f, r + 0.001f to 0.010f), Surface.Gold, 26, GLOW)
        for (k in 0 until 6) {
          val a = k * TURN / 6
          mesh.ball(c + V3(sin(a) * (r + 0.004f), 0.019f, cos(a) * (r + 0.004f)), V3(0.0062f, 0.0062f, 0.0062f), hatColour, 5, 0.4f)
        }
      }
      Hat.Party -> {
        val y = head.middle.y + head.ry * 0.80f + if (style == 6) 0.062f else min(hairLift(0.13f), 0.02f)
        val c = V3(0f, y, head.middle.z)
        val stripes = 5
        for (k in 0 until stripes) {
          fun r(t: Float) = 0.060f * (1 - t) + 0.002f
          mesh.lathe(c, listOf(r(k / 5f) to 0.115f * k / stripes, r((k + 1) / 5f) to 0.115f * (k + 1) / stripes), if (k % 2 == 0) hatColour else white, 20, GLOW)
        }
        mesh.ball(c + V3(0f, 0.118f, 0f), V3(0.014f, 0.014f, 0.014f), white, 6, GLOW)
      }
    }
  }

  /** How far this hair stands off the head up there, for what goes over it. */
  private fun hairLift(y: Float) = when (style) {
    0 -> 0.001f
    1, 15 -> 0.005f
    2, 5 -> if (style == 5) 0.026f else 0.019f
    6 -> 0.056f
    7, 8, 9, 10 -> 0.018f
    else -> 0.012f
  } * if (y > 0.1f) 1.05f else 1f

  companion object {
    val SIDES = floatArrayOf(-1f, 1f)
  }
}

private object AvatarBody {
  private val SIDES = floatArrayOf(-1f, 1f)

  private fun wide(avatar: Avatar) = 0.86f + 0.085f * avatar[AvatarPart.Build]
  private fun deep(avatar: Avatar) = 0.88f + 0.075f * avatar[AvatarPart.Build]
  private fun long(avatar: Avatar) = 0.94f + 0.03f * avatar[AvatarPart.Height]

  /** Half as wide at each height from the hem up to the neck. */
  private val PROFILE = listOf(-0.415f to 0.118f, -0.34f to 0.130f, -0.24f to 0.135f, -0.14f to 0.137f, -0.065f to 0.128f, -0.022f to 0.104f, 0.004f to 0.070f, 0.016f to 0.044f)
  private val SKIRT = listOf(-0.50f to 0.205f, -0.42f to 0.176f, -0.31f to 0.134f, -0.22f to 0.119f, -0.14f to 0.128f, -0.065f to 0.123f, -0.022f to 0.100f, 0.004f to 0.068f, 0.016f to 0.044f)

  private fun radius(profile: List<Pair<Float, Float>>, y: Float): Float {
    val i = profile.indexOfLast { it.first <= y }.coerceIn(0, profile.size - 2)
    fun r(k: Int) = profile[k.coerceIn(profile.indices)].second
    val t = ((y - profile[i].first) / (profile[i + 1].first - profile[i].first)).coerceIn(0f, 1f)
    val (a, b, c, d) = listOf(r(i - 1), r(i), r(i + 1), r(i + 2))
    return b + 0.5f * ((c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t)
  }

  fun top(avatar: Avatar, detail: Float): Mesh3 {
    val mesh = MeshBuilder(detail)
    mesh.openness = { 1f }
    val kind = avatar[AvatarPart.Top]
    val colour = avatar.colour(AvatarPart.TopColour)
    val legs = avatar.colour(AvatarPart.LegColour)
    val skin = avatar.colour(AvatarPart.Skin)
    val white = if (colour == Surface.ClothWhite) Surface.ClothGrey else Surface.ClothWhite
    val profile = if (kind == 5) SKIRT else PROFILE
    val wide = wide(avatar)
    val deep = deep(avatar)
    val long = long(avatar)
    fun on(a: Float, y: Float, lift: Float = 0f): V3 {
      val r = radius(profile, y)
      return V3(sin(a) * (r * wide + lift), y * if (y < 0) long else 1f, cos(a) * (r * 0.80f * deep + lift))
    }
    fun band(from: Float, to: Float, surface: Surface, rows: Int, lift: Float = 0f, a0: Float = 0f, a1: Float = TURN, columns: Int = 26) =
        mesh.sheet(columns, rows, surface, around = V3(0f, (from + to) / 2, 0f), glow = GLOW) { u, v -> on(a0 + (a1 - a0) * u, from + (to - from) * v, lift) }
    /** A spot on the chest: [x] as an angle. */
    fun button(a: Float, y: Float, r: Float, surface: Surface) = mesh.ball(on(a, y, 0.001f), V3(r, r, r * 0.6f), surface, 5, GLOW)

    val low = profile.first().first
    val top = profile.last().first
    // The neck, up into the head.
    mesh.lathe(V3(0f, 0f, 0f), listOf(0.040f to -0.02f, 0.037f to 0.02f, 0.039f to 0.085f), skin, 14, GLOW)
    when (kind) {
      3 -> {
        // Stripes, each a band of its own so that their edges are sharp.
        val bands = 9
        for (k in 0 until bands) band(low + (top - low) * k / bands, low + (top - low) * (k + 1) / bands, if (k % 2 == 0) colour else white, 2)
      }
      else -> band(low, top, colour, 13)
    }
    // Closed below, for whoever is seen from there.
    mesh.sheet(20, 1, if (kind == 5) colour else legs, facing = V3(0f, -3f, 0f), glow = GLOW) { u, v -> on(u * TURN, low).let { V3(it.x * v, it.y, it.z * v) } }
    fun collar(surface: Surface, thick: Float, r: Float = 0.043f) =
        mesh.sheet(20, 7, surface, around = V3(0f, 0.012f, 0f), glow = GLOW) { u, v ->
          val a = u * TURN
          V3(sin(a) * (r + thick * cos(v * TURN)), 0.013f + thick * 0.9f * sin(v * TURN) - 0.006f * cos(a), cos(a) * (r + thick * cos(v * TURN)))
        }
    when (kind) {
      0, 3 -> collar(if (kind == 0) colour else white, 0.0060f)
      1 -> {
        // A hood lying on the shoulders, its strings and a pocket.
        mesh.sheet(22, 9, colour, around = V3(0f, 0.012f, -0.018f), glow = GLOW) { u, v ->
          val a = u * TURN
          val thick = 0.017f + 0.016f * (0.5f - 0.5f * cos(a))
          V3(sin(a) * (0.056f + thick * cos(v * TURN)), 0.010f + thick * 0.85f * sin(v * TURN) + 0.012f * (0.5f - 0.5f * cos(a)), -0.012f + cos(a) * (0.054f + thick * cos(v * TURN)))
        }
        for (side in SIDES) {
          mesh.tube(6, 0.0028f, white, 6, GLOW) { t -> on(side * 0.24f, -0.018f - 0.085f * t, 0.004f) }
          mesh.ball(on(side * 0.24f, -0.108f, 0.004f), V3(0.0045f, 0.0065f, 0.0045f), white, 5, GLOW)
        }
        mesh.sheet(12, 4, colour, facing = V3(0f, -0.2f, 3f), glow = GLOW) { u, v ->
          val t = v.coerceIn(0f, 1f)
          val a = (u - 0.5f) * 1.5f * (1 - 0.32f * t)
          on(a, -0.335f + 0.105f * t, 0.0095f * min(1f, 6 * min(min(t + 0.02f, 1.02f - t), 0.5f - abs(u - 0.5f) + 0.02f)))
        }
      }
      2 -> {
        for (side in SIDES) mesh.sheet(8, 3, white, facing = V3(side * 0.2f, 0.1f, 3f), glow = GLOW) { u, v ->
          // The two points of a collar.
          val t = v.coerceIn(0f, 1f)
          val a = side * (0.03f + 1.35f * u.coerceIn(0f, 1f))
          on(a, 0.014f - (0.020f + 0.036f * (1 - u).coerceIn(0f, 1f).pow(1.4f)) * t, 0.0045f + 0.004f * sin(t * PI.toFloat()))
        }
        collar(white, 0.0055f, 0.041f)
        mesh.sheet(2, 10, colour, facing = V3(0f, 0f, 3f), glow = GLOW) { u, v -> on((u - 0.5f) * 0.20f, -0.405f + 0.375f * v, 0.0022f) }
        for (k in 0..4) button(0f, -0.075f - 0.072f * k, 0.0060f, white)
      }
      4 -> {
        // Open in front, over something white.
        mesh.sheet(8, 10, white, facing = V3(0f, 0f, 3f), glow = GLOW) { u, v -> on((u - 0.5f) * 2 * (0.16f + 0.42f * v.coerceIn(0f, 1f)), -0.395f + 0.411f * v, 0.0058f) }
        for (side in SIDES) mesh.sheet(3, 10, colour, facing = V3(-side * 0.3f, 0f, 3f), glow = GLOW) { u, v ->
          val t = v.coerceIn(0f, 1f)
          on(side * (0.16f + 0.42f * t + (0.03f + 0.34f * ease(0.45f, 0.85f, t)) * u), -0.400f + 0.412f * t, 0.0095f)
        }
        collar(white, 0.0045f, 0.041f)
        // Its own collar stands up behind.
        mesh.sheet(18, 6, colour, around = V3(0f, 0.012f, 0f), glow = GLOW) { u, v ->
          val a = 0.62f + (TURN - 1.24f) * u
          val thick = 0.0095f * sqrt((1 - (2 * u.coerceIn(0f, 1f) - 1).pow(8)).coerceAtLeast(0f))
          V3(sin(a) * (0.050f + thick * cos(v * TURN)), 0.014f + thick * 1.5f * sin(v * TURN), cos(a) * (0.050f + thick * cos(v * TURN)))
        }
      }
      5 -> {
        collar(white, 0.0045f, 0.044f)
        band(-0.238f, -0.205f, white, 2, 0.0028f)
      }
      6 -> {
        // A bib and straps in the trousers' colour.
        band(low, -0.235f, legs, 5, 0.0050f)
        mesh.sheet(12, 6, legs, facing = V3(0f, 0f, 3f), glow = GLOW) { u, v -> on((u - 0.5f) * 1.42f, -0.24f + 0.150f * v, 0.0052f) }
        for (side in SIDES) {
          mesh.sheet(2, 12, legs, facing = V3(0f, 4f, 0f), glow = GLOW) { u, v ->
            // Straight up over the shoulder and down the back.
            val x = 0.060f + (u - 0.5f) * 0.020f
            val peak = (0..40).map { -0.10f + it * 0.0029f }.last { radius(profile, it) * wide > x + 0.001f }
            val t = 2 * v.coerceIn(0f, 1f) - 1
            val y = if (t < 0) -0.105f + (peak + 0.105f) * (1 - t * t) else peak - (peak + 0.240f) * t * t
            val over = asin((x / (radius(profile, y) * wide)).coerceIn(-1f, 1f))
            on(side * if (t < 0) over else PI.toFloat() - over, y, 0.0060f)
          }
          button(side * 0.47f, -0.105f, 0.0085f, Surface.Gold)
        }
        mesh.sheet(8, 4, legs, facing = V3(0f, 0f, 3f), glow = GLOW) { u, v -> on((u - 0.5f) * 0.62f, -0.215f + 0.062f * v, 0.0085f) }
        collar(colour, 0.0060f)
      }
    }
    return mesh.build(emptyList(), LIGHT)
  }

  fun legs(avatar: Avatar, seated: Boolean): Mesh3 {
    val mesh = MeshBuilder()
    mesh.openness = { 1f }
    val dress = avatar[AvatarPart.Top] == 5
    val colour = avatar.colour(AvatarPart.LegColour)
    val shoe = if (colour == Surface.ClothWhite) Surface.ClothGrey else Surface.ClothWhite
    val wide = wide(avatar)
    val thick = 0.92f + 0.04f * avatar[AvatarPart.Build]
    val end = -AvatarModel.LEGS
    if (!seated) mesh.ball(V3(0f, -0.02f, 0f), V3(0.118f * wide, 0.075f, 0.092f * deep(avatar)), if (dress) avatar.colour(AvatarPart.TopColour) else colour, 9, GLOW)
    for (side in SIDES) {
      val hip = V3(side * 0.062f * wide, -0.03f, 0f)
      val (knee, foot) =
          if (seated) V3(side * 0.078f * wide, -0.055f, 0.285f) to V3(side * 0.080f * wide, -0.43f, 0.315f)
          else V3(side * 0.070f * wide, -0.50f, 0.006f) to V3(side * 0.076f * wide, end + 0.075f, 0f)
      mesh.sheet(10, 9, colour, glow = GLOW) { u, v ->
        // Round the knee in a soft bend.
        val t = v
        fun path(t: Float): V3 {
          val bend = 0.10f
          val s = t.coerceIn(0f, 1f) * 2
          return when {
            s < 1 - bend -> hip + (knee - hip) * s
            s > 1 + bend -> knee + (foot - knee) * (s - 1)
            else -> {
              val k = (s - (1 - bend)) / (2 * bend)
              (hip + (knee - hip) * (1 - bend)) * ((1 - k) * (1 - k)) + knee * (2 * k * (1 - k)) + (knee + (foot - knee) * bend) * (k * k)
            }
          }
        }
        val way = (path(t + 0.012f) - path(t - 0.012f)).normalized()
        val across = V3(1f, 0f, 0f)
        val up = across.cross(way).normalized()
        val r = (0.063f - 0.021f * t.coerceIn(0f, 1f)) * thick
        // (Turning this way round, the outside is where the sheet's own normals point.)
        path(t) + across * (cos(u * TURN) * r) + up * (sin(u * TURN) * r)
      }
      val at = foot + V3(side * 0.004f, -0.035f, 0.035f)
      mesh.ball(at, V3(0.044f, 0.036f, 0.088f), shoe, 6, GLOW)
      mesh.ball(at + V3(0f, -0.026f, 0f), V3(0.0425f, 0.014f, 0.086f), Surface.ClothGrey, 5, GLOW)
    }
    return mesh.build(emptyList(), LIGHT)
  }
}

/** A floating hand whose fingers move: one mesh, whose corners are put where [pose] has them. */
class AvatarHand(val right: Boolean) {
  private var fingers = FloatArray(0)
  private var skin: Surface? = null

  /** Goes up each time the corners have moved (see [Figure.version]). */
  var version = 0
    private set

  /** Always the same one: only its corners change. */
  val mesh: Mesh3

  init {
    val corners = PALM_COLUMNS1 * PALM_ROWS1 + 5 * RINGS * ROUND1
    val indices = ArrayList<Int>()
    fun cells(first: Int, columns: Int, rows: Int) {
      for (row in 0 until rows) for (c in 0 until columns) {
        val a = first + row * (columns + 1) + c
        val d = a + columns + 1
        indices += listOf(a, a + 1, d + 1, a, d + 1, d)
      }
    }
    cells(0, PALM_COLUMNS1 - 1, PALM_ROWS1 - 1)
    for (f in 0 until 5) cells(PALM_COLUMNS1 * PALM_ROWS1 + f * RINGS * ROUND1, ROUND1 - 1, RINGS - 1)
    mesh = Mesh3(FloatArray(corners * 3), FloatArray(corners * 3), FloatArray(corners * 2), IntArray(corners), indices.toIntArray())
  }

  /** Bends the fingers as [wanted] has them, if that is enough to see, in [colour]. */
  fun pose(wanted: FloatArray, colour: Surface) {
    if (skin == colour && fingers.size == wanted.size && fingers.indices.all { abs(fingers[it] - wanted[it]) < 1.2f }) return
    if (skin != colour) for (i in mesh.uvs.indices step 2) {
      mesh.uvs[i] = colour.ordinal.toFloat()
      mesh.uvs[i + 1] = GLOW
    }
    skin = colour
    fingers = wanted.copyOf()
    version++
    var next = 0
    val mirror = if (right) 1f else -1f
    // Made as a right hand, palm down, with the thumb towards -X.
    fun put(p: V3, n: V3) {
      mesh.positions[next * 3] = p.x * mirror
      mesh.positions[next * 3 + 1] = p.y
      mesh.positions[next * 3 + 2] = p.z
      mesh.normals[next * 3] = n.x * mirror
      mesh.normals[next * 3 + 1] = n.y
      mesh.normals[next * 3 + 2] = n.z
      val sky = 0.7f + 0.3f * n.y + 0.12f * abs(n.x) - 0.1f * n.z
      fun part(light: Float) = (sqrt(light * sky / 3).coerceIn(0f, 1f) * 255 + 0.5f).toInt()
      mesh.colors[next] = (255 shl 24) or (part(LIGHT.x) shl 16) or (part(LIGHT.y) shl 8) or part(LIGHT.z)
      next++
    }
    for (row in 0 until PALM_ROWS1) for (c in 0 until PALM_COLUMNS1) {
      // A rounded pad, wider at the knuckles than at the wrist.
      val b = row * PI.toFloat() / (PALM_ROWS1 - 1)
      val a = c * TURN / (PALM_COLUMNS1 - 1)
      val along = -cos(b)
      val ring = max(0f, sin(b)).pow(0.55f)
      val wide = 0.0385f + 0.0065f * along
      val round = V3(ring * soft(cos(a)) * wide, ring * soft(sin(a)) * 0.0185f, along * 0.0440f)
      put(round, V3(round.x / (wide * wide), round.y / (0.0185f * 0.0185f), round.z / (0.044f * 0.044f)).normalized())
    }
    for (f in 0 until 5) finger(f, ::put)
  }

  private fun soft(x: Float) = if (x < 0) -(-x).pow(0.8f) else x.pow(0.8f)

  private fun finger(f: Int, put: (V3, V3) -> Unit) {
    val lean = fingers[f * 3] / DEGREES
    val bend = fingers[f * 3 + 1] / DEGREES
    val curl = fingers[f * 3 + 2] / DEGREES
    val thumb = f == 0
    val base = if (thumb) V3(-0.0250f, -0.0060f, -0.0160f) else V3(-0.0300f + 0.0196f * (f - 1), 0.0015f, 0.0350f - 0.0016f * (f - 2) * (f - 2))
    val lengths = if (thumb) floatArrayOf(0.0290f, 0.0240f, 0.0200f) else floatArrayOf(0.0310f, 0.0220f, 0.0170f).map { it * floatArrayOf(0f, 0.95f, 1.05f, 0.98f, 0.80f)[f] }.toFloatArray()
    val thick = if (thumb) 0.0128f else floatArrayOf(0f, 0.0112f, 0.0114f, 0.0110f, 0.0098f)[f]
    val first = V3(-sin(lean), -cos(lean) * sin(bend), cos(lean) * cos(bend))
    // The way it curls: a finger down and back, a thumb across the palm too.
    val down = if (thumb) V3(0.75f, -0.60f, 0.1f) else V3(0f, -cos(bend), -sin(bend))
    val fold = (down - first * down.dot(first)).normalized()
    fun way(angle: Float) = first * cos(angle) + fold * sin(angle)
    val ways = if (thumb) listOf(first, way(curl * 0.35f), way(curl)) else listOf(first, way(curl), way(curl * 1.6f))
    val joints = ArrayList<V3>().also { it += base }
    for (k in 0..2) joints += joints.last() + ways[k] * lengths[k]
    val side = fold.cross(first).normalized()
    fun ring(at: V3, along: V3, r: Float, slope: Float) {
      val out = side.cross(along).normalized()
      for (c in 0 until ROUND1) {
        val a = c * TURN / (ROUND1 - 1)
        val n = side * cos(a) + out * sin(a)
        put(at + n * r, (n * (1 - abs(slope)) + along * slope).normalized())
      }
    }
    ring(joints[0], ways[0], thick, 0f)
    for (k in 0..1) {
      val between = (ways[k] + ways[k + 1]).normalized()
      ring(joints[k + 1] - ways[k] * (thick * 0.55f), ways[k], thick * (1 - 0.03f * k), 0f)
      ring(joints[k + 1], between, thick * (1.02f - 0.03f * k), 0f)
      ring(joints[k + 1] + ways[k + 1] * (thick * 0.55f), ways[k + 1], thick * (0.99f - 0.03f * k), 0f)
    }
    // The tip, rounded off.
    val tip = joints[3] - ways[2] * thick * 0.55f
    for ((far, r) in listOf(0f to 1f, 0.5f to 0.866f, 0.86f to 0.51f, 1f to 0.02f)) ring(tip + ways[2] * (thick * far), ways[2], thick * 0.95f * r, far * 0.999f)
  }

  companion object {
    private const val PALM_COLUMNS1 = 13
    private const val PALM_ROWS1 = 8
    private const val ROUND1 = 8
    private const val RINGS = 11
    private const val DEGREES = 180 / PI.toFloat()
  }
}
