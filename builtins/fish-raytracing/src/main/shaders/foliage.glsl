// Reserved kind 63, upward axis, solar only. Crossed grass never enters GI history.
const float bladeSway = .105;
const uint bladeTag = (63u << 3) | 2u | 512u;

// Both the block phase and the 800-tick clock wrap by whole cycles.
// Work in section-relative coordinates so distant and negative chunks agree.
vec2 breezeAt(vec3 point, float clock) {
    vec2 p = (point.xz + vec2(grid.section.xz & 15) * 16.0) / 256.0;
    vec2 phase = vec2(dot(p, vec2(19, 9)), dot(p, vec2(37, -23))) + vec2(15, 27) * clock;
    vec2 wave = sin(6.2831853 * phase);
    vec3 delta = point - grid.offset.xyz;
    return vec2(.72 * wave.x + .28 * wave.y, .38 * wave.x - .24 * wave.y)
            * (1.0 - smoothstep(256.0, 1024.0, dot(delta, delta)));
}

vec2 breeze(vec3 point) {
    return breezeAt(point, grid.palette[15].w);
}

bool vegetation(uint tag) {
    uint kind = (tag >> 3) & 63u;
    return tag == bladeTag || (kind >= 33u && kind <= 36u);
}

vec2 flutter(vec2 uv, vec3 point) {
    // Pin all four sprite edges. The cutout stays inside the same atlas rectangle.
    return uv + .052 * breeze(point) * (4.0 * uv * (1.0 - uv));
}

#ifdef GBUFFER
bool insideSprite(vec2 uv, vec4 rect) {
    return all(greaterThan(rect.zw, rect.xy)) && all(greaterThanEqual(uv, rect.xy))
            && all(lessThanEqual(uv, rect.zw));
}
#endif
