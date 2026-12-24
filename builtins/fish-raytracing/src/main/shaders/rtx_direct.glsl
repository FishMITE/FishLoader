int lightCell(vec3 p, out vec3 anchor) {
    ivec3 cell = ivec3(floor(p / 8.0));
    if (any(lessThan(cell,ivec3(-8))) || any(greaterThan(cell,ivec3(7)))) return -1;
    anchor = vec3(cell) * 8.0 - 15.5;
    cell = (cell + grid.section.xyz * 2) & 15;
    return 12 * (cell.x + 16 * (cell.z + 16 * cell.y));
}

vec3 flameCenter(vec3 center, uint mount) {
    center.y += .125;
    if (mount <= 4u) {
        center.y += .2;
        center[mount <= 2u ? 0 : 2] += (mount & 1u) == 1u ? -.25 : .25;
    }
    return center;
}

// One random endpoint per source. Replaying a seed, rather than storing just
// the source index, keeps the jittered flame / cube-face sample in the reservoir.
struct LightSample {
    vec3 value;
    vec3 ray;
    float end;
    float target;
};

LightSample evaluateSource(uint bits, vec3 anchor, vec3 p, vec3 axis, SurfaceMaterial m,
                           vec3 albedo, vec3 view, inout uint seed, inout vec3 self) {
    LightSample result = LightSample(vec3(0),vec3(0),0.0,0.0);
    vec3 center = anchor + vec3(uvec3(bits,bits>>6,bits>>12) & 63u);
    uint mount = (bits >> 18) & 7u;
    float level = float((bits >> 21) & 15u);
    vec3 energy = emission(bits >> 25) * (level / 14.0);
    if (all(equal(floor(p - axis*(epsilon*3.0)), floor(center)))) {
        self = energy * (mount == 0u ? 1.0 : smoothstep(.16,.6,albedo.r));
        return result;
    }
    if (mount > 0u) {
        center = flameCenter(center,mount);
        float jx = variate(seed);
        float jy = variate(seed);
        float jz = variate(seed);
        center += (vec3(jx,jy,jz)-.5) * vec3(.13,.16,.13);
    } else {
        vec3 toReceiver = p - center;
        vec3 span = max(abs(toReceiver)-.5,vec3(0));
        float pick = variate(seed) * (span.x + span.y + span.z);
        int face = pick < span.x ? 0 : pick < span.x+span.y ? 1 : 2;
        center[face] += .5 * sign(toReceiver[face]);
        center[(face+1)%3] += .94 * (variate(seed)-.5);
        center[(face+2)%3] += .94 * (variate(seed)-.5);
    }
    vec3 delta = center-p;
    float d = length(delta), radius = min(level,12.0);
    if (d >= radius || d <= epsilon || dot(axis,delta) <= 0.0) return result;
    result.ray = delta/d;
    result.end = d - (mount == 0u ? 0.0 : .16);
    float fade = 1.0 - d/radius;
    result.value = energy * response(m,albedo,view,result.ray) * (fade*fade / (1.0+.22*d*d));
    result.target = max(result.value.r,max(result.value.g,result.value.b));
    return result;
}

vec3 localLight(vec3 p, vec3 axis, SurfaceMaterial m, vec3 albedo, vec3 view,
                int medium, bool resample, inout uint state, out vec3 self) {
    self = vec3(0);
    if (grid.offset.w >= 0.0 || (camera.options & 4) == 0) return vec3(0);
    vec3 anchor;
    int base = lightCell(p,anchor);
    if (base < 0) return vec3(0);
    float total = 0.0;
    uint choice = 0u, support = 0u, count = 1u;
    LightSample chosen;
    for (int i=0; i<12; ++i) {
        uint bits = grid.emitters[base+i];
        if (bits == 0u) break;
        uint seed = state;
        if (resample) seed = randomBits(state) & 4095u;
        uint stream = seed;
        LightSample candidate = evaluateSource(bits,anchor,p,axis,m,albedo,view,stream,self);
        if (!resample) state = stream;
        if (candidate.target <= 0.0) continue;
        support |= 1u << i;
        total += candidate.target;
        if (variate(state)*total < candidate.target || total == candidate.target) {
            chosen = candidate;
            choice = (uint(i)<<12) | (seed<<20);
        }
    }
    if (total <= 0.0) return vec3(0);
    // Each fresh draw estimates the entire cell sum. Merge only receivers
    // with identical support and cap both old multiplicities independently.
    if (resample) {
        bool usedOld = false;
        for (int i=0; i<taps; ++i) {
            uint old = prior[i].x;
            if ((old & 4095u) != support) continue;
            uint index = (old>>12) & 15u;
            uint age = min((old>>16)&15u,4u);
            if (index >= 12u || age == 0u) continue;
            uint bits = grid.emitters[base+int(index)];
            vec3 ignored = vec3(0);
            uint stream = old>>20;
            LightSample candidate = evaluateSource(bits,anchor,p,axis,m,albedo,view,stream,ignored);
            float w = candidate.target * uintBitsToFloat(prior[i].y) * float(age);
            if (w <= 0.0 || isnan(w) || isinf(w)) continue;
            count += age;
            total += w;
            if (variate(state)*total < w) {
                chosen = candidate;
                usedOld = true;
                choice = old & 0xfff0f000u;
            }
        }
        selected.x = choice | support | (count<<16);
        selected.y = floatBitsToUint((total/float(count))/chosen.target);
        if (camera.debug == 8) reuseDebug = vec3(usedOld ? 0.0 : 1.0,count > 1u ? 1.0 : 0.0,0);
    }
    vec3 gain = visibility(p,chosen.ray,chosen.end-epsilon,medium);
    if (resample && camera.debug == 8 && all(equal(gain,vec3(0)))) reuseDebug.b = 1.0;
    vec3 light = gain * (chosen.value/chosen.target) * (total/float(count));
#ifdef RTX_SDK
    separateDirect(light,m,albedo,view,chosen.ray);
#endif
    return light;
}
