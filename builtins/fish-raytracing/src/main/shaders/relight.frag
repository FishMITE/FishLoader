#version 460
#define DETAILED
#define TRACE_COMPOSITE
// VOXEL_SOURCE
// HISTORY_SOURCE
layout(push_constant) uniform Frame { mat4 inverseClip; vec4 environment; vec4 settings; } frame;
layout(location=0) out vec4 hdr;
// ATMOSPHERE

void gatherLighting(ivec2 p, vec4 s, vec3 n, out vec2 occlusion, out vec3 bounce) {
    occlusion = vec2(0);
    bounce = vec3(0);
    if (s.w <= 0.0) return;
    uint tag = uint(s.w);
    float total = 0;
    for (int i = 0; i < 9; i++) {
        ivec2 q = p / 2 + ivec2(i % 3, i / 3) - 1;
        if (any(lessThan(q, ivec2(0))) || any(greaterThanEqual(q, imageSize(result)))) continue;
        uvec4 h = imageLoad(result, q);
        if (!matches(h, s.xyz, n, tag)) continue;
        vec3 delta = historyPoint(h, tag) - s.xyz;
        vec2 offset = vec2(q * 2 - p) + .5;
        float w = 1.0 / (1.0 + .45 * dot(offset, offset) + 64.0 * dot(delta, delta));
        occlusion += w * weights(h.w);
        if ((tag & bounceBit) != 0u) bounce += w * radiance(h);
        total += w;
    }
    if (total > 0.0) {
        occlusion /= total;
        bounce /= total;
    }
}

vec3 unpackNormal(vec2 oct) {
    vec2 f = oct * 2.0 - 1.0;
    vec3 n = vec3(f, 1.0 - abs(f.x) - abs(f.y));
    n.xy -= clamp(-n.z, 0.0, 1.0) * sign(f);
    return normalize(n);
}

void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec4 s = texelFetch(surfaces, p, 0);
    vec3 eye = grid.inverseView[3].xyz;
    float angle = frame.environment.x;
    vec3 sun = celestial(angle);
    float rain = clamp(frame.environment.y, 0.0, 1.0);
    float moon = clamp(frame.environment.z, 0.0, 1.0);
    if (s.w == 0.0) {
        vec2 ndc = gl_FragCoord.xy / vec2(textureSize(surfaces, 0)) * 2.0 - 1.0;
        vec4 point = frame.inverseClip * vec4(ndc.x, -ndc.y, 0, 1);
        vec3 ray = normalize(point.xyz - eye * point.w);
        // Retain MITE moon phases, special moons and stars after twilight.
        hdr = vec4(skyDome(ray, sun, rain, moon, frame.environment.w), smoothstep(-.16, .015, sun.y));
        return;
    }

    vec4 diffuse = texelFetch(sky, p, 0);
    vec4 light = texelFetch(localLight, p, 0);
    vec3 albedo = pow(diffuse.rgb, vec3(2.2));
    vec3 n = s.w > 0.0 ? surfaceAxis(uint(s.w)) : unpackNormal(light.zw);
    vec3 viewRay = s.xyz - grid.offset.xyz - eye;
    float distance = max(length(viewRay), .001);
    vec3 d = viewRay / distance;
    vec2 occlusion;
    vec3 bounce;
    gatherLighting(p, s, n, occlusion, bounce);

    // The two legacy light levels are visibility hints, not display colors.
    float openSky = diffuse.a * diffuse.a;
    float day = smoothstep(-.13, .48, sun.y);
    vec3 room = vec3(.0025, .003, .004);
    vec3 ambient = mix(vec3(.021, .032, .055) * (.6 + moon), vec3(.205, .287, .43), day);
    ambient += vec3(.085, .056, .082) * smoothstep(-.14, .04, sun.y) * (1.0 - day);
    ambient = mix(ambient, vec3(.20, .23, .27) * (day + .025), rain);
    ambient *= openSky * (.70 + .30 * n.y);
    vec3 direct = beam(sun, rain) * max(dot(n, sun), 0.0) * (1.0 - occlusion.x)
            * smoothstep(.24, .94, diffuse.a);
    vec3 torch = vec3(2.45, 1.02, .30) * pow(light.x, 3.6) * (1.0 - occlusion.y);
    vec3 color = albedo * (room + ambient + direct + torch + 1.65 * bounce);

    float haze = 1.0 - light.y * exp(-max(distance - 6.0, 0.0) * (.00078 + rain * .007));
    // The bright forward lobe is visible in air, but must not illuminate sealed caves.
    vec3 air = min(scatteredSky(d, sun, rain, moon), vec3(1.55, 1.0, .92));
    haze *= mix(openSky, 1.0, 1.0 - light.y);
    hdr = vec4(mix(color, air, haze), 1.0);
}
