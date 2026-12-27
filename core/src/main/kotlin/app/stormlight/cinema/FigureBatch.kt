package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Many [Figure]s as one mesh, for the versions that draw them in one go. Only those that moved since the last frame are
 * worked out again, into the same arrays, so things that lie about cost nothing.
 */
class FigureBatch {
  /** Each corner's position (3), normal (3), surface (2) and light (4), as the room's shaders take them. Longer than it need be. */
  var vertices = FloatArray(0)
    private set

  /** Three corners for each triangle. Exactly as long as it is. */
  var indices = IntArray(0)
    private set

  private var made: List<Figure> = emptyList()

  enum class Change { None, Moved, Remade }

  /** Takes [figures], and says what of [vertices] and [indices] is new: neither, the first, or both. */
  fun update(figures: List<Figure>): Change {
    val old = made
    if (figures === old) return Change.None
    made = figures
    var alike = figures.size == old.size
    if (alike) for (i in figures.indices) if (figures[i].mesh !== old[i].mesh) {
      alike = false
      break
    }
    if (!alike) {
      var corners = 0
      var order = 0
      for (i in figures.indices) {
        corners += figures[i].mesh.vertexCount
        order += figures[i].mesh.indices.size
      }
      if (vertices.size < corners * SIZE) vertices = FloatArray(max(corners * SIZE, vertices.size * 3 / 2))
      indices = IntArray(order)
    }
    var changed = !alike
    var first = 0
    var next = 0
    for (i in figures.indices) {
      val figure = figures[i]
      val mesh = figure.mesh
      if (!alike) {
        light(mesh, first)
        for (index in mesh.indices) indices[next++] = index + first
      }
      if (!alike || !figure.same(old[i])) {
        place(figure, first)
        changed = true
      }
      first += mesh.vertexCount
    }
    return if (!alike) Change.Remade else if (changed) Change.Moved else Change.None
  }

  private fun light(mesh: Mesh3, first: Int) {
    var to = first * SIZE + 6
    for (i in 0 until mesh.vertexCount) {
      val colour = mesh.colors[i]
      vertices[to] = mesh.uvs[i * 2]
      vertices[to + 1] = mesh.uvs[i * 2 + 1]
      vertices[to + 2] = (colour ushr 16 and 255) / 255f
      vertices[to + 3] = (colour ushr 8 and 255) / 255f
      vertices[to + 4] = (colour and 255) / 255f
      vertices[to + 5] = (colour ushr 24 and 255) / 255f
      to += SIZE
    }
  }

  /** The same turns as [Figure.place], as a matrix. */
  private fun place(figure: Figure, first: Int) {
    val r = figure.roll * DEGREES
    val up = figure.pitch * DEGREES
    val side = figure.yaw * DEGREES
    val cr = cos(r)
    val sr = sin(r)
    val cu = cos(up)
    val su = sin(up)
    val cs = cos(side)
    val ss = sin(side)
    val xx = cr * cs - sr * su * ss
    val xy = -sr * cs - cr * su * ss
    val xz = cu * ss
    val yx = sr * cu
    val yy = cr * cu
    val zx = -sr * su * cs - cr * ss
    val zy = -cr * su * cs + sr * ss
    val zz = cu * cs
    val scale = figure.scale
    val mesh = figure.mesh
    val from = mesh.positions
    val turn = mesh.normals
    var to = first * SIZE
    var k = 0
    for (i in 0 until mesh.vertexCount) {
      val x = from[k] * scale
      val y = from[k + 1] * scale
      val z = from[k + 2] * scale
      vertices[to] = figure.at.x + xx * x + xy * y + xz * z
      vertices[to + 1] = figure.at.y + yx * x + yy * y + su * z
      vertices[to + 2] = figure.at.z + zx * x + zy * y + zz * z
      val nx = turn[k]
      val ny = turn[k + 1]
      val nz = turn[k + 2]
      vertices[to + 3] = xx * nx + xy * ny + xz * nz
      vertices[to + 4] = yx * nx + yy * ny + su * nz
      vertices[to + 5] = zx * nx + zy * ny + zz * nz
      to += SIZE
      k += 3
    }
  }

  companion object {
    /** Numbers for each corner. */
    const val SIZE = 12
    private const val DEGREES = PI.toFloat() / 180
  }
}
