// The water outside the Deep sea place: a city, kelp, bubbles and everything that swims. Shared by every version.
//
// Nothing here is worked out by the app while a film plays. Each corner knows what it belongs to, and the time is
// enough to put it where it is now, so all of it is meshes that never change (Sea.kt makes them).
//
// Each kind of mesh has a shader of its own, made from this by setting SEA_KIND first: Water.Kind in Sea.kt, in the
// same order. One shader for everything was far too slow on a Quest 2.
#define KIND_WINDOWS 0
#define KIND_PLAIN 1
#define KIND_FLOOR 2
#define KIND_SWIMMING 3
#define KIND_CLEAR 4
#define KIND_JELLY 5

const float ROUND = 6.2831853;

// After this many seconds everything is back where it began (Sea.TIDE).
const float TIDE = 7200.0;

// What a corner belongs to: Sea.Part in Sea.kt, in the same order.
const int WINDOWS = 1;
const int NEON = 2;
const int KELP = 3;
const int SEABED = 4;
const int WATER = 5;
const int CREATURE = 6;
const int BUBBLE = 7;
const int MOTE = 8;
const int JELLY = 9;
const int HALO = 10;
const int DEW = 11;
const int SHAFT = 12;
const int SHEEN = 13;

#if SEA_KIND == KIND_SWIMMING || SEA_KIND == KIND_JELLY
// The ways things swim round, four rows each. The same numbers as SeaRoutes in Sea.kt; a test compares them.
//   middle x, y, z, laps in a tide (less than 0: the other way)
//   reach x, y, z, where on it they start
//   how far a school spreads across, up and along (in laps), how uneven the way is
//   how they swim (0 fish, 1 whale, 2 ray, 3 turtle), beats a second, length, how far the way shifts from lap to lap
const int ROUTES = 13;
const vec4 ROUTE[ROUTES * 4] = vec4[ROUTES * 4](
    vec4(17.0, 3.2, -6.0, 60.0), vec4(5.5, 0.9, 10.0, 0.10), vec4(0.9, 0.55, 0.09, 0.16), vec4(0.0, 1.7, 0.24, 0.9),
    vec4(-17.5, 4.5, -4.5, -52.0), vec4(5.5, 1.0, 10.0, 0.35), vec4(1.0, 0.6, 0.10, 0.16), vec4(0.0, 1.4, 0.30, 0.9),
    vec4(1.0, 11.6, -9.5, 46.0), vec4(9.0, 0.7, 5.5, 0.62), vec4(1.1, 0.45, 0.10, 0.14), vec4(0.0, 1.9, 0.20, 0.8),
    vec4(-18.5, 6.0, -8.0, 44.0), vec4(5.0, 1.0, 8.0, 0.80), vec4(1.2, 0.7, 0.12, 0.16), vec4(0.0, 1.6, 0.22, 0.9),
    vec4(15.5, 1.8, -5.5, 32.0), vec4(4.0, 0.6, 9.0, 0.55), vec4(0.8, 0.4, 0.70, 0.14), vec4(0.0, 0.7, 0.85, 0.8),
    vec4(-14.4, 2.4, -6.0, -36.0), vec4(4.0, 0.7, 8.5, 0.05), vec4(0.7, 0.5, 0.55, 0.14), vec4(0.0, 0.8, 0.55, 0.8),
    vec4(-16.5, 9.6, -6.5, 40.0), vec4(5.5, 1.1, 9.5, 0.20), vec4(0.0, 0.0, 0.0, 0.12), vec4(2.0, 0.28, 1.70, 0.8),
    vec4(15.5, 8.0, -7.5, 34.0), vec4(5.0, 1.2, 8.5, 0.70), vec4(0.6, 0.5, 0.45, 0.12), vec4(3.0, 0.30, 1.05, 0.8),
    vec4(0.0, 15.2, -9.0, -30.0), vec4(15.0, 0.9, 6.0, 0.45), vec4(1.4, 0.4, 0.05, 0.08), vec4(2.0, 0.24, 1.90, 0.9),
    vec4(0.0, 16.0, -4.0, 19.0), vec4(52.0, 2.6, 52.0, 0.18), vec4(0.0, 0.0, 0.0, 0.03), vec4(1.0, 0.10, 13.0, 1.0),
    vec4(0.0, 6.5, -4.0, -17.0), vec4(51.5, 1.6, 51.5, 0.55), vec4(0.0, 0.0, 0.0, 0.03), vec4(0.0, 0.42, 4.60, 1.0),
    vec4(12.2, 5.0, -2.5, 11.0), vec4(1.8, 1.1, 3.6, 0.30), vec4(0.6, 0.6, 1.00, 0.16), vec4(0.0, 0.22, 1.00, 0.4),
    vec4(-12.1, 5.5, -9.5, -9.0), vec4(1.9, 0.9, 3.4, 0.75), vec4(0.6, 0.6, 1.00, 0.16), vec4(0.0, 0.19, 1.00, 0.4)
);

#endif

// How far through its turns something is that turns about so many times a second: whole turns in a tide, so that
// nothing jumps when the clock starts again.
float turned(float often, float time) { return ROUND * fract(time / TIDE * floor(often * TIDE + 0.5)); }

// The same for something so many radians a second.
float swung(float fast, float time) { return turned(fast / ROUND, time); }

#if SEA_KIND == KIND_SWIMMING || SEA_KIND == KIND_JELLY
// Where something is on way r after so much of a lap.
vec3 onRoute(int r, float lap, float time) {
  vec4 middle = ROUTE[r * 4];
  vec4 reach = ROUTE[r * 4 + 1];
  float own = reach.w * 40.0; // Gives each way its own shape.
  float w = lap * ROUND;
  float wide = 1.0 + ROUTE[r * 4 + 2].w * (0.6 * sin(2.0 * w + own) + 0.4 * sin(3.0 * w + own * 1.7));
  vec3 at = middle.xyz +
      reach.xyz * vec3(cos(w) * wide, 0.6 * sin(2.0 * w + own * 2.3) + 0.4 * sin(w + own * 0.7), sin(w) * wide);
  // No lap is quite like the one before it.
  float k = ROUND * time / TIDE;
  return at + ROUTE[r * 4 + 3].w * vec3(sin(k * 97.0 + own), 0.5 * sin(k * 131.0 + own * 1.3), sin(k * 113.0 + own * 2.1));
}

#endif

// Four numbers from 0 to 1 that are this one's own.
vec4 own(float seed) { return fract((seed + 1.0) * vec4(0.6180340, 0.7548777, 0.5698403, 0.8191725)); }

// The colour of the water itself, looking along way. The room's lamps going down takes the light outside with them.
vec3 water(vec3 way) {
  vec3 colour = mix(vec3(0.0010, 0.0060, 0.0105), vec3(0.0026, 0.0165, 0.0260), smoothstep(-0.45, 0.10, way.y));
  colour = mix(colour, vec3(0.0105, 0.0670, 0.0880), smoothstep(0.02, 1.0, way.y));
  // The city's own light hangs in the water above it.
  // Daylight, what is left of it, comes from high up on one side.
  float day = max(dot(way, vec3(0.262, 0.899, 0.350)), 0.0);
  day *= day;
  colour += vec3(0.0130, 0.0620, 0.0640) * day * day * day;
  float low = (way.y - 0.06) * 4.2;
  return colour + vec3(0.0080, 0.0115, 0.0085) * exp(-low * low);
}

vec3 seaExposed(vec3 colour) { return vec3(1.0) - exp(-colour * 1.4); }

// The middle of the screen.
const vec3 SCREEN = vec3(0.0, 2.65, -0.3);

// How bright the water (x) and the lights in it (y) are along way. house: 1 with the lamps up, near 0 in a film.
// Then it is darkest round the screen.
vec2 dimmed(vec3 way, vec3 eye, float house) {
  float ahead = smoothstep(0.55, 0.95, dot(way, normalize(SCREEN - eye)));
  return mix(vec2(0.24, 0.17) * (1.0 - vec2(0.50, 0.68) * ahead), vec2(1.0), house);
}

// Puts a corner where it is now, with its colour as it looks through the water between.
// paint: its own colour. tide: the time and how bright the house lights are. more: what seaColour needs.
void seaCorner(
    vec3 position, vec3 normal, vec2 uv, vec3 paint, int part, vec3 eye, vec4 tide,
    out vec3 at, out vec3 colour, out vec4 more) {
  float time = tide.x;
  at = position;
  more = vec4(uv, 0.0, 0.0);
  vec3 seen = normal;
  float cover = 1.0;
#if SEA_KIND == KIND_SWIMMING || SEA_KIND == KIND_JELLY
  {
    int r = int(uv.x + 0.5);
    vec4 mine = own(uv.y);
    vec4 school = ROUTE[r * 4 + 2];
    vec4 body = ROUTE[r * 4 + 3];
    float laps = ROUTE[r * 4].w;
    float lap = fract(time / TIDE * laps + ROUTE[r * 4 + 1].w) + (mine.x - 0.5) * school.z;
    vec3 middle = onRoute(r, lap, time);
    float beat = turned(body.y * (0.85 + 0.3 * mine.w), time) + ROUND * mine.x;
    float k = ROUND * time / TIDE;
    vec2 off = sqrt(mine.z) * vec2(cos(mine.y * ROUND), sin(mine.y * ROUND)) * school.xy;
    off *= 1.0 + 0.3 * sin(k * floor(150.0 + 260.0 * mine.w) + mine.x * ROUND);
    vec3 p = position;
#if SEA_KIND == KIND_JELLY
    {
      // The bell closes and opens, and what hangs from it follows.
      float slow = turned(0.5 * body.y, time);
      float squeeze = sin(beat + p.y * 1.4);
      p.xz *= 1.0 + (p.y > -0.02 ? 0.13 : 0.05) * squeeze;
      p.x += 0.10 * min(p.y, 0.0) * sin(slow + p.y * 2.2 + mine.y * ROUND);
      p.z += 0.10 * min(p.y, 0.0) * cos(slow + p.y * 1.9 + mine.z * ROUND);
      at = middle + p + vec3(off.x, off.y - 0.10 * sin(beat - 0.9), 0.0);
    }
#else
    {
      vec3 ahead = onRoute(r, lap + (laps < 0.0 ? -0.0015 : 0.0015), time) - middle;
      ahead.y *= 0.7;
      ahead = normalize(ahead);
      vec3 right = normalize(vec3(ahead.z, 0.0, -ahead.x));
      vec3 up = cross(ahead, right);
      float back = clamp(0.5 - p.z / body.z, 0.0, 1.0); // 0 at the nose, 1 at the tail.
      if (body.x < 0.5) p.x += body.z * (0.012 + 0.10 * back * back) * sin(beat - back * 4.2);
      else if (body.x < 1.5) p.y += body.z * 0.06 * back * back * sin(beat - back * 2.4);
      else if (body.x < 2.5) {
        float wing = abs(p.x) / body.z;
        p.y += body.z * 0.42 * wing * wing * sin(beat - back * 1.6);
      } else {
        float wing = max(abs(p.x) / body.z - 0.26, 0.0);
        p.y += body.z * 0.75 * wing * sin(beat + (p.z > 0.0 ? 0.0 : 1.2));
      }
      at = middle + right * (p.x + off.x) + up * (p.y + off.y) + ahead * p.z;
      seen = right * normal.x + up * normal.y + ahead * normal.z;
    }
#endif
  }
#elif SEA_KIND == KIND_PLAIN
  if (part == KELP) {
    float high = uv.x;
    float bend = 0.030 * pow(high, 1.5);
    at.x += bend * (sin(swung(0.52, time) + uv.y - high * 0.50) + 0.4 * sin(swung(0.31, time) + uv.y * 2.0));
    at.z += bend * 0.8 * cos(swung(0.41, time) + uv.y * 1.7 - high * 0.42);
  }
#elif SEA_KIND == KIND_CLEAR
  if (part == BUBBLE || part == MOTE) {
    // A small square that faces the viewer. uv.x is which corner, and the red in its paint how large it is.
    vec4 mine = own(uv.y);
    vec2 corner = vec2(mod(uv.x, 2.0) > 0.5 ? 1.0 : -1.0, uv.x > 1.5 ? 1.0 : -1.0);
    float size = paint.r * 0.1;
    if (part == BUBBLE) {
      float rise = fract(turned(0.026 + 0.012 * mine.w, time) / ROUND + mine.x);
      at += vec3(0.10 * sin(swung(1.7, time) + rise * 26.0 + mine.y * ROUND), rise * 11.0, 0.10 * cos(swung(1.4, time) + rise * 21.0 + mine.z * ROUND));
      cover = smoothstep(0.0, 0.06, rise) * (1.0 - smoothstep(0.80, 1.0, rise));
      size *= 0.7 + 0.5 * rise;
    } else {
      at += 0.45 * vec3(sin(swung(0.071, time) + mine.x * ROUND), sin(swung(0.053, time) + mine.y * ROUND), sin(swung(0.063, time) + mine.z * ROUND));
    }
    // One smaller than a pixel would come and go as the head moves, so it gets larger and fainter instead.
    float real = size;
    size = max(size, 0.0026 * length(eye - at));
    cover *= real * real / (size * size);
    vec3 facing = normalize(eye - at);
    vec3 right = normalize(cross(vec3(0.0, 1.0, 0.0), facing));
    at += (right * corner.x + cross(facing, right) * corner.y) * size;
    more.xy = corner;
  }
#endif

  vec3 way = at - eye;
  float away = length(way);
  way /= max(away, 0.001);
  vec2 dim = dimmed(way, eye, tide.y);
  vec3 behind = water(way) * dim.x;
  // Water takes red first. Lamps carry further than what they shine on.
  // Far off it all runs together, more than it would in water this clear.
  away += 1.1 * max(away - 42.0, 0.0);
  vec3 clear = exp(-away * vec3(0.036, 0.0225, 0.0210));
  vec3 carry = exp(-away * vec3(0.0165, 0.0150, 0.0150));
#if SEA_KIND == KIND_PLAIN
  if (part == WATER) {
    // Waves far above make the light swell a little, slowly.
    float swell = sin(way.x * 7.0 + swung(0.11, time)) * sin(way.z * 6.0 - swung(0.083, time)) + 0.6 * sin((way.x - way.z) * 11.0 + swung(0.14, time));
    colour = behind * (1.0 + 0.16 * swell * smoothstep(0.25, 0.8, way.y));
  } else if (part == NEON) colour = paint * 1.7 * carry * dim.y + behind * (1.0 - clear);
  else colour = mix(behind, paint * mix(dim.x, dim.y, 0.4), clear);
  // Nothing is left for its pixels to work out.
  colour = seaExposed(colour);
#elif SEA_KIND == KIND_WINDOWS || SEA_KIND == KIND_FLOOR
  colour = mix(behind, paint * mix(dim.x, dim.y, 0.4), clear);
#if SEA_KIND == KIND_WINDOWS
  // The windows are set into the wall, so from the side they can't be seen. They would be a thin, restless line there.
  more.zw = vec2(dim.y * carry.g * smoothstep(0.10, 0.50, abs(dot(seen, way))), carry.r / carry.g);
#else
  more.z = dim.x * clear.g * (1.0 - smoothstep(18.0, 46.0, away));
#endif
#elif SEA_KIND == KIND_SWIMMING
  // From the surface far above, from the city, and a little from the lamps in the room when close to it.
  float over = 0.5 + 0.5 * seen.y;
  vec3 light = vec3(0.12, 0.40, 0.45) * (0.16 + 0.84 * over * over);
  float close = max(length(at.xz - vec2(0.0, -4.0)) - 5.0, 0.0);
  light += vec3(0.34, 0.24, 0.13) / (1.0 + close * close * 0.045);
  // (A whale would be lost in the haze that hides the far towers.)
  colour = mix(behind, paint * light * dim.x * (1.0 + 1.8 * smoothstep(35.0, 60.0, away)), max(clear, vec3(0.42)));
  colour = seaExposed(colour);
#elif SEA_KIND == KIND_JELLY
  // Thin where it is seen square on, and brightest round its edge. It glows a little by itself.
  float edge = 1.0 - abs(dot(normalize(normal), way));
  colour = mix(behind * 2.0, paint * dim.y, clear);
  more.z = (0.10 + 0.62 * edge * edge) * exp(-away * 0.02);
#else
  if (part == BUBBLE || part == MOTE) {
    float near = smoothstep(0.6, 2.0, away);
    colour = vec3(0.16, 0.42, 0.45) * dim.x * (part == MOTE ? 0.55 : 1.0);
    more.z = cover * near * exp(-away * 0.055);
  } else if (part == HALO) {
    colour = paint * carry * dim.y;
    more.z = 1.0;
  } else if (part == SHEEN) {
    colour = vec3(0.0050, 0.0130, 0.0140) * dim.x + vec3(0.0100, 0.0070, 0.0040) * dim.y;
  } else if (part == DEW) {
    colour = vec3(0.10, 0.17, 0.18) * dim.x + vec3(0.10, 0.065, 0.035) * dim.y;
    more.z = 1.0;
  } else {
    colour = vec3(0.012, 0.052, 0.056) * dim.x * dim.x;
    more.z = 0.62 + 0.38 * sin(swung(0.13, time) + paint.r * 40.0);
  }
#endif
}

// The rest is only for pixels: a vertex shader has no fwidth.
#ifdef SEA_PIXELS

// Fine lines of light that wander over the seabed, as waves far above bend it.
float caustics(vec2 p, float time) {
  float a = sin(p.x * 0.9 + swung(0.21, time) + 1.7 * sin(p.y * 0.62 - swung(0.13, time)));
  float b = sin(p.y * 1.0 - swung(0.17, time) + 1.7 * sin(p.x * 0.71 + swung(0.11, time)));
  float line = 1.0 - abs(a + b) * 0.5;
  line *= line;
  return line * line * line;
}

float speck(vec2 cell) {
  vec3 p = fract(vec3(cell.xyx) * vec3(0.1031, 0.1030, 0.0973));
  p += dot(p, p.yzx + 33.33);
  return fract((p.x + p.y) * p.z);
}

// The finished light of a pixel, and for what can be seen through how much of what is behind it hides.
vec4 seaColour(vec3 colour, vec4 more, int part, float time) {
#if SEA_KIND == KIND_PLAIN || SEA_KIND == KIND_SWIMMING
  return vec4(colour, 1.0);
#elif SEA_KIND == KIND_WINDOWS
  // Rows of windows, some of them lit. One that is smaller than a pixel would sparkle, so it takes the average.
  vec2 wide = max(fwidth(more.xy), vec2(0.0001));
  vec2 cell = floor(more.xy);
  vec2 off = abs(more.xy - cell - 0.5);
  vec2 pane = clamp(min((vec2(0.27, 0.33) - off) / wide + 0.5, vec2(0.54, 0.66) / wide), 0.0, 1.0);
  float who = speck(cell + 7.0);
  float lit = step(0.52, who) * (0.35 + 1.3 * fract(who * 17.0));
  float small = smoothstep(0.35, 0.95, max(wide.x, wide.y));
  float all = mix(pane.x * pane.y * lit, 0.36 * 0.48, small);
  vec3 lamp = mix(vec3(1.0, 0.56, 0.24), vec3(0.62, 0.86, 0.62), 0.55 * step(0.86, fract(who * 5.0)));
  // The same average colour, too, once they are that small.
  lamp = mix(lamp, vec3(0.971, 0.583, 0.269), small);
  return vec4(seaExposed(colour + lamp * vec3(more.w, 1.0, 1.0) * all * more.z * 0.62), 1.0);
#elif SEA_KIND == KIND_FLOOR
  if (more.z > 0.002) colour += vec3(0.020, 0.085, 0.082) * caustics(more.xy, time) * more.z;
  return vec4(seaExposed(colour), 1.0);
#elif SEA_KIND == KIND_JELLY
  return vec4(seaExposed(colour * more.z), 0.5 * more.z);
#else
  vec4 light = vec4(0.0);
  if (part == SHEEN) {
    float r = 1.0 - abs(more.x);
    light.rgb = colour * r * r * more.y;
  } else if (part == SHAFT) {
    float across = 1.0 - more.x * more.x;
    float along = smoothstep(0.0, 0.35, more.y) * (1.0 - smoothstep(0.45, 1.0, more.y));
    light.rgb = colour * across * across * along * more.z;
  } else if (part == HALO || part == MOTE) {
    float r = 1.0 - min(dot(more.xy, more.xy), 1.0);
    light.rgb = colour * r * r * (part == HALO ? r : more.z);
  } else if (part == BUBBLE) {
    float r = length(more.xy);
    float rim = smoothstep(0.45, 0.85, r) * (1.0 - smoothstep(0.85, 1.0, r));
    float glint = 1.0 - smoothstep(0.0, 0.28, length(more.xy - vec2(-0.32, 0.38)));
    light = vec4(colour * (0.7 * rim + glint) * more.z, 0.12 * rim * more.z);
  } else {
    // Beads of condensation, thickest at the foot of the glass.
    vec2 wide = fwidth(more.xy);
    more.y += 0.8 * speck(vec2(floor(more.x), 5.0));
    vec2 cell = floor(more.xy);
    float who = speck(cell + 3.0);
    vec2 from = more.xy - cell - 0.5 - 0.24 * (vec2(who, fract(who * 9.0)) * 2.0 - 1.0);
    float size = 0.10 + 0.17 * fract(who * 23.0);
    float soft = max(max(wide.x, wide.y), 0.0001);
    float r = length(from);
    float bead = 1.0 - smoothstep(size - soft, size + soft, r);
    float side = clamp(0.5 - from.y / size * 0.5, 0.0, 1.0);
    float all = mix(bead * (0.25 + 0.75 * side * side) * step(more.y / 14.0, fract(who * 37.0)), 0.03, smoothstep(0.10, 0.34, soft));
    float veil = 0.08 * max(1.0 - more.y / 14.0, 0.0);
    light = vec4(colour * (all * 0.30 + veil), 0.10 * all + 0.5 * veil);
  }
  return vec4(seaExposed(light.rgb), light.a);
#endif
}

// Less than one step of grain, without which the dark water would show rings.
// cover: 1 where nothing shows through. What adds no light must stay at none, so only that gets all of the grain.
vec3 seaGrain(vec3 colour, float cover, vec2 pixel) {
  float grain = fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715)))) - 0.5;
  return max(colour * (1.0 + 0.045 * grain) + (cover < 1.0 ? 0.0 : 0.0005) * grain, 0.0);
}

#endif
