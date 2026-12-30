package app.stormlight.cinema

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A model to draw at a spot: [mesh] turned by [roll] about its own forward axis, then [pitch]
 * degrees up and [yaw] degrees to the right, and scaled by [scale]. Copies with the same [name]
 * share one mesh.
 */
class Figure(
    val name: String,
    val mesh: Mesh3,
    val at: V3,
    val yaw: Float,
    val pitch: Float,
    val roll: Float = 0f,
    val scale: Float = 1f,
    /** For a [mesh] whose corners move: goes up each time they have. Null for all others. */
    val version: Int? = null,
) {
  fun place(p: V3): V3 {
    val r = roll * PI.toFloat() / 180
    val rolled = V3(p.x * cos(r) - p.y * sin(r), p.x * sin(r) + p.y * cos(r), p.z) * scale
    return at + CinemaLayout.turn(rolled, yaw, pitch)
  }

  fun turn(n: V3): V3 {
    val r = roll * PI.toFloat() / 180
    return CinemaLayout.turn(V3(n.x * cos(r) - n.y * sin(r), n.x * sin(r) + n.y * cos(r), n.z), yaw, pitch)
  }

  /** True when drawing [other] instead would look the same. */
  fun same(other: Figure) =
      at.x == other.at.x && at.y == other.at.y && at.z == other.at.z && yaw == other.yaw &&
          pitch == other.pitch && roll == other.roll && scale == other.scale && version == other.version

  companion object {
    fun of(shown: Shown) = if (shown.flex != 4) {
      Figure("${shown.kind.name}-${shown.flex}", ItemModels.moving(shown.kind, shown.flex), shown.at,
          shown.yaw, shown.pitch, shown.roll, shown.scale)
    } else
        shown.cloth?.let { Figure("${shown.kind.name}~${it.slot}", it.mesh, shown.at, 0f, 0f, version = it.version) } ?: Figure(shown.kind.name, SnackModels.of(shown.kind), shown.at, shown.yaw, shown.pitch, shown.roll, shown.scale)

    /** All of [figures] as one mesh, for the PC, which draws them in one go. */
    fun combine(figures: List<Figure>): Mesh3 {
      val vertices = figures.sumOf { it.mesh.vertexCount }
      val positions = FloatArray(vertices * 3)
      val normals = FloatArray(vertices * 3)
      val uvs = FloatArray(vertices * 2)
      val colors = IntArray(vertices)
      val indices = IntArray(figures.sumOf { it.mesh.indices.size })
      var v = 0
      var i = 0
      for (item in figures) {
        val mesh = item.mesh
        for (k in 0 until mesh.vertexCount) {
          val p = item.place(V3(mesh.positions[k * 3], mesh.positions[k * 3 + 1], mesh.positions[k * 3 + 2]))
          val n = item.turn(V3(mesh.normals[k * 3], mesh.normals[k * 3 + 1], mesh.normals[k * 3 + 2]))
          positions[(v + k) * 3] = p.x
          positions[(v + k) * 3 + 1] = p.y
          positions[(v + k) * 3 + 2] = p.z
          normals[(v + k) * 3] = n.x
          normals[(v + k) * 3 + 1] = n.y
          normals[(v + k) * 3 + 2] = n.z
          uvs[(v + k) * 2] = mesh.uvs[k * 2]
          uvs[(v + k) * 2 + 1] = mesh.uvs[k * 2 + 1]
          colors[v + k] = mesh.colors[k]
        }
        for (index in mesh.indices) indices[i++] = index + v
        v += mesh.vertexCount
      }
      return Mesh3(positions, normals, uvs, colors, indices)
    }
  }
}

/** The colours a room gives people, in the order it does. */
object RoomColours {
  /** As they look in the menu, as ARGB. */
  val swatches =
      listOf(0xFF3F6FD8, 0xFFD84040, 0xFF4CAF50, 0xFFE0B040, 0xFF9050D0, 0xFFE8DCC0, 0xFF2A8CC0, 0xFFF3E8B0)
          .map { it.toInt() }
}
