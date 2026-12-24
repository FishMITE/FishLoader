// Top half: receiver position (section relative), geometric normal and material.
// Bottom half: DI selection + normalization, GI proposal axis + importance/age.
#ifdef RTX_SDK
layout(set=3,binding=17,rgba32ui) readonly uniform uimage2D pastSamples;
layout(set=3,binding=18,rgba32ui) writeonly uniform uimage2D nextSamples;
#else
layout(set=3,binding=7,rgba32ui) readonly uniform uimage2D pastSamples;
layout(set=3,binding=8,rgba32ui) writeonly uniform uimage2D nextSamples;
#endif
const int diBit = 8192, giBit = 16384, reuseBit = 32768;
uvec4 receiver = uvec4(0), selected = uvec4(0);
uvec4 prior[2];
int taps = 0;
vec3 reuseDebug = vec3(0);
bool recordSample = false;

vec4 clipColumn(uint at) {
    return uintBitsToFloat(uvec4(actor[at],actor[at+1u],actor[at+2u],actor[at+3u]));
}

void findSamples(vec3 p, vec3 axis, int id, float depth, inout uint state) {
    receiver = uvec4(floatBitsToUint(p), packSnorm4x8(vec4(axis,0)) | (uint(id)<<24));
    if ((camera.options & reuseBit) == 0) return;
    ivec3 block = ivec3(floor((p-axis*.002)/16.0));
    if (any(lessThan(block,ivec3(-4))) || any(greaterThan(block,ivec3(3)))) return;
    ivec3 s = (block + grid.section.xyz) & 7;
    if (grid.rejectHistory[s.x + 8*(s.z + 8*s.y)] != 0u) return;
    mat4 reprojection = mat4(clipColumn(132u),clipColumn(136u),clipColumn(140u),clipColumn(144u));
    vec4 clip = reprojection * vec4(p,1);
    if (clip.w <= 0.0 || any(greaterThanEqual(abs(clip.xyz),vec3(clip.w)))) return;
    ivec2 size = imageSize(average);
    ivec2 center = ivec2((.5 + vec2(.5,-.5)*clip.xy/clip.w) * size);
    const ivec2 offsets[8] = ivec2[8](ivec2(2,0),ivec2(1,1),ivec2(0,2),ivec2(-1,1),
                                      ivec2(-2,0),ivec2(-1,-1),ivec2(0,-2),ivec2(1,-1));
    for (int i=0; i<2; ++i) {
        ivec2 q = center;
        if (i == 1) q += offsets[randomBits(state)&7u];
        if (any(lessThan(q,ivec2(0))) || any(greaterThanEqual(q,size))) continue;
        uvec4 old = imageLoad(pastSamples,q);
        if (old.w != receiver.w) continue;
        vec3 prev = uintBitsToFloat(old.xyz);
        if (abs(dot(axis,prev-p)) > .008 || distance(p,prev) > min(.30,.012+.006*depth)
                || any(notEqual(floor(prev/8.0),floor(p/8.0)))) continue;
        prior[taps++] = imageLoad(pastSamples,q+ivec2(0,size.y));
    }
}

// Reuse directions, never radiance. A cosine-power lobe around the selected
// direction is mixed with cosine sampling. The latter covers the entire
// hemisphere, including paths not present in the previous frame.
vec3 giAxis = vec3(0);
float giWeight = 0.0;
int giAge = 0;
const float giPower = 12.0;
const float guideShare = .35;

void chooseGuide(vec3 n, inout uint state) {
    for (int i=0; i<taps; ++i) {
        vec2 data = unpackHalf2x16(prior[i].w);
        if (data.x <= .0001 || data.y >= 5.0) continue;
        vec3 axis = unpackSnorm4x8(prior[i].z).xyz;
        if (dot(axis,n) < .08) continue;
        float w = data.x * .55;
        giWeight += w;
        if (variate(state)*giWeight < w || giWeight == w) {
            giAxis = normalize(axis);
            giAge = int(data.y)+1;
        }
    }
    // Decay the *mean* importance, not the sum over spatial neighbors.
    giWeight /= float(max(1,taps));
    if (camera.debug == 9) reuseDebug = vec3(0,giWeight > 0.0 ? 1.0 : 0.0,float(giAge)/5.0);
}

vec3 guidedDiffuse(vec3 n, inout uint state, inout vec3 throughput) {
    vec3 d;
    if (variate(state) < guideShare) {
        float c = pow(variate(state),1.0/(giPower+1.0));
        float angle = 2.0*pi*variate(state);
        vec3 t = normalize(cross(abs(giAxis.y) > .95 ? vec3(1,0,0) : vec3(0,1,0),giAxis));
        d = c*giAxis + sqrt(max(0.0,1.0-c*c))*(cos(angle)*t + sin(angle)*cross(giAxis,t));
        if (camera.debug == 9) reuseDebug.r = 1.0;
    } else d = disk(n,state,1.0);
    float cosine = max(0.0,dot(n,d));
    float lobe = .5*(giPower+1.0)*pow(max(0.0,dot(giAxis,d)),giPower);
    throughput *= cosine / max(1e-8,mix(cosine,lobe,guideShare));
    return d;
}

void updateGuide(vec3 direction, vec3 indirect, inout uint state) {
    float w = clamp(dot(max(indirect,vec3(0)),vec3(.2126,.7152,.0722)),0.0,8.0);
    if (w + giWeight <= .0001) return;
    if (variate(state)*(w+giWeight) < w) {
        giAxis = direction;
        giAge = 0;
    }
    selected.z = packSnorm4x8(vec4(giAxis,0));
    selected.w = packHalf2x16(vec2(w+giWeight,float(giAge)));
}
