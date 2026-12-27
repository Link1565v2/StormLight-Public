package app.stormlight.cinema

/**
 * What each place spends on looking real. If a headset can't keep up in one of them, or something in it shimmers,
 * this is the place to turn it down: nothing else has to change.
 */
class Look(
    /** How bright the house lights stay while a film plays, from 0 to 1. Costs nothing. */
    val dimmed: Float = 0f,
    /** Shadows stored in the corners of the mesh. They cost time while a place loads, and nothing after that. */
    val shadows: Boolean = true,
    /** Surfaces with depth and patterns that are worked out for each pixel. Without it they get a plain one instead. */
    val fine: Boolean = true,
    /** How far finely modelled chairs reach in a hall, 1 as designed. Less means fewer triangles. */
    val detail: Float = 1f,
) {
  companion object {
    /** The surfaces that cost the most for each pixel, and what stands in for them. */
    val PLAIN =
        mapOf(
            Surface.Slats to Surface.Wood,
            Surface.Velvet to Surface.Curtain,
            Surface.Lacquer to Surface.Wood,
            Surface.Damask to Surface.WallPanel,
            Surface.Ribbed to Surface.Acoustic,
            Surface.Lane to Surface.Ground,
            Surface.WornFloor to Surface.Concrete,
            Surface.Slate to Surface.SeatFrame,
            Surface.Scallop to Surface.Carpet,
        )

    fun of(environment: Environment) =
        when (environment) {
          Environment.Theatre -> Look(dimmed = 0.05f)
          Environment.Palace -> Look(dimmed = 0.05f)
          Environment.Giant -> Look(dimmed = 0.06f)
          Environment.Premiere -> Look(dimmed = 0.05f)
          Environment.Colossus -> Look(dimmed = 0.06f, detail = 0.96f)
          Environment.Lounge -> Look(dimmed = 0.07f)
          Environment.LivingRoom -> Look(dimmed = 0.05f)
          Environment.Club -> Look(dimmed = 0.07f)
          // The Sun doesn't go out, but it steps back.
          Environment.Moon -> Look(dimmed = 0.13f)
          Environment.Station -> Look(dimmed = 0.13f)
          // The city outside goes down with them, by the same number (sea.glsl).
          Environment.DeepSea -> Look(dimmed = 0.06f)
          // Night never gets darker than the moon allows.
          Environment.DriveIn, Environment.Rooftop, Environment.Starlight -> Look(dimmed = 0.25f)
          Environment.Void, Environment.StarVoid, Environment.Room -> Look(shadows = false)
        }
  }
}
