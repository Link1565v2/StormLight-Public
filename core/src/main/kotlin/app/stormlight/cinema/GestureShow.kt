package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** What comes of [GestureMove]s, to look at only. */
class GestureShow(private val random: Random = Random(17)) {
  private abstract class Effect(val kind: Gesture) {
    var age = 0f
    var over = false

    abstract fun step(dt: Float, around: Around)

    abstract fun draw(out: MutableList<Figure>)
  }

  /** What things fly into: the place, the film, and people's heads. */
  class Around(val collider: Collider?, val screen: ScreenPlacement?, val heads: List<V3> = emptyList())

  private class Bit(val model: Model, var at: V3, var velocity: V3, val lasts: Float, val size: Float, val falls: Float, val yaw: Float, val spin: Float) {
    var age = 0f
  }

  private val effects = ArrayList<Effect>()
  private val bits = ArrayList<Bit>()
  /** Where energy balls just burst, and how large they were. */
  private val waves = ArrayList<Pair<V3, Float>>()

  val running
    get() = effects.isNotEmpty() || bits.isNotEmpty()

  /** Begins what [move] sets off. [own]: it is the viewer's, who can't see what is behind them. */
  fun play(move: GestureMove, own: Boolean) {
    // (Each piece is drawn by itself on a Quest.)
    if (effects.size >= MOST) effects.removeAt(0)
    when (move.gesture) {
      Gesture.FingerGuns -> {
        effects += Shot(move, Models.bolt, 11f, 2.6f)
        burst(move.at + move.way * 0.06f, 9, 0.8f, Models.gold, move.way * 1.2f, 1.3f)
      }
      Gesture.EnergyBall -> effects += Shot(move, Models.energy, 6f, size(move.strength))
      Gesture.Clap -> {
        burst(move.at, 5 + (5 * move.strength).toInt(), 0.9f, Models.gold)
        confetti(move.at, 4 + (18 * move.strength).toInt())
      }
      Gesture.Whip -> effects += Lash(move)
      Gesture.MiddleFinger -> effects += Sign(move, own)
    }
  }

  fun step(seconds: Float, around: Around) {
    if (!running) return
    val dt = seconds.coerceIn(0f, 0.05f)
    for (effect in effects.toList()) {
      effect.age += dt
      effect.step(dt, around)
    }
    effects.removeAll { it.over }
    for ((at, size) in waves) effects += Wave(at, size)
    waves.clear()
    bits.removeAll { bit ->
      bit.age += dt
      bit.velocity = (bit.velocity + V3(0f, -bit.falls * dt, 0f)) * (1 - min(1.6f * dt, 1f))
      val to = bit.at + bit.velocity * dt
      if (around.collider?.hit(bit.at, to) == null) bit.at = to else bit.velocity = V3(0f, 0f, 0f)
      bit.age > bit.lasts
    }
  }

  fun figures(): List<Figure> {
    if (!running) return emptyList()
    val out = ArrayList<Figure>()
    for (effect in effects) effect.draw(out)
    for (bit in bits) out += Figure(bit.model.name, bit.model.mesh, bit.at, bit.yaw + bit.spin * bit.age, bit.spin * bit.age, 0f, bit.size * fade(bit.age, bit.lasts, 0.4f))
    return out
  }

  fun clear() {
    effects.clear()
    bits.clear()
  }

  /** Nothing more of [gone]: the viewer switched it off. */
  fun stop(gone: (Gesture) -> Boolean) {
    effects.removeAll { gone(it.kind) }
  }

  private fun stray() = V3(random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1)

  private fun burst(at: V3, count: Int, speed: Float, model: Model, away: V3 = V3(0f, 0f, 0f), size: Float = 1f) {
    repeat(min(count, BITS - bits.size)) {
      bits += Bit(model, at, stray().normalized() * (speed * (0.5f + random.nextFloat())) + away * speed, 0.3f + random.nextFloat() * 0.35f, size, 3f, random.nextFloat() * 360, 300f)
    }
  }

  private fun confetti(at: V3, count: Int) {
    repeat(min(count, BITS - bits.size)) {
      val way = stray()
      bits += Bit(Models.paper, at, V3(way.x * 0.9f, 1.4f + random.nextFloat() * 1.3f, way.z * 0.9f), 1.6f + random.nextFloat() * 0.8f, 1f, 2.6f, random.nextFloat() * 360, 200 + random.nextFloat() * 300)
    }
  }

  /** Something bright that flies straight until it hits something. */
  private inner class Shot(move: GestureMove, private val model: Model, private val speed: Float, private val size: Float) : Effect(move.gesture) {
    private var at = move.at
    private val from = move.at
    private val way = move.way.normalized()
    private val yaw = yaw(way)
    private val pitch = asin(way.y.coerceIn(-1f, 1f)) * DEGREES
    private val large = move.gesture == Gesture.EnergyBall

    override fun step(dt: Float, around: Around) {
      val to = at + way * (speed * dt)
      val met = listOfNotNull(around.collider?.hit(at, to), around.screen?.hit(at, to)).minByOrNull { it.along }
      val head = around.heads.find { (it - from).length() > OWN_HEAD && near(it, at, to) < HEAD + if (large) size * 0.1f else 0f }
      if (met != null || head != null) {
        val point = met?.point ?: to
        val normal = met?.normal ?: (way * -1f)
        // (Sparks far away would be too small to see.)
        val far = 1 + 0.45f * (point - from).length()
        if (large) {
          val much = 0.8f + 0.25f * size
          burst(point + normal * 0.03f, 26, 2.4f * much, Models.blue, normal * 0.5f, 1.8f * far * much)
          burst(point + normal * 0.03f, 10, 1.2f * much, Models.violet, normal * 0.5f, 2.4f * far * much)
          waves += point + normal * 0.05f to size
        } else burst(point + normal * 0.02f, 14, 1.6f, Models.gold, normal * 0.6f, 1.6f * far)
        over = true
      }
      at = to
      if (age > FLIES) over = true
    }

    override fun draw(out: MutableList<Figure>) {
      val scale = size * fade(age, FLIES, 0.5f)
      out += Figure(model.name, model.mesh, at, yaw, pitch, if (large) age * 400 else 0f, scale)
      if (large) out += Figure(Models.ring.name, Models.ring.mesh, at, yaw + age * 300, age * 220, 0f, scale)
    }
  }

  /** A whip that rolls out and cracks at the end. */
  private inner class Lash(private val move: GestureMove) : Effect(move.gesture) {
    private val way = V3(move.way.x, 0f, move.way.z).normalized()
    private var cracked = false

    override fun step(dt: Float, around: Around) {
      if (!cracked && age > CRACKS) {
        cracked = true
        burst(points().last(), 16, 2.2f, Models.gold, size = 1.4f)
      }
      if (age > LASHES) over = true
    }

    /** Bent back over the head at first; the bend runs along it to the end. */
    private fun points(): List<V3> {
      var at = move.at
      return List(LINKS) { i ->
        val along = i / (LINKS - 1f)
        val open = ((age / CRACKS) * 1.6f - along).coerceIn(0f, 0.6f) / 0.6f
        val sag = ((age - CRACKS) / (LASHES - CRACKS)).coerceIn(0f, 1f) * 50 * along
        val angle = ((1 - open) * 150 - sag) / DEGREES
        at += (way * cos(angle) + V3(0f, sin(angle), 0f)) * (LENGTH / LINKS)
        at
      }
    }

    override fun draw(out: MutableList<Figure>) {
      val left = fade(age, LASHES, 0.25f)
      val points = points()
      var from = move.at
      for ((i, to) in points.withIndex()) {
        val part = (to - from).normalized()
        val thick = (1 - 0.65f * i / LINKS) * left
        out += Figure(Models.link.name, Models.link.mesh, (from + to) * 0.5f, yaw(part), asin(part.y.coerceIn(-1f, 1f)) * DEGREES, 0f, thick.coerceAtLeast(0.02f))
        from = to
      }
    }
  }

  /** Rings that open round where an energy ball burst. */
  private inner class Wave(private val at: V3, private val size: Float) : Effect(Gesture.EnergyBall) {
    override fun step(dt: Float, around: Around) {
      if (age > WAVES) over = true
    }

    override fun draw(out: MutableList<Figure>) {
      val open = ease(0f, WAVES, age)
      val scale = (size * (1 + 2.2f * open) * fade(age, WAVES, 0.2f)).coerceAtLeast(0.02f)
      for (i in 0..1) out += Figure(Models.ring.name, Models.ring.mesh, at, age * 200 + i * 45, i * 70f + age * 90, 0f, scale)
    }
  }

  /** A neon hand: before the viewer whose it is, and behind a friend. */
  private inner class Sign(move: GestureMove, own: Boolean) : Effect(move.gesture) {
    private val way = V3(move.way.x, 0f, move.way.z).normalized()
    private val at = move.at + way * (if (own) 2.4f else -0.6f) + V3(0f, if (own) -0.55f else -0.15f, 0f)

    override fun step(dt: Float, around: Around) {
      if (age > SHINES) over = true
    }

    override fun draw(out: MutableList<Figure>) {
      val risen = ease(0f, 0.5f, age)
      out += Figure(Models.sign.name, Models.sign.mesh, at + V3(0f, -0.4f * (1 - risen), 0f), yaw(way * -1f), 0f, 5 * sin(age * 4), (risen * fade(age, SHINES, 0.4f)).coerceAtLeast(0.02f))
    }
  }

  internal class Model(val name: String, make: () -> Mesh3) {
    val mesh: Mesh3 by lazy(make)
  }

  internal object Models {
    private fun model(name: String, make: MeshBuilder.() -> Unit) =
        Model(name) { MeshBuilder().apply { openness = { 1f } }.apply(make).build(emptyList(), V3(0.5f, 0.47f, 0.44f)) }

    private fun spark(name: String, surface: Surface) = model(name) { ball(V3(0f, 0f, 0f), V3(0.007f, 0.007f, 0.007f), surface, 3, glow = 1f) }

    val gold = spark("gesture-gold", Surface.WarmLight)
    val blue = spark("gesture-blue", Surface.BlueLight)
    val violet = spark("gesture-violet", Surface.VioletLight)
    /** The same scraps as the Items menu's. */
    val paper = Model(Snack.Confetti.name, { SnackModels.of(Snack.Confetti) })
    val bolt = model("gesture-bolt") {
      ball(V3(0f, 0f, 0f), V3(0.014f, 0.014f, 0.11f), Surface.BlueLight, 6, glow = 1f)
      ball(V3(0f, 0f, 0.06f), V3(0.02f, 0.02f, 0.04f), Surface.WarmLight, 5, glow = 1f)
    }
    val energy = model("gesture-energy") { ball(V3(0f, 0f, 0f), V3(BALL, BALL, BALL), Surface.BlueLight, 22, glow = 1f) }
    val ring = model("gesture-ring") {
      for (tilt in listOf(0f, 36f, 72f, 108f, 144f)) tube(44, 0.0013f, Surface.VioletLight, 4, glow = 1f) {
        val a = it * 2 * PI.toFloat()
        CinemaLayout.turn(V3(cos(a), 0f, sin(a)) * 0.115f, tilt, tilt)
      }
    }
    /** Along z. */
    val link = model("gesture-link") { ball(V3(0f, 0f, 0f), V3(0.014f, 0.014f, LENGTH / LINKS * 0.72f), Surface.Leather, 5, glow = 0.25f) }
    /** On y = 0, about 1 tall, to be seen from both sides. */
    val sign = model("gesture-sign") {
      fun line(surface: Surface, vararg at: Pair<Float, Float>) {
        val points = at.map { V3(it.first, it.second, 0f) }
        for ((a, b) in points.zipWithNext()) tube(1, 0.017f, surface, 7, glow = 1f) { a + (b - a) * it }
        for (p in points) ball(p, V3(0.017f, 0.017f, 0.017f), surface, 4, glow = 1f)
      }
      fun arch(left: Float, right: Float, low: Float, high: Float): Array<Pair<Float, Float>> {
        val r = (right - left) / 2
        return Array(9) { i -> (PI.toFloat() * (1 - i / 8f)).let { a -> left + r + r * cos(a) to high - r + r * sin(a) } }.let { arrayOf(left to low) + it + arrayOf(right to low) }
      }
      line(Surface.RedLight, *arch(-0.075f, 0.075f, 0.36f, 1f))
      line(Surface.RedLight, *arch(-0.21f, -0.085f, 0.3f, 0.52f))
      line(Surface.RedLight, *arch(0.085f, 0.21f, 0.3f, 0.52f))
      line(Surface.RedLight, *arch(0.22f, 0.32f, 0.26f, 0.45f))
      line(Surface.RedLight, -0.21f to 0.3f, -0.31f to 0.38f, -0.35f to 0.31f, -0.28f to 0.16f, -0.17f to 0.06f, -0.15f to 0f, 0.2f to 0f, 0.22f to 0.08f, 0.32f to 0.2f, 0.32f to 0.26f)
    }
  }

  companion object {
    private const val DEGREES = 180 / PI.toFloat()
    /** How many go on at one time, and how many sparks and scraps there are at most. */
    const val MOST = 8
    const val BITS = 60
    private const val FLIES = 3f
    private const val HEAD = 0.16f
    /** A head this near to where something starts is its own. */
    private const val OWN_HEAD = 0.8f
    private const val LINKS = 14
    private const val LENGTH = 1.7f
    private const val CRACKS = 0.32f
    private const val LASHES = 0.85f
    private const val WAVES = 0.6f
    private const val BALL = 0.09f
    private const val MOTES = 14
    private const val SHINES = 3.2f

    /** From an orange to more than a metre across. */
    internal fun size(charge: Float) = 0.5f + 5.7f * charge

    private fun yaw(way: V3) = atan2(way.x, way.z) * DEGREES

    private fun fade(age: Float, lasts: Float, over: Float) = ((lasts - age) / over).coerceIn(0.02f, 1f)

    /** How near [point] the path from [from] to [to] comes. */
    private fun near(point: V3, from: V3, to: V3): Float {
      val way = to - from
      val along = ((point - from).dot(way) / way.dot(way).coerceAtLeast(1e-9f)).coerceIn(0f, 1f)
      return (point - (from + way * along)).length()
    }

    /** Where a ball of [charge] hangs over hands [at], by someone who faces [ahead]: under the ceiling, if there is one. */
    fun over(at: V3, charge: Float, ahead: V3, collider: Collider?): V3 {
      val radius = BALL * size(charge)
      val way = V3(ahead.x * radius * 0.8f, radius + 0.1f, ahead.z * radius * 0.8f)
      val top = collider?.hit(at, at + way + V3(0f, radius, 0f)) ?: return at + way
      return V3(at.x + way.x, (top.point.y - radius).coerceIn(at.y - 0.1f, at.y + way.y), at.z + way.z)
    }

    /** The ball over the viewer's head, while it grows, and what it gathers from all round. */
    fun growing(at: V3, charge: Float, time: Float): List<Figure> {
      val size = size(charge) * (0.95f + 0.04f * sin(time * 14))
      val out = arrayListOf(
          Figure(Models.energy.name, Models.energy.mesh, at, 0f, 0f, 0f, size),
          Figure(Models.ring.name, Models.ring.mesh, at, time * 200 % 360, time * 140 % 360, 0f, size),
      )
      val radius = BALL * size
      for (i in 0 until MOTES) {
        val gone = (time * 0.8f + i * 0.618f) % 1f
        val y = 1 - 2 * (i + 0.5f) / MOTES
        val flat = sqrt(1 - y * y)
        val turn = i * 2.4f + gone * 1.5f
        val spark = if (i % 3 == 0) Models.violet else Models.blue
        out += Figure(spark.name, spark.mesh, at + V3(flat * cos(turn), y, flat * sin(turn)) * (radius * 0.9f + (1 - gone) * (0.5f + radius)), 0f, 0f, 0f, 0.4f + 1.6f * gone)
      }
      return out
    }
  }
}

/** The viewer's own moves, from their hands to what is seen of them: all a headset version needs each frame. */
class MotionGestures(private val settings: GestureSettings, private val reps: RepSettings) {
  private val reader = GestureReader()
  private val show = GestureShow()
  private var place: Environment? = null
  private var time = 0f
  private var shown: List<Figure> = emptyList()

  private var asked: Gesture? = null
  /** When the viewer last had something to throw, in milliseconds. */
  private var carriedAt = -THROWS

  /** Does [gesture] in the next frame, as if the viewer had made the move. For test scripts. */
  fun pretend(gesture: Gesture) {
    asked = gesture
  }

  fun owns(side: Int, now: Long) = reader.owns(side, now)

  fun wants(gesture: Gesture) = gesture !in settings.off.value && !(gesture.adult && reps.hidden.value)

  /** Hears what is seen of the hands, a few times a second, and what comes of it: to find out why a move is missed. */
  var trace: ((String) -> Unit)? = null
  private var tracedAt = 0L

  /**
   * One frame, after [snacks] knows the place. [shows]: the place is seen, rather than a film all round the viewer. [aims]: a
   * hand that points at a menu. [heads]: the others in the room. [tell]: for each move, to let them see it.
   */
  fun update(
      now: Long, seconds: Float, shows: Boolean, environment: Environment, eye: V3?, look: V3, hands: List<Hand>,
      aims: (Hand) -> Boolean, busy: (Hand) -> Boolean, snacks: Snacks, around: GestureShow.Around, tell: (GestureMove) -> Unit,
  ) {
    if (!shows || place != environment || eye == null) {
      place = environment
      reader.forget()
      show.clear()
      shown = emptyList()
      return
    }
    time += seconds
    // With something to throw, moves are for that, and so is the swing that has just let go of it.
    if (snacks.carries) carriedAt = now
    val made = if (now - carriedAt < THROWS) emptyList<GestureMove>().also { reader.forget() } else reader.read(now, eye, look, hands, ::wants, aims, busy)
    val moves = made + listOfNotNull(asked?.takeIf(::wants)?.let { pretended(it, eye, look) })
    asked = null
    val level = V3(look.x, 0f, look.z).normalized()
    for (one in moves) {
      val move = if (one.gesture == Gesture.EnergyBall) aimed(one, eye, level, around.collider) else one
      show.play(move, own = true)
      tell(move)
      trace?.invoke("made ${move.gesture.id} ${(move.strength * 100).toInt()}")
    }
    trace?.let { if (now - tracedAt >= 200L) reader.describe(now, eye)?.let { line -> it(line); tracedAt = now } }
    show.stop { !wants(it) }
    show.step(seconds, around)
    val ball = reader.ball ?: growing?.let { (since, at) -> at to ((time - since) / 3.5f).coerceAtMost(1f) }
    shown = if (ball == null) show.figures() else show.figures() + GestureShow.growing(GestureShow.over(ball.first, ball.second, level, around.collider), ball.second, time)
  }

  /** For test scripts: when a ball began to grow, and over which hand. */
  private var growing: Pair<Float, V3>? = null

  fun pretendHolding(at: V3?) {
    growing = at?.let { time to it }
  }

  /** From where it hangs to what the viewer looks at. */
  private fun aimed(move: GestureMove, eye: V3, level: V3, collider: Collider?): GestureMove {
    val from = GestureShow.over(move.at, move.strength, level, collider)
    return GestureMove(move.gesture, from, (eye + move.way.normalized() * 7f - from).normalized(), move.strength)
  }

  private fun pretended(gesture: Gesture, eye: V3, look: V3): GestureMove {
    val hand = eye + look * 0.5f + V3(0f, -0.15f, 0f)
    return when (gesture) {
      Gesture.MiddleFinger -> GestureMove(gesture, eye, look)
      Gesture.Whip -> GestureMove(gesture, hand + V3(0f, 0.2f, 0f), look)
      Gesture.EnergyBall -> GestureMove(gesture, eye + V3(0f, 0.4f, 0f), look)
      else -> GestureMove(gesture, hand, look)
    }
  }

  fun figures(): List<Figure> = shown

  private companion object {
    /** How long after something was thrown the hand may still be swinging. */
    const val THROWS = 800L
  }
}
