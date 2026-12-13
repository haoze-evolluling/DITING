#version 460 core

#include <flutter/runtime_effect.glsl>

precision highp float;

uniform vec2 uSize;
uniform vec4 uFrame;
uniform vec4 uSample;
uniform vec4 uClamp;
uniform vec2 uTexels;
uniform vec4 uHazeSample;
uniform vec4 uHazeClamp;
uniform float uHaze;
uniform vec4 uVeil;
uniform vec4 uShape;
uniform vec4 uCorners;
uniform vec4 uCurves[12];
uniform vec3 uOptics;
uniform vec4 uTint;
uniform vec3 uLight;
uniform vec4 uGlow;
uniform vec2 uGlowSpread;
uniform vec3 uEdge;
// Straight color of what lies under a pane that reads content drawn alone, as
// LiquidGlassStyle.ground.
uniform vec3 uGround;
uniform vec4 uRim;
uniform float uOutlined;
uniform vec4 uProfile[16];
uniform vec4 uShineTurns[2];
uniform vec4 uShineLit[2];
uniform vec4 uShineEnds[3];
uniform vec4 uShineShares[3];
uniform vec4 uPills[6];
uniform vec4 uGoo[2];
uniform vec4 uPillCurves[6];
uniform vec4 uPillCenters[3];
uniform sampler2D uTexture;

out vec4 fragColor;

const vec3 kLuma = vec3(0.2126, 0.7152, 0.0722);
const float kTau = 6.28318530718;
const float kTurns = 64.0;
const int kFrostTaps = 64;
const float kGoldenAngle = 2.39996322973;
const float kFrostReach = 2.07846096908;
const float kLine = 0.67;
const float kLineCap = 0.298;
const float kCornerGap = 0.03;
const float kEndShade = 3.0;
const float kPartReach = 10.0;
const float kPartHold = 7.0;
const float kRimTail = 4.5;
const float kSteadyFrost = 8.0;

vec4 veiled(vec4 color) {
  return color * (1.0 - uVeil.a) + vec4(uVeil.rgb * uVeil.a, uVeil.a);
}

vec4 texel(vec2 pixel) {
  return texture(
    uTexture,
    clamp(pixel, uClamp.xy, min(uClamp.zw, uSize - 0.5)) / uSize
  );
}

vec4 sampleGlass(vec2 point) {
  return texel((point - uSample.xy) / uSample.zw);
}

vec4 sampleHaze(vec2 point) {
  vec2 pixel = (point - uHazeSample.xy) / uHazeSample.zw;
  return texture(
    uTexture,
    clamp(pixel, uHazeClamp.xy, min(uHazeClamp.zw, uSize - 0.5)) / uSize
  );
}

#define FROST_DISC(taps)                                                     \
  float decay = exp(-falloff / float(taps));                                  \
  float weight = sqrt(decay);                                                 \
  vec2 turn = vec2(cos(kGoldenAngle), sin(kGoldenAngle));                     \
  vec2 ray = vec2(1.0, 0.0);                                                  \
  vec4 sum = vec4(0.0);                                                       \
  float total = 0.0;                                                          \
  for (int i = 0; i < taps; i++) {                                            \
    float spread = sqrt((float(i) + 0.5) / float(taps));                      \
    sum += texel(center + ray * reach * spread) * weight;                     \
    total += weight;                                                          \
    weight *= decay;                                                          \
    ray = vec2(ray.x * turn.x - ray.y * turn.y, ray.x * turn.y + ray.y * turn.x); \
  }                                                                           \
  return sum / total;

vec4 frostDisc16(vec2 center, vec2 reach, float falloff) {
  FROST_DISC(16)
}

vec4 frostDisc32(vec2 center, vec2 reach, float falloff) {
  FROST_DISC(32)
}

vec4 frostDisc64(vec2 center, vec2 reach, float falloff) {
  FROST_DISC(kFrostTaps)
}

vec4 sampleFrosted(vec2 point, float frost) {
  vec2 sigma = frost / uSample.zw;
  sigma = sqrt(max(sigma * sigma - uTexels.y * uTexels.y, vec2(0.0)));
  vec2 reach = max(sigma - 0.5, 0.0) * kFrostReach;
  if (reach.x <= 0.0 || reach.y <= 0.0) {
    return sampleGlass(point);
  }
  vec2 ratio = reach / sigma;
  float falloff = 0.5 * ratio.x * ratio.y;
  vec2 center = (point - uSample.xy) / uSample.zw;
  float widest = max(sigma.x, sigma.y);
  if (widest <= 2.0) {
    return frostDisc16(center, reach, falloff);
  }
  if (widest <= 3.5) {
    return frostDisc32(center, reach, falloff);
  }
  return frostDisc64(center, reach, falloff);
}

vec4 sampleBehind(vec2 point) {
  if (uHaze > 0.0) {
    return sampleHaze(point);
  }
  if (uShape.w >= kSteadyFrost) {
    return sampleGlass(point);
  }
  vec2 spread = vec2(uShape.w, -uShape.w);
  return 0.25 * (sampleGlass(point + spread.xx)
      + sampleGlass(point + spread.yy)
      + sampleGlass(point + spread.xy)
      + sampleGlass(point + spread.yx));
}

float roundedBoxDistance(vec2 p, vec2 halfSize, float radius) {
  vec2 q = abs(p) - halfSize + radius;
  return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

vec2 roundedBoxNormal(vec2 p, vec2 halfSize, float radius) {
  vec2 q = abs(p) - halfSize + radius;
  vec2 n = q.x > 0.0 && q.y > 0.0
      ? normalize(q)
      : (q.x > q.y ? vec2(1.0, 0.0) : vec2(0.0, 1.0));
  return n * vec2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
}

float octantInset(vec2 point, float a, vec4 curve, vec2 center) {
  vec2 fromCenter = point - center;
  vec2 toJoint = curve.yz - center;
  if (toJoint.x * fromCenter.y < toJoint.y * fromCenter.x) {
    return curve.w - length(fromCenter);
  }
  float n = curve.x;
  vec2 s = max(point, 0.0) / a;
  float major = max(max(s.x, s.y), 1e-4);
  float norm = major * pow(1.0 + pow(min(s.x, s.y) / major, n), 1.0 / n);
  vec2 slope = pow(s / norm, vec2(n - 1.0));
  return a * (1.0 - norm) / max(length(slope), 1e-4);
}

float cornerInset(vec2 p, vec2 halfSize) {
  vec2 side = step(0.0, p);
  vec4 along = mix(
    mix(uCurves[0], uCurves[3], side.x),
    mix(uCurves[9], uCurves[6], side.x),
    side.y
  );
  vec4 across = mix(
    mix(uCurves[1], uCurves[4], side.x),
    mix(uCurves[10], uCurves[7], side.x),
    side.y
  );
  vec4 centers = mix(
    mix(uCurves[2], uCurves[5], side.x),
    mix(uCurves[11], uCurves[8], side.x),
    side.y
  );
  vec2 q = abs(p);
  if (along.x < 2.0) {
    return min(halfSize.x - q.x, halfSize.y - q.y);
  }
  float c = halfSize.x - halfSize.y;
  if (q.y + c >= q.x) {
    return octantInset(vec2(q.x, q.y + c), halfSize.x, along, centers.xy);
  }
  return octantInset(vec2(q.y, q.x - c), halfSize.y, across, centers.zw);
}

void addTurn(float u, float index, float radius, inout vec2 sum) {
  float x = u - index;
  x -= kTurns * floor(x / kTurns + 0.5);
  float d = abs(x);
  if (d >= 2.0) {
    return;
  }
  vec2 weight = d < 1.0
      ? vec2((1.5 * d - 2.5) * d * d + 1.0, (4.5 * d - 5.0) * d)
      : vec2(((-0.5 * d + 2.5) * d - 4.0) * d + 2.0, (-1.5 * d + 5.0) * d - 4.0);
  sum += radius * vec2(weight.x, weight.y * sign(x));
}

void outlineGeometry(vec2 p, out float inset, out vec2 normal) {
  float len = max(length(p), 1e-3);
  float turn = atan(p.y, p.x) / kTau;
  float u = (turn - floor(turn)) * kTurns;
  vec2 sum = vec2(0.0);
  for (int i = 0; i < 16; i++) {
    vec4 radii = uProfile[i];
    float index = float(i) * 4.0;
    addTurn(u, index, radii.x, sum);
    addTurn(u, index + 1.0, radii.y, sum);
    addTurn(u, index + 2.0, radii.z, sum);
    addTurn(u, index + 3.0, radii.w, sum);
  }
  float reach = max(sum.x, 1e-3);
  float slope = sum.y * kTurns / kTau / reach;
  vec2 radial = p / len;
  vec2 gradient = radial - slope * vec2(-radial.y, radial.x);
  float stretch = length(gradient);
  inset = max((reach - len) / stretch, 0.0);
  normal = gradient / stretch;
}

float pillInset(vec2 q, vec2 halfSize, vec4 curve, vec2 center) {
  float c = halfSize.x - halfSize.y;
  if (q.y + c < q.x) {
    return halfSize.y - length(q - vec2(c, 0.0));
  }
  return octantInset(vec2(q.x, q.y + c), halfSize.x, curve, center);
}

void gooGeometry(
  vec2 p,
  float traced,
  out float inset,
  out vec2 normal,
  out float edge
) {
  float d = 1e4;
  vec2 n = vec2(0.0, -1.0);
  float nearest = 1e4;
  float lost = 0.0;
  for (int i = 0; i < 6; i++) {
    if (float(i) < uGoo[0].x) {
      vec4 pill = uPills[i];
      vec2 q = p - pill.xy;
      bool rounded = i == 0 && uGoo[1].z > 0.0;
      float radius = rounded
          ? min(uGoo[1].z, min(pill.z, pill.w))
          : min(pill.z, pill.w);
      float di = roundedBoxDistance(q, pill.zw, radius);
      vec2 ni = roundedBoxNormal(q, pill.zw, radius);
      if (di < nearest) {
        nearest = di;
        lost = 0.0;
        if (traced > 0.0 && !rounded
            && -di < traced + uTexels.x + kCornerGap * radius) {
          vec4 centers = uPillCenters[i / 2];
          bool wide = pill.z >= pill.w;
          lost = max(
            -di - pillInset(
              wide ? abs(q) : abs(q.yx),
              wide ? pill.zw : pill.wz,
              uPillCurves[i],
              i - i / 2 * 2 == 0 ? centers.xy : centers.zw
            ),
            0.0
          );
        }
      }
      float k = max(
        i == 1 ? uGoo[0].y
            : i == 2 ? uGoo[0].z
            : i == 3 ? uGoo[0].w
            : i == 4 ? uGoo[1].x
            : uGoo[1].y,
        1e-3
      );
      float h = i == 0 ? 0.0 : clamp(0.5 + 0.5 * (di - d) / k, 0.0, 1.0);
      d = mix(di, d, h) - k * h * (1.0 - h);
      vec2 m = mix(ni, n, h);
      n = dot(m, m) > 1e-8 ? normalize(m) : n;
    }
  }
  inset = max(-d, 0.0);
  normal = n;
  edge = max(inset - max(lost - (nearest - d), 0.0), 0.0);
}

float shineAcross(float a, float b) {  float sum = 0.0;
  float start = 0.0;
  for (int i = 0; i < 3; i++) {
    vec4 ends = uShineEnds[i];
    vec4 starts = vec4(start, ends.xyz);
    sum += dot(
      uShineShares[i],
      max(min(vec4(b), ends) - max(vec4(a), starts), 0.0)
    );
    start = ends.w;
  }
  return sum / max(b - a, 1e-4);
}

float shineAround(float turn) {
  vec4 startTurns = uShineTurns[0];
  vec4 lastTurns = uShineTurns[1];
  vec4 startLit = uShineLit[0];
  vec4 lastLit = uShineLit[1];
  vec4 firstEnds = vec4(startTurns.yzw, lastTurns.x);
  vec3 lastEnds = lastTurns.yzw;
  vec4 firstRise = vec4(startLit.yzw, lastLit.x) - startLit;
  vec3 lastRise = lastLit.yzw - lastLit.xyz;
  return startLit.x
      + dot(firstRise, clamp(
          (turn - startTurns) / max(firstEnds - startTurns, 1e-5), 0.0, 1.0))
      + dot(lastRise, clamp(
          (turn - lastTurns.xyz) / max(lastEnds - lastTurns.xyz, 1e-5),
          0.0,
          1.0
        ));
}

void main() {
  vec2 point = uFrame.xy + FlutterFragCoord().xy * uFrame.zw;
  vec2 halfSize = uShape.xy * 0.5;
  float halfMinor = min(halfSize.x, halfSize.y);
  vec2 centered = point - halfSize;
  float inset;
  vec2 normal;
  float edge;
  bool lit = uEdge.x > 0.0 || uRim.w > 0.0 || uLight.x > 0.0;
  float traced = max(
    lit ? kLine + uLight.y : 0.0,
    uShineLit[0].x > 0.0 ? uShineEnds[2].w : 0.0
  );
  if (uOutlined > 1.5) {
    gooGeometry(point, traced, inset, normal, edge);
  } else if (uOutlined > 0.5) {
    outlineGeometry(centered, inset, normal);
    edge = inset;
  } else {
    vec2 side = step(0.0, centered);
    float radius = min(
      mix(
        mix(uCorners.x, uCorners.y, side.x),
        mix(uCorners.w, uCorners.z, side.x),
        side.y
      ),
      halfMinor
    );
    inset = max(-roundedBoxDistance(centered, halfSize, radius), 0.0);
    normal = roundedBoxNormal(centered, halfSize, radius);
    edge = inset;
    if (traced > 0.0 && inset < traced + uTexels.x + kCornerGap * radius) {
      edge = max(cornerInset(centered, halfSize), 0.0);
    }
  }

  bool lens = uOptics.x < 0.0;
  float bevel = max(min(uShape.z, halfMinor * 0.5), 1e-3);
  float rise = 1.0 - clamp(inset / bevel, 0.0, 1.0);
  vec2 shift;
  if (lens) {
    shift = normal * -uOptics.x * smoothstep(0.0, bevel, inset)
        * (1.0 - smoothstep(bevel, halfMinor, inset));
  } else {
    float depth = min(uOptics.x, halfMinor) * (1.0 - sqrt(1.0 - rise * rise));
    shift = -normal * depth;
  }

  float frost = uShape.w + uEdge.z * rise * rise;
  vec4 base = sampleFrosted(point + shift, frost);
  if (uEdge.y > 0.0 && inset < kPartReach) {
    vec2 part = normal.yx * 0.5 * uEdge.y
        * (0.6 + 0.4 * abs(normal.y) * max(1.0 - inset / kPartHold, 0.0))
        * (1.0 - smoothstep(kPartHold, kPartReach, inset));
    vec4 red = sampleFrosted(point + shift + part, frost);
    vec4 blue = sampleFrosted(point + shift - part, frost);
    // At the edge of content drawn alone a channel reaches past the others,
    // so the cover is the widest of them and each channel short of it shows
    // the ground for the rest; left empty it would composite as black.
    vec3 covers = vec3(red.a, base.a, blue.a);
    float widest = max(base.a, max(red.a, blue.a));
    base = vec4(
      vec3(red.r, base.g, blue.b) + (widest - covers) * uGround,
      widest
    );
  }
  if (uHaze > 0.0) {
    base = mix(base, sampleHaze(point + shift), uHaze);
  }
  base = veiled(base);
  float alpha = base.a;
  vec3 color = base.rgb / max(alpha, 1e-4);
  color = mix(vec3(dot(color, kLuma)), color, uOptics.y) * uOptics.z;
  color *= 1.0 - uLight.z * abs(normal.x) * exp(-inset / kEndShade);

  float clash = 0.0;
  if (uGlow.w != 0.0) {
    vec4 behind = sampleBehind(halfSize)
        + sampleBehind(halfSize * vec2(0.4, 0.6))
        + sampleBehind(halfSize * vec2(1.6, 0.6))
        + sampleBehind(halfSize * vec2(0.4, 1.4))
        + sampleBehind(halfSize * vec2(1.6, 1.4));
    behind = veiled(behind * 0.2);
    float behindLuma = dot(behind.rgb / max(behind.a, 1e-4), kLuma);
    clash = clamp(
      (sign(uGlow.w) * (dot(uTint.rgb, kLuma) - behindLuma) - 0.3) / 0.5,
      0.0,
      1.0
    );
  }
  float cover = uTint.a + (1.0 - uTint.a) * clash * abs(uGlow.w);
  float coverage = alpha * (1.0 - cover) + cover;
  vec3 glass = color * alpha * (1.0 - cover) + uTint.rgb * cover;

  float within = max(edge - kLine, 0.0);
  float facing;
  if (lens) {
    facing = smoothstep(0.65, 0.95, abs(normal.y));
  } else {
    float rise2 = normal.y * normal.y;
    float rise4 = rise2 * rise2;
    float rise16 = rise4 * rise4 * rise4 * rise4;
    facing = mix(rise2, 0.5 * rise2 * abs(normal.y) * (1.0 + rise16), uRim.y);
  }
  float band = clamp(1.0 - within / max(uLight.y, 1e-3), 0.0, 1.0);
  float tail = clamp(1.0 - max(inset - kLine, 0.0) / kRimTail, 0.0, 1.0);
  float shine = min(uLight.x * facing * mix(band, tail, uRim.x), 1.0);
  glass += (vec3(coverage) - (1.0 - uRim.z) * glass) * shine;

  float line = clamp((kLine - edge) / uTexels.x + 0.5, 0.0, 1.0);
  float across = abs(normal.x);
  float darken = mix(uEdge.x, uRim.w, across * across * across);
  if ((uEdge.x > 0.0 || uRim.w > 0.0) && line > 0.0) {
    vec4 under = veiled(sampleGlass(point));
    vec3 dark = max(under.rgb - kLineCap * under.a, 0.22 * under.rgb);
    glass = mix(glass, mix(under.rgb, dark, darken), line);
    coverage = mix(coverage, under.a, line);
  }

  vec2 toGlow = point - uGlow.xy;
  float reach = max(uGlowSpread.x * uGlowSpread.x, 1.0);
  glass += uGlow.z * coverage
      * mix(exp(-dot(toGlow, toGlow) / reach), 1.0, uGlowSpread.y);

  if (uShineLit[0].x > 0.0 && edge < uShineEnds[2].w + uTexels.x) {
    float turn = atan(abs(centered.x), abs(centered.y));
    float pixel = 0.5 * uTexels.x;
    glass += coverage * shineAround(turn)
        * shineAcross(max(edge - pixel, 0.0), edge + pixel);
  }

  fragColor = vec4(min(glass, vec3(coverage)), coverage);
}
