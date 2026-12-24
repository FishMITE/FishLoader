// A history texel stores the selected receiver's position, face/shape,
// visibility weights and sample count. Keep the tag in integer bits.
layout(set=2, binding=0) uniform sampler2D surfaces;
#ifdef TRACE_COMPUTE
#ifdef QUALITY
layout(set=2, binding=1) uniform sampler2D sky;
#endif
layout(set=2, binding=3, rgba32ui) readonly uniform uimage2D previous;
layout(set=2, binding=4, rgba32ui) writeonly uniform uimage2D result;
#else
layout(set=2, binding=1) uniform sampler2D sky;
layout(set=2, binding=2) uniform sampler2D localLight;
layout(set=2, binding=4, rgba32ui) readonly uniform uimage2D result;
#endif

vec3 surfaceAxis(uint tag) {
    uint face = tag & 7u;
    vec3 axis = vec3(0);
    axis[int((face - 1u) % 3u)] = face <= 3u ? 1.0 : -1.0;
    return axis;
}

vec2 weights(uint packedValue) {
    return vec2((packedValue >> 12) & 255u, (packedValue >> 20) & 255u) / 255.0;
}

// GI receivers are inside a 16-block radius of a [0,16) offset. Twenty
// bits at 1/8192 block precision leave twelve bits per radiance channel.
const uint bounceBit = 2048u;

#ifdef CINEMATIC
// Combine secondary and directly visible local irradiance in a square-root
// encoding. Local light receivers also fit in the [-64,64) position range.
const uint radianceBits = 3072u;
#if !defined(PROBE_UPDATE) && !defined(FILTER_DIFFUSE)
vec3 unpackSpecular(uint bits) {
    vec3 x = vec3(uvec3(bits, bits >> 10, bits >> 20) & 1023u) * (4.0 / 1023.0);
    return x * x;
}
#ifdef TRACE_COMPUTE
layout(set=2, binding=7, r32ui) uniform uimage2D specular;
int reflectionStride() {
#ifdef SPLIT_DENOISE
    return imageSize(specular).y - 3 * imageSize(result).y;
#else
    return imageSize(specular).y - imageSize(result).y;
#endif
}
void storeSpecular(ivec2 tile, vec3 rgb, uint kind) {
    uvec3 q = uvec3(round(sqrt(clamp(rgb / 16.0, 0.0, 1.0)) * 1023.0));
    tile.y += (camera.frame.x & 1) * reflectionStride();
    uint word = q.x | (q.y << 10) | (q.z << 20) | (kind << 30);
    imageStore(specular, tile, uvec4(word, 0, 0, 0));
}
#else
layout(set=2, binding=7, r32ui) readonly uniform uimage2D specular;
#endif
#endif
#else
const uint radianceBits = bounceBit;
#endif

vec3 radiance(uvec4 data) {
#ifdef CINEMATIC
    vec3 x = vec3(data.xyz >> 20) * (4.0 / 4095.0);
    return x * x;
#else
    return vec3(data.xyz >> 20) / 4095.0;
#endif
}

vec3 historyPoint(uvec4 sampleData, uint tag) {
    return (tag & radianceBits) != 0u
            ? vec3(sampleData.xyz & 0xfffffu) / 8192.0 - 64.0
            : uintBitsToFloat(sampleData.xyz);
}

bool matches(uvec4 sampleData, vec3 position, vec3 axis, uint tag) {
    if ((sampleData.w & 4095u) != tag) return false;
    vec3 diff = historyPoint(sampleData, tag) - position;
#if defined(CINEMATIC) && !defined(FILTER_DIFFUSE)
    if (tag == bladeTag) return dot(diff, diff) < .0625;
#endif
    return abs(dot(diff, axis)) < .003 && dot(diff, diff) < .25;
}
