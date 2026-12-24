// Resolve before exposure so changing exposure never feeds back into the scene.
// Alpha holds radial eye distance, with negative distances for moving cutouts.
layout(set=2, binding=9) uniform sampler2D lastColor;
layout(location=1) out vec4 nextColor;

vec3 resolveTemporal(ivec2 p, vec3 rgb, inout float alpha) {
    vec4 s = texelFetch(positions, p, 0);
    ivec2 size = outputSize();
    bool sky = s.w == 0.0;
    bool rotating = false;
    bool reconstructMotion = false;
#ifdef SCALED
    rotating = lightingPhase() != 0;
    int previousPhase = (int(frame.settings.w) >> 3) - 1;
    reconstructMotion = previousPhase >= 0 && frame.jitter.z == 0.0 && !sky && frame.settings.z == 0.0;
#endif
    // An interpolated tap can belong to vegetation behind the receiver.
    bool cutout = (!rotating && !reconstructMotion && alpha < 0.0) || s.w == -2.0 || vegetation(uint(max(s.w, 0.0)));
    bool fixedView = frame.jitter.z > 0.0;
    bool accumulating = fixedView && frame.jitter.z <= 5.0;
    vec3 point = s.xyz;
    uint tag = uint(max(0.0, s.w));
    if (tag > 0u && tag != bladeTag) {
        uint face = tag & 7u;
        point[(face - 1u) % 3u] -= face <= 3u ? .002 : -.002;
    }
    float depth = sky ? 0.0 : distance(point, grid.offset.xyz + grid.inverseView[3].xyz);
    nextColor = vec4(rgb, cutout ? -depth : depth);
#ifdef SCALED
    // A thin line may have no compatible spatial taps at all. Keep its
    // last direct sample for up to the next visit in the four-frame cycle.
    bool hole = alpha == 0.0 && !directSample && ((rotating && !accumulating) || reconstructMotion);
    if (rotating && sky && alpha < .999) nextColor.a = 65504.0;
    if (alpha == 0.0) {
        nextColor.a = 65504.0;
        if (!hole || frame.eye.w == 0.0 || frame.settings.z != 0.0
                || (cutout && frame.settings.x > .000001)) return rgb;
    }
#endif
    bool debug = frame.jitter.w > 0.0;
    vec3 fallback = debug ? vec3(0) : rgb;
    if (frame.eye.w == 0.0 || (sky && !fixedView)) return fallback;
#ifdef SCALED
    if (sky && alpha < .999 && !hole) return fallback;
#else
    if (sky && alpha < .999) return fallback;
#endif
    if (!sky) {
        ivec3 block = (grid.section.xyz + ivec3(floor(point / 16.0))) & 7;
        uint rejected = grid.rejectHistory[block.x + 8 * (block.z + 8 * block.y)];
#ifdef SCALED
        if (rotating && !accumulating && !directSample && frame.settings.z == 0.0
                && !(cutout && frame.settings.x > .000001) && (rejected & 4u) != 0u) rejected = 0u;
#endif
        if (rejected != 0u) return fallback;
    }
    const ivec2 sides[4] = ivec2[4](ivec2(-1,0), ivec2(1,0), ivec2(0,-1), ivec2(0,1));
    bool wind = frame.settings.x > .000001;
    // Once both frames use the center sample a stationary surface maps
    // to one texel. Only large changes need an edge test.
    if (fixedView && !accumulating && !(wind && cutout)) {
        vec4 h = texelFetch(lastColor, p, 0);
        if (abs(abs(h.a) - depth) > .018 + .004 * depth || (h.a < 0.0) != cutout) return fallback;
        vec3 change = abs(h.rgb - rgb) / (.06 + max(h.rgb, rgb));
#ifdef SCALED
        if (rotating && !directSample && frame.settings.z == 0.0
                && (!sameSurface || cutout || sky || max(change.x, max(change.y, change.z)) <= .72)) {
            // Only trust a large lighting change from samples on this
            // surface. A distant tap behind a leaf can be much brighter.
            if (alpha == 0.0) alpha = 1.0;
            nextColor = h;
            return debug ? vec3(1, 0, 0) : h.rgb;
        }
#endif
        float reactive = smoothstep(.08, .42, max(change.x, max(change.y, change.z)));
        float keep = mix(.78, .0, reactive);
        // On a stationary leaf the light grid can still alternate between
        // two shadow samples. Smooth it until wind or an edit invalidates it.
        if (rotating && cutout && frame.settings.z == 0.0) keep = frame.jitter.z <= 9.0 ? .12 : .86;
        if (!cutout && frame.settings.z == 0.0 && reactive > 0.0) {
            // At a silhouette the subpixel average can differ from the
            // center even without motion. Retain it only between visible
            // depth layers, never against moving cutouts or a uniform patch.
            vec3 lo = rgb, hi = rgb;
            for (int i = 0; i < 4; i++) {
                ivec2 q = clamp(p + sides[i], ivec2(0), size - 1);
                vec4 adjacent = texelFetch(lastColor, q, 0);
                float d = adjacent.a;
                if (d < 0.0 || abs(depth - d) < .15 + .02 * depth) continue;
#ifdef SCALED
                // The closest low-res texel can lie on our side of the edge.
                // The native neighbor has its own depth-validated color.
                if (d == 65504.0) continue;
                vec3 c = rotating ? adjacent.rgb : nearbyHDR(q).rgb;
#else
                vec3 c = nearbyHDR(q).rgb;
#endif
                lo = min(lo, c);
                hi = max(hi, c);
            }
            h.rgb = clamp(h.rgb, lo, hi);
            keep = .98;
        }
        nextColor.rgb = mix(rgb, h.rgb, keep);
        return debug ? vec3(1, 0, 0) : nextColor.rgb;
    }
    vec2 motion = vec2(0);
    bool movingBlade = wind && tag == bladeTag && grid.palette[35].y > 0.0 && grid.palette[35].w > 0.0;
    if (movingBlade) {
        float scale = 2.0 * bladeSway * fract(s.w);
        vec3 rest = point;
        rest.xz -= scale * breeze(point);
        point.xz = rest.xz + scale * breezeAt(rest, grid.palette[35].w - 1.0);
    }
    if (wind && cutout && frame.settings.x > .005) return fallback;
    if (!fixedView || movingBlade) {
        vec4 clip = frame.previous * vec4(point, 1);
        if (clip.w <= 0.0 || any(greaterThan(abs(clip.xyz), vec3(clip.w)))) return fallback;
        vec2 prev = (vec2(.5, -.5) * clip.xy / clip.w + .5) * vec2(size);
        motion = prev - (vec2(p) + .5 - frame.jitter.xy);
        if (dot(motion, motion) > 24.0 * 24.0) return fallback;
    }
    vec2 loc = vec2(p) + motion;
    if (any(lessThan(loc, vec2(0))) || any(greaterThan(loc, vec2(size - 1)))) return fallback;
    float expected = sky ? 0.0 : distance(point, frame.eye.xyz);
    float tolerance = .018 + .004 * expected;
#ifdef SCALED
    // A motion vector supplies a new sample position even on the fixed
    // lattice. Only trust the closest native texel if it really received
    // lighting last frame. Do not propagate a filled hole into the next.
    if (reconstructMotion && !directSample && !sameSurface && dot(motion, motion) <= 12.0 * 12.0) {
        ivec2 src = ivec2(floor(loc + .5));
        ivec2 low = textureSize(hdr, 0);
        ivec2 cell = lightingCell(src, size, low, previousPhase);
        if (all(equal(receiverAt(cell, low, size, previousPhase), src))) {
            vec4 h = texelFetch(lastColor, src, 0);
            vec2 w = 1.0 - abs(vec2(src) - loc);
            float confidence = w.x * w.y;
            if (abs(abs(h.a) - expected) <= tolerance && (h.a < 0.0) == cutout
                    && confidence >= (hole ? .72 : .5)) {
                if (hole) {
                    alpha = 1.0;
                    // Keep the invalid depth sentinel in the history attachment.
                    return debug ? vec3(1, 0, 0) : h.rgb;
                }
                nextColor.rgb = mix(rgb, h.rgb, .85 * confidence);
                return debug ? vec3(1, 0, 0) : nextColor.rgb;
            }
        }
    }
    if (hole) return fallback;
#endif
    vec3 history = vec3(0);
    bool depthMismatch = false;
    bool foliageEdge = cutout;
    float weight = 0.0;
    ivec2 base = ivec2(floor(loc));
    vec2 f = fract(loc);
    for (int i = 0; i < 4; i++) {
        ivec2 d = ivec2(i & 1, i >> 1);
        vec2 w = mix(1.0 - f, f, vec2(d));
        if (w.x * w.y < .0001) continue;
        vec4 h = texelFetch(lastColor, min(base + d, size - 1), 0);
#ifdef SCALED
        if (h.a == 65504.0) continue;
#endif
        // With a fixed camera the four subpixel samples straddle silhouettes.
        // During motion only gather from the same visible depth layer.
        bool mismatch = abs(abs(h.a) - expected) > tolerance || (h.a < 0.0) != cutout;
        bool vegetation = cutout || h.a < 0.0;
        if (mismatch && (!accumulating || (wind && vegetation))) continue;
        foliageEdge = foliageEdge || h.a < 0.0;
        depthMismatch = depthMismatch || mismatch;
        history += h.rgb * (w.x * w.y);
        weight += w.x * w.y;
    }
    if (weight < .25) return fallback;
    history /= weight;
#ifdef SCALED
    // During light wind the blade's previous position has already passed
    // the depth and cutout tests. Prefer it over background interpolation.
    if (rotating && !accumulating && frame.settings.z == 0.0 && cutout && !directSample && weight > .75) {
        nextColor.rgb = mix(rgb, history, .8 * weight);
        return debug ? vec3(1, 0, 0) : nextColor.rgb;
    }
#endif
    vec3 lo = rgb, hi = rgb;
    bool silhouette = false;
    // The center is already in the bounds. During motion a cross gives
    // tighter color bounds than the diagonals, especially on thin leaves.
    for (int i = 0; i < 4; i++) {
        ivec2 q = clamp(p + sides[i], ivec2(0), size - 1);
        vec3 c = nearbyHDR(q).rgb;
        if (depthMismatch) {
            vec4 neighbor = texelFetch(positions, q, 0);
            silhouette = silhouette || (neighbor.w == 0.0) != sky || distance(neighbor.xyz, point) > .15 + .02 * depth;
        }
        lo = min(lo, c);
        hi = max(hi, c);
    }
    if (depthMismatch && !silhouette) return fallback;
    vec3 margin = .003 + .025 * rgb;
    history = clamp(history, lo - margin, hi + margin);
    // Build a fresh subpixel average as soon as motion stops. With movement
    // use the current center sample and a short depth-validated history.
    float blend = mix(.38, .06, smoothstep(.25, 8.0, length(motion)));
    if (accumulating) {
        // Keep the last center sample dominant while jittering vegetation.
        // Restore the unshifted sample on the fifth frame.
        float count = frame.jitter.z;
        if (foliageEdge) blend = frame.jitter.z == 5.0 ? .3 : .92;
        else blend = count / (count + 1.0);
    }
    if (wind && cutout) blend = min(blend, .4);
    nextColor.rgb = max(vec3(0), mix(rgb, history, blend * weight));
    return debug ? vec3(1, 0, 0) : nextColor.rgb;
}
