package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * What the rep counter can end with: a gold cup rises in front of the viewer with a bottle of champagne beside it. The
 * bottle shakes, its cork flies, it foams over, and paper scraps come down. Only to look at: nothing here can be picked up.
 */
class ChampagneFinale(private val random: Random = Random(7)) : Finale {
  private class Bit(var at: V3, var velocity: V3, val yaw: Float, val spin: Float) {
    var age = 0f
    var pitch = 0f
    var resting = false
  }

  private val foam = ArrayList<Bit>()
  private val scraps = ArrayList<Bit>()
  private var cork: Bit? = null
  private var cup = V3(0f, 0f, 0f)
  private var stand = V3(0f, 0f, 0f)
  private var floor = 0f
  /** The way both face: to the viewer. */
  private var facing = 0f
  private var age = 0f
  private var foamed = 0

  override var running = false
    private set

  override fun start(eye: V3, look: V3, beside: Shown?, collider: Collider?) {
    clear()
    val flat = sqrt(look.x * look.x + look.z * look.z)
    val ahead = if (flat < 0.05f) V3(0f, 0f, 1f) else V3(look.x / flat, 0f, look.z / flat)
    val right = V3(ahead.z, 0f, -ahead.x)
    // Above the seats in front, and clear of the count, which is lower and nearer.
    val middle = eye + ahead * AHEAD + V3(0f, -0.2f, 0f)
    cup = middle + right * -0.16f
    stand = middle + right * 0.17f
    facing = atan2(-ahead.x, -ahead.z) * 180 / PI.toFloat()
    floor = collider?.hit(middle, middle + V3(0f, -DEEPEST, 0f))?.point?.y ?: (eye.y - SEATED)
    running = true
  }

  override fun clear() {
    foam.clear()
    scraps.clear()
    cork = null
    age = 0f
    foamed = 0
    running = false
  }

  override fun step(seconds: Float, collider: Collider?) {
    if (!running) return
    val dt = seconds.coerceIn(0f, 0.05f)
    age += dt
    if (age > LASTS) return clear()
    if (age >= POPS && cork == null) pop()
    val due = ((age - POPS).coerceIn(0f, FOAMS) * FOAM_RATE).toInt()
    while (foamed < due) {
      foamed++
      spray()
    }
    cork?.let { fall(it, dt, collider, 0f, bounces = true) }
    foam.removeAll { bit ->
      fall(bit, dt, collider, 0.6f, bounces = false)
      bit.resting || bit.age > FOAM_LASTS
    }
    for (scrap in scraps) {
      fall(scrap, dt, collider, 3.2f, bounces = false)
      // It flutters down from side to side.
      if (!scrap.resting) scrap.at += V3(sin(scrap.age * 5 + scrap.yaw), 0f, cos(scrap.age * 4 + scrap.yaw)) * (0.12f * dt)
    }
  }

  private fun bottle(): Figure {
    // It shakes harder and harder until the cork goes.
    val shake = if (age in RISES..POPS) (age - RISES) / (POPS - RISES) else 0f
    val at = stand + V3(0f, risen() + 0.012f * shake * sin(age * 70), 0f)
    return Figure("champagne-bottle", bottle, at, facing, 0f, LEAN + 5 * shake * sin(age * 55), size())
  }

  private fun pop() {
    val bottle = bottle()
    val up = bottle.turn(V3(0f, 1f, 0f))
    val mouth = bottle.place(V3(0f, MOUTH, 0f))
    cork = Bit(mouth, up * 4.2f, random.nextFloat() * 360, 900f)
    repeat(SCRAPS) {
      val angle = random.nextFloat() * 2 * PI.toFloat()
      val out = 0.3f + random.nextFloat() * 1.5f
      val from = cup + V3(0f, 0.3f, 0f)
      scraps += Bit(from, V3(cos(angle) * out, 2.4f + random.nextFloat() * 2.2f, sin(angle) * out), random.nextFloat() * 360, 200 + random.nextFloat() * 400)
    }
  }

  private fun spray() {
    val bottle = bottle()
    val left = 1 - (age - POPS) / FOAMS
    fun stray() = V3(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, random.nextFloat() - 0.5f) * 0.9f
    // A strong jet at first, that ends as foam running over.
    val velocity = bottle.turn(V3(0f, 1f, 0f)) * (0.7f + 2.1f * left) + stray()
    foam += Bit(bottle.place(V3(0f, MOUTH, 0f)), velocity, random.nextFloat() * 360, 0f)
  }

  /** [drag]: how much the air holds it back. One that [bounces] does so until it is slow, any other stays where it lands. */
  private fun fall(bit: Bit, dt: Float, collider: Collider?, drag: Float, bounces: Boolean) {
    bit.age += dt
    if (bit.resting) return
    val v = (bit.velocity + V3(0f, -GRAVITY * dt, 0f)) * (1 - min(drag * dt, 1f))
    val to = bit.at + v * dt
    bit.pitch += bit.spin * dt
    val hit = collider?.hit(bit.at, to)
    val landed = hit?.let { it.point + it.normal * LIES } ?: V3(to.x, floor + LIES, to.z).takeIf { collider == null && to.y < floor + LIES }
    if (landed == null) {
      bit.at = to
      bit.velocity = v
      // (Through a gap somewhere.)
      if (to.y < floor - DEEPEST) bit.resting = true
      return
    }
    bit.at = landed
    val normal = hit?.normal ?: V3(0f, 1f, 0f)
    if (bounces && v.length() > 0.8f) bit.velocity = (v - normal * (v.dot(normal) * 1.5f)) * 0.6f else bit.resting = true
  }

  /** How far below its place what rises is still. */
  private fun risen() = -0.45f * (1 - ease(0f, RISES, age))

  /** All of it grows as it comes and shrinks away in the end. */
  private fun size() = (ease(0f, RISES, age) * leaving()).coerceAtLeast(0.02f)

  private fun leaving() = ((LASTS - age) / LEAVES).coerceIn(0.02f, 1f)

  override fun figures(): List<Figure> {
    if (!running) return emptyList()
    val out = ArrayList<Figure>(foam.size + scraps.size + 3)
    out += Figure("champagne-cup", trophy, cup + V3(0f, risen(), 0f), facing + age * 40, 0f, 0f, size())
    out += bottle()
    val flying = cork
    out +=
        if (flying != null) Figure("champagne-cork", corkModel, flying.at, flying.yaw, flying.pitch, 0f, leaving())
        else bottle().let { Figure("champagne-cork", corkModel, it.place(V3(0f, MOUTH, 0f)), it.yaw, it.pitch, it.roll, it.scale) }
    for (bit in foam) {
      val swells = (0.5f + bit.age * 2.5f).coerceAtMost(1.5f) * (1 - bit.age / FOAM_LASTS)
      out += Figure("champagne-foam", foamModel, bit.at, bit.yaw, 0f, 0f, (swells * leaving()).coerceAtLeast(0.02f))
    }
    for (bit in scraps) out += Figure(Snack.Confetti.name, SnackModels.of(Snack.Confetti), bit.at, bit.yaw, if (bit.resting) 0f else bit.pitch, 0f, leaving())
    return out
  }

  companion object {
    /** When the bottle has risen, when its cork goes and how long it foams, how long all of it lasts and takes to go, in seconds. */
    const val RISES = 0.8f
    const val POPS = 2f
    const val FOAMS = 3f
    const val LASTS = 9.5f
    const val LEAVES = 0.8f
    /** How many handfuls of paper there are. (Each thing is drawn by itself on a Quest.) */
    const val SCRAPS = 36
    /** Drops each second, and how long one lasts. */
    private const val FOAM_RATE = 44f
    private const val FOAM_LASTS = 1f
    private const val AHEAD = 1.25f
    /** The bottle leans away from the cup, in degrees. */
    private const val LEAN = 16f
    private const val GRAVITY = 9.8f
    private const val SEATED = 1.15f
    private const val DEEPEST = 4f
    private const val LIES = 0.012f
    /** How high the bottle's mouth is. */
    private const val MOUTH = 0.3f

    private val ambient = V3(0.5f, 0.47f, 0.44f)

    private fun model(make: MeshBuilder.() -> Unit) = lazy {
      MeshBuilder().apply { openness = { 1f } }.apply(make).build(emptyList(), ambient)
    }

    /** On y = 0: green glass, a cream label and gold foil round the neck. */
    private val bottle by model {
      lathe(V3(0f, 0f, 0f), listOf(0f to 0f, 0.04f to 0f, 0.043f to 0.008f, 0.043f to 0.15f, 0.036f to 0.18f, 0.022f to 0.21f), Surface.Leaf, 20)
      lathe(V3(0f, 0f, 0f), listOf(0.0436f to 0.045f, 0.0436f to 0.12f), Surface.PaintCream, 20, glow = 0.05f)
      lathe(V3(0f, 0f, 0f), listOf(0.0441f to 0.076f, 0.0441f to 0.088f), Surface.Gold, 20, glow = 0.2f)
      lathe(V3(0f, 0f, 0f), listOf(0.0225f to 0.209f, 0.0155f to 0.24f, 0.0145f to 0.285f, 0.017f to 0.287f, 0.017f to 0.297f, 0.011f to MOUTH), Surface.Gold, 16, glow = 0.2f)
    }

    private val corkModel by model {
      lathe(V3(0f, -0.012f, 0f), listOf(0f to 0f, 0.0095f to 0f, 0.0105f to 0.018f), Surface.OakAcross, 10, glow = 0.1f)
      ball(V3(0f, 0.012f, 0f), V3(0.0155f, 0.011f, 0.0155f), Surface.OakAcross, 6, glow = 0.1f)
    }

    private val foamModel by model { ball(V3(0f, 0f, 0f), V3(0.011f, 0.01f, 0.011f), Surface.PlateWhite, 4, glow = 0.15f) }

    /** On y = 0: a dark foot with a plate, a stem, and a cup with two handles. */
    private val trophy by model {
      lathe(V3(0f, 0f, 0f), listOf(0f to 0f, 0.06f to 0f, 0.06f to 0.045f, 0.05f to 0.052f, 0f to 0.052f), Surface.GlossBlack, 20)
      wall(V3(-0.026f, 0.012f, 0.061f), V3(0.052f, 0f, 0f), V3(0f, 0.022f, 0f), Surface.Gold, V3(0f, 0f, 9f), step = 1f)
      vase(V3(0f, 0.052f, 0f),
          listOf(0.042f to 0f, 0.016f to 0.018f, 0.012f to 0.05f, 0.034f to 0.075f, 0.066f to 0.12f, 0.075f to 0.17f, 0.082f to 0.2f),
          Surface.Gold, 20, glow = 0.22f)
      // Its inside, seen from above.
      lathe(V3(0f, 0.052f, 0f), listOf(0f to 0.15f, 0.07f to 0.165f, 0.08f to 0.2f), Surface.Gold, 20, glow = 0.08f)
      for (side in floatArrayOf(-1f, 1f)) {
        tube(12, 0.0065f, Surface.Gold, 6, glow = 0.22f) { t ->
          val a = (0.5f - t) * PI.toFloat()
          V3(side * (0.066f + cos(a) * 0.052f), 0.19f + sin(a) * 0.045f, 0f)
        }
      }
    }
  }
}
