// Cosine-weighted hemisphere. A per-tile rotation decorrelates neighbors,
// while a low-discrepancy sequence covers both dimensions over time.
vec3 cosineDirection(vec3 axis, uint seed, vec2 phase) {
    seed = (seed ^ (seed >> 16)) * 0x7feb352du;
    seed = (seed ^ (seed >> 15)) * 0x846ca68bu;
    vec2 shift = vec2(seed & 65535u, seed >> 16) / 65536.0;
    vec2 sampleUV = fract(shift + phase);
    float angle = 6.283185307 * sampleUV.x;
    vec3 tangent = axis.yzx;
    vec3 bitangent = cross(axis, tangent);
    return sqrt(1.0 - sampleUV.y) * axis +
            sqrt(sampleUV.y) * (cos(angle) * tangent + sin(angle) * bitangent);
}

vec3 bounceDirection(vec3 axis, uint seed, int frame) {
    return cosineDirection(axis, seed, float(frame) * vec2(.754877666, .569840296));
}

// Evaluate direct lighting at the secondary hit. Never reuse the receiver's
// visibility or bounce off the already composited image.
vec3 bounceLight(vec3 origin, vec3 normal) {
#ifdef CINEMATIC
    if (skyTransport()) return transportedLight(origin, normal);
#endif
    vec3 light = vec3(0);
    float solar = grid.sun.w * dot(normal, grid.sun.xyz);
    if (solar > 0.0 && traceVoxel(origin, grid.sun.xyz, shadowRange) >= shadowRange)
        light = vec3(solar);

#ifdef CINEMATIC
    if (grid.offset.w < 0.0) {
        float unused;
        return min(light + localIrradiance(origin, normal, normal, 0u, 0.0, unused), vec3(1));
    }
#endif
    // Bound cost to one additional local visibility ray. Rank by distance
    // falloff and incidence, excluding lights behind the reflecting face.
    float best = 0.0;
    vec3 direction = vec3(0);
    float limit = 0.0;
    for (int i = 0; i < 4; ++i) {
        vec4 flame = grid.lights[i];
        if (flame.w <= 0.0) break;
        vec3 delta = flame.xyz - origin;
        float d = length(delta);
        float radius = min(flame.w, 12.0);
        if (d >= radius || d < .02) continue;
        float attenuation = 1.0 - d / radius;
        float weight = dot(normal, delta / d) * attenuation * attenuation;
        if (weight > best) {
            best = weight;
            direction = delta / d;
            limit = d - .01;
        }
    }
    if (best > 0.0 && traceVoxel(origin, direction, limit) >= limit)
        light += best * vec3(1, .72, .42);
    return min(light, vec3(1));
}

vec3 cubeNormal(ivec4 material, vec3 hit) {
    vec3 p = hit - vec3(material.xyz) - .5;
    vec3 edge = abs(p);
    return edge.x >= max(edge.y, edge.z) ? vec3(sign(p.x), 0, 0)
                : edge.y >= edge.z ? vec3(0, sign(p.y), 0) : vec3(0, 0, sign(p.z));
}

#ifdef CINEMATIC
vec3 diffuseReflectance(ivec4 material, vec3 hit, vec3 direction) {
    vec3 base = pow(voxelAlbedo(material, hit, direction), vec3(2.2));
    int id = material.w - 64;
    if (grid.palette[31].x <= 0.0 || id <= 0) return base;
    if (grid.palette[31].z > 0.0 && id < 31 && (grid.materialMaps[id] & 2u) != 0u) {
        ivec2 q = clamp(ivec2(faceUV(hit - vec3(material.xyz), direction) * 32.0), ivec2(0), ivec2(31));
        uint bits = grid.materialMaps[id * 1024 + q.x + 32 * q.y];
        return base * mix(.96, .16, float(bits >> 24) / 255.0);
    }
    return base * diffuseShare(id);
}

#ifdef PROBE_UPDATE
// Use the fractional parts of sqrt(2, 3, 5, 7, 11, 13) for the three
// extra direction pairs. Integer multiples of the
// first two dimensions correlate the next direction with the previous hit.
vec3 pathDirection(vec3 axis, uint seed, int frame, int segment) {
    const vec2 steps[3] = vec2[3](vec2(.414213562, .732050808), vec2(.236067977, .645751311),
                                  vec2(.316624790, .605551275));
    return cosineDirection(axis, seed ^ (0x68bc21ebu * uint(segment + 1)), float(frame) * steps[segment]);
}

// Share the existing 18-block geometry budget across the whole path.
// The sky test still needs a clear 24-block ray, even on the last segment.
bool deepBounce() { return skyTransport() && grid.palette[31].y > 2.0; }

float pathWeight(float lengthSoFar) {
    return 1.0 - smoothstep(10.0, 18.0, lengthSoFar);
}

// Continue the same path, without sampling sites being written by this dispatch.
// Sky reached here has passed through reflectors and belongs in RGB, not skySample.
vec3 probeBounces(vec3 p, vec3 normal, uint seed, int frame, float traveled) {
    vec3 sum = vec3(0), throughput = vec3(1);
    bool deep = deepBounce();
    int segments = skyTransport() ? int(grid.palette[31].y) : 1;
    for (int i = 0; i < segments; ++i) {
        vec3 direction = deep ? pathDirection(normal, seed, frame, i)
                       : i == 0 ? bounceDirection(normal, seed ^ 0x68bc21ebu, frame * 3 + 17)
                                : bounceDirection(normal, seed ^ 0x9e3779b9u, frame * 7 + 31);
        bool testSky = skyTransport() && direction.y > 0.0;
        ivec4 material;
        float limit = deep ? min(12.0, 18.0 - traveled) : 6.0;
        float t = traceVoxel(p, direction, testSky ? shadowRange : limit, material);
        if (testSky && t >= shadowRange)
            return sum + throughput * (deep ? pathWeight(traveled) : 1.0) * skyEnergyAt(skyWeight(direction));
        if (t <= 0.0 || t >= limit || (material.w > 0 && material.w < 64)) break;
        vec3 hit = p + t * direction;
        normal = cubeNormal(material, hit);
        if (dot(direction, normal) >= 0.0) break;
        traveled += t;
        float fade = 1.0 - smoothstep(deep ? 6.0 : 3.0, deep ? 12.0 : 6.0, t);
        throughput *= fade * diffuseReflectance(material, hit, direction);
        p = hit + normal * bias;
        sum += throughput * (deep ? pathWeight(traveled) : 1.0) * bounceLight(p, normal);
    }
    return sum;
}
#else
// A polished receiver follows just the mirror direction.
vec3 reflectedLight(vec3 p, vec3 direction, float limit, out bool clearPath) {
    ivec4 material;
    float t = traceVoxel(p, direction, limit, material);
    clearPath = t >= limit;
    if (t <= 0.0 || clearPath || (material.w > 0 && material.w < 64)) return vec3(0);
    vec3 hit = p + t * direction;
    vec3 normal = cubeNormal(material, hit);
    if (dot(direction, normal) >= 0.0) return vec3(0);
    vec3 direct = bounceLight(hit + normal * bias, normal);
    return (1.0 - smoothstep(limit - 3.0, limit, t)) * direct * diffuseReflectance(material, hit, direction);
}
#endif
#endif

vec3 diffuseBounce(ivec2 tile, ivec2 selected, vec3 origin, vec3 axis, uint seed, int frame) {
    float candidate = 0.0;
#ifdef NATIVE_METAL
    // Reuse the exact direction traced by Metal, including for the shape fallback.
    vec3 delta = texelFetch(nativeDistances, tile, 0).yzw;
    candidate = length(delta);
    if (candidate == 0.0) return vec3(0);
    vec3 direction = delta / candidate;
#else
    vec3 direction = bounceDirection(axis, seed, frame);
#endif
    ivec4 material;
    float limit = 6.0;
#ifdef CINEMATIC
    bool testSky = skyTransport() && direction.y > 0.0;
#ifndef PROBE_UPDATE
    if (testSky) testSky = texelFetch(sky, receiverPixel(selected), 0).a > 0.0;
#endif
#ifdef PROBE_UPDATE
    if (deepBounce()) limit = 12.0;
#endif
    float t = traceVoxel(origin, direction, testSky ? shadowRange : limit, material);
    if (testSky && t >= shadowRange) skySample = skyWeight(direction);
#elif defined(QUALITY)
    // Reuse an upward diffuse sample to estimate the visible sky. Require both
    // skylight in the original lightmap and a known, unobstructed path.
    bool testSky = grid.sun.w > 0.0 && direction.y > 0.0
            && any(greaterThan(texelFetch(sky, selected, 0).rgb, vec3(0)));
    float t = traceVoxel(origin, direction, testSky ? shadowRange : limit, material);
    if (testSky && t >= shadowRange) {
        float fade = 1.0 - smoothstep(12.0, 16.0, length(origin - grid.offset.xyz));
        return .16 * grid.sun.w * grid.palette[15].rgb * fade * (.5 + .5 * direction.y);
    }
#else
    float t = surfaceHit(tile, origin, direction, limit, candidate, material);
#endif
    // Partial shapes and cutouts occlude, but have no reliable cube-face normal.
    if (t <= 0.0 || t >= limit || (material.w > 0 && material.w < 64)) return vec3(0);
    vec3 hit = origin + t * direction;
    vec3 normal = cubeNormal(material, hit);
    if (dot(direction, normal) >= 0.0) return vec3(0);
    vec3 light = bounceLight(hit + normal * bias, normal);
#ifdef PROBE_UPDATE
    if (grid.palette[31].y > 0.0)
        light += probeBounces(hit + normal * bias, normal, seed, frame, t);
#endif
    if (all(equal(light, vec3(0)))) return vec3(0);
    float fade = 1.0 - smoothstep(.5 * limit, limit, t);
#ifndef PROBE_UPDATE
    fade *= 1.0 - smoothstep(12.0, 16.0, length(origin - grid.offset.xyz));
#endif
#ifdef CINEMATIC
    // Linear reflectance. The receiver sky term is stored separately.
    return fade * light * diffuseReflectance(material, hit, direction);
#else
    return .75 * fade * light * voxelAlbedo(material, hit, direction);
#endif
}
