const int wetBit = 65536, fogBit = 262144;

// Only wet recognized, upward-facing porous or paved terrain. Test for real
// overhead geometry (including clear glass), not the interpolated sky light.
vec3 rainFilm(vec3 p, Hit hit, int id, float travel, inout SurfaceMaterial m) {
    if ((camera.options & wetBit) == 0 || hit.model >= 0 || hit.normal.y < .999 ||
            travel >= 48.0 || id == 0 || id == 14 || id == 27 || id == 30 ||
            isMetal(id) || m.diffuse < .5) return vec3(0);
    Hit cover;
    if (intersectMask(p+up*epsilon,up,range,true,false,1u,true,cover)) return vec3(0,0,1);
    float wet = clamp(camera.environment.y,0.0,1.0)*(1.0-smoothstep(32.0,48.0,travel));
    vec2 q = cloudPoint(p).xz;
    float basin = .68*cloudNoise(q*.5,2048) + .24*cloudNoise(q*2.0,8192)
                + .08*cloudNoise(q*8.0,32768);
    bool porous = id == 3 || id == 4 || id == 5 || id == 7 || id == 12;
    float pool = smoothstep(.70-.29*wet,.82-.29*wet,basin)*wet*(porous ? .22 : 1.0);
    m.normal = normalize(mix(m.normal,up,.95*pool));
    m.rough = mix(m.rough,min(m.rough,.34),wet);
    m.rough = mix(m.rough,min(m.rough,.105),pool);
    m.f0 = mix(m.f0,vec3(.02037),pool);
    m.diffuse *= 1.0 - (porous ? .42 : .24)*wet - .12*pool;
    return vec3(wet,pool,0);
}

// Importance sample one finite shadow ray for each stratum. Keep the RNG
// independent from surface transport, including the DI and GI reservoirs.
struct FogLight {
    vec3 color;
    vec3 ray;
    float end;
    float weight;
};

void addFogLight(vec3 delta, vec3 energy, float radius, float inset, vec3 d,
                 inout uint seed, inout FogLight light) {
    float d2 = dot(delta,delta);
    if (d2 >= radius*radius || d2 < .000001) return;
    float len = sqrt(d2);
    vec3 ray = delta/len;
    float fade = 1.0-len/radius;
    // Henyey-Greenstein phase relative to isotropic scattering, g = .35.
    float phase = .8775*pow(max(.42,1.1225-.70*dot(d,ray)),-1.5);
    vec3 value = energy*(phase*fade*fade/(1.0+.22*d2));
    float score = max(value.r,max(value.g,value.b));
    if (score <= 0.0) return;
    light.weight += score;
    if (light.weight == score || variate(seed)*light.weight < score) {
        light.color = value/score;
        light.ray = ray;
        light.end = len-inset-epsilon;
    }
}

vec3 fogIncident(vec3 p, vec3 d, inout uint seed) {
    FogLight light = FogLight(vec3(0),vec3(0),0.0,0.0);
    vec3 anchor;
    int base = lightCell(p,anchor);
    if (grid.offset.w < 0.0 && base >= 0) {
        for (int i=0; i<12; ++i) {
            uint bits = grid.emitters[base+i];
            if (bits == 0u) break;
            vec3 center = anchor + vec3(uvec3(bits,bits>>6,bits>>12) & 63u);
            uint mount = (bits>>18)&7u;
            float level = float((bits>>21)&15u);
            if (mount > 0u) center = flameCenter(center,mount);
            vec3 delta = center-p;
            vec3 extent = abs(delta);
            float longest = max(extent.x,max(extent.y,extent.z));
            // Stop at the near face of a luminous cube, including diagonals.
            if (mount == 0u && longest <= .5) continue;
            float inset = mount == 0u ? .5*length(delta)/longest : .16;
            addFogLight(delta,emission(bits>>25)*(level/14.0),min(level,12.0),inset,d,seed,light);
        }
    }
    if ((camera.options & 2048) != 0) {
        for (uint i=0u; i<actor[3]; ++i) {
            uint at = 4u+i*8u;
            addFogLight(actorPoint(at)-p,emission(actor[at+3u])*uintBitsToFloat(actor[at+4u]),
                        12.0,uintBitsToFloat(actor[at+5u]),d,seed,light);
        }
    }
    if (light.weight <= 0.0) return vec3(0);
    return light.color*light.weight*visibility(p,light.ray,light.end,0);
}

vec3 localFog(vec3 eye, vec3 d, float depth, float rain, uint seed) {
    if ((camera.options & fogBit) == 0 || depth < .12) return vec3(0);
    float span = min(depth,24.0);
    float sigma = .004 + .018*rain;
    float offset = variate(seed);
    vec3 sum = vec3(0);
    for (int i=0; i<2; ++i) {
        float t = (float(i)+offset)*.5*span;
        sum += fogIncident(eye+t*d,d,seed)*exp(-sigma*t);
    }
    return sum*(.5*span*sigma*.14);
}
