// World-space directions, linear radiance. The sky, sun and aerial perspective
// use the same optical depths, including the longer path near the horizon.
const vec3 rayleigh = vec3(.055, .125, .28);
const float aerosol = .044;

vec3 celestial(float angle) { return vec3(-sin(angle), cos(angle), 0.0); }

float airMass(float height) {
    return inversesqrt(max(height, 0.0) * max(height, 0.0) + .005);
}

vec3 beam(vec3 sun, float rain) {
    return 2.3 * exp(-(rayleigh + aerosol) * airMass(sun.y))
            * mix(vec3(1.36, .72, .38), vec3(1), smoothstep(.11, .69, sun.y))
            * smoothstep(-.035, .105, sun.y) * (1.0 - rain);
}

vec3 diffuseSky(vec3 sun, float rain, float moon) {
    float day = smoothstep(-.13, .48, sun.y);
    vec3 ambient = mix(vec3(.021, .032, .055) * (.6 + moon), vec3(.205, .287, .43), day);
    ambient += vec3(.085, .056, .082) * smoothstep(-.14, .04, sun.y) * (1.0 - day);
    return mix(ambient, vec3(.20, .23, .27) * (day + .025), rain);
}

vec3 scatteredSky(vec3 direction, vec3 sun, float rain, float moon) {
    float mu = dot(direction, sun);
    float day = smoothstep(-.16, .22, sun.y);
    float twilight = smoothstep(-.17, .03, sun.y) * (1.0 - smoothstep(.1, .69, sun.y));
    vec3 optical = (rayleigh + aerosol) * airMass(direction.y);
    vec3 scatter = 1.0 - exp(-optical);
    float phase = .75 * (1.0 + mu * mu);
    float mie = .036 * pow(max(.025, 1.62 - 1.56 * mu), -1.5);
    vec3 sky = scatter * vec3(.32, .68, 1.20) * phase * day;
    sky += (1.0 - exp(-optical.x)) * mie * beam(sun, rain);
    vec3 dusk = vec3(1.25, .32, .042) * twilight * exp(-max(direction.y, 0.0) * 3.4);
    sky = mix(sky, sky * vec3(.54, .25, .125), twilight);
    sky += dusk * (.14 + 1.2 * pow(max(0.0, mu), 4.0));
    sky += vec3(.003, .006, .017) * (.45 + moon);
    return mix(sky, vec3(.32, .365, .43) * (day + .018), rain * .94);
}

float hashCell(vec2 x) {
    vec3 q = fract(x.xyx * vec3(.1031, .1030, .0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise2(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hashCell(i), hashCell(i + vec2(1,0)), f.x),
               mix(hashCell(i + vec2(0,1)), hashCell(i + 1.0), f.x), f.y);
}

vec3 skyDome(vec3 d, vec3 sun, float rain, float moon, float clouds) {
    vec3 sky = scatteredSky(d, sun, rain, moon);
    float mu = dot(d, sun);
    vec3 solar = beam(sun, rain);
    sky += solar * (15.0 * smoothstep(.99965, .99976, mu) + .65 * exp(175.0 * (mu - 1.0)));
    // A distant cloud layer. At and above the vanilla cloud plane R196 draws clouds later.
    if (clouds > .5 && d.y > .012) {
        vec2 p = d.xz / (d.y + .025) * .56;
        float density = .54 * noise2(p) + .27 * noise2(p * 2.2) + .13 * noise2(p * 5.1) + .06 * noise2(p * 12.7);
        float cloud = smoothstep(.52 - .16 * rain, .67, density) * smoothstep(.012, .15, d.y);
        vec3 light = vec3(.004, .008, .016) + solar * (.65 - .35 * density)
                + vec3(.2, .25, .31) * smoothstep(-.12, .45, sun.y);
        sky = mix(sky, light, .81 * cloud);
    }
    return sky;
}
