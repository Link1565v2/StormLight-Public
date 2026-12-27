package app.stormlight.quest

import app.stormlight.cinema.Mesh3
import app.stormlight.cinema.Sea
import app.stormlight.cinema.Water
import com.meta.spatial.core.Entity
import com.meta.spatial.core.Vector4
import com.meta.spatial.runtime.AlphaMode
import com.meta.spatial.runtime.DepthTest
import com.meta.spatial.runtime.DepthWrite
import com.meta.spatial.runtime.MaterialSidedness
import com.meta.spatial.runtime.SceneMaterial
import com.meta.spatial.runtime.SceneMaterialAttribute
import com.meta.spatial.runtime.SceneMaterialDataType
import com.meta.spatial.toolkit.Visible

/**
 * What is outside a place in the water. [part] makes a hidden part of the scene from a mesh. The meshes are made
 * once and never change: only the time does, and the shaders move everything by it.
 */
class SeaOutside(water: Water, part: (name: String, mesh: Mesh3, material: SceneMaterial) -> Entity) {
  private val materials = Water.Kind.entries.associateWith(::material)
  private val parts = water.parts.mapIndexed { i, it -> part("sea_$i", it.mesh, materials.getValue(it.kind)) }
  private var shown = false

  /** Used again every frame, so that nothing is left for the garbage collector during a film. */
  private val now = Vector4(0f, 1f, 0f, 0f)

  fun show(visible: Boolean) {
    if (visible == shown) return
    shown = visible
    parts.forEach { it.setComponent(Visible(visible)) }
  }

  /** Every frame. [house]: how bright the house lights are. */
  fun tick(house: Float) {
    if (!shown) return
    now.x = Sea.time()
    now.y = house
    for (kind in KINDS) materials.getValue(kind).setAttribute("emissiveFactor", now)
  }

  private fun material(kind: Water.Kind) =
      SceneMaterial.custom(
              "sea${kind.name}",
              arrayOf(SceneMaterialAttribute("emissiveFactor", SceneMaterialDataType.Vector4)),
              if (kind.clear) AlphaMode.PREMULTIPLIED else AlphaMode.OPAQUE,
          )
          .apply {
            setSidedness(MaterialSidedness.DOUBLE_SIDED)
            setDepthTest(DepthTest.LESS_OR_EQUAL)
            // What can be seen through hides nothing.
            if (kind.clear) setDepthWrite(DepthWrite.DISABLE)
            setAttribute("emissiveFactor", Vector4(0f, 1f, 0f, 0f))
          }

  private companion object {
    val KINDS = Water.Kind.entries.toTypedArray()
  }
}
