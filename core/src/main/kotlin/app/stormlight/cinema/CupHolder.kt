package app.stormlight.cinema

/** The room inside a cup holder, enough for a large paper cup. */
private const val CUP = 0.043f

/**
 * A cup that hangs in front of an armrest, open at the top, with its rim round [at]. Everything in it is dark but the
 * rim, so that no light part can show through one close in front of it. [sides] is how round it is.
 */
internal fun MeshBuilder.hungCupHolder(at: V3, sides: Int = 20) {
  val around = openness
  openness = { 0.7f }
  lathe(at, listOf(0f to -0.075f, 0.040f to -0.075f, 0.050f to -0.006f), Surface.SeatFrame, sides)
  openness = { 1f }
  lathe(at, listOf(0.051f to -0.005f, 0.050f to 0f, 0.045f to 0f, CUP to -0.004f), Surface.Metal, sides)
  openness = { 0.12f }
  lathe(at, listOf(CUP to -0.004f, 0.040f to -0.032f, 0f to -0.032f), Surface.Rubber, sides)
  openness = around
}

/** The same for one a few metres off: a cup, a flat rim and the dark in it. */
internal fun MeshBuilder.farCupHolder(at: V3, sides: Int = 8) {
  val around = openness
  openness = { 0.7f }
  lathe(at, listOf(0.041f to -0.075f, 0.051f to 0f), Surface.SeatFrame, sides)
  // From furthest off the rim is thinner than a pixel.
  top(at, sides, if (sides > 6) CUP else 0.051f, 0.02f)
  openness = around
}

/**
 * A cup holder let into something flat whose top is at the height of [at]: a raised ring with a dark cup in it. What it is
 * let into has no hole, so the dark inside ends just above that. The ring reaches down past the edge of a rounded top.
 */
internal fun MeshBuilder.sunkCupHolder(at: V3, sides: Int = 16) {
  val around = openness
  openness = { 0.8f }
  lathe(at, listOf(0.053f to -0.012f, 0.051f to 0.018f), Surface.SeatFrame, sides)
  top(at + V3(0f, 0.018f, 0f), sides, CUP, 0.010f)
  openness = around
}

/** A rim as far in as [inside], and the dark within it, [deep] in the middle. */
private fun MeshBuilder.top(at: V3, sides: Int, inside: Float, deep: Float) {
  if (inside < 0.051f) {
    openness = { 1f }
    // A little higher inside: a level ring has no outside, and could be lit from below.
    lathe(at, listOf(0.051f to 0f, inside to 0.003f), Surface.Metal, sides)
  }
  openness = { 0.12f }
  lathe(at, listOf(inside to if (inside < 0.051f) 0.003f else 0f, 0f to -deep), Surface.Rubber, sides)
}
