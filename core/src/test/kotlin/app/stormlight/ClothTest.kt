package app.stormlight

import app.stormlight.cinema.CinemaLayout
import app.stormlight.cinema.CinemaSettings
import app.stormlight.cinema.Cloth
import app.stormlight.cinema.Collider
import app.stormlight.cinema.Environment
import app.stormlight.cinema.Figure
import app.stormlight.cinema.Hand
import app.stormlight.cinema.Mesh3
import app.stormlight.cinema.Shown
import app.stormlight.cinema.Snack
import app.stormlight.cinema.Snacks
import app.stormlight.cinema.Thrown
import app.stormlight.cinema.V3
import app.stormlight.cinema.scenery
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Clothing from the Items menu: it hangs, folds and drapes, and neither stretches nor goes through things. */
class ClothTest {
  private val frame = 1 / 72f
  private val kinds = listOf(Snack.Bra, Snack.Panties)

  /** A floor at 0 and, across it, the top of a seat's back: 10 cm thick and 80 cm high. */
  private fun seat(): Collider {
    val points = ArrayList<Float>()
    val order = ArrayList<Int>()
    fun quad(a: V3, b: V3, c: V3, d: V3) {
      val first = points.size / 3
      for (p in listOf(a, b, c, d)) points += listOf(p.x, p.y, p.z)
      order += listOf(0, 1, 2, 0, 2, 3).map { it + first }
    }
    quad(V3(-9f, 0f, -9f), V3(9f, 0f, -9f), V3(9f, 0f, 9f), V3(-9f, 0f, 9f))
    val (l, h) = -0.05f to 0.05f
    quad(V3(-1f, 0f, l), V3(1f, 0f, l), V3(1f, 0.8f, l), V3(-1f, 0.8f, l))
    quad(V3(-1f, 0f, h), V3(1f, 0f, h), V3(1f, 0.8f, h), V3(-1f, 0.8f, h))
    quad(V3(-1f, 0.8f, l), V3(1f, 0.8f, l), V3(1f, 0.8f, h), V3(-1f, 0.8f, h))
    val n = points.size / 3
    return Collider(Mesh3(points.toFloatArray(), FloatArray(n * 3), FloatArray(n * 2), IntArray(n), order.toIntArray()))
  }

  private fun Snacks.cloth(): Cloth? = shown().firstNotNullOfOrNull { it.cloth }

  private fun Snacks.run(seconds: Float, hands: List<Hand> = emptyList(), each: () -> Unit = {}) =
      repeat((seconds * 72).toInt()) {
        step(hands, frame)
        each()
      }

  /** How far apart its corners are, as seen with it held still in the middle: its shape, whichever way it is turned. */
  private fun shape(cloth: Cloth) = cloth.points().let { p -> List(p.size) { (p[it] - p[0]).length() } }

  private fun unlike(a: List<Float>, b: List<Float>) = a.indices.maxOf { abs(a[it] - b[it]) }

  @Test
  fun itHangsFromTheHandAndSwingsAfterIt() {
    for (kind in kinds) {
      val snacks = Snacks().also { it.collider = seat(); it.look = V3(0f, 0f, 1f) }
      var at = V3(0f, 1.6f, -2f)
      fun hands() = listOf(Hand(0, at, false, bare = true, tracked = true))
      snacks.give(kind, hands()[0])
      snacks.run(2f, hands())
      val still = snacks.cloth()!!
      assertTrue("$kind", still.points().minOf { it.y } < at.y - 0.12f)
      assertTrue("$kind", still.points().minOf { (it - at).length() } < 0.03f)
      assertTrue("$kind is above the hand", still.points().maxOf { it.y } < at.y + 0.06f)
      // To the side, quickly: what hangs lags behind.
      var behind = 0f
      repeat(20) {
        at = V3(at.x + 0.03f, at.y, at.z)
        snacks.step(hands(), frame)
        behind = maxOf(behind, at.x - snacks.cloth()!!.middle().x)
      }
      assertTrue("$kind only $behind", behind > 0.05f)
    }
  }

  @Test
  fun itFoldsInTheAirAndIsNeverStretched() {
    var air = 0f
    var lying = 0f
    // (Each starts out turned another way.)
    for (kind in kinds) repeat(25) {
      val snacks = Snacks().also { it.collider = seat() }
      snacks.launch(listOf(Thrown(kind, V3(0f, 1.5f, -6f), V3(0f, 4f, 6f))))
      val flat = shape(snacks.cloth()!!)
      var folded = 0f
      snacks.run(5f) {
        val cloth = snacks.cloth()!!
        if (!cloth.touching) {
          air = maxOf(air, cloth.stretched())
          folded = maxOf(folded, unlike(flat, shape(cloth)))
        }
      }
      // (For a moment, as it lands, a thread may give more.)
      lying = maxOf(lying, snacks.cloth()!!.stretched())
      assertTrue("$kind folds $folded", folded > 0.03f)
      assertTrue("$kind flew", snacks.cloth()!!.middle().z > -3f)
    }
    println("cloth: stretched $air in the air and $lying lying")
    assertTrue("stretched $air in the air", air < 1.35f)
    assertTrue("stretched $lying lying", lying < 1.35f) // One thread of all, by a centimetre.
  }

  @Test
  fun itDrapesOverTheBackOfASeat() {
    for (kind in kinds) {
      val snacks = Snacks().also { it.collider = seat() }
      snacks.launch(listOf(Thrown(kind, V3(0f, 1.1f, 0f), V3(0f, 0f, 0f))))
      snacks.run(6f)
      val points = snacks.cloth()!!.points()
      assertTrue("$kind lies on top", points.maxOf { it.y } in 0.8f..0.9f)
      assertTrue("$kind hangs down to ${points.minOf { it.y }}", points.minOf { it.y } < 0.77f)
      for (p in points) assertFalse("$kind is in it at ${p.x} ${p.y} ${p.z}", p.y < 0.799f && abs(p.z) < 0.049f)
      // Lying there it costs nothing.
      val before = snacks.figures()
      snacks.run(0.2f)
      assertSame(before, snacks.figures())
    }
  }

  @Test
  fun itComesToLieOnSomethingInEveryPlace() {
    for (place in Environment.entries) {
      val settings = CinemaSettings(environment = place)
      val room = scenery(place)?.let(::Collider)
      val floor = CinemaLayout.floor(settings).y
      val eye = CinemaLayout.floor(settings) + V3(0f, CinemaLayout.eyeHeight(settings), 0f)
      for (kind in kinds) {
        val snacks = Snacks()
        snacks.arrange(settings, true, room, null)
        snacks.launch(List(2) { Thrown(kind, eye + V3(0.2f * it, 0f, 0.3f), V3(it - 0.5f, 2f, 4f)) })
        var last = snacks.shown().mapNotNull { it.cloth }.map { it.points() }
        snacks.run(9f) {
          val now = snacks.shown().mapNotNull { it.cloth }.map { it.points() }
          if (now.size == last.size && room != null) for (i in now.indices) for (k in now[i].indices) {
            // (Too short a way to matter is as good as none.)
            if ((now[i][k] - last[i][k]).length() > 1e-4f) assertTrue("$place: $kind went through", room.hit(last[i][k], now[i][k]) == null)
          }
          last = now
        }
        val before = snacks.figures()
        assertEquals("$place", 2, snacks.shown().count { it.cloth != null })
        snacks.run(0.2f)
        assertSame("$place: $kind still moves", before, snacks.figures())
        if (room == null) for (p in last.flatten()) assertTrue("$place", p.y > floor)
      }
    }
  }

  @Test
  fun aThrowGoesWhereItIsAimed() {
    for (kind in kinds) for (target in listOf(V3(0f, 0.9f, 3f), V3(1f, 2f, 7f), V3(-3f, 3f, 14f))) {
      val snacks = Snacks().also { it.floor = -50f }
      val from = V3(0f, 1.2f, 0f)
      snacks.launch(listOf(Thrown(kind, from, Snacks.lob(kind, from, target))))
      var near = Float.MAX_VALUE
      snacks.run(3f) { near = minOf(near, (snacks.cloth()!!.middle() - target).length()) }
      assertTrue("$kind passes $near from ${target.x} ${target.y} ${target.z}", near < 0.45f)
    }
  }

  @Test
  fun aHitPicksItUpAgain() {
    for (kind in kinds) {
      val snacks = Snacks().also { it.collider = seat() }
      snacks.launch(listOf(Thrown(kind, V3(0f, 1.1f, 0f), V3(0f, 0f, 0f))))
      snacks.run(5f)
      val at = snacks.shown().first { it.kind == kind }.at
      assertTrue(snacks.tap(at + V3(0f, 0.4f, -2f), V3(0f, -0.2f, 1f).normalized()))
      var top = 0f
      snacks.run(1f) { top = maxOf(top, snacks.cloth()!!.middle().y) }
      assertTrue("$kind only to $top", top > at.y + 0.5f)
    }
  }

  @Test
  fun eachIsDrawnFromItsOwnMeshWhichKeepsItsArrays() {
    val snacks = Snacks().also { it.collider = seat() }
    snacks.launch(List(3) { Thrown(Snack.Panties, V3(it * 1f - 1f, 1.5f, 2f), V3(0f, 1f, 0f)) })
    val first = snacks.figures()
    assertEquals(3, first.map { it.name }.toSet().size)
    snacks.run(0.1f)
    val next = snacks.figures()
    for (i in 0..2) {
      assertSame(first[i].mesh, next[i].mesh)
      assertNotEquals(first[i].version, next[i].version)
      assertFalse(first[i].same(next[i]))
      assertTrue(next[i].mesh.positions.all { it.isFinite() } && next[i].mesh.normals.all { it.isFinite() })
    }
    // Spread flat it is just the model.
    val model = Figure.of(Shown(Snack.Bra, V3(0f, 0f, 0f), 0f, 0f, 0f)).mesh
    val flat = Cloth(Snack.Bra, 0).also {
      it.spread(V3(0f, 0f, 0f), V3(1f, 0f, 0f), V3(0f, 0f, 1f))
      it.shape(V3(0f, 0f, 0f))
    }.mesh
    val low = -Snack.Bra.radius
    for (i in 0 until model.vertexCount * 3) assertEquals(model.positions[i], flat.positions[i] + if (i % 3 == 1) low else 0f, 0.004f)
  }

  // ---- Cuffs: two stiff rings on a chain ----

  private val round = 12
  private val ring = round + 2
  private fun List<V3>.middle(which: Int) = subList(which * ring, which * ring + round).reduce { a, b -> a + b } * (1f / round)

  /** Both rings are still round, and no further apart than their chain lets them be. */
  private fun whole(cloth: Cloth, where: String) {
    val p = cloth.points()
    for (which in 0..1) {
      val middle = p.middle(which)
      for (k in 0 until round) assertEquals("$where: ring $which is bent", 0.05f, (p[which * ring + k] - middle).length(), 0.006f)
    }
    val chain = (p[0] - p[ring + round / 2]).length()
    assertTrue("$where: the chain is $chain long", chain < 0.125f)
  }

  @Test
  fun cuffsHangOneBelowTheOtherAndSwing() {
    val snacks = Snacks().also { it.collider = seat(); it.look = V3(0f, 0f, 1f) }
    var at = V3(0f, 1.6f, -2f)
    fun hands() = listOf(Hand(0, at, false, bare = true, tracked = true))
    snacks.give(Snack.PinkCuffs, hands()[0])
    snacks.run(2f, hands()) { whole(snacks.cloth()!!, "held") }
    val still = snacks.cloth()!!.points()
    val (free, held) = still.middle(0) to still.middle(1)
    assertTrue("held at ${(still[ring] - at).length()}", (still[ring] - at).length() < 0.02f)
    assertTrue("one is ${held.y - free.y} below the other", held.y - free.y in 0.18f..0.23f)
    assertTrue("straight down", V3(free.x - at.x, 0f, free.z - at.z).length() < 0.03f)
    // Pulled to the side it lags behind; stopped, it swings past the hand and back, less each time, until it hangs still.
    var behind = 0f
    repeat(20) {
      at = V3(at.x + 0.025f, at.y, at.z)
      snacks.step(hands(), frame)
      behind = maxOf(behind, at.x - snacks.cloth()!!.points().middle(0).x)
      whole(snacks.cloth()!!, "pulled")
    }
    assertTrue("only $behind behind", behind > 0.06f)
    val way = ArrayList<Float>()
    snacks.run(12f, hands()) {
      way += snacks.cloth()!!.points().middle(0).x - at.x
      whole(snacks.cloth()!!, "swinging")
    }
    println("cuffs: $behind behind, then up to ${way.max()} past, ${way.takeLast(72).maxOf(::abs)} at last")
    assertTrue("past the hand by ${way.max()}", way.max() > 0.05f)
    val turns = (1 until way.size).count { way[it] > 0 != way[it - 1] > 0 }
    assertTrue("$turns times past the middle", turns >= 3)
    assertTrue("still swings", way.takeLast(72).maxOf(::abs) < 0.02f)
  }

  @Test
  fun thrownCuffsStayWholeAndLieOnThings() {
    var most = 0f
    repeat(12) { round ->
      val snacks = Snacks().also { it.collider = seat() }
      snacks.launch(listOf(Thrown(Snack.PinkCuffs, V3(round * 0.1f - 0.6f, 1.5f, -4f), V3(0f, 3f, 3f + round * 0.3f))))
      snacks.run(7f) {
        whole(snacks.cloth()!!, "thrown $round")
        for (p in snacks.cloth()!!.points()) assertTrue("through the floor", p.y > -0.001f)
      }
      most = maxOf(most, snacks.cloth()!!.points().maxOf { it.y })
      val before = snacks.figures()
      snacks.run(0.2f)
      assertSame("it still moves", before, snacks.figures())
      val mesh = snacks.cloth()!!.mesh
      assertTrue(mesh.positions.all(Float::isFinite) && mesh.normals.all(Float::isFinite))
    }
    println("cuffs: lie up to $most high")
  }

  @Test
  fun cuffsHangOverTheBackOfASeat() {
    val snacks = Snacks().also { it.collider = seat() }
    val cuffs = Cloth(Snack.PinkCuffs, 0)
    cuffs.spread(V3(0f, 0.83f, 0f), V3(0f, 0f, 1f), V3(1f, 0f, 0f))
    repeat(300) { cuffs.step(frame, app.stormlight.cinema.Motion.of(Snack.PinkCuffs), null, snacks.collider, null, null) }
    whole(cuffs, "over the seat")
    val p = cuffs.points()
    // One to each side of it, or both on one side: either way outside it, and not in the air.
    for (q in p) assertFalse("in it at ${q.x} ${q.y} ${q.z}", q.y < 0.799f && q.y > 0f && abs(q.z) < 0.049f)
    println("cuffs: over the seat at ${p.middle(0).y} and ${p.middle(1).y}")
    assertTrue(p.minOf { it.y } < 0.8f)
  }

  @Test
  fun cuffsComeToLieInEveryPlace() {
    for (place in Environment.entries) {
      val settings = CinemaSettings(environment = place)
      val room = scenery(place)?.let(::Collider)
      val eye = CinemaLayout.floor(settings) + V3(0f, CinemaLayout.eyeHeight(settings), 0f)
      val snacks = Snacks()
      snacks.arrange(settings, true, room, null)
      snacks.launch(List(2) { Thrown(Snack.PinkCuffs, eye + V3(0.2f * it, 0f, 0.3f), V3(it - 0.5f, 2f, 4f)) })
      var last = snacks.shown().mapNotNull { it.cloth }.map { it.points() }
      snacks.run(9f) {
        val now = snacks.shown().mapNotNull { it.cloth }.map { it.points() }
        if (now.size == last.size && room != null) for (i in now.indices) for (k in now[i].indices) {
          if ((now[i][k] - last[i][k]).length() > 1e-4f) assertTrue("$place: went through", room.hit(last[i][k], now[i][k]) == null)
        }
        last = now
      }
      assertEquals("$place", 2, snacks.shown().count { it.cloth != null })
      snacks.shown().mapNotNull { it.cloth }.forEach { whole(it, "$place") }
      val before = snacks.figures()
      snacks.run(0.2f)
      assertSame("$place: still moves", before, snacks.figures())
    }
  }

  @Test
  fun flatCuffsAreJustTheirModelAndAFriendsHang() {
    val model = Figure.of(Shown(Snack.PinkCuffs, V3(0f, 0f, 0f), 0f, 0f, 0f)).mesh
    assertTrue("${model.vertexCount}", model.vertexCount <= 720)
    val flat = Cloth(Snack.PinkCuffs, 0).also {
      it.spread(V3(0f, 0f, 0f), V3(1f, 0f, 0f), V3(0f, 0f, 1f))
      it.shape(V3(0f, 0f, 0f))
    }.mesh
    for (i in model.positions.indices) assertEquals("$i", model.positions[i], flat.positions[i], 0.001f)
    val hung = Cloth.hanging(Snack.PinkCuffs).positions
    val high = hung.indices.filter { it % 3 == 1 }
    assertTrue(high.minOf { hung[it] } < -0.27f && high.maxOf { hung[it] } < 0.04f)
  }

  @Test
  fun aFewAtOnceAreQuickToWorkOut() {
    val room = Collider(scenery(Environment.Theatre)!!)
    var spent = 0L
    var frames = 0
    repeat(6) { round ->
      val snacks = Snacks().also { it.collider = room }
      snacks.launch(List(4) { Thrown((kinds + Snack.PinkCuffs)[it % 3], V3(it - 1.5f, 0.8f, 1f), V3(0f, 2f, 5f)) })
      snacks.run(2f) {
        val start = System.nanoTime()
        snacks.figures()
        snacks.step(emptyList(), frame)
        if (round > 2) {
          spent += System.nanoTime() - start
          frames++
        }
      }
    }
    val each = spent / 1e6 / frames
    println("cloth: four at once take %.3f ms a frame".format(each))
    assertTrue("$each ms", each < 6)
  }
}
