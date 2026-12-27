package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * What the rep counter ends with: a tub of popcorn overflows, and the kernels pop out, bounce and pile up on the floor
 * in front of the viewer, until they are gone again. Only to look at: nothing here can be picked up.
 */
class PopcornFinale(private val random: Random = Random(5)) : Finale {
  private class Kernel(var at: V3, var velocity: V3, val yaw: Float, val roll: Float, val spin: Float) {
    var pitch = 0f
    var bounces = 0
    var resting = false
  }

  private val kernels = ArrayList<Kernel>()
  private var tub: Shown? = null
  private var ownTub = false
  private var from = V3(0f, 0f, 0f)
  private var heap = V3(0f, 0f, 0f)
  private var floor = 0f
  private var age = 0f
  private var made = 0

  override val running: Boolean
    get() = tub != null

  /**
   * Begins again. [eye] and [look]: where the viewer's head is and which way it looks. [beside]: the tub at their seat, or
   * null where there is none: then one stands on the floor. [collider]: what the kernels bounce off, if anything.
   */
  override fun start(eye: V3, look: V3, beside: Shown?, collider: Collider?) {
    clear()
    val flat = sqrt(look.x * look.x + look.z * look.z)
    val ahead = if (flat < 0.05f) V3(0f, 0f, 1f) else V3(look.x / flat, 0f, look.z / flat)
    val right = V3(ahead.z, 0f, -ahead.x)
    fun ground(under: V3): V3 {
      val hit = collider?.hit(under, under + V3(0f, -DEEPEST, 0f))
      return hit?.point ?: V3(under.x, eye.y - SEATED, under.z)
    }
    // (Further off where no seat is in the way, so it is seen without looking right down.)
    heap = ground(eye + ahead * (if (collider == null) 1.1f else 0.75f))
    floor = heap.y
    ownTub = beside == null
    val stands = beside ?: Shown(Snack.Tub, ground(eye + ahead * (if (collider == null) 1.2f else 0.8f) + right * 0.4f), 0f, 0f, 0f)
    tub = stands
    from = stands.at + V3(0f, 0.16f, 0f)
  }

  override fun clear() {
    kernels.clear()
    tub = null
    age = 0f
    made = 0
  }

  override fun step(seconds: Float, collider: Collider?) {
    if (tub == null) return
    val dt = seconds.coerceIn(0f, 0.05f)
    age += dt
    if (age > POPPING + STAY + LEAVE) return clear()
    val due = min(KERNELS, (age / POPPING * KERNELS).toInt())
    while (made < due) {
      made++
      pop()
    }
    for (kernel in kernels) if (!kernel.resting) move(kernel, dt, collider)
  }

  private fun pop() {
    // Most fall on one heap, the rest anywhere about it.
    val wide = if (random.nextFloat() < 0.7f) 0.13f else 0.5f
    val angle = random.nextFloat() * 2 * PI.toFloat()
    val far = sqrt(random.nextFloat()) * wide
    val to = heap + V3(cos(angle) * far, 0f, sin(angle) * far)
    val time = 0.65f + random.nextFloat() * 0.25f
    val way = to - from
    val velocity = V3(way.x / time, way.y / time + GRAVITY * time / 2, way.z / time)
    kernels += Kernel(from, velocity, random.nextFloat() * 360, random.nextFloat() * 360, (random.nextFloat() - 0.5f) * 1_400)
  }

  private fun move(kernel: Kernel, dt: Float, collider: Collider?) {
    val v = kernel.velocity + V3(0f, -GRAVITY * dt, 0f)
    val to = kernel.at + v * dt
    kernel.pitch += kernel.spin * dt
    val hit = collider?.hit(kernel.at, to)
    val level = floor + Snack.Popcorn.radius
    when {
      hit != null -> bounce(kernel, v, hit.point + hit.normal * Snack.Popcorn.radius, hit.normal)
      collider == null && to.y < level -> bounce(kernel, v, V3(to.x, level, to.z), V3(0f, 1f, 0f))
      // (Through a gap somewhere.)
      to.y < floor - DEEPEST -> kernel.resting = true
      else -> {
        kernel.at = to
        kernel.velocity = v
      }
    }
  }

  private fun bounce(kernel: Kernel, v: V3, at: V3, normal: V3) {
    kernel.at = at
    val into = v.dot(normal)
    kernel.velocity = (v - normal * (into * 1.35f)) * 0.6f
    if (normal.y < 0.5f || (kernel.bounces++ < 2 && abs(into) > 0.6f)) return
    // On top of those that lie there already.
    var under = 0
    for (other in kernels) {
      if (!other.resting) continue
      val x = other.at.x - at.x
      val z = other.at.z - at.z
      if (x * x + z * z < NEAR * NEAR) under++
    }
    kernel.at = at + V3(0f, min(under * LAYER, HIGHEST), 0f)
    kernel.resting = true
  }

  /** What to draw: the kernels, and the tub unless the seat has one already. They shrink away in the end. */
  override fun figures(): List<Figure> {
    val stands = tub ?: return emptyList()
    val scale = ((POPPING + STAY + LEAVE - age) / LEAVE).coerceIn(0.02f, 1f)
    val out = ArrayList<Figure>(kernels.size + 1)
    if (ownTub) out += Figure.of(Shown(Snack.Tub, stands.at, stands.yaw, stands.pitch, stands.roll, scale))
    for (kernel in kernels) out += Figure.of(Shown(Snack.Popcorn, kernel.at, kernel.yaw, kernel.pitch, kernel.roll, scale))
    return out
  }

  companion object {
    /** How many kernels there are (each is drawn by itself on a Quest), and how long they pop, lie and go, in seconds. */
    const val KERNELS = 80
    const val POPPING = 2.4f
    const val STAY = 7f
    const val LEAVE = 0.8f
    private const val GRAVITY = 9.8f
    /** How far eyes are above the floor where nothing says where that is. */
    private const val SEATED = 1.15f
    private const val DEEPEST = 4f
    private const val NEAR = 0.03f
    private const val LAYER = 0.011f
    private const val HIGHEST = 0.09f
  }
}
