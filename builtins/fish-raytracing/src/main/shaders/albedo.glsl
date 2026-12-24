// Reuse the chunk atlas. The palette has side sprites for common opaque blocks.
// Other shapes still produce silhouettes, using a neutral or wood approximation.
vec3 voxelAlbedo(ivec4 material, vec3 hit, vec3 direction) {
    int code = material.w;
    bool leaves = code >= 1 && code <= 4;
    int index = code > 64 && code < 79 ? code - 64 : code >= 16 && code < 32 ? 8 : 1;
#ifdef CINEMATIC
    if (code >= 80 && code <= 94 && grid.palette[31].x > 0.0) index = code - 64;
#endif
    vec4 rect = leaves ? grid.leaves[code - 1] : grid.palette[index];
    if (any(lessThanEqual(rect.zw, rect.xy))) return vec3(.48);
    vec2 uv = faceUV(hit - vec3(material.xyz), direction);
#ifdef CINEMATIC
    if (leaves && grid.palette[35].y > 0.0) uv = flutter(uv, hit);
#endif
    vec3 color = textureLod(baseTexture, mix(rect.xy, rect.zw, clamp(uv, .01, .99)), 0.0).rgb;
    return leaves ? color * vec3(.48, .75, .30) : color;
}
