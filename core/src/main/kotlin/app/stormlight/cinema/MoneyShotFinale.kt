package app.stormlight.cinema

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random

class MoneyShotFinale(private val random: Random = Random.Default) : Finale {
  private class Drop(val delay: Float, var at: V3, var velocity: V3, val size: Float, val roll: Float) {
    var normal: V3? = null
    var spread = 0f
  }

  private val drops = ArrayList<Drop>(60)
  private var age = 0f
  private var floor = 0f
  override val running get() = drops.isNotEmpty()

  override fun clear() {
    drops.clear()
    age = 0f
  }

  override fun start(eye: V3, look: V3, beside: Shown?, collider: Collider?) {
    clear()
    val flat = V3(look.x, 0f, look.z)
    val ahead = if (flat.length() < 0.05f) V3(0f, 0f, 1f) else flat.normalized()
    val right = up.cross(ahead)
    val source = eye + ahead * 0.24f - up * 0.44f
    floor = eye.y - 1.15f
    repeat(3) { pulse ->
      val strength = 1f - pulse * 0.14f
      val drift = random.nextFloat() - 0.5f
      repeat(20) { i ->
        val speed = ahead * (1.25f + random.nextFloat() * 1.6f) +
            up * (3.1f + random.nextFloat() * 1.25f) +
            right * (drift + (random.nextFloat() - 0.5f) * 2.2f)
        drops += Drop(pulse * 0.42f + i * 0.009f, source, speed * strength,
            0.55f + random.nextFloat() * 0.8f, random.nextFloat() * 360f)
      }
    }
  }

  override fun step(seconds: Float, collider: Collider?) {
    if (!running || seconds <= 0f) return
    age += seconds
    if (age >= 20f) return clear()
    for (drop in drops) {
      var left = minOf(seconds, age - drop.delay)
      while (left > 0f && drop.normal == null) {
        val dt = minOf(left, 1f / 60)
        left -= dt
        val next = drop.at + drop.velocity * dt - up * (4.9f * dt * dt)
        drop.velocity -= up * (9.8f * dt)
        val hit = collider?.hit(drop.at, next)
        when {
          hit != null -> {
            drop.at = hit.point + hit.normal * 0.002f
            drop.normal = hit.normal
          }
          collider == null && next.y <= floor -> {
            drop.at = V3(next.x, floor + 0.002f, next.z)
            drop.normal = up
          }
          else -> drop.at = next
        }
        if (drop.at.y < floor - 5f) break
      }
      if (drop.normal != null) drop.spread = minOf(1f, drop.spread + left * 10f)
    }
    drops.removeAll { it.at.y < floor - 5f }
  }

  override fun figures(): List<Figure> = drops.mapNotNull { drop ->
    if (age < drop.delay) return@mapNotNull null
    val axis = drop.normal ?: drop.velocity
    val yaw = atan2(axis.x, axis.z) * 57.29578f
    val pitch = atan2(axis.y, hypot(axis.x, axis.z)) * 57.29578f
    val landed = drop.normal != null
    val scale = drop.size * minOf(1f, (20f - age) / 2f)
    if (landed) Figure("money-splash", splash, drop.at, yaw, pitch, drop.roll, scale * (0.4f + 0.6f * drop.spread))
    else Figure("money-drop", bead, drop.at, yaw, pitch, drop.roll, scale)
  }

  private companion object {
    val up = V3(0f, 1f, 0f)
    val white = V3(1f, 1f, 1f)
    val bead by lazy {
      MeshBuilder().apply {
        ball(V3(0f, 0f, 0f), V3(0.013f, 0.013f, 0.039f), Surface.PlateWhite, 5)
      }.build(emptyList(), white)
    }
    // Local Z points out of the struck surface.
    val splash by lazy {
      MeshBuilder().apply {
        fun spot(x: Float, y: Float, w: Float, h: Float) =
            ball(V3(x, y, 0f), V3(w, h, 0.003f), Surface.PlateWhite, 4)
        spot(0f, 0f, 0.045f, 0.032f)
        spot(0.034f, 0.01f, 0.029f, 0.012f)
        spot(-0.02f, -0.025f, 0.012f, 0.019f)
        spot(0.078f, 0.012f, 0.008f, 0.006f)
      }.build(emptyList(), white)
    }
  }
}
