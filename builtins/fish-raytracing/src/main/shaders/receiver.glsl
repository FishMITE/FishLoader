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
    int tag = face | (min(shape, 63) << 3);
    if (grid.sun.w > 0.0 && dot(axis, grid.sun.xyz) > 0.0 && levels.y > 0.0) tag |= 512;
    if (grid.lights[0].w > 0.0 && levels.x > 0.0) tag |= 1024;
    if (grid.section.w != 0 && radius < 16.0) tag |= 2048;
    if (tag >= 512) surface = vec4(gridPosition + axis * (delta + bias), float(tag));
}
