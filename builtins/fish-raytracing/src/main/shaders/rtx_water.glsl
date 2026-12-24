vec3 waterNormal(vec3 p, vec3 n) {
    if (abs(n.y)<.999) return n;
    vec2 q = (p.xz + vec2(grid.section.xz & 15) * 16.0) / 256.0;
    float clock = max(0.0,grid.palette[15].w);
    vec3 waves = cos(2.0*pi*(vec3(dot(q,vec2(43,65)), dot(q,vec2(-83,36)),
            dot(q,vec2(141,-92))) + clock*vec3(9,-13,17)));
    vec2 slope = vec2(.55,.83)*(.048*waves.x) + vec2(-.92,.4)*(.039*waves.y)
            + vec2(.84,-.55)*(.028*waves.z);
    return normalize(vec3(slope.x,1,slope.y)) * n.y;
}

const vec3 up = vec3(0,1,0);

// Project the incident solar ray from a point on the horizontal interface
// onto the receiver plane. The determinant below measures area compression.
vec2 landing(vec3 p, vec3 sun, float depth) {
    vec3 ray = refract(-sun,waterNormal(p,up),1.0/1.333);
    return p.xz + ray.xz*(depth/max(.1,-ray.y));
}

vec3 waterBeam(vec3 receiver, vec3 sun, out vec3 incident, out vec3 shadowOrigin) {
    shadowOrigin = receiver;
    incident = sun;
    if (sun.y <= .025) return vec3(0);
    vec3 flatRay = -refract(-sun,up,1.0/1.333);
    Hit boundary;
    if (!intersectScene(receiver,flatRay,range,false,false,boundary) ||
            boundary.medium != 1 || boundary.normal.y > -.999) return vec3(0);
    float depth = flatRay.y*boundary.distance;
    vec3 p = receiver + flatRay*boundary.distance;
    // Invert the local wave displacement, then validate the actual segment
    // against the TLAS to reject shorelines, pillars and discontinuous levels.
    for (int i=0; i<3; ++i) p.xz += receiver.xz - landing(p,sun,depth);
    incident = normalize(p-receiver);
    if (!intersectScene(receiver,incident,range,false,false,boundary) ||
            boundary.medium != 1 || boundary.normal.y > -.999 ||
            abs(incident.y*boundary.distance-depth) > .003) return vec3(0);
    shadowOrigin = p + up*epsilon;
    const float dx = .035;
    vec3 x = vec3(dx,0,0), z = vec3(0,0,dx);
    vec2 du = (landing(p+x,sun,depth)-landing(p-x,sun,depth))/(2.0*dx);
    vec2 dv = (landing(p+z,sun,depth)-landing(p-z,sun,depth))/(2.0*dx);
    float area = abs(du.x*dv.y-du.y*dv.x);
    float focus = clamp(1.0/max(area,.25),.20,4.0);
    float cosIn = max(0.0,dot(waterNormal(p,up),sun));
    float transmit = 1.0-fresnel(vec3(.02037),cosIn).x;
    return exp(-absorption*boundary.distance) * (focus*transmit*sun.y/incident.y);
}
