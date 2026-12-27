// Its pixels. See seaVertex.glsl.
#extension GL_ARB_separate_shader_objects : enable
#extension GL_ARB_shading_language_420pack : enable

#include <data/shaders/common.glsl>

layout(std140, set = 3, binding = 0) uniform MaterialUniform {
  vec4 emissiveFactor; // time in seconds, house lights 0-1
} g_MaterialUniform;

layout(location = 0) in vec3 vColour;
layout(location = 1) in vec4 vMore;
layout(location = 2) flat in int vPart;

layout(location = 0) out vec4 outColor;

#define SEA_PIXELS
#include <sea.glsl>

void main() {
  vec4 colour = seaColour(vColour, vMore, vPart, g_MaterialUniform.emissiveFactor.x);
  outColor = vec4(seaGrain(colour.rgb, colour.a, gl_FragCoord.xy), colour.a);
}
