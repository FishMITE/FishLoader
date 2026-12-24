// The direct-light estimator samples a fixed endpoint. Traverse interfaces in
// distance order along that segment. Do not bend it away from the sampled light.
const int transmissionBit = 131072;
const vec3 absorption = vec3(.31,.095,.047);
const vec3 glassExtinction = vec3(.036,.011,.015);

vec3 mediumFilter(int medium, float d) {
    if (medium == 0) return vec3(1);
    return exp(-(medium == 1 ? absorption : glassExtinction) * min(d,32.0));
}

vec3 visibility(vec3 p, vec3 ray, float end, int medium) {
    if (end <= epsilon) return vec3(1);
    Hit boundary;
    if ((camera.options & transmissionBit) == 0)
        return intersectScene(p,ray,end,true,false,boundary) ? vec3(0) : vec3(1);
    vec3 gain = vec3(1);
    // Keep an extra query after the eighth interface to catch a solid wall.
    for (int i=0; i<=8; ++i) {
        if (!intersectMask(p,ray,end,true,false,3u,true,boundary))
            return gain * mediumFilter(medium,end);
        if (boundary.medium == 0 || i == 8) return vec3(0);
        gain *= mediumFilter(medium,boundary.distance);
        int nextMedium = medium == boundary.medium ? 0 : boundary.medium;
        float from = medium == 1 ? 1.333 : medium == 2 ? 1.5 : 1.0;
        float to = nextMedium == 1 ? 1.333 : nextMedium == 2 ? 1.5 : 1.0;
        float r = (from-to)/(from+to);
        // Straight-line visibility approximates loss at the interface. Do not
        // apply a second refraction / TIR test to a ray aimed at a fixed point.
        gain *= 1.0 - fresnel(vec3(r*r),abs(dot(boundary.normal,ray)));
        medium = nextMedium;
        float stepLength = boundary.distance + epsilon;
        end -= stepLength;
        if (end <= epsilon) return gain;
        p += ray * stepLength;
    }
    return vec3(0);
}
