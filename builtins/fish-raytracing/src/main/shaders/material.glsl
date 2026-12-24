// Indices follow WaterMaterials. Fallback values also work with a color-only atlas.
int materialIndex(uint tag) { return int((tag >> 3) & 63u); }

bool isMetal(int id) { return id >= 16 && id <= 22; }

float roughness(int id) {
    if (isMetal(id)) return id == 17 || id == 19 ? .23 : .34;
    if (id == 23) return .28; // obsidian
    if (id == 24 || id == 25) return .26;
    if (id == 26 || id == 28) return .42;
    if (id == 8) return .59; // planks
    if (id == 1 || id == 10) return .71;
    if (id == 7 || id == 9 || id == 48) return .79;
    return .92;
}

vec3 fresnel(vec3 f0, float cosine) {
    float x = 1.0 - clamp(cosine, 0.0, 1.0);
    return f0 + (1.0 - f0) * (x*x*x*x*x);
}

vec3 reflectance(int id, vec3 base) {
    if (isMetal(id)) return mix(vec3(.06), base, .94);
    return vec3(id == 23 ? .065 : .04);
}

struct SurfaceMaterial {
    vec3 normal;
    vec3 f0;
    float rough;
    float diffuse;
};

float diffuseShare(int id) {
    if (isMetal(id)) return .16;
    return id == 23 ? .88 : .96;
}

SurfaceMaterial surfaceMaterial(float key, vec3 axis, vec3 base, float distanceToEye) {
    int id = materialIndex(uint(key));
    SurfaceMaterial m = SurfaceMaterial(axis, reflectance(id, base), roughness(id), diffuseShare(id));
    int texel = int(fract(key) * 2048.0) - 1;
    if (texel < 0 || grid.palette[31].z <= 0.0 || distanceToEye >= 16.0) return m;
    uint flags = grid.materialMaps[id];
    uint bits = grid.materialMaps[id * 1024 + texel];
    float fade = 1.0 - smoothstep(10.0, 16.0, distanceToEye);
    if ((flags & 1u) != 0u) {
        vec2 xy = (vec2(bits & 255u, (bits >> 8) & 255u) - 128.0) * (fade / 127.0);
        // Standard cube sprite orientation, green points towards decreasing V.
        vec3 u = axis.y != 0.0 ? vec3(1,0,0) : vec3(axis.z, 0, -axis.x);
        vec3 v = axis.y != 0.0 ? vec3(0,0,-1) : vec3(0,1,0);
        m.normal = normalize(axis * sqrt(max(.04, 1.0 - dot(xy, xy))) + xy.x * u + xy.y * v);
    }
    if ((flags & 2u) != 0u) {
        float metal = float(bits >> 24) / 255.0;
        float rough = float((bits >> 16) & 255u) / 255.0;
        m.f0 = mix(m.f0, mix(vec3(.04), base, metal), fade);
        m.rough = mix(m.rough, max(.09, rough), fade);
        m.diffuse = mix(m.diffuse, mix(.96, .16, metal), fade);
    }
    return m;
}

// GGX distribution with Smith masking and Schlick Fresnel. Incident light
// already includes N.L and is calibrated for the legacy unit diffuse lobe.
vec3 highlight(vec3 n, vec3 v, vec3 l, float rough, vec3 f0) {
    float nv = dot(n, v), nl = dot(n, l);
    if (nl <= 0.0 || nv <= 0.0) return vec3(0);
    vec3 h = (l + v) * inversesqrt(max(dot(l + v, l + v), 1e-8));
    float nh = clamp(dot(n, h), 0.0, 1.0);
    float a2 = max(.0064, rough * rough * rough * rough);
    float d = nh * nh * (a2 - 1.0) + 1.0;
    nv = max(.025, nv);
    float smith = nl * sqrt(nv * nv * (1.0 - a2) + a2)
                + nv * sqrt(nl * nl * (1.0 - a2) + a2);
    return min(vec3(8), fresnel(f0, dot(v, h)) * (.5 * a2 / (d*d * smith)));
}
