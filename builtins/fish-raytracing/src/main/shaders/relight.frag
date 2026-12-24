#version 460
#define DETAILED
#define CINEMATIC
#define TRACE_COMPOSITE
// VOXEL_SOURCE
// HISTORY_SOURCE
// MATERIAL_SOURCE
layout(push_constant) uniform Frame { mat4 inverseClip; vec4 environment; vec4 settings; ivec2 extent; } frame;
// RESOLUTION
layout(location=0) out vec4 hdr;
// ATMOSPHERE
// SHAFT_SOURCE
layout(set=2, binding=6, r32f) readonly uniform image2D visibility;

float litSegments(ivec2 tile, uint prefix, float fraction) {
    tile = clamp(tile, ivec2(0), imageSize(visibility) - ivec2(2, 1));
    float column = imageLoad(visibility, tile + ivec2(1, 0)).r;
    uint mask = uint(abs(column));
    float lit = float(bitCount(mask & prefix)) + ((mask & (prefix + 1u)) != 0u ? fraction : 0.0);
    return column < 0.0 ? .08 * lit : lit;
}

vec3 shafts(vec3 d, float depth, vec3 sun, float rain) {
    if ((int(frame.settings.w) & 2) == 0 || depth >= shaftFadeEnd) return vec3(0);
    // Truncate every neighbor at this pixel's receiver before filtering across a silhouette.
    float samples = min(depth, shaftRange) / shaftStep;
    uint prefix = (1u << uint(samples)) - 1u;
    vec2 cell = (gl_FragCoord.xy - .5) / float(shaftTile) - .5;
    ivec2 q = ivec2(floor(cell + .5));
    vec2 f = cell - vec2(q);
    // Interpolate 2x2 box averages. Each staggered depth phase contributes
    // equally even when the pixel lies at a tile center.
    vec3 wx = vec3(.25 - .5 * f.x, .5, .25 + .5 * f.x);
    vec3 wy = vec3(.25 - .5 * f.y, .5, .25 + .5 * f.y);
    float lit = 0.0;
    for (int j = 0; j < 3; ++j)
        for (int i = 0; i < 3; ++i)
            lit += wx[i] * wy[j] * litSegments(q + ivec2(i - 1, j - 1), prefix, fract(samples));
    float mu = clamp(dot(d, sun), -1.0, 1.0);
    float phase = .24 + .24 * mu * mu + .38 * pow(1.25 - mu, -1.5);
    return beam(sun, rain) * phase * (1.0 - exp(-.009 * lit * shaftStep));
}

layout(set=2, binding=3, rgba32ui) readonly uniform uimage2D filtered;

bool gatherLighting(ivec2 p, vec4 s, vec3 n, out vec2 occlusion, out vec3 irradiance, out vec3 glossy) {
    occlusion = vec2(0);
    irradiance = vec3(0);
    glossy = vec3(0);
    if (s.w <= 0.0) return false;
    uint tag = uint(s.w);
    float total = 0;
    for (int i = 0; i < 9; i++) {
        ivec2 q = p / 2 + ivec2(i % 3, i / 3) - 1;
        if (any(lessThan(q, ivec2(0))) || any(greaterThanEqual(q, imageSize(result)))) continue;
        uvec4 h = skyTransport() ? imageLoad(filtered, q) : imageLoad(result, q);
        if (!matches(h, s.xyz, n, tag)) continue;
        vec3 delta = historyPoint(h, tag) - s.xyz;
        vec2 offset = vec2(q * 2 - p) + .5;
        float w = 1.0 / (1.0 + .45 * dot(offset, offset) + 64.0 * dot(delta, delta));
        occlusion += w * weights(h.w);
        if ((tag & radianceBits) != 0u) irradiance += w * radiance(h);
        if (grid.palette[31].x > 0.0 && (tag & radianceBits) != 0u) {
            ivec2 location = q + ivec2(0, int(frame.settings.z));
            glossy += w * unpackSpecular(imageLoad(specular, location).r);
        }
        total += w;
    }
    if (total > 0.0) {
        occlusion /= total;
        irradiance /= total;
        glossy /= total;
    } else if (tag == bladeTag || (grid.palette[35].x > 0.0 && materialIndex(tag) >= 33 && materialIndex(tag) <= 36)) {
        occlusion.x = 1.0;
    }
    return total > 0.0;
}

vec3 unpackNormal(vec2 oct) {
    vec2 f = oct * 2.0 - 1.0;
    vec3 n = vec3(f, 1.0 - abs(f.x) - abs(f.y));
    n.xy -= clamp(-n.z, 0.0, 1.0) * sign(f);
    return normalize(n);
}

void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    int phase = int(frame.settings.w) >> 4;
    ivec2 receiver = receiverAt(p, frame.extent, textureSize(surfaces, 0), phase);
    vec4 s = texelFetch(surfaces, receiver, 0);
    vec3 eye = grid.inverseView[3].xyz;
    float angle = frame.environment.x;
    vec3 sun = celestial(angle);
    float rain = clamp(frame.environment.y, 0.0, 1.0);
    float moon = clamp(frame.environment.z, 0.0, 1.0);
    if (s.w == 0.0) {
        vec2 uv = phase == 0 ? gl_FragCoord.xy / vec2(frame.extent)
                : (vec2(receiver) + .5) / vec2(textureSize(surfaces, 0));
        vec2 ndc = uv * 2.0 - 1.0;
        vec4 point = frame.inverseClip * vec4(ndc.x, -ndc.y, 0, 1);
        vec3 direction = point.xyz - eye * point.w;
        // An odd-sized orthographic target has a pixel at the eye itself.
        vec3 ray = dot(direction, direction) > 1e-12 ? normalize(direction) : -grid.inverseView[2].xyz;
        // Retain MITE moon phases, special moons and stars after twilight.
        vec3 dome = skyDome(ray, sun, rain, moon, frame.environment.w);
        // The sky model already integrates the full air column.
        hdr = vec4(dome, smoothstep(-.16, .015, sun.y));
        return;
    }

    vec4 diffuse = texelFetch(sky, receiver, 0);
    vec4 light = texelFetch(localLight, receiver, 0);
    vec3 albedo = pow(diffuse.rgb, vec3(2.2));
    vec3 n = s.w > 0.0 ? surfaceAxis(uint(s.w)) : unpackNormal(light.zw);
    vec3 viewRay = s.xyz - grid.offset.xyz - eye;
    float distance = max(length(viewRay), .001);
    vec3 d = viewRay / distance;
    vec2 occlusion;
    vec3 irradiance, glossy;
    bool gathered = gatherLighting(p, s, n, occlusion, irradiance, glossy);

    // Expose accepted blade history to the pixel probe without modifying it.
    if ((int(frame.settings.w) & 8) != 0) {
        uvec4 h = imageLoad(result, p / 2);
        bool reused = (h.w & 4095u) == bladeTag && (h.w >> 28) > 1u;
        hdr = vec4(reused ? 1.0 : 0.0, 0, 0, 1);
        return;
    }

    vec3 axis = n;
    bool grass = floor(s.w) == float(bladeTag) || s.w == -2.0;
    bool mapped = !grass && s.w > 0.0 && grid.palette[31].x > 0.0 && materialIndex(uint(max(s.w, 0.0))) != 0;
    SurfaceMaterial m;
    if (mapped) {
        m = surfaceMaterial(s.w, axis, albedo, length(s.xyz - grid.offset.xyz));
        n = m.normal;
    }

    // The two legacy light levels are visibility hints, not display colors.
    float openSky = diffuse.a * diffuse.a;
    vec3 room = vec3(.0025, .003, .004);
    vec3 ambient = diffuseSky(sun, rain, moon);
    ambient *= openSky * (grass ? .92 : .70 + .30 * n.y);
    // Replace the near-field sky term only where a matching ray history exists.
    if (skyTransport() && gathered && (uint(s.w) & bounceBit) != 0u)
        ambient *= smoothstep(12.0, 16.0, length(s.xyz - grid.offset.xyz));
    vec3 direct = beam(sun, rain) * (dot(axis, sun) > 0.0 ? max(dot(n, sun), 0.0) : 0.0) * (1.0 - occlusion.x)
            * smoothstep(.24, .94, diffuse.a);
    if (grass) {
        float visibility = s.w < 0.0 ? diffuse.a : mix(1.0 - occlusion.x, diffuse.a,
                smoothstep(24.0, 32.0, length(s.xyz - grid.offset.xyz)));
        direct = beam(sun, rain) * (.28 + .48 * max(sun.y, 0.0)) * visibility
                * smoothstep(.18, .82, diffuse.a) * vec3(.94, 1.0, .74);
    } else if (grid.palette[35].x > 0.0 && s.w > 0.0 && dot(axis, sun) < 0.0) {
        uint tag = uint(s.w);
        int kind = materialIndex(tag);
        if (kind >= 33 && kind <= 36 && (tag & 512u) != 0u) {
            float forward = pow(max(dot(d, sun), 0.0), 4.0);
            direct = beam(sun, rain) * vec3(.48, .62, .22) * (-dot(axis, sun))
                    * (.7 + .6 * forward) * (1.0 - occlusion.x) * smoothstep(.18, .85, diffuse.a)
                    * (1.0 - smoothstep(26.0, 30.0, distance));
        }
    }
    vec3 torch = vec3(2.45, 1.02, .30) * pow(light.x, 3.6) * (1.0 - occlusion.y);
    vec3 color = albedo * (room + ambient + direct + torch + irradiance);
    if (mapped) {
        vec3 spec = glossy + direct * highlight(n, -d, sun, m.rough, m.f0);
        // Preserve the chromaticity of intense highlights before the per-channel
        // filmic shoulder. Do not change diffuse illumination or lamp emission.
        if ((int(frame.settings.w) & 1) != 0) {
            float peak = max(spec.r, max(spec.g, spec.b));
            float excess = max(peak - .65, 0.0);
            if (excess > 0.0) spec *= (.65 + excess / (1.0 + .48 * excess)) / peak;
        }
        color = color * m.diffuse + spec;
    }

    float haze = 1.0 - light.y * exp(-max(distance - 6.0, 0.0) * (.00078 + rain * .007));
    // The bright forward lobe is visible in air, but must not illuminate sealed caves.
    vec3 air = min(scatteredSky(d, sun, rain, moon), vec3(1.55, 1.0, .92));
    haze *= mix(openSky, 1.0, 1.0 - light.y);
    // Open ground already receives aerial perspective. Concentrate the local
    // scattering term under cover and fade it into the distant fog.
    float localAir = (1.0 - haze) * mix(1.0, .16, openSky)
            * (1.0 - smoothstep(12.0, shaftFadeEnd, distance));
    // Negative alpha marks fully opaque cutouts for the final edge filter.
    // Sky alpha remains in [0,1] for the legacy moon and stars.
    bool cutout = grid.palette[35].w > 0.0 && (grass || vegetation(uint(max(s.w, 0.0))));
    hdr = vec4(mix(color, air, haze) + localAir * shafts(d, distance, sun, rain), cutout ? -1.0 : 1.0);
}
