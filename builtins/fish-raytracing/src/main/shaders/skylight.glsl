// Cosine sampling already includes N.L / pi. Keep the solar disk in the
// visibility pass. The diffuse sky uses a broad forward lobe and a darker
// horizon, with a near-unit average over an open horizontal receiver.
float skyWeight(vec3 direction) {
    vec3 sun = celestial(camera.environment.x);
    float clear = (1.0 - clamp(camera.environment.y, 0.0, 1.0)) * smoothstep(-.1, .2, sun.y);
    float mu = max(0.0, dot(direction, sun));
    return mix(1.0, .60 + .45 * direction.y + .30 * mu * mu, clear);
}

vec3 skyEnergyAt(float weight) {
    return weight * diffuseSky(celestial(camera.environment.x),
            clamp(camera.environment.y, 0.0, 1.0), clamp(camera.environment.z, 0.0, 1.0));
}

// The spare probe component stores sky separately so a receiver with zero
// skylight cannot inherit a distant site's view of the sky.
float skySample = 0.0;

vec3 transportedLight(vec3 origin, vec3 normal) {
    float unused;
    vec3 light = grid.emitters[lightBase(origin)] == 0u ? vec3(0)
            : localIrradiance(origin, normal, normal, 0u, 0.0, unused);
    float incidence = dot(normal, grid.sun.xyz);
    if (grid.sun.w > 0.0 && incidence > 0.0) {
        float visibility = solarVisibility(origin, grid.sun.xyz, true);
        light += visibility * incidence * beam(grid.sun.xyz, clamp(camera.environment.y, 0.0, 1.0));
    }
    // Bound outliers without changing the ratio between color channels.
    return light * (4.0 / max(4.0, importance(light)));
}
