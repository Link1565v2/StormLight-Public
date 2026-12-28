package app.stormlight.scene

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt
import org.joml.Matrix4f
import org.joml.Vector3f

/**
 * Turns the runtime's coordinates into "head at the origin, facing the screen" for a viewer who lies down with their
 * head at [pose]: whichever way they look is ahead, up at the ceiling or sideways on a pillow, so the whole cinema leans
 * with them. A head that is nearly level or nearly straight counts as just that, or the floor would slope a little.
 */
fun lyingAnchor(pose: Matrix4f): Matrix4f {
  val at = pose.getTranslation(Vector3f())
  val forward = pose.transformDirection(Vector3f(0f, 0f, -1f)).normalize()
  val up = pose.transformDirection(Vector3f(0f, 1f, 0f)).normalize()
  // Straight up there is no left or right in where the eyes look, but there is in where the chin points.
  val ahead = Vector3f(forward).fma(-forward.y, up).also { it.y = 0f }
  if (ahead.length() < 0.01f) ahead.set(0f, 0f, -1f) else ahead.normalize()
  val straight = Vector3f(ahead).mul(-forward.y).add(0f, sqrt((1 - forward.y * forward.y).coerceAtLeast(0f)), 0f)
  val rolled = up.dot(straight) < cos(Math.toRadians(15.0)).toFloat()
  val level = !rolled && abs(forward.y) < 0.17f // 10 degrees.
  return Matrix4f()
      .lookAlong(if (level) ahead else forward, if (level) Vector3f(0f, 1f, 0f) else if (rolled) up else straight)
      .translate(-at.x, -at.y, -at.z)
}
