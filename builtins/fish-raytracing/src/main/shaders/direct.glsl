// LightGrid packs positions relative to an eight-block cell. At most twelve
// candidates are ranked at the receiver. Trace the strongest and one
// weighted sample per residual group.
int lightBase(vec3 p) {
    ivec3 cell = (ivec3(floor(p / 8.0)) + grid.section.xyz * 2) & 15;
    return 12 * (cell.x + 16 * (cell.z + 16 * cell.y));
}

#ifdef TRACE_COMPUTE
vec3 visibleLight(vec3 p, vec3 delta, vec3 energy) {
    float d = length(delta);
    float limit = d - .001;
    ivec4 hit;
    float t = traceVoxel(p, delta / d, limit, hit);
    // A solid emitter blocks other rays, but is a valid visibility endpoint.
    bool visible = t >= limit || (t >= 0.0 && all(equal(hit.xyz, ivec3(floor(p + delta)))));
    return visible ? energy : vec3(0);
}

vec3 evaluateLight(uint packedLight, vec3 anchor, vec3 p, vec3 axis, vec3 n,
                   inout float covered, inout vec3 light, out vec3 delta) {
    vec3 center = anchor + vec3(uvec3(packedLight, packedLight >> 6, packedLight >> 12) & 63u);
    uint mount = (packedLight >> 18) & 7u;
    float level = float((packedLight >> 21) & 15u);
    uint kind = packedLight >> 25;
    // Place a surface lava sample slightly above the pool so its light reaches the bank.
    if (kind == 3u && occupancy(ivec3(floor(center)) + ivec3(0, 1, 0)) == 0) center.y += .80;
    if (mount > 0u) {
        center.y += .125;
        if (mount <= 4u) {
            center.y += .2;
            center[mount <= 2u ? 0 : 2] += (mount & 1u) == 1u ? -.25 : .25;
        }
    }
    delta = center - p;
    float d = length(delta);
    float radius = min(12.0, level);
    if (d >= radius || d < .001) return vec3(0);
    covered = max(covered, 1.0 - smoothstep(radius * .72, radius, d));
    vec3 energy = emission(kind) * (level / 14.0);
    // The receiving face may itself belong to an opaque lamp.
    if (all(equal(floor(center), floor(p - axis * (2.0 * bias))))) {
        light += energy;
        return vec3(0);
    }
    float incidence = dot(axis, delta) > 0.0 ? max(dot(n, delta) / d, 0.0) : 0.0;
    float fade = 1.0 - d / radius;
    return energy * (incidence * fade * fade / (1.0 + .10 * d * d));
}

float importance(vec3 rgb) { return max(rgb.r, max(rgb.g, rgb.b)); }

#ifndef PROBE_UPDATE
// RESERVOIR_SOURCE

// A primary light visibility test serves both lobes. Secondary hits never
// contribute highlights to the original receiver.
vec3 localSpecular = vec3(0);
vec3 receiverF0 = vec3(0);
float receiverRoughness = 1.0;
#endif

// Reuse the conditional uniform variate after each streaming decision,
// including when the next candidate belongs to a different group.
bool selectLight(float score, inout float total, inout float u) {
    total += score;
    float threshold = score / total;
    bool take = u < threshold;
    u = clamp(take ? u / threshold : (u - threshold) / (1.0 - threshold), 0.0, .999999);
    return take;
}

vec3 localIrradiance(vec3 p, vec3 axis, vec3 n, uint receiverTag, float sampleU, out float covered) {
    covered = 0.0;
    int base = lightBase(p);
    vec3 anchor = floor(p / 8.0) * 8.0 - 15.5;
    float strongest = 0, remaining = 0, selected = 0;
    vec3 best = vec3(0), second = vec3(0), firstRay = vec3(0), secondRay = vec3(0);
    vec3 light = vec3(0);
    int firstIndex = 0, secondIndex = 0;
    uint mask = 0u;
#ifdef SPLIT_DENOISE
    // Sample the first residual kind separately from all other kinds.
    // The optional reservoir stores one residual draw and keeps its original support.
    uint residualKind = 0u, firstKind = 0u;
    float accentSum = 0.0, accentScore = 0.0;
    vec3 accent = vec3(0), accentRay = vec3(0);
    uint accentMask = 0u;
    // Test the entire cell, including self-emission and culled candidates.
    // A mixed cell always keeps its independent RGB channels.
    uint cellKind = grid.emitters[base] >> 25;
    uint kindDifferences = 0u;
#endif
#ifndef PROBE_UPDATE
    bool glossy = receiverTag != 0u && materialIndex(receiverTag) != 0 && grid.palette[31].x > 0.0;
    vec3 view = normalize(grid.offset.xyz + grid.inverseView[3].xyz - p);
    vec3 specRay = vec3(0), specEnergy = vec3(0);
    int specIndex = -1;
#endif
    for (int i = 0; i < 12; i++) {
        uint packedLight = grid.emitters[base + i];
        if (packedLight == 0u) break;
#ifdef SPLIT_DENOISE
        kindDifferences |= (packedLight >> 25) ^ cellKind;
#endif
        vec3 delta;
        vec3 rgb = evaluateLight(packedLight, anchor, p, axis, n, covered, light, delta);
        float score = importance(rgb);
        if (score <= 0.0) continue;
#ifndef PROBE_UPDATE
        // The diffuse RIS weight is unsuitable for a narrow specular lobe.
        // Rank the highlights separately, preserving deterministic visibility.
        if (glossy && receiverRoughness < .5) {
            vec3 spec = rgb * highlight(n, view, normalize(delta), receiverRoughness, receiverF0);
            if (importance(spec) > importance(specEnergy)) {
                specEnergy = spec;
                specRay = delta;
                specIndex = i;
            }
        }
#endif
        mask |= 1u << i;
        int index = i;
#ifdef SPLIT_DENOISE
        uint kind = packedLight >> 25;
#endif
        if (score > strongest) {
            float old = strongest;
            vec3 oldBest = best, oldRay = firstRay;
            strongest = score;
            best = rgb;
            firstRay = delta;
            index = firstIndex;
            firstIndex = i;
#ifdef SPLIT_DENOISE
            uint oldKind = firstKind;
            firstKind = kind;
            kind = oldKind;
#endif
            score = old;
            rgb = oldBest;
            delta = oldRay;
        }
        if (receiverTag == 0u || score <= 0.0) continue;
#ifdef SPLIT_DENOISE
        if (camera.frame.z == 0) {
            if (remaining == 0.0) residualKind = kind;
            if (kind != residualKind) {
                accentMask |= 1u << index;
                if (selectLight(score, accentSum, sampleU)) {
                    accentScore = score;
                    accent = rgb;
                    accentRay = delta;
                }
                continue;
            }
        }
#endif
        if (selectLight(score, remaining, sampleU)) {
            selected = score;
            second = rgb;
            secondRay = delta;
            secondIndex = index;
        }
    }
    if (strongest > 0.0) {
        vec3 first = visibleLight(p, firstRay, best);
        light += first;
#ifdef SPLIT_DENOISE
        if (receiverTag != 0u && importance(first) > 0.0) localFlags |= primaryVisible;
#endif
#ifndef PROBE_UPDATE
        if (glossy) {
            if (receiverRoughness >= .5)
                localSpecular = first * highlight(n, view, normalize(firstRay), receiverRoughness, receiverF0);
            else if (specIndex == firstIndex)
                localSpecular = importance(first) > 0.0 ? specEnergy : vec3(0);
            else if (specIndex >= 0)
                localSpecular = visibleLight(p, specRay, specEnergy);
        }
#endif
    }
    if (selected > 0.0) {
        float weight = remaining / selected;
#ifndef PROBE_UPDATE
        // Two or fewer live candidates are integrated exactly.
        uint support = mask & ~(1u << firstIndex);
#ifdef SPLIT_DENOISE
        if (accentScore > 0.0)
            light += visibleLight(p, accentRay, accent) * (accentSum / accentScore);
        if (bitCount(support & ~accentMask) > 1 || bitCount(accentMask) > 1) {
            localFlags |= noisyLight;
            if (kindDifferences == 0u && cellKind <= 15u) localType = scalarTag | (cellKind << 14);
        }
#endif
        if (camera.frame.z != 0 && bitCount(support) > 1)
            weight = resampleLights(p, axis, n, receiverTag, support, secondIndex, second, secondRay, remaining, sampleU);
#endif
        vec3 other = visibleLight(p, secondRay, second) * weight;
        light += other;
    }
    return light;
}
#endif
