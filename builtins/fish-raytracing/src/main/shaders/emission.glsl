vec3 emission(uint kind) {
    if (kind == 1u) return vec3(2.70, 1.08, .31); // wood torch
    if (kind == 2u) return vec3(1.9, .035, .012); // redstone
    if (kind == 3u) return vec3(4.6, .69, .065); // lava
    if (kind == 4u) return vec3(3.1, .88, .12);
    if (kind == 5u) return vec3(2.6, 2.17, 1.32); // glowstone
    if (kind == 6u) return vec3(3.1, 1.36, .24);
    if (kind == 7u) return vec3(2.4, .49, .08);
    if (kind == 8u) return vec3(2.5, 1.65, .86);
    return vec3(1.9, 1.58, 1.2);
}
