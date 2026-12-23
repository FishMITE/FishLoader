vec3 filmic(vec3 x, bool srgbTarget) {
    // Filmic shoulder, with a softer toe to retain dark MITE textures.
    vec3 mapped = clamp((x * (2.48 * x + .18)) / (x * (2.43 * x + .85) + .18), 0, 1);
    if (!srgbTarget)
        mapped = mix(12.92 * mapped, 1.055 * pow(mapped, vec3(1.0 / 2.4)) - .055,
                greaterThan(mapped, vec3(.0031308)));
    return mapped;
}
