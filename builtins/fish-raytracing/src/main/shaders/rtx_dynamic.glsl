// RtxDynamicScene.Upload.write. Header, 16 light records, previous clip, world + hand triangle rows, then BGRA texels.
// Keep the descriptor after the SDK-specific guides so the original guide ABI stays unchanged.
#ifdef RTX_SDK
layout(set=3,binding=16,std430) readonly buffer Actors { uint actor[]; };
#else
layout(set=3,binding=6,std430) readonly buffer Actors { uint actor[]; };
#endif

const uint modelHeader = 148u;
const uint modelStride = 20u;

uint modelRow(uint instance, uint primitive) {
    return modelHeader + modelStride * (primitive + (instance == actor[0] ? 0u : actor[1]));
}

vec3 actorPoint(uint offset) {
    return uintBitsToFloat(uvec3(actor[offset],actor[offset+1u],actor[offset+2u]));
}

vec2 actorUV(uint i) { return uintBitsToFloat(uvec2(actor[i],actor[i+1u])); }

vec4 actorColor(uint row, vec3 w, out vec2 uv) {
    uv = w.x * actorUV(row+1u) + w.y * actorUV(row+4u) + w.z * actorUV(row+7u);
    uint skin = actor[2] + (actor[row+10u] & 0x00ffffffu);
    uvec2 size = uvec2(actor[skin], actor[skin+1u]);
    uvec2 xy = min(uvec2(fract(uv)*vec2(size)), size-1u);
    vec4 texel = unpackUnorm4x8(actor[skin+2u+xy.x+xy.y*size.x]).bgra;
    vec4 tint = w.x * unpackUnorm4x8(actor[row+3u]) + w.y * unpackUnorm4x8(actor[row+6u])
              + w.z * unpackUnorm4x8(actor[row+9u]);
    return tint * texel;
}
