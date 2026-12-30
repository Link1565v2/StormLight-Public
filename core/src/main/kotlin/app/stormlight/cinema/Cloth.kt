package app.stormlight.cinema

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A piece of clothing that hangs, folds and drapes. Its model lies on a net of points a few centimetres apart, joined by
 * threads that hardly stretch and easily bend. The points fall, trail in the air and lie on things; the model goes along.
 * A pair of cuffs is one too: two stiff rings with a chain between them.
 */
class Cloth(val kind: Snack, val slot: Int) {
  /** The net for one kind, worked out once from its model, which lies flat with its outside up. */
  private abstract class Net(kind: Snack) {
    val model = SnackModels.of(kind)
    /** Where each point lies, from the middle: to the side and up. */
    abstract val restX: FloatArray
    abstract val restZ: FloatArray
    /** The points beside each one: left, right, below and above, or itself where there is none. */
    abstract val beside: IntArray
    /** How far each point keeps off what it lies on with its outside down: no steeper than the threads can follow. */
    abstract val pads: FloatArray
    /** Threads: two points, how long, and how stiff. */
    abstract val ends: IntArray
    abstract val long: FloatArray
    abstract val stiff: FloatArray
    /** For each corner of the model: the four points round it, how much each counts, and how far out from them it is. */
    abstract val points: IntArray
    abstract val shares: FloatArray
    abstract val out: FloatArray
    /** Points that aren't joined, nor nearly, which keep [apart] where it folds. */
    abstract val strangers: IntArray
    open val apart = THICK
    /** What a hand holds it by. */
    abstract val pins: IntArray
    /** Points that keep their places among themselves, as those of a ring do. */
    open val rigid = emptyList<IntArray>()
    /** Two points, one in each of two [rigid] parts, that never get further apart than [leash]. */
    open val tied = IntArray(0)
    open val leash = 0f
    /** How far round each point the thing itself goes, and how much the air does to it and its own swinging dies down. */
    open val thick: FloatArray? = null
    open val airy = 1f
    open val calms = 1f
    val count
      get() = restX.size

    protected fun apart(a: Int, b: Int): Float {
      val x = restX[a] - restX[b]
      val z = restZ[a] - restZ[b]
      return sqrt(x * x + z * z)
    }
  }

  /** Clothing. */
  private class Woven(kind: Snack) : Net(kind) {
    override val restX: FloatArray
    override val restZ: FloatArray
    override val beside: IntArray
    /** How far the model stands out over each point. */
    val stands: FloatArray
    override val pads: FloatArray
    override val ends: IntArray
    override val long: FloatArray
    override val stiff: FloatArray
    override val points: IntArray
    override val shares: FloatArray
    override val out: FloatArray
    override val strangers: IntArray
    override val pins: IntArray

    init {
      val at = model.positions
      val n = model.vertexCount
      val lowX = (0 until n).minOf { at[it * 3] } - 1e-4f
      val lowZ = (0 until n).minOf { at[it * 3 + 2] } - 1e-4f
      val low = (0 until n).minOf { at[it * 3 + 1] }
      fun column(x: Float) = floor((x - lowX) / CELL).toInt()
      fun row(z: Float) = floor((z - lowZ) / CELL).toInt()
      val cells = LinkedHashSet<Pair<Int, Int>>()
      for (i in 0 until n) cells += column(at[i * 3]) to row(at[i * 3 + 2])
      for (t in model.indices.indices step 3) for (k in 0..2) {
        val a = model.indices[t + k] * 3
        val b = model.indices[t + (k + 1) % 3] * 3
        for (part in 1..3) cells += column(at[a] + (at[b] - at[a]) * part / 4) to row(at[a + 2] + (at[b + 2] - at[a + 2]) * part / 4)
      }
      val index = LinkedHashMap<Pair<Int, Int>, Int>()
      for ((c, r) in cells) for (dc in 0..1) for (dr in 0..1) index.getOrPut(c + dc to r + dr) { index.size }
      val places = index.keys.toList()
      restX = FloatArray(places.size) { lowX + places[it].first * CELL }
      restZ = FloatArray(places.size) { lowZ + places[it].second * CELL }
      beside = IntArray(places.size * 4)
      for ((i, p) in places.withIndex()) {
        val (c, r) = p
        beside[i * 4] = index[c - 1 to r] ?: i
        beside[i * 4 + 1] = index[c + 1 to r] ?: i
        beside[i * 4 + 2] = index[c to r - 1] ?: i
        beside[i * 4 + 3] = index[c to r + 1] ?: i
      }
      points = IntArray(n * 4)
      shares = FloatArray(n * 4)
      out = FloatArray(n)
      stands = FloatArray(places.size)
      for (i in 0 until n) {
        val c = column(at[i * 3])
        val r = row(at[i * 3 + 2])
        val u = (at[i * 3] - lowX) / CELL - c
        val v = (at[i * 3 + 2] - lowZ) / CELL - r
        out[i] = at[i * 3 + 1] - low
        for (k in 0..3) {
          val point = index.getValue(c + k % 2 to r + k / 2)
          val share = (if (k % 2 == 0) 1 - u else u) * (if (k / 2 == 0) 1 - v else v)
          points[i * 4 + k] = point
          shares[i * 4 + k] = share
          if (share > 0.2f) stands[point] = max(stands[point], out[i])
        }
      }
      pads = FloatArray(places.size) { i -> stands[i] * 0.85f }
      repeat(3) { for (i in pads.indices) for (k in 0..3) pads[i] = min(pads[i], pads[beside[i * 4 + k]] + 0.015f) }
      val threads = LinkedHashMap<Pair<Int, Int>, Float>()
      fun join(a: Int?, b: Int?, stiff: Float) {
        if (a == null || b == null) return
        threads.merge(min(a, b) to max(a, b), stiff, ::maxOf)
      }
      for ((c, r) in cells) {
        val a = index[c to r]
        val b = index[c + 1 to r]
        val d = index[c to r + 1]
        val e = index[c + 1 to r + 1]
        join(a, b, 1f); join(d, e, 1f); join(a, d, 1f); join(b, e, 1f)
        join(a, e, 0.6f); join(b, d, 0.6f)
      }
      for ((i, p) in places.withIndex()) {
        val (c, r) = p
        // Padded parts keep their shape; the rest only just resists a fold.
        fun bend(far: Int?, middle: Int?) {
          if (far != null && middle != null) join(i, far, if (min(stands[i], min(stands[far], stands[middle])) > PADDED) 0.15f else 0.015f)
        }
        bend(index[c + 2 to r], index[c + 1 to r])
        bend(index[c to r + 2], index[c to r + 1])
      }
      ends = threads.keys.flatMap { listOf(it.first, it.second) }.toIntArray()
      stiff = threads.values.toFloatArray()
      long = FloatArray(stiff.size) { apart(ends[it * 2], ends[it * 2 + 1]) }
      val far = ArrayList<Int>()
      for (a in 0 until count) for (b in a + 1 until count) if (apart(a, b) > CELL * 1.9f) {
        far += a
        far += b
      }
      strangers = far.toIntArray()
      val top = restZ.max()
      pins =
          if (kind == Snack.Bra) {
            // By both straps.
            fun strap(side: Float) = (0 until count).filter { restX[it] * side > 0 }.maxBy { restZ[it] - abs(abs(restX[it]) - 0.142f) }
            intArrayOf(strap(-1f), strap(1f))
          } else {
            // By the waist, a little to one side.
            intArrayOf((0 until count).minBy { abs(restX[it] - 0.07f) + (top - restZ[it]) * 2 })
          }
    }
  }

  /**
   * Two stiff rings and the chain between them. A ring has [ROUND] points round it and two more beside the one the chain
   * starts from. The chain is a row of points with one more to each side, which say which way its links face.
   */
  private class Linked(kind: Snack) : Net(kind) {
    override val restX = FloatArray(RING * 2 + (LINKS - 1) * 3)
    override val restZ = FloatArray(restX.size)
    override val beside = IntArray(restX.size * 4)
    override val pads = FloatArray(restX.size)
    override val thick = FloatArray(restX.size) { if (it < RING * 2) 0.019f else 0.007f }
    override val rigid = List(2) { ring -> IntArray(RING) { ring * RING + it } }
    override val tied = intArrayOf(chain(0, 1), chain(LINKS, 1))
    override val leash = LINKS * LINK
    override val pins = intArrayOf(RING) // The far side of one ring: the rest hangs from there.
    override val ends: IntArray
    override val long: FloatArray
    override val stiff: FloatArray
    override val points = IntArray(model.vertexCount * 4)
    override val shares = FloatArray(model.vertexCount * 4)
    override val out = FloatArray(model.vertexCount) { model.positions[it * 3 + 1] }
    override val strangers: IntArray
    override val apart = 0.034f
    override val airy = 0.05f
    override val calms = 0.35f

    /** The point at the end of link [c] of the chain, in its [row] of three. At both ends that is part of a ring. */
    private fun chain(c: Int, row: Int) =
        when (c) {
          0 -> if (row == 1) 0 else ROUND + row / 2
          LINKS -> RING + if (row == 1) ROUND / 2 else ROUND + row / 2
          else -> RING * 2 + (c - 1) * 3 + row
        }

    init {
      for (ring in 0..1) {
        val first = ring * RING
        for (k in 0 until ROUND) {
          val a = k * 2 * Math.PI.toFloat() / ROUND
          restX[first + k] = ItemModels.CUFF_AWAY * (ring * 2 - 1) + ItemModels.CUFF * kotlin.math.cos(a)
          restZ[first + k] = ItemModels.CUFF * sin(a)
        }
        // All of a ring faces the same way, told from the points across it.
        for (i in first until first + RING) for ((side, k) in listOf(ROUND / 2, 0, ROUND * 3 / 4, ROUND / 4).withIndex()) beside[i * 4 + side] = first + k
      }
      for (c in 0..LINKS) for (row in 0..2) {
        val i = chain(c, row)
        restX[i] = (c - LINKS / 2f) * LINK
        restZ[i] = (row - 1) * SIDE
        if (c == 0 || c == LINKS) continue
        beside[i * 4] = chain(c - 1, row)
        beside[i * 4 + 1] = chain(c + 1, row)
        beside[i * 4 + 2] = chain(c, 0)
        beside[i * 4 + 3] = chain(c, 2)
      }
      val threads = ArrayList<Triple<Int, Int, Float>>()
      for (c in 0 until LINKS) {
        threads += Triple(chain(c, 1), chain(c + 1, 1), 1f)
        // It bends every way, and only just resists being twisted.
        for (row in listOf(0, 2)) threads += Triple(chain(c, row), chain(c + 1, row), 0.02f)
      }
      for (c in 1 until LINKS) for ((a, b) in listOf(0 to 1, 1 to 2, 0 to 2)) threads += Triple(chain(c, a), chain(c, b), 0.9f)
      ends = threads.flatMap { listOf(it.first, it.second) }.toIntArray()
      stiff = FloatArray(threads.size) { threads[it].third }
      long = FloatArray(threads.size) { apart(threads[it].first, threads[it].second) }
      val far = ArrayList<Int>()
      fun meet(a: Int, b: Int) {
        if (apart(a, b) < 0.045f) return
        far += a
        far += b
      }
      for (a in 0 until ROUND) for (b in 0 until ROUND) meet(a, RING + b)
      for (c in 1 until LINKS) for (ring in 0..1) for (k in 0 until ROUND) meet(chain(c, 1), ring * RING + k)
      strangers = far.toIntArray()
      // The rings come first in the model.
      val rings = ItemModels.cuffRings.vertexCount
      for (i in 0 until model.vertexCount) {
        val x = model.positions[i * 3]
        val z = model.positions[i * 3 + 2]
        if (i < rings) {
          // From the four points across the ring, which between them give any place in its plane.
          val first = if (x < 0) 0 else RING
          val dx = (x - ItemModels.CUFF_AWAY * if (x < 0) -1 else 1) / (2 * ItemModels.CUFF)
          val dz = z / (2 * ItemModels.CUFF)
          for (k in 0..3) {
            points[i * 4 + k] = first + k * ROUND / 4
            shares[i * 4 + k] = 0.25f + when (k) { 0 -> dx; 1 -> dz; 2 -> -dx; else -> -dz }
          }
        } else {
          val along = x / LINK + LINKS / 2f
          val c = floor(along).toInt().coerceIn(0, LINKS - 1)
          val row = if (z < 0) 0 else 1
          val u = along - c
          val v = z / SIDE + 1 - row
          for (k in 0..3) {
            points[i * 4 + k] = chain(c + k % 2, row + k / 2)
            shares[i * 4 + k] = (if (k % 2 == 0) 1 - u else u) * (if (k / 2 == 0) 1 - v else v)
          }
        }
      }
    }

    companion object {
      const val ROUND = 12
      const val RING = ROUND + 2
      const val LINKS = ItemModels.CUFF_LINKS
      const val LINK = ItemModels.CUFF_LINK
      const val SIDE = 0.008f
    }
  }

  private val net = nets.getOrPut(kind) { if (kind == Snack.PinkCuffs) Linked(kind) else Woven(kind) }
  private val count = net.count
  private val at = FloatArray(count * 3)
  private val next = FloatArray(count * 3)
  private val speed = FloatArray(count * 3)
  /** Which way each point faces, and its own right and up. */
  private val facing = FloatArray(count * 3)
  private val right = FloatArray(count * 3)
  private val up = FloatArray(count * 3)
  private val air = FloatArray(count * 3)
  private val near = Near()
  private var time = 0f

  /** The model as it hangs now, round [origin]. The same arrays every time. */
  val mesh = net.model.let { Mesh3(it.positions.copyOf(), it.normals.copyOf(), it.uvs, it.colors, it.indices) }

  /** Goes up whenever [mesh] has changed. */
  var version = 0
    private set

  private var origin = V3(0f, 0f, 0f)
  private var stale = true

  /** Whether it lay against something in the last step, and how fast its points went, about. */
  var touching = false
    private set
  var pace = 0f
    private set

  /** The middle of it. */
  fun middle() = mean(at)

  /** How fast it goes as a whole. */
  fun velocity() = mean(speed)

  /** The point of it nearest its middle, so somewhere it really is. */
  fun heart(): V3 {
    val m = middle()
    var best = 0
    var least = Float.MAX_VALUE
    for (i in 0 until count) {
      val x = at[i * 3] - m.x
      val y = at[i * 3 + 1] - m.y
      val z = at[i * 3 + 2] - m.z
      val d = x * x + y * y + z * z
      if (d < least) {
        least = d
        best = i
      }
    }
    return V3(at[best * 3], at[best * 3 + 1], at[best * 3 + 2])
  }

  private fun mean(of: FloatArray): V3 {
    var x = 0f
    var y = 0f
    var z = 0f
    for (i in 0 until count) {
      x += of[i * 3]
      y += of[i * 3 + 1]
      z += of[i * 3 + 2]
    }
    return V3(x / count, y / count, z / count)
  }

  /** Spread out round [centre], with its width along [across] and its top towards [upwards]. */
  fun spread(centre: V3, across: V3, upwards: V3) {
    for (i in 0 until count) put(at, i, centre + across * net.restX[i] + upwards * net.restZ[i])
    speed.fill(0f)
    stale = true
  }

  /** Spread out under a hand at [hand], which holds it: the outside to whoever looks along [yaw]. */
  fun hang(hand: V3, yaw: Float) {
    val across = CinemaLayout.turn(V3(1f, 0f, 0f), yaw, 0f)
    // (Cuffs hang one below the other.)
    if (net.rigid.isEmpty()) spread(hand, across, V3(0f, 1f, 0f)) else spread(hand, V3(0f, 1f, 0f), across * -1f)
    var held = V3(0f, 0f, 0f)
    for (pin in net.pins) held += V3(at[pin * 3], at[pin * 3 + 1], at[pin * 3 + 2]) * (1f / net.pins.size)
    shift(hand - held, null)
  }

  /** Moves all of it by [way], but for what would go through something. */
  fun shift(way: V3, room: Collider?) {
    if (way.length() < 1e-6f) return
    for (i in 0 until count) {
      val from = V3(at[i * 3], at[i * 3 + 1], at[i * 3 + 2])
      if (room?.hit(from, from + way) == null) put(at, i, from + way)
    }
    stale = true
  }

  /** Lets go of it at [velocity], turning by [spin] degrees a second. Some of how it swung goes along. */
  fun send(velocity: V3, spin: V3) {
    val m = middle()
    val v = velocity()
    val turn = spin * (Math.PI.toFloat() / 180 * 0.7f)
    for (i in 0 until count) {
      val r = V3(at[i * 3], at[i * 3 + 1], at[i * 3 + 2]) - m
      val own = V3(speed[i * 3], speed[i * 3 + 1], speed[i * 3 + 2]) - v
      put(speed, i, velocity + turn.cross(r) + own * 0.4f)
    }
    pace = velocity.length()
  }

  /** Nothing of it is on the other side of something than [from], as what hung from a hand can be. */
  fun clear(from: V3, room: Collider?) {
    room ?: return
    for (i in 0 until count) {
      val p = V3(at[i * 3], at[i * 3 + 1], at[i * 3 + 2])
      val met = room.hit(from, p) ?: continue
      put(at, i, met.point + met.normal * GAP)
      stale = true
    }
  }

  private fun put(to: FloatArray, i: Int, v: V3) {
    to[i * 3] = v.x
    to[i * 3 + 1] = v.y
    to[i * 3 + 2] = v.z
  }

  /**
   * Moves it on by [dt]. In a [hand] it only hangs; otherwise it flies as [motion] says and lies on what is there: the
   * [room], or a [level] floor, and the [screen].
   */
  fun step(dt: Float, motion: Motion, hand: V3?, room: Collider?, level: Float?, screen: ScreenPlacement?) {
    if (dt <= 0f) return
    time += dt
    face()
    val whole = velocity()
    val loose = hand == null && !touching
    // As a whole it flies like anything else, so that a throw goes where it was meant to.
    val slowed = 1 / (1 + motion.drag * whole.length() * dt)
    val calm = exp(-(if (loose) 1.5f * net.calms else if (hand != null) 3f * net.calms else 7f) * dt)
    val fall = 9.8f * (if (hand != null) 1f else motion.gravity) * dt
    wind(dt, whole.length(), loose)
    for (i in 0 until count) {
      val k = i * 3
      speed[k] = (speed[k] - whole.x) * calm + whole.x * slowed + air[k]
      speed[k + 1] = (speed[k + 1] - whole.y) * calm + (whole.y - fall) * slowed + air[k + 1]
      speed[k + 2] = (speed[k + 2] - whole.z) * calm + whole.z * slowed + air[k + 2]
      for (c in 0..2) next[k + c] = at[k + c] + speed[k + c] * dt
    }
    if (hand != null) holdOn(hand)
    keepApart(hand != null)
    repeat(ROUNDS) {
      pull(hand != null)
      firm(hand != null)
    }
    touching = false
    if (hand == null) {
      // (What is stiff gets its shape back once it has met something, and may then meet it again.)
      repeat(if (net.rigid.isEmpty()) 1 else 3) {
        if (it > 0 && touching) firm(false)
        if (it == 0 || touching) if (room != null) lieOn(room) else if (level != null) lieOn(level)
      }
      if (touching && net.rigid.isNotEmpty()) {
        firm(false)
        if (room != null) stayOut()
      }
      if (screen != null) stayBefore(screen, whole * dt)
    }
    var most = 0f
    for (i in 0 until count) {
      var fast = 0f
      for (c in 0..2) {
        val k = i * 3 + c
        val v = ((next[k] - at[k]) / dt).coerceIn(-FASTEST, FASTEST)
        speed[k] = v
        at[k] = next[k]
        fast += v * v
      }
      most += fast
    }
    pace = sqrt(most / count)
    stale = true
  }

  /** Stops where it is. */
  fun rest() {
    speed.fill(0f)
    pace = 0f
  }

  /** The points a hand has hold of go where it is, and the others follow. */
  private fun holdOn(hand: V3) {
    val first = net.pins[0] * 3
    val way = V3(hand.x - at[first], hand.y - at[first + 1], hand.z - at[first + 2])
    if (way.length() > 0.5f) {
      // Put somewhere else, rather than moved there.
      for (i in 0 until count) for (c in 0..2) {
        val d = if (c == 0) way.x else if (c == 1) way.y else way.z
        at[i * 3 + c] += d
        next[i * 3 + c] += d
      }
    }
    for (pin in net.pins) put(next, pin, hand + V3(if (net.rigid.isEmpty()) net.restX[pin].coerceIn(-0.012f, 0.012f) else 0f, 0f, 0f))
  }

  /** What the air does: it holds back what is broadside on to it, so edges lead, trail and flap. */
  private fun wind(dt: Float, fast: Float, loose: Boolean) {
    var mx = 0f
    var my = 0f
    var mz = 0f
    val gust = min(fast, 7f) * 2.2f * dt * net.airy
    for (i in 0 until count) {
      val k = i * 3
      val into = speed[k] * facing[k] + speed[k + 1] * facing[k + 1] + speed[k + 2] * facing[k + 2]
      val back = -into * min(0.2f, AIR * net.airy * abs(into) * dt) + gust * sin(time * 17 + net.restX[i] * 31 + net.restZ[i] * 23 + slot)
      for (c in 0..2) air[k + c] = facing[k + c] * back
      mx += air[k]
      my += air[k + 1]
      mz += air[k + 2]
    }
    if (!loose) return
    for (i in 0 until count) {
      air[i * 3] -= mx / count
      air[i * 3 + 1] -= my / count
      air[i * 3 + 2] -= mz / count
    }
  }

  private fun pinned(i: Int): Boolean {
    for (pin in net.pins) if (pin == i) return true
    return false
  }

  /** Each thread gets back to its length, or some of the way there. */
  private fun pull(held: Boolean) {
    val ends = net.ends
    for (t in net.stiff.indices) {
      val i = ends[t * 2]
      val j = ends[t * 2 + 1]
      val a = i * 3
      val b = j * 3
      val x = next[b] - next[a]
      val y = next[b + 1] - next[a + 1]
      val z = next[b + 2] - next[a + 2]
      val d = sqrt(x * x + y * y + z * z)
      if (d < 1e-6f) continue
      var share = (d - net.long[t]) / d * net.stiff[t]
      val still = held && pinned(i)
      val other = held && pinned(j)
      if (still && other) continue
      if (!still && !other) share *= 0.5f
      if (!still) {
        next[a] += x * share
        next[a + 1] += y * share
        next[a + 2] += z * share
      }
      if (!other) {
        next[b] -= x * share
        next[b + 1] -= y * share
        next[b + 2] -= z * share
      }
    }
  }

  /** Where the stiff part being looked at turns about, its own right and up, and the same place in the model. */
  private val pivot = FloatArray(3)
  private val own = FloatArray(6)
  private var pivotX = 0f
  private var pivotZ = 0f

  /** Finds how [part] lies now, from where its points got to: about where it's [held], or else its middle. */
  private fun find(part: IntArray, held: Boolean): Boolean {
    val pin = if (held) net.pins[0] else -1
    val fixed = pin in part
    if (fixed) {
      for (c in 0..2) pivot[c] = next[pin * 3 + c]
      pivotX = net.restX[pin]
      pivotZ = net.restZ[pin]
    } else {
      pivot.fill(0f)
      pivotX = 0f
      pivotZ = 0f
      for (i in part) {
        for (c in 0..2) pivot[c] += next[i * 3 + c] / part.size
        pivotX += net.restX[i] / part.size
        pivotZ += net.restZ[i] / part.size
      }
    }
    var ax = 0f; var ay = 0f; var az = 0f
    var bx = 0f; var by = 0f; var bz = 0f
    for (i in part) {
      val x = net.restX[i] - pivotX
      val z = net.restZ[i] - pivotZ
      val px = next[i * 3] - pivot[0]
      val py = next[i * 3 + 1] - pivot[1]
      val pz = next[i * 3 + 2] - pivot[2]
      ax += px * x; ay += py * x; az += pz * x
      bx += px * z; by += py * z; bz += pz * z
    }
    // The nearest two that are square and of length one: A (A'A)^-1/2. It keeps the spin the points had between them.
    val aa = ax * ax + ay * ay + az * az
    val ab = ax * bx + ay * by + az * bz
    val bb = bx * bx + by * by + bz * bz
    val s = sqrt(max(0f, aa * bb - ab * ab))
    val over = s * sqrt(aa + bb + 2 * s)
    if (over < 1e-20f) return fixed
    own[0] = (ax * (bb + s) - bx * ab) / over
    own[1] = (ay * (bb + s) - by * ab) / over
    own[2] = (az * (bb + s) - bz * ab) / over
    own[3] = (bx * (aa + s) - ax * ab) / over
    own[4] = (by * (aa + s) - ay * ab) / over
    own[5] = (bz * (aa + s) - az * ab) / over
    return fixed
  }

  /** Puts the points of each stiff part back in their places among themselves, wherever it is and however it's turned. */
  private fun firm(held: Boolean) {
    for (part in net.rigid) {
      find(part, held)
      for (i in part) {
        val x = net.restX[i] - pivotX
        val z = net.restZ[i] - pivotZ
        for (c in 0..2) next[i * 3 + c] = pivot[c] + own[c] * x + own[3 + c] * z
      }
    }
    if (net.tied.isEmpty()) return
    // A few light threads would be slow to hold up something heavy: the chain, once taut, pulls at both ends at once.
    val a = net.tied[0] * 3
    val b = net.tied[1] * 3
    val way = V3(next[b] - next[a], next[b + 1] - next[a + 1], next[b + 2] - next[a + 2])
    val far = way.length()
    if (far <= net.leash) return
    val along = way * (1 / far)
    val gives = lean(0, along, held, 0f) + lean(1, along, held, 0f)
    if (gives < 1e-6f) return
    val push = (far - net.leash) / gives
    lean(0, along, held, push)
    lean(1, along, held, -push)
  }

  /**
   * Pushes stiff part [which] by [push] along [way] at the point it's tied by: it moves and turns, as something with weight
   * does. How far that point goes for a push of one.
   */
  private fun lean(which: Int, way: V3, held: Boolean, push: Float): Float {
    val part = net.rigid[which]
    val fixed = find(part, held)
    val right = V3(own[0], own[1], own[2])
    val up = V3(own[3], own[4], own[5])
    val out = up.cross(right)
    val point = net.tied[which] * 3
    val turn = V3(next[point] - pivot[0], next[point + 1] - pivot[1], next[point + 2] - pivot[2]).cross(way)
    // How hard it is to turn about its own right, and its own up.
    var overX = 0f
    var overZ = 0f
    for (i in part) {
      val x = net.restX[i] - pivotX
      val z = net.restZ[i] - pivotZ
      overX += z * z
      overZ += x * x
    }
    val spin = right * (turn.dot(right) / overX) + up * (turn.dot(up) / overZ) + out * (turn.dot(out) / (overX + overZ))
    val moves = if (fixed) 0f else 1f / part.size
    if (push != 0f) for (i in part) {
      val k = i * 3
      val r = V3(next[k] - pivot[0], next[k + 1] - pivot[1], next[k + 2] - pivot[2])
      val goes = (way * moves + spin.cross(r)) * push
      next[k] += goes.x
      next[k + 1] += goes.y
      next[k + 2] += goes.z
    }
    return moves + turn.dot(spin)
  }

  /** Folded over, it lies on itself. */
  private fun keepApart(held: Boolean) {
    val far = net.strangers
    val thick = net.apart
    for (s in far.indices step 2) {
      val a = far[s] * 3
      val b = far[s + 1] * 3
      val x = next[b] - next[a]
      if (x > thick || x < -thick) continue
      val y = next[b + 1] - next[a + 1]
      if (y > thick || y < -thick) continue
      val z = next[b + 2] - next[a + 2]
      val d = x * x + y * y + z * z
      if (d >= thick * thick || d < 1e-10f) continue
      if (held && (pinned(far[s]) || pinned(far[s + 1]))) continue
      val root = sqrt(d)
      val share = (root - thick) / root * 0.25f
      next[a] += x * share
      next[a + 1] += y * share
      next[a + 2] += z * share
      next[b] -= x * share
      next[b + 1] -= y * share
      next[b + 2] -= z * share
    }
  }

  // ---- Lying on things ----

  private fun lieOn(level: Float) {
    for (i in 0 until count) {
      if (at[i * 3 + 1] < level) continue // Already under it.
      val gap = gap(i, 1f, 1)
      if (next[i * 3 + 1] < level + gap) rub(i, next[i * 3], level, next[i * 3 + 2], 0f, 1f, 0f, gap)
    }
  }

  /** How far point [i] keeps from what is on the side [n] of it along axis [c]: with its outside down it lies on its padding. */
  private fun gap(i: Int, n: Float, c: Int) = GAP + thick(i) + net.pads[i] * max(0f, -facing[i * 3 + c] * n)

  private fun thick(i: Int) = net.thick?.get(i) ?: 0f

  private fun gap(i: Int, x: Float, y: Float, z: Float) =
      GAP + thick(i) + net.pads[i] * max(0f, -(facing[i * 3] * x + facing[i * 3 + 1] * y + facing[i * 3 + 2] * z))

  /** Puts point [i] [gap] off the surface at [px], [py], [pz], which faces [nx], [ny], [nz], and holds it back along it. */
  private fun rub(i: Int, px: Float, py: Float, pz: Float, nx: Float, ny: Float, nz: Float, gap: Float) {
    touching = true
    val k = i * 3
    val deep = gap - ((next[k] - px) * nx + (next[k + 1] - py) * ny + (next[k + 2] - pz) * nz)
    next[k] += nx * deep
    next[k + 1] += ny * deep
    next[k + 2] += nz * deep
    var x = next[k] - at[k]
    var y = next[k + 1] - at[k + 1]
    var z = next[k + 2] - at[k + 2]
    val into = x * nx + y * ny + z * nz
    x -= nx * into
    y -= ny * into
    z -= nz * into
    val along = sqrt(x * x + y * y + z * z)
    val back = if (along < 1e-7f) 1f else min(1f, GRIP * deep.coerceIn(0f, 0.004f) / along)
    next[k] -= x * back
    next[k + 1] -= y * back
    next[k + 2] -= z * back
  }

  private fun lieOn(room: Collider) {
    var lowX = Float.MAX_VALUE
    var lowY = Float.MAX_VALUE
    var lowZ = Float.MAX_VALUE
    var highX = -Float.MAX_VALUE
    var highY = -Float.MAX_VALUE
    var highZ = -Float.MAX_VALUE
    for (i in 0 until count) for (list in 0..1) {
      val from = if (list == 0) at else next
      lowX = min(lowX, from[i * 3]); highX = max(highX, from[i * 3])
      lowY = min(lowY, from[i * 3 + 1]); highY = max(highY, from[i * 3 + 1])
      lowZ = min(lowZ, from[i * 3 + 2]); highZ = max(highZ, from[i * 3 + 2])
    }
    if (highX - lowX > 5f || highY - lowY > 5f || highZ - lowZ > 5f) return
    val edge = 0.06f
    near.gather(room, lowX - edge, lowY - edge, lowZ - edge, highX + edge, highY + edge, highZ + edge)
    if (near.size == 0) return
    for (i in 0 until count) {
      val k = i * 3
      val x = at[k]
      val y = at[k + 1]
      val z = at[k + 2]
      // It never gets through, however fast it is.
      if (near.crossed(x, y, z, next[k], next[k + 1], next[k + 2])) {
        rub(i, near.px, near.py, near.pz, near.nx, near.ny, near.nz, gap(i, near.nx, near.ny, near.nz))
      }
      for (more in 0..1) {
        if (!near.touched(next[k], next[k + 1], next[k + 2], GAP + thick(i) + net.pads[i])) break
        val gap = gap(i, near.nx, near.ny, near.nz)
        if (near.away >= gap) break
        rub(i, near.px, near.py, near.pz, near.nx, near.ny, near.nz, gap)
      }
      // Out of one thing and into another: it stays where it was.
      if (near.crossed(x, y, z, next[k], next[k + 1], next[k + 2])) {
        next[k] = x
        next[k + 1] = y
        next[k + 2] = z
      }
    }
  }

  /** What is stiff and would go through something, to keep its shape, stays where it was: all of it. */
  private fun stayOut() {
    for (part in net.rigid) {
      if (part.none { crosses(it) }) continue
      for (i in part) for (c in 0..2) next[i * 3 + c] = at[i * 3 + c]
    }
  }

  private fun crosses(i: Int) = near.crossed(at[i * 3], at[i * 3 + 1], at[i * 3 + 2], next[i * 3], next[i * 3 + 1], next[i * 3 + 2])

  private fun stayBefore(screen: ScreenPlacement, way: V3) {
    val m = middle()
    val ahead = CinemaLayout.turn(V3(0f, 0f, 1f), screen.yaw, screen.pitch)
    if (screen.hit(m - ahead * 0.1f, m + ahead * 0.8f + way) == null) return
    for (i in 0 until count) {
      val k = i * 3
      val to = V3(next[k], next[k + 1], next[k + 2])
      val met = screen.hit(V3(at[k], at[k + 1], at[k + 2]) - ahead * 0.02f, to + ahead * 0.02f) ?: continue
      rub(i, met.point.x, met.point.y, met.point.z, met.normal.x, met.normal.y, met.normal.z, 0.025f)
    }
  }

  // ---- How it looks ----

  private fun face() {
    val beside = net.beside
    for (i in 0 until count) {
      val k = i * 3
      val l = beside[i * 4] * 3
      val r = beside[i * 4 + 1] * 3
      val d = beside[i * 4 + 2] * 3
      val u = beside[i * 4 + 3] * 3
      unit(right, k, at[r] - at[l], at[r + 1] - at[l + 1], at[r + 2] - at[l + 2])
      unit(up, k, at[u] - at[d], at[u + 1] - at[d + 1], at[u + 2] - at[d + 2])
      unit(
          facing, k,
          up[k + 1] * right[k + 2] - up[k + 2] * right[k + 1],
          up[k + 2] * right[k] - up[k] * right[k + 2],
          up[k] * right[k + 1] - up[k + 1] * right[k])
    }
  }

  private fun unit(to: FloatArray, k: Int, x: Float, y: Float, z: Float) {
    val d = sqrt(x * x + y * y + z * z)
    if (d < 1e-9f) return // As it was.
    to[k] = x / d
    to[k + 1] = y / d
    to[k + 2] = z / d
  }

  /** Brings [mesh] up to date, for drawing at [from]. */
  fun shape(from: V3) {
    if (!stale && from.x == origin.x && from.y == origin.y && from.z == origin.z) return
    stale = false
    origin = from
    version++
    face()
    val model = net.model
    val positions = mesh.positions
    val normals = mesh.normals
    for (i in 0 until model.vertexCount) {
      var x = -from.x
      var y = -from.y
      var z = -from.z
      var nx = 0f
      var ny = 0f
      var nz = 0f
      val out = net.out[i]
      val a = model.normals[i * 3]
      val b = model.normals[i * 3 + 1]
      val c = model.normals[i * 3 + 2]
      for (q in i * 4 until i * 4 + 4) {
        val share = net.shares[q]
        val k = net.points[q] * 3
        x += share * (at[k] + facing[k] * out)
        y += share * (at[k + 1] + facing[k + 1] * out)
        z += share * (at[k + 2] + facing[k + 2] * out)
        nx += share * (right[k] * a + facing[k] * b + up[k] * c)
        ny += share * (right[k + 1] * a + facing[k + 1] * b + up[k + 1] * c)
        nz += share * (right[k + 2] * a + facing[k + 2] * b + up[k + 2] * c)
      }
      positions[i * 3] = x
      positions[i * 3 + 1] = y
      positions[i * 3 + 2] = z
      unit(normals, i * 3, nx, ny, nz)
    }
  }

  /** How far the longest thread is stretched, against its length: for the tests. */
  fun stretched(): Float {
    var most = 0f
    for (t in net.stiff.indices) if (net.stiff[t] == 1f) {
      val a = net.ends[t * 2] * 3
      val b = net.ends[t * 2 + 1] * 3
      val d = V3(at[a] - at[b], at[a + 1] - at[b + 1], at[a + 2] - at[b + 2]).length()
      most = max(most, d / net.long[t])
    }
    return most
  }

  /** Where all its points are: for the tests. */
  fun points() = List(count) { V3(at[it * 3], at[it * 3 + 1], at[it * 3 + 2]) }

  companion object {
    /** How far apart its points are, in metres, how far they keep from things, and from each other in a fold. */
    private const val CELL = 0.034f
    private const val GAP = 0.006f
    private const val THICK = 0.014f
    /** What stands out further than this is padded. */
    private const val PADDED = 0.012f
    private const val ROUNDS = 18
    private const val AIR = 3f
    /** How well it stays on a slope. */
    private const val GRIP = 0.65f
    private const val FASTEST = 40f

    private val nets = java.util.concurrent.ConcurrentHashMap<Snack, Net>()
    private val hung = java.util.concurrent.ConcurrentHashMap<Snack, Mesh3>()

    /** [kind] as it hangs from a hand that holds still, round that hand. */
    fun hanging(kind: Snack): Mesh3 =
        hung.getOrPut(kind) {
          val cloth = Cloth(kind, 0)
          val hand = V3(0f, 0f, 0f)
          cloth.hang(hand, 0f)
          repeat(150) { cloth.step(1 / 72f, Motion.of(kind), hand, null, null, null) }
          cloth.shape(hand)
          cloth.mesh
        }
  }
}

/** The triangles of a room round one thing, ready to be asked about many times. */
class Near {
  private var found = IntArray(64)
  private var data = FloatArray(0)
  var size = 0
    private set

  /** What [crossed] and [touched] found: where, which way the surface faces, and how far off. */
  var px = 0f
    private set
  var py = 0f
    private set
  var pz = 0f
    private set
  var nx = 0f
    private set
  var ny = 0f
    private set
  var nz = 0f
    private set
  var away = 0f
    private set

  fun gather(room: Collider, lowX: Float, lowY: Float, lowZ: Float, highX: Float, highY: Float, highZ: Float) {
    var n = 0
    room.within(lowX, lowY, lowZ, highX, highY, highZ) { t ->
      if (n == found.size) found = found.copyOf(n * 2)
      found[n++] = t
    }
    // One in several cells comes more than once.
    java.util.Arrays.sort(found, 0, n)
    if (data.size < n * WIDE) data = FloatArray(n * WIDE * 3 / 2)
    size = 0
    for (i in 0 until n) if (i == 0 || found[i] != found[i - 1]) if (room.write(found[i], data, size * WIDE)) size++
  }

  /** The first triangle on the way from the first place to the second. */
  fun crossed(x: Float, y: Float, z: Float, tx: Float, ty: Float, tz: Float): Boolean {
    val wx = tx - x
    val wy = ty - y
    val wz = tz - z
    var best = 1f
    var met = -1
    for (i in 0 until size) {
      val k = i * WIDE
      // Which side each end is on.
      val nx = data[k + 9]
      val ny = data[k + 10]
      val nz = data[k + 11]
      val a = (x - data[k]) * nx + (y - data[k + 1]) * ny + (z - data[k + 2]) * nz
      val b = a + wx * nx + wy * ny + wz * nz
      if (a > 0 == b > 0) continue
      val along = a / (a - b)
      if (!(along < best)) continue
      if (!inside(k, x + wx * along, y + wy * along, z + wz * along)) continue
      best = along
      met = k
    }
    if (met < 0) return false
    px = x + wx * best
    py = y + wy * best
    pz = z + wz * best
    val side = if (wx * data[met + 9] + wy * data[met + 10] + wz * data[met + 11] > 0) -1f else 1f
    nx = data[met + 9] * side
    ny = data[met + 10] * side
    nz = data[met + 11] * side
    return true
  }

  /** The nearest surface less than [radius] away. */
  fun touched(x: Float, y: Float, z: Float, radius: Float): Boolean {
    var best = radius
    var met = false
    for (i in 0 until size) {
      val k = i * WIDE
      val off = (x - data[k]) * data[k + 9] + (y - data[k + 1]) * data[k + 10] + (z - data[k + 2]) * data[k + 11]
      if (off >= best || off <= -best) continue
      if (x < data[k + 12] - best || x > data[k + 15] + best || y < data[k + 13] - best || y > data[k + 16] + best ||
          z < data[k + 14] - best || z > data[k + 17] + best) continue
      val fx = x - data[k + 9] * off
      val fy = y - data[k + 10] * off
      val fz = z - data[k + 11] * off
      if (inside(k, fx, fy, fz)) {
        best = abs(off)
        met = true
        val side = if (off < 0) -1f else 1f
        px = fx; py = fy; pz = fz
        nx = data[k + 9] * side; ny = data[k + 10] * side; nz = data[k + 11] * side
        continue
      }
      for (edge in 0..2) {
        // From corner a along ab, from a along ac, and from b to c.
        val sx = data[k] + if (edge == 2) data[k + 3] else 0f
        val sy = data[k + 1] + if (edge == 2) data[k + 4] else 0f
        val sz = data[k + 2] + if (edge == 2) data[k + 5] else 0f
        val ex = if (edge == 0) data[k + 3] else if (edge == 1) data[k + 6] else data[k + 6] - data[k + 3]
        val ey = if (edge == 0) data[k + 4] else if (edge == 1) data[k + 7] else data[k + 7] - data[k + 4]
        val ez = if (edge == 0) data[k + 5] else if (edge == 1) data[k + 8] else data[k + 8] - data[k + 5]
        val t = (((x - sx) * ex + (y - sy) * ey + (z - sz) * ez) / max(ex * ex + ey * ey + ez * ez, 1e-12f)).coerceIn(0f, 1f)
        val qx = sx + ex * t
        val qy = sy + ey * t
        val qz = sz + ez * t
        val dx = x - qx
        val dy = y - qy
        val dz = z - qz
        val d = sqrt(dx * dx + dy * dy + dz * dz)
        if (d >= best || d < 1e-6f) continue
        best = d
        met = true
        px = qx; py = qy; pz = qz
        nx = dx / d; ny = dy / d; nz = dz / d
      }
    }
    away = best
    return met
  }

  /** Whether a place in the plane of the triangle at [k] is in it. */
  private fun inside(k: Int, x: Float, y: Float, z: Float): Boolean {
    val rx = x - data[k]
    val ry = y - data[k + 1]
    val rz = z - data[k + 2]
    val abx = data[k + 3]
    val aby = data[k + 4]
    val abz = data[k + 5]
    val acx = data[k + 6]
    val acy = data[k + 7]
    val acz = data[k + 8]
    val bb = abx * abx + aby * aby + abz * abz
    val bc = abx * acx + aby * acy + abz * acz
    val cc = acx * acx + acy * acy + acz * acz
    val rb = rx * abx + ry * aby + rz * abz
    val rc = rx * acx + ry * acy + rz * acz
    val whole = bb * cc - bc * bc
    val u = cc * rb - bc * rc
    val v = bb * rc - bc * rb
    val edge = -1e-5f * whole
    return u >= edge && v >= edge && u + v <= whole - edge
  }

  companion object {
    /** Numbers for each triangle: a corner, the ways to the other two, how it faces, and its lowest and highest. */
    const val WIDE = 18
  }
}
