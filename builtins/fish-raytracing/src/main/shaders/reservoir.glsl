// One invocation owns the new tile. Both reuse taps read only the previous
// frame, so no spatial neighbor can race a write in this dispatch.
uvec2 newReservoir = uvec2(0);
uint reusedTaps = 0u;

int reservoirIndex(ivec2 tile, int frame) {
    ivec2 size = imageSize(result);
    return tile.x + size.x * (tile.y + (frame & 1) * size.y);
}

// The fresh RIS draw represents one estimate of the full residual sum.
// Merge each previous draw with weight target_here * W_old * M_old.
// A changed grid invalidates its receiver section before any index is read.
float resampleLights(vec3 p, vec3 axis, vec3 n, uint tag, uint support, int choice,
                     inout vec3 energy, inout vec3 ray, float sum, float u) {
    int count = 1;
    vec3 oldPoint = p + camera.sectionDelta.xyz;
    vec4 clip = camera.previousClip * vec4(oldPoint - bias * axis, 1);
    if (camera.frame.y != 0 && cleanSection(p) && clip.w > 0.0 && all(lessThanEqual(abs(clip.xyz), vec3(clip.w)))) {
        vec2 uv = vec2(.5, -.5) * (clip.xy / clip.w) + .5;
        ivec2 center = ivec2(uv * vec2(camera.extent)) / 2;
        const ivec2 offsets[4] = ivec2[4](ivec2(2,0), ivec2(0,2), ivec2(-2,0), ivec2(0,-2));
        int side = (center.x + 3 * center.y + camera.frame.x) & 3;
        for (int tap = 0; tap < 2; tap++) {
            ivec2 q = center + (tap == 0 ? ivec2(0) : offsets[side]);
            if (any(lessThan(q, ivec2(0))) || any(greaterThanEqual(q, imageSize(previous)))) continue;
            uvec4 old = imageLoad(previous, q);
            if (!matches(old, oldPoint, axis, tag)) continue;
            vec3 location = historyPoint(old, tag) - camera.sectionDelta.xyz;
            if (any(notEqual(floor(location / 8.0), floor(p / 8.0)))) continue;
            uvec2 record = cache.reservoirs[reservoirIndex(q, camera.frame.x ^ 1)];
            if ((record.x & 4095u) != support) continue;
            int index = int(record.x >> 12) & 15;
            int m = min(int(record.x >> 16), 4);
            vec3 delta, ignored = vec3(0);
            float unused = 0.0;
            vec3 rgb = evaluateLight(grid.emitters[lightBase(p) + index], floor(p / 8.0) * 8.0 - 15.5,
                                     p, axis, n, unused, ignored, delta);
            float w = importance(rgb) * uintBitsToFloat(record.y) * float(m);
            if (w <= 0.0) continue;
            reusedTaps |= 1u << tap;
            count += m;
            sum += w;
            float threshold = w / sum;
            if (u < threshold) {
                energy = rgb;
                ray = delta;
                choice = index;
                u /= threshold;
            } else u = (u - threshold) / (1.0 - threshold);
            u = clamp(u, 0.0, .999999);
        }
    }
    float weight = sum / (float(count) * importance(energy));
    newReservoir = uvec2(support | (uint(choice) << 12) | (uint(count) << 16), floatBitsToUint(weight));
    return weight;
}
