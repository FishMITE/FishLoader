// The last two planes in binding 7 alternate with the geometry history.
// Bits 0..26 hold the radiance payload, 27..29 age minus one, 30 strongest
// light visible, 31 stochastic (a residual group has multiple contributors).
#ifdef FILTER_DIFFUSE
layout(set=2, binding=7, r32ui) readonly uniform uimage2D specular;
layout(push_constant) uniform FilterFrame { layout(offset=80) ivec4 frame; } camera;
#endif
const uint noisyLight = 1u << 31;
const uint primaryVisible = 1u << 30;
const uint lightClass = noisyLight | primaryVisible;

// Reserve the highest blue code on sampled receivers. For a grid of one
// emission type, store that type and a 14-bit red intensity instead of RGB.
// All current emission colors have red as their strongest component.
const uint scalarTag = 511u << 18;
const uint kindMask = 15u << 14;

bool scalarLight(uint word) { return (word & (scalarTag | noisyLight)) == (scalarTag | noisyLight); }
float localIntensity(uint word) {
    float x = float(word & 16383u) * (4.0 / 16383.0);
    return x * x;
}
vec3 localTint(uint word) {
    vec3 color = emission((word >> 14) & 15u);
    return color / color.r;
}

ivec2 localAddress(ivec2 tile, int frame) {
    tile.y += imageSize(specular).y - (2 - (frame & 1)) * imageSize(result).y;
    return tile;
}

vec3 localRGB(uint word) {
    vec3 rgb = vec3(uvec3(word, word >> 9, word >> 18) & 511u) * (4.0 / 511.0);
    return rgb * rgb;
}

#ifndef FILTER_DIFFUSE
uint localFlags = 0u;
uint localAge = 0u;
uint localType = 0u;

void storeLocal(ivec2 tile, vec3 rgb) {
    uint word = localFlags | (localAge << 27);
    if (localType != 0u) {
        float x = sqrt(clamp(rgb.r / 16.0, 0.0, 1.0));
        word |= localType | uint(round(x * 16383.0));
    } else {
        uvec3 q = uvec3(round(sqrt(clamp(rgb / 16.0, 0.0, 1.0)) * 511.0));
        if ((word & noisyLight) != 0u) q.z = min(q.z, 510u);
        word |= q.x | (q.y << 9) | (q.z << 18);
    }
    imageStore(specular, localAddress(tile, camera.frame.x), uvec4(word, 0, 0, 0));
}

// Geometry, tag, edits and camera cuts were checked by the reprojection pass.
// Singleton groups are evaluated exactly every frame.
vec3 temporalLocal(ivec2 source, vec3 current, vec3 delta, float motion2) {
    if ((localFlags & noisyLight) == 0u || dot(delta, delta) > .0025 || motion2 > 64.0) return current;
    uint word = imageLoad(specular, localAddress(source, camera.frame.x ^ 1)).r;
    if ((word & lightClass) != localFlags) return current;
    uint oldType = scalarLight(word) ? word & (scalarTag | kindMask) : 0u;
    if (oldType != localType) return current;
    vec3 old = oldType != 0u ? localTint(word) * localIntensity(word) : localRGB(word);
    localAge = min(motion2 > 1.0 ? 2u : 7u, ((word >> 27) & 7u) + 1u);
    // Lengthen the tail only after eight consecutive compatible samples.
    float samples = localAge == 7u ? 12.0 : float(localAge + 1u);
    return mix(old, current, 1.0 / samples);
}
#endif
