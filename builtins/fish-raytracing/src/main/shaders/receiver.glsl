// LOCAL_LIGHTS
// Only full, occupied neighbors over the ground plane can darken its edges.
float groundContact(ivec3 above, vec2 f) {
    const ivec3 stepDir[4] = ivec3[4](ivec3(-1,0,0), ivec3(1,0,0), ivec3(0,0,-1), ivec3(0,0,1));
    vec4 weight = 1.0 - smoothstep(vec4(0), vec4(.63), vec4(f.x, 1.0-f.x, f.y, 1.0-f.y));
    float dark = 0.0;
    for (int i = 0; i < 4; i++) {
        if (weight[i] <= 0.0) continue;
        ivec3 neighbor = above + stepDir[i];
        int bounds;
        int slot = pageSlot(neighbor >> 4, bounds);
        if (slot < 0) continue;
        ivec3 q = neighbor & 15;
        int bit = q.x + 16 * (q.z + 16 * q.y);
        if ((grid.pages[slot].words[bit >> 5] & (1u << (bit & 31))) == 0u) continue;
        int shape = shapeCode(slot, bit);
        if (shape == 0 || shape >= 64) dark += weight[i];
    }
    return min(1.0, dark);
}

// Only the cinematic G-buffer uses this layout. Zero is background, negative tags
// are shaded at full resolution but never feed the sparse ray histories.
void recordReceiver(vec3 geometric, vec3 base, float fogVisibility) {
    vec3 eyeRay = gridPosition - grid.offset.xyz - grid.inverseView[3].xyz;
    vec3 n = geometric * inversesqrt(max(dot(geometric, geometric), 1e-24));
    if (dot(n, eyeRay) > 0.0) n = -n;
    vec3 axis = round(n);
    bool aligned = dot(axis, axis) == 1.0 && dot(axis, n) > .9999;
    // Approximate the directional factors baked into legacy block vertices.
    // Keep AO, biome tints and the texture. Never divide by the lightmap.
    float shade = !aligned ? 1.0 : axis.y > 0.0 ? 1.0 : axis.y < 0.0 ? .5 : axis.x != 0.0 ? .6 : .8;
    vec2 levels = clamp((lightCoord * 16.0 - .5) / 15.0, 0.0, 1.0);
    skyEnergy = vec4(min(base / shade, vec3(1)), levels.y);
    // Octahedral encoding stores inclined surfaces too (grass, rails, crossed sprites).
    vec2 oct = n.xy / max(dot(abs(n), vec3(1)), 1e-7);
    if (n.z < 0.0) oct = (1.0 - abs(oct.yx)) * mix(vec2(-1), vec2(1), greaterThanEqual(oct, vec2(0)));
    localEnergy = vec4(levels.x, fogVisibility, oct * .5 + .5);
    surface = vec4(gridPosition, -1);
    float radius = length(gridPosition - grid.offset.xyz);
    if (!aligned && blade >= 0.0) {
        // Preserve blade height in the tag fraction for wind reprojection.
        // A negative tag uses the sky level beyond the grid and after sunset.
        float height = grid.palette[35].w > 0.0 ? .5 * clamp(blade, 0.0, 1.0) : 0.0;
        surface.w = grid.sun.w > 0.0 && levels.y > 0.0 && radius < 32.0 ? float(bladeTag) + height : -2.0;
        skyEnergy.rgb *= mix(.66, 1.0, smoothstep(.0, .72, blade));
        return;
    }
    if (!aligned || radius >= 42.0) return;
    ivec3 cell = ivec3(floor(gridPosition - axis * bias));
    float plane = dot(gridPosition, axis);
    float delta = round(plane * 16.0) / 16.0 - plane;
    if (abs(delta) >= bias || occupancy(cell) != 1) return;
    int bounds;
    int slot = pageSlot(cell >> 4, bounds);
    ivec3 p = cell & 15;
    int shape = shapeCode(slot, p.x + 16 * (p.z + 16 * p.y));
    int face = int(dot(abs(axis), vec3(1, 2, 3))) + (dot(axis, vec3(1)) < 0.0 ? 3 : 0);
    // Six history bits. Keep distinct full-cube materials, group partial shapes by type.
    int kind = shape >= 64 ? min(shape - 64, 31) : shape == 0 ? 0
            : shape < 16 ? 32 + shape : shape < 32 ? 48 : shape < 48 ? 49 : 50;
    int tag = face | (kind << 3);
    bool leaf = grid.palette[35].x > 0.0 && shape >= 1 && shape <= 4;
    if (grid.sun.w > 0.0 && (leaf || dot(axis, grid.sun.xyz) > 0.0) && levels.y > 0.0) tag |= 512;
    if (grid.palette[35].z > 0.0 && axis.y > 0.0 && (kind == 3 || kind == 4) && radius < 20.0) {
        float contact = groundContact(cell + ivec3(0,1,0), fract(gridPosition.xz));
        skyEnergy.rgb *= 1.0 - .28 * contact * (1.0 - smoothstep(12.0, 20.0, radius));
    }
    vec3 origin = gridPosition + axis * (delta + bias);
    if (grid.offset.w < 0.0 ? grid.emitters[lightBase(origin)] != 0u
                            : grid.lights[0].w > 0.0 && levels.x > 0.0) tag |= 1024;
    if (grid.section.w != 0 && radius < 16.0) tag |= 2048;
    if (tag < 512) return;
    surface = vec4(origin, float(tag));
    // Store the actual sprite texel in the spare fraction bits of the
    // float tag. Zero means no matching sprite (e.g. a log's cut end).
    if (grid.palette[31].z > 0.0 && kind > 0 && kind < 31 && grid.materialMaps[kind] != 0u) {
        vec4 rect = grid.palette[kind];
        vec2 uv = texCoord.xy / texCoord.z;
        if (all(greaterThan(rect.zw, rect.xy)) && all(greaterThanEqual(uv, rect.xy)) &&
                all(lessThanEqual(uv, rect.zw))) {
            ivec2 q = clamp(ivec2((uv - rect.xy) / (rect.zw - rect.xy) * 32.0), ivec2(0), ivec2(31));
            surface.w += float(1 + q.x + 32 * q.y) / 2048.0;
        }
    }
}
