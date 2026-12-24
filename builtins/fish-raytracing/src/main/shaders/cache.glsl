// Six axis-aligned cosine lobes per site. Each update owns exactly one slot.
// World keys stay integral, even at the limits of the Minecraft world.
// key.w packs batches in bits 0..7. Adaptive near sites also keep the
// next sample phase in 8..15 and a smoothed deviation in 16..27.
const int batchMask = 255;
struct Probe {
    ivec4 key; // world lattice coordinate, packed state
    vec4 light;
};
layout(set=2, binding=8, std430) buffer LightingCache {
#ifdef SUBCELL_PROBES
    Probe sites[4096 * 6 * 5];
#elif defined(NEAR_PROBES)
    Probe sites[4096 * 6 * 2];
#else
    Probe sites[4096 * 6];
#endif
    uvec2 reservoirs[]; // two disjoint half-resolution slabs
} cache;

int probeSlot(ivec3 key, int face) {
    ivec3 p = key & 15;
    return p.x + 16 * (p.z + 16 * (p.y + 16 * face));
}

#ifdef NEAR_PROBES
// Face center, 1/8 block into the adjacent air cell.
vec3 nearOrigin(ivec3 cell, vec3 axis) {
    return vec3(cell) + .5 - .375 * axis;
}
#endif

uint rejectedHistory(vec3 p) {
    ivec3 s = (grid.section.xyz + ivec3(floor(p / 16.0))) & 7;
    return grid.rejectHistory[s.x + 8 * (s.z + 8 * s.y)];
}

bool cleanSection(vec3 p) {
    return (rejectedHistory(p) & 1u) == 0u;
}

#ifndef PROBE_UPDATE
#ifdef NEAR_PROBES
bool usedNearSite = false;
#ifdef SUBCELL_PROBES
bool oddProbePhase = false;
#endif

#ifdef NEAR_AO
// A warm site certifies known air and a backing cube on this plane.
// For diagonal interpolation require both side sites to rule out corner leaks.
bool readNearSite(ivec3 key, int face, vec3 u, vec3 v, out vec4 value) {
#ifdef SUBCELL_PROBES
    // Tangent coordinates are doubled. Split the low bits from the
    // signed world key before looking up the owning air cell.
    vec3 bits = vec3(key & 1);
    int quadrant = int(dot(bits, u + 2.0 * v));
    key = mix(key, key >> 1, greaterThan(u + v, vec3(0)));
    face += 6 * quadrant;
#endif
    Probe site = cache.sites[probeSlot(key, face)];
    if ((site.key.w & batchMask) < 8 || any(notEqual(key, site.key.xyz))) return false;
#ifdef SUBCELL_PROBES
    if (camera.sectionDelta.w == 5.0) oddProbePhase = (site.key.w & 256) != 0;
#endif
    value = site.light;
    return true;
}

bool filteredNearBounce(vec3 p, vec3 axis, uint tag, out vec3 light, out float skyWeightAtSite) {
    int face = 6 + int(tag & 7u) - 1;
    vec3 u = abs(axis.yzx), v = abs(axis.zxy);
    ivec3 scale = ivec3(1);
#ifdef SUBCELL_PROBES
    scale += ivec3(u + v);
#endif
    vec3 local = p * vec3(scale);
    ivec3 key = grid.section.xyz * 16 * scale + ivec3(floor(local));
    vec2 uv = vec2(dot(local, u), dot(local, v));
    vec4 center, sideU, sideV, diagonal;
    if (!readNearSite(key, face, u, v, center)) return false;
#ifdef SUBCELL_PROBES
    // Inspect only the center site. Neighboring quadrants update at different rates.
    if (camera.sectionDelta.w == 5.0) {
        usedNearSite = true;
        light = center.rgb;
        skyWeightAtSite = center.w;
        return true;
    }
#endif
    vec2 d = fract(uv) - .5;
    ivec3 du = ivec3(u * sign(d.x)), dv = ivec3(v * sign(d.y));
    vec2 f = abs(d);
    vec2 a = 1.0 - f;
    float weight = a.x * a.y;
    vec4 sum = center * weight;
    bool validU = readNearSite(key + du, face, u, v, sideU);
    bool validV = readNearSite(key + dv, face, u, v, sideV);
    if (validU) { sum += sideU * (f.x * a.y); weight += f.x * a.y; }
    if (validV) { sum += sideV * (a.x * f.y); weight += a.x * f.y; }
    if (validU && validV && readNearSite(key + du + dv, face, u, v, diagonal)) {
        sum += diagonal * (f.x * f.y);
        weight += f.x * f.y;
    }
    light = sum.rgb / weight;
    skyWeightAtSite = sum.w / weight;
    usedNearSite = true;
    return true;
}
#else
bool nearBounce(vec3 p, vec3 axis, uint tag, vec3 shift, out vec3 light, out float skyWeightAtSite) {
    // Round only in the tangent plane. A displaced sample must still be
    // connected through known air, including across a diagonal corner.
    ivec3 cell = ivec3(floor(p + (shift - .5) * (1.0 - abs(axis))));
    ivec3 key = grid.section.xyz * 16 + cell;
    Probe site = cache.sites[probeSlot(key, 6 + int(tag & 7u) - 1)];
    if (site.key.w < 8 || any(notEqual(key, site.key.xyz))) return false;
    vec3 delta = nearOrigin(cell, axis) - p;
    float d = length(delta);
    if (dot(delta, axis) <= 0.0 || traceVoxel(p, delta / d, d) < d) return false;
    light = site.light.rgb;
    skyWeightAtSite = site.light.w;
    usedNearSite = true;
    return true;
}
#endif
#endif

bool cachedBounce(vec3 p, vec3 axis, uint tag, uint seed, out vec3 light, out float skyWeightAtSite) {
    float fade = 1.0 - smoothstep(12.0, 16.0, length(p - grid.offset.xyz));
    // Stochastic linear interpolation in the two tangential directions. Always
    // choose a site in front of the receiver and trace the connecting segment.
    vec3 lattice = (p - .5) * .5;
    vec3 shift = fract(vec3(.754877666, .569840296, .414213562) * float(camera.frame.x)
                    + vec3(seed & 255u, (seed >> 8) & 255u, (seed >> 16) & 255u) / 256.0);
#ifdef NEAR_PROBES
    // Choose one level per sample. Fade to the coarse grid before the
    // fine ring boundary. A rejected fine sample traces at the receiver.
    float distanceToEye = length(p - grid.offset.xyz);
    float choice = fract(float(seed >> 8) / 16777216.0 + float(camera.frame.x) * .61803399);
    if (distanceToEye < 7.0 && choice >= smoothstep(5.0, 7.0, distanceToEye)
            && ((tag >> 3) & 63u) < 32u) {
#ifdef NEAR_AO
        return filteredNearBounce(p, axis, tag, light, skyWeightAtSite);
#else
        return nearBounce(p, axis, tag, shift, light, skyWeightAtSite);
#endif
    }
#endif
    ivec3 cell = ivec3(floor(lattice + mix(shift, max(axis, vec3(0)), abs(axis))));
    ivec3 key = grid.section.xyz * 8 + cell;
    Probe site = cache.sites[probeSlot(key, int(tag & 7u) - 1)];
    if (site.key.w < 8 || any(notEqual(key, site.key.xyz))) return false;
    vec3 delta = vec3(cell * 2) + .5 - p;
    float d = length(delta);
    if (dot(delta, axis) <= 0.0 || d >= 2.25 || traceVoxel(p, delta / d, d) < d) return false;
    light = site.light.rgb * fade;
    skyWeightAtSite = site.light.w;
    return true;
}
#endif
