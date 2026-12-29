package app.stormlight

import app.stormlight.cinema.CinemaLayout
import app.stormlight.cinema.CinemaSettings
import app.stormlight.cinema.DeepSea
import app.stormlight.cinema.DeepSeaCity
import app.stormlight.cinema.Environment
import app.stormlight.cinema.Sea
import app.stormlight.cinema.SeaLife
import app.stormlight.cinema.SeaRoutes
import app.stormlight.cinema.Snacks
import app.stormlight.cinema.Surface
import app.stormlight.cinema.V3
import app.stormlight.cinema.Water.Kind
import app.stormlight.cinema.scenery
import app.stormlight.cinema.wrap
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepSeaTest {
  private val scene by lazy { scenery(Environment.DeepSea)!! }
  private val water by lazy { checkNotNull(scene.water) }
  private val shader by lazy { File("../quest/src/shaders/sea.glsl").readText() }

  /** How far along from [from] to [to] the first surface is, from 0 to 1, or null. */
  private fun firstAlong(from: V3, to: V3): Float? {
    val mesh = scene.mesh
    val way = to - from
    fun corner(i: Int) = mesh.indices[i].let { V3(mesh.positions[it * 3], mesh.positions[it * 3 + 1], mesh.positions[it * 3 + 2]) }
    var best: Float? = null
    for (t in mesh.indices.indices step 3) {
      val a = corner(t)
      val ab = corner(t + 1) - a
      val ac = corner(t + 2) - a
      val p = way.cross(ac)
      val det = ab.dot(p)
      if (abs(det) < 1e-9f) continue
      val s = from - a
      val u = s.dot(p) / det
      val q = s.cross(ab)
      val v = way.dot(q) / det
      val along = ac.dot(q) / det
      if (u >= 0 && v >= 0 && u + v <= 1 && along in 0f..1f && along < (best ?: 2f)) best = along
    }
    return best
  }

  @Test
  fun everyChairSeesTheWholePicture() {
    for (chair in DeepSea.chairs.indices) for (aspect in listOf(1.33f, 1.78f, 2.39f)) {
      val settings = CinemaSettings(Environment.DeepSea, chair = chair, screenScale = CinemaLayout.MAX_SCALE)
      val eye = CinemaLayout.floor(settings) + V3(0f, 1.15f, 0f)
      val screen = CinemaLayout.screen(settings, aspect)
      for (u in listOf(-0.49f, 0f, 0.49f)) for (v in listOf(-0.49f, 0.49f)) {
        val at = screen.wrap(u * screen.width, screen.y + v * screen.height, 0.02f)
        assertEquals("chair $chair, shape $aspect, at $u $v", null, firstAlong(eye, at))
      }
    }
  }

  @Test
  fun snacksStandOnTheArms() {
    for (chair in DeepSea.chairs.indices) {
      val (bowl, tub) = Snacks.tray(CinemaSettings(Environment.DeepSea, chair = chair))!!
      for ((name, at) in listOf("bowl" to bowl.at, "tub" to tub.at)) {
        val gap = firstAlong(at + V3(0f, 0.3f, 0f), at - V3(0f, 0.2f, 0f))?.let { it * 0.5f - 0.3f }
        assertTrue("chair $chair: the $name is $gap m over what is below it", gap != null && gap in -0.012f..0.025f)
      }
    }
  }

  @Test
  fun everyWayThingsFaceIsOneLong() {
    for ((name, mesh) in listOf("room" to scene.mesh) + water.parts.map { it.kind.name to it.mesh }) {
      for (i in 0 until mesh.vertexCount) {
        val n = V3(mesh.normals[i * 3], mesh.normals[i * 3 + 1], mesh.normals[i * 3 + 2])
        assertTrue("$name, corner $i: $n", n.length() in 0.98f..1.02f)
      }
    }
  }

  /** The app follows fish to test them with numbers of its own, which have to be the shader's. */
  @Test
  fun theShaderHasTheSameNumbers() {
    fun constant(name: String) = Regex("const \\w+ $name = ([-0-9.]+);").find(shader)!!.groupValues[1].toFloat()
    assertEquals(Sea.TIDE.toFloat(), constant("TIDE"))
    for (part in Sea.Part.entries.drop(1)) assertEquals("$part", part.ordinal.toFloat(), constant(part.name.uppercase()))
    val table = shader.substringAfter("vec4[ROUTES * 4](").substringBefore(");")
    val numbers = Regex("-?\\d+\\.\\d+").findAll(table).map { it.value.toFloat() }.toList()
    assertEquals(SeaRoutes.all.flatMap { it.numbers }, numbers)
    assertEquals(SeaRoutes.all.size.toFloat(), constant("ROUTES"))
    assertEquals(SeaRoutes.all.size, SeaLife.many.size)
  }

  /** For a whole tide, after which it all begins again. */
  @Test
  fun nothingSwimsThroughATowerTheGroundOrTheGlass() {
    water // Towers are known once they are built.
    val wrong = ArrayList<String>()
    for ((index, route) in SeaRoutes.all.withIndex()) {
      // From its middle to the furthest of it: the wings of a ray are wider than it is long.
      val jelly = index >= SeaLife.JELLIES
      // The whale goes round its towers, so it's its flippers that come near them.
      val reach =
          if (jelly) 0.5f
          else route.length * (if (route.style == SeaRoutes.RAY) 0.72f else if (route.style == SeaRoutes.WHALE) 0.3f else 0.6f)
      val below = if (jelly) 1.6f else if (route.style == SeaRoutes.WHALE) 2.2f else route.length * 0.3f
      val seeds = SeaLife.seeds(index)
      var tower = 99f
      var ground = 99f
      var glass = 99f
      var fastest = 0f
      for (seed in seeds.step(maxOf(1, seeds.count() / 12))) for (step in 0 until 2400) {
        val time = step * 3f + 0.37f
        val at = SeaRoutes.at(index, seed, time)
        tower = minOf(tower, DeepSeaCity.clearOf(at) - reach)
        ground = minOf(ground, at.y - below - DeepSeaCity.floor(at.x, at.z))
        glass = minOf(glass, DeepSea.outside(at) - reach)
        if (step % 7 == 0) fastest = maxOf(fastest, SeaRoutes.speed(index, seed, time))
      }
      println("route $index: tower %.2f ground %.2f glass %.2f fastest %.2f".format(tower, ground, glass, fastest))
      if (tower < 0.3f || ground < 0.2f || glass < 0.5f) wrong += "route $index: tower $tower, ground $ground, glass $glass"
      if (fastest > 1.6f) wrong += "route $index goes $fastest m/s"
    }
    assertEquals("", wrong.joinToString("\n"))
  }

  /** Nor does anything large swim through a jellyfish, or a ray through a school of fish. */
  @Test
  fun largeOnesKeepOutOfTheOthers() {
    val times = List(4800) { it * 1.5f + 0.2f }
    fun ways(index: Int) = SeaLife.seeds(index).map { seed -> seed to times.map { SeaRoutes.at(index, seed, it) } }
    val jellies = (SeaLife.JELLIES until SeaRoutes.all.size).flatMap(::ways)
    val schools = SeaRoutes.all.indices.filter { SeaLife.many[it] > 10 }.flatMap(::ways)
    val wrong = ArrayList<String>()
    for ((index, route) in SeaRoutes.all.withIndex()) {
      if (index >= SeaLife.JELLIES || SeaLife.many[index] > 10) continue
      for ((seed, way) in ways(index)) {
        val scale = if (SeaLife.many[index] == 1) 1f else 0.80f + 0.36f * SeaRoutes.own(seed, 3)
        val reach = route.length * scale * if (route.style == SeaRoutes.RAY) 0.68f else 0.55f
        for ((other, its) in jellies) {
          val size = 0.65f + 0.7f * SeaRoutes.own(other, 3)
          val clear = way.indices.minOf { i ->
            val off = way[i] - its[i]
            // It hangs from its bell: 0.36 m above its middle, 1.15 m below, and 0.36 m round.
            val beside = maxOf(V3(off.x, 0f, off.z).length() - 0.36f * size, 0f)
            val over = maxOf(off.y - 0.36f * size, -1.15f * size - off.y, 0f)
            V3(beside, over, 0f).length()
          } - reach
          if (clear < 0.2f) wrong += "creature $seed and jellyfish $other: $clear"
        }
        if (route.style == SeaRoutes.RAY) for ((other, its) in schools) {
          val clear = way.indices.minOf { (way[it] - its[it]).length() } - reach
          if (clear < 0.2f) wrong += "ray $seed and fish $other: $clear"
        }
      }
    }
    assertEquals("", wrong.joinToString("\n"))
  }

  /** Two surfaces that face the same way a hair apart flicker, and the further off they are the wider that hair is. */
  @Test
  fun nothingLiesJustOverSomethingElse() {
    val found = java.util.TreeSet<String>()
    val still = water.parts.filter { it.kind == Kind.Windows || it.kind == Kind.Plain || it.kind == Kind.Floor }.map { it.mesh }
    for ((name, mesh, hair) in listOf(Triple("room", scene.mesh, 0.012f), Triple("city", still.reduce { a, b -> a.joined(b) }, 0.03f))) {
      class Face(val a: V3, val b: V3, val c: V3, val way: V3, val kind: Int)
      fun of(from: FloatArray, i: Int) = V3(from[i * 3], from[i * 3 + 1], from[i * 3 + 2])
      val faces = (mesh.indices.indices step 3).mapNotNull { t ->
        val (i, j, k) = List(3) { mesh.indices[t + it] }
        val (a, b, c) = Triple(of(mesh.positions, i), of(mesh.positions, j), of(mesh.positions, k))
        val n = (b - a).cross(c - a)
        val facing = of(mesh.normals, i) + of(mesh.normals, j) + of(mesh.normals, k)
        if (n.length() < 0.002f) null // A bar or a rim, which sits in what it is fixed to.
        else Face(a, b, c, n.normalized().let { if (it.dot(facing) < 0) it * -1f else it }, when {
          name == "room" -> mesh.uvs[i * 2].toInt()
          mesh.colors[i] ushr 24 == Sea.Part.Windows.ordinal -> t // No two walls have the same windows.
          else -> -1 // Rocks, coral and metal lie in each other, and are too alike for it to show.
        })
      }
      fun cell(v: Float) = kotlin.math.floor(v / 1.5f).toInt()
      val cells = HashMap<Triple<Int, Int, Int>, ArrayList<Face>>()
      for (f in faces) {
        fun span(of: (V3) -> Float) = listOf(of(f.a), of(f.b), of(f.c)).let { cell(it.min() - 0.04f)..cell(it.max() + 0.04f) }
        for (x in span { it.x }) for (y in span { it.y }) for (z in span { it.z }) cells.getOrPut(Triple(x, y, z)) { ArrayList() } += f
      }
      for (f in faces) for (p in listOf((f.a + f.b + f.c) * (1 / 3f), (f.a * 4f + f.b + f.c) * (1 / 6f), (f.a + f.b * 4f + f.c) * (1 / 6f))) {
        for (o in cells[Triple(cell(p.x), cell(p.y), cell(p.z))].orEmpty()) {
          // (Where things of one colour are joined, neither can show through the other.)
          if (o === f || o.kind == f.kind || o.way.dot(f.way) < 0.98f) continue
          val apart = (p - o.a).dot(o.way)
          if (abs(apart) > hair) continue
          val q = p - o.way * apart
          fun side(a: V3, b: V3) = (b - a).cross(q - a).dot(o.way)
          val (s, t, u) = Triple(side(o.a, o.b), side(o.b, o.c), side(o.c, o.a))
          val edge = 0.0005f
          if ((s > edge && t > edge && u > edge) || (s < -edge && t < -edge && u < -edge))
              {
            fun called(face: Face) = if (name == "room") Surface.entries[face.kind].name else if (face.kind < 0) "Plain" else "Windows"
            found += "$name: ${called(f)} over ${called(o)} near %.1f %.1f %.1f".format(p.x, p.y, p.z)
          }
        }
      }
    }
    assertTrue("${found.size}: " + found.take(40).joinToString("\n"), found.isEmpty())
  }

  /** What is outside costs no more than a small room does. */
  @Test
  fun theSeaIsLightEnough() {
    val still = water.triangles(Kind.Windows, Kind.Plain, Kind.Floor)
    val moving = water.triangles(Kind.Swimming, Kind.Jelly)
    println("still $still moving $moving clear ${water.triangles(Kind.Clear)} room ${scene.mesh.indices.size / 3}")
    println(water.parts.joinToString { "${it.kind} ${it.mesh.indices.size / 3}" })
    assertTrue("$still", still <= 60_000)
    assertTrue("$moving", moving <= 22_000)
    assertTrue("${water.triangles(Kind.Clear)}", water.triangles(Kind.Clear) <= 3_000)
  }

  /** The shaders tell the kinds apart by number. */
  @Test
  fun theShadersKnowEveryKind() {
    for (kind in Kind.entries) {
      assertTrue("$kind", Regex("#define KIND_${kind.name.uppercase()} ${kind.ordinal}\\s").containsMatchIn(shader))
      for (end in listOf("vert", "frag")) {
        val text = File("../quest/src/shaders/sea${kind.name}.$end").readText()
        assertTrue("$kind.$end", "#define SEA_KIND ${kind.ordinal}\n" in text)
      }
    }
  }

  /** A clock that never jumps, and starts again after a tide. */
  @Test
  fun theClockGoesRound() {
    assertEquals(0f, Sea.time(0))
    assertEquals(0.5f, Sea.time(500), 1e-4f)
    assertEquals(0.5f, Sea.time(Sea.TIDE * 1000L * 40_000 + 500), 1e-3f)
    for (index in SeaRoutes.all.indices) {
      val seed = SeaLife.seeds(index).first
      val apart = (SeaRoutes.at(index, seed, Sea.TIDE - 0.01f) - SeaRoutes.at(index, seed, 0f)).length()
      assertTrue("route $index jumps $apart m", apart < 0.1f)
    }
  }
}
