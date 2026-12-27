// The vertex shader of everything outside the Deep sea on the Quest. seaWindows.vert and the others set SEA_KIND.
#extension GL_ARB_separate_shader_objects : enable
#extension GL_ARB_shading_language_420pack : enable

#include <data/shaders/common.glsl>
#include <data/shaders/app2vertex.glsl>

layout(std140, set = 3, binding = 0) uniform MaterialUniform {
  vec4 emissiveFactor; // time in seconds, house lights 0-1
} g_MaterialUniform;

layout(location = 0) out vec3 vColour;
layout(location = 1) out vec4 vMore;
layout(location = 2) flat out int vPart;

#include <sea.glsl>

void main() {
  App2VertexUnpacked app = getApp2VertexUnpacked();
  vec4 world = g_PrimitiveUniform.worldFromObject * vec4(app.position, 1.0);
  vec3 normal = normalize((transpose(g_PrimitiveUniform.objectFromWorld) * vec4(app.normal, 0.0)).xyz);

  // Shaders see a right-handed world. Flip z back to match the app's coordinates.
  vec3 eye = getEyeCenter();
  vPart = int(app.alphaMat * 255.0 + 0.5);
  vec3 at;
  seaCorner(
      vec3(world.xy, -world.z), vec3(normal.xy, -normal.z), app.uv, app.linearColor, vPart, vec3(eye.xy, -eye.z),
      g_MaterialUniform.emissiveFactor, at, vColour, vMore);
  gl_Position = getClipFromWorld() * vec4(at.xy, -at.z, 1.0);
  postprocessPosition(gl_Position);
}
