// The opaque terrain pass has finished. Read its world positions and linear
// colors without sampling the color attachment used for transparent draws.
layout(set=4, binding=0) uniform sampler2D terrainPositions;
layout(set=4, binding=1) uniform sampler2D terrainSky;
layout(set=4, binding=4, rgba32ui) readonly uniform uimage2D terrainHistory;
layout(set=4, binding=5) uniform sampler2D terrainHDR;

// RESOLUTION
ivec2 lightingPixel(ivec2 pixel) {
    return mapPixel(pixel, textureSize(terrainPositions, 0), textureSize(terrainHDR, 0));
}

vec3 rippleAngles(vec2 p, float phase) {
    return 6.283185307 * (vec3(dot(p, vec2(192, 90)), dot(p, vec2(-133, 218)),
            dot(p, vec2(74, -317))) + phase * vec3(29, -37, 43));
}

vec2 surfaceRipples(vec2 p, float phase) {
    vec3 waves = cos(rippleAngles(p, phase));
    return vec2(.91, .42) * (.023 * waves.x) + vec2(-.52, .85) * (.018 * waves.y)
            + vec2(.23, -.97) * (.013 * waves.z);
}

// Approximate the focusing lines from the same phases as the surface normal.
// Keep the footprint attached to the bottom when the camera moves.
float focusing(ivec2 pixel, vec4 receiver, float depth, float phase) {
    if ((int(draw.settings.x) & 4) == 0 || grid.sun.w <= 0.0 || phase < 0.0 || depth > 6.0) return 1.0;
    // Use the already traced sun disk on the receiving floor. A half-size
    // sample may belong to the opposite side of a shoreline or step.
    uint tag = uint(max(receiver.w, 0.0));
    if (tag == bladeTag || (tag & 512u) == 0u || (tag & 7u) != 2u) return 1.0; // Sun-facing +Y.
    uvec4 history = imageLoad(terrainHistory, lightingPixel(pixel) / 2);
    if ((history.w & 4095u) != tag) return 1.0;
    float y = (tag & 3072u) != 0u ? float(history.y & 0xfffffu) / 8192.0 - 64.0 : uintBitsToFloat(history.y);
    if (abs(y - receiver.y) > .003) return 1.0;
    float visibility = 1.0 - float((history.w >> 12) & 255u) / 255.0;
    float skyLight = texelFetch(terrainSky, pixel, 0).a;
    vec3 toSun = grid.sun.xyz;
    vec3 bent = refract(-toSun, vec3(0,1,0), .75);
    vec3 entry = receiver.xyz + bent * (depth / bent.y);
    float height = smoothstep(.05, .48, toSun.y);
    float power = visibility * height * (1.0 - draw.environment.y) * smoothstep(.12, .65, skyLight)
            * smoothstep(.04, .6, depth) * (1.0 - smoothstep(2.5, 6.0, depth));
    if (power <= .001) return 1.0;
    vec2 p = (entry.xz + vec2(grid.section.xz & 15) * 16.0) / 256.0;
    vec3 waves = sin(rippleAngles(p, phase));
    // Two curved focal lines with a brighter intersection.
    vec2 crest = abs(waves.xy + vec2(.42, -.36) * waves.z);
    vec2 bands = 1.0 - smoothstep(vec2(.035), vec2(.28), crest);
    float gain = .72 + .82 * (bands.x + bands.y) + .32 * bands.x * bands.y;
    return mix(1.0, gain, power);
}

// Project a short Snell-law displacement using the camera projection scales.
// Reject a tap above the waterline or on a different depth layer.
ivec2 refractedPixel(ivec2 pixel, vec3 position, vec3 incident, vec3 normal, vec3 bottom, float depth) {
    if ((int(draw.settings.x) & 2) == 0 || draw.settings.z == 0.0) return pixel;
    vec3 ray = refract(incident, normal, .75);
    vec3 flatRay = refract(incident, vec3(0,1,0), .75);
    vec3 hit = position + ray * (depth / max(-ray.y, .15));
    vec3 flatHit = position + flatRay * (depth / -flatRay.y);
    mat3 view = transpose(mat3(grid.inverseView));
    vec3 a = view * (bottom - grid.offset.xyz - grid.inverseView[3].xyz);
    vec3 b = view * (hit - grid.offset.xyz - grid.inverseView[3].xyz);
    vec3 c = view * (flatHit - grid.offset.xyz - grid.inverseView[3].xyz);
    if (max(a.z, max(b.z, c.z)) >= -.01) return pixel;
    ivec2 size = textureSize(terrainPositions, 0);
    vec2 scale = draw.settings.zw * vec2(.5, -.5);
    // Limit static parallax separately to retain the smaller animated displacement.
    vec2 shift = (a.xy / a.z - c.xy / c.z) * scale;
    shift *= .009 / (.009 + length(shift));
    shift += clamp((c.xy / c.z - b.xy / b.z) * scale, vec2(-.008), vec2(.008));
    ivec2 q = pixel + ivec2(round(shift * vec2(size)));
    if (any(lessThan(q, ivec2(0))) || any(greaterThanEqual(q, size))) return pixel;
    vec4 candidate = texelFetch(terrainPositions, q, 0);
    if (candidate.w == 0.0 || candidate.y >= position.y - .025 ||
            abs(candidate.y - bottom.y) > .45 || length(candidate.xyz - bottom) > 1.25) return pixel;
    return q;
}

vec3 transmitWater(vec3 original, vec3 base, vec3 reflection, vec3 position, vec3 reflected, float distance) {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec4 receiver = texelFetch(terrainPositions, pixel, 0);
    float depth = position.y - receiver.y;
    if (receiver.w == 0.0 || depth <= .01 || distance >= shadowRange) return original;
    vec3 incident = (position - grid.offset.xyz - grid.inverseView[3].xyz) / distance;
    vec3 normal = normalize(reflected - incident);
    float cosine = clamp(dot(-incident, normal), 0.0, 1.0);
    float travel = min(depth * inversesqrt(.4375 + .5625 * cosine * cosine), 14.0);
    ivec2 q = refractedPixel(pixel, position, incident, normal, receiver.xyz, depth);
    vec4 bottom = texelFetch(terrainPositions, q, 0);
    int phase = int(draw.settings.x) >> 4;
    ivec2 low = textureSize(terrainHDR, 0), size = textureSize(terrainPositions, 0);
    ivec2 sourcePixel = lightingCell(q, size, low, phase);
    ivec2 sampled = receiverAt(sourcePixel, low, size, phase);
    if (any(notEqual(sampled, q))) {
        vec4 hit = texelFetch(terrainPositions, sampled, 0);
        if (hit.w == 0.0 || hit.y >= position.y - .025 || abs(hit.y - bottom.y) > .45
                || length(hit.xyz - bottom.xyz) > 1.25) return original;
    }
    vec3 source = texelFetch(terrainHDR, sourcePixel, 0).rgb;
    vec3 transmittance = exp(-travel * vec3(.62, .21, .105));
    vec3 scatter = vec3(.006, .132, .235) * (.025 + .975 * smoothstep(.03, .95, lightCoord.y))
            * (.06 + .94 * smoothstep(-.1, .45, celestial(draw.environment.x).y));
    vec3 transmitted = source * transmittance * focusing(q, bottom, position.y - bottom.y, grid.palette[15].w)
            + scatter * (1.0 - transmittance);
    vec3 water = filmic(transmitted * imageLoad(exposure, ivec2(0)).r, draw.settings.y > 0.0);
    float fresnel = .078 + .87 * pow(1.0 - cosine, 4.0);
    // Preserve the pack's water tint and use the game's existing alpha blend.
    float tint = mix(.32, .16, smoothstep(.2, 2.5, depth));
    vec3 color = mix(mix(water, base, tint), reflection, fresnel);
    // Blend back to the pack's open-water color over a broad interval.
    // A narrow cutoff draws a moving turquoise disk around the camera at sea.
    float local = (1.0 - smoothstep(10.0, shadowRange, distance))
            * (1.0 - .85 * smoothstep(6.0, 13.0, depth));
    return mix(original, color, local * smoothstep(.01, .22, depth));
}
