// The first plane is the shared cinematic layout. Never index the two extra
// planes for a legacy upload, even when a resource pack is changed in flight.
const int pbrPlane = 32768;

vec3 conductorF0(uint code, vec3 base) {
    // Approximate RGB reflectance for the named metals in the specular map.
    if (code == 230u) return vec3(.56,.57,.58); // iron
    if (code == 231u) return vec3(1,.77,.34);   // gold
    if (code == 232u) return vec3(.91,.92,.92);
    if (code == 233u) return vec3(.55,.56,.55);
    if (code == 234u) return vec3(.95,.64,.54); // copper
    if (code == 235u) return vec3(.65,.61,.54);
    if (code == 236u) return vec3(.67,.64,.59);
    if (code == 237u) return vec3(.97,.96,.91); // silver
    return base;
}

vec3 spriteAxis(uint code) {
    vec3 n = vec3(0);
    n[int((code-1u)%3u)] = code <= 3u ? 1.0 : -1.0;
    return n;
}

float rtxAlpha2(float rough) {
    return max((camera.options & 4096) != 0 ? .0001 : .0064, rough*rough*rough*rough);
}

vec3 rtxHighlight(SurfaceMaterial m, vec3 v, vec3 l) {
    if ((camera.options & 4096) == 0) return highlight(m.normal,v,l,m.rough,m.f0);
    float nv = dot(m.normal,v), nl = dot(m.normal,l);
    if (nv <= 0.0 || nl <= 0.0) return vec3(0);
    vec3 h = normalize(l+v);
    float nh = clamp(dot(m.normal,h),0.0,1.0);
    float a2 = rtxAlpha2(m.rough);
    float d = nh*nh*(a2-1.0)+1.0;
    float smith = nl*sqrt(nv*nv*(1.0-a2)+a2) + nv*sqrt(nl*nl*(1.0-a2)+a2);
    // Keep the existing unit-diffuse calibration. Permit narrow highlights
    // for the HDR path but cap the direct sample to limit single-pixel spikes.
    return min(vec3(96),fresnel(m.f0,dot(v,h))*(.5*a2/max(1e-12,d*d*smith)));
}

int detailIndex(int start, int size, vec2 uv) {
    ivec2 p = clamp(ivec2(uv*float(size)),ivec2(0),ivec2(size-1));
    return start+p.x+p.y*size;
}

// March in sprite space only. The geometric hit, shadow silhouette and BLAS never move.
vec2 reliefUV(Hit hit, vec3 view, float travel, vec2 uv, int start, int size) {
    vec3 t = spriteAxis(hit.spriteAxes&7u), b = spriteAxis(hit.spriteAxes>>3);
    float facing = dot(hit.normal,view);
    float fade = smoothstep(.10,.30,facing)*(1.0-smoothstep(6.0,12.0,travel));
    vec2 stepUV = vec2(-dot(t,view),dot(b,view))*(.035*fade/(12.0*max(.2,facing)));
    float last = 0.0;
    vec2 q = uv;
    for (int k=0;k<=12;k++) {
        if (any(lessThan(q,vec2(0))) || any(greaterThan(q,vec2(1)))) return uv;
        float h = float(grid.materialMaps[detailIndex(start,size,q)]>>24)/255.0;
        float dist = 1.0-h-float(k)/12.0;
        if (dist<=0.0) return k==0 ? uv : q-stepUV*(-dist/max(.00001,last-dist));
        last = dist;
        q += stepUV;
    }
    return uv;
}

SurfaceMaterial materialAt(inout Hit hit, vec3 view, float travel, out int id, out vec3 glow, out float ao) {
    id = 0;
    glow = vec3(0);
    ao = 1.0;
    if (hit.model >= 0) {
        bool handle = hit.albedo.r > 1.65 * hit.albedo.g && hit.albedo.g > 1.6 * hit.albedo.b;
        if (hit.model == 16 && !handle) id = 16;
        return surfaceMaterial(float(id*8), hit.normal, hit.albedo, travel);
    }
    int texel = 0;
    if (grid.palette[31].x > 0.0 && max(max(abs(hit.normal.x),abs(hit.normal.y)),abs(hit.normal.z)) > .9999) {
        for (int i = 1; i <= 30; i++) {
            if (i == 15) continue;
            vec4 rect = grid.palette[i];
            if (!within(hit.uv, rect)) continue;
            id = i;
            ivec2 xy = clamp(ivec2(32.0 * (hit.uv-rect.xy) / (rect.zw-rect.xy)), ivec2(0), ivec2(31));
            texel = xy.x + 32 * xy.y;
            break;
        }
    }
    float key = float(id * 8) + (id == 0 ? 0.0 : float(1 + texel) / 2048.0);
    SurfaceMaterial m = surfaceMaterial(key, hit.normal, hit.albedo, travel);
    if (id == 0 || grid.palette[31].z < 3.0 || (camera.options & 4096) == 0) return m;
    uint flags = grid.materialMaps[id];
    if ((flags & 4u) == 0u) return m;
    int size = travel >= 16.0 ? 32 : grid.palette[31].z == 51.0 ? 128 : grid.palette[31].z == 15.0 ? 64 : 32;
    int plane = 32*size*size;
    int start = (size>32 ? 3*pbrPlane : 0)+id*size*size;
    vec4 rect = grid.palette[id];
    vec2 uv = (hit.uv-rect.xy)/(rect.zw-rect.xy);
    if ((flags & 32u)!=0u && (camera.options & 16777216)!=0 && hit.spriteAxes!=0u && travel<12.0) {
        uv = reliefUV(hit,view,travel,uv,start+plane,size);
        hit.uv = mix(rect.xy,rect.zw,uv);
        hit.albedo = pow(min(textureLod(atlas,hit.uv,0.0).rgb*hit.tint,vec3(1)),vec3(2.2));
    }
    int index = detailIndex(start,size,uv);
    uint aux = grid.materialMaps[plane + index];
    if ((flags & 1u) != 0u && travel < 16.0) {
        m.normal = hit.normal;
        if (hit.spriteAxes != 0u) {
            uint packedXY = grid.materialMaps[index];
            vec2 xy = (vec2(packedXY & 255u,(packedXY>>8)&255u)-128.0)/127.0;
            xy *= 1.0-smoothstep(10.0,16.0,travel);
            vec3 t = spriteAxis(hit.spriteAxes & 7u), b = spriteAxis(hit.spriteAxes >> 3);
            m.normal = normalize(hit.normal*sqrt(max(.04,1.0-dot(xy,xy)))+xy.x*t+xy.y*b);
        }
    }
    if ((flags & 16u) != 0u) {
        vec4 e = unpackUnorm4x8(grid.materialMaps[2*plane + index]);
        glow = pow(e.rgb,vec3(2.2)) * e.a * 6.0;
    } else {
        glow = hit.albedo * (6.0 * float((aux >> 16) & 255u) / 254.0);
    }
    if (travel >= 48.0 && (flags & 10u)!=0u) return m;
    float fade = 1.0 - smoothstep(24.0,48.0,travel);
    ao = mix(1.0, float(aux & 255u)/255.0, fade);
    if ((flags & 10u) != 0u) {
        uint bits = grid.materialMaps[index];
        float rough = max(.09,float((bits >> 16) & 255u)/255.0);
        uint code = (aux >> 8) & 255u;
        bool spec = (flags & 8u) != 0u;
        float metal = spec ? (code >= 230u ? 1.0 : 0.0) : float(bits >> 24)/255.0;
        vec3 dielectric = vec3(spec ? float(code)/255.0 : .04);
        vec3 f0 = mix(dielectric, spec ? conductorF0(code,hit.albedo) : hit.albedo, metal);
        m.f0 = mix(reflectance(id,hit.albedo),f0,fade);
        m.rough = mix(roughness(id),rough,fade);
        m.diffuse = mix(diffuseShare(id),(1.0-metal)*(1.0-dielectric.r),fade);
    } else if (isMetal(id)) {
        // Preserve the pixel-art tint when no auxiliary specular map is available.
        uint metalCode = id == 16 ? 230u : id == 17 ? 231u : id == 18 ? 234u : id == 19 ? 237u : 255u;
        m.f0 = mix(hit.albedo,conductorF0(metalCode,hit.albedo),.65);
        m.diffuse = .03;
    }
    return m;
}
