// Four short rays in the face's tangent directions. The origin is in the
// near probe's air cell, bias away from a full cube. At this radius a ray
// cannot cross a second plane, so a single shape test suffices.
float contactRay(vec3 p, vec3 axis, ivec3 cell, vec3 tangent, float edge) {
    const float reach = .65;
    float entry = edge / .8;
    if (entry >= reach) return 0.0;
    ivec3 neighbor = cell + ivec3(tangent);
    int bounds;
    int slot = pageSlot(neighbor >> 4, bounds);
    if (slot < 0) return 0.0;
    ivec3 q = neighbor & 15;
    int bit = q.x + 16 * (q.z + 16 * q.y);
    if ((grid.pages[slot].words[bit >> 5] & (1u << (bit & 31))) == 0u) return 0.0;
    int shape = shapeCode(slot, bit);
    vec3 ray = .6 * axis + .8 * tangent;
    float hit = hitShape(shape, p, p - vec3(neighbor), ray, entry, reach);
    return 1.0 - smoothstep(.0, reach, hit);
}

float nearVisibility(vec3 p, vec3 axis, int kind) {
    // The terrain pass already applies a root contact term to these faces.
    if (grid.palette[35].z > 0.0 && axis.y > 0.0 && (kind == 3 || kind == 4)) return 1.0;
    ivec3 cell = ivec3(floor(p));
    vec3 u = abs(axis.yzx), v = abs(axis.zxy);
    vec2 f = vec2(dot(fract(p), u), dot(fract(p), v));
    float blocked = contactRay(p, axis, cell, u, 1.0 - f.x) + contactRay(p, axis, cell, -u, f.x)
                  + contactRay(p, axis, cell, v, 1.0 - f.y) + contactRay(p, axis, cell, -v, f.y);
    return 1.0 - .20 * blocked;
}
