// Shared by the Quest and PC versions.

// Same order as the Surface enum in Mesh.kt. The last number is gloss: how strongly the surface
// mirrors the screen. Above 1 it is a metal, which tints its reflections.
const int SURFACES = 110;
const vec4 PALETTE[SURFACES] = vec4[SURFACES](
    vec4(0.060, 0.030, 0.034, 0.00), // Carpet
    vec4(0.060, 0.046, 0.050, 0.00), // Wall
    vec4(0.110, 0.046, 0.050, 0.00), // WallPanel
    vec4(0.080, 0.070, 0.066, 0.00), // Ceiling
    vec4(0.200, 0.022, 0.028, 0.05), // Seat
    vec4(0.032, 0.028, 0.027, 0.25), // SeatFrame
    vec4(0.260, 0.018, 0.024, 0.04), // Curtain
    vec4(0.014, 0.014, 0.015, 0.00), // Mask
    vec4(1.000, 0.560, 0.230, 0.00), // WarmLight
    vec4(0.075, 0.070, 0.066, 0.00), // Ground
    vec4(0.720, 0.430, 0.130, 1.55), // Gold
    vec4(0.330, 0.270, 0.200, 0.03), // Plaster
    vec4(0.150, 0.070, 0.032, 0.30), // Wood
    vec4(0.085, 0.034, 0.018, 0.45), // Leather
    vec4(0.420, 0.260, 1.000, 0.00), // VioletLight
    vec4(0.520, 0.520, 0.540, 1.70), // Metal
    vec4(0.330, 0.014, 0.014, 0.85), // PaintRed
    vec4(0.030, 0.110, 0.180, 0.85), // PaintBlue
    vec4(0.480, 0.430, 0.330, 0.75), // PaintCream
    vec4(0.012, 0.015, 0.018, 1.00), // Glass
    vec4(0.018, 0.018, 0.019, 0.12), // Rubber
    vec4(0.026, 0.048, 0.016, 0.00), // Grass
    vec4(0.022, 0.060, 0.020, 0.08), // Leaf
    vec4(1.000, 0.050, 0.030, 0.00), // RedLight
    vec4(0.050, 0.900, 0.250, 0.00), // GreenLight
    vec4(0.110, 0.016, 0.022, 0.00), // PalaceCarpet
    vec4(0.750, 0.620, 0.340, 0.00), // Popcorn
    vec4(0.200, 0.200, 0.205, 0.00), // Canvas
    vec4(0.042, 0.016, 0.230, 0.89), // PaintPurple
    vec4(0.800, 0.800, 0.780, 0.05), // PlateWhite
    vec4(0.260, 0.270, 0.285, 1.00), // Headlight
    vec4(0.017, 0.034, 0.092, 0.05), // SeatBlue
    vec4(0.034, 0.036, 0.042, 0.00), // Acoustic
    vec4(0.120, 0.420, 1.000, 0.00), // BlueLight
    vec4(0.360, 0.028, 0.018, 0.50), // Tomato
    vec4(0.042, 0.042, 0.045, 0.30), // Trim
    vec4(0.070, 0.070, 0.074, 0.00), // Suede
    vec4(0.006, 0.006, 0.007, 0.95), // GlossBlack
    vec4(0.150, 0.088, 0.048, 0.06), // Deck
    vec4(0.120, 0.050, 0.036, 0.00), // Brick
    vec4(0.125, 0.122, 0.118, 0.02), // Concrete
    vec4(0.300, 0.265, 0.210, 0.02), // Linen
    vec4(0.022, 0.110, 0.115, 0.03), // Teal
    vec4(0.300, 0.085, 0.030, 0.03), // Rust
    vec4(0.200, 0.203, 0.215, 0.00), // Flannel
    vec4(0.250, 0.140, 0.066, 0.14), // Oak
    vec4(0.330, 0.300, 0.250, 0.00), // Rug
    vec4(0.400, 0.365, 0.310, 0.00), // Paint
    vec4(0.170, 0.260, 0.520, 0.00), // Dusk
    vec4(0.105, 0.009, 0.013, 0.12), // Velvet
    vec4(0.215, 0.108, 0.050, 0.00), // Slats
    vec4(0.020, 0.012, 0.009, 0.92), // Lacquer
    vec4(0.088, 0.016, 0.024, 0.06), // Damask
    vec4(0.034, 0.036, 0.042, 0.00), // Ribbed
    vec4(0.140, 0.066, 0.031, 0.35), // Plank
    vec4(0.070, 0.066, 0.062, 0.00), // Lane
    vec4(0.080, 0.075, 0.074, 0.55), // WornFloor
    vec4(0.140, 0.066, 0.031, 0.35), // Rail
    vec4(0.250, 0.140, 0.066, 0.14), // OakAcross
    vec4(0.200, 0.300, 0.500, 0.00), // Earth
    vec4(0.200, 0.300, 0.500, 0.00), // EarthFar
    vec4(0.235, 0.228, 0.215, 0.00), // Regolith
    vec4(0.030, 0.062, 0.210, 0.60), // Solar
    vec4(0.330, 0.185, 0.085, 1.42), // Bronze
    vec4(0.026, 0.034, 0.035, 0.62), // Slate
    vec4(0.018, 0.046, 0.048, 0.00), // Scallop
    vec4(0.947, 0.716, 0.552, 0.06), // Skin1
    vec4(0.888, 0.584, 0.376, 0.06), // Skin2
    vec4(0.807, 0.456, 0.254, 0.06), // Skin3
    vec4(0.694, 0.342, 0.162, 0.06), // Skin4
    vec4(0.558, 0.235, 0.082, 0.06), // Skin5
    vec4(0.397, 0.144, 0.045, 0.06), // Skin6
    vec4(0.258, 0.084, 0.030, 0.06), // Skin7
    vec4(0.156, 0.050, 0.019, 0.06), // Skin8
    vec4(0.084, 0.030, 0.013, 0.06), // Skin9
    vec4(0.044, 0.017, 0.009, 0.06), // Skin10
    vec4(0.011, 0.009, 0.009, 0.22), // HairBlack
    vec4(0.042, 0.018, 0.010, 0.22), // HairDark
    vec4(0.112, 0.042, 0.016, 0.22), // HairBrown
    vec4(0.238, 0.082, 0.023, 0.22), // HairChestnut
    vec4(0.270, 0.044, 0.014, 0.22), // HairAuburn
    vec4(0.552, 0.122, 0.023, 0.22), // HairGinger
    vec4(0.694, 0.423, 0.122, 0.22), // HairBlond
    vec4(0.871, 0.716, 0.352, 0.22), // HairPale
    vec4(0.323, 0.323, 0.323, 0.22), // HairGrey
    vec4(0.847, 0.831, 0.791, 0.22), // HairWhite
    vec4(0.871, 0.855, 0.807, 0.00), // ClothWhite
    vec4(0.019, 0.019, 0.023, 0.00), // ClothBlack
    vec4(0.227, 0.238, 0.262, 0.00), // ClothGrey
    vec4(0.644, 0.044, 0.044, 0.00), // ClothRed
    vec4(0.807, 0.216, 0.028, 0.00), // ClothOrange
    vec4(0.871, 0.558, 0.042, 0.00), // ClothYellow
    vec4(0.050, 0.366, 0.102, 0.00), // ClothGreen
    vec4(0.023, 0.381, 0.356, 0.00), // ClothTeal
    vec4(0.095, 0.423, 0.823, 0.00), // ClothSky
    vec4(0.036, 0.125, 0.584, 0.00), // ClothBlue
    vec4(0.231, 0.080, 0.552, 0.00), // ClothPurple
    vec4(0.871, 0.212, 0.434, 0.00), // ClothPink
    vec4(0.016, 0.033, 0.112, 0.00), // ClothNavy
    vec4(0.195, 0.084, 0.037, 0.00), // ClothBrown
    vec4(0.102, 0.036, 0.009, 0.00), // IrisBrown
    vec4(0.296, 0.138, 0.025, 0.00), // IrisHazel
    vec4(0.070, 0.254, 0.072, 0.00), // IrisGreen
    vec4(0.050, 0.212, 0.552, 0.00), // IrisBlue
    vec4(0.175, 0.231, 0.275, 0.00), // IrisGrey
    vec4(0.584, 0.102, 0.098, 0.40), // LipLight
    vec4(0.202, 0.030, 0.034, 0.40), // LipDark
    vec4(0.855, 0.323, 0.254, 0.00), // BlushLight
    vec4(0.352, 0.068, 0.045, 0.00), // BlushDark
    vec4(0.102, 0.010, 0.013, 0.00)  // MouthInside
);

#ifndef STORED_FILM
// The film, blurred. Every step of blur is twice as wide, and 0 is sharp.
vec3 filmColour(sampler2D film, vec2 uv, float blur) { return textureLod(film, uv, blur).rgb; }
#endif

#ifndef STORED_GRAIN
float hash(vec3 p) {
  p = fract(p * vec3(0.1031, 0.1030, 0.0973));
  p += dot(p, p.yxz + 33.33);
  return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
  vec3 cell = floor(p);
  vec3 f = fract(p);
  f = f * f * (3.0 - 2.0 * f);
  return mix(
      mix(mix(hash(cell), hash(cell + vec3(1, 0, 0)), f.x),
          mix(hash(cell + vec3(0, 1, 0)), hash(cell + vec3(1, 1, 0)), f.x), f.y),
      mix(mix(hash(cell + vec3(0, 0, 1)), hash(cell + vec3(1, 0, 1)), f.x),
          mix(hash(cell + vec3(0, 1, 1)), hash(cell + vec3(1, 1, 1)), f.x), f.y), f.z);
}
#endif

// Thin sheets are seen from both sides, so their normal turns with the viewer. It does that
// gradually: turning at once would make whole triangles flash when the viewer moves a little.
// Solid shapes, marked by a whole surface number, are never seen from the inside.
vec3 seenNormal(vec3 normal, vec3 toEye, float surface) {
  if (fract(surface + 0.125) < 0.25) return normal;
  return normal * clamp((dot(normal, toEye) + 0.15) * 10.0, -1.0, 1.0);
}

int surfaceKind(vec2 surface) { return clamp(int(surface.x + 0.5), 0, SURFACES - 1); }

// How fine and how strong the weave, grain or pile of a surface is. The same for a whole triangle,
// so it isn't worked out per pixel.
vec4 weave(int kind) {
  if (kind == 0 || kind == 25) return vec4(vec3(140.0), 0.55);
  if (kind == 2 || kind == 4 || kind == 6 || kind == 31 || kind == 32) return vec4(260.0, 190.0, 260.0, 0.16);
  if (kind == 12) return vec4(46.0, 1.7, 46.0, 0.5);
  if (kind == 54) return vec4(1.7, 46.0, 46.0, 0.5);
  if (kind == 57) return vec4(46.0, 46.0, 1.7, 0.5);
  if (kind == 58) return vec4(2.6, 30.0, 30.0, 0.45);
  // For the Earth: the size of its lands, and how far off its nearest part and its edge are.
  if (kind == 59) return vec4(0.026, 0.0, 184.0, 1.0);
  if (kind == 60) return vec4(0.100, 222.0, 250.0, 1.0);
  if (kind == 61) return vec4(vec3(26.0), 0.35);
  if (kind == 13 || kind == 35) return vec4(vec3(75.0), 0.16);
  if (kind == 36) return vec4(vec3(300.0), 0.22);
  if (kind == 9 || kind == 55) return vec4(vec3(38.0), 0.7);
  if (kind == 52) return vec4(300.0, 160.0, 300.0, 0.14);
  if (kind == 53) return vec4(vec3(120.0), 0.12);
  if (kind == 56) return vec4(vec3(60.0), 0.2);
  if (kind == 22) return vec4(vec3(16.0), 0.7);
  if (kind == 21) return vec4(70.0, 20.0, 34.0, 0.75);
  if (kind == 38) return vec4(30.0, 30.0, 2.6, 0.45);
  if (kind == 39 || kind == 40) return vec4(vec3(34.0), kind == 39 ? 0.4 : 0.2);
  if (kind > 40 && kind < 45) return vec4(260.0, 190.0, 260.0, 0.16);
  if (kind == 45) return vec4(22.0, 48.0, 2.4, 0.22);
  if (kind == 46) return vec4(vec3(140.0), 0.3);
  if (kind == 49) return vec4(260.0, 190.0, 260.0, 0.22);
  if (kind == 50) return vec4(24.0, 2.6, 48.0, 0.30);
  if (kind == 64) return vec4(vec3(90.0), 0.10);
  if (kind == 65) return vec4(vec3(140.0), 0.45);
  return vec4(0.0);
}

// A dark line this far from its middle, half as wide as wide. Where a pixel covers more than the line
// it turns fainter instead of thinner, so it stays steady as the head moves.
float seam(float off, float wide, float away) {
  float soft = 0.002 + away * 0.0011;
  return (1.0 - smoothstep(max(wide - soft, 0.0), wide + soft, off)) * wide / (wide + soft);
}

// Upright slats along a side wall (one that faces across the room), as light or dark. The wall is flat: the view
// is followed into the gaps to what it would meet there, so they have depth, and hide behind the slats from the
// side, without a single corner more. Where a pixel covers more than a slat it takes the average of them.
float slats(vec3 p, float away, vec3 toEye) {
  const float PITCH = 0.115;
  const float GAP = 0.036;
  const float DEPTH = 0.042;
  float into = max(abs(toEye.x), 0.02);
  float slope = -toEye.z / into; // How far along the wall the view goes for each metre into it.
  float wide = away * 0.0012 / into; // Of the wall, in one pixel.
  float at = p.z / PITCH;
  float slat = floor(at);
  float off = (at - slat - 0.5) * PITCH; // From the middle of a gap.
  float gap = clamp((GAP * 0.5 - abs(off)) / wide + 0.5, 0.0, 1.0);
  // Within the gap: how deep before the side of a slat is in the way.
  float room = slope > 0.0 ? GAP * 0.5 - off : GAP * 0.5 + off;
  float deep = clamp(room, 0.0, GAP) / max(abs(slope), 0.001) / DEPTH;
  // Sides that face the screen catch its light, the others don't. The wall behind is nearly black.
  float side = slope > 0.0 ? 0.5 : 0.8;
  float dark = deep < 1.0 ? side * (1.0 - 0.85 * deep) : 0.06;
  float tone = 0.72 + 0.56 * noise(vec3(floor(at + 0.5) * 7.0, 0.0, 3.5));
  // Rounded edges turn away from the light.
  tone *= 1.0 - 0.3 * smoothstep(PITCH * 0.5 - 0.014, PITCH * 0.5, PITCH * 0.5 - (abs(off) - GAP * 0.5));
  float sharp = mix(tone, dark, gap);
  float half_ = clamp(GAP * 0.5 / max(abs(slope), 0.001) / DEPTH, 0.0, 1.0);
  float even = mix(1.0, half_ < 1.0 ? side * (1.0 - 0.85 * half_) : 0.06, GAP / PITCH);
  return mix(sharp, even, smoothstep(0.3, 0.9, wide / PITCH));
}

// The Earth. p: across the side that faces the viewer, in y nothing. size: of its lands. near: 0 in the middle to 1 at its edge, where the air is seen side on.
vec3 earth(vec3 p, float size, float near) {
  vec3 at = p * size + vec3(60.0, 0.0, 60.0);
  float land = 0.52 * noise(at) + 0.26 * noise(at * 2.1 + 7.0) + 0.13 * noise(at * 4.3 + 3.0) + 0.09 * noise(at * 11.0);
  float dry = noise(at * 1.3 + 31.0);
  vec3 colour = mix(vec3(0.010, 0.040, 0.130), vec3(0.020, 0.110, 0.190), smoothstep(0.40, 0.53, land));
  vec3 ground = mix(vec3(0.050, 0.110, 0.030), vec3(0.330, 0.230, 0.110), smoothstep(0.35, 0.70, dry));
  colour = mix(colour, ground * (0.6 + 0.8 * noise(at * 13.0)), smoothstep(0.53, 0.56, land));
  // Clouds in long, torn bands.
  vec3 sky = vec3(at.x * 0.9 + 1.3 * noise(at * 1.3 + 11.0), 0.0, at.z * 1.7 + 1.1 * noise(at * 1.1 + 23.0)) + 90.0;
  float cloud = 0.50 * noise(sky) + 0.27 * noise(sky * 2.3) + 0.14 * noise(sky * 5.1) + 0.09 * noise(sky * 13.0);
  colour = mix(colour, vec3(0.80, 0.83, 0.88), 0.92 * smoothstep(0.50, 0.70, cloud));
  float air = near * near * near;
  return mix(colour, vec3(0.22, 0.46, 0.95), 0.12 + 0.75 * air * air);
}

// Fades out with distance, before it could shimmer. toEye: direction to the viewer.
#ifdef UNDER_WATER
// How far a pixel reaches over a surface, to the side and up. Along a floor seen from a seat that is many times further
// than across it, and what is finer than that has to turn into its average, or it flickers.
#ifdef PIXELS
void reach(vec3 p, out vec3 aside, out vec3 up) { aside = dFdx(p); up = dFdy(p); }
#else
void reach(vec3 p, out vec3 aside, out vec3 up) { aside = vec3(0.0); up = vec3(0.0); }
#endif

// A shell of the carpet, from its middle: its shade, how much of it is gold thread, and how much of it a pixel covers.
vec3 shellPart(vec2 from, float size, vec3 aside, vec3 along) {
  float r = length(from);
  vec2 way = from / max(r, 0.001);
  float covers = abs(dot(way, aside.xz)) + abs(dot(way, along.xz)) + 0.0005;
  float rib = size / 6.0 - abs(fract(r / size * 3.0) - 0.5) * size / 3.0;
  float soft = 0.0025 + 0.8 * covers;
  float line = (1.0 - smoothstep(max(0.0045 - soft, 0.0), 0.0045 + soft, rib)) * 0.0045 / (0.0045 + soft);
  line = mix(line, 0.12, smoothstep(0.012, 0.034, soft));
  float shade = mix(0.8 + 0.45 * r / size, 1.07, smoothstep(0.04, 0.16, covers));
  return vec3(shade, line, covers);
}

// The bronze line round the carpet by the stage, half on the carpet and half on the stone (DeepSea.floor).
vec3 inlaid(vec3 albedo, vec3 p, vec3 aside, vec3 up) {
  if (p.y > 0.01 || p.y < -0.01) return albedo;
  vec2 off = vec2(abs(p.x) - 4.75, p.z + 1.25);
  vec2 wide = abs(aside.xz) + abs(up.xz) + 0.0005;
  bool front = off.y > off.x;
  float d = front ? off.y : off.x;
  float w = 1.2 * (front ? wide.y : wide.x);
  float line = clamp((0.024 - abs(d)) / w + 0.5, 0.0, 1.0) * min(0.048 / w, 1.0);
  return mix(albedo, vec3(0.210, 0.120, 0.054), line);
}
#endif

// UNDER_WATER is set for the Deep sea place alone, which has materials of its own and none of the others' patterns. On a
// Quest every pixel pays for all the patterns a shader holds, also for those it doesn't show: about 2.5 ms a frame there.
vec3 material(int kind, vec4 weave, vec3 albedo, vec3 p, float away, vec3 toEye) {
#ifdef UNDER_WATER
  vec3 aside, rise;
  reach(p, aside, rise); // Before any branch: within one it needn't be right.
#endif
  if (weave.w == 0.0) return albedo;
  vec3 scale = weave.xyz;
  if (kind == 49) albedo *= 0.84 + 0.32 * noise(p * vec3(11.0, 1.5, 11.0)); // Pile brushed downwards.
#ifdef UNDER_WATER
  if (kind == 64 && away < 16.0) {
    // Pale veins where two slow waves of grain meet.
    float covers = max(length(aside), length(rise));
    float vein = abs(noise(p * 1.9 + 3.0) + 0.5 * noise(p * 4.3 + 11.0) - 0.75);
    float thick = 0.035 + away * 0.002;
    float soft = thick + 3.0 * covers;
    albedo += vec3(0.030, 0.038, 0.036) * (1.0 - smoothstep(0.0, soft, vein)) * (thick / soft) * (1.0 - smoothstep(6.0, 16.0, away));
    albedo = inlaid(albedo, p, aside, rise);
  }
  if (kind == 65 && away < 15.0) {
    // Rows of shells, each half behind the next, with three ribs of gold thread.
    const float SHELL = 0.23;
    float row = floor(p.z / SHELL);
    float up = p.z - row * SHELL;
    float across = (fract(p.x / (2.0 * SHELL) + 0.5 * mod(row, 2.0)) - 0.5) * 2.0 * SHELL;
    // The shell in front and the one behind it, mixed where a pixel has some of both.
    vec2 near = vec2(across, up);
    vec3 part = shellPart(near, SHELL, aside, rise);
    float front = clamp((SHELL + 0.0045 - length(near)) / part.z + 0.5, 0.0, 1.0);
    if (front < 1.0) part = mix(shellPart(near - vec2(across < 0.0 ? -SHELL : SHELL, SHELL), SHELL, aside, rise), part, front);
    albedo = mix(albedo * part.x, vec3(0.150, 0.088, 0.032), part.y * 0.75 * (1.0 - smoothstep(7.0, 15.0, away)));
    albedo = inlaid(albedo, p, aside, rise);
  }
#else
  if (kind == 59) p = vec3(dot(p, vec3(0.990, 0.140, 0.0)), 0.0, dot(p, vec3(0.104, -0.738, -0.666)));
  if (kind == 60) p = vec3(dot(p, vec3(0.835, 0.0, 0.551)), 0.0, dot(p, vec3(-0.209, -0.926, 0.317)));
  if (kind == 59 || kind == 60) return earth(p, weave.x, clamp((away - weave.y) / (weave.z - weave.y), 0.0, 1.0));
  if (kind == 61) albedo *= 0.55 + 0.45 * noise(p * 0.21 + 50.0) + 0.30 * noise(p * 1.3 + 50.0) + 0.22 * noise(p * 5.0 + 50.0);
  if (kind == 21 && away < 40.0) {
    // Broad patches of longer and shorter grass, with fine blades up close.
    p = vec3(p.x * 0.8 + p.z * 0.6, p.y, p.z * 0.8 - p.x * 0.6);
    float patches = 0.65 + 0.7 * noise(p * 0.45 + 40.0) * (0.6 + 0.8 * noise(p * 3.1 + 40.0));
    albedo *= mix(patches, 1.0, smoothstep(20.0, 40.0, away));
  }
  if (kind == 25) {
    // Gold medallions woven into the carpet.
    vec2 tile = fract(p.xz * 1.1) - 0.5;
    float r = length(tile) + 0.035 * cos(8.0 * atan(tile.y, tile.x + 0.0001));
    float ring = 1.0 - smoothstep(0.015, 0.035, abs(r - 0.3));
    ring += 1.0 - smoothstep(0.08, 0.11, r);
    albedo = mix(albedo, vec3(0.30, 0.16, 0.05), 0.7 * ring * (1.0 - smoothstep(5.0, 14.0, away)));
  }
  if (kind == 50) albedo *= slats(p, away, toEye);
  if (kind == 52) {
    // A lattice of pointed ovals with a flower in each, woven a little brighter than the silk round them.
    vec2 at = vec2(p.z / 0.58, p.y / 0.92);
    vec2 tile = fract(at) - 0.5;
    float wave = 0.25 + 0.25 * cos(6.2832 * tile.y);
    float line = abs(abs(tile.x) - wave);
    vec2 other = abs(tile.x) < wave ? tile : fract(at + 0.5) - 0.5;
    other.x *= 0.63;
    float r = length(other) * (1.0 + 0.28 * cos(6.0 * atan(other.x, other.y + 0.0001)));
    float soft = 0.012 + away * 0.0035;
    float woven = 1.0 - smoothstep(0.022 - soft, 0.022 + soft, line);
    woven += 1.0 - smoothstep(0.15 - soft, 0.15 + soft, r);
    albedo *= mix(0.78 + 0.85 * min(woven, 1.0), 1.12, smoothstep(9.0, 20.0, away));
  }
  if (kind == 53) {
    float rib = 0.5 + 0.5 * cos(p.z * 39.27);
    albedo *= mix(0.45 + 0.9 * sqrt(rib), 1.0, smoothstep(7.0, 20.0, away));
  }
  if (kind == 55) {
    // Damp and dusty patches, and the darker lines wheels leave along each row.
    float damp = noise(p * 0.32 + 9.0) * 0.6 + noise(p * 1.3 + 9.0) * 0.4;
    albedo *= 0.55 + 0.9 * damp;
  }
  if (kind == 56) albedo *= 0.55 + 0.55 * noise(p * 0.9 + 5.0) + 0.35 * noise(p * 4.7 + 5.0);
  if (kind == 38 && away < 16.0) {
    // Boards, each a slightly different brown.
    float across = p.x / 0.145;
    float board = floor(across);
    float off = (0.5 - abs(across - board - 0.5)) * 0.145;
    float tone = 0.75 + 0.5 * noise(vec3(board * 7.0, 0.0, 3.5));
    albedo *= mix(tone * (1.0 - 0.8 * seam(off, 0.006, away)), 0.94, smoothstep(7.0, 16.0, away));
  }
  if (kind == 39 && away < 26.0) {
    // Bricks, every other course moved by half of one.
    float course = p.y / 0.115;
    float row = floor(course);
    float along = (p.x + p.z) / 0.32 + 0.5 * mod(row, 2.0);
    float brick = floor(along);
    float off = min((0.5 - abs(course - row - 0.5)) * 0.115, (0.5 - abs(along - brick - 0.5)) * 0.32);
    float tone = 0.7 + 0.6 * noise(vec3(brick * 5.0, 0.0, row * 11.0));
    albedo *= mix(tone * (1.0 - 0.6 * seam(off, 0.008, away)), 0.93, smoothstep(9.0, 26.0, away));
  }
#endif
  float fade = weave.w * (1.0 - smoothstep(0.25, 0.9, away * max(scale.x, scale.z) * 0.0016));
  if (fade < 0.01) return albedo;
  return albedo * (1.0 + fade * (noise(p * scale) - 0.5) * 2.0);
}

// Light from the house lamps. baked: house light and openness from the mesh colours.
vec3 lampLight(vec4 baked, vec4 params) {
  return baked.rgb * 3.0 * mix(0.012, 1.0, params.y) + vec3(0.010, 0.010, 0.013) * baked.a;
}

// All the light that reaches a surface. It changes slowly across the room, so the Quest works it
// out per vertex and the PC per pixel.
// screen: centre and width. params: screen height, house lights 0-1, part of the film one eye sees.
vec3 roomLight(
    sampler2D film, vec3 position, vec3 normal, vec4 baked, vec4 screen, vec4 params) {
  vec2 size = vec2(screen.w, params.x);
  // The film lights the room through six soft patches.
  vec3 light = vec3(0.0);
  vec3 average = vec3(0.0);
  vec2 patchSize = size / vec2(3.0, 2.0);
  float area = patchSize.x * patchSize.y;
  for (int i = 0; i < 6; i++) {
    vec2 cell = (vec2(i % 3, i / 3) + 0.5) / vec2(3.0, 2.0);
    vec3 source = screen.xyz + vec3((cell - 0.5) * size, 0.0);
    vec3 toSource = source - position;
    float squared = max(dot(toSource, toSource), 0.01);
    vec3 direction = toSource / sqrt(squared);
    float facing = max(dot(normal, direction) * 0.9 + 0.1, 0.0) * max(direction.z, 0.0);
    vec2 uv = vec2(cell.x, 1.0 - cell.y) * params.zw;
    vec3 patchColour = filmColour(film, uv, 7.0);
    average += patchColour / 6.0;
    light += patchColour * facing * area / (3.1416 * squared + area);
  }
  // Light that has bounced around the room arrives from everywhere.
  float spread = length(position - screen.xyz) / size.x;
  light = light * 6.5 + average * 0.34 / (1.0 + 0.45 * spread * spread);

  // Right beside the picture, its glow takes the colour of the nearest part of its edge.
  vec2 nearest = clamp(position.xy, screen.xy - size * 0.5, screen.xy + size * 0.5);
  vec3 beside = position - vec3(nearest, screen.z);
  float apart = dot(beside, beside);
  if (apart < 0.64 * size.y * size.y) {
    float gap = sqrt(apart) / size.y;
    vec2 at = (nearest - screen.xy) / size + 0.5;
    vec2 uv = clamp(vec2(at.x, 1.0 - at.y), 0.04, 0.96) * params.zw;
    float glow = 1.0 / (1.0 + 90.0 * gap * gap) * (1.0 - smoothstep(0.3, 0.8, gap));
    light += filmColour(film, uv, 5.5 + min(gap * 12.0, 2.5)) * glow * 2.6;
  }
  return light * baked.a + lampLight(baked, params) * 1.5;
}

// Reflections of the screen and the lamps.
// toEye: direction to the viewer. tint: own colour, which metals give to their reflections.
// soft: least blur. Between corners that are far apart, sharp reflections would become triangles.
// bend: how far the normal turns within a pixel. Thin rounded trim mirrors a wide sweep of the room in
// each pixel. Showing one direction of it would make the trim glitter as the head moves.
vec3 reflections(
    sampler2D film, vec3 position, vec3 normal, vec3 toEye, float gloss, vec3 tint, vec4 baked,
    vec4 screen, vec4 params, float soft, float bend) {
  if (gloss <= 0.0) return vec3(0.0);
  bool metal = gloss > 1.0;
  if (metal) gloss -= 1.0;
  vec2 size = vec2(screen.w, params.x);
  float slant = 1.0 - clamp(dot(normal, toEye), 0.0, 1.0);
  float grazing = slant * slant * slant * slant * slant;
  tint = metal ? tint * 1.3 : vec3(0.05 + 0.75 * grazing);
  vec3 ray = reflect(-toEye, normal);
  // Lamps show up as a soft sheen.
  // In smooth paint they gather in a band along the horizon, which is what makes a curved panel look polished.
  float sheen = 0.5 + 0.5 * ray.y;
  if (gloss > 0.7 && gloss < 0.9 && !metal) sheen += 2.4 * smoothstep(-0.06, 0.10, ray.y) * (1.0 - smoothstep(0.10, 0.62, ray.y));
  vec3 result = lampLight(baked, params) * sheen * (metal ? 1.6 : 0.9);
  // Follow the reflection to the screen. Rougher and further means blurrier.
  if (ray.z > 0.02) {
    float travel = (screen.z - position.z) / ray.z;
    vec2 hit = (position.xy + ray.xy * travel - screen.xy) / size + 0.5;
    float blur = clamp((1.02 - gloss) * travel / size.x, soft, 0.6);
    // A ray that skims along the screen crosses it quickly as it turns, hence the second ray.z.
    vec2 sweep = min(4.0 * bend * abs(travel) / (size * ray.z), vec2(20.0));
    vec2 wide = sqrt(blur * blur + sweep * sweep);
    // The wider the blur, the dimmer: the light is spread out, not added to.
    vec2 edge = smoothstep(-wide, wide, hit) - smoothstep(-wide, wide, hit - 1.0);
    float seen = edge.x * edge.y * step(0.0, travel);
    if (seen > 0.0) {
      vec2 uv = clamp(vec2(hit.x, 1.0 - hit.y), 0.01, 0.99) * params.zw;
      result += filmColour(film, uv, clamp(9.0 + log2(max(wide.x, wide.y)), 2.0, 8.0)) * seen * baked.a;
    }
  }
  // Corners that face away only show at the rim, where a full reflection would flash.
  return tint * gloss * result * smoothstep(-0.3, 0.05, dot(normal, toEye));
}

// Whether a surface shows a picture sharp enough to need its reflections worked out for every pixel. Rough bronze doesn't.
#ifdef UNDER_WATER
// Only a dial and a few knobs could: not worth what the working out costs every other pixel.
bool mirrors(vec4 paint) { return false; }
#else
bool mirrors(vec4 paint) { return paint.a > 1.0 ? paint.a > 1.5 : paint.a >= 0.7; }
#endif

// Metals show less of their own colour.
vec3 metalLight(vec4 paint, vec3 light) { return light * (paint.a > 1.0 ? 0.45 : 1.0); }

// lamp: how strongly the surface glows by itself.
vec3 ownGlow(vec4 paint, float lamp, vec4 params) {
  return paint.rgb * lamp * mix(0.10, 1.6, params.y);
}

vec3 exposed(vec3 colour) { return vec3(1.0) - exp(-colour * 1.4); }

// Less than one step of grain, so that light fading along a dark wall leaves no bands.
vec3 dithered(vec3 colour, vec2 pixel) {
  float grain = fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715)))) - 0.5;
  return max(colour * (1.0 + 0.03 * grain) + 0.0004 * grain, 0.0);
}
