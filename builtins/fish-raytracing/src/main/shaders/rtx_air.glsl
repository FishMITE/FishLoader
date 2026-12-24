// World-anchored cloud slab. Wrap the lattice, not the interpolated value,
// so even negative coordinates and distant section transitions are continuous.
float cloudNoise(vec2 p, int period) {
    ivec2 i = ivec2(floor(p));
    vec2 f = fract(p);
    f = f*f*(3.0 - 2.0*f);
    ivec2 a = i & (period-1), b = (i+1) & (period-1);
    return mix(mix(hashCell(vec2(a)),hashCell(vec2(b.x,a.y)),f.x),
               mix(hashCell(vec2(a.x,b.y)),hashCell(vec2(b)),f.x),f.y);
}

vec3 cloudPoint(vec3 p) {
    return p + vec3(grid.section.xyz & ivec3(255,-1,255)) * 16.0;
}

const float baseHeight = 144.0;
const float thickness = 38.0;

float densityAt(vec3 p, float rain) {
    float h = (p.y-baseHeight)/thickness;
    if (h <= 0.0 || h >= 1.0) return 0.0;
    vec2 q = p.xz / 128.0;
    // Keep cloud shadows and the visible slab in phase across the clock wrap.
    if ((camera.options & 33554432)!=0) {
        float a = 2.0*pi*grid.palette[15].w;
        q += vec2(.15*sin(a),.075*(cos(a)-1.0));
    }
    float body = .59*cloudNoise(q,32) + .25*cloudNoise(q*2.0 + vec2(4.3,2.1),64)
               + .11*cloudNoise(q*8.0 + h*vec2(.71,-.82),256)
               + .05*cloudNoise(q*32.0 - h*vec2(2.72,.79),1024);
    float edge = .17*pow(abs(h*2.0-1.0),2.0);
    return smoothstep(.487-.15*rain,.665,body-edge) * smoothstep(0.0,.09,min(h,1.0-h));
}

bool cloudLayer() { return (camera.options & 16) != 0 && camera.environment.w > .5; }

// The same density field intercepts light heading to the ground and to the eye.
float cloudLight(vec3 origin, vec3 sun, float rain) {
    if (!cloudLayer() || sun.y <= .025) return 1.0;
    vec3 p = cloudPoint(origin);
    float start = max(0.0,baseHeight-p.y);
    float dy = (baseHeight+thickness-p.y-start)*.25;
    if (dy <= 0.0) return 1.0;
    float mass = 0.0;
    for (int i = 0; i < 4; ++i)
        mass += densityAt(p + sun*((start+(float(i)+.5)*dy)/sun.y),rain);
    float optical = mass * dy * .083 / sun.y;
    return mix(1.0, .16 + .84*exp(-optical),smoothstep(.025,.20,sun.y));
}

vec3 cloudSky(vec3 sky, vec3 origin, vec3 d, vec3 sun, float rain, float moon, uint seed) {
    if (d.y <= .028) return sky;
    vec3 p = cloudPoint(origin);
    float start = max(0.0,baseHeight-p.y)/d.y;
    float stepSize = ((baseHeight+thickness-p.y)/d.y-start)/12.0;
    if (stepSize <= 0.0) return sky;
    vec3 solar = beam(sun,rain);
    float forward = pow(max(0.0,dot(d,sun)),12.0);
    float twilight = smoothstep(-.12,.035,sun.y)*(1.0-smoothstep(.07,.46,sun.y));
    vec3 ambient = diffuseSky(sun,rain,moon);
    vec3 lit = solar*(.58+.63*forward) + twilight*vec3(.76,.23,.066)*(.55+forward);
    float offset = variate(seed);
    vec3 sum = vec3(0);
    float trans = 1.0;
    for (int i=0; i<12 && trans>.015; ++i) {
        vec3 samplePos = p + d*(start+(float(i)+offset)*stepSize);
        float rho = densityAt(samplePos,rain);
        if (rho <= 0.0) continue;
        float shade = densityAt(samplePos+sun*7.0,rain) + densityAt(samplePos+sun*21.0,rain);
        float height = (samplePos.y-baseHeight)/thickness;
        vec3 color = ambient*(.47+height) + lit*(.16+.84*exp(-1.65*shade-.38*rho));
        float opacity = 1.0-exp(-rho*.083*stepSize);
        sum += trans*opacity*color;
        trans *= 1.0-opacity;
    }
    return mix(sky, sky*trans+sum, smoothstep(.028,.18,d.y));
}

// Stratified single scattering over the air segment before the first hit.
// Each visibility test starts in the volume, so a sealed room has no source.
vec3 sunShafts(vec3 eye, vec3 d, float depth, vec3 sun, vec3 power, float rain, uint seed) {
    if (sun.y < .015 || rain >= 1.0 || depth < .12) return vec3(0);
    float mu = dot(d,sun);
    const float g = .52;
    float phase = (1.0-g*g)*pow(1.0+g*g-2.0*g*mu,-1.5);
    float extinction = .011+.016*rain;
    float len = min(depth,72.0);
    float offset = variate(seed);
    vec3 lit = vec3(0);
    for (int i=0; i<2; ++i) {
        float t = (float(i)+offset)*.5*len;
        vec3 p = eye+d*t;
        lit += visibility(p,sun,range,0) * exp(-extinction*t)*cloudLight(p,sun,rain);
    }
    // The far field already receives aerial perspective. Keep the short
    // indoor shaft and forward lobe, taper the broad daylight pedestal.
    float broad = mix(.23,.024,smoothstep(9.0,38.0,len));
    float forward = .16*phase*mix(.33,1.0,smoothstep(.60,.96,mu));
    return power * (.5*len*lit*extinction*(broad+forward));
}
