layout(set=2, binding=1) uniform sampler2D albedo;

int lightingPhase() {
#ifdef TEMPORAL
    return int(frame.settings.w) & 7;
#else
    return 0;
#endif
}

bool directSample;
bool sameSurface;
ivec2 outputSize() { return textureSize(positions, 0); }

vec4 nearbyHDR(ivec2 p) {
    return texelFetch(hdr, lightingCell(p, outputSize(), textureSize(hdr, 0), lightingPhase()), 0);
}

// Interpolate at the actual G-buffer sample locations. A reduced texel
// represents one native receiver, not the middle of a fractional pixel.
vec4 upscale(ivec2 p) {
    ivec2 size = outputSize(), low = textureSize(hdr, 0);
    vec4 center = texelFetch(positions, p, 0);
    int phase = lightingPhase();
    ivec2 nearest = lightingCell(p, size, low, phase);
    ivec2 sampled = receiverAt(nearest, low, size, phase);
    directSample = all(equal(sampled, p));
    if (directSample) return texelFetch(hdr, nearest, 0);
    ivec2 a = max(nearest - ivec2(greaterThan(sampled, p)), ivec2(0));
    ivec2 b = min(nearest + ivec2(lessThan(sampled, p)), low - 1);
    ivec2 lo = receiverAt(a, low, size, phase), hi = receiverAt(b, low, size, phase);
    vec2 f = vec2(p - lo) / vec2(max(hi - lo, ivec2(1)));
    vec3 sum = vec3(0);
    vec3 base = vec3(0);
    sameSurface = true;
    float total = 0.0, alpha = 0.0, strongest = 0.0;
    for (int i = 0; i < 4; i++) {
        ivec2 d = ivec2(i & 1, i >> 1);
        vec2 w = mix(1.0 - f, f, vec2(d));
        float weight = w.x * w.y;
        if (weight == 0.0) continue;
        ivec2 q = a + d * (b - a);
        vec4 other = texelFetch(positions, lo + d * (hi - lo), 0);
        if ((other.w == 0.0) != (center.w == 0.0)) {
            sameSurface = false;
            continue;
        }
        vec3 delta = other.xyz - center.xyz;
        weight /= 1.0 + 16.0 * dot(delta, delta);
        if (floor(other.w) != floor(center.w)) weight *= .05;
        sameSurface = sameSurface && floor(other.w) == floor(center.w) && dot(delta, delta) < .04;
        vec4 sampleHDR = texelFetch(hdr, q, 0);
        sum += sampleHDR.rgb * weight;
        total += weight;
        base += texelFetch(albedo, lo + d * (hi - lo), 0).rgb * weight;
        if (weight > strongest) {
            strongest = weight;
            alpha = sampleHDR.a;
        }
    }
    // No coverage for a thin silhouette. Retain the native raster color.
    if (total == 0.0) return vec4(0);
    vec3 rgb = sum / total;
    if (center.w != 0.0) {
        // Restore texture detail with a bounded ratio in linear light. Do
        // not divide by black or apply full contrast to specular and haze.
        vec3 nativeBase = texelFetch(albedo, p, 0).rgb;
        vec3 ratio = clamp((nativeBase + .08) / (base / total + .08), vec3(.6), vec3(1.5));
        rgb *= mix(vec3(1), ratio * ratio, .8);
    }
    return vec4(rgb, alpha);
}
