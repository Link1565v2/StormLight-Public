package app.stormlight.scene

import app.stormlight.cinema.Mesh3
import app.stormlight.cinema.Sea
import app.stormlight.cinema.Water
import app.stormlight.scene.gl.*
import org.joml.FrustumIntersection
import org.joml.Matrix4f

/**
 * Draws what is outside a place in the water. Its meshes are sent to the graphics card once, and after that only the
 * time changes: sea.glsl moves everything.
 */
internal class SeaView(private val bothEyes: Boolean) {
  /** A mesh, where it is in its kind's buffer, and the box it fits in. */
  private class Slice(val first: Int, val count: Int, val low: FloatArray, val high: FloatArray)

  private inner class Drawn(val kind: Water.Kind, parts: List<Mesh3>) {
    val program =
        Program(
            "#define SEA_KIND ${kind.ordinal}\n$VERTEX", "#define SEA_KIND ${kind.ordinal}\n$FRAGMENT",
            if (bothEyes) listOf("mat4 camera", "vec4 eye") else emptyList(),
        )
    val buffer = VertexBuffer(3, 3, 2, 4)
    val slices = ArrayList<Slice>()

    init {
      val vertices = FloatArray(parts.sumOf { it.vertexCount } * 12)
      val indices = IntArray(parts.sumOf { it.indices.size })
      var vertex = 0
      var index = 0
      for (part in parts) {
        RoomBlocks.packed(part).copyInto(vertices, vertex * 12)
        for (i in part.indices.indices) indices[index + i] = part.indices[i] + vertex
        val low = FloatArray(3) { axis -> (0 until part.vertexCount).minOf { part.positions[it * 3 + axis] } }
        val high = FloatArray(3) { axis -> (0 until part.vertexCount).maxOf { part.positions[it * 3 + axis] } }
        slices += Slice(index, part.indices.size, low, high)
        vertex += part.vertexCount
        index += part.indices.size
      }
      buffer.upload(vertices, indices)
    }
  }

  private var holds: Water? = null
  private var drawn = emptyList<Drawn>()
  private val frustums = List(2) { FrustumIntersection() }

  /** After the room, which hides a good part of it. [house]: how bright the house lights are. */
  fun draw(water: Water, cameras: List<Matrix4f>, eyes: List<EyeView>, house: Float) {
    if (holds !== water) {
      holds = water
      drawn = water.parts.groupBy { it.kind }.toSortedMap().map { (kind, parts) -> Drawn(kind, parts.map { it.mesh }) }
    }
    for (i in cameras.indices) frustums[i].set(cameras[i])
    for (one in drawn) {
      val program = one.program
      program.use()
      for (i in eyes.indices) {
        eyes[i].view.invert(back)
        program.set("camera", i, cameras[i])
        program.set("eye", i, back.m30(), back.m31(), -back.m32(), 1f)
      }
      program.set("tide", now, house, 0f, 0f)
      // What can be seen through hides nothing.
      if (one.kind.clear) glDepthMask(false)
      for (slice in one.slices) if (inView(slice, cameras.size)) one.buffer.drawPart(slice.first, slice.count)
      if (one.kind.clear) glDepthMask(true)
    }
  }

  private fun inView(slice: Slice, eyes: Int): Boolean {
    val (x0, y0, z0) = slice.low
    val (x1, y1, z1) = slice.high
    for (i in 0 until eyes) if (frustums[i].testAab(x0, y0, z0, x1, y1, z1)) return true
    return false
  }

  /** The same for both eyes of a frame. */
  private var now = 0f

  fun tick() {
    now = Sea.time()
  }

  private val back = Matrix4f()

  private companion object {
    val SEA = checkNotNull(SeaView::class.java.getResource("/sea.glsl")).readText()

    val VERTEX =
        """
        layout(location = 0) in vec3 position;
        layout(location = 1) in vec3 normal;
        layout(location = 2) in vec2 surface;
        layout(location = 3) in vec4 paint;
        out vec3 vColour;
        out vec4 vMore;
        flat out int vPart;
        //SEA
        uniform mat4 camera;
        uniform vec4 eye;
        uniform vec4 tide;
        void main() {
          vPart = int(paint.a * 255.0 + 0.5);
          vec3 place;
          seaCorner(position, normal, surface, paint.rgb * paint.rgb, vPart, eye.xyz, tide, place, vColour, vMore);
          gl_Position = camera * vec4(place, 1.0);
        }
        """
            .replace("//SEA", SEA)

    val FRAGMENT =
        """
        in vec3 vColour;
        in vec4 vMore;
        flat in int vPart;
        uniform vec4 tide;
        out vec4 outColor;
        #define SEA_PIXELS
        //SEA
        void main() {
          vec4 colour = seaColour(vColour, vMore, vPart, tide.x);
          outColor = vec4(seaGrain(colour.rgb, colour.a, gl_FragCoord.xy), colour.a);
        }
        """
            .replace("//SEA", SEA)
  }
}
